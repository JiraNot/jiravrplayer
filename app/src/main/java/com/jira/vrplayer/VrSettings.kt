package com.jira.vrplayer

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import kotlin.math.roundToInt

internal data class VrSettings(
    val profile: VrProfile = VrProfile(),
    val packing: Packing = Packing.MONO,
    val projection: Projection = Projection.FLAT,
    val websiteGaze: Boolean = false
)

internal fun VrSettings.adjust(field: HeadsetField, step: Int): VrSettings {
    fun fine(value: Float, min: Float, max: Float): Float =
        ((value*100).roundToInt() + step).coerceIn((min*100).roundToInt(), (max*100).roundToInt()) / 100f
    val p = profile
    return when (field) {
        HeadsetField.SEPARATION -> copy(profile = p.copy(separation = fine(p.separation, -.09f, .09f)))
        HeadsetField.ZOOM -> copy(profile = p.copy(zoom = (p.zoom + step*.05f).coerceIn(.5f, 1.8f)))
        HeadsetField.WEB_SIZE -> copy(profile = p.copy(webZoom =
            ((p.webZoom*100).roundToInt() + step*5).coerceIn(60, 110) / 100f))
        HeadsetField.WEB_TEXT -> copy(profile = p.copy(webTextPercent = (p.webTextPercent + step*10).coerceIn(100, 180)))
        HeadsetField.WARP -> copy(profile = p.copy(distortion = fine(p.distortion, -.08f, .30f)))
        HeadsetField.LEFT_COLOR -> copy(profile = p.copy(leftColor = fine(p.leftColor, -.06f, .06f)))
        HeadsetField.RIGHT_COLOR -> copy(profile = p.copy(rightColor = fine(p.rightColor, -.06f, .06f)))
        HeadsetField.LEFT_X -> copy(profile = p.copy(leftX = fine(p.leftX, -.06f, .06f)))
        HeadsetField.RIGHT_X -> copy(profile = p.copy(rightX = fine(p.rightX, -.06f, .06f)))
        HeadsetField.LEFT_Y -> copy(profile = p.copy(leftY = fine(p.leftY, -.09f, .09f)))
        HeadsetField.RIGHT_Y -> copy(profile = p.copy(rightY = fine(p.rightY, -.09f, .09f)))
        HeadsetField.PACKING -> copy(packing = Packing.entries[Math.floorMod(packing.ordinal+step, Packing.entries.size)])
        HeadsetField.PROJECTION -> copy(projection = Projection.entries[Math.floorMod(projection.ordinal+step, Projection.entries.size)])
        HeadsetField.FOV -> copy(profile = p.copy(panoramaFov = (p.panoramaFov + step*5f).coerceIn(60f, 110f)))
        HeadsetField.LOCK -> copy(profile = p.copy(headLocked = !p.headLocked))
        HeadsetField.DWELL -> copy(profile = p.copy(dwellMs = (p.dwellMs + step*100).coerceIn(600, 1800)))
        HeadsetField.TILT -> copy(profile = p.copy(tiltDegrees = (p.tiltDegrees+step).coerceIn(15f, 30f)))
    }
}

internal fun VrSettings.readout(field: HeadsetField): String = when (field) {
    HeadsetField.SEPARATION -> "${(profile.separation*100).roundToInt()}%"
    HeadsetField.ZOOM -> "${(profile.zoom*100).roundToInt()}%"
    HeadsetField.WEB_SIZE -> "${(profile.webZoom*100).roundToInt()}%"
    HeadsetField.WEB_TEXT -> "${profile.webTextPercent}%"
    HeadsetField.WARP -> (profile.distortion*100).roundToInt().toString()
    HeadsetField.LEFT_COLOR -> "${(profile.leftColor*100).roundToInt()}%"
    HeadsetField.RIGHT_COLOR -> "${(profile.rightColor*100).roundToInt()}%"
    HeadsetField.LEFT_X -> "${(profile.leftX*100).roundToInt()}%"
    HeadsetField.RIGHT_X -> "${(profile.rightX*100).roundToInt()}%"
    HeadsetField.LEFT_Y -> "${(profile.leftY*100).roundToInt()}%"
    HeadsetField.RIGHT_Y -> "${(profile.rightY*100).roundToInt()}%"
    HeadsetField.PACKING -> when (packing) {
        Packing.MONO -> "2D / Mono"
        Packing.SBS -> "Full SBS"
        Packing.HALF_SBS -> "Half SBS"
        Packing.TOP_BOTTOM -> "Full top–bottom"
        Packing.HALF_TOP_BOTTOM -> "Half top–bottom"
    }
    HeadsetField.PROJECTION -> if (projection == Projection.FLAT) "Flat screen" else projection.name
    HeadsetField.FOV -> "${profile.panoramaFov.roundToInt()}°"
    HeadsetField.LOCK -> if (profile.headLocked) "On" else "Off"
    HeadsetField.DWELL -> "${profile.dwellMs} ms"
    HeadsetField.TILT -> "${profile.tiltDegrees.roundToInt()}°"
}

