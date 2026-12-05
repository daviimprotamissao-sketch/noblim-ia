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
