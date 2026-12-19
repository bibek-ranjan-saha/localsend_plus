# Publishing guide — LocalSend Plus

A complete, start-to-finish guide for taking this repository to production on
Google Play (Android TV), including the Firebase and signing setup that the code
already expects. Follow the parts in order; each one ends with a check you can
verify.

> **What is already done in this repo**
>
> - Play-ready listing copy: `store/play-listing.md`
> - All store graphics: `store/assets/` (regenerate with `store/assets/generate_assets.py`)
> - Privacy policy, terms, declarations: `store/privacy-policy.*`, `store/terms-and-conditions.*`, `store/play-console-answers.md`
> - Firebase project file: `app/google-services.json` (Firebase project `localsend-plus`)
> - TV manifest, banner, R8 mapping staging and Crashlytics symbol upload: configured
> - Version: `1.4.1`, versionCode `10` (mobile) / `1010` (tv), application ID `com.crazylabs.localsendplus`
>
> **What only you can do** (because it needs your account, money or identity):
> create the upload key, click through Firebase / Play Console, record the
> "All files access" review video, and pay the Play registration fee.

---

## 0. Accounts and one-time prerequisites

| Item | Why | Cost |
|---|---|---|
| Google Play Developer account | To publish | $25 one-time |
| Google account for Firebase | Analytics, Crashlytics, Performance | Free |
| JDK 17+ | Build | Free |
| Android Studio / SDK Platform 37 | Build | Free |
| A public support email | Play listing + privacy policy | Free |
| A public HTTPS page host | Privacy policy URL | Free (GitHub Pages) |

Create the Play account at <https://play.google.com/console/signup>. Choose
**Personal** or **Organisation** correctly — switching later is painful, and
organisation accounts need a D-U-N-S number.

> **New personal developer accounts:** Play requires a closed test with at least
> **12 testers for 14 continuous days** before you can apply for production
> access. Plan for this; it is not optional. Organisation accounts are exempt.

Checklist:

- [ ] Play Developer account approved
- [ ] Support email decided (used in the listing, policy and Terms)
- [ ] GitHub (or Cloudflare/Netlify) account for hosting the legal pages

---

## 1. Create the upload key and sign the release

Play uses two keys: **your upload key** (you keep it) and the **app signing key**
(Google keeps it, when you enrol in Play App Signing). Create the upload key
once and never lose it.

### 1.1 Generate the keystore

From the repository root (macOS/Linux):

```bash
keytool -genkeypair -v \
  -keystore upload-key.jks \
  -alias upload \
  -keyalg RSA -keysize 4096 -validity 10000
```

Windows PowerShell:

```powershell
keytool -genkeypair -v -keystore upload-key.jks -alias upload `
  -keyalg RSA -keysize 4096 -validity 10000
```

Use a strong password and store it in a password manager. Back up
`upload-key.jks` somewhere safe (encrypted cloud drive + offline copy). If it is
lost, you must ask Google to reset the upload key.

### 1.2 Point the build at it

Copy the example and fill in the real values:

```bash
cp keystore.properties.example keystore.properties
```

```properties
storeFile=upload-key.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=upload
keyPassword=YOUR_KEY_PASSWORD
```

`keystore.properties` and `*.jks` are ignored by git (verify with
`git status`). **Never commit them.**

### 1.3 Build the Play bundles

The build has two flavors under the `formFactor` dimension. Upload each to its
own track:

| Track | Flavor | Command |
|---|---|---|
| **Android TV** (leanback required) | `tv` | `./gradlew :app:bundleTvRelease` |
| **Mobile** (phones / tablets / universal) | `mobile` | `./gradlew :app:bundleMobileRelease` |

Outputs:

```
# TV track
app/build/outputs/bundle/tvRelease/app-tv-release.aab
app/build/outputs/play/tvRelease/mapping.txt

