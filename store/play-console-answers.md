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
No login or account is needed. On first use the app may ask for storage access
and notification permission — both are optional and explained in-app. Choose
"Speicher" (Storage) in the send flow to browse files; use the Home screen
toggle to start receiving.
```

## 3. Ads

| Question | Answer |
|---|---|
| Does your app contain ads? | **No, my app does not contain ads.** |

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
| Data types to review in Play's current form | App interactions (screen/feature events), diagnostics (crash logs and performance data), and device or other IDs (Firebase app-instance identifiers). Verify against the current Firebase SDK disclosures before submitting. |
| Is collected data encrypted in transit? | Firebase data is sent to Google over encrypted connections. LocalSend file transfers remain local-network transfers and are separate from Firebase collection. |
| Data deletion | Explain the actual deletion/contact process based on your Firebase retention and deletion setup; do not select "no data collected." |

Then, on the summary screen, confirm:

- Declare applicable analytics, diagnostics, and device/app identifier data types.
- Disclose Google Firebase as a data-processing provider/SDK.

Notes you can rely on if a reviewer asks:

```
Files are transferred device-to-device over the user's local network (LocalSend
v2 protocol, HTTP on port 53317); files are not uploaded to Firebase. Firebase
Analytics records limited screen and feature events, while Crashlytics and
Performance Monitoring collect diagnostics. See the published privacy policy
for data categories and service-provider details. The app has no ads.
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

- **Instructions for review** (paste):

```
No login needed. Open the app → "Dateien senden" (Send files) → "Speicher"
(Storage) to browse all files and folders; selecting a file enables the send
button. The storage permission prompt appears in context when browsing.
Receiving is toggled from the Home screen and saves to the folder chosen in
Settings → Storage.
```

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

## 13. Android TV form factor

- Play Console → **Advanced settings → Form factors → Android TV** → add the form factor.
- Requirements already met: `LEANBACK_LAUNCHER` intent filter, TV banner declared, touchscreen not required.
- Upload the **TV banner (320×180)** and **1920×1080 TV screenshots** on the store listing.

## 14. Final release checklist

- [ ] Replace `[[DEVELOPER_NAME]]`, `[[CONTACT_EMAIL]]`, `[[JURISDICTION]]` in the `store/` files.
- [ ] Publish `privacy-policy.html` and paste the URL into the store listing + App content.
- [ ] Complete sections 2–12 above (each shows a green tick when done).
- [ ] Sign the release APKs with your upload key (`app/build/outputs/apk/release/` are unsigned).
- [ ] Upload as a new app or internal-testing track, then roll out.
