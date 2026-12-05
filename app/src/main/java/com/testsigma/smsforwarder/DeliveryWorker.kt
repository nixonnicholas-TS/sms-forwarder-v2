package com.testsigma.smsforwarder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import java.util.concurrent.TimeUnit

/** Sends one message to one destination. Updates the delivery row so the UI shows live status. */
class DeliveryWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        val wl = DeviceState.wake(applicationContext, "deliver", 5 * 60_000L)
        try { return run() } finally { if (wl.isHeld) wl.release() }
    }

    private fun run(): Result {
        val c = applicationContext
        val db = Db.get(c)
        val id = inputData.getLong("deliveryId", -1)
        val del = db.delivery(id) ?: return Result.success()
        if (del.status == St.DELIVERED) return Result.success()
        val msg = db.message(del.messageId) ?: return Result.success()
        val dest = db.destination(del.destId)
        if (dest == null) {
            db.updateDelivery(id, St.FAILED, del.attempts, "This destination was removed.", "Destination deleted", 0)
            return Result.success()
        }
        val note = del.technicalLog.split(" | ").firstOrNull()?.takeIf { it.startsWith("Received while") }?.let { "$it | " } ?: ""
        val attempt = del.attempts + 1
        return try {
            val log = Senders.send(c, dest, msg.sender, msg.body, msg.receivedAt)
            db.updateDelivery(id, St.DELIVERED, attempt, "", note + log, System.currentTimeMillis())
            Result.success()
        } catch (e: SendException) {
            if (e.transient && runAttemptCount < 5) {
                db.updateDelivery(id, St.PENDING, attempt, e.friendly, "$note${e.technical} | attempt $attempt, retrying", 0)
                Result.retry()
            } else {
                db.updateDelivery(id, St.FAILED, attempt, e.friendly, "$note${e.technical} | attempts: $attempt", System.currentTimeMillis())
                notifyFailure(c, msg.sender, dest.label)
                Result.success()
            }
        } catch (e: Exception) {
            db.updateDelivery(id, St.FAILED, attempt, "Something unexpected went wrong.", "$note${e.javaClass.simpleName}: ${e.message}", System.currentTimeMillis())
            Result.success()
        }
    }

    private fun notifyFailure(c: Context, sender: String, label: String) {
        if (!Config.notifyOnFail(c)) return
        try {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("failures", "Forwarding failures", NotificationManager.IMPORTANCE_DEFAULT))
            val n = NotificationCompat.Builder(c, "failures").setSmallIcon(R.drawable.ic_logo)
                .setContentTitle("Forwarding failed").setContentText("SMS from $sender could not be sent to $label")
                .setAutoCancel(true).build()
            nm.notify((System.currentTimeMillis() % 100000).toInt(), n)
        } catch (_: Exception) {}
    }

    override fun getForegroundInfo(): ForegroundInfo {
        val c = applicationContext
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("forwarding", "SMS forwarding", NotificationManager.IMPORTANCE_LOW))
        val n = NotificationCompat.Builder(c, "forwarding").setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Forwarding SMS").setOngoing(true).build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else ForegroundInfo(1, n)
    }

    companion object {
        fun enqueue(c: Context, deliveryId: Long) {
            val req = OneTimeWorkRequestBuilder<DeliveryWorker>()
                .setInputData(workDataOf("deliveryId" to deliveryId))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).build()
            WorkManager.getInstance(c).enqueueUniqueWork("delivery_$deliveryId", ExistingWorkPolicy.REPLACE, req)
        }

        /** Used by the Retry button. */
        fun retry(c: Context, deliveryId: Long) {
            val db = Db.get(c); val d = db.delivery(deliveryId) ?: return
            db.updateDelivery(deliveryId, St.PENDING, 0, "", "Manual retry requested", 0)
            enqueue(c, deliveryId)
        }

        /** Sends a sample message right now (on the calling thread). Returns (ok, text). */
        fun test(c: Context, d: Dest): Pair<Boolean, String> = try {
            val log = Senders.send(c, d, "TEST", "Test message from Sigma SMSRouter", System.currentTimeMillis())
            true to "Test succeeded. $log"
        } catch (e: SendException) { false to e.friendly } catch (e: Exception) { false to "Test failed: ${e.message}" }
    }
}

class PurgeWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val days = Config.retentionDays(applicationContext)
        if (days > 0) Db.get(applicationContext).purgeOlderThan(System.currentTimeMillis() - days * 86_400_000L)
        return Result.success()
    }
}
