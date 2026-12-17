package com.daejeontransit.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subway
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.daejeontransit.app.data.location.LOCATION_PERMISSIONS
import com.daejeontransit.app.data.location.hasCoarseLocation
import com.daejeontransit.app.ui.theme.TransitColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/**
 * 처음 연 사람을 위한 소개 (5장). 장마다 움직이는 그림으로 핵심 기능을 보여 주고, 마지막 장에서 권한을 고른다.
 * 다 보거나 '건너뛰기'를 누르면 다시 나오지 않는다. 설정 탭의 '사용 방법 다시 보기'로 언제든 볼 수 있다.
 */
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val pages = 5
    val pager = rememberPagerState { pages }
    val scope = rememberCoroutineScope()
    val page = pager.currentPage
    // 장마다 다른 색이 은은하게 번진다
    val accent by animateColorAsState(
        when (page) {
            0 -> TransitColors.Primary
            1 -> TransitColors.Star
            2 -> TransitColors.Line1
            3 -> TransitColors.Primary
            else -> TransitColors.Line1
        },
        animationSpec = tween(600),
        label = "accent",
    )

    Box(
        Modifier.fillMaxSize()
            .background(TransitColors.Background)
            .background(Brush.verticalGradient(0f to accent.copy(alpha = 0.22f), 0.55f to Color.Transparent)),
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // 높이를 고정해 마지막 장에서 건너뛰기가 사라져도 제목이 움직이지 않게
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("나루", fontSize = 18.sp, fontWeight = FontWeight.Black, color = TransitColors.Ink, modifier = Modifier.padding(start = 8.dp).weight(1f))
                if (page < pages - 1) TextButton(onClick = onFinish) { Text("건너뛰기", color = TransitColors.SubInk) }
            }
            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { i ->
                // 넘길 때 살짝 겹치며 흐려지는 효과
                val offset = ((pager.currentPage - i) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        alpha = 1f - offset * 0.6f
                        val s = 1f - offset * 0.08f
                        scaleX = s; scaleY = s
                    },
                ) {
                    when (i) {
                        0 -> Page(
                            art = { WelcomeArt(active = page == 0) },
                            title = "대전 지하철·버스를\n한눈에",
                            body = "지하철 시간표와 버스 실시간 도착을 한곳에서 봐요. 자주 타는 것만 골라 두면 열자마자 보여요.",
                        )
                        1 -> Page(
                            art = { FavoriteArt(active = page == 1) },
                            title = "별표 하나로\n즐겨찾기",
                            body = "역·정류장·버스 화면에서 ☆를 누르세요. 카드를 길게 누르면 그룹과 막차 알림을, '편집'에서는 순서를 바꿔요.",
                        )
                        2 -> Page(
                            art = { WidgetArt(active = page == 2) },
                            title = "홈 화면에서\n바로 확인",
                            body = "나루 위젯을 놓으면 앱을 열지 않아도 남은 시간이 보여요. 크기에 맞춰 알아서 배치되고, 길게 눌러 띄울 것과 투명도를 골라요.",
                        )
                        3 -> Page(
                            art = { RouteArt(active = page == 3) },
                            title = "앱 안에서\n길찾기",
                            body = "출발과 도착만 고르면 걷기·버스·지하철 경로를 찾아요. 버스만, 지하철만도 고를 수 있고 운행이 끝난 시간엔 첫차를 알려 줘요.",
                        )
                        else -> PermissionPage()
                    }
                }
            }
            // 아래: 쪽 표시 + 다음/시작
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(pages) { i ->
                        val w by animateDpAsState(if (i == page) 22.dp else 7.dp, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "dot")
                        Box(
                            Modifier.height(7.dp).width(w).clip(CircleShape)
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
                ) { Text(if (last) "시작하기" else "다음", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 12.dp)) }
            }
        }
    }
}

