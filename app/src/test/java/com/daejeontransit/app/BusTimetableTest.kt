package com.daejeontransit.app

import com.daejeontransit.app.data.bus.BusNetworkMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BusTimetableTest {
    private fun m(h: Int, min: Int) = h * 60 + min

    @Test fun `첫차부터 간격마다, 막차까지`() {
        assertEquals(listOf(m(6, 0), m(6, 30), m(7, 0)), BusNetworkMath.departureTimes("06:00", "07:00", 30))
    }

    @Test fun `막차가 간격에 안 맞아도 막차를 넣는다`() {
        val t = BusNetworkMath.departureTimes("06:00", "22:20", 30)
        assertEquals(m(22, 0), t[t.size - 2])
        assertEquals(m(22, 20), t.last())
    }

    @Test fun `자정을 넘는 막차는 다음 날로 센다`() {
        val t = BusNetworkMath.departureTimes("23:00", "00:30", 30)
        assertEquals(listOf(m(23, 0), m(23, 30), m(24, 0), m(24, 30)), t)
        assertEquals("00:30", BusNetworkMath.minuteToClock(t.last()))
    }

    @Test fun `형식이 틀리면 빈 목록, 간격이 0이면 첫차만`() {
        assertTrue(BusNetworkMath.departureTimes("6시", "22:00", 10).isEmpty())
        assertEquals(listOf(m(6, 0)), BusNetworkMath.departureTimes("06:00", "22:00", 0))
    }
}

class LocationPrivacyTest {
    @Test fun `저장 위치는 소수점 셋째 자리로 줄인다`() {
        org.junit.Assert.assertEquals(36.351, com.daejeontransit.app.data.Settings.coarse(36.35089), 0.0)
        org.junit.Assert.assertEquals(127.385, com.daejeontransit.app.data.Settings.coarse(127.38451), 0.0)
    }
}
