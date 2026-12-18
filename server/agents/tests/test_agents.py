"""اختبارات بنيوية بنموذج وهمي (Mock). تثبت التوجيه والتحقق والإلغاء وحفظ الشخصيات؛ ما تثبت الاتصال بنموذج حقيقي."""
import asyncio
import json
import time
import re
from pathlib import Path

import httpx
import pytest

from app import protocol, supervisor, tools
from app.agents import AGENTS
from app.graph import run_workflow
from app.model_client import ModelClient, Provider
from tests.conftest import LAYERED, OUT, SINGLE, fake_factory

REPO = Path(__file__).resolve().parents[3]
KT = REPO / "mersam-core/src/main/kotlin/com/shakhbat/agent"


def run(coro):
    return asyncio.run(coro)


def test_team_is_21_with_tools_and_permissions():
    assert set(AGENTS) == {"planner", "art_director", "drawing", "character_bible", "animator", "storyboard", "background",
                           "dialogue", "critic", "researcher", "production", "code_engineer", "qa",
                           "comedy_director", "scene_breakdown", "camera_director", "hands", "physics", "geometry", "turnaround", "world_keeper"}
    for a in AGENTS.values():
        assert a.outputs and a.role
        assert a.public()["permissions"]["run_commands"] is False
        assert a.public()["permissions"]["write_project_files"] is False
    assert [a.id for a in AGENTS.values() if a.may_write_characters] == ["character_bible"]
    for st in supervisor.TEAMS.values():
        assert all(a in AGENTS for s in st for a in s)


@pytest.mark.skipif(not KT.exists(), reason="ملفات التطبيق مو موجودة")
def test_protocol_matches_app():
    kt = (KT / "AgentProtocol.kt").read_text(encoding="utf-8")
    types = re.search(r'val TYPES = listOf\(([^)]*)\)', kt).group(1)
    assert re.findall(r'"([a-z_]+)"', types) == protocol.TYPES
    assert set(re.findall(r'"([a-z]+)"', re.search(r'val BRUSHES = setOf\(([^)]*)\)', kt).group(1))) == protocol.BRUSHES
    assert f"MAX_ACTS = {protocol.MAX_ACTS}" in kt and f"MAX_LINE_POINTS = {protocol.MAX_LINE_POINTS}" in kt


@pytest.mark.skipif(not KT.exists(), reason="ملفات التطبيق مو موجودة")
def test_drawing_prompt_matches_app():
    kt = (KT / "ArtistAgent.kt").read_text(encoding="utf-8")
    body = kt.split('append("""', 1)[1].split('\n""")', 1)[0]
    here = (Path(__file__).resolve().parents[1] / "app/prompts/drawing_studio.txt").read_text(encoding="utf-8").rstrip("\n")
    assert body.rstrip("\n") == here, "تعليمات الرسام على السيرفر لازم تطابق ArtistAgent.systemPrompt"


def test_protocol_validation():
    c = protocol.check(json.dumps(LAYERED))
    assert not c.rejected and c.stats()["parts"][:2] == ["body", "head"]
    bad = protocol.check({"actions": [{"t": "line", "pts": [[1, 2]]}, {"t": "brush", "tool": "laser"}, {"t": "fill", "pts": [[0, 0], [5, 5], [9, 0]], "color": "red"},
                                      {"t": "ellipse", "cx": 5000, "cy": 1, "rx": 1, "ry": 1}, {"t": "rm -rf"}, {"t": "part", "name": "ok"}]})
    assert len(bad.rejected) == 5 and len(bad.actions) == 1
    with pytest.raises(protocol.ProtocolError):
        protocol.check("ماكو json")


def test_layers_rule():
    single = protocol.check(SINGLE)
    assert any("طبقات قليلة" in p for p in protocol.structure_problems(single, "character"))
    assert not any("طبقات قليلة" in p for p in protocol.structure_problems(protocol.check(LAYERED), "character"))
    assert not any("طبقات قليلة" in p for p in protocol.structure_problems(single, None))   # حَرِّكها: جزء واحد مسموح


