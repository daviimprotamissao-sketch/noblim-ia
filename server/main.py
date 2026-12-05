"""Render-friendly Noblim control-plane API; inference runs on a Noblim worker."""
from fastapi import FastAPI, File, Header, HTTPException, UploadFile
from pydantic import BaseModel, Field

from server.auth import AuthenticationConfigurationError, InvalidBearerToken, authenticate
from server.capabilities import snapshot
from server.runtime import (
    MAX_MEDIA_UPLOAD_BYTES,
    RuntimeUnavailable,
    generate as runtime_generate,
    process_media as runtime_process_media,
)

app = FastAPI(title="Noblim API", version="0.4.0")


class GenerateRequest(BaseModel):
    prompt: str = Field(min_length=1, max_length=12000)
    max_new_tokens: int = Field(default=128, ge=1, le=256)


def require_user(authorization: str | None) -> None:
    try:
        authenticate(authorization)
    except AuthenticationConfigurationError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
    except InvalidBearerToken as exc:
        raise HTTPException(status_code=401, detail="Unauthorized") from exc


async def read_media_upload(upload: UploadFile) -> bytes:
    data = await upload.read(MAX_MEDIA_UPLOAD_BYTES + 1)
    await upload.close()
    if len(data) > MAX_MEDIA_UPLOAD_BYTES:
        raise HTTPException(status_code=413, detail="Upload exceeds 20 MiB")
    if not data:
        raise HTTPException(status_code=400, detail="Empty media upload")
    return data


@app.get("/health")
def health():
    return {"status": "ok", "service": "noblim-api"}


@app.get("/v1/models")
def models():
    language = snapshot()["language"]
    return {"data": [{"id": "onepipe", "owned_by": "noblim", "status": language["status"]}]}


@app.get("/v1/capabilities")
def capabilities():
    return snapshot()


@app.post("/v1/generate")
def generate(request: GenerateRequest, authorization: str | None = Header(default=None)):
    require_user(authorization)
    try:
        return runtime_generate(request.prompt, request.max_new_tokens)
    except RuntimeUnavailable as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc


@app.post("/v1/media/audio/prepare")
async def audio_prepare(file: UploadFile = File(...), authorization: str | None = Header(default=None)):
    require_user(authorization)
    data = await read_media_upload(file)
    try:
        return runtime_process_media("audio", data, file.filename or "upload.audio", file.content_type or "")
    except RuntimeUnavailable as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc


@app.post("/v1/media/video/keyframes")
async def video_keyframes(file: UploadFile = File(...), authorization: str | None = Header(default=None)):
    require_user(authorization)
    data = await read_media_upload(file)
    try:
        return runtime_process_media("video", data, file.filename or "upload.video", file.content_type or "")
    except RuntimeUnavailable as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
