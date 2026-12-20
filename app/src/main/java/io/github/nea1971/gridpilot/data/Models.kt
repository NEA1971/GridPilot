package io.github.nea1971.gridpilot.data

import android.content.ComponentName
import android.os.UserHandle
import androidx.compose.ui.graphics.ImageBitmap

/** Höchstzahl der Desktop-Seiten. */
const val MAX_PAGES = 9

/** Schlüssel des Drawer-Buttons (wird wie eine App abgelegt). */
const val DRAWER_BUTTON_KEY = "gridpilot:drawer"

/** Schlüssel von Ordnern (Inhalt steht in [Placed.folderApps]). */
const val FOLDER_KEY = "gridpilot:folder"

/** Präfix im Schlüssel von Widgets. */
const val WIDGET_KEY_PREFIX = "widget:"

/** Eine startbare App (eine Launcher-Activity eines Benutzerprofils). */
data class AppEntry(
    /** Eindeutiger Schlüssel: "paket/klasse#profilnummer" */
    val key: String,
    val label: String,
    val packageName: String,
    val component: ComponentName,
    val user: UserHandle,
    val userSerial: Long,
    val isMainUser: Boolean,
    val icon: ImageBitmap,
    /** App-Kategorie laut Android (ApplicationInfo.CATEGORY_…), -1 = keine Angabe. */
    val category: Int = -1,
    /** Platzhalter für eine nicht installierte App (aus einer Sicherung). */
    val missing: Boolean = false,
)

/** Ein Platz auf dem Desktop oder im Dock. */
sealed interface Spot {
    data class Desk(val page: Int, val x: Int, val y: Int) : Spot
    data class Dock(val slot: Int) : Spot
}

/**
 * Ein abgelegtes Symbol oder Widget. Im Dock steht der Platz in [x], page und y sind dann 0.
 * Widgets haben [widgetId] > 0 und belegen [spanX] × [spanY] Zellen ab (x, y).
 */
data class Placed(
    val id: Long,
    val appKey: String,
    val inDock: Boolean,
    val page: Int,
    val x: Int,
    val y: Int,
    val spanX: Int = 1,
    val spanY: Int = 1,
    val widgetId: Int = 0,
    /** Nur bei Ordnern: Name (leer = Standardname) und enthaltene App-Schlüssel. */
    val folderTitle: String = "",
    val folderApps: List<String> = emptyList(),
) {
    /** Widget (widgetId -1 = Platzhalter, z. B. nach dem Wiederherstellen, bis es neu angelegt ist). */
    val isWidget: Boolean get() = widgetId != 0
    val isFolder: Boolean get() = appKey == FOLDER_KEY

    /** Eine gewöhnliche App (kein Widget, Ordner oder Drawer-Button). */
    val isPlainApp: Boolean get() = !isWidget && !isFolder && appKey != DRAWER_BUTTON_KEY

    /** Liegt die Zelle (cx, cy) auf Seite [page] unter diesem Element? */
    fun covers(page: Int, cx: Int, cy: Int): Boolean =
        !inDock && this.page == page && cx in x until x + spanX && cy in y until y + spanY

    fun spot(): Spot = if (inDock) Spot.Dock(x) else Spot.Desk(page, x, y)

    fun moveTo(target: Spot): Placed = when (target) {
        is Spot.Desk -> copy(inDock = false, page = target.page, x = target.x, y = target.y)
        is Spot.Dock -> copy(inDock = true, page = 0, x = target.slot, y = 0)
    }

    val isDrawerButton: Boolean get() = appKey == DRAWER_BUTTON_KEY

    /** Paketname aus dem Schlüssel ("paket/klasse#profil" bzw. "widget:paket/klasse#profil"). */
    val packageName: String get() = appKey.removePrefix(WIDGET_KEY_PREFIX).substringBefore('/')

    /** Profilnummer aus dem Schlüssel. */
    val userSerial: Long get() = appKey.substringAfterLast('#').toLongOrNull() ?: 0L
}

