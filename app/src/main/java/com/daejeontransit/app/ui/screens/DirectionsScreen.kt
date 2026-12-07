package com.daejeontransit.app.ui.screens

import com.daejeontransit.app.ui.components.Segmented
import androidx.compose.foundation.layout.Column
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.daejeontransit.app.data.bus.BusStop
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.components.NoticeBox
import com.daejeontransit.app.ui.components.SectionLabel
import com.daejeontransit.app.ui.components.TransitCard
import com.daejeontransit.app.ui.theme.TransitColors
import kotlinx.coroutines.delay
import java.net.URLEncoder

/**
 * 길찾기 탭: 위쪽에서 "내 주변"과 "목적지로 길찾기"를 고른다. 처음에는 내 주변.
 */
@Composable
fun DirectionsScreen(onOpenStop: (String) -> Unit) {
    var mode by rememberSaveable { mutableStateOf(MODE_NEARBY) }
    Column(Modifier.fillMaxSize().background(TransitColors.Background)) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("길찾기", style = MaterialTheme.typography.headlineMedium)
            Segmented(listOf(MODE_NEARBY to "내 주변", MODE_ROUTE to "목적지로 길찾기"), mode, onSelect = { mode = it })
        }
        if (mode == MODE_NEARBY) NearbyContent(onOpenStop) else TripPlannerContent(onOpenStop)
    }
}

private const val MODE_NEARBY = 0
private const val MODE_ROUTE = 1

/**
 * 목적지로 길찾기 (1차): 목적지 정류장을 고르면 카카오맵 앱의 대중교통 길찾기를 지금 위치 출발로 연다.
 * 경로 계산은 카카오맵이 하고, 우리 앱은 목적지 좌표만 넘긴다 (지금 위치는 카카오맵이 직접 쓴다).
 * 앱 안에서 경로를 계산하려면 별도 길찾기 API(ODsay, TMAP 등) 키가 필요해 다음 단계로 둔다.
 */
@Composable
internal fun KakaoLinkContent() {
    val context = LocalContext.current
    val app = context.transitApp
    var query by rememberSaveable { mutableStateOf("") }
    var hits by remember { mutableStateOf(emptyList<BusStop>()) }
    var favStops by remember { mutableStateOf(emptyList<BusStop>()) }
    val favorites by app.favorites.favorites.collectAsState(initial = emptyList())

    LaunchedEffect(favorites) {
        // 버스 즐겨찾기 정류장을 목적지 후보로 보여 준다 (같은 정류장은 한 번만).
        favStops = favorites.filter { it.type == FavoriteType.BUS_STOP }
            .mapNotNull { app.busNetwork.stop(it.placeKey) }
            .distinctBy { it.node }
    }
    LaunchedEffect(query) {
        if (query.isBlank()) { hits = emptyList(); return@LaunchedEffect }
        delay(300)
        hits = app.busNetwork.search(query.trim(), limit = 20)
    }

    LazyColumn(
        Modifier.fillMaxSize().background(TransitColors.Background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                "도착할 정류장을 고르면 카카오맵에서 지금 위치부터 대중교통 길찾기를 열어요.",
                style = MaterialTheme.typography.bodyMedium,
                color = TransitColors.SubInk,
            )
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(30) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "검색어 지우기") }
                },
                placeholder = { Text("도착 정류장 이름") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val list = if (query.isBlank()) favStops else hits
        if (query.isBlank() && list.isNotEmpty()) item { SectionLabel("즐겨찾기 정류장") }
        if (query.isNotBlank() && list.isEmpty()) item { Text("맞는 정류장이 없어요.", color = TransitColors.SubInk) }
        if (query.isBlank() && list.isEmpty()) {
            item { NoticeBox("정류장 이름으로 찾거나, 버스 정류장을 즐겨찾기하면 여기에 바로 보여요.") }
        }
        items(list, key = { it.node }) { stop ->
            TransitCard(onClick = { if (stop.lat != null && stop.lng != null) openKakaoRoute(context, stop.name, stop.lat, stop.lng) }) {
                Text(stop.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(stop.ars?.let { "정류장 번호 $it" }, "카카오맵으로 길찾기").joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        item {
            Text(
                "앱 안에서 바로 경로를 보여 주는 기능은 다음 버전에서 추가할게요.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** 카카오맵 앱 대중교통 길찾기(출발지 생략 = 지금 위치). 앱이 없으면 웹 카카오맵. */
internal fun openKakaoRoute(context: Context, name: String, lat: Double, lng: Double) {
    val app = Intent(Intent.ACTION_VIEW, Uri.parse("kakaomap://route?ep=$lat,$lng&by=PUBLICTRANSIT"))
    try {
        context.startActivity(app)
    } catch (e: ActivityNotFoundException) {
        val encoded = URLEncoder.encode(name, "UTF-8")
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://map.kakao.com/link/to/$encoded,$lat,$lng")))
    }
}
