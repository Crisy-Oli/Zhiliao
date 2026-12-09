"""Select the normal first-run consent control, never handle a challenge or login."""
import re
import sys
import xml.etree.ElementTree as ET

PACKAGE = 'com.zhihu.android'
PREFIX = PACKAGE + ':id/'

def bounds(node):
    found = re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', node.get('bounds', ''))
    return tuple(map(int, found.groups())) if found else (0, 0, 0, 0)

def coordinates(root):
    nodes = list(root.iter('node'))
    panels = [n for n in nodes if n.get('package') == PACKAGE
              and n.get('resource-id') == PREFIX + 'privacy_first_root']
    if len(panels) != 1:
        return None
    panel = panels[0]
    descendants = [n for n in panel.iter('node') if n.get('package') == PACKAGE]
    if not any('个人信息保护指引' in (n.get('text','') + n.get('content-desc',''))
               for n in descendants):
        return None
    buttons = [n for n in descendants if n.get('resource-id') == PREFIX + 'tv_agree_continue'
               and ''.join(n.get('text','').split()) == '同意并继续'
               and n.get('enabled') == 'true']
    if len(buttons) != 1:
        return None
    x1, y1, x2, y2 = bounds(buttons[0])
    px1, py1, px2, py2 = bounds(panel)
    if px1 <= x1 < x2 <= px2 and py1 <= y1 < y2 <= py2:
        return (x1+x2)//2, (y1+y2)//2
    return None

if __name__ == '__main__':
    target = coordinates(ET.parse(sys.argv[1]))
    if target is None:
        sys.exit(20)
    print(*target)
