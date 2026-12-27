@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.anadu.edit.ui

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore.Audio.Media
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class Song(val uri: Uri, val name: String, val ms: Long, val folder: String)

private fun songs(context: Context): List<Song> = try {
    val list = mutableListOf<Song>()
    context.contentResolver.query(Media.EXTERNAL_CONTENT_URI,
        arrayOf(Media._ID, Media.DISPLAY_NAME, Media.DURATION, Media.RELATIVE_PATH),
        "${Media.DURATION} > 1000", null, "${Media.DATE_ADDED} DESC")?.use {
        while (it.moveToNext()) list += Song(ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, it.getLong(0)),
            it.getString(1) ?: "Aýdym", it.getLong(2), it.getString(3)?.trimEnd('/').orEmpty())
    }
    list
} catch (e: Exception) { emptyList() }

/* Telefondaky aýdymlar: gözleg, papkalar, soňkular */
@Composable
fun MusicPicker(close: () -> Unit, files: () -> Unit, pick: (Uri) -> Unit) {
    val context = LocalContext.current
    val permission = if (android.os.Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
    var allowed by remember { mutableStateOf(context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { allowed = it }
    LaunchedEffect(Unit) { if (!allowed) ask.launch(permission) }
    val all by produceState<List<Song>?>(null, allowed) {
        value = if (allowed) withContext(Dispatchers.IO) { songs(context) } else emptyList()
    }
    val prefs = context.getSharedPreferences("ui", Context.MODE_PRIVATE)
    val recent = remember { prefs.getString("recentMusic", "").orEmpty().split('\n') }
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) }
    var folder by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<Uri?>(null) }
    val player = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(Unit) { onDispose { player.release() } }

    Sheet(
        onDismissRequest = close,
        compact = true,
        confirmButton = {},
        title = {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Aýdym gözle") })
        },
        text = {
            TabRow(selectedTabIndex = tab, containerColor = Panel) {
                listOf("Hemmesi", "Papkalar", "Soňky").forEachIndexed { i, n ->
                    Tab(tab == i, { tab = i; folder = null }, text = { Text(n) })
                }
            }
            val found = all.orEmpty().filter { it.name.contains(query.trim(), true) }
            val shown = when {
                tab == 2 -> recent.mapNotNull { u -> found.find { it.uri.toString() == u } }
                tab == 1 && query.isBlank() -> found.filter { it.folder == folder }
                else -> found
            }
            LazyColumn(Modifier.fillMaxWidth().height((LocalConfiguration.current.screenHeightDp * 0.45f).dp)) {
                if (!allowed) item { TextButton({ ask.launch(permission) }) { Text("Aýdymlara rugsat ber") } }
                else if (all == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                if (tab == 1 && query.isBlank()) {
                    if (folder == null) items(found.groupBy { it.folder }.toList()) { (name, list) ->
                        ListItem(headlineContent = { Text(name.substringAfterLast('/').ifBlank { "Beýleki" }) },
                            supportingContent = { Text("${list.size} aýdym") },
                            leadingContent = { Icon(Icons.Default.Folder, null, tint = Accent) },
                            modifier = Modifier.clickable { folder = name })
                    } else item { TextButton({ folder = null }) { Text("‹ Papkalar") } }
                }
                items(shown) { s ->
                    ListItem(
                        headlineContent = { Text(s.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text("%d:%02d".format(s.ms / 60000, s.ms / 1000 % 60)) },
                        leadingContent = {
                            IconButton({
                                if (playing == s.uri) { player.pause(); playing = null }
                                else { player.setMediaItem(MediaItem.fromUri(s.uri)); player.prepare(); player.play(); playing = s.uri }
                            }) { Icon(if (playing == s.uri) Icons.Default.Pause else Icons.Default.PlayArrow, "Diňle") }
                        },
                        trailingContent = {
                            IconButton({
                                val list = (listOf(s.uri.toString()) + recent).filter { it.isNotEmpty() }.distinct().take(10)
                                prefs.edit().putString("recentMusic", list.joinToString("\n")).apply()
                                pick(s.uri); close()
                            }) { Icon(Icons.Default.Add, "Goş", tint = Accent) }
                        })
                }
            }
            TextButton({ close(); files() }, Modifier.fillMaxWidth()) { Text("Faýllardan saýla") }
        })
}
