# Validation — Jira VR Player 0.1.2-alpha

Recorded on 2026-12-08. The starting revision was `f678494`, with a clean checkout matching `origin/main`.

## Build and regression checks

| Check | Observed result |
| --- | --- |
| Starting revision | Windows debug build and lint passed. Kotlin 9/9 and browser JavaScript 6/6 passed. Lint reported 0 errors and 12 warnings. |
| `:app:assembleDebug` | Passed on Windows |
| `:app:testDebugUnitTest` | 12 passed, including neutral cancellation, changing dwell targets, HUD hit bounds and the panorama tilt sequence |
| `node --test tools/test-browser-controls.mjs` | 9 passed, including rejected browser play, seek limits, inline video bounds and native fullscreen letterboxing |
| `:app:lintDebug` | 0 errors, 11 warnings |
| `apksigner verify --verbose` | Signature Scheme v2 verified |
| `aapt dump badging` | `com.jira.vrplayer`, version `0.1.2-alpha` / `3`, minimum SDK 26, target SDK 34 |

Windows toolchain used Microsoft OpenJDK 21, Gradle 8.9, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Android SDK 35, Build Tools 35.0.0, Media3 1.8.0 and Node 24. CI runs with its own JDK, Node version and signing key.

The Windows debug APK is 4,891,329 bytes. Its SHA-256 is `bf6310f8d477fdd594764abb9d06923f556a1c28d674adb7f71a76c78113b2a5`. An independently built GitHub artifact can have a different checksum and debug signature.

## Galaxy S23 Ultra

The device reported model SM-S918B, Android 17 and Google Android System WebView 158.0.8127.92. The Windows Wi-Fi installer selected the 0.1.2 APK when old and new filenames were present, installed it, and confirmed Jira VR Player was the foreground activity.

The starting APK rendered the public Big Buck Bunny HTML5 sample into both eyes in Mono and returned to the browser from VR. The new build was exercised with synthetic looping H.264/AAC clips injected into a controlled page in the app's debuggable WebView. A green page background and labels inside each video made page pixels, eye order, orientation and eye aspect visible in device screenshots. Frame and decoded audio byte counts measured media progress across transitions.

| Device check | Observed result |
| --- | --- |
| Inline browser stereo | Full SBS, Half SBS, Full Top-Bottom and Half Top-Bottom rendered the correct eye upright, with eye aspect about 16:9 and the test page background excluded. |
| Browser native fullscreen | The Full SBS clip kept its eye order and aspect. The app returned to the same fullscreen video after exiting VR. |
| Repeated VR entry and exit | Frames and decoded audio bytes advanced through the controlled cases, and browser playback remained active after exiting VR. |
| Home and return | Backgrounding from VR returned the browser to its ordinary view with the video paused. Tapping Play resumed playback, and VR could be opened again. |
| Screen sleep and wake | The video paused at its current position. After the handset owner unlocked the phone, the video resumed when asked to play, and VR rendered it again. |
| Physical headset | The handset owner confirmed the head gesture opened the menu and gaze dwell controlled Play/Pause. WebView telemetry independently recorded a playing → paused → playing sequence. The owner reported normal behavior when asked to check Recenter seated and lying down. Neutral menu cancellation was checked by unit tests. |
| Android file picker | The Full SBS MP4 played. Touch seek and pause/play worked in the ordinary player. VR rendered the expected left and right labels. |
| Photos | A normal image opened. Labeled equirectangular test images rendered the expected front view in VR180 and VR360 after recentering. |
| Direct HTTPS | The public Big Buck Bunny MP4 played in Media3 and in WebView. Flat Mono VR duplicated the WebView image into both eyes. |
| Malformed video file | The player showed a container error and remained responsive. The next HTTPS MP4 played without relaunching the app. |

The app-filtered logcat recorded the expected Media3 parser error for the malformed test file and no fatal exception during the device session. Audio observations measure decoding. Listening comfort, behavior on other Android versions and further headset controls remain separate checks. No device address, pairing code, or signing key is committed.

## Remaining lint warnings

The build keeps lint enabled and adds no baseline or suppression. Reusing the HUD bounds removed the draw allocation warning. The remaining warnings cover target SDK 34, four newer Media3 versions, a landscape restriction, WebView JavaScript, backup rules, a launcher icon, a programmatic view constructor and a hard-coded UI string. HTTPS navigation, normal certificate validation and disabled WebView file/content access are retained.

## Cardboard evaluation

The [Cardboard NDK sample](https://developers.google.com/cardboard/develop/c/quickstart) demonstrates QR viewer profiles, head pose and per-eye distortion. A future integration can keep WebView and Media3 as texture producers, render both video and HUD into per-eye targets, then apply the viewer's distortion to the combined image. Test that renderer separately and compare it against the current renderer with a physical viewer and known QR profile.

The current build lacks Cardboard QR calibration and roll compensation. The Canvas HUD follows the manual optical center shift, with matching visible button and dwell bounds. Calibrated distortion and comfort through physical lenses still need headset testing.
