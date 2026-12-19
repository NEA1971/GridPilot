package io.github.nea1971.gridpilot.widget.toggles

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.inputmethod.InputMethodManager
import android.widget.RemoteViews
import io.github.nea1971.gridpilot.R

private const val EXTRA_TOGGLE = "io.github.nea1971.gridpilot.TOGGLE"
private const val EXTRA_WIDGET = "io.github.nea1971.gridpilot.TOGGLE_WIDGET"

/** Android-Widget "GridPilot-Schalter". */
class ToggleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { update(context, appWidgetManager, it, force = true) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle?) {
        update(context, appWidgetManager, appWidgetId, force = true)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach {
            ToggleLogic.removeConfig(context, it)
            lastDrawn.remove(it)
        }
    }

    companion object {
        /** Zuletzt gezeichneter Zustand je Widget; unverändert → nicht neu zeichnen (spart Akku). */
        private val lastDrawn = mutableMapOf<Int, String>()

        /**
         * Alle Schalter-Widgets aktualisieren (z. B. nach einem Tipp oder wenn GridPilot sichtbar wird).
         * Gezeichnet wird nur, wenn sich ein Schalter geändert hat.
         */
        fun updateAll(context: Context) {
            try {
                val mgr = AppWidgetManager.getInstance(context)
                mgr.getAppWidgetIds(ComponentName(context, ToggleWidgetProvider::class.java))
                    .forEach { update(context, mgr, it) }
            } catch (_: Exception) {
            }
        }

        fun update(context: Context, mgr: AppWidgetManager, widgetId: Int, force: Boolean = false) {
            val types = ToggleLogic.togglesFor(context, widgetId)
            val states = types.map { ToggleLogic.state(context, it, widgetId) }
            val signature = types.zip(states).joinToString("|") { (t, st) -> "${t.name}:${st.on}:${st.iconRes}:${st.label}" }
            synchronized(lastDrawn) {
                if (!force && lastDrawn[widgetId] == signature) return
                lastDrawn[widgetId] = signature
            }
            val root = RemoteViews(context.packageName, R.layout.widget_toggles)
            root.removeAllViews(R.id.toggle_container)
            types.forEachIndexed { i, type ->
                val st = states[i]
                val item = RemoteViews(context.packageName, R.layout.widget_toggle_item)
                item.setImageViewResource(R.id.toggle_icon, st.iconRes)
                item.setInt(R.id.toggle_btn, "setBackgroundResource", if (st.on) R.drawable.toggle_bg_on else R.drawable.toggle_bg_off)
                item.setTextViewText(R.id.toggle_label, st.label)
                item.setOnClickPendingIntent(R.id.toggle_root, clickIntent(context, type, widgetId, i))
                root.addView(R.id.toggle_container, item)
            }
            mgr.updateAppWidget(widgetId, root)
        }

        private fun clickIntent(context: Context, type: ToggleType, widgetId: Int, index: Int): PendingIntent {
            val request = widgetId * 32 + index
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return if (ToggleLogic.needsActivity(context, type)) {
                val intent = Intent(context, ToggleActionActivity::class.java)
                    .putExtra(EXTRA_TOGGLE, type.name)
                    .putExtra(EXTRA_WIDGET, widgetId)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                PendingIntent.getActivity(context, request, intent, flags)
            } else {
                val intent = Intent(context, ToggleActionReceiver::class.java)
                    .putExtra(EXTRA_TOGGLE, type.name)
                    .putExtra(EXTRA_WIDGET, widgetId)
                PendingIntent.getBroadcast(context, request, intent, flags)
            }
        }
    }
}

/** Empfängt Tipps auf Schalter, die direkt geschaltet werden können. */
class ToggleActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val type = ToggleType.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_TOGGLE) } ?: return
        val widgetId = intent.getIntExtra(EXTRA_WIDGET, 0)
        ToggleLogic.performDirect(context, type, widgetId)
        ToggleWidgetProvider.updateAll(context)
    }
}

/**
 * Unsichtbare Activity für Schalter, die ein Fenster brauchen
 * (WLAN-/Bluetooth-/Internet-/Standort-Fenster, Berechtigungen, Tastaturauswahl).
 */
class ToggleActionActivity : Activity() {

    private var showImePicker = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val type = ToggleType.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_TOGGLE) }
        val widgetId = intent.getIntExtra(EXTRA_WIDGET, 0)
        if (type == null) {
            finish()
            return
        }
        if (type == ToggleType.KEYBOARD && !ToggleLogic.canWriteSecure(this)) {
            // Ohne Freigabe: Tastaturauswahl von Android zeigen (geht erst, wenn das Fenster den Fokus hat)
            showImePicker = true
            return
        }
        ToggleLogic.performInActivity(this, type, widgetId)
        ToggleWidgetProvider.updateAll(this)
        finish()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && showImePicker) {
            showImePicker = false
            getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
            Handler(Looper.getMainLooper()).postDelayed({
                ToggleWidgetProvider.updateAll(this)
                finish()
            }, 600)
        }
    }

    override fun onResume() {
        super.onResume()
        ToggleWidgetProvider.updateAll(this)
    }
}
