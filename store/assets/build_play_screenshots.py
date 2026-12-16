#!/usr/bin/env python3
"""Render refreshed v1.3.0 Play Console screenshots (raw + marketing set) using Chrome headless."""

from __future__ import annotations

import pathlib
import shutil
import subprocess
import tempfile

from ui_screens_1 import render_file_manager_html, render_media_player_html, render_progress_html
from ui_screens_2 import render_adaptive_mobile_html, render_settings_html, render_sftp_html

HERE = pathlib.Path(__file__).resolve().parent
RAW = HERE / "screenshots" / "raw"
SHOTS = HERE / "screenshots"
PLAY = HERE / "play-console"
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
EARTH_SRC = pathlib.Path(
    "/Users/bibeksaha/.gemini/antigravity/brain/5264fd97-1792-450b-be0d-c4421b770b62/"
    ".user_uploaded/media_1797080049957_cbd577f2.jpg"
)

SLIDES = [
    (
        "01-home.png",
        "01-home-dark.png",
        "WORKS WITH LOCALSEND",
        "Send files<br/>across devices",
        "Compatible with the classic LocalSend app across phones, tablets, PCs and Android TVs over Wi-Fi.",
        ["LocalSend Compatible", "No Cloud Needed", "Auto Discovery"],
    ),
    (
        "02-receive.png",
        "02-incoming.png",
        "SAFE &amp; SIMPLE",
        "Checks space<br/>before you accept",
        "Warns you when storage is low before saving large files, with optional Auto-Accept for trusted devices.",
        ["Space Check", "Auto-Accept", "Fast Mode"],
    ),
    (
        "03-progress.png",
        "03-progress.png",
        "LIVE PROGRESS &amp; SPEED",
        "Watch every<br/>file arrive live",
        "Follow live transfer progress, steady speed and time remaining at a glance for single or multiple files.",
        ["Live Speed", "Time Remaining", "Multi-File"],
    ),
    (
        "04-file-manager.png",
        "04-file-manager.png",
        "FILE MANAGER &amp; BIN",
        "Organize files<br/>&amp; recover deletes",
        "Clear storage overview, simple category filters, recent previews, USB drives and Recycle Bin recovery.",
        ["Storage Overview", "Recycle Bin", "USB Support"],
    ),
    (
        "05-media-player.png",
        "05-media-player.png",
        "BUILT-IN MEDIA PLAYER",
        "Video, audio &amp;<br/>photos built in",
        "Starts safely paused with quick &minus;10s/+10s skip, seek preview, Volume Boost and easy Delete.",
        ["&minus;10s / +10s Skip", "Vol Boost", "Seek Preview"],
    ),
    (
        "06-sftp.png",
        "06-sftp.png",
        "HOME SERVER BROWSER",
        "Watch videos from<br/>home servers",
        "Connect securely to your home server or NAS and play movies, music and photos without filling TV storage.",
        ["Direct Play", "Private Network", "Saves Storage"],
    ),
    (
        "07-customize.png",
        "07-settings.png",
        "TAILORED SETTINGS",
        "Teal theme,<br/>simple controls",
        "8 accent colours, light &amp; dark mode, 44 languages, plus Simple UI for comfortable everyday viewing.",
        ["8 Accent Colours", "44 Languages", "Simple UI"],
    ),
    (
        "08-adaptive.png",
        "08-adaptive.png",
        "TV, TABLET &amp; PHONE",
        "Adapts cleanly<br/>to every screen",
        "Friendly layout on phones, tablets and Android TVs, fully compatible with official LocalSend apps.",
        ["LocalSend Sync", "Phone &amp; TV UI", "Open Source"],
    ),
]


def render_chrome(html: str, out_png: pathlib.Path, work: pathlib.Path) -> None:
    html_file = work / f"{out_png.stem}.html"
    profile_dir = work / "chrome_profile"
    profile_dir.mkdir(exist_ok=True)
    html_file.write_text(html, encoding="utf-8")
    subprocess.run(
        [
            CHROME,
            "--headless",
            "--no-sandbox",
            f"--user-data-dir={profile_dir}",
            "--disable-gpu",
            "--window-size=1920,1080",
            "--force-device-scale-factor=1",
            "--hide-scrollbars",
            "--allow-file-access-from-files",
            f"--screenshot={out_png}",
            html_file.as_uri(),
        ],
        check=True,
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )


