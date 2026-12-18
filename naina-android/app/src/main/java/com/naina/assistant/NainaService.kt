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
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

/**
 * Foreground service: listens for "Naina", runs the command through the AI agent and speaks the reply.
 * The mic is only used while this service is running and the persistent notification is showing.
 */
class NainaService : Service() {

    companion object {
        const val ACTION_START = "com.naina.assistant.START"
        const val ACTION_LISTEN_ONCE = "com.naina.assistant.LISTEN_ONCE"
        const val ACTION_STOP = "com.naina.assistant.STOP"
        const val ACTION_CANCEL = "com.naina.assistant.CANCEL"
        private const val CHANNEL = "naina"
        private const val NOTIF_ID = 1

        @Volatile
        var running = false
    }

    private enum class Mode { IDLE, WAKE, COMMAND, BUSY }

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var prefs: Prefs
    private lateinit var speaker: Speaker
    private lateinit var agent: Agent
    private var recognizer: SpeechRecognizer? = null

    @Volatile
    private var mode = Mode.IDLE

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        when (action) {
            ACTION_START, ACTION_LISTEN_ONCE -> {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    NainaLog.add("माइक की अनुमति नहीं है - पहले Naina ऐप में दें")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startAsForeground("सुन रही हूँ… \"नैना\" बोलिए")
                if (!this::agent.isInitialized) {
                    prefs = Prefs(this)
                    speaker = Speaker(this, prefs.language)
                    agent = Agent(Brain(prefs), PhoneController(this))
                    NainaLog.add("Naina चालू")
                }
                running = true
                if (action == ACTION_LISTEN_ONCE) {
                    mode = Mode.COMMAND
                } else {
                    mode = if (prefs.wakeWord) Mode.WAKE else Mode.IDLE
                }
                startListening()
            }
            ACTION_CANCEL -> {
                if (running) {
                    agent.cancelled = true
                    speaker.stop()
                }
            }
            ACTION_STOP -> {
                shutdown()
            }
            else -> {
                if (!running) stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    // ------------------------------------------------------------ lifecycle

    private fun shutdown() {
        val wasRunning = running
        running = false
        mode = Mode.IDLE
        main.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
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

    // ------------------------------------------------------------ listening

    private fun startListening() {
        main.post {
            if (!running || mode == Mode.BUSY || mode == Mode.IDLE) return@post
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                NainaLog.add("इस फ़ोन में speech recognition (Google app) नहीं मिला")
                return@post
            }
            recognizer?.destroy()
            val r = SpeechRecognizer.createSpeechRecognizer(this)
            r.setRecognitionListener(listener)
            recognizer = r
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, prefs.language)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            r.startListening(i)
        }
    }

    private fun restartListening(delayMs: Long) {
        main.postDelayed({ startListening() }, delayMs)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onError(error: Int) {
            handleError(error)
        }

        override fun onResults(results: Bundle?) {
            val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: arrayListOf()
            handleResults(list)
        }
    }

    private fun idleMode(): Mode = if (prefs.wakeWord) Mode.WAKE else Mode.IDLE

    private fun handleError(error: Int) {
        if (!running || mode == Mode.BUSY) return
        when (error) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                NainaLog.add("माइक की अनुमति नहीं है")
                shutdown()
            }
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> restartListening(1200)
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                if (mode == Mode.COMMAND) mode = idleMode()
                if (mode == Mode.WAKE) restartListening(200)
            }
            else -> restartListening(1500)
        }
    }

    private fun handleResults(list: List<String>) {
        if (!running) return
        val texts = list.map { it.trim() }.filter { it.isNotEmpty() }
        if (texts.isEmpty()) {
            restartListening(200)
            return
        }
        when (mode) {
            Mode.WAKE -> {
                for (t in texts) {
                    val cmd = WakeWord.extract(t) ?: continue
                    if (cmd.isBlank()) prompt() else runCommand(cmd)
                    return
                }
                restartListening(100)
            }
            Mode.COMMAND -> {
                val t = texts[0]
                val stripped = WakeWord.extract(t)?.takeIf { it.isNotBlank() }
                runCommand(stripped ?: t)
            }
            else -> {}
        }
    }

    // ------------------------------------------------------------ doing things

    private fun prompt() {
        mode = Mode.BUSY
        recognizer?.cancel()
        worker.execute {
            speaker.speakBlocking("जी, बोलिए")
            main.post {
                if (running) {
                    mode = Mode.COMMAND
                    startListening()
                }
            }
        }
    }

    private fun runCommand(cmd: String) {
        mode = Mode.BUSY
        recognizer?.cancel()
        NainaLog.add("आप: $cmd")
        worker.execute {
            try {
                agent.run(cmd) { say ->
                    NainaLog.add("नैना: $say")
                    speaker.speakBlocking(say)
                }
            } catch (e: Exception) {
                NainaLog.add("गड़बड़: ${e.message}")
            }
            main.post {
                if (running) {
                    mode = idleMode()
                    if (mode == Mode.WAKE) startListening()
                }
            }
        }
    }
}
