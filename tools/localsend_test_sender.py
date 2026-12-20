#!/usr/bin/env python3
"""
LocalSend Plus test sender (desktop GUI).

This is a tiny desktop stand-in for the official LocalSend mobile app. It uses
the same LocalSend v2 receive protocol:

  1. GET  /api/localsend/v2/info
  2. POST /api/localsend/v2/prepare-upload  (JSON, including SHA-256)
  3. POST /api/localsend/v2/upload          (raw file body)

Uploads use HTTP/1.1 chunked transfer encoding, exactly like the current
official LocalSend sender. That is the important part when testing the TV
receiver: a sender that sets Content-Length exercises a different body path.

Run:
    python tools/localsend_test_sender.py

For an Android emulator on this PC:
    click "Use emulator (adb forward)"
    click "Check receiver"
    choose a file (or click "Create sample file")
    click "Send file"

For a real TV, enter its IP address and port 53317 instead.

No third-party Python packages are required.
"""

from __future__ import annotations

import argparse
import hashlib
import http.client
import json
import mimetypes
import os
import queue
import shutil
import socket
import subprocess
import sys
import tempfile
import threading
import time
import traceback
import urllib.parse
import uuid
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path
from typing import Callable, Optional

try:
    import tkinter as tk
    from tkinter import filedialog, messagebox, ttk
    from tkinter.scrolledtext import ScrolledText
except ImportError:  # pragma: no cover - only used when tkinter is unavailable
    tk = None


APP_TITLE = "LocalSend Plus — Test Sender"
DEFAULT_PORT = 53317
APPROVAL_TIMEOUT_SECONDS = 75
PROTOCOL_VERSION = "2.1"
FINGERPRINT = uuid.uuid4().hex
CHUNK_SIZE_DEFAULT_KB = 64
UPLOAD_CHUNKED = "chunked"
UPLOAD_LENGTH = "content-length"


class SenderError(RuntimeError):
    pass


@dataclass(frozen=True)
class ReceiverInfo:
    alias: str
    device_type: str
    protocol: str
    raw: dict


@dataclass(frozen=True)
class SendOptions:
    host: str
    port: int
    file_path: str
    alias: str
    upload_mode: str = UPLOAD_CHUNKED
    chunk_size_kb: int = CHUNK_SIZE_DEFAULT_KB
    throttle_kbps: int = 0


def human_size(size: int) -> str:
    if size < 1024:
        return f"{size} B"
    if size < 1024 * 1024:
        return f"{size / 1024:.1f} KB"
    if size < 1024 * 1024 * 1024:
        return f"{size / (1024 * 1024):.1f} MB"
    return f"{size / (1024 * 1024 * 1024):.2f} GB"


def sha256_file(path: str, progress: Optional[Callable[[int, int], None]] = None) -> str:
    total = os.path.getsize(path)
    digest = hashlib.sha256()
    done = 0
    last_report = 0.0
    with open(path, "rb") as stream:
        while True:
            block = stream.read(1024 * 1024)
            if not block:
                break
            digest.update(block)
            done += len(block)
            now = time.monotonic()
            if progress and (now - last_report >= 0.1 or done == total):
                progress(done, total)
                last_report = now
    return digest.hexdigest()


SAMPLE_SIZE_PRESETS_MB = ("2", "16", "64", "128", "256", "512", "1024", "2048")
MAX_SAMPLE_MB = 10240


def parse_sample_size_mb(raw: Any) -> int:
    try:
        value = int(str(raw).strip())
    except (TypeError, ValueError) as error:
        raise SenderError(f"Sample size must be a whole number in MB (1–{MAX_SAMPLE_MB}).") from error
    if not 1 <= value <= MAX_SAMPLE_MB:
        raise SenderError(f"Sample size must be between 1 and {MAX_SAMPLE_MB} MB.")
    return value


def create_sample_file(size_mb: int) -> Path:
    size_mb = parse_sample_size_mb(size_mb)
    folder = Path(tempfile.gettempdir()) / "localsend_test_sender"
    folder.mkdir(parents=True, exist_ok=True)
    stamp = datetime.now().strftime("%Y%m%d-%H%M%S")
    path = folder / f"localsend-sample-{size_mb}mb-{stamp}.bin"
    block = bytearray(os.urandom(1024 * 1024))
    with open(path, "wb") as stream:
        for index in range(size_mb):
            block[0:8] = index.to_bytes(8, "little")
            stream.write(block)
    return path


def _parse_json_response(status: int, body: bytes, context: str) -> dict:
    text = body.decode("utf-8", "replace")
    if status != 200:
        message = text.strip() or f"HTTP {status}"
        raise SenderError(f"{context} failed (HTTP {status}): {message}")
    try:
        parsed = json.loads(text)
    except json.JSONDecodeError as error:
        raise SenderError(f"{context} returned invalid JSON: {text[:300]}") from error
    if not isinstance(parsed, dict):
        raise SenderError(f"{context} returned an unexpected response: {text[:300]}")
    return parsed


