# Play Store listing — LocalSend Plus

Everything you paste into **Play Console → Grow → Store presence → Main store listing** (and the other listing fields).

> This is the English (default) listing. Translations for all 43 app languages
> are in `listings/` — see `listings/README.md`. Those translations were generated
> for the 1.0 listing; refresh them when convenient (the English copy below is the
> source of truth).

---

## App name (max 30 characters)

```
LocalSend Plus
```

*(14 characters. `LocalSend` is the search term people actually type; keep it.)*

## Short description (max 80 characters)

```
Send files to your Android TV with LocalSend — offline, private, no account.
```

*(76 characters. Keep "LocalSend", "Android TV" and "offline" — the three terms
that match how people search for this app.)*

Alternative (76 characters):

```
LocalSend file transfer for Android TV. No internet, no cloud, no ads.
```

## Full description (max 4,000 characters)

```
LocalSend Plus is a free, open-source file sharing app for Android TV. It sends and receives files between your TV and any LocalSend-compatible device on the same Wi-Fi — no internet needed for transfers, no account, and no ads.

Built for the big screen: every screen is designed for a TV remote, with clear focus, smooth navigation and text you can read from the couch. Use the original LocalSend app on your phone or computer to transfer files with your TV.

WHY LOCALSEND PLUS
• Completely free — no ads, no subscriptions, no in-app purchases
• Private by design — LocalSend transfers travel directly between devices on your network; nothing is uploaded to a cloud service
• Works offline — LocalSend transfers need no internet connection (SFTP needs access to your own server)
• Open source — inspect the code, or build it yourself

SEND FILES TO YOUR TV IN SECONDS
1. Open the app on both devices — your TV and any LocalSend-compatible device on the same Wi-Fi.
2. Pick a nearby device and choose the files you want to send from the built-in file manager.
3. The other person accepts, and the transfer runs with live progress for every file.

RECEIVE ON YOUR TV
• Turn receiving on from the Home screen or by asking your TV assistant on supported devices
• Accept or decline incoming transfers from a notification
• Received files are saved to the folder you choose
• Optional auto-accept, start-on-boot, and per-event notification toggles

A FILE MANAGER BUILT IN
• Browse internal storage, SD cards and USB drives with breadcrumbs and thumbnails
• Search, favourite folders, and multi-select files and folders to send in one go
• Inbox for received files, plus a recycle bin for accidental deletes
• Open photos, play videos and music, or send files on to another device
• SFTP browser: connect to a NAS, server or seedbox, then download, upload and stream files without leaving the TV

MAKE IT YOURS
• 44 languages, including English, Spanish, French, German, Portuguese, Hindi, Arabic, Japanese and Chinese
• Light and dark theme
• 8 accent colours
• Custom device name
• Simple UI mode — fewer animations and effects, for older or low-power TVs

PRIVACY FIRST
No account. No sign-in. No cloud file storage. Files you send with LocalSend stay on your local network and are never uploaded to a cloud service. The optional SFTP browser connects only to the server you enter, using credentials stored encrypted on the TV. Firebase Analytics, Crashlytics and Performance Monitoring collect limited app-use and technical diagnostic data to keep the app reliable; the privacy policy explains exactly what is collected and how to contact us. No advertising SDKs are included.

COMPATIBILITY
LocalSend Plus implements the open LocalSend v2 protocol on port 53317, so it works alongside the official LocalSend apps for Windows, macOS, Linux, iOS and Android. Plain HTTP only — the protocol's optional HTTPS mode is not implemented, and LocalSend v1 clients are not supported.

LocalSend Plus is an independent, open-source client. It is not affiliated with or endorsed by the LocalSend project.

REQUIREMENTS
• Android TV or Google TV with Android 7.0 (API 24) or newer
• Both devices on the same Wi-Fi or Ethernet network

Free and open source. Install it, connect to the same Wi-Fi, and send.
```

*(≈3,150 characters — under the 4,000 limit. The first 160 characters are the
part Play shows before "Read more", so they contain the app name, platform and
the main benefit.)*

## What's new (max 500 characters)

```
NEW IN 1.1
• SFTP browser — connect to a NAS or server and download, upload or stream files
• Built-in video and music player
• Recycle bin with restore, plus file search and favourites
• Faster device discovery and steadier transfers
• More translations and polish across the TV interface

Free, open source, no ads. Send and receive on your Wi-Fi — no account needed.
```

*(≈360 characters.)*

## Categorisation and contact details

| Field | Value |
|---|---|
| App category | **Tools** |
| Tags (pick from Play's list) | **File sharing**, **Utilities**, **Offline** (choose the closest available) |
| Contact email | **[[CONTACT_EMAIL]]** |
| Website | Your hosted landing page (`store/index.html`) or GitHub repository |
| Privacy policy URL | Host `privacy-policy.html` (see `README.md`) and paste the public URL |

## Store presence extras

| Asset | Size / format | File | Notes |
|---|---|---|---|
| App icon | 512×512 PNG, 32-bit, opaque | `assets/brand/app-icon-512.png` | Required |
| Feature graphic | 1024×500 PNG/JPEG, no alpha | `assets/feature-graphic-1024x500.png` | Required for the store listing |
| TV banner | 1280×720 PNG/JPEG, no alpha | `assets/tv-banner-1280x720.png` | Required for the Android TV form factor |
| TV screenshots (minimum 4) | 1920×1080 PNG/JPEG | `assets/play-console/01-home.png` … `04-file-manager.png` | Pure UI; upload these first |
| TV screenshots (branded) | 1920×1080 PNG/JPEG, 8 max | `assets/screenshots/01-home.png` … `08-private.png` | Optional taglines |
| Promo video | YouTube URL | optional | A 30–60 s silent demo works well |

All graphics are generated by `assets/generate_assets.py` from real app captures in
`assets/screenshots/raw/`. See `assets/README.md` for the full upload order and
Play's image rules.

## ASO keyword map (use naturally, never stuff)

| Intent | Terms people search | Where they appear |
|---|---|---|
| Product | `LocalSend`, `LocalSend for Android TV`, `LocalSend Plus` | Name, short description, first paragraph |
| Task | `send files to TV`, `file transfer to TV`, `share files over Wi-Fi` | Short description, "Send files to your TV" section |
| Platform | `Android TV`, `Google TV`, `TV file manager` | Name/short/full description |
| Feature | `offline file transfer`, `local network file sharing`, `SFTP client`, `video player` | Full description feature blocks |
| Trust | `no ads`, `open source`, `no account`, `private` | Short description and "Privacy first" block |

Do not add competitor app names, "best", "#1", or repeated keyword lists — Play
can reject misleading metadata, and repetition hurts conversion.

## Localised listings (optional)

The app ships in 44 languages, but the Play listing can stay English-only.
Translations can be added later, one language at a time. If you want them now,
paste the matching files from `listings/` and refresh the copy for 1.1 (SFTP,
media player, recycle bin, search and favourites).
