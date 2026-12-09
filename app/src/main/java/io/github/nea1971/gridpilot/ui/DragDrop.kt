package io.github.nea1971.gridpilot.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.nea1971.gridpilot.LauncherViewModel
import io.github.nea1971.gridpilot.R
import androidx.compose.ui.res.stringResource
import io.github.nea1971.gridpilot.data.AppEntry
import io.github.nea1971.gridpilot.data.GridSettings
import io.github.nea1971.gridpilot.data.Placed
import io.github.nea1971.gridpilot.data.Spot
import io.github.nea1971.gridpilot.data.dockOccupant
import io.github.nea1971.gridpilot.data.isAreaFree
import io.github.nea1971.gridpilot.data.occupantAt
import io.github.nea1971.gridpilot.widget.WidgetEntry
import kotlin.math.roundToInt

/** Woher das gezogene Element kommt. */
sealed interface DragSource {
    /** Ein Symbol oder Widget, das schon auf Desktop oder Dock liegt. */
    data class Existing(val placed: Placed) : DragSource

    /** Eine App, die aus dem Drawer gezogen wird. */
    data class FromDrawer(val app: AppEntry) : DragSource

    /** Ein neues Widget aus der Widget-Liste. */
    data class NewWidget(val entry: WidgetEntry) : DragSource

    /** Eine App, die aus einem geöffneten Desktop-Ordner gezogen wird. */
    data class FromFolder(val folderId: Long, val app: AppEntry) : DragSource

    /** Eine App, die aus einem geöffneten Drawer-Ordner gezogen wird. */
    data class FromDrawerFolder(val folderId: Long, val app: AppEntry) : DragSource
}

/** Aktionen beim Ablegen innerhalb des Drawers. */
enum class DrawerDrop {
    /** App auf App: neuer Drawer-Ordner. */
    CREATE_FOLDER,

    /** App auf Drawer-Ordner: hineinlegen. */
    ADD_TO_FOLDER,

    /** App aus Drawer-Ordner auf freie Fläche: aus dem Ordner nehmen. */
    TAKE_OUT,
}

/** Was beim Loslassen passiert. */
enum class DropAction {
    /** Freier Platz: ablegen. */
    PLACE,

    /** Belegt: beide Elemente tauschen. */
    SWAP,

    /** App auf App: neuer Ordner mit beiden. */
    FOLDER_CREATE,

    /** App auf Ordner: in den Ordner legen. */
    FOLDER_ADD,

    /** Geht hier nicht. */
    BLOCKED,
}

/** Was am Finger angezeigt wird. */
sealed interface DragPreview {
    data class App(val app: AppEntry) : DragPreview
    data object DrawerButton : DragPreview
    data class Folder(val apps: List<AppEntry>) : DragPreview
    data class Widget(val label: String, val image: ImageBitmap?) : DragPreview
}

/** Wo das Element beim Loslassen landen würde. */
sealed interface DropTarget {
    /** [spot] = linke obere Zelle; [occupantId] = Element, das dort schon liegt. */
    data class At(
        val spot: Spot,
        val spanX: Int,
        val spanY: Int,
        val action: DropAction,
        val occupantId: Long? = null,
    ) : DropTarget {
        val blocked: Boolean get() = action == DropAction.BLOCKED
    }
    data object Remove : DropTarget
    data object None : DropTarget

    /** Ziel im Drawer; [key] = Eintrag darunter ("a:<App>" bzw. "f:<Ordner-ID>"). */
    data class Drawer(val action: DrawerDrop, val key: String?) : DropTarget
}

/**
 * Zustand eines laufenden Drag & Drop. Alle Koordinaten sind Fenster-Koordinaten (Root).
 * Die Bereiche (Desktop, Dock, Entfernen-Feld) melden ihre Lage laufend selbst hierher.
 */
class DragController {
    var source by mutableStateOf<DragSource?>(null)
        private set

    var preview by mutableStateOf<DragPreview>(DragPreview.DrawerButton)
        private set

    var finger by mutableStateOf(Offset.Zero)
        private set

