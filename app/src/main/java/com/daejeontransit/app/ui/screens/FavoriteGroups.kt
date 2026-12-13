package com.daejeontransit.app.ui.screens

import com.daejeontransit.app.ui.components.SmoothBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daejeontransit.app.data.fav.FavGroup
import com.daejeontransit.app.data.fav.Favorite
import com.daejeontransit.app.ui.theme.TransitColors

/**
 * 즐겨찾기 화면 위의 그룹 칩 줄. 편집 모드 없이 여기서 바로 고르고, 만들고, 길게 눌러 이름 바꾸기·삭제를 한다.
 * [selected] 가 [allId] 면 전체.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GroupChipsRow(
    groups: List<FavGroup>,
    counts: Map<Long?, Int>,
    total: Int,
    selected: Long,
    allId: Long,
    onSelect: (Long) -> Unit,
    onLongPress: (FavGroup) -> Unit,
    onAdd: () -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(end = 4.dp)) {
        item { GroupChip("전체", total, selected == allId, onClick = { onSelect(allId) }) }
        items(groups, key = { it.id }) { g ->
            GroupChip(
                g.name, counts[g.id] ?: 0, selected == g.id,
                onClick = { onSelect(g.id) },
                onLongClick = { onLongPress(g) },
            )
        }
        item {
            Row(
                Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp))
                    .border(1.dp, TransitColors.Divider, RoundedCornerShape(20.dp))
                    .clickable(onClickLabel = "그룹 만들기", onClick = onAdd)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = TransitColors.SubInk, modifier = Modifier.size(18.dp))
                Text(if (groups.isEmpty()) "그룹 만들기" else "그룹", fontSize = 14.sp, color = TransitColors.SubInk)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupChip(label: String, count: Int, on: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.heightIn(min = 40.dp).clip(shape)
            .background(if (on) TransitColors.Ink else TransitColors.Surface)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = onLongClick?.let { "이름 바꾸기 또는 삭제" })
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on) TransitColors.Surface else TransitColors.Ink)
        Text("$count", fontSize = 13.sp, color = if (on) TransitColors.Faint else TransitColors.SubInk)
    }
}

/** 그룹 이름 입력. 새로 만들 때와 이름 바꿀 때 같이 쓴다. */
@Composable
fun GroupNameDialog(title: String, initial: String = "", onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(12) },
                label = { Text("이름 (예: 출근, 학교)") },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name.trim()) }) { Text("저장") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/** 그룹 칩을 길게 눌렀을 때. 그룹을 지워도 즐겨찾기는 지우지 않고 "전체"에 남는다. */
@Composable
fun GroupActionDialog(group: FavGroup, count: Int, onRename: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(group.name) },
        text = {
            Text(
                if (count > 0) "그룹을 지워도 즐겨찾기 ${count}개는 지워지지 않고 전체에 남아요." else "비어 있는 그룹이에요.",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = { TextButton(onClick = onRename) { Text("이름 바꾸기") } },
        dismissButton = { TextButton(onClick = onDelete) { Text("그룹 삭제", color = TransitColors.Urgent) } },
    )
}

/** 즐겨찾기 카드를 길게 눌렀을 때 뜨는 빠른 메뉴: 그룹 옮기기, 새 그룹, 자세히 편집. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoriteQuickSheet(
    favorite: Favorite,
    groups: List<FavGroup>,
    onPickGroup: (Long?) -> Unit,
    onNewGroup: () -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
    /** 지하철 즐겨찾기만: 막차 알림 켜고 끄기 */
    onToggleAlert: ((Boolean) -> Unit)? = null,
) {
    SmoothBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 24.dp)) {
            Text(
                favorite.title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
            if (onToggleAlert != null) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(12.dp))
                        .clickable { onToggleAlert(!favorite.lastTrainAlert) }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = if (favorite.lastTrainAlert) TransitColors.Primary else TransitColors.SubInk)
                    Column(Modifier.weight(1f)) {
                        Text("막차 알림", fontSize = 16.sp, color = TransitColors.Ink)
                        Text(
                            if (favorite.lastTrainAlert) "막차 전에 알려 드려요 (시간은 설정 탭에서)" else "꺼져 있어요",
                            fontSize = 13.sp, color = TransitColors.SubInk,
                        )
                    }
                    Switch(checked = favorite.lastTrainAlert, onCheckedChange = { onToggleAlert(it) })
                }
            }
            Text(
                "그룹 고르기",
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TransitColors.SubInk,
                modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
            )
            SheetRow(Icons.Outlined.Folder, "그룹 없음", checked = favorite.groupId == null) { onPickGroup(null) }
            groups.forEach { g ->
                SheetRow(Icons.Outlined.Folder, g.name, checked = favorite.groupId == g.id) { onPickGroup(g.id) }
            }
            SheetRow(Icons.Filled.Add, "새 그룹 만들어 넣기", checked = false, onClick = onNewGroup)
            Text(
                "그 밖에",
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TransitColors.SubInk,
                modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
            )
            SheetRow(Icons.Filled.Edit, "이름·도보 시간·알림 편집", checked = false, onClick = onEdit)
        }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, label: String, checked: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp))
            .background(if (checked) TransitColors.PrimarySoft else TransitColors.Surface)
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (checked) TransitColors.Primary else TransitColors.SubInk)
        Text(label, fontSize = 16.sp, modifier = Modifier.weight(1f), color = TransitColors.Ink)
        if (checked) Icon(Icons.Filled.Check, contentDescription = "선택됨", tint = TransitColors.Primary)
    }
}
