package com.daejeontransit.app.data.bus

import retrofit2.http.GET
import retrofit2.http.Query

interface BusApi {
    /** 정류소 ID(7자리)로 도착 예정 정보를 받는다. */
    @GET("arrivals")
    suspend fun arrivals(@Query("stopId") stopId: String): StopArrivals
}
