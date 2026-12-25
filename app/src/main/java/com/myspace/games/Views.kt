package com.myspace.games

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.TextView

/** لون الواجهة المختار، يتحدد من الإعدادات. */
var accentColor = 0xFFE0202A.toInt()
const val DARK = 0xF20D0E13.toInt()
const val TILE = 0xFF1D1F29.toInt()

val CROSS_COLORS = intArrayOf(Color.RED, Color.GREEN, Color.CYAN, Color.YELLOW, Color.WHITE)
val CROSS_COLOR_NAMES = listOf("أحمر", "أخضر", "سماوي", "أصفر", "أبيض")
val CROSS_SHAPES = listOf("علامة +", "نقطة", "دائرة")

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

fun Context.rounded(color: Int, radius: Int, stroke: Int = 0) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = dp(radius).toFloat()
    if (stroke != 0) setStroke(dp(1), stroke)
}

fun Context.label(text: String, sp: Float = 13f, color: Int = Color.WHITE) =
    TextView(this).also {
        it.text = text
        it.textSize = sp
        it.setTextColor(color)
        it.setPadding(dp(4), dp(4), dp(4), dp(4))
    }

/** زر بأيقونة اختيارية. إذا enabled = false يبقى ظاهر بلون باهت. */
fun Context.tile(
    text: String,
    active: Boolean = false,
    enabled: Boolean = true,
    icon: String? = null,
    onClick: () -> Unit
) = label(text, 11f).also {
    it.gravity = Gravity.CENTER
    it.background = if (active) rounded(accentColor, 12) else rounded(TILE, 12, 0x22FFFFFF)
    it.setPadding(dp(6), dp(8), dp(6), dp(8))
    it.alpha = if (enabled) 1f else 0.4f
    if (icon != null) {
        val glyph = Glyph(icon, dp(2).toFloat())
        glyph.tint(if (active) Color.WHITE else accentColor)
        glyph.setBounds(0, 0, dp(26), dp(26))
        it.setCompoundDrawables(null, glyph, null, null)
        it.compoundDrawablePadding = dp(3)
    }
    it.setOnClickListener { if (enabled) onClick() }
}

