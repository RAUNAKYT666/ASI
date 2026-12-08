ASI Mach-O Parser

Purpose

Implement a safe parser for Apple's Mach-O executable file format.

Planned capabilities

Header inspection

- Detect Mach-O magic values.
- Detect 32-bit and 64-bit formats.
- Identify CPU architecture.
- Identify ARM64 binaries.
- Detect universal/fat binaries.

Load command inspection

- Parse segment commands.
- Inspect executable entry-point metadata.
- Detect dynamic library dependencies.
- Inspect build and platform metadata.

Validation

- Validate file boundaries.
- Reject malformed headers.
- Prevent integer overflow.
- Handle truncated files safely.
- Avoid executing parsed binaries.

Testing

- Valid Mach-O test fixtures.
- Invalid header tests.
- Truncated file tests.
- ARM64 metadata tests.
- Universal binary tests.

Implementation

- C++17 or newer.
- Android NDK.
- CMake.
- Unit tests.

Current status

Architecture documentation only. No parser implementation yet.
