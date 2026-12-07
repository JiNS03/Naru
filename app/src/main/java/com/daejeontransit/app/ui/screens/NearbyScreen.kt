package com.daejeontransit.app.ui.screens

import androidx.compose.ui.Alignment
import com.daejeontransit.app.data.bus.BusNetworkMath
import com.daejeontransit.app.ui.components.radiusLabel
import com.daejeontransit.app.ui.components.RadiusDropdown
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import com.daejeontransit.app.data.bus.sortedForDisplay
import com.daejeontransit.app.ui.components.busArrivalText
import java.time.LocalDateTime
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.daejeontransit.app.BuildConfig
import com.daejeontransit.app.data.Settings
import com.daejeontransit.app.data.bus.BusStop
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.components.NearbyMap
import com.daejeontransit.app.ui.components.NoticeBox
import com.daejeontransit.app.ui.components.TransitCard
import com.daejeontransit.app.ui.theme.TransitColors
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

private const val MAX_RESULTS = 30
private const val ARRIVAL_LOOKUPS = 5

private sealed interface NearbyState {
    data object NeedPermission : NearbyState
    data object Denied : NearbyState
    data object Locating : NearbyState
    data object NoLocation : NearbyState
    data object NoData : NearbyState
    data class Located(val lat: Double, val lng: Double) : NearbyState
}

