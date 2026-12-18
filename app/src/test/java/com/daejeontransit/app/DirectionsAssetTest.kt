package com.daejeontransit.app

import com.daejeontransit.app.data.bus.BusNetworkFile
import com.daejeontransit.app.data.directions.DirectionsFile
import com.daejeontransit.app.data.directions.DirectionsRepository
import com.daejeontransit.app.data.directions.Itinerary
import com.daejeontransit.app.data.directions.Leg
import com.daejeontransit.app.data.directions.Pattern
import com.daejeontransit.app.data.directions.Place
import com.daejeontransit.app.data.directions.RaptorEngine
import com.daejeontransit.app.data.directions.TransitNetwork
import com.daejeontransit.app.data.directions.TripRanking
import com.daejeontransit.app.data.subway.TimetableEngine
import com.daejeontransit.app.data.subway.TimetableFile
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 앱에 들어가는 실제 데이터(bus_network.json, directions.json, subway_line1.json)로 망을 만들어 길찾기를 해 본다. */
class DirectionsAssetTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun asset(name: String): String =
        listOf("src/main/assets/$name", "app/src/main/assets/$name").map(::File).first { it.exists() }.readText()

    private val bus by lazy { json.decodeFromString<BusNetworkFile>(asset("bus_network.json")) }
    private val dir by lazy { json.decodeFromString<DirectionsFile>(asset("directions.json")) }
    private val tt by lazy { json.decodeFromString<TimetableFile>(asset("subway_line1.json")) }

    /** DirectionsRepository.network 와 같은 방식 (평일). */
    private val net: TransitNetwork by lazy {
        DirectionsRepository.buildNetwork(dir, bus.stops, bus.routes, bus.routeStops, tt.stations, "weekday") { name, d ->
            TimetableEngine.toDepartures(tt.timetables[name]?.get("weekday")?.get(d.name).orEmpty()).map { it.minuteOfServiceDay }
        }
    }

    private val at0800 = 8 * 3600

    private fun stationNode(name: String): Int {
        val i = tt.stations.indexOf(name)
        assertTrue("역 이름 없음: $name", i >= 0)
        return bus.stops.size + i
    }

    private fun describe(it: Itinerary): String = it.legs.joinToString(" → ") { leg ->
        fun clock(s: Int) = "%02d:%02d".format(s / 3600, s / 60 % 60)
        when (leg) {
            is Leg.Walk -> "걷기 ${(leg.endSec - leg.startSec + 59) / 60}분(${leg.from?.let { n -> net.nodes[n].name } ?: "출발"}→${leg.to?.let { n -> net.nodes[n].name } ?: "도착"})"
            is Leg.Ride -> {
                val p = net.patterns[leg.pattern]
                "${p.name} ${net.nodes[p.nodes[leg.boardIndex]].name} ${clock(leg.startSec)}~${net.nodes[p.nodes[leg.alightIndex]].name} ${clock(leg.endSec)}"
            }
        }
    } + " = ${it.durationSec / 60}분"

    /** [byArrive]: 기본 탐색 결과는 도착 순. 다른 경로까지 모은 결과는 추천 순이라 따로 검사한다. */
    private fun assertConsistent(results: List<Itinerary>, byArrive: Boolean = true) {
        for (it in results) {
            var prevEnd = Int.MIN_VALUE
            for (leg in it.legs) {
                assertTrue("startSec <= endSec: ${describe(it)}", leg.startSec <= leg.endSec)
                assertTrue("이어지지 않음: ${describe(it)}", leg.startSec >= prevEnd)
                if (leg is Leg.Ride) {
                    assertTrue("readySec <= startSec: ${describe(it)}", leg.readySec <= leg.startSec)
                    assertTrue(leg.boardIndex < leg.alightIndex)
                }
                prevEnd = leg.endSec
            }
        }
        if (byArrive) assertEquals(results.map { it.arriveSec }.sorted(), results.map { it.arriveSec })
    }

    @Test fun `망 구성 - 지하철 두 방향과 대부분의 버스 노선`() {
        assertEquals(tt.stations, dir.stations.map { it.name })
        assertEquals(bus.stops.size + tt.stations.size, net.nodes.size)
        val subway = net.patterns.filterIsInstance<Pattern.Subway>()
        assertEquals(2, subway.size)
        for (p in subway) {
            assertEquals(22, p.nodes.size)
            for (i in 1 until p.cumSec.size) assertTrue(p.cumSec[i] > p.cumSec[i - 1])
            for (d in p.departures) for (i in 1 until d.size) assertTrue(d[i] >= d[i - 1])
            assertTrue("종착역에서는 출발이 없다", p.departures.last().isEmpty())
        }
        val buses = net.patterns.filterIsInstance<Pattern.Bus>()
        assertTrue("버스 계통 ${buses.size} / ${bus.routes.size}", buses.size >= bus.routes.size * 9 / 10)
        for (b in buses) {
            assertTrue(b.lastSec >= b.firstSec)
            for (i in 1 until b.cumSec.size) assertTrue("${b.name} 누적 시간 감소", b.cumSec[i] >= b.cumSec[i - 1])
        }
    }

    @Test fun `시청역에서 대전역까지 1호선 포함 60분 이내`() {
        val city = dir.stations[tt.stations.indexOf("시청")]
        val dj = stationNode("대전역")
        val to = Place(net.nodes[dj].lat, net.nodes[dj].lng, "대전역", node = dj)
        val r = RaptorEngine.plan(net, Place(city.lat, city.lng, "시청역"), to, at0800)
        r.forEach { println("시청→대전역: ${describe(it)}") }
        assertConsistent(r)
        val subway = r.filter { it.legs.any { l -> l is Leg.Ride && net.patterns[l.pattern] is Pattern.Subway } }
        assertTrue("1호선 경로가 없음", subway.isNotEmpty())
        assertTrue("60분 넘음: ${describe(subway.first())}", subway.first().durationSec <= 60 * 60)
    }

    @Test fun `국립중앙과학관입구 정류장에서 대전역까지 경로가 있다`() {
        val stop = bus.stops.firstOrNull { it.name == "국립중앙과학관입구" }
        assertNotNull(stop)
        val dj = stationNode("대전역")
        val to = Place(net.nodes[dj].lat, net.nodes[dj].lng, "대전역", node = dj)
        val r = RaptorEngine.plan(net, Place(stop!!.lat!!, stop.lng!!, stop.name), to, at0800)
        r.forEach { println("과학관입구→대전역: ${describe(it)}") }
        assertConsistent(r)
        assertTrue(r.isNotEmpty())
        assertTrue(r.all { it.legs.any { l -> l is Leg.Ride } })
    }

    @Test fun `실제 데이터 - 다른 경로를 더 찾아 추천 순으로, 시간이 오래 걸리지 않는다`() {
        val stop = bus.stops.first { it.name == "국립중앙과학관입구" }
        val dj = stationNode("대전역")
        val to = Place(net.nodes[dj].lat, net.nodes[dj].lng, "대전역", node = dj)
        val from = Place(stop.lat!!, stop.lng!!, stop.name)
        val base = RaptorEngine.plan(net, from, to, at0800)
        val started = System.nanoTime()
        val r = RaptorEngine.planWithAlternatives(net, from, to, at0800)
        val ms = (System.nanoTime() - started) / 1_000_000
        println("기본 ${base.size}개 → 다른 경로 포함 ${r.size}개, ${ms}ms")
        r.forEach { println("  ${describe(it)}") }
        assertConsistent(r, byArrive = false)
        assertTrue(r.size >= base.size)
        // 추천 순 (체감 시간이 짧은 순)
        assertTrue(r.zipWithNext().all { (a, b) -> TripRanking.cost(a) <= TripRanking.cost(b) })
        assertTrue("너무 느림: ${ms}ms", ms < 5_000)
    }

    @Test fun `여러 출발지·시각에서 모든 경로 구간 시각이 이어진다`() {
        val stations = dir.stations
        val dests = listOf("반석", "대전역", "판암", "시청").map { stationNode(it) }
        for (sec in listOf(5 * 3600 + 20 * 60, at0800, 18 * 3600, 23 * 3600 + 50 * 60, 25 * 3600)) {
            for ((i, s) in stations.withIndex()) {
                if (i % 5 != 0) continue
                for (d in dests) {
                    val to = Place(net.nodes[d].lat, net.nodes[d].lng, "목적지", node = d)
                    assertConsistent(RaptorEngine.plan(net, Place(s.lat, s.lng, s.name), to, sec))
                }
            }
        }
    }
}
