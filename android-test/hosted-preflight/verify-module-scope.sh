#!/usr/bin/env bash
set -Eeuo pipefail
export LC_ALL=C
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
[[ "${ANDROID_SERIAL:-}" =~ ^emulator-[0-9]+$ ]]
# shellcheck source=wait-root-shell.sh
source "$(dirname "$0")/wait-root-shell.sh"
wait_root_shell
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
# Only seed test app's module switches, never accept app consent or signing prompts.
adb shell am force-stop "$app"
pref="$RUNNER_TEMP/zhiliao_preferences.xml"
cat > "$pref" <<'PREF'
<?xml version="1.0" encoding="utf-8" standalone="yes" ?>
<map>
  <boolean name="switch_mainswitch" value="true" />
  <boolean name="switch_feedad" value="true" />
  <boolean name="switch_autorefresh" value="true" />
  <boolean name="switch_launchad" value="true" />
  <boolean name="switch_nextanswer" value="true" />
</map>
PREF
adb push "$pref" /data/local/tmp/zhiliao-lab-preferences.xml
adb shell 'set -e
  data=/data/user/0/com.zhihu.android
  dst=$data/shared_prefs/zhiliao_preferences.xml
  ctx=$(ls -Zd "$data" | cut -d " " -f1)
  user=$(stat -c "%u:%g" "$data")
  mkdir -p "$data/shared_prefs"
  cp /data/local/tmp/zhiliao-lab-preferences.xml "$dst"
  chown "$user" "$data/shared_prefs" "$dst"
  chmod 0771 "$data/shared_prefs"
  chmod 0600 "$dst"
  chcon "$ctx" "$data/shared_prefs" "$dst"'
echo ZHILIAO_HOME_TEST_PREFERENCES_SET
adb reboot
sleep 15
deadline=$((SECONDS+210))
until timeout 8 adb shell getprop sys.boot_completed 2>/dev/null | grep -q '^1'; do
  test "$SECONDS" -lt "$deadline"
  sleep 3
done
wait_root_shell
adb shell pidof lspd
adb logcat -c
timeout 45 adb shell am start -W -n "$app/.app.ui.activity.LauncherActivity"
sleep 18
adb shell pidof "$app"
adb shell dumpsys activity activities | grep -Ei '(resumedactivity|mFocusedApp).*com[.]zhihu[.]android'
adb logcat -d -s LSPosed LSPosed-Bridge AndroidRuntime > "$RUNNER_TEMP/zhiliao-injection.log"
grep -F "$pkg" "$RUNNER_TEMP/zhiliao-injection.log" || true
grep -F "ZHILIAO_LAB_ATTACHED versionCode=${LAB_HOST_BUILD:-41812}" "$RUNNER_TEMP/zhiliao-injection.log"
echo 'MODULE_CALLBACK_VERIFIED (not yet feed gestures)'

settings_ok=true
if [[ "${LAB_TEST_PLAN:-home_search}" == startup_benchmark ]]; then
  python3 android-test/hosted-preflight/startup_benchmark.py on
elif [[ "${LAB_TEST_PLAN:-home_search}" == hook_inventory ]]; then
  adb logcat -d -v brief -s ZhLabHooks:I '*:S' > "$RUNNER_TEMP/zhiliao-hook-on.log"
  if ! python3 android-test/hosted-preflight/hook_inventory.py on "$RUNNER_TEMP/zhiliao-hook-on.log"; then
    settings_ok=false
  fi
elif [[ "${LAB_TEST_PLAN:-home_search}" != home_search ]]; then
  if grep -F 'ZHILIAO_LAB_SETTINGS_HOOK_REGISTERED' "$RUNNER_TEMP/zhiliao-injection.log"; then
    echo 'SETTINGS_BINDING_REGISTERED_ON_HOST_NOT_UI_TESTED'
  else
    settings_ok=false
    echo 'SETTINGS_BINDING_NOT_REGISTERED'
  fi
  if [[ "$settings_ok" == true && "${LAB_TEST_PLAN:-home_search}" == settings_ui ]]; then
    if ! bash android-test/hosted-preflight/inspect-settings.sh module_on; then
      settings_ok=false
      echo 'SETTINGS_UI_MODULE_ON_INCONCLUSIVE'
    fi
  fi
