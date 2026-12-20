#!/usr/bin/env python3
"""Shakhbat Telegram bot. Answers the owner's chat only; nothing secret is ever printed.

Commands
  /m              list every chat model (buttons); the pick stays the default
  .<text>         chat with the selected model (e.g. ".كيف الحال يا شخبط")
  /draw <idea>    the agent team draws it now; the server renders it and sends the picture (no app needed)
  /team <request> the 21-agent team on this server works on it (live progress); a drawing goes to the app
  /agents /jobs /cancel   the team, its last jobs, cancel the running one
  photo + caption queue a drawing from a reference photo (caption = what to draw)
  /status /today /clean /help
Finished drawings and videos are posted to the channel by the gateway (/publish)."""
import base64, json, os, re, sys, time, urllib.error, urllib.parse, urllib.request
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from tg import D, creds, send, sh, status_text, events_since, api, enqueue, new_pair_code, app_link

HELP = ("أوامر شخبط:\n"
        "/app ربط التطبيق تلقائياً (سيرفرك + بندق + المجاني)\n"
        "/m عرض كل النماذج واختيار الافتراضي\n"
        ".نص  محادثة ويا النموذج المختار (مثال: .كيف الحال يا شخبط)\n"
        "/draw فكرة  الفريق يرسمها هسه ويدزلك الصورة والرسم ضربة ضربة (بدون التطبيق)\n"
        "/team طلب  فريق الوكلاء (21 وكيل) يشتغل عليه وتشوف التقدم، والرسم يتنفذ بالتطبيق\n"
        "/team سويلي حلقة عن...  مصنع الحلقات: سيناريو ولقطات وكاميرا وتقدير إنتاج، وزر موافقة بالأخير\n"
        "صورة بوصف «كرتون»  تتحول لرسمة كرتونية بطبقات بنفس شكلها (تنفتح وتنعدل بالاستوديو)\n"
        "فيديو حركة  يطلع هيكل حركة (مفاصل) لكل إطار ويدزه كتحريك\n"
        "فيديو بوصف «كرتون» أو «خطوط» أو «سكتش»  يترسم مثله إطار بإطار بهذا الأسلوب\n"
        "صورة أو فيديو بوصف «بكسل 32»  يتحول رسم بكسل (والفيديو تحريك بكسل)\n"
        "/team ارسم بزونة بكسل 32  رسام البكسل يرسمها خلية خلية ويدز الصورة\n"
        "فيزياء طلب  غرفة الفيزياء: قماش، شعر، ماي، نار، رمل، مشي، عضلات... وتعدلها بالكلام (فيزياء خلي الهوا أقوى)\n"
        "/lab مختبر المتخصصين: شنو شغال وشنو متوقف وليش\n"
        "/agents الوكلاء وحالتهم  /jobs آخر المهام  /cancel ألغي مهمة الفريق\n"
        "صورة + وصف  يرسم من الصورة المرجعية\n"
        "/status حالة السيرفر  /today إحصائية اليوم  /clean تجربة تنظيف")

LOCAL_URL = "http://127.0.0.1:8090/v1/chat/completions"
SYSTEM = "أنت «شخبط»، فنان رقمي مرح. تحچي باللهجة العراقية باختصار ووضوح."


def key(name):
    p = f"{D}/{name}"
    return open(p).read().strip() if os.path.exists(p) else ""


def models():
    """Every model the bot can talk to: (id, label). Local first, then the cloud ones that have a key."""
    out = []
    try:
        req = urllib.request.Request("http://127.0.0.1:8090/v1/models", headers={"Authorization": "Bearer " + key("api.key")})
        for m in json.load(urllib.request.urlopen(req, timeout=10)).get("data", []):
            out.append(("local:" + m["id"], "🖥️ سيرفرك: " + m["id"].split("/")[-1][:30]))
        if out: open(f"{D}/bot_local_models.json", "w").write(json.dumps(out, ensure_ascii=False))
    except Exception:
        # السيرفر مشغول بالرد: نستخدم آخر قائمة نجحت بدل ما تتغير الأسماء ويضيع الاختيار
        try: out = [tuple(x) for x in json.load(open(f"{D}/bot_local_models.json", encoding="utf-8"))]
        except Exception: pass
    if not out: out.append(("local:default", "🖥️ سيرفرك"))
    if key("jarvis.key"):
        for m in ("gpt-6.1-sol", "gpt-6-astra"):
            out.append(("bunduq:" + m, "🌰 بندق: " + m))
    return out


def selected():
    s = key("bot_model.txt")
    ids = [m[0] for m in models()]
    return s if s in ids else ids[0]


