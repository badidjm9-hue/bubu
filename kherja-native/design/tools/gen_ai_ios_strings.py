#!/usr/bin/env python3
"""Merges the BUBU AI / scheduling / routines / memory / night-dispatch strings into ios/KHERJA/Localizable.xcstrings.
Single source of truth = the Android generators (gen_ai_strings.py: (en, ar, fr); gen_sched_strings.py: (en, fr, ar)), so the two
apps never drift. Conversions: key `ai_title` -> `ai.title`; Android `%1$s` -> iOS `%1$@` (`%1$d` unchanged).
Idempotent: re-running overwrites only these keys. Usage: python3 design/tools/gen_ai_ios_strings.py"""
import json, os, re, sys
HERE = os.path.dirname(os.path.abspath(__file__))
XC = os.path.join(HERE, '..', '..', 'ios', 'KHERJA', 'Localizable.xcstrings')

def load(name, marker):
    src = open(os.path.join(HERE, name), encoding='utf-8').read()
    ns = {}
    exec(src[:src.index(marker)], ns)  # only the string table; never the Android file writer below it
    return ns['S']

ai = load('gen_ai_strings.py', 'base = os.path.join')          # key -> (en, ar, fr)
sched = load('gen_sched_strings.py', "base = '")               # key -> (en, fr, ar)
table = {}
for k, (en, ar, fr) in ai.items():
    table[k.replace('_', '.', 1)] = {'en': en, 'ar': ar, 'fr': fr}
for k, (en, fr, ar) in sched.items():
    table[k.replace('_', '.', 1)] = {'en': en, 'ar': ar, 'fr': fr}

def ios(v):
    return re.sub(r'%(\d)\$s', r'%\1$@', v)

cat = json.load(open(XC, encoding='utf-8'))
added = changed = 0
for key, loc in table.items():
    entry = {'localizations': {l: {'stringUnit': {'state': 'translated', 'value': ios(loc[l])}} for l in ('ar', 'fr', 'en')}}
    if key not in cat['strings']: added += 1
    elif cat['strings'][key] != entry: changed += 1
    cat['strings'][key] = entry
cat['strings'] = dict(sorted(cat['strings'].items()))
json.dump(cat, open(XC, 'w', encoding='utf-8'), indent=2, ensure_ascii=False, separators=(',', ': '))
open(XC, 'a', encoding='utf-8').write('\n')
print(f'{len(table)} AI keys ({added} added, {changed} changed); catalog now {len(cat["strings"])} keys')
