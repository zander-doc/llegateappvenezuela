package com.llegate.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.llegate.ui.theme.Asphalt700
import com.llegate.ui.theme.Asphalt900
import com.llegate.ui.theme.Stone100

/** Controles de cámara compactos, compartidos por Mapbox y el fallback. */
@Composable
fun MapCameraControls(
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier = Modifier,
    isExpanded: Boolean = false,
    onExpandToggle: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .width(48.dp)
            .testTag("map_camera_controls"),
        verticalArrangement = Arrangement.spacedBy(1.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MapCameraControlButton(
            onClick = onZoomIn,
            icon = Icons.Filled.Add,
            contentDescription = "Acercar mapa",
            testTag = "map_zoom_in_button"
        )
        MapCameraControlButton(
            onClick = onZoomOut,
            icon = Icons.Filled.Remove,
            contentDescription = "Alejar mapa",
            testTag = "map_zoom_out_button"
        )
        if (onExpandToggle != null) {
            MapCameraControlButton(
                onClick = onExpandToggle,
                icon = if (isExpanded) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                contentDescription = if (isExpanded) "Contraer mapa" else "Expandir mapa",
                testTag = "map_expand_button"
            )
        }
    }
}

@Composable
private fun MapCameraControlButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    testTag: String
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = Asphalt900.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, Asphalt700),
        shadowElevation = 8.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Stone100,
                modifier = Modifier.size(23.dp)
            )
        }
    }
}
