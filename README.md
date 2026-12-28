# AH Virtual Camera Live 1.0.0 (Phase 1 core)
Standalone media studio. It does NOT replace the camera in other apps. No root needed. Android 8.0+.

Included: video player, image transforms, HTTPS streams (HLS/DASH/progressive), basic diagnostics.
Not yet: Home dashboard, library, Room, profiles, settings, full-screen, stream history, report export, Gradle wrapper, LICENSE, extra docs.

## Build
Push these files to the root of a GitHub repo, open Actions > Android build, download the `app-debug` artifact, unzip it and install the APK.
Locally: open in Android Studio, or run `gradle assembleDebug` with Gradle 8.11.1 and JDK 17.

## Test status
Build: NOT TESTED. Unit test: NOT TESTED. Redmi Android 16: NOT TESTED.
