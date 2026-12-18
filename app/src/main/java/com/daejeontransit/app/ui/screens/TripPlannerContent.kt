package com.daejeontransit.app.ui.screens

import com.daejeontransit.app.ui.components.Segmented
import androidx.compose.material.icons.outlined.Map
import androidx.compose.foundation.border
import com.daejeontransit.app.ui.components.ExpandableMap
import com.daejeontransit.app.data.directions.TravelMode
import com.daejeontransit.app.data.directions.RaptorEngine
import com.daejeontransit.app.data.directions.LegStatus
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.material.icons.filled.Subway
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import com.daejeontransit.app.data.location.isTrustworthy
import com.daejeontransit.app.data.location.hasFineLocation
import com.daejeontransit.app.data.location.LOCATION_PERMISSIONS
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.SwapVert
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daejeontransit.app.BuildConfig
import com.daejeontransit.app.data.directions.DirectionsRepository
import com.daejeontransit.app.data.directions.LegLine
import com.daejeontransit.app.data.directions.Leg
import com.daejeontransit.app.data.directions.Pattern
import com.daejeontransit.app.data.directions.Place
import com.daejeontransit.app.data.directions.PlaceSearch
import com.daejeontransit.app.ui.components.MapPickDialog
import androidx.compose.runtime.rememberCoroutineScope
import com.daejeontransit.app.data.directions.PlannedTrip
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.data.location.freshLocation
import com.daejeontransit.app.data.location.hasCoarseLocation
import com.daejeontransit.app.data.location.lastKnownLocation
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.components.NoticeBox
import com.daejeontransit.app.ui.components.SectionLabel
import com.daejeontransit.app.ui.components.ThinDivider
import com.daejeontransit.app.ui.components.TransitCard
import com.daejeontransit.app.ui.components.TripMap
import com.daejeontransit.app.ui.components.busArrivalText
import com.daejeontransit.app.ui.theme.TransitColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/** 도착지 후보 (지하철역, 버스 정류장, 장소 검색 결과, 지도에서 고른 곳) */
private data class DestOption(val name: String, val sub: String, val lat: Double, val lng: Double, val node: Int)

/** 출발·도착 중 지금 고르고 있는 칸 */
private enum class Field { ORIGIN, DEST }

/** "지금 위치"를 출발·도착 후보로 쓸 때의 노드 번호 (망에 없는 지점) */
private const val CURRENT_NODE = -1

/** 장소 검색·지도에서 고른 곳 (망에 없는 지점, 좌표로 걸어서 가까운 정류장·역을 찾는다) */
private const val PLACE_NODE = -2

/** 지도를 처음 열 위치: 대전시청 */
private const val CITY_HALL_LAT = 36.3504
private const val CITY_HALL_LNG = 127.3845

/**
 * 앱 안 길찾기: 출발지(기본은 지금 위치)에서 도착지까지 버스·지하철 경로 후보를 보여 준다.
 * 계산은 기기 안에서 하고(위치를 서버로 보내지 않음), 첫 버스만 프록시에서 실시간 도착을 받아 보정한다.
 */
