package com.llegate.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.llegate.R
import com.llegate.data.route.parseOsrmGuidanceSteps
import com.llegate.model.DemoPilot
import com.llegate.model.GpsLocation
import com.llegate.model.LocationPoint
import com.llegate.model.RoadGuidanceStep
import com.llegate.model.RoadRouteInfo
import com.llegate.model.ServiceType
import com.llegate.ui.theme.Asphalt900
import com.llegate.ui.theme.RacingYellow500
import com.llegate.ui.theme.Stone100
import com.mapbox.android.gestures.MoveGestureDetector
import com.mapbox.geojson.Feature
import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.LineString
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.MapboxMap
import com.mapbox.maps.MapView
import com.mapbox.maps.Style
import com.mapbox.maps.extension.style.layers.addLayer
import com.mapbox.maps.extension.style.layers.generated.circleLayer
import com.mapbox.maps.extension.style.layers.generated.lineLayer
import com.mapbox.maps.extension.style.layers.properties.generated.LineCap
import com.mapbox.maps.extension.style.layers.properties.generated.LineJoin
import com.mapbox.maps.extension.style.sources.addSource
import com.mapbox.maps.extension.style.sources.generated.GeoJsonSource
import com.mapbox.maps.extension.style.sources.generated.geoJsonSource
import com.mapbox.maps.extension.style.sources.getSourceAs
import com.mapbox.maps.plugin.animation.MapAnimationOptions
import com.mapbox.maps.plugin.animation.easeTo
import com.mapbox.maps.plugin.animation.flyTo
import com.mapbox.maps.plugin.gestures.OnMapClickListener
import com.mapbox.maps.plugin.gestures.OnMoveListener
import com.mapbox.maps.plugin.gestures.addOnMapClickListener
import com.mapbox.maps.plugin.gestures.gestures
import com.mapbox.maps.plugin.gestures.removeOnMapClickListener
import com.mapbox.maps.plugin.locationcomponent.location
import com.mapbox.maps.plugin.scalebar.scalebar
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.ceil

private const val ROUTE_SOURCE_ID = "llegate-route-source"
private const val ROUTE_LAYER_ID = "llegate-route-layer"
private const val DESTINATION_SOURCE_ID = "llegate-destination-source"
private const val DESTINATION_LAYER_ID = "llegate-destination-layer"
private const val DRIVER_SOURCE_ID = "llegate-driver-source"
private const val DRIVER_HALO_LAYER_ID = "llegate-driver-halo-layer"
private const val DRIVER_LAYER_ID = "llegate-driver-layer"
private fun demoDriverSourceId(serviceType: ServiceType) =
    "llegate-demo-${serviceType.name.lowercase()}-source"

private val routeHttpClient = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(12, TimeUnit.SECONDS)
    .build()

private data class RoadRoute(
    val points: List<Point>,
    val distanceKm: Double,
    val durationMinutes: Int,
    val instructions: List<RoadGuidanceStep>,
    val origin: Point,
    val destination: Point
) {
    fun asRouteInfo() = RoadRouteInfo(
        points = points.map { point ->
            LocationPoint(
                title = "Punto de ruta",
                subtitle = "",
                lat = point.latitude(),
                lng = point.longitude()
            )
        },
        distanceKm = distanceKm,
        durationMinutes = durationMinutes,
        steps = instructions
    )
}

fun updateMapboxRoute(
    mapboxMap: MapboxMap,
    origin: Point,
    destination: Point,
    routePoints: List<Point> = listOf(origin, destination)
) {
    setMapboxRoutePoints(
        mapboxMap,
        routePoints.takeIf { it.size >= 2 } ?: listOf(origin, destination)
    )
}

private fun setMapboxRoutePoints(mapboxMap: MapboxMap, points: List<Point>) {
    val style = mapboxMap.style ?: return
    val source = style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE_ID) ?: return
    val collection = if (points.size >= 2) {
        FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(points)))
    } else {
        FeatureCollection.fromFeatures(emptyArray())
    }
    source.featureCollection(collection)
}

