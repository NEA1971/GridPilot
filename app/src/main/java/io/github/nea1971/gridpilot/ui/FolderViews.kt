package io.github.nea1971.gridpilot.ui

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.nea1971.gridpilot.LauncherViewModel
import io.github.nea1971.gridpilot.R
import io.github.nea1971.gridpilot.data.AppEntry
import io.github.nea1971.gridpilot.data.Placed

/** Ordnersymbol: abgerundetes Feld mit Vorschau der ersten 4 Apps. */
@Composable
fun FolderIcon(apps: List<AppEntry>, iconSize: Dp, modifier: Modifier = Modifier) {
    val mini = iconSize * 0.38f
    Box(
        modifier
            .size(iconSize)
            .background(Color.White.copy(alpha = 0.28f), RoundedCornerShape(iconSize * 0.28f))
            .padding(iconSize * 0.08f),
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(iconSize * 0.04f)) {
            for (row in 0..1) {
                Row(horizontalArrangement = Arrangement.spacedBy(iconSize * 0.04f)) {
                    for (col in 0..1) {
                        val app = apps.getOrNull(row * 2 + col)
                        if (app != null) {
                            AppIcon(app, mini)
                        } else {
                            Spacer(Modifier.size(mini))
                        }
                    }
                }
            }
        }
    }
}

