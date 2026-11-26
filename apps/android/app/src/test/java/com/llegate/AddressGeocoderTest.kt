package com.llegate

import android.location.Address
import com.llegate.data.geocoder.asLocationPointOrNull
import com.llegate.data.geocoder.mergeAddressSuggestions
import com.llegate.model.LocationPoint
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AddressGeocoderTest {

    @Test
    fun `una direccion real se convierte en punto con ciudad y estado`() {
        val address = Address(Locale("es", "VE")).apply {
            setAddressLine(0, "Avenida Principal, Villa de Cura")
            setLocality("Villa de Cura")
            setAdminArea("Aragua")
            setCountryName("Venezuela")
            setLatitude(10.0386)
            setLongitude(-67.4894)
        }

        val point = address.asLocationPointOrNull()!!

        assertEquals("Avenida Principal, Villa de Cura", point.title)
        assertEquals("Villa de Cura, Aragua, Venezuela", point.subtitle)
        assertEquals(10.0386, point.lat, 0.0)
        assertEquals(-67.4894, point.lng, 0.0)
        assertEquals("Aragua", point.stateName)
        assertEquals("Villa de Cura", point.cityName)
    }

    @Test
    fun `descarta resultados sin nombre o coordenadas validas`() {
        val sinNombre = Address(Locale("es", "VE")).apply {
            setLatitude(10.0)
            setLongitude(-67.0)
        }
        val sinCoordenadas = Address(Locale("es", "VE")).apply {
            setAddressLine(0, "Calle sin coordenadas")
        }

        assertNull(sinNombre.asLocationPointOrNull())
        assertNull(sinCoordenadas.asLocationPointOrNull())
    }

    @Test
    fun `combina geocodificacion con destinos conocidos sin duplicados`() {
        val real = LocationPoint("Calle Real", "Aragua", 10.0, -67.0)
        val duplicado = real.copy(title = "Calle Real")
        val conocido = LocationPoint("Plaza Conocida", "Aragua", 10.1, -67.1)

        val result = mergeAddressSuggestions(listOf(real, duplicado), listOf(conocido))

        assertEquals(listOf(real, conocido), result)
    }
}
