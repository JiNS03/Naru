package com.daejeontransit.app.widget

import com.daejeontransit.app.data.fav.SubwayFavorites
import com.daejeontransit.app.data.fav.BusFavorites
import android.content.Context
import com.daejeontransit.app.data.bus.BusArrival
import com.daejeontransit.app.data.bus.BusNetworkMath
import com.daejeontransit.app.data.bus.BusEtaMath
import com.daejeontransit.app.data.bus.StopArrivals
import com.daejeontransit.app.data.bus.matchesRouteFilter
import com.daejeontransit.app.data.bus.parseRouteFilter
import com.daejeontransit.app.data.bus.sortedForDisplay
import com.daejeontransit.app.data.fav.Favorite
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.data.subway.Direction
import com.daejeontransit.app.data.subway.TimetableEngine
import com.daejeontransit.app.transitApp
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class WidgetRow(
    val title: String,
    val subtitle: String,
    val big: String,
    val small: String,
    val urgent: Boolean,
    val station: String? = null,
    val direction: String? = null,
    val stopId: String? = null,
    /** 공간이 넉넉할 때 한 줄 더: 다음 열차 / 다음 버스 */
    val next: String? = null,
    /** 경로 위젯: 이 줄을 누르면 앱 길찾기에서 이 경로를 연다 */
    val link: com.daejeontransit.app.data.directions.RouteLink? = null,
    /** 버스 정류장 줄이면 정류장 이름 (한 화면이 모두 같은 정류장이면 머리글에 쓴다) */
    val place: String? = null,
)

data class WidgetState(
    val header: String,
    val updatedAt: String,
    val showTime: Boolean,
    val showTitle: Boolean = true,
    val bgOpacity: Int = 100,
    val textTone: WidgetTextTone = WidgetTextTone.AUTO,
    val maxItems: Int = 0,
    val theme: WidgetTheme = WidgetTheme.AUTO,
    val rows: List<WidgetRow>,
    /** 즐겨찾기가 하나도 없는지 (안내 문구를 다르게) */
    val noFavorites: Boolean,
    /** 다음에 위젯 숫자가 바뀌는 시각. 없으면 null (더 그릴 필요 없음). */
    val nextChange: LocalDateTime?,
    /** 위젯을 누르면 열 앱 탭 (기본 위젯은 즐겨찾기, 경로 위젯은 길찾기) */
    val openTab: String = "favorites",
    /** 보일 줄이 없을 때 문구 (없으면 즐겨찾기 안내) */
    val emptyText: String? = null,
    /** 머리글을 사용자가 정하지 않아 '즐겨찾기'인지. 이때 한 화면이 정류장 하나뿐이면 그 정류장 이름을 쓴다. */
    val autoHeader: Boolean = false,
)

/** 위젯 머리글 (순수 계산, 단위 테스트 있음) */
object WidgetHeader {
    /** 이 화면 줄([rows])이 모두 같은 버스 정류장이면 그 정류장 이름, 아니면 [WidgetState.header] */
    fun forPage(state: WidgetState, rows: List<WidgetRow>): String {
        if (!state.autoHeader || rows.isEmpty()) return state.header
        val place = rows.first().place?.takeIf { it.isNotBlank() } ?: return state.header
        return if (rows.all { it.place == place }) place else state.header
    }
}

/**
 * 정류장 즐겨찾기를 버스마다 나눈다 (순수 계산, 단위 테스트 있음).
 * - 고른 노선이 있으면(routeFilter) 고른 순서대로 그 노선만
 * - 없으면 지금 도착 정보에 있는 노선을 먼저 오는 순서로 (도착 정보가 없으면 정류장 한 줄 그대로)
 * 나눈 줄은 노선 하나짜리 즐겨찾기처럼 만들어 기존 줄 그리기([busRow])를 그대로 쓴다.
 */
object StopRows {
    fun split(fav: Favorite, data: StopArrivals?): List<Favorite> {
        val stopName = BusFavorites.labels(fav, null).second.let { if (parseRouteFilter(fav.routeFilter).size == 1) it else fav.title }
        val chosen = parseRouteFilter(fav.routeFilter).toList()
        val arrivals = data?.arrivals.orEmpty().sortedForDisplay()
        val keys: List<Pair<String, String>> = if (chosen.isNotEmpty()) {
            // 고른 노선: ID 또는 번호. 이름은 도착 정보에서 찾고, 없으면 그대로
            chosen.map { key ->
                val a = arrivals.firstOrNull { it.routeId == key || it.routeNo == key }
                key to (a?.let { BusFavorites.routeName(it.routeNo, it.routeType) } ?: key)
            }
        } else {
            arrivals.mapNotNull { a -> (a.routeId ?: a.routeNo).let { it to BusFavorites.routeName(a.routeNo, a.routeType) } }
                .distinctBy { it.first }
        }
        if (keys.size <= 1 && chosen.isEmpty()) return listOf(fav)
        return keys.map { (key, name) -> fav.copy(routeFilter = key, title = "${name}번 · $stopName") }
    }
}

