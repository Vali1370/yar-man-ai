# DUBFA AI — Persian video dubbing for Android

DUBFA is being developed as a **phone-only, offline-first Android app** for Persian dubbing. The target user device is POCO F4 (Snapdragon 870, 6 GB RAM). Runtime inference is intended to require no paid API, rented server or internet connection.

## What is implemented now

- Android device compatibility screen and video picker.
- Persian offline text-to-speech using Tiny-Ava v2 / ONNX Runtime. The user has confirmed audible TTS output on POCO F4.
- Offline multilingual speech recognition using whisper.cpp v1.9.6, JNI and the multilingual tiny model. The user has confirmed automatic language detection and transcription on a POCO F4.
- WAV PCM16 input and local video-audio extraction using Android MediaExtractor/MediaCodec, downmixing/resampling to 16 kHz mono. The user has confirmed both video-audio extraction and transcription on the handset; the current test path remains capped at 180 seconds.
- GitHub Actions builds an ARM64 APK and fetches/verifies model assets at build time.

## What is not finished

This is **not yet a complete dubbing app**. The following remain:
- on-device translation into Persian (the app now checks for an installed SMaLL-100 model at startup and exposes a short English-to-Persian text-test screen; the Kotlin ONNX adapter and UI have not yet been runtime-validated on POCO F4. The pinned, resumable model/tokenizer payload is about 609 MB and must be explicitly installed over the Internet once);
- speaker diarization and editable speaker-to-voice assignment;
- multiple suitable Persian voices, including male voices (Tiny-Ava's currently integrated Persian voices are Parisa and Mana, both female);
- per-segment TTS, timing adjustment, background-audio mixing and MP4 muxing;
- resumable/chunked long-video processing, foreground-service execution and performance/thermal testing.

A two-hour video is a long-term target, not a verified capability on POCO F4. The 180-second ASR test ceiling must not be interpreted as support for two-hour processing.

## Build and test

The Android app is under `android/`. The GitHub Actions workflow downloads the pinned whisper.cpp source and model files, verifies the Whisper model checksum and Tiny-Ava asset checksums, then builds the APK. Model binaries are not stored in Git.

For the phone-only design, milestone status, device limits, model licenses and the test plan, see [PHONE_ONLY_PLAN.md](PHONE_ONLY_PLAN.md).

## Privacy and licensing

The app requests Internet access only to support an explicit first-run download of the optional SMaLL-100 translation model. Downloads are pinned to immutable model revision `a0d8498bbf489866eeff5e53b53f6997d2b299db` and support resuming partial files. After installation, inference is designed to run locally without a network connection. Whisper and Tiny-Ava assets are still packaged at APK build time. Tiny-Ava source code is Apache-2.0 and its model weights are CC BY 4.0; whisper.cpp is MIT-licensed. Attribution notices are in [THIRD_PARTY_LICENSES](THIRD_PARTY_LICENSES/).

Only process videos you own or are authorized to dub. Do not clone an identifiable person's voice without their explicit consent.
