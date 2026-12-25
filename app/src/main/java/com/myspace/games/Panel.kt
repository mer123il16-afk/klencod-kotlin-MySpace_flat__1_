package com.myspace.games

import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/** لوحة التحكم: أدوات يسار، أزرار سريعة يمين، والمحتوى بالوسط. */
class Panel(private val s: OverlayService) {
    private val tabs = listOf("المنظور", "التصويب", "معلومات", "إعدادات", "مساعدة")
    private val tabIcons = listOf("screen", "target", "info", "gear", "help")
    private var tab = 0
    private var help = ""
    private var focusAsked = false

    private val root = FrameLayout(s)
    private val center = column()
    private val leftList = column()
    private val rightGrid = column()
    private val cpu = Gauge(s, "CPU")
    private val mem = Gauge(s, "MEM")
    private var info: TextView? = null

    fun show() {
        root.setBackgroundColor(0x99000000.toInt())
        root.setOnClickListener { s.closePanel() }

        val box = column()
        box.layoutDirection = View.LAYOUT_DIRECTION_RTL
        box.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(DARK, (accentColor and 0x00FFFFFF) or 0x55000000, DARK)
        ).apply {
            cornerRadius = s.dp(22).toFloat()
            setStroke(s.dp(1), accentColor)
        }
        box.setPadding(s.dp(10), s.dp(8), s.dp(10), s.dp(8))
        box.isClickable = true

        val top = row()
        addWeighted(top, s.tile("رجوع ✕") { s.closePanel() })
        addWeighted(top, s.tile("الرئيسية") {
            s.closePanel()
            s.startActivity(
                Intent(s, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        })
        addWeighted(top, s.tile("مساعدة") { open(4) })
        addWeighted(top, s.tile("إعدادات") { open(3) })
        box.addView(top)

        // بالاتجاه العربي أول عنصر يكون يمين
        val body = row()
        body.addView(scroll(rightGrid), LinearLayout.LayoutParams(0, MATCH, 2f))
        body.addView(mem, LinearLayout.LayoutParams(0, MATCH, 1.6f))
        body.addView(scroll(center), LinearLayout.LayoutParams(0, MATCH, 3.4f))
        body.addView(cpu, LinearLayout.LayoutParams(0, MATCH, 1.6f))
        body.addView(scroll(leftList), LinearLayout.LayoutParams(0, MATCH, 1.6f))
        box.addView(body, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val inner = FrameLayout.LayoutParams(MATCH, MATCH)
        inner.setMargins(s.dp(14), s.dp(14), s.dp(14), s.dp(14))
        root.addView(box, inner)

        s.wm.addView(root, s.params(MATCH, MATCH, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN))
        build()
        refresh()
    }

    fun hide() = s.remove(root)

    fun refresh() {
        cpu.percent = s.cpu
        mem.percent = Tools.memory(s).percent
        if (tab == 2) info?.text = infoText()
    }

    private fun open(index: Int) {
        tab = index
        help = ""
        build()
    }

    private fun build() {
        leftList.removeAllViews()
        tabs.forEachIndexed { i, name ->
            add(leftList, s.tile(name, active = i == tab, icon = tabIcons[i]) { open(i) })
        }
        buildQuick()
        center.removeAllViews()
        info = null
        when (tab) {
            0 -> screenTab()
            1 -> crossTab()
            2 -> {
                info = s.label(infoText(), 14f)
                center.addView(info)
            }
            3 -> settingsTab()
            else -> helpTab()
        }
        if (help.isNotEmpty()) center.addView(s.label(help, 12f, 0xFFFFCC66.toInt()))
    }

    private fun buildQuick() {
        rightGrid.removeAllViews()
        val shizuku = Shell.ready()
        if (!shizuku) {
            rightGrid.addView(s.label("الأزرار الباهتة تحتاج Shizuku", 11f, 0xFFFFCC66.toInt()))
        }
        val dnd = s.config.dnd
        val hud = s.store.prefs.getBoolean("hud", false)
        val cooling = s.store.prefs.getBoolean("cooling", false)
        add(rightGrid, pair(
            s.tile("تعزيز", active = s.config.perf != 0, enabled = shizuku, icon = "bolt") {
                s.boost()
            },
            s.tile("تبريد ذكي", active = cooling, enabled = shizuku, icon = "snow") {
                s.store.prefs.edit().putBoolean("cooling", !cooling).apply()
                if (cooling) s.coolOff() else s.toast("يشتغل تلقائياً إذا وصلت الحرارة 40°")
                build()
            }
        ))
        add(rightGrid, pair(
            s.tile(
                if (focusAsked) "اضغط للتأكيد" else "تركيز",
                active = focusAsked, enabled = shizuku, icon = "target"
            ) {
                if (focusAsked) {
                    focusAsked = false
                    Tools.focus(s, s.pkg) { s.toast(it) }
                    build()
                } else {
                    focusAsked = true
                    explain("ينهي تطبيقاتك كلها: ما توصلك رسائلها، وتتلغي منبهاتها، لحد ما تفتحها.")
                }
            },
            s.tile("منع الإشعارات", active = dnd, icon = "bell") {
                if (s.setDnd(!dnd)) {
                    s.update(s.config.copy(dnd = !dnd))
                    build()
                } else explain("امنح صلاحية عدم الإزعاج من الشاشة الرئيسية.")
            }
        ))
        add(rightGrid, pair(
            s.tile("عداد FPS", active = hud, icon = "gauge") {
                s.store.prefs.edit().putBoolean("hud", !hud).apply()
                s.showHud()
                build()
            },
            s.tile("التصويب", active = s.config.crosshair, icon = "target") {
                s.update(s.config.copy(crosshair = !s.config.crosshair))
                build()
            }
        ))
        add(rightGrid, pair(
            s.tile("إيقاف الكل", icon = "refresh") {
                s.allOff()
                build()
            },
            s.tile("إغلاق", icon = "power") { s.finish() }
        ))
        volume()
    }

    private fun volume() {
        val audio = s.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val text = s.label("صوت اللعبة")
        val bar = SeekBar(s)
        bar.max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        bar.progress = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) audio.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}

            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        rightGrid.addView(text)
        rightGrid.addView(bar)
    }

