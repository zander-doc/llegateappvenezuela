package com.llegate.data.route

import com.llegate.model.RoadGuidanceStep
import org.json.JSONObject

internal fun parseOsrmGuidanceSteps(route: JSONObject): List<RoadGuidanceStep> {
    val legs = route.optJSONArray("legs") ?: return emptyList()
    return buildList {
        for (legIndex in 0 until legs.length()) {
            val leg = legs.optJSONObject(legIndex) ?: continue
            val steps = leg.optJSONArray("steps") ?: continue
            for (stepIndex in 0 until steps.length()) {
                val step = steps.optJSONObject(stepIndex) ?: continue
                val maneuver = step.optJSONObject("maneuver") ?: continue
                val roadName = step.optString("name")
                    .takeIf { it.isNotBlank() && it != "null" }
                val distanceMeters = step.optDouble("distance", 0.0)
                    .takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                val instruction = osrmInstruction(
                    type = maneuver.optString("type"),
                    modifier = maneuver.optString("modifier"),
                    roadName = roadName,
                    exit = maneuver.optInt("exit", -1).takeIf { it > 0 }
                )
                add(RoadGuidanceStep(instruction, roadName, distanceMeters))
            }
        }
    }
}

private fun osrmInstruction(
    type: String,
    modifier: String,
    roadName: String?,
    exit: Int?
): String {
    val direction = when (modifier) {
        "left" -> "a la izquierda"
        "right" -> "a la derecha"
        "slight left" -> "ligeramente a la izquierda"
        "slight right" -> "ligeramente a la derecha"
        "sharp left" -> "cerrado a la izquierda"
        "sharp right" -> "cerrado a la derecha"
        "straight" -> "recto"
        "uturn" -> "en U"
        else -> null
    }
    val road = roadName?.let { " por $it" }.orEmpty()
    return when (type) {
        "depart" -> "Inicia el recorrido${road}"
        "arrive" -> "Has llegado al destino"
        "turn" -> "Gira ${direction ?: "en la intersección"}${road}"
        "end of road" -> "Al final de la vía, gira ${direction ?: "según la ruta"}${road}"
        "fork" -> "En la bifurcación, mantente ${direction ?: "en la vía principal"}${road}"
        "merge", "on ramp" -> "Incorpórate${road}"
        "off ramp" -> "Toma la salida${road}"
        "roundabout", "rotary", "roundabout turn" -> {
            val salida = exit?.let { ", toma la salida $it" }.orEmpty()
            "En la rotonda$salida${road}"
        }
        "exit rotary" -> "Sal de la rotonda${road}"
        "new name", "continue" -> "Continúa${road}"
        else -> "Continúa${road}"
    }
}
