package com.myspace.games

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.concurrent.thread
import kotlin.math.abs

/** الدائرة العائمة وجلسة اللعب. */
class OverlayService : Service() {
    companion object {
        var running = false
    }

    lateinit var store: GameStore
    lateinit var wm: WindowManager
    val handler = Handler(Looper.getMainLooper())

    var pkg = ""
    var config = GameConfig()

    /** الأبعاد التي وافق عليها المستخدم لهاي الجلسة. */
    private var kept: Pair<Size, Int?>? = null
    private var suspended = false
    private var seenGame = false
    private var away = 0

    private var bubble: View? = null
    private var crosshair: View? = null
    private var hud: TextView? = null
    private var unsaved = 0L
    private var confirm: View? = null
    private var panel: Panel? = null
    private var startedAt = 0L
    private var lastBreak = 0L
    private var ticks = 0
    private var lastCpu: Pair<Long, Long>? = null

    var cpu: Int? = null
    var ping: Int? = null
    var fps: Int? = null
    private var counting = false

    /** يقيس فقط إذا الشريط أو اللوحة ظاهرين. */
    private fun readFps() {
        val wanted = !suspended && (hud != null || panel != null)
        if (!wanted) {
            fps = null
            return
        }
        if (!counting) {
            counting = true
            Shell.run("dumpsys SurfaceFlinger --timestats -enable -clear")
            return
        }
        Shell.run(
            "dumpsys SurfaceFlinger --timestats -dump | grep -E 'layerName|totalFrames|averageFPS'; " +
                "dumpsys SurfaceFlinger --timestats -clear"
        ) { ok, out -> fps = if (ok) Fps.parse(out, pkg)?.let { Math.round(it).toInt() } else null }
    }

