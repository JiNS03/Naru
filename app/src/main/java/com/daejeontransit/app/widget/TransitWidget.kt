package com.daejeontransit.app.widget

import androidx.glance.currentState
import androidx.datastore.preferences.core.Preferences
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider as GlanceColor
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.daejeontransit.app.MainActivity
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.theme.DarkTransitPalette
import com.daejeontransit.app.ui.theme.LightTransitPalette
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** 위젯 색. 기본은 앱 테마(TransitPalette)와 같고 시스템 다크 모드를 따른다. 글자색을 고르면 밝게/어둡게 고정. */
private class WColors(val ink: GlanceColor, val sub: GlanceColor, val urgent: GlanceColor, val line: GlanceColor, val bg: GlanceColor?)

private fun colorsFor(state: WidgetState): WColors {
    val a = state.bgOpacity.coerceIn(0, 100) / 100f
    val bg = if (a <= 0f) null else ColorProvider(
        day = LightTransitPalette.surface.copy(alpha = a),
        night = DarkTransitPalette.surface.copy(alpha = a),
    )
    fun pick(light: Color, dark: Color): GlanceColor = when (state.textTone) {
        WidgetTextTone.AUTO -> ColorProvider(day = light, night = dark)
        WidgetTextTone.DARK -> ColorProvider(day = light, night = light)
        WidgetTextTone.LIGHT -> ColorProvider(day = dark, night = dark)
    }
    return WColors(
        ink = pick(LightTransitPalette.ink, DarkTransitPalette.ink),
        sub = pick(LightTransitPalette.subInk, DarkTransitPalette.subInk),
        urgent = pick(LightTransitPalette.urgent, DarkTransitPalette.urgent),
        line = pick(LightTransitPalette.divider, DarkTransitPalette.divider),
        bg = bg,
    )
}

class TransitWidget : GlanceAppWidget() {
    companion object {
        private val SMALL = DpSize(110.dp, 110.dp)
        private val MEDIUM = DpSize(250.dp, 110.dp)
        private val TALL = DpSize(250.dp, 220.dp)
        private val LARGE = DpSize(250.dp, 330.dp)

        /** 위젯 높이에 들어가는 줄 수 (머리글·여백 약 40dp, 한 줄 약 52dp, 실기기에서 잰 값) */
        fun rowsFor(heightDp: Float): Int = ((heightDp - 40f) / 52f).toInt().coerceIn(1, WidgetConfig.MAX_ROWS)
    }

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, TALL, LARGE))

    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // 첫 화면은 바로 계산해서 그린다.
        val firstPrefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        val first = WidgetData.load(context, WidgetConfig.read(firstPrefs))
        WidgetUpdater.scheduleTick(context, id, first.nextChange)
        provideContent {
            // 위젯이 떠 있는 동안 update() 는 이 안만 다시 그린다 (provideGlance 위쪽은 다시 돌지 않음).
            // 그래서 설정과 갱신 신호(tick)를 여기서 읽고, 바뀔 때마다 다시 계산한다.
            // 예전에는 설정을 위에서 한 번만 읽어서, 바꾼 설정이 위젯 세션이 끝날 때까지 반영되지 않았다.
            val prefs = currentState<Preferences>()
            val config = WidgetConfig.read(prefs)
            val tick = prefs[WidgetConfig.TICK] ?: 0L
            var state by remember { mutableStateOf(first) }
            LaunchedEffect(config, tick) {
                if (config == WidgetConfig.read(firstPrefs) && tick == (firstPrefs[WidgetConfig.TICK] ?: 0L)) return@LaunchedEffect
                val next = WidgetData.load(context, config)
                state = next
                WidgetUpdater.scheduleTick(context, id, next.nextChange)
            }
            WidgetContent(context, state)
        }
    }
}

