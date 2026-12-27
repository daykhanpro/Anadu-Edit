package com.anadu.edit.ui

import androidx.activity.compose.BackHandler
import androidx.compose.ui.zIndex
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalConfiguration
import android.content.res.Configuration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

/* Açyk paneliň beýikligi (px): redaktor preview-ni şondan ýokarda goýýar */
internal var sheetHeight by mutableIntStateOf(0)

/* CapCut ýaly aşakdan çykýan panel; preview görnüp durýar */
@Composable
fun Sheet(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit = {},
    title: @Composable () -> Unit = {},
    text: @Composable () -> Unit = {},
    properties: DialogProperties = DialogProperties(),
    changed: Boolean = false,
    delete: (() -> Unit)? = null,
    /* inline: aynasyz panel, preview-a degip bolyar */
    inline: Boolean = false,
    /* compact: ✕ we ✓ ýokarda, aşaky setir ýok */
    compact: Boolean = false
) {
    var ask by remember { mutableStateOf(false) }
    fun dismiss() { if (changed) ask = true else onDismissRequest() }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val align = if (landscape) Alignment.BottomEnd else Alignment.BottomCenter
    DisposableEffect(Unit) { onDispose { sheetHeight = 0 } }
    val panel: @Composable () -> Unit = {
        Surface(Modifier.fillMaxWidth(if (landscape) 0.5f else 1f).onSizeChanged { sheetHeight = if (landscape) 0 else it.height }, color = Panel, contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)) {
            Column(Modifier.navigationBarsPadding().imePadding()
                .then(if (landscape) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 14.dp, vertical = 8.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp)))
                /* "Poz" ýokarda: "Ýatyr" bilen ýalňyş basylmaz ýaly */
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (compact) IconButton({ dismiss() }) { Icon(Icons.Default.Close, "Ýap") }
                    Box(Modifier.weight(1f)) {
                        ProvideTextStyle(MaterialTheme.typography.titleSmall) { title() }
                    }
                    if (delete != null) IconButton(delete) {
                        Icon(Icons.Default.Delete, "Poz", tint = MaterialTheme.colorScheme.error)
                    }
                    if (compact) confirmButton()
                }
                text()
                if (!compact) {
                    HorizontalDivider(Modifier.padding(top = 6.dp), color = Raised)
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { dismissButton(); confirmButton() }
                }
            }
        }
    }
    if (inline) {
        BackHandler { dismiss() }
        Box(Modifier.fillMaxSize().zIndex(5f), align) { panel() }
    } else Dialog({ dismiss() }, DialogProperties(
        dismissOnBackPress = properties.dismissOnBackPress,
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0.15f) }
        Box(Modifier.fillMaxSize(), align) {
            Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null) {
                if (properties.dismissOnClickOutside) dismiss()
            })
            panel()
        }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("Üýtgeşmeler saklanmady") },
        text = { Text("Saklamazdan ýapylsynmy?") },
        confirmButton = { TextButton({ ask = false; onDismissRequest() }) { Text("Saklamazdan ýap") } },
        dismissButton = { TextButton({ ask = false }) { Text("Dowam et") } })
}
