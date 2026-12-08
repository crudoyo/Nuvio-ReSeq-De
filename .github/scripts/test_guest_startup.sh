#!/usr/bin/env bash
set -euo pipefail

app_package=io.github.crudoyo.nuvioreseq.de
app_apk=app/build/outputs/apk/full/debug/app-full-universal-debug.apk
test_apk=$(find app/build/outputs/apk/androidTest/full/debug -name '*.apk' -print -quit)
adb install -t "$app_apk"
adb install -t "$test_apk"
adb shell input keyevent KEYCODE_WAKEUP
adb shell am instrument -w -r \
    -e class com.nuvio.tv.ui.screens.account.GuestStartupTvTest \
    "$app_package.test/androidx.test.runner.AndroidJUnitRunner" | tee guest-startup.log
if ! grep -q '^INSTRUMENTATION_STATUS_CODE: 0' guest-startup.log ||
   ! grep -q '^OK (1 test)' guest-startup.log; then
    adb logcat -d -s AndroidRuntime
    exit 1
fi
