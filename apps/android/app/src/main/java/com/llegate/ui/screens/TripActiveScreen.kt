package com.llegate.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.llegate.model.ActiveTrip
import com.llegate.model.DriverProfile
import com.llegate.model.LocationPoint
import com.llegate.model.RoadRouteInfo
import com.llegate.model.TripStep
import com.llegate.services.DriverLocationService
import com.llegate.ui.components.LlegateMapStyle
import com.llegate.ui.components.NativeRideMapView
import com.llegate.ui.components.RoadGuidanceCard
import com.llegate.ui.components.SpeedStripes
import com.llegate.ui.theme.Asphalt700
import com.llegate.ui.theme.Asphalt800
import com.llegate.ui.theme.Asphalt900
import com.llegate.ui.theme.Asphalt950
import com.llegate.ui.theme.Emerald500
import com.llegate.ui.theme.LlegateHeading
import com.llegate.ui.theme.NeonOrange400
import com.llegate.ui.theme.NeonOrange500
import com.llegate.ui.theme.RacingRed400
import com.llegate.ui.theme.RacingRed500
import com.llegate.ui.theme.RacingYellow500
import com.llegate.ui.theme.Stone100
import com.llegate.ui.theme.Stone300
import com.llegate.ui.theme.Stone400
import com.llegate.util.bs
import com.llegate.util.usd
import com.llegate.viewmodel.LlegateUiState
import com.llegate.viewmodel.LlegateViewModel
import kotlinx.coroutines.delay

