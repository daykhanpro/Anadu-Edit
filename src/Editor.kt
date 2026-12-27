@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.anadu.edit.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.rememberScrollState
import com.anadu.edit.data.Sticker
import com.anadu.edit.stickerNames
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import android.content.res.Configuration
import android.app.Activity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.anadu.edit.EditorViewModel
import com.anadu.edit.data.Project
import com.anadu.edit.data.TextItem
import kotlinx.coroutines.delay
import java.util.Locale

private fun time(ms: Long) = String.format(Locale.US, "%d:%04.1f", ms / 60000, ms % 60000 / 1000.0)

@Composable
private fun Tool(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) =
    IconButton(onClick, Modifier.size(48.dp), enabled = enabled) { Icon(icon, label, Modifier.size(22.dp)) }

@Composable
private fun Action(icon: ImageVector, label: String, enabled: Boolean = true, modifier: Modifier = Modifier.width(62.dp), tint: Color = Color.Unspecified, onClick: () -> Unit) =
    Column(modifier.clickable(enabled = enabled, onClick = onClick).heightIn(min = 48.dp)
        .alpha(if (enabled) 1f else 0.35f), Arrangement.Center, Alignment.CenterHorizontally) {
        val c = if (tint == Color.Unspecified) Accent else tint
        Icon(icon, null, Modifier.size(22.dp), tint = c)
        Text(label, maxLines = 1, color = c, style = MaterialTheme.typography.labelSmall)
    }

