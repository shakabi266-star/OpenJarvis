package com.naina.assistant

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The Naina logo as a floating circle above every app. Drag it anywhere, tap it to talk.
 * It never changes size: when Naina listens the rim glows, when she speaks the pupil wobbles.
 */
class BubbleOverlay(
    private val ctx: Context,
    private val prefs: Prefs,
    private val onTap: () -> Unit
) {
    enum class State { IDLE, LISTENING, SPEAKING }

    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val main = Handler(Looper.getMainLooper())
    private val density = ctx.resources.displayMetrics.density
    private val sizePx = (72 * density).toInt()
    private var view: BubbleView? = null

    /** false when the "draw over other apps" permission is missing. */
    fun show(): Boolean {
        if (view != null) return true
        if (!Settings.canDrawOverlays(ctx)) return false
        return try {
            val dm = ctx.resources.displayMetrics
            val lp = WindowManager.LayoutParams(
                sizePx, sizePx,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            )
            lp.gravity = Gravity.TOP or Gravity.START
            lp.x = if (prefs.bubbleX >= 0) prefs.bubbleX else dm.widthPixels - sizePx - (12 * density).toInt()
            lp.y = if (prefs.bubbleY >= 0) prefs.bubbleY else (dm.heightPixels * 0.62f).toInt()
            val v = BubbleView()
            wm.addView(v, lp)
            view = v
            true
        } catch (e: Exception) {
            NainaLog.add("तैरता लोगो नहीं दिखा: ${e.message}")
            false
        }
    }

    fun hide() {
        val v = view ?: return
        view = null
        try {
            wm.removeView(v)
        } catch (_: Exception) {
        }
    }

    fun setState(s: State) {
        main.post { view?.state = s }
    }

    private inner class BubbleView : View(ctx) {
        var state: State = State.IDLE
            set(value) {
                field = value
                invalidate()
            }

        private val d = density
        private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        private val disc = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
        private val orb = Paint(Paint.ANTI_ALIAS_FLAG)
        private val eyePath = Path()
        private val oval = RectF()

        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var moved = false

        init {
            setLayerType(LAYER_TYPE_SOFTWARE, null) // needed for the soft shadow and glow
            contentDescription = "नैना। दबाइए और बोलिए, या खींचकर कहीं भी रखिए"
        }

        override fun onDraw(c: Canvas) {
            val w = width.toFloat()
            if (w <= 0f) return
            val cx = w / 2f
            val cy = w / 2f
            val r = w / 2f - 7f * d // the circle itself never changes size
            val t = SystemClock.uptimeMillis() / 1000f

            // dark disc with a soft shadow
            disc.shader = RadialGradient(
                cx, cy - r * 0.24f, r,
                intArrayOf(0xFF241A63.toInt(), 0xFF0E0B2B.toInt()), floatArrayOf(0f, 0.72f), Shader.TileMode.CLAMP
            )
            disc.setShadowLayer(5f * d, 0f, 2f * d, 0x66331A99)
            c.drawCircle(cx, cy, r, disc)

            // thin rim; glows while listening
            ring.strokeWidth = 1f * d
            ring.color = 0x33FFFFFF
            c.drawCircle(cx, cy, r - 0.5f * d, ring)
            if (state == State.LISTENING) {
                val p = 0.5f + 0.5f * sin(t * 4f)
                ring.strokeWidth = 2.5f * d
                ring.color = Color.argb((90 + 165 * p).toInt(), 167, 139, 250)
                c.drawCircle(cx, cy, r + 1.2f * d, ring)
            }

            // the eye outline
            val s = 2f * r * 0.92f / 100f
            val ox = cx - r * 0.92f
            val oy = cy - r * 0.92f
            eyePath.reset()
            eyePath.moveTo(ox + 7f * s, oy + 50f * s)
            eyePath.cubicTo(ox + 25f * s, oy + 22f * s, ox + 75f * s, oy + 22f * s, ox + 93f * s, oy + 50f * s)
            eyePath.cubicTo(ox + 75f * s, oy + 78f * s, ox + 25f * s, oy + 78f * s, ox + 7f * s, oy + 50f * s)
            eyePath.close()
            eye.strokeWidth = 3.2f * s
            eye.shader = LinearGradient(
                ox, oy, ox + 2f * r * 0.92f, oy + 2f * r * 0.92f,
                intArrayOf(0xFF22D3EE.toInt(), 0xFF8B5CF6.toInt(), 0xFFF472B6.toInt()), null, Shader.TileMode.CLAMP
            )
            c.drawPath(eyePath, eye)

            // the pupil: still when idle, slow when listening, wobbles when speaking
            val orbR = r * 0.36f
            var dx = 0f
            var dy = 0f
            var sx = 1f + 0.04f * sin(t * 0.9f)
            var sy = 1f + 0.04f * cos(t * 0.7f)
            var angle = 0f
            if (state == State.SPEAKING) {
                dx = sin(t * 2.7f) * orbR * 0.28f
                dy = cos(t * 2.1f) * orbR * 0.28f
                sx = 1f + 0.14f * sin(t * 5.1f)
                sy = 1f + 0.14f * cos(t * 4.3f)
                angle = t * 70f
            }
            glow.color = 0xA0A78BFA.toInt()
            glow.maskFilter = BlurMaskFilter(6f * d, BlurMaskFilter.Blur.NORMAL)
            c.drawCircle(cx + dx, cy + dy, orbR * 1.25f, glow)

            c.save()
            c.translate(cx + dx, cy + dy)
            c.rotate(angle)
            orb.shader = RadialGradient(
                -orbR * 0.3f, -orbR * 0.35f, orbR * 1.4f,
                intArrayOf(Color.WHITE, 0xFFDDD0FF.toInt(), 0xFF9F7AEA.toInt(), 0xFFEC4899.toInt()),
                floatArrayOf(0f, 0.22f, 0.52f, 1f), Shader.TileMode.CLAMP
            )
            oval.set(-orbR * sx, -orbR * sy, orbR * sx, orbR * sy)
            c.drawOval(oval, orb)
            c.restore()

            if (state != State.IDLE) postInvalidateOnAnimation()
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            val lp = layoutParams as? WindowManager.LayoutParams ?: return false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!moved && hypot(dx, dy) > slop) moved = true
                    if (moved) {
                        val dm = ctx.resources.displayMetrics
                        lp.x = (startX + dx).toInt().coerceIn(0, maxOf(0, dm.widthPixels - sizePx))
                        lp.y = (startY + dy).toInt().coerceIn(0, maxOf(0, dm.heightPixels - sizePx))
                        try {
                            wm.updateViewLayout(this, lp)
                        } catch (_: Exception) {
                        }
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        prefs.bubbleX = lp.x
                        prefs.bubbleY = lp.y
                    } else {
                        performClick()
                    }
                    return true
                }
            }
            return super.onTouchEvent(e)
        }

        override fun performClick(): Boolean {
            super.performClick()
            onTap()
            return true
        }
    }
}
