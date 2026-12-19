# Tally

Editorial, type-first tasks app. Jetpack Compose + Kotlin. No third-party deps, no network, data stays on device.

- Fonts: Archivo (variable, extra-condensed black for the masthead) + Instrument Serif (all task text). Both OFL.
- Buckets: Today / Soon / Someday. Tap a task's text for Hot, Move, Delete.
- Light/dark follow the system.

## Install the APK

Every push to `main` builds and publishes a release, so this link always points at the newest APK:

**https://github.com/harshit-nimje/Tally/releases/latest/download/Tally.apk**

Open it on your phone and install (allow "install unknown apps" for your browser), or `adb install -r Tally.apk`.
The APK is signed with the debug key, which is fine for sideloading — a Play Store upload needs a real keystore.

Older builds, plus `Tally-debug.apk`: https://github.com/harshit-nimje/Tally/releases

## Build
- Android Studio: open the folder, let it sync, Run.
- CLI: `gradle assembleRelease` (Gradle 8.9, JDK 17).
- CI: `.github/workflows/build.yml` runs on every push and pull request — it builds debug and release APKs, uploads them as workflow artifacts, and on `main` publishes them as a GitHub release. Run it by hand from Actions → Build APK → Run workflow.
