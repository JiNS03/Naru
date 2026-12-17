package com.daejeontransit.app.data.bus

import com.daejeontransit.app.data.directions.PlaceResults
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

    /** 길찾기 도착지 장소 이름 검색 (대전 범위, 카카오 로컬 검색을 프록시가 대신 부른다) */
    @GET("places")
    suspend fun places(@Query("q") query: String): PlaceResults
}
