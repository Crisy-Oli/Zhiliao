#!/usr/bin/env bash
# Only use with the temporary GitHub-hosted AVD. Never use with a real phone.
set -Eeuo pipefail
export LC_ALL=C
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
[[ "${ANDROID_SERIAL:-}" =~ ^emulator-[0-9]+$ ]]
lab="$RUNNER_TEMP/zhiliao-lsp"
mkdir -p "$lab/Apps"
fetch() {
  curl -fLsS --retry 2 --max-time 100 --proto '=https' -o "$2" "$1"
  printf '%s  %s\n' "$3" "$2" | sha256sum -c
}
fetch https://github.com/topjohnwu/Magisk/releases/download/v30.7/Magisk-v30.7.apk "$lab/Magisk.zip" e0d32d2123532860f97123d927b1bb86c4e08e6fd8a48bfc6b5bee0afae9ebd5
fetch https://github.com/JingMatrix/Vector/releases/download/v1.10.2/LSPosed-v1.10.2-7182-zygisk-release.zip "$lab/LSPosed.zip" b8781c5703a5a27836b229830a6c09723c4eec03b2f601de66cebcb337ae04e9
# Stage the verified Magisk module-install support files omitted by the AVD boot image patch.
payload="$lab/databin"
mkdir -p "$payload"
unzip -j "$lab/Magisk.zip" 'assets/*.sh' assets/stub.apk -d "$payload"
for binary in busybox magiskboot magiskinit magiskpolicy magisk; do
  unzip -p "$lab/Magisk.zip" "lib/x86_64/lib$binary.so" > "$payload/$binary"
  test -s "$payload/$binary"
done
chmod 0755 "$payload/"*
# Use the Magisk project's documented API-35 AVD patcher.
fetch https://raw.githubusercontent.com/topjohnwu/Magisk/v30.7/scripts/host_patch.sh "$lab/host_patch.sh" 1720669a684f75fe90a7318868dd4528f2e736a5ad5363f92a3c51c848d79703
image="$ANDROID_HOME/system-images/android-35/google_apis/x86_64/ramdisk.img"
avd=$(adb emu avd name | head -1 | tr -d '\r')
[[ "$avd" =~ ^[A-Za-z0-9_.-]+$ ]]
adb push "$payload/busybox" "$lab/host_patch.sh" "$image" /data/local/tmp/
adb push "$lab/Magisk.zip" /data/local/tmp/magisk.apk
timeout 150 adb shell 'sh /data/local/tmp/host_patch.sh /data/local/tmp/ramdisk.img'
adb pull /data/local/tmp/ramdisk.img.magisk "$lab/ramdisk-patched.img"
test -s "$lab/ramdisk-patched.img"
! cmp -s "$image" "$lab/ramdisk-patched.img"
port="${ANDROID_SERIAL#emulator-}"
adb emu kill || true
for i in {1..30}; do
  adb devices | grep -q "^$ANDROID_SERIAL[[:space:]]" || break
  sleep 1
done
"$ANDROID_HOME/emulator/emulator" -avd "$avd" -ramdisk "$lab/ramdisk-patched.img" -port "$port" -accel on -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect > "$lab/rooted-emulator.log" 2>&1 &
emu=$!
trap 'kill "$emu" 2>/dev/null || true' EXIT
wait_boot() {
  local until=$((SECONDS+200))
  until timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | grep -q '^1'; do
    [[ "$SECONDS" -lt "$until" ]] || { tail -60 "$lab/rooted-emulator.log"; return 1; }
    sleep 2
  done
}
wait_boot
adb root
adb wait-for-device
adb shell 'id; ls -la /debug_ramdisk /sbin /data/adb 2>/dev/null' || true
timeout 35 adb shell 'id; magisk -v'
adb push "$payload" /data/local/tmp/lab-magisk-payload
adb shell 'mkdir -p /data/adb/magisk && chmod 700 /data/adb/magisk &&
  cp -p /data/local/tmp/lab-magisk-payload/* /data/adb/magisk/ &&
  chown -R 0:0 /data/adb/magisk &&
  chmod 755 /data/adb/magisk/* &&
  restorecon -RF /data/adb/magisk &&
  test -r /data/adb/magisk/util_functions.sh &&
  /data/adb/magisk/busybox true'
adb shell "magisk --sqlite \"INSERT OR REPLACE INTO settings (key,value) VALUES ('zygisk',1);\""
adb push "$lab/LSPosed.zip" /data/local/tmp/lab-lsposed.zip
adb shell 'magisk --install-module /data/local/tmp/lab-lsposed.zip'
adb reboot
sleep 15
wait_boot
adb root
adb wait-for-device
adb shell 'magisk -v; cat /data/adb/modules/zygisk_lsposed/module.prop'
adb logcat -d -s LSPosed LSPosed-Bridge Zygisk | tail -160
adb shell 'pidof lspd || pidof lsposed || ps -A -o PID,ARGS | grep -E "[o]rg[.]lsposed[.]lspd[.]Main|[l]spd"'
echo "LSPOSED_DAEMON_VERIFIED (not yet target process injection)"

# Re-check stock Zhihu after rooting, without any Zhihu module installed.
stock='com.zhihu.android/.app.ui.activity.LauncherActivity'
adb shell am force-stop com.zhihu.android
timeout 40 adb shell am start -W -n "$stock"
sleep 16
adb shell dumpsys activity activities | grep -Ei '(resumedactivity|mFocusedApp).*com[.]zhihu[.]android'
adb shell pidof com.zhihu.android
echo ROOTED_STOCK_APP_RESUMED
bash android-test/hosted-preflight/build-test-module.sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm path com.shatyuka.zhiliao
echo TEST_MODULE_INSTALLED_NOT_YET_ENABLED

bash android-test/hosted-preflight/verify-module-scope.sh
