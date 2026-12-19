#!/usr/bin/env python3
"""Builds Shakhbat's Arabic overlay for the Rigby2D editor («هيكل»).

Inputs: tools/rigby2d/ar-keys.json (the English UI texts, in order) and
tools/rigby2d/ar-chunks/NNN.json (Arabic texts, 200 per file, aligned by index).
Outputs into rigby2d/shakhbat/: src/editor/i18n/ar.js, and patched copies of
src/editor/i18n.js, src/editor/prefs.js and test/i18n.test.js (Arabic added,
Arabic the default interface language). Run it again after changing a chunk.
"""
import glob, json, os, re, sys
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
UP = os.path.join(ROOT, 'rigby2d', 'upstream')
OV = os.path.join(ROOT, 'rigby2d', 'shakhbat')
T = os.path.join(ROOT, 'tools', 'rigby2d')

keys = json.load(open(os.path.join(T, 'ar-keys.json'), encoding='utf-8'))
ar = {}
for f in sorted(glob.glob(os.path.join(T, 'ar-chunks', '[0-9]*.json'))):
    start = int(os.path.basename(f)[:3]) * 100
    for i, s in enumerate(json.load(open(f, encoding='utf-8'))):
        ar[keys[start + i]] = s
missing = [k for k in keys if k not in ar]
if missing:
    sys.exit(f'{len(missing)} texts have no Arabic')

def w(rel, text):
    p = os.path.join(OV, rel); os.makedirs(os.path.dirname(p), exist_ok=True)
    open(p, 'w', encoding='utf-8').write(text)

body = ''.join(f'  {json.dumps(k, ensure_ascii=False)}: {json.dumps(v, ensure_ascii=False)},\n' for k, v in ar.items())
w('src/editor/i18n/ar.js', '// SPDX-License-Identifier: MIT OR Apache-2.0\n'
  '// Interface text in Arabic (see i18n.js). Keys are the English text.\n'
  '// Shakhbat Studio translation for «هيكل», based on Rigby2D.\n\nexport default {\n' + body + '};\n')

def patch(rel, subs):
    s = open(os.path.join(UP, rel), encoding='utf-8').read()
    for a, b in subs:
        if a not in s: sys.exit(f'{rel}: anchor not found: {a!r}')
        s = s.replace(a, b, 1)
    w(rel, s)

patch('src/editor/i18n.js', [
    ("import it from './i18n/it.js';", "import it from './i18n/it.js';\nimport ar from './i18n/ar.js'; // Shakhbat"),
    ("  ['it', 'Italiano'],\n", "  ['it', 'Italiano'],\n  ['ar', 'العربية'],\n"),
    ("ru, it };", "ru, it, ar };"),
])
patch('src/editor/prefs.js', [
    ("'interface.language': { default: '', options:", "'interface.language': { default: 'ar', options:"),
    ("'ru', 'it'] },", "'ru', 'it', 'ar'] },"),
])
patch('test/i18n.test.js', [
    ("const COMPLETE = ['zh-CN', 'zh-TW', 'ru', 'it'];", "const COMPLETE = ['zh-CN', 'zh-TW', 'ru', 'it', 'ar'];"),
])
patch('src/editor/main.js', [
    ("const app = new App();\n", "const app = new App();\nwindow.__shakhbatApp = app; // Shakhbat: the app bridge imports PSD characters sent from the studio\n"),
])
print(f'ar.js: {len(ar)} texts')
