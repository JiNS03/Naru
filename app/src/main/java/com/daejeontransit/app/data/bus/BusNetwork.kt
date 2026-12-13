package com.daejeontransit.app.data.bus

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.FileNotFoundException
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 앱에 내장한 대전 버스 노선·정류장 목록 (assets/bus_network.json).
 * tools/fetch_bus_network.ps1 → tools/bus_network_to_json.py 로 만든다.
 *
 * 대전 API에는 정류장 이름 검색이 없고 전체 목록은 수백 페이지라, 프록시가 매번 받는 대신 앱에 넣어 기기에서 찾는다.
 * 좌표도 기기에 있으므로 "내 주변" 계산에 위치를 서버로 보내지 않는다.
 */
@Serializable
data class BusNetworkFile(
    val version: String,
    val routes: List<BusRoute>,
    val stops: List<BusStop>,
    /** 노선ID → 경유 정류소ID(7자리) 순서 */
    val routeStops: Map<String, List<String>>,
)

@Serializable
data class BusRoute(
    val id: String,
    val no: String,
    val type: String? = null,
    val start: String? = null,
    val turn: String? = null,
    val end: String? = null,
    /** routeStops 에서 반환 정류장 위치. 그 앞은 기점→반환점, 뒤는 반환점→종점. */
    val turnIndex: Int? = null,
    /** 평일 배차 간격(분) */
    val interval: Int? = null,
    val first: String? = null,
    val last: String? = null,
    /** 요일별 기점 첫차·막차·배차 간격. 키는 DayType.key (weekday, saturday, holiday). */
    val schedule: Map<String, DaySchedule> = emptyMap(),
    /** 대전시 운행시간표의 노선 유형 (급행, 도시형, 외곽). bus_timetable.json 에서 채운다. */
    val category: String? = null,
    /** 운행시간표의 차량 메모 (예: "저상 9대 순환") */
    val vehicleNote: String? = null,
    /** 운행시간표 시행일 (예: "2026.04.25") */
    val timetableDate: String? = null,
) {
    /** "급행1", "102" 처럼 화면에 보일 이름. 급행·첨단은 번호 앞에 붙여 구분한다. */
    val displayName: String get() = if (type == "급행" || type == "첨단") "$type$no" else no
}

/**
 * 요일 하나의 운행 정보 ("05:45" ~ "22:30", 8분 간격).
 * [departures] 가 있으면 대전시 운행시간표의 회차별 출발 시각이고, 없으면 첫차·막차 사이를 간격으로 추정한다.
 */
@Serializable
data class DaySchedule(
    /** 기점 첫차·막차 */
    val first: String,
    val last: String,
    val interval: Int,
    /** 회차지(반환점) 첫차·막차. 원본에 없으면 null */
    val turnFirst: String? = null,
    val turnLast: String? = null,
    /** 공식 기점 출발 시각(하루 분, 오름차순, 자정을 넘으면 24*60 이상). 비어 있으면 간격으로 추정 */
    val departures: List<Int> = emptyList(),
    /** 공식 회차지 출발 시각. 비어 있으면 간격으로 추정 */
    val turnDepartures: List<Int> = emptyList(),
)

/** assets/bus_timetable.json — 대전시 시내버스 운행시간표(xlsx)를 tools/bus_timetable_to_json.py 로 바꾼 것. */
@Serializable
data class BusTimetableFile(
    val version: String,
    val routes: Map<String, OfficialRoute> = emptyMap(),
)

@Serializable
data class OfficialRoute(
    val name: String? = null,
    val category: String? = null,
    val note: String? = null,
    val effective: String? = null,
    val days: Map<String, OfficialDay> = emptyMap(),
)

@Serializable
data class OfficialDay(
    val first: String,
    val last: String,
    val interval: Int = 0,
    val turnFirst: String? = null,
    val turnLast: String? = null,
    val origin: List<Int> = emptyList(),
    val turn: List<Int> = emptyList(),
)

@Serializable
data class BusStop(
    /** 정류소ID 7자리 */
    val node: String,
    /** 표지판 번호 5자리 */
    val ars: String? = null,
    val name: String,
    val lat: Double? = null,
    val lng: Double? = null,
    val routes: List<String> = emptyList(),
) {
    /** 프록시에 넘길 번호. 표지판 번호가 있으면 그걸 쓴다. */
    val queryId: String get() = ars ?: node
}

