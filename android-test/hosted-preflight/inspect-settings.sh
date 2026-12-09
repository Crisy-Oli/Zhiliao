#!/usr/bin/env bash
set -Eeuo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
[[ "${ANDROID_SERIAL:-}" =~ ^emulator-[0-9]+$ ]]
phase="${1:?module_on or scope_off_after}"
[[ "$phase" == module_on || "$phase" == scope_off_after ]]
work=$(mktemp -d "$RUNNER_TEMP/zhiliao-settings.XXXXXX")
trap 'rm -rf -- "$work"' EXIT
base="$(dirname "$0")"
ui="$base/settings_ui.py"
live() {
  # Do not act in system windows, login activities or other packages.
  local focus
  focus=$(adb shell dumpsys window | grep -m1 'mCurrentFocus=' || true)
  [[ "$focus" == *com.zhihu.android/* && "$focus" != *[Ll]ogin* && "$focus" != *[Aa]uth* ]]
}
sample() {
  live || return 1
  timeout 15 adb shell uiautomator dump /data/local/tmp/zhiliao-settings-window.xml >/dev/null || return 1
  adb pull /data/local/tmp/zhiliao-settings-window.xml "$work/screen.xml" >/dev/null || return 1
  live
}
await_check() {
  local stage=$1
  for i in 1 2 3; do
    if sample && python3 "$ui" "$stage" "$work/screen.xml"; then return 0; fi
    sleep 4
  done
  return 1
}
tap_point() {
  local x y
  read -r x y <<< "$1"
  [[ "$x" =~ ^[0-9]+$ && "$y" =~ ^[0-9]+$ ]]
  live && adb shell input tap "$x" "$y"
}
report_state() {
  local stage=$1 focus view
  focus=$(adb shell dumpsys window | grep -m1 'mCurrentFocus=' || true)
  case "$focus" in
    *com.zhihu.android/*[Ll]ogin*|*com.zhihu.android/*[Aa]uth*) view=signin ;;
    *com.zhihu.android/*) view=app ;;
    *permissioncontroller/*|*com.android.systemui/*) view=system ;;
    *launcher*/*) view=launcher ;;
    *mCurrentFocus=null*|"") view=none ;;
    *) view=other ;;
  esac
  echo "SETTINGS_UI_FOCUSED_WINDOW $phase $stage $view"
  if [[ "$view" == app ]] && sample; then
    printf 'SETTINGS_UI_DIAGNOSTIC %s %s ' "$phase" "$stage"
    python3 "$ui" diagnostic "$work/screen.xml" || true
  fi
}
take_step() {
  local stage=$1 point
  if ! point=$(await_check "$stage"); then
    echo "SETTINGS_UI_TARGET_NOT_CONFIRMED $phase $stage"
    report_state "$stage"
    return 21
  fi
  tap_point "$point" || return 22
  echo "SETTINGS_UI_TAPPED $phase $stage"
  sleep 4
}
if [[ "$phase" == module_on ]] && sample &&
   consent=$(python3 "$base/first_run_consent.py" "$work/screen.xml"); then
  tap_point "$consent" || exit 22
  echo "SETTINGS_UI_STOCK_PRIVACY_TAPPED_ONCE $phase"
  sleep 18
fi
take_step mine || exit $?
take_step gear || exit $?
if ! await_check native; then
  echo "SETTINGS_UI_NATIVE_PAGE_NOT_CONFIRMED $phase"
  report_state native
  exit 21
fi
echo "SETTINGS_UI_NATIVE_PAGE_OBSERVED $phase"
if [[ "$phase" == scope_off_after ]]; then
  if await_check row_absent; then
    echo "SETTINGS_UI_MODULE_ROW_NOT_IN_VISIBLE_CONTROLS $phase"
  else
    echo "SETTINGS_UI_CONTROL_INCONCLUSIVE $phase"
    exit 21
  fi
  exit 0
fi
take_step row || exit $?
if ! await_check module; then
  echo "SETTINGS_UI_MODULE_PAGE_NOT_CONFIRMED $phase"
  report_state module
  exit 21
fi
echo "SETTINGS_UI_MODULE_PAGE_OBSERVED $phase"
# Stop before accepting the module's EULA, modifying switches, or navigating remotely.
