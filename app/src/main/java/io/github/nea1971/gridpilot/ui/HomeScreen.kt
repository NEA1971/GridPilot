package io.github.nea1971.gridpilot.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.nea1971.gridpilot.LauncherViewModel
import io.github.nea1971.gridpilot.R
import androidx.compose.ui.res.stringResource
import io.github.nea1971.gridpilot.data.AppEntry
import io.github.nea1971.gridpilot.data.MAX_PAGES
import io.github.nea1971.gridpilot.data.Placed
import io.github.nea1971.gridpilot.data.Spot
import kotlinx.coroutines.delay

private val DESK_PADDING = 8.dp
private val CELL_SHAPE = RoundedCornerShape(14.dp)

/** Desktop mit Seiten, Seitenpunkten und Dock. Nach oben wischen öffnet den App-Drawer. */
@Composable
fun HomeScreen(vm: LauncherViewModel, showSheet: (SheetSpec) -> Unit) {
    val s = vm.settings
    val context = LocalContext.current
    val density = LocalDensity.current
    val pagerState = rememberPagerState(initialPage = s.defaultPage) { vm.settings.desktopPages }
    val swipeThreshold = with(density) { 80.dp.toPx() }
    val deskPadPx = with(density) { DESK_PADDING.toPx() }
    val edgePx = with(density) { 36.dp.toPx() }
    val drag = vm.drag

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    LaunchedEffect(isLandscape) {
        if (vm.landscape != isLandscape) vm.resizingId = null
        vm.landscape = isLandscape
    }
    LaunchedEffect(pagerState.currentPage) { vm.currentPage = pagerState.currentPage }
    LaunchedEffect(vm.homeEvent) {
        if (vm.homeEvent > 0) {
            val target = vm.settings.defaultPage.coerceIn(0, vm.settings.desktopPages - 1)
            pagerState.animateScrollToPage(target)
        }
    }

    // Beim Ziehen: Finger am linken/rechten Rand festhalten blättert um
    LaunchedEffect(drag.active) {
        var dwell = 0L
        while (drag.active) {
            delay(100)
            val b = drag.deskBounds
            val f = drag.finger
            val dir = when {
                !drag.moved || drag.inDrawer || f.y < b.top || f.y > b.bottom -> 0
                f.x < b.left - deskPadPx + edgePx -> -1
                f.x > b.right + deskPadPx - edgePx -> 1
                else -> 0
            }
            if (dir == 0) {
                dwell = 0
                if (!drag.inDrawer) drag.edgeArmed = true
                continue
            }
            // Direkt nach dem Wechsel aus dem Drawer erst blättern, wenn der Finger einmal vom Rand weg war
            if (!drag.edgeArmed) continue
            dwell += 100
            if (dwell >= 600) {
                val next = pagerState.currentPage + dir
                if (next in 0 until pagerState.pageCount) {
                    pagerState.animateScrollToPage(next)
                    vm.retargetDrag(pagerState.currentPage)
                }
                dwell = 0
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .pointerInput(Unit) {
                    var total = 0f
                    detectVerticalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = { if (total < -swipeThreshold) vm.openDrawer() },
                        onVerticalDrag = { change, dy ->
                            total += dy
                            change.consume()
                        },
                    )
                }
        ) {
            HorizontalPager(
                state = pagerState,
                // Nur beim Ziehen bleiben alle Seiten aktiv (damit ein gezogenes Symbol beim Umblättern
                // nicht verloren geht); sonst ruhen unsichtbare Seiten samt Widgets, das spart Akku.
                beyondViewportPageCount = if (drag.active) MAX_PAGES else 1,
                key = { it },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned {
                        val b = it.boundsInRoot()
                        drag.deskBounds = Rect(b.left + deskPadPx, b.top, b.right - deskPadPx, b.bottom)
                    },
            ) { page ->
                DesktopPage(vm, page, context, showSheet)
            }
            PageDots(count = s.desktopPages, current = pagerState.currentPage)
            if (s.dockSlots > 0) Dock(vm, context, showSheet)
        }

        if (vm.resizingId != null) {
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(8.dp)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(16.dp))
                    .padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.resize_hint),
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { vm.resizingId = null }) { Text(stringResource(R.string.action_done)) }
            }
        }
    }
}

