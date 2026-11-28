# KEMTIZ Droid APK

Android app project for BlueStacks. Includes editable KEMTIZ coordinate/delay settings, Android AccessibilityService, screen capture, ML Kit OCR, tap gestures and Android clipboard paste helper.

## Build
GitHub Actions builds a debug APK. Open the repository's **Actions** tab, select **Build KEMTIZ Droid APK**, and download artifact **KEMTIZ-Droid-debug** from a successful run.

## Install
1. Download and unzip the workflow artifact.
2. Drag app-debug.apk into BlueStacks.
3. Open KEMTIZ Droid.
4. Enable KEMTIZ Droid under Android Settings → Accessibility.
5. Use Test Screenshot and OCR to verify screen capture.

## Current state
This first milestone is a monitor-only APK. It exposes the settings UI and OCR pipeline. It intentionally does not place/cancel marketplace orders yet: region-specific OCR and cancel-state detection need calibration on the user's exact BlueStacks resolution/theme before live automation is safe. Clipboard paste support is implemented using Android clipboard and accessibility node actions, but game input fields may not expose standard editable nodes; test in BlueStacks.

Android Accessibility permissions are powerful. Enable only for this app and supervise testing.
