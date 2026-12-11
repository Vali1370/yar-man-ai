# DUBFA AI — Phone-only, zero-cost plan

## Product decision

The user has only an Android phone and requires zero recurring costs. DUBFA's target is an **on-device Android app**: no rented server, paid inference API, or always-on cloud worker.

## Current implementation status (2026-12-11)

- The offline-first Android compatibility-checker APK builds successfully in GitHub Actions (run 48764108004).
- The current app shows Android/device information and lets the user select a video and inspect its name, size and duration.
- Tiny-Ava v2 Kotlin/ONNX TTS engine source and its Persian/English text helpers have now been ported into the Android app; ONNX Runtime 1.20.0 is pinned.
- GitHub Actions downloads the three ONNX model files and English lexicon, verifies each against the upstream Git blob SHA-1, and packages them in the APK. The build with model assets completed successfully (run 48765682933).
- The user has now confirmed that Persian text-to-WAV generation and playback work on the POCO F4. This validates basic local TTS inference, but not yet long-form stability, latency, thermal behavior or voice quality across long scripts.
- An offline Whisper.cpp multilingual-tiny JNI integration and a WAV transcription test UI have been added to the source. Its first native Android build is in GitHub Actions; the result and handset transcription test are still pending.
- The app still does **not** perform transcription, translation, diarization, audio mixing or MP4 dubbing.
- The Android manifest does not request Internet permission. APK/model downloads are performed separately by the user for now.
- The backend pipeline remains a placeholder and is not used by the phone-only app.

## Device and realistic scope

Target test device: POCO F4, Snapdragon 870, Adreno 650, 6 GB RAM, 128 GB storage, Android 14.

A full two-hour multilingual, multi-speaker, natural Persian dubbing pipeline is not guaranteed to fit or finish reliably on this phone. RAM, free storage, thermal throttling, battery and Android background execution matter. Start with 30–60 seconds, then benchmark 3–5 minutes and 10 minutes. A two-hour job requires chunking, checkpoints, resume/pause/cancel and a foreground notification; raise duration limits only after real-device tests.

## Candidate local model stack

1. **Media decode/encode:** Android MediaExtractor/MediaCodec where practical; evaluate FFmpeg for robust audio mixing and MP4 muxing.
2. **Speech recognition — M2 first candidate selected:** `whisper.cpp` using its official Android/JNI sample and a multilingual `tiny` model first. The upstream project explicitly recommends tiny/base for Android; its published table lists tiny at about 75 MiB on disk/~273 MB memory and base at about 142 MiB/~388 MB. Start with tiny on the POCO F4, then compare base only if accuracy needs it and memory/latency permit. Preserve timestamps and test English, Hindi and Turkish separately. Source: https://github.com/ggml-org/whisper.cpp and https://github.com/ggml-org/whisper.cpp/tree/master/examples/whisper.android.
3. **Speaker separation:** evaluate sherpa-onnx diarization models and Android support. If no suitable model performs well, provide manual speaker assignment in the transcript editor.
4. **Translation to Persian — candidate selected, not yet integrated:** evaluate SMaLL-100 int8 ONNX (`casawolice/small100-onnx`, MIT), which lists Persian (`fa`), English (`en`), Hindi (`hi`) and Turkish (`tr`) among 100 languages and supports direct any-to-any translation. Its required ONNX/tokenizer payload is ~609 MB; the published Android sample is a reference implementation, not a fully validated app integration. On a 6 GB phone, load it only after unloading Whisper and benchmark peak memory/thermal behavior. Do not package it in the base APK until this is proven. Sources: https://huggingface.co/casawolice/small100-onnx and https://github.com/casawolice/small100-onnx (MIT). Transcription is not translation; do not silently use a paid/cloud translator.
5. **Persian TTS — first candidate selected for M1:** tiny-ava v2 ONNX from https://github.com/mallahyari/tiny-ava and https://huggingface.co/mehdi-hf/tiny-ava. Published model card reports a 34.4 MB ONNX model, Persian/English support, and CC-BY-4.0 model weights. Include attribution in the app. Documented voices are Parisa and Mana (Persian female) and Maya (English female); this is not arbitrary voice cloning and does not provide a range of Persian male/female actor voices. Validate its Android runtime, pronunciation and performance on POCO F4 before treating it as integrated.
6. **Audio mix/mux:** local MediaCodec/FFmpeg; preserve timestamps and export MP4 after short-clip validation.

