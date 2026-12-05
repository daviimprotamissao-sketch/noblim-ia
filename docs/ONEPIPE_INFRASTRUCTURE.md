# Onepipe infrastructure

## Render Free control plane

Render Free hosts only the lightweight Noblim API. It is not used to train model weights or run GPU inference. Free instances can sleep and their local filesystem is not durable, so checkpoints, user data, and training corpora must not be stored there.

## Self-hosted inference worker

Deploy the Onepipe worker on infrastructure controlled by Noblim when accelerator capacity is available. Configure the Render API with:

- `NOBLIM_API_TOKEN`: client-to-API bearer secret.
- `ONEPIPE_RUNTIME_URL`: base URL of the Noblim-controlled worker.
- `ONEPIPE_RUNTIME_TOKEN`: separate API-to-worker bearer secret.

Do not commit secrets. The worker must expose `POST /v1/generate` and return JSON containing a string field named `text`. The API rejects generation when the worker is missing or returns an invalid response.

## Multimodal status

The API currently reports image, audio, and video as `not_implemented`. Those capabilities require their own model architectures, training/evaluation datasets, inference services, safety checks, and storage lifecycle. They must not be marked ready until end-to-end tests pass.

## Onepipe training

The repository's tiny decoder-only Transformer is a from-scratch research prototype. It is useful for validating tokenization and the training loop, not as a practical assistant. Training requires a rights-cleared corpus, held-out validation data, accelerator compute, reproducible checkpoints, and documented evaluation.

## Worker container

The repository includes a minimal self-hosted worker in `worker/`. Build the image from the repository root:

```bash
docker build -f worker/Dockerfile -t onepipe-worker .
```

Run it with a trained checkpoint mounted read-only and a worker-only secret:

```bash
docker run --rm -p 8001:8001 \
  -e ONEPIPE_CHECKPOINT=/models/onepipe.pt \
  -e NOBLIM_WORKER_TOKEN=replace-with-a-long-random-secret \
  -v /absolute/path/to/checkpoints:/models:ro \
  onepipe-worker
```

The worker returns HTTP 503 until a valid Onepipe checkpoint is present. The sample randomly initialized prototype is not suitable for user-facing inference even if it can technically emit tokens.


## Android user authentication

The Android app sends its Firebase Authentication ID token as a bearer token.
The API verifies it with Firebase Admin using the server-only
`FIREBASE_SERVICE_ACCOUNT_JSON` secret. Never put the service-account JSON or
`NOBLIM_API_TOKEN` in the APK. `NOBLIM_API_TOKEN` is optional and reserved
for trusted server-to-server calls.
