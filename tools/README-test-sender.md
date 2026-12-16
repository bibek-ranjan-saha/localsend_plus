# LocalSend Plus test sender

`localsend_test_sender.py` is a small desktop GUI that behaves like the mobile
LocalSend sender. Use it to test the TV receiver without a phone, or when the
emulator cannot be discovered over the network.

It performs the real LocalSend v2 flow:

1. `GET /api/localsend/v2/info`
2. `POST /api/localsend/v2/prepare-upload` with a SHA-256 checksum
3. `POST /api/localsend/v2/upload`

The default upload mode is **chunked**, matching the current official mobile
app (`Transfer-Encoding: chunked`, no `Content-Length`). The legacy
`Content-Length` mode is included only for comparison/debugging.

## Run

From the repository root:

**macOS / Linux:**

```bash
python3 tools/localsend_test_sender.py
```

**Windows (PowerShell):**

```powershell
python tools/localsend_test_sender.py
```

Or double-click `tools\run-test-sender.bat` on Windows. Use `--web` to force the local browser UI (`tools/localsend_web_ui.py`), which is also used automatically on macOS when Tk is older than 8.6 or `tkinter` is unavailable.

Requirements: Python 3.9+ (with `tkinter` for the desktop GUI, or any browser for `--web`) and `adb` only if you are testing the emulator.

## Test the emulator

1. Start the Android TV emulator.
2. Run the GUI.
3. Click **Use emulator (adb forward)**.
   This runs `adb forward tcp:53317 tcp:53317` and opens the installed app.
4. Click **Check receiver**. You should see the TV's alias.
5. Set **Sample MB** (presets `2`–`2048` MB or any custom size up to `10240` MB) and click **Create sample file**, or choose any existing file.
6. For watching the receiving animation, set **Throttle KB/s** to something
   like `512`. Leave it at `0` for full speed.
7. Click **Send file**.

If `adb` is not on `PATH`, the tool also looks in `local.properties`, the
standard Android SDK folder, and `ANDROID_HOME`.

## Test a real TV

Enter the TV's IP address and port `53317`, click **Check receiver**, then send.
The PC and TV must be on the same LAN and the TV must be receiving.

## Results

- `HTTP 200` — the receiver accepted the file and the SHA-256 matched.
- `HTTP 422` — bytes arrived but the receiver's checksum check failed. This is
  the error the chunked decoder fix is intended to eliminate.
- Other errors are shown in the log and status line.

## Auto-accept

The test emulator currently has **Auto accept** enabled so a transfer starts
immediately. To test the incoming accept/reject banner, turn Auto accept off in
the TV app's Settings. The app's normal default is off; that default was not
changed in the app code.

## Headless use

For scripted checks (macOS / Linux):

```bash
python3 tools/localsend_test_sender.py --headless \
  --host 127.0.0.1 --port 53317 \
  --file /path/to/file.bin \
  --mode chunked --throttle 0
```

On Windows PowerShell:

```powershell
python tools/localsend_test_sender.py --headless `
  --host 127.0.0.1 --port 53317 `
  --file C:\path\to\file.bin `
  --mode chunked --throttle 0
```

Exit code `0` means HTTP 200. `1` means the receiver returned an error
(including `422` checksum failure). `2` means the sender could not complete the
request.