# Mobile tracks
app/build/outputs/bundle/mobileRelease/app-mobile-release.aab
app/build/outputs/play/mobileRelease/mapping.txt
```

Each `bundle<Flavor>Release` task automatically runs
`copy<Flavor>ReleaseMapping`, so the mapping file is always staged next to the
bundle. `bundleRelease` still exists and builds both flavors. Native debug
symbols are packaged inside every AAB (`debugSymbolLevel = "FULL"`).

On the **first** upload, Play Console asks you to enrol in **Play App Signing**.
Accept it: Google generates and stores the app signing key, while your
`upload-key.jks` becomes the upload key. That is the recommended setup and lets
you recover from a lost upload key (App integrity → Play App Signing → request
upload key reset).

### 1.4 Verify the signature

```bash
# If you also want an APK for device testing:
sh gradlew :app:assembleTvRelease
$ANDROID_HOME/build-tools/$(ls $ANDROID_HOME/build-tools | tail -1)/apksigner \
  verify --verbose --print-certs \
  app/build/outputs/apk/tv/release/app-tv-release.apk
```

Optional bundle sanity check with [bundletool](https://github.com/google/bundletool):

```bash
java -jar bundletool.jar build-apks \
  --bundle=app/build/outputs/bundle/tvRelease/app-tv-release.aab \
  --output=localsend-tv.apks --mode=universal
```

### 1.5 Keep the version moving

Every upload needs a new `versionCode`. In `app/build.gradle.kts` bump the
single shared value in `defaultConfig`:

```kotlin
versionCode = 10       // increment by 1 for every Play upload
versionName = "1.4.1"  // user-visible; keep it matching the "What's new"
```

The `tv` flavor derives its own versionCode at build time as
`versionCode + 1000` (e.g. `1010`) and appends `-tv` to the versionName, so the
TV artifact never collides with the mobile artifact in Play while both stay in
sync from one counter.

Checklist:

- [ ] `upload-key.jks` created and backed up
- [ ] `keystore.properties` filled in and untracked
- [ ] `app-tv-release.aab` built and signed (TV track)
- [ ] `app-mobile-release.aab` built and signed (mobile tracks)
- [ ] `mapping.txt` present for each flavor

---

## 2. Firebase setup (already partly done)

The app uses three Firebase products:

| Product | What it does in this app | Play data-safety category |
|---|---|---|
| Analytics | Screen/feature events, transfer outcomes, permission results | App interactions, Device or other IDs, approximate location |
| Crashlytics | Crash stack traces, device metadata | Crash logs, Device or other IDs |
| Performance Monitoring | App start, network traces, CPU/memory | App performance data, Device or other IDs, IP-derived country |

No Firebase database, auth, storage, messaging or remote config is used.

### 2.1 Confirm the project and app

1. Open <https://console.firebase.google.com> and select the **localsend-plus**
   project.
2. **Project settings (gear) → General → Your apps.** The Android app must be
   `com.crazylabs.localsendplus`. If it is missing, click **Add app → Android**
   and use:
   - Package name: `com.crazylabs.localsendplus`
   - App nickname: `LocalSend Plus (TV)`
   - Debug signing certificate SHA-1: optional for Analytics; add it anyway.
3. Download `google-services.json` and replace `app/google-services.json`.
   The file is not a secret, but it must match the package name or the build
   will fail with *"No matching client found for package name"*.

Get the SHA-1 fingerprints so both debug and release builds are recognised:

```bash
# Debug keystore (created by Android Studio / the Android plugin)
keytool -list -v -keystore ~/.android/debug.keystore \
  -alias androiddebugkey -storepass android -keypass android | grep -i sha1

