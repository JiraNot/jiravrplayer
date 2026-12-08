# Jira VR Player — 0.1.12-alpha

In the headset browser, open **Settings → Web view** to adjust **Web screen size** and **Web text size** on the live page. You can also adjust both under **VR settings → VR Browser** on the phone. The theater screen size is independent.

When a website blocks playback, reports a media error, asks to use its app, or cannot supply a usable video frame, the theater offers **Back to web** and **Open app / browser**. Provider prompts are shown only when identified in the page.

Bilibili.tv opens in its desktop layout by default. **Switch Bilibili site layout** in the browser menu reloads the page in the site's mobile or desktop layout. If the site shows a cookie dialog, handle it in the browser before entering the theater.

The phone browser uses one toolbar while a page is open. Its menu includes **Toggle wide web view** for landscape and **Open in browser or app** for pages that require an existing account. Android chooses the installed handler. Account sessions in that handler stay separate from the app's WebView.

The headset **Lists** panel shows video and playlist links or comments already available on supported YouTube and Bilibili pages. The site controls which items are loaded and whether a video is playable. **Voice search** uses Android speech recognition with microphone permission. In VR, review the recognized query before selecting **Search**.

Native Android app for watching web-browser video, local videos and photos in a Cardboard-style headset. The primary path is **HTTPS browser → video → side-by-side display → head-controlled player menu**. Mono shows a normal 2D video to both eyes; it does not create stereoscopic depth.

