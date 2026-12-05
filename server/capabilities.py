"""Report model inference and media preprocessing separately and honestly."""
import os


def snapshot() -> dict:
    worker_configured = bool(os.getenv("ONEPIPE_RUNTIME_URL") and os.getenv("ONEPIPE_RUNTIME_TOKEN"))
    worker_status = "worker_dependent" if worker_configured else "not_configured"
    return {
        "language": {
            "id": "onepipe",
            "status": "configured" if worker_configured else "not_configured",
        },
        "image": {"preprocessing": "not_implemented", "understanding": "not_implemented", "generation": "not_implemented"},
        "audio": {
            "preprocessing": worker_status,
            "speech_to_text": "not_implemented",
            "generation": "not_implemented",
        },
        "video": {
            "keyframe_extraction": worker_status,
            "understanding": "not_implemented",
            "generation": "not_implemented",
        },
    }