    /** true, sobald der Finger nach dem langen Drücken wirklich bewegt wurde. */
    var moved by mutableStateOf(false)

    var target by mutableStateOf<DropTarget>(DropTarget.None)
        private set

    /** Größe des gezogenen Elements in Zellen und die Zelle darin, an der es gegriffen wurde. */
    var spanX = 1
        private set
    var spanY = 1
        private set
    var grabX = 0
        private set
    var grabY = 0
        private set

    var deskBounds: Rect = Rect.Zero
    var dockBounds: Rect = Rect.Zero
    var removeBounds: Rect = Rect.Zero

    /** Ganzes Fenster (für die Ränder beim Ziehen aus dem Drawer). */
    var screenBounds: Rect = Rect.Zero

    /** Lage der sichtbaren Drawer-Einträge (Schlüssel "a:…" bzw. "f:…"). */
    val drawerItemBounds: MutableMap<String, Rect> = HashMap()

    /** true, solange ein Ziehen aus dem Drawer noch im Drawer stattfindet. */
    var inDrawer by mutableStateOf(false)

    /** Desktop-Umblättern erst, nachdem der Finger nach dem Wechsel aus dem Drawer einmal vom Rand weg war. */
    var edgeArmed = true

    var token: Long = 0L
        private set

    val active: Boolean get() = source != null

    /** Das Element kommt aus einer Liste (Drawer oder Widget-Liste), die beim Ziehen ausgeblendet wird. */
    val fromList: Boolean
        get() = source is DragSource.FromDrawer || source is DragSource.NewWidget || source is DragSource.FromDrawerFolder

    /** Die gezogene Sache ist eine einzelne App (darf Ordner bilden bzw. in Ordner). */
    private val isApp: Boolean
        get() = when (val s = source) {
            is DragSource.FromDrawer, is DragSource.FromFolder, is DragSource.FromDrawerFolder -> true
            is DragSource.Existing -> s.placed.isPlainApp
            else -> false
        }

    /** Aktion für ein einzelnes Element, das auf [occ] fällt. */
    private fun actionFor(src: DragSource, occ: Placed?): DropAction = when {
        occ == null -> DropAction.PLACE
        occ.isWidget -> DropAction.BLOCKED
        isApp && occ.isFolder ->
            if (src is DragSource.FromFolder && src.folderId == occ.id) DropAction.BLOCKED else DropAction.FOLDER_ADD
        isApp && occ.isPlainApp -> DropAction.FOLDER_CREATE
        src is DragSource.Existing -> DropAction.SWAP
        else -> DropAction.BLOCKED
    }

    val isWidget: Boolean
        get() = when (val s = source) {
            is DragSource.NewWidget -> true
            is DragSource.Existing -> s.placed.isWidget
            else -> false
        }

    fun begin(
        src: DragSource,
        preview: DragPreview,
        at: Offset,
        spanX: Int = 1,
        spanY: Int = 1,
        grabX: Int = 0,
        grabY: Int = 0,
    ): Long {
        source = src
        this.preview = preview
        finger = at
        this.spanX = spanX.coerceAtLeast(1)
        this.spanY = spanY.coerceAtLeast(1)
        this.grabX = grabX.coerceIn(0, this.spanX - 1)
        this.grabY = grabY.coerceIn(0, this.spanY - 1)
        moved = false
        target = DropTarget.None
        inDrawer = src is DragSource.FromDrawer || src is DragSource.FromDrawerFolder
        edgeArmed = true
        token++
        return token
    }

    fun moveBy(delta: Offset) {
        finger += delta
    }

    /** Ermittelt das Ziel unter dem Finger. */
    /** Ziel innerhalb des Drawers: App (neuer Ordner), Ordner (hineinlegen) oder freie Fläche. */
    fun retargetDrawer() {
        val src = source ?: return
        if (!moved) {
            target = DropTarget.None
            return
        }
        val f = finger
        val ownKey = (src as? DragSource.FromDrawer)?.app?.key?.let { "a:$it" }
        val fromFolder = (src as? DragSource.FromDrawerFolder)?.folderId
        val hit = drawerItemBounds.entries.firstOrNull { (k, r) -> k != ownKey && r.contains(f) }?.key
        target = when {
            hit == null ->
                if (fromFolder != null) DropTarget.Drawer(DrawerDrop.TAKE_OUT, null) else DropTarget.None
            hit.startsWith("f:") ->
                if (hit == "f:$fromFolder") DropTarget.None else DropTarget.Drawer(DrawerDrop.ADD_TO_FOLDER, hit)
            else -> DropTarget.Drawer(DrawerDrop.CREATE_FOLDER, hit)
        }
    }

