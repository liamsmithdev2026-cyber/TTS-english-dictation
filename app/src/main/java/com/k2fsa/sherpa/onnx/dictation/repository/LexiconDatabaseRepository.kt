package com.k2fsa.sherpa.onnx.dictation.repository

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

data class LexiconEntry(
    val text: String,
    val phonetic: String = "",
    val meaning: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

object LexiconDatabaseRepository {
    private const val TAG = "LexiconDatabaseRepo"
    private const val DB_NAME = "lexicon_store.db"
    private const val DB_VERSION = 1

    private const val TABLE_WORDS = "table_words"
    private const val TABLE_PHRASES = "table_phrases"

    private const val COL_TEXT = "text"
    private const val COL_PHONETIC = "phonetic"
    private const val COL_MEANING = "meaning"
    private const val COL_UPDATED_AT = "updated_at"

    private var dbHelper: DBHelper? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _wordsCountFlow = MutableStateFlow(0)
    val wordsCountFlow: StateFlow<Int> = _wordsCountFlow.asStateFlow()

    private val _phrasesCountFlow = MutableStateFlow(0)
    val phrasesCountFlow: StateFlow<Int> = _phrasesCountFlow.asStateFlow()

    private class DBHelper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_WORDS (
                    $COL_TEXT TEXT PRIMARY KEY,
                    $COL_PHONETIC TEXT,
                    $COL_MEANING TEXT,
                    $COL_UPDATED_AT INTEGER
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_PHRASES (
                    $COL_TEXT TEXT PRIMARY KEY,
                    $COL_PHONETIC TEXT,
                    $COL_MEANING TEXT,
                    $COL_UPDATED_AT INTEGER
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_words_text ON $TABLE_WORDS($COL_TEXT)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_phrases_text ON $TABLE_PHRASES($COL_TEXT)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            // 保留数据无损升级
        }
    }

    /**
     * 初始化双数据库，自动预填离线内置核心词典
     */
    fun initialize(context: Context) {
        if (dbHelper == null) {
            dbHelper = DBHelper(context.applicationContext)
            scope.launch {
                refreshCounts()
                val currentWords = getWordsCount()
                if (currentWords == 0) {
                    prepopulateFromAssets(context)
                    refreshCounts()
                }
            }
        }
    }

    private suspend fun prepopulateFromAssets(context: Context) = withContext(Dispatchers.IO) {
        try {
            val db = dbHelper?.writableDatabase ?: return@withContext
            val inputStream = context.assets.open("ecdict_core.tsv")
            val reader = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8))

            db.beginTransaction()
            try {
                var line: String?
                var count = 0
                while (reader.readLine().also { line = it } != null) {
                    val l = line?.trim() ?: continue
                    if (l.isEmpty() || l.startsWith("#")) continue
                    val parts = l.split("\t")
                    if (parts.isNotEmpty()) {
                        val word = parts[0].trim()
                        val phonetic = if (parts.size > 1) parts[1].trim() else ""
                        val meaning = if (parts.size > 2) parts[2].trim() else ""
                        if (word.isNotBlank()) {
                            val values = ContentValues().apply {
                                put(COL_TEXT, word)
                                put(COL_PHONETIC, phonetic)
                                put(COL_MEANING, meaning)
                                put(COL_UPDATED_AT, System.currentTimeMillis())
                            }
                            db.insertWithOnConflict(TABLE_WORDS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
                            count++
                        }
                    }
                }
                db.setTransactionSuccessful()
                Log.i(TAG, "Pre-populated $count words into $TABLE_WORDS from assets")
            } finally {
                db.endTransaction()
                reader.close()
                inputStream.close()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to prepopulate words database from assets", e)
        }
    }

    suspend fun refreshCounts() = withContext(Dispatchers.IO) {
        _wordsCountFlow.value = getWordsCount()
        _phrasesCountFlow.value = getPhrasesCount()
    }

    fun getWordsCount(): Int {
        val db = dbHelper?.readableDatabase ?: return 0
        val cursor = db.rawQuery("SELECT COUNT(*) FROM $TABLE_WORDS", null)
        var count = 0
        if (cursor.moveToFirst()) {
            count = cursor.getInt(0)
        }
        cursor.close()
        return count
    }

    fun getPhrasesCount(): Int {
        val db = dbHelper?.readableDatabase ?: return 0
        val cursor = db.rawQuery("SELECT COUNT(*) FROM $TABLE_PHRASES", null)
        var count = 0
        if (cursor.moveToFirst()) {
            count = cursor.getInt(0)
        }
        cursor.close()
        return count
    }

    /**
     * 高速词义检索：短语查短语库，单词查单词库（支持词形还原）
     */
    suspend fun lookup(rawText: String): LexiconEntry? = withContext(Dispatchers.IO) {
        val text = rawText.trim()
        if (text.isEmpty()) return@withContext null
        val db = dbHelper?.readableDatabase ?: return@withContext null

        val isPhrase = text.contains(" ")
        val table = if (isPhrase) TABLE_PHRASES else TABLE_WORDS

        // 1. 精确匹配
        var entry = querySingle(db, table, text)
        if (entry != null) return@withContext entry

        // 2. 小写回退
        entry = querySingle(db, table, text.lowercase())
        if (entry != null) return@withContext entry

        // 3. 若为单词，尝试常见变形还原
        if (!isPhrase) {
            val lower = text.lowercase()
            val variants = mutableListOf<String>()
            if (lower.endsWith("ies") && lower.length > 3) variants.add(lower.dropLast(3) + "y")
            if (lower.endsWith("es") && lower.length > 3) variants.add(lower.dropLast(2))
            if (lower.endsWith("s") && lower.length > 2 && !lower.endsWith("ss")) variants.add(lower.dropLast(1))
            if (lower.endsWith("ied") && lower.length > 3) variants.add(lower.dropLast(3) + "y")
            if (lower.endsWith("ed") && lower.length > 3) {
                variants.add(lower.dropLast(2))
                variants.add(lower.dropLast(1)) // e.g. loved -> love
            }
            if (lower.endsWith("ing") && lower.length > 4) {
                variants.add(lower.dropLast(3))
                variants.add(lower.dropLast(3) + "e") // e.g. making -> make
            }

            for (v in variants) {
                val found = querySingle(db, TABLE_WORDS, v)
                if (found != null) {
                    return@withContext found.copy(text = rawText)
                }
            }
        }

        // 尝试从 master.db 检索
        val masterEntry = com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine.lookup(rawText)
        if (masterEntry != null) {
            return@withContext LexiconEntry(
                text = masterEntry.text,
                phonetic = masterEntry.phoneticUs.ifBlank { masterEntry.phoneticUk },
                meaning = masterEntry.meaningZh,
                updatedAt = masterEntry.updatedAt
            )
        }

        null
    }

    private fun querySingle(db: SQLiteDatabase, table: String, text: String): LexiconEntry? {
        val cursor = db.query(
            table,
            arrayOf(COL_TEXT, COL_PHONETIC, COL_MEANING, COL_UPDATED_AT),
            "$COL_TEXT = ?",
            arrayOf(text),
            null, null, null, "1"
        )
        var result: LexiconEntry? = null
        if (cursor.moveToFirst()) {
            result = LexiconEntry(
                text = cursor.getString(0),
                phonetic = cursor.getString(1) ?: "",
                meaning = cursor.getString(2) ?: "",
                updatedAt = cursor.getLong(3)
            )
        }
        cursor.close()
        return result
    }

    /**
     * 新增或更新单词 (Upsert)
     */
    suspend fun upsertWord(text: String, meaning: String, phonetic: String = "") = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return@withContext
        val db = dbHelper?.writableDatabase ?: return@withContext
        val values = ContentValues().apply {
            put(COL_TEXT, cleanText)
            put(COL_PHONETIC, phonetic.trim())
            put(COL_MEANING, meaning.trim())
            put(COL_UPDATED_AT, System.currentTimeMillis())
        }
        db.insertWithOnConflict(TABLE_WORDS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        refreshCounts()
        com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine.upsertWord(cleanText, meaning.trim(), phonetic.trim())
    }

    /**
     * 新增或更新短语 (Upsert)
     */
    suspend fun upsertPhrase(text: String, meaning: String, phonetic: String = "") = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return@withContext
        val db = dbHelper?.writableDatabase ?: return@withContext
        val values = ContentValues().apply {
            put(COL_TEXT, cleanText)
            put(COL_PHONETIC, phonetic.trim())
            put(COL_MEANING, meaning.trim())
            put(COL_UPDATED_AT, System.currentTimeMillis())
        }
        db.insertWithOnConflict(TABLE_PHRASES, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        refreshCounts()
        com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine.upsertPhrase(cleanText, meaning.trim(), "phr.")
    }

    /**
     * 删除词条
     */
    suspend fun deleteWord(text: String) = withContext(Dispatchers.IO) {
        val db = dbHelper?.writableDatabase ?: return@withContext
        db.delete(TABLE_WORDS, "$COL_TEXT = ?", arrayOf(text.trim()))
        refreshCounts()
    }

    suspend fun deletePhrase(text: String) = withContext(Dispatchers.IO) {
        val db = dbHelper?.writableDatabase ?: return@withContext
        db.delete(TABLE_PHRASES, "$COL_TEXT = ?", arrayOf(text.trim()))
        refreshCounts()
    }

    /**
     * 模糊搜索单词
     */
    suspend fun searchWords(query: String, limit: Int = 100): List<LexiconEntry> = withContext(Dispatchers.IO) {
        val db = dbHelper?.readableDatabase ?: return@withContext emptyList()
        val q = query.trim()
        val cursor: Cursor = if (q.isEmpty()) {
            db.query(TABLE_WORDS, null, null, null, null, null, "$COL_UPDATED_AT DESC", limit.toString())
        } else {
            db.query(
                TABLE_WORDS, null,
                "$COL_TEXT LIKE ? OR $COL_MEANING LIKE ?",
                arrayOf("%$q%", "%$q%"),
                null, null, "$COL_UPDATED_AT DESC", limit.toString()
            )
        }
        val list = mutableListOf<LexiconEntry>()
        while (cursor.moveToNext()) {
            list.add(
                LexiconEntry(
                    text = cursor.getString(0),
                    phonetic = cursor.getString(1) ?: "",
                    meaning = cursor.getString(2) ?: "",
                    updatedAt = cursor.getLong(3)
                )
            )
        }
        cursor.close()
        list
    }

    /**
     * 模糊搜索短语
     */
    suspend fun searchPhrases(query: String, limit: Int = 100): List<LexiconEntry> = withContext(Dispatchers.IO) {
        val db = dbHelper?.readableDatabase ?: return@withContext emptyList()
        val q = query.trim()
        val cursor: Cursor = if (q.isEmpty()) {
            db.query(TABLE_PHRASES, null, null, null, null, null, "$COL_UPDATED_AT DESC", limit.toString())
        } else {
            db.query(
                TABLE_PHRASES, null,
                "$COL_TEXT LIKE ? OR $COL_MEANING LIKE ?",
                arrayOf("%$q%", "%$q%"),
                null, null, "$COL_UPDATED_AT DESC", limit.toString()
            )
        }
        val list = mutableListOf<LexiconEntry>()
        while (cursor.moveToNext()) {
            list.add(
                LexiconEntry(
                    text = cursor.getString(0),
                    phonetic = cursor.getString(1) ?: "",
                    meaning = cursor.getString(2) ?: "",
                    updatedAt = cursor.getLong(3)
                )
            )
        }
        cursor.close()
        list
    }

    /**
     * 批量导入外部 TXT (格式: 英文|中文意思 或 英文\t音标\t中文意思)
     * 自动智能分流：含空格存入短语库，无空格存入单词库
     */
    suspend fun importFromTxt(inputStream: InputStream): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val db = dbHelper?.writableDatabase ?: return@withContext Pair(0, 0)
        val reader = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8))
        var wordCount = 0
        var phraseCount = 0

        db.beginTransaction()
        try {
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val l = line?.trim() ?: continue
                if (l.isEmpty() || l.startsWith("#") || l.startsWith("//")) continue

                var word = ""
                var phonetic = ""
                var meaning = ""

                if (l.contains("|")) {
                    val parts = l.split("|", limit = 2)
                    word = parts[0].trim()
                    meaning = parts[1].trim()
                } else if (l.contains("\t")) {
                    val parts = l.split("\t")
                    word = parts[0].trim()
                    if (parts.size >= 3) {
                        phonetic = parts[1].trim()
                        meaning = parts[2].trim()
                    } else if (parts.size == 2) {
                        meaning = parts[1].trim()
                    }
                }

                if (word.isNotBlank() && meaning.isNotBlank()) {
                    val values = ContentValues().apply {
                        put(COL_TEXT, word)
                        put(COL_PHONETIC, phonetic)
                        put(COL_MEANING, meaning)
                        put(COL_UPDATED_AT, System.currentTimeMillis())
                    }
                    if (word.contains(" ")) {
                        db.insertWithOnConflict(TABLE_PHRASES, null, values, SQLiteDatabase.CONFLICT_REPLACE)
                        phraseCount++
                    } else {
                        db.insertWithOnConflict(TABLE_WORDS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
                        wordCount++
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
            reader.close()
            inputStream.close()
        }

        refreshCounts()
        Pair(wordCount, phraseCount)
    }

    /**
     * 导出整个单词库为标准 TXT (英文|中文意思)
     */
    suspend fun exportWordsToTxt(): String = withContext(Dispatchers.IO) {
        val db = dbHelper?.readableDatabase ?: return@withContext ""
        val cursor = db.query(TABLE_WORDS, arrayOf(COL_TEXT, COL_MEANING), null, null, null, null, "$COL_TEXT ASC")
        val sb = StringBuilder()
        while (cursor.moveToNext()) {
            val text = cursor.getString(0)
            val meaning = cursor.getString(1) ?: ""
            sb.append("$text|$meaning\n")
        }
        cursor.close()
        sb.toString()
    }

    /**
     * 导出整个短语库为标准 TXT (英文|中文意思)
     */
    suspend fun exportPhrasesToTxt(): String = withContext(Dispatchers.IO) {
        val db = dbHelper?.readableDatabase ?: return@withContext ""
        val cursor = db.query(TABLE_PHRASES, arrayOf(COL_TEXT, COL_MEANING), null, null, null, null, "$COL_TEXT ASC")
        val sb = StringBuilder()
        while (cursor.moveToNext()) {
            val text = cursor.getString(0)
            val meaning = cursor.getString(1) ?: ""
            sb.append("$text|$meaning\n")
        }
        cursor.close()
        sb.toString()
    }

    fun checkpointAndCloseForBackup() {
        runCatching {
            val db = dbHelper?.writableDatabase
            if (db != null && db.isOpen) {
                db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null)?.use { }
            }
        }
        runCatching { dbHelper?.close() }
        dbHelper = null
    }

    suspend fun replaceDatabaseFile(context: Context, inputStream: InputStream) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        checkpointAndCloseForBackup()
        val dbFile = appCtx.getDatabasePath(DB_NAME)
        dbFile.parentFile?.mkdirs()
        File("${dbFile.absolutePath}-wal").delete()
        File("${dbFile.absolutePath}-shm").delete()
        val tmpFile = File(dbFile.parentFile, "${DB_NAME}.restore.tmp")
        FileOutputStream(tmpFile).use { output ->
            inputStream.copyTo(output)
        }
        if (dbFile.exists()) dbFile.delete()
        if (!tmpFile.renameTo(dbFile)) {
            tmpFile.copyTo(dbFile, overwrite = true)
            tmpFile.delete()
        }
        dbHelper = DBHelper(appCtx)
        refreshCounts()
    }
}
