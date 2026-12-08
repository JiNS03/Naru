package com.daejeontransit.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daejeontransit.app.LocalRequestNotifications
import com.daejeontransit.app.data.fav.Favorite
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.data.subway.Departure
import com.daejeontransit.app.data.subway.Direction
import com.daejeontransit.app.data.subway.TimetableEngine
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.components.KindBadge
import com.daejeontransit.app.ui.components.BadgeKind
import com.daejeontransit.app.ui.components.NoticeBox
import com.daejeontransit.app.ui.components.Pill
import com.daejeontransit.app.ui.components.StarButton
import com.daejeontransit.app.ui.components.TransitCard
import com.daejeontransit.app.ui.components.rememberNow
import com.daejeontransit.app.ui.theme.TransitColors
import com.daejeontransit.app.widget.WidgetUpdater
import kotlinx.coroutines.launch

@Composable
fun SubwayScreen(initialStation: String?, initialDirection: Direction?) {
    val app = LocalContext.current.transitApp
    val scope = rememberCoroutineScope()
    val now = rememberNow()
    val serviceDate = TimetableEngine.serviceDate(now)

    var stations by remember { mutableStateOf(emptyList<String>()) }
    var station by rememberSaveable { mutableStateOf(initialStation ?: "시청") }
    // 즐겨찾기 등에서 역을 정해 열지 않았으면 기본 역(없으면 마지막에 본 역)으로 연다.
    var startLoaded by rememberSaveable { mutableStateOf(initialStation != null) }
    val defaultStation by app.settings.defaultStation.collectAsState(initial = null)
    var focus by rememberSaveable { mutableStateOf(initialDirection ?: Direction.BANSEOK) }
    var departures by remember { mutableStateOf<Map<Direction, List<Departure>>>(emptyMap()) }
    var dayLabel by remember { mutableStateOf("") }
    var isSample by remember { mutableStateOf(false) }
    var holidaysOutdated by remember { mutableStateOf(false) }
    var pickerOpen by remember { mutableStateOf(false) }
    val favorites by app.favorites.favorites.collectAsState(initial = emptyList())
    val requestNotifications = LocalRequestNotifications.current

    LaunchedEffect(Unit) {
        stations = app.timetables.stations()
        isSample = app.timetables.isSample()
        if (!startLoaded) {
            app.settings.subwayStartStation()?.takeIf { it in stations }?.let { station = it }
            startLoaded = true
        }
    }
    LaunchedEffect(station, startLoaded) { if (startLoaded) app.settings.setLastStation(station) }
    LaunchedEffect(serviceDate.year) {
        holidaysOutdated = app.timetables.missingHolidayYears(serviceDate).isNotEmpty()
    }
    LaunchedEffect(station, serviceDate) {
        departures = Direction.entries.associateWith { app.timetables.departures(station, it, now) }
        dayLabel = app.timetables.dayTypeFor(now).label
    }

    /** 이 역이 그 방향의 종착역인지. 종착역에서는 그 방향으로 떠나는 열차가 없다. */
    fun isTerminus(d: Direction): Boolean =
        station == (if (d == Direction.BANSEOK) stations.firstOrNull() else stations.lastOrNull())

    fun favFor(d: Direction): Favorite? =
        favorites.firstOrNull { it.type == FavoriteType.SUBWAY && it.placeKey == station && it.direction == d.name }

    fun toggleStar(d: Direction) = scope.launch {
        val existing = favFor(d)
        if (existing != null) app.favorites.remove(existing)
        else app.favorites.add(Favorite(type = FavoriteType.SUBWAY, placeKey = station, direction = d.name, title = "${station}역 ${d.shortLabel}"))
        app.lastTrainScheduler.rescheduleAll()
        WidgetUpdater.updateNow(app)
    }

    fun setAlert(d: Direction, on: Boolean) = scope.launch {
        if (on) requestNotifications()
        val existing = favFor(d)
        if (existing != null) app.favorites.update(existing.copy(lastTrainAlert = on))
        else app.favorites.add(
            Favorite(type = FavoriteType.SUBWAY, placeKey = station, direction = d.name, title = "${station}역 ${d.shortLabel}", lastTrainAlert = on),
        )
        app.lastTrainScheduler.rescheduleAll()
    }

    val idx = stations.indexOf(station)
    val focusList = TimetableEngine.upcoming(departures[focus].orEmpty(), now)
    val all = departures[focus].orEmpty()

    if (pickerOpen) {
        StationPickerSheet(
            stations = stations,
            current = station,
            defaultStation = defaultStation,
            favoriteStations = favorites.filter { it.type == FavoriteType.SUBWAY }.map { it.placeKey }.toSet(),
            onPick = { station = it; pickerOpen = false },
            onSetDefault = { name -> scope.launch { app.settings.setDefaultStation(name) } },
            onDismiss = { pickerOpen = false },
        )
    }

    LazyColumn(
        Modifier.fillMaxSize().background(TransitColors.Background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("지하철", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                Text("$dayLabel 시간표 기준", style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KindBadge(BadgeKind.LINE1)
                Box(Modifier.weight(1f)) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(TransitColors.Surface)
                            .clickable { pickerOpen = true }.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${station}역", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (station == defaultStation) Text("기본 역 · ", color = TransitColors.Primary, fontSize = 13.sp)
                        Text("변경 ▾", color = TransitColors.SubInk, fontSize = 14.sp)
                    }

                }
            }
        }
        if (idx >= 0) item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stations.getOrNull(idx - 1)?.let { "← $it" } ?: "반석 종점", style = MaterialTheme.typography.bodySmall)
                Box(Modifier.weight(1f).height(3.dp).background(TransitColors.Line1))
                Text(station, color = TransitColors.Line1, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Box(Modifier.weight(1f).height(3.dp).background(TransitColors.Line1))
                Text(stations.getOrNull(idx + 1)?.let { "$it →" } ?: "판암 종점", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (isSample) item { NoticeBox("예시 시간표로 계산한 시각이에요. 실제 열차 시각과 달라요.") }
        if (holidaysOutdated) item { NoticeBox("공휴일 정보 갱신 필요: 휴일 시간표가 틀릴 수 있어요.") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Direction.entries.forEach { d ->
                    val fav = favFor(d)
                    DirectionCard(
                        direction = d,
                        list = departures[d].orEmpty(),
                        walk = fav?.walkMinutes ?: 0,
                        selected = d == focus,
                        terminus = isTerminus(d),
                        starred = fav != null,
                        onSelect = { focus = d },
                        onStar = { toggleStar(d) },
                        now = now,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        item {
            TransitCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${focus.label} 남은 열차", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    val first = all.firstOrNull()?.clock ?: "-"
                    val last = TimetableEngine.lastTrain(all)?.clock ?: "-"
                    Text("첫차 $first · 막차 $last", style = MaterialTheme.typography.bodySmall)
                }
                if (isTerminus(focus)) Text("${station}역은 ${focus.label} 종착역이라 이 방향 열차가 없어요", color = TransitColors.SubInk)
                else if (focusList.isEmpty()) Text("오늘 운행이 끝났어요", color = TransitColors.SubInk)
            }
        }
        val lastDep = TimetableEngine.lastTrain(all)
        items(focusList.take(12), key = { it.minuteOfServiceDay }) { dep ->
            val mins = TimetableEngine.minutesUntil(dep, now)
            val spoken = listOfNotNull(
                "${dep.clock} 열차",
                if (mins <= 0) "곧 도착" else "${mins}분 후 도착",
                if (dep == lastDep) "막차" else null,
            ).joinToString(", ")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TransitColors.Surface)
                    .semantics(mergeDescendants = true) { contentDescription = spoken }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(dep.clock, fontWeight = if (dep == focusList.first()) FontWeight.Bold else FontWeight.Normal, fontSize = 15.sp)
                if (dep == lastDep) Pill("막차", TransitColors.UrgentSoft, TransitColors.UrgentInk, Modifier.padding(start = 8.dp))
                Box(Modifier.weight(1f))
                Text(
                    if (mins <= 0) "곧 도착" else "${mins}분 후",
                    color = if (mins <= 3) TransitColors.Urgent else TransitColors.SubInk,
                    fontWeight = if (mins <= 3) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
        item {
            val fav = favFor(focus)
            TransitCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("막차 알림 · ${focus.label}", style = MaterialTheme.typography.titleSmall)
                        Text("켜면 즐겨찾기에도 추가돼요. 도보 시간 반영", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = fav?.lastTrainAlert == true, onCheckedChange = { setAlert(focus, it) })
                }
            }
        }
    }
}

