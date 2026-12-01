package com.testsigma.smsforwarder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {
    private val green = Color.parseColor("#16A34A")
    private val amber = Color.parseColor("#D97706")
    private val grey = Color.parseColor("#9E9E9E")

    private lateinit var enabled: MaterialSwitch
    private lateinit var url: TextInputEditText
    private lateinit var auth: TextInputEditText
    private lateinit var numbers: TextInputEditText
    private lateinit var senders: TextInputEditText
    private lateinit var text: TextInputEditText
    private lateinit var urlLayout: TextInputLayout

    private var syncing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val root = findViewById<View>(R.id.root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        enabled = findViewById(R.id.enabled)
        url = findViewById(R.id.url)
        auth = findViewById(R.id.auth)
        numbers = findViewById(R.id.numbers)
        senders = findViewById(R.id.senders)
        text = findViewById(R.id.text)
        urlLayout = findViewById(R.id.urlLayout)

        url.setText(Config.webhookUrl(this))
        auth.setText(Config.authHeader(this))
        numbers.setText(Config.forwardNumbers(this))
        senders.setText(Config.senderFilter(this))
        text.setText(Config.textFilter(this))
        enabled.isChecked = Config.enabled(this)

        // The on/off switch applies instantly; everything else applies on "Save settings".
        enabled.setOnCheckedChangeListener { _, on ->
            if (syncing) return@setOnCheckedChangeListener
            Config.save(this, on, Config.webhookUrl(this), Config.authHeader(this),
                Config.forwardNumbers(this), Config.senderFilter(this), Config.textFilter(this))
            refresh()
        }

        findViewById<MaterialButton>(R.id.save).setOnClickListener { save(showMessage = true) }
        findViewById<MaterialButton>(R.id.test).setOnClickListener { testWebhook() }
        findViewById<MaterialButton>(R.id.refresh).setOnClickListener { refresh() }
        findViewById<MaterialButton>(R.id.clear).setOnClickListener { EventLog.clear(this); refresh() }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun snack(msg: String) = Snackbar.make(findViewById(R.id.root), msg, Snackbar.LENGTH_LONG).show()

    private fun save(showMessage: Boolean): Boolean {
        val u = url.text.toString().trim()
        if (u.isNotEmpty() && !u.startsWith("https://")) {
            urlLayout.error = "The address must start with https://"
            return false
        }
        urlLayout.error = null
        Config.save(this, enabled.isChecked, u, auth.text.toString(), numbers.text.toString(),
            senders.text.toString(), text.text.toString())
        if (showMessage) snack("Settings saved")
        refresh()
        return true
    }

    private fun smsGranted() =
        checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED

    private fun batteryOk() = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    private fun askPermissions() {
        val p = mutableListOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.SEND_SMS)
        if (Build.VERSION.SDK_INT >= 33) p += Manifest.permission.POST_NOTIFICATIONS
        requestPermissions(p.toTypedArray(), 1)
    }

    private fun askBattery() {
        startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
    }

    private fun testWebhook() {
        if (!save(showMessage = false)) return
        val u = Config.webhookUrl(this)
        if (u.isEmpty()) { urlLayout.error = "Enter your webhook address first"; return }
        snack("Sending test…")
        thread {
            val msg = try {
                val code = ForwardWorker.postWebhook(u, Config.authHeader(this), "TEST",
                    "Test message from SMS Forwarder", System.currentTimeMillis())
                if (code in 200..299) "Test sent ✓ (HTTP $code)" else "Webhook answered with HTTP $code"
            } catch (e: Exception) { "Could not reach the webhook: ${e.message}" }
            EventLog.add(this, msg)
            runOnUiThread { snack(msg); refresh() }
        }
    }

    private fun setStep(id: Int, n: Int, done: Boolean, title: String, desc: String, action: String?, onClick: () -> Unit) {
        val row = findViewById<View>(id)
        val badge = row.findViewById<TextView>(R.id.badge)
        badge.text = if (done) "✓" else n.toString()
        badge.setTextColor(if (done) Color.WHITE else grey)
        badge.setBackgroundResource(if (done) R.drawable.badge_done else R.drawable.badge_todo)
        row.findViewById<TextView>(R.id.title).text = title
        row.findViewById<TextView>(R.id.desc).text = desc
        val btn = row.findViewById<MaterialButton>(R.id.action)
        if (done || action == null) btn.visibility = View.GONE
        else { btn.visibility = View.VISIBLE; btn.text = action; btn.setOnClickListener { onClick() } }
    }

    private fun refresh() {
        val sms = smsGranted()
        val batt = batteryOk()
        val dest = Config.webhookUrl(this).isNotEmpty() || Config.forwardNumbers(this).isNotEmpty()
        val on = Config.enabled(this)

        setStep(R.id.step1, 1, sms, "Allow SMS access",
            if (sms) "Granted" else "Needed to receive and forward messages", "Allow") { askPermissions() }
        setStep(R.id.step2, 2, batt, "Allow background running",
            if (batt) "Granted" else "Keeps forwarding reliable when the screen is off", "Allow") { askBattery() }
        setStep(R.id.step3, 3, dest, "Choose where to send",
            if (dest) "Destination saved" else "Enter a webhook address or a phone number below", null) {}

        syncing = true; enabled.isChecked = on; syncing = false

        val ready = sms && dest
        val dot = findViewById<View>(R.id.statusDot).background.mutate() as GradientDrawable
        val title = findViewById<TextView>(R.id.statusTitle)
        val sub = findViewById<TextView>(R.id.statusText)
        when {
            !on -> { dot.setColor(grey); title.text = "Paused"; sub.text = "Forwarding is switched off" }
            !ready -> {
                dot.setColor(amber); title.text = "Setup needed"
                sub.text = listOfNotNull(if (!sms) "allow SMS access" else null,
                    if (!dest) "choose where to send" else null).joinToString(" and ").replaceFirstChar { it.uppercase() }
            }
            !batt -> { dot.setColor(amber); title.text = "Almost ready"
                sub.text = "Allow background running so it keeps working when the screen is off" }
            else -> { dot.setColor(green); title.text = "Active"; sub.text = "Forwarding every matching SMS, even when the app is closed" }
        }

        findViewById<TextView>(R.id.statReceived).text = Config.count(this, "received").toString()
        findViewById<TextView>(R.id.statForwarded).text = Config.count(this, "forwarded").toString()

        val log = EventLog.read(this)
        findViewById<TextView>(R.id.log).text =
            if (log.isBlank() || log.startsWith("(no events")) "Nothing yet. Messages you receive will appear here."
            else log.lines().take(20).joinToString("\n")
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(code, p, r)
        refresh()
    }
}
