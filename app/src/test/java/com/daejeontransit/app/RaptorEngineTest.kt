package com.daejeontransit.app

import com.daejeontransit.app.data.directions.TravelMode
import com.daejeontransit.app.data.directions.Itinerary
import com.daejeontransit.app.data.directions.Leg
import com.daejeontransit.app.data.directions.Pattern
import com.daejeontransit.app.data.directions.Place
import com.daejeontransit.app.data.directions.RaptorEngine
import com.daejeontransit.app.data.directions.TransitNetwork
import com.daejeontransit.app.data.directions.TripRanking
import com.daejeontransit.app.data.directions.TransitNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 작은 가짜 망으로 RAPTOR 엔진을 검증한다. 노드는 위도 0.05도(약 5.5km)씩 떨어뜨려 걷기 접근이 겹치지 않게 한다. */
class RaptorEngineTest {

    private fun hms(h: Int, m: Int, s: Int = 0) = h * 3600 + m * 60 + s

    private fun node(name: String, lat: Double, station: Boolean = false) =
        TransitNode(name, lat, 127.0, stopId = if (station) null else name, isStation = station)

    private fun at(net: TransitNetwork, i: Int) = Place(net.nodes[i].lat, net.nodes[i].lng, net.nodes[i].name, node = i)

    private fun bus(id: String, nodes: IntArray, cum: IntArray, first: Int = hms(6, 0), last: Int = hms(22, 0), interval: Int = 600) =
        Pattern.Bus(id, id, nodes, cum, first, last, interval)

    /**
     * 0 A ──버스1(10분, 배차 10분)──▶ 1 B ~걷기 120초~ 2 S1 ──지하철(5분)──▶ 3 S2
     * 0 A ──버스2(15분, 배차 20분)──▶ 4 C
     */
    private fun sampleNet(subwayDeps: IntArray = intArrayOf(hms(8, 10), hms(8, 20), hms(8, 30))): TransitNetwork {
        val nodes = listOf(
            node("A", 36.00), node("B", 36.05), node("S1", 36.0505, station = true),
            node("S2", 36.10, station = true), node("C", 36.15),
        )
        val patterns = listOf(
            bus("1", intArrayOf(0, 1), intArrayOf(0, 600)),
            Pattern.Subway("PANAM", "1호선", intArrayOf(2, 3), intArrayOf(0, 300), arrayOf(subwayDeps, IntArray(0))),
            bus("2", intArrayOf(0, 4), intArrayOf(0, 900), interval = 1200),
        )
        return TransitNetwork(nodes, patterns, TransitNetwork.footpathsFrom(nodes.size, listOf(listOf(1, 2, 120))))
    }

    private fun assertConsistent(results: List<Itinerary>) {
        for (it in results) {
            var prevEnd = Int.MIN_VALUE
            for (leg in it.legs) {
                assertTrue("startSec <= endSec: $leg", leg.startSec <= leg.endSec)
                assertTrue("다음 구간 start >= 이전 end: $leg", leg.startSec >= prevEnd)
                if (leg is Leg.Ride) assertTrue("readySec <= startSec: $leg", leg.readySec <= leg.startSec)
                prevEnd = leg.endSec
            }
            assertTrue(it.departSec <= (it.legs.firstOrNull()?.startSec ?: it.departSec))
            assertEquals(it.legs.last().endSec, it.arriveSec)
            assertEquals((it.legs.count { l -> l is Leg.Ride } - 1).coerceAtLeast(0), it.transfers)
        }
        val arrivals = results.map { it.arriveSec }
        assertEquals("도착 빠른 순", arrivals.sorted(), arrivals)
    }

    @Test fun `공식 출발 시각이 있으면 그 회차를 탄다`() {
        val nodes = listOf(node("A", 36.00), node("B", 36.05))
        // 기점 07:50, 08:07, 08:40 출발. B 까지 10분. A 에서 08:00 준비 → 08:07 출발, 08:17 도착
        val p = Pattern.Bus("x", "x", intArrayOf(0, 1), intArrayOf(0, 600), hms(7, 50), hms(8, 40), 900,
            originDeparturesSec = intArrayOf(hms(7, 50), hms(8, 7), hms(8, 40)))
        val net = TransitNetwork(nodes, listOf(p), TransitNetwork.footpathsFrom(nodes.size, emptyList()))
        val r = RaptorEngine.plan(net, at(net, 0), at(net, 1), hms(8, 0))
        assertConsistent(r)
        val ride = r.single().legs.single() as Leg.Ride
        assertEquals(hms(8, 7), ride.startSec)
        assertEquals(hms(8, 17), ride.endSec)
        // 중간 정류장에서는 기점 출발 + 소요 시간 이후 회차, 막차가 지나면 없음
        assertEquals(hms(8, 50), p.departure(1, hms(8, 18)))
        assertEquals(null, p.departure(1, hms(8, 51)))
    }

