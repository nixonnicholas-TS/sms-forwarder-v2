package com.testsigma.smsforwarder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/** Declared in the manifest, so Android starts it for every SMS even when the app is closed. */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        if (!Config.enabled(context)) return
        val wl = DeviceState.wake(context, "receive", 60_000)
        val state = DeviceState.describe(context)
        try {
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (parts.isEmpty()) return
        val sender = parts[0].originatingAddress ?: "unknown"
        val body = parts.joinToString("") { it.messageBody ?: "" }
        val db = Db.get(context)
        val msgId = db.addMessage(sender, body, System.currentTimeMillis())
        // Deliveries are saved first, so nothing is lost if the process dies before the jobs run.
        val ids = RuleEngine.destinationsFor(context, sender, body).map { dest -> db.addDelivery(msgId, dest).also { id -> db.updateDelivery(id, St.PENDING, 0, "", state, 0) } }
        ids.forEach { DeliveryWorker.enqueue(context, it) }
        Db.changed()
        } finally { if (wl.isHeld) wl.release() }
    }
}