private fun installRouteLayer(style: Style) {
    style.addSource(
        geoJsonSource(ROUTE_SOURCE_ID) {
            featureCollection(FeatureCollection.fromFeatures(emptyArray()))
        }
    )
    style.addLayer(
        lineLayer(ROUTE_LAYER_ID, ROUTE_SOURCE_ID) {
            lineColor("#00E676")
            lineWidth(5.5)
            lineCap(LineCap.ROUND)
            lineJoin(LineJoin.ROUND)
            lineOpacity(0.92)
        }
    )
    style.addSource(
        geoJsonSource(DESTINATION_SOURCE_ID) {
            featureCollection(FeatureCollection.fromFeatures(emptyArray()))
        }
    )
    style.addLayer(
        circleLayer(DESTINATION_LAYER_ID, DESTINATION_SOURCE_ID) {
            circleColor("#FF3B30")
            circleRadius(9.0)
            circleStrokeColor("#FFFFFF")
            circleStrokeWidth(3.0)
        }
    )
    style.addSource(
        geoJsonSource(DRIVER_SOURCE_ID) {
            featureCollection(FeatureCollection.fromFeatures(emptyArray()))
        }
    )
    style.addLayer(
        circleLayer(DRIVER_HALO_LAYER_ID, DRIVER_SOURCE_ID) {
            circleColor("#FFD200")
            circleRadius(18.0)
            circleOpacity(0.22)
        }
    )
    style.addLayer(
        circleLayer(DRIVER_LAYER_ID, DRIVER_SOURCE_ID) {
            circleColor("#FFD200")
            circleRadius(8.0)
            circleStrokeColor("#FFFFFF")
            circleStrokeWidth(3.0)
        }
    )
    ServiceType.values().forEach { serviceType ->
        val sourceId = demoDriverSourceId(serviceType)
        style.addSource(
            geoJsonSource(sourceId) {
                featureCollection(FeatureCollection.fromFeatures(emptyArray()))
            }
        )
        style.addLayer(
            circleLayer("$sourceId-layer", sourceId) {
                circleColor(demoDriverColor(serviceType))
                circleRadius(9.0)
                circleStrokeColor("#FFFFFF")
                circleStrokeWidth(2.5)
                circleOpacity(0.96)
            }
        )
    }
}

private fun demoDriverColor(serviceType: ServiceType): String = when (serviceType) {
    ServiceType.MOTO -> "#FFD200"
    ServiceType.CAR -> "#38BDF8"
    ServiceType.DELIVERY -> "#4ADE80"
}

private fun setMapboxDemoDrivers(mapboxMap: MapboxMap, pilots: List<DemoPilot>) {
    val style = mapboxMap.style ?: return
    ServiceType.values().forEach { serviceType ->
        val source = style.getSourceAs<GeoJsonSource>(demoDriverSourceId(serviceType)) ?: return@forEach
        val features = pilots
            .filter { it.serviceType == serviceType }
            .map { Feature.fromGeometry(Point.fromLngLat(it.location.lng, it.location.lat)) }
            .toTypedArray()
        source.featureCollection(FeatureCollection.fromFeatures(features))
    }
}

private fun setMapboxDestination(mapboxMap: MapboxMap, destination: Point?) {
    val source = mapboxMap.style?.getSourceAs<GeoJsonSource>(DESTINATION_SOURCE_ID) ?: return
    source.featureCollection(
        destination?.let { FeatureCollection.fromFeature(Feature.fromGeometry(it)) }
            ?: FeatureCollection.fromFeatures(emptyArray())
    )
}

private fun setMapboxDriver(mapboxMap: MapboxMap, driver: Point?) {
    val source = mapboxMap.style?.getSourceAs<GeoJsonSource>(DRIVER_SOURCE_ID) ?: return
    source.featureCollection(
        driver?.let { FeatureCollection.fromFeature(Feature.fromGeometry(it)) }
            ?: FeatureCollection.fromFeatures(emptyArray())
    )
}

