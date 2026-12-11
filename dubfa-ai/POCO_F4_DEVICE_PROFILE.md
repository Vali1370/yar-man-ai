# POCO F4 target device profile

The first on-device prototype is being targeted at Xiaomi POCO F4.

Official specifications list:
- Qualcomm Snapdragon 870 (7 nm), octa-core Kryo 585 up to 3.2 GHz
- Qualcomm Adreno 650 GPU
- 6 GB + 128 GB or 8 GB + 256 GB LPDDR5/UFS 3.1 configurations
- 4500 mAh battery
- MIUI 13 at launch; actual installed Android/MIUI version depends on updates and region

Source: https://www.po.co/global/product/poco-f4/specs/

## Initial runtime profile

- Default to small/quantized ASR models; do not assume large-v3 can run acceptably.
- Begin with 30–60 second clips and measure memory, thermal behavior, battery use and elapsed time.
- Use incremental media decoding and chunk-level checkpoints; never load a full long video/audio track into memory.
- Keep diarization optional until an Android-compatible model is benchmarked.
- Use hardware video encoding when available; confirm support on the device at runtime.
- Recommend the user keep sufficient free storage and avoid charging/thermal stress during long jobs.

## Important unknowns

The exact RAM/storage variant and installed Android version have not yet been confirmed. These are required before choosing model sizes and estimating maximum practical clip duration. Do not promise two-hour processing on this device until measured.

## First acceptance test

1. Load a 30-second English clip.
2. Run offline transcription and verify timestamps.
3. Translate transcript with a license-cleared offline model (translation integration is still pending).
4. Synthesize Persian speech with the selected local TTS model.
5. Export a short MP4 and inspect audio/video synchronization.
6. Repeat with Hindi and Turkish samples.
7. Record peak RAM, processing time, battery drain and device temperature.
