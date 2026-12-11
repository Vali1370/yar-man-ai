# DUBFA AI — Persian video dubbing for Android

A starter workspace for an Android app that uploads videos (target duration up to 2 hours), requests Persian dubbing, tracks processing, and downloads the finished MP4.

## Current status
This commit establishes the project structure and API contract. It is **not yet a working AI dubbing service**: speech recognition, speaker diarization, Persian translation, Persian text-to-speech, timing alignment and audio/video muxing must be connected to licensed services/models.

## Architecture
- `android/`: Android client (Kotlin + Jetpack Compose).
- `backend/`: FastAPI upload/job API and pipeline adapter.
- `.github/workflows/android-build.yml`: build the Android debug APK in GitHub Actions.

## Backend local development
```bash
cd dubfa-ai/backend
python -m venv .venv
# activate the environment, then:
pip install -r requirements.txt
uvicorn app:app --reload --host 0.0.0.0 --port 8000
```

## Android build
Open `dubfa-ai/android` in Android Studio, or run the GitHub Actions workflow. Configure the backend URL in the Android app before testing on a physical device.

## Production requirements
Two-hour video support requires object storage, resumable uploads, a background job queue, worker processes, cleanup/retention policies, authentication, rate limits, monitoring and cost controls. Never commit API keys; use GitHub Actions secrets or a production secret manager.

Only dub videos you own or are authorized to process. Voice cloning must require the speaker's explicit permission.
