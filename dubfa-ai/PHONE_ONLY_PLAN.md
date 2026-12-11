# DUBFA AI — Phone-only, zero-cost plan

## Product decision

The user has only an Android phone and requires a zero-recurring-cost solution. Therefore the product direction changes from a cloud API client to an **on-device Android app**. No rented server, paid API, or always-on cloud worker is part of the target design.

The current Android app still contains the earlier HTTP upload client, and the backend is still a scaffold. This document describes the migration target; it does not claim the phone-only pipeline has already been implemented.

## What is realistically possible

- A phone can run small speech-recognition and TTS models locally.
- A full two-hour multilingual, multi-speaker, natural Persian dubbing pipeline is not guaranteed to fit or finish reliably on every phone. RAM, free storage, chipset, thermal throttling, battery and Android background execution all matter.
- First target a short clip (30–60 seconds), then 3–5 minutes, then 10 minutes. Only expand the maximum duration after real-device benchmarks.
- A two-hour job should be split into small chunks, checkpointed, and resumable. The app must keep a foreground notification while processing and support pause/cancel/retry.

## Candidate local model stack

1. **Media decode/encode:** FFmpeg or Android MediaExtractor/MediaCodec where practical. Prefer hardware codecs when available.
2. **Speech recognition:** whisper.cpp Android sample with tiny/base multilingual model as first experiment. Official sample recommends tiny or base for Android. Benchmark English, Hindi and Turkish clips on target phone.
3. **Speaker separation:** evaluate sherpa-onnx diarization models and supported Android APIs. Keep this stage optional until a model is confirmed to run efficiently on the actual device. If diarization is not available, allow manual speaker assignment in the transcript editor.
4. **Translation to Persian:** investigate a genuinely redistributable, quantized multilingual model that can run locally on Android. Do not select a model until its license, RAM footprint, language coverage and runtime are verified. As a fallback for the first prototype, expose editable translated text rather than silently relying on a paid cloud translator.
5. **Persian TTS:** tiny-ava v2 ONNX is a promising small offline Android option (about 34.4 MB, Persian/English voices). Its published model is CC-BY-4.0, so include attribution. Its documented built-in Persian voices are limited and do not provide arbitrary actor voice cloning. Evaluate additional Piper/Sherpa ONNX Persian voices and their individual licenses.
6. **Audio mix/mux:** use local FFmpeg/MediaCodec to align generated segments and export MP4.

## Important quality constraints

- Whisper transcription is not translation: source speech must first be transcribed, then translated to Persian.
- Stable speaker IDs and distinct TTS voices are separate problems. A diarization model identifies turns; TTS voice selection assigns a voice to each speaker. Do not claim cloned voices.
- The first build should assign a small number of fixed Persian voices to speakers and allow the user to correct speaker labels.
- Preserve original ambience/music only where source separation or careful mixing permits; perfect music/dialogue separation is not guaranteed.
- Never clone an identifiable person's voice without explicit consent.

## Android architecture

- Remove the mandatory API URL, HTTP upload, Redis/RQ job polling and server download flow from the primary user journey.
- Use Android's Storage Access Framework to read the selected video without copying the entire file into RAM.
- Use WorkManager with a foreground notification or a suitable foreground service for user-visible long-running processing. Persist each stage and chunk status in Room/SQLite.
- Extract audio incrementally, process short chunks, save intermediate transcript/translation/TTS files, then mux the final MP4.
- Download model files only after explicit user action over Wi-Fi if desired. Verify SHA-256 and keep model licenses/attribution in an About screen.
- Provide low-memory mode, storage-space checks, charging recommendation, thermal pause, cancellation and resume.
- All inference and media files stay on the phone. Internet is only needed for the initial APK/model downloads and updates; the app can work offline after models are downloaded.

## Milestones

### M0 — Device compatibility
Show Android version, ABI, RAM class, free storage and available media codecs. Run a tiny local TTS sample and a short ASR benchmark.

### M1 — Offline Persian TTS
Integrate tiny-ava ONNX; synthesize a Persian sentence, play it, save WAV. Confirm the model license and attribution.

### M2 — Offline source transcription
Integrate whisper.cpp Android tiny/base model; transcribe a 30–60 second English/Hindi/Turkish clip with timestamps.

### M3 — Transcript editor and translation adapter
Persist timestamped segments, permit manual correction and integrate a license-cleared on-device Persian translation model only after device benchmarks.

### M4 — Speaker diarization
Add an on-device diarization model if memory/speed allows; otherwise provide manual speaker assignment. Assign a stable available Persian voice per speaker.

### M5 — Short-clip dubbing
Generate speech per segment, fit timing, mix audio and export a short MP4. Validate lip-sync/timing and Persian pronunciation.

### M6 — Resumable long video
Add chunked processing, checkpointing, storage estimates and robust foreground execution. Raise duration limits only after benchmarks on multiple real devices.

## Free hosting and notebooks

Free hosted notebook GPU sessions are not the core architecture. Google Colab states that resources are not guaranteed and disallows using its free managed runtime as a remote worker/web service. It can be used for interactive experiments only where current rules allow, not as DUBFA's permanent backend.

## Repository status

As of this plan, the existing app still has an API URL and sends videos to a backend. The backend still uses a placeholder pipeline. A phone-only migration requires code changes and new APK builds; this plan is not itself an offline dubbing implementation.