# Upload key
keytool -list -v -keystore upload-key.jks -alias upload | grep -i sha1
```

PowerShell: replace `grep -i sha1` with `Select-String SHA1`.
Add both under **Project settings → Your apps → Add fingerprint**.

> `google-services.json` currently lives in the repo. It contains project IDs,
> not server secrets, so this is acceptable for an open-source app. Do not add
> service-account JSON files or API keys with write access.

### 2.2 Enable Analytics

1. In Firebase, open **Analytics → Dashboard**. If it has never been enabled,
   click **Enable Google Analytics** and create/link a GA4 property
   (e.g. `LocalSend Plus`).
2. Choose your reporting time zone and currency.
3. In **Analytics → Data settings → Data collection**, keep analytics collection
   on (the app depends on it) and decide on:
   - **Google signals**: off (no cross-device advertising data is needed)
   - **Ads personalisation**: off
   - **Data retention**: 14 months (or 2 months for minimum retention)
4. In **Analytics → Data streams → Android app**, copy the stream name; events
   appear under **Realtime** within a few minutes of a debug run.
5. To see debug events immediately, enable debug mode on the test device:

   ```bash
   adb shell setprop debug.firebase.analytics.app com.crazylabs.localsendplus
   # disable later:
   adb shell setprop debug.firebase.analytics.app .none.
   ```

   Then open the app and watch **Analytics → DebugView**.

The app's events are defined in `core/FirebaseEvents.kt` (for example
`screen_view`, `transfer_completed`, `permission_result`). No file names,
contents, peer names or IP addresses are attached to them.

### 2.3 Enable Crashlytics

Crashlytics is already wired in Gradle (`firebaseCrashlytics { … }`) and the
plugin uploads `mapping.txt` on release builds.

1. Firebase console → **Crashlytics** → **Enable Crashlytics** (first-time
   onboarding). No extra SDK is needed.
2. Build and install a **debug** build on a TV/emulator, open it once, then force
   a crash to confirm reporting:

   ```bash
   adb shell am crash com.crazylabs.localsendplus
   ```

3. Reopen the app; the crash should appear in the Crashlytics dashboard within
   a few minutes.
4. For release builds, keep `mappingFileUploadEnabled = true` and
   `nativeSymbolUploadEnabled = true` (already set). This gives readable stack
   traces in Firebase and in Play Console.
5. Optional: **Crashlytics → Alerts** → enable velocity alerts to your email.

> If the upload from Gradle fails in CI, add a service account with the
> *Firebase Crashlytics Admin* role and point `GOOGLE_APPLICATION_CREDENTIALS`
> at it. Local builds use your signed-in Google account via the plugin.

### 2.4 Enable Performance Monitoring

1. Firebase console → **Performance** → **Get started**.
2. No code changes are needed; the SDK is already included and starts
   automatically.
3. After some real usage, the dashboard shows app start traces and network
   request metrics. Use it to spot slow cold starts on low-end TV boxes.
4. Performance Monitoring collects the IP address to map events to countries;
   this must be reflected in the Data safety form (see §7.5).

### 2.5 What not to enable

Do **not** enable Firestore, Realtime Database, Storage, Authentication, Cloud
Messaging, Remote Config or App Distribution for this release. They add SDKs,
data disclosures and policy obligations that the app does not use. If a
Firebase feature is enabled by accident, leaving it unused does not add an SDK
to the app; keep the console tidy anyway.

### 2.6 Firebase CLI (optional, useful for CI)

The console is enough for a one-person release. The CLI is handy for
re-downloading `google-services.json` or automating checks:

```bash
npm install -g firebase-tools
firebase login
firebase projects:list

# Find the Android app ID (format 1:1234567890:android:abcdef)
firebase apps:list --project localsend-plus

# Re-download the config after adding a SHA-1 or changing the project
firebase apps:sdkconfig android --project localsend-plus <APP_ID>   > app/google-services.json

