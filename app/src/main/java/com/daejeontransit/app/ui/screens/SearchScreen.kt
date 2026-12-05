package com.daejeontransit.app.ui.screens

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
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.data.subway.Direction
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.components.SectionLabel
import com.daejeontransit.app.ui.components.ThinDivider
import com.daejeontransit.app.ui.theme.TransitColors

/**
 * v1 검색: 지하철역 이름, 정류장 번호(표지판 5자리, 정류소ID 7자리도 가능), 내 즐겨찾기.
 * 정류장 이름·버스 노선 검색은 정류소/노선 정보 API를 프록시에 붙인 뒤 추가한다 (README 참고).
 */
@Composable
fun SearchScreen(
    onOpenSubway: (String, Direction?) -> Unit,
    onOpenStop: (String) -> Unit,
) {
    val app = LocalContext.current.transitApp
    var query by rememberSaveable { mutableStateOf("") }
    var stations by remember { mutableStateOf(emptyList<String>()) }
    val favorites by app.favorites.favorites.collectAsState(initial = emptyList())
    LaunchedEffect(Unit) { stations = app.timetables.stations() }

    val q = query.trim().removeSuffix("역")
    val stationHits = if (q.isEmpty()) emptyList() else stations.filter { it.contains(q) }
    val favHits = if (q.isEmpty()) emptyList() else favorites.filter { it.title.contains(q) || it.placeKey.contains(q) }
    val stopId = query.trim().takeIf { BusRepository.STOP_ID.matches(it) }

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
                placeholder = { Text("역 이름 또는 정류장 번호 5자리") },
                singleLine = true,
                keyboardOptions = KeyboardOptions.Default,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            )
        }
        if (stopId != null) {
            item { SectionLabel("정류장") }
            item {
                ResultRow(
                    icon = { Icon(Icons.Filled.DirectionsBus, contentDescription = null, tint = TransitColors.Primary) },
                    iconBg = TransitColors.PrimarySoft,
                    title = "정류장 번호 $stopId",
                    subtitle = "실시간 도착 정보 보기",
                    onClick = { onOpenStop(stopId) },
                )
            }
        }
        if (stationHits.isNotEmpty()) {
            item { SectionLabel("지하철역") }
            items(stationHits) { s ->
                ResultRow(
                    icon = { Text("1", color = TransitColors.Line1, fontWeight = FontWeight.Bold) },
                    iconBg = TransitColors.Line1Soft,
                    title = "${s}역",
                    subtitle = "1호선",
                    onClick = { onOpenSubway(s, null) },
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
                        if (f.type == FavoriteType.SUBWAY) onOpenSubway(f.placeKey, f.direction?.let { Direction.valueOf(it) })
                        else onOpenStop(f.placeKey)
                    },
                )
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().padding(top = 20.dp).clip(RoundedCornerShape(14.dp)).background(TransitColors.Background).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("정류장 번호는 정류장 표지판에 적힌 5자리 숫자예요.", fontSize = 13.sp, color = TransitColors.SubInk)
                Text("정류장 이름·버스 번호 검색은 다음 버전에서 추가돼요.", fontSize = 13.sp, color = TransitColors.SubInk)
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
        }
        ThinDivider()
    }
}
