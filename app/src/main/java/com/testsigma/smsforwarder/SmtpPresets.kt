package com.testsigma.smsforwarder

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Ready-made mail provider settings so users only enter an address and an app password. */
object SmtpPresets {
    class Preset(val name: String, val host: String, val port: String, val help: String, val appPasswordUrl: String?)

    val all = listOf(
        Preset("Gmail", "smtp.gmail.com", "465",
            "Use a Google App Password (needs 2-step verification on). Your normal Gmail password will not work.",
            "https://myaccount.google.com/apppasswords"),
        Preset("Outlook / Office 365", "smtp.office365.com", "587",
            "Use your full email address. If sign-in is refused, your admin may need to allow SMTP AUTH, or you may need an app password.",
            "https://support.microsoft.com/account-billing/manage-app-passwords-for-two-step-verification-d6dc8c6d-4bf7-4851-ad95-6d07799387e9"),
        Preset("Yahoo Mail", "smtp.mail.yahoo.com", "465",
            "Yahoo requires an app password for third-party apps.",
            "https://help.yahoo.com/kb/SLN15241.html"),
        Preset("Zoho Mail", "smtp.zoho.com", "465",
            "Use your full Zoho address. With two-factor on, create an application-specific password.",
            "https://www.zoho.com/mail/help/adminconsole/two-factor-authentication.html"),
        Preset("Other provider", "", "465",
            "Ask your email provider or IT team for the SMTP server and port. Port 465 uses SSL, port 587 uses STARTTLS.",
            null),
    )

    val names get() = all.map { it.name }

    /** Which preset matches the saved host; falls back to Other. */
    fun indexFor(host: String): Int {
        val i = all.indexOfFirst { it.host.isNotEmpty() && it.host.equals(host.trim(), ignoreCase = true) }
        return if (i >= 0) i else all.lastIndex
    }

    fun openHelp(c: Context, p: Preset) {
        val url = p.appPasswordUrl ?: return
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
