# ASI — Android Subsystem for iOS

## Project vision
Develop a local Android-based environment for progressively
implementing compatibility with lawful iOS test applications.

## Core modules

1. ASI Manager — Android user interface.
2. IPA Analyzer — inspect IPA packages.
3. Mach-O Parser — inspect executable formats.
4. Native Runtime — future execution engine.
5. Foundation Compatibility — API implementation.
6. UIKit Compatibility — UI framework implementation.
7. Graphics Engine — rendering and input.
8. Android Bridge — JNI integration.

## Development principles

- No root requirement.
- Local processing.
- No mandatory remote server.
- ARM64 as the initial target.
- No fake execution features.
- No signing or DRM bypass.
- Progressive testing and compatibility reporting.

## First milestone

ASI 0.1 — a working Android IPA analyzer.