/** أيقونات خطية مرسومة بالكود، على شبكة 24×24. */
class Glyph(private val kind: String, private val stroke: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeCap = Paint.Cap.ROUND
    }

    fun tint(color: Int) {
        paint.color = color
    }

    override fun draw(canvas: Canvas) {
        val u = bounds.width() / 24f
        fun line(a: Int, b: Int, c: Int, d: Int) {
            paint.style = Paint.Style.STROKE
            canvas.drawLine(a * u, b * u, c * u, d * u, paint)
        }
        fun circle(x: Int, y: Int, r: Int, fill: Boolean = false) {
            paint.style = if (fill) Paint.Style.FILL else Paint.Style.STROKE
            canvas.drawCircle(x * u, y * u, r * u, paint)
        }
        fun box(l: Int, t: Int, r: Int, b: Int) {
            paint.style = Paint.Style.STROKE
            canvas.drawRoundRect(RectF(l * u, t * u, r * u, b * u), 2 * u, 2 * u, paint)
        }
        fun arc(start: Float, sweep: Float) {
            paint.style = Paint.Style.STROKE
            canvas.drawArc(RectF(4 * u, 4 * u, 20 * u, 20 * u), start, sweep, false, paint)
        }
        paint.strokeWidth = stroke
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        when (kind) {
            "bolt" -> { line(14, 2, 5, 13); line(5, 13, 12, 13); line(12, 13, 10, 22); line(10, 22, 19, 10); line(19, 10, 12, 10); line(12, 10, 14, 2) }
            "snow" -> {
                line(12, 2, 12, 22); line(3, 7, 21, 17); line(3, 17, 21, 7)
                line(9, 4, 12, 7); line(15, 4, 12, 7); line(9, 20, 12, 17); line(15, 20, 12, 17)
            }
            "bell" -> { box(7, 6, 17, 17); line(4, 17, 20, 17); line(10, 21, 14, 21) }
            "refresh" -> { arc(30f, 280f); line(17, 3, 18, 8); line(18, 8, 13, 9) }
            "camera" -> { box(3, 7, 21, 19); circle(12, 13, 4); line(8, 4, 12, 4) }
            "record" -> { circle(12, 12, 9); circle(12, 12, 4, true) }
            "lock" -> { box(5, 11, 19, 21); box(8, 3, 16, 11) }
            "sun" -> {
                circle(12, 12, 4)
                line(12, 2, 12, 5); line(12, 19, 12, 22); line(2, 12, 5, 12); line(19, 12, 22, 12)
                line(5, 5, 7, 7); line(17, 17, 19, 19); line(5, 19, 7, 17); line(17, 7, 19, 5)
            }
            "target" -> {
                circle(12, 12, 7)
                line(12, 2, 12, 8); line(12, 16, 12, 22); line(2, 12, 8, 12); line(16, 12, 22, 12)
            }
            "power" -> { arc(-60f, 300f); line(12, 2, 12, 11) }
            "screen" -> { box(3, 4, 21, 17); line(8, 21, 16, 21) }
            "gauge" -> { arc(150f, 240f); line(12, 12, 17, 8) }
            "broom" -> { line(18, 3, 11, 12); line(6, 13, 15, 16); line(6, 13, 4, 21); line(15, 16, 13, 22) }
            "info" -> { circle(12, 12, 9); line(12, 11, 12, 16); circle(12, 8, 1, true) }
            "gear" -> {
                circle(12, 12, 3); circle(12, 12, 7)
                line(12, 2, 12, 5); line(12, 19, 12, 22); line(2, 12, 5, 12); line(19, 12, 22, 12)
            }
            "help" -> { circle(12, 12, 9); box(10, 7, 14, 11); line(12, 11, 12, 14); circle(12, 17, 1, true) }
        }
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** دائرة متحركة لقراءة المعالج أو الذاكرة. */
class Gauge(context: Context, private val name: String) : View(context) {
    var percent: Int? = null
        set(value) {
            field = value
            invalidate()
        }
    private var angle = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(cx, cy) - context.dp(4)
        box.set(cx - r, cy - r, cx + r, cy + r)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = context.dp(2).toFloat()
        paint.color = accentColor
        paint.alpha = 110
        canvas.drawArc(box, angle, 100f, false, paint)
        canvas.drawArc(box, angle + 180f, 100f, false, paint)
        box.inset(context.dp(8).toFloat(), context.dp(8).toFloat())
        paint.strokeWidth = context.dp(5).toFloat()
        paint.color = TILE
        canvas.drawArc(box, 0f, 360f, false, paint)
        paint.color = accentColor
        canvas.drawArc(box, -90f, (percent ?: 0) * 3.6f, false, paint)
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.WHITE
        paint.textSize = r / 2.8f
        canvas.drawText(percent?.let { "$it%" } ?: "--", cx, cy, paint)
        paint.textSize = r / 4.5f
        canvas.drawText(name, cx, cy + r / 3f, paint)
        angle = (angle + 2f) % 360f
        postInvalidateDelayed(32)
    }
}

class Crosshair(context: Context, private val shape: Int, private val color: Int) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val c = width / 2f
        paint.color = color
        paint.strokeWidth = context.dp(2).toFloat()
        paint.style = if (shape == 1) Paint.Style.FILL else Paint.Style.STROKE
        when (shape) {
            0 -> {
                val gap = width * 0.15f
                canvas.drawLine(0f, c, c - gap, c, paint)
                canvas.drawLine(c + gap, c, width.toFloat(), c, paint)
                canvas.drawLine(c, 0f, c, c - gap, paint)
                canvas.drawLine(c, c + gap, c, height.toFloat(), paint)
            }
            1 -> canvas.drawCircle(c, c, width / 6f, paint)
            else -> canvas.drawCircle(c, c, c - paint.strokeWidth, paint)
        }
    }
}
