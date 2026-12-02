package com.llegate.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.llegate.model.RoadRouteInfo
import com.llegate.ui.theme.Asphalt700
import com.llegate.ui.theme.Asphalt900
import com.llegate.ui.theme.RacingYellow500
import com.llegate.ui.theme.Stone100
import com.llegate.ui.theme.Stone300
import java.util.Locale

@Composable
fun RoadGuidanceCard(
    route: RoadRouteInfo?,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    error: String? = null,
    stepLimit: Int = 4
) {
    val visibleStepLimit = stepLimit.coerceAtLeast(1)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("road_guidance_card"),
        shape = RoundedCornerShape(14.dp),
        color = Asphalt900,
        border = BorderStroke(1.dp, Asphalt700)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Guía por calles",
                    color = Stone100,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                if (route != null) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.1f km · %d min",
                            route.distanceKm,
                            route.durationMinutes
                        ),
                        color = RacingYellow500,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            when {
                route != null && route.steps.isNotEmpty() -> {
                    route.steps.take(visibleStepLimit).forEachIndexed { index, step ->
                        Text(
                            text = "${index + 1}. ${step.instruction}" +
                                step.distanceMeters.takeIf { it > 0.0 }?.let {
                                    " · ${formatRoadDistance(it)}"
                                }.orEmpty(),
                            color = Stone300,
                            fontSize = 12.sp
                        )
                    }
                    if (route.steps.size > visibleStepLimit) {
                        Text(
                            text = "y ${route.steps.size - visibleStepLimit} indicaciones más",
                            color = Stone300,
                            fontSize = 11.sp
                        )
                    }
                }
                route != null -> Text(
                    text = "Hay una ruta, pero el proveedor no entregó maniobras para este tramo.",
                    color = Stone300,
                    fontSize = 12.sp
                )
                isLoading -> Text(
                    text = "Consultando nombres de vías e indicaciones…",
                    color = Stone300,
                    fontSize = 12.sp
                )
                error != null -> Text(
                    text = "No se pudo obtener la guía vial. $error",
                    color = Stone300,
                    fontSize = 12.sp
                )
                else -> Text(
                    text = "La guía vial estará disponible cuando haya origen y destino con coordenadas.",
                    color = Stone300,
                    fontSize = 12.sp
                )
            }
        }
    }
}

private fun formatRoadDistance(meters: Double): String =
    if (meters >= 1000.0) {
        String.format(Locale.US, "%.1f km", meters / 1000.0)
    } else {
        "${meters.toInt()} m"
    }
