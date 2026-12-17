package com.daejeontransit.app

import com.daejeontransit.app.ui.screens.OnboardingScreen
import com.daejeontransit.app.widget.WidgetConfigActivity
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.ExitTransition
import kotlinx.coroutines.launch
import com.daejeontransit.app.ui.components.TabItem
import com.daejeontransit.app.ui.components.ReorderableTabBar
import com.daejeontransit.app.data.Settings
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.filled.Settings
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import com.daejeontransit.app.data.ProblemReport
import androidx.compose.runtime.mutableIntStateOf
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subway
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.foundation.isSystemInDarkTheme
import com.daejeontransit.app.data.StartTab
import com.daejeontransit.app.data.ThemeMode
import com.daejeontransit.app.ui.screens.DirectionsScreen
import com.daejeontransit.app.ui.screens.SettingsScreen
import android.graphics.Color as AndroidColor
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.daejeontransit.app.data.subway.Direction
import com.daejeontransit.app.ui.screens.FavoritesScreen
import com.daejeontransit.app.ui.screens.RouteScreen
import com.daejeontransit.app.ui.screens.SearchScreen
import com.daejeontransit.app.ui.screens.StopScreen
import com.daejeontransit.app.ui.screens.SubwayScreen
import com.daejeontransit.app.ui.theme.TransitColors
import com.daejeontransit.app.ui.theme.TransitTheme
import java.net.URLEncoder

/** 화면 어디서든 알림 권한을 요청할 수 있게 한다 (Android 13+). */
val LocalRequestNotifications = staticCompositionLocalOf<() -> Unit> { {} }

class MainActivity : ComponentActivity() {
    private var pendingDeepLink by mutableStateOf<Intent?>(null)

    /** 홈 화면으로 나간 시각 (기기 켜진 뒤 경과 ms). 0 이면 아직 안 나감. */
    private var stoppedAt = 0L

    /** 오래 쉬었다 돌아오면 늘어난다 → 첫 화면으로 되돌린다 */
    private var resetTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 위젯 설정이 같은 작업에 떠 있으면 닫고 앱 화면을 보여 준다.
        WidgetConfigActivity.closeOpen()
        enableEdgeToEdge()
        pendingDeepLink = intent
        setContent {
            val mode by transitApp.settings.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
            val dark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // 앱 테마를 휴대폰과 다르게 고르면 상태 표시줄 아이콘 색도 맞춰 준다.
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            TransitTheme(dark = dark) { AppRoot(pendingDeepLink, resetTick) { pendingDeepLink = null } }
        }
    }

    /**
     * 홈 화면으로 나갔다가 [RESET_AFTER_MS] 넘게 지나 돌아오면 보던 화면 대신 첫 화면(시작 탭)을 보여 준다.
     * 잠깐 다른 앱을 보고 오면 보던 화면 그대로.
     */
    override fun onStart() {
        super.onStart()
        if (stoppedAt > 0 && SystemClock.elapsedRealtime() - stoppedAt >= RESET_AFTER_MS) resetTick++
        stoppedAt = 0
    }

    override fun onStop() {
        super.onStop()
        // 설정 화면 회전 등으로 다시 만들어질 때는 세지 않는다
        if (!isChangingConfigurations) stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        WidgetConfigActivity.closeOpen()
        pendingDeepLink = intent
    }

    companion object {
        const val EXTRA_STATION = "open_station"
        const val EXTRA_DIRECTION = "open_direction"
        const val EXTRA_STOP_ID = "open_stop_id"
        /** 열 탭 (위젯을 누르면 "favorites") */
        const val EXTRA_TAB = "open_tab"

        /** 이만큼 넘게 밖에 있다 돌아오면 첫 화면으로 (10분) */
        const val RESET_AFTER_MS = 10 * 60_000L
    }
}

/** 하단 탭. 순서는 사용자가 바꿀 수 있고(Settings.tabOrder), 여기서는 route 로 찾는다. 내 주변은 길찾기 탭 안에 있다. */
private val tabsByRoute = listOf(
    TabItem("favorites", "즐겨찾기", Icons.Filled.Star),
    TabItem("directions", "길찾기", Icons.Filled.Directions),
    TabItem("search", "검색", Icons.Filled.Search),
    TabItem("subway", "지하철", Icons.Filled.Subway),
    TabItem("settings", "설정", Icons.Filled.Settings),
).associateBy { it.route }