@Composable
private fun Page(art: @Composable () -> Unit, title: String, body: String) {
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { art() }
        Text(
            title,
            fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black,
            color = TransitColors.Ink, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            body,
            fontSize = 16.sp, lineHeight = 24.sp, color = TransitColors.SubInk, textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = 24.dp),
        )
    }
}

/** 1장: 노선 위로 버스와 지하철이 오가는 그림 */
@Composable
private fun WelcomeArt(active: Boolean) {
    // 버스·지하철이 따로 한 방향으로 계속 달린다. 끝에 닿으면 순간이동하지 않고 흐려졌다가 출발점에서 다시 나타난다.
    val loop = rememberInfiniteTransition(label = "welcome")
    val t by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(4800, easing = LinearEasing)), label = "bus")
    val st by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(3900, easing = LinearEasing)), label = "subway")
    val bus = TransitColors.Primary
    val subway = TransitColors.Line1
    val track = TransitColors.Track
    val surface = TransitColors.Surface
    Box(Modifier.size(280.dp, 230.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // 위: 버스 노선(곡선), 아래: 1호선(직선)
            val busPath = Path().apply {
                moveTo(w * 0.05f, h * 0.38f)
                cubicTo(w * 0.3f, h * 0.05f, w * 0.65f, h * 0.65f, w * 0.95f, h * 0.28f)
            }
            drawPath(busPath, track, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round))
            drawPath(busPath, bus.copy(alpha = 0.35f), style = Stroke(10.dp.toPx(), cap = StrokeCap.Round))
            val y = h * 0.78f
            drawLine(subway.copy(alpha = 0.35f), Offset(w * 0.05f, y), Offset(w * 0.95f, y), 10.dp.toPx(), StrokeCap.Round)
            // 역 점
            listOf(0.15f, 0.38f, 0.62f, 0.85f).forEach { x ->
                drawCircle(surface, 9.dp.toPx(), Offset(w * x, y))
                drawCircle(subway, 9.dp.toPx(), Offset(w * x, y), style = Stroke(3.dp.toPx()))
            }
            // 움직이는 버스 점 (곡선을 따라)
            val pm = PathMeasure().apply { setPath(busPath, false) }
            val bt = if (active) t else 0.3f
            val pos = pm.getPosition(pm.length * bt)
            val busAlpha = if (active) edgeFade(bt) else 1f
            drawCircle(bus.copy(alpha = busAlpha), 15.dp.toPx(), pos)
            drawCircle(surface.copy(alpha = busAlpha), 6.dp.toPx(), pos)
            // 지하철은 오른쪽에서 왼쪽으로
            val sp = if (active) st else 0.4f
            val sx = w * (0.95f - 0.9f * sp)
            drawRoundRect(
                subway.copy(alpha = if (active) edgeFade(sp) else 1f),
                topLeft = Offset(sx - 22.dp.toPx(), y - 11.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(44.dp.toPx(), 22.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(11.dp.toPx()),
            )
        }
    }
}

/** 0~1 진행에서 양 끝 12%는 부드럽게 흐려진다 (반복 지점이 끊겨 보이지 않게). */
private fun edgeFade(p: Float): Float {
    val e = (minOf(p, 1f - p) / 0.12f).coerceIn(0f, 1f)
    return e * e * (3f - 2f * e)
}

/** 2장: 즐겨찾기 카드에 별이 '톡' 켜지는 그림 */
@Composable
private fun FavoriteArt(active: Boolean) {
    val pop = remember { Animatable(0f) }
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        while (active) {
            on = false; pop.snapTo(0f)
            delay(700)
            on = true
            pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 400f))
            delay(2200)
        }
    }
    Column(Modifier.width(290.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MockCard(badge = "1호선", badgeColor = TransitColors.Line1, title = "시청역 반석행", sub = "08:13 출발 · 다음 08:21", big = "3분", urgent = true) {
            Icon(
                Icons.Filled.Star, contentDescription = null,
                tint = if (on) TransitColors.Star else TransitColors.Faint,
                modifier = Modifier.size(28.dp).scale(if (on) 0.6f + 0.4f * pop.value else 1f),
            )
        }
        MockCard(badge = "노선", badgeColor = TransitColors.Primary, title = "102", sub = "시청", big = "7분", urgent = false, titleColor = TransitColors.Primary) {
            Icon(Icons.Filled.Star, contentDescription = null, tint = TransitColors.Star, modifier = Modifier.size(28.dp))
        }
        // 길게 누르기 힌트
        Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(10.dp).clip(CircleShape)
                    .background(TransitColors.Primary.copy(alpha = if (on) 0.25f + 0.5f * pop.value.coerceIn(0f, 1f) else 0.25f)),
            )
            Text("  길게 누르면 그룹 · 막차 알림", fontSize = 13.sp, color = TransitColors.SubInk)
        }
    }
}

