package com.daejeontransit.app.widget

import android.content.Context
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.currentState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.daejeontransit.app.data.bus.BusNetworkMath
import com.daejeontransit.app.data.bus.BusRepository
import com.daejeontransit.app.data.directions.Leg
import com.daejeontransit.app.data.directions.Pattern
import com.daejeontransit.app.data.directions.Place
import com.daejeontransit.app.data.directions.PlannedTrip
import com.daejeontransit.app.data.directions.RaptorEngine
import com.daejeontransit.app.data.directions.TravelMode
import com.daejeontransit.app.transitApp
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * '나루 경로' 위젯의 설정: 출발·도착(좌표와 이름), 탈것, 최대 환승, 모양.
 * 출발·도착은 좌표로 둔다 (역·정류장 번호나 망 순번은 데이터가 바뀌면 달라질 수 있어서). 길찾기가 좌표에서 가까운
 * 정류장·역까지 걸어서 찾는다. 휴대폰 안 위젯 상태에만 저장한다.
 */
data class RouteWidgetConfig(
    val fromName: String = "",
    val fromLat: Double = 0.0,
    val fromLng: Double = 0.0,
    val toName: String = "",
    val toLat: Double = 0.0,
    val toLng: Double = 0.0,
    val mode: TravelMode = TravelMode.ALL,
    val maxTransfers: Int = RaptorEngine.MAX_TRANSFERS,
    /** 한 화면 최대 경로 수 (0 이면 크기에 맞춰) */
    val maxItems: Int = 0,
    val showTime: Boolean = true,
    val bgOpacity: Int = 100,
    val textTone: WidgetTextTone = WidgetTextTone.AUTO,
    val theme: WidgetTheme = WidgetTheme.AUTO,
) {
    val ready: Boolean get() = fromName.isNotBlank() && toName.isNotBlank()

    /** 머리글: "집 → 학교" */
    val header: String get() = if (ready) "$fromName → $toName" else "나루 경로"

    fun write(p: MutablePreferences) {
        p[FROM_NAME] = fromName.take(MAX_NAME)
        p[FROM_LAT] = fromLat
        p[FROM_LNG] = fromLng
        p[TO_NAME] = toName.take(MAX_NAME)
        p[TO_LAT] = toLat
        p[TO_LNG] = toLng
        p[MODE] = mode.name
        p[MAX_TRANSFERS] = maxTransfers.coerceIn(0, RaptorEngine.MAX_TRANSFERS)
        p[MAX_ITEMS] = maxItems.coerceIn(0, MAX_ROUTES)
        p[SHOW_TIME] = showTime
        p[BG] = bgOpacity.coerceIn(0, 100)
        p[TONE] = textTone.name
        p[THEME] = theme.name
    }

    companion object {
        const val MAX_NAME = 20
        /** 위젯에 보일 경로 최대 개수 */
        const val MAX_ROUTES = 4
        private val FROM_NAME = stringPreferencesKey("route_from_name")
        private val FROM_LAT = doublePreferencesKey("route_from_lat")
        private val FROM_LNG = doublePreferencesKey("route_from_lng")
        private val TO_NAME = stringPreferencesKey("route_to_name")
        private val TO_LAT = doublePreferencesKey("route_to_lat")
        private val TO_LNG = doublePreferencesKey("route_to_lng")
        private val MODE = stringPreferencesKey("route_mode")
        private val MAX_TRANSFERS = intPreferencesKey("route_max_transfers")
        private val MAX_ITEMS = intPreferencesKey("route_max_items")
        private val SHOW_TIME = booleanPreferencesKey("route_show_time")
        private val BG = intPreferencesKey("route_bg")
        private val TONE = stringPreferencesKey("route_tone")
        private val THEME = stringPreferencesKey("route_theme")

        /** 저장된 값이 깨졌거나 없으면 기본값 (좌표가 대전 밖이면 비운다) */
        fun read(p: Preferences): RouteWidgetConfig {
            fun ok(lat: Double?, lng: Double?) = lat != null && lng != null && com.daejeontransit.app.data.directions.PlaceSearch.inDaejeon(lat, lng)
            val fromOk = ok(p[FROM_LAT], p[FROM_LNG])
            val toOk = ok(p[TO_LAT], p[TO_LNG])
            return RouteWidgetConfig(
                fromName = if (fromOk) p[FROM_NAME].orEmpty().take(MAX_NAME) else "",
                fromLat = if (fromOk) p[FROM_LAT]!! else 0.0,
                fromLng = if (fromOk) p[FROM_LNG]!! else 0.0,
                toName = if (toOk) p[TO_NAME].orEmpty().take(MAX_NAME) else "",
                toLat = if (toOk) p[TO_LAT]!! else 0.0,
                toLng = if (toOk) p[TO_LNG]!! else 0.0,
                mode = p[MODE]?.let { runCatching { TravelMode.valueOf(it) }.getOrNull() } ?: TravelMode.ALL,
                maxTransfers = (p[MAX_TRANSFERS] ?: RaptorEngine.MAX_TRANSFERS).coerceIn(0, RaptorEngine.MAX_TRANSFERS),
                maxItems = (p[MAX_ITEMS] ?: 0).coerceIn(0, MAX_ROUTES),
                showTime = p[SHOW_TIME] ?: true,
                bgOpacity = (p[BG] ?: 100).coerceIn(0, 100),
                textTone = p[TONE]?.let { runCatching { WidgetTextTone.valueOf(it) }.getOrNull() } ?: WidgetTextTone.AUTO,
                theme = p[THEME]?.let { runCatching { WidgetTheme.valueOf(it) }.getOrNull() } ?: WidgetTheme.AUTO,
            )
        }
    }
}

