package io.github.nea1971.gridpilot.ui

import android.appwidget.AppWidgetProviderInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.nea1971.gridpilot.LauncherViewModel
import io.github.nea1971.gridpilot.R
import androidx.compose.ui.res.stringResource
import io.github.nea1971.gridpilot.data.Placed
import io.github.nea1971.gridpilot.widget.LauncherWidgetHostView
import kotlin.math.roundToInt

/** Ein abgelegtes Widget: echte Android-Widget-Ansicht mit langem Drücken, Ziehen und Menü. */
@Composable
fun WidgetCell(
    vm: LauncherViewModel,
    p: Placed,
    cellW: Dp,
    cellH: Dp,
    showSheet: (SheetSpec) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val info: AppWidgetProviderInfo? = remember(p.widgetId) { vm.widgets.infoFor(p.widgetId) }
    val label = remember(info) { vm.widgets.labelFor(info) }
    val drag = vm.drag
    val beingDragged = drag.moved && (drag.source as? DragSource.Existing)?.placed?.id == p.id
    val currentP by rememberUpdatedState(p)
    val cellWpx = with(density) { cellW.toPx() }
    val cellHpx = with(density) { cellH.toPx() }
    val currentCell by rememberUpdatedState(Offset(cellWpx, cellHpx))

    if (info == null) {
        // Anbieter-App fehlt oder ist deaktiviert: Platzhalter, der sich verschieben/entfernen lässt
        Box(
            Modifier
                .fillMaxSize()
                .padding(4.dp)
                .background(Color(0x66000000), RoundedCornerShape(16.dp))
                .launcherItem(
                    vm = vm,
                    gestureKey = p.id,
                    source = DragSource.Existing(p),
                    preview = DragPreview.Widget(context.getString(R.string.widget_default_label), null),
                    onClick = {},
                    onMenu = { showSheet(widgetMenu(vm, p, context.getString(R.string.widget_default_label), null, context)) },
                    spanX = p.spanX,
                    spanY = p.spanY,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.widget_unavailable), color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        return
    }

    val listener = remember(p.id) {
        object : LauncherWidgetHostView.Listener {
            override fun onLongPress(localX: Float, localY: Float, windowX: Float, windowY: Float) {
                val cur = currentP
                val cell = currentCell
                val gx = if (cell.x > 0f) (localX / cell.x).toInt() else 0
                val gy = if (cell.y > 0f) (localY / cell.y).toInt() else 0
                vm.resizingId = null
                vm.drag.begin(
                    DragSource.Existing(cur),
                    DragPreview.Widget(label, null),
                    Offset(windowX, windowY),
                    cur.spanX, cur.spanY, gx, gy,
                )
            }

            override fun onDragBy(dx: Float, dy: Float, moved: Boolean) {
                if (moved && !vm.drag.moved) vm.drag.moved = true
                vm.dragBy(Offset(dx, dy))
            }

            override fun onRelease(moved: Boolean) {
                if (!vm.drag.moved) {
                    vm.drag.reset()
                    showSheet(widgetMenu(vm, currentP, label, info, context))
                } else {
                    context.toast(vm.finishDrag())
                }
            }

            override fun onCancel() {
                vm.cancelDrag()
            }
        }
    }

    val wDp = (cellW * p.spanX).value
    val hDp = (cellH * p.spanY).value

    AndroidView(
        factory = { ctx ->
            vm.widgets.host.createView(ctx, p.widgetId, info).also { v ->
                (v as? LauncherWidgetHostView)?.listener = listener
            }
        },
        update = { v ->
            (v as? LauncherWidgetHostView)?.let {
                it.listener = listener
                it.applySizeDp(wDp, hDp)
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .alpha(if (beingDragged) 0.3f else 1f),
    )
}

/** Menü nach langem Drücken (ohne Ziehen) auf ein Widget. */
fun widgetMenu(vm: LauncherViewModel, p: Placed, label: String, info: AppWidgetProviderInfo?, context: android.content.Context): SheetSpec {
    val actions = mutableListOf<SheetAction>()
    if (info != null && info.resizeMode != AppWidgetProviderInfo.RESIZE_NONE) {
        actions += SheetAction(context.getString(R.string.action_resize)) { vm.resizingId = p.id }
    }
    if (info?.configure != null) {
        actions += SheetAction(context.getString(R.string.action_setup)) { vm.widgetUi?.startReconfigure(p.widgetId) }
    }
    actions += SheetAction(context.getString(R.string.action_remove)) { vm.removePlaced(p) }
    return SheetSpec(title = label, actions = actions)
}

private enum class Edge { LEFT, RIGHT, TOP, BOTTOM }

/** Rahmen mit Anfassern zum Ändern der Widget-Größe (rastet zellenweise ein). */
@Composable
fun ResizeFrame(vm: LauncherViewModel, p: Placed, cellW: Dp, cellH: Dp, cols: Int, rows: Int) {
    val density = LocalDensity.current
    val cwPx = with(density) { cellW.toPx() }
    val chPx = with(density) { cellH.toPx() }
    val info = remember(p.widgetId) { vm.widgets.infoFor(p.widgetId) }
    val mode = info?.resizeMode ?: AppWidgetProviderInfo.RESIZE_BOTH
    val canH = mode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0
    val canV = mode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0
    val accent = Color(0xFF7FB2FF)

    Box(
        Modifier
            .offset(x = cellW * p.x, y = cellH * p.y)
            .size(cellW * p.spanX, cellH * p.spanY)
            .padding(2.dp)
            .border(2.dp, accent, RoundedCornerShape(12.dp))
    )

    val left = cellW * p.x
    val top = cellH * p.y
    val right = cellW * (p.x + p.spanX)
    val bottom = cellH * (p.y + p.spanY)
    val midX = cellW * (p.x + p.spanX / 2f)
    val midY = cellH * (p.y + p.spanY / 2f)
    // In der gedrehten Ansicht nur rechts/unten (die Lage gilt in der Hauptausrichtung)
    val derived = vm.derived
    if (canH) {
        if (!derived) ResizeHandle(vm, p, Edge.LEFT, left + 6.dp, midY, cwPx, chPx, cols, rows)
        ResizeHandle(vm, p, Edge.RIGHT, right - 6.dp, midY, cwPx, chPx, cols, rows)
    }
    if (canV) {
        if (!derived) ResizeHandle(vm, p, Edge.TOP, midX, top + 6.dp, cwPx, chPx, cols, rows)
        ResizeHandle(vm, p, Edge.BOTTOM, midX, bottom - 6.dp, cwPx, chPx, cols, rows)
    }
}

/** Ein runder Anfasser an einer Kante des Widget-Rahmens. */
@Composable
private fun ResizeHandle(
    vm: LauncherViewModel,
    p: Placed,
    edge: Edge,
    cx: Dp,
    cy: Dp,
    cwPx: Float,
    chPx: Float,
    gridCols: Int,
    gridRows: Int,
) {
    val context = LocalContext.current
    val currentP by rememberUpdatedState(p)
    val accent = Color(0xFF7FB2FF)
    val handle = 28.dp
    Box(
        Modifier
            .offset(x = cx - handle / 2, y = cy - handle / 2)
            .size(handle)
            .background(accent, CircleShape)
            .border(3.dp, Color.White, CircleShape)
            .pointerInput(edge, p.id, gridCols, gridRows) {
                var start = currentP
                var acc = 0f
                var failed = false
                detectDragGestures(
                    onDragStart = {
                        start = currentP
                        acc = 0f
                        failed = false
                    },
                    onDragEnd = {
                        if (failed) context.toast(context.getString(R.string.msg_not_enough_space))
                    },
                    onDrag = { change, d ->
                        change.consume()
                        val st = start
                        if (vm.derived) {
                            // Gedrehte Ansicht: nur Breite/Höhe; Prüfung in der Hauptanordnung
                            val main = vm.placed.firstOrNull { it.id == st.id }
                            if (edge == Edge.RIGHT) {
                                acc += d.x
                                val w = (st.spanX + (acc / cwPx).roundToInt()).coerceIn(1, gridCols - st.x)
                                if (!vm.resizeWidgetSpan(st.id, w, main?.spanY ?: st.spanY)) failed = true
                            } else if (edge == Edge.BOTTOM) {
                                acc += d.y
                                val h = (st.spanY + (acc / chPx).roundToInt()).coerceIn(1, gridRows - st.y)
                                if (!vm.resizeWidgetSpan(st.id, main?.spanX ?: st.spanX, h)) failed = true
                            }
                        } else {
                            when (edge) {
                                Edge.RIGHT -> {
                                    acc += d.x
                                    val w = (st.spanX + (acc / cwPx).roundToInt()).coerceIn(1, gridCols - st.x)
                                    vm.resizeWidget(st.id, st.x, st.y, w, st.spanY)
                                }
                                Edge.LEFT -> {
                                    acc += d.x
                                    val nx = (st.x + (acc / cwPx).roundToInt()).coerceIn(0, st.x + st.spanX - 1)
                                    vm.resizeWidget(st.id, nx, st.y, st.spanX + (st.x - nx), st.spanY)
                                }
                                Edge.BOTTOM -> {
                                    acc += d.y
                                    val h = (st.spanY + (acc / chPx).roundToInt()).coerceIn(1, gridRows - st.y)
                                    vm.resizeWidget(st.id, st.x, st.y, st.spanX, h)
                                }
                                Edge.TOP -> {
                                    acc += d.y
                                    val ny = (st.y + (acc / chPx).roundToInt()).coerceIn(0, st.y + st.spanY - 1)
                                    vm.resizeWidget(st.id, st.x, ny, st.spanX, st.spanY + (st.y - ny))
                                }
                            }
                        }
                    },
                )
            }
    )
}
