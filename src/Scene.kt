package com.anadu.edit

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Movie
import android.graphics.RectF
import com.anadu.edit.data.Project
import com.anadu.edit.data.Sticker
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

val stickerNames = listOf("Ýyldyz", "Ýürek", "Tegelek", "Ok", "Gar", "Like", "Abuna", "Jaň", "Oýnat", "Teswir",
    "Link", "Paýlaş", "Habar", "Kamera", "Saz", "Ot", "AI")
val stickerAnims = listOf("Ýok", "Ulalýar", "Aýlanýar", "Bökýär", "Sallanýar", "Titreýär")

fun stickerLabel(s: Sticker) = when {
    s.image.isNotEmpty() -> "Surat"
    s.emoji.isNotEmpty() -> s.emoji
    else -> "★ " + stickerNames[s.shape]
}

private val pictures = android.util.LruCache<String, android.graphics.Bitmap>(8)

private fun sticker(uri: String): android.graphics.Bitmap? = pictures.get(uri) ?: try {
    val file = java.io.File(android.net.Uri.parse(uri).path!!)
    android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(file)) { d, info, _ ->
        d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
        val big = maxOf(info.size.width, info.size.height)
        if (big > 1080) d.setTargetSize(maxOf(1, info.size.width * 1080 / big), maxOf(1, info.size.height * 1080 / big))
    }.also { pictures.put(uri, it) }
} catch (e: Exception) { null }

/* Kadryň görnüşini kesgitleýär: deň bolsa täzeden çyzmak gerek däl.
   drawScene ýa-da drawTexts üýtgese, muny hem üýtgediň */
fun sceneKey(project: Project, ms: Long): List<Any> {
    val key = mutableListOf<Any>()
    var boundary = 0L
    project.clips.forEachIndexed { i, c ->
        boundary += c.lengthMs
        if (c.transition == 0 || i == project.clips.lastIndex) return@forEachIndexed
        val half = minOf(c.transitionMs / 2, c.lengthMs / 2, project.clips[i + 1].lengthMs / 2)
        val d = abs(ms - boundary)
        if (d < half) { key += i; key += d }
    }
    project.stickers.filter { ms >= it.start && ms < it.end }.forEach {
        key += it.id
        if (it.anim != 0 || it.image.endsWith(".gif", true) || (it.image.isEmpty() && it.shape in listOf(7, 9, 15, 16))) key += ms
    }
    project.texts.filter { ms >= it.start && ms < it.end }.forEach { t ->
        val dt = ms - t.start
        key += t.id
        key.add(t.words.map { dt >= it.from && dt < it.to })
        if (t.anim == 1) key += (minOf(dt, t.end - ms) * t.animSpeed / 400f).coerceIn(0f, 1f)
        if (t.anim in listOf(2, 3, 8, 9, 12, 13) || (t.anim in listOf(5, 6, 7, 10, 11, 14) && dt * t.animSpeed < 450)) key += ms
        if (t.anim == 4) key += typedCount(t, (dt * t.animSpeed).toLong())
    }
    return key
}

/* Preview we export: geçiş, stiker, tekst */
fun drawScene(canvas: Canvas, w: Int, h: Int, project: Project, ms: Long) {
    var boundary = 0L
    project.clips.forEachIndexed { i, c ->
        boundary += c.lengthMs
        if (c.transition == 0 || i == project.clips.lastIndex) return@forEachIndexed
        val half = minOf(c.transitionMs / 2, c.lengthMs / 2, project.clips[i + 1].lengthMs / 2)
        val d = abs(ms - boundary)
        if (d >= half) return@forEachIndexed
        val amount = 1f - d.toFloat() / half
        val paint = Paint()
        paint.color = if (c.transition == 2) Color.WHITE else Color.BLACK
        if (c.transition == 3) {
            canvas.drawRect(0f, 0f, w * amount / 2, h.toFloat(), paint)
            canvas.drawRect(w - w * amount / 2, 0f, w.toFloat(), h.toFloat(), paint)
        } else {
            paint.alpha = (255 * amount).toInt()
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        }
    }
    project.stickers.filter { ms >= it.start && ms < it.end }.forEach { drawSticker(canvas, w, h, it, ms) }
    drawTexts(canvas, w, h, project.texts, ms)
}

private class Gif(val movie: Movie, val frame: android.graphics.Bitmap)
private val gifs = android.util.LruCache<String, Gif>(4)