def sse_lines(req, timeout=300):
    with urllib.request.urlopen(req, timeout=timeout) as r:
        for raw in r:
            line = raw.decode("utf-8", "replace").strip()
            if not line.startswith("data:") or line.endswith("[DONE]"): continue
            try: yield json.loads(line[5:].strip())
            except Exception: continue


def chat_local(model, text, on=None):
    """Streams from the gateway without book excerpts (short chat must be fast)."""
    body = {"model": model, "max_tokens": 220, "stream": True, "rag": False, "temperature": 0.6,
            "chat_template_kwargs": {"enable_thinking": False},
            "messages": [{"role": "system", "content": SYSTEM}, {"role": "user", "content": text}]}
    req = urllib.request.Request(LOCAL_URL, json.dumps(body).encode(), {"Content-Type": "application/json", "Authorization": "Bearer " + key("api.key")})
    out = []
    for e in sse_lines(req):
        d = (e.get("choices") or [{}])[0].get("delta", {}).get("content")
        if d:
            out.append(d)
            if on: on("".join(out))
    return "".join(out)


def chat_bunduq(model, text, on=None):
    """jarvisai.to speaks the Responses API in streaming mode only."""
    body = {"model": model, "stream": True, "max_output_tokens": 600, "instructions": SYSTEM, "input": [{"role": "user", "content": text}]}
    req = urllib.request.Request("https://jarvisai.to/v1/responses", json.dumps(body).encode(),
                                 {"Content-Type": "application/json", "Authorization": "Bearer " + key("jarvis.key"),
                                  "User-Agent": "ShakhbatStudio/1.0", "Accept": "text/event-stream"})
    out = []
    with urllib.request.urlopen(req, timeout=300) as r:
        for raw in r:
            line = raw.decode("utf-8", "replace").strip()
            if not line.startswith("data:"): continue
            try: e = json.loads(line[5:].strip())
            except Exception: continue
            if e.get("type") == "response.output_text.delta":
                out.append(e.get("delta", ""))
                if on: on("".join(out))
            elif e.get("type") == "error": raise RuntimeError(str(e.get("message") or e)[:200])
    return "".join(out)


def chat_pollinations(model, text):
    body = {"model": model, "messages": [{"role": "system", "content": SYSTEM}, {"role": "user", "content": text}]}
    req = urllib.request.Request("https://text.pollinations.ai/openai", json.dumps(body).encode(), {"Content-Type": "application/json"})
    return json.load(urllib.request.urlopen(req, timeout=120))["choices"][0]["message"]["content"]


def answer(text, chat):
    """Sends a placeholder at once, then edits it as the words arrive (what the user feels is the first word, not the whole reply)."""
    mid = selected(); kind, model = mid.split(":", 1)
    label = dict(models()).get(mid, mid)
    wait = "🧠 بندق يفكر… (بطيء، ممكن دقيقة)" if kind == "bunduq" else "✍️ …"
    msg = api("sendMessage", {"chat_id": chat, "text": wait}).get("result", {}).get("message_id")
    t0 = time.time(); last = [0.0]; first = [None]

    def on(partial):
        if first[0] is None: first[0] = time.time() - t0
        if msg and time.time() - last[0] > 1.2:
            last[0] = time.time(); api("editMessageText", {"chat_id": chat, "message_id": msg, "text": partial[:4000] + " ▌"})
    try:
        if kind == "local": r = chat_local(model, text, on)
        elif kind == "bunduq": r = chat_bunduq(model, text, on)
        else: r = chat_pollinations(model, text)
        f = f" • أول كلمة {first[0]:.1f} ث" if first[0] is not None else ""
        final = f"{r.strip()}\n\n— {label} • {time.time() - t0:.1f} ث{f}"
    except Exception as e:
        final = f"⚠️ النموذج ما رد ({type(e).__name__}). جرب /m وبدّل النموذج."
    if msg: api("editMessageText", {"chat_id": chat, "message_id": msg, "text": final[:4000]})
    else: send(final)
    return final


TEAM_URL = os.environ.get("AGENTS_URL", "http://127.0.0.1:8095")
TEAM_AR = {"planner": "المخطط", "art_director": "المخرج الفني", "drawing": "الرسام", "character_bible": "حارس الشخصيات", "animator": "المحرك",
           "storyboard": "الستوري بورد", "background": "الخلفيات", "dialogue": "الحوار", "critic": "الناقد", "researcher": "الباحث",
           "production": "الإنتاج", "code_engineer": "مهندس الكود", "qa": "ضمان الجودة",
           "comedy_director": "مخرج الكوميديا", "scene_breakdown": "مقطّع المشاهد", "camera_director": "مدير الكاميرا", "hands": "خبير الأيادي",
           "physics": "فيزياء الكرتون", "geometry": "عقل الأشكال", "turnaround": "مولّد الزوايا", "world_keeper": "حارس العالم", "continuity": "مدير الاستمرارية"}
