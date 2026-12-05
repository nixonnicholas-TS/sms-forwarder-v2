package com.testsigma.smsforwarder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat

/** Optional "Always-on" mode: a quiet foreground service that keeps the app process alive. */
class KeepAliveService : Service() {
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("always_on", "Always-on", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n: Notification = NotificationCompat.Builder(this, "always_on").setSmallIcon(R.drawable.ic_logo)
            .setContentTitle("Sigma SMSRouter is ready").setContentText("Forwarding is active.")
            .setOngoing(true).setSilent(true).setPriority(NotificationCompat.PRIORITY_MIN).setContentIntent(open).build()
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(2, n)
        } catch (e: Exception) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    companion object {
        fun sync(c: Context) {
            val i = Intent(c, KeepAliveService::class.java)
            try {
                if (Config.alwaysOn(c) && Config.enabled(c)) c.startForegroundService(i) else c.stopService(i)
            } catch (_: Exception) {}
        }
    }
}

/** Restarts Always-on after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) KeepAliveService.sync(context)
    }
}

object DeviceState {
    /** Short text describing the phone's state, shown in Message Details. */
    fun describe(c: Context): String {
        val pm = c.getSystemService(PowerManager::class.java)
        val parts = mutableListOf(if (pm.isInteractive) "screen on" else "screen off")
        if (pm.isDeviceIdleMode) parts += "Doze"
        val km = c.getSystemService(android.app.KeyguardManager::class.java)
        if (km.isKeyguardLocked) parts += "locked"
        if (Config.alwaysOn(c)) parts += "always-on"
        return "Received while: " + parts.joinToString(", ")
    }
    @Suppress("DEPRECATION")
    fun wake(c: Context, tag: String, ms: Long): PowerManager.WakeLock =
        c.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "smsrelay:$tag").apply { acquire(ms) }
}
