package com.llegate.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.llegate.model.DemoPilot
import com.llegate.model.LocationPoint
import com.llegate.model.RoadRouteInfo
import com.llegate.ui.theme.Asphalt700
import com.llegate.ui.theme.Asphalt900
import com.llegate.ui.theme.Asphalt950
import com.llegate.ui.theme.Emerald500
import com.llegate.ui.theme.RacingYellow500
import com.llegate.ui.theme.Stone100
import com.llegate.ui.theme.Stone400
import com.llegate.viewmodel.LlegateUiState
import com.llegate.viewmodel.LlegateViewModel
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Contenedor de viaje sobre un único Mapbox nativo. Conserva los controles y callbacks
 * de la pantalla anterior, pero ya no crea un WebView ni cambia de motor al usar satélite.
 */
@Composable
fun NativeRideMapView(
    uiState: LlegateUiState,
    viewModel: LlegateViewModel,
    currentMapStyle: LlegateMapStyle,
    onMapStyleSelected: (LlegateMapStyle) -> Unit,
    modifier: Modifier = Modifier,
    isExpanded: Boolean = false,
    onExpandToggle: (() -> Unit)? = null,
    enableDestinationSelection: Boolean = true,
    followUserLocation: Boolean = false,
    driverLocation: LocationPoint? = null,
    demoPilots: List<DemoPilot> = emptyList(),
    onRouteDistanceChanged: (Double?) -> Unit = {
        viewModel.updateRoadRouteDistance(it)
    },
    onRoadRouteChanged: (RoadRouteInfo?) -> Unit = {},
    onRoadRouteLoadingChanged: (Boolean) -> Unit = {},
    onRoadRouteErrorChanged: (String?) -> Unit = {}
) {
    val context = LocalContext.current
    val origin = uiState.origin
    val destination = uiState.destination
    var isFollowing by remember { mutableStateOf(followUserLocation) }
    var zoomInRequest by remember { mutableIntStateOf(0) }
    var zoomOutRequest by remember { mutableIntStateOf(0) }
    var fitRouteRequest by remember { mutableIntStateOf(0) }

    LaunchedEffect(followUserLocation) {
        isFollowing = followUserLocation
    }

    LaunchedEffect(
        origin.lat,
        origin.lng,
        destination.lat,
        destination.lng,
        enableDestinationSelection
    ) {
        // Mientras el usuario coloca el pin, cada movimiento ya actualiza el destino.
        // Reencuadrar la ruta en ese momento haría que el mapa saltara bajo el dedo.
        if (!enableDestinationSelection &&
            origin.tieneCoordenadas &&
            destination.tieneCoordenadas
        ) {
            delay(350L)
            fitRouteRequest += 1
        }
    }

    val gpsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.values.any { it }) {
            isFollowing = true
            viewModel.requestCurrentGpsLocation(context)
        }
    }

    Box(
        modifier = modifier
            .clip(if (isExpanded) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp))
            .background(Asphalt950)
            .border(
                1.dp,
                if (isExpanded) Color.Transparent else Asphalt700,
                if (isExpanded) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp)
            )
            .testTag("native_ride_map_container")
    ) {
        MapboxDarkMapScreen(
            modifier = Modifier.fillMaxSize(),
            currentMapStyle = currentMapStyle,
            origin = origin,
            selectedDestination = destination.takeIf { it.tieneCoordenadas },
            onMapCenterChanged = { point ->
                isFollowing = false
                if (enableDestinationSelection) {
                    viewModel.updateDestinationFromMap(context, point.latitude(), point.longitude())
                }
            },
            onRouteDistanceChanged = onRouteDistanceChanged,
            onRoadRouteChanged = onRoadRouteChanged,
            onRoadRouteLoadingChanged = onRoadRouteLoadingChanged,
            onRoadRouteErrorChanged = onRoadRouteErrorChanged,
            fitRouteRequest = fitRouteRequest,
            zoomInRequest = zoomInRequest,
            zoomOutRequest = zoomOutRequest,
            gpsLocation = uiState.gpsLocation,
            followUserLocation = isFollowing,
            onUserMovedMap = { isFollowing = false },
            enableDestinationSelection = enableDestinationSelection,
            driverLocation = driverLocation,
            demoPilots = demoPilots,
            onFallbackToStreets = { onMapStyleSelected(LlegateMapStyle.STREETS) }
        )

        MapLayerSelectorButton(
            currentMapStyle = currentMapStyle,
            onMapStyleSelected = onMapStyleSelected,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 12.dp)
        )

        MapCameraControls(
            onZoomIn = {
                isFollowing = false
                zoomInRequest += 1
            },
            onZoomOut = {
                isFollowing = false
                zoomOutRequest += 1
            },
            isExpanded = isExpanded,
            onExpandToggle = onExpandToggle,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 68.dp, end = 12.dp)
        )

        Surface(
            onClick = {
                val hasFine = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                if (hasFine) {
                    isFollowing = true
                    viewModel.requestCurrentGpsLocation(context)
                } else {
                    gpsPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            },
            shape = CircleShape,
            color = if (isFollowing) RacingYellow500 else Asphalt900,
            border = BorderStroke(1.dp, RacingYellow500),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp)
                .size(48.dp)
                .testTag("map_recenter_gps_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = "Mi ubicación GPS",
                    tint = if (isFollowing) Asphalt950 else RacingYellow500,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        val routeStatus = uiState.routeDistanceKm?.let {
            String.format(Locale.US, "%.1f km por calles", it)
        } ?: "Calculando ruta vial…"
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Asphalt950.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, Asphalt700),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 38.dp)
        ) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text(
                    text = destination.title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Stone100,
                    maxLines = 1
                )
                Text(
                    text = if (enableDestinationSelection) {
                        "Toca el mapa o arrastra para cambiar destino"
                    } else {
                        routeStatus
                    },
                    fontSize = 9.sp,
                    color = if (enableDestinationSelection) Emerald500 else Stone400,
                    maxLines = 1
                )
            }
        }
    }
}
