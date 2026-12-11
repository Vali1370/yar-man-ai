"""Small persistent SQLite job store shared by the API and RQ worker."""
import os
import sqlite3
from pathlib import Path

DATA_DIR = Path(os.getenv("DUBFA_DATA_DIR", str(Path(__file__).parent / "data")))
DATA_DIR.mkdir(parents=True, exist_ok=True)
DB_PATH = DATA_DIR / "jobs.sqlite3"

def connect():
    db = sqlite3.connect(DB_PATH, timeout=30)
    db.row_factory = sqlite3.Row
    return db

def init_db():
    with connect() as db:
        db.execute("""
            CREATE TABLE IF NOT EXISTS jobs (
                job_id TEXT PRIMARY KEY,
                status TEXT NOT NULL,
                progress INTEGER NOT NULL DEFAULT 0,
                message TEXT NOT NULL,
                download_url TEXT,
                source_path TEXT NOT NULL,
                created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
            )
        """)

def create_job(job_id, source_path):
    with connect() as db:
        db.execute(
            "INSERT INTO jobs(job_id,status,progress,message,source_path) VALUES(?,?,?,?,?)",
            (job_id, "queued", 0, "ویدئو دریافت شد؛ در صف پردازش قرار گرفت", source_path),
        )

def update_job(job_id, **fields):
    allowed = {"status", "progress", "message", "download_url"}
    updates = {key: value for key, value in fields.items() if key in allowed}
    if not updates:
        return
    assignments = ", ".join(f"{key}=?" for key in updates)
    values = list(updates.values()) + [job_id]
    with connect() as db:
        db.execute(
            f"UPDATE jobs SET {assignments}, updated_at=CURRENT_TIMESTAMP WHERE job_id=?",
            values,
        )

def get_job(job_id):
    with connect() as db:
        row = db.execute(
            "SELECT job_id,status,progress,message,download_url FROM jobs WHERE job_id=?",
            (job_id,),
        ).fetchone()
    return dict(row) if row else None
