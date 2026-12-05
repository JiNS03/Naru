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
)
