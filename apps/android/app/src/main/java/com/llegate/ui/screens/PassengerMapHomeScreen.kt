package com.llegate.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.llegate.R
import com.llegate.BuildConfig
import com.llegate.model.DemoPilot
import com.llegate.model.DemoPilotFleet
import com.llegate.model.GpsLocation
import com.llegate.model.ServiceType
import com.llegate.ui.components.LlegateMapStyle
import com.llegate.ui.components.MapboxDarkMapScreen
import com.llegate.ui.components.MapCameraControls
import com.llegate.ui.components.MapLayerSelectorButton
import com.llegate.ui.components.UserAvatar
import com.llegate.ui.theme.Asphalt700
import com.llegate.ui.theme.Asphalt800
import com.llegate.ui.theme.Asphalt900
import com.llegate.ui.theme.Asphalt950
import com.llegate.ui.theme.Emerald500
import com.llegate.ui.theme.RacingRed500
import com.llegate.ui.theme.RacingYellow500
import com.llegate.ui.theme.Stone100
import com.llegate.ui.theme.Stone200
import com.llegate.ui.theme.Stone300
import com.llegate.ui.theme.Stone400
import com.llegate.viewmodel.LlegateUiState
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Inicio tipo app de viajes: mapa completo, búsqueda flotante y una hoja inferior con
 * estado real del GPS, precisión, velocidad y servicios disponibles.
 */
@Composable
fun PassengerMapHomeScreen(
    uiState: LlegateUiState,
    currentMapStyle: LlegateMapStyle,
    hasLocationPermission: Boolean,
    onMapStyleSelected: (LlegateMapStyle) -> Unit,
    onSearchClick: () -> Unit,
    onServiceSelected: (ServiceType) -> Unit,
    onAccountClick: () -> Unit,
    onDriverModeClick: () -> Unit,
    onEnableLocationClick: () -> Unit,
    onRecenterClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onProfileClick: () -> Unit,
    onTripDetailsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hasFineLocation = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    var followUserLocation by remember { mutableStateOf(true) }
    var isMapExpanded by remember { mutableStateOf(false) }
    var zoomInRequest by remember { mutableStateOf(0) }
    var zoomOutRequest by remember { mutableStateOf(0) }
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    val gpsLocation = uiState.gpsLocation
    val demoPilots = remember(uiState.origin) {
        if (BuildConfig.DEBUG) DemoPilotFleet.nearby(uiState.origin) else emptyList()
    }
    val mapScrimAlpha = when (currentMapStyle) {
        LlegateMapStyle.DARK -> 0f
        LlegateMapStyle.STREETS -> 0.55f
        LlegateMapStyle.SATELLITE -> 0.2f
    }

    BackHandler(enabled = isMapExpanded) {
        isMapExpanded = false
    }

    LaunchedEffect(gpsLocation?.timestampMillis) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Asphalt950)
            .testTag("passenger_map_home")
    ) {
        MapboxDarkMapScreen(
            modifier = Modifier.fillMaxSize(),
            currentMapStyle = currentMapStyle,
            origin = uiState.origin,
            selectedDestination = uiState.destination.takeIf { it.tieneCoordenadas },
            locationPermissionGranted = hasLocationPermission,
            gpsLocation = gpsLocation,
            demoPilots = demoPilots,
            onFallbackToStreets = { onMapStyleSelected(LlegateMapStyle.STREETS) },
            zoomInRequest = zoomInRequest,
            zoomOutRequest = zoomOutRequest,
            followUserLocation = followUserLocation,
            onUserMovedMap = { followUserLocation = false }
        )

        if (mapScrimAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Asphalt950.copy(alpha = mapScrimAlpha))
            )
        }

        if (!isMapExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Asphalt950.copy(alpha = 0.82f),
                                Asphalt950.copy(alpha = 0.28f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(430.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Asphalt950.copy(alpha = 0.38f),
                                Asphalt950.copy(alpha = 0.92f)
                            )
                        )
                    )
            )
        }

        if (!isMapExpanded) {
            Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BrandPill()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModeToggle(
                        isDriverMode = false,
                        onPassengerClick = {},
                        onDriverClick = onDriverModeClick
                    )
                    Surface(
                        onClick = onAccountClick,
                        shape = CircleShape,
                        color = Asphalt950.copy(alpha = 0.94f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Asphalt700),
                        modifier = Modifier
                            .size(42.dp)
                            .testTag("passenger_account_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            UserAvatar(
                                photoUrl = uiState.cuenta?.fotoUrl,
                                name = uiState.cuenta?.nombre,
                                size = 34.dp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                onClick = onSearchClick,
                shape = RoundedCornerShape(18.dp),
                color = Stone100,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .testTag("passenger_destination_search")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(Emerald500, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "¿A dónde vas?",
                            color = Asphalt950,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "Busca una dirección o elige un punto en el mapa",
                            color = Asphalt800,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Buscar destino",
                        tint = Asphalt950,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        }

        MapLayerSelectorButton(
            currentMapStyle = currentMapStyle,
            onMapStyleSelected = onMapStyleSelected,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = if (isMapExpanded) 16.dp else 138.dp, end = 16.dp)
        )

        MapCameraControls(
            onZoomIn = {
                followUserLocation = false
                zoomInRequest += 1
            },
            onZoomOut = {
                followUserLocation = false
                zoomOutRequest += 1
            },
            isExpanded = isMapExpanded,
            onExpandToggle = { isMapExpanded = !isMapExpanded },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = if (isMapExpanded) 72.dp else 194.dp, end = 16.dp)
        )

        Surface(
            onClick = {
                followUserLocation = true
                onRecenterClick()
            },
            shape = CircleShape,
            color = if (followUserLocation) RacingYellow500 else Stone100,
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp)
                .size(50.dp)
                .testTag("passenger_gps_recenter_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.MyLocation,
                    contentDescription = "Seguir mi ubicación",
                    tint = Asphalt950,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        if (!isMapExpanded) {
            PassengerRidePanel(
                uiState = uiState,
                demoPilots = demoPilots,
                hasLocationPermission = hasLocationPermission,
                hasFineLocation = hasFineLocation,
                nowMillis = nowMillis,
                onEnableLocationClick = onEnableLocationClick,
                onServiceSelected = onServiceSelected,
                onHistoryClick = onHistoryClick,
                onProfileClick = onProfileClick,
                onTripDetailsClick = onTripDetailsClick,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
private fun BrandPill() {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Asphalt950.copy(alpha = 0.94f),
        border = androidx.compose.foundation.BorderStroke(1.dp, Asphalt700),
        modifier = Modifier.height(42.dp)
    ) {
        Row(
            modifier = Modifier.padding(start = 5.dp, end = 12.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(id = R.drawable.ic_llegate_round_logo),
                contentDescription = "Llégate",
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Fit
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = "LLÉGATE",
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp,
                color = RacingYellow500
            )
        }
    }
}

@Composable
private fun ModeToggle(
    isDriverMode: Boolean,
    onPassengerClick: () -> Unit,
    onDriverClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Asphalt950.copy(alpha = 0.94f),
        border = androidx.compose.foundation.BorderStroke(1.dp, Asphalt700),
        modifier = Modifier.height(42.dp)
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onPassengerClick,
                shape = RoundedCornerShape(18.dp),
                color = if (!isDriverMode) RacingYellow500 else Color.Transparent,
                modifier = Modifier
                    .height(34.dp)
                    .testTag("mode_passenger_toggle")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Pasajero",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = if (!isDriverMode) Asphalt950 else Stone400
                    )
                }
            }
            Surface(
                onClick = onDriverClick,
                shape = RoundedCornerShape(18.dp),
                color = if (isDriverMode) RacingYellow500 else Color.Transparent,
                modifier = Modifier
                    .height(34.dp)
                    .testTag("mode_driver_toggle")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Piloto",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = if (isDriverMode) Asphalt950 else Stone400
                    )
                }
            }
        }
    }
}

