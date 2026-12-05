package com.daejeontransit.app.ui.screens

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
private const val AUTO = -2L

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
    var editMode by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Favorite?>(null) }
    var managingGroups by remember { mutableStateOf(false) }

    val minuteOfDay = now.hour * 60 + now.minute
    val activeGroupId = FavoriteRepository.activeGroup(groups, minuteOfDay)?.id
    val effective = if (selected == AUTO) activeGroupId ?: ALL else selected
    val visible = if (effective == ALL) favorites else favorites.filter { it.groupId == effective }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(TransitColors.Background),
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
                Text("정류장 번호, 역 검색", color = TransitColors.SubInk, fontSize = 15.sp)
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
        if (isSample) item { NoticeBox("지금은 예시 시간표예요. 실제 시간표로 바꾸는 방법은 README를 보세요.") }
        if (visible.isEmpty()) {
            item {
                TransitCard {
                    Text("아직 즐겨찾기가 없어요", style = MaterialTheme.typography.titleMedium)
                    Text("지하철 탭이나 정류장 화면에서 별표를 눌러 추가하세요.", style = MaterialTheme.typography.bodyMedium, color = TransitColors.SubInk)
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
    val routes = fav.routeFilter.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    TransitCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KindBadge(BadgeKind.STOP)
            Text(fav.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                if (editMode) "편집" else if (state?.loading == true) "갱신 중" else "실시간",
                color = if (editMode) TransitColors.Primary else TransitColors.SubInk,
                fontSize = 12.sp,
            )
        }
        val data: StopArrivals? = state?.data
        val arrivals = data?.arrivals.orEmpty()
            .filter { routes.isEmpty() || it.routeNo in routes }
            .sortedBy { it.minutes ?: Int.MAX_VALUE }
            .take(3)
        when {
            arrivals.isNotEmpty() -> arrivals.forEachIndexed { i, a ->
                if (i > 0) ThinDivider()
                ArrivalRow(
                    title = a.routeNo,
                    subtitle = a.destination?.let { "$it 방면" },
                    big = a.minutes?.let { minutesLabel(it) } ?: (a.message ?: "-"),
                    small = a.stopsAway?.let { "${it}정거장 전" },
                    urgent = (a.minutes ?: 99) <= 2,
                    titleColor = TransitColors.Primary,
                    spoken = listOfNotNull(
                        "${a.routeNo}번 버스",
                        a.destination?.let { "$it 방면" },
                        a.minutes?.let { if (it <= 0) "곧 도착" else "${it}분 후 도착" } ?: a.message,
                        a.stopsAway?.let { "${it}정거장 전" },
                    ).joinToString(", "),
                )
            }
            state?.error != null -> Text(state.error, style = MaterialTheme.typography.bodyMedium, color = TransitColors.UrgentInk)
            state?.loading == true || state == null -> Text("불러오는 중…", style = MaterialTheme.typography.bodyMedium, color = TransitColors.SubInk)
            else -> Text("도착 예정인 버스가 없어요", style = MaterialTheme.typography.bodyMedium, color = TransitColors.SubInk)
        }
    }
}

