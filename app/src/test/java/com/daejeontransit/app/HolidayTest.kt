package com.daejeontransit.app

import com.daejeontransit.app.data.subway.DayType
import com.daejeontransit.app.data.subway.TimetableEngine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class HolidayTest {
    /** 실제 앱에 들어가는 holidays.json. 단위 테스트는 app 모듈 폴더에서 돈다. */
    private val assetHolidays: Set<LocalDate> by lazy {
        val file = listOf("src/main/assets/holidays.json", "app/src/main/assets/holidays.json")
            .map(::File).first { it.exists() }
        Json.parseToJsonElement(file.readText()).jsonObject.getValue("dates").jsonArray
            .map { LocalDate.parse(it.jsonPrimitive.content) }.toSet()
    }

    private fun d(s: String) = LocalDate.parse(s)

    @Test fun `대체공휴일 2026-03-02 월요일은 휴일 시간표`() {
        assertEquals(DayType.WEEKDAY, TimetableEngine.dayType(d("2026-03-02"), emptySet()))
        assertEquals(DayType.HOLIDAY, TimetableEngine.dayType(d("2026-03-02"), setOf(d("2026-03-02"))))
        assertEquals(DayType.HOLIDAY, TimetableEngine.dayType(d("2026-03-02"), assetHolidays))
    }

    @Test fun `선거일 2026-06-03 수요일은 휴일 시간표`() {
        assertEquals(DayType.WEEKDAY, TimetableEngine.dayType(d("2026-06-03"), emptySet()))
        assertEquals(DayType.HOLIDAY, TimetableEngine.dayType(d("2026-06-03"), assetHolidays))
    }

    @Test fun `2027 설 연휴 2월 6일부터 9일까지 모두 휴일 시간표`() {
        // 2/6 토요일도 공휴일이면 토요일이 아니라 휴일 시간표
        assertEquals(DayType.SATURDAY, TimetableEngine.dayType(d("2027-02-06"), emptySet()))
        listOf("2027-02-06", "2027-02-07", "2027-02-08", "2027-02-09").forEach {
            assertEquals(it, DayType.HOLIDAY, TimetableEngine.dayType(d(it), assetHolidays))
        }
        assertEquals(DayType.WEEKDAY, TimetableEngine.dayType(d("2027-02-10"), assetHolidays))
    }

    @Test fun `제헌절 대체공휴일 2027-07-19 월요일은 휴일 시간표`() {
        assertEquals(DayType.WEEKDAY, TimetableEngine.dayType(d("2027-07-19"), emptySet()))
        assertEquals(DayType.HOLIDAY, TimetableEngine.dayType(d("2027-07-19"), assetHolidays))
        // 제헌절 당일(토요일)도 휴일 시간표
        assertEquals(DayType.HOLIDAY, TimetableEngine.dayType(d("2027-07-17"), assetHolidays))
    }

    @Test fun `missingHolidayYears 는 올해와 내년 중 빠진 해를 돌려준다`() {
        val today = d("2026-12-05")
        assertEquals(emptyList<Int>(), TimetableEngine.missingHolidayYears(setOf(d("2026-01-01"), d("2027-01-01")), today))
        assertEquals(listOf(2027), TimetableEngine.missingHolidayYears(setOf(d("2026-01-01")), today))
        assertEquals(listOf(2026, 2027), TimetableEngine.missingHolidayYears(emptySet(), today))
        // 지난해 자료만 있으면 둘 다 빠진 것
        assertEquals(listOf(2026, 2027), TimetableEngine.missingHolidayYears(setOf(d("2025-12-25")), today))
    }

    @Test fun `실제 holidays json 은 2026 2027 을 모두 담는다`() {
        assertEquals(emptyList<Int>(), TimetableEngine.missingHolidayYears(assetHolidays, d("2026-12-05")))
        assertEquals(listOf(2028), TimetableEngine.missingHolidayYears(assetHolidays, d("2027-06-01")))
    }

    @Test fun `실제 holidays json 에 검토 대상 날짜가 들어 있다`() {
        val expected = listOf(
            "2026-03-02", "2026-06-03", "2026-05-01", "2026-07-17",
            "2027-02-06", "2027-02-07", "2027-02-08", "2027-02-09",
            "2027-07-17", "2027-07-19",
        ).map(::d)
        val missing = expected.filter { it !in assetHolidays }
        assertTrue("holidays.json 에 빠진 날짜: $missing", missing.isEmpty())
    }
}
