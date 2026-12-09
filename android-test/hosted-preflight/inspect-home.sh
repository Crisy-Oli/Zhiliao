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
# Ordinary guest UI only: no consent click, app-data edits, sign-in, or prompt dismissal.
ready() {
  PYTHONPATH="$(dirname "$oracle")" python3 - "$work/$1.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
from feed_evidence import describe
state, cards, loading = describe(ET.parse(sys.argv[1]))
print("FEED_STATE", state, "CARD_COUNT", len(cards), "LOADING_VISIBLE", int(loading))
sys.exit(0 if state == 'ready' and not loading else (20 if state == 'privacy' else 21))
PY
}
for n in {1..6}; do
  sample before || exit 22
  if ready before; then break; else status=$?; fi
  if [[ "$status" == 20 || "$n" == 6 ]]; then exit "$status"; fi
  sleep 5
done
size=$(adb shell wm size | tail -1 | tr -d '\r' | grep -oE '[0-9]+x[0-9]+$') || exit 22
IFS=x read -r w h <<< "$size"
adb shell input swipe "$((w/2))" "$((h*34/100))" "$((w/2))" "$((h*76/100))" 560 || exit 22
sleep 8
sample after_pull || exit 22
printf 'UI_AFTER_PULL %s ' "$phase"
python3 "$oracle" "$work/before.xml" "$work/after_pull.xml" || exit 22
ready after_pull || exit "$?"
for n in {1..8}; do
  adb shell input swipe "$((w/2))" "$((h*78/100))" "$((w/2))" "$((h*34/100))" 420 || exit 22
  sleep 1
done
sleep 6
sample after_scroll || exit 22
printf 'UI_AFTER_SCROLL %s ' "$phase"
python3 "$oracle" "$work/after_pull.xml" "$work/after_scroll.xml" || exit 22
adb shell pidof com.zhihu.android || exit 22
echo 'UI_EVIDENCE_ONLY_REFRESH_AND_PAGING_UNATTESTED'
