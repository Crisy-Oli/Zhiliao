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
fetch https://raw.githubusercontent.com/newbit1/rootAVD/c8638d0ee386017d9f1a0ed5247bb6f0749bbcff/rootAVD.sh "$lab/rootAVD.sh" 78a49802a896962324fa090153740aab3eb017a1231ab96d809017590271afec
fetch https://github.com/topjohnwu/Magisk/releases/download/v27.0/Magisk-v27.0.apk "$lab/Magisk.zip" f511bd33d3242911d05b0939f910a3133ef2ba0e0ff1e098128f9f3cd0c16610
fetch https://github.com/LSPosed/LSPosed/releases/download/v1.9.2/LSPosed-v1.9.2-7024-zygisk-release.zip "$lab/LSPosed.zip" 0ebc6bcb465d1c4b44b7220ab5f0252e6b4eb7fe43da74650476d2798bb29622
# Only use the pinned local Magisk asset; do not choose versions over the network.
sed -i '/^CheckAVDIsOnline() {/a\    AVDIsOnline=false; export AVDIsOnline; return 0' "$lab/rootAVD.sh"
image=system-images/android-34/google_apis/x86_64/ramdisk.img
before=$(sha256sum "$ANDROID_HOME/$image")
avd=$(adb emu avd name | head -1 | tr -d '\r')
[[ "$avd" =~ ^[A-Za-z0-9_.-]+$ ]]
timeout 240 bash "$lab/rootAVD.sh" "$image" </dev/null
after=$(sha256sum "$ANDROID_HOME/$image")
[[ "$before" != "$after" ]]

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
adb root
adb wait-for-device
timeout 35 adb shell 'id; magisk -v'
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
adb shell 'pidof lspd || pidof lsposed'
echo "LSPOSED_DAEMON_VERIFIED (not yet target process injection)"
