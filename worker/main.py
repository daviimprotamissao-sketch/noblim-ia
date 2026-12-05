"""Minimal authenticated inference worker for an actual Onepipe checkpoint."""
import os
from contextlib import asynccontextmanager

import torch
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

from onepipe.model import ModelConfig, OnepipeLM
from onepipe.tokenizer import ByteTokenizer

MODEL = None
TOKENIZER = ByteTokenizer()
DEVICE = "cpu"


def load_checkpoint():
    global MODEL, DEVICE
    checkpoint_path = os.getenv("ONEPIPE_CHECKPOINT", "").strip()
    if not checkpoint_path or not os.path.isfile(checkpoint_path):
        return
    checkpoint = torch.load(checkpoint_path, map_location="cpu", weights_only=True)
    if checkpoint.get("format") != "onepipe-checkpoint-v1" or checkpoint.get("tokenizer") != "utf8-byte-v1":
        raise RuntimeError("Unsupported Onepipe checkpoint format")
    model = OnepipeLM(ModelConfig(**checkpoint["config"]))
    model.load_state_dict(checkpoint["state_dict"], strict=True)
    DEVICE = "cuda" if torch.cuda.is_available() else "cpu"
    MODEL = model.to(DEVICE).eval()


@asynccontextmanager
async def lifespan(app: FastAPI):
    load_checkpoint()
    yield


app = FastAPI(title="Onepipe Inference Worker", version="0.1.0", lifespan=lifespan)


class GenerateRequest(BaseModel):
    prompt: str = Field(min_length=1, max_length=12000)
    max_new_tokens: int = Field(default=128, ge=1, le=256)


@app.get("/health")
def health():
    loaded = MODEL is not None
    return {
        "status": "ready" if loaded else "not_ready",
        "model_loaded": loaded,
        "device": DEVICE,
    }


@app.post("/v1/generate")
def generate(request: GenerateRequest, authorization: str | None = Header(default=None)):
    expected = os.getenv("NOBLIM_WORKER_TOKEN", "").strip()
    if not expected:
        raise HTTPException(status_code=503, detail="Worker token is not configured")
    if authorization != f"Bearer {expected}":
        raise HTTPException(status_code=401, detail="Unauthorized")
    if MODEL is None:
        raise HTTPException(status_code=503, detail="No trained Onepipe checkpoint is loaded")

    encoded = TOKENIZER.encode(request.prompt)
    prompt_tokens = encoded[-MODEL.config.block_size:]
    if not prompt_tokens:
        prompt_tokens = [32]
    input_ids = torch.tensor([prompt_tokens], dtype=torch.long, device=DEVICE)
    with torch.inference_mode():
        output = MODEL.generate(input_ids, max_new_tokens=request.max_new_tokens, temperature=0.8)
    generated = output[0, len(prompt_tokens):].tolist()
    return {"text": TOKENIZER.decode(generated), "model": "onepipe", "device": DEVICE}
