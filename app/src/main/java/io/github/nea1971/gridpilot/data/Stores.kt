package io.github.nea1971.gridpilot.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Speichert die Einstellungen in den SharedPreferences. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): GridSettings {
        val d = GridSettings()
        return GridSettings(
            desktopColumns = prefs.getInt("desktopColumns", d.desktopColumns),
            desktopRows = prefs.getInt("desktopRows", d.desktopRows),
            desktopPages = prefs.getInt("desktopPages", d.desktopPages),
            defaultPage = prefs.getInt("defaultPage", d.defaultPage),
            desktopLabels = prefs.getBoolean("desktopLabels", d.desktopLabels),
            drawerColumns = prefs.getInt("drawerColumns", d.drawerColumns),
            drawerLabels = prefs.getBoolean("drawerLabels", d.drawerLabels),
            drawerAlpha = prefs.getFloat("drawerAlpha", d.drawerAlpha),
            dockSlots = prefs.getInt("dockSlots", d.dockSlots),
            dockBackground = prefs.getBoolean("dockBackground", d.dockBackground),
            iconSizeDp = prefs.getInt("iconSizeDp", d.iconSizeDp),
            showDrawerButton = prefs.getBoolean("showDrawerButton", d.showDrawerButton),
            drawerColumnsLandscape = prefs.getInt("drawerColumnsLandscape", d.drawerColumnsLandscape),
            drawerFoldersFirst = prefs.getBoolean("drawerFoldersFirst", d.drawerFoldersFirst),
            badgeMode = prefs.getInt("badgeMode", d.badgeMode),
        ).normalized()
    }

    fun save(s: GridSettings) {
        prefs.edit()
            .putInt("desktopColumns", s.desktopColumns)
            .putInt("desktopRows", s.desktopRows)
            .putInt("desktopPages", s.desktopPages)
            .putInt("defaultPage", s.defaultPage)
            .putBoolean("desktopLabels", s.desktopLabels)
            .putInt("drawerColumns", s.drawerColumns)
            .putBoolean("drawerLabels", s.drawerLabels)
            .putFloat("drawerAlpha", s.drawerAlpha)
            .putInt("dockSlots", s.dockSlots)
            .putBoolean("dockBackground", s.dockBackground)
            .putInt("iconSizeDp", s.iconSizeDp)
            .putBoolean("showDrawerButton", s.showDrawerButton)
            .putInt("drawerColumnsLandscape", s.drawerColumnsLandscape)
            .putBoolean("drawerFoldersFirst", s.drawerFoldersFirst)
            .putInt("badgeMode", s.badgeMode)
            .apply()
    }
}

/** Speichert die Belegung von Desktop und Dock als JSON. */
class LayoutStore(context: Context) {
    private val prefs = context.getSharedPreferences("layout", Context.MODE_PRIVATE)

    var initialized: Boolean
        get() = prefs.getBoolean("initialized", false)
        set(value) {
            prefs.edit().putBoolean("initialized", value).apply()
        }

    fun load(): List<Placed> = try {
        val arr = JSONArray(prefs.getString("placed", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Placed(
                id = o.getLong("id"),
                appKey = o.getString("app"),
                inDock = o.getBoolean("dock"),
                page = o.getInt("page"),
                x = o.getInt("x"),
                y = o.getInt("y"),
                spanX = o.optInt("w", 1),
                spanY = o.optInt("h", 1),
                widgetId = o.optInt("widget", 0),
                folderTitle = o.optString("title", ""),
                folderApps = o.optJSONArray("apps")?.let { a -> (0 until a.length()).map { a.getString(it) } }
                    ?: emptyList(),
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun save(list: List<Placed>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("app", p.appKey)
                    .put("dock", p.inDock)
                    .put("page", p.page)
                    .put("x", p.x)
                    .put("y", p.y)
                    .put("w", p.spanX)
                    .put("h", p.spanY)
                    .put("widget", p.widgetId)
                    .put("title", p.folderTitle)
                    .put("apps", JSONArray(p.folderApps))
            )
        }
        prefs.edit().putString("placed", arr.toString()).apply()
    }
}

/** Speichert die Drawer-Reiter und Zuordnungen als JSON. */
class TabStore(context: Context) {
    private val prefs = context.getSharedPreferences("tabs", Context.MODE_PRIVATE)

    /** Aktiver Reiter-Modus. */
    var mode: TabMode
        get() = if (prefs.getString("mode", "category") == "custom") TabMode.CUSTOM else TabMode.CATEGORY
        set(value) {
            prefs.edit().putString("mode", if (value == TabMode.CUSTOM) "custom" else "category").apply()
        }

    private fun keyFor(mode: TabMode) = if (mode == TabMode.CUSTOM) "custom" else "state"

    /** null = für diesen Modus noch nie eingerichtet. */
    fun load(mode: TabMode): TabsState? {
        val raw = prefs.getString(keyFor(mode), null) ?: return null
        return try {
            val o = JSONObject(raw)
            val ta = o.getJSONArray("tabs")
            val tabs = (0 until ta.length()).map { i ->
                val t = ta.getJSONObject(i)
                DrawerTab(
                    id = t.getLong("id"),
                    name = if (t.isNull("name")) null else t.getString("name"),
                    category = t.optInt("cat", -1),
                )
            }.toMutableList()
            if (tabs.none { it.id == OTHER_TAB_ID }) tabs += DrawerTab(OTHER_TAB_ID, null)
            val ao = o.getJSONObject("assign")
            val assign = ao.keys().asSequence().associateWith { ao.getLong(it) }
            val fa = o.optJSONArray("folders")
            val folders = if (fa == null) emptyList() else (0 until fa.length()).map { i ->
                val f = fa.getJSONObject(i)
                val apps = f.getJSONArray("apps")
                DrawerFolder(
                    id = f.getLong("id"),
                    name = f.optString("name", ""),
                    tabId = f.optLong("tab", OTHER_TAB_ID),
                    apps = (0 until apps.length()).map { apps.getString(it) },
                )
            }
            TabsState(tabs, assign, folders)
        } catch (e: Exception) {
            null
        }
    }

    fun save(mode: TabMode, state: TabsState) {
        val ta = JSONArray()
        state.tabs.forEach { t ->
            ta.put(
                JSONObject()
                    .put("id", t.id)
                    .put("name", t.name ?: JSONObject.NULL)
                    .put("cat", t.category)
            )
        }
        val ao = JSONObject()
        state.assign.forEach { (k, v) -> ao.put(k, v) }
        val fa = JSONArray()
        state.folders.forEach { f ->
            fa.put(
                JSONObject()
                    .put("id", f.id)
                    .put("name", f.name)
                    .put("tab", f.tabId)
                    .put("apps", JSONArray(f.apps))
            )
        }
        val o = JSONObject().put("tabs", ta).put("assign", ao).put("folders", fa)
        prefs.edit().putString(keyFor(mode), o.toString()).apply()
    }
}

/** Speichert die ausgeblendeten Apps (App-Schlüssel). */
class HiddenStore(context: Context) {
    private val prefs = context.getSharedPreferences("hidden", Context.MODE_PRIVATE)

    fun load(): Set<String> = prefs.getStringSet("apps", emptySet())?.toSet() ?: emptySet()

    fun save(keys: Set<String>) {
        prefs.edit().putStringSet("apps", keys.toSet()).apply()
    }
}
