"""Report model inference and media preprocessing separately and honestly."""
import os
import shutil


def snapshot() -> dict:
    ffmpeg_ready = bool(shutil.which("ffmpeg") and shutil.which("ffprobe"))
    return {
        "language": {
            "id": "onepipe",
            "status": "configured" if os.getenv("ONEPIPE_RUNTIME_URL") and os.getenv("ONEPIPE_RUNTIME_TOKEN") else "not_configured",
        },
        "image": {"preprocessing": "not_implemented", "understanding": "not_implemented", "generation": "not_implemented"},
        "audio": {
            "preprocessing": "ready" if ffmpeg_ready else "not_configured",
            "speech_to_text": "not_implemented",
            "generation": "not_implemented",
        },
        "video": {
            "keyframe_extraction": "ready" if ffmpeg_ready else "not_configured",
            "understanding": "not_implemented",
            "generation": "not_implemented",
        },
    }
