package com.daejeontransit.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.daejeontransit.app.data.Settings
import com.daejeontransit.app.ui.theme.TransitColors

fun radiusLabel(meters: Int): String = if (meters >= 1000 && meters % 1000 == 0) "${meters / 1000}km" else "${meters}m"

/** 내 주변에서 정류장을 찾을 거리 고르기. 누르면 목록이 펼쳐진다. */
@Composable
fun RadiusDropdown(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.semantics { contentDescription = "찾을 거리 ${radiusLabel(selected)}, 바꾸려면 누르세요" },
        ) {
            Text("반경 ${radiusLabel(selected)}")
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Settings.NEARBY_RADIUS_CHOICES.forEach { r ->
                DropdownMenuItem(
                    text = { Text(radiusLabel(r)) },
                    onClick = { open = false; onSelect(r) },
                    trailingIcon = if (r == selected) {
                        { Icon(Icons.Filled.Check, contentDescription = "선택됨", tint = TransitColors.Primary) }
                    } else null,
                )
            }
        }
    }
}
