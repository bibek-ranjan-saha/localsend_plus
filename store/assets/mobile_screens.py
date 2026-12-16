"""Pure 1080x1920 portrait HTML mockups matching v1.3.0 compact mobile UI."""

from __future__ import annotations

MOBILE_CSS = """
* { box-sizing: border-box; margin: 0; padding: 0; }
body {
  width: 1080px; height: 1920px; overflow: hidden;
  background: #101318; color: #F4FAF9;
  font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", "Helvetica Neue", sans-serif;
}
.screen { width: 1080px; height: 1920px; display: flex; flex-direction: column; }
.content { flex: 1; padding: 56px 46px 28px; display: flex; flex-direction: column; gap: 26px; overflow: hidden; }
.topbar { display: flex; align-items: center; gap: 18px; }
.card { background: #191E26; border: 1px solid #28313D; border-radius: 26px; }
.btn-sq {
  width: 68px; height: 68px; border-radius: 18px; background: #191E26; border: 1px solid #2A3441;
  display: flex; align-items: center; justify-content: center; flex-shrink: 0;
}
.btn-pill {
  background: #1B212A; color: #DCE6E5; border: 1px solid #2C3542;
  padding: 16px 28px; border-radius: 18px; font-size: 25px; font-weight: 600; text-align: center;
}
.btn-teal {
  background: #14B8A6; color: #0B1413; border: none;
  padding: 18px 32px; border-radius: 18px; font-size: 26px; font-weight: 700; text-align: center;
}
.btn-red {
  background: #EF4444; color: #FFFFFF; border: none;
  padding: 18px 32px; border-radius: 18px; font-size: 26px; font-weight: 700; text-align: center;
}
.sec-h { font-size: 28px; font-weight: 700; color: #C2CDD8; }
.muted { color: #96A3B3; }
"""


def bottom_nav(active: str = "Home") -> str:
    items = [
        ("Home", '<path d="M3 10.5L12 3l9 7.5"/><path d="M5 9.5V20h14V9.5"/>'),
        ("Files", '<path d="M3 7v11a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-7l-2-2H5a2 2 0 0 0-2 2z"/>'),
        ("Settings", '<circle cx="12" cy="12" r="3"/><path d="M12 2v3m0 14v3M4.9 4.9l2.1 2.1m10 10l2.1 2.1M2 12h3m14 0h3M4.9 19.1l2.1-2.1m10-10l2.1-2.1"/>'),
    ]
    cols = ""
    for name, svg in items:
        sel = name == active
        bg = "background:rgba(20,184,166,0.18);" if sel else ""
        color = "#14B8A6" if sel else "#96A3B3"
        label_c = "#F4FAF9" if sel else "#96A3B3"
        cols += f"""
        <div style="flex:1;display:flex;flex-direction:column;align-items:center;gap:8px;padding:10px 0;">
          <div style="padding:12px 38px;border-radius:99px;{bg}">
            <svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">{svg}</svg>
          </div>
          <span style="font-size:22px;font-weight:{'700' if sel else '500'};color:{label_c};">{name}</span>
        </div>"""
    return f"""<div style="background:#171B22;border-top:1px solid #262E3A;padding:8px 24px 26px;display:flex;">{cols}</div>"""


def brand_row(icon_uri: str, right_badge: str = "") -> str:
    badge = f'<span style="font-size:23px;color:#10B981;font-weight:600;">&#9679; {right_badge}</span>' if right_badge else ""
    return f"""
    <div style="display:flex;align-items:center;gap:18px;padding-bottom:6px;">
      <img src="{icon_uri}" style="width:56px;height:56px;border-radius:14px;"/>
      <div style="font-size:34px;font-weight:800;letter-spacing:-0.4px;flex:1;">LocalSend Plus</div>
      {badge}
    </div>"""


def device_row(name: str, sub: str, icon_svg: str) -> str:
    return f"""
    <div class="card" style="padding:26px 28px;display:flex;align-items:center;gap:22px;">
      <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="#96A3B3" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">{icon_svg}</svg>
      <div style="flex:1;">
        <div style="font-size:28px;font-weight:700;">{name}</div>
        <div style="font-size:22px;color:#96A3B3;margin-top:4px;">{sub}</div>
      </div>
      <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="#64748B" stroke-width="2.2" stroke-linecap="round"><polyline points="9 18 15 12 9 6"/></svg>
    </div>"""


