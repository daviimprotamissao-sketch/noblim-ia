"""Authenticated Onepipe inference and bounded media-preprocessing worker."""
import hmac
import os
from contextlib import asynccontextmanager

import torch
from fastapi import FastAPI, File, Header, HTTPException, UploadFile
from pydantic import BaseModel, Field

from onepipe.model import ModelConfig, OnepipeLM
from onepipe.tokenizer import ByteTokenizer
from onepipe.tokenizer_bpe import BPETokenizer
from worker.media_tools import MAX_UPLOAD_BYTES, MediaToolError, extract_video_keyframes, prepare_audio

MODEL = None
TOKENIZER = ByteTokenizer()
DEVICE = "cpu"


def load_checkpoint():
    global MODEL, DEVICE
    checkpoint_path = os.getenv("ONEPIPE_CHECKPOINT", "").strip()
    if not checkpoint_path or not os.path.isfile(checkpoint_path):
        return
    checkpoint = torch.load(checkpoint_path, map_location="cpu", weights_only=True)
    global TOKENIZER
    checkpoint_format = checkpoint.get("format")
    if checkpoint_format == "onepipe-checkpoint-v1" and checkpoint.get("tokenizer") == "utf8-byte-v1":
        TOKENIZER = ByteTokenizer()
    elif checkpoint_format == "onepipe-checkpoint-v2" and checkpoint.get("tokenizer") == "onepipe-bpe-v1":
        TOKENIZER = BPETokenizer.from_dict(checkpoint["tokenizer_state"])
    else:
        raise RuntimeError("Unsupported Onepipe checkpoint format/tokenizer")
    model = OnepipeLM(ModelConfig(**checkpoint["config"]))
    model.load_state_dict(checkpoint["state_dict"], strict=True)
    DEVICE = "cuda" if torch.cuda.is_available() else "cpu"
    MODEL = model.to(DEVICE).eval()


@asynccontextmanager
async def lifespan(app: FastAPI):
    load_checkpoint()
    yield


app = FastAPI(title="Onepipe Inference Worker", version="0.2.0", lifespan=lifespan)


class GenerateRequest(BaseModel):
    prompt: str = Field(min_length=1, max_length=12000)
    max_new_tokens: int = Field(default=128, ge=1, le=256)


def build_chat_prompt(user_prompt: str) -> str:
    """Use the same supervised conversation template as onepipe.instruct."""
    return f"Usuário: {user_prompt.strip()}\nNoblim: "


def require_worker_token(authorization: str | None) -> None:
    expected = os.getenv("NOBLIM_WORKER_TOKEN", "").strip()
    if not expected:
        raise HTTPException(status_code=503, detail="Worker token is not configured")
    supplied = authorization[7:].strip() if authorization and authorization.startswith("Bearer ") else ""
    if not supplied or not hmac.compare_digest(supplied, expected):
        raise HTTPException(status_code=401, detail="Unauthorized")


def safe_suffix(filename: str | None, allowed: set[str]) -> str:
    suffix = os.path.splitext(filename or "")[1].lower()
    return suffix if suffix in allowed else ".media"


async def read_bounded_upload(upload: UploadFile) -> bytes:
    data = await upload.read(MAX_UPLOAD_BYTES + 1)
    await upload.close()
    if len(data) > MAX_UPLOAD_BYTES:
        raise HTTPException(status_code=413, detail="Upload exceeds 20 MiB")
    return data


@app.get("/health")
def health():
    loaded = MODEL is not None
    return {"status": "ready" if loaded else "not_ready", "model_loaded": loaded, "device": DEVICE}


@app.post("/v1/generate")
def generate(request: GenerateRequest, authorization: str | None = Header(default=None)):
    require_worker_token(authorization)
    if MODEL is None:
        raise HTTPException(status_code=503, detail="No trained Onepipe checkpoint is loaded")
    encoded = TOKENIZER.encode(build_chat_prompt(request.prompt))
    prompt_tokens = encoded[-MODEL.config.block_size:]
    if not prompt_tokens:
        prompt_tokens = [32]
    input_ids = torch.tensor([prompt_tokens], dtype=torch.long, device=DEVICE)
    with torch.inference_mode():
        output = MODEL.generate(input_ids, max_new_tokens=request.max_new_tokens, temperature=0.8)
    generated = output[0, len(prompt_tokens):].tolist()
    return {"text": TOKENIZER.decode(generated), "model": "onepipe", "device": DEVICE}


@app.post("/v1/media/audio/prepare")
async def audio_prepare(file: UploadFile = File(...), authorization: str | None = Header(default=None)):
    require_worker_token(authorization)
    data = await read_bounded_upload(file)
    try:
        return prepare_audio(data, safe_suffix(file.filename, {".wav", ".mp3", ".m4a", ".ogg", ".flac", ".aac"}))
    except MediaToolError as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc


@app.post("/v1/media/video/keyframes")
async def video_keyframes(file: UploadFile = File(...), authorization: str | None = Header(default=None)):
    require_worker_token(authorization)
    data = await read_bounded_upload(file)
    try:
        return extract_video_keyframes(data, safe_suffix(file.filename, {".mp4", ".mov", ".mkv", ".webm", ".avi"}))
    except MediaToolError as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc
