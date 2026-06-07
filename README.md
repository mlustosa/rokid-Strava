# Rokid Strava HUD

Real-time Strava workout telemetry streamed directly to the **Rokid RV101 AR Glasses** (running YodaOS-Sprite) from your **Samsung S23 Ultra** (running Android 16 / One UI 8). 

This project displays a high-visibility, athletic heads-up display (HUD) on the glasses containing your active workout duration, distance, and pace/speed parsed dynamically from the official Strava app.

---

## Architecture Overview

```
 ┌─────────────────────────┐                 ┌─────────────────────────┐
 │     Samsung Phone       │                 │   Rokid AR Glasses      │
 │    (S23 Ultra, A16)     │                 │   (RV101, YodaOS)       │
 ├─────────────────────────┤                 ├─────────────────────────┤
 │                         │                 │                         │
 │  [Strava Active Rec.]   │                 │   [Bluetooth Server]    │
 │            │ (Post)     │                 │   (RFCOMM socket)       │
 │            ▼            │                 │            │            │
 │  [Notification Listener]│                 │            ▼            │
 │            │ (Intercept)│                 │   [Dashboard Canvas]    │
 │            ▼            │  Bluetooth SPP  │   (Render orange theme) │
 │  [Strava Telemetry Svc]─┼────────────────►│                         │
 │  (Decoupled TX Executor)│  (Custom UUID)  │                         │
 └─────────────────────────┘                 └─────────────────────────┘
```

The system consists of two companion Android applications:
1. **`phone-app`:** Runs on the S23 Ultra. Intercepts Strava active notifications via a `NotificationListenerService`, parses the statistics (distance, duration, pace/speed) using regular expressions, and streams them in the background over classic Bluetooth RFCOMM.
2. **`glasses-app`:** Runs directly on YodaOS-Sprite (Android 12). Acts as a Bluetooth SPP server, receives the newline-delimited JSON data stream, and renders a custom Canvas-based HUD.

---

## Features

- **Premium Sports HUD UI:** Rendered with Strava's branding neon orange (`#FF5722`) and bright white. Uses a pure black background to preserve AR transparency and reduce OLED battery consumption on the glasses.
- **Dynamic Activity Layouts:** Automatically switches between **Run** layout (displays Pace e.g. `/km`) and **Ride** layout (displays Speed e.g. `km/h`) based on the active Strava workout type.
- **Zero-Config Parser:** Extracts metrics directly from the notification tray. Works offline without API keys, developer portal registration, or OAuth redirects.
- **Mock Simulator Mode:** Includes a mock run simulator in the phone app that generates counting running metrics for easy indoor testing.
- **Multithreaded SPP Pipeline:** Decoupled server/client architecture separating socket reads and writes onto separate thread pools to avoid execution blocking or UI stuttering.

---

## Repository Structure

```
rokid-strava/
├── glasses-app/                 # Module running on Rokid RV101 Glasses
│   ├── src/main/
│   │   ├── AndroidManifest.xml  # Sets portrait layout and Bluetooth service
│   │   ├── java/                # Bluetooth Server & Canvas-based drawing UI
│   │   └── res/layout/          # activity_main layout holding Custom View
│   └── build.gradle
├── phone-app/                   # Module running on S23 Ultra
│   ├── src/main/
│   │   ├── AndroidManifest.xml  # Requests Connected Device foreground & notification permissions
│   │   ├── java/                # Notification interceptor, parser, foreground service & UI
│   │   └── res/                 # Layout controls, theme style guides, and strings
│   └── build.gradle
├── build.gradle                 # Root Gradle configuration
├── settings.gradle              # Declares modules
├── gradle.properties            # Build properties configuration
├── gradlew / gradlew.bat        # Gradle wrapper scripts
└── README.md                    # This document
```

---

## Build & Sideload Guide

Ensure you have Android Studio installed. The project compiles with JDK 17/21.

### 1. Compile APKs
Open your terminal at the root of the project and build the debug outputs:
```bash
# Windows
.\gradlew.bat assembleDebug

# macOS / Linux
./gradlew assembleDebug
```
APKs will be generated at:
- Glasses App: `glasses-app/build/outputs/apk/debug/glasses-app-debug.apk`
- Phone App: `phone-app/build/outputs/apk/debug/phone-app-debug.apk`

### 2. Install onto Devices
Connect each device via USB with ADB Debugging enabled:

**Install Glasses App:**
```bash
# Install to Rokid Glasses
adb install "glasses-app/build/outputs/apk/debug/glasses-app-debug.apk"

# Launch the app on the glasses
adb shell am start -n com.rokid.strava.glasses/.MainActivity
```

**Install Phone App:**
```bash
# Install to S23 Ultra
adb install "phone-app/build/outputs/apk/debug/phone-app-debug.apk"
```

---

## Setup & User Instructions

To start streaming metrics, perform the following initial configuration:

1. **Bluetooth Pairing:** Pair your Rokid RV101 glasses with your S23 Ultra via the phone's system Bluetooth settings.
2. **Notification Access (Phone):** Open the **Rokid Strava HUD** app on your phone. In the permissions card, tap **Grant** next to *Notification Access*. Toggle the switch **On** for this app in the system settings screen that opens.
3. **Bluetooth Permission (Phone):** Tap **Grant** next to *Bluetooth Connection* and allow the runtime permissions.
4. **Mock Simulator Test:**
   - Launch the app on your glasses (displays `WAITING FOR PHONE...`).
   - Select your Rokid Glasses from the device spinner on the phone app.
   - Toggle **Mock Run Simulator Mode** **On**.
   - Tap **Start Streaming to Glasses**.
   - Verify the glasses display changes to `CONNECTED` and real-time running stats (elapsed time, distance counting up) start streaming.
5. **Real Strava Workouts:**
   - Turn **Off** Mock Mode.
   - Start recording a Run or Cycle workout in the official **Strava** app.
   - Turn **On** the stream in the controller app. Your glasses will display live workout data!

---

## Publishing to GitHub

To publish this project to your own GitHub repository, execute the following commands in the project root folder:

```bash
# Initialize local git repository
git init

# Add all files to staging (uses .gitignore to exclude build caches)
git add .

# Create initial commit
git commit -m "Initial commit: Rokid Strava HUD working build"

# Rename main branch
git branch -M main

# Add your GitHub remote repository (replace with your repo URL)
git remote add origin https://github.com/YOUR_USERNAME/YOUR_REPO_NAME.git

# Push code to GitHub
git push -u origin main
```
