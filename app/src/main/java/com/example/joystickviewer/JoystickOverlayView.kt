package com.example.joystickviewer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import kotlin.math.min

/**
 * Pure display. Draws:
 *  - a ring at (centerX, centerY) with the calibrated radius
 *  - a dot at the current touch position, clamped visually to the ring
 *  - the ring thickens/changes color once the touch magnitude passes the
 *    "highlight" threshold (full-tilt), mirroring the existing Joystick
 *    Boost preview widget's full-tilt ring cue.
 *
 * This view never consumes touches (the hosting WindowManager layout uses
 * FLAG_NOT_TOUCHABLE), so it can sit on top of eFootball without affecting
 * play.
 */
class JoystickOverlayView(context: Context) : View(context) {

    var centerX: Float = 0f
    var centerY: Float = 0f
    var radius: Float = 143f
    var highlightPct: Int = 95

    // Current touch, in the same screen-pixel space as centerX/centerY.
    // null when the finger is up / no touch yet.
    var touchX: Float? = null
    var touchY: Float? = null
    var isDown: Boolean = false

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        color = Color.argb(200, 255, 255, 255)
    }
    private val ringHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 9f
        color = Color.argb(230, 255, 165, 0) // orange, same cue as Joystick Boost
    }
    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(120, 255, 255, 255)
    }
    private val touchDotPaintUp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(200, 0, 200, 255)
    }
    private val touchDotPaintDown = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(230, 0, 255, 90)
    }

    fun update(x: Float?, y: Float?, down: Boolean) {
        touchX = x
        touchY = y
        isDown = down
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (radius <= 0f) return

        val dx = (touchX ?: centerX) - centerX
        val dy = (touchY ?: centerY) - centerY
        val dist = Math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val isFullTilt = isDown && dist >= radius * (highlightPct / 100f)

        canvas.drawCircle(centerX, centerY, radius, if (isFullTilt) ringHighlightPaint else ringPaint)
        canvas.drawCircle(centerX, centerY, 6f, centerDotPaint)

        if (touchX != null && touchY != null) {
            // Clamp the drawn dot to the ring so it's always visible even if
            // the real touch (or a miscalibrated center) is far outside it.
            val clampedDist = min(dist, radius)
            val angle = Math.atan2(dy.toDouble(), dx.toDouble())
            val drawX = centerX + (clampedDist * Math.cos(angle)).toFloat()
            val drawY = centerY + (clampedDist * Math.sin(angle)).toFloat()
            canvas.drawCircle(drawX, drawY, 16f, if (isDown) touchDotPaintDown else touchDotPaintUp)
        }
    }
}
