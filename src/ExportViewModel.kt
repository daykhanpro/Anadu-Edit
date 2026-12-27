package com.anadu.edit

import android.app.Application
import android.content.ContentValues
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.TextureOverlay
import com.google.common.collect.ImmutableList
import android.content.Context
import android.content.Intent
import android.graphics.ImageDecoder
import androidx.media3.common.Effect
import androidx.media3.effect.Crop
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.anadu.edit.data.Project
import com.anadu.edit.data.placed
import com.anadu.edit.data.duckGain
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import java.nio.ByteBuffer
import androidx.media3.transformer.*
import com.anadu.edit.data.Clip
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.roundToInt

fun Clip.mediaItem(): MediaItem = MediaItem.Builder().setUri(uri).apply {
    if (isImage) setMimeType(mime).setImageDurationMs(endMs - startMs)
    else setClippingConfiguration(
        MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build())
}.build()

fun bitrate(side: Int) = when (side) { 480 -> 4; 720 -> 8; else -> 16 }

sealed interface ExportState {
    data object Idle : ExportState
    data class Running(val percent: Int) : ExportState
    data class Done(val uri: Uri) : ExportState
    data class Failed(val reason: String) : ExportState
}

class ExportViewModel(app: Application) : AndroidViewModel(app) {
    var state by mutableStateOf<ExportState>(ExportState.Idle); private set
    private var job: Job? = null

    fun start(project: Project, side: Int, fps: Int) {
        val clips = project.clips
        if (state is ExportState.Running) return
        state = ExportState.Running(0)
        job = viewModelScope.launch {
            val app = getApplication<Application>()
            val temp = File(app.cacheDir, "export.mp4")
            val service = Intent(app, ExportService::class.java)
            try {
                app.startService(service)
                val mbps = bitrate(side)
                val need = clips.sumOf { it.lengthMs } / 1000 * mbps * 125_000 * 2
                if (app.cacheDir.usableSpace < need + 50_000_000) error("Boş yer ýeterlik däl")
                val (w, h) = withContext(Dispatchers.IO) { videoSize(app, project, side) }
                transform(project, w, h, fps, mbps, temp)
                state = ExportState.Done(publish(temp))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ExportException) {
                state = ExportState.Failed("Wideony işläp bolmady (${e.errorCodeName})")
            } catch (e: Exception) {
                state = ExportState.Failed(e.message ?: "Näbelli säwlik")
            } finally {
                temp.delete()
                if (state !is ExportState.Running || job == coroutineContext[Job]) app.stopService(service)
            }
        }
    }

    private suspend fun transform(project: Project, w: Int, h: Int, fps: Int, mbps: Int, out: File) = coroutineScope {
        val result = CompletableDeferred<Unit>()
        val clips = project.clips
        var offset = 0L
        val items = clips.map {
            val overlay = TextOverlayLayer(project, offset, w, h)
            offset += it.lengthMs
            val video = mutableListOf<Effect>()
            val audio = mutableListOf<AudioProcessor>(resample())
            if (it.speed != 1f) {
                video += SpeedChangeEffect(it.speed)
                audio += SonicAudioProcessor().apply { setSpeed(it.speed) }
            }
            audio += GainProcessor { ms -> if (project.muted) 0f else it.gain(ms) }
            video += FrameDropEffect.createDefaultFrameDropEffect(fps.toFloat())
            if (it.rotation != 0 || it.mirror) video += ScaleAndRotateTransformation.Builder()
                .setScale(if (it.mirror) -1f else 1f, 1f)
                .setRotationDegrees(((360 - it.rotation) % 360).toFloat()).build()
            if (it.zoom > 1f) {
                val k = 1f / it.zoom
                val x = it.panX * (1 - k)
                val y = -it.panY * (1 - k)
                video += Crop((x - k).coerceAtLeast(-1f), (x + k).coerceAtMost(1f),
                    (y - k).coerceAtLeast(-1f), (y + k).coerceAtMost(1f))
            }
            video += Presentation.createForWidthAndHeight(w, h,
                if (project.fill) Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP else Presentation.LAYOUT_SCALE_TO_FIT)
            video += OverlayEffect(ImmutableList.of<TextureOverlay>(overlay))
            EditedMediaItem.Builder(it.mediaItem()).apply {
                if (it.isImage) setDurationUs((it.endMs - it.startMs) * 1000).setFrameRate(fps)
            }.setEffects(Effects(audio, video)).build()
        }
        val transformer = Transformer.Builder(getApplication<Application>())
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(DefaultEncoderFactory.Builder(getApplication<Application>())
                .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(mbps * 1_000_000).build())
                .build())
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    result.complete(Unit)
                }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    result.completeExceptionally(exportException)
                }
            }).build()
        val sequences = mutableListOf(EditedMediaItemSequence.Builder(items).build())
        val voices = project.placed(offset, true)
        listOf(false, true).forEach { voice ->
        val songs = project.placed(offset, voice)
        if (songs.isNotEmpty()) {
            val track = EditedMediaItemSequence.Builder()
            var cursor = 0L
            songs.forEach { (music, begin, length) ->
                if (begin > cursor) track.addGap((begin - cursor) * 1000)
                val span = music.to - music.from
                var done = 0L
                /* Gaýtalanýan saz birnäçe bölekden durýar */
                while (span > 0 && length - done >= 50) {
                    val offsetInSong = done
                    val part = minOf(span, length - done)
                    val item = Clip(music.uri, music.name, music.durationMs, music.from, music.from + part).mediaItem()
                    track.addItem(EditedMediaItem.Builder(item).setRemoveVideo(true)
                        .setEffects(Effects(listOf(resample(), GainProcessor {
                            music.gain(offsetInSong + it, length) *
                                (if (!voice && music.duck) duckGain(voices, begin + offsetInSong + it) else 1f)
                        }), emptyList())).build())
                    done += part
                }
                cursor = begin + done
            }
            sequences.add(track.build())
        }
        }
        transformer.start(
            Composition.Builder(sequences).experimentalSetForceAudioTrack(true).build(), out.path)
        val progress = launch {
            val holder = ProgressHolder()
            while (true) {
                if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE)
                    state = ExportState.Running(holder.progress)
                delay(300)
            }
        }
        try { result.await() } finally {
            progress.cancel()
            if (!result.isCompleted) transformer.cancel()
        }
    }

    private suspend fun publish(file: File): Uri = withContext(Dispatchers.IO) {
        val cr = getApplication<Application>().contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "AnaDuEdit_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Ana-Du Edit")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = cr.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: error("Fayly döredip bolmady")
        try {
            (cr.openOutputStream(uri) ?: error("Fayly ýazyp bolmady")).use { output ->
                file.inputStream().use { input ->
                    val buffer = ByteArray(1 shl 16)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                    }
                }
            }
            cr.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            uri
        } catch (e: Exception) {
            cr.delete(uri, null, null)
            throw e
        }
    }

    fun cancel() { job?.cancel(); state = ExportState.Idle }
}

