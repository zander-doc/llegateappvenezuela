package com.llegate.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DistanciaMapaTest {

    @Test
    fun rutasCortasSeMuestranEnMetros() {
        assertEquals("30 m", formatoDistanciaRuta(0.03))
        assertEquals("49 m", formatoDistanciaRuta(0.049))
        assertEquals("99 m", formatoDistanciaRuta(0.099))
        assertEquals("<1 m", formatoDistanciaRuta(0.0001))
        assertEquals("<1 m", formatoDistanciaRuta(0.0004))
    }

    @Test
    fun rutasDesdeCienMetrosSeMuestranEnKilometros() {
        assertEquals("0.1 km", formatoDistanciaRuta(0.1))
        assertEquals("2.0 km", formatoDistanciaRuta(1.9967))
    }

    @Test
    fun puntosIgualesTienenDistanciaCero() {
        assertEquals(
            0.0,
            distanciaGeodesicaMetros(10.0381, -67.4897, 10.0381, -67.4897),
            0.001
        )
    }

    @Test
    fun medioGradoDeLatitudEquivaleAproximadamenteA111Kilometros() {
        val metros = distanciaGeodesicaMetros(10.0, -67.0, 10.5, -67.0)
        assertTrue("Distancia calculada: $metros m", metros in 55_000.0..56_000.0)
    }

    @Test
    fun validaElUmbralDeOrigenYDestinoDemasiadoCerca() {
        val dentroDelUmbral = distanciaGeodesicaMetros(10.0, -67.0, 10.0004, -67.0)
        val fueraDelUmbral = distanciaGeodesicaMetros(10.0, -67.0, 10.0006, -67.0)
        assertTrue(dentroDelUmbral <= 50.0)
        assertFalse(fueraDelUmbral <= 50.0)
    }
}