@Composable
fun TripActiveScreen(
    uiState: LlegateUiState,
    viewModel: LlegateViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val trip = uiState.activeTrip
    val lifecycleOwner = LocalLifecycleOwner.current
    var isMapExpanded by remember(trip?.viajeId) { mutableStateOf(false) }
    var currentMapStyle by remember(trip?.viajeId) { mutableStateOf(LlegateMapStyle.DARK) }
    var tripRoadRoute by remember(trip?.viajeId) { mutableStateOf<RoadRouteInfo?>(null) }
    var tripRoadRouteLoading by remember(trip?.viajeId) { mutableStateOf(false) }
    var tripRoadRouteError by remember(trip?.viajeId) { mutableStateOf<String?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val activeTrip = trip
    val compartirUbicacion = uiState.isDriverMode && activeTrip != null &&
        (activeTrip.currentStep == TripStep.DRIVER_EN_ROUTE ||
            activeTrip.currentStep == TripStep.TRIP_IN_PROGRESS)
    val seguirConductor = !uiState.isDriverMode && activeTrip != null && activeTrip.driver != null &&
        (activeTrip.currentStep == TripStep.DRIVER_EN_ROUTE ||
            activeTrip.currentStep == TripStep.TRIP_IN_PROGRESS)
    val driverMapLocation = uiState.remoteDriverLocation
        ?.takeIf { !uiState.isDriverMode }
        ?.let { LocationPoint("Conductor", "Ubicación en tiempo real", it.latitude, it.longitude) }

    LaunchedEffect(activeTrip?.viajeId, compartirUbicacion) {
        if (compartirUbicacion && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // El servicio sobrevive a poner la app en segundo plano, pero se detiene al cancelar,
    // finalizar, cambiar de modo, cerrar sesión o salir de la pantalla del viaje.
    DisposableEffect(activeTrip?.viajeId, compartirUbicacion) {
        if (compartirUbicacion) {
            DriverLocationService.start(context, activeTrip.viajeId)
        }
        onDispose { DriverLocationService.stop(context) }
    }

    DisposableEffect(activeTrip?.viajeId, seguirConductor) {
        if (seguirConductor) {
            viewModel.startDriverLocationTracking(activeTrip.viajeId)
        }
        onDispose { viewModel.stopDriverLocationTracking() }
    }

    DisposableEffect(lifecycleOwner, trip?.viajeId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (trip != null) {
                    viewModel.startLiveLocationTracking(context)
                } else {
                    viewModel.stopLiveLocationTracking()
                }
                Lifecycle.Event.ON_STOP -> viewModel.stopLiveLocationTracking()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (trip != null && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            viewModel.startLiveLocationTracking(context)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopLiveLocationTracking()
        }
    }

    BackHandler(enabled = isMapExpanded) {
        isMapExpanded = false
    }
    BackHandler(enabled = !isMapExpanded) {
        when {
            trip == null -> viewModel.navigateToHome()
            trip.currentStep == TripStep.TRIP_COMPLETED -> viewModel.cerrarViaje()
            else -> viewModel.showCancelPrompt(true)
        }
    }

    if (trip == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Asphalt950)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "No hay un viaje activo para mostrar.",
                    color = Stone100,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = viewModel::navigateToHome) {
                    Text("Volver al inicio", color = NeonOrange400)
                }
            }
        }
        return
    }

    val hasMapRoute = trip.origin.tieneCoordenadas && trip.destination.tieneCoordenadas
    val mapOrigin = uiState.gpsLocation?.let { gps ->
        trip.origin.copy(
            title = "Mi ubicación actual",
            subtitle = "Precisión ±${gps.accuracyMeters.toInt()} m",
            lat = gps.latitude,
            lng = gps.longitude,
            isCurrentGps = true
        )
    } ?: trip.origin

    Scaffold(
        modifier = modifier,
        containerColor = Asphalt950,
        bottomBar = {
            TripActionBar(
                trip = trip,
                isDriverMode = uiState.isDriverMode,
                viewModel = viewModel
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Tu viaje",
                            color = Stone100,
                            fontFamily = LlegateHeading,
                            fontWeight = FontWeight.Black,
                            fontSize = 24.sp
                        )
                        Text(
                            text = "Estado actualizado desde Llégate",
                            color = Stone400,
                            fontSize = 12.sp
                        )
                    }
                    SpeedStripes()
                }
            }

            item { TripStatusCard(trip) }

            item { TripGpsStatusCard(uiState) }

            if (seguirConductor) {
                item(key = "pasajero_tracking_conductor") { DriverRealtimeStatusCard(uiState) }
            }

            if (!isMapExpanded) {
                item(key = "trip_route_map") {
                    if (hasMapRoute) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            NativeRideMapView(
                                uiState = uiState.copy(origin = mapOrigin, destination = trip.destination),
                                viewModel = viewModel,
                                currentMapStyle = currentMapStyle,
                                onMapStyleSelected = { currentMapStyle = it },
                                isExpanded = false,
                                onExpandToggle = { isMapExpanded = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(280.dp),
                                enableDestinationSelection = false,
                                followUserLocation = uiState.isDriverMode,
                                driverLocation = driverMapLocation,
                                onRoadRouteChanged = { tripRoadRoute = it },
                                onRoadRouteLoadingChanged = { tripRoadRouteLoading = it },
                                onRoadRouteErrorChanged = { tripRoadRouteError = it }
                            )
                            RoadGuidanceCard(
                                route = tripRoadRoute,
                                isLoading = tripRoadRouteLoading,
                                error = tripRoadRouteError
                            )
                        }
                    } else {
                        TripRouteCard(trip)
                    }
                }
            }

            item {
                val driver = trip.driver
                if (driver == null) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sin_piloto_card"),
                        colors = CardDefaults.cardColors(containerColor = Asphalt900),
                        border = BorderStroke(1.dp, Asphalt700)
                    ) {
                        Text(
                            text = "Todavía no hay piloto asignado. El estado cambiará cuando un piloto acepte el viaje.",
                            color = Stone300,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    DriverCard(trip, driver, viewModel)
                }
            }

            item { TripFareCard(trip) }
        }
    }

    if (isMapExpanded && hasMapRoute) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Asphalt950)
                .safeDrawingPadding()
                .testTag("trip_fullscreen_map")
        ) {
            NativeRideMapView(
                uiState = uiState.copy(origin = mapOrigin, destination = trip.destination),
                viewModel = viewModel,
                currentMapStyle = currentMapStyle,
                onMapStyleSelected = { currentMapStyle = it },
                isExpanded = true,
                onExpandToggle = { isMapExpanded = false },
                enableDestinationSelection = false,
                followUserLocation = uiState.isDriverMode,
                driverLocation = driverMapLocation,
                onRoadRouteChanged = { tripRoadRoute = it },
                onRoadRouteLoadingChanged = { tripRoadRouteLoading = it },
                onRoadRouteErrorChanged = { tripRoadRouteError = it },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (uiState.showCancelDialog) {
        CancelTripDialog(
            driverName = trip.driver?.name,
            onDismiss = { viewModel.showCancelPrompt(false) },
            onConfirm = viewModel::cancelarViaje
        )
    }
}

@Composable
private fun TripGpsStatusCard(uiState: LlegateUiState) {
    val gps = uiState.gpsLocation
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("trip_gps_status_card"),
        colors = CardDefaults.cardColors(containerColor = Asphalt900),
        border = BorderStroke(1.dp, Asphalt700)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.MyLocation,
                contentDescription = null,
                tint = if (gps != null) Emerald500 else RacingYellow500,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (gps != null) "GPS activo en tiempo real" else "Conectando con el GPS…",
                    color = Stone100,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = gps?.let {
                        "Precisión ±${it.accuracyMeters.toInt()} m  •  ${(it.speedMetersPerSecond ?: 0f).times(3.6f).toInt()} km/h"
                    } ?: "La ruta se actualizará con tu ubicación.",
                    color = Stone400,
                    fontSize = 11.sp
                )
            }
            if (gps == null) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = RacingYellow500
                )
            }
        }
    }
}

