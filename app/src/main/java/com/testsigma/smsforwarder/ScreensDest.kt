package com.testsigma.smsforwarder

import android.content.Intent
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.result.contract.ActivityResultContracts
import android.text.InputType
import android.view.View
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.json.JSONObject
import kotlin.concurrent.thread

class AddDestinationScreen : Screen() {
    override val observe = false
    override fun build(box: LinearLayout) {
        header("New Destination", back = true)
        box.addView(Ui.text(ctx, "Where should we forward your messages?", 22f, true))
        box.addView(Ui.muted(ctx, "Choose how you'd like to receive forwarded SMS messages.", 14f), Ui.lp(ctx, top = 4, bottom = 16))
        listOf(Triple(Type.EMAIL, "Email", "Receive your SMS messages directly in your inbox."),
            Triple(Type.PHONE, "Phone Number", "Forward incoming messages to another mobile number."),
            Triple(Type.WEBHOOK, "Webhook URL", "Send SMS messages to an external application or API.")).forEach { (t, title, desc) ->
            val (card, inner) = Ui.card(ctx); val r = Ui.hbox(ctx, false)
            r.addView(Ui.tile(ctx, iconFor(t), 48), Ui.lp(ctx, Ui.dp(ctx, 48), Ui.dp(ctx, 48), end = 16))
            val c = Ui.vbox(ctx); c.addView(Ui.text(ctx, title, 16f, true)); c.addView(Ui.muted(ctx, desc, 13f))
            r.addView(c, Ui.lp(ctx, 0, -2, 1f)); r.addView(Ui.icon(ctx, R.drawable.ic_chevron, 18, R.color.ts_text_secondary))
            inner.addView(r); card.setOnClickListener { act.push(DestinationFormScreen.of(t, 0)) }
            box.addView(card, Ui.lp(ctx, bottom = 12))
        }
    }
}

class DestinationFormScreen : Screen() {
    companion object { fun of(type: String, id: Long) = DestinationFormScreen().apply { arguments = Bundle().apply { putString("type", type); putLong("id", id) } } }
    override val observe = false

    private val type get() = requireArguments().getString("type")!!
    private val id get() = requireArguments().getLong("id")
    private var existing: Dest? = null
    private var advanced = false
    private var method = "POST"
    private var authType = "None"
    private var contentType = "application/json"
    private var built = false
    private var testText: Pair<Boolean, String>? = null

    private lateinit var name: Ui.Field
    private lateinit var email: Ui.Field
    private lateinit var prefix: Ui.Field
    private lateinit var phone: Ui.Field
    private lateinit var code: Spinner
    private lateinit var url: Ui.Field
    private lateinit var secret: Ui.Field
    private lateinit var headers: Ui.Field
    private lateinit var payload: Ui.Field

    private val codes = listOf("+91", "+1", "+44", "+61", "+65", "+971", "+966", "+974", "+968", "+973", "+965", "+92", "+880", "+94", "+977", "+81", "+49", "+33", "+86", "+27", "+234", "+254", "+55", "+52")

    private var picked: Pair<String?, String>? = null
    private fun applyPicked() {
        val (cc, num) = picked ?: return
        picked = null
        runCatching { if (cc != null) code.setSelection(codes.indexOf(cc)); phone.edit.setText(num) }
    }

    /** The system contact chooser: it hands back only the one number the user taps, so no contacts permission is needed. */
    private val pickContact = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val uri = r.data?.data ?: return@registerForActivityResult
        val raw = runCatching {
            ctx.contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: return@registerForActivityResult
        if (!isAdded || type != Type.PHONE) return@registerForActivityResult
        val clean = raw.filter { it.isDigit() || it == '+' }
        if (clean.startsWith("+")) {
            val cc = codes.filter { clean.startsWith(it) }.maxByOrNull { it.length }
            if (cc != null) picked = cc to clean.removePrefix(cc)
            else { picked = null to clean.drop(1); snack("Pick this number's country code from the list.") }
        } else picked = null to clean.trimStart('0')
        if (isResumed) applyPicked()
    }

