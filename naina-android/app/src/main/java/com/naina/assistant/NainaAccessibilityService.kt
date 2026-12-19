package com.naina.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.util.Base64
import android.view.Display
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Lets Naina read the screen and tap / type / scroll for the user.
 * It only works after the user switches it on in Settings > Accessibility.
 */
class NainaAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: NainaAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        NainaLog.add("Accessibility जुड़ गई")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    // ---------------------------------------------------------------- seeing

    private val shotExecutor = Executors.newSingleThreadExecutor()

    /**
     * What is on the screen right now as a small JPEG (base64), or null when Android refuses
     * (older than Android 11, protected screens such as banking apps, or too many requests).
     * Never call from the main thread.
     */
    fun screenshotBase64(): String? {
        if (Build.VERSION.SDK_INT < 30) return null
        val latch = CountDownLatch(1)
        var out: String? = null
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, shotExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    try {
                        val hw = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                        if (hw != null) {
                            val soft = hw.copy(Bitmap.Config.ARGB_8888, false)
                            hw.recycle()
                            val scale = 900f / maxOf(soft.width, soft.height)
                            val small = if (scale < 1f) {
                                Bitmap.createScaledBitmap(soft, (soft.width * scale).toInt(), (soft.height * scale).toInt(), true)
                            } else soft
                            val bos = ByteArrayOutputStream()
                            small.compress(Bitmap.CompressFormat.JPEG, 65, bos)
                            out = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
                        }
                        result.hardwareBuffer.close()
                    } catch (_: Exception) {
                    }
                    latch.countDown()
                }

                override fun onFailure(errorCode: Int) {
                    latch.countDown()
                }
            })
            latch.await(5, TimeUnit.SECONDS)
        } catch (_: Exception) {
        }
        return out
    }

    // ---------------------------------------------------------------- reading

    fun dumpScreen(): String {
        val root = rootInActiveWindow ?: return "(स्क्रीन पढ़ी नहीं जा सकी)"
        val sb = StringBuilder("app: ${root.packageName}\n")
        var count = 0

        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || count >= 160 || depth > 40) return
            if (n.isVisibleToUser) {
                val label = if (n.isPassword) {
                    "[password field]"
                } else {
                    listOfNotNull(n.text?.toString(), n.contentDescription?.toString())
                        .filter { it.isNotBlank() }
                        .distinct()
                        .joinToString(" | ")
                        .take(80)
                }
                val flags = ArrayList<String>()
                if (n.isClickable) flags.add("clickable")
                if (n.isEditable) flags.add("editable")
                if (n.isScrollable) flags.add("scrollable")
                if (n.isChecked) flags.add("checked")
                if (n.isFocused) flags.add("focused")
                if (label.isNotBlank() || flags.isNotEmpty()) {
                    val r = Rect()
                    n.getBoundsInScreen(r)
                    sb.append('"').append(label).append('"')
                    if (flags.isNotEmpty()) sb.append(" (").append(flags.joinToString(",")).append(')')
                    sb.append(" @").append(r.centerX()).append(',').append(r.centerY()).append('\n')
                    count++
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }

        walk(root, 0)
        if (count == 0) sb.append("(कोई दिखने वाला टेक्स्ट नहीं मिला)\n")
        return sb.toString()
    }

    // ---------------------------------------------------------------- acting

    fun global(action: Int): String = if (performGlobalAction(action)) "ok" else "failed"

    fun clickText(text: String, index: Int = 0): String {
        val root = rootInActiveWindow ?: return "no screen"
        val nodes = root.findAccessibilityNodeInfosByText(text)
        if (nodes.isNullOrEmpty()) return "not found: $text"
        val node = nodes.filter { it.isVisibleToUser }.getOrNull(index) ?: return "not found: $text"

        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 8) {
            if (cur.isClickable && cur.isEnabled) {
                return if (cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) "ok clicked" else "click failed"
            }
            cur = cur.parent
            depth++
        }
        val r = Rect()
        node.getBoundsInScreen(r)
        return tap(r.centerX().toFloat(), r.centerY().toFloat())
    }

    fun tap(x: Float, y: Float): String {
        val p = Path()
        p.moveTo(x, y)
        return gesture(p, 60)
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long): String {
        val p = Path()
        p.moveTo(x1, y1)
        p.lineTo(x2, y2)
        return gesture(p, ms.coerceIn(50, 3000))
    }

    private fun gesture(path: Path, ms: Long): String {
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, ms))
            .build()
        val latch = CountDownLatch(1)
        var ok = false
        val accepted = dispatchGesture(g, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                ok = true
                latch.countDown()
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                latch.countDown()
            }
        }, null)
        if (!accepted) return "gesture rejected"
        latch.await(ms + 1500, TimeUnit.MILLISECONDS)
        return if (ok) "ok" else "gesture cancelled"
    }

    fun typeText(text: String): String {
        val root = rootInActiveWindow ?: return "no screen"
        var node = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (node == null || !node.isEditable) node = findEditable(root)
        if (node == null) return "no text field found"
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        return if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) "ok typed" else "type failed"
    }

    fun pressEnter(): String {
        if (Build.VERSION.SDK_INT < 30) return "press_enter needs Android 11+; use click_text on the send/search button"
        val root = rootInActiveWindow ?: return "no screen"
        val node = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return "no focused field"
        return if (node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) "ok" else "failed"
    }

    fun scroll(direction: String): String {
        val forward = direction == "down" || direction == "right"
        val root = rootInActiveWindow
        val sc = if (root != null) findScrollable(root) else null
        if (sc != null) {
            val action = if (forward) {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            if (sc.performAction(action)) return "ok scrolled"
        }
        val m = resources.displayMetrics
        val w = m.widthPixels.toFloat()
        val h = m.heightPixels.toFloat()
        return when (direction) {
            "down" -> swipe(w / 2, h * 0.7f, w / 2, h * 0.3f, 350)
            "up" -> swipe(w / 2, h * 0.3f, w / 2, h * 0.7f, 350)
            "right" -> swipe(w * 0.8f, h / 2, w * 0.2f, h / 2, 350)
            "left" -> swipe(w * 0.2f, h / 2, w * 0.8f, h / 2, 350)
            else -> "bad direction"
        }
    }

    private fun findEditable(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.isEditable && n.isVisibleToUser) return n
        for (i in 0 until n.childCount) {
            val r = findEditable(n.getChild(i))
            if (r != null) return r
        }
        return null
    }

    private fun findScrollable(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.isScrollable && n.isVisibleToUser) return n
        for (i in 0 until n.childCount) {
            val r = findScrollable(n.getChild(i))
            if (r != null) return r
        }
        return null
    }
}
