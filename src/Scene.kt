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
    project.stickers.filter { ms >= it.start && ms < it.end }.forEach { key += it.id }
    project.texts.filter { ms >= it.start && ms < it.end }.forEach { t ->
        val dt = ms - t.start
        key += t.id
        key.add(t.words.map { dt >= it.from && dt < it.to })
        if (t.anim == 1) key += (minOf(dt, t.end - ms) / 400f).coerceIn(0f, 1f)
        if (t.anim == 2 || t.anim == 3) key += ms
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
    project.stickers.filter { ms >= it.start && ms < it.end }.forEach { drawSticker(canvas, w, h, it) }
    drawTexts(canvas, w, h, project.texts, ms)
}

fun drawSticker(canvas: Canvas, w: Int, h: Int, s: Sticker) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = s.color
    val r = s.size * minOf(w, h) / 2
    canvas.save()
    canvas.translate(s.x * w, s.y * h)
    canvas.scale(r, r)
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
