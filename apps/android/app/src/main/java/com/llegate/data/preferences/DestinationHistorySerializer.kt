package com.llegate.data.preferences

import com.llegate.model.LocationPoint
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import kotlin.math.abs

/** Serialización defensiva del historial local; nunca convierte una selección en viaje completado. */
internal object DestinationHistorySerializer {
    const val MAX_ITEMS = 10
    private const val MAX_JSON_LENGTH = 16_384
    private const val COORDINATE_EPSILON = 0.00001

    fun add(existing: List<LocationPoint>, point: LocationPoint): List<LocationPoint> {
        if (!point.tieneCoordenadas || !coordenadasValidas(point.lat, point.lng)) return existing
        val normalized = point.copy(
            title = point.title.trim().take(200).ifBlank { "Destino" },
            subtitle = point.subtitle.trim().take(300),
            stateName = point.stateName.trim().take(100),
            cityName = point.cityName.trim().take(100)
        )
        return (listOf(normalized) + existing.filterNot { mismoPunto(it, normalized) })
            .take(MAX_ITEMS)
    }

    fun encode(points: List<LocationPoint>): String {
        val items = JSONArray()
        points.filter { it.tieneCoordenadas && coordenadasValidas(it.lat, it.lng) }
            .take(MAX_ITEMS)
            .forEach { point ->
                items.put(
                    JSONObject()
                        .put("title", point.title.take(200))
                        .put("subtitle", point.subtitle.take(300))
                        .put("lat", point.lat)
                        .put("lng", point.lng)
                        .put("isCurrentGps", point.isCurrentGps)
                        .put("stateName", point.stateName.take(100))
                        .put("cityName", point.cityName.take(100))
                )
            }
        return JSONObject().put("version", 1).put("items", items).toString()
    }

    fun decode(raw: String?): List<LocationPoint> {
        if (raw.isNullOrBlank() || raw.length > MAX_JSON_LENGTH) return emptyList()
        return try {
            val items = JSONObject(raw).optJSONArray("items") ?: return emptyList()
            val result = mutableListOf<LocationPoint>()
            for (index in 0 until minOf(items.length(), MAX_ITEMS)) {
                val item = items.optJSONObject(index) ?: continue
                val lat = item.optDouble("lat", Double.NaN)
                val lng = item.optDouble("lng", Double.NaN)
                if (!coordenadasValidas(lat, lng) || (lat == 0.0 && lng == 0.0)) continue
                val point = LocationPoint(
                    title = item.optString("title").trim().take(200).ifBlank { "Destino" },
                    subtitle = item.optString("subtitle").trim().take(300),
                    lat = lat,
                    lng = lng,
                    isCurrentGps = item.optBoolean("isCurrentGps", false),
                    stateName = item.optString("stateName").trim().take(100),
                    cityName = item.optString("cityName").trim().take(100)
                )
                if (result.none { mismoPunto(it, point) }) result.add(point)
            }
            result
        } catch (_: JSONException) {
            emptyList()
        } catch (_: IllegalArgumentException) {
            emptyList()
        }
    }

    private fun coordenadasValidas(lat: Double, lng: Double): Boolean =
        lat.isFinite() && lng.isFinite() && lat in -90.0..90.0 && lng in -180.0..180.0

    private fun mismoPunto(first: LocationPoint, second: LocationPoint): Boolean =
        abs(first.lat - second.lat) <= COORDINATE_EPSILON &&
            abs(first.lng - second.lng) <= COORDINATE_EPSILON
}