/** Geöffneter Ordner als Fenster über dem Desktop. */
@Composable
fun FolderPopup(vm: LauncherViewModel, showSheet: (SheetSpec) -> Unit) {
    val folderId = vm.openFolderId ?: return
    val f = vm.placed.firstOrNull { it.id == folderId && it.isFolder }
    if (f == null) {
        LaunchedEffect(folderId) { vm.closeFolder() }
        return
    }
    val context = LocalContext.current
    val s = vm.settings
    val drag = vm.drag
    val hidden = drag.moved && drag.source is DragSource.FromFolder
    val apps = f.folderApps.mapNotNull { vm.entryFor(it) }
    var renaming by remember(folderId) { mutableStateOf(vm.folderRenaming) }
    var text by remember(folderId) { mutableStateOf(f.folderTitle.ifBlank { vm.folderName(f) }) }

    fun commitName() {
        vm.renameFolder(f.id, text)
        renaming = false
    }

    Box(
        Modifier
            .fillMaxSize()
            .alpha(if (hidden) 0f else 1f)
            .background(Color.Black.copy(alpha = 0.45f))
            .pointerInput(folderId) { detectTapGestures { vm.closeFolder() } },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            // Textfarbe ausdrücklich setzen (sonst Schwarz wegen der durchsichtigen Hintergrundfarbe)
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 440.dp)
                // Tippen im Fenster schließt den Ordner nicht
                .pointerInput(folderId) { detectTapGestures { } },
        ) {
            Column(Modifier.padding(16.dp)) {
                if (renaming) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { commitName() }),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { commitName() }) { Text(stringResource(R.string.action_ok)) }
                    }
                } else {
                    FolderTitleRow(
                        title = vm.folderName(f),
                        onTitleClick = { renaming = true },
                        onSelectApps = { vm.folderAppsPicker = FolderRef(drawer = false, id = f.id) },
                        onRename = { renaming = true },
                        onUngroup = { context.toast(vm.ungroupFolder(f.id)) },
                    )
                }
                Spacer(Modifier.height(8.dp))

                if (apps.isEmpty()) {
                    Text(
                        stringResource(R.string.folder_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    )
                } else {
                    val cols = 4
                    Column(
                        Modifier
                            .heightIn(max = 460.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        apps.chunked(cols).forEach { rowApps ->
                            Row(Modifier.fillMaxWidth()) {
                                rowApps.forEach { app ->
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .height((s.iconSizeDp + 34).dp)
                                    ) {
                                        AppCell(
                                            app = app,
                                            iconSize = s.iconSizeDp.dp,
                                            showLabel = true,
                                            labelColor = MaterialTheme.colorScheme.onSurface,
                                            badge = vm.badgeForApp(app.key),
                                            badgeMode = s.badgeMode,
                                            modifier = Modifier.launcherItem(
                                                vm = vm,
                                                gestureKey = "${f.id}:${app.key}",
                                                source = DragSource.FromFolder(f.id, app),
                                                preview = DragPreview.App(app),
                                                onClick = {
                                                    vm.closeFolder()
                                                    context.toast(vm.launch(app))
                                                },
                                                onMenu = { showSheet(folderAppMenu(vm, f, app, context)) },
                                            ),
                                        )
                                    }
                                }
                                repeat(cols - rowApps.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun folderAppMenu(vm: LauncherViewModel, f: Placed, app: AppEntry, context: Context) = SheetSpec(
    title = app.label,
    actions = if (app.missing) listOf(
        SheetAction(context.getString(R.string.action_open_store)) { vm.launch(app) },
        SheetAction(context.getString(R.string.action_remove_from_folder)) { vm.removeFromFolder(f.id, app.key) },
    ) else listOfNotNull(
        SheetAction(context.getString(R.string.action_remove_from_folder)) { vm.removeFromFolder(f.id, app.key) },
        SheetAction(context.getString(R.string.action_app_info)) { vm.openAppInfo(app) },
        SheetAction(context.getString(R.string.action_uninstall)) { vm.uninstall(app) }.takeUnless { vm.isSelf(app) },
    ),
)

/** Menü nach langem Drücken (ohne Ziehen) auf einen Ordner. */
fun folderMenu(vm: LauncherViewModel, f: Placed, context: Context) = SheetSpec(
    title = vm.folderName(f),
    actions = listOf(
        SheetAction(context.getString(R.string.action_rename)) {
            vm.openFolder(f.id)
            vm.folderRenaming = true
        },
        SheetAction(context.getString(R.string.action_ungroup)) { context.toast(vm.ungroupFolder(f.id)) },
        SheetAction(context.getString(R.string.action_delete_folder)) { vm.removePlaced(f) },
    ),
)

/** Geöffneter Drawer-Ordner als Fenster über dem Drawer. */
@Composable
fun DrawerFolderPopup(vm: LauncherViewModel, showSheet: (SheetSpec) -> Unit) {
    val folderId = vm.openDrawerFolderId ?: return
    val f = vm.tabs.folders.firstOrNull { it.id == folderId }
    if (f == null) {
        LaunchedEffect(folderId) { vm.openDrawerFolderId = null }
        return
    }
    val context = LocalContext.current
    val s = vm.settings
    val drag = vm.drag
    // Beim Herausziehen einer App wird das Fenster unsichtbar (darunter liegt der Drawer)
    val hidden = drag.moved && drag.source is DragSource.FromDrawerFolder
    val apps = f.apps.mapNotNull { vm.entryFor(it) }.filter { it.key !in vm.hidden }

    Box(
        Modifier
            .fillMaxSize()
            .alpha(if (hidden) 0f else 1f)
            .background(Color.Black.copy(alpha = 0.45f))
            .pointerInput(folderId) { detectTapGestures { vm.openDrawerFolderId = null } },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            // Textfarbe ausdrücklich setzen (sonst Schwarz wegen der durchsichtigen Hintergrundfarbe)
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 440.dp)
                .pointerInput(folderId) { detectTapGestures { } },
        ) {
            Column(Modifier.padding(16.dp)) {
                FolderTitleRow(
                    title = vm.drawerFolderName(f),
                    onTitleClick = { vm.renameDrawerFolderId = f.id },
                    onSelectApps = { vm.folderAppsPicker = FolderRef(drawer = true, id = f.id) },
                    onRename = { vm.renameDrawerFolderId = f.id },
                    onUngroup = { vm.ungroupDrawerFolder(f.id) },
                )
                Spacer(Modifier.height(8.dp))
                val cols = 4
                Column(
                    Modifier
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    apps.chunked(cols).forEach { rowApps ->
                        Row(Modifier.fillMaxWidth()) {
                            rowApps.forEach { app ->
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height((s.iconSizeDp + 34).dp)
                                ) {
                                    AppCell(
                                        app = app,
                                        iconSize = s.iconSizeDp.dp,
                                        showLabel = true,
                                        labelColor = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.launcherItem(
                                            vm = vm,
                                            gestureKey = "df${f.id}:${app.key}",
                                            source = DragSource.FromDrawerFolder(f.id, app),
                                            preview = DragPreview.App(app),
                                            onClick = {
                                                vm.openDrawerFolderId = null
                                                context.toast(vm.launch(app))
                                            },
                                            onMenu = { showSheet(drawerFolderAppMenu(vm, f.id, app, context)) },
                                        ),
                                    )
                                }
                            }
                            repeat(cols - rowApps.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

private fun drawerFolderAppMenu(vm: LauncherViewModel, folderId: Long, app: AppEntry, context: Context) = SheetSpec(
    title = app.label,
    actions = if (app.missing) listOf(
        SheetAction(context.getString(R.string.action_open_store)) { vm.launch(app) },
        SheetAction(context.getString(R.string.action_remove_from_folder)) { vm.removeFromDrawerFolder(folderId, app.key) },
    ) else listOfNotNull(
        SheetAction(context.getString(R.string.action_remove_from_folder)) { vm.removeFromDrawerFolder(folderId, app.key) },
        SheetAction(context.getString(R.string.action_add_to_desktop)) { context.toast(vm.addToDesktop(app)) },
        SheetAction(context.getString(R.string.action_hide)) { vm.hideApp(app) },
        SheetAction(context.getString(R.string.action_app_info)) { vm.openAppInfo(app) },
        SheetAction(context.getString(R.string.action_uninstall)) { vm.uninstall(app) }.takeUnless { vm.isSelf(app) },
    ),
)

/** Welcher Ordner in der App-Auswahl bearbeitet wird. */
data class FolderRef(val drawer: Boolean, val id: Long)

/** Titelzeile im Ordnerfenster: Name (antippen = umbenennen) und Menü ⋮ oben rechts. */
@Composable
private fun FolderTitleRow(
    title: String,
    onTitleClick: () -> Unit,
    onSelectApps: () -> Unit,
    onRename: () -> Unit,
    onUngroup: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 44.dp)
                .clickable(onClick = onTitleClick)
                .padding(vertical = 8.dp),
        )
        Box(Modifier.align(Alignment.CenterEnd)) {
            TextButton(onClick = { menuOpen = true }) {
                Text("⋮", style = MaterialTheme.typography.titleLarge)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.folder_select_apps)) },
                    onClick = {
                        menuOpen = false
                        onSelectApps()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_rename)) },
                    onClick = {
                        menuOpen = false
                        onRename()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_ungroup)) },
                    onClick = {
                        menuOpen = false
                        onUngroup()
                    },
                )
            }
        }
    }
}

