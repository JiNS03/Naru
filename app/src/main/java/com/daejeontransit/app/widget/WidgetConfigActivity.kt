package com.daejeontransit.app.widget

import kotlinx.coroutines.flow.first
import com.daejeontransit.app.data.fav.FavGroup
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Slider
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.lifecycleScope
import com.daejeontransit.app.data.ThemeMode
import com.daejeontransit.app.data.fav.Favorite
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.components.BadgeKind
import com.daejeontransit.app.ui.components.KindBadge
import com.daejeontransit.app.ui.components.Segmented
import com.daejeontransit.app.ui.theme.TransitColors
import com.daejeontransit.app.ui.theme.TransitTheme
import kotlinx.coroutines.launch

/**
 * 위젯 설정 화면. 홈 화면에 위젯을 놓을 때, 위젯을 길게 눌러 '설정'을 고를 때, 앱 설정 탭에서 열린다.
 * 위젯마다 무엇을 띄울지 따로 저장한다.
 */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // 기본값은 '취소': 설정하지 않고 나가면 런처가 새 위젯을 놓지 않는다.
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        // 다른 앱이 이 화면을 열어 남의 위젯 번호를 넘기지 못하게, 우리 위젯인지 확인한다.
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID || info?.provider?.packageName != packageName) {
            finish()
            return
        }
        enableEdgeToEdge()
        // 화면을 그리기 전에 지금 설정·즐겨찾기·테마를 한 번에 읽는다.
        // 예전에는 빈 화면을 먼저 그리고 설정을 불러와 바뀌면서 들어갈 때 화면이 덜컥거렸다.
        lifecycleScope.launch {
            val app = transitApp
            val glanceId = runCatching { GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(widgetId) }.getOrNull()
            val initial = glanceId?.let {
                runCatching { WidgetConfig.read(getAppWidgetState(this@WidgetConfigActivity, PreferencesGlanceStateDefinition, it)) }.getOrNull()
            } ?: WidgetConfig()
            val favorites = app.favorites.all()
            val groups = app.favorites.allGroups()
            val theme = app.settings.themeMode.first()
            show(widgetId, initial, favorites, groups, theme)
        }
    }

    private fun show(widgetId: Int, initial: WidgetConfig, favorites: List<Favorite>, groups: List<FavGroup>, theme: ThemeMode) {
        setContent {
            val mode by transitApp.settings.themeMode.collectAsState(initial = theme)
            val dark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            TransitTheme(dark = dark) {
                // 글자 기본색을 테마에 맞춘다 (없으면 어두운 모드에서 제목이 검게 나온다).
                Surface(color = TransitColors.Background, contentColor = TransitColors.Ink) {
                    WidgetConfigScreen(initial, favorites, groups, onDone = { save(widgetId, it) })
                }
            }
        }
    }

    private fun save(widgetId: Int, config: WidgetConfig) {
        lifecycleScope.launch {
            val glanceId = GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(widgetId)
            // 설정과 갱신 신호를 함께 저장해야 떠 있는 위젯도 바로 새 설정으로 다시 계산한다.
            updateAppWidgetState(this@WidgetConfigActivity, glanceId) {
                config.write(it)
                it[WidgetConfig.TICK] = System.currentTimeMillis()
            }
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            // 화면은 바로 닫고, 위젯은 앱 범위에서 다시 그린다 (버스 정보를 받는 동안 기다리지 않게).
            val app = applicationContext
            WidgetUpdater.background.launch { TransitWidget().update(app, glanceId) }
            finish()
        }
    }
}

