#!/usr/bin/env bash
set -euo pipefail

app_package=io.github.crudoyo.nuvioreseq.de.account
app_apk=app/build/outputs/apk/full/debug/app-full-universal-debug.apk
test_apk=$(find app/build/outputs/apk/androidTest/full/debug -name '*.apk' -print -quit)
adb install -t "$app_apk"
adb install -t "$test_apk"
adb shell input keyevent KEYCODE_WAKEUP
adb shell am instrument -w -r \
    -e class com.nuvio.tv.ui.screens.account.AccountStartupTvTest \
    "$app_package.test/androidx.test.runner.AndroidJUnitRunner" | tee account-startup.log
if ! grep -q '^INSTRUMENTATION_STATUS_CODE: 0' account-startup.log ||
   ! grep -q '^OK (1 test)' account-startup.log; then
    adb logcat -d -s AndroidRuntime
    exit 1
fi
