package com.daejeontransit.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.daejeontransit.app.data.bus.BusStop
import com.daejeontransit.app.ui.theme.TransitColors
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.KakaoMapReadyCallback
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.MapLifeCycleCallback
import com.kakao.vectormap.MapView
import com.kakao.vectormap.camera.CameraUpdateFactory
import com.kakao.vectormap.label.LabelOptions
import com.kakao.vectormap.label.LabelStyle
import com.kakao.vectormap.label.LabelStyles
import com.kakao.vectormap.label.LabelTextBuilder
import com.kakao.vectormap.shape.DotPoints
import com.kakao.vectormap.shape.PolygonOptions
import com.kakao.vectormap.shape.PolygonStyles

/**
 * 내 위치, 찾는 반경, 가까운 정류장을 카카오맵에 보여 준다.
 * 지도 그림을 받을 때 카카오 서버가 보이는 지역을 알게 된다 (README 보안 메모 참고).
 * 정류장 표시를 누르면 [onStopClick].
 */
@Composable
fun NearbyMap(
    lat: Double,
    lng: Double,
    radiusMeters: Int,
    stops: List<BusStop>,
    onStopClick: (BusStop) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val lifecycleOwner = LocalLifecycleOwner.current
    var kakaoMap by remember { mutableStateOf<KakaoMap?>(null) }
    val currentOnClick by rememberUpdatedState(onStopClick)
    val currentOnError by rememberUpdatedState(onError)

    val primary = TransitColors.Primary.toArgb()
    val urgent = TransitColors.Urgent.toArgb()
    val surface = TransitColors.Surface.toArgb()
    val ink = TransitColors.Ink.toArgb()

    val mapView = remember {
        MapView(context).apply {
            start(
                object : MapLifeCycleCallback() {
                    override fun onMapDestroy() { kakaoMap = null }
                    override fun onMapError(error: Exception) {
                        Log.w("NearbyMap", "카카오맵 오류", error)
                        currentOnError("지도를 불러오지 못했어요. 앱 키와 키 해시 등록을 확인해 주세요.")
                    }
                },
                object : KakaoMapReadyCallback() {
                    override fun onMapReady(map: KakaoMap) {
                        map.setOnLabelClickListener { _, _, label ->
                            (label.tag as? BusStop)?.let { currentOnClick(it) }
                            true
                        }
                        kakaoMap = map
                    }
                    override fun getPosition(): LatLng = LatLng.from(lat, lng)
                    override fun getZoomLevel(): Int = zoomFor(radiusMeters)
                },
            )
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.resume()
                Lifecycle.Event.ON_PAUSE -> mapView.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.finish()
        }
    }

    // 위치·반경·정류장이 바뀌면 다시 그린다.
    LaunchedEffect(kakaoMap, lat, lng, radiusMeters, stops) {
        val map = kakaoMap ?: return@LaunchedEffect
        val center = LatLng.from(lat, lng)
        map.shapeManager?.layer?.let { layer ->
            layer.removeAll()
            val fill = (primary and 0x00FFFFFF) or (0x22 shl 24)
            layer.addPolygon(PolygonOptions.from(DotPoints.fromCircle(center, radiusMeters.toFloat()), PolygonStyles.from(fill, 2f * density, primary)))
        }
        map.labelManager?.layer?.let { layer ->
            layer.removeAll()
            // SDK는 기본으로 크기에 화면 밀도를 한 번 더 곱한다. 여기서는 픽셀로 직접 계산하므로 끈다.
            // 넓게 볼 때는 점만, 확대 수준 NAME_ZOOM 이상에서만 이름을 보여 줘서 지도를 가리지 않게 한다.
            val stopDot = dot((12 * density).toInt(), primary, surface, density)
            val stopStyle = LabelStyles.from(
                LabelStyle.from(stopDot).setApplyDpScale(false),
                LabelStyle.from(stopDot).setApplyDpScale(false)
                    .setTextStyles((11 * density).toInt(), ink, (2 * density).toInt(), surface)
                    .setZoomLevel(NAME_ZOOM),
            )
            stops.forEach { s ->
                val sLat = s.lat ?: return@forEach
                val sLng = s.lng ?: return@forEach
                layer.addLabel(
                    LabelOptions.from(LatLng.from(sLat, sLng))
                        .setStyles(stopStyle)
                        .setTexts(LabelTextBuilder().setTexts(s.name))
                        .setClickable(true)
                        .setTag(s),
                )
            }
            layer.addLabel(
                LabelOptions.from(center)
                    .setStyles(LabelStyles.from(LabelStyle.from(dot((16 * density).toInt(), urgent, surface, density)).setApplyDpScale(false)))
                    .setRank(1_000),
            )
        }
        map.moveCamera(CameraUpdateFactory.newCenterPosition(center, zoomFor(radiusMeters)))
    }

    AndroidView(factory = { TouchHoldFrame(it, mapView) }, modifier = modifier)
}

/** 이 확대 수준부터 정류장 이름을 보여 준다. */
private const val NAME_ZOOM = 17

/** 반경이 화면에 들어오도록 대략 맞춘 확대 수준. */
private fun zoomFor(radiusMeters: Int): Int = when {
    radiusMeters <= 150 -> 17
    radiusMeters <= 300 -> 16
    radiusMeters <= 600 -> 15
    radiusMeters <= 1200 -> 14
    else -> 13
}

/** 테두리가 있는 동그란 표시. */
private fun dot(sizePx: Int, fill: Int, stroke: Int, density: Float): Bitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val r = sizePx / 2f
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = stroke
    c.drawCircle(r, r, r, p)
    p.color = fill
    c.drawCircle(r, r, r - 2.5f * density, p)
    return bmp
}
