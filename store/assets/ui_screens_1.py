"""Clean 1920x1080 HTML mockups (part 1: Progress, File Manager, Media Player) matching v1.3.0 UI."""

from __future__ import annotations

BASE_CSS = """
* { box-sizing: border-box; margin: 0; padding: 0; }
body {
  width: 1920px; height: 1080px; overflow: hidden;
  background: #101318; color: #F4FAF9;
  font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", "Helvetica Neue", sans-serif;
}
.screen { width: 1920px; height: 1080px; padding: 54px 86px; display: flex; flex-direction: column; }
.topbar { display: flex; align-items: center; gap: 18px; margin-bottom: 28px; }
.btn-back {
  background: #1B2028; color: #F4FAF9; border: 1px solid #2A313D;
  padding: 13px 24px; border-radius: 14px; font-size: 22px; font-weight: 600;
}
.btn-pill {
  background: #1B2028; color: #DCE6E5; border: 1px solid #2B3340;
  padding: 12px 22px; border-radius: 12px; font-size: 20px; font-weight: 600;
}
.btn-teal {
  background: #14B8A6; color: #0B1413; border: none;
  padding: 13px 26px; border-radius: 12px; font-size: 21px; font-weight: 700;
}
.focus-ring { outline: 4px solid #FFFFFF; outline-offset: 4px; border-radius: 16px; }
.card { background: #191E26; border: 1px solid #28313D; border-radius: 20px; }
.muted { color: #96A3B3; }
"""


