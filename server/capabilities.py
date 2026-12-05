"""Honest capability registry; unavailable modalities are never advertised as ready."""
import os


def snapshot() -> dict:
    return {
        "language": {
            "id": "onepipe",
            "status": "configured" if os.getenv("ONEPIPE_RUNTIME_URL") and os.getenv("ONEPIPE_RUNTIME_TOKEN") else "not_configured",
        },
        "image": {"status": "not_implemented"},
        "audio": {"status": "not_implemented"},
        "video": {"status": "not_implemented"},
    }
