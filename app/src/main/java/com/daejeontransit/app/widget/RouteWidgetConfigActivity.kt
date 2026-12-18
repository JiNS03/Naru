package com.daejeontransit.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.lifecycleScope
import com.daejeontransit.app.data.ThemeMode
import com.daejeontransit.app.data.directions.DirectionsRepository
import com.daejeontransit.app.data.directions.PlaceSearch
import com.daejeontransit.app.data.directions.RaptorEngine
import com.daejeontransit.app.data.directions.TravelMode
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.theme.TransitColors
import com.daejeontransit.app.ui.theme.TransitTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * '나루 경로' 위젯 설정: 출발·도착, 탈것, 최대 환승, 한 화면 경로 수, 모양. 맨 위에 지금 위젯 크기 그대로 미리보기.
 * 홈 화면 런처가 연다 (exported). 넘겨받은 위젯 번호가 이 앱의 경로 위젯인지 확인한다.
 */
class RouteWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // 기본값은 '취소': 설정하지 않고 나가면 런처가 새 위젯을 놓지 않는다.
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID || info?.provider?.className != TransitRouteWidgetReceiver::class.java.name) {
            finish()
            return
        }
        enableEdgeToEdge()
        lifecycleScope.launch {
            val glanceId = runCatching { GlanceAppWidgetManager(this@RouteWidgetConfigActivity).getGlanceIdBy(widgetId) }.getOrNull()
            val initial = glanceId?.let { runCatching { RouteWidgetConfig.read(getAppWidgetState(this@RouteWidgetConfigActivity, PreferencesGlanceStateDefinition, it)) }.getOrNull() }
                ?: RouteWidgetConfig()
            val theme = transitApp.settings.themeMode.first()
            val size = runCatching {
                val o = AppWidgetManager.getInstance(this@RouteWidgetConfigActivity).getAppWidgetOptions(widgetId)
                val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                if (w <= 0 || h <= 0) null else w.toFloat() to h.toFloat()
            }.getOrNull()
            setContent {
                val mode by transitApp.settings.themeMode.collectAsState(initial = theme)
                val dark = when (mode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
                TransitTheme(dark = dark) {
                    Surface(color = TransitColors.Background, contentColor = TransitColors.Ink) {
                        RouteConfigScreen(initial, size) { save(widgetId, it) }
                    }
                }
            }
        }
    }

    private fun save(widgetId: Int, config: RouteWidgetConfig) {
        lifecycleScope.launch {
            val glanceId = GlanceAppWidgetManager(this@RouteWidgetConfigActivity).getGlanceIdBy(widgetId)
            updateAppWidgetState(this@RouteWidgetConfigActivity, glanceId) {
                config.write(it)
                it[WidgetConfig.PAGE] = 0
                it[WidgetConfig.TICK] = System.currentTimeMillis()
            }
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            val app = applicationContext
            WidgetUpdater.background.launch { TransitRouteWidget().update(app, glanceId) }
            if (isTaskRoot) finishAndRemoveTask() else finish()
        }
    }
}

/** 출발·도착 후보 하나 */
private data class Spot(val name: String, val sub: String, val lat: Double, val lng: Double)

