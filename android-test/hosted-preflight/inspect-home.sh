#!/usr/bin/env bash
set -Eeuo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
[[ "${ANDROID_SERIAL:-}" =~ ^emulator-[0-9]+$ ]]
phase="${1:?use scope_off or module_on}"
[[ "$phase" == scope_off || "$phase" == module_on ]]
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
ready() {
  PYTHONPATH="$(dirname "$oracle")" python3 - "$work/$1.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
from feed_evidence import describe
state, cards, loading = describe(ET.parse(sys.argv[1]))
print("FEED_STATE", state, "CARD_COUNT", len(cards), "LOADING_VISIBLE", int(loading))
sys.exit(0 if state == 'ready' and not loading else (20 if state == 'privacy' else 21))
PY
}
tap_first_run_consent() {
if coords=$(python3 - "$work/before.xml" <<'MATCH'
import re, sys, xml.etree.ElementTree as ET
pkg = 'com.zhihu.android'
root = ET.parse(sys.argv[1])
nodes = [n for n in root.iter('node') if n.get('package') == pkg]
panels = [n for n in nodes if n.get('resource-id') == pkg + ':id/privacy_first_root']
if len(panels) != 1:
sys.exit(2)
panel = panels[0]
if not any('个人信息保护指引' in (n.get('text','') + n.get('content-desc','')) for n in panel.iter('node')):
sys.exit(3)
eligible = [n for n in panel.iter('node') if n.get('package') == pkg
        and n.get('resource-id') == pkg + ':id/tv_agree_continue'
        and ''.join(n.get('text','').split()) == '同意并继续'
        and n.get('enabled') == 'true']
if len(eligible) != 1:
sys.exit(4)
def bounds(node):
m = re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', node.get('bounds',''))
return tuple(map(int, m.groups())) if m else (0, 0, 0, 0)
x1, y1, x2, y2 = bounds(eligible[0])
px1, py1, px2, py2 = bounds(panel)
if not (px1 <= x1 < x2 <= px2 and py1 <= y1 < y2 <= py2):
sys.exit(5)
print((x1+x2)//2, (y1+y2)//2)
MATCH
); then
  # Normal first-run dialog only; no login, CAPTCHA, or unrelated dialog.
  read -r x y <<< "$coords"
  adb shell input tap "$x" "$y" || exit 22
  echo 'ZH_CONSENT_TAPPED_ONCE_VIA_UI'
  sleep 18
else
  echo "ZH_CONSENT_NOT_TAPPED_SCREEN_MISMATCH status=$?"
  return 20
fi
}
consent_attempted=false
for n in {1..10}; do
  sample before || exit 22
  if ready before; then break; else status=$?; fi
  if [[ "$status" == 20 ]]; then
    [[ "$phase" == scope_off && "$consent_attempted" == false ]] || exit 20
    consent_attempted=true
    tap_first_run_consent || exit 20
    # Relaunch the same app data for a comparable cold start on the off side.
    adb shell am force-stop com.zhihu.android || exit 22
    timeout 45 adb shell am start -W -n com.zhihu.android/.app.ui.activity.LauncherActivity >/dev/null || exit 22
  fi
  [[ "$n" != 10 ]] || exit "$status";
  sleep 5
done
size=$(adb shell wm size | tail -1 | tr -d '\r' | grep -oE '[0-9]+x[0-9]+$') || exit 22
IFS=x read -r w h <<< "$size"
adb shell log -t ZhLabGesture "${phase}_pull_begin" || exit 22
adb shell input swipe "$((w/2))" "$((h*34/100))" "$((w/2))" "$((h*76/100))" 560 || exit 22
sleep 8
sample after_pull || exit 22
printf 'UI_AFTER_PULL %s ' "$phase"
python3 "$oracle" "$work/before.xml" "$work/after_pull.xml" || exit 22
ready after_pull || exit "$?"
adb shell log -t ZhLabGesture "${phase}_pull_end" || exit 22
adb shell log -t ZhLabGesture "${phase}_page_begin" || exit 22
for n in {1..8}; do
  adb shell input swipe "$((w/2))" "$((h*78/100))" "$((w/2))" "$((h*34/100))" 420 || exit 22
  sleep 1
done
sleep 6
sample after_scroll || exit 22
printf 'UI_AFTER_SCROLL %s ' "$phase"
python3 "$oracle" "$work/after_pull.xml" "$work/after_scroll.xml" || exit 22
adb shell pidof com.zhihu.android || exit 22
adb shell log -t ZhLabGesture "${phase}_page_end" || exit 22
echo 'UI_EVIDENCE_ONLY_REFRESH_AND_PAGING_UNATTESTED'
