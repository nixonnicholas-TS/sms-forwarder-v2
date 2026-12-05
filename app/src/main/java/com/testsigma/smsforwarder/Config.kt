package com.testsigma.smsforwarder

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** App-wide settings, readable from the receiver with no UI running. */
object Config {
    private fun p(c: Context) = c.getSharedPreferences("nex", Context.MODE_PRIVATE)
    fun enabled(c: Context) = p(c).getBoolean("enabled", true)
    fun setEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("enabled", v).apply()
    fun setupDone(c: Context) = p(c).getBoolean("setupDone", false)
    fun setSetupDone(c: Context) = p(c).edit().putBoolean("setupDone", true).apply()
    fun notifyOnFail(c: Context) = p(c).getBoolean("notify", true)
    fun setNotifyOnFail(c: Context, v: Boolean) = p(c).edit().putBoolean("notify", v).apply()
    fun includeSender(c: Context) = p(c).getBoolean("incSender", true)
    fun setIncludeSender(c: Context, v: Boolean) = p(c).edit().putBoolean("incSender", v).apply()
    fun includeTime(c: Context) = p(c).getBoolean("incTime", true)
    fun setIncludeTime(c: Context, v: Boolean) = p(c).edit().putBoolean("incTime", v).apply()
    fun retentionDays(c: Context) = p(c).getInt("retention", 30)
    fun setRetentionDays(c: Context, v: Int) = p(c).edit().putInt("retention", v).apply()
    fun alwaysOn(c: Context) = p(c).getBoolean("alwaysOn", false)
    fun setAlwaysOn(c: Context, v: Boolean) = p(c).edit().putBoolean("alwaysOn", v).apply()
    fun theme(c: Context) = p(c).getString("theme", "system") ?: "system"
    fun setTheme(c: Context, v: String) = p(c).edit().putString("theme", v).apply()

    // Shared SMTP account used by every email destination
    fun smtpHost(c: Context) = p(c).getString("smtpHost", "") ?: ""
    fun smtpPort(c: Context) = p(c).getString("smtpPort", "465") ?: "465"
    fun smtpUser(c: Context) = p(c).getString("smtpUser", "") ?: ""
    fun saveSmtp(c: Context, host: String, port: String, user: String) =
        p(c).edit().putString("smtpHost", host.trim()).putString("smtpPort", port.trim().ifEmpty { "465" }).putString("smtpUser", user.trim()).apply()
    fun smtpReady(c: Context) = smtpHost(c).isNotEmpty()
}

/** Tokens and passwords, kept in Android Keystore-backed encrypted storage. */
object Secrets {
    @Volatile private var cached: android.content.SharedPreferences? = null
    private fun p(c: Context): android.content.SharedPreferences = cached ?: synchronized(this) {
        cached ?: try {
            val key = MasterKey.Builder(c.applicationContext).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(c.applicationContext, "nex_secrets", key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
        } catch (e: Exception) { c.applicationContext.getSharedPreferences("nex_secrets_fallback", Context.MODE_PRIVATE) }
            .also { cached = it }
    }

    /** Creating the keystore-backed store can be slow on first run, so do it off the UI thread at startup. */
    fun warmUp(c: Context) { Thread { p(c) }.start() }
    fun get(c: Context, key: String) = p(c).getString(key, "") ?: ""
    fun put(c: Context, key: String, v: String) = p(c).edit().putString(key, v).apply()
    fun remove(c: Context, key: String) = p(c).edit().remove(key).apply()
    fun mask(v: String) = if (v.isEmpty()) "" else "••••••••" + v.takeLast(4)
}
