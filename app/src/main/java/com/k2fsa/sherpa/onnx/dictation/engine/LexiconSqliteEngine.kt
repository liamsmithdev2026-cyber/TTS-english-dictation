package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.nio.charset.StandardCharsets

data class LexiconSqliteEntry(
    val text: String,
    val phoneticUs: String = "",
    val phoneticUk: String = "",
    val pos: String = "",
    val meaningZh: String = "",
    val rawDefinition: String = "",
    val sourceDict: String = "ecdict_core",
    val tableName: String = "words_dictionary",
    val updatedAt: Long = System.currentTimeMillis(),
    val studyStatus: Int = 0,
    val isInFinalCheck: Boolean = false,
    val isInheritedMasteryCheck: Boolean = false,
    val isFavorite: Boolean = false,
    val wordErrorCount: Int = 0,
    val posErrorCount: Int = 0,
    val meaningErrorCount: Int = 0,
    val dictationTotalCount: Int = 0,
    val consecutiveCorrectCount: Int = 0,
    val ebbinghausStage: Int = 0,
    val memoryStability: Double = 1.0,
    val lastStudiedTime: Long = 0L,
    val seqCorrectStreak: Int = 0,
    val dailyCorrectDayStreak: Int = 0,
    val lastDailyCorrectDate: String = "",
    val lastDictationContextMode: String = "SEQUENTIAL",
    val lastErrorTime: Long = 0L,
    val lastErrorReasons: String = "",
    val lastWordbookTitle: String = "",
    val lastChapterName: String = "",
    val lastWrongSpelling: String = "",
    val highlightBoldPart: String = "",
    val lastWrongPos: String = "",
    val lastWrongMeaning: String = "",
    val lastErrorExplanation: String = "",
    val trackType: String = "WRITE",
    val stage1Done: Boolean = false,
    val stage2Done: Boolean = false,
    val hadMistake: Boolean = false,
    val finalStreak: Int = 0,
    val unlockAt: Long = 0L,
    val wProxyStage1Done: Boolean = false
)

data class ErrorBatchItemRecord(
    val id: String = "",
    val batchId: String = "",
    val word: String = "",
    val wrongSpelling: String = "",
    val highlightBoldPart: String = "",
    val wrongPos: String = "",
    val wrongMeaning: String = "",
    val explanation: String = "",
    val timestamp: Long = 0L
)

data class LearnWordResult(
    val isNew: Boolean,
    val isUpdated: Boolean
)

data class LexiconDbStats(
    val dbPath: String = "",
    val sizeBytes: Long = 0L,
    val formattedSize: String = "0 MB",
    val wordsCount: Int = 0,
    val phrasesCount: Int = 0,
    val isIndexHealthy: Boolean = true
)

