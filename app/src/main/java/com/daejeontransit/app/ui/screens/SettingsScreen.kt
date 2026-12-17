package com.daejeontransit.app.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import com.daejeontransit.app.data.ProblemReport
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.OutlinedTextField
import com.daejeontransit.app.widget.WidgetConfigActivity
import com.daejeontransit.app.widget.WidgetConfig
import com.daejeontransit.app.widget.TransitWidgetReceiver
import com.daejeontransit.app.widget.TransitWidget
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.GlanceAppWidgetManager
import android.content.Intent
import android.content.Context
import android.content.ComponentName
import android.appwidget.AppWidgetManager
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.ui.components.RadiusDropdown
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.daejeontransit.app.LocalRequestNotifications
import com.daejeontransit.app.data.FavoriteKind
import com.daejeontransit.app.data.Settings
import com.daejeontransit.app.data.StartTab
import com.daejeontransit.app.data.ThemeMode
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.components.TransitCard
import com.daejeontransit.app.ui.theme.TransitColors
import kotlinx.coroutines.launch

private val LEAD_CHOICES = listOf(10, 20, 30, 45, 60)

/** 개인 설정. 모두 기기 안(DataStore)에만 저장한다. */
@Composable
fun SettingsScreen() {
    val app = LocalContext.current.transitApp
    val s = app.settings
    val scope = rememberCoroutineScope()
    val requestNotifications = LocalRequestNotifications.current

    val theme by s.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
    val startTab by s.startTab.collectAsState(initial = StartTab.FAVORITES)
    val favKind by s.favoriteKind.collectAsState(initial = FavoriteKind.ALL)
    val alertsOn by s.lastTrainAlertsEnabled.collectAsState(initial = true)
    val lead by s.lastTrainLeadMinutes.collectAsState(initial = Settings.DEFAULT_LEAD)
    val radius by s.nearbyRadiusMeters.collectAsState(initial = Settings.DEFAULT_RADIUS)
    val recent by s.recentSearches.collectAsState(initial = emptyList())
    val defaultStation by s.defaultStation.collectAsState(initial = null)
    val favorites by app.favorites.favorites.collectAsState(initial = emptyList())
    var stations by remember { mutableStateOf(emptyList<String>()) }
    var pickingStation by remember { mutableStateOf(false) }
    val context = LocalContext.current
    /** 홈 화면에 놓인 위젯: (위젯 번호, 설정 요약) */
    var widgets by remember { mutableStateOf(emptyList<Pair<Int, String>>()) }
    // 위젯 설정 화면에서 돌아올 때마다 목록을 다시 읽는다.
    LifecycleResumeEffect(Unit) {
        val job = scope.launch { widgets = placedWidgets(context) }
        onPauseOrDispose { job.cancel() }
    }
    var versions by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        versions = listOfNotNull(
            "지하철 시간표 ${app.timetables.version()}",
            app.busNetwork.version()?.let { "버스 노선 $it" },
        ).joinToString(" · ") + app.directions.attribution().takeIf { it.isNotBlank() }?.let { "\n길찾기: $it" }.orEmpty()
    }

    fun rescheduleAlerts() = scope.launch { app.lastTrainScheduler.rescheduleAll() }

    LazyColumn(
        Modifier.fillMaxSize().background(TransitColors.Background),
        contentPadding = PaddingValues(start = 12.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("설정", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 8.dp, top = 14.dp))
        }
        item {
            Section("화면") {
                Label("테마")
                Chips(ThemeMode.entries, theme, { it.label }) { scope.launch { s.setThemeMode(it) } }
                Label("앱을 열면 처음 보일 화면")
                Chips(StartTab.entries, startTab, { it.label }) { scope.launch { s.setStartTab(it) } }
                Help("다음에 앱을 열 때부터 적용돼요.")
                Label("하단 탭 순서")
                Help("하단 탭을 꾹 누르면 탭이 흔들리고, 끌어서 순서를 바꿀 수 있어요.")
                OutlinedButton(onClick = { scope.launch { s.setTabOrder(Settings.DEFAULT_TAB_ORDER) } }) { Text("기본 순서로 되돌리기") }
                Label("즐겨찾기에서 처음 보일 분류")
                Chips(FavoriteKind.entries, favKind, { it.label }) { scope.launch { s.setFavoriteKind(it) } }
            }
        }
        item {
            Section("지하철") {
                Label("기본 역")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(defaultStation?.let { "${it}역" } ?: "정하지 않음 · 마지막에 본 역으로 열려요", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { scope.launch { stations = app.timetables.stations(); pickingStation = true } }) { Text("바꾸기") }
                }
                Help("지하철 탭을 열면 이 역부터 보여 줘요. 즐겨찾기에서 누른 역은 그 역으로 열려요.")
            }
        }
        item {
            Section("위젯") {
                if (widgets.isEmpty()) {
                    Text("홈 화면에 놓인 나루 위젯이 없어요.", style = MaterialTheme.typography.bodyMedium, color = TransitColors.SubInk)
                } else {
                    widgets.forEachIndexed { i, (id, summary) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("위젯 ${i + 1}", style = MaterialTheme.typography.titleSmall)
                                Text(summary, style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(onClick = { openWidgetConfig(context, id) }) { Text("설정") }
                        }
                    }
                }
                val canPin = remember { AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported }
                if (canPin) {
                    OutlinedButton(onClick = {
                        AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, TransitWidgetReceiver::class.java), null, null)
                    }) { Text("홈 화면에 위젯 추가") }
                }
                Help("위젯마다 띄울 즐겨찾기를 따로 고를 수 있어요. 홈 화면에서 위젯을 길게 눌러 설정을 열어도 돼요. 위젯을 누르면 앱 즐겨찾기가 열리고, 오른쪽 위 ↻ 를 누르면 버스 정보를 바로 새로 받아요.")
            }
        }
        item {
            Section("알림") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("막차 알림", style = MaterialTheme.typography.titleSmall)
                        Help("끄면 즐겨찾기마다 켜 둔 막차 알림을 모두 보내지 않아요.")
                    }
                    Switch(
                        checked = alertsOn,
                        onCheckedChange = { on ->
                            scope.launch {
                                s.setAlertsEnabled(on)
                                if (on) requestNotifications()
                                app.lastTrainScheduler.rescheduleAll()
                            }
                        },
                    )
                }
                if (alertsOn) {
                    Label("막차 몇 분 전에 알릴까요")
                    Chips(LEAD_CHOICES, lead, { "${it}분 전" }) { m -> scope.launch { s.setLastTrainLead(m); rescheduleAlerts() } }
                    Help("도보 시간은 따로 빼서 계산해요. 알림은 지하철 탭의 '막차 알림'이나 즐겨찾기 편집에서 켜요.")
                }
            }
        }
        item {
            Section("길찾기 · 내 주변") {
                Label("정류장을 찾을 거리")
                RadiusDropdown(selected = radius, onSelect = { r -> scope.launch { s.setNearbyRadius(r) } })
            }
        }
        item {
            Section("기록") {
                Text(
                    if (recent.isEmpty()) "저장된 최근 검색이 없어요." else "최근 검색 ${recent.size}개: ${recent.joinToString(", ")}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TransitColors.SubInk,
                )
                OutlinedButton(onClick = { scope.launch { s.clearRecentSearches() } }, enabled = recent.isNotEmpty()) {
                    Text("최근 검색 지우기")
                }
                var locationCleared by remember { mutableStateOf(false) }
                OutlinedButton(onClick = { scope.launch { s.clearLocation(); locationCleared = true } }) {
                    Text(if (locationCleared) "마지막 위치를 지웠어요" else "마지막 위치 지우기")
                }
                var departuresCleared by remember { mutableStateOf(false) }
                OutlinedButton(onClick = { scope.launch { app.departures.clear(); departuresCleared = true } }) {
                    Text(if (departuresCleared) "출발 기록을 지웠어요" else "버스 출발 기록 지우기")
                }
                Help("버스 출발 기록: 차고지에서 실제로 떠난 시각을 이 휴대폰에 모아 시간표를 고쳐요. 노선과 시각만 4주 동안 저장해요.")
                Help("검색 기록과 마지막 위치(약 100m 단위, 하루 뒤 자동 삭제)는 이 휴대폰에만 저장되고, 백업이나 새 휴대폰으로 옮길 때도 빠져요.")
            }
        }
        item {
            Section("도움말") {
                OutlinedButton(onClick = { scope.launch { s.setOnboardingDone(false) } }) { Text("사용 방법 다시 보기") }
                Help("처음 열었을 때 나온 소개를 다시 보여 줘요.")
            }
        }
        item {
            Section("문제 보내기") { ProblemReportCard() }
        }
        item {
            Section("개인정보") {
                Text(
                    "나루는 회원가입, 광고, 사용 통계 수집이 없어요.\n" +
                        "• 버스 정보: 정류장·노선 번호만 나루 서버로 보내요. 위치·기기 정보는 보내지 않고, 인터넷 주소는 과도한 호출을 막는 데 1분 동안만 쓰고 저장하지 않아요.\n" +
                        "• 길찾기·내 주변: 위치는 휴대폰 안에서만 계산해요.\n" +
                        "• 지도: 지도를 그릴 때 카카오 서버가 보이는 지역을 알게 돼요.\n" +
                        "• 즐겨찾기·검색 기록·마지막 위치·버스 출발 기록은 이 휴대폰에만 있고, 앱을 지우면 함께 지워져요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TransitColors.SubInk,
                )
            }
        }
        item {
            Section("데이터") {
                Text(versions, style = MaterialTheme.typography.bodyMedium, color = TransitColors.SubInk)
            }
        }
    }
    if (pickingStation) {
        StationPickerSheet(
            stations = stations,
            current = defaultStation,
            defaultStation = defaultStation,
            favoriteStations = favorites.filter { it.type == FavoriteType.SUBWAY }.map { it.placeKey }.toSet(),
            onPick = { name -> scope.launch { s.setDefaultStation(name) }; pickingStation = false },
            onSetDefault = { name -> scope.launch { s.setDefaultStation(name) } },
            onDismiss = { pickingStation = false },
        )
    }
}

