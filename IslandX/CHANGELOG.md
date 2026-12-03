# Changelog

All notable changes to this project will be documented in this file.

## [Unreleased]

### Fixed
- **OTP while the screen is off**: OTP notifications arriving with the screen off are now remembered (up to 3, max 10 minutes old, only while still posted) and shown on the island as soon as the screen wakes.
- **Notification links in Drop Shelf** are now captured only when "Auto-Capture Clipboard" is enabled (previously they were saved regardless of the setting).
- **Brightness scrubber** remembers when it switched adaptive brightness off and restores it when the island service stops.
- **Microphone mute** set by the island's fallback mute button is now undone when the call ends or the listener disconnects.
- **Manifest**: `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` moved inside the `IslandOverlayService` `<service>` element (required for Android 14+/Play special-use declarations).

- **Media artwork** from transport notifications (YouTube, players) is now decoded and scaled off the main thread; a newer notification for the same app cancels the previous extraction.
- **Live Activities ETA parsing**: decimal values are no longer truncated ("5.2 km" was read as "2km"); Bengali/Devanagari digits and Bangla/Hindi units (মিনিট, ঘণ্টা, কিমি, मिनट, घंटे, किमी …) are understood in Maps and tracking notifications.

- **Hardening**: `BootReceiver` is no longer exported (boot/update broadcasts are still delivered by the system), and every `!!` force-unwrap in the app code (quick-reply buttons, OTP "via app" label, app/contact icon rows) was replaced with null-safe handling.

### Added
- **Bangla OTP support**: Bengali (০-৯) and Devanagari digits are normalised, Bangla OTP wording (ওটিপি, ভেরিফিকেশন কোড, …) is recognised, and "টাকা"/"৳"/"Tk" amounts are not mistaken for codes.
- Provider names for bKash, Nagad, Rocket, Upay, Grameenphone, Robi, Banglalink, Teletalk, Pathao, foodpanda, Daraz, Facebook and Telegram.
- Bangla keywords and delivery/ride stages (রওনা, পৌঁছাবে, নিশ্চিত, প্রস্তুত …) for Live Activity detection.
- Unit tests: `OtpDetectorBanglaTest`, `LiveActivityBanglaTest`.

## [1.0.0] - 2026-12-02

### Added
- **Initial Open-Source Release (MIT License)**.
- Guided 4-step **Quick Setup Wizard** with Android 13+ Restricted Settings sideload helper and OEM-specific battery instructions.
- **Multi-Device Cutout Calibration** supporting `Auto`, `Center`, `Left`, and `Right` anchors, `±180dp` horizontal shift, and auto-fit geometry.
- **Configurable Double-Tap, Swipe & Hold Gestures**, including an interactive **QR / Payment App Picker** (PhonePe, Google Pay, Paytm, BHIM, CRED, Amazon Pay, or any installed UPI/QR scanner).
- **Flexible Quick Calls Dock**: choose **Normal Phone Call**, **WhatsApp Voice**, or **WhatsApp Video** globally and per contact, with dialer fallback when WhatsApp or `CALL_PHONE` is unavailable.
- **Category & Privacy Controls**: independent toggles for Calls, Media (with configurable paused-session auto-hide), Notifications (plus per-app blocklist and inline reply preset chips), OTP detection/compact masking, Live Activities, Charging, Ringer/DND, Bluetooth battery popups, and opt-in Drop Shelf clipboard auto-capture (`EXTRA_IS_SENSITIVE` respected).
- **Offline Settings Backup & Diagnostics**: export/import JSON configuration, reset defaults, and inspect/share on-device crash logs (`last_crash.txt`).

### Fixed
- Guarded API 30/33 windowing, haptic, and notification flags for compatibility down to Android 9 (API 28).
- Normalized OEM battery current readings (`mA` vs `uA`) and display brightness scales (`255` through `8191`).
- Moved media metadata icon loading and quick call contact resolution off the main thread.
- Prevented flashlight toggles from triggering external camera hiding, and reduced idle pill GPU backdrop churn when animations are inactive.
