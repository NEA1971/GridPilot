package io.github.nea1971.gridpilot.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nea1971.gridpilot.LauncherViewModel
import io.github.nea1971.gridpilot.R
import androidx.compose.ui.res.stringResource
import io.github.nea1971.gridpilot.widget.WidgetEntry

/** Liste aller Widgets, gruppiert nach App. Lange drücken und auf den Desktop ziehen. */
@Composable
fun WidgetPickerScreen(vm: LauncherViewModel) {
    val entries = vm.widgetEntries
    // Beim Herausziehen wird die Liste unsichtbar, bleibt aber aktiv, bis losgelassen wird
    val hidden = vm.drag.moved && vm.drag.source is DragSource.NewWidget
    val groups = remember(entries) { entries?.groupBy { it.appLabel }?.toList() ?: emptyList() }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .alpha(if (hidden) 0f else 1f),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.widgets_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.widgetPickerOpen = false }) { Text(stringResource(R.string.action_close)) }
            }
            Text(
                stringResource(R.string.widgets_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            HorizontalDivider(Modifier.padding(top = 8.dp))

            if (entries == null) {
                Text(stringResource(R.string.widgets_loading), modifier = Modifier.padding(20.dp))
                return@Column
            }
            if (entries.isEmpty()) {
                Text(stringResource(R.string.widgets_none), modifier = Modifier.padding(20.dp))
                return@Column
            }

            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                groups.forEachIndexed { index, (appLabel, list) ->
                    item(key = "h$index") {
                        Text(
                            appLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp),
                        )
                    }
                    items(list, key = { it.key }) { entry -> WidgetRow(vm, entry) }
                }
            }
        }
    }
}

@Composable
private fun WidgetRow(vm: LauncherViewModel, entry: WidgetEntry) {
    val context = LocalContext.current
    val preview by produceState<ImageBitmap?>(null, entry.key) {
        value = vm.widgets.loadPreview(entry.info)
    }
    val (spanX, spanY) = vm.defaultSpan(entry.info)

    Row(
        Modifier
            .fillMaxWidth()
            .launcherItem(
                vm = vm,
                gestureKey = entry.key,
                source = DragSource.NewWidget(entry),
                preview = DragPreview.Widget(entry.label, preview),
                onClick = { context.toast(context.getString(R.string.widget_tap_hint)) },
                onMenu = {},
                spanX = spanX,
                spanY = spanY,
            )
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 132.dp, height = 88.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0x22FFFFFF)),
            contentAlignment = Alignment.Center,
        ) {
            val img = preview
            if (img != null) {
                Image(
                    bitmap = img,
                    contentDescription = entry.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.label, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.widgets_cells, spanX, spanY),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
