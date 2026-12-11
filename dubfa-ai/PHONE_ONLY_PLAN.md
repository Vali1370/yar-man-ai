# DUBFA AI — Phone-only, zero-cost plan

## Product decision

The user has only an Android phone and requires zero recurring costs. DUBFA's target is an **on-device Android app**: no rented server, paid inference API, or always-on cloud worker.

## Current implementation status (2026-12-11)

- The offline-first Android compatibility-checker APK builds successfully in GitHub Actions (run 48764108004).
- The current app shows Android/device information and lets the user select a video and inspect its name, size and duration.
- The app does **not** yet perform transcription, translation, diarization, TTS, audio mixing or MP4 dubbing.
- The Android manifest does not request Internet permission. APK/model downloads are performed separately by the user for now.
- The backend pipeline remains a placeholder and is not used by the phone-only app.

## Device and realistic scope

Target test device: POCO F4, Snapdragon 870, Adreno 650, 6 GB RAM, 128 GB storage, Android 14.

A full two-hour multilingual, multi-speaker, natural Persian dubbing pipeline is not guaranteed to fit or finish reliably on this phone. RAM, free storage, thermal throttling, battery and Android background execution matter. Start with 30–60 seconds, then benchmark 3–5 minutes and 10 minutes. A two-hour job requires chunking, checkpoints, resume/pause/cancel and a foreground notification; raise duration limits only after real-device tests.

## Candidate local model stack

1. **Media decode/encode:** Android MediaExtractor/MediaCodec where practical; evaluate FFmpeg for robust audio mixing and MP4 muxing.
2. **Speech recognition:** whisper.cpp Android sample with tiny/base multilingual model as first experiment. Benchmark English, Hindi and Turkish clips on the actual device.
3. **Speaker separation:** evaluate sherpa-onnx diarization models and Android support. If no suitable model performs well, provide manual speaker assignment in the transcript editor.
4. **Translation to Persian:** no model selected yet. Choose only after verifying redistribution/inference license, source-language coverage, RAM footprint and Android runtime. Transcription is not translation. Do not silently use a paid/cloud translator.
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

### M0 — Device compatibility (APK build complete; handset test pending)
Show Android version, ABI, RAM class, free storage and inspect a selected video. Build verified in GitHub Actions; installation and operation on the actual POCO F4 still need user-side testing.

### M1 — Offline Persian TTS (next)
Integrate tiny-ava v2 ONNX; synthesize a Persian sentence, play it and save WAV. Confirm model files, ONNX input/output contract, Android runtime compatibility, pronunciation, speed and attribution.

### M2 — Offline source transcription
Integrate whisper.cpp Android tiny/base model; transcribe a 30–60 second English/Hindi/Turkish clip with timestamps.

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
