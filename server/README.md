# Noblim Server API

This lightweight FastAPI control plane is intended for Render Free. Inference
and media preprocessing run on a separately hosted Noblim-controlled Onepipe
worker.

- GET /health: process health.
- GET /v1/models: Onepipe configuration status.
- GET /v1/capabilities: separates worker-dependent preprocessing from
  unavailable multimodal model capabilities.
- POST /v1/generate: verifies the Firebase Authentication ID token, then
  forwards text generation to the Onepipe worker.
- POST /v1/media/audio/prepare: verifies Firebase identity and forwards audio
  for 16 kHz mono PCM normalization.
- POST /v1/media/video/keyframes: verifies Firebase identity and forwards
  video for bounded JPEG keyframe extraction.

## Render secrets

Set FIREBASE_SERVICE_ACCOUNT_JSON to the complete Firebase service-account
JSON for the same Firebase project used by the Android app. Store it only as a
Render secret; never commit it or put it in the APK.

Set ONEPIPE_RUNTIME_URL to the private worker base URL and
ONEPIPE_RUNTIME_TOKEN to the same secret configured as NOBLIM_WORKER_TOKEN
on the worker. The API never returns this secret to the client.

Render Free is suitable for the API/control plane, not GPU training or
meaningful model inference. Free instances may sleep and have ephemeral local
storage. Do not store user data or model checkpoints on the instance filesystem.