private fun gif(uri: String): Gif? = gifs.get(uri) ?: try {
    val bytes = java.io.File(android.net.Uri.parse(uri).path!!).readBytes()
    Movie.decodeByteArray(bytes, 0, bytes.size)?.takeIf { it.width() > 0 && it.height() > 0 }?.let { m ->
        Gif(m, android.graphics.Bitmap.createBitmap(m.width(), m.height(), android.graphics.Bitmap.Config.ARGB_8888))
            .also { gifs.put(uri, it) }
    }
} catch (e: Exception) { null }

private fun picture(canvas: Canvas, b: android.graphics.Bitmap) {
    val k = 1f / maxOf(b.width, b.height)
    canvas.drawBitmap(b, null, RectF(-b.width * k, -b.height * k, b.width * k, b.height * k), Paint(Paint.FILTER_BITMAP_FLAG))
}

private fun poly(vararg v: Float) = Path().apply {
    moveTo(v[0], v[1])
    for (i in 2 until v.size step 2) lineTo(v[i], v[i + 1])
    close()
}

private fun pill(canvas: Canvas, text: String, p: Paint, on: Int) {
    p.textSize = 0.42f
    p.textAlign = Paint.Align.CENTER
    p.typeface = android.graphics.Typeface.DEFAULT_BOLD
    val half = maxOf(1f, p.measureText(text) / 2 + 0.25f)
    canvas.drawRoundRect(-half, -0.4f, half, 0.4f, 0.4f, 0.4f, p)
    p.color = on
    canvas.drawText(text, 0f, 0.15f, p)
}