    fun retarget(s: GridSettings, page: Int, placed: List<Placed>, cols: Int, rows: Int) {
        val src = source ?: return
        val f = finger
        val ownId = (src as? DragSource.Existing)?.placed?.id
        target = when {
            !moved -> DropTarget.None
            removeBounds.contains(f) -> DropTarget.Remove
            s.dockSlots > 0 && dockBounds.width > 0f && dockBounds.contains(f) -> {
                if (isWidget) {
                    DropTarget.None // Widgets gehören nicht ins Dock
                } else {
                    val w = dockBounds.width / s.dockSlots
                    val slot = ((f.x - dockBounds.left) / w).toInt().coerceIn(0, s.dockSlots - 1)
                    val occ = placed.dockOccupant(slot, ownId)
                    DropTarget.At(Spot.Dock(slot), 1, 1, actionFor(src, occ), occ?.id)
                }
            }
            deskBounds.width > 0f && deskBounds.contains(f) -> {
                val w = spanX.coerceAtMost(cols)
                val h = spanY.coerceAtMost(rows)
                val cw = deskBounds.width / cols
                val ch = deskBounds.height / rows
                val fx = ((f.x - deskBounds.left) / cw).toInt().coerceIn(0, cols - 1)
                val fy = ((f.y - deskBounds.top) / ch).toInt().coerceIn(0, rows - 1)
                val tx = (fx - grabX).coerceIn(0, cols - w)
                val ty = (fy - grabY).coerceIn(0, rows - h)
                if (isWidget) {
                    val free = placed.isAreaFree(page, tx, ty, w, h, ownId)
                    DropTarget.At(Spot.Desk(page, tx, ty), w, h, if (free) DropAction.PLACE else DropAction.BLOCKED)
                } else {
                    val occ = placed.occupantAt(page, tx, ty, ownId)
                    DropTarget.At(Spot.Desk(page, tx, ty), 1, 1, actionFor(src, occ), occ?.id)
                }
            }
            else -> DropTarget.None
        }
    }

    fun reset() {
        source = null
        preview = DragPreview.DrawerButton
        moved = false
        target = DropTarget.None
        spanX = 1
        spanY = 1
        grabX = 0
        grabY = 0
        inDrawer = false
    }
}

private class GestureHolder {
    var topLeft = Offset.Zero
    var suppressTap = false
    var travelled = 0f
}

/**
 * Gesten für ein Symbol bzw. einen Listeneintrag: Tippen = [onClick];
 * lange drücken und ziehen = Drag & Drop; lange drücken und ohne Ziehen loslassen = [onMenu].
 */
