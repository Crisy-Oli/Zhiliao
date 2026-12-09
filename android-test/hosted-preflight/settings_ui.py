"""Conservative accessibility predicates for a disposable 41910 settings visit."""
import sys
import xml.etree.ElementTree as ET
from first_run_consent import bounds, PACKAGE, PREFIX

SETTINGS_IDS = {PREFIX + x for x in ('action_settings', 'btn_setting', 'icon_setting',
                                     'iv_setting', 'setting_btn', 'settings')}
NATIVE = {'账号安全', '账号与安全', '隐私设置', '通用设置', '关于知乎',
          '消息设置', '推送设置', '清理缓存'}
BLOCK = ('验证码', '请输入手机号', '请输入密码', '短信验证', '滑块验证')

def visible(n):
    x1, y1, x2, y2 = bounds(n)
    return x2-x1 >= 14 and y2-y1 >= 14

def labels(n):
    return {n.get(x,'').strip() for x in ('text','content-desc')} - {''}

def classify(root, op):
    all_nodes = [n for n in root.iter('node') if visible(n)]
    nodes = [n for n in all_nodes if n.get('package') == PACKAGE]
    text = set().union(*(labels(n) for n in nodes))
    if any(any(marker in v for marker in BLOCK)
           or n.get('password') == 'true'
           for n in all_nodes for v in (labels(n) or {''})):
        return None
    if any(n.get('resource-id') == PREFIX+'privacy_first_root' for n in nodes):
        return None
    native = '设置' in text and len(text & NATIVE) >= 2
    if op == 'native':
        return native
    if op == 'row_absent':
        return native and not (text & {'知了设置','知了'})
    if op == 'module':
        return {'免责声明','启用知了'} <= text and bool(text & {'知了','通用','知了功能总开关'})
    if op == 'mine' and {'推荐','首页'} <= text:
        label = '我的'
        ids = None
    elif op == 'gear' and '我的' in text and not native:
        label = '设置'
        ids = SETTINGS_IDS
    elif op == 'row' and native and '知了设置' in text:
        label = '知了'
        ids = None
    else:
        return None
    parents = {child: parent for parent in root.iter() for child in parent}
    targets = set()
    for node in nodes:
        if label not in labels(node):
            continue
        cur = node
        while cur in nodes:
            x1,y1,x2,y2 = bounds(cur)
            if (cur.get('clickable') == 'true' and cur.get('enabled') == 'true'
                and 14 <= x2-x1 <= 1000 and 14 <= y2-y1 <= 220):
                if ids is None or cur.get('resource-id') in ids or node.get('resource-id') in ids:
                    targets.add(((x1+x2)//2,(y1+y2)//2))
                break
            cur = parents.get(cur)
    return next(iter(targets)) if len(targets) == 1 else None

if __name__ == '__main__':
    value = classify(ET.parse(sys.argv[2]), sys.argv[1])
    if not value:
        raise SystemExit(21)
    if isinstance(value, tuple):
        print(*value)
