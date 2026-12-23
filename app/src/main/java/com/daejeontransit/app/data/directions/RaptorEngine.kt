package com.daejeontransit.app.data.directions

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * 앱 안 대중교통 길찾기 엔진 (RAPTOR: Round-bAsed Public Transit Optimized Router).
 * 안드로이드 API를 쓰지 않는 순수 계산이라 단위 테스트로 검증한다.
 *
 * 시각은 모두 "운행일 기준 초"(새벽 3시 전은 24시간을 더한 값)로 다룬다.
 *
 * 정확도에 대한 약속
 * - 지하철: 공사 시간표대로 탄다. 역 사이 소요 시간은 시간표에서 구한 중앙값.
 * - 버스: 실제 시간표가 공개돼 있지 않아 "첫차~막차 사이에는 배차 간격의 절반을 기다린다"고 본다 (추정).
 *   버스 안 소요 시간은 노선 평균 운행시간을 정류장 누적거리 비율로 나눈 값.
 * - 환승 걷기: OpenStreetMap 실제 보행로 최단거리 (미리 계산해 둔 값).
 * - 출발지→첫 정류장, 마지막 정류장→도착지 걷기: 직선거리 × [WALK_DETOUR] (보행로 그래프를 앱에 넣기 전까지).
 */

/** 정류장 또는 지하철역 하나. */
data class TransitNode(
    val name: String,
    val lat: Double,
    val lng: Double,
    /** 버스 정류장이면 프록시에 넘길 번호(표지판 5자리 등), 역이면 null */
    val stopId: String? = null,
    val isStation: Boolean = false,
)

/** 정해진 순서로 노드를 지나는 운행 계통 하나 (버스 노선 하나, 또는 지하철 한 방향). */
sealed class Pattern {
    abstract val nodes: IntArray
    /** 첫 노드 기준 누적 소요 초 */
    abstract val cumSec: IntArray
    abstract val name: String

    /**
     * [index] 번째 노드에서 [readyAt] 이후 탈 수 있는 출발 시각. 탈 수 없으면 null.
     * [anytime] 이면 첫차·막차를 무시하고 평소 간격으로 다닌다고 본다 (운행이 끝난 밤에도 경로 모양을 보여 주려고).
     */
    abstract fun departure(index: Int, readyAt: Int, anytime: Boolean = false): Int?

    class Bus(
        val routeId: String,
        override val name: String,
        override val nodes: IntArray,
        override val cumSec: IntArray,
        /** 기점 첫차·막차 (운행일 기준 초), 배차 간격(초) */
        val firstSec: Int,
        val lastSec: Int,
        val intervalSec: Int,
        /** 공식 운행시간표의 기점 출발 시각(운행일 기준 초, 오름차순). 있으면 간격 대신 이 시각을 쓴다. */
        val originDeparturesSec: IntArray? = null,
    ) : Pattern() {
        override fun departure(index: Int, readyAt: Int, anytime: Boolean): Int? {
            if (anytime) return if (intervalSec > 0) readyAt + intervalSec / 2 else null
            val off = cumSec[index]
            val deps = originDeparturesSec
            if (deps != null && deps.isNotEmpty()) {
                // 기점 출발 + 이 정류장까지 걸리는 시간 >= readyAt 인 첫 회차
                var lo = 0
                var hi = deps.size
                while (lo < hi) {
                    val mid = (lo + hi) ushr 1
                    if (deps[mid] + off < readyAt) lo = mid + 1 else hi = mid
                }
                return if (lo < deps.size) deps[lo] + off else null
            }
            if (intervalSec <= 0) return null
            val first = firstSec + off
            val last = lastSec + off
            return when {
                readyAt <= first -> first
                readyAt > last -> null
                // 실제 시간표를 몰라 평균적으로 배차 간격의 절반을 기다린다고 본다.
                else -> minOf(readyAt + intervalSec / 2, last)
            }
        }
    }

