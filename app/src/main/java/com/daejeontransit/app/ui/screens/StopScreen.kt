package com.daejeontransit.app.ui.screens

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Box
import com.daejeontransit.app.ui.components.LowFloorBadge
import com.daejeontransit.app.data.bus.busErrorText
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import com.daejeontransit.app.data.bus.sortedForDisplay
import com.daejeontransit.app.ui.components.rememberRouteClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daejeontransit.app.data.bus.StopArrivals
import com.daejeontransit.app.data.fav.BusFavorites
import com.daejeontransit.app.data.fav.Favorite
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.components.StarButton
import com.daejeontransit.app.ui.components.ThinDivider
import com.daejeontransit.app.ui.components.rememberNow
import com.daejeontransit.app.ui.theme.TransitColors
import com.daejeontransit.app.widget.WidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopScreen(
    stopId: String,
    onBack: () -> Unit,
    onOpenRoute: (routeId: String) -> Unit = {},
    /** 노선 화면에서 들어왔으면 그 노선ID. 위 별표가 '이 노선만 / 정류장 전체'를 고르게 하고, 그 노선을 맨 위에 둔다. */
    focusRoute: String? = null,
) {
    val app = LocalContext.current.transitApp
    val scope = rememberCoroutineScope()
    rememberNow() // 매초 다시 그려 "N초 전 갱신"을 맞춘다
    var data by remember { mutableStateOf<StopArrivals?>(app.bus.lastKnown(stopId)) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val favorites by app.favorites.favorites.collectAsState(initial = emptyList())
    // 같은 정류장이 5자리·7자리 어느 쪽으로 저장됐든 찾는다.
    val stopIds = setOfNotNull(stopId, data?.arsId, data?.busNodeId)
    val fav = BusFavorites.stop(favorites, stopIds)
    val focusFav = focusRoute?.let { BusFavorites.routeAtStop(favorites, stopIds, it) }
    var focusName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(focusRoute) { focusName = focusRoute?.let { app.busNetwork.route(it)?.displayName } }
    var starMenu by remember { mutableStateOf(false) }

    suspend fun load(force: Boolean) {
        loading = true
        val r = app.bus.arrivals(stopId, force)
        r.onSuccess { data = it; error = null }.onFailure { error = busErrorText(it) }
        loading = false
    }
    LaunchedEffect(stopId) {
        while (true) {
            load(force = false)
            delay(30_000)
        }
    }

    val name = fav?.title ?: data?.stopName ?: "정류장 $stopId"
    val ageSec = data?.let { ((System.currentTimeMillis() - it.fetchedAt) / 1000).coerceAtLeast(0) }

    Column(Modifier.fillMaxSize().background(TransitColors.Surface)) {
        Column(
            Modifier.fillMaxWidth().background(TransitColors.Header).padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", tint = Color.White) }
                Row(Modifier.weight(1f)) {}
                fun toggleStop() = scope.launch {
                    if (fav != null) app.favorites.remove(fav)
                    else app.favorites.add(Favorite(type = FavoriteType.BUS_STOP, placeKey = stopId, title = data?.stopName ?: "정류장 $stopId"))
                    WidgetUpdater.updateNow(app)
                }
                fun toggleFocus() = scope.launch {
                    val rid = focusRoute ?: return@launch
                    if (focusFav != null) app.favorites.remove(focusFav)
                    else app.favorites.add(
                        BusFavorites.newRouteAtStop(
                            stopId = data?.arsId ?: stopId,
                            stopName = data?.stopName ?: "정류장 $stopId",
                            routeName = focusName ?: data?.arrivals?.firstOrNull { it.routeId == rid }?.routeNo ?: rid,
                            routeId = rid,
                        ),
                    )
                    WidgetUpdater.updateNow(app)
                }
                Box {
                    StarButton(
                        starred = fav != null || focusFav != null,
                        // 노선에서 들어왔으면 '이 노선만'과 '정류장 전체' 중에 고른다 (예전에는 늘 정류장 전체가 저장됐다).
                        onToggle = { if (focusRoute != null) starMenu = true else toggleStop() },
                        offTint = Color.White,
                    )
                    DropdownMenu(expanded = starMenu, onDismissRequest = { starMenu = false }) {
                        val rn = focusName ?: "이 노선"
                        DropdownMenuItem(
                            text = { Text(if (focusFav != null) "${rn}번 즐겨찾기 해제" else "${rn}번만 즐겨찾기") },
                            onClick = { starMenu = false; toggleFocus() },
                        )
                        DropdownMenuItem(
                            text = { Text(if (fav != null) "정류장 전체 즐겨찾기 해제" else "이 정류장 모든 버스 즐겨찾기") },
                            onClick = { starMenu = false; toggleStop() },
                        )
                    }
                }
            }
            Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("정류장 번호 ${data?.arsId ?: stopId}", color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
            }
        }
        Row(
            Modifier.fillMaxWidth().background(TransitColors.Background).padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when {
                    loading -> "갱신 중…"
                    ageSec != null -> "노선 ${data?.arrivals?.size ?: 0}개 · ${ageSec}초 전 갱신"
                    else -> " "
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = { scope.launch { load(force = true) } }) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Text(" 새로고침", fontSize = 13.sp)
            }
        }
        error?.let {
            Text(it, color = TransitColors.UrgentInk, modifier = Modifier.padding(20.dp))
        }
        val clock = rememberRouteClock(data?.arrivals.orEmpty().map { it.routeId }, data?.busNodeId ?: stopId)
        // 아래로 쓸어내리면 도착 정보를 바로 새로 받는다.
        PullToRefreshBox(isRefreshing = loading, onRefresh = { scope.launch { load(force = true) } }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            // 오는 버스가 없으면(심야 등) 빈 화면 대신 안내
            if (data != null && data?.arrivals.isNullOrEmpty() && error == null) {
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("지금 오는 버스가 없어요", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "운행 시간이 끝났거나 아직 시작 전일 수 있어요. 노선별 첫차·막차는 버스 번호를 검색해 노선 화면의 운행 시간표에서 볼 수 있어요.",
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 6.dp, start = 12.dp, end = 12.dp),
                        )
                    }
                }
            }
            // 노선에서 들어왔으면 그 노선을 맨 위에
            items(data?.arrivals.orEmpty().sortedForDisplay().sortedBy { if (focusRoute != null && it.routeId == focusRoute) 0 else 1 }) { a ->
                val t = clock.text(a, data?.fetchedAt)
                val lowFloor = app.vehicles.isLowFloor(a.carNo)
                val spoken = listOfNotNull(
                    "${a.routeNo}번 버스",
                    if (lowFloor) "저상버스" else null,
                    a.destination?.let { "$it 방면" },
                    t.spoken,
                    a.stopsAway?.takeIf { !a.isWaitingAtGarage }?.let { "${it}정거장 전" },
                    if (a.isFirst) "첫차" else null,
                    if (a.isLast) "막차" else null,
                ).joinToString(", ")
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (focusRoute != null && a.routeId == focusRoute) Modifier.background(TransitColors.PrimarySoft) else Modifier)
                        .then(if (a.routeId != null) Modifier.clickable(onClickLabel = "노선 보기") { onOpenRoute(a.routeId) } else Modifier)
                        .semantics(mergeDescendants = true) { contentDescription = spoken }
                        .padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                a.routeNo, color = TransitColors.Primary, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (lowFloor) LowFloorBadge()
                        }
                        val sub = listOfNotNull(a.routeType, a.destination?.let { "$it 방면" }).joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall)
                    }
                    Column(Modifier.padding(start = 12.dp), horizontalAlignment = Alignment.End) {
                        Text(
                            t.big,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = if (t.urgent) TransitColors.Urgent else TransitColors.Ink,
                        )
                        val extra = listOfNotNull(
                            // 차고지 대기 중이면 남은 정류장 수도 의미가 없어 빼고 대기 안내를 쓴다.
                            a.stopsAway?.takeIf { !a.isWaitingAtGarage }?.let { "${it}정거장 전" },
                            t.note,
                            if (a.isFirst) "첫차" else null,
                            if (a.isLast) "막차" else null,
                        ).joinToString(" · ")
                        if (extra.isNotEmpty()) Text(extra, style = MaterialTheme.typography.bodySmall)
                    }
                    // 이 정류장의 이 노선만 즐겨찾기 ("301번 · 국립중앙과학관입구")
                    a.routeId?.let { rid ->
                        val routeFav = BusFavorites.routeAtStop(favorites, stopIds, rid)
                        StarButton(
                            starred = routeFav != null,
                            onToggle = {
                                scope.launch {
                                    if (routeFav != null) app.favorites.remove(routeFav)
                                    else app.favorites.add(
                                        BusFavorites.newRouteAtStop(
                                            stopId = data?.arsId ?: stopId,
                                            stopName = data?.stopName ?: name,
                                            routeName = BusFavorites.routeName(a.routeNo, a.routeType),
                                            routeId = rid,
                                        ),
                                    )
                                    WidgetUpdater.updateNow(app)
                                }
                            },
                        )
                    }
                }
                ThinDivider()
            }
        }
    }
    }
}
