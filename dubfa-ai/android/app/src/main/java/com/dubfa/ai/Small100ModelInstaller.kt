package com.dubfa.ai

import android.os.StatFs
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Explicit, resumable first-run installer for SMaLL-100.
 * Downloads are pinned to an immutable Hugging Face commit; inference itself is offline.
 * Invoke from a worker thread and surface progress to the user.
 */
class Small100ModelInstaller(
    private val modelDirectory: File,
    private val onProgress: (String, Long, Long) -> Unit = { _, _, _ -> }
) {
    companion object {
        const val REVISION = "a0d8498bbf489866eeff5e53b53f6997d2b299db"
        private const val BASE = "https://huggingface.co/casawolice/small100-onnx/resolve/$REVISION/"
        private const val MIN_FREE_BYTES = 1_500_000_000L
        private val FILES = listOf(
            ModelFile("onnx/encoder_model.onnx", "encoder_model.onnx", 280_000_000L),
            ModelFile("onnx/decoder_model_merged.onnx", "decoder_model_merged.onnx", 310_000_000L),
            ModelFile("tokenizer.json", "tokenizer.json", 5_000_000L),
            ModelFile("lang_tokens.json", "lang_tokens.json", 100L)
        )
    }

    private data class ModelFile(val remote: String, val local: String, val minimumBytes: Long)

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    fun isInstalled(): Boolean {
        return try {
            File(modelDirectory, ".small100-installed").readText() == REVISION &&
                FILES.all { spec ->
                    File(modelDirectory, spec.local).let { file ->
                        file.isFile && file.length() >= spec.minimumBytes
                    }
                } && readLanguageTokenIds().containsKey("fa")
        } catch (_: Exception) {
            false
        }
    }

    @Throws(IOException::class)
    fun install() {
        modelDirectory.mkdirs()
        val available = StatFs(modelDirectory.absolutePath).availableBytes
        if (available < MIN_FREE_BYTES) {
            throw IOException("برای نصب مدل حداقل ۱٫۵ گیگابایت فضای خالی لازم است.")
        }
        for (spec in FILES) download(spec)
        val languages = readLanguageTokenIds()
        if (!languages.containsKey("fa") || !languages.containsKey("en")) {
            throw IOException("فایل زبان‌های مدل معتبر نیست یا فارسی/انگلیسی را ندارد.")
        }
        File(modelDirectory, ".small100-installed").writeText(REVISION)
    }

    fun readLanguageTokenIds(): Map<String, Long> {
        val file = File(modelDirectory, "lang_tokens.json")
        if (!file.isFile) throw IOException("فایل lang_tokens.json پیدا نشد.")
        val root = JSONObject(file.readText())
        val map = root.optJSONObject("lang_to_id")
            ?: throw IOException("ساختار lang_tokens.json ناشناخته است.")
        val result = LinkedHashMap<String, Long>()
        val keys = map.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            result[key] = map.getLong(key)
        }
        return result
    }

    private fun download(spec: ModelFile) {
        val destination = File(modelDirectory, spec.local)
        if (destination.isFile && destination.length() >= spec.minimumBytes) {
            onProgress(spec.local, destination.length(), destination.length())
            return
        }
        val partial = File(modelDirectory, spec.local + ".part")
        partial.parentFile?.mkdirs()
        var offset = partial.length()
        var totalExpectedSize = -1L
        val requestBuilder = Request.Builder()
            .url(BASE + spec.remote)
            .header("User-Agent", "DUBFA-AI-Android")
        if (offset > 0) requestBuilder.header("Range", "bytes=$offset-")
        client.newCall(requestBuilder.get().build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("دانلود ${spec.local} ناموفق بود: HTTP ${response.code}")
            val body = response.body ?: throw IOException("پاسخ دانلود خالی است: ${spec.local}")
            val append = offset > 0 && response.code == 206
            if (append) {
                val rangeStart = response.header("Content-Range")?.substringAfter("bytes ", "")?.substringBefore("-")?.toLongOrNull()
                if (rangeStart != offset) throw IOException("سرور ادامهٔ فایل را از نقطهٔ درستی نفرستاد.")
            }
            if (offset > 0 && response.code != 206) {
                // Server ignored Range; restart cleanly instead of corrupting the partial file.
                partial.delete()
                offset = 0
            }
            val total = if (append) {
                val range = response.header("Content-Range")
                val full = range?.substringAfterLast('/')?.toLongOrNull()
                full ?: (offset + body.contentLength().coerceAtLeast(0L))
            } else body.contentLength()
            totalExpectedSize = total
            FileOutputStream(partial, append).use { output ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(1024 * 1024)
                    var written = offset
                    var lastReported = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        written += count
                        if (written - lastReported >= 2L * 1024 * 1024 || (total > 0 && written == total)) {
                            onProgress(spec.local, written, total)
                            lastReported = written
                        }
                    }
                    output.fd.sync()
                }
            }
        }
        if (!partial.isFile || partial.length() < spec.minimumBytes ||
            (totalExpectedSize > 0 && partial.length() != totalExpectedSize)) {
            throw IOException("فایل ${spec.local} ناقص است؛ اجرای بعدی دانلود را از ادامهٔ فایل پی می‌گیرد.")
        }
        if (destination.exists()) destination.delete()
        if (!partial.renameTo(destination)) throw IOException("ثبت فایل کامل‌شده ناموفق بود: ${spec.local}")
    }
}
