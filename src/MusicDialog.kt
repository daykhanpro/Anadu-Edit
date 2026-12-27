@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.anadu.edit.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.anadu.edit.mediaItem
import com.anadu.edit.data.Clip
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
import com.anadu.edit.data.Music

@Composable
fun MusicDialog(music: Music, close: () -> Unit, save: (Music?) -> Unit, onListen: () -> Unit, replace: (Music) -> Unit) {
    var m by remember(music) { mutableStateOf(music) }
    fun s(ms: Long) = "%.1f s".format(ms / 1000f)
    /* Sazy panelde dinlemek: kesilen bolek, ses we gecisler bilen */
    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(Unit) { onDispose { player.release() } }
    var listening by remember { mutableStateOf(false) }
    LaunchedEffect(listening, m.uri, m.from, m.to) {
        if (!listening) { player.pause(); return@LaunchedEffect }
        player.setMediaItem(Clip(m.uri, m.name, m.durationMs, m.from, m.to).mediaItem())
        player.prepare()
        player.play()
        while (player.playbackState != Player.STATE_ENDED && player.playerError == null) {
            player.volume = m.gain(player.currentPosition, m.to - m.from)
            delay(30)
        }
        listening = false
    }
    var sure by remember { mutableStateOf(false) }
    if (sure) AlertDialog(
        onDismissRequest = { sure = false },
        title = { Text("Saz pozulsynmy?") },
        confirmButton = { TextButton({ sure = false; save(null); close() }) { Text("Poz", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ sure = false }) { Text("Ýatyr") } })
    Sheet(
        onDismissRequest = close,
        changed = m != music,
        title = { Text("Fon sazy") },
        text = {
            Column(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.45f).dp).verticalScroll(rememberScrollState())) {
                TextButton({ if (!listening) onListen(); listening = !listening }) {
                    PlayLabel(listening, "Diňle")
                }
                FilterChip(m.loop, { m = m.copy(loop = !m.loop) }, { Text("Gaýtala") })
                Head("Kesmek")
                Text("Kesmek: ${s(m.from)} – ${s(m.to)}")
                RangeSlider(m.from.toFloat()..m.to.toFloat(), {
                    if (it.endInclusive - it.start >= 500) m = m.copy(from = it.start.toLong(), to = it.endInclusive.toLong())
                }, valueRange = 0f..m.durationMs.toFloat())
                /* "Şu wagt": diňlenýän ýerden kesýär */
                fun heard() = if (listening) m.from + player.currentPosition else -1L
                TimeStep("Başy", m.from, { heard().takeIf { it >= 0 } ?: m.from }) { m = m.copy(from = it.coerceIn(0, m.to - 500)) }
                TimeStep("Soňy", m.to, { heard().takeIf { it >= 0 } ?: m.to }) { m = m.copy(to = it.coerceIn(m.from + 500, maxOf(m.from + 500, m.durationMs))) }
                Head("Ses")
                if (!m.voice) FilterChip(m.duck, { m = m.copy(duck = !m.duck) }, { Text("Ses ýazgysynda peselsin") })
                Text("Ses derejesi: ${(m.volume * 100).toInt()}%")
                Slider(m.volume, { m = m.copy(volume = it) })
                Head("Geçişler")
                Text("Ses açylyşy: ${s(m.fadeIn)}")
                Slider(m.fadeIn.toFloat(), { m = m.copy(fadeIn = it.toLong()) }, valueRange = 0f..5000f)
                Text("Ses sönmesi: ${s(m.fadeOut)}")
                Slider(m.fadeOut.toFloat(), { m = m.copy(fadeOut = it.toLong()) }, valueRange = 0f..5000f)
                TextButton({ listening = false; replace(m) }) { Text("Başga aýdym saýla") }
            }
        },
        confirmButton = { Button({ save(m); close() }) { Text("Ýatda sakla") } },
        delete = { sure = true },
        dismissButton = { TextButton(close) { Text("Ýatyr") } })
}
