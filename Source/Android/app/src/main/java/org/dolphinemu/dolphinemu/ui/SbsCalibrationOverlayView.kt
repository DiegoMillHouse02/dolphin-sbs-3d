// SPDX-License-Identifier: GPL-2.0-or-later

package org.dolphinemu.dolphinemu.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import org.dolphinemu.dolphinemu.features.settings.model.FloatSetting
import kotlin.math.min

/**
 * Draws stereo optical alignment crosshairs and eye-frame guides matching
 * VideoCommon::Presenter::ConvertStereoRectangle so users can fuse both
 * targets effortlessly inside Google Cardboard / AR headsets.
 */
class SbsCalibrationOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(220, 0, 229, 255)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    private val crosshairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(245, 57, 255, 20)
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
    }

    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(140, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 2f
        pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 255, 255, 255)
        textSize = 32f
        textAlign = Paint.Align.CENTER
    }

    init {
        isClickable = false
        isFocusable = false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        val w = width.toFloat()
        val h = height.toFloat()

        val sepFactor = FloatSetting.GFX_STEREO_SBS_SEPARATION.float.coerceIn(30f, 120f) * 0.01f
        val scaleX = FloatSetting.GFX_STEREO_SBS_SCALE_X.float.coerceIn(30f, 150f) * 0.01f
        val scaleY = FloatSetting.GFX_STEREO_SBS_SCALE_Y.float.coerceIn(30f, 150f) * 0.01f
        val offsetX = FloatSetting.GFX_STEREO_SBS_OFFSET_X.float.coerceIn(-25f, 25f) * 0.01f
        val offsetY = FloatSetting.GFX_STEREO_SBS_OFFSET_Y.float.coerceIn(-25f, 25f) * 0.01f

        val halfSep = (w * 0.25f) * sepFactor
        val eyeW = min((w * 0.5f) * scaleX, halfSep * 2f)
        val eyeH = h * scaleY

        val centerX = w * (0.5f + offsetX)
        val centerY = h * (0.5f + offsetY)
        val leftCx = centerX - halfSep
        val rightCx = centerX + halfSep

        // Center split line
        canvas.drawLine(centerX, 0f, centerX, h, dividerPaint)

        drawEyeTarget(canvas, leftCx, centerY, eyeW, eyeH, "E")
        drawEyeTarget(canvas, rightCx, centerY, eyeW, eyeH, "D")
    }

    private fun drawEyeTarget(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        eyeW: Float,
        eyeH: Float,
        label: String
    ) {
        val left = cx - eyeW * 0.5f
        val right = cx + eyeW * 0.5f
        val top = cy - eyeH * 0.5f
        val bottom = cy + eyeH * 0.5f

        // Eye bounding rectangle
        canvas.drawRect(left, top, right, bottom, framePaint)

        // Central crosshair + concentric rings for quick stereo fusion
        val crossRadius = min(eyeW, eyeH) * 0.14f
        canvas.drawLine(cx - crossRadius, cy, cx + crossRadius, cy, crosshairPaint)
        canvas.drawLine(cx, cy - crossRadius, cx, cy + crossRadius, crosshairPaint)
        canvas.drawCircle(cx, cy, crossRadius * 0.45f, crosshairPaint)
        canvas.drawCircle(cx, cy, crossRadius * 0.9f, framePaint)

        canvas.drawText(label, cx, cy - crossRadius - 12f, labelPaint)
    }
}
