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
