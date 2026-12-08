package com.jira.vrplayer

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface

internal class HeadsetPanelCanvas {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val rect = RectF()

    fun draw(
        canvas: Canvas, layout: HeadsetLayout, x: Float, y: Float, unit: Float,
        target: HeadsetButton?, progress: Float, query: String, searchHint: String,
        value: (HeadsetField) -> String
    ) {
        fun px(degrees: Float) = x + degrees*unit
        fun py(degrees: Float) = y - degrees*unit
        val left = px(layout.centerX - layout.width/2)
        val right = px(layout.centerX + layout.width/2)
        val top = py(layout.centerY + layout.height/2)
        val bottom = py(layout.centerY - layout.height/2)
        rect.set(left, top, right, bottom)
        round(canvas, 0xED141B2B.toInt(), 2.1f*unit)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = .11f*unit
        paint.color = 0xFF58647E.toInt()
        canvas.drawRoundRect(rect, 2.1f*unit, 2.1f*unit, paint)
        label(canvas, layout.title, left + 2f*unit, top + 2.65f*unit, 1.6f*unit, AppColors.accent, Paint.Align.LEFT)
        if (layout.page == HeadsetPage.KEYBOARD) {
            rect.set(left + 2f*unit, py(12f), right - 2f*unit, py(7.3f))
            round(canvas, 0xFF29354B.toInt(), 1.35f*unit)
            label(canvas, query.takeLast(35).ifEmpty { searchHint }, rect.left + 1.25f*unit, py(9f),
                2.2f*unit, if (query.isEmpty()) AppColors.muted else AppColors.text, Paint.Align.LEFT)
        }
        for (row in layout.readouts) {
            val field = row.key
            if (field == null) {
                val font = 1.65f*unit
                paint.textSize = font
                val available = if (layout.page == HeadsetPage.PLAYBACK_HELP) 47f else 27f
                val split = paint.breakText(row.text, true, available*unit, null)
                label(canvas, row.text.take(split), px(row.x), py(row.y), font, AppColors.text, Paint.Align.LEFT)
                if (split < row.text.length) {
                    val tail = row.text.drop(split).trimStart()
                    val length = paint.breakText(tail, true, (available-1f)*unit, null)
                    label(canvas, tail.take(length) + if (length < tail.length) "…" else "",
                        px(row.x), py(row.y-2.4f), font, AppColors.muted, Paint.Align.LEFT)
                }
                continue
            }
            label(canvas, row.text, px(row.x), py(row.y + .6f), 1.65f*unit, AppColors.text, Paint.Align.LEFT)
            label(canvas, value(field), px(row.x), py(row.y - 2.05f), 1.95f*unit, AppColors.accent, Paint.Align.LEFT)
        }
        for (button in layout.buttons) {
            val cx = px(button.x)
            val cy = py(button.y)
            val hw = button.width*unit/2
            val hh = button.height*unit/2
            rect.set(cx-hw, cy-hh, cx+hw, cy+hh)
            val focused = button == target
            val color = when {
                focused -> AppColors.accent
                button.primary -> 0xFF4B4475.toInt()
                else -> 0xFF253148.toInt()
            }
            round(canvas, color, unit)
            val text = if (button.event == HeadsetEvent.KEYSET) searchHint.substringAfter(" · ") else button.text
            val font = if (button.event == HeadsetEvent.ADJUST) 3.2f else if (button.width < 6f) 2.1f else 1.95f
            paint.textSize = font*unit
            val length = paint.breakText(text, true, (button.width-1.5f)*unit, null)
            val caption = if (length < text.length) text.take((length-1).coerceAtLeast(0))+"…" else text
            label(canvas, caption, cx, cy + .65f*unit, font*unit,
                if (focused) AppColors.onAccent else AppColors.text, Paint.Align.CENTER)
            if (focused && progress > 0f) {
                val x0 = cx - hw + .48f*unit
                val x1 = cx + hw - .48f*unit
                val y0 = cy + hh - .58f*unit
                rect.set(x0, y0, x0 + (x1-x0)*progress, y0 + .18f*unit)
                round(canvas, AppColors.onAccent, unit)
            }
        }
    }

    private fun round(canvas: Canvas, color: Int, radius: Float) {
        paint.color = color
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    private fun label(canvas: Canvas, text: String, x: Float, y: Float, size: Float, color: Int, align: Paint.Align) {
        paint.color = color
        paint.style = Paint.Style.FILL
        paint.textSize = size
        paint.textAlign = align
        canvas.drawText(text, x, y, paint)
    }
}