@pytest.mark.parametrize("msg,kind,dia", [
    ("ارسملي شخصية كرتونية كاملة وخليها قابلة للتحريك", "character", "العراقية"),
    ("ارسم تفاحة حمراء", "draw", "العربية الفصحى"),
    ("حرك القطة تنط 4 إطارات", "animation", "العربية الفصحى"),
    ("سويلي مشهد شارع بالليل", "scene", "العراقية"),
    ("اكتب حوار قصير بين بندق ولوز", "story", "العربية الفصحى"),
    ("التطبيق يطفي من افتح المعرض، هذا تقرير الأخطاء", "code", "العربية الفصحى"),
    ("شلون ارسم عيون كرتونية معبرة؟", "research", "العراقية"),
    ("رتب مراحل إنتاج حلقة دقيقتين", "production", "العربية الفصحى"),
])
def test_supervisor_classify(msg, kind, dia):
    assert supervisor.classify(msg) == kind
    assert supervisor.dialect(msg) == dia


def test_character_scenario_saves_bible_and_validates_drawing():
    fake = fake_factory()
    r = run(run_workflow({"message": "ارسملي شخصية كرتونية اسمها زرزور", "source": "test"}, ModelClient([], fake)))
    assert r["kind"] == "character" and r["status"] == "completed"
    assert r["selected_agents"][:1] == ["planner"] and {"character_bible", "art_director", "drawing", "critic"} <= set(r["selected_agents"])
    assert r["drawing_report"]["ok"] and r["drawing"]["actions"]
    assert r["character_saved"]["name"] == "زرزور"
    assert tools.CharacterStore().get("زرزور")["colors"]["shirt"] == "#3A7BD5"
    # الرسام استلم ملف الشخصية والأسلوب من الفريق
    drawing_input = [c for a, c in fake.calls if a == "drawing"][0]
    assert "#3A7BD5" in drawing_input and "كرتوني نظيف" in drawing_input


def test_stored_character_is_reused():
    tools.CharacterStore().put({"name": "قمقم", "colors": {"skin": "#112233"}, "must_keep": ["الأنف الطويل"]})
    fake = fake_factory()
    run(run_workflow({"message": "ارسم قمقم يركض", "task_type": "draw"}, ModelClient([], fake)))
    cb_in = [c for a, c in fake.calls if a == "art_director"][0]
    assert "#112233" in cb_in


def test_single_layer_drawing_is_sent_back_to_drawing_agent():
    fake = fake_factory([SINGLE, LAYERED])
    r = run(run_workflow({"message": "ارسم شخصية ولد صغير", "task_type": "character"}, ModelClient([], fake)))
    draws = [s for s in r["steps"] if s["agent"] == "drawing"]
    assert len(draws) == 2, "لازم الرسام يعيد مرة بسبب الطبقات"
    assert "طبقات قليلة" in [c for a, c in fake.calls if a == "drawing"][1]
    assert r["drawing_report"]["ok"] and len(r["drawing_report"]["stats"]["parts"]) >= 6


def test_critic_fix_triggers_one_revision():
    fake = fake_factory(override={"critic": {"verdict": "fix", "score": 4, "issues": [{"severity": "high", "what": "اليد ناقصة", "fix": "ارسم arm_l"}]}})
    r = run(run_workflow({"message": "ارسم شخصية زرزور", "task_type": "character"}, ModelClient([], fake)))
    assert [s["agent"] for s in r["steps"]].count("drawing") == 2
    assert "اليد ناقصة" in [c for a, c in fake.calls if a == "drawing"][1]


