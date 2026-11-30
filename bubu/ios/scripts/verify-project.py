#!/usr/bin/env python3
"""BUBU iOS — structural verification for KHERJA.xcodeproj (Phase 8).

Resolves every PBXFileReference through its real group hierarchy (not by
bare filename — the bare-filename check in RELEASE.md §6 was wrong and hid
30 broken references before Phase 7) and checks it exists on disk.
Also checks: duplicate object IDs, brace/paren balance, every Swift file
on disk is referenced AND in the Sources build phase, Resources phase
contents, signing/entitlement settings, and plist validity.

Usage (on any machine with Python 3, no Xcode needed):
    python3 ios/scripts/verify-project.py [path/to/ios]
Exit 0 = all checks pass. Exit 1 = any failure.
"""
import json
import os
import plistlib
import re
import sys

ROOT = sys.argv[1] if len(sys.argv) > 1 else os.path.dirname(
    os.path.dirname(os.path.abspath(__file__)))
PBX = os.path.join(ROOT, "KHERJA.xcodeproj", "project.pbxproj")

failures, notes = [], []


def check(ok, msg):
    print(("PASS " if ok else "FAIL ") + msg)
    if not ok:
        failures.append(msg)


def main():
    text = open(PBX, encoding="utf-8").read()
    check(text.count("{") == text.count("}"),
          f"braces balanced ({text.count('{')}/{text.count('}')})")
    check(text.count("(") == text.count(")"),
          f"parens balanced ({text.count('(')}/{text.count(')')})")

    ids = re.findall(r"^\s*([0-9A-F]{24})\s*=\s*\{", text, re.M)
    check(len(ids) == len(set(ids)),
          f"object IDs unique ({len(ids)} objects, "
          f"{len(ids) - len(set(ids))} duplicates)")

    # PBXFileReference: id -> (path, sourceTree)
    refs = {}
    for m in re.finditer(
            r"([0-9A-F]{24})\s*=\s*\{isa = PBXFileReference;[^}]*?path = ([^;]+);"
            r"[^}]*?sourceTree = \"?([^\";]+)\"?;", text):
        refs[m.group(1)] = (m.group(2).strip().strip('"'), m.group(3).strip())
    # Groups: id -> {children, path, name}
    groups = {}
    for m in re.finditer(
            r"([0-9A-F]{24})\s*=\s*\{isa = PBXGroup; children = \((.*?)\);"
            r"(?:\s*path = ([^;]+);)?(?:\s*name = ([^;]+);)?\s*sourceTree",
            text, re.S):
        kids = [k.strip().strip(",") for k in m.group(2).split()
                if k.strip().strip(",")]
        groups[m.group(1)] = {
            "children": kids,
            "path": (m.group(3) or "").strip().strip('"'),
            "name": (m.group(4) or "").strip().strip('"'),
        }
    main_group = re.search(r"mainGroup = ([0-9A-F]{24});", text).group(1)

    # Resolve each group's filesystem path from the main group down.
    group_path = {main_group: ""}
    changed = True
    while changed:
        changed = False
        for gid, g in groups.items():
            if gid in group_path:
                continue
            for pid, pg in groups.items():
                if pid in group_path and gid in pg["children"]:
                    group_path[gid] = os.path.join(
                        group_path[pid], g["path"]) if g["path"] else group_path[pid]
                    changed = True
    # File refs inherit their parent group's path (sourceTree <group>).
    parent = {}
    for gid, g in groups.items():
        for kid in g["children"]:
            parent[kid] = gid
    resolved, missing = {}, []
    built_products = 0
    for fid, (path, tree) in refs.items():
        if tree == "BUILT_PRODUCTS_DIR":
            resolved[fid] = ("<built product>", path)
            built_products += 1
            continue
        base = group_path.get(parent.get(fid, ""), "")
        full = os.path.join(ROOT, base, path) if base else os.path.join(ROOT, path)
        resolved[fid] = (full, path)
        if not os.path.exists(full):
            missing.append(f"{path} -> {os.path.relpath(full, ROOT)}")
    check(not missing,
          f"file references resolve: {len(refs) - len(missing) - built_products}/"
          f"{len(refs) - built_products} on-disk refs exist "
          f"(+ {built_products} built product KHERJA.app, expected absent "
          f"before a build)"
          + (f" — MISSING: {missing}" if missing else ""))

    # Build files resolve to a file reference.
    build_files = re.findall(
        r"isa = PBXBuildFile; fileRef = ([0-9A-F]{24});", text)
    dangling = [b for b in build_files if b not in refs]
    check(not dangling,
          f"PBXBuildFile.fileRef resolves ({len(build_files)} build files, "
          f"{len(dangling)} dangling)")

    # Swift files: on disk vs referenced vs in Sources phase.
    on_disk = sorted(os.path.relpath(os.path.join(d, f), ROOT)
                     for d, _, fs in os.walk(os.path.join(ROOT, "KHERJA"))
                     for f in fs if f.endswith(".swift"))
    referenced = sorted(os.path.relpath(p, ROOT)
                        for p, _ in resolved.values()
                        if p.endswith(".swift") and os.path.exists(p))
    sources = re.search(
        r"isa = PBXSourcesBuildPhase;.*?files = \((.*?)\);", text, re.S).group(1)
    src_build_ids = set(re.findall(r"([0-9A-F]{24}),", sources))
    buildfile_to_ref = dict(re.findall(
        r"([0-9A-F]{24})\s*=\s*\{isa = PBXBuildFile; fileRef = ([0-9A-F]{24});",
        text))
    in_sources = sorted(os.path.relpath(resolved[buildfile_to_ref[b]][0], ROOT)
                        for b in src_build_ids if b in buildfile_to_ref
                        and buildfile_to_ref[b] in resolved
                        and resolved[buildfile_to_ref[b]][0].endswith(".swift"))
    check(on_disk == referenced,
          f"Swift files on disk == referenced ({len(on_disk)} on disk, "
          f"{len(referenced)} referenced)"
          + ("" if on_disk == referenced else
             f" — only-on-disk: {sorted(set(on_disk) - set(referenced))}; "
             f"only-referenced: {sorted(set(referenced) - set(on_disk))}"))
    check(on_disk == in_sources,
          f"Swift files in Sources build phase ({len(in_sources)}/{len(on_disk)})"
          + ("" if on_disk == in_sources else
             f" — missing from Sources: {sorted(set(on_disk) - set(in_sources))}"))

    # Resources phase.
    res = re.search(
        r"isa = PBXResourcesBuildPhase;.*?files = \((.*?)\);", text, re.S).group(1)
    res_refs = sorted(resolved[buildfile_to_ref[b]][1]
                      for b in re.findall(r"([0-9A-F]{24}),", res)
                      if b in buildfile_to_ref and buildfile_to_ref[b] in resolved)
    for want in ["Assets.xcassets", "LaunchScreen.storyboard",
                 "PrivacyInfo.xcprivacy", "Localizable.xcstrings",
                 "bubu-splash-scare-final.mp4"]:
        check(want in res_refs, f"Resources phase contains {want}")
    print("      resources: " + ", ".join(res_refs))

    # Signing / bundle / deployment settings.
    for key, want in [("PRODUCT_BUNDLE_IDENTIFIER", "dz.kherja.app"),
                      ("IPHONEOS_DEPLOYMENT_TARGET", "17.0"),
                      ("MARKETING_VERSION", "1.0.0"),
                      ("SWIFT_VERSION", "5.0")]:
        vals = set(re.findall(key + r" = \"?([^\";]+)\"?;", text))
        check(vals == {want}, f"{key} == {want} (found {sorted(vals)})")
    styles = set(re.findall(r"CODE_SIGN_STYLE = (\w+);", text))
    check(styles == {"Automatic"},
          f"CODE_SIGN_STYLE Automatic in all configs (found {sorted(styles)})")
    check("DEVELOPMENT_TEAM" not in text,
          "no DEVELOPMENT_TEAM baked in (must be set on the Mac by the user)")
    ent = re.findall(r"CODE_SIGN_ENTITLEMENTS = ([^;]+);", text)
    check(bool(ent), "CODE_SIGN_ENTITLEMENTS set"
          + (f" ({ent[0].strip()})" if ent else " — MISSING"))
    if ent:
        check(os.path.exists(os.path.join(ROOT, ent[0].strip())),
              f"entitlements file exists on disk: {ent[0].strip()}")
    check("com.apple.Push" in text,
          "Push capability declared (SystemCapabilities com.apple.Push)")

    # Plists parse + key checks.
    for rel in ["KHERJA/Info.plist", "KHERJA/PrivacyInfo.xcprivacy",
                "ExportOptions.plist"]:
        try:
            plistlib.load(open(os.path.join(ROOT, rel), "rb"))
            check(True, f"{rel} parses as plist")
        except Exception as e:  # noqa: BLE001
            check(False, f"{rel} parses as plist ({e})")
    info = plistlib.load(open(os.path.join(ROOT, "KHERJA/Info.plist"), "rb"))
    check(info.get("CFBundleDisplayName") == "BUBU", "Info.plist display name BUBU")
    check(info.get("CFBundleIdentifier") == "$(PRODUCT_BUNDLE_IDENTIFIER)",
          "Info.plist bundle id via $(PRODUCT_BUNDLE_IDENTIFIER)")
    for k in ["NSLocationWhenInUseUsageDescription",
              "NSLocationAlwaysAndWhenInUseUsageDescription",
              "NSPhotoLibraryUsageDescription"]:
        check(k in info, f"Info.plist has {k}")
    check(info.get("KHERJA_API_BASE_URL", "").startswith("http://localhost"),
          "Info.plist API URL is the DEBUG localhost value "
          "(Release must use the production URL — see BUILD.md)")
    exp = plistlib.load(open(os.path.join(ROOT, "ExportOptions.plist"), "rb"))
    check(exp.get("signingStyle") == "automatic",
          "ExportOptions signingStyle == automatic (matches project)")
    check("provisioningProfiles" not in exp and "signingCertificate" not in exp,
          "ExportOptions has no manual-only keys (provisioningProfiles / "
          "signingCertificate)")
    check(exp.get("method") == "app-store-connect",
          "ExportOptions method == app-store-connect")
    priv = plistlib.load(
        open(os.path.join(ROOT, "KHERJA/PrivacyInfo.xcprivacy"), "rb"))
    check(priv.get("NSPrivacyTracking") is False, "PrivacyInfo: tracking false")
    check(any(d.get("NSPrivacyAccessedAPIType") ==
              "NSPrivacyAccessedAPICategoryUserDefaults"
              for d in priv.get("NSPrivacyAccessedAPITypes", [])),
          "PrivacyInfo declares UserDefaults (CA92.1)")

    # Strings + assets.
    # Strings: all keys must exist in all three locales. (Count is NOT
    # hard-coded: a concurrent Phase 8 workstream raised it 359 -> 370
    # with withdrawal.* keys; what matters is per-locale completeness.)
    xc = json.load(open(os.path.join(ROOT, "KHERJA/Localizable.xcstrings")))
    locales = sorted({loc for v in xc["strings"].values()
                      for loc in v.get("localizations", {})})
    incomplete = {k: sorted(set(["ar", "en", "fr"]) -
                            set(v.get("localizations", {})))
                  for k, v in xc["strings"].items()
                  if set(["ar", "en", "fr"]) - set(v.get("localizations", {}))}
    check(len(xc["strings"]) > 0 and locales == ["ar", "en", "fr"]
          and not incomplete,
          f"Localizable.xcstrings: {len(xc['strings'])} keys, locales {locales}, "
          f"every key in all 3 locales"
          + (f" — incomplete: {list(incomplete.items())[:5]}" if incomplete else ""))
    appicon = json.load(open(os.path.join(
        ROOT, "Assets.xcassets/AppIcon.appiconset/Contents.json")))
    missing_icons = [i.get("filename") for i in appicon["images"]
                     if not os.path.exists(os.path.join(
                         ROOT, "Assets.xcassets/AppIcon.appiconset",
                         i.get("filename", "")))]
    check(len(appicon["images"]) == 17 and not missing_icons,
          f"AppIcon: 17 slots, all files present "
          f"({len(missing_icons)} missing)" if not missing_icons else
          f"AppIcon missing files: {missing_icons}")
    check(os.path.exists(os.path.join(
        ROOT, "KHERJA/bubu-splash-scare-final.mp4")),
        "splash video present (bubu-splash-scare-final.mp4)")

    print()
    if failures:
        print(f"RESULT: {len(failures)} FAILURE(S)")
        return 1
    print("RESULT: ALL CHECKS PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
