# DUBFA AI — Open-source model stack

This document records the first model choices for the Persian dubbing prototype. Model weights are downloaded at deployment time; they are not committed to Git.

## Initial prototype

| Stage | Initial choice | Role | Important notes |
|---|---|---|---|
| Media | FFmpeg / FFprobe | Extract audio, inspect streams, mux final MP4 | Already installed in the backend image for probing; full pipeline still needs implementation. |
| ASR | faster-whisper, Whisper large-v3 | Multilingual speech recognition with segment timestamps | Test English, Hindi and Turkish clips separately; Persian is the output language, not necessarily the source. |
| Diarization | pyannote.audio speaker-diarization | Detect speaker turns and assign stable speaker IDs | Model access may require accepting its model terms and a Hugging Face token. |
| Translation | MADLAD-400-3B-MT | Translate each source segment into Persian | Apache-2.0 model family; benchmark translation quality and runtime before production. |
| Persian TTS baseline | tiny-ava v2 ONNX | Fast Persian speech generation for a first end-to-end demo | CC-BY-4.0 weights: include attribution. The published v2 voices include two Persian female voices and one English female voice; this is not yet a full multi-character voice library. |
| Alternative Persian TTS | Persian Piper voices / Mana | Lightweight Persian voice option | Verify each voice's own model/data license and attribution requirements before redistribution. |
| Final audio | FFmpeg | Time-stretch, mix, encode and mux MP4 | Implement per-segment timing and preserve background ambience where possible. |

## Why the first version uses fixed voices

The first milestone should assign a distinct available Persian voice to each detected speaker and keep that assignment stable throughout the video. This provides speaker consistency without cloning a real actor's voice. More expressive voice conversion or voice cloning can be considered later, only with explicit permission from the voice owner and after reviewing the model and dataset licenses.

## Deployment profile

A two-hour video is an offline batch workload, not a mobile inference task. The Android app uploads the file and polls job status; GPU inference runs on a separate worker host. Start with one GPU worker and short test clips, then benchmark processing speed, VRAM, and quality before promising two-hour turnaround.

## License and release checklist

- Keep model code and model-weight licenses separate in the product's third-party notices.
- For tiny-ava weights, provide CC-BY-4.0 attribution in the app's About / Credits screen and product documentation.
- Review pyannote model-card terms and gated access requirements before deployment.
- Do not use NLLB or SeamlessM4T weights in a commercial release without resolving their non-commercial license restrictions.
- Never commit Hugging Face tokens or other secrets to Git.
- Obtain explicit consent before cloning or imitating an identifiable person's voice.

## Current status

These are the selected candidates for an evaluation prototype, not an implemented or quality-certified dubbing engine. The current `pipeline.py` remains an integration stub. Next implementation work is to add model adapters, run a short sample through each stage, evaluate Persian pronunciation and timing, and only then enable the pipeline for uploaded videos.
