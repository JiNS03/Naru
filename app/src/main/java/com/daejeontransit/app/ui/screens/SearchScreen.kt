package com.daejeontransit.app.ui.screens

import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daejeontransit.app.data.bus.BusRepository
import com.daejeontransit.app.data.bus.BusRoute
import com.daejeontransit.app.data.bus.BusStop
import com.daejeontransit.app.data.fav.BusFavorites
import com.daejeontransit.app.data.fav.Favorite
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.data.subway.Direction
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.components.SectionLabel
import com.daejeontransit.app.ui.components.StarButton
import com.daejeontransit.app.ui.components.ThinDivider
import com.daejeontransit.app.ui.theme.TransitColors
import com.daejeontransit.app.widget.WidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 검색: 지하철역 이름, 버스 정류장 이름(앱 내장 목록), 정류장 번호(표지판 5자리, 정류소ID 7자리도 가능), 내 즐겨찾기.
 * 정류장 이름 검색은 기기 안에서 한다 (assets/bus_network.json). 검색어를 서버로 보내지 않는다.
 */
@Composable
fun SearchScreen(
    onOpenSubway: (String, Direction?) -> Unit,
    onOpenStop: (String) -> Unit,
    onOpenRoute: (routeId: String) -> Unit,
) {
    val app = LocalContext.current.transitApp
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var stations by remember { mutableStateOf(emptyList<String>()) }
    var busReady by remember { mutableStateOf<Boolean?>(null) }
    var stopHits by remember { mutableStateOf(emptyList<BusStop>()) }
    var routeHits by remember { mutableStateOf(emptyList<BusRoute>()) }
    val favorites by app.favorites.favorites.collectAsState(initial = emptyList())
    val recent by app.settings.recentSearches.collectAsState(initial = emptyList())
    // 결과를 눌러 이동할 때 검색어를 최근 검색에 남긴다 (이 휴대폰에만 저장, 최대 5개).
    fun saveQueryThen(action: () -> Unit) {
        val q = query.trim()
        if (q.isNotEmpty()) scope.launch { app.settings.addRecentSearch(q) }
        action()
    }
    val openStop: (String) -> Unit = { id -> saveQueryThen { onOpenStop(id) } }
    val openRoute: (String) -> Unit = { id -> saveQueryThen { onOpenRoute(id) } }
    val openSubway: (String, Direction?) -> Unit = { st, d -> saveQueryThen { onOpenSubway(st, d) } }
    LaunchedEffect(Unit) {
        stations = app.timetables.stations()
        busReady = app.busNetwork.isAvailable()
    }

    val q = query.trim().removeSuffix("역")
    val stationHits = if (q.isEmpty()) emptyList() else stations.filter { it.contains(q) }
    val favHits = if (q.isEmpty()) emptyList() else favorites.filter { it.title.contains(q) || it.placeKey.contains(q) }
    val stopId = query.trim().takeIf { BusRepository.STOP_ID.matches(it) }

    // 입력이 멈추고 300ms 뒤에 찾는다.
    LaunchedEffect(query, busReady) {
        val text = query.trim()
        if (text.isEmpty() || busReady != true) {
            stopHits = emptyList()
            routeHits = emptyList()
            return@LaunchedEffect
        }
        delay(300)
        // 5자리·7자리 숫자는 정류장 번호로 보고 노선 검색은 하지 않는다.
        routeHits = if (BusRepository.STOP_ID.matches(text)) emptyList() else app.busNetwork.searchRoutes(text)
        stopHits = app.busNetwork.search(text)
    }

    fun favFor(stop: BusStop): Favorite? = BusFavorites.stop(favorites, setOfNotNull(stop.ars, stop.node))

    fun toggleStar(stop: BusStop) = scope.launch {
        val existing = favFor(stop)
        if (existing != null) app.favorites.remove(existing)
        else app.favorites.add(Favorite(type = FavoriteType.BUS_STOP, placeKey = stop.queryId, title = stop.name))
        WidgetUpdater.updateNow(app)
    }

    LazyColumn(
        Modifier.fillMaxSize().background(TransitColors.Surface),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
    ) {
        item { Text("검색", style = MaterialTheme.typography.headlineMedium) }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(30) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "검색어 지우기") }
                },
                placeholder = { Text("역·정류장 이름, 버스 번호, 정류장 번호") },
                singleLine = true,
                keyboardOptions = KeyboardOptions.Default,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            )
        }
        if (query.isBlank() && recent.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("최근 검색", modifier = Modifier.weight(1f))
                    TextButton(onClick = { scope.launch { app.settings.clearRecentSearches() } }) { Text("전체 삭제") }
                }
            }
            items(recent, key = { "recent-$it" }) { r ->
                Row(Modifier.fillMaxWidth().clickable { query = r }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = TransitColors.SubInk)
                    Text(r, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
                    IconButton(onClick = { scope.launch { app.settings.removeRecentSearch(r) } }) {
                        Icon(Icons.Filled.Close, contentDescription = "$r 기록 지우기", tint = TransitColors.SubInk)
                    }
                }
            }
        }
        if (routeHits.isNotEmpty()) {
            item { SectionLabel("버스 노선") }
            items(routeHits, key = { "route-${it.id}" }) { r ->
                ResultRow(
                    icon = { Text(r.type?.take(1) ?: "버", color = TransitColors.Primary, fontWeight = FontWeight.Bold) },
                    iconBg = TransitColors.PrimarySoft,
                    title = "${r.displayName}번",
                    subtitle = listOfNotNull(r.category ?: r.type, listOfNotNull(r.start, r.turn).joinToString(" ↔ ").ifEmpty { null }).joinToString(" · "),
                    onClick = { openRoute(r.id) },
                )
            }
        }
        // 번호로 찾은 정류장이 이름 검색 결과에도 있으면 한 번만 보여 준다.
        val numberOnly = stopId != null && stopHits.none { it.ars == stopId || it.node == stopId }
        if (numberOnly || stopHits.isNotEmpty()) {
            item { SectionLabel("버스 정류장") }
        }
        if (numberOnly) {
            item {
                ResultRow(
                    icon = { Icon(Icons.Filled.DirectionsBus, contentDescription = null, tint = TransitColors.Primary) },
                    iconBg = TransitColors.PrimarySoft,
                    title = "정류장 번호 $stopId",
                    subtitle = "실시간 도착 정보 보기",
                    onClick = { openStop(stopId!!) },
                )
            }
        }
        items(stopHits, key = { "stop-${it.node}" }) { s ->
            ResultRow(
                icon = { Icon(Icons.Filled.DirectionsBus, contentDescription = null, tint = TransitColors.Primary) },
                iconBg = TransitColors.PrimarySoft,
                title = s.name,
                subtitle = listOfNotNull(s.ars?.let { "정류장 번호 $it" }, "노선 ${s.routes.size}개").joinToString(" · "),
                onClick = { openStop(s.queryId) },
                trailing = { StarButton(starred = favFor(s) != null, onToggle = { toggleStar(s) }) },
            )
        }
        if (stationHits.isNotEmpty()) {
            item { SectionLabel("지하철역") }
            items(stationHits) { s ->
                ResultRow(
                    icon = { Text("1", color = TransitColors.Line1, fontWeight = FontWeight.Bold) },
                    iconBg = TransitColors.Line1Soft,
                    title = "${s}역",
                    subtitle = "1호선",
                    onClick = { openSubway(s, null) },
                )
            }
        }
        if (favHits.isNotEmpty()) {
            item { SectionLabel("내 즐겨찾기") }
            items(favHits, key = { it.id }) { f ->
                ResultRow(
                    icon = { Text("★", color = TransitColors.Star) },
                    iconBg = TransitColors.StarSoft,
                    title = f.title,
                    subtitle = if (f.type == FavoriteType.SUBWAY) "${f.placeKey}역" else "정류장 번호 ${f.placeKey}",
                    onClick = {
                        if (f.type == FavoriteType.SUBWAY) openSubway(f.placeKey, f.direction?.let { Direction.valueOf(it) })
                        else openStop(f.placeKey)
                    },
                )
            }
        }
        if (q.isNotEmpty() && stopHits.isEmpty() && routeHits.isEmpty() && stationHits.isEmpty() && favHits.isEmpty() && stopId == null && busReady != null) {
            item {
                Text(
                    "'${query.trim()}'에 맞는 역이나 정류장이 없어요. 이름을 줄여서 찾아보세요.",
                    modifier = Modifier.padding(top = 16.dp),
                    color = TransitColors.SubInk,
                )
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().padding(top = 20.dp).clip(RoundedCornerShape(14.dp)).background(TransitColors.Background).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("정류장 번호는 정류장 표지판에 적힌 5자리 숫자예요.", fontSize = 13.sp, color = TransitColors.SubInk)
                Text(
                    if (busReady == false) "정류장 이름 검색 데이터가 아직 앱에 없어요. 번호로 찾아 주세요."
                    else "버스 번호(예: 201)로 찾으면 노선이 나와요. 노선에서 정류장 옆 별표를 누르면 그 정류장에 몇 분 뒤 오는지 즐겨찾기로 바로 볼 수 있어요.",
                    fontSize = 13.sp,
                    color = TransitColors.SubInk,
                )
            }
        }
    }
}

@Composable
private fun ResultRow(
    icon: @Composable () -> Unit,
    iconBg: androidx.compose.ui.graphics.Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(iconBg), contentAlignment = Alignment.Center) { icon() }
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            trailing?.invoke()
        }
        ThinDivider()
    }
}
