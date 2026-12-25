package com.daejeontransit.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.theme.DarkTransitPalette
import com.daejeontransit.app.ui.theme.LightTransitPalette
import com.daejeontransit.app.ui.theme.TransitColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * 위젯 사용법 (6장). 처음 소개에 넣으면 아직 띄울 것도 없는 사람에게는 어려워서 따로 뺐다.
 * 첫 즐겨찾기를 만든 뒤 즐겨찾기 화면의 [WidgetGuideCard] 와, 설정 탭의 '위젯 사용법 보기'에서 연다.
 * 그림은 모두 처음과 끝이 같은 모습이라 끊기지 않고 되풀이된다. 숫자·이름은 예시다.
 */
@Composable
fun WidgetGuideScreen(onClose: () -> Unit) {
    val settings = LocalContext.current.transitApp.settings
    LaunchedEffect(Unit) { settings.setWidgetGuideSeen() }
    TutorialPager(
        title = "위젯 사용법",
        accents = listOf(
            TransitColors.Primary, TransitColors.Line1, TransitColors.Star,
            TransitColors.Primary, TransitColors.Line1, TransitColors.Urgent,
        ),
        skipLabel = "닫기",
        lastLabel = "다 봤어요",
        onSkip = onClose,
        onFinish = onClose,
    ) { i, active ->
        when (i) {
            0 -> TutorialPage(
                title = "위젯은\n두 가지예요",
                body = "'즐겨찾기' 위젯은 별표한 역과 정류장을, '경로' 위젯은 정해 둔 출발지에서 도착지까지 가는 버스를 보여 줘요.",
            ) { KindsArt(active) }
            1 -> TutorialPage(
                title = "홈 화면에\n놓아 보세요",
                body = "홈 화면 빈 곳을 꾹 누르고 '위젯'에서 나루를 찾아 끌어다 놓으면 돼요. 여러 개 놓아도 괜찮아요.",
            ) { PlaceArt(active) }
            2 -> TutorialPage(
                title = "꾹 누르면\n설정이 열려요",
                body = "놓아 둔 위젯을 꾹 누르고 '설정'(또는 연필 모양)을 누르세요. 위젯마다 띄울 즐겨찾기나 경로를 따로 고를 수 있어요.",
            ) { LongPressArt(active) }
            3 -> TutorialPage(
                title = "크기도 개수도\n마음대로",
                body = "꾹 눌렀다 떼면 나오는 테두리를 끌어 크기를 바꿔요. 내용은 알아서 맞춰지고, 한 화면에 몇 개 보일지도 설정에서 정해요.",
            ) { ResizeArt(active) }
            4 -> TutorialPage(
                title = "톡 누르면\n다음 화면",
                body = "다 못 보여 준 것은 위젯을 누르면 이어서 나와요. 버스 정보를 새로 받으려면 ↻, 앱을 열려면 맨 위 제목을 누르세요.",
            ) { TapArt(active) }
            else -> TutorialPage(
                title = "색도 배경도\n내 스타일로",
                body = "설정의 '모양'에서 위젯 색, 배경 투명도, 글자색을 바꿔요. 이 안내는 설정 탭에서 다시 볼 수 있어요.",
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LookArt(active)
                    AddWidgetButtons()
                }
            }
        }
    }
}

/** 즐겨찾기 화면에 한 번 나오는 안내 카드 */
@Composable
internal fun WidgetGuideCard(onOpen: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TransitColors.PrimarySoft)
            .clickable(onClickLabel = "위젯 사용법 보기", onClick = onOpen)
            .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Filled.Widgets, contentDescription = null, tint = TransitColors.Primary)
        Column(Modifier.weight(1f)) {
            Text("홈 화면에서 바로 볼까요?", style = MaterialTheme.typography.titleSmall, color = TransitColors.Ink)
            Text("위젯 놓는 법과 꾸미는 법을 알려 드려요", style = MaterialTheme.typography.bodySmall, color = TransitColors.SubInk)
        }
        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "위젯 안내 닫기", tint = TransitColors.SubInk) }
    }
}

// ---------------- 그림 조각 ----------------

private val STAGE_W = 300.dp
private val STAGE_H = 240.dp

/** 홈 화면처럼 보이는 바탕. 아래에 앱 아이콘 자리 네 개 */
@Composable
private fun HomeStage(content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier.size(STAGE_W, STAGE_H).clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(TransitColors.Header, TransitColors.Line1))),
    ) {
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            repeat(4) { Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.22f))) }
        }
        content()
    }
}

