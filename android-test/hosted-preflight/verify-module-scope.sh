#!/usr/bin/env bash
set -Eeuo pipefail
export LC_ALL=C
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
[[ "${ANDROID_SERIAL:-}" =~ ^emulator-[0-9]+$ ]]
adb root
timeout 35 adb wait-for-device
db=/data/adb/lspd/config/modules_config.db
adb shell "test -s '$db'; command -v sqlite3"
pkg=com.shatyuka.zhiliao
app=com.zhihu.android
apk=$(adb shell pm path "$pkg" | tr -d '\r' | sed -n 's/^package://p' | head -1)
[[ "$apk" =~ ^/data/app/[-A-Za-z0-9_~=./]+/base\.apk$ ]]
schema=$(adb shell "sqlite3 '$db' '.schema modules' '.schema scope'")
for column in module_pkg_name apk_path enabled auto_include app_pkg_name user_id; do
  grep -q "$column" <<<"$schema"
done
sql="$RUNNER_TEMP/zhiliao-scope.sql"
cat > "$sql" <<SQL
.bail on
.timeout 10000
BEGIN IMMEDIATE;
INSERT INTO modules(module_pkg_name,apk_path,enabled,auto_include) VALUES('$pkg','$apk',1,0)
ON CONFLICT(module_pkg_name) DO UPDATE SET apk_path=excluded.apk_path,enabled=1,auto_include=0;
DELETE FROM scope WHERE mid=(SELECT mid FROM modules WHERE module_pkg_name='$pkg');
INSERT INTO scope(mid,app_pkg_name,user_id) SELECT mid,'$app',0 FROM modules WHERE module_pkg_name='$pkg';
COMMIT;
SELECT module_pkg_name,enabled,app_pkg_name,user_id FROM modules JOIN scope USING(mid) WHERE module_pkg_name='$pkg';
SQL
receipt=$(adb shell "sqlite3 '$db'" < "$sql" | tr -d '\r')
grep -Fx "$pkg|1|$app|0" <<<"$receipt"
adb reboot
sleep 15
deadline=$((SECONDS+210))
until timeout 8 adb shell getprop sys.boot_completed 2>/dev/null | grep -q '^1'; do
  test "$SECONDS" -lt "$deadline"
  sleep 3
done
adb root
timeout 35 adb wait-for-device
adb shell pidof lspd
adb logcat -c
timeout 45 adb shell am start -W -n "$app/.app.ui.activity.LauncherActivity"
sleep 18
adb shell pidof "$app"
adb shell dumpsys activity activities | grep -Ei '(resumedactivity|mFocusedApp).*com[.]zhihu[.]android'
adb logcat -d -s LSPosed LSPosed-Bridge AndroidRuntime > "$RUNNER_TEMP/zhiliao-injection.log"
grep -F "$pkg" "$RUNNER_TEMP/zhiliao-injection.log" || true
grep -F 'ZHILIAO_LAB_ATTACHED versionCode=41812' "$RUNNER_TEMP/zhiliao-injection.log"
echo 'MODULE_CALLBACK_VERIFIED (not yet feed gestures)'