    @Test fun `직행 버스 하나로 간다 - 배차 간격 절반을 기다린다`() {
        val net = sampleNet()
        val r = RaptorEngine.plan(net, at(net, 0), at(net, 4), hms(8, 0))
        assertConsistent(r)
        assertEquals(1, r.size)
        val ride = r[0].legs.single() as Leg.Ride
        assertEquals(2, ride.pattern)
        assertEquals(hms(8, 0), ride.readySec)
        assertEquals(hms(8, 10), ride.startSec) // 1200초 / 2
        assertEquals(hms(8, 25), ride.endSec)
        assertEquals(0, r[0].transfers)
        // 정류장에서 기다리는 시간도 소요 시간에 들어간다.
        assertEquals(hms(8, 0), r[0].departSec)
        assertEquals(25 * 60, r[0].durationSec)
    }

    @Test fun `지하철은 시간표대로 다음 열차를 탄다`() {
        val net = sampleNet()
        val r = RaptorEngine.plan(net, at(net, 2), at(net, 3), hms(8, 10, 1))
        assertConsistent(r)
        val ride = r.first().legs.single() as Leg.Ride
        assertEquals(1, ride.pattern)
        assertEquals(hms(8, 20), ride.startSec)
        assertEquals(hms(8, 25), ride.endSec)
        // 정각에 도착하면 그 열차를 탄다.
        val onTime = RaptorEngine.plan(net, at(net, 2), at(net, 3), hms(8, 10))
        assertEquals(hms(8, 10), (onTime.first().legs.single() as Leg.Ride).startSec)
    }

    @Test fun `버스에서 걸어서 지하철로 1번 환승`() {
        val net = sampleNet()
        val r = RaptorEngine.plan(net, at(net, 0), at(net, 3), hms(8, 0))
        assertConsistent(r)
        assertEquals(1, r.size)
        val legs = r[0].legs
        assertEquals(3, legs.size)
        val bus = legs[0] as Leg.Ride
        val walk = legs[1] as Leg.Walk
        val train = legs[2] as Leg.Ride
        assertEquals(0, bus.pattern)
        assertEquals(hms(8, 5), bus.startSec)
        assertEquals(hms(8, 15), bus.endSec)
        assertEquals(1, walk.from)
        assertEquals(2, walk.to)
        assertTrue(walk.onStreets)
        assertEquals(hms(8, 15), walk.startSec)
        assertEquals(hms(8, 15) + 120 + RaptorEngine.TRANSFER_BUFFER_SEC, walk.endSec)
        assertEquals(1, train.pattern)
        assertEquals(walk.endSec, train.readySec)
        assertEquals(hms(8, 20), train.startSec)
        assertEquals(hms(8, 25), train.endSec)
        assertEquals(1, r[0].transfers)
        assertEquals(hms(8, 25), r[0].arriveSec)
    }

    @Test fun `최대 환승을 0번으로 하면 갈아타야 하는 경로는 나오지 않는다`() {
        val net = sampleNet()
        // A → S2 는 버스 + 지하철(환승 1번)로만 갈 수 있다
        assertEquals(1, RaptorEngine.plan(net, at(net, 0), at(net, 3), hms(8, 0), maxTransfers = 1).single().transfers)
        assertTrue(RaptorEngine.plan(net, at(net, 0), at(net, 3), hms(8, 0), maxTransfers = 0).none { it.transfers > 0 })
        assertTrue(RaptorEngine.planWithAlternatives(net, at(net, 0), at(net, 3), hms(8, 0), maxTransfers = 0).none { it.transfers > 0 })
        // 직행(환승 0번)은 그대로 나온다
        assertEquals(0, RaptorEngine.plan(net, at(net, 0), at(net, 4), hms(8, 0), maxTransfers = 0).single().transfers)
    }

