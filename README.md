# Salah Lock

Native Android app (Kotlin, Jetpack Compose) that calculates the five daily prayer times offline using the Adhan library and blocks user-selected apps during prayer times until you confirm you prayed.

- Silent mode only — no adhan or sounds.
- Never blocks Phone, Settings, or emergency apps.
- Survives app restarts and phone reboots (foreground service + boot receiver + offline Room/DataStore persistence).
- Supports Arabic (RTL), English, French, Turkish, Urdu (RTL), Indonesian, and Spanish.

## Build & Download APK via GitHub Actions

Every push to `main` (or manual run from the **Actions** tab) automatically builds the installable APK and uploads it as **`SalahLock-debug-apk`**.

1. Open this repository in your phone's browser.
2. Tap **Actions** → select the latest **Build Salah Lock APK** run.
3. Scroll down to **Artifacts** and tap **SalahLock-debug-apk** to download the ZIP.
4. Open the downloaded ZIP in your **Files** app to extract `app-debug.apk`.
5. Tap `app-debug.apk` to install (enable **Allow from this source** if prompted).
