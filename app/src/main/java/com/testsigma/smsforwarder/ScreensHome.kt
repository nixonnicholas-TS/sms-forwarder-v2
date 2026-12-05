package com.testsigma.smsforwarder

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

private fun Screen.logoTile(size: Int = 40): View = android.widget.ImageView(ctx).apply {
    setImageResource(R.drawable.ic_launcher_art)
    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
    outlineProvider = object : android.view.ViewOutlineProvider() {
        override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, Ui.dp(ctx, 10).toFloat()) }
    }
    clipToOutline = true
    layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, size), Ui.dp(ctx, size))
}

/** First run: two permission steps, then into the app. */
class SetupScreen : Screen() {
    override val observe = false
    override fun build(box: LinearLayout) {
        val sms = Perms.sms(ctx); val bg = Perms.battery(ctx)
        val row = Ui.hbox(ctx); row.addView(logoTile()); row.addView(Ui.text(ctx, "Sigma SMSRouter", 18f, true), Ui.lp(ctx, start = 12))
        box.addView(row, Ui.lp(ctx, bottom = 24))
        box.addView(Ui.text(ctx, "Let's get you set up", 24f, true))
        box.addView(Ui.muted(ctx, "Complete these quick steps to start forwarding your messages.", 14f), Ui.lp(ctx, top = 4, bottom = 20))
        step(box, 1, sms, "Allow SMS access", "Needed to receive and forward messages.") { on ->
            if (on) Perms.askSms(this) else confirmOff("Turn off SMS access?", "The app will stop receiving SMS until you allow it again.") { Perms.revokeSms(ctx) } }
        gap(); step(box, 2, bg, "Allow background running", "Keeps forwarding reliable when the screen is off.") { on ->
            if (on) Perms.askBattery(ctx) else confirmOff("Turn off background running?", "Android will open its battery settings where you can restrict this app.") { Perms.batterySettings(ctx) } }
        val done = (if (sms) 1 else 0) + (if (bg) 1 else 0)
        gap(20)
        box.addView(Ui.muted(ctx, "$done of 2 steps completed", 12f))
        box.addView(android.widget.ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 2; progress = done; progressTintList = android.content.res.ColorStateList.valueOf(Ui.col(ctx, R.color.ts_primary))
        }, Ui.lp(ctx, top = 6, bottom = 16))
        box.addView(Ui.button(ctx, "Continue") { act.finishSetup() })
        box.addView(Ui.button(ctx, "Skip for now", false) { act.finishSetup() }, Ui.lp(ctx, top = 4))
        box.addView(Ui.muted(ctx, "You can change these any time in Settings.", 12f).apply { gravity = Gravity.CENTER }, Ui.lp(ctx, top = 4))
    }

    private fun confirmOff(title: String, msg: String, go: () -> Unit) {
        com.google.android.material.dialog.MaterialAlertDialogBuilder(ctx).setTitle(title).setMessage(msg)
            .setNegativeButton("Cancel") { _, _ -> render() }.setOnCancelListener { render() }
            .setPositiveButton("Turn off") { _, _ -> go() }.show()
    }

    private fun step(box: LinearLayout, n: Int, done: Boolean, title: String, desc: String, onToggle: (Boolean) -> Unit) {
        val (card, inner) = Ui.card(ctx)
        val r = Ui.hbox(ctx)
        val badge = TextView(ctx).apply {
            text = if (done) "✓" else "$n"; gravity = Gravity.CENTER; setTextColor(Ui.col(ctx, if (done) R.color.ts_on_primary else R.color.ts_primary))
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = Ui.shape(ctx, if (done) Ui.col(ctx, R.color.ts_success) else Ui.col(ctx, R.color.ts_primary_container), 18)
        }
        r.addView(badge, Ui.lp(ctx, Ui.dp(ctx, 36), Ui.dp(ctx, 36)))
        val col = Ui.vbox(ctx)
        col.addView(Ui.text(ctx, title, 16f, true)); col.addView(Ui.muted(ctx, desc, 13f))
        r.addView(col, Ui.lp(ctx, 0, -2, 1f, start = 14, end = 8))
        r.addView(Ui.switch(ctx, done) { onToggle(it) })
        inner.addView(r); box.addView(card)
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) { super.onRequestPermissionsResult(code, p, r); if (view != null) render() }
}

