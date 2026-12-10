package com.binaryunit.aodled.service

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * Turns [OverlayService] on only while the screen is off. Banking apps refuse to run beside an enabled accessibility
 * service that didn't come from Google Play, and Play Integrity's app access risk counts only enabled ones: off while
 * the phone is in use, it isn't seen. Needs WRITE_SECURE_SETTINGS, granted once through Shizuku or adb; without it
 * nothing is switched and the service stays as the user set it, as before.
 */
class OverlaySwitch(private val context: Context) {
    private val ours = ComponentName(context, OverlayService::class.java).flattenToString()

    fun available(): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** False when it can't switch: no permission, or the write was refused. */
    fun set(on: Boolean): Boolean {
        if (!available()) return false
        val resolver = context.contentResolver
        val current = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        val next = withService(current, ours, on)
        return try {
            // ACCESSIBILITY_ENABLED is left alone: the system sets it from the services it binds
            if (next != current.orEmpty()) {
                Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, next)
            }
            true
        } catch (e: SecurityException) {
            false
        }
    }
}

/** [list], the colon-separated setting, with [service] added or removed; the other services keep their order. */
fun withService(list: String?, service: String, on: Boolean): String {
    val others = list.orEmpty().split(':').filter { it.isNotBlank() && expanded(it) != expanded(service) }
    return (if (on) others + service else others).joinToString(":")
}

/** "pkg/.Cls" written out as "pkg/pkg.Cls", the way ComponentName.unflattenFromString reads it. */
private fun expanded(component: String): String {
    val slash = component.indexOf('/')
    if (slash < 0 || component.getOrNull(slash + 1) != '.') return component
    val pkg = component.substring(0, slash)
    return "$pkg/$pkg${component.substring(slash + 1)}"
}
