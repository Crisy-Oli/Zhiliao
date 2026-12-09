#!/usr/bin/env bash
# Only use with the temporary GitHub-hosted AVD. Never use with a real phone.
set -Eeuo pipefail
export LC_ALL=C
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
[[ "${ANDROID_SERIAL:-}" =~ ^emulator-[0-9]+$ ]]
# shellcheck source=wait-root-shell.sh
source "$(dirname "$0")/wait-root-shell.sh"
lab="$RUNNER_TEMP/zhiliao-lsp"
mkdir -p "$lab/Apps"
fetch() {
  curl -fLsS --retry 2 --max-time 100 --proto '=https' -o "$2" "$1"
  printf '%s  %s\n' "$3" "$2" | sha256sum -c
}
fetch https://gitlab.com/newbit/rootAVD/-/raw/613caa44371f85e1a461bc030e07ddc2d71afe32/rootAVD.sh "$lab/rootAVD.sh" f69e5524b3fab04abd9ad8a1a6a9053e3b4244228b4194379069ed0b7c9df036
fetch https://github.com/topjohnwu/Magisk/releases/download/v27.0/Magisk-v27.0.apk "$lab/Magisk.zip" f511bd33d3242911d05b0939f910a3133ef2ba0e0ff1e098128f9f3cd0c16610
fetch https://github.com/JingMatrix/Vector/releases/download/v1.10.2/LSPosed-v1.10.2-7182-zygisk-release.zip "$lab/LSPosed.zip" b8781c5703a5a27836b229830a6c09723c4eec03b2f601de66cebcb337ae04e9
# Stage the verified Magisk module-install support files omitted by the AVD boot image patch.
payload="$lab/databin"
mkdir -p "$payload"
unzip -j "$lab/Magisk.zip" 'assets/*.sh' assets/stub.apk -d "$payload"
for binary in busybox magiskboot magiskinit magiskpolicy magisk64; do
  unzip -p "$lab/Magisk.zip" "lib/x86_64/lib$binary.so" > "$payload/$binary"
  test -s "$payload/$binary"
done
chmod 0755 "$payload/"*
# Only use the pinned local Magisk asset; do not choose versions over the network.
sed -i '/^CheckAVDIsOnline() {/a\    AVDIsOnline=false; export AVDIsOnline; return 0' "$lab/rootAVD.sh"
# This headless lab uses the Magisk CLI, not its optional manager UI.
# Upstream retries "adb install Apps/*" forever if the guest disconnects
# before providing a manager APK. Boot patch integrity is verified separately.
test "$(grep -c '^install_apps() {' "$lab/rootAVD.sh")" = 1
sed -i '/^install_apps() {/a\    return 0' "$lab/rootAVD.sh"
bash -n "$lab/rootAVD.sh"
image=system-images/android-35/google_apis/x86_64/ramdisk.img
before=$(sha256sum "$ANDROID_HOME/$image")
avd=$(adb emu avd name | head -1 | tr -d '\r')
[[ "$avd" =~ ^[A-Za-z0-9_.-]+$ ]]
timeout 240 bash "$lab/rootAVD.sh" "$image" </dev/null
test -s "$ANDROID_HOME/$image"
after=$(sha256sum "$ANDROID_HOME/$image")
if [[ "$before" == "$after" ]]; then
  echo 'ROOTAVD_BOOT_IMAGE_UNCHANGED' >&2
  exit 1
fi

port="${ANDROID_SERIAL#emulator-}"
adb emu kill || true
for i in {1..30}; do
  adb devices | grep -q "^$ANDROID_SERIAL[[:space:]]" || break
  sleep 1
done
"$ANDROID_HOME/emulator/emulator" -avd "$avd" -port "$port" -accel on -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect > "$lab/rooted-emulator.log" 2>&1 &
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
wait_root_shell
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
wait_root_shell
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
export LAB_TEST_PLAN="${LAB_TEST_PLAN:-startup_benchmark}"
case "$LAB_TEST_PLAN" in
  settings_binding|settings_ui|hook_inventory) ;;
  startup_benchmark) python3 android-test/hosted-preflight/startup_benchmark.py prime ;;
  home_search) bash android-test/hosted-preflight/inspect-home.sh scope_off || echo "HOME_SCOPE_OFF_BLOCKED status=$?" ;;
  *) exit 2 ;;
esac
case "${LAB_HOST_BUILD:-41812}" in
  41812|41910) ;;
  *) exit 2 ;;
esac
bash android-test/hosted-preflight/build-test-module.sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm path com.shatyuka.zhiliao
echo TEST_MODULE_INSTALLED_NOT_YET_ENABLED

bash android-test/hosted-preflight/verify-module-scope.sh