@Composable
private fun DirectionCard(
    direction: Direction,
    list: List<Departure>,
    walk: Int,
    selected: Boolean,
    terminus: Boolean,
    starred: Boolean,
    onSelect: () -> Unit,
    onStar: () -> Unit,
    now: java.time.LocalDateTime,
    modifier: Modifier = Modifier,
) {
    val next = TimetableEngine.upcoming(list, now, 1).firstOrNull()
    val catchable = TimetableEngine.firstCatchable(list, now, walk)
    val mins = next?.let { TimetableEngine.minutesUntil(it, now) }
    val shape = RoundedCornerShape(20.dp)
    val leaveNow = walk > 0 && catchable != null && TimetableEngine.minutesUntilLeave(catchable, now, walk) <= 0
    val spoken = listOfNotNull(
        direction.label,
        when {
            terminus -> "종착역"
            mins == null -> "운행이 끝났어요"
            mins <= 0 -> "곧 도착"
            else -> "${mins}분 후 도착"
        },
        next?.let { "${it.clock} 도착 예정" },
        if (leaveNow) "지금 출발하세요" else null,
    ).joinToString(", ")
    Column(
        modifier
            .clip(shape)
            .background(TransitColors.Surface)
            .then(if (selected) Modifier.border(2.dp, TransitColors.Primary, shape) else Modifier)
            .clickable(onClick = onSelect)
            .semantics(mergeDescendants = true) { contentDescription = spoken }
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(direction.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (!terminus) StarButton(starred, onStar)
        }
        Text(
            when {
                terminus -> "종착역"
                mins == null -> "운행 종료"
                mins <= 0 -> "곧 도착"
                else -> "${mins}분"
            },
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = if ((mins ?: 99) <= 3) TransitColors.Urgent else TransitColors.Ink,
        )
        Text(next?.let { "${it.clock} 도착 예정" } ?: " ", style = MaterialTheme.typography.bodySmall)
        if (walk > 0 && catchable != null) {
            val leave = TimetableEngine.minutesUntilLeave(catchable, now, walk)
            Pill(
                if (leave <= 0) "지금 출발 · 도보 ${walk}분" else "${TimetableEngine.formatMinute(catchable.minuteOfServiceDay - walk)}까지 출발",
                if (leave <= 0) TransitColors.UrgentSoft else TransitColors.Background,
                if (leave <= 0) TransitColors.UrgentInk else TransitColors.SubInk,
                Modifier.padding(top = 4.dp, end = 12.dp),
            )
        }
    }
}
