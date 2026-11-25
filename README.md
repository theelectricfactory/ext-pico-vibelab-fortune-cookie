# Fortune Cookie

## Overview

Fortune Cookie is a spatial app for PICO OS 6. Tap a fortune cookie to crack it open and reveal a message, keep the fortunes you like by dragging them under "Old messages", or throw them into a bowl where they burn away. A new fortune becomes available after a wait that grows with each opening, and the interface is available in English and Simplified Chinese.

## Tech Stack

### Platform

- PICO OS 6
- A single volumetric WindowContainer (1800 × 1300 × 800 dp, fixed world scale, no material background, hidden base panel) holding a 3D scene authored in the Spatial Editor
- 2D panels attached to the scene: the next-fortune countdown, Settings, a first-run welcome panel, how-to hints, and the message printed on each fortune

### Language and SDK

- Kotlin 2.0.0
- Jetpack Compose, through PICO SpatialUI
- PICO Spatial SDK 6.2.8 (BOM `com.pico.spatial:bom`):
  - `com.pico.spatial.core:core`: ECS entities, components and systems, 3D math, model, animation and material resources, spatial audio
  - `com.pico.spatial.ui:platform`: the spatial launch activity and dp-to-meter conversion
  - `com.pico.spatial.ui:foundation`: app launch and the window container, `SpatialView`, attachment panels, spatial gestures, hover effects, controller haptics and depth offsets
  - `com.pico.spatial.ui:design`: `PicoTheme`, typography and SpatialUI text
- PICO Spatial Editor, packaged by the `com.pico.spatial.tools` Gradle plugin 6.2.2

### Build

| | |
|---|---|
| Gradle | 8.13 (wrapper included) |
| Android Gradle Plugin | 8.11.2 |
| Java | 11 (source and target compatibility) |
| compileSdk / minSdk / targetSdk | 35 / 35 / 35 |
| ABI | arm64-v8a |

### Content creation tools

ElevenLabs, Tripo AI, Figma Make, Weavy, Blender, OpenAI.

### AI Model

Claude Opus 5.5 (Anthropic)

## Requirements and Setup

- PICO Spatial SDK 6.2 installed, including the Spatial Editor 6.2
- JDK 17 or newer, which the Android Gradle Plugin 8.x needs to run (the code itself targets Java 11)
- Android SDK with API level 35
- A PICO headset running PICO OS 6, or the PICO emulator
- Recommended: the PICO CLI (`npm install -g @picoxr/pico-cli`), to run the PICO emulator and install the app on a headset or emulator

Create a `local.properties` file in the project root (it is not checked in) with the absolute path to your Android SDK and to the root of your PICO SDK installation. The Spatial Editor module needs the PICO SDK path to package the 3D scene. On macOS these are usually `~/Library/Android/sdk` and `~/Library/PICO/sdk`, written out in full:

```properties
sdk.dir=<absolute path to the Android SDK>
spatial.tools.dir=<absolute path to the PICO SDK root>
```

## Build

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. A release build needs its own signing configuration.

## Project Structure

```
app/                    The application: Kotlin sources, fonts, strings (English and Simplified Chinese),
                        and the 3D models and audio loaded at runtime (src/main/assets/)
editor-asset/           The Spatial Editor project (the room scene: cookie, plate, lanterns, candles),
                        packaged into editor-asset.bundle on every build
gradle/                 Version catalog and Gradle wrapper
```
