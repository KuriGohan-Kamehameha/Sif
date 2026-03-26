# Sif – Nintendo DS-Style Screen Mirror for AYN Thor

[![Build Status](https://github.com/KuriGohan-Kamehameha/Sif/actions/workflows/ci.yml/badge.svg)](https://github.com/KuriGohan-Kamehameha/Sif/actions)
[![Release](https://img.shields.io/github/v/release/KuriGohan-Kamehameha/Sif)](https://github.com/KuriGohan-Kamehameha/Sif/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

Sif is a lightweight Android utility for the AYN Thor dual-screen handheld. It captures the
top screen via MediaProjection and mirrors it to the secondary display in real time, recreating
a Nintendo DS-style dual-screen layout. A foreground service keeps the capture session alive;
an Accessibility Service intercepts hardware buttons to trigger captures on demand.

## Table of Contents
1. [Features](#features)
2. [Requirements](#requirements)
3. [Installation](#installation)
4. [Project Structure](#project-structure)
5. [Technical Details](#technical-details)
6. [License](#license)

## Features

### Screen Capture & Mirror
- Captures the primary display via the **MediaProjection API** using a `VirtualDisplay`
  targeting an `ImageReader`.
- Renders captured frames on the physical secondary display via the **Presentation API**
  (`SecondaryDisplayManager` / `ThorPresentation`).
- Filters virtual displays to ensure output targets only the real hardware bottom screen.
- Configurable capture delay and cooldown to avoid redundant captures.

### Hardware Button Interception
- **Accessibility Service** (`ButtonInterceptService`) intercepts global key events to trigger
  captures without touching the screen.
- **Direct gamepad polling** (`GamepadInputMonitor`) as a fallback input path that bypasses
  the Accessibility Service input filter.
- Configurable trigger keycode and scan code via Settings (default: `KEYCODE_BUTTON_START`).
- `TriggerCoordinator` enforces cooldown and delay between successive captures.

### OLED Burn-In Protection
- **Pixel shift** animation (`PixelShiftAnimator`) periodically offsets the displayed image
  to prevent static burn-in on OLED panels.
- Optional **auto-dim** and **color inversion** modes.
- All protection settings are individually toggleable.

### Foreground Service & Lifecycle
- `CaptureSessionService` runs as a persistent foreground service (type:
  `mediaProjection`), keeping the MediaProjection token alive across interactions.
- `SifApp` registers an `AppLifecycleObserver` to track foreground/background state.
- Notification channel `sif_capture` ("Capture Session") satisfies Android 13+ notification
  requirements.

### Settings
- All user preferences persisted with **Jetpack DataStore**.
- Configurable: trigger keycode, capture cooldown, capture delay, display alignment
  (TOP / CENTER / BOTTOM), and all OLED protection options.
- Settings UI built with Jetpack Compose.

## Requirements

- Android **10 (API 29)** or higher (target API 35).
- Java **17+** (bundled with Android Studio).
- Gradle **8.0+** (wrapper included).
- AYN Thor dual-screen hardware; a single physical secondary display is required for
  mirroring.

## Installation

### 🚀 Via Obtainium (Recommended)

1. Install [Obtainium](https://github.com/ImranR98/Obtainium) on your device.
2. Open Obtainium and tap **Add App**.
3. Enter the repository URL:
   ```
   https://github.com/KuriGohan-Kamehameha/Sif
   ```
4. Tap **Add** — Obtainium will fetch the latest APK and install it.
5. In Obtainium app settings for Sif, set APK filter regex to:
   ```
   .*release\.apk$
   ```
   This ensures Obtainium installs the stripped release asset instead of debug builds.
6. Updates are automatically detected when new GitHub releases are published.

### 🛠 Building from Source

> **Note:** The Android project lives inside the `ThorLens/` subdirectory.

```bash
git clone https://github.com/KuriGohan-Kamehameha/Sif.git
cd Sif/ThorLens
# open this directory in Android Studio and let Gradle sync

# debug build + install
./gradlew :app:assembleDebug :app:installDebug

# release APK (minified)
./gradlew :app:assembleRelease
```

Set your Android SDK location in `local.properties`:

```properties
sdk.dir=/path/to/android/sdk
```

Releases are also available on the [GitHub Releases page](https://github.com/KuriGohan-Kamehameha/Sif/releases).

## Project Structure

```
ThorLens/app/src/main/
├── kotlin/com/sif/
│   ├── MainActivity.kt                  # Transparent launcher; starts service and finishes
│   ├── SifApp.kt                        # Application class; notification channel + lifecycle
│   ├── CapturePermissionActivity.kt     # MediaProjection permission dialog
│   ├── capture/
│   │   ├── CaptureSessionService.kt     # Foreground service; owns MediaProjection session
│   │   ├── CaptureManager.kt           # VirtualDisplay + ImageReader capture pipeline
│   │   └── BitmapHolder.kt             # Shared bitmap frame for UI consumption
│   ├── display/
│   │   ├── SecondaryDisplayManager.kt  # Detects physical bottom display; manages Presentation
│   │   ├── ThorPresentation.kt         # Presentation rendered on secondary display
│   │   └── BottomScreenContent.kt      # Compose UI for bottom screen
│   ├── input/
│   │   ├── ButtonInterceptService.kt   # AccessibilityService; intercepts hardware key events
│   │   ├── GamepadInputMonitor.kt      # Direct gamepad polling fallback
│   │   ├── TriggerCoordinator.kt       # Cooldown + delay logic for capture triggers
│   │   └── TriggerReceiver.kt          # BroadcastReceiver for com.sif.TRIGGER intent
│   ├── oled/
│   │   ├── BurnInProtection.kt         # Orchestrates OLED protection modes
│   │   └── PixelShiftAnimator.kt       # Periodic pixel-shift animation
│   └── settings/
│       ├── UserPreferences.kt          # DataStore-backed preferences
│       ├── SettingsViewModel.kt        # ViewModel for settings screen
│       └── SettingsScreen.kt           # Compose settings UI
├── res/
│   ├── drawable/ic_notification.xml    # Notification icon (vector)
│   ├── mipmap-*/ic_launcher*.png       # Launcher icons (all densities)
│   ├── values/strings.xml              # App name, accessibility description
│   ├── values/colors.xml               # Launcher background color
│   ├── xml/accessibility_service_config.xml
│   └── xml/network_security_config.xml
└── AndroidManifest.xml
```

## Technical Details

- **Language**: Kotlin; UI via Jetpack Compose.
- **Min SDK**: 29; **Target SDK**: 35.
- **Screen capture**: `MediaProjection` API + `VirtualDisplay` + `ImageReader`.
- **Secondary display**: `Presentation` API filtered to physical (non-virtual) displays only.
- **Input**: `AccessibilityService` key event interception + direct gamepad polling.
- **Persistence**: Jetpack DataStore for all user settings.
- **Build**: Gradle 8 with Kotlin DSL; ProGuard minification enabled for release builds.
- No telemetry, analytics, or network requests.

## License

MIT © 2026 KuriGohan-Kamehameha

See the [LICENSE](LICENSE) file for full details.
