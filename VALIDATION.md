# Jira VR Player validation

## 0.1.12-alpha

Build, Kotlin tests, lint and 15 JavaScript tests passed. Installed and opened on the S23 Ultra. The browser remained visible under Settings and its WebView advanced a test scroll from 0 to 320 CSS pixels. Added a Kotlin test that verifies web screen and text adjustments preserve theater size.

## 0.1.11-alpha

Build, Kotlin tests, lint and 15 browser tests passed. On the S23 Ultra, the Bilibili mobile page prompted the user to open the provider app. The VR help panel displayed that reason. Back to web returned to VR Browser, and Open app / browser exited VR and opened the same page in the installed Bilibili app.

## 0.1.9-alpha

Build, Kotlin tests, lint and 14 JavaScript tests passed. Installed on the S23 Ultra and observed the app's arrow in both eyes together with successful web-click events. The Android cursor is suppressed in VR and the normal pointer resolver is restored on exit.

## 0.1.8-alpha

Installed and launched on the S23 Ultra after local build, Kotlin tests, Android lint and 14 JavaScript tests passed. Verified the VR Browser opened with its dock hidden, the alignment grid rendered in both eyes, and an Android mouse-source input dispatched a web click. Physical Bluetooth pairing and through-lens appearance were not verified.

## 0.1.7-alpha

Built and installed on the S23 Ultra. Opened VR Browser, verified the compact dock and the default Clicks off state, and confirmed the three-second recenter command via a screen tap and logcat. Kotlin covers fixed-screen cursor mapping and off-screen rejection. The physical headset feel still needs wearer feedback.

## 0.1.6-alpha

The same Bilibili.tv page that stopped after a short mobile preview played with the desktop layout on the S23 Ultra. Watch in VR showed the video in both eyes. At 18.49 seconds the WebView reported active playback, 456 decoded frames and decoded audio. Tested on this page only. Windows build, Kotlin tests, Android lint and 14 JavaScript tests passed.

## 0.1.5-alpha

The Bilibili crop regression checks the visible image after letterboxing. The debug build and 14 JavaScript tests passed, and the build installed on the S23 Ultra. The Bilibili page under test showed an app-only prompt and stopped after a short preview, so continued playback on that page could not be verified.

## 0.1.4-alpha

Version code 5. Windows debug build, Kotlin tests, Android lint and the 13 browser tests passed. The signed debug APK installed over the previous version on the S23 Ultra. A public YouTube video entered Watch in VR and decoded frames. The website's authentication session belongs to whichever browser or app handles the external link. Provider account sign-in, a complete spoken query, and Bilibili content parity were not part of these checks.

## 0.1.3-alpha

Recorded on 2026-12-09. The checkout started clean at `8e0f7ff`. The Android application ID is `com.jira.vrplayer` and the version code is 4.

## Build

| Check | Result |
| --- | --- |
| Windows debug build | Passed using JDK 21, Gradle 8.9, Android SDK 35 and Build Tools 35.0.0 |
| Kotlin tests | 19 passed. Coverage includes stereo packing, the 3D browser gaze intersection, per-eye alignment, live adjustment dwell, neutral cancellation and fixed menu anchoring. |
| JavaScript tests | 13 passed. Coverage includes paused video detection, watch without pausing an active video, video-region detection, seek limits, site play restrictions and media commands in same-origin frames. |
| Android lint | 0 errors, 11 warnings |
| APK signing | Verified with APK Signature Scheme v2 |
| Windows Wi-Fi install | Installed and launched version 0.1.3-alpha on the selected phone |

The tested Windows APK SHA-256 is `444880f0487399980ab74ca631e6ddf48c351464d6f1723a43ba97239d0b2cb2`. A GitHub build uses its own debug signature.

## Galaxy S23 Ultra and Cardboard

The device reported model SM-S918B, Android 17, and Google Android System WebView 158.0.8127.92.

1. Opened **Open Google** from the redesigned app. Typed `site:video.blender.org Big Buck Bunny` in Google and opened the [Blender Video result](https://video.blender.org/w/bf1f3fb5-b119-4f9f-9930-8e20e892b898) inside the same WebView.
2. Tapped the site's Play button and then **Enter VR** while the film was playing. The player image filled each eye in Flat Mono. Captured the Google homepage, search result, film page and actual headset rendering as separate device screenshots.
3. With the owner wearing the headset, gaze dwell triggered both directions of seek on the movie page. Comparing consecutive WebView samples after allowing for elapsed time yielded about +9.75 s, +9.83 s, −10.09 s, and −10.22 s. Logcat also recorded neutral cancellation without firing a control.
4. The owner reported each reopening required a larger turn. The revision anchored the menu to the recentered bearing. Repeated physical openings stayed at yaw 0 and pitch +30° or −30° according to the tilt direction. Returning to neutral cancelled the menu and the owner used gaze Exit VR to return to the same Blender Video page. The later theater dock groups the seek and play actions above the browser, settings, recenter and exit controls.
5. Opened the manual calibration grid on the phone. A temporary 3% separation adjustment moved the two center targets in opposite directions, and returning the slider to 0 restored the center. In the final build, the owner opened the live headset panel and used gaze to adjust separation, size, warp, dwell and menu tilt while remaining in VR. The renderer applies each adjustment immediately.
6. Opened Google on the spatial VR Browser screen. The page appeared inside the finite 3D frame in each eye with a separate control dock. With the headset on, the owner opened YouTube, used the headset keyboard and submitted a search, scrolled in both directions, and navigated by gaze. The mobile YouTube watch page reported active playback, ready state 4 and decoded frames.

The Blender page test used the site's HTML5 player. Cross-origin frame playback depends on the browser and website, and the page's origin restrictions prevent arbitrary Seek and Play/Pause access from a different origin. DRM, full-HUD lens distortion, and roll compensation were outside this check. Audio was observed through decoding counters. Lens comfort and alignment values depend on the physical headset and wearer.
