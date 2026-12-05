package com.testsigma.smsforwarder

import android.content.Context
import android.os.Build
import android.telephony.SmsManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.DateFormat
import java.util.Date
import java.util.Properties
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage

/** Delivery failure with a plain-language reason, a technical log, and whether a retry could help. */
class SendException(val friendly: String, val technical: String, val transient: Boolean) : Exception(technical)

object Senders {
    fun send(c: Context, d: Dest, sender: String, body: String, time: Long): String = when (d.type) {
        Type.EMAIL -> email(c, d, sender, body, time)
        Type.PHONE -> phone(c, d, sender, body, time)
        else -> webhook(c, d, sender, body, time)
    }

    private fun stamp(c: Context, time: Long) = DateFormat.getDateTimeInstance().format(Date(time))

    private fun text(c: Context, sender: String, body: String, time: Long): String = buildString {
        if (Config.includeSender(c)) append("From: $sender\n")
        if (Config.includeTime(c)) append("Received: ${stamp(c, time)}\n")
        if (isNotEmpty()) append("\n")
        append(body)
    }

    private fun email(c: Context, d: Dest, sender: String, body: String, time: Long): String {
        val host = Config.smtpHost(c)
        if (host.isEmpty()) throw SendException("Set up your email account in Settings first, then retry.", "SMTP not configured", false)
        val port = Config.smtpPort(c); val user = Config.smtpUser(c); val pass = Secrets.get(c, "smtp_pass")
        val props = Properties().apply {
            put("mail.smtp.host", host); put("mail.smtp.port", port)
            put("mail.smtp.auth", if (user.isNotEmpty()) "true" else "false")
            put("mail.smtp.connectiontimeout", "15000"); put("mail.smtp.timeout", "20000"); put("mail.smtp.writetimeout", "20000")
            if (port == "465") put("mail.smtp.ssl.enable", "true") else put("mail.smtp.starttls.enable", "true")
            put("mail.smtp.ssl.checkserveridentity", "true")
        }
        val session = if (user.isNotEmpty()) Session.getInstance(props, object : Authenticator() {
            override fun getPasswordAuthentication() = PasswordAuthentication(user, pass)
        }) else Session.getInstance(props)
        try {
            val prefix = d.extra.optString("subjectPrefix", "[SMS Forward]").trim()
            val msg = MimeMessage(session).apply {
                setFrom(InternetAddress(if (user.contains("@")) user else d.target, "Sigma SMSRouter"))
                setRecipients(Message.RecipientType.TO, InternetAddress.parse(d.target))
                subject = listOf(prefix, if (Config.includeSender(c)) "From $sender" else "New SMS").filter { it.isNotEmpty() }.joinToString(" ")
                setText(text(c, sender, body, time), "UTF-8")
            }
            Transport.send(msg)
            return "SMTP 250 OK | $host:$port | to ${d.target}"
        } catch (e: javax.mail.AuthenticationFailedException) {
            throw SendException("Your email login was rejected. Check the username and app password in Settings.", "SMTP auth failed: ${e.message}", false)
        } catch (e: javax.mail.SendFailedException) {
            throw SendException("The email address looks invalid or was refused by the mail server.", "SendFailed: ${e.message}", false)
        } catch (e: Exception) {
            throw SendException("We could not reach your mail server. Your message is safe and you can retry now.", "${e.javaClass.simpleName}: ${e.message}", true)
        }
    }

    private fun phone(c: Context, d: Dest, sender: String, body: String, time: Long): String {
        try {
            val sm = if (Build.VERSION.SDK_INT >= 31) c.getSystemService(SmsManager::class.java)
            else @Suppress("DEPRECATION") SmsManager.getDefault()
            val msg = buildString {
                if (Config.includeSender(c)) append("From $sender")
                if (Config.includeTime(c)) append(if (isEmpty()) stamp(c, time) else " (${stamp(c, time)})")
                if (isNotEmpty()) append(": ")
                append(body)
            }
            sm.sendMultipartTextMessage(d.target, null, sm.divideMessage(msg), null, null)
            return "SMS submitted to carrier | to ${d.target}"
        } catch (e: SecurityException) {
            throw SendException("Allow SMS sending in Settings to forward to a phone number.", "SEND_SMS denied", false)
        } catch (e: Exception) {
            throw SendException("The text could not be sent to ${d.target}.", "${e.javaClass.simpleName}: ${e.message}", false)
        }
    }

