package io.github.nea1971.gridpilot

import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.UserHandle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.nea1971.gridpilot.data.AppEntry
import io.github.nea1971.gridpilot.data.AppRepository
import io.github.nea1971.gridpilot.data.DRAWER_BUTTON_KEY
import io.github.nea1971.gridpilot.data.DrawerAppItem
import io.github.nea1971.gridpilot.data.DrawerFolder
import io.github.nea1971.gridpilot.data.DrawerFolderItem
import io.github.nea1971.gridpilot.data.DrawerItem
import io.github.nea1971.gridpilot.data.DrawerTab
import io.github.nea1971.gridpilot.data.HiddenStore
import io.github.nea1971.gridpilot.data.landscapeLayout
import io.github.nea1971.gridpilot.data.FOLDER_KEY
import io.github.nea1971.gridpilot.data.OTHER_TAB_ID
import io.github.nea1971.gridpilot.data.TabMode
import io.github.nea1971.gridpilot.data.TabStore
import io.github.nea1971.gridpilot.data.TabsState
import io.github.nea1971.gridpilot.data.GridSettings
import io.github.nea1971.gridpilot.data.LayoutStore
import io.github.nea1971.gridpilot.data.MAX_PAGES
import io.github.nea1971.gridpilot.data.Placed
import io.github.nea1971.gridpilot.data.SettingsStore
import io.github.nea1971.gridpilot.data.Spot
import io.github.nea1971.gridpilot.data.WIDGET_KEY_PREFIX
import io.github.nea1971.gridpilot.data.dockOccupant
import io.github.nea1971.gridpilot.data.isAreaFree
import io.github.nea1971.gridpilot.data.occupantAt
import io.github.nea1971.gridpilot.ui.DragController
import io.github.nea1971.gridpilot.ui.DragSource
import io.github.nea1971.gridpilot.ui.DrawerDrop
import io.github.nea1971.gridpilot.ui.FolderRef
import io.github.nea1971.gridpilot.ui.DropAction
import io.github.nea1971.gridpilot.ui.DropTarget
import io.github.nea1971.gridpilot.widget.WidgetEntry
import io.github.nea1971.gridpilot.widget.WidgetRepository
import kotlinx.coroutines.Job
import org.json.JSONArray
import org.json.JSONObject
import io.github.nea1971.gridpilot.data.BackupCodec
import io.github.nea1971.gridpilot.data.PlaceholderInfo
import io.github.nea1971.gridpilot.data.PlaceholderStore
import io.github.nea1971.gridpilot.data.infoToJson
import io.github.nea1971.gridpilot.ui.currentAppLanguage
import io.github.nea1971.gridpilot.ui.setAppLanguage
import io.github.nea1971.gridpilot.widget.toggles.ToggleLogic
import io.github.nea1971.gridpilot.widget.toggles.ToggleType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.ceil

/** Schnittstelle zur Activity für Dialoge, die ein Ergebnis zurückliefern (Widget anlegen). */
interface WidgetUi {
    fun startBind(intent: Intent)
    fun startConfigure(appWidgetId: Int)
    fun startReconfigure(appWidgetId: Int)
}

