package com.testsigma.smsforwarder

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class RulesScreen : Screen() {
    override fun build(box: LinearLayout) {
        val db = Db.get(ctx); val rules = db.rules(); val dests = db.destinations()
        header("Forwarding Rules", "Choose which messages get forwarded and where.",
            trailing = Ui.small(ctx, "+ New Rule") { editRule(null) })
        if (rules.isEmpty()) {
            val (c, i) = Ui.card(ctx); i.gravity = android.view.Gravity.CENTER
            i.addView(Ui.text(ctx, "No forwarding rules yet", 14f, true))
            i.addView(Ui.muted(ctx, "Create a rule to forward all SMS, OTPs, or specific senders."), Ui.lp(ctx, top = 4, bottom = 12))
            i.addView(Ui.button(ctx, "Create Rule") { editRule(null) }, Ui.lp(ctx, -2, -2)); box.addView(c)
        }
        rules.forEach { r ->
            val (card, inner) = Ui.card(ctx)
            val top = Ui.hbox(ctx, false); val t = Ui.vbox(ctx)
            val nameRow = Ui.hbox(ctx); nameRow.addView(Ui.text(ctx, r.name, 14f, true))
            nameRow.addView(if (r.active) Ui.badge(ctx, "Active", Ui.col(ctx, R.color.ts_success), Ui.col(ctx, R.color.ts_success_container)) else Ui.badge(ctx, "Inactive", Ui.col(ctx, R.color.ts_text_secondary), Ui.col(ctx, R.color.ts_primary_container)), Ui.lp(ctx, -2, -2, start = 8))
            t.addView(nameRow); t.addView(Ui.muted(ctx, "Trigger: ${r.triggerSummary}", 12f), Ui.lp(ctx, top = 4))
            val detail = listOfNotNull(r.senderFilter.takeIf { !r.all && "sender" in r.triggers && it.isNotEmpty() }?.let { "Senders: $it" },
                r.keywordFilter.takeIf { !r.all && "keyword" in r.triggers && it.isNotEmpty() }?.let { "Keywords: $it" }).joinToString(" • ")
            if (detail.isNotEmpty()) t.addView(Ui.muted(ctx, detail, 11f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            top.addView(t, Ui.lp(ctx, 0, -2, 1f)); top.addView(Ui.switch(ctx, r.active) { v -> db.saveRule(r.copy(active = v)) })
            inner.addView(top); inner.addView(Ui.divider(ctx))
            val bottom = Ui.hbox(ctx); val chips = Ui.hbox(ctx)
            val names = r.destIds.mapNotNull { id -> dests.firstOrNull { it.id == id }?.label }
            if (names.isEmpty()) chips.addView(Ui.muted(ctx, "No destinations", 11f))
            names.take(3).forEach { chips.addView(Ui.badge(ctx, it, Ui.col(ctx, R.color.ts_primary), Ui.col(ctx, R.color.ts_primary_container)), Ui.lp(ctx, -2, -2, end = 6)) }
            if (names.size > 3) chips.addView(Ui.muted(ctx, "+${names.size - 3}", 11f))
            bottom.addView(chips, Ui.lp(ctx, 0, -2, 1f))
            bottom.addView(Ui.icon(ctx, R.drawable.ic_edit, 18, R.color.ts_text).apply { setPadding(14, 14, 14, 14); setOnClickListener { editRule(r) } }, Ui.lp(ctx, Ui.dp(ctx, 44), Ui.dp(ctx, 44)))
            bottom.addView(Ui.icon(ctx, R.drawable.ic_trash, 18, R.color.ts_danger).apply { setPadding(14, 14, 14, 14); setOnClickListener {
                MaterialAlertDialogBuilder(ctx).setTitle("Delete rule?").setMessage("\"${r.name}\" will no longer forward anything.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Delete") { _, _ -> db.deleteRule(r.id) }.show() } }, Ui.lp(ctx, Ui.dp(ctx, 44), Ui.dp(ctx, 44)))
            inner.addView(bottom); box.addView(card, Ui.lp(ctx, bottom = 12))
        }
    }

    private fun editRule(r: Rule?) {
        val db = Db.get(ctx); val dests = db.destinations()
        val col = Ui.vbox(ctx, 20)
        val nameF = Ui.field(ctx, "Rule Name *", r?.name ?: "", "e.g. Priority Alerts & OTPs")
        col.addView(nameF.layout)
        var all = r?.all ?: true; var active = r?.active ?: true
        val triggers = (r?.triggers ?: emptySet()).toMutableSet()
        val filters = Ui.vbox(ctx)
        val senderF = Ui.field(ctx, "Sender numbers or IDs", r?.senderFilter ?: "", "Comma separated, e.g. HDFCBK, ICICIB")
        val keywordF = Ui.field(ctx, "Keywords", r?.keywordFilter ?: "", "Comma separated, e.g. OTP, verification code")
        val allRow = Ui.hbox(ctx); val at = Ui.vbox(ctx)
        at.addView(Ui.text(ctx, "All incoming SMS", 14f, true)); at.addView(Ui.muted(ctx, "Forward every message", 11f))
        allRow.addView(at, Ui.lp(ctx, 0, -2, 1f))
        val trigBox = Ui.vbox(ctx)
        fun refreshTrig() {
            trigBox.visibility = if (all) android.view.View.GONE else android.view.View.VISIBLE
            filters.removeAllViews()
            if ("sender" in triggers) filters.addView(senderF.layout, Ui.lp(ctx, top = 8))
            if ("keyword" in triggers) filters.addView(keywordF.layout, Ui.lp(ctx, top = 8))
            if ("banking" in triggers) filters.addView(Ui.muted(ctx, "Banking: matches common bank sender IDs and words like debited, credited, UPI.", 11f), Ui.lp(ctx, top = 8))
        }
        allRow.addView(Ui.switch(ctx, all) { all = it; refreshTrig() })
        col.addView(allRow, Ui.lp(ctx, top = 12))
        trigBox.addView(Ui.text(ctx, "Forward only messages that match all selected", 12f, true), Ui.lp(ctx, top = 12, bottom = 6))
        val tg = ChipGroup(ctx)
        listOf("sender" to "Sender Number", "keyword" to "Keywords", "banking" to "Banking Alerts").forEach { (k, l) ->
            tg.addView(Chip(ctx).apply { text = l; isCheckable = true; isChecked = k in triggers
                setOnCheckedChangeListener { _, v -> if (v) triggers += k else triggers -= k; refreshTrig() } })
        }
        trigBox.addView(tg); trigBox.addView(filters); col.addView(trigBox); refreshTrig()
        col.addView(Ui.text(ctx, "Send to", 12f, true), Ui.lp(ctx, top = 16, bottom = 6))
        val sel = (r?.destIds ?: emptyList()).toMutableSet()
        if (dests.isEmpty()) col.addView(Ui.muted(ctx, "Add a destination first from the Home tab."))
        val dg = ChipGroup(ctx)
        dests.forEach { d -> dg.addView(Chip(ctx).apply { text = "${d.label} (${d.typeName})"; isCheckable = true; isChecked = d.id in sel
            setOnCheckedChangeListener { _, v -> if (v) sel += d.id else sel -= d.id } }) }
        col.addView(dg)
        val ar = Ui.hbox(ctx); ar.addView(Ui.text(ctx, "Rule active", 14f, true), Ui.lp(ctx, 0, -2, 1f)); ar.addView(Ui.switch(ctx, active) { active = it })
        col.addView(ar, Ui.lp(ctx, top = 16))
        val dlg = MaterialAlertDialogBuilder(ctx).setTitle(if (r == null) "New Rule" else "Edit Rule")
            .setView(ScrollView(ctx).apply { addView(col) }).setNegativeButton("Cancel", null).setPositiveButton("Save", null).show()
        dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (nameF.value.isEmpty()) { nameF.layout.error = "Give the rule a name"; return@setOnClickListener }
            if (!all && triggers.isEmpty()) { nameF.layout.error = "Pick a trigger or choose All incoming SMS"; return@setOnClickListener }
            if (sel.isEmpty()) { nameF.layout.error = "Choose at least one destination"; return@setOnClickListener }
            db.saveRule(Rule(r?.id ?: 0, nameF.value, all, if (all) emptySet() else triggers, senderF.value, keywordF.value, active, sel.toList()))
            dlg.dismiss()
        }
    }
}

class LogsScreen : Screen() {
    companion object { var filter = "all" }
    override fun build(box: LinearLayout) {
        header("Message Logs", "Tap any message to view full details or retry.")
        val g = MaterialButtonToggleGroup(ctx).apply { isSingleSelection = true; isSelectionRequired = true }
        val tabs = listOf("all" to "All", St.DELIVERED to "Successful", St.FAILED to "Failed", St.PENDING to "Pending")
        val ids = tabs.map { (k, l) -> val b = Ui.small(ctx, l) {}; b.setPadding(0, 0, 0, 0); b.textSize = 12f; b.id = android.view.View.generateViewId(); b.tag = k; g.addView(b, Ui.lp(ctx, 0, -2, 1f)); b.id }
        g.check(ids[tabs.indexOfFirst { it.first == filter }.coerceAtLeast(0)])
        g.addOnButtonCheckedListener { grp, id, checked -> if (checked) { filter = grp.findViewById<android.view.View>(id).tag as String; render() } }
        box.addView(g, Ui.lp(ctx, bottom = 12))
        val all = Db.get(ctx).messages()
        val list = if (filter == "all") all else all.filter { it.status == filter }
        if (list.isEmpty()) {
            val (c, i) = Ui.card(ctx); i.gravity = android.view.Gravity.CENTER
            i.addView(Ui.text(ctx, "No ${if (filter == "all") "" else tabs.first { it.first == filter }.second.lowercase() + " "}messages", 14f, true))
            i.addView(Ui.muted(ctx, if (filter == "all") "Incoming SMS forwarding history will appear here." else "There are no messages matching this status right now."), Ui.lp(ctx, top = 4))
            box.addView(c)
        }
        list.forEach { box.addView(messageCard(ctx, it) { act.push(DetailsScreen.of(it.id)) }, Ui.lp(ctx, bottom = 8)) }
    }
}

class DetailsScreen : Screen() {
    companion object { fun of(id: Long) = DetailsScreen().apply { arguments = Bundle().apply { putLong("id", id) } } }
    private var techOpen = false
    override fun build(box: LinearLayout) {
        header("Message Details", back = true)
        val m = Db.get(ctx).message(requireArguments().getLong("id")) ?: run { box.addView(Ui.muted(ctx, "Message record not found.")); return }
        val failed = m.deliveries.filter { it.status == St.FAILED }
        if (failed.isNotEmpty()) {
            val (c, i) = Ui.card(ctx, Ui.col(ctx, R.color.ts_danger_container))
            val r = Ui.hbox(ctx, false); r.addView(Ui.icon(ctx, R.drawable.ic_alert, 20, R.color.ts_danger), Ui.lp(ctx, Ui.dp(ctx, 20), Ui.dp(ctx, 20), end = 10))
            val t = Ui.vbox(ctx); t.addView(Ui.text(ctx, "Forwarding didn't go through", 14f, true, R.color.ts_danger))
            t.addView(Ui.text(ctx, failed.joinToString("\n") { "${it.destLabel}: ${it.friendlyError.ifEmpty { "We had trouble reaching the destination." }}" }, 12f, false, R.color.ts_text), Ui.lp(ctx, top = 4))
            r.addView(t, Ui.lp(ctx, 0, -2, 1f)); i.addView(r)
            i.addView(Ui.button(ctx, "Retry Forwarding", danger = true) { failed.forEach { DeliveryWorker.retry(ctx.applicationContext, it.id) }; snack("Retrying…") }, Ui.lp(ctx, top = 12))
            box.addView(c, Ui.lp(ctx, bottom = 12))
        }
        val (c, i) = Ui.card(ctx)
        val sr = Ui.hbox(ctx); sr.addView(Ui.muted(ctx, "Delivery Status", 12f), Ui.lp(ctx, 0, -2, 1f)); sr.addView(Ui.statusBadge(ctx, m.status)); i.addView(sr)
        fun field(label: String, value: String) { i.addView(Ui.divider(ctx)); i.addView(Ui.section(ctx, label)); i.addView(Ui.text(ctx, value, 14f, false), Ui.lp(ctx, top = 4)) }
        field("Sender Number", m.sender)
        i.addView(Ui.divider(ctx)); i.addView(Ui.section(ctx, "Original SMS Content"))
        i.addView(Ui.text(ctx, m.body, 14f).apply { setTextIsSelectable(true); background = Ui.shape(ctx, Ui.col(ctx, R.color.ts_bg), 14, Ui.col(ctx, R.color.ts_outline)); setPadding(32, 24, 32, 24) }, Ui.lp(ctx, top = 6))
        field("Received", Ui.fmtTime(m.receivedAt))
        if (m.deliveries.isEmpty()) field("Forwarding", "No rule matched this message, so it was not forwarded.")
        m.deliveries.forEach { d ->
            i.addView(Ui.divider(ctx))
            val hr = Ui.hbox(ctx); hr.addView(Ui.section(ctx, "To ${d.destLabel}"), Ui.lp(ctx, 0, -2, 1f)); hr.addView(Ui.statusBadge(ctx, d.status)); i.addView(hr)
            val note = when (d.status) { St.DELIVERED -> "Delivered ${if (d.deliveredAt > 0) "at ${Ui.fmtTime(d.deliveredAt)}" else ""}"; St.PENDING -> "Waiting in queue to forward once network is available."; else -> d.friendlyError }
            i.addView(Ui.muted(ctx, note, 12f), Ui.lp(ctx, top = 4))
        }
        box.addView(c, Ui.lp(ctx, bottom = 12))
        val (tc, ti) = Ui.card(ctx)
        val th = Ui.hbox(ctx); th.addView(Ui.text(ctx, "Technical Details", 12f, true), Ui.lp(ctx, 0, -2, 1f))
        th.addView(Ui.icon(ctx, R.drawable.ic_chevron, 16, R.color.ts_text_secondary).apply { rotation = if (techOpen) 90f else 0f }); ti.addView(th)
        tc.setOnClickListener { techOpen = !techOpen; render() }
        if (techOpen) ti.addView(Ui.muted(ctx, m.deliveries.joinToString("\n\n") { "${it.destLabel}: ${it.technicalLog.ifEmpty { "(no attempt yet)" }}" }.ifEmpty { "No deliveries." }, 11f).apply { typeface = android.graphics.Typeface.MONOSPACE; setTextIsSelectable(true) }, Ui.lp(ctx, top = 10))
        box.addView(tc)
    }
}
