package com.testsigma.smsforwarder

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

class NexApp : Application() {
    override fun onCreate() {
        super.onCreate()
        applyTheme(Config.theme(this))
        Secrets.warmUp(this)
    }
    companion object {
        fun applyTheme(mode: String) = AppCompatDelegate.setDefaultNightMode(when (mode) {
            "light" -> AppCompatDelegate.MODE_NIGHT_NO; "dark" -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM })
    }
}
