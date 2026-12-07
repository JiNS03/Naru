package com.daejeontransit.app.widget

import com.daejeontransit.app.data.bus.BusNetworkMath
import com.daejeontransit.app.data.bus.sortedForDisplay
import com.daejeontransit.app.data.bus.matchesRouteFilter
import com.daejeontransit.app.data.bus.parseRouteFilter
import android.content.Context
import com.daejeontransit.app.data.fav.FavoriteRepository
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.data.subway.Direction
import com.daejeontransit.app.data.subway.TimetableEngine
import com.daejeontransit.app.transitApp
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
)

data class WidgetState(
    val header: String,
    val updatedAt: String,
    val rows: List<WidgetRow>,
    /** 다음에 위젯 숫자가 바뀌는 시각(지하철 출발). 없으면 null. */
    val nextChange: LocalDateTime?,
)

/** 위젯에 그릴 내용을 계산한다. 지하철은 시간표로, 버스는 프록시 캐시/호출로. */
object WidgetData {
    suspend fun load(context: Context, maxRows: Int = 3): WidgetState {
        val app = context.transitApp
        val now = LocalDateTime.now()
        val groups = app.favorites.allGroups()
        val active = FavoriteRepository.activeGroup(groups, now.hour * 60 + now.minute)
        val all = app.favorites.all()
        val favs = (if (active != null) all.filter { it.groupId == active.id } else all).ifEmpty { all }.take(maxRows)

        var nextChange: LocalDateTime? = null
        val rows = favs.map { fav ->
            when (fav.type) {
                FavoriteType.SUBWAY -> {
                    val dir = Direction.valueOf(fav.direction ?: Direction.BANSEOK.name)
                    val deps = app.timetables.departures(fav.placeKey, dir, now)
                    val next = TimetableEngine.upcoming(deps, now, 2)
                    val catchable = TimetableEngine.firstCatchable(deps, now, fav.walkMinutes)
                    next.firstOrNull()?.let {
                        val at = TimetableEngine.toDateTime(TimetableEngine.serviceDate(now), it.minuteOfServiceDay)
                        val current = nextChange
                        if (current == null || at.isBefore(current)) nextChange = at
                    }
                    val first = next.firstOrNull()
                    val mins = first?.let { TimetableEngine.minutesUntil(it, now) }
                    val leave = catchable?.let { TimetableEngine.minutesUntilLeave(it, now, fav.walkMinutes) }
                    WidgetRow(
                        title = fav.title,
                        subtitle = "${fav.placeKey} · ${dir.shortLabel}",
                        big = when { mins == null -> "종료"; mins <= 0 -> "곧"; else -> "${mins}분" },
                        small = when {
                            first == null -> "운행 끝"
                            fav.walkMinutes > 0 && leave != null -> if (leave <= 0) "지금 출발" else "${leave}분 후 출발"
                            else -> first.clock
                        },
                        urgent = (mins ?: 99) <= 3 || (leave != null && leave <= 0),
                        station = fav.placeKey,
                        direction = dir.name,
                    )
                }
                FavoriteType.BUS_STOP -> {
                    val routes = parseRouteFilter(fav.routeFilter)
                    val data = app.bus.arrivals(fav.placeKey).getOrNull() ?: app.bus.lastKnown(fav.placeKey)
                    val a = data?.arrivals.orEmpty()
                        .filter { it.matchesRouteFilter(routes) }
                        .sortedForDisplay()
                        .firstOrNull()
                    // 차고지 대기 버스는 남은 시간 대신 기점 출발 예정 시각 (배차 간격 기준 예상)
                    val waiting = a?.takeIf { it.isWaitingAtGarage }?.let { w ->
                        val route = w.routeId?.let { app.busNetwork.route(it) }
                        BusNetworkMath.waitingLabel(route, app.timetables.dayTypeFor(now).key, now.hour * 60 + now.minute).first
                    }
                    WidgetRow(
                        title = fav.title,
                        subtitle = a?.routeNo ?: "버스",
                        big = waiting?.removeSuffix(" 출발") ?: a?.minutes?.let { if (it <= 0) "곧" else "${it}분" } ?: "-",
                        small = if (waiting != null) "차고지 대기" else a?.stopsAway?.let { "${it}정거장 전" } ?: "탭해서 새로고침",
                        urgent = waiting == null && (a?.minutes ?: 99) <= 2,
                        stopId = fav.placeKey,
                    )
                }
            }
        }
        return WidgetState(
            header = active?.name ?: "즐겨찾기",
            updatedAt = now.format(DateTimeFormatter.ofPattern("HH:mm")) + " 기준",
            rows = rows,
            nextChange = nextChange,
        )
    }
}
