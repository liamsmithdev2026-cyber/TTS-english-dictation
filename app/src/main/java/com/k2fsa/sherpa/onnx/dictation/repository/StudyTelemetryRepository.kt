package com.k2fsa.sherpa.onnx.dictation.repository

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.SystemClock
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.k2fsa.sherpa.onnx.dictation.engine.AutoFamiliarPromotionEngine
import com.k2fsa.sherpa.onnx.dictation.engine.ChannelMode
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine
import com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine
import com.k2fsa.sherpa.onnx.dictation.model.ChapterInfo
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.parser.GradingWordItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil

/**
 * v2.0 学习日志与效率推断导出规范枚举常量（严格只读契约）
 */
object StudyTelemetryConstants {
    const val TRACK_W = "W"
    const val TRACK_R = "R"

    const val ROUTE_DICT_ONLY = "DICT_ONLY"
    const val ROUTE_READ_PREP = "READ_PREP"
    const val ROUTE_R_3DAY = "R_3DAY"

    const val STAGE_SEQ_1 = "SEQ_1"
    const val STAGE_SEQ_2 = "SEQ_2"
    const val STAGE_PREP_1 = "PREP_1"
    const val STAGE_PREP_2 = "PREP_2"
    const val STAGE_DAY_1 = "DAY_1"
    const val STAGE_DAY_2 = "DAY_2"
    const val STAGE_DAY_3 = "DAY_3"
    const val STAGE_FINAL_SHUFFLE = "FINAL_SHUFFLE"

    const val MODALITY_DICTATION = "DICTATION"
    const val MODALITY_CHOICE = "CHOICE"

    const val ERR_SPELL = "SPELL"
    const val ERR_POS = "POS"
    const val ERR_MEANING = "MEANING"
    const val ERR_CONFUSE = "CONFUSE"
    const val ERR_TIMEOUT = "TIMEOUT"
    const val ERR_BLANK = "BLANK"
    const val ERR_MULTI = "MULTI"

    const val STATUS_NEW = "NEW"
    const val STATUS_LEARNING = "LEARNING"
    const val STATUS_REQUEUE = "REQUEUE"
    const val STATUS_MASTERED = "MASTERED"
}

data class StudySessionEntity(
    val sessionId: String,
    val wordbookId: String,
    val wordbookTitle: String,
    val startTs: Long,
    val endTs: Long,
    val dateStr: String,
    val track: String,
    val route: String,
    val stage: String,
    val modality: String,
    val unitRange: String,
    val batchSize: Int,
    val passCnt: Int,
    val requeueCnt: Int,
    val newlyMasteredCnt: Int,
    val avgWordLen: Double,
    val gapSinceLastMin: Int,
    val pendingBefore: Int,
    val ttsSpeed: Double,
    val replayCnt: Int,
    val pauseCnt: Int,
    val rtMedianMs: Int,
    val rtP90Ms: Int,
    val fastCnt: Int,
    val optionChgCnt: Int,
    val r2wCnt: Int,
    val maxWrongStreak: Int,
    val spellCnt: Int,
    val posCnt: Int,
    val meanCnt: Int,
    val blankCnt: Int,
    val tailErrRate: Double,
    val orderedWordsJson: String,
    val isGraded: Boolean,
    val isCompleted: Boolean
)

data class ErrorEventEntity(
    val id: String,
    val sessionId: String,
    val eventTs: Long,
    val dateStr: String,
    val track: String,
    val stage: String,
    val itemIndex: Int,
    val batchSize: Int,
    val word: String,
    val errType: String,
    val userInput: String,
    val correctRef: String,
    val distractorWord: String
)

data class WordTelemetryEntity(
    val word: String,
    val lastRoute: String,
    val wTotalAttempts: Int,
    val wPassCount: Int,
    val wFinalRequeueCount: Int,
    val wBlankCount: Int,
    val rTotalAttempts: Int,
    val rErrorCount: Int,
    val rRtSumMs: Long,
    val rRtCount: Int,
    val lastActiveDate: String,
    val lastActiveTs: Long
)

data class DailyBacklogSnapshot(
    val dateStr: String,
    val pendingWCount: Int,
    val pendingRCount: Int,
    val updatedAt: Long
)

data class CalendarDayStudyStatus(
    val dateStr: String,
    val hasStudy: Boolean,
    val durationMinutes: Int,
    val sessionCount: Int
)

data class ChoiceItemTelemetry(
    val itemIndex: Int,
    val word: WordItem,
    val netRtMs: Long,
    val isCorrect: Boolean,
    val optionChanges: Int = 0,
    val rightToWrong: Boolean = false,
    val errType: String = "",
    val userInput: String = "-",
    val correctRef: String = "-",
    val distractorWord: String = "-",
    val newlyMastered: Boolean = false,
    val stageOverride: String? = null
)

data class ChoiceSessionPayload(
    val startTs: Long,
    val endTs: Long,
    val wordbookId: String,
    val track: String,
    val route: String,
    val stage: String,
    val words: List<WordItem>,
    val ttsSpeed: Double = -1.0,
    val replayCnt: Int = 0,
    val pauseCnt: Int = 0,
    val itemRecords: List<ChoiceItemTelemetry>
)

/**
 * 轻量内存单题计时与行为指纹采集器（严格剔除回顾/切后台/弹窗暂停时长）
 */
class ChoiceSessionTelemetryTracker {
    var sessionStartTs: Long = System.currentTimeMillis()
        private set

    var replayCount: Int = 0
        private set

    var pauseCount: Int = 0
        private set

    private var activeQuestionKey: String? = null
    private var activeStartElapsedMs: Long = 0L
    private var accumulatedActiveMs: Long = 0L
    private var isTimerRunning: Boolean = false
    private var currentOptionChanges: Int = 0

    private val records = mutableListOf<ChoiceItemTelemetry>()
    private var flushed: Boolean = false

    fun reset(nowMs: Long = System.currentTimeMillis()) {
        sessionStartTs = nowMs
        replayCount = 0
        pauseCount = 0
        activeQuestionKey = null
        activeStartElapsedMs = 0L
        accumulatedActiveMs = 0L
        isTimerRunning = false
        currentOptionChanges = 0
        records.clear()
        flushed = false
    }

    fun onQuestionShown(word: WordItem, cursorKey: String) {
        if (activeQuestionKey == cursorKey) return
        activeQuestionKey = cursorKey
        accumulatedActiveMs = 0L
        currentOptionChanges = 0
        activeStartElapsedMs = SystemClock.elapsedRealtime()
        isTimerRunning = true
    }

    fun pauseTimer(countAsPause: Boolean = true) {
        if (!isTimerRunning) return
        val elapsed = (SystemClock.elapsedRealtime() - activeStartElapsedMs).coerceAtLeast(0L)
        accumulatedActiveMs += elapsed
        isTimerRunning = false
        if (countAsPause) {
            pauseCount += 1
        }
    }

