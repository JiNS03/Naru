package com.daejeontransit.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daejeontransit.app.ui.theme.TransitColors
import kotlin.math.roundToInt

data class TabItem(val route: String, val label: String, val icon: ImageVector)

/**
 * 하단 탭. 탭을 꾹 누르면 순서 편집 모드가 되어 탭들이 살짝 흔들리고, 손을 떼지 않고 그대로 끌어서 좌우로 옮길 수 있다.
 * 위에 뜨는 "완료"를 누르면 [onReorder] 로 새 순서를 알린다.
 */
@Composable
fun ReorderableTabBar(
    tabs: List<TabItem>,
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var editing by remember { mutableStateOf(false) }
    // 편집 중에는 화면에 보이는 순서를 따로 들고 있다가 "완료" 때 저장한다.
    val order = remember { mutableStateListOf<TabItem>() }
    LaunchedEffect(tabs, editing) { if (!editing) { order.clear(); order.addAll(tabs) } }
    var dragIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var barWidth by remember { mutableIntStateOf(1) }
    val currentOnReorder by rememberUpdatedState(onReorder)

    // 편집 모드에서 탭들이 흔들리는 효과
    val wiggle by rememberInfiniteTransition(label = "wiggle").animateFloat(
        initialValue = -2.5f,
        targetValue = 2.5f,
        animationSpec = infiniteRepeatable(tween(110, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "wiggle",
    )

    Column(Modifier.fillMaxWidth().background(TransitColors.Surface).navigationBarsPadding()) {
        AnimatedVisibility(visible = editing) {
            Row(
                Modifier.fillMaxWidth().background(TransitColors.PrimarySoft).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("탭을 끌어서 순서를 바꿔요", color = TransitColors.Primary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    editing = false
                    currentOnReorder(order.map { it.route })
                }) { Text("완료", fontWeight = FontWeight.Bold) }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(72.dp)
                .onSizeChanged { barWidth = it.width.coerceAtLeast(1) }
                .pointerInput(Unit) {
                    val cell = { barWidth.toFloat() / order.size.coerceAtLeast(1) }
                    fun start(x: Float) {
                        dragIndex = (x / cell()).toInt().coerceIn(0, order.lastIndex)
                        dragOffset = 0f
                    }
                    fun moveBy(amount: Float) {
                        if (dragIndex < 0) return
                        dragOffset += amount
                        val shift = (dragOffset / cell()).roundToInt()
                        val target = (dragIndex + shift).coerceIn(0, order.lastIndex)
                        if (target != dragIndex) {
                            // 옆 칸을 넘으면 자리를 바꾸고, 손가락 위치는 유지되게 오프셋을 보정한다.
                            order.add(target, order.removeAt(dragIndex))
                            dragOffset -= (target - dragIndex) * cell()
                            dragIndex = target
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                    fun end() { dragIndex = -1; dragOffset = 0f }
                    // 한 제스처 안에서 처리해야 꾹 누른 뒤 손을 떼지 않고 바로 끌 수 있다
                    // (편집 상태가 바뀌어도 제스처가 끊기지 않게 키를 Unit 으로 둔다).
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val pointer = if (!editing) {
                            val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            editing = true
                            start(press.position.x)
                            press.id
                        } else {
                            var started = false
                            val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                                change.consume()
                                start(down.position.x)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                moveBy(over)
                                started = true
                            }
                            if (slop == null || !started) return@awaitEachGesture
                            slop.id
                        }
                        drag(pointer) { change ->
                            moveBy(change.positionChange().x)
                            change.consume()
                        }
                        end()
                    }
                },
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            order.forEachIndexed { i, tab ->
                val selected = tab.route == selectedRoute
                val dragging = i == dragIndex
                Column(
                    Modifier
                        .weight(1f)
                        .graphicsLayer {
                            if (dragging) {
                                translationX = dragOffset
                                scaleX = 1.15f
                                scaleY = 1.15f
                            } else if (editing) {
                                rotationZ = if (i % 2 == 0) wiggle else -wiggle
                            }
                        }
                        .clickable(
                            role = Role.Tab,
                            onClick = { if (!editing) onSelect(tab.route) },
                        )
                        .semantics {
                            this.selected = selected
                            contentDescription = tab.label
                            onLongClick(label = "탭 순서 바꾸기") { editing = true; true }
                        }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        Modifier.clip(RoundedCornerShape(16.dp))
                            .background(if (selected && !editing) TransitColors.PrimarySoft else TransitColors.Surface)
                            .padding(horizontal = 18.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            tab.icon,
                            contentDescription = null,
                            tint = if (selected) TransitColors.Primary else TransitColors.SubInk,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Text(
                        tab.label,
                        maxLines = 1,
                        softWrap = false,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) TransitColors.Primary else TransitColors.SubInk,
                    )
                }
            }
        }
    }
}
