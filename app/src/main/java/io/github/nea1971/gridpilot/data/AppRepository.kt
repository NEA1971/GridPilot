package io.github.nea1971.gridpilot.data

import android.content.Context
import io.github.nea1971.gridpilot.R
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

/** Zugriff auf installierte Apps über die LauncherApps-Schnittstelle von Android. */
class AppRepository(private val context: Context) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    /** Kantenlänge der zwischengespeicherten Symbole in Pixeln. */
    private val iconPx = 192

    fun serialOf(user: UserHandle): Long = userManager.getSerialNumberForUser(user)

    /**
     * Lädt alle startbaren Apps aller Profile, alphabetisch sortiert. GridPilot selbst ist
     * dabei (öffnet beim Antippen die Einstellungen), aber nur aus dem eigenen Profil.
     * Mit [previous] und [changedPackages] werden die Symbole unveränderter Apps übernommen
     * statt neu gezeichnet; [changedPackages] = null bedeutet: alles neu laden.
     */
    suspend fun loadApps(
        previous: List<AppEntry> = emptyList(),
        changedPackages: Set<String>? = null,
    ): List<AppEntry> = withContext(Dispatchers.Default) {
        val reuse: Map<String, AppEntry> =
            if (changedPackages == null) emptyMap()
            else previous.filter { it.packageName !in changedPackages }.associateBy { it.key }
        val me = Process.myUserHandle()
        val result = mutableListOf<AppEntry>()
        for (user in launcherApps.profiles) {
            val serial = serialOf(user)
            val activities = try {
                launcherApps.getActivityList(null, user)
            } catch (e: Exception) {
                emptyList()
            }
            for (info in activities) {
                val comp = info.componentName
                if (comp.packageName == context.packageName && user != me) continue
                val key = "${comp.flattenToString()}#$serial"
                val icon: ImageBitmap = reuse[key]?.icon ?: try {
                    info.getBadgedIcon(0).toBitmap(iconPx, iconPx).asImageBitmap()
                } catch (e: Exception) {
                    ImageBitmap(iconPx, iconPx)
                }
                result += AppEntry(
                    key = key,
                    label = info.label?.toString() ?: comp.packageName,
                    packageName = comp.packageName,
                    component = comp,
                    user = user,
                    userSerial = serial,
                    isMainUser = user == me,
                    icon = icon,
                    category = try {
                        info.applicationInfo.category
                    } catch (e: Exception) {
                        -1
                    },
                )
            }
        }
        val collator = Collator.getInstance(Locale.getDefault())
        result.sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    /** Profilnummern der Profile, die gerade aktiv sind (pausierte Arbeitsprofile fehlen). */
    fun activeSerials(): Set<Long> = launcherApps.profiles
        .filter { u ->
            try {
                !userManager.isQuietModeEnabled(u) && userManager.isUserUnlocked(u)
            } catch (e: Exception) {
                false
            }
        }
        .map { serialOf(it) }
        .toSet()

    /**
     * Meldet Installationen, Updates und Deinstallationen.
     * [onChange] bekommt die betroffenen Pakete (null = unbekannt, alles neu laden),
     * das deinstallierte Paket (sonst null) und das Profil.
     */
    fun registerCallback(
        onChange: (packages: Set<String>?, removedPackage: String?, user: UserHandle?) -> Unit,
    ): LauncherApps.Callback {
        fun set(vararg p: String?): Set<String>? = p.filterNotNull().toSet().ifEmpty { null }
        val cb = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String?, user: UserHandle?) =
                onChange(set(packageName), packageName, user)
            override fun onPackageAdded(packageName: String?, user: UserHandle?) =
                onChange(set(packageName), null, user)
            override fun onPackageChanged(packageName: String?, user: UserHandle?) =
                onChange(set(packageName), null, user)
            override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) =
                onChange(packageNames?.let { set(*it) }, null, user)
            override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) =
                onChange(packageNames?.let { set(*it) }, null, user)
        }
        launcherApps.registerCallback(cb, Handler(Looper.getMainLooper()))
        return cb
    }

    fun unregisterCallback(cb: LauncherApps.Callback) {
        launcherApps.unregisterCallback(cb)
    }

    /** Startet eine App. Gibt bei Fehlern eine Meldung zurück, sonst null. */
    fun launch(app: AppEntry): String? = try {
        if (app.missing) {
            openStore(app.packageName)
        } else {
            launcherApps.startMainActivity(app.component, app.user, null, null)
        }
        null
    } catch (e: Exception) {
        context.getString(R.string.msg_cannot_start, app.label)
    }

    /** Öffnet die App im Play Store (bzw. im Browser, falls kein Store da ist). */
    fun openStore(pkg: String) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(market)
        } catch (e: Exception) {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openAppInfo(app: AppEntry) {
        try {
            launcherApps.startAppDetailsActivity(app.component, app.user, null, null)
        } catch (_: Exception) {
        }
    }

    fun uninstall(app: AppEntry) {
        try {
            val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    /** Pakete der Standard-Apps für Telefon, Nachrichten, Browser und Kamera (für das Dock beim ersten Start). */
    @Suppress("DEPRECATION")
    fun defaultDockPackages(): List<String> {
        val pm = context.packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
        return intents.mapNotNull { intent ->
            try {
                pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            } catch (e: Exception) {
                null
            }
        }.filter { it != "android" }.distinct()
    }
}
