package com.dubfa.ai

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Downloads the pinned multilingual Whisper Small Q5_1 model and verifies its SHA-1. */
class WhisperSmallModelInstaller(private val target: File) {
    companion object {
        private const val REVISION = "0b364b566045a405be7225ee1e415a073e04da77"
        private const val SHA1 = "6fe57ddcfdd1c6b07cdcc73aaf620810ce5fc771"
        private const val MIN_BYTES = 180L * 1024L * 1024L
        private const val MODEL_URL = "https://huggingface.co/ggerganov/whisper.cpp/resolve/$REVISION/ggml-small-q5_1.bin"
    }

    fun isInstalled(): Boolean =
        target.isFile && target.length() >= MIN_BYTES && sha1(target) == SHA1

    fun install(progress: (Long, Long) -> Unit = { _, _ -> }) {
        if (isInstalled()) return
        val parent = target.parentFile ?: throw IllegalStateException("مسیر ذخیره‌سازی مدل معتبر نیست.")
        if (!parent.exists() && !parent.mkdirs()) throw IllegalStateException("ساخت پوشهٔ مدل ناموفق بود.")
        if (parent.usableSpace < 450L * 1024L * 1024L) {
            throw IllegalStateException("برای دریافت و بررسی مدل، حداقل ۴۵۰ مگابایت فضای خالی لازم است.")
        }
        val part = File(parent, target.name + ".part")
        if (part.exists()) part.delete()
        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 60000
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", "DUBFA-AI-Android")
        }
        try {
            connection.connect()
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("سرور مدل پاسخ ${connection.responseCode} داد.")
            }
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                part.outputStream().buffered().use { output ->
                    val buffer = ByteArray(1024 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        done += n
                        progress(done, total)
                    }
                }
            }
            if (part.length() < MIN_BYTES) throw IllegalStateException("فایل مدل ناقص دریافت شده است.")
            if (sha1(part) != SHA1) throw IllegalStateException("صحت‌سنجی مدل ناموفق بود؛ فایل دریافت‌شده معتبر نیست.")
            if (target.exists() && !target.delete()) throw IllegalStateException("جایگزینی فایل مدل ناموفق بود.")
            if (!part.renameTo(target)) throw IllegalStateException("ذخیرهٔ نهایی مدل ناموفق بود.")
        } finally {
            connection.disconnect()
            if (part.exists()) part.delete()
        }
    }

    private fun sha1(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}