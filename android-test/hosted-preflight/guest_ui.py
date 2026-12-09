import sys
import xml.etree.ElementTree as ET
from first_run_consent import bounds
from feed_evidence import in_app, describe, ID, CONTAINER, RECYCLER

ALLOW = {'推荐', '热榜', '关注', '首页', '我的', '搜索', '登录', '注册', '加载中',
         '正在刷新', '网络异常', '加载失败', '点击重试', '暂无内容', '刷新', '验证码'}
KNOWN_IDS = {ID+x for x in ['feed_content_container','statusImgContainer','statusTv','search_container',
                             'tab_layout','recycler','privacy_first_root','refresh','search_text']}
def inspect(root):
    nodes = in_app(root)
    labels = sorted({n.get('text','').strip() for n in nodes} & ALLOW)
    ids = sorted({n.get('resource-id','') for n in nodes} & KNOWN_IDS)
    state, _, loading = describe(root)
    print('SCREEN_STATE', state, 'APP_NODES', len(nodes), 'STATUS_LABELS', ','.join(labels), 
          'KNOWN_IDS', ','.join(ids), 'LOADING', int(loading))

def usable(node):
    x1,y1,x2,y2=bounds(node)
    return x2-x1 >= 20 and y2-y1 >= 20

def action(root, choice):
    nodes = in_app(root)
    state, _, _ = describe(root)
    if state == 'privacy' or any('验证码' in (n.get('text','') + n.get('content-desc','')) for n in nodes):
        return None
    if choice == 'search':
        if not any(n.get('text','').strip() == '推荐' for n in nodes):
            return None
        # Resolve one visible header rectangle. Non-actionable duplicate/hidden
        # views may occur during layout transitions and are not tap targets.
        containers = [n for n in nodes if n.get('resource-id') == ID+'search_container'
                      and n.get('enabled') == 'true' and usable(n)]
        if len(containers) != 1:
            return None
        targets = containers
    elif choice == 'feed':
        if state not in ('ready', 'no_recognized_cards'):
            return None
        containers = [n for n in nodes if n.get('resource-id') == CONTAINER]
        targets = [n for c in containers for n in in_app(c)
                   if n.get('resource-id') == RECYCLER and n.get('scrollable') == 'true']
    else:
        return None
    if len(targets) != 1:
        return None
    x1,y1,x2,y2=bounds(targets[0])
    if x2-x1 < 20 or y2-y1 < 20:
        return None
    if choice == 'search':
        return (x1+x2)//2,(y1+y2)//2
    return (x1+x2)//2, y1+(y2-y1)//5, y1+(y2-y1)*4//5

def search_status(root, stage):
    nodes = in_app(root)
    visible = [n for n in nodes if usable(n)]
    text = [n.get('text', '').strip() for n in visible]
    if any('验证码' in s or '输入手机号' in s or '输入密码' in s
           for n in visible for s in (n.get('text',''), n.get('content-desc',''))) or any(
            n.get('resource-id') == ID+'privacy_first_root' for n in nodes):
        return False
    fields = [n for n in visible if n.get('class') == 'android.widget.EditText'
              and n.get('focused') == 'true' and n.get('enabled') == 'true'
              and n.get('password') == 'false']
    if stage == 'search_editable':
        return len(fields) == 1
    if stage == 'search_blank':
        return len(fields) == 1 and not fields[0].get('text','').strip()
    if stage == 'search_typed':
        return len(fields) == 1 and fields[0].get('text','').strip() == 'Android'
    if stage == 'search_result':
        result_labels = {'综合','内容','用户','视频','全部','文章','回答'}
        if len(set(text) & result_labels) < 2:
            return False
        containers = [n for n in visible if n.get('scrollable') == 'true' and
                      ('RecyclerView' in n.get('class','') or n.get('resource-id') == ID+'search_list')]
        return any('android' in l.casefold() and len(l) > len('Android')
                   for panel in containers for item in in_app(panel)
                   if (l := item.get('text','').strip()) and usable(item))
    return False

if __name__ == '__main__':
    root=ET.parse(sys.argv[2])
    if sys.argv[1]=='state':
        inspect(root)
    elif sys.argv[1] in ('search_editable','search_blank','search_typed','search_result'):
        sys.exit(0 if search_status(root,sys.argv[1]) else 21)
    elif sys.argv[1]=='search_open':
        nodes = in_app(root)
        blocked = any('验证码' in (n.get('text','') + n.get('content-desc',''))
                      or n.get('resource-id') == ID+'privacy_first_root' for n in nodes)
        found = any(n.get('class') == 'android.widget.EditText' and n.get('focused') == 'true'
                    and n.get('password') != 'true' for n in nodes)
        sys.exit(0 if not blocked and found else 21)
    else:
        args=action(root,sys.argv[1])
        if args is None: sys.exit(21)
        print(*args)
