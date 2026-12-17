package com.daejeontransit.app.widget

import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.layout.Box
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
    /**
     * 런처가 알려 주는 실제 크기로 그린다. 예전에는 미리 정한 크기 몇 개(Responsive) 중 들어가는 가장 큰 것을 받아서
     * 실제보다 작게 계산했다 — 작은 위젯에서 이름이 '…'으로 줄고, 고른 개수보다 적게 나왔다.
     */
    override val sizeMode = SizeMode.Exact

    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // 첫 화면은 바로 계산해서 그린다.
        val firstPrefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        val first = WidgetData.load(context, WidgetConfig.read(firstPrefs))
        WidgetUpdater.scheduleTick(context, id, first.nextChange)
        provideContent {
            // 위젯이 떠 있는 동안 update() 는 이 안만 다시 그린다 (provideGlance 위쪽은 다시 돌지 않음).
            // 그래서 설정과 갱신 신호(tick)를 여기서 읽고, 바뀔 때마다 다시 계산한다.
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
            // 쪽 넘기기·새로고침 표시는 데이터를 다시 계산하지 않고 그림만 바꾼다.
            WidgetContent(context, state, page = prefs[WidgetConfig.PAGE] ?: 0, refreshing = prefs[WidgetConfig.REFRESHING] == true)
        }
    }
}