_running = {}


def team_api(method, path, body=None, timeout=30):
    h = {"Authorization": "Bearer " + key("api.key"), "Content-Type": "application/json"}
    data = json.dumps(body, ensure_ascii=False).encode() if body is not None else None
    return json.load(urllib.request.urlopen(urllib.request.Request(TEAM_URL + path, data, h, method=method), timeout=timeout))


MEET_ICON = {"supervisor": "🧭", "planner": "📋", "art_director": "🎨", "drawing": "✏️", "critic": "🧐", "animator": "🎞",
             "storyboard": "🎬", "background": "🏞", "dialogue": "💬", "character_bible": "📖", "researcher": "🔎",
             "production": "📦", "code_engineer": "🛠", "qa": "✅", "comedy_director": "🤡", "scene_breakdown": "🗂", "camera_director": "🎥",
             "hands": "✋", "physics": "🏀", "geometry": "📐", "turnaround": "🔄", "world_keeper": "🗺", "continuity": "🧩"}


def team(text, chat):
    """فريق الوكلاء: يبدأ مهمة، ويعدل رسالة وحدة بالتقدم (الخطة، كل وكيل وزمنه)، وبالأخير الرد.
    إذا بيها رسم: تنضاف للتطبيق (يجيب الأوامر من السيرفر وينفذها بالمحرك ضربة ضربة، وتنزل بالقناة)."""
    try:
        jid = team_api("POST", "/v1/jobs", {"message": text, "source": "bot"})["job_id"]
    except Exception as e:
        send(f"⚠️ خادم الوكلاء ما رد ({type(e).__name__}). /status للحالة."); return
    _running[chat] = jid
    msg = api("sendMessage", {"chat_id": chat, "text": "🤝 الفريق بدأ… (/cancel للإلغاء)"}).get("result", {}).get("message_id")
    lines, last, t0 = {}, [0.0], time.time()

    def show(force=False):
        if msg and (force or time.time() - last[0] > 1.5):
            last[0] = time.time()
            api("editMessageText", {"chat_id": chat, "message_id": msg, "text": ("🤝 فريق الوكلاء — " + f"{time.time() - t0:.0f} ث\n" + "\n".join(lines.values()))[:4000]})
    final = None
    try:
        req = urllib.request.Request(f"{TEAM_URL}/v1/jobs/{jid}/events", headers={"Authorization": "Bearer " + key("api.key")})
        for e in sse_lines(req, timeout=900):
            t, a = e.get("type"), e.get("agent")
            if t == "plan": lines["_p"] = "📋 " + " ← ".join("+".join(TEAM_AR.get(x, x) for x in st) for st in e.get("stages", []))
            elif t == "plan_update": lines["_p"] = "📋 " + " ← ".join("+".join(TEAM_AR.get(x, x) for x in st) for st in e.get("stages", []))
            elif t == "agent_start": lines[a] = f"⏳ {TEAM_AR.get(a, a)}…"
            elif t == "agent_done": lines[a] = ("✓ " if e.get("ok") else "✗ ") + f"{TEAM_AR.get(a, a)} ({(e.get('ms') or 0) / 1000:.0f} ث)" + (": " + e["summary"][:80] if e.get("summary") else "")
            elif t == "agent_progress": lines["drawing"] = f"✏️ الرسام جهز {e.get('acts', 0)} ضربة…"
            elif t == "revise": lines["_r"] = "↺ الرسام يعيد: " + str(e.get("reason", ""))[:100]
            elif t == "character_saved": lines["_c"] = f"💾 انحفظ ملف «{e.get('name')}» (نسخة {e.get('version')})"
            elif t == "chat" and e.get("text"):
                # غرفة الاجتماعات: كل كلمة وكيل رسالة وحدها، مثل كروب حقيقي
                send(f"{MEET_ICON.get(a, '💬')} {e.get('name_ar') or TEAM_AR.get(a, a)}: {str(e['text'])[:500]}")
            elif t == "result": final = e; break
            show()
    except Exception as e:
        lines["_x"] = f"⚠️ انقطع البث ({type(e).__name__})"
    if final is None:
        try: final = team_api("GET", f"/v1/jobs/{jid}")
        except Exception: final = {"status": "?"}
    _running.pop(chat, None)
    show(True)
    r = final.get("result") or {}
    if not r:
        send(f"⚠️ المهمة ما كملت: {final.get('status')} {final.get('error') or ''}"); return
    body = r.get("reply") or "خلص بدون رد."
    if r.get("kind") == "pixel":
        send_pixel(chat, r, text)
    if r.get("kind") == "openbone":
        send_openbone(chat, r, text)
    if r.get("drawing"):
        team_render(jid, chat, text)
        enqueue({"type": "team_draw", "job": jid, "text": text})
        rep = r.get("drawing_report") or {}
        st = rep.get("stats") or {}
        body += f"\n\n🎨 {st.get('acts', 0)} أمر رسم على {len(st.get('parts', []))} طبقة ({', '.join(st.get('parts', [])[:10])}). الصورة فوك من محرك البوت (نفس الأوامر والطبقات). وانضاف للتطبيق هم: ينفذه بمحرك التطبيق من تفتحه."
    tail = f"\n\n— {r.get('kind')} • {final.get('status')} • {(r.get('ms') or 0) / 1000:.0f} ث"
    if (r.get("approval") or {}).get("needed"):
        kb = {"inline_keyboard": [[{"text": "✅ موافق، ابدي الإنتاج", "callback_data": "a|" + jid}], [{"text": "✋ لا، بس احفظ الفكرة", "callback_data": "n|" + jid}]]}
        api("sendMessage", {"chat_id": chat, "text": (body + tail)[:4000], "reply_markup": json.dumps(kb)})
    else:
        send((body + tail)[:4000])


