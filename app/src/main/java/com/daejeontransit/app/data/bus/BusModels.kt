package com.daejeontransit.app.data.bus

import kotlinx.serialization.Serializable

/** 프록시(proxy/src/index.js)가 공공데이터 XML을 정리해서 돌려주는 JSON. */
@Serializable
data class StopArrivals(
    /** 요청한 번호. 5자리 표지판 번호 또는 7자리 정류소ID. */
    val stopId: String,
    val stopName: String? = null,
    /** 7자리 정류소ID (도착 예정 버스가 있을 때만). */
    val busNodeId: String? = null,
    /** 5자리 표지판 번호 (도착 예정 버스가 있을 때만). */
    val arsId: String? = null,
    /** 프록시가 원본을 받아 온 시각 (epoch millis). */
    val fetchedAt: Long,
    val arrivals: List<BusArrival>,
)

@Serializable
data class BusArrival(
    val routeNo: String,
    /** 노선ID 8자리. 노선 상세 화면으로 갈 때 쓴다. */
    val routeId: String? = null,
    /** 급행, 간선, 지선, 외곽, 마을, 첨단 */
    val routeType: String? = null,
    val destination: String? = null,
    /** 도착까지 남은 분. 원본에 없으면 null. */
    val minutes: Int? = null,
    /** 도착까지 남은 초. */
    val seconds: Int? = null,
    /** 남은 정류장 수. */
    val stopsAway: Int? = null,
    val carNo: String? = null,
    /** 상태 문구 (곧 도착, 출발, 교차로 통과, 진입 중, 차고지 대기 중). 몇 분 후 도착이면 null. */
    val message: String? = null,
    val isFirst: Boolean = false,
    val isLast: Boolean = false,
) {
    /** 차고지에서 출발을 기다리는 버스. 이때 원본의 남은 시간(분)은 실제 도착과 무관해서 보여 주지 않는다. */
    val isWaitingAtGarage: Boolean get() = message == WAITING_MESSAGE

    companion object {
        /** 프록시가 MSG_TP 07(차고지 운행대기중)을 바꿔 주는 문구. proxy/src/index.js 의 MESSAGE 와 같아야 한다. */
        const val WAITING_MESSAGE = "차고지 대기 중"
    }
}

/** 화면 정렬용: 오고 있는 버스를 빠른 순으로, 차고지 대기 버스는 그 뒤로. */
fun List<BusArrival>.sortedForDisplay(): List<BusArrival> =
    sortedWith(compareBy<BusArrival> { it.isWaitingAtGarage }.thenBy { it.seconds ?: (it.minutes ?: Int.MAX_VALUE / 60) * 60 })

/** 프록시 /routes/{노선ID}/buses 응답. */
@Serializable
data class RouteBuses(
    val routeId: String,
    val fetchedAt: Long,
    val buses: List<BusPosition>,
)

@Serializable
data class BusPosition(
    /** 버스가 마지막으로 지난(또는 서 있는) 정류소ID 7자리 */
    val nodeId: String,
    val arsId: String? = null,
    /** 0 상행, 1 하행 (원본 명세) */
    val dir: Int? = null,
    val plateNo: String? = null,
)

/**
 * 즐겨찾기의 노선 필터를 읽는다. 쉼표로 구분한 노선 번호("201") 또는 노선ID 8자리("30300054").
 * 비어 있으면 그 정류장의 모든 노선을 보여 준다. 노선ID는 번호가 같은 노선(급행1·마을1)을 구분할 때 쓴다.
 */
fun parseRouteFilter(filter: String): Set<String> = filter.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

fun BusArrival.matchesRouteFilter(keys: Set<String>): Boolean =
    keys.isEmpty() || routeNo in keys || (routeId != null && routeId in keys)
