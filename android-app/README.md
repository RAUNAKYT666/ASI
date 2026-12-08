ASI Android Application

Module

ASI Manager

Technology

- Kotlin
- Jetpack Compose
- Android SDK
- Android Storage Access Framework
- Android NDK (for future native integration)
- JNI (Java Native Interface)

Responsibilities

- Display the ASI dashboard.
- Import IPA files from local storage.
- Manage imported application records.
- Display IPA analysis reports.
- Detect device CPU architecture and available memory.
- Display runtime installation and compatibility status.
- Connect to native runtime components when implemented.

Initial version

ASI 0.1.0

Requirements

- No root access.
- Local-first processing.
- No mandatory remote server.
- Android ARM64 as the initial native runtime target.
- Lightweight operation on devices with 4 GB RAM.

Current limitation

This module is initially an IPA analysis manager. It must not claim to execute iOS applications until a real compatible runtime is implemented and tested.
