@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.anadu.edit.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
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
fun MusicDialog(music: Music, close: () -> Unit, save: (Music?) -> Unit, onListen: () -> Unit, quiet: Boolean, setQuiet: (Boolean) -> Unit) {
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
    var loud by remember { mutableFloatStateOf(if (music.volume > 0f) music.volume else 0.8f) }
    Sheet(
        onDismissRequest = close,
        compact = true,
        changed = m != music,
        title = { Text(m.name, maxLines = 1) },
        text = {
            Column(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.45f).dp).verticalScroll(rememberScrollState()),
                Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ if (!listening) onListen(); listening = !listening }) {
                        Icon(if (listening) Icons.Default.Pause else Icons.Default.PlayArrow, "Diňle", tint = Accent)
                    }
                    Text("${s(m.from)} – ${s(m.to)}")
                }
                /* Tolkunyň üstünde iki gyradan kesmek */
                Box(Modifier.fillMaxWidth().height(64.dp).background(Raised, RoundedCornerShape(8.dp)), Alignment.Center) {
                    Wave(m.copy(from = 0, to = m.durationMs), m.durationMs)
                    RangeSlider(m.from.toFloat()..m.to.toFloat(), {
                        if (it.endInclusive - it.start >= 500) m = m.copy(from = it.start.toLong(), to = it.endInclusive.toLong())
                    }, valueRange = 0f..m.durationMs.toFloat())
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ if (m.volume > 0f) { loud = m.volume; m = m.copy(volume = 0f) } else m = m.copy(volume = loud) }) {
                        Icon(if (m.volume == 0f) Icons.Default.VolumeOff else Icons.Default.VolumeUp, "Sessiz")
                    }
                    Slider(m.volume, { m = m.copy(volume = it) }, Modifier.weight(1f))
                    Text("${(m.volume * 100).toInt()}%", Modifier.padding(start = 8.dp))
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
                    FilterChip(m.fadeIn > 0, { m = m.copy(fadeIn = if (m.fadeIn > 0) 0 else 1000) }, { Text("Açylyş") })
                    FilterChip(m.fadeOut > 0, { m = m.copy(fadeOut = if (m.fadeOut > 0) 0 else 1000) }, { Text("Sönme") })
                    FilterChip(m.loop, { m = m.copy(loop = !m.loop) }, { Text("Gaýtala") })
                }
                FilterChip(quiet, { setQuiet(!quiet) }, { Text("Wideonyň sesini peselt") })
                if (!m.voice) FilterChip(m.duck, { m = m.copy(duck = !m.duck) }, { Text("Ses ýazgysynda peselsin") })
            }
        },
        confirmButton = { IconButton({ save(m); close() }) { Icon(Icons.Default.Check, "Ýatda sakla", tint = Accent) } },
        delete = { sure = true })
}
