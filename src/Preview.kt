package com.anadu.edit.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import android.net.Uri
import android.view.TextureView
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import com.anadu.edit.data.Sticker
import com.anadu.edit.data.TextItem
import kotlin.math.hypot
import kotlin.math.abs
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.anadu.edit.*
import com.anadu.edit.data.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/* Trim edilýän gyranyň kadry: diňe iň soňky soralan pursat açylýar */
@Composable
private fun TrimFrame(vm: EditorViewModel) {
    val trim = vm.trimming ?: return
    val context = LocalContext.current
    var frame by remember(trim.id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(trim.id) {
        snapshotFlow { vm.trimming }.filterNotNull().conflate().collect { t ->
            frame = withContext(Dispatchers.IO) {
                if (t.image) picture(context, t.uri, 720) else {
                    val r = MediaMetadataRetriever()
                    try {
                        r.setDataSource(context, Uri.parse(t.uri))
                        r.getScaledFrameAtTime(t.ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST, 720, 720)
                    } catch (e: Exception) { null } finally { r.release() }
                }?.let { b ->
                    if (t.rotation == 0) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height,
                        Matrix().apply { postRotate(t.rotation.toFloat()) }, true)
                }
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
        frame?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        Text("%.1f s".format(trim.length / 1000f), Modifier.align(Alignment.BottomCenter).padding(8.dp)
            .background(Color(0x99000000)).padding(horizontal = 8.dp), color = Color.White)
    }
}

fun picture(context: Context, uri: String, max: Int): Bitmap? = try {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, Uri.parse(uri))) { d, info, _ ->
        val k = minOf(1f, max.toFloat() / maxOf(info.size.width, info.size.height))
        d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
    }
} catch (e: Exception) { null }

