package com.daejeontransit.app.widget

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daejeontransit.app.data.fav.FavGroup
import com.daejeontransit.app.data.fav.Favorite
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.components.BadgeKind
import com.daejeontransit.app.ui.components.KindBadge
import com.daejeontransit.app.ui.theme.DarkTransitPalette
import com.daejeontransit.app.ui.theme.LightTransitPalette
import com.daejeontransit.app.ui.theme.TransitColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 위젯 크기를 모를 때(앱 설정 탭에서 열었는데 런처가 크기를 안 알려 줄 때) 미리보기 크기: 3x2 */
private const val DEFAULT_W = 252f
private const val DEFAULT_H = 221f

/**
 * 위젯 설정 화면.
 * - 맨 위에 **지금 위젯 크기 그대로, 실제 정보로** 그린 미리보기 (설정을 바꾸면 바로 바뀐다)
 * - 아래는 세 묶음: ① 보여 줄 즐겨찾기 ② 한 화면 개수·화면 나누기(위젯 스택) ③ 모양 (접었다 펼 수 있음)
 * - 맨 아래 '위젯에 적용'
 */
@Composable
internal fun WidgetConfigScreen(
    initial: WidgetConfig,
    initialFavorites: List<Favorite>,
    initialGroups: List<FavGroup>,
    size: Pair<Float, Float>?,
    onDone: (WidgetConfig) -> Unit,
    onAddNext: (current: WidgetConfig, next: WidgetConfig) -> Unit,
) {
    val context = LocalContext.current
    val app = context.transitApp
    val favorites by app.favorites.favorites.collectAsState(initial = initialFavorites)
    val groups by app.favorites.groups.collectAsState(initial = initialGroups)
    var source by remember { mutableStateOf(initial.source) }
    var groupId by remember { mutableStateOf(initial.groupId) }
    // 지운 즐겨찾기는 고른 목록에서 뺀다 (번호와 개수가 어긋나지 않게)
    var picked by remember { mutableStateOf(initial.picked.filter { id -> initialFavorites.any { it.id == id } }) }
    var kind by remember { mutableStateOf(initial.kind) }
    var title by remember { mutableStateOf(initial.title) }
    var showTime by remember { mutableStateOf(initial.showTime) }
    var showTitle by remember { mutableStateOf(initial.showTitle) }
    var bgOpacity by remember { mutableStateOf(initial.bgOpacity) }
    var textTone by remember { mutableStateOf(initial.textTone) }
    var maxItems by remember { mutableStateOf(initial.maxItems) }
    var theme by remember { mutableStateOf(initial.theme) }
    var screen by remember { mutableStateOf(initial.screen) }
    var expandStops by remember { mutableStateOf(initial.expandStops) }
    var lookOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val fontScale = LocalDensity.current.fontScale

    LaunchedEffect(groups, source) {
        if (source == WidgetSource.GROUP && groupId == null) groupId = groups.firstOrNull()?.id
    }

    val config = WidgetConfig(source, groupId, picked, kind, title, showTime, showTitle, bgOpacity, textTone, maxItems, theme, screen, expandStops)
    val selected = config.select(favorites)
    val (w, h) = size ?: (DEFAULT_W to DEFAULT_H)
    // 미리보기는 실제 위젯과 같은 계산으로 (버스는 최근에 받은 정보, 0.3초 기다렸다가)
    var previewState by remember { mutableStateOf<WidgetState?>(null) }
    LaunchedEffect(config) {
        delay(300)
        previewState = runCatching { WidgetData.load(context, config) }.getOrNull()
    }
    // 정류장을 버스마다 펼치면 줄 수가 즐겨찾기 수보다 많다
    val itemCount = previewState?.rows?.size ?: selected.size
    // 위젯과 같은 계산: 자리가 모자라면 한 화면 개수를 줄이고 그만큼 화면을 나눈다
    val layoutPlan = WidgetLayout.plan(w, h, itemCount, maxItems, fontScale, screen)
    val perScreen = maxOf(layoutPlan.count, if (layoutPlan.pages > 1) layoutPlan.wanted else 0).coerceAtLeast(1)
    val screens = layoutPlan.pages
    val shownHere = selected.drop(layoutPlan.start).take(layoutPlan.count)
    var stackOpen by remember { mutableStateOf(initial.screen > 1) }
    val maxFit = WidgetLayout.maxFit(w, h, fontScale)
    val canSave = when (source) {
        WidgetSource.GROUP -> groupId != null
        WidgetSource.PICK -> picked.isNotEmpty()
        WidgetSource.ORDER -> true
    }
    // 화면 수가 줄면 몇 번째 화면도 맞춘다
    LaunchedEffect(screens) { if (screen > screens) screen = screens.coerceAtLeast(1) }


    Column(Modifier.fillMaxSize().background(TransitColors.Background).statusBarsPadding().navigationBarsPadding()) {
        // ---- 미리보기 (고정) ----
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp)) {
            Text("위젯 설정", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            WidgetLivePreview(previewState, config, w, h, fallback = shownHere)
            Text(
                (if (size != null) "지금 위젯 크기 그대로예요" else "위젯 크기를 몰라 3×2 크기로 보여 줘요") +
                    if (screens > 1) " · ${screen}/${screens}화면" else "",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ---- ① 보여 줄 즐겨찾기 ----
            item {
                Section("보여 줄 즐겨찾기") {
                    ChoiceRow(
                        listOf(WidgetSource.ORDER to "순서대로", WidgetSource.GROUP to "그룹", WidgetSource.PICK to "직접 고르기"),
                        source,
                    ) { source = it }
                    Hint(
                        when (source) {
                            WidgetSource.ORDER -> "즐겨찾기 화면 순서대로 위에서부터 보여 줘요."
                            WidgetSource.GROUP -> if (groups.isEmpty()) "즐겨찾기 화면에서 그룹을 먼저 만들어 주세요." else "고른 그룹의 즐겨찾기만 보여 줘요."
                            WidgetSource.PICK -> "아래에서 누른 순서대로 보여 줘요. (${picked.size}/${WidgetConfig.MAX_ROWS})"
                        },
                    )
                    if (source == WidgetSource.GROUP && groups.isNotEmpty()) {
                        ChipRow(groups.map { it.id to it.name }, groupId) { groupId = it }
                    }
                    if (source != WidgetSource.PICK) {
                        ChoiceRow(WidgetKind.entries.map { it to it.label }, kind) { kind = it }
                    }
                    if (selected.any { it.type == FavoriteType.BUS_STOP }) {
                        SwitchRow(
                            "정류장은 버스마다 한 줄씩",
                            "정류장 즐겨찾기를 오는 버스마다 나눠 보여 줘요. 보일 버스와 순서는 즐겨찾기 편집에서 골라요.",
                            expandStops,
                        ) { expandStops = it }
                    }
                }
            }
            if (source == WidgetSource.PICK) {
                if (favorites.isEmpty()) item { Hint("아직 즐겨찾기가 없어요.") }
                items(favorites, key = { it.id }) { fav ->
                    val order = picked.indexOf(fav.id)
                    PickRow(fav, order, enabled = order >= 0 || picked.size < WidgetConfig.MAX_ROWS) {
                        picked = if (order >= 0) picked - fav.id else picked + fav.id
                    }
                }
            }
            // ---- ② 한 화면 개수 · 화면 나누기 ----
            item {
                Section("한 화면에 몇 개") {
                    ChipRow((0..6).map { it to if (it == 0) "자동" else "${it}개" }, maxItems) { maxItems = it; screen = 1 }
                    Hint("이 크기에는 ${WidgetLayout.capacity(w, h)}개가 넉넉하고, 한 줄로 줄이면 ${maxFit}개까지 들어가요. 자동이면 크기에 맞춰요.")
                    if (maxItems > maxFit) Hint("이 크기에는 ${maxFit}개까지만 들어가요. 위젯을 크게 하거나 개수를 줄여 주세요.", warn = true)
                    if (screens > 1 || screen > 1) {
                        Spacer(Modifier.height(4.dp))
                        Text("보일 줄 ${itemCount}개 → 한 화면 ${perScreen}개씩 ${screens}화면", style = MaterialTheme.typography.titleSmall)
                        Hint("위젯을 누르면 다음 화면으로 넘어가요(아래 점 ● ○ 이 몇 번째인지 알려 줘요). 앱은 제목 줄을 누르면 열려요. 모든 휴대폰에서 돼요.")
                        // 선택: 삼성 One UI 의 위젯 스택으로 옆으로 밀어 보기 (지원하는 휴대폰만)
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { stackOpen = !stackOpen },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("삼성 위젯 스택으로 옆으로 밀어 보기 (선택)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Icon(
                                if (stackOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                contentDescription = if (stackOpen) "위젯 스택 설명 접기" else "위젯 스택 설명 펼치기",
                            )
                        }
                        AnimatedVisibility(stackOpen) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Hint("화면마다 위젯을 하나씩 겹쳐 두는 방법이에요. 최신 One UI 휴대폰에서만 돼요. 이 위젯이 처음 보여 줄 화면:")
                                ChoiceRow((1..maxOf(screens, screen).coerceAtMost(WidgetConfig.MAX_SCREENS)).map { it to "${it}화면" }, screen) { screen = it }
                                if (screen < screens && screen < WidgetConfig.MAX_SCREENS) {
                                    OutlinedButton(
                                        onClick = { onAddNext(config, config.copy(screen = screen + 1)) },
                                        enabled = canSave,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    ) { Text("적용하고 ${screen + 1}화면 위젯 준비") }
                                    Steps(
                                        listOf(
                                            "위 버튼을 눌러요",
                                            "홈 화면에서 이 위젯을 길게 눌러 '위젯 스택 만들기'",
                                            "'나루'를 골라 추가하면 ${screen + 1}화면 설정이 채워져 열려요",
                                            "'위젯에 적용'을 누르면 끝 (5분 안에)",
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // ---- ③ 모양 (접기) ----
            item {
                Section(
                    "모양",
                    trailing = {
                        Icon(
                            if (lookOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = if (lookOpen) "모양 설정 접기" else "모양 설정 펼치기",
                        )
                    },
                    onHeaderClick = { lookOpen = !lookOpen },
                ) {
                    if (!lookOpen) {
                        Hint(
                            listOf(
                                if (showTitle) "이름 '${config.header(groups)}'" else "이름 숨김",
                                theme.label,
                                if (bgOpacity == 0) "배경 없음" else if (bgOpacity == 100) "불투명" else "배경 $bgOpacity%",
                                "글자 ${textTone.label}",
                            ).joinToString(" · "),
                        )
                    }
                    AnimatedVisibility(lookOpen) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SwitchRow("위젯 이름 보이기", "끄면 위쪽에 새로고침 버튼만 남아요", showTitle) { showTitle = it }
                            if (showTitle) {
                                OutlinedTextField(
                                    value = title,
                                    onValueChange = { title = it.take(WidgetConfig.MAX_TITLE) },
                                    placeholder = { Text(config.copy(title = "").header(groups)) },
                                    label = { Text("이름") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            SwitchRow("갱신 시각 보이기", "오른쪽 위 ↻ 옆 시각", showTime) { showTime = it }
                            SubLabel("위젯 색")
                            ChoiceRow(WidgetTheme.entries.map { it to it.label }, theme) { theme = it }
                            SubLabel("배경 · ${if (bgOpacity == 0) "없음" else if (bgOpacity == 100) "불투명" else "$bgOpacity%"}")
                            ChipRow(listOf(100 to "불투명", 60 to "반투명", 0 to "배경 없음"), bgOpacity) { bgOpacity = it }
                            Slider(
                                value = bgOpacity.toFloat(),
                                onValueChange = { bgOpacity = ((it / 10).roundToInt() * 10).coerceIn(0, 100) },
                                valueRange = 0f..100f,
                                steps = 9,
                                modifier = Modifier.semantics { contentDescription = "배경 진하기 ${bgOpacity}퍼센트" },
                            )
                            SubLabel("글자색")
                            ChoiceRow(WidgetTextTone.entries.map { it to it.label }, textTone) { textTone = it }
                            if (bgOpacity < 100) Hint("배경을 투명하게 했다면 배경화면이 어두우면 밝은 글자, 밝으면 어두운 글자가 잘 보여요.")
                        }
                    }
                }
            }
        }
        // ---- 적용 (고정) ----
        Box(Modifier.fillMaxWidth().background(TransitColors.Surface).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Button(
                onClick = { scope.launch { onDone(config) } },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text("위젯에 적용", fontWeight = FontWeight.Bold) }
        }
    }
}

// ---------------- 미리보기 ----------------

/**
 * 위젯을 지금 크기([w]×[h] dp) 그대로, 위젯과 같은 배치 계산([WidgetLayout.plan])과 글자 크기로 그린다.
 * 화면보다 크면 비율을 지켜 줄인다. 배경화면 대신 밝고 어두운 줄무늬 위에 놓아 투명도·글자색을 확인한다.
 * [state] 가 아직 없으면(불러오는 중) [fallback] 즐겨찾기 이름만으로 그린다.
 */
@Composable
internal fun WidgetLivePreview(state: WidgetState?, config: WidgetConfig, w: Float, h: Float, fallback: List<Favorite>) {
    val night = isSystemInDarkTheme()
    val bgPalette = if (WidgetColorRule.darkBackground(config.theme, night)) DarkTransitPalette else LightTransitPalette
    val textPalette = if (WidgetColorRule.lightText(config.theme, config.textTone, night)) DarkTransitPalette else LightTransitPalette
    val fontScale = LocalDensity.current.fontScale
    val rows = state?.rows ?: fallback.map { WidgetRow(it.title, "", "–", "", urgent = false) }
    val plan = WidgetLayout.plan(w, h, rows.size, config.maxItems, fontScale, config.screen)
    val shown = rows.drop(plan.start).take(plan.count)
    val header = state?.header ?: config.header(emptyList())

    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF2E3A59), Color(0xFF7FA7D9), Color(0xFFF1E3C8))))
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        // 화면에 맞게 줄이는 비율 (가로는 칸 폭, 세로는 최대 240dp)
        val s = minOf(1f, maxWidth.value / w, 240f / h)
        Box(Modifier.size((w * s).dp, (h * s).dp)) {
            Box(
                Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                    .requiredSize(w.dp, h.dp)
                    .graphicsLayer { scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0f, 0f) }
                    .clip(RoundedCornerShape(22.dp))
                    .background(bgPalette.surface.copy(alpha = config.bgOpacity / 100f)),
            ) {
                PreviewContent(plan, shown, header, config, textPalette.ink, textPalette.subInk, textPalette.urgent, state?.updatedAt ?: "12:30", state?.emptyText)
            }
        }
    }
}

@Composable
private fun PreviewContent(
    plan: WidgetLayout.Plan,
    rows: List<WidgetRow>,
    header: String,
    config: WidgetConfig,
    ink: Color,
    sub: Color,
    urgent: Color,
    time: String,
    emptyText: String? = null,
) {
    val strip = plan.kind == WidgetLayout.Kind.STRIP
    val s = plan.scale
    Column(
        Modifier.fillMaxSize().padding(horizontal = if (strip) 10.dp else 14.dp, vertical = if (strip) 6.dp else 10.dp),
        verticalArrangement = if (strip) Arrangement.Center else Arrangement.Top,
    ) {
        if (plan.header) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (config.showTitle) header else "",
                    color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(if (config.showTime) "↻ $time" else "↻", color = sub, fontSize = if (config.showTime) 12.sp else 16.sp, maxLines = 1)
            }
        }
        if (rows.isEmpty()) {
            Text(emptyText ?: "보여 줄 즐겨찾기가 없어요", color = sub, fontSize = 13.sp)
            return@Column
        }
        val area = if (plan.dots) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxSize()
        when (plan.kind) {
            WidgetLayout.Kind.STRIP -> Row(area, verticalAlignment = Alignment.CenterVertically) {
                rows.forEach { r ->
                    if (plan.compact) {
                        Row(Modifier.weight(1f).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(r.title, color = sub, fontSize = (13 * s).sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            Spacer(Modifier.width(6.dp))
                            Text(r.big, color = if (r.urgent) urgent else ink, fontSize = (18 * s).sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    } else {
                        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                            Text(r.title, color = sub, fontSize = (12 * s).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(r.big, color = if (r.urgent) urgent else ink, fontSize = (18 * s).sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
            WidgetLayout.Kind.HERO -> Column(area) {
                val r = rows.first()
                Text(r.title, color = ink, fontSize = (15 * s).sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(r.subtitle, color = sub, fontSize = (12 * s).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                Text(r.big, color = if (r.urgent) urgent else ink, fontSize = (30 * s).sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(r.small, color = sub, fontSize = (12 * s).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (plan.showNext) r.next?.let { Text(it, color = sub, fontSize = (12 * s).sp, maxLines = 1) }
            }
            WidgetLayout.Kind.LIST -> Column(area) {
                rows.forEach { r ->
                    Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
                        if (plan.compact) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(r.title, color = ink, fontSize = (14 * s).sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                if (r.subtitle.isNotBlank()) Text(" ${r.subtitle}", color = sub, fontSize = (12 * s).sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                else Spacer(Modifier.weight(1f))
                                Text(r.big, color = if (r.urgent) urgent else ink, fontSize = (18 * s).sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.title, color = ink, fontSize = (14 * s).sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(r.subtitle, color = sub, fontSize = (12 * s).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Column(Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.End) {
                                    Text(r.big, color = if (r.urgent) urgent else ink, fontSize = (18 * s).sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    Text(r.small, color = sub, fontSize = (11 * s).sp, maxLines = 1)
                                }
                            }
                            if (plan.showNext) r.next?.let {
                                Text(it, color = sub, fontSize = (11 * s).sp, maxLines = 1, modifier = Modifier.align(Alignment.End))
                            }
                        }
                    }
                }
            }
        }
        if (plan.dots) {
            Box(Modifier.fillMaxWidth().height((if (strip) WidgetLayout.STRIP_DOTS_DP else WidgetLayout.DOTS_DP).dp), contentAlignment = Alignment.Center) {
                Text(
                    (0 until plan.pages).joinToString(" ") { if (it == plan.pageIndex) "●" else "○" },
                    color = sub, fontSize = (if (strip) 7 else 9).sp, maxLines = 1,
                )
            }
        }
    }
}

// ---------------- 작은 부품 ----------------

/** 묶음 카드: 제목 + 내용. [onHeaderClick] 가 있으면 제목 줄을 눌러 접고 편다. */
@Composable
internal fun Section(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    onHeaderClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(shape = RoundedCornerShape(18.dp), color = TransitColors.Surface) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 28.dp)
                    .then(if (onHeaderClick != null) Modifier.clickable(onClick = onHeaderClick) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                trailing?.invoke()
            }
            content()
        }
    }
}

/** 폭을 꽉 채우는 고르기 (칸을 똑같이 나눈다) */
@Composable
internal fun <T> ChoiceRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TransitColors.Track).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Surface(
                onClick = { onSelect(value) },
                shape = RoundedCornerShape(9.dp),
                color = if (on) TransitColors.Surface else Color.Transparent,
                shadowElevation = if (on) 1.dp else 0.dp,
                modifier = Modifier.weight(1f).heightIn(min = 40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (on) TransitColors.Ink else TransitColors.SubInk,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

/** 줄바꿈되는 칩 묶음 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun <T> ChipRow(options: List<Pair<T, String>>, selected: T?, onSelect: (T) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (v, l) -> FilterChip(selected = selected == v, onClick = { onSelect(v) }, label = { Text(l) }) }
    }
}

@Composable
internal fun SwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
internal fun SubLabel(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TransitColors.SubInk, modifier = Modifier.padding(top = 4.dp))
}

@Composable
internal fun Hint(text: String, warn: Boolean = false) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = if (warn) TransitColors.UrgentInk else TransitColors.SubInk)
}

/** 번호 붙은 짧은 순서 안내 */
@Composable
private fun Steps(steps: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        steps.forEachIndexed { i, t ->
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(TransitColors.PrimarySoft), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TransitColors.Primary)
                }
                Text(t, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 8.dp, top = 1.dp))
            }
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
        Text(
            fav.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1,
            overflow = TextOverflow.Ellipsis, color = if (enabled) TransitColors.Ink else TransitColors.Faint,
        )
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(if (order >= 0) TransitColors.Primary else TransitColors.Track),
            contentAlignment = Alignment.Center,
        ) {
            if (order >= 0) Text("${order + 1}", color = TransitColors.OnPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}
