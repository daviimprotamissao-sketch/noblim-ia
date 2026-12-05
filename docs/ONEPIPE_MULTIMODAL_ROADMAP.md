# Onepipe and multimodal roadmap

This document distinguishes interfaces/plans from functioning generative models.

## Language
- [x] Byte tokenizer baseline
- [x] Random-initialized decoder-only Transformer
- [x] Training and sampling scripts
- [ ] Large-scale, curated pretraining corpus with documented rights
- [ ] GPU training runs, checkpoints, evaluation suite and reproducibility report
- [ ] Instruction tuning, preference/safety training and red-team evaluation
- [ ] Production inference server and load tests

## Image
- [ ] Image understanding encoder and training/evaluation data
- [ ] Image generation decoder (a separate diffusion/flow model family)
- [ ] Safety filters, output moderation and storage lifecycle

## Audio
- [ ] Speech-to-text model and evaluation
- [ ] Text-to-speech model and voice licensing
- [ ] Audio understanding/generation and streaming transport

## Video
- [ ] Frame sampling and temporal representation
- [ ] Video understanding evaluation
- [ ] Video generation model, temporal consistency and GPU cost evaluation

## Agent tools
The existing Kotlin Cognitive Core provides orchestration contracts, not actual browser, shell, coding, or media tools. Every executor must be separately implemented, sandboxed, permission-gated, audited and tested.

No multimodal generation endpoint should advertise availability until a real model/runtime is deployed and an end-to-end test succeeds.