def render_mobile_home(icon_uri: str) -> str:
    tv_svg = '<rect x="2" y="4" width="20" height="14" rx="2"/><line x1="8" y1="21" x2="16" y2="21"/><line x1="12" y1="18" x2="12" y2="21"/>'
    pc_svg = '<rect x="3" y="4" width="18" height="12" rx="2"/><line x1="2" y1="20" x2="22" y2="20"/>'
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>{MOBILE_CSS}</style></head><body><div class="screen">
      <div class="content">
        {brand_row(icon_uri, "Receiving")}
        <div style="background:#14B8A6;border-radius:30px;padding:40px 36px;color:#0B1413;">
          <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="#0B1413" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round" style="margin-bottom:20px;"><line x1="7" y1="17" x2="17" y2="7"/><polyline points="8 7 17 7 17 16"/></svg>
          <div style="font-size:44px;font-weight:800;letter-spacing:-0.6px;">Send Files</div>
          <div style="font-size:25px;margin-top:8px;opacity:0.86;">Pick a nearby device, then choose files to share</div>
        </div>
        <div class="card" style="padding:30px 34px;display:flex;align-items:center;justify-content:space-between;gap:20px;">
          <div>
            <div style="font-size:23px;font-weight:700;color:#10B981;">&#9679; Receiving On</div>
            <div style="font-size:34px;font-weight:700;margin-top:6px;">Pixel 8</div>
            <div style="font-size:22px;color:#96A3B3;margin-top:4px;">2 devices nearby &middot; Same Wi-Fi</div>
          </div>
          <div class="btn-pill" style="font-size:22px;padding:14px 24px;">Turn off</div>
        </div>
        <div class="sec-h" style="margin-top:4px;">Nearby Devices</div>
        {device_row("Living Room TV", "Android TV &middot; LocalSend ready", tv_svg)}
        {device_row("MacBook Pro", "macOS &middot; Classic LocalSend", pc_svg)}
        <div class="sec-h" style="margin-top:4px;">Received files</div>
        <div class="card" style="padding:24px 28px;display:flex;align-items:center;gap:20px;">
          <svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="#14B8A6" stroke-width="2.2"><path d="M3 7v11a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-7l-2-2H5a2 2 0 0 0-2 2z"/></svg>
          <div style="flex:1;"><div style="font-size:26px;font-weight:700;">Sunset_Over_Ocean.jpg</div><div style="font-size:21px;color:#96A3B3;margin-top:3px;">4.8 MB &middot; Open in File Manager</div></div>
        </div>
      </div>
      {bottom_nav("Home")}
    </div></body></html>"""


def render_mobile_receive(icon_uri: str) -> str:
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>{MOBILE_CSS}</style></head><body><div class="screen">
      <div class="content">
        {brand_row(icon_uri, "Receiving")}
        <div style="background:#172222;border:2px solid #14B8A6;border-radius:30px;padding:38px 34px;display:flex;flex-direction:column;gap:22px;">
          <div style="display:flex;align-items:center;justify-content:space-between;">
            <div>
              <div style="font-size:23px;font-weight:700;color:#14B8A6;">Incoming Transfer</div>
              <div style="font-size:40px;font-weight:800;margin-top:6px;">Living Room TV</div>
            </div>
            <svg width="86" height="86" viewBox="0 0 96 96">
              <circle cx="48" cy="48" r="40" fill="#12181E" stroke="#283440" stroke-width="3"/>
              <line x1="48" y1="28" x2="48" y2="54" stroke="#14B8A6" stroke-width="4.5" stroke-linecap="round"/>
              <polyline points="37,44 48,55 59,44" fill="none" stroke="#14B8A6" stroke-width="4.5" stroke-linecap="round" stroke-linejoin="round"/>
              <path d="M32 58v7a5 5 0 0 0 5 5h22a5 5 0 0 0 5-5v-7" fill="none" stroke="#14B8A6" stroke-width="4.5" stroke-linecap="round"/>
            </svg>
          </div>
          <div style="font-size:26px;color:#DCE6E5;font-weight:600;">Movie_Archive_4K.mkv &middot; 4.20 GB</div>
          <div style="background:rgba(245,158,11,0.12);border:2px solid #F59E0B;border-radius:20px;padding:22px 24px;">
            <div style="font-size:24px;font-weight:700;color:#F59E0B;">Not enough storage space</div>
            <div style="font-size:21px;color:#FCD34D;margin-top:6px;line-height:1.4;">This transfer needs 4.20 GB, but only 1.85 GB is free on your phone.</div>
          </div>
          <div style="display:flex;gap:16px;margin-top:6px;">
            <div class="btn-teal" style="flex:1;">Accept anyway</div>
            <div class="btn-red" style="flex:1;">Reject</div>
          </div>
        </div>
        <div class="sec-h" style="margin-top:8px;">Received files</div>
        <div class="card" style="padding:26px 28px;display:flex;align-items:center;justify-content:space-between;">
          <div><div style="font-size:26px;font-weight:700;">Party_Video_Clip.mp4</div><div style="font-size:21px;color:#96A3B3;margin-top:4px;">38.4 MB &middot; Yesterday</div></div>
          <span style="font-size:22px;color:#14B8A6;font-weight:700;">Saved</span>
        </div>
        <div class="card" style="padding:26px 28px;display:flex;align-items:center;justify-content:space-between;">
          <div><div style="font-size:26px;font-weight:700;">Golden_Desert.jpg</div><div style="font-size:21px;color:#96A3B3;margin-top:4px;">2.4 MB &middot; 12 min ago</div></div>
          <span style="font-size:22px;color:#14B8A6;font-weight:700;">Saved</span>
        </div>
      </div>
      {bottom_nav("Home")}
    </div></body></html>"""