@Composable
fun Editor(vm: EditorViewModel, project: Project) {
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia()) { if (it.isNotEmpty()) vm.import(it) }
    var zoom by rememberSaveable { mutableFloatStateOf(24f) }
    var current by remember { mutableIntStateOf(0) }
    var position by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(project.clips) {
        while (true) {
            current = vm.player.currentMediaItemIndex
            playing = vm.player.isPlaying
            position = (vm.player.currentPosition / (project.clips.getOrNull(current)?.speed ?: 1f)).toLong()
            delay(33)
        }
    }
    var renaming by rememberSaveable { mutableStateOf(false) }
    if (renaming) NameDialog("Adyny üýtget", project.name, { renaming = false }) { vm.rename(project.id, it) }
    var exporting by rememberSaveable { mutableStateOf(false) }
    if (exporting) ExportDialog(project) { exporting = false }
    var sound by rememberSaveable { mutableStateOf(false) }
    var musicAt by rememberSaveable { mutableLongStateOf(0L) }
    var replaceId by rememberSaveable { mutableLongStateOf(0L) }
    val musicPicker = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) {
        if (it != null) vm.importMusic(it, replaceId.takeIf { id -> id != 0L }, musicAt)
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var recordAt by rememberSaveable { mutableLongStateOf(0L) }
    val microphone = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
        if (it) vm.startRecording(recordAt) else vm.message = "Mikrofon rugsady berilmedi"
    }
    val picturePicker = rememberLauncherForActivityResult(PickVisualMedia()) {
        if (it != null) vm.importPicture(it, recordAt)
    }
    var picking by rememberSaveable { mutableStateOf(false) }
    if (picking) MusicPicker({ picking = false }, { musicPicker.launch(arrayOf("audio/*", "video/*")) }) {
        vm.importMusic(it, replaceId.takeIf { id -> id != 0L }, musicAt)
    }
    fun pickMusic(replace: Long = 0L) { replaceId = replace; musicAt = vm.now(); vm.player.pause(); picking = true }
    val selMusic = project.musics.find { it.id == vm.selected }
    if (sound) selMusic?.let { m ->
        MusicDialog(m, { sound = false }, { vm.setMusic(m.id, it) }, { vm.player.pause() },
            project.clips.any { !it.isImage } && project.clips.all { it.isImage || it.volume <= 0.3f }, vm::quietVideo)
    }
    var transitionFor by rememberSaveable { mutableIntStateOf(-1) }
    project.clips.getOrNull(transitionFor)?.let { c ->
        var length by remember(transitionFor, c.transitionMs) { mutableFloatStateOf(c.transitionMs.toFloat()) }
        val close = { vm.player.pause(); transitionFor = -1 }
        val cancel = { vm.cancelChange(); close() }
        val start = remember(transitionFor) { project.clips.map { it.transition to it.transitionMs } }
        Sheet(
            onDismissRequest = cancel,
            changed = start != project.clips.map { it.transition to it.transitionMs },
            title = { Text("Klipden soňky geçiş") },
            text = {
                Column {
                    Chips(listOf("Ýok", "Gara", "Ak", "Perde"), c.transition) { vm.setTransition(transitionFor, it, c.transitionMs) }
                    if (c.transition != 0) {
                        Text("Dowamlylygy: %.1f s".format(length / 1000f))
                        Slider(length, { length = it }, valueRange = 200f..2000f,
                            onValueChangeFinished = { vm.setTransition(transitionFor, c.transition, length.toLong()) })
                        TextButton({ if (playing) vm.player.pause() else vm.playTransition(transitionFor) }) {
                            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null)
                            Text(if (playing) "  Saklat" else "  Synap gör")
                        }
                    }
                    TextButton({ vm.setTransition(transitionFor, c.transition, c.transitionMs, all = true) }) { Text("Hemme kliplere goý") }
                }
            },
            confirmButton = { TextButton(close) { Text("Bolýar") } },
            dismissButton = { TextButton(cancel) { Text("Ýatyr") } })
    }
    var settings by rememberSaveable { mutableIntStateOf(-1) }
    var settingsClip by rememberSaveable { mutableIntStateOf(0) }
    var format by rememberSaveable { mutableStateOf(false) }
    if (format) FormatDialog(project, { format = false }, { vm.cancelChange(); format = false }, vm::setFormat)
    var full by rememberSaveable { mutableStateOf(false) }
    BackHandler { if (full) full = false else vm.open(null) }
    BackHandler(vm.recording) { vm.stopRecording() }
    /* Timeline-da klipe basylanda "Klip" bölümi açylýar */
    LaunchedEffect(vm.clipTap) { if (vm.clipTap > 0) tab = 1 }
    /* Doly ekran: sistema zolaklary we dolandyrys gizlenyar */
    var shown by remember { mutableStateOf(true) }
    val view = LocalView.current
    DisposableEffect(full) {
        val bars = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        if (full) {
            bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    LaunchedEffect(full, shown, playing) {
        if (!full) shown = true
        else if (shown && playing) { delay(3000); shown = false }
    }
    val tap by rememberUpdatedState<() -> Unit> {
        if (full) shown = !shown
        else {
            val p = vm.player
            if (p.isPlaying) p.pause() else {
                if (p.playbackState == androidx.media3.common.Player.STATE_ENDED) p.seekTo(0, 0)
                p.play()
            }
        }
    }
    if (settings >= 0) project.clips.getOrNull(settingsClip)?.let { c ->
        val index = settingsClip
        /* Synag beyleki klipe gecmeyar */
        LaunchedEffect(current) { if (current != index) { vm.player.pause(); vm.select(index) } }
        ClipDialog(c, "Klip ${index + 1}/${project.clips.size}", settings, { vm.clipDraft = it }, playing,
            {
                val p = vm.player
                if (p.isPlaying) p.pause() else {
                    if (p.playbackState == androidx.media3.common.Player.STATE_ENDED) p.seekTo(index, 0)
                    p.play()
                }
            },
            { settings = -1; vm.clipDraft = null; vm.player.pause() },
            { vm.updateAll(it, settings) }) { vm.updateClip(index, it) }
    }
    vm.sticker?.let { StickerDialog(vm, it, project.clips.sumOf { c -> c.lengthMs }) }
    vm.draft?.let { TextDialog(vm, it, project.clips.sumOf { c -> c.lengthMs }) }
    val editing = vm.draft != null || vm.sticker != null || settings >= 0
    val clip = project.clips.getOrNull(current)?.takeIf { it.durationMs > 0 }
    val before = project.clips.take(current).sumOf { it.lengthMs }
    Column(Modifier.fillMaxSize().background(Ink).systemBarsPadding()) {
        if (!full && !editing) Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Tool(Icons.AutoMirrored.Filled.ArrowBack, "Yza") { vm.open(null) }
            /* Ada basylsa uytgedilyar */
            Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable { renaming = true }.padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(project.name, Modifier.weight(1f, fill = false), maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Icon(Icons.Default.Edit, "Adyny üýtget", Modifier.padding(start = 4.dp).size(16.dp))
            }
            Button({ vm.stopRecording(); vm.player.pause(); exporting = true }, Modifier.height(48.dp).padding(end = 8.dp),
                enabled = clip != null, shape = RoundedCornerShape(6.dp),
                contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Eksport") }
        }
        if (clip == null) {
            Column(Modifier.fillMaxWidth().weight(1f), Arrangement.Center, Alignment.CenterHorizontally) {
                Text("Başlamak üçin wideo ýa surat goşuň", Modifier.padding(16.dp),
                    style = MaterialTheme.typography.titleMedium)
                Button({ picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageAndVideo)) }, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Default.Add, null); Text("  Wideo ýa surat goş")
                }
                if (vm.canUndo) TextButton({ vm.undo() }) {
                    Icon(Icons.AutoMirrored.Filled.Undo, null); Text("  Yza gaýtar")
                }
            }
            return@Column
        }
        /* Preview ýerini üýtgedende täzeden döredilmeýär */
        val latest by rememberUpdatedState(project)
        val preview = remember { movableContentOf<Modifier> { Preview(vm, latest, it) { tap() } } }
        val controls: @Composable () -> Unit = controls@{
            if (sheetHeight > 0 || editing) {
                val density = LocalDensity.current
                val covered = sheetHeight - WindowInsets.navigationBars.getBottom(density)
                Spacer(Modifier.height(with(density) { covered.coerceAtLeast(0).toDp() }))
                return@controls
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${time(before + position)} / ${time(project.clips.sumOf { it.lengthMs })}",
                    Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                Tool(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Oýnat") {
                    val p = vm.player
                    if (p.isPlaying) p.pause() else {
                        if (p.playbackState == androidx.media3.common.Player.STATE_ENDED) p.seekTo(0, 0)
                        p.play()
                    }
                }
                Row(Modifier.weight(1f), Arrangement.End) {
                    Tool(Icons.AutoMirrored.Filled.Undo, "Yza gaýtar", vm.canUndo) { vm.undo() }
                    Tool(Icons.AutoMirrored.Filled.Redo, "Öňe gaýtar", vm.canRedo) { vm.redo() }
                    Tool(if (full) Icons.Default.FullscreenExit else Icons.Default.Fullscreen, "Doly ekran") { full = !full }
                }
            }
            if (full) {
                val total = project.clips.sumOf { it.lengthMs }
                var drag by remember { mutableStateOf<Float?>(null) }
                Slider(drag ?: (before + position).toFloat().coerceIn(0f, total.toFloat()), { value ->
                    drag = value
                    vm.player.pause()
                    var begin = 0L
                    for ((i, c) in project.clips.withIndex()) {
                        if (value < begin + c.lengthMs || i == project.clips.lastIndex) {
                            vm.select(i, ((value.toLong() - begin).coerceIn(0, c.lengthMs) * c.speed).toLong())
                            break
                        }
                        begin += c.lengthMs
                    }
                }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    valueRange = 0f..total.toFloat(), onValueChangeFinished = { drag = null })
                return@controls
            }
            Timeline(vm, project, zoom, current, before + position, { pickMusic() }, { vm.beginChange(); transitionFor = it },
                { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageAndVideo)) }, playing) { zoom = it }
            val selText = project.texts.find { it.id == vm.selected }
            val selSticker = project.stickers.find { it.id == vm.selected }
            /* Gurallaryn hemme gornusi ucin birmenzes beyiklik: preview bokenok */
            Box(Modifier.fillMaxWidth().heightIn(min = 96.dp), Alignment.Center) {
                if (vm.recording) {
                    /* Kiçi panel: wideo açyk görünýär */
                    var seconds by remember { mutableIntStateOf(0) }
                    LaunchedEffect(Unit) {
                        val begin = android.os.SystemClock.elapsedRealtime()
                        while (true) {
                            seconds = ((android.os.SystemClock.elapsedRealtime() - begin) / 1000).toInt()
                            delay(200)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("● Ses ýazylýar  %d:%02d".format(seconds / 60, seconds % 60), Modifier.weight(1f),
                            color = Color(0xFFFF6B6B))
                        Button({ vm.stopRecording() }) { Text("Togtat") }
                    }
                } else if (selMusic != null) Row(Modifier.fillMaxWidth()) {
                    Action(Icons.AutoMirrored.Filled.ArrowBack, "Yza", modifier = Modifier.weight(1f)) { vm.selected = null }
                    Action(Icons.Default.Tune, "Sazla", modifier = Modifier.weight(1f)) { sound = true }
                    Action(Icons.Default.Repeat, if (selMusic.loop) "Gaýtala ✓" else "Gaýtala", modifier = Modifier.weight(1f)) {
                        vm.setMusic(selMusic.id, selMusic.copy(loop = !selMusic.loop))
                    }
                    Action(Icons.Default.SwapHoriz, "Çalyş", modifier = Modifier.weight(1f)) { vm.keepSound = null; pickMusic(selMusic.id) }
                    Action(Icons.Default.Delete, "Poz", modifier = Modifier.weight(1f), tint = Color(0xFFFF6B6B)) { vm.setMusic(selMusic.id, null); vm.selected = null }
                } else if (selText != null || selSticker != null) Row(Modifier.fillMaxWidth()) {
                    Action(Icons.AutoMirrored.Filled.ArrowBack, "Yza", modifier = Modifier.weight(1f)) { vm.selected = null }
                    Action(Icons.Default.Edit, "Üýtget", modifier = Modifier.weight(1f)) { if (selText != null) vm.draft = selText else vm.sticker = selSticker }
                    Action(Icons.Default.ContentCopy, "Nusgala", modifier = Modifier.weight(1f)) {
                        val id = System.currentTimeMillis()
                        selText?.let { vm.saveText(it.copy(id = id, y = (it.y - 0.1f).coerceAtLeast(0.05f))) }
                        selSticker?.let { vm.saveSticker(it.copy(id = id, x = (it.x + 0.1f).coerceAtMost(1f))) }
                        vm.selected = id
                    }
                    Action(Icons.Default.Delete, "Poz", modifier = Modifier.weight(1f), tint = Color(0xFFFF6B6B)) {
                        selText?.let { vm.deleteText(it.id) }
                        selSticker?.let { vm.deleteSticker(it.id) }
                        vm.selected = null
                    }
                } else Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    /* Iki bölüm: täze zat goşmak we saýlanan klip */
                    Row(Modifier.fillMaxWidth(), Arrangement.Center) {
                        listOf("Goşmak", "Klip").forEachIndexed { i, name ->
                            Box(Modifier.weight(1f).height(48.dp).padding(horizontal = 4.dp, vertical = 4.dp)
                                .background(if (tab == i) Color(0xFF232327) else Color.Transparent, RoundedCornerShape(8.dp))
                                .clickable { tab = i }, Alignment.Center) {
                                Text(name, color = if (tab == i) Accent else Color(0xFF9A9AA2),
                                    style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                    /* 11: öçük düwmeleriň sebäbi */
                    if (tab == 1 && project.clips.getOrNull(current)?.isImage == true)
                        Text("Surat klipinde ses we tizlik ýok", Modifier.align(Alignment.CenterHorizontally),
                            color = Color(0xFF9A9AA2), style = MaterialTheme.typography.labelSmall)
                    /* Bir hatar, gapdala süýşýär; galan düwmeleri owal ‹ › belgisi görkezýär */
                    key(tab) {
                    val bar = rememberScrollState()
                    val scope = rememberCoroutineScope()
                    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(bar), Arrangement.spacedBy(6.dp)) {
                        val item = Modifier.width(68.dp).clip(RoundedCornerShape(10.dp)).background(Raised).heightIn(min = 52.dp)
                        val video = project.clips.getOrNull(current)?.isImage != true
                        if (tab == 0) {
                            Action(Icons.Default.AspectRatio, "Ölçeg", modifier = item) { vm.beginChange(); format = true }
                            Action(Icons.Default.TextFields, "Tekst", modifier = item) {
                                val at = before + position
                                vm.draft = TextItem(System.currentTimeMillis(), "", at, at + 3000)
                            }
                            Action(Icons.Default.MusicNote, "Saz", modifier = item) { pickMusic() }
                            Action(Icons.Default.Mic, "Ýazgy", modifier = item) {
                                recordAt = before + position
                                vm.player.pause()
                                microphone.launch(android.Manifest.permission.RECORD_AUDIO)
                            }
                            Action(Icons.Default.Image, "Logo goş", modifier = item) {
                                recordAt = before + position
                                vm.player.pause()
                                picturePicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                            }
                            Action(Icons.Default.Star, "Stiker", modifier = item) {
                                val at = before + position
                                vm.sticker = Sticker(System.currentTimeMillis(), 0, at, at + 3000)
                            }
                        } else {
                            Action(Icons.Default.ContentCut, "Böl", modifier = item) { vm.split() }
                            Action(Icons.Default.VolumeUp, "Ses", video, modifier = item) { vm.player.pause(); settingsClip = current; settings = 0 }
                            Action(Icons.Default.Speed, "Tizlik", video, modifier = item) { vm.player.pause(); settingsClip = current; settings = 1 }
                            Action(Icons.Default.CropRotate, "Öwür", modifier = item) { vm.player.pause(); settingsClip = current; settings = 2 }
                            Action(Icons.Default.Animation, "Geçiş", current < project.clips.lastIndex, modifier = item) { vm.beginChange(); transitionFor = current }
                            Action(Icons.Default.ContentCopy, "Nusgala", modifier = item) { vm.duplicate(current) }
                            Action(Icons.Default.Delete, "Poz", modifier = item, tint = Color(0xFFFF6B6B)) { vm.removeClip(current) }
                            Action(Icons.Default.VolumeOff, if (project.muted) "Ses aç" else "Dymdyr", modifier = item) { vm.toggleMute() }
                        }
                    }
                    listOf(false, true).forEach { next ->
                        if (if (next) bar.canScrollForward else bar.canScrollBackward)
                            Box(Modifier.align(if (next) Alignment.CenterEnd else Alignment.CenterStart)
                                .size(28.dp, 44.dp).clip(RoundedCornerShape(50)).background(Accent)
                                .clickable { scope.launch { bar.animateScrollBy((if (next) 1 else -1) * bar.viewportSize * 0.6f) } },
                                Alignment.Center) {
                                Icon(if (next) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    if (next) "Ýene düwmeler" else "Öňki düwmeler", tint = Ink)
                            }
                    }
                    } }
                }
            }
        }
        /* Timeline-y ulaltmak: preview-yň sag aşak burçunda, + ýokarda, − aşakda */
        val stage: @Composable (Modifier) -> Unit = { area ->
            Box(area) {
                preview(Modifier.fillMaxSize())
                if (!full && !editing && sheetHeight == 0) Column(Modifier.align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp).background(Color(0xCC232327), RoundedCornerShape(10.dp))) {
                    listOf("+" to 1.4f, "−" to 0.7f).forEach { (sign, k) ->
                        Box(Modifier.size(44.dp).clickable(onClickLabel = if (k > 1) "Ulalt" else "Kiçelt") {
                            zoom = (zoom * k).coerceIn(6f, 96f)
                        }, Alignment.Center) {
                            Text(sign, color = Color.White, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
        }
        val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (landscape && !full) Row(Modifier.fillMaxWidth().weight(1f)) {
            stage(Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) { controls() }
        } else {
            stage(Modifier.fillMaxWidth().weight(1f))
            if (!full || shown) controls()
        }
    }
}
