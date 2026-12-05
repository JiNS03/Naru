package com.daejeontransit.app.ui.screens

import androidx.compose.foundation.background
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

@Composable
fun StopScreen(stopId: String, onBack: () -> Unit) {
    val app = LocalContext.current.transitApp
    val scope = rememberCoroutineScope()
    rememberNow() // 매초 다시 그려 "N초 전 갱신"을 맞춘다
    var data by remember { mutableStateOf<StopArrivals?>(app.bus.lastKnown(stopId)) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val favorites by app.favorites.favorites.collectAsState(initial = emptyList())
    val fav = favorites.firstOrNull { it.type == FavoriteType.BUS_STOP && it.placeKey == stopId }

    suspend fun load(force: Boolean) {
        loading = true
        val r = app.bus.arrivals(stopId, force)
        r.onSuccess { data = it; error = null }.onFailure { error = it.message ?: "연결할 수 없어요" }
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
                StarButton(
                    starred = fav != null,
                    onToggle = {
                        scope.launch {
                            if (fav != null) app.favorites.remove(fav)
                            else app.favorites.add(Favorite(type = FavoriteType.BUS_STOP, placeKey = stopId, title = data?.stopName ?: "정류장 $stopId"))
                            WidgetUpdater.updateNow(app)
                        }
                    },
                    offTint = Color.White,
                )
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
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            items(data?.arrivals.orEmpty().sortedBy { it.minutes ?: Int.MAX_VALUE }) { a ->
                val spoken = listOfNotNull(
                    "${a.routeNo}번 버스",
                    a.destination?.let { "$it 방면" },
                    a.minutes?.let { if (it <= 0) "곧 도착" else "${it}분 후 도착" } ?: a.message,
                    a.stopsAway?.let { "${it}정거장 전" },
                    if (a.isFirst) "첫차" else null,
                    if (a.isLast) "막차" else null,
                ).joinToString(", ")
                Row(
                    Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spoken }.padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(a.routeNo, color = TransitColors.Primary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        val sub = listOfNotNull(a.routeType, a.destination?.let { "$it 방면" }).joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall)
                    }
                    Column(Modifier.padding(start = 12.dp), horizontalAlignment = Alignment.End) {
                        val m = a.minutes
                        Text(
                            when {
                                m == null -> a.message ?: "-"
                                m <= 0 -> "곧 도착"
                                else -> "${m}분"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = if ((m ?: 99) <= 2) TransitColors.Urgent else TransitColors.Ink,
                        )
                        val extra = listOfNotNull(
                            a.stopsAway?.let { "${it}정거장 전" },
                            a.message.takeIf { m != null },
                            if (a.isFirst) "첫차" else null,
                            if (a.isLast) "막차" else null,
                        ).joinToString(" · ")
                        if (extra.isNotEmpty()) Text(extra, style = MaterialTheme.typography.bodySmall)
                    }
                }
                ThinDivider()
            }
        }
    }
}
