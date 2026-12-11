#include <jni.h>
#include <android/log.h>
#include <whisper.h>
#include <mutex>
#include <string>
#include <sstream>

#define TAG "DUBFA-Whisper"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static whisper_context * g_context = nullptr;
static std::string g_model_path;
static std::mutex g_mutex;

static std::string escape_text(const char * value) {
    std::string out;
    if (!value) return out;
    for (const unsigned char c : std::string(value)) {
        if (c == '\\' || c == '"') { out.push_back('\\'); out.push_back((char)c); }
        else if (c == '\n' || c == '\r') out.push_back(' ');
        else out.push_back((char)c);
    }
    return out;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_dubfa_ai_WhisperNative_loadModel(JNIEnv * env, jobject, jstring path) {
    std::lock_guard<std::mutex> lock(g_mutex);
    const char * chars = env->GetStringUTFChars(path, nullptr);
    if (!chars) return JNI_FALSE;
    const std::string requested_path(chars);
    if (g_context && g_model_path == requested_path) {
        env->ReleaseStringUTFChars(path, chars);
        return JNI_TRUE;
    }
    if (g_context) { whisper_free(g_context); g_context = nullptr; }
    g_model_path.clear();
    whisper_context_params cp = whisper_context_default_params();
    cp.use_gpu = false;
    g_context = whisper_init_from_file_with_params(chars, cp);
    env->ReleaseStringUTFChars(path, chars);
    if (!g_context) LOGE("Failed to load Whisper model");
    else g_model_path = requested_path;
    return g_context ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_dubfa_ai_WhisperNative_transcribe(JNIEnv * env, jobject, jfloatArray audio, jstring language) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_context || !audio) return env->NewStringUTF("ERROR: مدل بارگذاری نشده است.");
    const jsize count = env->GetArrayLength(audio);
    if (count <= 0) return env->NewStringUTF("ERROR: فایل صوتی خالی است.");
    jfloat * samples = env->GetFloatArrayElements(audio, nullptr);
    if (!samples) return env->NewStringUTF("ERROR: خواندن صوت ناموفق بود.");

    const char * langChars = language ? env->GetStringUTFChars(language, nullptr) : nullptr;
    std::string lang = langChars ? langChars : "auto";
    whisper_full_params p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.n_threads = 4;
    p.translate = false;
    p.no_context = true;
    p.print_realtime = false;
    p.print_progress = false;
    p.print_timestamps = false;
    p.print_special = false;
    // "auto" triggers Whisper language detection and then continues transcription.
    // detect_language=true would return immediately after detection, leaving no transcript.
    p.language = (lang == "auto") ? "auto" : lang.c_str();
    p.detect_language = false;

    const int rc = whisper_full(g_context, p, samples, count);
    env->ReleaseFloatArrayElements(audio, samples, JNI_ABORT);
    if (langChars) env->ReleaseStringUTFChars(language, langChars);
    if (rc != 0) return env->NewStringUTF("ERROR: تشخیص گفتار با خطا متوقف شد.");

    std::ostringstream result;
    const int n = whisper_full_n_segments(g_context);
    for (int i = 0; i < n; ++i) {
        const double start = whisper_full_get_segment_t0(g_context, i) * 0.01;
        const double end = whisper_full_get_segment_t1(g_context, i) * 0.01;
        result.setf(std::ios::fixed); result.precision(2);
        result << "[" << start << " - " << end << "] " << escape_text(whisper_full_get_segment_text(g_context, i)) << "\n";
    }
    return env->NewStringUTF(result.str().c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_dubfa_ai_WhisperNative_release(JNIEnv *, jobject) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_context) { whisper_free(g_context); g_context = nullptr; }
    g_model_path.clear();
}