    @Test fun `환승 지점은 두 번째 탈것을 타는 곳`() {
        val net = sampleNet()
        val trip = RaptorEngine.plan(net, at(net, 0), at(net, 3), hms(8, 0)).single()
        val marks = com.daejeontransit.app.data.directions.DirectionsRepository.transferMarks(trip, net)
        assertEquals(1, marks.size)
        assertEquals("S1", marks[0].place)
        assertEquals("1호선", marks[0].next)
        assertTrue(marks[0].subway)
        assertEquals("환승 1 · S1 → 1호선", marks[0].label)
        assertEquals(net.nodes[2].lat, marks[0].lat, 0.0)
        assertTrue(com.daejeontransit.app.data.directions.DirectionsRepository.transferMarks(
            RaptorEngine.plan(net, at(net, 0), at(net, 4), hms(8, 0)).single(), net,
        ).isEmpty())
    }

    @Test fun `환승 횟수 범위는 0에서 3`() {
        assertEquals(1, RaptorEngine.roundsFor(-5))
        assertEquals(4, RaptorEngine.roundsFor(9))
        assertEquals(3, RaptorEngine.roundsFor(2))
    }

    @Test fun `가장 빠른 경로 말고 다른 경로도 시간으로 자르지 않고 보여 준다`() {
        // A(0) → C(1) 직행 버스 셋: 10분, 13분, 30분 (모두 배차 10분, 08:00 출발이면 08:05 탑승)
        val nodes = listOf(node("A", 36.00), node("C", 36.30))
        val patterns = listOf(
            bus("빠른", intArrayOf(0, 1), intArrayOf(0, 600)),
            bus("조금느린", intArrayOf(0, 1), intArrayOf(0, 780)),
            bus("아주느린", intArrayOf(0, 1), intArrayOf(0, 1800)),
        )
        val net = TransitNetwork(nodes, patterns, TransitNetwork.footpathsFrom(nodes.size, emptyList()))
        // 기본 탐색은 환승 횟수마다 하나라서 가장 빠른 것만 나온다
        assertEquals(1, RaptorEngine.plan(net, at(net, 0), at(net, 1), hms(8, 0)).size)

        val r = RaptorEngine.planWithAlternatives(net, at(net, 0), at(net, 1), hms(8, 0))
        val names = r.map { (net.patterns[(it.legs.single() as Leg.Ride).pattern] as Pattern.Bus).name }
        // 시간으로 자르지 않고 모두, 추천 순 (여기서는 환승·걷기가 같아 빠른 순)
        assertEquals(listOf("빠른", "조금느린", "아주느린"), names)
        assertTrue(r.zipWithNext().all { (a, b) -> a.arriveSec <= b.arriveSec })
    }

    @Test fun `추천 순서는 환승과 걷기를 시간에 더해 따진다`() {
        fun it(min: Int, transfers: Int, walkMin: Int) = Itinerary(emptyList(), 0, min * 60, transfers, walkMin * 60)
        val direct = it(28, 0, 4)       // 28 + 0 + 2 = 30분
        val twoTransfers = it(25, 2, 4) // 25 + 10 + 2 = 37분
        val walky = it(26, 0, 16)       // 26 + 0 + 8 = 34분
        assertEquals(listOf(direct, walky, twoTransfers), TripRanking.sort(listOf(twoTransfers, walky, direct)))
        // 체감 시간이 같으면 일찍 도착하는 것
        val a = it(30, 0, 0)
        val b = it(25, 1, 0)
        assertEquals(listOf(b, a), TripRanking.sort(listOf(a, b)))
    }

    @Test fun `다른 경로가 없으면 기본 결과 그대로`() {
        val net = sampleNet()
        val base = RaptorEngine.plan(net, at(net, 0), at(net, 3), hms(8, 0))
        val alt = RaptorEngine.planWithAlternatives(net, at(net, 0), at(net, 3), hms(8, 0))
        assertTrue(alt.size >= base.size)
        assertEquals(base.first().arriveSec, alt.first().arriveSec)
    }

