package com.testsigma.smsforwarder

import android.widget.LinearLayout
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class SettingsScreen : Screen() {
    override val observe = false
    override fun build(box: LinearLayout) {
        header("Settings", "Customize appearance, permissions, formatting, and privacy.")

        box.addView(Ui.section(ctx, "General"), Ui.lp(ctx, bottom = 6))
        var (c, i) = Ui.card(ctx)
        i.addView(Ui.text(ctx, "Theme", 14f, true), Ui.lp(ctx, bottom = 8))
        val g = MaterialButtonToggleGroup(ctx).apply { isSingleSelection = true; isSelectionRequired = true }
        val modes = listOf("light", "dark", "system")
        val ids = modes.map { m -> Ui.small(ctx, m.replaceFirstChar { it.uppercase() }) {}.also { b -> b.id = android.view.View.generateViewId(); b.tag = m; g.addView(b, Ui.lp(ctx, 0, -2, 1f)) }.id }
        g.check(ids[modes.indexOf(Config.theme(ctx)).coerceAtLeast(0)])
        g.addOnButtonCheckedListener { grp, id, ok -> if (ok) { val m = grp.findViewById<android.view.View>(id).tag as String; if (m != Config.theme(ctx)) { Config.setTheme(ctx, m); NexApp.applyTheme(m) } } }
        i.addView(g); i.addView(Ui.divider(ctx))
        toggle(i, "Notification Preferences", "Alert when forwarding fails", Config.notifyOnFail(ctx)) { Config.setNotifyOnFail(ctx, it) }
        box.addView(c, Ui.lp(ctx, bottom = 16))

        box.addView(Ui.section(ctx, "Permissions & Background Activity"), Ui.lp(ctx, bottom = 6))
        val p = Ui.card(ctx); c = p.first; i = p.second
        val sms = Perms.sms(ctx); val bg = Perms.battery(ctx)
        permRow(i, "SMS Access", if (sms) "Allowed. Turn off to stop receiving SMS." else "Not allowed. Turn on to receive SMS.", sms,
            { Perms.askSms(this) }, "Turn off SMS access?", "The app will stop receiving SMS until you allow it again.") { Perms.revokeSms(ctx) }
        i.addView(Ui.divider(ctx))
        permRow(i, "Background Running", if (bg) "Enabled. Keeps forwarding reliable with the screen off." else "Not enabled. Forwarding may stop when the screen is off.", bg,
            { Perms.askBattery(ctx) }, "Turn off background running?", "Android will open its battery settings where you can restrict this app.") { Perms.batterySettings(ctx) }
        i.addView(Ui.divider(ctx))
        i.addView(Ui.text(ctx, "Battery Optimization Guidance", 13f, true))
        i.addView(Ui.muted(ctx, "Some phones (Xiaomi, Oppo, Vivo, Samsung) also need Autostart / \"Unrestricted\" battery for this app, or Android may stop it when the screen is off.", 12f), Ui.lp(ctx, top = 2, bottom = 8))
        i.addView(Ui.small(ctx, "Open Android app settings") { Perms.appSettings(ctx) }, Ui.lp(ctx, -2, -2))
        box.addView(c, Ui.lp(ctx, bottom = 16))

        box.addView(Ui.section(ctx, "Reliability"), Ui.lp(ctx, bottom = 6))
        val rl = Ui.card(ctx); c = rl.first; i = rl.second
        val okAll = sms && bg && Perms.notifications(ctx)
        i.addView(Ui.text(ctx, if (okAll) "\u2713 Ready to forward with the screen off or locked" else "Needs attention to forward with the screen off or locked", 14f, true, if (okAll) R.color.ts_success else R.color.ts_text))
        fun check(ok: Boolean, label: String, fix: String, action: (() -> Unit)?) {
            val r = Ui.hbox(ctx)
            r.addView(Ui.muted(ctx, (if (ok) "\u2713  " else "\u2717  ") + label, 12f), Ui.lp(ctx, 0, -2, 1f))
            if (!ok && action != null) r.addView(Ui.small(ctx, fix) { action() })
            i.addView(r, Ui.lp(ctx, top = 6))
        }
        check(sms, "SMS access", "Allow") { Perms.askSms(this) }
        check(bg, "Battery set to unrestricted", "Fix") { Perms.askBattery(ctx) }
        check(Perms.notifications(ctx), "Notifications allowed", "Fix") { Perms.notificationSettings(ctx) }
        i.addView(Ui.divider(ctx), Ui.lp(ctx, top = 8))
        toggle(i, "Always-on", "Keeps the app running with a quiet notification. Recommended if SMS sometimes arrive late.", Config.alwaysOn(ctx)) { Config.setAlwaysOn(ctx, it); KeepAliveService.sync(ctx) }
        i.addView(Ui.muted(ctx, "Message Details shows whether each SMS arrived with the screen off, locked, or in Doze.", 12f), Ui.lp(ctx, top = 6))
        box.addView(c, Ui.lp(ctx, bottom = 16))

        box.addView(Ui.section(ctx, "Email account"), Ui.lp(ctx, bottom = 6))
        val e = Ui.card(ctx); c = e.first; i = e.second
        i.addView(Ui.muted(ctx, "Email destinations send through your own mail account, from any provider. Pick yours and enter your address and an app password.", 12f), Ui.lp(ctx, bottom = 8))
        i.addView(Ui.text(ctx, "Email provider", 12f, true), Ui.lp(ctx, bottom = 4))
        val provider = android.widget.Spinner(ctx).apply { adapter = android.widget.ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, SmtpPresets.names) }
        provider.setSelection(SmtpPresets.indexFor(Config.smtpHost(ctx)))
        i.addView(provider)
        val helpText = Ui.muted(ctx, SmtpPresets.all[provider.selectedItemPosition].help, 12f)
        i.addView(helpText, Ui.lp(ctx, top = 6))
        val helpLink = Ui.small(ctx, "How do I get an app password?") { SmtpPresets.openHelp(ctx, SmtpPresets.all[provider.selectedItemPosition]) }
        i.addView(helpLink, Ui.lp(ctx, -2, -2))
        helpLink.visibility = if (SmtpPresets.all[provider.selectedItemPosition].appPasswordUrl == null) android.view.View.GONE else android.view.View.VISIBLE
        val host =Ui.field(ctx, "SMTP server", Config.smtpHost(ctx), "e.g. smtp.gmail.com", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI)
        val port = Ui.field(ctx, "Port", Config.smtpPort(ctx), "465 (SSL) or 587 (STARTTLS)", android.text.InputType.TYPE_CLASS_NUMBER)
        val user = Ui.field(ctx, "Username", Config.smtpUser(ctx), "Usually your full email address", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val hasPass = Secrets.get(ctx, "smtp_pass").isNotEmpty()
        val pass = Ui.field(ctx, if (hasPass) "New password (optional)" else "Password / App Password", "",
            if (hasPass) "Leave empty to keep the saved password." else "Stored encrypted on this phone", password = true)
        listOf(host, port, user).forEach { i.addView(it.layout, Ui.lp(ctx, top = 8)) }
        if (hasPass) i.addView(Ui.text(ctx, "\u2713 Password saved. It is kept encrypted and hidden for security.", 12f, true, R.color.ts_success), Ui.lp(ctx, top = 12))
        i.addView(pass.layout, Ui.lp(ctx, top = 8))
        var firstPick = true
        provider.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(a: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                val p = SmtpPresets.all[pos]
                helpText.text = p.help
                helpLink.visibility = if (p.appPasswordUrl == null) android.view.View.GONE else android.view.View.VISIBLE
                if (firstPick) { firstPick = false; return }
                if (p.host.isNotEmpty()) { host.edit.setText(p.host); port.edit.setText(p.port) }
            }
            override fun onNothingSelected(a: android.widget.AdapterView<*>?) {}
        }
        i.addView(Ui.button(ctx, "Save email account") {
            val preset = SmtpPresets.all[provider.selectedItemPosition]
            val needsAddress = preset.host.isNotEmpty()
            host.layout.error = if (host.value.isEmpty()) "Enter the mail server" else null
            user.layout.error = if (needsAddress && !android.util.Patterns.EMAIL_ADDRESS.matcher(user.value).matches()) "Enter your full email address, for example name@gmail.com" else if (user.value.isEmpty()) "Enter your username" else null
            val typed = pass.edit.text.toString()
            val cleaned = if (needsAddress) typed.filter { !it.isWhitespace() } else typed.trim()
            pass.layout.error = if (cleaned.isEmpty() && Secrets.get(ctx, "smtp_pass").isEmpty()) "Enter your app password" else null
            if (host.layout.error != null || user.layout.error != null || pass.layout.error != null) return@button
            Config.saveSmtp(ctx, host.value, port.value, user.value)
            if (cleaned.isNotEmpty()) Secrets.put(ctx, "smtp_pass", cleaned)
            val savedFor = user.value
            pass.edit.setText(""); render()
            snack("Email account saved for $savedFor")
        }, Ui.lp(ctx, top = 12))
        box.addView(c, Ui.lp(ctx, bottom = 16))

        box.addView(Ui.section(ctx, "Message formatting & retention"), Ui.lp(ctx, bottom = 6))
        val f = Ui.card(ctx); c = f.first; i = f.second
        i.addView(Ui.text(ctx, "Message Retention", 14f, true)); i.addView(Ui.muted(ctx, "Keep local delivery logs", 12f), Ui.lp(ctx, bottom = 6))
        val opts = listOf(7 to "7 days", 30 to "30 days", 90 to "90 days", 0 to "Forever")
        val sp = android.widget.Spinner(ctx); sp.adapter = android.widget.ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, opts.map { it.second })
        sp.setSelection(opts.indexOfFirst { it.first == Config.retentionDays(ctx) }.coerceAtLeast(1))
        var first = true
        sp.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(a: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) { if (first) { first = false; return }; Config.setRetentionDays(ctx, opts[pos].first); snack("Retention set to ${opts[pos].second}") }
            override fun onNothingSelected(a: android.widget.AdapterView<*>?) {}
        }
        i.addView(sp); i.addView(Ui.divider(ctx))
        toggle(i, "Include Sender Number", "Attach original sender in forwarded text", Config.includeSender(ctx)) { Config.setIncludeSender(ctx, it) }
        i.addView(Ui.divider(ctx))
        toggle(i, "Include Timestamp", "Attach SMS arrival time", Config.includeTime(ctx)) { Config.setIncludeTime(ctx, it) }
        box.addView(c, Ui.lp(ctx, bottom = 16))

        box.addView(Ui.section(ctx, "Security & Privacy"), Ui.lp(ctx, bottom = 6))
        val s = Ui.card(ctx); c = s.first; i = s.second
        i.addView(Ui.text(ctx, "Credential Management", 14f, true)); i.addView(Ui.muted(ctx, "Tokens and passwords are stored encrypted with Android Keystore and shown masked.", 12f), Ui.lp(ctx, bottom = 4))
        i.addView(Ui.divider(ctx))
        i.addView(Ui.text(ctx, "Data Retention", 14f, true)); i.addView(Ui.muted(ctx, "Auto-purge after the retention window. Nothing leaves this phone except to your destinations.", 12f))
        i.addView(Ui.button(ctx, "Clear Logs", false, danger = true) {
            MaterialAlertDialogBuilder(ctx).setTitle("Clear all logs?").setMessage("This deletes every message record. It cannot be undone.")
                .setNegativeButton("Cancel", null).setPositiveButton("Clear") { _, _ -> Db.get(ctx).clearMessages(); snack("Logs cleared") }.show()
        }, Ui.lp(ctx, top = 8))
        box.addView(c, Ui.lp(ctx, bottom = 16))
        val ver = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (e: Exception) { "" }
        box.addView(Ui.section(ctx, "About"), Ui.lp(ctx, bottom = 6))
        val ab = Ui.card(ctx); c = ab.first; i = ab.second
        i.addView(Ui.text(ctx, "About Sigma SMSRouter", 14f, true)); i.addView(Ui.muted(ctx, "What this app does, version and author.", 12f))
        i.addView(Ui.button(ctx, "View details", false) {
            MaterialAlertDialogBuilder(ctx).setTitle("Sigma SMSRouter")
                .setMessage("Sigma SMSRouter forwards incoming text messages in the background to your email, other phone numbers, or a webhook, based on rules you set.\n\n" +
                    "Messages are processed on this phone. Nothing leaves it except to the destinations you add. Email is sent from your own mail account, and passwords are stored encrypted.\n\n" +
                    "Version: $ver\nAuthor: Nixon Nicholas")
                .setPositiveButton("Close", null).show()
        }, Ui.lp(ctx, top = 8))
        box.addView(c, Ui.lp(ctx, bottom = 16))
        box.addView(Ui.muted(ctx, "Sigma SMSRouter $ver", 11f))
    }

    private fun toggle(into: LinearLayout, title: String, sub: String, on: Boolean, change: (Boolean) -> Unit) {
        val r = Ui.hbox(ctx); val t = Ui.vbox(ctx); t.addView(Ui.text(ctx, title, 14f, true)); t.addView(Ui.muted(ctx, sub, 12f))
        r.addView(t, Ui.lp(ctx, 0, -2, 1f)); r.addView(Ui.switch(ctx, on, change)); into.addView(r)
    }

    private fun permRow(into: LinearLayout, title: String, sub: String, on: Boolean, enable: () -> Unit, offTitle: String, offMsg: String, disable: () -> Unit) {
        val r = Ui.hbox(ctx); val t = Ui.vbox(ctx); t.addView(Ui.text(ctx, title, 14f, true)); t.addView(Ui.muted(ctx, sub, 12f))
        r.addView(t, Ui.lp(ctx, 0, -2, 1f, end = 8))
        r.addView(Ui.switch(ctx, on) { v ->
            if (v) enable() else MaterialAlertDialogBuilder(ctx).setTitle(offTitle).setMessage(offMsg)
                .setNegativeButton("Cancel") { _, _ -> render() }.setOnCancelListener { render() }
                .setPositiveButton("Turn off") { _, _ -> disable() }.show()
        })
        into.addView(r)
    }

    private fun statusRow(into: LinearLayout, title: String, status: String, ok: Boolean, action: String, onClick: () -> Unit) {
        val r = Ui.hbox(ctx); val t = Ui.vbox(ctx); t.addView(Ui.text(ctx, title, 14f, true))
        t.addView(Ui.badge(ctx, status, Ui.col(ctx, if (ok) R.color.ts_success else R.color.ts_warning), Ui.col(ctx, if (ok) R.color.ts_success_container else R.color.ts_warning_container)), Ui.lp(ctx, -2, -2, top = 4))
        r.addView(t, Ui.lp(ctx, 0, -2, 1f)); r.addView(Ui.small(ctx, action, onClick)); into.addView(r)
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) { super.onRequestPermissionsResult(code, p, r); if (view != null) render() }
}