/** 위젯에 그릴 내용을 계산한다. 지하철은 시간표로, 버스는 마지막으로 받은 도착 정보로. */
object WidgetData {
    /**
     * 버스 도착 정보를 이보다 오래 쓰지 않는다. 그 사이에는 받은 시각부터 지난 시간만큼 줄여 보여 준다.
     * 예전 5분은 버스가 실제로 오가는 것에 비해 너무 늦게 바뀌었다. 프록시가 30초 캐시를 하므로 2분이면 부담이 적다.
     */
    const val BUS_REUSE_MS = 2 * 60_000L

    suspend fun load(context: Context, config: WidgetConfig, maxRows: Int = WidgetConfig.MAX_ROWS): WidgetState {
        val app = context.transitApp
        val now = LocalDateTime.now()
        val all = app.favorites.all()
        val favs = config.select(all).take(maxRows)
        val groups = if (config.source == WidgetSource.GROUP && config.title.isBlank()) app.favorites.allGroups() else emptyList()

        // 버스 정류장은 같은 정류장을 한 번만, 동시에 묻는다.
        val stops = favs.filter { it.type == FavoriteType.BUS_STOP }.map { it.placeKey }.distinct()
        val busData: Map<String, StopArrivals?> = coroutineScope {
            stops.map { id -> async { id to busFor(context, id) } }.awaitAll().toMap()
        }

        var nextChange: LocalDateTime? = null
        fun wantAt(at: LocalDateTime) {
            val cur = nextChange
            if (cur == null || at.isBefore(cur)) nextChange = at
        }
        val nextMinute = now.withSecond(0).withNano(0).plusMinutes(1)

        val rows = favs.flatMap { fav ->
            when (fav.type) {
                FavoriteType.SUBWAY -> {
                    val (row, wake) = subwayRow(context, fav, now)
                    if (wake != null) wantAt(wake)
                    listOf(row)
                }
                FavoriteType.BUS_STOP -> {
                    val data = busData[fav.placeKey]
                    // 설정에서 켜면 정류장 하나를 버스마다 한 줄로 (고른 노선이 있으면 그 순서대로)
                    val parts = if (config.expandStops) StopRows.split(fav, data) else listOf(fav)
                    parts.map { part ->
                        val (row, counting) = busRow(context, part, data, now)
                        if (counting) wantAt(nextMinute)
                        row
                    }
                }
            }
        }.take(WidgetConfig.MAX_ROWS)
        return WidgetState(
            header = config.header(groups),
            updatedAt = now.format(DateTimeFormatter.ofPattern("HH:mm")),
            showTime = config.showTime,
            showTitle = config.showTitle,
            bgOpacity = config.bgOpacity,
            textTone = config.textTone,
            maxItems = config.maxItems,
            theme = config.theme,
            rows = rows,
            noFavorites = all.isEmpty(),
            nextChange = nextChange,
            autoHeader = config.title.isBlank() && config.source != WidgetSource.GROUP,
        )
    }

    /** 최근(5분) 받은 정보가 있으면 그대로, 없으면 새로 받는다. 실패하면 남아 있는 것이라도. */
    private suspend fun busFor(context: Context, stopId: String): StopArrivals? {
        val bus = context.transitApp.bus
        val cached = bus.lastKnown(stopId)
        if (cached != null && System.currentTimeMillis() - cached.fetchedAt < BUS_REUSE_MS) return cached
        return bus.arrivals(stopId).getOrNull() ?: cached
    }

    private suspend fun subwayRow(context: Context, fav: Favorite, now: LocalDateTime): Pair<WidgetRow, LocalDateTime?> {
        val app = context.transitApp
        val dir = Direction.valueOf(fav.direction ?: Direction.BANSEOK.name)
        val deps = app.timetables.departures(fav.placeKey, dir, now)
        val next = TimetableEngine.upcoming(deps, now, 2)
        val catchable = TimetableEngine.firstCatchable(deps, now, fav.walkMinutes)
        val first = next.firstOrNull()
        val at = first?.let { TimetableEngine.toDateTime(TimetableEngine.serviceDate(now), it.minuteOfServiceDay) }
        // 다음 열차가 30분 넘게 남았으면 그 5분 전까지 다시 그리지 않는다.
        val wake = at?.let { if (it.isAfter(now.plusMinutes(30))) it.minusMinutes(5) else now.withSecond(0).withNano(0).plusMinutes(1) }
        val mins = first?.let { TimetableEngine.minutesUntil(it, now) }
        val leave = catchable?.let { TimetableEngine.minutesUntilLeave(it, now, fav.walkMinutes) }
        val row = WidgetRow(
            title = SubwayFavorites.labels(fav).first,
            subtitle = SubwayFavorites.labels(fav).second,
            big = when { mins == null -> "종료"; mins <= 0 -> "곧"; else -> "${mins}분" },
            small = when {
                first == null -> "운행 끝"
                fav.walkMinutes > 0 && leave != null -> if (leave <= 0) "지금 출발" else "${leave}분 후 출발"
                else -> "${first.clock} 출발"
            },
            urgent = (mins ?: 99) <= 3 || (leave != null && leave <= 0),
            station = fav.placeKey,
            direction = dir.name,
            next = next.getOrNull(1)?.let { "다음 ${TimetableEngine.minutesUntil(it, now)}분 · ${it.clock}" },
        )
        return row to wake
    }

