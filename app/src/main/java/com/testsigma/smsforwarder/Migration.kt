package com.testsigma.smsforwarder

import android.content.Context
import org.json.JSONObject

/** Converts v2 settings (one webhook, numbers, SMTP, filters) into destinations and one rule. */
object Migration {
    fun run(c: Context) {
        val flag = c.getSharedPreferences("nex", Context.MODE_PRIVATE)
        if (flag.getBoolean("migrated", false)) return
        flag.edit().putBoolean("migrated", true).apply()
        val old = c.getSharedPreferences("config", Context.MODE_PRIVATE)
        if (!old.contains("webhookUrl") && !old.contains("forwardNumbers") && !old.contains("emailTo")) return
        val db = Db.get(c)
        val ids = mutableListOf<Long>()
        old.getString("webhookUrl", "")?.takeIf { it.isNotEmpty() }?.let { url ->
            val auth = old.getString("authHeader", "") ?: ""
            val extra = JSONObject().put("method", "POST").put("contentType", "application/json")
            val label = "Webhook"
            if (auth.isNotEmpty()) {
                if (':' in auth) extra.put("authType", "None").put("customHeaders", auth)
                else extra.put("authType", "Bearer Token")
            } else extra.put("authType", "None")
            val id = db.saveDestination(Dest(0, Type.WEBHOOK, label, true, "", url, extra))
            if (auth.isNotEmpty() && ':' !in auth) Secrets.put(c, "dest_$id", auth)
            ids += id
        }
        old.getString("forwardNumbers", "")?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.forEach { n ->
            ids += db.saveDestination(Dest(0, Type.PHONE, "Phone $n", true, "", n, JSONObject().put("countryCode", "")))
        }
        old.getString("emailTo", "")?.takeIf { it.isNotEmpty() }?.let { to ->
            Config.saveSmtp(c, old.getString("smtpHost", "") ?: "", old.getString("smtpPort", "465") ?: "465", old.getString("smtpUser", "") ?: "")
            Secrets.put(c, "smtp_pass", old.getString("smtpPass", "") ?: "")
            ids += db.saveDestination(Dest(0, Type.EMAIL, "Email", true, "", to, JSONObject().put("subjectPrefix", "[SMS Forward]")))
        }
        if (ids.isEmpty()) return
        val senders = old.getString("senderFilter", "") ?: ""
        val text = old.getString("textFilter", "") ?: ""
        val triggers = buildSet { if (senders.isNotEmpty()) add("sender"); if (text.isNotEmpty()) add("keyword") }
        db.saveRule(Rule(0, if (triggers.isEmpty()) "Forward All SMS" else "Migrated rule", triggers.isEmpty(), triggers, senders, text, true, ids))
        Config.setEnabled(c, old.getBoolean("enabled", true))
        Config.setSetupDone(c)
    }
}
