"""Clean 1920x1080 HTML mockups (part 2: SFTP, Settings v1.3.0, Adaptive TV + Mobile)."""

from __future__ import annotations

from ui_screens_1 import BASE_CSS


def render_sftp_html() -> str:
    rows = [
        ("folder", "Movies", "Folder"),
        ("folder", "Music", "Folder"),
        ("video", "Concert_Live_4K.mkv", "1.84 GB  \u00b7  Stream ready"),
        ("audio", "Acoustic_Sessions.flac", "42.6 MB  \u00b7  Stream ready"),
        ("image", "Studio_Panorama.png", "8.4 MB  \u00b7  Preview ready"),
    ]
    row_html = ""
    for i, (kind, name, meta) in enumerate(rows):
        cls = "sftp-row focus-ring" if i == 2 else "sftp-row"
        bg = "background:rgba(20,184,166,0.14);border-color:#14B8A6;" if i == 2 else ""
        icon_svg = {
            "folder": '<path d="M3 7v11a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-7l-2-2H5a2 2 0 0 0-2 2z"/>',
            "video": '<rect x="2" y="4" width="20" height="16" rx="3"/><polygon points="10,9 15,12 10,15" fill="#14B8A6" stroke="none"/>',
            "audio": '<circle cx="8" cy="17" r="2.5"/><circle cx="17" cy="15" r="2.5"/><path d="M10.5 17V7l9-2v10"/>',
            "image": '<rect x="3" y="3" width="18" height="18" rx="3"/><circle cx="8.5" cy="8.5" r="1.5" fill="#DCE6E5" stroke="none"/><path d="M21 15l-5-5L5 21"/>',
        }[kind]
        row_html += f"""
        <div class="{cls}" style="{bg}">
          <svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="{'#14B8A6' if i == 2 else '#DCE6E5'}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">{icon_svg}</svg>
          <div style="flex:1">
            <div style="font-size:23px;font-weight:600;color:#F4FAF9">{name}</div>
            <div style="font-size:17px;color:#96A3B3;margin-top:3px">{meta}</div>
          </div>
          <div class="btn-pill" style="font-size:18px;padding:9px 18px;{'background:#14B8A6;color:#0B1413;border:none;font-weight:700;' if i == 2 else ''}">{'Stream / Open' if kind != 'folder' else 'Open'}</div>
        </div>"""

    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>
{BASE_CSS}
.modal {{
  width: 1740px; height: 940px; margin: auto; background: #191E26;
  border: 1px solid #2A3441; border-radius: 26px; display: flex; flex-direction: column; overflow: hidden;
}}
.m-head {{
  padding: 28px 36px; display: flex; align-items: center; gap: 18px; border-bottom: 1px solid #262F3B;
}}
.m-body {{ padding: 28px 36px; display: flex; flex-direction: column; gap: 16px; flex: 1; }}
.sftp-row {{
  background: #14181F; border: 1px solid #262F3B; border-radius: 16px;
  padding: 20px 24px; display: flex; align-items: center; gap: 20px;
}}
</style></head><body style="display:flex;align-items:center;justify-content:center;background:#0C0F14;">
<div class="modal">
  <div class="m-head">
    <div class="btn-back">&lsaquo; Back</div>
    <div style="flex:1">
      <div style="font-size:30px;font-weight:700;">SFTP Browser</div>
      <div style="font-size:18px;color:#96A3B3;margin-top:3px;">nas.local:22 &middot; /home/media</div>
    </div>
    <div class="btn-pill">Change server</div>
    <div class="btn-pill">Close</div>
  </div>
  <div class="m-body">{row_html}</div>
