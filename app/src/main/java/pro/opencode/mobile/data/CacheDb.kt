package pro.opencode.mobile.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

/**
 * Tiny cache on top of SQLite + files.
 *
 * Small values (session lists, models, MCP) live in the `kv` table. Large values
 * (message transcripts with tool output and base64 attachments easily exceed SQLite's
 * CursorWindow limit of ~2 MB) are stored as files in `filesDir/cache/`, and the table
 * keeps only a `@file:<name>` marker. Everything the app shows is cached here first,
 * so sessions and chats open instantly even before (or without) a network round-trip.
 */
class CacheDb(context: Context) : SQLiteOpenHelper(context.applicationContext, "ocv2_cache.db", null, 2) {

    private val dir: File = File(context.applicationContext.filesDir, "cache").apply { mkdirs() }
    private val fileMarker = "@file:"
    private val maxInlineChars = 200_000

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE kv (key TEXT PRIMARY KEY, value TEXT NOT NULL, updated INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // v1 transcripts could be tens of MB (inline base64 images/PDFs) and caused OOM on open.
            // Drop them once; refreshed transcripts now store attachments as local file refs.
            val keys = ArrayList<String>()
            runCatching {
                db.rawQuery("SELECT key FROM kv WHERE key LIKE ?", arrayOf("messages:%")).use { c ->
                    while (c.moveToNext()) keys.add(c.getString(0))
                }
            }
            keys.forEach { key -> runCatching { fileFor(key).delete() } }
            db.delete("kv", "key LIKE ?", arrayOf("messages:%"))
            db.delete("kv", "key LIKE ?", arrayOf("messages_meta:%"))
        }
    }

    private fun fileFor(key: String): File {
        val safe = SAFE_KEY_REGEX.replace(key, "_").take(80)
        return File(dir, "${safe}_${Integer.toHexString(key.hashCode())}.txt")
    }

    private companion object {
        val SAFE_KEY_REGEX = Regex("[^A-Za-z0-9._-]")
    }

    @Synchronized
    fun put(key: String, value: String) {
        val file = fileFor(key)
        val stored = if (value.length > maxInlineChars) {
            runCatching { file.writeText(value, Charsets.UTF_8) }.isSuccess
        } else false
        val cv = ContentValues().apply {
            put("key", key)
            if (stored) {
                put("value", fileMarker + file.name)
            } else {
                runCatching { file.delete() }
                put("value", value)
            }
            put("updated", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("kv", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun get(key: String): String? {
        val raw = try {
            readableDatabase.rawQuery("SELECT value FROM kv WHERE key = ?", arrayOf(key)).use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            // Oversized legacy row (SQLiteBlobTooBigException) or a corrupted cache: treat as a miss.
            return null
        } ?: return null
        if (raw.startsWith(fileMarker)) {
            val f = File(dir, raw.removePrefix(fileMarker))
            return runCatching { if (f.exists()) f.readText(Charsets.UTF_8) else null }.getOrNull()
        }
        return raw
    }

    @Synchronized
    fun remove(key: String) {
        writableDatabase.delete("kv", "key = ?", arrayOf(key))
        runCatching { fileFor(key).delete() }
    }

    @Synchronized
    fun keys(prefix: String): List<String> {
        val out = ArrayList<String>()
        runCatching {
            readableDatabase.rawQuery("SELECT key FROM kv WHERE key LIKE ? ORDER BY updated DESC", arrayOf("$prefix%")).use { c ->
                while (c.moveToNext()) out.add(c.getString(0))
            }
        }
        return out
    }

    @Synchronized
    fun removePrefix(prefix: String) {
        writableDatabase.delete("kv", "key LIKE ?", arrayOf("$prefix%"))
        dir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    @Synchronized
    fun clear() {
        writableDatabase.delete("kv", null, null)
        dir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    @Synchronized
    fun approximateBytes(): Long {
        val dbBytes = try {
            readableDatabase.rawQuery("SELECT COALESCE(SUM(LENGTH(value)), 0) FROM kv", null).use { c ->
                if (c.moveToFirst()) c.getLong(0) else 0L
            }
        } catch (_: Exception) {
            0L
        }
        val fileBytes = dir.listFiles()?.sumOf { it.length() } ?: 0L
        return dbBytes + fileBytes
    }
}
