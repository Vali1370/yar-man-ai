import uuid
from pathlib import Path
from fastapi import FastAPI, UploadFile, File, HTTPException, BackgroundTasks
from fastapi.responses import FileResponse
from pipeline import process_video

BASE = Path(__file__).parent
INBOX, OUTBOX = BASE / "uploads", BASE / "outputs"
INBOX.mkdir(exist_ok=True)
OUTBOX.mkdir(exist_ok=True)

app = FastAPI(title="DUBFA AI API", version="0.1.0")
jobs = {}
ALLOWED = {".mp4", ".mov", ".mkv", ".webm", ".m4v", ".avi"}
MAX_UPLOAD_BYTES = 8 * 1024**3  # Configure for your host/storage plan.

def run_job(job_id: str, source: Path):
    target = OUTBOX / f"{job_id}.mp4"
    jobs[job_id].update(status="processing", progress=1, message="پردازش شروع شد")
    try:
        process_video(str(source), str(target),
                      lambda pct, msg: jobs[job_id].update(progress=int(pct), message=str(msg)))
        if not target.is_file():
            raise RuntimeError("Pipeline did not produce an MP4 file")
        jobs[job_id].update(status="completed", progress=100,
                            message="دوبله آماده دانلود است",
                            download_url=f"/jobs/{job_id}/download")
    except Exception as exc:
        jobs[job_id].update(status="failed", message=str(exc), progress=0)

@app.get("/health")
def health():
    return {"ok": True}

@app.post("/jobs")
async def create_job(background_tasks: BackgroundTasks, file: UploadFile = File(...)):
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
    jobs[job_id] = {"status": "queued", "progress": 0,
                    "message": "ویدئو دریافت شد", "download_url": None}
    background_tasks.add_task(run_job, job_id, target)
    return {"job_id": job_id}

@app.get("/jobs/{job_id}")
def get_job(job_id: str):
    if job_id not in jobs:
        raise HTTPException(404, "پروژه پیدا نشد")
    return {"job_id": job_id, **jobs[job_id]}

@app.get("/jobs/{job_id}/download")
def download_job(job_id: str):
    if job_id not in jobs or jobs[job_id]["status"] != "completed":
        raise HTTPException(404, "خروجی هنوز آماده نیست")
    target = OUTBOX / f"{job_id}.mp4"
    if not target.exists():
        raise HTTPException(404, "فایل خروجی پیدا نشد")
    return FileResponse(target, media_type="video/mp4", filename="DUBFA-dubbed.mp4")
