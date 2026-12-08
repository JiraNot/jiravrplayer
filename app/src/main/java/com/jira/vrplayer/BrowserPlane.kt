package com.jira.vrplayer

import kotlin.math.cos
import kotlin.math.tan

internal object BrowserPlane {
    const val DEPTH = 2.6f
    const val WIDTH = 2.9f
    const val HALF_IPD = .032f
    const val VERTICAL_TAN = .64f

    /** Center ray intersects the finite world-space browser plane. */
    fun gaze(pose: Pose, sourceAspect: Float, zoom: Float): Pair<Float, Float>? {
        if (kotlin.math.abs(pose.yaw) >= 90 || kotlin.math.abs(pose.pitch) >= 90) return null
        val yaw = Math.toRadians(pose.yaw.toDouble())
        val pitch = Math.toRadians(pose.pitch.toDouble())
        val width = WIDTH * zoom
        val height = width / sourceAspect
        val u = .5 + DEPTH * tan(yaw) / width
        val v = .5 - DEPTH * tan(pitch) / (height * cos(yaw))
        return if (u in 0.0..1.0 && v in 0.0..1.0) u.toFloat() to v.toFloat() else null
    }

    fun convergence(eye: Int, eyeAspect: Float, depth: Float = DEPTH): Float {
        return (if (eye == 0) 1f else -1f) * HALF_IPD / (depth * VERTICAL_TAN * eyeAspect * 2f)
    }
}
