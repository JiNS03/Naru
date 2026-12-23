package com.daejeontransit.app.data.directions

import android.content.Context
import com.daejeontransit.app.data.bus.BusNetworkMath
import com.daejeontransit.app.data.bus.BusNetworkRepository
import com.daejeontransit.app.data.bus.BusRoute
import com.daejeontransit.app.data.bus.BusStop
import com.daejeontransit.app.data.subway.Direction
import com.daejeontransit.app.data.subway.TimetableEngine
import com.daejeontransit.app.data.subway.TimetableRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.FileNotFoundException
import java.time.LocalDateTime

/** assets/directions.json (tools/build_directions_data.py 가 만든다) */
@Serializable
data class DirectionsFile(
    val version: String,
    val attribution: String = "",
    val stations: List<StationPoint>,
    /** "PANAM": 반석 기준 누적 초, "BANSEOK": 판암 기준 누적 초 */
    val subwayRunSec: Map<String, List<Int>>,
    /** 노선ID → 정류장마다 기점 기준 누적 초 (bus_network.routeStops 순서) */
    val routeTimes: Map<String, List<Int>>,
    /** [[노드 a, 노드 b, 걷는 초]] (실제 보행로) */
    val transfers: List<List<Int>>,
    /** 노선ID → 실제 주행 경로 선 */
    val paths: Map<String, RoutePath> = emptyMap(),
)

@Serializable
data class StationPoint(val name: String, val lat: Double, val lng: Double)

@Serializable
data class RoutePath(
    /** [위도, 경도, 위도, 경도, …] */
    val pts: List<Double>,
    /** 정류장마다 pts 점 번호. 맞추지 못한 정류장은 -1 */
    val stopAt: List<Int>,
)

/** 지도에 그릴 구간 선 하나 */
data class LegLine(val kind: Kind, val points: List<Pair<Double, Double>>) {
    enum class Kind { WALK, BUS, SUBWAY }
}

/**
 * 지도에 찍을 환승 지점: [order] 번째 환승에서 [place] 에서 [next] 로 갈아탄다.
 * 다음 탈것을 타는 곳에 찍는다 (걸어서 옮기면 내린 곳과 다를 수 있다).
 */
data class TransferMark(
    val order: Int,
    val place: String,
    val next: String,
    val subway: Boolean,
    val lat: Double,
    val lng: Double,
) {
    /** 지도 표시 글: "환승 1 · 대전역 → 911" */
    val label: String get() = "환승 $order · $place → $next"
}

/** 경로 결과를 화면에 쓰기 좋게 묶은 것 */
data class PlannedTrip(
    val itinerary: Itinerary,
    val network: TransitNetwork,
    val serviceDayStart: LocalDateTime,
    /** 지금 시각 기준으로 탈 수 있는 경로인지. false 면 운행 시간을 무시하고 찾은 경로 모양 (시각은 추정) */
    val runningNow: Boolean = true,
    /** 탈것 구간마다 지금 운행 상태 (legs 의 Ride 순서) */
    val statuses: List<LegStatus> = emptyList(),
)

/**
 * 앱 안 길찾기. 내장 데이터로 망을 만들고 [RaptorEngine] 으로 경로를 찾는다. 네트워크를 쓰지 않는다.
 * 요일 종류(평일/토/휴일)마다 망을 한 번 만들어 둔다.
 */