@Composable
private fun RouteConfigScreen(initial: RouteWidgetConfig, size: Pair<Float, Float>?, onDone: (RouteWidgetConfig) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var from by remember { mutableStateOf(initial.fromName.takeIf { it.isNotBlank() }?.let { Spot(it, "", initial.fromLat, initial.fromLng) }) }
    var to by remember { mutableStateOf(initial.toName.takeIf { it.isNotBlank() }?.let { Spot(it, "", initial.toLat, initial.toLng) }) }
    var mode by remember { mutableStateOf(initial.mode) }
    var maxTransfers by remember { mutableStateOf(initial.maxTransfers) }
    var maxItems by remember { mutableStateOf(initial.maxItems) }
    var showTime by remember { mutableStateOf(initial.showTime) }
    var bgOpacity by remember { mutableStateOf(initial.bgOpacity) }
    var textTone by remember { mutableStateOf(initial.textTone) }
    var theme by remember { mutableStateOf(initial.theme) }
    /** 지금 고르는 칸: "from" / "to" / null */
    var picking by remember { mutableStateOf(if (initial.ready) null else "from") }
    val scope = rememberCoroutineScope()

    val config = RouteWidgetConfig(
        fromName = from?.name.orEmpty(), fromLat = from?.lat ?: 0.0, fromLng = from?.lng ?: 0.0,
        toName = to?.name.orEmpty(), toLat = to?.lat ?: 0.0, toLng = to?.lng ?: 0.0,
        mode = mode, maxTransfers = maxTransfers, maxItems = maxItems, showTime = showTime,
        bgOpacity = bgOpacity, textTone = textTone, theme = theme,
    )
    var previewState by remember { mutableStateOf<WidgetState?>(null) }
    LaunchedEffect(config) {
        delay(400)
        previewState = runCatching { RouteWidgetData.load(context, config) }.getOrNull()
    }
    val (w, h) = size ?: (252f to 221f)
    // 미리보기는 기본 위젯과 같은 그리기 규칙으로
    val look = WidgetConfig(showTime = showTime, showTitle = true, bgOpacity = bgOpacity, textTone = textTone, maxItems = maxItems, theme = theme)

    Column(Modifier.fillMaxSize().background(TransitColors.Background).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp)) {
            Text("경로 위젯 설정", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            WidgetLivePreview(previewState, look, w, h, fallback = emptyList())
            Text(
                if (size != null) "지금 위젯 크기 그대로예요" else "위젯 크기를 몰라 3×2 크기로 보여 줘요",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Section("어디서 어디로") {
                    EndRow("출발", from, active = picking == "from") { picking = if (picking == "from") null else "from" }
                    EndRow("도착", to, active = picking == "to") { picking = if (picking == "to") null else "to" }
                    if (picking != null) {
                        SpotPicker(
                            hint = if (picking == "from") "출발할 곳 (즐겨찾기·역·정류장·장소)" else "도착할 곳 (즐겨찾기·역·정류장·장소)",
                            onPick = { s ->
                                if (picking == "from") { from = s; picking = if (to == null) "to" else null } else { to = s; picking = null }
                            },
                        )
                    }
                    Hint("위젯에는 이 경로로 가는 방법이 빠른 순서로 나와요. 첫 버스는 정류장 실시간 도착 기준이에요.")
                }
            }
            item {
                Section("어떻게 갈까요") {
                    ChoiceRow(TravelMode.entries.map { it to it.label }, mode) { mode = it }
                    SubLabel("최대 환승")
                    ChoiceRow(listOf(RaptorEngine.MAX_TRANSFERS to "제한 없음", 2 to "2번", 1 to "1번", 0 to "환승 없이"), maxTransfers) { maxTransfers = it }
                    SubLabel("한 화면에 보일 경로")
                    ChipRow((0..RouteWidgetConfig.MAX_ROUTES).map { it to if (it == 0) "자동" else "${it}개" }, maxItems) { maxItems = it }
                    Hint("자동이면 위젯 크기에 맞춰요. 다 안 들어가면 위젯을 눌러 다음 화면으로 넘겨요. 앱 길찾기는 제목 줄을 누르면 열려요.")
                }
            }
            item {
                Section("모양") {
                    SwitchRow("갱신 시각 보이기", "오른쪽 위 ↻ 옆 시각", showTime) { showTime = it }
                    SubLabel("위젯 색")
                    ChoiceRow(WidgetTheme.entries.map { it to it.label }, theme) { theme = it }
                    SubLabel("배경")
                    ChipRow(listOf(100 to "불투명", 60 to "반투명", 0 to "배경 없음"), bgOpacity) { bgOpacity = it }
                    SubLabel("글자색")
                    ChoiceRow(WidgetTextTone.entries.map { it to it.label }, textTone) { textTone = it }
                }
            }
        }
        Box(Modifier.fillMaxWidth().background(TransitColors.Surface).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Button(
                onClick = { scope.launch { onDone(config) } },
                enabled = config.ready,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text(if (config.ready) "위젯에 적용" else "출발과 도착을 정해 주세요", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun EndRow(label: String, spot: Spot?, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp))
            .background(if (active) TransitColors.PrimarySoft else TransitColors.Background)
            .clickable(onClickLabel = "$label 바꾸기", onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = TransitColors.SubInk, modifier = Modifier.padding(end = 12.dp))
        Text(
            spot?.name ?: "골라 주세요",
            style = MaterialTheme.typography.titleSmall,
            color = if (spot == null) TransitColors.Faint else TransitColors.Ink,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(if (active) "닫기" else "바꾸기", style = MaterialTheme.typography.bodySmall, color = TransitColors.Primary)
    }
}

/** 출발·도착 고르기: 비어 있으면 즐겨찾기, 글을 쓰면 역·정류장(앱 안)과 장소(카카오 장소 검색) */
@Composable
private fun SpotPicker(hint: String, onPick: (Spot) -> Unit) {
    val app = androidx.compose.ui.platform.LocalContext.current.transitApp
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<Spot>()) }
    var places by remember { mutableStateOf(emptyList<Spot>()) }
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) {
            // 즐겨찾기한 정류장·역
            val stations = app.directions.stations().associateBy { it.name }
            results = app.favorites.all().mapNotNull { f ->
                when (f.type) {
                    FavoriteType.BUS_STOP -> app.busNetwork.stop(f.placeKey)?.let { s ->
                        if (s.lat == null || s.lng == null) null else Spot(com.daejeontransit.app.data.fav.BusFavorites.labels(f, null).second, "즐겨찾기 정류장", s.lat, s.lng)
                    }
                    FavoriteType.SUBWAY -> stations[f.placeKey]?.let { Spot(DirectionsRepository.stationLabel(it.name), "즐겨찾기 역", it.lat, it.lng) }
                }
            }.distinctBy { it.name }
            places = emptyList()
            return@LaunchedEffect
        }
        delay(250)
        val name = q.removeSuffix("역")
        val stationHits = app.directions.stations().filter { it.name.contains(name) }
            .map { Spot(DirectionsRepository.stationLabel(it.name), "1호선", it.lat, it.lng) }
        val stopHits = app.busNetwork.search(q, limit = 10).mapNotNull { s ->
            if (s.lat == null || s.lng == null) null else Spot(s.name, s.ars?.let { "정류장 $it" } ?: "정류장", s.lat, s.lng)
        }
        results = stationHits + stopHits
        places = if (PlaceSearch.normalize(q) == null) emptyList() else {
            delay(300)
            app.bus.places(q).getOrDefault(emptyList()).map { p ->
                Spot(p.name, listOf(p.category, p.address).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { "장소" }, p.lat, p.lng)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(30) },
            placeholder = { Text(hint) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (query.isBlank() && results.isNotEmpty()) SubLabel("즐겨찾기")
        // 장소를 먼저, 역·정류장은 그 아래 (길찾기와 같은 순서)
        (places + results).take(12).forEach { s ->
            Column(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).clickable { onPick(s.copy(name = s.name.take(RouteWidgetConfig.MAX_NAME))) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(s.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(s.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (query.isNotBlank() && results.isEmpty() && places.isEmpty()) Hint("맞는 곳이 없어요.")
    }
}
