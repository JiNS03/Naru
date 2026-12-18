package com.daejeontransit.app.data.bus

import com.daejeontransit.app.data.directions.DirectionsRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 아직 기점(차고지)을 떠나지 않은 버스가 이 정류장에 언제 올지 예상한다.
 * 기점 출발 시각(공식 시간표 또는 실제 출발 기록) + 기점부터 이 정류장까지 걸리는 시간(길찾기 데이터의 노선별 누적 시간).
 * 교통 상황에 따라 달라서 화면에는 '약'을 붙여 작게 쓴다.
 */
object BusEtaMath {
    /** 노선 위 한 자리: 이 정류장을 지나는 방향의 끝 정류장 이름과 기점부터 걸리는 초 */
    data class Offset(val towards: String?, val seconds: Int)

    /**
     * [node] 정류장이 노선([stopIds] 순서)에 나오는 자리마다 [Offset]. 반환점이 있는 노선은 같은 정류장을 두 번 지날 수 있다.
     * [cumSec] 는 [stopIds] 와 길이가 같아야 한다 (다르면 빈 목록).
     */
    fun offsets(route: BusRoute, stopIds: List<String>, cumSec: List<Int>, node: String, nameOf: (String) -> String?): List<Offset> {
        if (stopIds.isEmpty() || cumSec.size != stopIds.size) return emptyList()
        val turn = route.turnIndex?.takeIf { it in 1 until stopIds.lastIndex }
        return stopIds.indices.filter { stopIds[it] == node }.map { i ->
            val legEnd = if (turn != null && i <= turn) turn else stopIds.lastIndex
            Offset(nameOf(stopIds[legEnd]), cumSec[i])
        }
    }

    /** 버스의 방면([destination])과 맞는 자리. 못 고르면 앞쪽(기점에 가까운) 자리. */
    fun pick(offsets: List<Offset>, destination: String?): Offset? {
        if (offsets.size <= 1) return offsets.firstOrNull()
        val d = norm(destination)
        if (d.isNotEmpty()) offsets.firstOrNull { o -> norm(o.towards).let { it.isNotEmpty() && (it.contains(d) || d.contains(it)) } }?.let { return it }
        return offsets.first()
    }

    /** 기점 출발 [departMinute](하루 분)에 [offset] 을 더한 이 정류장 도착 예상 (하루 분, 반올림) */
    fun arriveMinute(departMinute: Int, offset: Offset): Int = departMinute + (offset.seconds + 30) / 60

    /** 보여 줄 만한 도착 예상인지: 기점 그 자체(출발 시각과 같음)면 겹치니 뺀다 */
    fun worthShowing(offset: Offset): Boolean = offset.seconds >= 60

    private fun norm(s: String?): String = (s ?: "").replace(Regex("""[\s()·.]|종점|기점|정류장|정류소"""), "")
}

/** 노선·정류장마다 [BusEtaMath.offsets] 를 한 번만 계산해 둔다 */
class BusEta(private val network: BusNetworkRepository, private val directions: DirectionsRepository) {
    private val mutex = Mutex()
    private val cache = HashMap<Pair<String, String>, List<BusEtaMath.Offset>>()

    /** [routeId] 노선이 [stopId](5자리 표지판 번호 또는 7자리 정류소ID) 정류장을 지나는 자리들. 데이터가 없으면 빈 목록. */
    suspend fun offsets(routeId: String, stopId: String): List<BusEtaMath.Offset> {
        val node = if (stopId.length == 7) stopId else network.stop(stopId)?.node ?: return emptyList()
        val key = routeId to node
        mutex.withLock { cache[key]?.let { return it } }
        val route = network.route(routeId) ?: return emptyList()
        val stops = network.routeStopIds(routeId)
        val cum = directions.routeTimes(routeId) ?: return emptyList()
        val names = network.routeStops(routeId).associate { it.node to it.name }
        val result = BusEtaMath.offsets(route, stops, cum, node) { id -> names[id] }
        mutex.withLock { cache[key] = result }
        return result
    }
}
