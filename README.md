# Campus Digital Twin Guide

This project supports both:

- A mobile-first web app for desktop and mobile browsers (`index.html`, `styles.css`, `app.js`).
- A separate native Android app in [`android/`](./android/) using Kotlin and MapLibre Native. The Android app does not use a WebView.

Both apps use the same `Digital_Twin.kml` campus data and `campus-config.json` configuration.

## Run in a web browser

Requires Python 3. From the repository root:

```powershell
python -m http.server 8000
```

Open [http://localhost:8000/](http://localhost:8000/). The VS Code task **Start web preview** runs the same server.

For browser geolocation, localhost is treated as a secure context. Map tiles, MapLibre, glyphs, and walking directions require an internet connection.

## Build and run the Android app

Requirements:

- Android Studio with Android SDK Platform 35
- JDK 17 or newer

Open the `android/` directory in Android Studio, sync Gradle, connect an Android device or start an emulator, and run the `app` configuration. The VS Code tasks **Build Android APK** and **Install Android app on connected device** can also be used.

The debug APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`. From PowerShell, the wrapper can build it with:

```powershell
cd android
.\gradlew.bat :app:assembleDebug
```

The app requests location only when navigation starts. When calculating a route, it sends the current position and destination to the public walking router. The app does not store the location.

## Configure campus data

Edit `campus-config.json`:

```json
{
  "mainGate": null,
  "emergencyEntrance": null,
  "roadClosures": [],
  "parking": {
    "available": null,
    "capacity": null
  }
}
```

- Enter only field-verified `[longitude, latitude]` coordinates.
- Closure coordinates are line segments along a field-verified closed road.
- Parking availability is manually editable in this prototype.
- Do not invent coordinates or show a closure without field verification.

## External services and limitations

- MapLibre GL JS for the web app and MapLibre Native for Android
- Esri World Imagery and OpenStreetMap tiles (attribution is shown in-app)
- Public OSRM walking router at `https://routing.openstreetmap.de/`

The public router is suitable for a demo or low-volume testing, not guaranteed availability or high concurrent traffic. Use a maintained hosted router or a verified, self-hosted walking graph for production.
