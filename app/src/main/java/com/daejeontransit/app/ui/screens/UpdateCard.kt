package com.daejeontransit.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.daejeontransit.app.data.UpdateChecker
import com.daejeontransit.app.ui.theme.TransitColors

/** 즐겨찾기 화면 위에 나오는 새 버전 안내. 닫으면 다음 버전이 나올 때까지 보이지 않는다. */
@Composable
internal fun UpdateCard(version: String, onDownload: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TransitColors.Line1Soft)
            .clickable(onClickLabel = "새 버전 받기", onClick = onDownload)
            .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Filled.Download, contentDescription = null, tint = TransitColors.Line1)
        Column(Modifier.weight(1f)) {
            Text("새 버전 ${version}이 나왔어요", style = MaterialTheme.typography.titleSmall, color = TransitColors.Ink)
            Text("눌러서 받은 뒤 파일을 열어 설치하세요. 즐겨찾기는 그대로예요.", style = MaterialTheme.typography.bodySmall, color = TransitColors.SubInk)
        }
        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "새 버전 안내 닫기", tint = TransitColors.SubInk) }
    }
}

/** 정해진 공식 주소만 브라우저로 연다. */
internal fun openDownload(context: Context) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UpdateChecker.DOWNLOAD_URL)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "인터넷 브라우저를 열 수 없어요", Toast.LENGTH_SHORT).show()
    }
}
