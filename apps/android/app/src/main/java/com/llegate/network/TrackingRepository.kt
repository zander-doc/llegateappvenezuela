package com.llegate.network

import android.os.SystemClock
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Ubicación remota del piloto con frescura basada en el reloj monótono del dispositivo. */
data class RemoteDriverLocation(
    val tripId: String,
    val driverId: String?,
    val sequence: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
    val speedMetersPerSecond: Float?,
    val bearingDegrees: Float?,
    val ageSeconds: Double,
    val online: Boolean,
    val receivedAtElapsedRealtime: Long = SystemClock.elapsedRealtime()
) {
    fun currentAgeSeconds(nowElapsedRealtime: Long = SystemClock.elapsedRealtime()): Double =
        ageSeconds + ((nowElapsedRealtime - receivedAtElapsedRealtime) / 1_000.0).coerceAtLeast(0.0)

    fun isStale(nowElapsedRealtime: Long = SystemClock.elapsedRealtime()): Boolean =
        !online || currentAgeSeconds(nowElapsedRealtime) > 15.0
}

data class LocationUpload(
    val sequence: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
    val speedMetersPerSecond: Float?,
    val bearingDegrees: Float?,
    val deviceTime: String = deviceTimeIso()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("secuencia", sequence)
        put("lat", latitude)
        put("lng", longitude)
        put("capturado_en", deviceTime)
    }
}

data class RealtimeTicket(
    val ticket: String,
    val wsUrl: String,
    val protocol: String
)

class TrackingRepository(private val http: AuthorizedClient) {
    suspend fun publicarUbicacion(tripId: String, location: LocationUpload): RemoteDriverLocation? =
        publicarPayload(tripId, location.toJson())

    suspend fun publicarPayload(tripId: String, payload: JSONObject): RemoteDriverLocation? {
        val json = http.post("/trips/$tripId/ubicacion", payload)
        return remoteLocationFrom(json, tripId)
    }

    suspend fun obtenerUbicacion(tripId: String): RemoteDriverLocation? {
        val json = http.get("/trips/$tripId/ubicacion")
        return remoteLocationFrom(json, tripId)
    }

    suspend fun crearTicketRealtime(tripId: String): RealtimeTicket {
        val json = http.post("/trips/$tripId/realtime-ticket", JSONObject())
        val ticket = json.stringOrNull("ticket")?.takeIf { it.length in 20..128 }
            ?: throw ApiException(502, "ticket_invalido", "El servidor no emitió un ticket válido.")
        val wsUrl = json.stringOrNull("ws_url")
            ?: throw ApiException(502, "realtime_invalido", "El servidor no indicó el canal de tracking.")
        val protocol = json.stringOr("protocolo", "llegate-realtime-v1")
        return RealtimeTicket(ticket, wsUrl, protocol)
    }
}

private fun deviceTimeIso(): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}.format(Date())

internal fun remoteLocationFrom(envelope: JSONObject?, fallbackTripId: String): RemoteDriverLocation? {
    if (envelope == null) return null
    val json = envelope.optJSONObject("ubicacion")
        ?: envelope.optJSONObject("location")
        ?: envelope.optJSONObject("ultima_ubicacion")
        ?: return null
    val latitude = json.doubleOrNull("lat") ?: json.doubleOrNull("latitude") ?: return null
    val longitude = json.doubleOrNull("lng") ?: json.doubleOrNull("longitude") ?: return null
    if (!latitude.isFinite() || !longitude.isFinite() ||
        latitude !in -90.0..90.0 || longitude !in -180.0..180.0
    ) return null
    val ageMilliseconds = envelope.doubleOrNull("antiguedad_ms")
        ?: json.doubleOrNull("age_ms")
    val ageSeconds = when {
        ageMilliseconds != null -> ageMilliseconds / 1_000.0
        else -> envelope.doubleOrNull("age_seconds")
            ?: json.doubleOrNull("age_seconds")
            ?: 0.0
    }
    val online = when {
        envelope.has("online") -> envelope.boolOr("online", true)
        envelope.has("fresca") -> envelope.boolOr("activo", true) && envelope.boolOr("fresca", false)
        envelope.has("activo") -> envelope.boolOr("activo", true)
        envelope.stringOrNull("tipo") == "tracking_closed" -> false
        else -> true
    }
    return RemoteDriverLocation(
        tripId = envelope.stringOrNull("viaje_id")
            ?: envelope.stringOrNull("trip_id")
            ?: json.stringOrNull("viaje_id")
            ?: fallbackTripId,
        driverId = envelope.stringOrNull("conductor_id")
            ?: json.stringOrNull("conductor_id")
            ?: json.stringOrNull("driver_id"),
        sequence = json.longOr("secuencia", json.longOr("sequence")),
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = (json.doubleOrNull("accuracy_m") ?: json.doubleOrNull("accuracy_meters"))?.toFloat(),
        speedMetersPerSecond = (json.doubleOrNull("speed_mps") ?: json.doubleOrNull("speed_meters_per_second"))?.toFloat(),
        bearingDegrees = (json.doubleOrNull("bearing_deg") ?: json.doubleOrNull("bearing_degrees"))?.toFloat(),
        ageSeconds = ageSeconds.coerceAtLeast(0.0),
        online = online
    )
}