    fun resumeTimer() {
        if (isTimerRunning || activeQuestionKey == null) return
        activeStartElapsedMs = SystemClock.elapsedRealtime()
        isTimerRunning = true
    }

    fun recordReplay() {
        replayCount += 1
    }

    fun recordOptionChange() {
        currentOptionChanges += 1
    }

    fun finishQuestion(
        itemIndex: Int,
        word: WordItem,
        isCorrect: Boolean,
        rightToWrong: Boolean = false,
        errType: String = "",
        userInput: String = "-",
        correctRef: String = "-",
        distractorWord: String = "-",
        newlyMastered: Boolean = false,
        stageOverride: String? = null
    ) {
        val tailActive = if (isTimerRunning) {
            (SystemClock.elapsedRealtime() - activeStartElapsedMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val netRt = (accumulatedActiveMs + tailActive).coerceIn(1L, 600_000L)
        isTimerRunning = false
        activeQuestionKey = null
        accumulatedActiveMs = 0L

        records.add(
            ChoiceItemTelemetry(
                itemIndex = itemIndex.coerceAtLeast(1),
                word = word,
                netRtMs = netRt,
                isCorrect = isCorrect,
                optionChanges = currentOptionChanges,
                rightToWrong = rightToWrong,
                errType = errType,
                userInput = userInput.ifBlank { "-" },
                correctRef = correctRef.ifBlank { "-" },
                distractorWord = distractorWord.ifBlank { "-" },
                newlyMastered = newlyMastered,
                stageOverride = stageOverride
            )
        )
        currentOptionChanges = 0
    }

    fun peekRecords(): List<ChoiceItemTelemetry> = records.toList()

    fun consumeIfNotFlushed(): List<ChoiceItemTelemetry>? {
        if (flushed || records.isEmpty()) return null
        flushed = true
        return records.toList()
    }
}

object StudyTelemetryRepository {
    private const val TAG = "StudyTelemetryRepo"
    private val mutex = Mutex()
    private val gson = Gson()
    private val telemetryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun launchFinishDictationSession(
        context: Context,
        repository: WordbookRepository,
        sessionId: String?,
        endTs: Long,
        replayCnt: Int,
        pauseCnt: Int
    ) {
        if (sessionId.isNullOrBlank()) return
        val appCtx = context.applicationContext
        telemetryScope.launch {
            finishDictationSession(appCtx, repository, sessionId, endTs, replayCnt, pauseCnt)
        }
    }

    fun launchRecordChoiceSessionCompleted(
        context: Context,
        repository: WordbookRepository,
        payload: ChoiceSessionPayload
    ) {
        if (payload.itemRecords.isEmpty()) return
        val appCtx = context.applicationContext
        telemetryScope.launch {
            recordChoiceSessionCompleted(appCtx, repository, payload)
        }
    }

    fun formatDateStr(ts: Long): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ts))
    }

    private fun getDb(context: Context): SQLiteDatabase? {
        LexiconSqliteEngine.initialize(context)
        return LexiconSqliteEngine.getWritableDb()
    }

    fun computeUnitRange(words: List<WordItem>, chapters: List<ChapterInfo>): String {
        if (words.isEmpty() || chapters.isEmpty()) return "-"
        val indices = words.mapNotNull { w ->
            val idx = chapters.indexOfFirst {
                it.id == w.chapterId || (w.chapterName.isNotBlank() && it.name.trim() == w.chapterName.trim())
            }
            if (idx >= 0) idx else null
        }.distinct().sorted()
        if (indices.isEmpty()) return "-"
        val labels = indices.map { idx ->
            WordbookRepository.formatUnitShortLabel(chapters, idx)
        }.distinct()
        return if (labels.size == 1) {
            labels.first()
        } else {
            "${labels.first()}-${labels.last()}"
        }
    }

    fun computeAvgWordLen(words: List<WordItem>): Double {
        if (words.isEmpty()) return 0.0
        val total = words.sumOf { it.word.replace(" ", "").trim().length }
        return total.toDouble() / words.size.toDouble()
    }

    suspend fun queryPendingBacklog(
        context: Context,
        repository: WordbookRepository,
        updateSnapshot: Boolean = true
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val currentWb = repository.currentWordbookFlow.value
        val currentWords = if (currentWb != null) repository.getWords(currentWb.id) else emptyList()
        val pendingW = currentWords.count { w ->
            DualTrackQuizEngine.effectiveTrack(w) == DualTrackQuizEngine.TRACK_WRITE &&
                w.studyStatus != 3 &&
                (w.studyStatus == 2 ||
                    w.isInFinalCheck ||
                    (w.studyStatus == 1 &&
                        (w.wordErrorCount > 0 || w.errorCount > 0 || w.meaningErrorCount > 0 || w.posErrorCount > 0 || w.hadMistake)))
        }

        val globalR = repository.getAllGlobalReadingWords()
        val unresolvedMistakeWords = ReadingMistakeRepository.mistakesFlow.value
            .filter { !it.resolved }
            .map { it.word.trim().lowercase(Locale.US) }
            .toSet()
        val pendingR = globalR.count { w ->
            w.studyStatus != 3 &&
                (WordbookRepository.isDemotedUnitId(w.chapterId) ||
                    w.word.trim().lowercase(Locale.US) in unresolvedMistakeWords)
        }

        if (updateSnapshot) {
            upsertDailyBacklogSnapshot(context, formatDateStr(System.currentTimeMillis()), pendingW, pendingR)
        }
        pendingW to pendingR
    }

    private suspend fun upsertDailyBacklogSnapshot(
        context: Context,
        dateStr: String,
        pendingW: Int,
        pendingR: Int
    ) = mutex.withLock {
        val db = getDb(context) ?: return@withLock
        runCatching {
            val cv = ContentValues().apply {
                put("date_str", dateStr)
                put("pending_w_count", pendingW.coerceAtLeast(0))
                put("pending_r_count", pendingR.coerceAtLeast(0))
                put("updated_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict(
                LexiconSqliteEngine.TABLE_DAILY_BACKLOG_SNAPSHOTS,
                null,
                cv,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }.onFailure {
            Log.w(TAG, "upsertDailyBacklogSnapshot failed: ${it.message}")
        }
    }

    private fun queryGapSinceLastMinInternal(db: SQLiteDatabase, nowTs: Long): Int {
        var lastEndTs = 0L
        runCatching {
            val c = db.rawQuery(
                "SELECT end_ts FROM ${LexiconSqliteEngine.TABLE_STUDY_SESSIONS} WHERE is_completed = 1 AND end_ts > 0 AND end_ts <= ? ORDER BY end_ts DESC LIMIT 1",
                arrayOf(nowTs.toString())
            )
            if (c.moveToFirst()) {
                lastEndTs = c.getLong(0)
            }
            c.close()
        }
        if (lastEndTs <= 0L) return -1
        val diffMin = ((nowTs - lastEndTs).coerceAtLeast(0L) / 60_000L).toInt()
        return diffMin.coerceAtMost(720)
    }

    /**
     * 听写开听时自动创建一条 DICTATION 会话埋点
     */
    suspend fun startDictationSession(
        context: Context,
        repository: WordbookRepository,
        wordbookId: String,
        words: List<WordItem>,
        sessionMode: String,
        ttsSpeed: Float
    ): String? = withContext(Dispatchers.IO) {
        if (words.isEmpty()) return@withContext null
        val now = System.currentTimeMillis()
        val sessionId = "dic_${now}_${UUID.randomUUID().toString().take(6)}"
        val wb = repository.getAllWordbooks().firstOrNull { it.id == wordbookId }
        val wbTitle = wb?.title.orEmpty()
        val unitRange = computeUnitRange(words, wb?.chapters.orEmpty())
        val avgLen = computeAvgWordLen(words)
        val stage = when {
            sessionMode == AutoFamiliarPromotionEngine.MODE_FINAL_MASTERY_CHECK -> StudyTelemetryConstants.STAGE_FINAL_SHUFFLE
            else -> {
                val seq2Count = words.count { it.seqCorrectStreak >= 1 }
                if (seq2Count * 2 >= words.size) StudyTelemetryConstants.STAGE_SEQ_2 else StudyTelemetryConstants.STAGE_SEQ_1
            }
        }
        val (pendingW, _) = queryPendingBacklog(context, repository, updateSnapshot = false)
        val orderedJson = gson.toJson(words.map { it.word.trim() })

        mutex.withLock {
            val db = getDb(context) ?: return@withContext null
            val gapMin = queryGapSinceLastMinInternal(db, now)
            runCatching {
                val cv = ContentValues().apply {
                    put("session_id", sessionId)
                    put("wordbook_id", wordbookId)
                    put("wordbook_title", wbTitle)
                    put("start_ts", now)
                    put("end_ts", 0L)
                    put("date_str", formatDateStr(now))
                    put("track", StudyTelemetryConstants.TRACK_W)
                    put("route", StudyTelemetryConstants.ROUTE_DICT_ONLY)
                    put("stage", stage)
                    put("modality", StudyTelemetryConstants.MODALITY_DICTATION)
                    put("unit_range", unitRange)
                    put("batch_size", words.size)
                    put("pass_cnt", -1)
                    put("requeue_cnt", -1)
                    put("newly_mastered_cnt", 0)
                    put("avg_word_len", avgLen)
                    put("gap_since_last_min", gapMin)
                    put("pending_before", pendingW)
                    put("tts_speed", if (ttsSpeed > 0f) ttsSpeed.toDouble() else -1.0)
                    put("replay_cnt", 0)
                    put("pause_cnt", 0)
                    put("rt_median_ms", -1)
                    put("rt_p90_ms", -1)
                    put("fast_cnt", -1)
                    put("option_chg_cnt", -1)
                    put("r2w_cnt", -1)
                    put("max_wrong_streak", -1)
                    put("spell_cnt", -1)
                    put("pos_cnt", -1)
                    put("mean_cnt", -1)
                    put("blank_cnt", -1)
                    put("tail_err_rate", -1.0)
                    put("ordered_words_json", orderedJson)
                    put("is_graded", 0)
                    put("is_completed", 0)
                }
                db.insertWithOnConflict(
                    LexiconSqliteEngine.TABLE_STUDY_SESSIONS,
                    null,
                    cv,
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }.onFailure {
                Log.w(TAG, "startDictationSession failed: ${it.message}")
            }
        }
        sessionId
    }

    /**
     * 听写完成或退出时收尾写入 end_ts / replay_cnt / pause_cnt
     */
    suspend fun finishDictationSession(
        context: Context,
        repository: WordbookRepository,
        sessionId: String?,
        endTs: Long,
        replayCnt: Int,
        pauseCnt: Int
    ) = withContext(Dispatchers.IO) {
        if (sessionId.isNullOrBlank()) return@withContext
        mutex.withLock {
            val db = getDb(context) ?: return@withContext
            runCatching {
                val cv = ContentValues().apply {
                    put("end_ts", endTs)
                    put("replay_cnt", replayCnt.coerceAtLeast(0))
                    put("pause_cnt", pauseCnt.coerceAtLeast(0))
                    put("is_completed", 1)
                }
                db.update(
                    LexiconSqliteEngine.TABLE_STUDY_SESSIONS,
                    cv,
                    "session_id = ?",
                    arrayOf(sessionId)
                )
            }.onFailure {
                Log.w(TAG, "finishDictationSession failed: ${it.message}")
            }
        }
        queryPendingBacklog(context, repository, updateSnapshot = true)
    }

    /**
     * 拍照 AI 批改 TXT 导入后，自动回填对应 DICTATION 会话的错因指纹、末尾错误率并记录 error_events
     */
    suspend fun backfillDictationGrading(
        context: Context,
        repository: WordbookRepository,
        sessionIdHint: String?,
        wordbookId: String,
        channelMode: ChannelMode,
        gradedItems: List<GradingWordItem>,
        newlyMasteredCount: Int
    ) = withContext(Dispatchers.IO) {
        if (gradedItems.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val importedKeys = gradedItems.map { it.word.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
        val wb = repository.getAllWordbooks().firstOrNull { it.id == wordbookId }
        val wbTitle = wb?.title.orEmpty()

        val (pendingW, _) = queryPendingBacklog(context, repository, updateSnapshot = false)

        mutex.withLock {
            val db = getDb(context) ?: return@withContext
            runCatching {
                var matchedSessionId: String? = null
                var matchedStage: String = if (channelMode == ChannelMode.FINAL_VERIFICATION) {
                    StudyTelemetryConstants.STAGE_FINAL_SHUFFLE
                } else {
                    StudyTelemetryConstants.STAGE_SEQ_1
                }
                var matchedOrderedWords: List<String> = emptyList()
                var matchedBatchSize = gradedItems.size

                // 1. 优先按 sessionIdHint 精准匹配
                if (!sessionIdHint.isNullOrBlank()) {
                    val c = db.query(
                        LexiconSqliteEngine.TABLE_STUDY_SESSIONS,
                        arrayOf("session_id", "stage", "ordered_words_json", "batch_size"),
                        "session_id = ?",
                        arrayOf(sessionIdHint),
                        null, null, null, "1"
                    )
                    if (c.moveToFirst()) {
                        matchedSessionId = c.getString(0)
                        matchedStage = c.getString(1) ?: matchedStage
                        matchedOrderedWords = parseOrderedWords(c.getString(2))
                        matchedBatchSize = c.getInt(3).takeIf { it > 0 } ?: gradedItems.size
                    }
                    c.close()
                }

                // 2. 兜底匹配近 24 小时词单重合度 >= 50% 的最新未批改 DICTATION 会话
                if (matchedSessionId == null) {
                    val sinceTs = now - 86_400_000L
                    val c = db.query(
                        LexiconSqliteEngine.TABLE_STUDY_SESSIONS,
                        arrayOf("session_id", "stage", "ordered_words_json", "batch_size"),
                        "modality = ? AND is_graded = 0 AND start_ts >= ?",
                        arrayOf(StudyTelemetryConstants.MODALITY_DICTATION, sinceTs.toString()),
                        null, null, "start_ts DESC", "10"
                    )
                    while (c.moveToNext()) {
                        val sid = c.getString(0)
                        val stg = c.getString(1) ?: matchedStage
                        val oWords = parseOrderedWords(c.getString(2))
                        val oSet = oWords.map { it.lowercase(Locale.US) }.toSet()
                        val overlap = if (oSet.isNotEmpty()) importedKeys.intersect(oSet).size else 0
                        if (oSet.isNotEmpty() && overlap >= (oSet.size * 0.5).toInt().coerceAtLeast(1)) {
                            matchedSessionId = sid
                            matchedStage = stg
                            matchedOrderedWords = oWords
                            matchedBatchSize = c.getInt(3).takeIf { it > 0 } ?: oWords.size
                            break
                        }
                    }
                    c.close()
                }

                // 3. 若用户未用 App 播报直接导入批改 TXT，自动补建一条 DICTATION 会话保证数据闭环
                if (matchedSessionId == null) {
                    val newId = "dic_imp_${now}_${UUID.randomUUID().toString().take(6)}"
                    matchedSessionId = newId
                    matchedOrderedWords = gradedItems.map { it.word.trim() }
                    matchedBatchSize = gradedItems.size
                    val avgLen = if (gradedItems.isNotEmpty()) {
                        gradedItems.sumOf { it.word.replace(" ", "").trim().length }.toDouble() / gradedItems.size
                    } else 0.0
                    val gapMin = queryGapSinceLastMinInternal(db, now)
                    val cvInsert = ContentValues().apply {
                        put("session_id", newId)
                        put("wordbook_id", wordbookId)
                        put("wordbook_title", wbTitle)
                        put("start_ts", now - (gradedItems.size * 15_000L).coerceAtLeast(60_000L))
                        put("end_ts", now)
                        put("date_str", formatDateStr(now))
                        put("track", StudyTelemetryConstants.TRACK_W)
                        put("route", StudyTelemetryConstants.ROUTE_DICT_ONLY)
                        put("stage", matchedStage)
                        put("modality", StudyTelemetryConstants.MODALITY_DICTATION)
                        put("unit_range", "-")
                        put("batch_size", matchedBatchSize)
                        put("newly_mastered_cnt", newlyMasteredCount)
                        put("avg_word_len", avgLen)
                        put("gap_since_last_min", gapMin)
                        put("pending_before", pendingW)
                        put("tts_speed", -1.0)
                        put("replay_cnt", 0)
                        put("pause_cnt", 0)
                        put("rt_median_ms", -1)
                        put("rt_p90_ms", -1)
                        put("fast_cnt", -1)
                        put("option_chg_cnt", -1)
                        put("r2w_cnt", -1)
                        put("max_wrong_streak", -1)
                        put("ordered_words_json", gson.toJson(matchedOrderedWords))
                        put("is_graded", 1)
                        put("is_completed", 1)
                    }
                    db.insertWithOnConflict(
                        LexiconSqliteEngine.TABLE_STUDY_SESSIONS,
                        null,
                        cvInsert,
                        SQLiteDatabase.CONFLICT_REPLACE
                    )
                }

                // 构建 1-based 序号映射
                val orderIndexMap = HashMap<String, Int>()
                matchedOrderedWords.forEachIndexed { i, w ->
                    val k = w.trim().lowercase(Locale.US)
                    if (k.isNotEmpty() && !orderIndexMap.containsKey(k)) {
                        orderIndexMap[k] = i + 1
                    }
                }
                val batchSize = matchedBatchSize.coerceAtLeast(gradedItems.size).coerceAtLeast(1)

                var passCnt = 0
                var requeueCnt = 0
                var spellCnt = 0
                var posCnt = 0
                var meanCnt = 0
                var blankCnt = 0

                val gradedOutcomeByIndex = mutableListOf<Pair<Int, Boolean>>() // (itemIndex, isCorrect)
                val dateStr = formatDateStr(now)
                val isFinalStage = matchedStage == StudyTelemetryConstants.STAGE_FINAL_SHUFFLE ||
                    channelMode == ChannelMode.FINAL_VERIFICATION

                gradedItems.forEachIndexed { idx, item ->
                    val wl = item.word.trim().lowercase(Locale.US)
                    val itemIdx = orderIndexMap[wl] ?: (idx + 1)
                    val isFullOk = item.isWordCorrect && item.isPosCorrect && item.isMeaningCorrect
                    gradedOutcomeByIndex.add(itemIdx to isFullOk)

                    val isBlank = !item.isWordCorrect && (
                        item.userWrongWord.isBlank() ||
                            item.userWrongWord.contains("未写") ||
                            item.userWrongWord.contains("留空") ||
                            item.userWrongWord.trim() == "-"
                        )

                    if (isFullOk) {
                        passCnt += 1
                    } else {
                        requeueCnt += 1
                        val wrongDims = buildList {
                            if (!item.isWordCorrect) add(StudyTelemetryConstants.ERR_SPELL)
                            if (!item.isPosCorrect) add(StudyTelemetryConstants.ERR_POS)
                            if (!item.isMeaningCorrect) add(StudyTelemetryConstants.ERR_MEANING)
                        }
                        if (isBlank) blankCnt += 1
                        if (!item.isWordCorrect) spellCnt += 1
                        if (!item.isPosCorrect) posCnt += 1
                        if (!item.isMeaningCorrect) meanCnt += 1

                        val errType = when {
                            isBlank -> StudyTelemetryConstants.ERR_BLANK
                            wrongDims.size >= 2 -> StudyTelemetryConstants.ERR_MULTI
                            wrongDims.isNotEmpty() -> wrongDims.first()
                            else -> StudyTelemetryConstants.ERR_SPELL
                        }
                        val userInput = when {
                            isBlank -> "留空"
                            errType == StudyTelemetryConstants.ERR_SPELL -> item.userWrongWord
                            errType == StudyTelemetryConstants.ERR_POS -> item.userWrongPos
                            errType == StudyTelemetryConstants.ERR_MEANING -> item.userWrongMeaning
                            else -> listOf(item.userWrongWord, item.userWrongPos, item.userWrongMeaning)
                                .filter { it.isNotBlank() }.joinToString(" / ")
                        }.ifBlank { "-" }
                        val correctRef = when (errType) {
                            StudyTelemetryConstants.ERR_POS -> item.pos.ifBlank { item.word }
                            StudyTelemetryConstants.ERR_MEANING -> item.meaning.ifBlank { item.word }
                            else -> listOf(item.word, item.pos, item.meaning).filter { it.isNotBlank() }.joinToString(" ")
                        }.ifBlank { "-" }

                        val errCv = ContentValues().apply {
                            put("id", "err_${now}_${UUID.randomUUID().toString().take(8)}")
                            put("session_id", matchedSessionId)
                            put("event_ts", now + idx)
                            put("date_str", dateStr)
                            put("track", StudyTelemetryConstants.TRACK_W)
                            put("stage", matchedStage)
                            put("item_index", itemIdx)
                            put("batch_size", batchSize)
                            put("word", item.word.trim())
                            put("err_type", errType)
                            put("user_input", userInput)
                            put("correct_ref", correctRef)
                            put("distractor_word", "-")
                        }
                        db.insertWithOnConflict(
                            LexiconSqliteEngine.TABLE_ERROR_EVENTS,
                            null,
                            errCv,
                            SQLiteDatabase.CONFLICT_REPLACE
                        )
                    }

                    // 更新 word_telemetry_stats
                    upsertWordTelemetryInternal(
                        db = db,
                        word = item.word.trim(),
                        lastRoute = StudyTelemetryConstants.ROUTE_DICT_ONLY,
                        wAttemptDelta = 1,
                        wPassDelta = if (isFullOk) 1 else 0,
                        wFinalRequeueDelta = if (isFinalStage && !isFullOk) 1 else 0,
                        wBlankDelta = if (isBlank) 1 else 0,
                        rAttemptDelta = 0,
                        rErrDelta = 0,
                        rRtDeltaMs = 0L,
                        dateStr = dateStr,
                        nowTs = now
                    )
                }

                // 末尾 10 词错误率（按听写顺序最后 min(10, batchSize) 词）
                val sortedByOrder = gradedOutcomeByIndex.sortedBy { it.first }
                val tailWindow = sortedByOrder.takeLast(minOf(10, sortedByOrder.size))
                val tailErrRate = if (tailWindow.isNotEmpty()) {
                    tailWindow.count { !it.second } * 100.0 / tailWindow.size.toDouble()
                } else {
                    -1.0
                }

                val updateCv = ContentValues().apply {
                    if (isFinalStage) {
                        put("stage", StudyTelemetryConstants.STAGE_FINAL_SHUFFLE)
                    }
                    put("pass_cnt", passCnt)
                    put("requeue_cnt", requeueCnt)
                    put("newly_mastered_cnt", newlyMasteredCount)
                    put("spell_cnt", spellCnt)
                    put("pos_cnt", posCnt)
                    put("mean_cnt", meanCnt)
                    put("blank_cnt", blankCnt)
                    put("tail_err_rate", tailErrRate)
                    put("is_graded", 1)
                    put("is_completed", 1)
                }
                db.update(
                    LexiconSqliteEngine.TABLE_STUDY_SESSIONS,
                    updateCv,
                    "session_id = ?",
                    arrayOf(matchedSessionId)
                )
            }.onFailure {
                Log.w(TAG, "backfillDictationGrading failed: ${it.message}")
            }
        }
        queryPendingBacklog(context, repository, updateSnapshot = true)
    }

    /**
     * 选择题模态（Step1 / Step2 / 代刷 / FinalCheck）完成分组落库
     */
    suspend fun recordChoiceSessionCompleted(
        context: Context,
        repository: WordbookRepository,
        payload: ChoiceSessionPayload
    ) = withContext(Dispatchers.IO) {
        if (payload.itemRecords.isEmpty()) return@withContext
        val endTs = payload.endTs.coerceAtLeast(payload.startTs + 1000L)
        val dateStr = formatDateStr(endTs)
        val wb = repository.getAllWordbooks().firstOrNull { it.id == payload.wordbookId }
        val wbTitle = wb?.title.orEmpty()
        val unitRange = computeUnitRange(payload.words.ifEmpty { payload.itemRecords.map { it.word } }, wb?.chapters.orEmpty())
        val avgLen = computeAvgWordLen(payload.words.ifEmpty { payload.itemRecords.map { it.word } })
        val (pendingW, pendingR) = queryPendingBacklog(context, repository, updateSnapshot = false)
        val pendingBefore = if (payload.track == StudyTelemetryConstants.TRACK_W) pendingW else pendingR

        val recs = payload.itemRecords
        val batchSize = recs.size.coerceAtLeast(1)
        val passCnt = recs.count { it.isCorrect }
        val requeueCnt = batchSize - passCnt
        val newlyMasteredCnt = recs.count { it.newlyMastered }

        val sortedRts = recs.map { it.netRtMs.coerceAtLeast(1L) }.sorted()
        val rtMedianMs = sortedRts[sortedRts.size / 2].toInt()
        val p90Idx = (ceil(0.9 * sortedRts.size).toInt() - 1).coerceIn(0, sortedRts.lastIndex)
        val rtP90Ms = sortedRts[p90Idx].toInt()

        val fastCnt = recs.count { it.netRtMs in 1L..1199L }
        val optionChgCnt = recs.sumOf { it.optionChanges.coerceAtLeast(0) }
        val r2wCnt = recs.count { it.rightToWrong }

        var curStreak = 0
        var maxWrongStreak = 0
        for (r in recs) {
            if (!r.isCorrect) {
                curStreak += 1
                if (curStreak > maxWrongStreak) maxWrongStreak = curStreak
            } else {
                curStreak = 0
            }
        }

        val tailWindow = recs.takeLast(minOf(10, recs.size))
        val tailErrRate = if (tailWindow.isNotEmpty()) {
            tailWindow.count { !it.isCorrect } * 100.0 / tailWindow.size.toDouble()
        } else {
            -1.0
        }

        val sessionId = "cho_${endTs}_${UUID.randomUUID().toString().take(6)}"

        mutex.withLock {
            val db = getDb(context) ?: return@withContext
            val gapMin = queryGapSinceLastMinInternal(db, payload.startTs)
            runCatching {
                val cv = ContentValues().apply {
                    put("session_id", sessionId)
                    put("wordbook_id", payload.wordbookId)
                    put("wordbook_title", wbTitle)
                    put("start_ts", payload.startTs)
                    put("end_ts", endTs)
                    put("date_str", dateStr)
                    put("track", payload.track)
                    put("route", payload.route)
                    put("stage", payload.stage)
                    put("modality", StudyTelemetryConstants.MODALITY_CHOICE)
                    put("unit_range", unitRange)
                    put("batch_size", batchSize)
                    put("pass_cnt", passCnt)
                    put("requeue_cnt", requeueCnt)
                    put("newly_mastered_cnt", newlyMasteredCnt)
                    put("avg_word_len", avgLen)
                    put("gap_since_last_min", gapMin)
                    put("pending_before", pendingBefore)
                    put("tts_speed", payload.ttsSpeed)
                    put("replay_cnt", payload.replayCnt.coerceAtLeast(0))
                    put("pause_cnt", payload.pauseCnt.coerceAtLeast(0))
                    put("rt_median_ms", rtMedianMs)
                    put("rt_p90_ms", rtP90Ms)
                    put("fast_cnt", fastCnt)
                    put("option_chg_cnt", optionChgCnt)
                    put("r2w_cnt", r2wCnt)
                    put("max_wrong_streak", maxWrongStreak)
                    put("spell_cnt", -1)
                    put("pos_cnt", -1)
                    put("mean_cnt", -1)
                    put("blank_cnt", -1)
                    put("tail_err_rate", tailErrRate)
                    put("ordered_words_json", gson.toJson(recs.map { it.word.word.trim() }))
                    put("is_graded", 1)
                    put("is_completed", 1)
                }
                db.insertWithOnConflict(
                    LexiconSqliteEngine.TABLE_STUDY_SESSIONS,
                    null,
                    cv,
                    SQLiteDatabase.CONFLICT_REPLACE
                )

                recs.forEachIndexed { idx, r ->
                    if (!r.isCorrect) {
                        val errType = r.errType.ifBlank { StudyTelemetryConstants.ERR_CONFUSE }
                        val errCv = ContentValues().apply {
                            put("id", "err_${endTs}_${UUID.randomUUID().toString().take(8)}")
                            put("session_id", sessionId)
                            put("event_ts", endTs + idx)
                            put("date_str", dateStr)
                            put("track", payload.track)
                            put("stage", r.stageOverride ?: payload.stage)
                            put("item_index", r.itemIndex.coerceIn(1, batchSize))
                            put("batch_size", batchSize)
                            put("word", r.word.word.trim())
                            put("err_type", errType)
                            put("user_input", r.userInput.ifBlank { "-" })
                            put("correct_ref", r.correctRef.ifBlank { "-" })
                            put("distractor_word", r.distractorWord.ifBlank { "-" })
                        }
                        db.insertWithOnConflict(
                            LexiconSqliteEngine.TABLE_ERROR_EVENTS,
                            null,
                            errCv,
                            SQLiteDatabase.CONFLICT_REPLACE
                        )
                    }

                    val isW = payload.track == StudyTelemetryConstants.TRACK_W
                    upsertWordTelemetryInternal(
                        db = db,
                        word = r.word.word.trim(),
                        lastRoute = if (isW) StudyTelemetryConstants.ROUTE_READ_PREP else null,
                        wAttemptDelta = if (isW) 1 else 0,
                        wPassDelta = if (isW && r.isCorrect) 1 else 0,
                        wFinalRequeueDelta = 0,
                        wBlankDelta = 0,
                        rAttemptDelta = if (!isW) 1 else 0,
                        rErrDelta = if (!isW && !r.isCorrect) 1 else 0,
                        rRtDeltaMs = if (!isW) r.netRtMs else 0L,
                        dateStr = dateStr,
                        nowTs = endTs
                    )
                }
            }.onFailure {
                Log.w(TAG, "recordChoiceSessionCompleted failed: ${it.message}")
            }
        }
        upsertDailyBacklogSnapshot(context, dateStr, pendingW, pendingR)
    }

    private fun upsertWordTelemetryInternal(
        db: SQLiteDatabase,
        word: String,
        lastRoute: String?,
        wAttemptDelta: Int,
        wPassDelta: Int,
        wFinalRequeueDelta: Int,
        wBlankDelta: Int,
        rAttemptDelta: Int,
        rErrDelta: Int,
        rRtDeltaMs: Long,
        dateStr: String,
        nowTs: Long
    ) {
        if (word.isBlank()) return
        var curRoute = StudyTelemetryConstants.ROUTE_DICT_ONLY
        var wTot = 0
        var wPass = 0
        var wFinalReq = 0
        var wBlank = 0
        var rTot = 0
        var rErr = 0
        var rRtSum = 0L
        var rRtCnt = 0

        val c = db.query(
            LexiconSqliteEngine.TABLE_WORD_TELEMETRY,
            null,
            "word = ? COLLATE NOCASE",
            arrayOf(word),
            null, null, null, "1"
        )
        if (c.moveToFirst()) {
            curRoute = c.getString(c.getColumnIndexOrThrow("last_route")) ?: curRoute
            wTot = c.getInt(c.getColumnIndexOrThrow("w_total_attempts"))
            wPass = c.getInt(c.getColumnIndexOrThrow("w_pass_count"))
            wFinalReq = c.getInt(c.getColumnIndexOrThrow("w_final_requeue_count"))
            wBlank = c.getInt(c.getColumnIndexOrThrow("w_blank_count"))
            rTot = c.getInt(c.getColumnIndexOrThrow("r_total_attempts"))
            rErr = c.getInt(c.getColumnIndexOrThrow("r_error_count"))
            rRtSum = c.getLong(c.getColumnIndexOrThrow("r_rt_sum_ms"))
            rRtCnt = c.getInt(c.getColumnIndexOrThrow("r_rt_count"))
        }
        c.close()

        val cv = ContentValues().apply {
            put("word", word)
            put("last_route", lastRoute ?: curRoute)
            put("w_total_attempts", wTot + wAttemptDelta)
            put("w_pass_count", wPass + wPassDelta)
            put("w_final_requeue_count", wFinalReq + wFinalRequeueDelta)
            put("w_blank_count", wBlank + wBlankDelta)
            put("r_total_attempts", rTot + rAttemptDelta)
            put("r_error_count", rErr + rErrDelta)
            put("r_rt_sum_ms", rRtSum + rRtDeltaMs)
            put("r_rt_count", rRtCnt + if (rRtDeltaMs > 0L) 1 else 0)
            put("last_active_date", dateStr)
            put("last_active_ts", nowTs)
        }
        db.insertWithOnConflict(
            LexiconSqliteEngine.TABLE_WORD_TELEMETRY,
            null,
            cv,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    suspend fun querySessionsInRange(
        context: Context,
        startDateStr: String,
        endDateStr: String
    ): List<StudySessionEntity> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = getDb(context) ?: return@withLock emptyList()
            val out = mutableListOf<StudySessionEntity>()
            runCatching {
                val c = db.query(
                    LexiconSqliteEngine.TABLE_STUDY_SESSIONS,
                    null,
                    "is_completed = 1 AND date_str >= ? AND date_str <= ?",
                    arrayOf(startDateStr, endDateStr),
                    null, null, "start_ts ASC"
                )
                while (c.moveToNext()) {
                    out.add(
                        StudySessionEntity(
                            sessionId = c.getString(c.getColumnIndexOrThrow("session_id")),
                            wordbookId = c.getString(c.getColumnIndexOrThrow("wordbook_id")).orEmpty(),
                            wordbookTitle = c.getString(c.getColumnIndexOrThrow("wordbook_title")).orEmpty(),
                            startTs = c.getLong(c.getColumnIndexOrThrow("start_ts")),
                            endTs = c.getLong(c.getColumnIndexOrThrow("end_ts")),
                            dateStr = c.getString(c.getColumnIndexOrThrow("date_str")),
                            track = c.getString(c.getColumnIndexOrThrow("track")),
                            route = c.getString(c.getColumnIndexOrThrow("route")),
                            stage = c.getString(c.getColumnIndexOrThrow("stage")),
                            modality = c.getString(c.getColumnIndexOrThrow("modality")),
                            unitRange = c.getString(c.getColumnIndexOrThrow("unit_range")).orEmpty().ifBlank { "-" },
                            batchSize = c.getInt(c.getColumnIndexOrThrow("batch_size")),
                            passCnt = c.getInt(c.getColumnIndexOrThrow("pass_cnt")),
                            requeueCnt = c.getInt(c.getColumnIndexOrThrow("requeue_cnt")),
                            newlyMasteredCnt = c.getInt(c.getColumnIndexOrThrow("newly_mastered_cnt")),
                            avgWordLen = c.getDouble(c.getColumnIndexOrThrow("avg_word_len")),
                            gapSinceLastMin = c.getInt(c.getColumnIndexOrThrow("gap_since_last_min")),
                            pendingBefore = c.getInt(c.getColumnIndexOrThrow("pending_before")),
                            ttsSpeed = c.getDouble(c.getColumnIndexOrThrow("tts_speed")),
                            replayCnt = c.getInt(c.getColumnIndexOrThrow("replay_cnt")),
                            pauseCnt = c.getInt(c.getColumnIndexOrThrow("pause_cnt")),
                            rtMedianMs = c.getInt(c.getColumnIndexOrThrow("rt_median_ms")),
                            rtP90Ms = c.getInt(c.getColumnIndexOrThrow("rt_p90_ms")),
                            fastCnt = c.getInt(c.getColumnIndexOrThrow("fast_cnt")),
                            optionChgCnt = c.getInt(c.getColumnIndexOrThrow("option_chg_cnt")),
                            r2wCnt = c.getInt(c.getColumnIndexOrThrow("r2w_cnt")),
                            maxWrongStreak = c.getInt(c.getColumnIndexOrThrow("max_wrong_streak")),
                            spellCnt = c.getInt(c.getColumnIndexOrThrow("spell_cnt")),
                            posCnt = c.getInt(c.getColumnIndexOrThrow("pos_cnt")),
                            meanCnt = c.getInt(c.getColumnIndexOrThrow("mean_cnt")),
                            blankCnt = c.getInt(c.getColumnIndexOrThrow("blank_cnt")),
                            tailErrRate = c.getDouble(c.getColumnIndexOrThrow("tail_err_rate")),
                            orderedWordsJson = c.getString(c.getColumnIndexOrThrow("ordered_words_json")).orEmpty(),
                            isGraded = c.getInt(c.getColumnIndexOrThrow("is_graded")) == 1,
                            isCompleted = c.getInt(c.getColumnIndexOrThrow("is_completed")) == 1
                        )
                    )
                }
                c.close()
            }.onFailure {
                Log.w(TAG, "querySessionsInRange failed: ${it.message}")
            }
            out
        }
    }

    suspend fun queryRecentErrorEvents(
        context: Context,
        startDateStr: String,
        endDateStr: String,
        limit: Int = 200
    ): List<ErrorEventEntity> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = getDb(context) ?: return@withLock emptyList()
            val out = mutableListOf<ErrorEventEntity>()
            runCatching {
                val c = db.query(
                    LexiconSqliteEngine.TABLE_ERROR_EVENTS,
                    null,
                    "date_str >= ? AND date_str <= ?",
                    arrayOf(startDateStr, endDateStr),
                    null, null, "event_ts DESC", limit.toString()
                )
                while (c.moveToNext()) {
                    out.add(
                        ErrorEventEntity(
                            id = c.getString(c.getColumnIndexOrThrow("id")),
                            sessionId = c.getString(c.getColumnIndexOrThrow("session_id")),
                            eventTs = c.getLong(c.getColumnIndexOrThrow("event_ts")),
                            dateStr = c.getString(c.getColumnIndexOrThrow("date_str")),
                            track = c.getString(c.getColumnIndexOrThrow("track")),
                            stage = c.getString(c.getColumnIndexOrThrow("stage")),
                            itemIndex = c.getInt(c.getColumnIndexOrThrow("item_index")),
                            batchSize = c.getInt(c.getColumnIndexOrThrow("batch_size")),
                            word = c.getString(c.getColumnIndexOrThrow("word")),
                            errType = c.getString(c.getColumnIndexOrThrow("err_type")),
                            userInput = c.getString(c.getColumnIndexOrThrow("user_input")).orEmpty().ifBlank { "-" },
                            correctRef = c.getString(c.getColumnIndexOrThrow("correct_ref")).orEmpty().ifBlank { "-" },
                            distractorWord = c.getString(c.getColumnIndexOrThrow("distractor_word")).orEmpty().ifBlank { "-" }
                        )
                    )
                }
                c.close()
            }.onFailure {
                Log.w(TAG, "queryRecentErrorEvents failed: ${it.message}")
            }
            out
        }
    }

    suspend fun queryAllWordTelemetry(context: Context): Map<String, WordTelemetryEntity> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = getDb(context) ?: return@withLock emptyMap()
            val out = HashMap<String, WordTelemetryEntity>()
            runCatching {
                val c = db.query(LexiconSqliteEngine.TABLE_WORD_TELEMETRY, null, null, null, null, null, null)
                while (c.moveToNext()) {
                    val word = c.getString(c.getColumnIndexOrThrow("word")).orEmpty()
                    if (word.isNotBlank()) {
                        out[word.trim().lowercase(Locale.US)] = WordTelemetryEntity(
                            word = word,
                            lastRoute = c.getString(c.getColumnIndexOrThrow("last_route")).orEmpty().ifBlank { StudyTelemetryConstants.ROUTE_DICT_ONLY },
                            wTotalAttempts = c.getInt(c.getColumnIndexOrThrow("w_total_attempts")),
                            wPassCount = c.getInt(c.getColumnIndexOrThrow("w_pass_count")),
                            wFinalRequeueCount = c.getInt(c.getColumnIndexOrThrow("w_final_requeue_count")),
                            wBlankCount = c.getInt(c.getColumnIndexOrThrow("w_blank_count")),
                            rTotalAttempts = c.getInt(c.getColumnIndexOrThrow("r_total_attempts")),
                            rErrorCount = c.getInt(c.getColumnIndexOrThrow("r_error_count")),
                            rRtSumMs = c.getLong(c.getColumnIndexOrThrow("r_rt_sum_ms")),
                            rRtCount = c.getInt(c.getColumnIndexOrThrow("r_rt_count")),
                            lastActiveDate = c.getString(c.getColumnIndexOrThrow("last_active_date")).orEmpty(),
                            lastActiveTs = c.getLong(c.getColumnIndexOrThrow("last_active_ts"))
                        )
                    }
                }
                c.close()
            }
            out
        }
    }

    suspend fun queryBacklogSnapshots(
        context: Context,
        startDateStr: String,
        endDateStr: String
    ): Map<String, DailyBacklogSnapshot> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = getDb(context) ?: return@withLock emptyMap()
            val out = HashMap<String, DailyBacklogSnapshot>()
            runCatching {
                val c = db.query(
                    LexiconSqliteEngine.TABLE_DAILY_BACKLOG_SNAPSHOTS,
                    null,
                    "date_str >= ? AND date_str <= ?",
                    arrayOf(startDateStr, endDateStr),
                    null, null, null
                )
                while (c.moveToNext()) {
                    val dStr = c.getString(c.getColumnIndexOrThrow("date_str"))
                    out[dStr] = DailyBacklogSnapshot(
                        dateStr = dStr,
                        pendingWCount = c.getInt(c.getColumnIndexOrThrow("pending_w_count")),
                        pendingRCount = c.getInt(c.getColumnIndexOrThrow("pending_r_count")),
                        updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"))
                    )
                }
                c.close()
            }
            out
        }
    }

    /**
     * 批量查询指定闭区间内每天的真实学习状态（合并 study_sessions 与 daily_study_logs，供日历渲染蓝/红状态与分钟副标）
     */
    suspend fun queryCalendarMonthStatus(
        context: Context,
        startDateStr: String,
        endDateStr: String
    ): Map<String, CalendarDayStudyStatus> = withContext(Dispatchers.IO) {
        val sessions = querySessionsInRange(context, startDateStr, endDateStr)
        val dailyLogs = DailyStudyLogRepository.getLogsForDateRange(context, startDateStr, endDateStr)

        val sessionsByDate = sessions.groupBy { it.dateStr }
        val allDates = linkedSetOf<String>()
        allDates.addAll(sessionsByDate.keys)
        allDates.addAll(dailyLogs.keys)

        val result = HashMap<String, CalendarDayStudyStatus>(allDates.size)
        for (d in allDates) {
            val daySess = sessionsByDate[d].orEmpty()
            val sessMin = daySess.sumOf { s ->
                if (s.startTs > 0L && s.endTs > s.startTs) {
                    (((s.endTs - s.startTs) + 30_000L) / 60_000L).toInt().coerceAtLeast(1)
                } else {
                    1
                }
            }
            val log = dailyLogs[d]
            val logMin = log?.durationMinutes ?: 0
            val logCount = log?.totalCount ?: 0
            val totalMin = maxOf(logMin, sessMin)
            val hasStudy = daySess.isNotEmpty() || logCount > 0 || (log?.studySeconds ?: 0) > 0
            result[d] = CalendarDayStudyStatus(
                dateStr = d,
                hasStudy = hasStudy,
                durationMinutes = totalMin,
                sessionCount = daySess.size
            )
        }
        result
    }

    /**
     * 按离散多选日期集合查询已完成会话（支持非连续挑天）
     */
    suspend fun querySessionsForDates(
        context: Context,
        selectedDates: Set<String>
    ): List<StudySessionEntity> {
        if (selectedDates.isEmpty()) return emptyList()
        val sorted = selectedDates.sorted()
        return querySessionsInRange(context, sorted.first(), sorted.last())
            .filter { it.dateStr in selectedDates }
    }

    /**
     * 按离散多选日期集合查询最近错题事件（时间倒序，上限 200 条）
     */
    suspend fun queryRecentErrorEventsForDates(
        context: Context,
        selectedDates: Set<String>,
        limit: Int = 200
    ): List<ErrorEventEntity> {
        if (selectedDates.isEmpty()) return emptyList()
        val sorted = selectedDates.sorted()
        return queryRecentErrorEvents(context, sorted.first(), sorted.last(), limit = limit * 4)
            .filter { it.dateStr in selectedDates }
            .take(limit)
    }

    /**
     * 按离散日期集合 + 当前词书过滤错题事件（优先按关联 session.wordbook_id 精确匹配；
     * 若历史 session 未记 wordbook_id，则兜底要求 word 属于当前词书词集合）
     */
    suspend fun queryRecentErrorEventsForWordbook(
        context: Context,
        selectedDates: Set<String>,
        wordbookId: String,
        currentBookWordKeys: Set<String>,
        limit: Int = 200
    ): List<ErrorEventEntity> = withContext(Dispatchers.IO) {
        if (selectedDates.isEmpty()) return@withContext emptyList()
        val sorted = selectedDates.sorted()
        val startDateStr = sorted.first()
        val endDateStr = sorted.last()
        mutex.withLock {
            val db = getDb(context) ?: return@withLock emptyList()
            val out = mutableListOf<ErrorEventEntity>()
            runCatching {
                val sql = """
                    SELECT e.id, e.session_id, e.event_ts, e.date_str, e.track, e.stage,
                           e.item_index, e.batch_size, e.word, e.err_type, e.user_input,
                           e.correct_ref, e.distractor_word, COALESCE(s.wordbook_id, '') AS sess_wb_id
                    FROM ${LexiconSqliteEngine.TABLE_ERROR_EVENTS} e
                    LEFT JOIN ${LexiconSqliteEngine.TABLE_STUDY_SESSIONS} s ON e.session_id = s.session_id
                    WHERE e.date_str >= ? AND e.date_str <= ?
                    ORDER BY e.event_ts DESC
                    LIMIT ?
                """.trimIndent()
                val c = db.rawQuery(sql, arrayOf(startDateStr, endDateStr, (limit * 6).toString()))
                while (c.moveToNext() && out.size < limit) {
                    val dStr = c.getString(3).orEmpty()
                    if (dStr !in selectedDates) continue
                    val wordText = c.getString(8).orEmpty()
                    val wordKey = wordText.trim().lowercase(Locale.US)
                    val sessWbId = c.getString(13).orEmpty()
                    val belongsToBook = when {
                        wordbookId.isBlank() -> true
                        sessWbId.isNotBlank() -> sessWbId == wordbookId
                        else -> wordKey in currentBookWordKeys
                    }
                    if (!belongsToBook) continue
                    out.add(
                        ErrorEventEntity(
                            id = c.getString(0),
                            sessionId = c.getString(1),
                            eventTs = c.getLong(2),
                            dateStr = dStr,
                            track = c.getString(4),
                            stage = c.getString(5),
                            itemIndex = c.getInt(6),
                            batchSize = c.getInt(7),
                            word = wordText,
                            errType = c.getString(9),
                            userInput = c.getString(10).orEmpty().ifBlank { "-" },
                            correctRef = c.getString(11).orEmpty().ifBlank { "-" },
                            distractorWord = c.getString(12).orEmpty().ifBlank { "-" }
                        )
                    )
                }
                c.close()
            }.onFailure {
                Log.w(TAG, "queryRecentErrorEventsForWordbook failed: ${it.message}")
            }
            out
        }
    }

    private fun parseOrderedWords(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<String>>() {}.type
            gson.fromJson<List<String>>(json, type) ?: emptyList()
        }.getOrDefault(emptyList())
    }
}
