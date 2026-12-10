package com.binaryunit.aodled.platform

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings

/**
 * Android dims the always-on display, and the light drawn over it with it. SystemUI's always_on_display_constants
 * override lifts that for the whole always-on display (what the README does with adb). The value found before
 * is kept and put back when turned off. Needs WRITE_SECURE_SETTINGS, like the overlay switch.
 */
class AodBrightness(context: Context) {
    private val resolver = context.contentResolver
    // Its own file, outside backups: the old value belongs to this phone
    private val backup = context.getSharedPreferences("aod_brightness", Context.MODE_PRIVATE)

    fun isBright(): Boolean = read() == BRIGHT

    /** False when the setting can't be written. */
    @SuppressLint("ApplySharedPref") // see the commit below
    fun set(on: Boolean): Boolean = try {
        val current = read()
        if (on && current != BRIGHT) {
            // commit, not apply: the old value must be safe before it's overwritten
            backup.edit().putString(KEY_BACKUP, current).commit()
            Settings.Global.putString(resolver, KEY, BRIGHT)
        } else if (!on && current == BRIGHT) {
            // No backup (data cleared): null, the system default
            Settings.Global.putString(resolver, KEY, backup.getString(KEY_BACKUP, null))
            backup.edit().clear().apply()
        }
        true
    } catch (e: SecurityException) {
        false
    }

    private fun read(): String? = Settings.Global.getString(resolver, KEY)

    private companion object {
        const val KEY = "always_on_display_constants"
        const val BRIGHT = "screen_brightness_array=-1:255:255:255:255,dimming_scrim_array=-1:0:0:0:0"
        const val KEY_BACKUP = "constants_before"
    }
}
