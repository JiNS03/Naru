package com.daejeontransit.app.ui.screens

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

/** 도착지 후보 (지하철역 또는 버스 정류장) */
private data class DestOption(val name: String, val sub: String, val lat: Double, val lng: Double, val node: Int)

/** 출발·도착 중 지금 고르고 있는 칸 */
private enum class Field { ORIGIN, DEST }

/** "지금 위치"를 출발·도착 후보로 쓸 때의 노드 번호 (망에 없는 지점) */
private const val CURRENT_NODE = -1

/**
 * 앱 안 길찾기: 출발지(기본은 지금 위치)에서 도착지까지 버스·지하철 경로 후보를 보여 준다.
 * 계산은 기기 안에서 하고(위치를 서버로 보내지 않음), 첫 버스만 프록시에서 실시간 도착을 받아 보정한다.
 */
@Composable
fun TripPlannerContent(onOpenStop: (String) -> Unit) {
    val context = LocalContext.current
    val app = context.transitApp
    var query by rememberSaveable { mutableStateOf("") }
    var options by remember { mutableStateOf(emptyList<DestOption>()) }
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
    var planning by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var ready by remember { mutableStateOf<Boolean?>(null) }
    var locateTick by remember { mutableStateOf(0) }
    val favorites by app.favorites.favorites.collectAsState(initial = emptyList())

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

    // 실제 출발·도착 지점. "지금 위치"는 받은 좌표로 바꿔 넣는다.
    val from: DestOption? = originPick ?: currentOption()
    val to: DestOption? = dest?.let { if (it.node == CURRENT_NODE) currentOption() else it }

    // 출발·도착이 정해지면 경로를 계산한다. 지금 위치는 30m 정도 움직였을 때만 다시 계산한다.
    fun keyOf(o: DestOption?): String? = o?.let {
        if (it.node == CURRENT_NODE) "cur:${(it.lat * 3000).toInt()},${(it.lng * 3000).toInt()}" else "n:${it.node}"
    }
    LaunchedEffect(keyOf(from), keyOf(to)) {
        val o = from ?: return@LaunchedEffect
        val d = to ?: return@LaunchedEffect
        if (o.node != CURRENT_NODE && o.node == d.node) { trips = emptyList(); return@LaunchedEffect }
        planning = true
        selected = null
        trips = app.directions.plan(
            Place(o.lat, o.lng, o.name, o.node.takeIf { it >= 0 }),
            Place(d.lat, d.lng, d.name, d.node.takeIf { it >= 0 }),
            LocalDateTime.now(),
        )
        planning = false
    }

    fun pick(o: DestOption) {
        val wasOrigin = editing == Field.ORIGIN
        if (wasOrigin) originPick = o.takeIf { it.node != CURRENT_NODE } else dest = o
        query = ""
        trips = null
        editing = if (wasOrigin && dest == null) Field.DEST else null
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
                            value = dest?.name ?: "도착할 역이나 정류장",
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
        if (editing != null) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(30) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "검색어 지우기") }
                    },
                    placeholder = { Text(if (editing == Field.ORIGIN) "출발할 역이나 정류장" else "도착할 역이나 정류장") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isBlank() && hasPermission) {
                item {
                    OptionRow(DestOption("지금 위치", "내 위치 (${locationStatus(locating, provisional, myAccuracy, precise)})", 0.0, 0.0, CURRENT_NODE)) {
                        pick(DestOption("지금 위치", "내 위치", 0.0, 0.0, CURRENT_NODE))
                    }
                }
            }
            val list = if (query.isBlank()) favOptions else options
            if (query.isBlank() && list.isNotEmpty()) item { SectionLabel("즐겨찾기 정류장") }
            if (query.isNotBlank() && list.isEmpty()) item { Text("맞는 역이나 정류장이 없어요.", color = TransitColors.SubInk) }
            items(list, key = { "${editing}-${it.node}" }) { o -> OptionRow(o) { pick(o) } }
        } else {
            when {
                from == null -> item { Text("출발 위치를 찾는 중…", color = TransitColors.SubInk) }
                to == null -> item { Text("도착지를 골라 주세요.", color = TransitColors.SubInk) }
                planning -> item { Text("경로를 찾는 중…", color = TransitColors.SubInk) }
                trips.isNullOrEmpty() -> item {
                    TransitCard {
                        Text("지금은 갈 수 있는 대중교통 경로를 못 찾았어요", style = MaterialTheme.typography.titleSmall)
                        Text("운행이 끝났거나, 대전 밖이거나, 정류장에서 너무 멀 수 있어요.", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = { openKakaoRoute(context, to.name, to.lat, to.lng) }) { Text("카카오맵으로 찾기") }
                    }
                }
                else -> {
                    itemsIndexed(trips!!) { i, t -> TripCard(t, onClick = { selected = i }) }
                    item {
                        Text(
                            "버스 시간은 배차 간격으로 추정해요. 첫 버스는 경로를 열면 실시간으로 보여 줘요.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    item { OutlinedButton(onClick = { openKakaoRoute(context, to.name, to.lat, to.lng) }) { Text("카카오맵으로도 보기") } }
                }
            }
        }
    }
}