@Composable
private fun DriverRealtimeStatusCard(uiState: LlegateUiState) {
    val ubicacion = uiState.remoteDriverLocation
    var ahora by remember(ubicacion) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(ubicacion) {
        while (true) {
            ahora = SystemClock.elapsedRealtime()
            delay(1_000L)
        }
    }
    val antiguedad = ubicacion?.currentAgeSeconds(ahora) ?: Double.MAX_VALUE
    val desactualizada = ubicacion == null || ubicacion.isStale(ahora)
    val titulo = when {
        ubicacion == null && uiState.driverTrackingError != null -> "Ubicación del conductor no disponible"
        desactualizada && ubicacion != null -> "Última ubicación conocida"
        uiState.isDriverRealtimeConnected && !desactualizada -> "Conductor en tiempo real"
        else -> "Conectando con el conductor…"
    }
    val detalle = when {
        ubicacion != null -> "Actualizada hace ${antiguedad.toInt()} s" +
            if (uiState.isDriverRealtimeConnected && !desactualizada) "  •  En directo" else "  •  Puede estar desactualizada"
        uiState.driverTrackingError != null -> "El mapa no mostrará una posición inventada."
        else -> "Esperando la primera posición GPS del conductor."
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("passenger_driver_tracking_card"),
        colors = CardDefaults.cardColors(containerColor = Asphalt900),
        border = BorderStroke(1.dp, Asphalt700)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.LocationOn,
                contentDescription = null,
                tint = if (desactualizada) RacingYellow500 else Emerald500,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = titulo,
                    color = Stone100,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(text = detalle, color = Stone400, fontSize = 11.sp)
            }
            if (ubicacion == null && uiState.driverTrackingError == null) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = RacingYellow500
                )
            }
        }
    }
}

