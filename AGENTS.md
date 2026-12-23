# AGENTS.md (BlidaKeyboard / this app only)

Scope: apply these instructions only to this project (`rkr.simplekeyboard.inputmethod`, BlidaKeyboard). Do not apply them to other apps/projects.

## Build artifact
- Latest APK: `https://github.com/BlidaServices/bliadapage/releases/download/latest/BlidaKeyboard.apk`

## Download + install (Termux)
Use this flow when the user asks to install/update this app:

```sh
PKG="rkr.simplekeyboard.inputmethod"
APK_URL="https://github.com/BlidaServices/bliadapage/releases/download/latest/BlidaKeyboard.apk"
APK_PATH="$HOME/BlidaKeyboard.apk"

curl -L -o "$APK_PATH" "$APK_URL"

# Preferred on Android/Termux: open installer UI
termux-open "$APK_PATH" >/dev/null 2>&1 || true

# If adb is available and a device is connected, this can install directly:
# adb install -r "$APK_PATH"
```

Notes:
- `pm install` may fail without root on Android; prefer `termux-open` or `adb`.
- This is only for BlidaKeyboard (`rkr.simplekeyboard.inputmethod`).

## Monitor errors (this app only)
When monitoring runtime issues for this app only, filter logs by package/tag:

```sh
PKG="rkr.simplekeyboard.inputmethod"
# Clear old logs then watch this app
logcat -c 2>/dev/null || true
logcat --pid="$(pidof "$PKG" 2>/dev/null)" 2>/dev/null
```

Fallback when PID is unavailable:

```sh
logcat | grep -i "rkr.simplekeyboard.inputmethod\|LatinIME\|AndroidRuntime"
```

If a crash occurs, capture a short report:

```sh
logcat -d | grep -B 20 -A 120 -i "FATAL EXCEPTION\|AndroidRuntime\|rkr.simplekeyboard.inputmethod" | tail -n 200
```
