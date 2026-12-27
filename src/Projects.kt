package com.anadu.edit.data

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Clip(
    val uri: String, val name: String, val durationMs: Long = 0,
    val startMs: Long = 0, val endMs: Long = durationMs, val transition: Int = 0,
    val mime: String = "", val volume: Float = 1f, val fadeIn: Long = 0, val fadeOut: Long = 0,
    val speed: Float = 1f, val rotation: Int = 0, val mirror: Boolean = false, val zoom: Float = 1f,
    val id: Long = System.nanoTime(),
    /* gecisin dowamlylygy (ms) */
    val transitionMs: Long = 800,
    /* ulaldylan kadryn yeri: -1..1 */
    val panX: Float = 0f, val panY: Float = 0f
) {
    val isImage get() = mime.isNotEmpty()
    val lengthMs get() = ((endMs - startMs) / speed).toLong()
    fun gain(ms: Long): Float {
        val a = if (fadeIn > 0) ms.toFloat() / fadeIn else 1f
        val b = if (fadeOut > 0) (lengthMs - ms).toFloat() / fadeOut else 1f
        return volume * minOf(a, b, 1f).coerceAtLeast(0f)
    }
}
data class Span(val from: Long, val to: Long)
data class TextItem(
    val id: Long, val text: String, val start: Long, val end: Long,
    val color: Int = -1, val bg: Int = 0, val font: Int = 0, val anim: Int = 0,
    val y: Float = 0.8f, val size: Float = 0.08f, val words: List<Span> = emptyList(), val x: Float = 0.5f,
    val outline: Int = 0, val shadow: Boolean = false,
    /* align: 0 çep, 1 merkez, 2 sag */
    val align: Int = 1, val spacing: Float = 0f, val opacity: Float = 1f, val rotation: Float = 0f, val round: Boolean = false,
    val animSpeed: Float = 1f
)
data class Music(
    val uri: String, val name: String, val durationMs: Long,
    val from: Long = 0, val to: Long = durationMs,
    val volume: Float = 0.8f, val fadeIn: Long = 1000, val fadeOut: Long = 1000,
    /* Timeline-da sazyň başlaýan wagty */
    val start: Long = 0,
    val id: Long = System.nanoTime(),
    /* ses ýazgysy: aýdym bilen bile eşidilýär */
    val voice: Boolean = false,
    /* indiki saza ýa-da wideonyň ahyryna çenli gaýtalanýar */
    val loop: Boolean = false,
    /* ses ýazgysy wagtynda peselýär */
    val duck: Boolean = true
) {
    fun startIn(total: Long) = start.coerceIn(0, maxOf(0L, total - 500))
    fun lengthIn(total: Long) = minOf(to - from, total - startIn(total)).coerceAtLeast(0)
    fun gain(ms: Long, length: Long): Float {
        val a = if (fadeIn > 0) ms.toFloat() / fadeIn else 1f
        val b = if (fadeOut > 0) (length - ms).toFloat() / fadeOut else 1f
        return volume * minOf(a, b, 1f).coerceAtLeast(0f)
    }
}
data class Sticker(
    val id: Long, val shape: Int, val start: Long, val end: Long,
    val color: Int = 0xFFFFC107.toInt(), val x: Float = 0.5f, val y: Float = 0.4f, val size: Float = 0.25f,
    val image: String = "", val emoji: String = "", val anim: Int = 0,
    val animSpeed: Float = 1f, val label: String = ""
)
data class Project(val id: String, val name: String, val clips: List<Clip> = emptyList(), val texts: List<TextItem> = emptyList(), val musics: List<Music> = emptyList(), val stickers: List<Sticker> = emptyList(), val format: Int = 0, val fill: Boolean = false, val updated: Long = 0, val muted: Boolean = false)

/* Döredijilik_01, _02, _03...: bar bolan iň uly belgä 1 goşulýar */
private val autoName = Regex("^Döredijilik_(\\d{1,6})")
fun nextProjectName(list: List<Project>): String {
    val last = list.maxOfOrNull { autoName.find(it.name)?.groupValues?.get(1)?.toInt() ?: 0 } ?: 0
    return "Döredijilik_" + (last + 1).toString().padStart(2, '0')
}

