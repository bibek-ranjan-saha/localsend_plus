#!/usr/bin/env python3
"""Replace the remaining legal placeholders with your real details.

Edit the values below, then run from the repository root:

    python3 store/replace-placeholders.py
    python3 store/build-legal.py     # re-render the HTML from the Markdown

Only the pages that are actually published are touched. The how-to documents
(README, PUBLISHING-GUIDE, play-console-answers) intentionally keep the
`[[PLACEHOLDER]]` spelling so the instructions stay readable.
"""
import pathlib

REPLACEMENTS = {
    "[[DEVELOPER_NAME]]": "Bibek Ranjan Saha",   # already applied
    "[[CONTACT_EMAIL]]": "support@example.com",  # REQUIRED: your real public support email
    "[[JURISDICTION]]": "India",                 # country whose laws govern the Terms
}

TARGETS = {
    "privacy-policy.md",
    "privacy-policy.html",
    "terms-and-conditions.md",
    "terms-and-conditions.html",
    "play-listing.md",
}

if "example.com" in REPLACEMENTS["[[CONTACT_EMAIL]]"]:
    raise SystemExit(
        "Edit CONTACT_EMAIL in store/replace-placeholders.py before running: "
        "Play requires a real, monitored support address."
    )

here = pathlib.Path(__file__).parent
for name in sorted(TARGETS):
    path = here / name
    if not path.exists():
        continue
    text = path.read_text(encoding="utf-8")
    new = text
    for token, value in REPLACEMENTS.items():
        new = new.replace(token, value)
    if new != text:
        path.write_text(new, encoding="utf-8")
        print(f"updated {name}")
print("done — run store/build-legal.py to re-render the HTML")
