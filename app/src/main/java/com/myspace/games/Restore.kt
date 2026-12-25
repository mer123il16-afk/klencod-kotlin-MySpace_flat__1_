package com.myspace.games

import android.content.Context

/** يحفظ القيم الأصلية قبل أي تغيير ويرجعها. */
object Restore {
    private fun prefs(c: Context) = c.getSharedPreferences("restore", Context.MODE_PRIVATE)

    fun screenChanged(c: Context) = prefs(c).contains("size")

    private fun anything(c: Context) = prefs(c).all.isNotEmpty()

    fun apply(c: Context, size: Size, density: Int?, done: (Boolean, String) -> Unit) {
        Shell.run("wm size; wm density") { ok, out ->
            if (!ok) return@run done(false, out)
            if (!screenChanged(c)) {
                prefs(c).edit()
                    .putString("size", Screen.parseSize(out, "Override")?.toString() ?: "reset")
                    .putString("density", Screen.parseDensity(out, "Override")?.toString() ?: "reset")
                    .apply()
            }
            // بدون كثافة محددة نرجع للكثافة الأصلية حتى ما تبقى كثافة تجربة سابقة
            val original = prefs(c).getString("density", "reset")
            val densityCommand = "; wm density ${density ?: original}"
            Shell.run("wm size $size$densityCommand", done)
        }
    }

    fun screen(c: Context, done: (Boolean) -> Unit = {}) {
        val p = prefs(c)
        val size = p.getString("size", null) ?: return done(true)
        val density = p.getString("density", "reset")
        Shell.run("wm size $size && wm density $density") { ok, _ ->
            if (ok) p.edit().remove("size").remove("density").apply()
            done(ok)
        }
    }

    /** يغير إعداد نظام ويتذكر قيمته الأولى. */
    fun setting(c: Context, key: String, value: String, done: (Boolean, String) -> Unit = { _, _ -> }) {
        Shell.run("settings get system $key") { ok, old ->
            if (!ok) return@run done(false, old)
            val p = prefs(c)
            if (!p.contains("s_$key")) p.edit().putString("s_$key", old).apply()
            Shell.run("settings put system $key $value", done)
        }
    }

    fun changed(c: Context, key: String) = prefs(c).contains("s_$key")

    /** يرجع إعداد نظام واحد لقيمته الأولى. */
    fun undo(c: Context, key: String, done: (Boolean) -> Unit = {}) {
        val old = prefs(c).getString("s_$key", null) ?: return done(true)
        val command = if (old == "null") "settings delete system $key" else "settings put system $key $old"
        Shell.run(command) { ok, _ ->
            if (ok) prefs(c).edit().remove("s_$key").apply()
            done(ok)
        }
    }

    fun all(c: Context, done: (Boolean) -> Unit = {}) {
        if (!anything(c)) return done(true)
        screen(c) { screenOk ->
            val p = prefs(c)
            val keys = p.all.keys.filter { it.startsWith("s_") }
            if (keys.isEmpty()) return@screen done(screenOk)
            val command = keys.joinToString("; ") { stored ->
                val key = stored.removePrefix("s_")
                val old = p.getString(stored, "null")
                if (old == "null") "settings delete system $key" else "settings put system $key $old"
            }
            Shell.run(command) { ok, _ ->
                if (ok) keys.forEach { p.edit().remove(it).apply() }
                done(ok && screenOk)
            }
        }
    }
}
