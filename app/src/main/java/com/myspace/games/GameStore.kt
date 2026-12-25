package com.myspace.games

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable

data class AppInfo(val pkg: String, val name: String, val icon: Drawable)

/** إعدادات محفوظة لكل لعبة. */
data class GameConfig(
    val note: String = "",
    val mode: Int = 0,
    val crosshair: Boolean = false,
    val shape: Int = 0,
    val color: Int = 0,
    val size: Int = 24,
    val dnd: Boolean = false,
    val maxHz: Boolean = false,
    val clean: Boolean = false,
    val perf: Int = 0,
    val focus: Boolean = false
)

data class Stats(val seconds: Long, val sessions: Int, val lastPlayed: Long, val favorite: Boolean)

val MODE_NAMES = listOf("الأصلي", "16:10", "3:2", "4:3 (آيباد)", "5:4", "قياسي 1", "قياسي 2", "قياسي 3")
val MODE_RATIOS = listOf(0.0, 1.6, 1.5, 4.0 / 3, 1.25)

val PERF_NAMES = listOf("متوقف", "خفيف 85%", "متوسط 75%", "قوي 60%")
val PERF_PERCENTS = listOf(100, 85, 75, 60)

val ACCENT_NAMES = listOf("أحمر", "أزرق", "أخضر", "بنفسجي", "برتقالي")
val ACCENTS = intArrayOf(
    0xFFE0202A.toInt(), 0xFF2F7BFF.toInt(), 0xFF17A96B.toInt(),
    0xFF8B5CF6.toInt(), 0xFFF2771A.toInt()
)

class GameStore(private val context: Context) {
    val prefs = context.getSharedPreferences("games", Context.MODE_PRIVATE)

    fun accent(): Int = ACCENTS[prefs.getInt("accent", 0).coerceIn(0, ACCENTS.size - 1)]

    fun saved(): Set<String> = prefs.getStringSet("list", emptySet())!!.toSet()

    fun add(pkg: String) = prefs.edit().putStringSet("list", saved() + pkg).apply()

    fun remove(pkg: String) = prefs.edit().putStringSet("list", saved() - pkg).apply()

    fun config(pkg: String) = GameConfig(
        prefs.getString("note_$pkg", "")!!,
        prefs.getInt("mode_$pkg", 0),
        prefs.getBoolean("cross_$pkg", false),
        prefs.getInt("shape_$pkg", 0),
        prefs.getInt("color_$pkg", 0),
        prefs.getInt("size_$pkg", 24),
        prefs.getBoolean("dnd_$pkg", false),
        prefs.getBoolean("hz_$pkg", false),
        prefs.getBoolean("clean_$pkg", false),
        prefs.getInt("perf_$pkg", 0),
        prefs.getBoolean("focus_$pkg", false)
    )

    fun save(pkg: String, c: GameConfig) = prefs.edit()
        .putString("note_$pkg", c.note)
        .putInt("mode_$pkg", c.mode)
        .putBoolean("cross_$pkg", c.crosshair)
        .putInt("shape_$pkg", c.shape)
        .putInt("color_$pkg", c.color)
        .putInt("size_$pkg", c.size)
        .putBoolean("dnd_$pkg", c.dnd)
        .putBoolean("hz_$pkg", c.maxHz)
        .putBoolean("clean_$pkg", c.clean)
        .putInt("perf_$pkg", c.perf)
        .putBoolean("focus_$pkg", c.focus)
        .apply()

    fun stats(pkg: String) = Stats(
        prefs.getLong("time_$pkg", 0),
        prefs.getInt("count_$pkg", 0),
        prefs.getLong("last_$pkg", 0),
        prefs.getBoolean("fav_$pkg", false)
    )

    fun startSession(pkg: String) = prefs.edit()
        .putInt("count_$pkg", prefs.getInt("count_$pkg", 0) + 1)
        .putLong("last_$pkg", System.currentTimeMillis())
        .apply()

    fun addTime(pkg: String, seconds: Long) = prefs.edit()
        .putLong("time_$pkg", prefs.getLong("time_$pkg", 0) + seconds)
        .apply()

    fun toggleFavorite(pkg: String) = prefs.edit()
        .putBoolean("fav_$pkg", !prefs.getBoolean("fav_$pkg", false))
        .apply()

    fun cover(pkg: String): String? = prefs.getString("cover_$pkg", null)

    fun setCover(pkg: String, uri: String) = prefs.edit().putString("cover_$pkg", uri).apply()

    fun clearCover(pkg: String) = prefs.edit().remove("cover_$pkg").apply()

    /** ثلاث خانات يعدلها المستخدم: نسبة العرض القصير والطويل. */
    fun slot(i: Int) = prefs.getInt("slot${i}_s", 100) to prefs.getInt("slot${i}_l", 80 - i * 8)

    fun saveSlot(i: Int, short: Int, long: Int) =
        prefs.edit().putInt("slot${i}_s", short).putInt("slot${i}_l", long).apply()

    fun installedApps(): List<AppInfo> {
        val pm = context.packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(query, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .map {
                AppInfo(
                    it.activityInfo.packageName,
                    it.loadLabel(pm).toString(),
                    it.loadIcon(pm)
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    fun launch(pkg: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }
}
