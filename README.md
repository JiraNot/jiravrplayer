# Jira VR Player — 0.1.1-alpha

Native Android app for watching web-browser video, local videos and photos in a Cardboard-style headset. The primary path is **HTTPS browser → video → side-by-side display → head-controlled player menu**. Mono shows a normal 2D video to both eyes; it does not create stereoscopic depth.

Repository: [JiraNot/jiravrplayer](https://github.com/JiraNot/jiravrplayer)

**Validation:** the debug APK build, nine Kotlin unit tests, six JavaScript tests and Android lint completed successfully. The APK signature was verified. See [VALIDATION.md](VALIDATION.md) for exact results and lint findings. This remains an alpha: physical-phone playback, headset behavior and the Windows installer have not been tested. Google Cardboard SDK and QR lens calibration are not integrated.

## Build requirements

| Component | Version / setting |
| --- | --- |
| JDK | 17 or 21; a full JDK with `javac` |
| Gradle | 8.9 through the checked-in wrapper |
| Android SDK Platform | 35 |
| Android Build Tools | 35.0.0 |
| Minimum Android | Android 8.0 / API 26 |
| Target SDK | 34 |
| Application ID | `com.jira.vrplayer` |
| Node.js for browser-command tests | 22, matching CI |

Install the SDK components with Android Studio's SDK Manager and accept their licenses. Set the SDK path through `ANDROID_HOME` or the local `local.properties` file. The first build needs internet access to download Gradle and dependencies.

The repository includes `gradlew`, `gradlew.bat` and the wrapper JAR. The Gradle distribution is pinned by `distributionSha256Sum` in `gradle/wrapper/gradle-wrapper.properties`:

```text
d725d707bfabd4dfdc958c624003b3c80accc03f7037b5122c4b1d0ef15cecab
```

## Build and check

From the project root on Linux or macOS:

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
node --test tools/test-browser-controls.mjs
```

On Windows PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
node --test tools/test-browser-controls.mjs
```

The optional Windows helper detects standard Android Studio JDK/SDK locations and runs the APK build plus Kotlin unit tests:

```powershell
powershell -ExecutionPolicy Bypass -File .\build-windows.ps1
```

This execution-policy bypass applies to that PowerShell process. The helper does not run Android lint or Node tests; use the full commands above for those checks. It has been reviewed but has not been executed on Windows during this iteration.

After a successful build, the debug APK is at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Build through GitHub Actions

Open [Android debug APK](https://github.com/JiraNot/jiravrplayer/actions/workflows/android.yml) in the repository's Actions tab. The workflow in `.github/workflows/android.yml` runs on a push or through **Run workflow**. It runs the Node tests, builds the APK, runs Kotlin unit tests and checks Android lint.

Download the **JiraVRPlayer-debug** artifact only after that workflow run finishes successfully. Extract its ZIP to obtain `app-debug.apk`. A successful local build does not confirm the outcome of a separate GitHub Actions run.

## Install on a phone

For a connected, authorized USB device:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

For the optional Windows Wi-Fi helper, the computer and phone must be on the same LAN. Enable **Developer options → Wireless debugging**. If pairing is required, pair separately with Android Platform-Tools using the pairing screen's port and enter the code only when `adb pair` asks for it. The pairing and connection ports can differ.

Use the **connection** address shown on the Wireless debugging main page:

```powershell
.\install-s23-wifi.cmd -DeviceSerial PHONE_IP:CONNECTION_PORT
```

To choose an APK explicitly:

```powershell
.\install-s23-wifi.cmd -DeviceSerial PHONE_IP:CONNECTION_PORT -Apk "C:\path\JiraVRPlayer-v0.1.1-alpha-debug.apk"
```

Replace the placeholders with the phone's current address and connection port. `-DeviceSerial` is required. Without `-Apk`, the helper checks local APK filenames beside the script and the normal build output. It connects to that device, checks authorization, installs with `adb install -r` and attempts to launch the activity. Read its result and `install-s23-wifi.log`. It does not automatically uninstall an app with a different signing key.

The Wi-Fi helper has been statically reviewed, not executed on Windows. The cloud development machine could not reach the phone's private LAN address; no remote installation or on-device test is claimed.

## Playback

### Browser video

1. Enter an HTTPS address in **Browser** and start the video with a normal tap.
2. Use the site's fullscreen control where available.
3. Choose packing and projection in **Modes**, then tap **VR SBS**.

The browser surface is rendered through a private `VirtualDisplay` / `Presentation` into an OpenGL external texture. Packing applies to the entire visible texture. Fullscreen helps keep page elements and letterboxing away from a stereo video; arbitrary video-only extraction is not implemented.

Head-menu media commands target accessible top-level HTML5 video. Play requests wait for the browser's playback promise instead of reporting success immediately. If the website blocks playback pending a user gesture, the app asks you to exit VR and tap the video. Browser autoplay restrictions, HTTPS navigation and normal TLS validation remain in effect; there is no JavaScript-to-native bridge.

### Local media and direct streams

- **Video** and **Photo** open Android's file picker.
- **Stream URL** accepts direct HTTPS media URLs, including supported MP4, HLS and DASH sources. Playback depends on the server, codec and device.
- **VR180** and **VR360** expect equirectangular content. Fisheye projection is not implemented.

### Full and Half stereo packing

For a flat 16:9 image in each eye, match the packing to the source:

| Mode | Example source dimensions | Per-eye displayed aspect |
| --- | --- | --- |
| 2D / Mono | 1920 × 1080 | 16:9, duplicated for both eyes |
| 3D Full SBS | 3840 × 1080 | 16:9 |
| 3D Half SBS | 1920 × 1080 | 16:9 after horizontal expansion |
| 3D Full Top-Bottom | 1920 × 2160 | 16:9 |
| 3D Half Top-Bottom | 1920 × 1080 | 16:9 after vertical expansion |

Full and Half modes use the same eye cropping but different displayed aspect ratios. Choosing Full SBS for a Half SBS source makes the image too narrow. Choose packing separately from Flat, VR180 or VR360 projection.

## Head and gaze controls

Look straight ahead when entering VR; tap the screen or choose **Recenter** to set a new viewing direction.

- Tilt up or down beyond about 20° for 350 ms to open the player menu.
- Move toward the desired button and hold for 900 ms. The button initially beneath the reticle cannot activate until you move away from it.
- Return to the neutral viewing direction, within about ±8°, to cancel the menu. Menu rows are placed away from this band to avoid accidental zoom when returning to the film.
- Controls include play/pause, seek ±10 seconds, recenter, packing selection, exit VR and zoom.
- **Gaze click** is optional and off by default. Hold over a supported web control for 1.5 seconds and move away to rearm. It requires a flat mono page with **Eye shift = 0** and is unavailable for a fullscreen custom view. Leave VR for typing or complex page controls. Use Android Back to exit when head tracking is unavailable.

`Modes` includes experimental zoom, head-lock, eye-shift and lens-warp adjustments. These are not calibrated IPD measurements or Cardboard viewer profiles.

## Code map

| File | Purpose |
| --- | --- |
| `MainActivity.kt` | Browser/media selection, Media3, virtual display and media commands |
| `VrRenderer.kt` | OpenGL ES 2.0 texture rendering, stereo crop and projection |
| `VrGeometry.kt` | Pose model and independent stereo crop/aspect definitions |
| `HeadTracker.kt` | Rotation-vector sensing and recentered yaw/pitch |
| `GazeMenuState.kt` | Testable menu opening, selection, dwell and cancellation |
| `GazeOverlay.kt` | Duplicated HUD, reticle and optional browser gaze |
| `app/src/main/assets/browser-video-controls.js` | Promise-aware HTML5 video commands |
| `tools/test-browser-controls.mjs` | Six browser-command regression tests |

Kotlin sources are under `app/src/main/java/com/jira/vrplayer/`. Nine Kotlin regression tests cover stereo aspect and menu behavior. The JavaScript tests cover confirmed playback, rejected playback, pause selection, missing video, seek limits and stale asynchronous commands.

## Device checks still required

1. Launch in landscape and open an ordinary non-DRM HTML5 video. Verify video, audio, fullscreen, repeated VR entry/exit and returning from screen lock.
2. Check labeled left/right and top/bottom clips in Full and Half modes. Verify aspect, eye order, orientation and panorama seams.
3. Open the head menu and return to neutral without activating a button. Then select each control deliberately. Check recentering while seated and lying down, sensor direction and drift.
4. Exercise browser play rejection, inaccessible iframe video and supported gaze targets. Confirm the status message matches the website's actual behavior.
5. Test photos, long playback, high-resolution video, heat, memory and dropped frames. Record phone model, Android/WebView versions and reproduction steps for any problem.

## Alpha limitations

- An APK build does not establish correct video rendering on a phone. Physical-device/headset behavior and Windows-script execution remain untested.
- VirtualDisplay + WebView reparenting is experimental. A device or website may stop video, render black frames or reject a presentation. Protected/DRM video, cross-origin iframe control, WebXR and all streaming services are not guaranteed.
- Browser texture output is 1920 × 1080. Source resolution and decoding depend on the device; automatic media extraction is absent.
- Google Cardboard SDK, QR lens profiles and roll compensation are absent. The renderer uses yaw/pitch, not positional tracking. The Canvas HUD is not lens-calibrated. Manual eye shift disables browser gaze because its hit mapping otherwise differs between eyes.
- Browser gaze has approximate mapping and a limited vertical activation range. It is not a complete headset browser interface.
- No persistent headset profiles, playlist, subtitle interface, fisheye, NAS/DLNA, full Thai localization or store release signing is implemented yet.

## Upstream references

- [AndroidX Media3](https://github.com/androidx/media)
- [Android VirtualDisplay API](https://developer.android.com/reference/android/hardware/display/VirtualDisplay)
- [Google Cardboard SDK](https://github.com/googlevr/cardboard), for future calibrated viewer integration
- [Android Platform-Tools](https://developer.android.com/tools/releases/platform-tools)

The app is an original native Android prototype rather than a fork of AstriaVR or Wolvic. Dependencies and the checked-in Gradle wrapper retain their upstream terms.
