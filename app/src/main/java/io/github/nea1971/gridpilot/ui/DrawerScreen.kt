package io.github.nea1971.gridpilot.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import io.github.nea1971.gridpilot.LauncherViewModel
import io.github.nea1971.gridpilot.R
import io.github.nea1971.gridpilot.data.AppEntry
import io.github.nea1971.gridpilot.data.DrawerAppItem
import io.github.nea1971.gridpilot.data.DrawerFolder
import io.github.nea1971.gridpilot.data.DrawerFolderItem
import io.github.nea1971.gridpilot.data.DrawerItem
import io.github.nea1971.gridpilot.data.DrawerTab
import io.github.nea1971.gridpilot.data.OTHER_TAB_ID
import io.github.nea1971.gridpilot.data.TabMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** App-Drawer: Suchfeld, Reiterleiste und Raster mit Apps und Drawer-Ordnern. */
@Composable
fun DrawerScreen(vm: LauncherViewModel, showSheet: (SheetSpec) -> Unit) {
    val s = vm.settings
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val drag = vm.drag
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(vm.apps, vm.hidden, query) {
        val q = query.trim()
        vm.visibleApps.filter { q.isNotEmpty() && it.label.contains(q, ignoreCase = true) }
    }
    // Reiter mit Einträgen (leere Reiter werden im Drawer ausgeblendet)
    val tabPages = remember(vm.apps, vm.tabs, vm.hidden, vm.settings.drawerFoldersFirst) { vm.drawerPages().filter { it.second.isNotEmpty() } }
    val pagerState = rememberPagerState { tabPages.size.coerceAtLeast(1) }
    val closeThreshold = with(density) { 100.dp.toPx() }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    // "Spalten" gelten für die Hauptausrichtung, der zweite Wert für die andere
    val columns = if (isLandscape == vm.mainIsLandscape) s.drawerColumns else s.drawerColumnsLandscape

    // Ziehen im Drawer: oben, links oder rechts am Rand kurz halten → weiter auf dem Desktop
    val edgePx = with(density) { 36.dp.toPx() }
    val topPx = with(density) { 110.dp.toPx() }
    LaunchedEffect(drag.active) {
        var dwell = 0L
        while (drag.active && drag.inDrawer) {
            delay(100)
            val sb = drag.screenBounds
            val f = drag.finger
            val atEdge = drag.moved && sb.width > 0f &&
                (f.y < sb.top + topPx || f.x < sb.left + edgePx || f.x > sb.right - edgePx)
            if (atEdge) {
                dwell += 100
                if (dwell >= 600) vm.leaveDrawer()
            } else {
                dwell = 0
            }
        }
    }

    // Ganz oben angekommen weiter nach unten ziehen = Drawer schließen
    val closeOnPull = remember(closeThreshold) {
        object : NestedScrollConnection {
            var pulled = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    pulled += available.y
                    if (pulled > closeThreshold) {
                        pulled = 0f
                        vm.drawerOpen = false
                    }
                } else if (available.y < 0f || consumed.y != 0f) {
                    pulled = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                pulled = 0f
                return Velocity.Zero
            }
        }
    }

    // Erst wenn die App den Drawer Richtung Desktop verlässt, wird der Drawer unsichtbar
    val hidden = drag.moved && drag.fromList && drag.source !is io.github.nea1971.gridpilot.ui.DragSource.NewWidget &&
        !drag.inDrawer

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .alpha(if (hidden) 0f else 1f),
        color = Color.Black.copy(alpha = s.drawerAlpha),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_apps)) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    filtered.firstOrNull()?.let { context.toast(vm.launch(it)) }
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )

            if (vm.loading) {
                Text(stringResource(R.string.loading_apps), color = Color.White, modifier = Modifier.padding(16.dp))
            }

            when {
                // Suche durchsucht immer alle (sichtbaren) Apps, auch die in Ordnern
                query.isNotBlank() -> ItemGrid(vm, filtered.map { DrawerAppItem(it) }, columns, closeOnPull, showSheet)
                tabPages.size <= 1 -> ItemGrid(vm, tabPages.firstOrNull()?.second ?: emptyList(), columns, closeOnPull, showSheet)
                else -> {
                    val selected = pagerState.currentPage.coerceIn(0, tabPages.size - 1)
                    ScrollableTabRow(
                        selectedTabIndex = selected,
                        containerColor = Color.Transparent,
                        contentColor = Color.White,
                        edgePadding = 8.dp,
                        divider = {},
                    ) {
                        tabPages.forEachIndexed { i, (tab, _) ->
                            TabChip(
                                title = vm.tabName(tab),
                                selected = i == selected,
                                onClick = { scope.launch { pagerState.animateScrollToPage(i) } },
                                onLongClick = {
                                    val left = tabPages.getOrNull(i - 1)?.first
                                    val right = tabPages.getOrNull(i + 1)?.first
                                    showSheet(tabMenu(vm, tab, left, right, context))
                                },
                            )
                        }
                    }
                    HorizontalPager(
                        state = pagerState,
                        // Während eine App im Drawer gezogen wird, nicht zwischen Reitern wischen
                        userScrollEnabled = !drag.active,
                        modifier = Modifier.fillMaxSize(),
                        key = { i -> tabPages.getOrNull(i)?.first?.id ?: i },
                    ) { i ->
                        ItemGrid(vm, tabPages.getOrNull(i)?.second ?: emptyList(), columns, closeOnPull, showSheet)
                    }
                }
            }
        }
    }
}

