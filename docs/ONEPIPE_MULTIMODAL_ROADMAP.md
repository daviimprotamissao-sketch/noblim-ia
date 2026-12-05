# Onepipe and multimodal roadmap

This document distinguishes working media utilities from trained multimodal models.

## Language
- [x] Byte tokenizer baseline
- [x] Random-initialized decoder-only Transformer
- [x] Training and sampling scripts
- [x] Deterministic held-out next-byte evaluation\n- [x] Document-level corpus preparation, exact deduplication and SHA-256 manifest\n- [x] AdamW training with warmup/cosine schedule, gradient accumulation, atomic checkpoints and guarded resume
- [ ] Large-scale, curated pretraining corpus with documented rights
- [ ] Rights-cleared Portuguese/multilingual corpus with documented provenance\n- [ ] Long GPU training run, validated checkpoint, assistant benchmark suite and reproducibility report
- [x] Instruction-tuning script with response-only loss masking and held-out record separation\n- [ ] Curated Portuguese instruction corpus, preference/safety training and red-team evaluation
- [ ] Production inference server and load tests

## Image
- [ ] Image understanding encoder and training/evaluation data
- [ ] Image generation decoder (a separate diffusion/flow model family)
- [ ] Safety filters, output moderation and storage lifecycle

## Audio
- [x] Authenticated upload endpoint
- [x] Bounded audio decoding and normalization to 16 kHz mono PCM WAV
- [ ] Speech-to-text model and evaluation
- [ ] Text-to-speech model and voice licensing
- [ ] Audio understanding/generation and streaming transport

## Video
- [x] Authenticated upload endpoint
- [x] Bounded video decoding and keyframe extraction (maximum 8 frames)
- [ ] Video understanding model and evaluation
- [ ] Video generation model, temporal consistency and GPU cost evaluation

## Agent tools
The existing Kotlin Cognitive Core provides orchestration contracts, not actual browser, shell, coding, or media tools. Every executor must be separately implemented, sandboxed, permission-gated, audited and tested.

The audio/video endpoints are preprocessing tools only. They do not transcribe speech, understand scenes, synthesize speech, or generate video. The worker requires FFmpeg/FFprobe; uploads are limited to 20 MiB and media duration to 30 seconds. The worker is private and requires its server-to-server bearer token.

No multimodal model capability should be advertised as available until a real model/runtime is deployed and an end-to-end inference test succeeds.