/** App-Auswahl für einen Ordner: alle Apps mit Häkchen; "Fertig" übernimmt die Auswahl. */
@Composable
fun FolderAppsPicker(vm: LauncherViewModel, ref: FolderRef) {
    val initial = remember(ref) {
        if (ref.drawer) vm.tabs.folders.firstOrNull { it.id == ref.id }?.apps ?: emptyList()
        else vm.placed.firstOrNull { it.id == ref.id && it.isFolder }?.folderApps ?: emptyList()
    }
    val title = remember(ref) {
        if (ref.drawer) vm.tabs.folders.firstOrNull { it.id == ref.id }?.let { vm.drawerFolderName(it) } ?: ""
        else vm.placed.firstOrNull { it.id == ref.id }?.let { vm.folderName(it) } ?: ""
    }
    var selected by remember(ref) { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    val list = remember(vm.apps, vm.hidden, query) {
        val q = query.trim()
        val all = vm.visibleApps
        if (q.isEmpty()) all else all.filter { it.label.contains(q, ignoreCase = true) }
    }
    val otherFolder = remember(vm.tabs) {
        vm.tabs.folders.flatMap { f -> f.apps.map { it to f } }.toMap()
    }

    fun done() {
        if (ref.drawer) vm.setDrawerFolderApps(ref.id, selected) else vm.setDesktopFolderApps(ref.id, selected)
        vm.folderAppsPicker = null
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.tabs_select_apps, title),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { vm.folderAppsPicker = null }) { Text(stringResource(R.string.action_cancel)) }
                TextButton(onClick = { done() }) { Text(stringResource(R.string.action_done)) }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_apps)) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.weight(1f)) {
                items(list, key = { it.key }) { app ->
                    val checked = app.key in selected
                    val toggle = {
                        selected = if (checked) selected - app.key else selected + app.key
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { toggle() }
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(app.label, maxLines = 1)
                            // Drawer-Ordner: Hinweis, wenn die App schon in einem anderen Ordner liegt
                            val other = otherFolder[app.key]
                            if (ref.drawer && !checked && other != null && other.id != ref.id) {
                                Text(
                                    stringResource(R.string.tabs_currently_in, vm.drawerFolderName(other)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Checkbox(checked = checked, onCheckedChange = { toggle() })
                    }
                }
            }
        }
    }
}
