package com.testsigma.smsforwarder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.telephony.SmsManager
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ForwardWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        val sender = inputData.getString("sender") ?: "unknown"
        val body = inputData.getString("body") ?: ""
        val time = inputData.getLong("time", System.currentTimeMillis())
        val c = applicationContext
        var transientFailure = false

        val id = id.toString()
        var delivered = false

        val url = Config.webhookUrl(c)
        if (url.isNotEmpty() && Config.firstTime(c, "wh", id)) {
            try {
                val code = postWebhook(url, Config.authHeader(c), sender, body, time)
                if (code in 200..299) {
                    EventLog.add(c, "Sent to webhook \u2713 (HTTP $code)")
                    Config.markDone(c, "wh", id); delivered = true
                } else {
                    EventLog.add(c, "Webhook rejected it (HTTP $code)")
                    if (code >= 500 || code == 429 || code == 408) transientFailure = true
                }
            } catch (e: Exception) {
                EventLog.add(c, "Could not reach webhook, will retry: ${e.message}")
                transientFailure = true
            }
        }

        if (Config.emailReady(c) && Config.firstTime(c, "mail", id)) {
            try {
                EmailSender.send(c, sender, body, time)
                EventLog.add(c, "Emailed ${Config.emailTo(c)} \u2713")
                Config.markDone(c, "mail", id); delivered = true
            } catch (e: javax.mail.AuthenticationFailedException) {
                EventLog.add(c, "Email login failed. Check the username and app password.")
            } catch (e: Exception) {
                EventLog.add(c, "Could not send email, will retry: ${e.message?.take(80)}")
                transientFailure = true
            }
        }

        // SMS forwarding is only attempted on the first run so a retry never re-sends texts.
        if (runAttemptCount == 0) {
            val numbers = Config.forwardNumbers(c).split(",").map { it.trim() }.filter { it.isNotEmpty() }
            for (n in numbers) {
                try {
                    sendSms(c, n, "From $sender: $body")
                    EventLog.add(c, "Texted $n \u2713")
                    delivered = true
                } catch (e: Exception) {
                    EventLog.add(c, "Could not text $n: ${e.message}")
                }
            }
        }

        if (delivered && Config.firstTime(c, "count", id)) {
            Config.markDone(c, "count", id); Config.bump(c, "forwarded")
        }

        return if (transientFailure && runAttemptCount < 5) Result.retry() else Result.success()
    }

    private fun sendSms(c: Context, to: String, text: String) {
        val sm = if (Build.VERSION.SDK_INT >= 31) c.getSystemService(SmsManager::class.java)
        else @Suppress("DEPRECATION") SmsManager.getDefault()
        sm.sendMultipartTextMessage(to, null, sm.divideMessage(text), null, null)
    }

    override fun getForegroundInfo(): ForegroundInfo {
        val c = applicationContext
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("forwarding", "SMS forwarding", NotificationManager.IMPORTANCE_LOW)
        )
        val n = NotificationCompat.Builder(c, "forwarding")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Forwarding SMS")
            .setOngoing(true)
            .build()
        return if (Build.VERSION.SDK_INT >= 29)
            ForegroundInfo(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(1, n)
    }

    companion object {
        /** POSTs {sender, body, timestamp, device} as JSON. Returns the HTTP status code. */
        fun postWebhook(url: String, auth: String, sender: String, body: String, time: Long): Int {
            val json = JSONObject()
                .put("sender", sender)
                .put("body", body)
                .put("timestamp", time)
                .put("device", Build.MODEL)
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 15000
                conn.readTimeout = 15000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                if (auth.isNotEmpty()) {
                    // "Header-Name: value" or a bare token (sent as Bearer)
                    val i = auth.indexOf(':')
                    if (i > 0) conn.setRequestProperty(auth.substring(0, i).trim(), auth.substring(i + 1).trim())
                    else conn.setRequestProperty("Authorization", "Bearer $auth")
                }
                conn.outputStream.use { it.write(json.toString().toByteArray()) }
                return conn.responseCode
            } finally {
                conn.disconnect()
            }
        }
    }
}
