<p align="center">
  <img src="app/src/main/ic_launcher-playstore.png" width="128" alt="LocalSend Plus icon">
</p>

# LocalSend Plus — Wi-Fi File Transfer for Android TV, Google TV & Android

**Free, open-source file sharing for Android TV, phones and tablets.** LocalSend Plus sends and receives files between your devices on the same Wi-Fi — LocalSend transfers need no internet connection, no accounts, no ads. It also includes an optional SFTP browser for your own NAS or server, a built-in media player and a recycle bin. Firebase Analytics and diagnostics collect limited usage and technical data as described in the privacy policy.

It speaks the [LocalSend v2](https://localsend.org) protocol, so it works alongside the official LocalSend apps on Windows, macOS, Linux, iOS and Android. Files travel directly between devices on your local network and are never uploaded anywhere.

LocalSend Plus is an independent client and is **not affiliated with or endorsed by the LocalSend project**.

---

[Download releases](https://github.com/bibek-ranjan-saha/localsend_plus/releases) · [Report a bug or request a feature](https://github.com/bibek-ranjan-saha/localsend_plus/issues) · [Developer: Bibek Ranjan Saha](https://github.com/bibek-ranjan-saha)

## Why LocalSend Plus?

Transfer videos from a phone to Android TV, send files from a computer to Google TV, or browse a NAS using a TV remote. LocalSend Plus combines local Wi-Fi file sharing, a file manager and a media player in one Android app. It is an independent LocalSend v2 client; use a trusted local network because LocalSend transfers currently use HTTP, not encrypted HTTPS.

## Quick start

1. Install LocalSend Plus on your TV and a LocalSend-compatible app on the other device (phone, laptop, …).
2. Put both on the same Wi-Fi or Ethernet network. On the TV, turn receiving on — the Home screen switch, the Quick Settings tile (phones/tablets), or the TV assistant on Android 16+.
3. From the other device, pick the TV in its device list and send. Or on the TV, open **Send**, pick a nearby device, choose files from the built-in file manager and send.

## Features

**Built for the TV remote — touch also works in the mobile build**

- D-pad-first interface with clear focus, short navigation and type you can read from the couch
- Dedicated `tv` build: `leanback` required, TV launcher entry only, landscape, and phone-only code excluded
- Remote-driven media playback: OK play/pause, left/right seek 10 s, media transport keys, screen stays awake
- Touch works in the `mobile` build: tap, long lists scroll with a swipe, and media players support tap, double-tap and drag-to-seek
- First-run onboarding, including a setup page for language, theme and accent before you start
- Home screen with nearby devices, active transfers and recently received files
- **Simple UI mode** — strips decorative animation and effects for older or low-power TVs
- Overscan-safe margins and focus rings designed for 10-foot viewing
- Dedicated 16:9 TV banner, so the launcher card shows the icon full-size, unclipped

**Sending and receiving**

- Automatic device discovery (UDP multicast with a subnet-scan fallback for networks that block multicast)
- Send to a device in a few presses, with per-file progress, speed and ETA; multi-select files and folders
- Receive mode toggle: keep listening while you watch TV; accept or decline from the on-screen dialog or straight from the notification
- Optional auto-accept (with a warning), start-on-boot, and per-event notification toggles
- Quick Settings tiles on phones/tablets: toggle receiving, or jump straight into the send flow
- Voice control through the on-device assistant on Android 16+ (AppFunctions)

**Built-in file manager**

- Browse your storage with breadcrumbs, thumbnails, search, favourites and multi-select
- Open received files, share them on, or send them to another device
- Play videos and music, and restore accidental deletes from the recycle bin
- Optional SFTP browser for a NAS or server: download, upload and stream without leaving the TV
- Incoming files and SFTP downloads save directly to Downloads → LocalSend on Android 11 and later. On older Android versions, shared Downloads requires storage permission.

**Make it yours**

- 44 languages (English plus 43 translations)
- Light / dark / system theme and 8 accent colours
- Custom device name

## Browse Android storage in macOS Finder

On Android, open **Settings → Device → Mac Finder Wireless Access** and enable
the share. Grant **All Files Access** to browse Android shared storage. The
LocalSend folder is available with limited access. Android protects app-private
data, including restricted folders under `Android/data` and `Android/obb`.

Connect the phone and Mac to the same network. In Finder, press **⌘K** and
enter the HTTPS address from the Android settings. Choose **Registered User**
and enter the username and password shown on the phone. If macOS reports that
the certificate is untrusted, use **Share server certificate** on the phone,
import that public certificate into Keychain Access on the Mac, and trust it
for SSL. The address can change when the phone joins a different network, so
restart the share and use the displayed address and certificate again. The
password changes each time the share starts.

Finder can browse, open, and copy files from the phone. Use the existing
LocalSend **Send Files** flow to send files to the phone.

## Requirements

- **Android TV / Google TV (use the `tv` build)**, or **phones and tablets (use the `mobile` build)**, with Android 7.0 (API 24) or newer
- Both devices on the same local network (Wi-Fi or Ethernet). No internet connection is required

## Building from source

### Prerequisites

- **JDK 17 or newer** (Android Studio's bundled JDK works)
- **Android SDK** with Platform 37 (compileSdk) and matching build tools; either install via Android Studio or the `cmdline-tools`
- `local.properties` in the project root pointing at your SDK:
  `sdk.dir=C\:\\Users\\you\\AppData\\Local\\Android\\Sdk`
  (Android Studio creates this file automatically when you open the project)

### Build variants

The app has two product flavors under the `formFactor` dimension, so one
codebase produces both store artifacts:

| Flavor | What it is | Manifest |
|---|---|---|
| `tv` | **Android TV only** — the artifact for Play's **Android TV** track. Requires `android.software.leanback`, declares only `LEANBACK_LAUNCHER`, sets landscape orientation, and does **not** compile touch gestures, Quick Settings tiles or Mac Finder storage. | `src/tv/AndroidManifest.xml` |
| `mobile` | **Universal** phone / tablet / TV build for Play's mobile tracks. Keeps `android.software.leanback` optional and includes every feature. | `src/mobile/AndroidManifest.xml` |

The `tv` flavor keeps the same package and shared Compose UI, with these
TV-specific adjustments:

- `android.software.leanback required="true"` and `LEANBACK_LAUNCHER` only —
  this is the artifact Play's Android TV track accepts
- Landscape orientation and the 16:9 `tv_banner` for the TV launcher card
- Touch gestures, Quick Settings tiles and Mac Finder Storage are not compiled
  into the TV APK (`src/tv/java` provides no-op stubs; `src/mobile/java` holds
  the real implementations)
- `BuildConfig.IS_TV = true` hides phone/tablet-only settings rows and the
  Quick Settings onboarding page at compile time, so R8 removes those paths
- TV `versionCode` is `defaultConfig.versionCode + 1000` and versionName gets a
  `-tv` suffix, keeping Play's per-track version codes unique

Build commands from the project root:

```powershell
# Android TV-only artifact (use this for the Play TV track / TV installs)
.\gradlew.bat :app:assembleTvDebug      # debug APK
.\gradlew.bat :app:bundleTvRelease      # release App Bundle

# Universal phone/tablet/TV artifact (use this for Play mobile tracks)
.\gradlew.bat :app:assembleMobileDebug  # debug APK
.\gradlew.bat :app:bundleMobileRelease  # release App Bundle
```

On macOS/Linux use `./gradlew` instead. `:app:assembleDebug` and
`:app:assembleRelease` still work and assemble both flavors. The first build
may take a while and can download the Java 11 toolchain automatically.

Outputs:

- `app/build/outputs/apk/tv/debug/app-tv-debug.apk`
- `app/build/outputs/apk/mobile/debug/app-mobile-debug.apk`
- `app/build/outputs/bundle/tvRelease/app-tv-release.aab`
- `app/build/outputs/bundle/mobileRelease/app-mobile-release.aab`

The TV flavor uses `versionCode = 1000 + defaultConfig.versionCode`
(currently `1012`, versionName `2.1.0-tv`) because Play requires a unique
versionCode per uploaded artifact. Release builds are **unsigned** in source
until `keystore.properties` is filled in; sign them with your own keystore
before distributing (Android Studio → *Build → Generate Signed App Bundle / APK*,
or `apksigner`).

### Release symbols and Play Console deobfuscation

Release builds are minified with R8, so two symbol files are needed:

1. **R8 mapping** — stage it after building, then upload it to Play Console
   (*Release → App bundle explorer → Downloads → Deobfuscation file*). Each
   flavor stages its own copy automatically when its bundle task runs:

   ```bash
   ./gradlew :app:bundleTvRelease :app:copyTvReleaseMapping
   # -> app/build/outputs/play/tvRelease/mapping.txt

   ./gradlew :app:bundleMobileRelease :app:copyMobileReleaseMapping
   # -> app/build/outputs/play/mobileRelease/mapping.txt
   ```

2. **Native debug symbols** — `debugSymbolLevel = "FULL"` is set in
   `app/build.gradle.kts`, so native symbols are packaged inside the App Bundle
   automatically. Play Console picks them up from the AAB; no manual upload is
   needed.

The mapping file and native symbols are also uploaded to Firebase Crashlytics
automatically (`firebaseCrashlytics { ... }` in `app/build.gradle.kts`), which
keeps crash reports readable there.

### Install on a TV or emulator

Use the **TV** flavor for TV devices and TV emulators:

```powershell
adb install -r app\build\outputs\apk\tv\debug\app-tv-debug.apk
adb shell am start -n com.crazylabs.localsendplus/.MainActivity
```

The universal `mobile` flavor also runs on TV, but the `tv` flavor is the one
that requires leanback and is accepted by Play's Android TV track. After
(re)installing, the stock TV launcher can keep showing a stale card;
`adb shell am force-stop com.google.android.tvlauncher` makes it reload the
banner immediately.

### Key build facts

| | |
|---|---|
| Application ID | `com.crazylabs.localsendplus` (same on both flavors) |
| Version | 2.1.0 (versionCode 12 mobile / 1012 TV) |
| Product flavors | `mobile`, `tv` (dimension `formFactor`) |
| minSdk / targetSdk / compileSdk | 24 / 37 / 37 |
| Gradle / AGP / Kotlin | 9.9.4 / 9.4.1 / 2.2.10 |
| UI toolkit | Jetpack Compose + `androidx.tv` material |

## Project layout

```
app/                        the Android app — the only module in the main build
  src/main/java/com/crazylabs/localsendplus/
    MainActivity.kt           single activity + hand-rolled Compose back stack
    core/                     LocalSendCore (service locator) + LocalSendActions (shared actions)
    data/network/             HTTP receive server, OkHttp send client, UDP discovery
    data/transfer/            SendManager / ReceiveManager (transfer state machines)
    data/model/               LocalSend v2 JSON models (Moshi)
    service/                  foreground service + boot receiver
    notification/             channels, notifications, Accept/Reject/Cancel actions
    appfunctions/             on-device assistant integration (API 36+)
    ui/                       Compose screens: home, send, files, settings, onboarding, components, theme
    util/                     network monitoring
  src/main/res/               drawables, adaptive launcher icon, TV banner, locale resources (English + 43 translations)
  src/mobile/java/            mobile-only code: touch gestures, Quick Settings tiles, Finder WebDAV server
  src/mobile/AndroidManifest.xml   LAUNCHER entry + Quick Settings tile services + optional leanback
  src/tv/java/                TV-only stubs: no-op touch gestures and no-op Finder Storage controller
  src/tv/AndroidManifest.xml  LEANBACK_LAUNCHER only, leanback required=true, landscape orientation
gradle/                     version catalog (libs.versions.toml) + wrapper
store/                      Play Store listing, legal pages and listing translations (not compiled into the app)
```

## Architecture

- **Single activity, no frameworks by weight.** The back stack is a small saved list in `MainActivity.kt` (no Navigation component), collaborators are created lazily in `core/LocalSendCore.kt` (no DI), and preferences are plain `SharedPreferences` (no DataStore, no Room). This keeps cold start and memory flat on old TV hardware.
- **Receive side** is a hand-rolled HTTP/1.1 server (`data/network/LocalSendHttpServer.kt`) with a fixed 4-thread pool and 64 KB transfer buffers. **Send side** is an OkHttp client (`data/network/LocalSendClient.kt`). Both stream files from/to disk — a multi-GB video never has to sit in RAM.
- **`service/LocalSendService`** is a foreground service (`connectedDevice` type) that hosts the server and discovery, returns `START_STICKY`, and can optionally restart after a reboot via `service/BootReceiver.kt`.
- **One behaviour, four entry points.** The same functions in `core/LocalSendActions.kt` back the on-screen UI, the Quick Settings tiles (mobile flavor only), the notification actions and the assistant integration, so they cannot drift apart.
- **Device flavors.** `BuildConfig.IS_TV` is a compile-time constant that is `false` in `mobile` and `true` in `tv`; `isTelevisionContext()` combines it with the runtime UI-mode check. TV-only source sets (`src/tv`) replace mobile-only implementations with no-op stubs so the TV artifact carries no touch-gesture, tile, or Finder-storage code.
- **Appearance** lives in `ui/theme/ThemeController.kt`: theme mode, accent, language and Simple UI are one `StateFlow`, applied instantly. Language uses the platform per-app locale store, so notifications and tiles follow it too.

### LocalSend v2 protocol support

- Listens on **port 53317** and implements the receive API under `/api/localsend/v2/`: `GET /info`, `POST /register`, `POST /prepare-upload`, `POST /upload`, `POST /cancel`.
- **Discovery:** announces itself to UDP multicast **224.0.0.167:53317** every 5 s; peers expire 15 s after their last announcement. When multicast is blocked (AP isolation, some routers), it falls back to scanning the subnet for `/info`.
- **Plain HTTP only** — the protocol's HTTPS mode is not implemented.
- Received files are verified against the sender's SHA-256 checksum when one is provided.
- LocalSend **v1 (pre-2.0) clients are not supported**.

## Localisation

The app ships in **44 languages** — English plus 43 translations: `ar, be, bn, ca, cs, da, de, el, es, et, fa, fi, fr, gl, he, hi, hr, hu, id, it, ja, ko, lt, lv, mk, ms, nb, nl, pl, pt, pt-BR, ro, ru, sk, sl, sr, sv, th, tr, uk, vi, zh-CN, zh-TW`.

When adding or changing a language, keep these four places in sync:

1. `app/src/main/res/values-<code>/strings.xml`
2. `localeFilters` in `app/build.gradle.kts`
3. `app/src/main/res/xml/locales_config.xml` (the system *App language* screen on Android 13+)
4. `ui/settings/Languages.kt` (in-app language picker)

Count-based strings are Android **plurals** with the correct categories per language (for example Russian "1 файл" / "3 файла" / "5 файлов"), so nothing reads like "1 file(s)".

The Play Store listing is translated for every language too — see `store/listings/` (generated by `store/listings/build/build.py`, needs Python 3).

## Privacy and permissions

The app requires no account and uses no ads. Firebase Analytics, Crashlytics, and Performance Monitoring collect limited app-use and technical diagnostic data. Transfers stay on your local network. Review `store/play-console-answers.md` and update Play Console's Data safety disclosure accordingly.

| Permission | Why it is needed |
|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` | find nearby devices and transfer files over the local network |
| `CHANGE_WIFI_MULTICAST_STATE` | receive UDP multicast announcements on Wi-Fi — without a multicast lock, discovery silently stops when the screen sleeps |
| `READ_EXTERNAL_STORAGE` (≤ API 32), `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` / `READ_MEDIA_AUDIO` (33+) | choose the files you want to send |
| `WRITE_EXTERNAL_STORAGE` (≤ API 28), `MANAGE_EXTERNAL_STORAGE` | browse storage freely and save incoming files to the folder you pick ("All files access", since the app is a file manager) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` | keep receiving while the app is in the background (a persistent notification is shown while receiving) |
| `RECEIVE_BOOT_COMPLETED` | the optional "start on boot" setting |
| `POST_NOTIFICATIONS` | transfer notifications with Accept / Reject / Cancel actions |
| `EXECUTE_APP_FUNCTIONS` | on-device assistant control (Android 16+) |

## Store and legal assets

Everything needed to publish the app lives in `store/` and is **not compiled into the app**:

| Item | Purpose |
|---|---|
| `store/PUBLISHING-GUIDE.md` | full launch runbook: Play account, upload key, Firebase setup, Supabase, declarations, testing, production |
| `store/README.md` | quick reference: placeholders, hosting, Play Console and assets |
| `store/assets/` | 512×512 icon, 1024×500 feature graphic, 1280×720 TV banner, eight 1920×1080 TV screenshots (generated) |
| `store/build-legal.py` | renders the privacy policy and terms HTML from Markdown |
| `store/play-listing.md` | English listing copy — name, short/full description, What's new, categorisation |
| `store/listings/` | the listing translated into all 43 languages, ready per Play language code |
| `store/play-console-answers.md` | copy-paste answers for every Play Console questionnaire (data safety, content rating, …) |
| `store/privacy-policy.md` / `.html` | privacy policy source and a styled page to host |
| `store/terms-and-conditions.md` / `.html` | terms & conditions |
| `store/replace-placeholders.py` | fills the remaining contact email / jurisdiction in the published pages |

## Development notes

### Troubleshooting the build

A few Gradle/AGP 9 rough edges show up as corrupted build state after interrupted builds. From the project root:

```powershell
.\gradlew.bat --stop        # release locked daemons first, then rerun the build
```

If a build fails with stale-state errors, deleting the offending intermediate directory usually fixes it:

| Symptom | Delete & retry |
|---|---|
| `packageDebug` throws `NoSuchFileException` | `app\build\intermediates\linked_resources_binary_format` |
| R.jar locked / stale R class | `app\build\intermediates\compile_and_runtime_r_class_jar` |
| KSP fails with a corrupted cache | `app\build\kspCaches` |

Use `Remove-Item -Recurse -Force <path>` in PowerShell. A full `.\gradlew.bat clean` also works but takes much longer.

### Emulator tips

- A 720p Android TV AVD (API 24+) is enough for day-to-day UI work. Build and
  install the TV flavor: `./gradlew :app:assembleTvDebug` then
  `adb install -r app/build/outputs/apk/tv/debug/app-tv-debug.apk`.
- There is no Quick Settings shade on TV — tiles are compiled only into the
  `mobile` flavor.
- The AppFunctions (assistant) integration only exists on Android 16+ (API 36+)
  devices and emulators.
- Use the `mobile` flavor on a phone/tablet emulator to test touch gestures and
  the phone-specific onboarding/settings screens.

## Limitations

- Plain HTTP on the LAN only — the protocol's HTTPS mode is not implemented, so peers configured to require HTTPS cannot connect.
- LocalSend v1 (pre-2.0) clients are not supported.
- No cloud file storage and no internet relay for LocalSend transfers — by design, not a bug. The optional SFTP browser is the only feature that talks to a remote server, and only to the one you enter.

## Maintainer and contributions

LocalSend Plus is maintained by [Bibek Ranjan Saha](https://github.com/bibek-ranjan-saha). If this app helps you, consider starring the repository or sharing it with someone who uses Android TV. Contributions, translations and reproducible bug reports are welcome.

## Credits

- The [LocalSend](https://localsend.org) project — for the open [LocalSend protocol](https://github.com/localsend/localsend) this app implements.
- Open-source libraries: AndroidX / Jetpack Compose, `androidx.tv` material, Kotlin & Kotlin Coroutines, Moshi, OkHttp (mostly Apache License 2.0), and JSch for SFTP (BSD-style licence). The full list is shown in the app under **Settings → About → Open source licences**.

## License

[MIT](LICENSE) © 2026 Bibek Ranjan Saha.

Third-party libraries remain under their own licenses (mostly Apache License 2.0). "LocalSend" refers to the protocol and project by the LocalSend developers; this app is an independent client.
