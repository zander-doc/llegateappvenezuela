package com.llegate

import android.location.Address
import com.llegate.model.LocationPoint
import com.llegate.ui.screens.direccionOrigenUi
import com.llegate.util.direccionLegible
import com.llegate.util.esPlusCode
import com.llegate.util.permiteRecarga
import java.util.Locale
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
class UbicacionYAccesoSoloPilotoTest {

  @Test
  fun `la tarjeta no repite el nombre de la urbanizacion`() {
    val origen = LocationPoint(
      title = "Funda Villa II",
      subtitle = "Funda Villa II, Aragua",
      lat = 10.1,
      lng = -67.5
    )

    assertEquals("Funda Villa II, Aragua", direccionOrigenUi(origen))
    assertEquals("Villa de Cura", direccionOrigenUi(origen.copy(title = "Villa de Cura", subtitle = "")))
  }

  @Test
  fun `un plus code nunca se usa como direccion`() {
    assertTrue(esPlusCode("2GX8+G2J"))
    val address = Address(Locale("es", "VE")).apply {
      featureName = "2GX8+G2J"
      locality = "Villa de Cura"
      adminArea = "Aragua"
    }
    assertEquals("Villa de Cura", address.locality)
    assertEquals("Villa de Cura", direccionLegible(address))

    address.subLocality = ""
    assertEquals("Android puede devolver un sector vacío", "Villa de Cura", direccionLegible(address))

    address.subLocality = "3CXW+2XX"
    assertEquals("Un Plus Code del sector tampoco bloquea el municipio", "Villa de Cura", direccionLegible(address))
  }

  @Test
  fun `la via y el numero forman la direccion principal`() {
    val address = Address(Locale("es", "VE")).apply {
      thoroughfare = "Calle Bolívar"
      subThoroughfare = "12"
      featureName = "2GX8+G2J"
      subLocality = "Centro"
    }
    assertEquals("Calle Bolívar 12", direccionLegible(address))
    assertNull(direccionLegible(null))
  }

  @Test
  fun `solo los pilotos pueden abrir y operar una recarga`() {
    assertFalse(permiteRecarga("cliente"))
    assertTrue(permiteRecarga("conductor"))
    assertTrue("El registro sin sesión conserva el flujo existente", permiteRecarga(null))
  }
}
