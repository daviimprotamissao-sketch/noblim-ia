"""Small Render-friendly Noblim control-plane API; no fake model fallback."""
import os
from pathlib import Path
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

app = FastAPI(title="Noblim API", version="0.1.0")

class GenerateRequest(BaseModel):
    prompt: str = Field(min_length=1, max_length=12000)
    max_new_tokens: int = Field(default=128, ge=1, le=1024)

@app.get("/health")
def health():
    return {"status": "ok", "service": "noblim-api"}

@app.get("/v1/models")
def models():
    checkpoint = os.getenv("ONEPIPE_CHECKPOINT", "")
    ready = bool(checkpoint) and Path(checkpoint).is_file()
    return {"data": [{"id": "onepipe", "owned_by": "noblim", "status": "ready" if ready else "not_trained_or_not_configured"}]}

@app.post("/v1/generate")
def generate(request: GenerateRequest, authorization: str | None = Header(default=None)):
    expected = os.getenv("NOBLIM_API_TOKEN", "")
    if not expected:
        raise HTTPException(status_code=503, detail="API token is not configured")
    if authorization != f"Bearer {expected}":
        raise HTTPException(status_code=401, detail="Unauthorized")
    checkpoint = os.getenv("ONEPIPE_CHECKPOINT", "")
    if not checkpoint or not Path(checkpoint).is_file():
        raise HTTPException(status_code=503, detail="Onepipe checkpoint is not available; no response was generated")
    raise HTTPException(status_code=501, detail="Checkpoint detected, but production inference adapter is not implemented yet")
