package com.example.joystickviewer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * A scaled-down preview of the full screen, shown inside MainActivity.
 * Drag anywhere to move the joystick ring's center; radius/highlight are
 * set with the sliders below it. This is the same ring the overlay service
 * will draw full-size over eFootball.
 */
class CalibrationView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    var screenW: Int = 1080
    var screenH: Int = 2400

    // In real screen-pixel coordinates (not preview-scaled).
    var centerX: Float = 200f
    var centerY: Float = 1800f
    var radius: Float = 143f
    var highlightPct: Int = 95

    var onCenterChanged: ((Float, Float) -> Unit)? = null

    private val bgPaint = Paint().apply { color = Color.rgb(24, 24, 28) }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.rgb(70, 70, 78)
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.argb(220, 0, 200, 255)
    }
    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(220, 0, 200, 255)
    }

    private fun scale(): Float = min(width.toFloat() / screenW, height.toFloat() / screenH)
    private fun min(a: Float, b: Float) = if (a < b) a else b

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val s = if (width > 0 && screenW > 0) scale() else 1f
        val previewW = screenW * s
        val previewH = screenH * s
        canvas.drawRect(0f, 0f, previewW, previewH, bgPaint)
        canvas.drawRect(0f, 0f, previewW, previewH, borderPaint)

        val cx = centerX * s
        val cy = centerY * s
        val r = radius * s
        canvas.drawCircle(cx, cy, r, ringPaint)
        canvas.drawCircle(cx, cy, 10f, centerDotPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val s = if (width > 0 && screenW > 0) scale() else 1f
                if (s <= 0f) return true
                val newX = (event.x / s).coerceIn(0f, screenW.toFloat())
                val newY = (event.y / s).coerceIn(0f, screenH.toFloat())
                centerX = newX
                centerY = newY
                onCenterChanged?.invoke(newX, newY)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
