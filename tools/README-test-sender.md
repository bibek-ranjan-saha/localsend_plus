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
   The sender opens LocalSend Plus on the TV emulator and forwards a host port
   to the TV receiver on port `53317`. If the Pixel and TV emulators are both
   online, it chooses the TV. Use `--serial SERIAL` to select a specific device.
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

On the TV, open **Settings → Network** and turn **Auto accept** off.
Under **Notifications**, turn **Notify on incoming transfer** on. Return to Home
and check it says **Ready to receive files**. On Android 17, allow Local Network
access when Android prompts, or enable it under the app’s system permissions.
Click **Send file** in the Python
tool, then capture the incoming card before choosing **Accept**. The receiver
gives you up to 60 seconds to accept. Use **Throttle KB/s** to keep transfer
progress visible long enough to capture after accepting.

## Headless use

For an incoming request with a 2 MB sample and a slower transfer:

```bash
python3 tools/localsend_test_sender.py --headless --emulator --sample-mb 2 --alias "Pixel 7a" --throttle 256
```

To use a specific receiver address:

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
(including `422` checksum failure) during upload. `2` means setup or sending
failed before an upload result was available, including a declined approval.
