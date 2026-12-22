#!/usr/bin/env python3
"""Shakhbat brain gateway (stdlib only). Spec §3/§19.
 - /v1/chat/completions : OpenAI-compatible. Retrieves passages from the indexed art books
   (RAG, with book + page), adds them to the system message, forwards to the local model.
   This is retrieval, NOT training: the model weights do not change.
 - /v1/models           : passthrough.
 - /rag/search?q=..&k=5 : returns the passages and their sources.
 - /events (POST)       : the app reports finished drawings/videos (for Telegram counts/alerts).
 - /health              : model + index state.
 - /team/...            : خادم وكلاء شخبط (21 وكيل + أدوات الاستوديو، server/agents) على 127.0.0.1:8095، بنفس المفتاح.
Auth: Bearer key from /opt/shakhbat/api.key. The model itself listens on 127.0.0.1 only."""
import base64, gzip, json, math, os, re, sys, threading, time, urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

D = os.environ.get("SHAKHBAT_HOME", "/opt/shakhbat")
MODEL = os.environ.get("MODEL_URL", "http://127.0.0.1:8080")
PORT = int(os.environ.get("BRAIN_PORT", "8090"))
KEY = open(f"{D}/api.key").read().strip() if os.path.exists(f"{D}/api.key") else os.environ.get("BRAIN_KEY", "")
INDEX = f"{D}/kb/index.json.gz"
EVENTS = f"{D}/events.jsonl"

