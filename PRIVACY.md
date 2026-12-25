# GameZ Beta — Privacy

GameZ is designed as a local, offline-first gaming utility. Your data stays on your device.

## What GameZ does NOT collect

- No accounts and no sign-in.
- No analytics, tracking, crash reporting, or advertising SDKs.
- No collection or upload of personal data, identifiers, gameplay footage, or device telemetry.
- No access to contacts, photos, camera, or location.
- **Microphone** (optional): used only when you choose **Mic** audio in the built-in Screen Recorder.

## Data stored on your device

All settings, per-game profiles, session history, and local engine caches are stored strictly in the app's private storage and never leave your device.

Screen recordings and screenshots are created only when you start them, and are saved locally on your device (`Movies/GameZ` and `Pictures/GameZ`). They are never uploaded.

## Network access

GameZ uses the internet only for:

- The required daily (every 24 hours) and post-reboot online check-in against GitHub, which verifies access and checks for updates using `version.json` and the official release information of `HM-dev3/Gamz`.
- Checking for a newer GitHub Release (reading the public GitHub Releases page of `HM-dev3/Gamz`).
- Opening links that you explicitly tap (GitHub, social profiles, Buy Me a Coffee).

## Permissions explained

- **Display over other apps**: renders smooth frames, the overlay, HUD, crosshair, and edge beacon above games.
- **Notifications**: shows the active engine notification and the Wireless Debugging pairing helper.
- **Battery optimization exemption**: keeps your gaming session active while you play.
- **Internet**: update checks and community links.
- **Wireless Debugging pairing (or Shizuku / PC ADB on Android 9 & 10)**: activates GameZ's built-in companion service for silent screen capture, display tuning, and background app cleanup without root. GameZ never patches game files.
- **Query installed apps**: lists launchable apps so you can choose games, booster targets, and hidden apps.

## Screen capture

The screen image is captured through Android's standard screen capture exclusively to generate frames and display them back to you in real time. No frame is recorded, stored, or transmitted unless you explicitly start the built-in Screen Recorder or take a Screenshot; those files stay on your device.

## Contact

Questions: https://hasibm.com
