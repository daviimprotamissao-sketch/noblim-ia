"""Client for a separately hosted, Noblim-controlled Onepipe inference worker."""
import json
import os
from urllib.error import HTTPError, URLError
from urllib.parse import urlparse
from urllib.request import Request, urlopen

import httpx

MAX_MEDIA_UPLOAD_BYTES = 20 * 1024 * 1024


class RuntimeUnavailable(RuntimeError):
    pass


def _worker_config() -> tuple[str, str]:
    base_url = os.getenv("ONEPIPE_RUNTIME_URL", "").strip().rstrip("/")
    if not base_url:
        raise RuntimeUnavailable("Onepipe inference worker is not configured")
    parsed = urlparse(base_url)
    local_hosts = {"localhost", "127.0.0.1", "::1"}
    if parsed.scheme != "https" and not (parsed.scheme == "http" and parsed.hostname in local_hosts):
        raise RuntimeUnavailable("ONEPIPE_RUNTIME_URL must use HTTPS outside localhost")
    if not parsed.hostname or parsed.username or parsed.password or parsed.query or parsed.fragment:
        raise RuntimeUnavailable("ONEPIPE_RUNTIME_URL is invalid")
    token = os.getenv("ONEPIPE_RUNTIME_TOKEN", "").strip()
    if not token:
        raise RuntimeUnavailable("Onepipe inference worker token is not configured")
    return base_url, token


def generate(prompt: str, max_new_tokens: int) -> dict:
    base_url, token = _worker_config()
    payload = json.dumps({"prompt": prompt, "max_new_tokens": max_new_tokens}).encode("utf-8")
    request = Request(
        base_url + "/v1/generate", data=payload,
        headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urlopen(request, timeout=60) as response:
            result = json.loads(response.read().decode("utf-8"))
    except (HTTPError, URLError, TimeoutError, OSError, ValueError) as exc:
        raise RuntimeUnavailable("Onepipe inference worker request failed") from exc
    if not isinstance(result, dict) or not isinstance(result.get("text"), str):
        raise RuntimeUnavailable("Onepipe inference worker returned an invalid response")
    return {"text": result["text"], "model": "onepipe"}


def process_media(kind: str, data: bytes, filename: str, content_type: str) -> dict:
    """Forward a bounded media upload to the private worker without exposing its token."""
    if kind not in {"audio", "video"}:
        raise RuntimeUnavailable("Unsupported media operation")
    if not data or len(data) > MAX_MEDIA_UPLOAD_BYTES:
        raise RuntimeUnavailable("Media upload must be between 1 byte and 20 MiB")
    base_url, token = _worker_config()
    path = "/v1/media/audio/prepare" if kind == "audio" else "/v1/media/video/keyframes"
    try:
        with httpx.Client(timeout=90, follow_redirects=False) as client:
            response = client.post(
                base_url + path,
                headers={"Authorization": f"Bearer {token}"},
                files={"file": (filename, data, content_type or "application/octet-stream")},
            )
            response.raise_for_status()
            result = response.json()
    except (httpx.HTTPError, ValueError) as exc:
        raise RuntimeUnavailable(f"Onepipe {kind} preprocessing request failed") from exc
    if not isinstance(result, dict) or result.get("status") != "preprocessed":
        raise RuntimeUnavailable(f"Onepipe worker returned an invalid {kind} result")
    return result