/**
 * 내 주변: 지금 위치에서 가까운 버스 정류장을 지도와 거리순 목록으로 보여 준다.
 * - 대략적 위치(ACCESS_COARSE_LOCATION)만 요청한다.
 * - 가까운 정류장 계산은 기기 안에서 한다. 프록시에는 정류장 번호로 도착 정보만 묻는다.
 * - 지도(카카오맵)는 키가 있을 때만 보인다. 지도 그림을 받을 때 카카오 서버가 보이는 지역을 알게 된다.
 * - 찾는 반경은 사용자가 고르고, 설정에 저장한다.
 * - 지하철역 좌표는 공식 출처를 아직 넣지 않아 버스 정류장만 보여 준다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbyContent(onOpenStop: (String) -> Unit) {
    val context = LocalContext.current
    val app = context.transitApp
    val scope = rememberCoroutineScope()
    val mapEnabled = BuildConfig.KAKAO_NATIVE_APP_KEY.isNotBlank()
    var state by remember {
        mutableStateOf<NearbyState>(if (hasCoarse(context)) NearbyState.Locating else NearbyState.NeedPermission)
    }
    val radius by app.settings.nearbyRadiusMeters.collectAsState(initial = Settings.DEFAULT_RADIUS)
    var found by remember { mutableStateOf(emptyList<Pair<BusStop, Int>>()) }
    var mapError by remember { mutableStateOf<String?>(null) }
    val arrivals = remember { mutableStateMapOf<String, String>() }

    var locating by remember { mutableStateOf(false) }

    /**
     * 실내에서 대략적 위치는 새로 받는 데 15초 넘게 걸리기도 해서(실측) 기다리지 않는다.
     * 1) 휴대폰에 남아 있는 최근 위치와 앱에 저장한 마지막 위치 중 더 최신 것으로 지도·목록을 바로 보여 주고
     * 2) 새 위치는 뒤에서 최대 10초 기다려, 30m 넘게 달라졌을 때만 옮긴다.
     * 위치는 이 휴대폰(설정 저장소)에만 저장한다.
     */
    suspend fun locate() {
        if (!app.busNetwork.isAvailable()) {
            state = NearbyState.NoData
            return
        }
        locating = true
        val quick = lastKnownLocation(context)
        val saved = app.settings.lastLocation()
        val best = when {
            quick != null && (saved == null || quick.time >= saved.atMillis) -> quick.latitude to quick.longitude
            saved != null -> saved.lat to saved.lng
            else -> null
        }
        if (best != null) state = NearbyState.Located(best.first, best.second)
        else if (state !is NearbyState.Located) state = NearbyState.Locating
        quick?.let { app.settings.saveLocation(it.latitude, it.longitude) }

        val fresh = freshLocation(context, timeoutMs = 10_000)
        locating = false
        val shown = state as? NearbyState.Located
        if (fresh != null) {
            val moved = shown == null ||
                BusNetworkMath.distanceMeters(shown.lat, shown.lng, fresh.latitude, fresh.longitude) > 30
            if (moved) state = NearbyState.Located(fresh.latitude, fresh.longitude)
            app.settings.saveLocation(fresh.latitude, fresh.longitude)
        } else if (shown == null) {
            state = NearbyState.NoLocation
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scope.launch { locate() } else state = NearbyState.Denied
    }

    LaunchedEffect(Unit) { if (state == NearbyState.Locating) locate() }

    // 위치나 반경이 바뀌면 기기 안에서 다시 계산하고, 가까운 몇 곳만 도착 정보를 묻는다.
    val located = state as? NearbyState.Located
    LaunchedEffect(located, radius) {
        val here = located ?: return@LaunchedEffect
        found = app.busNetwork.nearby(here.lat, here.lng, radius.toDouble()).take(MAX_RESULTS)
        found.take(ARRIVAL_LOOKUPS).filter { it.first.node !in arrivals }.forEach { (stop, _) ->
            launch {
                app.bus.arrivals(stop.queryId).onSuccess { a ->
                    val now = LocalDateTime.now()
                    val dayKey = app.timetables.dayTypeFor(now).key
                    arrivals[stop.node] = a.arrivals.sortedForDisplay().take(2)
                        .map { arr -> arr to arr.routeId?.let { app.busNetwork.route(it) } }
                        .joinToString(" · ") { (arr, route) ->
                            "${arr.routeNo} ${busArrivalText(arr, route, dayKey, now.hour * 60 + now.minute).big}"
                        }
                        .ifEmpty { "도착 예정 버스가 없어요" }
                }.onFailure { arrivals[stop.node] = "도착 정보를 못 불러왔어요" }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(TransitColors.Background)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (locating && state is NearbyState.Located) "지금 위치 확인 중…" else "가까운 버스 정류장",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            RadiusDropdown(selected = radius, onSelect = { r -> scope.launch { app.settings.setNearbyRadius(r) } })
        }
        when (val s = state) {
            NearbyState.NeedPermission -> Message(
                title = "가까운 정류장을 찾을게요",
                body = "대략적인 위치만 쓰고, 가까운 정류장 계산은 휴대폰 안에서 해요. " +
                    if (mapEnabled) "지도를 그릴 때는 카카오 서버가 보이는 지역을 알게 돼요." else "위치를 서버로 보내지 않아요.",
                action = "위치 허용하기" to { launcher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                primary = true,
            )
            NearbyState.Denied -> Message(
                title = "위치 권한이 없어요",
                body = "위치 없이 쓰려면 검색 탭에서 정류장 이름이나 번호로 찾아 주세요.",
                action = "다시 허용하기" to { launcher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
            )
            NearbyState.Locating -> Text("위치를 확인하는 중…", color = TransitColors.SubInk, modifier = Modifier.padding(20.dp))
            NearbyState.NoLocation -> Message(
                title = "위치를 알 수 없어요",
                body = "휴대폰의 위치 설정이 켜져 있는지 확인해 주세요.",
                action = "다시 찾기" to { scope.launch { locate() } },
            )
            NearbyState.NoData -> Message(
                title = "정류장 위치 데이터가 아직 없어요",
                body = "검색 탭에서 정류장 번호로 찾아 주세요.",
            )
            is NearbyState.Located -> {
                if (mapEnabled && mapError == null) {
                    NearbyMap(
                        lat = s.lat,
                        lng = s.lng,
                        radiusMeters = radius,
                        stops = found.map { it.first },
                        onStopClick = { onOpenStop(it.queryId) },
                        onError = { mapError = it },
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp).fillMaxWidth().height(260.dp).clip(RoundedCornerShape(16.dp)),
                    )
                }
                mapError?.let { Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) { NoticeBox(it) } }
                // 아래로 쓸어내리면 위치를 다시 찾고 도착 정보를 새로 받는다.
                PullToRefreshBox(
                    isRefreshing = locating,
                    onRefresh = { arrivals.clear(); scope.launch { locate() } },
                    modifier = Modifier.fillMaxSize(),
                ) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Text(
                            if (found.isEmpty()) "${radiusLabel(radius)} 안에 버스 정류장이 없어요. 반경을 넓혀 보세요."
                            else if (locating) "${radiusLabel(radius)} 안 정류장 ${found.size}곳 · 지난 위치로 먼저 보여 주고, 지금 위치를 찾는 중이에요."
                            else "${radiusLabel(radius)} 안 정류장 ${found.size}곳 · 대략적인 위치 기준이라 조금 다를 수 있어요.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    items(found, key = { it.first.node }) { (stop, meters) ->
                        val next = arrivals[stop.node]
                        val spoken = listOfNotNull(stop.name, "${meters}미터", stop.ars?.let { "정류장 번호 $it" }, next).joinToString(", ")
                        TransitCard(onClick = { onOpenStop(stop.queryId) }, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = spoken }) {
                            Text(stop.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                listOfNotNull("${meters}m", stop.ars?.let { "정류장 번호 $it" }, "노선 ${stop.routes.size}개").joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            next?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                    item { OutlinedButton(onClick = { arrivals.clear(); scope.launch { locate() } }) { Text("위치 다시 찾기") } }
                }
                }
            }
        }
    }
}

@Composable
private fun Message(title: String, body: String, action: Pair<String, () -> Unit>? = null, primary: Boolean = false) {
    Column(Modifier.padding(20.dp)) {
        TransitCard {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = TransitColors.SubInk)
            action?.let { (label, onClick) ->
                if (primary) Button(onClick = onClick) { Text(label) } else OutlinedButton(onClick = onClick) { Text(label) }
            }
        }
    }
}

private fun hasCoarse(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** 휴대폰에 남아 있는 가장 최근 위치. 기다리지 않고 바로 돌려준다. */
@SuppressLint("MissingPermission")
private fun lastKnownLocation(context: Context): Location? {
    if (!hasCoarse(context)) return null
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    return lm.getProviders(true).mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }.maxByOrNull { it.time }
}

/** 새 위치 한 번. [timeoutMs] 안에 못 받으면 null. */
@SuppressLint("MissingPermission")
private suspend fun freshLocation(context: Context, timeoutMs: Long): Location? {
    if (!hasCoarse(context)) return null
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    if (!LocationManagerCompat.isLocationEnabled(lm)) return null
    val enabled = lm.getProviders(true)
    val provider = listOfNotNull(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER,
    ).firstOrNull { it in enabled } ?: return null
    return withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine<Location?> { cont ->
            val signal = androidx.core.os.CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            try {
                LocationManagerCompat.getCurrentLocation(lm, provider, signal, ContextCompat.getMainExecutor(context)) { cont.resume(it) }
            } catch (e: SecurityException) {
                cont.resume(null)
            } catch (e: IllegalArgumentException) {
                cont.resume(null)
            }
        }
    }
}
