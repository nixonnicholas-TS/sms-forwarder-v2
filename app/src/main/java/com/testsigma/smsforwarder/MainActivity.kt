package com.testsigma.smsforwarder

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var enabled: CheckBox
    private lateinit var url: EditText
    private lateinit var auth: EditText
    private lateinit var numbers: EditText
    private lateinit var senders: EditText
    private lateinit var text: EditText
    private lateinit var status: TextView
    private lateinit var log: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 30, 40, 30) }

        fun label(t: String) = TextView(this).apply { this.text = t; setPadding(0, 24, 0, 0) }
        fun field(hint: String, type: Int = InputType.TYPE_CLASS_TEXT) =
            EditText(this).apply { this.hint = hint; inputType = type; setSingleLine(true) }

        status = TextView(this).apply { textSize = 14f }
        enabled = CheckBox(this).apply { this.text = "Forwarding enabled" }
        url = field("https://example.com/sms-hook", InputType.TYPE_TEXT_VARIATION_URI)
        auth = field("Optional: token, or Header-Name: value")
        numbers = field("+911234567890, +14155550123", InputType.TYPE_CLASS_PHONE)
        senders = field("e.g. HDFCBK, AX-ICICI  (blank = all)")
        text = field("Optional regex, e.g. OTP|\\d{6}  (blank = all)")

        val save = Button(this).apply { this.text = "Save"; setOnClickListener { save() } }
        val perms = Button(this).apply { this.text = "1. Grant SMS & notification permissions"; setOnClickListener { askPermissions() } }
        val battery = Button(this).apply { this.text = "2. Allow background running (battery)"; setOnClickListener { askBattery() } }
        val test = Button(this).apply { this.text = "Send test webhook"; setOnClickListener { testWebhook() } }
        val refresh = Button(this).apply { this.text = "Refresh log"; setOnClickListener { refreshAll() } }
        log = TextView(this).apply { textSize = 11f; typeface = android.graphics.Typeface.MONOSPACE; setTextIsSelectable(true) }

        listOf(
            status, perms, battery, enabled,
            label("Webhook URL (HTTPS, receives JSON POST)"), url,
            label("Webhook auth (optional)"), auth,
            label("Forward SMS to numbers (optional, comma separated)"), numbers,
            label("Only forward from senders containing"), senders,
            label("Only forward if message matches"), text,
            save, test, label("Event log"), refresh, log,
        ).forEach { root.addView(it) }
        setContentView(ScrollView(this).apply { addView(root) })

        enabled.isChecked = Config.enabled(this)
        url.setText(Config.webhookUrl(this))
        auth.setText(Config.authHeader(this))
        numbers.setText(Config.forwardNumbers(this))
        senders.setText(Config.senderFilter(this))
        text.setText(Config.textFilter(this))
    }

    override fun onResume() { super.onResume(); refreshAll() }

    private fun save() {
        val u = url.text.toString().trim()
        if (u.isNotEmpty() && !u.startsWith("https://")) {
            Toast.makeText(this, "Webhook URL must start with https://", Toast.LENGTH_LONG).show(); return
        }
        Config.save(this, enabled.isChecked, u, auth.text.toString(), numbers.text.toString(),
            senders.text.toString(), text.text.toString())
        Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
        refreshAll()
    }

    private fun askPermissions() {
        val p = mutableListOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.SEND_SMS)
        if (Build.VERSION.SDK_INT >= 33) p += Manifest.permission.POST_NOTIFICATIONS
        requestPermissions(p.toTypedArray(), 1)
    }

    private fun askBattery() {
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            Toast.makeText(this, "Already unrestricted", Toast.LENGTH_SHORT).show(); return
        }
        startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
    }

    private fun testWebhook() {
        save()
        val u = Config.webhookUrl(this)
        if (u.isEmpty()) { Toast.makeText(this, "Set a webhook URL first", Toast.LENGTH_SHORT).show(); return }
        thread {
            val msg = try {
                val code = ForwardWorker.postWebhook(u, Config.authHeader(this), "TEST", "Test message from SMS Forwarder v2", System.currentTimeMillis())
                "TEST webhook -> HTTP $code"
            } catch (e: Exception) { "TEST webhook error: ${e.message}" }
            EventLog.add(this, msg)
            runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show(); refreshAll() }
        }
    }

    private fun refreshAll() {
        fun ok(b: Boolean) = if (b) "OK" else "MISSING"
        val smsOk = checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
        val sendOk = checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        val batt = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        status.text = "Receive SMS: ${ok(smsOk)}   Send SMS: ${ok(sendOk)}   Unrestricted battery: ${ok(batt)}"
        log.text = EventLog.read(this)
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(code, p, r); refreshAll()
    }
}
