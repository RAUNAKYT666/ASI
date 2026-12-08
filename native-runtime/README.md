ASI Native Runtime

Purpose

A native C/C++ compatibility runtime for future experimental execution of supported iOS applications on Android.

Technology

- C and C++
- Android NDK
- CMake
- JNI
- ARM64 (initial target)

Planned components

Core

Runtime initialization, configuration and lifecycle.

Mach-O

Mach-O executable format parsing and validation.

ARM64

Architecture inspection and future instruction compatibility research.

Loader

Future executable loading research.

Memory

Memory allocation and runtime memory management.

Objective-C Runtime

Research and implementation of Objective-C runtime compatibility.

Frameworks

Progressive compatibility implementations for:

- Foundation
- UIKit
- CoreGraphics

Graphics

Future rendering and input integration.

Development rules

- No root requirement as a design goal.
- No execution of untrusted binaries.
- No Apple signing or DRM bypass.
- No fake runtime functions.
- Every implemented feature must have tests.
- Never claim full iOS compatibility prematurely.

Current status

Architecture documentation only.
No iOS application execution is implemented.