@pytest.mark.parametrize("kind,must", [
    ("animation", {"planner", "animator", "drawing", "qa"}),
    ("scene", {"planner", "storyboard", "background", "art_director", "drawing", "critic"}),
    ("story", {"planner", "storyboard", "dialogue", "critic"}),
    ("code", {"researcher", "code_engineer", "qa"}),
    ("research", {"researcher", "qa"}),
    ("production", {"planner", "production", "qa"}),
])
def test_teams_run(kind, must):
    r = run(run_workflow({"message": "طلب", "task_type": kind}, ModelClient([], fake_factory())))
    assert must <= set(r["selected_agents"]), r["selected_agents"]
    assert r["reply"]
    if "qa" in must:
        assert r["checks"] and all("name" in c for c in r["checks"])


def test_simple_draw_skips_critic_model_call():
    fake = fake_factory()
    r = run(run_workflow({"message": "ارسم تفاحة", "task_type": "draw"}, ModelClient([], fake)))
    assert "critic" not in [a for a, _ in fake.calls]
    assert [s for s in r["steps"] if s["agent"] == "critic"][0]["provider"] == "rules"


def test_researcher_cannot_cite_unknown_books(monkeypatch):
    async def hits(q, k=3):
        return [{"book": "كتاب الرسم", "page": 12, "text": "العيون..."}]
    monkeypatch.setattr(tools, "tool_kb_search", hits)
    fake = fake_factory(override={"researcher": {"answer": "x", "facts": [{"text": "x", "book": "كتاب مخترع", "page": 1}], "inferred": []}})
    r = run(run_workflow({"message": "شلون ارسم عيون", "task_type": "research"}, ModelClient([], fake)))
    chk = [c for c in r["checks"] if c["name"].startswith("الباحث")][0]
    assert chk["ok"] is False


# ---------- العقل المشترك: إعادة المحاولة والاحتياط والتخطي (نقل HTTP وهمي) ----------
def _client_with(handler, providers):
    c = ModelClient(providers)
    c._http = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    return c


def _ok(text):
    return httpx.Response(200, json={"choices": [{"message": {"content": text}}], "usage": {"prompt_tokens": 10, "completion_tokens": 5}})


def test_retry_then_success(monkeypatch):
    real = asyncio.sleep
    monkeypatch.setattr("app.model_client.asyncio.sleep", lambda s: real(0))
    n = {"i": 0}
    def h(req):
        n["i"] += 1
        return httpx.Response(503) if n["i"] == 1 else _ok("تمام")
    c = _client_with(h, [Provider("a", "http://a/v1", "m")])
    text, prov = run(c.complete("planner", "s", [{"role": "user", "content": "x"}]))
    assert text == "تمام" and n["i"] == 2 and c.usage["planner"].calls == 1 and c.usage["planner"].tokens_out == 5


def test_fallback_and_bench_on_permanent_error():
    def h(req):
        return httpx.Response(400, json={"error": "bad model"}) if req.url.host == "a" else _ok("من b")
    c = _client_with(h, [Provider("a", "http://a/v1", "m"), Provider("b", "http://b/v1", "m")])
    text, prov = run(c.complete("qa", "s", [{"role": "user", "content": "x"}]))
    assert (text, prov) == ("من b", "b") and c.benched.get("a", 0) > 0


def test_group_rotation_and_instant_failover(monkeypatch):
    slept = []
    real = asyncio.sleep
    monkeypatch.setattr("app.model_client.asyncio.sleep", lambda s: (slept.append(s), real(0))[1])
    seen = []
    def h(req):
        seen.append(req.url.host)
        return httpx.Response(429) if req.url.host == "k1" else _ok("تمام " + req.url.host)
    ps = [Provider("kilo", "http://k1/v1", "m1", group="kilo"), Provider("kilo2", "http://k2/v1", "m2", group="kilo"),
          Provider("slow", "http://s/v1", "m")]
    c = _client_with(h, ps)
    outs = [run(c.complete("qa", "s", [{"role": "user", "content": "x"}]))[1] for _ in range(3)]
    # النموذج المزحوم ينركن وما ننتظر: الطلبات تروح لنموذج Kilo الثاني، مو للمزود البطيء
    assert outs == ["kilo2"] * 3 and c.benched.get("kilo", 0) > 0 and not slept and seen.count("k1") == 1