# Verify the file matches the package before building
grep -o '"package_name": "[^"]*"' app/google-services.json
```

For CI, authenticate with a service account instead of `firebase login`:

```bash
export GOOGLE_APPLICATION_CREDENTIALS=/secure/firebase-ci.json
```

Grant the service account only the roles it needs (Firebase Crashlytics Admin,
Firebase Performance Admin). Do not commit the JSON file.

### 2.7 Firebase checklist

- [ ] Android app `com.crazylabs.localsendplus` exists in project `localsend-plus`
- [ ] `app/google-services.json` matches the package
- [ ] Debug + upload SHA-1 added
- [ ] Analytics enabled, retention set, ads personalisation off
- [ ] Crashlytics enabled and a test crash received
- [ ] Performance enabled
- [ ] DebugView shows events from the TV build

---

## 3. Supabase — do you need it?

**No. There is nothing to set up, and you should not add it for this release.**

LocalSend Plus has no backend, no accounts and no cloud sync. Files travel
directly between devices over the LAN with the LocalSend protocol. Adding
Supabase would:

- contradict the "files never leave your network" promise,
- require new privacy-policy and Data safety disclosures,
- add a network dependency to an offline-first TV app,
- create account/data-deletion obligations under Play policy.

If you later add a **non-file** feature that genuinely needs a backend (for
example a public feedback form or a "what's new" JSON feed), Supabase is a fine
choice. Minimal setup for that case:

1. <https://supabase.com/dashboard> → **New project**.
2. Choose the region closest to your users (e.g. `ap-south-1` for India), set a
   database password and save it in a password manager.
3. **Project Settings → API** gives you:
   - `Project URL` — safe to ship in the app
   - `anon public` key — safe to ship **only with Row Level Security enabled**
   - `service_role` key — **never** ship it in an Android app
4. Create the table in the SQL editor, for example:

   ```sql
   create table public.feedback (
     id bigint generated always as identity primary key,
     created_at timestamptz default now(),
     app_version text not null,
     message text not null check (char_length(message) <= 2000)
   );
   alter table public.feedback enable row level security;

   -- anonymous users may insert, nobody may read
   create policy "anyone can send feedback"
     on public.feedback for insert
     to anon with check (true);
   ```

5. Add the SDK (`io.github.jan-tennert.supabase:postgrest-kt`) or call the REST
   endpoint with OkHttp.
6. Update `privacy-policy.*`, `play-console-answers.md` and the Play Data safety
   form **before** shipping: the data is now sent off-device.
7. Keep file transfers local. Do not add cloud upload as a "feature".

Checklist:

- [ ] Decided: no Supabase for v1.1 (recommended)
- [ ] If added later: RLS on, no `service_role` key in the app, policy + Data
      safety updated

---

## 4. Publish the privacy policy and terms

Play requires a **publicly reachable, non-editable web page** (not a PDF, no
login) that names the app, the developer and a contact method.

### 4.1 Fill in your details

Edit the values at the top of `store/replace-placeholders.py`:

```python
REPLACEMENTS = {
    "[[DEVELOPER_NAME]]": "Bibek Ranjan Saha",   # already applied
    "[[CONTACT_EMAIL]]": "support@example.com",   # replace with your real email
    "[[JURISDICTION]]": "India",                  # country for the Terms
}
```

Then run:

```bash
python3 store/replace-placeholders.py
```

This updates the policy, terms and listing files. Re-check that no token is left
in a published page:

```bash
grep -rn "\[\[" store/privacy-policy.* store/terms-and-conditions.* store/play-listing.md
```

### 4.2 Host with GitHub Pages (free)

1. Create a **public** repository, e.g. `localsend-plus-legal`.
2. Copy `store/index.html`, `store/privacy-policy.html`,
   `store/terms-and-conditions.html` and the `store/assets/` folder into it.
3. Commit and push.
4. Repository → **Settings → Pages** → Source: **Deploy from a branch** →
   Branch `main`, folder `/ (root)` → **Save**.
5. After a minute, check:
   - `https://<user>.github.io/localsend-plus-legal/`
   - `https://<user>.github.io/localsend-plus-legal/privacy-policy.html`
6. Open the privacy URL in a private window: it must load without login and
   show your name and support email.
7. Paste the URL into:
   - Play Console → **Store presence → Main store listing → Privacy policy**
   - Play Console → **Policy and programmes → App content → Privacy policy**

Alternative hosts: Cloudflare Pages, Netlify Drop, GitLab Pages, Firebase
Hosting, or your own domain. Add the privacy URL to the app's website/listing so
reviewers can find it from both places.