/** 순수 계산. 안드로이드 API를 쓰지 않아 단위 테스트가 쉽다. */
object BusNetworkMath {
    /**
     * 차고지에서 대기 중인 버스가 기점을 떠날 것으로 보이는 시각(하루 분, 자정을 넘으면 24*60 이상).
     * 원본 API에는 실제 출발 시각이 없어서, 첫차부터 배차 간격대로 출발한다고 보고 [nowMinute] 이후 첫 출발을 고른다.
     * 막차가 지났으면 null. 막차가 첫차보다 이르면(자정 넘는 막차) 다음 날로 본다.
     */
    fun nextOriginDeparture(day: DaySchedule, nowMinute: Int): Int? {
        if (day.departures.isNotEmpty()) {
            val d = day.departures
            return d.firstOrNull { it >= serviceNow(nowMinute, d.first(), d.last()) }
        }
        val first = clockToMinute(day.first) ?: return null
        var last = clockToMinute(day.last) ?: return null
        if (day.interval <= 0) return null
        if (last < first) last += 24 * 60
        // 새벽(첫차 전, 자정 넘는 막차 시간대)은 전날 운행의 연장으로 본다.
        val now = if (nowMinute < first && nowMinute + 24 * 60 <= last) nowMinute + 24 * 60 else nowMinute
        if (now <= first) return first
        if (now > last) return null
        val steps = (now - first + day.interval - 1) / day.interval
        return (first + steps * day.interval).coerceAtMost(last)
    }

    /**
     * 차고지 대기 버스 표시 문구 (크게, 작게). 예: ("14:20 출발", "차고지 대기 · 배차 간격 기준 예상")
     * [dayKey] 는 DayType.key. 그 요일 시간표가 없으면 평일 시간표를 쓴다.
     * [learned] 는 이 휴대폰에 기록된 실제 출발 시각(하루 분, 같은 요일 종류). 있으면 그 회차는 기록을 따른다.
     */
    fun waitingLabel(route: BusRoute?, dayKey: String, nowMinute: Int, learned: List<Int> = emptyList()): Pair<String, String> {
        val day = route?.schedule?.get(dayKey) ?: route?.schedule?.get("weekday")
            ?: return "대기 중" to "차고지 대기 · 출발 시각 정보 없음"
        val (next, fromRecord) = nextLearnedDeparture(day, nowMinute, learned)
            ?: return "대기 중" to "차고지 대기 · 오늘 운행 시간이 끝났어요"
        val m = ((next % (24 * 60)) + 24 * 60) % (24 * 60)
        return "%02d:%02d 출발".format(m / 60, m % 60) to when {
            fromRecord -> "차고지 대기 · 실제 출발 기록 기준"
            day.departures.isNotEmpty() -> "차고지 대기 · 공식 시간표 기준"
            else -> "차고지 대기 · 배차 간격 기준 예상"
        }
    }

    /** [nowMinute] 이후 첫 출발 (기록으로 고친 시간표 기준). 두 번째 값은 기록으로 고친 회차인지. 막차가 지났으면 null. */
    fun nextLearnedDeparture(day: DaySchedule, nowMinute: Int, learned: List<Int>): Pair<Int, Boolean>? {
        if (learned.isEmpty()) return nextOriginDeparture(day, nowMinute)?.let { it to false }
        val slots = DepartureLearning.adjust(originTimes(day), learned, day.interval)
        if (slots.isEmpty()) return null
        val now = serviceNow(nowMinute, slots.first().first, slots.last().first)
        return slots.firstOrNull { it.first >= now }
    }

    /** 기점 출발 시각 목록: 공식 시간표가 있으면 그것, 없으면 첫차~막차를 간격으로 나눈 추정. */
    fun originTimes(day: DaySchedule): List<Int> =
        day.departures.ifEmpty { departureTimes(day.first, day.last, day.interval) }

    /** 회차지 출발 시각 목록. 회차지 첫차·막차도 없으면 빈 목록. */
    fun turnTimes(day: DaySchedule): List<Int> = day.turnDepartures.ifEmpty {
        val f = day.turnFirst
        val l = day.turnLast
        if (f != null && l != null) departureTimes(f, l, day.interval) else emptyList()
    }

    /** 새벽(첫차 전, 자정 넘는 막차 시간대)은 전날 운행의 연장으로 본다. */
    private fun serviceNow(nowMinute: Int, first: Int, last: Int): Int =
        if (nowMinute < first && nowMinute + 24 * 60 <= last) nowMinute + 24 * 60 else nowMinute

