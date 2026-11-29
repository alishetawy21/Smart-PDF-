# Smart PDF — Android source (V1 foundation)

Smart PDF is the new independent app identity for the tablet-first PDF workspace.

## Current source foundation
- Existing PDF library, reader, annotation and pen-preference implementation retained from the supplied source archive.
- New application identity: `com.smartpdf.ai`.
- Display name: **Smart PDF**.
- Android CI workflow: `.github/workflows/android-ci.yml`.

## Important release notes
- This is a **fresh-install application ID**. It is not an in-place update for the previous ClinNote package. Install alongside the old app or uninstall the old package only after backing up its data.
- CI debug signing is generated per workflow run. Such APKs are suitable for testing, not stable upgrade distribution. A release signing key must be created and stored by the owner in GitHub Actions secrets; never commit a keystore or passwords.
- The owner PIN must be created on first launch and stored using Android Keystore-backed encryption. The owner PIN is for app-level administration/session exit only; Android force-stop and uninstall controls remain with the device owner.

## Required next integration milestones
1. Integrate the actual LinguaFloat translation, speech/TTS, pronunciation and floating-assistant source modules (not placeholder buttons).
2. Add Arabic/English RTL/LTR UI and tablet adaptive dashboard.
3. Implement owner setup, secure PIN verification, recovery policy and audit log.
4. Add calendar event extraction and explicit user confirmation before creating events.
5. Add end-to-end tests for PDF persistence, language tools, permission flows and owner controls.

## Build
GitHub Actions installs JDK 21, Android SDK 36 and Gradle 9.3.1, then runs configuration validation, unit tests, lint and `assembleDebug`. The APK is uploaded as the `Smart-PDF-Android-debug-APK` artifact.