private suspend fun requestRoadRoute(origin: Point, destination: Point): RoadRoute =
    suspendCancellableCoroutine { continuation ->
        val url = "https://router.project-osrm.org/route/v1/driving/" +
            "${origin.longitude()},${origin.latitude()};" +
            "${destination.longitude()},${destination.latitude()}?overview=full&geometries=geojson&steps=true"
        val request = Request.Builder().url(url).get().build()
        val call = routeHttpClient.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val routeResult = response.use {
                        if (!it.isSuccessful) throw IOException("OSRM respondió HTTP ${it.code}.")
                        val body = it.body?.string()
                            ?: throw IOException("OSRM devolvió una respuesta vacía.")
                        val route = JSONObject(body)
                            .getJSONArray("routes")
                            .optJSONObject(0)
                            ?: throw IllegalStateException("OSRM no encontró una ruta vial.")
                        val distanceKm = route.getDouble("distance") / 1000.0
                        val durationMinutes = ceil(route.getDouble("duration") / 60.0)
                            .toInt()
                            .coerceAtLeast(1)
                        val instructions = parseOsrmGuidanceSteps(route)
                        val coordinates = route.getJSONObject("geometry").getJSONArray("coordinates")
                        val points = List(coordinates.length()) { index ->
                            val coordinate = coordinates.getJSONArray(index)
                            val longitude = coordinate.getDouble(0)
                            val latitude = coordinate.getDouble(1)
                            if (!longitude.isFinite() || !latitude.isFinite() ||
                                longitude !in -180.0..180.0 || latitude !in -90.0..90.0
                            ) {
                                throw IllegalStateException("OSRM devolvió coordenadas inválidas.")
                            }
                            Point.fromLngLat(longitude, latitude)
                        }
                        if (points.size < 2 || !distanceKm.isFinite() || distanceKm <= 0.0) {
                            throw IllegalStateException("OSRM devolvió una ruta vacía o inválida.")
                        }
                        RoadRoute(
                            points = points,
                            distanceKm = distanceKm,
                            durationMinutes = durationMinutes,
                            instructions = instructions,
                            origin = origin,
                            destination = destination
                        )
                    }
                    if (continuation.isActive) continuation.resume(routeResult)
                } catch (failure: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(failure)
                } catch (failure: JSONException) {
                    if (continuation.isActive) continuation.resumeWithException(failure)
                } catch (failure: IllegalStateException) {
                    if (continuation.isActive) continuation.resumeWithException(failure)
                }
            }
        })
    }

