# NeoCRT

Live camera-to-ASCII Android app with a minimal UI, front/back camera toggle, and per-glyph color support.

## Features
- Real-time ASCII rendering from the camera
- Front/back camera toggle
- Save ASCII frames to Gallery (PNG)
- Record video (long-press shutter)
- Monochrome phosphor or true RGB per-glyph rendering

## Requirements
- Android Studio (latest stable)
- JDK 17 (recommended)
- Android device or emulator with camera

## Setup
1. Open the project in Android Studio.
2. Set Gradle JDK to 17.
3. Sync the project.

## Run
Use Android Studio Run or:

```zsh
./gradlew installDebug
```

## Controls
- Tap shutter: Save ASCII image
- Long-press shutter: Start/stop recording
- Camera switch button: Toggle front/back

## Permissions
The app requests:
- `android.permission.CAMERA`
- `android.permission.RECORD_AUDIO` (for video recording)

## Build

```zsh
./gradlew build
```

## Troubleshooting
- If Gradle fails with a Java version error, switch to JDK 17 and retry:

```zsh
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
./gradlew build
```

## Project Structure
- `app/src/main/java/com/example/neocrt/MainActivity.kt` — CameraX + UI
- `app/src/main/java/com/example/neocrt/AsciiEngine.kt` — ASCII rendering engine

## License
Add your license here.