def render_progress_html(raw_home_uri: str) -> str:
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>
{BASE_CSS}
.home-bg {{
  position: relative; width: 1920px; height: 1080px;
  background: url('{raw_home_uri}') no-repeat center/cover;
}}
.patch {{
  position: absolute; left: 968px; top: 168px; width: 862px; height: 306px;
  background: #191E26; border: 1px solid #2A3441; border-radius: 24px;
  display: flex; align-items: center; gap: 36px; padding: 34px 42px;
}}
.badge {{
  width: 132px; height: 132px; flex-shrink: 0; display: flex; align-items: center; justify-content: center;
}}
.meta {{ flex: 1; display: flex; flex-direction: column; gap: 14px; }}
.title {{ font-size: 34px; font-weight: 700; color: #F4FAF9; }}
.bar-track {{ width: 100%; height: 14px; border-radius: 99px; background: #262E3A; overflow: hidden; }}
.bar-fill {{ width: 64%; height: 100%; background: #14B8A6; border-radius: 99px; }}
.row {{ display: flex; align-items: center; justify-content: space-between; font-size: 22px; color: #C2CDD8; }}
.pct {{
  background: rgba(20, 184, 166, 0.14); color: #14B8A6; border: 1px solid rgba(20, 184, 166, 0.36);
  padding: 5px 14px; border-radius: 10px; font-weight: 700; font-size: 20px;
}}
.stats {{ font-size: 21px; color: #96A3B3; line-height: 1.48; font-variant-numeric: tabular-nums; }}
.stats b {{ color: #DCE6E5; font-weight: 600; }}
</style></head><body><div class="home-bg">
  <div class="patch">
    <div class="badge">
      <svg width="128" height="128" viewBox="0 0 128 128">
        <circle cx="64" cy="64" r="54" fill="#14181F" stroke="#2D3644" stroke-width="3"/>
        <path d="M 64 10 A 54 54 0 0 1 116 48" fill="none" stroke="#14B8A6" stroke-width="5" stroke-linecap="round"/>
        <line x1="64" y1="38" x2="64" y2="70" stroke="#14B8A6" stroke-width="5" stroke-linecap="round"/>
        <polyline points="51,58 64,71 77,58" fill="none" stroke="#14B8A6" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"/>
        <path d="M 44 74 L 44 84 Q 44 90 50 90 L 78 90 Q 84 90 84 84 L 84 74" fill="none" stroke="#14B8A6" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"/>
      </svg>
    </div>
    <div class="meta">
      <div class="title">Receiving from Pixel 8</div>
      <div class="bar-track"><div class="bar-fill"></div></div>
      <div class="row"><span>328.4 MB of 512.0 MB</span><span class="pct">64%</span></div>
      <div class="stats">Speed &nbsp;<b>48.6 MB per second</b><br/>Expected time &nbsp;<b>4 seconds</b></div>
    </div>
  </div>
</div></body></html>"""


def render_file_manager_html(earth_thumb_uri: str) -> str:
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>
{BASE_CSS}
.header-title {{ font-size: 32px; font-weight: 700; flex: 1; }}
.perm-strip {{
  background: #191E26; border: 1px solid #28313D; border-radius: 16px;
  padding: 14px 24px; display: flex; align-items: center; justify-content: space-between; margin-bottom: 20px;
}}
.perm-text {{ font-size: 20px; color: #AAB6C5; }}
.hero-row {{ display: grid; grid-template-columns: 1fr 1fr; gap: 22px; margin-bottom: 28px; }}
.hero-card {{
  background: #1B2329; border: 1px solid rgba(20, 184, 166, 0.35); border-radius: 20px;
  padding: 30px 32px; display: flex; align-items: center; gap: 26px;
}}
.storage-card {{
  background: #191E26; border: 1px solid #28313D; border-radius: 20px;
  padding: 24px 32px; display: flex; align-items: center; gap: 28px;
}}
.section-h {{ font-size: 24px; font-weight: 600; color: #C2CDD8; margin-bottom: 14px; }}
.grid4 {{ display: grid; grid-template-columns: repeat(4, 1fr); gap: 18px; margin-bottom: 28px; }}
.cat-card {{
  background: #191E26; border: 1px solid #28313D; border-radius: 18px;
  padding: 24px 24px; display: flex; flex-direction: column; gap: 12px;
}}
.cat-t {{ font-size: 24px; font-weight: 700; }}
.cat-s {{ font-size: 19px; color: #96A3B3; }}
.grid3 {{ display: grid; grid-template-columns: repeat(3, 1fr); gap: 18px; margin-bottom: 26px; }}
.rec-card {{
  background: #191E26; border: 1px solid #28313D; border-radius: 18px;
  padding: 18px 22px; display: flex; flex-direction: column; gap: 12px;
}}
.rec-top {{ display: flex; align-items: center; justify-content: space-between; gap: 12px; }}
.thumb {{ width: 124px; height: 70px; border-radius: 10px; object-fit: cover; object-position: center 43%; background: #0B0E12; }}
.badges {{ display: flex; flex-direction: column; align-items: flex-end; gap: 6px; }}
.chip {{ background: #232A35; color: #C2CDD8; padding: 4px 12px; border-radius: 8px; font-size: 15px; font-weight: 600; }}
.rec-name {{ font-size: 21px; font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }}
.rec-meta {{ font-size: 17px; color: #96A3B3; }}
</style></head><body><div class="screen">
  <div class="topbar">
    <div class="btn-back focus-ring">&lsaquo; Back</div>
    <div class="header-title">File Manager</div>
    <div class="btn-pill">Search</div>
    <div class="btn-pill">Recycle bin (2)</div>
  </div>
  <div class="perm-strip">
    <div class="perm-text">Allow "All files access" in settings to delete and browse files across all folders.</div>
    <div class="btn-teal">Open settings</div>
  </div>
  <div class="hero-row">
    <div class="hero-card">
      <svg width="46" height="46" viewBox="0 0 24 24" fill="none" stroke="#14B8A6" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
        <path d="M19 5L9 15"/><polyline points="9 8 9 15 16 15"/><line x1="4" y1="20" x2="20" y2="20"/>
      </svg>
      <div>
        <div style="font-size:28px;font-weight:700;margin-bottom:4px;">Received files</div>
        <div style="font-size:20px;color:#96A3B3;">4 items &middot; Latest: Vacation_4K.mp4</div>
      </div>
    </div>
    <div class="storage-card">
      <svg width="112" height="112" viewBox="0 0 112 112">
        <circle cx="56" cy="56" r="44" fill="none" stroke="#262E3A" stroke-width="11"/>
        <circle cx="56" cy="56" r="44" fill="none" stroke="#14B8A6" stroke-width="11" stroke-linecap="round" stroke-dasharray="105 276" transform="rotate(-90 56 56)"/>
        <text x="56" y="63" text-anchor="middle" fill="#F4FAF9" font-size="22" font-weight="700">38%</text>
      </svg>
      <div>
        <div style="font-size:19px;color:#96A3B3;margin-bottom:4px;">Device storage</div>
        <div style="font-size:32px;font-weight:700;margin-bottom:4px;">18.42 GB free</div>
        <div style="font-size:18px;color:#96A3B3;">11.58 GB used of 30.00 GB</div>
      </div>
    </div>
  </div>
  <div class="section-h">Media &amp; files</div>
  <div class="grid4">
    <div class="cat-card"><svg width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="#D2DCE8" stroke-width="2"><rect x="2" y="4" width="20" height="16" rx="3"/><polygon points="10,9 15,12 10,15" fill="#D2DCE8"/></svg><div class="cat-t">Video</div><div class="cat-s">8 files</div></div>
    <div class="cat-card"><svg width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="#D2DCE8" stroke-width="2"><circle cx="8" cy="17" r="2.5"/><circle cx="17" cy="15" r="2.5"/><path d="M10.5 17V7l9-2v10"/></svg><div class="cat-t">Audio</div><div class="cat-s">14 files</div></div>
    <div class="cat-card"><svg width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="#D2DCE8" stroke-width="2"><rect x="3" y="3" width="18" height="18" rx="3"/><circle cx="8.5" cy="8.5" r="1.5" fill="#D2DCE8"/><path d="M21 15l-5-5L5 21"/></svg><div class="cat-t">Image</div><div class="cat-s">26 files</div></div>
    <div class="cat-card"><svg width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="#D2DCE8" stroke-width="2"><path d="M6 2h9l5 5v15H6z"/><polyline points="15 2 15 7 20 7"/></svg><div class="cat-t">Document</div><div class="cat-s">5 files</div></div>
  </div>
  <div class="section-h">Recently used</div>
  <div class="grid3">
    <div class="rec-card">
      <div class="rec-top"><img class="thumb" src="{earth_thumb_uri}"/><div class="badges"><span class="chip">MP4</span><span class="chip">Opened</span></div></div>
      <div class="rec-name">Earth_4K_Sample.mp4</div><div class="rec-meta">48.2 MB &middot; 2 min. ago</div>
    </div>
    <div class="rec-card">
      <div class="rec-top"><img class="thumb" src="{earth_thumb_uri}"/><div class="badges"><span class="chip">MOV</span><span class="chip">Opened</span></div></div>
      <div class="rec-name">Family_Trip_Highlights.mov</div><div class="rec-meta">126.4 MB &middot; 14 min. ago</div>
    </div>
    <div class="rec-card">
      <div class="rec-top"><div class="thumb" style="display:flex;align-items:center;justify-content:center;color:#14B8A6;font-weight:700;font-size:20px;">PDF</div><div class="badges"><span class="chip">PDF</span><span class="chip">Received</span></div></div>
      <div class="rec-name">TV_Setup_Checklist.pdf</div><div class="rec-meta">1.2 MB &middot; 1 hr. ago</div>
    </div>
  </div>
</div></body></html>"""


def render_media_player_html(earth_thumb_uri: str) -> str:
    return f"""<!DOCTYPE html><html><head><meta charset="utf-8"><style>
{BASE_CSS}
body {{ background: #000000; }}
.player {{
  position: relative; width: 1920px; height: 1080px; background: #000000;
  display: flex; align-items: center; justify-content: center;
}}
.frame {{ width: 100%; height: 100%; object-fit: cover; object-position: center 44%; clip-path: inset(11% 0 25% 0); }}
.top-bar {{
  position: absolute; top: 0; left: 0; right: 0; padding: 34px 56px;
  background: rgba(0,0,0,0.78); display: flex; align-items: center; justify-content: space-between; gap: 20px;
}}
.v-title {{ font-size: 32px; font-weight: 700; color: #FFFFFF; }}
.v-sub {{ font-size: 20px; color: rgba(255,255,255,0.68); margin-top: 4px; }}
.actions {{ display: flex; align-items: center; gap: 14px; }}
.glass-btn {{
  background: rgba(255,255,255,0.16); color: #FFFFFF; padding: 12px 24px;
  border-radius: 12px; font-size: 21px; font-weight: 600;
}}
.danger-btn {{ background: #EF4444; color: #FFFFFF; padding: 12px 24px; border-radius: 12px; font-size: 21px; font-weight: 600; }}
.bottom-bar {{
  position: absolute; bottom: 0; left: 0; right: 0; padding: 28px 56px 38px;
  background: rgba(0,0,0,0.82); display: flex; flex-direction: column; gap: 18px;
}}
.thumb-pop {{
  position: absolute; left: 495px; bottom: 222px; width: 280px; z-index: 5;
  background: rgba(14,18,22,0.96); border: 2px solid #2A323E; border-radius: 14px;
  padding: 10px 10px 12px; display: flex; flex-direction: column; align-items: center; gap: 8px;
}}
.thumb-box {{
  width: 260px; height: 146px; border-radius: 10px; background: #141920;
  display: flex; align-items: center; justify-content: center; overflow: hidden; position: relative;
}}
.track {{ width: 100%; height: 11px; border-radius: 99px; background: rgba(255,255,255,0.20); position: relative; }}
.fill {{ width: 34%; height: 100%; background: #14B8A6; border-radius: 99px; position: relative; }}
.knob {{ position: absolute; right: -10px; top: -6px; width: 22px; height: 22px; border-radius: 50%; background: #FFFFFF; }}
.times {{ display: flex; justify-content: space-between; font-size: 19px; color: rgba(255,255,255,0.72); }}
.controls {{ display: flex; align-items: center; gap: 16px; }}
.circle-btn {{
  width: 68px; height: 68px; border-radius: 50%; background: rgba(255,255,255,0.16);
  display: flex; align-items: center; justify-content: center; font-size: 20px; font-weight: 700;
}}
.play-btn {{
  width: 84px; height: 84px; border-radius: 50%; background: #14B8A6;
  outline: 4px solid #FFFFFF; outline-offset: 4px;
  display: flex; align-items: center; justify-content: center;
}}
</style></head><body><div class="player">
  <img class="frame" src="{earth_thumb_uri}"/>
  <div class="top-bar">
    <div><div class="v-title">Earth_4K_Sample.mp4</div><div class="v-sub">48.2 MB</div></div>
    <div class="actions">
      <div class="glass-btn" style="background:#14B8A6;color:#0B1413;font-weight:700;">Vol boost: on</div>
      <div class="glass-btn">Open with</div>
      <div class="glass-btn">Share</div>
      <div class="danger-btn">Delete</div>
      <div class="glass-btn">Close</div>
    </div>
  </div>
  <div class="thumb-pop">
    <div class="thumb-box">
      <svg width="44" height="44" viewBox="0 0 44 44">
        <circle cx="22" cy="22" r="17" fill="none" stroke="rgba(255,255,255,0.2)" stroke-width="4.5"/>
        <path d="M 22 5 A 17 17 0 0 1 38 16" fill="none" stroke="#14B8A6" stroke-width="4.5" stroke-linecap="round"/>
      </svg>
    </div>
    <div style="font-size:18px;font-weight:700;color:#F4FAF9;">01:12</div>
  </div>
  <div class="bottom-bar">
    <div class="track"><div class="fill"><div class="knob"></div></div></div>
    <div class="times"><span>01:12</span><span style="color:#96A3B3;">Left / right to seek &middot; OK to jump</span><span>03:30</span></div>
    <div class="controls">
      <div class="circle-btn">&minus;10s</div>
      <div class="play-btn"><svg width="32" height="32" viewBox="0 0 24 24"><polygon points="6,4 20,12 6,20" fill="#0B1413"/></svg></div>
      <div class="circle-btn">+10s</div>
      <div style="flex:1"></div>
      <div class="glass-btn">&lsaquo; Previous video</div>
      <div class="glass-btn">Next video &rsaquo;</div>
    </div>
  </div>
</div></body></html>"""
