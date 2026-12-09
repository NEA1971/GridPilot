package io.github.nea1971.gridpilot.widget.toggles

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import io.github.nea1971.gridpilot.R
import kotlin.math.roundToInt

/** Die Schalter, die das GridPilot-Schalter-Widget kennt. */
enum class ToggleType(val nameRes: Int, val iconRes: Int) {
    FLASHLIGHT(R.string.toggle_flashlight, R.drawable.ic_t_flashlight),
    ROTATION(R.string.toggle_rotation, R.drawable.ic_t_rotate),
    SOUND(R.string.toggle_sound, R.drawable.ic_t_volume),
    BRIGHTNESS(R.string.toggle_brightness, R.drawable.ic_t_brightness),
    WIFI(R.string.toggle_wifi, R.drawable.ic_t_wifi),
    BLUETOOTH(R.string.toggle_bluetooth, R.drawable.ic_t_bluetooth),
    INTERNET(R.string.toggle_internet, R.drawable.ic_t_internet),
    LOCATION(R.string.toggle_location, R.drawable.ic_t_location),
    KEYBOARD(R.string.toggle_keyboard, R.drawable.ic_t_keyboard),
}

/** Anzeige eines Schalters: an/aus (blau/grau), Beschriftung und Symbol. */
data class ToggleState(val on: Boolean, val label: String, val iconRes: Int)

/** Zustand lesen und Schalten für alle Schalter; Einstellungen je Widget. */
object ToggleLogic {

    private val DEFAULT = listOf(ToggleType.FLASHLIGHT, ToggleType.ROTATION, ToggleType.SOUND, ToggleType.BRIGHTNESS)

    /** Helligkeitsstufen: 0 = automatisch, sonst Anteil der vollen Helligkeit. */
    private val BRIGHTNESS_STEPS = listOf(0f, 0.25f, 0.5f, 1f)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("toggle_widgets", Context.MODE_PRIVATE)

    // ------------------------------------------------------------ Einstellungen je Widget

    fun togglesFor(ctx: Context, widgetId: Int): List<ToggleType> {
        val raw = prefs(ctx).getString("t_$widgetId", null) ?: return DEFAULT
        return raw.split(',').mapNotNull { n -> ToggleType.entries.firstOrNull { it.name == n } }.ifEmpty { DEFAULT }
    }

    fun hasConfig(ctx: Context, widgetId: Int): Boolean = prefs(ctx).contains("t_$widgetId")

    fun imePair(ctx: Context, widgetId: Int): Pair<String?, String?> {
        val p = prefs(ctx)
        return p.getString("a_$widgetId", null) to p.getString("b_$widgetId", null)
    }

    fun saveConfig(ctx: Context, widgetId: Int, toggles: List<ToggleType>, imeA: String?, imeB: String?) {
        prefs(ctx).edit()
            .putString("t_$widgetId", toggles.joinToString(",") { it.name })
            .putString("a_$widgetId", imeA)
            .putString("b_$widgetId", imeB)
            .apply()
    }

    fun removeConfig(ctx: Context, widgetId: Int) {
        prefs(ctx).edit().remove("t_$widgetId").remove("a_$widgetId").remove("b_$widgetId").apply()
    }

    // ------------------------------------------------------------ Berechtigungen

    fun canWriteSettings(ctx: Context): Boolean = Settings.System.canWrite(ctx)

    fun canChangeRinger(ctx: Context): Boolean =
        ctx.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true

    /** Per adb freigegeben: `pm grant <paket> android.permission.WRITE_SECURE_SETTINGS`. */
    fun canWriteSecure(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** Braucht der Schalter beim Tippen eine (unsichtbare) Activity? Fenster, Berechtigungen, Tastaturauswahl. */
    fun needsActivity(ctx: Context, type: ToggleType): Boolean = when (type) {
        ToggleType.WIFI, ToggleType.BLUETOOTH, ToggleType.INTERNET, ToggleType.LOCATION -> true
        ToggleType.ROTATION, ToggleType.BRIGHTNESS -> !canWriteSettings(ctx)
        ToggleType.SOUND -> !canChangeRinger(ctx)
        ToggleType.KEYBOARD -> !canWriteSecure(ctx)
        ToggleType.FLASHLIGHT -> false
    }

    // ------------------------------------------------------------ Zustand

    fun state(ctx: Context, type: ToggleType, widgetId: Int): ToggleState {
        val name = ctx.getString(type.nameRes)
        return try {
            when (type) {
                ToggleType.FLASHLIGHT -> ToggleState(prefs(ctx).getBoolean("torch", false), name, type.iconRes)
                ToggleType.ROTATION -> ToggleState(
                    Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1,
                    name, type.iconRes,
                )
                ToggleType.SOUND -> when (ctx.getSystemService(AudioManager::class.java)?.ringerMode) {
                    AudioManager.RINGER_MODE_VIBRATE ->
                        ToggleState(false, ctx.getString(R.string.toggle_vibrate), R.drawable.ic_t_vibrate)
                    AudioManager.RINGER_MODE_SILENT ->
                        ToggleState(false, ctx.getString(R.string.toggle_silent), R.drawable.ic_t_silent)
                    else -> ToggleState(true, name, R.drawable.ic_t_volume)
                }
                ToggleType.BRIGHTNESS -> {
                    val cr = ctx.contentResolver
                    val auto = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) ==
                        Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                    if (auto) {
                        ToggleState(true, ctx.getString(R.string.toggle_brightness_auto), type.iconRes)
                    } else {
                        val v = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
                        ToggleState(false, "${(v * 100f / 255f).roundToInt().coerceIn(0, 100)} %", type.iconRes)
                    }
                }
                ToggleType.WIFI -> ToggleState(
                    ctx.applicationContext.getSystemService(WifiManager::class.java)?.isWifiEnabled == true,
                    name, type.iconRes,
                )
                ToggleType.BLUETOOTH -> ToggleState(
                    try {
                        ctx.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
                    } catch (e: SecurityException) {
                        false
                    },
                    name, type.iconRes,
                )
                ToggleType.INTERNET -> ToggleState(false, name, type.iconRes)
                ToggleType.LOCATION -> ToggleState(
                    ctx.getSystemService(LocationManager::class.java)?.isLocationEnabled == true,
                    name, type.iconRes,
                )
                ToggleType.KEYBOARD -> ToggleState(false, currentImeLabel(ctx) ?: name, type.iconRes)
            }
        } catch (e: Exception) {
            ToggleState(false, name, type.iconRes)
        }
    }