fun videoSize(context: Context, project: Project, side: Int): Pair<Int, Int> {
    val ratio = when (project.format) {
        1 -> 9f / 16; 2 -> 16f / 9; 3 -> 1f; 4 -> 4f / 5; 5 -> 3f / 4
        else -> sourceRatio(context, project.clips.first())
    }
    fun even(v: Float) = (v / 2).roundToInt() * 2
    return if (ratio >= 1) even(side * ratio) to side else side to even(side / ratio)
}

private fun sourceRatio(context: Context, c: Clip): Float {
    var w = 0
    var h = 0
    if (c.isImage) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, Uri.parse(c.uri))) { d, info, _ ->
            w = info.size.width; h = info.size.height; d.setTargetSize(1, 1)
        }
    } else {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, Uri.parse(c.uri))
            fun read(key: Int) = r.extractMetadata(key)?.toInt() ?: 0
            w = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            h = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            if (read(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0) w = h.also { h = w }
        } finally { r.release() }
    }
    if (w <= 0 || h <= 0) error("Ölçegi okap bolmady")
    return if (c.rotation % 180 != 0) h.toFloat() / w else w.toFloat() / h
}

private class TextOverlayLayer(
    private val project: Project, private val offsetMs: Long, w: Int, h: Int
) : BitmapOverlay() {
    private val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)
    private var first = -1L
    private var last: List<Any>? = null
    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        if (first < 0) first = presentationTimeUs
        val ms = offsetMs + (presentationTimeUs - first) / 1000
        /* Üýtgeşme ýok bolsa öňki surat ulanylýar */
        val key = sceneKey(project, ms)
        if (key != last) {
            last = key
            bitmap.eraseColor(Color.TRANSPARENT)
            drawScene(canvas, bitmap.width, bitmap.height, project, ms)
        }
        return bitmap
    }
}

private fun resample(): AudioProcessor = SonicAudioProcessor().apply { setOutputSampleRateHz(48_000) }

private class GainProcessor(private val gainAt: (Long) -> Float) : BaseAudioProcessor() {
    private var frames = 0L
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT)
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }
    override fun queueInput(inputBuffer: ByteBuffer) {
        val out = replaceOutputBuffer(inputBuffer.remaining())
        while (inputBuffer.remaining() >= inputAudioFormat.bytesPerFrame) {
            val gain = gainAt(frames++ * 1000 / inputAudioFormat.sampleRate)
            repeat(inputAudioFormat.channelCount) { out.putShort((inputBuffer.short * gain).toInt().toShort()) }
        }
        out.flip()
    }
    override fun onFlush() { frames = 0 }
}
