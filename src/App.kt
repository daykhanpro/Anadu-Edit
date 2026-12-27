@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.anadu.edit.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.anadu.edit.EditorViewModel
import com.anadu.edit.data.Project
import com.anadu.edit.data.nextProjectName
import kotlinx.coroutines.delay

internal val Ink = Color(0xFF0D0D0F)
internal val Panel = Color(0xFF17171A)
internal val Raised = Color(0xFF232327)
internal val Accent = Color(0xFF7FE3C4)
private val Studio = darkColorScheme(
    primary = Accent, onPrimary = Ink, background = Ink, onBackground = Color(0xFFECECEF),
    surface = Ink, onSurface = Color(0xFFECECEF), onSurfaceVariant = Color(0xFF9A9AA2),
    primaryContainer = Color(0xFF2E3A37), secondaryContainer = Raised, onSecondaryContainer = Color(0xFFECECEF),
    surfaceVariant = Raised, surfaceContainerHigh = Panel, outlineVariant = Color(0xFF34343A)
)

@Composable
fun App(vm: EditorViewModel) = MaterialTheme(Studio) {
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) { vm.message?.let { snack.showSnackbar(it); vm.message = null } }

    LaunchedEffect(vm.deleted) {
        val text = vm.deleted ?: return@LaunchedEffect
        val result = snack.showSnackbar(text, "Yza gaýtar", duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) vm.undo()
        vm.deleted = null
    }

    /* Logo animasiyasy gorner yaly gysga garasylyar */
    var intro by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) { if (intro) { delay(2100); intro = false } }

    /* Ähli ýazgylar we ikonlar ak reňkde */
    Surface(Modifier.fillMaxSize(), color = Ink, contentColor = Color.White) {
    Box(Modifier.fillMaxSize()) {
        if (!vm.ready || intro) Splash { intro = false }
        else vm.current?.let { Editor(vm, it) } ?: Home(vm)
        if (vm.loading) Box(Modifier.fillMaxSize().background(Color(0x99000000))
            .clickable(enabled = true, onClick = {}), Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Text("Ýüklenýär…", Modifier.padding(top = 10.dp), color = Color.White)
            }
        }
        /* Ýokarda: aşakdaky gurallary ýapmaýar */
        SnackbarHost(snack, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 52.dp))
    }
    }
}

@Composable
private fun Home(vm: EditorViewModel) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var renameId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    Scaffold(
        topBar = { TopAppBar(title = { Text("Proýektler") }) },
        bottomBar = {
            Button({ creating = true }, Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp).height(48.dp),
                shape = RoundedCornerShape(10.dp)) { Icon(Icons.Default.Add, null); Text("  Täze proýekt") }
        }
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (vm.projects.isEmpty()) item {
                Column(Modifier.fillParentMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                    EmptyArt()
                    Text("Ilkinji wideoňyz üçin täze proýekt açyň.",
                        Modifier.padding(start = 16.dp, top = 24.dp, end = 16.dp), textAlign = TextAlign.Center)
                }
            }
            if (vm.projects.size > 1 || query.isNotEmpty()) item {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Gözleg") })
            }
            items(vm.projects.filter { it.name.contains(query.trim(), ignoreCase = true) }, key = { it.id }) { p ->
                ListItem(
                    headlineContent = { Text(p.name, maxLines = 1) },
                    supportingContent = {
                        val sec = p.clips.sumOf { it.lengthMs } / 1000
                        val date = if (p.updated > 0) " \u00b7 " +
                            java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.US).format(java.util.Date(p.updated)) else ""
                        Text("${p.clips.size} klip, %d:%02d".format(sec / 60, sec % 60) + date)
                    },
                    leadingContent = {
                        val context = LocalContext.current
                        val first = p.clips.firstOrNull()
                        val image by produceState<android.graphics.Bitmap?>(null, first?.uri, first?.startMs) {
                            value = first?.let { frame(context, it.uri, it.startMs) }
                        }
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)).background(Raised), Alignment.Center) {
                            image?.let {
                                Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            } ?: Icon(Icons.Default.Movie, null, tint = Accent)
                        }
                    },
                    trailingContent = {
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Menýu") }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem({ Text("Adyny üýtget") }, { menu = false; renameId = p.id })
                                DropdownMenuItem({ Text("Nusgasyny al") }, { menu = false; vm.copyProject(p.id) })
                                DropdownMenuItem({ Text("Poz", color = Color(0xFFFF6B6B)) }, { menu = false; deleteId = p.id })
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Panel),
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { vm.open(p.id) })
            }
        }
    }
    if (creating) NameDialog("Täze proýekt", nextProjectName(vm.projects), { creating = false }) { vm.create(it) }
    vm.projects.find { it.id == renameId }?.let { p ->
        NameDialog("Adyny üýtget", p.name, { renameId = null }) { vm.rename(p.id, it) }
    }
    vm.projects.find { it.id == deleteId }?.let { p ->
        Sheet(
            onDismissRequest = { deleteId = null },
            title = { Text("\"${p.name}\" pozulsynmy?") },
            confirmButton = { TextButton({ vm.delete(p.id); deleteId = null }) { Text("Poz", color = Color(0xFFFF6B6B)) } },
            dismissButton = { TextButton({ deleteId = null }) { Text("Ýatyr") } })
    }
}

@Composable
internal fun NameDialog(title: String, initial: String, close: () -> Unit, done: (String) -> Unit) {
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length)))
    }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    Sheet(
        onDismissRequest = close,
        title = { Text(title) },
        text = {
            OutlinedTextField(text, { if (it.text.length <= 40) text = it }, Modifier.focusRequester(focus), singleLine = true)
            LaunchedEffect(Unit) { delay(150); focus.requestFocus(); keyboard?.show() }
        },
        confirmButton = { TextButton({ done(text.text.trim()); close() }, enabled = text.text.isNotBlank()) { Text("Bolýar") } },
        dismissButton = { TextButton(close) { Text("Ýatyr") } })
}