## Quality, consent and licensing constraints

- Whisper transcription is not translation; the source transcript must be translated into Persian.
- Diarization identifies speaker turns; TTS voice assignment is a separate step. Do not claim cloned voices.
- Initially map a small number of fixed Persian voices to speakers and let users correct labels.
- Perfect dialogue/music separation and lip-sync are not guaranteed.
- Never clone an identifiable person's voice without explicit consent.
- Keep model license text and required attribution in the app's About screen. Re-check each model's license before bundling or redistributing it.

## Android architecture

- Keep the primary flow offline; no API URL, video upload, Redis/RQ polling or server download.
- Use Storage Access Framework to read video without loading the entire file into RAM.
- Use a foreground service (or a suitable WorkManager foreground worker) for user-visible processing. Persist stage and chunk status in Room/SQLite.
- Extract/process short chunks and save intermediate transcript, translation and TTS audio before muxing.
- For any future in-app model download, require explicit user action, verify SHA-256, show size/license, and support pause/retry. Do not add network permission until that feature is implemented.
- Add low-memory mode, storage checks, charging recommendation, thermal pause, cancellation and resume.

## Milestones

### M0 — Device compatibility (basic handset test complete)
The compatibility screen and video metadata picker build. User has installed and run the test app on POCO F4. Video decode/processing is not implemented.

### M1 — Offline Persian TTS (basic handset inference confirmed)
Tiny-Ava v2 engine/helpers, ONNX Runtime 1.20.0, checksum-verified model download/packaging, license attribution, and a Persian text-to-WAV/play/save test UI are in the source tree. The UI build passed (run 48765973071), and the ARM64-only build passed (run 48766455397). The verified ARM64 APK is 81,343,665 bytes (~77.6 MiB), with only `lib/arm64-v8a` native libraries and all four model assets present. User confirms that Persian text-to-speech generation/playback works on the POCO F4. Remaining validation: export, pronunciation edge cases, long-text reliability, latency, peak memory and thermals.

### M2 — Offline source transcription (JNI/UI added; build and device test pending)
A native JNI bridge now wraps pinned whisper.cpp v1.9.6. The app can transcribe a PCM16 WAV file or decode the selected video's audio track locally with Android MediaExtractor/MediaCodec, downmix/resample to 16 kHz mono, and run multilingual tiny. Initial video-audio test is capped at 180 seconds and decoded PCM is bounded; this is not yet a resumable/chunked long-video pipeline. The native Android build for the current video-input changes is running in GitHub Actions. Acceptance tests on POCO F4: 30–60 seconds each of English, Hindi and Turkish; compare timestamps, latency, peak memory, heat and transcription quality.

### M3 — Transcript editor and translation adapter
Persist timestamped segments, allow manual correction and select a license-cleared on-device Persian translation model only after device benchmarks.

### M4 — Speaker diarization
Add an on-device diarization model if memory/speed allows; otherwise provide manual speaker assignment. Assign a stable available Persian voice per speaker.

### M5 — Short-clip dubbing
Generate speech per segment, fit timing, mix audio and export a short MP4. Validate timing, pronunciation and audio quality.

### M6 — Resumable long video
Add chunked processing, checkpointing, storage estimates and robust foreground execution. Raise duration limits only after benchmarks on multiple real devices.

## Free hosting and notebooks

Free hosted notebook GPU sessions are not the core architecture and cannot be treated as a permanent backend. Use interactive notebooks only for experiments where their current terms permit.

## Cost definition

The app and model stack are intended to avoid subscription/API/server charges. Initial APK/model downloads still use internet data; storage, battery and electricity are the user's own device costs.


## TTS integration audit (2026-12-11)

The upstream `mallahyari/tiny-ava` Android implementation was inspected before porting. It provides an ONNX Runtime Kotlin engine and supporting Persian/English text processing. Relevant source files include `TinyAvaEngine.kt`, `PersianPhonemeMapper.kt`, `PersianKeyboardPhonemes.kt`, `PersianTextNormalizer.kt`, `EnglishPhonemizer.kt`, `LanguageSpanSplitter.kt`, and `SonicTimeStretch.kt`. The engine expects these packaged assets:

