package com.jira.vrplayer

internal data class EyeAlignment(val x: Float = 0f, val y: Float = 0f)

/** Eye shifts are fractions of each viewport's width and height. Positive moves right and down. */
internal data class VrProfile(
    val separation: Float = 0f,
    val leftX: Float = 0f,
    val rightX: Float = 0f,
    val leftY: Float = 0f,
    val rightY: Float = 0f,
    val zoom: Float = 1f,
    val webZoom: Float = 1f,
    val webTextPercent: Int = 100,
    val distortion: Float = 0f,
    val leftColor: Float = 0f,
    val rightColor: Float = 0f,
    val panoramaFov: Float = 90f,
    val headLocked: Boolean = false,
    val dwellMs: Long = 900L,
    val tiltDegrees: Float = 20f
) {
    fun eye(index: Int): EyeAlignment = if (index == 0) {
        EyeAlignment(separation + leftX, leftY)
    } else {
        EyeAlignment(-separation + rightX, rightY)
    }

    fun centered(): Boolean = eye(0) == EyeAlignment() && eye(1) == EyeAlignment()
}
