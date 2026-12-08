package com.jira.vrplayer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import android.view.MotionEvent
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

internal class GazeOverlay(
    context: Context,
    private val pose: () -> Pose,
    projection: Projection,
    profile: VrProfile,
    private val alignment: (Int) -> EyeAlignment,
    private val command: (GazeAction) -> Unit,
    private val browserClick: (Float, Float) -> Unit,
    private val menuEvent: (String) -> Unit,
    private val hasPlayback: Boolean,
    browserPlayback: Boolean,
    calibration: Boolean,
    private val panelCommand: (HeadsetButton) -> Unit,
    private val settingValue: (HeadsetField) -> String,
    private val uv: (Pose) -> Pair<Float, Float>?
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val bounds = RectF()
    private val icon = Path()
    private val menu = GazeMenuState(
        projection != Projection.FLAT, profile.dwellMs, profile.tiltDegrees,
        if (browserPlayback) GazeControls.web else if (hasPlayback) GazeControls.playback else GazeControls.viewing
    )
    private val panelCanvas = HeadsetPanelCanvas()
    private val panelDwell = HeadsetDwell()
    private var panel: HeadsetLayout? = null
    private var searchText = ""
    private var searchHint = ""
    private var playbackTime = 0.0
    private var playbackDuration = 0.0
    private var stableUv: Pair<Float, Float>? = null
    private var stableSince = 0L
    private var clicked = false
    private var browserNeedsMotion = true
    private var blockedUntil = 0L
    private var dockVisible = false
    private var dockActivity = 0L
    private var dockGestureAt = 0L
    private var dockGestureArmed = true
    private var mousePoint: Pair<Float, Float>? = null
    private val windowPosition = IntArray(2)
    private var mouseMode = false
    private var pointerVisibleUntil = 0L
    var gazeEnabled = false
    var videoRegionUnavailable = false
    private var message = when {
        calibration -> "Alignment grid   •   Back to adjust"
        projection == Projection.FLAT -> "Tilt up or down for controls"
        else -> "Tilt, return to center, then tilt again"
    }
    private var messageUntil = SystemClock.uptimeMillis() + 5000L

    fun reset() {
        val now = SystemClock.uptimeMillis()
        menu.reset(now)
        panelDwell.reset(null, now)
        clearBrowserDwell()
        browserNeedsMotion = true
    }

    fun blockInputFor(durationMs: Long) {
        reset()
        blockedUntil = SystemClock.uptimeMillis() + durationMs
    }

    fun updateProfile(profile: VrProfile) {
        menu.dwellMs = profile.dwellMs
        menu.tiltDegrees = profile.tiltDegrees
    }

    fun present(next: HeadsetLayout?, query: String = "", hint: String = "") {
        searchText = query
        searchHint = hint
        if (next == panel) return
        val now = SystemClock.uptimeMillis()
        val previous = panel
        panel = next
        panelDwell.reset(next?.buttons?.firstOrNull { it.hit(pose()) }, now)
        menu.reset(now)
        clearBrowserDwell()
        browserNeedsMotion = true
        messageUntil = 0
        if (next?.page == HeadsetPage.BROWSER && previous?.page != HeadsetPage.BROWSER) {
            dockVisible = false
            dockGestureArmed = false
        }
    }

    fun moveMouse(event: MotionEvent) {
        if (width == 0 || height == 0) return
        getLocationInWindow(windowPosition)
        val x = event.x - windowPosition[0]
        val y = event.y - windowPosition[1]
        mousePoint = (x / width - .5f) to (y / height - .5f)
        val now = SystemClock.uptimeMillis()
        pointerVisibleUntil = now + 5000L
        if (!mouseMode) {
            mouseMode = true
            panelDwell.reset(null, now)
            rearmBrowserPage()
            showMessage("Mouse active · Middle-click to switch to gaze")
        }
    }

    fun returnToGaze(): Boolean {
        if (!mouseMode) return false
        mouseMode = false
        mousePoint = null
        val now = SystemClock.uptimeMillis()
        menu.reset(now)
        panelDwell.reset(panel?.buttons?.firstOrNull { it.hit(pose()) }, now)
        dockGestureArmed = false
        dockGestureAt = 0L
        rearmBrowserPage()
        blockedUntil = now + 700L
        showMessage("Gaze active")
        return true
    }

    fun toggleControls() {
        val now = SystemClock.uptimeMillis()
        if (panel?.page == HeadsetPage.BROWSER) {
            setDockVisible(!dockVisible, now)
        } else if (panel == null) {
            if (menu.anchor == null) menu.openForPointer(pose(), now) else menu.reset(now)
        }
    }

    fun clickMouse() {
        val now = SystemClock.uptimeMillis()
        if (now < blockedUntil) return
        val current = panel
        val pointer = mousePose(pose()) ?: return
        if (current != null && (current.page != HeadsetPage.BROWSER || dockVisible)) {
            current.buttons.firstOrNull { it.hit(pointer) }?.let { panelEvent(it, current); return }
            if (current.covers(pointer)) return
        }
        if (current?.page == HeadsetPage.BROWSER) {
            uv(pointer)?.let { browserClick(it.first, it.second); return }
            setDockVisible(true, now)
        } else if (current == null) {
            val anchor = menu.anchor
            if (anchor == null) {
                menu.openForPointer(pose(), now)
            } else {
                val x = GazeMenuState.angleDelta(pointer.yaw, anchor.yaw)
                val y = pointer.pitch - anchor.pitch
                menu.controls.firstOrNull { it.contains(x, y) }?.let {
                    menu.reset(now)
                    command(it.action)
                }
            }
        }
    }

    private fun mousePose(head: Pose): Pose? {
        val (x, y) = mousePoint ?: return null
        val unit = min(width/2f, height.toFloat()) / BrowserPlane.CONTROL_SPAN
        if (unit <= 0f) return null
        val browser = panel?.page == HeadsetPage.BROWSER
        return Pose(x*width/2f/unit + if (browser) 0f else head.yaw,
            -y*height/unit + if (browser) 0f else head.pitch)
    }

    private fun setDockVisible(visible: Boolean, now: Long) {
        dockVisible = visible
        dockActivity = now
        dockGestureArmed = false
        dockGestureAt = 0
        panelDwell.reset(panel?.buttons?.firstOrNull { it.hit(pose()) }, now)
        rearmBrowserPage()
    }

    private fun updateDock(head: Pose, layout: HeadsetLayout, now: Long) {
        if (dockVisible) {
            if (layout.covers(head)) dockActivity = now
            if (now - dockActivity > 3200L) setDockVisible(false, now)
            return
        }
        val moved = abs(head.pitch) > 18f || abs(head.yaw) > 23f
        if (!moved) {
            dockGestureArmed = true
            dockGestureAt = 0
        } else if (dockGestureArmed) {
            if (dockGestureAt == 0L) dockGestureAt = now
            if (now - dockGestureAt >= 420L) setDockVisible(true, now)
        }
    }

    fun rearmBrowserPage() {
        browserNeedsMotion = true
        clearBrowserDwell()
    }

    fun showMessage(text: String) {
        message = text
        messageUntil = SystemClock.uptimeMillis() + 2200L
    }

    fun setPlayback(time: Double, duration: Double) {
        playbackDuration = duration.takeIf { it.isFinite() && it > 0 } ?: 0.0
        playbackTime = if (playbackDuration > 0 && time.isFinite()) time.coerceIn(0.0, playbackDuration) else 0.0
    }

    private fun clearBrowserDwell() {
        stableUv = null
        clicked = false
        stableSince = 0L
    }

    private fun update(pose: Pose, now: Long) {
        if (now < blockedUntil) return
        val currentPanel = panel
        val usingMouse = mouseMode
        if (currentPanel != null) {
            if (currentPanel.page == HeadsetPage.BROWSER) updateDock(
                if (usingMouse && dockVisible) mousePose(pose) ?: pose else pose, currentPanel, now
            )
            if (usingMouse) return
            val target = currentPanel.buttons.firstOrNull { it.hit(pose) }
            val hold = if (currentPanel.page == HeadsetPage.BROWSER) maxOf(1200, menu.dwellMs) else menu.dwellMs
            panelDwell.update(target.takeUnless { currentPanel.page == HeadsetPage.BROWSER && !dockVisible }, now, hold)?.let { selected ->
                panelEvent(selected, currentPanel)
            }
            if (currentPanel.page == HeadsetPage.BROWSER && (!dockVisible || !currentPanel.covers(pose)) &&
                abs(pose.pitch) < 18f && abs(pose.yaw) < 23f) {
                updateBrowserGaze(pose, now)
            } else {
                rearmBrowserPage()
            }
            return
        }
        if (usingMouse) return
        val wasOpen = menu.anchor != null
        val selected = menu.update(pose, now)
        if (selected != null) {
            clearBrowserDwell()
            post { command(selected) }
            return
        }
        val anchor = menu.anchor
        if (wasOpen && anchor == null) {
            menuEvent(if (menu.dismissedAtNeutral) "menu dismissed at neutral" else "menu dismissed")
        }
        if (!wasOpen && anchor != null) {
            menuEvent("menu opened at yaw ${anchor.yaw.toInt()}, pitch ${anchor.pitch.toInt()}")
        }
        if (wasOpen || anchor != null) {
            clearBrowserDwell()
            return
        }
        updateBrowserGaze(pose, now)
    }

    private fun panelEvent(selected: HeadsetButton, layout: HeadsetLayout) {
        post { if (panel == layout) panelCommand(selected) }
    }

    private fun updateBrowserGaze(pose: Pose, now: Long) {
        if (!gazeEnabled || now <= menu.cooldownUntilMs) {
            clearBrowserDwell()
            return
        }
        val next = uv(pose)
        if (next == null) {
            clearBrowserDwell()
            return
        }
        val previous = stableUv
        if (previous == null) {
            stableUv = next
            stableSince = now
            clicked = false
        } else if (hypot(next.first - previous.first, next.second - previous.second) > .012f) {
            stableUv = next
            stableSince = now
            clicked = false
            browserNeedsMotion = false
        } else if (!browserNeedsMotion && !clicked && now - stableSince >= 2100L) {
            clicked = true
            post { browserClick(next.first, next.second) }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = SystemClock.uptimeMillis()
        val p = pose()
        update(p, now)
        val half = width / 2f
        val unit = min(half, height.toFloat()) / BrowserPlane.CONTROL_SPAN
        for (eye in 0..1) {
            val offset = alignment(eye)
            val viewportCenter = (eye + .5f) * half
            val eyeAspect = half / height.coerceAtLeast(1).toFloat()
            val panelShift = if (panel != null) BrowserPlane.convergence(eye, eyeAspect, 1.8f)*half else 0f
            val usingBrowser = panel?.page == HeadsetPage.BROWSER
            val pageShift = if (usingBrowser) BrowserPlane.convergence(eye, eyeAspect)*half else 0f
            val cx = viewportCenter + offset.x * half
            val cy = (.5f + offset.y) * height
            canvas.save()
            canvas.clipRect(eye * half, 0f, (eye + 1) * half, height.toFloat())
            val anchor = menu.anchor
            val currentPanel = panel
            if (currentPanel != null && (!usingBrowser || dockVisible)) {
                val hold = if (usingBrowser) maxOf(1200, menu.dwellMs) else menu.dwellMs
                panelCanvas.draw(canvas, currentPanel,
                    cx + panelShift - if (usingBrowser) 0f else p.yaw*unit,
                    cy + if (usingBrowser) 0f else p.pitch*unit, unit,
                    panelDwell.target, panelDwell.progress(now, hold), searchText, searchHint, settingValue)
            } else if (anchor != null) {
                val x = cx - GazeMenuState.angleDelta(p.yaw, anchor.yaw) * unit
                val y = cy + (p.pitch - anchor.pitch) * unit
                drawMenu(canvas, x, y, unit, now)
            }
            val pointing = if (mouseMode && now < pointerVisibleUntil) mousePose(p) else null
            val aim = pointing ?: p
            val shift = if (usingBrowser && (!dockVisible || currentPanel?.covers(aim) != true)) pageShift else panelShift
            val showCursor = pointing != null || !mouseMode && (anchor != null ||
                currentPanel != null && (!usingBrowser || dockVisible && currentPanel.covers(aim)) ||
                gazeEnabled && !browserNeedsMotion && stableUv != null && !clicked)
            if (showCursor) {
                val dx = if (usingBrowser) aim.yaw else if (pointing != null) aim.yaw-p.yaw else 0f
                val dy = if (usingBrowser) aim.pitch else if (pointing != null) aim.pitch-p.pitch else 0f
                val pointerX = cx + shift + dx*unit
                val pointerY = cy - dy*unit
                if (pointing != null) drawMousePointer(canvas, pointerX, pointerY, unit)
                else drawReticle(canvas, pointerX, pointerY, unit, anchor != null, now)
            }
            if (now < messageUntil) {
                val messageY = if (currentPanel == null) height - 17f else 24f*unit/2f
                drawStatus(canvas, message, viewportCenter, messageY, unit)
            }
            if (videoRegionUnavailable) {
                drawStatus(canvas, "Try video fullscreen or Flat Mono", viewportCenter, height - 54f, unit)
            }
            canvas.restore()
        }
        if (isAttachedToWindow) postInvalidateDelayed(33)
    }

    private fun drawMenu(canvas: Canvas, x: Float, y: Float, unit: Float, now: Long) {
        val halfWidth = if (hasPlayback) 24.2f else 20.5f
        val halfHeight = if (hasPlayback) 13.7f else 6.6f
        bounds.set(x - halfWidth*unit, y - halfHeight*unit, x + halfWidth*unit, y + halfHeight*unit)
        paint.style = Paint.Style.FILL
        paint.color = 0xF3151720.toInt()
        canvas.drawRoundRect(bounds, 2.5f*unit, 2.5f*unit, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = .1f*unit
        paint.color = 0xFF43465E.toInt()
        canvas.drawRoundRect(bounds, 2.5f*unit, 2.5f*unit, paint)

        if (hasPlayback && playbackDuration > 0) {
            val start = x - 21.5f*unit
            val end = x + 21.5f*unit
            val track = y + 1.15f*unit
            paint.strokeWidth = .19f*unit
            paint.color = 0xFF575B71.toInt()
            canvas.drawLine(start, track, end, track, paint)
            paint.color = AppColors.accent
            canvas.drawLine(start, track,
                start + (end-start)*(playbackTime/playbackDuration).toFloat(), track, paint)
        }

        menu.controls.forEach { control ->
            val px = x + control.x * unit
            val py = y - control.y * unit
            val w = control.halfWidth * unit
            val h = control.halfHeight * unit
            bounds.set(px - w, py - h, px + w, py + h)
            val focused = menu.selectionArmed && menu.candidate == control.action
            val primary = control.action == GazeAction.PLAY_PAUSE
            paint.style = Paint.Style.FILL
            paint.color = when {
                focused -> AppColors.accent
                primary -> 0xFF423B6E.toInt()
                else -> 0xFF242634.toInt()
            }
            canvas.drawRoundRect(bounds, 1.45f*unit, 1.45f*unit, paint)
            val foreground = if (focused) AppColors.onAccent else AppColors.text
            val transport = control.action == GazeAction.BACK || primary || control.action == GazeAction.FORWARD
            if (transport) {
                drawIcon(canvas, control.action, px, py - 1.45f*unit, 3.05f*unit, foreground)
                drawText(canvas, control.action.label, px, py + 3.35f*unit, 2.4f*unit, foreground)
            } else {
                drawIcon(canvas, control.action, px, py - 1.1f*unit, 2.25f*unit, foreground)
                drawText(canvas, control.action.label, px, py + 2.7f*unit, 1.8f*unit, foreground)
            }
            if (focused) {
                paint.style = Paint.Style.FILL
                val left = px - w + .9f*unit
                val right = px + w - .9f*unit
                val bottom = py + h - .72f*unit
                paint.color = 0x4D191437
                canvas.drawRoundRect(left, bottom - .2f*unit, right, bottom, unit, unit, paint)
                paint.color = AppColors.onAccent
                canvas.drawRoundRect(left, bottom - .2f*unit,
                    left + (right - left)*menu.progress(now), bottom, unit, unit, paint)
            }
        }
    }

    private fun drawIcon(canvas: Canvas, action: GazeAction, x: Float, y: Float, size: Float, color: Int) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(size, size)
        paint.color = color
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = .08f
        when (action) {
            GazeAction.BACK, GazeAction.FORWARD -> {
                if (action == GazeAction.BACK) canvas.scale(-1f, 1f)
                canvas.drawArc(-.36f, -.29f, .36f, .43f, -63f, -287f, false, paint)
                canvas.drawLine(.16f, -.26f, .38f, -.25f, paint)
                canvas.drawLine(.38f, -.25f, .36f, -.46f, paint)
            }
            GazeAction.PLAY_PAUSE -> {
                paint.style = Paint.Style.FILL
                icon.rewind()
                icon.moveTo(-.44f, -.36f)
                icon.lineTo(-.44f, .36f)
                icon.lineTo(.04f, 0f)
                icon.close()
                canvas.drawPath(icon, paint)
                canvas.drawRoundRect(.14f, -.32f, .24f, .32f, .025f, .025f, paint)
                canvas.drawRoundRect(.35f, -.32f, .45f, .32f, .025f, .025f, paint)
            }
            GazeAction.RECENTER -> {
                canvas.drawCircle(0f, 0f, .28f, paint)
                canvas.drawLine(-.43f, 0f, -.23f, 0f, paint)
                canvas.drawLine(.23f, 0f, .43f, 0f, paint)
                canvas.drawLine(0f, -.43f, 0f, -.23f, paint)
                canvas.drawLine(0f, .23f, 0f, .43f, paint)
            }
            GazeAction.EXIT -> {
                icon.rewind()
                icon.moveTo(.03f, -.36f)
                icon.lineTo(-.37f, -.36f)
                icon.lineTo(-.37f, .36f)
                icon.lineTo(.03f, .36f)
                canvas.drawPath(icon, paint)
                canvas.drawLine(-.10f, 0f, .42f, 0f, paint)
                canvas.drawLine(.42f, 0f, .21f, -.20f, paint)
                canvas.drawLine(.42f, 0f, .21f, .20f, paint)
            }
            GazeAction.BROWSER -> {
                canvas.drawCircle(0f, 0f, .41f, paint)
                canvas.drawOval(-.18f, -.41f, .18f, .41f, paint)
                canvas.drawLine(-.40f, 0f, .40f, 0f, paint)
            }
            GazeAction.SETTINGS -> {
                canvas.drawLine(-.42f, -.25f, .42f, -.25f, paint)
                canvas.drawLine(-.42f, .25f, .42f, .25f, paint)
                canvas.drawCircle(-.14f, -.25f, .10f, paint)
                canvas.drawCircle(.15f, .25f, .10f, paint)
            }
            GazeAction.COLLECTION -> {
                for (row in -1..1) {
                    val yLine = row * .24f
                    canvas.drawLine(-.35f, yLine, .35f, yLine, paint)
                }
            }
        }
        canvas.restore()
    }

    private fun drawMousePointer(canvas: Canvas, x: Float, y: Float, unit: Float) {
        icon.rewind()
        icon.moveTo(x, y)
        icon.lineTo(x + .7f*unit, y + 2.2f*unit)
        icon.lineTo(x + 1.05f*unit, y + 1.25f*unit)
        icon.lineTo(x + 2f*unit, y + 1.15f*unit)
        icon.close()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = .23f*unit
        paint.color = AppColors.onAccent
        canvas.drawPath(icon, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawPath(icon, paint)
    }

    private fun drawReticle(canvas: Canvas, x: Float, y: Float, unit: Float, menuOpen: Boolean, now: Long) {
        val radius = .51f * unit
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = .23f*unit
        paint.color = 0xE5242634.toInt()
        canvas.drawCircle(x, y, radius, paint)
        paint.strokeWidth = .105f*unit
        paint.color = Color.WHITE
        canvas.drawCircle(x, y, radius, paint)
        if (!menuOpen && gazeEnabled && !browserNeedsMotion && stableUv != null && !clicked) {
            val width = radius * 2f
            paint.color = AppColors.accent
            canvas.drawArc(x - width, y - width, x + width, y + width, -90f,
                360f*((now - stableSince)/2100f).coerceIn(0f, 1f), false, paint)
        }
    }

    private fun drawStatus(canvas: Canvas, text: String, x: Float, y: Float, unit: Float) {
        drawText(canvas, text, x, y, 2.05f*unit, AppColors.text)
    }

    private fun drawText(canvas: Canvas, text: String, x: Float, baseline: Float, size: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = size
        paint.color = color
        canvas.drawText(text, x, baseline, paint)
    }
}
