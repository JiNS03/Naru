package com.daejeontransit.app.ui.screens

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daejeontransit.app.ui.theme.TransitColors
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/*
 * 처음 소개(OnboardingScreen)와 위젯 사용법(WidgetGuideScreen)이 함께 쓰는 틀.
 * 넘기는 느낌, 쪽 표시, 글자 크기를 한 곳에서 맞춘다.
 */

/** [accents] 의 개수가 장 수. 장마다 그 색이 위에서 은은하게 번진다. */
@Composable
internal fun TutorialPager(
    title: String,
    accents: List<Color>,
    skipLabel: String,
    lastLabel: String,
    onSkip: () -> Unit,
    onFinish: () -> Unit,
    content: @Composable (index: Int, active: Boolean) -> Unit,
) {
    val pages = accents.size
    val pager = rememberPagerState { pages }
    val scope = rememberCoroutineScope()
    val page = pager.currentPage
    val accent by animateColorAsState(accents[page], animationSpec = tween(600), label = "accent")

    Box(
        Modifier.fillMaxSize()
            .background(TransitColors.Background)
            .background(Brush.verticalGradient(0f to accent.copy(alpha = 0.22f), 0.55f to Color.Transparent)),
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // 높이를 고정해 마지막 장에서 건너뛰기가 사라져도 제목이 움직이지 않게
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.Black, color = TransitColors.Ink, modifier = Modifier.padding(start = 8.dp).weight(1f))
                if (page < pages - 1) TextButton(onClick = onSkip) { Text(skipLabel, color = TransitColors.SubInk) }
            }
            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { i ->
                // 넘길 때 살짝 겹치며 흐려지는 효과
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val offset = ((pager.currentPage - i) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                        alpha = 1f - offset * 0.6f
                        val s = 1f - offset * 0.08f
                        scaleX = s; scaleY = s
                    },
                ) { content(i, page == i) }
            }
            // 아래: 쪽 표시 + 다음/마침
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(pages) { i ->
                        val w by animateDpAsState(if (i == page) 22.dp else 7.dp, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "dot")
                        Box(
                            Modifier.height(7.dp).width(w.coerceAtLeast(0.dp)).clip(CircleShape)
                                .background(if (i == page) accent else TransitColors.Track),
                        )
                    }
                }
                val last = page == pages - 1
                Button(
                    onClick = { if (last) onFinish() else scope.launch { pager.animateScrollToPage(page + 1) } },
                    colors = ButtonDefaults.buttonColors(containerColor = TransitColors.Primary, contentColor = TransitColors.OnPrimary),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.heightIn(min = 52.dp),
                ) { Text(if (last) lastLabel else "다음", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 12.dp)) }
            }
        }
    }
}

/** 한 장: 위는 움직이는 그림, 아래는 제목과 설명. 화면이 낮으면 그림을 줄여 글과 겹치지 않게 한다. */
@Composable
internal fun TutorialPage(title: String, body: String, art: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Box(Modifier.shrinkToFit()) { art() }
        }
        Text(
            title,
            fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black,
            color = TransitColors.Ink, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            body,
            fontSize = 16.sp, lineHeight = 24.sp, color = TransitColors.SubInk, textAlign = TextAlign.Center,
            // 마지막 줄에 한 낱말만 남지 않게 줄 길이를 고르게 나눈다
            style = TextStyle(lineBreak = LineBreak.Heading),
            modifier = Modifier.padding(bottom = 24.dp),
        )
    }
}

/** 자리보다 크면 비율을 지켜 줄인다 (작은 화면·큰 글씨). */
private fun Modifier.shrinkToFit() = layout { measurable, c ->
    val p = measurable.measure(Constraints())
    val s = minOf(1f, c.maxWidth.toFloat() / p.width.coerceAtLeast(1), c.maxHeight.toFloat() / p.height.coerceAtLeast(1))
    val w = (p.width * s).toInt()
    val h = (p.height * s).toInt()
    layout(w, h) {
        p.placeWithLayer((w - p.width) / 2, (h - p.height) / 2) { scaleX = s; scaleY = s }
    }
}

/**
 * 0→1 을 [millis] 동안 되풀이하는 시간. 그림은 0 과 1 에서 같은 모습이어야 이음매가 안 보인다.
 * 보이는 장([active])일 때만 흐르고, 다시 돌아오면 멈춘 곳에서 이어 간다.
 * 휴대폰에서 애니메이션을 끄면 [still] 시점의 그림으로 멈춰 있다.
 */
@Composable
internal fun rememberLoop(active: Boolean, millis: Int, still: Float): State<Float> {
    val context = LocalContext.current
    val motionOff = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val t = remember { Animatable(if (motionOff) still else 0f) }
    LaunchedEffect(active, motionOff) {
        while (active && !motionOff) {
            t.animateTo(1f, tween((millis * (1f - t.value)).toInt().coerceAtLeast(1), easing = LinearEasing))
            t.snapTo(0f)
        }
    }
    return t.asState()
}

/** [t] 가 [from]~[to] 를 지나는 동안 0→1 로 부드럽게 (양 끝에서 속도 0) */
internal fun ramp(t: Float, from: Float, to: Float): Float {
    val x = ((t - from) / (to - from)).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/** [inFrom]~[inTo] 에 나타나 [outFrom]~[outTo] 에 사라진다 */
internal fun during(t: Float, inFrom: Float, inTo: Float, outFrom: Float, outTo: Float): Float =
    ramp(t, inFrom, inTo) * (1f - ramp(t, outFrom, outTo))
