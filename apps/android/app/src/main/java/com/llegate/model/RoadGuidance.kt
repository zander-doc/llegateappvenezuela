package com.llegate.model

data class RoadGuidanceStep(
    val instruction: String,
    val roadName: String?,
    val distanceMeters: Double
)

data class RoadRouteInfo(
    val points: List<LocationPoint>,
    val distanceKm: Double,
    val durationMinutes: Int,
    val steps: List<RoadGuidanceStep>
)
