package com.testsigma.smsforwarder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/**
 * Registered in the manifest, so Android starts this for every incoming SMS whether the app
 * is open, in the background or not running. It does almost nothing itself: it hands the
 * message to WorkManager, which survives the receiver's ~10s lifetime, Doze and process death,
 * and retries if the network is down.
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        if (!Config.enabled(context)) return

        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (parts.isEmpty()) return

        // Multipart SMS arrive as several PDUs from the same sender: join them into one message.
        val sender = parts[0].originatingAddress ?: "unknown"
        val body = parts.joinToString("") { it.messageBody ?: "" }
        val time = parts[0].timestampMillis

        Config.bump(context, "received")
        EventLog.add(context, "Received from $sender: ${body.take(60)}")
        if (!Config.matches(context, sender, body)) {
            EventLog.add(context, "Skipped (does not match your filters)")
            return
        }

        val request = OneTimeWorkRequestBuilder<ForwardWorker>()
            .setInputData(workDataOf("sender" to sender, "body" to body, "time" to time))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }
}
