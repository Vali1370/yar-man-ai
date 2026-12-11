package com.dubfa.ai

/** Offline whisper.cpp JNI bridge. Audio input is mono float PCM at 16 kHz. */
object WhisperNative {
    init { System.loadLibrary("dubfa_whisper") }
    external fun loadModel(modelPath: String): Boolean
    external fun transcribe(samples16kMono: FloatArray, language: String): String
    external fun release()
}
