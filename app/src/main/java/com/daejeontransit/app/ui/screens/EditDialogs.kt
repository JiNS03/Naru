package com.daejeontransit.app.ui.screens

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

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = TransitColors.Surface) {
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
                    value = routeFilter,
                    onValueChange = { routeFilter = it.take(60) },
                    label = { Text("보여 줄 노선 (쉼표로 구분, 비우면 전체)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("순서", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = { onMove(-1) }) { Icon(Icons.Filled.KeyboardArrowUp, "위로") }
                IconButton(onClick = { onMove(1) }) { Icon(Icons.Filled.KeyboardArrowDown, "아래로") }
            }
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
                            ),
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("저장", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** 그룹 이름과 활성 시간대(30분 단위)를 정한다. */
@Composable
fun GroupManagerDialog(
    groups: List<FavGroup>,
    onAdd: (String, LocalTime, LocalTime) -> Unit,
    onRemove: (FavGroup) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var start by remember { mutableIntStateOf(7 * 60) }
    var end by remember { mutableIntStateOf(10 * 60) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
        title = { Text("그룹 관리") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                groups.forEach { g ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(g.name, style = MaterialTheme.typography.titleSmall)
                            Text("${fmt(g.startMinute)} – ${fmt(g.endMinute)}", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { onRemove(g) }) { Icon(Icons.Filled.Delete, "${g.name} 삭제") }
                    }
                }
                if (groups.isNotEmpty()) Text("새 그룹", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(value = name, onValueChange = { name = it.take(10) }, label = { Text("이름 (예: 집)") }, singleLine = true)
                TimeStepper("시작", start) { start = it }
                TimeStepper("끝", end) { end = it }
                Button(
                    enabled = name.isNotBlank() && start != end,
                    onClick = {
                        onAdd(name.trim(), LocalTime.of(start / 60, start % 60), LocalTime.of((end / 60) % 24, end % 60))
                        name = ""
                    },
                ) { Text("그룹 추가") }
            }
        },
    )
}

@Composable
private fun TimeStepper(label: String, minute: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, modifier = Modifier.weight(1f))
        IconButton(onClick = { onChange((minute - 30 + 1440) % 1440) }) { Icon(Icons.Filled.Remove, "$label 30분 앞당기기") }
        Text(fmt(minute), style = MaterialTheme.typography.titleSmall)
        IconButton(onClick = { onChange((minute + 30) % 1440) }) { Icon(Icons.Filled.Add, "$label 30분 늦추기") }
    }
}

private fun fmt(m: Int) = "%02d:%02d".format(m / 60, m % 60)