</div></body></html>"""


def render_settings_html() -> str:
    swatches = ["#5865F2", "#A855F7", "#F43F5E", "#F59E0B", "#10B981", "#14B8A6", "#0EA5E9", "#7C89B8"]
    swatch_html = ""
    for c in swatches:
        sel = c == "#14B8A6"
        ring = "outline:4px solid #14B8A6;outline-offset:4px;" if sel else ""
        check = "&#10003;" if sel else ""
        swatch_html += f'<div style="width:52px;height:52px;border-radius:50%;background:{c};{ring}display:flex;align-items:center;justify-content:center;color:#FFF;font-size:24px;font-weight:800;">{check}</div>'

    def toggle_row(title: str, desc: str, on: bool, focused: bool = False) -> str:
        bg = "background:#1C2B2D;" if focused else "background:#191E26;"
        cls = "t-row focus-ring" if focused else "t-row"
        track = "#14B8A6" if on else "#2C3542"
        knob_pos = "right:4px;" if on else "left:4px;"
        knob_c = "#FFFFFF" if on else "#96A3B3"
        return f"""
        <div class="{cls}" style="{bg}">
          <div style="flex:1"><div style="font-size:23px;font-weight:600;color:#F4FAF9">{title}</div><div style="font-size:18px;color:#96A3B3;margin-top:5px">{desc}</div></div>
          <div style="width:74px;height:40px;border-radius:99px;background:{track};position:relative;flex-shrink:0;">
            <div style="width:32px;height:32px;border-radius:50%;background:{knob_c};position:absolute;top:4px;{knob_pos}"></div>
          </div>
        </div>"""

    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>
{BASE_CSS}
.sec-h {{ font-size: 22px; font-weight: 600; color: #C2CDD8; margin: 18px 0 10px 4px; }}
.grp {{
  background: #191E26; border: 1px solid #28313D; border-radius: 18px;
  padding: 22px 26px; display: flex; flex-direction: column; gap: 14px; margin-bottom: 10px;
}}
.t-row {{
  border: 1px solid #28313D; border-radius: 18px; padding: 22px 26px;
  display: flex; align-items: center; gap: 20px; margin-bottom: 10px;
}}
</style></head><body><div class="screen">
  <div class="topbar"><div class="btn-back">&lsaquo; Back</div><div style="font-size:32px;font-weight:700;">Settings</div></div>
  <div class="sec-h" style="margin-top:0;">Appearance</div>
  <div class="grp">
    <div style="display:flex;align-items:center;justify-content:space-between;">
      <div><div style="font-size:23px;font-weight:600;">Theme &amp; Accent colour</div><div style="font-size:18px;color:#96A3B3;margin-top:4px;">Default Teal theme &middot; Dark, Light &amp; 44 languages</div></div>
      <div style="display:flex;gap:14px;">{swatch_html}</div>
    </div>
  </div>
  <div class="sec-h">Performance</div>
  {toggle_row("Simple UI", "Fewer animations and effects \u2014 smoother on older TVs", False)}
  {toggle_row("Morphing focus ring", "Smoothly glide the focus outline from one item to the next", True, focused=True)}
  <div class="sec-h">Network</div>
  {toggle_row("Skip checksum verification", "Faster transfers on trusted local networks (works independently)", True)}
  {toggle_row("Auto-accept transfers", "Automatically accept incoming files when storage space is available", False)}
</div></body></html>"""