@Composable
private fun WidgetContent(context: Context, state: WidgetState, page: Int, refreshing: Boolean) {
    val size = LocalSize.current
    val c = colorsFor(state)
    val fs = context.resources.configuration.fontScale
    val m = remember(context) { TextMeasure(context) }
    val plan = WidgetLayout.plan(size.width.value, size.height.value, state.rows.size, state.maxItems, fs)
    val strip = plan.kind == WidgetLayout.Kind.STRIP
    // 바탕을 '위젯 배경'(android:id/background)으로 알린다. 삼성 One UI 홈은 배경을 안 그린 위젯에 자기 반투명 배경을
    // 깔아서, '배경 없음'이 '반투명'처럼 보였다. 배경 없음이면 완전히 투명한 색을 위젯 배경으로 직접 준다.
    val base = GlanceModifier.fillMaxSize().appWidgetBackground().cornerRadius(22.dp)
    Column(
        // 위젯을 누르면 앱의 즐겨찾기 화면 (새로고침은 오른쪽 위 ↻ 버튼)
        base.background(c.bg ?: GlanceColor(Color.Transparent))
            .padding(horizontal = if (strip) 10.dp else 14.dp, vertical = if (strip) 6.dp else 10.dp)
            .clickable(actionStartActivity(favoritesIntent(context))),
        verticalAlignment = if (strip) Alignment.CenterVertically else Alignment.Top,
    ) {
        if (plan.header) Header(state, c, size.width.value - 28f, m, refreshing)
        if (state.rows.isEmpty()) {
            Spacer(GlanceModifier.height(6.dp))
            Text(
                if (state.noFavorites) "앱에서 즐겨찾기를 추가하세요" else "보여 줄 즐겨찾기가 없어요. 위젯을 길게 눌러 설정을 바꿔 보세요.",
                style = TextStyle(color = c.sub, fontSize = 13.sp),
                maxLines = if (strip) 1 else 3,
            )
            return@Column
        }
        val all = state.rows.take(plan.total)
        val range = WidgetLayout.pageRange(plan, page)
        val rows = all.slice(range)
        val pageNo = if (plan.pages > 1) range.first / plan.count.coerceAtLeast(1) + 1 else 1
        when (plan.kind) {
            WidgetLayout.Kind.STRIP -> Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                rows.forEach { row -> StripCell(row, c, plan, m, GlanceModifier.defaultWeight()) }
                // 다 안 들어가면 오른쪽 끝에서 다음 쪽으로 (위젯은 옆으로 밀기를 지원하지 않는다)
                if (plan.pages > 1) PagerButton("›", "$pageNo/${plan.pages}", c, GlanceModifier.width(WidgetLayout.PAGER_DP.dp).fillMaxHeight())
            }
            WidgetLayout.Kind.HERO -> Column(GlanceModifier.fillMaxSize()) {
                HeroCell(rows.first(), c, plan, m, GlanceModifier.defaultWeight())
                if (plan.pages > 1) HeroPager(pageNo, plan.pages, c)
            }
            WidgetLayout.Kind.LIST -> when {
                plan.scroll -> {
                    // 넘치면 위아래로 밀어 본다. 줄 높이는 그대로(글자 배율 1).
                    val rowH = WidgetLayout.scrollRowDp(fs).dp
                    LazyColumn(GlanceModifier.fillMaxSize()) {
                        items(all.size) { i ->
                            ListCell(all[i], c, plan, m, GlanceModifier.height(rowH))
                        }
                    }
                }
                plan.columns == 1 -> Column(GlanceModifier.fillMaxSize()) {
                    rows.forEach { row -> ListCell(row, c, plan, m, GlanceModifier.defaultWeight()) }
                }
                else -> {
                    // 넓고 큰 위젯: 2열
                    val perColumn = (rows.size + 1) / 2
                    Row(GlanceModifier.fillMaxSize()) {
                        rows.chunked(perColumn).forEachIndexed { i, col ->
                            if (i > 0) Spacer(GlanceModifier.width(12.dp))
                            Column(GlanceModifier.defaultWeight().fillMaxHeight()) {
                                col.forEach { row -> ListCell(row, c, plan, m, GlanceModifier.defaultWeight()) }
                                // 열 길이를 맞춰 줄 높이를 같게
                                repeat(perColumn - col.size) { Spacer(GlanceModifier.defaultWeight()) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(state: WidgetState, c: WColors, width: Float, m: TextMeasure, refreshing: Boolean) {
    val time = when {
        refreshing -> "갱신 중…"
        state.showTime -> "↻ ${state.updatedAt}"
        else -> "↻"
    }
    // 새로고침 버튼: 누르기 쉽게 위아래·옆 여백을 넉넉히(약 40dp 높이)
    val buttonW = m.w(time, 12f) + 20f
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (state.showTitle) {
            Text(
                m.fit(state.header, width - buttonW - 4f, 13f),
                style = TextStyle(color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
        } else {
            Spacer(GlanceModifier.defaultWeight())
        }
        Box(
            GlanceModifier.padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp)
                .clickable(actionRunCallback<RefreshAction>()),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(time, style = TextStyle(color = c.sub, fontSize = if (state.showTime || refreshing) 12.sp else 16.sp), maxLines = 1)
        }
    }
}

/** 가로 띠 한 칸: 이름(한 줄) + 큰 숫자 */
@Composable
private fun StripCell(row: WidgetRow, c: WColors, plan: WidgetLayout.Plan, m: TextMeasure, modifier: GlanceModifier) {
    val s = plan.scale
    val w = plan.cellWidth
    Column(modifier.fillMaxHeight().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(m.fit(row.title, w, 12 * s), style = TextStyle(color = c.sub, fontSize = (12 * s).sp, fontWeight = FontWeight.Medium), maxLines = 1)
        Text(m.fit(row.big, w, 18 * s), style = TextStyle(color = if (row.urgent) c.urgent else c.ink, fontSize = (18 * s).sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

/** 띠 오른쪽 끝 넘기기 버튼: › 와 쪽 번호 */
@Composable
private fun PagerButton(arrow: String, label: String, c: WColors, modifier: GlanceModifier) {
    Column(
        modifier.clickable(actionRunCallback<PageAction>(actionParametersOf(PageAction.DELTA to 1))),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(arrow, style = TextStyle(color = c.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        Text(label, style = TextStyle(color = c.sub, fontSize = 10.sp), maxLines = 1)
    }
}

/** 크게 보기 아래 ‹ 1/3 › */
@Composable
private fun HeroPager(pageNo: Int, pages: Int, c: WColors) {
    Row(GlanceModifier.fillMaxWidth().height(WidgetLayout.HERO_PAGER_DP.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            GlanceModifier.width(44.dp).fillMaxHeight().clickable(actionRunCallback<PageAction>(actionParametersOf(PageAction.DELTA to -1))),
            contentAlignment = Alignment.CenterStart,
        ) { Text("‹", style = TextStyle(color = c.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)) }
        Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
            Text("$pageNo/$pages", style = TextStyle(color = c.sub, fontSize = 11.sp))
        }
        Box(
            GlanceModifier.width(44.dp).fillMaxHeight().clickable(actionRunCallback<PageAction>(actionParametersOf(PageAction.DELTA to 1))),
            contentAlignment = Alignment.CenterEnd,
        ) { Text("›", style = TextStyle(color = c.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)) }
    }
}

/** 하나만 크게: 크기에 맞춰 글자를 키운다 */
@Composable
private fun HeroCell(row: WidgetRow, c: WColors, plan: WidgetLayout.Plan, m: TextMeasure, modifier: GlanceModifier) {
    val s = plan.scale
    val w = plan.cellWidth
    fun f(t: String, sp: Float) = m.fit(t, w, sp * s)
    Column(modifier.fillMaxWidth().padding(top = 2.dp)) {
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
private fun ListCell(row: WidgetRow, c: WColors, plan: WidgetLayout.Plan, m: TextMeasure, modifier: GlanceModifier) {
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
    if (plan.compact) {
        // 한 줄: "608 파라곤아파트 ...... 3분" (작은 글은 빼고 이름 · 숫자만)
        val bigOnly = m.w(big, 18 * s)
        val nameW = plan.cellWidth - bigOnly - 10f
        val title = m.fit(row.title, nameW, 14 * s)
        val rest = nameW - m.w(title, 14 * s) - 4f
        val sub = if (rest > 30f && row.subtitle.isNotBlank()) m.fit(row.subtitle, rest, 12 * s) else null
        Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = TextStyle(color = c.ink, fontSize = (14 * s).sp, fontWeight = FontWeight.Bold), maxLines = 1)
                sub?.let { Text(" $it", style = TextStyle(color = c.sub, fontSize = (12 * s).sp), maxLines = 1) }
            }
            Text(big, style = TextStyle(color = if (row.urgent) c.urgent else c.ink, fontSize = (18 * s).sp, fontWeight = FontWeight.Bold), maxLines = 1)
        }
        return
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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

/** 위젯을 누르면 앱의 즐겨찾기 화면으로 (위젯이 보여 주던 목록을 앱에서 그대로 이어 본다) */
private fun favoritesIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(MainActivity.EXTRA_TAB, "favorites")
    }

/** ↻ 버튼: 이 위젯의 버스 정보를 새로 받아 다시 그린다. 받는 동안 '갱신 중…'을 보인다. */
class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, glanceId) { it[WidgetConfig.REFRESHING] = true }
        TransitWidget().update(context, glanceId)
        try {
            val config = WidgetConfig.read(getAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId))
            runCatching { refreshBus(context, config) }
        } finally {
            updateAppWidgetState(context, glanceId) { it[WidgetConfig.REFRESHING] = false }
            WidgetUpdater.bump(context, glanceId)
        }
    }
}

/** ‹ › 버튼: 작은 위젯에서 다음(이전) 쪽을 보인다. 데이터는 다시 받지 않는다. */
class PageAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val delta = parameters[DELTA] ?: 1
        updateAppWidgetState(context, glanceId) { it[WidgetConfig.PAGE] = ((it[WidgetConfig.PAGE] ?: 0) + delta).coerceIn(-1000, 1000) }
        TransitWidget().update(context, glanceId)
    }

    companion object {
        val DELTA = ActionParameters.Key<Int>("delta")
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
