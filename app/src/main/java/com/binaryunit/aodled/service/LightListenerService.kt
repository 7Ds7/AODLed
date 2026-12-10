package com.binaryunit.aodled.service

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.binaryunit.aodled.config.LightConfig
import com.binaryunit.aodled.config.Prefs
import com.binaryunit.aodled.config.SeenApps
import com.binaryunit.aodled.config.placementDiffers
import com.binaryunit.aodled.notify.NotifInfo
import com.binaryunit.aodled.notify.passesFilter
import com.binaryunit.aodled.notify.qualifies

// Long enough for the system to bind the overlay's service and put the cover up before the CPU sleeps
private const val SWITCH_WAKE_MS = 3000L

/**
 * Feeds qualifying notifications (Owner + Private Space + forwarded) into [AppState.tracker]. Always bound by the
 * system, so it also turns the overlay's accessibility service on and off with the screen ([OverlaySwitch]).
 */
class LightListenerService : NotificationListenerService() {
    private lateinit var colours: ColourResolver
    private lateinit var prefs: Prefs
    private lateinit var seen: SeenApps
    private lateinit var power: PowerManager
    private lateinit var overlay: OverlaySwitch
    private lateinit var switchWake: PowerManager.WakeLock
    private var cfg = LightConfig()

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // Here, not in the overlay: with the switch, its service is already off when the phone unlocks
            if (intent.action == Intent.ACTION_USER_PRESENT) {
                AppState.tracker.markSeen(System.currentTimeMillis())
                AppState.changed()
            }
            switchOverlay()
        }
    }

    // Notifications already showing light up or go dark as soon as DND or the app filter changes
    private val onPrefsChanged: () -> Unit = {
        val now = prefs.load()
        val changed = now.respectDnd != cfg.respectDnd || now.filterMode != cfg.filterMode ||
            now.allowList != cfg.allowList || now.ignoreList != cfg.ignoreList
        val enabledChanged = now.enabled != cfg.enabled
        if (now.placementDiffers(cfg)) AppState.placementPending = true
        cfg = now
        if (changed && rebuild(currentRanking)) AppState.changed()
        if (enabledChanged) switchOverlay()
    }

    override fun onCreate() {
        super.onCreate()
        colours = ColourResolver(this)
        prefs = Prefs(this)
        seen = SeenApps(this)
        power = getSystemService(PowerManager::class.java)
        overlay = OverlaySwitch(this)
        switchWake = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aodled:switch").apply { setReferenceCounted(false) }
        cfg = prefs.load()
        prefs.onChange(onPrefsChanged)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            // As in the overlay (#9): with Android Auto connected SCREEN_OFF/ON stop coming, the doze dream still does
            addAction(Intent.ACTION_DREAMING_STARTED)
            addAction(Intent.ACTION_DREAMING_STOPPED)
        }
        // Exported: USER_PRESENT comes from SystemUI, an app uid. Safe, all five actions are protected
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenReceiver, filter, RECEIVER_EXPORTED)
        else registerReceiver(screenReceiver, filter)
    }

    override fun onDestroy() {
        unregisterReceiver(screenReceiver)
        prefs.removeOnChange(onPrefsChanged)
        super.onDestroy()
    }

    override fun onListenerConnected() {
        AppState.rebuild = { rebuild(currentRanking) }
        rebuild(currentRanking)
        AppState.changed()
        switchOverlay()
    }

    /**
     * The overlay's service on while the screen is off and AODLed is enabled, off at screen-on. The service also turns
     * itself off as soon as it sees the screen on (OverlayService.evaluate), whichever comes first.
     */
    private fun switchOverlay() {
        if (!overlay.available()) return
        val on = cfg.enabled && !power.isInteractive
        if (on) switchWake.acquire(SWITCH_WAKE_MS)
        overlay.set(on)
    }

    override fun onListenerDisconnected() {
        AppState.rebuild = null
        requestRebind(ComponentName(this, LightListenerService::class.java))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        val info = toInfo(sbn, rankingMap)
        // Most traffic (progress bars, media, silent reposts) leaves the light as it is: don't wake the overlay
        val changed = if (info != null) AppState.tracker.posted(info) else AppState.tracker.removed(sbn.key)
        if (changed) AppState.changed()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap) {
        if (AppState.tracker.removed(sbn.key)) AppState.changed()
    }

    override fun onNotificationRankingUpdate(rankingMap: RankingMap) {
        if (rebuild(rankingMap)) AppState.changed()
    }

    private fun rebuild(rankingMap: RankingMap?): Boolean {
        // Throws if called while unbound; the next connect rebuilds anyway
        val active = try { activeNotifications } catch (e: SecurityException) { null } ?: return false
        return AppState.tracker.reset(active.mapNotNull { toInfo(it, rankingMap) })
    }

    private fun toInfo(sbn: StatusBarNotification, rankingMap: RankingMap?): NotifInfo? {
        val n = sbn.notification
        val ranking = Ranking()
        val ranked = rankingMap?.getRanking(sbn.key, ranking) == true
        val importance = if (ranked) ranking.importance else NotificationManager.IMPORTANCE_DEFAULT
        val suspended = ranked && ranking.isSuspended
        val dndBlocked = ranked && !ranking.matchesInterruptionFilter()
        if (!qualifies(n.flags, importance, suspended, dndBlocked, cfg.respectDnd, sbn.packageName, n.channelId ?: "", packageName)) return null
        if (sbn.packageName != packageName) {
            val own = sbn.user == Process.myUserHandle()
            // Recorded before filtering, so an app stays in the list after it's left out
            if (own || cfg.includeOtherProfiles) seen.record(sbn.packageName, own)
            if (!passesFilter(sbn.packageName, cfg)) return null
        }
        return NotifInfo(sbn.key, sbn.postTime, n.`when`, colours.colourFor(sbn))
    }
}
