ASI Testing Laboratory

Purpose

Provide automated and manual tests for all ASI modules.

Test categories

IPA Analyzer Tests

- Valid IPA archive.
- Invalid ZIP archive.
- Missing Payload folder.
- Missing Info.plist.
- Malformed Info.plist.
- Large IPA handling.

Mach-O Parser Tests

- Valid 64-bit Mach-O header.
- ARM64 architecture detection.
- Universal binary detection.
- Invalid magic values.
- Truncated executable.
- Invalid load commands.

JNI Tests

- Native library availability.
- Runtime initialization.
- Error handling.
- Kotlin-to-C++ communication.

Android Tests

- Android file picker.
- Permission handling.
- Low-memory behavior.
- App lifecycle.
- Different screen sizes.

Quality requirements

- No fake passing tests.
- No execution of untrusted IPA binaries.
- Test failures must be reported clearly.
- Every new feature should include tests.

Performance target

The initial analyzer should work reliably on Android devices with 4 GB RAM, using streaming and bounded-memory processing where possible.

Current status

Testing plan documented. Test implementation is pending.