@Composable
fun TripPlannerContent(
    onOpenStop: (String) -> Unit,
    routeLink: com.daejeontransit.app.data.directions.RouteLink? = null,
    onRouteLinkUsed: () -> Unit = {},
) {
    val context = LocalContext.current
    val app = context.transitApp
    var query by rememberSaveable { mutableStateOf("") }
    var options by remember { mutableStateOf(emptyList<DestOption>()) }
    var placeOptions by remember { mutableStateOf(emptyList<DestOption>()) }
    var placeNote by remember { mutableStateOf<String?>(null) }
    var mapPickFor by remember { mutableStateOf<Field?>(null) }
    var favOptions by remember { mutableStateOf(emptyList<DestOption>()) }
    /** null 이면 지금 위치 */
    var originPick by remember { mutableStateOf<DestOption?>(null) }
    var dest by remember { mutableStateOf<DestOption?>(null) }
    var editing by remember { mutableStateOf<Field?>(Field.DEST) }
    var myLoc by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var myAccuracy by remember { mutableStateOf<Float?>(null) }
    var provisional by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }
    var hasPermission by remember { mutableStateOf(hasCoarseLocation(context)) }
    var precise by remember { mutableStateOf(hasFineLocation(context)) }
    var trips by remember { mutableStateOf<List<PlannedTrip>?>(null) }
    var mode by rememberSaveable { mutableStateOf(TravelMode.ALL) }
    /** 최대 환승 횟수 (설정에 저장, 기본 제한 없음) */
    val maxTransfers by app.settings.maxTransfers.collectAsState(initial = RaptorEngine.MAX_TRANSFERS)
    /** 목록 위 지도에 보여 줄 경로 (카드를 누르기 전에도 지도가 보이게) */
    var preview by remember { mutableStateOf(0) }
    var previewLines by remember { mutableStateOf(emptyList<LegLine>()) }
    var previewMapError by remember { mutableStateOf<String?>(null) }
    var planning by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var ready by remember { mutableStateOf<Boolean?>(null) }
    var locateTick by remember { mutableStateOf(0) }
    val favorites by app.favorites.favorites.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    /** 경로 위젯에서 누른 경로 표시. 경로를 찾으면 같은 것을 바로 연다. */
    var wantedTrip by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(routeLink) {
        val link = routeLink ?: return@LaunchedEffect
        onRouteLinkUsed()
        originPick = DestOption(link.fromName, "경로 위젯", link.fromLat, link.fromLng, PLACE_NODE)
        dest = DestOption(link.toName, "경로 위젯", link.toLat, link.toLng, PLACE_NODE)
        mode = TravelMode.BUS
        editing = null
        query = ""
        wantedTrip = link.signature
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        hasPermission = result.values.any { it } || hasCoarseLocation(context)
        precise = hasFineLocation(context)
        locateTick++
    }

    // 지금 위치: 최근이고 정확한 위치면 바로 쓰고, 아니면 지난 위치로 먼저 보여 준 뒤 새 위치(정확한 위치면 GPS 포함)로 고친다.
    LaunchedEffect(hasPermission, locateTick) {
        ready = app.directions.isAvailable()
        if (!hasPermission) return@LaunchedEffect
        precise = hasFineLocation(context)
        locating = true
        val quick = lastKnownLocation(context)
        if (quick != null && quick.isTrustworthy()) {
            myLoc = quick.latitude to quick.longitude
            myAccuracy = quick.accuracy
            provisional = false
        } else if (myLoc == null) {
            val saved = app.settings.lastLocation()
            myLoc = quick?.let { it.latitude to it.longitude } ?: saved?.let { it.lat to it.lng }
            provisional = myLoc != null
        }
        val fresh = freshLocation(context, 15_000)
        locating = false
        if (fresh != null) {
            myLoc = fresh.latitude to fresh.longitude
            myAccuracy = fresh.accuracy.takeIf { fresh.hasAccuracy() }
            provisional = false
            app.settings.saveLocation(fresh.latitude, fresh.longitude)
        }
    }

    fun currentOption(): DestOption? = myLoc?.let { (lat, lng) -> DestOption("지금 위치", "내 위치", lat, lng, CURRENT_NODE) }

    // 고르는 칸의 후보: 검색어로 지하철역과 정류장을 찾는다. 비어 있으면 버스 즐겨찾기 정류장.
    LaunchedEffect(query, ready, favorites) {
        if (ready != true) return@LaunchedEffect
        val stops = app.busNetwork.stops()
        val stationBase = stops.size
        if (query.isBlank()) {
            options = emptyList()
            val byStop = stops.withIndex().associateBy({ it.value.queryId }, { it })
            favOptions = favorites.filter { it.type == FavoriteType.BUS_STOP }.mapNotNull { f ->
                val hit = byStop[f.placeKey] ?: stops.withIndex().firstOrNull { it.value.node == f.placeKey } ?: return@mapNotNull null
                val s = hit.value
                DestOption(s.name, "즐겨찾기 정류장", s.lat ?: return@mapNotNull null, s.lng ?: return@mapNotNull null, hit.index)
            }.distinctBy { it.node }
            return@LaunchedEffect
        }
        delay(250)
        val q = query.trim().removeSuffix("역")
        val stationHits = app.directions.stations().withIndex()
            .filter { it.value.name.contains(q) }
            .map { DestOption(DirectionsRepository.stationLabel(it.value.name), "1호선", it.value.lat, it.value.lng, stationBase + it.index) }
        val indexOf = stops.withIndex().associate { it.value.node to it.index }
        val stopHits = app.busNetwork.search(query.trim(), limit = 15).mapNotNull { s ->
            DestOption(s.name, s.ars?.let { "정류장 $it" } ?: "정류장", s.lat ?: return@mapNotNull null, s.lng ?: return@mapNotNull null, indexOf[s.node] ?: return@mapNotNull null)
        }
        options = stationHits + stopHits
    }

    // 장소 이름 검색 (가게·건물·학교 등). 입력이 멈추고 0.5초 뒤, 검색어만 프록시로 보낸다.
    LaunchedEffect(query) {
        placeOptions = emptyList()
        placeNote = null
        if (PlaceSearch.normalize(query) == null) return@LaunchedEffect
        delay(500)
        app.bus.places(query)
            .onSuccess { hits ->
                placeOptions = hits.map { h ->
                    DestOption(h.name, listOf(h.category, h.address).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { "장소" }, h.lat, h.lng, PLACE_NODE)
                }
            }
            .onFailure { placeNote = "장소 검색을 지금 쓸 수 없어요. 역·정류장으로 찾거나 지도에서 골라 주세요." }
    }

    // 실제 출발·도착 지점. "지금 위치"는 받은 좌표로 바꿔 넣는다.
    val from: DestOption? = originPick ?: currentOption()
    val to: DestOption? = dest?.let { if (it.node == CURRENT_NODE) currentOption() else it }

    // 출발·도착이 정해지면 경로를 계산한다. 지금 위치는 30m 정도 움직였을 때만 다시 계산한다.
    fun keyOf(o: DestOption?): String? = o?.let {
        when {
            it.node == CURRENT_NODE -> "cur:${(it.lat * 3000).toInt()},${(it.lng * 3000).toInt()}"
            it.node < 0 -> "p:${it.lat},${it.lng}"
            else -> "n:${it.node}"
        }
    }
    LaunchedEffect(keyOf(from), keyOf(to), mode, maxTransfers) {
        val o = from ?: return@LaunchedEffect
        val d = to ?: return@LaunchedEffect
        if (o.node >= 0 && o.node == d.node) { trips = emptyList(); return@LaunchedEffect }
        planning = true
        selected = null
        preview = 0
        trips = app.directions.plan(
            Place(o.lat, o.lng, o.name, o.node.takeIf { it >= 0 }),
            Place(d.lat, d.lng, d.name, d.node.takeIf { it >= 0 }),
            LocalDateTime.now(),
            mode,
            maxTransfers,
        )
        planning = false
        // 경로 위젯에서 고른 경로가 있으면 그 경로 화면(지도와 안내)을 바로 연다. 없으면 목록.
        wantedTrip?.let { sig ->
            wantedTrip = null
            trips?.indexOfFirst { com.daejeontransit.app.data.directions.tripSignature(it) == sig }?.takeIf { it >= 0 }?.let { selected = it; preview = it }
        }
    }
    val previewTrip = trips?.getOrNull(preview)
    LaunchedEffect(previewTrip) {
        val t = previewTrip ?: run { previewLines = emptyList(); return@LaunchedEffect }
        val o = from ?: return@LaunchedEffect
        val d = to ?: return@LaunchedEffect
        previewLines = app.directions.lines(t, o.lat to o.lng, d.lat to d.lng)
    }

    fun pick(o: DestOption) {
        val wasOrigin = editing == Field.ORIGIN
        if (wasOrigin) originPick = o.takeIf { it.node != CURRENT_NODE } else dest = o
        query = ""
        trips = null
        editing = if (wasOrigin && dest == null) Field.DEST else null
    }

    mapPickFor?.let { field ->
        val start = (if (field == Field.ORIGIN) originPick else dest)?.takeIf { it.node != CURRENT_NODE }
            ?.let { it.lat to it.lng } ?: myLoc ?: (CITY_HALL_LAT to CITY_HALL_LNG)
        MapPickDialog(
            startLat = start.first,
            startLng = start.second,
            title = if (field == Field.ORIGIN) "출발할 곳 고르기" else "도착할 곳 고르기",
            onDismiss = { mapPickFor = null },
            onPick = { lat, lng ->
                mapPickFor = null
                scope.launch {
                    // 가까운 정류장 이름을 붙여 어디인지 알아보기 쉽게 한다.
                    val near = app.busNetwork.nearby(lat, lng, 500.0).firstOrNull()
                    editing = field
                    pick(DestOption("지도에서 고른 곳", near?.let { "${it.first.name} 근처" } ?: "지도에서 고른 위치", lat, lng, PLACE_NODE))
                }
            },
        )
    }

    val sel = selected?.let { trips?.getOrNull(it) }
    if (sel != null && from != null && to != null) {
        TripDetail(sel, from.lat to from.lng, from.name, to, onBack = { selected = null }, onOpenStop = onOpenStop)
        return
    }

    LazyColumn(
        Modifier.fillMaxSize().background(TransitColors.Background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (ready == false) {
            item { NoticeBox("길찾기 데이터가 아직 앱에 없어요. 카카오맵으로 찾아 주세요.") }
            item { KakaoLinkHint() }
            return@LazyColumn
        }
        if (!hasPermission && originPick == null) {
            item {
                TransitCard {
                    Text("지금 위치에서 출발하려면", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "위치를 허용해 주세요. 경로 계산은 휴대폰 안에서 해요. 출발지를 역이나 정류장으로 골라도 돼요.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TransitColors.SubInk,
                    )
                    Button(onClick = { launcher.launch(LOCATION_PERMISSIONS) }) { Text("위치 허용하기") }
                }
            }
        }
        item {
            // 출발·도착 두 칸과 바꾸기 버튼
            TransitCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        EndpointRow(
                            label = "출발",
                            value = originPick?.name ?: "지금 위치",
                            sub = if (originPick == null) locationStatus(locating, provisional, myAccuracy, precise) else originPick?.sub,
                            active = editing == Field.ORIGIN,
                            onClick = { editing = Field.ORIGIN; query = "" },
                        )
                        ThinDivider()
                        EndpointRow(
                            label = "도착",
                            value = dest?.name ?: "도착할 곳",
                            sub = dest?.sub,
                            active = editing == Field.DEST,
                            placeholder = dest == null,
                            onClick = { editing = Field.DEST; query = "" },
                        )
                    }
                    IconButton(
                        onClick = {
                            // 출발과 도착을 바꾼다. "지금 위치"도 그대로 자리를 옮긴다.
                            val oldOrigin = originPick ?: DestOption("지금 위치", "내 위치", 0.0, 0.0, CURRENT_NODE)
                            val oldDest = dest
                            originPick = oldDest?.takeIf { it.node != CURRENT_NODE }
                            dest = oldOrigin
                            trips = null
                            editing = null
                        },
                        enabled = dest != null,
                    ) { Icon(Icons.Filled.SwapVert, contentDescription = "출발지와 도착지 바꾸기") }
                }
                if (!precise && hasPermission) {
                    TextButton(onClick = { launcher.launch(LOCATION_PERMISSIONS) }) { Text("정확한 위치 허용하기") }
                }
            }
        }
        if (editing == null && dest != null) {
            item {
                // 버스만 / 지하철만 / 모두
                Segmented(
                    TravelMode.entries.map { it to it.label },
                    mode,
                    onSelect = { mode = it },
                )
            }
            item {
                // 최대 환승 횟수: 고르면 그 안에서만 경로를 찾는다 (이 휴대폰에 기억)
                TransferLimitRow(maxTransfers) { n -> scope.launch { app.settings.setMaxTransfers(n) } }
            }
        }
        if (editing != null) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(30) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "검색어 지우기") }
                    },
                    placeholder = { Text(if (editing == Field.ORIGIN) "출발할 곳 (장소·역·정류장)" else "도착할 곳 (장소·역·정류장)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isBlank() && hasPermission) {
                item {
                    OptionRow(DestOption("지금 위치", locationStatus(locating, provisional, myAccuracy, precise), 0.0, 0.0, CURRENT_NODE)) {
                        pick(DestOption("지금 위치", "내 위치", 0.0, 0.0, CURRENT_NODE))
                    }
                }
            }
            if (BuildConfig.KAKAO_NATIVE_APP_KEY.isNotBlank()) {
                item {
                    OptionRow(DestOption("지도에서 고르기", "지도를 움직여 원하는 곳을 찍어요", 0.0, 0.0, PLACE_NODE)) {
                        mapPickFor = editing
                    }
                }
            }
            val list = if (query.isBlank()) favOptions else options
            if (query.isBlank() && list.isNotEmpty()) item { SectionLabel("즐겨찾기 정류장") }
            if (query.isNotBlank() && list.isEmpty() && placeOptions.isEmpty()) {
                item { Text("맞는 역이나 정류장이 없어요. 장소 이름으로도 찾아봐요.", color = TransitColors.SubInk) }
            }
            // 장소(가게·학교·건물)를 먼저, 역·정류장은 그 아래
            if (query.isNotBlank() && placeOptions.isNotEmpty()) {
                item { SectionLabel("장소") }
                items(placeOptions, key = { "${editing}-place-${it.name}-${it.lat}-${it.lng}" }) { o -> OptionRow(o) { pick(o) } }
                item {
                    Text(
                        "장소는 카카오 장소 검색으로 찾아요. 검색어만 보내고 내 위치는 보내지 않아요.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (query.isNotBlank() && list.isNotEmpty()) item { SectionLabel("역·정류장") }
            items(list, key = { "${editing}-${it.node}" }) { o -> OptionRow(o) { pick(o) } }
            placeNote?.let { item { Text(it, style = MaterialTheme.typography.bodySmall, color = TransitColors.SubInk) } }
        } else {
            when {
                from == null -> item { Text("출발 위치를 찾는 중…", color = TransitColors.SubInk) }
                to == null -> item { Text("도착지를 골라 주세요.", color = TransitColors.SubInk) }
                planning -> item { Text("경로를 찾는 중…", color = TransitColors.SubInk) }
                trips.isNullOrEmpty() -> item {
                    TransitCard {
                        Text(
                            if (maxTransfers < RaptorEngine.MAX_TRANSFERS) "${transferLabel(maxTransfers)}로는 갈 수 있는 경로를 못 찾았어요"
                            else "지금은 갈 수 있는 대중교통 경로를 못 찾았어요",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        if (maxTransfers < RaptorEngine.MAX_TRANSFERS) {
                            TextButton(onClick = { scope.launch { app.settings.setMaxTransfers(maxTransfers + 1) } }) {
                                Text("환승을 ${maxTransfers + 1}번까지 늘려서 찾기")
                            }
                        }
                        Text("운행이 끝났거나, 대전 밖이거나, 정류장에서 너무 멀 수 있어요.", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = { openKakaoRoute(context, to.name, to.lat, to.lng) }) { Text("카카오맵으로 찾기") }
                    }
                }
                else -> {
                    val all = trips!!
                    val liveCount = all.count { it.runningNow }
                    // 카드를 누르지 않아도 고른 경로(처음엔 맨 위)를 지도로 보여 준다.
                    if (BuildConfig.KAKAO_NATIVE_APP_KEY.isNotBlank() && previewMapError == null && previewLines.isNotEmpty()) {
                        item(key = "preview-map") {
                            ExpandableMap(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(16.dp))) { m ->
                                TripMap(
                                    lines = previewLines, onError = { previewMapError = it }, modifier = m,
                                    transfers = previewTrip?.let { DirectionsRepository.transferMarks(it.itinerary, it.network) }.orEmpty(),
                                )
                            }
                        }
                    }
                    // 지금 갈 수 있는 경로를 먼저, 운행이 끝나 지금은 못 타는 경로는 참고로 아래에.
                    if (liveCount == 0) item { NoticeBox("지금은 운행이 끝났어요. 경로와 첫차 시각을 참고하세요.") }
                    if (liveCount > 0) item {
                        Column {
                            SectionLabel("지금 갈 수 있는 경로 · 추천 순")
                            Text(
                                "걸리는 시간에 환승(한 번에 5분)과 걷기를 더 쳐서, 덜 번거롭고 빨리 가는 순서로 보여 줘요.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TransitColors.SubInk,
                            )
                        }
                    }
                    itemsIndexed(all) { i, t ->
                        if (i == liveCount && liveCount > 0) SectionLabel("운행이 끝난 탈것이 있는 경로", modifier = Modifier.padding(bottom = 8.dp))
                        TripCard(
                            t, onClick = { selected = i }, onShowOnMap = { preview = i }, onMap = i == preview,
                            fastestArrive = all.filter { it.runningNow }.minOfOrNull { it.itinerary.arriveSec },
                            recommended = i == 0 && t.runningNow && liveCount > 1,
                        )
                    }
                    item {
                        Text(
                            "버스 시간은 대전시 운행시간표로 계산해요 (시간표가 없는 노선은 배차 간격으로 추정). 첫 버스는 경로를 열면 실시간으로 보여 줘요.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    item { OutlinedButton(onClick = { openKakaoRoute(context, to.name, to.lat, to.lng) }) { Text("카카오맵으로도 보기") } }
                }
            }
        }
    }
}

/** 0 → "환승 없이", 1~2 → "환승 N번까지", 최대 → "환승 제한 없음" */
private fun transferLabel(n: Int): String = when {
    n <= 0 -> "환승 없이"
    n >= RaptorEngine.MAX_TRANSFERS -> "환승 제한 없음"
    else -> "환승 ${n}번까지"
}

/** 최대 환승 횟수 고르기: 제한 없음 / 2번 / 1번 / 환승 없이 */
@Composable
private fun TransferLimitRow(selected: Int, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("최대 환승", style = MaterialTheme.typography.labelMedium, color = TransitColors.SubInk)
        Segmented(
            listOf(RaptorEngine.MAX_TRANSFERS to "제한 없음", 2 to "2번", 1 to "1번", 0 to "환승 없이"),
            selected.coerceIn(0, RaptorEngine.MAX_TRANSFERS),
            onSelect = onSelect,
        )
    }
}

/** 출발·도착 한 줄: 왼쪽에 출발 점 / 도착 핀, 고르는 중이면 바탕색 */
@Composable
private fun EndpointRow(label: String, value: String, sub: String?, active: Boolean, placeholder: Boolean = false, onClick: () -> Unit) {
    val isOrigin = label == "출발"
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "$label 바꾸기", onClick = onClick)
            .background(if (active) TransitColors.PrimarySoft else Color.Transparent)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$label, $value" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            if (isOrigin) Icons.Filled.TripOrigin else Icons.Filled.Place,
            contentDescription = null,
            tint = if (isOrigin) TransitColors.Primary else TransitColors.Urgent,
            modifier = Modifier.size(22.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = if (active) TransitColors.Primary else TransitColors.SubInk)
            Text(
                value,
                fontSize = 17.sp,
                fontWeight = if (placeholder) FontWeight.Normal else FontWeight.Bold,
                color = if (placeholder) TransitColors.SubInk else TransitColors.Ink,
                maxLines = 1,
            )
            if (!sub.isNullOrBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    }
}

@Composable
private fun OptionRow(o: DestOption, onClick: () -> Unit) {
    val isCurrent = o.node == CURRENT_NODE
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(if (isCurrent) TransitColors.PrimarySoft else TransitColors.Surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                when {
                    isCurrent -> Icons.Filled.MyLocation
                    o.sub == "1호선" -> Icons.Filled.Subway
                    else -> Icons.Filled.DirectionsBus
                },
                contentDescription = null,
                tint = when {
                    isCurrent -> TransitColors.Primary
                    o.sub == "1호선" -> TransitColors.Line1
                    else -> TransitColors.SubInk
                },
                modifier = Modifier.size(20.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(o.name, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(o.sub, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun KakaoLinkHint() {
    KakaoLinkContent()
}

private fun clock(sec: Int): String {
    val m = Math.floorMod(sec / 60, 24 * 60)
    return "%02d:%02d".format(m / 60, m % 60)
}

private fun minutes(sec: Int): Int = (sec + 59) / 60

private fun rideLabel(p: Pattern): String = when (p) {
    is Pattern.Bus -> p.name
    is Pattern.Subway -> "1호선"
}

/** 구간 종류별 색·아이콘 (지도 선 색과 같다) */
private data class LegLook(val icon: ImageVector, val color: Color, val soft: Color, val label: String)

@Composable
private fun lookOf(trip: PlannedTrip, leg: Leg): LegLook = when (leg) {
    is Leg.Walk -> LegLook(Icons.AutoMirrored.Filled.DirectionsWalk, TransitColors.SubInk, TransitColors.Track, "걷기")
    is Leg.Ride -> when (val p = trip.network.patterns[leg.pattern]) {
        is Pattern.Bus -> LegLook(Icons.Filled.DirectionsBus, TransitColors.Primary, TransitColors.PrimarySoft, p.name)
        is Pattern.Subway -> LegLook(Icons.Filled.Subway, TransitColors.Line1, TransitColors.Line1Soft, "1호선")
    }
}

/** 경로 후보 카드: 큰 소요 시간·도착 시각, 구간 비율 막대, 구간 순서, 탈것별 운행 상태 */
@Composable
private fun TripCard(
    trip: PlannedTrip,
    onClick: () -> Unit,
    onShowOnMap: () -> Unit,
    onMap: Boolean,
    fastestArrive: Int? = null,
    /** 추천 순 맨 위 경로 ("추천" 표시) */
    recommended: Boolean = false,
) {
    val it = trip.itinerary
    val rides = it.legs.filterIsInstance<Leg.Ride>()
    val chain = it.legs.joinToString(" → ") { leg ->
        when (leg) {
            is Leg.Walk -> "걷기 ${minutes(leg.endSec - leg.startSec)}분"
            is Leg.Ride -> rideLabel(trip.network.patterns[leg.pattern])
        }
    }
    val statusText = rides.zip(trip.statuses).joinToString(", ") { (r, st) -> "${rideLabel(trip.network.patterns[r.pattern])} ${st.text}" }
    val spoken = if (trip.runningNow) "${minutes(it.durationSec)}분, ${clock(it.arriveSec)} 도착, 환승 ${it.transfers}번, $chain, $statusText"
    else "지금은 운행이 끝난 경로, 약 ${minutes(it.durationSec)}분, 환승 ${it.transfers}번, $chain, $statusText"
    TransitCard(
        onClick = onClick,
        // 운행이 끝난 경로는 흐리게 보여 지금 갈 수 있는 경로와 구분한다.
        // 위 지도에 보이는 경로는 파란 테두리
        modifier = Modifier.alpha(if (trip.runningNow) 1f else 0.78f)
            .then(if (onMap) Modifier.border(2.dp, TransitColors.Primary, RoundedCornerShape(20.dp)) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                Text(
                    if (trip.runningNow) "${minutes(it.durationSec)}" else "약 ${minutes(it.durationSec)}",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (trip.runningNow) TransitColors.Ink else TransitColors.SubInk,
                )
                Text("분", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 2.dp, bottom = 3.dp))
                if (trip.runningNow) {
                    Text(
                        "${clock(it.arriveSec)} 도착",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TransitColors.SubInk,
                        modifier = Modifier.padding(start = 10.dp, bottom = 4.dp),
                    )
                    // 가장 빠른 경로와 비교: "가장 빠름" 또는 "+3분"
                    if (fastestArrive != null) {
                        // 화면에 보이는 도착 시각(분)끼리 비교한다. 초 단위로 올림하면 같은 17:45 인데 +1분이 붙었다.
                        val diff = it.arriveSec / 60 - fastestArrive / 60
                        Text(
                            if (diff <= 0) "가장 빠름" else "+${diff}분",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (diff <= 0) TransitColors.Line1 else TransitColors.SubInk,
                            modifier = Modifier.padding(start = 8.dp, bottom = 5.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (diff <= 0) TransitColors.Line1Soft else TransitColors.Track)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            if (!trip.runningNow) Badge("운행 종료", TransitColors.UrgentSoft, TransitColors.UrgentInk)
            IconButton(onClick = onShowOnMap) {
                Icon(
                    Icons.Outlined.Map,
                    contentDescription = if (onMap) "지도에 보이는 경로" else "이 경로를 지도에 보기",
                    tint = if (onMap) TransitColors.Primary else TransitColors.Faint,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (recommended) {
                Text(
                    "추천",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TransitColors.OnPrimary,
                    modifier = Modifier.padding(end = 8.dp).clip(RoundedCornerShape(6.dp))
                        .background(TransitColors.Primary).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Text(
                listOfNotNull(
                    if (rides.isEmpty()) "걷기만" else if (it.transfers == 0) "환승 없음" else "환승 ${it.transfers}번",
                    "걷기 ${minutes(it.walkSec)}분",
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = TransitColors.SubInk,
            )
        }
        ModeBar(trip)
        // 구간 순서: 아이콘 + 이름 + 분
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            it.legs.forEachIndexed { i, leg ->
                if (i > 0) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TransitColors.Faint, modifier = Modifier.size(18.dp))
                LegChip(trip, leg)
            }
        }
        if (rides.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TransitColors.Background).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rides.zip(trip.statuses).forEach { (r, st) -> StatusRow(trip, r, st) }
            }
        }
    }
}

/** 구간마다 걸리는 시간 비율로 칠한 막대. 짧은 구간도 보이도록 최소 폭을 둔다. */
@Composable
private fun ModeBar(trip: PlannedTrip) {
    val legs = trip.itinerary.legs
    Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        legs.forEach { leg ->
            val sec = (leg.endSec - leg.startSec).coerceAtLeast(1)
            Box(Modifier.weight(sec.toFloat().coerceAtLeast(120f)).fillMaxHeight().background(lookOf(trip, leg).color))
        }
    }
}

@Composable
private fun LegChip(trip: PlannedTrip, leg: Leg) {
    val look = lookOf(trip, leg)
    val text = when (leg) {
        is Leg.Walk -> "${minutes(leg.endSec - leg.startSec)}분"
        is Leg.Ride -> look.label
    }
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).background(look.soft).padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(look.icon, contentDescription = null, tint = look.color, modifier = Modifier.size(16.dp))
        Text(text, color = look.color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** 탈것 하나의 지금 운행 상태: 초록 점(운행 중) / 주황 점(운행 종료·운행 전) */
@Composable
private fun StatusRow(trip: PlannedTrip, ride: Leg.Ride, status: LegStatus) {
    val look = lookOf(trip, ride)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (status.running) TransitColors.Line1 else TransitColors.Urgent))
        Text(look.label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = look.color)
        Text(
            status.text,
            fontSize = 14.sp,
            color = if (status.running) TransitColors.Ink else TransitColors.UrgentInk,
        )
    }
}

@Composable
private fun Badge(text: String, bg: Color, fg: Color) {
    Text(
        text,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = 8.dp, vertical = 4.dp),
        color = fg,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
    )
}

/** 경로 하나의 지도와 단계별 안내. 첫 버스는 실시간 도착을 받아 보여 준다. */
@Composable
private fun TripDetail(
    trip: PlannedTrip,
    origin: Pair<Double, Double>?,
    originName: String,
    dest: DestOption,
    onBack: () -> Unit,
    onOpenStop: (String) -> Unit,
) {
    val context = LocalContext.current
    val app = context.transitApp
    val net = trip.network
    val it = trip.itinerary
    var lines by remember { mutableStateOf(emptyList<LegLine>()) }
    var mapError by remember { mutableStateOf<String?>(null) }
    var live by remember { mutableStateOf<String?>(null) }
    val firstBus = it.legs.filterIsInstance<Leg.Ride>().firstOrNull()?.takeIf { net.patterns[it.pattern] is Pattern.Bus }

    LaunchedEffect(trip) {
        lines = app.directions.lines(trip, origin ?: (dest.lat to dest.lng), dest.lat to dest.lng)
    }
    // 첫 버스 실시간: 탈 정류장의 도착 정보에서 같은 노선을 찾는다.
    LaunchedEffect(firstBus) {
        val ride = firstBus ?: return@LaunchedEffect
        val pat = net.patterns[ride.pattern] as Pattern.Bus
        val stopId = net.nodes[pat.nodes[ride.boardIndex]].stopId ?: return@LaunchedEffect
        app.bus.arrivals(stopId).onSuccess { data ->
            val a = data.arrivals.filter { it.routeId == pat.routeId }.minByOrNull { it.seconds ?: Int.MAX_VALUE }
            val now = LocalDateTime.now()
            live = if (a == null) "실시간: 지금 오는 ${pat.name}번이 없어요"
            else {
                val route = app.busNetwork.route(pat.routeId)
                "실시간: " + busArrivalText(a, route, app.timetables.dayTypeFor(now).key, now.hour * 60 + now.minute).spoken
            }
        }.onFailure { live = "실시간 정보를 못 불러왔어요" }
    }

    LazyColumn(
        Modifier.fillMaxSize().background(TransitColors.Background),
        contentPadding = PaddingValues(start = 12.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            // 출발·도착 이름이 길면 한 줄에 다 안 들어가 잘렸다. 두 줄로 나누고, 그래도 길면 줄을 바꿔 다 보인다.
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "경로 목록으로") }
                Column(
                    Modifier.weight(1f).padding(start = 4.dp)
                        .semantics(mergeDescendants = true) { contentDescription = "$originName 에서 ${dest.name} 까지" },
                ) {
                    Text(originName, style = MaterialTheme.typography.bodyMedium, color = TransitColors.SubInk)
                    Text("→ ${dest.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            // 요약 카드: 큰 시간, 도착, 환승·걷기, 구간 막대
            Column(Modifier.padding(start = 8.dp)) {
                TransitCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                            Text(
                                if (trip.runningNow) "${minutes(it.durationSec)}" else "약 ${minutes(it.durationSec)}",
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text("분", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 2.dp, bottom = 4.dp))
                            if (trip.runningNow) {
                                Text("${clock(it.arriveSec)} 도착", color = TransitColors.SubInk, modifier = Modifier.padding(start = 10.dp, bottom = 5.dp))
                            }
                        }
                        if (!trip.runningNow) Badge("운행 종료", TransitColors.UrgentSoft, TransitColors.UrgentInk)
                    }
                    Text(
                        listOf(if (it.transfers == 0) "환승 없음" else "환승 ${it.transfers}번", "걷기 ${minutes(it.walkSec)}분").joinToString(" · "),
                        color = TransitColors.SubInk,
                    )
                    ModeBar(trip)
                }
            }
        }
        if (BuildConfig.KAKAO_NATIVE_APP_KEY.isNotBlank() && mapError == null && lines.isNotEmpty()) {
            item {
                ExpandableMap(Modifier.padding(start = 8.dp).fillMaxWidth().height(260.dp).clip(RoundedCornerShape(16.dp))) { m ->
                    TripMap(lines = lines, onError = { mapError = it }, modifier = m, transfers = DirectionsRepository.transferMarks(trip.itinerary, trip.network))
                }
            }
        }
        item {
            // 단계별 안내: 왼쪽에 구간 색 세로선이 이어진다.
            Column(Modifier.padding(start = 8.dp)) {
                TransitCard {
                    it.legs.forEachIndexed { i, leg ->
                        StepRow(
                            trip, leg,
                            isFirstBus = leg == firstBus, live = live, dest = dest, originName = originName,
                            isLast = i == it.legs.lastIndex, onOpenStop = onOpenStop,
                        )
                    }
                    // 도착 지점
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Place, contentDescription = null, tint = TransitColors.Urgent, modifier = Modifier.size(24.dp))
                        }
                        Text(
                            "${dest.name} 도착" + if (trip.runningNow) " · ${clock(it.arriveSec)}" else "",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
        }
        item {
            Text(
                "걷는 시간: 갈아탈 때는 실제 보행로, 출발·도착 구간은 직선거리로 추정해요. 버스 시간은 배차 간격 기준 추정이에요.\n" +
                    "보행로·역 위치 © OpenStreetMap 기여자",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        item {
            OutlinedButton(onClick = { openKakaoRoute(context, dest.name, dest.lat, dest.lng) }, modifier = Modifier.padding(start = 8.dp)) {
                Text("카카오맵으로도 보기")
            }
        }
    }
}

@Composable
private fun StepRow(
    trip: PlannedTrip,
    leg: Leg,
    isFirstBus: Boolean,
    live: String?,
    dest: DestOption,
    originName: String,
    isLast: Boolean,
    onOpenStop: (String) -> Unit,
) {
    val net = trip.network
    val look = lookOf(trip, leg)
    when (leg) {
        is Leg.Walk -> {
            val from = leg.from?.let { net.nodes[it].name } ?: originName
            val to = leg.to?.let { net.nodes[it].name } ?: dest.name
            Step(
                look = look,
                time = if (trip.runningNow) clock(leg.startSec) else null,
                title = "${from}에서 걷기 ${minutes(leg.endSec - leg.startSec)}분",
                lines = listOf("${to}까지 · " + if (leg.onStreets) "실제 보행로 기준" else "직선거리 기준 추정"),
                dashed = true,
            )
        }
        is Leg.Ride -> {
            val pat = net.patterns[leg.pattern]
            val board = net.nodes[pat.nodes[leg.boardIndex]]
            val alight = net.nodes[pat.nodes[leg.alightIndex]]
            val count = leg.alightIndex - leg.boardIndex
            val wait = minutes(leg.startSec - leg.readySec)
            val rideNo = trip.itinerary.legs.filterIsInstance<Leg.Ride>().indexOf(leg)
            val status = trip.statuses.getOrNull(rideNo)
            when (pat) {
                is Pattern.Bus -> Step(
                    look = look,
                    time = if (trip.runningNow) clock(leg.startSec) else null,
                    title = "${board.name}에서 ${pat.name}번 타기",
                    status = status,
                    lines = listOfNotNull(
                        "${count}정거장 · ${alight.name}에서 내리기" + if (trip.runningNow) " (${clock(leg.endSec)})" else "",
                        if (trip.runningNow) "기다림 약 ${wait}분 · 배차 간격 기준 예상" else "약 ${minutes(leg.endSec - leg.startSec)}분 탑승",
                    ),
                    highlight = if (isFirstBus && status?.running != false) live ?: "실시간 정보 불러오는 중…" else null,
                    onClick = board.stopId?.let { id -> { onOpenStop(id) } },
                )
                is Pattern.Subway -> Step(
                    look = look,
                    time = if (trip.runningNow) clock(leg.startSec) else null,
                    title = "${board.name}에서 ${pat.name.removePrefix("1호선 ")} 타기",
                    status = status,
                    lines = listOf(
                        "${count}개 역 · ${alight.name}에서 내리기" + if (trip.runningNow) " (${clock(leg.endSec)})" else "",
                        if (trip.runningNow) "시간표 열차 · 기다림 ${wait}분" else "약 ${minutes(leg.endSec - leg.startSec)}분 탑승",
                    ),
                )
            }
        }
    }
}

/**
 * 단계 한 칸: 왼쪽 원 아이콘과 그 아래로 이어지는 구간 색 세로선, 오른쪽에 시각·제목·설명.
 * [status] 는 운행 상태 줄(점 색으로 운행 중/종료 구분), [highlight] 는 실시간 정보처럼 눈에 띄게 보일 줄.
 */
@Composable
private fun Step(
    look: LegLook,
    time: String?,
    title: String,
    lines: List<String>,
    status: LegStatus? = null,
    highlight: String? = null,
    dashed: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min)
            .then(if (onClick != null) Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.width(32.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(look.soft), contentAlignment = Alignment.Center) {
                Icon(look.icon, contentDescription = null, tint = look.color, modifier = Modifier.size(18.dp))
            }
            // 구간 선: 걷기는 점선 느낌으로 얇게, 탈것은 굵게
            Box(
                Modifier.width(if (dashed) 2.dp else 5.dp).weight(1f).padding(vertical = 2.dp)
                    .clip(RoundedCornerShape(3.dp)).background(if (dashed) look.color.copy(alpha = 0.45f) else look.color),
            )
        }
        Column(Modifier.weight(1f).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (time != null) Text(time, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TransitColors.SubInk)
                if (look.label != "걷기") Badge(look.label, look.soft, look.color)
            }
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            status?.let { st ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (st.running) TransitColors.Line1 else TransitColors.Urgent))
                    Text(st.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (st.running) TransitColors.Ink else TransitColors.UrgentInk)
                }
            }
            highlight?.let {
                Text(
                    it,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(TransitColors.PrimarySoft).padding(horizontal = 8.dp, vertical = 4.dp),
                    color = TransitColors.Primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = TransitColors.SubInk) }
        }
    }
}
