# Validation — Jira VR Player 0.1.1-alpha

Recorded on 2026-12-08. This report describes the local Linux build of this
revision; GitHub Actions has its own per-commit result.

## Passed

| Check | Observed result |
| --- | --- |
| Android dependency/SDK metadata | `:app:checkDebugAarMetadata` passed |
| Debug APK assembly | `:app:assembleDebug` passed |
| Kotlin unit tests | `:app:testDebugUnitTest`: 9 tests, 0 failures, 0 errors |
| Browser command regression tests | `node --test tools/test-browser-controls.mjs`: 6 tests, 6 passed |
| Android Lint | `:app:lintDebug`: 0 errors, 8 warnings |
| APK signature | `apksigner verify --verbose --print-certs`: verified with APK Signature Scheme v2 |
| APK package metadata | `aapt dump badging` confirmed application id, version and SDK levels |

The combined assemble/unit-test/lint invocation finished with **BUILD SUCCESSFUL**,
exit code 0, in 2 minutes 14 seconds. Toolchain: Temurin JDK 17.0.21.1,
Gradle 8.9, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, SDK 35,
Build Tools 35.0.0, Media3 1.8.0.

### APK from this local validation

- File: `JiraVRPlayer-v0.1.1-alpha-debug.apk`
- Size: 4,884,518 bytes
- Application id: `com.jira.vrplayer`
- Version name/code: `0.1.1-alpha` / `2`
- Minimum SDK: 26; target SDK: 34; compile SDK: 35
- SHA-256: `65d665f8b1bf7aa1131d0d492383bb1ad9a7f115d69555bb9e6ec895aad3efe2`
- Signed with a development debug key. A separately built CI APK may have a
  different checksum and debug signing key.

### Regression coverage

Kotlin tests cover Full/Half SBS and Top-Bottom aspect/layout handling, neutral
head return cancelling the menu, deliberate arming, full dwell timing, changing
targets resetting dwell, and yaw wrapping. JavaScript tests exercise the actual
browser asset script: rejected/successful play promises, pause, no video,
bounded seeks and a completed older promise not overwriting a newer command.

## Remaining Lint warnings

The warnings were reviewed and remain visible; no lint baseline or broad
suppression was added to make the build pass.

- `OldTargetApi`: target SDK remains 34 pending Android-version testing.
- `DiscouragedApi`: landscape restriction is intended for the phone headset prototype.
- `SetJavaScriptEnabled`: JavaScript is required by websites; there is no native
  JavaScript bridge, TLS bypass or file/content access enabled.
- `DataExtractionRules`: explicit newer Android backup/device-transfer rules are pending.
- `DrawAllocation`: some HUD draw code still allocates temporary objects.
- `MissingApplicationIcon`: a dedicated launcher icon is pending.
- `ViewConstructor`: the HUD is created programmatically with callbacks.
- `SetTextI18n`: the prototype UI is not fully localized yet.

## Not verified

- No emulator or physical phone execution was performed in this workspace.
- A connection attempt to the user-specified Wi-Fi ADB endpoint returned
  **Network is unreachable**. The remote executor cannot access that home LAN;
  this does not prove that the phone's ADB service is unavailable.
- The Windows build/ADB scripts were read and checked, but were not run on Windows.
- Browser video surfaces, site fullscreen transitions, frame rate, sensor direction,
  heat, lens comfort, protected video and specific Samsung/WebView behavior remain
  device checks. No claim is made that every streaming website works.

No private device address, pairing code, SDK path or signing key is committed.
