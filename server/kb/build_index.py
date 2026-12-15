#!/usr/bin/env python3
"""Builds the knowledge index (spec §3) from per-page text: pages/<id>/SOURCE + p<N>.txt.
Usage: build_index.py PAGES_DIR SOURCES_JSON OUT.json.gz
Book text goes ONLY into OUT (kept on the owner's private server), never into Git;
sources.json (titles, authors, licence notes) is the part that is versioned."""
import gzip, json, os, re, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "brain"))
from brain import TOPICS  # same categories as the gateway

AR_TOPICS = {"تشريح": ["تشريح", "عضلات", "هيكل", "نسب"], "منظور": ["منظور", "تلاشي", "الأفق"],
             "تكوين": ["تكوين", "توازن"], "ألوان": ["لون", "ألوان"], "إضاءة": ["ضوء", "ظل", "إضاءة"],
             "شخصيات": ["شخصية", "وجه", "عين", "تعبير"], "خلفيات": ["خلفية"], "حركة": ["حركة", "إيماءة", "وضعية", "توقيت"],
             "رسم هندسي": ["مسقط", "إسقاط", "أبعاد", "قطاع", "تشغيل", "مخرطة"]}
pages_dir, sources_json, out = sys.argv[1:4]
src = json.load(open(sources_json, encoding="utf-8"))
chunks = []
def topics_of(t):
    low = t.lower(); sc = {}
    for k, ws in TOPICS.items(): sc[k] = sum(low.count(w) for w in ws)
    for k, ws in AR_TOPICS.items(): sc[k] = sc.get(k, 0) + sum(t.count(w) for w in ws)
    return [k for k, v in sorted(sc.items(), key=lambda x: -x[1]) if v >= 2][:3]
for bid in sorted(os.listdir(pages_dir)):
    d = os.path.join(pages_dir, bid)
    if not os.path.isdir(d) or bid not in src: continue
    meta = src[bid]
    for f in sorted(os.listdir(d), key=lambda x: int(re.sub(r"\D", "", x) or 0)):
        if not re.fullmatch(r"p\d+\.txt", f): continue
        page = int(f[1:-4]) + int(meta.get("page_offset", 0))
        t = open(os.path.join(d, f), encoding="utf-8", errors="replace").read()
        t = re.sub(r"[ \t]+", " ", t); t = re.sub(r"\n\s*\n+", "\n", t).strip()
        if len(re.findall(r"[A-Za-zء-ي]", t)) < 80: continue   # images / blank / OCR noise
        step = 1200
        for i in range(0, len(t), step - 200):
            part = t[i:i + step]
            if len(part) < 120 and i > 0: break
            chunks.append({"book": bid, "title": meta["title"], "page": page, "topics": topics_of(part) or meta.get("topics", []), "text": part})
with gzip.open(out, "wt", encoding="utf-8") as f:
    json.dump({"version": 1, "chunks": chunks}, f, ensure_ascii=False)
by = {}
for c in chunks: by[c["title"]] = by.get(c["title"], 0) + 1
print(len(chunks), "chunks"); [print(f"  {v:5d}  {k}") for k, v in by.items()]
