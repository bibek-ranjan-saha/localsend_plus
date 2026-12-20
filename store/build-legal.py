#!/usr/bin/env python3
"""Render store/privacy-policy.md and terms-and-conditions.md to styled HTML.

Keeps the Markdown source of truth and the pages you host in sync.

    python3 -m pip install --user markdown
    python3 store/build-legal.py

Both pages are plain, static, login-free HTML — the format Play requires for a
privacy policy URL. No analytics or external scripts are included.
"""

from __future__ import annotations

import html
import pathlib
import re

import markdown

HERE = pathlib.Path(__file__).resolve().parent

STYLE = """
:root { color-scheme: light dark; }
* { box-sizing: border-box; }
body {
  margin: 0; padding: 48px 20px 80px;
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
  font-size: 16px; line-height: 1.65; color: #1f2328; background: #ffffff;
}
main { max-width: 780px; margin: 0 auto; }
h1 { font-size: 1.9rem; line-height: 1.25; margin: 0 0 0.6em; }
h2 { font-size: 1.25rem; margin: 2em 0 0.5em; padding-top: 1em; border-top: 1px solid #e6e8eb; }
h3 { font-size: 1.05rem; margin: 1.6em 0 0.4em; }
p { margin: 0.6em 0; }
ul, ol { margin: 0.6em 0; padding-left: 1.5em; }
li { margin: 0.25em 0; }
strong { font-weight: 650; }
a { color: #0b57d0; }
blockquote {
  margin: 1.2em 0; padding: 0.9em 1.1em;
  background: #f3f6fc; border-left: 4px solid #0b57d0; border-radius: 6px;
}
blockquote p { margin: 0; }
table { width: 100%; border-collapse: collapse; margin: 1em 0; font-size: 0.95rem; }
th, td { border: 1px solid #d8dce1; padding: 8px 10px; text-align: left; vertical-align: top; }
th { background: #f3f5f7; font-weight: 650; }
.legal-nav { margin: 0 0 2em; font-size: 0.95rem; }
.legal-nav a { margin-right: 12px; }
@media (prefers-color-scheme: dark) {
  body { color: #e6e6e6; background: #101418; }
  h2 { border-top-color: #2a3138; }
  a { color: #8ab4f8; }
  blockquote { background: #17202b; border-left-color: #8ab4f8; }
  th, td { border-color: #333b44; }
  th { background: #1a2129; }
}
@media print { body { padding: 0; } .legal-nav { display: none; } }
""".strip()

PAGES = [
    {
        "source": "privacy-policy.md",
        "output": "privacy-policy.html",
        "title": "LocalSend Plus Privacy Policy | Android and Android TV",
        "description": (
            "Privacy policy for LocalSend Plus, a LocalSend-compatible file sharing app for "
            "Android and Android TV. Learn how LocalSend transfers, SFTP, Finder access and "
            "Firebase analytics and diagnostics handle data."
        ),
        "keywords": (
            "LocalSend Plus privacy policy, LocalSend Android TV, Android TV file transfer, "
            "local network file sharing privacy, SFTP client privacy"
        ),
        "schema_type": "PrivacyPolicy",
        "nav": '<a href="index.html">About LocalSend Plus</a><a href="terms-and-conditions.html">Terms &amp; Conditions</a>',
    },
    {
        "source": "terms-and-conditions.md",
        "output": "terms-and-conditions.html",
        "title": "LocalSend Plus Terms & Conditions | Android TV App",
        "description": (
            "Terms and conditions for LocalSend Plus, the LocalSend-compatible Android TV "
            "file sharing app."
        ),
        "keywords": "LocalSend Plus terms, Android TV file sharing app terms, LocalSend compatible app",
        "schema_type": "WebPage",
        "nav": '<a href="index.html">About LocalSend Plus</a><a href="privacy-policy.html">Privacy Policy</a>',
    },
]


def render(page: dict) -> str:
    md_text = (HERE / page["source"]).read_text(encoding="utf-8")
    body = markdown.markdown(
        md_text,
        extensions=["tables", "sane_lists"],
        output_format="html5",
    )
    # The Markdown starts with its own H1; keep the nav above the article.
    schema = {
        "@context": "https://schema.org",
        "@type": page["schema_type"],
        "name": page["title"],
        "inLanguage": "en",
        "description": page["description"],
    }
    import json

    return f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{html.escape(page["title"])}</title>
<meta name="description" content="{html.escape(page["description"])}">
<meta name="keywords" content="{html.escape(page["keywords"])}">
<meta name="robots" content="index,follow">
<meta name="theme-color" content="#101418">
<meta property="og:type" content="website">
<meta property="og:title" content="{html.escape(page["title"])}">
<meta property="og:description" content="{html.escape(page["description"])}">
<meta property="og:site_name" content="LocalSend Plus">
<meta property="og:image" content="assets/feature-graphic-1024x500.png">
<meta property="og:image:width" content="1024">
<meta property="og:image:height" content="500">
<meta name="twitter:card" content="summary_large_image">
<meta name="twitter:title" content="{html.escape(page["title"])}">
<meta name="twitter:description" content="{html.escape(page["description"])}">
<meta name="twitter:image" content="assets/feature-graphic-1024x500.png">
<meta name="application-name" content="LocalSend Plus">
<script type="application/ld+json">
{json.dumps(schema, indent=2)}
</script>
<style>
{STYLE}
</style>
</head>
<body>
<main>
<nav class="legal-nav">{page["nav"]}</nav>
{body}
</main>
</body>
</html>
"""


def main() -> None:
    for page in PAGES:
        out = render(page)
        (HERE / page["output"]).write_text(out, encoding="utf-8")
        print("wrote", page["output"])


if __name__ == "__main__":
    main()