@Composable
private fun MockWidget(
    w: Dp, h: Dp,
    modifier: Modifier = Modifier,
    background: Color = TransitColors.Surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.size(w, h).clip(RoundedCornerShape(20.dp)).background(background).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

@Composable
private fun MockHeader(title: String, right: String = "↻", ink: Color = TransitColors.Ink, sub: Color = TransitColors.SubInk) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, modifier = Modifier.weight(1f))
        Text(right, fontSize = 12.sp, color = sub, maxLines = 1)
    }
}

@Composable
private fun MockRow(
    title: String, sub: String, big: String,
    modifier: Modifier = Modifier,
    bigColor: Color = TransitColors.Ink, ink: Color = TransitColors.Ink, subInk: Color = TransitColors.SubInk,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1)
            Text(sub, fontSize = 11.sp, lineHeight = 14.sp, color = subInk, maxLines = 1)
        }
        Text(big, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = bigColor, maxLines = 1)
    }
}

/** 손가락 자리. [press] 가 1 이면 눌린 모습 (작아지고 고리가 퍼진다). (x, y) 는 바탕 왼쪽 위에서 가운데까지 */
@Composable
private fun Finger(x: Dp, y: Dp, press: Float, visible: Float) {
    Box(Modifier.offset(x - 28.dp, y - 28.dp).size(56.dp).graphicsLayer { alpha = visible }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(56.dp).scale(0.5f + 0.5f * press).clip(CircleShape).background(Color(0xFF1B1E25).copy(alpha = 0.20f * press)))
        Box(
            Modifier.size(28.dp).scale(1f - 0.18f * press).clip(CircleShape)
                .background(Color(0xFF1B1E25).copy(alpha = 0.45f)).border(2.dp, Color.White, CircleShape),
        )
    }
}

/** 짧게 톡: [at] 에서 눌렸다가 바로 떨어진다 */
private fun tap(t: Float, at: Float): Float = during(t, at - 0.03f, at, at + 0.01f, at + 0.05f)

// ---------------- 장면 ----------------

/** 1장: 두 위젯이 번갈아 앞으로 나온다 */
@Composable
private fun KindsArt(active: Boolean) {
    val t by rememberLoop(active, millis = 5600, still = 0.2f)
    val b = during(t, 0.40f, 0.52f, 0.88f, 1f)
    HomeStage {
        MockWidget(256.dp, 90.dp, Modifier.align(Alignment.TopCenter).offset(y = 12.dp).emphasis(1f - b)) {
            MockHeader("즐겨찾기")
            MockRow("시청역 반석행", "1호선", "3분", Modifier.weight(1f), bigColor = TransitColors.Urgent)
        }
        MockWidget(256.dp, 90.dp, Modifier.align(Alignment.TopCenter).offset(y = 110.dp).emphasis(b)) {
            MockHeader("집 → 학교")
            MockRow("102 → 604", "시청 승차 · 약 35분", "7분", Modifier.weight(1f))
        }
    }
}

private fun Modifier.emphasis(f: Float) = graphicsLayer {
    val s = 0.90f + 0.10f * f
    scaleX = s; scaleY = s
    alpha = 0.55f + 0.45f * f
}

/** 2장: 빈 곳을 꾹 → '위젯' → 위젯이 놓인다 */
@Composable
private fun PlaceArt(active: Boolean) {
    val t by rememberLoop(active, millis = 6000, still = 0.75f)
    val move = ramp(t, 0.28f, 0.38f)
    val drop = ramp(t, 0.50f, 0.62f)
    HomeStage {
        val menu = during(t, 0.20f, 0.27f, 0.46f, 0.52f)
        Pill(
            Icons.Filled.Widgets, "위젯",
            Modifier.align(Alignment.TopCenter).offset(y = 142.dp).graphicsLayer { alpha = menu; translationY = (1f - menu) * 12.dp.toPx() },
        )
        MockWidget(
            230.dp, 130.dp,
            Modifier.align(Alignment.TopCenter).offset(y = 28.dp).graphicsLayer {
                alpha = drop * (1f - ramp(t, 0.92f, 1f))
                // 살짝 커졌다가 제자리에 앉는다
                val s = 0.7f + 0.3f * drop + 0.05f * sin(drop * PI).toFloat()
                scaleX = s; scaleY = s
            },
        ) {
            MockHeader("즐겨찾기")
            MockRow("시청역 반석행", "1호선", "3분", Modifier.weight(1f), bigColor = TransitColors.Urgent)
            MockRow("102", "시청", "7분", Modifier.weight(1f))
        }
        Finger(
            x = 150.dp, y = lerp(92.dp, 160.dp, move),
            press = during(t, 0.05f, 0.18f, 0.22f, 0.28f) + tap(t, 0.42f),
            visible = during(t, 0f, 0.05f, 0.46f, 0.52f),
        )
    }
}

@Composable
private fun Pill(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(TransitColors.Surface).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = TransitColors.Primary, modifier = Modifier.size(18.dp))
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TransitColors.Ink)
    }
}

