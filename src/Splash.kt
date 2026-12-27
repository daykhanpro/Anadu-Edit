package com.anadu.edit.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* Ana-Du Edit: halka cyzylyar, ucburclyk ulalyar, harplar bir-birden cykyar */
@Composable
fun Splash(skip: () -> Unit) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(1600, easing = LinearEasing)) }
    fun part(from: Float, to: Float) = FastOutSlowInEasing.transform(((t.value - from) / (to - from)).coerceIn(0f, 1f))
    Column(Modifier.fillMaxSize().background(Ink)
        .clickable(remember { MutableInteractionSource() }, null, onClick = skip), Arrangement.Center, Alignment.CenterHorizontally) {
        Canvas(Modifier.size(132.dp)) {
            val w = 6.dp.toPx()
            drawArc(Color.White, -90f, 360f * part(0f, 0.55f), false,
                topLeft = Offset(w / 2, w / 2),
                size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                style = Stroke(w, cap = StrokeCap.Round))
            val play = Path().apply {
                moveTo(size.width * 0.39f, size.height * 0.30f)
                lineTo(size.width * 0.73f, size.height * 0.50f)
                lineTo(size.width * 0.39f, size.height * 0.70f)
                close()
            }
            scale(part(0.3f, 0.65f)) { drawPath(play, Color.White) }
        }
        Spacer(Modifier.height(24.dp))
        Row {
            "Ana-Du Edit".forEachIndexed { i, letter ->
                val a = part(0.4f + i * 0.035f, 0.6f + i * 0.035f)
                Text(letter.toString(), Modifier.offset(y = (14 * (1f - a)).dp),
                    color = Color.White.copy(alpha = a), fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