@Composable
private fun MockCard(
    badge: String, badgeColor: Color, title: String, sub: String, big: String, urgent: Boolean,
    titleColor: Color = TransitColors.Ink,
    trailing: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TransitColors.Surface).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                badge, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = badgeColor,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(badgeColor.copy(alpha = 0.15f)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = titleColor)
            Text(sub, fontSize = 12.sp, color = TransitColors.SubInk)
        }
        Text(big, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = if (urgent) TransitColors.Urgent else TransitColors.Ink, modifier = Modifier.padding(end = 10.dp))
        trailing()
    }
}

/** 3장: 작은 위젯이 넓어지며 내용이 다시 배치되는 그림 */
@Composable
private fun WidgetArt(active: Boolean) {
    var wide by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        while (active) { delay(1800); wide = !wide }
    }
    val w: Dp by animateDpAsState(if (wide) 280.dp else 150.dp, spring(dampingRatio = 0.75f, stiffness = 220f), label = "w")
    val h: Dp by animateDpAsState(if (wide) 190.dp else 150.dp, spring(dampingRatio = 0.75f, stiffness = 220f), label = "h")
    Box(
        Modifier.size(300.dp, 230.dp).clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(TransitColors.Header, TransitColors.Line1))),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.size(w, h).clip(RoundedCornerShape(22.dp)).background(TransitColors.Surface.copy(alpha = 0.92f)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("즐겨찾기", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TransitColors.Ink, modifier = Modifier.weight(1f))
                Text("↻", fontSize = 13.sp, color = TransitColors.SubInk)
            }
            if (w < 200.dp) {
                // 작을 때: 하나만 크게
                Text("102", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TransitColors.Ink)
                Text("시청", fontSize = 11.sp, color = TransitColors.SubInk, maxLines = 1)
                Spacer(Modifier.weight(1f))
                Text("7분", fontSize = 32.sp, fontWeight = FontWeight.Black, color = TransitColors.Ink)
            } else {
                listOf(Triple("102", "시청", "7분"), Triple("시청역 반석행", "1호선", "3분"), Triple("대동역 판암행", "1호선", "11분"))
                    .forEachIndexed { i, (t, s, b) ->
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TransitColors.Ink, maxLines = 1)
                                Text(s, fontSize = 11.sp, color = TransitColors.SubInk)
                            }
                            Text(b, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (i == 1) TransitColors.Urgent else TransitColors.Ink)
                        }
                    }
            }
        }
    }
}