- `models/g2p_encoder.onnx` — 3,459,754 bytes
- `models/g2p_decoder.onnx` — 5,305,604 bytes
- `models/tiny-ava-v2.onnx` — 36,034,045 bytes
- `models/en/lexicon_en.tsv` — 3,454,357 bytes

Total model/lexicon payload: 48,253,760 bytes (~46.0 MiB), before APK compression and app code. The upstream Android project uses `com.microsoft.onnxruntime:onnxruntime-android:1.20.0`, Java 17 and minSdk 26. The existing DUBFA app is also Java 17/minSdk 26, so the baseline is compatible; the ONNX dependency and model assets have not yet been added to DUBFA.

Important scope limitation: Tiny-Ava is a TTS engine, not a dubbing pipeline. It does not provide speech recognition, Turkish/Hindi translation into Persian, speaker diarization, dialogue separation, or video muxing. The exposed Persian voices documented in its app are Parisa and Mana (both female); it does not meet the requirement for multiple distinct Persian male/female character voices. English input support in its Android code is not equivalent to translation from English to Persian.

Before shipping any port, retain upstream license notices and model attribution. Upstream code is Apache-2.0; the model weights are CC BY 4.0. Validate the exact model card and distribution terms again when pinning a release. The Android engine has not yet been integrated, built, or benchmarked on the POCO F4. A successful Gradle build alone will not count as a device inference test.

Next implementation gate: port the minimal engine and its required helper classes, pin ONNX Runtime, add model assets through a reproducible checksum-verified build step, expose a short Persian text-to-WAV self-test, and only then benchmark latency, peak memory, and thermal behavior on the POCO F4. Keep this isolated from the future ASR/translation/diarization/video stages.


## M1 implementation notes (2026-12-11)

- Ported upstream Kotlin engine/helpers under `com.oncillaai.tinyava.engine` and the minimal settings/voice types under `com.oncillaai.tinyava.data`.
- Added ONNX Runtime Android 1.20.0. The GitHub Actions workflow fetches the four assets at build time, verifies their Git blob SHA-1 values, and packages them under Android assets; the model binaries are not committed to this repository.
- Added an in-app Persian sample text field with local synthesis, playback, and Android Create Document WAV export.
- First APK build including all four verified model assets passed (Actions run 48765682933; artifact archive 85,035,623 bytes). A second build after adding the UI is pending.
- No POCO F4 inference test has yet been reported. Do not mark TTS complete until the user runs the APK and confirms audible output and acceptable speed/memory/temperature.


## ARM64 APK verification (2026-12-11)

- GitHub Actions run `48766455397` completed successfully; artifact `16513742238`.
- Downloaded APK: `app-debug.apk`, 81,343,665 bytes; SHA-256 `401e649548d5ca714371c35087423c7642214b426492f84afe20c16857a25615`.
- APK inspection confirms the ONNX Runtime native libraries are packaged only for `arm64-v8a`, and all four expected Tiny-Ava model/lexicon assets are present with their expected byte sizes.
- This confirms build/package integrity, not successful on-device inference. The user must install and run the Persian TTS self-test on the POCO F4 before M1 can be considered validated.


## M2 ASR selection notes (2026-12-11)

The official `ggml-org/whisper.cpp` repository provides an Android sample using JNI/CMake and recommends tiny or base for Android devices. Its published memory table estimates multilingual tiny at ~75 MiB model file/~273 MB memory and base at ~142 MiB/~388 MB. DUBFA's first ASR experiment is therefore multilingual tiny, not English-only tiny.en, because the required source languages include English, Hindi and Turkish. These upstream estimates are not POCO F4 benchmarks. The Android example's native bridge must be adapted carefully to the current app's arm64-only build and current Gradle/NDK setup; no ASR engine is integrated in the APK yet.


## User validation update (2026-12-11)

The user reports that the Persian TTS self-test produced playable audio on the POCO F4. This closes the basic inference gate for M1, but not the remaining performance/quality checks. The first Whisper integration now adds the pinned v1.9.6 native source at build time, an offline multilingual tiny model, JNI inference, and a WAV PCM16-to-16kHz mono reader/test UI. The Android native build and handset ASR tests remain pending. The app still does not translate, diarize, synthesize per speaker, extract audio from video or export dubbed MP4.