@Composable
fun Modifier.launcherItem(
    vm: LauncherViewModel,
    gestureKey: Any,
    source: DragSource,
    preview: DragPreview,
    onClick: () -> Unit,
    onMenu: () -> Unit,
    spanX: Int = 1,
    spanY: Int = 1,
): Modifier {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val slop = LocalViewConfiguration.current.touchSlop
    val holder = remember { GestureHolder() }
    val currentSource by rememberUpdatedState(source)
    val currentPreview by rememberUpdatedState(preview)
    val currentClick by rememberUpdatedState(onClick)
    val currentMenu by rememberUpdatedState(onMenu)
    val currentSpanX by rememberUpdatedState(spanX)
    val currentSpanY by rememberUpdatedState(spanY)

    return this
        .onGloballyPositioned { holder.topLeft = it.positionInRoot() }
        .pointerInput(gestureKey) {
            detectTapGestures(
                onPress = { holder.suppressTap = false },
                onTap = {
                    if (!holder.suppressTap) currentClick()
                    holder.suppressTap = false
                },
            )
        }
        .pointerInput(gestureKey) {
            var myToken = -1L
            try {
                detectDragGesturesAfterLongPress(
                    onDragStart = { pos ->
                        holder.suppressTap = true
                        holder.travelled = 0f
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        myToken = vm.drag.begin(
                            currentSource, currentPreview, holder.topLeft + pos,
                            currentSpanX, currentSpanY, currentSpanX / 2, currentSpanY / 2,
                        )
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        holder.travelled += amount.getDistance()
                        if (!vm.drag.moved && holder.travelled > slop) vm.drag.moved = true
                        vm.dragBy(amount)
                    },
                    onDragEnd = {
                        if (!vm.drag.moved) {
                            vm.drag.reset()
                            currentMenu()
                        } else {
                            context.toast(vm.finishDrag())
                        }
                    },
                    onDragCancel = { vm.cancelDrag() },
                )
            } finally {
                // Element verschwand mitten im Ziehen: Drag sauber beenden
                if (vm.drag.active && vm.drag.token == myToken) vm.cancelDrag()
            }
        }
}

/** Entfernen-Feld oben und das Element am Finger; liegt über allen Ebenen. */
@Composable
fun BoxScope.DragOverlay(vm: LauncherViewModel) {
    val drag = vm.drag
    if (!drag.active || !drag.moved) return
    val density = LocalDensity.current
    val removeActive = drag.target == DropTarget.Remove

    if (drag.inDrawer) {
        // Im Drawer: Hinweis, wie es zum Desktop geht (kein Entfernen-Feld)
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(12.dp)
                .fillMaxWidth()
                .height(56.dp)
                .background(Color(0xCC1E3A5F), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.drag_to_desktop),
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
            )
        }
    } else Box(
        Modifier
            .align(Alignment.TopCenter)
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(12.dp)
            .fillMaxWidth()
            .height(56.dp)
            .onGloballyPositioned { drag.removeBounds = it.boundsInRoot() }
            .background(
                if (removeActive) Color(0xE6D32F2F) else Color(0xB3000000),
                RoundedCornerShape(16.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(if (drag.fromList) R.string.action_cancel else R.string.action_remove),
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
        )
    }

    val f = drag.finger
    when (val pv = drag.preview) {
        is DragPreview.Widget -> {
            val b = drag.deskBounds
            val cw = if (b.width > 0f) b.width / vm.deskCols else with(density) { 80.dp.toPx() }
            val ch = if (b.height > 0f) b.height / vm.deskRows else with(density) { 80.dp.toPx() }
            val wPx = cw * drag.spanX.coerceAtMost(vm.deskCols)
            val hPx = ch * drag.spanY.coerceAtMost(vm.deskRows)
            val left = f.x - (drag.grabX + 0.5f) * cw
            val top = f.y - (drag.grabY + 0.5f) * ch
            Box(
                Modifier
                    .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
                    .size(with(density) { wPx.toDp() }, with(density) { hPx.toDp() })
                    .padding(4.dp)
                    .background(Color(0x66000000), RoundedCornerShape(16.dp))
                    .border(2.dp, Color.White, RoundedCornerShape(16.dp))
                    .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (pv.image != null) {
                    Image(
                        bitmap = pv.image,
                        contentDescription = pv.label,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(0.85f),
                    )
                } else {
                    Text(pv.label, color = Color.White, textAlign = TextAlign.Center)
                }
            }
        }
        else -> {
            val previewDp = (vm.settings.iconSizeDp * 1.15f).dp
            val half = with(density) { previewDp.toPx() / 2f }
            val mod = Modifier
                .offset { IntOffset((f.x - half).roundToInt(), (f.y - half).roundToInt()) }
                .alpha(0.9f)
            if (pv is DragPreview.Folder) {
                FolderIcon(pv.apps, previewDp, mod)
            } else {
                AppIcon(app = (pv as? DragPreview.App)?.app, iconSize = previewDp, modifier = mod)
            }
        }
    }
}
