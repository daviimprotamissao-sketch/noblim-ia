# Noblim Intelligence Engine

## Responsibilities

The Intelligence Engine is the conversational brain of Noblim. It receives user input, assembles conversation context, selects a configured model, returns the model response, and later coordinates tool calls through the permission policy.

## Provider strategy

Noblim supports OpenAI-compatible chat endpoints through `OpenAiCompatibleProvider`. This includes compatible gateways and self-hosted endpoints when the user supplies the endpoint, model identifier, and their own credential. Providers are registered individually and can be routed with fallback order through `ModelRouter`.

FreeLLMAPI may be configured as a user's own private endpoint. The upstream FreeLLMAPI project describes itself as a self-hosted, single-user/personal-use router and warns against exposing its proxy publicly. Noblim must not operate one shared FreeLLMAPI instance as a multi-user public backend or resell its pooled free quotas. Each user must follow the terms of every upstream provider.

## Versioning

- Android `versionName`: semantic version, beginning at `1.0.0`.
- Android `versionCode`: monotonically increasing integer.
- Patch releases: 1.0.1, 1.0.2.
- Minor releases: 1.1.0.
- Major releases: 2.0.0.

The current source version is 1.0.0. This is the requested product version baseline, not a claim that all planned features are complete or that the app is ready for Play Store publication.