    @Test fun `탈것을 고르면 다른 탈것은 타지 않는다`() {
        val net = sampleNet()
        val busOnly = RaptorEngine.plan(net, at(net, 0), at(net, 3), hms(8, 0), mode = TravelMode.BUS)
        assertTrue(busOnly.flatMap { it.legs }.filterIsInstance<Leg.Ride>().all { net.patterns[it.pattern] is Pattern.Bus })
        val subwayOnly = RaptorEngine.plan(net, at(net, 0), at(net, 3), hms(8, 0), mode = TravelMode.SUBWAY)
        assertTrue(subwayOnly.flatMap { it.legs }.filterIsInstance<Leg.Ride>().all { net.patterns[it.pattern] is Pattern.Subway })
        // 둘 다면 위 테스트처럼 버스 → 지하철 환승 경로가 나온다.
        val all = RaptorEngine.plan(net, at(net, 0), at(net, 3), hms(8, 0), mode = TravelMode.ALL)
        assertEquals(2, all[0].legs.count { it is Leg.Ride })
    }

    @Test fun `환승 여유 때문에 같은 분 열차를 놓치면 다음 열차`() {
        // 버스 도착 08:15, 걷기 120초 + 여유 30초 = 08:17:30. 08:17 열차는 못 타고 08:27 을 탄다.
        val net = sampleNet(intArrayOf(hms(8, 17), hms(8, 27)))
        val r = RaptorEngine.plan(net, at(net, 0), at(net, 3), hms(8, 0))
        assertConsistent(r)
        assertEquals(hms(8, 27), (r[0].legs.last() as Leg.Ride).startSec)
    }

    @Test fun `막차가 지나면 그 노선을 못 타고 멀면 빈 목록`() {
        val net = sampleNet()
        assertTrue(RaptorEngine.plan(net, at(net, 0), at(net, 4), hms(22, 0, 1)).isEmpty())
        // 막차 시각 직전에는 막차를 탄다 (절반 대기가 막차를 넘지 않는다).
        val r = RaptorEngine.plan(net, at(net, 0), at(net, 4), hms(21, 55))
        assertEquals(hms(22, 0), (r.single().legs.single() as Leg.Ride).startSec)
    }

    @Test fun `첫차 전에는 첫차까지 기다린다`() {
        val net = sampleNet()
        val r = RaptorEngine.plan(net, at(net, 0), at(net, 4), hms(5, 0))
        assertConsistent(r)
        val ride = r.single().legs.single() as Leg.Ride
        assertEquals(hms(6, 0), ride.startSec)
        assertEquals(hms(6, 15), ride.endSec)
        assertEquals(hms(1, 15), r.single().durationSec)
    }

    @Test fun `중간 정류장의 첫차는 기점 첫차에 누적 시간을 더한다`() {
        val nodes = listOf(node("A", 36.0), node("B", 36.05), node("C", 36.10))
        val net = TransitNetwork(nodes, listOf(bus("1", intArrayOf(0, 1, 2), intArrayOf(0, 600, 1200))), TransitNetwork.footpathsFrom(3, emptyList()))
        val r = RaptorEngine.plan(net, at(net, 1), at(net, 2), hms(5, 0))
        val ride = r.single().legs.single() as Leg.Ride
        assertEquals(hms(6, 10), ride.startSec)
        assertEquals(hms(6, 20), ride.endSec)
    }

    @Test fun `자정을 넘는 열차도 탄다`() {
        val net = sampleNet(intArrayOf(hms(23, 50), hms(24, 5)))
        val r = RaptorEngine.plan(net, at(net, 2), at(net, 3), hms(23, 55))
        assertConsistent(r)
        val ride = r.single().legs.single() as Leg.Ride
        assertEquals(hms(24, 5), ride.startSec)
        assertEquals(hms(24, 10), ride.endSec)
        assertTrue(RaptorEngine.plan(net, at(net, 2), at(net, 3), hms(24, 6)).isEmpty())
    }

    /** 0 A ──직행(느림)──▶ 2 D,  0 A ──버스──▶ 1 M ──버스──▶ 2 D */
    private fun paretoNet(directSec: Int): TransitNetwork {
        val nodes = listOf(node("A", 36.0), node("M", 36.05), node("D", 36.10))
        val patterns = listOf(
            bus("direct", intArrayOf(0, 2), intArrayOf(0, directSec)),
            bus("a-m", intArrayOf(0, 1), intArrayOf(0, 300)),
            bus("m-d", intArrayOf(1, 2), intArrayOf(0, 600), interval = 1200),
        )
        return TransitNetwork(nodes, patterns, TransitNetwork.footpathsFrom(3, emptyList()))
    }