def build_slide_html(
    raw_uri: str, eyebrow: str, headline: str, body: str, pills: list[str], icon_uri: str
) -> str:
    pill_html = "".join(f'<span class="pill">{p}</span>' for p in pills)
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>
* {{ box-sizing: border-box; margin: 0; padding: 0; }}
body {{
  width: 1920px; height: 1080px; overflow: hidden;
  background: radial-gradient(circle at 75% 32%, rgba(20,184,166,0.16), transparent 46%),
              radial-gradient(circle at 8% 95%, rgba(14,165,233,0.10), transparent 40%),
              linear-gradient(180deg, #0D1417 0%, #06080A 100%);
  color: #F4FAF9;
  font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", "Helvetica Neue", sans-serif;
  display: flex; align-items: center; padding: 88px 96px 88px 108px; gap: 68px;
}}
.left {{
  width: 560px; height: 904px; display: flex; flex-direction: column; justify-content: space-between;
}}
.brand {{ display: flex; align-items: center; gap: 16px; }}
.brand-icon {{ width: 52px; height: 52px; border-radius: 13px; }}
.brand-name {{ font-size: 28px; font-weight: 700; letter-spacing: -0.3px; }}
.copy {{ display: flex; flex-direction: column; gap: 22px; }}
.eyebrow {{ font-size: 19px; font-weight: 700; letter-spacing: 3.4px; color: #18E6C5; }}
.headline {{ font-size: 62px; font-weight: 800; line-height: 1.12; letter-spacing: -1.1px; }}
.body {{ font-size: 26px; line-height: 1.46; color: #9FB2B2; }}
.pills {{ display: flex; flex-wrap: wrap; gap: 10px; margin-top: 8px; }}
.pill {{
  background: rgba(20,184,166,0.12); border: 1px solid rgba(20,184,166,0.34);
  color: #B7F4EB; padding: 9px 16px; border-radius: 99px; font-size: 18px; font-weight: 600;
}}
.footer {{ font-size: 20px; color: #758888; font-weight: 500; }}
.stage {{
  flex: 1; display: flex; align-items: center; justify-content: flex-end;
}}
.shot-card {{
  width: 1080px; height: 608px; border-radius: 26px; overflow: hidden;
  border: 2px solid #263436;
  box-shadow: 0 36px 90px rgba(0,0,0,0.78), 0 0 0 1px rgba(255,255,255,0.04);
  background: #0B0E12;
}}
.shot-card img {{ width: 100%; height: 100%; object-fit: cover; display: block; }}
</style></head><body>
  <div class="left">
    <div class="brand">
      <img class="brand-icon" src="{icon_uri}"/>
      <span class="brand-name">LocalSend Plus</span>
    </div>
    <div class="copy">
      <div class="eyebrow">{eyebrow}</div>
      <div class="headline">{headline}</div>
      <div class="body">{body}</div>
      <div class="pills">{pill_html}</div>
    </div>
    <div class="footer">Open source &nbsp;&bull;&nbsp; No ads &nbsp;&bull;&nbsp; v1.3.0</div>
  </div>
  <div class="stage">
    <div class="shot-card"><img src="{raw_uri}"/></div>
  </div>
</body></html>"""


def main() -> None:
    SHOTS.mkdir(parents=True, exist_ok=True)
    RAW.mkdir(parents=True, exist_ok=True)
    PLAY.mkdir(parents=True, exist_ok=True)
    icon_uri = (HERE / "brand" / "app-icon-512.png").as_uri()
    earth_uri = EARTH_SRC.as_uri() if EARTH_SRC.exists() else (RAW / "04-file-manager.png").as_uri()

    with tempfile.TemporaryDirectory() as tmp:
        work = pathlib.Path(tmp)
        render_chrome(render_progress_html((RAW / "03-progress.png").as_uri()), RAW / "03-progress.png", work)
        render_chrome(render_file_manager_html(earth_uri), RAW / "04-file-manager.png", work)
        render_chrome(render_media_player_html(earth_uri), RAW / "05-media-player.png", work)
        render_chrome(render_sftp_html(), RAW / "06-sftp.png", work)
        render_chrome(render_settings_html(), RAW / "07-settings.png", work)
        render_chrome(render_adaptive_mobile_html(), RAW / "08-adaptive.png", work)

        for out_name, raw_name, eyebrow, headline, body, pills in SLIDES:
            html = build_slide_html((RAW / raw_name).as_uri(), eyebrow, headline, body, pills, icon_uri)
            render_chrome(html, SHOTS / out_name, work)
            print("rendered", out_name)

    shutil.copy2(RAW / "01-home-dark.png", PLAY / "01-home.png")
    shutil.copy2(RAW / "02-incoming.png", PLAY / "02-incoming-transfer.png")
    shutil.copy2(RAW / "03-progress.png", PLAY / "03-live-progress.png")
    shutil.copy2(RAW / "04-file-manager.png", PLAY / "04-file-manager.png")
    shutil.copy2(RAW / "05-media-player.png", PLAY / "05-media-player.png")
    print("updated play-console clean captures")


if __name__ == "__main__":
    main()
