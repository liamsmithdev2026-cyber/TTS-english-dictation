package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class DbTableSchema(
    val tableName: String,
    val rowCount: Int,
    val columns: List<String>
)

data class DbFieldMapping(
    val wordCol: String = "",
    val meaningCol: String = "",
    val phoneticCol: String = "",
    val posCol: String = ""
)

data class ExternalDbImportProgress(
    val current: Int,
    val total: Int,
    val currentWord: String = ""
)

data class ExternalDbImportResult(
    val tableName: String,
    val importedWords: Int,
    val importedPhrases: Int,
    val durationMs: Long
)

data class ExternalDbLearnResult(
    val tableName: String,
    val addedCount: Int,
    val updatedCount: Int,
    val durationMs: Long
)

/**
 * 工业级外部 SQLite (.db) 词典挂载与字段映射引擎
 * 支持零门槛挂载 ECDICT (stardict.db)、Collins 或任意第三方 SQLite 词库并合并入 lexicon_master.db
 */
object ExternalDbMounter {

    private const val TAG = "ExternalDbMounter"

    /**
     * 打开外部 .db 文件并检查数据库中的所有表结构与列信息 (Schema Introspection)
     */
    suspend fun inspectDatabase(context: Context, uri: Uri): Result<Pair<File, List<DbTableSchema>>> = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            // 复制外部 DB 到私有缓存文件
            tempFile = File(context.cacheDir, "mounted_external_${System.currentTimeMillis()}.db")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext Result.failure(IllegalArgumentException("无法打开所选 .db 文件"))

            val extDb = SQLiteDatabase.openDatabase(
                tempFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )

