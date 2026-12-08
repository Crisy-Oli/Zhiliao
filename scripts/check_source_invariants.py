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

    required_tests = [
        "CompatClassFinderTest.java",
        "JacksonConvertersTest.java",
        "ListFiltersTest.java",
        "MethodShapesTest.java",
        "HookBatchTest.java",
        "InitOnceGateTest.java",
        "StreamTransformsTest.java",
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
