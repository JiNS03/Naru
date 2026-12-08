package com.daejeontransit.app.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.daejeontransit.app.ui.theme.TransitColors

/**
 * 지도를 감싸서 오른쪽 위 "크게 보기" 버튼을 달고, 누르면 전체 화면으로 같은 지도를 다시 그린다.
 * [map] 은 두 번(작은 지도, 전체 화면) 불릴 수 있으니 상태를 안에 두지 않는다.
 */
@Composable
fun ExpandableMap(modifier: Modifier = Modifier, map: @Composable BoxScope.(Modifier) -> Unit) {
    var full by remember { mutableStateOf(false) }
    Box(modifier) {
        map(Modifier.fillMaxSize())
        MapButton(Icons.Filled.Fullscreen, "지도 크게 보기", Modifier.align(Alignment.TopEnd).padding(8.dp)) { full = true }
    }
    if (full) {
        Dialog(
            onDismissRequest = { full = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            Box(Modifier.fillMaxSize().background(TransitColors.Background)) {
                map(Modifier.fillMaxSize())
                MapButton(Icons.Filled.Close, "지도 닫기", Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp)) { full = false }
            }
        }
    }
}

@Composable
private fun MapButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(40.dp).shadow(2.dp, CircleShape).clip(CircleShape).background(TransitColors.Surface),
        ) { Icon(icon, contentDescription = label, tint = TransitColors.Ink) }
    }
}

/**
 * 지도 뷰를 감싸는 틀. 지도를 손가락으로 움직이는 동안 바깥 스크롤 목록이 터치를 가로채지 않게 한다.
 * (목록 안의 지도를 끌면 화면이 같이 내려가던 문제)
 */
@SuppressLint("ViewConstructor")
class TouchHoldFrame(context: Context, child: View) : FrameLayout(context) {
    init {
        (child.parent as? android.view.ViewGroup)?.removeView(child)
        addView(child, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> parent?.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> parent?.requestDisallowInterceptTouchEvent(false)
        }
        return super.dispatchTouchEvent(ev)
    }
}
