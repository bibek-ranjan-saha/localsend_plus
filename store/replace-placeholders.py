#!/usr/bin/env python3
"""Replace the [[PLACEHOLDER]] tokens in the store docs with your real details.

Edit the three values below, then run:

    python replace-placeholders.py

Re-run safe: already-replaced files are left untouched.
"""
import pathlib

REPLACEMENTS = {
    "[[DEVELOPER_NAME]]": "Your Name",          # e.g. "Bibek Sharma" or your company
    "[[CONTACT_EMAIL]]": "you@example.com",     # a public support email (required by Play)
    "[[JURISDICTION]]": "India",                # country whose laws govern the Terms
}

here = pathlib.Path(__file__).parent
for f in sorted(here.iterdir()):
    if f.suffix in {".md", ".html"} and f.name != "README.md":
        text = f.read_text(encoding="utf-8")
        new = text
        for token, value in REPLACEMENTS.items():
            new = new.replace(token, value)
        if new != text:
            f.write_text(new, encoding="utf-8")
            print(f"updated {f.name}")
print("done")
