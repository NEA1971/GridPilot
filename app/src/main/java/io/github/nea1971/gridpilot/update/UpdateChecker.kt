package io.github.nea1971.gridpilot.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nea1971.gridpilot.BuildConfig
import io.github.nea1971.gridpilot.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Ein Release auf GitHub. */
data class ReleaseInfo(val version: String, val tag: String, val url: String, val notes: String)

/**
 * Update-Prüfung über GitHub: fragt das neueste veröffentlichte Release ab
 * (Entwürfe und Vorabversionen zählen nicht) und vergleicht es mit der installierten Version.
 * Es werden keine eigenen Daten gesendet.
 */
object UpdateChecker {

    private const val API = "https://api.github.com/repos/NEA1971/GridPilot/releases/latest"
    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** Gefundenes Update, für das gerade der Dialog angezeigt wird (null = kein Dialog). */
    var pending by mutableStateOf<ReleaseInfo?>(null)

    /** Läuft gerade eine Prüfung? */
    var running by mutableStateOf(false)
        private set

    /** Lite-Ausgabe (ohne Benachrichtigungs-Plaketten)? */
    val isLite: Boolean get() = !BuildConfig.BADGES

    /** Dateiname der passenden APK im Release. */
    fun apkName(version: String): String = if (isLite) "GridPilot-$version-lite.apk" else "GridPilot-$version.apk"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("update", Context.MODE_PRIVATE)

    fun isAuto(ctx: Context): Boolean = prefs(ctx).getBoolean("auto", true)

    fun setAuto(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("auto", on).apply()
    }

    /** Automatische Prüfung: höchstens einmal am Tag, und nur wenn eingeschaltet. */
    suspend fun autoCheck(ctx: Context) {
        if (!isAuto(ctx) || running || pending != null) return
        val p = prefs(ctx)
        if (System.currentTimeMillis() - p.getLong("lastCheck", 0L) < DAY_MS) return
        val rel = fetch() ?: return
        p.edit().putLong("lastCheck", System.currentTimeMillis()).apply()
        if (isNewer(rel.version, BuildConfig.VERSION_NAME) && p.getString("skipped", null) != rel.tag) {
            pending = rel
        }
    }

    /** Prüfung auf Knopfdruck. Gibt eine Meldung zurück oder null, wenn der Dialog erscheint. */
    suspend fun checkNow(ctx: Context): String? {
        if (running) return null
        val rel = fetch() ?: return ctx.getString(R.string.update_failed)
        prefs(ctx).edit().putLong("lastCheck", System.currentTimeMillis()).apply()
        return if (isNewer(rel.version, BuildConfig.VERSION_NAME)) {
            pending = rel
            null
        } else {
            ctx.getString(R.string.update_none, BuildConfig.VERSION_NAME)
        }
    }

    /** „Diese Version überspringen“. */
    fun skip(ctx: Context, rel: ReleaseInfo) {
        prefs(ctx).edit().putString("skipped", rel.tag).apply()
        pending = null
    }

    fun openPage(ctx: Context, rel: ReleaseInfo) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rel.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
        pending = null
    }

    private suspend fun fetch(): ReleaseInfo? {
        running = true
        try {
            return withContext(Dispatchers.IO) {
                try {
                    val con = (URL(API).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 10_000
                        readTimeout = 10_000
                        setRequestProperty("Accept", "application/vnd.github+json")
                        setRequestProperty("User-Agent", "GridPilot/" + BuildConfig.VERSION_NAME)
                    }
                    try {
                        if (con.responseCode != 200) return@withContext null
                        val o = JSONObject(con.inputStream.bufferedReader().use { it.readText() })
                        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return@withContext null
                        val tag = o.optString("tag_name").ifBlank { return@withContext null }
                        ReleaseInfo(
                            version = tag.trimStart('v', 'V'),
                            tag = tag,
                            url = o.optString("html_url").ifBlank { "https://github.com/NEA1971/GridPilot/releases" },
                            notes = o.optString("body").trim(),
                        )
                    } finally {
                        con.disconnect()
                    }
                } catch (_: Exception) {
                    null
                }
            }
        } finally {
            running = false
        }
    }

    /** Ist [remote] neuer als [local]? Vergleicht Zahl für Zahl (0.9.10 > 0.9.9). */
    fun isNewer(remote: String, local: String): Boolean {
        fun parts(v: String) = v.trim().trimStart('v', 'V').substringBefore('-')
            .split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val a = parts(remote)
        val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}

/** Dialog „Update verfügbar“. */
@Composable
fun UpdateDialog() {
    val rel = UpdateChecker.pending ?: return
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = { UpdateChecker.pending = null },
        title = { Text(stringResource(R.string.update_title, rel.version)) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    stringResource(
                        R.string.update_text,
                        BuildConfig.VERSION_NAME,
                        stringResource(if (UpdateChecker.isLite) R.string.edition_lite else R.string.edition_standard),
                        UpdateChecker.apkName(rel.version),
                    )
                )
                if (rel.notes.isNotBlank()) {
                    Text(
                        rel.notes.take(1500),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { UpdateChecker.openPage(ctx, rel) }) { Text(stringResource(R.string.update_open)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { UpdateChecker.skip(ctx, rel) }) { Text(stringResource(R.string.update_skip)) }
                TextButton(onClick = { UpdateChecker.pending = null }) { Text(stringResource(R.string.update_later)) }
            }
        },
    )
}
