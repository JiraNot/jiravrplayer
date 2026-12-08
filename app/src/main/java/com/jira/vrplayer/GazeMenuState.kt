package com.jira.vrplayer

import kotlin.math.abs
import kotlin.math.sign

/** Head-menu state is independent of Android so deliberate activation can be tested. */
class GazeMenuState(private val panorama: Boolean = false) {
    var anchor: Pose? = null
        private set
    var candidate = -1
        private set
    var selectionArmed = false
        private set
    var cooldownUntilMs = 0L
        private set

    private var readyToOpen = false
    private var tiltSinceMs: Long? = null
    private var dwellSinceMs = 0L
    private var openedAtMs = 0L
    private var entryCandidate = -1
    private var noHitSinceMs: Long? = null
    private var firstTiltDirection = 0f
    private var secondTiltDeadlineMs = 0L

    fun reset(nowMs: Long) {
        anchor = null
        candidate = -1
        selectionArmed = false
        readyToOpen = false
        tiltSinceMs = null
        noHitSinceMs = null
        firstTiltDirection = 0f
        secondTiltDeadlineMs = 0L
        cooldownUntilMs = nowMs + 900L
    }

    fun progress(nowMs: Long): Float =
        if (selectionArmed && candidate >= 0) ((nowMs - dwellSinceMs) / 900f).coerceIn(0f, 1f) else 0f

    /** Returns a button index once, after intentional movement and a complete dwell. */
    fun update(pose: Pose, nowMs: Long): Int? {
        val base = anchor
        if (base == null) {
            if (firstTiltDirection != 0f && nowMs > secondTiltDeadlineMs) firstTiltDirection = 0f
            if (abs(pose.pitch) < 12f) readyToOpen = true
            if (readyToOpen && nowMs >= cooldownUntilMs && abs(pose.pitch) > 20f) {
                val started = tiltSinceMs ?: nowMs.also { tiltSinceMs = it }
                if (nowMs - started >= 350L) {
                    if (panorama && sign(pose.pitch) != firstTiltDirection) {
                        firstTiltDirection = sign(pose.pitch)
                        secondTiltDeadlineMs = nowMs + 2000L
                        readyToOpen = false
                        tiltSinceMs = null
                        return null
                    }
                    // Keep the nearest row outside the neutral viewing band. With an
                    // anchor of 22 degrees, returning to zero used to select Zoom +.
                    val newAnchor = Pose(pose.yaw, menuPitch(pose.pitch))
                    anchor = newAnchor
                    openedAtMs = nowMs
                    entryCandidate = hit(pose, newAnchor)
                    candidate = entryCandidate
                    dwellSinceMs = nowMs
                    selectionArmed = false
                    readyToOpen = false
                    tiltSinceMs = null
                    noHitSinceMs = null
                }
            } else {
                tiltSinceMs = null
            }
            return null
        }

        val x = angleDelta(pose.yaw, base.yaw)
        val y = pose.pitch - base.pitch
        val returnedToView = nowMs - openedAtMs >= 200L && abs(pose.pitch) <= 8f
        if (returnedToView || abs(x) > 53f || abs(y) > 42f) {
            reset(nowMs)
            return null
        }

        val next = hit(pose, base)
        if (next != candidate) {
            candidate = next
            dwellSinceMs = nowMs
        }
        if (next < 0) {
            val started = noHitSinceMs ?: nowMs.also { noHitSinceMs = it }
            if (nowMs - started >= 12000L) {
                reset(nowMs)
                return null
            }
        } else {
            noHitSinceMs = null
        }
        if (!selectionArmed) {
            // Any button may be under the reticle when the menu appears. Do not
            // activate it merely because the user is still holding their head.
            if (next != entryCandidate) {
                selectionArmed = true
                dwellSinceMs = nowMs
            }
            return null
        }
        if (next >= 0 && nowMs - dwellSinceMs >= 900L) {
            reset(nowMs)
            return next
        }
        return null
    }

    companion object {
        fun angleDelta(a: Float, b: Float): Float = ((a - b + 540f) % 360f) - 180f
        const val BUTTON_HALF_WIDTH = 9.3f
        const val BUTTON_HALF_HEIGHT = 5.7f
        fun target(index: Int): Pair<Float, Float> = ((index % 3 - 1) * 20f) to (16f - index / 3 * 16f)
        fun menuPitch(openingPitch: Float): Float = sign(openingPitch) * abs(openingPitch).coerceIn(36f, 54f)

        private fun hit(pose: Pose, base: Pose): Int {
            val x = angleDelta(pose.yaw, base.yaw)
            val y = pose.pitch - base.pitch
            return (0..8).firstOrNull { index ->
                val (tx, ty) = target(index)
                abs(x - tx) <= BUTTON_HALF_WIDTH && abs(y - ty) <= BUTTON_HALF_HEIGHT
            } ?: -1
        }
    }
}
