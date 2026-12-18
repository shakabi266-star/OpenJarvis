package com.naina.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import kotlin.concurrent.thread

/**
 * Single screen: start/stop, voice model download, permission buttons (each one is requested
 * ONLY when tapped), optional AI settings and a small log. Daily use is by voice.
 */
class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var statusView: TextView
    private lateinit var logView: TextView
    private lateinit var toggleBtn: Button
    private lateinit var langBtn: Button
    private lateinit var modelView: TextView
    private lateinit var modelBtn: Button
    private lateinit var providerBtn: Button
    private lateinit var keyEdit: EditText
    private lateinit var modelEdit: EditText
    private val rows = ArrayList<Pair<Perm, TextView>>()
    private val ui = Handler(Looper.getMainLooper())

    @Volatile
    private var downloading = false

    @Volatile
    private var dlPercent = 0

    @Volatile
    private var dlError: String? = null

    private class Perm(
        val label: String,
        val why: String,
        val granted: () -> Boolean,
        val request: () -> Unit
    )

    // ------------------------------------------------------------------ UI

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(16), dp(28), dp(16), dp(28))

        root.addView(label("नैना", 36f, true))
        statusView = label("", 15f, false)
        root.addView(statusView)

        toggleBtn = button("") { toggleService() }
        root.addView(toggleBtn)
        root.addView(button("🎤 अभी बोलिए (बिना \"नैना\" बोले)") { listenOnce() })

        root.addView(heading("आवाज़ का मॉडल (एक बार)"))
        root.addView(
            label(
                "नैना आपकी आवाज़ फ़ोन पर ही समझती है, इंटरनेट या API के बिना। " +
                    "इसके लिए एक बार छोटा मॉडल डाउनलोड करना होगा (इंटरनेट चाहिए)।",
                13f, false
            )
        )
        modelView = label("", 14f, false)
        root.addView(modelView)
        modelBtn = button("") { downloadModel() }
        root.addView(modelBtn)
        langBtn = button("") {
            prefs.language = if (prefs.language == "hi-IN") "en-IN" else "hi-IN"
            if (NainaService.running) {
                startService(Intent(this, NainaService::class.java).setAction(NainaService.ACTION_STOP))
            }
            refresh()
        }
        root.addView(langBtn)

        root.addView(heading("अनुमतियाँ"))
        root.addView(label("हर अनुमति आप खुद बटन दबाकर देंगे। अपने आप कुछ नहीं माँगा जाएगा।", 13f, false))
        for (p in perms()) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            val info = TextView(this)
            info.text = p.label + "\n" + p.why
            info.textSize = 13f
            val state = TextView(this)
            state.textSize = 18f
            state.setPadding(dp(8), 0, dp(8), 0)
            val b = Button(this)
            b.text = "दें"
            b.setOnClickListener { p.request() }
            row.addView(info, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(state)
            row.addView(b)
            root.addView(row)
            rows.add(Pair(p, state))
        }
        root.addView(button("Accessibility 'Restricted settings' खुल नहीं रही? यहाँ दबाइए") { openAppDetails() })

        root.addView(heading("AI (वैकल्पिक)"))
        root.addView(
            label(
                "कॉल, ऐप खोलना, अलार्म, टॉर्च, वॉल्यूम, स्क्रॉल, वापस/होम जैसे आम काम बिना AI के होते हैं। " +
                    "AI की key सिर्फ़ मुश्किल कामों (जैसे किसी ऐप के अंदर कई कदम) के लिए चाहिए।",
                13f, false
            )
        )
        providerBtn = button("") {
            saveAiFields()
            prefs.provider = if (prefs.provider == "groq") "gemini" else "groq"
            recreate()
        }
        root.addView(providerBtn)
        keyEdit = EditText(this)
        keyEdit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        keyEdit.hint = "API key"
        keyEdit.setText(prefs.apiKey)
        root.addView(keyEdit)
        root.addView(label("मॉडल का नाम:", 13f, false))
        modelEdit = EditText(this)
        modelEdit.inputType = InputType.TYPE_CLASS_TEXT
        modelEdit.setText(prefs.model)
        root.addView(modelEdit)
        root.addView(button("सेव करो और API जाँचो") { saveAndTestApi() })

        val wake = Switch(this)
        wake.text = "\"नैना\" बोलने पर ही जागो (बंद करने पर जो सुनूँगी उसे कमांड मानूँगी)"
        wake.isChecked = prefs.wakeWord
        wake.setOnCheckedChangeListener { _, checked -> prefs.wakeWord = checked }
        root.addView(wake)

        root.addView(
            label(
                "ध्यान: जब Naina चालू है तब माइक लगातार खुला रहता है (ऊपर हरा बिंदु दिखेगा), " +
                    "पर आवाज़ फ़ोन पर ही समझी जाती है, कहीं भेजी नहीं जाती। AI का इस्तेमाल करने पर ही " +
                    "आपका कमांड और स्क्रीन का टेक्स्ट AI कंपनी को जाता है। " +
                    "बैंक/पेमेंट ऐप, पासवर्ड और OTP के साथ AI इस्तेमाल न करें।",
                12f, false
            )
        )

        root.addView(heading("हाल की बातें"))
        logView = label("", 13f, false)
        root.addView(logView)

        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        NainaLog.listener = { logView.text = NainaLog.text() }
        logView.text = NainaLog.text()
        refresh()
        ui.postDelayed(poll, 1500)
    }

    override fun onPause() {
        NainaLog.listener = null
        ui.removeCallbacks(poll)
        super.onPause()
    }

    private val poll = object : Runnable {
        override fun run() {
            refresh()
            ui.postDelayed(this, 1500)
        }
    }

    private fun refresh() {
        val code = Models.code(prefs.language)
        val modelOk = Models.ready(this, code)

        val sb = StringBuilder()
        sb.append(if (NainaService.running) "सेवा: चालू ✅" else "सेवा: बंद")
        sb.append("\nआवाज़ का मॉडल: ").append(if (modelOk) "तैयार ✅" else "डाउनलोड नहीं हुआ ❌")
        sb.append("\nस्क्रीन-कंट्रोल (Accessibility): ").append(if (a11yEnabled()) "चालू ✅" else "बंद ❌")
        sb.append("\nAI key (वैकल्पिक): ").append(if (prefs.apiKey.isNotBlank()) "डाली हुई ✅" else "नहीं डाली")
        statusView.text = sb.toString()

        toggleBtn.text = if (NainaService.running) "⏹ नैना बंद करो" else "▶ नैना चालू करो"
        langBtn.text = "बोलने की भाषा: " + if (prefs.language == "hi-IN") "हिन्दी (बदलने के लिए दबाएँ)" else "English (बदलने के लिए दबाएँ)"
        providerBtn.text = "AI कंपनी: " + (if (prefs.provider == "groq") "Groq (मुफ़्त, तेज़)" else "Google Gemini") +
            " - बदलने के लिए दबाएँ\nkey यहाँ मिलेगी: " + Prefs.keyHelp(prefs.provider)

        when {
            downloading -> {
                modelView.text = "डाउनलोड हो रहा है… $dlPercent%"
                modelBtn.isEnabled = false
                modelBtn.text = "रुकिए…"
            }
            modelOk -> {
                modelView.text = "मॉडल तैयार है, अब इंटरनेट के बिना भी सुनेगी।"
                modelBtn.isEnabled = true
                modelBtn.text = "मॉडल दोबारा डाउनलोड करो"
            }
            else -> {
                modelView.text = (dlError?.let { "❌ $it\n" } ?: "") + "मॉडल का साइज़ करीब ${Models.sizeMb(code)} MB है।"
                modelBtn.isEnabled = true
                modelBtn.text = "⬇ मॉडल डाउनलोड करो (${Models.sizeMb(code)} MB)"
            }
        }
        for ((p, v) in rows) v.text = if (p.granted()) "✅" else "❌"
    }

    // ------------------------------------------------------------------ actions

    private fun downloadModel() {
        if (downloading) return
        val code = Models.code(prefs.language)
        downloading = true
        dlPercent = 0
        dlError = null
        refresh()
        thread {
            try {
                Models.download(this, code) { dlPercent = it }
            } catch (e: Exception) {
                dlError = e.message ?: e.toString()
            }
            downloading = false
            ui.post { refresh() }
        }
    }

    private fun saveAiFields() {
        prefs.apiKey = keyEdit.text.toString()
        prefs.model = modelEdit.text.toString()
    }

    private fun saveAndTestApi() {
        saveAiFields()
        if (prefs.apiKey.isBlank()) {
            Toast.makeText(this, "पहले API key डालिए", Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(this, "जाँच रही हूँ…", Toast.LENGTH_SHORT).show()
        val snapshot = Prefs(this)
        thread {
            val msg = try {
                "✅ " + Brain(snapshot).test()
            } catch (e: Exception) {
                "❌ " + (e.message ?: e.toString())
            }
            ui.post {
                AlertDialog.Builder(this).setTitle("API जाँच").setMessage(msg).setPositiveButton("ठीक है", null).show()
                refresh()
            }
        }
    }

    private fun toggleService() {
        if (NainaService.running) {
            startService(Intent(this, NainaService::class.java).setAction(NainaService.ACTION_STOP))
        } else {
            startNaina(NainaService.ACTION_START)
        }
        ui.postDelayed({ refresh() }, 400)
    }

    private fun listenOnce() = startNaina(NainaService.ACTION_LISTEN_ONCE)

    private fun startNaina(action: String) {
        if (!hasPerm(Manifest.permission.RECORD_AUDIO)) {
            Toast.makeText(this, "पहले नीचे से माइक की अनुमति दीजिए", Toast.LENGTH_LONG).show()
            return
        }
        if (!Models.ready(this, Models.code(prefs.language))) {
            Toast.makeText(this, "पहले आवाज़ का मॉडल डाउनलोड कीजिए", Toast.LENGTH_LONG).show()
            return
        }
        ContextCompat.startForegroundService(this, Intent(this, NainaService::class.java).setAction(action))
        ui.postDelayed({ refresh() }, 400)
    }

    // ------------------------------------------------------------------ permissions

    private fun perms(): List<Perm> {
        val list = ArrayList<Perm>()
        list.add(runtimePerm("माइक", "आवाज़ सुनने के लिए (ज़रूरी)", Manifest.permission.RECORD_AUDIO, 1))
        if (Build.VERSION.SDK_INT >= 33) {
            list.add(runtimePerm("सूचनाएँ", "चालू होने की सूचना दिखाने के लिए", Manifest.permission.POST_NOTIFICATIONS, 2))
        }
        list.add(runtimePerm("फ़ोन कॉल", "कॉल करने के लिए", Manifest.permission.CALL_PHONE, 3))
        list.add(runtimePerm("SMS", "मैसेज भेजने के लिए", Manifest.permission.SEND_SMS, 4))
        list.add(runtimePerm("Contacts", "नाम से नंबर ढूँढने के लिए", Manifest.permission.READ_CONTACTS, 5))
        list.add(
            Perm(
                "Accessibility", "स्क्रीन पढ़ने, टैप, टाइप और स्क्रोल के लिए (ज़रूरी)",
                { a11yEnabled() },
                {
                    Toast.makeText(this, "लिस्ट में 'Naina' ढूँढकर चालू कीजिए", Toast.LENGTH_LONG).show()
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            )
        )
        list.add(
            Perm(
                "दूसरे ऐप्स के ऊपर", "नैना का तैरता लोगो दिखाने के लिए (खींचकर कहीं भी रखें, दबाकर बोलें)",
                { Settings.canDrawOverlays(this) },
                {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    )
                }
            )
        )
        list.add(
            Perm(
                "बैटरी छूट", "बैकग्राउंड में बंद न हो इसके लिए",
                { (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName) },
                {
                    startActivity(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                    )
                }
            )
        )
        return list
    }

    private fun runtimePerm(label: String, why: String, permission: String, code: Int) = Perm(
        label, why,
        { hasPerm(permission) },
        { requestPermissions(arrayOf(permission), code) }
    )

    private fun hasPerm(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
    }

    private fun a11yEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val cn = ComponentName(this, NainaAccessibilityService::class.java)
        return enabled.split(':').any {
            it.equals(cn.flattenToString(), true) || it.equals(cn.flattenToShortString(), true)
        }
    }

    private fun openAppDetails() {
        Toast.makeText(
            this,
            "यहाँ ऊपर ⋮ मेन्यू में 'Allow restricted settings' दबाइए, फिर Accessibility दोबारा खोलिए",
            Toast.LENGTH_LONG
        ).show()
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    // ------------------------------------------------------------------ small view helpers

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun label(s: String, size: Float, bold: Boolean): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = size
        if (bold) t.setTypeface(t.typeface, Typeface.BOLD)
        t.setPadding(0, dp(6), 0, dp(6))
        return t
    }

    private fun heading(s: String): TextView {
        val t = label(s, 20f, true)
        t.setPadding(0, dp(22), 0, dp(6))
        return t
    }

    private fun button(s: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = s
        b.isAllCaps = false
        b.setOnClickListener { onClick() }
        return b
    }
}
