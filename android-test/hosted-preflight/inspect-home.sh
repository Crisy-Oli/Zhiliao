#!/usr/bin/env bash
set -Eeuo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
[[ "${ANDROID_SERIAL:-}" =~ ^emulator-[0-9]+$ ]]
phase="${1:?use scope_off or module_on}"
[[ "$phase" == scope_off || "$phase" == module_on || "$phase" == scope_off_after ]]
oracle="$(dirname "$0")/feed_evidence.py"
work=$(mktemp -d "$RUNNER_TEMP/zhiliao-$phase.XXXXXX")
trap 'rm -rf -- "$work"' EXIT
printf 'HOME_TEST_PHASE %s\n' "$phase"
sample() {
  local tag=$1
  printf 'HOME_SAMPLE %s %s\n' "$phase" "$tag"
  timeout 20 adb shell uiautomator dump /data/local/tmp/zhiliao-window.xml >/dev/null
  adb pull /data/local/tmp/zhiliao-window.xml "$work/$tag.xml" >/dev/null
}
# Ordinary guest UI only. No sign-in, CAPTCHA, or direct privacy-state change.
search_probe() {
  local target sx sy
  if target=$(python3 "$ui" search "$work/nav_before.xml"); then
    read -r sx sy <<< "$target"
    adb shell input tap "$sx" "$sy" || return 22
    sleep 4
    sample nav_after || return 22
    if python3 "$ui" search_open "$work/nav_after.xml"; then
      echo "GUEST_SEARCH_INPUT_FOCUSED $phase"
      # Submit one fixed public query only in the verified Zhihu search activity.
      if ! adb shell dumpsys activity activities | grep -E 'topResumedActivity=|ResumedActivity:' |
          grep -E 'com[.]zhihu[.]android/[.]app[.]SearchActivity([[:space:]]|$)' >/dev/null; then
        echo "GUEST_SEARCH_QUERY_ACTIVITY_UNVERIFIED $phase"
        return 0
      fi
      if ! python3 "$ui" search_editable "$work/nav_after.xml"; then
        echo "GUEST_SEARCH_QUERY_INPUT_UNVERIFIED $phase"
        return 0
      fi
      # Accessibility can expose hint text or a default keyword in the focused
      # guest search field. Use normal select-all before typing, then demand
      # exact readback. Never submit the hint, an old query, or a partial edit.
      if ! python3 "$ui" search_blank "$work/nav_after.xml"; then
        adb shell input keycombination KEYCODE_CTRL_LEFT KEYCODE_A || return 22
      fi
      adb shell input text Android || return 22
      sample search_typed || return 22
      if ! python3 "$ui" search_typed "$work/search_typed.xml"; then
        echo "GUEST_SEARCH_QUERY_TEXT_NOT_CONFIRMED $phase"
        return 0
      fi
      echo "GUEST_SEARCH_QUERY_TYPED $phase"
      adb shell input keyevent KEYCODE_ENTER || return 22
      for attempt in {1..3}; do
        sleep 5
        sample search_result || return 22
        if adb shell dumpsys activity activities | grep -E 'topResumedActivity=|ResumedActivity:' |
           grep -E 'com[.]zhihu[.]android/[.]app[.]Search(Lite)?ResultActivity([[:space:]]|$)' >/dev/null; then
          echo "GUEST_SEARCH_RESULT_ACTIVITY $phase"
          if python3 "$ui" search_result "$work/search_result.xml"; then
            echo "GUEST_SEARCH_RESULT_ITEMS_OBSERVED $phase"
            return 0
          fi
        fi
      done
      echo "GUEST_SEARCH_RESULT_ITEMS_NOT_CONFIRMED $phase"
    else
      echo "GUEST_SEARCH_NOT_CONFIRMED $phase"
    fi
  else
    echo "GUEST_SEARCH_TARGET_NOT_VISIBLE $phase"
  fi
}
finish() {
  rc=$?
  trap - EXIT
  set +e
  # Independently re-open the guest homepage after the feed flow: long scrolling
  # can hide its header. Keep the feed process and trace intact until it finishes.
  if [[ -f "$work/before.xml" ]] &&
     python3 "$ui" feed "$work/before.xml" >/dev/null &&
     [[ "$(window_kind)" == zhihu ]]; then
    echo "GUEST_SEARCH_FRESH_HEADER $phase"
    if adb shell am force-stop com.zhihu.android &&
       timeout 40 adb shell am start -W -n com.zhihu.android/.app.ui.activity.LauncherActivity >/dev/null; then
      sleep 14
      sample nav_before && search_probe
    else
      echo "GUEST_SEARCH_REOPEN_FAILED $phase"
    fi
  else
    echo "GUEST_SEARCH_HOME_UNAVAILABLE $phase"
  fi
  rm -rf -- "$work"
  exit "$rc"
}
trap finish EXIT
ready() {
  PYTHONPATH="$(dirname "$oracle")" python3 - "$work/$1.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
from feed_evidence import describe
state, cards, loading = describe(ET.parse(sys.argv[1]))
print("FEED_STATE", state, "CARD_COUNT", len(cards), "LOADING_VISIBLE", int(loading))
sys.exit(0 if state == 'ready' and not loading else (20 if state == 'privacy' else 21))
PY
}
ui="$(dirname "$oracle")/guest_ui.py"
tap_first_run_consent() {
if coords=$(python3 "$(dirname "$oracle")/first_run_consent.py" "$work/before.xml"); then
  # Normal first-run dialog only; no login, CAPTCHA, or unrelated dialog.
  read -r x y <<< "$coords"
  adb shell input tap "$x" "$y" || exit 22
  echo 'ZH_CONSENT_TAPPED_ONCE_VIA_UI'
  sleep 22
else
  echo "ZH_CONSENT_NOT_TAPPED_SCREEN_MISMATCH status=$?"
  return 20
fi
}
consent_attempted=false
window_kind() {
  local focus
  focus=$(adb shell dumpsys window | grep -m1 'mCurrentFocus=' || true)
  case "$focus" in
    *com.zhihu.android/*) echo zhihu ;;
    *com.google.android.apps.nexuslauncher/*|*com.android.launcher3/*) echo launcher ;;
    *com.android.systemui/*|*com.google.android.permissioncontroller/*|*com.android.permissioncontroller/*) echo system ;;
    *mCurrentFocus=null*|"") echo none ;;
    *) echo other ;;
  esac
}
relaunched=false
for n in {1..10}; do
  sample before || exit 22
  if ready before; then break; else status=$?; fi
  if [[ "$status" == 20 ]]; then
    [[ "$phase" == scope_off && "$consent_attempted" == false ]] || exit 20
    consent_attempted=true
    tap_first_run_consent || exit 20
    # Preserve the exact normal guest transition instead of immediately restarting it.
  fi
  if [[ "$status" == 21 && "$n" == 5 ]]; then
    focused=$(window_kind)
    alive=0
    if adb shell pidof com.zhihu.android >/dev/null; then alive=1; fi
    echo "GUEST_FOREGROUND $phase window=$focused app_process=$alive"
    if [[ "$focused" == launcher && "$relaunched" == false ]]; then
      relaunched=true
      timeout 30 adb shell am start -W -n com.zhihu.android/.app.ui.activity.LauncherActivity >/dev/null || exit 22
      echo "GUEST_RELAUNCHED_FROM_LAUNCHER $phase"
    fi
  fi
  if [[ "$n" == 10 ]]; then
    echo "GUEST_FOREGROUND_LAST $phase window=$(window_kind)"
    python3 "$ui" state "$work/before.xml" || exit 22
    if [[ "$status" == 21 ]] && coords=$(python3 "$ui" feed "$work/before.xml"); then
      echo 'HOME_LAYOUT_PRESENT_WITHOUT_IDENTIFIED_CARDS_DIAGNOSTIC_ONLY'
      break
    fi
    exit "$status"
  fi
  sleep 5
done
coords=$(python3 "$ui" feed "$work/before.xml") || exit 21
read -r x top bottom <<< "$coords"
adb shell log -t ZhLabGesture "${phase}_pull_begin" || exit 22
adb shell input swipe "$x" "$top" "$x" "$bottom" 560 || exit 22
sleep 8
sample after_pull || exit 22
printf 'UI_AFTER_PULL %s ' "$phase"
python3 "$oracle" "$work/before.xml" "$work/after_pull.xml" || exit 22
python3 "$ui" state "$work/after_pull.xml" || exit 22
coords=$(python3 "$ui" feed "$work/after_pull.xml") || exit 21
read -r x top bottom <<< "$coords"
adb shell log -t ZhLabGesture "${phase}_pull_end" || exit 22
adb shell log -t ZhLabGesture "${phase}_page_begin" || exit 22
for n in {1..8}; do
  adb shell input swipe "$x" "$bottom" "$x" "$top" 420 || exit 22
  sleep 1
done
sleep 6
sample after_scroll || exit 22
printf 'UI_AFTER_SCROLL %s ' "$phase"
python3 "$oracle" "$work/after_pull.xml" "$work/after_scroll.xml" || exit 22
adb shell pidof com.zhihu.android || exit 22
adb shell log -t ZhLabGesture "${phase}_page_end" || exit 22
echo 'UI_EVIDENCE_ONLY_REFRESH_AND_PAGING_UNATTESTED'