def fetch_receiver_info(host: str, port: int, timeout: float = 5.0) -> ReceiverInfo:
    conn = http.client.HTTPConnection(host, port, timeout=timeout)
    try:
        conn.request(
            "GET",
            "/api/localsend/v2/info",
            headers={"Accept": "application/json", "Connection": "close"},
        )
        response = conn.getresponse()
        body = response.read()
        data = _parse_json_response(response.status, body, "Receiver check")
    except (OSError, http.client.HTTPException) as error:
        raise SenderError(
            f"Could not connect to {host}:{port}. "
            "Check the TV is receiving, the IP/port are right, and (for an "
            "emulator) the adb forward is set up."
        ) from error
    finally:
        conn.close()
    return ReceiverInfo(
        alias=str(data.get("alias") or "Unknown receiver"),
        device_type=str(data.get("deviceType") or "unknown"),
        protocol=str(data.get("protocol") or "http"),
        raw=data,
    )


def prepare_upload(
    host: str,
    port: int,
    file_path: str,
    digest: str,
    alias: str,
    timeout: float = APPROVAL_TIMEOUT_SECONDS,
) -> tuple[str, str, str]:
    file_id = uuid.uuid4().hex
    file_name = os.path.basename(file_path)
    size = os.path.getsize(file_path)
    mime_type = mimetypes.guess_type(file_name)[0] or "application/octet-stream"
    payload = {
        "info": {
            "alias": alias or "Python Test Phone",
            "version": PROTOCOL_VERSION,
            "deviceModel": "Python Test Sender",
            "deviceType": "mobile",
            "fingerprint": FINGERPRINT,
            "port": DEFAULT_PORT,
            "protocol": "http",
            "download": False,
        },
        "files": {
            file_id: {
                "id": file_id,
                "fileName": file_name,
                "size": size,
                "fileType": mime_type,
                "sha256": digest,
            }
        },
    }
    body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
    conn = http.client.HTTPConnection(host, port, timeout=timeout)
    try:
        conn.request(
            "POST",
            "/api/localsend/v2/prepare-upload",
            body=body,
            headers={
                "Accept": "application/json",
                "Content-Type": "application/json; charset=utf-8",
                "Connection": "close",
            },
        )
        response = conn.getresponse()
        response_body = response.read()
        if response.status == 403:
            raise SenderError(
                "The TV declined or timed out (HTTP 403). On the TV, enable incoming "
                "notifications, return to Home, then select Accept when the request arrives."
            )
        data = _parse_json_response(response.status, response_body, "Prepare upload")
    except TimeoutError as error:
        raise SenderError(
            f"The TV did not answer the approval request within {timeout:g} seconds. "
            "Keep the TV app on Home and select Accept."
        ) from error
    except (OSError, http.client.HTTPException) as error:
        raise SenderError(f"Prepare upload connection failed: {error}") from error
    finally:
        conn.close()

    session_id = data.get("sessionId")
    tokens = data.get("files")
    if not isinstance(session_id, str) or not isinstance(tokens, dict):
        raise SenderError(f"Prepare upload response is missing session/file data: {data}")
    token = tokens.get(file_id)
    if not isinstance(token, str):
        raise SenderError(f"Receiver did not return a token for {file_id}: {data}")
    return session_id, file_id, token


def _read_http_response(sock: socket.socket) -> tuple[int, dict[str, str], bytes]:
    data = b""
    while b"\r\n\r\n" not in data:
        part = sock.recv(8192)
        if not part:
            raise SenderError("Receiver closed the connection before sending a response.")
        data += part
        if len(data) > 128 * 1024:
            raise SenderError("Receiver sent an oversized HTTP response header.")

    head, body = data.split(b"\r\n\r\n", 1)
    lines = head.decode("iso-8859-1", "replace").split("\r\n")
    status_parts = lines[0].split(" ", 2)
    if len(status_parts) < 2 or not status_parts[1].isdigit():
        raise SenderError(f"Unexpected HTTP response: {lines[0]!r}")
    status = int(status_parts[1])
    headers: dict[str, str] = {}
    for line in lines[1:]:
        colon = line.find(":")
        if colon > 0:
            headers[line[:colon].strip().lower()] = line[colon + 1:].strip()

    content_length = int(headers.get("content-length", "0") or "0")
    while len(body) < content_length:
        part = sock.recv(min(8192, content_length - len(body)))
        if not part:
            break
        body += part
    return status, headers, body


def _upload_request_head(
    host: str,
    port: int,
    path: str,
    mime_type: str,
    mode: str,
    content_length: int,
) -> bytes:
    lines = [
        f"POST {path} HTTP/1.1",
        f"Host: {host}:{port}",
        "User-Agent: LocalSendPlusTestSender/1.0",
        "Accept: */*",
        f"Content-Type: {mime_type}",
    ]
    if mode == UPLOAD_CHUNKED:
        lines.append("Transfer-Encoding: chunked")
    else:
        lines.append(f"Content-Length: {content_length}")
    lines.append("Connection: close")
    lines.append("")
    lines.append("")
    return "\r\n".join(lines).encode("ascii")


