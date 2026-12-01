package com.testsigma.smsforwarder

import android.content.Context

/** Settings stored in SharedPreferences; readable from the receiver without any UI running. */
object Config {
    private fun p(c: Context) = c.getSharedPreferences("config", Context.MODE_PRIVATE)

    fun enabled(c: Context) = p(c).getBoolean("enabled", true)
    fun webhookUrl(c: Context) = p(c).getString("webhookUrl", "") ?: ""
    fun authHeader(c: Context) = p(c).getString("authHeader", "") ?: ""
    fun forwardNumbers(c: Context) = p(c).getString("forwardNumbers", "") ?: ""
    fun senderFilter(c: Context) = p(c).getString("senderFilter", "") ?: ""
    fun textFilter(c: Context) = p(c).getString("textFilter", "") ?: ""

    fun count(c: Context, key: String) = p(c).getInt(key, 0)
    fun bump(c: Context, key: String) { p(c).edit().putInt(key, count(c, key) + 1).apply() }

    fun save(
        c: Context, enabled: Boolean, webhookUrl: String, authHeader: String,
        forwardNumbers: String, senderFilter: String, textFilter: String,
    ) {
        p(c).edit()
            .putBoolean("enabled", enabled)
            .putString("webhookUrl", webhookUrl.trim())
            .putString("authHeader", authHeader.trim())
            .putString("forwardNumbers", forwardNumbers.trim())
            .putString("senderFilter", senderFilter.trim())
            .putString("textFilter", textFilter.trim())
            .apply()
    }

    /** Empty filter matches everything. Sender filter: comma list, case-insensitive "contains". */
    fun matches(c: Context, sender: String, body: String): Boolean {
        val senders = senderFilter(c).split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (senders.isNotEmpty() && senders.none { sender.contains(it, ignoreCase = true) }) return false
        val text = textFilter(c)
        if (text.isNotEmpty()) {
            val ok = try {
                Regex(text, RegexOption.IGNORE_CASE).containsMatchIn(body)
            } catch (e: Exception) {
                body.contains(text, ignoreCase = true)
            }
            if (!ok) return false
        }
        return true
    }
}
