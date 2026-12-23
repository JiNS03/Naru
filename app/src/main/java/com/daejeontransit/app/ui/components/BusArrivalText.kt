package com.daejeontransit.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.daejeontransit.app.data.bus.BusArrival
import com.daejeontransit.app.data.bus.BusEtaMath
import com.daejeontransit.app.data.bus.BusNetworkMath
import com.daejeontransit.app.data.bus.BusRoute
import com.daejeontransit.app.data.subway.DayType
import com.daejeontransit.app.transitApp
import java.time.LocalDateTime

/**
 * 버스 도착 한 건을 화면에 쓸 문구로 바꾼 것.
 * 차고지 대기 버스는 원본의 남은 시간이 의미 없어서 대신 기점 출발 예정 시각을 보여 준다.
 */
data class BusArrivalText(
    /** 큰 글씨: "3분", "곧 도착", "14:20 출발" */
    val big: String,
    /** 작은 글씨에 덧붙일 상태: "차고지 대기 · 배차 간격 기준 예상", "진입 중" 등 */
    val note: String?,
    val urgent: Boolean,
    /** 화면 읽기용: "3분 후 도착", "차고지 대기, 14:20 출발 예정" */
    val spoken: String,
)

/** 크게 보여 줄 상태 문구. 이 상태면 남은 시간 대신 문구를 크게 쓴다. */
private val ARRIVING_MESSAGES = setOf("곧 도착", "진입 중")

/**
 * [elapsedSec]: 프록시가 정보를 받아 온 뒤 지난 초. 남은 시간을 매초 줄여서 보여 주는 데 쓴다.
 * 3분 미만은 "2분 10초"처럼 초까지, 1분 미만은 "곧 도착".
 */
fun busArrivalText(
    a: BusArrival,
    route: BusRoute?,
    dayKey: String,
    nowMinute: Int,
    elapsedSec: Long = 0,
    learned: List<Int> = emptyList(),
    /** 이 노선이 이 정류장을 지나는 자리 (기점부터 걸리는 시간). 있으면 출발 전 버스의 도착 예상을 붙인다. */
    offsets: List<BusEtaMath.Offset> = emptyList(),
): BusArrivalText {
    if (a.isWaitingAtGarage) {
        val (big, note) = BusNetworkMath.waitingLabel(route, dayKey, nowMinute, learned)
        // 기점 출발 + 이 정류장까지 걸리는 시간 = 여기 도착 예상 (작게)
        val eta = BusNetworkMath.waitingDeparture(route, dayKey, nowMinute, learned)?.let { dep ->
            BusEtaMath.pick(offsets, a.destination)?.takeIf { BusEtaMath.worthShowing(it) }?.let { BusEtaMath.arriveMinute(dep, it) }
        }
        val etaText = eta?.let { "이 정류장 ${BusNetworkMath.minuteToClock(it)}쯤 도착" }
        val spoken = (if (big.endsWith("출발")) "차고지 대기, ${big.removeSuffix(" 출발")} 출발 예정" else note) +
            (eta?.let { ", 이 정류장에는 약 ${BusNetworkMath.minuteToClock(it)} 도착 예정" } ?: "")
        // 작은 글은 짧게: 도착 예상이 있으면 "이 정류장 18:47쯤 도착 · 차고지 대기", 없으면 출발 시각의 근거까지
        val small = if (etaText != null) "$etaText · 차고지 대기" else note
        return BusArrivalText(big, small, urgent = false, spoken = spoken)
    }
    a.message?.takeIf { it in ARRIVING_MESSAGES }?.let { msg ->
        return BusArrivalText(msg, null, urgent = true, spoken = msg)
    }
    val total = a.seconds?.toLong() ?: a.minutes?.let { it * 60L }
        ?: return BusArrivalText(a.message ?: "-", null, urgent = false, spoken = a.message ?: "도착 정보 없음")
    val left = (total - elapsedSec.coerceAtLeast(0)).coerceAtLeast(0)
    return when {
        left < 60 -> BusArrivalText("곧 도착", a.message, urgent = true, spoken = "곧 도착")
        left < 180 -> BusArrivalText("${left / 60}분 ${left % 60}초", a.message, urgent = true, spoken = "${left / 60}분 ${left % 60}초 후 도착")
        else -> {
            val m = (left + 59) / 60
            BusArrivalText("${m}분", a.message, urgent = false, spoken = "${m}분 후 도착")
        }
    }
}

/** 도착 목록에 나온 노선들의 시간표(내장 데이터)와 오늘의 요일 종류. 차고지 대기 버스 표시용. */
class RouteClock(
    val routes: Map<String, BusRoute>,
    val dayKey: String,
    /** 노선ID → 이 휴대폰에 기록된 오늘 요일 종류의 실제 출발 시각(하루 분) */
    val learned: Map<String, List<Int>> = emptyMap(),
    /** 노선ID → 이 정류장을 지나는 자리 (출발 전 버스 도착 예상용) */
    val offsets: Map<String, List<BusEtaMath.Offset>> = emptyMap(),
) {
    /** [fetchedAt]: 프록시가 원본을 받아 온 시각(epoch ms). 지난 만큼 남은 시간을 줄인다. */
    fun text(a: BusArrival, fetchedAt: Long? = null, now: LocalDateTime = LocalDateTime.now()): BusArrivalText {
        val elapsed = fetchedAt?.let { (System.currentTimeMillis() - it) / 1000 } ?: 0L
        return busArrivalText(
            a, a.routeId?.let { routes[it] }, dayKey, now.hour * 60 + now.minute, elapsed,
            a.routeId?.let { learned[it] }.orEmpty(), a.routeId?.let { offsets[it] }.orEmpty(),
        )
    }
}

@Composable
fun rememberRouteClock(routeIds: Collection<String?>, stopId: String? = null): RouteClock {
    val app = LocalContext.current.transitApp
    val ids = routeIds.filterNotNull().toSet()
    var clock by remember { mutableStateOf(RouteClock(emptyMap(), DayType.WEEKDAY.key)) }
    LaunchedEffect(ids, stopId) {
        val day = app.timetables.dayTypeFor(LocalDateTime.now()).key
        val routes = ids.mapNotNull { id -> app.busNetwork.route(id)?.let { id to it } }.toMap()
        val learned = ids.associateWith { app.departures.minutes(it, day) }.filterValues { it.isNotEmpty() }
        val offsets = if (stopId == null) emptyMap()
        else ids.associateWith { runCatching { app.eta.offsets(it, stopId) }.getOrDefault(emptyList()) }.filterValues { it.isNotEmpty() }
        clock = RouteClock(routes, day, learned, offsets)
    }
    return clock
}
