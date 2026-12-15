package com.shakhbat.device

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.mersam.android.diag.ErrorCenter
import com.mersam.android.prod.ProductionManager
import kotlin.math.abs

/**
 * شخبط العائم: فقاعة برتقالية فوق كل التطبيقات (بإذن «الظهور فوق التطبيقات»). الضغط عليها يفتح لوحة
 * صغيرة للكتابة لشخبط وقراءة آخر رد، والسحب يحركها، وسحبها لأسفل الشاشة يغلقها.
 * المحادثة نفسها هي محادثة التطبيق (نفس الذاكرة والمهام)، فلا تتكرر أو تضيع.
 * خدمة أمامية بإشعار ظاهر، كما يشترط أندرويد لأي نافذة تبقى أثناء استعمال تطبيقات أخرى.
 */
class FloatingShakhbat : Service() {

    companion object {
        private const val CHANNEL = "shakhbat_floating"
        private const val NOTE_ID = 7302
        @Volatile var running = false; private set

        fun canShow(c: Context) = Settings.canDrawOverlays(c)

        /** يفتح إعداد النظام لمنح الإذن. */
        fun askPermission(c: Context) {
            c.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        fun start(c: Context): String? {
            if (!canShow(c)) return "يحتاج إذن «الظهور فوق التطبيقات» أولاً."
            return try {
                c.startForegroundService(Intent(c, FloatingShakhbat::class.java)); null
            } catch (e: Exception) {
                ErrorCenter.report("شخبط العائم", "تعذر تشغيل النافذة العائمة", e); "تعذر تشغيل النافذة العائمة: ${e.message}"
            }
        }

        fun stop(c: Context) { c.stopService(Intent(c, FloatingShakhbat::class.java)) }
    }

    private val mgr by lazy { ProductionManager.get(applicationContext) }
    private val busy: Boolean get() = mgr.live.value.running || mgr.thinking.value
    private lateinit var wm: WindowManager
    private var bubble: View? = null
    private var panel: View? = null
    private var reply: TextView? = null
    private var input: EditText? = null
    private val main = Handler(Looper.getMainLooper())
    private val bubbleParams by lazy { params(dp(64), dp(64), focusable = false).apply { gravity = Gravity.TOP or Gravity.START; x = dp(12); y = dp(180) } }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WindowManager::class.java)
        val n = notification()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(NOTE_ID, n)
        if (!canShow(this)) { stopSelf(); return }
        running = true
        showBubble()
        ErrorCenter.trace("فُتحت نافذة شخبط العائمة")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        main.removeCallbacksAndMessages(null)
        listOfNotNull(panel, bubble).forEach { runCatching { wm.removeView(it) } }
        panel = null; bubble = null
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun params(w: Int, h: Int, focusable: Boolean) = WindowManager.LayoutParams(
        w, h,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        (if (focusable) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    )

    /** وجه شخبط مرسوم بالكود: دائرة برتقالية، شاشة داكنة، عينان وابتسامة. */
    private inner class Face(c: Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        var blink = false
        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            p.style = Paint.Style.FILL
            p.color = 0x55000000; cv.drawCircle(w / 2, h / 2 + dp(2), w / 2 - dp(3), p)
            p.color = 0xFFF28B45.toInt(); cv.drawCircle(w / 2, h / 2, w / 2 - dp(4), p)
            p.color = 0xFF17161D.toInt(); cv.drawRoundRect(RectF(w * 0.22f, h * 0.3f, w * 0.78f, h * 0.7f), w * 0.14f, w * 0.14f, p)
            p.color = 0xFFF3ECE4.toInt()
            if (blink) { p.strokeWidth = dp(2).toFloat(); cv.drawLine(w * 0.34f, h * 0.46f, w * 0.44f, h * 0.46f, p); cv.drawLine(w * 0.56f, h * 0.46f, w * 0.66f, h * 0.46f, p) }
            else { cv.drawCircle(w * 0.39f, h * 0.46f, w * 0.055f, p); cv.drawCircle(w * 0.61f, h * 0.46f, w * 0.055f, p) }
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(2).toFloat(); p.strokeCap = Paint.Cap.ROUND
            cv.drawArc(RectF(w * 0.4f, h * 0.48f, w * 0.6f, h * 0.62f), 20f, 140f, false, p)
            if (busy) { p.color = 0xFF5CC8B0.toInt(); p.strokeWidth = dp(3).toFloat(); cv.drawArc(RectF(dp(3).toFloat(), dp(3).toFloat(), w - dp(3), h - dp(3)), (System.currentTimeMillis() / 4 % 360).toFloat(), 90f, false, p) }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        val face = Face(this)
        face.contentDescription = "شخبط"
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        face.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = bubbleParams.x; startY = bubbleParams.y; moved = false; v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(90).start() }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (abs(dx) + abs(dy) > dp(6)) moved = true
                    if (moved) { bubbleParams.x = startX + dx.toInt(); bubbleParams.y = startY + dy.toInt(); runCatching { wm.updateViewLayout(v, bubbleParams) } }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
                    // السحب لأسفل الشاشة يغلق الفقاعة
                    if (moved && e.rawY > resources.displayMetrics.heightPixels - dp(90)) { stopSelf(); return@setOnTouchListener true }
                    if (!moved) { v.animate().rotationBy(360f).setDuration(420).start(); togglePanel() }
                }
            }
            true
        }
        bubble = face
        wm.addView(face, bubbleParams)
        // رمشة بين حين وآخر، ودوران مؤشر الانشغال
        val tick = object : Runnable {
            var n = 0
            override fun run() {
                n++
                face.blink = n % 40 == 0
                face.invalidate()
                refreshReply()
                main.postDelayed(this, if (busy) 60 else 150)
            }
        }
        main.post(tick)
    }

    private fun togglePanel() {
        panel?.let { runCatching { wm.removeView(it) }; panel = null; reply = null; input = null; return }
        val bg = GradientDrawable().apply { setColor(0xF2211F29.toInt()); cornerRadius = dp(18).toFloat(); setStroke(dp(1), 0xFF393644.toInt()) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = bg; setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val title = TextView(this).apply { text = "شخبط"; setTextColor(0xFFF28B45.toInt()); textSize = 16f; setTypeface(typeface, android.graphics.Typeface.BOLD) }
        val r = TextView(this).apply { setTextColor(0xFFF3ECE4.toInt()); textSize = 14f; textDirection = View.TEXT_DIRECTION_ANY_RTL; setLineSpacing(0f, 1.15f) }
        val scroll = ScrollView(this).apply { addView(r) }
        val field = EditText(this).apply {
            hint = "اكتب لشخبط… (مثل: ارسم قطة بالحديقة)"; setHintTextColor(0xFFADA4B5.toInt()); setTextColor(0xFFF3ECE4.toInt())
            textDirection = View.TEXT_DIRECTION_ANY_RTL; maxLines = 3; imeOptions = EditorInfo.IME_ACTION_SEND
            background = GradientDrawable().apply { setColor(0xFF17161D.toInt()); cornerRadius = dp(12).toFloat() }
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        fun send() {
            val t = field.text.toString().trim()
            if (t.isEmpty()) return
            if (busy) { r.text = "شخبط مشغول بمهمة. انتظر حتى ينتهي أو أوقفها من التطبيق."; return }
            com.shakhbat.app.ArtistSession.get(this, "studio").send(t)
            field.setText("")
        }
        field.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEND) { send(); true } else false }
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
        fun btn(label: String, primary: Boolean, onClick: () -> Unit) = Button(this).apply {
            text = label; isAllCaps = false; textSize = 13f
            setTextColor(if (primary) 0xFF17161D.toInt() else 0xFFF3ECE4.toInt())
            background = GradientDrawable().apply { setColor(if (primary) 0xFFF28B45.toInt() else 0xFF17161D.toInt()); cornerRadius = dp(14).toFloat() }
            setPadding(dp(12), 0, dp(12), 0)
            setOnClickListener { onClick() }
        }
        buttons.addView(btn("إرسال", true) { send() })
        buttons.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        buttons.addView(btn("إيقاف مؤقت", false) { mgr.stop(); com.shakhbat.paint.LivePainter.pause() })
        buttons.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        buttons.addView(btn("فتح التطبيق", false) {
            packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) }
            togglePanel()
        })
        root.addView(title)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(170)).apply { topMargin = dp(6); bottomMargin = dp(8) })
        root.addView(field, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(buttons, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)).apply { topMargin = dp(8) })
        val w = (resources.displayMetrics.widthPixels * 0.88f).toInt()
        val lp = params(w, LinearLayout.LayoutParams.WRAP_CONTENT, focusable = true).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (bubbleParams.y + dp(70)).coerceAtMost(resources.displayMetrics.heightPixels - dp(380))
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        root.alpha = 0f; root.scaleX = 0.92f; root.scaleY = 0.92f
        wm.addView(root, lp)
        root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start()
        panel = root; reply = r; input = field
        lastShown = ""
        refreshReply()
    }

    private var lastShown = ""

    private fun refreshReply() {
        val r = reply ?: return
        val ses = com.shakhbat.app.ArtistSession.get(this, "studio")
        val last = ses.chat.value.lastOrNull { !it.fromUser }
        val paint = com.shakhbat.paint.LivePainter.progress.value
        val text = when {
            paint != null && !paint.finished -> "دأرسم بالاستوديو: ${paint.stage} (${paint.done}/${paint.total})"
            ses.thinking.value || mgr.thinking.value -> "أفكر…"
            last == null -> "هلا! آني شخبط. اكتبلي شنو أرسم، وأرسمه بالفرشاة داخل الاستوديو."
            else -> last.text + (if (mgr.live.value.running) "\n\n⏳ ${mgr.live.value.detail}" else "")
        }
        if (text != lastShown) { lastShown = text; r.text = text; (r.parent as? ScrollView)?.post { (r.parent as ScrollView).fullScroll(View.FOCUS_DOWN) } }
    }

    private fun notification(): Notification {
        val m = getSystemService(NotificationManager::class.java)
        if (m.getNotificationChannel(CHANNEL) == null) m.createNotificationChannel(NotificationChannel(CHANNEL, "شخبط العائم", NotificationManager.IMPORTANCE_MIN))
        val stop = PendingIntent.getService(this, 1, Intent(this, FloatingShakhbat::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("شخبط العائم يعمل")
            .setContentText("اضغط «إغلاق» أو اسحب الفقاعة لأسفل الشاشة لإخفائها")
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "إغلاق", stop).build())
            .build()
    }
}
