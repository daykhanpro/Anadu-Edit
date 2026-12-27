package com.anadu.edit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Movie
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.anadu.edit.data.Clip
import com.anadu.edit.data.Project
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

private val speeds = listOf(0.25f, 0.5f, 1f, 1.5f, 2f, 4f)

@Composable
fun ClipDialog(clip: Clip, number: String, page: Int, live: (Clip) -> Unit, playing: Boolean, play: () -> Unit, close: () -> Unit, saveAll: (Clip) -> Unit, save: (Clip) -> Unit) {
    var c by remember { mutableStateOf(clip) }
    val initial = remember { clip }
    SideEffect { live(c) }
    /* Sessiz edilmezden onki ses derejesi */
    var loud by remember { mutableFloatStateOf(if (clip.volume > 0f) clip.volume else 1f) }
    /* Su sahypanyn baslangyc bahalary */
    val reset = when (page) {
        0 -> c.copy(volume = 1f, fadeIn = 0, fadeOut = 0)
        1 -> c.copy(speed = 1f)
        else -> c.copy(rotation = 0, mirror = false, zoom = 1f, panX = 0f, panY = 0f)
    }
    /* Panel ekranyn beyikligine gora ulalyar */
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.45f).dp
    Sheet(
        /* aynasyz: preview-a degip oynadyp bolyar */
        inline = true,
        onDismissRequest = close,
        changed = c != initial,
        title = { Text(listOf("Ses", "Tizlik", "Öwürmek we ulaltma")[page] + " · " + number) },
        text = {
            Column(Modifier.heightIn(max = maxHeight).verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    TextButton(play) { PlayLabel(playing, "Synap gör") }
                    if (!c.isImage || page == 2) TextButton({ c = reset }, enabled = c != reset) { Text("Asyl halyna") }
                }
                if (c.isImage && page < 2) Text("Surat üçin elyeterli däl")
                if (!c.isImage && page == 0) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (c.volume == 0f) "Ses: öçük" else "Ses: ${(c.volume * 100).toInt()}%", Modifier.weight(1f))
                        FilterChip(c.volume == 0f, {
                            if (c.volume > 0f) { loud = c.volume; c = c.copy(volume = 0f) }
                            else c = c.copy(volume = loud)
                        }, { Text("Sessiz") })
                    }
                    Slider(c.volume, { c = c.copy(volume = it) })
                    Text("Ses açylyşy: %.1f s".format(c.fadeIn / 1000f))
                    Slider(c.fadeIn.toFloat(), { c = c.copy(fadeIn = it.toLong()) }, valueRange = 0f..3000f)
                    Text("Ses sönmesi: %.1f s".format(c.fadeOut / 1000f))
                    Slider(c.fadeOut.toFloat(), { c = c.copy(fadeOut = it.toLong()) }, valueRange = 0f..3000f)
                }
                if (!c.isImage && page == 1) {
                    Text("Tizlik: %.2fx".format(c.speed))
                    /* logarifmik: 0.25–1x slayderin yarysyny tutyar */
                    Slider(log2(c.speed), { c = c.copy(speed = (2f.pow(it) * 20).roundToInt() / 20f) }, valueRange = -2f..2f)
                    Chips(speeds.map { "${it}x" }, speeds.indexOf(c.speed)) { c = c.copy(speed = speeds[it]) }
                }
                if (page == 2) {
                Row {
                    TextButton({ c = c.copy(rotation = (c.rotation + 90) % 360) }) { Text("90° aýla") }
                    Text("Häzir: ${c.rotation}°", Modifier.align(Alignment.CenterVertically).padding(end = 8.dp))
                    FilterChip(c.mirror, { c = c.copy(mirror = !c.mirror) }, { Text("Aýna") })
                }
                Text("Ulaltma: %.1fx".format(c.zoom))
                Slider(c.zoom, { c = c.copy(zoom = it) }, valueRange = 1f..3f)
                Text("Kese ýeri")
                Slider(c.panX, { c = c.copy(panX = it) }, enabled = c.zoom > 1f, valueRange = -1f..1f)
                Text("Dik ýeri")
                Slider(c.panY, { c = c.copy(panY = it) }, enabled = c.zoom > 1f, valueRange = -1f..1f)
                }
                if (!c.isImage && page < 2) TextButton({ saveAll(c); close() }) { Text("Hemme kliplere goý we ýap") }
            }
        },
        confirmButton = { Button({ save(c); close() }) { Text("Ýatda sakla") } },
        dismissButton = { TextButton(close) { Text("Ýatyr") } })
}

