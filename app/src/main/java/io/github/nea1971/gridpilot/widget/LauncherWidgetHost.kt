package io.github.nea1971.gridpilot.widget

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlin.math.hypot

/** Kennung des Widget-Hosts von GridPilot (frei gewählt, muss nur gleich bleiben). */
const val GRIDPILOT_HOST_ID = 0x4750

/** Widget-Host, der unsere eigene HostView mit Long-Press-Erkennung erzeugt. */
class LauncherAppWidgetHost(context: Context) : AppWidgetHost(context, GRIDPILOT_HOST_ID) {
    override fun onCreateView(
        context: Context,
        appWidgetId: Int,
        appWidget: AppWidgetProviderInfo?,
    ): AppWidgetHostView = LauncherWidgetHostView(context)
}

/**
 * HostView, die langes Drücken auf dem Widget erkennt (auch über klickbaren Widget-Elementen)
 * und danach die Fingerbewegung für Drag & Drop meldet.
 */
class LauncherWidgetHostView(context: Context) : AppWidgetHostView(context) {

    interface Listener {
        /** Lange gedrückt; lokale Position im Widget und Position im Fenster. */
        fun onLongPress(localX: Float, localY: Float, windowX: Float, windowY: Float)
        fun onDragBy(dx: Float, dy: Float, moved: Boolean)
        fun onRelease(moved: Boolean)
        fun onCancel()
    }

    var listener: Listener? = null

    private val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()

    private var downX = 0f
    private var downY = 0f
    private var localX = 0f
    private var localY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var pending = false
    private var longPressed = false
    private var moved = false
    private var travelled = 0f

    private var lastWidthDp = -1f
    private var lastHeightDp = -1f

    private val longPressRunnable = Runnable {
        if (!pending) return@Runnable
        pending = false
        longPressed = true
        moved = false
        travelled = 0f
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        // Ab jetzt gehören die Fingerbewegungen uns (Desktop soll nicht blättern)
        parent?.requestDisallowInterceptTouchEvent(true)
        val loc = IntArray(2)
        getLocationInWindow(loc)
        listener?.onLongPress(localX, localY, loc[0] + localX, loc[1] + localY)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        val wasLong = longPressed
        track(ev)
        // Nach dem langen Drücken bekommen die Widget-Elemente ein CANCEL (kein versehentlicher Klick)
        return wasLong || longPressed
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        track(ev)
        return true
    }

    private fun track(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(longPressRunnable)
                longPressed = false
                pending = true
                downX = ev.x
                downY = ev.y
                localX = ev.x
                localY = ev.y
                lastRawX = ev.rawX
                lastRawY = ev.rawY
                postDelayed(longPressRunnable, longPressTimeout)
            }
            MotionEvent.ACTION_MOVE -> {
                if (longPressed) {
                    val dx = ev.rawX - lastRawX
                    val dy = ev.rawY - lastRawY
                    lastRawX = ev.rawX
                    lastRawY = ev.rawY
                    travelled += hypot(dx, dy)
                    if (travelled > slop) moved = true
                    listener?.onDragBy(dx, dy, moved)
                } else if (pending) {
                    localX = ev.x
                    localY = ev.y
                    lastRawX = ev.rawX
                    lastRawY = ev.rawY
                    if (hypot(ev.x - downX, ev.y - downY) > slop) {
                        pending = false
                        removeCallbacks(longPressRunnable)
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPressRunnable)
                pending = false
                if (longPressed) {
                    longPressed = false
                    listener?.onRelease(moved)
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressRunnable)
                pending = false
                if (longPressed) {
                    longPressed = false
                    listener?.onCancel()
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                pending = false
                removeCallbacks(longPressRunnable)
            }
        }
    }

    /** Teilt dem Widget seine Größe in dp mit (nur wenn sie sich geändert hat). */
    fun applySizeDp(widthDp: Float, heightDp: Float) {
        if (widthDp <= 0f || heightDp <= 0f) return
        if (widthDp == lastWidthDp && heightDp == lastHeightDp) return
        lastWidthDp = widthDp
        lastHeightDp = heightDp
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                updateAppWidgetSize(Bundle(), listOf(SizeF(widthDp, heightDp)))
            } else {
                @Suppress("DEPRECATION")
                updateAppWidgetSize(
                    null,
                    widthDp.toInt(), heightDp.toInt(), widthDp.toInt(), heightDp.toInt(),
                )
            }
        } catch (_: Exception) {
        }
    }
}