/** 4장: 걷기 → 버스 → 지하철 경로가 그려지고 점이 따라가는 그림 */
@Composable
private fun RouteArt(active: Boolean) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(active) {
        while (active) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(2600, easing = FastOutSlowInEasing))
            delay(1200)
        }
    }
    val walk = TransitColors.SubInk
    val bus = TransitColors.Primary
    val subway = TransitColors.Line1
    val dest = TransitColors.Urgent
    val surface = TransitColors.Surface
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(300.dp, 200.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val a = Offset(w * 0.08f, h * 0.82f)
                val b = Offset(w * 0.28f, h * 0.62f)
                val c = Offset(w * 0.62f, h * 0.30f)
                val d = Offset(w * 0.92f, h * 0.18f)
                val segments = listOf(Triple(a, b, walk), Triple(b, c, bus), Triple(c, d, subway))
                val total = segments.sumOf { (p, q, _) -> (q - p).getDistance().toDouble() }.toFloat()
                var drawn = progress.value * total
                var head = a
                segments.forEachIndexed { i, (p, q, col) ->
                    val len = (q - p).getDistance()
                    val f = (drawn / len).coerceIn(0f, 1f)
                    val end = p + (q - p) * f
                    if (f > 0f) {
                        drawLine(
                            col, p, end,
                            strokeWidth = if (i == 0) 5.dp.toPx() else 10.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = if (i == 0) PathEffect.dashPathEffect(floatArrayOf(10f, 14f)) else null,
                        )
                        head = end
                    }
                    drawn -= len
                }
                drawCircle(surface, 9.dp.toPx(), a); drawCircle(bus, 9.dp.toPx(), a, style = Stroke(4.dp.toPx()))
                drawCircle(dest, 11.dp.toPx(), d)
                drawCircle(surface, 4.dp.toPx(), d)
                // 따라가는 점
                drawCircle(surface, 10.dp.toPx(), head)
                drawCircle(walk, 6.dp.toPx(), head)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LegPill(Icons.AutoMirrored.Filled.DirectionsWalk, "5분", TransitColors.SubInk)
            LegPill(Icons.Filled.DirectionsBus, "102", TransitColors.Primary)
            LegPill(Icons.Filled.Subway, "1호선", TransitColors.Line1)
        }
    }
}

@Composable
private fun LegPill(icon: ImageVector, label: String, color: Color) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text(" $label", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

/** 5장: 권한 고르기 (모두 선택 사항) */
@Composable
private fun PermissionPage() {
    val context = LocalContext.current
    var location by remember { mutableStateOf(hasCoarseLocation(context)) }
    var notify by remember {
        mutableStateOf(Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }
    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { location = hasCoarseLocation(context) }
    val notiLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notify = it }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PermissionCard(
                    icon = Icons.Filled.MyLocation,
                    title = "위치",
                    body = "내 주변 정류장과 '지금 위치에서' 길찾기에 써요. 계산은 휴대폰 안에서만 해요.",
                    granted = location,
                    onClick = { locLauncher.launch(LOCATION_PERMISSIONS) },
                )
                PermissionCard(
                    icon = Icons.Filled.NotificationsActive,
                    title = "알림",
                    body = "막차를 켜 둔 역의 막차가 다가오면 알려 드려요.",
                    granted = notify,
                    onClick = { if (Build.VERSION.SDK_INT >= 33) notiLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                )
            }
        }
        Text("이제 시작해 볼까요?", fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black, color = TransitColors.Ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Text(
            "권한은 나중에 허용해도 돼요. 회원가입이나 광고 없이, 정보는 이 휴대폰에만 둬요.",
            fontSize = 16.sp, lineHeight = 24.sp, color = TransitColors.SubInk, textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = 24.dp),
        )
    }
}

@Composable
private fun PermissionCard(icon: ImageVector, title: String, body: String, granted: Boolean, onClick: () -> Unit) {
    val border by animateColorAsState(if (granted) TransitColors.Line1 else TransitColors.Divider, label = "border")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TransitColors.Surface)
            .border(2.dp, border, RoundedCornerShape(20.dp))
            .clickable(enabled = !granted, onClickLabel = "$title 허용하기", onClick = onClick)
            .padding(16.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$title. $body ${if (granted) "허용됨" else "눌러서 허용"}" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(if (granted) TransitColors.Line1 else TransitColors.PrimarySoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (granted) Icons.Filled.Check else icon, contentDescription = null, tint = if (granted) TransitColors.Surface else TransitColors.Primary)
        }
        Column(Modifier.weight(1f)) {
            Text(title + if (granted) " · 허용됨" else "", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TransitColors.Ink)
            Text(body, fontSize = 13.sp, lineHeight = 18.sp, color = TransitColors.SubInk)
        }
    }
}
