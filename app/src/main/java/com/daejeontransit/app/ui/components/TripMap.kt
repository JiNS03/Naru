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
import com.daejeontransit.app.data.directions.LegLine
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
import com.kakao.vectormap.shape.MapPoints
import com.kakao.vectormap.shape.PolylineOptions
import com.kakao.vectormap.shape.PolylineStyles

/**
 * 길찾기 결과 경로를 카카오맵에 선으로 그린다.
 * 걷기는 회색 가는 선, 버스는 파란 굵은 선(실제 주행 경로), 지하철은 1호선 초록 굵은 선.
 */
@Composable
fun TripMap(lines: List<LegLine>, onError: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val lifecycleOwner = LocalLifecycleOwner.current
    var kakaoMap by remember { mutableStateOf<KakaoMap?>(null) }
    val currentOnError by rememberUpdatedState(onError)
    val all = lines.flatMap { it.points }
    val start = all.firstOrNull()

    val walk = TransitColors.SubInk.toArgb()
    val bus = TransitColors.Primary.toArgb()
    val subway = TransitColors.Line1.toArgb()
    val surface = TransitColors.Surface.toArgb()
    val urgent = TransitColors.Urgent.toArgb()

    val mapView = remember {
        MapView(context).apply {
            start(
                object : MapLifeCycleCallback() {
                    override fun onMapDestroy() { kakaoMap = null }
                    override fun onMapError(error: Exception) {
                        Log.w("TripMap", "카카오맵 오류", error)
                        currentOnError("지도를 불러오지 못했어요.")
                    }
                },
                object : KakaoMapReadyCallback() {
                    override fun onMapReady(map: KakaoMap) { kakaoMap = map }
                    override fun getPosition(): LatLng = start?.let { LatLng.from(it.first, it.second) } ?: LatLng.from(36.3504, 127.3845)
                    override fun getZoomLevel(): Int = 14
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

    LaunchedEffect(kakaoMap, lines) {
        val map = kakaoMap ?: return@LaunchedEffect
        map.shapeManager?.layer?.let { layer ->
            layer.removeAll()
            for (line in lines) {
                if (line.points.size < 2) continue
                val pts = MapPoints.fromLatLng(line.points.map { LatLng.from(it.first, it.second) })
                val (width, color) = when (line.kind) {
                    LegLine.Kind.WALK -> 3f * density to walk
                    LegLine.Kind.BUS -> 6f * density to bus
                    LegLine.Kind.SUBWAY -> 6f * density to subway
                }
                layer.addPolyline(PolylineOptions.from(pts, PolylineStyles.from(width, color)))
            }
        }
        map.labelManager?.layer?.let { layer ->
            layer.removeAll()
            // 출발은 파랑, 도착은 주황 (출발·도착 칸 아이콘과 같은 색)
            all.firstOrNull()?.let { (lat, lng) ->
                layer.addLabel(LabelOptions.from(LatLng.from(lat, lng)).setStyles(LabelStyles.from(LabelStyle.from(dot((16 * density).toInt(), bus, surface, density)).setApplyDpScale(false))))
            }
            all.lastOrNull()?.let { (lat, lng) ->
                layer.addLabel(LabelOptions.from(LatLng.from(lat, lng)).setStyles(LabelStyles.from(LabelStyle.from(dot((18 * density).toInt(), urgent, surface, density)).setApplyDpScale(false))))
            }
        }
        if (all.size >= 2) {
            map.moveCamera(CameraUpdateFactory.fitMapPoints(all.map { LatLng.from(it.first, it.second) }.toTypedArray(), (40 * density).toInt()))
        }
    }

    AndroidView(factory = { TouchHoldFrame(it, mapView) }, modifier = modifier)
}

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
