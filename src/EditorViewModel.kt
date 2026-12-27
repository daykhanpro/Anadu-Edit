package com.anadu.edit

import android.app.Application
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.anadu.edit.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.io.File

/* Trim wagtynda görkezilýän kadr we täze dowamlylyk */
data class Trim(val id: Long, val uri: String, val image: Boolean, val ms: Long, val length: Long, val rotation: Int)

class EditorViewModel(app: Application, private val state: SavedStateHandle) : AndroidViewModel(app) {
    private val store = ProjectStore(app)
    private val lock = Mutex()
    var projects by mutableStateOf(emptyList<Project>()); private set
    var openId by mutableStateOf(state.get<String>("open")); private set
    var message by mutableStateOf<String?>(null)
    var ready by mutableStateOf(false); private set
    private var canSave = true
    private val media = File(app.filesDir, "media")
    private val opened = System.currentTimeMillis()
    val current get() = projects.find { it.id == openId }

    val player = ExoPlayer.Builder(app).build().apply {
        addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                message = "Wideony açyp bolmady: fayl pozulan ýa-da goldanmaýar"
            }
        })
    }

    init {
        viewModelScope.launch {
            launch { delay(1); syncMusic() }
            try {
                projects = withContext(Dispatchers.IO) { store.load() }
            } catch (e: Exception) {
                canSave = false
                message = "Proýektleri okap bolmady"
            }
            if (canSave) withContext(Dispatchers.IO) { cleanMedia(projects) }
            ready = true
            preview()
            repair()
        }
    }

    private fun update(list: List<Project>) {
        projects = list
        if (!canSave) { message = "Ýatda saklanmaýar: köne maglumat okalmady"; return }
        viewModelScope.launch {
            try {
                lock.withLock { withContext(Dispatchers.IO) { store.save(projects) } }
            } catch (e: Exception) {
                message = "Ýatda saklap bolmady: boş ýeri barlaň"
            }
        }
    }

    private val undoStack = ArrayDeque<Project>()
    private val redoStack = ArrayDeque<Project>()
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set

    var clipTap by mutableStateOf(0)
    fun open(id: String?) {
        stopRecording()
        clipTap = 0
        openId = id; state["open"] = id
        deleted = null; selected = null
        undoStack.clear(); redoStack.clear(); flags(); draft = null; sticker = null
        preview()
        repair()
    }
    fun create(name: String) {
        val p = Project(UUID.randomUUID().toString(), name, updated = System.currentTimeMillis())
        update(listOf(p) + projects); open(p.id)
    }
    fun rename(id: String, name: String) = update(projects.map { if (it.id == id) it.copy(name = name, updated = System.currentTimeMillis()) else it })
    fun copyProject(id: String) {
        val p = projects.find { it.id == id } ?: return
        update(listOf(p.copy(id = UUID.randomUUID().toString(), name = p.name.take(32) + " (nusga)",
            updated = System.currentTimeMillis())) + projects)
    }
    fun delete(id: String) = update(projects.filterNot { it.id == id })

    fun import(uris: List<Uri>) {
        val id = openId ?: return
        viewModelScope.launch {
            loading = true
            val clips = try { withContext(Dispatchers.IO) { uris.mapNotNull(::readClip) } } finally { loading = false }
            if (clips.size < uris.size) message = "Käbir fayllary açyp bolmady"
            if (clips.isNotEmpty() && openId == id) edit(current?.clips.orEmpty() + clips)
        }
    }

    private fun duration(uri: Uri): Long {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(getApplication<Application>(), uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0
        } catch (e: Exception) { 0 } finally { r.release() }
    }

    private fun readClip(uri: Uri): Clip? = try {
        val cr = getApplication<Application>().contentResolver
        val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        val type = cr.getType(uri).orEmpty()
        val file = copyMedia(uri, name)
        val local = Uri.fromFile(file).toString()
        if (type.startsWith("image/")) Clip(local, name ?: "Surat", 30_000, endMs = 3000, mime = type)
        else {
            val d = duration(Uri.fromFile(file))
            if (d > 0) Clip(local, name ?: "Wideo", d) else { file.delete(); null }
        }
    } catch (e: Exception) { null }

    /* Asyl faýl pozulsa hem proýekt işlär ýaly nusgasy saklanýar */
    private fun copyMedia(uri: Uri, name: String?): File {
        media.mkdirs()
        val ext = name?.substringAfterLast('.', "").orEmpty()
        val file = File(media, UUID.randomUUID().toString() + if (ext.isEmpty()) "" else ".$ext")
        try {
            getApplication<Application>().contentResolver.openInputStream(uri)!!.use { input ->
                file.outputStream().use { input.copyTo(it) }
            }
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        return file
    }

    /* Hiç bir proýektde ulanylmaýan nusgalary pozýar */
    private fun cleanMedia(list: List<Project>) {
        val used = list.flatMap { p -> p.clips.map { it.uri } + p.musics.map { it.uri } + p.stickers.map { it.image } }
            .mapNotNull { Uri.parse(it).lastPathSegment }.toSet()
        media.listFiles()?.forEach { if (it.name !in used && it.lastModified() < opened) it.delete() }
    }

    /* 1-nji tapgyrda saklanan klipleriň dowamlylygyny dolduryar */
    private fun repair() {
        val p = current ?: return
        if (p.clips.none { it.durationMs <= 0 }) return
        viewModelScope.launch {
            val fixed = withContext(Dispatchers.IO) {
                p.clips.mapNotNull {
                    if (it.durationMs > 0) it else {
                        val d = duration(Uri.parse(it.uri))
                        if (d > 0) Clip(it.uri, it.name, d) else null
                    }
                }
            }
            if (fixed.size < p.clips.size) message = "Käbir wideo tapylmady"
            if (openId == p.id) { setClips(fixed); preview() }
        }
    }

    private fun setClips(clips: List<Clip>) =
        update(projects.map { if (it.id == openId) it.copy(clips = clips) else it })

    private fun flags() { canUndo = undoStack.isNotEmpty(); canRedo = redoStack.isNotEmpty() }

    var draft by mutableStateOf<TextItem?>(null)
    var trimming by mutableStateOf<Trim?>(null)

    private val musicPlayer = ExoPlayer.Builder(app).build().apply {
        addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { message = "Aýdymy açyp bolmady" }
        })
    }

    var sticker by mutableStateOf<Sticker?>(null)

    /* Wideonyň üstüne surat */
    fun importPicture(uri: Uri, at: Long) {
        val id = openId ?: return
        viewModelScope.launch {
            val clip = withContext(Dispatchers.IO) { readClip(uri) }
            if (clip == null || !clip.isImage) { message = "Suraty açyp bolmady"; return@launch }
            if (openId == id) sticker = Sticker(System.currentTimeMillis(), 0, at, at + 3000, size = 0.4f, image = clip.uri)
        }
    }

    var recording by mutableStateOf(false); private set
    private var recorder: android.media.MediaRecorder? = null
    private var voiceFile: File? = null
    private var voiceAt = 0L
    private var voiceProject: String? = null

    fun startRecording(at: Long) {
        if (recording) return
        media.mkdirs()
        val file = File(media, UUID.randomUUID().toString() + ".m4a")
        @Suppress("DEPRECATION")
        val r = android.media.MediaRecorder()
        try {
            r.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(2)
            r.setAudioSamplingRate(48_000)
            r.setAudioEncodingBitRate(128_000)
            r.setOutputFile(file.path)
            r.prepare()
            r.start()
        } catch (e: Exception) {
            r.release(); file.delete()
            message = "Ses ýazyp bolmady"
            return
        }
        recorder = r; voiceFile = file; voiceAt = at; voiceProject = openId
        recording = true
        player.volume = 0f
        player.play()
    }

    fun stopRecording() {
        val r = recorder ?: return
        recorder = null
        recording = false
        player.pause()
        val file = voiceFile ?: return
        val ok = try { r.stop(); true } catch (e: Exception) { false } finally { r.release() }
        val length = if (ok) duration(Uri.fromFile(file)) else 0L
        val p = current
        if (length < 500 || p == null || p.id != voiceProject) { file.delete(); return }
        commit(p.copy(musics = p.musics + Music(Uri.fromFile(file).toString(), "Ses ýazgysy", length,
            volume = 1f, fadeIn = 0, fadeOut = 0, start = voiceAt, voice = true)))
    }
    var selected by mutableStateOf<Long?>(null)
    var loading by mutableStateOf(false); private set
    /* Pozulandan soň "Yza gaýtar" hödürlenýär */
    var deleted by mutableStateOf<String?>(null)
    var clipDraft by mutableStateOf<Clip?>(null)
    var moving by mutableStateOf<Any?>(null)
    fun saveSticker(s: Sticker) {
        current?.let { p -> commit(p.copy(stickers = p.stickers.filterNot { it.id == s.id } + s)) }
    }
    fun deleteSticker(id: Long) {
        current?.let { p -> if (p.stickers.any { it.id == id }) { commit(p.copy(stickers = p.stickers.filterNot { it.id == id })); deleted = "Stiker pozuldy" } }
    }
    /* Media uytgemeyar: player tazeden yuklenmeyar */
    fun setTransition(i: Int, type: Int, ms: Long, all: Boolean = false) {
        val p = current ?: return
        commit(p.copy(clips = p.clips.mapIndexed { n, c ->
            if (n == i || (all && n < p.clips.lastIndex)) c.copy(transition = type, transitionMs = ms) else c
        }))
    }

    fun playTransition(i: Int) {
        val clips = current?.clips.orEmpty()
        val c = clips.getOrNull(i) ?: return
        val inside = (c.lengthMs - c.transitionMs / 2 - 500).coerceAtLeast(0)
        player.seekTo(i, (inside * c.speed).toLong())
        player.play()
    }

    fun updateClip(i: Int, c: Clip) = edit(current?.clips.orEmpty().mapIndexed { n, old -> if (n == i) c else old }, i)
    /* page 0: ses, 1: tizlik; suratlar uytgemeyar */
    fun updateAll(c: Clip, page: Int) = edit(current?.clips.orEmpty().map {
        if (it.isImage) it
        else if (page == 0) it.copy(volume = c.volume, fadeIn = c.fadeIn, fadeOut = c.fadeOut)
        else it.copy(speed = c.speed)
    })
    /* Saz eşidiler ýaly wideonyň sesini peseltmek */
    fun quietVideo(on: Boolean) = edit(current?.clips.orEmpty().map {
        if (it.isImage) it else it.copy(volume = if (on) 0.3f else 1f)
    })
    /* Ähli klipleriň sesi: aýratyn sazlamalar saklanýar */
    fun toggleMute() { current?.let { commit(it.copy(muted = !it.muted)) } }
    fun setFormat(format: Int, fill: Boolean) { current?.let { commit(it.copy(format = format, fill = fill)) } }

    /* m == null: aydym pozulyar */
    fun setMusic(id: Long, m: Music?) {
        val p = current ?: return
        if (p.musics.none { it.id == id }) return
        if (m == null) deleted = "Saz pozuldy"
        commit(p.copy(musics = p.musics.mapNotNull { if (it.id == id) m else it }))
    }

    /* Aydym calsylanda saklanjak ses sazlamalary */
    var keepSound: Music? = null

    fun importMusic(uri: Uri, replace: Long? = null, at: Long = 0) {
        val id = openId ?: return
        viewModelScope.launch {
            val clip = withContext(Dispatchers.IO) { readClip(uri) }
            val p = current
            if (clip == null) { message = "Ses faylyny açyp bolmady"; return@launch }
            val sound = clip.mime.isEmpty() && withContext(Dispatchers.IO) { hasAudio(Uri.parse(clip.uri)) }
            if (!sound) { message = "Bu faýlda ses ýok"; return@launch }
            if (p == null || openId != id) return@launch
            val old = p.musics.find { it.id == replace }
            val total = p.clips.sumOf { it.lengthMs }
            val start = old?.start ?: at.coerceIn(0, maxOf(0L, total - 500))
            var music = Music(clip.uri, clip.name, clip.durationMs, start = start)
            if (old != null) {
                val from = keepSound?.takeIf { it.id == old.id } ?: old
                music = music.copy(id = old.id, volume = from.volume, fadeIn = from.fadeIn, fadeOut = from.fadeOut, voice = old.voice, loop = old.loop, duck = old.duck)
            }
            val changed = p.copy(musics = p.musics.filterNot { it.id == replace } + music)
            /* Täze saz başga sazy wideodan daşary süýşürmeli däl */
            if (old == null && changed.placed(total).size <= p.placed(total).size) {
                message = "Saz üçin boş ýer ýok: başga ýeri saýlaň ýa-da sazy gysgaldyň"; return@launch
            }
            commit(changed)
        }
    }

    private fun hasAudio(uri: Uri): Boolean {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(getApplication<Application>(), uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != null
        } catch (e: Exception) { false } finally { r.release() }
    }

    private val voicePlayer = ExoPlayer.Builder(app).build()

    private suspend fun syncMusic() {
        val loaded = arrayOfNulls<String>(2)
        while (true) {
            val p = current
            val c = p?.clips?.getOrNull(player.currentMediaItemIndex)?.let { s -> clipDraft?.takeIf { it.id == s.id } ?: s }
            if (c != null) {
                if (player.playbackParameters.speed != c.speed) player.setPlaybackSpeed(c.speed)
                player.volume = if (recording || p?.muted == true) 0f else c.gain((player.currentPosition / c.speed).toLong())
            }
            val at = p?.let {
                it.clips.take(player.currentMediaItemIndex).sumOf { clip -> clip.lengthMs } +
                    (player.currentPosition / (c?.speed ?: 1f)).toLong()
            } ?: 0L
            listOf(musicPlayer, voicePlayer).forEachIndexed { lane, audio ->
                /* Hazirki ya-da indiki aydym */
                val next = p?.placed(p.clips.sumOf { it.lengthMs }, lane == 1)?.firstOrNull { at < it.begin + it.length }
                val m = next?.music
                val key = m?.let { "${it.id} ${it.uri} ${it.from} ${it.to} ${it.loop}" }
                if (key != loaded[lane]) {
                    loaded[lane] = key
                    audio.clearMediaItems()
                    if (m != null) {
                        audio.setMediaItem(Clip(m.uri, m.name, m.durationMs, m.from, m.to).mediaItem())
                        audio.repeatMode = if (m.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                        audio.prepare()
                    }
                }
                val inside = if (next != null) at - next.begin else -1L
                if (next != null && m != null && player.isPlaying && !recording && inside >= 0) {
                    val position = if (m.loop) inside % (m.to - m.from).coerceAtLeast(1) else inside
                    if (kotlin.math.abs(audio.currentPosition - position) > 300) audio.seekTo(position)
                    audio.volume = m.gain(inside, next.length) *
                        (if (lane == 0 && m.duck) duckGain(p.placed(p.clips.sumOf { it.lengthMs }, true), at) else 1f)
                    audio.play()
                } else audio.pause()
            }
            delay(50)
        }
    }

    /* Tekst we stikerler öz klipi bilen süýşýär */
    private fun follow(old: List<Clip>, new: List<Clip>, at: Long): Long {
        var begin = 0L
        for (c in old) {
            if (at < begin + c.lengthMs) {
                val src = c.startMs + ((at - begin) * c.speed).toLong()
                fun has(n: Clip) = src >= n.startMs && src < n.endMs
                val ids = old.map { it.id }
                val n = new.find { it.id == c.id && has(it) }
                    ?: new.find { it.id !in ids && it.uri == c.uri && has(it) }
                    ?: new.find { it.id == c.id }
                    ?: return begin.coerceAtMost(new.sumOf { it.lengthMs })
                val inside = ((src.coerceIn(n.startMs, n.endMs) - n.startMs) / n.speed).toLong()
                return new.takeWhile { it !== n }.sumOf { it.lengthMs } + inside
            }
            begin += c.lengthMs
        }
        return at
    }

    fun duplicate(i: Int) {
        val list = current?.clips.orEmpty().toMutableList()
        val c = list.getOrNull(i) ?: return
        list.add(i + 1, c.copy(id = System.nanoTime()))
        edit(list, i + 1)
    }

    /* Panel acylandaky yagday: "Ýatyr" basylsa yzyna gaytarylyar */
    private var mark: Triple<Project, List<Project>, List<Project>>? = null
    fun beginChange() { mark = current?.let { Triple(it, undoStack.toList(), redoStack.toList()) } }
    fun cancelChange() {
        val (old, undos, redos) = mark ?: return
        mark = null
        if (current?.id != old.id || current == old) return
        undoStack.clear(); undoStack.addAll(undos)
        redoStack.clear(); redoStack.addAll(redos)
        flags()
        update(projects.map { if (it.id == old.id) old else it })
    }

    private fun commit(changed: Project) {
        val old = current ?: return
        var next = changed
        if (old.clips != next.clips) next = next.copy(
            texts = next.texts.map { val s = follow(old.clips, next.clips, it.start); it.copy(start = s, end = s + it.end - it.start) },
            stickers = next.stickers.map { val s = follow(old.clips, next.clips, it.start); it.copy(start = s, end = s + it.end - it.start) })
        if (old == next) return
        next = next.copy(updated = System.currentTimeMillis())
        undoStack.addLast(old)
        if (undoStack.size > 50) undoStack.removeFirst()
        redoStack.clear(); flags()
        update(projects.map { if (it.id == next.id) next else it })
    }

    private fun edit(clips: List<Clip>, index: Int = player.currentMediaItemIndex, pos: Long = 0) {
        val old = current ?: return
        if (old.clips == clips) return
        commit(old.copy(clips = clips)); preview(index, pos)
    }

    fun saveText(t: TextItem) {
        val p = current ?: return
        commit(p.copy(texts = p.texts.filterNot { it.id == t.id } + t))
    }
    fun deleteText(id: Long) {
        val p = current ?: return
        if (p.texts.any { it.id == id }) { commit(p.copy(texts = p.texts.filterNot { it.id == id })); deleted = "Tekst pozuldy" }
    }

    fun undo() = step(undoStack, redoStack)
    fun redo() = step(redoStack, undoStack)
    private fun step(from: ArrayDeque<Project>, to: ArrayDeque<Project>) {
        val now = current ?: return
        val next = from.removeLastOrNull() ?: return
        to.addLast(now); flags()
        update(projects.map { if (it.id == next.id) next.copy(name = now.name) else it })
        if (next.clips != now.clips) preview(player.currentMediaItemIndex)
    }

    fun removeClip(i: Int) { edit(current?.clips.orEmpty().filterIndexed { n, _ -> n != i }, i); deleted = "Klip pozuldy" }

    fun move(i: Int, by: Int) {
        val list = current?.clips.orEmpty().toMutableList()
        if (i !in list.indices || i + by !in list.indices) return
        list.add(i + by, list.removeAt(i))
        edit(list, i + by)
    }

    fun trim(i: Int, start: Long, end: Long) {
        val list = current?.clips.orEmpty().toMutableList()
        val c = list.getOrNull(i) ?: return
        if (end - start < MIN_MS) { message = "Klip örän gysga"; return }
        list[i] = c.copy(startMs = start, endMs = end)
        edit(list, i)
    }

    fun split() {
        val list = current?.clips.orEmpty().toMutableList()
        val i = player.currentMediaItemIndex
        val c = list.getOrNull(i) ?: return
        val at = c.startMs + player.currentPosition
        if (at - c.startMs < MIN_MS || c.endMs - at < MIN_MS) { message = "Bölmek üçin klipiň ortarak ýerini saýlaň"; return }
        list[i] = c.copy(endMs = at, transition = 0)
        list.add(i + 1, c.copy(startMs = at, id = System.nanoTime()))
        edit(list, i + 1)
    }

    fun select(index: Int, pos: Long = 0) = player.seekTo(index, pos)

    /* Timeline boyunca hazirki wagt (ms) */
    fun now(): Long {
        val clips = current?.clips.orEmpty()
        val i = player.currentMediaItemIndex
        val speed = clips.getOrNull(i)?.speed ?: 1f
        return clips.take(i).sumOf { it.lengthMs } + (player.currentPosition / speed).toLong()
    }

    private fun preview(index: Int = 0, pos: Long = 0) {
        val clips = current?.clips.orEmpty()
        val items = clips.filter { it.durationMs > 0 }.map { it.mediaItem() }
        player.setMediaItems(items, index.coerceIn(0, maxOf(items.lastIndex, 0)), pos)
        player.prepare()
    }

    override fun onCleared() { recorder?.release(); player.release(); musicPlayer.release(); voicePlayer.release() }

    private companion object { const val MIN_MS = 200L }
}
