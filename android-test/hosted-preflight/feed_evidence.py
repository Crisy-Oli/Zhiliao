"""Classify accessibility evidence; never equate a gesture with successful pagination."""
import hashlib
import json
import sys
import xml.etree.ElementTree as ET

PKG = 'com.zhihu.android'
ID = PKG + ':id/'
PRIVACY = ID + 'privacy_first_root'
CONTAINER = ID + 'feed_content_container'
RECYCLER = ID + 'recycler'
LOAD_MARKERS = {'加载中', '正在加载', '正在刷新', '点击重试'}

def in_app(root):
    return [node for node in root.iter('node') if node.get('package') == PKG]

def describe(root):
    nodes = in_app(root)
    if any(n.get('resource-id') == PRIVACY for n in nodes):
        return 'privacy', set(), False
    if not any(n.get('text', '').strip() == '推荐' for n in nodes):
        return 'no_recommendation_tab', set(), False
    feeds = [n for n in nodes if n.get('resource-id') == CONTAINER]
    lists = [n for f in feeds for n in in_app(f)
             if n.get('resource-id') == RECYCLER and n.get('scrollable') == 'true']
    if len(lists) != 1:
        return 'feed_not_observable', set(), False
    # Treat unlabeled/non-semantic cards as unknown. Never log or export raw screen text.
    cards=set()
    for item in lists[0].findall('node'):
        title=tuple(n.get('text','').strip() for n in in_app(item)
                    if n.get('resource-id') == ID + 'title' and n.get('text','').strip())
        if title:
            cards.add(hashlib.sha256(json.dumps(title, ensure_ascii=False).encode()).digest())
    loading = any(n.get('text','').strip() in LOAD_MARKERS
                  or n.get('class') == 'android.widget.ProgressBar' for n in in_app(feeds[0]))
    return 'ready' if cards else 'no_recognized_cards', cards, loading

def compare(before, after):
    if before[0] != 'ready' or after[0] != 'ready':
        return {'result':'inconclusive', 'before':before[0], 'after':after[0]}
    return {'result':'ui_observed', 'new_visible_cards':len(after[1]-before[1]),
            'shared_visible_cards':len(before[1]&after[1]), 'loading_after':after[2],
            'refresh_completed':None, 'next_page_loaded':None}

if __name__ == '__main__':
    print(json.dumps(compare(*(describe(ET.parse(path)) for path in sys.argv[1:3]))))