# Arabic (fusha + Iraqi) art vocabulary -> English terms used in the books.
AR_EN = {
 "عين": "eye eyes", "عيون": "eye eyes", "بؤبؤ": "pupil iris", "حاجب": "brow eyebrow", "رمش": "lash blink",
 "وجه": "face head features", "راس": "head skull", "رأس": "head skull", "فم": "mouth lips", "شفايف": "lips mouth",
 "انف": "nose", "أنف": "nose", "اذن": "ear", "أذن": "ear", "شعر": "hair", "رقبة": "neck",
 "ايد": "hand hands", "يد": "hand hands", "ايدين": "hands", "اصابع": "fingers finger", "أصابع": "fingers finger",
 "رجل": "leg legs foot", "رجلين": "legs", "قدم": "foot feet", "جسم": "body figure", "جسد": "body figure",
 "نسب": "proportion proportions", "تشريح": "anatomy skeleton muscles", "عضلات": "muscles", "هيكل": "skeleton",
 "تعبير": "expression emotion", "تعابير": "expressions emotion", "يضحك": "laugh smile", "حزين": "sad",
 "زعلان": "angry", "غضب": "anger angry", "خوف": "fear", "مفاجأة": "surprise",
 "منظور": "perspective vanishing point horizon", "افق": "horizon eye level", "أفق": "horizon eye level",
 "تكوين": "composition layout", "خلفية": "background setting", "خلفيات": "backgrounds layout",
 "لون": "color colour", "الوان": "colors colour", "ألوان": "colors colour", "ظل": "shadow shading", "تظليل": "shading tone",
 "اضاءة": "light lighting", "إضاءة": "light lighting", "ضوء": "light",
 "شخصية": "character", "شخصيات": "characters", "كرتون": "cartoon", "كاريكاتير": "caricature cartoon", "انمي": "anime manga",
 "حركة": "motion movement action", "تحريك": "animation animate", "مشي": "walk walking cycle", "ركض": "run running",
 "قفز": "jump leap", "يقفز": "jump leap", "توقيت": "timing", "تباعد": "spacing", "توقع": "anticipation",
 "متابعة": "follow through", "مط": "squash stretch", "ضغط": "squash stretch", "قوس": "arc arcs",
 "اطار": "frame drawing", "إطار": "frame", "فريم": "frame frames", "مفتاح": "key extreme", "وضعية": "pose poses",
 "عظام": "skeleton bones rig", "مفاصل": "joints", "خط": "line lines", "خطوط": "lines contour", "سكتش": "sketch rough",
 "رسم": "drawing draw", "ارسم": "draw drawing", "قصة": "story", "كوميكس": "comics panel", "لقطة": "shot staging",
 "كاميرا": "camera", "مشهد": "scene staging", "حيوان": "animal", "كلب": "dog", "قطة": "cat", "طير": "bird",
 "شجرة": "tree", "بيت": "house building", "سيارة": "car", "ملابس": "clothes clothing folds", "طيات": "folds drapery",
}
TOPICS = {  # spec §3 categories, by English keywords
 "تشريح": ["anatomy", "skeleton", "muscle", "proportion", "figure", "torso", "bone"],
 "منظور": ["perspective", "vanishing", "horizon", "eye level", "foreshorten"],
 "تكوين": ["composition", "layout", "staging", "balance", "design"],
 "ألوان": ["color", "colour", "hue", "palette", "value"],
 "إضاءة": ["light", "shadow", "shading", "tone", "highlight"],
 "شخصيات": ["character", "face", "head", "expression", "eye", "mouth", "cartoon", "caricature"],
 "خلفيات": ["background", "setting", "landscape", "building", "room"],
 "حركة": ["animation", "timing", "spacing", "walk", "action", "motion", "anticipation", "squash", "pose", "in-between", "inbetween", "key"],
 "Rigging": ["rig", "joint", "puppet", "bones", "pivot"],
}
# كل موضوع ← أدوات المحرك الحقيقية التي تطبقه (نفس معرفات سجل الأدوات بالتطبيق)
TOPIC_TOOLS = {
 "تشريح": "paint.brush (الفرشاة) على طبقة سكتش جديدة layer.new", "منظور": "layer.new لخطوط المنظور + paint.brush",
 "تكوين": "layer.new لكل عنصر + paint.brush", "ألوان": "paint.color + fill.lasso / fill.bucket",
 "إضاءة": "طبقة ظل layer.new + fill.lasso بلون أغمق", "شخصيات": "layer.new لكل جزء + paint.brush + fill.lasso",
 "خلفيات": "layer.new خلف الشخصية + fill.bucket + paint.brush", "حركة": "frame.add + onion.skin + frame.hold (التوقيت)",
 "Rigging": "استوديو العظام: bones.layer / bones.bind / mesh.deform",
}
WORD = re.compile(r"[A-Za-z]{2,}|[ء-ي]{2,}")
STOP = set("the and for with that this from are was were you your can will have has not but its into they their them then than when what which while there here also more most some such only very just each other one two may out how all any been our who him his her she use used using made make like over under".split())

AR_STOP = set("شلون اريد أريد ارسم ارسملي رسم رسمه رسمة سوي سوّي سويلي كيف هذا هذه هاي ذاك على الى إلى من في مع عن بس شنو ليش وين لو او أو كل جدا هواية شوية كرتوني كرتونيه كرتونية كرتون ابي ابغى عندي قبلها بعدها وحده وحدة واحد".split())

def norm_ar(w):
    w = re.sub("[إأآا]", "ا", w); w = w.replace("ة", "ه").replace("ى", "ي")
    return w[2:] if w.startswith("ال") and len(w) > 4 else w

def toks(t):
    out = []
    for w in WORD.findall(t):
        if w[0] < "؀":
            w = w.lower()
            if w in STOP: continue
            if len(w) > 4 and w.endswith("s"): w = w[:-1]
        else:
            if w in AR_STOP: continue
            w = norm_ar(w)
            if w in AR_STOP_N: continue
        out.append(w)
    return out

AR_STOP_N = {norm_ar(w) for w in AR_STOP}
AR_EN_N = {norm_ar(k): v for k, v in AR_EN.items()}

