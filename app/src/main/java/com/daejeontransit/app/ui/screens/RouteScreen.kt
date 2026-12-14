package com.daejeontransit.app.ui.screens

import com.daejeontransit.app.ui.components.LowFloorBadge
import com.daejeontransit.app.data.bus.busErrorText
import java.time.LocalDateTime
import com.daejeontransit.app.data.subway.DayType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daejeontransit.app.data.bus.BusNetworkMath
import com.daejeontransit.app.data.bus.BusRoute
import com.daejeontransit.app.data.bus.BusStop
import com.daejeontransit.app.data.bus.RouteBuses
import com.daejeontransit.app.data.fav.BusFavorites
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.components.NoticeBox
import com.daejeontransit.app.ui.components.Segmented
import com.daejeontransit.app.ui.components.StarButton
import com.daejeontransit.app.ui.components.ThinDivider
import com.daejeontransit.app.ui.theme.TransitColors
import com.daejeontransit.app.widget.WidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 노선 상세: 방향별 경유 정류장 목록과 지금 운행 중인 버스 위치.
 * 정류장 순서는 앱 내장 데이터, 버스 위치만 프록시(/routes/{노선ID}/buses)에서 30초마다 받는다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteScreen(routeId: String, fromStop: String?, onBack: () -> Unit, onOpenStop: (String) -> Unit) {
    val app = LocalContext.current.transitApp
    var route by remember { mutableStateOf<BusRoute?>(null) }
    var stops by remember { mutableStateOf(emptyList<BusStop>()) }
    var loaded by remember { mutableStateOf(false) }
    var buses by remember { mutableStateOf<RouteBuses?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var dirIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    val favorites by app.favorites.favorites.collectAsState(initial = emptyList())
    val favKeys = favorites.filter { it.type == FavoriteType.BUS_STOP }.map { it.placeKey }.toSet()
    val scope = rememberCoroutineScope()
    var showTimetable by remember { mutableStateOf(false) }
    var today by remember { mutableStateOf(DayType.WEEKDAY) }
    LaunchedEffect(Unit) { today = app.timetables.dayTypeFor(LocalDateTime.now()) }

    LaunchedEffect(routeId) {
        route = app.busNetwork.route(routeId)
        stops = app.busNetwork.routeStops(routeId)
        loaded = true
    }
    var refreshing by remember { mutableStateOf(false) }
    suspend fun loadBuses() {
        app.bus.routeBuses(routeId)
            .onSuccess { buses = it; error = null }
            .onFailure { error = busErrorText(it) }
    }
    LaunchedEffect(routeId) {
        while (true) {
            loadBuses()
            delay(30_000)
        }
    }

    val r = route
    val nodes = stops.map { it.node }
    val directions = if (r != null) BusNetworkMath.directions(r, nodes) else listOf(nodes)
    val byNode = stops.associateBy { it.node }
    // 처음에는 들어온 정류장이 있는 방향을 보여 준다.
    val startDir = fromStop?.let { id -> directions.indexOfFirst { dir -> dir.any { byNode[it]?.ars == id || it == id } } }
        ?.takeIf { it >= 0 } ?: 0
    val current = (dirIndex ?: startDir).coerceIn(0, directions.lastIndex.coerceAtLeast(0))
    val busNodes = BusNetworkMath.busesByDirection(directions, buses?.buses.orEmpty())
    // 저상버스가 서 있는(지난) 정류장
    val lowFloorNodes = buses?.buses.orEmpty().filter { app.vehicles.isLowFloor(it.plateNo) }.map { it.nodeId }.toSet()
    val list = directions.getOrNull(current).orEmpty().mapNotNull { byNode[it] }
    val listState = rememberLazyListState()
    LaunchedEffect(current, list.size) {
        val i = list.indexOfFirst { it.ars == fromStop || it.node == fromStop }
        if (i > 2) listState.scrollToItem(i - 2)
    }

    Column(Modifier.fillMaxSize().background(TransitColors.Surface)) {
        Column(Modifier.fillMaxWidth().background(TransitColors.Header).padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", tint = Color.White) }
            Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    r?.let { "${it.displayName}번" } ?: "노선",
                    color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                )
                if (r != null) {
                    Text(
                        listOfNotNull(r.category ?: r.type, listOfNotNull(r.start, r.turn).joinToString(" ↔ ").ifEmpty { null }).joinToString(" · "),
                        color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp,
                    )
                    r.vehicleNote?.let { Text(it, color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp) }
                    val times = listOfNotNull(
                        r.interval?.let { "배차 ${it}분" },
                        if (r.first != null && r.last != null) "첫차 ${r.first} · 막차 ${r.last}" else null,
                    ).joinToString(" · ")
                    if (times.isNotEmpty()) Text(times, color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
                    if (r.schedule.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { showTimetable = true },
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                            modifier = Modifier.padding(top = 6.dp),
                        ) {
                            Icon(Icons.Filled.Schedule, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text("  운행 시간표", color = Color.White)
                        }
                    }
                }
            }
        }
        when {
            !loaded -> Text("불러오는 중…", modifier = Modifier.padding(20.dp), color = TransitColors.SubInk)
            r == null || stops.isEmpty() -> Column(Modifier.padding(20.dp)) {
                NoticeBox("이 노선의 정류장 정보가 앱에 없어요. 노선 데이터를 갱신하면 볼 수 있어요.")
            }
            else -> {
                if (directions.size > 1) {
                    val labels = directions.mapIndexed { i, d -> i to "${byNode[d.last()]?.name ?: "종점"} 방면" }
                    Segmented(labels, current, onSelect = { dirIndex = it }, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp))
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        buses?.let { "운행 중 ${busNodes.getOrNull(current)?.size ?: 0}대 · 30초마다 갱신" } ?: "버스 위치 불러오는 중…",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                error?.let { Text(it, color = TransitColors.UrgentInk, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp)) }
                // 아래로 쓸어내리면 버스 위치를 바로 새로 받는다.
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = { scope.launch { refreshing = true; loadBuses(); refreshing = false } },
                    modifier = Modifier.fillMaxSize(),
                ) {
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), state = listState) {
                    itemsIndexed(list, key = { i, s -> "$current-$i-${s.node}" }) { i, s ->
                        val hasBus = s.node in busNodes.getOrNull(current).orEmpty()
                        val here = s.ars == fromStop || s.node == fromStop
                        val fav = s.ars in favKeys || s.node in favKeys
                        StopLine(
                            stop = s,
                            first = i == 0,
                            last = i == list.lastIndex,
                            hasBus = hasBus,
                            lowFloor = hasBus && s.node in lowFloorNodes,
                            emphasized = here || fav,
                            note = listOfNotNull(if (here) "여기" else null, if (fav) "즐겨찾기" else null).joinToString(" · "),
                            onClick = { onOpenStop(s.queryId) },
                            starred = BusFavorites.routeAtStop(favorites, setOfNotNull(s.ars, s.node), routeId) != null,
                            onStar = {
                                scope.launch {
                                    val existing = BusFavorites.routeAtStop(favorites, setOfNotNull(s.ars, s.node), routeId)
                                    if (existing != null) app.favorites.remove(existing)
                                    else app.favorites.add(BusFavorites.newRouteAtStop(s.queryId, s.name, r.displayName, routeId))
                                    WidgetUpdater.updateNow(app)
                                }
                            },
                        )
                    }
                }
                }
            }
        }
    }
    if (showTimetable) route?.let { rt ->
        val now = LocalDateTime.now()
        BusTimetableSheet(rt, today, now.hour * 60 + now.minute, onDismiss = { showTimetable = false })
    }
}