    @Test fun `환승이 더 많은데 더 늦으면 빠진다`() {
        // 직행: 08:05 출발 08:25 도착. 환승: 08:10 M 도착, 08:20 출발, 08:30 도착 → 빠짐.
        val net = paretoNet(1200)
        val r = RaptorEngine.plan(net, at(net, 0), at(net, 2), hms(8, 0))
        assertConsistent(r)
        assertEquals(1, r.size)
        assertEquals(0, r[0].transfers)
        assertEquals(hms(8, 25), r[0].arriveSec)
    }

    @Test fun `환승이 많아도 더 빠르면 남고 도착 빠른 순으로 정렬된다`() {
        // 직행이 50분 걸리면 08:55 도착, 환승 경로 08:30 도착.
        val net = paretoNet(3000)
        val r = RaptorEngine.plan(net, at(net, 0), at(net, 2), hms(8, 0))
        assertConsistent(r)
        assertEquals(listOf(hms(8, 30), hms(8, 55)), r.map { it.arriveSec })
        assertEquals(listOf(1, 0), r.map { it.transfers })
    }

    @Test fun `가까우면 걷기만 하는 경로도 들어간다`() {
        val nodes = listOf(node("A", 36.0), node("B", 36.009)) // 약 1km
        val net = TransitNetwork(nodes, emptyList(), TransitNetwork.footpathsFrom(2, emptyList()))
        val r = RaptorEngine.plan(net, at(net, 0), at(net, 1), hms(23, 30))
        assertConsistent(r)
        val walk = r.single().legs.single() as Leg.Walk
        val meters = RaptorEngine.distanceMeters(36.0, 127.0, 36.009, 127.0)
        assertEquals(RaptorEngine.straightWalkSec(meters), walk.endSec - walk.startSec)
        assertEquals(0, r.single().transfers)
    }

    @Test fun `출발지와 도착지가 좌표면 걷기 구간이 앞뒤에 붙는다`() {
        val net = sampleNet()
        // A 에서 북쪽 약 300m, C 에서 남쪽 약 300m
        val from = Place(36.0027, 127.0, "출발")
        val to = Place(36.1473, 127.0, "도착")
        val r = RaptorEngine.plan(net, from, to, hms(8, 0))
        assertConsistent(r)
        val legs = r.single().legs
        assertEquals(3, legs.size)
        val first = legs[0] as Leg.Walk
        val last = legs[2] as Leg.Walk
        assertEquals(null, first.from)
        assertEquals(0, first.to)
        assertEquals(hms(8, 0), first.startSec)
        assertEquals(4, last.from)
        assertEquals(null, last.to)
        assertEquals(hms(8, 0), r.single().departSec)
    }

    @Test fun `같은 라운드에 걷기로 값이 바뀐 노드에서도 구간 시각이 이어진다`() {
        // 버스 X 가 P 에 08:20, Q 에 08:10 내려 준다. Q→P 걷기(60초)로 P 가 08:11:30 으로 당겨진다.
        // P→R 걷기는 버스로 내린 P(08:20) 에서만 출발한다 (걷기를 이어 붙이지 않음).
        val nodes = listOf(node("O", 36.0), node("Q", 36.05), node("P", 36.0505), node("R", 36.0510), node("T", 36.20))
        val patterns = listOf(
            bus("x", intArrayOf(0, 1), intArrayOf(0, 300)),
            bus("y", intArrayOf(0, 2), intArrayOf(0, 900)),
            bus("z", intArrayOf(2, 4), intArrayOf(0, 600)),
            bus("w", intArrayOf(3, 4), intArrayOf(0, 600)),
        )
        val net = TransitNetwork(nodes, patterns, TransitNetwork.footpathsFrom(5, listOf(listOf(1, 2, 60), listOf(2, 3, 60))))
        val r = RaptorEngine.plan(net, at(net, 0), at(net, 4), hms(8, 0))
        assertConsistent(r)
        assertTrue(r.isNotEmpty())
    }
}
