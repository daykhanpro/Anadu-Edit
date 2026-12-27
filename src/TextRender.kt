package com.anadu.edit

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.anadu.edit.data.TextItem
import kotlin.math.abs
import kotlin.math.sin

/* Saýlaw çarçuwasy üçin teksttiň tutýan ýeri */
fun textBounds(w: Int, h: Int, t: TextItem): android.graphics.RectF {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.typeface = Typeface.create(fontNames[t.font], Typeface.BOLD)
    paint.textSize = t.size * minOf(w, h)
    val full = paint.measureText(t.text)
    if (full > w * 0.94f) paint.textSize *= w * 0.94f / full
    val width = paint.measureText(t.text)
    val x = (w - width) / 2 + (t.x - 0.5f) * w
    val y = t.y * h
    return android.graphics.RectF(x - 8, y - paint.textSize - 4, x + width + 8, y + paint.textSize * 0.3f + 4)
}

val fontNames = listOf("sans-serif", "serif", "monospace", "cursive",
    "sans-serif-condensed", "casual", "serif-monospace", "sans-serif-smallcaps")

/* Preview we export üçin ýeke-täk çyzyjy */
fun drawTexts(canvas: Canvas, w: Int, h: Int, texts: List<TextItem>, ms: Long) {
    texts.filter { ms >= it.start && ms < it.end }.forEach { t ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.typeface = Typeface.create(fontNames[t.font], Typeface.BOLD)
        paint.textSize = t.size * minOf(w, h)
        val full = paint.measureText(t.text)
        if (full > w * 0.94f) paint.textSize *= w * 0.94f / full
        val ts = paint.textSize
        var x = (w - paint.measureText(t.text)) / 2 + (t.x - 0.5f) * w
        val dt = ms - t.start
        val alpha = if (t.anim == 1) (minOf(dt, t.end - ms) / 400f).coerceIn(0f, 1f) else 1f
        var word = 0
        t.text.codePoints().toArray().forEachIndexed { i, code ->
            val ch = String(Character.toChars(code))
            val width = paint.measureText(ch)
            val span = t.words.getOrNull(word)
            if (ch == " ") word++
            if (span == null || dt in span.from until span.to) {
                val dy = when (t.anim) {
                    2 -> sin(dt / 150f + i * 0.6f) * ts * 0.2f
                    3 -> -abs(sin(dt / 220f + i * 0.35f)) * ts * 0.35f
                    else -> 0f
                }
                val y = t.y * h + dy
                if (t.bg != 0) {
                    paint.color = t.bg
                    paint.alpha = (255 * alpha).toInt()
                    canvas.drawRect(x, y - ts, x + width + 1, y + ts * 0.3f, paint)
                }
                val shade = (0xAA * alpha).toInt() shl 24
                if (t.outline != 0) {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = ts * 0.12f
                    paint.strokeJoin = Paint.Join.ROUND
                    paint.color = t.outline
                    paint.alpha = (255 * alpha).toInt()
                    if (t.shadow) paint.setShadowLayer(ts * 0.08f, ts * 0.06f, ts * 0.06f, shade)
                    canvas.drawText(ch, x, y, paint)
                    paint.clearShadowLayer()
                    paint.style = Paint.Style.FILL
                }
                paint.color = t.color
                paint.alpha = (255 * alpha).toInt()
                if (t.shadow && t.outline == 0) paint.setShadowLayer(ts * 0.08f, ts * 0.06f, ts * 0.06f, shade)
                canvas.drawText(ch, x, y, paint)
                paint.clearShadowLayer()
            }
            x += width
        }
    }
}