class DashboardScreen : Screen() {
    override fun build(box: LinearLayout) {
        val db = Db.get(ctx)
        val dests = db.destinations(); val activeDests = dests.count { it.active }
        val msgs = db.messages(); val on = Config.enabled(ctx)
        val sms = Perms.sms(ctx); val bg = Perms.battery(ctx)

        val gear = Ui.icon(ctx, R.drawable.ic_settings, 22, R.color.ts_text).apply { setOnClickListener { act.openTab(R.id.nav_settings) } }
        val head = Ui.hbox(ctx); head.addView(logoTile())
        head.addView(Ui.text(ctx, "Sigma SMSRouter", 20f, true), Ui.lp(ctx, 0, -2, 1f, start = 12)); head.addView(gear)
        box.addView(head, Ui.lp(ctx, bottom = 16))

        // Status
        val (title, sub, level) = when {
            !on -> Triple("Forwarding Paused", "Turn on to resume automatic delivery.", 0)
            !sms -> Triple("Setup needed", "Allow SMS access to start forwarding.", 1)
            activeDests == 0 -> Triple("Setup needed", "Add a destination to start forwarding.", 1)
            !bg -> Triple("Almost ready", "Allow background running so it works when the screen is off.", 1)
            else -> Triple("Forwarding Active", "Your messages are being forwarded automatically.", 2)
        }
        val (sc, si) = Ui.card(ctx, if (level == 2) Ui.col(ctx, R.color.ts_success_container) else null)
        val sr = Ui.hbox(ctx)
        sr.addView(View(ctx).apply { background = Ui.shape(ctx, Ui.col(ctx, when (level) { 2 -> R.color.ts_success; 1 -> R.color.ts_warning; else -> R.color.ts_text_secondary }), 8) }, Ui.lp(ctx, Ui.dp(ctx, 12), Ui.dp(ctx, 12), end = 12))
        val tc = Ui.vbox(ctx); tc.addView(Ui.text(ctx, title, 16f, true)); tc.addView(Ui.muted(ctx, sub))
        sr.addView(tc, Ui.lp(ctx, 0, -2, 1f))
        sr.addView(Ui.switch(ctx, on) { Config.setEnabled(ctx, it); KeepAliveService.sync(ctx); render() })
        si.addView(sr); box.addView(sc, Ui.lp(ctx, bottom = 12))
        if (!sms) si.addView(Ui.small(ctx, "Allow SMS access") { Perms.askSms(this) }, Ui.lp(ctx, -2, -2, top = 10))
        else if (!bg && on) si.addView(Ui.small(ctx, "Allow background running") { Perms.askBattery(ctx) }, Ui.lp(ctx, -2, -2, top = 10))

        // Recipients
        val (rc, ri) = Ui.card(ctx); val rr = Ui.hbox(ctx)
        rr.addView(Ui.tile(ctx, R.drawable.ic_mail, 40), Ui.lp(ctx, end = 12, w = Ui.dp(ctx, 40), h = Ui.dp(ctx, 40)))
        val rt = Ui.vbox(ctx); rt.addView(Ui.text(ctx, "Set up Recipients", 14f, true))
        rt.addView(Ui.muted(ctx, if (dests.isEmpty()) "Forward SMS via Email, Phone, or Webhook" else "$activeDests active destination${if (activeDests == 1) "" else "s"}"))
        rr.addView(rt, Ui.lp(ctx, 0, -2, 1f)); rr.addView(Ui.small(ctx, "+ Add") { act.push(AddDestinationScreen()) })
        ri.addView(rr); box.addView(rc, Ui.lp(ctx, bottom = 12))
        dests.forEach { d ->
            val (dc, di) = Ui.card(ctx); val dr = Ui.hbox(ctx)
            dr.addView(Ui.tile(ctx, iconFor(d.type), 36), Ui.lp(ctx, Ui.dp(ctx, 36), Ui.dp(ctx, 36), end = 12))
            val dt = Ui.vbox(ctx); dt.addView(Ui.text(ctx, d.label, 14f, true)); dt.addView(Ui.muted(ctx, "${d.typeName} • ${d.shortTarget}"))
            dr.addView(dt, Ui.lp(ctx, 0, -2, 1f))
            dr.addView(Ui.switch(ctx, d.active) { v -> db.saveDestination(d.copy(active = v)) })
            di.addView(dr); dc.setOnClickListener { act.push(DestinationFormScreen.of(d.type, d.id)) }
            box.addView(dc, Ui.lp(ctx, bottom = 8))
        }
        gap(4)

        // Stats
        val received = msgs.size; val forwarded = msgs.count { it.status == St.DELIVERED }
        val stats = Ui.hbox(ctx)
        fun stat(n: Int, label: String, color: Int, last: Boolean) {
            val (c, i) = Ui.card(ctx); i.gravity = Gravity.CENTER
            i.addView(Ui.text(ctx, "$n", 22f, true, color)); i.addView(Ui.muted(ctx, label, 11f))
            stats.addView(c, Ui.lp(ctx, 0, -2, 1f, end = if (last) 0 else 6, start = if (last) 6 else 0))
        }
        stat(received, "SMS Received", R.color.ts_text, false); stat(forwarded, "Successfully Forwarded", R.color.ts_success, true)
        box.addView(stats, Ui.lp(ctx, bottom = 16))

        // Recent
        val rh = Ui.hbox(ctx); rh.addView(Ui.section(ctx, "Recent Activity"), Ui.lp(ctx, 0, -2, 1f))
        rh.addView(Ui.text(ctx, "View All", 12f, true, R.color.ts_primary).apply { setOnClickListener { act.openTab(R.id.nav_logs) }; setPadding(Ui.dp(ctx, 8), Ui.dp(ctx, 8), 0, Ui.dp(ctx, 8)) })
        box.addView(rh, Ui.lp(ctx, bottom = 4))
        if (msgs.isEmpty()) box.addView(Ui.muted(ctx, "Nothing yet. Messages you receive will appear here.", 13f), Ui.lp(ctx, top = 4))
        msgs.take(3).forEach { box.addView(messageCard(ctx, it) { act.push(DetailsScreen.of(it.id)) }, Ui.lp(ctx, bottom = 8)) }
    }
}

fun iconFor(type: String) = when (type) { Type.EMAIL -> R.drawable.ic_mail; Type.PHONE -> R.drawable.ic_phone; else -> R.drawable.ic_webhook }

fun messageCard(c: android.content.Context, m: MessageRow, onClick: () -> Unit): View {
    val (card, inner) = Ui.card(c)
    val top = Ui.hbox(c); top.addView(Ui.text(c, m.sender, 13f, true), Ui.lp(c, 0, -2, 1f)); top.addView(Ui.statusBadge(c, m.status))
    inner.addView(top)
    inner.addView(Ui.muted(c, m.body.replace("\n", " "), 12f).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }, Ui.lp(c, top = 6, bottom = 8))
    val bot = Ui.hbox(c); bot.addView(Ui.muted(c, "To: ${m.destSummary}", 11f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, Ui.lp(c, 0, -2, 1f))
    bot.addView(Ui.muted(c, Ui.fmtShort(m.receivedAt), 11f)); inner.addView(bot)
    card.setOnClickListener { onClick() }; return card
}