## M3 translation model screening (2026-12-11)

SMaLL-100 int8 ONNX is the current translation candidate because its model card explicitly lists `fa`, `en`, `hi`, and `tr` among its 100 languages and describes direct any-to-any translation. The deployment payload is about 609 MB (274 MB encoder + 307 MB merged decoder + tokenizer metadata). The same model card labels the Android sample as a reference implementation; Flutter is the listed verified client implementation. Thus it is a candidate, not an integrated or benchmarked Android model. On the POCO F4, unload Whisper before translation and measure actual peak memory/latency; consider optional on-demand download rather than embedding this in the APK.


## Video audio extraction implementation (2026-12-11)

Added `VideoAudioDecoder.kt` to locate the first audio track, decode it with Android `MediaCodec`, downmix mono/stereo PCM, and linearly resample to 16 kHz for Whisper. The initial test UI can run this on the currently selected video, with a 180-second ceiling and a 64 MiB decoded-audio bound to protect the handset. This implementation is an initial test path; it does not yet support long-form chunking, pause/resume, background foreground-service processing or final MP4 encoding.


## M2 handset validation and M3 translation gate (2026-12-11)

The user has now installed and tested the latest ARM64 APK on the POCO F4 and confirmed:
- Whisper automatic language mode recognizes speech correctly.
- Selecting a video, extracting its audio track, and transcribing that audio all work.
- A separate 10-second WAV benchmark was reported by the user at about 1.3 seconds for recognition on the optimized build.

This validates the short-clip ASR/video-audio path only. It does not validate translation, diarization, dubbing, MP4 export, or long-video processing.

### Translation integration decision

The current translation candidate remains SMaLL-100 int8 ONNX from https://huggingface.co/casawolice/small100-onnx (MIT). Its model card identifies the universal runtime files as encoder ONNX, merged decoder ONNX, tokenizer.json and lang_tokens.json, with an aggregate deployment payload around 609 MB. The published Android Kotlin example uses ONNX Runtime Android 1.20.0 plus DJL HuggingFace tokenizers 0.30.0, but the upstream project explicitly labels that Android example as a reference implementation, not a fully wired/verified Android build. The Flutter implementation is marked production-verified; that does not prove the Kotlin implementation works on this app/device.

Implementation requirements before enabling a real Dub button:
1. Adapt the Android tokenizer/encoder/merged-decoder flow and test it with known English-to-Persian, Hindi-to-Persian and Turkish-to-Persian samples.
2. Provide an explicit, resumable first-time model installation step with file-size display and integrity checks; do not silently download ~609 MB or bundle it into the base APK.
3. Unload Whisper before loading SMaLL-100, then benchmark peak RAM, translation latency, heat and stability on POCO F4. The model must be unloaded before TTS if memory pressure requires it.
4. Store timestamped transcript segments and translated segments before proceeding to diarization and per-segment TTS.

No translation engine or functional dubbing button is claimed as implemented at this point. A button should only be enabled when it can run a complete, truthful workflow; until then the UI must clearly identify the current features as audio extraction/transcription tests.


### M3 implementation checkpoint (2026-12-11)

- Added `ai.djl.huggingface:tokenizers:0.30.0` alongside the existing ONNX Runtime Android 1.20.0 dependency.
- Added an initial Kotlin SMaLL-100 encoder + greedy merged-decoder adapter at `Small100Translator.kt`. It follows the upstream reference algorithm: prepend the target language token to source token IDs, run the encoder, then greedy decode with the merged decoder KV cache.
- Android build succeeded in GitHub Actions run 48803143611. Artifact `dubfa-debug-apk` (artifact ID 16533360368) was downloaded and verified as an Android APK (~164.9 MB uncompressed APK file).
- This is compile validation only. The model weights/tokenizer/language map are not installed or bundled; no translation inference has been run on POCO F4. The upstream Android example is marked reference-only, so runtime I/O compatibility and memory behavior still require validation.
- Do not expose a working dubbing action yet. Next M3 tasks: implement a resumable, user-initiated model installer pinned to a verified model revision; parse `lang_tokens.json`; verify files and available storage; run known-sentence translation tests; then add timestamped transcript translation. Only after these tests should the UI offer translation as an available operation.