/** 3장: 위젯을 꾹 → '설정' → 하나 더 고르면 위젯에 늘어난다 */
@Composable
private fun LongPressArt(active: Boolean) {
    val t by rememberLoop(active, millis = 7600, still = 0.66f)
    val hold = during(t, 0.05f, 0.16f, 0.20f, 0.25f)
    val menu = during(t, 0.17f, 0.23f, 0.38f, 0.43f)
    val sheet = during(t, 0.40f, 0.49f, 0.72f, 0.81f)
    val picked = during(t, 0.59f, 0.63f, 0.95f, 1f)
    // 손가락: 위젯 → '설정' → 목록 둘째 줄
    val a = ramp(t, 0.25f, 0.33f)
    val b = ramp(t, 0.44f, 0.55f)
    HomeStage {
        MockWidget(
            230.dp, 112.dp,
            Modifier.align(Alignment.TopCenter).offset(y = 62.dp).graphicsLayer { val s = 1f - 0.04f * hold; scaleX = s; scaleY = s },
        ) {
            MockHeader("즐겨찾기")
            MockRow("시청역 반석행", "1호선", "3분", Modifier.weight(1f), bigColor = TransitColors.Urgent)
            // 고른 만큼 자리가 생기며 나타난다
            if (picked > 0.01f) MockRow("102", "시청", "7분", Modifier.weight(picked).graphicsLayer { alpha = picked })
        }
        Pill(
            Icons.Filled.Settings, "설정",
            Modifier.align(Alignment.TopCenter).offset(y = 14.dp).graphicsLayer { alpha = menu; translationY = (1f - menu) * 12.dp.toPx() },
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(150.dp)
                .graphicsLayer { translationY = (1f - sheet) * size.height }
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(TransitColors.Background).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("보여 줄 즐겨찾기", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TransitColors.Ink)
            CheckRow("시청역 반석행", 1f)
            CheckRow("102 · 시청", picked)
        }
        Finger(
            x = lerp(lerp(150.dp, 150.dp, a), 262.dp, b),
            y = lerp(lerp(118.dp, 33.dp, a), 199.dp, b),
            press = hold + tap(t, 0.37f) + tap(t, 0.60f),
            visible = during(t, 0f, 0.05f, 0.68f, 0.73f),
        )
    }
}

@Composable
private fun CheckRow(label: String, on: Float) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TransitColors.Surface).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TransitColors.Ink, modifier = Modifier.weight(1f))
        Box(Modifier.size(22.dp).clip(CircleShape).background(lerp(TransitColors.Track, TransitColors.Primary, on)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = TransitColors.OnPrimary, modifier = Modifier.size(15.dp).scale(on))
        }
    }
}

/** 4장: 모서리를 끌면 커지고, 담기는 개수가 늘어난다 */
@Composable
private fun ResizeArt(active: Boolean) {
    val t by rememberLoop(active, millis = 6000, still = 0.5f)
    val p = during(t, 0.12f, 0.38f, 0.60f, 0.86f)
    val w = lerp(132.dp, 256.dp, p)
    val h = lerp(104.dp, 172.dp, p)
    val left = 20.dp
    val top = 16.dp
    HomeStage {
        Box(Modifier.offset(left, top).size(w, h)) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(TransitColors.Surface)) {
                // 작을 때: 하나만 크게. 커지면서 목록으로 부드럽게 바뀐다.
                Column(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - ramp(p, 0.15f, 0.45f) }.padding(14.dp)) {
                    Text("시청역 반석행", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TransitColors.Ink, maxLines = 1)
                    Spacer(Modifier.weight(1f))
                    Text("3분", fontSize = 30.sp, fontWeight = FontWeight.Black, color = TransitColors.Urgent)
                }
                Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).graphicsLayer { alpha = ramp(p, 0.45f, 0.85f) }) {
                    MockWidget(256.dp, 172.dp, background = Color.Transparent) {
                        MockHeader("즐겨찾기")
                        MockRow("시청역 반석행", "1호선", "3분", Modifier.weight(1f), bigColor = TransitColors.Urgent)
                        MockRow("102", "시청", "7분", Modifier.weight(1f))
                        MockRow("대동역 판암행", "1호선", "11분", Modifier.weight(1f))
                    }
                }
            }
            Box(Modifier.fillMaxSize().border(2.dp, Color.White, RoundedCornerShape(20.dp)))
        }
        val grab = during(t, 0.06f, 0.12f, 0.88f, 0.94f)
        Finger(x = left + w - 4.dp, y = top + h - 4.dp, press = grab, visible = during(t, 0f, 0.06f, 0.94f, 1f))
    }
}