    class Subway(
        /** "PANAM" 또는 "BANSEOK" */
        val direction: String,
        override val name: String,
        override val nodes: IntArray,
        override val cumSec: IntArray,
        /** 노드마다 그 역의 출발 시각 목록 (운행일 기준 초, 오름차순) */
        val departures: Array<IntArray>,
    ) : Pattern() {
        /** 역마다 평소 열차 간격(초, 출발 간격의 중앙값). 운행 시간 무시 모드에서 쓴다. */
        private val typicalHeadway: IntArray = IntArray(departures.size) { i ->
            val d = departures[i]
            if (d.size < 2) 600 else (1 until d.size).map { d[it] - d[it - 1] }.sorted()[(d.size - 1) / 2].coerceIn(60, 1800)
        }

        override fun departure(index: Int, readyAt: Int, anytime: Boolean): Int? {
            if (anytime) return if (departures[index].isEmpty()) null else readyAt + typicalHeadway[index] / 2
            val deps = departures[index]
            var lo = 0
            var hi = deps.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (deps[mid] < readyAt) lo = mid + 1 else hi = mid
            }
            return if (lo < deps.size) deps[lo] else null
        }
    }
}

/** 길찾기에 쓰는 전체 망. [footpaths] 는 노드별 (이웃 노드, 걷는 초) 목록. */
class TransitNetwork(
    val nodes: List<TransitNode>,
    val patterns: List<Pattern>,
    val footpaths: Array<List<IntArray>>,
) {
    /** 노드별로 지나는 (계통 번호, 계통 안 순번) */
    val patternsAt: Array<List<IntArray>> = run {
        val at = Array(nodes.size) { mutableListOf<IntArray>() }
        patterns.forEachIndexed { p, pat -> pat.nodes.forEachIndexed { i, n -> at[n].add(intArrayOf(p, i)) } }
        Array<List<IntArray>>(nodes.size) { at[it] }
    }

    companion object {
        /** 양방향 환승 목록 [[a, b, 초]] → 노드별 이웃 목록 */
        fun footpathsFrom(nodeCount: Int, pairs: List<List<Int>>): Array<List<IntArray>> {
            val out = Array(nodeCount) { mutableListOf<IntArray>() }
            for (p in pairs) {
                if (p.size < 3) continue
                val (a, b, s) = p
                if (a !in 0 until nodeCount || b !in 0 until nodeCount || a == b) continue
                out[a].add(intArrayOf(b, s))
                out[b].add(intArrayOf(a, s))
            }
            return Array(nodeCount) { out[it] }
        }
    }
}

/** 경로의 한 구간 */
sealed class Leg {
    abstract val startSec: Int
    abstract val endSec: Int

    /** 걷기. [from]/[to] 가 null 이면 출발지·도착지. */
    data class Walk(
        val from: Int?,
        val to: Int?,
        override val startSec: Int,
        override val endSec: Int,
        /** 실제 보행로로 계산했는지(환승), 직선 추정인지(출발·도착) */
        val onStreets: Boolean,
    ) : Leg()

    /** 버스·지하철 타기. [boardIndex]..[alightIndex] 는 계통 안 순번. */
    data class Ride(
        val pattern: Int,
        val boardIndex: Int,
        val alightIndex: Int,
        /** 탈 노드에 도착한 시각 (기다리기 시작) */
        val readySec: Int,
        override val startSec: Int,
        override val endSec: Int,
    ) : Leg()
}

data class Itinerary(
    val legs: List<Leg>,
    val departSec: Int,
    val arriveSec: Int,
    val transfers: Int,
    val walkSec: Int,
) {
    val durationSec: Int get() = arriveSec - departSec
}

/**
 * 경로 추천 순서 (순수 계산, 단위 테스트 있음).
 * 걸리는 시간(기다림 포함)에 환승 한 번마다 [TRANSFER_PENALTY_SEC], 걷는 시간의 [WALK_EXTRA] 배를 더한 '체감 시간'이 짧은 순.
 * 같으면 일찍 도착하는 것, 그다음 환승이 적은 것.
 * 예: 25분·환승 2번(체감 35분)보다 28분·환승 없음(체감 28분)을 먼저 보여 준다.
 */
