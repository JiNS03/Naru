package com.daejeontransit.app.ui.components

import androidx.compose.material.icons.filled.Accessible
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daejeontransit.app.ui.theme.TransitColors
import kotlinx.coroutines.delay
import java.time.LocalDateTime

/** 매초 바뀌는 현재 시각. 화면의 "N분 후"가 버튼 없이 자동으로 갱신된다. */
@Composable
fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L - System.currentTimeMillis() % 1000L)
            now = LocalDateTime.now()
        }
    }
    return now
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TransitCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    /** 길게 누르기 (즐겨찾기 카드의 빠른 메뉴 등) */
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val base = modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(20.dp))
        .background(TransitColors.Surface)
    Column(
        modifier = when {
            onLongClick != null -> base.combinedClickable(onClick = onClick ?: {}, onLongClick = onLongClick, onLongClickLabel = onLongClickLabel)
            onClick != null -> base.clickable(onClick = onClick)
            else -> base
        }
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

enum class BadgeKind { LINE1, STOP, ROUTE }

@Composable
fun KindBadge(kind: BadgeKind) {
    val (text, bg, fg) = when (kind) {
        BadgeKind.LINE1 -> Triple("1호선", TransitColors.Line1Soft, TransitColors.Line1)
        BadgeKind.STOP -> Triple("정류장", TransitColors.PrimarySoft, TransitColors.Primary)
        BadgeKind.ROUTE -> Triple("노선", TransitColors.PrimarySoft, TransitColors.Primary)
    }
    Text(
        text,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp),
        color = fg,
        style = MaterialTheme.typography.labelMedium,
    )
}

/**
 * 저상버스 표시 ("♿ 저상"). 대전시 차량등록정보에서 저상으로 등록된 차량에만 붙인다.
 * 화면 읽기는 줄 전체 설명에 "저상버스"를 넣으므로 여기서는 따로 읽지 않는다.
 */
@Composable
fun LowFloorBadge(modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(6.dp)).background(TransitColors.PrimarySoft).padding(start = 4.dp, end = 6.dp, top = 1.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Accessible, contentDescription = null, tint = TransitColors.Primary, modifier = Modifier.size(14.dp))
        Text("저상", color = TransitColors.Primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * 지하철 방향 표시 ("→ 반석행"). 바로 앞의 초록 '1호선' 배지와 헷갈리지 않게
 * 채우지 않은 둥근 테두리 + 화살표 + 본문 색 글자로, 모양·색·채움을 모두 다르게 한다.
 */
@Composable
fun DirectionChip(text: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier.clip(shape).border(1.5.dp, TransitColors.Faint, shape).padding(start = 7.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = TransitColors.SubInk,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text,
            color = TransitColors.Ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(start = 3.dp),
        )
    }
}

@Composable
fun Pill(text: String, background: Color, foreground: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.clip(RoundedCornerShape(8.dp)).background(background).padding(horizontal = 8.dp, vertical = 4.dp),
        color = foreground,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
fun StarButton(
    starred: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    /** 별표가 꺼졌을 때 색. 색 띠 위에 놓을 때는 대비가 나는 색을 넘긴다. */
    offTint: Color = TransitColors.Faint,
) {
    IconButton(onClick = onToggle, modifier = modifier) {
        Icon(
            if (starred) Icons.Filled.Star else Icons.Outlined.StarOutline,
            contentDescription = if (starred) "즐겨찾기 해제" else "즐겨찾기 추가",
            tint = if (starred) TransitColors.Star else offTint,
        )
    }
}

/** 왼쪽에 제목·설명, 오른쪽에 큰 숫자. 즐겨찾기 카드의 한 줄. */
@Composable
fun ArrivalRow(
    title: String,
    subtitle: String?,
    big: String,
    small: String?,
    urgent: Boolean,
    titleColor: Color = TransitColors.Ink,
    /** 화면 읽기 프로그램이 읽을 한 문장. 없으면 보이는 글자를 이어 붙인다. */
    spoken: String? = null,
    /** 저상버스면 제목 옆에 ♿ 저상 */
    lowFloor: Boolean = false,
) {
    val description = spoken ?: listOfNotNull(title, subtitle, big, small).joinToString(", ")
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // 제목이 길면 '…'으로 줄이고 저상 표시는 항상 보이게 (예전에는 긴 방면 이름에 밀려 잘렸다)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    color = titleColor,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (lowFloor) LowFloorBadge()
            }
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                big,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = if (urgent) TransitColors.Urgent else TransitColors.Ink,
            )
            if (small != null) Text(small, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun ThinDivider() = HorizontalDivider(color = TransitColors.Divider, thickness = 1.dp)

/** 분할 버튼. 그룹(집/학원/전체) 고를 때 쓴다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).background(TransitColors.Track).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Surface(
                onClick = { onSelect(value) },
                shape = RoundedCornerShape(9.dp),
                color = if (on) TransitColors.Surface else Color.Transparent,
                shadowElevation = if (on) 1.dp else 0.dp,
            ) {
                Text(
                    label,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) TransitColors.Ink else TransitColors.SubInk,
                )
            }
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier.padding(top = 12.dp, bottom = 4.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TransitColors.SubInk)
}

@Composable
fun NoticeBox(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TransitColors.UrgentSoft).padding(12.dp),
    ) { Text(text, fontSize = 13.sp, color = TransitColors.UrgentInk) }
}

fun minutesLabel(min: Int): String = when {
    min <= 0 -> "곧 도착"
    else -> "${min}분"
}

fun leaveLabel(leaveIn: Int, clock: String): String = when {
    leaveIn <= 0 -> "지금 출발하세요"
    leaveIn == 1 -> "1분 뒤 출발"
    else -> "${leaveIn}분 뒤 출발 · $clock 열차"
}

@Composable
fun RowScope.Spacer1() = androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
