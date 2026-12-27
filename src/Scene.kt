package com.anadu.edit

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.anadu.edit.data.Project
import com.anadu.edit.data.Sticker
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

val stickerNames = listOf("Ýyldyz", "Ýürek", "Tegelek", "Ok", "Gar")
val emojis = listOf("😀", "😂", "😍", "🥳", "😎", "👍", "👏", "🙏", "🔥", "✨", "🎉", "🎂", "🎁", "🎈", "🎄", "🎅", "⛄", "🌸", "🌹", "👑", "💯", "❤️", "🐱", "🚗")
val stickerAnims = listOf("Ýok", "Ulalýar", "Aýlanýar", "Bökýär")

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
    project.stickers.filter { ms >= it.start && ms < it.end }.forEach { key += it.id; if (it.anim != 0) key += ms }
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

fun drawSticker(canvas: Canvas, w: Int, h: Int, s: Sticker, ms: Long = s.start) {
    val dt = (ms - s.start).toFloat()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = s.color
    val r = s.size * minOf(w, h) / 2
    canvas.save()
    canvas.translate(s.x * w, s.y * h)
    canvas.scale(r, r)
    when (s.anim) {
        1 -> (1f + 0.15f * sin(dt / 200f)).let { canvas.scale(it, it) }
        2 -> canvas.rotate(dt * 0.12f % 360f)
        3 -> canvas.translate(0f, -abs(sin(dt / 250f)) * 0.5f)
    }
    if (s.image.isNotEmpty()) {
        sticker(s.image)?.let { b ->
            val k = 2f / maxOf(b.width, b.height)
            val x = b.width * k / 2
            val y = b.height * k / 2
            canvas.drawBitmap(b, null, android.graphics.RectF(-x, -y, x, y), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        canvas.restore()
        return
    }
    if (s.emoji.isNotEmpty()) {
        canvas.restore()
        /* Emoji uly ölçegde çyzylýar, kiçi şrift ulaldylanda bozulýar */
        canvas.save()
        canvas.translate(s.x * w, s.y * h)
        when (s.anim) {
            1 -> (1f + 0.15f * sin(dt / 200f)).let { canvas.scale(it, it) }
            2 -> canvas.rotate(dt * 0.12f % 360f)
            3 -> canvas.translate(0f, -abs(sin(dt / 250f)) * 0.5f * r)
        }
        paint.textSize = r * 1.7f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(s.emoji, 0f, -(paint.ascent() + paint.descent()) / 2, paint)
        canvas.restore()
        return
    }
    val path = Path()
    when (s.shape) {
        0 -> {
            for (i in 0 until 10) {
                val a = i * Math.PI / 5 - Math.PI / 2
                val k = if (i % 2 == 0) 1f else 0.45f
                val x = (cos(a) * k).toFloat()
                val y = (sin(a) * k).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
        }
        1 -> {
            path.moveTo(0f, 0.9f)
            path.cubicTo(-1.5f, -0.1f, -0.7f, -1.2f, 0f, -0.4f)
            path.cubicTo(0.7f, -1.2f, 1.5f, -0.1f, 0f, 0.9f)
        }
        2 -> path.addCircle(0f, 0f, 1f, Path.Direction.CW)
        3 -> listOf(-1f to -0.3f, 0.1f to -0.3f, 0.1f to -0.8f, 1f to 0f, 0.1f to 0.8f, 0.1f to 0.3f, -1f to 0.3f)
            .forEachIndexed { i, p -> if (i == 0) path.moveTo(p.first, p.second) else path.lineTo(p.first, p.second) }
        else -> {
            paint.strokeWidth = 0.14f
            paint.strokeCap = Paint.Cap.ROUND
            for (i in 0 until 6) {
                canvas.drawLine(0f, 0f, 0f, -1f, paint)
                canvas.drawLine(0f, -0.6f, 0.25f, -0.85f, paint)
                canvas.drawLine(0f, -0.6f, -0.25f, -0.85f, paint)
                canvas.rotate(60f)
            }
        }
    }
    path.close()
    if (s.shape != 4) canvas.drawPath(path, paint)
    canvas.restore()
}