object TripRanking {
    /** 환승 한 번을 이만큼 더 걸리는 것으로 친다 (갈아타는 수고·놓칠 위험) */
    const val TRANSFER_PENALTY_SEC = 5 * 60
    /** 걷기는 탈것보다 힘들어서 걷는 시간의 절반을 더 친다 */
    const val WALK_EXTRA = 0.5

    fun cost(it: Itinerary): Int = it.durationSec + it.transfers * TRANSFER_PENALTY_SEC + (it.walkSec * WALK_EXTRA).toInt()

    fun sort(list: List<Itinerary>): List<Itinerary> =
        list.sortedWith(compareBy<Itinerary> { cost(it) }.thenBy { it.arriveSec }.thenBy { it.transfers })
}

/** 출발지·도착지 (좌표) */
data class Place(val lat: Double, val lng: Double, val name: String, val node: Int? = null)

object RaptorEngine {
    const val WALK_MPS = 1.2
    /** 직선거리로 걷는 시간을 추정할 때 곱하는 우회 계수 */
    const val WALK_DETOUR = 1.3
    const val MAX_ACCESS_M = 900.0
    const val MAX_ROUNDS = 4 // 최대 탈것 4번 = 환승 3번
    /** 사용자가 고를 수 있는 최대 환승 횟수 (탈것 [MAX_ROUNDS] 번) */
    const val MAX_TRANSFERS = MAX_ROUNDS - 1

    /** 환승 [maxTransfers] 번까지 = 탈것 (환승 + 1) 번. 0 이면 한 번에 가는 것만. */
    fun roundsFor(maxTransfers: Int): Int = (maxTransfers.coerceIn(0, MAX_TRANSFERS) + 1)
    const val TRANSFER_BUFFER_SEC = 30
    /** 이 거리보다 가까우면 걷기만 하는 경로도 후보로 넣는다 */
    const val MAX_WALK_ONLY_M = 2500.0

    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return 2 * 6_371_000.0 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    fun straightWalkSec(meters: Double): Int = (meters * WALK_DETOUR / WALK_MPS).roundToInt()

    private sealed class Parent {
        class Access(val sec: Int) : Parent()
        class Ride(val pattern: Int, val boardIndex: Int, val alightIndex: Int, val readySec: Int, val depSec: Int) : Parent()
        /** 환승 걷기. [ride] 는 [from] 에 내린 탈것 (같은 라운드에 [from] 의 부모가 바뀌어도 경로가 흔들리지 않게 따로 둔다). */
        class Walk(val from: Int, val startSec: Int, val ride: Ride) : Parent()
    }