def render_mobile_progress(icon_uri: str) -> str:
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>{MOBILE_CSS}</style></head><body><div class="screen">
      <div class="content">
        {brand_row(icon_uri, "Receiving")}
        <div style="background:#14B8A6;border-radius:30px;padding:34px 36px;color:#0B1413;display:flex;align-items:center;gap:22px;">
          <svg width="42" height="42" viewBox="0 0 24 24" fill="none" stroke="#0B1413" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round" style="flex-shrink:0;"><line x1="7" y1="17" x2="17" y2="7"/><polyline points="8 7 17 7 17 16"/></svg>
          <div><div style="font-size:38px;font-weight:800;">Send Files</div><div style="font-size:23px;margin-top:4px;opacity:0.86;">Pick a nearby device, then choose files to share</div></div>
        </div>
        <div class="card" style="padding:36px 32px;display:flex;flex-direction:column;gap:26px;border-color:#2F3D4B;">
          <div style="display:flex;align-items:center;gap:28px;">
            <svg width="118" height="118" viewBox="0 0 128 128" style="flex-shrink:0;">
              <circle cx="64" cy="64" r="54" fill="#14181F" stroke="#2D3644" stroke-width="4"/>
              <path d="M 64 10 A 54 54 0 1 1 20 96" fill="none" stroke="#14B8A6" stroke-width="6" stroke-linecap="round"/>
              <line x1="64" y1="38" x2="64" y2="70" stroke="#14B8A6" stroke-width="5" stroke-linecap="round"/>
              <polyline points="51,58 64,71 77,58" fill="none" stroke="#14B8A6" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"/>
              <path d="M44 74v10a6 6 0 0 0 6 6h28a6 6 0 0 0 6-6V74" fill="none" stroke="#14B8A6" stroke-width="5" stroke-linecap="round"/>
            </svg>
            <div style="flex:1;">
              <div style="font-size:34px;font-weight:700;">Receiving from MacBook</div>
              <div style="font-size:23px;color:#96A3B3;margin-top:6px;">328.4 MB of 512.0 MB</div>
            </div>
            <div style="background:rgba(20,184,166,0.16);color:#14B8A6;border:1px solid rgba(20,184,166,0.4);padding:10px 18px;border-radius:14px;font-size:26px;font-weight:700;">64%</div>
          </div>
          <div style="width:100%;height:18px;background:#262E3A;border-radius:99px;overflow:hidden;">
            <div style="width:64%;height:100%;background:#14B8A6;border-radius:99px;"></div>
          </div>
          <div style="display:flex;justify-content:space-between;font-size:24px;color:#96A3B3;font-variant-numeric:tabular-nums;">
            <span>Speed <b style="color:#F4FAF9;">48.6 MB/s</b></span>
            <span>Expected time <b style="color:#F4FAF9;">4 seconds</b></span>
          </div>
        </div>
        <div class="sec-h" style="margin-top:6px;">Active files</div>
        <div class="card" style="padding:26px 28px;display:flex;justify-content:space-between;align-items:center;">
          <div><div style="font-size:26px;font-weight:700;">Summer_Trip_01.mp4</div><div style="font-size:21px;color:#96A3B3;margin-top:4px;">328.4 MB &middot; Saving safely</div></div>
          <span style="color:#14B8A6;font-size:23px;font-weight:700;">64%</span>
        </div>
        <div class="card" style="padding:26px 28px;display:flex;justify-content:space-between;align-items:center;">
          <div><div style="font-size:26px;font-weight:700;">Summer_Trip_Album.zip</div><div style="font-size:21px;color:#96A3B3;margin-top:4px;">183.6 MB &middot; Queued</div></div>
          <span style="color:#96A3B3;font-size:23px;font-weight:600;">Waiting</span>
        </div>
      </div>
      {bottom_nav("Home")}
    </div></body></html>"""


def render_mobile_file_manager(earth_thumb_uri: str) -> str:
    cats = [
        ("Video", "14 files", '<rect x="2" y="4" width="20" height="16" rx="3"/><polygon points="10,9 15,12 10,15" fill="#DCE6E5" stroke="none"/>'),
        ("Audio", "32 files", '<circle cx="8" cy="17" r="2.5"/><circle cx="17" cy="15" r="2.5"/><path d="M10.5 17V7l9-2v10"/>'),
        ("Image", "128 files", '<rect x="3" y="3" width="18" height="18" rx="3"/><circle cx="8.5" cy="8.5" r="1.5" fill="#DCE6E5" stroke="none"/><path d="M21 15l-5-5L5 21"/>'),
        ("Document", "9 files", '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/>'),
    ]
    cat_html = "".join(f"""
      <div class="card" style="padding:26px;display:flex;flex-direction:column;gap:14px;">
        <svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="#DCE6E5" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">{svg}</svg>
        <div style="font-size:28px;font-weight:700;">{title}</div>
        <div style="font-size:21px;color:#96A3B3;">{count}</div>
      </div>""" for title, count, svg in cats)
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>{MOBILE_CSS}</style></head><body><div class="screen">
      <div class="content">
        <div class="topbar">
          <div class="btn-sq"><svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="#F4FAF9" stroke-width="2.5" stroke-linecap="round"><polyline points="15 18 9 12 15 6"/></svg></div>
          <div style="font-size:36px;font-weight:800;flex:1;">File Manager</div>
          <div class="btn-sq"><svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="#DCE6E5" stroke-width="2.2"><circle cx="11" cy="11" r="7"/><line x1="16.5" y1="16.5" x2="21" y2="21"/></svg></div>
          <div class="btn-sq" style="width:auto;padding:0 22px;gap:10px;"><svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="#DCE6E5" stroke-width="2.2"><polyline points="3 6 5 6 21 6"/><path d="M8 6V4h8v2"/><path d="M19 6l-1 14H6L5 6"/></svg><span style="font-size:24px;font-weight:700;">2</span></div>
        </div>
        <div style="background:#1B2329;border:1px solid rgba(20,184,166,0.4);border-radius:26px;padding:28px 30px;display:flex;align-items:center;gap:24px;">
          <svg width="46" height="46" viewBox="0 0 24 24" fill="none" stroke="#14B8A6" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3v12"/><polyline points="7 10 12 15 17 10"/><path d="M4 19h16"/></svg>
          <div><div style="font-size:31px;font-weight:700;">Received files</div><div style="font-size:22px;color:#96A3B3;margin-top:4px;">12 items &middot; Latest: Vacation_4K.mp4</div></div>
        </div>
        <div class="card" style="padding:26px 30px;display:flex;align-items:center;gap:28px;">
          <svg width="112" height="112" viewBox="0 0 112 112">
            <circle cx="56" cy="56" r="44" fill="none" stroke="#262E3A" stroke-width="11"/>
            <circle cx="56" cy="56" r="44" fill="none" stroke="#14B8A6" stroke-width="11" stroke-linecap="round" stroke-dasharray="105 276" transform="rotate(-90 56 56)"/>
            <text x="56" y="64" text-anchor="middle" fill="#F4FAF9" font-size="25" font-weight="700">38%</text>
          </svg>
          <div>
            <div style="font-size:22px;color:#96A3B3;">Device storage</div>
            <div style="font-size:36px;font-weight:800;margin:4px 0;">78.40 GB free</div>
            <div style="font-size:21px;color:#7C8897;">48.2 GB used of 128 GB</div>
          </div>
        </div>
        <div class="sec-h">Media &amp; files</div>
        <div style="display:grid;grid-template-columns:1fr 1fr;gap:18px;">{cat_html}</div>
        <div class="sec-h">Recently used</div>
        <div class="card" style="padding:22px 26px;display:flex;align-items:center;gap:20px;">
          <img src="{earth_thumb_uri}" style="width:110px;height:66px;border-radius:12px;object-fit:cover;"/>
          <div style="flex:1;"><div style="font-size:25px;font-weight:700;">Earth_4K_Sample.mp4</div><div style="font-size:21px;color:#96A3B3;margin-top:4px;">48.2 MB &middot; 2 min. ago</div></div>
          <span style="background:#212832;border:1px solid #2E3846;padding:6px 14px;border-radius:10px;font-size:19px;">MP4</span>
        </div>
      </div>
      {bottom_nav("Files")}
    </div></body></html>"""