    private fun screenTab() {
        val shizuku = Shell.ready()
        heading("منظور الآيباد", "يغيّر أبعاد شاشة الموبايل نفسها، وما يلمس ملفات اللعبة.")
        if (!shizuku) {
            center.addView(s.label("غير متاح: Shizuku مو مفعّل", 13f, 0xFFFF7777.toInt()))
        }
        val warned = s.store.prefs.getBoolean("warned", false)
        if (!warned) {
            center.addView(s.label("تنبيه: قوانين بعض الألعاب قد تمنعه وتحظر الحساب، وقد تظهر حواف سوداء."))
            add(center, s.tile("فهمت وأقبل", active = true) {
                s.store.prefs.edit().putBoolean("warned", true).apply()
                build()
            })
            return
        }
        heading("وضع السلاسة", "يقلل دقة الشاشة حتى يخف الحمل. الصورة تصير أنعم شوية. سد اللعبة وافتحها بعده.")
        PERF_NAMES.forEachIndexed { i, name ->
            add(center, s.tile(name, active = s.config.perf == i, enabled = shizuku) {
                s.applyScreen(s.config.mode, i)
            })
        }
        heading("شكل المنظور", "4:3 يشبه شاشة الآيباد.")
        MODE_NAMES.forEachIndexed { i, name ->
            add(center, s.tile(name, active = s.config.mode == i, enabled = shizuku) { s.applyScreen(i, s.config.perf) })
        }
        if (!s.store.prefs.getBoolean("advanced", false)) return

        heading("تحكم يدوي", "حرّك الأشرطة ثم اضغط تجربة. عندك 10 ثواني تقبل أو يرجع.")
        var short = 100
        var long = 70
        var density = 100
        slider("العرض القصير %", 60, 100, short) { short = it }
        slider("العرض الطويل %", 50, 100, long) { long = it }
        slider("الكثافة (حجم العناصر) %", 70, 130, density) { density = it }
        add(center, s.tile("تجربة", active = true, enabled = shizuku) {
            s.withPhysical { size, dpi ->
                s.tryScreen(Screen.custom(size, short, long), Screen.density(dpi, density))
            }
        })
    }

    private fun crossTab() {
        heading("علامة التصويب", "رسمة ثابتة بنص الشاشة. بعض الألعاب تمنعها.")
        val c = s.config
        fun change(new: GameConfig) {
            s.update(new)
            build()
        }
        add(center, s.tile(if (c.crosshair) "مفعّلة" else "متوقفة", active = c.crosshair) {
            change(c.copy(crosshair = !c.crosshair))
        })
        add(center, s.tile("الشكل: ${CROSS_SHAPES[c.shape]}") {
            change(c.copy(shape = (c.shape + 1) % CROSS_SHAPES.size))
        })
        add(center, s.tile("اللون: ${CROSS_COLOR_NAMES[c.color]}") {
            change(c.copy(color = (c.color + 1) % CROSS_COLORS.size))
        })
        slider("الحجم", 8, 64, c.size) { s.update(s.config.copy(size = it)) }
    }

