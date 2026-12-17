package com.shakhbat.app

import android.content.Context
import com.mersam.android.ai.ProviderStore
import com.mersam.android.diag.ErrorCenter
import com.mersam.util.Json
import com.shakhbat.ai.Llm
import java.io.File

/**
 * وصلة بوت تيليجرام عن طريق سيرفرك (التوكن ما يطلع من السيرفر أبداً):
 *  - يسحب أوامر الرسم الي انكتبت بالبوت (/draw أو صورة ويا وصف) وشخبط يرسمها بالتطبيق.
 *  - أي رسمة أو فيديو يكمل يندز لقناة «بهاء» (بطلب المستخدم؛ يطفّى من الإعدادات).
 * كله يشتغل بس إذا مزود «عقل شخبط» (سيرفرك) مفعّل.
 */
object BotLink {
    private fun prefs(c: Context) = c.getSharedPreferences("shakhbat_bot", Context.MODE_PRIVATE)
    fun publishOn(c: Context) = prefs(c).getBoolean("publish", true)
    fun setPublish(c: Context, v: Boolean) = prefs(c).edit().putBoolean("publish", v).apply()

    @Volatile private var started = false

    /** يبدي السحب الدوري (كل 20 ثانية والتطبيق شغال). */
    fun start(c0: Context) {
        if (started) return; started = true
        val c = c0.applicationContext
        Thread {
            while (true) {
                runCatching { pollOnce(c) }.onFailure { android.util.Log.i("MERSAM", "bot poll: ${it.javaClass.simpleName}") }
                Thread.sleep(20_000)
            }
        }.apply { isDaemon = true; name = "shakhbat-bot" }.start()
    }

    fun pollOnce(c: Context): Int {
        val (base, key) = ProviderStore.get(c).brainGateway() ?: return 0
        val (code, _, body) = Llm.urlHttp.send("GET", "$base/commands", mapOf("Authorization" to "Bearer $key"), null, 20_000)
        if (code != 200) return 0
        val cmds = (Json.parse(body) as? Map<*, *>)?.get("commands") as? List<*> ?: return 0
        val done = ArrayList<String>()
        for (o in cmds) {
            val m = o as? Map<*, *> ?: continue
            val id = m["id"]?.toString() ?: continue
            done += id
            if (m["type"] == "team_draw") {
                // مهمة فريق الوكلاء من البوت (/team): التطبيق يجيب أوامر الرسم وينفذها بالمحرك
                val job = m["job"]?.toString().orEmpty(); val text = m["text"]?.toString().orEmpty()
                if (job.isNotBlank()) { ErrorCenter.trace("رسم فريق الوكلاء من تيليجرام"); ArtistSession.get(c, "studio").sendTeamJob(job, text) }
                continue
            }
            if (m["type"] != "draw") continue
            val text = m["text"]?.toString()?.trim().orEmpty()
            if (text.isBlank()) continue
            val s = ArtistSession.get(c, "studio")
            (m["image_b64"] as? String)?.let { b -> runCatching { s.attach(android.util.Base64.decode(b, android.util.Base64.DEFAULT)) } }
            android.util.Log.i("MERSAM", "bot command draw: ${text.take(60)}")
            ErrorCenter.trace("أمر رسم من تيليجرام")
            s.send("ارسم: $text")
        }
        if (done.isNotEmpty()) Llm.urlHttp.send("POST", "$base/commands/ack", mapOf("Content-Type" to "application/json", "Authorization" to "Bearer $key"), Json.write(mapOf("ids" to done)), 20_000)
        return done.size
    }

    /** ينشر صورة أو فيديو بالقناة (خيط خلفي). الملفات الأكبر من 45 م.ب ما تنرسل (حد تيليجرام للبوت 50). */
    fun publish(c0: Context, file: File, kind: String, caption: String) {
        val c = c0.applicationContext
        if (!publishOn(c) || !file.isFile || file.length() > 45L * 1024 * 1024) return
        val (base, key) = ProviderStore.get(c).brainGateway() ?: return
        Thread {
            runCatching {
                val b64 = android.util.Base64.encodeToString(file.readBytes(), android.util.Base64.NO_WRAP)
                val (code, _, body) = Llm.urlHttp.send("POST", "$base/publish", mapOf("Content-Type" to "application/json", "Authorization" to "Bearer $key"),
                    Json.write(mapOf("kind" to kind, "caption" to caption.take(900), "data_b64" to b64)), 180_000)
                android.util.Log.i("MERSAM", "publish $kind code=$code ${body.take(80)}")
            }.onFailure { ErrorCenter.report("تيليجرام", "النشر بالقناة", it, ErrorCenter.Severity.WARNING) }
        }.start()
    }
}