class DirectionsRepository(
    private val context: Context,
    private val busNetwork: BusNetworkRepository,
    private val timetables: TimetableRepository,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var file: DirectionsFile? = null
    private var loaded = false
    private val networks = HashMap<String, TransitNetwork>()

    private suspend fun load(): DirectionsFile? = mutex.withLock {
        if (!loaded) {
            file = withContext(Dispatchers.IO) {
                try {
                    context.assets.open(ASSET).use { json.decodeFromString<DirectionsFile>(it.readBytes().decodeToString()) }
                } catch (e: FileNotFoundException) {
                    null
                }
            }
            loaded = true
        }
        file
    }

    suspend fun isAvailable(): Boolean = load() != null && busNetwork.isAvailable()

    suspend fun attribution(): String = load()?.attribution.orEmpty()

    /** 노선의 정류장마다 기점부터 걸리는 누적 초 (bus_network.routeStops 순서). 없으면 null */
    suspend fun routeTimes(routeId: String): List<Int>? = load()?.routeTimes?.get(routeId)

    suspend fun stations(): List<StationPoint> = load()?.stations.orEmpty()

    /** 요일 종류에 맞는 망. 처음 한 번은 시간표를 읽어 만든다. */
    suspend fun network(now: LocalDateTime): TransitNetwork? {
        val f = load() ?: return null
        val dayKey = timetables.dayTypeFor(now).key
        // 동시에 여러 번 불려도 같은 요일 망은 한 번만 만든다.
        return networkMutex.withLock { networks[dayKey] ?: buildFor(f, dayKey)?.also { networks[dayKey] = it } }
    }

    private val networkMutex = Mutex()

    private suspend fun buildFor(f: DirectionsFile, dayKey: String): TransitNetwork? {
        val stops = busNetwork.stops()
        if (stops.isEmpty()) return null
        val routes = busNetwork.routes()
        val routeStopIds = routes.associate { it.id to busNetwork.routeStopIds(it.id) }
        val names = timetables.stations()
        val departures = HashMap<Pair<String, Direction>, List<Int>>()
        for (name in names) for (dir in Direction.entries) {
            departures[name to dir] = timetables.departuresForDay(name, dir, dayKey)
        }
        return buildNetwork(f, stops, routes, routeStopIds, names, dayKey) { name, dir -> departures[name to dir].orEmpty() }
    }

    /** [now] 출발, 지금 위치([fromLat], [fromLng])에서 [to] 까지. */
    suspend fun plan(fromLat: Double, fromLng: Double, to: Place, now: LocalDateTime): List<PlannedTrip> =
        plan(Place(fromLat, fromLng, "지금 위치"), to, now)

    /** [origin] 이 역·정류장이면 node 를 채워 넘긴다 (그 노드에서 걷기 없이 출발). */
    /**
     * 지금 탈 수 있는 경로를 먼저, 이어서 운행 시간을 무시하고 찾은 경로 모양을 붙인다 (같은 탈것 조합은 한 번만).
     * 밤처럼 운행이 끝나도 "어떻게 가는지"는 보이고, 탈것마다 운행 종료·첫차를 [PlannedTrip.statuses] 로 알려 준다.
     */
    suspend fun plan(
        origin: Place,
        to: Place,
        now: LocalDateTime,
        mode: TravelMode = TravelMode.ALL,
        /** 최대 환승 횟수 (사용자 설정). 이보다 많이 갈아타는 경로는 지금 경로·참고 경로 모두에서 빠진다. */
        maxTransfers: Int = RaptorEngine.MAX_TRANSFERS,
    ): List<PlannedTrip> {
        val net = network(now) ?: return emptyList()
        val serviceDate = TimetableEngine.serviceDate(now)
        val departSec = TimetableEngine.minuteOfServiceDay(now) * 60 + now.second
        val (live, shapes) = withContext(Dispatchers.Default) {
            // 가장 빠른 경로와 다른 탈것 조합들 (추천 순, 시간으로 자르지 않음)
            RaptorEngine.planWithAlternatives(net, origin, to, departSec, mode = mode, maxTransfers = maxTransfers) to
                RaptorEngine.plan(net, origin, to, departSec, anytime = true, mode = mode, maxTransfers = maxTransfers)
        }
        fun combo(it: Itinerary) = it.legs.filterIsInstance<Leg.Ride>().map { r -> r.pattern }
        val liveCombos = live.map(::combo).toSet()
        val extra = shapes.filter { combo(it) !in liveCombos && combo(it).isNotEmpty() }
        val start = serviceDate.atStartOfDay()
        return live.map { PlannedTrip(it, net, start, runningNow = true, statuses = ServiceStatus.of(net, it)) } +
            extra.map { PlannedTrip(it, net, start, runningNow = false, statuses = ServiceStatus.of(net, it)) }
    }

    /**
     * 정해 둔 버스 노선([routeIds], 타는 순서)으로만 가는 경로 (경로 위젯에 고정한 경로).
     * 그 노선들만 타도록 다른 계통을 모두 빼고 찾는다. 지금 탈 수 없으면 운행 시간을 무시한 모양(runningNow = false).
     * 같은 순서로 타는 경로가 없으면 그 노선들 중 일부만 타는 경로라도. 그것도 없으면 null.
     */
    suspend fun planVia(origin: Place, to: Place, now: LocalDateTime, routeIds: List<String>): PlannedTrip? {
        if (routeIds.isEmpty()) return null
        val net = network(now) ?: return null
        val allowed = routeIds.toSet()
        val excluded = net.patterns.indices.filterTo(HashSet()) { i -> (net.patterns[i] as? Pattern.Bus)?.routeId !in allowed }
        if (excluded.size == net.patterns.size) return null
        val departSec = TimetableEngine.minuteOfServiceDay(now) * 60 + now.second
        val transfers = (routeIds.size - 1).coerceIn(0, RaptorEngine.MAX_TRANSFERS)
        fun ids(it: Itinerary) = it.legs.filterIsInstance<Leg.Ride>().map { r -> (net.patterns[r.pattern] as? Pattern.Bus)?.routeId }
        fun best(list: List<Itinerary>) = list.firstOrNull { ids(it) == routeIds } ?: list.firstOrNull { ids(it).isNotEmpty() }
        val start = TimetableEngine.serviceDate(now).atStartOfDay()
        return withContext(Dispatchers.Default) {
            val live = RaptorEngine.plan(net, origin, to, departSec, maxResults = 8, mode = TravelMode.BUS, excluded = excluded, maxTransfers = transfers)
            best(live)?.let { return@withContext PlannedTrip(it, net, start, runningNow = true, statuses = ServiceStatus.of(net, it)) }
            val shape = RaptorEngine.plan(net, origin, to, departSec, maxResults = 8, anytime = true, mode = TravelMode.BUS, excluded = excluded, maxTransfers = transfers)
            best(shape)?.let { PlannedTrip(it, net, start, runningNow = false, statuses = ServiceStatus.of(net, it)) }
        }
    }

    /** 지도에 그릴 선. 버스는 실제 주행 경로, 경로가 없으면 정류장을 직선으로 잇는다. */
    suspend fun lines(trip: PlannedTrip, from: Pair<Double, Double>, to: Pair<Double, Double>): List<LegLine> {
        val f = load()
        val net = trip.network
        fun pos(node: Int?, fallback: Pair<Double, Double>) = node?.let { net.nodes[it].lat to net.nodes[it].lng } ?: fallback
        return trip.itinerary.legs.map { leg ->
            when (leg) {
                is Leg.Walk -> LegLine(LegLine.Kind.WALK, listOf(pos(leg.from, from), pos(leg.to, to)))
                is Leg.Ride -> {
                    val pat = net.patterns[leg.pattern]
                    val stopPts = (leg.boardIndex..leg.alightIndex).map { i -> pos(pat.nodes[i], from) }
                    when (pat) {
                        is Pattern.Subway -> LegLine(LegLine.Kind.SUBWAY, stopPts)
                        is Pattern.Bus -> {
                            val path = f?.paths?.get(pat.routeId)
                            val a = path?.stopAt?.getOrNull(leg.boardIndex) ?: -1
                            val b = path?.stopAt?.getOrNull(leg.alightIndex) ?: -1
                            val pts = if (path != null && a >= 0 && b > a) {
                                (a..b).map { i -> path.pts[i * 2] to path.pts[i * 2 + 1] }
                            } else stopPts
                            LegLine(LegLine.Kind.BUS, pts)
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val ASSET = "directions.json"

        /** 경로의 환승 지점 (두 번째 탈것부터, 타는 정류장·역). 순수 계산. */
        fun transferMarks(itinerary: Itinerary, net: TransitNetwork): List<TransferMark> =
            itinerary.legs.filterIsInstance<Leg.Ride>().drop(1).mapIndexed { i, ride ->
                val pat = net.patterns[ride.pattern]
                val node = net.nodes[pat.nodes[ride.boardIndex]]
                TransferMark(
                    order = i + 1,
                    place = node.name,
                    next = when (pat) {
                        is Pattern.Bus -> "${pat.name}번"
                        is Pattern.Subway -> "1호선"
                    },
                    subway = pat is Pattern.Subway,
                    lat = node.lat,
                    lng = node.lng,
                )
            }

        /**
         * 내장 데이터로 망을 만든다 (안드로이드 API 없음, 테스트에서도 쓴다).
         * 노드 순서: [stops] 순서 0..N-1, 지하철역은 N + [stationNames] 순서.
         * [subwayDepartures] 는 역·방향의 출발 시각 (운행일 기준 분, 오름차순).
         */
        fun buildNetwork(
            f: DirectionsFile,
            stops: List<BusStop>,
            routes: List<BusRoute>,
            routeStopIds: Map<String, List<String>>,
            stationNames: List<String>,
            dayKey: String,
            subwayDepartures: (String, Direction) -> List<Int>,
        ): TransitNetwork {
            val names = stationNames
            val nodes = stops.map { TransitNode(it.name, it.lat ?: 0.0, it.lng ?: 0.0, stopId = it.queryId) } +
                f.stations.map { TransitNode(stationLabel(it.name), it.lat, it.lng, isStation = true) }
            val nodeOfStop = stops.withIndex().associate { (i, s) -> s.node to i }
            val stationBase = stops.size
            val patterns = mutableListOf<Pattern>()

            // 버스: 노선마다 하나. 경유 정류장 순서는 기점→반환점→종점 전체.
            for (route in routes) {
                val seq = routeStopIds[route.id].orEmpty()
                val nodeIdx = seq.mapNotNull { nodeOfStop[it] }
                val times = f.routeTimes[route.id]
                if (nodeIdx.size < 2 || nodeIdx.size != seq.size) continue
                val cum = if (times != null && times.size == nodeIdx.size) times.toIntArray()
                else estimateCum(nodeIdx.map { nodes[it] })
                val day = route.schedule[dayKey] ?: route.schedule["weekday"] ?: continue
                val first = BusNetworkMath.clockToMinute(day.first) ?: continue
                var last = BusNetworkMath.clockToMinute(day.last) ?: continue
                if (last < first) last += 24 * 60
                patterns += Pattern.Bus(
                    routeId = route.id,
                    name = route.displayName,
                    nodes = nodeIdx.toIntArray(),
                    cumSec = cum,
                    firstSec = first * 60,
                    lastSec = last * 60,
                    intervalSec = day.interval * 60,
                    originDeparturesSec = day.departures.takeIf { it.isNotEmpty() }?.map { it * 60 }?.toIntArray(),
                )
            }

            // 지하철: 방향마다 하나. 역마다 실제 출발 시각 목록.
            // 역 노드는 directions.json 역 순서로 만들었으니 시간표 역 순서와 다르면 지하철을 넣지 않는다.
            val stationsMatch = f.stations.map { it.name } == names
            for (dir in Direction.entries) {
                if (!stationsMatch) break
                val order = if (dir == Direction.PANAM) names else names.reversed()
                val run = f.subwayRunSec[dir.name] ?: continue
                if (run.size != order.size) continue
                val stationIdx = order.map { name -> stationBase + names.indexOf(name) }
                val deps = order.map { name ->
                    subwayDepartures(name, dir).map { it * 60 }.toIntArray()
                }
                patterns += Pattern.Subway(
                    direction = dir.name,
                    name = "1호선 ${dir.label}",
                    nodes = stationIdx.toIntArray(),
                    cumSec = run.toIntArray(),
                    departures = deps.toTypedArray(),
                )
            }

            return TransitNetwork(nodes, patterns, TransitNetwork.footpathsFrom(nodes.size, f.transfers))
        }

        /** 누적 소요 시간이 없는 노선: 정류장 직선거리 × 1.25 를 시속 18km 로 본다. */
        private fun estimateCum(nodes: List<TransitNode>): IntArray {
            val out = IntArray(nodes.size)
            for (i in 1 until nodes.size) {
                val d = RaptorEngine.distanceMeters(nodes[i - 1].lat, nodes[i - 1].lng, nodes[i].lat, nodes[i].lng) * 1.25
                out[i] = out[i - 1] + (d / (18_000.0 / 3600)).toInt()
            }
            return out
        }

        /** 시간표 역 이름에 "역"을 붙인다. "대전역"처럼 이미 붙어 있으면 그대로. */
        fun stationLabel(name: String): String = if (name.endsWith("역")) name else "${name}역"
    }
}
