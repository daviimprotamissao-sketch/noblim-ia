"""Render-friendly Noblim control-plane API; inference runs on a Noblim worker."""
import os
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field
from server.auth import AuthenticationConfigurationError, InvalidBearerToken, authenticate
from server.capabilities import snapshot
from server.runtime import RuntimeUnavailable, generate as runtime_generate

app = FastAPI(title="Noblim API", version="0.2.0")


class GenerateRequest(BaseModel):
    prompt: str = Field(min_length=1, max_length=12000)
    max_new_tokens: int = Field(default=128, ge=1, le=1024)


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
    try:
        authenticate(authorization)
    except AuthenticationConfigurationError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
    except InvalidBearerToken as exc:
        raise HTTPException(status_code=401, detail="Unauthorized") from exc
    try:
        return runtime_generate(request.prompt, request.max_new_tokens)
    except RuntimeUnavailable as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
