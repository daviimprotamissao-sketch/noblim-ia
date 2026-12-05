# Noblim Server API

This is the lightweight control-plane/API intended for Render Free. It deliberately does not bundle PyTorch or model weights.

- `GET /health`: process health for Render.
- `GET /v1/models`: reports whether a Onepipe checkpoint is configured.
- `POST /v1/generate`: returns HTTP 503 until a trained Onepipe checkpoint and inference runtime are configured. It never fabricates a model response.

Render Free is suitable for prototyping the API/control plane, not training or serving a serious language model. Free instances may sleep when idle and have limited resources and ephemeral local storage; do not store user data or model checkpoints on the instance filesystem.
