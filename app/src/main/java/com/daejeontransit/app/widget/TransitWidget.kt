package com.daejeontransit.app.widget

import androidx.glance.layout.width
import androidx.glance.layout.fillMaxHeight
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

/**
 * 위젯 색. 바탕은 위젯 색 설정(시스템 따라 / 화이트 / 다크), 글자는 글자색 설정(자동이면 바탕에 맞춤).
 * 낮·밤 두 가지를 넘겨 두면 휴대폰이 다크 모드를 바꿀 때 런처가 알아서 고른다.
 */
private class WColors(val ink: GlanceColor, val sub: GlanceColor, val urgent: GlanceColor, val line: GlanceColor, val bg: GlanceColor?)

private fun colorsFor(state: WidgetState): WColors {
    val a = state.bgOpacity.coerceIn(0, 100) / 100f
    fun surface(night: Boolean) = (if (WidgetColorRule.darkBackground(state.theme, night)) DarkTransitPalette else LightTransitPalette).surface
    val bg = if (a <= 0f) null else ColorProvider(day = surface(false).copy(alpha = a), night = surface(true).copy(alpha = a))
    fun pick(light: Color, dark: Color): GlanceColor = ColorProvider(
        day = if (WidgetColorRule.lightText(state.theme, state.textTone, night = false)) dark else light,
        night = if (WidgetColorRule.lightText(state.theme, state.textTone, night = true)) dark else light,
    )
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
        /**
         * 크기마다 따로 그린다. 런처는 위젯 크기에 들어가는 가장 큰 것을 고른다.
         * 가로 띠(1줄) · 좁은 세로 · 보통 · 넓은 모양을 높이별로 둔다. 배치는 [WidgetLayout] 이 정한다.
         */
        private val SIZES = setOf(
            DpSize(110.dp, 40.dp), DpSize(230.dp, 40.dp), DpSize(345.dp, 40.dp), DpSize(460.dp, 40.dp),
            DpSize(110.dp, 110.dp), DpSize(110.dp, 220.dp),
            DpSize(230.dp, 110.dp), DpSize(230.dp, 220.dp), DpSize(230.dp, 330.dp),
            DpSize(330.dp, 110.dp), DpSize(330.dp, 220.dp), DpSize(330.dp, 330.dp),
        )
    }

    override val sizeMode = SizeMode.Responsive(SIZES)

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
    val c = colorsFor(state)
    val fs = context.resources.configuration.fontScale
    val m = remember(context) { TextMeasure(context) }
    val plan = WidgetLayout.plan(size.width.value, size.height.value, state.rows.size, state.maxItems, fs)
    val strip = plan.kind == WidgetLayout.Kind.STRIP
    val base = GlanceModifier.fillMaxSize().cornerRadius(22.dp)
    Column(
        (if (c.bg != null) base.background(c.bg) else base)
            .padding(horizontal = if (strip) 10.dp else 14.dp, vertical = if (strip) 6.dp else 12.dp)
            .clickable(actionRunCallback<RefreshAction>()),
        verticalAlignment = if (strip) Alignment.CenterVertically else Alignment.Top,
    ) {
        if (plan.header) Header(state, c, size.width.value - 28f, m)
        if (state.rows.isEmpty()) {
            Spacer(GlanceModifier.height(6.dp))
            Text(
                if (state.noFavorites) "앱에서 즐겨찾기를 추가하세요" else "보여 줄 즐겨찾기가 없어요. 위젯을 길게 눌러 설정을 바꿔 보세요.",
                style = TextStyle(color = c.sub, fontSize = 13.sp),
                maxLines = if (strip) 1 else 3,
            )
            return@Column
        }
        val rows = state.rows.take(plan.count)
        when (plan.kind) {
            WidgetLayout.Kind.STRIP -> Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                rows.forEach { row -> StripCell(context, row, c, plan, m, GlanceModifier.defaultWeight()) }
            }
            WidgetLayout.Kind.HERO -> HeroCell(context, rows.first(), c, plan, m)
            WidgetLayout.Kind.LIST -> if (plan.columns == 1) {
                Column(GlanceModifier.fillMaxSize()) {
                    rows.forEach { row -> ListCell(context, row, c, plan, m, GlanceModifier.defaultWeight()) }
                }
            } else {
                // 넓고 큰 위젯: 2열
                val perColumn = (rows.size + 1) / 2
                Row(GlanceModifier.fillMaxSize()) {
                    rows.chunked(perColumn).forEachIndexed { i, col ->
                        if (i > 0) Spacer(GlanceModifier.width(12.dp))
                        Column(GlanceModifier.defaultWeight().fillMaxHeight()) {
                            col.forEach { row -> ListCell(context, row, c, plan, m, GlanceModifier.defaultWeight()) }
                            // 열 길이를 맞춰 줄 높이를 같게
                            repeat(perColumn - col.size) { Spacer(GlanceModifier.defaultWeight()) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(state: WidgetState, c: WColors, width: Float, m: TextMeasure) {
    val time = if (state.showTime) "↻ ${state.updatedAt}" else "↻"
    Row(GlanceModifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            m.fit(state.header, width - m.w(time, 12f) - 12f, 13f),
            style = TextStyle(color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        // 새로고침 버튼 (누르면 버스 정보를 새로 받는다). 시각을 숨겨도 버튼은 남긴다.
        Text(
            time,
            style = TextStyle(color = c.sub, fontSize = if (state.showTime) 12.sp else 16.sp),
            modifier = GlanceModifier.padding(start = 8.dp, top = 2.dp, bottom = 2.dp).clickable(actionRunCallback<RefreshAction>()),
        )
    }
}

/** 가로 띠 한 칸: 이름(한 줄) + 큰 숫자 */
@Composable
private fun StripCell(context: Context, row: WidgetRow, c: WColors, plan: WidgetLayout.Plan, m: TextMeasure, modifier: GlanceModifier) {
    val s = plan.scale
    val w = plan.cellWidth
    Column(
        modifier.fillMaxHeight().padding(horizontal = 4.dp).clickable(actionStartActivity(openIntent(context, row))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(m.fit(row.title, w, 12 * s), style = TextStyle(color = c.sub, fontSize = (12 * s).sp, fontWeight = FontWeight.Medium), maxLines = 1)
        Text(m.fit(row.big, w, 18 * s), style = TextStyle(color = if (row.urgent) c.urgent else c.ink, fontSize = (18 * s).sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

/** 하나만 크게: 크기에 맞춰 글자를 키운다 */
@Composable
private fun HeroCell(context: Context, row: WidgetRow, c: WColors, plan: WidgetLayout.Plan, m: TextMeasure) {
    val s = plan.scale
    val w = plan.cellWidth
    fun f(t: String, sp: Float) = m.fit(t, w, sp * s)
    Column(GlanceModifier.fillMaxSize().padding(top = 4.dp).clickable(actionStartActivity(openIntent(context, row)))) {
        Text(f(row.title, 15f), style = TextStyle(color = c.ink, fontSize = (15 * s).sp, fontWeight = FontWeight.Bold), maxLines = 1)
        Text(f(row.subtitle, 12f), style = TextStyle(color = c.sub, fontSize = (12 * s).sp), maxLines = 1)
        Spacer(GlanceModifier.defaultWeight())
        Text(f(row.big, 30f), style = TextStyle(color = if (row.urgent) c.urgent else c.ink, fontSize = (30 * s).sp, fontWeight = FontWeight.Bold), maxLines = 1)
        Text(f(row.small, 12f), style = TextStyle(color = c.sub, fontSize = (12 * s).sp), maxLines = 1)
        if (plan.showNext) row.next?.let { Text(f(it, 12f), style = TextStyle(color = c.sub, fontSize = (12 * s).sp), maxLines = 1) }
    }
}

/** 목록 한 줄: 남는 높이를 나눠 갖고(가운데 정렬), 공간이 넉넉하면 글자를 키우고 다음 도착을 더한다 */
@Composable
private fun ListCell(context: Context, row: WidgetRow, c: WColors, plan: WidgetLayout.Plan, m: TextMeasure, modifier: GlanceModifier) {
    val s = plan.scale
    // 오른쪽(숫자·상태)은 칸의 55%까지, 왼쪽(이름)은 남는 폭. 넘치면 '…'으로 줄인다.
    val rightMax = plan.cellWidth * 0.55f
    val big = m.fit(row.big, rightMax, 18 * s)
    val small = m.fit(row.small, rightMax, 11 * s)
    val next = row.next?.takeIf { plan.showNext }?.let { m.fit(it, rightMax, 11 * s) }
    val rightW = maxOf(
        m.w(big, 18 * s),
        m.w(small, 11 * s),
        next?.let { m.w(it, 11 * s) } ?: 0f,
    )
    val leftW = plan.cellWidth - rightW - 10f
    Row(
        modifier.fillMaxWidth().clickable(actionStartActivity(openIntent(context, row))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(GlanceModifier.defaultWeight()) {
            Text(m.fit(row.title, leftW, 14 * s), style = TextStyle(color = c.ink, fontSize = (14 * s).sp, fontWeight = FontWeight.Bold), maxLines = 1)
            Text(m.fit(row.subtitle, leftW, 12 * s), style = TextStyle(color = c.sub, fontSize = (12 * s).sp), maxLines = 1)
        }
        Column(GlanceModifier.padding(start = 8.dp), horizontalAlignment = Alignment.End) {
            Text(big, style = TextStyle(color = if (row.urgent) c.urgent else c.ink, fontSize = (18 * s).sp, fontWeight = FontWeight.Bold), maxLines = 1)
            Text(small, style = TextStyle(color = c.sub, fontSize = (11 * s).sp), maxLines = 1)
            next?.let { Text(it, style = TextStyle(color = c.sub, fontSize = (11 * s).sp), maxLines = 1) }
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

/**
 * 위젯 글자 폭을 이 휴대폰 글꼴로 실제로 잰다 (dp). 위젯 글자는 넘치면 '…' 없이 잘리므로 미리 줄인다.
 * 글자 크기는 sp 라 휴대폰 글자 크기 설정이 반영된다. 굵은 글씨·런처 차이를 생각해 5% 넉넉히 잡는다.
 */
internal class TextMeasure(context: Context) {
    private val dm = context.resources.displayMetrics
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    fun w(text: String, sp: Float): Float {
        paint.textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, sp, dm)
        return paint.measureText(text) / dm.density * 1.05f
    }

    fun fit(text: String, widthDp: Float, sp: Float): String = WidgetLayout.fit(text, widthDp) { w(it, sp) }
}

class TransitWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TransitWidget()
}
