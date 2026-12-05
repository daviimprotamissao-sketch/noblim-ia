"""Bounded, local media preprocessing for the Onepipe worker.

These tools decode/normalize media only. They do not claim speech recognition,
visual understanding, audio generation, or video generation.
"""
import base64
import json
import shutil
import subprocess
import tempfile
from pathlib import Path

MAX_UPLOAD_BYTES = 20 * 1024 * 1024
MAX_AUDIO_SECONDS = 30
MAX_VIDEO_SECONDS = 30
MAX_VIDEO_FRAMES = 8
MAX_MEDIA_DIMENSION = 3840
MAX_AUDIO_CHANNELS = 8
MAX_AUDIO_SAMPLE_RATE = 192000


class MediaToolError(ValueError):
    pass


def _run(command: list[str], timeout: int = 45) -> subprocess.CompletedProcess:
    if not shutil.which(command[0]):
        raise MediaToolError(f"Required media binary is unavailable: {command[0]}")
    try:
        return subprocess.run(command, check=True, capture_output=True, text=True, timeout=timeout)
    except subprocess.TimeoutExpired as exc:
        raise MediaToolError("Media processing timed out") from exc
    except subprocess.CalledProcessError as exc:
        raise MediaToolError("Media file could not be decoded") from exc


def _probe(path: Path) -> dict:
    result = _run([
        "ffprobe", "-protocol_whitelist", "file,pipe", "-max_alloc", "268435456",
        "-v", "error", "-show_entries",
        "format=duration,format_name:stream=codec_type,codec_name,width,height,sample_rate,channels",
        "-of", "json", str(path),
    ])
    try:
        return json.loads(result.stdout)
    except json.JSONDecodeError as exc:
        raise MediaToolError("Media metadata could not be read") from exc


def _store_upload(data: bytes, suffix: str, directory: str) -> Path:
    if not data or len(data) > MAX_UPLOAD_BYTES:
        raise MediaToolError("Upload must be between 1 byte and 20 MiB")
    path = Path(directory) / ("input" + suffix)
    path.write_bytes(data)
    return path


def prepare_audio(data: bytes, suffix: str = ".audio") -> dict:
    """Return probed metadata and normalized 16 kHz mono PCM WAV."""
    with tempfile.TemporaryDirectory(prefix="onepipe-audio-") as directory:
        source = _store_upload(data, suffix, directory)
        metadata = _probe(source)
        duration = float(metadata.get("format", {}).get("duration") or 0)
        streams = metadata.get("streams", [])
        audio_stream = next((item for item in streams if item.get("codec_type") == "audio"), None)
        if audio_stream is None:
            raise MediaToolError("The uploaded file contains no audio stream")
        sample_rate = int(audio_stream.get("sample_rate") or 0)
        channels = int(audio_stream.get("channels") or 0)
        if sample_rate > MAX_AUDIO_SAMPLE_RATE or channels > MAX_AUDIO_CHANNELS:
            raise MediaToolError("Audio stream exceeds supported decode limits")
        if duration <= 0 or duration > MAX_AUDIO_SECONDS:
            raise MediaToolError("Audio duration must be at most 30 seconds")
        target = Path(directory) / "normalized.wav"
        _run([
            "ffmpeg", "-nostdin", "-protocol_whitelist", "file,pipe",
            "-max_alloc", "268435456", "-threads", "1", "-v", "error",
            "-i", str(source), "-t", str(MAX_AUDIO_SECONDS), "-vn", "-ac", "1",
            "-ar", "16000", "-c:a", "pcm_s16le", "-f", "wav", str(target),
        ])
        wav = target.read_bytes()
        return {
            "status": "preprocessed", "duration_seconds": round(duration, 3),
            "sample_rate": 16000, "channels": 1, "format": "wav_pcm_s16le",
            "audio_base64": base64.b64encode(wav).decode("ascii"),
            "speech_to_text": "not_implemented", "audio_generation": "not_implemented",
        }


def extract_video_keyframes(data: bytes, suffix: str = ".video") -> dict:
    """Extract at most eight JPEG keyframes for a future vision model."""
    with tempfile.TemporaryDirectory(prefix="onepipe-video-") as directory:
        source = _store_upload(data, suffix, directory)
        metadata = _probe(source)
        duration = float(metadata.get("format", {}).get("duration") or 0)
        streams = metadata.get("streams", [])
        video_stream = next((item for item in streams if item.get("codec_type") == "video"), None)
        if video_stream is None:
            raise MediaToolError("The uploaded file contains no video stream")
        width = int(video_stream.get("width") or 0)
        height = int(video_stream.get("height") or 0)
        if width < 1 or height < 1 or width > MAX_MEDIA_DIMENSION or height > MAX_MEDIA_DIMENSION:
            raise MediaToolError("Video dimensions must not exceed 3840x3840")
        if duration <= 0 or duration > MAX_VIDEO_SECONDS:
            raise MediaToolError("Video duration must be at most 30 seconds")
        pattern = str(Path(directory) / "frame-%02d.jpg")
        _run([
            "ffmpeg", "-nostdin", "-protocol_whitelist", "file,pipe",
            "-max_alloc", "268435456", "-threads", "1", "-filter_threads", "1",
            "-v", "error", "-i", str(source),
            "-vf", "fps=1/4,scale=512:512:force_original_aspect_ratio=decrease",
            "-frames:v", str(MAX_VIDEO_FRAMES), "-q:v", "4", pattern,
        ])
        frames = sorted(Path(directory).glob("frame-*.jpg"))
        if not frames:
            raise MediaToolError("No video frames could be extracted")
        return {
            "status": "preprocessed", "duration_seconds": round(duration, 3),
            "frame_count": len(frames),
            "frames": [{"index": index, "mime_type": "image/jpeg", "image_base64": base64.b64encode(frame.read_bytes()).decode("ascii")} for index, frame in enumerate(frames)],
            "video_understanding": "not_implemented", "video_generation": "not_implemented",
        }
