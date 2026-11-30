package com.testsigma.smsforwarder

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small capped on-device log so you can see what was received and forwarded. */
object EventLog {
    private const val MAX = 100
    private val lock = Any()

    fun add(c: Context, line: String) = synchronized(lock) {
        val f = File(c.filesDir, "events.log")
        val ts = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
        val lines = (if (f.exists()) f.readLines() else emptyList()) + "$ts  $line"
        f.writeText(lines.takeLast(MAX).joinToString("\n"))
    }

    fun read(c: Context): String = synchronized(lock) {
        val f = File(c.filesDir, "events.log")
        if (f.exists()) f.readLines().asReversed().joinToString("\n") else "(no events yet)"
    }

    fun clear(c: Context) = synchronized(lock) { File(c.filesDir, "events.log").delete() }
}
