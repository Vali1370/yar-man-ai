package com.dubfa.ai

import android.app.ActivityManager
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import java.io.File
import com.oncillaai.tinyava.engine.TinyAvaEngine
import com.oncillaai.tinyava.data.SettingsState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import java.util.Locale

private data class DeviceReport(
    val androidVersion: String,
    val totalRamGb: String,
    val freeStorageGb: String,
    val abi: String,
    val recommendation: String
)

private data class VideoReport(
    val name: String,
    val durationSeconds: Long?,
    val sizeBytes: Long?
)

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val device = inspectDevice()
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme {
                    var selectedVideo by remember { mutableStateOf<Uri?>(null) }
                    var videoReport by remember { mutableStateOf<VideoReport?>(null) }
                    var status by remember { mutableStateOf("برای شروع، یک کلیپ کوتاه انتخاب کنید.") }
                    var inspecting by remember { mutableStateOf(false) }
                    var ttsText by remember { mutableStateOf("سلام! این یک آزمایش صداسازی فارسی است.") }
                    var ttsStatus by remember { mutableStateOf("برای آزمایش موتور صدا، یک جمله فارسی وارد کن.") }
                    var ttsBusy by remember { mutableStateOf(false) }
                    var generatedWav by remember { mutableStateOf<File?>(null) }
                    val saveWavLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.CreateDocument("audio/wav")
                    ) { destination ->
                        val source = generatedWav
                        if (destination != null && source != null) {
                            try {
                                contentResolver.openOutputStream(destination)?.use { output ->
                                    source.inputStream().use { input -> input.copyTo(output) }
                                }
                                ttsStatus = "فایل WAV ذخیره شد."
                            } catch (e: Exception) {
                                ttsStatus = "ذخیره فایل ناموفق بود: " + (e.message ?: "خطای ناشناخته")
                            }
                        }
                    }

                    val picker = rememberLauncherForActivityResult(
                        ActivityResultContracts.OpenDocument()
                    ) { uri ->
                        if (uri != null) {
                            selectedVideo = uri
                            videoReport = null
                            status = "در حال بررسی فایل روی گوشی..."
                            inspecting = true
                            try {
                                contentResolver.takePersistableUriPermission(
                                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                            } catch (_: Exception) { }
                            Thread {
                                val report = inspectVideo(uri)
                                runOnUiThread {
                                    videoReport = report
                                    inspecting = false
                                    status = if (report.durationSeconds != null && report.durationSeconds <= 60) {
                                        "کلیپ برای مرحله آزمایشی اولیه مناسب است."
                                    } else {
                                        "برای آزمایش اول، کلیپی حداکثر ۶۰ ثانیه‌ای انتخاب کن."
                                    }
                                }
                            }.start()
                        } else {
                            status = "فایلی انتخاب نشد."
                        }
                    }

                    Scaffold(topBar = {
                        CenterAlignedTopAppBar(title = { Text("DUBFA AI • نسخه آفلاین") })
                    }) { padding ->
                        Column(
                            modifier = Modifier.fillMaxSize().padding(padding)
                                .verticalScroll(rememberScrollState()).padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text("آزمایش سازگاری روی POCO F4", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                "این نسخه هنوز موتور دوبله را اجرا نمی‌کند. فعلاً مشخصات گوشی و فایل ویدئو را بدون آپلود به سرور بررسی می‌کند.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            ElevatedCard {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("وضعیت دستگاه", style = MaterialTheme.typography.titleMedium)
                                    InfoLine("سیستم‌عامل", device.androidVersion)
                                    InfoLine("رم کل قابل مشاهده", device.totalRamGb)
                                    InfoLine("فضای خالی", device.freeStorageGb)
                                    InfoLine("معماری پردازنده", device.abi)
                                    Text(device.recommendation, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            OutlinedButton(
                                onClick = { picker.launch(arrayOf("video/*")) },
                                enabled = !inspecting,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("انتخاب کلیپ آزمایشی") }

                            if (inspecting) LinearProgressIndicator(Modifier.fillMaxWidth())
                            videoReport?.let { report ->
                                ElevatedCard {
                                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("اطلاعات ویدئو", style = MaterialTheme.typography.titleMedium)
                                        InfoLine("نام فایل", report.name)
                                        InfoLine("مدت", report.durationSeconds?.let { formatDuration(it) } ?: "نامشخص")
                                        InfoLine("حجم", report.sizeBytes?.let { formatBytes(it) } ?: "نامشخص")
                                    }
                                }
                            }
                            ElevatedCard {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("آزمایش صداسازی فارسی آفلاین", style = MaterialTheme.typography.titleMedium)
                                    Text("این آزمایش فقط متن را به گفتار تبدیل می‌کند؛ هنوز دوبله و ترجمه ویدئو نیست.")
                                    OutlinedTextField(
                                        value = ttsText,
                                        onValueChange = { ttsText = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("متن فارسی") },
                                        minLines = 2
                                    )
                                    Button(
                                        onClick = {
                                            ttsBusy = true
                                            ttsStatus = "در حال بارگذاری مدل و ساخت صدا روی گوشی..."
                                            Thread {
                                                try {
                                                    val engine = TinyAvaEngine.getInstance(applicationContext)
                                                    engine.ensureLoaded()
                                                    val samples = engine.synthesizeSentence(ttsText, SettingsState())
                                                    if (samples.isEmpty()) throw IllegalStateException("مدل صدای خروجی تولید نکرد.")
                                                    val output = File(cacheDir, "dubfa-tts-test.wav")
                                                    engine.writeWavFile(samples, output)
                                                    runOnUiThread {
                                                        generatedWav = output
                                                        ttsBusy = false
                                                        ttsStatus = "نمونه WAV آماده است (" + (samples.size / TinyAvaEngine.SAMPLE_RATE) + " ثانیه)."
                                                    }
                                                } catch (e: Exception) {
                                                    runOnUiThread {
                                                        ttsBusy = false
                                                        ttsStatus = "خطا در صداسازی: " + (e.message ?: e.javaClass.simpleName)
                                                    }
                                                }
                                            }.start()
                                        },
                                        enabled = !ttsBusy && ttsText.isNotBlank(),
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text(if (ttsBusy) "در حال پردازش..." else "ساخت نمونهٔ صوتی") }
                                    if (ttsBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                val file = generatedWav
                                                if (file != null) Thread {
                                                    try {
                                                        val player = MediaPlayer()
                                                        player.setDataSource(file.absolutePath)
                                                        player.prepare()
                                                        player.setOnCompletionListener { it.release() }
                                                        player.start()
                                                    } catch (e: Exception) {
                                                        runOnUiThread { ttsStatus = "پخش ناموفق بود: " + e.message }
                                                    }
                                                }.start()
                                            },
                                            enabled = generatedWav != null,
                                            modifier = Modifier.weight(1f)
                                        ) { Text("پخش نمونه") }
                                        OutlinedButton(
                                            onClick = { saveWavLauncher.launch("dubfa-test.wav") },
                                            enabled = generatedWav != null,
                                            modifier = Modifier.weight(1f)
                                        ) { Text("ذخیره WAV") }
                                    }
                                    Text(ttsStatus, color = MaterialTheme.colorScheme.secondary)
                                }
                            }
                            Text(status, color = MaterialTheme.colorScheme.secondary)
                            Text(
                                "هدف مرحله اول: اجرای تشخیص گفتار و صداسازی فارسی برای کلیپ‌های کوتاه، کاملاً روی گوشی. سپس اضافه‌کردن ترجمه آفلاین و تشخیص چند گوینده.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }

    private fun inspectDevice(): DeviceReport {
        val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(memory)
        val totalRam = memory.totalMem / (1024.0 * 1024.0 * 1024.0)
        val stat = StatFs(Environment.getDataDirectory().path)
        val free = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "نامشخص"
        return DeviceReport(
            "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            String.format(Locale.US, "%.1f GB", totalRam),
            String.format(Locale.US, "%.1f GB", free),
            abi,
            if (totalRam < 7.0) "پروفایل سبک فعال: مدل‌های کوچک و پردازش تکه‌ای توصیه می‌شوند."
            else "می‌توان مدل‌های کوچک را ابتدا روی دستگاه آزمایش کرد."
        )
    }

    private fun inspectVideo(uri: Uri): VideoReport {
        val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "video"
        val size = contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
        }
        val duration = try {
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(this, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong()?.div(1000)
            }
        } catch (_: Exception) { null }
        return VideoReport(name, duration, size)
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun formatDuration(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

private fun formatBytes(bytes: Long): String =
    String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
