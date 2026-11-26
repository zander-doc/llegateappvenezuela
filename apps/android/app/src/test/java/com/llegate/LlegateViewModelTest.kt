package com.llegate

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.llegate.data.SessionStore
import com.llegate.model.LocationPoint
import com.llegate.model.MOTO_CATEGORIES
import com.llegate.model.ServiceType
import com.llegate.model.VEHICLE_CATEGORIES
import com.llegate.network.AuthRepository
import com.llegate.network.Servicio
import com.llegate.viewmodel.AppScreen
import com.llegate.viewmodel.LlegateViewModel
import com.llegate.viewmodel.VenezuelaLocationDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LlegateViewModelTest {

  private fun nuevoViewModel(): LlegateViewModel {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return LlegateViewModel(AuthRepository(store = SessionStore(context)))
  }

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Llégate", appName)
  }

  @Test
  fun `verify initial viewmodel state and navigation`() {
    val viewModel = nuevoViewModel()
    val initialState = viewModel.uiState.value

    assertEquals(AppScreen.HOME, initialState.currentScreen)
    assertEquals(ServiceType.MOTO, initialState.selectedService)
    assertEquals("aragua", initialState.selectedStateId)
    assertTrue(initialState.currentState.isLaunchHub)
    assertTrue(initialState.currentState.citiesAndTowns.contains("Maracay"))
    assertTrue(initialState.currentState.citiesAndTowns.contains("Cagua"))
    assertTrue(initialState.currentState.citiesAndTowns.contains("Turmero"))
    assertTrue(initialState.currentState.citiesAndTowns.contains("La Victoria"))
    assertNull(initialState.motoEstimate)
    assertNull(initialState.carEstimate)
    assertTrue(initialState.bcvExchangeRate > 100.0)

    viewModel.selectState("carabobo")
    assertEquals("carabobo", viewModel.uiState.value.selectedStateId)

    viewModel.updateDestination(viewModel.uiState.value.currentPopularLocations.first())
    viewModel.openBooking(ServiceType.CAR)
    val bookingState = viewModel.uiState.value
    assertEquals(AppScreen.BOOKING_DETAILS, bookingState.currentScreen)
    assertEquals(ServiceType.CAR, bookingState.selectedService)

    viewModel.pedirViaje()
    val sinSesion = viewModel.uiState.value
    assertEquals(AppScreen.BOOKING_DETAILS, sinSesion.currentScreen)
    assertNull(sinSesion.activeTrip)
    assertEquals("Entra a tu cuenta para pedir un viaje.", sinSesion.statusMessage)
  }

  @Test
  fun `map destination stays usable when reverse geocoding is unavailable`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val viewModel = nuevoViewModel()
    val latitude = 10.2451
    val longitude = -67.5962

    viewModel.updateDestinationFromMap(context, latitude, longitude)

    val destination = viewModel.uiState.value.destination
    assertEquals("Punto seleccionado", destination.title)
    assertEquals(latitude, destination.lat, 0.0)
    assertEquals(longitude, destination.lng, 0.0)
    assertFalse(destination.title.contains("Buscando"))
  }

  @Test
  fun `un servicio disponible selecciona su categoria y no muestra proximamente`() {
    val viewModel = nuevoViewModel()

    viewModel.seleccionarServicioConfigurado(servicioPrueba("taxi-pana", disponible = true))

    val estado = viewModel.uiState.value
    assertEquals(ServiceType.CAR, estado.selectedService)
    assertTrue(estado.selectedVehicleCategoryId in VEHICLE_CATEGORIES.map { it.id })
    assertNull(estado.selectedUpcomingService)
  }

  @Test
  fun `un servicio futuro muestra su fase y no cambia la categoria`() {
    val viewModel = nuevoViewModel()

    viewModel.seleccionarServicioConfigurado(
      servicioPrueba("minivan-vip", disponible = false, fase = "Fase 2")
    )

    val estado = viewModel.uiState.value
    assertEquals(ServiceType.MOTO, estado.selectedService)
    assertEquals("minivan-vip", estado.selectedUpcomingService?.id)
    assertEquals("Fase 2", estado.selectedUpcomingService?.highlightPerk)
  }

  @Test
  fun `un disponible sin fase sigue estando disponible`() {
    val viewModel = nuevoViewModel()

    viewModel.seleccionarServicioConfigurado(servicioPrueba("delivery", disponible = true))

    assertEquals(ServiceType.DELIVERY, viewModel.uiState.value.selectedService)
    assertNull(viewModel.uiState.value.selectedUpcomingService)
  }

  private fun servicioPrueba(slug: String, disponible: Boolean, fase: String? = null) = Servicio(
    slug = slug,
    name = slug,
    short = "Descripción breve",
    tagline = "Llega en minutos",
    description = "Descripción completa",
    icon = "bike",
    minFareUsd = 1.0,
    perKmUsd = 0.3,
    capacity = "1 pasajero",
    eta = "3 a 7 min",
    estaEnLanzamiento = disponible,
    fase = fase
  )

  @Test
  fun `la ubicacion inicial y la busqueda local usan Villa de Cura y Aragua`() {
    val state = nuevoViewModel().uiState.value

    assertEquals("Villa de Cura, Aragua", state.origin.title)
    assertEquals(-67.4894, state.origin.lng, 0.0)
    assertEquals(10.0386, state.origin.lat, 0.0)
    assertTrue(state.currentPopularLocations.any { it.title == "Panadería El Búcaro" })
    assertTrue(state.currentPopularLocations.any { it.title == "Terminal de Maracay" })
  }

  @Test
  fun `el GPS de Mountain View y coordenadas invalidas vuelven al origen de Aragua`() {
    val emulatorPoint = VenezuelaLocationDefaults.sanitizeGpsPoint(37.42, -122.08)
    val zeroPoint = VenezuelaLocationDefaults.sanitizeGpsPoint(0.0, 0.0)
    val invalidPoint = VenezuelaLocationDefaults.sanitizeGpsPoint(Double.NaN, -67.0)

    listOf(emulatorPoint, zeroPoint, invalidPoint).forEach { point ->
      assertEquals(-67.4894, point.longitude(), 0.0)
      assertEquals(10.0386, point.latitude(), 0.0)
    }

    val validPoint = VenezuelaLocationDefaults.sanitizeGpsPoint(10.25, -67.59)
    assertEquals(-67.59, validPoint.longitude(), 0.0)
    assertEquals(10.25, validPoint.latitude(), 0.0)
  }

  @Test
  fun `seleccionar el origen en el mapa calcula una tarifa de inmediato`() {
    val viewModel = nuevoViewModel()
    val estado = viewModel.uiState.value

    viewModel.updateDestination(estado.origin.copy(lat = estado.origin.lat + 0.01))

    assertTrue(viewModel.uiState.value.destination.tieneCoordenadas)
    assertNotNull(viewModel.uiState.value.selectedEstimate)
    assertTrue(viewModel.uiState.value.selectedEstimate!!.priceUsd > 0.0)
  }

  @Test
  fun `home starts without a destination and cannot open booking until one is selected`() {
    val viewModel = nuevoViewModel()

    assertFalse(viewModel.uiState.value.destination.tieneCoordenadas)
    assertEquals("", viewModel.uiState.value.destination.title)

    viewModel.openBooking(ServiceType.MOTO)

    assertEquals(AppScreen.HOME, viewModel.uiState.value.currentScreen)
    assertEquals("Elige un destino para continuar.", viewModel.uiState.value.statusMessage)
  }

  @Test
  fun `verify city selector and aragua default launch hub`() {
    val viewModel = nuevoViewModel()
    val state = viewModel.uiState.value

    // Aragua is default launch hub
    assertEquals("aragua", state.selectedStateId)
    assertEquals("Villa de Cura", state.selectedCityName)
    assertTrue(state.currentState.isLaunchHub)
    assertEquals(4, state.availableStates.size)
    assertEquals(20, state.otherStatesRoadmap.size)

    // Select Cagua in Aragua
    val caguaCity = state.currentState.cities.first { it.name == "Cagua" }
    viewModel.selectCity(caguaCity)

    val updatedState = viewModel.uiState.value
    assertEquals("Cagua", updatedState.selectedCityName)
    assertTrue(updatedState.origin.cityName.contains("Cagua") || updatedState.origin.title.contains("Cagua"))

    viewModel.selectState("aragua")
    assertEquals("Villa de Cura", viewModel.uiState.value.selectedCityName)
    assertEquals("Villa de Cura, Aragua", viewModel.uiState.value.origin.title)
  }

  @Test
  fun `el historial esta vacio hasta que la API lo conteste`() {
    val viewModel = nuevoViewModel()

    assertTrue(viewModel.uiState.value.viajes.isEmpty())

    viewModel.openTripHistory()
    assertEquals(AppScreen.TRIP_HISTORY, viewModel.uiState.value.currentScreen)

    // Sin sesión la app no pregunta: `/trips` es un endpoint autenticado.
    assertTrue(viewModel.uiState.value.viajes.isEmpty())
  }

  @Test
  fun `cancelar o cerrar sin viaje abierto solo devuelve al inicio`() {
    val viewModel = nuevoViewModel()
    viewModel.openTripHistory()

    viewModel.cancelarViaje("Cambié de planes")
    assertEquals(AppScreen.HOME, viewModel.uiState.value.currentScreen)

    viewModel.openTripHistory()
    viewModel.cerrarViaje()
    assertEquals(AppScreen.HOME, viewModel.uiState.value.currentScreen)
    assertNull(viewModel.uiState.value.activeTrip)
  }

  @Test
  fun `el mapa solo se expande, sin capas de telemetry ni radar simuladas`() {
    val viewModel = nuevoViewModel()

    viewModel.toggleFullMapExpanded(true)
    assertTrue(viewModel.uiState.value.showFullMapExpanded)

    viewModel.toggleFullMapExpanded(false)
    assertFalse(viewModel.uiState.value.showFullMapExpanded)
  }

  @Test
  fun `la estimacion usa la distancia vial disponible y vuelve al estimado provisional si falla`() {
    val viewModel = nuevoViewModel()
    viewModel.updateDestination(
      viewModel.uiState.value.currentPopularLocations.first { it.title == "CC Parque Aragua" }
    )

    viewModel.updateRoadRouteDistance(8.7)
    assertEquals(8.7, viewModel.uiState.value.routeDistanceKm!!, 0.0)
    assertEquals(8.7, viewModel.uiState.value.motoEstimate!!.distanceKm, 0.0)

    viewModel.updateRoadRouteDistance(null)
    assertNull(viewModel.uiState.value.routeDistanceKm)
    assertTrue(viewModel.uiState.value.motoEstimate!!.distanceKm != 8.7)
  }

  @Test
  fun `verify smart location suggestions and 1-tap route selection`() {
    val viewModel = nuevoViewModel()
    val state = viewModel.uiState.value

    assertTrue(state.currentSuggestions.isNotEmpty())
    val topSuggestion = state.currentSuggestions.first()

    viewModel.selectSuggestion(topSuggestion)
    val updatedState = viewModel.uiState.value

    assertEquals(topSuggestion.title, updatedState.destination.title)
    assertTrue(updatedState.destination.subtitle.contains(topSuggestion.subtitle) || updatedState.destination.subtitle.contains(topSuggestion.tag))
  }

  @Test
  fun `verify safe meeting points delivery estimates and driver toggle`() {
    val viewModel = nuevoViewModel()
    viewModel.updateDestination(viewModel.uiState.value.currentPopularLocations.first())
    val state = viewModel.uiState.value

    // Check delivery estimate exists
    assertNotNull(state.deliveryEstimate)
    assertEquals(ServiceType.DELIVERY, state.deliveryEstimate?.serviceType)
    assertTrue(state.deliveryEstimate!!.priceUsd > 1.0)
    assertTrue(state.deliveryEstimate!!.priceBs > 100.0)

    // Check safe meeting points
    assertTrue(state.currentSafeMeetingPoints.isNotEmpty())
    val meetingPoint = state.currentSafeMeetingPoints.first()

    viewModel.selectSafeMeetingPoint(meetingPoint)
    val updatedState = viewModel.uiState.value
    assertEquals(meetingPoint.id, updatedState.selectedSafeMeetingPointId)
    assertEquals(meetingPoint.title, updatedState.origin.title)

    // Check Pasajero vs Piloto toggle
    assertEquals(false, updatedState.isDriverMode)
    viewModel.toggleDriverMode(true)
    assertEquals(true, viewModel.uiState.value.isDriverMode)
    viewModel.toggleDriverMode(false)
    assertEquals(false, viewModel.uiState.value.isDriverMode)

    // Check trip customization preferences
    assertTrue(state.customizationPreferences.isNotEmpty())
    viewModel.togglePreferenceTag("Música al Gusto")
    assertTrue(viewModel.uiState.value.customizationPreferences.contains("Música al Gusto"))
  }

  @Test
  fun `la ruta se invierte y el viaje se pide solo con sesion`() {
    val viewModel = nuevoViewModel()
    viewModel.updateDestination(viewModel.uiState.value.currentPopularLocations.first())
    viewModel.openBooking(ServiceType.MOTO)

    val bookingState = viewModel.uiState.value
    assertEquals(AppScreen.BOOKING_DETAILS, bookingState.currentScreen)

    // Verify initial origin and destination
    val customOrigin = LocationPoint("Plaza Bolívar de Maracay", "Centro histórico", 10.2480, -67.6000, stateName = "Aragua", cityName = "Maracay")
    val customDest = LocationPoint("Centro Comercial Parque Aragua", "Av. Bolívar Este", 10.2458, -67.5855, stateName = "Aragua", cityName = "Maracay")
    viewModel.updateOrigin(customOrigin)
    viewModel.updateDestination(customDest)

    val updatedTextState = viewModel.uiState.value
    assertEquals("Plaza Bolívar de Maracay", updatedTextState.origin.title)
    assertEquals("Centro Comercial Parque Aragua", updatedTextState.destination.title)

    // Test 1-tap route swap
    viewModel.swapOriginAndDestination()
    val swappedState = viewModel.uiState.value
    assertEquals("Centro Comercial Parque Aragua", swappedState.origin.title)
    assertEquals("Plaza Bolívar de Maracay", swappedState.destination.title)

    // La carrera se calcula con la distancia entre los dos puntos, no se inventa.
    val viaje = swappedState.motoEstimate
    assertNotNull(viaje)
    assertTrue(viaje!!.priceUsd > 0.0)
    assertTrue(viaje.priceBs > 0.0)
  }

  @Test
  fun `seleccionar destino por coordenadas actualiza la estimacion`() {
    val viewModel = nuevoViewModel()
    viewModel.updateOrigin(
      LocationPoint("Origen", "Maracay", 10.2480, -67.6000, stateName = "Aragua", cityName = "Maracay")
    )
    viewModel.updateDestination(
      viewModel.uiState.value.currentPopularLocations.first { it.title == "CC Parque Aragua" }
    )
    val distanciaAnterior = viewModel.uiState.value.motoEstimate!!.distanceKm

    val puntoSeleccionado = LocationPoint(
      "Punto en el Mapa (10.400, -67.600)",
      "Maracay, Aragua",
      10.4000,
      -67.6000,
      stateName = "Aragua",
      cityName = "Maracay"
    )
    viewModel.updateDestination(puntoSeleccionado)

    val actualizado = viewModel.uiState.value
    assertEquals(10.4000, actualizado.destination.lat, 0.0)
    assertEquals(-67.6000, actualizado.destination.lng, 0.0)
    assertTrue(actualizado.motoEstimate!!.distanceKm > distanciaAnterior)
  }

  @Test
  fun `cambiar de servicio selecciona una categoria valida y rechaza categorias de otro vehiculo`() {
    val viewModel = nuevoViewModel()

    assertEquals(MOTO_CATEGORIES.first().id, viewModel.uiState.value.selectedVehicleCategoryId)

    viewModel.selectService(ServiceType.CAR)
    assertEquals(VEHICLE_CATEGORIES.first().id, viewModel.uiState.value.selectedVehicleCategoryId)
    viewModel.selectVehicleCategory(VEHICLE_CATEGORIES.last())
    assertEquals(VEHICLE_CATEGORIES.last().id, viewModel.uiState.value.selectedVehicleCategoryId)

    viewModel.selectService(ServiceType.MOTO)
    assertEquals(MOTO_CATEGORIES.first().id, viewModel.uiState.value.selectedVehicleCategoryId)
    viewModel.selectVehicleCategory(VEHICLE_CATEGORIES.first())
    assertEquals(MOTO_CATEGORIES.first().id, viewModel.uiState.value.selectedVehicleCategoryId)

    viewModel.selectService(ServiceType.DELIVERY)
    assertNull(viewModel.uiState.value.selectedVehicleCategoryId)
  }
}
