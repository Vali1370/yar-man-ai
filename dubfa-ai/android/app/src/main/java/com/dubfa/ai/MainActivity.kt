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
                    var asrAudio by remember { mutableStateOf<FloatArray?>(null) }
                    var asrFileName by remember { mutableStateOf("") }
                    var asrLanguage by remember { mutableStateOf("fa") }
                    var whisperSmallInstalled by remember { mutableStateOf(false) }
                    var whisperDownloadBusy by remember { mutableStateOf(false) }
                    var whisperDownloadProgress by remember { mutableStateOf(0f) }
                    var whisperDownloadStatus by remember { mutableStateOf("مدل Tiny فعلی فعال است؛ مدل Small اختیاری است.") }
                    var asrText by remember { mutableStateOf("") }
                    var asrStatus by remember { mutableStateOf("برای آزمایش تشخیص گفتار، فایل WAV انتخاب کن.") }
                    var asrBusy by remember { mutableStateOf(false) }
                    var translationInstallBusy by remember { mutableStateOf(false) }
                    var translationInstallStatus by remember { mutableStateOf("برای ترجمهٔ آفلاین، مدل چندزبانه باید یک‌بار دریافت شود (حدود ۶۰۹ مگابایت).") }
                    var translationInstallProgress by remember { mutableStateOf(0f) }
                    var translationModelInstalled by remember { mutableStateOf(false) }
                    var translationInput by remember { mutableStateOf("Hello, how are you today?") }
                    var translationOutput by remember { mutableStateOf("") }
                    var translationBusy by remember { mutableStateOf(false) }
                    var translationStatus by remember { mutableStateOf("پس از نصب مدل، یک متن کوتاه انگلیسی را برای آزمایش وارد کن.") }

                    LaunchedEffect(Unit) {
                        Thread {
                            val installed = Small100ModelInstaller(File(filesDir, "small100")).isInstalled()
                            runOnUiThread {
                                translationModelInstalled = installed
                                if (installed) {
                                    translationInstallProgress = 1f
                                    translationInstallStatus = "مدل ترجمه از قبل نصب است و فایل زبان فارسی تأیید شد."
                                    translationStatus = "مدل آمادهٔ آزمایش ترجمهٔ آفلاین است."
                                } else {
                                    translationInstallStatus = "مدل هنوز نصب کامل و تأیید نشده است."
                                }
                            }
                        }.start()
                    }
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

                    val audioPicker = rememberLauncherForActivityResult(
                        ActivityResultContracts.OpenDocument()
                    ) { uri ->
                        if (uri != null) {
                            asrBusy = true
                            asrStatus = "در حال خواندن WAV..."
                            Thread {
                                try {
                                    val audio = contentResolver.openInputStream(uri)?.use { WavPcmReader.read16kMono(it) }
                                        ?: throw IllegalStateException("فایل باز نشد.")
                                    val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                                        if (it.moveToFirst()) it.getString(0) else "audio.wav"
                                    } ?: "audio.wav"
                                    runOnUiThread {
                                        asrAudio = audio
                                        asrFileName = name
                                        asrBusy = false
                                        asrStatus = "فایل آماده است: %.1f ثانیه صوت.".format(Locale.US, audio.size / 16000.0)
                                    }
                                } catch (e: Exception) {
                                    runOnUiThread {
                                        asrAudio = null
                                        asrBusy = false
                                        asrStatus = "خواندن WAV ناموفق بود: " + (e.message ?: "خطای ناشناخته")
                                    }
                                }
                            }.start()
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
                            Text("DUBFA AI • پردازش روی گوشی", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                "پردازش‌ها محلی و بدون ارسال فایل به سرور انجام می‌شوند. این نسخه شامل آزمایش صداسازی فارسی و تشخیص گفتار آفلاین است.",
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
                            ElevatedCard {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("تشخیص گفتار آفلاین (Whisper tiny)", style = MaterialTheme.typography.titleMedium)
                                    Text("مدل Small چندزبانه دقت بالقوهٔ بهتری دارد و حدود ۱۹۰ مگابایت دانلود می‌شود. در صورت نصب، به‌صورت پیش‌فرض استفاده خواهد شد.")
                                    OutlinedButton(
                                        onClick = {
                                            whisperDownloadBusy = true
                                            whisperDownloadProgress = 0f
                                            whisperDownloadStatus = "در حال دریافت مدل Whisper Small..."
                                            Thread {
                                                try {
                                                    val target = File(filesDir, "ggml-small-q5_1.bin")
                                                    WhisperSmallModelInstaller(target).install { downloaded, total ->
                                                        runOnUiThread {
                                                            whisperDownloadProgress = if (total > 0) (downloaded.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f
                                                            whisperDownloadStatus = if (total > 0) "دریافت مدل Small: %.1f%%".format(Locale.US, whisperDownloadProgress * 100f) else "در حال دریافت مدل Small..."
                                                        }
                                                    }
                                                    runOnUiThread {
                                                        whisperSmallInstalled = true
                                                        whisperDownloadBusy = false
                                                        whisperDownloadProgress = 1f
                                                        whisperDownloadStatus = "مدل Whisper Small نصب و صحت‌سنجی شد؛ از این پس برای تشخیص استفاده می‌شود."
                                                    }
                                                } catch (e: Exception) {
                                                    runOnUiThread {
                                                        whisperDownloadBusy = false
                                                        whisperDownloadStatus = "دریافت مدل ناموفق بود: " + (e.message ?: e.javaClass.simpleName)
                                                    }
                                                }
                                            }.start()
                                        },
                                        enabled = !whisperDownloadBusy,
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text(if (whisperDownloadBusy) "در حال دریافت..." else if (whisperSmallInstalled) "بررسی مدل Whisper Small" else "دریافت Whisper Small (حدود ۱۹۰ مگابایت)") }
                                    if (whisperDownloadBusy) LinearProgressIndicator(progress = { whisperDownloadProgress }, modifier = Modifier.fillMaxWidth())
                                    Text(whisperDownloadStatus, color = MaterialTheme.colorScheme.secondary)
                                    Text("می‌توانی فایل WAV آزمایشی انتخاب کنی یا صدای ویدئوی انتخاب‌شده را مستقیماً روی گوشی استخراج و تشخیص بدهی. سقف آزمایش اولیه ۳ دقیقه است.")
                                    OutlinedButton(
                                        onClick = { audioPicker.launch(arrayOf("audio/wav", "audio/x-wav")) },
                                        enabled = !asrBusy,
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text(if (asrFileName.isBlank()) "انتخاب فایل صوتی WAV" else "فایل: $asrFileName") }
                                    OutlinedButton(
                                        onClick = {
                                            val videoUri = selectedVideo
                                            if (videoUri == null) {
                                                asrStatus = "ابتدا از بخش انتخاب کلیپ، یک ویدئو انتخاب کن."
                                            } else {
                                                asrBusy = true
                                                asrStatus = "در حال استخراج صدای ویدئو و تبدیل به ۱۶ کیلوهرتز..."
                                                val languageChoice = asrLanguage.ifBlank { "auto" }
                                                Thread {
                                                    try {
                                                        val samples = VideoAudioDecoder.decode16kMono(applicationContext, videoUri, 180)
                                                        val smallModel = File(filesDir, "ggml-small-q5_1.bin")
                                                        val model = if (WhisperSmallModelInstaller(smallModel).isInstalled()) smallModel else {
                                                            val tiny = File(filesDir, "ggml-tiny.bin")
                                                            if (!tiny.exists() || tiny.length() < 70L * 1024L * 1024L) {
                                                                assets.open("models/ggml-tiny.bin").use { input ->
                                                                    tiny.outputStream().use { output -> input.copyTo(output) }
                                                                }
                                                            }
                                                            tiny
                                                        }
                                                        val loadStarted = android.os.SystemClock.elapsedRealtime()
                                                        if (!WhisperNative.loadModel(model.absolutePath)) {
                                                            throw IllegalStateException("بارگذاری مدل Whisper ناموفق بود.")
                                                        }
                                                        val loadMs = android.os.SystemClock.elapsedRealtime() - loadStarted
                                                        val inferStarted = android.os.SystemClock.elapsedRealtime()
                                                        val result = WhisperNative.transcribe(samples, languageChoice)
                                                        val inferMs = android.os.SystemClock.elapsedRealtime() - inferStarted
                                                        if (result.startsWith("ERROR:")) throw IllegalStateException(result.removePrefix("ERROR:").trim())
                                                        runOnUiThread {
                                                            asrText = result
                                                            asrBusy = false
                                                            asrStatus = "تشخیص ویدئو تمام شد؛ %.1f ثانیه صوت | بارگذاری مدل: %.1f ثانیه | تشخیص: %.1f ثانیه".format(Locale.US, samples.size / 16000.0, loadMs / 1000.0, inferMs / 1000.0)
                                                        }
                                                    } catch (e: Exception) {
                                                        runOnUiThread {
                                                            asrBusy = false
                                                            asrStatus = "استخراج/تشخیص صوت ناموفق بود: " + (e.message ?: e.javaClass.simpleName)
                                                        }
                                                    }
                                                }.start()
                                            }
                                        },
                                        enabled = !asrBusy && selectedVideo != null,
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("استخراج صدا و تشخیص از ویدئوی انتخاب‌شده") }
                                    OutlinedTextField(
                                        value = asrLanguage,
                                        onValueChange = { asrLanguage = it.trim().lowercase(Locale.ROOT) },
                                        label = { Text("زبان گفتار: fa / auto / en / hi / tr") },
                                        supportingText = { Text("fa فارسی (پیش‌فرض)؛ auto تشخیص خودکار؛ en انگلیسی؛ hi هندی؛ tr ترکی") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            val samples = asrAudio
                                            if (samples == null) {
                                                asrStatus = "ابتدا فایل WAV انتخاب کن."
                                            } else {
                                                asrBusy = true
                                                asrStatus = "در حال بارگذاری مدل و تشخیص گفتار روی گوشی..."
                                                val languageChoice = asrLanguage.ifBlank { "auto" }
                                                Thread {
                                                    try {
                                                        val smallModel = File(filesDir, "ggml-small-q5_1.bin")
                                                        val model = if (WhisperSmallModelInstaller(smallModel).isInstalled()) smallModel else {
                                                            val tiny = File(filesDir, "ggml-tiny.bin")
                                                            if (!tiny.exists() || tiny.length() < 70L * 1024L * 1024L) {
                                                                assets.open("models/ggml-tiny.bin").use { input ->
                                                                    tiny.outputStream().use { output -> input.copyTo(output) }
                                                                }
                                                            }
                                                            tiny
                                                        }
                                                        val loadStarted = android.os.SystemClock.elapsedRealtime()
                                                        if (!WhisperNative.loadModel(model.absolutePath)) {
                                                            throw IllegalStateException("بارگذاری مدل Whisper ناموفق بود.")
                                                        }
                                                        val loadMs = android.os.SystemClock.elapsedRealtime() - loadStarted
                                                        val inferStarted = android.os.SystemClock.elapsedRealtime()
                                                        val result = WhisperNative.transcribe(samples, languageChoice)
                                                        val inferMs = android.os.SystemClock.elapsedRealtime() - inferStarted
                                                        if (result.startsWith("ERROR:")) throw IllegalStateException(result.removePrefix("ERROR:").trim())
                                                        runOnUiThread {
                                                            asrText = result
                                                            asrBusy = false
                                                            asrStatus = if (result.isBlank()) "متنی شناسایی نشد. | بارگذاری مدل: %.1f ثانیه | تشخیص: %.1f ثانیه".format(Locale.US, loadMs / 1000.0, inferMs / 1000.0) else "تشخیص گفتار تمام شد. | بارگذاری مدل: %.1f ثانیه | تشخیص: %.1f ثانیه".format(Locale.US, loadMs / 1000.0, inferMs / 1000.0)
                                                        }
                                                    } catch (e: Exception) {
                                                        runOnUiThread {
                                                            asrBusy = false
                                                            asrStatus = "خطای تشخیص گفتار: " + (e.message ?: e.javaClass.simpleName)
                                                        }
                                                    }
                                                }.start()
                                            }
                                        },
                                        enabled = !asrBusy && asrAudio != null,
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text(if (asrBusy) "در حال پردازش..." else "شروع تشخیص گفتار") }
                                    if (asrBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                                    OutlinedTextField(
                                        value = asrText,
                                        onValueChange = { asrText = it },
                                        label = { Text("متن تشخیص‌داده‌شده با زمان‌بندی") },
                                        modifier = Modifier.fillMaxWidth(),
                                        minLines = 4,
                                        maxLines = 10
                                    )
                                    Text(asrStatus, color = MaterialTheme.colorScheme.secondary)
                                }
                            }
                            ElevatedCard {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("آزمایش ترجمهٔ متن به فارسی", style = MaterialTheme.typography.titleMedium)
                                    Text("این آزمایش فقط متن را ترجمه می‌کند؛ دوبلهٔ ویدئو نیست. برای آزمون اول، متن کوتاه انگلیسی وارد کن.")
                                    OutlinedTextField(
                                        value = translationInput,
                                        onValueChange = { translationInput = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("متن ورودی") },
                                        minLines = 2
                                    )
                                    Button(
                                        onClick = {
                                            translationBusy = true
                                            translationOutput = ""
                                            translationStatus = "در حال بارگذاری مدل ترجمه و اجرای آن روی گوشی..."
                                            Thread {
                                                try {
                                                    val directory = File(filesDir, "small100")
                                                    val installer = Small100ModelInstaller(directory)
                                                    if (!installer.isInstalled()) throw IllegalStateException("مدل ترجمه نصب کامل نیست؛ ابتدا دریافت مدل را انجام بده.")
                                                    val translator = Small100Translator(
                                                        File(directory, "encoder_model.onnx"),
                                                        File(directory, "decoder_model_merged.onnx"),
                                                        File(directory, "tokenizer.json"),
                                                        installer.readLanguageTokenIds()
                                                    )
                                                    val started = android.os.SystemClock.elapsedRealtime()
                                                    val translated = try {
                                                        translator.translate(translationInput.trim(), "fa", 128)
                                                    } finally {
                                                        translator.close()
                                                    }
                                                    val elapsed = android.os.SystemClock.elapsedRealtime() - started
                                                    if (translated.isBlank()) throw IllegalStateException("مدل خروجی خالی برگرداند.")
                                                    runOnUiThread {
                                                        translationOutput = translated
                                                        translationBusy = false
                                                        translationStatus = "ترجمه تمام شد؛ زمان بارگذاری و اجرا: %.1f ثانیه.".format(Locale.US, elapsed / 1000.0)
                                                    }
                                                } catch (e: Throwable) {
                                                    // UnsatisfiedLinkError/LinkageError are not Exceptions. DJL native
                                                    // loading failures must be shown in the UI, not crash the app.
                                                    if (e is VirtualMachineError || e is ThreadDeath) throw e
                                                    runOnUiThread {
                                                        translationBusy = false
                                                        translationStatus = "آزمایش ترجمه ناموفق بود (" +
                                                            e.javaClass.simpleName + "): " +
                                                            (e.message ?: "جزئیات بیشتری از خطا در دسترس نیست.")
                                                    }
                                                }
                                            }.start()
                                        },
                                        enabled = !translationBusy && translationModelInstalled && translationInput.isNotBlank(),
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text(if (translationBusy) "در حال ترجمه..." else "ترجمهٔ آزمایشی به فارسی") }
                                    if (translationBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                                    if (translationOutput.isNotBlank()) {
                                        OutlinedTextField(
                                            value = translationOutput,
                                            onValueChange = {},
                                            readOnly = true,
                                            modifier = Modifier.fillMaxWidth(),
                                            label = { Text("ترجمهٔ فارسی") },
                                            minLines = 2
                                        )
                                    }
                                    Text(translationStatus, color = MaterialTheme.colorScheme.secondary)
                                }
                            }
                            ElevatedCard {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("آماده‌سازی مدل ترجمهٔ آفلاین", style = MaterialTheme.typography.titleMedium)
                                    Text("این مرحله فقط مدل را روی گوشی نصب می‌کند؛ هنوز دکمهٔ ترجمه یا دوبلهٔ ویدئو فعال نشده است. دانلود با درخواست خودت انجام می‌شود و پس از نصب، برای اجرای مدل اینترنت لازم نیست.")
                                    Button(
                                        onClick = {
                                            translationInstallBusy = true
                                            translationInstallProgress = 0f
                                            translationInstallStatus = "در حال بررسی فضا و دریافت فایل‌های مدل..."
                                            Thread {
                                                try {
                                                    val directory = File(filesDir, "small100")
                                                    val installer = Small100ModelInstaller(directory) { _, downloaded, total ->
                                                        if (total > 0) {
                                                            runOnUiThread {
                                                                translationInstallProgress = (downloaded.toDouble() / total).toFloat().coerceIn(0f, 1f)
                                                                translationInstallStatus = "دریافت فایل مدل: %.1f%%".format(Locale.US, translationInstallProgress * 100f)
                                                            }
                                                        }
                                                    }
                                                    installer.install()
                                                    runOnUiThread {
                                                        translationModelInstalled = installer.isInstalled()
                                                        translationInstallBusy = false
                                                        translationInstallProgress = 1f
                                                        translationInstallStatus = "مدل ترجمه با موفقیت نصب و فایل زبان فارسی تأیید شد."
                                                    }
                                                } catch (e: Exception) {
                                                    runOnUiThread {
                                                        translationInstallBusy = false
                                                        translationInstallStatus = "نصب کامل نشد؛ می‌توانی دوباره تلاش کنی: " + (e.message ?: e.javaClass.simpleName)
                                                    }
                                                }
                                            }.start()
                                        },
                                        enabled = !translationInstallBusy,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(if (translationInstallBusy) "در حال دریافت..." else if (translationModelInstalled) "بررسی / تکمیل نصب مدل" else "دریافت مدل ترجمه (حدود ۶۰۹ مگابایت)")
                                    }
                                    if (translationInstallBusy) LinearProgressIndicator(progress = { translationInstallProgress }, modifier = Modifier.fillMaxWidth())
                                    Text(translationInstallStatus, color = MaterialTheme.colorScheme.secondary)
                                }
                            }
                            Text(status, color = MaterialTheme.colorScheme.secondary)
                            Text(
                                "محدودیت فعلی: تشخیص گفتار در این بیلد برای فایل WAV آزمایشی است؛ ترجمهٔ متن و ویدئو، جداسازی گوینده‌ها و خروجی MP4 هنوز در مراحل بعدی قرار دارند.",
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
