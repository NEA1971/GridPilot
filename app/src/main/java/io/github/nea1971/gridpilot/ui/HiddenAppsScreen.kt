package io.github.nea1971.gridpilot.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nea1971.gridpilot.LauncherViewModel
import io.github.nea1971.gridpilot.R

/** Einstellungsseite "Ausgeblendete Apps": Liste mit "Einblenden". */
@Composable
fun HiddenAppsScreen(vm: LauncherViewModel) {
    val list = remember(vm.apps, vm.hidden) { vm.apps.filter { it.key in vm.hidden } }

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
                    stringResource(R.string.hidden_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { vm.hiddenAppsOpen = false }) { Text(stringResource(R.string.action_done)) }
            }
            HorizontalDivider()
            if (list.isEmpty()) {
                Text(stringResource(R.string.hidden_none), modifier = Modifier.padding(20.dp))
            } else {
                LazyColumn(Modifier.weight(1f)) {
                    items(list, key = { it.key }) { app ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.width(14.dp))
                            Text(
                                app.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedButton(onClick = { vm.unhideApp(app.key) }) {
                                Text(stringResource(R.string.action_unhide))
                            }
                        }
                    }
                }
            }
        }
    }
}
