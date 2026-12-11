# DUBFA AI — Zero-budget deployment plan

## Cost target

Target recurring hosting/API/model cost: **€0**. This is possible only if inference runs on hardware the project owner already has, or on temporary community notebook capacity with its limits. There is no dependable, unlimited, always-on free cloud GPU suitable for processing arbitrary two-hour uploads.

## Recommended route: use an existing computer as the private server

1. Run the Docker Compose backend on a desktop/laptop the owner already has.
2. Keep uploaded files, SQLite database, Redis queue, model weights and outputs on that computer's disk.
3. Start with CPU-compatible quantized models; automatically use CUDA if a supported NVIDIA GPU is already installed.
4. Keep the Android app and computer on the same Wi-Fi network. Enter the computer's LAN address as the API URL (for example, `http://192.168.1.20:8000`). This is for trusted home-network testing only; do not expose this unauthenticated API to the public internet.
5. The computer must remain powered on and the worker running while a video is processed. CPU processing can take many hours and may be slower than the video duration.

This avoids recurring cloud GPU, API, and domain costs. It is not available when the computer is off or the phone is away from the same network.

## Free hosted compute is for experiments, not production

- Google Colab offers free GPU/TPU access, but resources are not guaranteed, limits fluctuate, and free runtimes are intended for interactive notebook use. Google explicitly says free managed runtimes may be terminated when used as a web service or remote worker. Do not deploy the DUBFA API/worker on a free Colab runtime.
- Kaggle/other community notebooks can be used for manual model tests where their current terms and quotas permit, but they are not a permanent public API endpoint.
- Hugging Face free CPU/ZeroGPU options have resource or daily-use limits and are not an always-on two-hour dubbing backend.

## CPU-first inference approach

- ASR: use faster-whisper with a small or base multilingual model, int8 CPU quantization for an initial demo. Large-v3 is an optional later quality test, not the default CPU choice.
- Diarization: treat speaker diarization as an optional stage until a model that runs within the available RAM/CPU budget has been benchmarked. Do not promise reliable multi-speaker separation until tested.
- Translation: use a locally downloaded multilingual-to-Persian model only after measuring RAM and speed on the owner's machine.
- TTS: use locally stored Persian voice models with their licenses/attribution recorded. Assign a stable voice per detected speaker; do not clone identifiable real voices without explicit consent.
- Processing: split long media into short segments, persist stage checkpoints, and resume after worker restarts. Do not load an entire two-hour video/audio tensor into RAM.

## Safety and privacy before remote access

The current API has no user authentication or per-user authorization. Keep it on localhost/LAN only. Before enabling remote access, add authentication, HTTPS, upload quotas, per-user job isolation, rate limits, secure file downloads and cleanup/retention controls. Do not open router ports or publish this API as-is.

## Honest service limits

A free local deployment can process a two-hour file eventually if the computer has enough disk/RAM and the pipeline supports chunked resume. It cannot promise a completion time. If the owner has no computer to host the models, a fully automatic, always-available Android cloud service at zero cost cannot be guaranteed; only limited manual experiments on free notebooks are realistic.

## Current implementation status

The repository has a FastAPI API, Redis/RQ queue, SQLite job store, FFprobe validation, Docker Compose and Android client integration. `backend/pipeline.py` is still a stub. This plan is documentation and architecture guidance; it does not claim that ASR, diarization, translation, Persian TTS or final MP4 dubbing is already implemented.
