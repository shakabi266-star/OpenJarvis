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

    private lateinit var bigView: TextView
    private lateinit var bigBtn: Button
    private lateinit var bigUseBtn: Button
    private lateinit var uiLangBtn: Button

    @Volatile
    private var downloadingId: String? = null

    private val downloading get() = downloadingId != null

    @Volatile
    private var dlPercent = 0

    @Volatile
    private var dlError: String? = null

    @Volatile
    private var dlErrorId: String? = null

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
        L.en = prefs.uiLang == "en"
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
        menu.contentDescription = L.t("मेन्यू खोलें", "Open menu")
        menu.setOnClickListener { openDrawer() }
        bar.addView(menu, LinearLayout.LayoutParams(dp(48), dp(56)))
        val title = TextView(this)
        title.text = L.t("नैना", "Naina")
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
        big.text = L.t("नैना", "Naina")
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
        micBtn.contentDescription = L.t("नैना को सुनने के लिए चालू या बंद करें", "Turn Naina listening on or off")
        micBtn.setOnClickListener { toggleService() }
        bottom.addView(micBtn, LinearLayout.LayoutParams(dp(48), dp(48)))

        val pill = LinearLayout(this)
        pill.orientation = LinearLayout.HORIZONTAL
        pill.gravity = Gravity.CENTER_VERTICAL
        pill.background = rounded(SOFT, 28).also { it.setStroke(dp(1), LINE) }
        pill.setPadding(dp(16), 0, dp(4), 0)
        input = EditText(this)
        input.hint = L.t("नैना से कुछ भी कहिए…", "Ask Naina anything…")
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
        sendBtn.contentDescription = L.t("भेजें", "Send")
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
        val t = label(L.t("सेटिंग", "Settings"), 24f, true)
        head.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        val close = TextView(this)
        close.text = "✕"
        close.textSize = 20f
        close.gravity = Gravity.CENTER
        close.setTextColor(TEXT)
        close.contentDescription = L.t("मेन्यू बंद करें", "Close menu")
        close.setOnClickListener { closeDrawer() }
        head.addView(close, LinearLayout.LayoutParams(dp(44), dp(44)))
        c.addView(head)

        statusView = label("", 14f, false)
        c.addView(statusView)

        c.addView(heading(L.t("आवाज़ का मॉडल (एक बार)", "Voice model (one time)")))
        c.addView(
            label(
                L.t("नैना आपकी आवाज़ फ़ोन पर ही समझती है, इंटरनेट या API के बिना। इसके लिए एक बार छोटा मॉडल डाउनलोड करना होगा।", "Naina understands your voice on the phone itself, with no internet or API. For this you download a small model once."),
                13f, false
            )
        )
        modelView = label("", 14f, false)
        c.addView(modelView)
        modelBtn = button("") { downloadModel(Models.code(prefs.language)) }
        c.addView(modelBtn)

        c.addView(heading(L.t("तगड़ा मॉडल (ज़्यादा सटीक सुनना)", "Strong model (more accurate hearing)")))
        c.addView(
            label(
                L.t("यह बड़ा ऑफ़लाइन मॉडल छोटे से कहीं कम ग़लतियाँ करता है, इंटरनेट के बिना भी। इसका साइज़ बड़ा है (हिन्दी करीब 1.5 GB), डाउनलोड के लिए वाई-फ़ाई और खाली जगह रखिए। ", "This big offline model makes far fewer mistakes than the small one, even without internet. It is large (Hindi is about 1.5 GB), so use Wi-Fi and keep free space. ") +
                    L.t("चलाने में फ़ोन की काफ़ी RAM लगती है; अगर फ़ोन में न चल पाया तो नैना अपने आप छोटे मॉडल पर लौट आएगी।", "It needs a lot of phone RAM; if it cannot run on your phone, Naina automatically goes back to the small model."),
                13f, false
            )
        )
        bigView = label("", 14f, false)
        c.addView(bigView)
        bigBtn = button("") { downloadModel(Models.big(Models.code(prefs.language))) }
        c.addView(bigBtn)
        bigUseBtn = button("") {
            prefs.bigModel = !prefs.bigModel
            prefs.bigLoading = false
            if (NainaService.running) {
                startService(Intent(this, NainaService::class.java).setAction(NainaService.ACTION_STOP))
            }
            refresh()
        }
        c.addView(bigUseBtn)

        c.addView(heading(L.t("भाषा", "Language")))
        uiLangBtn = button("") {
            prefs.uiLang = if (prefs.uiLang == "hi") "en" else "hi"
            recreate()
        }
        c.addView(uiLangBtn)
        langBtn = button("") {
            prefs.language = if (prefs.language == "hi-IN") "en-IN" else "hi-IN"
            if (NainaService.running) {
                startService(Intent(this, NainaService::class.java).setAction(NainaService.ACTION_STOP))
            }
            refresh()
        }
        c.addView(langBtn)

        c.addView(heading(L.t("अनुमतियाँ", "Permissions")))
        c.addView(label(L.t("हर अनुमति आप खुद बटन दबाकर देंगे। अपने आप कुछ नहीं माँगा जाएगा।", "You grant every permission yourself by tapping its button. Nothing is requested automatically."), 13f, false))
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
            b.text = L.t("दें", "Give")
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
        c.addView(button(L.t("Accessibility 'Restricted settings' खुल नहीं रही? यहाँ दबाइए", "Accessibility 'Restricted settings' not opening? Tap here")) { openAppDetails() })

        c.addView(heading(L.t("सुनना", "Listening")))
        val wake = Switch(this)
        wake.text = L.t("\"नैना\" बोलने पर ही जागो (बंद करने पर जो सुनूँगी उसे कमांड मानूँगी)", "Wake only when I say \"Naina\" (when off, everything heard is treated as a command)")
        wake.setTextColor(TEXT)
        wake.textSize = 14f
        wake.isChecked = prefs.wakeWord
        wake.setOnCheckedChangeListener { _, checked -> prefs.wakeWord = checked }
        c.addView(wake)
        c.addView(label(L.t("एक बार \"नैना\" कहने (या ऐप में माइक चालू करने) के बाद वह 10 मिनट तक सीधे सुनती रहेगी। रोकने के लिए \"सो जाओ\" बोलिए। तैरता लोगो खींचकर कहीं भी रखिए, दबाकर बोलिए।", "After you say \"Naina\" once (or switch the mic on in the app) she keeps listening for 10 minutes. Say \"go to sleep\" to stop. Drag the floating logo anywhere and tap it to talk."), 13f, false))

        c.addView(heading(L.t("ऑनलाइन सुनना (ज़्यादा सटीक)", "Online hearing (more accurate)")))
        val cloud = Switch(this)
        cloud.text = L.t("जागी होने पर हर वाक्य Whisper (Groq) से दोबारा सुनो", "While awake, re-hear every sentence with Whisper (Groq)")
        cloud.setTextColor(TEXT)
        cloud.textSize = 14f
        cloud.isChecked = prefs.cloudHearing
        cloud.setOnCheckedChangeListener { _, checked -> prefs.cloudHearing = checked }
        c.addView(cloud)
        c.addView(
            label(
                L.t("ऑफ़लाइन मॉडल छोटा है और हिन्दी में अक्सर ग़लत सुनता है। यह स्विच चालू होने पर, नैना के जागे रहते हुए, बोले गए वाक्य की आवाज़ ", "The small offline model often mishears Hindi. With this switch on, while Naina is awake, the audio of each sentence is ") +
                    L.t("Groq की Whisper सेवा को भेजी जाती है, जो हिन्दी बहुत बेहतर समझती है। इंटरनेट न हो तो अपने आप ऑफ़लाइन सुनना चलता है। ", "sent to Groq's Whisper service, which understands Hindi much better. Without internet it falls back to offline hearing. ") +
                    L.t("सोते समय (\"नैना\" सुनने तक) कुछ नहीं भेजा जाता। Groq की मुफ़्त key console.groq.com/keys पर मिलती है।", "Nothing is sent while she sleeps (until she hears \"Naina\"). A free Groq key is at console.groq.com/keys."),
                13f, false
            )
        )
        groqEdit = EditText(this)
        groqEdit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        groqEdit.hint = L.t("Groq key (सुनने के लिए)", "Groq key (for hearing)")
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

        c.addView(heading(L.t("स्क्रीन देखना", "Seeing the screen")))
        val vision = Switch(this)
        vision.text = L.t("AI को स्क्रीन की तस्वीर भी दिखाओ", "Also show the AI a picture of the screen")
        vision.setTextColor(TEXT)
        vision.textSize = 14f
        vision.isChecked = prefs.screenVision
        vision.setOnCheckedChangeListener { _, checked -> prefs.screenVision = checked }
        c.addView(vision)
        c.addView(
            label(
                L.t("चालू होने पर, AI वाले काम में हर कदम पर आपकी स्क्रीन की छोटी तस्वीर ली जाती है ताकि नैना देख सके कि आप क्या कर रहे हैं और आगे क्या करना है, ", "When on, during AI tasks a small picture of your screen is taken at every step so Naina can see what you are doing and what to do next, ") +
                    L.t("जैसे \"स्क्रीन पर क्या है?\" पूछना। इसके लिए Accessibility, इंटरनेट और API key चाहिए, और Android 11 या उससे नया फ़ोन। ", "for example when you ask \"what is on the screen?\". It needs Accessibility, internet, an API key and Android 11 or newer. ") +
                    L.t("यह तस्वीर AI कंपनी को जाती है, इसलिए बैंक, पासवर्ड और OTP वाली स्क्रीन पर इसे बंद रखिए।", "The picture goes to the AI company, so keep this off on bank, password and OTP screens."),
                13f, false
            )
        )

        c.addView(heading(L.t("AI (वैकल्पिक)", "AI (optional)")))
        c.addView(
            label(
                L.t("कॉल, ऐप खोलना, अलार्म, टॉर्च, वॉल्यूम जैसे आम काम बिना AI के होते हैं। ", "Everyday tasks like calls, opening apps, alarms, torch and volume work without AI. ") +
                    L.t("AI की key सिर्फ़ मुश्किल कामों के लिए चाहिए।", "An AI key is only needed for harder tasks."),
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
        c.addView(label(L.t("मॉडल का नाम:", "Model name:"), 13f, false))
        modelEdit = EditText(this)
        modelEdit.inputType = InputType.TYPE_CLASS_TEXT
        modelEdit.setText(prefs.model)
        styleEdit(modelEdit)
        c.addView(modelEdit)
        c.addView(button(L.t("सेव करो और API जाँचो", "Save and test API")) { saveAndTestApi() })

        c.addView(heading(L.t("बाक़ी", "Other")))
        c.addView(button(L.t("चैट साफ़ करो", "Clear chat")) {
            NainaLog.clear()
            closeDrawer()
        })
        c.addView(
            label(
                L.t("ध्यान: Naina चालू है तब माइक लगातार खुला रहता है (ऊपर हरा बिंदु दिखेगा), पर आवाज़ फ़ोन पर ही समझी जाती है, ", "Note: while Naina is on, the mic stays open (a green dot shows at the top), but speech is understood on the phone, ") +
                    L.t("कहीं भेजी नहीं जाती। AI इस्तेमाल करने पर ही आपका कमांड और स्क्रीन का टेक्स्ट AI कंपनी को जाता है। ", "not sent anywhere. Only when AI is used do your command and screen text go to the AI company. ") +
                    L.t("बैंक/पेमेंट ऐप, पासवर्ड और OTP के साथ AI इस्तेमाल न करें।", "Do not use AI with banking/payment apps, passwords or OTPs."),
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
                NainaLog.add(L.t("गड़बड़: ${e.message}", "Error: ${e.message}"))
            }
        }
    }

    // ------------------------------------------------------------------ refreshing

    private fun refresh() {
        val code = Models.code(prefs.language)
        val bigId = Models.big(code)
        val bigReady = Models.ready(this, bigId)
        val modelOk = Models.ready(this, code) || bigReady
        val micOk = hasPerm(Manifest.permission.RECORD_AUDIO)
        val running = NainaService.running

        // top bar and mic
        topStatus.text = if (running) L.t("● सुन रही है", "● Listening") else L.t("बंद", "Off")
        topStatus.setTextColor(if (running) GREEN else MUTED)
        micBtn.background = if (running) GradientDrawable(
            GradientDrawable.Orientation.TL_BR, intArrayOf(CYAN, PURPLE, PINK)
        ).also { it.shape = GradientDrawable.OVAL } else oval(SOFT).also { it.setStroke(dp(1), LINE) }
        micBtn.setTextColor(Color.WHITE)

        // empty page hint
        emptyHint.text = when {
            !micOk || !modelOk -> L.t("शुरू करने के लिए ऊपर बाईं ओर ☰ खोलिए, आवाज़ का मॉडल डाउनलोड कीजिए और अनुमतियाँ दीजिए।", "To begin, open ☰ at the top left, download the voice model and grant the permissions.")
            running -> L.t("सीधे बोलिए, \"नैना\" कहना ज़रूरी नहीं। रोकने के लिए \"सो जाओ\" कहिए।", "Just speak, no need to say \"Naina\". Say \"go to sleep\" to stop.")
            else -> L.t("नीचे 🎙 दबाकर नैना को चालू कीजिए, या यहीं लिखकर कहिए।", "Tap 🎙 below to switch Naina on, or type here.")
        }

        // side menu
        val sb = StringBuilder()
        sb.append(if (running) L.t("सेवा: चालू ✅", "Service: on ✅") else L.t("सेवा: बंद", "Service: off"))
        sb.append(L.t("\nआवाज़ का मॉडल: ", "\nVoice model: ")).append(if (modelOk) L.t("तैयार ✅", "ready ✅") else L.t("डाउनलोड नहीं हुआ ❌", "not downloaded ❌"))
        sb.append(L.t("\nस्क्रीन-कंट्रोल (Accessibility): ", "\nScreen control (Accessibility): ")).append(if (a11yEnabled()) L.t("चालू ✅", "on ✅") else L.t("बंद ❌", "off ❌"))
        sb.append(L.t("\nAI key (वैकल्पिक): ", "\nAI key (optional): ")).append(if (prefs.apiKey.isNotBlank()) L.t("डाली हुई ✅", "added ✅") else L.t("नहीं डाली", "not added"))
        statusView.text = sb.toString()

        langBtn.text = L.t("बोलने की भाषा: ", "Listening & speaking language: ") + if (prefs.language == "hi-IN") L.t("हिन्दी (बदलने के लिए दबाएँ)", "Hindi (tap to change)") else L.t("English (बदलने के लिए दबाएँ)", "English (tap to change)")
        providerBtn.text = L.t("AI कंपनी: ", "AI company: ") + (if (prefs.provider == "groq") L.t("Groq (मुफ़्त, तेज़)", "Groq (free, fast)") else "Google Gemini") +
            L.t(" - बदलने के लिए दबाएँ\nkey यहाँ मिलेगी: ", " - tap to change\nGet a key at: ") + Prefs.keyHelp(prefs.provider)

        uiLangBtn.text = L.t("ऐप की भाषा: ", "App language: ") + if (prefs.uiLang == "hi") L.t("हिन्दी (बदलने के लिए दबाएँ)", "Hindi (tap to change)") else L.t("English (बदलने के लिए दबाएँ)", "English (tap to change)")
        val smallReady = Models.ready(this, code)
        val dl = downloadingId
        val smallBusy = dl == code
        val bigBusy = dl == bigId
        val inUse = if (prefs.bigModel && bigReady) "big" else "small"

        // big model block
        when {
            bigBusy -> {
                bigView.text = L.t("डाउनलोड हो रहा है… $dlPercent% (${Models.sizeMb(bigId)} MB)", "Downloading… $dlPercent% (${Models.sizeMb(bigId)} MB)")
                bigBtn.isEnabled = false
                bigBtn.text = L.t("रुकिए…", "Please wait…")
            }
            bigReady -> {
                bigView.text = L.t("तगड़ा मॉडल तैयार है ✅", "Strong model ready ✅")
                bigBtn.isEnabled = dl == null
                bigBtn.text = L.t("तगड़ा मॉडल दोबारा डाउनलोड करो", "Download the strong model again")
            }
            else -> {
                bigView.text = (if (dlError != null && dlErrorId == bigId) "❌ $dlError\n" else "") +
                    L.t("डाउनलोड नहीं हुआ। साइज़ करीब ${Models.sizeMb(bigId)} MB है।", "Not downloaded. Size is about ${Models.sizeMb(bigId)} MB.")
                bigBtn.isEnabled = dl == null
                bigBtn.text = L.t("⬇ तगड़ा मॉडल डाउनलोड करो (${Models.sizeMb(bigId)} MB)", "⬇ Download strong model (${Models.sizeMb(bigId)} MB)")
            }
        }
        bigUseBtn.visibility = if (bigReady) View.VISIBLE else View.GONE
        bigUseBtn.text = L.t("सुनने के लिए इस्तेमाल: ", "Use for hearing: ") + (if (inUse == "big") L.t("तगड़ा मॉडल ✅ (छोटे पर जाने के लिए दबाएँ)", "strong model ✅ (tap to switch to small)") else L.t("छोटा मॉडल (तगड़े पर जाने के लिए दबाएँ)", "small model (tap to switch to strong)"))

        when {
            smallBusy -> {
                modelView.text = L.t("डाउनलोड हो रहा है… $dlPercent%", "Downloading… $dlPercent%")
                modelBtn.isEnabled = false
                modelBtn.text = L.t("रुकिए…", "Please wait…")
            }
            smallReady -> {
                modelView.text = L.t("मॉडल तैयार है, अब इंटरनेट के बिना भी सुनेगी।", "Model ready, she will now hear even without internet.")
                modelBtn.isEnabled = dl == null
                modelBtn.text = L.t("मॉडल दोबारा डाउनलोड करो", "Download the model again")
            }
            else -> {
                modelView.text = (if (dlError != null && dlErrorId == code) "❌ $dlError\n" else "") + L.t("मॉडल का साइज़ करीब ${Models.sizeMb(code)} MB है।", "The model is about ${Models.sizeMb(code)} MB.")
                modelBtn.isEnabled = dl == null
                modelBtn.text = L.t("⬇ मॉडल डाउनलोड करो (${Models.sizeMb(code)} MB)", "⬇ Download model (${Models.sizeMb(code)} MB)")
            }
        }
        for ((p, v) in rows) v.text = if (p.granted()) "✅" else "❌"
    }

    // ------------------------------------------------------------------ actions

    private fun downloadModel(id: String) {
        if (downloading) return
        downloadingId = id
        dlPercent = 0
        dlError = null
        dlErrorId = null
        refresh()
        thread {
            try {
                Models.download(this, id) { dlPercent = it }
            } catch (e: Exception) {
                dlError = e.message ?: e.toString()
                dlErrorId = id
            }
            downloadingId = null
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
            Toast.makeText(this, L.t("पहले API key डालिए", "Enter the API key first"), Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(this, L.t("जाँच रही हूँ…", "Testing…"), Toast.LENGTH_SHORT).show()
        val snapshot = Prefs(this)
        thread {
            val msg = try {
                "✅ " + Brain(snapshot).test()
            } catch (e: Exception) {
                "❌ " + (e.message ?: e.toString())
            }
            ui.post {
                AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle(L.t("API जाँच", "API test")).setMessage(msg).setPositiveButton(L.t("ठीक है", "OK"), null).show()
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
            Toast.makeText(this, L.t("पहले माइक की अनुमति दीजिए", "Grant the mic permission first"), Toast.LENGTH_LONG).show()
            openDrawer()
            return
        }
        if (!Models.ready(this, Models.active(this, prefs)) && !Models.ready(this, Models.code(prefs.language))) {
            Toast.makeText(this, L.t("पहले आवाज़ का मॉडल डाउनलोड कीजिए", "Download the voice model first"), Toast.LENGTH_LONG).show()
            openDrawer()
            return
        }
        ContextCompat.startForegroundService(this, Intent(this, NainaService::class.java).setAction(action))
        ui.postDelayed({ refresh() }, 400)
    }

    // ------------------------------------------------------------------ permissions

    private fun perms(): List<Perm> {
        val list = ArrayList<Perm>()
        list.add(runtimePerm(L.t("माइक", "Microphone"), L.t("आवाज़ सुनने के लिए (ज़रूरी)", "To hear your voice (required)"), Manifest.permission.RECORD_AUDIO, 1))
        if (Build.VERSION.SDK_INT >= 33) {
            list.add(runtimePerm(L.t("सूचनाएँ", "Notifications"), L.t("चालू होने की सूचना दिखाने के लिए", "To show the "Naina is on" notice"), Manifest.permission.POST_NOTIFICATIONS, 2))
        }
        list.add(runtimePerm(L.t("फ़ोन कॉल", "Phone calls"), L.t("कॉल करने के लिए", "To make calls"), Manifest.permission.CALL_PHONE, 3))
        list.add(runtimePerm("SMS", L.t("मैसेज भेजने के लिए", "To send messages"), Manifest.permission.SEND_SMS, 4))
        list.add(runtimePerm("Contacts", L.t("नाम से नंबर ढूँढने के लिए", "To find numbers by name"), Manifest.permission.READ_CONTACTS, 5))
        list.add(
            Perm(
                "Accessibility", L.t("स्क्रीन पढ़ने, टैप, टाइप और स्क्रोल के लिए (ज़रूरी)", "To read the screen, tap, type and scroll (required)"),
                { a11yEnabled() },
                {
                    Toast.makeText(this, L.t("लिस्ट में 'Naina' ढूँढकर चालू कीजिए", "Find 'Naina' in the list and switch it on"), Toast.LENGTH_LONG).show()
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            )
        )
        list.add(
            Perm(
                L.t("दूसरे ऐप्स के ऊपर", "Display over other apps"), L.t("नैना का तैरता लोगो दिखाने के लिए (खींचकर कहीं भी रखें, दबाकर बोलें)", "To show the floating Naina logo (drag it anywhere, tap to talk)"),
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
                L.t("बैटरी छूट", "Battery exemption"), L.t("बैकग्राउंड में बंद न हो इसके लिए", "So she is not stopped in the background"),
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
            L.t("यहाँ ऊपर ⋮ मेन्यू में 'Allow restricted settings' दबाइए, फिर Accessibility दोबारा खोलिए", "Tap 'Allow restricted settings' in the ⋮ menu at the top, then open Accessibility again"),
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
