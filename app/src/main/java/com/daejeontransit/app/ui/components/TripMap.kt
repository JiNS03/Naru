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
import com.daejeontransit.app.data.directions.TransferMark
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
fun TripMap(
    lines: List<LegLine>,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** 환승 지점 표시 ("환승 1 · 대전역 → 911") */
    transfers: List<TransferMark> = emptyList(),
) {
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

    val ink = TransitColors.Ink.toArgb()

    LaunchedEffect(kakaoMap, lines, transfers) {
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
            // 환승 지점: 점 + 말풍선 글 ("환승 1 · 대전역 → 911"). 다음 탈것 색 테두리.
            transfers.forEach { t ->
                val color = if (t.subway) subway else bus
                layer.addLabel(
                    LabelOptions.from(LatLng.from(t.lat, t.lng)).setStyles(
                        LabelStyles.from(LabelStyle.from(transferPin(t.label, color, surface, ink, density)).setAnchorPoint(0.5f, 1f).setApplyDpScale(false)),
                    ),
                )
            }
        }
        if (all.size >= 2) {
            map.moveCamera(CameraUpdateFactory.fitMapPoints(all.map { LatLng.from(it.first, it.second) }.toTypedArray(), (40 * density).toInt()))
        }
    }

    AndroidView(factory = { TouchHoldFrame(it, mapView) }, modifier = modifier)
}

/** 환승 말풍선: 둥근 상자에 글, 아래 꼬리 끝에 점. 꼬리 끝이 환승 지점에 오도록 아래 가운데를 기준점으로 쓴다. */
private fun transferPin(text: String, color: Int, surface: Int, ink: Int, density: Float): Bitmap {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 13f * density
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        this.color = ink
    }
    val padH = 10f * density
    val boxH = 28f * density
    val tail = 8f * density
    val dotR = 5f * density
    val w = (paint.measureText(text) + padH * 2).coerceAtLeast(40f * density)
    val h = boxH + tail + dotR * 2
    val bmp = Bitmap.createBitmap(w.toInt() + 2, h.toInt() + 2, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val stroke = 2f * density
    val box = android.graphics.RectF(stroke, stroke, w - stroke, boxH)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    // 꼬리 선
    p.color = color
    p.strokeWidth = stroke
    c.drawLine(w / 2, boxH, w / 2, boxH + tail, p)
    // 상자: 바탕 + 테두리
    p.style = Paint.Style.FILL
    p.color = surface
    c.drawRoundRect(box, boxH / 2, boxH / 2, p)
    p.style = Paint.Style.STROKE
    p.color = color
    c.drawRoundRect(box, boxH / 2, boxH / 2, p)
    // 지점 점
    p.style = Paint.Style.FILL
    c.drawCircle(w / 2, boxH + tail + dotR, dotR, p)
    p.color = surface
    c.drawCircle(w / 2, boxH + tail + dotR, dotR - stroke, p)
    // 글
    val fm = paint.fontMetrics
    c.drawText(text, padH, box.centerY() - (fm.ascent + fm.descent) / 2, paint)
    return bmp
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