@Composable
private fun PassengerRidePanel(
    uiState: LlegateUiState,
    demoPilots: List<DemoPilot>,
    hasLocationPermission: Boolean,
    hasFineLocation: Boolean,
    nowMillis: Long,
    onEnableLocationClick: () -> Unit,
    onServiceSelected: (ServiceType) -> Unit,
    onHistoryClick: () -> Unit,
    onProfileClick: () -> Unit,
    onTripDetailsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gps = uiState.gpsLocation
    val accuracy = gps?.accuracyMeters ?: 0f
    val precisionLabel = when {
        !hasLocationPermission -> "Sin permiso"
        gps == null -> "Buscando"
        !hasFineLocation -> "Aproximada"
        accuracy <= 10f -> "Precisa"
        accuracy <= 30f -> "Buena"
        else -> "Baja"
    }
    val speedKmh = gps?.speedMetersPerSecond?.times(3.6f)?.roundToInt() ?: 0
    val ageSeconds = gps?.let { ((nowMillis - it.timestampMillis) / 1_000L).coerceAtLeast(0L) } ?: 0L
    val updatedLabel = when {
        gps == null -> "Sin lectura"
        ageSeconds < 5L -> "Ahora"
        ageSeconds < 60L -> "Hace ${ageSeconds}s"
        else -> "Hace ${ageSeconds / 60L} min"
    }
    val gpsStatus = when {
        !hasLocationPermission -> "Activa la ubicación para pedir un viaje"
        gps == null && uiState.isFetchingGps -> "Conectando con el GPS…"
        gps == null -> "Esperando señal GPS"
        else -> "GPS activo en tiempo real"
    }
    val addressTitle = uiState.origin.title.ifBlank { "Mi ubicación actual" }
    val addressSubtitle = uiState.origin.subtitle.ifBlank {
        gps?.let {
            String.format(Locale.US, "%.5f, %.5f", it.latitude, it.longitude)
        } ?: "Villa de Cura, Aragua"
    }
    val destination = uiState.destination.takeIf { it.tieneCoordenadas }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("passenger_ride_panel"),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        color = Asphalt950.copy(alpha = 0.98f),
        border = androidx.compose.foundation.BorderStroke(1.dp, Asphalt700),
        shadowElevation = 18.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (destination != null) {
                DestinationSummary(
                    destinationTitle = destination.title.ifBlank { "Destino seleccionado" },
                    destinationSubtitle = destination.subtitle.ifBlank {
                        "${destination.cityName}, ${destination.stateName}"
                    },
                    distanceKm = uiState.routeDistanceKm,
                    etaMinutes = uiState.selectedEstimate?.etaMinutes,
                    priceUsd = uiState.selectedEstimate?.priceUsd,
                    onClick = onTripDetailsClick
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Asphalt900)
                    .clickable(enabled = !hasLocationPermission) { onEnableLocationClick() }
                    .padding(12.dp)
                    .testTag("gps_status_card"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(
                            if (gps != null) Emerald500.copy(alpha = 0.18f) else RacingYellow500.copy(alpha = 0.18f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (gps == null && uiState.isFetchingGps) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = RacingYellow500
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.MyLocation,
                            contentDescription = null,
                            tint = if (gps != null) Emerald500 else RacingYellow500,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = addressTitle,
                        color = Stone100,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = gpsStatus,
                        color = if (gps != null) Emerald500 else Stone400,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = addressSubtitle,
                        color = Stone400,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                PrecisionBadge(label = precisionLabel, isPrecise = precisionLabel == "Precisa")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GpsMetric(
                    label = "Precisión",
                    value = if (gps != null) "±${accuracy.roundToInt()} m" else "—",
                    modifier = Modifier.weight(1f)
                )
                GpsMetric(
                    label = "Velocidad",
                    value = if (gps != null) "$speedKmh km/h" else "—",
                    modifier = Modifier.weight(1f)
                )
                GpsMetric(
                    label = "Actualizado",
                    value = updatedLabel,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ServiceChip(
                    label = "Moto",
                    icon = Icons.Filled.TwoWheeler,
                    selected = uiState.selectedService == ServiceType.MOTO,
                    onClick = { onServiceSelected(ServiceType.MOTO) },
                    modifier = Modifier.weight(1f)
                )
                ServiceChip(
                    label = "Carro",
                    icon = Icons.Filled.DirectionsCar,
                    selected = uiState.selectedService == ServiceType.CAR,
                    onClick = { onServiceSelected(ServiceType.CAR) },
                    modifier = Modifier.weight(1f)
                )
                ServiceChip(
                    label = "Envíos",
                    icon = Icons.Filled.Inventory2,
                    selected = uiState.selectedService == ServiceType.DELIVERY,
                    onClick = { onServiceSelected(ServiceType.DELIVERY) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (demoPilots.isNotEmpty()) {
                Text(
                    text = "DEMO · Moto ${demoPilots[0].etaMinutes} min · Taxi ${demoPilots[1].etaMinutes} min · Envíos ${demoPilots[2].etaMinutes} min",
                    color = RacingYellow500,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("demo_pilot_legend")
                )
            }

            HorizontalDivider(color = Asphalt700)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                BottomAction("Inicio", Icons.Filled.Navigation, onClick = {})
                BottomAction("Historial", Icons.Filled.History, onClick = onHistoryClick)
                BottomAction("Perfil", Icons.Filled.Person, onClick = onProfileClick)
            }
        }
    }
}

@Composable
private fun PrecisionBadge(label: String, isPrecise: Boolean) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isPrecise) Emerald500.copy(alpha = 0.16f) else RacingYellow500.copy(alpha = 0.16f)
    ) {
        Text(
            text = label,
            color = if (isPrecise) Emerald500 else RacingYellow500,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun GpsMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Asphalt900)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(text = label, color = Stone400, fontSize = 9.sp)
        Text(
            text = value,
            color = Stone100,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ServiceChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(13.dp),
        color = if (selected) RacingYellow500 else Asphalt900,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) RacingYellow500 else Asphalt700
        ),
        modifier = modifier.height(44.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Asphalt950 else Stone200,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = if (selected) Asphalt950 else Stone200,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun DestinationSummary(
    destinationTitle: String,
    destinationSubtitle: String,
    distanceKm: Double?,
    etaMinutes: Int?,
    priceUsd: Double?,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Asphalt900,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.LocationOn,
                contentDescription = null,
                tint = RacingRed500,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = destinationTitle,
                    color = Stone100,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = destinationSubtitle,
                    color = Stone400,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(
                        distanceKm?.let { String.format(Locale.US, "%.1f km", it) },
                        etaMinutes?.let { "$it min" },
                        priceUsd?.let { String.format(Locale.US, "$%.2f", it) }
                    ).joinToString("  •  "),
                    color = RacingYellow500,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Icon(
                imageVector = Icons.Filled.Navigation,
                contentDescription = "Ver viaje",
                tint = RacingYellow500,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun BottomAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Stone300,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = label, color = Stone400, fontSize = 9.sp)
    }
}
