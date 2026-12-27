@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.anadu.edit.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anadu.edit.EditorViewModel
import com.anadu.edit.data.Sticker
import com.anadu.edit.stickerNames
import com.anadu.edit.drawSticker
import com.anadu.edit.emojis
import com.anadu.edit.stickerAnims
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.roundToInt

@Composable
fun StickerDialog(vm: EditorViewModel, s: Sticker, total: Long) {
    fun set(n: Sticker) { vm.sticker = n }
    Sheet(
        inline = true,
        onDismissRequest = { vm.sticker = null },
        changed = vm.current?.stickers?.find { it.id == s.id } != s,
        title = { Text(if (s.image.isNotEmpty()) "Surat" else "Stiker") },
        text = {
            Column(Modifier.heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.45f).dp).verticalScroll(rememberScrollState())) {
                if (s.image.isEmpty()) {
                Head("Görnüş")
                /* Stikerin sekili gorunyar */
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    stickerNames.indices.forEach { i ->
                        Box(Modifier.size(52.dp).background(if (s.color == 0xFF000000.toInt()) Color.Gray else Raised, RoundedCornerShape(8.dp))
                            .border(if (s.emoji.isEmpty() && s.shape == i) 3.dp else 0.dp, if (s.emoji.isEmpty() && s.shape == i) Accent else Color.Transparent, RoundedCornerShape(8.dp))
                            .clickable { set(s.copy(shape = i, emoji = "")) }, Alignment.Center) {
                            Canvas(Modifier.size(36.dp)) {
                                drawIntoCanvas {
                                    drawSticker(it.nativeCanvas, size.width.toInt(), size.height.toInt(),
                                        s.copy(shape = i, emoji = "", anim = 0, x = 0.5f, y = 0.5f, size = 0.9f))
                                }
                            }
                        }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                    emojis.forEach { e -> FilterChip(s.emoji == e, { set(s.copy(emoji = e)) }, { Text(e) }) }
                }
                if (s.emoji.isEmpty()) Swatches(colors, s.color) { set(s.copy(color = it)) }
                }
                Head("Animasiýa")
                Chips(stickerAnims, s.anim) { set(s.copy(anim = it)) }
                Head("Ýerleşiş we ölçeg")
                Text("Kese ýeri: ${(s.x * 100).roundToInt()}%"); Slider(s.x, { set(s.copy(x = it)) })
                Text("Dik ýeri: ${(s.y * 100).roundToInt()}%"); Slider(s.y, { set(s.copy(y = it)) })
                Text("Ölçegi: ${(s.size * 100).roundToInt()}%"); Slider(s.size, { set(s.copy(size = it)) }, valueRange = 0.08f..1f)
                Head("Wagt")
                Text("Wagty: %.1f – %.1f s".format(s.start / 1000f, s.end / 1000f))
                RangeSlider(s.start.toFloat()..s.end.toFloat(), {
                    if (it.endInclusive - it.start >= 200) set(s.copy(start = it.start.toLong(), end = it.endInclusive.toLong()))
                }, valueRange = 0f..maxOf(total, s.end).toFloat())
                TimeStep("Başy", s.start, vm::now) { set(s.copy(start = it.coerceIn(0, s.end - 200))) }
                TimeStep("Soňy", s.end, vm::now) { set(s.copy(end = it.coerceIn(s.start + 200, maxOf(total, s.end)))) }
            }
        },
        confirmButton = { Button({ vm.saveSticker(s); vm.sticker = null }) { Text("Ýatda sakla") } },
        delete = if (vm.current?.stickers?.any { it.id == s.id } == true) { { vm.deleteSticker(s.id); vm.sticker = null } } else null,
        dismissButton = { TextButton({ vm.sticker = null }) { Text("Ýatyr") } })
}