fun drawSticker(canvas: Canvas, w: Int, h: Int, s: Sticker, ms: Long = s.start) {
    val dt = (ms - s.start) * s.animSpeed
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = s.color
    /* Nyşanyň üstündäki reňk */
    val on = if (Color.luminance(s.color) > 0.5f) Color.BLACK else Color.WHITE
    val r = s.size * minOf(w, h) / 2
    canvas.save()
    canvas.translate(s.x * w, s.y * h)
    canvas.scale(r, r)
    when (s.anim) {
        1 -> (1f + 0.15f * sin(dt / 200f)).let { canvas.scale(it, it) }
        2 -> canvas.rotate(dt * 0.12f % 360f)
        3 -> canvas.translate(0f, -abs(sin(dt / 250f)) * 0.5f)
        4 -> canvas.rotate(sin(dt / 180f) * 14f)
        5 -> canvas.translate(sin(dt / 23f) * 0.07f, sin(dt / 31f) * 0.07f)
    }
    if (s.image.isNotEmpty()) {
        val g = if (s.image.endsWith(".gif", true)) gif(s.image) else null
        if (g != null) synchronized(g) {
            g.movie.setTime((dt.toLong() % maxOf(1, g.movie.duration())).toInt())
            g.frame.eraseColor(0)
            g.movie.draw(Canvas(g.frame), 0f, 0f)
            picture(canvas, g.frame)
        } else sticker(s.image)?.let { picture(canvas, it) }
    } else if (s.emoji.isNotEmpty()) {
        /* Köne proýektlerdäki emojiler */
        canvas.scale(1f / r, 1f / r)
        p.textSize = r * 1.7f
        p.textAlign = Paint.Align.CENTER
        canvas.drawText(s.emoji, 0f, -(p.ascent() + p.descent()) / 2, p)
    } else when (s.shape) {
        0 -> canvas.drawPath(Path().apply {
            for (i in 0 until 10) {
                val a = i * Math.PI / 5 - Math.PI / 2
                val k = if (i % 2 == 0) 1f else 0.45f
                val x = (cos(a) * k).toFloat()
                val y = (sin(a) * k).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }, p)
        1 -> canvas.drawPath(Path().apply {
            moveTo(0f, 0.9f)
            cubicTo(-1.5f, -0.1f, -0.7f, -1.2f, 0f, -0.4f)
            cubicTo(0.7f, -1.2f, 1.5f, -0.1f, 0f, 0.9f)
        }, p)
        2 -> canvas.drawCircle(0f, 0f, 1f, p)
        3 -> canvas.drawPath(poly(-1f, -0.3f, 0.1f, -0.3f, 0.1f, -0.8f, 1f, 0f, 0.1f, 0.8f, 0.1f, 0.3f, -1f, 0.3f), p)
        4 -> {
            p.strokeWidth = 0.14f
            p.strokeCap = Paint.Cap.ROUND
            repeat(6) {
                canvas.drawLine(0f, 0f, 0f, -1f, p)
                canvas.drawLine(0f, -0.6f, 0.25f, -0.85f, p)
                canvas.drawLine(0f, -0.6f, -0.25f, -0.85f, p)
                canvas.rotate(60f)
            }
        }
        5 -> {
            canvas.drawRoundRect(-0.9f, -0.1f, -0.5f, 0.9f, 0.1f, 0.1f, p)
            canvas.drawPath(poly(-0.35f, -0.1f, 0.05f, -0.9f, 0.3f, -0.8f, 0.2f, -0.2f, 0.9f, -0.2f, 0.65f, 0.9f, -0.35f, 0.8f), p)
        }
        6 -> pill(canvas, "ABUNA", p, on)
        7 -> {
            canvas.rotate(sin(dt / 90f) * if (dt % 1600f < 700f) 18f else 0f)
            canvas.drawPath(Path().apply {
                moveTo(-0.85f, 0.55f); quadTo(-0.55f, 0.35f, -0.55f, -0.15f)
                cubicTo(-0.55f, -1f, 0.55f, -1f, 0.55f, -0.15f)
                quadTo(0.55f, 0.35f, 0.85f, 0.55f); close()
            }, p)
            canvas.drawCircle(0f, 0.75f, 0.18f, p)
        }
        8 -> {
            canvas.drawCircle(0f, 0f, 1f, p)
            p.color = on
            canvas.drawPath(poly(-0.3f, -0.5f, 0.55f, 0f, -0.3f, 0.5f), p)
        }
        9 -> {
            canvas.drawRoundRect(-1f, -0.7f, 1f, 0.5f, 0.35f, 0.35f, p)
            canvas.drawPath(poly(-0.5f, 0.4f, -0.6f, 0.9f, 0f, 0.4f), p)
            p.color = on
            for (i in 0..2) if ((dt.toLong() / 300) % 4 >= i) canvas.drawCircle((i - 1) * 0.45f, -0.1f, 0.13f, p)
        }
        10 -> pill(canvas, s.label.ifBlank { "link" }, p, on)
        11 -> {
            p.strokeWidth = 0.14f
            canvas.drawLine(-0.6f, 0f, 0.55f, -0.65f, p)
            canvas.drawLine(-0.6f, 0f, 0.55f, 0.65f, p)
            listOf(-0.6f to 0f, 0.55f to -0.65f, 0.55f to 0.65f).forEach { canvas.drawCircle(it.first, it.second, 0.3f, p) }
        }
        12 -> canvas.drawPath(poly(-1f, -0.1f, 1f, -0.85f, 0.45f, 0.85f, 0f, 0.3f, -0.3f, 0.7f, -0.3f, 0.15f), p)
        13 -> {
            canvas.drawRoundRect(-1f, -0.6f, 0.4f, 0.6f, 0.2f, 0.2f, p)
            canvas.drawPath(poly(0.45f, 0f, 1f, -0.55f, 1f, 0.55f), p)
        }
        14 -> {
            canvas.drawOval(-0.8f, 0.35f, -0.1f, 0.85f, p)
            canvas.drawOval(0.2f, 0.15f, 0.9f, 0.65f, p)
            canvas.drawRect(-0.28f, -0.7f, -0.1f, 0.6f, p)
            canvas.drawRect(0.72f, -0.9f, 0.9f, 0.4f, p)
            canvas.drawPath(poly(-0.28f, -0.7f, 0.9f, -0.9f, 0.9f, -0.6f, -0.28f, -0.4f), p)
        }
        15 -> {
            canvas.scale(1f, 1f + 0.08f * sin(dt / 70f))
            canvas.drawPath(Path().apply {
                moveTo(0f, -1f); cubicTo(0.2f, -0.4f, 0.8f, -0.2f, 0.7f, 0.4f)
                cubicTo(0.6f, 1.1f, -0.6f, 1.1f, -0.7f, 0.4f)
                quadTo(-0.75f, 0f, -0.4f, -0.3f); quadTo(-0.3f, 0.1f, -0.1f, 0.1f)
                cubicTo(-0.35f, -0.35f, -0.2f, -0.75f, 0f, -1f)
            }, p)
        }
        else -> listOf(Triple(-0.2f, 0.15f, 0.75f), Triple(0.65f, -0.55f, 0.35f), Triple(0.6f, 0.65f, 0.25f))
            .forEachIndexed { i, (x, y, size) ->
                val k = size * (0.8f + 0.2f * sin(dt / 180f + i * 2f))
                canvas.drawPath(Path().apply {
                    moveTo(x, y - k); quadTo(x, y, x + k, y); quadTo(x, y, x, y + k)
                    quadTo(x, y, x - k, y); quadTo(x, y, x, y - k)
                }, p)
            }
    }
    canvas.restore()
}