def test_anonymous_quota_benches_whole_group():
    def h(req):
        if req.url.host.startswith("k"):
            return httpx.Response(429, json={"error": {"code": "PROMOTION_MODEL_LIMIT_REACHED"}})
        return _ok("من الاحتياط")
    ps = [Provider("kilo", "http://k1/v1", "m1", group="kilo"), Provider("kilo2", "http://k2/v1", "m2", group="kilo"),
          Provider("b", "http://b/v1", "m")]
    c = _client_with(h, ps)
    assert run(c.complete("qa", "s", [{"role": "user", "content": "x"}]))[1] == "b"
    assert c.benched["kilo"] > time.time() + 800 and c.benched["kilo2"] > time.time() + 800


def test_character_without_limbs_is_flagged():
    acts = [{"t": "part", "name": n} if i % 2 == 0 else {"t": "ellipse", "cx": 500, "cy": 300 + i * 20, "rx": 120, "ry": 140}
            for i, n in enumerate(["head", "", "hair", "", "body", "", "dress", "", "eyes", "", "mouth", ""])]
    c = protocol.check(json.dumps({"say": "", "actions": acts}))
    assert any("ناقصة" in x for x in protocol.structure_problems(c, "character"))
    acts += [{"t": "part", "name": n} for n in ("arm_r", "arm_l", "leg_r", "leg_l")]
    c = protocol.check(json.dumps({"say": "", "actions": acts}))
    assert not any("ناقصة" in x for x in protocol.structure_problems(c, "character"))


def test_responses_protocol_stream():
    sse = "".join("data: " + json.dumps(o) + "\n\n" for o in [{"type": "response.output_text.delta", "delta": "هلا"}, {"type": "response.output_text.delta", "delta": " بيك"},
                                                              {"type": "response.completed", "response": {"usage": {"input_tokens": 7, "output_tokens": 3}}}])
    def h(req):
        assert req.url.path.endswith("/responses") and json.loads(req.content)["stream"] is True
        return httpx.Response(200, text=sse, headers={"content-type": "text/event-stream"})
    c = _client_with(h, [Provider("bunduq", "http://j/v1", "m", "responses", "k")])
    assert run(c.complete("drawing", "s", [{"role": "user", "content": "x"}]))[0] == "هلا بيك"


def test_cancel_stops_model_call():
    async def slow(system, messages, agent, max_tokens):
        await asyncio.sleep(30); return "{}"
    async def go():
        t = asyncio.create_task(run_workflow({"message": "ارسم", "task_type": "draw"}, ModelClient([], slow)))
        await asyncio.sleep(0.2); t.cancel()
        with pytest.raises(asyncio.CancelledError):
            await t
    run(go())


def test_meeting_room_lines_flow_between_agents():
    over = {"planner": {**OUT["planner"], "chat": "يا مخرج، خلي الألوان دافية؛ ويا حارس الشخصيات ثبت الأسماء."},
            "art_director": {**OUT["art_director"], "chat": "تمام يا مخطط، راح أخليها دافية وخط أسود عريض."}}
    fake = fake_factory(override=over)
    events = []
    r = run(run_workflow({"message": "ارسملي شخصية كرتونية اسمها زرزور"}, ModelClient([], fake), events.append))
    who = [m["agent"] for m in r["meeting"]]
    assert who[0] == "supervisor" and "planner" in who and "art_director" in who and "drawing" in who
    assert any(e["type"] == "chat" and e["agent"] == "planner" for e in events)
    assert "chat" not in (r["outputs"].get("planner") or {})          # الدردشة مو جزء من مخرجات الوكيل
    # الرسام شاف كلام الفريق
    assert "خلي الألوان دافية" in [c for a, c in fake.calls if a == "drawing"][0]


