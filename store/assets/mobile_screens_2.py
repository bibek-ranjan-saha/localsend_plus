"""Pure 1080x1920 portrait HTML mockups part 2 (Player, SFTP, Settings, Send Picker)."""

from __future__ import annotations

from mobile_screens import MOBILE_CSS, bottom_nav


def render_mobile_media_player(earth_thumb_uri: str) -> str:
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>
{MOBILE_CSS}
body {{ background: #000000; }}
.player {{ position: relative; width: 1080px; height: 1920px; background: #000000; display: flex; flex-direction: column; justify-content: center; }}
.frame {{ width: 1080px; height: 900px; object-fit: cover; object-position: center 40%; clip-path: inset(14% 6% 31% 6%); }}
.top-bar {{ position: absolute; top: 0; left: 0; right: 0; padding: 54px 42px 28px; background: rgba(0,0,0,0.82); display: flex; flex-direction: column; gap: 22px; }}
.chips {{ display: flex; gap: 12px; flex-wrap: wrap; }}
.chip {{ background: rgba(255,255,255,0.16); color: #FFF; padding: 13px 22px; border-radius: 14px; font-size: 22px; font-weight: 600; }}
.bottom-bar {{ position: absolute; bottom: 0; left: 0; right: 0; padding: 36px 46px 68px; background: rgba(0,0,0,0.84); display: flex; flex-direction: column; gap: 26px; }}
.thumb-pop {{ position: absolute; left: 320px; bottom: 320px; width: 290px; background: rgba(14,18,22,0.96); border: 2px solid #2A323E; border-radius: 18px; padding: 12px 12px 14px; display: flex; flex-direction: column; align-items: center; gap: 8px; z-index: 5; }}
</style></head><body><div class="player">
  <img class="frame" src="{earth_thumb_uri}"/>
  <div class="top-bar">
    <div style="display:flex;align-items:center;justify-content:space-between;gap:16px;">
      <div><div style="font-size:32px;font-weight:700;">Earth_4K_Sample.mp4</div><div style="font-size:22px;color:rgba(255,255,255,0.68);margin-top:4px;">48.2 MB &middot; Paused</div></div>
      <div class="chip">Close</div>
    </div>
    <div class="chips">
      <div class="chip" style="background:#14B8A6;color:#0B1413;font-weight:700;">Vol boost: on</div>
      <div class="chip">Open with</div>
      <div class="chip">Share</div>
      <div class="chip" style="background:#EF4444;">Delete</div>
    </div>
  </div>
  <div class="thumb-pop">
    <div style="width:264px;height:148px;border-radius:12px;background:#141920;display:flex;align-items:center;justify-content:center;">
      <svg width="52" height="52" viewBox="0 0 44 44">
        <circle cx="22" cy="22" r="17" fill="none" stroke="rgba(255,255,255,0.2)" stroke-width="4.5"/>
        <path d="M 22 5 A 17 17 0 0 1 38 16" fill="none" stroke="#14B8A6" stroke-width="4.5" stroke-linecap="round"/>
      </svg>
    </div>
    <div style="font-size:22px;font-weight:700;color:#F4FAF9;">01:12</div>
  </div>
  <div class="bottom-bar">
    <div style="width:100%;height:12px;background:rgba(255,255,255,0.22);border-radius:99px;position:relative;">
      <div style="width:36%;height:100%;background:#14B8A6;border-radius:99px;position:relative;">
        <div style="position:absolute;right:-12px;top:-7px;width:26px;height:26px;border-radius:50%;background:#FFF;"></div>
      </div>
    </div>
    <div style="display:flex;justify-content:space-between;font-size:22px;color:rgba(255,255,255,0.75);"><span>01:12</span><span>03:30</span></div>
    <div style="display:flex;align-items:center;justify-content:center;gap:42px;">
      <div style="width:88px;height:88px;border-radius:50%;background:rgba(255,255,255,0.16);display:flex;align-items:center;justify-content:center;font-size:24px;font-weight:700;">&minus;10s</div>
      <div style="width:112px;height:112px;border-radius:50%;background:#14B8A6;display:flex;align-items:center;justify-content:center;"><svg width="42" height="42" viewBox="0 0 24 24"><polygon points="6,4 20,12 6,20" fill="#0B1413"/></svg></div>
      <div style="width:88px;height:88px;border-radius:50%;background:rgba(255,255,255,0.16);display:flex;align-items:center;justify-content:center;font-size:24px;font-weight:700;">+10s</div>
    </div>
  </div>
</div></body></html>"""


def render_mobile_sftp() -> str:
    rows = [
        ("folder", "Movies", "Folder"),
        ("folder", "Music", "Folder"),
        ("folder", "Family Photos", "Folder"),
        ("video", "Concert_Live_4K.mkv", "1.84 GB · Ready to play"),
        ("audio", "Acoustic_Sessions.flac", "42.6 MB · Ready to play"),
        ("image", "Studio_Panorama.png", "8.4 MB · Preview"),
    ]
    body = ""
    for i, (kind, name, meta) in enumerate(rows):
        hl = i == 3
        icon = {
            "folder": '<path d="M3 7v11a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-7l-2-2H5a2 2 0 0 0-2 2z"/>',
            "video": '<rect x="2" y="4" width="20" height="16" rx="3"/><polygon points="10,9 15,12 10,15" fill="#14B8A6" stroke="none"/>',
            "audio": '<circle cx="8" cy="17" r="2.5"/><circle cx="17" cy="15" r="2.5"/><path d="M10.5 17V7l9-2v10"/>',
            "image": '<rect x="3" y="3" width="18" height="18" rx="3"/><circle cx="8.5" cy="8.5" r="1.5" fill="#DCE6E5" stroke="none"/><path d="M21 15l-5-5L5 21"/>',
        }[kind]
        cta = "Play" if hl else ("Open" if kind == "folder" else "Open")
        body += f"""
        <div class="card" style="padding:26px 28px;display:flex;align-items:center;gap:20px;{'background:#172728;border-color:#14B8A6;' if hl else ''}">
          <svg width="36" height="36" viewBox="0 0 24 24" fill="none" stroke="{'#14B8A6' if hl else '#DCE6E5'}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">{icon}</svg>
          <div style="flex:1;min-width:0;">
            <div style="font-size:27px;font-weight:700;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">{name}</div>
            <div style="font-size:21px;color:#96A3B3;margin-top:4px;">{meta}</div>
          </div>
          <div class="{'btn-teal' if hl else 'btn-pill'}" style="padding:12px 24px;font-size:22px;">{cta}</div>
        </div>"""
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>{MOBILE_CSS}</style></head><body><div class="screen">
      <div class="content">
        <div class="topbar">
          <div class="btn-sq"><svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="#F4FAF9" stroke-width="2.5" stroke-linecap="round"><polyline points="15 18 9 12 15 6"/></svg></div>
          <div style="flex:1;"><div style="font-size:35px;font-weight:800;">SFTP Browser</div><div style="font-size:21px;color:#96A3B3;margin-top:2px;">nas.local &middot; /home/media</div></div>
          <div class="btn-pill" style="font-size:21px;padding:12px 20px;">Switch</div>
        </div>
        {body}
      </div>
      {bottom_nav("Files")}
    </div></body></html>"""


def render_mobile_settings() -> str:
    swatches = ["#5865F2", "#A855F7", "#F43F5E", "#F59E0B", "#10B981", "#14B8A6", "#0EA5E9", "#7C89B8"]
    dots = "".join(
        f'<div style="width:52px;height:52px;border-radius:50%;background:{c};'
        f'{"outline:4px solid #14B8A6;outline-offset:4px;" if c == "#14B8A6" else ""}'
        f'display:flex;align-items:center;justify-content:center;color:#FFF;font-size:25px;font-weight:800;">'
        f'{"&#10003;" if c == "#14B8A6" else ""}</div>'
        for c in swatches
    )

    def toggle(title: str, desc: str, on: bool) -> str:
        track = "#14B8A6" if on else "#2C3542"
        pos = "right:5px;" if on else "left:5px;"
        kc = "#FFFFFF" if on else "#96A3B3"
        return f"""
        <div class="card" style="padding:26px 28px;display:flex;align-items:center;gap:20px;">
          <div style="flex:1;"><div style="font-size:26px;font-weight:700;">{title}</div><div style="font-size:21px;color:#96A3B3;margin-top:5px;">{desc}</div></div>
          <div style="width:82px;height:46px;border-radius:99px;background:{track};position:relative;flex-shrink:0;">
            <div style="width:36px;height:36px;border-radius:50%;background:{kc};position:absolute;top:5px;{pos}"></div>
          </div>
        </div>"""

    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>{MOBILE_CSS}</style></head><body><div class="screen">
      <div class="content" style="gap:20px;">
        <div class="topbar">
          <div class="btn-sq"><svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="#F4FAF9" stroke-width="2.5" stroke-linecap="round"><polyline points="15 18 9 12 15 6"/></svg></div>
          <div style="font-size:36px;font-weight:800;">Settings</div>
        </div>
        <div class="sec-h">Appearance</div>
        <div class="card" style="padding:26px 28px;display:flex;flex-direction:column;gap:20px;">
          <div><div style="font-size:26px;font-weight:700;">Theme &amp; Accent colour</div><div style="font-size:21px;color:#96A3B3;margin-top:4px;">Default Teal &middot; Dark, Light &amp; 44 languages</div></div>
          <div style="display:flex;justify-content:space-between;">{dots}</div>
        </div>
        <div class="sec-h">Transfers</div>
        {toggle("Skip checksum verification", "Faster transfers on trusted home Wi-Fi", True)}
        {toggle("Auto-accept transfers", "Save incoming files when storage allows", False)}
        <div class="sec-h">Phone &amp; Mac extras</div>
        <div class="card" style="padding:24px 28px;"><div style="font-size:25px;font-weight:700;">Quick Settings Tile</div><div style="font-size:21px;color:#96A3B3;margin-top:4px;">Toggle receiving from your Android notification shade</div></div>
        <div class="card" style="padding:24px 28px;"><div style="font-size:25px;font-weight:700;">Mac Finder Wireless Access</div><div style="font-size:21px;color:#96A3B3;margin-top:4px;">Browse phone files directly from macOS Finder</div></div>
        {toggle("AI assistant integration", "Lets your device's assistant control receiving on your behalf", True)}
      </div>
      {bottom_nav("Settings")}
    </div></body></html>"""


def render_mobile_send_picker() -> str:
    items = [
        ("Vacation_Beach_01.jpg", "4.8 MB · Photo", True),
        ("Kids_Recital_Clip.mp4", "86.4 MB · Video", True),
        ("Boarding_Pass.pdf", "1.1 MB · Document", True),
        ("Receipt_Scan.png", "2.3 MB · Photo", False),
    ]
    rows = "".join(f"""
      <div class="card" style="padding:24px 28px;display:flex;align-items:center;gap:20px;{'background:#172728;border-color:#14B8A6;' if sel else ''}">
        <div style="width:42px;height:42px;border-radius:12px;border:2px solid {'#14B8A6' if sel else '#475569'};background:{'#14B8A6' if sel else 'transparent'};display:flex;align-items:center;justify-content:center;color:#0B1413;font-size:24px;font-weight:800;">{'&#10003;' if sel else ''}</div>
        <div style="flex:1;"><div style="font-size:26px;font-weight:700;">{name}</div><div style="font-size:21px;color:#96A3B3;margin-top:4px;">{meta}</div></div>
      </div>""" for name, meta, sel in items)
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>{MOBILE_CSS}</style></head><body><div class="screen">
      <div class="content">
        <div class="topbar">
          <div class="btn-sq"><svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="#F4FAF9" stroke-width="2.5" stroke-linecap="round"><polyline points="15 18 9 12 15 6"/></svg></div>
          <div style="flex:1;"><div style="font-size:34px;font-weight:800;">Choose files</div><div style="font-size:21px;color:#14B8A6;margin-top:2px;">Sending to Living Room TV</div></div>
          <div class="btn-sq"><svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="#DCE6E5" stroke-width="2.2"><path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"/><path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"/></svg></div>
        </div>
        <div style="display:flex;gap:12px;">
          <div class="btn-teal" style="padding:13px 22px;font-size:22px;">All</div>
          <div class="btn-pill" style="padding:13px 22px;font-size:22px;">Photos</div>
          <div class="btn-pill" style="padding:13px 22px;font-size:22px;">Videos</div>
          <div class="btn-pill" style="padding:13px 22px;font-size:22px;">Folders</div>
        </div>
        {rows}
        <div style="flex:1"></div>
        <div class="btn-teal" style="padding:26px;font-size:30px;border-radius:24px;">Send 3 files (92.3 MB)</div>
      </div>
      {bottom_nav("Home")}
    </div></body></html>"""
