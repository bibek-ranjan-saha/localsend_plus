# Store graphics

All Play Store artwork for LocalSend Plus, generated from real app captures.

## Upload these

| Play Console slot | File | Required size | Notes |
|---|---|---|---|
| App icon | `brand/app-icon-512.png` | 512×512 | 32-bit PNG, opaque, no rounded corners baked in |
| Feature graphic | `feature-graphic-1024x500.png` | 1024×500 | No alpha, key content ≥ 50 px from the edges |
| TV banner | `tv-banner-1280x720.png` | 1280×720 | Required for the Android TV form factor |
| TV screenshots (minimum 5, clean UI) | `play-console/01-home.png` … `05-media-player.png` | 1920×1080 | **Start here** — no captions/borders, safest for validation |
| TV screenshots (marketing set) | `screenshots/01-home.png` … `08-adaptive.png` | 1920×1080 | Optional richer set with taglines; 2 minimum, 8 maximum |

Play accepts PNG or JPEG for screenshots and the banner. Each file must be under
8 MB. The generated files are tuned to stay well below that.

`tv-banner-320x180-preview.png` is only a preview of the in-app launcher tile
(`res/drawable/tv_banner.xml`). Play's listing form asks for **1280×720**, so
upload `tv-banner-1280x720.png`, not the preview.

## Screenshot order and message

| File | Message | Real screen shown |
|---|---|---|
| `01-home.png` | Send files across devices | Home, receiving on, received files |
| `02-receive.png` | Checks space before you accept | Safe incoming transfer & toggles |
| `03-progress.png` | Watch every file arrive live | Circular dial, speed & ETA |
| `04-file-manager.png` | Organize files & recover deletes | Storage donut chart, categories & Recycle Bin |
| `05-media-player.png` | Video, audio & photos built in | -10s/+10s seek, Vol boost & thumbnail spinner |
| `06-sftp.png` | Stream & transfer over SFTP | SFTP browser & direct 4K streaming |
| `07-customize.png` | Teal theme, morphing ring & more | 8 accents, Simple UI & Morph Ring toggle |
| `08-adaptive.png` | Adapts cleanly to every screen | Compact mobile & tablet responsive UI + space guard |

The first two are the ones shown in search results, so keep them in this order.

### Alt text (paste into Play Console)

| File | Alt text (≤140 characters) |
|---|---|
| `01-home.png` | LocalSend Plus Teal theme home screen with Send Files, receiving status and recent received files. |
| `02-receive.png` | Incoming transfer prompt on Android TV with storage space check, auto-accept and Accept or Reject controls. |
| `03-progress.png` | Live transfer progress card with minimalist circular dial, speed and expected remaining time. |
| `04-file-manager.png` | File manager dashboard with device storage ring chart, category filters, recent previews and Recycle Bin. |
| `05-media-player.png` | Built-in video player with seek bar, thumbnail loading spinner, -10s and +10s seek, Volume Boost and Delete. |
| `06-sftp.png` | Encrypted SFTP server browser streaming remote videos, audio and photos directly over LAN. |
| `07-customize.png` | Settings screen featuring Teal accent colour, Simple UI, optional Morphing focus ring and independent toggles. |
| `08-adaptive.png` | Responsive phone and tablet layouts with compact icon navigation and incoming low-storage space warning. |

## Source captures

`raw/` holds untouched 1920×1080 `adb exec-out screencap` captures. They are kept
so the marketing composition can be redone without re-recording the app. When the
UI changes:

1. Boot a 1080p Android TV emulator (or use a 1920×1080 TV capture).
2. Capture the screens listed above with `adb exec-out screencap -p > raw/01-home-dark.png`.
3. Run `python3 store/assets/build_play_screenshots.py` (renders v1.3.0 screenshots via headless Google Chrome) or `python3 store/assets/generate_assets.py` (for icons and banners).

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
