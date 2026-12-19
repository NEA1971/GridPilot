package io.github.nea1971.gridpilot.widget.toggles

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.nea1971.gridpilot.R
import io.github.nea1971.gridpilot.ui.GridPilotTheme

/** Einrichtung des Schalter-Widgets: Schalter auswählen und ordnen, zwei Tastaturen festlegen. */
class ToggleConfigActivity : ComponentActivity() {

    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        setContent {
            GridPilotTheme {
                ConfigScreen(
                    widgetId = widgetId,
                    onCancel = { finish() },
                    onDone = { toggles, a, b ->
                        ToggleLogic.saveConfig(this, widgetId, toggles, a, b)
                        ToggleWidgetProvider.update(this, AppWidgetManager.getInstance(this), widgetId, force = true)
                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                        finish()
                    },
                )
            }
        }
    }
}

@Composable
private fun ConfigScreen(
    widgetId: Int,
    onCancel: () -> Unit,
    onDone: (List<ToggleType>, String?, String?) -> Unit,
) {
    val context = LocalContext.current
    val selected = remember {
        mutableStateListOf<ToggleType>().apply { addAll(ToggleLogic.togglesFor(context, widgetId)) }
    }
    val imes = remember {
        val imm = context.getSystemService(InputMethodManager::class.java)
        imm?.enabledInputMethodList?.map { it.id to it.loadLabel(context.packageManager).toString() } ?: emptyList()
    }
    val (savedA, savedB) = remember { ToggleLogic.imePair(context, widgetId) }
    var imeA by remember { mutableStateOf(savedA ?: imes.getOrNull(0)?.first) }
    var imeB by remember { mutableStateOf(savedB ?: imes.getOrNull(1)?.first) }
    val secureOk = remember { ToggleLogic.canWriteSecure(context) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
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
                    stringResource(R.string.toggle_config_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
                TextButton(
                    onClick = { onDone(selected.toList(), imeA, imeB) },
                    enabled = selected.isNotEmpty(),
                ) { Text(stringResource(R.string.action_done)) }
            }
            HorizontalDivider()

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                Text(
                    stringResource(R.string.toggle_config_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 10.dp),
                )

                // Ausgewählte Schalter in ihrer Reihenfolge, danach die übrigen
                selected.toList().forEachIndexed { i, type ->
                    ToggleRow(
                        type = type,
                        checked = true,
                        onCheck = { selected.remove(type) },
                        onUp = if (i > 0) ({ selected.removeAt(i); selected.add(i - 1, type) }) else null,
                        onDown = if (i < selected.size - 1) ({ selected.removeAt(i); selected.add(i + 1, type) }) else null,
                    )
                }
                ToggleType.entries.filter { it !in selected }.forEach { type ->
                    ToggleRow(type = type, checked = false, onCheck = { selected.add(type) }, onUp = null, onDown = null)
                }

                if (ToggleType.KEYBOARD in selected) {
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider()
                    Text(
                        stringResource(R.string.toggle_keyboard),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    )
                    ImeChoice(stringResource(R.string.toggle_keyboard_a), imes, imeA) { imeA = it }
                    ImeChoice(stringResource(R.string.toggle_keyboard_b), imes, imeB) { imeB = it }
                    Text(
                        stringResource(if (secureOk) R.string.toggle_keyboard_direct_ok else R.string.toggle_keyboard_direct_missing),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    if (!secureOk) {
                        SelectionContainer {
                            Text(
                                "~/Android/Sdk/platform-tools/adb shell pm grant ${context.packageName} " +
                                    "android.permission.WRITE_SECURE_SETTINGS",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(vertical = 6.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ToggleRow(
    type: ToggleType,
    checked: Boolean,
    onCheck: () -> Unit,
    onUp: (() -> Unit)?,
    onDown: (() -> Unit)?,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onCheck)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onCheck() })
        Image(
            painter = painterResource(type.iconRes),
            contentDescription = null,
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(stringResource(type.nameRes), modifier = Modifier.weight(1f))
        if (checked) {
            TextButton(onClick = { onUp?.invoke() }, enabled = onUp != null) { Text("↑") }
            TextButton(onClick = { onDown?.invoke() }, enabled = onDown != null) { Text("↓") }
        }
    }
}

@Composable
private fun ImeChoice(title: String, imes: List<Pair<String, String>>, value: String?, onChange: (String) -> Unit) {
    Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
    imes.forEach { (id, label) ->
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { onChange(id) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = value == id, onClick = { onChange(id) })
            Text(label)
        }
    }
}