    /** Kurzname der aktuellen Tastatur. */
    private fun currentImeLabel(ctx: Context): String? {
        val id = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: return null
        val imm = ctx.getSystemService(InputMethodManager::class.java) ?: return null
        val info = imm.inputMethodList.firstOrNull { it.id == id } ?: return null
        val label = info.loadLabel(ctx.packageManager).toString()
        return label.split(' ').firstOrNull()?.take(10) ?: label.take(10)
    }

    // ------------------------------------------------------------ Schalten

    /** Schaltet direkt (ohne Activity). */
    fun performDirect(ctx: Context, type: ToggleType, widgetId: Int) {
        try {
            when (type) {
                ToggleType.FLASHLIGHT -> toggleTorch(ctx)
                ToggleType.ROTATION -> if (canWriteSettings(ctx)) {
                    val cr = ctx.contentResolver
                    val cur = Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0)
                    Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, if (cur == 1) 0 else 1)
                }
                ToggleType.SOUND -> {
                    val am = ctx.getSystemService(AudioManager::class.java) ?: return
                    am.ringerMode = when (am.ringerMode) {
                        AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
                        AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
                        else -> AudioManager.RINGER_MODE_NORMAL
                    }
                }
                ToggleType.BRIGHTNESS -> if (canWriteSettings(ctx)) cycleBrightness(ctx)
                ToggleType.KEYBOARD -> if (canWriteSecure(ctx)) switchKeyboard(ctx, widgetId)
                else -> Unit
            }
        } catch (e: Exception) {
            Toast.makeText(ctx, e.localizedMessage ?: e.toString(), Toast.LENGTH_SHORT).show()
        }
    }

    /** Schaltet aus einer Activity heraus (Fenster öffnen, Berechtigung anfragen). */
    fun performInActivity(activity: Activity, type: ToggleType, widgetId: Int) {
        fun open(intent: Intent) {
            try {
                activity.startActivity(intent)
            } catch (e: Exception) {
                activity.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
        when (type) {
            ToggleType.WIFI -> open(Intent(Settings.Panel.ACTION_WIFI))
            ToggleType.BLUETOOTH -> open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            ToggleType.INTERNET -> open(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
            ToggleType.LOCATION -> open(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            ToggleType.ROTATION, ToggleType.BRIGHTNESS ->
                if (canWriteSettings(activity)) {
                    performDirect(activity, type, widgetId)
                } else {
                    Toast.makeText(activity, R.string.toggle_need_write_settings, Toast.LENGTH_LONG).show()
                    open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + activity.packageName)))
                }
            ToggleType.SOUND ->
                if (canChangeRinger(activity)) {
                    performDirect(activity, type, widgetId)
                } else {
                    Toast.makeText(activity, R.string.toggle_need_dnd, Toast.LENGTH_LONG).show()
                    open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                }
            ToggleType.FLASHLIGHT, ToggleType.KEYBOARD -> performDirect(activity, type, widgetId)
        }
    }

    private fun toggleTorch(ctx: Context) {
        val cm = ctx.getSystemService(CameraManager::class.java) ?: return
        val id = cm.cameraIdList.firstOrNull { cid ->
            val c = cm.getCameraCharacteristics(cid)
            c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        } ?: cm.cameraIdList.firstOrNull { cid ->
            cm.getCameraCharacteristics(cid).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        if (id == null) {
            Toast.makeText(ctx, R.string.toggle_no_torch, Toast.LENGTH_SHORT).show()
            return
        }
        val on = !prefs(ctx).getBoolean("torch", false)
        cm.setTorchMode(id, on)
        prefs(ctx).edit().putBoolean("torch", on).apply()
    }

    private fun cycleBrightness(ctx: Context) {
        val cr = ctx.contentResolver
        val auto = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) ==
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        val cur = if (auto) 0 else prefs(ctx).getInt("bright_idx", 1).coerceIn(1, BRIGHTNESS_STEPS.size - 1)
        val next = (cur + 1) % BRIGHTNESS_STEPS.size
        if (next == 0) {
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
        } else {
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, (255 * BRIGHTNESS_STEPS[next]).roundToInt().coerceAtLeast(1))
        }
        prefs(ctx).edit().putInt("bright_idx", next).apply()
    }

    private fun switchKeyboard(ctx: Context, widgetId: Int) {
        val (a, b) = imePair(ctx, widgetId)
        if (a == null || b == null) {
            Toast.makeText(ctx, R.string.toggle_keyboard_setup, Toast.LENGTH_SHORT).show()
            return
        }
        val cr = ctx.contentResolver
        val cur = Settings.Secure.getString(cr, Settings.Secure.DEFAULT_INPUT_METHOD)
        Settings.Secure.putString(cr, Settings.Secure.DEFAULT_INPUT_METHOD, if (cur == a) b else a)
    }
}
