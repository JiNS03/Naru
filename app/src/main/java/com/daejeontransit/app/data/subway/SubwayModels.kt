package com.daejeontransit.app.data.subway

import kotlinx.serialization.Serializable

/** 1호선 진행 방향. 반석 방향 / 판암 방향 두 가지뿐이다. */
enum class Direction(val label: String) {
    BANSEOK("반석 방향"),
    PANAM("판암 방향");

    val shortLabel: String get() = if (this == BANSEOK) "반석행" else "판암행"
}

/** 적용할 시간표 종류. */
enum class DayType(val key: String, val label: String) {
    WEEKDAY("weekday", "평일"),
    SATURDAY("saturday", "토요일"),
    HOLIDAY("holiday", "휴일"),
}

/** assets/subway_line1.json 의 형태. tools/timetable_to_json.py 가 만든다. */
@Serializable
data class TimetableFile(
    val version: String,
    val isSample: Boolean = false,
    val stations: List<String>,
    /** 역 이름 → day_type → 방향(BANSEOK/PANAM) → "HH:MM" 목록 */
    val timetables: Map<String, Map<String, Map<String, List<String>>>>,
)

@Serializable
data class HolidayFile(
    val note: String = "",
    val verified: Boolean = false,
    val dates: List<String>,
)

/** 한 번의 열차 출발. [minuteOfServiceDay]는 운행일 기준 분(자정 이후는 24*60 이상). */
data class Departure(
    val clock: String,
    val minuteOfServiceDay: Int,
)
