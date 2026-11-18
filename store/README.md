# LocalSend Plus — store, legal and launch assets

Everything needed to publish the app. Nothing in this folder is compiled into the
app — it is content you paste into Play Console or host online.

**Start here: [`PUBLISHING-GUIDE.md`](PUBLISHING-GUIDE.md)** — the end-to-end
walkthrough (Play account, upload key, Firebase, Supabase, declarations, testing,
production). The sections below are the quick reference.

## Files

| File | What it is | Where it goes |
|---|---|---|
| `PUBLISHING-GUIDE.md` | Full launch runbook with exact commands and console steps | Read first |
| `play-listing.md` | Name, short/full description, What's new, category, SEO keywords, asset map | Play Console → Grow → Store presence |
| `play-console-answers.md` | Copy-paste answers for every App content form and declaration | Play Console → Policy and programmes → App content |
| `privacy-policy.md` | Privacy policy source of truth | — |
| `privacy-policy.html` | Rendered, styled policy (generated) | Host it, then paste the public URL into Play Console + listing |
| `terms-and-conditions.md` / `.html` | Terms & Conditions | Host beside the policy (optional for Play) |
| `build-legal.py` | Renders both `.html` files from the Markdown | Run after editing either `.md` |
| `index.html` | Public landing page with SEO metadata, FAQ schema and screenshots | Host as the website homepage |
| `robots.txt` | Search-engine access file | Copy to the site root |
| `assets/` | Play icon, feature graphic, TV banner and 8 TV screenshots | Upload to Play Console |
| `assets/README.md` | Asset specs, upload order and regeneration | — |
| `listings/` | Listing translations for 43 languages (generated) | Play Console → Manage translations |
| `replace-placeholders.py` | Fills the remaining email/jurisdiction tokens | Run once after editing |
| `README.md` | This file | — |

The in-app legal texts (Settings → About) are short summaries that match these
documents.

## 1. Replace the remaining placeholders

The developer name is already set to **Bibek Ranjan Saha**. Two tokens remain:

- `[[CONTACT_EMAIL]]` — a public support email (Play requires one for the listing
  and the policy). **You cannot publish without this.**
- `[[JURISDICTION]]` — the country whose laws govern the Terms (e.g. `India`).

Edit the values at the top of `replace-placeholders.py`, then run:

```bash
python3 store/replace-placeholders.py
python3 store/build-legal.py   # re-render the HTML after the Markdown changes
```

Verify nothing is left in the published pages:

```bash
grep -rn "\[\[" store/privacy-policy.* store/terms-and-conditions.* store/play-listing.md
```

## 2. Host the privacy policy (GitHub Pages — free)

Play requires a publicly reachable, non-editable URL (a normal web page, not a PDF
download, no login).

1. Create a public GitHub repository, e.g. `localsend-plus-legal`.
2. Copy `index.html`, `privacy-policy.html`, `terms-and-conditions.html` **and the
   `assets/` folder** (used by the Open Graph preview) into it.
3. Commit and push.
4. Repo → **Settings → Pages** → *Build and deployment* → Source: **Deploy from a branch**
   → Branch: `main`, folder `/ (root)` → Save.
5. After about a minute the pages are live:
   - `https://<username>.github.io/<repo>/` (landing page)
   - `https://<username>.github.io/<repo>/privacy-policy.html`
   - `https://<username>.github.io/<repo>/terms-and-conditions.html`
6. Open the policy URL in a private window to confirm it loads without login, then
   paste it into Play Console (store listing + App content → Privacy policy).
7. Copy `robots.txt` to the site root and submit the landing page URL in Google
   Search Console. Once the domain is final, make the Open Graph image URL
   absolute in `index.html` and the legal pages (some social crawlers ignore
   relative URLs) and add a `Sitemap:` line to `robots.txt`.

Other free options: Netlify Drop, Cloudflare Pages, GitLab Pages.

## 3. Fill in Play Console

Work through `play-console-answers.md` section by section. The two forms that
need extra text (and, for All files access, a video) are:

- **All files access** declaration — the app is a file manager and transfer tool
- **Foreground service** declaration — `connectedDevice` while receiving

The exact review video script is in `PUBLISHING-GUIDE.md` §6.1.

## 4. Assets

| Asset | File | Spec |
|---|---|---|
| App icon | `assets/brand/app-icon-512.png` | 512×512 PNG, 32-bit, opaque |
| Feature graphic | `assets/feature-graphic-1024x500.png` | 1024×500, no alpha |
| TV banner | `assets/tv-banner-1280x720.png` | 1280×720, 16:9 (**required** for Android TV) |
| TV screenshots (minimum 4) | `assets/play-console/01-home.png` … `04-file-manager.png` | 1920×1080, pure UI |
| TV screenshots (branded) | `assets/screenshots/01-home.png` … `08-private.png` | 1920×1080, 8 max |

Regenerate after UI changes:

```bash
# replace the captures in assets/screenshots/raw/, then:
python3 store/assets/generate_assets.py
```

See `assets/README.md` for which screenshot goes in which slot.

## 5. Before every release

- [ ] Bump `versionCode` (and `versionName`) in `app/build.gradle.kts`
- [ ] Update "What's new" in `play-listing.md`
- [ ] Build `sh gradlew :app:bundleRelease` and keep `app/build/outputs/play/release/mapping.txt`
- [ ] Update Data safety + privacy policy if SDKs, permissions or data flows changed
- [ ] Re-check the All files access video still matches the current UI
- [ ] Internal test → pre-launch report → staged production rollout

## Note

These are practical templates written for this app, not legal advice. Have them
reviewed if you want formal assurance.