Firebase Hosting version (if you already use the Firebase CLI):

```bash
mkdir localsend-legal && cd localsend-legal
firebase init hosting        # public directory: "."; single-page app: No
cp ../store/index.html ../store/privacy-policy.html \
   ../store/terms-and-conditions.html ../store/robots.txt .
cp -r ../store/assets .
firebase deploy --only hosting --project localsend-plus
```

The deployed URL is `https://localsend-plus.web.app/privacy-policy.html` (or the
`firebaseapp.com` alias). Firebase Hosting's free Spark plan is sufficient.

### 4.3 Privacy policy must cover

- [ ] Developer name and contact email
- [ ] What Firebase Analytics/Crashlytics/Performance collect
- [ ] That transfer files stay on the local network and are not uploaded
- [ ] Every sensitive permission, including **All files access**
- [ ] Data retention and how to request deletion (support email)
- [ ] Children's privacy
- [ ] The plain-HTTP/LAN security caveat
- [ ] "Last updated" date

The provided policy covers these; the HTML and Markdown versions must stay in
sync when you edit.

---

## 5. Create the app in Play Console

1. <https://play.google.com/console> → **All apps → Create app**.
2. Fill in:
   - App name: `LocalSend Plus`
   - Default language: **English (United States)**
   - App or game: **App**
   - Free or paid: **Free**
   - Accept the developer programme policies and US export declarations.
3. Confirm the package name on the first release: `com.crazylabs.localsendplus`.
   **Play does not allow changing it after the first upload.**
4. **Dashboard → Set up your app** walks through every required task. Work
   through them in this order:
   1. App access
   2. Ads
   3. Content ratings
   4. Target audience and content
   5. Data safety
   6. Government apps / financial features / health / news
   7. Privacy policy
   8. App category and contact details
   9. Store listing assets

### 5.1 App access

Select **All functionality is available without special access**. In the
optional reviewer notes, explain the first-run flow:

```
No login or account is needed. On first launch the app asks for media/storage
permissions (optional; "Allow" enables the built-in file manager). Turn
"Receiving" on from the Home screen, then send a file from any LocalSend-
compatible app on the same network, or use the test sender in the repository.
There is no paywall, no code and no hidden content.
```

### 5.2 Ads and advertising ID

- Ads: **No, my app does not contain ads.**
- Advertising ID: **No** — no ads/attribution SDK is included, and Firebase
  Analytics is not configured to collect the advertising ID.

### 5.3 Content rating (IARC)

Complete the questionnaire honestly; expected outcome is **Everyone / PEGI 3 /
IARC 3+**.

| Section | Answer |
|---|---|
| Violence, sexuality, language, drugs, gambling | **No** to every question |
| User interaction / content exchange | **Yes** — devices on the same network can exchange files the user chooses to send. No chat, profiles or public feed. |
| Shares location | **No** |
| Digital purchases | **No** |
| Unrestricted web access / browser | **No** |

If the form has no "exchange content" option, answer **No** and add a note in
the review instructions.

### 5.4 Target audience

- Age groups: **13–15, 16–17, 18 and over**
- Designed for families/children: **No**
- Appeals to children: **No**

Do not select under-13 groups — that triggers Families policy requirements the
app does not meet (no designed-for-families content, file manager access).

### 5.5 Data safety (exact answers for the Firebase SDKs

Use the prompts below; Play's wizard wording changes from time to time, so match
on the data type, not the exact sentence.

| Step | Answer |
|---|---|
| Does your app collect or share required user data types? | **Yes** |
| Is all collected data encrypted in transit? | **Yes** (Firebase uses HTTPS) |
| Do you provide a way for users to request data deletion? | **Yes** — by email; there are no accounts. Uninstalling removes local data. |
| Data types collected | **Approximate location** (Performance Monitoring derives country from IP); **App interactions** (Analytics events); **Crash logs** (Crashlytics); **App info and performance → Diagnostics / other performance data** (Crashlytics, Performance); **Device or other IDs** (Firebase installation ID) |
| Data types shared | **None** — Google Firebase acts as a service provider/processor, not a third party receiving data for its own use |
| Purpose | **Analytics**, **App functionality** (diagnostics/reliability) |
| Optional or required | **Required** — analytics/diagnostics run automatically; the app works without an account |
| Ephemeral processing | **No** for crash/performance data; analytics events are retained per Firebase retention settings |
| Ads / personalisation | **No** advertising use, no ads personalisation, no sale of data |