/** Alle einstellbaren Werte von Etappe 1. */
data class GridSettings(
    val desktopColumns: Int = 5,
    val desktopRows: Int = 6,
    val desktopPages: Int = 3,
    val defaultPage: Int = 0,
    val desktopLabels: Boolean = true,
    val drawerColumns: Int = 5,
    val drawerLabels: Boolean = true,
    val drawerAlpha: Float = 0.85f,
    val dockSlots: Int = 5,
    val dockBackground: Boolean = true,
    val iconSizeDp: Int = 52,
    val showDrawerButton: Boolean = true,
    /** Spalten des Drawers im Querformat. */
    val drawerColumnsLandscape: Int = 8,
    /** Drawer: Ordner vor den Apps anzeigen. */
    val drawerFoldersFirst: Boolean = false,
    /** Benachrichtigungs-Plaketten: 0 = aus, 1 = Zahl, 2 = Punkt. */
    val badgeMode: Int = 0,
) {
    fun normalized(): GridSettings {
        val pages = desktopPages.coerceIn(1, MAX_PAGES)
        return copy(
            desktopColumns = desktopColumns.coerceIn(2, 12),
            desktopRows = desktopRows.coerceIn(2, 12),
            desktopPages = pages,
            defaultPage = defaultPage.coerceIn(0, pages - 1),
            drawerColumns = drawerColumns.coerceIn(2, 10),
            drawerColumnsLandscape = drawerColumnsLandscape.coerceIn(2, 16),
            drawerAlpha = drawerAlpha.coerceIn(0f, 1f),
            dockSlots = dockSlots.coerceIn(0, 9),
            iconSizeDp = iconSizeDp.coerceIn(32, 80),
            badgeMode = badgeMode.coerceIn(0, 2),
        )
    }
}

// ------------------------------------------------------------------ Belegung (mit Widget-Flächen)

/** Element, das die Desktop-Zelle (cx, cy) belegt; [ignoreId] wird übergangen. */
fun List<Placed>.occupantAt(page: Int, cx: Int, cy: Int, ignoreId: Long? = null): Placed? =
    firstOrNull { it.id != ignoreId && it.covers(page, cx, cy) }

/** Element im Dock-Platz [slot]. */
fun List<Placed>.dockOccupant(slot: Int, ignoreId: Long? = null): Placed? =
    firstOrNull { it.id != ignoreId && it.inDock && it.x == slot }

/** Ist die Fläche w × h ab (x, y) auf Seite [page] frei? */
fun List<Placed>.isAreaFree(page: Int, x: Int, y: Int, w: Int, h: Int, ignoreId: Long? = null): Boolean =
    none {
        it.id != ignoreId && !it.inDock && it.page == page &&
            it.x < x + w && x < it.x + it.spanX && it.y < y + h && y < it.y + it.spanY
    }

// ------------------------------------------------------------------ Drawer-Reiter

/** Reiter nach App-Kategorie oder selbst angelegt; beide Stände werden getrennt gespeichert. */
enum class TabMode { CATEGORY, CUSTOM }

/** ID des festen Reiters "Sonstige". */
const val OTHER_TAB_ID = 0L

/**
 * Ein Reiter im App-Drawer. [name] = null: Name kommt aus der Kategorie bzw. "Sonstige".
 * [category] = Android-App-Kategorie, deren Apps automatisch hier landen (-1 = keine).
 */
data class DrawerTab(val id: Long, val name: String?, val category: Int = -1)

/** Ein Ordner im App-Drawer; steht im Reiter [tabId] und enthält die App-Schlüssel [apps]. */
data class DrawerFolder(val id: Long, val name: String, val tabId: Long, val apps: List<String>)

