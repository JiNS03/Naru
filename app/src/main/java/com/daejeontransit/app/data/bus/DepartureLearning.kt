package com.daejeontransit.app.data.bus

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/** 한 번 본 도착 목록에서 출발 판단에 쓰는 것만. 차량번호는 메모리에서 비교만 하고 저장하지 않는다. */
data class SeenBus(val routeId: String, val carNo: String?, val waiting: Boolean)

/**
 * 실제 출발 시각 배우기 (순수 계산).
 *
 * 대전 API에는 회차별 출발 시각이 없어 "첫차 + 배차 간격 × n"으로 추정하면 몇 분씩 어긋난다 (예: 608번 08:16 예상, 실제 08:13).
 * 앱이 도착 정보를 받을 때 "차고지 대기"였던 버스가 다음 조회에서 운행 중으로 바뀌면, 그 사이에 기점을 떠난 것이다.
 * 이 시각을 휴대폰 안에 모아 두고, 같은 요일 종류의 같은 회차 예상 시각 근처 기록이 있으면 그 중앙값을 쓴다.
 */
object DepartureLearning {
    /** 두 조회 사이가 이보다 길면 언제 떠났는지 너무 흐려서 기록하지 않는다 */
    const val MAX_GAP_MS = 3 * 60_000L

    /** 이보다 오래된 기록은 버린다 (시간표 개편 대비) */
    const val KEEP_DAYS = 28

    /**
     * [prev] (받은 시각 [prevAt]) → [cur] ([curAt]) 사이에 기점을 떠난 버스의 (노선ID, 출발 추정 시각 ms).
     * 출발 시각은 두 조회의 가운데로 본다 (앱은 30초마다 받으므로 오차 15초 안팎).
     */
    fun detect(prev: List<SeenBus>, prevAt: Long, cur: List<SeenBus>, curAt: Long): List<Pair<String, Long>> {
        val gap = curAt - prevAt
        if (gap <= 0 || gap > MAX_GAP_MS) return emptyList()
        val mid = prevAt + gap / 2
        val out = mutableListOf<Pair<String, Long>>()
        for (routeId in prev.filter { it.waiting }.map { it.routeId }.distinct()) {
            val pw = prev.filter { it.routeId == routeId && it.waiting }
            val cw = cur.filter { it.routeId == routeId && it.waiting }
            val pm = prev.filter { it.routeId == routeId && !it.waiting }
            val cm = cur.filter { it.routeId == routeId && !it.waiting }
            // 1) 차량번호가 있으면: 대기였던 차가 운행 중 목록에 나타났는지
            val byCar = pw.mapNotNull { it.carNo }.count { car -> cm.any { it.carNo == car } }
            // 2) 없으면: 대기 차가 줄고 운행 차가 늘었는지
            val departed = if (byCar > 0) byCar
            else if (cw.size < pw.size && cm.size > pm.size) minOf(pw.size - cw.size, cm.size - pm.size)
            else 0
            if (departed > 0) out += routeId to mid // 같은 순간 두 대가 떠나는 일은 드물어 한 번만 기록
        }
        return out
    }

    /**
     * 예상 출발 시각 [slots](하루 분, 오름차순)을 기록 [observed](하루 분)로 고친다.
     * 각 회차 앞뒤 (배차 간격 절반 미만) 안의 기록 중앙값을 쓴다. 두 번째 값은 기록으로 고쳤는지.
     */
    fun adjust(slots: List<Int>, observed: List<Int>, interval: Int): List<Pair<Int, Boolean>> {
        if (observed.isEmpty()) return slots.map { it to false }
        val window = maxOf(1, (interval - 1) / 2)
        return slots.map { s ->
            // 자정을 넘긴 회차(24*60 이상)는 기록에도 하루를 더해 비교한다.
            val near = observed.map { if (s >= 24 * 60 && it < s - 12 * 60) it + 24 * 60 else it }
                .filter { kotlin.math.abs(it - s) <= window }
                .sorted()
            if (near.isEmpty()) s to false else near[near.size / 2] to true
        }.sortedBy { it.first }
    }
}

@Serializable
private data class DepartureRecord(val r: String, val d: String, val m: Int, val t: Long)

/**
 * 배운 출발 시각 저장소. 앱 내부 파일(백업·기기 이전 제외)에 노선·요일 종류·시각만 저장한다.
 * 위치, 정류장, 차량번호는 저장하지 않는다.
 */
class DepartureLog(context: Context) {
    private val file = File(context.filesDir, "departure_log.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var records: MutableList<DepartureRecord>? = null

    /** 정류장마다 마지막으로 본 목록 (메모리만) */
    private val lastSeen = ConcurrentHashMap<String, Pair<Long, List<SeenBus>>>()

    private suspend fun load(): MutableList<DepartureRecord> = records ?: withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString<List<DepartureRecord>>(file.readText()) }.getOrDefault(emptyList()).toMutableList()
    }.also { records = it }

    /** 도착 정보를 받을 때마다 부른다. 대기 → 운행으로 바뀐 버스가 있으면 출발 시각을 기록한다. */
    suspend fun observe(stopId: String, data: StopArrivals, dayKeyOf: suspend (LocalDateTime) -> String) {
        // 시각은 프록시가 원본을 받은 시각(fetchedAt). 프록시 캐시 때문에 같은 응답을 다시 받으면 건너뛴다.
        val now = data.fetchedAt
        val cur = data.arrivals.mapNotNull { a -> a.routeId?.let { SeenBus(it, a.carNo, a.isWaitingAtGarage) } }
        val before = lastSeen[stopId]
        if (before != null && before.first >= now) return
        lastSeen[stopId] = now to cur
        val prev = before ?: return
        val found = DepartureLearning.detect(prev.second, prev.first, cur, now)
        if (found.isEmpty()) return
        mutex.withLock {
            val list = load()
            for ((routeId, at) in found) {
                val time = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault())
                val day = dayKeyOf(time)
                val minute = time.hour * 60 + time.minute
                // 같은 노선의 같은 출발을 여러 정류장에서 본 경우 한 번만
                if (list.none { it.r == routeId && kotlin.math.abs(it.t - at) < 2 * 60_000L }) {
                    list += DepartureRecord(routeId, day, minute, at)
                }
            }
            val cutoff = System.currentTimeMillis() - DepartureLearning.KEEP_DAYS * 24 * 60 * 60_000L
            list.removeAll { it.t < cutoff }
            // 노선마다 최근 300개까지만
            val trimmed = list.groupBy { it.r }.values.flatMap { it.sortedBy { r -> r.t }.takeLast(300) }
            list.clear(); list.addAll(trimmed)
            withContext(Dispatchers.IO) { runCatching { file.writeText(json.encodeToString(list.toList())) } }
        }
    }

    /** 노선·요일 종류별 배운 출발 시각(하루 분) */
    suspend fun minutes(routeId: String, dayKey: String): List<Int> = mutex.withLock {
        val cutoff = System.currentTimeMillis() - DepartureLearning.KEEP_DAYS * 24 * 60 * 60_000L
        load().filter { it.r == routeId && it.d == dayKey && it.t >= cutoff }.map { it.m }
    }

    suspend fun clear() = mutex.withLock {
        records = mutableListOf()
        withContext(Dispatchers.IO) { file.delete() }
    }
}
