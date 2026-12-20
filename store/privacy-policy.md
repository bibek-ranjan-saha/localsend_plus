# Privacy Policy — LocalSend Plus

**Last updated: 20 December 2026**

LocalSend Plus is developed and published by **Bibek Ranjan Saha** ("we", "us"). This policy explains how the app handles your information on Android TV, Google TV, Android phones and tablets.

> **In short:** Files you send with LocalSend go directly between your devices on your own Wi-Fi network. The optional SFTP browser connects to the server you enter. On phones and tablets, you can opt in to sharing readable storage with a Mac through Finder. The app has no advertising or user accounts. Firebase Analytics records app-use events; Crashlytics and Performance Monitoring provide crash and performance diagnostics. These Firebase services send limited technical and usage data to Google so we can understand and improve the app.

## About LocalSend Plus and LocalSend compatibility

LocalSend Plus implements the open LocalSend v2 protocol on Android TV, Google TV, Android phones and tablets. It is designed to work with the original LocalSend app and other compatible clients, transferring files directly between devices on the same Wi-Fi or local network. Benefits include a TV remote-friendly interface, a built-in file manager, optional background receiving, an optional SFTP browser, and multiple language and appearance options. LocalSend Plus is an independent project and is not the official LocalSend app or affiliated with the original LocalSend project.

## 1. Information we collect

We do not ask for an account, and we do not collect file contents or LocalSend transfer data on our servers. Firebase Analytics, Crashlytics, and Performance Monitoring collect app-use events and limited technical diagnostics.

- No account or sign-in is required.
- App-use events may include screens opened, onboarding completion, transfer actions and outcomes, permission results, and changes to appearance preferences. These events do not include file names, file contents, peer names, or local IP addresses.
- Firebase Crashlytics and Performance Monitoring may send crash and non-fatal error reports, stack traces, app version, device and operating system details, and performance traces or metrics to Google. Error messages may contain a file path or network endpoint when the underlying Android or network library includes it. We use these reports to diagnose failures and improve app reliability.
- Firebase Performance Monitoring processes the IP address of a request to derive the country it came from, so performance can be compared by region. Firebase Analytics may likewise derive approximate (country or city-level) location from the IP address. We do not receive or store your precise location, and we do not use location for advertising.
- Firebase may process app-instance/device identifiers (such as the Firebase installation ID) and technical device or app information to provide Analytics, Crashlytics, and Performance Monitoring. We do not use this information to identify you personally or for advertising.
- No advertising SDKs are included, and the Android advertising ID is not collected (Firebase advertising-ID collection is disabled in the manifest). We do not use cross-app tracking, and we do not sell personal data.
- We operate no servers that receive app data; Google Firebase processes the described analytics and diagnostics on our behalf.

## 2. Information stored on your device

The app keeps these records and files on your device:

- **Preferences** — device name, language, theme, accent colour, Simple UI mode, save location, and similar settings.
- **Received files and SFTP downloads** — saved directly to Downloads → LocalSend on Android 11 and later. On older Android versions, the app uses shared Downloads when storage permission is granted and app storage otherwise.
- **Recent files and Recycle Bin** — the app keeps recently opened file paths and timestamps, plus metadata for files moved to the Recycle Bin. Binned files can be restored or permanently deleted in the file manager.
- **SFTP profile (optional)** — the host, port, username, and remote folder you enter. The SFTP password is encrypted with a key held by the Android Keystore; the preferences file never contains a readable password. You can remove the saved profile from the SFTP screen.

- **Finder storage (optional, phones and tablets)** — the app stores the share preference and an HTTPS identity on the device. The private key stays in app storage. You can export the public certificate to your Mac. The app generates a new password when the share starts.

Android backup is disabled for app data. Clearing app storage or uninstalling clears app-private settings and records. Files saved to shared Downloads may remain after uninstall and can be deleted using your device’s file manager.

## 3. How LocalSend file transfers work

LocalSend Plus speaks the open **LocalSend v2 protocol**. When you send or receive a file with LocalSend:

1. Nearby LocalSend devices use local-network discovery to exchange a device name, model and app-generated device identifier. Devices use local IP addresses to connect.
2. The sending device provides file details such as names, sizes and types to the selected recipient so they can review the transfer.
3. File contents travel directly over the local network after the receiving device accepts the transfer, or automatically if its user has enabled auto-accept. LocalSend transfers do not use a cloud relay.

## 4. SFTP connections (optional)

The built-in SFTP browser is off until you use it. When you connect:

- The app connects **directly to the host you enter** (for example a NAS, server, or seedbox). The app authenticates to that host over SSH with the credentials you provide.
- The host is not operated by us, and we do not receive your SFTP credentials, file names, or transferred files.
- Downloaded files follow the storage rules in section 2. Files you upload are sent only to the remote folder you select.
- Unlike LocalSend transfers, SFTP traffic can leave your local network through the internet. Its privacy and security then depend on the server you choose and on your network. Use SFTP only with servers you trust.

