# GameZ Beta — Privacy

GameZ is designed as a local, offline-first gaming utility. Your data stays on your device.

## What GameZ does NOT collect

- No accounts and no sign-in.
- No analytics, tracking, crash reporting, or advertising SDKs.
- No collection or upload of personal data, identifiers, gameplay footage, or device telemetry.
- No access to contacts, photos, camera, microphone, or location.

## Data stored on your device

All settings, per-game profiles, session history, and generated shader caches are stored locally in the app's private storage and never leave your device.

## Network access

GameZ uses the internet only for:

- Checking for a newer GitHub Release (reading `version.json` and the public GitHub Releases API of `HM-dev3/Gamz`).
- Opening links that you explicitly tap (GitHub, social profiles, Buy Me a Coffee).

## Permissions explained

- **Accessibility service**: draws the in-game overlay, reads the foreground app name to auto-pause/resume, and keeps the overlay isolated from screen capture.
- **Display over other apps**: shows the overlay, HUD, crosshair, and edge beacon above games.
- **Notifications**: shows the foreground engine notification and the Wireless Debugging pairing helper.
- **Battery optimization exemption**: keeps the frame generation session alive while you play.
- **Internet**: update checks and community links.
- **Wireless Debugging pairing**: grants the UID 2000 companion daemon that provides silent screen capture, system overrides, and background app control without root. GameZ never patches game files.
- **Query installed apps**: lists launchable apps so you can choose games, booster targets, and hidden apps.

## Screen capture

The screen image is captured through Android MediaProjection exclusively to generate frames and display them back to you in real time. No frame is recorded, stored, or transmitted.

## Contact

Questions: https://hasibm.com
