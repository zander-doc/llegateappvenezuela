package com.llegate.data.geocoder

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.llegate.model.LocationPoint
import java.io.IOException
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** Sugerencias reales del geocodificador del dispositivo, sin inventar calles ni lugares. */
class AddressGeocoder(context: Context) {
    private val geocoder = Geocoder(context.applicationContext, Locale("es", "VE"))
    private val mainHandler = Handler(Looper.getMainLooper())

    suspend fun search(
        query: String,
        nearLatitude: Double? = null,
        nearLongitude: Double? = null
    ): List<LocationPoint> {
        val normalizedQuery = query.trim()
        if (normalizedQuery.length < MIN_QUERY_LENGTH) return emptyList()
        if (!Geocoder.isPresent()) {
            throw IOException("Este dispositivo no tiene un servicio de geocodificación disponible.")
        }

        val hasNearbyCenter = nearLatitude != null && nearLongitude != null &&
            nearLatitude.isFinite() && nearLongitude.isFinite() &&
            nearLatitude in -90.0..90.0 && nearLongitude in -180.0..180.0
        val nearby = if (hasNearbyCenter) {
            request(
                query = normalizedQuery,
                maxResults = MAX_RESULTS,
                bounds = nearbyBounds(nearLatitude!!, nearLongitude!!)
            )
        } else {
            emptyList()
        }
        val addresses = nearby.ifEmpty {
            request(normalizedQuery, MAX_RESULTS, bounds = null)
        }
        return mergeAddressSuggestions(
            geocoded = addresses.mapNotNull { it.asLocationPointOrNull() },
            popular = emptyList()
        )
    }

    private suspend fun request(
        query: String,
        maxResults: Int,
        bounds: Pair<DoubleArray, DoubleArray>?
    ): List<Address> = suspendCancellableCoroutine { continuation ->
        fun complete(addresses: List<Address>?) {
            if (continuation.isActive) continuation.resume(addresses.orEmpty())
        }

        fun fail() {
            if (continuation.isActive) {
                continuation.resumeWithException(
                    IOException("No se pudieron obtener sugerencias de calles.")
                )
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val listener = object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) = complete(addresses)

                override fun onError(errorMessage: String?) = fail()
            }
            try {
                if (bounds == null) {
                    geocoder.getFromLocationName(query, maxResults, listener)
                } else {
                    geocoder.getFromLocationName(
                        query,
                        maxResults,
                        bounds.first[0],
                        bounds.first[1],
                        bounds.second[0],
                        bounds.second[1],
                        listener
                    )
                }
            } catch (_: IOException) {
                fail()
            } catch (_: IllegalArgumentException) {
                fail()
            }
        } else {
            val executor = Executors.newSingleThreadExecutor()
            continuation.invokeOnCancellation { executor.shutdownNow() }
            executor.execute {
                try {
                    @Suppress("DEPRECATION")
                    val addresses = if (bounds == null) {
                        geocoder.getFromLocationName(query, maxResults)
                    } else {
                        geocoder.getFromLocationName(
                            query,
                            maxResults,
                            bounds.first[0],
                            bounds.first[1],
                            bounds.second[0],
                            bounds.second[1]
                        )
                    }
                    mainHandler.post { complete(addresses) }
                } catch (_: IOException) {
                    mainHandler.post { fail() }
                } catch (_: IllegalArgumentException) {
                    mainHandler.post { fail() }
                } finally {
                    executor.shutdown()
                }
            }
        }
    }

    private fun nearbyBounds(latitude: Double, longitude: Double): Pair<DoubleArray, DoubleArray> {
        val radiusDegrees = 0.08
        return doubleArrayOf(
            (latitude - radiusDegrees).coerceAtLeast(-90.0),
            (longitude - radiusDegrees).coerceAtLeast(-180.0)
        ) to doubleArrayOf(
            (latitude + radiusDegrees).coerceAtMost(90.0),
            (longitude + radiusDegrees).coerceAtMost(180.0)
        )
    }

    private companion object {
        const val MIN_QUERY_LENGTH = 3
        const val MAX_RESULTS = 6
    }
}

internal fun Address.asLocationPointOrNull(): LocationPoint? {
    if (!hasLatitude() || !hasLongitude()) return null
    val latitude = latitude
    val longitude = longitude
    if (!latitude.isFinite() || !longitude.isFinite() ||
        latitude !in -90.0..90.0 || longitude !in -180.0..180.0 ||
        (latitude == 0.0 && longitude == 0.0)
    ) {
        return null
    }
    val street = getAddressLine(0)?.trim().orEmpty()
    val title = street.ifBlank {
        listOfNotNull(thoroughfare, featureName).firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    }
    if (title.isBlank()) return null
    val city = locality?.trim().orEmpty().ifBlank { subAdminArea?.trim().orEmpty() }
    val state = adminArea?.trim().orEmpty()
    val country = countryName?.trim().orEmpty()
    val subtitle = listOf(city, state, country)
        .filter { it.isNotBlank() && !it.equals(title, ignoreCase = true) }
        .distinct()
        .joinToString(", ")
    return LocationPoint(
        title = title,
        subtitle = subtitle,
        lat = latitude,
        lng = longitude,
        stateName = state,
        cityName = city
    )
}

internal fun mergeAddressSuggestions(
    geocoded: List<LocationPoint>,
    popular: List<LocationPoint>
): List<LocationPoint> = (geocoded + popular)
    .filter { it.tieneCoordenadas && it.lat.isFinite() && it.lng.isFinite() }
    .distinctBy { point ->
        "${point.title.lowercase(Locale.ROOT)}:${"%.5f".format(Locale.ROOT, point.lat)}:" +
            "${"%.5f".format(Locale.ROOT, point.lng)}"
    }
    .take(8)