else
  bash android-test/hosted-preflight/inspect-home.sh module_on || echo "HOME_MODULE_ON_BLOCKED status=$?"

  # Fixed tags, no item contents, credentials or network traffic.
  trace="$RUNNER_TEMP/zhiliao-module-on-trace.log"
  adb logcat -d -v monotonic -s ZhLabFeed:I ZhLabGesture:I '*:S' > "$trace"
  tail -120 "$trace"
  python3 android-test/hosted-preflight/trace_evidence.py "$trace"
fi

# Restore scope OFF without clearing Zhihu's data, then do the same warm-start check.
# This control shares the same onboarding state and Android reboot as module_on.
cat > "$sql" <<SQL
.bail on
.timeout 10000
BEGIN IMMEDIATE;
DELETE FROM scope WHERE mid=(SELECT mid FROM modules WHERE module_pkg_name='$pkg') AND app_pkg_name='$app';
SELECT count(*) FROM scope JOIN modules USING(mid) WHERE module_pkg_name='$pkg' AND app_pkg_name='$app';
COMMIT;
SQL
test "$(adb shell "sqlite3 '$db'" < "$sql" | tr -d '\r')" = 0
adb reboot
sleep 15
deadline=$((SECONDS+210))
until timeout 8 adb shell getprop sys.boot_completed 2>/dev/null | grep -q '^1'; do
  test "$SECONDS" -lt "$deadline"
  sleep 3
done
wait_root_shell
adb shell pidof lspd
test "$(adb shell "sqlite3 '$db' \"SELECT count(*) FROM scope JOIN modules USING(mid) WHERE module_pkg_name='$pkg' AND app_pkg_name='$app';\"" | tr -d '\r')" = 0
adb logcat -c
timeout 45 adb shell am start -W -n "$app/.app.ui.activity.LauncherActivity"
sleep 18
adb shell pidof "$app"
if adb logcat -d -s LSPosed LSPosed-Bridge | grep -F "ZHILIAO_LAB_ATTACHED versionCode="; then
  echo 'WARM_STOCK_CONTROL_TAINTED_BY_MODULE'
  exit 23
fi
echo 'WARM_STOCK_SCOPE_OFF_VERIFIED'
if [[ "${LAB_TEST_PLAN:-home_search}" == startup_benchmark ]]; then
  python3 android-test/hosted-preflight/startup_benchmark.py off
elif [[ "${LAB_TEST_PLAN:-home_search}" == home_search ]]; then
  bash android-test/hosted-preflight/inspect-home.sh scope_off_after || echo "HOME_SCOPE_OFF_AFTER_BLOCKED status=$?"
else
  if adb logcat -d -s LSPosed LSPosed-Bridge | grep -F 'ZHILIAO_LAB_SETTINGS_HOOK_REGISTERED'; then
    echo 'WARM_STOCK_CONTROL_TAINTED_BY_SETTINGS_HOOK'
    exit 23
  fi
  if [[ "${LAB_TEST_PLAN:-home_search}" == settings_ui ]]; then
    if ! bash android-test/hosted-preflight/inspect-settings.sh scope_off_after; then
      settings_ok=false
      echo 'SETTINGS_UI_SCOPE_OFF_INCONCLUSIVE'
    fi
  fi
  if [[ "${LAB_TEST_PLAN:-home_search}" == hook_inventory ]]; then
    adb logcat -d -v brief -s ZhLabHooks:I '*:S' > "$RUNNER_TEMP/zhiliao-hook-off.log"
    python3 android-test/hosted-preflight/hook_inventory.py off "$RUNNER_TEMP/zhiliao-hook-off.log"
  fi
  [[ "$settings_ok" == true ]]
fi
