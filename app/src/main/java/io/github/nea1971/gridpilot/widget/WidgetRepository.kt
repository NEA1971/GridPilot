package io.github.nea1971.gridpilot.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import io.github.nea1971.gridpilot.R
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.UserManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** Ein verfügbares Widget (Anbieter) für die Widget-Liste. */
data class WidgetEntry(
    val key: String,
    val info: AppWidgetProviderInfo,
    val label: String,
    val appLabel: String,
)

/** Zugriff auf Widget-Host und Widget-Manager von Android. */
class WidgetRepository(private val context: Context) {

    val host = LauncherAppWidgetHost(context)
    val manager: AppWidgetManager = AppWidgetManager.getInstance(context)

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    fun infoFor(widgetId: Int): AppWidgetProviderInfo? = try {
        manager.getAppWidgetInfo(widgetId)
    } catch (e: Exception) {
        null
    }

    fun labelFor(info: AppWidgetProviderInfo?): String = try {
        info?.loadLabel(context.packageManager) ?: context.getString(R.string.widget_default_label)
    } catch (e: Exception) {
        context.getString(R.string.widget_default_label)
    }

    fun startListening() {
        try {
            host.startListening()
        } catch (_: Exception) {
        }
    }

    fun stopListening() {
        try {
            host.stopListening()
        } catch (_: Exception) {
        }
    }

    /** Installierter Widget-Anbieter zu einer Komponente (null = App fehlt). */
    fun findProvider(component: android.content.ComponentName): AppWidgetProviderInfo? = try {
        manager.installedProviders.firstOrNull { it.provider == component }
    } catch (e: Exception) {
        null
    }

    fun allocateId(): Int = host.allocateAppWidgetId()

    fun deleteId(widgetId: Int) {
        try {
            host.deleteAppWidgetId(widgetId)
        } catch (_: Exception) {
        }
    }

    /** Bindet ohne Nachfrage, falls GridPilot die Erlaubnis schon hat. */
    fun bindIfAllowed(widgetId: Int, info: AppWidgetProviderInfo): Boolean = try {
        manager.bindAppWidgetIdIfAllowed(widgetId, info.profile, info.provider, null)
    } catch (e: Exception) {
        false
    }

    /** Gibt Widget-IDs frei, die keinem abgelegten Widget mehr gehören. */
    fun cleanup(keep: Set<Int>) {
        try {
            host.appWidgetIds.filter { it !in keep }.forEach { deleteId(it) }
        } catch (_: Exception) {
        }
    }

    /** Alle installierten Widgets aller Profile, sortiert nach App und Name. */
    suspend fun loadProviders(): List<WidgetEntry> = withContext(Dispatchers.Default) {
        val pm = context.packageManager
        val result = mutableListOf<WidgetEntry>()
        for (user in launcherApps.profiles) {
            val serial = userManager.getSerialNumberForUser(user)
            val providers = try {
                manager.getInstalledProvidersForProfile(user)
            } catch (e: Exception) {
                emptyList()
            }
            for (info in providers) {
                val pkg = info.provider.packageName
                val appLabel = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (e: Exception) {
                    pkg
                }
                result += WidgetEntry(
                    key = "${info.provider.flattenToString()}#$serial",
                    info = info,
                    label = labelFor(info),
                    appLabel = appLabel,
                )
            }
        }
        val collator = Collator.getInstance(Locale.getDefault())
        result.sortedWith { a, b ->
            val c = collator.compare(a.appLabel, b.appLabel)
            if (c != 0) c else collator.compare(a.label, b.label)
        }
    }

    /** Vorschaubild eines Widgets (oder ersatzweise sein Symbol), höchstens [maxPx] groß. */
    suspend fun loadPreview(info: AppWidgetProviderInfo, maxPx: Int = 360): ImageBitmap? =
        withContext(Dispatchers.IO) {
            val d: Drawable? = try {
                info.loadPreviewImage(context, 0) ?: info.loadIcon(context, 0)
            } catch (e: Exception) {
                null
            }
            if (d == null) return@withContext null
            val w = if (d.intrinsicWidth > 0) d.intrinsicWidth else maxPx
            val h = if (d.intrinsicHeight > 0) d.intrinsicHeight else maxPx
            val scale = maxPx.toFloat() / max(w, h)
            val f = if (scale < 1f) scale else 1f
            try {
                d.toBitmap((w * f).roundToInt().coerceAtLeast(1), (h * f).roundToInt().coerceAtLeast(1))
                    .asImageBitmap()
            } catch (e: Exception) {
                null
            }
        }

    /** Ob das Widget beim Anlegen seinen Einrichtungsdialog braucht. */
    fun needsConfigure(info: AppWidgetProviderInfo): Boolean {
        if (info.configure == null) return false
        val optional = info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        return !optional
    }
}
