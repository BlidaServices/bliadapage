#!/bin/bash
set +e
ui() { python3 .github/scripts/ui.py "$@"; }
log() { echo "=== $1 ==="; cat "$RUNNER_TEMP/$1.txt" 2>/dev/null | head -80; }
snap() { ui screenshot "$1"; ui list > "$RUNNER_TEMP/$1.txt"; log "$1"; }

adb shell ime enable com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME
adb shell ime set com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME
adb shell am start -W -a android.settings.INPUT_METHOD_SETTINGS
sleep 3
adb shell input tap 400 680
sleep 3
ui tap "Languages" exact
sleep 3
ui tap "Add keyboard" exact
sleep 3
ui tapdesc "Search for a language" exact
sleep 2
adb shell input text Arabic
sleep 3
snap s4-search-ar

ui tap "Arabic" exact
sleep 3
snap s5-after-ar

ui tap "Add keyboard" exact
sleep 3
ui tapdesc "Search for a language" exact
sleep 2
adb shell input text French
sleep 3
snap s6-search-fr

ui tap "French" exact
sleep 3
snap s7-after-fr

adb shell dumpsys input_method | grep -iE 'mCurSubtype|subtype' | head -30
