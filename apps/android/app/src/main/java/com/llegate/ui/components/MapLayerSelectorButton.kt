package com.llegate.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Satellite
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.llegate.ui.theme.Asphalt700
import com.llegate.ui.theme.Asphalt900
import com.llegate.ui.theme.Asphalt950
import com.llegate.ui.theme.RacingYellow500
import com.llegate.ui.theme.Stone100
import com.mapbox.maps.Style

enum class LlegateMapStyle(
    val label: String,
    val styleUri: String,
    val icon: ImageVector
) {
    DARK("Oscuro", Style.DARK, Icons.Filled.DarkMode),
    STREETS("Calles", Style.MAPBOX_STREETS, Icons.Filled.Map),
    SATELLITE("Satélite", Style.SATELLITE_STREETS, Icons.Filled.Satellite)
}

/**
 * Compact selector keeps the active map style visible without covering the map.
 */
@Composable
fun MapLayerSelectorButton(
    currentMapStyle: LlegateMapStyle,
    onMapStyleSelected: (LlegateMapStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            modifier = Modifier.testTag("map_layer_selector_button"),
            shape = RoundedCornerShape(14.dp),
            color = Asphalt900.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, Asphalt700),
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = currentMapStyle.icon,
                    contentDescription = "Estilo del mapa",
                    tint = RacingYellow500,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = currentMapStyle.label,
                    color = Stone100
                )
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = Stone100,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(Asphalt900)
        ) {
            LlegateMapStyle.values().forEach { mapStyle ->
                DropdownMenuItem(
                    modifier = Modifier.testTag("map_style_${mapStyle.name.lowercase()}"),
                    onClick = {
                        expanded = false
                        onMapStyleSelected(mapStyle)
                    },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = mapStyle.icon,
                                contentDescription = null,
                                tint = if (mapStyle == currentMapStyle) RacingYellow500 else Stone100,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = mapStyle.label,
                                color = Stone100
                            )
                        }
                    }
                )
            }
        }
    }
}
