package com.daejeontransit.app.ui.screens

import androidx.compose.runtime.LaunchedEffect
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.data.bus.DepartureLearning
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daejeontransit.app.data.bus.BusNetworkMath
import com.daejeontransit.app.data.bus.BusRoute
import com.daejeontransit.app.data.subway.DayType
import com.daejeontransit.app.ui.components.NoticeBox
import com.daejeontransit.app.ui.components.Segmented
import com.daejeontransit.app.ui.theme.TransitColors

/**
 * 노선 운행 시간표. 대전시 시내버스 운행시간표(bus_timetable.json)가 있는 노선은 회차별 공식 출발 시각을,
 * 없는 노선은 첫차·막차 사이를 배차 간격으로 계산한 예상을 보여 주고 화면에 어느 쪽인지 적는다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusTimetableSheet(route: BusRoute, today: DayType, nowMinute: Int, onDismiss: () -> Unit) {
    var day by remember { mutableStateOf(today) }
    val app = androidx.compose.ui.platform.LocalContext.current.transitApp
    var learned by remember { mutableStateOf(emptyList<Int>()) }
    LaunchedEffect(route.id, day) { learned = app.departures.minutes(route.id, day.key) }
    val schedule = route.schedule[day.key] ?: route.schedule["weekday"]

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = TransitColors.Surface,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("${route.displayName}번 운행 시간표", style = MaterialTheme.typography.titleLarge)
            Segmented(
                DayType.entries.map { it to if (it == DayType.HOLIDAY) "일·공휴일" else it.label },
                day,
                onSelect = { day = it },
            )
            if (schedule == null) {
                Text("이 노선의 운행 시간 정보가 없어요.", color = TransitColors.SubInk)
                return@Column
            }
            if (route.schedule[day.key] == null) NoticeBox("${day.label} 정보가 없어 평일 기준으로 보여 줘요.")
            val kind = listOfNotNull(route.category, route.vehicleNote).joinToString(" · ")
            if (kind.isNotEmpty()) Text(kind, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            val official = schedule.departures.isNotEmpty()
            Text(
                if (official) {
                    "대전시 시내버스 운행시간표" + (route.timetableDate?.let { "(${it} 시행)" } ?: "") +
                        " 기준 출발 시각이에요. 평균 ${schedule.interval}분 간격 · 실제 출발은 교통 상황에 따라 달라요."
                } else {
                    "배차 간격 약 ${schedule.interval}분 · 첫차·막차는 공식 시각, 사이 시각은 간격으로 계산한 예상이에요. 실제 출발은 교통 상황에 따라 달라요."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TransitColors.SubInk,
            )
            TimesBlock(
                title = "${route.start ?: "기점"} 출발",
                base = BusNetworkMath.originTimes(schedule),
                official = official,
                interval = schedule.interval,
                nowMinute = nowMinute.takeIf { day == today },
                learned = learned, // 차고지 출발 기록은 기점 쪽에만 해당
            )
            val turn = BusNetworkMath.turnTimes(schedule)
            if (turn.isNotEmpty()) {
                TimesBlock(
                    title = "${route.turn ?: "회차지"} 출발",
                    base = turn,
                    official = schedule.turnDepartures.isNotEmpty(),
                    interval = schedule.interval,
                    nowMinute = nowMinute.takeIf { day == today },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimesBlock(title: String, base: List<Int>, official: Boolean, interval: Int, nowMinute: Int?, learned: List<Int> = emptyList()) {
    if (base.isEmpty()) return
    val first = BusNetworkMath.minuteToClock(base.first())
    val last = BusNetworkMath.minuteToClock(base.last())
    // 이 휴대폰에 기록된 실제 출발이 있으면 그 회차를 고친다 (첫차·막차는 공식 값 그대로).
    val raw = DepartureLearning.adjust(base, learned, interval)
    val adjusted = raw.mapIndexed { i, p ->
        when (i) {
            0 -> base.first() to false
            raw.lastIndex -> base.last() to false
            else -> p
        }
    }
    val times = adjusted.map { it.first }
    val recorded = adjusted.filter { it.second }.map { it.first }.toSet()
    // 새벽(자정 넘는 막차 시간대)은 전날 운행으로 본다.
    val now = nowMinute?.let { n -> if (times.isNotEmpty() && n < times.first() && n + 24 * 60 <= times.last()) n + 24 * 60 else n }
    val next = now?.let { n -> times.firstOrNull { it >= n } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("첫차 $first · 막차 $last", fontSize = 13.sp, color = TransitColors.SubInk)
        }
        if (now != null) {
            Text(
                next?.let { (if (official) "다음 출발 " else "다음 출발 예상 ") + "${BusNetworkMath.minuteToClock(it)} (" + (if (it - now <= 0) "곧 출발" else "${it - now}분 후") + ")" } ?: "오늘 운행이 끝났어요",
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = if (next != null) TransitColors.Primary else TransitColors.UrgentInk,
            )
        }
        // 오늘이면 지난 시각은 접어 두고 다음 출발부터 보여 준다 (첫차는 늘 보인다).
        var showPast by remember { mutableStateOf(false) }
        val pastCount = if (now == null) 0 else times.drop(1).count { it < now }
        if (recorded.isNotEmpty()) {
            Text(
                "초록색 시각 ${recorded.size}개는 이 휴대폰에서 기록한 실제 출발(최근 4주)이에요.",
                fontSize = 12.sp, color = TransitColors.Line1,
            )
        }
        if (pastCount > 0) {
            TextButton(onClick = { showPast = !showPast }) {
                Text(if (showPast) "지난 시각 접기" else "지난 시각 ${pastCount}개 보기")
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            times.forEachIndexed { i, t ->
                if (!showPast && now != null && i != 0 && t < now) return@forEachIndexed
                val ends = i == 0 || i == times.lastIndex
                val past = now != null && t < now
                val isNext = t == next
                val rec = t in recorded
                val label = BusNetworkMath.minuteToClock(t)
                Text(
                    label,
                    modifier = Modifier.width(64.dp).heightIn(min = 32.dp).clip(RoundedCornerShape(8.dp))
                        .background(
                            when {
                                isNext -> TransitColors.Primary
                                ends -> TransitColors.PrimarySoft
                                else -> TransitColors.Background
                            },
                        )
                        .padding(vertical = 6.dp)
                        .semantics {
                            contentDescription = label + when {
                                i == 0 -> " 첫차"
                                i == times.lastIndex -> " 막차"
                                rec -> " 실제 기록"
                                official -> ""
                                else -> " 예상"
                            } + if (isNext) ", 다음 출발" else ""
                        },
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    fontSize = 14.sp,
                    fontWeight = if (ends || isNext || rec) FontWeight.Bold else FontWeight.Normal,
                    color = when {
                        isNext -> TransitColors.OnPrimary
                        past -> TransitColors.Faint
                        rec -> TransitColors.Line1
                        else -> TransitColors.Ink
                    },
                )
            }
        }
    }
}
