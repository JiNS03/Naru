package com.daejeontransit.app.widget

import com.daejeontransit.app.data.fav.SubwayFavorites
import com.daejeontransit.app.data.fav.BusFavorites
import android.content.Context
import com.daejeontransit.app.data.bus.BusArrival
import com.daejeontransit.app.data.bus.BusNetworkMath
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
)

data class WidgetState(
    val header: String,
    val updatedAt: String,
    val showTime: Boolean,
    val bgOpacity: Int = 100,
    val textTone: WidgetTextTone = WidgetTextTone.AUTO,
    val maxItems: Int = 0,
    val rows: List<WidgetRow>,
    /** 즐겨찾기가 하나도 없는지 (안내 문구를 다르게) */
    val noFavorites: Boolean,
    /** 다음에 위젯 숫자가 바뀌는 시각. 없으면 null (더 그릴 필요 없음). */
    val nextChange: LocalDateTime?,
)

/** 위젯에 그릴 내용을 계산한다. 지하철은 시간표로, 버스는 마지막으로 받은 도착 정보로. */
object WidgetData {
    /** 버스 도착 정보를 이보다 오래 쓰지 않는다. 그 사이에는 받은 시각부터 지난 시간만큼 줄여 보여 준다. */
    const val BUS_REUSE_MS = 5 * 60_000L

    /** 이보다 오래된 버스 정보는 숫자를 세지 않는다 (위젯을 1분마다 다시 그리지 않게). */
    private const val BUS_COUNTDOWN_MS = 10 * 60_000L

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

        val rows = favs.map { fav ->
            when (fav.type) {
                FavoriteType.SUBWAY -> {
                    val (row, wake) = subwayRow(context, fav, now)
                    if (wake != null) wantAt(wake)
                    row
                }
                FavoriteType.BUS_STOP -> {
                    val data = busData[fav.placeKey]
                    val (row, counting) = busRow(context, fav, data, now)
                    if (counting) wantAt(nextMinute)
                    row
                }
            }
        }
        return WidgetState(
            header = config.header(groups),
            updatedAt = now.format(DateTimeFormatter.ofPattern("HH:mm")),
            showTime = config.showTime,
            bgOpacity = config.bgOpacity,
            textTone = config.textTone,
            maxItems = config.maxItems,
            rows = rows,
            noFavorites = all.isEmpty(),
            nextChange = nextChange,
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
        val waiting = a?.takeIf { it.isWaitingAtGarage }?.let { w ->
            val route = w.routeId?.let { app.busNetwork.route(it) }
            val dayKey = app.timetables.dayTypeFor(now).key
            BusNetworkMath.waitingLabel(route, dayKey, now.hour * 60 + now.minute, w.routeId?.let { app.departures.minutes(it, dayKey) }.orEmpty()).first
        }
        // 받은 뒤 지난 시간만큼 뺀 남은 분
        val remain = a?.takeIf { waiting == null }?.let { arr ->
            val sec = arr.seconds ?: arr.minutes?.times(60) ?: return@let null
            ((sec - elapsedMs / 1000) / 60).toInt().coerceAtLeast(0)
        }
        val counting = remain != null && remain in 1..30 && elapsedMs < BUS_COUNTDOWN_MS
        // 버스 번호를 크게, 정류장 이름을 아래에. 위젯은 글자가 많으면 복잡해서 'OO 방면'은 쓰지 않는다.
        val (routeLabel, stopLabel) = BusFavorites.labels(fav, a?.routeNo)
        val row = WidgetRow(
            title = routeLabel ?: stopLabel,
            subtitle = if (routeLabel != null) stopLabel else "버스",
            big = waiting?.removeSuffix(" 출발") ?: remain?.let { if (it <= 0) "곧" else "${it}분" } ?: "-",
            small = when {
                waiting != null -> "차고지 대기"
                data == null -> "눌러서 새로고침"
                a == null -> "도착 예정 없음"
                else -> a.stopsAway?.let { "${it}정거장 전" } ?: "도착 예정"
            },
            urgent = waiting == null && remain != null && remain <= 2,
            stopId = fav.placeKey,
            next = second,
        )
        return row to counting
    }
}