class Index:
    def __init__(self, path):
        self.docs, self.df, self.tf, self.len, self.avg = [], {}, [], [], 1.0
        if not os.path.exists(path): return
        with gzip.open(path, "rt", encoding="utf-8") as f:
            self.docs = json.load(f)["chunks"]
        for d in self.docs:
            c = {}
            for w in toks(d["text"]): c[w] = c.get(w, 0) + 1
            self.tf.append(c); self.len.append(sum(c.values()))
            for w in c: self.df[w] = self.df.get(w, 0) + 1
        self.avg = sum(self.len) / max(1, len(self.len))

    def expand(self, q):
        ws = toks(q); extra = []
        for w in ws:
            for k, v in AR_EN_N.items():
                if w == k or (len(k) >= 3 and w.startswith(k)): extra += v.split()
        return ws + [e.rstrip("s") if len(e) > 4 else e for e in extra]

    def search(self, q, k=5, topic=None):
        if not self.docs: return []
        qs = self.expand(q); N = len(self.docs); res = []
        for i, c in enumerate(self.tf):
            if topic and topic not in self.docs[i].get("topics", []): continue
            s = 0.0
            for w in qs:
                f = c.get(w)
                if not f: continue
                idf = math.log(1 + (N - self.df[w] + 0.5) / (self.df[w] + 0.5))
                s += idf * f * 2.2 / (f + 1.2 * (0.25 + 0.75 * self.len[i] / self.avg))
            if s > 0: res.append((s, i))
        res.sort(reverse=True); out, seen = [], set()
        for s, i in res:
            d = self.docs[i]; key = (d["book"], d["page"])
            if key in seen: continue
            seen.add(key); out.append({"score": round(s, 2), **d})
            if len(out) >= k: break
        return out

IDX = Index(INDEX)

def last_user_text(msgs):
    for m in reversed(msgs):
        if m.get("role") == "user":
            c = m.get("content")
            if isinstance(c, str): return c
            if isinstance(c, list): return " ".join(p.get("text", "") for p in c if isinstance(p, dict))
    return ""

def with_rag(body):
    msgs = body.get("messages", [])
    q = last_user_text(msgs)
    if not q or body.get("rag") is False: return body, []
    # 2 short excerpts: every extra token costs ~15 ms of reading on this 2-core server
    hits = [h for h in IDX.search(q, k=int(body.pop("rag_k", 2)) if isinstance(body.get("rag_k"), int) else 2) if h["score"] >= 4.0]
    body.pop("rag", None)
    if not hits: return body, []
    ref = "مراجع من كتب الرسم المفهرسة (استخدمها إذا تفيد، واذكر المصدر بالاسم والصفحة إذا اعتمدت عليها، ولا تخترع مصدر):\n" + \
          "\n".join(f"[{h['title']} ص{h['page']} | {', '.join(h.get('topics', []))}] {h['text'][:450]}" for h in hits)
    tops = []
    for h in hits:
        for t in h.get("topics", []):
            if t in TOPIC_TOOLS and t not in tops: tops.append(t)
    if tops: ref += "\nطبّق القاعدة بأدوات المحرك الحقيقية فقط: " + "؛ ".join(f"{t}: {TOPIC_TOOLS[t]}" for t in tops[:3])
    # the excerpts go with the LAST user message, never into the system prompt: the long fixed
    # instructions then stay identical between messages and the model reuses them from its cache
    li = max((i for i, m in enumerate(msgs) if m.get("role") == "user"), default=-1)
    if li >= 0 and isinstance(msgs[li].get("content"), str):
        msgs = msgs[:li] + [{"role": "user", "content": ref + "\n\n" + msgs[li]["content"]}] + msgs[li + 1:]
    elif li >= 0 and isinstance(msgs[li].get("content"), list):
        msgs = msgs[:li] + [{"role": "user", "content": [{"type": "text", "text": ref}] + msgs[li]["content"]}] + msgs[li + 1:]
    else:
        msgs = msgs + [{"role": "user", "content": ref}]
    body["messages"] = msgs
    return body, hits

def ops():
    """Telegram helpers (channel, queue) from $D/ops/tg.py, loaded on first use."""
    if f"{D}/ops" not in sys.path: sys.path.insert(0, f"{D}/ops")
    import tg
    return tg


