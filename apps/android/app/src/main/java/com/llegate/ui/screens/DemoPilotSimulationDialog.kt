package com.llegate.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.llegate.BuildConfig
import com.llegate.model.DemoPilot
import com.llegate.model.LocationPoint
import com.llegate.model.RoadRouteInfo
import com.llegate.ui.components.LlegateMapStyle
import com.llegate.ui.components.NativeRideMapView
import com.llegate.ui.components.RoadGuidanceCard
import com.llegate.ui.theme.Asphalt700
import com.llegate.ui.theme.Asphalt800
import com.llegate.ui.theme.Asphalt900
import com.llegate.ui.theme.Asphalt950
import com.llegate.ui.theme.RacingYellow500
import com.llegate.ui.theme.Stone100
import com.llegate.ui.theme.Stone300
import com.llegate.ui.theme.Stone400
import com.llegate.viewmodel.LlegateUiState
import com.llegate.viewmodel.LlegateViewModel
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun DemoPilotSimulationDialog(
    uiState: LlegateUiState,
    viewModel: LlegateViewModel,
    pilots: List<DemoPilot>,
    onDismiss: () -> Unit
) {
    if (!BuildConfig.DEBUG || pilots.isEmpty()) return

    var selectedPilot by remember(pilots) { mutableStateOf(pilots.first()) }
    var currentMapStyle by remember { mutableStateOf(LlegateMapStyle.DARK) }
    var routeInfo by remember { mutableStateOf<RoadRouteInfo?>(null) }
    var routeLoading by remember { mutableStateOf(true) }
    var routeError by remember { mutableStateOf<String?>(null) }
    var progress by remember(selectedPilot.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(selectedPilot.id, routeInfo) {
        progress = 0f
        val route = routeInfo ?: return@LaunchedEffect
        if (route.points.size < 2) return@LaunchedEffect
        val startedAt = SystemClock.elapsedRealtime()
        val animationDurationMs = 12_000L
        while (true) {
            progress = ((SystemClock.elapsedRealtime() - startedAt).toFloat() /
                animationDurationMs).coerceIn(0f, 1f)
            if (progress >= 1f) break
            delay(100L)
        }
    }

    val animatedPilotLocation = routeInfo?.let { routePositionAt(it, progress) }
        ?: selectedPilot.location
    val simulationState = uiState.copy(
        origin = selectedPilot.location,
        destination = uiState.destination
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Asphalt950)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Simulación de pilotos DEMO",
                        color = Stone100,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "Local · no crea ni modifica reservas",
                        color = RacingYellow500,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text(
                        text = "Cerrar",
                        color = Stone100,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(pilots, key = { it.id }) { pilot ->
                    Surface(
                        onClick = {
                            selectedPilot = pilot
                            routeInfo = null
                            routeLoading = true
                            routeError = null
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selectedPilot.id == pilot.id) Asphalt800 else Asphalt900,
                        border = BorderStroke(
                            1.dp,
                            if (selectedPilot.id == pilot.id) RacingYellow500 else Asphalt700
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = pilot.name,
                                color = Stone100,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Text(
                                text = "${pilot.vehicleDescription} · ${pilot.etaMinutes} min",
                                color = Stone400,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                NativeRideMapView(
                    uiState = simulationState,
                    viewModel = viewModel,
                    currentMapStyle = currentMapStyle,
                    onMapStyleSelected = { currentMapStyle = it },
                    isExpanded = true,
                    enableDestinationSelection = false,
                    followUserLocation = false,
                    driverLocation = animatedPilotLocation,
                    demoPilots = pilots.filterNot { it.id == selectedPilot.id },
                    onRouteDistanceChanged = {},
                    onRoadRouteChanged = {
                        routeInfo = it
                        if (it != null) {
                            routeLoading = false
                            routeError = null
                        }
                    },
                    onRoadRouteLoadingChanged = { routeLoading = it },
                    onRoadRouteErrorChanged = {
                        routeError = it
                        if (it != null) routeLoading = false
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            RoadGuidanceCard(
                route = routeInfo,
                isLoading = routeLoading,
                error = routeError,
                stepLimit = 3
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        routeError != null -> "No se pudo calcular el recorrido del piloto."
                        routeInfo == null -> "Calculando recorrido vial…"
                        progress >= 1f -> "Simulación completada"
                        else -> "Piloto avanzando por la ruta"
                    },
                    color = Stone300,
                    fontSize = 11.sp
                )
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RacingYellow500,
                        contentColor = Asphalt950
                    )
                ) {
                    Text("Listo", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun routePositionAt(route: RoadRouteInfo, fraction: Float): LocationPoint? {
    val points = route.points
    if (points.isEmpty()) return null
    if (points.size == 1) return points.first()

    val distances = DoubleArray(points.size)
    for (index in 1 until points.size) {
        distances[index] = distances[index - 1] + distanceMeters(points[index - 1], points[index])
    }
    val totalDistance = distances.last()
    if (totalDistance <= 0.0) return points.first()

    val targetDistance = totalDistance * fraction.coerceIn(0f, 1f)
    val segmentEnd = (1 until points.size).firstOrNull {
        distances[it] >= targetDistance
    } ?: points.lastIndex
    val segmentStart = segmentEnd - 1
    val segmentDistance = distances[segmentEnd] - distances[segmentStart]
    val segmentProgress = if (segmentDistance > 0.0) {
        (targetDistance - distances[segmentStart]) / segmentDistance
    } else {
        0.0
    }
    val start = points[segmentStart]
    val end = points[segmentEnd]
    return start.copy(
        title = "Piloto demo",
        subtitle = "Posición simulada",
        lat = start.lat + (end.lat - start.lat) * segmentProgress,
        lng = start.lng + (end.lng - start.lng) * segmentProgress
    )
}

private fun distanceMeters(first: LocationPoint, second: LocationPoint): Double {
    val firstLat = Math.toRadians(first.lat)
    val secondLat = Math.toRadians(second.lat)
    val latitudeDelta = secondLat - firstLat
    val longitudeDelta = Math.toRadians(second.lng - first.lng)
    val haversine = sin(latitudeDelta / 2) * sin(latitudeDelta / 2) +
        cos(firstLat) * cos(secondLat) *
        sin(longitudeDelta / 2) * sin(longitudeDelta / 2)
    return 6_371_000.0 * 2 * atan2(sqrt(haversine), sqrt(1 - haversine))
}