Account deletion: **not applicable** — the app has no accounts or sign-in.

Privacy policy URL: the hosted `privacy-policy.html`.

> If Play's wizard does not offer *Approximate location* for your SDK set, do not
> invent it; keep the rest and note in the review instructions that Firebase
> Performance Monitoring processes IP addresses only to derive country-level
> performance metrics.

### 5.6 Government, financial, health, news

All **No / None**.

---

## 6. Sensitive permissions declarations

These are the two forms that most often block TV utility apps.

### 6.1 All files access (`MANAGE_EXTERNAL_STORAGE`)

Play Console → **App content → Sensitive app permissions → All files access**.
Choose **File manager** as the core functionality and paste:

```
LocalSend Plus is a file manager and file transfer app. Browsing the device's
storage — listing folders, multi-selecting any file or folder to send, and
saving received files to a folder the user chooses — is the app's core
function, not a secondary feature. On Android 11+ this requires "All files
access"; scoped storage cannot reach arbitrary user folders, SD cards or USB
drives on Android TV. The permission is requested in context with an in-app
explanation, and the app remains usable with reduced browsing if it is denied.
```

**You must also supply a video** (unlisted YouTube link is fine). Record a
single continuous screen capture, no cuts, showing:

1. A fresh install and app launch.
2. Settings → Save location → the system **All files access** screen → enable
   for LocalSend Plus.
3. Back in the app: Files → browse internal storage / a folder → open Pictures →
   select several files → send to a device (or show the send sheet).
4. A received file being saved into the chosen folder.

Keep it under 3 minutes and keep the permission prompt visible. Play rejects
declarations without a demonstration video.

### 6.2 Foreground service (`connectedDevice`)

Play Console → **App content → Foreground service permissions** (or the
declaration shown at upload).

- Type: **connectedDevice**
- Justification:

```
The service keeps the local-network receive socket (LocalSend protocol, port
53317) alive while the user is in other apps, so files can be received on the
TV. It runs only while "receiving" is on, shows an ongoing notification with the
receive state and a way to turn it off, and stops immediately when receiving is
disabled.
```

### 6.3 Photo/video and music/audio permissions

The manifest requests `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` and
`READ_MEDIA_AUDIO`. If Play shows the **Photo and video permissions** or
**Music and audio** declaration, select **File management** as the core use and
reuse the All-files-access justification above, adding:

```
The built-in file manager must list and preview photos, videos and audio from
any user-chosen folder so they can be sent to another device. The app does not
upload media, does not build a media library for advertising, and the system
photo picker cannot browse arbitrary folders, SD cards or USB drives.
```

> Implementation note: once All files access is granted, the `READ_MEDIA_*`
> permissions are not strictly required. If Play pushes back, the cleanest fix
> is to request `READ_MEDIA_*` only when All files access is denied (code change
> in `MainActivity`/`StorageAccess`), then re-upload. Do that as a follow-up
> release rather than rushing it during review.

### 6.4 Other permissions

- `POST_NOTIFICATIONS` — runtime prompt, no declaration form.
- `INTERNET`, network state, multicast — normal permissions.
- `EXECUTE_APP_FUNCTIONS` — Android 16 assistant integration; no form.
- `RECEIVE_BOOT_COMPLETED` — covered by the in-app "start on boot" setting.

---

## 7. Set up the form factors and store listing

### 7.1 Android TV (dedicated `tv` flavor) and mobile (`mobile` flavor)

The project ships two flavors so each Play track gets a compliant artifact:

