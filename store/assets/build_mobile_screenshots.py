#!/usr/bin/env python3
"""Render v1.3.0 Play Console mobile screenshots (1080x1920 raw + marketing set)."""

from __future__ import annotations

import pathlib
import shutil
import subprocess
import tempfile

from mobile_screens import (
    render_mobile_file_manager,
    render_mobile_home,
    render_mobile_progress,
    render_mobile_receive,
)
from mobile_screens_2 import (
    render_mobile_media_player,
    render_mobile_send_picker,
    render_mobile_settings,
    render_mobile_sftp,
)

HERE = pathlib.Path(__file__).resolve().parent
RAW = HERE / "screenshots-mobile" / "raw"
SHOTS = HERE / "screenshots-mobile"
PLAY = HERE / "play-console-mobile"
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
EARTH_SRC = pathlib.Path(
    "/Users/bibeksaha/.gemini/antigravity/brain/5264fd97-1792-450b-be0d-c4421b770b62/"
    ".user_uploaded/media_1797080049957_cbd577f2.jpg"
)

SLIDES = [
    (
        "01-home.png",
        "01-home.png",
        "WORKS WITH LOCALSEND",
        "Send &amp; receive<br/>over Wi-Fi",
        "Share files seamlessly with phones, PCs and Android TVs running classic LocalSend.",
        ["LocalSend Compatible", "No Cloud Needed"],
    ),
    (
        "02-receive.png",
        "02-receive.png",
        "SAFE &amp; SIMPLE",
        "Checks space<br/>before saving",
        "Warns you automatically when phone storage is low before saving large files.",
        ["Space Warning", "Auto-Accept"],
    ),
    (
        "03-progress.png",
        "03-progress.png",
        "LIVE PROGRESS",
        "Track transfers<br/>at a glance",
        "See live progress, steady transfer speed and time remaining as files arrive.",
        ["Live Speed", "Time Remaining"],
    ),
    (
        "04-file-manager.png",
        "04-file-manager.png",
        "FILE MANAGER &amp; BIN",
        "Organize files<br/>&amp; recover deletes",
        "Browse media categories, recent files and storage, or restore items from the Recycle Bin.",
        ["Storage Overview", "Recycle Bin"],
    ),
    (
        "05-media-player.png",
        "05-media-player.png",
        "BUILT-IN PLAYER",
        "Watch videos<br/>&amp; photos easily",
        "Starts paused with &minus;10s/+10s skip, seek preview, Volume Boost, Share and Delete.",
        ["&minus;10s / +10s Skip", "Vol Boost"],
    ),
    (
        "06-sftp.png",
        "06-sftp.png",
        "HOME SERVERS",
        "Stream directly<br/>from your NAS",
        "Browse home folders and watch movies without filling your phone storage.",
        ["Direct Play", "Private Network"],
    ),
    (
        "07-settings.png",
        "07-settings.png",
        "BUILT FOR PHONES",
        "Tailored touch<br/>controls &amp; themes",
        "Teal theme, 8 accent colours, 44 languages, Quick Tile and Mac Finder access.",
        ["8 Accent Colours", "Quick Tile"],
    ),
    (
        "08-send-picker.png",
        "08-send-picker.png",
        "INSTANT SHARING",
        "Pick files &amp; send<br/>in seconds",
        "Choose photos, videos or folders and send straight to any nearby device over Wi-Fi.",
        ["Multi-File", "Fast Sharing"],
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
            "--window-size=1080,1920",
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


def build_slide_html(raw_uri: str, eyebrow: str, headline: str, body: str, pills: list[str], icon_uri: str) -> str:
    pill_html = "".join(f'<span class="pill">{p}</span>' for p in pills)
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>
* {{ box-sizing: border-box; margin: 0; padding: 0; }}
body {{
  width: 1080px; height: 1920px; overflow: hidden;
  background: radial-gradient(circle at 50% 62%, rgba(20,184,166,0.18), transparent 48%),
              linear-gradient(180deg, #0D1417 0%, #06080A 100%);
  color: #F4FAF9;
  font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", "Helvetica Neue", sans-serif;
  display: flex; flex-direction: column; align-items: center; padding: 54px 72px 46px; gap: 32px;
}}
.top {{ width: 100%; display: flex; flex-direction: column; align-items: center; text-align: center; gap: 16px; }}
.brand {{ display: flex; align-items: center; gap: 14px; }}
.brand img {{ width: 42px; height: 42px; border-radius: 10px; }}
.brand span {{ font-size: 25px; font-weight: 700; color: #DCE6E5; }}
.eyebrow {{ font-size: 18px; font-weight: 700; letter-spacing: 3.2px; color: #18E6C5; margin-top: 2px; }}
.headline {{ font-size: 58px; font-weight: 800; line-height: 1.08; letter-spacing: -1.1px; }}
.body {{ font-size: 25px; line-height: 1.4; color: #9FB2B2; max-width: 780px; }}
.pills {{ display: flex; gap: 12px; justify-content: center; flex-wrap: wrap; }}
.pill {{
  background: rgba(20,184,166,0.12); border: 1px solid rgba(20,184,166,0.34);
  color: #B7F4EB; padding: 8px 18px; border-radius: 99px; font-size: 18px; font-weight: 600;
}}
.phone-frame {{
  flex: 1; min-height: 0; aspect-ratio: 9 / 16; border-radius: 48px; overflow: hidden;
  border: 3px solid #2A383A; box-shadow: 0 32px 84px rgba(0,0,0,0.82); background: #0B0E12;
}}
.phone-frame img {{ width: 100%; height: 100%; object-fit: cover; display: block; }}
</style></head><body>
  <div class="top">
    <div class="brand"><img src="{icon_uri}"/><span>LocalSend Plus</span></div>
    <div class="eyebrow">{eyebrow}</div>
    <div class="headline">{headline}</div>
    <div class="body">{body}</div>
    <div class="pills">{pill_html}</div>
  </div>
  <div class="phone-frame"><img src="{raw_uri}"/></div>
</body></html>"""


def main() -> None:
    SHOTS.mkdir(parents=True, exist_ok=True)
    RAW.mkdir(parents=True, exist_ok=True)
    PLAY.mkdir(parents=True, exist_ok=True)
    icon_uri = (HERE / "brand" / "app-icon-512.png").as_uri()
    earth_uri = EARTH_SRC.as_uri() if EARTH_SRC.exists() else (HERE / "screenshots" / "raw" / "04-file-manager.png").as_uri()

    raw_builders = [
        ("01-home.png", render_mobile_home(icon_uri)),
        ("02-receive.png", render_mobile_receive(icon_uri)),
        ("03-progress.png", render_mobile_progress(icon_uri)),
        ("04-file-manager.png", render_mobile_file_manager(earth_uri)),
        ("05-media-player.png", render_mobile_media_player(earth_uri)),
        ("06-sftp.png", render_mobile_sftp()),
        ("07-settings.png", render_mobile_settings()),
        ("08-send-picker.png", render_mobile_send_picker()),
    ]
    with tempfile.TemporaryDirectory() as tmp:
        work = pathlib.Path(tmp)
        for fname, html in raw_builders:
            render_chrome(html, RAW / fname, work)
        for out_name, raw_name, eyebrow, headline, body, pills in SLIDES:
            html = build_slide_html((RAW / raw_name).as_uri(), eyebrow, headline, body, pills, icon_uri)
            render_chrome(html, SHOTS / out_name, work)
            print("rendered mobile", out_name)

    for idx, clean_name in enumerate(["01-home.png", "02-incoming-transfer.png", "03-live-progress.png", "04-file-manager.png", "05-media-player.png"]):
        shutil.copy2(RAW / raw_builders[idx][0], PLAY / clean_name)
    print("updated play-console-mobile clean captures")


if __name__ == "__main__":
    main()
