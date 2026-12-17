# Fortune Cookie

## Overview

Fortune Cookie is a spatial app for PICO OS 6. Tap a fortune cookie to crack it open and reveal a message, keep the fortunes you like by dragging them under "Old messages", or throw them into a bowl where they burn away. A new fortune becomes available after a wait that grows with each opening, from 30 seconds up to an hour, and the interface is available in English and Simplified Chinese.

Fortune Cookie is made to be published on **PICO VibeLab**.

- **Fortunes:** there are 200 messages, and none repeats until all of them have come out.
- **Saved between sessions:** the fortunes the user keeps, where each one was left, and the wait for the next one are stored on the device.
- **Settings:** language, music and sounds, and a way to see the welcome panel again. On first launch the app follows the device's language.
- **Sound:** background music, and spatial sound effects that come from the cookie and the bowl.

## Tech Stack

### Platform

- PICO OS 6
- A single volumetric WindowContainer (1800 × 1300 × 800 dp, fixed world scale, no material background, hidden base panel) holding a 3D scene authored in the PICO Spatial Editor
- 2D panels attached to the scene: the next-fortune countdown, Settings, a first-run welcome panel, how-to hints, and the message printed on each fortune
- No permissions: the app does not request any

### Language and SDK

- Kotlin 2.0.0
- Jetpack Compose, through PICO SpatialUI
- PICO Spatial SDK 6.2.8 (BOM `com.pico.spatial:bom`):
  - `com.pico.spatial.core:core`: ECS entities, components and systems, 3D math, model, animation and material resources, spatial audio
  - `com.pico.spatial.ui:platform`: the spatial launch activity and dp-to-meter conversion
  - `com.pico.spatial.ui:foundation`: app launch and the window container, `SpatialView`, attachment panels, spatial gestures, hover effects, controller haptics and depth offsets
  - `com.pico.spatial.ui:design`: `PicoTheme`, typography and SpatialUI text
- 3D content: the Spatial Editor scene, included already packed as `editor-asset.bundle`, and `.glb` models loaded directly from the app's assets

### Build

| | |
|---|---|
| Gradle | 8.13 (wrapper included) |
| Android Gradle Plugin | 8.13.2 |
| Java | 11 (source and target compatibility) |
| compileSdk / minSdk / targetSdk | 35 / 35 / 35 |
| ABI | arm64-v8a |

### Content creation tools

ElevenLabs, Tripo AI, Figma Make, Weavy, Blender, OpenAI.

### AI Model

Claude Opus 5.5 (Anthropic)

## Requirements and Setup

- JDK 17 or newer, which the Android Gradle Plugin 8.x needs to run (the code itself targets Java 11)
- Android SDK with API level 35
- A PICO headset running PICO OS 6, or the PICO emulator
- Recommended: the PICO CLI (`npm install -g @picoxr/pico-cli`), to run the PICO emulator and install the app on a headset or emulator

Create a `local.properties` file in the project root (it is not checked in) with the absolute path to your Android SDK. On macOS this is usually `~/Library/Android/sdk`, written out in full:

```properties
sdk.dir=<absolute path to the Android SDK>
```

The PICO Spatial SDK is downloaded by Gradle, and the 3D scene is included already packed, so nothing else needs to be installed to build the app.

## Build

To test the app on a headset or emulator, build the debug version:

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

To build the release version, which is the one PICO builds for PICO VibeLab:

```bash
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release-unsigned.apk`. It is unsigned, so it cannot be installed as it is: PICO signs the published version.

## Project Structure

```
app/                    The application: Kotlin sources, fonts, strings (English and Simplified Chinese),
                        and the packed 3D scene, 3D models and audio loaded at runtime (src/main/assets/)
editor-asset/           The Spatial Editor project the scene was made in (cookie, plate, lanterns, candles).
                        It is not part of the build: its result is already included in
                        app/src/main/assets/editor-asset.bundle
gradle/                 Version catalog and Gradle wrapper
licenses/               Licenses of the fonts
```

To change the 3D scene, edit `editor-asset/src/main/res3d/SpatialPackContent` in the PICO Spatial Editor, then pack it again with the PICO CLI:

```bash
pico-cli editor pack --project editor-asset/src/main/res3d/SpatialPackContent --target-app-root .
```