    /**
     * [origin] 에서 [departSec] 에 출발해 [destination] 까지 가는 경로 후보.
     * 환승 횟수마다 가장 빠른 경로를 구하고, 환승이 더 많은데 더 늦게 도착하는 것은 뺀다(파레토).
     * 걷기만으로 갈 만하면 그것도 넣는다. 도착이 빠른 순.
     */
    /**
     * 가장 빠른 경로와 함께 다른 탈것 조합의 경로도 찾아 [TripRanking] 추천 순으로 돌려준다.
     * 기본 탐색은 환승 횟수마다 가장 빠른 것 하나만 남겨서 결과가 한두 개뿐이었다.
     * 찾은 경로가 탄 계통을 하나씩 빼고 다시 탐색해 다른 조합을 모은다. 탈것 조합이 같으면 하나만.
     * 예전에는 가장 빠른 경로 + 5분 안에 도착하는 것만 남겼는데, 이제 시간으로 자르지 않고 [maxResults] 개까지 모은다
     * ([slackSec] 를 주면 그 안만).
     */
    fun planWithAlternatives(
        net: TransitNetwork,
        origin: Place,
        destination: Place,
        departSec: Int,
        mode: TravelMode = TravelMode.ALL,
        slackSec: Int? = null,
        maxResults: Int = 10,
        maxRuns: Int = 14,
        /** 최대 환승 횟수 (0 ~ [MAX_TRANSFERS]) */
        maxTransfers: Int = MAX_TRANSFERS,
    ): List<Itinerary> {
        val base = plan(net, origin, destination, departSec, mode = mode, maxTransfers = maxTransfers)
        if (base.isEmpty()) return base
        fun combo(it: Itinerary) = it.legs.filterIsInstance<Leg.Ride>().map { r -> r.pattern }
        val limit = if (slackSec == null) Int.MAX_VALUE else base.minOf { it.arriveSec } + slackSec
        val found = LinkedHashMap<List<Int>, Itinerary>()
        base.forEach { found.putIfAbsent(combo(it), it) }
        // (경로, 그 경로를 찾을 때 뺀 계통들). 다음에는 뺀 것에 이 경로의 계통을 하나 더 빼서 또 다른 조합을 찾는다.
        val queue = ArrayDeque(base.filter { it.arriveSec <= limit }.map { it to emptySet<Int>() })
        val tried = HashSet<Set<Int>>()
        var runs = 0
        while (queue.isNotEmpty() && runs < maxRuns && found.size < maxResults) {
            val (seed, before) = queue.removeFirst()
            for (p in combo(seed).distinct()) {
                if (runs >= maxRuns || found.size >= maxResults) break
                val excluded = before + p
                if (!tried.add(excluded)) continue
                runs++
                plan(net, origin, destination, departSec, mode = mode, excluded = excluded, maxTransfers = maxTransfers)
                    .filter { it.arriveSec <= limit }
                    .forEach { alt ->
                        if (found.size < maxResults && found.putIfAbsent(combo(alt), alt) == null) queue.addLast(alt to excluded)
                    }
            }
        }
        return TripRanking.sort(found.values.toList())
    }

