# Store listing translations

The Play Store listing in all 43 languages the app ships, ready to paste into
**Play Console → Grow → Store presence → Main store listing → Manage translations**.

The app title is always `LocalSend Plus` (14/30 chars); the short description, full
description and What's new are translated. Every file shows the character count for
each field.

## Which file goes where

| App locale (`res/values-*`) | Listing file | Play Console language |
|---|---|---|
| `values-ar` | `ar.md` | Arabic (العربية) |
| `values-be` | `be.md` | Belarusian (Беларуская) |
| `values-bn` | `bn-BD.md` | Bengali (বাংলা) |
| `values-ca` | `ca.md` | Catalan (Català) |
| `values-cs` | `cs-CZ.md` | Czech (Čeština) |
| `values-da` | `da-DK.md` | Danish (Dansk) |
| `values-de` | `de-DE.md` | German (Deutsch) |
| `values-el` | `el-GR.md` | Greek (Ελληνικά) |
| `values-es` | `es-ES.md` | Spanish (Español) |
| `values-et` | `et.md` | Estonian (Eesti) |
| `values-fa` | `fa.md` | Persian (فارسی) |
| `values-fi` | `fi-FI.md` | Finnish (Suomi) |
| `values-fr` | `fr-FR.md` | French (Français) |
| `values-gl` | `gl-ES.md` | Galician (Galego) |
| `values-he` | `he-IL.md` | Hebrew (עברית) |
| `values-hi` | `hi-IN.md` | Hindi (हिन्दी) |
| `values-hr` | `hr.md` | Croatian (Hrvatski) |
| `values-hu` | `hu-HU.md` | Hungarian (Magyar) |
| `values-id` | `id.md` | Indonesian (Bahasa Indonesia) |
| `values-it` | `it-IT.md` | Italian (Italiano) |
| `values-ja` | `ja-JP.md` | Japanese (日本語) |
| `values-ko` | `ko-KR.md` | Korean (한국어) |
| `values-lt` | `lt.md` | Lithuanian (Lietuvių) |
| `values-lv` | `lv.md` | Latvian (Latviešu) |
| `values-mk` | `mk-MK.md` | Macedonian (Македонски) |
| `values-ms` | `ms.md` | Malay (Bahasa Melayu) |
| `values-nb` | `nb-NO.md` | Norwegian (Norsk bokmål) |
| `values-nl` | `nl-NL.md` | Dutch (Nederlands) |
| `values-pl` | `pl-PL.md` | Polish (Polski) |
| `values-pt` | `pt-PT.md` | Portuguese (Portugal) |
| `values-pt-rBR` | `pt-BR.md` | Portuguese (Brazil) |
| `values-ro` | `ro.md` | Romanian (Română) |
| `values-ru` | `ru-RU.md` | Russian (Русский) |
| `values-sk` | `sk.md` | Slovak (Slovenčina) |
| `values-sl` | `sl.md` | Slovenian (Slovenščina) |
| `values-sr` | `sr.md` | Serbian (Српски) |
| `values-sv` | `sv-SE.md` | Swedish (Svenska) |
| `values-th` | `th.md` | Thai (ไทย) |
| `values-tr` | `tr-TR.md` | Turkish (Türkçe) |
| `values-uk` | `uk.md` | Ukrainian (Українська) |
| `values-vi` | `vi.md` | Vietnamese (Tiếng Việt) |
| `values-zh-rCN` | `zh-CN.md` | Chinese (Simplified) (简体中文) |
| `values-zh-rTW` | `zh-TW.md` | Chinese (Traditional) (繁體中文) |

Play shows "Norwegian" for `nb-NO` and may show either "Portuguese" name for the two
Portuguese entries — match on the code, not the name.

## Editing and regenerating

The translations live in `build/data_a.py` … `build/data_f.py` — one entry per locale
with the keys `name`, `short`, `full` and `whats_new`. The rendered `.md` files are
generated output; edit the Python sources, then run:

```powershell
python build/build.py
```

The script validates Play's limits (short ≤ 80, full ≤ 4000, What's new ≤ 500; title
stays `LocalSend Plus`), prints the per-field counts, and exits with code 1 if any
field is over. File names follow the Play Console language codes (`PLAY_CODE` map in
`build/build.py`).

## Notes

- These translations describe the 1.0 release. The English listing in
  `../play-listing.md` was updated for 1.1 (SFTP, media player, recycle bin,
  search/favourites) and for the TV-only onboarding (no Quick Settings tile).
  Refresh a locale before publishing it, or leave the listing in English.
- English originals are in `../play-listing.md` (the English listing is the default
  entry in Play Console — no translation file needed for it).
- Bengali and Persian use native digits (১২৩… / ۱۲۳…) in some counts, matching the
  in-app translations.
- The listing text is factual to the app: no ads or accounts; Firebase Analytics and diagnostics are disclosed in the privacy policy; works on
  the local network only. Keep it that way if you edit.
