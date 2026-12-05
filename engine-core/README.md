# Noblim Engine Core

Standalone Kotlin/JVM conversation, memory, and agent orchestration core. This module is isolated from Android UI, Firebase, and mandatory hosted AI providers.

## Conversation engine
- Conversation message and inference contracts.
- Conversation history storage abstraction and in-memory development store.
- Context-window selection and single-turn orchestration.
- Explicit no-runtime behavior: no model response is fabricated.

## Cognitive core
The `cognitive` package adds a bounded plan/act/observe loop:
- `Planner` produces structured plans; a real model-backed planner can be added behind this interface.
- `ToolRegistry` exposes only registered tool descriptors.
- `ToolExecutor` is an injected execution boundary; the planner cannot execute commands itself.
- `PermissionPolicy` denies by default; non-safe tools require explicit approval.
- `AuditLog` records decisions and outcomes; `TaskStore` persists task snapshots through an adapter.
- `AgentLoop` bounds steps/replanning and observes cancellation.

## Memory engine
The `memory` package provides:
- User-scoped memory records (facts, preferences, goals, projects, and episodes).
- Explicit remember, lexical recall/ranking, listing, and owner-checked deletion.
- `MemoryStore` abstraction and in-memory implementation for tests.
- `EncryptedFileMemoryStore` for process-durable AES-256-GCM encrypted storage, with atomic file replacement.
- Host-supplied AES key; Android integration must obtain/store it with Android Keystore. The engine never writes the key.
- Deterministic lexical retrieval only; embeddings/semantic search and automatic memory extraction are not included yet.

Memory must be saved deliberately by an explicit user action or a future consent-aware policy. Do not automatically persist sensitive data. Production Android integration must use a per-user key strategy, backup/deletion policy, and secure key lifecycle. Losing the encryption key makes the memory file unrecoverable.

## Security boundaries
This module does not provide a shell, browser, repository editor, or arbitrary command runner. Concrete tools must validate arguments and enforce sandboxing. Tool names and arguments are untrusted model output. Permission checks fail closed when they throw.

## Run tests
```bash
gradle -p engine-core test
```
Requires JDK 17+ and Gradle 8.9+.

## Model boundary
The engine does not include a language model yet. `InferenceRuntime` remains the boundary for a real local or self-hosted inference backend. `Planner` can later be implemented over `InferenceRuntime` with strict structured-output validation. No hosted AI API client or API key is required.
