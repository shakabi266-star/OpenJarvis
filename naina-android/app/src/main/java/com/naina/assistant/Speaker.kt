package com.naina.assistant

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Text-to-speech wrapper. speakBlocking() must NOT be called on the main thread. */
class Speaker(ctx: Context, private val langTag: String) {
    private var tts: TextToSpeech? = null

    @Volatile
    private var ready = false
    private val latches = ConcurrentHashMap<String, CountDownLatch>()

    init {
        tts = TextToSpeech(ctx.applicationContext) { status ->
            val t = tts
            if (status == TextToSpeech.SUCCESS && t != null) {
                var r = t.setLanguage(Locale.forLanguageTag(langTag))
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    t.setLanguage(Locale.ENGLISH)
                }
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}

                    override fun onDone(utteranceId: String?) {
                        utteranceId?.let { latches.remove(it)?.countDown() }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        utteranceId?.let { latches.remove(it)?.countDown() }
                    }
                })
                ready = true
            }
        }
    }

    fun speakBlocking(text: String) {
        if (text.isBlank()) return
        var waited = 0
        while (!ready && waited < 3000) {
            Thread.sleep(100)
            waited += 100
        }
        val t = tts ?: return
        if (!ready) return
        val id = UUID.randomUUID().toString()
        val latch = CountDownLatch(1)
        latches[id] = latch
        t.speak(text.take(3000), TextToSpeech.QUEUE_FLUSH, null, id)
        latch.await(60, TimeUnit.SECONDS)
        latches.remove(id)
    }

    fun stop() {
        tts?.stop()
        latches.values.forEach { it.countDown() }
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
    }
}
