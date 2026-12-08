package com.jira.vrplayer

import org.junit.Assert.*
import org.junit.Test

class HeadsetPanelTest {
    @Test fun readingSettingsDoNotChangeTheaterSize() {
        val original = VrSettings(profile = VrProfile(zoom = .75f))
        val updated = original.adjust(HeadsetField.WEB_SIZE, 1).adjust(HeadsetField.WEB_TEXT, 1)
        assertEquals(.75f, updated.profile.zoom)
        assertEquals(1.05f, updated.profile.webZoom)
        assertEquals(110, updated.profile.webTextPercent)
        val cinema = updated.adjust(HeadsetField.ZOOM, -1)
        assertEquals(updated.profile.webZoom, cinema.profile.webZoom)
        assertEquals(updated.profile.webTextPercent, cinema.profile.webTextPercent)
    }

    @Test fun fixedBrowserCursorMapsToThePictureAndRejectsOffscreenTargets() {
        assertEquals(.5f to .5f, BrowserPlane.fixedGaze(Pose(), 1f, 16f/9f, 1f, .2f))
        val right = requireNotNull(BrowserPlane.fixedGaze(Pose(20f, 0f), 1f, 16f/9f, 1f, 0f))
        assertTrue(right.first > .5f)
        assertEquals(.5f, right.second)
        assertNull(BrowserPlane.fixedGaze(Pose(0f, -40f), 1f, 16f/9f, 1f, .2f))
    }

    @Test fun browserPlaneGazeUsesItsEdgesAndStereoConvergence() {
        assertEquals(.5f to .5f, BrowserPlane.gaze(Pose(), 16f/9f, 1f))
        assertTrue(requireNotNull(BrowserPlane.gaze(Pose(17f, 7f), 16f/9f, 1f)).first > .5f)
        assertTrue(requireNotNull(BrowserPlane.gaze(Pose(17f, 7f), 16f/9f, 1f)).second < .5f)
        assertNull(BrowserPlane.gaze(Pose(42f, 0f), 16f/9f, 1f))
        assertTrue(BrowserPlane.convergence(0, 1f) > 0f)
        assertEquals(-BrowserPlane.convergence(0, 1f), BrowserPlane.convergence(1, 1f), .00001f)
    }

    @Test fun successiveLiveAdjustmentsRequireLeavingTheButton() {
        val target = HeadsetPanels.layout(HeadsetPage.LENSES).buttons
            .first { it.event == HeadsetEvent.ADJUST && it.delta > 0 }
        val state = HeadsetDwell()
        state.reset(target, 100)
        assertNull(state.update(target, 2000, 900))
        state.update(null, 2100, 900)
        state.update(target, 2200, 900)
        assertNull(state.update(target, 3099, 900))
        assertEquals(target, state.update(target, 3100, 900))
        assertNull(state.update(target, 4400, 900))
        val updated = VrSettings().adjust(requireNotNull(target.field), target.delta)
        assertEquals(.01f, updated.profile.separation, .00001f)
        assertEquals("1%", updated.readout(HeadsetField.SEPARATION))
    }

    @Test fun browserDockLeavesThePageCenterClickableAndHasAYouTubeAction() {
        val layout = HeadsetPanels.layout(HeadsetPage.BROWSER)
        assertFalse(layout.covers(Pose()))
        assertTrue(layout.buttons.any { it.event == HeadsetEvent.YOUTUBE })
        assertTrue(layout.buttons.any { it.event == HeadsetEvent.DOWN })
    }
}