/** Zentraler Zustand des Launchers: Apps, Widgets, Einstellungen, Belegung von Desktop und Dock. */
class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = AppRepository(application)
    private val settingsStore = SettingsStore(application)
    private val layoutStore = LayoutStore(application)
    val widgets = WidgetRepository(application)

    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set
    var appsByKey by mutableStateOf<Map<String, AppEntry>>(emptyMap())
        private set
    var loading by mutableStateOf(true)
        private set

    var settings by mutableStateOf(settingsStore.load())
        private set
    var placed by mutableStateOf(layoutStore.load())
        private set

    var drawerOpen by mutableStateOf(false)
    var settingsOpen by mutableStateOf(false)
    var widgetPickerOpen by mutableStateOf(false)

    /** Verfügbare Widgets für die Widget-Liste (null = noch nicht geladen). */
    var widgetEntries by mutableStateOf<List<WidgetEntry>?>(null)
        private set

    /** ID des Widgets, dessen Größe gerade geändert wird (null = keins). */
    var resizingId by mutableStateOf<Long?>(null)

    /** Wird bei jedem Druck auf die Home-Taste erhöht, damit der Desktop zur Startseite springt. */
    var homeEvent by mutableIntStateOf(0)
        private set

    /** Zustand eines laufenden Drag & Drop. */
    val drag = DragController()

    /** Aktuell sichtbare Desktop-Seite (vom Pager gemeldet). */
    var currentPage by mutableIntStateOf(0)

    /** Von der Activity gesetzt, solange sie läuft. */
    var widgetUi: WidgetUi? = null

    private data class PendingWidget(
        val widgetId: Int,
        val info: AppWidgetProviderInfo,
        val spot: Spot.Desk,
        val w: Int,
        val h: Int,
        /** Beim Wiederherstellen: vorhandener Platzhalter, der das neue Widget bekommt. */
        val replaceId: Long? = null,
    )

    private var pendingWidget: PendingWidget? = null

    private fun str(id: Int, vararg args: Any): String = getApplication<Application>().getString(id, *args)

    // ---------------------------------------------------------------- Ordner und Reiter (Zustand)

    /** ID des geöffneten Ordners (null = keiner). */
    var openFolderId by mutableStateOf<Long?>(null)

    /** true: der geöffnete Ordner zeigt gleich das Umbenennen-Feld. */
    var folderRenaming by mutableStateOf(false)

    private val tabStore = TabStore(application)

    /** Aktiver Reiter-Modus (Kategorie oder benutzerdefiniert). */
    var tabMode by mutableStateOf(tabStore.mode)
        private set

    private var tabsInitialized = tabStore.load(TabMode.CATEGORY) != null

    /** Drawer-Reiter und Zuordnungen des aktiven Modus. */
    var tabs by mutableStateOf(tabStore.load(tabStore.mode) ?: TabsState())
        private set

    /** App, für die gerade ein neuer Reiter angelegt wird (Namensdialog offen). */
    var newTabForApp by mutableStateOf<String?>(null)

    /** Reiter, der gerade umbenannt wird (Namensdialog offen). */
    var renameTabId by mutableStateOf<Long?>(null)

    var tabsSettingsOpen by mutableStateOf(false)

    // ---------------------------------------------------------------- Ausgeblendete Apps, Drawer-Ordner, Querformat (Zustand)

    private val hiddenStore = HiddenStore(application)

    /** Schlüssel der ausgeblendeten Apps. */
    var hidden by mutableStateOf(hiddenStore.load())
        private set

    var hiddenAppsOpen by mutableStateOf(false)

    /** Alle Apps ohne die ausgeblendeten. */
    val visibleApps: List<AppEntry> get() = apps.filter { it.key !in hidden }

    /** Ordner, dessen App-Auswahl gerade offen ist. */
    var folderAppsPicker by mutableStateOf<FolderRef?>(null)

    /** Geöffneter Drawer-Ordner. */
    var openDrawerFolderId by mutableStateOf<Long?>(null)

    /** App, für die gerade ein neuer Drawer-Ordner angelegt wird (Namensdialog offen). */
    var newDrawerFolderForApp by mutableStateOf<String?>(null)

    /** Drawer-Ordner, der gerade umbenannt wird (Namensdialog offen). */
    var renameDrawerFolderId by mutableStateOf<Long?>(null)

    /** true = Gerät im Querformat (vom Desktop gemeldet). */
    var landscape by mutableStateOf(false)

    // ---------------------------------------------------------------- Hauptausrichtung (gerätebezogen)

    private val devicePrefs = application.getSharedPreferences("device", android.content.Context.MODE_PRIVATE)

    /** Gerät mit kürzester Seite ab 600 dp gilt als Tablet. */
    val isTablet: Boolean = application.resources.configuration.smallestScreenWidthDp >= 600

    /** Einstellung Hauptausrichtung: 0 = automatisch, 1 = hochkant, 2 = quer. Wird nicht wiederhergestellt. */
    var mainOrientationSetting by mutableIntStateOf(devicePrefs.getInt("mainOrientation", 0))
        private set

    /** true = Spalten/Zeilen und Anordnung gelten für das Querformat. */
    val mainIsLandscape: Boolean
        get() = when (mainOrientationSetting) {
            1 -> false
            2 -> true
            else -> isTablet
        }

    /** true = die aktuelle Ausrichtung ist nicht die Hauptausrichtung (Anordnung wird gedreht berechnet). */
    val derived: Boolean get() = landscape != mainIsLandscape

    /** Spalten/Zeilen des Desktops in der aktuellen Ausrichtung. */
    val deskCols: Int get() = if (derived) settings.desktopRows else settings.desktopColumns
    val deskRows: Int get() = if (derived) settings.desktopColumns else settings.desktopRows

    private val viewPlacedState = derivedStateOf { if (derived) landscapeLayout(placed, settings) else placed }

    /** Belegung, wie sie angezeigt wird (in der anderen Ausrichtung aus der Hauptanordnung berechnet). */
    val viewPlaced: List<Placed> get() = viewPlacedState.value

    /** Ändert die Hauptausrichtung; wechselt sie dadurch, wird die Anordnung gedreht übernommen. */
    fun changeMainOrientation(mode: Int) {
        mainOrientationSetting = mode
        devicePrefs.edit().putInt("mainOrientation", mode).apply()
        applyMainOrientation()
    }

    /**
     * Gleicht die gespeicherte Anordnung an die Hauptausrichtung an: Wurde sie für die andere Ausrichtung
     * angelegt (anderes Gerät, Sicherung, geänderte Einstellung), werden Spalten/Zeilen getauscht und die
     * Anordnung in Lesereihenfolge gedreht.
     */
    private fun applyMainOrientation(storedLandscape: Boolean = devicePrefs.getBoolean("layoutLandscape", false)) {
        if (storedLandscape != mainIsLandscape) {
            val s = settings
            savePlaced(landscapeLayout(placed, s))
            val n = s.copy(
                desktopColumns = s.desktopRows,
                desktopRows = s.desktopColumns,
                drawerColumns = s.drawerColumnsLandscape,
                drawerColumnsLandscape = s.drawerColumns,
            ).normalized()
            settings = n
            settingsStore.save(n)
            reflow()
        }
        devicePrefs.edit().putBoolean("layoutLandscape", mainIsLandscape).apply()
    }

    /** Rechnet eine Desktop-Zelle der gedrehten Ansicht in die Hauptanordnung um (Lesereihenfolge). */
    fun toPortraitSpot(spot: Spot): Spot {
        if (!derived || spot !is Spot.Desk) return spot
        val idx = spot.y * deskCols + spot.x
        val pc = settings.desktopColumns
        return Spot.Desk(spot.page, idx % pc, (idx / pc).coerceAtMost(settings.desktopRows - 1))
    }

    private var loadJob: Job? = null
    private val callback = repo.registerCallback { pkgs, removed, user -> onPackagesChanged(pkgs, removed, user) }

    init {
        applyMainOrientation()
        reflow()
        syncDrawerButton()
        widgets.cleanup(placed.filter { it.isWidget }.map { it.widgetId }.toSet())
        reload()
    }

    override fun onCleared() {
        repo.unregisterCallback(callback)
    }

    // ---------------------------------------------------------------- Apps

    // ---------------------------------------------------------------- Benachrichtigungs-Plaketten

    /** Ist der Zugriff auf Benachrichtigungen erlaubt? (wird in onResume aktualisiert) */
    var badgeAccess by mutableStateOf(
        BuildConfig.BADGES && io.github.nea1971.gridpilot.notify.BadgeState.hasAccess(application)
    )

    /** Prüft die Freigabe; neu verbunden wird der Dienst nur, wenn sie gerade erteilt wurde. */
    fun refreshBadgeAccess() {
        if (!BuildConfig.BADGES) return
        val ctx = getApplication<Application>()
        val now = io.github.nea1971.gridpilot.notify.BadgeState.hasAccess(ctx)
        if (now != badgeAccess) io.github.nea1971.gridpilot.notify.BadgeState.rebind(ctx)
        badgeAccess = now
    }

    // ---------------------------------------------------------------- Update-Prüfung

    /** Automatische Update-Prüfung (höchstens einmal am Tag), z. B. wenn der Startbildschirm erscheint. */
    fun autoCheckUpdate() {
        viewModelScope.launch { io.github.nea1971.gridpilot.update.UpdateChecker.autoCheck(getApplication()) }
    }

    /** Update-Prüfung auf Knopfdruck; [onResult] bekommt eine Meldung (null = Dialog erscheint). */
    fun checkUpdateNow(onResult: (String?) -> Unit) {
        viewModelScope.launch { onResult(io.github.nea1971.gridpilot.update.UpdateChecker.checkNow(getApplication())) }
    }

    /** Zahl für die Plakette eines Desktop-/Dock-Eintrags (Ordner: Summe seiner Apps); 0 = keine. */
    fun badgeFor(p: Placed): Int {
        if (!BuildConfig.BADGES || settings.badgeMode == 0 || !badgeAccess) return 0
        return when {
            p.isFolder -> p.folderApps.sumOf { io.github.nea1971.gridpilot.notify.BadgeState.countFor(it) }
            p.isPlainApp -> io.github.nea1971.gridpilot.notify.BadgeState.countFor(p.appKey)
            else -> 0
        }
    }

    /** Zahl für die Plakette einer App (z. B. im geöffneten Ordner); 0 = keine. */
    fun badgeForApp(appKey: String): Int =
        if (!BuildConfig.BADGES || settings.badgeMode == 0 || !badgeAccess) 0
        else io.github.nea1971.gridpilot.notify.BadgeState.countFor(appKey)

    /** Alle Apps samt Symbolen neu laden. */
    fun reload() = load(null)

    /** Pakete, deren Änderung noch verarbeitet werden muss (null = alles neu laden). */
    private var pendingPackages: MutableSet<String>? = mutableSetOf()
    private var pendingJob: Job? = null

    /**
     * Lädt die App-Liste. Bei [changedPackages] != null werden nur deren Symbole neu gezeichnet,
     * alle anderen aus der bisherigen Liste übernommen.
     */
    private fun load(changedPackages: Set<String>?) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val list = if (changedPackages == null || apps.isEmpty()) repo.loadApps()
            else repo.loadApps(apps, changedPackages)
            apps = list
            appsByKey = list.associateBy { it.key }
            loading = false
            if (!layoutStore.initialized) {
                setupDefaultDock()
                layoutStore.initialized = true
            }
            if (!tabsInitialized && tabMode == TabMode.CATEGORY) {
                suggestTabs()
                tabsInitialized = true
            }
            resolvePlaceholders()
            cleanupOrphans()
        }
    }

    private fun onPackagesChanged(packages: Set<String>?, removedPackage: String?, user: UserHandle?) {
        if (removedPackage != null && user != null) {
            // Widgets der deinstallierten App entfernen; App-Einträge räumt cleanupOrphans() auf
            val serial = repo.serialOf(user)
            val (gone, rest) = placed.partition {
                it.isWidget && it.packageName == removedPackage && it.userSerial == serial
            }
            if (gone.isNotEmpty()) {
                gone.forEach { widgets.deleteId(it.widgetId) }
                savePlaced(rest)
            }
        }
        // Mehrere Meldungen kurz hintereinander (z. B. bei App-Updates) zusammenfassen
        val pend = pendingPackages
        if (packages == null || pend == null) pendingPackages = null else pend += packages
        pendingJob?.cancel()
        pendingJob = viewModelScope.launch {
            delay(800)
            val changed = pendingPackages?.toSet()
            pendingPackages = mutableSetOf()
            load(changed)
            if (widgetEntries != null) loadWidgetEntries()
        }
    }

    private fun setupDefaultDock() {
        val packages = repo.defaultDockPackages()
        var slot = 0
        val list = placed.toMutableList()
        for (pkg in packages) {
            if (slot >= settings.dockSlots) break
            val app = apps.firstOrNull { it.packageName == pkg && it.isMainUser } ?: continue
            while (slot < settings.dockSlots && list.dockOccupant(slot) != null) slot++
            if (slot >= settings.dockSlots) break
            list += Placed(nextId(list), app.key, true, 0, slot, 0)
            slot++
        }
        savePlaced(list)
    }

    /** Ist das GridPilot selbst? */
    fun isSelf(app: AppEntry): Boolean = app.packageName == BuildConfig.APPLICATION_ID

    /** Startet eine App; GridPilot selbst öffnet stattdessen seine Einstellungen. */
    fun launch(app: AppEntry): String? {
        if (!isSelf(app)) return repo.launch(app)
        closeFolder()
        openDrawerFolderId = null
        drawerOpen = false
        settingsOpen = true
        return null
    }

    fun openAppInfo(app: AppEntry) = repo.openAppInfo(app)
    fun uninstall(app: AppEntry) = repo.uninstall(app)

    // ---------------------------------------------------------------- Navigation

    fun openDrawer() {
        resizingId = null
        drawerOpen = true
    }

    fun openWidgetPicker() {
        resizingId = null
        widgetPickerOpen = true
        loadWidgetEntries()
    }

    private fun loadWidgetEntries() {
        viewModelScope.launch { widgetEntries = widgets.loadProviders() }
    }

    /** Home-Taste: erst offene Ebenen schließen, sonst zur Startseite. */
    fun onHomePressed() {
        when {
            drag.active -> cancelDrag()
            resizingId != null -> resizingId = null
            openFolderId != null -> closeFolder()
            openDrawerFolderId != null -> openDrawerFolderId = null
            folderAppsPicker != null -> folderAppsPicker = null
            hiddenAppsOpen -> hiddenAppsOpen = false
            tabsSettingsOpen -> tabsSettingsOpen = false
            widgetPickerOpen -> widgetPickerOpen = false
            settingsOpen -> settingsOpen = false
            drawerOpen -> drawerOpen = false
            else -> homeEvent++
        }
    }

    // ---------------------------------------------------------------- Belegung

    private fun nextId(list: List<Placed> = placed): Long = (list.maxOfOrNull { it.id } ?: 0L) + 1L

    private fun savePlaced(list: List<Placed>) {
        placed = list
        layoutStore.save(list)
    }

    private fun isFree(list: List<Placed>, spot: Spot): Boolean = when (spot) {
        is Spot.Dock -> list.dockOccupant(spot.slot) == null
        is Spot.Desk -> list.isAreaFree(spot.page, spot.x, spot.y, 1, 1)
    }

    /** Erste freie Fläche w × h, beginnend bei [startPage]. */
    private fun findFreeDesk(list: List<Placed>, s: GridSettings, startPage: Int, w: Int = 1, h: Int = 1): Spot.Desk? {
        if (w > s.desktopColumns || h > s.desktopRows) return null
        for (i in 0 until s.desktopPages) {
            val page = (startPage + i).mod(s.desktopPages)
            for (y in 0..s.desktopRows - h) for (x in 0..s.desktopColumns - w) {
                if (list.isAreaFree(page, x, y, w, h)) return Spot.Desk(page, x, y)
            }
        }
        return null
    }

    /** Legt eine App auf den ersten freien Platz, beginnend bei der aktuellen Seite. */
    fun addToDesktop(app: AppEntry): String {
        var s = settings
        var spot = findFreeDesk(placed, s, currentPage)
        if (spot == null) {
            if (s.desktopPages >= MAX_PAGES) return str(R.string.msg_no_space_desktop)
            s = s.copy(desktopPages = s.desktopPages + 1)
            settings = s
            settingsStore.save(s)
            spot = Spot.Desk(s.desktopPages - 1, 0, 0)
        }
        savePlaced(placed + Placed(nextId(), app.key, false, spot.page, spot.x, spot.y))
        return str(R.string.msg_placed_on_page, app.label, spot.page + 1)
    }

    fun addToDock(app: AppEntry): String {
        val slot = (0 until settings.dockSlots).firstOrNull { placed.dockOccupant(it) == null }
            ?: return str(R.string.msg_dock_full)
        savePlaced(placed + Placed(nextId(), app.key, true, 0, slot, 0))
        return str(R.string.msg_added_to_dock, app.label)
    }

    /** Entfernt ein Symbol oder Widget. Beim Drawer-Button wird die Option ausgeschaltet. */
    fun removePlaced(p: Placed) {
        when {
            p.isDrawerButton -> updateSettings(settings.copy(showDrawerButton = false))
            else -> {
                if (p.isWidget) widgets.deleteId(p.widgetId)
                if (resizingId == p.id) resizingId = null
                savePlaced(placed.filterNot { it.id == p.id })
            }
        }
    }

    /**
     * Setzt ein vorhandenes Element mit linker oberer Ecke auf [target].
     * Zwei einzelne Symbole tauschen die Plätze; Widgets brauchen eine freie Fläche.
     */
    fun moveExisting(p: Placed, target: Spot): String? {
        val current = placed.firstOrNull { it.id == p.id } ?: return null
        val srcSpot = current.spot()
        if (srcSpot == target) return null
        if (current.isWidget) {
            val t0 = target as? Spot.Desk ?: return str(R.string.msg_widgets_not_in_dock)
            val t = Spot.Desk(
                t0.page,
                t0.x.coerceAtMost(settings.desktopColumns - current.spanX).coerceAtLeast(0),
                t0.y.coerceAtMost(settings.desktopRows - current.spanY).coerceAtLeast(0),
            )
            if (!placed.isAreaFree(t.page, t.x, t.y, current.spanX, current.spanY, current.id)) {
                return str(R.string.msg_not_enough_space)
            }
            savePlaced(placed.map { if (it.id == current.id) it.moveTo(t) else it })
            return null
        }
        val occupant = when (target) {
            is Spot.Dock -> placed.dockOccupant(target.slot, current.id)
            is Spot.Desk -> placed.occupantAt(target.page, target.x, target.y, current.id)
        }
        if (occupant != null && occupant.isWidget) return str(R.string.msg_widget_there)
        savePlaced(placed.map {
            when (it.id) {
                current.id -> it.moveTo(target)
                occupant?.id -> it.moveTo(srcSpot)
                else -> it
            }
        })
        return null
    }

    /** Legt eine App aus dem Drawer auf einen freien Platz. Gibt bei belegtem Platz eine Meldung zurück. */
    fun placeNew(app: AppEntry, target: Spot): String? {
        if (!isFree(placed, target)) return str(R.string.msg_spot_taken)
        savePlaced(placed + Placed(nextId(), app.key, false, 0, 0, 0).moveTo(target))
        return null
    }

    // ---------------------------------------------------------------- Drag & Drop

    fun dragBy(delta: Offset) {
        drag.moveBy(delta)
        if (drag.inDrawer) drag.retargetDrawer() else drag.retarget(settings, currentPage, viewPlaced, deskCols, deskRows)
    }

    /** Neues Ziel nach Seitenwechsel während des Ziehens. */
    fun retargetDrag(page: Int) {
        drag.retarget(settings, page, viewPlaced, deskCols, deskRows)
    }

    /** Beim Ziehen aus dem Drawer: Rand lange genug gehalten → weiter auf dem Desktop. */
    fun leaveDrawer() {
        if (!drag.inDrawer) return
        drag.inDrawer = false
        drag.edgeArmed = false
        drag.retarget(settings, currentPage, viewPlaced, deskCols, deskRows)
    }

    /** Beendet das Ziehen und führt die Aktion aus. Gibt ggf. eine Meldung zurück. */
    fun finishDrag(): String? {
        val src = drag.source ?: return null
        val wasInDrawer = drag.inDrawer
        // Ziele der Queransicht in die Hochkant-Anordnung umrechnen
        val target = drag.target.let { if (it is DropTarget.At) it.copy(spot = toPortraitSpot(it.spot)) else it }
        drag.reset()
        return when (src) {
            is DragSource.Existing -> when (target) {
                is DropTarget.At -> dropExisting(src.placed, target)
                DropTarget.Remove -> {
                    removePlaced(src.placed)
                    null
                }
                DropTarget.None, is DropTarget.Drawer -> null
            }
            is DragSource.FromDrawer -> finishDrawerDrag(src.app, null, target, wasInDrawer)
            is DragSource.FromDrawerFolder -> finishDrawerDrag(src.app, src.folderId, target, wasInDrawer)
            is DragSource.FromFolder -> {
                closeFolder()
                when (target) {
                    is DropTarget.At -> {
                        if (target.blocked) {
                            str(R.string.msg_spot_taken)
                        } else {
                            removeFromFolder(src.folderId, src.app.key)
                            dropNewApp(src.app.key, target)
                        }
                    }
                    DropTarget.Remove -> {
                        removeFromFolder(src.folderId, src.app.key)
                        null
                    }
                    DropTarget.None, is DropTarget.Drawer -> null
                }
            }
            is DragSource.NewWidget -> {
                widgetPickerOpen = false
                val at = target as? DropTarget.At
                val spot = at?.spot as? Spot.Desk
                if (at == null || spot == null) {
                    null
                } else if (at.blocked) {
                    str(R.string.msg_not_enough_space)
                } else {
                    startAddWidget(src.entry.info, spot, at.spanX, at.spanY)
                }
            }
        }
    }

    /** Ende eines Ziehens aus dem Drawer (bzw. einem Drawer-Ordner). */
    private fun finishDrawerDrag(app: AppEntry, fromFolder: Long?, target: DropTarget, wasInDrawer: Boolean): String? {
        if (fromFolder != null) openDrawerFolderId = null
        return when (target) {
            is DropTarget.Drawer -> {
                when (target.action) {
                    DrawerDrop.CREATE_FOLDER -> {
                        val otherKey = target.key?.removePrefix("a:")
                        val other = otherKey?.let { appsByKey[it] }
                        if (other != null) {
                            val id = createDrawerFolder(null, listOf(other.key, app.key), currentTabOf(other))
                            openDrawerFolderId = id
                            renameDrawerFolderId = id
                        }
                    }
                    DrawerDrop.ADD_TO_FOLDER -> {
                        target.key?.removePrefix("f:")?.toLongOrNull()?.let { addToDrawerFolder(it, app.key) }
                    }
                    DrawerDrop.TAKE_OUT -> if (fromFolder != null) removeFromDrawerFolder(fromFolder, app.key)
                }
                null
            }
            is DropTarget.At -> {
                drawerOpen = false
                dropNewApp(app.key, target)
            }
            else -> {
                if (!wasInDrawer) drawerOpen = false
                null
            }
        }
    }

    /** Vorhandenes Element ablegen: verschieben/tauschen, Ordner bilden oder in Ordner legen. */
    private fun dropExisting(p: Placed, target: DropTarget.At): String? = when (target.action) {
        DropAction.PLACE, DropAction.SWAP -> moveExisting(p, target.spot)
        DropAction.FOLDER_CREATE -> {
            val occ = placed.firstOrNull { it.id == target.occupantId }
            if (occ == null) null else {
                savePlaced(
                    placed.filterNot { it.id == p.id }.map {
                        if (it.id == occ.id) makeFolder(occ, listOf(occ.appKey, p.appKey)) else it
                    }
                )
                null
            }
        }
        DropAction.FOLDER_ADD -> {
            savePlaced(
                placed.filterNot { it.id == p.id }.map {
                    if (it.id == target.occupantId && it.isFolder) it.copy(folderApps = it.folderApps + p.appKey) else it
                }
            )
            null
        }
        DropAction.BLOCKED -> str(R.string.msg_spot_taken)
    }

    /** Neue App (aus Drawer oder Ordner) ablegen: freier Platz, neuer Ordner oder in Ordner. */
    private fun dropNewApp(appKey: String, target: DropTarget.At): String? = when (target.action) {
        DropAction.PLACE -> {
            if (!isFree(placed, target.spot)) {
                str(R.string.msg_spot_taken)
            } else {
                savePlaced(placed + Placed(nextId(), appKey, false, 0, 0, 0).moveTo(target.spot))
                null
            }
        }
        DropAction.FOLDER_CREATE -> {
            savePlaced(placed.map {
                if (it.id == target.occupantId && it.isPlainApp) makeFolder(it, listOf(it.appKey, appKey)) else it
            })
            null
        }
        DropAction.FOLDER_ADD -> {
            savePlaced(placed.map {
                if (it.id == target.occupantId && it.isFolder) it.copy(folderApps = it.folderApps + appKey) else it
            })
            null
        }
        else -> str(R.string.msg_spot_taken)
    }

    fun cancelDrag() {
        if (drag.moved) {
            when (drag.source) {
                is DragSource.FromDrawer -> if (!drag.inDrawer) drawerOpen = false
                is DragSource.FromDrawerFolder -> {
                    openDrawerFolderId = null
                    if (!drag.inDrawer) drawerOpen = false
                }
                is DragSource.NewWidget -> widgetPickerOpen = false
                is DragSource.FromFolder -> closeFolder()
                else -> Unit
            }
        }
        drag.reset()
    }

    // ---------------------------------------------------------------- Ordner

    /** Macht aus dem Element [at] (gleiche ID und Lage) einen Ordner mit [apps]. */
    private fun makeFolder(at: Placed, apps: List<String>): Placed =
        at.copy(appKey = FOLDER_KEY, folderApps = apps, folderTitle = "", widgetId = 0, spanX = 1, spanY = 1)

    /** Leerer Ordner an der Zelle (falls frei) bzw. auf dem nächsten freien Platz. */
    fun createEmptyFolder(page: Int, vx: Int, vy: Int): String? {
        val ps = toPortraitSpot(Spot.Desk(page, vx, vy)) as Spot.Desk
        val x = ps.x
        val y = ps.y
        val spot = if (placed.isAreaFree(page, x, y, 1, 1)) Spot.Desk(page, x, y)
        else findFreeDesk(placed, settings, page) ?: return str(R.string.msg_no_space_desktop)
        val folder = Placed(nextId(), FOLDER_KEY, false, spot.page, spot.x, spot.y)
        savePlaced(placed + folder)
        openFolderId = folder.id
        folderRenaming = true
        return null
    }

    fun openFolder(id: Long) {
        resizingId = null
        folderRenaming = false
        openFolderId = id
    }

    fun closeFolder() {
        openFolderId = null
        folderRenaming = false
    }

    fun renameFolder(id: Long, title: String) {
        savePlaced(placed.map { if (it.id == id) it.copy(folderTitle = title.trim()) else it })
    }

    /** Nimmt eine App aus dem Ordner; bleibt nur noch eine App übrig, wird der Ordner zu dieser App. */
    fun removeFromFolder(folderId: Long, appKey: String) {
        val f = placed.firstOrNull { it.id == folderId && it.isFolder } ?: return
        val idx = f.folderApps.indexOf(appKey)
        if (idx < 0) return
        val rest = f.folderApps.toMutableList().also { it.removeAt(idx) }
        if (rest.isEmpty()) {
            if (openFolderId == folderId) closeFolder()
            savePlaced(placed.filterNot { it.id == folderId })
            return
        }
        val replacement = if (rest.size == 1) {
            if (openFolderId == folderId) closeFolder()
            f.copy(appKey = rest[0], folderApps = emptyList(), folderTitle = "")
        } else {
            f.copy(folderApps = rest)
        }
        savePlaced(placed.map { if (it.id == folderId) replacement else it })
    }

    /** Ordner auflösen: Apps auf den Ordnerplatz und die nächsten freien Plätze legen. */
    fun ungroupFolder(folderId: Long): String? {
        val f = placed.firstOrNull { it.id == folderId && it.isFolder } ?: return null
        closeFolder()
        if (f.folderApps.isEmpty()) {
            savePlaced(placed.filterNot { it.id == folderId })
            return null
        }
        val list = placed.map { if (it.id == folderId) f.copy(appKey = f.folderApps[0], folderApps = emptyList(), folderTitle = "") else it }
            .toMutableList()
        var msg: String? = null
        for (key in f.folderApps.drop(1)) {
            val spot = findFreeDesk(list, settings, if (f.inDock) currentPage else f.page)
            if (spot == null) {
                msg = str(R.string.msg_no_space_desktop)
                break
            }
            list += Placed(nextId(list), key, false, spot.page, spot.x, spot.y)
        }
        savePlaced(list)
        return msg
    }

    /** Anzeigename eines Ordners. */
    fun folderName(p: Placed): String = p.folderTitle.ifBlank { str(R.string.folder_default_name) }

    // ---------------------------------------------------------------- Drawer-Reiter

    private fun saveTabs(t: TabsState) {
        tabs = t
        tabStore.save(tabMode, t)
    }

    /** Wechselt den Reiter-Modus; der Stand des anderen Modus bleibt gespeichert. */
    fun changeTabMode(mode: TabMode) {
        if (mode == tabMode) return
        tabStore.save(tabMode, tabs)
        tabMode = mode
        tabStore.mode = mode
        val loaded = tabStore.load(mode)
        when {
            loaded != null -> tabs = loaded
            mode == TabMode.CATEGORY -> suggestTabs()
            else -> saveTabs(TabsState()) // benutzerdefiniert beginnt leer: nur "Sonstige"
        }
    }

    /** Legt einen Reiter mit [name] an und verschiebt die App dorthin. */
    fun createTabWithApp(name: String, appKey: String) {
        val id = addTab(name)
        assignApp(appKey, id)
    }

    /** Tauscht die Positionen zweier Reiter. */
    fun swapTabs(a: Long, b: Long) {
        val list = tabs.tabs.toMutableList()
        val i = list.indexOfFirst { it.id == a }
        val j = list.indexOfFirst { it.id == b }
        if (i < 0 || j < 0) return
        list[i] = list[j].also { list[j] = list[i] }
        saveTabs(tabs.copy(tabs = list))
    }

    /** Anzeigename eines Reiters. */
    fun tabName(tab: DrawerTab): String = when {
        !tab.name.isNullOrBlank() -> tab.name
        tab.id == OTHER_TAB_ID -> str(R.string.tabs_other)
        tab.category >= 0 -> ApplicationInfo.getCategoryTitle(getApplication<Application>(), tab.category)?.toString()
            ?: str(R.string.tabs_other)
        else -> str(R.string.tabs_new_name)
    }

    /** Apps je Reiter (in Reiter-Reihenfolge, leere Reiter inklusive). */
    fun appsByTab(): List<Pair<DrawerTab, List<AppEntry>>> {
        val t = tabs
        val grouped = visibleApps.groupBy { t.tabOf(it) }
        return t.tabs.map { it to (grouped[it.id] ?: emptyList()) }
    }

    /** Ersetzt alle Reiter durch Reiter nach App-Kategorie (+ "Sonstige" am Ende). */
    fun suggestTabs() {
        val cats = apps.map { it.category }.filter { it >= 0 }.distinct().sorted()
        val newTabs = cats.mapIndexed { i, c -> DrawerTab(id = i + 1L, name = null, category = c) } +
            DrawerTab(OTHER_TAB_ID, null)
        saveTabs(TabsState(newTabs, emptyMap()))
    }

    fun addTab(name: String? = null): Long {
        val id = (tabs.tabs.maxOfOrNull { it.id } ?: 0L) + 1L
        val list = tabs.tabs.toMutableList()
        val otherIdx = list.indexOfFirst { it.id == OTHER_TAB_ID }
        val n = name?.trim()?.ifBlank { null } ?: str(R.string.tabs_new_name)
        list.add(if (otherIdx >= 0) otherIdx else list.size, DrawerTab(id, n))
        saveTabs(tabs.copy(tabs = list))
        return id
    }

    fun renameTab(id: Long, name: String) {
        saveTabs(tabs.copy(tabs = tabs.tabs.map { if (it.id == id) it.copy(name = name.trim().ifBlank { null }) else it }))
    }

    /** Löscht einen Reiter; seine Apps kommen nach "Sonstige". */
    fun deleteTab(id: Long) {
        if (id == OTHER_TAB_ID) return
        val tab = tabs.tabs.firstOrNull { it.id == id } ?: return
        // Apps, die nur über die Kategorie hier standen, ausdrücklich nach "Sonstige"
        val assign = tabs.assign.filterValues { it != id }.toMutableMap()
        apps.filter { tabs.tabOf(it) == tab.id }.forEach { assign[it.key] = OTHER_TAB_ID }
        saveTabs(TabsState(tabs.tabs.filterNot { it.id == id }, assign))
    }

    fun moveTab(id: Long, delta: Int) {
        val list = tabs.tabs.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return
        list[i] = list[j].also { list[j] = list[i] }
        saveTabs(tabs.copy(tabs = list))
    }

    /** Legt eine App in einen Reiter (bzw. zurück nach "Sonstige"). */
    fun assignApp(appKey: String, tabId: Long) {
        saveTabs(tabs.copy(assign = tabs.assign + (appKey to tabId)))
    }

    // ---------------------------------------------------------------- Drawer-Ordner

    /** Reiter, in dem eine App gerade angezeigt wird (bei Apps in Ordnern: Reiter des Ordners). */
    fun currentTabOf(app: AppEntry): Long {
        val f = tabs.folderOf(app.key)
        return if (f != null) tabs.tabOfFolder(f) else tabs.tabOf(app)
    }

    /** Einträge je Reiter: Apps (außer in Ordnern) und Ordner, alphabetisch gemischt. */
    fun drawerPages(): List<Pair<DrawerTab, List<DrawerItem>>> {
        val t = tabs
        val vis = visibleApps
        val inFolder = t.folders.flatMap { it.apps }.toSet()
        val collator = java.text.Collator.getInstance(java.util.Locale.getDefault())
        return t.tabs.map { tab ->
            val appItems = vis.filter { it.key !in inFolder && t.tabOf(it) == tab.id }.map { DrawerAppItem(it) }
            val folderItems = t.folders.filter { t.tabOfFolder(it) == tab.id }.mapNotNull { f ->
                val fa = f.apps.mapNotNull { entryFor(it) }.filter { it.key !in hidden }
                if (fa.isEmpty()) null else DrawerFolderItem(f, drawerFolderName(f), fa)
            }
            val byName = Comparator<DrawerItem> { a, b -> collator.compare(a.sortName, b.sortName) }
            val items = if (settings.drawerFoldersFirst) {
                folderItems.sortedWith(byName) + appItems.sortedWith(byName)
            } else {
                (appItems + folderItems).sortedWith(byName)
            }
            tab to items
        }
    }

    fun drawerFolderName(f: DrawerFolder): String = f.name.ifBlank { str(R.string.folder_default_name) }

    /** Nimmt eine App aus allen Drawer-Ordnern; Ordner mit nur noch einer App lösen sich auf. */
    private fun foldersWithout(folders: List<DrawerFolder>, appKey: String): List<DrawerFolder> =
        folders.mapNotNull { f ->
            if (appKey !in f.apps) f else {
                val rest = f.apps - appKey
                if (rest.size <= 1) null else f.copy(apps = rest)
            }
        }

    /** Legt einen Drawer-Ordner im Reiter [tabId] an; gibt seine ID zurück. */
    fun createDrawerFolder(name: String?, appKeys: List<String>, tabId: Long): Long {
        val t = tabs
        val id = (t.folders.maxOfOrNull { it.id } ?: 0L) + 1L
        var folders = t.folders
        appKeys.forEach { folders = foldersWithout(folders, it) }
        // Apps behalten den Reiter des Ordners, falls sie später wieder herausgenommen werden
        val assign = t.assign + appKeys.associateWith { tabId }
        saveTabs(t.copy(folders = folders + DrawerFolder(id, name?.trim() ?: "", tabId, appKeys), assign = assign))
        if (openDrawerFolderId != null && tabs.folders.none { it.id == openDrawerFolderId }) openDrawerFolderId = null
        return id
    }

    fun addToDrawerFolder(folderId: Long, appKey: String) {
        val t = tabs
        val target = t.folders.firstOrNull { it.id == folderId } ?: return
        if (appKey in target.apps) return
        val folders = foldersWithout(t.folders, appKey).map {
            if (it.id == folderId) it.copy(apps = it.apps + appKey) else it
        }
        saveTabs(t.copy(folders = folders, assign = t.assign + (appKey to t.tabOfFolder(target))))
    }

    fun removeFromDrawerFolder(folderId: Long, appKey: String) {
        val t = tabs
        if (t.folders.none { it.id == folderId && appKey in it.apps }) return
        saveTabs(t.copy(folders = foldersWithout(t.folders, appKey)))
        if (tabs.folders.none { it.id == folderId } && openDrawerFolderId == folderId) openDrawerFolderId = null
    }

    fun renameDrawerFolder(id: Long, name: String) {
        saveTabs(tabs.copy(folders = tabs.folders.map { if (it.id == id) it.copy(name = name.trim()) else it }))
    }

    /** Ordner auflösen: die Apps stehen wieder einzeln im Reiter. */
    fun ungroupDrawerFolder(id: Long) {
        if (openDrawerFolderId == id) openDrawerFolderId = null
        saveTabs(tabs.copy(folders = tabs.folders.filterNot { it.id == id }))
    }

    /** Neuer Drawer-Ordner mit einer App (aus dem Menü "In Ordner verschieben → Neuer Ordner…"). */
    fun createDrawerFolderWithApp(name: String, appKey: String) {
        val app = appsByKey[appKey] ?: return
        createDrawerFolder(name, listOf(appKey), currentTabOf(app))
    }

    /** Setzt den Inhalt eines Drawer-Ordners (App-Auswahl); bei höchstens einer App löst er sich auf. */
    fun setDrawerFolderApps(id: Long, keys: List<String>) {
        val t = tabs
        val f = t.folders.firstOrNull { it.id == id } ?: return
        if (keys.size <= 1) {
            ungroupDrawerFolder(id)
            return
        }
        // Neu ausgewählte Apps aus anderen Ordnern herausnehmen
        var folders = t.folders
        keys.filter { it !in f.apps }.forEach { folders = foldersWithout(folders, it) }
        val ordered = f.apps.filter { it in keys } + keys.filter { it !in f.apps }
        val tabId = t.tabOfFolder(f)
        folders = if (folders.any { it.id == id }) {
            folders.map { if (it.id == id) it.copy(apps = ordered) else it }
        } else {
            folders + f.copy(apps = ordered)
        }
        saveTabs(t.copy(folders = folders, assign = t.assign + keys.associateWith { tabId }))
    }

    /** Setzt den Inhalt eines Desktop-Ordners (App-Auswahl); bei einer App wird er zu dieser App. */
    fun setDesktopFolderApps(id: Long, keys: List<String>) {
        val f = placed.firstOrNull { it.id == id && it.isFolder } ?: return
        val ordered = f.folderApps.filter { it in keys } + keys.filter { it !in f.folderApps }
        val replacement = if (ordered.size == 1) {
            if (openFolderId == id) closeFolder()
            f.copy(appKey = ordered[0], folderApps = emptyList(), folderTitle = "")
        } else {
            f.copy(folderApps = ordered)
        }
        savePlaced(placed.map { if (it.id == id) replacement else it })
    }

    // ---------------------------------------------------------------- Ausgeblendete Apps

    /** Blendet eine App aus: weg aus Drawer, Suche, Desktop, Dock und allen Ordnern. */
    fun hideApp(app: AppEntry) {
        hidden = hidden + app.key
        hiddenStore.save(hidden)
        savePlaced(placed.filterNot { it.isPlainApp && it.appKey == app.key })
        placed.filter { it.isFolder && app.key in it.folderApps }.forEach { removeFromFolder(it.id, app.key) }
        tabs.folders.filter { app.key in it.apps }.forEach { removeFromDrawerFolder(it.id, app.key) }
    }

    fun unhideApp(appKey: String) {
        hidden = hidden - appKey
        hiddenStore.save(hidden)
    }

    // ---------------------------------------------------------------- Platzhalter (nicht installierte Apps)

    private val placeholderStore = PlaceholderStore(application)
    private var placeholderInfos: Map<String, PlaceholderInfo> = placeholderStore.load()

    /** Ausgegraute Einträge für nicht installierte Apps (Symbol und Name aus der Sicherung). */
    var placeholderEntries by mutableStateOf(buildPlaceholderEntries(placeholderInfos))
        private set

    private fun buildPlaceholderEntries(infos: Map<String, PlaceholderInfo>): Map<String, AppEntry> =
        infos.mapValues { (key, info) ->
            val cls = key.substringAfter('/').substringBefore('#')
            AppEntry(
                key = key,
                label = info.label,
                packageName = info.pkg,
                component = android.content.ComponentName(info.pkg, cls),
                user = android.os.Process.myUserHandle(),
                userSerial = 0L,
                isMainUser = true,
                icon = BackupCodec.base64ToImage(info.icon) ?: androidx.compose.ui.graphics.ImageBitmap(96, 96),
                missing = true,
            )
        }

    private fun savePlaceholders(map: Map<String, PlaceholderInfo>) {
        placeholderInfos = map
        placeholderStore.save(map)
        placeholderEntries = buildPlaceholderEntries(map)
    }

    /**
     * Installierte App oder (falls nicht installiert, aber bekannt) ihr Platzhalter.
     * Ist der Eintrag ganz unbekannt, kommt ein grauer Fragezeichen-Platzhalter,
     * damit kein Feld unsichtbar belegt bleibt.
     */
    fun entryFor(key: String): AppEntry? =
        appsByKey[key] ?: placeholderEntries[key] ?: unknownEntry(key)

    private val unknownEntries = mutableMapOf<String, AppEntry>()

    private fun isAppKey(key: String): Boolean =
        key.isNotBlank() && !key.startsWith("gridpilot:") && !key.startsWith(WIDGET_KEY_PREFIX) && '/' in key

    private fun unknownEntry(key: String): AppEntry? {
        if (loading || !isAppKey(key)) return null
        return unknownEntries.getOrPut(key) {
            val pkg = key.substringBefore('/')
            val cls = key.substringAfter('/').substringBefore('#')
            AppEntry(
                key = key,
                label = pkg.substringAfterLast('.').ifBlank { "?" },
                packageName = pkg,
                component = android.content.ComponentName(pkg, cls),
                user = android.os.Process.myUserHandle(),
                userSerial = key.substringAfterLast('#').toLongOrNull() ?: 0L,
                isMainUser = true,
                icon = questionMarkIcon,
                missing = true,
            )
        }
    }

    private val questionMarkIcon: androidx.compose.ui.graphics.ImageBitmap by lazy {
        val size = 96
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.color = 0xFF9E9E9E.toInt()
        c.drawCircle(size / 2f, size / 2f, size / 2f - 2f, paint)
        paint.color = 0xFFFFFFFF.toInt()
        paint.textSize = size * 0.62f
        paint.textAlign = android.graphics.Paint.Align.CENTER
        paint.isFakeBoldText = true
        val y = size / 2f - (paint.descent() + paint.ascent()) / 2f
        c.drawText("?", size / 2f, y, paint)
        bmp.asImageBitmap()
    }

    /**
     * Räumt Verweise auf Apps auf, die es nicht mehr gibt (Desktop, Dock, Ordner, Reiter, Ausgeblendet):
     * Gibt es die App unter anderem Startpunkt noch, wird der Verweis umgestellt, sonst entfernt.
     * Apps aus pausierten Arbeitsprofilen und Platzhalter aus einer Sicherung bleiben unangetastet.
     */
    private fun cleanupOrphans() {
        if (apps.isEmpty()) return
        val active = repo.activeSerials()
        val refs = linkedSetOf<String>()
        placed.forEach { p ->
            if (p.isPlainApp) refs += p.appKey
            if (p.isFolder) refs += p.folderApps
        }
        fun addTabs(t: TabsState?) {
            if (t == null) return
            refs += t.assign.keys
            t.folders.forEach { refs += it.apps }
        }
        addTabs(tabs)
        addTabs(tabStore.load(if (tabMode == TabMode.CATEGORY) TabMode.CUSTOM else TabMode.CATEGORY))
        refs += hidden
        val orphans = refs.filter { k ->
            isAppKey(k) && !appsByKey.containsKey(k) && !placeholderInfos.containsKey(k) &&
                (k.substringAfterLast('#').toLongOrNull() ?: return@filter false) in active
        }
        if (orphans.isEmpty()) return
        for (k in orphans) {
            val pkg = k.substringBefore('/')
            val serial = k.substringAfterLast('#').toLongOrNull()
            val match = apps.firstOrNull { it.packageName == pkg && it.userSerial == serial }
            if (match != null) replaceAppKey(k, match.key) else removeAppKeyEverywhere(k)
        }
        unknownEntries.keys.removeAll { appsByKey.containsKey(it) }
    }

    /** Entfernt einen App-Schlüssel überall; Ordner mit nur noch einer App werden zu dieser App. */
    private fun removeAppKeyEverywhere(key: String) {
        val list = mutableListOf<Placed>()
        for (p in placed) {
            when {
                p.isPlainApp && p.appKey == key -> Unit
                p.isFolder && key in p.folderApps -> {
                    val rest = p.folderApps - key
                    when (rest.size) {
                        0 -> Unit
                        1 -> list += p.copy(appKey = rest[0], folderApps = emptyList(), folderTitle = "")
                        else -> list += p.copy(folderApps = rest)
                    }
                    if (rest.size <= 1 && openFolderId == p.id) closeFolder()
                }
                else -> list += p
            }
        }
        savePlaced(list)
        fun strip(t: TabsState) = t.copy(assign = t.assign - key, folders = foldersWithout(t.folders, key))
        saveTabs(strip(tabs))
        if (tabs.folders.none { it.id == openDrawerFolderId }) openDrawerFolderId = null
        val otherMode = if (tabMode == TabMode.CATEGORY) TabMode.CUSTOM else TabMode.CATEGORY
        tabStore.load(otherMode)?.let { tabStore.save(otherMode, strip(it)) }
        if (key in hidden) {
            hidden = hidden - key
            hiddenStore.save(hidden)
        }
    }

    /**
     * Platzhalter auflösen, sobald die App installiert ist: gleicher Schlüssel → nichts zu tun;
     * gleiche App mit anderem Schlüssel (andere Activity/Profilnummer) → alle Verweise umstellen.
     */
    private fun resolvePlaceholders() {
        if (placeholderInfos.isEmpty() || apps.isEmpty()) return
        val left = placeholderInfos.toMutableMap()
        for ((key, info) in placeholderInfos) {
            if (appsByKey.containsKey(key)) {
                left.remove(key)
                continue
            }
            val match = apps.firstOrNull { it.packageName == info.pkg && it.isMainUser } ?: continue
            replaceAppKey(key, match.key)
            left.remove(key)
        }
        if (left.size != placeholderInfos.size) savePlaceholders(left)
    }

    /** Ersetzt einen App-Schlüssel überall (Desktop, Dock, Ordner, Reiter, Ausgeblendet). */
    private fun replaceAppKey(old: String, new: String) {
        savePlaced(placed.map { p ->
            when {
                p.appKey == old -> p.copy(appKey = new)
                p.isFolder && old in p.folderApps -> p.copy(folderApps = p.folderApps.map { if (it == old) new else it }.distinct())
                else -> p
            }
        })
        fun remap(t: TabsState) = t.copy(
            assign = t.assign.mapKeys { (k, _) -> if (k == old) new else k },
            folders = t.folders.map { f -> f.copy(apps = f.apps.map { if (it == old) new else it }.distinct()) },
        )
        saveTabs(remap(tabs))
        val otherMode = if (tabMode == TabMode.CATEGORY) TabMode.CUSTOM else TabMode.CATEGORY
        tabStore.load(otherMode)?.let { tabStore.save(otherMode, remap(it)) }
        if (old in hidden) {
            hidden = hidden - old + new
            hiddenStore.save(hidden)
        }
    }

    // ---------------------------------------------------------------- Sichern und Wiederherstellen

    /** Schreibt die Sicherung in die gewählte Datei. Gibt eine Meldung zurück. */
    fun exportBackupTo(uri: android.net.Uri): String {
        val ctx = getApplication<Application>()
        return try {
            val o = JSONObject()
                .put("format", BackupCodec.FORMAT)
                .put("version", 1)
                .put("app", BuildConfig.VERSION_NAME)
                .put("created", java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT).format(java.util.Date()))
                .put("language", currentAppLanguage(ctx))
                .put("mainLandscape", mainIsLandscape)
                .put("prefs", BackupCodec.dumpPrefs(ctx))

            // Widgets: Anbieter steht im Schlüssel; Schalter-Widgets zusätzlich mit ihrer Einrichtung
            val wa = JSONArray()
            placed.filter { it.isWidget }.forEach { p ->
                val w = JSONObject().put("placedId", p.id)
                if (p.widgetId > 0 && p.appKey.contains(ctx.packageName + "/")) {
                    val (a, b) = ToggleLogic.imePair(ctx, p.widgetId)
                    w.put("toggles", ToggleLogic.togglesFor(ctx, p.widgetId).joinToString(",") { it.name })
                    w.put("imeA", a ?: JSONObject.NULL).put("imeB", b ?: JSONObject.NULL)
                }
                wa.put(w)
            }
            o.put("widgets", wa)

            // Name, Paket und Symbol aller Apps, auf die Desktop, Dock oder Ordner verweisen (für Platzhalter)
            val keys = mutableSetOf<String>()
            placed.forEach { p -> if (p.isPlainApp) keys += p.appKey; if (p.isFolder) keys += p.folderApps }
            tabs.folders.forEach { keys += it.apps }
            val otherMode = if (tabMode == TabMode.CATEGORY) TabMode.CUSTOM else TabMode.CATEGORY
            tabStore.load(otherMode)?.folders?.forEach { keys += it.apps }
            val ao = JSONObject()
            keys.forEach { k ->
                val e = entryFor(k)
                if (e != null) {
                    val icon = placeholderInfos[k]?.icon ?: BackupCodec.iconToBase64(e.icon)
                    ao.put(k, infoToJson(PlaceholderInfo(e.label, e.packageName, icon)))
                }
            }
            o.put("apps", ao)

            ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(o.toString(1).toByteArray()) }
                ?: return str(R.string.msg_backup_failed, "?")
            str(R.string.msg_backup_ok)
        } catch (e: Exception) {
            str(R.string.msg_backup_failed, e.localizedMessage ?: e.toString())
        }
    }

    private val restoreQueue = ArrayDeque<Long>()
    private val restoreToggleConfigs = mutableMapOf<Long, JSONObject>()
    private var restoreLanguage: String? = null
    private var restoring = false

    /** Liest eine Sicherung ein und ersetzt alles. Widgets werden danach nacheinander neu angelegt. */
    fun importBackupFrom(uri: android.net.Uri): String {
        val ctx = getApplication<Application>()
        return try {
            val text = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: return str(R.string.msg_restore_failed, "?")
            val o = JSONObject(text)
            if (o.optString("format") != BackupCodec.FORMAT) return str(R.string.msg_restore_invalid)

            // Offene Ebenen schließen, laufende Vorgänge beenden
            cancelDrag()
            drawerOpen = false
            settingsOpen = false
            tabsSettingsOpen = false
            hiddenAppsOpen = false
            widgetPickerOpen = false
            openFolderId = null
            openDrawerFolderId = null
            folderAppsPicker = null
            resizingId = null
            pendingWidget = null

            // Bisherige Widgets freigeben (bekommen beim Wiederherstellen neue IDs)
            widgets.cleanup(emptySet())

            BackupCodec.restorePrefs(ctx, o.getJSONObject("prefs"))

            // Platzhalter für Apps, die hier nicht installiert sind
            val ao = o.optJSONObject("apps") ?: JSONObject()
            val ph = placeholderInfos.toMutableMap()
            for (k in ao.keys()) {
                if (!appsByKey.containsKey(k)) {
                    val e = ao.getJSONObject(k)
                    ph[k] = PlaceholderInfo(e.optString("label"), e.optString("pkg"), if (e.isNull("icon")) null else e.optString("icon"))
                }
            }
            savePlaceholders(ph)

            // Zustand neu laden; Widgets erst einmal als Platzhalter
            settings = settingsStore.load()
            placed = layoutStore.load().map { if (it.isWidget) it.copy(widgetId = -1) else it }
            layoutStore.save(placed)
            tabMode = tabStore.mode
            tabs = tabStore.load(tabMode) ?: TabsState()
            tabsInitialized = tabStore.load(TabMode.CATEGORY) != null
            hidden = hiddenStore.load()
            // Sicherung von einem Gerät mit anderer Hauptausrichtung: drehen (Widgets sind hier noch Platzhalter)
            applyMainOrientation(storedLandscape = o.optBoolean("mainLandscape", false))
            resolvePlaceholders()
            reflow()
            syncDrawerButton()
            homeEvent++

            // Widgets nacheinander neu anlegen
            restoreToggleConfigs.clear()
            val wa = o.optJSONArray("widgets") ?: JSONArray()
            for (i in 0 until wa.length()) {
                val w = wa.getJSONObject(i)
                if (w.has("toggles")) restoreToggleConfigs[w.getLong("placedId")] = w
            }
            restoreQueue.clear()
            restoreQueue.addAll(placed.filter { it.isWidget }.map { it.id })
            restoreLanguage = o.optString("language", "")
            restoring = true
            continueRestore()
            str(R.string.msg_restore_ok)
        } catch (e: Exception) {
            restoring = false
            str(R.string.msg_restore_failed, e.localizedMessage ?: e.toString())
        }
    }

    /** Nächstes Widget aus der Wiederherstellung anlegen; am Ende die App-Sprache setzen. */
    private fun continueRestore() {
        if (!restoring) return
        val ctx = getApplication<Application>()
        while (restoreQueue.isNotEmpty()) {
            val placedId = restoreQueue.removeFirst()
            val p = placed.firstOrNull { it.id == placedId && it.isWidget } ?: continue
            val component = android.content.ComponentName.unflattenFromString(
                p.appKey.removePrefix(WIDGET_KEY_PREFIX).substringBefore('#')
            ) ?: continue
            val info = widgets.findProvider(component) ?: continue // App fehlt: Platzhalter bleibt
            val id = try {
                widgets.allocateId()
            } catch (e: Exception) {
                continue
            }
            // Schalter-Widget: gesicherte Einrichtung vorbelegen
            restoreToggleConfigs[placedId]?.let { w ->
                val toggles = w.optString("toggles").split(',')
                    .mapNotNull { n -> ToggleType.entries.firstOrNull { it.name == n } }
                ToggleLogic.saveConfig(
                    ctx, id, toggles,
                    if (w.isNull("imeA")) null else w.optString("imeA"),
                    if (w.isNull("imeB")) null else w.optString("imeB"),
                )
            }
            pendingWidget = PendingWidget(id, info, Spot.Desk(p.page, p.x, p.y), p.spanX, p.spanY, replaceId = p.id)
            if (widgets.bindIfAllowed(id, info)) {
                afterBind() // legt an oder öffnet die Einrichtung; geht danach hier weiter
            } else {
                val ui = widgetUi
                if (ui == null) {
                    pendingWidget = null
                    widgets.deleteId(id)
                    continue
                }
                ui.startBind(
                    Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
                )
            }
            return
        }
        // Fertig
        restoring = false
        val lang = restoreLanguage
        restoreLanguage = null
        if (lang != null && lang != currentAppLanguage(ctx)) setAppLanguage(ctx, lang)
    }

    // ---------------------------------------------------------------- Widgets

    /** Standardgröße eines Widgets in Zellen (nach Angabe des Anbieters bzw. Mindestgröße). */
    fun defaultSpan(info: AppWidgetProviderInfo): Pair<Int, Int> {
        val s = settings
        var w = 0
        var h = 0
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            w = info.targetCellWidth
            h = info.targetCellHeight
        }
        val b = drag.deskBounds
        if (w <= 0 || h <= 0) {
            if (b.width > 0f && b.height > 0f) {
                val cw = b.width / deskCols
                val ch = b.height / deskRows
                w = ceil(info.minWidth / cw).toInt()
                h = ceil(info.minHeight / ch).toInt()
            } else {
                w = 2
                h = 2
            }
        }
        return w.coerceIn(1, s.desktopColumns) to h.coerceIn(1, s.desktopRows)
    }

    /** Beginnt das Anlegen eines Widgets: Erlaubnis holen, ggf. Einrichtungsdialog, dann ablegen. */
    private fun startAddWidget(info: AppWidgetProviderInfo, spot0: Spot.Desk, w0: Int, h0: Int): String? {
        val w = w0.coerceAtMost(settings.desktopColumns)
        val h = h0.coerceAtMost(settings.desktopRows)
        val spot = Spot.Desk(
            spot0.page,
            spot0.x.coerceAtMost(settings.desktopColumns - w),
            spot0.y.coerceAtMost(settings.desktopRows - h),
        )
        if (!placed.isAreaFree(spot.page, spot.x, spot.y, w, h)) return str(R.string.msg_not_enough_space)
        val id = try {
            widgets.allocateId()
        } catch (e: Exception) {
            return str(R.string.msg_widget_failed)
        }
        pendingWidget = PendingWidget(id, info, spot, w, h)
        if (widgets.bindIfAllowed(id, info)) {
            afterBind()
        } else {
            val ui = widgetUi
            if (ui == null) {
                abortPendingWidget()
                return str(R.string.msg_widget_failed)
            }
            ui.startBind(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
            )
        }
        return null
    }

    /** Ergebnis des Android-Dialogs "Widgets erlauben". */
    fun onBindResult(ok: Boolean) {
        if (pendingWidget == null) return
        if (ok) afterBind() else abortPendingWidget()
    }

    private fun afterBind() {
        val p = pendingWidget ?: return
        val info = widgets.infoFor(p.widgetId) ?: p.info
        val ui = widgetUi
        if (widgets.needsConfigure(info) && ui != null) {
            ui.startConfigure(p.widgetId)
        } else {
            commitPendingWidget()
        }
    }

    /** Ergebnis des Einrichtungsdialogs des Widgets. */
    fun onConfigureResult(ok: Boolean) {
        if (pendingWidget == null) return
        if (ok) commitPendingWidget() else abortPendingWidget()
    }

    private fun commitPendingWidget() {
        val p = pendingWidget ?: return
        pendingWidget = null
        if (p.replaceId != null) {
            // Wiederherstellen: Platzhalter bekommt die neue Widget-ID
            if (placed.any { it.id == p.replaceId }) {
                savePlaced(placed.map { if (it.id == p.replaceId) it.copy(widgetId = p.widgetId) else it })
            } else {
                widgets.deleteId(p.widgetId)
            }
            continueRestore()
            return
        }
        var spot: Spot.Desk? = p.spot
        if (!placed.isAreaFree(p.spot.page, p.spot.x, p.spot.y, p.w, p.h)) {
            spot = findFreeDesk(placed, settings, p.spot.page, p.w, p.h)
        }
        if (spot == null) {
            widgets.deleteId(p.widgetId)
            return
        }
        val key = WIDGET_KEY_PREFIX + p.info.provider.flattenToString() + "#" + repo.serialOf(p.info.profile)
        savePlaced(
            placed + Placed(
                id = nextId(), appKey = key, inDock = false,
                page = spot.page, x = spot.x, y = spot.y,
                spanX = p.w, spanY = p.h, widgetId = p.widgetId,
            )
        )
    }

    private fun abortPendingWidget() {
        val p = pendingWidget ?: return
        pendingWidget = null
        widgets.deleteId(p.widgetId)
        if (p.replaceId != null) continueRestore()
    }

    /**
     * Größe ändern in der gedrehten Ansicht: nur Breite/Höhe, Lage bleibt in der Hauptanordnung.
     * Gibt false zurück, wenn das Widget dort an seiner Stelle keinen Platz hat.
     */
    fun resizeWidgetSpan(id: Long, w: Int, h: Int): Boolean {
        val p = placed.firstOrNull { it.id == id } ?: return false
        if (p.spanX == w && p.spanY == h) return true
        val s = settings
        if (w < 1 || h < 1 || p.x + w > s.desktopColumns || p.y + h > s.desktopRows) return false
        if (!placed.isAreaFree(p.page, p.x, p.y, w, h, p.id)) return false
        savePlaced(placed.map { if (it.id == id) it.copy(spanX = w, spanY = h) else it })
        return true
    }

    /** Ändert Lage/Größe eines Widgets, falls die neue Fläche frei ist. */
    fun resizeWidget(id: Long, x: Int, y: Int, w: Int, h: Int) {
        val p = placed.firstOrNull { it.id == id } ?: return
        val s = settings
        if (w < 1 || h < 1 || x < 0 || y < 0 || x + w > s.desktopColumns || y + h > s.desktopRows) return
        if (p.x == x && p.y == y && p.spanX == w && p.spanY == h) return
        if (!placed.isAreaFree(p.page, x, y, w, h, p.id)) return
        savePlaced(placed.map { if (it.id == id) it.copy(x = x, y = y, spanX = w, spanY = h) else it })
    }

    /** Legt den Drawer-Button an bzw. entfernt ihn, passend zur Einstellung. */
    private fun syncDrawerButton() {
        val s = settings
        val has = placed.any { it.isDrawerButton }
        if (s.showDrawerButton && !has) {
            val dockOrder = (listOf(s.dockSlots / 2) + (0 until s.dockSlots)).filter { it < s.dockSlots }
            val spot: Spot = dockOrder.map { Spot.Dock(it) }.firstOrNull { isFree(placed, it) }
                ?: findFreeDesk(placed, s, currentPage)
                ?: return
            savePlaced(placed + Placed(nextId(), DRAWER_BUTTON_KEY, false, 0, 0, 0).moveTo(spot))
        } else if (!s.showDrawerButton && has) {
            savePlaced(placed.filterNot { it.isDrawerButton })
        }
    }

    // ---------------------------------------------------------------- Einstellungen

    /**
     * Übernimmt neue Einstellungen. Passen Symbole nicht mehr ins Raster, werden sie umgesetzt,
     * Widgets werden dabei zuerst verkleinert. Gibt true zurück, wenn die Seitenzahl erhöht werden musste.
     */
    fun updateSettings(new: GridSettings): Boolean {
        val n = new.normalized()
        settings = n
        settingsStore.save(n)
        val raised = reflow()
        syncDrawerButton()
        return raised
    }

    private fun reflow(): Boolean {
        var s = settings
        val cols = s.desktopColumns
        val rows = s.desktopRows
        val fixed = mutableListOf<Placed>()
        val homeless = mutableListOf<Placed>()
        var changed = false

        for (p in placed.sortedBy { it.id }) {
            if (p.inDock) {
                if (p.x < s.dockSlots && fixed.dockOccupant(p.x) == null) fixed += p else homeless += p
                continue
            }
            var q = p
            if (q.isWidget && (q.x + q.spanX > cols || q.y + q.spanY > rows)) {
                // Widget auf die größte passende Größe kürzen und möglichst am Platz lassen
                val w = q.spanX.coerceAtMost(cols)
                val h = q.spanY.coerceAtMost(rows)
                q = q.copy(spanX = w, spanY = h, x = q.x.coerceAtMost(cols - w), y = q.y.coerceAtMost(rows - h))
            }
            val fits = q.page < s.desktopPages && q.x + q.spanX <= cols && q.y + q.spanY <= rows &&
                fixed.isAreaFree(q.page, q.x, q.y, q.spanX, q.spanY)
            if (fits) {
                if (q != p) changed = true
                fixed += q
            } else {
                homeless += q
            }
        }
        if (homeless.isEmpty() && !changed) return false

        for (p in homeless) {
            val w = if (p.isWidget) p.spanX else 1
            val h = if (p.isWidget) p.spanY else 1
            var spot = findFreeDesk(fixed, s, p.page.coerceIn(0, s.desktopPages - 1), w, h)
            while (spot == null && s.desktopPages < MAX_PAGES) {
                s = s.copy(desktopPages = s.desktopPages + 1)
                spot = findFreeDesk(fixed, s, s.desktopPages - 1, w, h)
            }
            if (spot != null) {
                fixed += p.moveTo(spot)
            } else if (p.isWidget) {
                widgets.deleteId(p.widgetId)
            }
        }
        val pagesRaised = s.desktopPages != settings.desktopPages
        if (pagesRaised) {
            settings = s
            settingsStore.save(s)
        }
        savePlaced(fixed)
        return pagesRaised
    }
}
