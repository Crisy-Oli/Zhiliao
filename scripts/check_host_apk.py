#!/usr/bin/env python3
"""Inspect an official Zhihu APK for Zhiliao hook-point shape changes.

Static DEX evidence only. No APK code is executed; no Android SDK or
third-party dependencies are required. Usage:
    python3 scripts/check_host_apk.py path/to/zhihu.apk
    python3 scripts/check_host_apk.py path/to/zhihu.apk --json

Always pair this with Gradle tests and actual LSPosed device validation.
"""
import argparse
import json
import struct
import zipfile


def _u32(data, off):
    return struct.unpack_from("<I", data, off)[0]


def _uleb(data, off):
    result = 0
    for shift in range(0, 35, 7):
        byte = data[off]
        off += 1
        result |= (byte & 127) << shift
        if byte < 128:
            return result, off
    raise ValueError("Invalid DEX uleb128")


def _read_dex(data, classes):
    if not data.startswith(b"dex\n"):
        raise ValueError("Not a DEX file")

    nstrings, strings_off = _u32(data, 56), _u32(data, 60)
    ntypes, types_off = _u32(data, 64), _u32(data, 68)
    nprotos, protos_off = _u32(data, 72), _u32(data, 76)
    nfields, fields_off = _u32(data, 80), _u32(data, 84)
    nmethods, methods_off = _u32(data, 88), _u32(data, 92)
    nclasses, classes_off = _u32(data, 96), _u32(data, 100)

    strings = []
    for i in range(nstrings):
        off = _u32(data, strings_off + i * 4)
        _, off = _uleb(data, off)
        end = data.index(b"\x00", off)
        strings.append(data[off:end].decode("utf8", "replace"))
    raw_types = [strings[_u32(data, types_off + i * 4)] for i in range(ntypes)]

    def friendly(t):
        if t.startswith("L") and t.endswith(";"):
            return t[1:-1].replace("/", ".")
        if t.startswith("["):
            return friendly(t[1:]) + "[]"
        return {"V": "void", "I": "int", "Z": "boolean", "J": "long",
                "F": "float", "D": "double", "B": "byte", "S": "short",
                "C": "char"}.get(t, t)

    types = [friendly(t) for t in raw_types]
    protos = []
    for i in range(nprotos):
        off = protos_off + i * 12
        args_off = _u32(data, off + 8)
        args = []
        if args_off:
            count = _u32(data, args_off)
            args = [types[struct.unpack_from("<H", data, args_off + 4 + j * 2)[0]]
                    for j in range(count)]
        protos.append((types[_u32(data, off + 4)], tuple(args)))
    fields = []
    for i in range(nfields):
        owner, type_idx, name_idx = struct.unpack_from("<HHI", data, fields_off + 8 * i)
        fields.append((types[owner], strings[name_idx], types[type_idx]))
    methods = []
    for i in range(nmethods):
        owner, proto_idx, name_idx = struct.unpack_from("<HHI", data, methods_off + 8 * i)
        methods.append((types[owner], strings[name_idx], protos[proto_idx]))

    for i in range(nclasses):
        cls_idx, access, super_idx, iface_off, src, annotations, data_off, static_off = (
            struct.unpack_from("<IIIIIIII", data, classes_off + 32 * i))
        name = types[cls_idx]
        rec = {"super": types[super_idx] if super_idx < ntypes else None,
               "access": access, "fields": {}, "methods": {}}
        if data_off:
            static_fields, data_off = _uleb(data, data_off)
            instance_fields, data_off = _uleb(data, data_off)
            direct, data_off = _uleb(data, data_off)
            virtual, data_off = _uleb(data, data_off)
            idx = 0
            for j in range(static_fields + instance_fields):
                delta, data_off = _uleb(data, data_off)
                field_access, data_off = _uleb(data, data_off)
                idx += delta
                if idx < len(fields):
                    _, key, typ = fields[idx]
                    rec["fields"][key] = typ
                if j + 1 == static_fields:
                    idx = 0
            idx = 0
            for j in range(direct + virtual):
                delta, data_off = _uleb(data, data_off)
                method_access, data_off = _uleb(data, data_off)
                code_off, data_off = _uleb(data, data_off)
                idx += delta
                if idx < len(methods):
                    _, key, prototype = methods[idx]
                    rec["methods"].setdefault(key, []).append(prototype)
                if j + 1 == direct:
                    idx = 0
        classes[name] = rec


def scan(path):
    classes = {}
    with zipfile.ZipFile(path) as archive:
        entries = [item for item in archive.namelist()
                   if item == "classes.dex" or
                   (item.startswith("classes") and item.endswith(".dex")
                    and item[7:-4].isdigit())]
        if not entries:
            raise ValueError("No DEX files in APK")
        for entry in entries:
            _read_dex(archive.read(entry), classes)
    return classes, len(entries)


