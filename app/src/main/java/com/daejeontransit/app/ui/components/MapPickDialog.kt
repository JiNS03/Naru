package com.daejeontransit.app.ui.components

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.daejeontransit.app.data.directions.PlaceSearch
import com.daejeontransit.app.ui.theme.TransitColors
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.KakaoMapReadyCallback
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.MapLifeCycleCallback
import com.kakao.vectormap.MapView

/**
 * 지도에서 도착지(또는 출발지) 고르기. 지도를 움직여 가운데 핀을 원하는 곳에 두고 '이 위치로'를 누른다.
 * 서버에 묻지 않는다 (좌표는 휴대폰 안에서만 쓴다). 대전 밖이면 고를 수 없다.
 */
@Composable
fun MapPickDialog(
    startLat: Double,
    startLng: Double,
    title: String,
    onPick: (lat: Double, lng: Double) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var kakaoMap by remember { mutableStateOf<KakaoMap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var outside by remember { mutableStateOf(false) }

    val mapView = remember {
        MapView(context).apply {
            start(
                object : MapLifeCycleCallback() {
                    override fun onMapDestroy() { kakaoMap = null }
                    override fun onMapError(e: Exception) {
                        Log.w("MapPick", "카카오맵 오류", e)
                        error = "지도를 불러오지 못했어요."
                    }
                },
                object : KakaoMapReadyCallback() {
                    override fun onMapReady(map: KakaoMap) {
                        kakaoMap = map
                        map.setOnCameraMoveEndListener { m, pos, _ ->
                            outside = !PlaceSearch.inDaejeon(pos.position.latitude, pos.position.longitude)
                        }
                    }
                    override fun getPosition(): LatLng = LatLng.from(startLat, startLng)
                    override fun getZoomLevel(): Int = 15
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(TransitColors.Surface)) {
            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
            // 가운데 핀 (핀 끝이 정확히 가운데에 오도록 아이콘 높이 절반만큼 올린다)
            Icon(
                Icons.Filled.Place,
                contentDescription = null,
                tint = TransitColors.Urgent,
                modifier = Modifier.align(Alignment.Center).size(44.dp).offset(y = (-22).dp),
            )
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp)
                    .clip(RoundedCornerShape(14.dp)).background(TransitColors.Surface).padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text("지도를 움직여 핀을 원하는 곳에 두세요", style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "닫기") }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val msg = error ?: if (outside) "대전 안에서만 고를 수 있어요" else null
                msg?.let {
                    Text(
                        it,
                        color = TransitColors.UrgentInk,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(TransitColors.Surface).padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Button(
                    onClick = {
                        val pos = kakaoMap?.cameraPosition?.position ?: return@Button
                        if (PlaceSearch.inDaejeon(pos.latitude, pos.longitude)) onPick(pos.latitude, pos.longitude) else outside = true
                    },
                    enabled = kakaoMap != null && !outside,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("이 위치로") }
            }
        }
    }
}