@Composable
fun Preview(vm: EditorViewModel, project: Project, modifier: Modifier, onTap: () -> Unit) {
    val tapped by rememberUpdatedState(onTap)
    val context = LocalContext.current
    val first = project.clips.firstOrNull { it.durationMs > 0 }
    val aspect by produceState(16f / 9f, first?.uri, first?.rotation, project.format) {
        if (first != null) value = withContext(Dispatchers.IO) {
            try { videoSize(context, project, 720).let { it.first.toFloat() / it.second } }
            catch (e: Exception) { 16f / 9f }
        }
    }
    var ms by remember { mutableLongStateOf(0L) }
    var index by remember { mutableIntStateOf(0) }
    var size by remember { mutableStateOf(16 to 9) }
    LaunchedEffect(project.clips) {
        while (true) withFrameNanos {
            val p = vm.player
            index = p.currentMediaItemIndex
            val v = p.videoSize
            if (v.width > 0 && v.height > 0) size = (v.width * v.pixelWidthHeightRatio).toInt() to v.height
            val speed = project.clips.getOrNull(index)?.speed ?: 1f
            ms = project.clips.take(index).sumOf { it.lengthMs } + (p.currentPosition / speed).toLong()
        }
    }
    val clip = project.clips.getOrNull(index)?.let { s -> vm.clipDraft?.takeIf { it.id == s.id } ?: s }
    val image by produceState<Bitmap?>(null, clip?.uri) {
        value = null
        if (clip?.isImage == true) value = withContext(Dispatchers.IO) { picture(context, clip.uri, 1280) }
    }
    Box(modifier.background(Color.Black), Alignment.Center) {
        BoxWithConstraints(Modifier.aspectRatio(aspect).clipToBounds(), Alignment.Center) {
            val bitmap = image
            val (w, h) = if (clip?.isImage == true && bitmap != null) bitmap.width to bitmap.height else size
            val turned = (clip?.rotation ?: 0) % 180 != 0
            val x = maxWidth.value / (if (turned) h else w)
            val y = maxHeight.value / (if (turned) w else h)
            val k = if (project.fill) maxOf(x, y) else minOf(x, y)
            val content = Modifier.requiredSize(maxWidth * (w * k / maxWidth.value), maxHeight * (h * k / maxHeight.value))
                .graphicsLayer {
                    val z = clip?.zoom ?: 1f
                    rotationZ = (clip?.rotation ?: 0).toFloat()
                    scaleX = if (clip?.mirror == true) -z else z
                    scaleY = z
                    val turnedNow = (clip?.rotation ?: 0) % 180 != 0
                    translationX = -(clip?.panX ?: 0f) * (z - 1f) / 2f * (if (turnedNow) this.size.height else this.size.width)
                    translationY = -(clip?.panY ?: 0f) * (z - 1f) / 2f * (if (turnedNow) this.size.width else this.size.height)
                }
            AndroidView(
                factory = { TextureView(it).also { v -> vm.player.setVideoTextureView(v) } },
                onRelease = { vm.player.clearVideoTextureView(it) },
                modifier = content)
            if (clip?.isImage == true) {
                Box(Modifier.matchParentSize().background(Color.Black))
                bitmap?.let { Image(it.asImageBitmap(), null, content, contentScale = ContentScale.FillBounds) }
            }
            val now by rememberUpdatedState(ms)
            val latest by rememberUpdatedState(project)
            /* Tekst we stikeri barmak bilen süýşürmek */
            Canvas(Modifier.matchParentSize().pointerInput(Unit) {
                awaitEachGesture {
                    val at = awaitFirstDown().position
                    /* Diňe elementiň öz çägine (ýany bilen 12dp) basylanda saýlanýar */
                    val cw = this.size.width
                    val ch = this.size.height
                    val pad = 12.dp.toPx()
                    fun visible(a: Long, b: Long) = now >= a && now < b
                    /* Panel acyk bolsa dine redaktirlenyan element suysyar */
                    val draft = vm.draft
                    val edited = vm.sticker
                    val editing = draft != null || edited != null
                    val texts = if (editing) listOfNotNull(draft) else latest.texts
                    val stickers = if (editing) listOfNotNull(edited) else latest.stickers
                    val hits = texts.filter { visible(it.start, it.end) }.mapNotNull { t ->
                        val r = textBounds(cw, ch, t)
                        if (at.x >= r.left - pad && at.x <= r.right + pad && at.y >= r.top - pad && at.y <= r.bottom + pad)
                            (t as Any) to hypot(at.x - r.centerX(), at.y - r.centerY()) else null
                    } + stickers.filter { visible(it.start, it.end) }.mapNotNull { k ->
                        val r = k.size * minOf(cw, ch) / 2 * 1.15f + pad
                        val dx = at.x - k.x * cw
                        val dy = at.y - k.y * ch
                        if (abs(dx) <= r && abs(dy) <= r) (k as Any) to hypot(dx, dy) else null
                    }
                    /* Klip sazlanyarka tekst we stiker suysenok: dine oynat/saklat */
                    if (vm.clipDraft != null) {
                        if (waitForUpOrCancellation() != null) tapped()
                        return@awaitEachGesture
                    }
                    val wasSelected = vm.selected != null
                    var item: Any? = hits.minByOrNull { it.second }?.first
                    if (!editing) vm.selected = (item as? TextItem)?.id ?: (item as? Sticker)?.id
                    if (item == null) {
                        if (waitForUpOrCancellation() != null && (editing || !wasSelected)) tapped()
                        return@awaitEachGesture
                    }
                    do {
                        val e = awaitPointerEvent()
                        val pan = e.calculatePan()
                        val zoom = e.calculateZoom()
                        if (pan != Offset.Zero || zoom != 1f) {
                            val dx = pan.x / this.size.width
                            val dy = pan.y / this.size.height
                            item = when (val m = item) {
                                is TextItem -> m.copy(x = (m.x + dx).coerceIn(0f, 1f), y = (m.y + dy).coerceIn(0.05f, 0.95f),
                                    size = (m.size * zoom).coerceIn(0.04f, 0.18f))
                                is Sticker -> m.copy(x = (m.x + dx).coerceIn(0f, 1f), y = (m.y + dy).coerceIn(0f, 1f),
                                    size = (m.size * zoom).coerceIn(0.08f, 0.6f))
                                else -> m
                            }
                            if (!editing) vm.moving = item
                            else if (item is TextItem) vm.draft = item as TextItem
                            else vm.sticker = item as Sticker
                            e.changes.forEach { it.consume() }
                        }
                    } while (e.changes.any { it.pressed })
                    (vm.moving as? TextItem)?.let(vm::saveText)
                    (vm.moving as? Sticker)?.let(vm::saveSticker)
                    vm.moving = null
                }
            }) {
                drawIntoCanvas { val t = vm.moving as? TextItem ?: vm.draft
                    val k = vm.moving as? Sticker ?: vm.sticker
                    val live = project.copy(
                        texts = if (t == null) project.texts else project.texts.filterNot { o -> o.id == t.id } + t,
                        stickers = if (k == null) project.stickers else project.stickers.filterNot { o -> o.id == k.id } + k)
                    val cw = this.size.width.toInt()
                    val ch = this.size.height.toInt()
                    drawScene(it.nativeCanvas, cw, ch, live, ms)
                    val id = t?.id ?: k?.id ?: vm.selected
                    val frame = android.graphics.Paint().apply {
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = 3f
                        color = 0xFF7FE3C4.toInt()
                    }
                    live.texts.find { o -> o.id == id && ms >= o.start && ms < o.end }?.let { o ->
                        it.nativeCanvas.drawRect(textBounds(cw, ch, o), frame)
                    }
                    live.stickers.find { o -> o.id == id && ms >= o.start && ms < o.end }?.let { o ->
                        val r = o.size * minOf(cw, ch) / 2 * 1.15f
                        it.nativeCanvas.drawRect(o.x * cw - r, o.y * ch - r, o.x * cw + r, o.y * ch + r, frame)
                    } }
            }
        }
        TrimFrame(vm)
    }
}
