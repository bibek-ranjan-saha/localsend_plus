# Play Console — App content & declaration answers

Reference checklist for **Play Console → Policy and programmes → App content**. This app uses Firebase Analytics, Crashlytics, and Performance Monitoring; do not reuse the old "no data collected" answers.

---

## 1. Privacy policy

| Field | Answer |
|---|---|
| Privacy policy URL | Host `privacy-policy.html` from the `store/` folder (free hosting: GitHub Pages — see `README.md`) and paste the public URL. |

Play requires the URL to be publicly reachable, non-editable, and to name the developer and a contact method. The provided policy already includes both (fill in the `[[...]]` placeholders first).

## 2. App access

| Question | Answer |
|---|---|
| Is any part of the app restricted by login or special access? | **All functionality is available without special access.** |

If a "Notes for reviewers" box is offered, paste:

```
No login or account is needed. On first use the app may ask for media/storage
and notification permissions — all are optional and explained in-app. Choose
"Storage" in the send flow to browse files; turn receiving on from the Home
screen. No paywall, promo code or hidden content exists.
```

## 3. Ads

| Question | Answer |
|---|---|
| Does your app contain ads? | **No, my app does not contain ads.** |

## 3b. Advertising ID

| Question | Answer |
|---|---|
| Does your app use the advertising ID? | **No** — no advertising or attribution SDK is included, and Firebase Analytics is not configured to collect the advertising ID. |

If you later add an ads or attribution SDK, answer this again and update the Data
safety form.

## 4. Content rating questionnaire (IARC)

Answer each section as follows. The expected outcome is **Everyone / PEGI 3 / IARC 3+**.

| Section | Question theme | Answer |
|---|---|---|
| Violence | Realistic or cartoon violence, blood, sexual violence, threats | **No** to all |
| Sexuality | Nudity, sexual content or references | **No** to all |
| Language | Profanity or crude humour | **No** to all |
| Controlled substances | Drugs, alcohol, tobacco references | **No** to all |
| Gambling | Real gambling, simulated gambling, loot boxes | **No** to all |
| Miscellaneous | Does the app allow users to interact or exchange content with each other? | **Yes** — devices on the same network can exchange files when the user chooses to send/receive. There is no chat, no profiles, no social feed. (If the form only asks about social/communication features and has no "exchange content" option, answer **No**.) |
| Miscellaneous | Shares user location | **No** |
| Miscellaneous | Allows digital purchases | **No** |
| Miscellaneous | Contains unrestricted internet access (browser) | **No** |

## 5. Target audience and content

| Question | Answer |
|---|---|
| Target age groups | **13–15, 16–17, 18 and over** (i.e. 13+). Do not select under-13 groups — the app is a general TV utility, and selecting children's groups adds Families policy obligations that do not fit this app. |
| Is the app designed for families / children? | **No** |
| Does the app appeal to children? | **No** |
| Store listing contains elements that appeal to children? | **No** |

## 6. Data safety

Step-by-step:

| Step | Answer |
|---|---|
| Does your app collect or share any of the required user data types? | **Yes** — Firebase SDKs send analytics and diagnostics to Google. |
| Data types | **Approximate location** (Performance Monitoring derives country from IP); **App interactions** (screen/feature events); **Crash logs** (Crashlytics); **App info and performance → Diagnostics / other performance data**; **Device or other IDs** (Firebase installation ID). Verify against Google's current Firebase data-disclosure page before submitting. |
| Shared with third parties? | **No** — Google Firebase acts as a service provider/processor. No advertising use, no sale of data. |
| Purpose | **Analytics** and **App functionality** (crash/performance diagnostics). |
| Is the data collection optional? | **Required** — analytics and diagnostics run automatically. No account is needed. |
| Encrypted in transit? | **Yes** — Firebase uses HTTPS. LocalSend transfers stay on the LAN and are separate. |
| Data deletion | **Yes, by email** — there are no accounts. Local data is removed by clearing app storage/uninstalling; analytics retention follows the Firebase settings (14 months configured). |

Then, on the summary screen, confirm:

- Declare app interactions, approximate location, crash/performance diagnostics and device/app identifiers.
- Disclose Google Firebase as a data-processing provider/SDK.
- Do **not** select "no data collected".

Account deletion is **not applicable** — there are no accounts.

SFTP is not a Play data type: the credentials and files go only to the server the
user enters, and the profile is stored locally (password encrypted with the
Android Keystore). Say so if a reviewer asks.

Notes you can rely on if a reviewer asks:

