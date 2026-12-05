# Noblim Intelligence Engine

## Responsibilities

The Intelligence Engine is the provider-neutral orchestration layer. It coordinates runtime selection, conversation context, tools, skills, and memory. The Android UI must not own provider-specific routing logic.

## Hybrid runtime architecture

HybridInferenceEngine defines a runtime contract independent of any model vendor:

- Local runtime: intended for a compact on-device model and offline requests.
- Cloud runtime: intended for larger models and compute-heavy requests.
- TaskComplexityClassifier: a deterministic first-pass heuristic that selects placement; it is not an AI model.
- Fallback: simple requests prefer local; complex requests prefer cloud; if the preferred runtime fails, the other eligible runtime is attempted. Cloud is never selected while offline.
- Capability checks: a runtime must explicitly declare chat capability before it can receive a chat request.

The current milestone adds the orchestration contract and tests using fake runtimes. It does not ship a local model, cloud server, or production connectivity monitor. Those implementations are separate milestones and must not be represented as already available.

## Runtime implementation milestones

1. Add an Android local inference runtime backed by a supported quantized model and measure memory, latency, and thermal impact on real devices.
2. Add a separately deployed cloud inference service with authentication, per-user quotas, request limits, and observability.
3. Adapt configured BYOK providers as optional cloud runtimes without making them mandatory.
4. Integrate the hybrid engine into the chat flow only after both runtime adapters have independent tests.
5. Add executable skills and tool dispatch behind explicit permission checks.

## Provider strategy

Noblim supports OpenAI-compatible chat endpoints through OpenAiCompatibleProvider. This includes compatible gateways and self-hosted endpoints when the user supplies the endpoint, model identifier, and their own credential. Providers are optional and replaceable.

FreeLLMAPI may be configured as a user's own private endpoint. Noblim must not operate one shared FreeLLMAPI instance as a multi-user public backend or resell its pooled free quotas. Each user must follow the terms of every upstream provider.

## Security

Never commit API keys, signing keys, passwords, service-role credentials, or user data. User-supplied provider keys must be stored using Android Keystore-backed encryption. Cloud runtime requests must authenticate users server-side; Firebase client configuration is not a server authorization boundary.

## Versioning

- Android versionName: semantic version, beginning at 1.0.0.
- Android versionCode: monotonically increasing integer.
- Patch releases: 1.0.1, 1.0.2.
- Minor releases: 1.1.0.
- Major releases: 2.0.0.

The current source version is 1.0.0. This is the requested product version baseline, not a claim that all planned features are complete or that the app is ready for Play Store publication.
