package com.daejeontransit.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daejeontransit.app.ui.theme.TransitColors

/**
 * 1호선 역 고르기. 긴 드롭다운 대신 노선도처럼 위(반석)에서 아래(판암)로 역을 잇고, 이름으로 거를 수 있다.
 * 집 아이콘을 누르면 그 역을 지하철 탭의 기본 역으로 정한다 (다시 누르면 해제).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationPickerSheet(
    stations: List<String>,
    current: String?,
    defaultStation: String?,
    favoriteStations: Set<String>,
    onPick: (String) -> Unit,
    onSetDefault: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val q = query.replace(" ", "").removeSuffix("역")
    val shown = if (q.isEmpty()) stations else stations.filter { it.replace(" ", "").contains(q) }
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) {
        val i = stations.indexOf(current)
        if (i > 2) listState.scrollToItem(i - 2)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = TransitColors.Surface,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text("역 고르기", style = MaterialTheme.typography.titleLarge)
            Text(
                "집 아이콘을 누르면 지하철 탭이 그 역으로 열려요.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(10) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "검색어 지우기") }
                },
                placeholder = { Text("역 이름") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(top = 8.dp),
        ) {
            itemsIndexed(shown, key = { _, s -> s }) { i, s ->
                StationLineRow(
                    name = s,
                    first = q.isEmpty() && i == 0,
                    last = q.isEmpty() && i == shown.lastIndex,
                    connected = q.isEmpty(),
                    selected = s == current,
                    isDefault = s == defaultStation,
                    favorite = s in favoriteStations,
                    onClick = { onPick(s) },
                    onToggleDefault = { onSetDefault(if (s == defaultStation) null else s) },
                )
            }
            if (shown.isEmpty()) item {
                Text("맞는 역이 없어요.", color = TransitColors.SubInk, modifier = Modifier.padding(20.dp))
            }
        }
    }
}

@Composable
private fun StationLineRow(
    name: String,
    first: Boolean,
    last: Boolean,
    connected: Boolean,
    selected: Boolean,
    isDefault: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
    onToggleDefault: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(56.dp)
            .background(if (selected) TransitColors.Line1Soft else Color.Transparent)
            .clickable(onClickLabel = "${name}역 고르기", onClick = onClick)
            .padding(start = 28.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 노선도: 세로 초록 선 위에 역 점
        Box(Modifier.width(24.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            if (connected) {
                Column(Modifier.fillMaxHeight()) {
                    Box(Modifier.width(4.dp).weight(1f).background(if (first) Color.Transparent else TransitColors.Line1))
                    Box(Modifier.width(4.dp).weight(1f).background(if (last) Color.Transparent else TransitColors.Line1))
                }
            }
            Box(
                Modifier.size(if (selected) 18.dp else 14.dp).clip(CircleShape)
                    .background(if (selected) TransitColors.Line1 else TransitColors.Surface)
                    .border(3.dp, TransitColors.Line1, CircleShape),
            )
        }
        Text(
            "${name}역",
            fontSize = 17.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) TransitColors.Line1 else TransitColors.Ink,
            modifier = Modifier.padding(start = 14.dp).weight(1f),
        )
        when {
            first -> EndLabel("반석 종점")
            last -> EndLabel("판암 종점")
        }
        if (favorite) Icon(Icons.Filled.Star, contentDescription = "즐겨찾기한 역", tint = TransitColors.Star, modifier = Modifier.padding(horizontal = 4.dp).size(18.dp))
        IconButton(onClick = onToggleDefault) {
            Icon(
                if (isDefault) Icons.Filled.Home else Icons.Outlined.Home,
                contentDescription = if (isDefault) "${name}역 기본 역 해제" else "${name}역을 기본 역으로",
                tint = if (isDefault) TransitColors.Primary else TransitColors.Faint,
            )
        }
    }
}

@Composable
private fun EndLabel(text: String) {
    Text(text, fontSize = 12.sp, color = TransitColors.SubInk, modifier = Modifier.padding(horizontal = 4.dp))
}
