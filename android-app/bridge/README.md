ASI JNI Bridge

Purpose

Provide a controlled communication interface between the Kotlin Android application and ASI's native C/C++ components.

Technology

- Kotlin
- Java Native Interface (JNI)
- C/C++
- Android NDK

Planned responsibilities

- Initialize native runtime components.
- Check native library availability.
- Retrieve runtime version and build information.
- Exchange structured analysis metadata.
- Report native errors safely.
- Manage native resource lifecycles.

Safety requirements

- Never load arbitrary libraries from imported IPA files.
- Never execute untrusted binaries.
- Validate all data crossing the JNI boundary.
- Handle native errors without crashing the Android app.
- Do not report successful execution when no runtime exists.

Initial interface

The first implementation should expose only diagnostic functions:

- Native library availability.
- Runtime version.
- Runtime initialization status.

Current status

Architecture documentation only. JNI functions are not implemented.
