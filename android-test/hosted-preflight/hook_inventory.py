"""Verify registration observations without treating normal return as a feature pass."""
import re
import sys
from pathlib import Path

NAMES = set("""ZhihuPreference LaunchAd CustomFilter FeedAd AnswerListAd CommentAd AnswerAd
ShareAd LiveButton Horizontal NextAnswer RedDot ExternLink VIPBanner NavButton HotBanner
ColorMode Article Tag SearchAd StatusBar ThirdPartyLogin NavRes WebView Cleaner
FeedTopHotBanner HeadZoneBanner MineHybridView FollowButton FullScreen AutoRefresh""".split())
TOKEN = "ZHILIAO_LAB_HOOK "
LINE = re.compile(r"([A-Za-z]+) (init|register) (returned|failed) ([A-Za-z0-9_$.-]+)")

def summarize(events, scope):
    seen = {}
    for line in events:
        if TOKEN not in line:
            continue
        value = line.split(TOKEN, 1)[1].strip()
        match = LINE.fullmatch(value)
        if match is None:
            raise ValueError("invalid module registration record")
        name, stage, outcome, error = match.groups()
        if name not in NAMES or name in seen:
            raise ValueError("unexpected or duplicate module registration record")
        if (outcome == "returned" and (stage != "register" or error != "-")) or (outcome == "failed" and error == "-"):
            raise ValueError("incorrect terminal registration record")
        seen[name] = stage, outcome, error
    if scope == "off" and seen:
        raise ValueError("scope-off recorded module events")
    if scope == "on" and seen.keys() != NAMES:
        raise ValueError("incomplete coverage: " + ",".join(sorted(NAMES - seen.keys())))
    return seen

if __name__ == '__main__':
    seen = summarize(Path(sys.argv[2]).read_text().splitlines(), sys.argv[1])
    for name, (stage, outcome, error) in sorted(seen.items()):
        if outcome == 'failed':
            print("HOOK_REGISTRATION_FAILED", name, stage, error)
    print("HOOK_COVERAGE", sys.argv[1], "attempted", len(seen), "returned",
          sum(outcome == "returned" for _, outcome, _ in seen.values()), "functional_passes_not_measured")
