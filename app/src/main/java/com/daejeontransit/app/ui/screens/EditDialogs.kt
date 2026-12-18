package com.daejeontransit.app.ui.screens

import com.daejeontransit.app.ui.components.SmoothBottomSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daejeontransit.app.data.fav.BusFavorites
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.data.fav.FavGroup
import com.daejeontransit.app.data.fav.Favorite
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.ui.theme.TransitColors
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditFavoriteSheet(
    favorite: Favorite,
    groups: List<FavGroup>,
    onDismiss: () -> Unit,
    onSave: (Favorite) -> Unit,
    onDelete: (Favorite) -> Unit,
    onMove: (Int) -> Unit,
) {
    var title by remember(favorite.id) { mutableStateOf(favorite.title) }
    var walk by remember(favorite.id) { mutableIntStateOf(favorite.walkMinutes) }
    var groupId by remember(favorite.id) { mutableStateOf(favorite.groupId) }
    var alert by remember(favorite.id) { mutableStateOf(favorite.lastTrainAlert) }
    var routeFilter by remember(favorite.id) { mutableStateOf(favorite.routeFilter) }
    var note by remember(favorite.id) { mutableStateOf(favorite.note) }

    SmoothBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("즐겨찾기 편집", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(20) },
                label = { Text("별칭") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("출발지에서 걷는 시간", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilledTonalIconButton(onClick = { walk = (walk - 1).coerceAtLeast(0) }) { Icon(Icons.Filled.Remove, "1분 줄이기") }
                    Text("${walk}분", style = MaterialTheme.typography.titleMedium)
                    FilledTonalIconButton(onClick = { walk = (walk + 1).coerceAtMost(60) }) { Icon(Icons.Filled.Add, "1분 늘리기") }
                }
                Text("나갈 시간과 막차 알림 계산에 쓰여요", style = MaterialTheme.typography.bodySmall)
            }
            if (favorite.type == FavoriteType.BUS_STOP) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.replace("\n", " ").take(BusFavorites.MAX_NOTE) },
                    label = { Text("방면 대신 보일 글") },
                    placeholder = { Text("예: 학교 가는 길") },
                    supportingText = { Text("비우면 'OO 방면'으로 보여요. 같은 버스를 여러 곳에 저장했을 때 구분하기 좋아요.") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                RoutePicker(favorite.placeKey, routeFilter) { routeFilter = it }
            }
            if (groups.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("그룹", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = groupId == null, onClick = { groupId = null }, label = { Text("없음") })
                        groups.forEach { g ->
                            FilterChip(selected = groupId == g.id, onClick = { groupId = g.id }, label = { Text(g.name) })
                        }
                    }
                }
            }
            if (favorite.type == FavoriteType.SUBWAY) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("막차 알림", style = MaterialTheme.typography.titleSmall)
                        Text("막차 전에 알려 줘요 (도보 시간 반영)", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = alert, onCheckedChange = { alert = it })
                }
            }
            Text("순서는 즐겨찾기 화면의 '편집'에서 카드 옆 화살표로 바꿔요.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { onDelete(favorite) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = TransitColors.UrgentInk)
                    Text(" 삭제", color = TransitColors.UrgentInk)
                }
                Button(
                    onClick = {
                        onSave(
                            favorite.copy(
                                title = title.ifBlank { favorite.title },
                                walkMinutes = walk,
                                groupId = groupId,
                                lastTrainAlert = alert,
                                routeFilter = routeFilter.trim(),
                                note = note.trim(),
                            ),
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("저장", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/**
 * 이 정류장에 오는 버스를 눌러서 고른다. 누른 순서가 보이는 순서 (위젯에서 정류장을 버스마다 나눠 볼 때도).
 * 안 고르면 전부. 정류장 노선 정보가 앱에 없으면 예전처럼 번호를 쉼표로 적는다.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RoutePicker(stopId: String, filter: String, onChange: (String) -> Unit) {
    val app = androidx.compose.ui.platform.LocalContext.current.transitApp
    var routes by remember(stopId) { mutableStateOf<List<com.daejeontransit.app.data.bus.BusRoute>?>(null) }
    androidx.compose.runtime.LaunchedEffect(stopId) {
        routes = app.busNetwork.stop(stopId)?.routes.orEmpty().mapNotNull { app.busNetwork.route(it) }.sortedBy { it.displayName.length * 1000 + (it.no.filter(Char::isDigit).take(4).toIntOrNull() ?: 0) }
    }
    val list = routes
    if (list == null) return
    if (list.isEmpty()) {
        OutlinedTextField(
            value = filter,
            onValueChange = { onChange(it.take(60)) },
            label = { Text("보여 줄 노선 (쉼표로 구분, 비우면 전체)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    // 예전에 번호로 저장한 것도 노선ID로 맞춘다
    val chosen = com.daejeontransit.app.data.bus.parseRouteFilter(filter).map { k -> list.firstOrNull { it.id == k || it.no == k }?.id ?: k }.distinct()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("보여 줄 버스", style = MaterialTheme.typography.titleSmall)
        Text(
            if (chosen.isEmpty()) "안 고르면 이 정류장 버스를 모두, 먼저 오는 순서로 보여 줘요."
            else "누른 순서대로 보여 줘요. 위젯에서 정류장을 버스마다 나눠 볼 때도 이 순서예요.",
            style = MaterialTheme.typography.bodySmall,
        )
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            list.forEach { r ->
                val order = chosen.indexOf(r.id)
                FilterChip(
                    selected = order >= 0,
                    onClick = { onChange((if (order >= 0) chosen - r.id else chosen + r.id).joinToString(",")) },
                    label = { Text(if (order >= 0) "${order + 1}  ${r.displayName}" else r.displayName) },
                )
            }
        }
        if (chosen.isNotEmpty()) TextButton(onClick = { onChange("") }) { Text("모두 보기로 되돌리기") }
    }
}