    override fun build(box: LinearLayout) {
        existing = if (id != 0L) Db.get(ctx).destination(id) else null
        val d = existing
        if (!built) { built = true
            method = d?.extra?.optString("method", "POST") ?: "POST"; authType = d?.extra?.optString("authType", "None") ?: "None"
            contentType = d?.extra?.optString("contentType", "application/json") ?: "application/json" }
        val title = (if (d != null) "Edit " else "Configure ") + when (type) { Type.EMAIL -> "Email"; Type.PHONE -> "Phone Number"; else -> "Webhook URL" }
        val remove = if (d != null) Ui.text(ctx, "Remove", 13f, true, R.color.ts_danger).apply {
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 8), Ui.dp(ctx, 12), Ui.dp(ctx, 8)); setOnClickListener { confirmDelete(d) } } else null
        header(title, back = true, trailing = remove)

        val (card, inner) = Ui.card(ctx)
        name = Ui.field(ctx, "Name", d?.label ?: when (type) { Type.EMAIL -> "Email"; Type.PHONE -> "Phone"; else -> "Webhook" }, "How you'll see it in the app")
        inner.addView(name.layout)
        when (type) {
            Type.EMAIL -> {
                email = Ui.field(ctx, "Destination Email Address *", d?.target ?: "", "Example: alerts@company.com. Separate several with commas.", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
                prefix = Ui.field(ctx, "Email Subject Prefix (optional)", d?.extra?.optString("subjectPrefix", "[SMS Forward]") ?: "[SMS Forward]")
                inner.addView(email.layout, Ui.lp(ctx, top = 8)); inner.addView(prefix.layout, Ui.lp(ctx, top = 8))
                if (!Config.smtpReady(ctx)) {
                    inner.addView(Ui.text(ctx, "One more step: emails are sent from your own mail account (Gmail, Outlook, Yahoo, Zoho or any other). Set it up once and every email destination uses it.", 12f, false, R.color.ts_warning), Ui.lp(ctx, top = 12))
                    inner.addView(Ui.small(ctx, "Set up email account") { act.openTab(R.id.nav_settings) }, Ui.lp(ctx, -2, -2, top = 4))
                }
            }
            Type.PHONE -> {
                val row = Ui.hbox(ctx, false)
                code = Spinner(ctx).apply { adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, codes) }
                val full = d?.target ?: ""
                val cc = codes.firstOrNull { full.startsWith(it) } ?: "+91"
                code.setSelection(codes.indexOf(cc))
                phone = Ui.field(ctx, "Destination Mobile Number *", full.removePrefix(cc).trim(), null, InputType.TYPE_CLASS_PHONE)
                row.addView(code, Ui.lp(ctx, Ui.dp(ctx, 100), Ui.dp(ctx, 56), end = 8)); row.addView(phone.layout, Ui.lp(ctx, 0, -2, 1f))
                inner.addView(row, Ui.lp(ctx, top = 8))
                applyPicked()
                inner.addView(Ui.small(ctx, "Choose from contacts") { pickContact.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }, Ui.lp(ctx, -2, -2, top = 4))
                inner.addView(Ui.muted(ctx, "Standard carrier SMS rates may apply when forwarding messages to another mobile number.", 11f), Ui.lp(ctx, top = 8))
            }
            else -> {
                url = Ui.field(ctx, "Webhook URL *", d?.target ?: "", "Must start with https://", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
                inner.addView(url.layout, Ui.lp(ctx, top = 8))
                inner.addView(Ui.text(ctx, "HTTP Method", 12f, true), Ui.lp(ctx, top = 12, bottom = 6))
                val mr = Ui.hbox(ctx)
                listOf("POST", "GET").forEach { m ->
                    mr.addView(Ui.button(ctx, m, method == m) { method = m; rebuild() }, Ui.lp(ctx, 0, Ui.dp(ctx, 44), 1f, end = 6))
                }
                inner.addView(mr)
            }
        }
        box.addView(card, Ui.lp(ctx, bottom = 12))

        if (type == Type.WEBHOOK) {
            val (ac, ai) = Ui.card(ctx)
            val ah = Ui.hbox(ctx); val at = Ui.vbox(ctx)
            at.addView(Ui.text(ctx, "Advanced Settings", 14f, true)); at.addView(Ui.muted(ctx, "Headers, authentication, payload & content-type", 11f))
            ah.addView(at, Ui.lp(ctx, 0, -2, 1f)); ah.addView(Ui.icon(ctx, R.drawable.ic_chevron, 18, R.color.ts_text_secondary).apply { rotation = if (advanced) 90f else 0f })
            ai.addView(ah); ac.setOnClickListener { advanced = !advanced; rebuild() }
            if (advanced) {
                ai.addView(Ui.text(ctx, "Authentication Type", 12f, true), Ui.lp(ctx, top = 14, bottom = 4))
                ai.addView(pick(listOf("None", "Bearer Token", "API Key"), authType) { authType = it; rebuild() })
                secret = Ui.field(ctx, if (authType == "Bearer Token") "Bearer Token" else "API Key",
                    "", if (d != null && Secrets.get(ctx, "dest_${d.id}").isNotEmpty()) "Stored (encrypted): ${Secrets.mask(Secrets.get(ctx, "dest_${d.id}"))}. Type a new value only to replace it." else null, password = true)
                if (authType != "None") ai.addView(secret.layout, Ui.lp(ctx, top = 10))
                ai.addView(Ui.text(ctx, "Content-Type", 12f, true), Ui.lp(ctx, top = 14, bottom = 4))
                ai.addView(pick(listOf("application/json", "application/x-www-form-urlencoded", "text/plain"), contentType) { contentType = it; rebuild() })
                headers = Ui.field(ctx, "Custom Headers", d?.extra?.optString("customHeaders", "") ?: "", "Name: value; Other-Name: value")
                ai.addView(headers.layout, Ui.lp(ctx, top = 10))
                payload = Ui.field(ctx, "Request Body / Payload Template", d?.extra?.optString("payloadTemplate", "")?.ifBlank { null } ?: "{\n  \"sender\": \"{{sender}}\",\n  \"message\": \"{{message}}\",\n  \"timestamp\": \"{{timestamp}}\"\n}",
                    "Use {{sender}}, {{message}}, {{timestamp}}", multiline = true)
                ai.addView(payload.layout, Ui.lp(ctx, top = 10))
            }
            box.addView(ac, Ui.lp(ctx, bottom = 12))
        }

        testText?.let { (ok, t) ->
            val (tc, ti) = Ui.card(ctx, Ui.col(ctx, if (ok) R.color.ts_success_container else R.color.ts_danger_container))
            ti.addView(Ui.text(ctx, t, 12f, true, if (ok) R.color.ts_success else R.color.ts_danger)); box.addView(tc, Ui.lp(ctx, bottom = 12)) }

        box.addView(Ui.button(ctx, if (type == Type.EMAIL) "Send Test Email" else if (type == Type.PHONE) "Test Configuration" else "Test Connection", false, tonal = true) { runTest() }, Ui.lp(ctx, bottom = 8))
        box.addView(Ui.button(ctx, "Save Destination") { save() })
    }

    /** Re-render while keeping what the user typed. */
    private fun rebuild() {
        val keep = snapshot(); render(); restore(keep)
    }
    private fun snapshot(): Map<String, String> = buildMap {
        runCatching { put("name", name.value) }
        runCatching { if (type == Type.EMAIL) { put("email", email.value); put("prefix", prefix.value) } }
        runCatching { if (type == Type.PHONE) { put("phone", phone.value); put("code", codes[code.selectedItemPosition]) } }
        runCatching { if (type == Type.WEBHOOK) { put("url", url.value); put("secret", secret.edit.text.toString()); put("headers", headers.value); put("payload", payload.edit.text.toString()) } }
    }
    private fun restore(m: Map<String, String>) {
        runCatching { m["name"]?.let { name.edit.setText(it) } }
        runCatching { m["email"]?.let { email.edit.setText(it) }; m["prefix"]?.let { prefix.edit.setText(it) } }
        runCatching { m["phone"]?.let { phone.edit.setText(it) }; m["code"]?.let { code.setSelection(codes.indexOf(it)) } }
        runCatching { m["url"]?.let { url.edit.setText(it) } }
        if (advanced) runCatching { m["secret"]?.let { secret.edit.setText(it) }; m["headers"]?.let { headers.edit.setText(it) }; m["payload"]?.let { payload.edit.setText(it) } }
    }

    private fun pick(options: List<String>, current: String, onPick: (String) -> Unit): View {
        val s = Spinner(ctx); s.adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, options)
        s.setSelection(options.indexOf(current).coerceAtLeast(0))
        var first = true
        s.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: android.widget.AdapterView<*>?, v: View?, pos: Int, i: Long) { if (first) { first = false; return }; if (options[pos] != current) onPick(options[pos]) }
            override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
        }
        return s
    }

    private fun collect(forTest: Boolean): Dest? {
        val label = name.value.ifEmpty { existing?.label ?: type.lowercase().replaceFirstChar { it.uppercase() } }
        val extra = JSONObject()
        val target: String
        when (type) {
            Type.EMAIL -> {
                target = email.value
                val addrs = target.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                if (addrs.isEmpty() || addrs.any { !android.util.Patterns.EMAIL_ADDRESS.matcher(it).matches() }) { email.layout.error = "Enter a valid email address"; return null }
                email.layout.error = null; extra.put("subjectPrefix", prefix.value)
            }
            Type.PHONE -> {
                val digits = phone.value.filter { it.isDigit() }
                if (digits.length < 6) { phone.layout.error = "Enter a valid mobile number"; return null }
                phone.layout.error = null; target = codes[code.selectedItemPosition] + digits
            }
            else -> {
                target = url.value
                if (!target.startsWith("https://")) { url.layout.error = "The address must start with https://"; return null }
                url.layout.error = null
                extra.put("method", method).put("authType", authType).put("contentType", contentType)
                if (advanced) { extra.put("customHeaders", headers.value); extra.put("payloadTemplate", payload.edit.text.toString().trim()) }
                else { extra.put("customHeaders", existing?.extra?.optString("customHeaders", "") ?: ""); extra.put("payloadTemplate", existing?.extra?.optString("payloadTemplate", "") ?: "") }
                if (forTest) extra.put("secretKey", "dest_test")
            }
        }
        return Dest(existing?.id ?: 0, type, label, existing?.active ?: true, existing?.lastTested ?: "", target, extra)
    }

    private fun runTest() {
        val d = collect(true) ?: return
        if (type == Type.WEBHOOK && advanced && authType != "None") Secrets.put(ctx, "dest_test", secret.edit.text.toString().ifEmpty { Secrets.get(ctx, "dest_${d.id}") })
        else if (type == Type.WEBHOOK) Secrets.put(ctx, "dest_test", Secrets.get(ctx, "dest_${d.id}"))
        testText = true to "Testing…"; val keep = snapshot(); render(); restore(keep)
        val app = ctx.applicationContext
        thread {
            val r = DeliveryWorker.test(app, d)
            Secrets.remove(app, "dest_test")
            if (existing != null && r.first) Db.get(app).saveDestination(existing!!.copy(lastTested = "Today, " + java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date())))
            activity?.runOnUiThread { if (isAdded && view != null) { testText = r; val k = snapshot(); render(); restore(k) } }
        }
    }

    private fun save() {
        val d = collect(false) ?: return
        val db = Db.get(ctx)
        val newId = db.saveDestination(d)
        if (type == Type.WEBHOOK) {
            if (authType == "None") Secrets.remove(ctx, "dest_$newId")
            else if (advanced && secret.edit.text.toString().isNotEmpty()) Secrets.put(ctx, "dest_$newId", secret.edit.text.toString())
        }
        var msg = "Destination saved"
        if (existing == null) {
            if (db.rules().isEmpty()) {
                db.saveRule(Rule(0, "Forward All SMS", true, emptySet(), "", "", true, listOf(newId)))
            } else msg = "Saved. Add it to a rule in the Rules tab to start forwarding."
        }
        android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
        act.back(); if (existing == null) act.back()
    }

    private fun confirmDelete(d: Dest) {
        MaterialAlertDialogBuilder(ctx).setTitle("Remove destination?").setMessage("${d.label} will stop receiving forwarded messages.")
            .setNegativeButton("Cancel", null).setPositiveButton("Remove") { _, _ ->
                Db.get(ctx).deleteDestination(d.id); Secrets.remove(ctx, "dest_${d.id}"); act.back() }.show()
    }
}
