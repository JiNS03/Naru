package com.daejeontransit.app

import com.daejeontransit.app.data.bus.BusEtaMath
import com.daejeontransit.app.data.bus.BusNetworkFile
import com.daejeontransit.app.data.bus.BusNetworkMath
import com.daejeontransit.app.data.bus.BusRoute
import com.daejeontransit.app.data.bus.DaySchedule
import com.daejeontransit.app.data.directions.DirectionsFile
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 출발 전(차고지 대기) 버스가 이 정류장에 올 예상 시각 */
class BusEtaTest {
    // 기점 A → B → C(반환점) → B → D(종점). B 를 두 번 지난다.
    private val route = BusRoute(id = "1", no = "1", turnIndex = 2)
    private val stops = listOf("A", "B", "C", "B", "D")
    private val cum = listOf(0, 300, 600, 900, 1200)
    private val names = mapOf("A" to "기점", "B" to "가운데", "C" to "반환점종점", "D" to "끝 정류장")

    @Test fun `반환점 앞뒤로 두 번 지나는 정류장은 방면으로 고른다`() {
        val o = BusEtaMath.offsets(route, stops, cum, "B") { names[it] }
        assertEquals(2, o.size)
        assertEquals("반환점종점", o[0].towards)
        assertEquals("끝 정류장", o[1].towards)
        assertEquals(300, BusEtaMath.pick(o, "반환점")!!.seconds) // '종점' 같은 말은 빼고 비교
        assertEquals(900, BusEtaMath.pick(o, "끝정류장")!!.seconds)
        assertEquals(300, BusEtaMath.pick(o, null)!!.seconds) // 모르면 기점에 가까운 쪽
    }

    @Test fun `기점 출발에 걸리는 시간을 더해 반올림`() {
        val o = BusEtaMath.Offset("x", 14 * 60 + 40)
        assertEquals(18 * 60 + 47, BusEtaMath.arriveMinute(18 * 60 + 32, o))
    }

    @Test fun `데이터가 어긋나면 계산하지 않는다`() {
        assertTrue(BusEtaMath.offsets(route, stops, listOf(0, 1), "B") { names[it] }.isEmpty())
        assertTrue(BusEtaMath.offsets(route, stops, cum, "Z") { names[it] }.isEmpty())
        assertNull(BusEtaMath.pick(emptyList(), "x"))
    }

    @Test fun `차고지 대기 버스의 기점 출발 시각은 시간표의 다음 출발`() {
        val r = BusRoute(id = "2", no = "2", schedule = mapOf("weekday" to DaySchedule("06:00", "22:00", 20, departures = listOf(360, 380, 400))))
        assertEquals(380, BusNetworkMath.waitingDeparture(r, "weekday", 370))
        assertNull(BusNetworkMath.waitingDeparture(null, "weekday", 370))
    }

    @Test fun `실제 데이터 - 608번이 파라곤아파트까지 걸리는 시간`() {
        val json = Json { ignoreUnknownKeys = true }
        fun asset(name: String) = listOf("src/main/assets/$name", "app/src/main/assets/$name").map { File(it) }.first { it.exists() }.readText()
        val net = json.decodeFromString<BusNetworkFile>(asset("bus_network.json"))
        val dir = json.decodeFromString<DirectionsFile>(asset("directions.json"))
        val route = net.routes.first { it.id == "30300130" }
        val stops = net.routeStops.getValue(route.id)
        val names = net.stops.associate { it.node to it.name }
        val o = BusEtaMath.offsets(route, stops, dir.routeTimes.getValue(route.id), "8005951") { names[it] }
        assertTrue("608번은 파라곤아파트를 지난다", o.isNotEmpty())
        // 기점(서남부터미널)에서 몇 정거장 안 되는 곳이라 1분~30분 사이
        assertTrue(o.toString(), o.all { it.seconds in 60..30 * 60 })
    }
}
