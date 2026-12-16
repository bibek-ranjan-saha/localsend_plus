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
| Phone screenshots (minimum 5, clean UI) | `play-console-mobile/01-home.png` … `05-media-player.png` | 1080×1920 | Pure portrait phone UI without marketing borders/captions |
| Phone screenshots (marketing set) | `screenshots-mobile/01-home.png` … `08-send-picker.png` | 1080×1920 | Portrait phone showcase set; 2 minimum, 8 maximum |

Play accepts PNG or JPEG for screenshots and the banner. Each file must be under
8 MB. The generated files are tuned to stay well below that.

`tv-banner-320x180-preview.png` is only a preview of the in-app launcher tile
(`res/drawable/tv_banner.xml`). Play's listing form asks for **1280×720**, so
upload `tv-banner-1280x720.png`, not the preview.

## Screenshot order and message

| File | Message | Real screen shown |
|---|---|---|
| `01-home.png` | Send files across devices | Works seamlessly with LocalSend on home Wi-Fi |
| `02-receive.png` | Checks space before you accept | Storage warning & auto-accept options |
| `03-progress.png` | Watch every file arrive live | Live transfer progress, speed & ETA |
| `04-file-manager.png` | Organize files & recover deletes | Storage overview, categories & Recycle Bin |
| `05-media-player.png` | Video, audio & photos built in | -10s/+10s skip, Vol boost & seek preview |
| `06-sftp.png` | Watch videos from home servers | SFTP server browser & direct playback |
| `07-customize.png` | Teal theme, simple controls | 8 accents, 44 languages & Simple UI |
| `08-adaptive.png` | Adapts cleanly to every screen | Phone, tablet & TV UI compatible with LocalSend |

The first two are the ones shown in search results, so keep them in this order.

### Alt text (paste into Play Console)

| File | Alt text (≤140 characters) |
|---|---|
| `01-home.png` | LocalSend Plus home screen compatible with classic LocalSend on phones, tablets, PCs and TVs. |
| `02-receive.png` | Incoming transfer prompt with automatic storage space warning and Accept or Reject buttons. |
| `03-progress.png` | Live transfer progress showing live speed, percentage and expected time remaining. |
| `04-file-manager.png` | File manager dashboard with storage overview, category filters, recent previews and Recycle Bin. |
| `05-media-player.png` | Built-in video player with seek preview, -10s and +10s skip, Volume Boost and Delete controls. |
| `06-sftp.png` | Home server browser playing movies, music and photos directly over your Wi-Fi network. |
| `07-customize.png` | Settings screen with Teal accent colour, Simple UI, smooth focus highlight and transfer options. |
| `08-adaptive.png` | Responsive phone and tablet layouts with icon navigation and low-storage warning. |

## Source captures

`raw/` holds untouched 1920×1080 `adb exec-out screencap` captures. They are kept
so the marketing composition can be redone without re-recording the app. When the
UI changes:

1. Boot a 1080p Android TV emulator (or use a 1920×1080 TV capture).
2. Capture the screens listed above with `adb exec-out screencap -p > raw/01-home-dark.png`.
3. Run `python3 store/assets/build_play_screenshots.py` (TV) and `python3 store/assets/build_mobile_screenshots.py` (Phone) via headless Google Chrome, or `python3 store/assets/generate_assets.py` (icons and banners).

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
