# Noblim Server API

This lightweight FastAPI control plane is intended for Render Free. Inference
runs on a separately hosted Noblim-controlled Onepipe worker.

- `GET /health`: process health.
- `GET /v1/models`: Onepipe configuration status.
- `GET /v1/capabilities`: honest status of text, image, audio and video engines.
- `POST /v1/generate`: accepts a Firebase Authentication ID token from the Android app, verifies it with Firebase Admin, then forwards the request to the Onepipe worker.

## Render secrets

Set `FIREBASE_SERVICE_ACCOUNT_JSON` to the complete Firebase service-account
JSON for the same Firebase project used by the Android app. Store it only as a
Render secret; never commit it or put it in the APK.

Optionally set `NOBLIM_API_TOKEN` for trusted server-to-server requests. It is
not embedded in the Android client. Set `ONEPIPE_RUNTIME_URL` and
`ONEPIPE_RUNTIME_TOKEN` for the private worker connection.

Render Free is suitable for the API/control plane, not GPU training or
meaningful model inference. Free instances may sleep and have ephemeral local
storage. Do not store user data or model checkpoints on the instance filesystem.
