package com.testsigma.smsforwarder

import org.json.JSONObject

object Type { const val EMAIL = "EMAIL"; const val PHONE = "PHONE"; const val WEBHOOK = "WEBHOOK" }
object St { const val PENDING = "PENDING"; const val DELIVERED = "DELIVERED"; const val FAILED = "FAILED"; const val SKIPPED = "SKIPPED" }

data class Dest(
    val id: Long, val type: String, val label: String, val active: Boolean,
    val lastTested: String, val target: String, val extra: JSONObject,
) {
    val typeName get() = when (type) { Type.EMAIL -> "Email"; Type.PHONE -> "Phone"; else -> "Webhook" }
    val shortTarget: String get() = when (type) {
        Type.EMAIL -> target.substringBefore("@").take(1) + "***@" + target.substringAfter("@", "")
        Type.PHONE -> target
        else -> target.removePrefix("https://").removePrefix("http://").let { if (it.length > 30) it.take(30) + "…" else it }
    }
}

data class Rule(
    val id: Long, val name: String, val all: Boolean, val triggers: Set<String>,
    val senderFilter: String, val keywordFilter: String, val active: Boolean, val destIds: List<Long>,
) {
    val triggerSummary: String get() = if (all) "All incoming SMS" else triggers.joinToString(" + ") {
        when (it) { "sender" -> "Sender Number"; "keyword" -> "Keywords"; else -> "Banking Alerts" }
    }.ifEmpty { "No trigger" }
}

data class Delivery(
    val id: Long, val messageId: Long, val destId: Long, val destLabel: String, val destType: String,
    val status: String, val attempts: Int, val friendlyError: String, val technicalLog: String, val deliveredAt: Long,
)

data class MessageRow(val id: Long, val sender: String, val body: String, val receivedAt: Long, val deliveries: List<Delivery>) {
    val status: String get() = when {
        deliveries.isEmpty() -> St.SKIPPED
        deliveries.any { it.status == St.FAILED } -> St.FAILED
        deliveries.any { it.status == St.PENDING } -> St.PENDING
        else -> St.DELIVERED
    }
    val destSummary: String get() = if (deliveries.isEmpty()) "No matching rule" else deliveries.joinToString(", ") { it.destLabel }
}
