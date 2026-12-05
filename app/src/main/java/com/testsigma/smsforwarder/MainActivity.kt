package com.testsigma.smsforwarder

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.google.android.material.bottomnavigation.BottomNavigationView
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {
    private lateinit var nav: BottomNavigationView
    private var syncing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        KeepAliveService.sync(this)
        super.onCreate(savedInstanceState)
        Migration.run(this)
        setContentView(R.layout.activity_main)
        nav = findViewById(R.id.nav)
        nav.visibility = if (Config.setupDone(this)) View.VISIBLE else View.GONE
        val root = findViewById<View>(R.id.root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            root.setPadding(0, bars.top, 0, if (ime.bottom > 0) ime.bottom else 0)
            nav.setPadding(0, 0, 0, if (ime.bottom > 0) 0 else bars.bottom)
            insets
        }
        nav.setOnItemSelectedListener {
            if (!syncing) goTab(when (it.itemId) {
                R.id.nav_rules -> RulesScreen(); R.id.nav_logs -> LogsScreen(); R.id.nav_settings -> SettingsScreen(); else -> DashboardScreen() })
            true
        }
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("purge", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<PurgeWorker>(1, TimeUnit.DAYS).build())
        if (savedInstanceState == null) {
            if (Config.setupDone(this)) goTab(DashboardScreen()) else showSetup()
        }
    }

    fun showSetup() { nav.visibility = View.GONE; replaceRoot(SetupScreen()) }
    fun finishSetup() { Config.setSetupDone(this); nav.visibility = View.VISIBLE; selectTab(R.id.nav_home); goTab(DashboardScreen()) }

    private fun selectTab(id: Int) { syncing = true; nav.selectedItemId = id; syncing = false }

    private fun replaceRoot(f: Fragment) {
        supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        supportFragmentManager.beginTransaction().replace(R.id.content, f).commit()
    }

    fun goTab(f: Fragment) { nav.visibility = View.VISIBLE; replaceRoot(f) }

    fun openTab(id: Int) { selectTab(id); nav.menu.findItem(id).let { nav.selectedItemId = id } }

    fun push(f: Fragment) {
        supportFragmentManager.beginTransaction().replace(R.id.content, f).addToBackStack(null).commit()
    }

    fun back() { supportFragmentManager.popBackStack() }
}
