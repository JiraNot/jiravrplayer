package com.jira.vrplayer

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class GazeMenuStateTest {
    private fun opened(pitch: Float = 22f, yaw: Float = 0f): GazeMenuState = GazeMenuState().apply {
        update(Pose(yaw, 0f), 1000L)
        update(Pose(yaw, pitch), 1010L)
        update(Pose(yaw, pitch), 1360L)
        assertNotNull(anchor)
    }

    @Test fun returningToNeutralCancelsInsteadOfZooming() {
        for (direction in listOf(22f, -22f)) {
            val state = opened(direction)
            assertNull(state.update(Pose(), 1600L))
            assertNull(state.anchor)
            assertTrue(state.dismissedAtNeutral)
            assertNull(state.update(Pose(), 4000L))
        }
    }

    @Test fun menuRowsStayAwayFromNeutralViewingBand() {
        for (pitch in listOf(21f, 22f, 35f, 80f, -21f, -22f, -35f, -80f)) {
            val anchor = GazeMenuState.menuPitch(pitch)
            for (control in GazeControls.playback) {
                val targetPitch = anchor + control.y
                assertTrue(abs(targetPitch) >= 18f)
                assertTrue(abs(targetPitch) <= 45f)
            }
        }
    }

    @Test fun buttonUnderReticleAtOpeningDoesNotActivateByItself() {
        val state = opened(yaw = -10f)
        assertEquals(GazeAction.RECENTER, state.candidate)
        assertNull(state.update(Pose(-10f, 22f), 4000L))
        assertFalse(state.selectionArmed)
        assertNotNull(state.anchor)
    }

    @Test fun intentionalMoveAndCompleteDwellActivateOnlyOnce() {
        val state = opened()
        assertNull(state.update(Pose(0f, 36f), 1600L))
        assertTrue(state.selectionArmed)
        assertNull(state.update(Pose(0f, 36f), 2499L))
        assertEquals(GazeAction.PLAY_PAUSE, state.update(Pose(0f, 36f), 2500L))
        assertNull(state.anchor)
        assertNull(state.update(Pose(0f, 36f), 5000L))
    }

    @Test fun movingToAnotherButtonRestartsDwell() {
        val state = opened()
        state.update(Pose(0f, 36f), 1600L)
        state.update(Pose(16f, 36f), 2000L)
        state.update(Pose(0f, 36f), 2200L)
        assertNull(state.update(Pose(0f, 36f), 3099L))
        assertEquals(GazeAction.PLAY_PAUSE, state.update(Pose(0f, 36f), 3100L))
    }

    @Test fun yawWrapDoesNotMoveMenuAcrossAnEntireTurn() {
        assertEquals(2f, GazeMenuState.angleDelta(-179f, 179f), .0001f)
    }

    @Test fun reopeningWithDifferentHeadAnglesKeepsTheSameMenuAnchor() {
        val state = opened(pitch = 23f, yaw = 14f)
        assertEquals(Pose(0f, 30f), state.anchor)
        state.update(Pose(0f, 36f), 1_600L)
        assertEquals(GazeAction.PLAY_PAUSE, state.update(Pose(0f, 36f), 2_500L))
        state.update(Pose(), 3_500L)
        state.update(Pose(-14f, 39f), 3_600L)
        state.update(Pose(-14f, 39f), 3_950L)
        assertEquals(Pose(0f, 30f), state.anchor)
    }

    @Test fun aSinglePanoramaTiltDoesNotOpenControls() {
        val state = GazeMenuState(panorama = true)
        state.update(Pose(), 1_000L)
        state.update(Pose(15f, 25f), 1_100L)
        state.update(Pose(15f, 28f), 1_550L)
        state.update(Pose(55f, 40f), 2_200L)
        state.update(Pose(80f, 30f), 4_000L)
        assertNull(state.anchor)
    }

    @Test fun panoramaControlsRequireTwoTiltsInTheSameDirection() {
        val state = GazeMenuState(panorama = true)
        state.update(Pose(), 1_000L)
        state.update(Pose(15f, -24f), 1_100L)
        state.update(Pose(15f, -24f), 1_450L)
        state.update(Pose(15f, 0f), 1_600L)
        state.update(Pose(10f, -24f), 1_750L)
        assertNull(state.anchor)
        state.update(Pose(10f, -24f), 2_100L)
        assertEquals(Pose(0f, -30f), state.anchor)
    }

    @Test fun dwellUsesTheVisibleButtonBounds() {
        val state = opened()
        state.update(Pose(7f, 39f), 1_600L)
        assertEquals(GazeAction.PLAY_PAUSE, state.candidate)
        assertEquals(GazeAction.PLAY_PAUSE, state.update(Pose(7f, 39f), 2_500L))
    }

    @Test fun configuredThresholdAndDwellApplyToSeekAndExit() {
        val state = GazeMenuState(dwellMs = 1200, tiltDegrees = 26f)
        state.update(Pose(), 1000)
        state.update(Pose(0f, -25f), 1010)
        state.update(Pose(0f, -25f), 1450)
        assertNull(state.anchor)
        state.update(Pose(0f, -28f), 1500)
        state.update(Pose(0f, -28f), 1850)
        assertNotNull(state.anchor)
        state.update(Pose(-16f, -24f), 2000)
        assertNull(state.update(Pose(-16f, -24f), 3199))
        assertEquals(GazeAction.BACK, state.update(Pose(-16f, -24f), 3200))
        state.update(Pose(), 4100)
        state.update(Pose(0f, -28f), 4110)
        state.update(Pose(0f, -28f), 4460)
        state.update(Pose(10f, -37.5f), 4560)
        assertNull(state.update(Pose(10f, -37.5f), 5759))
        assertEquals(GazeAction.EXIT, state.update(Pose(10f, -37.5f), 5760))
    }

    @Test fun viewingMenuExitIsSeparateFromSettings() {
        val state = GazeMenuState(controls = GazeControls.viewing)
        state.update(Pose(), 1000)
        state.update(Pose(0f, 22f), 1050)
        state.update(Pose(0f, 22f), 1400)
        assertNull(state.candidate)
        state.update(Pose(10f, 30f), 1500)
        assertEquals(GazeAction.EXIT, state.update(Pose(10f, 30f), 2400))
    }
}