def team_upload(path, data, ctype, timeout=180):
    """رفع ملف (صورة/فيديو) لأدوات الاستوديو بالسيرفر. يرجع (البايتات، نوع المحتوى)."""
    h = {"Authorization": "Bearer " + key("api.key"), "Content-Type": ctype}
    r = urllib.request.urlopen(urllib.request.Request(TEAM_URL + path, data, h, method="POST"), timeout=timeout)
    return r.read(), r.headers.get("Content-Type", "")


def tg_file(file_id, tok, limit=20 * 1024 * 1024):
    f = json.load(urllib.request.urlopen(f"https://api.telegram.org/bot{tok}/getFile?file_id={file_id}", timeout=30))["result"]
    if f.get("file_size", 0) > limit: raise ValueError("big")
    return urllib.request.urlopen(f"https://api.telegram.org/file/bot{tok}/{f['file_path']}", timeout=120).read()


def send_bytes(chat, data, suffix, kind, cap):
    import tempfile
    from tg import send_file
    with tempfile.NamedTemporaryFile(suffix=suffix, delete=False) as f:
        f.write(data); path = f.name
    try:
        return send_file(chat, path, kind, cap)
    finally:
        os.remove(path)


def photo_cartoon(file_id, tok, chat):
    """صورة ← كرتون بطبقات (السيرفر يحسبها، بدون نموذج): يدز الأصل محول ويا عدد الطبقات والألوان."""
    try:
        data = tg_file(file_id, tok)
        meta = json.loads(team_upload("/v1/media/photo-cartoon?colors=10", data, "image/jpeg")[0])
        png = team_upload("/v1/media/photo-cartoon?colors=10&format=png", data, "image/jpeg")[0]
    except urllib.error.HTTPError as e:
        send(f"⚠️ ما تحولت الصورة: {e.read()[:200].decode('utf-8', 'ignore')}"); return
    except Exception as e:
        send(f"⚠️ ما تحولت الصورة ({type(e).__name__})"); return
    st = meta.get("stats", {}); pal = " ".join(p["hex"] for p in meta.get("palette", [])[:8])
    send_bytes(chat, png, ".png", "photo", f"🖍 صورتك ككرتون: {len(meta.get('actions', []))} أمر رسم على طبقات: {', '.join(st.get('layers', []))}\n"
               f"الأبعاد نفس الأصل ({meta.get('source', {}).get('width')}×{meta.get('source', {}).get('height')})، الخط {meta.get('line', {}).get('color')} بحجم {meta.get('line', {}).get('size')}\nالألوان: {pal}")


def send_pixel(chat, r, cap):
    """نتيجة غرفة البكسل: الصورة، والـGIF إذا بيها إطارات (نفس الخلايا الي تنفتح بالاستوديو)."""
    import base64
    ins = r.get("inspect") or {}
    note = f"\n🔎 المفتش: {ins.get('score', 0):.0%}" if ins else ""
    if r.get("preview_png"):
        send_bytes(chat, base64.b64decode(r["preview_png"]), ".png", "photo", ("🟩 " + cap)[:900] + note)
    if r.get("preview_gif"):
        send_bytes(chat, base64.b64decode(r["preview_gif"]), ".gif", "animation", "🎞 تحريك البكسل")


