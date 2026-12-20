#!/usr/bin/env python3
"""Local browser UI for tools/localsend_test_sender.py (fallback for macOS Tk 8.5)."""

from __future__ import annotations

import json
import os
import subprocess
import sys
import tempfile
import threading
import uuid
import webbrowser
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any

HTML_PAGE = """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><title>LocalSend Plus — Test Sender</title>
<style>
:root{color-scheme:dark;--bg:#0f1219;--card:#171c28;--line:#293246;--accent:#5b6cf9;--text:#f3f5fb;--muted:#97a2b8}
*{box-sizing:border-box;font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",sans-serif}
body{margin:0;padding:24px;background:var(--bg);color:var(--text)}
.wrap{max-width:780px;margin:0 auto;display:grid;gap:14px}
.card{background:var(--card);border:1px solid var(--line);border-radius:12px;padding:16px;display:grid;gap:10px}
h1{margin:0;font-size:20px}.row{display:flex;gap:10px;flex-wrap:wrap;align-items:center}
label{font-size:12px;color:var(--muted);display:grid;gap:4px;flex:1;min-width:140px}
input,select{background:#10141e;color:var(--text);border:1px solid var(--line);border-radius:8px;padding:8px 10px;font-size:14px}
button{background:#262e42;color:var(--text);border:1px solid var(--line);border-radius:8px;padding:9px 14px;font-size:13px;font-weight:600;cursor:pointer}
button.primary{background:var(--accent);border-color:var(--accent);color:#fff}
button:disabled{opacity:.55;cursor:not-allowed}
progress{width:100%;height:14px;accent-color:var(--accent)}
pre{margin:0;background:#0b0e14;border:1px solid var(--line);border-radius:8px;padding:10px;height:210px;overflow:auto;font-size:12px;line-height:1.45;white-space:pre-wrap}
.muted{color:var(--muted);font-size:13px}
</style></head><body><div class="wrap">
<div class="row" style="justify-content:space-between"><h1>LocalSend Plus — Test Sender</h1><span class="muted" id="status">Ready.</span></div>
<div class="card">
  <div class="row">
    <label>Receiver IP / Host <input id="host" value="__HOST__"></label>
    <label style="max-width:110px">Port <input id="port" type="number" value="__PORT__"></label>
    <label>Sender Alias <input id="alias" value="__ALIAS__"></label>
  </div>
  <div class="row">
    <button onclick="adbForward()">Use emulator (adb forward)</button>
    <button onclick="checkReceiver()">Check receiver</button>
    <span class="muted" id="receiver">Not checked yet</span>
  </div>
</div>
<div class="card">
  <div class="row"><label>File Path <input id="file" value="__FILE__" placeholder="/path/to/video.mp4"></label></div>
  <div class="row">
    <button onclick="pickFile()">Choose file…</button>
    <label style="max-width:130px">Sample MB
      <input id="sample_mb" type="number" min="1" max="10240" value="__SAMPLE_MB__" list="sampleSizes">
    </label>
    <datalist id="sampleSizes">
      <option value="2"></option><option value="16"></option><option value="64"></option>
      <option value="128"></option><option value="256"></option><option value="512"></option>
      <option value="1024"></option><option value="2048"></option>
    </datalist>
    <button id="sampleBtn" onclick="createSample()">Create sample file</button>
    <span class="muted" id="fileInfo">No file selected</span>
  </div>
</div>
<div class="card">
  <div class="row">
    <label>Mode <select id="mode"><option value="chunked">Chunked (official mobile)</option><option value="content-length">Content-Length</option></select></label>
    <label style="max-width:130px">Chunk KB <input id="chunk_kb" type="number" value="__CHUNK_KB__"></label>
    <label style="max-width:140px">Throttle KB/s <input id="throttle" type="number" value="__THROTTLE__"></label>
    <div style="align-self:end"><button class="primary" id="sendBtn" onclick="sendFile()">Send file</button></div>
  </div>
  <progress id="prog" value="0" max="100"></progress>
</div>
<div class="card"><pre id="log"></pre></div>
</div><script>
const TOKEN="__TOKEN__",g=id=>document.getElementById(id);let creating=false;
async function api(p,b={}){const r=await fetch(p,{method:"POST",headers:{"Content-Type":"application/json","X-CSRF-Token":TOKEN},body:JSON.stringify(b)});return r.json()}
function params(){return{host:g("host").value.trim(),port:parseInt(g("port").value||"53317",10),alias:g("alias").value.trim(),file:g("file").value.trim(),mode:g("mode").value,chunk_kb:parseInt(g("chunk_kb").value||"64",10),throttle:parseInt(g("throttle").value||"0",10)}}
async function adbForward(){const r=await api("/api/adb",params());if(r.host){g("host").value=r.host;g("port").value=r.port}refresh()}
async function checkReceiver(){await api("/api/check",params());refresh()}
async function createSample(){creating=true;g("sampleBtn").disabled=true;try{const size_mb=parseInt(g("sample_mb").value||"16",10);const r=await api("/api/sample",{size_mb});if(r.file){g("file").value=r.file;g("fileInfo").textContent=r.info||r.file}}finally{creating=false;refresh()}}
async function pickFile(){const r=await api("/api/pick",{});if(r.file){g("file").value=r.file;g("fileInfo").textContent=r.info||r.file}refresh()}
async function sendFile(){await api("/api/send",params());refresh()}
async function refresh(){const s=await(await fetch("/api/state")).json();g("status").textContent=s.status;g("receiver").textContent=s.receiver;if(s.file_info)g("fileInfo").textContent=s.file_info;g("prog").value=s.progress;g("sendBtn").disabled=s.busy;g("sampleBtn").disabled=s.busy||creating;const l=g("log");l.textContent=s.logs.join("\\n");l.scrollTop=l.scrollHeight}
setInterval(refresh,400);refresh();
</script></body></html>"""


