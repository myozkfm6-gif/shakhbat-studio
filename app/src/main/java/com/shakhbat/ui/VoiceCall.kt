package com.shakhbat.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.mersam.android.ui.LIcon
import com.mersam.android.ui.LocalPal
import com.shakhbat.app.ArtistSession
import java.util.Locale

/**
 * مكالمة صوتية ويا شخبط: يسمعك (التعرف على الكلام بالجهاز)، يرسل كلامك لنفس جلسة الفنان
 * (فأوامر الرسم تشتغل بالصوت)، ويقرأ الرد بصوت عربي (TextToSpeech بالجهاز). الصوت ما يتسجل ولا ينحفظ.
 */
private enum class CallState(val ar: String) { OFF("اضغط حتى تبدي المكالمة"), LISTENING("أسمعك…"), THINKING("شخبط يفكر…"), SPEAKING("شخبط يحچي…") }

/** ينظف الرد للنطق: يشيل الرموز والروابط وسطر المصادر، ويقصره. */
internal fun speakable(s: String): String = s.lineSequence().filterNot { it.startsWith("📚") || it.startsWith("—") }.joinToString(" ")
    .replace(Regex("https?://\\S+"), "").replace(Regex("[*_#`>|\\[\\]{}]"), " ")
    .replace(Regex("[\\p{So}\\p{Cn}]"), "").replace(Regex("\\s+"), " ").trim().take(450)

@Composable
fun VoiceCallScreen() {
    val ctx = LocalContext.current
    val p = LocalPal.current
    val session = remember { ArtistSession.get(ctx, "studio") }
    val chat by session.chat.collectAsState()
    val thinking by session.thinking.collectAsState()
    var state by remember { mutableStateOf(CallState.OFF) }
    var partial by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var waitingFrom by remember { mutableStateOf(-1) }
    val main = remember { Handler(Looper.getMainLooper()) }
    val available = remember { SpeechRecognizer.isRecognitionAvailable(ctx) }

    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember {
        TextToSpeech(ctx) { st -> ttsReady = st == TextToSpeech.SUCCESS }
    }
    val recognizer = remember { if (available) SpeechRecognizer.createSpeechRecognizer(ctx) else null }

    fun listen() {
        val r = recognizer ?: return
        partial = ""; state = CallState.LISTENING
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-IQ")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        runCatching { r.cancel(); r.startListening(i) }.onFailure { note = "ما گدرت أشغل الاستماع"; state = CallState.OFF }
    }

    fun hangUp() { runCatching { recognizer?.cancel() }; runCatching { tts.stop() }; state = CallState.OFF; partial = "" }

    DisposableEffect(Unit) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { note = "" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(b: Bundle?) { b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { partial = it } }
            override fun onResults(b: Bundle?) {
                val text = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                if (state != CallState.LISTENING) return
                if (text.isBlank()) { listen(); return }
                partial = text; waitingFrom = session.chat.value.size; state = CallState.THINKING
                session.send(text)
            }
            override fun onError(error: Int) {
                if (state != CallState.LISTENING) return
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> main.postDelayed({ if (state == CallState.LISTENING) listen() }, 300)
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> { note = "يحتاج صلاحية المايك"; state = CallState.OFF }
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> { note = "التعرف على الكلام يحتاج نت بهذا الجهاز"; state = CallState.OFF }
                    else -> { note = "صار خطأ بالاستماع ($error)، اضغط وجرب مرة ثانية"; state = CallState.OFF }
                }
            }
        })
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { main.post { if (state == CallState.SPEAKING) listen() } }
            @Deprecated("Deprecated in Java") override fun onError(utteranceId: String?) { main.post { if (state == CallState.SPEAKING) listen() } }
        })
        onDispose { runCatching { recognizer?.destroy() }; runCatching { tts.stop(); tts.shutdown() } }
    }

    // لما يخلص شخبط من التفكير: نقرأ رده بصوت ونرجع نسمع
    LaunchedEffect(thinking, chat.size, state) {
        if (state != CallState.THINKING || thinking || waitingFrom < 0) return@LaunchedEffect
        val reply = chat.drop(waitingFrom).lastOrNull { !it.fromUser } ?: return@LaunchedEffect
        waitingFrom = -1
        val say = speakable(reply.text)
        if (!ttsReady || say.isBlank()) { listen(); return@LaunchedEffect }
        tts.language = Locale("ar")
        tts.setSpeechRate(1.05f)
        state = CallState.SPEAKING
        tts.speak(say, TextToSpeech.QUEUE_FLUSH, null, "shakhbat-call")
    }

    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) listen() else note = "بدون صلاحية المايك ما أگدر أسمعك" }
    fun start() {
        if (!available) { note = "هذا الجهاز ما بي خدمة تعرف على الكلام (فعّل تطبيق Google أو لوحة مفاتيح صوتية)"; return }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen()
        else perm.launch(Manifest.permission.RECORD_AUDIO)
    }

    val pulse = rememberInfiniteTransition(label = "pulse")
    val s by pulse.animateFloat(1f, 1.12f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "s")
    val ring = when (state) { CallState.LISTENING -> p.accent; CallState.THINKING -> p.ai; CallState.SPEAKING -> p.ok; CallState.OFF -> p.line }

    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("مكالمة ويا شخبط", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("احچي طبيعي. تگدر تطلب رسم: «ارسم قطة نايمة» ويرسمها بالاستوديو.", color = p.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(28.dp))
        Box(Modifier.size(150.dp).scale(if (state == CallState.OFF) 1f else s).clip(CircleShape).background(ring.copy(alpha = 0.22f))
            .clickable { if (state == CallState.OFF) start() else hangUp() }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(104.dp).clip(CircleShape).background(ring), contentAlignment = Alignment.Center) {
                LIcon(if (state == CallState.OFF) "mic" else "x", p.onAccent, 44.dp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(state.ar, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (state != CallState.OFF) Text("اضغط الدائرة حتى تسد الخط", color = p.text2, fontSize = 12.sp)
        if (partial.isNotBlank()) Text("«$partial»", color = p.text2, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        if (note.isNotBlank()) Text(note, color = p.bad, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        if (!ttsReady) Text("الصوت العربي مو جاهز بعد؛ إذا ما اشتغل نزّل صوت عربي من إعدادات الجهاز (تحويل النص لكلام)", color = p.text2, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(16.dp))
        LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp), reverseLayout = true) {
            items(chat.takeLast(8).reversed()) { m ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromUser) Arrangement.Start else Arrangement.End) {
                    Text(m.text.take(300), color = if (m.fromUser) p.onAccent else p.text, fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (m.fromUser) p.accent else p.surface2).padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }
        Text("🔒 صوتك يتحول لنص بخدمة الجهاز وما ينحفظ؛ بس النص يروح للنموذج المختار.", color = p.text2, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
    }
}
