@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.anadu.edit.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anadu.edit.EditorViewModel
import com.anadu.edit.data.Sticker
import com.anadu.edit.stickerNames
import com.anadu.edit.drawSticker
import com.anadu.edit.stickerAnims
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.roundToInt

private val groups = listOf(listOf(5, 6, 7, 8, 9), listOf(10, 11, 12, 13, 14), listOf(1, 0, 15, 16, 3, 4, 2))
/* Her nyşana laýyk başlangyç animasiýa */
private fun motion(shape: Int) = when (shape) { 0, 4 -> 2; 1, 6, 8, 10 -> 1; 3, 5, 11 -> 3; 12, 14 -> 4; else -> 0 }

@Composable
fun StickerDialog(vm: EditorViewModel, s: Sticker, total: Long) {
    fun set(n: Sticker) { vm.sticker = n }
    var tab by remember { mutableIntStateOf(groups.indexOfFirst { s.shape in it }.coerceAtLeast(0)) }
    var clock by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(50); clock += 50 } }
    Sheet(
        inline = true,
        compact = true,
        onDismissRequest = { vm.sticker = null },
        changed = vm.current?.stickers?.find { it.id == s.id } != s,
        title = { Text(if (s.image.isNotEmpty()) "Surat" else "Stiker", Modifier.padding(start = 4.dp)) },
        text = {
            Column(Modifier.heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.35f).dp)
                .verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                if (s.image.isEmpty()) {
                    TabRow(selectedTabIndex = tab, containerColor = Panel) {
                        listOf("Wideo", "Sosial", "Bezeg").forEachIndexed { i, n -> Tab(tab == i, { tab = i }, text = { Text(n) }) }
                    }
                    groups[tab].chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { i ->
                                val on = s.emoji.isEmpty() && s.shape == i
                                Column(Modifier.weight(1f).clickable { set(s.copy(shape = i, emoji = "", anim = motion(i))) },
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    Canvas(Modifier.size(56.dp).background(if (s.color == 0xFF000000.toInt()) Color.Gray else Raised, RoundedCornerShape(8.dp))
                                        .border(2.dp, if (on) Accent else Color.Transparent, RoundedCornerShape(8.dp))) {
                                        drawIntoCanvas {
                                            drawSticker(it.nativeCanvas, size.width.toInt(), size.height.toInt(),
                                                s.copy(shape = i, emoji = "", anim = motion(i), x = 0.5f, y = 0.5f, size = 0.6f, start = 0L), clock)
                                        }
                                    }
                                    Text(stickerNames[i], maxLines = 1, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (s.shape == 10) OutlinedTextField(s.label, { set(s.copy(label = it.take(30))) }, Modifier.fillMaxWidth(),
                        singleLine = true, placeholder = { Text("Adyňyz ýa linkiňiz") })
                    Swatches(colors, s.color) { set(s.copy(color = it)) }
                }
                Chips(stickerAnims, s.anim) { set(s.copy(anim = it)) }
                Chips(rates.map { "${it}x".replace(".0x", "x") }, rates.indexOf(s.animSpeed)) { set(s.copy(animSpeed = rates[it])) }
            }
        },
        confirmButton = {
            IconButton({ vm.saveSticker(s); vm.sticker = null }) {
                Icon(androidx.compose.material.icons.Icons.Default.Check, "Ýatda sakla", tint = Accent)
            }
        })
}
