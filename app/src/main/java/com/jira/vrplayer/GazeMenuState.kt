package com.jira.vrplayer

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign

/** Head-menu state is independent of Android so deliberate activation can be tested. */
internal class GazeMenuState(
    private val panorama: Boolean = false,
    var dwellMs: Long = 900L,
    var tiltDegrees: Float = 20f,
    val controls: List<GazeControl> = GazeControls.playback
) {
    var anchor: Pose? = null
        private set
    var candidate: GazeAction? = null
        private set
    var selectionArmed = false
        private set
    var cooldownUntilMs = 0L
        private set
    var dismissedAtNeutral = false
        private set

    private var readyToOpen = false
    private var tiltSinceMs: Long? = null
    private var dwellSinceMs = 0L
    private var openedAtMs = 0L
    private var entryCandidate: GazeAction? = null
    private var noHitSinceMs: Long? = null
    private var firstTiltDirection = 0f
    private var secondTiltDeadlineMs = 0L

    fun reset(nowMs: Long) {
        anchor = null
        candidate = null
        selectionArmed = false
        readyToOpen = false
        tiltSinceMs = null
        noHitSinceMs = null
        firstTiltDirection = 0f
        secondTiltDeadlineMs = 0L
        cooldownUntilMs = nowMs + 900L
    }

    fun openForPointer(pose: Pose, nowMs: Long) {
        reset(nowMs)
        anchor = pose
        openedAtMs = nowMs
    }

    fun progress(nowMs: Long): Float =
        if (selectionArmed && candidate != null) ((nowMs - dwellSinceMs) / dwellMs.toFloat()).coerceIn(0f, 1f) else 0f

    /** Returns the selected action once, after intentional movement and a complete dwell. */
    fun update(pose: Pose, nowMs: Long): GazeAction? {
        dismissedAtNeutral = false
        val base = anchor
        if (base == null) {
            if (firstTiltDirection != 0f && nowMs > secondTiltDeadlineMs) firstTiltDirection = 0f
            if (abs(pose.pitch) < 12f && abs(pose.yaw) <= 18f) readyToOpen = true
            val pitch = abs(pose.pitch)
            if (readyToOpen && nowMs >= cooldownUntilMs && abs(pose.yaw) <= 24f &&
                pitch > tiltDegrees && pitch <= 50f) {
                val started = tiltSinceMs ?: nowMs.also { tiltSinceMs = it }
                if (nowMs - started >= 350L) {
                    if (panorama && sign(pose.pitch) != firstTiltDirection) {
                        firstTiltDirection = sign(pose.pitch)
                        secondTiltDeadlineMs = nowMs + 2000L
                        readyToOpen = false
                        tiltSinceMs = null
                        return null
                    }
                    // Keep a fixed anchor relative to Recenter. Using the opening yaw
                    // made later menus follow the gaze left over from the previous command.
                    val newAnchor = Pose(0f, menuPitch(pose.pitch, tiltDegrees))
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
            dismissedAtNeutral = returnedToView
            return null
        }

        val next = hit(pose, base)
        if (next != candidate) {
            candidate = next
            dwellSinceMs = nowMs
        }
        if (next == null) {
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
        if (next != null && nowMs - dwellSinceMs >= dwellMs) {
            reset(nowMs)
            return next
        }
        return null
    }

    private fun hit(pose: Pose, base: Pose): GazeAction? {
        val x = angleDelta(pose.yaw, base.yaw)
        val y = pose.pitch - base.pitch
        return controls.firstOrNull { it.contains(x, y) }?.action
    }

    companion object {
        fun angleDelta(a: Float, b: Float): Float = ((a - b + 540f) % 360f) - 180f
        fun menuPitch(openingPitch: Float, threshold: Float = 20f): Float =
            sign(openingPitch) * max(30f, threshold + 3f)
    }
}
