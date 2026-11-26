package com.llegate

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.llegate.services.TrackingStateStore
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TrackingStateStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = TrackingStateStore(context)

    @After
    fun limpiar() {
        store.clear()
    }

    @Test
    fun `la secuencia y el pendiente sobreviven al reiniciar el servicio`() {
        assertEquals(0L, store.startTrip("viaje-1"))
        assertEquals(1L, store.nextSequence())
        val pendiente = JSONObject("""{"secuencia":1,"lat":10.25,"lng":-67.58}""")
        store.savePending(pendiente)

        val reanudado = TrackingStateStore(context)
        assertEquals(1L, reanudado.startTrip("viaje-1"))
        assertEquals(1L, reanudado.pending()!!.getLong("secuencia"))
        assertEquals(2L, reanudado.nextSequence())
    }

    @Test
    fun `un viaje nuevo reinicia la secuencia y borra el pendiente anterior`() {
        store.startTrip("viaje-1")
        store.nextSequence()
        store.savePending(JSONObject("""{"secuencia":1}"""))

        assertEquals(0L, store.startTrip("viaje-2"))
        assertNull(store.pending())
        assertEquals(1L, store.nextSequence())
    }

    @Test
    fun `confirmar una ubicación no borra otra más nueva del mismo viaje`() {
        store.startTrip("viaje-1")
        store.savePending(JSONObject("""{"secuencia":1}"""))
        store.savePending(JSONObject("""{"secuencia":2}"""))

        store.clearPendingIfMatches("viaje-1", 1L)

        assertEquals(2L, store.pending()!!.getLong("secuencia"))
    }

    @Test
    fun `confirmar una ubicación no borra el pendiente de otro viaje`() {
        store.startTrip("viaje-1")
        store.savePending(JSONObject("""{"secuencia":1}"""))
        store.startTrip("viaje-2")
        store.savePending(JSONObject("""{"secuencia":1}"""))

        store.clearPendingIfMatches("viaje-1", 1L)

        assertEquals(1L, store.pending()!!.getLong("secuencia"))
    }

    @Test
    fun `detener el tracking borra todo el estado persistente`() {
        store.startTrip("viaje-1")
        store.nextSequence()
        store.savePending(JSONObject("""{"secuencia":1}"""))

        store.clear()

        assertNull(store.activeTripId())
        assertNull(store.pending())
    }
}
