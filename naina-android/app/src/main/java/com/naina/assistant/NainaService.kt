package com.naina.assistant

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

/**
 * Foreground service. Keeps ONE microphone stream open, hears you offline, understands the
 * everyday commands locally and only asks the AI (API) for things it cannot work out itself.
 */
class NainaService : Service() {

    companion object {
        const val ACTION_START = "com.naina.assistant.START"
        const val ACTION_LISTEN_ONCE = "com.naina.assistant.LISTEN_ONCE"
        const val ACTION_STOP = "com.naina.assistant.STOP"
        const val ACTION_CANCEL = "com.naina.assistant.CANCEL"
        private const val CHANNEL = "naina"
        private const val NOTIF_ID = 1

        /** After the wake word or a command, Naina keeps listening this long without needing "Naina" again. */
        private const val ACTIVE_WINDOW_MS = 12000L

        @Volatile
        var running = false
    }

    private val main = Handler(Looper.getMainLooper())
    private var worker = Executors.newSingleThreadExecutor()
    private lateinit var prefs: Prefs
    private lateinit var speaker: Speaker
    private lateinit var agent: Agent
    private lateinit var phone: PhoneController
    private var voice: VoiceEngine? = null
    private var bubble: BubbleOverlay? = null
    private val toIdle = Runnable { bubble?.setState(BubbleOverlay.State.IDLE) }

    @Volatile
    private var busy = false

    @Volatile
    private var activeUntil = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START, ACTION_LISTEN_ONCE -> {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    NainaLog.add("माइक की अनुमति नहीं है - पहले Naina ऐप में दें")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startAsForeground("सुन रही हूँ… \"नैना\" बोलिए")
                if (!running) boot()
                if (intent?.action == ACTION_LISTEN_ONCE && running) listenNow()
            }
            ACTION_CANCEL -> {
                if (running) {
                    agent.cancelled = true
                    speaker.stop()
                }
            }
            ACTION_STOP -> shutdown()
            else -> if (!running) stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    // ------------------------------------------------------------ lifecycle

    private fun boot() {
        prefs = Prefs(this)
        val code = Models.code(prefs.language)
        if (!Models.ready(this, code)) {
            NainaLog.add("आवाज़ का मॉडल डाउनलोड नहीं हुआ - Naina ऐप में 'मॉडल डाउनलोड करो' दबाइए")
            stopSelf()
            return
        }
        if (worker.isShutdown) worker = Executors.newSingleThreadExecutor()
        speaker = Speaker(this, prefs.language)
        phone = PhoneController(this)
        agent = Agent(Brain(prefs), phone)
        busy = false
        activeUntil = 0L
        running = true

        voice = VoiceEngine(
            Models.dir(this, code).absolutePath,
            onText = { text -> main.post { onHeard(text) } },
            onState = { s ->
                if (s == "READY") NainaLog.add("तैयार हूँ - \"नैना\" बोलिए")
                else NainaLog.add(s)
            }
        ).also { it.start() }

        val b = BubbleOverlay(this, prefs) { main.post { if (running && !busy) listenNow() } }
        bubble = b
        if (!b.show()) NainaLog.add("तैरता लोगो नहीं दिखा - ऐप में 'दूसरे ऐप्स के ऊपर' अनुमति दीजिए")
    }

