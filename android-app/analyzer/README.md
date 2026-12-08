ASI IPA Analyzer

Purpose

Inspect iOS IPA packages locally on Android without executing their contents.

Planned features

Package inspection

- Open IPA files using Android Storage Access Framework.
- Inspect ZIP archive structure.
- Detect invalid or corrupted archives.
- Prevent unsafe archive path traversal.

Application metadata

- Find Payload application bundles.
- Read Info.plist files.
- Extract application name.
- Extract bundle identifier.
- Extract application version.
- Detect minimum iOS version.

Binary inspection

- Locate the main executable.
- Identify Mach-O binaries.
- Detect CPU architectures.
- Inspect linked dynamic libraries.
- Report executable metadata.

Compatibility reporting

- Package validity.
- Architecture compatibility.
- Missing dependencies.
- Detected limitations.
- Signature metadata inspection status.

Security

- Never execute imported IPA contents.
- Never upload private application files.
- Never bypass encryption, signing or DRM.
- Keep analysis local.
- Handle malformed archives safely.

Initial milestone

A functional, tested IPA analyzer for ASI 0.1.

Current status

Planned module. Implementation and testing are pending.