@Composable
private fun WidgetContent(context: Context, state: WidgetState) {
    val size = LocalSize.current
    val small = size.width < 200.dp
    val c = colorsFor(state)
    val base = GlanceModifier.fillMaxSize().cornerRadius(22.dp)
    Column(
        (if (c.bg != null) base.background(c.bg) else base).padding(horizontal = 14.dp, vertical = 12.dp)
            .clickable(actionRunCallback<RefreshAction>()),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                state.header,
                style = TextStyle(color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            // 새로고침 버튼 (누르면 버스 정보를 새로 받는다). 시각을 숨겨도 버튼은 남긴다.
            Text(
                if (state.showTime) "↻ ${state.updatedAt}" else "↻",
                style = TextStyle(color = c.sub, fontSize = if (state.showTime) 12.sp else 16.sp),
                modifier = GlanceModifier.padding(start = 8.dp, top = 2.dp, bottom = 2.dp).clickable(actionRunCallback<RefreshAction>()),
            )
        }
        if (state.rows.isEmpty()) {
            Spacer(GlanceModifier.height(8.dp))
            Text(
                if (state.noFavorites) "앱에서 즐겨찾기를 추가하세요" else "보여 줄 즐겨찾기가 없어요. 위젯을 길게 눌러 설정을 바꿔 보세요.",
                style = TextStyle(color = c.sub, fontSize = 13.sp),
            )
            return@Column
        }
        if (small) {
            SmallRow(context, state.rows.first(), c)
        } else {
            val rows = state.rows.take(TransitWidget.rowsFor(size.height.value))
            rows.forEach { row -> MediumRow(context, row, c) }
        }
    }
}

private fun openIntent(context: Context, row: WidgetRow): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        row.station?.let { putExtra(MainActivity.EXTRA_STATION, it) }
        row.direction?.let { putExtra(MainActivity.EXTRA_DIRECTION, it) }
        row.stopId?.let { putExtra(MainActivity.EXTRA_STOP_ID, it) }
    }

@Composable
private fun SmallRow(context: Context, row: WidgetRow, c: WColors) {
    Column(GlanceModifier.fillMaxSize().padding(top = 4.dp).clickable(actionStartActivity(openIntent(context, row)))) {
        Text(row.title, style = TextStyle(color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        Text(row.subtitle, style = TextStyle(color = c.sub, fontSize = 12.sp), maxLines = 1)
        Spacer(GlanceModifier.defaultWeight())
        Text(row.big, style = TextStyle(color = if (row.urgent) c.urgent else c.ink, fontSize = 30.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        Text(row.small, style = TextStyle(color = c.sub, fontSize = 12.sp), maxLines = 1)
    }
}

@Composable
private fun MediumRow(context: Context, row: WidgetRow, c: WColors) {
    Row(
        GlanceModifier.fillMaxWidth().padding(vertical = 5.dp).clickable(actionStartActivity(openIntent(context, row))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(GlanceModifier.defaultWeight()) {
            Text(row.title, style = TextStyle(color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            Text(row.subtitle, style = TextStyle(color = c.sub, fontSize = 12.sp), maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(row.big, style = TextStyle(color = if (row.urgent) c.urgent else c.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            Text(row.small, style = TextStyle(color = c.sub, fontSize = 11.sp), maxLines = 1)
        }
    }
}

/** 위젯 빈 곳을 누르면 이 위젯의 버스 정보를 새로 받아 다시 그린다. */
class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val config = WidgetConfig.read(getAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId))
        refreshBus(context, config)
        WidgetUpdater.bump(context, glanceId)
    }
}

/** 설정에 해당하는 버스 정류장의 도착 정보를 서버에서 새로 받는다 (캐시 무시). */
internal suspend fun refreshBus(context: Context, config: WidgetConfig) {
    val app = context.transitApp
    val stops = config.select(app.favorites.all()).take(WidgetConfig.MAX_ROWS)
        .filter { it.type == FavoriteType.BUS_STOP }.map { it.placeKey }.distinct()
    coroutineScope { stops.map { async { app.bus.arrivals(it, force = true) } }.awaitAll() }
}

class TransitWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TransitWidget()
}
