package com.jira.vrplayer

import kotlin.math.abs

internal enum class HeadsetPage { BROWSER, KEYBOARD, SETTINGS, LENSES, EYES, PICTURE, CONTROLS, COLLECTION, PLAYBACK_HELP, WEB_VIEW }

internal enum class HeadsetEvent {
    MOVIE, CLOSE, EXIT, BROWSER, SEARCH, YOUTUBE, BACK, UP, DOWN,
    SETTINGS, LENSES, EYES, PICTURE, CONTROLS, GRID,
    KEYSET, TYPE, DELETE, SPACE, SUBMIT, ADJUST, VOICE, BILIBILI, LIST, COMMENTS, ITEM, NEXT, RECENTER, WEB_CLICK, TEST_EYE,
    OPEN_EXTERNAL, WEB_VIEW
}

internal enum class HeadsetField(val title: String) {
    SEPARATION("Eye separation"), ZOOM("Screen size"), WARP("Lens warp"),
    LEFT_X("Left horizontal"), RIGHT_X("Right horizontal"), LEFT_Y("Left height"), RIGHT_Y("Right height"),
    PACKING("Source format"), PROJECTION("Projection"), FOV("Panorama field of view"), LOCK("Flat head lock"),
    DWELL("Gaze hold"), TILT("Menu tilt"), LEFT_COLOR("Left color fringe"), RIGHT_COLOR("Right color fringe"),
    WEB_SIZE("Web screen size"), WEB_TEXT("Web text size")
}

internal data class HeadsetButton(
    val text: String, val event: HeadsetEvent, val x: Float, val y: Float,
    val width: Float, val height: Float = 6f, val field: HeadsetField? = null,
    val delta: Int = 0, val primary: Boolean = false
) {
    fun hit(pose: Pose) = abs(pose.yaw - x) <= width / 2f && abs(pose.pitch - y) <= height / 2f
}

internal data class HeadsetReadout(val text: String, val x: Float, val y: Float, val key: HeadsetField? = null)

internal data class HeadsetLayout(
    val page: HeadsetPage,
    val title: String,
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val buttons: List<HeadsetButton>,
    val readouts: List<HeadsetReadout> = emptyList()
) {
    fun covers(pose: Pose) = abs(pose.yaw-centerX) <= width/2f && abs(pose.pitch-centerY) <= height/2f
}

internal object HeadsetPanels {
    private val keyboard = listOf(
        listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM"),
        listOf("1234567890", ".-_/&?=+@", ":%#"),
        listOf("กขฃคฅฆงจฉช", "ซฌญฎฏฐฑฒณด", "ตถทธนบปผฝพ"),
        listOf("ฟภมยรลวศษส", "หฬอฮะาำิีึ", "ืุูเแโใไๅ็"),
        listOf("่้๊๋์ัฤฦฯๆ", "๐๑๒๓๔๕๖๗๘๙")
    )

