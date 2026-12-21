package io.github.nea1971.gridpilot

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.nea1971.gridpilot.ui.ActionSheet
import io.github.nea1971.gridpilot.widget.toggles.ToggleWidgetProvider
import io.github.nea1971.gridpilot.ui.NameDialog
import androidx.compose.ui.res.stringResource
import io.github.nea1971.gridpilot.ui.DragOverlay
import io.github.nea1971.gridpilot.ui.DrawerScreen
import io.github.nea1971.gridpilot.ui.GridPilotTheme
import io.github.nea1971.gridpilot.ui.HomeScreen
import io.github.nea1971.gridpilot.ui.SettingsScreen
import io.github.nea1971.gridpilot.ui.SheetSpec
import io.github.nea1971.gridpilot.ui.WidgetPickerScreen
import io.github.nea1971.gridpilot.ui.FolderPopup
import io.github.nea1971.gridpilot.ui.DrawerFolderPopup
import io.github.nea1971.gridpilot.ui.HiddenAppsScreen
import io.github.nea1971.gridpilot.ui.FolderAppsPicker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import io.github.nea1971.gridpilot.ui.TabsSettingsScreen

class MainActivity : ComponentActivity(), WidgetUi {

    private val vm: LauncherViewModel by viewModels()

    companion object {
        private const val REQ_BIND_WIDGET = 101
        private const val REQ_CONFIGURE_WIDGET = 102
        private const val REQ_RECONFIGURE_WIDGET = 103
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        vm.widgetUi = this
        setContent {
            GridPilotTheme {
                LauncherRoot(vm)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.widgets.startListening()
    }

    override fun onStop() {
        super.onStop()
        vm.widgets.stopListening()
    }

    override fun onDestroy() {
        if (vm.widgetUi === this) vm.widgetUi = null
        super.onDestroy()
    }

    // ------------------------------------------------ Widget-Dialoge (Erlaubnis, Einrichtung)

    @Suppress("DEPRECATION")
    override fun startBind(intent: Intent) {
        try {
            startActivityForResult(intent, REQ_BIND_WIDGET)
        } catch (e: Exception) {
            vm.onBindResult(false)
        }
    }

    override fun startConfigure(appWidgetId: Int) {
        try {
            vm.widgets.host.startAppWidgetConfigureActivityForResult(this, appWidgetId, 0, REQ_CONFIGURE_WIDGET, null)
        } catch (e: Exception) {
            // Einrichtungsdialog nicht startbar: Widget trotzdem ablegen
            vm.onConfigureResult(true)
        }
    }

    /** Einrichtung eines vorhandenen Widgets erneut öffnen (Ergebnis wird nicht gebraucht). */
    override fun startReconfigure(appWidgetId: Int) {
        try {
            vm.widgets.host.startAppWidgetConfigureActivityForResult(this, appWidgetId, 0, REQ_RECONFIGURE_WIDGET, null)
        } catch (_: Exception) {
        }
    }

    override fun onResume() {
        super.onResume()
        // Schalter-Widgets zeigen den aktuellen Zustand (z. B. WLAN, nachdem es im Fenster geändert wurde)
        ToggleWidgetProvider.updateAll(this)
        // Zugriff auf Benachrichtigungen kann sich in den Android-Einstellungen geändert haben
        vm.refreshBadgeAccess()
        vm.autoCheckUpdate()
    }

    @Deprecated("Ergebnisse der Widget-Dialoge")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQ_BIND_WIDGET -> vm.onBindResult(resultCode == RESULT_OK)
            REQ_CONFIGURE_WIDGET -> vm.onConfigureResult(resultCode == RESULT_OK)
        }
    }

