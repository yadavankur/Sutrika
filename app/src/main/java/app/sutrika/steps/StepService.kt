package app.sutrika.steps

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.sutrika.MainActivity
import app.sutrika.R
import app.sutrika.grouped
import app.sutrika.awayOn
import app.sutrika.passOn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object StepPrefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("sutrika", Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = p(ctx).getBoolean("steps_on", false)
    fun setEnabled(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("steps_on", on).apply()
    fun lastCounter(ctx: Context) = p(ctx).getFloat("last_counter", -1f)
    fun lastBoot(ctx: Context) = p(ctx).getLong("last_boot", 0L)
    fun saveCounter(ctx: Context, c: Float, boot: Long) =
        p(ctx).edit().putFloat("last_counter", c).putLong("last_boot", boot).apply()
    fun notified(ctx: Context) = p(ctx).getString("walk_notified", "")
    fun setNotified(ctx: Context, d: String) = p(ctx).edit().putString("walk_notified", d).apply()
    fun reported(ctx: Context) = p(ctx).getString("report_day", "")
    fun setReported(ctx: Context, d: String) = p(ctx).edit().putString("report_day", d).apply()
}

fun nightLine(n: app.sutrika.Night?): String? = when {
    n == null -> null
    n.away == true -> "Travel pause"
    n.phoneDown == true -> "Phone down by ${n.phoneDownAt}"
    n.phoneDown == false -> "Phone on until ${n.phoneDownAt}, ${n.minutesOn ?: 0} min after bedtime"
    !n.gaps.isNullOrEmpty() -> "Couldn't check: tracking off ${n.gaps.joinToString(", ")}"
    else -> "Couldn't check last night"
}

fun morningLine(ctx: Context, today: LocalDate): String? {
    val j = app.sutrika.Store(java.io.File(ctx.filesDir, "sutrika.json")).load()
    val d = today.minusDays(1)
    val night = Nights.result(ctx, j.plan, d, j.awayOn(d), j.passOn(d)?.minutes ?: 0)
    val pass = j.passOn(d)
    val saved = app.sutrika.SavedLinks.list(ctx).size
    val parts = listOfNotNull(
        nightLine(night),
        pass?.let { "Late pass: ${it.reason}" },
        if (saved > 0) "$saved saved for today" else null,
    )
    return if (parts.isEmpty()) null else parts.joinToString(" · ")
}

fun hasStepPermission(ctx: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

fun startSteps(ctx: Context) {
    if (!StepPrefs.enabled(ctx) || !hasStepPermission(ctx)) return
    runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, StepService::class.java)) }
}

fun stopSteps(ctx: Context) {
    ctx.stopService(Intent(ctx, StepService::class.java))
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) startSteps(context)
    }
}

class StepService : Service(), SensorEventListener {

