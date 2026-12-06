#!/usr/bin/env python3
"""BUBU iOS — structural verification for KHERJA.xcodeproj (Phase 8).

Contracts v2: checks BOTH targets (BUBU / BUBU Driver): each one's Sources phase holds every Swift file on disk
exactly once, resources, bundle ids, compilation conditions, plists, entitlements, schemes and both AppIcon sets.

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

    # Swift files: on disk vs referenced.
    on_disk = sorted(os.path.relpath(os.path.join(d, f), ROOT)
                     for d, _, fs in os.walk(os.path.join(ROOT, "KHERJA"))
                     for f in fs if f.endswith(".swift"))
    referenced = sorted(os.path.relpath(p, ROOT)
                        for p, _ in resolved.values()
                        if p.endswith(".swift") and os.path.exists(p))
    check(on_disk == referenced,
          f"Swift files on disk == referenced ({len(on_disk)} on disk, "
          f"{len(referenced)} referenced)"
          + ("" if on_disk == referenced else
             f" — only-on-disk: {sorted(set(on_disk) - set(referenced))}; "
             f"only-referenced: {sorted(set(referenced) - set(on_disk))}"))
    buildfile_to_ref = dict(re.findall(
        r"([0-9A-F]{24})\s*=\s*\{isa = PBXBuildFile; fileRef = ([0-9A-F]{24});",
        text))

    # Contracts v2 §5: TWO targets sharing ALL sources (same APIClient / models / flows);
    # only SWIFT_ACTIVE_COMPILATION_CONDITIONS (APP_PASSENGER / APP_DRIVER) differs.
    def obj(oid):
        m = re.search(re.escape(oid) + r"\s*=\s*\{", text)
        if not m:
            return ""
        depth, i = 0, m.end() - 1
        while i < len(text):
            if text[i] == "{":
                depth += 1
            elif text[i] == "}":
                depth -= 1
                if depth == 0:
                    return text[m.start():i + 1]
            i += 1
        return ""

    def ids_in(block, key):
        m = re.search(key + r" = \((.*?)\);", block, re.S)
        return re.findall(r"([0-9A-F]{24})", m.group(1)) if m else []

    targets = {}
    for tid in re.findall(r"([0-9A-F]{24})\s*=\s*\{isa = PBXNativeTarget;", text):
        blk = obj(tid)
        name = re.search(r'name = ("[^"]+"|[^;]+);', blk).group(1).strip('"')
        targets[name] = (tid, blk)
    check(sorted(targets) == ["BUBU", "BUBU Driver"],
          f"native targets are exactly BUBU + BUBU Driver (found {sorted(targets)})")
    project_targets = ids_in(obj(re.search(r"rootObject = ([0-9A-F]{24});", text).group(1)), "targets")
    check(sorted(project_targets) == sorted(t[0] for t in targets.values()),
          "both targets listed in PBXProject.targets")

    expect = {
        "BUBU": {"bundle": "dz.bubu.passenger", "cond": "APP_PASSENGER", "plist": "KHERJA/Info.plist",
                 "ent": "KHERJA/KHERJA.entitlements", "icon": "AppIcon", "product": "BUBU.app"},
        "BUBU Driver": {"bundle": "dz.bubu.driver", "cond": "APP_DRIVER", "plist": "KHERJA/Info-Driver.plist",
                        "ent": "KHERJA/KHERJADriver.entitlements", "icon": "AppIconDriver",
                        "product": "BUBUDriver.app"},
    }
    all_build_file_ids = []
    for name, (tid, blk) in sorted(targets.items()):
        e = expect.get(name)
        if not e:
            continue
        phases = ids_in(blk, "buildPhases")
        kinds = {re.search(r"isa = (PBX\w+BuildPhase)", obj(p)).group(1): p for p in phases}
        check(set(kinds) == {"PBXSourcesBuildPhase", "PBXResourcesBuildPhase", "PBXFrameworksBuildPhase"},
              f"[{name}] has Sources + Resources + Frameworks phases")
        src_ids = ids_in(obj(kinds.get("PBXSourcesBuildPhase", "")), "files")
        res_ids = ids_in(obj(kinds.get("PBXResourcesBuildPhase", "")), "files")
        all_build_file_ids += src_ids + res_ids
        in_src = sorted(os.path.relpath(resolved[buildfile_to_ref[b]][0], ROOT)
                        for b in src_ids if b in buildfile_to_ref and buildfile_to_ref[b] in resolved)
        dupes = sorted({x for x in in_src if in_src.count(x) > 1})
        check(sorted(set(in_src)) == on_disk and not dupes,
              f"[{name}] Sources phase contains every Swift file ({len(set(in_src))}/{len(on_disk)})"
              + ("" if sorted(set(in_src)) == on_disk else
                 f" — missing: {sorted(set(on_disk) - set(in_src))}; extra: {sorted(set(in_src) - set(on_disk))}")
              + (f" — duplicates: {dupes}" if dupes else ""))
        res_refs = sorted(resolved[buildfile_to_ref[b]][1] for b in res_ids
                          if b in buildfile_to_ref and buildfile_to_ref[b] in resolved)
        for want in ["Assets.xcassets", "LaunchScreen.storyboard", "PrivacyInfo.xcprivacy",
                     "Localizable.xcstrings", "bubu-splash-scare-final.mp4"]:
            check(want in res_refs, f"[{name}] Resources phase contains {want}")
        fonts = [r for r in res_refs if r.endswith(".ttf")]
        check(len(fonts) >= 16, f"[{name}] Resources phase has the {len(fonts)} TTF fonts (>= 16)")
        cfgs = [obj(c) for c in ids_in(obj(re.search(r"buildConfigurationList = ([0-9A-F]{24});", blk).group(1)),
                                       "buildConfigurations")]
        check(len(cfgs) == 2, f"[{name}] Debug + Release configurations")
        for c in cfgs:
            cname = re.search(r"name = (\w+); \}$", c).group(1)
            def setting(key):
                m = re.search(r"(?<![A-Z_])" + key + r' = ("[^"]*"|[^;]+);', c)
                return m.group(1).strip('"') if m else None
            conds = (setting("SWIFT_ACTIVE_COMPILATION_CONDITIONS") or "").split()
            check(setting("PRODUCT_BUNDLE_IDENTIFIER") == e["bundle"],
                  f"[{name}/{cname}] bundle id {e['bundle']}")
            check(e["cond"] in conds and not ({"APP_PASSENGER", "APP_DRIVER"} - {e["cond"]}) & set(conds)
                  and (("DEBUG" in conds) == (cname == "Debug")),
                  f"[{name}/{cname}] compilation conditions {conds}")
            check(setting("INFOPLIST_FILE") == e["plist"], f"[{name}/{cname}] Info.plist {e['plist']}")
            check(setting("CODE_SIGN_ENTITLEMENTS") == e["ent"]
                  and os.path.exists(os.path.join(ROOT, e["ent"])),
                  f"[{name}/{cname}] entitlements {e['ent']} (exists)")
            check(setting("ASSETCATALOG_COMPILER_APPICON_NAME") == e["icon"], f"[{name}/{cname}] AppIcon {e['icon']}")
            check(setting("IPHONEOS_DEPLOYMENT_TARGET") == "17.0", f"[{name}/{cname}] iOS 17.0")
            check(setting("CODE_SIGN_STYLE") == "Automatic", f"[{name}/{cname}] automatic signing")
        prod = re.search(r"productReference = ([0-9A-F]{24});", blk).group(1)
        check(resolved.get(prod, ("", ""))[1] == e["product"], f"[{name}] product {e['product']}")
    check(len(all_build_file_ids) == len(set(all_build_file_ids)),
          "no PBXBuildFile shared between the two targets' phases")
    check("DEVELOPMENT_TEAM" not in text,
          "no DEVELOPMENT_TEAM baked in (must be set on the Mac by the user)")
    check("com.apple.Push" in text,
          "Push capability declared (SystemCapabilities com.apple.Push)")
    schemes = os.path.join(ROOT, "KHERJA.xcodeproj/xcshareddata/xcschemes")
    for sname, tname in [("BUBU.xcscheme", "BUBU"), ("BUBU Driver.xcscheme", "BUBU Driver")]:
        sp = os.path.join(schemes, sname)
        ok = os.path.exists(sp) and tname in targets and \
            f'BlueprintIdentifier = "{targets[tname][0]}"' in open(sp).read()
        check(ok, f"shared scheme {sname} points at target {tname}")

    # Plists parse + key checks.
    for rel in ["KHERJA/Info.plist", "KHERJA/Info-Driver.plist", "KHERJA/PrivacyInfo.xcprivacy",
                "ExportOptions.plist", "ExportOptions-Driver.plist", "KHERJA/KHERJA.entitlements",
                "KHERJA/KHERJADriver.entitlements"]:
        try:
            plistlib.load(open(os.path.join(ROOT, rel), "rb"))
            check(True, f"{rel} parses as plist")
        except Exception as e:  # noqa: BLE001
            check(False, f"{rel} parses as plist ({e})")
    info = plistlib.load(open(os.path.join(ROOT, "KHERJA/Info.plist"), "rb"))
    check(info.get("CFBundleDisplayName") == "BUBU", "Info.plist display name BUBU")
    dinfo = plistlib.load(open(os.path.join(ROOT, "KHERJA/Info-Driver.plist"), "rb"))
    check(dinfo.get("CFBundleDisplayName") == "BUBU Driver", "Info-Driver.plist display name BUBU Driver")
    check(dinfo.get("CFBundleIdentifier") == "$(PRODUCT_BUNDLE_IDENTIFIER)", "Info-Driver.plist bundle id via build setting")
    for label, pl in [("Info.plist", info), ("Info-Driver.plist", dinfo)]:
        check(set(pl.get("UIBackgroundModes", [])) >= {"bluetooth-central", "bluetooth-peripheral"},
              f"{label} UIBackgroundModes has bluetooth-central + bluetooth-peripheral")
        for k in ["NSBluetoothAlwaysUsageDescription", "NSLocationWhenInUseUsageDescription",
                  "NSLocationAlwaysAndWhenInUseUsageDescription"]:
            check(bool(pl.get(k)), f"{label} has {k}")
        check(pl.get("UIAppFonts") == info.get("UIAppFonts"), f"{label} UIAppFonts identical in both apps")
    # BUBU AI voice (AI_CONTRACT_V1): microphone + speech usage strings belong to the PASSENGER target ONLY.
    for k in ["NSSpeechRecognitionUsageDescription", "NSMicrophoneUsageDescription"]:
        check(bool(info.get(k)), f"Info.plist (passenger) has {k}")
        check(k not in dinfo, f"Info-Driver.plist (driver) has NO {k}")
    schemes_info = {tuple(u.get("CFBundleURLSchemes", [])) for u in info.get("CFBundleURLTypes", [])}
    schemes_drv = {tuple(u.get("CFBundleURLSchemes", [])) for u in dinfo.get("CFBundleURLTypes", [])}
    check(not (schemes_info & schemes_drv), f"the two apps do not share a URL scheme ({schemes_info} / {schemes_drv})")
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
    dexp = plistlib.load(open(os.path.join(ROOT, "ExportOptions-Driver.plist"), "rb"))
    check(dexp.get("signingStyle") == "automatic" and dexp.get("method") == "app-store-connect"
          and dexp.get("teamID") == "", "ExportOptions-Driver: automatic, app-store-connect, teamID placeholder empty")
    check(exp.get("teamID") == "", "ExportOptions (passenger): teamID placeholder empty")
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
    for setname in ["AppIcon", "AppIconDriver"]:
        base = os.path.join(ROOT, f"Assets.xcassets/{setname}.appiconset")
        appicon = json.load(open(os.path.join(base, "Contents.json")))
        missing_icons = [i.get("filename") for i in appicon["images"]
                         if not os.path.exists(os.path.join(base, i.get("filename", "")))]
        bad_size, alpha = [], []
        for i in appicon["images"]:
            fp = os.path.join(base, i.get("filename", ""))
            if not os.path.exists(fp):
                continue
            head = open(fp, "rb").read(33)
            w, h = int.from_bytes(head[16:20], "big"), int.from_bytes(head[20:24], "big")
            want = round(float(i["size"].split("x")[0]) * int(i["scale"][0]))
            if (w, h) != (want, want):
                bad_size.append(f"{i['filename']} {w}x{h}!={want}")
            if head[25] in (4, 6):  # PNG colour type with alpha
                alpha.append(i["filename"])
        check(len(appicon["images"]) == 17 and not missing_icons and not bad_size and not alpha,
              f"{setname}: 17 slots, all files present, pixel sizes match, no alpha channel"
              + (f" — missing {missing_icons}" if missing_icons else "")
              + (f" — wrong size {bad_size}" if bad_size else "")
              + (f" — alpha {alpha}" if alpha else ""))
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
