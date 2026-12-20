package io.github.nea1971.gridpilot.notify

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.UserManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat

/**
 * Zählstand der Benachrichtigungen je App, Schlüssel "paket#profilnummer".
 * Wird vom [BadgeService] gefüllt und von der Oberfläche gelesen.
 */
object BadgeState {
    var counts by mutableStateOf<Map<String, Int>>(emptyMap())
        internal set

    /** Anzahl für eine App (Schlüssel "paket/klasse#profilnummer" oder "paket#profilnummer"). */
    fun countFor(appKey: String): Int {
        val pkg = appKey.substringBefore('/').substringBefore('#')
        val serial = appKey.substringAfterLast('#', "")
        return counts["$pkg#$serial"] ?: 0
    }

    /** Hat der Nutzer GridPilot den Zugriff auf Benachrichtigungen erlaubt? */
    fun hasAccess(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /** Öffnet die Android-Seite, auf der der Zugriff auf Benachrichtigungen erlaubt wird. */
    fun openAccessSettings(context: Context) {
        val comp = ComponentName(context, BadgeService::class.java)
        val detail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, comp.flattenToString())
        } else null
        val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        for (intent in listOfNotNull(detail, list)) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
            }
        }
    }

    /** Bittet Android, den Dienst neu zu verbinden (z. B. nachdem der Zugriff erteilt wurde). */
    fun rebind(context: Context) {
        if (!hasAccess(context)) {
            counts = emptyMap()
            return
        }
        try {
            NotificationListenerService.requestRebind(ComponentName(context, BadgeService::class.java))
        } catch (_: Exception) {
        }
    }
}

/**
 * Liest mit, welche App wie viele Benachrichtigungen hat (nur die Anzahl, keine Inhalte).
 * Dauerhafte Benachrichtigungen (Musik, Navigation, Downloads …) und Gruppen-Sammelbenachrichtigungen
 * zählen nicht. Liefert eine App eine eigene Zahl mit (z. B. „5 neue Nachrichten“), wird diese verwendet.
 */
class BadgeService : NotificationListenerService() {

    override fun onListenerConnected() = recount()

    override fun onListenerDisconnected() {
        BadgeState.counts = emptyMap()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = recount()

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = recount()

    private fun recount() {
        val list = try {
            activeNotifications ?: emptyArray()
        } catch (_: Exception) {
            return
        }
        val um = getSystemService(UserManager::class.java)
        val result = HashMap<String, Int>()
        for (sbn in list) {
            if (sbn.packageName == packageName) continue
            val n = sbn.notification ?: continue
            if (sbn.isOngoing) continue
            val flags = n.flags
            if (flags and Notification.FLAG_GROUP_SUMMARY != 0) continue
            if (flags and Notification.FLAG_FOREGROUND_SERVICE != 0) continue
            val serial = try {
                um.getSerialNumberForUser(sbn.user)
            } catch (_: Exception) {
                0L
            }
            val add = if (n.number > 0) n.number else 1
            val key = "${sbn.packageName}#$serial"
            result[key] = (result[key] ?: 0) + add
        }
        if (result != BadgeState.counts) BadgeState.counts = result
    }
}
