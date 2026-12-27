package com.anadu.edit.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.ScrollState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.boundsInWindow
import kotlinx.coroutines.launch
import com.anadu.edit.Trim
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp

import android.content.Context
import androidx.media3.exoplayer.SeekParameters
import kotlinx.coroutines.delay
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.anadu.edit.data.Clip
import com.anadu.edit.data.placed
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Animation
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.zIndex
import com.anadu.edit.EditorViewModel
import com.anadu.edit.data.Project
import com.anadu.edit.stickerNames
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private val cache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}
private val decoders = Semaphore(2)
private const val TILE = 56f
/* Timeline-yň penjiredäki çep we sag gyrasy (px) */
private var viewport = 0f to 0f


internal suspend fun frame(context: Context, uri: String, ms: Long): Bitmap? {
    if (context.contentResolver.getType(Uri.parse(uri))?.startsWith("image/") == true)
        return withContext(Dispatchers.IO) { picture(context, uri, 160) }
    val key = "$uri@${ms / 500}"
    cache.get(key)?.let { return it }
    return decoders.withPermit {
        withContext(Dispatchers.IO) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(context, Uri.parse(uri))
                r.getScaledFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160)
                    ?.also { cache.put(key, it) }
            } catch (e: Exception) { null } finally { r.release() }
            /* file:// suratlaryň görnüşi belli däl: wideo kadry çykmasa, surat hökmünde okalýar */
            ?: picture(context, uri, 160)?.also { cache.put(key, it) }
        }
    }
}


