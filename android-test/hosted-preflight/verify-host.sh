#!/usr/bin/env bash
# Run only against a disposable emulator or dedicated Android test instance.
set -Eeuo pipefail
export LC_ALL=C
lab="${LAB_DIR:-./android-smoke}"
mkdir -p "$lab"
host="$lab/zhihu-41812.apk"
receipt="$lab/install.txt"
# Pinned official CDN asset; the public /client/download route moves with releases.
url='https://pkg2.zhimg.com/zhihu-dispatch/futureve-app-market(zhihuwap64)-release-11.18.0(41812)-arm64-v8a-bangcle.apk'
hash='1fa30844d3e4cfb3c216e7c3f8996747ba4236bf53423dcfde0446985a50273d'
if ! [[ -f "$host" ]]; then
  curl -fLsS --proto '=https' --retry 2 --max-time 180 -o "$host.part" "$url"
  printf '%s  %s\n' "$hash" "$host.part" | sha256sum -c
  mv "$host.part" "$host"
fi
printf '%s  %s\n' "$hash" "$host" | sha256sum -c
if [[ "${1:-}" = --checksum-only ]]; then exit; fi
: "${ANDROID_SERIAL:?Provide a dedicated test ADB serial}"
adb -s "$ANDROID_SERIAL" shell getprop ro.product.cpu.abilist | tee "$lab/abi.txt"
grep -q 'arm64-v8a' "$lab/abi.txt"
adb shell getprop ro.build.version.release
adb shell getprop ro.dalvik.vm.native.bridge
host_p='com.zhihu.android'
date -u '+%FT%TZ' > "$receipt"
timeout 160 adb -s "$ANDROID_SERIAL" install --no-streaming -r "$host" | tee -a "$receipt"
grep -q '^Success' "$receipt"
adb -s "$ANDROID_SERIAL" shell dumpsys package "$host_p" > "$lab/package.txt"
grep -qE '(^|[[:space:]])versionCode=41812[[:space:]]' "$lab/package.txt"
grep -qE '^[[:space:]]*versionName=11[.]18[.]0[[:space:]]*$' "$lab/package.txt"
adb -s "$ANDROID_SERIAL" shell am force-stop "$host_p"
component=$(adb -s "$ANDROID_SERIAL" shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER "$host_p" | tr -d '\r' | tail -1)
printf 'Resolved launcher: %s\n' "$component"
if [[ "$component" == "$host_p/"* ]]; then timeout 35 adb -s "$ANDROID_SERIAL" shell am start -W -n "$component" || true; fi
sleep 18
adb -s "$ANDROID_SERIAL" shell dumpsys activity activities > "$lab/activities.txt"
adb -s "$ANDROID_SERIAL" exec-out screencap -p > "$lab/baseline.png"
adb -s "$ANDROID_SERIAL" logcat -d -s AndroidRuntime LSPosed LSPosed-Bridge > "$lab/runtime.txt"
adb -s "$ANDROID_SERIAL" shell pidof "$host_p" || true
adb -s "$ANDROID_SERIAL" shell dumpsys activity exit-info "$host_p" | head -60 || true
adb -s "$ANDROID_SERIAL" logcat -d -s ActivityTaskManager ActivityManager AndroidRuntime libc DEBUG |
  grep -Ei 'com[.]zhihu[.]android|Fatal signal|FATAL EXCEPTION|houdini|nativebridge' | tail -65 || true
grep -Ei '(resumedactivity|mFocusedApp).*com[.]zhihu[.]android' "$lab/activities.txt" || true
grep -Ei 'FATAL EXCEPTION|Process: com[.]zhihu[.]android|UnsatisfiedLinkError|Fatal signal' "$lab/runtime.txt" | tail -30 || true
adb -s "$ANDROID_SERIAL" shell dumpsys window | grep -E 'mCurrentFocus|mFocusedApp' | tail -12 || true
adb -s "$ANDROID_SERIAL" logcat -d -b crash | grep -Ei 'Cmdline: com[.]zhihu[.]android|backtrace:|#[0-9]+ pc .*([.]so|com[.]zhihu[.]android)|signal 11' | tail -75 || true
if grep -Ei '(resumedactivity|mFocusedApp).*com[.]zhihu[.]android' "$lab/activities.txt" && adb -s "$ANDROID_SERIAL" shell pidof "$host_p"; then
  echo STOCK_APP_RESUMED
else
  echo STOCK_APP_DID_NOT_REMAIN_IN_FOREGROUND
  exit 12
fi
