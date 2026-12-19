"""Sends a folder of results to the bot owner on Telegram, in the order of captions.json.

captions.json: [{"file": "name.mp4", "caption": "…"}, …]. Videos go as video, GIFs as animation,
PNG/JPG as photo, anything else as a document. Prints one line per file (sent or failed).
"""
import json, os, sys, time
import tg

d = sys.argv[1]
items = json.load(open(os.path.join(d, "captions.json"), encoding="utf-8"))
_, chat = tg.creds()
head = items[0].get("intro") if items and "intro" in items[0] else None
if head:
    tg.send(head)
ok = 0
for it in items:
    f = it.get("file")
    if not f:
        continue
    p = os.path.join(d, f)
    ext = f.rsplit(".", 1)[-1].lower()
    kind = {"mp4": "video", "webm": "video", "gif": "animation", "png": "photo", "jpg": "photo", "jpeg": "photo"}.get(ext, "document")
    if kind == "photo" and os.path.getsize(p) > 9_500_000:
        kind = "document"
    good = tg.send_file(chat, p, kind, it.get("caption", ""))
    ok += good
    print(("sent " if good else "FAILED ") + f)
    time.sleep(1.5)
print(f"{ok}/{sum(1 for i in items if i.get('file'))} sent")