    private fun stopFps() {
        fps = null
        if (!counting) return
        counting = false
        Shell.run("dumpsys SurfaceFlinger --timestats -disable -clear")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        store = GameStore(this)
        accentColor = store.accent()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        foreground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "restore" -> {
                kept = null
                Restore.all(this) { toast(if (it) "رجعت الشاشة" else "ما كدرت أرجعها، تأكد من Shizuku") }
            }
            "stop" -> finish()
            else -> {
                val game = intent?.getStringExtra("pkg")
                if (game == null) finish() else start(game)
            }
        }
        return START_NOT_STICKY
    }

    private fun start(game: String) {
        flushTime()
        accentColor = store.accent()
        pkg = game
        store.startSession(game)
        config = store.config(game)
        kept = null
        suspended = false
        seenGame = false
        away = 0
        startedAt = SystemClock.elapsedRealtime()
        lastBreak = startedAt
        showBubble()
        showCrosshair()
        showHud()
        if (config.dnd) setDnd(true)
        if (config.maxHz && Shell.ready()) Tools.rates(this).lastOrNull()?.let { Tools.setRate(this, it) }
        if (Shell.ready()) {
            if (config.focus) Tools.focus(this, pkg) { toast(it) }
            else if (config.clean) Tools.clean(this) { toast(it) }
        }
        if ((config.mode != 0 || config.perf != 0) && Shell.ready()) applyScreen(config.mode, config.perf)
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    // ---------- النوافذ ----------

    fun params(width: Int, height: Int, extraFlags: Int = 0) = WindowManager.LayoutParams(
        width,
        height,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or extraFlags,
        PixelFormat.TRANSLUCENT
    )

    fun remove(view: View?) {
        if (view != null && view.isAttachedToWindow) wm.removeViewImmediate(view)
    }

    fun showBubble() {
        remove(bubble)
        val size = dp(store.prefs.getInt("bubble_size", 48))
        val view = label("🎮", 20f)
        view.gravity = Gravity.CENTER
        view.background = rounded(accentColor, 100, 0x88FFFFFF.toInt())
        view.alpha = store.prefs.getInt("bubble_alpha", 80) / 100f
        val p = params(size, size)
        p.gravity = Gravity.TOP or Gravity.LEFT
        p.x = store.prefs.getInt("bubble_x", 0)
        p.y = store.prefs.getInt("bubble_y", dp(80))

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = p.x
                    startY = p.y
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) > dp(8) || abs(dy) > dp(8)) moved = true
                    if (moved) {
                        p.x = startX + dx.toInt()
                        p.y = startY + dy.toInt()
                        wm.updateViewLayout(v, p)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        store.prefs.edit().putInt("bubble_x", p.x).putInt("bubble_y", p.y).apply()
                    } else {
                        openPanel()
                    }
                }
            }
            true
        }
        wm.addView(view, p)
        bubble = view
    }

    /** شريط قراءات صغير ينسحب فوق اللعبة. */
    fun showHud() {
        remove(hud)
        hud = null
        if (suspended || !store.prefs.getBoolean("hud", false)) return
        val view = label(hudText(), 11f)
        view.background = rounded(0xAA000000.toInt(), 8, accentColor)
        view.setPadding(dp(8), dp(3), dp(8), dp(3))
        val p = params(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
        p.gravity = Gravity.TOP or Gravity.LEFT
        p.x = store.prefs.getInt("hud_x", dp(120))
        p.y = store.prefs.getInt("hud_y", dp(4))
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = p.x
                    startY = p.y
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = startX + (event.rawX - downX).toInt()
                    p.y = startY + (event.rawY - downY).toInt()
                    wm.updateViewLayout(v, p)
                }
                MotionEvent.ACTION_UP ->
                    store.prefs.edit().putInt("hud_x", p.x).putInt("hud_y", p.y).apply()
            }
            true
        }
        wm.addView(view, p)
        hud = view
    }

    private fun hudText(): String {
        val battery = Tools.battery(this)
        val pingText = ping?.let { "${it}ms" } ?: "--"
        return "FPS ${fps ?: "--"}  •  RAM ${Tools.memory(this).percent}%  •  ${battery.temp}°  •  " +
            "$pingText  •  ${Math.round(Tools.display(this).refreshRate)}Hz"
    }

    private fun flushTime() {
        if (pkg.isNotEmpty() && unsaved > 0) store.addTime(pkg, unsaved)
        unsaved = 0
    }

    private fun openPanel() {
        if (panel != null) return
        panel = Panel(this).also { it.show() }
    }

    fun closePanel() {
        panel?.hide()
        panel = null
    }

    fun showCrosshair() {
        remove(crosshair)
        crosshair = null
        if (!config.crosshair || suspended) return
        val view = Crosshair(this, config.shape, CROSS_COLORS[config.color])
        val p = params(dp(config.size), dp(config.size), WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        p.gravity = Gravity.CENTER
        // أندرويد 12+ يمنع اللمس خلال النوافذ المعتمة أكثر من 0.8
        p.alpha = 0.8f
        wm.addView(view, p)
        crosshair = view
    }

    fun update(new: GameConfig) {
        config = new
        store.save(pkg, new)
        showCrosshair()
    }

    // ---------- المنظور ----------

    /** المنظور ووضع السلاسة يتطبقون سوا. */
    fun applyScreen(mode: Int, perf: Int) {
        if (mode == 0 && perf == 0) {
            kept = null
            update(config.copy(mode = 0, perf = 0))
            Restore.screen(this) { if (!it) toast("ما كدرت أرجع الشاشة") }
            return
        }
        withPhysical { physical, dpi ->
            val shaped = when {
                mode == 0 -> physical
                mode < MODE_RATIOS.size -> Screen.preset(physical, MODE_RATIOS[mode])
                else -> store.slot(mode - MODE_RATIOS.size).let { Screen.custom(physical, it.first, it.second) }
            }
            val percent = PERF_PERCENTS[perf]
            val density = if (perf == 0) null else dpi * percent / 100
            tryScreen(Screen.scale(shaped, percent), density) {
                update(config.copy(mode = mode, perf = perf))
            }
        }
    }

    /** يوقف كل ميزة شغالة ويرجع الموبايل مثل ما كان. */
    fun allOff() {
        handler.removeCallbacks(revert)
        remove(confirm)
        confirm = null
        kept = null
        cooling = false
        store.prefs.edit().putBoolean("cooling", false).apply()
        setDnd(false)
        store.prefs.edit().putBoolean("hud", false).apply()
        showHud()
        update(config.copy(mode = 0, perf = 0, crosshair = false, dnd = false, maxHz = false, clean = false, focus = false))
        Restore.all(this) { toast(if (it) "توقفت كل الميزات" else "بعض الإعدادات ما رجعت، تأكد من Shizuku") }
    }

    fun withPhysical(block: (Size, Int) -> Unit) {
        Shell.run("wm size; wm density") { ok, out ->
            val size = Screen.parseSize(out, "Physical")
            val density = Screen.parseDensity(out, "Physical")
            if (ok && size != null && density != null) block(size, density)
            else toast("ما كدرت أقرأ أبعاد الشاشة: $out")
        }
    }

    fun tryScreen(size: Size, density: Int?, onKeep: () -> Unit = {}) {
        closePanel()
        handler.removeCallbacks(revert)
        remove(confirm)
        Restore.apply(this, size, density) { ok, out ->
            if (ok) askToKeep(size, density, onKeep) else toast("الجهاز رفض التغيير: $out")
        }
    }

    private val revert = Runnable {
        remove(confirm)
        confirm = null
        kept = null
        Restore.screen(this)
    }

    private fun askToKeep(size: Size, density: Int?, onKeep: () -> Unit) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.layoutDirection = View.LAYOUT_DIRECTION_RTL
        box.background = rounded(DARK, 16)
        box.setPadding(dp(20), dp(16), dp(20), dp(16))
        val text: TextView = label("تريد تبقيه؟ (10)", 16f)
        box.addView(text)
        box.addView(tile("نعم، ابقيه", active = true) {
            handler.removeCallbacks(revert)
            remove(confirm)
            confirm = null
            kept = size to density
            onKeep()
        })
        box.addView(tile("لا، رجّع") { revert.run() })
        val p = params(dp(220), WindowManager.LayoutParams.WRAP_CONTENT)
        p.gravity = Gravity.CENTER
        wm.addView(box, p)
        confirm = box

        fun countdown(left: Int) {
            if (confirm !== box) return
            if (left == 0) return revert.run()
            text.text = "تريد تبقيه؟ ($left)"
            handler.postDelayed({ countdown(left - 1) }, 1000)
        }
        countdown(10)
    }

    // ---------- أدوات ----------

    fun setDnd(on: Boolean): Boolean {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!manager.isNotificationPolicyAccessGranted) return false
        manager.setInterruptionFilter(
            if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY
            else NotificationManager.INTERRUPTION_FILTER_ALL
        )
        return true
    }

    /** يقلل مصدر الحرارة: نسبة تحديث 60 وسطوع أقل، ويرجعها من يبرد الجهاز. */
    private var cooling = false

    private fun coolCheck() {
        if (!Shell.ready()) return
        val on = !suspended && store.prefs.getBoolean("cooling", false)
        val temp = Tools.battery(this).temp
        if (on && !cooling && temp >= 40) {
            cooling = true
            val brightness = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            Tools.setRate(this, 60)
            Restore.setting(this, "screen_brightness_mode", "0") { _, _ ->
                Restore.setting(this, "screen_brightness", "${brightness * 6 / 10}")
            }
            toast("الحرارة $temp°: اشتغل التبريد الذكي")
        } else if (cooling && (!on || temp <= 37)) {
            coolOff()
        }
    }

    fun coolOff() {
        if (!cooling) return
        cooling = false
        Restore.undo(this, "screen_brightness") { Restore.undo(this, "screen_brightness_mode") }
        Restore.undo(this, "peak_refresh_rate") {
            Restore.undo(this, "min_refresh_rate") {
                if (config.maxHz) Tools.rates(this).lastOrNull()?.let { Tools.setRate(this, it) }
            }
        }
    }

    /** تعزيز بضغطة: دقة 75% وتنظيف الخلفية. */
    fun boost() {
        val on = config.perf == 0
        if (on) Tools.clean(this) { toast(it) }
        applyScreen(config.mode, if (on) 2 else 0)
    }

    // ---------- القراءات ----------

    fun playMinutes() = ((SystemClock.elapsedRealtime() - startedAt) / 60000).toInt()

    private fun readCpu() {
        Shell.run("head -n 1 /proc/stat") { ok, out ->
            val v = out.split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
            if (!ok || v.size < 5) {
                cpu = null
                return@run
            }
            val total = v.take(8).sum()
            val idle = v[3] + v[4]
            lastCpu?.let { (oldTotal, oldIdle) ->
                val dt = total - oldTotal
                if (dt > 0) cpu = (100 * (dt - (idle - oldIdle)) / dt).toInt().coerceIn(0, 100)
            }
            lastCpu = total to idle
        }
    }

    private fun readPing() = thread {
        val start = SystemClock.elapsedRealtime()
        ping = try {
            Socket().use { it.connect(InetSocketAddress("1.1.1.1", 443), 1500) }
            (SystemClock.elapsedRealtime() - start).toInt()
        } catch (e: Exception) {
            null
        }
    }

    /** يرجع الشاشة إذا طلعت من اللعبة، ويطبقها من ترجع. */
    private fun watchGame() {
        Shell.run("dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -n 1") { ok, out ->
            if (!ok || out.isBlank() || confirm != null) return@run
            if (out.contains("$pkg/")) {
                seenGame = true
                away = 0
                if (suspended) {
                    suspended = false
                    bubble?.visibility = View.VISIBLE
                    showCrosshair()
                    showHud()
                    if (config.dnd) setDnd(true)
                    kept?.let { (size, density) -> Restore.apply(this, size, density) { _, _ -> } }
                }
            } else if (seenGame && !suspended && ++away >= 2) {
                suspended = true
                closePanel()
                bubble?.visibility = View.GONE
                showCrosshair()
                showHud()
                flushTime()
                coolOff()
                Restore.screen(this)
                if (config.dnd) setDnd(false)
            }
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            if (Shell.ready()) {
                readCpu()
                if (ticks % 3 == 0) watchGame()
                if (ticks % 2 == 0) readFps()
            } else {
                cpu = null
            }
            if (ticks % 5 == 0) readPing()
            val minutes = store.prefs.getInt("break_minutes", 45)
            if (minutes > 0 && SystemClock.elapsedRealtime() - lastBreak >= minutes * 60000L) {
                lastBreak = SystemClock.elapsedRealtime()
                toast("صارلك $minutes دقيقة تلعب، خذ استراحة")
            }
            if (!suspended) unsaved++
            if (unsaved >= 10) flushTime()
            hud?.text = hudText()
            if (ticks % 10 == 0) coolCheck()
            panel?.refresh()
            ticks++
            handler.postDelayed(this, 1000)
        }
    }

    fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun foreground() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel("session", "جلسة اللعب", NotificationManager.IMPORTANCE_LOW)
        )
        fun action(name: String, title: String) = Notification.Action.Builder(
            null,
            title,
            PendingIntent.getService(
                this,
                name.hashCode(),
                Intent(this, OverlayService::class.java).setAction(name),
                PendingIntent.FLAG_IMMUTABLE
            )
        ).build()
        val notification = Notification.Builder(this, "session")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("مساحة ألعابي تشتغل")
            .addAction(action("restore", "استرجاع الشاشة"))
            .addAction(action("stop", "إيقاف"))
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notification)
        }
    }

    fun finish() {
        stopFps()
        handler.removeCallbacks(tick)
        handler.removeCallbacks(revert)
        flushTime()
        if (config.dnd) setDnd(false)
        closePanel()
        remove(confirm)
        confirm = null
        remove(bubble)
        remove(crosshair)
        remove(hud)
        hud = null
        Restore.all(this) { ok ->
            if (!ok) toast("الشاشة بعدها متغيرة: شغّل Shizuku واضغط استرجاع")
            stopSelf()
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) = finish()

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        closePanel()
        remove(confirm)
        remove(bubble)
        remove(crosshair)
        remove(hud)
        super.onDestroy()
    }
}