**`tv` flavor — upload to the Android TV track**

- [x] `android.software.leanback` declared `required="true"` (`src/tv/AndroidManifest.xml`)
- [x] `LEANBACK_LAUNCHER` is the only launcher entry (TV launcher row)
- [x] Touchscreen not required (remote-only TVs still install)
- [x] Landscape orientation, 320×180 banner declared (`@drawable/tv_banner`)
- [x] Mobile-only code not compiled in: no touch gestures, no Quick Settings tile services, no Mac Finder Storage server
- [x] Safe-area aware layout (TV overscan margins) and D-pad-first focus/ring handling
- [x] Build with `:app:bundleTvRelease` → `app-tv-release.aab` (versionCode `1010`, versionName `1.4.1-tv`)

**`mobile` flavor — upload to phone / tablet tracks**

- [x] `LAUNCHER` entry plus optional `LEANBACK_LAUNCHER`; `android.software.leanback` stays `required="false"`
- [x] Full feature set: touch gestures, Quick Settings tiles, Mac Finder Storage
- [x] Responsive UI: same screens, compact phone layout below 600 dp
- [x] Build with `:app:bundleMobileRelease` → `app-mobile-release.aab` (versionCode `10`, versionName `1.4.1`)

> **Do not upload the `tv` bundle to a mobile track.** Play rejects any bundle
> that requires `android.software.leanback` outside a dedicated TV track with
> *“APKs and bundles must not require following features:
> android.software.leanback. Some features can only be required in dedicated
> tracks.”* Use `mobile` for mobile tracks and `tv` for the TV track.

To add the TV form factor in Play Console, open **Advanced settings → Form
factors → Add form factor → Android TV**, then upload `app-tv-release.aab` to the
TV track (and `app-mobile-release.aab` to the mobile tracks). Add to the listing:

- [ ] TV banner uploaded to the store listing
- [ ] At least two 1920×1080 TV screenshots uploaded
- [ ] App is fully usable with a D-pad only (no touch-only controls)

For phones/tablets, upload `app-mobile-release.aab` and add phone screenshots if
desired. The first-run UI, Home compact layout and all list scrolling are
touch-native; media players add tap, double-tap and drag-to-seek in the mobile
flavor.

### 7.2 Upload the graphics

Use the files in `store/assets/`:

| Slot | File | Spec |
|---|---|---|
| App icon | `brand/app-icon-512.png` | 512×512, 32-bit PNG, opaque |
| Feature graphic | `feature-graphic-1024x500.png` | 1024×500, no alpha, important content ≥ 50 px from edges |
| TV banner | `tv-banner-1280x720.png` | 1280×720, 16:9, no alpha, app name legible |
| Screenshots (minimum 4) | `play-console/01-home.png` … `04-file-manager.png` | 1920×1080 pure UI |
| Screenshots (branded) | `screenshots/01-home.png` … `08-private.png` | 1920×1080, 8 max |

Upload order recommendation: Home → Receive → Progress → File manager →
Saved → Customise → Languages → Privacy. The first two are what people see in
search results.

Do not add fake ratings, "Download now" buttons, price claims, other devices'
branding, or text that covers more than ~20 % of the image. The current set uses
short captions and shows the real app on every screen.

### 7.3 Main store listing

- App name: `LocalSend Plus`
- Short description: from `play-listing.md` (76 characters)
- Full description: from `play-listing.md` (~3,100 characters)
- Category: **Tools**; tags: File sharing / Utilities / Offline
- Contact email: your support address
- Website: your hosted landing page (optional but recommended)
- Privacy policy: hosted URL

### 7.4 Pricing and distribution

- **Free**, all countries (or restrict to TV markets if you prefer).
- No in-app products, no subscriptions.
- Content guidelines: declare the app as a utility, not a storefront.

---

## 8. Test before production

### 8.1 Internal testing

1. Play Console → **Testing → Internal testing → Create new release**.
2. Upload `app-release.aab`.
3. Add release notes from `play-listing.md` ("What's new").
4. Add your Google account as a tester, install via the opt-in link on a real TV
   or TV emulator.
