package com.naina.assistant

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.Settings
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Executes the actions the AI asks for. Every action reports back a short result string. */
class PhoneController(private val ctx: Context) {

    private val noA11y = "Accessibility चालू नहीं है - Naina ऐप में उसकी अनुमति दें"

    fun screenText(): String =
        NainaAccessibilityService.instance?.dumpScreen() ?: "(Accessibility बंद है, स्क्रीन नहीं दिख रही)"

    fun execute(a: JSONObject): String {
        return try {
            when (val type = a.optString("type")) {
                "open_app" -> openApp(a.optString("name"))
                "open_url" -> launch(Intent(Intent.ACTION_VIEW, Uri.parse(a.optString("url"))))
                "search_web" -> launch(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/search?q=" + Uri.encode(a.optString("query")))
                    )
                )
                "call" -> call(a.optString("to"))
                "dial" -> launch(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", resolveNumber(a.optString("to")), null)))
                "sms" -> sms(a.optString("to"), a.optString("text"))
                "set_alarm" -> launch(
                    Intent(AlarmClock.ACTION_SET_ALARM)
                        .putExtra(AlarmClock.EXTRA_HOUR, a.optInt("hour"))
                        .putExtra(AlarmClock.EXTRA_MINUTES, a.optInt("minute"))
                        .putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("label", "Naina"))
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                )
                "set_timer" -> launch(
                    Intent(AlarmClock.ACTION_SET_TIMER)
                        .putExtra(AlarmClock.EXTRA_LENGTH, a.optInt("seconds"))
                        .putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("label", "Naina"))
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                )
                "flashlight" -> flashlight(a.optBoolean("on", true))
                "volume" -> volume(a.optString("direction"))
                "open_settings" -> openSettings(a.optString("page", "main"))
                "device_info" -> deviceInfo()
                "read_screen" -> screenText()
                "wait" -> {
                    Thread.sleep(a.optLong("ms", 1000).coerceIn(100, 10000))
                    "ok"
                }

                // ---- everything below needs the Accessibility service ----
                "click_text" -> withA11y { it.clickText(a.optString("text"), a.optInt("index", 0)) }
                "tap" -> withA11y { it.tap(a.optDouble("x").toFloat(), a.optDouble("y").toFloat()) }
                "swipe" -> withA11y {
                    it.swipe(
                        a.optDouble("x1").toFloat(), a.optDouble("y1").toFloat(),
                        a.optDouble("x2").toFloat(), a.optDouble("y2").toFloat(),
                        a.optLong("ms", 300)
                    )
                }
                "type" -> withA11y { it.typeText(a.optString("text")) }
                "press_enter" -> withA11y { it.pressEnter() }
                "scroll" -> withA11y { it.scroll(a.optString("direction", "down")) }
                "back" -> withA11y { it.global(AccessibilityService.GLOBAL_ACTION_BACK) }
                "home" -> withA11y { it.global(AccessibilityService.GLOBAL_ACTION_HOME) }
                "recents" -> withA11y { it.global(AccessibilityService.GLOBAL_ACTION_RECENTS) }
                "notifications" -> withA11y { it.global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) }
                "quick_settings" -> withA11y { it.global(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS) }
                "lock_screen" -> withA11y {
                    if (Build.VERSION.SDK_INT >= 28) it.global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
                    else "needs Android 9+"
                }
                "screenshot" -> withA11y {
                    if (Build.VERSION.SDK_INT >= 28) it.global(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
                    else "needs Android 9+"
                }
                else -> "unknown action: $type"
            }
        } catch (e: SecurityException) {
            "अनुमति नहीं मिली: ${e.message}"
        } catch (e: Exception) {
            "error: ${e.message}"
        }
    }

    private inline fun withA11y(block: (NainaAccessibilityService) -> String): String {
        val s = NainaAccessibilityService.instance ?: return noA11y
        return block(s)
    }

    private fun has(permission: String): Boolean =
        ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED

    private fun launch(i: Intent): String {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Starting from the accessibility service context is the most reliable way to
        // open another app while Naina itself is in the background.
        val c: Context = NainaAccessibilityService.instance ?: ctx
        c.startActivity(i)
        return "ok"
    }

    private fun openApp(name: String): String {
        val pm = ctx.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(main, 0)
        // "Gallery|Photos" means: try each alternative name in turn
        val options = name.split('|').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (options.isEmpty()) return "no app name"
        var best: android.content.pm.ResolveInfo? = null
        for (q in options) {
            best = apps.firstOrNull { it.loadLabel(pm).toString().lowercase() == q }
                ?: apps.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(q) }
            if (best != null) break
        }
        if (best == null) return "app not found: $name"
        val i = pm.getLaunchIntentForPackage(best.activityInfo.packageName) ?: return "cannot launch $name"
        launch(i)
        return "ok opened ${best.loadLabel(pm)}"
    }

    private fun resolveNumber(to: String): String {
        if (Regex("^[+0-9 ()-]{5,}$").matches(to.trim())) {
            return to.filter { it.isDigit() || it == '+' }
        }
        if (!has(Manifest.permission.READ_CONTACTS)) {
            throw SecurityException("READ_CONTACTS अनुमति नहीं है")
        }
        ctx.contentResolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.NUMBER),
            "${Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%${to.trim()}%"),
            null
        )?.use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        throw IllegalArgumentException("contact not found: $to")
    }

    private fun call(to: String): String {
        if (!has(Manifest.permission.CALL_PHONE)) return "CALL_PHONE अनुमति नहीं है - Naina ऐप में दें"
        val number = resolveNumber(to)
        return launch(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null)))
    }

    @Suppress("DEPRECATION")
    private fun sms(to: String, text: String): String {
        if (!has(Manifest.permission.SEND_SMS)) return "SEND_SMS अनुमति नहीं है - Naina ऐप में दें"
        if (text.isBlank()) return "empty message"
        val number = resolveNumber(to)
        val mgr: SmsManager = if (Build.VERSION.SDK_INT >= 31) {
            ctx.getSystemService(SmsManager::class.java)
        } else {
            SmsManager.getDefault()
        }
        mgr.sendMultipartTextMessage(number, null, mgr.divideMessage(text), null, null)
        return "ok sms sent to $number"
    }

    private fun flashlight(on: Boolean): String {
        val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return "इस फ़ोन में फ़्लैश नहीं मिला"
        cm.setTorchMode(id, on)
        return "ok"
    }

    private fun volume(direction: String): String {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val dir = when (direction) {
            "up" -> AudioManager.ADJUST_RAISE
            "down" -> AudioManager.ADJUST_LOWER
            "mute" -> AudioManager.ADJUST_MUTE
            "unmute" -> AudioManager.ADJUST_UNMUTE
            else -> return "bad direction"
        }
        val times = if (direction == "up" || direction == "down") 3 else 1
        for (i in 0 until times) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, if (i == 0) AudioManager.FLAG_SHOW_UI else 0)
        }
        return "ok"
    }

    private fun openSettings(page: String): String {
        val action = when (page) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "internet" ->
                if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY
                else Settings.ACTION_WIRELESS_SETTINGS
            "volume" ->
                if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_VOLUME
                else Settings.ACTION_SOUND_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return launch(Intent(action))
    }

    private fun deviceInfo(): String {
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val now = SimpleDateFormat("EEEE, dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
        return "battery: $level%, time: $now"
    }
}
