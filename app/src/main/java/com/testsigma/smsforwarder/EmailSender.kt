package com.testsigma.smsforwarder

import android.content.Context
import android.os.Build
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

/** Sends the SMS as an email through the user's own SMTP account (port 465 = SSL, otherwise STARTTLS). */
object EmailSender {
    fun send(c: Context, sender: String, body: String, time: Long) {
        val host = Config.smtpHost(c)
        val port = Config.smtpPort(c)
        val user = Config.smtpUser(c)
        val pass = Config.smtpPass(c)
        val props = Properties().apply {
            put("mail.smtp.host", host)
            put("mail.smtp.port", port)
            put("mail.smtp.auth", if (user.isNotEmpty()) "true" else "false")
            put("mail.smtp.connectiontimeout", "15000")
            put("mail.smtp.timeout", "20000")
            put("mail.smtp.writetimeout", "20000")
            if (port == "465") put("mail.smtp.ssl.enable", "true")
            else put("mail.smtp.starttls.enable", "true")
            put("mail.smtp.ssl.checkserveridentity", "true")
        }
        val session = if (user.isNotEmpty()) Session.getInstance(props, object : Authenticator() {
            override fun getPasswordAuthentication() = PasswordAuthentication(user, pass)
        }) else Session.getInstance(props)

        val from = if (user.contains("@")) user else Config.emailTo(c).split(",").first().trim()
        val msg = MimeMessage(session).apply {
            setFrom(InternetAddress(from, "SMS Forwarder"))
            setRecipients(Message.RecipientType.TO, InternetAddress.parse(Config.emailTo(c)))
            subject = "[SMS Forward] From $sender"
            setText("From: $sender\nReceived: ${DateFormat.getDateTimeInstance().format(Date(time))}\nDevice: ${Build.MODEL}\n\n$body", "UTF-8")
        }
        Transport.send(msg)
    }
}
