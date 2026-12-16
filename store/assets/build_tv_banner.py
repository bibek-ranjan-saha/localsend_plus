#!/usr/bin/env python3
"""Render high-contrast 1280x720 Play Console Android TV banner via Chrome headless."""

from __future__ import annotations

import pathlib
import subprocess
import tempfile

HERE = pathlib.Path(__file__).resolve().parent
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
OUT = HERE / "tv-banner-1280x720.png"
PREVIEW = HERE / "tv-banner-320x180-preview.png"


def render_banner_html(icon_uri: str) -> str:
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>
* {{ box-sizing: border-box; margin: 0; padding: 0; }}
body {{
  width: 1280px; height: 720px; overflow: hidden;
  background: radial-gradient(circle at 24% 50%, rgba(20,184,166,0.22), transparent 44%),
              radial-gradient(circle at 82% 18%, rgba(24,230,197,0.11), transparent 38%),
              linear-gradient(135deg, #0E171A 0%, #090E11 55%, #06080A 100%);
  color: #F4FAF9;
  font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", "Helvetica Neue", sans-serif;
  display: flex; align-items: center; justify-content: center;
  position: relative;
}}
.rings {{
  position: absolute; left: 96px; top: 100px; width: 520px; height: 520px; pointer-events: none;
  opacity: 0.55;
}}
.safe {{
  width: 980px; display: flex; align-items: center; gap: 58px; position: relative; z-index: 2;
}}
.icon-wrap {{
  width: 224px; height: 224px; flex-shrink: 0; border-radius: 52px; overflow: hidden;
  background: #242424; border: 2px solid rgba(24,230,197,0.34);
  box-shadow: 0 28px 64px rgba(0,0,0,0.75), 0 0 48px rgba(20,184,166,0.20);
  display: flex; align-items: center; justify-content: center;
}}
.icon-wrap img {{ width: 100%; height: 100%; display: block; }}
.copy {{ display: flex; flex-direction: column; gap: 16px; flex: 1; }}
.eyebrow {{
  font-size: 19px; font-weight: 700; letter-spacing: 3.4px; color: #18E6C5;
}}
.title {{
  font-size: 78px; font-weight: 800; line-height: 1.02; letter-spacing: -1.6px; color: #FFFFFF;
}}
.sub {{
  font-size: 31px; font-weight: 500; line-height: 1.32; color: #BDD0D0;
}}
.pills {{ display: flex; gap: 12px; margin-top: 8px; flex-wrap: wrap; }}
.pill {{
  background: rgba(20,184,166,0.13); border: 1px solid rgba(20,184,166,0.38);
  color: #B7F4EB; padding: 10px 20px; border-radius: 99px; font-size: 20px; font-weight: 600;
}}
</style></head><body>
  <svg class="rings" viewBox="0 0 520 520" fill="none">
    <circle cx="260" cy="260" r="175" stroke="#18E6C5" stroke-opacity="0.16" stroke-width="1.5"/>
    <circle cx="260" cy="260" r="235" stroke="#18E6C5" stroke-opacity="0.10" stroke-width="1.5" stroke-dasharray="10 12"/>
  </svg>
  <div class="safe">
    <div class="icon-wrap"><img src="{icon_uri}"/></div>
    <div class="copy">
      <div class="eyebrow">TV &middot; PHONE &middot; TABLET &middot; PC</div>
      <div class="title">LocalSend Plus</div>
      <div class="sub">Wi-Fi file sharing &amp; built-in media player</div>
      <div class="pills">
        <span class="pill">Works with LocalSend</span>
        <span class="pill">Offline Wi-Fi</span>
        <span class="pill">No Ads</span>
      </div>
    </div>
  </div>
</body></html>"""


def main() -> None:
    icon_uri = (HERE / "brand" / "app-icon-512.png").as_uri()
    with tempfile.TemporaryDirectory() as tmp:
        work = pathlib.Path(tmp)
        html_file = work / "banner.html"
        profile_dir = work / "chrome_profile"
        profile_dir.mkdir()
        html_file.write_text(render_banner_html(icon_uri), encoding="utf-8")
        subprocess.run(
            [
                CHROME,
                "--headless",
                "--no-sandbox",
                f"--user-data-dir={profile_dir}",
                "--disable-gpu",
                "--window-size=1280,720",
                "--force-device-scale-factor=1",
                "--hide-scrollbars",
                "--allow-file-access-from-files",
                f"--screenshot={OUT}",
                html_file.as_uri(),
            ],
            check=True,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
    subprocess.run(["sips", "-z", "180", "320", str(OUT), "--out", str(PREVIEW)], check=True, stdout=subprocess.DEVNULL)
    print("rendered", OUT.name, "and", PREVIEW.name)


if __name__ == "__main__":
    main()