@Composable
private fun EndpointRow(label: String, value: String, sub: String?, active: Boolean, placeholder: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .background(if (active) TransitColors.PrimarySoft else Color.Transparent).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (active) TransitColors.Primary else TransitColors.SubInk)
        Column(Modifier.weight(1f)) {
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (placeholder) TransitColors.SubInk else TransitColors.Ink)
            if (!sub.isNullOrBlank()) Text(sub, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun OptionRow(o: DestOption, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)) {
        Text(o.name, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(o.sub, style = MaterialTheme.typography.bodySmall)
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

/** 경로 후보 카드: 총 시간, 도착 시각, 환승·걷기, 탈것 순서 */
@Composable
private fun TripCard(trip: PlannedTrip, onClick: () -> Unit) {
    val it = trip.itinerary
    val rides = it.legs.filterIsInstance<Leg.Ride>()
    val chain = it.legs.joinToString(" → ") { leg ->
        when (leg) {
            is Leg.Walk -> "걷기 ${minutes(leg.endSec - leg.startSec)}분"
            is Leg.Ride -> rideLabel(trip.network.patterns[leg.pattern])
        }
    }
    val spoken = "${minutes(it.durationSec)}분, ${clock(it.arriveSec)} 도착, 환승 ${it.transfers}번, $chain"
    TransitCard(onClick = onClick, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = spoken }) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${minutes(it.durationSec)}분", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("  ${clock(it.arriveSec)} 도착", style = MaterialTheme.typography.bodyMedium, color = TransitColors.SubInk)
        }
        Text(
            listOfNotNull(
                if (rides.isEmpty()) "걷기만" else "환승 ${it.transfers}번",
                "걷기 ${minutes(it.walkSec)}분",
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            it.legs.forEach { leg -> LegChip(trip, leg) }
        }
    }
}

@Composable
private fun LegChip(trip: PlannedTrip, leg: Leg) {
    val (text, bg, fg) = when (leg) {
        is Leg.Walk -> Triple("걷기 ${minutes(leg.endSec - leg.startSec)}", TransitColors.Background, TransitColors.SubInk)
        is Leg.Ride -> when (val p = trip.network.patterns[leg.pattern]) {
            is Pattern.Bus -> Triple(p.name, TransitColors.PrimarySoft, TransitColors.Primary)
            is Pattern.Subway -> Triple("1호선", TransitColors.Line1Soft, TransitColors.Line1)
        }
    }
    Text(
        text,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = 8.dp, vertical = 4.dp),
        color = fg,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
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
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "경로 목록으로") }
                Column {
                    Text("${minutes(it.durationSec)}분 · ${clock(it.arriveSec)} 도착", style = MaterialTheme.typography.titleMedium)
                    Text("$originName → ${dest.name} · 환승 ${it.transfers}번 · 걷기 ${minutes(it.walkSec)}분", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (BuildConfig.KAKAO_NATIVE_APP_KEY.isNotBlank() && mapError == null && lines.isNotEmpty()) {
            item {
                TripMap(
                    lines = lines,
                    onError = { mapError = it },
                    modifier = Modifier.padding(start = 8.dp).fillMaxWidth().height(240.dp).clip(RoundedCornerShape(16.dp)),
                )
            }
        }
        item {
            Column(Modifier.padding(start = 8.dp)) {
                it.legs.forEachIndexed { i, leg ->
                    StepRow(trip, leg, isFirstBus = leg == firstBus, live = live, dest = dest, originName = originName, onOpenStop = onOpenStop)
                    if (i < it.legs.lastIndex) ThinDivider()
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
private fun StepRow(trip: PlannedTrip, leg: Leg, isFirstBus: Boolean, live: String?, dest: DestOption, originName: String, onOpenStop: (String) -> Unit) {
    val net = trip.network
    when (leg) {
        is Leg.Walk -> {
            val from = leg.from?.let { net.nodes[it].name } ?: originName
            val to = leg.to?.let { net.nodes[it].name } ?: dest.name
            Step(
                badge = "걷기",
                badgeBg = TransitColors.Background,
                badgeFg = TransitColors.SubInk,
                title = "$to 까지 걷기 ${minutes(leg.endSec - leg.startSec)}분",
                lines = listOf(
                    "$from 에서 출발 · ${clock(leg.startSec)}",
                    if (leg.onStreets) "실제 보행로 기준" else "직선거리 기준 추정",
                ),
            )
        }
        is Leg.Ride -> {
            val pat = net.patterns[leg.pattern]
            val board = net.nodes[pat.nodes[leg.boardIndex]]
            val alight = net.nodes[pat.nodes[leg.alightIndex]]
            val count = leg.alightIndex - leg.boardIndex
            val wait = minutes(leg.startSec - leg.readySec)
            when (pat) {
                is Pattern.Bus -> Step(
                    badge = pat.name,
                    badgeBg = TransitColors.PrimarySoft,
                    badgeFg = TransitColors.Primary,
                    title = "${board.name} 에서 ${pat.name}번 타기",
                    lines = listOfNotNull(
                        "${count}정거장 · ${alight.name} 에서 내리기 · ${clock(leg.endSec)} 도착 예상",
                        "탑승 ${clock(leg.startSec)} 예상 (기다림 약 ${wait}분, 배차 간격 기준)",
                        if (isFirstBus) live ?: "실시간 정보 불러오는 중…" else null,
                    ),
                    onClick = board.stopId?.let { id -> { onOpenStop(id) } },
                )
                is Pattern.Subway -> Step(
                    badge = "1호선",
                    badgeBg = TransitColors.Line1Soft,
                    badgeFg = TransitColors.Line1,
                    title = "${board.name} 에서 ${pat.name.removePrefix("1호선 ")} 타기",
                    lines = listOf(
                        "${count}개 역 · ${alight.name} 에서 내리기 · ${clock(leg.endSec)} 도착",
                        "${clock(leg.startSec)} 출발 (시간표) · 기다림 ${wait}분",
                    ),
                )
            }
        }
    }
}

@Composable
private fun Step(badge: String, badgeBg: Color, badgeFg: Color, title: String, lines: List<String>, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.clip(RoundedCornerShape(8.dp)).background(badgeBg).padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text(badge, color = badgeFg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
