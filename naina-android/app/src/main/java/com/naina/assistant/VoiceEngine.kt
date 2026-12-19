package com.naina.assistant

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import org.json.JSONObject
import org.vosk.LogLevel
import org.vosk.LibVosk
import org.vosk.Model
import org.vosk.Recognizer

/**
 * ONE continuous microphone stream fed straight into an offline recogniser.
 * Unlike Android's SpeechRecognizer it is never stopped and restarted, so there are no
 * start/stop beeps and no gaps where your words are missed.
 */
class VoiceEngine(
    private val modelPath: String,
    private val onText: (String, ShortArray) -> Unit,
    private val onState: (String) -> Unit
) {
    @Volatile
    private var paused = false

    @Volatile
    private var stopped = false

    @Volatile
    private var needReset = false
    private var thread: Thread? = null

    fun start() {
        thread = Thread { loop() }.also {
            it.isDaemon = true
            it.name = "naina-voice"
            it.start()
        }
    }

    /** Ignore the microphone (while Naina is talking, so she does not hear herself). */
    fun pause() {
        paused = true
    }

    fun resume() {
        needReset = true
        paused = false
    }

    fun stop() {
        stopped = true
        try {
            thread?.join(2000)
        } catch (_: InterruptedException) {
        }
    }

    private fun loop() {
        var model: Model? = null
        var rec: Recognizer? = null
        var ar: AudioRecord? = null
        try {
            LibVosk.setLogLevel(LogLevel.WARNINGS)
            onState("आवाज़ का मॉडल लोड हो रहा है…")
            model = Model(modelPath)
            rec = Recognizer(model, SAMPLE_RATE)

            val min = AudioRecord.getMinBufferSize(
                SAMPLE_RATE.toInt(), AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            ar = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE.toInt(),
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 32000) * 2
            )
            if (ar.state != AudioRecord.STATE_INITIALIZED) {
                onState("माइक शुरू नहीं हो पाया - अनुमति या दूसरा ऐप माइक इस्तेमाल कर रहा है")
                return
            }
            ar.startRecording()
            onState("READY")

            val buf = ShortArray(1600) // 100 ms
            val utt = ArrayList<ShortArray>() // audio of the sentence being spoken (plus a little lead-in)
            var inSpeech = false
            while (!stopped) {
                val n = ar.read(buf, 0, buf.size)
                if (n <= 0) continue
                if (paused) {
                    utt.clear()
                    inSpeech = false
                    continue
                }
                if (needReset) {
                    rec.reset()
                    utt.clear()
                    inSpeech = false
                    needReset = false
                }
                utt.add(buf.copyOf(n))
                if (rec.acceptWaveForm(buf, n)) {
                    val text = JSONObject(rec.result).optString("text", "").trim()
                    if (text.isNotEmpty()) {
                        val total = utt.sumOf { it.size }
                        val pcm = ShortArray(total)
                        var o = 0
                        for (c in utt) { System.arraycopy(c, 0, pcm, o, c.size); o += c.size }
                        onText(text, pcm)
                    }
                    utt.clear()
                    inSpeech = false
                } else {
                    if (!inSpeech) {
                        val partial = JSONObject(rec.partialResult).optString("partial", "")
                        if (partial.isNotEmpty()) inSpeech = true
                    }
                    // keep only 0.6 s of silence before speech starts; cap one sentence at 25 s
                    if (!inSpeech) while (utt.size > 6) utt.removeAt(0)
                    if (utt.size > 250) utt.removeAt(0)
                }
            }
        } catch (e: Throwable) {
            onState("आवाज़ इंजन की गड़बड़: ${e.message}")
        } finally {
            try {
                ar?.stop()
            } catch (_: Exception) {
            }
            ar?.release()
            try {
                rec?.close()
            } catch (_: Exception) {
            }
            try {
                model?.close()
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        const val SAMPLE_RATE = 16000f
    }
}