@Composable
private fun StopLine(
    stop: BusStop,
    first: Boolean,
    last: Boolean,
    hasBus: Boolean,
    lowFloor: Boolean = false,
    emphasized: Boolean,
    note: String,
    onClick: () -> Unit,
    starred: Boolean,
    onStar: () -> Unit,
) {
    val spoken = listOfNotNull(stop.name, stop.ars?.let { "정류장 번호 $it" }, if (hasBus) (if (lowFloor) "저상버스 있음" else "버스 있음") else null, note.ifEmpty { null })
        .joinToString(", ")
    Column {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 56.dp).clickable(onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = spoken },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 세로 노선 선과 정류장 점
            Box(Modifier.width(36.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.width(3.dp).weight(1f).background(if (first) Color.Transparent else TransitColors.Primary))
                    Box(Modifier.width(3.dp).weight(1f).background(if (last) Color.Transparent else TransitColors.Primary))
                }
                if (hasBus) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(TransitColors.Primary), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.DirectionsBus, contentDescription = null, tint = TransitColors.OnPrimary, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Box(Modifier.size(if (emphasized) 14.dp else 10.dp).clip(CircleShape).background(if (emphasized) TransitColors.Urgent else TransitColors.Primary))
                }
            }
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(
                    stop.name,
                    fontSize = 15.sp,
                    fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal,
                    color = TransitColors.Ink,
                )
                val sub = listOfNotNull(stop.ars, if (hasBus) "버스 있음" else null, note.ifEmpty { null }).joinToString(" · ")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (sub.isNotEmpty()) {
                        Text(
                            sub, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (lowFloor) LowFloorBadge()
                }
            }
            // 이 정류장에서 이 노선을 즐겨찾기하면 즐겨찾기 탭에서 몇 분 뒤 오는지 바로 보인다.
            StarButton(starred = starred, onToggle = onStar)
        }
        ThinDivider()
    }
}
