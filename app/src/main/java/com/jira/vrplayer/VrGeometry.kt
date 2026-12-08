package com.jira.vrplayer

data class Pose(val yaw: Float = 0f, val pitch: Float = 0f)

/** Normalized video rectangle in a browser texture, measured from its top left. */
data class VideoRegion(val left: Float, val top: Float, val width: Float, val height: Float, val aspect: Float) {
    val valid: Boolean
        get() = left in 0f..1f && top in 0f..1f && width > 0f && height > 0f &&
            left + width <= 1.001f && top + height <= 1.001f && aspect.isFinite() && aspect > 0f
}

/** Texture packing and displayed eye aspect are independent for half-resolution stereo. */
enum class Packing(val textureLayout: Int, private val eyeAspectScale: Float) {
    MONO(0, 1f),
    SBS(1, .5f),
    TOP_BOTTOM(2, 2f),
    HALF_SBS(1, 1f),
    HALF_TOP_BOTTOM(2, 1f);

    fun eyeAspect(sourceAspect: Float): Float = sourceAspect * eyeAspectScale
}

enum class Projection { FLAT, VR180, VR360 }
