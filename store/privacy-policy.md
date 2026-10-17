# Privacy Policy — LocalSend Plus

**Last updated: 17 October 2026**

LocalSend Plus is developed and published by **[[DEVELOPER_NAME]]** ("we", "us"). This policy explains what the app does — and does not do — with your information. It applies to the LocalSend Plus app for Android TV, phones and tablets.

> **In short:** LocalSend Plus collects nothing, tracks nothing and sends nothing to us. Files you transfer go directly between your devices on your own Wi-Fi network. There are no accounts, no ads, no analytics and no cloud.

## 1. Information we collect

**We collect no personal data. None.**

- No account or sign-in is required.
- No analytics, telemetry or crash reporting is included.
- No advertising or tracking SDKs are included.
- No device identifiers, contacts, location or usage data are collected or transmitted to us or to anyone else.
- We have no servers that receive data from the app.

## 2. Information stored on your device

The app stores a small amount of data **locally on your device only**:

- **Preferences** — device name, language, theme, accent colour, Simple UI mode, save location, and similar settings.
- **Received files** — saved to the folder you choose.
- **Transfer history** — recent transfers shown in the app.

This data never leaves your device, is not backed up to any cloud by the app (Android backup is disabled for it), and is deleted when you uninstall the app. You can delete received files at any time from the built-in file manager or from your device's storage.

## 3. How file transfers work

LocalSend Plus speaks the open **LocalSend v2 protocol**. When you send or receive a file:

1. The app discovers nearby devices using your local network (multicast and direct requests on your Wi-Fi/LAN).
2. Files are transferred **directly from device to device** over your local network, on port 53317.
3. Nothing is uploaded to the internet and no server is involved. The app works with the internet completely unplugged.

Your files are only ever transferred to the device you choose. The other device's user must accept the transfer before any data is sent (unless you enable auto-accept on your own device).

## 4. Permissions and why they are used

| Permission | Why the app uses it |
|---|---|
| Storage / "All files access" (Android 11+), Files and media (Android 13+) | Core feature: the built-in file manager browses your storage so you can pick files and folders to send, and received files are saved to a folder you choose. |
| Network access (internet, Wi-Fi state, multicast) | To find nearby devices and transfer files on your local network. Android requires the internet permission for any socket, including local-network-only use — the app never connects to the internet. |
| Notifications | To show incoming transfers (with Accept/Decline) and transfer progress. |
| Foreground service (connected device) | Keeps receiving mode running while you use other apps, with an ongoing notification. Stops when you turn receiving off. |
| Start on boot (optional) | Only used if you turn on "start receiving on boot". Off unless you enable it. |
| TV assistant (Android 16+) | Lets you ask your TV's on-device assistant to start or stop receiving or open the send screen. Processing happens on your device; no data is sent to us. |

All permissions are optional: if you deny one, the app keeps working with reduced functionality and explains what is missing.

## 5. Third parties

We share **no data with anyone**, because no data is collected.

The app is built with open-source libraries (AndroidX/Jetpack Compose, Kotlin, Moshi, OkHttp, androidx.tv Material — mostly under the Apache License 2.0). None of them collect data or send anything off your device. The full list is shown in the app under **Settings → About → Open source licences**.

## 6. Security

- Transfers stay on your local network and are never routed over the internet.
- The LocalSend protocol transfers data over plain HTTP on your LAN (encryption is optional in the protocol and is not enabled in this app). On a shared or public network, another device on the same network may be able to observe traffic — use the app on networks you trust, and avoid sending sensitive files on public Wi-Fi.

## 7. Children's privacy

LocalSend Plus is a general-purpose file utility, not directed at children. It collects no data from anyone, including children.

## 8. Your privacy rights (GDPR, CCPA and similar)

Because the app collects no personal data and we operate no servers, there is no personal data for us to access, correct, export, delete or sell. You can remove all locally stored app data by uninstalling the app and deleting received files.

## 9. Changes to this policy

If a future version of the app changes how data is handled, this policy will be updated and the "Last updated" date above will change. Material changes will also be noted in the app's release notes.

## 10. Contact

Questions about this policy or the app? Write to **[[CONTACT_EMAIL]]**.