/** Markierung des Ziels beim Ziehen: weiß = frei, gelb = tauschen, blau = Ordner, rot = geht nicht. */
@Composable
private fun TargetHighlight(action: DropAction, modifier: Modifier) {
    val color = when (action) {
        DropAction.PLACE -> Color.White
        DropAction.SWAP -> Color(0xFFFFC107)
        DropAction.FOLDER_CREATE, DropAction.FOLDER_ADD -> Color(0xFF7FB2FF)
        DropAction.BLOCKED -> Color(0xFFE53935)
    }
    Box(
        modifier
            .padding(3.dp)
            .background(color.copy(alpha = 0.18f), CELL_SHAPE)
            .border(2.dp, color, CELL_SHAPE)
    )
}

@Composable
private fun DesktopPage(vm: LauncherViewModel, page: Int, context: Context, showSheet: (SheetSpec) -> Unit) {
    val s = vm.settings
    val drag = vm.drag
    // Im Querformat sind Spalten und Zeilen getauscht
    val cols = vm.deskCols
    val rows = vm.deskRows

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .padding(horizontal = DESK_PADDING)
    ) {
        val cellW = maxWidth / cols
        val cellH = maxHeight / rows

        // Hintergrund: langes Drücken auf eine leere Stelle = Desktop-Menü; Tippen beendet "Größe ändern"
        val cellWpx = constraints.maxWidth.toFloat() / cols
        val cellHpx = constraints.maxHeight.toFloat() / rows
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(cellWpx, cellHpx, cols, rows) {
                    detectTapGestures(
                        onTap = { vm.resizingId = null },
                        onLongPress = { pos ->
                            vm.resizingId = null
                            val cx = (pos.x / cellWpx).toInt().coerceIn(0, cols - 1)
                            val cy = (pos.y / cellHpx).toInt().coerceIn(0, rows - 1)
                            showSheet(homeMenu(vm, context, page, cx, cy))
                        },
                    )
                }
        )

        if (drag.active && drag.moved) {
            GridLines(cols, rows)
            val at = drag.target as? DropTarget.At
            val spot = at?.spot as? Spot.Desk
            if (at != null && spot != null && spot.page == page) {
                TargetHighlight(
                    at.action,
                    Modifier
                        .offset(x = cellW * spot.x, y = cellH * spot.y)
                        .size(cellW * at.spanX, cellH * at.spanY),
                )
            }
        }

        vm.viewPlaced.filter { !it.inDock && it.page == page }.forEach { p ->
            val app = vm.entryFor(p.appKey)
            if (app == null && !p.isDrawerButton && !p.isWidget && !p.isFolder) return@forEach
            key(p.id) {
                Box(
                    Modifier
                        .offset(x = cellW * p.x, y = cellH * p.y)
                        .size(cellW * p.spanX, cellH * p.spanY)
                ) {
                    if (p.isWidget) {
                        WidgetCell(vm, p, cellW, cellH, showSheet)
                    } else {
                        PlacedCell(vm, p, app, s.iconSizeDp.dp, s.desktopLabels, context, showSheet)
                    }
                }
            }
        }

        val resizing = vm.viewPlaced.firstOrNull { it.id == vm.resizingId && it.page == page && it.isWidget }
        if (resizing != null) {
            ResizeFrame(vm, resizing, cellW, cellH, cols, rows)
        }
    }
}

@Composable
private fun GridLines(cols: Int, rows: Int) {
    Canvas(Modifier.fillMaxSize()) {
        val lineColor = Color.White.copy(alpha = 0.22f)
        val cw = size.width / cols
        val ch = size.height / rows
        for (i in 1 until cols) {
            drawLine(lineColor, Offset(cw * i, 0f), Offset(cw * i, size.height), strokeWidth = 2f)
        }
        for (j in 1 until rows) {
            drawLine(lineColor, Offset(0f, ch * j), Offset(size.width, ch * j), strokeWidth = 2f)
        }
    }
}

