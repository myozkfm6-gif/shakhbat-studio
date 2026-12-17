package com.mersam

import com.shakhbat.agent.ArtistAgent
import com.shakhbat.agent.Brain
import com.shakhbat.agent.Sketchbook
import com.shakhbat.team.TeamClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** عميل فريق الوكلاء بنقل وهمي: شكل الطلبات، تتبع الأحداث، الإلغاء، وقبول أوامر رسم الفريق بمحرك التطبيق. */
class TeamClientTest {
    private val drawing = """{"say":"رسمته بطبقات","plan":"","next":"wait","canvas":"same","actions":[
        {"t":"part","name":"body","label":"الجسم"},{"t":"fill_ellipse","cx":500,"cy":560,"rx":120,"ry":160,"color":"#3A7BD5"},{"t":"ellipse","cx":500,"cy":560,"rx":120,"ry":160},
        {"t":"part","name":"head","label":"الرأس"},{"t":"fill_ellipse","cx":500,"cy":330,"rx":95,"ry":90,"color":"#F2C28B"},{"t":"ellipse","cx":500,"cy":330,"rx":95,"ry":90},
        {"t":"part","name":"arm_r","label":"اليد اليمنى"},{"t":"line","pts":[[390,500],[320,600],[300,680]]},
        {"t":"part","name":"arm_l","label":"اليد اليسرى"},{"t":"line","pts":[[610,500],[680,600],[700,680]]}]}"""

    private fun result(status: String = "completed") = """{"type":"result","job_id":"j1","status":"$status","result":{"kind":"character","reply":"تم","ms":1200,
        "steps":[{"agent":"planner","name_ar":"المخطط","ok":true,"ms":300,"provider":"bunduq"},{"agent":"drawing","name_ar":"الرسام","ok":true,"ms":900,"provider":"bunduq"}],
        "drawing":$drawing,"drawing_report":{"ok":true,"problems":[]},"character_saved":{"name":"زرزور","version":1}}}"""

    private class Fake(val events: List<String>) : TeamClient.Transport {
        val calls = mutableListOf<Triple<String, String, String?>>()
        var headers: Map<String, String> = emptyMap()
        override fun send(method: String, url: String, headers: Map<String, String>, body: String?, timeoutMs: Int): Pair<Int, String> {
            calls += Triple(method, url, body); this.headers = headers
            return when {
                method == "POST" && url.endsWith("/v1/jobs") -> 200 to """{"job_id":"j1","status":"queued"}"""
                method == "DELETE" -> 200 to """{"status":"cancelling"}"""
                else -> 404 to """{"detail":"x"}"""
            }
        }
        override fun sse(url: String, headers: Map<String, String>, timeoutMs: Int, onData: (String) -> Boolean) {
            calls += Triple("SSE", url, null)
            for (e in events) if (!onData(e)) return
        }
    }

    @Test fun runs_job_streams_events_and_parses_result() {
        val f = Fake(listOf("""{"type":"started"}""", """{"type":"agent_start","agent":"planner"}""", """{"type":"agent_done","agent":"planner","ok":true}""",
            """{"type":"agent_progress","agent":"drawing","acts":7}""", result()))
        val seen = mutableListOf<String>()
        val r = TeamClient("http://srv:3448/v1", "k", f).run(mapOf("message" to "ارسم")) { seen += it.type + ":" + (it.agent ?: "") }
        assertEquals("http://srv:3448/team/v1/jobs", f.calls[0].second)
        assertTrue(f.calls[0].third!!.contains("ارسم"))
        assertEquals("Bearer k", f.headers["Authorization"])
        assertEquals(listOf("started:", "agent_start:planner", "agent_done:planner", "agent_progress:drawing"), seen)
        assertEquals(listOf("planner", "drawing"), r.steps.map { it.agent })
        assertEquals("زرزور", r.characterSaved); assertTrue(r.drawingOk)
        assertNotNull(r.drawingJson)
    }

    @Test fun cancel_sends_delete() {
        val f = Fake(listOf("""{"type":"started"}""", """{"type":"agent_start","agent":"planner"}"""))
        var n = 0
        val e = runCatching { TeamClient("http://srv/v1", "k", f).run(mapOf("message" to "x"), cancelled = { ++n > 2 }) }.exceptionOrNull()
        assertTrue(e is TeamClient.TeamError)
        assertTrue(f.calls.any { it.first == "DELETE" && it.second.endsWith("/team/v1/jobs/j1") })
    }

    /** أوامر رسم الفريق تمر بنفس مسار التطبيق: AgentProtocol → Sketchbook.compile → Validator، وكل جزء طبقة. */
    @Test fun team_drawing_is_accepted_by_the_app_engine_compiler() {
        val samples = mutableListOf(drawing)
        // أوامر حقيقية من نموذج فعلي (اختبار السيرفر الحي) إذا موجودة بالمستودع
        File("../server/agents/tests/fixtures").listFiles { x -> x.name.startsWith("real_drawing") }?.sortedBy { it.name }?.forEach { samples += it.readText() }
        for (s in samples) {
            val book = Sketchbook()
            val res = ArtistAgent(Brain { _, _, _ -> s }).respond(book, emptyList(), "ارسم")
            assertTrue("المحرك رفض: ${res.problems.map { it.ar }}", res.problems.isEmpty())
            assertNotNull(res.doc)
            assertTrue("كل جزء لازم يصير طبقة", book.parts.size >= 2)
        }
        println("team drawings accepted: ${samples.size}")
    }
}
