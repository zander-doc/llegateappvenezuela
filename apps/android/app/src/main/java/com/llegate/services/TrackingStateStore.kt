package com.llegate.services

import android.content.Context
import org.json.JSONObject

/**
 * Estado mínimo para reanudar el tracking tras reiniciar el proceso. La ubicación
 * pendiente se guarda solo para reintentar el último envío y se excluye del backup.
 */
class TrackingStateStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    @Synchronized
    fun activeTripId(): String? = prefs.getString(KEY_TRIP_ID, null)?.takeIf { it.isNotBlank() }

    @Synchronized
    fun startTrip(tripId: String): Long {
        val previousTrip = activeTripId()
        val sequence = if (previousTrip == tripId) prefs.getLong(KEY_SEQUENCE, 0L) else 0L
        val editor = prefs.edit()
            .putString(KEY_TRIP_ID, tripId)
            .putLong(KEY_SEQUENCE, sequence)
        if (previousTrip != tripId) editor.remove(KEY_PENDING)
        editor.apply()
        return sequence
    }

    @Synchronized
    fun nextSequence(): Long = prefs.getLong(KEY_SEQUENCE, 0L) + 1L.also {
        prefs.edit().putLong(KEY_SEQUENCE, it).apply()
    }

    @Synchronized
    fun savePending(payload: JSONObject) {
        prefs.edit().putString(KEY_PENDING, payload.toString()).apply()
    }

    @Synchronized
    fun pending(): JSONObject? = prefs.getString(KEY_PENDING, null)
        ?.takeIf { it.isNotBlank() }
        ?.let { runCatching { JSONObject(it) }.getOrNull() }

    @Synchronized
    fun clearPending() {
        prefs.edit().remove(KEY_PENDING).apply()
    }

    /** Confirma solo el payload enviado; no borra una ubicación más nueva ni la de otro viaje. */
    @Synchronized
    fun clearPendingIfMatches(tripId: String, sequence: Long) {
        if (activeTripId() != tripId) return
        val pendiente = pending() ?: return
        if (pendiente.optLong("secuencia", -1L) == sequence) clearPending()
    }

    @Synchronized
    fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val PREFERENCES = "llegate_tracking"
        const val KEY_TRIP_ID = "trip_id"
        const val KEY_SEQUENCE = "sequence"
        const val KEY_PENDING = "pending_location"
    }
}