@Composable
fun FormatDialog(p: Project, close: () -> Unit, cancel: () -> Unit, set: (Int, Boolean) -> Unit) {
    /* Panel acylandaky format */
    val start = remember { p.format to p.fill }
    Sheet(
    onDismissRequest = cancel,
    changed = start != (p.format to p.fill),
    title = { Text("Wideo ölçegi") },
    text = {
        Column {
            Head("Nirede paýlaşjak?")
            FormatCards(p.format) { set(it, p.fill) }
            Head("Wideonyň ýerleşişi")
            Chips(listOf("Sygdyr (gara fon)", "Doldur (kes)"), if (p.fill) 1 else 0) { set(p.format, it == 1) }
        }
    },
    confirmButton = { TextButton(close) { Text("Bolýar") } },
    dismissButton = { TextButton(cancel) { Text("Ýatyr") } })
}

/* id proýektde saklanýar (videoSize bilen deň), ratio = 0: wideonyň öz ölçegi */
private class Frame(val id: Int, val name: String, val label: String, val ratio: Float)
private val frames = listOf(
    Frame(1, "TikTok · Reels", "9:16", 9f / 16),
    Frame(2, "YouTube", "16:9", 16f / 9),
    Frame(4, "Instagram post", "4:5", 4f / 5),
    Frame(3, "Instagram kwadrat", "1:1", 1f),
    Frame(5, "Instagram profil", "3:4", 3f / 4),
    Frame(0, "Original", "öz ölçegi", 0f)
)

/* Her formatyň kiçi ekran görnüşi, ady we gatnaşygy */
@Composable
private fun FormatCards(selected: Int, onSelect: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        frames.forEach { f ->
            val on = f.id == selected
            val color = if (on) Accent else Color(0xFF9A9AA2)
            Column(Modifier.width(84.dp).clip(RoundedCornerShape(10.dp)).background(Raised)
                .border(1.5.dp, if (on) Accent else Color.Transparent, RoundedCornerShape(10.dp))
                .selectable(on) { onSelect(f.id) }.padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(56.dp), Alignment.Center) {
                    val r = if (f.ratio > 0) f.ratio else 1f
                    val w = if (r >= 1) 56.dp else 56.dp * r
                    val h = if (r >= 1) 56.dp / r else 56.dp
                    Box(Modifier.size(w, h).background(Color.Black, RoundedCornerShape(4.dp))
                        .border(1.5.dp, color, RoundedCornerShape(4.dp)), Alignment.Center) {
                        Icon(if (f.ratio > 0) Icons.Default.PlayArrow else Icons.Default.Movie, null,
                            Modifier.size(16.dp), tint = color)
                    }
                }
                Text(f.name, Modifier.padding(top = 6.dp).height(30.dp), color = Color.White, maxLines = 2,
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall.copy(lineHeight = 14.sp))
                Text(f.label, color = color, style = MaterialTheme.typography.labelSmall)
            }
        }
    }

/* Oýnat/saklat düwmesiniň içi */
@Composable
internal fun PlayLabel(playing: Boolean, idle: String) {
    Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null)
    Text(if (playing) "  Saklat" else "  $idle")
}

/* Panelde toparyň ady */
@Composable
internal fun Head(name: String) =
    Text(name, Modifier.padding(top = 8.dp), color = Accent, style = MaterialTheme.typography.titleSmall)
