# Noblim Engine Core

Standalone Kotlin/JVM conversation engine. This project is intentionally isolated from the Android application.

## Scope

- Conversation message and inference contracts.
- Conversation history storage abstraction.
- In-memory store for development and tests.
- Context-window selection with newest-history retention.
- Conversation turn orchestration.
- Explicit no-runtime behavior: no model response is fabricated.

## Run tests

From the repository root:

```bash
gradle -p engine-core test
```

Requires JDK 17+ and Gradle 8.9+.

## Important boundary

The engine does not include a language model yet. `InferenceRuntime` is the narrow interface where a real local inference backend will be connected after the conversation orchestration is validated. There are no hosted AI API clients or API keys in this standalone module.

The in-memory store is for tests and development only. Durable storage is a separate adapter decision.
