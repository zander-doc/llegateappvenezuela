package com.llegate.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.llegate.model.LocationPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "user_preferences")

class UserPreferencesRepository(private val context: Context) {
    companion object {
        val ONBOARDING_COMPLETED_KEY = booleanPreferencesKey("onboarding_completed")
        private val RECENT_DESTINATIONS_KEY = stringPreferencesKey("recent_destinations")
        private val VISITED_DESTINATIONS_KEY = stringPreferencesKey("visited_destinations")
    }

    val isOnboardingCompleted: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[ONBOARDING_COMPLETED_KEY] ?: false
    }

    val recentDestinations: Flow<List<LocationPoint>> = context.dataStore.data.map { prefs ->
        DestinationHistorySerializer.decode(prefs[RECENT_DESTINATIONS_KEY])
    }

    val visitedDestinations: Flow<List<LocationPoint>> = context.dataStore.data.map { prefs ->
        DestinationHistorySerializer.decode(prefs[VISITED_DESTINATIONS_KEY])
    }

    suspend fun setOnboardingCompleted() {
        context.dataStore.edit { prefs ->
            prefs[ONBOARDING_COMPLETED_KEY] = true
        }
    }

    suspend fun addRecentDestination(point: LocationPoint) {
        addDestination(RECENT_DESTINATIONS_KEY, point)
    }

    /** Solo se llama cuando el servidor confirma un viaje finalizado y hay coordenadas. */
    suspend fun addVisitedDestination(point: LocationPoint) {
        addDestination(VISITED_DESTINATIONS_KEY, point)
    }

    private suspend fun addDestination(
        key: androidx.datastore.preferences.core.Preferences.Key<String>,
        point: LocationPoint
    ) {
        context.dataStore.edit { prefs ->
            val current = DestinationHistorySerializer.decode(prefs[key])
            prefs[key] = DestinationHistorySerializer.encode(DestinationHistorySerializer.add(current, point))
        }
    }
}
