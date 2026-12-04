package com.daejeontransit.app

import com.daejeontransit.app.data.fav.FavGroup
import com.daejeontransit.app.data.subway.DayType
import com.daejeontransit.app.data.subway.TimetableEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class TimetableEngineTest {
    private val deps = TimetableEngine.toDepartures(listOf("23:40", "05:38", "23:52", "00:04", "23:15", "23:23"))

    @Test fun `자정 넘은 막차는 운행일 끝으로 정렬된다`() {
        assertEquals(listOf("05:38", "23:15", "23:23", "23:40", "23:52", "00:04"), deps.map { it.clock })
        assertEquals("00:04", TimetableEngine.lastTrain(deps)?.clock)
    }

    @Test fun `새벽 1시는 전날 운행일이다`() {
        val t = LocalDateTime.of(2026, 12, 5, 1, 0)
        assertEquals(LocalDate.of(2026, 12, 4), TimetableEngine.serviceDate(t))
        assertEquals(25 * 60, TimetableEngine.minuteOfServiceDay(t))
    }

    @Test fun `다음 열차와 남은 분`() {
        val now = LocalDateTime.of(2026, 12, 4, 23, 12)
        val next = TimetableEngine.upcoming(deps, now, 2)
        assertEquals(listOf("23:15", "23:23"), next.map { it.clock })
        assertEquals(3, TimetableEngine.minutesUntil(next[0], now))
    }

    @Test fun `도보 시간을 넣으면 못 타는 열차는 건너뛴다`() {
        val now = LocalDateTime.of(2026, 12, 4, 23, 12)
        val c = TimetableEngine.firstCatchable(deps, now, walkMinutes = 4)
        assertEquals("23:23", c?.clock)
        assertEquals(7, TimetableEngine.minutesUntilLeave(c!!, now, 4))
    }

    @Test fun `자정 이후에도 막차까지 계산한다`() {
        val now = LocalDateTime.of(2026, 12, 5, 0, 1)
        assertEquals(listOf("00:04"), TimetableEngine.upcoming(deps, now).map { it.clock })
        assertEquals(3, TimetableEngine.minutesUntil(deps.last(), now))
    }

    @Test fun `막차가 떠나면 다음 열차가 없다`() {
        assertTrue(TimetableEngine.upcoming(deps, LocalDateTime.of(2026, 12, 5, 0, 10)).isEmpty())
        assertNull(TimetableEngine.firstCatchable(deps, LocalDateTime.of(2026, 12, 5, 0, 2), 5))
    }

    @Test fun `요일과 공휴일로 시간표 종류를 고른다`() {
        val holidays = setOf(LocalDate.of(2026, 12, 25))
        assertEquals(DayType.WEEKDAY, TimetableEngine.dayType(LocalDate.of(2026, 12, 4), holidays))
        assertEquals(DayType.SATURDAY, TimetableEngine.dayType(LocalDate.of(2026, 12, 5), holidays))
        assertEquals(DayType.HOLIDAY, TimetableEngine.dayType(LocalDate.of(2026, 12, 6), holidays))
        assertEquals(DayType.HOLIDAY, TimetableEngine.dayType(LocalDate.of(2026, 12, 25), holidays))
    }

    @Test fun `시각 표기와 날짜 변환`() {
        assertEquals("00:04", TimetableEngine.formatMinute(24 * 60 + 4))
        assertEquals(LocalDateTime.of(2026, 12, 5, 0, 4), TimetableEngine.toDateTime(LocalDate.of(2026, 12, 4), 24 * 60 + 4))
    }

    @Test fun `자정을 넘는 그룹 시간대`() {
        val night = FavGroup(name = "집", startMinute = 22 * 60, endMinute = 60)
        assertTrue(night.isActiveAt(23 * 60))
        assertTrue(night.isActiveAt(30))
        assertFalse(night.isActiveAt(12 * 60))
        val day = FavGroup(name = "학원", startMinute = 17 * 60, endMinute = 22 * 60)
        assertTrue(day.isActiveAt(17 * 60))
        assertFalse(day.isActiveAt(22 * 60))
    }
}
