package com.daejeontransit.app

import com.daejeontransit.app.data.bus.BusNetworkMath
import com.daejeontransit.app.data.bus.DaySchedule
import com.daejeontransit.app.data.bus.DepartureLearning
import com.daejeontransit.app.data.bus.SeenBus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DepartureLearningTest {
    private fun m(h: Int, min: Int) = h * 60 + min
    private val r = "30300100"

    @Test fun `대기였던 차가 운행 중으로 바뀌면 두 조회의 가운데를 출발로 본다`() {
        val prev = listOf(SeenBus(r, "A", waiting = true), SeenBus(r, "B", waiting = false))
        val cur = listOf(SeenBus(r, "A", waiting = false), SeenBus(r, "B", waiting = false))
        assertEquals(listOf(r to 1_030_000L), DepartureLearning.detect(prev, 1_000_000L, cur, 1_060_000L))
    }

    @Test fun `차량번호가 없으면 대기가 줄고 운행이 늘었을 때만`() {
        val prev = listOf(SeenBus(r, null, true))
        val cur = listOf(SeenBus(r, null, false))
        assertEquals(1, DepartureLearning.detect(prev, 0, cur, 30_000).size)
        // 대기만 사라지고 운행이 늘지 않으면(목록에서 빠짐 등) 기록하지 않는다
        assertTrue(DepartureLearning.detect(prev, 0, emptyList(), 30_000).isEmpty())
    }

    @Test fun `조회 간격이 3분을 넘으면 기록하지 않는다`() {
        val prev = listOf(SeenBus(r, "A", true))
        val cur = listOf(SeenBus(r, "A", false))
        assertTrue(DepartureLearning.detect(prev, 0, cur, 4 * 60_000L).isEmpty())
    }

    @Test fun `회차 근처 기록의 중앙값으로 고친다 - 608번 0816 예상, 실제 0813`() {
        val slots = listOf(m(7, 56), m(8, 16), m(8, 36))
        val fixed = DepartureLearning.adjust(slots, listOf(m(8, 13), m(8, 14), m(8, 12)), 20)
        assertEquals(listOf(m(7, 56) to false, m(8, 13) to true, m(8, 36) to false), fixed)
    }

    @Test fun `배차 간격 절반을 넘게 떨어진 기록은 다른 회차로 보고 쓰지 않는다`() {
        val fixed = DepartureLearning.adjust(listOf(m(8, 0), m(8, 10)), listOf(m(8, 5)), 10)
        assertEquals(listOf(m(8, 0) to false, m(8, 10) to false), fixed)
    }

    @Test fun `차고지 대기 문구가 기록을 따른다`() {
        val day = DaySchedule(first = "07:56", last = "22:00", interval = 20)
        val (big, note) = BusNetworkMath.waitingLabel(
            com.daejeontransit.app.data.bus.BusRoute(id = r, no = "608", schedule = mapOf("weekday" to day)),
            "weekday", m(8, 5), learned = listOf(m(8, 13)),
        )
        assertEquals("08:13 출발", big)
        assertTrue(note.contains("실제 출발 기록"))
        // 기록이 없으면 예전처럼 간격 기준
        val (big2, note2) = BusNetworkMath.waitingLabel(
            com.daejeontransit.app.data.bus.BusRoute(id = r, no = "608", schedule = mapOf("weekday" to day)), "weekday", m(8, 5),
        )
        assertEquals("08:16 출발", big2)
        assertTrue(note2.contains("배차 간격"))
    }
}
