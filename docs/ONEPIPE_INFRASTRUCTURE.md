# Onepipe infrastructure

## Render Free control plane

Render Free hosts the lightweight Noblim API. It is not used to train model
weights or run GPU inference. Free instances can sleep and their local
filesystem is not durable, so checkpoints, user data, and training corpora
must not be stored there.

## Self-hosted inference worker

Deploy the Onepipe worker on infrastructure controlled by Noblim when
accelerator capacity is available. Configure the Render API with:

- FIREBASE_SERVICE_ACCOUNT_JSON: Firebase Admin service-account JSON, server-only.
- ONEPIPE_RUNTIME_URL: base URL of the Noblim-controlled worker.
- ONEPIPE_RUNTIME_TOKEN: API-to-worker bearer secret.

Set NOBLIM_WORKER_TOKEN on the worker to the same value as
ONEPIPE_RUNTIME_TOKEN on the API. Do not commit secrets. The worker provides
POST /v1/generate and the authenticated audio/video preprocessing endpoints.

## Multimodal status

Audio preprocessing is implemented: the worker decodes supported audio
uploads and normalizes them to 16 kHz mono PCM WAV. Video preprocessing is
implemented: it extracts up to eight JPEG keyframes. The API exposes both
operations to Firebase-authenticated users.

Speech-to-text, text-to-speech, audio understanding/generation, visual
understanding, and video generation remain unimplemented. These require
trained model architectures, evaluation datasets, inference services, safety
checks, and storage lifecycle. Preprocessing availability must not be confused
with model capability.

## Onepipe training

The tiny decoder-only Transformer is a from-scratch research prototype. Its
CI tests exercise forward/backward passes, sampling, a one-step training run,
and checkpoint serialization. This is not evidence of a useful assistant.
Training requires a rights-cleared corpus, held-out validation data,
accelerator compute, reproducible checkpoints, and documented evaluation.

## Worker container

Build the image from the repository root:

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

The worker returns HTTP 503 for generation until a valid Onepipe checkpoint
is present. Media preprocessing does not depend on a language checkpoint.