def run_web_ui(args: Any, sender_mod: Any) -> int:
    token = uuid.uuid4().hex
    lock = threading.Lock()
    state: dict[str, Any] = {
        "busy": False,
        "status": "Ready.",
        "receiver": "Not checked yet",
        "file_info": f"{os.path.basename(args.file)} ({sender_mod.human_size(os.path.getsize(args.file))})"
        if args.file and os.path.isfile(args.file) else "No file selected",
        "progress": 0,
        "logs": [
            "Web UI active (macOS Tk 8.5 fallback).",
            "For the emulator click 'Use emulator (adb forward)', then 'Check receiver'.",
        ],
    }

    def add_log(msg: str) -> None:
        with lock:
            state["logs"].append(msg)
            state["logs"] = state["logs"][-200:]

    def esc(val: str) -> str:
        return val.replace("&", "&amp;").replace('"', "&quot;").replace("<", "&lt;").replace(">", "&gt;")

    page_bytes = (
        HTML_PAGE.replace("__TOKEN__", token).replace("__HOST__", esc(args.host))
        .replace("__PORT__", str(args.port)).replace("__ALIAS__", esc(args.alias))
        .replace("__FILE__", esc(args.file or "")).replace("__SAMPLE_MB__", str(getattr(args, "sample_mb", None) or 16))
        .replace("__CHUNK_KB__", str(args.chunk_kb)).replace("__THROTTLE__", str(args.throttle)).encode("utf-8")
    )

    class Handler(BaseHTTPRequestHandler):
        def log_message(self, format: str, *a: Any) -> None:
            return

        def _send_json(self, obj: Any, status: int = 200) -> None:
            raw = json.dumps(obj).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)

        def do_GET(self) -> None:
            if self.path == "/":
                self.send_response(HTTPStatus.OK)
                self.send_header("Content-Type", "text/html; charset=utf-8")
                self.send_header("Content-Length", str(len(page_bytes)))
                self.end_headers()
                self.wfile.write(page_bytes)
            elif self.path == "/api/state":
                with lock:
                    snap = dict(state, logs=list(state["logs"]))
                self._send_json(snap)
            else:
                self.send_error(HTTPStatus.NOT_FOUND)

        def do_POST(self) -> None:
            if self.headers.get("X-CSRF-Token") != token:
                return self._send_json({"error": "Invalid token"}, 403)
            length = int(self.headers.get("Content-Length", "0") or "0")
            body = json.loads(self.rfile.read(min(length, 65536)).decode("utf-8") or "{}")
            port = int(body.get("port") or sender_mod.DEFAULT_PORT)
            host = str(body.get("host") or "127.0.0.1")

            if self.path == "/api/adb":
                try:
                    forward = sender_mod.setup_adb_forward(port, args.serial)
                    add_log(f"adb forward: 127.0.0.1:{forward.local_port} → {forward.serial}:{sender_mod.DEFAULT_PORT}")
                    with lock:
                        state["status"] = "Emulator forwarded."
                    return self._send_json({"host": "127.0.0.1", "port": forward.local_port})
                except Exception as exc:
                    add_log(f"ERROR: {exc}")
                    with lock:
                        state["status"] = f"Error: {exc}"
                    return self._send_json({"error": str(exc)})

            if self.path == "/api/check":
                try:
                    info = sender_mod.fetch_receiver_info(host, port)
                    msg = f"{info.alias} ({info.device_type}, {info.protocol})"
                    add_log(f"Receiver OK: {msg}")
                    with lock:
                        state["receiver"], state["status"] = msg, "Receiver reachable."
                except Exception as exc:
                    add_log(f"Check failed: {exc}")
                    with lock:
                        state["receiver"], state["status"] = "Unreachable", str(exc)
                return self._send_json({"ok": True})

            if self.path == "/api/sample":
                try:
                    size_mb = sender_mod.parse_sample_size_mb(body.get("size_mb", 16))
                    with lock:
                        state["status"] = f"Creating {size_mb} MB sample file..."
                    path = str(sender_mod.create_sample_file(size_mb))
                    info = f"{os.path.basename(path)} ({sender_mod.human_size(os.path.getsize(path))})"
                    add_log(f"Created {size_mb} MB sample file: {path}")
                    with lock:
                        state["file_info"], state["status"] = info, "Sample file ready."
                    return self._send_json({"file": path, "info": info})
                except Exception as exc:
                    add_log(f"ERROR: {exc}")
                    with lock:
                        state["status"] = f"Error: {exc}"
                    return self._send_json({"error": str(exc)}, 400)

            if self.path == "/api/pick":
                path = ""
                if sys.platform == "darwin":
                    res = subprocess.run(
                        ["osascript", "-e", 'POSIX path of (choose file with prompt "Select file to send")'],
                        capture_output=True, text=True,
                    )
                    if res.returncode == 0:
                        path = res.stdout.strip()
                info = f"{os.path.basename(path)} ({sender_mod.human_size(os.path.getsize(path))})" if path and os.path.isfile(path) else ""
                if info:
                    with lock:
                        state["file_info"] = info
                return self._send_json({"file": path, "info": info})

            if self.path == "/api/send":
                with lock:
                    if state["busy"]:
                        return self._send_json({"error": "Busy"})
                    state["busy"], state["progress"], state["status"] = True, 0, "Sending..."
                opts = sender_mod.SendOptions(
                    host=host, port=port, file_path=str(body.get("file") or ""),
                    alias=str(body.get("alias") or "Mac Test Sender"),
                    upload_mode=str(body.get("mode") or sender_mod.UPLOAD_CHUNKED),
                    chunk_size_kb=max(1, int(body.get("chunk_kb") or 64)),
                    throttle_kbps=max(0, int(body.get("throttle") or 0)),
                )

                def worker() -> None:
                    try:
                        status, resp_body, digest = sender_mod.send_file(
                            opts, log=add_log,
                            progress=lambda s, t: state.__setitem__("progress", 100 if t <= 0 else int(s * 100 / t)),
                        )
                        add_log(f"SHA-256: {digest}")
                        add_log(f"HTTP {status}: {resp_body.decode('utf-8', 'replace').strip()}")
                        with lock:
                            state["status"] = f"Done (HTTP {status})"
                    except Exception as exc:
                        add_log(f"ERROR: {exc}")
                        with lock:
                            state["status"] = str(exc)
                    finally:
                        with lock:
                            state["busy"] = False

                threading.Thread(target=worker, daemon=True).start()
                return self._send_json({"started": True})

            self.send_error(HTTPStatus.NOT_FOUND)

    server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    url = f"http://127.0.0.1:{server.server_address[1]}/"
    print(f"LocalSend Test Sender UI running at: {url}\nPress Ctrl+C to stop.")
    webbrowser.open(url)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
    return 0
