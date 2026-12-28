package com.oficial.gemini.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LightEndpointSelectionTest {
    @Test fun primaryTypesWithoutPartIdSharePrimaryEndpoint() {
        assertEquals("primary", lightEndpointKey(null, true))
        assertEquals("primary", lightEndpointKey("", true))
    }
    @Test fun unidentifiedNonPrimaryEndpointsAreNotGuessed() {
        assertNull(lightEndpointKey(null, false))
        assertEquals("part:primary", lightEndpointKey("primary", false))
    }
    @Test fun fourSupersetTypesOfOneBulbProduceOneLight() {
        val candidates = (0..3).map { LightEndpoint("same-endpoint", it, "type-$it") }
        assertEquals(listOf("type-3"), selectLightEndpoints(candidates))
    }
    @Test fun separateEndpointsAreNotCollapsedOrDiscarded() {
        val candidates = listOf(LightEndpoint("a", 0, "a-onoff"),
            LightEndpoint("b", 1, "b-dimmable"), LightEndpoint("a", 3, "a-color"))
        assertEquals(listOf("a-color", "b-dimmable"), selectLightEndpoints(candidates))
    }
    @Test fun singleBasicLightIsRetained() {
        assertEquals(listOf("basic"), selectLightEndpoints(listOf(LightEndpoint("a", 0, "basic"))))
    }
    @Test fun missingControlsProduceNoLights() {
        assertEquals(emptyList<String>(), selectLightEndpoints(emptyList<LightEndpoint<String>>()))
    }
    @Test fun inputOrderDoesNotChooseLessCapableRepresentation() {
        val candidates = listOf(LightEndpoint("a", 3, "color"), LightEndpoint("a", 0, "basic"))
        assertEquals(listOf("color"), selectLightEndpoints(candidates))
    }
}
