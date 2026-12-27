package com.anadu.edit.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/* Bos ekran: aylanyan geometriya we "sahsy wideo" kadry, dine ak renk */
@Composable
internal fun EmptyArt(modifier: Modifier = Modifier) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }
    /* t: 0..1, 12 sekuntda bir aylaw, uzuksiz gaytalanyar */
    val t by rememberInfiniteTransition(label = "art").animateFloat(
        0f, 1f, infiniteRepeatable(tween(12000, easing = LinearEasing)), label = "t")

    Canvas(modifier.size(260.dp)) {
        val a = appear.value
        val u = size.minDimension / 260f
        val c = center
        val wave = { n: Float, shift: Float -> sin((t * n + shift) * 2f * PI.toFloat()) }
        fun white(alpha: Float) = Color.White.copy(alpha = alpha * a)
        fun around(r: Float, deg: Float): Offset {
            val rad = deg * PI.toFloat() / 180f
            return Offset(c.x + r * u * cos(rad), c.y + r * u * sin(rad))
        }
        fun polygon(at: Offset, r: Float, sides: Int, deg: Float) = Path().apply {
            repeat(sides) { i ->
                val rad = (deg + i * 360f / sides) * PI.toFloat() / 180f
                val x = at.x + r * u * cos(rad)
                val y = at.y + r * u * sin(rad)
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        fun ring(r: Float, from: Float, sweep: Float, color: Color, width: Float, effect: PathEffect? = null) =
            drawArc(color, from, sweep, false, Offset(c.x - r * u, c.y - r * u), Size(2 * r * u, 2 * r * u),
                style = Stroke(width * u, cap = StrokeCap.Round, pathEffect = effect))

        /* dasky halkalar */
        ring(122f, t * 360f, 360f * a, white(0.22f), 1.2f,
            PathEffect.dashPathEffect(floatArrayOf(3f * u, 9f * u)))
        ring(106f, -t * 720f, 80f * a, white(0.85f), 2f)
        ring(106f, -t * 720f + 180f, 80f * a, white(0.85f), 2f)

        /* altyburclyk */
        drawPath(polygon(c, 90f * (0.7f + 0.3f * a), 6, t * 360f), white(0.14f), style = Stroke(1.5f * u))
        drawPath(polygon(c, 76f * (0.7f + 0.3f * a), 6, -t * 360f), white(0.08f), style = Stroke(1f * u))

        /* orbitada: tegelek, kwadrat, ucburclyk */
        drawCircle(white(0.95f), 6f * u, around(106f, t * 360f + 20f))
        drawPath(polygon(around(122f, -t * 360f + 160f), 9f, 4, t * 1440f), white(0.9f), style = Stroke(2f * u))
        drawPath(polygon(around(92f, t * 360f + 250f), 9f, 3, -t * 1440f), white(0.75f), style = Stroke(2f * u))

        translate(top = wave(3f, 0f) * 4f * u + (1f - a) * 24f * u) {
            /* wideo kadry */
            val w = 92f * u
            val h = 124f * u
            val left = c.x - w / 2
            val top = c.y - h / 2
            val corner = CornerRadius(16f * u)
            rotate(-10f + wave(2f, 0.2f) * 3f, c) {
                drawRoundRect(white(0.25f), Offset(left, top), Size(w, h), corner, style = Stroke(1.5f * u))
            }
            drawRoundRect(Ink.copy(alpha = a), Offset(left, top), Size(w, h), corner)
            drawRoundRect(white(1f), Offset(left, top), Size(w, h), corner, style = Stroke(2.5f * u))

            /* ynsan keskini: "sahsy" wideo */
            drawCircle(white(0.9f), 11f * u, Offset(c.x, top + 34f * u), style = Stroke(2.5f * u))
            drawArc(white(0.9f), 180f, 180f, false, Offset(c.x - 22f * u, top + 50f * u),
                Size(44f * u, 36f * u), style = Stroke(2.5f * u, cap = StrokeCap.Round))

            /* wagt cyzygy: ses tolkuny we sudurgic */
            val head = (t * 3f) % 1f
            repeat(13) { i ->
                val x = left + (14f + i * 5.33f) * u
                val half = (4f + 3f * wave(6f, i * 0.17f)) * u
                val y = top + 100f * u
                drawLine(white(if (i / 12f <= head) 1f else 0.3f), Offset(x, y - half), Offset(x, y + half),
                    2.5f * u, StrokeCap.Round)
            }

            /* play duwmesi */
            val play = Offset(left + w, top + h - 22f * u)
            val pulse = (t * 6f) % 1f
            drawCircle(white(0.5f * (1f - pulse)), (19f + 15f * pulse) * u, play, style = Stroke(1.5f * u))
            drawCircle(white(1f), 19f * u, play)
            drawPath(polygon(play.copy(x = play.x + 1.5f * u), 9f, 3, 0f), Ink.copy(alpha = a))
        }

        /* ýyldyzjyklar */
        listOf(Triple(-84f, -78f, 0f), Triple(88f, -62f, 0.35f), Triple(-92f, 66f, 0.7f)).forEach { (x, y, shift) ->
            val s = (6f + 4f * wave(5f, shift)) * u
            val p = Offset(c.x + x * u, c.y + y * u)
            drawLine(white(0.9f), p.copy(x = p.x - s), p.copy(x = p.x + s), 1.8f * u, StrokeCap.Round)
            drawLine(white(0.9f), p.copy(y = p.y - s), p.copy(y = p.y + s), 1.8f * u, StrokeCap.Round)
        }
    }
}