    /** Wird aufgerufen, wenn die Home-Taste gedrückt wird, während GridPilot schon läuft. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            vm.onHomePressed()
        }
    }
}

@Composable
private fun LauncherRoot(vm: LauncherViewModel) {
    var sheet by remember { mutableStateOf<SheetSpec?>(null) }
    val showSheet: (SheetSpec) -> Unit = { sheet = it }

    // Zurück-Taste auf dem Desktop tut nichts (der Launcher soll sich nicht schließen)
    BackHandler(enabled = true) { }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { vm.drag.screenBounds = it.boundsInRoot() }
    ) {
        HomeScreen(vm, showSheet)

        if (vm.openFolderId != null) {
            BackHandler { vm.closeFolder() }
            FolderPopup(vm, showSheet)
        }

        AnimatedVisibility(
            visible = vm.drawerOpen,
            enter = slideInVertically(initialOffsetY = { it / 4 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 4 }) + fadeOut(),
        ) {
            BackHandler { vm.drawerOpen = false }
            DrawerScreen(vm, showSheet)
        }

        if (vm.drawerOpen && vm.openDrawerFolderId != null) {
            BackHandler { vm.openDrawerFolderId = null }
            DrawerFolderPopup(vm, showSheet)
        }

        if (vm.widgetPickerOpen) {
            BackHandler { vm.widgetPickerOpen = false }
            WidgetPickerScreen(vm)
        }

        if (vm.settingsOpen) {
            BackHandler { vm.settingsOpen = false }
            SettingsScreen(vm)
        }

        if (vm.tabsSettingsOpen) {
            BackHandler { vm.tabsSettingsOpen = false }
            TabsSettingsScreen(vm)
        }

        if (vm.hiddenAppsOpen) {
            BackHandler { vm.hiddenAppsOpen = false }
            HiddenAppsScreen(vm)
        }

        vm.folderAppsPicker?.let { ref ->
            BackHandler { vm.folderAppsPicker = null }
            FolderAppsPicker(vm, ref)
        }

        DragOverlay(vm)
    }
    BackHandler(enabled = vm.resizingId != null) { vm.resizingId = null }
    BackHandler(enabled = vm.drag.active) { vm.cancelDrag() }

    sheet?.let { spec -> ActionSheet(spec, onDismiss = { sheet = null }) }

    // Namensdialoge für Drawer-Reiter
    vm.newTabForApp?.let { appKey ->
        NameDialog(
            title = stringResource(R.string.tabs_new),
            initial = "",
            onConfirm = { name ->
                vm.createTabWithApp(name, appKey)
                vm.newTabForApp = null
            },
            onDismiss = { vm.newTabForApp = null },
        )
    }
    vm.newDrawerFolderForApp?.let { appKey ->
        NameDialog(
            title = stringResource(R.string.menu_new_folder),
            initial = "",
            onConfirm = { name ->
                vm.createDrawerFolderWithApp(name, appKey)
                vm.newDrawerFolderForApp = null
            },
            onDismiss = { vm.newDrawerFolderForApp = null },
        )
    }
    vm.renameDrawerFolderId?.let { id ->
        val f = vm.tabs.folders.firstOrNull { it.id == id }
        if (f == null) {
            vm.renameDrawerFolderId = null
        } else {
            NameDialog(
                title = stringResource(R.string.action_rename),
                initial = f.name,
                onConfirm = { name ->
                    vm.renameDrawerFolder(id, name)
                    vm.renameDrawerFolderId = null
                },
                onDismiss = { vm.renameDrawerFolderId = null },
            )
        }
    }
    vm.renameTabId?.let { id ->
        val tab = vm.tabs.tabs.firstOrNull { it.id == id }
        if (tab == null) {
            vm.renameTabId = null
        } else {
            NameDialog(
                title = stringResource(R.string.action_rename),
                initial = vm.tabName(tab),
                onConfirm = { name ->
                    vm.renameTab(id, name)
                    vm.renameTabId = null
                },
                onDismiss = { vm.renameTabId = null },
            )
        }
    }
    io.github.nea1971.gridpilot.update.UpdateDialog()
}
