ASI Cloud Build System

Purpose

Use GitHub Actions to automate ASI builds and testing.

Planned workflows

Android Build

- Set up the compatible JDK.
- Set up Android SDK.
- Set up Android NDK.
- Configure Gradle.
- Build the debug APK.
- Upload the APK as a workflow artifact.

Native Runtime Build

- Set up CMake.
- Configure the Android NDK toolchain.
- Build native C/C++ libraries for supported Android ABIs.
- Run native unit tests.

Quality Checks

- Validate project configuration.
- Run Kotlin tests.
- Run C++ tests.
- Report build failures.

Initial target

- Android ARM64 (arm64-v8a).

Build principles

- Use official GitHub-hosted runners.
- Keep credentials and signing keys out of source code.
- Do not upload private IPA files.
- Do not claim a successful build if compilation fails.
- Respect GitHub Actions free-tier usage limits.

Current status

Build architecture documented. Actual workflows will be added after the Android and native build projects exist.
