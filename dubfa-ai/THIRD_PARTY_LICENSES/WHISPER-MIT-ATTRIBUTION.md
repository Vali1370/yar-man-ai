# whisper.cpp and Whisper tiny model attribution

DUBFA's offline speech-recognition test uses the upstream `ggml-org/whisper.cpp` Android/JNI implementation, pinned to release `v1.9.6`.

- Upstream source: https://github.com/ggml-org/whisper.cpp
- Release: https://github.com/ggml-org/whisper.cpp/tree/v1.9.6
- Code license: MIT (copyright notice: ggml authors, 2023–2026).
- Model: multilingual Whisper tiny, distributed in ggml format by the whisper.cpp project at https://huggingface.co/ggerganov/whisper.cpp
- The Whisper model weights are released under the MIT license by OpenAI; preserve the upstream license/notice when redistributing.
- The model is fetched during the reproducible Android build and its SHA-1 is checked before packaging.

This notice does not imply that DUBFA's transcription accuracy, timing or performance has been validated for every language or handset. The first target-device acceptance tests are English, Hindi and Turkish on POCO F4.
