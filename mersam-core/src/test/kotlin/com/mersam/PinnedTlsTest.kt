package com.mersam

import com.shakhbat.ai.Llm
import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.security.KeyStore
import java.security.MessageDigest
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/**
 * سيرفر HTTPS حقيقي بشهادة خاصة (مثل سيرفر شخبط): الاتصال ينجح بس إذا البصمة تطابق،
 * ويرفض بصمة غلط، ويرفض بلا بصمة (لأن الشهادة مو من جهة عامة).
 */
class PinnedTlsTest {
    private lateinit var server: HttpsServer
    private lateinit var pin: String
    private var port = 0

    @Before fun start() {
        val dir = kotlin.io.path.createTempDirectory("pin").toFile(); val ks = File(dir, "ks.p12")
        val keytool = File(System.getProperty("java.home"), "bin/keytool").path
        val p = ProcessBuilder(keytool, "-genkeypair", "-alias", "s", "-keyalg", "EC", "-groupname", "secp256r1", "-dname", "CN=shakhbat",
            "-ext", "SAN=dns:shakhbat", "-validity", "30", "-storetype", "PKCS12", "-keystore", ks.path, "-storepass", "testpass", "-keypass", "testpass")
            .redirectErrorStream(true).start()
        assertEquals(p.inputStream.bufferedReader().readText(), 0, p.waitFor())
        val store = KeyStore.getInstance("PKCS12").apply { ks.inputStream().use { load(it, "testpass".toCharArray()) } }
        pin = MessageDigest.getInstance("SHA-256").digest(store.getCertificate("s").encoded).joinToString("") { "%02x".format(it) }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, "testpass".toCharArray()) }
        val ctx = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        server = HttpsServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.httpsConfigurator = HttpsConfigurator(ctx)
        server.createContext("/v1/models") { ex ->
            val ok = ex.requestHeaders.getFirst("Authorization") == "Bearer k1"
            val b = (if (ok) """{"data":[{"id":"shakhbat"}]}""" else """{"error":"unauthorized"}""").toByteArray()
            ex.sendResponseHeaders(if (ok) 200 else 401, b.size.toLong()); ex.responseBody.use { it.write(b) }
        }
        server.start(); port = server.address.port
    }

    @After fun stop() = server.stop(0)

    @Test fun rightPinConnects() {
        val models = Llm.models("openai", "https://127.0.0.1:$port/v1#sha256=$pin", "k1")
        assertEquals(listOf("shakhbat"), models.map { it.id })
    }

    @Test fun pinWithColonsAndUpperCaseWorks() {
        val fancy = pin.uppercase().chunked(2).joinToString(":")
        assertEquals(1, Llm.models("openai", "https://127.0.0.1:$port/v1/#sha256=$fancy", "k1").size)
    }

    @Test fun wrongPinIsRefused() {
        val wrong = pin.reversed()
        try { Llm.models("openai", "https://127.0.0.1:$port/v1#sha256=$wrong", "k1"); fail("should refuse") }
        catch (e: Llm.LlmError) { assertTrue(e.message, e.message!!.contains("البصمة")) }
    }

    @Test fun noPinIsRefused() {
        // منفذ جديد بلا بصمة مسجلة: الشهادة الخاصة ما تنقبل بالثقة العامة
        Llm.pins.clear()
        try { Llm.models("openai", "https://127.0.0.1:$port/v1", "k1"); fail("should refuse") }
        catch (e: Llm.LlmError) { assertTrue(e.message, e.message!!.contains("الاتصال الآمن")) }
    }

    @Test fun badPinTextIsExplained() {
        try { Llm.cleanBase("https://127.0.0.1:$port/v1#sha256=abc"); fail("should refuse") }
        catch (e: Llm.LlmError) { assertTrue(e.message!!.contains("ناقصة")) }
        assertEquals("https://x.y/v1", Llm.cleanBase(" https://x.y/v1/ "))
    }
}