    /**
     * 노선에 운행시간표를 합친다. 시간표에 있는 요일은 공식 값으로 바꾸고, 없는 요일은 그대로 둔다.
     * 시각 목록은 오름차순이고 0~30시 안일 때만 쓴다 (형식이 틀리면 간격 추정으로 돌아간다).
     */
    fun withOfficial(route: BusRoute, official: OfficialRoute?): BusRoute {
        if (official == null || official.days.isEmpty()) return route
        val days = route.schedule.toMutableMap()
        for ((key, d) in official.days) {
            if (clockToMinute(d.first) == null || clockToMinute(d.last) == null) continue
            val old = days[key]
            val turnOk = d.turnFirst?.let(::clockToMinute) != null && d.turnLast?.let(::clockToMinute) != null
            days[key] = DaySchedule(
                first = d.first,
                last = d.last,
                interval = d.interval.takeIf { it in 1..240 } ?: old?.interval ?: 0,
                turnFirst = if (turnOk) d.turnFirst else old?.turnFirst,
                turnLast = if (turnOk) d.turnLast else old?.turnLast,
                departures = validTimes(d.origin),
                turnDepartures = if (turnOk) validTimes(d.turn) else emptyList(),
            )
        }
        val weekday = days["weekday"]
        return route.copy(
            schedule = days,
            first = weekday?.first ?: route.first,
            last = weekday?.last ?: route.last,
            interval = weekday?.interval?.takeIf { it > 0 } ?: route.interval,
            category = official.category ?: route.category,
            vehicleNote = official.note ?: route.vehicleNote,
            timetableDate = official.effective ?: route.timetableDate,
        )
    }

    private fun validTimes(t: List<Int>): List<Int> =
        if (t.all { it in 0..(30 * 60) } && t.zipWithNext().all { (a, b) -> a < b }) t else emptyList()

    /**
     * 첫차부터 배차 간격마다, 막차까지 출발 시각(하루 분). 막차는 간격에 딱 맞지 않아도 넣는다.
     * 막차가 첫차보다 이르면 자정을 넘긴 것으로 보고 24*60 을 더한다. 형식이 틀리면 빈 목록.
     */
    fun departureTimes(first: String, last: String, interval: Int): List<Int> {
        val f = clockToMinute(first) ?: return emptyList()
        var l = clockToMinute(last) ?: return emptyList()
        if (interval <= 0) return listOf(f)
        if (l < f) l += 24 * 60
        val out = generateSequence(f) { it + interval }.takeWhile { it <= l }.toMutableList()
        if (out.last() != l) out += l
        return out
    }

    fun minuteToClock(minute: Int): String {
        val m = ((minute % (24 * 60)) + 24 * 60) % (24 * 60)
        return "%02d:%02d".format(m / 60, m % 60)
    }

    fun clockToMinute(clock: String): Int? {
        val parts = clock.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return if (h in 0..24 && m in 0..59) h * 60 + m else null
    }

    private const val EARTH_RADIUS_M = 6_371_000.0

    /** 두 좌표 사이 거리(m), 하버사인 공식. */
    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return 2 * EARTH_RADIUS_M * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    /** [radiusMeters] 안 정류장을 가까운 순으로. 좌표 없는 정류장은 뺀다. */
    fun nearby(stops: List<BusStop>, lat: Double, lng: Double, radiusMeters: Double): List<Pair<BusStop, Int>> =
        stops.mapNotNull { s ->
            val sLat = s.lat ?: return@mapNotNull null
            val sLng = s.lng ?: return@mapNotNull null
            val d = distanceMeters(lat, lng, sLat, sLng)
            if (d <= radiusMeters) s to d.toInt() else null
        }.sortedBy { it.second }

    /**
     * 이름 검색. 공백을 무시하고 포함 여부로 찾으며, 이름이 검색어로 시작하는 것을 먼저 보여 준다.
     * 5자리 숫자면 표지판 번호로도 찾는다.
     */
    fun search(stops: List<BusStop>, query: String, limit: Int = 30): List<BusStop> {
        val q = query.replace(" ", "")
        if (q.isEmpty()) return emptyList()
        return stops.asSequence()
            .filter { it.name.replace(" ", "").contains(q) || it.ars == q || it.node == q }
            .sortedWith(compareBy<BusStop> { !it.name.replace(" ", "").startsWith(q) }.thenBy { it.name.length }.thenBy { it.name })
            .take(limit)
            .toList()
    }

    /**
     * 버스 번호 검색. "201", "급행1", "급행" 처럼 넣는다. 번호가 똑같은 노선, 번호로 시작하는 노선, 번호를 포함하는 노선 순.
     */
    fun searchRoutes(routes: List<BusRoute>, query: String, limit: Int = 20): List<BusRoute> {
        val q = query.replace(" ", "").removeSuffix("번")
        if (q.isEmpty()) return emptyList()
        fun rank(r: BusRoute): Int? = when {
            r.no == q || r.displayName == q -> 0
            r.no.startsWith(q) || r.displayName.startsWith(q) -> 1
            r.no.contains(q) || r.displayName.contains(q) || r.type == q -> 2
            else -> null
        }
        return routes.mapNotNull { r -> rank(r)?.let { r to it } }
            .sortedWith(compareBy<Pair<BusRoute, Int>> { it.second }.thenBy { it.first.no.length }.thenBy { it.first.displayName })
            .take(limit)
            .map { it.first }
    }

