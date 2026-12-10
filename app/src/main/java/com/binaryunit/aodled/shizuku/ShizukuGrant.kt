package com.binaryunit.aodled.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import rikka.shizuku.Shizuku

/**
 * Grants this app a permission through Shizuku, once: a granted development permission survives reboots and
 * updates, so Shizuku isn't needed afterwards (on a phone without root it stops at every reboot anyway).
 * One request at a time; each ends with exactly one call of its callback, at the latest after [TIMEOUT_MS].
 */
object ShizukuGrant {
    enum class Result { GRANTED, NOT_RUNNING, TOO_OLD, DENIED, FAILED, BUSY }

    private const val REQUEST_CODE = 1
    // Bumped with the AIDL, so Shizuku starts the new service code instead of reusing an old one
    private const val SERVICE_VERSION = 2
    // Shizuku drops a user service that hasn't started within 30 s without telling the app; its permission dialog
    // can be left open without an answer
    private const val TIMEOUT_MS = 35_000L
    // Android's uids per user (UserHandle.PER_USER_RANGE); the user id itself isn't public API
    private const val PER_USER_RANGE = 100_000

    private val main = Handler(Looper.getMainLooper())
    private var current: Request? = null

    /** This app's user, for pm grant --user. */
    fun userId(): Int = Process.myUid() / PER_USER_RANGE

    /** Asks for Shizuku's permission first if needed; [done] runs on the main thread, with pm's output on failure. */
    fun grant(context: Context, permission: String, done: (Result, String?) -> Unit) {
        if (current != null) return done(Result.BUSY, null)
        // The application context: a request can outlive the screen that started it
        val request = Request(context.applicationContext, permission, done)
        current = request
        request.start()
    }

    private class Request(val context: Context, val permission: String, val done: (Result, String?) -> Unit) {
        private var finished = false
        private var connection: ServiceConnection? = null
        private val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, GrantService::class.java.name))
            .daemon(false)
            .processNameSuffix("grant")
            .version(SERVICE_VERSION)
        private val listener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                if (requestCode != REQUEST_CODE) return
                if (grantResult != PackageManager.PERMISSION_GRANTED) return finish(Result.DENIED, null)
                guarded { bind() }
            }
        }
        private val timeout = Runnable { finish(Result.FAILED, "Shizuku didn't answer") }

        fun start() = guarded {
            if (!Shizuku.pingBinder()) return@guarded finish(Result.NOT_RUNNING, null)
            // User services came with Shizuku 11
            if (Shizuku.isPreV11()) return@guarded finish(Result.TOO_OLD, null)
            main.postDelayed(timeout, TIMEOUT_MS)
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) return@guarded bind()
            Shizuku.addRequestPermissionResultListener(listener, main)
            Shizuku.requestPermission(REQUEST_CODE)
        }

        private fun bind() {
            val conn = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                    val service = binder?.takeIf { it.pingBinder() }?.let { IGrantService.Stub.asInterface(it) }
                    // pm takes a moment: off the main thread
                    Thread {
                        val error = try {
                            if (service == null) "Shizuku didn't start the service"
                            else service.grant(context.packageName, permission, userId())
                        } catch (e: Exception) {
                            e.toString()
                        }
                        main.post {
                            val granted = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
                            finish(if (granted) Result.GRANTED else Result.FAILED, error)
                        }
                    }.start()
                }

                override fun onServiceDisconnected(name: ComponentName?) {}
            }
            connection = conn
            Shizuku.bindUserService(args, conn)
        }

        /** Exactly once: cleans up after itself and frees the slot for the next request. Main thread. */
        private fun finish(result: Result, error: String?) {
            if (finished) return
            finished = true
            main.removeCallbacks(timeout)
            try {
                Shizuku.removeRequestPermissionResultListener(listener)
                connection?.let { Shizuku.unbindUserService(args, it, true) }
            } catch (e: Exception) {
                // Server gone: nothing left to clean up there
            }
            current = null
            done(result, error)
        }

        // Shizuku's calls throw when its server dies between them
        private fun guarded(block: () -> Unit) {
            try {
                block()
            } catch (e: Exception) {
                finish(Result.FAILED, e.toString())
            }
        }
    }
}
