package com.anadu.edit

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.anadu.edit.data.TextItem
import kotlin.math.abs
import kotlin.math.sin

val fontNames = listOf("sans-serif", "serif", "monospace", "cursive",
    "sans-serif-condensed", "casual", "serif-monospace", "sans-serif-smallcaps")

/* Ýazuw maşyny: şu wagta çenli näçe harp görünýär */
fun typedCount(t: TextItem, dt: Long): Int {
    val n = t.text.codePointCount(0, t.text.length).coerceAtLeast(1)
    val step = minOf(70L, maxOf(1L, (t.end - t.start) * 6 / 10 / n))
    return (dt / step).toInt().coerceIn(0, n)
}

private class Block(val paint: Paint, val lines: List<String>, val widths: List<Float>,
    val width: Float, val left: Float, val first: Float, val step: Float) {
    val top get() = first - paint.textSize
    val bottom get() = first + step * (lines.size - 1) + paint.textSize * 0.3f
}

private fun layout(w: Int, h: Int, t: TextItem): Block {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.typeface = Typeface.create(fontNames[t.font], Typeface.BOLD)
    paint.textSize = t.size * minOf(w, h)
    paint.letterSpacing = t.spacing
    val lines = t.text.split('\n')
    fun measure() = lines.map { line -> line.codePoints().toArray().fold(0f) { sum, c -> sum + paint.measureText(String(Character.toChars(c))) } }
    var widths = measure()
    val full = widths.maxOrNull() ?: 0f
    if (full > w * 0.94f) { paint.textSize *= w * 0.94f / full; widths = measure() }
    val width = widths.maxOrNull() ?: 0f
    val step = paint.textSize * 1.3f
    return Block(paint, lines, widths, width, (w - width) / 2 + (t.x - 0.5f) * w, t.y * h - step * (lines.size - 1) / 2, step)
}

/* Saýlaw çarçuwasy üçin teksttiň tutýan ýeri */
fun textBounds(w: Int, h: Int, t: TextItem): android.graphics.RectF {
    val b = layout(w, h, t)
    val r = android.graphics.RectF(b.left - 8, b.top - 4, b.left + b.width + 8, b.bottom + 4)
    if (t.rotation != 0f) android.graphics.Matrix().apply { setRotate(t.rotation, r.centerX(), r.centerY()) }.mapRect(r)
    return r
}

/* Preview we export üçin ýeke-täk çyzyjy */
fun drawTexts(canvas: Canvas, w: Int, h: Int, texts: List<TextItem>, ms: Long) {
    texts.filter { ms >= it.start && ms < it.end }.forEach { t ->
        val b = layout(w, h, t)
        val paint = b.paint
        val ts = paint.textSize
        val dt = ms - t.start
        /* Animasiýanyň wagty: tizlige görä */
        val at = (dt * t.animSpeed).toLong()
        val fade = if (t.anim == 1) (minOf(dt, t.end - ms) * t.animSpeed / 400f).coerceIn(0f, 1f) else 1f
        val blink = if (t.anim == 13 && at % 800 >= 500) 0.15f else 1f
        val alpha = fade * blink * t.opacity
        val cx = b.left + b.width / 2
        val cy = (b.top + b.bottom) / 2
        canvas.save()
        canvas.rotate(t.rotation, cx, cy)
        val p = (at / 400f).coerceIn(0f, 1f)
        val ease = 1f - (1f - p) * (1f - p)
        when (t.anim) {
            5 -> (if (p < 0.7f) p / 0.7f * 1.15f else 1.15f - (p - 0.7f) / 0.3f * 0.15f).let { canvas.scale(it, it, cx, cy) }
            6 -> canvas.translate(-(1f - ease) * (b.left + b.width), 0f)
            7 -> canvas.translate(0f, (1f - ease) * (h - b.top))
            8 -> canvas.rotate(sin(at / 200f) * 6f, cx, cy)
            9 -> (1f + sin(at / 160f) * 0.08f).let { canvas.scale(it, it, cx, cy) }
            10 -> canvas.translate(0f, -(1f - ease) * b.bottom)
            11 -> { canvas.rotate((1f - ease) * -180f, cx, cy); canvas.scale(ease, ease, cx, cy) }
            12 -> canvas.translate(sin(at / 23f) * ts * 0.06f, sin(at / 31f) * ts * 0.06f)
            14 -> canvas.translate((1f - ease) * (w - b.left), 0f)
        }
        val typed = if (t.anim == 4) typedCount(t, at) else Int.MAX_VALUE
        var i = 0
        var word = 0
        var inWord = false
        b.lines.forEachIndexed { n, line ->
            val base = b.first + b.step * n
            var x = b.left + (b.width - b.widths[n]) * t.align / 2
            val chars = mutableListOf<Triple<String, Float, Float>>()
            var from = Float.MAX_VALUE
            var to = -Float.MAX_VALUE
            line.codePoints().toArray().forEach { code ->
                val ch = String(Character.toChars(code))
                val width = paint.measureText(ch)
                val space = ch == " "
                if (space && inWord) { word++; inWord = false }
                if (!space) inWord = true
                val span = t.words.getOrNull(word)
                if (i < typed && (span == null || dt in span.from until span.to)) {
                    val dy = when (t.anim) {
                        2 -> sin(at / 150f + i * 0.6f) * ts * 0.2f
                        3 -> -abs(sin(at / 220f + i * 0.35f)) * ts * 0.35f
                        else -> 0f
                    }
                    chars += Triple(ch, x, base + dy)
                    from = minOf(from, x)
                    to = maxOf(to, x + width)
                }
                x += width
                i++
            }
            if (inWord) { word++; inWord = false }
            i++
            if (t.bg != 0 && chars.isNotEmpty()) {
                paint.style = Paint.Style.FILL
                paint.color = t.bg
                paint.alpha = (android.graphics.Color.alpha(t.bg) * alpha).toInt()
                val pad = if (t.round) ts * 0.3f else 1f
                val radius = if (t.round) ts * 0.35f else 0f
                canvas.drawRoundRect(from - pad, base - ts, to + pad, base + ts * 0.3f, radius, radius, paint)
            }
            val shade = (0xAA * alpha).toInt() shl 24
            chars.forEach { (ch, cxChar, y) ->
                if (t.outline != 0) {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = ts * 0.12f
                    paint.strokeJoin = Paint.Join.ROUND
                    paint.color = t.outline
                    paint.alpha = (255 * alpha).toInt()
                    if (t.shadow) paint.setShadowLayer(ts * 0.08f, ts * 0.06f, ts * 0.06f, shade)
                    canvas.drawText(ch, cxChar, y, paint)
                    paint.clearShadowLayer()
                }
                paint.style = Paint.Style.FILL
                paint.color = t.color
                paint.alpha = (255 * alpha).toInt()
                if (t.shadow && t.outline == 0) paint.setShadowLayer(ts * 0.08f, ts * 0.06f, ts * 0.06f, shade)
                canvas.drawText(ch, cxChar, y, paint)
                paint.clearShadowLayer()
            }
        }
        canvas.restore()
    }
}
