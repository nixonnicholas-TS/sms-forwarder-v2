package com.testsigma.smsforwarder

import android.content.Context

object RuleEngine {
    private val bankSenders = listOf("BK", "BANK", "HDFC", "ICICI", "SBI", "AXIS", "KOTAK", "PNB", "UPI", "PAYTM")
    private val bankWords = Regex("debited|credited|a/c|acct|account|upi|txn|transaction|neft|imps|\\bINR\\b|\\bRs\\.?", RegexOption.IGNORE_CASE)

    private fun tokens(s: String) = s.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    fun matches(r: Rule, sender: String, body: String): Boolean {
        if (!r.active) return false
        if (r.all) return true
        if (r.triggers.isEmpty()) return false
        if ("sender" in r.triggers) {
            val t = tokens(r.senderFilter)
            if (t.isNotEmpty() && t.none { sender.contains(it, true) }) return false
        }
        if ("keyword" in r.triggers) {
            val f = r.keywordFilter.trim()
            if (f.isNotEmpty()) {
                val regexHit = try { Regex(f, RegexOption.IGNORE_CASE).containsMatchIn(body) } catch (e: Exception) { false }
                if (!regexHit && tokens(f).none { body.contains(it, true) }) return false
            }
        }
        if ("banking" in r.triggers) {
            val s = sender.uppercase()
            if (bankSenders.none { s.contains(it) } && !bankWords.containsMatchIn(body)) return false
        }
        return true
    }

    /** Distinct, active destinations of every matching rule. */
    fun destinationsFor(c: Context, sender: String, body: String): List<Dest> {
        val db = Db.get(c)
        val ids = db.rules().filter { matches(it, sender, body) }.flatMap { it.destIds }.distinct()
        return ids.mapNotNull { db.destination(it) }.filter { it.active }
    }
}
