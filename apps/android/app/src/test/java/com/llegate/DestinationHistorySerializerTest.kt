package com.llegate

import com.llegate.data.preferences.DestinationHistorySerializer
import com.llegate.model.LocationPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DestinationHistorySerializerTest {

    @Test
    fun `seleccionar el mismo lugar lo mueve al inicio sin duplicarlo`() {
        val primero = point("Primero", 10.0, -67.0)
        val segundo = point("Segundo", 10.1, -67.1)
        val actualizado = point("Primero actualizado", 10.000001, -67.000001)

        val result = DestinationHistorySerializer.add(listOf(primero, segundo), actualizado)

        assertEquals(listOf("Primero actualizado", "Segundo"), result.map { it.title })
    }

    @Test
    fun `el historial sobrevive a serializacion y limita la cantidad`() {
        val points = (1..20).map { point("Lugar $it", 10.0 + it / 100.0, -67.0) }

        val encoded = DestinationHistorySerializer.encode(points)
        val decoded = DestinationHistorySerializer.decode(encoded)

        assertEquals(DestinationHistorySerializer.MAX_ITEMS, decoded.size)
        assertEquals(points.take(DestinationHistorySerializer.MAX_ITEMS), decoded)
    }

    @Test
    fun `json corrupto o coordenadas invalidas no contaminan el historial`() {
        assertTrue(DestinationHistorySerializer.decode("{no-json").isEmpty())
        assertTrue(DestinationHistorySerializer.decode("x".repeat(20_000)).isEmpty())

        val invalid = point("Inválido", Double.NaN, -67.0)
        val valid = point("Válido", 10.0, -67.0)
        val decoded = DestinationHistorySerializer.decode(
            DestinationHistorySerializer.encode(listOf(invalid, valid))
        )

        assertEquals(listOf(valid), decoded)
    }

    private fun point(title: String, lat: Double, lng: Double) = LocationPoint(
        title = title,
        subtitle = "Aragua",
        lat = lat,
        lng = lng,
        stateName = "Aragua",
        cityName = "Villa de Cura"
    )
}