def send_openbone(chat, r, cap):
    """نتيجة محرك العظام (OpenBone): الشخصية، صورة العظام، الحركة GIF، وملف المشروع .obone (ينفتح بغرفة العظام بالتطبيق)."""
    import base64
    ins = r.get("inspect") or {}
    note = f"\n🦴 {ins.get('bones', 0)} عظمة، {ins.get('slots', 0)} جزء، الحركة: {r.get('animation') or '—'}"
    if r.get("preview_png"):
        send_bytes(chat, base64.b64decode(r["preview_png"]), ".png", "photo", ("🦴 " + cap)[:800] + note)
    if r.get("rig_png"):
        send_bytes(chat, base64.b64decode(r["rig_png"]), ".png", "photo", "🦴 ربط العظام")
    if r.get("preview_gif"):
        send_bytes(chat, base64.b64decode(r["preview_gif"]), ".gif", "animation", "🎞 الحركة من محرك OpenBone")
    if r.get("obone"):
        send_bytes(chat, r["obone"].encode("utf-8"), ".obone", "document", "📦 ملف المشروع: افتحه بغرفة العظام أو المحرر بالتطبيق وعدّل عليه")


def pixel_media(file_id, tok, chat, kind, cap):
    """صورة أو فيديو ← بكسل (بالخوارزمية على السيرفر، بدون نموذج). الحجم من الوصف إذا انكتب رقم."""
    m = re.search(r"(\d{2,3})", cap or "")
    size = max(16, min(128, int(m.group(1)))) if m else (32 if kind == "photo" else 48)
    send("🟩 دا أحولها بكسل…")
    try:
        data = tg_file(file_id, tok)
        if kind == "photo":
            r = json.loads(team_upload(f"/v1/pixel/reference?size={size}", data, "image/jpeg")[0])
        else:
            r = json.loads(team_upload(f"/v1/pixel/video?size={size}&frames=10&fps=8&in_place=false", data, "video/mp4", timeout=300)[0])
    except urllib.error.HTTPError as e:
        send(f"⚠️ ما تحولت: {e.read()[:200].decode('utf-8', 'ignore')}"); return
    except Exception as e:
        send(f"⚠️ ما تحولت ({type(e).__name__})"); return
    send_pixel(chat, r, r.get("reply") or "بكسل")


VIDEO_MODES = (("سكتش", "sketch"), ("رصاص", "sketch"), ("خطوط", "lineart"), ("حبر", "lineart"), ("كرتون", "cartoon"))


def video_style(file_id, tok, chat, mode):
    """فيديو مرجعي ← تحريك إطار بإطار بأسلوب (كرتون/خطوط/سكتش) بمحرك الرسم، ويدز التحريك."""
    send("🎞 دا أحلل الفيديو وأرسمه إطار بإطار… (دقيقة أو دقيقتين)")
    try:
        data = tg_file(file_id, tok)
        r = json.loads(team_upload(f"/v1/media/video-cartoon?frames=8&mode={mode}", data, "video/mp4", timeout=400)[0])
        gif = team_upload("/v1/render", json.dumps({"actions": r["actions"], "kind": "anim"}).encode(), "application/json", timeout=300)[0]
    except urllib.error.HTTPError as e:
        send(f"⚠️ ما تحول الفيديو: {e.read()[:200].decode('utf-8', 'ignore')}"); return
    except Exception as e:
        send(f"⚠️ ما تحول الفيديو ({type(e).__name__})"); return
    send_bytes(chat, gif, ".gif", "animation", "🎞 " + (r.get("say") or "")[:900])


def video_pose(file_id, tok, chat):
    """فيديو حركة بشرية ← هيكل حركة 2D (MediaPipe على السيرفر) ← تحريك بمحرك البوت."""
    send("🦴 دا أطلع هيكل الحركة من الفيديو…")
    try:
        data = tg_file(file_id, tok)
        sk = json.loads(team_upload("/v1/media/pose?frames=24&fps=8", data, "video/mp4", timeout=300)[0])
        gif = team_upload("/v1/render", json.dumps({"actions": sk["actions"], "kind": "anim"}).encode(), "application/json")[0]
    except urllib.error.HTTPError as e:
        send(f"⚠️ ما طلع الهيكل: {e.read()[:200].decode('utf-8', 'ignore')}"); return
    except Exception as e:
        send(f"⚠️ ما طلع الهيكل ({type(e).__name__})"); return
    send_bytes(chat, gif, ".gif", "animation", f"🦴 هيكل الحركة: {len(sk.get('frames', []))} إطار من {sk.get('frames_checked')} انفحص، "
               f"عظام: {', '.join(sk.get('bones', []))}. ينفتح بالاستوديو كطبقات وتكدر تعدله.")


