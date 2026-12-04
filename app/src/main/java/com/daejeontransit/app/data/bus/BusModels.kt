package com.daejeontransit.app.data.bus

import kotlinx.serialization.Serializable

/** 프록시(proxy/worker.js)가 공공데이터 XML을 정리해서 돌려주는 JSON. */
@Serializable
data class StopArrivals(
    val stopId: String,
    val stopName: String? = null,
    /** 프록시가 원본을 받아 온 시각 (epoch millis). */
    val fetchedAt: Long,
    val arrivals: List<BusArrival>,
)

@Serializable
data class BusArrival(
    val routeNo: String,
    val destination: String? = null,
    /** 도착까지 남은 분. 원본에 없으면 null. */
    val minutes: Int? = null,
    /** 남은 정류장 수. */
    val stopsAway: Int? = null,
    val carNo: String? = null,
    /** 원본이 주는 상태 문구(예: 곧 도착, 출발 대기). */
    val message: String? = null,
    val isLast: Boolean = false,
)
