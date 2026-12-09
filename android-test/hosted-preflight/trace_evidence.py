"""Guest test observer evidence. Reports host callbacks, not server/network success."""
import json
import re
import sys

LINE = re.compile(r'^\s*(\d+(?:\.\d+)?)\s+(\d+)\s+\d+\s+I\s+(ZhLabFeed|ZhLabGesture)\s*:\s*(.+)$')
INSERT = re.compile(r'insert_returned start=(\d+) count=(\d+)$')
MARKS = ('pull_begin', 'pull_end', 'page_begin', 'page_end')

def assess(lines, phase='module_on'):
    data = [m.groups() for line in lines if (m := LINE.match(line))]
    markers = [[float(t) for t, pid, tag, v in data if tag == 'ZhLabGesture' and v == phase+'_'+name]
               for name in MARKS]
    out = {'result':'inconclusive', 'refresh_callback':None, 'contiguous_append_callbacks':None}
    if any(len(found) != 1 for found in markers):
        return out
    p0,p1,s0,s1 = [found[0] for found in markers]
    if not p0 < p1 <= s0 < s1:
        return out
    pids = {pid for t,pid,tag,v in data if tag == 'ZhLabFeed' and v == 'observer_installed' and float(t)<p0}
    if len(pids) != 1:
        return out
    pid = next(iter(pids))
    signals = [(float(t),v) for t,p,tag,v in data if tag == 'ZhLabFeed' and p == pid]
    refresh = any(p0 < t < p1 and v == 'refresh_returned' for t,v in signals)
    inserts = [(int(m[1]),int(m[2])) for t,v in sorted(signals)
               if s0 < t < s1 and (m := INSERT.fullmatch(v)) and int(m[1])>0 and int(m[2])>0]
    # A reset/refill during the swipe window is not evidence of continuing pagination.
    reset = any(s0 < t < s1 and v == 'refresh_returned' for t,v in signals)
    count = len(inserts) if not reset and len(inserts)>=2 and all(
        prior[0]+prior[1]==nxt[0] for prior,nxt in zip(inserts,inserts[1:])) else 0
    return {'result':'local_callbacks_only', 'refresh_callback':refresh,
            'contiguous_append_callbacks':count}

if __name__ == '__main__':
    with open(sys.argv[1], encoding='utf-8') as source:
        print('FEED_TRACE_RESULT', json.dumps(assess(source)))
