import tempfile
import unittest
from pathlib import Path

import jobs


class JobStoreTests(unittest.TestCase):
    def setUp(self):
        self.temp_dir = tempfile.TemporaryDirectory()
        self.original_db_path = jobs.DB_PATH
        jobs.DB_PATH = Path(self.temp_dir.name) / "jobs.sqlite3"
        jobs.init_db()

    def tearDown(self):
        jobs.DB_PATH = self.original_db_path
        self.temp_dir.cleanup()

    def test_job_state_persists_and_updates(self):
        jobs.create_job("job-123", "/data/uploads/input.mp4")
        queued = jobs.get_job("job-123")
        self.assertEqual(queued["status"], "queued")
        self.assertEqual(queued["progress"], 0)

        jobs.update_job("job-123", status="processing", progress=42, message="در حال پردازش")
        current = jobs.get_job("job-123")
        self.assertEqual(current["status"], "processing")
        self.assertEqual(current["progress"], 42)
        self.assertEqual(current["message"], "در حال پردازش")

    def test_unknown_job_returns_none(self):
        self.assertIsNone(jobs.get_job("missing"))


if __name__ == "__main__":
    unittest.main()