    /** 버스 한 줄. 두 번째 값은 1분마다 다시 그려 숫자를 줄일지. */
    private suspend fun busRow(context: Context, fav: Favorite, data: StopArrivals?, now: LocalDateTime): Pair<WidgetRow, Boolean> {
        val app = context.transitApp
        val routes = parseRouteFilter(fav.routeFilter)
        val elapsedMs = data?.let { (System.currentTimeMillis() - it.fetchedAt).coerceAtLeast(0) } ?: 0L
        val list = data?.arrivals.orEmpty()
            .filter { it.matchesRouteFilter(routes) }
            .sortedForDisplay()
        val a: BusArrival? = list.firstOrNull()
        // 두 번째로 오는 버스 (차고지 대기가 아닌 것만)
        val second = list.drop(1).firstOrNull { !it.isWaitingAtGarage }?.let { b ->
            val sec = b.seconds ?: b.minutes?.times(60) ?: return@let null
            val m = ((sec - elapsedMs / 1000) / 60).toInt().coerceAtLeast(0)
            "다음 " + (if (routes.size == 1) "" else "${b.routeNo} ") + (if (m <= 0) "곧" else "${m}분")
        }
        // 차고지 대기 버스는 남은 시간 대신 기점 출발 예정 시각 (배차 간격 기준 예상)
        var waitingEta: Int? = null
        val waiting = a?.takeIf { it.isWaitingAtGarage }?.let { w ->
            val route = w.routeId?.let { app.busNetwork.route(it) }
            val dayKey = app.timetables.dayTypeFor(now).key
            val learned = w.routeId?.let { app.departures.minutes(it, dayKey) }.orEmpty()
            val nowMin = now.hour * 60 + now.minute
            // 출발 전 버스가 이 정류장에 올 예상 (기점 출발 + 걸리는 시간)
            waitingEta = BusNetworkMath.waitingDeparture(route, dayKey, nowMin, learned)?.let { dep ->
                val offsets = w.routeId?.let { runCatching { app.eta.offsets(it, data?.busNodeId ?: fav.placeKey) }.getOrNull() }.orEmpty()
                BusEtaMath.pick(offsets, w.destination)?.takeIf { BusEtaMath.worthShowing(it) }?.let { BusEtaMath.arriveMinute(dep, it) }
            }
            BusNetworkMath.waitingLabel(route, dayKey, nowMin, learned).first
        }
        // 받은 뒤 지난 시간만큼 뺀 남은 분
        val remain = a?.takeIf { waiting == null }?.let { arr ->
            val sec = arr.seconds ?: arr.minutes?.times(60) ?: return@let null
            ((sec - elapsedMs / 1000) / 60).toInt().coerceAtLeast(0)
        }
        // 버스 줄이 있으면 화면이 켜져 있는 동안 1분마다 다시 그린다. 2분이 지나면 그때 새로 받는다.
        // (알람은 화면이 꺼져 있으면 깨우지 않는다. 켜면 바로 맞춰진다.)
        val counting = true
        // 버스 번호를 크게, 정류장 이름을 아래에. 위젯은 글자가 많으면 복잡해서 'OO 방면'은 쓰지 않는다.
        val (routeLabel, stopLabel) = BusFavorites.labels(fav, a?.routeNo)
        // 사용자가 적은 글(예: "학교 가는 길")이 있으면 정류장 이름 대신. 같은 버스를 여러 곳에 저장했을 때 구분된다.
        val note = fav.note.trim().ifBlank { null }
        val row = WidgetRow(
            title = routeLabel ?: stopLabel,
            subtitle = note ?: if (routeLabel != null) stopLabel else "버스",
            big = waiting?.removeSuffix(" 출발") ?: remain?.let { if (it <= 0) "곧" else "${it}분" } ?: "-",
            small = when {
                waiting != null -> waitingEta?.let { "${BusNetworkMath.minuteToClock(it)}쯤 도착" } ?: "차고지 대기"
                data == null -> "눌러서 새로고침"
                a == null -> "도착 예정 없음"
                else -> a.stopsAway?.let { "${it}정거장 전" } ?: "도착 예정"
            },
            urgent = waiting == null && remain != null && remain <= 2,
            stopId = fav.placeKey,
            next = second,
            place = stopLabel,
        )
        return row to counting
    }
}
