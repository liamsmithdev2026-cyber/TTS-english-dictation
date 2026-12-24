package com.k2fsa.sherpa.onnx.dictation.repository

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.k2fsa.sherpa.onnx.dictation.model.DailyTaskProgress
import com.k2fsa.sherpa.onnx.dictation.model.DictationSessionRecord
import com.k2fsa.sherpa.onnx.dictation.model.ErrorBatchRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

data class FinalCheckActiveBatch(
    val wordbookId: String,
    val orderedWordIds: List<String>,
    val orderedWords: List<String>,
    val heardCount: Int,
    val isCustomGrouped: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

object DictationHistoryRepository {
    private val gson = Gson()
    private val mutex = Mutex()

    private const val SESSIONS_FILE_NAME = "dictation_sessions.json"
    private const val ERROR_BATCHES_FILE_NAME = "error_batches.json"
    private const val PROGRESS_FILE_NAME = "daily_task_progress.json"
    private const val FINAL_CHECK_BATCH_PREFS = "final_check_active_batch_prefs"

    private val _sessionsFlow = MutableStateFlow<List<DictationSessionRecord>>(emptyList())
    val sessionsFlow: StateFlow<List<DictationSessionRecord>> = _sessionsFlow.asStateFlow()

    private val _errorBatchesFlow = MutableStateFlow<List<ErrorBatchRecord>>(emptyList())
    val errorBatchesFlow: StateFlow<List<ErrorBatchRecord>> = _errorBatchesFlow.asStateFlow()

    private val _dailyProgressFlow = MutableStateFlow(DailyTaskProgress())
    val dailyProgressFlow: StateFlow<DailyTaskProgress> = _dailyProgressFlow.asStateFlow()

    private val _finalCheckBatchVersionFlow = MutableStateFlow(0L)
    val finalCheckBatchVersionFlow: StateFlow<Long> = _finalCheckBatchVersionFlow.asStateFlow()

    @Volatile
    private var pendingFinalCheckCustomGroupedMap: MutableMap<String, Boolean> = mutableMapOf()

    fun getTodayDateKey(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        return sdf.format(Date())
    }

    fun getStartOfToday(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    suspend fun initialize(context: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val sessionsFile = File(context.filesDir, SESSIONS_FILE_NAME)
            if (sessionsFile.exists()) {
                try {
                    val type = object : TypeToken<List<DictationSessionRecord>>() {}.type
                    _sessionsFlow.value = gson.fromJson(sessionsFile.readText(), type) ?: emptyList()
                } catch (e: Exception) {
                    _sessionsFlow.value = emptyList()
                }
            }

            val batchesFile = File(context.filesDir, ERROR_BATCHES_FILE_NAME)
            if (batchesFile.exists()) {
                try {
                    val type = object : TypeToken<List<ErrorBatchRecord>>() {}.type
                    _errorBatchesFlow.value = gson.fromJson(batchesFile.readText(), type) ?: emptyList()
                } catch (e: Exception) {
                    _errorBatchesFlow.value = emptyList()
                }
            }

            val progressFile = File(context.filesDir, PROGRESS_FILE_NAME)
            val todayKey = getTodayDateKey()
            if (progressFile.exists()) {
                try {
                    val loaded: DailyTaskProgress? = gson.fromJson(progressFile.readText(), DailyTaskProgress::class.java)
                    if (loaded != null && loaded.dateKey == todayKey) {
                        val stage1 = if (loaded.todayTaskStage != null) loaded.todayTaskStage else if (loaded.isTodayTaskCompleted) com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.UPLOADED_AND_COMPLETED else com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.IDLE
                        val stage2 = if (loaded.reviewTaskStage != null) loaded.reviewTaskStage else if (loaded.isTodayReviewCompleted) com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.UPLOADED_AND_COMPLETED else com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.IDLE
                        _dailyProgressFlow.value = loaded.copy(
                            todayTaskStage = stage1,
                            reviewTaskStage = stage2,
                            todayTaskCompletedWordKeys = loaded.todayTaskCompletedWordKeys ?: emptySet(),
                            todayBaselineTotal = loaded.todayBaselineTotal
                        )
                    } else {
                        // 跨日，重置今日打卡状态
                        val fresh = DailyTaskProgress(
                            dateKey = todayKey,
                            todayTaskStage = com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.IDLE,
                            reviewTaskStage = com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.IDLE,
                            isTodayTaskCompleted = false,
                            isTodayReviewCompleted = false,
                            todayTaskCompletedWordKeys = emptySet(),
                            todayBaselineTotal = 0
                        )
                        progressFile.writeText(gson.toJson(fresh))
                        _dailyProgressFlow.value = fresh
                    }
                } catch (e: Exception) {
                    _dailyProgressFlow.value = DailyTaskProgress(dateKey = todayKey)
                }
            } else {
                _dailyProgressFlow.value = DailyTaskProgress(dateKey = todayKey)
            }
        }
    }

    /**
     * 自动保存一次听写会话快照
     */
    suspend fun recordSession(
        context: Context,
        title: String,
        words: List<String>,
        sessionMode: String = "SEQUENTIAL"
    ): DictationSessionRecord = withContext(Dispatchers.IO) {
        mutex.withLock {
            val record = DictationSessionRecord(
                id = UUID.randomUUID().toString(),
                timestamp = System.currentTimeMillis(),
                title = title,
                wordCount = words.size,
                words = words,
                sessionMode = sessionMode
            )
            val updated = _sessionsFlow.value.toMutableList()
            updated.add(0, record)
            _sessionsFlow.value = updated

            val file = File(context.filesDir, SESSIONS_FILE_NAME)
            file.writeText(gson.toJson(updated))
            record
        }
    }

    fun getLatestSession(): DictationSessionRecord? {
        return _sessionsFlow.value.firstOrNull()
    }

    fun getSessionById(sessionId: String): DictationSessionRecord? {
        return _sessionsFlow.value.firstOrNull { it.id == sessionId }
    }

    /**
     * 读取今天（00:00:00 之后产生）的所有错题批次
     */
    fun getTodayErrorBatches(): List<ErrorBatchRecord> {
        val startOfToday = getStartOfToday()
        return _errorBatchesFlow.value.filter { it.timestamp >= startOfToday }
    }

    /**
     * 新增一条错题归档批次，并自动计算今日批次编号
     */
    suspend fun recordErrorBatch(
        context: Context,
        sessionId: String?,
        errorWords: List<String>
    ): ErrorBatchRecord = withContext(Dispatchers.IO) {
        mutex.withLock {
            val todayBatches = getTodayErrorBatches()
            val nextBatchIndex = todayBatches.size + 1

            val record = ErrorBatchRecord(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                timestamp = System.currentTimeMillis(),
                batchIndexToday = nextBatchIndex,
                errorWords = errorWords,
                isReviewedToday = false
            )
            val updated = _errorBatchesFlow.value.toMutableList()
            updated.add(0, record)
            _errorBatchesFlow.value = updated

            val file = File(context.filesDir, ERROR_BATCHES_FILE_NAME)
            file.writeText(gson.toJson(updated))

            // 一旦产生新的错词，复习闭环自动退回待复习状态，绝不保持虚假绿勾
            val currentProg = _dailyProgressFlow.value
            if (errorWords.isNotEmpty() && (currentProg.isTodayReviewCompleted || currentProg.reviewTaskStage == com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.UPLOADED_AND_COMPLETED)) {
                val updatedProg = currentProg.copy(
                    reviewTaskStage = com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.IDLE,
                    isTodayReviewCompleted = false,
                    pendingReviewSessionId = null
                )
                _dailyProgressFlow.value = updatedProg
                val progFile = File(context.filesDir, PROGRESS_FILE_NAME)
                progFile.writeText(gson.toJson(updatedProg))
            }

            record
        }
    }

    /**
     * 标记指定的错题批次为已复习
     */
    suspend fun markBatchesReviewed(context: Context, batchIds: Set<String>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val updated = _errorBatchesFlow.value.map { b ->
                if (batchIds.contains(b.id)) b.copy(isReviewedToday = true) else b
            }
            _errorBatchesFlow.value = updated
            val file = File(context.filesDir, ERROR_BATCHES_FILE_NAME)
            file.writeText(gson.toJson(updated))
        }
    }

    /**
     * 阶段一：【今日完成】听写播报完毕，进入待上传批改状态 (严禁标100%或打绿勾)
     */
    suspend fun setTodayTaskDictatedPendingUpload(context: Context, sessionId: String? = null) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val todayKey = getTodayDateKey()
            val current = _dailyProgressFlow.value
            val updated = current.copy(
                dateKey = todayKey,
                todayTaskStage = com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.DICTATED_PENDING_UPLOAD,
                isTodayTaskCompleted = false,
                pendingGradingSessionId = sessionId
            )
            _dailyProgressFlow.value = updated
            val file = File(context.filesDir, PROGRESS_FILE_NAME)
            file.writeText(gson.toJson(updated))
        }
    }

    /**
     * 阶段二：【今日完成】上传批改 TXT 完成，正式判定 100% 闭环并打绿勾
     */
    suspend fun setTodayTaskUploadedAndCompleted(context: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val todayKey = getTodayDateKey()
            val current = _dailyProgressFlow.value
            val updated = current.copy(
                dateKey = todayKey,
                todayTaskStage = com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.UPLOADED_AND_COMPLETED,
                isTodayTaskCompleted = true,
                pendingGradingSessionId = null
            )
            _dailyProgressFlow.value = updated
            val file = File(context.filesDir, PROGRESS_FILE_NAME)
            file.writeText(gson.toJson(updated))
        }
    }

    /**
     * 重置【今日完成】为初始/待做状态 (IDLE)，绝不提前打绿勾
     */
    suspend fun setTodayTaskIdled(context: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val todayKey = getTodayDateKey()
            val current = _dailyProgressFlow.value
            val updated = current.copy(
                dateKey = todayKey,
                todayTaskStage = com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.IDLE,
                isTodayTaskCompleted = false,
                pendingGradingSessionId = null
            )
            _dailyProgressFlow.value = updated
            val file = File(context.filesDir, PROGRESS_FILE_NAME)
            file.writeText(gson.toJson(updated))
        }
    }

    /**
     * 同步或初始化今日完成的基准总词数 (baselineTotal)
     * - 每天首次生成“今日完成”队列时，若 baselineTotal == 0 且未清空队列，记录初始总词数；
     * - 若后续动态到期词增加导致 currentRemainingCount + doneCount > todayBaselineTotal，分母向上扩展；
     * - 绝不允许因为做完过关动态剔除导致分母缩小！
     */
    suspend fun syncTodayBaselineIfNeeded(context: Context, currentRemainingCount: Int) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val todayKey = getTodayDateKey()
            val current = _dailyProgressFlow.value
            if (current.isQueueCleared) return@withLock

            val doneCount = if (current.dateKey == todayKey) {
                current.todayTaskCompletedWordKeys?.size ?: 0
            } else 0

            val currentTotal = currentRemainingCount + doneCount
            val existingBaseline = if (current.dateKey == todayKey) current.todayBaselineTotal else 0

            val newBaseline = when {
                // 今天在【今日完成】尚未批改完成过任何词（doneCount == 0 且处于 IDLE）时，基准分母严格跟随当前有效历史待复习总数
                doneCount == 0 && current.todayTaskStage == com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.IDLE -> currentRemainingCount
                existingBaseline == 0 && currentTotal > 0 -> currentTotal
                currentTotal > existingBaseline -> currentTotal
                else -> existingBaseline
            }

            if (newBaseline != existingBaseline || current.dateKey != todayKey) {
                val updated = current.copy(
                    dateKey = todayKey,
                    todayBaselineTotal = newBaseline
                )
                _dailyProgressFlow.value = updated
                val file = File(context.filesDir, PROGRESS_FILE_NAME)
                file.writeText(gson.toJson(updated))
            }
        }
    }

    /**
     * 阶段一：【复习】听写播报完毕，进入待上传批改状态 (严禁标100%或打绿勾)
     */
    suspend fun setReviewTaskDictatedPendingUpload(context: Context, sessionId: String? = null) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val todayKey = getTodayDateKey()
            val current = _dailyProgressFlow.value
            val updated = current.copy(
                dateKey = todayKey,
                reviewTaskStage = com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.DICTATED_PENDING_UPLOAD,
                isTodayReviewCompleted = false,
                pendingReviewSessionId = sessionId
            )
            _dailyProgressFlow.value = updated
            val file = File(context.filesDir, PROGRESS_FILE_NAME)
            file.writeText(gson.toJson(updated))
        }
    }

    /**
     * 阶段二：【复习】上传批改 TXT 完成，正式判定 100% 闭环并打绿勾
     */
    suspend fun setReviewTaskUploadedAndCompleted(context: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val todayKey = getTodayDateKey()
            val current = _dailyProgressFlow.value
            val updated = current.copy(
                dateKey = todayKey,
                reviewTaskStage = com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.UPLOADED_AND_COMPLETED,
                isTodayReviewCompleted = true,
                pendingReviewSessionId = null
            )
            _dailyProgressFlow.value = updated
            val file = File(context.filesDir, PROGRESS_FILE_NAME)
            file.writeText(gson.toJson(updated))
        }
    }

    /**
     * 更新【今日完成】打勾状态 (兼容旧接口)
     */
    suspend fun setTodayTaskCompleted(context: Context, completed: Boolean) = withContext(Dispatchers.IO) {
        if (completed) {
            setTodayTaskUploadedAndCompleted(context)
        } else {
            mutex.withLock {
                val todayKey = getTodayDateKey()
                val current = _dailyProgressFlow.value
                val updated = current.copy(
                    dateKey = todayKey,
                    todayTaskStage = com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.IDLE,
                    isTodayTaskCompleted = false
                )
                _dailyProgressFlow.value = updated
                val file = File(context.filesDir, PROGRESS_FILE_NAME)
                file.writeText(gson.toJson(updated))
            }
        }
    }

    /**
     * 记录在【今日完成】模式下已完成听写的单词集合
     */
    suspend fun recordTodayTaskWordsDone(context: Context, wordKeys: Collection<String>) = withContext(Dispatchers.IO) {
        if (wordKeys.isEmpty()) return@withContext
        mutex.withLock {
            val todayKey = getTodayDateKey()
            val current = _dailyProgressFlow.value
            val existing = if (current.dateKey == todayKey) {
                current.todayTaskCompletedWordKeys ?: emptySet()
            } else {
                emptySet()
            }
            val updated = current.copy(
                dateKey = todayKey,
                todayTaskCompletedWordKeys = existing + wordKeys
            )
            _dailyProgressFlow.value = updated
            val file = File(context.filesDir, PROGRESS_FILE_NAME)
            file.writeText(gson.toJson(updated))
        }
    }

    suspend fun recordTodayTaskWordDone(context: Context, wordKey: String) {
        if (wordKey.isNotBlank()) {
            recordTodayTaskWordsDone(context, listOf(wordKey))
        }
    }

    /**
     * 更新【复习】打勾状态 (兼容旧接口)
     */
    suspend fun setTodayReviewCompleted(context: Context, completed: Boolean) = withContext(Dispatchers.IO) {
        if (completed) {
            setReviewTaskUploadedAndCompleted(context)
        } else {
            mutex.withLock {
                val todayKey = getTodayDateKey()
                val current = _dailyProgressFlow.value
                val updated = current.copy(
                    dateKey = todayKey,
                    reviewTaskStage = com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.IDLE,
                    isTodayReviewCompleted = false
                )
                _dailyProgressFlow.value = updated
                val file = File(context.filesDir, PROGRESS_FILE_NAME)
                file.writeText(gson.toJson(updated))
            }
        }
    }

    /**
     * 一键清空今日完成待听写队列
     */
    suspend fun clearTodayQueue(context: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val todayKey = getTodayDateKey()
            val current = _dailyProgressFlow.value
            val updated = current.copy(
                dateKey = todayKey,
                isQueueCleared = true,
                todayTaskStage = com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage.IDLE,
                isTodayTaskCompleted = false,
                todayTaskCompletedWordKeys = emptySet(),
                todayBaselineTotal = 0,
                pendingGradingSessionId = null
            )
            _dailyProgressFlow.value = updated
            val file = File(context.filesDir, PROGRESS_FILE_NAME)
            file.writeText(gson.toJson(updated))
        }
    }

    /**
     * 恢复/重新开启今日完成待听写队列
     */
    suspend fun restoreTodayQueue(context: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val todayKey = getTodayDateKey()
            val current = _dailyProgressFlow.value
            val updated = current.copy(
                dateKey = todayKey,
                isQueueCleared = false
            )
            _dailyProgressFlow.value = updated
            val file = File(context.filesDir, PROGRESS_FILE_NAME)
            file.writeText(gson.toJson(updated))
        }
    }

    private fun finalCheckBatchKey(wordbookId: String): String = "batch_${wordbookId.trim()}"

    fun markPendingFinalCheckCustomGrouped(wordbookId: String, isCustomGrouped: Boolean) {
        if (wordbookId.isBlank()) return
        synchronized(this) {
            pendingFinalCheckCustomGroupedMap[wordbookId.trim()] = isCustomGrouped
        }
    }

    fun consumePendingFinalCheckCustomGrouped(wordbookId: String): Boolean {
        if (wordbookId.isBlank()) return false
        return synchronized(this) {
            pendingFinalCheckCustomGroupedMap.remove(wordbookId.trim()) == true
        }
    }

    /**
     * 熟词终检听写批次写入守卫（纯函数，便于单元测试）：
     * 1. 若之前已存在未批改的听写批次（hasExistingBatchBeforeSession == true）：
     *    只有当本次新听写真正播放到最后一个词（reachedLastWord == true）时，才允许覆盖旧批次；
     *    误点重新听写后中途退出（未放到最后一词）一律保留原批次，避免把之前听完的整组 TXT 冲成 1 词。
     * 2. 若之前尚无未批改批次（hasExistingBatchBeforeSession == false）：
     *    - 单字队列需等播完该词（isAllFinished || hasCompletedAnyWord）；
     *    - 多词队列至少播放推进到第 2 词（reachedCount >= 2）或到达最后一词才首次落盘，防止第 1 词误点秒退锁死为 1 词。
     */
    internal fun shouldCommitFinalCheckBatch(
        hasExistingBatchBeforeSession: Boolean,
        hasCommittedThisSession: Boolean,
        queueSize: Int,
        reachedCount: Int,
        isAllFinished: Boolean,
        hasCompletedAnyWord: Boolean
    ): Boolean {
        if (queueSize <= 0) return false
        val clampedReached = reachedCount.coerceIn(1, queueSize)
        val reachedLastWord = if (queueSize == 1) {
            isAllFinished || hasCompletedAnyWord
        } else {
            isAllFinished || clampedReached >= queueSize
        }
        if (hasExistingBatchBeforeSession && !hasCommittedThisSession) {
            return reachedLastWord
        }
        if (hasCommittedThisSession) {
            return true
        }
        return reachedLastWord || clampedReached >= 2
    }

    /**
     * 持久化【熟词终检】当前听写分组与乱序词单（未批改前导出 TXT 始终锁定这一组）
     */
    fun saveFinalCheckActiveBatch(context: Context, batch: FinalCheckActiveBatch) {
        if (batch.wordbookId.isBlank() || batch.orderedWordIds.isEmpty()) return
        val prefs = context.getSharedPreferences(FINAL_CHECK_BATCH_PREFS, Context.MODE_PRIVATE)
        val clamped = batch.copy(
            heardCount = batch.heardCount.coerceIn(1, batch.orderedWordIds.size)
        )
        prefs.edit().putString(finalCheckBatchKey(batch.wordbookId), gson.toJson(clamped)).apply()
        _finalCheckBatchVersionFlow.value += 1L
    }

    /**
     * 同步读取指定词书当前未批改的【熟词终检】听写分组
     */
    fun getFinalCheckActiveBatch(context: Context, wordbookId: String): FinalCheckActiveBatch? {
        if (wordbookId.isBlank()) return null
        val prefs = context.getSharedPreferences(FINAL_CHECK_BATCH_PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(finalCheckBatchKey(wordbookId), null) ?: return null
        return try {
            val parsed = gson.fromJson(raw, FinalCheckActiveBatch::class.java)
            if (parsed == null || parsed.orderedWordIds.isEmpty()) null else parsed
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 单调递增记录本次【熟词终检】实际听写到的最大词数（中途退出或回看上一词都不会缩减已听数量）
     */
    fun updateFinalCheckHeardCount(context: Context, wordbookId: String, reachedCount: Int) {
        if (wordbookId.isBlank() || reachedCount <= 0) return
        val existing = getFinalCheckActiveBatch(context, wordbookId) ?: return
        val clamped = reachedCount.coerceIn(1, existing.orderedWordIds.size)
        if (clamped > existing.heardCount) {
            saveFinalCheckActiveBatch(context, existing.copy(heardCount = clamped))
        }
    }

    /**
     * 批改确认并使该组终检词条状态发生变化后，清空锁定分组，恢复默认导出全部
     */
    fun clearFinalCheckActiveBatch(context: Context, wordbookId: String) {
        if (wordbookId.isBlank()) return
        val prefs = context.getSharedPreferences(FINAL_CHECK_BATCH_PREFS, Context.MODE_PRIVATE)
        prefs.edit().remove(finalCheckBatchKey(wordbookId)).apply()
        _finalCheckBatchVersionFlow.value += 1L
    }
}
