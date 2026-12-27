package com.anadu.edit.ui

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.anadu.edit.ExportState
import com.anadu.edit.ExportViewModel

@Composable
fun ExportDialog(project: com.anadu.edit.data.Project, vm: ExportViewModel = viewModel(), close: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("ui", android.content.Context.MODE_PRIVATE)
    var side by rememberSaveable { mutableIntStateOf(prefs.getInt("side", 720)) }
    var fps by rememberSaveable { mutableIntStateOf(prefs.getInt("fps", 30)) }
    val state = vm.state
    val view = LocalView.current
    DisposableEffect(state is ExportState.Running) {
        view.keepScreenOn = state is ExportState.Running
        onDispose { view.keepScreenOn = false }
    }
    fun dismiss() { vm.cancel(); close() }
    fun send(intent: Intent) {
        try {
            context.startActivity(Intent.createChooser(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
        } catch (e: Exception) {
            android.widget.Toast.makeText(context, "Muny açýan programma ýok", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    var ask by remember { mutableStateOf(false) }
    val started = remember(state is ExportState.Running) { android.os.SystemClock.elapsedRealtime() }
    if (ask && state !is ExportState.Running) ask = false
    Sheet(
        onDismissRequest = { dismiss() },
        properties = DialogProperties(
            dismissOnClickOutside = false,
            dismissOnBackPress = state !is ExportState.Running),
        title = { Text("Eksport") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (state) {
                    is ExportState.Idle -> {
                        val seconds = project.clips.sumOf { it.lengthMs } / 1000.0
                        val size = seconds * (com.anadu.edit.bitrate(side) * 125_000 + 16_000) / 1_000_000
                        Text("Takmyny ölçeg: %.0f MB".format(maxOf(1.0, size)))
                        Text("Wideonyň hili")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(480, 720, 1080).forEach { FilterChip(side == it, { side = it }, { Text("${it}p") }) }
                        }
                        Text("Iň ýokary FPS")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(24, 30, 60).forEach { FilterChip(fps == it, { fps = it }, { Text("$it") }) }
                        }
                    }
                    is ExportState.Running -> {
                        LinearProgressIndicator(progress = { state.percent / 100f }, modifier = Modifier.fillMaxWidth())
                        Text("${state.percent}% — programmany doly ýapmaň")
                        if (state.percent >= 5) {
                            val left = (android.os.SystemClock.elapsedRealtime() - started) *
                                (100 - state.percent) / state.percent / 1000
                            Text("Galan wagt: takmynan %d:%02d".format(left / 60, left % 60))
                        }
                    }
                    is ExportState.Done -> Text("Taýýar! Movies/Ana-Du Edit bukjasynda saklandy.")
                    is ExportState.Failed -> Text(state.reason)
                }
            }
        },
        confirmButton = {
            when (state) {
                is ExportState.Idle -> TextButton({ prefs.edit().putInt("side", side).putInt("fps", fps).apply(); vm.start(project, side, fps) }) { Text("Başla") }
                is ExportState.Done -> Row {
                    TextButton({ send(Intent(Intent.ACTION_VIEW).setDataAndType(state.uri, "video/mp4")) }) { Text("Aç") }
                    TextButton({ send(Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, state.uri)) }) { Text("Paýlaş") }
                }
                is ExportState.Failed -> TextButton({ vm.start(project, side, fps) }) { Text("Täzeden synanyş") }
                else -> {}
            }
        },
        dismissButton = {
            TextButton({ if (state is ExportState.Running) ask = true else dismiss() }) { Text(if (state is ExportState.Running) "Ýatyr" else "Ýap") }
        })
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("Eksport togtadylsynmy?") },
        text = { Text("Şu wagta çenli edilen iş ýitýär.") },
        confirmButton = { TextButton({ ask = false; dismiss() }) { Text("Togtat") } },
        dismissButton = { TextButton({ ask = false }) { Text("Dowam et") } })
}
