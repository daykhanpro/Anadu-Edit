@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.anadu.edit.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.anadu.edit.*
import com.anadu.edit.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val colors = listOf(-1, 0xFF000000.toInt(), 0xFFE53935.toInt(), 0xFFFFC107.toInt(), 0xFF43A047.toInt(), 0xFF1E88E5.toInt(), 0xFF8E24AA.toInt(),
    0xFFFB8C00.toInt(), 0xFFEC407A.toInt(), 0xFF00BCD4.toInt(), 0xFFC0CA33.toInt(), 0xFF795548.toInt(), 0xFF9E9E9E.toInt())

@Composable
internal fun Chips(names: List<String>, selected: Int, onSelect: (Int) -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
        names.forEachIndexed { i, n -> FilterChip(i == selected, { onSelect(i) }, { Text(n) }) }
    }

private val colorNames = listOf("Ak", "Gara", "Gyzyl", "Sary", "Ýaşyl", "Gök", "Melewşe", "Mämişi",
    "Gülgüne", "Howa reňk", "Açyk ýaşyl", "Goňur", "Çal")

@Composable
internal fun Swatches(list: List<Int>, selected: Int, more: (() -> Unit)? = null, onSelect: (Int) -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(2.dp)) {
        list.forEach { c ->
            val outline = MaterialTheme.colorScheme.run { if (c == selected) primary else outlineVariant }
            /* Basylyan yer 48dp, gorunyan tegelek 36dp */
            val name = if (c == 0) "Reňksiz" else colorNames.getOrElse(colors.indexOf(c)) { "Reňk" }
            Box(Modifier.size(48.dp).clickable { onSelect(c) }
                .semantics { contentDescription = name; this.selected = c == selected }, Alignment.Center) {
                Box(Modifier.size(36.dp).background(Color(c), CircleShape)
                    .border(if (c == selected) 3.dp else 1.dp, outline, CircleShape), Alignment.Center) {
                    if (c == 0) Text("Ø")
                }
            }
        }
        if (more != null) Box(Modifier.size(48.dp).clickable(onClickLabel = "Öz reňkim", onClick = more), Alignment.Center) {
            Box(Modifier.size(36.dp).border(1.dp, Accent, CircleShape), Alignment.Center) { Text("+", color = Accent) }
        }
    }

private val fontLabels = listOf("Adaty", "Serif", "Mono", "Golýazma", "Dar", "Erkin", "Mono serif", "Kiçi baş harp")
private val animLabels = listOf("Ýok", "Ýuwaş", "Tolkun", "Böküş", "Maşynka", "Ulalyp", "Gapdaldan", "Aşakdan")

/* Taýýar stil: harp, fon, kontur, kölege, tegelek */
private class Style(val color: Int, val bg: Int, val outline: Int, val shadow: Boolean, val round: Boolean)
private val styles = listOf(
    Style(-1, 0, 0, true, false), Style(0xFFFFC107.toInt(), 0, 0xFF000000.toInt(), false, false),
    Style(-1, 0xFF000000.toInt(), 0, false, true), Style(0xFF000000.toInt(), -1, 0, false, true),
    Style(-1, 0, 0xFF1E88E5.toInt(), true, false), Style(-1, 0xFFE53935.toInt(), 0, false, true),
    Style(-1, 0, 0xFFEC407A.toInt(), true, false), Style(0xFF00BCD4.toInt(), 0, -1, true, false))

/* Netijäniň kiçi nusgasy */
@Composable
private fun Sample(item: TextItem, selected: Boolean, label: String?, ms: Long = 1000, onClick: () -> Unit) =
    Column(Modifier.width(76.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(72.dp, 48.dp).background(Color(0xFF55555C), RoundedCornerShape(8.dp))
            .border(if (selected) 3.dp else 0.dp, if (selected) Accent else Color.Transparent, RoundedCornerShape(8.dp))) {
            drawIntoCanvas {
                drawTexts(it.nativeCanvas, size.width.toInt(), size.height.toInt(), listOf(item.copy(text = "Aa",
                    start = 0, end = 2000, words = emptyList(), x = 0.5f, y = 0.68f, size = 0.5f, rotation = 0f,
                    opacity = 1f, spacing = 0f)), ms)
            }
        }
        if (label != null) Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall)
    }

/* Ady, bahasy we slaýderi bir toparda */
@Composable
private fun Param(name: String, shown: String, value: Float, range: ClosedFloatingPointRange<Float>, set: (Float) -> Unit) =
    Column {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(name, style = MaterialTheme.typography.labelLarge)
            Text(shown, style = MaterialTheme.typography.labelLarge, color = Accent)
        }
        Slider(value, set, valueRange = range)
    }

