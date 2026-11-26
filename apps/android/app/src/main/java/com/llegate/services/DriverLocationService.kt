package com.llegate.services

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.llegate.MainActivity
import com.llegate.R
import com.llegate.data.SessionStore
import com.llegate.network.ApiClient
import com.llegate.network.ApiException
import com.llegate.network.AuthorizedClient
import com.llegate.network.LocationUpload
import com.llegate.network.TrackingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.abs

/** Tracking del piloto que continúa aunque la pantalla del viaje pase a segundo plano. */
class DriverLocationService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pendingUploads = Channel<JSONObject>(Channel.CONFLATED)
    private lateinit var state: TrackingStateStore
    private lateinit var repository: TrackingRepository
    private var client: FusedLocationProviderClient? = null
    private var callback: LocationCallback? = null
    private var tripId: String? = null
    private var uploadJob: kotlinx.coroutines.Job? = null

    override fun onCreate() {
        super.onCreate()
        state = TrackingStateStore(this)
        repository = TrackingRepository(AuthorizedClient(ApiClient(), SessionStore(this)))
        createNotificationChannel()
        uploadJob = scope.launch {
            for (payload in pendingUploads) {
                var retryDelay = 3_000L
                while (isActive) {
                    val activeTrip = tripId ?: return@launch
                    try {
                        repository.publicarPayload(activeTrip, payload)
                        state.clearPendingIfMatches(activeTrip, payload.optLong("secuencia", -1L))
                        break
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (failure: ApiException) {
                        val permanent = failure.httpStatus in setOf(400, 401, 403, 404, 409, 410, 422)
                        if (permanent) {
                            state.clearPending()
                            stopTracking(clearState = true)
                            return@launch
                        }
                    } catch (_: Exception) {
                        // Sin red o error temporal: el payload persistido se reintenta.
                    }
                    delay(retryDelay)
                    retryDelay = (retryDelay * 2).coerceAtMost(30_000L)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTracking(clearState = true)
            return START_NOT_STICKY
        }
        val requestedTrip = intent?.getStringExtra(EXTRA_TRIP_ID)
            ?: state.activeTripId()
            ?: return stopWithoutForeground()

        if (!hasLocationPermission()) {
            stopTracking(clearState = false)
            return START_NOT_STICKY
        }

        if (!startForegroundNotification()) {
            stopTracking(clearState = false)
            return START_NOT_STICKY
        }

        if (tripId != requestedTrip) {
            tripId = requestedTrip
            state.startTrip(requestedTrip)
            state.pending()?.let { pendingUploads.trySend(it) }
            startLocationUpdates()
        }
        return START_STICKY
    }

    private fun startLocationUpdates() {
        if (callback != null) return
        val appContext = applicationContext
        val fused = LocationServices.getFusedLocationProviderClient(appContext)
        val locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                val latitude = location.latitude
                val longitude = location.longitude
                if (!latitude.isFinite() || !longitude.isFinite() ||
                    latitude !in -90.0..90.0 || longitude !in -180.0..180.0 ||
                    (latitude == 0.0 && longitude == 0.0)
                ) return

                val upload = LocationUpload(
                    sequence = state.nextSequence(),
                    latitude = latitude,
                    longitude = longitude,
                    accuracyMeters = if (location.accuracy.isFinite()) location.accuracy.coerceAtLeast(0f) else null,
                    speedMetersPerSecond = if (location.hasSpeed() && location.speed.isFinite()) location.speed else null,
                    bearingDegrees = if (location.hasBearing() && location.bearing.isFinite()) location.bearing else null
                )
                val payload = upload.toJson()
                state.savePending(payload)
                pendingUploads.trySend(payload)
            }
        }
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2_000L)
            .setMinUpdateIntervalMillis(1_000L)
            .setMinUpdateDistanceMeters(1f)
            .build()

        try {
            fused.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
            client = fused
            callback = locationCallback
        } catch (_: SecurityException) {
            stopTracking(clearState = false)
        } catch (_: Exception) {
            stopTracking(clearState = false)
        }
    }

    private fun stopTracking(clearState: Boolean) {
        callback?.let { activeCallback ->
            try {
                client?.removeLocationUpdates(activeCallback)
            } catch (_: SecurityException) {
                // El permiso pudo revocarse mientras el servicio seguía activo.
            }
        }
        callback = null
        client = null
        tripId = null
        if (clearState) state.clear()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopWithoutForeground(): Int {
        stopSelf()
        return START_NOT_STICKY
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun startForegroundNotification(): Boolean = try {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_location_notification)
            .setContentTitle("Llégate · Viaje activo")
            .setContentText("Compartiendo tu ubicación con el pasajero durante el viaje")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setContentIntent(contentIntent)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        true
    } catch (_: Exception) {
        false
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Ubicación durante el viaje",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notificación persistente mientras el piloto comparte su ubicación."
                setShowBadge(false)
            }
        )
    }

    override fun onDestroy() {
        callback?.let { activeCallback ->
            try {
                client?.removeLocationUpdates(activeCallback)
            } catch (_: SecurityException) {
                // Nada que limpiar si el permiso ya fue revocado.
            }
        }
        callback = null
        client = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "llegate_driver_location"
        private const val NOTIFICATION_ID = 4601
        private const val EXTRA_TRIP_ID = "trip_id"
        private const val ACTION_START = "com.llegate.action.START_DRIVER_LOCATION"
        private const val ACTION_STOP = "com.llegate.action.STOP_DRIVER_LOCATION"

        fun start(context: Context, tripId: String) {
            val intent = Intent(context, DriverLocationService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TRIP_ID, tripId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            if (TrackingStateStore(context).activeTripId() == null) return
            context.startService(
                Intent(context, DriverLocationService::class.java).apply { action = ACTION_STOP }
            )
        }

        fun resumeIfNeeded(context: Context) {
            val activeTrip = TrackingStateStore(context).activeTripId() ?: return
            start(context, activeTrip)
        }
    }
}
