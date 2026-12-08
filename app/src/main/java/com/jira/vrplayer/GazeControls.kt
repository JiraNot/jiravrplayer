package com.jira.vrplayer

import kotlin.math.abs

internal enum class GazeAction(val label: String) {
    BACK("−10 sec"),
    PLAY_PAUSE("Play / Pause"),
    FORWARD("+10 sec"),
    RECENTER("Recenter"),
    BROWSER("Browse"),
    COLLECTION("Lists"),
    SETTINGS("Settings"),
    EXIT("Exit VR")
}

internal data class GazeControl(
    val action: GazeAction,
    val x: Float,
    val y: Float,
    val halfWidth: Float,
    val halfHeight: Float
) {
    fun contains(x: Float, y: Float): Boolean =
        abs(x - this.x) <= halfWidth && abs(y - this.y) <= halfHeight
}

/** Dimensions are degrees from the menu anchor, shared by rendering and hit testing. */
internal object GazeControls {
    private val transport = listOf(
        GazeControl(GazeAction.BACK, -16f, 6f, 6.8f, 5.5f),
        GazeControl(GazeAction.PLAY_PAUSE, 0f, 6f, 8.3f, 5.5f),
        GazeControl(GazeAction.FORWARD, 16f, 6f, 6.8f, 5.5f)
    )
    val web = transport + listOf(
        GazeControl(GazeAction.BROWSER, -18f, -7.5f, 4.1f, 4.4f),
        GazeControl(GazeAction.COLLECTION, -9f, -7.5f, 4.1f, 4.4f),
        GazeControl(GazeAction.RECENTER, 0f, -7.5f, 4.1f, 4.4f),
        GazeControl(GazeAction.SETTINGS, 9f, -7.5f, 4.1f, 4.4f),
        GazeControl(GazeAction.EXIT, 18f, -7.5f, 4.1f, 4.4f)
    )
    val playback = transport + listOf(
        GazeControl(GazeAction.RECENTER, -15f, -7.5f, 7f, 4.4f),
        GazeControl(GazeAction.SETTINGS, 0f, -7.5f, 7f, 4.4f),
        GazeControl(GazeAction.EXIT, 15f, -7.5f, 7f, 4.4f)
    )

    val viewing = listOf(
        GazeControl(GazeAction.RECENTER, -14f, 0f, 6.2f, 5.2f),
        GazeControl(GazeAction.SETTINGS, 0f, 0f, 6.2f, 5.2f),
        GazeControl(GazeAction.EXIT, 14f, 0f, 6.2f, 5.2f)
    )
}
