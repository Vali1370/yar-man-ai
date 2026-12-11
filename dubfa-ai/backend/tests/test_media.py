import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from types import SimpleNamespace

from media import MediaProbeError, probe_video


class MediaProbeTests(unittest.TestCase):
    def test_reads_video_duration_and_codec(self):
        with tempfile.NamedTemporaryFile() as video:
            payload = {
                "format": {"duration": "3600", "format_name": "mov,mp4"},
                "streams": [{"codec_type": "video", "codec_name": "h264"}],
            }
            completed = SimpleNamespace(stdout=json.dumps(payload))
            with patch("media.subprocess.run", return_value=completed):
                result = probe_video(video.name)
        self.assertEqual(result["duration_seconds"], 3600)
        self.assertEqual(result["video_codec"], "h264")

    def test_rejects_audio_only_file(self):
        with tempfile.NamedTemporaryFile() as video:
            payload = {
                "format": {"duration": "90"},
                "streams": [{"codec_type": "audio", "codec_name": "aac"}],
            }
            completed = SimpleNamespace(stdout=json.dumps(payload))
            with patch("media.subprocess.run", return_value=completed):
                with self.assertRaises(MediaProbeError):
                    probe_video(video.name)


if __name__ == "__main__":
    unittest.main()
