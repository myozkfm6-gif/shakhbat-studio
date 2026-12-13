package com.mersam

import com.shakhbat.net.FreeImgGen
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

/** عميل FreeImgGen ضد خادم محلي يحاكي ردود الخدمة: إرسال، طابور، متابعة، تنزيل، وأخطاء الحدود. */
class FreeImgGenTest {
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val base get() = "http://127.0.0.1:${server.address.port}"
    private val visitors = ArrayList<String>()
    private val polls = AtomicInteger()
    private var generateReplies = ArrayDeque<Triple<Int, String, String?>>()
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 4, 5, 6, 0xFF.toByte(), 0xD9.toByte())

    init {
        server.createContext("/api/generate") { ex ->
            visitors += ex.requestHeaders.getFirst("X-Anon-Id") ?: "-"
            val body = String(ex.requestBody.readBytes())
            check(body.contains("aspectRatio"))
            val (code, json, retry) = generateReplies.removeFirstOrNull() ?: Triple(200, """{"taskId":"task42"}""", null)
            retry?.let { ex.responseHeaders.add("Retry-After", it) }
            val b = json.toByteArray(); ex.sendResponseHeaders(code, b.size.toLong()); ex.responseBody.use { it.write(b) }
        }
        server.createContext("/api/tasks/task42") { ex ->
            val n = polls.incrementAndGet()
            val b = (if (n < 3) """{"status":"pending"}""" else """{"status":"done","result":{"url":"/img/task42.jpg"}}""").toByteArray()
            ex.sendResponseHeaders(200, b.size.toLong()); ex.responseBody.use { it.write(b) }
        }
        server.createContext("/img/task42.jpg") { ex -> ex.sendResponseHeaders(200, jpeg.size.toLong()); ex.responseBody.use { it.write(jpeg) } }
        server.start()
    }

    @After fun stop() = server.stop(0)

    private val slept = ArrayList<Long>()
    private fun client() = FreeImgGen(FreeImgGen.Config(apiBase = base, site = base, visitorId = "a_fixed", pollS = 0.01f), sleep = { slept += it })

    @Test fun full_flow_submit_poll_download_save() {
        generateReplies.add(Triple(429, """{"error":"rate_limited"}""", null))
        val out = Files.createTempDirectory("fig").toFile()
        val status = ArrayList<String>()
        val r = client().generate("تفاحة حمراء", "16:9", out, onStatus = { status += it })
        assertEquals("task42", r.taskId); assertEquals("16:9", r.ratio)
        assertTrue(r.file.exists()); assertEquals(jpeg.size, r.bytes)
        assertTrue(r.file.readBytes().contentEquals(jpeg))
        assertTrue(r.link.endsWith("/img/task42.jpg"))
        assertEquals("نفس معرّف الزائر بكل محاولة (لا تحايل على الحدود)", listOf("a_fixed", "a_fixed"), visitors)
        assertTrue(polls.get() >= 3); assertTrue(status.isNotEmpty())
    }

    @Test fun daily_limit_stops_immediately_without_retry() {
        generateReplies.add(Triple(429, """{"error":"daily_limit"}""", null))
        try { client().generate("قطة", "1:1", Files.createTempDirectory("fig").toFile()); fail() } catch (e: FreeImgGen.ApiError) {
            assertEquals("daily_limit", e.code); assertTrue(e.ar().contains("الحد اليومي"))
        }
        assertEquals("طلب واحد فقط", 1, visitors.size)
    }

    @Test fun cooldown_waits_retry_after_then_succeeds_or_gives_up() {
        generateReplies.add(Triple(429, """{"error":"cooldown"}""", "7"))
        val r = client().generate("بيت", "4:3", Files.createTempDirectory("fig").toFile())
        assertEquals("task42", r.taskId)
        assertTrue("انتظر مدة Retry-After", slept.contains(8000L))
        generateReplies.add(Triple(429, """{"error":"cooldown"}""", "900"))
        try { client().generate("بيت", "4:3", Files.createTempDirectory("fig").toFile()); fail() } catch (e: FreeImgGen.ApiError) { assertEquals("ip_cooldown", e.code) }
    }

    @Test fun bad_inputs_and_blocked_content() {
        try { client().generate("   ", "1:1", Files.createTempDirectory("fig").toFile()); fail() } catch (e: FreeImgGen.ApiError) { assertEquals("empty_prompt", e.code) }
        generateReplies.add(Triple(400, """{"error":"content_blocked"}""", null))
        try { client().generate("x", "7:2", Files.createTempDirectory("fig").toFile()); fail() } catch (e: FreeImgGen.ApiError) { assertEquals("content_blocked", e.code) }
        assertEquals("1:1", FreeImgGen.SIZES.first())
        assertEquals("/a.jpg", FreeImgGen.resultUrl(mapOf("image" to mapOf("url" to "/a.jpg"))))
        assertEquals("http://x/b.png", FreeImgGen.resultUrl(mapOf("resultUrl" to "http://x/b.png")))
    }

    @Test fun cancel_stops_polling() {
        var n = 0
        try { client().generate("قمر", "1:1", Files.createTempDirectory("fig").toFile(), cancelled = { ++n > 2 }); fail() } catch (e: FreeImgGen.ApiError) { assertEquals("cancelled", e.code) }
    }
}
