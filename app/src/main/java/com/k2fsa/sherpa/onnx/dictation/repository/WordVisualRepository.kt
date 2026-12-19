package com.k2fsa.sherpa.onnx.dictation.repository

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import android.util.LruCache
import com.k2fsa.sherpa.onnx.dictation.engine.EncodedVisualImage
import com.k2fsa.sherpa.onnx.dictation.engine.VisualImageCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale

data class WordVisualEntry(
    val visualId: String,          // 实际图解主键词（如 "clench"）
    val imageBytes: ByteArray,
    val imageMime: String,
    val width: Int,
    val height: Int,
    val captionMd: String,
    val updatedAt: Long,
    val isAliasMatch: Boolean = false // true 表示通过别名/词根复用命中
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is WordVisualEntry) return false
        return visualId == other.visualId &&
            imageBytes.contentEquals(other.imageBytes) &&
            imageMime == other.imageMime &&
            width == other.width &&
            height == other.height &&
            captionMd == other.captionMd &&
            updatedAt == other.updatedAt &&
            isAliasMatch == other.isAliasMatch
    }

    override fun hashCode(): Int {
        var result = visualId.hashCode()
        result = 31 * result + imageBytes.contentHashCode()
        result = 31 * result + imageMime.hashCode()
        result = 31 * result + width
        result = 31 * result + height
        result = 31 * result + captionMd.hashCode()
        result = 31 * result + updatedAt.hashCode()
        result = 31 * result + isAliasMatch.hashCode()
        return result
    }
}

/**
 * 独立单文件视觉图解数据库管理器（word_visuals.db），与 lexicon_master.db 物理隔离，
 * 并通过 checkpointAndCloseForBackup / replaceDatabaseFile 接入全量换机备份与热重载链路。
 */
object WordVisualRepository {

    const val VISUAL_DB_NAME = "word_visuals.db"
    private const val DB_VERSION = 1

    private const val TABLE_ENTRIES = "visual_entries"
    private const val TABLE_ALIASES = "visual_aliases"

    private val dbLock = Any()
    private var dbHelper: VisualDbHelper? = null

    private val _versionFlow = MutableStateFlow(0L)
    val versionFlow: StateFlow<Long> = _versionFlow.asStateFlow()

    private val decodedBitmapCache = object : LruCache<String, Bitmap>(16) {}

    private fun invalidateBitmapCache(visualId: String? = null) {
        if (visualId.isNullOrBlank()) {
            decodedBitmapCache.evictAll()
        } else {
            decodedBitmapCache.remove(visualId.trim().lowercase(Locale.US))
        }
    }

