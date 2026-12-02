package com.llegate.data.route

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.junit.Test
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OsrmInstructionsTest {
    @Test
    fun parsesManeuversAndRoadNames() {
        val route = JSONObject(
            """{"legs":[{"steps":[
                {"name":"Av. Principal","distance":1250,"maneuver":{"type":"turn","modifier":"right"}},
                {"name":"","distance":0,"maneuver":{"type":"arrive"}}
            ]}]}"""
        )

        val steps = parseOsrmGuidanceSteps(route)

        assertEquals(2, steps.size)
        assertEquals("Gira a la derecha por Av. Principal", steps[0].instruction)
        assertEquals("Av. Principal", steps[0].roadName)
        assertEquals(1250.0, steps[0].distanceMeters, 0.0)
        assertEquals("Has llegado al destino", steps[1].instruction)
        assertEquals(null, steps[1].roadName)
    }

    @Test
    fun returnsNoStepsWhenOsrmOmitsLegs() {
        assertTrue(parseOsrmGuidanceSteps(JSONObject("""{"code":"Ok"}""")).isEmpty())
    }
}
