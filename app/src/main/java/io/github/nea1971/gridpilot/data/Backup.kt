package io.github.nea1971.gridpilot.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/** Zuletzt bekannte Daten einer nicht installierten App (für ausgegraute Platzhalter). */
data class PlaceholderInfo(val label: String, val pkg: String, val icon: String?)

/** Speichert die Platzhalter: App-Schlüssel → Name, Paket, Symbol (PNG als Base64). */
class PlaceholderStore(context: Context) {
    private val prefs = context.getSharedPreferences("placeholders", Context.MODE_PRIVATE)

    fun load(): Map<String, PlaceholderInfo> = try {
        val o = JSONObject(prefs.getString("all", "{}") ?: "{}")
        o.keys().asSequence().associateWith { k ->
            val e = o.getJSONObject(k)
            PlaceholderInfo(e.optString("label"), e.optString("pkg"), if (e.isNull("icon")) null else e.optString("icon"))
        }
    } catch (e: Exception) {
        emptyMap()
    }

    fun save(map: Map<String, PlaceholderInfo>) {
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, infoToJson(v)) }
        prefs.edit().putString("all", o.toString()).apply()
    }
}

fun infoToJson(v: PlaceholderInfo): JSONObject =
    JSONObject().put("label", v.label).put("pkg", v.pkg).put("icon", v.icon ?: JSONObject.NULL)

/** Hilfsfunktionen für die Sicherungsdatei. */
object BackupCodec {
    const val FORMAT = "gridpilot-backup"

    /** Diese SharedPreferences werden vollständig gesichert. */
    private val PREFS = listOf("settings", "layout", "tabs", "hidden")

    fun dumpPrefs(ctx: Context): JSONObject {
        val all = JSONObject()
        for (name in PREFS) {
            val o = JSONObject()
            ctx.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (k, v) ->
                val e = when (v) {
                    is String -> JSONObject().put("t", "s").put("v", v)
                    is Int -> JSONObject().put("t", "i").put("v", v)
                    is Long -> JSONObject().put("t", "l").put("v", v)
                    is Float -> JSONObject().put("t", "f").put("v", v.toDouble())
                    is Boolean -> JSONObject().put("t", "b").put("v", v)
                    is Set<*> -> JSONObject().put("t", "set").put("v", JSONArray(v.map { it.toString() }))
                    else -> null
                }
                if (e != null) o.put(k, e)
            }
            all.put(name, o)
        }
        return all
    }

    /** Ersetzt die gesicherten SharedPreferences vollständig durch den Stand aus der Datei. */
    fun restorePrefs(ctx: Context, all: JSONObject) {
        for (name in PREFS) {
            val ed = ctx.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            val o = all.optJSONObject(name)
            if (o != null) {
                for (k in o.keys()) {
                    val e = o.getJSONObject(k)
                    when (e.getString("t")) {
                        "s" -> ed.putString(k, e.getString("v"))
                        "i" -> ed.putInt(k, e.getInt("v"))
                        "l" -> ed.putLong(k, e.getLong("v"))
                        "f" -> ed.putFloat(k, e.getDouble("v").toFloat())
                        "b" -> ed.putBoolean(k, e.getBoolean("v"))
                        "set" -> {
                            val a = e.getJSONArray("v")
                            ed.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet())
                        }
                    }
                }
            }
            ed.commit()
        }
    }

    /** Symbol als kleines PNG (Base64) für die Sicherung. */
    fun iconToBase64(img: ImageBitmap, size: Int = 96): String? = try {
        val bmp = Bitmap.createScaledBitmap(img.asAndroidBitmap(), size, size, true)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    } catch (e: Exception) {
        null
    }

    fun base64ToImage(s: String?): ImageBitmap? = try {
        if (s.isNullOrEmpty()) null else {
            val bytes = Base64.decode(s, Base64.NO_WRAP)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    } catch (e: Exception) {
        null
    }
}