    private class VisualDbHelper(context: Context) :
        SQLiteOpenHelper(context, VISUAL_DB_NAME, null, DB_VERSION) {

        override fun onConfigure(db: SQLiteDatabase) {
            super.onConfigure(db)
            runCatching { db.enableWriteAheadLogging() }
        }

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_ENTRIES (
                    visual_id TEXT PRIMARY KEY COLLATE NOCASE,
                    image_blob BLOB NOT NULL,
                    image_mime TEXT DEFAULT 'image/avif',
                    width INTEGER DEFAULT 640,
                    height INTEGER DEFAULT 360,
                    caption_md TEXT DEFAULT '',
                    updated_at INTEGER DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_ALIASES (
                    word TEXT PRIMARY KEY COLLATE NOCASE,
                    visual_id TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_visual_aliases_vid ON $TABLE_ALIASES(visual_id COLLATE NOCASE)"
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            onCreate(db)
        }
    }

    private fun ensureDbLocked(context: Context): SQLiteDatabase {
        val appCtx = context.applicationContext
        val helper = dbHelper ?: VisualDbHelper(appCtx).also { dbHelper = it }
        return helper.writableDatabase
    }

    fun initialize(context: Context) {
        synchronized(dbLock) {
            runCatching { ensureDbLocked(context) }
        }
    }

    suspend fun getVisualForWord(
        context: Context,
        word: String,
        fallbackRootWord: String? = null
    ): WordVisualEntry? = withContext(Dispatchers.IO) {
        val cleanWord = word.trim().lowercase(Locale.US)
        if (cleanWord.isEmpty()) return@withContext null
        val cleanFallback = fallbackRootWord?.trim()?.lowercase(Locale.US)
            ?.takeIf { it.isNotEmpty() && it != cleanWord }

        synchronized(dbLock) {
            runCatching {
                val db = ensureDbLocked(context)

                // ① 精确查主表
                queryEntryByIdLocked(db, cleanWord, isAliasMatch = false)?.let { return@runCatching it }

                // ② 查别名映射表
                val aliasTargetId = db.rawQuery(
                    "SELECT visual_id FROM $TABLE_ALIASES WHERE word = ? COLLATE NOCASE LIMIT 1",
                    arrayOf(cleanWord)
                ).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
                if (!aliasTargetId.isNullOrBlank()) {
                    queryEntryByIdLocked(db, aliasTargetId, isAliasMatch = true)?.let { return@runCatching it }
                }

                // ③ 回落查询上位词根（如查 clenched 自动复用 clench 图解）
                if (cleanFallback != null) {
                    queryEntryByIdLocked(db, cleanFallback, isAliasMatch = true)?.let { return@runCatching it }
                }

                null
            }.getOrNull()
        }
    }

    suspend fun saveVisual(
        context: Context,
        word: String,
        encoded: EncodedVisualImage,
        captionMd: String,
        extraAliases: Collection<String> = emptyList()
    ): WordVisualEntry = withContext(Dispatchers.IO) {
        val cleanId = word.trim().lowercase(Locale.US)
        require(cleanId.isNotEmpty()) { "单词不能为空" }
        val now = System.currentTimeMillis()
        val cleanCaption = captionMd.trim()

        synchronized(dbLock) {
            val db = ensureDbLocked(context)
            db.beginTransaction()
            try {
                val values = ContentValues().apply {
                    put("visual_id", cleanId)
                    put("image_blob", encoded.bytes)
                    put("image_mime", encoded.mimeType)
                    put("width", encoded.width)
                    put("height", encoded.height)
                    put("caption_md", cleanCaption)
                    put("updated_at", now)
                }
                db.insertWithOnConflict(TABLE_ENTRIES, null, values, SQLiteDatabase.CONFLICT_REPLACE)

                // 若当前词之前是别人的别名，升级为独立主词后清掉旧别名项
                db.delete(TABLE_ALIASES, "word = ? COLLATE NOCASE", arrayOf(cleanId))

                for (alias in extraAliases) {
                    val cleanAlias = alias.trim().lowercase(Locale.US)
                    if (cleanAlias.isEmpty() || cleanAlias == cleanId) continue
                    // 不覆盖已经拥有独立主图的词
                    val hasOwnEntry = db.rawQuery(
                        "SELECT 1 FROM $TABLE_ENTRIES WHERE visual_id = ? COLLATE NOCASE LIMIT 1",
                        arrayOf(cleanAlias)
                    ).use { it.moveToFirst() }
                    if (!hasOwnEntry) {
                        val aliasValues = ContentValues().apply {
                            put("word", cleanAlias)
                            put("visual_id", cleanId)
                        }
                        db.insertWithOnConflict(
                            TABLE_ALIASES,
                            null,
                            aliasValues,
                            SQLiteDatabase.CONFLICT_REPLACE
                        )
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        invalidateBitmapCache(cleanId)
        _versionFlow.value = _versionFlow.value + 1L
        WordVisualEntry(
            visualId = cleanId,
            imageBytes = encoded.bytes,
            imageMime = encoded.mimeType,
            width = encoded.width,
            height = encoded.height,
            captionMd = cleanCaption,
            updatedAt = now,
            isAliasMatch = false
        )
    }

    suspend fun updateCaptionOnly(
        context: Context,
        visualId: String,
        captionMd: String
    ) = withContext(Dispatchers.IO) {
        val cleanId = visualId.trim().lowercase(Locale.US)
        if (cleanId.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        synchronized(dbLock) {
            val db = ensureDbLocked(context)
            val values = ContentValues().apply {
                put("caption_md", captionMd.trim())
                put("updated_at", now)
            }
            db.update(TABLE_ENTRIES, values, "visual_id = ? COLLATE NOCASE", arrayOf(cleanId))
        }
        _versionFlow.value = _versionFlow.value + 1L
    }

    suspend fun deleteVisual(
        context: Context,
        visualId: String
    ) = withContext(Dispatchers.IO) {
        val cleanId = visualId.trim().lowercase(Locale.US)
        if (cleanId.isEmpty()) return@withContext
        synchronized(dbLock) {
            val db = ensureDbLocked(context)
            db.beginTransaction()
            try {
                db.delete(TABLE_ENTRIES, "visual_id = ? COLLATE NOCASE", arrayOf(cleanId))
                db.delete(TABLE_ALIASES, "visual_id = ? COLLATE NOCASE", arrayOf(cleanId))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        invalidateBitmapCache(cleanId)
        _versionFlow.value = _versionFlow.value + 1L
    }

    suspend fun getEntryCount(context: Context): Int = withContext(Dispatchers.IO) {
        synchronized(dbLock) {
            runCatching {
                val db = ensureDbLocked(context)
                db.rawQuery("SELECT COUNT(*) FROM $TABLE_ENTRIES", null).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(0) else 0
                }
            }.getOrDefault(0)
        }
    }

    /**
     * 单条 SQL 极速拉取全库所有已配图单词键（含主词与别名，全小写），供词表零卡顿判断哪些行支持从右往左滑看图。
     */
    suspend fun getAllAvailableVisualKeys(context: Context): Set<String> = withContext(Dispatchers.IO) {
        synchronized(dbLock) {
            runCatching {
                val db = ensureDbLocked(context)
                val keys = HashSet<String>()
                db.rawQuery(
                    "SELECT visual_id FROM $TABLE_ENTRIES UNION SELECT word FROM $TABLE_ALIASES",
                    null
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val k = cursor.getString(0)?.trim()?.lowercase(Locale.US).orEmpty()
                        if (k.isNotEmpty()) keys.add(k)
                    }
                }
                keys
            }.getOrDefault(emptySet())
        }
    }

    /**
     * 获取并解码词条对应视觉图解（命中内存 LruCache 时 0ms 返回，滑动零卡顿）
     */
    suspend fun getVisualWithDecodedBitmap(
        context: Context,
        word: String,
        fallbackRootWord: String? = null
    ): Pair<WordVisualEntry, Bitmap?>? = withContext(Dispatchers.IO) {
        val entry = getVisualForWord(context, word, fallbackRootWord) ?: return@withContext null
        val cacheKey = entry.visualId.trim().lowercase(Locale.US)
        val cached = decodedBitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }
        if (cached != null) {
            return@withContext entry to cached
        }
        val decoded = VisualImageCodec.decodeVisualBytesToBitmap(entry.imageBytes)
        if (decoded != null) {
            decodedBitmapCache.put(cacheKey, decoded)
        }
        entry to decoded
    }

    fun checkpointAndCloseForBackup() {
        synchronized(dbLock) {
            runCatching {
                val db = dbHelper?.writableDatabase
                if (db != null && db.isOpen) {
                    db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { }
                }
            }
            runCatching { dbHelper?.close() }
            dbHelper = null
        }
    }

    suspend fun replaceDatabaseFile(
        context: Context,
        inputStream: InputStream
    ) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        synchronized(dbLock) {
            runCatching {
                val db = dbHelper?.writableDatabase
                if (db != null && db.isOpen) {
                    db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { }
                }
            }
            runCatching { dbHelper?.close() }
            dbHelper = null

            val dbFile = appCtx.getDatabasePath(VISUAL_DB_NAME)
            dbFile.parentFile?.mkdirs()
            File("${dbFile.absolutePath}-wal").delete()
            File("${dbFile.absolutePath}-shm").delete()

            val tmpFile = File(dbFile.parentFile, "$VISUAL_DB_NAME.restore.tmp")
            FileOutputStream(tmpFile).use { output ->
                inputStream.copyTo(output)
            }
            if (dbFile.exists()) dbFile.delete()
            if (!tmpFile.renameTo(dbFile)) {
                tmpFile.copyTo(dbFile, overwrite = true)
                tmpFile.delete()
            }
            dbHelper = VisualDbHelper(appCtx)
        }
        invalidateBitmapCache(null)
        _versionFlow.value = _versionFlow.value + 1L
    }

    private fun queryEntryByIdLocked(
        db: SQLiteDatabase,
        id: String,
        isAliasMatch: Boolean
    ): WordVisualEntry? {
        return db.rawQuery(
            """
            SELECT visual_id, image_blob, image_mime, width, height, caption_md, updated_at
            FROM $TABLE_ENTRIES
            WHERE visual_id = ? COLLATE NOCASE
            LIMIT 1
            """.trimIndent(),
            arrayOf(id)
        ).use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val bytes = cursor.getBlob(1) ?: return@use null
            WordVisualEntry(
                visualId = cursor.getString(0) ?: id,
                imageBytes = bytes,
                imageMime = cursor.getString(2) ?: "image/avif",
                width = cursor.getInt(3),
                height = cursor.getInt(4),
                captionMd = cursor.getString(5) ?: "",
                updatedAt = cursor.getLong(6),
                isAliasMatch = isAliasMatch
            )
        }
    }
}
