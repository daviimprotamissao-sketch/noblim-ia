# Noblim Intelligence Engine

## Product architecture

Noblim's production chat path is intended to use the Noblim-owned Onepipe
runtime only. The Android app authenticates the user with Firebase and sends
the Firebase ID token to the Noblim API. The API verifies that token with
Firebase Admin and forwards the request to the separately hosted Onepipe
worker. No third-party model-provider key is required or embedded in the app.

## Runtime responsibilities

- **Android client:** chat UI, conversation history, Firebase session token.
- **Noblim API:** validates Firebase identity, applies request limits, exposes
  model/capability status and forwards generation requests.
- **Onepipe worker:** loads a validated Onepipe checkpoint and performs
  inference. It must fail closed if no checkpoint is loaded.
- **Agent engine:** plans tasks and invokes separately registered tools under
  permission and audit controls.
- **Memory:** stores user-scoped data with explicit retention and deletion.

The Kotlin HybridInferenceEngine and provider abstractions remain experimental
interfaces. They are not the production chat route and do not imply a working
local model or a third-party provider dependency.

## Security

Never embed a shared API secret in the Android APK. Firebase ID tokens are
short-lived user credentials and must be verified server-side. The Firebase
service-account JSON belongs only in the server's secret manager. Worker
credentials are server-to-server secrets. All public endpoints use HTTPS.

The current agent/tool classes are foundations, not a production sandbox.
Every executor must be separately implemented, sandboxed, permission-gated,
audited and tested.
