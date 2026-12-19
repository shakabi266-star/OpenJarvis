package com.naina.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.View

/** Naina's logo (dark disc, gradient eye ring, glowing pupil) for the empty chat page. */
class EyeLogoView(ctx: Context) : View(ctx) {
    private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0E0B2B.toInt() }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val pupil = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val cx = w / 2
        val cy = height / 2f
        val r = minOf(w, height.toFloat()) / 2f
        c.drawCircle(cx, cy, r, disc)
        ring.strokeWidth = r * 0.12f
        ring.shader = SweepGradient(cx, cy, intArrayOf(0xFF22D3EE.toInt(), 0xFF8B5CF6.toInt(), 0xFFEC4899.toInt(), 0xFF22D3EE.toInt()), null)
        c.drawCircle(cx, cy, r * 0.82f, ring)
        pupil.shader = RadialGradient(
            cx, cy, r * 0.38f,
            intArrayOf(0xFFFFFFFF.toInt(), 0xFFA78BFA.toInt(), 0x008B5CF6), floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, r * 0.38f, pupil)
    }
}