    private fun infoText(): String {
        val rate = Math.round(Tools.display(s).refreshRate)
        val battery = Tools.battery(s)
        val pingText = s.ping?.let { "$it ms" } ?: "--"
        return "البطارية: ${battery.level}% • ${battery.temp}°C\n" +
            "وقت اللعب: ${s.playMinutes()} دقيقة\n" +
            "تحديث الشاشة: ${rate}Hz\n" +
            "البنج (إلى 1.1.1.1، مو سيرفر اللعبة): $pingText\n" +
            "المعالج: ${s.cpu?.let { "$it%" } ?: "غير متاح"}\n" +
            "FPS اللعبة: ${s.fps ?: "-- (يحتاج Shizuku، وما يشتغل بكل الأجهزة)"}"
    }

    private fun settingsTab() {
        val prefs = s.store.prefs
        heading("الدائرة العائمة", "حجمها وشفافيتها.")
        slider("الحجم", 32, 80, prefs.getInt("bubble_size", 48)) {
            prefs.edit().putInt("bubble_size", it).apply()
            s.showBubble()
        }
        slider("الوضوح %", 30, 100, prefs.getInt("bubble_alpha", 80)) {
            prefs.edit().putInt("bubble_alpha", it).apply()
            s.showBubble()
        }
        heading("نسبة التحديث", "تظهر النسب التي تدعمها شاشتك فقط. بعض الأجهزة تتجاهل الطلب.")
        val rates = Tools.rates(s)
        if (rates.size < 2) center.addView(s.label("غير متاح: شاشتك بنسبة واحدة"))
        else add(center, s.tile("تلقائي (إيقاف)", enabled = Shell.ready()) {
            Restore.undo(s, "peak_refresh_rate") { Restore.undo(s, "min_refresh_rate") }
        })
        if (rates.size >= 2) rates.forEach { rate ->
            add(center, s.tile("${rate}Hz", enabled = Shell.ready()) {
                Tools.setRate(s, rate) { s.toast(if (it) "انطلبت ${rate}Hz" else "الجهاز رفض") }
            })
        }
    }

    private fun helpTab() {
        center.addView(s.label(
            "• الدائرة: اسحبها لأي مكان، واضغطها تفتح اللوحة.\n" +
                "• المنظور: اختار 4:3 ثم وافق خلال 10 ثواني.\n" +
                "• إذا خربت الشاشة: انتظر 10 ثواني، أو اضغط استرجاع الشاشة بالإشعار.\n" +
                "• إذا اللعبة ما تغيرت: سدها وافتحها من التطبيق.\n" +
                "• الأزرار الباهتة تحتاج Shizuku.\n" +
                "• جهاز ${Build.MODEL}، أندرويد ${Build.VERSION.RELEASE}"
        ))
    }

    // ---------- أدوات البناء ----------

    private fun explain(text: String) {
        help = text
        build()
    }

    private fun heading(title: String, explanation: String) {
        val line = row()
        line.addView(s.label(title, 15f, accentColor), LinearLayout.LayoutParams(0, WRAP, 1f))
        line.addView(s.tile("؟") { explain(explanation) })
        center.addView(line)
    }

    private fun slider(name: String, from: Int, to: Int, value: Int, onChange: (Int) -> Unit) {
        val text = s.label("$name: $value")
        val bar = SeekBar(s)
        bar.max = to - from
        bar.progress = value - from
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                text.text = "$name: ${from + progress}"
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}

            override fun onStopTrackingTouch(seekBar: SeekBar?) = onChange(from + bar.progress)
        })
        center.addView(text)
        center.addView(bar)
    }

    private fun column() = LinearLayout(s).apply { orientation = LinearLayout.VERTICAL }

    private fun row() = LinearLayout(s).apply { orientation = LinearLayout.HORIZONTAL }

    private fun scroll(child: View) = ScrollView(s).apply { addView(child) }

    private fun add(parent: LinearLayout, view: View) {
        val p = LinearLayout.LayoutParams(MATCH, WRAP)
        p.setMargins(s.dp(3), s.dp(3), s.dp(3), s.dp(3))
        parent.addView(view, p)
    }

    private fun addWeighted(parent: LinearLayout, view: View) {
        val p = LinearLayout.LayoutParams(0, WRAP, 1f)
        p.setMargins(s.dp(3), 0, s.dp(3), s.dp(6))
        view.textAlignment = View.TEXT_ALIGNMENT_CENTER
        parent.addView(view, p)
    }

    private fun pair(a: View, b: View) = row().apply {
        gravity = Gravity.CENTER
        listOf(a, b).forEach {
            val p = LinearLayout.LayoutParams(0, s.dp(58), 1f)
            p.setMargins(s.dp(3), 0, s.dp(3), 0)
            addView(it, p)
        }
    }
}
