ASI Development Roadmap

Phase 1 — ASI 0.1: Foundation

- Native Android project structure.
- IPA file selection using Android Storage Access Framework.
- Safe IPA archive inspection.
- Info.plist metadata extraction.
- Application name, version and bundle ID detection.
- CPU architecture detection.
- Mach-O executable inspection.
- Dependency and signature metadata analysis.
- Compatibility report.
- Local application library.

Milestone: A working IPA analyzer on Android.

Phase 2 — ASI 0.2: Binary Analysis

- Mach-O load command parser.
- ARM64 architecture analysis.
- Dynamic library inspection.
- Executable metadata validation.

Phase 3 — ASI 0.3: Native Runtime Research

- C/C++ runtime foundation.
- Android NDK integration.
- JNI bridge.
- Memory and lifecycle management.
- Controlled native test programs.

Phase 4 — ASI 0.4: Compatibility Frameworks

- Objective-C runtime research and implementation.
- Foundation API compatibility.
- Initial UIKit API compatibility.
- Graphics and input abstractions.

Phase 5 — ASI 0.5: Test Application Support

- Lawful developer-created iOS test applications.
- Compatibility testing.
- API gap reports.
- Crash diagnostics and stability improvements.

Phase 6 — ASI 1.0: Experimental Release

- Documented supported application list.
- Runtime integration.
- Security review.
- Performance testing.
- Public experimental release.

Important limitations

ASI does not currently execute arbitrary iOS applications.
Compatibility will be implemented progressively.
Universal Android device support is a long-term goal, not a guarantee.
No Apple signing, encryption or DRM protections will be bypassed.
