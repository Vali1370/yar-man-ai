import asyncio
import os
import uuid
from pathlib import Path

from fastapi import FastAPI, UploadFile, File, HTTPException
from fastapi.responses import FileResponse
from redis import Redis
from rq import Queue

from jobs import create_job, get_job, init_db, update_job
from media import MediaProbeError, probe_video

BASE = Path(__file__).parent
DATA_DIR = Path(os.getenv("DUBFA_DATA_DIR", str(BASE / "data")))
INBOX = Path(os.getenv("DUBFA_UPLOAD_DIR", str(DATA_DIR / "uploads")))
OUTBOX = Path(os.getenv("DUBFA_OUTPUT_DIR", str(DATA_DIR / "outputs")))
for directory in (DATA_DIR, INBOX, OUTBOX):
    directory.mkdir(parents=True, exist_ok=True)

REDIS_URL = os.getenv("REDIS_URL", "redis://localhost:6379/0")
redis_connection = Redis.from_url(REDIS_URL)
queue = Queue("dubbing", connection=redis_connection, default_timeout=60 * 60 * 3)

app = FastAPI(title="DUBFA AI API", version="0.2.0")
ALLOWED = {".mp4", ".mov", ".mkv", ".webm", ".m4v", ".avi"}
MAX_UPLOAD_BYTES = int(os.getenv("MAX_UPLOAD_BYTES", str(8 * 1024**3)))
MAX_VIDEO_SECONDS = int(os.getenv("MAX_VIDEO_SECONDS", "7200"))

@app.on_event("startup")
def startup():
    init_db()

@app.get("/health")
def health():
    try:
        redis_connection.ping()
        return {"ok": True, "queue": "connected"}
    except Exception:
        raise HTTPException(503, "صف پردازش در دسترس نیست")

@app.post("/jobs")
async def create_dubbing_job(file: UploadFile = File(...)):
    suffix = Path(file.filename or "video.mp4").suffix.lower()
    if suffix not in ALLOWED:
        raise HTTPException(415, "فرمت ویدئو پشتیبانی نمی‌شود")

    job_id = uuid.uuid4().hex
    target = INBOX / f"{job_id}{suffix}"
    size = 0
    try:
        with target.open("wb") as stream:
            while chunk := await file.read(1024 * 1024):
                size += len(chunk)
                if size > MAX_UPLOAD_BYTES:
                    raise HTTPException(413, "حجم فایل از حد مجاز سرور بیشتر است")
                stream.write(chunk)
    except Exception:
        target.unlink(missing_ok=True)
        raise
    finally:
        await file.close()

    try:
        media_info = await asyncio.to_thread(probe_video, str(target))
    except MediaProbeError as exc:
        target.unlink(missing_ok=True)
        raise HTTPException(422, str(exc))
    except RuntimeError:
        target.unlink(missing_ok=True)
        raise HTTPException(503, "ابزار بررسی ویدئو روی سرور نصب نیست")

    if media_info["duration_seconds"] > MAX_VIDEO_SECONDS:
        target.unlink(missing_ok=True)
        raise HTTPException(413, "مدت ویدئو بیشتر از سقف دو ساعت است")

    create_job(job_id, str(target))
    try:
        queue.enqueue("worker.process_job", job_id, str(target), job_timeout=60 * 60 * 3)
    except Exception:
        update_job(job_id, status="failed", message="صف پردازش در دسترس نیست")
        target.unlink(missing_ok=True)
        raise HTTPException(503, "امکان ثبت کار در صف پردازش وجود ندارد")
    return {"job_id": job_id}

@app.get("/jobs/{job_id}")
def read_job(job_id: str):
    job = get_job(job_id)
    if not job:
        raise HTTPException(404, "پروژه پیدا نشد")
    return job

@app.get("/jobs/{job_id}/download")
def download_job(job_id: str):
    job = get_job(job_id)
    if not job or job["status"] != "completed":
        raise HTTPException(404, "خروجی هنوز آماده نیست")
    target = OUTBOX / f"{job_id}.mp4"
    if not target.is_file():
        raise HTTPException(404, "فایل خروجی پیدا نشد")
    return FileResponse(target, media_type="video/mp4", filename="DUBFA-dubbed.mp4")
