package com.anadu.edit

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/* Sazyň tolkun şekili: her 100 ms üçin iň güýçli ses (0..1) */
const val WAVE_STEP = 100L
private val waves = ConcurrentHashMap<String, FloatArray>()
private val one = Mutex()

suspend fun wave(context: Context, uri: String, durationMs: Long): FloatArray = waves[uri] ?: one.withLock {
    waves[uri] ?: withContext(Dispatchers.IO) {
        val peaks = FloatArray((durationMs / WAVE_STEP).toInt() + 1)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, Uri.parse(uri), null)
            val track = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/")
            }
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val c = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = c
            c.configure(format, null, null, 0)
            c.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            while (true) {
                ensureActive()
                if (!inputDone) {
                    val i = c.dequeueInputBuffer(5000)
                    if (i >= 0) {
                        val n = extractor.readSampleData(c.getInputBuffer(i)!!, 0)
                        if (n < 0) {
                            c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            c.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = c.dequeueOutputBuffer(info, 5000)
                if (o >= 0) {
                    val pcm = c.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder()).asShortBuffer()
                    var peak = 0
                    for (s in 0 until info.size / 2 step 16) peak = maxOf(peak, abs(pcm.get(s).toInt()))
                    val at = (info.presentationTimeUs / 1000 / WAVE_STEP).toInt()
                    if (at in peaks.indices) peaks[at] = maxOf(peaks[at], peak / 32768f)
                    c.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            /* Okalmasa tolkun çyzylmaýar */
        } finally {
            codec?.release()
            extractor.release()
        }
        peaks.also { waves[uri] = it }
    }
}
