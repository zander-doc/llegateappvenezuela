package com.llegate.utils

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UpdateManagerTest {

  @Test
  fun `rechaza una respuesta HTML aunque el servidor conteste 200`() {
    try {
      UpdateManager.validarContenidoActualizacion("text/html; charset=utf-8")
      fail("Debe rechazar HTML")
    } catch (error: IOException) {
      assertEquals("El servidor de actualizaciones no devolvió JSON.", error.message)
    }
  }

  @Test
  fun `acepta JSON con parametros de contenido`() {
    UpdateManager.validarContenidoActualizacion("application/json; charset=utf-8")
  }

  @Test
  fun `rechaza un cuerpo que no es JSON`() {
    try {
      UpdateManager.parsearActualizacion("<!doctype html><html></html>", 3)
      fail("Debe rechazar HTML")
    } catch (error: IOException) {
      assertEquals("La respuesta de actualización no contiene JSON válido.", error.message)
    }
  }

  @Test
  fun `rechaza una respuesta demasiado grande`() {
    try {
      UpdateManager.parsearActualizacion("x".repeat(64 * 1024 + 1), 3)
      fail("Debe rechazar el cuerpo grande")
    } catch (error: IOException) {
      assertEquals("La respuesta de actualización es demasiado grande.", error.message)
    }
  }

  @Test
  fun `no ofrece actualizacion si la version remota no es mayor`() {
    val actualizacion = UpdateManager.parsearActualizacion(
      """{"versionCode":3,"versionName":"1.0.2","apkUrl":"https://example.com/app.apk","isMandatory":false}""",
      3,
    )
    assertNull(actualizacion)
  }

  @Test
  fun `lee una actualizacion nueva valida`() {
    val actualizacion = UpdateManager.parsearActualizacion(
      """{"versionCode":4,"versionName":"1.0.3","apkUrl":"https://example.com/app.apk","isMandatory":true}""",
      3,
    )
    assertEquals(4, actualizacion?.versionCode)
    assertEquals("1.0.3", actualizacion?.versionName)
    assertEquals("https://example.com/app.apk", actualizacion?.apkUrl)
    assertEquals(true, actualizacion?.isMandatory)
  }

  @Test
  fun `rechaza un APK que no usa HTTPS`() {
    try {
      UpdateManager.parsearActualizacion(
        """{"versionCode":4,"versionName":"1.0.3","apkUrl":"http://example.com/app.apk","isMandatory":false}""",
        3,
      )
      fail("Debe rechazar HTTP")
    } catch (error: IllegalArgumentException) {
      assertEquals("Update URLs must use HTTPS and include a valid host.", error.message)
    }
  }
}
