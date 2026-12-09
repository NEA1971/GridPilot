package io.github.nea1971.gridpilot.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nea1971.gridpilot.LauncherViewModel
import io.github.nea1971.gridpilot.R
import io.github.nea1971.gridpilot.data.DrawerTab
import io.github.nea1971.gridpilot.data.OTHER_TAB_ID
import io.github.nea1971.gridpilot.data.TabMode

/** Einstellungsseite "Drawer-Reiter": anlegen, umbenennen, löschen, Reihenfolge, Apps zuordnen. */
@Composable
fun TabsSettingsScreen(vm: LauncherViewModel) {
    var renameTab by remember { mutableStateOf<DrawerTab?>(null) }
    var appsForTab by remember { mutableStateOf<DrawerTab?>(null) }
    var confirmAuto by remember { mutableStateOf(false) }
    val byTab = remember(vm.apps, vm.tabs, vm.hidden) { vm.appsByTab() }

    val pickTab = appsForTab
    if (pickTab != null) {
        BackHandler { appsForTab = null }
        TabAppsPicker(vm, pickTab, onClose = { appsForTab = null })
        return
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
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
                    stringResource(R.string.tabs_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { vm.tabsSettingsOpen = false }) { Text(stringResource(R.string.action_done)) }
            }
            Text(
                stringResource(R.string.tabs_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            HorizontalDivider(Modifier.padding(top = 8.dp))

            LazyColumn(Modifier.weight(1f)) {
                items(byTab.size, key = { byTab[it].first.id }) { i ->
                    val (tab, list) = byTab[i]
                    TabItem(
                        vm = vm,
                        tab = tab,
                        count = list.size,
                        canUp = i > 0,
                        canDown = i < byTab.size - 1,
                        onRename = { renameTab = tab },
                        onApps = { appsForTab = tab },
                    )
                    HorizontalDivider()
                }
                item(key = "buttons") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val id = vm.addTab()
                                renameTab = vm.tabs.tabs.firstOrNull { it.id == id }
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.tabs_new)) }
                        if (vm.tabMode == TabMode.CATEGORY) {
                            OutlinedButton(
                                onClick = { confirmAuto = true },
                                modifier = Modifier.weight(1f),
                            ) { Text(stringResource(R.string.tabs_auto)) }
                        }
                    }
                }
            }
        }
    }

    renameTab?.let { tab ->
        var text by remember(tab.id) { mutableStateOf(vm.tabName(tab)) }
        AlertDialog(
            onDismissRequest = { renameTab = null },
            title = { Text(stringResource(R.string.action_rename)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.tabs_name)) },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.renameTab(tab.id, text)
                    renameTab = null
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTab = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (confirmAuto) {
        AlertDialog(
            onDismissRequest = { confirmAuto = false },
            title = { Text(stringResource(R.string.tabs_auto_title)) },
            text = { Text(stringResource(R.string.tabs_auto_text)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.suggestTabs()
                    confirmAuto = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmAuto = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun TabItem(
    vm: LauncherViewModel,
    tab: DrawerTab,
    count: Int,
    canUp: Boolean,
    canDown: Boolean,
    onRename: () -> Unit,
    onApps: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                vm.tabName(tab),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.tabs_app_count, count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { vm.moveTab(tab.id, -1) }, enabled = canUp) { Text("↑") }
            TextButton(onClick = { vm.moveTab(tab.id, 1) }, enabled = canDown) { Text("↓") }
            TextButton(onClick = onRename) { Text(stringResource(R.string.action_rename)) }
            TextButton(onClick = onApps) { Text(stringResource(R.string.tabs_apps)) }
            if (tab.id != OTHER_TAB_ID) {
                TextButton(onClick = { vm.deleteTab(tab.id) }) { Text(stringResource(R.string.action_delete)) }
            }
        }
    }
}

/** Auswahl, welche Apps in einem Reiter stehen (jede App steht in genau einem Reiter). */
@Composable
private fun TabAppsPicker(vm: LauncherViewModel, tab: DrawerTab, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val tabs = vm.tabs
    val names = remember(tabs) { tabs.tabs.associate { it.id to vm.tabName(it) } }
    val list = remember(vm.apps, vm.hidden, query) {
        val q = query.trim()
        val all = vm.visibleApps
        if (q.isEmpty()) all else all.filter { it.label.contains(q, ignoreCase = true) }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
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
                    stringResource(R.string.tabs_select_apps, vm.tabName(tab)),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onClose) { Text(stringResource(R.string.action_done)) }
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
                    val current = tabs.tabOf(app)
                    val checked = current == tab.id
                    // In "Sonstige" kann man eine App nicht abwählen (sie muss ja in einem Reiter stehen)
                    val canToggle = !(checked && tab.id == OTHER_TAB_ID)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = canToggle) {
                                vm.assignApp(app.key, if (checked) OTHER_TAB_ID else tab.id)
                            }
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (!checked) {
                                Text(
                                    stringResource(R.string.tabs_currently_in, names[current] ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Checkbox(
                            checked = checked,
                            enabled = canToggle,
                            onCheckedChange = { vm.assignApp(app.key, if (it) tab.id else OTHER_TAB_ID) },
                        )
                    }
                }
            }
        }
    }
}
