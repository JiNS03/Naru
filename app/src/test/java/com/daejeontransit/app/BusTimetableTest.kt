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

/** 대전시 운행시간표(bus_timetable.json)를 노선에 합치고, 공식 출발 시각으로 다음 출발을 고르는지. */
class OfficialBusTimetableTest {
    private fun m(h: Int, min: Int) = h * 60 + min

    private val route = com.daejeontransit.app.data.bus.BusRoute(
        id = "30300001", no = "608", type = "간선", interval = 20, first = "06:00", last = "22:00",
        schedule = mapOf(
            "weekday" to com.daejeontransit.app.data.bus.DaySchedule("06:00", "22:00", 20, "06:10", "22:10"),
            "saturday" to com.daejeontransit.app.data.bus.DaySchedule("06:30", "22:00", 25),
        ),
    )

    private val official = com.daejeontransit.app.data.bus.OfficialRoute(
        category = "도시형", note = "저상 9대 순환", effective = "2026.04.25",
        days = mapOf(
            "weekday" to com.daejeontransit.app.data.bus.OfficialDay(
                "05:35", "00:10", 23, "05:40", "22:35",
                origin = listOf(m(5, 35), m(5, 57), m(6, 19), m(23, 50), m(24, 10)),
                turn = listOf(m(5, 40), m(6, 1)),
            ),
        ),
    )

    private val merged = BusNetworkMath.withOfficial(route, official)

    @Test fun `시간표가 있는 요일만 공식 값으로 바뀐다`() {
        val wd = merged.schedule.getValue("weekday")
        assertEquals("05:35", wd.first)
        assertEquals(5, wd.departures.size)
        assertEquals(listOf(m(5, 40), m(6, 1)), wd.turnDepartures)
        assertEquals("06:30", merged.schedule.getValue("saturday").first) // 토요일은 그대로
        assertTrue(merged.schedule.getValue("saturday").departures.isEmpty())
        assertEquals("05:35", merged.first)
        assertEquals(23, merged.interval)
        assertEquals("도시형", merged.category)
        assertEquals("저상 9대 순환", merged.vehicleNote)
        assertEquals("608", merged.no) // 번호·유형(급행 표시용)은 노선 목록 그대로
    }

    @Test fun `다음 출발은 공식 시각 중에서 고른다`() {
        val wd = merged.schedule.getValue("weekday")
        assertEquals(m(5, 57), BusNetworkMath.nextOriginDeparture(wd, m(5, 40)))
        assertEquals(m(5, 35), BusNetworkMath.nextOriginDeparture(wd, m(4, 0)))
        assertEquals(m(23, 50), BusNetworkMath.nextOriginDeparture(wd, m(6, 20)))
        // 자정 넘은 막차: 00:05 는 전날 운행의 연장
        assertEquals(m(24, 10), BusNetworkMath.nextOriginDeparture(wd, m(0, 5)))
        // 막차(00:10)가 지난 새벽이면 그날 첫차 (간격 추정과 같은 규칙)
        assertEquals(m(5, 35), BusNetworkMath.nextOriginDeparture(wd, m(0, 20)))
    }

    @Test fun `차고지 대기 문구에 공식 시간표 기준이라고 적는다`() {
        val (big, note) = BusNetworkMath.waitingLabel(merged, "weekday", m(5, 40))
        assertEquals("05:57 출발", big)
        assertTrue(note.contains("공식 시간표"))
        val (_, estimated) = BusNetworkMath.waitingLabel(merged, "saturday", m(7, 0))
        assertTrue(estimated.contains("배차 간격 기준 예상"))
    }

    @Test fun `순서가 틀린 시각 목록은 쓰지 않고 간격 추정으로 돌아간다`() {
        val bad = official.copy(days = mapOf("weekday" to official.days.getValue("weekday").copy(origin = listOf(m(6, 0), m(5, 0)))))
        val wd = BusNetworkMath.withOfficial(route, bad).schedule.getValue("weekday")
        assertTrue(wd.departures.isEmpty())
        assertEquals(BusNetworkMath.departureTimes("05:35", "00:10", 23), BusNetworkMath.originTimes(wd))
    }

    @Test fun `회차지 시각이 없으면 기존 회차지 첫차·막차로 추정한다`() {
        val noTurn = official.copy(days = mapOf("weekday" to official.days.getValue("weekday").copy(turnFirst = null, turnLast = null, turn = emptyList())))
        val wd = BusNetworkMath.withOfficial(route, noTurn).schedule.getValue("weekday")
        assertEquals("06:10", wd.turnFirst)
        assertEquals(BusNetworkMath.departureTimes("06:10", "22:10", 23), BusNetworkMath.turnTimes(wd))
    }

    @Test fun `시간표가 없는 노선은 그대로`() {
        assertEquals(route, BusNetworkMath.withOfficial(route, null))
    }
}

/** 앱에 들어가는 실제 bus_timetable.json 이 형식에 맞고 노선 목록과 이어지는지. */
class BusTimetableAssetTest {
    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    private fun asset(name: String): String =
        listOf("src/main/assets/$name", "app/src/main/assets/$name").map { java.io.File(it) }.first { it.exists() }.readText()

    @Test fun `모든 노선이 노선 목록에 있고 시각이 오름차순이다`() {
        val tt = json.decodeFromString<com.daejeontransit.app.data.bus.BusTimetableFile>(asset("bus_timetable.json"))
        val net = json.decodeFromString<com.daejeontransit.app.data.bus.BusNetworkFile>(asset("bus_network.json"))
        val ids = net.routes.map { it.id }.toSet()
        assertTrue("노선 100개 이상", tt.routes.size >= 100)
        for ((id, r) in tt.routes) {
            assertTrue("노선 목록에 없음: $id", id in ids)
            for ((day, d) in r.days) {
                assertTrue("$id $day 요일 키", day in setOf("weekday", "saturday", "holiday"))
                assertTrue("$id $day 기점 오름차순", d.origin.zipWithNext().all { (a, b) -> a < b })
                assertTrue("$id $day 회차 오름차순", d.turn.zipWithNext().all { (a, b) -> a < b })
                assertTrue("$id $day 범위", (d.origin + d.turn).all { it in 3 * 60..(28 * 60) })
                if (d.origin.isNotEmpty()) {
                    assertEquals("$id $day 첫차", d.first, BusNetworkMath.minuteToClock(d.origin.first()))
                    assertEquals("$id $day 막차", d.last, BusNetworkMath.minuteToClock(d.origin.last()))
                }
            }
        }
        // 합치면 공식 시각이 들어간다 (예: 급행1 평일 05:25 첫차)
        val express1 = BusNetworkMath.withOfficial(net.routes.first { it.id == "30300100" }, tt.routes["30300100"])
        assertEquals("05:25", express1.schedule.getValue("weekday").first)
        assertTrue(express1.schedule.getValue("weekday").departures.size > 100)
    }
}
