#!/usr/bin/env python3
"""Fail CI when important low-level guarantees silently regress.

Static invariants complement randomized JVM tests; neither replaces LSPosed
instrumentation tests on real Android. Run from repository root.
"""
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parents[1]
JAVA = ROOT / "app/src/main/java/com/shatyuka/zhiliao"
TESTS = ROOT / "app/src/test/java/com/shatyuka/zhiliao/compat"


def require(ok, message):
    if not ok:
        raise AssertionError(message)
    print("PASS", message)


def source(path):
    return (JAVA / path).read_text(encoding="utf-8")


def main():
    hooks = source("Hooks.java")
    names = re.findall(r"new (\w+)\(\)", hooks.split("static final IHook[] hooks =", 1)[1])
    require(len(names) == 31 and len(set(names)) == 31,
            "31 distinct Hook registrations are preserved")
    for name in names:
        require((JAVA / "hooks" / (name + ".java")).is_file(),
                "Hook source still exists: " + name)

    next_answer = source("hooks/NextAnswer.java")
    require(not re.search(r"findAndHookMethod\s*\(\s*View\.class\s*,\s*\"setVisibility\"",
                          next_answer),
            "NextAnswer does not Hook global View.setVisibility")
    require(not re.search(r"findAndHookMethod\s*\(\s*ViewGroup\.class\s*,\s*\"addView\"",
                          next_answer),
            "NextAnswer does not Hook global ViewGroup.addView")
    require("onAttachedToWindow" in next_answer,
            "NextAnswer uses target-only lifecycle Hook")

    init = source("MainHook.java")
    require("applicationInitialized.tryEnter()" in init,
            "Application bootstrap has an exactly-once admission guard")
    require("HookBatch.run(" in hooks,
            "All Hook registrations go through failure isolation")

    helper = source("Helper.java")
    require("initSharedClasses(classLoader)" in helper and
            "Optional WebViewClient wrapper not found" in helper,
            "Optional host class discovery cannot gate all features")

    # Every hot-path / cross-version fix needs at least a structural
    # regression gate until a real Android device test can verify behavior.
    require("FeedBatchFilter.withoutAdsSafely" in source("hooks/FeedAd.java")
            and "ListFilters.withoutType" in source("hooks/CommentAd.java"),
            "Feed and comment ad filters preserve nonmutating semantics")
    require("StreamTransforms.hideSearchWords" in source("hooks/AnswerAd.java"),
            "Answer WebView responses use bounded byte-preserving transformation")
    require("MethodShapes.uniqueExact" in source("hooks/RedDot.java")
            and "MethodShapes.uniqueExact" in source("hooks/AnswerAd.java"),
            "Red dot and answer hooks reject ambiguous method return types")
    require("safeLegacyNavHook" in source("hooks/NavRes.java")
            and "candidate.getReturnType() == void.class" in source("hooks/NavRes.java"),
            "Navigation style never substitutes null for a non-void result")
    require("modernEnterAction" in source("hooks/FullScreen.java")
            and "candidate.getReturnType() == void.class" in source("hooks/FullScreen.java"),
            "Full-screen suppression targets a void enter action")
    auto_refresh = source("hooks/AutoRefresh.java")
    require("FeedRefreshPolicy.isVerifiedAutoScheduler" in auto_refresh,
            "Only positively verified automatic scheduling can be intercepted")
    for unsafe in ("postRefreshSucceed", "fetchFeed(", "returnTopOrRefresh",
                   "returnTopAndRefresh", "ui2_refreshWithType", "param.args[0] = true"):
        # Comments can mention the API names, but the implementation must not
        # contain these as a method invocation or reflected target name.
        require(not re.search(r'(?<![A-Za-z0-9_])(?:XposedHelpers|XposedBridge)'
                              r'[^;]{0,150}' + re.escape(unsafe), auto_refresh),
                "AutoRefresh does not hook manual pipeline: " + unsafe)
    require("FeedList.isInstance(param.args[0])" in source("hooks/FeedAd.java"),
            "Only actual FeedList responses are accessed by feed ad filter")
    require("FeedBatchFilterTest.java" in
            {p.name for p in TESTS.glob("*.java")},
            "Pagination nonempty-page regression tests retained")
    require("FeedRefreshPolicyTest.java" in
            {p.name for p in TESTS.glob("*.java")},
            "Manual-refresh exclusion regression tests retained")
    require('"switch_feedad"' not in source("hooks/CustomFilter.java"),
            "Default feed-ad toggle never nulls a JSON deserializer result")
    require("Helper.versionCode >= 41605" in source("hooks/FeedTopHotBanner.java"),
            "Modern homepage hot-banner parser null override remains quarantined")
    require("head_zone.getDeclaringClass().isInstance(param.args[0])"
            in source("hooks/HeadZoneBanner.java"),
            "Hot feed callback mutation verifies actual result class")

    require("if (MoreVipData != null)" in source("hooks/VIPBanner.java"),
            "Missing VIP data class does not crash optional VIP suppression")
    require("optionalField" in source("hooks/SearchAd.java"),
            "Missing search result fields cannot block all search filters")
    require("Zhiliao-CacheCleaner" in source("hooks/Cleaner.java"),
            "Recursive cache cleaner runs off the UI thread")
    require("hookAllConstructors(android.webkit.WebView.class" not in source("hooks/WebView.java"),
            "WebView debugging does not instrument every WebView constructor")

    required_tests = [
        "CompatClassFinderTest.java",
        "JacksonConvertersTest.java",
        "ListFiltersTest.java",
        "MethodShapesTest.java",
        "HookBatchTest.java",
        "InitOnceGateTest.java",
        "StreamTransformsTest.java",
        "FeedBatchFilterTest.java",
        "FeedRefreshPolicyTest.java",
    ]
    require(all((TESTS / path).is_file() for path in required_tests),
            "Required regression/property suites remain present")

    for n in names:
        require(re.search(r"\bclass\s+" + re.escape(n) + r"\b",
                          source("hooks/" + n + ".java")),
                "Hook class name matches registration: " + n)

    print("All structural source invariants passed.")


if __name__ == "__main__":
    main()