Repository: [JiraNot/jiravrplayer](https://github.com/JiraNot/jiravrplayer)

See [VALIDATION.md](VALIDATION.md) for the Windows build, regression tests and Galaxy S23 Ultra results.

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

This execution-policy bypass applies to that PowerShell process. Use the full commands above for Android lint and Node tests in addition to the build helper.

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
.\install-s23-wifi.cmd -DeviceSerial PHONE_IP:CONNECTION_PORT -Apk "C:\path\JiraVRPlayer-v0.1.3-alpha-debug.apk"
```

Replace the placeholders with the phone's current address and connection port. `-DeviceSerial` is required. Without `-Apk`, the helper checks local APK filenames beside the script and the normal build output. It connects to that device, checks authorization, installs with `adb install -r` and attempts to launch the activity. Read its result and `install-s23-wifi.log`. It does not automatically uninstall an app with a different signing key.

The Wi-Fi helper installed and launched the debug APK on a Galaxy S23 Ultra from Windows.

## Playback

### Browser video

1. In **Browser**, enter a search term or HTTPS address. **Open Google** brings up the Google homepage inside the app. **Browse in VR** opens it directly on the spatial browser screen.
2. Open a result. When the app detects an accessible player, **Watch in VR** attempts to start or continue playback and opens VR Theater. If the website requires its own Play tap, use the page's controls or click Play with gaze in VR Browser.
3. In the headset browser, use **Back**, **Scroll up**, **Scroll down**, **Search** and **YouTube** from the dock. Search includes a gaze keyboard for English, numbers and Thai. The YouTube shortcut opens YouTube's mobile website in the spatial browser.

The browser runs in a private `VirtualDisplay` and `Presentation` backed by an OpenGL external texture. VR Browser projects the page onto a finite screen in a 3D scene using a separate position for each eye. The head's center ray maps back to the web viewport for gaze clicks. VR Theater centers a supported top-level HTML5 video in Flat Mono. Stereo and panorama require a valid video region. Native fullscreen accounts for letterboxing with the video's intrinsic dimensions. The browser and theater use the same WebView session.

Android Back exits VR and returns to the same browser session. Backgrounding pauses accessible HTML5 media and local playback. Tap Play after returning.

Head-menu media commands target accessible HTML5 video, including players in same-origin frames. Play requests wait for the browser's playback promise. If the website requires a user gesture, exit VR and tap the site's Play button. Cross-origin frames and DRM can impose limits on playback or controls. The app retains the browser's origin, HTTPS and certificate checks.

### Local media and direct streams

- In **Media**, open a video, image or panorama using Android's file picker.
- **Open a direct stream URL** accepts HTTPS media URLs, including supported MP4, HLS and DASH sources. Playback depends on the server, codec and device.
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

Look straight ahead when entering VR. Tap the screen or choose **Recenter** to set a new viewing direction.

- In Flat mode, tilt up or down beyond about 20° for 350 ms to open the player menu. In VR180 and VR360, hold the tilt, return near center, then repeat the tilt in the same direction to open it.
- Begin near the direction set by Recenter. The menu stays anchored there across repeated openings. Opening with an upward or downward tilt selects the corresponding side of the screen.
- Move toward the desired button and hold. The default hold is 900 ms. Move away from the button initially beneath the reticle before selecting it.
- Return to the neutral viewing direction, within about ±8°, to cancel the menu. Menu rows are placed away from this band to avoid accidental zoom when returning to the film.
- The theater dock groups **−10 sec**, **Play / Pause** and **+10 sec** above the utility controls. **Browse** returns to VR Browser and **Settings** opens the live side panel.
- The VR Browser display and dock stay in place as the cursor follows your head. Website clicks start off. Select **Clicks off** to arm them, move onto a link, then hold for 2.1 seconds. The dock blocks website clicks beneath it.
- The browser dock hides after 3.2 seconds away from it. Hold a look up, down, left, or right to show it, or right-click with an Android-paired mouse. Left-click selects and the wheel scrolls the web page. Voice search is on the headset keyboard.
- In VR, the app displays a stereo mouse arrow at the click location. The Android cursor returns when you exit VR.
- The mouse keeps control when its idle arrow hides. Middle-click or tap the phone screen once to return to gaze.
- **Lenses → Grid / Test eye** shows an achromatic alignment grid, with a left/right eye isolation mode. Each eye has an optional color-fringe setting for Flat rendering. This adjustment changes red and blue alignment and does not replace a corrective lens prescription.
- **Recenter** starts a three-second countdown and sets the center from your pose at the end. Look straight ahead during the countdown. Use Android Back if head tracking is unavailable.

### Manual calibration without a QR code

1. Open **VR settings → Start live headset setup**, or use **Settings** from the headset theater or browser dock.
2. On the side panel, use the gaze **− / +** buttons. **Lenses** holds eye separation, image size and lens warp. **Per-eye alignment** holds independent horizontal and vertical positions.
3. **Grid** switches to an alignment pattern while you adjust. Look straight and use the center marks and horizon to make small changes. The renderer updates on each selection.
4. **Picture** holds the source packing, Flat / VR180 / VR360 projection, panorama field of view and flat head lock. **Head controls** holds the menu tilt and gaze hold time. Changes persist on the phone. **Restore VR defaults** remains available in phone settings.

## Code map

| File | Purpose |
| --- | --- |
| `MainActivity.kt` | Browser/media selection, Media3, virtual display and media commands |
| `PlayerChrome.kt` | Browser, Media and settings navigation outside the headset |
| `VrSettings.kt` | Lens setup, settings storage and calibration grid |
| `VrRenderer.kt` | OpenGL ES 2.0 texture rendering, stereo crop and projection |
| `VrGeometry.kt` | Pose model and independent stereo crop/aspect definitions |
| `HeadTracker.kt` | Rotation-vector sensing and recentered yaw/pitch |
| `GazeMenuState.kt` | Testable menu opening, selection, dwell and cancellation |
| `GazeOverlay.kt` | Duplicated HUD, reticle and optional browser gaze |
| `app/src/main/assets/browser-video-controls.js` | Promise-aware HTML5 video commands |
| `app/src/main/assets/browser-video-region.js` | Browser video bounds and fullscreen letterboxing |
| `tools/test-browser-controls.mjs` | Browser-command and video-region regression tests |

Kotlin sources are under `app/src/main/java/com/jira/vrplayer/`. Kotlin regression tests cover stereo aspect, intentional menu activation and dwell selection. JavaScript tests cover media commands, inline video bounds and fullscreen letterboxing.

## Device checks still required

1. Check panorama seams and comfort after manual lens calibration. Evaluate extended playback, thermals and dropped frames.
2. Exercise additional website players, embedded media and browser gesture rejection.

## Alpha limitations

- VirtualDisplay + WebView reparenting is experimental. Sites may stop video, render black frames or reject a presentation. Protected video, iframe controls and WebXR are outside the verified cases.
- Browser texture output is 1920 × 1080. Stereo and panorama cropping require a visible, untransformed top-level video or native video fullscreen. CSS overlays and native site controls may still cover video pixels.
- Manual calibration aligns the renderer and reticle with the per-eye settings. Cardboard SDK, QR viewer profiles, roll compensation and calibrated distortion of the full HUD remain outside this build. Web clicks require centered offsets.
- Browser gaze has approximate mapping and a limited vertical activation range. It is not a complete headset browser interface.
- No persistent headset profiles, playlist, subtitle interface, fisheye, NAS/DLNA, full Thai localization or store release signing is implemented yet.

## Upstream references

- [AndroidX Media3](https://github.com/androidx/media)
- [Android VirtualDisplay API](https://developer.android.com/reference/android/hardware/display/VirtualDisplay)
- [Google Cardboard SDK](https://github.com/googlevr/cardboard), for future calibrated viewer integration
- [Android Platform-Tools](https://developer.android.com/tools/releases/platform-tools)

The app is an original native Android prototype rather than a fork of AstriaVR or Wolvic. Dependencies and the checked-in Gradle wrapper retain their upstream terms.