/** Ein Reiter in der Reiterleiste: Antippen = anzeigen, lange drücken = Reiter-Menü. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabChip(title: String, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Box(
        Modifier
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            title,
            maxLines = 1,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

/** Raster der Drawer-Einträge (Apps ziehen: auf andere App = Ordner, an den Rand = Desktop). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemGrid(
    vm: LauncherViewModel,
    items: List<DrawerItem>,
    columns: Int,
    closeOnPull: NestedScrollConnection,
    showSheet: (SheetSpec) -> Unit,
) {
    val s = vm.settings
    val context = LocalContext.current
    val drag = vm.drag
    val cellHeight = (s.iconSizeDp + if (s.drawerLabels) 34 else 16).dp
    val targetKey = (drag.target as? DropTarget.Drawer)?.key
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = rememberLazyGridState(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(closeOnPull),
    ) {
        items(items, key = { it.itemKey }) { item ->
            // Lage melden, damit beim Ziehen das Ziel unter dem Finger gefunden wird
            DisposableEffect(item.itemKey) {
                onDispose { drag.drawerItemBounds.remove(item.itemKey) }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(cellHeight)
                    .onGloballyPositioned { drag.drawerItemBounds[item.itemKey] = it.boundsInRoot() }
            ) {
                if (drag.moved && drag.inDrawer && targetKey == item.itemKey) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(3.dp)
                            .background(Color(0x337FB2FF), RoundedCornerShape(14.dp))
                            .border(2.dp, Color(0xFF7FB2FF), RoundedCornerShape(14.dp))
                    )
                }
                when (item) {
                    is DrawerAppItem -> {
                        val app = item.app
                        val dragged = drag.moved && (drag.source as? DragSource.FromDrawer)?.app?.key == app.key
                        AppCell(
                            app = app,
                            iconSize = s.iconSizeDp.dp,
                            showLabel = s.drawerLabels,
                            dimmed = dragged,
                            modifier = Modifier.launcherItem(
                                vm = vm,
                                gestureKey = app.key,
                                source = DragSource.FromDrawer(app),
                                preview = DragPreview.App(app),
                                onClick = { context.toast(vm.launch(app)) },
                                onMenu = { showSheet(drawerMenu(vm, app, context, showSheet)) },
                            ),
                        )
                    }
                    is DrawerFolderItem -> {
                        AppCell(
                            app = null,
                            iconSize = s.iconSizeDp.dp,
                            showLabel = s.drawerLabels,
                            folderApps = item.apps,
                            label = item.name,
                            modifier = Modifier.combinedClickable(
                                onClick = { vm.openDrawerFolderId = item.folder.id },
                                onLongClick = { showSheet(drawerFolderMenu(vm, item.folder, context)) },
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** Menü nach langem Drücken auf einen Reiter. [left]/[right] = sichtbare Nachbarn. */
private fun tabMenu(vm: LauncherViewModel, tab: DrawerTab, left: DrawerTab?, right: DrawerTab?, context: Context): SheetSpec {
    val actions = mutableListOf(SheetAction(context.getString(R.string.action_rename)) { vm.renameTabId = tab.id })
    if (tab.id != OTHER_TAB_ID) {
        actions += SheetAction(context.getString(R.string.action_delete)) { vm.deleteTab(tab.id) }
    }
    if (left != null) actions += SheetAction(context.getString(R.string.action_move_left)) { vm.swapTabs(tab.id, left.id) }
    if (right != null) actions += SheetAction(context.getString(R.string.action_move_right)) { vm.swapTabs(tab.id, right.id) }
    return SheetSpec(vm.tabName(tab), actions)
}