    fun plan(
        net: TransitNetwork,
        origin: Place,
        destination: Place,
        departSec: Int,
        maxResults: Int = 4,
        /** 첫차·막차를 무시하고 경로 모양만 찾는다 (시각은 평소 간격 기준 추정) */
        anytime: Boolean = false,
        /** 탈 수 있는 탈것 (버스만 / 지하철만 / 둘 다) */
        mode: TravelMode = TravelMode.ALL,
        /** 이번 탐색에서 타지 않을 계통 (다른 경로 찾기에 쓴다) */
        excluded: Set<Int> = emptySet(),
        /** 최대 환승 횟수. 라운드(탈것 수)를 여기까지만 돌려서, 넘는 경로는 아예 만들지 않는다. */
        maxTransfers: Int = MAX_TRANSFERS,
    ): List<Itinerary> {
        val rounds = roundsFor(maxTransfers)
        val n = net.nodes.size
        val usable = BooleanArray(net.patterns.size) { mode.allows(net.patterns[it]) && it !in excluded }
        val inf = Int.MAX_VALUE
        val best = Array(MAX_ROUNDS + 1) { IntArray(n) { inf } }
        val parent = Array(MAX_ROUNDS + 1) { arrayOfNulls<Parent>(n) }
        val earliest = IntArray(n) { inf }

        // 0라운드: 출발지에서 가까운 노드까지 걷기 (출발지가 노드 자체면 0초)
        var marked = BooleanArray(n)
        for (i in 0 until n) {
            val node = net.nodes[i]
            val sec = if (origin.node == i) 0
            else {
                val d = distanceMeters(origin.lat, origin.lng, node.lat, node.lng)
                if (d > MAX_ACCESS_M) continue
                straightWalkSec(d)
            }
            best[0][i] = departSec + sec
            earliest[i] = best[0][i]
            parent[0][i] = Parent.Access(sec)
            marked[i] = true
        }

        // 도착지 근처 노드와 걷는 시간 (목표 기준 가지치기에 쓴다)
        val egress = HashMap<Int, Int>()
        for (i in 0 until n) {
            val node = net.nodes[i]
            if (destination.node == i) { egress[i] = 0; continue }
            val d = distanceMeters(destination.lat, destination.lng, node.lat, node.lng)
            if (d <= MAX_ACCESS_M) egress[i] = straightWalkSec(d)
        }
        var bestTarget = inf
        fun targetBound(): Int = bestTarget

        for (k in 1..rounds) {
            val prev = best[k - 1]
            val cur = best[k]
            val newMarked = BooleanArray(n)
            // 이번 라운드에서 볼 계통과, 그 계통에서 가장 앞쪽 표시 노드 순번
            val startAt = HashMap<Int, Int>()
            for (i in 0 until n) if (marked[i]) {
                for (pi in net.patternsAt[i]) {
                    val p = pi[0]
                    if (!usable[p]) continue
                    val idx = pi[1]
                    val old = startAt[p]
                    if (old == null || idx < old) startAt[p] = idx
                }
            }
            for ((p, start) in startAt) {
                val pat = net.patterns[p]
                var boardIdx = -1
                var boardDep = 0
                var boardReady = 0
                for (i in start until pat.nodes.size) {
                    val node = pat.nodes[i]
                    if (boardIdx >= 0) {
                        val arr = boardDep + (pat.cumSec[i] - pat.cumSec[boardIdx])
                        if (arr < cur[node] && arr < earliest[node] && arr < targetBound()) {
                            cur[node] = arr
                            earliest[node] = arr
                            parent[k][node] = Parent.Ride(p, boardIdx, i, boardReady, boardDep)
                            newMarked[node] = true
                        }
                    }
                    // 이 노드에서 더 일찍 출발하는 차를 탈 수 있으면 갈아탈 자리로 삼는다.
                    val ready = prev[node]
                    if (ready != inf) {
                        val dep = pat.departure(i, ready, anytime)
                        if (dep != null) {
                            val better = boardIdx < 0 ||
                                dep - pat.cumSec[i] < boardDep - pat.cumSec[boardIdx]
                            if (better) {
                                boardIdx = i
                                boardDep = dep
                                boardReady = ready
                            }
                        }
                    }
                }
            }
            // 내린 곳에서 걸어서 갈아타기 (실제 보행로 시간 + 여유).
            // 탈것으로 내린 시각에서만 걷는다 (걷기를 이어 붙이지 않는다). 같은 라운드에서 앞 노드의 값이
            // 걷기로 바뀌어도 영향받지 않도록 내린 시각과 탈것을 먼저 떼어 둔다.
            val rideArr = cur.copyOf()
            val rideParent = parent[k].copyOf()
            for (i in 0 until n) {
                if (!newMarked[i]) continue
                val ride = rideParent[i] as? Parent.Ride ?: continue
                for (fp in net.footpaths[i]) {
                    val to = fp[0]
                    val arr = rideArr[i] + fp[1] + TRANSFER_BUFFER_SEC
                    if (arr < cur[to] && arr < earliest[to] && arr < targetBound()) {
                        cur[to] = arr
                        earliest[to] = arr
                        parent[k][to] = Parent.Walk(i, rideArr[i], ride)
                        newMarked[to] = true
                    }
                }
            }
            for ((node, sec) in egress) {
                if (cur[node] != inf) bestTarget = minOf(bestTarget, cur[node] + sec)
            }
            marked = newMarked
            if (marked.none { it }) break
        }

        val results = mutableListOf<Itinerary>()
        var bestSoFar = inf
        for (k in 1..rounds) {
            var bestNode = -1
            var bestArr = inf
            for ((node, sec) in egress) {
                val t = best[k][node]
                if (t == inf || parent[k][node] == null) continue
                if (t + sec < bestArr) { bestArr = t + sec; bestNode = node }
            }
            if (bestNode < 0 || bestArr >= bestSoFar) continue
            bestSoFar = bestArr
            val legs = rebuild(net, best, parent, k, bestNode, departSec) ?: continue
            val endWalk = egress[bestNode] ?: 0
            val all = legs + if (endWalk > 0) listOf(Leg.Walk(bestNode, null, best[k][bestNode], best[k][bestNode] + endWalk, onStreets = false)) else emptyList()
            results += itinerary(all, departSec)
        }
        val direct = distanceMeters(origin.lat, origin.lng, destination.lat, destination.lng)
        if (direct <= MAX_WALK_ONLY_M) {
            val sec = straightWalkSec(direct)
            results += itinerary(listOf(Leg.Walk(origin.node, destination.node, departSec, departSec + sec, onStreets = false)), departSec)
        }
        return results.sortedWith(compareBy<Itinerary> { it.arriveSec }.thenBy { it.transfers }.thenBy { it.walkSec })
            .distinctBy { it.legs.filterIsInstance<Leg.Ride>().map { r -> r.pattern } to it.arriveSec }
            .take(maxResults)
    }