/**
 * 하단 탭으로 이동. 그 탭에서 들어갔던 화면(정류장 상세 등)을 되살리지 않고 항상 탭의 첫 화면을 보여 준다.
 * (즐겨찾기에서 검색으로 갔다가 다른 탭을 다녀와도 즐겨찾기 탭은 즐겨찾기 화면이다.)
 */
private fun NavHostController.openTab(route: String) =
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = false }
        launchSingleTop = true
        restoreState = false
    }

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

private fun NavHostController.openSubway(station: String, direction: Direction?) =
    navigate("subway?station=${enc(station)}&dir=${direction?.name ?: ""}") {
        popUpTo(graph.findStartDestination().id) { saveState = false }
        launchSingleTop = true
    }

@Composable
private fun AppRoot(deepLink: Intent?, resetTick: Int, onDeepLinkHandled: () -> Unit) {
    val context = LocalContext.current
    // 설정에서 고른 시작 화면. 읽기 전에는 아무것도 그리지 않는다 (아주 짧음).
    val startTab by produceState<StartTab?>(null) { value = context.transitApp.settings.startTabNow() }
    // 처음 연 사람에게는 소개부터 (설정 탭 '사용 방법 다시 보기'로 다시 켤 수 있다)
    val onboarded by context.transitApp.settings.onboardingDone.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    val start = startTab ?: return
    when (onboarded) {
        null -> return
        false -> OnboardingScreen(onFinish = { scope.launch { context.transitApp.settings.setOnboardingDone(true) } })
        true -> AppContent(start.route, deepLink, resetTick, onDeepLinkHandled)
    }
}

@Composable
private fun AppContent(startRoute: String, deepLink: Intent?, resetTick: Int, onDeepLinkHandled: () -> Unit) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // 오래 쉬었다 돌아오면 먼저 첫 화면으로, 그다음 넘어온 요청(위젯 등)을 처리한다 (한 곳에서 순서대로).
    var handledReset by remember { mutableIntStateOf(resetTick) }
    LaunchedEffect(deepLink, resetTick) {
        if (resetTick != handledReset) {
            handledReset = resetTick
            nav.openTab(startRoute)
        }
        val i = deepLink ?: return@LaunchedEffect
        i.getStringExtra(MainActivity.EXTRA_TAB)?.takeIf { it in tabsByRoute }?.let { nav.openTab(it) }
        // 이 화면은 다른 앱도 열 수 있어서, 넘어온 값이 정류장 번호·역 이름 형식일 때만 쓴다
        // (그대로 이동 경로에 넣으면 "/" 같은 글자로 다른 화면 경로를 만들 수 있다).
        i.getStringExtra(MainActivity.EXTRA_STOP_ID)?.takeIf { DEEP_STOP_ID.matches(it) }?.let { nav.navigate("stop/$it") }
        i.getStringExtra(MainActivity.EXTRA_STATION)?.takeIf { DEEP_STATION.matches(it) }?.let { st ->
            nav.openSubway(st, i.getStringExtra(MainActivity.EXTRA_DIRECTION)?.let { runCatching { Direction.valueOf(it) }.getOrNull() })
        }
        onDeepLinkHandled()
    }

    val scope = rememberCoroutineScope()
    // 지난번에 앱이 멈췄으면 한 번 물어본다 (보내기는 사용자가 고른 앱으로, 자동 전송 없음)
    var lastCrash by remember { mutableStateOf(context.transitApp.crashes.read()) }
    lastCrash?.let { crash ->
        CrashPrompt(
            crash = crash,
            onSend = {
                val info = ProblemReport.appInfo(context)
                ProblemReport.share(context, ProblemReport.reportText("", info, crash), info)
                context.transitApp.crashes.clear()
                lastCrash = null
            },
            onDismiss = {
                context.transitApp.crashes.clear()
                lastCrash = null
            },
        )
    }
    val tabOrder by context.transitApp.settings.tabOrder.collectAsState(initial = Settings.DEFAULT_TAB_ORDER)
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route?.substringBefore("?")?.substringBefore("/")

    CompositionLocalProvider(LocalRequestNotifications provides requestNotifications) {
        Scaffold(
            containerColor = TransitColors.Background,
            bottomBar = {
                ReorderableTabBar(
                    tabs = tabOrder.mapNotNull { tabsByRoute[it] },
                    selectedRoute = currentRoute,
                    onSelect = { nav.openTab(it) },
                    onReorder = { order -> scope.launch { context.transitApp.settings.setTabOrder(order) } },
                )
            },
        ) { padding ->
            NavHost(
                nav,
                startDestination = startRoute,
                modifier = Modifier.padding(padding),
                // 기본 효과(0.7초 겹쳐 사라지기)는 탭을 옮길 때 이전 화면이 잔상처럼 남았다.
                // 새 화면만 짧게 나타나고 이전 화면은 바로 사라지게 한다.
                enterTransition = { fadeIn(tween(120)) },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { fadeIn(tween(120)) },
                popExitTransition = { ExitTransition.None },
            ) {
                composable("favorites") {
                    FavoritesScreen(
                        onOpenSearch = { nav.openTab("search") },
                        onOpenSubway = { st, d -> nav.openSubway(st, d) },
                        onOpenStop = { nav.navigate("stop/$it") },
                    )
                }
                composable("directions") { DirectionsScreen(onOpenStop = { nav.navigate("stop/$it") }) }
                composable("settings") { SettingsScreen() }
                composable("search") {
                    SearchScreen(
                        onOpenSubway = { st, d -> nav.openSubway(st, d) },
                        onOpenStop = { nav.navigate("stop/$it") },
                        onOpenRoute = { nav.navigate("route/$it") },
                    )
                }
                composable(
                    "subway?station={station}&dir={dir}",
                    arguments = listOf(
                        navArgument("station") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("dir") { type = NavType.StringType; nullable = true; defaultValue = null },
                    ),
                ) { entry ->
                    val station = entry.arguments?.getString("station")?.takeIf { it.isNotBlank() }
                    val dir = entry.arguments?.getString("dir")?.let { runCatching { Direction.valueOf(it) }.getOrNull() }
                    SubwayScreen(initialStation = station, initialDirection = dir)
                }
                composable(
                    "stop/{stopId}?route={route}",
                    arguments = listOf(navArgument("route") { type = NavType.StringType; nullable = true; defaultValue = null }),
                ) { entry ->
                    val stopId = entry.arguments?.getString("stopId").orEmpty()
                    StopScreen(
                        stopId = stopId,
                        onBack = { nav.popBackStack() },
                        onOpenRoute = { routeId -> nav.navigate("route/$routeId?from=$stopId") },
                        focusRoute = entry.arguments?.getString("route")?.takeIf { ROUTE_ID.matches(it) },
                    )
                }
                composable(
                    "route/{routeId}?from={from}",
                    arguments = listOf(navArgument("from") { type = NavType.StringType; nullable = true; defaultValue = null }),
                ) { entry ->
                    val routeId = entry.arguments?.getString("routeId").orEmpty()
                    RouteScreen(
                        routeId = routeId,
                        fromStop = entry.arguments?.getString("from"),
                        onBack = { nav.popBackStack() },
                        // 노선에서 정류장을 열면 그 노선을 기억해 '이 노선만 즐겨찾기'를 할 수 있게
                        onOpenStop = { nav.navigate("stop/$it" + if (ROUTE_ID.matches(routeId)) "?route=$routeId" else "") },
                    )
                }
            }
        }
    }
}

