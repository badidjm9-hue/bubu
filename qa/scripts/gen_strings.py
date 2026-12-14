#!/usr/bin/env python3
"""Writes qa/maestro/.generated/env_<lang>.txt (KEY=VALUE per line) from the app's real string resources.

Each value is turned into a Maestro text pattern (Maestro matches text as a regex): regex characters are escaped, and format
placeholders such as %1$s / %1$d become `.*`. Exit code 1 if a listed key is missing in any language (a real finding)."""
import re, sys, glob, pathlib

ROOT = pathlib.Path(__file__).resolve().parents[2]
RES = ROOT / "kherja-native/android/app/src/main/res"
LANGS = {"en": "values", "fr": "values-fr", "ar": "values-ar"}
CARD = {"en": "English", "fr": "Français", "ar": "العربية"}  # native language names on the chooser cards (literals in the app)
SPECIAL = set(".[](){}*+?^$|\\")

def load(folder):
    out = {}
    for f in sorted(glob.glob(str(RES / folder / "*.xml"))):
        text = pathlib.Path(f).read_text(encoding="utf-8")
        for k, v in re.findall(r'<string name="([A-Za-z0-9_]+)"[^>]*>(.*?)</string>', text, re.S):
            v = re.sub(r"<[^>]+>", "", v).strip()
            v = v.replace("\\'", "'").replace('\\"', '"').replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            out[k] = v
    return out

def to_pattern(value):
    parts = re.split(r"%\d*\$?[sd]", value)
    return ".*".join("".join("\\" + c if c in SPECIAL else c for c in p) for p in parts)

def main():
    keys = [l.strip() for l in (ROOT / "qa/keys/keys.txt").read_text().splitlines() if l.strip() and not l.startswith("#")]
    outdir = ROOT / "qa/maestro/.generated"; outdir.mkdir(parents=True, exist_ok=True)
    data = {lang: load(folder) for lang, folder in LANGS.items()}
    missing = []
    for lang in LANGS:
        lines = [f"LANG_CARD={CARD[lang]}", f"LOCALE={lang}"]
        for k in keys:
            v = data[lang].get(k)
            if not v:
                missing.append(f"{k} [{lang}]"); continue
            lines.append(f"{k}={to_pattern(v)}")
        (outdir / f"env_{lang}.txt").write_text("\n".join(lines) + "\n", encoding="utf-8")
    if missing:
        print("MISSING STRINGS (add to the app, or remove the key from qa/keys/keys.txt):", file=sys.stderr)
        for m in missing: print("  -", m, file=sys.stderr)
        return 1
    print(f"wrote {len(LANGS)} env files with {len(keys)} keys each -> {outdir}")
    return 0

if __name__ == "__main__":
    sys.exit(main())
