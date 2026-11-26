package com.llegate

import com.llegate.network.LocationUpload
import com.llegate.network.RemoteDriverLocation
import com.llegate.network.remoteLocationFrom
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TrackingContractTest {

    @Test
    fun `el payload usa el contrato estricto del backend`() {
        val upload = LocationUpload(
            sequence = 7L,
            latitude = 10.25,
            longitude = -67.58,
            accuracyMeters = 12f,
            speedMetersPerSecond = 4.5f,
            bearingDegrees = 90f,
            deviceTime = "2026-11-29T12:00:00.000Z"
        )

        val json = upload.toJson()
        assertEquals(setOf("secuencia", "capturado_en", "lat", "lng"), json.keys().asSequence().toSet())
        assertEquals(7L, json.getLong("secuencia"))
        assertEquals("2026-11-29T12:00:00.000Z", json.getString("capturado_en"))
        assertEquals(10.25, json.getDouble("lat"), 0.0)
        assertEquals(-67.58, json.getDouble("lng"), 0.0)
    }

    @Test
    fun `la reconciliacion interpreta estado y antiguedad del servidor`() {
        val ubicacion = remoteLocationFrom(
            JSONObject(
                """
                {
                  "ok": true,
                  "viaje_id": "viaje-1",
                  "estado": "en_curso",
                  "activo": true,
                  "fresca": true,
                  "antiguedad_ms": 2500,
                  "ubicacion": {
                    "lat": 10.25,
                    "lng": -67.58,
                    "secuencia": 9,
                    "capturado_en": "2026-11-29T12:00:00.000Z",
                    "recibido_en": "2026-11-29T12:00:00.000Z"
                  }
                }
                """.trimIndent()
            ),
            "fallback"
        )!!

        assertEquals("viaje-1", ubicacion.tripId)
        assertEquals(9L, ubicacion.sequence)
        assertEquals(2.5, ubicacion.ageSeconds, 0.0)
        assertTrue(ubicacion.online)
        assertFalse(ubicacion.isStale(1_000L))
    }

    @Test
    fun `la frescura avanza con el reloj monotonico y no depende de la hora del telefono`() {
        val ubicacion = RemoteDriverLocation(
            tripId = "viaje-1",
            driverId = "conductor-1",
            sequence = 1L,
            latitude = 10.25,
            longitude = -67.58,
            accuracyMeters = null,
            speedMetersPerSecond = null,
            bearingDegrees = null,
            ageSeconds = 2.0,
            online = true,
            receivedAtElapsedRealtime = 10_000L
        )

        assertFalse(ubicacion.isStale(20_000L))
        assertTrue(ubicacion.isStale(24_000L))
        assertTrue(ubicacion.copy(online = false).isStale(10_000L))
    }

    @Test
    fun `el cierre conserva la ultima posicion pero la marca fuera de linea`() {
        val ubicacion = remoteLocationFrom(
            JSONObject(
                """
                {
                  "tipo": "tracking_closed",
                  "viaje_id": "viaje-1",
                  "estado": "finalizado",
                  "ultima_ubicacion": {"lat": 10.26, "lng": -67.59, "secuencia": 10}
                }
                """.trimIndent()
            ),
            "fallback"
        )!!

        assertEquals(10L, ubicacion.sequence)
        assertFalse(ubicacion.online)
        assertTrue(ubicacion.isStale(0L))
    }

    @Test
    fun `una coordenada invalida nunca se dibuja en el mapa`() {
        assertNull(
            remoteLocationFrom(
                JSONObject("""{"viaje_id":"viaje-1","ubicacion":{"lat":91,"lng":-67.5,"secuencia":1}}"""),
                "fallback"
            )
        )
    }
}
