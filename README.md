# Noblim

**Noblim by xTra Soluções** is a proprietary Android-first agent platform.

- Android application ID: `com.xtra.noblimservice`
- Native stack: Kotlin, Jetpack Compose, AndroidX
- Core design: provider-neutral agent engine, explicit tool permissions, pluggable skills, and persistent-memory interfaces.
- Optional provider: GroqCloud (BYOK — each user supplies and controls their own key).

## Current milestone: Engine foundation

This repository currently establishes the Android shell and the first engine contracts. It is not yet a finished autonomous coding agent, terminal, browser, video generator, or production-ready security system.

### Architecture

- **Agent Engine:** coordinates requests, plans, tool calls, and results.
- **Tool Registry:** discovers tools; tools declare required permissions.
- **Execution Policy:** denies unapproved or unknown actions by default.
- **Skill Registry:** loads explicitly installed skill definitions.
- **Provider Registry:** keeps model providers optional and replaceable.
- **Memory Repository:** abstraction for durable, user-scoped memory.
- **Device Bridge:** future integrations must use Android permission APIs and explicit user consent.

## Build

Open this repository in Android Studio, or run the GitHub Actions workflow to build a debug APK.

## Security

Never commit API keys, signing keys, passwords, service-role credentials, or user data. User-supplied provider keys must be stored using Android Keystore-backed encryption. A public client key is not a substitute for row-level authorization.

See [SECURITY.md](SECURITY.md).
