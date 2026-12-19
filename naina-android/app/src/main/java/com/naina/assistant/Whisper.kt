package com.naina.assistant

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Online speech recognition with Groq's Whisper (large-v3-turbo). Far more accurate for Hindi than the
 * small offline model. Only the few seconds of the sentence just spoken are sent, and only while Naina is awake.
 * Blocking: call from a background thread. Returns null on any problem so the caller can use the offline text.
 */
object Whisper {
    private const val URL_API = "https://api.groq.com/openai/v1/audio/transcriptions"
    private const val MODEL = "whisper-large-v3-turbo"
    private const val HINT = "नैना, फ़ोन, ऐप खोलो, कॉल करो, अलार्म, टाइमर, टॉर्च, वॉल्यूम, व्हाट्सऐप, यूट्यूब, इंस्टाग्राम, क्रोम"

    fun transcribe(pcm: ShortArray, key: String, language: String): String? {
        if (pcm.size < 3200 || key.isBlank()) return null
        val boundary = "naina" + System.nanoTime()
        val conn = URL(URL_API).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 8000
            conn.readTimeout = 15000
            conn.doOutput = true
            conn.setRequestProperty("Authorization", "Bearer $key")
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            val out = ByteArrayOutputStream()
            fun field(name: String, value: String) {
                out.write(("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n").toByteArray())
            }
            field("model", MODEL)
            field("language", if (language.startsWith("hi")) "hi" else "en")
            field("temperature", "0")
            field("response_format", "json")
            field("prompt", HINT)
            out.write(
                ("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.wav\"\r\n" +
                    "Content-Type: audio/wav\r\n\r\n").toByteArray()
            )
            out.write(wav(pcm))
            out.write("\r\n--$boundary--\r\n".toByteArray())
            conn.outputStream.use { it.write(out.toByteArray()) }
            if (conn.responseCode !in 200..299) return null
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            JSONObject(text).optString("text", "").trim().ifEmpty { null }
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun wav(pcm: ShortArray): ByteArray {
        val dataLen = pcm.size * 2
        val b = ByteArrayOutputStream(44 + dataLen)
        fun i32(v: Int) { b.write(v and 255); b.write(v shr 8 and 255); b.write(v shr 16 and 255); b.write(v shr 24 and 255) }
        fun i16(v: Int) { b.write(v and 255); b.write(v shr 8 and 255) }
        b.write("RIFF".toByteArray()); i32(36 + dataLen); b.write("WAVEfmt ".toByteArray())
        i32(16); i16(1); i16(1); i32(16000); i32(32000); i16(2); i16(16)
        b.write("data".toByteArray()); i32(dataLen)
        for (s in pcm) i16(s.toInt())
        return b.toByteArray()
    }
}
