#!/usr/bin/env bash
# Run only against a disposable emulator or dedicated Android test instance.
set -Eeuo pipefail
export LC_ALL=C
lab="${LAB_DIR:-./android-smoke}"
mkdir -p "$lab"
build="${LAB_HOST_BUILD:-41812}"
case "$build" in
  41812)
    version_pattern='11[.]18[.]0'
    url='https://pkg2.zhimg.com/zhihu-dispatch/futureve-app-market(zhihuwap64)-release-11.18.0(41812)-arm64-v8a-bangcle.apk'
    hash='1fa30844d3e4cfb3c216e7c3f8996747ba4236bf53423dcfde0446985a50273d'
    ;;
  41910)
    version_pattern='11[.]19[.]0'
    url='https://pkg2.zhimg.com/zhihu-dispatch/futureve-app-market(zhihuwap64)-release-11.19.0(41910)-arm64-v8a-bangcle.apk'
    hash='482e49b7bdeb62cc41c09fa0e0ff2e902869a57b5b7322ddb719ca91e0d3a6d8'
    ;;
  *) echo 'Unsupported stock fixture' >&2; exit 2 ;;
esac
host="$lab/zhihu-$build.apk"
receipt="$lab/install.txt"
verify() {
  printf '%s  %s\n' "$hash" "$1" | sha256sum -c
}
download() {
  local source_label=$1 source_url=$2
  echo "STOCK_APK_DOWNLOAD build=$build route=$source_label"
  if timeout 125 curl -fLsS --proto '=https' --proto-redir '=https' --retry 1 --retry-all-errors \
      --connect-timeout 12 --max-time 85 --retry-max-time 80 -o "$host.part" "$source_url" &&
      verify "$host.part"; then
    mv "$host.part" "$host"
    return 0
  fi
  rm -f "$host.part"
  return 1
}
if ! [[ -f "$host" ]]; then
  if [[ "$build" == 41910 ]]; then
    # Alternate route reaches the same official package; never accept a version/hash drift.
    download official-dispatch 'https://www.zhihu.com/client/download/1355/zhihuwap64' ||
      download pinned-cdn "$url" || exit 56
  else
    download pinned-cdn "$url" || exit 56
  fi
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
grep -qE "(^|[[:space:]])versionCode=${build}[[:space:]]" "$lab/package.txt"
grep -qE "^[[:space:]]*versionName=${version_pattern}[[:space:]]*$" "$lab/package.txt"
printf 'HOST_VERSION_VERIFIED %s\n' "$build"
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
