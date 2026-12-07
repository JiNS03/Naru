package com.daejeontransit.app.data.bus

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface BusApi {
    /** 정류장 번호(표지판 5자리 또는 정류소ID 7자리)로 도착 예정 정보를 받는다. */
    @GET("arrivals")
    suspend fun arrivals(@Query("stopId") stopId: String): StopArrivals

    /** 노선ID(8자리) 위를 운행 중인 버스 위치. */
    @GET("routes/{routeId}/buses")
    suspend fun routeBuses(@Path("routeId") routeId: String): RouteBuses
}