/** Ein abgelegtes Symbol (App oder Drawer-Button) mit Tippen, Menü und Drag & Drop. */
@Composable
private fun PlacedCell(
    vm: LauncherViewModel,
    p: Placed,
    app: AppEntry?,
    iconSize: Dp,
    showLabel: Boolean,
    context: Context,
    showSheet: (SheetSpec) -> Unit,
) {
    val drag = vm.drag
    val beingDragged = drag.moved && (drag.source as? DragSource.Existing)?.placed?.id == p.id
    val folderApps = if (p.isFolder) p.folderApps.mapNotNull { vm.entryFor(it) } else null
    AppCell(
        app = app,
        iconSize = iconSize,
        showLabel = showLabel,
        dimmed = beingDragged,
        folderApps = folderApps,
        label = if (p.isFolder) vm.folderName(p) else null,
        badge = vm.badgeFor(p),
        badgeMode = vm.settings.badgeMode,
        modifier = Modifier.launcherItem(
            vm = vm,
            gestureKey = p.id,
            source = DragSource.Existing(p),
            preview = when {
                folderApps != null -> DragPreview.Folder(folderApps)
                app != null -> DragPreview.App(app)
                else -> DragPreview.DrawerButton
            },
            onClick = {
                when {
                    p.isFolder -> vm.openFolder(p.id)
                    app == null -> vm.openDrawer()
                    else -> context.toast(vm.launch(app))
                }
            },
            onMenu = {
                showSheet(if (p.isFolder) folderMenu(vm, p, context) else placedMenu(vm, p, app, context))
            },
        ),
    )
}

@Composable
private fun Dock(vm: LauncherViewModel, context: Context, showSheet: (SheetSpec) -> Unit) {
    val s = vm.settings
    val drag = vm.drag
    val target = drag.target as? DropTarget.At
    val targetSlot = (target?.spot as? Spot.Dock)?.slot
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .then(
                if (s.dockBackground) Modifier.background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(24.dp))
                else Modifier
            )
            .height(s.iconSizeDp.dp + 20.dp)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .onGloballyPositioned { drag.dockBounds = it.boundsInRoot() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (slot in 0 until s.dockSlots) {
            val p = vm.placed.firstOrNull { it.inDock && it.x == slot }
            val app = p?.let { vm.entryFor(it.appKey) }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                if (drag.moved && targetSlot == slot) {
                    TargetHighlight(target?.action ?: DropAction.PLACE, Modifier.fillMaxSize())
                }
                if (p != null && (app != null || p.isDrawerButton || p.isFolder)) {
                    key(p.id) {
                        PlacedCell(vm, p, app, s.iconSizeDp.dp, false, context, showSheet)
                    }
                }
            }
        }
    }
}

private fun placedMenu(vm: LauncherViewModel, p: Placed, app: AppEntry?, context: Context): SheetSpec =
    if (app == null) {
        SheetSpec(
            title = context.getString(R.string.drawer_button),
            actions = listOf(
                SheetAction(context.getString(R.string.action_hide)) { vm.removePlaced(p) },
                SheetAction(context.getString(R.string.menu_settings)) { vm.settingsOpen = true },
            ),
        )
    } else if (app.missing) {
        // Platzhalter: App ist nicht installiert
        SheetSpec(
            title = app.label,
            actions = listOf(
                SheetAction(context.getString(R.string.action_open_store)) { vm.launch(app) },
                SheetAction(
                    context.getString(if (p.inDock) R.string.action_remove_from_dock else R.string.action_remove_from_desktop)
                ) { vm.removePlaced(p) },
            ),
        )
    } else {
        SheetSpec(
            title = app.label,
            actions = listOfNotNull(
                SheetAction(
                    context.getString(if (p.inDock) R.string.action_remove_from_dock else R.string.action_remove_from_desktop)
                ) { vm.removePlaced(p) },
                SheetAction(context.getString(R.string.action_app_info)) { vm.openAppInfo(app) },
                SheetAction(context.getString(R.string.action_uninstall)) { vm.uninstall(app) }.takeUnless { vm.isSelf(app) },
            ),
        )
    }

private fun homeMenu(vm: LauncherViewModel, context: Context, page: Int, x: Int, y: Int) = SheetSpec(
    title = context.getString(R.string.app_name),
    actions = listOf(
        SheetAction(context.getString(R.string.menu_all_apps)) { vm.openDrawer() },
        SheetAction(context.getString(R.string.menu_widgets)) { vm.openWidgetPicker() },
        SheetAction(context.getString(R.string.menu_new_folder)) { context.toast(vm.createEmptyFolder(page, x, y)) },
        SheetAction(context.getString(R.string.menu_settings)) { vm.settingsOpen = true },
        SheetAction(context.getString(R.string.menu_wallpaper)) { openWallpaperPicker(context) },
    ),
)
