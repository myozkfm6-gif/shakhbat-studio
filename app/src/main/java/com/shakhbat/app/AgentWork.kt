package com.shakhbat.app

import android.app.Activity
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager

/**
 * شخبط يكمل شغله إذا طلعت من التطبيق: أثناء ما يفكر/يكتب/يرسم تشتغل خدمة أمامية (إشعار «شخبط يشتغل…»)
 * حتى النظام ما يوقف العملية، ولما يخلص وأنت برا التطبيق يطلعلك إشعار بالرد. لما ترجع تلگى كلشي بالمحادثة.
 */
object AgentWork {
    private const val CH_WORK = "shakhbat_work"
    private const val CH_DONE = "shakhbat_replies"
    const val ID_WORK = 7401
    private const val ID_DONE = 7402
    @Volatile private var started = 0
    @Volatile private var jobs = 0
    private var wake: PowerManager.WakeLock? = null
    private var hooked = false
    @Volatile var lastStatus = "شخبط يفكر…"; private set

    /** التطبيق ظاهر للمستخدم؟ العدّاد يبدأ من أول ما ينادى init، فإذا انفتحت شاشة قبله نسأل النظام مباشرة
     *  (هذا كان يخلي الرسم ينتظر والتطبيق مفتوح). */
    val appVisible: Boolean get() = started > 0 || processForeground()

    private fun processForeground(): Boolean = runCatching {
        val st = android.app.ActivityManager.RunningAppProcessInfo()
        android.app.ActivityManager.getMyMemoryState(st)
        st.importance == android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND   // مو FOREGROUND_SERVICE: خدمتنا الأمامية ما تحسب ظهور
    }.getOrDefault(false)

    /** يتسجل مرة وحدة: يعدّ الشاشات الظاهرة حتى نعرف إذا المستخدم برا التطبيق. */
    fun init(c: Context) {
        val app = c.applicationContext as? Application ?: return
        synchronized(this) { if (hooked) return; hooked = true }
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(a: Activity) { started++; if (started == 1) nm(a).cancel(ID_DONE) }
            override fun onActivityStopped(a: Activity) { started = (started - 1).coerceAtLeast(0) }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    fun begin(c: Context, status: String = "شخبط يفكر…") {
        val app = c.applicationContext
        lastStatus = status
        synchronized(this) {
            jobs++
            if (jobs > 1) { update(app, status); return }
        }
        channels(app)
        runCatching {
            val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "shakhbat:agent").apply { setReferenceCounted(false); acquire(30 * 60_000L) }
        }
        runCatching {
            val i = Intent(app, ShakhbatWorkService::class.java)
            if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(i) else app.startService(i)
        }.onFailure { android.util.Log.w("MERSAM", "agent work service not started: ${it.message}") }
    }

    fun update(c: Context, status: String) {
        if (status == lastStatus) return
        lastStatus = status
        if (jobs > 0) runCatching { nm(c).notify(ID_WORK, workNote(c.applicationContext, status)) }
    }

    /** نهاية الشغل. [reply]: آخر رد لشخبط؛ ينعرض بإشعار إذا المستخدم برا التطبيق. */
    fun end(c: Context, reply: String?) {
        val app = c.applicationContext
        synchronized(this) {
            jobs = (jobs - 1).coerceAtLeast(0)
            if (jobs > 0) return
        }
        runCatching { wake?.let { if (it.isHeld) it.release() } }; wake = null
        runCatching { app.stopService(Intent(app, ShakhbatWorkService::class.java)) }
        runCatching { nm(app).cancel(ID_WORK) }
        if (!appVisible && !reply.isNullOrBlank()) runCatching {
            val n = builder(app, CH_DONE).setContentTitle("شخبط رد عليك").setContentText(reply.take(120))
                .setStyle(Notification.BigTextStyle().bigText(reply.take(600))).setAutoCancel(true).build()
            nm(app).notify(ID_DONE, n)
        }
        android.util.Log.i("MERSAM", "agent work end visible=$appVisible notified=${!appVisible && !reply.isNullOrBlank()}")
    }

    /**
     * أندرويد ما يسمح يفتح شاشة الرسم والتطبيق بالخلفية، فالرسمة تنتظر: إشعار «الرسمة جاهزة»، وأول ما ترجع
     * للتطبيق يكمل رسمها قدامك ضربة ضربة. التفكير والكتابة والفريق يكملون بالخلفية عادي.
     */
    fun readyToDraw(c: Context, title: String) {
        val app = c.applicationContext
        update(app, "الرسمة جاهزة — ترسم أول ما ترجع للتطبيق")
        runCatching {
            nm(app).notify(ID_DONE, builder(app, CH_DONE).setContentTitle("شخبط جهز رسمة «$title»")
                .setContentText("افتح التطبيق وأرسمها قدامك ضربة ضربة").setAutoCancel(true).build())
        }
    }

    internal fun workNote(c: Context, status: String): Notification =
        builder(c, CH_WORK).setContentTitle("شخبط يشتغل").setContentText(status).setOngoing(true).build()

    private fun builder(c: Context, ch: String): Notification.Builder {
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, ch) else @Suppress("DEPRECATION") Notification.Builder(c)
        val open = c.packageManager.getLaunchIntentForPackage(c.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (open != null) b.setContentIntent(PendingIntent.getActivity(c, 7400, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        return b.setSmallIcon(android.R.drawable.ic_menu_edit)
    }

    internal fun channels(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = nm(c)
        if (nm.getNotificationChannel(CH_WORK) == null)
            nm.createNotificationChannel(NotificationChannel(CH_WORK, "شخبط يشتغل", NotificationManager.IMPORTANCE_LOW))
        if (nm.getNotificationChannel(CH_DONE) == null)
            nm.createNotificationChannel(NotificationChannel(CH_DONE, "ردود شخبط", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun nm(c: Context) = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
}

/** خدمة أمامية بسيطة: وجودها يخلي النظام ما يوقف شخبط وهو يشتغل بالخلفية. */
class ShakhbatWorkService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AgentWork.channels(this)
        val n = AgentWork.workNote(this, AgentWork.lastStatus)
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(AgentWork.ID_WORK, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(AgentWork.ID_WORK, n)
        }.onFailure { android.util.Log.w("MERSAM", "agent work foreground refused: ${it.message}"); stopSelf() }
        return START_NOT_STICKY
    }
    override fun onTimeout(startId: Int) { stopSelf() }
}
