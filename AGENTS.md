# Jira VR Player

This Android project is named **Jira VR Player** (`com.jira.vrplayer`). The primary
user goal is playing web-browser video in side-by-side VR on an Android phone in
a Cardboard-style headset, plus local video and photos. Head tilt opens controls;
gaze dwell selects them. Work on actual Android code and APK builds.

## Development

- Kotlin, Android platform WebView, Media3, OpenGL ES 2.0.
- JDK 17 or 21, Gradle 8.9 through the checked-in wrapper, compile SDK 35 and
  Build Tools 35.0.0. `minSdk` is 26.
- Build and check with `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`.
- Run browser command regression checks with `node --test tools/test-browser-controls.mjs`.
- Windows equivalents use `gradlew.bat`; `build-windows.ps1` locates Android Studio's JDK/SDK.
- APK output: `app/build/outputs/apk/debug/app-debug.apk`.
- Keep SDKs, local.properties, APKs, signing keys and device addresses out of Git.

## Behavior to preserve

- Mono duplicates a 2D picture for both eyes; Full/Half SBS and Top-Bottom crop
  stereo sources with the correct display aspect. Mono does not invent 3D depth.
- Browser output uses a private VirtualDisplay/Presentation backed by a SurfaceTexture.
- Browser media commands target accessible HTML5 video. Report a rejected play
  request and respect browser gesture requirements.
- Keep gaze clicks opt-in, require a full dwell for a new target, and cancel the
  head menu when returning to the neutral viewing direction.
- HTTPS navigation, normal TLS validation, no JavaScript-to-native bridge.

## Validation limits

An APK compiling does not prove browser/video rendering works on a physical phone.
Report actual build/test evidence separately from on-device results. Cardboard SDK
QR lens calibration and roll compensation are not integrated yet. Protected video,
cross-origin iframe controls and device-specific WebView behavior need real-device
verification; do not claim every streaming service works.

Use the optional Wi-Fi ADB helper only from a computer on the phone's LAN. Pairing
and connection ports may differ; never guess pairing codes or publish device details.