def log_event(e):
    e["at"] = int(time.time())
    with open(EVENTS, "a", encoding="utf-8") as f: f.write(json.dumps(e, ensure_ascii=False) + "\n")
    hook = f"{D}/ops/notify.py"
    if os.path.exists(hook):
        threading.Thread(target=lambda: os.system(f"python3 {hook} event >/dev/null 2>&1"), daemon=True).start()

AGENTS_URL = os.environ.get("AGENTS_URL", "http://127.0.0.1:8095")
RISHA_URL = os.environ.get("RISHA_URL", "http://127.0.0.1:8097")


class H(BaseHTTPRequestHandler):
    def _team(self, method):
        """/team/... → خادم الوكلاء الداخلي (127.0.0.1:8095) بنفس المفتاح؛ يمرر البث (SSE) أول بأول."""
        u = urlparse(self.path)
        path = u.path[len("/team"):] or "/"
        if path != "/health" and not self._auth(): return
        n = int(self.headers.get("Content-Length", "0") or 0)
        media = path.startswith("/v1/media/")   # رفع صورة/فيديو لأدوات الاستوديو: حد أكبر ونمرر نوع الملف
        if n > (24 * 1024 * 1024 if media else 512 * 1024): return self._send(413, {"error": "too large"})
        data = self.rfile.read(n) if n else None
        ct = (self.headers.get("Content-Type") or "application/json") if media else "application/json"
        h = {"Content-Type": ct, "Authorization": "Bearer " + KEY,
             "X-Forwarded-For": self.client_address[0]}
        q = ("?" + u.query) if u.query else ""
        try:
            r = urllib.request.urlopen(urllib.request.Request(AGENTS_URL + path + q, data, h, method=method), timeout=900)
        except urllib.error.HTTPError as e:
            body = e.read()[:4000]
            self.send_response(e.code); self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body))); self.end_headers(); self.wfile.write(body); return
        except Exception:
            return self._send(503, {"error": "خادم الوكلاء مو شغال"})
        ctype = r.headers.get("Content-Type", "application/json")
        if "event-stream" in ctype:
            self.send_response(200); self.send_header("Content-Type", "text/event-stream"); self.send_header("Cache-Control", "no-cache")
            self.send_header("Connection", "close"); self.end_headers()
            try:
                while True:
                    line = r.readline()
                    if not line: break
                    self.wfile.write(line)
                    if line in (b"\n", b"\r\n"): self.wfile.flush()
            except (BrokenPipeError, ConnectionResetError):
                pass
            self.close_connection = True
            return
        body = r.read()
        self.send_response(r.status); self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(len(body)))
        self.end_headers(); self.wfile.write(body)

    def _risha(self, method):
        """/risha/... → فريق وكلاء ريشة (127.0.0.1:8097). ريشة تتحقق بنفسها من رمز جهازها؛ البوابة بس تمرر (بدون مفتاح شخبط)."""
        n = int(self.headers.get("Content-Length", "0") or 0)
        if n > 60 * 1024 * 1024: return self._send(413, {"error": "too large"})
        data = self.rfile.read(n) if n else None
        h = {"Content-Type": self.headers.get("Content-Type") or "application/json"}
        if self.headers.get("Authorization"): h["Authorization"] = self.headers["Authorization"]
        try:
            r = urllib.request.urlopen(urllib.request.Request(RISHA_URL + self.path, data, h, method=method), timeout=120)
            code, body, ctype = r.status, r.read(), r.headers.get("Content-Type", "application/json")
        except urllib.error.HTTPError as e:
            code, body, ctype = e.code, e.read()[:4000], "application/json; charset=utf-8"
        except Exception:
            return self._send(503, {"error": "فريق ريشة مو شغال"})
        self.send_response(code); self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(len(body)))
        self.end_headers(); self.wfile.write(body)

    def do_DELETE(self):
        if urlparse(self.path).path.startswith("/team/"): return self._team("DELETE")
        self._send(404, {"error": "not found"})

    def do_PUT(self):
        if urlparse(self.path).path.startswith("/team/"): return self._team("PUT")
        self._send(404, {"error": "not found"})

    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def _send(self, code, obj, extra=None):
        b = json.dumps(obj, ensure_ascii=False).encode()
        self.send_response(code); self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(b)))
        for k, v in (extra or {}).items(): self.send_header(k, v)
        self.end_headers(); self.wfile.write(b)
    def _auth(self):
        if KEY and self.headers.get("Authorization", "") != "Bearer " + KEY:
            self._send(401, {"error": "unauthorized"}); return False
        return True
    def _model(self, path, data=None, method="GET"):
        h = {"Content-Type": "application/json", "Authorization": "Bearer " + KEY}
        return urllib.request.urlopen(urllib.request.Request(MODEL + path, data, h, method=method), timeout=1800)
    def do_GET(self):
        u = urlparse(self.path)
        if u.path.startswith("/risha/"): return self._risha("GET")
        if u.path.startswith("/team/"): return self._team("GET")
        if u.path == "/health":
            try: ok = self._model("/health").status == 200
            except Exception: ok = False
            return self._send(200 if ok else 503, {"model": "ok" if ok else "down", "kb_chunks": len(IDX.docs)})
        if not self._auth(): return
        if u.path == "/v1/models":
            try: return self._send(200, json.load(self._model("/v1/models")))
            except Exception as e: return self._send(502, {"error": str(e)})
        if u.path == "/commands":
            # أوامر الرسم الجاية من بوت تيليجرام (التطبيق يسحبها وهو مفتوح)
            try: return self._send(200, {"commands": ops().pending()})
            except Exception as e: return self._send(500, {"error": type(e).__name__})
        if u.path == "/rag/search":
            p = parse_qs(u.query); q = p.get("q", [""])[0]
            return self._send(200, {"query": q, "results": IDX.search(q, int(p.get("k", ["5"])[0]), p.get("topic", [None])[0])})
        self._send(404, {"error": "not found"})
    def do_POST(self):
        u = urlparse(self.path)
        if u.path.startswith("/risha/"): return self._risha("POST")
        if u.path.startswith("/team/"): return self._team("POST")
        if u.path == "/pair":
            # التطبيق يبدل رمز الربط (من بوت تيليجرام، 15 دقيقة، مرة وحدة) بالمفاتيح؛ بدون مفتاح لأن هذا هو الغرض
            n = min(int(self.headers.get("Content-Length", "0") or 0), 4096)
            try: code = json.loads(self.rfile.read(n) or b"{}").get("code", "")
            except Exception: return self._send(400, {"error": "bad json"})
            time.sleep(1.0)   # يبطئ التخمين
            keys = ops().redeem_pair(code)
            if not keys: return self._send(403, {"error": "الرمز غلط أو انتهى؛ اطلب رمز جديد بأمر /app بالبوت"})
            log_event({"type": "drawing", "title": "ربط التطبيق بالسيرفر"})
            return self._send(200, keys)
        if not self._auth(): return
        n = int(self.headers.get("Content-Length", "0") or 0)
        if n > 70 * 1024 * 1024: return self._send(413, {"error": "too large"})
        raw = self.rfile.read(n) if n else b"{}"
        try: body = json.loads(raw or b"{}")
        except Exception: return self._send(400, {"error": "bad json"})
        if u.path == "/events":
            if body.get("type") not in ("drawing", "video", "task_failed"): return self._send(400, {"error": "type"})
            log_event({k: body[k] for k in ("type", "title", "seconds", "width", "height", "frames", "error") if k in body})
            return self._send(200, {"ok": True})
        if u.path == "/commands/ack":
            ops().ack([str(i) for i in body.get("ids", [])][:100]); return self._send(200, {"ok": True})
        if u.path == "/publish":
            # عمل خلص بالتطبيق (رسمة أو فيديو) → ينزل بقناة بهاء + نسخة لصاحب البوت
            kind = "video" if body.get("kind") == "video" else "photo"
            try: data = base64.b64decode(body.get("data_b64", ""), validate=True)
            except Exception: return self._send(400, {"error": "data"})
            if not data: return self._send(400, {"error": "empty"})
            ext = {"video": ".mp4"}.get(kind, ".png")
            tmp = f"{D}/tmp_publish_{int(time.time() * 1000)}{ext}"
            open(tmp, "wb").write(data)
            try:
                t = ops(); cap = str(body.get("caption", ""))[:900]
                ch = t.channel(); ok_ch = bool(ch) and t.send_file(ch, tmp, kind, cap)
                log_event({"type": kind == "video" and "video" or "drawing", "title": cap[:80]})
                return self._send(200, {"ok": True, "channel": ok_ch})
            finally:
                try: os.remove(tmp)
                except OSError: pass
        if u.path != "/v1/chat/completions": return self._send(404, {"error": "not found"})
        body, hits = with_rag(body)
        src = "; ".join(f"{h['title']} p{h['page']}" for h in hits)
        try:
            r = self._model("/v1/chat/completions", json.dumps(body).encode(), "POST")
        except urllib.error.HTTPError as e:
            return self._send(e.code, {"error": e.read().decode(errors="replace")[:500]})
        except Exception as e:
            log_event({"type": "task_failed", "error": "model: " + str(e)[:200]})
            return self._send(502, {"error": "model unavailable"})
        if body.get("stream"):
            self.send_response(200); self.send_header("Content-Type", "text/event-stream")
            self.send_header("X-Shakhbat-Sources", src.encode("utf-8").decode("latin-1", "ignore")[:900])
            self.send_header("Connection", "close"); self.end_headers()
            while True:
                chunk = r.read(1024)
                if not chunk: break
                self.wfile.write(chunk); self.wfile.flush()
            self.close_connection = True
            return
        d = json.load(r); d["shakhbat_sources"] = [{"book": h["title"], "page": h["page"], "topics": h.get("topics", [])} for h in hits]
        self._send(200, d)

