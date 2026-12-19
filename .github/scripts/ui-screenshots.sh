#!/usr/bin/env bash
# Installs the debug build on an emulator and captures the main screens at TV
# size (1920x1080, 960x540dp) and phone size (1080x2400, about 411x914dp).
# Run by .github/workflows/ui-screenshots.yml inside the emulator runner.
set -eu

PKG=com.crazylabs.localsendplus
OUT=screenshots
mkdir -p "$OUT"

log() { echo "== $*"; }
shot() {
  sleep "${2:-4}"
  local tmp="$OUT/$1.png.tmp"
  adb exec-out screencap -p > "$tmp"
  python3 - "$tmp" "$dimensions" <<'PYTHON'
import struct, sys
with open(sys.argv[1], "rb") as image:
    header = image.read(24)
if not header.startswith(b"\x89PNG\r\n\x1a\n") or len(header) < 24:
    sys.exit("Invalid screenshot")
actual = "%dx%d" % struct.unpack(">II", header[16:24])
if actual != sys.argv[2]:
    sys.exit(f"{sys.argv[1]} is {actual}, expected {sys.argv[2]}")
PYTHON
  mv "$tmp" "$OUT/$1.png"
  log "captured $1 ($dimensions)"
}
key() { adb shell input keyevent "$1"; sleep 1; }
start_app() { adb shell am start -W -n "$PKG/.MainActivity" "$@" > /dev/null; }


