package com.myspace.games

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.view.Display
import android.view.WindowManager

data class Usage(val used: Long, val total: Long) {
    val percent get() = if (total > 0) (used * 100 / total).toInt() else 0
}

data class Battery(val level: Int, val temp: Double, val charging: Boolean)

/** قراءات الجهاز الحقيقية وأدوات مشتركة بين التطبيق واللوحة. */
object Tools {
    private fun memoryInfo(c: Context): ActivityManager.MemoryInfo {
        val info = ActivityManager.MemoryInfo()
        (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        return info
    }

    fun memory(c: Context) = memoryInfo(c).let { Usage(it.totalMem - it.availMem, it.totalMem) }

    fun storage(): Usage {
        val s = StatFs(Environment.getDataDirectory().path)
        return Usage(s.totalBytes - s.availableBytes, s.totalBytes)
    }

    fun battery(c: Context): Battery {
        val i = c.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = (i?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0) * 100 /
            (i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100)
        val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
        val plugged = i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        return Battery(level, temp, plugged != 0)
    }

    @Suppress("DEPRECATION")
    fun display(c: Context): Display =
        (c.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay

    fun rates(c: Context): List<Int> =
        display(c).supportedModes.map { Math.round(it.refreshRate) }.distinct().sorted()

    fun setRate(c: Context, rate: Int, done: (Boolean) -> Unit = {}) {
        Restore.setting(c, "peak_refresh_rate", "$rate") { _, _ ->
            Restore.setting(c, "min_refresh_rate", "$rate") { ok, _ -> done(ok) }
        }
    }

    /** يغلق العمليات المخزنة بالخلفية ويرجع الفرق الحقيقي بالذاكرة المتاحة. */
    fun clean(c: Context, done: (String) -> Unit) {
        val before = memoryInfo(c).availMem
        Shell.run("am kill-all") { ok, out ->
            if (!ok) return@run done("فشل التنظيف: $out")
            Handler(Looper.getMainLooper()).postDelayed({
                val freed = (memoryInfo(c).availMem - before) / 1_048_576
                done(if (freed > 0) "تحررت $freed MB" else "ما تحرر شي، الذاكرة مرتبة")
            }, 1200)
        }
    }

    /** تطبيقات ما ننهيها حتى ما يخرب الموبايل. */
    private fun protectedApps(c: Context, game: String): Set<String> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launchers = c.packageManager.queryIntentActivities(home, 0).map { it.activityInfo.packageName }
        fun secure(key: String) = android.provider.Settings.Secure.getString(c.contentResolver, key).orEmpty()
        val services = (secure("enabled_accessibility_services") + ":" + secure("default_input_method"))
            .split(':').map { it.substringBefore('/') }
        val kept = GameStore(c).prefs.getStringSet("keep", emptySet())!!
        return (launchers + services + kept + game + c.packageName + "moe.shizuku.privileged.api").toSet()
    }

    /** ينهي تطبيقات المستخدم كلها ما عدا اللعبة والمستثنيات. */
    fun focus(c: Context, game: String, done: (String) -> Unit) {
        val before = memoryInfo(c).availMem
        Shell.run("pm list packages -3") { ok, out ->
            val keep = protectedApps(c, game)
            val targets = out.lines()
                .map { it.removePrefix("package:").trim() }
                .filter { it.matches(Regex("[A-Za-z0-9_.]+")) && it !in keep }
            if (!ok || targets.isEmpty()) return@run done("ماكو تطبيقات تنغلق")
            Shell.run(targets.joinToString("; ") { "am force-stop $it" }) { _, _ ->
                Handler(Looper.getMainLooper()).postDelayed({
                    val freed = (memoryInfo(c).availMem - before) / 1_048_576
                    val extra = if (freed > 0) " وتحررت $freed MB" else ""
                    done("انغلق ${targets.size} تطبيق$extra")
                }, 1500)
            }
        }
    }

    fun gb(bytes: Long): String = String.format("%.1f GB", bytes / 1_073_741_824.0)

    fun duration(seconds: Long): String = when {
        seconds < 60 -> "$seconds ثانية"
        seconds < 3600 -> "${seconds / 60} دقيقة"
        else -> "${seconds / 3600} ساعة و${seconds % 3600 / 60} دقيقة"
    }
}
