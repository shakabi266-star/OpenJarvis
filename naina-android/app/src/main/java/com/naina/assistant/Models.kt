package com.naina.assistant

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/** Downloads the offline Vosk speech model once; after that Naina hears you without internet. */
object Models {

    fun code(langTag: String) = if (langTag.startsWith("hi")) "hi" else "en"

    /** Id of the big, much more accurate model for a language, e.g. "hi-big". */
    fun big(code: String) = "$code-big"

    fun isBig(id: String) = id.endsWith("-big")

    fun url(code: String) = when (code) {
        "hi" -> "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip"
        "hi-big" -> "https://alphacephei.com/vosk/models/vosk-model-hi-0.22.zip"
        "en-big" -> "https://alphacephei.com/vosk/models/vosk-model-en-in-0.5.zip"
        else -> "https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip"
    }

    fun sizeMb(code: String) = when (code) {
        "hi" -> 42
        "hi-big" -> 1500
        "en-big" -> 1000
        else -> 36
    }

    /** The model Naina listens with: the big one if you chose it and it is installed, else the small one. */
    fun active(ctx: Context, prefs: Prefs): String {
        val code = code(prefs.language)
        return if (prefs.bigModel && ready(ctx, big(code))) big(code) else code
    }

    fun dir(ctx: Context, code: String) = File(ctx.filesDir, "vosk-$code")

    fun ready(ctx: Context, code: String) = File(dir(ctx, code), "am/final.mdl").exists()

    /** Blocking. Call from a background thread. Throws on failure. */
    fun download(ctx: Context, code: String, onProgress: (Int) -> Unit) {
        val need = sizeMb(code) * 2L * 1024 * 1024 + 200L * 1024 * 1024
        if (ctx.filesDir.usableSpace < need) {
            throw RuntimeException("फ़ोन में जगह कम है, कम से कम ${need / 1024 / 1024} MB खाली चाहिए")
        }
        val zip = File(ctx.filesDir, "vosk-$code.zip")
        val tmp = File(ctx.filesDir, "vosk-$code.tmp")
        tmp.deleteRecursively()
        zip.delete()

        val conn = URL(url(code)).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 20000
            conn.readTimeout = 60000
            conn.instanceFollowRedirects = true
            if (conn.responseCode !in 200..299) throw RuntimeException("मॉडल डाउनलोड नहीं हुआ (HTTP ${conn.responseCode})")
            val total = conn.contentLengthLong
            var done = 0L
            var lastPct = -1
            conn.inputStream.use { input ->
                zip.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val pct = (done * 90 / total).toInt()
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }

        onProgress(92)
        unzip(zip, tmp)
        zip.delete()
        if (!File(tmp, "am/final.mdl").exists()) {
            tmp.deleteRecursively()
            throw RuntimeException("मॉडल फ़ाइल अधूरी है, दोबारा डाउनलोड कीजिए")
        }
        val target = dir(ctx, code)
        target.deleteRecursively()
        if (!tmp.renameTo(target)) throw RuntimeException("मॉडल सेव नहीं हो पाया")
        onProgress(100)
    }

    /** Extracts the zip and drops its single top-level folder. */
    private fun unzip(zip: File, dest: File) {
        dest.mkdirs()
        val destPath = dest.canonicalPath
        ZipInputStream(zip.inputStream().buffered()).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                val name = e.name.substringAfter('/', "")
                if (name.isEmpty()) continue
                val f = File(dest, name)
                if (!f.canonicalPath.startsWith(destPath + File.separator)) continue // zip-slip guard
                if (e.isDirectory) {
                    f.mkdirs()
                } else {
                    f.parentFile?.mkdirs()
                    f.outputStream().use { zin.copyTo(it) }
                }
            }
        }
    }
}