if __name__ == "__main__":
    if len(sys.argv) > 1 and sys.argv[1] == "selftest":
        print("chunks", len(IDX.docs))
        for q in sys.argv[2:] or ["شلون ارسم عيون كرتونية معبرة", "منظور غرفة بنقطة تلاشي وحدة", "توقيت القفزة والتوقع قبلها"]:
            print("Q:", q)
            for h in IDX.search(q, 3): print("  ", h["score"], h["title"], "p", h["page"], h.get("topics"))
        sys.exit(0)
    print(f"brain gateway on :{PORT}, chunks={len(IDX.docs)}", flush=True)
    H.timeout = 120   # a silent or slow client cannot hold a thread forever
    tls_port = int(os.environ.get("BRAIN_TLS_PORT", "0") or 0)
    if tls_port:
        # HTTPS for the app: the server is behind NAT on a non-standard public port, so a public
        # certificate cannot be issued; a self-signed one is used and the app pins its SHA-256.
        import ssl
        ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); ctx.minimum_version = ssl.TLSVersion.TLSv1_2
        ctx.load_cert_chain(os.environ["BRAIN_TLS_CERT"], os.environ["BRAIN_TLS_KEY"])
        tls = ThreadingHTTPServer(("0.0.0.0", tls_port), H)
        # handshake happens in the request thread, so a stalled handshake never blocks accept()
        tls.socket = ctx.wrap_socket(tls.socket, server_side=True, do_handshake_on_connect=False)
        tls.daemon_threads = True
        threading.Thread(target=tls.serve_forever, daemon=True).start()
        print(f"brain gateway https on :{tls_port}", flush=True)
    ThreadingHTTPServer((os.environ.get("BRAIN_HOST", "127.0.0.1"), PORT), H).serve_forever()