@Composable
fun MapboxDarkMapScreen(
    modifier: Modifier = Modifier,
    currentMapStyle: LlegateMapStyle = LlegateMapStyle.DARK,
    origin: LocationPoint? = null,
    selectedDestination: LocationPoint? = null,
    onMapCenterChanged: (Point) -> Unit = {},
    onRouteDistanceChanged: (Double?) -> Unit = {},
    onRoadRouteChanged: (RoadRouteInfo?) -> Unit = {},
    onRoadRouteLoadingChanged: (Boolean) -> Unit = {},
    onRoadRouteErrorChanged: (String?) -> Unit = {},
    fitRouteRequest: Int = 0,
    zoomInRequest: Int = 0,
    zoomOutRequest: Int = 0,
    locationPermissionGranted: Boolean? = null,
    gpsLocation: GpsLocation? = null,
    followUserLocation: Boolean = true,
    onUserMovedMap: () -> Unit = {},
    enableDestinationSelection: Boolean = false,
    driverLocation: LocationPoint? = null,
    demoPilots: List<DemoPilot> = emptyList(),
    onFallbackToStreets: (() -> Unit)? = null
) {
    val accessToken = stringResource(R.string.mapbox_access_token)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var localLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    val hasLocationPermission = locationPermissionGranted ?: localLocationPermission
    var isStyleLoaded by remember { mutableStateOf(false) }
    var isStyleLoading by remember { mutableStateOf(false) }
    var mapboxLoadingError by remember { mutableStateOf(accessToken.isBlank()) }
    var mapboxTileError by remember { mutableStateOf(false) }
    var satelliteFallbackNotice by remember { mutableStateOf(false) }
    var styleRetryRequest by remember { mutableStateOf(0) }
    var roadRoute by remember { mutableStateOf<RoadRoute?>(null) }
    var isRouteLoading by remember { mutableStateOf(false) }
    var lastFitRequest by remember { mutableStateOf(0) }
    val mapViewState = remember { mutableStateOf<MapView?>(null) }
    val currentOnMapCenterChanged by rememberUpdatedState(onMapCenterChanged)
    val currentOnRouteDistanceChanged by rememberUpdatedState(onRouteDistanceChanged)
    val currentOnRoadRouteChanged by rememberUpdatedState(onRoadRouteChanged)
    val currentOnRoadRouteLoadingChanged by rememberUpdatedState(onRoadRouteLoadingChanged)
    val currentOnRoadRouteErrorChanged by rememberUpdatedState(onRoadRouteErrorChanged)
    val currentOnFallbackToStreets by rememberUpdatedState(onFallbackToStreets)
    val currentOnUserMovedMap by rememberUpdatedState(onUserMovedMap)
    val latestMapStyle by rememberUpdatedState(currentMapStyle)
    val latestOrigin by rememberUpdatedState(origin)
    val latestDestination by rememberUpdatedState(selectedDestination)
    val latestRoadRoute by rememberUpdatedState(roadRoute)
    val latestDriverLocation by rememberUpdatedState(driverLocation)
    val latestDemoPilots by rememberUpdatedState(demoPilots)
    val destinationSelectionEnabled by rememberUpdatedState(enableDestinationSelection)
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        localLocationPermission =
            permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
    }

    LaunchedEffect(locationPermissionGranted) {
        if (locationPermissionGranted == null && !localLocationPermission) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = {
                MapView(context).apply {
                    isClickable = true
                    isFocusable = true
                    gestures.updateSettings {
                        rotateEnabled = true
                        pinchToZoomEnabled = true
                        scrollEnabled = true
                        pitchEnabled = true
                        doubleTapToZoomInEnabled = true
                        doubleTouchToZoomOutEnabled = true
                        quickZoomEnabled = true
                    }
                    scalebar.updateSettings {
                        enabled = false
                    }
                    mapViewState.value = this
                    mapboxMap.setCamera(
                        CameraOptions.Builder()
                            .center(Point.fromLngLat(-67.4894, 10.0386))
                            .zoom(14.5)
                            .build()
                    )
                }
            },
            update = {}
        )

        if (!isStyleLoaded) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .testTag("map_style_loading"),
                onClick = { if (mapboxLoadingError) styleRetryRequest += 1 },
                shape = RoundedCornerShape(12.dp),
                color = Asphalt900.copy(alpha = 0.94f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (mapboxLoadingError) {
                        Text(
                            text = "No cargó el mapa. Toca para reintentar.",
                            color = Stone100,
                            fontSize = 12.sp
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = RacingYellow500
                        )
                        Text(
                            text = "Cargando mapa…",
                            color = Stone100,
                            modifier = Modifier.padding(start = 10.dp)
                        )
                    }
                }
            }
        }

        if ((isStyleLoaded && mapboxTileError) || satelliteFallbackNotice) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 180.dp, start = 16.dp, end = 16.dp),
                shape = RoundedCornerShape(12.dp),
                color = Asphalt900.copy(alpha = 0.96f)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (satelliteFallbackNotice) {
                            "Mapbox no entregó imágenes satelitales; volvimos a Calles."
                        } else {
                            "No cargaron imágenes del mapa. Revisa conexión o límite de Mapbox."
                        },
                        color = Stone100,
                        fontSize = 12.sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!satelliteFallbackNotice) {
                            TextButton(onClick = { styleRetryRequest += 1 }) {
                                Text("Reintentar")
                            }
                        }
                        if (!satelliteFallbackNotice &&
                            currentMapStyle == LlegateMapStyle.SATELLITE &&
                            onFallbackToStreets != null
                        ) {
                            TextButton(onClick = onFallbackToStreets) {
                                Text("Usar Calles")
                            }
                        }
                    }
                }
            }
        }
    }

    val mapView = mapViewState.value

    LaunchedEffect(mapView, currentMapStyle, mapboxTileError) {
        if (mapView == null || !mapboxTileError ||
            currentMapStyle != LlegateMapStyle.SATELLITE ||
            currentOnFallbackToStreets == null
        ) {
            return@LaunchedEffect
        }
        delay(1_500L)
        if (mapboxTileError && latestMapStyle == LlegateMapStyle.SATELLITE) {
            satelliteFallbackNotice = true
            currentOnFallbackToStreets?.invoke()
        }
    }

    LaunchedEffect(satelliteFallbackNotice) {
        if (!satelliteFallbackNotice) return@LaunchedEffect
        delay(6_000L)
        satelliteFallbackNotice = false
    }

    DisposableEffect(mapView, lifecycleOwner) {
        if (mapView == null) {
            onDispose {}
        } else {
            var isStarted = false
            var isResumed = false
            var isDestroyed = false

            fun syncMapLifecycle() {
                val state = lifecycleOwner.lifecycle.currentState
                if (!isDestroyed && !isStarted && state.isAtLeast(Lifecycle.State.STARTED)) {
                    mapView.onStart()
                    isStarted = true
                }
                if (!isDestroyed && !isResumed && state.isAtLeast(Lifecycle.State.RESUMED)) {
                    mapView.onResume()
                    isResumed = true
                }
                if (isStarted && !state.isAtLeast(Lifecycle.State.STARTED)) {
                    mapView.onStop()
                    isStarted = false
                }
            }

            val observer = LifecycleEventObserver { _, _ -> syncMapLifecycle() }
            lifecycleOwner.lifecycle.addObserver(observer)
            // AndroidView puede crearse cuando la actividad ya está RESUMED.
            // En ese caso no llegará ningún ON_START/ON_RESUM futuro al observador.
            syncMapLifecycle()
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                if (!isDestroyed) {
                    if (isStarted) mapView.onStop()
                    mapView.onDestroy()
                    isDestroyed = true
                }
            }
        }
    }

    LaunchedEffect(mapView, zoomInRequest) {
        if (mapView == null || zoomInRequest <= 0) return@LaunchedEffect
        val targetZoom = (mapView.mapboxMap.cameraState.zoom + 1.0).coerceAtMost(22.0)
        mapView.mapboxMap.easeTo(
            CameraOptions.Builder().zoom(targetZoom).build(),
            MapAnimationOptions.Builder().duration(220L).build()
        )
    }

    LaunchedEffect(mapView, zoomOutRequest) {
        if (mapView == null || zoomOutRequest <= 0) return@LaunchedEffect
        val targetZoom = (mapView.mapboxMap.cameraState.zoom - 1.0).coerceAtLeast(0.0)
        mapView.mapboxMap.easeTo(
            CameraOptions.Builder().zoom(targetZoom).build(),
            MapAnimationOptions.Builder().duration(220L).build()
        )
    }

    LaunchedEffect(mapView, gpsLocation, followUserLocation) {
        if (mapView == null || !followUserLocation || gpsLocation == null) return@LaunchedEffect
        val target = Point.fromLngLat(gpsLocation.longitude, gpsLocation.latitude)
        val camera = mapView.mapboxMap.cameraState
        val centerDelta = abs(camera.center.latitude() - target.latitude()) +
            abs(camera.center.longitude() - target.longitude())
        // Evita reiniciar una animación de 850 ms por cada lectura GPS cuando
        // el usuario está quieto; solo se corrige la cámara si vale la pena.
        if (centerDelta < 0.00004 && abs(camera.zoom - 16.2) < 0.05) return@LaunchedEffect
        mapView.mapboxMap.flyTo(
            CameraOptions.Builder()
                .center(target)
                .zoom(16.2)
                .build(),
            MapAnimationOptions.Builder().duration(850L).build()
        )
    }

    val originLat = origin?.lat
    val originLng = origin?.lng
    val destinationLat = selectedDestination?.lat
    val destinationLng = selectedDestination?.lng

    LaunchedEffect(mapView, currentMapStyle, styleRetryRequest) {
        if (mapView == null) return@LaunchedEffect
        isStyleLoaded = false
        isStyleLoading = true
        mapboxLoadingError = false
        mapboxTileError = false
        val requestedStyle = currentMapStyle
        mapView.mapboxMap.loadStyle(requestedStyle.styleUri) { style ->
            if (mapViewState.value !== mapView || latestMapStyle != requestedStyle) {
                return@loadStyle
            }
            installRouteLayer(style)
            setMapboxDemoDrivers(mapView.mapboxMap, latestDemoPilots)
            val route = latestRoadRoute
            val activeOrigin = latestOrigin
            val activeDestination = latestDestination
            if (route != null &&
                activeOrigin?.tieneCoordenadas == true &&
                activeDestination?.tieneCoordenadas == true &&
                route.origin.longitude() == activeOrigin.lng &&
                route.origin.latitude() == activeOrigin.lat &&
                route.destination.longitude() == activeDestination.lng &&
                route.destination.latitude() == activeDestination.lat
            ) {
                updateMapboxRoute(
                    mapView.mapboxMap,
                    Point.fromLngLat(activeOrigin.lng, activeOrigin.lat),
                    Point.fromLngLat(activeDestination.lng, activeDestination.lat),
                    route.points
                )
            }
            setMapboxDestination(
                mapView.mapboxMap,
                activeDestination?.takeIf { it.tieneCoordenadas }
                    ?.let { Point.fromLngLat(it.lng, it.lat) }
            )
            setMapboxDriver(
                mapView.mapboxMap,
                latestDriverLocation?.takeIf { it.tieneCoordenadas }
                    ?.let { Point.fromLngLat(it.lng, it.lat) }
            )
            isStyleLoading = false
            isStyleLoaded = true
        }
    }

    LaunchedEffect(mapView, currentMapStyle, styleRetryRequest, isStyleLoaded) {
        if (mapView == null || isStyleLoaded) return@LaunchedEffect
        delay(12_000L)
        if (!isStyleLoaded && latestMapStyle == currentMapStyle) {
            Log.w("MapboxView", "El estilo ${currentMapStyle.label} no cargó; se ofrece reintento.")
            mapboxLoadingError = true
        }
    }

    LaunchedEffect(mapView, originLat, originLng, destinationLat, destinationLng) {
        if (mapView == null) return@LaunchedEffect
        if (originLat == null || originLng == null ||
            destinationLat == null || destinationLng == null ||
            originLat !in -90.0..90.0 || originLng !in -180.0..180.0 ||
            destinationLat !in -90.0..90.0 || destinationLng !in -180.0..180.0 ||
            (originLat == 0.0 && originLng == 0.0) ||
            (destinationLat == 0.0 && destinationLng == 0.0)
        ) {
            roadRoute = null
            isRouteLoading = false
            setMapboxRoutePoints(mapView.mapboxMap, emptyList())
            currentOnRouteDistanceChanged(null)
            currentOnRoadRouteChanged(null)
            currentOnRoadRouteLoadingChanged(false)
            currentOnRoadRouteErrorChanged(null)
            return@LaunchedEffect
        }

        val routeOrigin = Point.fromLngLat(originLng, originLat)
        val routeDestination = Point.fromLngLat(destinationLng, destinationLat)
        roadRoute = null
        isRouteLoading = true
        if (isStyleLoaded) setMapboxRoutePoints(mapView.mapboxMap, emptyList())
        currentOnRouteDistanceChanged(null)
        currentOnRoadRouteChanged(null)
        currentOnRoadRouteLoadingChanged(true)
        currentOnRoadRouteErrorChanged(null)

        try {
            delay(300)
            val route = requestRoadRoute(routeOrigin, routeDestination)
            roadRoute = route
            isRouteLoading = false
            currentOnRouteDistanceChanged(route.distanceKm)
            currentOnRoadRouteChanged(route.asRouteInfo())
            currentOnRoadRouteLoadingChanged(false)
        } catch (failure: IOException) {
            isRouteLoading = false
            currentOnRoadRouteChanged(null)
            currentOnRoadRouteLoadingChanged(false)
            currentOnRoadRouteErrorChanged(failure.message)
            Log.w("MapboxView", "No se pudo obtener la geometría vial de OSRM.", failure)
        } catch (failure: JSONException) {
            isRouteLoading = false
            currentOnRoadRouteChanged(null)
            currentOnRoadRouteLoadingChanged(false)
            currentOnRoadRouteErrorChanged("OSRM devolvió una ruta inválida.")
            Log.w("MapboxView", "OSRM devolvió una ruta inválida.", failure)
        } catch (failure: IllegalStateException) {
            isRouteLoading = false
            currentOnRoadRouteChanged(null)
            currentOnRoadRouteLoadingChanged(false)
            currentOnRoadRouteErrorChanged("OSRM devolvió datos de ruta inválidos.")
            Log.w("MapboxView", "OSRM devolvió datos de ruta inválidos.", failure)
        }
    }

    LaunchedEffect(mapView, isStyleLoaded, roadRoute, originLat, originLng, destinationLat, destinationLng) {
        if (mapView == null || !isStyleLoaded || isStyleLoading) return@LaunchedEffect
        val route = roadRoute
        if (route != null &&
            originLat != null && originLng != null &&
            destinationLat != null && destinationLng != null &&
            route.origin.longitude() == originLng &&
            route.origin.latitude() == originLat &&
            route.destination.longitude() == destinationLng &&
            route.destination.latitude() == destinationLat
        ) {
            updateMapboxRoute(
                mapView.mapboxMap,
                Point.fromLngLat(originLng, originLat),
                Point.fromLngLat(destinationLng, destinationLat),
                route.points
            )
        } else {
            setMapboxRoutePoints(mapView.mapboxMap, emptyList())
        }
    }

    // El marcador se mueve con la coordenada, pero la cámara solo se centra al entrar
    // en el selector: arrastrar el pin nunca debe hacer saltar el mapa debajo del dedo.
    LaunchedEffect(mapView, isStyleLoaded, destinationLat, destinationLng) {
        if (mapView == null || !isStyleLoaded) return@LaunchedEffect
        setMapboxDestination(
            mapView.mapboxMap,
            destinationLat?.takeIf { it != 0.0 }?.let { lat ->
                destinationLng?.takeIf { it != 0.0 }?.let { lng -> Point.fromLngLat(lng, lat) }
            }
        )
    }

    LaunchedEffect(mapView, isStyleLoaded, driverLocation?.lat, driverLocation?.lng) {
        if (mapView == null || !isStyleLoaded) return@LaunchedEffect
        setMapboxDriver(
            mapView.mapboxMap,
            driverLocation?.takeIf { it.tieneCoordenadas }
                ?.let { Point.fromLngLat(it.lng, it.lat) }
        )
    }

    LaunchedEffect(mapView, isStyleLoaded, demoPilots) {
        if (mapView == null || !isStyleLoaded) return@LaunchedEffect
        setMapboxDemoDrivers(mapView.mapboxMap, demoPilots)
    }

    LaunchedEffect(mapView, enableDestinationSelection) {
        if (mapView == null || !enableDestinationSelection) return@LaunchedEffect
        val center = selectedDestination?.takeIf { it.tieneCoordenadas }
            ?.let { Point.fromLngLat(it.lng, it.lat) }
            ?: origin?.takeIf { it.tieneCoordenadas }?.let { Point.fromLngLat(it.lng, it.lat) }
            ?: return@LaunchedEffect
        mapView.mapboxMap.flyTo(CameraOptions.Builder().center(center).zoom(16.0).build())
    }

    LaunchedEffect(
        mapView,
        fitRouteRequest,
        roadRoute,
        isRouteLoading,
        originLat,
        originLng,
        destinationLat,
        destinationLng
    ) {
        if (mapView == null || fitRouteRequest == 0 || fitRouteRequest == lastFitRequest) {
            return@LaunchedEffect
        }
        if (isRouteLoading) return@LaunchedEffect
        val routeCoordinates = roadRoute?.points?.takeIf { it.size >= 2 } ?: listOfNotNull(
            originLat?.let { lat -> originLng?.let { lng -> Point.fromLngLat(lng, lat) } },
            destinationLat?.let { lat -> destinationLng?.let { lng -> Point.fromLngLat(lng, lat) } }
        )
        if (routeCoordinates.size >= 2) {
            val density = mapView.resources.displayMetrics.density
            mapView.mapboxMap.cameraForCoordinates(
                routeCoordinates,
                CameraOptions.Builder().build(),
                EdgeInsets(180.0 * density, 48.0 * density, 300.0 * density, 48.0 * density),
                14.5,
                null
            ) { cameraOptions ->
                mapView.mapboxMap.flyTo(cameraOptions)
            }
        }
        lastFitRequest = fitRouteRequest
    }

    DisposableEffect(mapView) {
        if (mapView == null) {
            onDispose {}
        } else {
            val loadingErrorSubscription = mapView.mapboxMap.subscribeMapLoadingError {
                if (!isStyleLoaded) {
                    mapboxLoadingError = true
                } else {
                    mapboxTileError = true
                }
            }
            var lastReportedCenter = latestDestination?.takeIf { it.tieneCoordenadas }
                ?.let { Point.fromLngLat(it.lng, it.lat) }
                ?: latestOrigin?.takeIf { it.tieneCoordenadas }
                    ?.let { Point.fromLngLat(it.lng, it.lat) }
                ?: mapView.mapboxMap.cameraState.center
            var programmaticCenter: Point? = null
            val pendingCenterUpdate = object : Runnable {
                override fun run() {
                    if (destinationSelectionEnabled) {
                        val center = mapView.mapboxMap.cameraState.center
                        val target = programmaticCenter
                        if (target != null) {
                            if (abs(center.latitude() - target.latitude()) > 0.00001 ||
                                abs(center.longitude() - target.longitude()) > 0.00001
                            ) {
                                return
                            }
                            programmaticCenter = null
                        }
                        if (abs(center.latitude() - lastReportedCenter.latitude()) > 0.000001 ||
                            abs(center.longitude() - lastReportedCenter.longitude()) > 0.000001
                        ) {
                            lastReportedCenter = center
                            currentOnUserMovedMap()
                            currentOnMapCenterChanged(center)
                        }
                    }
                }
            }
            fun scheduleCenterUpdate() {
                mapView.removeCallbacks(pendingCenterUpdate)
                mapView.postDelayed(pendingCenterUpdate, 180L)
            }

            val moveListener = object : OnMoveListener {
                override fun onMoveBegin(detector: MoveGestureDetector) {
                    programmaticCenter = null
                    currentOnUserMovedMap()
                }

                override fun onMove(detector: MoveGestureDetector): Boolean {
                    // Algunos dispositivos no emiten mapIdle tras un arrastre.
                    // El último evento de movimiento programa el centro final.
                    scheduleCenterUpdate()
                    return false
                }

                override fun onMoveEnd(detector: MoveGestureDetector) {
                    scheduleCenterUpdate()
                }
            }
            mapView.gestures.addOnMoveListener(moveListener)
            val clickListener = OnMapClickListener { point ->
                if (!destinationSelectionEnabled) {
                    false
                } else {
                    // El punto tocado se convierte en el centro del mapa. El pin
                    // y la dirección siempre salen de esa misma coordenada.
                    currentOnUserMovedMap()
                    lastReportedCenter = point
                    programmaticCenter = point
                    currentOnMapCenterChanged(point)
                    mapView.mapboxMap.flyTo(
                        CameraOptions.Builder().center(point).build(),
                        MapAnimationOptions.Builder().duration(220L).build()
                    )
                    true
                }
            }
            mapView.gestures.addOnMapClickListener(clickListener)
            val mapIdleSubscription = mapView.mapboxMap.subscribeMapIdle {
                // Respaldo para movimientos programados y cambios de zoom.
                if (destinationSelectionEnabled) {
                    mapView.removeCallbacks(pendingCenterUpdate)
                    pendingCenterUpdate.run()
                }
            }
            val cameraChangedSubscription = mapView.mapboxMap.subscribeCameraChanged {
                // Es el evento fiable durante arrastres y animaciones. El debounce
                // evita geocodificar y pedir ruta en cada fotograma.
                scheduleCenterUpdate()
            }

            onDispose {
                mapView.removeCallbacks(pendingCenterUpdate)
                mapView.gestures.removeOnMoveListener(moveListener)
                mapView.gestures.removeOnMapClickListener(clickListener)
                mapIdleSubscription.cancel()
                cameraChangedSubscription.cancel()
                loadingErrorSubscription.cancel()
            }
        }
    }

    DisposableEffect(mapView, hasLocationPermission) {
        if (mapView == null) {
            onDispose {}
        } else {
            mapView.location.updateSettings {
                enabled = hasLocationPermission
                pulsingEnabled = hasLocationPermission
            }
            onDispose {
                mapView.location.updateSettings { enabled = false }
            }
        }
    }
}