def upload_file(
    host: str,
    port: int,
    session_id: str,
    file_id: str,
    token: str,
    file_path: str,
    mode: str,
    chunk_size_kb: int,
    throttle_kbps: int,
    progress: Optional[Callable[[int, int], None]] = None,
) -> tuple[int, dict[str, str], bytes]:
    file_name = os.path.basename(file_path)
    mime_type = mimetypes.guess_type(file_name)[0] or "application/octet-stream"
    total = os.path.getsize(file_path)
    query = urllib.parse.urlencode(
        {"sessionId": session_id, "fileId": file_id, "token": token}
    )
    path = f"/api/localsend/v2/upload?{query}"
    chunk_size = max(1, chunk_size_kb) * 1024
    mode = UPLOAD_CHUNKED if mode == UPLOAD_CHUNKED else UPLOAD_LENGTH

    try:
        sock = socket.create_connection((host, port), timeout=20)
    except OSError as error:
        raise SenderError(f"Could not connect to {host}:{port}: {error}") from error

    sock.settimeout(90)
    sent = 0
    started = time.monotonic()
    last_update = 0.0
    try:
        sock.sendall(
            _upload_request_head(
                host=host,
                port=port,
                path=path,
                mime_type=mime_type,
                mode=mode,
                content_length=total,
            )
        )
        with open(file_path, "rb") as stream:
            while True:
                block = stream.read(chunk_size)
                if not block:
                    break
                if mode == UPLOAD_CHUNKED:
                    sock.sendall(f"{len(block):X}\r\n".encode("ascii"))
                    sock.sendall(block)
                    sock.sendall(b"\r\n")
                else:
                    sock.sendall(block)
                sent += len(block)

                now = time.monotonic()
                if progress and (now - last_update >= 0.05 or sent == total):
                    progress(sent, total)
                    last_update = now

                if throttle_kbps > 0:
                    expected = sent / (throttle_kbps * 1024.0)
                    delay = expected - (time.monotonic() - started)
                    if delay > 0:
                        time.sleep(min(delay, 1.0))

        if mode == UPLOAD_CHUNKED:
            sock.sendall(b"0\r\n\r\n")
        if progress:
            progress(total, total)
        return _read_http_response(sock)
    except (OSError, http.client.HTTPException) as error:
        raise SenderError(f"Upload connection failed after {sent} bytes: {error}") from error
    finally:
        try:
            sock.close()
        except OSError:
            pass


def send_file(
    options: SendOptions,
    log: Callable[[str], None] = print,
    progress: Optional[Callable[[int, int], None]] = None,
) -> tuple[int, bytes, str]:
    if not options.file_path or not os.path.isfile(options.file_path):
        raise SenderError("Choose a file first.")

    log(f"Receiver: {options.host}:{options.port}")
    receiver = fetch_receiver_info(options.host, options.port)
    log(
        f"Connected to {receiver.alias} "
        f"({receiver.device_type}, {receiver.protocol})"
    )
    if receiver.protocol.lower() != "http":
        raise SenderError(
            f"Receiver advertises {receiver.protocol!r}; this test tool currently "
            "speaks plain HTTP like the TV app's default setup."
        )

    log("Computing SHA-256…")
    digest = sha256_file(options.file_path)
    log(f"SHA-256 {digest}")
    log("Waiting for receiver to accept…")
    session_id, file_id, token = prepare_upload(
        options.host,
        options.port,
        options.file_path,
        digest,
        options.alias,
    )
    log(f"Accepted. Uploading with {options.upload_mode}…")
    status, _headers, body = upload_file(
        host=options.host,
        port=options.port,
        session_id=session_id,
        file_id=file_id,
        token=token,
        file_path=options.file_path,
        mode=options.upload_mode,
        chunk_size_kb=options.chunk_size_kb,
        throttle_kbps=options.throttle_kbps,
        progress=progress,
    )
    return status, body, digest


# ── Emulator helper ─────────────────────────────────────────────────────────


def _repo_root() -> Path:
    return Path(__file__).resolve().parent.parent


def _adb_candidates() -> list[str]:
    candidates: list[str] = []
    which = shutil.which("adb")
    if which:
        candidates.append(which)
    for key in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if os.environ.get(key):
            sdk = Path(os.environ[key])
            candidates.extend(str(sdk / "platform-tools" / name) for name in ("adb", "adb.exe"))
    if os.environ.get("LOCALAPPDATA"):
        sdk = Path(os.environ["LOCALAPPDATA"]) / "Android" / "Sdk"
        candidates.append(str(sdk / "platform-tools" / "adb.exe"))
    candidates.extend(str(sdk / "platform-tools" / "adb") for sdk in (
        Path.home() / "Library" / "Android" / "sdk",
        Path.home() / "Android" / "Sdk",
    ))

    # local.properties is the most reliable source for the SDK path on this
    # machine, including the escaped Windows path syntax used by Gradle.
    local_properties = _repo_root() / "local.properties"
    if local_properties.is_file():
        try:
            for line in local_properties.read_text(encoding="utf-8").splitlines():
                if line.startswith("sdk.dir="):
                    raw = line.split("=", 1)[1].strip()
                    raw = raw.replace("\\:", ":").replace("\\\\", "\\")
                    sdk = Path(raw)
                    candidates.append(str(sdk / "platform-tools" / "adb.exe"))
                    candidates.append(str(sdk / "platform-tools" / "adb"))
                    break
        except OSError:
            pass

    seen: set[str] = set()
    result: list[str] = []
    for candidate in candidates:
        if candidate and candidate not in seen and os.path.isfile(candidate):
            seen.add(candidate)
            result.append(candidate)
    return result


