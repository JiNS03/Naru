package com.daejeontransit.app.data.directions

/** 탈것 구간 하나의 지금 운행 상태. [text] 는 화면에 그대로 쓰는 짧은 문구. */
data class LegStatus(val running: Boolean, val text: String)

/**
 * 경로의 탈것 구간마다 "지금 탈 수 있는지"를 알려 준다. 안드로이드 API를 쓰지 않는 순수 계산.
 * 판단 기준 시각은 그 정류장·역에 도착할 것으로 계산한 시각([Leg.Ride.readySec], 운행일 기준 초).
 * - 버스: 그 정류장 기준 첫차~막차 (기점 첫차·막차 + 기점에서 그 정류장까지 걸리는 시간)
 * - 지하철: 그 역의 실제 다음 열차 (시간표)
 */
object ServiceStatus {
    fun of(net: TransitNetwork, itinerary: Itinerary): List<LegStatus> =
        itinerary.legs.filterIsInstance<Leg.Ride>().map { of(net.patterns[it.pattern], it.boardIndex, it.readySec) }

    fun of(pattern: Pattern, boardIndex: Int, readySec: Int): LegStatus = when (pattern) {
        is Pattern.Bus -> {
            val off = pattern.cumSec[boardIndex]
            val first = pattern.firstSec + off
            val last = pattern.lastSec + off
            when {
                pattern.intervalSec <= 0 -> LegStatus(false, "운행 정보 없음")
                readySec > last -> LegStatus(false, "오늘 운행 종료 · 첫차 ${clock(first)}")
                readySec < first -> LegStatus(false, "운행 전 · 첫차 ${clock(first)}")
                else -> LegStatus(true, "운행 중 · 약 ${(pattern.intervalSec + 59) / 60}분 간격")
            }
        }
        is Pattern.Subway -> {
            val deps = pattern.departures[boardIndex]
            val next = deps.firstOrNull { it >= readySec }
            when {
                deps.isEmpty() -> LegStatus(false, "이 방향 열차 없음")
                next == null -> LegStatus(false, "오늘 운행 종료 · 첫차 ${clock(deps.first())}")
                readySec < deps.first() && next == deps.first() && deps.first() - readySec > 30 * 60 ->
                    LegStatus(false, "운행 전 · 첫차 ${clock(deps.first())}")
                else -> LegStatus(true, "${clock(next)} 열차")
            }
        }
    }

    /** 운행일 기준 초 → "HH:MM" (자정 넘으면 다시 00시부터) */
    fun clock(sec: Int): String {
        val m = Math.floorMod(sec / 60, 24 * 60)
        return "%02d:%02d".format(m / 60, m % 60)
    }
}