5. Verify on the installed build, not just a debug APK:
   - D-pad navigation on every screen
   - receiving with the screen off / app in background
   - notification Accept / Reject
   - permission flows (deny then allow)
   - sending between two devices
   - SFTP connect, upload/download, streaming
   - language change and light/dark/accent changes
   - no crash in Crashlytics

### 8.2 Closed testing (new personal accounts)

Create a closed track, add **at least 12 testers**, keep them opted in for
**14 continuous days**, then apply for production access from the dashboard.
Collect feedback and fix crashes before applying.

### 8.3 Pre-launch report

Play runs the app on real devices and reports crashes, accessibility issues and
screenshots. Check **Quality → Pre-launch report** after the first upload.
Pay attention to:

- crashes on Android 7/8 TV devices
- D-pad focus traps (Play's accessibility checks)
- contrast and touch-target warnings (TV-safe focus matters)

---

## 9. Production release

1. **Production → Create new release**, upload the AAB (same or higher
   versionCode).
2. Add the release notes.
3. Review the **Release overview** — every warning should be resolved or
   consciously accepted.
4. Roll out to **20 %** first (staged rollout), watch Crashlytics and Play
   vitals for 24–48 h.
5. Increase to 50 %, then 100 %.
6. If something is wrong, **halt the rollout**; users who already updated keep
   that version, so ship a fixed versionCode rather than trying to roll back.

### 9.1 Post-release checklist

- [ ] Crash-free rate ≥ 99 % in Crashlytics
- [ ] No new ANRs in Play vitals
- [ ] Analytics shows screen events and transfer outcomes
- [ ] Privacy policy URL still resolves
- [ ] Data safety and content rating show as completed
- [ ] Respond to Play reviews (especially TV remote issues)

---

## 10. Common review rejections and fixes

| Rejection | Cause | Fix |
|---|---|---|
| "All files access not permitted" | Missing/weak video, or file manager not convincingly core | Re-record the flow above; mention SD/USB browsing and saving; link the video |
| "Foreground service declaration missing" | Type not declared or justification vague | Declare `connectedDevice`; explain receiving while watching TV and the ongoing notification |
| "Privacy policy unavailable" | URL requires login, is a PDF, or returns 404 | Recheck in a private window; use a plain HTML page on GitHub Pages |
| "Data safety mismatch" | Firebase declared as "no data collected" | Declare Analytics, Crashlytics, Performance data types |
| "App is not designed for TV" | Touch-only controls, missing banner/screenshots | Fix D-pad focus, upload the 1280×720 banner + 1920×1080 screenshots |
| "Deceptive metadata" | "LocalSend" implied as official, or fake claims | Keep the independent-client disclaimer in the description |
| "Broken functionality" | Reviewer could not receive files | Add reviewer instructions and ensure receiving starts without an account |
| "Target audience mismatch" | Selected under-13 groups | Target 13+ only |

---

## 11. Files to keep in sync after every release

| Change | Update |
|---|---|
| New feature | `store/play-listing.md` (full description + What's new), localized listings later |
| New SDK / data collection | `store/privacy-policy.md` **and** `.html`, `store/play-console-answers.md`, Play Data safety |
| Permission change | Manifest, privacy policy permissions table, Play declarations |
| New screenshots | `store/assets/screenshots/raw/`, rerun `generate_assets.py` |
| Version bump | `app/build.gradle.kts`, "What's new", tag the git release |

> **Translation follow-up:** the English in-app privacy summary
> (`about_privacy_body`), FAQ and onboarding were updated for the SFTP feature,
> IP/country wording and the TV-only Quick Settings page. The other 43 locales
> still carry the previous sentences. That does not block publishing, but
> re-translate those three strings when you next touch the translations.

That is the whole path. The shortest viable route is: upload key → AAB →
internal test → All files access video → TV form factor + graphics → Data safety
→ closed test (if required) → production.