/**
 * 문제 보내기: 겪은 일을 적고 '보내기'를 누르면 휴대폰 공유 창(카카오톡·메일 등)이 열린다.
 * 앱이 직접 보내지 않으며, 담기는 내용은 '보낼 내용 보기'로 미리 볼 수 있다.
 */
@Composable
private fun ProblemReportCard() {
    val context = LocalContext.current
    val app = context.transitApp
    var note by remember { mutableStateOf("") }
    var includeCrash by remember { mutableStateOf(true) }
    var preview by remember { mutableStateOf(false) }
    val crash = remember(preview) { app.crashes.read() }
    val info = remember { ProblemReport.appInfo(context) }
    val text = ProblemReport.reportText(note, info, crash?.takeIf { includeCrash })
    OutlinedTextField(
        value = note,
        onValueChange = { note = it.take(ProblemReport.MAX_NOTE) },
        label = { Text("어떤 문제가 있었나요?") },
        placeholder = { Text("예: 위젯에서 608번 시간이 안 바뀌어요") },
        minLines = 3,
        modifier = Modifier.fillMaxWidth(),
    )
    if (crash != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("마지막 멈춤 기록 함께 보내기", style = MaterialTheme.typography.titleSmall)
                Help("앱이 멈췄던 위치(오류 종류·코드 줄)예요")
            }
            Switch(checked = includeCrash, onCheckedChange = { includeCrash = it })
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { preview = !preview }) { Text(if (preview) "미리 보기 닫기" else "보낼 내용 보기") }
        androidx.compose.material3.Button(onClick = { ProblemReport.share(context, text, info) }) { Text("보내기") }
    }
    if (preview) {
        Text(
            text,
            fontSize = 11.sp,
            color = TransitColors.SubInk,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(TransitColors.Background).padding(10.dp),
        )
    }
    Help("카카오톡·메일 등 고른 앱으로 보내요. 들어가는 내용: 적은 글, 앱 버전, 휴대폰 모델·안드로이드 버전, (있으면) 마지막 멈춤 기록. 위치·즐겨찾기·검색 기록은 들어가지 않고, 앱이 몰래 보내는 것은 없어요.")
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        TransitCard { content() }
    }
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.titleSmall)

@Composable
private fun Help(text: String) = Text(text, style = MaterialTheme.typography.bodySmall)

@Composable
private fun <T> Chips(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            FilterChip(
                selected = o == selected,
                onClick = { onSelect(o) },
                label = { Text(label(o)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = TransitColors.PrimarySoft,
                    selectedLabelColor = TransitColors.Primary,
                    labelColor = TransitColors.SubInk,
                ),
            )
        }
    }
}

/** 홈 화면에 놓인 위젯 목록과 설정 요약 */
private suspend fun placedWidgets(context: Context): List<Pair<Int, String>> = runCatching {
    val manager = GlanceAppWidgetManager(context)
    val groups = context.transitApp.favorites.allGroups()
    manager.getGlanceIds(TransitWidget::class.java).map { id ->
        val config = WidgetConfig.read(getAppWidgetState(context, PreferencesGlanceStateDefinition, id))
        manager.getAppWidgetId(id) to config.summary(groups)
    }
}.getOrDefault(emptyList())

private fun openWidgetConfig(context: Context, appWidgetId: Int) {
    context.startActivity(
        Intent(context, WidgetConfigActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            .putExtra(WidgetConfigActivity.EXTRA_FROM_APP, true),
    )
}