```
LocalSend transfers go device-to-device over the user's local network (LocalSend
v2 protocol, HTTP on port 53317); files are not uploaded to Firebase or any cloud
service. The optional SFTP browser connects directly to the server the user
enters. Firebase Analytics records limited screen and feature events, while
Crashlytics and Performance Monitoring collect diagnostics. See the published
privacy policy for data categories and service-provider details. The app has no
ads and no accounts.
```

## 7. Government apps

| Question | Answer |
|---|---|
| Is this app a government app? | **No** |

## 8. Financial features

| Question | Answer |
|---|---|
| Does the app provide financial features? | **None of the above** |

## 9. Health

| Question | Answer |
|---|---|
| Is the app a health app? | **No** |

## 10. News app

| Question | Answer |
|---|---|
| Is the app a news app? | **No** |

## 11. All files access (MANAGE_EXTERNAL_STORAGE) declaration

The app declares `MANAGE_EXTERNAL_STORAGE` and Play will show the **Permissions declaration form** (App content → Sensitive app permissions / "All files access"). Choose:

- **Core functionality:** *File manager* (the app is a file manager and file-transfer tool).
- **Justification** (paste):

```
LocalSend Plus is a file manager and file transfer app. Browsing the device's
storage — listing folders, multi-selecting any file or folder to send, and
saving received files to a folder the user chooses — is the app's core
function, not a secondary feature. On Android 11+ this requires "All files
access"; scoped storage cannot reach arbitrary user folders, SD cards or USB
drives on Android TV. The permission is requested in context with an in-app
explanation, and the app remains usable with reduced browsing if it is denied.
```

- **Video demonstration (required):** upload an unlisted YouTube video showing,
  in one continuous take: fresh launch → Settings → Save location → enable
  **All files access** in the system screen → return to the app → Files →
  browse storage → select files → send → show a received file in the chosen
  folder. Keep it under 3 minutes and keep the permission prompt visible.
- **Instructions for review** (paste):

```
No login needed. Open the app → "Send Files" → pick a device → "Storage" to
browse all files and folders. The All files access prompt is explained in-app
and opens the system screen; after granting it, internal storage, SD cards and
USB drives are browsable. Received files are saved to the folder chosen in
Settings → Save location. Denying the permission keeps the app usable with
reduced browsing.
```

Play rejects this declaration if the video is missing or does not show the
permission being granted and used.

## 12. Foreground service declaration

The app runs a `connectedDevice` foreground service while receiving. If the form appears (App content → Foreground service types):

- **Type:** `connectedDevice` (data transfer over the local network).
- **Justification** (paste):

```
The service keeps the local-network receive socket (LocalSend protocol,
port 53317) alive while the user is in other apps, so files can be received on
the TV. It runs only while "receiving" is on, shows an ongoing notification
with the receive state and a way to turn it off, and stops immediately when
receiving is disabled.
```

## 12b. Photo/video and music/audio permissions

The manifest requests `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` and
`READ_MEDIA_AUDIO` for thumbnails and previews in the file manager. If Play shows
the **Photo and video permissions** or **Music and audio** declaration:

- Core use: **File management**
- Justification:

```
The built-in file manager must list, thumbnail and preview photos, videos and
audio from any user-chosen folder so they can be sent to another device over the
local network. The app does not upload media or build an advertising profile,
and the system photo picker cannot browse arbitrary folders, SD cards or USB
drives on Android TV.
```

Once All files access is granted, the granular media permissions are not strictly
required. If Play pushes back, request them only when All files access is denied
in a follow-up release.

## 13. Form factors (TV, phone and tablet)

- Play Console → **Advanced settings → Form factors → Android TV** → add the form factor.
- Requirements already met: `LEANBACK_LAUNCHER` intent filter, TV banner declared, touchscreen not required.
- The same bundle also has a phone/tablet `LAUNCHER` entry and `android.software.leanback` is `required="false"`, so it can be published to mobile tracks. Never mark leanback required in a universal bundle: Play only allows required TV features in dedicated TV-track artifacts.
- Upload the **TV banner (1280×720)** and **1920×1080 TV screenshots** on the store listing; phone/tablet screenshots are optional.

## 14. Final release checklist

- [ ] Replace the remaining `[[CONTACT_EMAIL]]` and `[[JURISDICTION]]` placeholders (developer name is already set).
- [ ] Publish `privacy-policy.html` and paste the URL into the store listing + App content.
- [ ] Complete sections 2–13 above (each shows a green tick when done).
- [ ] Upload the All files access **video** and paste the link in the declaration.
- [ ] Sign and upload the **AAB** (`app/build/outputs/bundle/release/app-release.aab`).
- [ ] Upload the 1280×720 TV banner and the 1920×1080 screenshots.
- [ ] Start with internal testing, then closed testing if your account requires it, then staged production.
