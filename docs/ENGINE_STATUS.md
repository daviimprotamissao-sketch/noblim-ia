# Noblim engine status

This document distinguishes working infrastructure from planned capabilities.

| Capability | Current implementation | Production status |
|---|---|---|
| Conversation | Kotlin/JVM conversation orchestration | Foundation; no trained model connected |
| Cognitive agent | Bounded agent loop and permission contracts | Foundation; no production planner/tool adapters |
| Memory | Encrypted file store and in-memory implementation | Foundation; Android Keystore/database adapter pending |
| Onepipe language model | Small decoder-only Transformer initialized from random weights | Research prototype; not a useful assistant yet |
| Onepipe inference | Authenticated worker loads a trained checkpoint | Code path exists; requires checkpoint and compute |
| Research/browser | No production web search/browser adapter | Not implemented |
| Coding agent | No sandboxed repository execution adapter | Not implemented |
| Image generation/vision | Native engine contracts only | Not implemented |
| Audio speech/STT/TTS | Native engine contracts only | Not implemented |
| Video generation/understanding | Native engine contracts only | Not implemented |

## Onepipe training acceptance criteria

A checkpoint is not considered a usable assistant merely because training completes. Before release, record:

- dataset source, license, consent/provenance, and deduplication method;
- train/validation/test split and contamination checks;
- tokenizer version and model configuration;
- training loss and held-out validation loss;
- qualitative Portuguese and instruction-following evaluations;
- safety, memorization, and regression evaluations;
- reproducible checkpoint hash and inference benchmark.

The current UTF-8 byte tokenizer is deliberately simple and inefficient. The small Transformer is a research baseline, not a competitive language model. Training it on a small text file will not make it equivalent to a modern assistant.

## Hosting

Render Free is suitable for a sleeping control-plane API and health/status routes. It is not the place to train the model or host GPU inference. Free filesystem data is not durable. Keep model checkpoints in durable object storage and inference on a separately managed worker. A worker must not be marked ready until it loads a validated checkpoint and passes smoke tests.