/** 5장: 톡 → 다음 화면, 톡 → 처음 화면, ↻ → 새로 받기 */
@Composable
private fun TapArt(active: Boolean) {
    val t by rememberLoop(active, millis = 7000, still = 0.05f)
    val pageF = ramp(t, 0.13f, 0.22f) - ramp(t, 0.40f, 0.49f)
    val toRefresh = ramp(t, 0.54f, 0.64f)
    val spin = ramp(t, 0.70f, 0.90f)
    val loading = t in 0.70f..0.88f
    val inner = 228.dp
    HomeStage {
        Column(
            Modifier.align(Alignment.TopCenter).offset(y = 26.dp).size(256.dp, 150.dp).clip(RoundedCornerShape(20.dp))
                .background(TransitColors.Surface).padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("즐겨찾기", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TransitColors.Ink, modifier = Modifier.weight(1f))
                Text(if (loading) "갱신 중… " else "12:30 ", fontSize = 11.sp, color = TransitColors.SubInk)
                Text("↻", fontSize = 16.sp, color = TransitColors.SubInk, modifier = Modifier.graphicsLayer { rotationZ = 360f * spin })
            }
            Box(Modifier.width(inner).weight(1f).clip(RoundedCornerShape(4.dp))) {
                Row(
                    Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredWidth(inner * 2)
                        .graphicsLayer { translationX = -inner.toPx() * pageF },
                ) {
                    Column(Modifier.width(inner).height(96.dp)) {
                        MockRow("시청역 반석행", "1호선", "3분", Modifier.weight(1f), bigColor = TransitColors.Urgent)
                        MockRow("102", "시청", "7분", Modifier.weight(1f))
                    }
                    Column(Modifier.width(inner).height(96.dp)) {
                        MockRow("대동역 판암행", "1호선", "11분", Modifier.weight(1f))
                        MockRow("604", "대전역", "14분", Modifier.weight(1f))
                    }
                }
            }
            Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(2) { i ->
                    val on = if (i == 0) 1f - pageF else pageF
                    Box(Modifier.size(6.dp).clip(CircleShape).background(lerp(TransitColors.Track, TransitColors.Primary, on)))
                }
            }
        }
        Finger(
            x = lerp(150.dp, 257.dp, toRefresh), y = lerp(112.dp, 46.dp, toRefresh),
            press = tap(t, 0.11f) + tap(t, 0.38f) + tap(t, 0.68f),
            visible = during(t, 0f, 0.06f, 0.74f, 0.80f),
        )
    }
}

/** 6장: 불투명 → 반투명 → 배경 없음 → 다크 */
@Composable
private fun LookArt(active: Boolean) {
    val t by rememberLoop(active, millis = 8000, still = 0.05f)
    val half = ramp(t, 0.18f, 0.26f)
    val none = ramp(t, 0.42f, 0.50f)
    val dark = ramp(t, 0.66f, 0.74f)
    val back = ramp(t, 0.92f, 1f)
    // 배경 진하기 1 → 0.5 → 0 → 1(다크) → 1(화이트)
    val opacity = 1f - 0.5f * half - 0.5f * none + dark
    val darkness = dark * (1f - back)
    val light = maxOf(none * (1f - dark), darkness)
    val l = LightTransitPalette
    val d = DarkTransitPalette
    val ink = lerp(l.ink, d.ink, light)
    val sub = lerp(l.subInk, Color.White.copy(alpha = 0.85f), light)
    // 배경이 없는 동안에 바탕색을 미리 다크로 바꿔 두면 회색을 거치지 않는다
    val surface = if (t < 0.92f) lerp(l.surface, d.surface, ramp(t, 0.60f, 0.66f)) else lerp(d.surface, l.surface, back)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HomeStage {
            MockWidget(244.dp, 140.dp, Modifier.align(Alignment.TopCenter).offset(y = 30.dp), background = surface.copy(alpha = opacity.coerceIn(0f, 1f))) {
                MockHeader("즐겨찾기", ink = ink, sub = sub)
                MockRow("시청역 반석행", "1호선", "3분", Modifier.weight(1f), bigColor = lerp(l.urgent, d.urgent, light), ink = ink, subInk = sub)
                MockRow("102", "시청", "7분", Modifier.weight(1f), bigColor = ink, ink = ink, subInk = sub)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "불투명" to (1f - half + back), "반투명" to half * (1f - none),
                "배경 없음" to none * (1f - dark), "다크" to darkness,
            ).forEach { (label, on) ->
                Text(
                    label, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    color = lerp(TransitColors.SubInk, TransitColors.OnPrimary, on.coerceIn(0f, 1f)),
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                        .background(lerp(TransitColors.Surface, TransitColors.Primary, on.coerceIn(0f, 1f)))
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                )
            }
        }
    }
}