def test_drawing_continues_over_turns_and_animation_needs_frames():
    """الرسام يقول next=continue: السيرفر يعطيه دور ثاني ويدمج الأفعال (مثل التطبيق). والتحريك بدون إطارات يتعلّم مشكلة."""
    import asyncio, json as _j
    from app import protocol
    from app.graph import run_workflow

    turn1 = {"say": "أبدي بالسما والشارع", "plan": "sky top, street bottom", "next": "continue", "actions": [
        {"t": "part", "name": "sky"}, {"t": "fill", "pts": [[0, 0], [1000, 0], [1000, 500], [0, 500]], "color": "#FF9A8B"},
        {"t": "line", "pts": [[0, 500], [1000, 500]]},
        {"t": "part", "name": "street"}, {"t": "fill", "pts": [[0, 800], [1000, 800], [1000, 1000], [0, 1000]], "color": "#8B7355"},
        {"t": "line", "pts": [[0, 800], [1000, 800]]}]}
    turn2 = {"say": "كملت البيوت والنخلة", "next": "wait", "actions": [
        {"t": "part", "name": "house"}, {"t": "fill", "pts": [[100, 500], [450, 500], [450, 800], [100, 800]], "color": "#D2B48C"},
        {"t": "line", "pts": [[100, 500], [450, 500], [450, 800]]},
        {"t": "part", "name": "palm_trunk"}, {"t": "line", "pts": [[750, 800], [760, 450]]},
        {"t": "part", "name": "palm_leaves"}, {"t": "ellipse", "cx": 760, "cy": 430, "rx": 90, "ry": 40},
        {"t": "part", "name": "sun"}, {"t": "fill_ellipse", "cx": 500, "cy": 420, "rx": 60, "ry": 60, "color": "#FFC145"}]}
    seen = []

    class Two:
        usage = {}; provider_usage = {}
        async def complete(self, agent, system, msgs, max_tokens, temperature, on_delta=None):
            if agent == "drawing":
                seen.append(msgs[-1]["content"])
                return _j.dumps(turn1 if len(seen) == 1 else turn2, ensure_ascii=False), "mock"
            if agent == "critic":
                return '{"verdict":"ok","score":8,"issues":[]}', "mock"
            return '{"goal":"x","steps":[],"agents":[],"palette":["#fff"],"style":"x","shots":[],"setting":"x","elements":[],"layers":[]}', "mock"
        def describe(self): return []

    r = asyncio.run(run_workflow({"message": "ارسم مشهد كامل: شارع بغدادي وقت الغروب ويا بيوت ونخلة", "source": "test"}, Two()))
    assert len(seen) == 2 and "الطبقات المرسومة: sky، street" in seen[1]
    parts = r["drawing_report"]["stats"]["parts"]
    assert parts == ["sky", "street", "house", "palm_trunk", "palm_leaves", "sun"], parts
    assert not r["drawing_report"]["problems"]

    anim = protocol.check({"say": "", "next": "wait", "actions": turn1["actions"]})
    assert any("إطارات" in p for p in protocol.structure_problems(anim, "animation"))
    ok = protocol.check({"say": "", "next": "wait", "actions": turn1["actions"] + [{"t": "frame_new"}, {"t": "part", "name": "sky"},
                                                                                   {"t": "line", "pts": [[0, 400], [1000, 400]]}]})
    probs = protocol.structure_problems(ok, "animation")
    assert not any("إطارات" in p or "مرتين" in p for p in probs), probs


def test_iraqi_words_reach_the_drawer():
    from app import dialect
    from app.agents import AGENTS, build_context
    g = dialect.gloss("ارسم بزونة نايمة على الكنبة، وجهال يلعبون")
    for w in ("بزونة = قطة", "كنبة = أريكة", "جهال = أطفال", "نايمة"):
        assert w in g, g
    st = {"payload": {"message": "ارسم بزونة نايمة"}, "outputs": {}}
    assert "بزونة = قطة" in build_context(AGENTS["drawing"], st)
    assert dialect.gloss("ارسم قطة") == ""