/** 지난번 멈춤을 알리고 보낼지 묻는다. '보낼 내용 보기'로 그대로 확인할 수 있다. */
@Composable
private fun CrashPrompt(crash: String, onSend: () -> Unit, onDismiss: () -> Unit) {
    var showText by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("지난번에 앱이 갑자기 멈췄어요") },
        text = {
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                Text("무엇 때문에 멈췄는지 보내 주시면 고치는 데 큰 도움이 돼요. 카카오톡·메일 등 원하는 앱으로 보내요. 위치·즐겨찾기 같은 개인 정보는 들어가지 않아요.")
                androidx.compose.material3.TextButton(onClick = { showText = !showText }) {
                    Text(if (showText) "보낼 내용 접기" else "보낼 내용 보기")
                }
                if (showText) {
                    Text(
                        crash,
                        fontSize = 11.sp,
                        maxLines = 12,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.heightIn(max = 220.dp),
                    )
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onSend) { Text("보내기") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("괜찮아요") } },
    )
}

/** 하단 탭 이름. 탭 5개가 폭을 나눠 쓰므로 줄바꿈 없이 한 줄로 보여 준다. */
@Composable
private fun TabLabel(text: String) {
    Text(text, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible, fontSize = 12.sp)
}

/** 외부에서 넘어온 값 검증: 정류장 번호 5자리(표지판) 또는 7자리(정류소ID), 역 이름은 한글·숫자 12자까지 */
private val DEEP_STOP_ID = Regex("""^(\d{5}|\d{7})$""")
private val ROUTE_ID = Regex("""^\d{8}$""")
private val DEEP_STATION = Regex("""^[가-힣0-9]{1,12}$""")
