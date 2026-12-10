package com.binaryunit.aodled.shizuku

import android.content.Context
import kotlin.system.exitProcess

/**
 * Shizuku's user service: runs in a process Shizuku starts as the shell user, which may grant development
 * permissions such as WRITE_SECURE_SETTINGS. Shizuku creates it by name (kept in proguard-rules.pro).
 */
class GrantService() : IGrantService.Stub() {
    // Shizuku uses this constructor when there is one
    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : this()

    // pm grant without --user means user 0, wrong for an app in a secondary user or profile
    override fun grant(packageName: String, permission: String, userId: Int): String? {
        val process = ProcessBuilder("pm", "grant", "--user", userId.toString(), packageName, permission)
            .redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        val code = process.waitFor()
        return if (code == 0) null else output.ifEmpty { "pm exited with $code" }
    }

    override fun destroy() {
        exitProcess(0)
    }
}
