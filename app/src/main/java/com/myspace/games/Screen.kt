package com.myspace.games

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class Size(val width: Int, val height: Int) {
    override fun toString() = "${width}x$height"
}

/** حسابات أبعاد الشاشة. دوال صافية حتى تنفحص باختبارات. */
object Screen {
    const val MIN_SIDE = 600

    /** يقرأ سطر "Physical size" أو "Override size" من ناتج wm size. */
    fun parseSize(output: String, label: String): Size? =
        Regex("$label size: (\\d+)x(\\d+)").find(output)?.let {
            Size(it.groupValues[1].toInt(), it.groupValues[2].toInt())
        }

    fun parseDensity(output: String, label: String): Int? =
        Regex("$label density: (\\d+)").find(output)?.groupValues?.get(1)?.toInt()

    /** نسبة الطويل إلى القصير، مع الحفاظ على اتجاه الشاشة الأصلي. */
    fun preset(physical: Size, ratio: Double): Size {
        val short = min(physical.width, physical.height)
        val long = max(physical.width, physical.height)
        var newShort = short
        var newLong = (short * ratio).roundToInt()
        if (newLong > long) {
            newLong = long
            newShort = (long / ratio).roundToInt()
        }
        return orient(physical, newShort, newLong)
    }

    /** أبعاد مخصصة داخل حدود آمنة. النسب المئوية من حجم الشاشة الحقيقي. */
    fun custom(physical: Size, shortPercent: Int, longPercent: Int): Size {
        val short = min(physical.width, physical.height)
        val long = max(physical.width, physical.height)
        val newShort = max(MIN_SIDE, short * shortPercent.coerceIn(60, 100) / 100)
        val wanted = long * longPercent.coerceIn(50, 100) / 100
        val newLong = wanted.coerceIn((newShort * 1.25).roundToInt(), (newShort * 2.4).roundToInt())
        return orient(physical, newShort, min(newLong, long))
    }

    /** تصغير الدقة بنفس النسبة حتى يخف الحمل على المعالج الرسومي. */
    fun scale(size: Size, percent: Int): Size {
        val p = percent.coerceIn(60, 100)
        val w = size.width * p / 100
        val h = size.height * p / 100
        return Size(w - w % 2, h - h % 2)
    }

    fun density(physical: Int, percent: Int): Int = physical * percent.coerceIn(70, 130) / 100

    private fun orient(physical: Size, short: Int, long: Int): Size {
        val s = short - short % 2
        val l = long - long % 2
        return if (physical.width <= physical.height) Size(s, l) else Size(l, s)
    }
}