data class AiDbCoverageStats(
    val wordsTotal: Int = 0,
    val wordsVerified: Int = 0,
    val phrasesTotal: Int = 0,
    val phrasesVerified: Int = 0,
    val relationsTableTotal: Int = 0
) {
    val wordsPending: Int get() = (wordsTotal - wordsVerified).coerceAtLeast(0)
    val phrasesPending: Int get() = (phrasesTotal - phrasesVerified).coerceAtLeast(0)
    val wordsRatio: Float get() = if (wordsTotal > 0) (wordsVerified.toFloat() / wordsTotal.toFloat()).coerceIn(0f, 1f) else 0f
    val phrasesRatio: Float get() = if (phrasesTotal > 0) (phrasesVerified.toFloat() / phrasesTotal.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * 工业级百万词库 SQLite 原生引擎 (lexicon_master.db)
 * 物理双表隔离 (words_dictionary & phrases_dictionary) + B-Tree COLLATE NOCASE 极速索引
 */
object LexiconSqliteEngine {
    private const val TAG = "LexiconSqliteEngine"
    private const val DB_NAME = "lexicon_master.db"
    private const val DB_VERSION = 1

    const val TABLE_WORDS = "words_dictionary"
    const val TABLE_PHRASES = "phrases_dictionary"
    const val TABLE_WORD_ITEMS = "word_items"
    const val TABLE_DAILY_STUDY_LOGS = "daily_study_logs"
    const val TABLE_SEARCH_HISTORY = "word_search_history"

    const val COL_LOG_DATE_STR = "date_str"
    const val COL_LOG_LEARNED_COUNT = "learned_count"
    const val COL_LOG_REVIEWED_COUNT = "reviewed_count"
    const val COL_LOG_STUDY_SECONDS = "study_seconds"

    const val COL_WORD = "word"
    const val COL_PHRASE = "phrase"
    const val COL_WORD_LEN = "word_len"
    const val COL_PREFIX2 = "prefix2"
    const val COL_ROOT_KEY = "root_key"
    const val COL_SEARCHED_AT = "last_searched_at"
    const val COL_PHONETIC_US = "phonetic_us"
    const val COL_PHONETIC_UK = "phonetic_uk"
    const val COL_POS = "pos"
    const val COL_MEANING_ZH = "meaning_zh"
    const val COL_RAW_DEF = "raw_definition"
    const val COL_SOURCE = "source_dict"
    const val COL_UPDATED_AT = "updated_at"
    const val COL_WORD_ERROR_COUNT = "word_error_count"
    const val COL_POS_ERROR_COUNT = "pos_error_count"
    const val COL_MEANING_ERROR_COUNT = "meaning_error_count"
    const val COL_DICTATION_TOTAL_COUNT = "dictation_total_count"
    const val COL_CONSECUTIVE_CORRECT_COUNT = "consecutive_correct_count"
    const val COL_EBBINGHAUS_STAGE = "ebbinghaus_stage"
    const val COL_MEMORY_STABILITY = "memory_stability"
    const val COL_LAST_STUDIED_TIME = "last_studied_time"
    const val COL_SEQ_CORRECT_STREAK = "seq_correct_streak"
    const val COL_DAILY_CORRECT_DAY_STREAK = "daily_correct_day_streak"
    const val COL_LAST_DAILY_CORRECT_DATE = "last_daily_correct_date"
    const val COL_LAST_DICTATION_CONTEXT_MODE = "last_dictation_context_mode"
    const val COL_STUDY_STATUS = "study_status"
    const val COL_IS_IN_FINAL_CHECK = "is_in_final_check"
    const val COL_IS_INHERITED_MASTERY_CHECK = "is_inherited_mastery_check"
    const val COL_IS_FAVORITE = "is_favorite"
    const val COL_LAST_ERROR_TIME = "last_error_time"
    const val COL_LAST_ERROR_REASONS = "last_error_reasons"
    const val COL_LAST_WORDBOOK_TITLE = "last_wordbook_title"
    const val COL_LAST_CHAPTER_NAME = "last_chapter_name"
    const val COL_LAST_WRONG_SPELLING = "last_wrong_spelling"
    const val COL_HIGHLIGHT_BOLD_PART = "highlight_bold_part"
    const val COL_LAST_WRONG_POS = "last_wrong_pos"
    const val COL_LAST_WRONG_MEANING = "last_wrong_meaning"
    const val COL_LAST_ERROR_EXPLANATION = "last_error_explanation"
    const val COL_TRACK_TYPE = "track_type"
    const val COL_STAGE1_DONE = "stage1_done"
    const val COL_STAGE2_DONE = "stage2_done"
    const val COL_HAD_MISTAKE = "had_mistake"
    const val COL_FINAL_STREAK = "final_streak"
    const val COL_UNLOCK_AT = "unlock_at"
    const val COL_W_PROXY_STAGE1_DONE = "w_proxy_stage1_done"

    const val TABLE_STUDY_SESSIONS = "study_sessions"
    const val TABLE_ERROR_EVENTS = "error_events"
    const val TABLE_WORD_TELEMETRY = "word_telemetry_stats"
    const val TABLE_DAILY_BACKLOG_SNAPSHOTS = "daily_backlog_snapshots"
    const val TABLE_AI_WORD_RELATIONS = "ai_word_relations"

    private var dbHelper: MasterDbHelper? = null

    private val _dbStatsFlow = MutableStateFlow(LexiconDbStats())
    val dbStatsFlow: StateFlow<LexiconDbStats> = _dbStatsFlow.asStateFlow()

    private val _aiRelationsVersionFlow = MutableStateFlow(0L)
    val aiRelationsVersionFlow: StateFlow<Long> = _aiRelationsVersionFlow.asStateFlow()

    private class MasterDbHelper(val context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_WORDS (
                    $COL_WORD TEXT PRIMARY KEY COLLATE NOCASE,
                    $COL_PHONETIC_US TEXT,
                    $COL_PHONETIC_UK TEXT,
                    $COL_POS TEXT DEFAULT '',
                    $COL_MEANING_ZH TEXT DEFAULT '',
                    $COL_RAW_DEF TEXT,
                    $COL_SOURCE TEXT,
                    $COL_UPDATED_AT INTEGER,
                    $COL_WORD_ERROR_COUNT INTEGER DEFAULT 0,
                    $COL_POS_ERROR_COUNT INTEGER DEFAULT 0,
                    $COL_MEANING_ERROR_COUNT INTEGER DEFAULT 0,
                    $COL_DICTATION_TOTAL_COUNT INTEGER DEFAULT 0,
                    $COL_CONSECUTIVE_CORRECT_COUNT INTEGER DEFAULT 0,
                    $COL_EBBINGHAUS_STAGE INTEGER DEFAULT 0,
                    $COL_MEMORY_STABILITY REAL DEFAULT 1.0,
                    $COL_LAST_STUDIED_TIME INTEGER DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_words_lookup ON $TABLE_WORDS($COL_WORD COLLATE NOCASE)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_PHRASES (
                    $COL_PHRASE TEXT PRIMARY KEY COLLATE NOCASE,
                    $COL_POS TEXT DEFAULT 'phr.',
                    $COL_MEANING_ZH TEXT DEFAULT '',
                    $COL_RAW_DEF TEXT,
                    $COL_SOURCE TEXT,
                    $COL_UPDATED_AT INTEGER,
                    $COL_WORD_ERROR_COUNT INTEGER DEFAULT 0,
                    $COL_POS_ERROR_COUNT INTEGER DEFAULT 0,
                    $COL_MEANING_ERROR_COUNT INTEGER DEFAULT 0,
                    $COL_DICTATION_TOTAL_COUNT INTEGER DEFAULT 0,
                    $COL_CONSECUTIVE_CORRECT_COUNT INTEGER DEFAULT 0,
                    $COL_EBBINGHAUS_STAGE INTEGER DEFAULT 0,
                    $COL_MEMORY_STABILITY REAL DEFAULT 1.0,
                    $COL_LAST_STUDIED_TIME INTEGER DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_phrases_lookup ON $TABLE_PHRASES($COL_PHRASE COLLATE NOCASE)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_DAILY_STUDY_LOGS (
                    $COL_LOG_DATE_STR TEXT PRIMARY KEY,
                    $COL_LOG_LEARNED_COUNT INTEGER DEFAULT 0,
                    $COL_LOG_REVIEWED_COUNT INTEGER DEFAULT 0,
                    $COL_LOG_STUDY_SECONDS INTEGER DEFAULT 0
                )
                """.trimIndent()
            )
            checkAndMigrateColumns(db)
        }

        override fun onOpen(db: SQLiteDatabase) {
            super.onOpen(db)
            checkAndMigrateColumns(db)
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            checkAndMigrateColumns(db)
        }

        fun checkAndMigrateColumns(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_DAILY_STUDY_LOGS (
                    $COL_LOG_DATE_STR TEXT PRIMARY KEY,
                    $COL_LOG_LEARNED_COUNT INTEGER DEFAULT 0,
                    $COL_LOG_REVIEWED_COUNT INTEGER DEFAULT 0,
                    $COL_LOG_STUDY_SECONDS INTEGER DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_WORD_ITEMS (
                    id TEXT PRIMARY KEY,
                    wordbook_id TEXT DEFAULT '',
                    $COL_WORD TEXT COLLATE NOCASE,
                    $COL_PHONETIC_US TEXT DEFAULT '',
                    $COL_POS TEXT DEFAULT '',
                    $COL_MEANING_ZH TEXT DEFAULT '',
                    study_status INTEGER DEFAULT 0,
                    $COL_WORD_ERROR_COUNT INTEGER DEFAULT 0,
                    $COL_POS_ERROR_COUNT INTEGER DEFAULT 0,
                    $COL_MEANING_ERROR_COUNT INTEGER DEFAULT 0,
                    $COL_DICTATION_TOTAL_COUNT INTEGER DEFAULT 0,
                    $COL_CONSECUTIVE_CORRECT_COUNT INTEGER DEFAULT 0,
                    $COL_SEQ_CORRECT_STREAK INTEGER DEFAULT 0,
                    $COL_DAILY_CORRECT_DAY_STREAK INTEGER DEFAULT 0,
                    $COL_LAST_DAILY_CORRECT_DATE TEXT DEFAULT '',
                    $COL_LAST_DICTATION_CONTEXT_MODE TEXT DEFAULT 'SEQUENTIAL',
                    $COL_IS_IN_FINAL_CHECK INTEGER DEFAULT 0,
                    $COL_LAST_WRONG_SPELLING TEXT DEFAULT '',
                    $COL_HIGHLIGHT_BOLD_PART TEXT DEFAULT '',
                    $COL_LAST_WRONG_POS TEXT DEFAULT '',
                    $COL_LAST_WRONG_MEANING TEXT DEFAULT '',
                    $COL_LAST_ERROR_EXPLANATION TEXT DEFAULT '',
                    $COL_EBBINGHAUS_STAGE INTEGER DEFAULT 0,
                    $COL_MEMORY_STABILITY REAL DEFAULT 1.0,
                    $COL_LAST_STUDIED_TIME INTEGER DEFAULT 0,
                    $COL_TRACK_TYPE TEXT DEFAULT 'WRITE',
                    $COL_STAGE1_DONE INTEGER DEFAULT 0,
                    $COL_STAGE2_DONE INTEGER DEFAULT 0,
                    $COL_HAD_MISTAKE INTEGER DEFAULT 0,
                    $COL_FINAL_STREAK INTEGER DEFAULT 0,
                    $COL_UNLOCK_AT INTEGER DEFAULT 0,
                    $COL_W_PROXY_STAGE1_DONE INTEGER DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS error_batch_items (
                    id TEXT PRIMARY KEY,
                    batch_id TEXT DEFAULT '',
                    word TEXT COLLATE NOCASE,
                    $COL_LAST_WRONG_SPELLING TEXT DEFAULT '',
                    $COL_HIGHLIGHT_BOLD_PART TEXT DEFAULT '',
                    $COL_LAST_WRONG_POS TEXT DEFAULT '',
                    $COL_LAST_WRONG_MEANING TEXT DEFAULT '',
                    $COL_LAST_ERROR_EXPLANATION TEXT DEFAULT '',
                    timestamp INTEGER DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_SEARCH_HISTORY (
                    $COL_WORD TEXT PRIMARY KEY COLLATE NOCASE,
                    $COL_SEARCHED_AT INTEGER DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_STUDY_SESSIONS (
                    session_id TEXT PRIMARY KEY,
                    wordbook_id TEXT DEFAULT '',
                    wordbook_title TEXT DEFAULT '',
                    start_ts INTEGER NOT NULL,
                    end_ts INTEGER DEFAULT 0,
                    date_str TEXT NOT NULL,
                    track TEXT NOT NULL,
                    route TEXT NOT NULL,
                    stage TEXT NOT NULL,
                    modality TEXT NOT NULL,
                    unit_range TEXT DEFAULT '-',
                    batch_size INTEGER DEFAULT 0,
                    pass_cnt INTEGER DEFAULT -1,
                    requeue_cnt INTEGER DEFAULT -1,
                    newly_mastered_cnt INTEGER DEFAULT 0,
                    avg_word_len REAL DEFAULT 0.0,
                    gap_since_last_min INTEGER DEFAULT -1,
                    pending_before INTEGER DEFAULT 0,
                    tts_speed REAL DEFAULT -1.0,
                    replay_cnt INTEGER DEFAULT 0,
                    pause_cnt INTEGER DEFAULT 0,
                    rt_median_ms INTEGER DEFAULT -1,
                    rt_p90_ms INTEGER DEFAULT -1,
                    fast_cnt INTEGER DEFAULT -1,
                    option_chg_cnt INTEGER DEFAULT -1,
                    r2w_cnt INTEGER DEFAULT -1,
                    max_wrong_streak INTEGER DEFAULT -1,
                    spell_cnt INTEGER DEFAULT -1,
                    pos_cnt INTEGER DEFAULT -1,
                    mean_cnt INTEGER DEFAULT -1,
                    blank_cnt INTEGER DEFAULT -1,
                    tail_err_rate REAL DEFAULT -1.0,
                    ordered_words_json TEXT DEFAULT '[]',
                    is_graded INTEGER DEFAULT 0,
                    is_completed INTEGER DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_study_sessions_date ON $TABLE_STUDY_SESSIONS(date_str, start_ts)")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_ERROR_EVENTS (
                    id TEXT PRIMARY KEY,
                    session_id TEXT NOT NULL,
                    event_ts INTEGER NOT NULL,
                    date_str TEXT NOT NULL,
                    track TEXT NOT NULL,
                    stage TEXT NOT NULL,
                    item_index INTEGER DEFAULT 1,
                    batch_size INTEGER DEFAULT 1,
                    word TEXT NOT NULL,
                    err_type TEXT NOT NULL,
                    user_input TEXT DEFAULT '-',
                    correct_ref TEXT DEFAULT '-',
                    distractor_word TEXT DEFAULT '-'
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_error_events_ts ON $TABLE_ERROR_EVENTS(event_ts DESC)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_error_events_word ON $TABLE_ERROR_EVENTS(word COLLATE NOCASE)")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_WORD_TELEMETRY (
                    word TEXT PRIMARY KEY COLLATE NOCASE,
                    last_route TEXT DEFAULT 'DICT_ONLY',
                    w_total_attempts INTEGER DEFAULT 0,
                    w_pass_count INTEGER DEFAULT 0,
                    w_final_requeue_count INTEGER DEFAULT 0,
                    w_blank_count INTEGER DEFAULT 0,
                    r_total_attempts INTEGER DEFAULT 0,
                    r_error_count INTEGER DEFAULT 0,
                    r_rt_sum_ms INTEGER DEFAULT 0,
                    r_rt_count INTEGER DEFAULT 0,
                    last_active_date TEXT DEFAULT '',
                    last_active_ts INTEGER DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_DAILY_BACKLOG_SNAPSHOTS (
                    date_str TEXT PRIMARY KEY,
                    pending_w_count INTEGER DEFAULT 0,
                    pending_r_count INTEGER DEFAULT 0,
                    updated_at INTEGER DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_AI_WORD_RELATIONS (
                    word_lower TEXT PRIMARY KEY COLLATE NOCASE,
                    parent_word TEXT DEFAULT '',
                    root_note TEXT DEFAULT '',
                    family_json TEXT DEFAULT '[]',
                    synonyms_json TEXT DEFAULT '{}',
                    updated_at INTEGER DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_ai_rel_parent ON $TABLE_AI_WORD_RELATIONS(parent_word)")
            val requiredColumns = mapOf(
                COL_WORD_LEN to "INTEGER DEFAULT 0",
                COL_PREFIX2 to "TEXT DEFAULT ''",
                COL_ROOT_KEY to "TEXT DEFAULT ''",
                COL_POS to "TEXT DEFAULT ''",
                COL_MEANING_ZH to "TEXT DEFAULT ''",
                "meaning" to "TEXT DEFAULT ''",
                COL_WORD_ERROR_COUNT to "INTEGER DEFAULT 0",
                COL_POS_ERROR_COUNT to "INTEGER DEFAULT 0",
                COL_MEANING_ERROR_COUNT to "INTEGER DEFAULT 0",
                COL_DICTATION_TOTAL_COUNT to "INTEGER DEFAULT 0",
                COL_CONSECUTIVE_CORRECT_COUNT to "INTEGER DEFAULT 0",
                COL_EBBINGHAUS_STAGE to "INTEGER DEFAULT 0",
                COL_MEMORY_STABILITY to "REAL DEFAULT 1.0",
                COL_LAST_STUDIED_TIME to "INTEGER DEFAULT 0",
                COL_SEQ_CORRECT_STREAK to "INTEGER DEFAULT 0",
                COL_DAILY_CORRECT_DAY_STREAK to "INTEGER DEFAULT 0",
                COL_LAST_DAILY_CORRECT_DATE to "TEXT DEFAULT ''",
                COL_LAST_DICTATION_CONTEXT_MODE to "TEXT DEFAULT 'SEQUENTIAL'",
                COL_STUDY_STATUS to "INTEGER DEFAULT 0",
                COL_IS_IN_FINAL_CHECK to "INTEGER DEFAULT 0",
                COL_IS_INHERITED_MASTERY_CHECK to "INTEGER DEFAULT 0",
                COL_IS_FAVORITE to "INTEGER DEFAULT 0",
                COL_LAST_ERROR_TIME to "INTEGER DEFAULT 0",
                COL_LAST_ERROR_REASONS to "TEXT DEFAULT ''",
                COL_LAST_WORDBOOK_TITLE to "TEXT DEFAULT ''",
                COL_LAST_CHAPTER_NAME to "TEXT DEFAULT ''",
                COL_LAST_WRONG_SPELLING to "TEXT DEFAULT ''",
                COL_HIGHLIGHT_BOLD_PART to "TEXT DEFAULT ''",
                COL_LAST_WRONG_POS to "TEXT DEFAULT ''",
                COL_LAST_WRONG_MEANING to "TEXT DEFAULT ''",
                COL_LAST_ERROR_EXPLANATION to "TEXT DEFAULT ''",
                COL_TRACK_TYPE to "TEXT DEFAULT 'WRITE'",
                COL_STAGE1_DONE to "INTEGER DEFAULT 0",
                COL_STAGE2_DONE to "INTEGER DEFAULT 0",
                COL_HAD_MISTAKE to "INTEGER DEFAULT 0",
                COL_FINAL_STREAK to "INTEGER DEFAULT 0",
                COL_UNLOCK_AT to "INTEGER DEFAULT 0",
                COL_W_PROXY_STAGE1_DONE to "INTEGER DEFAULT 0"
            )
            for (tableName in listOf(TABLE_WORDS, TABLE_PHRASES, TABLE_WORD_ITEMS, "error_batch_items")) {
                try {
                    val existing = mutableSetOf<String>()
                    val c = db.rawQuery("PRAGMA table_info($tableName)", null)
                    while (c.moveToNext()) {
                        val nameIdx = c.getColumnIndex("name")
                        if (nameIdx != -1) {
                            existing.add(c.getString(nameIdx).lowercase())
                        }
                    }
                    c.close()

                    for ((col, colType) in requiredColumns) {
                        if (!existing.contains(col.lowercase())) {
                            try {
                                db.execSQL("ALTER TABLE $tableName ADD COLUMN $col $colType")
                                Log.i(TAG, "Migrated table $tableName: ADD COLUMN $col $colType")
                            } catch (e: Exception) {
                                Log.w(TAG, "Failed to alter table $tableName for column $col: ${e.message}")
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error checking columns for $tableName", e)
                }
            }
            runCatching {
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_words_prefix2_len ON $TABLE_WORDS($COL_PREFIX2, $COL_WORD_LEN)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_words_root_key ON $TABLE_WORDS($COL_ROOT_KEY)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_words_source_len ON $TABLE_WORDS($COL_SOURCE, $COL_WORD_LEN)")
            }
        }
    }

    private fun computeWordIndexMeta(word: String): Triple<Int, String, String> {
        val clean = word.trim().lowercase(java.util.Locale.US)
        if (clean.isEmpty()) return Triple(0, "", "")
        val prefix2 = clean.take(2)
        val rootKey = WordFamilyAndConfusableEngine.computeRoughRootKey(clean)
        return Triple(clean.length, prefix2, rootKey)
    }

    /**
     * 引擎初始化，检查并自动填充内置 ECDICT 核心数据及搜索索引
     */
    fun initialize(context: Context) {
        if (dbHelper == null) {
            dbHelper = MasterDbHelper(context.applicationContext)
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                val stats = getDbStats(context)
                if (stats.wordsCount == 0) {
                    prepopulateBuiltinData(context)
                }
                backfillSearchIndexesIfNeeded(context)
                refreshDbStats(context)
            }
        }
    }

    private suspend fun backfillSearchIndexesIfNeeded(context: Context) = withContext(Dispatchers.IO) {
        val prefs = context.applicationContext.getSharedPreferences("lexicon_search_index_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("words_search_idx_v1", false)) return@withContext
        val db = dbHelper?.writableDatabase ?: return@withContext
        runCatching {
            val pendingWords = mutableListOf<String>()
            val c = db.rawQuery(
                "SELECT $COL_WORD FROM $TABLE_WORDS WHERE $COL_WORD_LEN IS NULL OR $COL_WORD_LEN = 0 OR $COL_PREFIX2 IS NULL OR $COL_PREFIX2 = '' OR $COL_ROOT_KEY IS NULL OR $COL_ROOT_KEY = ''",
                null
            )
            while (c.moveToNext()) {
                val w = c.getString(0)?.trim().orEmpty()
                if (w.isNotEmpty()) pendingWords.add(w)
            }
            c.close()

            if (pendingWords.isNotEmpty()) {
                val chunkSize = 2000
                var start = 0
                while (start < pendingWords.size) {
                    val end = minOf(start + chunkSize, pendingWords.size)
                    db.beginTransaction()
                    try {
                        val stmt = db.compileStatement(
                            "UPDATE $TABLE_WORDS SET $COL_WORD_LEN = ?, $COL_PREFIX2 = ?, $COL_ROOT_KEY = ? WHERE $COL_WORD = ? COLLATE NOCASE"
                        )
                        for (i in start until end) {
                            val w = pendingWords[i]
                            val (wLen, p2, rk) = computeWordIndexMeta(w)
                            stmt.bindLong(1, wLen.toLong())
                            stmt.bindString(2, p2)
                            stmt.bindString(3, rk)
                            stmt.bindString(4, w)
                            stmt.executeUpdateDelete()
                            stmt.clearBindings()
                        }
                        stmt.close()
                        db.setTransactionSuccessful()
                    } finally {
                        db.endTransaction()
                    }
                    start = end
                }
                Log.i(TAG, "Backfilled search index metadata for ${pendingWords.size} words")
            }
            prefs.edit().putBoolean("words_search_idx_v1", true).apply()
        }.onFailure { e ->
            Log.w(TAG, "backfillSearchIndexesIfNeeded failed: ${e.message}")
        }
    }

    private suspend fun prepopulateBuiltinData(context: Context) = withContext(Dispatchers.IO) {
        try {
            val db = dbHelper?.writableDatabase ?: return@withContext
            val inputStream = context.assets.open("ecdict_core.tsv")
            val reader = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8))

            db.beginTransaction()
            var count = 0
            try {
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val l = line?.trim() ?: continue
                    if (l.isEmpty() || l.startsWith("#")) continue
                    val parts = l.split("\t")
                    if (parts.isNotEmpty()) {
                        val word = parts[0].trim()
                        val phonetic = if (parts.size > 1) parts[1].trim() else ""
                        val meaning = if (parts.size > 2) parts[2].trim() else ""
                        if (word.isNotBlank()) {
                            val (wLen, p2, rk) = computeWordIndexMeta(word)
                            val values = ContentValues().apply {
                                put(COL_WORD, word)
                                put(COL_WORD_LEN, wLen)
                                put(COL_PREFIX2, p2)
                                put(COL_ROOT_KEY, rk)
                                put(COL_PHONETIC_US, phonetic)
                                put(COL_PHONETIC_UK, phonetic)
                                put(COL_MEANING_ZH, meaning)
                                put(COL_SOURCE, "ecdict_core")
                                put(COL_UPDATED_AT, System.currentTimeMillis())
                            }
                            db.insertWithOnConflict(TABLE_WORDS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
                            count++
                        }
                    }
                }
                db.setTransactionSuccessful()
                Log.i(TAG, "Pre-populated $count words into $TABLE_WORDS from ecdict_core.tsv")
            } finally {
                db.endTransaction()
                reader.close()
                inputStream.close()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to prepopulate builtin data", e)
        }
    }

    /**
     * 同步极速词义检索
     */
    fun lookupSync(rawText: String): LexiconSqliteEntry? {
        val text = rawText.trim()
        if (text.isEmpty()) return null
        val db = dbHelper?.readableDatabase ?: return null

        val isPhrase = text.contains(" ")
        var entry: LexiconSqliteEntry? = null

        if (isPhrase) {
            entry = queryPhrase(db, text) ?: queryPhrase(db, text.lowercase())
        } else {
            entry = queryWord(db, text) ?: queryWord(db, text.lowercase())
            if (entry == null) {
                val lower = text.lowercase()
                val variants = mutableListOf<String>()
                if (lower.endsWith("ies") && lower.length > 3) variants.add(lower.dropLast(3) + "y")
                if (lower.endsWith("es") && lower.length > 3) variants.add(lower.dropLast(2))
                if (lower.endsWith("s") && lower.length > 2 && !lower.endsWith("ss")) variants.add(lower.dropLast(1))
                if (lower.endsWith("ied") && lower.length > 3) variants.add(lower.dropLast(3) + "y")
                if (lower.endsWith("ed") && lower.length > 3) {
                    variants.add(lower.dropLast(2))
                    variants.add(lower.dropLast(1))
                }
                if (lower.endsWith("ing") && lower.length > 4) {
                    variants.add(lower.dropLast(3))
                    variants.add(lower.dropLast(3) + "e")
                }
                for (v in variants) {
                    val candidate = queryWord(db, v)
                    if (candidate != null) {
                        entry = candidate.copy(text = rawText)
                        break
                    }
                }
            }
        }
        return entry
    }

    /**
     * 毫秒级极速词义检索
     * 返回: Pair(匹配词条, 检索耗时微秒)
     */
    suspend fun lookupWithLatency(rawText: String): Pair<LexiconSqliteEntry?, Long> = withContext(Dispatchers.IO) {
        val startNano = System.nanoTime()
        val entry = lookupSync(rawText)
        val durationMicros = (System.nanoTime() - startNano) / 1000L
        Pair(entry, durationMicros)
    }

    suspend fun lookup(rawText: String): LexiconSqliteEntry? {
        return lookupWithLatency(rawText).first
    }

    private fun getIntOrDefault(cursor: Cursor, col: String, default: Int = 0): Int {
        val idx = cursor.getColumnIndex(col)
        return if (idx >= 0 && !cursor.isNull(idx)) cursor.getInt(idx) else default
    }

    private fun getLongOrDefault(cursor: Cursor, col: String, default: Long = 0L): Long {
        val idx = cursor.getColumnIndex(col)
        return if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else default
    }

    private fun getDoubleOrDefault(cursor: Cursor, col: String, default: Double = 1.0): Double {
        val idx = cursor.getColumnIndex(col)
        return if (idx >= 0 && !cursor.isNull(idx)) cursor.getDouble(idx) else default
    }

    private fun getStringOrDefault(cursor: Cursor, col: String, default: String = ""): String {
        val idx = cursor.getColumnIndex(col)
        return if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) ?: default else default
    }

    private fun readEntryFromCursor(cursor: Cursor, tableName: String): LexiconSqliteEntry {
        val isPhrase = tableName == TABLE_PHRASES
        val keyCol = if (isPhrase) COL_PHRASE else COL_WORD
        val defaultPos = if (isPhrase) "phr." else ""
        return LexiconSqliteEntry(
            text = getStringOrDefault(cursor, keyCol),
            phoneticUs = if (isPhrase) "" else getStringOrDefault(cursor, COL_PHONETIC_US),
            phoneticUk = if (isPhrase) "" else getStringOrDefault(cursor, COL_PHONETIC_UK),
            pos = getStringOrDefault(cursor, COL_POS, defaultPos).ifBlank { defaultPos },
            meaningZh = getStringOrDefault(cursor, COL_MEANING_ZH),
            rawDefinition = getStringOrDefault(cursor, COL_RAW_DEF),
            sourceDict = getStringOrDefault(cursor, COL_SOURCE),
            tableName = tableName,
            updatedAt = getLongOrDefault(cursor, COL_UPDATED_AT),
            studyStatus = getIntOrDefault(cursor, COL_STUDY_STATUS, 0),
            isInFinalCheck = getIntOrDefault(cursor, COL_IS_IN_FINAL_CHECK, 0) != 0,
            isInheritedMasteryCheck = getIntOrDefault(cursor, COL_IS_INHERITED_MASTERY_CHECK, 0) != 0,
            isFavorite = getIntOrDefault(cursor, COL_IS_FAVORITE, 0) != 0,
            wordErrorCount = getIntOrDefault(cursor, COL_WORD_ERROR_COUNT, 0),
            posErrorCount = getIntOrDefault(cursor, COL_POS_ERROR_COUNT, 0),
            meaningErrorCount = getIntOrDefault(cursor, COL_MEANING_ERROR_COUNT, 0),
            dictationTotalCount = getIntOrDefault(cursor, COL_DICTATION_TOTAL_COUNT, 0),
            consecutiveCorrectCount = getIntOrDefault(cursor, COL_CONSECUTIVE_CORRECT_COUNT, 0),
            ebbinghausStage = getIntOrDefault(cursor, COL_EBBINGHAUS_STAGE, 0),
            memoryStability = getDoubleOrDefault(cursor, COL_MEMORY_STABILITY, 1.0),
            lastStudiedTime = getLongOrDefault(cursor, COL_LAST_STUDIED_TIME, 0L),
            seqCorrectStreak = getIntOrDefault(cursor, COL_SEQ_CORRECT_STREAK, 0),
            dailyCorrectDayStreak = getIntOrDefault(cursor, COL_DAILY_CORRECT_DAY_STREAK, 0),
            lastDailyCorrectDate = getStringOrDefault(cursor, COL_LAST_DAILY_CORRECT_DATE),
            lastDictationContextMode = getStringOrDefault(cursor, COL_LAST_DICTATION_CONTEXT_MODE, "SEQUENTIAL").ifBlank { "SEQUENTIAL" },
            lastErrorTime = getLongOrDefault(cursor, COL_LAST_ERROR_TIME, 0L),
            lastErrorReasons = getStringOrDefault(cursor, COL_LAST_ERROR_REASONS),
            lastWordbookTitle = getStringOrDefault(cursor, COL_LAST_WORDBOOK_TITLE),
            lastChapterName = getStringOrDefault(cursor, COL_LAST_CHAPTER_NAME),
            lastWrongSpelling = getStringOrDefault(cursor, COL_LAST_WRONG_SPELLING),
            highlightBoldPart = getStringOrDefault(cursor, COL_HIGHLIGHT_BOLD_PART),
            lastWrongPos = getStringOrDefault(cursor, COL_LAST_WRONG_POS),
            lastWrongMeaning = getStringOrDefault(cursor, COL_LAST_WRONG_MEANING),
            lastErrorExplanation = getStringOrDefault(cursor, COL_LAST_ERROR_EXPLANATION),
            trackType = getStringOrDefault(cursor, COL_TRACK_TYPE, "WRITE").ifBlank { "WRITE" },
            stage1Done = getIntOrDefault(cursor, COL_STAGE1_DONE, 0) != 0,
            stage2Done = getIntOrDefault(cursor, COL_STAGE2_DONE, 0) != 0,
            hadMistake = getIntOrDefault(cursor, COL_HAD_MISTAKE, 0) != 0,
            finalStreak = getIntOrDefault(cursor, COL_FINAL_STREAK, 0),
            unlockAt = getLongOrDefault(cursor, COL_UNLOCK_AT, 0L),
            wProxyStage1Done = getIntOrDefault(cursor, COL_W_PROXY_STAGE1_DONE, 0) != 0
        )
    }

    private fun queryWord(db: SQLiteDatabase, word: String): LexiconSqliteEntry? {
        val cursor: Cursor = db.query(
            TABLE_WORDS,
            null,
            "$COL_WORD = ? COLLATE NOCASE",
            arrayOf(word),
            null, null, null, "1"
        )
        val result = if (cursor.moveToFirst()) readEntryFromCursor(cursor, TABLE_WORDS) else null
        cursor.close()
        return result
    }

    private fun queryPhrase(db: SQLiteDatabase, phrase: String): LexiconSqliteEntry? {
        val cursor: Cursor = db.query(
            TABLE_PHRASES,
            null,
            "$COL_PHRASE = ? COLLATE NOCASE",
            arrayOf(phrase),
            null, null, null, "1"
        )
        val result = if (cursor.moveToFirst()) readEntryFromCursor(cursor, TABLE_PHRASES) else null
        cursor.close()
        return result
    }

    private fun mergePosTags(existingPos: String, incomingPos: String): String {
        val set = linkedSetOf<String>()
        for (raw in listOf(existingPos, incomingPos)) {
            if (raw.isBlank()) continue
            raw.split('/', ',', ';', '；', ' ', '、', '&').forEach { tok ->
                val clean = tok.trim()
                if (clean.isNotBlank()) set.add(clean)
            }
        }
        return set.joinToString("/")
    }

    /**
     * 非破坏性将词书条目同步入主数据库 (words_dictionary / phrases_dictionary)：
     * 绝不清空原有音标/释义/rawDefinition；智能合并多词性与残缺短语释义；完整保留学习与标熟状态。
     */
    fun syncWordItemSync(
        db: SQLiteDatabase,
        item: com.k2fsa.sherpa.onnx.dictation.model.WordItem,
        wordbookTitle: String = "",
        allowStatusOverwrite: Boolean = false
    ) {
        val cleanText = item.word.trim()
        if (cleanText.isBlank()) return
        val isPhrase = cleanText.contains(" ")
        val tableName = if (isPhrase) TABLE_PHRASES else TABLE_WORDS
        val keyCol = if (isPhrase) COL_PHRASE else COL_WORD

        val existing = if (isPhrase) queryPhrase(db, cleanText) else queryWord(db, cleanText)
        val rawIncomingPos = item.pos.ifBlank { item.partOfSpeech }.trim()
        val incomingMeaning = item.meaning.trim()
        val incomingPhonetic = item.phonetic.trim()
        val now = System.currentTimeMillis()

        val mergedPair = if (existing == null) {
            val initPos = if (rawIncomingPos.isNotBlank()) rawIncomingPos else if (isPhrase) "phr." else ""
            initPos to incomingMeaning
        } else if (allowStatusOverwrite && incomingMeaning.isNotBlank()) {
            val combinedPos = mergePosTags(existing.pos, rawIncomingPos).ifBlank { if (isPhrase) "phr." else "" }
            combinedPos to incomingMeaning
        } else {
            val merged = DatabasePosNormalizer.mergePosAndMeaning(
                word = cleanText,
                existingPos = existing.pos,
                existingMeaning = existing.meaningZh,
                incomingPos = rawIncomingPos,
                incomingMeaning = incomingMeaning
            )
            merged.pos.ifBlank { if (isPhrase) "phr." else "" } to merged.cleanMeaning
        }
        val mergedPos = mergedPair.first
        val mergedMeaning = mergedPair.second

        val effectiveWordErr = if (item.wordErrorCount > 0) item.wordErrorCount else item.errorCount
        val resolvedStatus = when {
            existing == null -> item.studyStatus
            allowStatusOverwrite -> item.studyStatus
            else -> maxOf(existing.studyStatus, item.studyStatus)
        }
        val resolvedInFinal = when {
            resolvedStatus == 3 -> false
            existing == null -> item.isInFinalCheck || resolvedStatus == 2
            allowStatusOverwrite -> item.isInFinalCheck || resolvedStatus == 2
            else -> existing.isInFinalCheck || item.isInFinalCheck || resolvedStatus == 2
        }
        val resolvedInherited = when {
            resolvedStatus == 3 -> false
            existing == null -> item.isInheritedMasteryCheck
            allowStatusOverwrite -> item.isInheritedMasteryCheck
            else -> existing.isInheritedMasteryCheck || item.isInheritedMasteryCheck
        }

        val values = ContentValues().apply {
            if (existing == null) {
                put(keyCol, cleanText)
                put(COL_RAW_DEF, "")
                put(COL_SOURCE, "wordbook_learned")
            }
            if (!isPhrase) {
                val (wLen, p2, rk) = computeWordIndexMeta(cleanText)
                put(COL_WORD_LEN, wLen)
                put(COL_PREFIX2, p2)
                put(COL_ROOT_KEY, rk)
                val mergedPhonetic = when {
                    existing == null -> incomingPhonetic
                    existing.phoneticUs.isBlank() -> incomingPhonetic
                    incomingPhonetic.isNotBlank() && allowStatusOverwrite -> incomingPhonetic
                    else -> existing.phoneticUs
                }
                val mergedUk = when {
                    existing == null -> incomingPhonetic
                    existing.phoneticUk.isBlank() -> incomingPhonetic
                    else -> existing.phoneticUk
                }
                put(COL_PHONETIC_US, mergedPhonetic)
                put(COL_PHONETIC_UK, mergedUk)
            }
            put(COL_POS, mergedPos)
            put(COL_MEANING_ZH, mergedMeaning)
            put(COL_UPDATED_AT, now)
            put(COL_STUDY_STATUS, resolvedStatus)
            put(COL_IS_IN_FINAL_CHECK, if (resolvedInFinal) 1 else 0)
            put(COL_IS_INHERITED_MASTERY_CHECK, if (resolvedInherited) 1 else 0)
            put(COL_IS_FAVORITE, if (if (existing == null || allowStatusOverwrite) item.isFavorite else (existing.isFavorite || item.isFavorite)) 1 else 0)
            put(COL_WORD_ERROR_COUNT, maxOf(existing?.wordErrorCount ?: 0, effectiveWordErr))
            put(COL_POS_ERROR_COUNT, maxOf(existing?.posErrorCount ?: 0, item.posErrorCount))
            put(COL_MEANING_ERROR_COUNT, maxOf(existing?.meaningErrorCount ?: 0, item.meaningErrorCount))
            put(COL_DICTATION_TOTAL_COUNT, maxOf(existing?.dictationTotalCount ?: 0, item.dictationTotalCount))
            put(
                COL_CONSECUTIVE_CORRECT_COUNT,
                if (existing == null || allowStatusOverwrite) item.consecutiveCorrectCount else maxOf(existing.consecutiveCorrectCount, item.consecutiveCorrectCount)
            )
            put(
                COL_SEQ_CORRECT_STREAK,
                if (existing == null || allowStatusOverwrite) item.seqCorrectStreak else maxOf(existing.seqCorrectStreak, item.seqCorrectStreak)
            )
            put(COL_DAILY_CORRECT_DAY_STREAK, maxOf(existing?.dailyCorrectDayStreak ?: 0, item.dailyCorrectDayStreak))
            put(COL_LAST_DAILY_CORRECT_DATE, item.lastDailyCorrectDate.ifBlank { existing?.lastDailyCorrectDate ?: "" })
            put(COL_LAST_DICTATION_CONTEXT_MODE, item.lastDictationContextMode.ifBlank { existing?.lastDictationContextMode ?: "SEQUENTIAL" })
            put(COL_EBBINGHAUS_STAGE, if (existing == null || allowStatusOverwrite) item.ebbinghausStage else maxOf(existing.ebbinghausStage, item.ebbinghausStage))
            put(COL_MEMORY_STABILITY, if (existing == null || allowStatusOverwrite) item.memoryStability else maxOf(existing.memoryStability, item.memoryStability))
            put(COL_LAST_STUDIED_TIME, maxOf(existing?.lastStudiedTime ?: 0L, item.lastStudiedTime))
            put(COL_LAST_ERROR_TIME, maxOf(existing?.lastErrorTime ?: 0L, item.lastErrorTime))
            put(COL_LAST_ERROR_REASONS, item.lastErrorReasons.ifBlank { existing?.lastErrorReasons ?: "" })
            put(COL_LAST_WORDBOOK_TITLE, wordbookTitle.trim().ifBlank { existing?.lastWordbookTitle ?: "" })
            put(COL_LAST_CHAPTER_NAME, item.chapterName.trim().ifBlank { existing?.lastChapterName ?: "" })
            put(COL_LAST_WRONG_SPELLING, item.lastWrongSpelling.ifBlank { existing?.lastWrongSpelling ?: "" })
            put(COL_HIGHLIGHT_BOLD_PART, item.highlightBoldPart.ifBlank { existing?.highlightBoldPart ?: "" })
            put(COL_LAST_WRONG_POS, item.lastWrongPos.ifBlank { existing?.lastWrongPos ?: "" })
            put(COL_LAST_WRONG_MEANING, item.lastWrongMeaning.ifBlank { existing?.lastWrongMeaning ?: "" })
            put(COL_LAST_ERROR_EXPLANATION, item.lastErrorExplanation.ifBlank { existing?.lastErrorExplanation ?: "" })
            val mergedTrack = item.trackType.uppercase().takeIf { it == "READ" || it == "WRITE" }
                ?: existing?.trackType
                ?: "WRITE"
            put(COL_TRACK_TYPE, mergedTrack)
            put(COL_STAGE1_DONE, if (if (existing == null || allowStatusOverwrite) item.stage1Done else (existing.stage1Done || item.stage1Done)) 1 else 0)
            put(COL_STAGE2_DONE, if (if (existing == null || allowStatusOverwrite) item.stage2Done else (existing.stage2Done || item.stage2Done)) 1 else 0)
            put(COL_HAD_MISTAKE, if (if (existing == null || allowStatusOverwrite) item.hadMistake else (existing.hadMistake || item.hadMistake)) 1 else 0)
            put(COL_FINAL_STREAK, if (existing == null || allowStatusOverwrite) item.finalStreak else maxOf(existing.finalStreak, item.finalStreak))
            put(COL_UNLOCK_AT, if (existing == null || allowStatusOverwrite) item.unlockAt else maxOf(existing.unlockAt, item.unlockAt))
            put(
                COL_W_PROXY_STAGE1_DONE,
                if (if (existing == null || allowStatusOverwrite) item.wProxyStage1Done else (existing.wProxyStage1Done || item.wProxyStage1Done)) 1 else 0
            )
        }

        if (existing == null) {
            db.insertWithOnConflict(tableName, null, values, SQLiteDatabase.CONFLICT_IGNORE)
        } else {
            db.update(tableName, values, "$keyCol = ? COLLATE NOCASE", arrayOf(existing.text))
        }
    }

    suspend fun syncWordItemToDb(
        item: com.k2fsa.sherpa.onnx.dictation.model.WordItem,
        wordbookTitle: String = "",
        allowStatusOverwrite: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val db = dbHelper?.writableDatabase ?: return@withContext
        runCatching {
            syncWordItemSync(db, item, wordbookTitle, allowStatusOverwrite)
        }.onFailure { e ->
            Log.w(TAG, "syncWordItemToDb failed for '${item.word}': ${e.message}")
        }
    }

    suspend fun batchSyncWordItemsToDb(
        items: List<com.k2fsa.sherpa.onnx.dictation.model.WordItem>,
        wordbookTitle: String = "",
        allowStatusOverwrite: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val db = dbHelper?.writableDatabase ?: return@withContext
        db.beginTransaction()
        try {
            for (item in items) {
                syncWordItemSync(db, item, wordbookTitle, allowStatusOverwrite)
            }
            db.setTransactionSuccessful()
        } catch (e: Exception) {
            Log.w(TAG, "batchSyncWordItemsToDb failed: ${e.message}")
        } finally {
            db.endTransaction()
        }
    }

    /**
     * 新增或更新单词 (非破坏性合并：保留已有音标/释义与学习进度)
     */
    suspend fun upsertWord(
        word: String,
        meaningZh: String,
        phoneticUs: String = "",
        pos: String = "",
        rawDef: String = "",
        source: String = "manual",
        wordErrorCount: Int = 0,
        posErrorCount: Int = 0,
        meaningErrorCount: Int = 0,
        dictationTotalCount: Int = 0,
        consecutiveCorrectCount: Int = 0,
        ebbinghausStage: Int = 0,
        memoryStability: Double = 1.0,
        lastStudiedTime: Long = 0L,
        seqCorrectStreak: Int = 0,
        dailyCorrectDayStreak: Int = 0,
        lastDailyCorrectDate: String = "",
        lastDictationContextMode: String = "SEQUENTIAL",
        lastWrongSpelling: String = "",
        highlightBoldPart: String = "",
        lastWrongPos: String = "",
        lastWrongMeaning: String = "",
        lastErrorExplanation: String = ""
    ) = withContext(Dispatchers.IO) {
        val cleanWord = word.trim()
        if (cleanWord.isEmpty()) return@withContext
        val db = dbHelper?.writableDatabase ?: return@withContext
        val existing = queryWord(db, cleanWord)
        val mergedPos = if (existing == null) pos.trim() else mergePosTags(existing.pos, pos.trim())
        val resolvedMeaning = meaningZh.trim().ifBlank { existing?.meaningZh ?: "" }
        val resolvedPhoneticUs = phoneticUs.trim().ifBlank { existing?.phoneticUs ?: "" }
        val resolvedPhoneticUk = phoneticUs.trim().ifBlank { existing?.phoneticUk ?: "" }
        val resolvedRawDef = rawDef.trim().ifBlank { existing?.rawDefinition ?: "" }

        val (wLen, p2, rk) = computeWordIndexMeta(cleanWord)
        val values = ContentValues().apply {
            if (existing == null) {
                put(COL_WORD, cleanWord)
                put(COL_SOURCE, source)
            }
            put(COL_WORD_LEN, wLen)
            put(COL_PREFIX2, p2)
            put(COL_ROOT_KEY, rk)
            put(COL_PHONETIC_US, resolvedPhoneticUs)
            put(COL_PHONETIC_UK, resolvedPhoneticUk)
            put(COL_POS, mergedPos)
            put(COL_MEANING_ZH, resolvedMeaning)
            put(COL_RAW_DEF, resolvedRawDef)
            put(COL_UPDATED_AT, System.currentTimeMillis())
            put(COL_WORD_ERROR_COUNT, maxOf(existing?.wordErrorCount ?: 0, wordErrorCount))
            put(COL_POS_ERROR_COUNT, maxOf(existing?.posErrorCount ?: 0, posErrorCount))
            put(COL_MEANING_ERROR_COUNT, maxOf(existing?.meaningErrorCount ?: 0, meaningErrorCount))
            put(COL_DICTATION_TOTAL_COUNT, maxOf(existing?.dictationTotalCount ?: 0, dictationTotalCount))
            put(COL_CONSECUTIVE_CORRECT_COUNT, if (dictationTotalCount > 0 || lastStudiedTime > 0L) consecutiveCorrectCount else (existing?.consecutiveCorrectCount ?: 0))
            put(COL_EBBINGHAUS_STAGE, if (dictationTotalCount > 0 || lastStudiedTime > 0L) ebbinghausStage else (existing?.ebbinghausStage ?: 0))
            put(COL_MEMORY_STABILITY, if (dictationTotalCount > 0 || lastStudiedTime > 0L) memoryStability else (existing?.memoryStability ?: 1.0))
            put(COL_LAST_STUDIED_TIME, maxOf(existing?.lastStudiedTime ?: 0L, lastStudiedTime))
            put(COL_SEQ_CORRECT_STREAK, if (dictationTotalCount > 0 || lastStudiedTime > 0L) seqCorrectStreak else (existing?.seqCorrectStreak ?: 0))
            put(COL_DAILY_CORRECT_DAY_STREAK, maxOf(existing?.dailyCorrectDayStreak ?: 0, dailyCorrectDayStreak))
            put(COL_LAST_DAILY_CORRECT_DATE, lastDailyCorrectDate.ifBlank { existing?.lastDailyCorrectDate ?: "" })
            put(COL_LAST_DICTATION_CONTEXT_MODE, lastDictationContextMode.ifBlank { existing?.lastDictationContextMode ?: "SEQUENTIAL" })
            put(COL_LAST_WRONG_SPELLING, lastWrongSpelling.ifBlank { existing?.lastWrongSpelling ?: "" })
            put(COL_HIGHLIGHT_BOLD_PART, highlightBoldPart.ifBlank { existing?.highlightBoldPart ?: "" })
            put(COL_LAST_WRONG_POS, lastWrongPos.ifBlank { existing?.lastWrongPos ?: "" })
            put(COL_LAST_WRONG_MEANING, lastWrongMeaning.ifBlank { existing?.lastWrongMeaning ?: "" })
            put(COL_LAST_ERROR_EXPLANATION, lastErrorExplanation.ifBlank { existing?.lastErrorExplanation ?: "" })
        }
        if (existing == null) {
            db.insertWithOnConflict(TABLE_WORDS, null, values, SQLiteDatabase.CONFLICT_IGNORE)
        } else {
            db.update(TABLE_WORDS, values, "$COL_WORD = ? COLLATE NOCASE", arrayOf(existing.text))
        }
    }

    /**
     * 新增或更新短语 (非破坏性合并：保留已有释义与学习进度)
     */
    suspend fun upsertPhrase(
        phrase: String,
        meaningZh: String,
        pos: String = "phr.",
        rawDef: String = "",
        source: String = "manual",
        wordErrorCount: Int = 0,
        posErrorCount: Int = 0,
        meaningErrorCount: Int = 0,
        dictationTotalCount: Int = 0,
        consecutiveCorrectCount: Int = 0,
        ebbinghausStage: Int = 0,
        memoryStability: Double = 1.0,
        lastStudiedTime: Long = 0L,
        seqCorrectStreak: Int = 0,
        dailyCorrectDayStreak: Int = 0,
        lastDailyCorrectDate: String = "",
        lastDictationContextMode: String = "SEQUENTIAL",
        lastWrongSpelling: String = "",
        highlightBoldPart: String = "",
        lastWrongPos: String = "",
        lastWrongMeaning: String = "",
        lastErrorExplanation: String = ""
    ) = withContext(Dispatchers.IO) {
        val cleanPhrase = phrase.trim()
        if (cleanPhrase.isEmpty()) return@withContext
        val db = dbHelper?.writableDatabase ?: return@withContext
        val existing = queryPhrase(db, cleanPhrase)
        val mergedPos = if (existing == null) {
            if (pos.isNotBlank()) pos.trim() else "phr."
        } else {
            mergePosTags(existing.pos, pos.trim()).ifBlank { "phr." }
        }
        val resolvedMeaning = meaningZh.trim().ifBlank { existing?.meaningZh ?: "" }
        val resolvedRawDef = rawDef.trim().ifBlank { existing?.rawDefinition ?: "" }

        val values = ContentValues().apply {
            if (existing == null) {
                put(COL_PHRASE, cleanPhrase)
                put(COL_SOURCE, source)
            }
            put(COL_POS, mergedPos)
            put(COL_MEANING_ZH, resolvedMeaning)
            put(COL_RAW_DEF, resolvedRawDef)
            put(COL_UPDATED_AT, System.currentTimeMillis())
            put(COL_WORD_ERROR_COUNT, maxOf(existing?.wordErrorCount ?: 0, wordErrorCount))
            put(COL_POS_ERROR_COUNT, maxOf(existing?.posErrorCount ?: 0, posErrorCount))
            put(COL_MEANING_ERROR_COUNT, maxOf(existing?.meaningErrorCount ?: 0, meaningErrorCount))
            put(COL_DICTATION_TOTAL_COUNT, maxOf(existing?.dictationTotalCount ?: 0, dictationTotalCount))
            put(COL_CONSECUTIVE_CORRECT_COUNT, if (dictationTotalCount > 0 || lastStudiedTime > 0L) consecutiveCorrectCount else (existing?.consecutiveCorrectCount ?: 0))
            put(COL_EBBINGHAUS_STAGE, if (dictationTotalCount > 0 || lastStudiedTime > 0L) ebbinghausStage else (existing?.ebbinghausStage ?: 0))
            put(COL_MEMORY_STABILITY, if (dictationTotalCount > 0 || lastStudiedTime > 0L) memoryStability else (existing?.memoryStability ?: 1.0))
            put(COL_LAST_STUDIED_TIME, maxOf(existing?.lastStudiedTime ?: 0L, lastStudiedTime))
            put(COL_SEQ_CORRECT_STREAK, if (dictationTotalCount > 0 || lastStudiedTime > 0L) seqCorrectStreak else (existing?.seqCorrectStreak ?: 0))
            put(COL_DAILY_CORRECT_DAY_STREAK, maxOf(existing?.dailyCorrectDayStreak ?: 0, dailyCorrectDayStreak))
            put(COL_LAST_DAILY_CORRECT_DATE, lastDailyCorrectDate.ifBlank { existing?.lastDailyCorrectDate ?: "" })
            put(COL_LAST_DICTATION_CONTEXT_MODE, lastDictationContextMode.ifBlank { existing?.lastDictationContextMode ?: "SEQUENTIAL" })
            put(COL_LAST_WRONG_SPELLING, lastWrongSpelling.ifBlank { existing?.lastWrongSpelling ?: "" })
            put(COL_HIGHLIGHT_BOLD_PART, highlightBoldPart.ifBlank { existing?.highlightBoldPart ?: "" })
            put(COL_LAST_WRONG_POS, lastWrongPos.ifBlank { existing?.lastWrongPos ?: "" })
            put(COL_LAST_WRONG_MEANING, lastWrongMeaning.ifBlank { existing?.lastWrongMeaning ?: "" })
            put(COL_LAST_ERROR_EXPLANATION, lastErrorExplanation.ifBlank { existing?.lastErrorExplanation ?: "" })
        }
        if (existing == null) {
            db.insertWithOnConflict(TABLE_PHRASES, null, values, SQLiteDatabase.CONFLICT_IGNORE)
        } else {
            db.update(TABLE_PHRASES, values, "$COL_PHRASE = ? COLLATE NOCASE", arrayOf(existing.text))
        }
    }

    /**
     * 重建 B-Tree 索引 (REINDEX)
     */
    suspend fun reindex(context: Context): Result<String> = withContext(Dispatchers.IO) {
        try {
            val db = dbHelper?.writableDatabase ?: return@withContext Result.failure(IllegalStateException("Database not ready"))
            db.execSQL("REINDEX words_dictionary")
            db.execSQL("REINDEX phrases_dictionary")
            refreshDbStats(context)
            Result.success("B-Tree 索引重建成功！双表查询性能已达峰值。")
        } catch (e: Exception) {
            Log.e(TAG, "Reindex failed", e)
            Result.failure(e)
        }
    }

    /**
     * 数据库碎片整理与压缩 (VACUUM)
     */
    suspend fun vacuum(context: Context): Result<String> = withContext(Dispatchers.IO) {
        try {
            val db = dbHelper?.writableDatabase ?: return@withContext Result.failure(IllegalStateException("Database not ready"))
            db.execSQL("VACUUM")
            refreshDbStats(context)
            Result.success("VACUUM 碎片整理完成！已回收全部未使用的物理磁盘页。")
        } catch (e: Exception) {
            Log.e(TAG, "Vacuum failed", e)
            Result.failure(e)
        }
    }

    fun getWritableDb(): SQLiteDatabase? {
        return dbHelper?.writableDatabase
    }

    fun getDbStats(context: Context): LexiconDbStats {
        val dbFile = context.getDatabasePath(DB_NAME)
        val sizeBytes = if (dbFile.exists()) dbFile.length() else 0L
        val formattedSize = if (sizeBytes > 1024 * 1024) {
            String.format("%.1f MB", sizeBytes.toDouble() / (1024.0 * 1024.0))
        } else {
            String.format("%.1f KB", sizeBytes.toDouble() / 1024.0)
        }

        var wordsCount = 0
        var phrasesCount = 0

        try {
            val db = dbHelper?.readableDatabase
            if (db != null && db.isOpen) {
                val cWords = db.rawQuery("SELECT COUNT(*) FROM $TABLE_WORDS", null)
                if (cWords.moveToFirst()) wordsCount = cWords.getInt(0)
                cWords.close()

                val cPhrases = db.rawQuery("SELECT COUNT(*) FROM $TABLE_PHRASES", null)
                if (cPhrases.moveToFirst()) phrasesCount = cPhrases.getInt(0)
                cPhrases.close()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read db counts", e)
        }

        return LexiconDbStats(
            dbPath = dbFile.absolutePath,
            sizeBytes = sizeBytes,
            formattedSize = formattedSize,
            wordsCount = wordsCount,
            phrasesCount = phrasesCount,
            isIndexHealthy = true
        )
    }

    suspend fun refreshDbStats(context: Context) = withContext(Dispatchers.IO) {
        _dbStatsFlow.value = getDbStats(context)
    }

    /**
     * 导出完整的二进制 lexicon_master.db 数据库文件
     */
    suspend fun exportDatabase(context: Context, outputStream: OutputStream): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val dbFile = context.getDatabasePath(DB_NAME)
            if (!dbFile.exists()) {
                return@withContext Result.failure(IllegalStateException("lexicon_master.db does not exist"))
            }
            // 强制将 WAL 日志全部落盘合并到主 db 文件，确保导出的单文件在其他手机上 100% 完整
            try {
                dbHelper?.writableDatabase?.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null)?.close()
            } catch (_: Exception) {}

            FileInputStream(dbFile).use { input ->
                input.copyTo(outputStream)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 替换本机 lexicon_master.db 数据库文件（支持换机直接迁移）
     */
    suspend fun replaceDatabase(context: Context, inputStream: InputStream): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            dbHelper?.close()
            val dbFile = context.getDatabasePath(DB_NAME)
            dbFile.parentFile?.mkdirs()
            // 清理残留 WAL/SHM 文件，防止新旧页冲突损坏数据库
            File(dbFile.absolutePath + "-wal").delete()
            File(dbFile.absolutePath + "-shm").delete()
            File(dbFile.absolutePath + "-journal").delete()

            FileOutputStream(dbFile).use { output ->
                inputStream.copyTo(output)
            }
            dbHelper = MasterDbHelper(context.applicationContext).also { helper ->
                helper.writableDatabase // 立即触发 checkAndMigrateColumns，保证旧版导出的 db 自动补齐全部字段
            }
            context.applicationContext
                .getSharedPreferences("lexicon_search_index_prefs", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("words_search_idx_v1", false)
                .apply()
            backfillSearchIndexesIfNeeded(context)
            refreshDbStats(context)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 将错题明细快照插入 error_batch_items 表
     */
    fun insertErrorBatchItem(
        batchId: String,
        word: String,
        wrongSpelling: String = "",
        highlightBoldPart: String = "",
        wrongPos: String = "",
        wrongMeaning: String = "",
        explanation: String = "",
        timestamp: Long = System.currentTimeMillis()
    ) {
        try {
            val db = dbHelper?.writableDatabase ?: return
            val cv = ContentValues().apply {
                put("id", java.util.UUID.randomUUID().toString())
                put("batch_id", batchId)
                put("word", word)
                put(COL_LAST_WRONG_SPELLING, wrongSpelling)
                put(COL_HIGHLIGHT_BOLD_PART, highlightBoldPart)
                put(COL_LAST_WRONG_POS, wrongPos)
                put(COL_LAST_WRONG_MEANING, wrongMeaning)
                put(COL_LAST_ERROR_EXPLANATION, explanation)
                put("timestamp", timestamp)
            }
            db.insert("error_batch_items", null, cv)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to insert error_batch_items: ${e.message}")
        }
    }

    /**
     * 同步更新单词/短语标熟及学习状态直接落盘到主数据库 (words_dictionary / phrases_dictionary & word_items)
     */
    fun updateWordStudyStatus(word: String, status: Int) {
        val cleanWord = word.trim()
        if (cleanWord.isEmpty()) return
        try {
            val db = dbHelper?.writableDatabase ?: return
            val now = System.currentTimeMillis()
            val cvItem = ContentValues().apply {
                put("study_status", status)
                put(COL_LAST_STUDIED_TIME, if (status != 0) now else 0L)
            }
            db.update(TABLE_WORD_ITEMS, cvItem, "$COL_WORD = ? COLLATE NOCASE", arrayOf(cleanWord))

            val isPhrase = cleanWord.contains(" ")
            val tableName = if (isPhrase) TABLE_PHRASES else TABLE_WORDS
            val keyCol = if (isPhrase) COL_PHRASE else COL_WORD
            val existing = if (isPhrase) queryPhrase(db, cleanWord) else queryWord(db, cleanWord)

            if (existing == null) {
                val cvInsert = ContentValues().apply {
                    put(keyCol, cleanWord)
                    if (isPhrase) put(COL_POS, "phr.")
                    put(COL_SOURCE, "wordbook_learned")
                    put(COL_UPDATED_AT, now)
                    put(COL_STUDY_STATUS, status)
                    put(COL_IS_IN_FINAL_CHECK, if (status == 2) 1 else 0)
                    put(COL_IS_INHERITED_MASTERY_CHECK, 0)
                    put(COL_LAST_STUDIED_TIME, if (status != 0) now else 0L)
                }
                db.insertWithOnConflict(tableName, null, cvInsert, SQLiteDatabase.CONFLICT_IGNORE)
            } else {
                val cvUpdate = ContentValues().apply {
                    put(COL_STUDY_STATUS, status)
                    put(COL_IS_IN_FINAL_CHECK, if (status == 2) 1 else 0)
                    if (status != 2) put(COL_IS_INHERITED_MASTERY_CHECK, 0)
                    put(COL_LAST_STUDIED_TIME, if (status != 0) maxOf(existing.lastStudiedTime, now) else existing.lastStudiedTime)
                    put(COL_UPDATED_AT, now)
                }
                db.update(tableName, cvUpdate, "$keyCol = ? COLLATE NOCASE", arrayOf(existing.text))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to updateWordStudyStatus: ${e.message}")
        }
    }

    /**
     * 获取数据库中全部已标熟 (study_status == 3) 的词条小写集合
     */
    suspend fun getAllMasteredTexts(): Set<String> = withContext(Dispatchers.IO) {
        val mastered = HashSet<String>()
        val db = dbHelper?.readableDatabase ?: return@withContext mastered
        for ((table, col) in listOf(TABLE_WORDS to COL_WORD, TABLE_PHRASES to COL_PHRASE)) {
            runCatching {
                val c = db.rawQuery(
                    "SELECT $col FROM $table WHERE $COL_STUDY_STATUS = 3",
                    null
                )
                while (c.moveToNext()) {
                    val t = c.getString(0)?.trim()?.lowercase()
                    if (!t.isNullOrBlank()) mastered.add(t)
                }
                c.close()
            }
        }
        mastered
    }

    /**
     * 查询数据库中持久化的已学习记录（即使原词书已被删除，学习与错题历史仍可在 DB 永久查到）
     */
    suspend fun getLearnedEntries(sinceTimestampMs: Long = 0L): List<LexiconSqliteEntry> = withContext(Dispatchers.IO) {
        val db = dbHelper?.readableDatabase ?: return@withContext emptyList()
        val list = mutableListOf<LexiconSqliteEntry>()
        val baseCond = "($COL_STUDY_STATUS >= 1 OR $COL_LAST_STUDIED_TIME > 0 OR $COL_DICTATION_TOTAL_COUNT > 0 OR $COL_WORD_ERROR_COUNT > 0 OR $COL_POS_ERROR_COUNT > 0 OR $COL_MEANING_ERROR_COUNT > 0 OR $COL_STAGE1_DONE = 1 OR $COL_STAGE2_DONE = 1 OR $COL_FINAL_STREAK > 0 OR $COL_UNLOCK_AT > 0)"
        val selection = if (sinceTimestampMs > 0L) "$baseCond AND $COL_LAST_STUDIED_TIME >= ?" else baseCond
        val args = if (sinceTimestampMs > 0L) arrayOf(sinceTimestampMs.toString()) else null

        for (table in listOf(TABLE_WORDS, TABLE_PHRASES)) {
            runCatching {
                val cursor = db.query(
                    table,
                    null,
                    selection,
                    args,
                    null,
                    null,
                    "$COL_LAST_STUDIED_TIME DESC"
                )
                while (cursor.moveToNext()) {
                    list.add(readEntryFromCursor(cursor, table))
                }
                cursor.close()
            }
        }
        list.sortedByDescending { it.lastStudiedTime }
    }

    /**
     * 将历史仅存在本地记忆库中的已标熟词批量补写入 DB，确保导库换机万无一失
     */
    suspend fun markMasteredTextsInDb(masteredTexts: Collection<String>) = withContext(Dispatchers.IO) {
        if (masteredTexts.isEmpty()) return@withContext
        val db = dbHelper?.writableDatabase ?: return@withContext
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            for (raw in masteredTexts) {
                val clean = raw.trim()
                if (clean.isEmpty()) continue
                val isPhrase = clean.contains(" ")
                val table = if (isPhrase) TABLE_PHRASES else TABLE_WORDS
                val col = if (isPhrase) COL_PHRASE else COL_WORD
                val existing = if (isPhrase) queryPhrase(db, clean) else queryWord(db, clean)
                if (existing == null) {
                    val cv = ContentValues().apply {
                        put(col, clean)
                        if (isPhrase) put(COL_POS, "phr.")
                        put(COL_SOURCE, "mastered_sync")
                        put(COL_STUDY_STATUS, 3)
                        put(COL_IS_IN_FINAL_CHECK, 0)
                        put(COL_LAST_STUDIED_TIME, now)
                        put(COL_UPDATED_AT, now)
                    }
                    db.insertWithOnConflict(table, null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                } else if (existing.studyStatus != 3) {
                    val cv = ContentValues().apply {
                        put(COL_STUDY_STATUS, 3)
                        put(COL_IS_IN_FINAL_CHECK, 0)
                        put(COL_IS_INHERITED_MASTERY_CHECK, 0)
                        put(COL_LAST_STUDIED_TIME, if (existing.lastStudiedTime > 0L) existing.lastStudiedTime else now)
                        put(COL_UPDATED_AT, now)
                    }
                    db.update(table, cv, "$col = ? COLLATE NOCASE", arrayOf(existing.text))
                }
            }
            db.setTransactionSuccessful()
        } catch (e: Exception) {
            Log.w(TAG, "markMasteredTextsInDb failed: ${e.message}")
        } finally {
            db.endTransaction()
        }
    }

    /**
     * 获取指定批次的错题快照详细映射表
     */
    fun getErrorBatchItemsMap(batchId: String): Map<String, ErrorBatchItemRecord> {
        val map = mutableMapOf<String, ErrorBatchItemRecord>()
        val db = dbHelper?.readableDatabase ?: return map
        var cursor: Cursor? = null
        try {
            cursor = db.query(
                "error_batch_items",
                null,
                "batch_id = ?",
                arrayOf(batchId),
                null, null, null
            )
            while (cursor.moveToNext()) {
                val word = cursor.getString(cursor.getColumnIndexOrThrow("word")) ?: continue
                val item = ErrorBatchItemRecord(
                    id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                    batchId = batchId,
                    word = word,
                    wrongSpelling = cursor.getString(cursor.getColumnIndexOrThrow(COL_LAST_WRONG_SPELLING)) ?: "",
                    highlightBoldPart = cursor.getString(cursor.getColumnIndexOrThrow(COL_HIGHLIGHT_BOLD_PART)) ?: "",
                    wrongPos = cursor.getString(cursor.getColumnIndexOrThrow(COL_LAST_WRONG_POS)) ?: "",
                    wrongMeaning = cursor.getString(cursor.getColumnIndexOrThrow(COL_LAST_WRONG_MEANING)) ?: "",
                    explanation = cursor.getString(cursor.getColumnIndexOrThrow(COL_LAST_ERROR_EXPLANATION)) ?: "",
                    timestamp = cursor.getLong(cursor.getColumnIndexOrThrow("timestamp"))
                )
                map[word.lowercase().trim()] = item
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to get error_batch_items for batch $batchId: ${e.message}")
        } finally {
            cursor?.close()
        }
        return map
    }

    /**
     * 智能反哺学习单个词条/短语到主词典库 (words_dictionary / phrases_dictionary)
     * 不存在则录入 (INSERT)，已存在且词性或释义为空则智能补全 (UPDATE)，绝不破坏学习进度与错题统计
     */
    fun learnWordOrPhrase(word: String, pos: String, meaning: String): LearnWordResult {
        val cleanWord = word.trim()
        if (cleanWord.isEmpty()) return LearnWordResult(isNew = false, isUpdated = false)
        val db = dbHelper?.writableDatabase ?: return LearnWordResult(isNew = false, isUpdated = false)
        val isPhrase = cleanWord.contains(" ")
        val tableName = if (isPhrase) TABLE_PHRASES else TABLE_WORDS
        val colWord = if (isPhrase) COL_PHRASE else COL_WORD

        val existing = if (isPhrase) queryPhrase(db, cleanWord) else queryWord(db, cleanWord)
        if (existing == null) {
            val cv = ContentValues().apply {
                put(colWord, cleanWord)
                if (!isPhrase) {
                    val (wLen, p2, rk) = computeWordIndexMeta(cleanWord)
                    put(COL_WORD_LEN, wLen)
                    put(COL_PREFIX2, p2)
                    put(COL_ROOT_KEY, rk)
                }
                put(COL_POS, pos)
                put(COL_MEANING_ZH, meaning)
                put(COL_SOURCE, "ai_grading_learned")
                put(COL_UPDATED_AT, System.currentTimeMillis())
            }
            db.insert(tableName, null, cv)
            return LearnWordResult(isNew = true, isUpdated = false)
        } else {
            val cv = ContentValues()
            var hasUpdate = false
            if (existing.pos.isBlank() && pos.isNotBlank()) {
                cv.put(COL_POS, pos)
                hasUpdate = true
            }
            if (existing.meaningZh.isBlank() && meaning.isNotBlank()) {
                cv.put(COL_MEANING_ZH, meaning)
                hasUpdate = true
            }
            if (hasUpdate) {
                cv.put(COL_UPDATED_AT, System.currentTimeMillis())
                db.update(tableName, cv, "$colWord = ? COLLATE NOCASE", arrayOf(cleanWord))
                return LearnWordResult(isNew = false, isUpdated = true)
            }
            return LearnWordResult(isNew = false, isUpdated = false)
        }
    }

    private fun prefixRangeUpperBound(prefixLower: String): String {
        if (prefixLower.isEmpty()) return ""
        return prefixLower.dropLast(1) + (prefixLower.last() + 1)
    }

    /**
     * 毫秒级中英文联想快搜（英文走 B-Tree 范围前缀索引，中文走释义模糊检索）
     */
    suspend fun searchQuick(rawQuery: String, limit: Int = 30): List<LexiconSqliteEntry> = withContext(Dispatchers.IO) {
        val q = rawQuery.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val db = dbHelper?.readableDatabase ?: return@withContext emptyList()
        val results = mutableListOf<LexiconSqliteEntry>()
        val seen = HashSet<String>()

        val hasChinese = q.any { it in '\u4E00'..'\u9FFF' }
        runCatching {
            if (hasChinese) {
                val likeArg = "%$q%"
                for (table in listOf(TABLE_WORDS, TABLE_PHRASES)) {
                    if (results.size >= limit) break
                    val remain = (limit - results.size).coerceAtLeast(1)
                    val c = db.query(
                        table,
                        null,
                        "$COL_MEANING_ZH LIKE ?",
                        arrayOf(likeArg),
                        null,
                        null,
                        if (table == TABLE_WORDS) "$COL_WORD_LEN ASC, $COL_WORD ASC" else "$COL_PHRASE ASC",
                        remain.toString()
                    )
                    while (c.moveToNext()) {
                        val entry = readEntryFromCursor(c, table)
                        if (seen.add(entry.text.lowercase(java.util.Locale.US))) {
                            results.add(entry)
                        }
                    }
                    c.close()
                }
            } else {
                val lower = q.lowercase(java.util.Locale.US)
                val upper = prefixRangeUpperBound(lower)
                // 1. 单词表 B-Tree 范围前缀查
                val c1 = db.query(
                    TABLE_WORDS,
                    null,
                    "$COL_WORD >= ? COLLATE NOCASE AND $COL_WORD < ? COLLATE NOCASE",
                    arrayOf(lower, upper),
                    null,
                    null,
                    "$COL_WORD_LEN ASC, $COL_WORD ASC",
                    limit.toString()
                )
                while (c1.moveToNext()) {
                    val entry = readEntryFromCursor(c1, TABLE_WORDS)
                    if (seen.add(entry.text.lowercase(java.util.Locale.US))) {
                        results.add(entry)
                    }
                }
                c1.close()

                // 2. 短语表范围前缀查
                if (results.size < limit) {
                    val remain = (limit - results.size).coerceAtLeast(1)
                    val c2 = db.query(
                        TABLE_PHRASES,
                        null,
                        "$COL_PHRASE >= ? COLLATE NOCASE AND $COL_PHRASE < ? COLLATE NOCASE",
                        arrayOf(lower, upper),
                        null,
                        null,
                        "$COL_PHRASE ASC",
                        remain.toString()
                    )
                    while (c2.moveToNext()) {
                        val entry = readEntryFromCursor(c2, TABLE_PHRASES)
                        if (seen.add(entry.text.lowercase(java.util.Locale.US))) {
                            results.add(entry)
                        }
                    }
                    c2.close()
                }

                // 3. 若命中极少（可能拼错末尾字母），借助 prefix2 + 长度区间补充容错候选
                if (results.size < 6 && lower.length >= 3 && !lower.contains(" ")) {
                    val p2 = lower.take(2)
                    val minLen = (lower.length - 2).coerceAtLeast(2)
                    val maxLen = lower.length + 2
                    val c3 = db.query(
                        TABLE_WORDS,
                        null,
                        "$COL_PREFIX2 = ? AND $COL_WORD_LEN BETWEEN ? AND ?",
                        arrayOf(p2, minLen.toString(), maxLen.toString()),
                        null,
                        null,
                        "$COL_WORD_LEN ASC",
                        "40"
                    )
                    val fuzzyExtras = mutableListOf<LexiconSqliteEntry>()
                    while (c3.moveToNext()) {
                        val entry = readEntryFromCursor(c3, TABLE_WORDS)
                        if (entry.text.lowercase(java.util.Locale.US) !in seen) {
                            fuzzyExtras.add(entry)
                        }
                    }
                    c3.close()
                    fuzzyExtras
                        .sortedBy { DualTrackQuizEngine.levenshtein(lower, it.text.lowercase(java.util.Locale.US)) }
                        .take((limit - results.size).coerceAtLeast(0))
                        .forEach { entry ->
                            if (seen.add(entry.text.lowercase(java.util.Locale.US))) {
                                results.add(entry)
                            }
                        }
                }
            }
        }.onFailure { e ->
            Log.w(TAG, "searchQuick failed for '$q': ${e.message}")
        }
        results
    }

    /**
     * 毫秒级家族树候选召回：root_key 索引 + 基词前缀 + 常见派生前缀变体
     */
    suspend fun queryFamilyCandidates(
        baseRootKey: String,
        baseWord: String,
        prefixVariants: List<String>,
        limit: Int = 60
    ): List<LexiconSqliteEntry> = withContext(Dispatchers.IO) {
        val db = dbHelper?.readableDatabase ?: return@withContext emptyList()
        val out = mutableListOf<LexiconSqliteEntry>()
        val seen = HashSet<String>()

        fun collectCursor(cursor: Cursor) {
            while (cursor.moveToNext() && out.size < limit) {
                val entry = readEntryFromCursor(cursor, TABLE_WORDS)
                if (seen.add(entry.text.lowercase(java.util.Locale.US))) {
                    out.add(entry)
                }
            }
            cursor.close()
        }

        runCatching {
            val rk = baseRootKey.trim().lowercase(java.util.Locale.US)
            if (rk.length >= 3) {
                collectCursor(
                    db.query(
                        TABLE_WORDS,
                        null,
                        "$COL_ROOT_KEY = ?",
                        arrayOf(rk),
                        null,
                        null,
                        "$COL_WORD_LEN ASC, $COL_WORD ASC",
                        limit.toString()
                    )
                )
            }
            val bw = baseWord.trim().lowercase(java.util.Locale.US)
            if (bw.length >= 3 && out.size < limit) {
                val stemPrefix = if (bw.endsWith("e") || bw.endsWith("y")) bw.dropLast(1) else bw
                if (stemPrefix.length >= 3) {
                    val upper = prefixRangeUpperBound(stemPrefix)
                    collectCursor(
                        db.query(
                            TABLE_WORDS,
                            null,
                            "$COL_WORD >= ? COLLATE NOCASE AND $COL_WORD < ? COLLATE NOCASE",
                            arrayOf(stemPrefix, upper),
                            null,
                            null,
                            "$COL_WORD_LEN ASC, $COL_WORD ASC",
                            (limit - out.size).coerceAtLeast(1).toString()
                        )
                    )
                }
                // 补充连字符复合词召回（如 commander -> commander-in-chief）
                if (out.size < limit) {
                    collectCursor(
                        db.query(
                            TABLE_WORDS,
                            null,
                            "$COL_WORD LIKE ? COLLATE NOCASE",
                            arrayOf("$bw-%"),
                            null,
                            null,
                            "$COL_WORD_LEN ASC, $COL_WORD ASC",
                            "12"
                        )
                    )
                }
            }
            for (pref in prefixVariants) {
                if (out.size >= limit) break
                val p = pref.trim().lowercase(java.util.Locale.US)
                if (p.length < 4) continue
                val upper = prefixRangeUpperBound(p)
                collectCursor(
                    db.query(
                        TABLE_WORDS,
                        null,
                        "$COL_WORD >= ? COLLATE NOCASE AND $COL_WORD < ? COLLATE NOCASE",
                        arrayOf(p, upper),
                        null,
                        null,
                        "$COL_WORD_LEN ASC",
                        "8"
                    )
                )
            }
        }.onFailure { e ->
            Log.w(TAG, "queryFamilyCandidates failed: ${e.message}")
        }
        out
    }

    /**
     * 毫秒级拼写形近词索引粗筛：
     * 0. 优先按前 3 字母 (prefix3) 命中高易混同前缀簇（如 tend -> tender / tent / tense / tenant），防短词被 limit 挤掉；
     * 1. 再走 (prefix2, word_len) 复合索引；
     * 2. 补充首字母相同 + 近长词捕获第 2 字母差异（adapt/adept）；
     * 3. 捕获首字母不同但主体相同的形近词（affect/effect, tend/bend/mend）。
     * 所有查询优先返回常见大纲词与用户词书词，避免生僻词典噪点占满配额。
     */
    suspend fun queryConfusableCandidates(word: String, limit: Int = 220): List<LexiconSqliteEntry> = withContext(Dispatchers.IO) {
        val clean = word.trim().lowercase(java.util.Locale.US)
        if (clean.length < 2 || clean.contains(" ")) return@withContext emptyList()
        val db = dbHelper?.readableDatabase ?: return@withContext emptyList()
        val out = mutableListOf<LexiconSqliteEntry>()
        val seen = HashSet<String>()
        seen.add(clean)

        val minLen = (clean.length - 2).coerceAtLeast(2)
        val maxLen = clean.length + 2
        val maxPrefix3Len = clean.length + 3
        val p2 = clean.take(2)
        val commonOrder = "CASE WHEN $COL_SOURCE IN ('ecdict_core','wordbook_learned','mastered_sync','ai_grading_learned') OR $COL_STUDY_STATUS > 0 THEN 0 ELSE 1 END ASC, $COL_WORD_LEN ASC"

        runCatching {
            // 0. 前 3 字母强匹配（如 tend -> ten* 稳抓 tender / tent / tense / tenant / tendon）
            if (clean.length >= 3) {
                val p3 = clean.take(3)
                val upper3 = prefixRangeUpperBound(p3)
                val c0 = db.query(
                    TABLE_WORDS,
                    null,
                    "$COL_WORD >= ? COLLATE NOCASE AND $COL_WORD < ? COLLATE NOCASE AND $COL_WORD_LEN BETWEEN ? AND ?",
                    arrayOf(p3, upper3, minLen.toString(), maxPrefix3Len.toString()),
                    null,
                    null,
                    commonOrder,
                    "90"
                )
                while (c0.moveToNext() && out.size < limit) {
                    val entry = readEntryFromCursor(c0, TABLE_WORDS)
                    if (seen.add(entry.text.lowercase(java.util.Locale.US))) {
                        out.add(entry)
                    }
                }
                c0.close()
            }

            // 1. 复合索引 (prefix2, word_len) 极速剪枝
            if (out.size < limit) {
                val c1 = db.query(
                    TABLE_WORDS,
                    null,
                    "$COL_PREFIX2 = ? AND $COL_WORD_LEN BETWEEN ? AND ?",
                    arrayOf(p2, minLen.toString(), maxLen.toString()),
                    null,
                    null,
                    commonOrder,
                    (limit - out.size).coerceAtLeast(1).toString()
                )
                while (c1.moveToNext() && out.size < limit) {
                    val entry = readEntryFromCursor(c1, TABLE_WORDS)
                    if (seen.add(entry.text.lowercase(java.util.Locale.US))) {
                        out.add(entry)
                    }
                }
                c1.close()
            }

            // 2. 补充首字母相同 + 长度差 <= 1 的一批词（捕获第 2 个字母不同如 desert/disert、adapt/adept、alter/altar、tend/trend）
            if (out.size < limit) {
                val first = clean.take(1)
                val upper = prefixRangeUpperBound(first)
                val c2 = db.query(
                    TABLE_WORDS,
                    null,
                    "$COL_WORD >= ? COLLATE NOCASE AND $COL_WORD < ? COLLATE NOCASE AND $COL_WORD_LEN BETWEEN ? AND ?",
                    arrayOf(first, upper, (clean.length - 1).coerceAtLeast(2).toString(), (clean.length + 1).toString()),
                    null,
                    null,
                    commonOrder,
                    "80"
                )
                while (c2.moveToNext() && out.size < limit) {
                    val entry = readEntryFromCursor(c2, TABLE_WORDS)
                    if (seen.add(entry.text.lowercase(java.util.Locale.US))) {
                        out.add(entry)
                    }
                }
                c2.close()
            }

            // 3. 捕获首字母不同但主体完全相同的经典形近词（如 affect/effect, emigrate/immigrate, allusion/illusion, tend/bend/mend）
            if (clean.length >= 4 && out.size < limit) {
                val tail = clean.substring(1)
                val c3 = db.query(
                    TABLE_WORDS,
                    null,
                    "$COL_WORD LIKE ? COLLATE NOCASE AND $COL_WORD_LEN BETWEEN ? AND ?",
                    arrayOf("_$tail", clean.length.toString(), (clean.length + 1).toString()),
                    null,
                    null,
                    commonOrder,
                    "16"
                )
                while (c3.moveToNext() && out.size < limit) {
                    val entry = readEntryFromCursor(c3, TABLE_WORDS)
                    if (seen.add(entry.text.lowercase(java.util.Locale.US))) {
                        out.add(entry)
                    }
                }
                c3.close()
            }
        }.onFailure { e ->
            Log.w(TAG, "queryConfusableCandidates failed for '$word': ${e.message}")
        }
        out
    }

    suspend fun recordSearchHistory(word: String) = withContext(Dispatchers.IO) {
        val clean = word.trim()
        if (clean.isEmpty()) return@withContext
        val db = dbHelper?.writableDatabase ?: return@withContext
        runCatching {
            val cv = ContentValues().apply {
                put(COL_WORD, clean)
                put(COL_SEARCHED_AT, System.currentTimeMillis())
            }
            db.insertWithOnConflict(TABLE_SEARCH_HISTORY, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    suspend fun getRecentSearchHistory(limit: Int = 12): List<String> = withContext(Dispatchers.IO) {
        val db = dbHelper?.readableDatabase ?: return@withContext emptyList()
        val list = mutableListOf<String>()
        runCatching {
            val c = db.query(
                TABLE_SEARCH_HISTORY,
                arrayOf(COL_WORD),
                null,
                null,
                null,
                null,
                "$COL_SEARCHED_AT DESC",
                limit.toString()
            )
            while (c.moveToNext()) {
                val w = c.getString(0)?.trim().orEmpty()
                if (w.isNotEmpty()) list.add(w)
            }
            c.close()
        }
        list
    }

    suspend fun clearSearchHistory() = withContext(Dispatchers.IO) {
        val db = dbHelper?.writableDatabase ?: return@withContext
        runCatching {
            db.delete(TABLE_SEARCH_HISTORY, null, null)
        }
    }

    /**
     * 离线查询包含指定单词（或其常见变形）的常用短语（查 phrases_dictionary 表 + 内存整词边界校验）
     */
    suspend fun queryRelatedPhrases(
        word: String,
        variants: List<String> = emptyList(),
        limit: Int = 12
    ): List<LexiconSqliteEntry> = withContext(Dispatchers.IO) {
        val clean = word.trim().lowercase(java.util.Locale.US)
        if (clean.length < 2 || clean.contains(" ")) return@withContext emptyList()
        val db = dbHelper?.readableDatabase ?: return@withContext emptyList()
        val out = mutableListOf<LexiconSqliteEntry>()
        val seen = HashSet<String>()
        val allTerms = (listOf(clean) + variants.map { it.trim().lowercase(java.util.Locale.US) })
            .filter { it.length >= 2 }
            .distinct()
        val boundaryRegex = Regex(
            "(?i)(?:^|[^a-z])(?:${allTerms.joinToString("|") { Regex.escape(it) }})(?:$|[^a-z])"
        )

        runCatching {
            val likeArg = "%$clean%"
            val c = db.query(
                TABLE_PHRASES,
                null,
                "$COL_PHRASE LIKE ? COLLATE NOCASE",
                arrayOf(likeArg),
                null,
                null,
                "LENGTH($COL_PHRASE) ASC, $COL_PHRASE ASC",
                (limit * 4).toString()
            )
            while (c.moveToNext() && out.size < limit) {
                val entry = readEntryFromCursor(c, TABLE_PHRASES)
                val pLower = entry.text.trim().lowercase(java.util.Locale.US)
                if (pLower.contains(" ") && boundaryRegex.containsMatchIn(pLower) && seen.add(pLower)) {
                    out.add(entry)
                }
            }
            c.close()
        }.onFailure { e ->
            Log.w(TAG, "queryRelatedPhrases failed for '$word': ${e.message}")
        }
        out
    }

    /**
     * 通过中文核心释义词反查离线词库中的同义词候选（严格限定单词、排除目标词自身）
     */
    suspend fun querySynonymCandidatesByChinese(
        chineseTokens: List<String>,
        excludeWord: String,
        limit: Int = 120
    ): List<LexiconSqliteEntry> = withContext(Dispatchers.IO) {
        val cleanTokens = chineseTokens
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()
            .take(6)
        if (cleanTokens.isEmpty()) return@withContext emptyList()
        val db = dbHelper?.readableDatabase ?: return@withContext emptyList()
        val excludeLower = excludeWord.trim().lowercase(java.util.Locale.US)
        val out = mutableListOf<LexiconSqliteEntry>()
        val seen = HashSet<String>()

        runCatching {
            val whereParts = cleanTokens.map { "$COL_MEANING_ZH LIKE ?" }
            val whereSql = "(${whereParts.joinToString(" OR ")}) AND $COL_WORD NOT LIKE '% %'"
            val args = cleanTokens.map { "%$it%" }.toTypedArray()
            val commonOrder = "CASE WHEN $COL_SOURCE IN ('ecdict_core','wordbook_learned','mastered_sync','ai_grading_learned') OR $COL_STUDY_STATUS > 0 THEN 0 ELSE 1 END ASC, $COL_WORD_ERROR_COUNT DESC, $COL_WORD_LEN ASC"
            val c = db.query(
                TABLE_WORDS,
                null,
                whereSql,
                args,
                null,
                null,
                commonOrder,
                (limit * 2).toString()
            )
            while (c.moveToNext() && out.size < limit) {
                val entry = readEntryFromCursor(c, TABLE_WORDS)
                val wLower = entry.text.trim().lowercase(java.util.Locale.US)
                if (wLower.length >= 2 &&
                    !wLower.contains(" ") &&
                    wLower != excludeLower &&
                    entry.meaningZh.isNotBlank() &&
                    seen.add(wLower)
                ) {
                    out.add(entry)
                }
            }
            c.close()
        }.onFailure { e ->
            Log.w(TAG, "querySynonymCandidatesByChinese failed for '$excludeWord': ${e.message}")
        }
        out
    }

    /**
     * 通过中文核心释义词反查离线短语库 (phrases_dictionary) 中的同义短语候选
     */
    suspend fun queryPhraseSynonymCandidatesByChinese(
        chineseTokens: List<String>,
        excludePhrase: String,
        limit: Int = 60
    ): List<LexiconSqliteEntry> = withContext(Dispatchers.IO) {
        val cleanTokens = chineseTokens
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()
            .take(6)
        if (cleanTokens.isEmpty()) return@withContext emptyList()
        val db = dbHelper?.readableDatabase ?: return@withContext emptyList()
        val excludeLower = excludePhrase.trim().lowercase(java.util.Locale.US)
        val out = mutableListOf<LexiconSqliteEntry>()
        val seen = HashSet<String>()

        runCatching {
            val whereParts = cleanTokens.map { "$COL_MEANING_ZH LIKE ?" }
            val whereSql = "(${whereParts.joinToString(" OR ")})"
            val args = cleanTokens.map { "%$it%" }.toTypedArray()
            val commonOrder = "CASE WHEN $COL_SOURCE IN ('ecdict_core','wordbook_learned','mastered_sync','ai_grading_learned') OR $COL_STUDY_STATUS > 0 THEN 0 ELSE 1 END ASC, $COL_WORD_ERROR_COUNT DESC, LENGTH($COL_PHRASE) ASC"
            val c = db.query(
                TABLE_PHRASES,
                null,
                whereSql,
                args,
                null,
                null,
                commonOrder,
                (limit * 2).toString()
            )
            while (c.moveToNext() && out.size < limit) {
                val entry = readEntryFromCursor(c, TABLE_PHRASES)
                val pLower = entry.text.trim().lowercase(java.util.Locale.US)
                if (pLower.length >= 3 &&
                    pLower != excludeLower &&
                    entry.meaningZh.isNotBlank() &&
                    seen.add(pLower)
                ) {
                    out.add(entry)
                }
            }
            c.close()
        }.onFailure { e ->
            Log.w(TAG, "queryPhraseSynonymCandidatesByChinese failed for '$excludePhrase': ${e.message}")
        }
        out
    }

    private val PURE_LOWER_COMMON_WORD = Regex("^[a-z]{3,16}$")

    /**
     * 刷题第 3 池专用：1~4ms 同步极速粗筛「大纲高频常见词子集」进内存供 DualTrackQuizEngine 精排。
     * 护栏：仅命中内置核心词库 (ecdict_core) 或用户已学/已同步词，并严格过滤纯小写字母 3~16 位单词，
     * 彻底屏蔽外部词典中的生僻词、人名地名与全大写缩写。
     */
    fun queryCommonDistractorsSync(
        targetWord: String,
        targetPosBucket: String,
        forLookalike: Boolean,
        limit: Int = 36
    ): List<LexiconSqliteEntry> {
        val clean = targetWord.trim().lowercase(java.util.Locale.US)
        if (clean.length < 2 || clean.contains(" ")) return emptyList()
        val db = dbHelper?.readableDatabase ?: return emptyList()

        val out = mutableListOf<LexiconSqliteEntry>()
        val seen = HashSet<String>(limit * 2)
        seen.add(clean)

        val commonSourceClause =
            "($COL_SOURCE IN ('ecdict_core','wordbook_learned','mastered_sync','ai_grading_learned') OR $COL_STUDY_STATUS > 0)"
        val posLikeArg: String? = when (targetPosBucket) {
            "v" -> "%v%"
            "n" -> "%n.%"
            "adj" -> "%a%"
            "adv" -> "%ad%"
            else -> null
        }

        fun drainCursor(c: Cursor) {
            try {
                while (c.moveToNext() && out.size < limit) {
                    val entry = readEntryFromCursor(c, TABLE_WORDS)
                    val raw = entry.text.trim()
                    if (raw.isEmpty() || raw[0].isUpperCase()) continue
                    val wl = raw.lowercase(java.util.Locale.US)
                    if (!PURE_LOWER_COMMON_WORD.matches(wl)) continue
                    if (entry.meaningZh.isBlank()) continue
                    if (seen.add(wl)) {
                        out.add(entry)
                    }
                }
            } finally {
                c.close()
            }
        }

        val minLen = (clean.length - 2).coerceAtLeast(3)
        val maxLen = (clean.length + 2).coerceAtMost(16)

        runCatching {
            if (forLookalike) {
                // 1. 走 idx_words_prefix2_len 联合索引：前 2 字母相同 + 长度差 <= 2（< 1ms）
                val p2 = clean.take(2)
                drainCursor(
                    db.query(
                        TABLE_WORDS,
                        null,
                        "$COL_PREFIX2 = ? AND $COL_WORD_LEN BETWEEN ? AND ? AND $commonSourceClause",
                        arrayOf(p2, minLen.toString(), maxLen.toString()),
                        null,
                        null,
                        null,
                        limit.toString()
                    )
                )

                // 2. 不足时补首字母相同 + 长度差 <= 1（捕获 adapt/adept、desert/disert）
                if (out.size < limit) {
                    val first = clean.take(1)
                    val upper = prefixRangeUpperBound(first)
                    drainCursor(
                        db.query(
                            TABLE_WORDS,
                            null,
                            "$COL_WORD >= ? COLLATE NOCASE AND $COL_WORD < ? COLLATE NOCASE AND $COL_WORD_LEN BETWEEN ? AND ? AND $commonSourceClause",
                            arrayOf(first, upper, (clean.length - 1).coerceAtLeast(3).toString(), (clean.length + 1).coerceAtMost(16).toString()),
                            null,
                            null,
                            null,
                            (limit - out.size + 12).toString()
                        )
                    )
                }

                // 3. 仍不足时按常见尾部 3 字母补一批同后缀形近词（走 idx_words_source_len 限长范围）
                if (out.size < limit && clean.length >= 5) {
                    val tail3 = clean.takeLast(3)
                    drainCursor(
                        db.query(
                            TABLE_WORDS,
                            null,
                            "$COL_SOURCE = 'ecdict_core' AND $COL_WORD_LEN BETWEEN ? AND ? AND $COL_WORD LIKE ? COLLATE NOCASE",
                            arrayOf(minLen.toString(), maxLen.toString(), "%$tail3"),
                            null,
                            null,
                            null,
                            (limit - out.size + 8).toString()
                        )
                    )
                }
            } else {
                // 英译汉模式：走主键 rowid 随机偏移（杜绝 ORDER BY RANDOM() 全表扫描），按主词性 + 高频护栏抽 36 条
                var maxRowId = 1L
                db.rawQuery("SELECT IFNULL(MAX(rowid), 1) FROM $TABLE_WORDS", null).use { rc ->
                    if (rc.moveToFirst()) maxRowId = rc.getLong(0).coerceAtLeast(1L)
                }
                val startRow = if (maxRowId > 60L) kotlin.random.Random.nextLong(1L, maxRowId) else 1L

                val posFilterSql = if (posLikeArg != null) " AND ($COL_POS LIKE ? OR $COL_MEANING_ZH LIKE ?)" else ""
                val args1 = if (posLikeArg != null) {
                    arrayOf(startRow.toString(), posLikeArg, posLikeArg)
                } else {
                    arrayOf(startRow.toString())
                }
                drainCursor(
                    db.query(
                        TABLE_WORDS,
                        null,
                        "rowid >= ? AND $commonSourceClause AND $COL_WORD_LEN BETWEEN 3 AND 15$posFilterSql",
                        args1,
                        null,
                        null,
                        null,
                        (limit * 2).toString()
                    )
                )

                // 若随机起点靠近表尾导致条数不足，绕回表头补足（同样走 rowid 范围，1ms 内完成）
                if (out.size < limit) {
                    val args2 = if (posLikeArg != null) {
                        arrayOf(startRow.toString(), posLikeArg, posLikeArg)
                    } else {
                        arrayOf(startRow.toString())
                    }
                    drainCursor(
                        db.query(
                            TABLE_WORDS,
                            null,
                            "rowid < ? AND $commonSourceClause AND $COL_WORD_LEN BETWEEN 3 AND 15$posFilterSql",
                            args2,
                            null,
                            null,
                            null,
                            ((limit - out.size) * 2).toString()
                        )
                    )
                }
            }
        }.onFailure { e ->
            Log.w(TAG, "queryCommonDistractorsSync failed for '$targetWord': ${e.message}")
        }
        return out
    }

    /**
     * 批量写入/覆盖 AI 精校词族与同义词记录（按 word_lower 执行 INSERT OR REPLACE）
     * 返回 Pair(newlyAddedCount, overwrittenCount)
     */
    suspend fun upsertAiWordRelationsBatch(
        records: List<AiWordRelationRecord>
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        if (records.isEmpty()) return@withContext (0 to 0)
        val db = dbHelper?.writableDatabase ?: return@withContext (0 to 0)
        var added = 0
        var overwritten = 0

        db.beginTransaction()
        try {
            val existKeys = HashSet<String>()
            db.rawQuery("SELECT word_lower FROM $TABLE_AI_WORD_RELATIONS", null).use { c ->
                while (c.moveToNext()) {
                    c.getString(0)?.trim()?.lowercase(java.util.Locale.US)?.let { existKeys.add(it) }
                }
            }
            val stmt = db.compileStatement(
                """
                INSERT OR REPLACE INTO $TABLE_AI_WORD_RELATIONS
                (word_lower, parent_word, root_note, family_json, synonyms_json, updated_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """.trimIndent()
            )
            try {
                for (rec in records) {
                    val key = rec.wordLower.trim().lowercase(java.util.Locale.US)
                    if (key.isEmpty()) continue
                    if (key in existKeys) {
                        overwritten++
                    } else {
                        added++
                        existKeys.add(key)
                    }
                    stmt.bindString(1, key)
                    stmt.bindString(2, rec.parentWord)
                    stmt.bindString(3, rec.rootNote)
                    stmt.bindString(4, AiWordRelationsCodec.serializeFamilyEdges(rec.familyEdges))
                    stmt.bindString(5, AiWordRelationsCodec.serializeSynonyms(rec.synonymsBySense))
                    stmt.bindLong(6, rec.updatedAt)
                    stmt.executeInsert()
                    stmt.clearBindings()
                }
            } finally {
                stmt.close()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        _aiRelationsVersionFlow.value = _aiRelationsVersionFlow.value + 1L
        added to overwritten
    }

    fun getAiWordRelationSync(wordLower: String): AiWordRelationRecord? {
        val clean = wordLower.trim().lowercase(java.util.Locale.US)
        if (clean.isEmpty()) return null
        val db = dbHelper?.readableDatabase ?: return null
        return runCatching {
            db.query(
                TABLE_AI_WORD_RELATIONS,
                arrayOf("word_lower", "parent_word", "root_note", "family_json", "synonyms_json", "updated_at"),
                "word_lower = ? COLLATE NOCASE",
                arrayOf(clean),
                null, null, null, "1"
            ).use { c ->
                if (!c.moveToFirst()) return@use null
                val wl = c.getString(0)?.trim()?.lowercase(java.util.Locale.US) ?: clean
                AiWordRelationRecord(
                    wordLower = wl,
                    parentWord = c.getString(1).orEmpty(),
                    rootNote = c.getString(2).orEmpty(),
                    familyEdges = AiWordRelationsCodec.deserializeFamilyEdges(c.getString(3).orEmpty(), wl),
                    synonymsBySense = AiWordRelationsCodec.deserializeSynonyms(c.getString(4).orEmpty()),
                    updatedAt = c.getLong(5)
                )
            }
        }.getOrNull()
    }

    fun getAiWordRelationsBatchSync(wordsLower: Collection<String>): Map<String, AiWordRelationRecord> {
        val cleanList = wordsLower.map { it.trim().lowercase(java.util.Locale.US) }.filter { it.isNotEmpty() }.distinct()
        if (cleanList.isEmpty()) return emptyMap()
        val db = dbHelper?.readableDatabase ?: return emptyMap()
        val out = HashMap<String, AiWordRelationRecord>(cleanList.size)
        runCatching {
            cleanList.chunked(80).forEach { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                db.rawQuery(
                    "SELECT word_lower, parent_word, root_note, family_json, synonyms_json, updated_at FROM $TABLE_AI_WORD_RELATIONS WHERE word_lower IN ($placeholders)",
                    chunk.toTypedArray()
                ).use { c ->
                    while (c.moveToNext()) {
                        val wl = c.getString(0)?.trim()?.lowercase(java.util.Locale.US).orEmpty()
                        if (wl.isEmpty()) continue
                        out[wl] = AiWordRelationRecord(
                            wordLower = wl,
                            parentWord = c.getString(1).orEmpty(),
                            rootNote = c.getString(2).orEmpty(),
                            familyEdges = AiWordRelationsCodec.deserializeFamilyEdges(c.getString(3).orEmpty(), wl),
                            synonymsBySense = AiWordRelationsCodec.deserializeSynonyms(c.getString(4).orEmpty()),
                            updatedAt = c.getLong(5)
                        )
                    }
                }
            }
        }
        return out
    }

    /**
     * 反向查表：查找 ai_word_relations 中 parent_word 命中指定父词集合的独立 AI 记录，
     * 便于父词家族树自动补全未在父词 fam 中列出的已精校子词及其下级子树。
     */
    fun getAiWordRelationsByParentBatchSync(parentsLower: Collection<String>): List<AiWordRelationRecord> {
        val cleanList = parentsLower.map { it.trim().lowercase(java.util.Locale.US) }.filter { it.isNotEmpty() }.distinct()
        if (cleanList.isEmpty()) return emptyList()
        val db = dbHelper?.readableDatabase ?: return emptyList()
        val out = mutableListOf<AiWordRelationRecord>()
        runCatching {
            val placeholders = cleanList.joinToString(",") { "?" }
            db.rawQuery(
                "SELECT word_lower, parent_word, root_note, family_json, synonyms_json, updated_at FROM $TABLE_AI_WORD_RELATIONS WHERE parent_word IN ($placeholders)",
                cleanList.toTypedArray()
            ).use { c ->
                while (c.moveToNext()) {
                    val wl = c.getString(0)?.trim()?.lowercase(java.util.Locale.US).orEmpty()
                    if (wl.isEmpty()) continue
                    out.add(
                        AiWordRelationRecord(
                            wordLower = wl,
                            parentWord = c.getString(1)?.trim()?.lowercase(java.util.Locale.US).orEmpty(),
                            rootNote = c.getString(2)?.trim().orEmpty(),
                            familyEdges = AiWordRelationsCodec.deserializeFamilyEdges(c.getString(3).orEmpty(), wl),
                            synonymsBySense = AiWordRelationsCodec.deserializeSynonyms(c.getString(4).orEmpty()),
                            updatedAt = c.getLong(5)
                        )
                    )
                }
            }
        }
        return out
    }

    /**
     * 反向检索 AI 精校同义词：当查询词本身尚无独立 AI 记录时，
     * 自动复用其他已精校词条 syn 中提到过该词的同义词组（双向共享 AI 精校成果）。
     */
    fun findReverseAiSynonymsSync(targetLower: String, limit: Int = 8): List<Pair<String, List<String>>> {
        val clean = targetLower.trim().lowercase(java.util.Locale.US)
        if (clean.length < 2) return emptyList()
        val db = dbHelper?.readableDatabase ?: return emptyList()
        val out = mutableListOf<Pair<String, List<String>>>()
        runCatching {
            db.rawQuery(
                "SELECT word_lower, synonyms_json FROM $TABLE_AI_WORD_RELATIONS WHERE synonyms_json LIKE ? COLLATE NOCASE LIMIT ?",
                arrayOf("%\"$clean\"%", limit.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    val sourceWord = c.getString(0)?.trim()?.lowercase(java.util.Locale.US).orEmpty()
                    if (sourceWord.isEmpty() || sourceWord == clean) continue
                    val synMap = AiWordRelationsCodec.deserializeSynonyms(c.getString(1).orEmpty())
                    for ((sense, groupWords) in synMap) {
                        if (groupWords.any { it.trim().equals(clean, ignoreCase = true) }) {
                            val peers = buildList {
                                add(sourceWord)
                                groupWords.forEach { w ->
                                    val wl = w.trim().lowercase(java.util.Locale.US)
                                    if (wl.isNotEmpty() && wl != clean && wl != sourceWord) add(w.trim())
                                }
                            }
                            if (peers.isNotEmpty()) {
                                out.add(sense to peers)
                            }
                        }
                    }
                }
            }
        }
        return out
    }

    suspend fun getAllVerifiedAiRelationKeys(): Set<String> = withContext(Dispatchers.IO) {
        val db = dbHelper?.readableDatabase ?: return@withContext emptySet()
        val keys = HashSet<String>()
        runCatching {
            db.rawQuery("SELECT word_lower FROM $TABLE_AI_WORD_RELATIONS", null).use { c ->
                while (c.moveToNext()) {
                    val w = c.getString(0)?.trim()?.lowercase(java.util.Locale.US).orEmpty()
                    if (w.isNotEmpty()) keys.add(w)
                }
            }
        }
        keys
    }

    suspend fun exportAllAiWordRelationsAsJsonl(): String = withContext(Dispatchers.IO) {
        val db = dbHelper?.readableDatabase ?: return@withContext ""
        val sb = StringBuilder()
        runCatching {
            db.rawQuery(
                "SELECT word_lower, parent_word, root_note, family_json, synonyms_json, updated_at FROM $TABLE_AI_WORD_RELATIONS ORDER BY word_lower ASC",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val wl = c.getString(0)?.trim()?.lowercase(java.util.Locale.US).orEmpty()
                    if (wl.isEmpty()) continue
                    val rec = AiWordRelationRecord(
                        wordLower = wl,
                        parentWord = c.getString(1).orEmpty(),
                        rootNote = c.getString(2).orEmpty(),
                        familyEdges = AiWordRelationsCodec.deserializeFamilyEdges(c.getString(3).orEmpty(), wl),
                        synonymsBySense = AiWordRelationsCodec.deserializeSynonyms(c.getString(4).orEmpty()),
                        updatedAt = c.getLong(5)
                    )
                    sb.appendLine(AiWordRelationsCodec.toJsonlLine(rec))
                }
            }
        }
        sb.toString().trimEnd()
    }

    /**
     * 直接统计整个 lexicon_master.db 中 words_dictionary 与 phrases_dictionary 的 AI 校验覆盖率，
     * 避免出现「统计仅限单本词书」或「关系表总数 > 主表总数」导致进度条超过 100%。
     */
    suspend fun getAiDbCoverageStats(): AiDbCoverageStats = withContext(Dispatchers.IO) {
        val db = dbHelper?.readableDatabase ?: return@withContext AiDbCoverageStats()
        fun querySingleInt(sql: String): Int =
            runCatching {
                db.rawQuery(sql, null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
            }.getOrDefault(0)

        val wordsTotal = querySingleInt("SELECT COUNT(*) FROM $TABLE_WORDS")
        val wordsVerified = querySingleInt(
            """
            SELECT COUNT(*) FROM $TABLE_WORDS w
            WHERE EXISTS (
                SELECT 1 FROM $TABLE_AI_WORD_RELATIONS r
                WHERE r.word_lower = LOWER(TRIM(w.$COL_WORD))
            )
            """.trimIndent()
        )
        val phrasesTotal = querySingleInt("SELECT COUNT(*) FROM $TABLE_PHRASES")
        val phrasesVerified = querySingleInt(
            """
            SELECT COUNT(*) FROM $TABLE_PHRASES p
            WHERE EXISTS (
                SELECT 1 FROM $TABLE_AI_WORD_RELATIONS r
                WHERE r.word_lower = LOWER(TRIM(p.$COL_PHRASE))
            )
            """.trimIndent()
        )
        val relationsTotal = querySingleInt("SELECT COUNT(*) FROM $TABLE_AI_WORD_RELATIONS")

        AiDbCoverageStats(
            wordsTotal = wordsTotal,
            wordsVerified = wordsVerified,
            phrasesTotal = phrasesTotal,
            phrasesVerified = phrasesVerified,
            relationsTableTotal = relationsTotal
        )
    }

    /**
     * 从整个 lexicon_master.db 扫描所有未经过 AI 校验的单词或词组，
     * 按字母顺序 (COLLATE NOCASE) 流式写出为 UTF-8 纯文本 .txt：
     * 每行格式：`词条 | 词性 释义`（若无词性/释义则只写词条）。
     * @return 实际导出的未校验条目数
     */
    suspend fun exportUnverifiedEntriesAsTxt(
        isPhrase: Boolean,
        outputStream: OutputStream
    ): Int = withContext(Dispatchers.IO) {
        val db = dbHelper?.readableDatabase ?: return@withContext 0
        val table = if (isPhrase) TABLE_PHRASES else TABLE_WORDS
        val keyCol = if (isPhrase) COL_PHRASE else COL_WORD
        var exportedCount = 0

        val sql = """
            SELECT $keyCol, $COL_POS, $COL_MEANING_ZH
            FROM $table t
            WHERE NOT EXISTS (
                SELECT 1 FROM $TABLE_AI_WORD_RELATIONS r
                WHERE r.word_lower = LOWER(TRIM(t.$keyCol))
            )
            ORDER BY t.$keyCol COLLATE NOCASE ASC
        """.trimIndent()

        outputStream.bufferedWriter(StandardCharsets.UTF_8).use { writer ->
            db.rawQuery(sql, null).use { c ->
                while (c.moveToNext()) {
                    val term = c.getString(0)?.trim().orEmpty()
                    if (term.isEmpty()) continue
                    val pos = c.getString(1)?.trim().orEmpty()
                    val meaning = c.getString(2)
                        ?.replace("\r\n", " ")
                        ?.replace("\n", " ")
                        ?.replace("\r", " ")
                        ?.trim()
                        .orEmpty()
                    val desc = listOf(pos, meaning).filter { it.isNotBlank() }.joinToString(" ")
                    if (desc.isNotBlank()) {
                        writer.write("$term | $desc")
                    } else {
                        writer.write(term)
                    }
                    writer.newLine()
                    exportedCount++
                }
            }
            writer.flush()
        }
        exportedCount
    }
}
