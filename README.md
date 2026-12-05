# Noblim

**Noblim by xTra Soluções** is an Android-first AI assistant built around its
own model track, **Onepipe**.

- Android application ID: `com.xtra.noblimservice`
- Native stack: Kotlin, Jetpack Compose, AndroidX
- Model direction: Onepipe, trained from random initialization by the Noblim project.
- Server direction: Noblim API on Render Free as a lightweight control plane;
  Onepipe inference requires separately managed compute.
- Authentication: Firebase Authentication; the server verifies Firebase ID
  tokens and never embeds a shared API secret in the APK.

## Current milestone

The repository contains an Android chat client, conversation/agent/memory
foundations, a small decoder-only Transformer research prototype, training and
evaluation scripts, an authenticated API, and a separate inference worker.

It is **not yet a finished autonomous coding agent, browser, terminal, image,
audio, or video generator**. The Onepipe Transformer is randomly initialized
and has not yet been trained into a capable assistant. Render Free cannot
perform the GPU training or inference required for that goal.

## Architecture

- **Android client:** authentication, chat interface and user conversations.
- **Noblim API:** validates Firebase users and routes requests to Onepipe.
- **Onepipe:** independently implemented language-model research track.
- **Cognitive engine:** bounded planning, permissions, approvals and audit
  contracts; production tool adapters remain to be implemented.
- **Memory:** encrypted storage interfaces and explicit memory operations.
- **Media utilities:** authenticated audio normalization and bounded video keyframe extraction are implemented; speech recognition, speech synthesis, scene understanding, and media generation are not implemented.

## Build

Open this repository in Android Studio, or run the GitHub Actions workflow to
build a debug APK.

## Security

Never commit API keys, signing keys, passwords, service-account credentials or
user data. Keep Firebase service-account JSON and worker tokens in server-side
secret storage. See [SECURITY.md](SECURITY.md).
