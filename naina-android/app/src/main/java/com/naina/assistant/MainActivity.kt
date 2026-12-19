package com.naina.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * One simple screen, like a chat app: conversation in the middle, a box to type at the bottom
 * (plus a mic to switch listening on/off) and a side menu on the left that holds every setting.
 */
class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private val ui = Handler(Looper.getMainLooper())
    private val typedRunner = Executors.newSingleThreadExecutor()
    private val assistant by lazy { Assistant(this, prefs) }

    // chat
    private lateinit var chatScroll: ScrollView
    private lateinit var chatBox: LinearLayout
    private lateinit var emptyView: LinearLayout
    private lateinit var emptyHint: TextView
    private lateinit var input: EditText
    private lateinit var sendBtn: TextView
    private lateinit var micBtn: TextView
    private lateinit var topStatus: TextView

    // side menu
    private lateinit var scrim: View
    private lateinit var panel: View
    private var panelWidth = 0
    private var drawerOpen = false
    private lateinit var statusView: TextView
    private lateinit var modelView: TextView
    private lateinit var modelBtn: Button
    private lateinit var langBtn: Button
    private lateinit var providerBtn: Button
    private lateinit var keyEdit: EditText
    private lateinit var modelEdit: EditText
    private lateinit var groqEdit: EditText
    private val rows = ArrayList<Pair<Perm, TextView>>()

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

    private companion object {
        val BG = 0xFF0B0A1A.toInt()
        val CARD = 0xFF171530.toInt()
        val PURPLE = 0xFF8B5CF6.toInt()
        val CYAN = 0xFF22D3EE.toInt()
        val PINK = 0xFFEC4899.toInt()
        val TEXT = 0xFFF2F1FA.toInt()
        val MUTED = 0xFF9A98B5.toInt()
        val SOFT = 0xFF1B1938.toInt()
        val LINE = 0xFF2A2750.toInt()
        val GREEN = 0xFF34D399.toInt()
    }

    // ------------------------------------------------------------------ building the screen

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window.statusBarColor = BG
        window.navigationBarColor = BG

        val root = FrameLayout(this)
        root.setBackgroundColor(BG)
        root.addView(buildChatScreen(), FrameLayout.LayoutParams(-1, -1))

        scrim = View(this)
        scrim.setBackgroundColor(0x99000000.toInt())
        scrim.visibility = View.GONE
        scrim.setOnClickListener { closeDrawer() }
        root.addView(scrim, FrameLayout.LayoutParams(-1, -1))

        panelWidth = minOf(dp(340), (resources.displayMetrics.widthPixels * 0.88f).toInt())
        panel = buildSettingsPanel()
        panel.elevation = dp(16).toFloat()
        panel.translationX = -panelWidth.toFloat()
        root.addView(panel, FrameLayout.LayoutParams(panelWidth, -1))

        setContentView(root)
    }

    private fun buildChatScreen(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL

        // top bar
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(4), 0, dp(16), 0)
        val menu = TextView(this)
        menu.text = "☰"
        menu.textSize = 24f
        menu.setTextColor(TEXT)
        menu.gravity = Gravity.CENTER
        menu.contentDescription = "मेन्यू खोलें"
        menu.setOnClickListener { openDrawer() }
        bar.addView(menu, LinearLayout.LayoutParams(dp(48), dp(56)))
        val title = TextView(this)
        title.text = "नैना"
        title.textSize = 22f
        title.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        title.letterSpacing = 0.04f
        title.setTextColor(TEXT)
        bar.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        topStatus = TextView(this)
        topStatus.textSize = 14f
        bar.addView(topStatus)
        col.addView(bar, LinearLayout.LayoutParams(-1, dp(56)))
        col.addView(View(this).also { it.setBackgroundColor(LINE) }, LinearLayout.LayoutParams(-1, dp(1)))

        // conversation (or the empty page)
        val frame = FrameLayout(this)
        chatScroll = ScrollView(this)
        chatBox = LinearLayout(this)
        chatBox.orientation = LinearLayout.VERTICAL
        chatBox.setPadding(dp(16), dp(12), dp(16), dp(12))
        chatScroll.addView(chatBox)
        frame.addView(chatScroll, FrameLayout.LayoutParams(-1, -1))

        emptyView = LinearLayout(this)
        emptyView.orientation = LinearLayout.VERTICAL
        emptyView.gravity = Gravity.CENTER
        emptyView.setPadding(dp(32), 0, dp(32), dp(32))
        val logo = EyeLogoView(this)
        emptyView.addView(logo, LinearLayout.LayoutParams(dp(96), dp(96)).also { it.bottomMargin = dp(18) })
        val big = TextView(this)
        big.text = "नैना"
        big.textSize = 40f
        big.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        big.setTextColor(TEXT)
        big.gravity = Gravity.CENTER
        emptyView.addView(big)
        emptyHint = TextView(this)
        emptyHint.textSize = 16f
        emptyHint.setLineSpacing(0f, 1.2f)
        emptyHint.setTextColor(MUTED)
        emptyHint.gravity = Gravity.CENTER
        emptyHint.setPadding(0, dp(8), 0, 0)
        emptyView.addView(emptyHint)
        frame.addView(emptyView, FrameLayout.LayoutParams(-1, -1))
        col.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))

        // bottom: mic + text box + send
        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        bottom.gravity = Gravity.CENTER_VERTICAL
        bottom.setPadding(dp(12), dp(8), dp(12), dp(12))

        micBtn = TextView(this)
        micBtn.text = "🎙"
        micBtn.textSize = 20f
        micBtn.gravity = Gravity.CENTER
        micBtn.contentDescription = "नैना को सुनने के लिए चालू या बंद करें"
        micBtn.setOnClickListener { toggleService() }
        bottom.addView(micBtn, LinearLayout.LayoutParams(dp(48), dp(48)))

        val pill = LinearLayout(this)
        pill.orientation = LinearLayout.HORIZONTAL
        pill.gravity = Gravity.CENTER_VERTICAL
        pill.background = rounded(SOFT, 28).also { it.setStroke(dp(1), LINE) }
        pill.setPadding(dp(16), 0, dp(4), 0)
        input = EditText(this)
        input.hint = "नैना से कुछ भी कहिए…"
        input.setHintTextColor(MUTED)
        input.setTextColor(TEXT)
        input.textSize = 17f
        input.background = null
        input.inputType = InputType.TYPE_CLASS_TEXT
        input.maxLines = 1
        input.imeOptions = EditorInfo.IME_ACTION_SEND
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendTyped()
                true
            } else false
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = updateSend()
        })
        pill.addView(input, LinearLayout.LayoutParams(0, dp(48), 1f))
        sendBtn = TextView(this)
        sendBtn.text = "➤"
        sendBtn.textSize = 20f
        sendBtn.gravity = Gravity.CENTER
        sendBtn.contentDescription = "भेजें"
        sendBtn.setOnClickListener { sendTyped() }
        pill.addView(sendBtn, LinearLayout.LayoutParams(dp(48), dp(48)))
        val pillLp = LinearLayout.LayoutParams(0, -2, 1f)
        pillLp.leftMargin = dp(8)
        bottom.addView(pill, pillLp)
        col.addView(bottom, LinearLayout.LayoutParams(-1, -2))
        updateSend()
        return col
    }

    private fun buildSettingsPanel(): View {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(0xFF110F26.toInt())
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.setPadding(dp(18), dp(24), dp(18), dp(32))
        scroll.addView(c)

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val t = label("सेटिंग", 24f, true)
        head.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        val close = TextView(this)
        close.text = "✕"
        close.textSize = 20f
        close.gravity = Gravity.CENTER
        close.setTextColor(TEXT)
        close.contentDescription = "मेन्यू बंद करें"
        close.setOnClickListener { closeDrawer() }
        head.addView(close, LinearLayout.LayoutParams(dp(44), dp(44)))
        c.addView(head)

        statusView = label("", 14f, false)
        c.addView(statusView)

        c.addView(heading("आवाज़ का मॉडल (एक बार)"))
        c.addView(
            label(
                "नैना आपकी आवाज़ फ़ोन पर ही समझती है, इंटरनेट या API के बिना। इसके लिए एक बार छोटा मॉडल डाउनलोड करना होगा।",
                13f, false
            )
        )
        modelView = label("", 14f, false)
        c.addView(modelView)
        modelBtn = button("") { downloadModel() }
        c.addView(modelBtn)
        langBtn = button("") {
            prefs.language = if (prefs.language == "hi-IN") "en-IN" else "hi-IN"
            if (NainaService.running) {
                startService(Intent(this, NainaService::class.java).setAction(NainaService.ACTION_STOP))
            }
            refresh()
        }
        c.addView(langBtn)

        c.addView(heading("अनुमतियाँ"))
        c.addView(label("हर अनुमति आप खुद बटन दबाकर देंगे। अपने आप कुछ नहीं माँगा जाएगा।", 13f, false))
        for (p in perms()) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            val info = TextView(this)
            info.text = p.label + "\n" + p.why
            info.textSize = 14f
            info.setTextColor(TEXT)
            info.setPadding(0, dp(8), 0, dp(8))
            val state = TextView(this)
            state.textSize = 18f
            state.setPadding(dp(8), 0, dp(8), 0)
            val b = Button(this)
            b.text = "दें"
            b.isAllCaps = false
            b.setTextColor(Color.WHITE)
            b.stateListAnimator = null
            b.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(PURPLE, PINK)).also { it.cornerRadius = dp(14).toFloat() }
            b.minWidth = dp(64)
            b.minimumWidth = dp(64)
            b.setOnClickListener { p.request() }
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(state)
            row.addView(b)
            c.addView(row)
            rows.add(Pair(p, state))
        }
        c.addView(button("Accessibility 'Restricted settings' खुल नहीं रही? यहाँ दबाइए") { openAppDetails() })

        c.addView(heading("सुनना"))
        val wake = Switch(this)
        wake.text = "\"नैना\" बोलने पर ही जागो (बंद करने पर जो सुनूँगी उसे कमांड मानूँगी)"
        wake.setTextColor(TEXT)
        wake.textSize = 14f
        wake.isChecked = prefs.wakeWord
        wake.setOnCheckedChangeListener { _, checked -> prefs.wakeWord = checked }
        c.addView(wake)
        c.addView(label("एक बार \"नैना\" कहने (या ऐप में माइक चालू करने) के बाद वह 10 मिनट तक सीधे सुनती रहेगी। रोकने के लिए \"सो जाओ\" बोलिए। तैरता लोगो खींचकर कहीं भी रखिए, दबाकर बोलिए।", 13f, false))

        c.addView(heading("ऑनलाइन सुनना (ज़्यादा सटीक)"))
        val cloud = Switch(this)
        cloud.text = "जागी होने पर हर वाक्य Whisper (Groq) से दोबारा सुनो"
        cloud.setTextColor(TEXT)
        cloud.textSize = 14f
        cloud.isChecked = prefs.cloudHearing
        cloud.setOnCheckedChangeListener { _, checked -> prefs.cloudHearing = checked }
        c.addView(cloud)
        c.addView(
            label(
                "ऑफ़लाइन मॉडल छोटा है और हिन्दी में अक्सर ग़लत सुनता है। यह स्विच चालू होने पर, नैना के जागे रहते हुए, बोले गए वाक्य की आवाज़ " +
                    "Groq की Whisper सेवा को भेजी जाती है, जो हिन्दी बहुत बेहतर समझती है। इंटरनेट न हो तो अपने आप ऑफ़लाइन सुनना चलता है। " +
                    "सोते समय (\"नैना\" सुनने तक) कुछ नहीं भेजा जाता। Groq की मुफ़्त key console.groq.com/keys पर मिलती है।",
                13f, false
            )
        )
        groqEdit = EditText(this)
        groqEdit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        groqEdit.hint = "Groq key (सुनने के लिए)"
        groqEdit.setText(prefs.groqKey)
        styleEdit(groqEdit)
        groqEdit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val v = s?.toString() ?: ""
                prefs.groqKey = v
                if (prefs.provider == "groq" && keyEdit.text.toString() != v) keyEdit.setText(v)
            }
        })
        c.addView(groqEdit)

        c.addView(heading("स्क्रीन देखना"))
        val vision = Switch(this)
        vision.text = "AI को स्क्रीन की तस्वीर भी दिखाओ"
        vision.setTextColor(TEXT)
        vision.textSize = 14f
        vision.isChecked = prefs.screenVision
        vision.setOnCheckedChangeListener { _, checked -> prefs.screenVision = checked }
        c.addView(vision)
        c.addView(
            label(
                "चालू होने पर, AI वाले काम में हर कदम पर आपकी स्क्रीन की छोटी तस्वीर ली जाती है ताकि नैना देख सके कि आप क्या कर रहे हैं और आगे क्या करना है, " +
                    "जैसे \"स्क्रीन पर क्या है?\" पूछना। इसके लिए Accessibility, इंटरनेट और API key चाहिए, और Android 11 या उससे नया फ़ोन। " +
                    "यह तस्वीर AI कंपनी को जाती है, इसलिए बैंक, पासवर्ड और OTP वाली स्क्रीन पर इसे बंद रखिए।",
                13f, false
            )
        )

        c.addView(heading("AI (वैकल्पिक)"))
        c.addView(
            label(
                "कॉल, ऐप खोलना, अलार्म, टॉर्च, वॉल्यूम जैसे आम काम बिना AI के होते हैं। " +
                    "AI की key सिर्फ़ मुश्किल कामों के लिए चाहिए।",
                13f, false
            )
        )
        providerBtn = button("") {
            saveAiFields()
            prefs.provider = if (prefs.provider == "groq") "gemini" else "groq"
            recreate()
        }
        c.addView(providerBtn)
        keyEdit = EditText(this)
        keyEdit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        keyEdit.hint = "API key"
        keyEdit.setText(prefs.apiKey)
        styleEdit(keyEdit)
        c.addView(keyEdit)
        c.addView(label("मॉडल का नाम:", 13f, false))
        modelEdit = EditText(this)
        modelEdit.inputType = InputType.TYPE_CLASS_TEXT
        modelEdit.setText(prefs.model)
        styleEdit(modelEdit)
        c.addView(modelEdit)
        c.addView(button("सेव करो और API जाँचो") { saveAndTestApi() })

        c.addView(heading("बाक़ी"))
        c.addView(button("चैट साफ़ करो") {
            NainaLog.clear()
            closeDrawer()
        })
        c.addView(
            label(
                "ध्यान: Naina चालू है तब माइक लगातार खुला रहता है (ऊपर हरा बिंदु दिखेगा), पर आवाज़ फ़ोन पर ही समझी जाती है, " +
                    "कहीं भेजी नहीं जाती। AI इस्तेमाल करने पर ही आपका कमांड और स्क्रीन का टेक्स्ट AI कंपनी को जाता है। " +
                    "बैंक/पेमेंट ऐप, पासवर्ड और OTP के साथ AI इस्तेमाल न करें।",
                12f, false
            )
        )
        return scroll
    }

    // ------------------------------------------------------------------ lifecycle

    override fun onResume() {
        super.onResume()
        NainaLog.listener = {
            renderChat()
            refresh()
        }
        renderChat()
        refresh()
        ui.postDelayed(poll, 1500)
    }

    override fun onPause() {
        NainaLog.listener = null
        ui.removeCallbacks(poll)
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (drawerOpen) closeDrawer() else super.onBackPressed()
    }

    private val poll = object : Runnable {
        override fun run() {
            refresh()
            ui.postDelayed(this, 1500)
        }
    }

    // ------------------------------------------------------------------ side menu

    private fun openDrawer() {
        if (drawerOpen) return
        drawerOpen = true
        scrim.alpha = 0f
        scrim.visibility = View.VISIBLE
        scrim.animate().alpha(1f).setDuration(180).start()
        panel.animate().translationX(0f).setDuration(200).start()
    }

    private fun closeDrawer() {
        if (!drawerOpen) return
        drawerOpen = false
        scrim.animate().alpha(0f).setDuration(180).withEndAction { scrim.visibility = View.GONE }.start()
        panel.animate().translationX(-panelWidth.toFloat()).setDuration(200).start()
    }

    // ------------------------------------------------------------------ chat

    private fun renderChat() {
        val items = NainaLog.lines()
        chatBox.removeAllViews()
        for (l in items) {
            when {
                l.startsWith(NainaLog.USER) -> chatBox.addView(userBubble(l.removePrefix(NainaLog.USER)))
                l.startsWith(NainaLog.NAINA) -> chatBox.addView(nainaText(l.removePrefix(NainaLog.NAINA)))
                else -> chatBox.addView(systemLine(l))
            }
        }
        emptyView.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun userBubble(text: String): View {
        val row = LinearLayout(this)
        row.gravity = Gravity.END
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 17f
        tv.setTextColor(Color.WHITE)
        tv.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF6D4AE0.toInt(), 0xFF9B4DDB.toInt())
        ).also { it.cornerRadii = floatArrayOf(dp(20).toFloat(), dp(20).toFloat(), dp(20).toFloat(), dp(20).toFloat(), dp(6).toFloat(), dp(6).toFloat(), dp(20).toFloat(), dp(20).toFloat()) }
        tv.setPadding(dp(14), dp(10), dp(14), dp(10))
        tv.maxWidth = (resources.displayMetrics.widthPixels * 0.78f).toInt()
        row.addView(tv)
        row.layoutParams = rowParams(8)
        return row
    }

    private fun nainaText(text: String): View {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 17f
        tv.setTextColor(TEXT)
        tv.setLineSpacing(0f, 1.25f)
        tv.layoutParams = rowParams(8)
        return tv
    }

    private fun systemLine(text: String): View {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 12f
        tv.setTextColor(MUTED)
        tv.layoutParams = rowParams(4)
        return tv
    }

    private fun rowParams(vertical: Int): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(vertical)
        lp.bottomMargin = dp(vertical)
        return lp
    }

    private fun updateSend() {
        val has = input.text.toString().isNotBlank()
        sendBtn.setTextColor(if (has) CYAN else 0xFF55536F.toInt())
        sendBtn.isEnabled = has
    }

    private fun sendTyped() {
        val raw = input.text.toString().trim()
        if (raw.isEmpty()) return
        input.setText("")
        val cmd = WakeWord.extract(raw)?.takeIf { it.isNotBlank() } ?: raw
        NainaLog.add(NainaLog.USER + cmd)
        typedRunner.execute {
            try {
                assistant.run(cmd) { say -> NainaLog.add(NainaLog.NAINA + say) }
            } catch (e: Exception) {
                NainaLog.add("गड़बड़: ${e.message}")
            }
        }
    }

    // ------------------------------------------------------------------ refreshing

    private fun refresh() {
        val code = Models.code(prefs.language)
        val modelOk = Models.ready(this, code)
        val micOk = hasPerm(Manifest.permission.RECORD_AUDIO)
        val running = NainaService.running

        // top bar and mic
        topStatus.text = if (running) "● सुन रही है" else "बंद"
        topStatus.setTextColor(if (running) GREEN else MUTED)
        micBtn.background = if (running) GradientDrawable(
            GradientDrawable.Orientation.TL_BR, intArrayOf(CYAN, PURPLE, PINK)
        ).also { it.shape = GradientDrawable.OVAL } else oval(SOFT).also { it.setStroke(dp(1), LINE) }
        micBtn.setTextColor(Color.WHITE)

        // empty page hint
        emptyHint.text = when {
            !micOk || !modelOk -> "शुरू करने के लिए ऊपर बाईं ओर ☰ खोलिए, आवाज़ का मॉडल डाउनलोड कीजिए और अनुमतियाँ दीजिए।"
            running -> "सीधे बोलिए, \"नैना\" कहना ज़रूरी नहीं। रोकने के लिए \"सो जाओ\" कहिए।"
            else -> "नीचे 🎙 दबाकर नैना को चालू कीजिए, या यहीं लिखकर कहिए।"
        }

        // side menu
        val sb = StringBuilder()
        sb.append(if (running) "सेवा: चालू ✅" else "सेवा: बंद")
        sb.append("\nआवाज़ का मॉडल: ").append(if (modelOk) "तैयार ✅" else "डाउनलोड नहीं हुआ ❌")
        sb.append("\nस्क्रीन-कंट्रोल (Accessibility): ").append(if (a11yEnabled()) "चालू ✅" else "बंद ❌")
        sb.append("\nAI key (वैकल्पिक): ").append(if (prefs.apiKey.isNotBlank()) "डाली हुई ✅" else "नहीं डाली")
        statusView.text = sb.toString()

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
                AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("API जाँच").setMessage(msg).setPositiveButton("ठीक है", null).show()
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

    private fun startNaina(action: String) {
        if (!hasPerm(Manifest.permission.RECORD_AUDIO)) {
            Toast.makeText(this, "पहले माइक की अनुमति दीजिए", Toast.LENGTH_LONG).show()
            openDrawer()
            return
        }
        if (!Models.ready(this, Models.code(prefs.language))) {
            Toast.makeText(this, "पहले आवाज़ का मॉडल डाउनलोड कीजिए", Toast.LENGTH_LONG).show()
            openDrawer()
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

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().also {
        it.setColor(color)
        it.cornerRadius = dp(radiusDp).toFloat()
    }

    private fun oval(color: Int) = GradientDrawable().also {
        it.shape = GradientDrawable.OVAL
        it.setColor(color)
    }

    private fun label(s: String, size: Float, bold: Boolean): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = size
        t.setTextColor(if (size <= 14f) MUTED else TEXT)
        if (size <= 14f) t.setLineSpacing(0f, 1.2f)
        if (bold) t.setTypeface(t.typeface, Typeface.BOLD)
        t.setPadding(0, dp(6), 0, dp(6))
        return t
    }

    private fun styleEdit(e: EditText) {
        e.setTextColor(TEXT)
        e.setHintTextColor(MUTED)
        e.textSize = 14f
        e.background = rounded(CARD, 12).also { it.setStroke(dp(1), LINE) }
        e.setPadding(dp(14), dp(10), dp(14), dp(10))
    }

    private fun heading(s: String): TextView {
        val t = label(s, 18f, true)
        t.setTextColor(CYAN)
        t.setPadding(0, dp(26), 0, dp(4))
        return t
    }

    private fun button(s: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = s
        b.isAllCaps = false
        b.textSize = 14f
        b.setTextColor(TEXT)
        b.stateListAnimator = null
        b.background = rounded(CARD, 14).also { it.setStroke(dp(1), LINE) }
        b.setPadding(dp(14), dp(10), dp(14), dp(10))
        b.setOnClickListener { onClick() }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(8)
        b.layoutParams = lp
        return b
    }
}