    private val handler = Handler(Looper.getMainLooper())
    private var day: LocalDate = LocalDate.now()
    private var minutes = IntArray(1440)
    private var dirty = false
    private var last = -1f
    private var boot = 0L

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_USER_PRESENT -> Nights.record(applicationContext, 'U')
                Intent.ACTION_SCREEN_OFF -> Nights.record(applicationContext, 'O')
            }
        }
    }

    private fun inUse(): Boolean {
        val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
        val km = getSystemService(KEYGUARD_SERVICE) as android.app.KeyguardManager
        return pm.isInteractive && !km.isKeyguardLocked
    }

    private val tick = object : Runnable {
        override fun run() {
            if (inUse()) Nights.record(applicationContext, 'T') else Nights.alive(applicationContext)
            flush()
            refresh()
            handler.postDelayed(this, 60_000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        channels()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
        val started = runCatching {
            ServiceCompat.startForeground(this, ONGOING_ID, ongoing("Counting steps"), type)
        }.isSuccess
        if (!started || !hasStepPermission(this)) { stopSelf(); return }
        val sm = getSystemService(SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER, true) ?: sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (sensor == null) { stopSelf(); return }
        day = LocalDate.now()
        minutes = StepStore.read(this, day)
        boot = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        val savedBoot = StepPrefs.lastBoot(this)
        last = when {
            savedBoot != 0L && kotlin.math.abs(savedBoot - boot) < 120_000 -> StepPrefs.lastCounter(this)
            savedBoot != 0L && SystemClock.elapsedRealtime() < 15 * 60_000 -> 0f
            else -> -1f
        }
        sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL, 60_000_000)
        val filter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(this, screen, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        Nights.serviceStarted(applicationContext)
        Nights.record(applicationContext, if (inUse()) 'T' else 'O')
        handler.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        runCatching { unregisterReceiver(screen) }
        (getSystemService(SENSOR_SERVICE) as SensorManager).unregisterListener(this)
        flush()
        super.onDestroy()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onSensorChanged(e: SensorEvent) {
        val c = e.values[0]
        val now = System.currentTimeMillis()
        var wall = now - (SystemClock.elapsedRealtimeNanos() - e.timestamp) / 1_000_000
        if (wall > now || now - wall > 86_400_000) wall = now
        val delta = when {
            last < 0f -> 0f
            c < last -> c
            else -> c - last
        }
        last = c
        if (delta <= 0f || delta > MAX_MINUTE) return
        val t = Instant.ofEpochMilli(wall).atZone(ZoneId.systemDefault())
        val d = t.toLocalDate()
        val m = t.hour * 60 + t.minute
        if (d != day) {
            if (d.isAfter(day)) {
                flush()
                day = d
                minutes = StepStore.read(this, day)
            } else {
                val a = StepStore.read(this, d)
                a[m] += delta.toInt()
                StepStore.write(this, d, a)
                return
            }
        }
        minutes[m] += delta.toInt()
        dirty = true
    }

    private fun flush() {
        if (dirty) {
            StepStore.write(this, day, minutes)
            dirty = false
        }
        if (last >= 0f) StepPrefs.saveCounter(this, last, boot)
    }

    private fun refresh() {
        val today = LocalDate.now()
        if (today != day) {
            flush()
            day = today
            minutes = StepStore.read(this, day)
        }
        val info = stepsInfo(this, today)
        val text = "${info.day.steps.grouped()} steps · " +
            if (info.walked) "walk counted (${info.weekDays}/$WEEK_GOAL this week)"
            else "best steady stretch ${info.day.bestSteadyMin}/${info.levelMin} min"
        nm().notify(ONGOING_ID, ongoing(text))
        Thread { app.sutrika.bridge.Bridge.sync(applicationContext) }.start()
        morning(today)
        if (info.walked && StepPrefs.notified(this) != today.toString()) {
            StepPrefs.setNotified(this, today.toString())
            val n = NotificationCompat.Builder(this, WALK_CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Walk counted")
                .setContentText("${info.day.bestSteadyMin} min steady · ${info.weekDays}/$WEEK_GOAL this week")
                .setContentIntent(open())
                .setAutoCancel(true)
                .build()
            nm().notify(WALK_ID, n)
        }
    }

    private fun nm() = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

    private fun morning(today: LocalDate) {
        val hour = java.time.LocalTime.now().hour
        if (hour < 7 || hour >= 12 || StepPrefs.reported(this) == today.toString()) return
        val line = runCatching { morningLine(this, today) }.getOrNull() ?: return
        StepPrefs.setReported(this, today.toString())
        val n = NotificationCompat.Builder(this, REPORT_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Morning report")
            .setContentText(line)
            .setStyle(NotificationCompat.BigTextStyle().bigText(line))
            .setContentIntent(open())
            .setAutoCancel(true)
            .build()
        nm().notify(REPORT_ID, n)
    }

    private fun open(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun ongoing(text: String): Notification =
        NotificationCompat.Builder(this, ONGOING_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Sutrika")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(open())
            .build()

    private fun channels() {
        if (Build.VERSION.SDK_INT < 26) return
        nm().createNotificationChannel(
            NotificationChannel(ONGOING_CHANNEL, "Step counter", NotificationManager.IMPORTANCE_MIN),
        )
        nm().createNotificationChannel(
            NotificationChannel(WALK_CHANNEL, "Walks", NotificationManager.IMPORTANCE_DEFAULT),
        )
        nm().createNotificationChannel(
            NotificationChannel(REPORT_CHANNEL, "Morning report", NotificationManager.IMPORTANCE_LOW),
        )
    }

    companion object {
        const val ONGOING_CHANNEL = "steps"
        const val WALK_CHANNEL = "walks"
        const val REPORT_CHANNEL = "report"
        const val REPORT_ID = 3
        const val ONGOING_ID = 1
        const val WALK_ID = 2
    }
}