    private fun shutdown() {
        val wasRunning = running
        running = false
        main.removeCallbacksAndMessages(null)
        voice?.stop()
        voice = null
        bubble?.hide()
        bubble = null
        if (this::agent.isInitialized) {
            agent.cancelled = true
            speaker.shutdown()
        }
        if (wasRunning) NainaLog.add("Naina बंद")
        worker.shutdownNow()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startAsForeground(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Naina", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val cancel = PendingIntent.getService(
            this, 1, Intent(this, NainaService::class.java).setAction(ACTION_CANCEL), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 2, Intent(this, NainaService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        @Suppress("DEPRECATION")
        val n = Notification.Builder(this, CHANNEL)
            .setContentTitle("Naina")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, "काम रोको", cancel)
            .addAction(0, "बंद करो", stop)
            .build()
        ServiceCompat.startForeground(this, NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
    }

    // ------------------------------------------------------------ hearing

    private fun beep() {
        try {
            ToneGenerator(AudioManager.STREAM_MUSIC, 60).startTone(ToneGenerator.TONE_PROP_ACK, 120)
        } catch (_: Exception) {
        }
    }

    /** Naina is now ready for a command (after "Naina" or a tap on the logo). */
    private fun listenNow() {
        activeUntil = SystemClock.elapsedRealtime() + ACTIVE_WINDOW_MS
        NainaLog.add("बोलिए, मैं सुन रही हूँ")
        beep()
        setListening()
    }

    private fun setListening() {
        bubble?.setState(BubbleOverlay.State.LISTENING)
        main.removeCallbacks(toIdle)
        main.postDelayed(toIdle, ACTIVE_WINDOW_MS)
    }

    /** Runs on the main thread with each finished sentence the recogniser heard. */
    private fun onHeard(text: String) {
        if (!running) return
        val t = text.trim()
        if (t.length < 2) return

        // While a task is running, only "stop"/"रुको" is accepted.
        if (busy) {
            val p = CommandParser.parse(t)
            if (p != null && p.cancel) {
                agent.cancelled = true
                speaker.stop()
            }
            return
        }

        val now = SystemClock.elapsedRealtime()
        val awake = !prefs.wakeWord || now < activeUntil
        val afterWake = WakeWord.extract(t)

        val cmd: String = when {
            afterWake != null -> afterWake
            awake -> t
            else -> return // not for me
        }

        if (cmd.isBlank()) {
            // only the name was said
            listenNow()
            return
        }
        handle(cmd)
    }

    // ------------------------------------------------------------ doing things

    private fun handle(cmd: String) {
        busy = true
        voice?.pause()
        NainaLog.add("आप: $cmd")
        val speak: (String) -> Unit = { say ->
            NainaLog.add("नैना: $say")
            bubble?.setState(BubbleOverlay.State.SPEAKING)
            speaker.speakBlocking(say)
        }
        worker.execute {
            try {
                agent.cancelled = false
                val local = CommandParser.parse(cmd)
                when {
                    local != null -> runLocal(local, speak)
                    prefs.apiKey.isNotBlank() -> agent.run(cmd, speak)
                    else -> speak("यह मुझे समझ नहीं आया। ऐप में API key डालेंगे तो मैं और काम कर पाऊँगी।")
                }
            } catch (e: Exception) {
                NainaLog.add("गड़बड़: ${e.message}")
            }
            main.post {
                busy = false
                if (running) {
                    activeUntil = SystemClock.elapsedRealtime() + ACTIVE_WINDOW_MS
                    voice?.resume()
                    setListening()
                }
            }
        }
    }

    private fun runLocal(r: CommandParser.Result, speak: (String) -> Unit) {
        if (r.cancel) {
            speak(r.say)
            return
        }
        var firstResult = ""
        var failed: String? = null
        for ((i, a) in r.actions.withIndex()) {
            val res = phone.execute(a)
            NainaLog.add("• ${a.optString("type")}: $res")
            if (i == 0) firstResult = res
            if (!res.startsWith("ok") && !r.speakResult && failed == null) failed = res
            if (i < r.actions.size - 1) Thread.sleep(700)
        }
        val say = when {
            failed != null -> failureText(failed)
            r.speakResult -> r.say.replace("%s", firstResult.removePrefix("ok").trim())
            else -> r.say
        }
        speak(say)
    }

    private fun failureText(res: String): String = when {
        res.contains("Accessibility") -> "पहले Naina ऐप में Accessibility चालू कीजिए"
        res.contains("अनुमति") -> res
        res.contains("app not found") -> "यह ऐप मुझे फ़ोन में नहीं मिला"
        res.contains("contact not found") -> "यह नाम contacts में नहीं मिला"
        res.contains("not found") -> "स्क्रीन पर यह नहीं दिखा"
        else -> "यह काम नहीं हो पाया"
    }
}