@dataclass(frozen=True)
class EmulatorForward:
    serial: str
    local_port: int


def _run_adb(adb: str, *args: str) -> str:
    try:
        result = subprocess.run(
            [adb, *args], capture_output=True, text=True, timeout=20,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        )
    except (OSError, subprocess.SubprocessError) as error:
        raise SenderError(f"Could not run adb {' '.join(args)}: {error}") from error
    if result.returncode != 0:
        details = (result.stderr or result.stdout).strip()
        raise SenderError(f"adb {' '.join(args)} failed: {details or 'No details.'}")
    return result.stdout.strip()


def _emulator_serial(adb: str, requested: Optional[str] = None) -> str:
    devices = _run_adb(adb, "devices")
    online = [fields[0] for line in devices.splitlines()
              if len(fields := line.split()) >= 2 and fields[1] == "device"]
    if requested:
        if requested not in online:
            raise SenderError(f"ADB device {requested} is not online. Check `adb devices`.")
        return requested

    emulators = [serial for serial in online if serial.startswith("emulator-")]
    if not emulators:
        raise SenderError("No Android emulator is online. Start the TV emulator in Android Studio.")
    if len(emulators) == 1:
        return emulators[0]

    tvs = []
    for serial in emulators:
        try:
            features = _run_adb(adb, "-s", serial, "shell", "pm", "list", "features")
        except SenderError:
            continue
        if any(feature in features.splitlines() for feature in (
            "feature:android.software.leanback", "feature:android.hardware.type.television",
        )):
            tvs.append(serial)
    if len(tvs) == 1:
        return tvs[0]
    choices = ", ".join(tvs or emulators)
    raise SenderError(f"More than one emulator is online ({choices}). Restart the sender with --serial SERIAL.")


def setup_adb_forward(port: int, serial: Optional[str] = None) -> EmulatorForward:
    candidates = _adb_candidates()
    if not candidates:
        raise SenderError("adb was not found. Install Android Studio platform-tools or set ANDROID_HOME.")
    adb = candidates[0]
    serial = _emulator_serial(adb, serial)
    target = f"tcp:{DEFAULT_PORT}"
    existing_ports = []
    for line in _run_adb(adb, "forward", "--list").splitlines():
        fields = line.split()
        if len(fields) != 3:
            continue
        owner, local, remote = fields
        if owner == serial and remote == target and local.startswith("tcp:") and local[4:].isdigit():
            existing_ports.append(int(local[4:]))

    try:
        launch = _run_adb(adb, "-s", serial, "shell", "am", "start", "-W", "-n", "com.crazylabs.localsendplus/.MainActivity")
        if any(line.startswith(("Error", "Status: timeout")) for line in launch.splitlines()):
            raise SenderError(launch)
    except SenderError as error:
        raise SenderError(f"Could not open LocalSend Plus on {serial}. Install the build on that emulator. {error}") from error

    if existing_ports:
        return EmulatorForward(serial, port if port in existing_ports else existing_ports[0])
    try:
        _run_adb(adb, "-s", serial, "forward", "--no-rebind", f"tcp:{port}", target)
        return EmulatorForward(serial, port)
    except SenderError:
        allocated = _run_adb(adb, "-s", serial, "forward", "tcp:0", target)
        if not allocated.isdecimal() or int(allocated) <= 0:
            raise SenderError(f"ADB did not return an available host port for {serial}.")
        return EmulatorForward(serial, int(allocated))


# ── GUI ─────────────────────────────────────────────────────────────────────