    fun layout(page: HeadsetPage, keypad: Int = 0, browsingSettings: Boolean = false): HeadsetLayout = when (page) {
        HeadsetPage.BROWSER -> HeadsetLayout(page, "VR BROWSER", 0f, -29f, 53f, 28f, listOf(
            HeadsetButton("Back", HeadsetEvent.BACK, -21f, -21f, 8f),
            HeadsetButton("↑ Page", HeadsetEvent.UP, -12f, -21f, 9f),
            HeadsetButton("↓ Page", HeadsetEvent.DOWN, -2f, -21f, 10f),
            HeadsetButton("Search", HeadsetEvent.SEARCH, 8f, -21f, 8f, primary = true),
            HeadsetButton("YouTube", HeadsetEvent.YOUTUBE, 19f, -21f, 11f),
            HeadsetButton("Bilibili", HeadsetEvent.BILIBILI, -21f, -28f, 8f),
            HeadsetButton("Lists", HeadsetEvent.LIST, -12f, -28f, 8f),
            HeadsetButton("Settings", HeadsetEvent.SETTINGS, -2f, -28f, 10f),
            HeadsetButton("Watch", HeadsetEvent.MOVIE, 9f, -28f, 10f, primary = true),
            HeadsetButton("Exit VR", HeadsetEvent.EXIT, 21f, -28f, 9f),
            HeadsetButton("Recenter", HeadsetEvent.RECENTER, -9f, -35f, 12f),
            HeadsetButton("Web click", HeadsetEvent.WEB_CLICK, 6f, -35f, 14f)
        ))
        HeadsetPage.KEYBOARD -> {
            val keys = keyboard[keypad.coerceIn(keyboard.indices)].flatMapIndexed { row, letters ->
                letters.mapIndexed { col, letter ->
                    HeadsetButton(letter.toString(), HeadsetEvent.TYPE,
                        (col - (letters.length-1)/2f)*4.4f, 4f-row*5.7f, 4.05f, 5f)
                }
            }
            HeadsetLayout(page, "HEADSET SEARCH", 0f, 0f, 52f, 36f, keys + listOf(
                HeadsetButton("Voice", HeadsetEvent.VOICE, 19f, 14.4f, 10f, 4.7f, primary = true),
                HeadsetButton("EN / TH", HeadsetEvent.KEYSET, -20f, -13.5f, 9f, 5.6f),
                HeadsetButton("Space", HeadsetEvent.SPACE, -8f, -13.5f, 13f, 5.6f),
                HeadsetButton("Delete", HeadsetEvent.DELETE, 3f, -13.5f, 8f, 5.6f),
                HeadsetButton("Search", HeadsetEvent.SUBMIT, 12f, -13.5f, 8f, 5.6f, primary = true),
                HeadsetButton("Close", HeadsetEvent.BROWSER, 21f, -13.5f, 8f, 5.6f)
            ))
        }
        HeadsetPage.SETTINGS -> HeadsetLayout(page, "LIVE VR SETTINGS", 16f, 0f, 30f, 37f, listOf(
            HeadsetButton("Lenses", HeadsetEvent.LENSES, 16f, 11f, 24f),
            HeadsetButton("Per-eye alignment", HeadsetEvent.EYES, 16f, 4f, 24f),
            if (browsingSettings) HeadsetButton("Web view", HeadsetEvent.WEB_VIEW, 16f, -3f, 24f)
            else HeadsetButton("Picture", HeadsetEvent.PICTURE, 16f, -3f, 24f),
            HeadsetButton("Head controls", HeadsetEvent.CONTROLS, 16f, -10f, 24f),
            HeadsetButton("Grid", HeadsetEvent.GRID, 7f, -16f, 9f, 5f),
            HeadsetButton("Back to view", HeadsetEvent.CLOSE, 22f, -16f, 15f, 5f, primary = true)
        ))
        HeadsetPage.LENSES -> settings(page, "LENS SETUP", HeadsetField.SEPARATION, HeadsetField.WARP,
            HeadsetField.LEFT_COLOR, HeadsetField.RIGHT_COLOR)
        HeadsetPage.EYES -> settings(page, "PER-EYE ALIGNMENT",
            HeadsetField.LEFT_X, HeadsetField.RIGHT_X, HeadsetField.LEFT_Y, HeadsetField.RIGHT_Y)
        HeadsetPage.PICTURE -> settings(page, "PICTURE",
            HeadsetField.PACKING, HeadsetField.PROJECTION, HeadsetField.ZOOM, HeadsetField.FOV)
        HeadsetPage.CONTROLS -> settings(page, "HEAD CONTROLS", HeadsetField.DWELL, HeadsetField.TILT)
        HeadsetPage.WEB_VIEW -> settings(page, "WEB VIEW", HeadsetField.WEB_SIZE, HeadsetField.WEB_TEXT)
        HeadsetPage.COLLECTION -> collection(emptyList(), false, false)
        HeadsetPage.PLAYBACK_HELP -> playbackHelp("Video unavailable", "Open the page to check its player.")
    }

    fun playbackHelp(title: String, detail: String) = HeadsetLayout(
        HeadsetPage.PLAYBACK_HELP, "PLAYBACK", 0f, 0f, 54f, 23f,
        listOf(
            HeadsetButton("Back to web", HeadsetEvent.BROWSER, -13f, -6f, 21f, primary = true),
            HeadsetButton("Open app / browser", HeadsetEvent.OPEN_EXTERNAL, 12f, -6f, 25f)
        ),
        listOf(HeadsetReadout(title, -24f, 3f), HeadsetReadout(detail, -24f, -.6f))
    )

