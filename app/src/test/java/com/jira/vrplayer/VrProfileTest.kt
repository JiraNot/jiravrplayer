package com.jira.vrplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VrProfileTest {
    @Test fun independentEyeOffsetsComposeWithSeparation() {
        val profile = VrProfile(separation = .05f, leftX = -.01f, rightX = .02f, leftY = .03f, rightY = -.04f)
        assertEquals(.04f, profile.eye(0).x, .00001f)
        assertEquals(-.03f, profile.eye(1).x, .00001f)
        assertEquals(.03f, profile.eye(0).y, .00001f)
        assertEquals(-.04f, profile.eye(1).y, .00001f)
        assertFalse(profile.centered())
        assertTrue(VrProfile().centered())
    }
}