/** Alle Reiter, die manuellen Zuordnungen App-Schlüssel → Reiter-ID und die Drawer-Ordner. */
data class TabsState(
    val tabs: List<DrawerTab> = listOf(DrawerTab(OTHER_TAB_ID, null)),
    val assign: Map<String, Long> = emptyMap(),
    val folders: List<DrawerFolder> = emptyList(),
) {
    /** Drawer-Ordner, in dem die App liegt (null = keiner). */
    fun folderOf(appKey: String): DrawerFolder? = folders.firstOrNull { appKey in it.apps }

    /** Reiter eines Drawer-Ordners (fällt auf "Sonstige" zurück, wenn der Reiter fehlt). */
    fun tabOfFolder(f: DrawerFolder): Long = if (tabs.any { it.id == f.tabId }) f.tabId else OTHER_TAB_ID

    /** Reiter, in dem eine App steht: manuelle Zuordnung, sonst Kategorie-Reiter, sonst "Sonstige". */
    fun tabOf(app: AppEntry): Long {
        val manual = assign[app.key]
        if (manual != null && tabs.any { it.id == manual }) return manual
        if (app.category >= 0) tabs.firstOrNull { it.category == app.category }?.let { return it.id }
        return OTHER_TAB_ID
    }
}

// ------------------------------------------------------------------ Drawer-Einträge

/** Ein Eintrag im Drawer-Raster: App oder Drawer-Ordner. */
sealed interface DrawerItem {
    val itemKey: String
    val sortName: String
}

data class DrawerAppItem(val app: AppEntry) : DrawerItem {
    override val itemKey: String get() = "a:" + app.key
    override val sortName: String get() = app.label
}

data class DrawerFolderItem(val folder: DrawerFolder, val name: String, val apps: List<AppEntry>) : DrawerItem {
    override val itemKey: String get() = "f:" + folder.id
    override val sortName: String get() = name
}

// ------------------------------------------------------------------ Querformat

/**
 * Berechnet die Desktop-Anordnung im Querformat aus der Hochkant-Anordnung:
 * Spalten und Zeilen sind getauscht, die Elemente bleiben in Lesereihenfolge (Zeile für Zeile).
 * Widgets kommen an die erste passende Stelle ab ihrer Position und werden notfalls verkleinert.
 */
fun landscapeLayout(placed: List<Placed>, s: GridSettings): List<Placed> {
    val pc = s.desktopColumns
    val lc = s.desktopRows
    val lr = s.desktopColumns
    val result = placed.filter { it.inDock }.toMutableList()
    placed.filter { !it.inDock }.groupBy { it.page }.forEach { (_, items) ->
        val occ = Array(lr) { BooleanArray(lc) }
        fun fits(x: Int, y: Int, w: Int, h: Int): Boolean {
            if (x < 0 || y < 0 || x + w > lc || y + h > lr) return false
            for (yy in y until y + h) for (xx in x until x + w) if (occ[yy][xx]) return false
            return true
        }
        fun findPos(start: Int, w: Int, h: Int): Int? {
            val total = lc * lr
            for (i in start.coerceIn(0, total) until total) if (fits(i % lc, i / lc, w, h)) return i
            for (i in 0 until start.coerceIn(0, total)) if (fits(i % lc, i / lc, w, h)) return i
            return null
        }
        for (p in items.sortedWith(compareBy({ it.y }, { it.x }))) {
            var w = p.spanX.coerceAtMost(lc)
            var h = p.spanY.coerceAtMost(lr)
            val start = p.y * pc + p.x
            var pos = findPos(start, w, h)
            while (pos == null && (w > 1 || h > 1)) {
                if (w >= h && w > 1) w-- else h--
                pos = findPos(start, w, h)
            }
            if (pos == null) continue
            val x = pos % lc
            val y = pos / lc
            for (yy in y until y + h) for (xx in x until x + w) occ[yy][xx] = true
            result += p.copy(x = x, y = y, spanX = w, spanY = h)
        }
    }
    return result
}