/**
 * 경로 한 줄 글 만들기 (순수 계산, 단위 테스트 있음).
 * 제목 "608 → 911" (걷기만이면 "걸어서"), 설명 "18:47 도착 · 서대전네거리 승차", 큰 글 첫 탈것까지 남은 시간, 작은 글 "환승 1 · 37분".
 */
object RouteRowText {
    fun subtitle(arrive: String, board: String?): String = if (board == null) "$arrive 도착" else "$arrive 도착 · $board 승차"

    fun title(rides: List<String>): String = if (rides.isEmpty()) "걸어서" else rides.joinToString(" → ")

    fun small(transfers: Int, durationSec: Int): String {
        val min = (durationSec + 59) / 60
        return (if (transfers == 0) "환승 없이" else "환승 $transfers") + " · ${min}분"
    }

    /** 첫 탈것까지 남은 분 → 큰 글 */
    fun big(minutes: Int?): String = when {
        minutes == null -> "–"
        minutes <= 0 -> "곧"
        else -> "${minutes}분"
    }
}

/** 경로 위젯에 그릴 내용 */
object RouteWidgetData {
    private val TIME = DateTimeFormatter.ofPattern("HH:mm")

    suspend fun load(context: Context, config: RouteWidgetConfig): WidgetState {
        val now = LocalDateTime.now()
        val base = WidgetState(
            header = config.header,
            updatedAt = now.format(TIME),
            showTime = config.showTime,
            showTitle = true,
            bgOpacity = config.bgOpacity,
            textTone = config.textTone,
            maxItems = config.maxItems,
            theme = config.theme,
            rows = emptyList(),
            noFavorites = false,
            nextChange = null,
            openTab = "directions",
        )
        if (!config.ready) return base.copy(emptyText = "위젯을 길게 눌러 출발과 도착을 정해 주세요.")
        val app = context.transitApp
        val trips = runCatching {
            app.directions.plan(
                Place(config.fromLat, config.fromLng, config.fromName),
                Place(config.toLat, config.toLng, config.toName),
                now, TravelMode.BUS, config.maxTransfers,
            )
        }.getOrDefault(emptyList())
        // 버스 경로만 (걷기만 하는 경로는 뺀다)
        val live = trips.filter { it.runningNow && hasRide(it) }.take(RouteWidgetConfig.MAX_ROUTES)
        if (live.isEmpty()) {
            return base.copy(emptyText = if (trips.none(::hasRide)) "이 경로로 가는 버스가 없어요. 가까우면 걸어가도 돼요." else "지금은 버스 운행이 끝났어요. 첫차 시간은 앱 길찾기에서 볼 수 있어요.")
        }
        val rows = live.map { rowFor(context, it, now).copy(link = linkFor(config, it)) }
        return base.copy(rows = rows, nextChange = now.withSecond(0).withNano(0).plusMinutes(1))
    }

    /** ↻ 버튼: 경로들의 첫 버스 정류장 도착 정보를 새로 받는다 */
    suspend fun refresh(context: Context, config: RouteWidgetConfig) {
        if (!config.ready) return
        val app = context.transitApp
        val trips = runCatching {
            app.directions.plan(Place(config.fromLat, config.fromLng, config.fromName), Place(config.toLat, config.toLng, config.toName), LocalDateTime.now(), TravelMode.BUS, config.maxTransfers)
        }.getOrDefault(emptyList())
        trips.filter { it.runningNow && hasRide(it) }.take(RouteWidgetConfig.MAX_ROUTES).mapNotNull { firstBusStop(it)?.second }.distinct()
            .forEach { runCatching { app.bus.arrivals(it, force = true) } }
    }

    private fun hasRide(trip: PlannedTrip) = trip.itinerary.legs.any { it is Leg.Ride }