class TestSenderApp:
    def __init__(self, root: "tk.Tk", args: argparse.Namespace):
        self.root = root
        self.args = args
        self.busy = False
        self._last_file_path = ""
        self._ui_queue: queue.SimpleQueue[Callable[[], None]] = queue.SimpleQueue()

        self.host_var = tk.StringVar(value=args.host)
        self.port_var = tk.StringVar(value=str(args.port))
        self.emulator_serial = args.serial
        self.alias_var = tk.StringVar(value=args.alias)
        self.file_var = tk.StringVar(value=args.file or "")
        self.sample_size_var = tk.StringVar(value=str(args.sample_mb or 16))
        self.file_info_var = tk.StringVar(value="No file selected")
        self.receiver_var = tk.StringVar(value="Not checked yet")
        self.mode_var = tk.StringVar(value="Chunked (official mobile)")
        self.chunk_var = tk.StringVar(value=str(args.chunk_kb))
        self.throttle_var = tk.StringVar(value=str(args.throttle))
        self.status_var = tk.StringVar(value="Ready.")
        self.status_label: Optional[tk.Label] = None
        self.progress: Optional[ttk.Progressbar] = None
        self.send_button: Optional[ttk.Button] = None
        self.sample_button: Optional[ttk.Button] = None
        self.check_button: Optional[ttk.Button] = None
        self.log_text: Optional[ScrolledText] = None

        self._build()
        self.root.after(40, self._drain_ui_queue)
        if args.file:
            self._set_file(args.file)
        self._append_log(
            "Ready. For the emulator click “Use emulator (adb forward)”, "
            "then “Check receiver”."
        )
        self._append_log(
            "The upload uses chunked encoding by default — the same wire "
            "behaviour as the current official mobile sender."
        )

    # ── layout ─────────────────────────────────────────────────────────────

    def _build(self) -> None:
        self.root.title(APP_TITLE)
        self.root.geometry("820x700")
        self.root.minsize(700, 600)
        try:
            self.root.tk.call("tk", "scaling", 1.15)
        except tk.TclError:
            pass

        outer = ttk.Frame(self.root, padding=16)
        outer.pack(fill="both", expand=True)
        outer.columnconfigure(0, weight=1)
        outer.rowconfigure(6, weight=1)

        title = ttk.Label(
            outer,
            text="LocalSend Plus — Test Sender",
            font=("Segoe UI", 18, "bold"),
        )
        title.grid(row=0, column=0, sticky="w")
        subtitle = ttk.Label(
            outer,
            text=(
                "Mimics a LocalSend v2 mobile sender. Uploads are streamed with "
                "HTTP/1.1 chunked transfer encoding and a SHA-256 checksum."
            ),
        )
        subtitle.grid(row=1, column=0, sticky="w", pady=(3, 14))

        receiver = ttk.LabelFrame(outer, text="1. Receiver", padding=10)
        receiver.grid(row=2, column=0, sticky="ew")
        receiver.columnconfigure(1, weight=1)

        ttk.Label(receiver, text="Host / IP").grid(row=0, column=0, sticky="w", padx=(0, 8))
        ttk.Entry(receiver, textvariable=self.host_var).grid(row=0, column=1, sticky="ew")
        ttk.Label(receiver, text="Port").grid(row=0, column=2, sticky="w", padx=(12, 8))
        ttk.Entry(receiver, textvariable=self.port_var, width=8).grid(row=0, column=3, sticky="w")
        self.check_button = ttk.Button(receiver, text="Check receiver", command=self.on_check)
        self.check_button.grid(row=0, column=4, padx=(12, 0))
        ttk.Button(
            receiver,
            text="Use emulator (adb forward)",
            command=self.on_setup_emulator,
        ).grid(row=1, column=0, columnspan=5, sticky="w", pady=(9, 0))
        ttk.Label(
            receiver,
            textvariable=self.receiver_var,
            foreground="#555555",
        ).grid(row=2, column=0, columnspan=5, sticky="w", pady=(8, 0))

        file_frame = ttk.LabelFrame(outer, text="2. File", padding=10)
        file_frame.grid(row=3, column=0, sticky="ew", pady=(12, 0))
        file_frame.columnconfigure(0, weight=1)
        ttk.Entry(file_frame, textvariable=self.file_var).grid(row=0, column=0, sticky="ew")
        ttk.Button(file_frame, text="Browse…", command=self.on_browse).grid(row=0, column=1, padx=(8, 0))
        ttk.Label(file_frame, text="Sample MB").grid(row=0, column=2, padx=(10, 4))
        ttk.Combobox(
            file_frame,
            textvariable=self.sample_size_var,
            values=SAMPLE_SIZE_PRESETS_MB,
            width=6,
        ).grid(row=0, column=3, padx=(0, 6))
        self.sample_button = ttk.Button(file_frame, text="Create sample file", command=self.on_sample)
        self.sample_button.grid(row=0, column=4)
        ttk.Label(
            file_frame,
            textvariable=self.file_info_var,
            foreground="#555555",
        ).grid(row=1, column=0, columnspan=5, sticky="w", pady=(7, 0))

        options = ttk.LabelFrame(outer, text="3. Sender options", padding=10)
        options.grid(row=4, column=0, sticky="ew", pady=(12, 0))
        options.columnconfigure(1, weight=1)

        ttk.Label(options, text="Device name shown on TV").grid(row=0, column=0, sticky="w", padx=(0, 8))
        ttk.Entry(options, textvariable=self.alias_var).grid(row=0, column=1, sticky="ew", columnspan=3)

        ttk.Label(options, text="Upload mode").grid(row=1, column=0, sticky="w", padx=(0, 8), pady=(8, 0))
        mode = ttk.Combobox(
            options,
            textvariable=self.mode_var,
            values=["Chunked (official mobile)", "Content-Length (legacy)"],
            state="readonly",
            width=28,
        )
        mode.grid(row=1, column=1, sticky="w", pady=(8, 0))

        ttk.Label(options, text="Chunk KB").grid(row=1, column=2, sticky="w", padx=(16, 8), pady=(8, 0))
        ttk.Entry(options, textvariable=self.chunk_var, width=7).grid(row=1, column=3, sticky="w", pady=(8, 0))

        ttk.Label(options, text="Throttle KB/s").grid(row=2, column=0, sticky="w", padx=(0, 8), pady=(8, 0))
        ttk.Entry(options, textvariable=self.throttle_var, width=8).grid(row=2, column=1, sticky="w", pady=(8, 0))
        ttk.Label(
            options,
            text="0 = full speed. A low value makes the receiving animation easier to watch.",
            foreground="#666666",
        ).grid(row=2, column=2, columnspan=2, sticky="w", padx=(16, 0), pady=(8, 0))

        action = ttk.Frame(outer)
        action.grid(row=5, column=0, sticky="ew", pady=(14, 0))
        action.columnconfigure(1, weight=1)
        self.send_button = ttk.Button(action, text="Send file", command=self.on_send)
        self.send_button.grid(row=0, column=0, sticky="w")
        self.progress = ttk.Progressbar(action, mode="determinate", maximum=100)
        self.progress.grid(row=0, column=1, sticky="ew", padx=(14, 0))
        self.status_label = tk.Label(
            action,
            textvariable=self.status_var,
            anchor="w",
            fg="#333333",
        )
        self.status_label.grid(row=1, column=0, columnspan=2, sticky="ew", pady=(8, 0))

        log_frame = ttk.LabelFrame(outer, text="Log", padding=8)
        log_frame.grid(row=6, column=0, sticky="nsew", pady=(12, 0))
        log_frame.rowconfigure(0, weight=1)
        log_frame.columnconfigure(0, weight=1)
        self.log_text = ScrolledText(log_frame, height=9, wrap="word", state="disabled")
        self.log_text.grid(row=0, column=0, sticky="nsew")

    # ── helpers ────────────────────────────────────────────────────────────

    def _post(self, fn: Callable[[], None]) -> None:
        # Tkinter objects must only be touched from the main thread. Worker
        # threads enqueue UI updates and the main loop drains them below.
        self._ui_queue.put(fn)

    def _drain_ui_queue(self) -> None:
        try:
            while True:
                fn = self._ui_queue.get_nowait()
                try:
                    fn()
                except Exception:  # pragma: no cover - keep the UI alive
                    traceback.print_exc()
        except queue.Empty:
            pass
        try:
            self.root.after(40, self._drain_ui_queue)
        except tk.TclError:
            pass

    def _append_log(self, message: str) -> None:
        if not self.log_text:
            return
        stamp = datetime.now().strftime("%H:%M:%S")
        self.log_text.configure(state="normal")
        self.log_text.insert("end", f"[{stamp}] {message}\n")
        self.log_text.see("end")
        self.log_text.configure(state="disabled")

    def _set_status(self, message: str, color: str = "#333333") -> None:
        self.status_var.set(message)
        if self.status_label:
            self.status_label.configure(fg=color)

    def _set_progress(self, percent: float) -> None:
        if self.progress:
            self.progress.configure(value=max(0.0, min(100.0, percent)))

    def _set_busy(self, busy: bool) -> None:
        self.busy = busy
        state = "disabled" if busy else "normal"
        if self.send_button:
            self.send_button.configure(state=state)
        if self.sample_button:
            self.sample_button.configure(state=state)
        if self.check_button:
            self.check_button.configure(state=state)

    def _parse_port(self) -> int:
        try:
            port = int(self.port_var.get().strip())
        except ValueError as error:
            raise SenderError("Port must be a number.") from error
        if not 1 <= port <= 65535:
            raise SenderError("Port must be between 1 and 65535.")
        return port

    def _parse_positive_int(self, value: str, label: str, allow_zero: bool) -> int:
        try:
            number = int(value.strip())
        except ValueError as error:
            raise SenderError(f"{label} must be a number.") from error
        if number < 0 or (number == 0 and not allow_zero):
            raise SenderError(f"{label} must be positive.")
        return number

    def _set_file(self, path: str) -> None:
        path = os.path.abspath(path)
        self.file_var.set(path)
        self._last_file_path = path
        try:
            size = os.path.getsize(path)
            self.file_info_var.set(
                f"{os.path.basename(path)}  ·  {human_size(size)}  ·  "
                "SHA-256 is calculated when sending"
            )
        except OSError:
            self.file_info_var.set("File not found")

    # ── actions ────────────────────────────────────────────────────────────

    def on_browse(self) -> None:
        path = filedialog.askopenfilename(title="Choose a file to send")
        if path:
            self._set_file(path)

    def on_sample(self) -> None:
        if self.busy:
            return
        try:
            size_mb = parse_sample_size_mb(self.sample_size_var.get())
        except SenderError as error:
            messagebox.showerror("Invalid sample size", str(error))
            return

        self._set_busy(True)
        self._set_status(f"Creating {size_mb} MB sample file…", "#333333")

        def work() -> None:
            try:
                path = create_sample_file(size_mb)
                self._post(lambda p=str(path): self._set_file(p))
                self._post(lambda p=path: self._append_log(f"Created {size_mb} MB sample file: {p}"))
                self._post(lambda: self._set_status("Sample file ready.", "#1b7f3a"))
            except OSError as error:
                msg = str(error)
                self._post(lambda m=msg: messagebox.showerror("Could not create sample", m))
                self._post(lambda: self._set_status("Could not create sample file.", "#b3261e"))
            finally:
                self._post(lambda: self._set_busy(False))

        threading.Thread(target=work, daemon=True).start()

    def on_setup_emulator(self) -> None:
        try:
            port = self._parse_port()
        except SenderError as error:
            messagebox.showerror(APP_TITLE, str(error))
            return

        def work() -> None:
            try:
                forward = setup_adb_forward(port, self.emulator_serial)
                self._post(lambda: self.host_var.set("127.0.0.1"))
                self._post(lambda: self.port_var.set(str(forward.local_port)))
                self._post(lambda: self.receiver_var.set("adb forward is set — click Check receiver"))
                self._post(lambda: self._append_log(
                    f"adb forward ready: 127.0.0.1:{forward.local_port} → {forward.serial}:{DEFAULT_PORT}"
                ))
                self._post(lambda: self._set_status(
                    "Emulator port forwarded. Click Check receiver.", "#1b7f3a"
                ))
            except SenderError as error:
                message = str(error)
                self._post(lambda m=message: self._append_log(m))
                self._post(lambda: self._set_status(
                    "Could not set up adb forward.", "#b3261e"
                ))
                self._post(lambda m=message: messagebox.showerror(APP_TITLE, m))
            except Exception as error:  # pragma: no cover - unexpected environment issue
                details = traceback.format_exc()
                message = str(error)
                self._post(lambda d=details: self._append_log(d))
                self._post(lambda m=message: messagebox.showerror(APP_TITLE, m))

        threading.Thread(target=work, daemon=True).start()

    def on_check(self) -> None:
        if self.busy:
            return
        try:
            host = self.host_var.get().strip()
            port = self._parse_port()
            if not host:
                raise SenderError("Enter the receiver's IP/host first.")
        except SenderError as error:
            messagebox.showerror(APP_TITLE, str(error))
            return

        self._set_busy(True)
        self._set_status("Checking receiver…")
        self.progress and self.progress.configure(mode="indeterminate")
        self.progress and self.progress.start(12)
        self._append_log(f"Checking http://{host}:{port}/api/localsend/v2/info")

        def work() -> None:
            try:
                receiver = fetch_receiver_info(host, port)
                text = (
                    f"{receiver.alias}  ·  {receiver.device_type}  ·  "
                    f"{receiver.protocol}"
                )
                self._post(lambda: self.receiver_var.set(text))
                self._post(lambda: self._append_log(f"Receiver found: {text}"))
                self._post(lambda: self._set_status("Receiver found.", "#1b7f3a"))
            except SenderError as error:
                message = str(error)
                self._post(lambda m=message: self.receiver_var.set(m))
                self._post(lambda m=message: self._append_log(m))
                self._post(lambda: self._set_status("Receiver check failed.", "#b3261e"))
            finally:
                def finish() -> None:
                    self._set_busy(False)
                    if self.progress:
                        self.progress.stop()
                        self.progress.configure(mode="determinate", value=0)
                self._post(finish)

        threading.Thread(target=work, daemon=True).start()

    def on_send(self) -> None:
        if self.busy:
            return
        try:
            host = self.host_var.get().strip()
            if not host:
                raise SenderError("Enter the receiver's IP/host first.")
            port = self._parse_port()
            file_path = self.file_var.get().strip()
            if not file_path or not os.path.isfile(file_path):
                raise SenderError("Choose an existing file first.")
            chunk_kb = self._parse_positive_int(
                self.chunk_var.get(), "Chunk size", allow_zero=False
            )
            throttle = self._parse_positive_int(
                self.throttle_var.get() or "0", "Throttle", allow_zero=True
            )
            mode = UPLOAD_CHUNKED if self.mode_var.get().startswith("Chunked") else UPLOAD_LENGTH
            options = SendOptions(
                host=host,
                port=port,
                file_path=file_path,
                alias=self.alias_var.get().strip() or "Python Test Phone",
                upload_mode=mode,
                chunk_size_kb=chunk_kb,
                throttle_kbps=throttle,
            )
        except SenderError as error:
            messagebox.showerror(APP_TITLE, str(error))
            return

        self._set_busy(True)
        self._set_progress(0)
        self._set_status("Starting…")
        self._append_log(
            f"Sending {os.path.basename(file_path)} ({human_size(os.path.getsize(file_path))}) "
            f"to {host}:{port} using {mode}."
        )

        def log(message: str) -> None:
            self._post(lambda: self._append_log(message))

        def progress(sent: int, total: int) -> None:
            percent = (sent * 100.0 / total) if total > 0 else 100.0
            self._post(lambda: self._set_progress(percent))
            if sent == total:
                self._post(lambda: self._set_status("Upload sent. Waiting for the receiver…"))

        def work() -> None:
            try:
                status, body, digest = send_file(options, log=log, progress=progress)
                text = body.decode("utf-8", "replace").strip()
                if status == 200:
                    self._post(lambda: self._set_status(
                        "Transfer complete and checksum verified.", "#1b7f3a"
                    ))
                    log("Receiver returned HTTP 200 — file accepted and checksum verified.")
                elif status == 422:
                    self._post(lambda: self._set_status(
                        "Checksum verification failed on the TV.", "#b3261e"
                    ))
                    log(
                        "Receiver returned HTTP 422 — the bytes arrived but the "
                        "checksum did not match. The receiver should delete the bad file."
                    )
                else:
                    self._post(lambda: self._set_status(
                        f"Receiver returned HTTP {status}.", "#b3261e"
                    ))
                    log(f"Receiver returned HTTP {status}: {text or '(no body)'}")
            except SenderError as error:
                message = str(error)
                log(message)
                self._post(lambda m=message: self._set_status(m, "#b3261e"))
            except Exception as error:  # pragma: no cover - defensive UI guard
                log(traceback.format_exc())
                message = f"Unexpected error: {error}"
                self._post(lambda m=message: self._set_status(m, "#b3261e"))
            finally:
                self._post(lambda: self._set_busy(False))

        threading.Thread(target=work, daemon=True).start()


