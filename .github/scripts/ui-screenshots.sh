#!/usr/bin/env bash
# Installs the debug build on an emulator and captures the main screens at TV
# size (1920x1080, 960x540dp) and phone size (1080x2340, about 411x891dp).
# Run by .github/workflows/ui-screenshots.yml inside the emulator runner.
set -u

PKG=com.crazylabs.localsendplus
OUT=screenshots
mkdir -p "$OUT"

log() { echo "== $*"; }
shot() { sleep "${2:-4}"; adb exec-out screencap -p > "$OUT/$1.png"; log "captured $1"; }
key() { adb shell input keyevent "$1"; sleep 1; }
start_app() { adb shell am start -W -n "$PKG/.MainActivity" "$@" > /dev/null; }

APK=$(ls app/build/outputs/apk/debug/*x86_64*.apk 2>/dev/null | head -1)
[ -z "$APK" ] && APK=$(ls app/build/outputs/apk/debug/*.apk | head -1)
log "installing $APK"
adb install -r -g "$APK"

# Skip onboarding: write the app's prefs before its first launch. run-as can
# read a world-readable file in /data/local/tmp.
cat > /tmp/localsend_prefs.xml <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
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
for f in holiday-clip.mp4 family-photo.jpg road-trip-mix.mp3 recipe-book.pdf; do
  adb shell "head -c 3145728 /dev/urandom > $RECV/$f"
  sleep 1
done

# ── TV size ────────────────────────────────────────────────────────────────
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
adb shell wm size 1920x1080
adb shell wm density 320
sleep 2

start_app
shot tv-1-home 8
key KEYCODE_DPAD_RIGHT
shot tv-2-home-focus-moved 2
key KEYCODE_DPAD_LEFT

key KEYCODE_DPAD_CENTER
shot tv-3-send-device 6
key KEYCODE_BACK
sleep 2

start_app --es navigate_to files
shot tv-4-files 5
key KEYCODE_BACK
sleep 2

# Incoming request from the bundled test sender, through adb port forwarding.
adb forward tcp:53317 tcp:53317
head -c 8388608 /dev/urandom > /tmp/beach-day.mp4
timeout 150 python3 tools/localsend_test_sender.py --headless --host 127.0.0.1 \
  --file /tmp/beach-day.mp4 --alias "Pixel 8" --throttle 256 > "$OUT/sender.log" 2>&1 &
SENDER=$!
shot tv-5-incoming 10
key KEYCODE_DPAD_CENTER
shot tv-6-receiving 6
kill "$SENDER" 2>/dev/null
sleep 3
adb shell am force-stop "$PKG"

# ── Phone size ─────────────────────────────────────────────────────────────
adb shell settings put system user_rotation 0
adb shell wm size 1080x2340
adb shell wm density 420
sleep 2

start_app
shot phone-1-home 8
start_app --es navigate_to send
shot phone-2-send 6
key KEYCODE_BACK
start_app --es navigate_to files
shot phone-3-files 5

adb shell wm size reset
adb shell wm density reset
adb logcat -d -s AndroidRuntime:E > "$OUT/crash-log.txt" 2>&1
log "done"
ls -la "$OUT"
exit 0
