package io.github.nea1971.gridpilot.ui

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.nea1971.gridpilot.R
import io.github.nea1971.gridpilot.data.AppEntry
import androidx.compose.ui.res.stringResource

@Composable
fun GridPilotTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(primary = Color(0xFF7FB2FF)),
        content = content,
    )
}

private val labelStyle = TextStyle(
    color = Color.White,
    fontSize = 12.sp,
    textAlign = TextAlign.Center,
    shadow = Shadow(color = Color.Black, offset = Offset(0f, 1f), blurRadius = 4f),
)

/**
 * Ein App-Symbol mit optionaler Beschriftung; füllt die ganze Rasterzelle.
 * [app] = null zeichnet den Drawer-Button. Gesten kommen über [modifier] (siehe launcherItem).
 */
@Composable
fun AppCell(
    app: AppEntry?,
    iconSize: Dp,
    showLabel: Boolean,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    labelColor: Color = Color.White,
    /** Ordner: Apps für die Vorschau; dann zeigt die Zelle ein Ordnersymbol. */
    folderApps: List<AppEntry>? = null,
    /** Abweichende Beschriftung (z. B. Ordnername). */
    label: String? = null,
    /** Anzahl der Benachrichtigungen (0 = keine Plakette). */
    badge: Int = 0,
    /** Plakette: 1 = Zahl, 2 = Punkt, sonst keine. */
    badgeMode: Int = 0,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .alpha(if (dimmed) 0.3f else 1f)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            if (folderApps != null) FolderIcon(folderApps, iconSize) else AppIcon(app, iconSize)
            if (badge > 0 && (badgeMode == 1 || badgeMode == 2)) {
                Badge(badge, badgeMode == 2, iconSize, Modifier.align(Alignment.TopEnd))
            }
        }
        if (showLabel) {
            Text(
                text = label ?: app?.label ?: stringResource(R.string.drawer_button_label),
                style = if (labelColor == Color.White) labelStyle else labelStyle.copy(color = labelColor, shadow = null),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 3.dp, start = 2.dp, end = 2.dp),
            )
        }
    }
}

/** Benachrichtigungs-Plakette: roter Kreis mit Zahl (ab 100 „99+“) oder nur ein roter Punkt. */
@Composable
fun Badge(count: Int, dotOnly: Boolean, iconSize: Dp, modifier: Modifier = Modifier) {
    val red = Color(0xFFE53935)
    if (dotOnly) {
        val d = (iconSize.value * 0.26f).coerceIn(9f, 16f).dp
        Box(
            modifier
                .offset(x = d / 4, y = -d / 4)
                .size(d)
                .background(Color.White, CircleShape)
                .padding(1.5.dp)
                .background(red, CircleShape)
        )
        return
    }
    val h = (iconSize.value * 0.36f).coerceIn(15f, 24f)
    Box(
        modifier
            .offset(x = (h * 0.3f).dp, y = (-h * 0.3f).dp)
            .defaultMinSize(minWidth = h.dp, minHeight = h.dp)
            .background(Color.White, CircleShape)
            .padding(1.5.dp)
            .background(red, CircleShape)
            .padding(horizontal = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            color = Color.White,
            fontSize = (h * 0.55f).sp,
            lineHeight = (h * 0.6f).sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

private val GREYSCALE = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** Nur das Symbol: App-Icon oder (bei null) der Drawer-Button. */
@Composable
fun AppIcon(app: AppEntry?, iconSize: Dp, modifier: Modifier = Modifier) {
    if (app != null) {
        Image(
            bitmap = app.icon,
            contentDescription = app.label,
            // Platzhalter (nicht installiert): grau und blasser
            colorFilter = if (app.missing) GREYSCALE else null,
            alpha = if (app.missing) 0.55f else 1f,
            modifier = modifier.size(iconSize),
        )
    } else {
        DrawerButtonIcon(modifier.size(iconSize))
    }
}

/** Runder Button mit 3×3 Punkten. */
@Composable
fun DrawerButtonIcon(modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2f
        drawCircle(Color.White.copy(alpha = 0.92f), radius = r, center = center)
        val step = r * 0.42f
        val dot = r * 0.11f
        for (i in -1..1) for (j in -1..1) {
            drawCircle(
                Color(0xFF1E3A5F),
                radius = dot,
                center = Offset(center.x + i * step, center.y + j * step),
            )
        }
    }
}

/** Ein Eintrag in einem Auswahlmenü. */
data class SheetAction(val label: String, val onClick: () -> Unit)

/** Titel und Einträge eines Auswahlmenüs. */
data class SheetSpec(val title: String, val actions: List<SheetAction>)

/** Einfaches Auswahlmenü als Dialog (z. B. nach langem Drücken auf ein Symbol). */
@Composable
fun ActionSheet(spec: SheetSpec, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                Modifier
                    .widthIn(min = 260.dp)
                    .padding(vertical = 10.dp)
            ) {
                Text(
                    text = spec.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
                spec.actions.forEach { action ->
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                action.onClick()
                            }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }
}

/** Seitenpunkte unter dem Desktop. */
@Composable
fun PageDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    if (count <= 1) return
    androidx.compose.foundation.layout.Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        repeat(count) { i ->
            val active = i == current
            Box(
                Modifier
                    .padding(horizontal = 3.dp)
                    .size(if (active) 8.dp else 6.dp)
                    .background(Color.White.copy(alpha = if (active) 0.95f else 0.45f), CircleShape)
            )
        }
    }
}

fun Context.toast(message: String?) {
    if (!message.isNullOrBlank()) Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}

fun openWallpaperPicker(context: Context) {
    try {
        context.startActivity(
            Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), context.getString(R.string.wallpaper_chooser))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (e: Exception) {
        context.toast(context.getString(R.string.msg_wallpaper_unavailable))
    }
}

fun isDefaultLauncher(context: Context): Boolean {
    val rm = context.getSystemService(RoleManager::class.java) ?: return false
    return rm.isRoleAvailable(RoleManager.ROLE_HOME) && rm.isRoleHeld(RoleManager.ROLE_HOME)
}

/** Öffnet die Systemeinstellung für den Standard-Startbildschirm. */
fun openHomeSettings(context: Context) {
    val intents = listOf(
        Intent(Settings.ACTION_HOME_SETTINGS),
        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )
    for (intent in intents) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Exception) {
        }
    }
}

/** Dialog zur Eingabe eines Namens (z. B. neuer Reiter, Reiter umbenennen). */
@Composable
fun NameDialog(title: String, initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(stringResource(R.string.tabs_name)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) onConfirm(text) }),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