internal class VrSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("vr-settings", Context.MODE_PRIVATE)

    fun load() = VrSettings(
        VrProfile(
            separation = prefs.getFloat("separation", 0f).coerceIn(-.09f, .09f),
            leftX = prefs.getFloat("leftX", 0f).coerceIn(-.06f, .06f),
            rightX = prefs.getFloat("rightX", 0f).coerceIn(-.06f, .06f),
            leftY = prefs.getFloat("leftY", 0f).coerceIn(-.09f, .09f),
            rightY = prefs.getFloat("rightY", 0f).coerceIn(-.09f, .09f),
            zoom = prefs.getFloat("zoom", 1f).coerceIn(.5f, 1.8f),
            webZoom = prefs.getFloat("webZoom", 1f).coerceIn(.6f, 1.1f),
            webTextPercent = prefs.getInt("webTextPercent", 100).coerceIn(100, 180),
            distortion = prefs.getFloat("distortion", 0f).coerceIn(-.08f, .3f),
            leftColor = prefs.getFloat("leftColor", 0f).coerceIn(-.06f, .06f),
            rightColor = prefs.getFloat("rightColor", 0f).coerceIn(-.06f, .06f),
            panoramaFov = prefs.getFloat("panoramaFov", 90f).coerceIn(60f, 110f),
            headLocked = prefs.getBoolean("headLocked", false),
            dwellMs = prefs.getLong("dwellMs", 900L).coerceIn(600L, 1800L),
            tiltDegrees = prefs.getFloat("tiltDegrees", 20f).coerceIn(15f, 30f)
        ),
        Packing.entries.firstOrNull { it.name == prefs.getString("packing", null) } ?: Packing.MONO,
        Projection.entries.firstOrNull { it.name == prefs.getString("projection", null) } ?: Projection.FLAT,
        prefs.getBoolean("websiteGaze", false)
    )

    fun save(settings: VrSettings) {
        val profile = settings.profile
        prefs.edit()
            .putFloat("separation", profile.separation)
            .putFloat("leftX", profile.leftX).putFloat("rightX", profile.rightX)
            .putFloat("leftY", profile.leftY).putFloat("rightY", profile.rightY)
            .putFloat("zoom", profile.zoom).putFloat("distortion", profile.distortion)
            .putFloat("webZoom", profile.webZoom).putInt("webTextPercent", profile.webTextPercent)
            .putFloat("leftColor", profile.leftColor).putFloat("rightColor", profile.rightColor)
            .putFloat("panoramaFov", profile.panoramaFov).putBoolean("headLocked", profile.headLocked)
            .putLong("dwellMs", profile.dwellMs).putFloat("tiltDegrees", profile.tiltDegrees)
            .putString("packing", settings.packing.name).putString("projection", settings.projection.name)
            .putBoolean("websiteGaze", settings.websiteGaze)
            .apply()
    }
}

