"""RQ worker entry point. Run with: rq worker --url $REDIS_URL dubbing"""
import os
from pathlib import Path
from jobs import init_db, update_job
from pipeline import process_video

def process_job(job_id: str, source_path: str):
    init_db()
    source = Path(source_path)
    data_dir = Path(os.getenv("DUBFA_DATA_DIR", str(Path(__file__).parent / "data")))
    output_dir = Path(os.getenv("DUBFA_OUTPUT_DIR", str(data_dir / "outputs")) )
    output_dir.mkdir(parents=True, exist_ok=True)
    target = output_dir / f"{job_id}.mp4"
    update_job(job_id, status="processing", progress=1, message="پردازش شروع شد")
    try:
        process_video(
            str(source), str(target),
            lambda pct, msg: update_job(job_id, progress=max(0, min(99, int(pct))), message=str(msg)),
        )
        if not target.is_file() or target.stat().st_size == 0:
            raise RuntimeError("Pipeline did not produce a valid MP4 file")
        update_job(job_id, status="completed", progress=100,
                   message="دوبله آماده دانلود است",
                   download_url=f"/jobs/{job_id}/download")
    except Exception as exc:
        update_job(job_id, status="failed", progress=0,
                   message=f"پردازش ناموفق بود: {exc}")
        raise
