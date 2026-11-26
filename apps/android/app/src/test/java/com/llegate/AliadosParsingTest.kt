package com.llegate

import com.llegate.network.negociosFrom
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AliadosParsingTest {

  @Test
  fun `la vitrina usa fichas publicadas y no inventa una oferta nula`() {
    val negocios = negociosFrom(
      JSONObject(
        """{"ok":true,"negocios":[
          {"id":"n1","slug":"taller-real","nombre":"Taller Real","categoria":"taller",
           "ciudad":"Maracay","zona":"Centro","direccion":"Calle 1","oferta":null,
           "descripcion":"Servicio real","verificado":true},
          {"id":"","slug":"incompleto","nombre":"No publicar","categoria":"taller"}
        ]}"""
      )
    )

    assertEquals(1, negocios.size)
    val aliado = negocios.single()
    assertEquals("n1", aliado.id)
    assertEquals("Maracay • Centro • Calle 1", aliado.location)
    assertNull(aliado.benefit)
    assertEquals("Servicio real", aliado.description)
    assertTrue(aliado.verified)
  }

  @Test
  fun `una vitrina vacia se representa como vacia`() {
    assertTrue(negociosFrom(JSONObject("""{"ok":true,"negocios":[]}""")).isEmpty())
  }
}