@Composable
fun Timeline(vm: EditorViewModel, p: Project, zoom: Float, current: Int, at: Long, addMusic: () -> Unit, transition: (Int) -> Unit, addClip: () -> Unit, playing: Boolean, onZoom: (Float) -> Unit) {
    val density = LocalDensity.current.density
    val scroll = rememberScrollState()
    val down = rememberScrollState()
    val total = p.clips.sumOf { it.lengthMs }
    val starts = p.clips.runningFold(0L) { a, c -> a + c.lengthMs }
    fun dp(ms: Long) = (ms / 1000f * zoom).dp
    fun ms(px: Float) = (px / density / zoom * 1000).toLong()
    /* Magnit: klip araçägine we häzirki pursata ýelmeşýär */
    fun snap(t: Long) = (starts + at).minByOrNull { abs(it - t) }
        ?.takeIf { abs(it - t) < 10 / zoom * 1000 } ?: t
    val newZoom by rememberUpdatedState(onZoom)
    val oldZoom by rememberUpdatedState(zoom)
    var view by remember { mutableIntStateOf(0) }
    var dropAt by remember(p.clips) { mutableStateOf<Long?>(null) }
    val half = (view / density / 2).dp
    /* Barmak bilen aýlananda wideo şol ýere geçýär */
    val dragged by scroll.interactionSource.collectIsDraggedAsState()
    var user by remember { mutableStateOf(false) }
    val clips by rememberUpdatedState(p.clips)
    val scale by rememberUpdatedState(zoom)
    fun seek() {
        val list = clips
        val length = list.sumOf { it.lengthMs }
        if (length <= 0) return
        val t = (scroll.value / density / scale * 1000).toLong().coerceIn(0, length - 1)
        var begin = 0L
        for ((i, c) in list.withIndex()) {
            if (t < begin + c.lengthMs) { vm.select(i, ((t - begin) * c.speed).toLong()); return }
            begin += c.lengthMs
        }
    }
    LaunchedEffect(dragged) { if (dragged) { user = true; vm.player.pause() } }
    /* Süýşürilende çalt (açar kadr), goýberilende takyk kadr */
    LaunchedEffect(user) {
        if (!user) return@LaunchedEffect
        vm.player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        var last = -1
        do {
            delay(80)
            if (scroll.value != last) { last = scroll.value; seek() }
        } while (dragged || scroll.isScrollInProgress)
        vm.player.setSeekParameters(SeekParameters.EXACT)
        seek()
        user = false
    }
    /* Çep gyra kesilenden soň timeline ýuwaş süýşýär */
    var smooth by remember { mutableStateOf(false) }
    LaunchedEffect(at, zoom, view) {
        val target = (at / 1000f * zoom * density).toInt()
        if (user) return@LaunchedEffect
        if (smooth) { scroll.animateScrollTo(target); smooth = false } else scroll.scrollTo(target)
    }
    /* Beýiklik zolaklaryň sanyna görä ulalýar */
    val rows = maxOf(1, pack(p.texts, { it.start }, { it.end }).size) +
        maxOf(1, pack(p.stickers, { it.start }, { it.end }).size) + 1 +
        (if (p.musics.any { it.voice }) 1 else 0)
    val needed = 128f + (if (p.clips.size > 1) 52f else 0f) + rows * 48f
    val limit = maxOf(130f, LocalConfiguration.current.screenHeightDp * 0.4f)
    val timelineHeight = needed.coerceIn(130f, limit).dp
    val prefs = LocalContext.current.getSharedPreferences("ui", Context.MODE_PRIVATE)
    var hint by remember { mutableStateOf(prefs.getBoolean("moveHint2", true)) }
    fun closeHint() { hint = false; prefs.edit().putBoolean("moveHint2", false).apply() }
    Box(contentAlignment = Alignment.TopCenter) {
    Box(
        Modifier.fillMaxWidth().height(timelineHeight).background(Panel).onSizeChanged { view = it.width }
            .onGloballyPositioned { c -> c.boundsInWindow().let { viewport = it.left to it.right } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    do {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        if (e.changes.count { it.pressed } >= 2) {
                            newZoom((oldZoom * e.calculateZoom()).coerceIn(6f, 96f))
                            e.changes.forEach { it.consume() }
                        }
                    } while (e.changes.any { it.pressed })
                }
            }
            .verticalScroll(down).horizontalScroll(scroll)
    ) {
        Column(Modifier.padding(start = half, end = half, top = 8.dp, bottom = 40.dp).width(dp(total)), Arrangement.spacedBy(4.dp)) {
            /* Wagt çyzgyjy: diňe görünýän belgiler */
            Box(Modifier.fillMaxWidth().height(16.dp)) {
                val step = kotlin.math.ceil(64f / zoom).toInt().coerceAtLeast(1)
                val from = (ms((scroll.value - view).toFloat()) / 1000 / step).toInt().coerceAtLeast(0)
                val to = (minOf(total, ms((scroll.value + view).toFloat())) / 1000 / step).toInt()
                for (n in from..to) Text("%d:%02d".format(n * step / 60, n * step % 60),
                    Modifier.offset(x = dp(n * step * 1000L)), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(Modifier.fillMaxWidth().height(56.dp)) {
                p.clips.forEachIndexed { i, c ->
                    key(c.id) {
                        Bar(dp(starts[i]), dp(c.lengthMs), i == current, false,
                            tap = { x -> vm.selected = null; vm.clipTap++; vm.select(i, (ms(x) * c.speed).toLong()) },
                            move = { d ->
                                val mid = starts[i] + c.lengthMs / 2 + ms(d)
                                val to = p.clips.indices.count { it != i && starts[it] + p.clips[it].lengthMs / 2 < mid }
                                if (to != i) { vm.move(i, to - i); closeHint() }
                            },
                            left = { d -> smooth = true; vm.trim(i, (c.startMs + (ms(d) * c.speed).toLong()).coerceIn(0, c.endMs - 200), c.endMs) },
                            right = { d -> vm.trim(i, c.startMs, (c.endMs + (ms(d) * c.speed).toLong()).coerceIn(c.startMs + 200, c.durationMs)) },
                            stamp = c to zoom,
                            scroll = scroll,
                            trimming = { a, b ->
                                vm.trimming = if (a == 0f && b == 0f) null else {
                                    vm.player.pause()
                                    val start = (c.startMs + (ms(a) * c.speed).toLong()).coerceIn(0, c.endMs - 200)
                                    val end = (c.endMs + (ms(b) * c.speed).toLong()).coerceIn(c.startMs + 200, c.durationMs)
                                    Trim(c.id, c.uri, c.isImage, if (a != 0f) start else maxOf(start, end - 40),
                                        ((end - start) / c.speed).toLong(), c.rotation)
                                }
                            },
                            dragging = { d ->
                                dropAt = d?.let {
                                    val mid = starts[i] + c.lengthMs / 2 + ms(it)
                                    val to = p.clips.indices.count { n -> n != i && starts[n] + p.clips[n].lengthMs / 2 < mid }
                                    if (to == i) null else starts[if (to > i) to + 1 else to]
                                }
                            }
                        ) {
                            Thumbs(c, zoom, scroll.value / density - view / density / 2 - (starts[i] / 1000f * zoom), view / density)
                            Text("%.1fs".format((vm.trimming?.takeIf { it.id == c.id }?.length ?: c.lengthMs) / 1000f) + if (c.speed != 1f) " ${c.speed}x" else "",
                                Modifier.align(Alignment.TopStart).padding(start = 16.dp).background(Color(0x99000000)),
                                color = Color.White, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                /* Soňky klipden soňky + : mazmun bilen süýşýär, hiç zady ýapmaýar */
                Box(Modifier.offset(x = dp(total) + 8.dp, y = 4.dp).wrapContentWidth(Alignment.Start, unbounded = true)
                    .size(48.dp).clip(RoundedCornerShape(10.dp)).background(Accent).clickable(onClick = addClip), Alignment.Center) {
                    Icon(Icons.Default.Add, "Wideo ýa surat goş", Modifier.size(28.dp), tint = Ink)
                }
                dropAt?.let { Box(Modifier.offset(x = dp(it) - 2.dp).width(4.dp).fillMaxHeight().zIndex(2f).background(Color(0xFF7FE3C4))) }
            }
            /* Geçiş düwmeleri klipleriň aşagynda: trim tutawaçlaryny ýapmaýar */
            if (p.clips.size > 1) Box(Modifier.fillMaxWidth().height(48.dp)) {
                /* Biri-birini yapjak duwmeler gizlenyar (ilki gecisli duwmeler yerlesyar) */
                val shown = mutableListOf<Int>()
                (0 until p.clips.lastIndex).sortedBy { if (p.clips[it].transition == 0) 1 else 0 }.forEach { i ->
                    if (shown.all { abs(starts[it + 1] - starts[i + 1]) / 1000f * zoom >= 48f }) shown.add(i)
                }
                for (i in shown) Box(
                    Modifier.offset(x = dp(starts[i + 1]) - 24.dp).size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (p.clips[i].transition == 0) Color.White else Color(0xFF7FE3C4))
                        .clickable { transition(i) }, Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Animation, null, Modifier.size(20.dp), tint = Color.Black)
                        Text("Geçiş", color = Color.Black, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            if (p.texts.isEmpty()) AddRow("+ Tekst goş", dp(total)) { vm.draft = com.anadu.edit.data.TextItem(System.currentTimeMillis(), "", at, at + 3000) }
            pack(p.texts, { it.start }, { it.end }).forEach { row -> Track { row.forEach { t -> key(t.id) {
                Lane(Color(0xFF8A4B2A), t.text, dp(t.start), dp(t.end - t.start), t to zoom, { vm.selected = t.id }, vm.selected == t.id, scroll,
                    { a, b -> 
                        val len = t.end - t.start
                        var s = t.start
                        var e = t.end
                        if (a != 0f && b != 0f) { s = snap(t.start + ms(a)).coerceIn(0, maxOf(0L, total - len)); e = s + len }
                        else if (a != 0f) s = snap(t.start + ms(a)).coerceIn(0, t.end - 200)
                        else e = snap(t.end + ms(b)).coerceIn(t.start + 200, maxOf(total, t.start + 200))
                        vm.saveText(t.copy(start = s, end = e, words = if (e - s == len) t.words else emptyList()))
                    })
            } } } }
            pack(p.stickers, { it.start }, { it.end }).forEach { row -> Track { row.forEach { k -> key(k.id) {
                Lane(Color(0xFF5B3F7A), com.anadu.edit.stickerLabel(k), dp(k.start), dp(k.end - k.start), k to zoom, { vm.selected = k.id }, vm.selected == k.id, scroll,
                    { a, b ->
                        val len = k.end - k.start
                        var s = k.start
                        var e = k.end
                        if (a != 0f && b != 0f) { s = snap(k.start + ms(a)).coerceIn(0, maxOf(0L, total - len)); e = s + len }
                        else if (a != 0f) s = snap(k.start + ms(a)).coerceIn(0, k.end - 200)
                        else e = snap(k.end + ms(b)).coerceIn(k.start + 200, maxOf(total, k.start + 200))
                        vm.saveSticker(k.copy(start = s, end = e))
                    })
            } } } }
            if (p.stickers.isEmpty()) AddRow("+ Stiker goş", dp(total)) {
                vm.sticker = com.anadu.edit.data.Sticker(System.currentTimeMillis(), 0, at, at + 3000)
            }
            if (p.musics.none { !it.voice }) AddRow("+ Saz goş", dp(total), addMusic)
            listOf(false, true).forEach { voice ->
            val placed = p.placed(total, voice)
            if (placed.isNotEmpty()) Track { placed.forEachIndexed { i, item -> key(item.music.id) {
                val m = item.music
                val begin = item.begin
                val prevEnd = placed.getOrNull(i - 1)?.let { it.begin + if (it.music.loop) 500L else it.length } ?: 0L
                val nextBegin = placed.getOrNull(i + 1)?.begin ?: total
                Lane(if (voice) Color(0xFF2F6B3A) else Color(0xFF23566B), "\u266a ${(m.volume * 100).toInt()}%" + (if (m.loop) " \uD83D\uDD01 " else " ") + m.name, dp(begin), dp(item.length), Triple(item, prevEnd to nextBegin, zoom),
                    { vm.selected = m.id }, vm.selected == m.id, scroll, { a, b ->
                    val end = m.from + item.length
                    vm.setMusic(m.id,
                        if (m.loop || (a != 0f && b != 0f)) m.copy(start = snap(begin + ms(a)).coerceIn(prevEnd, maxOf(prevEnd, nextBegin - if (m.loop) 500L else item.length)))
                        else if (a != 0f) {
                            val d = ms(a).coerceIn(-minOf(m.from, begin - prevEnd), maxOf(0L, end - m.from - 500))
                            m.copy(from = m.from + d, start = begin + d)
                        } else {
                            val most = minOf(m.durationMs, m.from + nextBegin - begin)
                            m.copy(start = begin, to = (end + ms(b)).coerceIn(m.from + 500, maxOf(m.from + 500, most)))
                        })
                }) { Wave(m, item.length) }
            } } }
            }
        }
    }
    Box(Modifier.width(2.dp).height(timelineHeight).background(Color.White))
    /* Wideo goşmak: klip zolagynyň çepinde, dik aýlananda zolak bilen bile süýşýär */
    /* Timeline süýşýärkä (barmak bilen ýa oýnadylanda) düwme gizlenýär */
    if (!user && !playing && scroll.value < 24 * density) Box(Modifier.matchParentSize().clipToBounds()) {
        Box(Modifier.offset(x = half - 72.dp, y = 32.dp - (down.value / density).dp).size(48.dp)
            .clip(RoundedCornerShape(10.dp)).background(Accent)
            .clickable(onClickLabel = "Wideo ýa surat goş", onClick = addClip), Alignment.Center) {
            Icon(Icons.Default.Add, "Wideo ýa surat goş", Modifier.size(28.dp), tint = Ink)
        }
    }
    /* Bir barmak bilen ulaltmak */
    if (!user && !playing) Row(Modifier.align(Alignment.BottomStart).background(Color(0xCC000000), RoundedCornerShape(8.dp))) {
        listOf("−" to 0.7f, "+" to 1.4f).forEach { (sign, k) ->
            Box(Modifier.size(40.dp).clickable { onZoom((zoom * k).coerceIn(6f, 96f)) }, Alignment.Center) {
                Text(sign, color = Color.White, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
    if (hint && (p.clips.size > 1 || p.texts.isNotEmpty() || p.stickers.isNotEmpty())) Text("Süýşürmek üçin klipe, tekste ýa stikere uzak basyň  ✕",
        Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp).background(Color(0xCC000000)).clickable { closeHint() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

/* move/left/right: barmagyň süýşen aralygy (px) */
@Composable
private fun Bar(
    x: Dp, width: Dp, selected: Boolean, always: Boolean,
    tap: (Float) -> Unit, move: (Float) -> Unit, left: (Float) -> Unit, right: (Float) -> Unit,
    stamp: Any, scroll: ScrollState, tint: Color? = null, trimming: (Float, Float) -> Unit = { _, _ -> }, dragging: (Float?) -> Unit = {}, content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current.density
    var shift by remember(stamp) { mutableFloatStateOf(0f) }
    var a by remember(stamp) { mutableFloatStateOf(0f) }
    var b by remember(stamp) { mutableFloatStateOf(0f) }
    val onTap by rememberUpdatedState(tap)
    val onDragging by rememberUpdatedState(dragging)
    val onMove by rememberUpdatedState(move)
    val onLeft by rememberUpdatedState(left)
    val onRight by rememberUpdatedState(right)
    val scheme = MaterialTheme.colorScheme
    val onTrim by rememberUpdatedState(trimming)
    val haptic = LocalHapticFeedback.current
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var finger by remember { mutableStateOf<Float?>(null) }
    /* Goýberilen ýerinden täze ýerine ýumşak barýar */
    val settle = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    fun release(px: Float) { scope.launch { settle.snapTo(px / density); settle.animateTo(0f, tween(250)) } }
    LaunchedEffect(finger != null) {
        while (finger != null) {
            val x = finger ?: break
            val edge = 48 * density
            val step = if (x < viewport.first + edge) -8 * density else if (x > viewport.second - edge) 8 * density else 0f
            if (step != 0f) { shift += scroll.scrollBy(step); onDragging(shift) }
            delay(16)
        }
    }
    /* Gysga klipde ortasy süýşürmek üçin boş galýar */
    val handle = (width * 0.35f).coerceIn(16.dp, 44.dp)
    Box(
        Modifier.offset(x = x + ((shift + a) / density + settle.value).dp).width((width + ((b - a) / density).dp).coerceAtLeast(12.dp))
            .fillMaxHeight().zIndex(if (shift != 0f) 1f else 0f)
            .clip(RoundedCornerShape(6.dp))
            .background(tint ?: if (selected) scheme.primaryContainer else scheme.secondaryContainer)
            .border(if (selected) 2.dp else 0.dp, if (selected) Color.White else Color.Transparent, RoundedCornerShape(6.dp))
            .onGloballyPositioned { coords = it }
            .pointerInput(stamp) { detectTapGestures { onTap(it.x) } }
            .pointerInput(stamp) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                    onDragEnd = { finger = null; if (shift != 0f) { release(shift); onMove(shift) }; shift = 0f; onDragging(null) },
                    onDragCancel = { finger = null; shift = 0f; onDragging(null) }
                ) { change, d ->
                    change.consume(); shift += d.x; onDragging(shift)
                    finger = coords?.takeIf { it.isAttached }?.localToWindow(change.position)?.x
                }
            }
    ) {
        content()
        if (selected || always) {
            Box(Modifier.align(Alignment.CenterStart).width(handle).fillMaxHeight()
                .pointerInput(stamp) {
                    detectHorizontalDragGestures(onDragEnd = { if (a != 0f) { release(a); onLeft(a) }; a = 0f; onTrim(0f, 0f) },
                        onDragCancel = { a = 0f; onTrim(0f, 0f) }) { c, d -> c.consume(); a += d; onTrim(a, 0f) }
                }) { Box(Modifier.align(Alignment.CenterStart).width(14.dp).fillMaxHeight().background(Color.White), Alignment.Center) { Box(Modifier.size(2.dp, 14.dp).background(Color.Black)) } }
            Box(Modifier.align(Alignment.CenterEnd).width(handle).fillMaxHeight()
                .pointerInput(stamp) {
                    detectHorizontalDragGestures(onDragEnd = { if (b != 0f) onRight(b); b = 0f; onTrim(0f, 0f) },
                        onDragCancel = { b = 0f; onTrim(0f, 0f) }) { c, d -> c.consume(); b += d; onTrim(0f, b) }
                }) { Box(Modifier.align(Alignment.CenterEnd).width(14.dp).fillMaxHeight().background(Color.White), Alignment.Center) { Box(Modifier.size(2.dp, 14.dp).background(Color.Black)) } }
        }
    }
}

/* change(a, b): ikisi hem 0 däl bolsa süýşürmek, bolmasa bir gyrasy */
@Composable
private fun Lane(tint: Color, label: String, x: Dp, width: Dp, stamp: Any, open: () -> Unit, selected: Boolean, scroll: ScrollState, change: (Float, Float) -> Unit, behind: @Composable () -> Unit = {}) {
        Bar(x, width, selected, true, { open() }, { change(it, it) }, { change(it, 0f) }, { change(0f, it) }, stamp, scroll, tint) {
            behind()
            Text(label, Modifier.align(Alignment.CenterStart).padding(horizontal = 16.dp), maxLines = 1,
                style = MaterialTheme.typography.labelSmall)
        }
}

@Composable
internal fun Wave(m: com.anadu.edit.data.Music, length: Long) {
    val context = LocalContext.current
    val peaks by produceState(FloatArray(0), m.uri) { value = com.anadu.edit.wave(context, m.uri, m.durationMs) }
    val span = (m.to - m.from).coerceAtLeast(1)
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        if (peaks.isEmpty() || length <= 0) return@Canvas
        val step = 3.dp.toPx()
        var x = 0f
        while (x < size.width) {
            val at = m.from + (x / size.width * length).toLong() % span
            val h = peaks[(at / com.anadu.edit.WAVE_STEP).toInt().coerceIn(0, peaks.lastIndex)] * size.height * 0.9f
            drawRect(Color(0x66FFFFFF), androidx.compose.ui.geometry.Offset(x, (size.height - h) / 2),
                androidx.compose.ui.geometry.Size(step * 0.6f, h))
            x += step
        }
    }
}

/* Diňe ekranda görünýän kadrlar ýüklenýär */
@Composable
private fun Thumbs(c: Clip, zoom: Float, from: Float, view: Float) {
    val context = LocalContext.current
    val count = (c.lengthMs / 1000f * zoom / TILE).toInt() + 1
    val first = (from / TILE).toInt().coerceAtLeast(0)
    val last = ((from + view) / TILE).toInt().coerceAtMost(count - 1)
    Box(Modifier.fillMaxSize().clipToBounds()) {
        for (n in first..last) key(n) {
            val src = c.startMs + (n * TILE / zoom * 1000 * c.speed).toLong()
            val image by produceState<Bitmap?>(null, c.uri, src / 500) { value = frame(context, c.uri, src) }
            image?.let {
                Image(it.asImageBitmap(), null, Modifier.offset(x = (n * TILE).dp).width(TILE.dp).fillMaxHeight().padding(vertical = 3.dp),
                    contentScale = ContentScale.Crop)
            }
        }
    }
}

@Composable
private fun AddRow(label: String, width: Dp, onClick: () -> Unit) =
    Box(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(maxOf(width, 120.dp)).height(44.dp).clip(RoundedCornerShape(6.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick), Alignment.CenterStart) {
        Text(label, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.labelSmall)
    }

@Composable
private fun Track(content: @Composable () -> Unit) = Box(Modifier.fillMaxWidth().height(44.dp)) { content() }

/* Wagty çakyşmaýanlar bir setirde durýar */
private fun <T> pack(items: List<T>, start: (T) -> Long, end: (T) -> Long): List<List<T>> {
    val rows = mutableListOf<MutableList<T>>()
    items.sortedBy(start).forEach { item ->
        val row = rows.find { end(it.last()) <= start(item) }
        if (row != null) row.add(item) else rows.add(mutableListOf(item))
    }
    return rows
}
