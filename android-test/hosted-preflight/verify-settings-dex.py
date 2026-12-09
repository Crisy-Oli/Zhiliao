#!/usr/bin/env python3
"""Check the verified 41910 settings symbols without executing the host."""
import re
import subprocess
import sys
import tempfile
import zipfile

EXPECTED = {
    "androidx/preference/Preference": dict(V0="(Ljava/lang/CharSequence;)V",
        G0="(Landroid/graphics/drawable/Drawable;)V", Z0="(Z)V", n="()Ljava/lang/String;", s="()I"),
    "androidx/preference/g": dict(Q3="(Ljava/lang/CharSequence;)Landroidx/preference/Preference;",
        Xh="(I)V"),
    "androidx/preference/j": dict(t="(Ljava/lang/String;)V"),
    "androidx/preference/i": dict(e="(Lorg/xmlpull/v1/XmlPullParser;Landroidx/preference/PreferenceGroup;)Landroidx/preference/Preference;"),
    "androidx/preference/TwoStatePreference": dict(l1="(Z)V"),
    "androidx/preference/EditTextPreference": dict(n1="()Ljava/lang/String;"),
    "androidx/preference/ListPreference": dict(d0="[Ljava/lang/CharSequence;", e0="[Ljava/lang/CharSequence;"),
}
CLASS = re.compile(r"  Class descriptor\s+: 'L([^']+);'")
VALUE = re.compile(r"      (name|type)\s+: '([^']+)'")

def read_symbols(lines):
    symbols = set()
    owner = name = None
    for line in lines:
        if match := CLASS.match(line):
            owner, name = match[1], None
        if owner not in EXPECTED:
            continue
        if match := VALUE.match(line):
            if match[1] == "name":
                name = match[2]
            elif name is not None:
                symbols.add((owner, name, match[2]))
                name = None
    return symbols

def missing(symbols):
    return {(owner, method, signature) for owner, methods in EXPECTED.items()
            for method, signature in methods.items()} - symbols

def main(apk, dexdump):
    # The caller already pins and verifies the APK hash. All audited AndroidX
    # symbols reside in classes.dex for this exact build.
    with zipfile.ZipFile(apk) as z, tempfile.TemporaryDirectory() as tmp:
        dex = z.extract("classes.dex", tmp)
        with subprocess.Popen([dexdump, dex], stdout=subprocess.PIPE, text=True,
                              errors="replace") as dump:
            symbols = read_symbols(dump.stdout)
            if dump.wait():
                raise RuntimeError("dexdump failed")
    unresolved = missing(symbols)
    if unresolved:
        raise SystemExit(f"Missing exact 41910 symbols: {sorted(unresolved)}")
    legacy = ("androidx/preference/Preference", "B0", "(Ljava/lang/CharSequence;)V")
    if legacy in symbols:
        raise SystemExit("Legacy failure counterexample not reproduced")
    # Property: removing any one required descriptor fails the contract,
    # even if a same-name overload with a different type remains.
    for owner, methods in EXPECTED.items():
        for name, sig in methods.items():
            expected = (owner, name, sig)
            altered = (symbols - {expected}) | {(owner, name, "(D)I")}
            if missing(altered) != {expected}:
                raise SystemExit(f"Signature substitution was not rejected: {expected}")
    print("SETTINGS_41910_DEX_CONTRACT_OK; legacy summary binding rejected; UI not tested")

if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
