package com.daejeontransit.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.daejeontransit.app.ui.components.TransitCard
import com.daejeontransit.app.ui.theme.TransitColors

/**
 * 내 주변 탭 자리. 정류장 좌표 데이터(대전 정류소 정보 API)를 프록시에 붙인 뒤
 * 위치 권한 → 반경 300m 정류장·역 목록 → 다음 도착 순서로 구현한다.
 */
@Composable
fun NearbyScreen() {
    Column(
        Modifier.fillMaxSize().background(TransitColors.Background).padding(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("내 주변", style = MaterialTheme.typography.headlineMedium)
        TransitCard {
            Text("준비 중이에요", style = MaterialTheme.typography.titleMedium)
            Text(
                "가까운 정류장을 찾으려면 정류장 위치 데이터가 필요해요. 다음 버전에서 지도와 함께 추가할게요.",
                style = MaterialTheme.typography.bodyMedium,
                color = TransitColors.SubInk,
            )
        }
    }
}
