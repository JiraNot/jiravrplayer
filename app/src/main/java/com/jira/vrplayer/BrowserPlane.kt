package com.jira.vrplayer

import kotlin.math.cos
import kotlin.math.tan

internal object BrowserPlane {
    const val DEPTH = 2.6f
    const val WIDTH = 2.9f
    const val HALF_IPD = .032f
    const val VERTICAL_TAN = .64f
    const val CONTROL_SPAN = 122f

    fun fixedGaze(pose: Pose, eyeAspect: Float, sourceAspect: Float, zoom: Float, warp: Float): Pair<Float, Float>? {
        val unit = minOf(eyeAspect, 1f) / CONTROL_SPAN
        val x = 2f * pose.yaw * unit / eyeAspect
        val y = 2f * pose.pitch * unit
        val lens = 1f + warp * (x*x + y*y)
        val width = WIDTH * zoom
        val u = .5f + x * lens * eyeAspect * VERTICAL_TAN * DEPTH / width
        val v = .5f - y * lens * VERTICAL_TAN * DEPTH / (width / sourceAspect)
        return if (u in 0f..1f && v in 0f..1f) u to v else null
    }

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
