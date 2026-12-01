package com.testsigma.smsforwarder

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

/** Local store for destinations, rules, messages and per-destination deliveries. */
class Db private constructor(c: Context) : SQLiteOpenHelper(c.applicationContext, "nex.db", null, 1) {

    override fun onCreate(d: SQLiteDatabase) {
        d.execSQL("CREATE TABLE destinations(id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT, label TEXT, active INTEGER, last_tested TEXT, target TEXT, extra TEXT)")
        d.execSQL("CREATE TABLE rules(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, all_incoming INTEGER, triggers TEXT, sender_filter TEXT, keyword_filter TEXT, active INTEGER, dest_ids TEXT)")
        d.execSQL("CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT, sender TEXT, body TEXT, received_at INTEGER)")
        d.execSQL("CREATE TABLE deliveries(id INTEGER PRIMARY KEY AUTOINCREMENT, message_id INTEGER, dest_id INTEGER, dest_label TEXT, dest_type TEXT, status TEXT, attempts INTEGER, friendly_error TEXT, technical_log TEXT, delivered_at INTEGER)")
    }
    override fun onUpgrade(d: SQLiteDatabase, o: Int, n: Int) {}

    // ---- destinations
    private fun dest(c: Cursor) = Dest(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3) == 1,
        c.getString(4) ?: "", c.getString(5) ?: "", JSONObject(c.getString(6) ?: "{}"))

    fun destinations(): List<Dest> = readableDatabase.rawQuery(
        "SELECT id,type,label,active,last_tested,target,extra FROM destinations ORDER BY id", null).use { c ->
        buildList { while (c.moveToNext()) add(dest(c)) } }

    fun destination(id: Long): Dest? = readableDatabase.rawQuery(
        "SELECT id,type,label,active,last_tested,target,extra FROM destinations WHERE id=?", arrayOf("$id")).use { c ->
        if (c.moveToFirst()) dest(c) else null }

    fun saveDestination(d: Dest): Long {
        val v = ContentValues().apply {
            put("type", d.type); put("label", d.label); put("active", if (d.active) 1 else 0)
            put("last_tested", d.lastTested); put("target", d.target); put("extra", d.extra.toString())
        }
        val id = if (d.id == 0L) writableDatabase.insert("destinations", null, v)
        else { writableDatabase.update("destinations", v, "id=?", arrayOf("${d.id}")); d.id }
        changed(); return id
    }

    fun deleteDestination(id: Long) {
        writableDatabase.delete("destinations", "id=?", arrayOf("$id"))
        rules().forEach { r -> if (id in r.destIds) saveRule(r.copy(destIds = r.destIds - id)) }
        changed()
    }

    // ---- rules
    private fun rule(c: Cursor) = Rule(c.getLong(0), c.getString(1), c.getInt(2) == 1,
        (c.getString(3) ?: "").split(",").filter { it.isNotEmpty() }.toSet(), c.getString(4) ?: "", c.getString(5) ?: "",
        c.getInt(6) == 1, (c.getString(7) ?: "").split(",").mapNotNull { it.toLongOrNull() })

    fun rules(): List<Rule> = readableDatabase.rawQuery(
        "SELECT id,name,all_incoming,triggers,sender_filter,keyword_filter,active,dest_ids FROM rules ORDER BY id", null).use { c ->
        buildList { while (c.moveToNext()) add(rule(c)) } }

    fun saveRule(r: Rule): Long {
        val v = ContentValues().apply {
            put("name", r.name); put("all_incoming", if (r.all) 1 else 0); put("triggers", r.triggers.joinToString(","))
            put("sender_filter", r.senderFilter); put("keyword_filter", r.keywordFilter)
            put("active", if (r.active) 1 else 0); put("dest_ids", r.destIds.joinToString(","))
        }
        val id = if (r.id == 0L) writableDatabase.insert("rules", null, v)
        else { writableDatabase.update("rules", v, "id=?", arrayOf("${r.id}")); r.id }
        changed(); return id
    }

    fun deleteRule(id: Long) { writableDatabase.delete("rules", "id=?", arrayOf("$id")); changed() }

    // ---- messages & deliveries
    fun addMessage(sender: String, body: String, at: Long): Long =
        writableDatabase.insert("messages", null, ContentValues().apply {
            put("sender", sender); put("body", body); put("received_at", at) })

    fun addDelivery(messageId: Long, d: Dest): Long =
        writableDatabase.insert("deliveries", null, ContentValues().apply {
            put("message_id", messageId); put("dest_id", d.id); put("dest_label", d.label); put("dest_type", d.type)
            put("status", St.PENDING); put("attempts", 0); put("friendly_error", ""); put("technical_log", ""); put("delivered_at", 0) })

    private fun delivery(c: Cursor) = Delivery(c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3) ?: "", c.getString(4) ?: "",
        c.getString(5) ?: St.PENDING, c.getInt(6), c.getString(7) ?: "", c.getString(8) ?: "", c.getLong(9))
    private val dCols = "id,message_id,dest_id,dest_label,dest_type,status,attempts,friendly_error,technical_log,delivered_at"

    fun delivery(id: Long): Delivery? = readableDatabase.rawQuery("SELECT $dCols FROM deliveries WHERE id=?", arrayOf("$id")).use { c ->
        if (c.moveToFirst()) delivery(c) else null }

    fun updateDelivery(id: Long, status: String, attempts: Int, friendly: String, tech: String, at: Long) {
        writableDatabase.update("deliveries", ContentValues().apply {
            put("status", status); put("attempts", attempts); put("friendly_error", friendly)
            put("technical_log", tech); put("delivered_at", at) }, "id=?", arrayOf("$id"))
        changed()
    }

    private fun deliveriesFor(ids: List<Long>): Map<Long, List<Delivery>> {
        if (ids.isEmpty()) return emptyMap()
        return readableDatabase.rawQuery("SELECT $dCols FROM deliveries WHERE message_id IN (${ids.joinToString(",")}) ORDER BY id", null)
            .use { c -> buildList { while (c.moveToNext()) add(delivery(c)) } }.groupBy { it.messageId }
    }

    fun messages(limit: Int = 300): List<MessageRow> {
        val raw = readableDatabase.rawQuery("SELECT id,sender,body,received_at FROM messages ORDER BY id DESC LIMIT $limit", null).use { c ->
            buildList { while (c.moveToNext()) add(listOf(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3))) } }
        val ds = deliveriesFor(raw.map { it[0] as Long })
        return raw.map { MessageRow(it[0] as Long, it[1] as String, it[2] as String, it[3] as Long, ds[it[0] as Long] ?: emptyList()) }
    }

    fun message(id: Long): MessageRow? = readableDatabase.rawQuery("SELECT id,sender,body,received_at FROM messages WHERE id=?", arrayOf("$id")).use { c ->
        if (!c.moveToFirst()) null else MessageRow(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3), deliveriesFor(listOf(id))[id] ?: emptyList()) }

    fun purgeOlderThan(ms: Long) {
        writableDatabase.execSQL("DELETE FROM deliveries WHERE message_id IN (SELECT id FROM messages WHERE received_at < $ms)")
        writableDatabase.execSQL("DELETE FROM messages WHERE received_at < $ms"); changed()
    }

    fun clearMessages() { writableDatabase.execSQL("DELETE FROM deliveries"); writableDatabase.execSQL("DELETE FROM messages"); changed() }

    companion object {
        @Volatile private var inst: Db? = null
        fun get(c: Context): Db = inst ?: synchronized(this) { inst ?: Db(c).also { inst = it } }
        val listeners = CopyOnWriteArrayList<() -> Unit>()
        private val main = Handler(Looper.getMainLooper())
        fun changed() { main.post { listeners.forEach { it() } } }
    }
}
