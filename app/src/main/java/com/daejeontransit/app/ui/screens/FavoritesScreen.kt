package com.daejeontransit.app.ui.screens

import com.daejeontransit.app.ui.components.DirectionChip
import com.daejeontransit.app.data.fav.SubwayFavorites
import com.daejeontransit.app.data.fav.BusFavorites
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.Box
import com.daejeontransit.app.data.fav.FavGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.IconButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.daejeontransit.app.data.bus.sortedForDisplay
import com.daejeontransit.app.ui.components.rememberRouteClock
import com.daejeontransit.app.data.bus.matchesRouteFilter
import com.daejeontransit.app.data.bus.parseRouteFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.daejeontransit.app.LocalRequestNotifications
import com.daejeontransit.app.data.bus.StopArrivals
import com.daejeontransit.app.data.fav.FavoriteRepository
import com.daejeontransit.app.data.fav.Favorite
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.data.subway.Departure
import com.daejeontransit.app.data.subway.Direction
import com.daejeontransit.app.data.subway.TimetableEngine
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.components.ArrivalRow
import com.daejeontransit.app.ui.components.BadgeKind
import com.daejeontransit.app.ui.components.KindBadge
import com.daejeontransit.app.ui.components.NoticeBox
import com.daejeontransit.app.ui.components.Segmented
import com.daejeontransit.app.ui.components.ThinDivider
import com.daejeontransit.app.ui.components.TransitCard
import com.daejeontransit.app.ui.components.leaveLabel
import com.daejeontransit.app.ui.components.minutesLabel
import com.daejeontransit.app.ui.components.rememberNow
import com.daejeontransit.app.ui.theme.TransitColors
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private const val ALL = -1L
private const val KIND_ALL = 0
private const val KIND_SUBWAY = 1
private const val KIND_BUS = 2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    onOpenSearch: () -> Unit,
    onOpenSubway: (station: String, direction: Direction) -> Unit,
    onOpenStop: (stopId: String) -> Unit,
    onOpenWidgetGuide: () -> Unit,
) {
    val app = LocalContext.current.transitApp
    val vm: FavoritesViewModel = viewModel { FavoritesViewModel(app) }
    val favorites by vm.favorites.collectAsState()
    val groups by vm.groups.collectAsState()
    val subway by vm.subway.collectAsState()
    val bus by vm.bus.collectAsState()
    val isSample by vm.isSample.collectAsState()
    val dayType by vm.dayTypeLabel.collectAsState()
    val now = rememberNow()
    val requestNotifications = LocalRequestNotifications.current

    // 위젯에 띄울 것이 생긴 뒤(첫 즐겨찾기를 만든 뒤)에 한 번만 위젯 사용법을 권한다. 읽기 전에는 숨긴다.
    val guideSeen by app.settings.widgetGuideSeen.collectAsState(initial = true)
    val scope = rememberCoroutineScope()

    val newVersion by app.updates.notice.collectAsState(initial = null)
    val context = LocalContext.current

    var selected by rememberSaveable { mutableStateOf(ALL) }
    var kind by rememberSaveable { mutableStateOf(KIND_ALL) }
    var kindLoaded by rememberSaveable { mutableStateOf(false) }
    // 처음 열 때는 설정에서 고른 기본 분류(전체/지하철/버스)로 보여 준다.
    LaunchedEffect(Unit) {
        if (!kindLoaded) {
            kind = app.settings.favoriteKind.first().ordinal
            kindLoaded = true
        }
    }
    var refreshing by remember { mutableStateOf(false) }
    val anyLoading = bus.values.any { it.loading }
    LaunchedEffect(refreshing, anyLoading) {
        // 버스 정보를 다 받았거나 지하철만 있으면 잠깐 보여 주고 끝낸다.
        if (refreshing && !anyLoading) {
            delay(400)
            refreshing = false
        }
    }
    var editMode by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Favorite?>(null) }
    var quick by remember { mutableStateOf<Favorite?>(null) }
    var groupAction by remember { mutableStateOf<FavGroup?>(null) }
    var renaming by remember { mutableStateOf<FavGroup?>(null) }
    // 새 그룹 만들기. 즐겨찾기 카드에서 눌렀으면 만든 뒤 그 즐겨찾기를 바로 넣는다.
    var creatingFor by remember { mutableStateOf<Favorite?>(null) }
    var creating by remember { mutableStateOf(false) }

    // 지운 그룹을 고른 채로 남아 있으면 목록이 텅 빈 것처럼 보였다. 없는 그룹이면 전체로 돌아간다.
    val effective = if (selected != ALL && groups.none { it.id == selected }) ALL else selected
    val inGroup = if (effective == ALL) favorites else favorites.filter { it.groupId == effective }
    val visible = when (kind) {
        KIND_SUBWAY -> inGroup.filter { it.type == FavoriteType.SUBWAY }
        KIND_BUS -> inGroup.filter { it.type == FavoriteType.BUS_STOP }
        else -> inGroup
    }

    // 화면을 아래로 쓸어내리면 버스 도착 정보를 새로 받는다. 지하철은 시간표라 매초 저절로 맞춰진다.
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { refreshing = true; vm.refreshBus() },
        modifier = Modifier.fillMaxSize().background(TransitColors.Background),
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("즐겨찾기", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { editMode = !editMode }) {
                    Text(if (editMode) "완료" else "편집", fontWeight = FontWeight.SemiBold)
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                    .background(TransitColors.Surface).clickable(onClick = onOpenSearch).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = TransitColors.SubInk)
                Text("역·정류장·버스 번호 검색", color = TransitColors.SubInk, fontSize = 15.sp)
            }
        }
        item {
            // 그룹: 눌러서 고르고, + 로 만들고, 길게 눌러 이름 바꾸기·삭제. 카드를 길게 누르면 그룹을 옮긴다.
            GroupChipsRow(
                groups = groups,
                counts = favorites.groupingBy { it.groupId }.eachCount(),
                total = favorites.size,
                selected = effective,
                allId = ALL,
                onSelect = { selected = it },
                onLongPress = { groupAction = it },
                onAdd = { creatingFor = null; creating = true },
            )
        }
        item {
            // 지하철과 버스를 나눠 보기. 그룹과 함께 쓸 수 있다.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Segmented(
                    listOf(KIND_ALL to "전체 ${inGroup.size}", KIND_SUBWAY to "지하철 ${inGroup.count { it.type == FavoriteType.SUBWAY }}", KIND_BUS to "버스 ${inGroup.count { it.type == FavoriteType.BUS_STOP }}"),
                    kind,
                    onSelect = { kind = it },
                )
                Spacer(Modifier.weight(1f))
                Text("$dayType · ${now.format(DateTimeFormatter.ofPattern("HH:mm"))}", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (isSample) item { NoticeBox("지금은 예시 시간표예요. 실제 시간표로 바꾸는 방법은 README를 보세요.") }
        newVersion?.let { v ->
            item(key = "update") {
                UpdateCard(
                    version = v,
                    onDownload = { openDownload(context) },
                    onDismiss = { scope.launch { app.settings.dismissVersion(v) } },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        if (!guideSeen && favorites.isNotEmpty() && !editMode) {
            item(key = "widget-guide") {
                WidgetGuideCard(
                    onOpen = onOpenWidgetGuide,
                    onDismiss = { scope.launch { app.settings.setWidgetGuideSeen() } },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        if (visible.isEmpty()) {
            item {
                TransitCard {
                    Text(
                        when {
                            effective != ALL && favorites.isNotEmpty() -> "이 그룹은 비어 있어요"
                            kind == KIND_SUBWAY -> "지하철 즐겨찾기가 없어요"
                            kind == KIND_BUS -> "버스 즐겨찾기가 없어요"
                            else -> "아직 즐겨찾기가 없어요"
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        if (effective != ALL && favorites.isNotEmpty()) "전체에서 즐겨찾기 카드를 길게 눌러 이 그룹에 넣어 보세요."
                        else when (kind) {
                            KIND_SUBWAY -> "지하철 탭에서 방향 카드의 별표를 눌러 추가하세요."
                            KIND_BUS -> "정류장 화면이나 노선 화면에서 별표를 눌러 추가하세요. 버스 한 대만 보고 싶으면 노선 옆 별표를 누르세요."
                            else -> "지하철 탭, 정류장 화면, 노선 화면에서 별표를 눌러 추가하세요."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TransitColors.SubInk,
                    )
                }
            }
        }
        if (editMode && visible.size > 1) {
            item(key = "reorder-hint") {
                Text(
                    "화살표로 순서를 바꿔요. 카드를 누르면 이름·도보 시간·알림을 고쳐요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TransitColors.Primary,
                )
            }
        }
        itemsIndexed(visible, key = { _, f -> f.id }) { index, fav ->
            val onClick: () -> Unit = {
                if (editMode) editing = fav
                else when (fav.type) {
                    FavoriteType.SUBWAY -> onOpenSubway(fav.placeKey, Direction.valueOf(fav.direction ?: Direction.BANSEOK.name))
                    FavoriteType.BUS_STOP -> onOpenStop(fav.placeKey)
                }
            }
            val onLong: () -> Unit = { quick = fav }
            Row(Modifier.animateItem(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    when (fav.type) {
                        FavoriteType.SUBWAY -> SubwayFavoriteCard(fav, subway[fav.id].orEmpty(), now, editMode, onClick, onLong)
                        FavoriteType.BUS_STOP -> BusFavoriteCard(fav, bus[fav.placeKey], editMode, onClick, onLong)
                    }
                }
                if (editMode) {
                    // 화면에 보이는 바로 위·아래와 자리를 바꾼다. 움직이는 모습이 애니메이션으로 보인다.
                    Column(Modifier.padding(start = 4.dp)) {
                        IconButton(onClick = { vm.swap(fav, visible[index - 1]) }, enabled = index > 0) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "${fav.title} 위로")
                        }
                        IconButton(onClick = { vm.swap(fav, visible[index + 1]) }, enabled = index < visible.lastIndex) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "${fav.title} 아래로")
                        }
                    }
                }
            }
        }
    }
    }

    editing?.let { fav ->
        EditFavoriteSheet(
            favorite = fav,
            groups = groups,
            onDismiss = { editing = null },
            onSave = { if (it.lastTrainAlert) requestNotifications(); vm.update(it); editing = null },
            onDelete = { vm.remove(it); editing = null },
            onMove = {},
        )
    }
    quick?.let { fav ->
        FavoriteQuickSheet(
            favorite = fav,
            groups = groups,
            onPickGroup = { vm.setGroup(fav, it); quick = null },
            onNewGroup = { creatingFor = fav; creating = true; quick = null },
            onEdit = { editing = fav; quick = null },
            onDismiss = { quick = null },
            onToggleAlert = if (fav.type == FavoriteType.SUBWAY) { on ->
                if (on) requestNotifications()
                val updated = fav.copy(lastTrainAlert = on)
                vm.update(updated)
                quick = updated // 시트를 닫지 않고 스위치만 바뀌게
            } else null,
        )
    }
    if (creating) {
        GroupNameDialog(
            title = "새 그룹",
            onConfirm = { name ->
                val target = creatingFor
                vm.addGroup(name) { id ->
                    if (target != null) vm.setGroup(target, id)
                    selected = id
                }
                creating = false
                creatingFor = null
            },
            onDismiss = { creating = false; creatingFor = null },
        )
    }
    groupAction?.let { g ->
        GroupActionDialog(
            group = g,
            count = favorites.count { it.groupId == g.id },
            onRename = { renaming = g; groupAction = null },
            onDelete = { vm.removeGroup(g); if (selected == g.id) selected = ALL; groupAction = null },
            onDismiss = { groupAction = null },
        )
    }
    renaming?.let { g ->
        GroupNameDialog(
            title = "그룹 이름 바꾸기",
            initial = g.name,
            onConfirm = { vm.renameGroup(g, it); renaming = null },
            onDismiss = { renaming = null },
        )
    }
}

@Composable
private fun SubwayFavoriteCard(fav: Favorite, departures: List<Departure>, now: LocalDateTime, editMode: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val direction = Direction.valueOf(fav.direction ?: Direction.BANSEOK.name)
    val upcoming = TimetableEngine.upcoming(departures, now, 2)
    val catchable = TimetableEngine.firstCatchable(departures, now, fav.walkMinutes)
    val last = TimetableEngine.lastTrain(departures)
    val minsToLast = last?.let { TimetableEngine.minutesUntil(it, now) }

    TransitCard(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "그룹 옮기기") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KindBadge(BadgeKind.LINE1)
            // 역 이름은 크게, 방향은 옆에 작은 표시로 (너무 작지 않게 13sp 굵게)
            val (name, directionTag) = SubwayFavorites.labels(fav)
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            DirectionChip(directionTag)
            Spacer(Modifier.weight(1f))
            when {
                editMode -> Text("편집", color = TransitColors.Primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                minsToLast != null && minsToLast in 0..60 ->
                    Text("막차 ${minsToLast}분 전", color = TransitColors.Urgent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        // 역·방향은 위 제목줄에 있으니 아래 줄에는 시각만 쓴다.
        if (upcoming.isEmpty()) {
            Text(
                "오늘 운행이 끝났어요",
                style = MaterialTheme.typography.bodyMedium, color = TransitColors.SubInk,
            )
        } else {
            val first = upcoming[0]
            val mins = TimetableEngine.minutesUntil(first, now)
            val leave = catchable?.let {
                "도보 ${fav.walkMinutes}분 · " + leaveLabel(TimetableEngine.minutesUntilLeave(it, now, fav.walkMinutes), it.clock)
            }
            ArrivalRow(
                title = "${first.clock} 출발",
                subtitle = if (fav.walkMinutes > 0) leave else upcoming.getOrNull(1)?.let { "다음 열차 ${it.clock}" },
                big = minutesLabel(mins),
                small = upcoming.getOrNull(1)?.let { "다음 ${TimetableEngine.minutesUntil(it, now)}분" },
                urgent = mins <= 3,
                spoken = listOfNotNull(
                    "${fav.placeKey}역 ${direction.label}",
                    if (mins <= 0) "곧 도착" else "${mins}분 후 도착",
                    catchable?.let { leaveLabel(TimetableEngine.minutesUntilLeave(it, now, fav.walkMinutes), it.clock) }
                        ?.takeIf { fav.walkMinutes > 0 },
                    upcoming.getOrNull(1)?.let { "다음 열차 ${TimetableEngine.minutesUntil(it, now)}분 후" },
                ).joinToString(", "),
            )
        }
    }
}

@Composable
private fun BusFavoriteCard(fav: Favorite, state: BusState?, editMode: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    rememberNow() // 매초 다시 그려 남은 시간을 줄인다
    val routes = parseRouteFilter(fav.routeFilter)
    TransitCard(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "그룹 옮기기") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KindBadge(if (routes.isEmpty()) BadgeKind.STOP else BadgeKind.ROUTE)
            val (routeLabel, _) = BusFavorites.labels(fav, null)
            // 방향(사용자 글 또는 'OO 방면')은 번호 아래 작게. 도착 정보가 오기 전에는 사용자 글만.
            val headDestination = state?.data?.arrivals.orEmpty().firstOrNull { it.matchesRouteFilter(routes) }?.destination
            if (routes.size == 1 && routeLabel != null) {
                // 노선 즐겨찾기: "608" 크게, 방향은 아래 작게, 정류장 이름은 도착 줄 제목으로
                Column(Modifier.weight(1f)) {
                    Text(routeLabel, style = MaterialTheme.typography.titleLarge, color = TransitColors.Primary, fontWeight = FontWeight.Bold)
                    BusFavorites.directionLabel(fav, headDestination)?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
            } else {
                Column(Modifier.weight(1f)) {
                    Text(fav.title, style = MaterialTheme.typography.titleMedium)
                    fav.note.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
            Text(
                if (editMode) "편집" else if (state?.loading == true) "갱신 중" else "실시간",
                color = if (editMode) TransitColors.Primary else TransitColors.SubInk,
                fontSize = 12.sp,
            )
        }
        val data: StopArrivals? = state?.data
        // 노선을 여러 개 골랐으면 고른 순서대로 (같은 노선은 먼저 오는 것부터), 고른 수만큼
        val chosen = routes.toList()
        val arrivals = data?.arrivals.orEmpty()
            .filter { it.matchesRouteFilter(routes) }
            .sortedForDisplay()
            .let { list ->
                if (chosen.size < 2) list.take(3)
                else list.sortedBy { a -> chosen.indexOfFirst { it == a.routeId || it == a.routeNo }.let { if (it < 0) Int.MAX_VALUE else it } }
                    .take(chosen.size.coerceIn(3, 6))
            }
        val clock = rememberRouteClock(arrivals.map { it.routeId }, data?.busNodeId ?: fav.placeKey)
        when {
            arrivals.isNotEmpty() -> arrivals.forEachIndexed { i, a ->
                if (i > 0) ThinDivider()
                val t = clock.text(a, data?.fetchedAt)
                // 노선 하나만 고른 즐겨찾기는 위에 노선 번호·방향이 있으니 줄 제목은 정류장 이름.
                val single = routes.size == 1
                ArrivalRow(
                    title = if (single) BusFavorites.labels(fav, a.routeNo).second else a.routeNo,
                    subtitle = if (single) null else a.destination?.let { "$it 방면" },
                    big = t.big,
                    // 차고지 대기 중이면 남은 정류장 대신 "차고지 대기 · 배차 간격 기준 예상"
                    small = if (a.isWaitingAtGarage) t.note else a.stopsAway?.let { "${it}정거장 전" },
                    urgent = t.urgent,
                    titleColor = if (single) TransitColors.Ink else TransitColors.Primary,
                    lowFloor = LocalContext.current.transitApp.vehicles.isLowFloor(a.carNo),
                    spoken = listOfNotNull(
                        "${a.routeNo}번 버스",
                        if (LocalContext.current.transitApp.vehicles.isLowFloor(a.carNo)) "저상버스" else null,
                        a.destination?.let { "$it 방면" },
                        t.spoken,
                        a.stopsAway?.takeIf { !a.isWaitingAtGarage }?.let { "${it}정거장 전" },
                    ).joinToString(", "),
                )
            }
            state?.error != null -> Text(state.error, style = MaterialTheme.typography.bodyMedium, color = TransitColors.UrgentInk)
            state?.loading == true || state == null -> Text("불러오는 중…", style = MaterialTheme.typography.bodyMedium, color = TransitColors.SubInk)
            else -> Text(if (routes.isEmpty()) "도착 예정인 버스가 없어요" else "지금은 도착 예정이 없어요", style = MaterialTheme.typography.bodyMedium, color = TransitColors.SubInk)
        }
    }
}

