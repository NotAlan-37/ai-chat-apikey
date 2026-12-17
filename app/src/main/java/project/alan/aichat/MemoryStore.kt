package project.alan.aichat

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class CoreEntry(val key: String, val content: String, val updatedAt: Long)

data class MemoryNote(
    val id: Long,
    val sessionId: String,
    val title: String,
    val content: String,
    val tags: String,
    val createdAt: Long,
    val updatedAt: Long
)

/**
 * Memori lokal berlapis dua di SQLite (tanpa library tambahan supaya APK tetap ringan):
 * 1. core_memory  : fakta permanen, selalu dimasukkan ke system prompt (maks ~1000 karakter).
 * 2. session_notes: catatan proyek/keputusan, tidak pernah dimuat semua ke prompt;
 *                   hanya dicari lewat LIKE saat model memanggil search_notes/list_recent_notes.
 */
class MemoryStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "bloom_memory.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS core_memory (" +
                "`key` TEXT PRIMARY KEY, content TEXT, updated_at INTEGER)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS session_notes (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, session_id TEXT, title TEXT, content TEXT, " +
                "tags TEXT, created_at INTEGER, updated_at INTEGER)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_notes_updated ON session_notes(updated_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Versi pertama; tabel baru akan ditangani di sini kalau skema berubah.
    }

    @Synchronized
    fun coreAll(): List<CoreEntry> {
        val out = mutableListOf<CoreEntry>()
        runCatching {
            readableDatabase.query(
                "core_memory", arrayOf("key", "content", "updated_at"),
                null, null, null, null, "updated_at ASC"
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(CoreEntry(c.getString(0) ?: "", c.getString(1) ?: "", c.getLong(2)))
                }
            }
        }
        return out
    }

    /** Blok memori inti siap tempel ke system prompt; total dibatasi [limit] karakter. */
    @Synchronized
    fun coreText(limit: Int = 1000): String {
        val all = coreAll().filter { it.key.isNotBlank() && it.content.isNotBlank() }
        if (all.isEmpty()) return ""
        val sb = StringBuilder()
        for (e in all) {
            val line = "- " + e.key.trim() + ": " + e.content.trim().replace(Regex("\\s+"), " ")
            if (sb.isEmpty()) {
                if (line.length > limit) {
                    sb.append(line.take(limit - 1)).append("…")
                    break
                }
                sb.append(line)
            } else if (sb.length + 1 + line.length <= limit) {
                sb.append("\n").append(line)
            } else {
                val remain = limit - sb.length - 1
                if (remain > 12) sb.append("\n").append(line.take(remain - 1)).append("…")
                break
            }
        }
        return sb.toString()
    }

    @Synchronized
    fun upsertCore(key: String, content: String): Boolean {
        val k = key.trim()
        if (k.isBlank()) return false
        val c = content.trim()
        if (c.isBlank()) return deleteCore(k)
        val cv = ContentValues().apply {
            put("key", k)
            put("content", c)
            put("updated_at", System.currentTimeMillis())
        }
        return writableDatabase.insertWithOnConflict("core_memory", null, cv, SQLiteDatabase.CONFLICT_REPLACE) >= 0
    }

    @Synchronized
    fun deleteCore(key: String): Boolean =
        writableDatabase.delete("core_memory", "`key` = ?", arrayOf(key.trim())) > 0

    @Synchronized
    fun saveNote(sessionId: String, title: String, content: String, tags: String = ""): Long {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("session_id", sessionId)
            put("title", title.trim().ifBlank { "Catatan tanpa judul" })
            put("content", content.trim())
            put("tags", tags.trim())
            put("created_at", now)
            put("updated_at", now)
        }
        return writableDatabase.insert("session_notes", null, cv)
    }

    @Synchronized
    fun updateNote(id: Long, title: String, content: String, tags: String = ""): Boolean {
        val cv = ContentValues().apply {
            put("title", title.trim().ifBlank { "Catatan tanpa judul" })
            put("content", content.trim())
            put("tags", tags.trim())
            put("updated_at", System.currentTimeMillis())
        }
        return writableDatabase.update("session_notes", cv, "id = ?", arrayOf(id.toString())) > 0
    }

    @Synchronized
    fun deleteNote(id: Long): Boolean =
        writableDatabase.delete("session_notes", "id = ?", arrayOf(id.toString())) > 0

    @Synchronized
    fun searchNotes(query: String, limit: Int = 8): List<MemoryNote> {
        val q = query.trim().lowercase()
        val lim = limit.coerceIn(1, 40)
        val out = mutableListOf<MemoryNote>()
        runCatching {
            val db = readableDatabase
            val c = if (q.isBlank()) {
                db.query(
                    "session_notes", null, null, null, null, null, "updated_at DESC", lim.toString()
                )
            } else {
                db.query(
                    "session_notes", null,
                    "instr(lower(title), ?) > 0 OR instr(lower(content), ?) > 0 OR instr(lower(tags), ?) > 0",
                    arrayOf(q, q, q), null, null, "updated_at DESC", lim.toString()
                )
            }
            c.use { cur -> while (cur.moveToNext()) out.add(readNote(cur)) }
        }
        return out
    }

    @Synchronized
    fun recentNotes(limit: Int = 8): List<MemoryNote> = searchNotes("", limit)

    @Synchronized
    fun noteCount(): Int {
        var n = 0
        runCatching {
            readableDatabase.rawQuery("SELECT COUNT(*) FROM session_notes", null).use { c ->
                if (c.moveToFirst()) n = c.getInt(0)
            }
        }
        return n
    }

    @Synchronized
    fun wipe() {
        runCatching {
            val db = writableDatabase
            db.delete("core_memory", null, null)
            db.delete("session_notes", null, null)
        }
    }

    private fun readNote(c: android.database.Cursor): MemoryNote = MemoryNote(
        id = c.getLong(c.getColumnIndexOrThrow("id")),
        sessionId = c.getString(c.getColumnIndexOrThrow("session_id")) ?: "",
        title = c.getString(c.getColumnIndexOrThrow("title")) ?: "",
        content = c.getString(c.getColumnIndexOrThrow("content")) ?: "",
        tags = c.getString(c.getColumnIndexOrThrow("tags")) ?: "",
        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
        updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"))
    )
}