def physics(text, chat):
    """غرفة الفيزياء: الطلب بالعربي ← الوكيل يختار النظام ويعدل المشهد ← محاكاة على السيرفر ← فيديو MP4.
    الجلسة لكل محادثة، فـ«خلي الهوا أقوى» تعدل آخر مشهد، و«فيزياء رجوع» يتراجع خطوة."""
    import base64 as b64
    body = {"session": f"tg{chat}", "output": ["mp4"]}
    if text.strip() in ("رجوع", "تراجع", "undo"):
        body["undo"] = True
    else:
        body["text"] = text
    api("sendChatAction", {"chat_id": chat, "action": "upload_video"})
    try:
        r = team_api("POST", "/v1/physics/chat", body, timeout=320)
    except urllib.error.HTTPError as e:
        send(f"⚠️ الفيزياء ما اشتغلت: {e.read()[:200].decode('utf-8', 'ignore')}"); return
    except Exception as e:
        send(f"⚠️ الفيزياء ما اشتغلت ({type(e).__name__})"); return
    if not r.get("ok"):
        send("🏀 " + r.get("say", "ما فهمت")); return
    cap = (f"🏀 {r['say']}\n⏱ {r.get('seconds')} ث، {r.get('frames')} إطار، المحاكاة {r.get('ms', 0) / 1000:.1f} ث"
           f"{' (بالنموذج)' if r.get('by') == 'model' else ''}\nعدّل بـ «فيزياء خلي الهوا أقوى» أو «فيزياء رجوع»")
    if r.get("mp4_b64"):
        send_bytes(chat, b64.b64decode(r["mp4_b64"]), ".mp4", "video", cap[:1000])
    else:
        send(cap)


def specialists_text():
    try: r = team_api("GET", "/v1/specialists")
    except Exception as e: return f"⚠️ ({type(e).__name__})"
    icon = {"active": "🟢", "substitute": "🟡", "blocked": "🔴", "reference": "⚪"}
    rows = [f"{icon.get(s['status'], '•')} {s['name']} — {s['status']}" + (f": {s['why'][:110]}" if s.get("why") else "") for s in r["specialists"] if s["group"] != "studio"]
    tools = "، ".join(s["name"] for s in r["specialists"] if s["group"] == "studio" and s["status"] == "active")
    res = r.get("resources", {})
    return ("🧪 مختبر المتخصصين\n🟢 شغال  🟡 بديل خفيف شغال  🔴 متوقف (موارد/ترخيص)  ⚪ مرجع بس\n\n" + "\n".join(rows) +
            f"\n\n🛠 أدوات الاستوديو الشغالة: {tools}\n💾 رام متاحة: {res.get('mem_available_mb')} م.ب • حمل: {res.get('load')}")[:4000]


def team_render(jid, chat, text):
    """محرك رسم البوت: السيرفر ينفذ نفس أوامر الرسم ونفس الطبقات ويدز الصورة هنا، بدون ما تفتح التطبيق."""
    import tempfile
    from tg import send_file
    sent = False
    for kind, tg_kind, cap in (("png", "photo", "🎨 " + text[:200]), ("steps", "animation", "✏️ الرسم ضربة ضربة"), ("anim", "animation", "🎞 التحريك")):
        try:
            req = urllib.request.Request(f"{TEAM_URL}/v1/jobs/{jid}/render/{kind}", headers={"Authorization": "Bearer " + key("api.key")})
            data = urllib.request.urlopen(req, timeout=120).read()
        except urllib.error.HTTPError:
            continue          # ماكو إطارات/خطوات لهذا النوع
        except Exception as e:
            send(f"⚠️ محرك رسم البوت ما اشتغل ({type(e).__name__})"); return False
        with tempfile.NamedTemporaryFile(suffix=".png" if kind == "png" else ".gif", delete=False) as f:
            f.write(data); path = f.name
        try:
            sent = send_file(chat, path, tg_kind, cap) or sent
        finally:
            os.remove(path)
    return sent


def team_status():
    try:
        h = team_api("GET", "/health"); a = team_api("GET", "/v1/agents")["agents"]
    except Exception as e:
        return f"⚠️ خادم الوكلاء مو شغال ({type(e).__name__})"
    prov = " ← ".join(p["id"] + "/" + p["model"] + (" (متوقف مؤقتاً)" if p.get("benched_seconds") else "") for p in h.get("providers", []))
    return (f"🤝 فريق الوكلاء: {len(a)} وكيل بعقل واحد\nالعقل المشترك: {prov}\nمهام شغالة: {h.get('active_jobs')}\n\n" +
            "\n".join(f"• {x['name_ar']}: {x['role']}" for x in a))


def team_jobs():
    try: js = team_api("GET", "/v1/jobs")["jobs"][-6:]
    except Exception as e: return f"⚠️ ({type(e).__name__})"
    if not js: return "ماكو مهام بعد."
    return "\n".join(f"{j['job_id'][:8]} • {j['status']} • {j['ms'] / 1000:.0f} ث" + (f" • {j['current_agent']}" if j.get("current_agent") else "") for j in reversed(js))