    private fun jsonEsc(s: String) = JSONObject.quote(s).let { it.substring(1, it.length - 1) }

    private fun webhook(c: Context, d: Dest, sender: String, body: String, time: Long): String {
        val method = d.extra.optString("method", "POST")
        val ct = d.extra.optString("contentType", "application/json")
        val auth = d.extra.optString("authType", "None")
        val secret = Secrets.get(c, d.extra.optString("secretKey", "dest_${d.id}"))
        val tpl = d.extra.optString("payloadTemplate", "").ifBlank {
            "{\n  \"sender\": \"{{sender}}\",\n  \"message\": \"{{message}}\",\n  \"timestamp\": \"{{timestamp}}\"\n}"
        }
        fun fill(f: (String) -> String) = tpl.replace("{{sender}}", f(sender)).replace("{{message}}", f(body)).replace("{{timestamp}}", f(time.toString()))
        val payload = when {
            ct.contains("json") -> fill(::jsonEsc)
            ct.contains("urlencoded") -> "sender=${URLEncoder.encode(sender, "UTF-8")}&message=${URLEncoder.encode(body, "UTF-8")}&timestamp=$time"
            else -> fill { it }
        }
        var url = d.target
        if (method == "GET") url += (if ('?' in url) "&" else "?") +
            "sender=${URLEncoder.encode(sender, "UTF-8")}&message=${URLEncoder.encode(body, "UTF-8")}&timestamp=$time"
        val conn = try { URL(url).openConnection() as HttpURLConnection } catch (e: Exception) {
            throw SendException("That webhook address is not valid.", "Bad URL: ${e.message}", false) }
        try {
            conn.requestMethod = method; conn.connectTimeout = 15000; conn.readTimeout = 15000
            if (method == "POST") conn.setRequestProperty("Content-Type", "$ct; charset=utf-8")
            when (auth) {
                "Bearer Token" -> if (secret.isNotEmpty()) conn.setRequestProperty("Authorization", "Bearer $secret")
                "API Key" -> if (secret.isNotEmpty()) conn.setRequestProperty("X-API-Key", secret)
            }
            d.extra.optString("customHeaders", "").split(";", "\n").map { it.trim() }.filter { ':' in it }.forEach {
                conn.setRequestProperty(it.substringBefore(":").trim(), it.substringAfter(":").trim()) }
            if (method == "POST") { conn.doOutput = true; conn.outputStream.use { it.write(payload.toByteArray()) } }
            val code = conn.responseCode
            val log = "HTTP $code | $method ${d.target}"
            if (code in 200..299) return log
            val transient = code >= 500 || code == 429 || code == 408
            val friendly = when {
                code == 401 || code == 403 -> "Your webhook rejected the credentials (HTTP $code). Check the token or API key."
                code == 404 -> "Your webhook address was not found (HTTP 404). Check the URL."
                transient -> "Your server had a problem (HTTP $code). Your message is safe and you can retry."
                else -> "Your webhook did not accept the message (HTTP $code)."
            }
            throw SendException(friendly, log, transient)
        } catch (e: SendException) { throw e
        } catch (e: java.net.SocketTimeoutException) {
            throw SendException("We could not reach your webhook because the server timed out. Your message is safe and you can retry forwarding now.", "Timeout: ${e.message}", true)
        } catch (e: Exception) {
            throw SendException("We could not reach your webhook. Check the address and your internet connection.", "${e.javaClass.simpleName}: ${e.message}", true)
        } finally { conn.disconnect() }
    }
}
