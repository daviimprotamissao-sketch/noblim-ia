# Onepipe inference worker

The worker is a separate container from the Render Free control-plane API. It
loads only a locally supplied Onepipe checkpoint; it does not call an external
model provider and does not download a pretrained model.

## Build from the repository root

```sh
docker build -f worker/Dockerfile -t onepipe-worker .
```

## Run with a trained checkpoint

```sh
docker run --rm -p 8001:8001 \
  -e NOBLIM_WORKER_TOKEN='replace-with-a-long-random-secret' \
  -e ONEPIPE_CHECKPOINT=/models/onepipe.pt \
  -v "$PWD/artifacts:/models:ro" \
  onepipe-worker
```

The mounted `onepipe.pt` must be a validated `onepipe-checkpoint-v1`
checkpoint produced by `onepipe/train.py`. Without it, `/health` reports
`model_loaded: false` and generation returns HTTP 503. Do not expose the
worker publicly without HTTPS and a strong secret.

## Training

Install `requirements-train.txt` in a machine with sufficient RAM/compute,
then run `python -m onepipe.train --data ./corpus.txt`. The corpus must be
licensed or otherwise authorized for training. The trainer now requires a
disjoint validation split; it refuses corpora too small to provide one.

A successful small experiment is not evidence of assistant-level quality.
Record data provenance, held-out loss, Portuguese task evaluations, safety
tests, and inference benchmarks before calling any checkpoint releasable.
Render Free is not a GPU training or inference host.
