<div align="center">

<img src="docs/assets/hero-banner.jpg" alt="IslandX for Android Banner" width="100%" />

# IslandX for Android

[![Android CI](https://github.com/hrxhit/Dynamic-Island/actions/workflows/android.yml/badge.svg)](https://github.com/hrxhit/Dynamic-Island/actions/workflows/android.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-30D158.svg)](LICENSE)
![Min SDK](https://img.shields.io/badge/API-28%2B%20(Android%209%E2%80%9314%2B)-0A84FF)
![Offline Only](https://img.shields.io/badge/Network-Zero%20INTERNET%20Permission-111315)

A fluid, cutout-aware Dynamic Island experience for Android built with Kotlin and Jetpack Compose. Engineered for hardware punch-holes (**center, left, or right**), **100% offline** with **zero `INTERNET` permission** — your notifications, OTPs, clipboard items, calls, and preferences never leave your phone.

</div>

---

## App & Live Island Previews

<div align="center">
<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/assets/screen-overview.png" alt="Island Overview Screen" width="250" /><br />
      <strong>Island Overview</strong><br />
      <sub>Readiness, UPI QR, Cutout Fit &amp; Quick Summary</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/assets/screen-design-studio.png" alt="Design Studio Screen" width="250" /><br />
      <strong>Design &amp; Live Stage</strong><br />
      <sub>Classic / Glass / Aurora / Stealth Themes &amp; Live Pill</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/assets/screen-cutout-radar.png" alt="Cutout and Controls Screen" width="250" /><br />
      <strong>Cutout Radar &amp; Controls</strong><br />
      <sub>Auto Punch-Hole Detection &amp; Double-Tap QR Picker</sub>
    </td>
  </tr>
</table>
</div>

---

## Hardware Cutouts & Live Capsule States

<div align="center">
  <img src="docs/assets/cutouts-and-states.svg" alt="Supported Camera Cutouts and Live Capsule States" width="100%" />
</div>

---

## Features

- 🎯 **Cutout-Aware Capsule Engine**: Auto-detects camera punch-hole coordinates via `DisplayCutout`, with `Auto`, `Center`, `Left`, and `Right` anchor modes plus 1dp manual fine-tuning (`X`, `Y`, `Width`, `Height`, `Corner Curve`).
- 🔐 **Universal OTP & Confirmation Codes**: Detects verification codes from **SMS, Truecaller, Gmail/Email apps, GitHub, Discord, and banking alerts** — shows the **host app icon** (e.g., Mail icon on email codes), displays the code directly on the compact pill (with optional `••••` masking), and gives a **1-tap Copy OTP** button when expanded.
- 📞 **Live Calls & Configurable Quick Calls Dock**:
  - Incoming & ongoing Cellular + WhatsApp call banners with mute, speaker routing, answer, and hang-up controls.
  - Swipe gesture opens up to 5 favorite contacts; supports **Normal Phone Call**, **WhatsApp Voice**, or **WhatsApp Video** globally and per contact (with automatic dialer fallback).
- 💳 **Interactive Double-Tap, Swipe & QR / UPI Launcher**:
  - Configure idle **Double-Tap**, **Swipe Left**, **Swipe Right**, and **Long-Press (Hold)** actions independently.
  - Choose from Flashlight Toggle, **QR / Payment Scanner** (pick PhonePe, Google Pay, Paytm, BHIM, CRED, Amazon Pay, or **any installed QR/UPI app**), Play/Pause Media, Focus Timer, Brightness & Volume Scrubber, Quick Calls, Drop Shelf, App Arc, or any custom app.
- 🎵 **Media Player Capsule**: Live album art ambient glow, waveform visualizer, seek scrubbing, track skip, and configurable paused-media auto-hide timeout.
- 💬 **Smart Notifications & Quick Reply**: Conversation grouping, multi-account social handle cleanup, lockscreen privacy redaction, per-app blocklist, and inline quick replies with preset chips (`👍`, `OK`, `Busy`).
- 🧭 **Live Activities, Drop Shelf & Utilities**: Turn-by-turn Maps navigation, active file upload/download rings, ride/delivery stage steppers, Focus Timer countdown, Torch indicator, Bluetooth accessory battery popups, and Brightness/Volume edge scrubber.
- 💾 **Offline Settings Backup & Local Crash Logger**: Export/Import full configuration JSON offline; uncaught exceptions stay strictly on-device (`filesDir/last_crash.txt`).
- 🔋 **Battery-Optimized Lifecycle**: Stops Compose rendering, sets overlay views to `View.GONE`, pauses heavy notification/media parsing, and unregisters gyroscope sensors automatically when the screen turns off.

---

## Permissions Breakdown

| Permission | Required? | Why It's Used |
|---|---|---|
| **Display Over Other Apps** (`SYSTEM_ALERT_WINDOW`) | Required (unless Accessibility overlay used) | Renders the floating Island capsule around your front camera cutout. |
| **Notification Access** (`NotificationListenerService`) | Required | Reads media sessions, calls, live navigation/delivery updates, OTPs, and messages locally. |
| **Battery Optimization Exemption** | Recommended | Prevents aggressive OEM task killers from stopping the overlay in background. |
| **Accessibility Service** (`TYPE_ACCESSIBILITY_OVERLAY`) | Optional | Draws above the status bar scrim and detects Quick Settings / fullscreen video to auto-hide smoothly. |
| **Contacts & Phone Call** (`READ_CONTACTS`, `CALL_PHONE`) | Optional | Populates Quick Calls favorites and places direct calls (falls back to dialer without `CALL_PHONE`). |
| **Bluetooth Connect** (`BLUETOOTH_CONNECT`, Android 12+) | Optional | Displays headphone/earbud names and battery percentages when connected. |
| **Usage Access** (`PACKAGE_USAGE_STATS`) | Optional | Orders recent apps dynamically inside the App Arc switcher. |
| **Modify System Settings** (`WRITE_SETTINGS`) | Optional | Lets the built-in Edge Scrubber adjust screen brightness. |

> **Privacy Guarantee**: `AndroidManifest.xml` does **not** declare `android.permission.INTERNET`. The app has no analytics SDKs, no crash uploaders, and no remote servers.

---

## First-Time Sideload Guide (Android 13+ "Restricted Settings")

<details>
<summary><strong>Click to expand step-by-step Android 13+ sideload instructions</strong></summary>

When installing an APK outside the Play Store on Android 13 or newer, **Notification Access** or **Accessibility Service** toggles may initially appear greyed out ("Restricted setting"):

1. Open your phone **Settings → Apps → IslandX** (or tap **Open App Info** inside the in-app Setup Wizard).
2. Tap the **⋮** menu icon in the top-right corner.
3. Tap **Allow restricted settings** and confirm your screen lock.
4. Return to IslandX and grant **Notification Access** / **Accessibility**.

</details>

---

## Keeping IslandX Alive (OEM Battery Guide)

<details>
<summary><strong>Click to expand brand-specific background settings (Xiaomi, Vivo, Oppo, OnePlus, Samsung, Pixel)</strong></summary>

- **Xiaomi / Redmi / POCO (MIUI / HyperOS)**: App Info → enable **Autostart**, set Battery Saver to **No restrictions**, and lock the app in Recents if needed.
- **Vivo / iQOO (FuntouchOS / OriginOS)**: App Info → Battery → select **Unrestricted** / allow **High background power usage**.
- **Oppo / Realme / OnePlus (ColorOS / OxygenOS)**: App Info → Battery usage → enable **Allow background activity** and **Allow auto-launch**.
- **Samsung (OneUI)**: App Info → Battery → **Unrestricted**, and ensure IslandX is not inside *Sleeping* or *Deep sleeping apps*.
- **Pixel / AOSP**: Set App Battery Usage to **Unrestricted**.

</details>

---

## Build from Source

### Prerequisites
- JDK 17
- Android SDK Platform 34 (`compileSdk = 34`, `minSdk = 28`)

### Debug Build & Tests
```bash
git clone https://github.com/hrxhit/Dynamic-Island.git
cd Dynamic-Island

./gradlew testDebugUnitTest lintDebug assembleDebug
```

### Release Signed APK
1. Copy `keystore.properties.example` to `keystore.properties` (never commit `keystore.properties` or `*.jks`).
2. Fill in your keystore path (`storeFile`), alias, and passwords.
3. Build the release APK:
   ```bash
   ./gradlew assembleRelease
   ```
   Output APK: `app/build/outputs/apk/release/app-release.apk`

---

## License

Released under the [MIT License](LICENSE).
