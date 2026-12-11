"""Validate uploaded media metadata with FFprobe before queueing work."""
import json
import subprocess
from pathlib import Path


class MediaProbeError(ValueError):
    pass


def probe_video(path: str, timeout_seconds: int = 90) -> dict:
    source = Path(path)
    if not source.is_file():
        raise MediaProbeError("فایل ویدئو پیدا نشد")

    command = [
        "ffprobe", "-v", "error",
        "-show_entries", "format=duration,format_name:stream=codec_type,codec_name,duration",
        "-of", "json", str(source),
    ]
    try:
        result = subprocess.run(
            command, check=True, capture_output=True, text=True,
            timeout=timeout_seconds,
        )
        metadata = json.loads(result.stdout)
    except FileNotFoundError as exc:
        raise RuntimeError("ffprobe is not installed on the API host") from exc
    except (subprocess.CalledProcessError, subprocess.TimeoutExpired, json.JSONDecodeError) as exc:
        raise MediaProbeError("فایل ویدئو قابل خواندن نیست") from exc

    streams = metadata.get("streams", [])
    video_streams = [stream for stream in streams if stream.get("codec_type") == "video"]
    if not video_streams:
        raise MediaProbeError("فایل انتخاب‌شده دارای تصویر ویدئویی نیست")

    format_info = metadata.get("format", {})
    duration_value = format_info.get("duration")
    if duration_value is None:
        durations = [s.get("duration") for s in streams if s.get("duration")]
        duration_value = max(durations, key=float) if durations else None
    try:
        duration = float(duration_value)
    except (TypeError, ValueError):
        raise MediaProbeError("مدت ویدئو قابل تشخیص نیست")
    if duration <= 0:
        raise MediaProbeError("مدت ویدئو معتبر نیست")

    return {
        "duration_seconds": duration,
        "format_name": format_info.get("format_name"),
        "video_codec": video_streams[0].get("codec_name"),
    }
