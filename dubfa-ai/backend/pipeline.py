"""Integration boundary for the AI dubbing engine.

Production implementation should:
1. Extract audio with FFmpeg.
2. Run speech recognition with word/segment timestamps.
3. Detect speakers (diarization).
4. Translate segments into natural Persian.
5. Generate Persian speech per speaker using an authorized TTS service.
6. Align generated speech to source timestamps.
7. Preserve/mix background music and ambience where feasible.
8. Mux the dubbed audio with the original video into MP4.

No provider is hard-coded here. Add provider adapters and keep credentials in
environment variables/secret storage. Obtain explicit consent before voice cloning.
"""

def process_video(input_path: str, output_path: str, progress_callback=None):
    raise NotImplementedError(
        "AI pipeline not configured: connect ASR, diarization, Persian translation, "
        "Persian TTS and FFmpeg muxing."
    )