def render_adaptive_mobile_html() -> str:
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>
{BASE_CSS}
.wrap {{
  width: 1920px; height: 1080px; background: #0E1216;
  display: flex; align-items: center; justify-content: center; gap: 56px; padding: 48px 72px;
}}
.tablet-card {{
  width: 1120px; height: 920px; background: #101318; border: 2px solid #2A3441; border-radius: 28px;
  display: flex; flex-direction: column; overflow: hidden; box-shadow: 0 28px 60px rgba(0,0,0,0.65);
}}
.phone-card {{
  width: 470px; height: 920px; background: #101318; border: 2px solid #2A3441; border-radius: 38px;
  display: flex; flex-direction: column; overflow: hidden; box-shadow: 0 28px 60px rgba(0,0,0,0.65);
}}
.p-bar {{ padding: 24px 22px 16px; display: flex; align-items: center; gap: 12px; border-bottom: 1px solid #232B36; }}
.icon-sq {{
  width: 44px; height: 44px; border-radius: 12px; background: #191E26; border: 1px solid #2A3441;
  display: flex; align-items: center; justify-content: center; position: relative; flex-shrink: 0;
}}
.p-body {{ flex: 1; padding: 20px; display: flex; flex-direction: column; gap: 14px; }}
.b-nav {{
  background: #171B22; border-top: 1px solid #252E3A; padding: 10px 16px 14px;
  display: flex; justify-content: space-around; align-items: center;
}}
.b-item {{ display: flex; flex-direction: column; align-items: center; gap: 5px; font-size: 15px; font-weight: 600; color: #96A3B3; }}
.b-pill {{ padding: 6px 22px; border-radius: 99px; }}
.warn-card {{
  background: #1B2026; border: 2px solid #F59E0B; border-radius: 20px; padding: 24px;
  display: flex; flex-direction: column; gap: 12px;
}}
</style></head><body><div class="wrap">
  <div class="phone-card">
    <div class="p-bar">
      <div class="icon-sq"><svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#F4FAF9" stroke-width="2.4" stroke-linecap="round"><polyline points="15 18 9 12 15 6"/></svg></div>
      <div style="font-size:24px;font-weight:700;flex:1;">File Manager</div>
      <div class="icon-sq"><svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#DCE6E5" stroke-width="2.2"><circle cx="11" cy="11" r="7"/><line x1="16.5" y1="16.5" x2="21" y2="21"/></svg></div>
      <div class="icon-sq" style="width:auto;padding:0 12px;gap:6px;"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#DCE6E5" stroke-width="2.2"><polyline points="3 6 5 6 21 6"/><path d="M8 6V4h8v2"/><path d="M19 6l-1 14H6L5 6"/></svg><span style="font-size:15px;font-weight:700;">2</span></div>
    </div>
    <div class="p-body">
      <div class="card" style="padding:20px;display:flex;align-items:center;gap:16px;">
        <svg width="76" height="76" viewBox="0 0 76 76"><circle cx="38" cy="38" r="29" fill="none" stroke="#262E3A" stroke-width="8"/><circle cx="38" cy="38" r="29" fill="none" stroke="#14B8A6" stroke-width="8" stroke-linecap="round" stroke-dasharray="70 182" transform="rotate(-90 38 38)"/><text x="38" y="43" text-anchor="middle" fill="#F4FAF9" font-size="16" font-weight="700">38%</text></svg>
        <div><div style="font-size:16px;color:#96A3B3;">Device storage</div><div style="font-size:24px;font-weight:700;">18.42 GB free</div></div>
      </div>
      <div class="warn-card">
        <div style="font-size:16px;font-weight:700;color:#F59E0B;">Incoming Transfer &middot; Pixel 8</div>
        <div style="font-size:22px;font-weight:700;">Movie_Archive.mkv (4.20 GB)</div>
        <div style="font-size:16px;font-weight:600;color:#F59E0B;">Not enough storage space &mdash; needs 4.20 GB, only 1.85 GB free</div>
        <div style="display:flex;gap:10px;margin-top:4px;">
          <div class="btn-pill" style="padding:10px 18px;font-size:17px;">Accept</div>
          <div class="danger-btn" style="background:#EF4444;color:#FFF;padding:10px 20px;border-radius:12px;font-size:17px;font-weight:700;">Reject</div>
        </div>
      </div>
      <div class="card" style="padding:18px 20px;">
        <div style="font-size:18px;font-weight:600;">AI assistant integration</div>
        <div style="font-size:15px;color:#96A3B3;margin-top:4px;">Lets your device&rsquo;s assistant control receiving on your behalf.</div>
      </div>
    </div>
    <div class="b-nav">
      <div class="b-item" style="color:#F4FAF9;"><div class="b-pill" style="background:rgba(20,184,166,0.18);"><svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="#14B8A6" stroke-width="2.2"><path d="M3 10.5L12 3l9 7.5"/><path d="M5 9.5V20h14V9.5"/></svg></div><span>Home</span></div>
      <div class="b-item"><div class="b-pill"><svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="#96A3B3" stroke-width="2.2"><path d="M3 7v11a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-7l-2-2H5a2 2 0 0 0-2 2z"/></svg></div><span>Files</span></div>
      <div class="b-item"><div class="b-pill"><svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="#96A3B3" stroke-width="2.2"><circle cx="12" cy="12" r="3"/><circle cx="12" cy="12" r="8"/></svg></div><span>Settings</span></div>
    </div>
  </div>
  <div class="tablet-card">
    <div class="p-bar" style="padding:26px 34px;">
      <svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="#14B8A6" stroke-width="2"><circle cx="12" cy="12" r="8"/><circle cx="12" cy="12" r="3" fill="#14B8A6"/></svg>
      <div style="font-size:25px;font-weight:700;margin-right:18px;">LocalSend Plus</div>
      <div style="background:rgba(20,184,166,0.18);color:#F4FAF9;padding:10px 20px;border-radius:99px;font-size:19px;font-weight:700;">Home</div>
      <div style="color:#96A3B3;padding:10px 18px;font-size:19px;">Files</div>
      <div style="color:#96A3B3;padding:10px 18px;font-size:19px;">Settings</div>
      <div style="flex:1"></div>
      <div style="color:#10B981;font-size:18px;font-weight:600;">&#9679; Pixel Tablet</div>
    </div>
    <div style="padding:36px;display:flex;flex-direction:column;gap:24px;flex:1;">
      <div style="display:grid;grid-template-columns:1fr 1fr;gap:22px;height:250px;">
        <div style="background:#14B8A6;border-radius:22px;padding:30px;color:#0B1413;display:flex;flex-direction:column;justify-content:flex-end;">
          <svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="#0B1413" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round" style="margin-bottom:14px;"><line x1="7" y1="17" x2="17" y2="7"/><polyline points="8 7 17 7 17 16"/></svg>
          <div style="font-size:34px;font-weight:800;">Send Files</div>
          <div style="font-size:19px;margin-top:6px;">Fast LAN streaming with 256 KB buffers &amp; multi-file concurrency</div>
        </div>
        <div class="card" style="padding:30px;display:flex;flex-direction:column;justify-content:center;gap:10px;">
          <div style="font-size:21px;font-weight:700;color:#10B981;">&#9679; Receiving On</div>
          <div style="font-size:28px;font-weight:700;">Pixel Tablet</div>
          <div style="font-size:18px;color:#96A3B3;">Port 53317 &middot; Private Wi-Fi &middot; SHA-256 verified</div>
        </div>
      </div>
      <div class="card" style="padding:26px 30px;display:flex;align-items:center;justify-content:space-between;">
        <div><div style="font-size:24px;font-weight:700;">Clean, Responsive UI Anywhere</div><div style="font-size:18px;color:#96A3B3;margin-top:4px;">Scales smoothly from phones and tablets to Android TV remotes</div></div>
        <div class="btn-teal">Private &amp; Offline</div>
      </div>
    </div>
  </div>
</div></body></html>"""
