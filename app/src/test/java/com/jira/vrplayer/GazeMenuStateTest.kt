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
            assertNull(state.update(Pose(), 4000L))
        }
    }

    @Test fun menuRowsStayAwayFromNeutralViewingBand() {
        for (pitch in listOf(21f, 22f, 35f, 80f, -21f, -22f, -35f, -80f)) {
            val anchor = GazeMenuState.menuPitch(pitch)
            for (rowIndex in listOf(1, 4, 7)) {
                val targetPitch = anchor + GazeMenuState.target(rowIndex).second
                assertTrue(abs(targetPitch) >= 20f)
                assertTrue(abs(targetPitch) <= 70f)
            }
        }
    }

    @Test fun buttonUnderReticleAtOpeningDoesNotActivateByItself() {
        val state = opened()
        assertEquals(7, state.candidate)
        assertNull(state.update(Pose(0f, 22f), 4000L))
        assertFalse(state.selectionArmed)
        assertNotNull(state.anchor)
    }

    @Test fun intentionalMoveAndCompleteDwellActivateOnlyOnce() {
        val state = opened()
        assertNull(state.update(Pose(0f, 36f), 1600L))
        assertTrue(state.selectionArmed)
        assertNull(state.update(Pose(0f, 36f), 2499L))
        assertEquals(4, state.update(Pose(0f, 36f), 2500L))
        assertNull(state.anchor)
        assertNull(state.update(Pose(0f, 36f), 5000L))
    }

    @Test fun movingToAnotherButtonRestartsDwell() {
        val state = opened()
        state.update(Pose(0f, 36f), 1600L)
        state.update(Pose(20f, 36f), 2000L)
        state.update(Pose(0f, 36f), 2200L)
        assertNull(state.update(Pose(0f, 36f), 3099L))
        assertEquals(4, state.update(Pose(0f, 36f), 3100L))
    }

    @Test fun yawWrapDoesNotMoveMenuAcrossAnEntireTurn() {
        val state = opened(yaw = 179f)
        state.update(Pose(-179f, 36f), 1600L)
        assertEquals(4, state.candidate)
        assertEquals(2f, GazeMenuState.angleDelta(-179f, 179f), .0001f)
        assertEquals(4, state.update(Pose(-179f, 36f), 2500L))
    }

    @Test fun aSinglePanoramaTiltDoesNotOpenControls() {
        val state = GazeMenuState(panorama = true)
        state.update(Pose(), 1_000L)
        state.update(Pose(25f, 25f), 1_100L)
        state.update(Pose(25f, 28f), 1_550L)
        state.update(Pose(55f, 40f), 2_200L)
        state.update(Pose(80f, 30f), 4_000L)
        assertNull(state.anchor)
    }

    @Test fun panoramaControlsRequireTwoTiltsInTheSameDirection() {
        val state = GazeMenuState(panorama = true)
        state.update(Pose(), 1_000L)
        state.update(Pose(25f, -24f), 1_100L)
        state.update(Pose(25f, -24f), 1_450L)
        state.update(Pose(25f, 0f), 1_600L)
        state.update(Pose(25f, -24f), 1_750L)
        assertNull(state.anchor)
        state.update(Pose(25f, -24f), 2_100L)
        assertEquals(Pose(25f, -36f), state.anchor)
    }

    @Test fun dwellUsesTheVisibleButtonBounds() {
        val state = opened()
        state.update(Pose(8f, 40f), 1_600L)
        assertEquals(4, state.candidate)
        assertEquals(4, state.update(Pose(8f, 40f), 2_500L))
    }
}
