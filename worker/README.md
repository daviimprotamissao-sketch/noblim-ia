# Onepipe inference and media worker

The worker is a separate container from the Render Free control-plane API. It
loads only a locally supplied Onepipe checkpoint; it does not call an external
model provider and does not download a pretrained model.

## Build from the repository root

```sh
docker build -f worker/Dockerfile -t onepipe-worker .
```

The image installs FFmpeg/FFprobe and multipart upload support for media
preprocessing.

## Run with a trained checkpoint

```sh
docker run --rm -p 8001:8001 \
  -e NOBLIM_WORKER_TOKEN='replace-with-a-long-random-secret' \
  -e ONEPIPE_CHECKPOINT=/models/onepipe.pt \
  -v "$PWD/artifacts:/models:ro" \
  onepipe-worker
```

Configure the Noblim API with the same worker secret in
ONEPIPE_RUNTIME_TOKEN and the worker's base URL in ONEPIPE_RUNTIME_URL.
The worker itself reads NOBLIM_WORKER_TOKEN. Keep both values server-side.

## Endpoints

- GET /health: reports whether a trained language checkpoint is loaded.
- POST /v1/generate: text generation; returns HTTP 503 until a valid trained
  checkpoint is loaded.
- POST /v1/media/audio/prepare: authenticated audio decode and normalization
  to 16 kHz mono PCM WAV.
- POST /v1/media/video/keyframes: authenticated extraction of up to eight
  JPEG keyframes for later vision processing.

Media uploads are limited to 20 MiB and 30 seconds. Video dimensions are
limited to 3840 pixels per side; audio is limited to 192 kHz and eight
channels. FFmpeg subprocesses have a timeout and restricted input protocols.
The media endpoints are preprocessing tools only: they do not transcribe
speech, understand scenes, synthesize speech, or generate video.

## Training

Install requirements-train.txt in a machine with sufficient RAM/compute,
then run python -m onepipe.train --data ./corpus.txt. The corpus must be
licensed or otherwise authorized for training. The trainer requires a
disjoint validation split and refuses corpora too small to provide one.

A successful small experiment is not evidence of assistant-level quality.
Record data provenance, held-out loss, Portuguese task evaluations, safety
tests, and inference benchmarks before calling any checkpoint releasable.
Render Free is not a GPU training or inference host.