/* Aydymlar bir-birinin ustune dusmeyar */
data class Placed(val music: Music, val begin: Long, val length: Long)
/* Ses ýazgysynyň daşynda aýdym 30%-e çenli ýuwaş peselýär */
fun duckGain(voices: List<Placed>, at: Long): Float {
    var near = 300L
    for (v in voices) near = minOf(near, maxOf(v.begin - at, at - v.begin - v.length, 0L))
    return 0.3f + 0.7f * near / 300f
}
fun Project.placed(total: Long, voice: Boolean = false): List<Placed> {
    var end = 0L
    val lane = musics.filter { it.voice == voice }.sortedBy { it.start }
    return lane.mapIndexedNotNull { i, m ->
        val begin = maxOf(m.startIn(total), end)
        val until = lane.getOrNull(i + 1)?.startIn(total) ?: total
        val length = if (m.loop && until > begin) until - begin else minOf(m.to - m.from, total - begin)
        if (length <= 0) null else { end = begin + length; Placed(m, begin, length) }
    }
}

private fun <T> JSONArray?.items(f: (JSONObject) -> T): List<T> =
    if (this == null) emptyList() else List(length()) { f(getJSONObject(it)) }

class ProjectStore(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "projects.json"))

    private val backup = AtomicFile(File(context.filesDir, "projects.backup.json"))

    /* Esasy faýl okalmasa, ätiýaçlyk nusgadan dikeldilýär */
    fun load(): List<Project> = try {
        val bytes = file.readFully()
        parse(bytes).also { runCatching { write(backup, bytes) } }
    } catch (e: Exception) {
        val bytes = try { backup.readFully() } catch (none: java.io.FileNotFoundException) {
            /* Ilkinji açylyş: iki faýl hem ýok */
            if (e is java.io.FileNotFoundException) null else throw e
        }
        if (bytes == null) emptyList()
        else parse(bytes).also { runCatching { write(file, bytes) } }
    }

    private fun parse(bytes: ByteArray): List<Project> {
        val a = JSONArray(bytes.decodeToString())
        return List(a.length()) { i ->
            val p = a.getJSONObject(i)
            val c = p.getJSONArray("clips")
            Project(p.getString("id"), p.getString("name"), List(c.length()) { j ->
                val o = c.getJSONObject(j)
                Clip(o.getString("uri"), o.getString("name"), o.optLong("dur"), o.optLong("start"), o.optLong("end"), o.optInt("transition"),
                    o.optString("mime"), o.optDouble("vol", 1.0).toFloat(), o.optLong("fin"), o.optLong("fout"),
                    o.optDouble("speed", 1.0).toFloat(), o.optInt("rot"), o.optBoolean("mirror"), o.optDouble("zoom", 1.0).toFloat(), o.optLong("cid", System.nanoTime()), o.optLong("tms", 800),
                    o.optDouble("px", 0.0).toFloat(), o.optDouble("py", 0.0).toFloat())
            }, p.optJSONArray("texts").items { t ->
                TextItem(t.getLong("id"), t.getString("text"), t.getLong("start"), t.getLong("end"),
                    t.getInt("color"), t.getInt("bg"), t.getInt("font"), t.getInt("anim"),
                    t.getDouble("y").toFloat(), t.getDouble("size").toFloat(),
                    t.optJSONArray("words").items { w -> Span(w.getLong("from"), w.getLong("to")) }, t.optDouble("x", 0.5).toFloat(), t.optInt("ol"), t.optBoolean("sh"),
                    t.optInt("al", 1), t.optDouble("sp", 0.0).toFloat(), t.optDouble("op", 1.0).toFloat(), t.optDouble("rt", 0.0).toFloat(), t.optBoolean("rd"), t.optDouble("asp", 1.0).toFloat())
            }, (p.optJSONArray("musics") ?: JSONArray().apply { p.optJSONObject("music")?.let { put(it) } }).items { m ->
                Music(m.getString("uri"), m.getString("name"), m.getLong("dur"), m.getLong("from"), m.getLong("to"),
                    m.getDouble("volume").toFloat(), m.getLong("fadeIn"), m.getLong("fadeOut"), m.optLong("at"),
                    m.optLong("mid", System.nanoTime()), m.optBoolean("voice"), m.optBoolean("loop"), m.optBoolean("duck", true))
            }, p.optJSONArray("stickers").items { k ->
                Sticker(k.getLong("id"), k.getInt("shape"), k.getLong("start"), k.getLong("end"), k.getInt("color"),
                    k.getDouble("x").toFloat(), k.getDouble("y").toFloat(), k.getDouble("size").toFloat(), k.optString("image"), k.optString("emoji"), k.optInt("anim"), k.optDouble("asp", 1.0).toFloat(), k.optString("lb"))
            }, p.optInt("format"), p.optBoolean("fill"), p.optLong("upd"), p.optBoolean("muted"))
        }
    }

    fun save(list: List<Project>) {
        val a = JSONArray()
        list.forEach { p ->
            val c = JSONArray()
            p.clips.forEach { c.put(JSONObject().put("uri", it.uri).put("name", it.name)
                .put("dur", it.durationMs).put("start", it.startMs).put("end", it.endMs).put("transition", it.transition)
                .put("mime", it.mime).put("vol", it.volume.toDouble()).put("fin", it.fadeIn).put("fout", it.fadeOut)
                .put("speed", it.speed.toDouble()).put("rot", it.rotation).put("mirror", it.mirror).put("zoom", it.zoom.toDouble()).put("cid", it.id).put("tms", it.transitionMs).put("px", it.panX.toDouble()).put("py", it.panY.toDouble())) }
            val texts = JSONArray()
            p.texts.forEach { t ->
                val words = JSONArray()
                t.words.forEach { words.put(JSONObject().put("from", it.from).put("to", it.to)) }
                texts.put(JSONObject().put("id", t.id).put("text", t.text).put("start", t.start).put("end", t.end)
                    .put("color", t.color).put("bg", t.bg).put("font", t.font).put("anim", t.anim)
                    .put("y", t.y.toDouble()).put("size", t.size.toDouble()).put("words", words).put("x", t.x.toDouble()).put("ol", t.outline).put("sh", t.shadow)
                    .put("al", t.align).put("sp", t.spacing.toDouble()).put("op", t.opacity.toDouble()).put("rt", t.rotation.toDouble()).put("rd", t.round).put("asp", t.animSpeed.toDouble()))
            }
            val musics = JSONArray()
            p.musics.forEach {
                musics.put(JSONObject().put("uri", it.uri).put("name", it.name).put("dur", it.durationMs).put("from", it.from)
                    .put("to", it.to).put("volume", it.volume.toDouble()).put("fadeIn", it.fadeIn).put("fadeOut", it.fadeOut)
                    .put("at", it.start).put("mid", it.id).put("voice", it.voice).put("loop", it.loop).put("duck", it.duck))
            }
            val stickers = JSONArray()
            p.stickers.forEach {
                stickers.put(JSONObject().put("id", it.id).put("shape", it.shape).put("start", it.start).put("end", it.end)
                    .put("color", it.color).put("x", it.x.toDouble()).put("y", it.y.toDouble()).put("size", it.size.toDouble()).put("image", it.image).put("emoji", it.emoji).put("anim", it.anim).put("asp", it.animSpeed.toDouble()).put("lb", it.label))
            }
            a.put(JSONObject().put("format", p.format).put("fill", p.fill).put("muted", p.muted).put("stickers", stickers).put("musics", musics).put("upd", p.updated).put("id", p.id).put("name", p.name).put("clips", c).put("texts", texts))
        }
        val bytes = a.toString().toByteArray()
        write(file, bytes)
        runCatching { write(backup, bytes) }
    }

    private fun write(target: AtomicFile, bytes: ByteArray) {
        val out = target.startWrite()
        try {
            out.write(bytes)
            target.finishWrite(out)
        } catch (e: Exception) {
            target.failWrite(out)
            throw e
        }
    }
}
