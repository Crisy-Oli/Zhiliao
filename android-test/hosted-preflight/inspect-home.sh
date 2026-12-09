#!/usr/bin/env bash
# Only on the isolated test emulator, after verifying module/native process evidence.
set -Eeuo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
[[ "${ANDROID_SERIAL:-}" =~ ^emulator-[0-9]+$ ]]
sample() {
  local tag=$1
  timeout 20 adb shell uiautomator dump /data/local/tmp/zhiliao-window.xml >/dev/null
  adb pull /data/local/tmp/zhiliao-window.xml "$RUNNER_TEMP/zhiliao-$tag.xml" >/dev/null
  python3 - "$RUNNER_TEMP/zhiliao-$tag.xml" "$tag" <<'PY'
import hashlib, re, sys, xml.etree.ElementTree as ET
tree=ET.parse(sys.argv[1]); t=sys.argv[2]
nodes=[n.attrib for n in tree.iter('node') if n.get('package')=='com.zhihu.android']
labels=[n.get('text','') or n.get('content-desc','') for n in nodes]
markers=('个人信息','保护指引','隐私','用户协议','服务协议','同意','拒绝','暂不','验证码','手机号','登录','注册','立即更新','升级','下载更新','网络异常','网络连接','加载失败','重试','刷新','推荐','关注','热榜','首页','我的','搜索')
for word in markers:
  if any(word in label for label in labels): print(t,'SCREEN_MARKER',word)
for n in nodes[:95]:
  rid=n.get('resource-id','')
  if rid or n.get('scrollable')=='true':
    print(t,'SCREEN_NODE',rid,n.get('class',''),n.get('scrollable','false'))
if any(re.search(r'个人信息保护|隐私|用户协议|服务协议|验证码|登录后|立即更新|下载更新', x) for x in labels):
  print(t,'HOME_BLOCKED_ON_PROMPT');sys.exit(20)
items=[n for n in nodes if re.search(r'feed.*(title|author|item)|item.*feed|article_title',n.get('resource-id',''),re.I)]
scroll=sum(n.get('scrollable')=='true' for n in nodes)
tab=any(x=='推荐' for x in labels)
print(t,'RECOMMEND_TAB',int(tab),'SCROLLABLE',scroll,'FEED_ITEM_NODES',len(items),
      'VISIBLE_TEXT_SHA256',hashlib.sha256('\n'.join(sorted(x for x in labels if x)).encode()).hexdigest())
if not (tab and scroll and (items or any(re.search(r'recycler|feed|list',n.get('resource-id',''),re.I) and n.get('scrollable')=='true' for n in nodes))): sys.exit(21)
PY
}
printf 'HOME_TEST_PHASE %s\n' "${1:?use scope_off or module_on}"
# Single authorized run: original push from the named predecessor, on attempt 1 only.
if [[ "$1" == scope_off && "${GITHUB_EVENT_NAME:-}" == push &&
      "${GITHUB_RUN_ATTEMPT:-}" == 1 &&
      "${GITHUB_REF:-}" == refs/heads/lab/zhiliao-kvm-verification ]]; then
  if python3 - "$GITHUB_EVENT_PATH" "${GITHUB_SHA:-}" <<'GATE'
import json, sys
with open(sys.argv[1], encoding='utf-8') as f:
    event = json.load(f)
sys.exit(0 if event.get('before') == '78e8be81b807e6fe4b8502eee857390637d6ea83'
         and event.get('after') == sys.argv[2] and not event.get('forced') else 1)
GATE
  then
    timeout 20 adb shell uiautomator dump /data/local/tmp/zhiliao-consent.xml >/dev/null
    adb pull /data/local/tmp/zhiliao-consent.xml "$RUNNER_TEMP/zhiliao-consent.xml" >/dev/null
    if coords=$(python3 - "$RUNNER_TEMP/zhiliao-consent.xml" <<'MATCH'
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
      # One ordinary UI tap only; no app data edits, retries, sign-in, or other prompt actions.
      read -r x y <<< "$coords"
      adb shell input tap "$x" "$y"
      echo 'ZH_CONSENT_TAPPED_ONCE_VIA_UI'
      sleep 18
    else
      echo "ZH_CONSENT_NOT_TAPPED_SCREEN_MISMATCH status=$?"
    fi
  fi
fi
sample before
# Derive viewport centrally; avoid system navigation strips.
size=$(adb shell wm size | tail -1 | tr -d '\r' | grep -oE '[0-9]+x[0-9]+$')
IFS=x read -r w h <<< "$size"
adb shell input swipe "$((w/2))" "$((h*34/100))" "$((w/2))" "$((h*76/100))" 560
sleep 8
sample after_pull
for n in {1..8}; do
  adb shell input swipe "$((w/2))" "$((h*78/100))" "$((w/2))" "$((h*34/100))" 420
  sleep 1
done
sleep 6
sample after_scroll
adb shell pidof com.zhihu.android
echo 'GESTURES_SENT_WITH_VISIBLE_FEED (inspect refresh completion and pagination separately)'
