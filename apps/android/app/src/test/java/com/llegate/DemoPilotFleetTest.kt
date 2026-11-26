package com.llegate

import com.llegate.model.DemoPilotFleet
import com.llegate.model.LocationPoint
import com.llegate.model.ServiceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoPilotFleetTest {
    @Test
    fun `nearby pilots include one demo for each supported service`() {
        val origin = LocationPoint(
            title = "Origen",
            subtitle = "Maracay",
            lat = 10.2447,
            lng = -67.5958
        )

        val pilots = DemoPilotFleet.nearby(origin)

        assertEquals(
            setOf(ServiceType.MOTO, ServiceType.CAR, ServiceType.DELIVERY),
            pilots.map { it.serviceType }.toSet()
        )
        assertEquals(3, pilots.size)
        assertTrue(pilots.all { it.location.tieneCoordenadas })
        assertTrue(pilots.all { it.location.subtitle.contains("simulada") })
        assertFalse(pilots.any { it.location.lat == origin.lat && it.location.lng == origin.lng })
    }

    @Test
    fun `nearby pilots are omitted when origin coordinates are invalid`() {
        val origin = LocationPoint(
            title = "Sin ubicación",
            subtitle = "",
            lat = Double.NaN,
            lng = 0.0
        )

        assertTrue(DemoPilotFleet.nearby(origin).isEmpty())
    }
}
