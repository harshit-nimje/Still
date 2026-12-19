# Still

A to-do app that behaves like a quiet mind. Jetpack Compose + Kotlin, no dependencies, no network.

- One page. Your top thought is large and bright; everything else fades with distance from your attention.
- Write straight onto the page. No input bar, no buttons.
- Swipe right to release a thought. Swipe left to set it aside (it moves to "later"). Tap any thought to bring it forward.
- The background thins out as your mind clears. Releasing a thought lets the page breathe.

## Install the APK

Every push to `main` builds and publishes a release, so this link always points at the newest APK:

**https://github.com/harshit-nimje/Tally/releases/latest/download/Still.apk**

Open it on your phone and install (allow "install unknown apps" for your browser), or `adb install -r Still.apk`.
The APK is signed with the debug key, which is fine for sideloading — a Play Store upload needs a real keystore.

Older builds, plus `Still-debug.apk`: https://github.com/harshit-nimje/Tally/releases

## Build
- Android Studio: open the folder, let it sync, Run.
- CLI: `gradle assembleRelease` (Gradle 8.9, JDK 17).
- CI: `.github/workflows/build.yml` runs on every push and pull request — it builds debug and release APKs, uploads them as workflow artifacts, and on `main` publishes them as a GitHub release. Run it by hand from Actions → Build APK → Run workflow.