    fun collection(items: List<String>, comments: Boolean, more: Boolean): HeadsetLayout {
        val buttons = items.mapIndexedNotNull { index, title ->
            if (comments) null else HeadsetButton(title, HeadsetEvent.ITEM, 17f, 11f-index*7f, 29f, delta = index)
        }
        val lines = if (comments) items.mapIndexed { index, line -> HeadsetReadout(line, 4f, 11f-index*8f) } else emptyList()
        val empty = if (items.isEmpty()) listOf(HeadsetReadout(
            if (comments) "Open comments on the website first" else "No visible items on this page", 4f, 8f)) else emptyList()
        return HeadsetLayout(HeadsetPage.COLLECTION, if (comments) "COMMENTS" else "PLAYLIST / UP NEXT",
            17f, 0f, 33f, 39f, buttons + listOf(
                HeadsetButton(if (comments) "Lists" else "Comments",
                    if (comments) HeadsetEvent.LIST else HeadsetEvent.COMMENTS, 7f, -16f, 10f),
                HeadsetButton(if (more) "Next" else "First", HeadsetEvent.NEXT, 17f, -16f, 8f),
                HeadsetButton("Done", HeadsetEvent.CLOSE, 27f, -16f, 9f, primary = true)
            ), lines + empty)
    }

    private fun settings(page: HeadsetPage, title: String, vararg fields: HeadsetField): HeadsetLayout {
        val labels = fields.mapIndexed { index, field ->
            HeadsetReadout(field.title, 5f, 11f - index*7f, field)
        }
        val adjustments = labels.flatMap { row -> listOf(
            HeadsetButton("−", HeadsetEvent.ADJUST, 20.5f, row.y, 5.3f, 5.4f, row.key, -1),
            HeadsetButton("+", HeadsetEvent.ADJUST, 26.9f, row.y, 5.3f, 5.4f, row.key, 1, true)
        ) }
        val eyeTest = if (page == HeadsetPage.LENSES)
            listOf(HeadsetButton("Test eye", HeadsetEvent.TEST_EYE, 16f, -23f, 17f, 5f)) else emptyList()
        val bottom = listOf(
            HeadsetButton("Settings", HeadsetEvent.SETTINGS, 7f, -16f, 10f, 5f),
            HeadsetButton("Done", HeadsetEvent.CLOSE, 26f, -16f, 8f, 5f, primary = true)
        ) + if (page == HeadsetPage.WEB_VIEW) emptyList() else
            listOf(HeadsetButton("Grid", HeadsetEvent.GRID, 17f, -16f, 8f, 5f))
        return HeadsetLayout(page, title, 16f, if (eyeTest.isEmpty()) 0f else -3f, 31f,
            if (eyeTest.isEmpty()) 39f else 46f, adjustments + eyeTest + bottom, labels)
    }

    fun nextKeyset(current: Int): Int = (current + 1) % keyboard.size
    fun keysetLabel(current: Int): String = when (current) {
        0 -> "English"
        1 -> "Numbers"
        else -> "ไทย ${current - 1}/3"
    }
}

/** One command per intentional look. Changing panel arms only after leaving the first target. */
internal class HeadsetDwell {
    var target: HeadsetButton? = null
        private set
    private var since = 0L
    private var sent = false

    fun reset(initial: HeadsetButton?, now: Long) {
        target = initial
        since = now
        sent = initial != null
    }

    fun progress(now: Long, holdMs: Long): Float =
        if (target == null || sent) 0f else ((now - since) / holdMs.toFloat()).coerceIn(0f, 1f)

    fun update(next: HeadsetButton?, now: Long, holdMs: Long): HeadsetButton? {
        if (next != target) {
            target = next
            since = now
            sent = false
        }
        if (next != null && !sent && now - since >= holdMs) {
            sent = true
            return next
        }
        return null
    }
}
