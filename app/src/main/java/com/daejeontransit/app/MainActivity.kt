package com.daejeontransit.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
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
import com.daejeontransit.app.ui.screens.NearbyScreen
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingDeepLink = intent
        setContent { TransitTheme { AppRoot(pendingDeepLink) { pendingDeepLink = null } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingDeepLink = intent
    }

    companion object {
        const val EXTRA_STATION = "open_station"
        const val EXTRA_DIRECTION = "open_direction"
        const val EXTRA_STOP_ID = "open_stop_id"
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("favorites", "즐겨찾기", Icons.Filled.Star),
    Tab("nearby", "내 주변", Icons.Filled.Place),
    Tab("search", "검색", Icons.Filled.Search),
    Tab("subway", "지하철", Icons.Filled.Subway),
)

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

private fun NavHostController.openSubway(station: String, direction: Direction?) =
    navigate("subway?station=${enc(station)}&dir=${direction?.name ?: ""}") {
        popUpTo(graph.findStartDestination().id) { saveState = false }
        launchSingleTop = true
    }

@Composable
private fun AppRoot(deepLink: Intent?, onDeepLinkHandled: () -> Unit) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    LaunchedEffect(deepLink) {
        val i = deepLink ?: return@LaunchedEffect
        i.getStringExtra(MainActivity.EXTRA_STOP_ID)?.let { nav.navigate("stop/$it") }
        i.getStringExtra(MainActivity.EXTRA_STATION)?.let { st ->
            nav.openSubway(st, i.getStringExtra(MainActivity.EXTRA_DIRECTION)?.let { runCatching { Direction.valueOf(it) }.getOrNull() })
        }
        onDeepLinkHandled()
    }

    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route?.substringBefore("?")?.substringBefore("/")

    CompositionLocalProvider(LocalRequestNotifications provides requestNotifications) {
        Scaffold(
            containerColor = TransitColors.Background,
            bottomBar = {
                NavigationBar(containerColor = TransitColors.Surface) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = TransitColors.Primary,
                                selectedTextColor = TransitColors.Primary,
                                indicatorColor = TransitColors.PrimarySoft,
                                unselectedIconColor = TransitColors.SubInk,
                                unselectedTextColor = TransitColors.SubInk,
                            ),
                        )
                    }
                    // 길찾기는 v2. 자리만 보여 준다.
                    NavigationBarItem(
                        selected = false,
                        enabled = false,
                        onClick = {},
                        icon = { Icon(Icons.Filled.Directions, contentDescription = null) },
                        label = { Text("길찾기 v2") },
                    )
                }
            },
        ) { padding ->
            NavHost(nav, startDestination = "favorites", modifier = Modifier.padding(padding)) {
                composable("favorites") {
                    FavoritesScreen(
                        onOpenSearch = { nav.navigate("search") { launchSingleTop = true } },
                        onOpenSubway = { st, d -> nav.openSubway(st, d) },
                        onOpenStop = { nav.navigate("stop/$it") },
                    )
                }
                composable("nearby") { NearbyScreen() }
                composable("search") {
                    SearchScreen(
                        onOpenSubway = { st, d -> nav.openSubway(st, d) },
                        onOpenStop = { nav.navigate("stop/$it") },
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
                composable("stop/{stopId}") { entry ->
                    StopScreen(stopId = entry.arguments?.getString("stopId").orEmpty(), onBack = { nav.popBackStack() })
                }
            }
        }
    }
}
