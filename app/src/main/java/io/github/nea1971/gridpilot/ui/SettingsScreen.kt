package io.github.nea1971.gridpilot.ui

import android.app.LocaleManager
import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.compose.material3.RadioButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.nea1971.gridpilot.data.TabMode
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.nea1971.gridpilot.BuildConfig
import io.github.nea1971.gridpilot.LauncherViewModel
import io.github.nea1971.gridpilot.R
import androidx.compose.ui.res.stringResource
import io.github.nea1971.gridpilot.data.GridSettings
import io.github.nea1971.gridpilot.data.MAX_PAGES
import kotlin.math.roundToInt

/** Einstellungsseite; jede Änderung wirkt sofort. */
@Composable
fun SettingsScreen(vm: LauncherViewModel) {
    val s = vm.settings
    val context = LocalContext.current
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (isDefaultLauncher(context)) context.toast(context.getString(R.string.msg_default_now))
    }

    fun applySettings(new: GridSettings) {
        if (vm.updateSettings(new)) {
            context.toast(context.getString(R.string.msg_pages_raised))
        }
    }

    fun requestDefaultHome() {
        if (isDefaultLauncher(context)) {
            context.toast(context.getString(R.string.msg_default_already))
            return
        }
        val rm = context.getSystemService(RoleManager::class.java)
        try {
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
                return
            }
        } catch (_: Exception) {
        }
        openHomeSettings(context)
    }

    // Sichern / Wiederherstellen über die Android-Dateiauswahl
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) context.toast(vm.exportBackupTo(uri))
    }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) restoreUri = uri
    }
    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            text = { Text(stringResource(R.string.restore_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    restoreUri = null
                    context.toast(vm.importBackupFrom(uri))
                }) { Text(stringResource(R.string.settings_restore)) }
            },
            dismissButton = {
                TextButton(onClick = { restoreUri = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { vm.settingsOpen = false }) { Text(stringResource(R.string.action_done)) }
            }
            HorizontalDivider()

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                SectionTitle(stringResource(R.string.settings_desktop))
                Stepper(stringResource(R.string.settings_columns), s.desktopColumns, 2..12) { applySettings(s.copy(desktopColumns = it)) }
                Stepper(stringResource(R.string.settings_rows), s.desktopRows, 2..12) { applySettings(s.copy(desktopRows = it)) }
                Stepper(stringResource(R.string.settings_pages), s.desktopPages, 1..MAX_PAGES) { applySettings(s.copy(desktopPages = it)) }
                Stepper(stringResource(R.string.settings_default_page), s.defaultPage + 1, 1..s.desktopPages) { applySettings(s.copy(defaultPage = it - 1)) }
                SwitchRow(stringResource(R.string.settings_show_labels), s.desktopLabels) { applySettings(s.copy(desktopLabels = it)) }

                SectionTitle(stringResource(R.string.settings_drawer))
                Stepper(stringResource(R.string.settings_columns), s.drawerColumns, 2..10) { applySettings(s.copy(drawerColumns = it)) }
                Stepper(
                    stringResource(if (vm.mainIsLandscape) R.string.settings_columns_portrait else R.string.settings_columns_landscape),
                    s.drawerColumnsLandscape,
                    2..16,
                ) {
                    applySettings(s.copy(drawerColumnsLandscape = it))
                }
                SwitchRow(stringResource(R.string.settings_folders_first), s.drawerFoldersFirst) {
                    applySettings(s.copy(drawerFoldersFirst = it))
                }
                SwitchRow(stringResource(R.string.settings_show_labels), s.drawerLabels) { applySettings(s.copy(drawerLabels = it)) }
                SwitchRow(stringResource(R.string.settings_drawer_button), s.showDrawerButton) { applySettings(s.copy(showDrawerButton = it)) }
                Text(
                    stringResource(R.string.settings_drawer_button_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                Text(
                    stringResource(R.string.settings_tabs_mode),
                    modifier = Modifier.padding(top = 8.dp),
                )
                RadioRow(stringResource(R.string.tabs_mode_category), vm.tabMode == TabMode.CATEGORY) {
                    vm.changeTabMode(TabMode.CATEGORY)
                }
                RadioRow(stringResource(R.string.tabs_mode_custom), vm.tabMode == TabMode.CUSTOM) {
                    vm.changeTabMode(TabMode.CUSTOM)
                }
                OutlinedButton(
                    onClick = { vm.tabsSettingsOpen = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                ) { Text(stringResource(R.string.settings_manage_tabs)) }
                OutlinedButton(
                    onClick = { vm.hiddenAppsOpen = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                ) { Text(stringResource(R.string.hidden_title)) }
                SliderRow(
                    label = stringResource(R.string.settings_drawer_alpha),
                    valueText = "${(s.drawerAlpha * 100).roundToInt()} %",
                    value = s.drawerAlpha,
                    range = 0f..1f,
                ) { applySettings(s.copy(drawerAlpha = (it * 20).roundToInt() / 20f)) }

                SectionTitle(stringResource(R.string.settings_dock))
                Stepper(stringResource(R.string.settings_dock_slots), s.dockSlots, 0..9) { applySettings(s.copy(dockSlots = it)) }
                SwitchRow(stringResource(R.string.settings_dock_background), s.dockBackground) { applySettings(s.copy(dockBackground = it)) }

                SectionTitle(stringResource(R.string.settings_icons))
                SliderRow(
                    label = stringResource(R.string.settings_icon_size),
                    valueText = "${s.iconSizeDp} dp",
                    value = s.iconSizeDp.toFloat(),
                    range = 32f..80f,
                ) { applySettings(s.copy(iconSizeDp = it.roundToInt())) }

                if (BuildConfig.BADGES) {
                SectionTitle(stringResource(R.string.settings_badges))
                fun chooseBadge(mode: Int) {
                    applySettings(s.copy(badgeMode = mode))
                    if (mode != 0 && !vm.badgeAccess) io.github.nea1971.gridpilot.notify.BadgeState.openAccessSettings(context)
                }
                RadioRow(stringResource(R.string.badge_off), s.badgeMode == 0) { chooseBadge(0) }
                RadioRow(stringResource(R.string.badge_number), s.badgeMode == 1) { chooseBadge(1) }
                RadioRow(stringResource(R.string.badge_dot), s.badgeMode == 2) { chooseBadge(2) }
                if (vm.badgeAccess) {
                    Text(
                        stringResource(R.string.badge_access_ok),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                } else {
                    Text(
                        stringResource(R.string.badge_access_missing),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    OutlinedButton(
                        onClick = { io.github.nea1971.gridpilot.notify.BadgeState.openAccessSettings(context) },
                        modifier = Modifier.padding(top = 4.dp),
                    ) { Text(stringResource(R.string.badge_access_grant)) }
                }
                }

                SectionTitle(stringResource(R.string.settings_backup_section))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = {
                            val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())
                            exportLauncher.launch("GridPilot_Sicherung_$date.json")
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.settings_backup)) }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) },
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.settings_restore)) }
                }
                Text(
                    stringResource(R.string.settings_backup_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )

                SectionTitle(stringResource(R.string.settings_general))
                Text(stringResource(R.string.settings_main_orientation))
                RadioRow(
                    stringResource(R.string.orient_auto) + "  ·  " +
                        stringResource(if (vm.isTablet) R.string.orient_auto_tablet else R.string.orient_auto_phone),
                    vm.mainOrientationSetting == 0,
                ) { vm.changeMainOrientation(0) }
                RadioRow(stringResource(R.string.orient_portrait), vm.mainOrientationSetting == 1) { vm.changeMainOrientation(1) }
                RadioRow(stringResource(R.string.orient_landscape), vm.mainOrientationSetting == 2) { vm.changeMainOrientation(2) }
                Text(
                    stringResource(R.string.settings_main_orientation_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    var lang by remember { mutableStateOf(currentAppLanguage(context)) }
                    Text(stringResource(R.string.settings_language))
                    RadioRow(stringResource(R.string.lang_system), lang == "") {
                        lang = ""
                        setAppLanguage(context, "")
                    }
                    RadioRow(stringResource(R.string.lang_de), lang == "de") {
                        lang = "de"
                        setAppLanguage(context, "de")
                    }
                    RadioRow(stringResource(R.string.lang_en), lang == "en") {
                        lang = "en"
                        setAppLanguage(context, "en")
                    }
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedButton(
                    onClick = { requestDefaultHome() },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.settings_set_default)) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { openWallpaperPicker(context) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.settings_change_wallpaper)) }

                SectionTitle(stringResource(R.string.settings_updates))
                var autoUpdate by remember { mutableStateOf(io.github.nea1971.gridpilot.update.UpdateChecker.isAuto(context)) }
                SwitchRow(stringResource(R.string.update_auto), autoUpdate) {
                    autoUpdate = it
                    io.github.nea1971.gridpilot.update.UpdateChecker.setAuto(context, it)
                }
                OutlinedButton(
                    onClick = { vm.checkUpdateNow { msg -> context.toast(msg) } },
                    enabled = !io.github.nea1971.gridpilot.update.UpdateChecker.running,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.update_check_now)) }

                Text(
                    stringResource(R.string.settings_version, BuildConfig.VERSION_NAME) + " · " +
                        stringResource(if (BuildConfig.BADGES) R.string.edition_standard else R.string.edition_lite),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        TextButton(
            onClick = { if (value > range.first) onChange(value - 1) },
            enabled = value > range.first,
        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Text(
            value.toString(),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(36.dp),
        )
        TextButton(
            onClick = { if (value < range.last) onChange(value + 1) },
            enabled = value < range.last,
        ) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.bodyMedium)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(label, modifier = Modifier.padding(start = 4.dp))
    }
}

/** Aktuell gewählte App-Sprache ("" = Systemsprache). Nur ab Android 13. */
fun currentAppLanguage(context: Context): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return ""
    val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales ?: return ""
    return if (locales.isEmpty) "" else locales[0].language
}

/** Setzt die App-Sprache ("" = Systemsprache); Android baut die Oberfläche danach neu auf. */
fun setAppLanguage(context: Context, tag: String) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val lm = context.getSystemService(LocaleManager::class.java) ?: return
    lm.applicationLocales = if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
}
