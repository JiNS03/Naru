package com.daejeontransit.app.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.daejeontransit.app.ui.theme.TransitColors
import kotlinx.coroutines.launch

/**
 * 아래에서 올라오는 시트. 뒤로 가기를 누르면 그 자리에서 사라지지 않고 아래로 미끄러져 내려간 뒤 닫힌다.
 * (기본 시트는 뒤로 가기 때 [onDismiss] 를 바로 불러 시트가 순간 사라졌다.)
 * 끌어내리기·바깥 누르기는 원래도 내려가는 애니메이션 뒤에 닫히고, 이미 내려간 상태라 다시 움직이지 않는다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmoothBottomSheet(
    onDismiss: () -> Unit,
    skipPartiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = { scope.launch { state.hide() }.invokeOnCompletion { onDismiss() } },
        sheetState = state,
        containerColor = TransitColors.Surface,
        content = content,
    )
}
