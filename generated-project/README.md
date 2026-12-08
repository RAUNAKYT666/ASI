# ASI Manager — Android Subsystem for iOS (v0.1.0)

**ASI Manager** is Milestone 1 of **ASI (Android Subsystem for iOS)** — a local-first, non-root Android engineering utility that inspects `.ipa` packages, parses XML and binary `Info.plist` metadata, analyzes Mach-O/Universal binary headers and dynamic library dependencies, and generates honest compatibility reports while preparing the JNI/NDK bridge for future native subsystem milestones.

> **Milestone 1 Engineering Principle:** ASI Manager v0.1.0 performs **static inspection only**. It does **not** execute iOS binaries, emulate iOS, bypass Apple FairPlay DRM/signing, or falsely claim runtime readiness.

---

## Features (Milestone 1 — `0.1.0`)

1. **System & Subsystem Dashboard**
   - Displays ASI branding, version `0.1.0`, milestone status, live Android OS level, CPU ABI (`arm64-v8a`), available RAM/storage, recent IPA analysis, and honest runtime status (`"Native iOS runtime not installed."`).
2. **Zero-Permission SAF Streaming IPA Importer**
   - Uses Android Storage Access Framework (`OpenDocument`) with no broad storage permissions and no cloud uploads.
   - Validates ZIP signatures, guards against ZIP path-traversal (`..`, leading `/`, backslashes) and entry-flood DoS, and inspects archives in bounded memory suitable for 4 GB RAM devices.
3. **Genuine IPA, Info.plist & Mach-O Analyzer**
   - Locates `Payload/<App>.app/` bundles, `_CodeSignature/CodeResources`, `embedded.mobileprovision`, and safe non-CgBI PNG app icons.
   - Parses both **XML** and **Apple Binary (`bplist00`)** `Info.plist` files.
   - Parses **Mach-O** (`MH_MAGIC_64`, `MH_MAGIC`, `FAT_MAGIC` Universal binaries), CPU architectures (`arm64`, `arm64e`, `armv7`, `x86_64`, `i386`), `LC_LOAD_DYLIB` dependencies, `LC_BUILD_VERSION` / `LC_VERSION_MIN_IPHONEOS`, `LC_CODE_SIGNATURE`, and `LC_ENCRYPTION_INFO(_64)` `cryptid` flags.
4. **Honest Compatibility Report Engine**
   - Classifies packages into:
     - **Compatible for analysis**
     - **Potential compatibility issues**
     - **Unsupported or invalid package**
   - Clearly documents missing native runtime components, FairPlay DRM barriers, simulator-only binaries, and Apple framework dependencies (`UIKit`, `SwiftUI`, `Metal`, `WebKit`).
5. **Local Application Library (Room)**
   - Stores analyzed reports and safe icon thumbnails locally with search, status filters, full report inspection, and record deletion.
6. **Native Runtime Console & Prepared JNI/NDK Bridge**
   - Exposes real component availability (`Implemented`, `Prepared Stub`, `Missing / Future`) and a clean JNI boundary (`NativeRuntimeBridge.kt` ↔ `app/src/main/cpp/`).

---

## Project Structure

- `app/src/main/java/com/example/`
  - `dashboard/` — `DashboardViewModel`, `DashboardScreen`
  - `installer/` — `IpaImportManager`, `IpaImportViewModel`, `IpaImporterScreen`
  - `analyzer/` — `StreamingIpaAnalyzer`, `XmlPlistParser`, `BinaryPlistParser`, `MachOParser`, `IpaAnalysisModels`
  - `compatibility/` — `CompatibilityEngine`, `CompatibilityReport`
  - `app_library/` — `AppLibraryViewModel`, `AppLibraryScreen`, `AppReportDetailScreen`
  - `runtime/` — `NativeRuntimeViewModel`, `NativeRuntimeScreen`
  - `settings/` — `SettingsViewModel`, `SettingsScreen`
  - `data/` — Room entities/DAO/database (`AsiDatabase`), `AnalyzedAppRepository`, `DeviceTelemetryProvider`, `SettingsPreferences`
  - `bridge/` — `NativeRuntimeBridge`, `RuntimeModels`
  - `ui/` — Dark graphite Material 3 theme (`Color`, `Type`, `Theme`), reusable components, responsive navigation (`NavigationBar` / `NavigationRail`)
- `app/src/main/cpp/` — Prepared C++20 JNI bridge (`CMakeLists.txt`, `include/asi_runtime.h`, `asi_runtime_bridge.cpp`)

---

## Build & Test Instructions

### Prerequisites
- Android Studio Ladybug / Meerkat or Gradle JDK 11+
- Android SDK 36 (minimum supported device API 24 / recommended Android 8.0+ API 26+, ARM64)

### Build Debug APK
```bash
./gradlew :app:assembleDebug
```

### Run Unit & Robolectric Tests
```bash
./gradlew :app:testDebugUnitTest
```

---

## Native Runtime & JNI Integration Notes (Milestone 2+)

The C++/JNI native contract is prepared under `app/src/main/cpp/`:
- `app/src/main/cpp/CMakeLists.txt` builds `libasi_runtime.so` targeting C++20.
- `app/src/main/cpp/asi_runtime_bridge.cpp` exports JNI entrypoints matching `com.example.bridge.NativeRuntimeBridge`:
  - `nativeGetProtocolVersion()`
  - `nativeGetTargetAbi()`
  - `nativeGetSubsystemState()`
  - `nativeProbeMachOMagic(jbyteArray)`

In Milestone 1 (`0.1.0`), `externalNativeBuild` in `app/build.gradle.kts` is intentionally commented out so the app builds cleanly without requiring NDK/CMake toolchains on every host, and `NativeRuntimeBridge` safely catches `UnsatisfiedLinkError` to report `"Native iOS runtime not installed."`.

To enable NDK compilation in Milestone 2+:
1. Install **NDK (Side by side)** and **CMake 3.22.1** via Android Studio SDK Manager.
2. Uncomment the `ndk { abiFilters += listOf("arm64-v8a") }` and `externalNativeBuild { cmake { ... } }` blocks in `app/build.gradle.kts`.
3. Implement Milestone 2+ native subsystems inside `app/src/main/cpp/`:
   - User-space Mach-O segment mapper & `dyld` chained-fixups loader
   - Darwin Mach trap / BSD syscall translation layer over Android Bionic
   - Objective-C (`libobjc`) & Swift ABI runtime shims
   - UIKit / CoreGraphics / Metal-to-Vulkan surface bridge
