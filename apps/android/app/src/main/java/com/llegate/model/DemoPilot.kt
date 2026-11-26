package com.llegate.model

import kotlin.math.cos

data class DemoPilot(
    val id: String,
    val name: String,
    val serviceType: ServiceType,
    val vehicleDescription: String,
    val etaMinutes: Int,
    val location: LocationPoint
)

object DemoPilotFleet {
    fun nearby(origin: LocationPoint): List<DemoPilot> {
        if (!origin.tieneCoordenadas ||
            !origin.lat.isFinite() || origin.lat !in -90.0..90.0 ||
            !origin.lng.isFinite() || origin.lng !in -180.0..180.0
        ) {
            return emptyList()
        }

        val longitudeScale = cos(Math.toRadians(origin.lat)).coerceAtLeast(0.01)
        return listOf(
            pilot(origin, ServiceType.MOTO, "moto", "Moto demo", "Moto de prueba", 3, 300.0, 180.0, longitudeScale),
            pilot(origin, ServiceType.CAR, "taxi", "Taxi demo", "Taxi de prueba", 5, -420.0, -120.0, longitudeScale),
            pilot(origin, ServiceType.DELIVERY, "delivery", "Delivery demo", "Repartidor de prueba", 7, 150.0, -500.0, longitudeScale)
        )
    }

    private fun pilot(
        origin: LocationPoint,
        serviceType: ServiceType,
        id: String,
        name: String,
        vehicleDescription: String,
        etaMinutes: Int,
        northMeters: Double,
        eastMeters: Double,
        longitudeScale: Double
    ): DemoPilot {
        val latitude = (origin.lat + northMeters / METERS_PER_DEGREE).coerceIn(-90.0, 90.0)
        val longitude = (
            origin.lng + eastMeters / (METERS_PER_DEGREE * longitudeScale)
        ).coerceIn(-180.0, 180.0)
        return DemoPilot(
            id = id,
            name = name,
            serviceType = serviceType,
            vehicleDescription = vehicleDescription,
            etaMinutes = etaMinutes,
            location = LocationPoint(
                title = name,
                subtitle = "Ubicación simulada para pruebas",
                lat = latitude,
                lng = longitude,
                stateName = origin.stateName,
                cityName = origin.cityName
            )
        )
    }

    private const val METERS_PER_DEGREE = 111_320.0
}
