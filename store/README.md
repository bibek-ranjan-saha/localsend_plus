# LocalSend Plus — store & legal content

Everything needed for the Play Store listing and the legal pages. Nothing in this
folder is compiled into the app — it is content you paste into Play Console or host
online.

## Files

| File | What it is | Where it goes |
|---|---|---|
| `privacy-policy.md` | Full privacy policy (source of truth) | — |
| `privacy-policy.html` | Same policy, styled and ready to host | Host it, then paste the public URL into Play Console → App content → Privacy policy, and into the store listing |
| `index.html` | Detailed public landing page with SEO metadata, LocalSend compatibility details, and feature overview | Host as the website homepage; link it from the store listing |
| `terms-and-conditions.md` | Terms & Conditions | — |
| `terms-and-conditions.html` | Same, styled and ready to host | Host alongside the privacy policy (optional for Play, good for users) |
| `play-listing.md` | App name, short/full description, What's new, category, tags, asset checklist | Play Console → Grow → Store presence |
| `play-console-answers.md` | Copy-paste answers for every "App content" questionnaire and declaration | Play Console → Policy and programmes → App content |
| `listings/` | The store listing translated into all 43 app languages (generated — see `listings/README.md`) | Play Console → Main store listing → Manage translations |
| `replace-placeholders.py` | Fills in your name/email/jurisdiction across the docs | Run once after editing it |
| `README.md` | This file | — |

The in-app legal texts (Settings → About) are short summaries that match these
documents.

## 1. Replace the placeholders

Three placeholders appear across the files:

- `[[DEVELOPER_NAME]]` — your name or company as shown publicly
- `[[CONTACT_EMAIL]]` — a public support email (Play requires one for the listing and the policy)
- `[[JURISDICTION]]` — the country whose laws govern the Terms (e.g. `India`)

Edit the values at the top of `replace-placeholders.py`, then run it from this folder:

```powershell
python replace-placeholders.py
```

## 2. Host the privacy policy (GitHub Pages — free)

Play requires a publicly reachable, non-editable URL (a normal web page, not a PDF
download, no login).

1. Create a public GitHub repository, e.g. `localsend-plus-legal`.
2. Copy `index.html`, `privacy-policy.html`, and `terms-and-conditions.html` into it.
3. Commit and push.
4. Repo → **Settings → Pages** → *Build and deployment* → Source: **Deploy from a branch**
   → Branch: `main`, folder `/ (root)` → Save.
5. After about a minute the pages are live:
    - `https://<username>.github.io/<repo>/` (detailed landing page)
    - `https://<username>.github.io/<repo>/privacy-policy.html`
   - `https://<username>.github.io/<repo>/terms-and-conditions.html`
6. Paste the privacy URL into Play Console (store listing + App content → Privacy policy).

Other free options: Netlify Drop, Cloudflare Pages, GitLab Pages.

## 3. Fill in Play Console

Work through `play-console-answers.md` section by section. It includes the two forms
that need extra text for this app:

- **All files access** declaration (the app is a file manager — required, otherwise
  the release is rejected)
- **Foreground service** justification (`connectedDevice`)

## 4. Assets checklist

- App icon 512×512 PNG (32-bit, no transparency)
- Feature graphic 1024×500 PNG
- TV banner 320×180 PNG (**required** for the Android TV form factor)
- TV screenshots: several at 1920×1080
- (Optional) promo video link

## Note

These are practical templates written for this app, not legal advice. Have them
reviewed if you want formal assurance.