/* Öz reňkiňi saýlamak */
@Composable
private fun Mixer(color: Int, set: (Int) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(if (color == 0) -65536 else color, it) } }
    var h by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var v by remember { mutableFloatStateOf(hsv[2]) }
    fun send() = set(android.graphics.Color.HSVToColor(floatArrayOf(h, sat, v)))
    Text("Reňk"); Slider(h, { h = it; send() }, valueRange = 0f..360f)
    Text("Doýgunlyk"); Slider(sat, { sat = it; send() })
    Text("Ýagtylyk"); Slider(v, { v = it; send() })
}

/* Bitewi saýlaw zolagy */
@Composable
private fun Segments(names: List<String>, selected: Int, onSelect: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().background(Raised, RoundedCornerShape(10.dp)).padding(3.dp)) {
        names.forEachIndexed { i, n ->
            Box(Modifier.weight(1f).height(40.dp)
                .background(if (i == selected) Accent else Color.Transparent, RoundedCornerShape(8.dp))
                .clickable { onSelect(i) }, Alignment.Center) {
                Text(n, color = if (i == selected) Ink else Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }

/* Deň aralykly 4 sütün */
@Composable
private fun Grid(count: Int, cell: @Composable (Int) -> Unit) =
    (0 until count).chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { Box(Modifier.weight(1f), Alignment.Center) { cell(it) } }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }

@Composable
fun TextDialog(vm: EditorViewModel, t: TextItem, total: Long) {
    var tab by remember { mutableIntStateOf(0) }
    var word by remember { mutableIntStateOf(-1) }
    var cut by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    /* Stil: 0 harp, 1 fon, 2 kontur renki */
    var part by remember { mutableIntStateOf(0) }
    var custom by remember { mutableStateOf(false) }
    var section by remember { mutableIntStateOf(0) }
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.4f).dp
    val keyboard = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    fun set(n: TextItem) { vm.draft = n }
    fun split(s: String) = s.trim().split(Regex("\\s+"))
    val words = split(t.text)
    val length = t.end - t.start
    val max = maxOf(total, t.end)
    fun times(a: Long, b: Long) = set(t.copy(start = a, end = b, words = if (b - a == length) t.words else emptyList()))
    val saved = vm.current?.texts?.find { it.id == t.id }
    Sheet(
        inline = true,
        compact = true,
        onDismissRequest = { vm.draft = null },
        changed = if (saved == null) t.text.isNotBlank() else saved != t,
        title = { Text("Tekst", Modifier.padding(start = 4.dp)) },
        text = {
            Column {
                TabRow(selectedTabIndex = tab, containerColor = Panel) {
                    listOf("Tekst", "Şrift", "Stil", "Animasiýa").forEachIndexed { i, n ->
                        Tab(tab == i, { tab = i }, text = { Text(n, maxLines = 1) })
                    }
                }
                Column(Modifier.fillMaxWidth().height(if (keyboard) 140.dp else maxHeight)
                    .verticalScroll(key(tab) { rememberScrollState() }).padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                    when (tab) {
                        0 -> {
                            OutlinedTextField(t.text, {
                                cut = it.length > 200 || it.count { c -> c == '\n' } > 5
                                val s = it.take(200).split('\n').take(6).joinToString("\n")
                                set(t.copy(text = s, words = if (split(s).size == words.size) t.words else emptyList()))
                            }, Modifier.fillMaxWidth(), label = { Text("Tekst") }, maxLines = 4, isError = cut, supportingText = {
                                Text(if (cut) "Iň köp 200 harp we 6 setir" else "${t.text.length}/200")
                            })
                            Row(Modifier.fillMaxWidth(), Arrangement.Center) {
                                listOf(Icons.AutoMirrored.Filled.FormatAlignLeft to "Çepe", Icons.Default.FormatAlignCenter to "Merkeze",
                                    Icons.AutoMirrored.Filled.FormatAlignRight to "Saga").forEachIndexed { i, (icon, name) ->
                                    IconButton({ set(t.copy(align = i)) }) {
                                        Icon(icon, name, tint = if (t.align == i) Accent else Color.White)
                                    }
                                }
                            }
                            Head("Wagt")
                            TimeStep("Başy", t.start, vm::now) { times(it.coerceIn(0, t.end - 200), t.end) }
                            TimeStep("Soňy", t.end, vm::now) { times(t.start, it.coerceIn(t.start + 200, max)) }
                            TextButton({ more = !more }) { Text(if (more) "Goşmaça ▴" else "Goşmaça ▾") }
                            if (more) {
                                Text("Sözüň wagty")
                                if (t.text.isBlank()) Text("Ilki tekst ýazyň", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                else Chips(words, word) { word = it }
                                if (t.text.isNotBlank() && word in words.indices) {
                                    val spans = if (t.words.size == words.size) t.words else List(words.size) { Span(0, length) }
                                    val s = spans[word]
                                    Text("%.1f – %.1f s".format(s.from / 1000f, s.to / 1000f))
                                    RangeSlider(s.from.toFloat()..s.to.toFloat(), { r ->
                                        set(t.copy(words = spans.mapIndexed { i, old ->
                                            if (i == word) Span(r.start.toLong(), r.endInclusive.toLong()) else old
                                        }))
                                    }, valueRange = 0f..length.toFloat())
                                }
                            }
                        }
                        1 -> Grid(6) { i -> Sample(t.copy(font = i, anim = 0), t.font == i, fontLabels[i]) { set(t.copy(font = i)) } }
                        2 -> {
                            Segments(listOf("Taýýar", "Reňk", "Ölçeg"), section) { section = it }
                            when (section) {
                                0 -> Grid(styles.size) { i ->
                                    val s = styles[i]
                                    val styled = t.copy(color = s.color, bg = s.bg, outline = s.outline, shadow = s.shadow, round = s.round)
                                    Sample(styled.copy(anim = 0), styled == t, null) { custom = false; set(styled) }
                                }
                                1 -> {
                                    Chips(listOf("Harp", "Fon", "Kontur"), part) { part = it; custom = false }
                                    val color = when (part) { 0 -> t.color; 1 -> t.bg; else -> t.outline }
                                    fun paint(c: Int) = set(when (part) { 0 -> t.copy(color = c); 1 -> t.copy(bg = c); else -> t.copy(outline = c) })
                                    Swatches(if (part == 0) colors else listOf(0) + colors, color, { custom = !custom }) { custom = false; paint(it) }
                                    if (custom) key(part) { Mixer(color) { paint(it) } }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilterChip(t.shadow, { set(t.copy(shadow = !t.shadow)) }, { Text("Kölege") })
                                        FilterChip(t.round, { set(t.copy(round = !t.round)) }, { Text("Tegelek fon") })
                                    }
                                }
                                else -> {
                                    Param("Ölçeg", "${(t.size / 0.08f * 100).toInt()}%", t.size, 0.04f..0.18f) { set(t.copy(size = it)) }
                                    Param("Aýdyňlyk", "${(t.opacity * 100).toInt()}%", t.opacity, 0.1f..1f) { set(t.copy(opacity = it)) }
                                    Param("Aýlaw", "${t.rotation.toInt()}°", t.rotation, -180f..180f) {
                                        set(t.copy(rotation = if (kotlin.math.abs(it) < 4f) 0f else it))
                                    }
                                }
                            }
                        }
                        else -> {
                            var clock by remember { mutableLongStateOf(0L) }
                            LaunchedEffect(Unit) { while (true) { clock = (clock + 50) % 2000; kotlinx.coroutines.delay(50) } }
                            Grid(animLabels.size) { i -> Sample(t.copy(anim = i), t.anim == i, animLabels[i], clock) { set(t.copy(anim = i)) } }
                        }
                    }
                }
            }
        },
        confirmButton = {
            IconButton({
                val clean = t.text.split('\n').joinToString("\n") { it.trim().replace(Regex(" +"), " ") }.trim()
                vm.saveText(t.copy(text = clean))
                vm.draft = null
            }, enabled = t.text.isNotBlank()) {
                Icon(Icons.Default.Check, "Ýatda sakla", tint = if (t.text.isNotBlank()) Accent else Color.Gray)
            }
        },
        delete = if (saved != null) { { vm.deleteText(t.id); vm.draft = null } } else null)
}

/* Takyk wagt: 0.1 s adim ya-da hazirki pursat */
@Composable
internal fun TimeStep(label: String, value: Long, now: () -> Long, set: (Long) -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("$label: %.1f s".format(value / 1000f), Modifier.weight(1f))
        TextButton({ set(value - 100) }) { Text("-0.1") }
        TextButton({ set(value + 100) }) { Text("+0.1") }
        TextButton({ set(now()) }) { Text("Şu wagt") }
    }
