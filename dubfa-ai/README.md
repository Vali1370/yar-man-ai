# DUBFA AI — Persian video dubbing for Android

Android client and cloud-backend starter for uploading a video (target: up to 2 hours), requesting Persian dubbing, tracking progress and downloading an MP4 result.

## Current direction: phone-only, zero recurring cost

The owner has only an Android phone and requires a zero-cost solution. The target architecture is now on-device Android inference, not a rented cloud server. See [PHONE_ONLY_PLAN.md](PHONE_ONLY_PLAN.md) for the staged migration and limitations. The existing app still contains the earlier API upload flow; the phone-only pipeline has not yet been implemented.

## Current implementation status

- Android app: video selection, configurable API URL, multipart upload, job polling and MP4 download.
- Backend API: streaming upload to disk, file-type/size checks and job status/download endpoints.
- Job infrastructure: Redis + RQ background queue and SQLite job records that survive API restarts when the data volume is persistent.
- AI dubbing: **not connected yet**. `backend/pipeline.py` is deliberately an adapter stub and raises `NotImplementedError`. No speech recognition, speaker separation, translation or Persian voice generation is currently performed.

## Architecture

- `android/`: Kotlin + Jetpack Compose Android client.
- `backend/app.py`: FastAPI upload and job API.
- `backend/jobs.py`: persistent SQLite job store.
- `backend/worker.py`: RQ worker entry point.
- `backend/pipeline.py`: integration boundary for the future dubbing engine.
- `backend/docker-compose.yml`: local API + Redis + worker deployment.
- `.github/workflows/dubfa-android.yml`: Android debug APK build.

## Run the backend locally with Docker

From `dubfa-ai/backend`:

```bash
docker compose up --build
```

The API listens on port 8000. Check `GET /health`; it should report that the queue is connected. The API and worker share a persistent Docker volume for uploaded videos, generated outputs and SQLite job records.

For a Python-only development environment, install `requirements.txt`, start Redis, then run the API with `uvicorn app:app --host 0.0.0.0 --port 8000` and a separate worker with `rq worker --url redis://localhost:6379/0 dubbing`.

## Important limitations before production

This is a deployment scaffold, not a production-ready two-hour video service. Before public launch it still needs:
- a real ASR + speaker diarization + Persian translation + TTS + timing/audio-mixing + FFmpeg pipeline;
- object storage and resumable uploads instead of relying on one shared local disk;
- authentication, per-user authorization, rate limits and upload quotas;
- cleanup/retention policies, monitoring, backups and cost controls;
- HTTPS termination and reverse-proxy upload/time limits.

Never commit API keys; use a secret manager or host-provided environment secrets. Only dub content you own or are authorized to process. Voice cloning must require explicit permission from the person whose voice is being cloned.
