# Noblim Engine Core

Standalone Kotlin/JVM conversation and agent orchestration core. This module is isolated from Android, Firebase, UI code, and mandatory hosted AI providers.

## Conversation engine
- Conversation message and inference contracts.
- Conversation history storage abstraction and in-memory development store.
- Context-window selection and single-turn orchestration.
- Explicit no-runtime behavior: no model response is fabricated.

## Cognitive core
The `cognitive` package adds a bounded plan/act/observe loop:
- `Planner` produces structured plans; a real model-backed planner can be added behind this interface. No fake production reasoning is included.
- `ToolRegistry` exposes only registered tool descriptors.
- `ToolExecutor` is an injected execution boundary; the planner cannot execute commands itself.
- `PermissionPolicy` denies by default. Callers must explicitly inject a grant policy.
- Non-safe tools require an explicit `ApprovalGate`; the default gate denies.
- `AuditLog` records decisions and outcomes.
- `TaskStore` persists task snapshots through an adapter. The included in-memory implementation is for tests/development only.
- `AgentLoop` bounds steps and replanning, observes thread interruption, caps stored observations, and leaves approval-pending tasks resumable.

A durable TaskStore adapter is required for process-death recovery. Resuming a pending-approval task re-checks approval; approval is never inferred from task state.

## Security boundary
This module does not provide a shell, browser, repository editor, or arbitrary command runner. Concrete tools must validate arguments and enforce sandboxing. Tool names and arguments are untrusted model output. Permission checks fail closed when they throw. The planner is never an authorization authority.

## Run tests
```bash
gradle -p engine-core test
```
Requires JDK 17+ and Gradle 8.9+.

## Model boundary
The engine does not include a language model yet. `InferenceRuntime` remains the boundary for a real local or self-hosted inference backend. `Planner` is the structured planning boundary and can later be implemented over `InferenceRuntime` with strict output validation. No hosted AI API client or API key is required.