    private fun linkFor(c: RouteWidgetConfig, trip: PlannedTrip) =
        com.daejeontransit.app.data.directions.RouteLink.of(c.fromName, c.fromLat, c.fromLng, c.toName, c.toLat, c.toLng, com.daejeontransit.app.data.directions.tripSignature(trip))

    /** 첫 탈것이 버스면 (노선ID, 타는 정류장 번호) */
    private fun firstBusStop(trip: PlannedTrip): Pair<String, String>? {
        val ride = trip.itinerary.legs.filterIsInstance<Leg.Ride>().firstOrNull() ?: return null
        val pat = trip.network.patterns[ride.pattern] as? Pattern.Bus ?: return null
        val stopId = trip.network.nodes[pat.nodes[ride.boardIndex]].stopId ?: return null
        return pat.routeId to stopId
    }

    private suspend fun rowFor(context: Context, trip: PlannedTrip, now: LocalDateTime): WidgetRow {
        val net = trip.network
        val it = trip.itinerary
        val rides = it.legs.filterIsInstance<Leg.Ride>()
        val names = rides.map { r ->
            when (val p = net.patterns[r.pattern]) {
                is Pattern.Bus -> p.name
                is Pattern.Subway -> "1호선"
            }
        }
        val first = rides.firstOrNull()
        val boardName = first?.let { net.nodes[net.patterns[it.pattern].nodes[it.boardIndex]].name }
        val arrive = trip.serviceDayStart.plusSeconds(it.arriveSec.toLong())
        // 첫 탈것까지 남은 분: 버스는 실시간 도착(최근 2분 안 정보), 없으면 계산한 출발 시각
        val nowSec = java.time.Duration.between(trip.serviceDayStart, now).seconds.toInt()
        var minutes: Int? = first?.let { (it.startSec - nowSec + 30) / 60 } ?: 0
        var live = false
        firstBusStop(trip)?.let { (routeId, stopId) ->
            val app = context.transitApp
            val data = app.bus.lastKnown(stopId)?.takeIf { System.currentTimeMillis() - it.fetchedAt < WidgetData.BUS_REUSE_MS }
                ?: if (BusRepository.STOP_ID.matches(stopId)) app.bus.arrivals(stopId).getOrNull() else null
            data?.arrivals?.firstOrNull { a -> a.routeId == routeId && !a.isWaitingAtGarage }?.let { a ->
                val sec = a.seconds ?: a.minutes?.times(60)
                if (sec != null) {
                    val elapsed = ((System.currentTimeMillis() - data.fetchedAt) / 1000).toInt().coerceAtLeast(0)
                    minutes = ((sec - elapsed) / 60).coerceAtLeast(0)
                    live = true
                }
            }
        }
        return WidgetRow(
            title = RouteRowText.title(names),
            // 도착 시각을 앞에 (좁으면 정류장 이름이 잘리도록)
            subtitle = RouteRowText.subtitle(arrive.format(TIME), boardName),
            big = if (first == null) "도보" else RouteRowText.big(minutes),
            small = if (first == null) "${(it.durationSec + 59) / 60}분 걸어요" else RouteRowText.small(it.transfers, it.durationSec),
            urgent = first != null && (minutes ?: 99) <= 2,
            next = if (live) "실시간" else first?.let { "${BusNetworkMath.minuteToClock((it.startSec / 60))} 출발 예상" },
        )
    }
}

/**
 * '나루 경로' 위젯: 정한 출발→도착으로 가는 방법을 빠른 순서로. 첫 버스는 실시간 도착.
 * 그리기는 기본 위젯([WidgetContent])과 같아서 크기별 글자 맞춤·점 넘기기·색이 똑같이 적용된다.
 */
class TransitRouteWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val firstPrefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        val first = RouteWidgetData.load(context, RouteWidgetConfig.read(firstPrefs))
        WidgetUpdater.scheduleTick(context, id, first.nextChange)
        provideContent {
            val prefs = currentState<Preferences>()
            val config = RouteWidgetConfig.read(prefs)
            val tick = prefs[WidgetConfig.TICK] ?: 0L
            var state by remember { mutableStateOf(first) }
            LaunchedEffect(config, tick) {
                if (config == RouteWidgetConfig.read(firstPrefs) && tick == (firstPrefs[WidgetConfig.TICK] ?: 0L)) return@LaunchedEffect
                val next = RouteWidgetData.load(context, config)
                state = next
                WidgetUpdater.scheduleTick(context, id, next.nextChange)
            }
            WidgetContent(context, state, screen = 1, page = prefs[WidgetConfig.PAGE] ?: 0, refreshing = prefs[WidgetConfig.REFRESHING] == true)
        }
    }
}

class TransitRouteWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TransitRouteWidget()
}