    /**
     * 노선을 방향 둘로 나눈다. 반환점이 있으면 [기점…반환점], [반환점…종점]. 없으면 전체 하나.
     */
    fun directions(route: BusRoute, stops: List<String>): List<List<String>> {
        val t = route.turnIndex
        return if (t == null || t <= 0 || t >= stops.lastIndex) listOf(stops)
        else listOf(stops.subList(0, t + 1), stops.subList(t, stops.size))
    }

    /**
     * 운행 중인 버스를 방향별로 나눠, 방향마다 "버스가 있는 정류소ID" 집합을 돌려준다.
     * 정류소가 한 방향에만 있으면 그 방향, 양쪽에 다 있으면(반환점, 기점=종점) 원본 DIR(0 상행, 1 하행)로 정한다.
     */
    fun busesByDirection(directions: List<List<String>>, buses: List<BusPosition>): List<Set<String>> {
        val sets = directions.map { it.toHashSet() }
        val out = directions.map { mutableSetOf<String>() }
        for (b in buses) {
            val hits = sets.indices.filter { b.nodeId in sets[it] }
            val idx = when {
                hits.isEmpty() -> null
                hits.size == 1 -> hits[0]
                else -> (b.dir ?: 0).coerceIn(0, directions.lastIndex)
            }
            if (idx != null) out[idx] += b.nodeId
        }
        return out
    }
}

/** assets/bus_network.json 을 읽는다. 파일이 없으면 [isAvailable] 이 false 다. */
class BusNetworkRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var loaded = false
    private var file: BusNetworkFile? = null
    private var stopByNode: Map<String, BusStop> = emptyMap()
    private var stopByArs: Map<String, BusStop> = emptyMap()
    private var routeById: Map<String, BusRoute> = emptyMap()
    private var timetableVersion: String? = null

    private suspend fun load(): BusNetworkFile? = mutex.withLock {
        if (!loaded) {
            file = withContext(Dispatchers.IO) {
                val net = try {
                    context.assets.open(ASSET).use { json.decodeFromString<BusNetworkFile>(it.readBytes().decodeToString()) }
                } catch (e: FileNotFoundException) {
                    null
                }
                // 운행시간표가 있으면 노선마다 공식 출발 시각을 합친다. 없거나 읽지 못하면 간격 추정 그대로.
                val official = runCatching {
                    context.assets.open(TIMETABLE_ASSET).use { json.decodeFromString<BusTimetableFile>(it.readBytes().decodeToString()) }
                }.getOrNull()
                timetableVersion = official?.version
                if (net != null && official != null) net.copy(routes = net.routes.map { BusNetworkMath.withOfficial(it, official.routes[it.id]) })
                else net
            }
            file?.let { f ->
                stopByNode = f.stops.associateBy { it.node }
                stopByArs = f.stops.filter { it.ars != null }.associateBy { it.ars!! }
                routeById = f.routes.associateBy { it.id }
            }
            loaded = true
        }
        file
    }

    suspend fun isAvailable(): Boolean = load() != null

    suspend fun version(): String? = load()?.version

    /** 합쳐진 운행시간표 판 (예: "2026-12-04"). 없으면 null */
    suspend fun timetableVersion(): String? {
        load()
        return timetableVersion
    }

    suspend fun stops(): List<BusStop> = load()?.stops.orEmpty()

    suspend fun search(query: String, limit: Int = 30): List<BusStop> =
        withContext(Dispatchers.Default) { BusNetworkMath.search(stops(), query, limit) }

    /** 5자리 표지판 번호나 7자리 정류소ID로 찾는다. */
    suspend fun stop(id: String): BusStop? {
        load()
        return stopByArs[id] ?: stopByNode[id]
    }

    suspend fun searchRoutes(query: String, limit: Int = 20): List<BusRoute> =
        withContext(Dispatchers.Default) { BusNetworkMath.searchRoutes(load()?.routes.orEmpty(), query, limit) }

    suspend fun route(id: String): BusRoute? {
        load()
        return routeById[id]
    }

    suspend fun routes(): List<BusRoute> = load()?.routes.orEmpty()

    /** 노선의 경유 정류소ID(7자리) 순서 */
    suspend fun routeStopIds(id: String): List<String> = load()?.routeStops?.get(id).orEmpty()

    suspend fun routeStops(id: String): List<BusStop> {
        val f = load() ?: return emptyList()
        return f.routeStops[id].orEmpty().mapNotNull { stopByNode[it] }
    }

    suspend fun nearby(lat: Double, lng: Double, radiusMeters: Double): List<Pair<BusStop, Int>> =
        withContext(Dispatchers.Default) { BusNetworkMath.nearby(stops(), lat, lng, radiusMeters) }

    companion object {
        const val ASSET = "bus_network.json"
        const val TIMETABLE_ASSET = "bus_timetable.json"
    }
}
