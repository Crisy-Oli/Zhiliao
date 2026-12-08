#!/usr/bin/env python3
"""Compare all 31 source-visible Hook class anchors against real Zhihu APKs.

Usage:
  python scripts/audit_hook_anchors.py latest.apk
  python scripts/audit_hook_anchors.py latest.apk --baseline previous.apk --json

This is intentionally a *structural* audit. Class presence is not proof that
the associated Hook works; fallback names are often intentionally absent.
Class names assembled dynamically and JNI hook points need separate review.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re

from check_host_apk import scan

ROOT = Path(__file__).resolve().parents[1]
SOURCES = ROOT / "app/src/main/java/com/shatyuka/zhiliao/hooks"

LITERAL_LOAD = re.compile(
    r'(?:classLoader|loader|Helper\.context\.getClassLoader\(\))'
    r'\s*\.\s*loadClass\s*\(\s*"([^"]+)"',
    re.MULTILINE,
)
OPTIONAL_LOAD = re.compile(r'optional\s*\(\s*loader\s*,\s*"([^"]+)"')


def sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def source_refs():
    refs = {}
    for file in sorted(SOURCES.glob("*.java")):
        if file.name == "IHook.java":
            continue
        content = file.read_text(encoding="utf-8")
        found = list(dict.fromkeys(LITERAL_LOAD.findall(content)
                                   + OPTIONAL_LOAD.findall(content)))
        refs[file.stem] = found
    return refs


def audit(path, refs):
    known, dex_count = scan(str(path))
    features = {}
    for feature, classes in refs.items():
        present = [name for name in classes if name in known]
        missing = [name for name in classes if name not in known]
        features[feature] = {
            "symbols": len(classes),
            "present": present,
            "missing": missing,
        }
    return {
        "file": str(path), "sha256": sha256(path),
        "dex_files": dex_count, "dex_classes": len(known),
        "features": features,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--baseline", type=Path)
    parser.add_argument("--json", action="store_true")
    args = parser.parse_args()
    refs = source_refs()
    result = {"hook_count": len(refs),
              "warning": ("Class presence alone cannot establish functional"
                          " compatibility. Missing fallback names can be normal."),
              "current": audit(args.apk, refs)}
    if args.baseline:
        result["baseline"] = audit(args.baseline, refs)
        changes = {}
        for feature in refs:
            old = result["baseline"]["features"][feature]
            new = result["current"]["features"][feature]
            removed = sorted(set(old["present"]) - set(new["present"]))
            added = sorted(set(new["present"]) - set(old["present"]))
            if removed or added:
                changes[feature] = {"removed": removed, "added": added}
        result["changes"] = changes

    if args.json:
        print(json.dumps(result, indent=2, ensure_ascii=False))
    else:
        print("Hooks:", result["hook_count"])
        for name, feature in result["current"]["features"].items():
            print(f"{name:24} {len(feature['present']):3}/"
                  f"{feature['symbols']:3} source-visible class anchors")
        print("Current APK SHA256:", result["current"]["sha256"])
        for name, change in result.get("changes", {}).items():
            print("CHANGED", name, change)
        print(result["warning"])
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