# Resolve Compose labels from the current accessibility tree so screenshots
# keep targeting the right controls when spacing, fonts or insets change.
tap_label() {
  local point
  for attempt in 1 2 3; do
    adb shell uiautomator dump /data/local/tmp/screen.xml >/dev/null
    point=$(adb exec-out cat /data/local/tmp/screen.xml | python3 -c '
import re, sys, xml.etree.ElementTree as ET
for node in ET.parse(sys.stdin).iter("node"):
    if any(sys.argv[1] in node.get(key, "").splitlines() for key in ("text", "content-desc")):
        l, t, r, b = map(int, re.findall(r"-?[0-9]+", node.get("bounds")))
        if r > l and b > t:
            print((l+r)//2, (t+b)//2)
            break
' "$1")
    if [ -n "$point" ]; then
      adb shell input tap $point
      return
    fi
    sleep 1
  done
  echo "Could not find $1" >&2
  return 1
}

transfer_shots() {
  local prefix=$1 sender
  adb forward tcp:53317 tcp:53317
  timeout 150 python3 tools/localsend_test_sender.py --headless --host 127.0.0.1 \
    --file /tmp/beach-day.mp4 --alias "Pixel 8" --throttle 256 > "$OUT/$prefix-sender.log" 2>&1 &
  sender=$!
  shot "$prefix-5-incoming" 10
  tap_label Accept
  shot "$prefix-6-receiving" 6
  kill "$sender" 2>/dev/null || true
  adb shell am force-stop "$PKG"
}

APK=$(ls app/build/outputs/apk/mobile/debug/*x86_64*.apk 2>/dev/null | head -1)
[ -z "$APK" ] && APK=$(ls app/build/outputs/apk/mobile/debug/*.apk | head -1)
log "installing $APK"
adb install -r -g "$APK"

# Skip onboarding: write the app's prefs before its first launch. run-as can
# read a world-readable file in /data/local/tmp.
cat > /tmp/localsend_prefs.xml <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="device_name">Pixel 6</string>
    <boolean name="first_launch_done" value="true" />
    <boolean name="receive_enabled" value="true" />
</map>
XML
adb push /tmp/localsend_prefs.xml /data/local/tmp/localsend_prefs.xml
adb shell chmod 644 /data/local/tmp/localsend_prefs.xml
adb shell run-as "$PKG" mkdir -p shared_prefs
adb shell run-as "$PKG" cp /data/local/tmp/localsend_prefs.xml shared_prefs/localsend_prefs.xml

# A few files in the receive folder so "Received files" has something to show.
RECV="/sdcard/Android/data/$PKG/files/LocalSend"
adb shell mkdir -p "$RECV"
for f in beach-holiday.mp4 family-picture.png road-trip-song.mp3; do
  adb push "/tmp/$f" "$RECV/$f"
  sleep 1
done

# Keep system "app isn't responding" dialogs (the emulator's own launcher is
# slow on CI) from covering the screenshots.
adb shell settings put global hide_error_dialogs 1
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null
sleep 5

# Each screen starts from a cold launch so one step cannot affect the next.
fresh() { adb shell am force-stop "$PKG"; sleep 1; start_app "$@"; }

# Pixel 6 starts in portrait. wm size is always expressed in the device's
# natural orientation, even when the display is locked to landscape.
dimensions=1080x2400
adb shell wm user-rotation lock 0
adb shell wm size "$dimensions"
adb shell wm density 420
adb shell cmd uimode night no
sleep 2
fresh
shot phone-1-home 8
fresh --es navigate_to send
shot phone-2-send 8
fresh --es navigate_to files
shot phone-3-files 6
adb shell cmd uimode night yes
fresh
shot phone-4-home-dark 8
# Keep the test transfer running long enough to capture progress.
ffmpeg -loglevel error -y -stream_loop -1 -i /tmp/beach-holiday.mp4 -c copy -fs 8M /tmp/beach-day.mp4
transfer_shots phone
sed -i 's/Pixel 6/Living Room TV/' /tmp/localsend_prefs.xml
adb push /tmp/localsend_prefs.xml /data/local/tmp/localsend_prefs.xml
adb shell run-as "$PKG" cp /data/local/tmp/localsend_prefs.xml shared_prefs/localsend_prefs.xml

dimensions=1920x1080
adb shell wm size 1080x1920
adb shell wm density 320
adb shell wm user-rotation lock 1
sleep 2

for theme in dark light; do
  if [ "$theme" = dark ]; then adb shell cmd uimode night yes; else adb shell cmd uimode night no; fi
  sleep 2
  fresh
  shot "tv-$theme-1-home" 8
  key KEYCODE_DPAD_RIGHT
  shot "tv-$theme-2-focus-right" 2
  key KEYCODE_DPAD_LEFT
  key KEYCODE_DPAD_CENTER
  shot "tv-$theme-3-send-device" 8
  fresh --es navigate_to files
  shot "tv-$theme-4-files" 6
done
adb shell cmd uimode night yes
fresh
sleep 6

transfer_shots tv

# ── SFTP: browse a real server and play from it ───────────────────────────
# The server address is saved ahead (only the password is encrypted), so the
# app opens straight to the password field. Gboard is disabled so typing with
# adb never brings up an on-screen keyboard over the screenshots.
cat > /tmp/sftp_profile.xml <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="host">10.0.2.2</string>
    <int name="port" value="2222" />
    <string name="username">tvtest</string>
    <string name="remote_path">/home/tvtest/media</string>
</map>
XML
adb push /tmp/sftp_profile.xml /data/local/tmp/sftp_profile.xml
adb shell chmod 644 /data/local/tmp/sftp_profile.xml
adb shell am force-stop "$PKG"
adb shell run-as "$PKG" cp /data/local/tmp/sftp_profile.xml shared_prefs/sftp_profile.xml
adb shell pm disable-user --user 0 com.google.android.inputmethod.latin > /dev/null 2>&1 || true

fresh --es navigate_to files
sleep 5
# Try the visible tools first. A permission banner can push them below the fold.
if ! tap_label SFTP; then
  adb shell input swipe 900 860 900 340 550
  sleep 2
  tap_label SFTP
fi
shot sftp-1-password 4
adb shell input text tvpass123
key KEYCODE_DPAD_DOWN
key KEYCODE_DPAD_DOWN
shot sftp-2-form-filled 1
tap_label Connect
shot sftp-3-list 8
key KEYCODE_DPAD_DOWN
shot sftp-4-list-focus 1
tap_label beach-holiday.mp4
shot sftp-5-video 10
key KEYCODE_DPAD_UP
shot sftp-6-video-controls 2
key KEYCODE_BACK
sleep 2
tap_label family-picture.png
shot sftp-7-picture 8
key KEYCODE_BACK
sleep 2
tap_label road-trip-song.mp3
shot sftp-8-song 8
key KEYCODE_BACK
sleep 2
adb shell am force-stop "$PKG"

adb shell wm size reset
adb shell wm density reset
adb shell wm user-rotation free
adb logcat -d -s AndroidRuntime:E > "$OUT/crash-log.txt" 2>&1
log "done"
ls -la "$OUT"
exit 0
