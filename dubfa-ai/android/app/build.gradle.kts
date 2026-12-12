plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.dubfa.ai"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.dubfa.ai.v2"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "0.3.0"
        // Target the user's POCO F4 (64-bit ARM) and avoid bundling unused x86/32-bit runtimes.
        ndk { abiFilters += listOf("arm64-v8a") }
        externalNativeBuild { cmake { arguments += listOf("-DWHISPER_ROOT=${rootProject.projectDir.parentFile}/whisper.cpp", "-DANDROID_STL=c++_shared") } }
    }
    buildFeatures { compose = true }
    androidResources { noCompress += "onnx" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" } }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
    // Hugging Face tokenizer.json support for the SMaLL-100 on-device translation candidate.
    implementation("ai.djl.huggingface:tokenizers:0.33.0")
    // DJL native tokenizer build for Android (ARM64); required by HuggingFaceTokenizer.
    implementation("ai.djl.android:tokenizer-native:0.33.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