            val tables = mutableListOf<DbTableSchema>()
            val cursor: Cursor = extDb.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_%'",
                null
            )

            while (cursor.moveToNext()) {
                val tableName = cursor.getString(0)
                val columns = getTableColumns(extDb, tableName)
                val count = getTableRowCount(extDb, tableName)
                tables.add(DbTableSchema(tableName, count, columns))
            }
            cursor.close()
            extDb.close()

            if (tables.isEmpty()) {
                tempFile.delete()
                return@withContext Result.failure(IllegalStateException("该数据库中未发现有效的数据表"))
            }

            Result.success(Pair(tempFile, tables))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to inspect database", e)
            tempFile?.delete()
            Result.failure(e)
        }
    }

    private fun getTableColumns(db: SQLiteDatabase, tableName: String): List<String> {
        val columns = mutableListOf<String>()
        var cursor: Cursor? = null
        try {
            cursor = db.rawQuery("PRAGMA table_info($tableName)", null)
            val nameIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIndex != -1) {
                    columns.add(cursor.getString(nameIndex))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get table columns for $tableName", e)
        } finally {
            cursor?.close()
        }
        return columns
    }

    private fun getTableRowCount(db: SQLiteDatabase, tableName: String): Int {
        var count = 0
        var cursor: Cursor? = null
        try {
            cursor = db.rawQuery("SELECT COUNT(*) FROM $tableName", null)
            if (cursor.moveToFirst()) {
                count = cursor.getInt(0)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to count rows for $tableName", e)
        } finally {
            cursor?.close()
        }
        return count
    }

    /**
     * 智能识别最佳字段映射
     */
    fun autoDetectMapping(columns: List<String>): DbFieldMapping {
        var wordCol = ""
        var meaningCol = ""
        var phoneticCol = ""
        var posCol = ""

        val wordCandidates = listOf("word", "headword", "name", "text", "entry", "term", "keyword", "title")
        val meaningCandidates = listOf("translation", "definition", "meaning", "content", "trans", "zh", "explanation", "detail")
        val phoneticCandidates = listOf("phonetic", "sound", "pronunciation", "symbol", "accent", "usphone", "ukphone")
        val posCandidates = listOf("pos", "tag", "type", "part_of_speech", "property")

        for (col in columns) {
            val lower = col.lowercase()
            if (wordCol.isEmpty() && wordCandidates.any { lower == it || lower.contains(it) }) {
                wordCol = col
            }
            if (meaningCol.isEmpty() && meaningCandidates.any { lower == it || lower.contains(it) }) {
                meaningCol = col
            }
            if (phoneticCol.isEmpty() && phoneticCandidates.any { lower == it || lower.contains(it) }) {
                phoneticCol = col
            }
            if (posCol.isEmpty() && posCandidates.any { lower == it || lower.contains(it) }) {
                posCol = col
            }
        }

        // 保底选择
        if (wordCol.isEmpty() && columns.isNotEmpty()) wordCol = columns[0]
        if (meaningCol.isEmpty() && columns.size > 1) meaningCol = columns[1]

        return DbFieldMapping(
            wordCol = wordCol,
            meaningCol = meaningCol,
            phoneticCol = phoneticCol,
            posCol = posCol
        )
    }

    /**
     * 执行外部 SQLite 数据库向本地 master 库的高能批量映射合并
     */
    suspend fun importFromExternalDb(
        context: Context,
        dbFile: File,
        tableName: String,
        mapping: DbFieldMapping,
        onProgress: (ExternalDbImportProgress) -> Unit = {}
    ): Result<ExternalDbImportResult> = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        var extDb: SQLiteDatabase? = null
        try {
            extDb = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )

            val masterDb = LexiconSqliteEngine.getWritableDb()
                ?: return@withContext Result.failure(IllegalStateException("Master DB 引擎未就绪"))

            val totalRows = getTableRowCount(extDb, tableName)
            val selectCols = mutableListOf<String>()
            selectCols.add(mapping.wordCol)
            selectCols.add(mapping.meaningCol)
            if (mapping.phoneticCol.isNotBlank()) selectCols.add(mapping.phoneticCol)
            if (mapping.posCol.isNotBlank()) selectCols.add(mapping.posCol)

            val querySql = "SELECT ${selectCols.joinToString(", ")} FROM $tableName"
            val cursor = extDb.rawQuery(querySql, null)

            val wordIdx = cursor.getColumnIndexOrThrow(mapping.wordCol)
            val meaningIdx = cursor.getColumnIndexOrThrow(mapping.meaningCol)
            val phoneticIdx = if (mapping.phoneticCol.isNotBlank()) cursor.getColumnIndex(mapping.phoneticCol) else -1
            val posIdx = if (mapping.posCol.isNotBlank()) cursor.getColumnIndex(mapping.posCol) else -1

            var wordsCount = 0
            var phrasesCount = 0
            var processed = 0

            masterDb.beginTransaction()
            try {
                while (cursor.moveToNext()) {
                    val rawWord = cursor.getString(wordIdx)?.trim() ?: continue
                    if (rawWord.isEmpty()) continue

                    val rawMeaning = cursor.getString(meaningIdx)?.trim() ?: ""
                    val rawPhonetic = if (phoneticIdx != -1) cursor.getString(phoneticIdx)?.trim() ?: "" else ""
                    val rawPos = if (posIdx != -1) cursor.getString(posIdx)?.trim() ?: "" else ""

                    // 清洗 HTML 标签
                    val cleanDef = if (rawMeaning.contains("<") && rawMeaning.contains(">")) {
                        HtmlDefinitionCleaner.clean(rawMeaning)
                    } else {
                        CleanedDefinition(
                            phonetic = rawPhonetic,
                            pos = rawPos,
                            meaningZh = rawMeaning,
                            rawText = rawMeaning
                        )
                    }

                    val finalPhonetic = if (rawPhonetic.isNotBlank()) rawPhonetic else cleanDef.phonetic
                    val finalPos = if (rawPos.isNotBlank()) rawPos else cleanDef.pos
                    val finalMeaning = if (cleanDef.meaningZh.isNotBlank()) cleanDef.meaningZh else rawMeaning

                    val isPhrase = rawWord.contains(" ")
                    if (isPhrase) {
                        val values = ContentValues().apply {
                            put(LexiconSqliteEngine.COL_PHRASE, rawWord)
                            put(LexiconSqliteEngine.COL_POS, if (finalPos.isNotBlank()) finalPos else "phr.")
                            put(LexiconSqliteEngine.COL_MEANING_ZH, finalMeaning)
                            put(LexiconSqliteEngine.COL_RAW_DEF, rawMeaning.take(500))
                            put(LexiconSqliteEngine.COL_SOURCE, "ext_db_${tableName}")
                            put(LexiconSqliteEngine.COL_UPDATED_AT, System.currentTimeMillis())
                        }
                        masterDb.insertWithOnConflict(
                            LexiconSqliteEngine.TABLE_PHRASES,
                            null,
                            values,
                            SQLiteDatabase.CONFLICT_REPLACE
                        )
                        phrasesCount++
                    } else {
                        val values = ContentValues().apply {
                            put(LexiconSqliteEngine.COL_WORD, rawWord)
                            put(LexiconSqliteEngine.COL_PHONETIC_US, finalPhonetic)
                            put(LexiconSqliteEngine.COL_PHONETIC_UK, finalPhonetic)
                            put(LexiconSqliteEngine.COL_POS, finalPos)
                            put(LexiconSqliteEngine.COL_MEANING_ZH, finalMeaning)
                            put(LexiconSqliteEngine.COL_RAW_DEF, rawMeaning.take(500))
                            put(LexiconSqliteEngine.COL_SOURCE, "ext_db_${tableName}")
                            put(LexiconSqliteEngine.COL_UPDATED_AT, System.currentTimeMillis())
                        }
                        masterDb.insertWithOnConflict(
                            LexiconSqliteEngine.TABLE_WORDS,
                            null,
                            values,
                            SQLiteDatabase.CONFLICT_REPLACE
                        )
                        wordsCount++
                    }

                    processed++
                    if (processed % 1000 == 0) {
                        masterDb.setTransactionSuccessful()
                        masterDb.endTransaction()
                        masterDb.beginTransaction()
                        onProgress(ExternalDbImportProgress(processed, totalRows, rawWord))
                    }
                }
                masterDb.setTransactionSuccessful()
            } finally {
                masterDb.endTransaction()
                cursor.close()
            }

            LexiconSqliteEngine.refreshDbStats(context)

            val durationMs = System.currentTimeMillis() - startTime
            Result.success(
                ExternalDbImportResult(
                    tableName = tableName,
                    importedWords = wordsCount,
                    importedPhrases = phrasesCount,
                    durationMs = durationMs
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "External DB import failed", e)
            Result.failure(e)
        } finally {
            extDb?.close()
            dbFile.delete()
        }
    }

    /**
     * 执行外部 SQLite 数据库的【智能学习吸纳模式】
     * 1. 词性为空时，自动使用正则从中文释义前缀提取词性
     * 2. 未收录的词汇 -> INSERT 收录新词
     * 3. 本地已有词汇 -> 仅当词性为空或中文释义为空时 UPDATE 智能补全
     * 4. 绝不覆盖破坏已有的学习进度、错题统计与熟词状态
     */
    suspend fun learnFromExternalDatabase(
        context: Context,
        dbFile: File,
        tableName: String,
        mapping: DbFieldMapping,
        onProgress: (ExternalDbImportProgress) -> Unit = {}
    ): Result<ExternalDbLearnResult> = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        var extDb: SQLiteDatabase? = null
        try {
            extDb = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )

            val masterDb = LexiconSqliteEngine.getWritableDb()
                ?: return@withContext Result.failure(IllegalStateException("Master DB 引擎未就绪"))

            val totalRows = getTableRowCount(extDb, tableName)
            val selectCols = mutableListOf<String>()
            selectCols.add(mapping.wordCol)
            selectCols.add(mapping.meaningCol)
            if (mapping.phoneticCol.isNotBlank()) selectCols.add(mapping.phoneticCol)
            if (mapping.posCol.isNotBlank()) selectCols.add(mapping.posCol)

            val querySql = "SELECT ${selectCols.joinToString(", ")} FROM $tableName"
            val cursor = extDb.rawQuery(querySql, null)

            val wordIdx = cursor.getColumnIndexOrThrow(mapping.wordCol)
            val meaningIdx = cursor.getColumnIndexOrThrow(mapping.meaningCol)
            val phoneticIdx = if (mapping.phoneticCol.isNotBlank()) cursor.getColumnIndex(mapping.phoneticCol) else -1
            val posIdx = if (mapping.posCol.isNotBlank()) cursor.getColumnIndex(mapping.posCol) else -1

            var addedCount = 0
            var updatedCount = 0
            var processed = 0

            masterDb.beginTransaction()
            try {
                while (cursor.moveToNext()) {
                    val rawWord = cursor.getString(wordIdx)?.trim() ?: continue
                    if (rawWord.isEmpty()) continue

                    val rawMeaning = cursor.getString(meaningIdx)?.trim() ?: ""
                    val rawPhonetic = if (phoneticIdx != -1) cursor.getString(phoneticIdx)?.trim() ?: "" else ""
                    val rawPos = if (posIdx != -1) cursor.getString(posIdx)?.trim() ?: "" else ""

                    // 智能提取词性与清洗释义
                    val extracted = DatabasePosNormalizer.extractAndNormalize(
                        word = rawWord,
                        rawPos = rawPos,
                        rawMeaning = rawMeaning
                    )
                    val finalPos = extracted.pos
                    val finalMeaning = if (extracted.cleanMeaning.isNotBlank()) extracted.cleanMeaning else rawMeaning

                    val isPhrase = rawWord.contains(" ")
                    val table = if (isPhrase) LexiconSqliteEngine.TABLE_PHRASES else LexiconSqliteEngine.TABLE_WORDS
                    val colKey = if (isPhrase) LexiconSqliteEngine.COL_PHRASE else LexiconSqliteEngine.COL_WORD

                    val checkCursor = masterDb.rawQuery(
                        "SELECT ${LexiconSqliteEngine.COL_POS}, ${LexiconSqliteEngine.COL_MEANING_ZH} FROM $table WHERE $colKey = ? COLLATE NOCASE LIMIT 1",
                        arrayOf(rawWord)
                    )
                    val exists = checkCursor.moveToFirst()
                    if (!exists) {
                        // 本地不存在 -> INSERT 新录入
                        val values = ContentValues().apply {
                            put(colKey, rawWord)
                            if (!isPhrase) {
                                put(LexiconSqliteEngine.COL_PHONETIC_US, rawPhonetic)
                                put(LexiconSqliteEngine.COL_PHONETIC_UK, rawPhonetic)
                            }
                            put(LexiconSqliteEngine.COL_POS, if (finalPos.isNotBlank()) finalPos else if (isPhrase) "phr." else "")
                            put(LexiconSqliteEngine.COL_MEANING_ZH, finalMeaning)
                            put(LexiconSqliteEngine.COL_RAW_DEF, rawMeaning.take(500))
                            put(LexiconSqliteEngine.COL_SOURCE, "ext_db_${tableName}")
                            put(LexiconSqliteEngine.COL_UPDATED_AT, System.currentTimeMillis())
                        }
                        masterDb.insert(table, null, values)
                        addedCount++
                    } else {
                        // 本地已存在 -> 仅当 pos 为空或 meaning 为空时 UPDATE 增量补全
                        val currentPos = checkCursor.getString(0) ?: ""
                        val currentMeaning = checkCursor.getString(1) ?: ""

                        val updateValues = ContentValues()
                        if (currentPos.isBlank() && finalPos.isNotBlank()) {
                            updateValues.put(LexiconSqliteEngine.COL_POS, finalPos)
                        }
                        if (currentMeaning.isBlank() && finalMeaning.isNotBlank()) {
                            updateValues.put(LexiconSqliteEngine.COL_MEANING_ZH, finalMeaning)
                        }
                        if (updateValues.size() > 0) {
                            updateValues.put(LexiconSqliteEngine.COL_UPDATED_AT, System.currentTimeMillis())
                            masterDb.update(table, updateValues, "$colKey = ? COLLATE NOCASE", arrayOf(rawWord))
                            updatedCount++
                        }
                    }
                    checkCursor.close()

                    processed++
                    if (processed % 1000 == 0) {
                        masterDb.setTransactionSuccessful()
                        masterDb.endTransaction()
                        masterDb.beginTransaction()
                        onProgress(ExternalDbImportProgress(processed, totalRows, rawWord))
                    }
                }
                masterDb.setTransactionSuccessful()
            } finally {
                masterDb.endTransaction()
                cursor.close()
            }

            LexiconSqliteEngine.refreshDbStats(context)

            val durationMs = System.currentTimeMillis() - startTime
            Result.success(
                ExternalDbLearnResult(
                    tableName = tableName,
                    addedCount = addedCount,
                    updatedCount = updatedCount,
                    durationMs = durationMs
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "External DB learn failed", e)
            Result.failure(e)
        } finally {
            extDb?.close()
            dbFile.delete()
        }
    }
}