def create_arg_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", default="127.0.0.1", help="Receiver host/IP")
    parser.add_argument("--port", type=int, default=DEFAULT_PORT, help="Receiver port")
    parser.add_argument("--file", default="", help="File to preload in the GUI")
    parser.add_argument("--alias", default="Python Test Phone", help="Sender name shown on TV")
    parser.add_argument("--chunk-kb", type=int, default=CHUNK_SIZE_DEFAULT_KB)
    parser.add_argument("--throttle", type=int, default=0, help="Throttle in KB/s (0 = full speed)")
    parser.add_argument(
        "--mode",
        choices=[UPLOAD_CHUNKED, UPLOAD_LENGTH],
        default=UPLOAD_CHUNKED,
        help="Upload wire format",
    )
    parser.add_argument("--emulator", action="store_true", help="Set up ADB forwarding before a headless send")
    parser.add_argument("--serial", help="ADB serial to use for emulator forwarding")
    parser.add_argument("--headless", action="store_true", help="Send once and exit (no GUI)")
    parser.add_argument("--sample-mb", type=int, default=None, help="Sample file size in MB (1-10240)")
    parser.add_argument("--web", action="store_true", help="Open local browser UI instead of tkinter")
    return parser


def main() -> int:
    parser = create_arg_parser()
    args = parser.parse_args()

    if not 1 <= args.port <= 65535:
        parser.error("--port must be between 1 and 65535")
    if args.emulator and not args.headless:
        parser.error("--emulator is for --headless; use the emulator button in the UI")

    if args.headless:
        file_path = args.file
        if not file_path:
            if args.sample_mb is None:
                parser.error("--headless requires --file or --sample-mb")
            file_path = str(create_sample_file(args.sample_mb))
            print(f"Created sample file: {file_path}")
        if args.emulator:
            try:
                forward = setup_adb_forward(args.port, args.serial)
            except SenderError as error:
                print(f"ERROR: {error}", file=sys.stderr)
                return 2
            args.host, args.port = "127.0.0.1", forward.local_port
            print(f"Forwarded {args.host}:{args.port} to {forward.serial}:{DEFAULT_PORT}")
        options = SendOptions(
            host=args.host,
            port=args.port,
            file_path=os.path.abspath(file_path),
            alias=args.alias,
            upload_mode=args.mode,
            chunk_size_kb=max(1, args.chunk_kb),
            throttle_kbps=max(0, args.throttle),
        )

        def print_progress(sent: int, total: int) -> None:
            percent = 100 if total <= 0 else int(sent * 100 / total)
            print(f"\r{sent}/{total} bytes ({percent}%)", end="", flush=True)

        try:
            status, body, digest = send_file(options, log=print, progress=print_progress)
        except SenderError as error:
            print(f"\nERROR: {error}", file=sys.stderr)
            return 2
        print()
        print(f"SHA-256: {digest}")
        print(f"HTTP {status}: {body.decode('utf-8', 'replace').strip()}")
        return 0 if status == 200 else 1

    use_web = args.web or tk is None or (
        sys.platform == "darwin" and getattr(tk, "TkVersion", 0.0) < 8.6
    )
    if use_web:
        from localsend_web_ui import run_web_ui
        return run_web_ui(args, sys.modules[__name__])

    root = tk.Tk()
    TestSenderApp(root, args)
    root.mainloop()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