    /** 도착 노드에서 부모를 거꾸로 따라가 구간 목록을 만든다. 시각은 [best] 표에서 읽는다. */
    private fun rebuild(
        net: TransitNetwork,
        best: Array<IntArray>,
        parent: Array<Array<Parent?>>,
        round: Int,
        last: Int,
        departSec: Int,
    ): List<Leg>? {
        val legs = ArrayDeque<Leg>()
        var k = round
        var node = last
        repeat(64) {
            when (val p = parent[k][node] ?: return null) {
                is Parent.Access -> {
                    if (p.sec > 0) legs.addFirst(Leg.Walk(null, node, departSec, departSec + p.sec, onStreets = false))
                    return legs.toList()
                }
                is Parent.Walk -> {
                    // 환승 걷기: 앞 탈것에서 내린 시각부터 걷는다. 끝 시각에는 환승 여유가 들어 있다.
                    legs.addFirst(Leg.Walk(p.from, node, p.startSec, best[k][node], onStreets = true))
                    node = addRide(net, legs, p.ride)
                    k -= 1
                }
                is Parent.Ride -> {
                    node = addRide(net, legs, p)
                    k -= 1
                }
            }
        }
        return null
    }

    /** 탈것 구간을 앞에 붙이고 탄 노드를 돌려준다. */
    private fun addRide(net: TransitNetwork, legs: ArrayDeque<Leg>, p: Parent.Ride): Int {
        val pat = net.patterns[p.pattern]
        val arr = p.depSec + (pat.cumSec[p.alightIndex] - pat.cumSec[p.boardIndex])
        legs.addFirst(Leg.Ride(p.pattern, p.boardIndex, p.alightIndex, p.readySec, p.depSec, arr))
        return pat.nodes[p.boardIndex]
    }

    private fun itinerary(legs: List<Leg>, departSec: Int): Itinerary {
        val rides = legs.count { it is Leg.Ride }
        val walk = legs.filterIsInstance<Leg.Walk>().sumOf { it.endSec - it.startSec }
        // 출발지가 정류장 자체라 첫 걷기가 없어도 첫차를 기다리는 시간은 소요 시간에 넣는다.
        val start = minOf(legs.firstOrNull()?.startSec ?: departSec, departSec)
        return Itinerary(
            legs = legs,
            departSec = start,
            arriveSec = legs.lastOrNull()?.endSec ?: departSec,
            transfers = (rides - 1).coerceAtLeast(0),
            walkSec = walk,
        )
    }
}

/** 길찾기에서 쓸 탈것. */
enum class TravelMode(val label: String) {
    ALL("모두"), BUS("버스만"), SUBWAY("지하철만");

    fun allows(p: Pattern): Boolean = when (this) {
        ALL -> true
        BUS -> p is Pattern.Bus
        SUBWAY -> p is Pattern.Subway
    }
}
