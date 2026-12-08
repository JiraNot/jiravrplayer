package com.jira.vrplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class VrGeometryTest {
    @Test fun fullAndHalfSideBySidePreserveWidescreenEyeAspect() {
        assertEquals(16f / 9f, Packing.SBS.eyeAspect(3840f / 1080f), .0001f)
        assertEquals(16f / 9f, Packing.HALF_SBS.eyeAspect(1920f / 1080f), .0001f)
    }

    @Test fun fullAndHalfTopBottomPreserveWidescreenEyeAspect() {
        assertEquals(16f / 9f, Packing.TOP_BOTTOM.eyeAspect(1920f / 2160f), .0001f)
        assertEquals(16f / 9f, Packing.HALF_TOP_BOTTOM.eyeAspect(1920f / 1080f), .0001f)
    }

    @Test fun packingLayoutDoesNotDependOnEnumOrdinal() {
        assertEquals(Packing.SBS.textureLayout, Packing.HALF_SBS.textureLayout)
        assertEquals(Packing.TOP_BOTTOM.textureLayout, Packing.HALF_TOP_BOTTOM.textureLayout)
        assertEquals(1, Packing.HALF_SBS.textureLayout)
        assertEquals(2, Packing.HALF_TOP_BOTTOM.textureLayout)
        assertEquals(0, Packing.MONO.textureLayout)
    }
}
