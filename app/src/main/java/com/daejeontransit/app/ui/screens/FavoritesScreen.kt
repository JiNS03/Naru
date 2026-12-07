package com.daejeontransit.app.ui.screens

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.IconButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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
private const val AUTO = -2L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    onOpenSearch: () -> Unit,
    onOpenSubway: (station: String, direction: Direction) -> Unit,
    onOpenStop: (stopId: String) -> Unit,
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

    var selected by rememberSaveable { mutableStateOf(AUTO) }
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
    var managingGroups by remember { mutableStateOf(false) }

    val minuteOfDay = now.hour * 60 + now.minute
    val activeGroupId = FavoriteRepository.activeGroup(groups, minuteOfDay)?.id
    val effective = if (selected == AUTO) activeGroupId ?: ALL else selected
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
                if (editMode) TextButton(onClick = { managingGroups = true }) { Text("그룹 관리") }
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                val options = groups.map { it.id to it.name } + (ALL to "전체")
                if (groups.isNotEmpty()) {
                    Segmented(options, effective, onSelect = { selected = it })
                }
                Spacer(Modifier.weight(1f))
                Text("$dayType 시간표 · ${now.format(DateTimeFormatter.ofPattern("HH:mm"))}", style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            // 지하철과 버스를 나눠 보기. 그룹(집/학원)과 함께 쓸 수 있다.
            Segmented(
                listOf(KIND_ALL to "전체 ${inGroup.size}", KIND_SUBWAY to "지하철 ${inGroup.count { it.type == FavoriteType.SUBWAY }}", KIND_BUS to "버스 ${inGroup.count { it.type == FavoriteType.BUS_STOP }}"),
                kind,
                onSelect = { kind = it },
            )
        }
        if (isSample) item { NoticeBox("지금은 예시 시간표예요. 실제 시간표로 바꾸는 방법은 README를 보세요.") }
        if (visible.isEmpty()) {
            item {
                TransitCard {
                    Text(
                        when (kind) {
                            KIND_SUBWAY -> "지하철 즐겨찾기가 없어요"
                            KIND_BUS -> "버스 즐겨찾기가 없어요"
                            else -> "아직 즐겨찾기가 없어요"
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        when (kind) {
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
        items(visible, key = { it.id }) { fav ->
            val onClick: () -> Unit = {
                if (editMode) editing = fav
                else when (fav.type) {
                    FavoriteType.SUBWAY -> onOpenSubway(fav.placeKey, Direction.valueOf(fav.direction ?: Direction.BANSEOK.name))
                    FavoriteType.BUS_STOP -> onOpenStop(fav.placeKey)
                }
            }
            when (fav.type) {
                FavoriteType.SUBWAY -> SubwayFavoriteCard(fav, subway[fav.id].orEmpty(), now, editMode, onClick)
                FavoriteType.BUS_STOP -> BusFavoriteCard(fav, bus[fav.placeKey], editMode, onClick)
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
            onMove = { delta -> vm.move(fav, delta) },
        )
    }
    if (managingGroups) {
        GroupManagerDialog(
            groups = groups,
            onAdd = { name, start, end -> vm.addGroup(name, start, end) },
            onRemove = { vm.removeGroup(it) },
            onDismiss = { managingGroups = false },
        )
    }
}

@Composable
private fun SubwayFavoriteCard(fav: Favorite, departures: List<Departure>, now: LocalDateTime, editMode: Boolean, onClick: () -> Unit) {
    val direction = Direction.valueOf(fav.direction ?: Direction.BANSEOK.name)
    val upcoming = TimetableEngine.upcoming(departures, now, 2)
    val catchable = TimetableEngine.firstCatchable(departures, now, fav.walkMinutes)
    val last = TimetableEngine.lastTrain(departures)
    val minsToLast = last?.let { TimetableEngine.minutesUntil(it, now) }

    TransitCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KindBadge(BadgeKind.LINE1)
            Text(fav.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            when {
                editMode -> Text("편집", color = TransitColors.Primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                minsToLast != null && minsToLast in 0..60 ->
                    Text("막차 ${minsToLast}분 전", color = TransitColors.Urgent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (upcoming.isEmpty()) {
            Text("${fav.placeKey}역 · ${direction.label} · 오늘 운행이 끝났어요", style = MaterialTheme.typography.bodyMedium, color = TransitColors.SubInk)
        } else {
            val first = upcoming[0]
            val mins = TimetableEngine.minutesUntil(first, now)
            val leave = catchable?.let {
                "도보 ${fav.walkMinutes}분 · " + leaveLabel(TimetableEngine.minutesUntilLeave(it, now, fav.walkMinutes), it.clock)
            }
            ArrivalRow(
                title = "${fav.placeKey}역 · ${direction.label}",
                subtitle = if (fav.walkMinutes > 0) leave else "${first.clock} 출발",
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
private fun BusFavoriteCard(fav: Favorite, state: BusState?, editMode: Boolean, onClick: () -> Unit) {
    rememberNow() // 매초 다시 그려 남은 시간을 줄인다
    val routes = parseRouteFilter(fav.routeFilter)
    TransitCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KindBadge(if (routes.isEmpty()) BadgeKind.STOP else BadgeKind.ROUTE)
            Text(fav.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                if (editMode) "편집" else if (state?.loading == true) "갱신 중" else "실시간",
                color = if (editMode) TransitColors.Primary else TransitColors.SubInk,
                fontSize = 12.sp,
            )
        }
        val data: StopArrivals? = state?.data
        val arrivals = data?.arrivals.orEmpty()
            .filter { it.matchesRouteFilter(routes) }
            .sortedForDisplay()
            .take(3)
        val clock = rememberRouteClock(arrivals.map { it.routeId })
        when {
            arrivals.isNotEmpty() -> arrivals.forEachIndexed { i, a ->
                if (i > 0) ThinDivider()
                val t = clock.text(a, data?.fetchedAt)
                ArrivalRow(
                    title = a.routeNo,
                    subtitle = a.destination?.let { "$it 방면" },
                    big = t.big,
                    // 차고지 대기 중이면 남은 정류장 대신 "차고지 대기 · 배차 간격 기준 예상"
                    small = if (a.isWaitingAtGarage) t.note else a.stopsAway?.let { "${it}정거장 전" },
                    urgent = t.urgent,
                    titleColor = TransitColors.Primary,
                    spoken = listOfNotNull(
                        "${a.routeNo}번 버스",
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

