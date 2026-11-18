# Store graphics

All Play Store artwork for LocalSend Plus, generated from real app captures.

## Upload these

| Play Console slot | File | Required size | Notes |
|---|---|---|---|
| App icon | `brand/app-icon-512.png` | 512×512 | 32-bit PNG, opaque, no rounded corners baked in |
| Feature graphic | `feature-graphic-1024x500.png` | 1024×500 | No alpha, key content ≥ 50 px from the edges |
| TV banner | `tv-banner-1280x720.png` | 1280×720 | Required for the Android TV form factor |
| TV screenshots (minimum 4, clean UI) | `play-console/01-home.png` … `04-file-manager.png` | 1920×1080 | **Start here** — no captions/borders, safest for validation |
| TV screenshots (marketing set) | `screenshots/01-home.png` … `08-private.png` | 1920×1080 | Optional richer set with taglines; 2 minimum, 8 maximum |

Play accepts PNG or JPEG for screenshots and the banner. Each file must be under
8 MB. The generated files are tuned to stay well below that.

`tv-banner-320x180-preview.png` is only a preview of the in-app launcher tile
(`res/drawable/tv_banner.xml`). Play's listing form asks for **1280×720**, so
upload `tv-banner-1280x720.png`, not the preview.

## Screenshot order and message

| File | Message | Real screen shown |
|---|---|---|
| `01-home.png` | Send files to your TV | Home, receiving on, received files |
| `02-receive.png` | Your TV shows up automatically | Incoming transfer from a phone |
| `03-progress.png` | Watch every file arrive | Live transfer progress |
| `04-file-manager.png` | A file manager for the remote | Pictures folder with thumbnails |
| `05-complete.png` | Saved where you choose | Transfer complete + recent files |
| `06-customize.png` | Make it yours | Theme and accent settings |
| `07-language.png` | 44 languages, one remote | Light theme home |
| `08-private.png` | Files stay on your network | Onboarding "How it works" |

The first two are the ones shown in search results, so keep them in this order.

### Alt text (paste into Play Console)

| File | Alt text (≤140 characters) |
|---|---|
| `01-home.png` | LocalSend Plus home screen with Send Files, receiving status and recently received files on Android TV. |
| `02-receive.png` | Incoming transfer from a Pixel phone shown on the Android TV app with Accept and Reject buttons. |
| `03-progress.png` | Live transfer progress showing 1.9 MB of 7.7 MB, 399 KB per second and time remaining. |
| `04-file-manager.png` | File manager browsing the Pictures folder with thumbnails, breadcrumbs and search. |
| `05-complete.png` | Transfer complete dialog with an option to view the received files. |
| `06-customize.png` | Appearance settings with system, dark and light themes plus eight accent colours. |
| `07-language.png` | Light theme home screen showing LocalSend Plus on Android TV. |
| `08-private.png` | Onboarding page explaining that the TV appears automatically on the same Wi-Fi. |

## Source captures

`raw/` holds untouched 1920×1080 `adb exec-out screencap` captures. They are kept
so the marketing composition can be redone without re-recording the app. When the
UI changes:

1. Boot a 1080p Android TV emulator (or use a 1920×1080 TV capture).
2. Capture the screens listed above with `adb exec-out screencap -p > raw/01-home-dark.png`.
3. Run `python3 store/assets/generate_assets.py`.

The feature graphic composites the real 512×512 app icon from
`brand/app-icon-512.png` as a rounded, shadowed tile — it does not redraw the
mark. The TV banner and screenshot lockups use the same ring + plus geometry and
colours as `app/src/main/res/drawable/ic_launcher_foreground.xml`.

## Design rules applied

- Canvas 1920×1080 with the app screenshot occupying >55 % of the width.
- Left column: eyebrow, 2-line headline, short body — readable on a TV at 10 ft.
- Captions are factual; no ratings, badges, prices or "download" buttons.
- Safe margins: 96 px right, 108 px left; nothing important at the edge.
- Brand palette: `#18E6C5` teal on `#0C1215` / `#06080A`.
- Text uses Avenir Next where available, with Helvetica Neue / DejaVu fallbacks.

## Requirements

- Python 3.9+
- Pillow: `python3 -m pip install --user pillow`

Fonts are read from the system; on Linux the script falls back to DejaVu Sans.