@Composable
private fun WidgetConfigScreen(initial: WidgetConfig, initialFavorites: List<Favorite>, initialGroups: List<FavGroup>, onDone: (WidgetConfig) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.transitApp
    val favorites by app.favorites.favorites.collectAsState(initial = initialFavorites)
    val groups by app.favorites.groups.collectAsState(initial = initialGroups)
    val loaded = true
    var source by remember { mutableStateOf(initial.source) }
    var groupId by remember { mutableStateOf(initial.groupId) }
    var picked by remember { mutableStateOf(initial.picked) }
    var kind by remember { mutableStateOf(initial.kind) }
    var title by remember { mutableStateOf(initial.title) }
    var showTime by remember { mutableStateOf(initial.showTime) }
    var bgOpacity by remember { mutableStateOf(initial.bgOpacity) }
    var textTone by remember { mutableStateOf(initial.textTone) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(groups, source) {
        if (source == WidgetSource.GROUP && groupId == null) groupId = groups.firstOrNull()?.id
    }

    val config = WidgetConfig(source, groupId, picked, kind, title, showTime, bgOpacity, textTone)
    val preview = config.select(favorites)
    val canSave = loaded && when (source) {
        WidgetSource.GROUP -> groupId != null
        WidgetSource.PICK -> picked.isNotEmpty()
        WidgetSource.ORDER -> true
    }

    Column(Modifier.fillMaxSize().background(TransitColors.Background).statusBarsPadding().navigationBarsPadding()) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text("위젯 설정", style = MaterialTheme.typography.headlineMedium)
                Text("이 위젯에 띄울 것을 골라요. 위젯마다 다르게 정할 수 있어요.", style = MaterialTheme.typography.bodyMedium, color = TransitColors.SubInk)
            }
            item { Label("보여 줄 것") }
            items(WidgetSource.entries) { s ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (source == s) TransitColors.PrimarySoft else TransitColors.Surface)
                        .clickable { source = s }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = source == s, onClick = { source = s })
                    Column {
                        Text(s.label, style = MaterialTheme.typography.titleSmall)
                        Text(
                            when (s) {
                                WidgetSource.ORDER -> "즐겨찾기 화면 순서대로 위에서부터"
                                WidgetSource.GROUP -> if (groups.isEmpty()) "즐겨찾기 화면에서 그룹을 먼저 만들어 주세요" else "고른 그룹의 즐겨찾기만"
                                WidgetSource.PICK -> "원하는 것만 골라서, 고른 순서대로"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            if (source == WidgetSource.GROUP && groups.isNotEmpty()) {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        groups.forEach { g ->
                            FilterChip(selected = groupId == g.id, onClick = { groupId = g.id }, label = { Text(g.name) })
                        }
                    }
                }
            }
            if (source != WidgetSource.PICK) {
                item { Label("종류") }
                item { Segmented(WidgetKind.entries.map { it to it.label }, kind, onSelect = { kind = it }) }
            } else {
                item {
                    Label("즐겨찾기 고르기 (${picked.size}/${WidgetConfig.MAX_ROWS})")
                    Text("누른 순서대로 위젯에 나와요. 위젯 크기에 따라 앞에서부터 보여요.", style = MaterialTheme.typography.bodySmall)
                }
                if (favorites.isEmpty()) item { Text("아직 즐겨찾기가 없어요.", color = TransitColors.SubInk) }
                items(favorites, key = { it.id }) { fav ->
                    val order = picked.indexOf(fav.id)
                    PickRow(fav, order, enabled = order >= 0 || picked.size < WidgetConfig.MAX_ROWS) {
                        picked = if (order >= 0) picked - fav.id else picked + fav.id
                    }
                }
            }
            item { Label("위젯 이름") }
            item {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(WidgetConfig.MAX_TITLE) },
                    placeholder = { Text(config.copy(title = "").header(groups)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("갱신 시각 보이기", style = MaterialTheme.typography.titleSmall)
                        Text("위젯 오른쪽 위의 ↻ 12:30", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = showTime, onCheckedChange = { showTime = it })
                }
            }
            item { Label("배경 진하기 · ${if (bgOpacity == 0) "배경 없음" else if (bgOpacity == 100) "불투명" else "$bgOpacity%"}") }
            item {
                Slider(
                    value = bgOpacity.toFloat(),
                    onValueChange = { bgOpacity = ((it / 10).roundToInt() * 10).coerceIn(0, 100) },
                    valueRange = 0f..100f,
                    steps = 9,
                    modifier = Modifier.semantics { contentDescription = "배경 진하기 ${bgOpacity}퍼센트" },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(100 to "불투명", 60 to "반투명", 0 to "배경 없음").forEach { (v, l) ->
                        FilterChip(selected = bgOpacity == v, onClick = { bgOpacity = v }, label = { Text(l) })
                    }
                }
            }
            item { Label("글자색") }
            item {
                Segmented(WidgetTextTone.entries.map { it to it.label }, textTone, onSelect = { textTone = it })
                Text(
                    "배경을 투명하게 했다면 배경화면이 어두우면 밝은 글자, 밝으면 어두운 글자를 고르세요.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            item { Label("미리보기") }
            item { WidgetPreview(config.header(groups), preview.take(3).map { it.title }, bgOpacity, textTone, showTime) }
            item {
                Text(
                    if (preview.isEmpty()) "지금 설정으로는 보여 줄 즐겨찾기가 없어요."
                    else "위젯에 나올 것: " + preview.take(WidgetConfig.MAX_ROWS).joinToString(", ") { it.title },
                    style = MaterialTheme.typography.bodySmall,
                    color = TransitColors.SubInk,
                )
            }
        }
        Box(Modifier.fillMaxWidth().background(TransitColors.Surface).padding(16.dp)) {
            Button(
                onClick = { scope.launch { onDone(config) } },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text("위젯에 적용", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun PickRow(fav: Favorite, order: Int, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp))
            .background(if (order >= 0) TransitColors.PrimarySoft else TransitColors.Surface)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KindBadge(if (fav.type == FavoriteType.SUBWAY) BadgeKind.LINE1 else if (fav.routeFilter.isBlank()) BadgeKind.STOP else BadgeKind.ROUTE)
        Text(fav.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1,
            color = if (enabled) TransitColors.Ink else TransitColors.Faint)
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(if (order >= 0) TransitColors.Primary else TransitColors.Track),
            contentAlignment = Alignment.Center,
        ) {
            if (order >= 0) Text("${order + 1}", color = TransitColors.OnPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TransitColors.SubInk)
}

/** 위젯 모양 미리보기. 배경화면 대신 밝은·어두운 줄무늬 위에 그려 투명도와 글자색을 확인한다. */
@Composable
private fun WidgetPreview(header: String, titles: List<String>, bgOpacity: Int, tone: WidgetTextTone, showTime: Boolean) {
    val darkSystem = isSystemInDarkTheme()
    val palette = if (darkSystem) com.daejeontransit.app.ui.theme.DarkTransitPalette else com.daejeontransit.app.ui.theme.LightTransitPalette
    val ink = when (tone) {
        WidgetTextTone.AUTO -> palette.ink
        WidgetTextTone.DARK -> com.daejeontransit.app.ui.theme.LightTransitPalette.ink
        WidgetTextTone.LIGHT -> com.daejeontransit.app.ui.theme.DarkTransitPalette.ink
    }
    val sub = when (tone) {
        WidgetTextTone.AUTO -> palette.subInk
        WidgetTextTone.DARK -> com.daejeontransit.app.ui.theme.LightTransitPalette.subInk
        WidgetTextTone.LIGHT -> com.daejeontransit.app.ui.theme.DarkTransitPalette.subInk
    }
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF2E3A59), Color(0xFF7FA7D9), Color(0xFFF1E3C8))))
            .padding(16.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(palette.surface.copy(alpha = bgOpacity / 100f))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row {
                Text(header, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(if (showTime) "↻ 12:30" else "↻", color = sub, fontSize = 12.sp)
            }
            if (titles.isEmpty()) Text("보여 줄 즐겨찾기가 없어요", color = sub, fontSize = 13.sp)
            titles.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t, color = ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                    Text("5분", color = ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