internal class VrSettingsPage(
    private val context: Context,
    private val current: () -> VrSettings,
    private val update: (VrSettings) -> Unit,
    private val preview: () -> Unit,
    private val restore: () -> Unit
) {
    fun view(scrollY: Int = 0): ScrollView {
        val scroll = ScrollView(context)
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(20), context.dp(22), context.dp(20), context.dp(22))
        }
        scroll.addView(body)
        fun add(view: View, gap: Int) {
            body.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(gap) })
        }
        add(context.label("VR settings", 32f, bold = true), 0)
        add(context.label("Adjust the picture to suit your viewer.", 15f, AppColors.muted), 8)
        val calibration = section("Manual lens setup",
            "Use the grid in your headset. Match the center targets and horizon, then check the grid edges.")
        calibration.addView(context.action("Start live headset setup", AppColors.accent, AppColors.onAccent, preview))
        val p = current().profile
        slider(calibration, "Eye separation", -9, 9, (p.separation * 100).roundToInt(), "%") {
            changeProfile { copy(separation = it / 100f) }
        }
        slider(calibration, "Left eye horizontal", -6, 6, (p.leftX * 100).roundToInt(), "%") {
            changeProfile { copy(leftX = it / 100f) }
        }
        slider(calibration, "Right eye horizontal", -6, 6, (p.rightX * 100).roundToInt(), "%") {
            changeProfile { copy(rightX = it / 100f) }
        }
        slider(calibration, "Left eye height", -9, 9, (p.leftY * 100).roundToInt(), "%") {
            changeProfile { copy(leftY = it / 100f) }
        }
        slider(calibration, "Right eye height", -9, 9, (p.rightY * 100).roundToInt(), "%") {
            changeProfile { copy(rightY = it / 100f) }
        }
        slider(calibration, "Lens warp", -8, 30, (p.distortion * 100).roundToInt(), "") {
            changeProfile { copy(distortion = it / 100f) }
        }
        slider(calibration, "Left color fringe", -6, 6, (p.leftColor * 100).roundToInt(), "%") {
            changeProfile { copy(leftColor = it / 100f) }
        }
        slider(calibration, "Right color fringe", -6, 6, (p.rightColor * 100).roundToInt(), "%") {
            changeProfile { copy(rightColor = it / 100f) }
        }
        add(calibration, 22)

        val picture = section("Picture")
        val packingLabels = arrayOf("2D / Mono", "Full side by side", "Full top–bottom", "Half side by side", "Half top–bottom")
        val projectionLabels = arrayOf("Flat screen", "VR180", "VR360")
        choice(picture, "Source format", packingLabels, { current().packing.ordinal }) {
            update(current().copy(packing = Packing.entries[it]))
        }
        choice(picture, "Projection", projectionLabels, { current().projection.ordinal }) {
            update(current().copy(projection = Projection.entries[it]))
        }
        slider(picture, "Flat screen size", 50, 180, (p.zoom * 100).roundToInt(), "%") {
            changeProfile { copy(zoom = it / 100f) }
        }
        slider(picture, "Panorama vertical field of view", 60, 110, p.panoramaFov.roundToInt(), "°") {
            changeProfile { copy(panoramaFov = it.toFloat()) }
        }
        picture.addView(Switch(context).apply {
            text = "Keep flat screen in front of me"
            setTextColor(AppColors.text)
            textSize = 14f
            minHeight = context.dp(48)
            isChecked = p.headLocked
            setOnCheckedChangeListener { _, checked -> changeProfile { copy(headLocked = checked) } }
        })
        add(picture, 16)

        val webView = section("VR Browser")
        slider(webView, "Web screen size", 60, 110, (p.webZoom * 100).roundToInt(), "%") {
            changeProfile { copy(webZoom = it / 100f) }
        }
        slider(webView, "Web text size", 100, 180, p.webTextPercent, "%") {
            changeProfile { copy(webTextPercent = it) }
        }
        add(webView, 16)

        val controls = section("Head controls", "Return to center to dismiss the menu. VR180 and VR360 use two tilts.")
        slider(controls, "Tilt to open the menu", 15, 30, p.tiltDegrees.roundToInt(), "°") {
            changeProfile { copy(tiltDegrees = it.toFloat()) }
        }
        slider(controls, "Gaze hold time", 6, 18, (p.dwellMs / 100).toInt(), " ms", 100) {
            changeProfile { copy(dwellMs = it * 100L) }
        }
        controls.addView(Switch(context).apply {
            text = "Website gaze clicks"
            setTextColor(AppColors.text)
            textSize = 14f
            minHeight = context.dp(48)
            isChecked = current().websiteGaze
            setOnCheckedChangeListener { _, checked -> update(current().copy(websiteGaze = checked)) }
        })
        controls.addView(context.label("Opens the page view in Flat Mono with centered eyes.", 13f, AppColors.muted))
        add(controls, 16)
        add(context.action("Restore VR defaults") {
            AlertDialog.Builder(context).setTitle("Restore VR defaults?")
                .setMessage("This resets lens alignment, picture modes, and head controls.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Restore") { _, _ -> restore() }.show()
        }, 16)
        if (scrollY > 0) scroll.post { scroll.scrollTo(0, scrollY) }
        return scroll
    }

    private fun changeProfile(change: VrProfile.() -> VrProfile) {
        val settings = current()
        update(settings.copy(profile = change(settings.profile)))
    }

    private fun section(title: String, detail: String? = null) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(context.dp(16), context.dp(16), context.dp(16), context.dp(12))
        background = context.panel(AppColors.surface, 18, AppColors.stroke)
        addView(context.label(title, 20f, bold = true))
        detail?.let {
            addView(context.label(it, 14f, AppColors.muted).apply {
                setPadding(0, context.dp(8), 0, context.dp(12))
                setLineSpacing(context.dp(3).toFloat(), 1f)
            })
        }
    }

    private fun choice(parent: LinearLayout, name: String, options: Array<String>, selected: () -> Int, set: (Int) -> Unit) {
        fun label() = "$name  ·  ${options[selected()]}"
        val button = context.action(label(), AppColors.raised) {}
        button.setOnClickListener {
            AlertDialog.Builder(context).setTitle(name).setSingleChoiceItems(options, selected()) { dialog, index ->
                set(index)
                button.text = label()
                dialog.dismiss()
            }.setNegativeButton("Cancel", null).show()
        }
        parent.addView(button, LinearLayout.LayoutParams(-1, context.dp(48)).apply { topMargin = context.dp(10) })
    }

    private fun slider(
        parent: LinearLayout, name: String, min: Int, max: Int, current: Int,
        suffix: String, displayMultiplier: Int = 1, change: (Int) -> Unit
    ) {
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(context.label(name, 14f), LinearLayout.LayoutParams(0, -2, 1f))
        val value: TextView = context.label("${current * displayMultiplier}$suffix", 14f, AppColors.accent, true)
        row.addView(value)
        parent.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(13) })
        parent.addView(SeekBar(context).apply {
            this.max = max - min
            progress = current - min
            contentDescription = name
            progressTintList = ColorStateList.valueOf(AppColors.accent)
            thumbTintList = ColorStateList.valueOf(AppColors.accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val next = progress + min
                    value.text = "${next * displayMultiplier}$suffix"
                    change(next)
                }
            })
        }, LinearLayout.LayoutParams(-1, context.dp(48)))
    }
}

internal fun makeAlignmentGrid(): Bitmap {
    val bitmap = Bitmap.createBitmap(960, 720, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    canvas.drawColor(AppColors.background)
    paint.color = AppColors.stroke
    paint.strokeWidth = 2f
    for (x in 80..880 step 80) canvas.drawLine(x.toFloat(), 40f, x.toFloat(), 680f, paint)
    for (y in 40..680 step 80) canvas.drawLine(80f, y.toFloat(), 880f, y.toFloat(), paint)
    paint.color = AppColors.accent
    paint.strokeWidth = 4f
    canvas.drawLine(80f, 360f, 880f, 360f, paint)
    canvas.drawLine(480f, 40f, 480f, 680f, paint)
    paint.style = Paint.Style.STROKE
    canvas.drawCircle(480f, 360f, 90f, paint)
    canvas.drawRect(80f, 40f, 880f, 680f, paint)
    paint.style = Paint.Style.FILL
    paint.textAlign = Paint.Align.CENTER
    paint.textSize = 30f
    canvas.drawText("ALIGNMENT", 480f, 34f, paint)
    return bitmap
}