@Composable
private fun TripActionBar(
    trip: ActiveTrip,
    isDriverMode: Boolean,
    viewModel: LlegateViewModel
) {
    val completed = trip.currentStep == TripStep.TRIP_COMPLETED
    val action = when {
        completed -> "¡Listo, volver al inicio!"
        isDriverMode && trip.currentStep == TripStep.DRIVER_EN_ROUTE -> "Iniciar viaje"
        isDriverMode && trip.currentStep == TripStep.TRIP_IN_PROGRESS -> "Finalizar viaje"
        isDriverMode -> null
        else -> "Cancelar viaje"
    } ?: return

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Asphalt900,
        border = BorderStroke(1.dp, Asphalt700),
        shadowElevation = 8.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            if (action == "Cancelar viaje") {
                OutlinedButton(
                    onClick = { viewModel.showCancelPrompt(true) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("cancel_trip_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, RacingRed500),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RacingRed400)
                ) {
                    Text(action, fontWeight = FontWeight.Bold)
                }
            } else {
                val buttonColor = if (completed) Emerald500 else RacingYellow500
                Button(
                    onClick = {
                        when {
                            completed -> viewModel.cerrarViaje()
                            trip.currentStep == TripStep.DRIVER_EN_ROUTE ->
                                viewModel.iniciarViaje(trip.viajeId)
                            else -> viewModel.finalizarViaje(trip.viajeId)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag(
                            when {
                                completed -> "close_trip_button"
                                trip.currentStep == TripStep.DRIVER_EN_ROUTE -> "start_trip_button"
                                else -> "finish_trip_button"
                            }
                        ),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = buttonColor)
                ) {
                    Text(action, fontWeight = FontWeight.Black, color = Asphalt950)
                }
            }
        }
    }
}

@Composable
private fun TripStatusCard(trip: ActiveTrip) {
    val isSearching = trip.currentStep == TripStep.SEARCHING_DRIVER
    val isCompleted = trip.currentStep == TripStep.TRIP_COMPLETED
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("trip_status_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCompleted) Color(0xFF10251D) else Asphalt900
        ),
        border = BorderStroke(1.dp, Asphalt700)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (trip.currentStep) {
                TripStep.SEARCHING_DRIVER -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(38.dp),
                        color = NeonOrange500,
                        strokeWidth = 3.dp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Buscando piloto",
                        color = Stone100,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "Tu viaje está solicitado. Te avisaremos cuando un piloto lo acepte.",
                        color = Stone400,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
                TripStep.DRIVER_EN_ROUTE -> {
                    Text(
                        text = "El piloto aceptó tu viaje",
                        color = RacingYellow500,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "Coordina el punto de encuentro directamente con el piloto.",
                        color = Stone300,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
                TripStep.TRIP_IN_PROGRESS -> {
                    Text(
                        text = "Viaje en curso",
                        color = NeonOrange400,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "Destino: ${trip.destination.title}",
                        color = Stone300,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
                TripStep.TRIP_COMPLETED -> {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Emerald500,
                        modifier = Modifier.size(38.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Viaje finalizado",
                        color = Stone100,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "El viaje quedó guardado en tu historial.",
                        color = Stone300,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
                else -> Text("Estado del viaje pendiente", color = Stone100)
            }

            Spacer(modifier = Modifier.height(14.dp))
            LinearProgressIndicator(
                progress = { trip.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = NeonOrange500,
                trackColor = Asphalt700
            )
        }
    }
}

@Composable
private fun TripRouteCard(trip: ActiveTrip) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ruta_sin_coordenadas_card"),
        colors = CardDefaults.cardColors(containerColor = Asphalt900),
        border = BorderStroke(1.dp, Asphalt700)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TripLocationRow(title = trip.origin.title, isOrigin = true)
            TripLocationRow(title = trip.destination.title, isOrigin = false)
            Text(
                text = "La ruta está guardada como texto; el mapa estará disponible cuando haya coordenadas.",
                color = Stone400,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun TripLocationRow(title: String, isOrigin: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (isOrigin) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Emerald500)
            )
        } else {
            Icon(
                imageVector = Icons.Default.LocationOn,
                contentDescription = null,
                tint = NeonOrange400,
                modifier = Modifier.size(14.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(title, color = Stone100, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DriverCard(
    trip: ActiveTrip,
    driver: DriverProfile,
    viewModel: LlegateViewModel
) {
    val context = LocalContext.current
    val isMoto = driver.tipoVehiculo?.contains("moto", ignoreCase = true) == true
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("driver_profile_card"),
        colors = CardDefaults.cardColors(containerColor = Asphalt900),
        border = BorderStroke(1.dp, Asphalt700)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isMoto) Icons.Default.TwoWheeler else Icons.Default.DirectionsCar,
                    contentDescription = null,
                    tint = NeonOrange400,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(driver.name, color = Stone100, fontWeight = FontWeight.Black, fontSize = 16.sp)
                    Text(
                        driver.vehicleModel ?: "Vehículo sin modelo cargado",
                        color = Stone300,
                        fontSize = 12.sp
                    )
                    Text(
                        if (driver.verified) "Verificado por Llégate" else "Verificación pendiente",
                        color = if (driver.verified) Emerald500 else RacingYellow500,
                        fontSize = 11.sp
                    )
                }
                driver.plate?.takeIf(String::isNotBlank)?.let {
                    Text("Placa $it", color = Stone100, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            val phone = driver.phone
            if (phone != null) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = Asphalt800)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.makeCall(context, phone) },
                        modifier = Modifier.weight(1f).testTag("call_driver_button")
                    ) {
                        Icon(Icons.Default.Call, contentDescription = "Llamar", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Llamar")
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.enviarWhatsApp(
                                context,
                                phone,
                                "Hola ${driver.name}, soy tu pasajero por el viaje de ${trip.origin.title} a ${trip.destination.title}."
                            )
                        },
                        modifier = Modifier.weight(1f).testTag("chat_driver_button")
                    ) {
                        Icon(Icons.Default.Message, contentDescription = "Mensaje", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Mensaje")
                    }
                }
            }

            OutlinedButton(
                onClick = { viewModel.shareTrip(context) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .testTag("share_trip_button")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Compartir viaje")
            }
        }
    }
}

@Composable
private fun TripFareCard(trip: ActiveTrip) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Asphalt900),
        border = BorderStroke(1.dp, Asphalt700)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("MÉTODO DE PAGO", color = Stone400, fontSize = 10.sp, fontWeight = FontWeight.Black)
                Text(trip.metodoPagoTexto, color = Stone100, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("TARIFA", color = Stone400, fontSize = 10.sp, fontWeight = FontWeight.Black)
                Text("Ref. ${usd(trip.precioUsd)}", color = RacingYellow500, fontSize = 16.sp, fontWeight = FontWeight.Black)
                Text(bs(trip.precioBs), color = Stone300, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun CancelTripDialog(
    driverName: String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("Cambié de planes / ya no voy") }
    val reasons = listOf(
        "El piloto tardó mucho",
        "Cambié de planes / ya no voy",
        "Pedí el servicio por error",
        "Conseguí otro transporte"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("¿Seguro que deseas cancelar?", color = Stone100, fontWeight = FontWeight.Black) },
        text = {
            Column {
                Text(
                    text = driverName?.let { "$it ya aceptó el viaje. Selecciona un motivo:" }
                        ?: "Selecciona un motivo para cancelar:",
                    color = Stone300,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                reasons.forEach { option ->
                    TextButton(
                        onClick = { reason = option },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (reason == option) "●  $option" else "○  $option",
                            color = if (reason == option) RacingRed400 else Stone300,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(reason) },
                colors = ButtonDefaults.buttonColors(containerColor = RacingRed500),
                modifier = Modifier.testTag("confirm_cancel_button")
            ) {
                Text("Cancelar viaje", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Seguir esperando", color = Stone400)
            }
        },
        containerColor = Asphalt900
    )
}
