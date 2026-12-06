package com.permguard.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.permguard.R
import com.permguard.data.AppRepository
import com.permguard.data.Prefs
import com.permguard.shizuku.ShizukuManager
import com.permguard.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Watches which app is on screen (via Usage Access) and:
 *  - when you leave a guarded app, waits the grace period, then turns its permissions off;
 *  - when you open it again, optionally gives them back.
 */
class GuardService : Service() {

    companion object {
        private const val CHANNEL = "guard"
        private const val NOTIF_ID = 1
        private const val TAG = "GuardService"

        /** Screens that appear on top of an app without really "leaving" it. */
        private val TRANSIENT = setOf(
            "com.android.systemui", "android", "com.android.intentresolver",
            "com.google.android.permissioncontroller", "com.android.permissioncontroller",
            "com.google.android.packageinstaller", "com.android.packageinstaller",
        )

        fun start(ctx: Context) =
            ContextCompat.startForegroundService(ctx, Intent(ctx, GuardService::class.java))

        fun stop(ctx: Context) = ctx.stopService(Intent(ctx, GuardService::class.java))
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var current: String? = null
    private val pending = HashMap<String, Long>()   // package -> time it was left
    private var lastEventTs = 0L
    private var lastNotifText = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Guard status", NotificationManager.IMPORTANCE_LOW)
        )
        ServiceCompat.startForeground(
            this, NOTIF_ID, buildNotification("Starting…"),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
        lastEventTs = System.currentTimeMillis()
        scope.launch {
            while (isActive) {
                try {
                    tick()
                } catch (t: Throwable) {
                    Log.w(TAG, "tick failed", t)
                }
                delay(700)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Prefs.autoLock) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        val usm = getSystemService(UsageStatsManager::class.java)
        // Query with a small overlap: events can be recorded slightly late.
        val events = usm.queryEvents(lastEventTs - 3_000, now)
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.timeStamp <= lastEventTs) continue
            lastEventTs = e.timeStamp
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED ->
                    if (e.packageName !in TRANSIENT) switchTo(e.packageName, e.timeStamp)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE ->
                    if (Prefs.lockOnScreenOff) switchTo(null, e.timeStamp)
            }
        }

        val grace = Prefs.graceSeconds * 1000L
        if (ShizukuManager.isReady) {
            val due = pending.filter { (pkg, left) -> pkg != current && now - left >= grace }.keys
            for (pkg in due) {
                pending.remove(pkg)
                if (AppRepository.isGuarded(this, pkg)) PermissionController.lock(this, pkg, "app closed")
            }
        }
        updateNotification()
    }

    private fun switchTo(pkg: String?, ts: Long) {
        if (pkg == current) return
        val old = current
        current = pkg
        if (old != null && AppRepository.isGuarded(this, old)) pending[old] = ts
        if (pkg != null) {
            pending.remove(pkg)
            if (Prefs.restoreOnOpen && ShizukuManager.isReady && Prefs.revoked(pkg).isNotEmpty()) {
                PermissionController.restore(this, pkg, "app opened")
            }
        }
    }

    private fun updateNotification() {
        val text = when (ShizukuManager.status.value) {
            ShizukuManager.Status.READY ->
                "Guarding · ${Prefs.lockedPackages().size} apps locked" +
                    if (pending.isNotEmpty()) " · ${pending.size} waiting" else ""
            ShizukuManager.Status.NO_PERMISSION -> "Allow Permission Guard in Shizuku"
            ShizukuManager.Status.CONNECTING -> "Connecting to Shizuku…"
            else -> "Paused: Shizuku is not running. Open Shizuku and start it."
        }
        if (text == lastNotifText) return
        lastNotifText = text
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_guard)
            .setContentTitle("Permission Guard")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }
}