/** Untermenü "In Reiter verschieben": vorhandene Reiter und "Neuer Reiter…". */
private fun moveToTabMenu(vm: LauncherViewModel, app: AppEntry, context: Context): SheetSpec {
    val current = vm.tabs.tabOf(app)
    val actions = vm.tabs.tabs.filter { it.id != current }.map { t ->
        SheetAction(vm.tabName(t)) { vm.assignApp(app.key, t.id) }
    } + SheetAction(context.getString(R.string.tabs_new_more)) { vm.newTabForApp = app.key }
    return SheetSpec(app.label, actions)
}

/** Untermenü "In Ordner verschieben": vorhandene Drawer-Ordner und "Neuer Ordner…". */
private fun moveToFolderMenu(vm: LauncherViewModel, app: AppEntry, context: Context): SheetSpec {
    val current = vm.tabs.folderOf(app.key)?.id
    val names = vm.tabs.tabs.associate { it.id to vm.tabName(it) }
    val actions = vm.tabs.folders.filter { it.id != current }.map { f ->
        val tabName = names[vm.tabs.tabOfFolder(f)] ?: ""
        SheetAction("${vm.drawerFolderName(f)}  ·  $tabName") { vm.addToDrawerFolder(f.id, app.key) }
    } + SheetAction(context.getString(R.string.folder_new_more)) { vm.newDrawerFolderForApp = app.key }
    return SheetSpec(app.label, actions)
}

private fun drawerMenu(
    vm: LauncherViewModel,
    app: AppEntry,
    context: Context,
    showSheet: (SheetSpec) -> Unit,
): SheetSpec {
    val actions = mutableListOf(
        SheetAction(context.getString(R.string.action_add_to_desktop)) { context.toast(vm.addToDesktop(app)) },
        SheetAction(context.getString(R.string.action_add_to_dock)) { context.toast(vm.addToDock(app)) },
        SheetAction(context.getString(R.string.action_move_to_folder)) { showSheet(moveToFolderMenu(vm, app, context)) },
    )
    if (vm.tabMode == TabMode.CUSTOM) {
        actions += SheetAction(context.getString(R.string.action_move_to_tab)) {
            showSheet(moveToTabMenu(vm, app, context))
        }
    }
    actions += SheetAction(context.getString(R.string.action_hide)) { vm.hideApp(app) }
    actions += SheetAction(context.getString(R.string.action_app_info)) { vm.openAppInfo(app) }
    if (!vm.isSelf(app)) actions += SheetAction(context.getString(R.string.action_uninstall)) { vm.uninstall(app) }
    return SheetSpec(app.label, actions)
}

/** Menü nach langem Drücken auf einen Drawer-Ordner. */
private fun drawerFolderMenu(vm: LauncherViewModel, f: DrawerFolder, context: Context) = SheetSpec(
    title = vm.drawerFolderName(f),
    actions = listOf(
        SheetAction(context.getString(R.string.action_rename)) { vm.renameDrawerFolderId = f.id },
        SheetAction(context.getString(R.string.action_ungroup)) { vm.ungroupDrawerFolder(f.id) },
    ),
)