def inspect(classes):
    results = []

    def check(label, ok, details):
        results.append({"id": label, "ok": bool(ok), "details": details})

    def method(name, member, result, args):
        rec = classes.get(name)
        return rec is not None and (result, tuple(args)) in rec["methods"].get(member, [])

    for name in ("com.zhihu.android.morph.ad.utils.MorphAdHelper",
                 "com.zhihu.android.answer.module.pager.AnswerPagerFragment",
                 "com.zhihu.android.app.mercury.api.IZhihuWebView",
                 "com.zhihu.android.api.model.template.DataUnique"):
        check("required-symbol:" + name.rsplit(".", 1)[-1], name in classes, name)

    pkg = "com.zhihu.android.app.mercury.web."
    wrappers = [name for name, entry in classes.items() if name.startswith(pkg)
                and entry["super"] == "android.webkit.WebViewClient"
                and method(name, "onPageFinished", "void",
                           ("android.webkit.WebView", "java.lang.String"))
                and method(name, "shouldOverrideUrlLoading", "boolean",
                           ("android.webkit.WebView", "android.webkit.WebResourceRequest"))]
    check("semantic-webview-wrapper", len(wrappers) == 1, wrappers)

    answer = classes.get("com.zhihu.android.answer.module.content.appview.AnswerAppView")
    base = answer["super"] if answer else None
    response = [name for name, item in classes.items() if base and name.startswith(base + "$")
                and any((ret == "android.webkit.WebResourceResponse" and
                         args == ("com.zhihu.android.app.mercury.api.IZhihuWebView",
                                  "android.webkit.WebResourceRequest"))
                        for overloads in item["methods"].values()
                        for ret, args in overloads)]
    check("answer-response-webview-hook", len(response) == 1, response)

    morph = "com.zhihu.android.morph.ad.utils.MorphAdHelper"
    feed = "com.zhihu.android.adbase.model.FeedAdvert"
    check("feed-resolver", method(morph, "resolveCommonAdParam", "boolean",
                                  ("android.content.Context", feed, "boolean", "boolean")),
          "resolveCommonAdParam(Context, FeedAdvert, boolean, boolean): boolean")

    nav = "com.zhihu.android.bottomnav.core.BottomNavMenuView"
    candidates = [(name, args[0]) for name, x in classes.get(nav, {}).get("methods", {}).items()
                  for ret, args in x if ret == "com.google.android.material.tabs.TabLayout$Tab"
                  and len(args) == 1]
    check("navigation-builder-unambiguous", len(candidates) == 1, candidates)

    comment = classes.get("com.zhihu.android.api.model.CommentList")
    parent = classes.get(comment["super"]) if comment else None
    check("comment-list-data", bool(parent and parent["fields"].get("data") == "java.util.List"),
          "data is inherited from ZHObjectList")

    search = classes.get("com.zhihu.android.api.model.SearchRecommendQuery")
    check("search-commercial-data", bool(search and "commercialData" in search["fields"]),
          "SearchRecommendQuery.commercialData")

    controller = "com.zhihu.android.feature.short_container_feature.ui.widget.toolbar.clearscreen.e"
    modern = (controller in classes and not (classes[controller]["access"] & 0x4000)
              and method(controller, "f", "void", ()))
    old = any(name in classes for name in (
        "com.zhihu.android.feature.short_container_feature.ui.widget.toolbar.clearscreen.c$c",
        "com.zhihu.android.feature.short_container_feature.ui.widget.toolbar.clearscreen.d$c"))
    check("fullscreen-entry-path", modern or old,
          "modern e.f() void" if modern else "legacy c$c/d$c" if old else "unknown")

    return results


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk")
    parser.add_argument("--json", action="store_true", help="emit machine-readable results")
    args = parser.parse_args()
    classes, dex_files = scan(args.apk)
    checks = inspect(classes)
    result = {"apk": args.apk, "dex_count": dex_files,
              "class_count": len(classes), "checks": checks,
              "passed": sum(x["ok"] for x in checks),
              "total": len(checks)}
    if args.json:
        print(json.dumps(result, indent=2, ensure_ascii=False))
    else:
        print("APK:", args.apk, "DEX:", dex_files, "classes:", len(classes))
        for c in checks:
            print("PASS" if c["ok"] else "FAIL", c["id"], c["details"])
        print("Structural assertions:", result["passed"], "/", result["total"])
        print("Static structural checks are NOT device/feature tests.")
    return 0 if result["passed"] == result["total"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