def model_keyboard():
    cur = selected()
    return {"inline_keyboard": [[{"text": ("✅ " if mid == cur else "") + label, "callback_data": "m|" + mid[:60]}] for mid, label in models()]}


def photo_b64(file_id, tok):
    f = json.load(urllib.request.urlopen(f"https://api.telegram.org/bot{tok}/getFile?file_id={file_id}", timeout=30))["result"]
    if f.get("file_size", 0) > 8 * 1024 * 1024: raise ValueError("big")
    data = urllib.request.urlopen(f"https://api.telegram.org/file/bot{tok}/{f['file_path']}", timeout=60).read()
    return base64.b64encode(data).decode()


def main():
    tok, chat = creds(); off = 0
    while True:
        try:
            u = json.load(urllib.request.urlopen(f"https://api.telegram.org/bot{tok}/getUpdates?timeout=50&offset={off}", timeout=70))
        except Exception:
            time.sleep(10); continue
        for x in u.get("result", []):
            off = x["update_id"] + 1
            try: handle(x, tok, chat)
            except Exception as e: send(f"⚠️ خطأ بالبوت: {type(e).__name__}")


def handle(x, tok, chat):
    cb = x.get("callback_query")
    if cb:
        if str(cb.get("message", {}).get("chat", {}).get("id")) != chat: return
        data = cb.get("data", "")
        if data[:2] in ("a|", "n|"):   # موافقة/رفض حلقة من مصنع الحلقات
            jid = data[2:]
            api("answerCallbackQuery", {"callback_query_id": cb["id"], "text": "تمام"})
            api("editMessageReplyMarkup", {"chat_id": chat, "message_id": cb.get("message", {}).get("message_id"), "reply_markup": json.dumps({"inline_keyboard": []})})
            try:
                r = team_api("POST", f"/v1/jobs/{jid}/approve", {"start": data[0] == "a", "save_memory": True}, timeout=60)
                send(f"✅ انحفظ بذاكرة العالم {r.get('memory_saved', 0)} عنصر." + (f"\n🎬 بدأت {len(r.get('jobs', []))} لقطة بالطابور؛ كل لقطة تنرسم وتنضاف للتطبيق." if r.get("jobs") else ""))
                for j in r.get("jobs", []):
                    enqueue({"type": "team_draw", "job": j, "text": "لقطة من الحلقة"})
            except Exception as e:
                send(f"⚠️ ما انحفظت الموافقة ({type(e).__name__})")
            return
        mid = data[2:]; names = dict(models())
        # زر قديم أو اسم مقطوع: نطابق بالبداية، والنموذج المحلي ينقبل دائماً
        if mid not in names:
            mid = next((k for k in names if k.startswith(mid) or (mid.startswith("local:") and k.startswith("local:"))), mid)
        if mid in names:
            open(f"{D}/bot_model.txt", "w").write(mid)
            api("answerCallbackQuery", {"callback_query_id": cb["id"], "text": "✅ صار الافتراضي"})
            msg = cb.get("message", {})
            api("editMessageReplyMarkup", {"chat_id": chat, "message_id": msg.get("message_id"), "reply_markup": json.dumps(model_keyboard())})
            send("✅ النموذج الافتراضي هسه: " + names[mid])
        else:
            api("answerCallbackQuery", {"callback_query_id": cb["id"], "text": "هذا النموذج ما متوفر هسه، اكتب /m من جديد", "show_alert": "true"})
        return
    m = x.get("message") or {}
    if str(m.get("chat", {}).get("id")) != chat: return   # not the owner: ignore silently
    vid = m.get("video") or m.get("animation") or ((m.get("document") or {}) if str((m.get("document") or {}).get("mime_type", "")).startswith("video/") else None)
    cap0 = (m.get("caption") or "").strip()
    pix = bool(re.search(r"بكسل|بيكسل|pixel", cap0, re.I))
    if vid:
        import threading
        mode = next((v for k, v in VIDEO_MODES if k in cap0), None)
        if pix: threading.Thread(target=pixel_media, args=(vid["file_id"], tok, chat, "video", cap0), daemon=True).start()
        elif mode: threading.Thread(target=video_style, args=(vid["file_id"], tok, chat, mode), daemon=True).start()
        else: threading.Thread(target=video_pose, args=(vid["file_id"], tok, chat), daemon=True).start()
        return
    if m.get("photo") and pix:
        import threading
        threading.Thread(target=pixel_media, args=(m["photo"][-1]["file_id"], tok, chat, "photo", cap0), daemon=True).start(); return
    if m.get("photo") and (m.get("caption") or "").strip().lower().startswith(("كرتون", "/cartoon", "cartoon", "حول", "حوّل")):
        import threading
        threading.Thread(target=photo_cartoon, args=(m["photo"][-1]["file_id"], tok, chat), daemon=True).start(); return
    if m.get("photo"):
        cap = (m.get("caption") or "").strip() or "ارسم هذي الصورة بأسلوب كرتوني"
        try:
            enqueue({"type": "draw", "text": cap, "image_b64": photo_b64(m["photo"][-1]["file_id"], tok)})
            send("📥 استلمت الصورة. شخبط يرسمها بالتطبيق من يكون مفتوح، والنتيجة تنزل بالقناة.")
        except Exception:
            send("⚠️ ما گدرت أستلم الصورة (لازم أقل من 8 م.ب).")
        return
    raw = (m.get("text") or "").strip()
    t = raw.split("@")[0] if raw.startswith("/") and " " not in raw else raw
    if t.startswith("."):
        q = t[1:].strip()
        if q: api("sendChatAction", {"chat_id": chat, "action": "typing"}); answer(q, chat)
    elif t in ("/start", "/help"): send(HELP)
    elif t == "/m":
        api("sendMessage", {"chat_id": chat, "text": "اختار النموذج (يبقى الافتراضي):", "reply_markup": json.dumps(model_keyboard())})
    elif t.startswith("/draw"):
        idea = t[5:].strip()
        if not idea: send("اكتب الفكرة ويا الأمر، مثال: /draw قطة تقرأ كتاب")
        else:
            # الفريق يرسمه هسه، والسيرفر يدز الصورة هنا بدون التطبيق (ويضيفه للتطبيق هم)
            import threading
            q = idea if any(w in idea for w in ("ارسم", "رسم", "draw")) else "ارسم " + idea
            threading.Thread(target=team, args=(q, chat), daemon=True).start()
    elif t.startswith("/team"):
        q = t[5:].strip()
        if not q: send("اكتب الطلب ويا الأمر، مثال: /team ارسملي شخصية كرتونية جديدة اسمها نونو")
        else:
            import threading
            threading.Thread(target=team, args=(q, chat), daemon=True).start()
    elif t.startswith(("/physics", "فيزياء", "/فيزياء")):
        q = re.sub(r"^(/physics|/فيزياء|فيزياء)", "", t).strip()
        if not q:
            send("🏀 غرفة الفيزياء (14 نظام): اكتب مثلاً\nفيزياء ستارة بالهوا\nفيزياء ماي ينكب\nفيزياء جلي يطيح\nفيزياء شخصية تمشي\n"
                 "فيزياء نار مخيم ويا ثلج\nفيزياء عضلة الذراع\nوبعدها: فيزياء خلي الهوا أقوى / جاذبية القمر / خليه كرتوني / رجوع")
        else:
            import threading
            threading.Thread(target=physics, args=(q, chat), daemon=True).start()
    elif t == "/agents": send(team_status())
    elif t == "/lab": send(specialists_text())
    elif t == "/jobs": send(team_jobs())
    elif t == "/cancel":
        jid = _running.get(chat)
        if not jid: send("ماكو مهمة فريق شغالة.")
        else:
            try: team_api("DELETE", f"/v1/jobs/{jid}"); send("🛑 انلغت مهمة الفريق.")
            except Exception as e: send(f"⚠️ ما انلغت ({type(e).__name__})")
    elif t == "/app":
        link = app_link()
        if not link: send("⚠️ رابط السيرفر مو جاهز بعد.")
        else:
            code = new_pair_code()
            blob = base64.urlsafe_b64encode(json.dumps({"u": link, "c": code}).encode()).decode().rstrip("=")
            pair = "shakhbat-pair:" + blob
            api("sendMessage", {"chat_id": chat, "parse_mode": "HTML", "text":
                "🔗 <b>ربط التطبيق تلقائياً</b>\n\n1. المس الرمز الجاي حتى ينسخ.\n2. افتح شخبط ← «النماذج والاتصال» ← «اربط تلقائياً».\n\n"
                f"<code>{pair}</code>\n\n⏳ يشتغل 15 دقيقة ولمرة وحدة. يربط سيرفرك وبندق والمجاني."})
    elif t == "/status": send(status_text("📊 حالة سيرفر شخبط"))
    elif t == "/today":
        c = events_since(86400); send(f"🎨 رسومات: {c['drawing']}\n🎬 فيديوهات: {c['video']}\n⚠️ فشل: {c['task_failed']}")
    elif t == "/clean": send("🧹 تجربة تنظيف (ما ينحذف شي):\n" + sh(f"python3 {D}/ops/cleanup.py --dry-run | tail -n 15"))
    else: send("ما فهمت. للمحادثة حط نقطة قبل الكلام (.مرحبا)\n\n" + HELP)


if __name__ == "__main__":
    main()