## 5. Mac Finder wireless storage (optional)

This feature is off by default and is available in the phone and tablet build. When you enable it, LocalSend Plus starts a password-protected HTTPS WebDAV share bound to the phone’s local network address. An authenticated Mac can browse file names, sizes and dates, open files and copy file contents. Finder access is read-only, and the app does not use a cloud relay.

Without All Files Access, the share is limited to a LocalSend receive folder. With All Files Access, it can show readable shared storage. Android-protected app data remains outside the share. You can stop access by switching the feature off. Copies already downloaded to the Mac remain there until you delete them.

## 6. Permissions and why they are used

| Permission | Why the app uses it |
|---|---|
| Storage / "All files access" (Android 11+), Files and media (Android 13+) | Lets the file manager browse storage, pick files to send and manage received files. If enabled on a phone or tablet, Finder storage uses All Files Access to browse readable shared storage. |
| Network access (internet, Wi-Fi state, multicast) | To find nearby devices and transfer files on your local network, to connect to the SFTP server you choose, to serve the optional Finder share, and to send Firebase analytics and diagnostics to Google. |
| Notifications | To show incoming transfers (with Accept/Decline) and transfer progress. |
| Foreground service (connected device) | Keeps receiving mode running while you use other apps, with an ongoing notification. Stops when you turn receiving off. |
| Start on boot (optional) | Only used if you turn on "start receiving on boot". Off unless you enable it. |
| Device assistant (Android 16+) | Lets a supported device assistant invoke features such as starting or stopping receiving or opening Send. The assistant provider handles your commands under its own privacy terms. |

Optional permission prompts affect the corresponding feature. For example, denying All Files Access limits the folders the file manager and Finder share can show.

## 7. Third parties

Google Firebase (Google LLC) processes app-use events and diagnostic information described above on our behalf to provide Analytics, Crashlytics, and Performance Monitoring. Firebase may use app-instance identifiers and technical device or app information to provide these services. See [Google's privacy policy](https://policies.google.com/privacy) and [Firebase privacy and security information](https://firebase.google.com/support/privacy). We do not use these services for advertising, and we do not sell personal data.

The app is built with open-source libraries (AndroidX/Jetpack Compose, Kotlin, Moshi, OkHttp, androidx.tv Material, an SSH/SFTP library, and Firebase SDKs — mostly under the Apache License 2.0). The full list is shown in the app under **Settings → About → Open source licences**.

The devices, SFTP servers and apps you choose to share with receive the data needed for those actions. Device manufacturers, network operators and services you use may handle data under their own privacy terms.

## 8. Security

- LocalSend transfers stay on your local network and are never routed over the internet.
- The LocalSend protocol transfers data over plain HTTP on your LAN (encryption is optional in the protocol and is not enabled in this app). On a shared or public network, another device on the same network may be able to observe traffic — use the app on networks you trust, and avoid sending sensitive files on public Wi-Fi.
- SFTP traffic is encrypted by SSH between your Android device and the server you choose. The security of that connection also depends on the server's configuration.
- The Finder share uses HTTPS and requires the password shown on the phone. The public certificate lets your Mac verify the share’s identity.
- The SFTP password is stored encrypted with an Android Keystore key. If the key is invalidated (for example after a device restore), the saved password stops decrypting and the app asks for it again.

## 9. Children's privacy

LocalSend Plus is a general-purpose file utility, not directed at children. We do not knowingly collect personal information from children. The app's analytics and diagnostics are limited to the technical data described above and are not used to build advertising profiles.

## 10. Your privacy rights (GDPR, CCPA and similar)

Analytics and diagnostic information is processed by Google Firebase as described above. We do not operate a service that links this information to your identity. You can contact us to ask about, or request deletion of, analytics or diagnostic data associated with your app installation. Locally stored app data can be removed by clearing the app's storage or uninstalling the app; received files can be deleted from the file manager.

## 11. Data retention and deletion

- App-private preferences, recent-file records, SFTP settings and the Finder certificate and preference are kept until cleared or removed from the device. The Finder session password expires when sharing stops. Files saved to shared Downloads and files copied to other devices can outlast the app and must be deleted separately.
- Firebase Analytics retention depends on the project’s settings. Firebase describes its [Crashlytics and Performance Monitoring retention](https://firebase.google.com/support/privacy) in its privacy documentation.
- To request deletion of analytics or diagnostic data, email [bibeksahabiki@gmail.com](mailto:bibeksahabiki@gmail.com) with your app version and, if possible, the approximate date of use. Because the app has no accounts, we may be unable to identify a specific installation; we will explain what can be done.

## 12. Changes to this policy

If a future version of the app changes how data is handled, this policy will be updated and the "Last updated" date above will change. Material changes will be described in release notes when applicable.

## 13. Contact

Questions about this policy or the app? Write to [bibeksahabiki@gmail.com](mailto:bibeksahabiki@gmail.com).
