package com.dubfa.ai

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private const val DEFAULT_API_URL = "https://YOUR_SERVER_HOST"

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    private val http = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private val worker = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme {
                    var video by remember { mutableStateOf<Uri?>(null) }
                    var apiUrl by remember { mutableStateOf(DEFAULT_API_URL) }
                    var message by remember { mutableStateOf("برای شروع، یک ویدئو انتخاب کنید.") }
                    var busy by remember { mutableStateOf(false) }
                    var downloadUrl by remember { mutableStateOf<String?>(null) }
                    val picker = rememberLauncherForActivityResult(
                        ActivityResultContracts.OpenDocument()
                    ) { uri ->
                        video = uri
                        downloadUrl = null
                        if (uri != null) {
                            try { contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
                        }
                        message = if (uri == null) "فایلی انتخاب نشد." else "ویدئو انتخاب شد."
                    }
                    Scaffold(topBar = {
                        CenterAlignedTopAppBar(title = { Text("DUBFA AI") })
                    }) { padding ->
                        Column(
                            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text("استودیوی دوبله هوشمند فارسی", style = MaterialTheme.typography.headlineSmall)
                            Text("ویدئو را بارگذاری کنید، وضعیت پردازش را ببینید و پس از آماده‌شدن خروجی MP4 را دریافت کنید.")
                            OutlinedTextField(
                                value = apiUrl,
                                onValueChange = { apiUrl = it },
                                label = { Text("آدرس سرور DUBFA") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            OutlinedButton(
                                onClick = { picker.launch(arrayOf("video/*")) },
                                enabled = !busy
                            ) { Text("انتخاب ویدئو از گوشی") }
                            Text(if (video == null) "فایلی انتخاب نشده" else "ویدئو انتخاب شده")
                            Text("حداکثر مدت هدف: ۲ ساعت  •  زبان خروجی: فارسی")
                            Text(message, color = MaterialTheme.colorScheme.secondary)
                            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Button(
                                onClick = {
                                    val selected = video
                                    val base = apiUrl.trim().trimEnd('/')
                                    if (selected == null) {
                                        message = "ابتدا یک ویدئو انتخاب کنید."
                                    } else if (!base.startsWith("https://") && !base.startsWith("http://")) {
                                        message = "آدرس سرور باید با http:// یا https:// شروع شود."
                                    } else if (base.contains("YOUR_SERVER_HOST")) {
                                        message = "ابتدا آدرس سرور واقعی خود را وارد کنید."
                                    } else {
                                        busy = true
                                        downloadUrl = null
                                        message = "در حال بارگذاری ویدئو..."
                                        worker.execute {
                                            try {
                                                val name = queryDisplayName(selected) ?: "video.mp4"
                                                val streamBody = object : RequestBody() {
                                                    override fun contentType() = "application/octet-stream".toMediaTypeOrNull()
                                                    override fun contentLength() = -1L
                                                    override fun writeTo(sink: BufferedSink) {
                                                        contentResolver.openInputStream(selected)?.use { input ->
                                                            val buffer = ByteArray(1024 * 1024)
                                                            while (true) {
                                                                val count = input.read(buffer)
                                                                if (count < 0) break
                                                                sink.write(buffer, 0, count)
                                                            }
                                                        } ?: throw IOException("فایل انتخاب‌شده قابل خواندن نیست")
                                                    }
                                                }
                                                val multipart = MultipartBody.Builder()
                                                    .setType(MultipartBody.FORM)
                                                    .addFormDataPart("file", name, streamBody)
                                                    .build()
                                                val upload = Request.Builder().url("$base/jobs").post(multipart).build()
                                                val jobId = http.newCall(upload).execute().use { response ->
                                                    if (!response.isSuccessful) throw IOException("خطای آپلود: HTTP ${response.code}")
                                                    JSONObject(response.body?.string() ?: "{}").getString("job_id")
                                                }
                                                runOnUiThread { message = "ویدئو دریافت شد؛ در صف پردازش قرار گرفت." }
                                                while (true) {
                                                    Thread.sleep(5000)
                                                    val statusRequest = Request.Builder().url("$base/jobs/$jobId").get().build()
                                                    val status = http.newCall(statusRequest).execute().use { response ->
                                                        if (!response.isSuccessful) throw IOException("خطای بررسی وضعیت: HTTP ${response.code}")
                                                        JSONObject(response.body?.string() ?: "{}")
                                                    }
                                                    val state = status.optString("status", "unknown")
                                                    val detail = status.optString("message", state)
                                                    runOnUiThread { message = "$detail  •  ${status.optInt("progress", 0)}٪" }
                                                    if (state == "completed") {
                                                        val path = status.getString("download_url")
                                                        runOnUiThread {
                                                            downloadUrl = if (path.startsWith("http")) path else "$base$path"
                                                            busy = false
                                                            message = "پردازش پایان یافت؛ خروجی آماده دانلود است."
                                                        }
                                                        break
                                                    }
                                                    if (state == "failed") throw IOException("پردازش انجام نشد: $detail")
                                                }
                                            } catch (e: Exception) {
                                                runOnUiThread {
                                                    busy = false
                                                    message = e.message ?: "خطای نامشخص در ارتباط با سرور"
                                                }
                                            }
                                        }
                                    }
                                },
                                enabled = video != null && !busy,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (busy) "در حال پردازش..." else "بارگذاری و شروع دوبله") }
                            if (downloadUrl != null) {
                                Button(onClick = { enqueueDownload(downloadUrl!!) }, modifier = Modifier.fillMaxWidth()) {
                                    Text("دانلود ویدئوی دوبله‌شده (MP4)")
                                }
                            }
                            Text(
                                "توجه: سرور باید راه‌اندازی شده باشد. موتور هوش مصنوعی دوبله هنوز جداگانه پیکربندی نشده است.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? =
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    private fun enqueueDownload(url: String) {
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("DUBFA AI - Persian Dub")
            .setDescription("Downloading dubbed video")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "DUBFA-dubbed.mp4")
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
        (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }
}
