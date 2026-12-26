package com.k2fsa.sherpa.onnx.dictation.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine
import com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine
import com.k2fsa.sherpa.onnx.dictation.model.ChapterInfo
import com.k2fsa.sherpa.onnx.dictation.model.DashboardStats
import com.k2fsa.sherpa.onnx.dictation.model.DisplaySettingsRepository
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.WordListFilterStateStore
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.parser.TxtWordbookParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID

class WordbookRepository(private val context: Context) {

    private val gson = Gson()
    private val mutex = Mutex()

    private data class CachedWordbookWords(
        val lastModified: Long,
        val fileSize: Long,
        val targetStreak: Int,
        val words: List<WordItem>
    )

    data class DualTrackFastLoadResult(
        val bookWords: List<WordItem>,
        val globalReadingWords: List<WordItem>,
        val demotedWords: List<WordItem>
    )

    private val wordsMemoryCache = java.util.concurrent.ConcurrentHashMap<String, CachedWordbookWords>()

    fun invalidateWordsCache(wordbookId: String? = null) {
        if (wordbookId.isNullOrBlank()) {
            wordsMemoryCache.clear()
        } else {
            wordsMemoryCache.remove(wordbookId)
        }
    }

    private val wordbooksFile = File(context.filesDir, "wordbooks_meta.json")
    private val globalDemotedFile = File(context.filesDir, "global_demoted_reading_words.json")
    private val coversDir = File(context.filesDir, "covers").apply { mkdirs() }

    private val _wordbooksFlow = MutableStateFlow<List<Wordbook>>(emptyList())
    val wordbooksFlow: StateFlow<List<Wordbook>> = _wordbooksFlow.asStateFlow()

    private val _currentWordbookFlow = MutableStateFlow<Wordbook?>(null)
    val currentWordbookFlow: StateFlow<Wordbook?> = _currentWordbookFlow.asStateFlow()

    private val _globalDemotedWordsFlow = MutableStateFlow<List<WordItem>>(emptyList())
    val globalDemotedWordsFlow: StateFlow<List<WordItem>> = _globalDemotedWordsFlow.asStateFlow()

    private val demotedPeaksPrefs = context.getSharedPreferences("demoted_bucket_peaks_prefs", Context.MODE_PRIVATE)
    private val _demotedBucketPeaksFlow = MutableStateFlow<Map<Int, Int>>(readDemotedBucketPeaks())
    val demotedBucketPeaksFlow: StateFlow<Map<Int, Int>> = _demotedBucketPeaksFlow.asStateFlow()

    private fun readDemotedBucketPeaks(): Map<Int, Int> {
        val out = HashMap<Int, Int>()
        for ((k, v) in demotedPeaksPrefs.all) {
            if (!k.startsWith("peak_")) continue
            val bIdx = k.removePrefix("peak_").toIntOrNull() ?: continue
            val peakVal = (v as? Int) ?: continue
            if (peakVal > 0) out[bIdx] = peakVal
        }
        return out
    }

    /**
     * 同步各打回桶峰值基线：
     * - 活跃桶保留 maxOf(历史峰值, 当前词数)，确保逐词清空后分母不缩水，进度条能按 红->橙->蓝->绿 正常推进；
     * - 已彻底清空归 0 的桶自动删除峰值记录，下次新建桶重新计基线。
     */
    private fun syncDemotedBucketPeaksLocked(activeList: List<WordItem>) {
        val counts = activeList
            .mapNotNull { parseDemotedUnitIndex(it.chapterId) }
            .groupingBy { it }
            .eachCount()
        val oldPeaks = readDemotedBucketPeaks()
        val nextPeaks = HashMap<Int, Int>(counts.size)
        val editor = demotedPeaksPrefs.edit()
        var dirty = false

        for (oldKey in oldPeaks.keys) {
            if ((counts[oldKey] ?: 0) == 0) {
                editor.remove("peak_$oldKey")
                dirty = true
            }
        }
        for ((bIdx, cnt) in counts) {
            val prev = oldPeaks[bIdx] ?: 0
            val updatedPeak = maxOf(prev, cnt)
            nextPeaks[bIdx] = updatedPeak
            if (updatedPeak != prev) {
                editor.putInt("peak_$bIdx", updatedPeak)
                dirty = true
            }
        }
        if (dirty) editor.apply()
        _demotedBucketPeaksFlow.value = nextPeaks
    }

    private val _transferStatsVersionFlow = MutableStateFlow(0L)
    val transferStatsVersionFlow: StateFlow<Long> = _transferStatsVersionFlow.asStateFlow()

    private val _autoCompletedBookMessageFlow = MutableStateFlow<String?>(null)
    val autoCompletedBookMessageFlow: StateFlow<String?> = _autoCompletedBookMessageFlow.asStateFlow()

    fun consumeAutoCompletedBookMessage() {
        _autoCompletedBookMessageFlow.value = null
    }

    private val _statsFlow = MutableStateFlow(DashboardStats())
    val statsFlow: StateFlow<DashboardStats> = _statsFlow.asStateFlow()

    init {
        preloadWordbookMetaFast()
    }

    /**
     * 构造期极速预加载词书轻量目录 (wordbooks_meta.json，通常 < 5KB)：
     * 不解析任何庞大的 words_*.json，保证首帧界面即刻呈现所有词书与当前激活词书！
     */
    private fun preloadWordbookMetaFast() {
        if (!wordbooksFile.exists()) return
        runCatching {
            val json = wordbooksFile.readText()
            val type = object : TypeToken<List<Wordbook>>() {}.type
            val rawList = gson.fromJson<List<Wordbook>>(json, type) ?: emptyList()
            if (rawList.isNotEmpty()) {
                val quickList = rawList.map { wb ->
                    val safeId = if (wb.id.isNullOrBlank()) UUID.randomUUID().toString() else wb.id
                    val safeChapters = (wb.chapters ?: emptyList()).mapIndexed { idx, ch ->
                        ChapterInfo(
                            id = if (ch.id.isNullOrBlank()) "ch_${safeId}_$idx" else ch.id,
                            name = if (ch.name.isNullOrBlank()) "Chapter ${idx + 1}" else ch.name,
                            wordCount = ch.wordCount.coerceAtLeast(0),
                            learnedCount = ch.learnedCount.coerceAtLeast(0)
                        )
                    }
                    wb.copy(
                        id = safeId,
                        title = if (wb.title.isNullOrBlank()) "自定义词书" else wb.title,
                        subtitle = if (wb.subtitle.isNullOrBlank()) "听写词书" else wb.subtitle,
                        chapters = safeChapters,
                        totalWords = if (wb.totalWords > 0) wb.totalWords else safeChapters.sumOf { it.wordCount },
                        learnedWords = wb.learnedWords.coerceAtLeast(0)
                    )
                }
                _wordbooksFlow.value = quickList
                _currentWordbookFlow.value = quickList.firstOrNull { it.isCurrent } ?: quickList.first()
            }
        }
        runCatching {
            _globalDemotedWordsFlow.value = readGlobalDemotedUnsynced().filter {
                it.studyStatus != 3 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it)
            }
        }
    }

    suspend fun initialize() = withContext(Dispatchers.IO) {
        MasteredWordsRegistry.initialize(context)
        LexiconSqliteEngine.initialize(context)
        DailyStudyLogRepository.initialize(context)
        CoroutineScope(Dispatchers.IO).launch {
            DailyStudyLogRepository.dailyStatsFlow.collect { realStats ->
                _statsFlow.value = realStats
            }
        }
        val currentList = mutex.withLock {
            val list = loadWordbooksFromDisk()
            if (list.isEmpty()) {
                // 初始化内置默认词书《雅思词汇真经》
                val defaultResult = TxtWordbookParser.parseText(
                    title = "雅思词汇真经",
                    text = TxtWordbookParser.getDefaultIeltsSampleText(),
                    coverUri = null
                )
                val defaultWordbook = sanitizeWordbook(defaultResult.wordbook.copy(isCurrent = true))
                saveWordbookAndWords(defaultWordbook, defaultResult.words)
                _wordbooksFlow.value = listOf(defaultWordbook)
                _currentWordbookFlow.value = defaultWordbook
                listOf(defaultWordbook)
            } else {
                _wordbooksFlow.value = list
                val hasCurrent = list.any { it.isCurrent }
                val current = list.firstOrNull { it.isCurrent } ?: list.first()
                _currentWordbookFlow.value = current
                if (!hasCurrent) {
                    val fixed = list.mapIndexed { idx, wb -> wb.copy(isCurrent = idx == 0) }
                    _wordbooksFlow.value = fixed
                    persistWordbooksToDisk(fixed)
                    fixed
                } else {
                    list
                }
            }
        }

        // 启动时同步 DB 与在学词书双向状态（保证删书后 DB 仍有记录、导库换机自动识别熟词终检）
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val dbMastered = LexiconSqliteEngine.getAllMasteredTexts()
                if (dbMastered.isNotEmpty()) {
                    MasteredWordsRegistry.markMasteredBatch(context, dbMastered)
                }
                val registryMastered = MasteredWordsRegistry.masteredWordsFlow.value
                if (registryMastered.isNotEmpty()) {
                    LexiconSqliteEngine.markMasteredTextsInDb(registryMastered)
                }
                if (!MasteredWordsRegistry.hasCompletedInitialSeed(context)) {
                    seedMasteredWordsAcrossExistingBooksOnce(currentList)
                }
                syncAllExistingBooksToDbOnce(currentList)
                recoverOrphanReadingProgressFromDb()
                rebalanceAllOversizedDemotedUnits()
                LexiconSqliteEngine.refreshDbStats(context)
            }
        }
        refreshStats()
    }

    private suspend fun syncAllExistingBooksToDbOnce(wordbooks: List<Wordbook>) {
        val sp = context.applicationContext.getSharedPreferences("wordbook_db_migration", Context.MODE_PRIVATE)
        if (sp.getBoolean("wordbooks_synced_to_db_v1", false)) return
        for (wb in wordbooks) {
            val words = mutex.withLock { readWordsFromDiskUnsynced(wb.id) }
            if (words.isNotEmpty()) {
                LexiconSqliteEngine.batchSyncWordItemsToDb(words, wb.title, allowStatusOverwrite = false)
            }
        }
        sp.edit().putBoolean("wordbooks_synced_to_db_v1", true).apply()
    }

    private suspend fun seedMasteredWordsAcrossExistingBooksOnce(wordbooks: List<Wordbook>) {
        mutex.withLock {
            if (MasteredWordsRegistry.hasCompletedInitialSeed(context)) return
            val allMastered = mutableSetOf<String>()
            for (wb in wordbooks) {
                for (w in readWordsFromDiskUnsynced(wb.id)) {
                    if (w.studyStatus == 3 && w.word.isNotBlank()) {
                        allMastered.add(w.word.trim().lowercase())
                    }
                }
            }
            val dbMastered = LexiconSqliteEngine.getAllMasteredTexts()
            allMastered.addAll(dbMastered)

            var anyUpdated = false
            if (allMastered.isNotEmpty()) {
                MasteredWordsRegistry.markMasteredBatch(context, allMastered)
                LexiconSqliteEngine.markMasteredTextsInDb(allMastered)
                val targetStreak = DisplaySettingsRepository.getTargetConsecutiveCorrect(context).coerceAtLeast(2)
                for (wb in wordbooks) {
                    val file = getWordsFile(wb.id)
                    if (!file.exists()) continue
                    val words = readWordsFromDiskUnsynced(wb.id).toMutableList()
                    var modified = false
                    for (i in words.indices) {
                        val w = words[i]
                        val isRead = DualTrackQuizEngine.effectiveTrack(w) == DualTrackQuizEngine.TRACK_READ
                        val eligible = if (isRead) {
                            w.studyStatus == 0 && !w.stage1Done && !w.stage2Done
                        } else {
                            w.studyStatus == 0 && w.dictationTotalCount == 0
                        }
                        if (eligible && MasteredWordsRegistry.isMastered(context, w.word)) {
                            words[i] = DualTrackQuizEngine.applyInheritedMasteryForTrack(
                                item = w,
                                targetStreak = targetStreak
                            )
                            modified = true
                        }
                    }
                    if (modified) {
                        writeWordsToDiskUnsynced(wb.id, words)
                        anyUpdated = true
                    }
                }
            }
            MasteredWordsRegistry.markInitialSeedCompleted(context)
            if (anyUpdated) {
                val refreshedList = loadWordbooksFromDisk()
                if (refreshedList.isNotEmpty()) {
                    _wordbooksFlow.value = refreshedList
                    _currentWordbookFlow.value = refreshedList.firstOrNull { it.isCurrent } ?: refreshedList.first()
                    persistWordbooksToDisk(refreshedList)
                }
            }
        }
    }

    /**
     * 核心整合引擎（DB -> 新词书 / 在学词书）：
     * 1. 根据 DB 中的词库（words_dictionary / phrases_dictionary）补齐新词书缺失或残缺的词性、音标、释义（含短语补全）；
     * 2. 自动检查 DB 与熟词库历史记录，判断是否可直通进入【熟词终检】或恢复历史复习/错题进度（即使上一本词书已被删除或跨手机导 DB）。
     */
    fun integrateWordWithDb(item: WordItem): WordItem {
        val cleanWord = item.word.trim()
        if (cleanWord.isBlank()) return item

        val dbEntry = runCatching { LexiconSqliteEngine.lookupSync(cleanWord) }.getOrNull()
        val ecEntry = if (dbEntry == null && !cleanWord.contains(" ")) {
            runCatching { com.k2fsa.sherpa.onnx.dictation.engine.BuiltinEcDictProvider.find(cleanWord) }.getOrNull()
        } else null

        val mergedPhonetic = item.phonetic.trim()
            .ifBlank { dbEntry?.phoneticUs?.trim()?.ifBlank { dbEntry.phoneticUk.trim() } ?: "" }
            .ifBlank { ecEntry?.phonetic?.trim() ?: "" }

        val rawItemPos = item.pos.ifBlank { item.partOfSpeech }.trim()
        val itemHasRealMeaning = item.meaning.trim().isNotBlank() &&
            item.meaning.trim() !in setOf("（自定义词条，点击可编辑释义）", "批改导入词条", "复习错词")
        val learnedDbMeaning = if (dbEntry != null && dbEntry.sourceDict != "ecdict_core") {
            dbEntry.meaningZh.trim()
        } else ""
        val fallbackMeaning = dbEntry?.meaningZh?.trim()?.ifBlank { ecEntry?.meaning?.trim() ?: "" }
            ?: (ecEntry?.meaning?.trim() ?: "")
        val incomingMeaningForMerge = if (itemHasRealMeaning) learnedDbMeaning else fallbackMeaning
        val incomingPosForMerge = when {
            rawItemPos.isBlank() -> dbEntry?.pos?.trim() ?: ""
            dbEntry != null && dbEntry.sourceDict != "ecdict_core" -> dbEntry.pos.trim()
            else -> ""
        }
        val merged = com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer.mergePosAndMeaning(
            word = cleanWord,
            existingPos = rawItemPos,
            existingMeaning = item.meaning,
            incomingPos = incomingPosForMerge,
            incomingMeaning = incomingMeaningForMerge
        )

        val normalized = com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer.normalizeWordItem(
            item.copy(
                phonetic = mergedPhonetic,
                pos = merged.pos,
                partOfSpeech = merged.pos,
                meaning = merged.cleanMeaning
            ),
            dbLookupFallback = true
        )

        val targetStreak = DisplaySettingsRepository.getTargetConsecutiveCorrect(context).coerceAtLeast(2)
        val isMasteredAnywhere = MasteredWordsRegistry.isMastered(context, cleanWord) || (dbEntry?.studyStatus == 3)

        // 已经在本书学过或标熟的词，保留本书内容增强但优先看是否刚从 DB 继承熟词状态
        if (normalized.studyStatus == 3) {
            return normalized
        }

        if (isMasteredAnywhere && normalized.studyStatus == 0 && normalized.dictationTotalCount == 0 && !normalized.stage1Done && !normalized.stage2Done) {
            MasteredWordsRegistry.markMastered(context, cleanWord)
            return DualTrackQuizEngine.applyInheritedMasteryForTrack(
                item = normalized,
                targetStreak = targetStreak,
                inheritedLastStudiedTime = dbEntry?.lastStudiedTime ?: 0L,
                inheritedSeqStreak = dbEntry?.seqCorrectStreak ?: 0
            )
        }

        if (dbEntry != null && normalized.studyStatus == 0 && normalized.dictationTotalCount == 0 && !normalized.stage1Done && !normalized.stage2Done) {
            val isTargetRead = DualTrackQuizEngine.effectiveTrack(normalized) == DualTrackQuizEngine.TRACK_READ
            val dbMaxStreak = maxOf(dbEntry.seqCorrectStreak, dbEntry.consecutiveCorrectCount)
            val shouldEnterWriteFinalCheck = !isTargetRead &&
                (dbEntry.studyStatus == 2 || dbEntry.isInFinalCheck || dbMaxStreak >= targetStreak)
            val canRestoreReadingFinal = isTargetRead && dbEntry.stage1Done && dbEntry.stage2Done
            val hasReadingProgress = dbEntry.stage1Done ||
                dbEntry.stage2Done ||
                dbEntry.finalStreak > 0 ||
                dbEntry.unlockAt > 0L ||
                dbEntry.hadMistake ||
                dbEntry.wProxyStage1Done
            val hasPriorProgress = shouldEnterWriteFinalCheck ||
                canRestoreReadingFinal ||
                hasReadingProgress ||
                dbEntry.studyStatus == 1 ||
                dbEntry.dictationTotalCount > 0 ||
                dbEntry.wordErrorCount > 0 ||
                dbEntry.posErrorCount > 0 ||
                dbEntry.meaningErrorCount > 0 ||
                dbEntry.lastStudiedTime > 0L

            if (hasPriorProgress) {
                val restoredStatus = when {
                    shouldEnterWriteFinalCheck -> 2
                    else -> 1
                }
                return normalized.copy(
                    studyStatus = restoredStatus,
                    isInFinalCheck = shouldEnterWriteFinalCheck,
                    isInheritedMasteryCheck = !isTargetRead && dbEntry.isInheritedMasteryCheck && shouldEnterWriteFinalCheck,
                    isFavorite = normalized.isFavorite || dbEntry.isFavorite,
                    lastStudiedTime = dbEntry.lastStudiedTime,
                    errorCount = dbEntry.wordErrorCount,
                    wordErrorCount = dbEntry.wordErrorCount,
                    posErrorCount = dbEntry.posErrorCount,
                    meaningErrorCount = dbEntry.meaningErrorCount,
                    dictationTotalCount = dbEntry.dictationTotalCount,
                    consecutiveCorrectCount = dbEntry.consecutiveCorrectCount,
                    seqCorrectStreak = dbEntry.seqCorrectStreak,
                    dailyCorrectDayStreak = dbEntry.dailyCorrectDayStreak,
                    lastDailyCorrectDate = dbEntry.lastDailyCorrectDate,
                    lastDictationContextMode = dbEntry.lastDictationContextMode.ifBlank { "SEQUENTIAL" },
                    ebbinghausStage = dbEntry.ebbinghausStage,
                    memoryStability = if (dbEntry.memoryStability > 0.0) dbEntry.memoryStability else 1.0,
                    lastErrorTime = dbEntry.lastErrorTime,
                    lastErrorReasons = dbEntry.lastErrorReasons,
                    lastWrongSpelling = dbEntry.lastWrongSpelling,
                    highlightBoldPart = dbEntry.highlightBoldPart,
                    lastWrongPos = dbEntry.lastWrongPos,
                    lastWrongMeaning = dbEntry.lastWrongMeaning,
                    lastErrorExplanation = dbEntry.lastErrorExplanation,
                    // 严禁跨轨污染：W 词不继承 R 轨 Day2/3 进度，R 词不继承 W 轨熟词终检标记，也不带入半途 stage1Done / wProxyStage1Done
                    stage1Done = canRestoreReadingFinal,
                    stage2Done = canRestoreReadingFinal,
                    hadMistake = dbEntry.hadMistake,
                    finalStreak = if (canRestoreReadingFinal) dbEntry.finalStreak.coerceAtLeast(0) else 0,
                    unlockAt = if (canRestoreReadingFinal) dbEntry.unlockAt.coerceAtLeast(0L) else 0L,
                    wProxyStage1Done = false
                )
            }
        }

        return normalized
    }

    /**
     * 若词条在全局熟词库或 DB 中已有过【已标熟】记录，且当前词书中尚未学习过 (studyStatus == 0)，
     * 则不再按新词从头学习，直接推入【熟词终检】池等待 1 遍乱序验收！
     */
    fun applyInheritedMasteryIfNeeded(item: WordItem): WordItem {
        return integrateWordWithDb(item)
    }

    /**
     * 全量协调 DB 与在学词书（换机导入 lexicon_master.db 后、或用户手动点击整合校验时调用）：
     * 1. 恢复 DB 中的已标熟清单到 MasteredWordsRegistry；
     * 2. 刷新 DB 内每日打卡与统计数据；
     * 3. 整合在学词书缺失释义/词性/短语，并自动检查直通【熟词终检】资格；
     * 4. 将当前在学词书的新词/残缺短语同步补充进 DB。
     */
    suspend fun reconcileWithMasterDatabase(integrateExistingBooks: Boolean = true): DbReconcileReport = withContext(Dispatchers.IO) {
        MasteredWordsRegistry.initialize(context)
        LexiconSqliteEngine.initialize(context)
        DailyStudyLogRepository.refreshStats(context)

        val dbMastered = LexiconSqliteEngine.getAllMasteredTexts()
        if (dbMastered.isNotEmpty()) {
            MasteredWordsRegistry.markMasteredBatch(context, dbMastered)
        }
        val registryMastered = MasteredWordsRegistry.masteredWordsFlow.value
        if (registryMastered.isNotEmpty()) {
            LexiconSqliteEngine.markMasteredTextsInDb(registryMastered)
        }

        var integratedCount = 0
        var finalCheckCount = 0
        var syncedToDbCount = 0

        if (integrateExistingBooks) {
            val books = _wordbooksFlow.value.toList()
            for (wb in books) {
                val updatedWords = mutex.withLock {
                    val file = getWordsFile(wb.id)
                    if (!file.exists()) return@withLock emptyList<WordItem>()
                    val raw = readWordsFromDiskUnsynced(wb.id)
                    var modified = false
                    val mapped = raw.map { oldItem ->
                        val nextItem = integrateWordWithDb(oldItem)
                        if (nextItem != oldItem) {
                            modified = true
                            integratedCount++
                            if (oldItem.studyStatus != 2 && nextItem.studyStatus == 2) {
                                finalCheckCount++
                            }
                        }
                        nextItem
                    }
                    if (modified) {
                        writeWordsToDiskUnsynced(wb.id, mapped)
                        updateWordbookProgress(wb.id, mapped)
                    }
                    mapped
                }
                if (updatedWords.isNotEmpty()) {
                    LexiconSqliteEngine.batchSyncWordItemsToDb(updatedWords, wb.title, allowStatusOverwrite = false)
                    syncedToDbCount += updatedWords.size
                }
            }
            LexiconSqliteEngine.refreshDbStats(context)
        }

        DbReconcileReport(
            masteredCountInDb = maxOf(dbMastered.size, registryMastered.size),
            integratedWordsCount = integratedCount,
            enteredFinalCheckCount = finalCheckCount,
            syncedToDbCount = syncedToDbCount
        )
    }

    suspend fun syncMasteredWordAcrossOtherWordbooks(
        excludeWordbookId: String,
        wordText: String,
        sourceTrack: String? = null
    ) = withContext(Dispatchers.IO) {
        val clean = wordText.trim().lowercase()
        if (clean.isBlank()) return@withContext
        val targetStreak = DisplaySettingsRepository.getTargetConsecutiveCorrect(context).coerceAtLeast(2)
        val normalizedSourceTrack = sourceTrack?.uppercase()?.takeIf {
            it == DualTrackQuizEngine.TRACK_READ || it == DualTrackQuizEngine.TRACK_WRITE
        }
        mutex.withLock {
            for (wb in _wordbooksFlow.value) {
                val isSameBook = wb.id == excludeWordbookId
                if (isSameBook && normalizedSourceTrack == null) continue
                val file = getWordsFile(wb.id)
                if (!file.exists()) continue
                val words = readWordsFromDiskUnsynced(wb.id).toMutableList()
                var changed = false
                for (i in words.indices) {
                    val w = words[i]
                    if (w.word.trim().lowercase() != clean) continue
                    val targetTrack = DualTrackQuizEngine.effectiveTrack(w)
                    // 同词书只向另一轨道的未学同名词分流（例如同书前单元 R 标熟 -> 后单元 W 进【熟词终检】）
                    if (isSameBook && targetTrack == normalizedSourceTrack) continue
                    val eligible = if (targetTrack == DualTrackQuizEngine.TRACK_READ) {
                        w.studyStatus == 0 && !w.stage1Done && !w.stage2Done
                    } else {
                        w.studyStatus == 0 && w.dictationTotalCount == 0
                    }
                    if (eligible) {
                        words[i] = DualTrackQuizEngine.applyInheritedMasteryForTrack(
                            item = w,
                            targetStreak = targetStreak
                        )
                        changed = true
                    }
                }
                if (changed) {
                    writeWordsToDiskUnsynced(wb.id, words)
                    updateWordbookProgress(wb.id, words)
                }
            }
        }
    }

    private fun sanitizeWordbook(wb: Wordbook): Wordbook {
        val safeId = if (wb.id.isNullOrBlank()) UUID.randomUUID().toString() else wb.id
        val safeTitle = if (wb.title.isNullOrBlank()) "自定义词书" else wb.title
        var safeSubtitle = if (wb.subtitle.isNullOrBlank()) "听写词书" else wb.subtitle
        var chapters = wb.chapters ?: emptyList()
        var totalWords = wb.totalWords
        var learnedWords = wb.learnedWords.coerceAtLeast(0)

        val wordsFile = getWordsFile(safeId)
        val chapterSum = chapters.sumOf { it.wordCount.coerceAtLeast(0) }
        val needsChapterRecovery = chapters.isEmpty() || (wordsFile.exists() && wb.totalWords > 0 && chapterSum != wb.totalWords)

        if (needsChapterRecovery && wordsFile.exists()) {
            try {
                val wordsJson = wordsFile.readText()
                val type = object : TypeToken<List<WordItem>>() {}.type
                val words = gson.fromJson<List<WordItem>>(wordsJson, type) ?: emptyList()
                if (words.isNotEmpty()) {
                    val chapterStats = words.groupBy { (it.chapterId ?: "").ifBlank { "ch_default" } }.mapValues { (_, list) ->
                        Pair(list.size, list.count { it.studyStatus >= 1 })
                    }
                    val merged = mutableListOf<ChapterInfo>()
                    val seenIds = mutableSetOf<String>()
                    val seenNames = mutableSetOf<String>()

                    for (ch in chapters) {
                        val cid = if (ch.id.isNullOrBlank()) UUID.randomUUID().toString() else ch.id
                        val cname = if (ch.name.isNullOrBlank()) "Chapter ${merged.size + 1}" else ch.name
                        if (seenIds.add(cid)) {
                            seenNames.add(cname.trim())
                            val stats = chapterStats[cid]
                            merged.add(
                                ChapterInfo(
                                    id = cid,
                                    name = cname,
                                    wordCount = stats?.first ?: ch.wordCount.coerceAtLeast(0),
                                    learnedCount = stats?.second ?: ch.learnedCount.coerceAtLeast(0)
                                )
                            )
                        }
                    }

                    for (w in words) {
                        val cid = (w.chapterId ?: "").ifBlank { "ch_default" }
                        val cname = (w.chapterName ?: "").ifBlank { "Chapter ${merged.size + 1}" }
                        if (seenIds.add(cid)) {
                            val stats = chapterStats[cid]
                            seenNames.add(cname.trim())
                            merged.add(
                                ChapterInfo(
                                    id = cid,
                                    name = cname,
                                    wordCount = stats?.first ?: 0,
                                    learnedCount = stats?.second ?: 0
                                )
                            )
                        }
                    }

                    chapters = merged
                    totalWords = words.size
                    learnedWords = words.count { it.studyStatus >= 1 }
                    safeSubtitle = "${chapters.size} 个章节 · 共 $totalWords 词"
                }
            } catch (_: Exception) {}
        }

        if (chapters.isEmpty()) {
            chapters = listOf(
                ChapterInfo(
                    id = UUID.randomUUID().toString(),
                    name = "Chapter 1",
                    wordCount = totalWords.coerceAtLeast(0),
                    learnedCount = learnedWords.coerceAtLeast(0)
                )
            )
        } else {
            chapters = chapters.mapIndexed { idx, ch ->
                ChapterInfo(
                    id = if (ch.id.isNullOrBlank()) "ch_${safeId}_$idx" else ch.id,
                    name = if (ch.name.isNullOrBlank()) "Chapter ${idx + 1}" else ch.name,
                    wordCount = ch.wordCount.coerceAtLeast(0),
                    learnedCount = ch.learnedCount.coerceAtLeast(0)
                )
            }
        }

        val finalTotalWords = if (totalWords > 0) totalWords else chapters.sumOf { it.wordCount }

        return wb.copy(
            id = safeId,
            title = safeTitle,
            subtitle = safeSubtitle,
            chapters = chapters,
            totalWords = finalTotalWords,
            learnedWords = learnedWords
        )
    }

    fun getAllWordbooks(): List<Wordbook> {
        return _wordbooksFlow.value.ifEmpty { loadWordbooksFromDisk() }
    }

    private fun dbEntryToReadingWordItem(entry: com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEntry): WordItem {
        val sourceLabel = listOf(entry.lastWordbookTitle.trim(), entry.lastChapterName.trim())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" · ")
            .ifBlank { "永久词库记录" }
        return WordItem(
            id = "db_r_${entry.text.trim().lowercase(Locale.US)}",
            word = entry.text.trim(),
            phonetic = entry.phoneticUs.ifBlank { entry.phoneticUk },
            meaning = entry.meaningZh.ifBlank { entry.rawDefinition },
            chapterId = "ch_db_recovered",
            chapterName = sourceLabel,
            studyStatus = entry.studyStatus,
            isFavorite = entry.isFavorite,
            lastStudiedTime = entry.lastStudiedTime,
            errorCount = entry.wordErrorCount,
            ebbinghausStage = entry.ebbinghausStage,
            lastErrorTime = entry.lastErrorTime,
            lastErrorReasons = entry.lastErrorReasons,
            partOfSpeech = entry.pos,
            pos = entry.pos,
            wordErrorCount = entry.wordErrorCount,
            posErrorCount = entry.posErrorCount,
            meaningErrorCount = entry.meaningErrorCount,
            memoryStability = entry.memoryStability,
            dictationTotalCount = entry.dictationTotalCount,
            consecutiveCorrectCount = entry.consecutiveCorrectCount,
            seqCorrectStreak = entry.seqCorrectStreak,
            dailyCorrectDayStreak = entry.dailyCorrectDayStreak,
            lastDailyCorrectDate = entry.lastDailyCorrectDate,
            lastDictationContextMode = entry.lastDictationContextMode,
            isInFinalCheck = entry.isInFinalCheck,
            isInheritedMasteryCheck = entry.isInheritedMasteryCheck,
            lastWrongSpelling = entry.lastWrongSpelling,
            highlightBoldPart = entry.highlightBoldPart,
            lastWrongPos = entry.lastWrongPos,
            lastWrongMeaning = entry.lastWrongMeaning,
            lastErrorExplanation = entry.lastErrorExplanation,
            trackType = entry.trackType.ifBlank { DualTrackQuizEngine.TRACK_READ },
            stage1Done = entry.stage1Done,
            stage2Done = entry.stage2Done,
            hadMistake = entry.hadMistake,
            finalStreak = entry.finalStreak,
            unlockAt = entry.unlockAt,
            wProxyStage1Done = entry.wProxyStage1Done
        )
    }

    /**
     * 应用级全局阅读轨记忆池：
     * 聚合「当前词书 + 其他所有现存词书（含 wb_learned_archive）+ SQLite 永久库」中的全部 R 轨词条，
     * 按 word.trim().lowercase(Locale.US) 合并去重，换书/删书后 Day 2 / Day 3 / 今日已阅 / 已标熟永不归零。
     */
    suspend fun loadDualTrackFastData(wordbookId: String): DualTrackFastLoadResult = withContext(Dispatchers.IO) {
        val dbEntries = runCatching { LexiconSqliteEngine.getLearnedEntries(0L) }.getOrDefault(emptyList())
        val (bookWords, demotedWords) = mutex.withLock {
            val bw = if (wordbookId.isNotBlank()) readWordsFromDiskUnsynced(wordbookId) else emptyList()
            val dw = readGlobalDemotedUnsynced().filter {
                it.studyStatus != 3 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it)
            }
            bw to dw
        }
        _globalDemotedWordsFlow.value = demotedWords
        val globalReading = getAllGlobalReadingWordsInternal(
            prefetchedDbEntries = dbEntries,
            prefetchedDemoted = demotedWords
        )
        DualTrackFastLoadResult(
            bookWords = bookWords,
            globalReadingWords = globalReading,
            demotedWords = demotedWords
        )
    }

    suspend fun getAllGlobalReadingWords(): List<WordItem> = withContext(Dispatchers.IO) {
        getAllGlobalReadingWordsInternal(prefetchedDbEntries = null, prefetchedDemoted = null)
    }

    private suspend fun getAllGlobalReadingWordsInternal(
        prefetchedDbEntries: List<com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEntry>?,
        prefetchedDemoted: List<WordItem>?
    ): List<WordItem> = withContext(Dispatchers.IO) {
        val books = getAllWordbooks()
        val currentBook = _currentWordbookFlow.value ?: books.firstOrNull { it.isCurrent }
        val currentId = currentBook?.id

        val orderedBooks = buildList {
            if (currentBook != null) add(currentBook)
            books.filter { it.id != currentId }.forEach { add(it) }
        }

        val mergedMap = LinkedHashMap<String, WordItem>()
        val isFromCurrentBook = HashSet<String>()

        fun mergeReadingCandidate(key: String, candidate: WordItem, fromCurrent: Boolean) {
            val prev = mergedMap[key]
            if (prev == null) {
                mergedMap[key] = candidate
                if (fromCurrent) isFromCurrentBook.add(key)
                return
            }

            val eitherMastered = prev.studyStatus == 3 || candidate.studyStatus == 3
            val preferCandidateProgress = !eitherMastered && (
                candidate.lastStudiedTime > prev.lastStudiedTime ||
                    (candidate.lastStudiedTime == prev.lastStudiedTime &&
                        ((if (candidate.stage2Done) 2 else if (candidate.stage1Done) 1 else 0) + candidate.finalStreak * 3) >
                        ((if (prev.stage2Done) 2 else if (prev.stage1Done) 1 else 0) + prev.finalStreak * 3))
                )

            val base = if (fromCurrent && key !in isFromCurrentBook) {
                isFromCurrentBook.add(key)
                candidate
            } else {
                prev
            }
            val progressSrc = if (preferCandidateProgress) candidate else prev

            mergedMap[key] = base.copy(
                phonetic = base.phonetic.ifBlank { candidate.phonetic }.ifBlank { prev.phonetic },
                pos = base.pos.ifBlank { candidate.pos }.ifBlank { prev.pos },
                partOfSpeech = base.partOfSpeech.ifBlank { candidate.partOfSpeech }.ifBlank { prev.partOfSpeech },
                meaning = base.meaning.ifBlank { candidate.meaning }.ifBlank { prev.meaning },
                studyStatus = if (eitherMastered) 3 else maxOf(prev.studyStatus, candidate.studyStatus),
                lastStudiedTime = maxOf(prev.lastStudiedTime, candidate.lastStudiedTime),
                errorCount = maxOf(prev.errorCount, candidate.errorCount),
                wordErrorCount = maxOf(prev.wordErrorCount, candidate.wordErrorCount),
                posErrorCount = maxOf(prev.posErrorCount, candidate.posErrorCount),
                meaningErrorCount = maxOf(prev.meaningErrorCount, candidate.meaningErrorCount),
                trackType = DualTrackQuizEngine.TRACK_READ,
                stage1Done = if (eitherMastered) true else progressSrc.stage1Done,
                stage2Done = if (eitherMastered) true else progressSrc.stage2Done,
                hadMistake = prev.hadMistake || candidate.hadMistake,
                finalStreak = if (eitherMastered) 2 else progressSrc.finalStreak,
                unlockAt = if (eitherMastered) 0L else progressSrc.unlockAt,
                wProxyStage1Done = if (eitherMastered) false else (prev.wProxyStage1Done || candidate.wProxyStage1Done)
            )
        }

        val perBookWords = mutex.withLock {
            orderedBooks.map { wb -> wb to readWordsFromDiskUnsynced(wb.id) }
        }

        for ((wb, words) in perBookWords) {
            val fromCurrent = (wb.id == currentId)
            for (w in words) {
                if (DualTrackQuizEngine.effectiveTrack(w) != DualTrackQuizEngine.TRACK_READ) continue
                val key = w.word.trim().lowercase(Locale.US)
                if (key.isBlank()) continue
                val tagged = if (fromCurrent) {
                    w
                } else {
                    val srcPrefix = if (wb.id == LEARNED_ARCHIVE_WORDBOOK_ID) "旧书归档" else wb.title.trim().ifBlank { "其他词书" }
                    val chLabel = w.chapterName.trim()
                    val displayChapter = if (chLabel.isNotBlank() && !chLabel.startsWith(srcPrefix)) {
                        "$srcPrefix · $chLabel"
                    } else {
                        chLabel.ifBlank { srcPrefix }
                    }
                    w.copy(
                        chapterId = "ext_${wb.id}_${w.chapterId.ifBlank { "default" }}",
                        chapterName = displayChapter
                    )
                }
                mergeReadingCandidate(key, tagged, fromCurrent)
            }
        }

        // 兜底扫一遍 SQLite 永久库：若某些已学/终检 R 词不在任何 JSON 中，自动补入全局记忆池
        val dbEntries = prefetchedDbEntries
            ?: runCatching { LexiconSqliteEngine.getLearnedEntries(0L) }.getOrDefault(emptyList())
        for (entry in dbEntries) {
            val key = entry.text.trim().lowercase(Locale.US)
            if (key.isBlank()) continue
            val isReadTrack = entry.trackType.equals(DualTrackQuizEngine.TRACK_READ, ignoreCase = true) ||
                entry.stage1Done || entry.stage2Done || entry.finalStreak > 0 || entry.unlockAt > 0L
            if (!isReadTrack) continue
            val dbItem = dbEntryToReadingWordItem(entry)
            if (DualTrackQuizEngine.effectiveTrack(dbItem) != DualTrackQuizEngine.TRACK_READ) continue
            mergeReadingCandidate(key, dbItem, fromCurrent = false)
        }

        // 合并全局独立打回池中的待重学词（保持 ch_unit_0/-1/-2 标签，不混入已通关词）
        val globalDemotedActive = prefetchedDemoted ?: mutex.withLock {
            readGlobalDemotedUnsynced().filter {
                it.studyStatus != 3 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it)
            }
        }
        for (dw in globalDemotedActive) {
            val key = dw.word.trim().lowercase(Locale.US)
            if (key.isBlank()) continue
            val existing = mergedMap[key]
            if (existing == null || (existing.studyStatus != 3 && !DualTrackQuizEngine.isInReadingDay2OrDay3(existing))) {
                mergedMap[key] = dw.copy(
                    phonetic = dw.phonetic.ifBlank { existing?.phonetic.orEmpty() },
                    pos = dw.pos.ifBlank { existing?.pos.orEmpty() },
                    partOfSpeech = dw.partOfSpeech.ifBlank { existing?.partOfSpeech.orEmpty() },
                    meaning = dw.meaning.ifBlank { existing?.meaning.orEmpty() },
                    trackType = DualTrackQuizEngine.TRACK_READ
                )
            }
        }

        mergedMap.values.toList()
    }

    /**
     * 刷题第 2 池：聚合除当前词书外的所有其他已导入词书（涵盖 W + R 双轨 + 已学归档库）及 DB 历史已学词，
     * 按英文小写去重返回，下放给阅读代刷、阅读 Day 1 与 Day 2/3 终检作为零生僻词外部干扰水池。
     */
    suspend fun getAllCrossBookDistractorPool(
        excludeWordbookId: String? = null
    ): List<WordItem> = withContext(Dispatchers.IO) {
        val books = getAllWordbooks()
        val merged = LinkedHashMap<String, WordItem>()

        val otherBookWords = mutex.withLock {
            books.filter { it.id != excludeWordbookId }
                .flatMap { wb -> readWordsFromDiskUnsynced(wb.id) }
        }
        fun insertPreferCleaner(item: WordItem) {
            val key = item.word.trim().lowercase(Locale.US)
            if (key.isBlank() || item.meaning.isBlank()) return
            val isPhrase = key.contains(" ")
            val dedupKey = if (isPhrase) {
                val sk = DualTrackQuizEngine.normalizePhraseSkeleton(key)
                if (sk.isNotBlank()) "phr:$sk" else key
            } else {
                key
            }
            val existing = merged[dedupKey]
            if (existing == null) {
                merged[dedupKey] = item
            } else if (isPhrase) {
                // 同一短语存在多种写法时，优先保留不含 do sth./sb./sth. 且更短更干净的版本
                val existingHasTail = DualTrackQuizEngine.hasPhrasePlaceholderTail(existing.word)
                val incomingHasTail = DualTrackQuizEngine.hasPhrasePlaceholderTail(item.word)
                if ((existingHasTail && !incomingHasTail) ||
                    (existingHasTail == incomingHasTail && item.word.trim().length < existing.word.trim().length)
                ) {
                    merged[dedupKey] = item
                }
            }
        }
        for (w in otherBookWords) {
            insertPreferCleaner(w)
        }

        // 补充 DB 历史已学词（含删书沉淀的大纲词汇）
        val learnedEntries = runCatching { LexiconSqliteEngine.getLearnedEntries(0L) }.getOrDefault(emptyList())
        for (entry in learnedEntries) {
            val key = entry.text.trim().lowercase(Locale.US)
            if (key.isBlank() || entry.meaningZh.isBlank()) continue
            insertPreferCleaner(dbEntryToArchivedWordItem(entry))
        }

        merged.values.toList()
    }

    /**
     * 启动自愈：将仅存在于 SQLite 永久库、却不在任何词书 JSON 中的 Day 2 / Day 3 待检 R 词补写入归档词库
     */
    private suspend fun recoverOrphanReadingProgressFromDb() {
        val dbEntries = runCatching { LexiconSqliteEngine.getLearnedEntries(0L) }.getOrDefault(emptyList())
        if (dbEntries.isEmpty()) return
        val books = getAllWordbooks()
        val existingKeys = mutex.withLock {
            books.flatMap { wb -> readWordsFromDiskUnsynced(wb.id) }
                .map { it.word.trim().lowercase(Locale.US) }
                .filter { it.isNotBlank() }
                .toHashSet()
        }
        val orphans = dbEntries.mapNotNull { entry ->
            val key = entry.text.trim().lowercase(Locale.US)
            if (key.isBlank() || key in existingKeys) return@mapNotNull null
            val isDay2Or3 = entry.studyStatus != 3 && entry.stage1Done && entry.stage2Done &&
                (entry.trackType.equals(DualTrackQuizEngine.TRACK_READ, ignoreCase = true) || entry.finalStreak > 0 || entry.unlockAt > 0L)
            if (!isDay2Or3) return@mapNotNull null
            dbEntryToReadingWordItem(entry).copy(
                id = UUID.randomUUID().toString(),
                chapterId = "ch_arch_db_recovered",
                trackType = DualTrackQuizEngine.TRACK_READ
            )
        }
        if (orphans.isEmpty()) return

        mutex.withLock {
            val existingArchive = readWordsFromDiskUnsynced(LEARNED_ARCHIVE_WORDBOOK_ID).toMutableList()
            val merged = LinkedHashMap<String, WordItem>()
            existingArchive.forEach { w ->
                val k = w.word.trim().lowercase(Locale.US)
                if (k.isNotBlank()) merged[k] = w
            }
            orphans.forEach { w ->
                val k = w.word.trim().lowercase(Locale.US)
                val prev = merged[k]
                merged[k] = if (prev == null) w else mergePreservedWord(prev, w)
            }
            val finalArchiveWords = merged.values.toList()
            writeWordsToDiskUnsynced(LEARNED_ARCHIVE_WORDBOOK_ID, finalArchiveWords)

            val list = _wordbooksFlow.value.toMutableList()
            val chapters = finalArchiveWords
                .groupBy { it.chapterId.ifBlank { "ch_arch_default" } }
                .map { (cid, items) ->
                    ChapterInfo(
                        id = cid,
                        name = items.firstOrNull()?.chapterName?.ifBlank { "已学归档" } ?: "已学归档",
                        wordCount = items.size
                    )
                }
            val masteredCount = finalArchiveWords.count { it.studyStatus == 3 }
            val archiveIdx = list.indexOfFirst { it.id == LEARNED_ARCHIVE_WORDBOOK_ID }
            if (archiveIdx >= 0) {
                list[archiveIdx] = list[archiveIdx].copy(
                    totalWords = finalArchiveWords.size,
                    learnedWords = masteredCount,
                    chapters = chapters
                )
            } else {
                list.add(
                    Wordbook(
                        id = LEARNED_ARCHIVE_WORDBOOK_ID,
                        title = LEARNED_ARCHIVE_WORDBOOK_TITLE,
                        subtitle = "删书保留的已学与待终检词条",
                        totalWords = finalArchiveWords.size,
                        learnedWords = masteredCount,
                        chapters = chapters,
                        isCurrent = list.isEmpty()
                    )
                )
            }
            persistWordbooksToDisk(list)
            _wordbooksFlow.value = list
            if (_currentWordbookFlow.value == null) {
                _currentWordbookFlow.value = list.firstOrNull { it.isCurrent }
            }
        }
    }

    suspend fun findWordInWordbooks(wordText: String): Pair<Wordbook, WordItem>? = withContext(Dispatchers.IO) {
        val clean = wordText.trim().lowercase()
        val current = _currentWordbookFlow.value
        if (current != null) {
            val words = getWords(current.id)
            val matched = words.find { it.word.trim().equals(clean, ignoreCase = true) }
            if (matched != null) return@withContext Pair(current, matched)
        }
        for (wb in getAllWordbooks()) {
            if (wb.id != current?.id) {
                val words = getWords(wb.id)
                val matched = words.find { it.word.trim().equals(clean, ignoreCase = true) }
                if (matched != null) return@withContext Pair(wb, matched)
            }
        }
        null
    }

    private fun loadWordbooksFromDisk(): List<Wordbook> {
        if (!wordbooksFile.exists()) return emptyList()
        return try {
            val json = wordbooksFile.readText()
            val type = object : TypeToken<List<Wordbook>>() {}.type
            val list = gson.fromJson<List<Wordbook>>(json, type) ?: emptyList()
            list.map { sanitizeWordbook(it) }
        } catch (e: Exception) {
            android.util.Log.e("WordbookRepository", "Failed to load wordbooks_meta.json", e)
            emptyList()
        }
    }

    private fun persistWordbooksToDisk(list: List<Wordbook>) {
        val json = gson.toJson(list)
        wordbooksFile.writeText(json)
    }

    private fun getWordsFile(wordbookId: String): File {
        return File(context.filesDir, "words_$wordbookId.json")
    }

    /**
     * 统一落盘入口：所有 words_*.json 写入必须经由此方法并主动清除内存缓存，
     * 彻底杜绝 Android 1 秒级 mtime 精度下同秒回写读到旧缓存导致的进度回滚。
     */
    private fun writeWordsToDiskUnsynced(wordbookId: String, words: List<WordItem>) {
        wordsMemoryCache.remove(wordbookId)
        getWordsFile(wordbookId).writeText(gson.toJson(words))
        wordsMemoryCache.remove(wordbookId)
    }

    private fun readWordsFromDiskUnsynced(wordbookId: String): List<WordItem> {
        val file = getWordsFile(wordbookId)
        if (!file.exists()) {
            wordsMemoryCache.remove(wordbookId)
            return emptyList()
        }
        val targetStreak = DisplaySettingsRepository.getTargetConsecutiveCorrect(context).coerceAtLeast(2)
        val lastMod = file.lastModified()
        val fileLen = file.length()
        wordsMemoryCache[wordbookId]?.let { cached ->
            if (cached.lastModified == lastMod &&
                cached.fileSize == fileLen &&
                cached.targetStreak == targetStreak
            ) {
                return cached.words
            }
        }
        return try {
            val json = file.readText()
            val type = object : TypeToken<List<WordItem>>() {}.type
            val raw = gson.fromJson<List<WordItem>>(json, type) ?: emptyList()
            val parsed = raw.mapIndexed { idx, it ->
                val resolvedPos = when {
                    !it.pos.isNullOrBlank() -> it.pos
                    !it.partOfSpeech.isNullOrBlank() -> it.partOfSpeech
                    (it.word ?: "").contains(" ") -> "phr."
                    else -> ""
                }
                val effectiveWordErrors = if (it.wordErrorCount > 0) it.wordErrorCount else it.errorCount
                val safeStability = if (it.memoryStability <= 0.0) 1.0 else it.memoryStability
                val maxDimErr = maxOf(effectiveWordErrors, it.posErrorCount, it.meaningErrorCount)
                val safeDictationTotal = if (it.dictationTotalCount >= 2 &&
                    (it.consecutiveCorrectCount + maxDimErr <= 1)) {
                    1
                } else {
                    it.dictationTotalCount
                }

                val resolvedTrack = (it.trackType as String?)?.uppercase()?.takeIf { t -> t == "READ" || t == "WRITE" } ?: "WRITE"

                // 动态阈值校准仅作用于 W 听写轨，严格隔离 R 阅读轨防止终检池状态污染
                val effectiveStreak = maxOf(it.seqCorrectStreak, it.consecutiveCorrectCount)
                val isPollutedFinalCheck = resolvedTrack == "WRITE" && (it.studyStatus == 2 || it.isInFinalCheck) && !it.isInheritedMasteryCheck && effectiveStreak < targetStreak
                val shouldAutoEnterFinalCheck = resolvedTrack == "WRITE" && it.studyStatus != 3 && effectiveStreak >= targetStreak
                // 底层读盘自愈铁律：凡存在真实学习/听写/错题/刷词痕迹的词，绝不允许落回 0（未学习）
                val hasStudiedEvidence = it.lastStudiedTime > 0L ||
                    safeDictationTotal > 0 ||
                    effectiveWordErrors > 0 ||
                    it.posErrorCount > 0 ||
                    it.meaningErrorCount > 0 ||
                    it.hadMistake ||
                    it.stage1Done ||
                    it.stage2Done ||
                    it.finalStreak > 0 ||
                    it.unlockAt > 0L ||
                    it.wProxyStage1Done ||
                    it.seqCorrectStreak > 0 ||
                    it.consecutiveCorrectCount > 0 ||
                    it.dailyCorrectDayStreak > 0
                val minNonZeroStatus = if (hasStudiedEvidence) maxOf(it.studyStatus, 1) else it.studyStatus
                val safeStudyStatus = when {
                    it.studyStatus == 3 -> 3
                    resolvedTrack == "READ" -> minNonZeroStatus.coerceIn(0, 1)
                    isPollutedFinalCheck -> 1
                    shouldAutoEnterFinalCheck -> 2
                    else -> minNonZeroStatus
                }
                val safeIsInFinalCheck = when {
                    it.studyStatus == 3 || resolvedTrack == "READ" -> false
                    isPollutedFinalCheck -> false
                    shouldAutoEnterFinalCheck -> true
                    else -> it.isInFinalCheck
                }
                val safeInheritedFlag = if (resolvedTrack == "READ" || safeStudyStatus == 3 || safeStudyStatus == 1) false else it.isInheritedMasteryCheck

                WordItem(
                    id = if (it.id.isNullOrBlank()) "w_${wordbookId}_$idx" else it.id,
                    word = it.word ?: "",
                    phonetic = it.phonetic ?: "",
                    meaning = it.meaning ?: "",
                    chapterId = if (it.chapterId.isNullOrBlank()) "ch_default" else it.chapterId,
                    chapterName = if (it.chapterName.isNullOrBlank()) "Chapter 1" else it.chapterName,
                    studyStatus = safeStudyStatus,
                    isFavorite = it.isFavorite,
                    lastStudiedTime = it.lastStudiedTime,
                    errorCount = effectiveWordErrors,
                    ebbinghausStage = it.ebbinghausStage,
                    lastErrorTime = it.lastErrorTime,
                    lastErrorReasons = it.lastErrorReasons ?: "",
                    partOfSpeech = resolvedPos,
                    pos = resolvedPos,
                    wordErrorCount = effectiveWordErrors,
                    posErrorCount = it.posErrorCount,
                    meaningErrorCount = it.meaningErrorCount,
                    memoryStability = safeStability,
                    dictationTotalCount = safeDictationTotal,
                    consecutiveCorrectCount = it.consecutiveCorrectCount,
                    seqCorrectStreak = it.seqCorrectStreak,
                    dailyCorrectDayStreak = it.dailyCorrectDayStreak,
                    lastDailyCorrectDate = it.lastDailyCorrectDate ?: "",
                    lastDictationContextMode = it.lastDictationContextMode ?: "SEQUENTIAL",
                    isInFinalCheck = safeIsInFinalCheck,
                    isInheritedMasteryCheck = safeInheritedFlag,
                    lastWrongSpelling = it.lastWrongSpelling ?: "",
                    highlightBoldPart = it.highlightBoldPart ?: "",
                    lastWrongPos = it.lastWrongPos ?: "",
                    lastWrongMeaning = it.lastWrongMeaning ?: "",
                    lastErrorExplanation = it.lastErrorExplanation ?: "",
                    trackType = resolvedTrack,
                    stage1Done = it.stage1Done,
                    stage2Done = it.stage2Done,
                    hadMistake = it.hadMistake,
                    finalStreak = it.finalStreak.coerceAtLeast(0),
                    unlockAt = it.unlockAt.coerceAtLeast(0L),
                    wProxyStage1Done = if (safeStudyStatus == 3 || safeStudyStatus == 2 || resolvedTrack != "WRITE") false else it.wProxyStage1Done
                )
            }
            wordsMemoryCache[wordbookId] = CachedWordbookWords(
                lastModified = file.lastModified(),
                fileSize = file.length(),
                targetStreak = targetStreak,
                words = parsed
            )
            parsed
        } catch (e: Exception) {
            android.util.Log.e("WordbookRepository", "Failed to read words_$wordbookId.json", e)
            emptyList()
        }
    }

    suspend fun getWords(wordbookId: String): List<WordItem> = withContext(Dispatchers.IO) {
        mutex.withLock {
            readWordsFromDiskUnsynced(wordbookId)
        }
    }

    suspend fun getWordsForChapter(wordbookId: String, chapterId: String?): List<WordItem> {
        val all = getWords(wordbookId)
        if (chapterId == null) return all
        return all.filter { it.chapterId == chapterId }
    }

    suspend fun getFavoriteWords(wordbookId: String): List<WordItem> {
        return getWords(wordbookId).filter { it.isFavorite }
    }

    suspend fun toggleFavorite(wordbookId: String, wordId: String): Boolean = withContext(Dispatchers.IO) {
        var toggledItem: WordItem? = null
        var wbTitle = ""
        val favResult = mutex.withLock {
            val file = getWordsFile(wordbookId)
            if (!file.exists()) return@withContext false
            val words = readWordsFromDiskUnsynced(wordbookId).toMutableList()
            val index = words.indexOfFirst { it.id == wordId }
            if (index != -1) {
                val updated = words[index].copy(isFavorite = !words[index].isFavorite)
                words[index] = updated
                writeWordsToDiskUnsynced(wordbookId, words)
                refreshStats()
                toggledItem = updated
                wbTitle = _wordbooksFlow.value.firstOrNull { it.id == wordbookId }?.title ?: ""
                updated.isFavorite
            } else {
                false
            }
        }
        toggledItem?.let {
            LexiconSqliteEngine.syncWordItemToDb(it, wbTitle, allowStatusOverwrite = true)
        }
        favResult
    }

    suspend fun markWordLearned(wordbookId: String, wordId: String) = withContext(Dispatchers.IO) {
        val safeWbId = if (wordbookId.isNotBlank()) wordbookId else _currentWordbookFlow.value?.id ?: ""
        if (safeWbId.isBlank()) return@withContext
        var syncedItem: WordItem? = null
        var syncedBookTitle = ""
        mutex.withLock {
            val file = getWordsFile(safeWbId)
            if (!file.exists()) return@withContext
            val words = readWordsFromDiskUnsynced(safeWbId).toMutableList()
            val index = words.indexOfFirst {
                it.id == wordId || it.word.trim().equals(wordId.trim(), ignoreCase = true)
            }
            if (index != -1) {
                val old = words[index]
                // 播放完音频仅代表“已听写/待批改”：仅当 old.studyStatus == 0 时才更新为 1 (学习中)；绝不允许直接设为 2！
                val nextStatus = if (old.studyStatus == 0) 1 else old.studyStatus
                val updated = old.copy(
                    studyStatus = nextStatus,
                    lastStudiedTime = System.currentTimeMillis()
                )
                words[index] = updated
                writeWordsToDiskUnsynced(safeWbId, words)
                updateWordbookProgress(safeWbId, words)
                syncedItem = updated
                syncedBookTitle = _wordbooksFlow.value.firstOrNull { it.id == safeWbId }?.title ?: ""
            }
        }
        syncedItem?.let {
            LexiconSqliteEngine.syncWordItemToDb(it, syncedBookTitle, allowStatusOverwrite = false)
        }
    }

    /**
     * 重学此书：将该词书下所有词条的学习状态、记忆阶段与错误记录全部清零重置
     */
    suspend fun resetWordbookStudyProgress(wordbookId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val file = getWordsFile(wordbookId)
            if (!file.exists()) return@withContext
            val currentWords = readWordsFromDiskUnsynced(wordbookId)
            val resetWords = currentWords.map {
                it.copy(
                    studyStatus = 0,
                    ebbinghausStage = 0,
                    lastStudiedTime = 0L,
                    errorCount = 0,
                    lastErrorTime = 0L,
                    lastErrorReasons = "",
                    wordErrorCount = 0,
                    posErrorCount = 0,
                    meaningErrorCount = 0,
                    memoryStability = 1.0,
                    dictationTotalCount = 0,
                    consecutiveCorrectCount = 0,
                    seqCorrectStreak = 0,
                    dailyCorrectDayStreak = 0,
                    lastDailyCorrectDate = "",
                    lastDictationContextMode = "SEQUENTIAL",
                    isInFinalCheck = false,
                    isInheritedMasteryCheck = false,
                    wProxyStage1Done = false,
                    stage1Done = false,
                    stage2Done = false,
                    hadMistake = false,
                    finalStreak = 0,
                    unlockAt = 0L
                )
            }
            writeWordsToDiskUnsynced(wordbookId, resetWords)
            updateWordbookProgress(wordbookId, resetWords)
            refreshStats()
        }
    }

    suspend fun updateWordsDictationContextMode(
        wordbookId: String,
        wordIds: List<String>,
        mode: String
    ) = withContext(Dispatchers.IO) {
        val safeWbId = if (wordbookId.isNotBlank()) wordbookId else _currentWordbookFlow.value?.id ?: ""
        if (safeWbId.isBlank() || wordIds.isEmpty()) return@withContext
        val idSet = wordIds.toSet()
        mutex.withLock {
            val file = getWordsFile(safeWbId)
            if (!file.exists()) return@withContext
            val words = readWordsFromDiskUnsynced(safeWbId).toMutableList()
            var modified = false
            for (i in words.indices) {
                if (words[i].id in idSet || words[i].word.trim() in idSet) {
                    words[i] = words[i].copy(lastDictationContextMode = mode)
                    modified = true
                }
            }
            if (modified) {
                writeWordsToDiskUnsynced(safeWbId, words)
            }
        }
    }

    suspend fun updateWordStudyStatus(wordbookId: String, wordId: String, status: Int) = withContext(Dispatchers.IO) {
        val candidateIds = buildList {
            if (wordbookId.isNotBlank()) add(wordbookId)
            _currentWordbookFlow.value?.id?.takeIf { it.isNotBlank() && it !in this }?.let { add(it) }
            if (wordbookId.isBlank()) {
                _wordbooksFlow.value.forEach { wb -> if (wb.id !in this) add(wb.id) }
            }
        }
        var updatedWbId = ""
        var syncedItem: WordItem? = null
        var syncedBookTitle = ""
        val cleanTargetWord = wordId.removePrefix("db_").trim()

        mutex.withLock {
            for (wbId in candidateIds) {
                val file = getWordsFile(wbId)
                if (!file.exists()) continue
                val words = readWordsFromDiskUnsynced(wbId).toMutableList()
                val index = words.indexOfFirst {
                    it.id == wordId || it.word.trim().equals(cleanTargetWord, ignoreCase = true)
                }
                if (index != -1) {
                    val old = words[index]
                    val updated = old.copy(
                        studyStatus = status,
                        isInFinalCheck = status == 2,
                        isInheritedMasteryCheck = if (status == 2) old.isInheritedMasteryCheck else false,
                        seqCorrectStreak = if (status == 1 || status == 0) 0 else old.seqCorrectStreak,
                        consecutiveCorrectCount = if (status == 1 || status == 0) 0 else old.consecutiveCorrectCount,
                        lastStudiedTime = if (status != 0) System.currentTimeMillis() else old.lastStudiedTime,
                        dictationTotalCount = old.dictationTotalCount
                    )
                    words[index] = updated
                    writeWordsToDiskUnsynced(wbId, words)
                    updateWordbookProgress(wbId, words)
                    updatedWbId = wbId
                    syncedItem = updated
                    syncedBookTitle = _wordbooksFlow.value.firstOrNull { it.id == wbId }?.title ?: ""
                    if (wordbookId.isNotBlank()) break
                }
            }
        }

        val resolvedWord = syncedItem?.word ?: cleanTargetWord
        if (resolvedWord.isNotBlank()) {
            if (status == 3) {
                MasteredWordsRegistry.markMastered(context, resolvedWord)
            } else {
                MasteredWordsRegistry.unmarkMastered(context, resolvedWord)
            }
            if (syncedItem != null) {
                LexiconSqliteEngine.syncWordItemToDb(syncedItem!!, syncedBookTitle, allowStatusOverwrite = true)
            } else {
                LexiconSqliteEngine.updateWordStudyStatus(resolvedWord, status)
            }
            if (status == 3 && updatedWbId.isNotBlank()) {
                CoroutineScope(Dispatchers.IO).launch {
                    syncMasteredWordAcrossOtherWordbooks(updatedWbId, resolvedWord)
                    autoDeleteIfFullyMastered(updatedWbId)
                }
            }
        }
    }

    private fun dbEntryToArchivedWordItem(entry: com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEntry): WordItem {
        val sourceBook = entry.lastWordbookTitle.trim()
        val chName = when {
            sourceBook.isNotBlank() && entry.lastChapterName.isNotBlank() -> "$sourceBook · ${entry.lastChapterName}"
            sourceBook.isNotBlank() -> "历史词书 · $sourceBook"
            entry.lastChapterName.isNotBlank() -> "DB 历史 · ${entry.lastChapterName}"
            else -> "DB 永久学习记录"
        }
        return WordItem(
            id = "db_${entry.text.trim().lowercase()}",
            word = entry.text,
            phonetic = entry.phoneticUs.ifBlank { entry.phoneticUk },
            meaning = entry.meaningZh,
            chapterId = "ch_db_archive",
            chapterName = chName,
            studyStatus = entry.studyStatus.coerceAtLeast(1),
            isFavorite = entry.isFavorite,
            lastStudiedTime = entry.lastStudiedTime,
            errorCount = entry.wordErrorCount,
            ebbinghausStage = entry.ebbinghausStage,
            lastErrorTime = entry.lastErrorTime,
            lastErrorReasons = entry.lastErrorReasons,
            partOfSpeech = entry.pos,
            pos = entry.pos,
            wordErrorCount = entry.wordErrorCount,
            posErrorCount = entry.posErrorCount,
            meaningErrorCount = entry.meaningErrorCount,
            memoryStability = if (entry.memoryStability > 0.0) entry.memoryStability else 1.0,
            dictationTotalCount = entry.dictationTotalCount,
            consecutiveCorrectCount = entry.consecutiveCorrectCount,
            seqCorrectStreak = entry.seqCorrectStreak,
            dailyCorrectDayStreak = entry.dailyCorrectDayStreak,
            lastDailyCorrectDate = entry.lastDailyCorrectDate,
            lastDictationContextMode = entry.lastDictationContextMode,
            isInFinalCheck = entry.isInFinalCheck,
            isInheritedMasteryCheck = entry.isInheritedMasteryCheck,
            lastWrongSpelling = entry.lastWrongSpelling,
            highlightBoldPart = entry.highlightBoldPart,
            lastWrongPos = entry.lastWrongPos,
            lastWrongMeaning = entry.lastWrongMeaning,
            lastErrorExplanation = entry.lastErrorExplanation
        )
    }

    /**
     * 查询今日（当日 00:00 至今）学过/批改过的所有单词与短语（自动合并 DB 永久历史，删书不丢失）
     */
    suspend fun getTodayLearnedWords(wordbookId: String? = null): List<WordItem> = withContext(Dispatchers.IO) {
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val threshold = cal.timeInMillis

        val activeWords = if (!wordbookId.isNullOrBlank()) {
            getWords(wordbookId)
        } else {
            val current = _currentWordbookFlow.value
            val orderedBooks = buildList {
                if (current != null) add(current)
                getAllWordbooks().filter { it.id != current?.id }.forEach { add(it) }
            }
            orderedBooks.flatMap { getWords(it.id) }
        }
        val activeToday = activeWords.filter { it.lastStudiedTime >= threshold }
        if (!wordbookId.isNullOrBlank()) {
            return@withContext activeToday.sortedByDescending { it.lastStudiedTime }
        }

        val seenKeys = activeToday.map { it.word.trim().lowercase() }.toMutableSet()
        val dbArchived = LexiconSqliteEngine.getLearnedEntries(sinceTimestampMs = threshold)
            .filter { seenKeys.add(it.text.trim().lowercase()) }
            .map { dbEntryToArchivedWordItem(it) }

        (activeToday + dbArchived).sortedByDescending { it.lastStudiedTime }
    }

    /**
     * 查询历史以来所有学过/批改过的单词与短语（含现存词书 + 已删词书存在 DB 中的全部记录）
     */
    suspend fun getAllLearnedWords(wordbookId: String? = null): List<WordItem> = withContext(Dispatchers.IO) {
        val activeWords = if (!wordbookId.isNullOrBlank()) {
            getWords(wordbookId)
        } else {
            val current = _currentWordbookFlow.value
            val orderedBooks = buildList {
                if (current != null) add(current)
                getAllWordbooks().filter { it.id != current?.id }.forEach { add(it) }
            }
            orderedBooks.flatMap { getWords(it.id) }
        }
        val activeLearned = activeWords.filter {
            it.studyStatus >= 1 || it.lastStudiedTime > 0L || it.dictationTotalCount > 0 || it.errorCount > 0
        }
        if (!wordbookId.isNullOrBlank()) {
            return@withContext activeLearned.sortedByDescending { it.lastStudiedTime }
        }

        val seenKeys = activeLearned.map { it.word.trim().lowercase() }.toMutableSet()
        val dbArchived = LexiconSqliteEngine.getLearnedEntries(sinceTimestampMs = 0L)
            .filter { seenKeys.add(it.text.trim().lowercase()) }
            .map { dbEntryToArchivedWordItem(it) }

        (activeLearned + dbArchived).sortedByDescending { it.lastStudiedTime }
    }

    suspend fun updateWordMeaning(wordbookId: String, wordId: String, newMeaning: String) = withContext(Dispatchers.IO) {
        var updatedItem: WordItem? = null
        var wbTitle = ""
        mutex.withLock {
            val file = getWordsFile(wordbookId)
            if (!file.exists()) return@withContext
            val words = readWordsFromDiskUnsynced(wordbookId).toMutableList()
            val index = words.indexOfFirst { it.id == wordId }
            if (index != -1) {
                val next = words[index].copy(meaning = newMeaning)
                words[index] = next
                writeWordsToDiskUnsynced(wordbookId, words)
                updatedItem = next
                wbTitle = _wordbooksFlow.value.firstOrNull { it.id == wordbookId }?.title ?: ""
            }
        }
        updatedItem?.let {
            LexiconSqliteEngine.syncWordItemToDb(it, wbTitle, allowStatusOverwrite = true)
        }
    }

    suspend fun updateWordPhonetic(wordbookId: String, wordId: String, newPhonetic: String) = withContext(Dispatchers.IO) {
        val cleanPhone = newPhonetic.trim()
        if (cleanPhone.isBlank()) return@withContext
        var updatedItem: WordItem? = null
        var wbTitle = ""
        mutex.withLock {
            val file = getWordsFile(wordbookId)
            if (!file.exists()) return@withContext
            val words = readWordsFromDiskUnsynced(wordbookId).toMutableList()
            val index = words.indexOfFirst { it.id == wordId }
            if (index != -1) {
                val next = words[index].copy(phonetic = cleanPhone)
                words[index] = next
                writeWordsToDiskUnsynced(wordbookId, words)
                updatedItem = next
                wbTitle = _wordbooksFlow.value.firstOrNull { it.id == wordbookId }?.title ?: ""
            }
        }
        updatedItem?.let {
            LexiconSqliteEngine.syncWordItemToDb(it, wbTitle, allowStatusOverwrite = true)
        }
    }

    /**
     * 听写次数异常校准：
     * 消除此前“播放完毕触发 +1”与“批改导入触发 +1”导致的虚高双倍计数问题。
     */
    suspend fun calibrateDictationTotalCounts(wordbookId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val file = getWordsFile(wordbookId)
            if (!file.exists()) return@withContext
            val words = readWordsFromDiskUnsynced(wordbookId).toMutableList()
            var changed = false
            for (i in words.indices) {
                val w = words[i]
                val wErr = if (w.wordErrorCount > 0) w.wordErrorCount else w.errorCount
                val maxDimErr = maxOf(wErr, w.meaningErrorCount, w.posErrorCount)
                if (w.dictationTotalCount >= 2 && (maxDimErr + w.consecutiveCorrectCount <= 1)) {
                    words[i] = w.copy(dictationTotalCount = 1)
                    changed = true
                }
            }
            if (changed) {
                writeWordsToDiskUnsynced(wordbookId, words)
                updateWordbookProgress(wordbookId, words)
                refreshStats()
            }
        }
    }

    suspend fun getErrorWords(wordbookId: String): List<WordItem> = withContext(Dispatchers.IO) {
        getWords(wordbookId).filter { it.errorCount > 0 }.sortedByDescending { it.errorCount }
    }

    suspend fun getWordsByText(wordbookId: String, wordTexts: List<String>): List<WordItem> = withContext(Dispatchers.IO) {
        val all = getWords(wordbookId)
        val textSet = wordTexts.map { it.trim().lowercase() }.toSet()
        all.filter { textSet.contains(it.word.trim().lowercase()) }
    }

    suspend fun batchUpdateWords(wordbookId: String, updatedWordsList: List<WordItem>) = withContext(Dispatchers.IO) {
        var wbTitle = ""
        mutex.withLock {
            writeWordsToDiskUnsynced(wordbookId, updatedWordsList)
            updateWordbookProgress(wordbookId, updatedWordsList)
            wbTitle = _wordbooksFlow.value.firstOrNull { it.id == wordbookId }?.title ?: ""
            refreshStats()
        }
        if (updatedWordsList.isNotEmpty()) {
            LexiconSqliteEngine.batchSyncWordItemsToDb(updatedWordsList, wbTitle, allowStatusOverwrite = false)
            if (updatedWordsList.all { it.studyStatus == 3 }) {
                autoDeleteIfFullyMastered(wordbookId)
            }
        }
    }

    /**
     * 更新单个词条的双轨学习流状态（整组第1/2关、阅读限时终检、R/W 轨道手动切换），并双向落盘到 JSON 与 SQLite。
     */
    suspend fun updateWordDualTrack(
        wordbookId: String,
        wordId: String,
        transform: (WordItem) -> WordItem
    ): List<WordItem> = withContext(Dispatchers.IO) {
        if (wordbookId.isBlank()) return@withContext emptyList()
        var syncedItem: WordItem? = null
        var becameMastered = false
        var syncedBookTitle = ""
        var updatedList: List<WordItem> = emptyList()

        mutex.withLock {
            val file = getWordsFile(wordbookId)
            if (!file.exists()) return@withContext emptyList()
            val words = readWordsFromDiskUnsynced(wordbookId).toMutableList()
            val idx = words.indexOfFirst { it.id == wordId }
            if (idx != -1) {
                val old = words[idx]
                val updated = transform(old)
                becameMastered = old.studyStatus != 3 && updated.studyStatus == 3
                words[idx] = updated
                writeWordsToDiskUnsynced(wordbookId, words)
                updateWordbookProgress(wordbookId, words)
                syncedItem = updated
                syncedBookTitle = _wordbooksFlow.value.firstOrNull { it.id == wordbookId }?.title ?: ""
            }
            updatedList = words
        }

        val item = syncedItem
        if (item != null) {
            LexiconSqliteEngine.syncWordItemToDb(item, syncedBookTitle, allowStatusOverwrite = true)
            if (becameMastered) {
                MasteredWordsRegistry.markMastered(context, item.word)
                DailyStudyLogRepository.recordLearned(context, 1)
                val masteredTrack = DualTrackQuizEngine.effectiveTrack(item)
                CoroutineScope(Dispatchers.IO).launch {
                    syncMasteredWordAcrossOtherWordbooks(wordbookId, item.word, sourceTrack = masteredTrack)
                    autoDeleteIfFullyMastered(wordbookId)
                }
            }
        }
        updatedList
    }

    /**
     * 取消未完成的阅读/代刷断点时，原子重置半途卡在阶段 1（英译汉已过、汉译英未做）的临时标记，
     * 绝不影响已移交第二天/第三天、已标熟或 W 轨已累积的顺序连对次数。
     */
    suspend fun clearPendingStage1Flags(
        wordbookId: String,
        clearWriteProxy: Boolean,
        clearReadStage1: Boolean
    ): List<WordItem> = withContext(Dispatchers.IO) {
        if (wordbookId.isBlank()) return@withContext emptyList()
        var wbTitle = ""
        var updatedList: List<WordItem> = emptyList()
        val touchedItems = mutableListOf<WordItem>()

        mutex.withLock {
            val file = getWordsFile(wordbookId)
            if (!file.exists()) return@withContext emptyList()
            val words = readWordsFromDiskUnsynced(wordbookId)
            updatedList = words.map { item ->
                val isRead = DualTrackQuizEngine.effectiveTrack(item) == DualTrackQuizEngine.TRACK_READ
                when {
                    clearWriteProxy && !isRead && item.wProxyStage1Done -> {
                        val next = item.copy(wProxyStage1Done = false)
                        touchedItems.add(next)
                        next
                    }
                    clearReadStage1 && isRead &&
                        item.studyStatus != 3 &&
                        !DualTrackQuizEngine.isInReadingDay2OrDay3(item) &&
                        item.stage1Done && !item.stage2Done -> {
                        val next = item.copy(stage1Done = false)
                        touchedItems.add(next)
                        next
                    }
                    else -> item
                }
            }
            if (touchedItems.isNotEmpty()) {
                writeWordsToDiskUnsynced(wordbookId, updatedList)
                updateWordbookProgress(wordbookId, updatedList)
                wbTitle = _wordbooksFlow.value.firstOrNull { it.id == wordbookId }?.title ?: ""
            }
        }

        if (touchedItems.isNotEmpty()) {
            LexiconSqliteEngine.batchSyncWordItemsToDb(touchedItems, wbTitle, allowStatusOverwrite = true)
        }
        updatedList
    }

    /**
     * 阅读代刷 Step 1 整组完成时原子批量写入 wProxyStage1Done = true，
     * 避免中途退出 Step 1 时在磁盘遗留半途僵尸待清标记。
     */
    suspend fun batchMarkWriteProxyStage1Done(
        wordbookId: String,
        passedWordIds: Set<String>,
        targetStreak: Int = 2
    ): List<WordItem> = withContext(Dispatchers.IO) {
        if (wordbookId.isBlank() || passedWordIds.isEmpty()) return@withContext emptyList()
        var wbTitle = ""
        var updatedList: List<WordItem> = emptyList()
        val touchedItems = mutableListOf<WordItem>()
        val now = System.currentTimeMillis()
        mutex.withLock {
            val file = getWordsFile(wordbookId)
            if (!file.exists()) return@withContext emptyList()
            val words = readWordsFromDiskUnsynced(wordbookId)
            updatedList = words.map { w ->
                val eligible = w.id in passedWordIds &&
                    DualTrackQuizEngine.effectiveTrack(w) == DualTrackQuizEngine.TRACK_WRITE &&
                    w.studyStatus < 3 &&
                    !DualTrackQuizEngine.isWriteReadyForFinalCheck(w, targetStreak)
                if (eligible && !w.wProxyStage1Done) {
                    val next = w.copy(
                        wProxyStage1Done = true,
                        studyStatus = maxOf(w.studyStatus, 1),
                        lastStudiedTime = now
                    )
                    touchedItems.add(next)
                    next
                } else {
                    w
                }
            }
            if (touchedItems.isNotEmpty()) {
                writeWordsToDiskUnsynced(wordbookId, updatedList)
                updateWordbookProgress(wordbookId, updatedList)
                wbTitle = _wordbooksFlow.value.firstOrNull { it.id == wordbookId }?.title ?: ""
            }
        }
        if (touchedItems.isNotEmpty()) {
            LexiconSqliteEngine.batchSyncWordItemsToDb(touchedItems, wbTitle, allowStatusOverwrite = true)
        }
        updatedList
    }

    /**
     * 阅读轨 / 阅读代刷 Step 1 整组完成时原子批量写入 R 词的 stage1Done = true（跨书同步），
     * 与 batchMarkWriteProxyStage1Done 保持完全一致的整组原子提交语义，
     * 避免中途退出 Step 1 时在磁盘遗留半途僵尸 stage1Done = true 标记。
     */
    suspend fun batchMarkReadingStage1Done(
        activeWordbookId: String,
        passedReadingWords: List<WordItem>
    ): List<WordItem> = withContext(Dispatchers.IO) {
        val rWords = passedReadingWords.filter {
            DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ &&
                it.word.isNotBlank()
        }
        if (rWords.isEmpty()) return@withContext emptyList()

        val byWordKey = LinkedHashMap<String, WordItem>()
        for (w in rWords) {
            val key = w.word.trim().lowercase(Locale.US)
            if (key.isNotBlank() && !byWordKey.containsKey(key)) {
                byWordKey[key] = w
            }
        }
        val targetKeys = byWordKey.keys
        if (targetKeys.isEmpty()) return@withContext emptyList()

        val now = System.currentTimeMillis()
        var activeWordsSnapshot: List<WordItem> = emptyList()
        val syncedByKey = LinkedHashMap<String, Pair<WordItem, String>>()

        fun markItem(item: WordItem): WordItem {
            return if (item.studyStatus == 3 || DualTrackQuizEngine.isInReadingDay2OrDay3(item)) {
                item.copy(lastStudiedTime = now)
            } else {
                item.copy(
                    stage1Done = true,
                    stage2Done = false,
                    studyStatus = if (item.studyStatus == 0) 1 else item.studyStatus,
                    lastStudiedTime = now
                )
            }
        }

        mutex.withLock {
            val books = _wordbooksFlow.value.ifEmpty { loadWordbooksFromDisk() }.toMutableList()
            val matchedKeys = HashSet<String>()

            for (wb in books) {
                val file = getWordsFile(wb.id)
                if (!file.exists()) continue
                val words = readWordsFromDiskUnsynced(wb.id).toMutableList()
                var bookChanged = false
                for (i in words.indices) {
                    val w = words[i]
                    val key = w.word.trim().lowercase(Locale.US)
                    if (DualTrackQuizEngine.effectiveTrack(w) == DualTrackQuizEngine.TRACK_READ && key in targetKeys) {
                        matchedKeys.add(key)
                        val next = markItem(w)
                        words[i] = next
                        bookChanged = true
                        if (!syncedByKey.containsKey(key) || wb.id == activeWordbookId) {
                            syncedByKey[key] = next to wb.title
                        }
                    }
                }
                if (bookChanged) {
                    writeWordsToDiskUnsynced(wb.id, words)
                    updateWordbookProgress(wb.id, words)
                }
                if (wb.id == activeWordbookId) {
                    activeWordsSnapshot = words
                }
            }

            val unmatchedKeys = targetKeys - matchedKeys
            if (unmatchedKeys.isNotEmpty()) {
                val archiveWords = readWordsFromDiskUnsynced(LEARNED_ARCHIVE_WORDBOOK_ID).toMutableList()
                for (key in unmatchedKeys) {
                    val src = byWordKey[key] ?: continue
                    val updated = markItem(src).copy(
                        id = UUID.randomUUID().toString(),
                        chapterId = "ch_arch_global_sync",
                        chapterName = src.chapterName.ifBlank { "永久词库记录" },
                        trackType = DualTrackQuizEngine.TRACK_READ
                    )
                    syncedByKey[key] = updated to LEARNED_ARCHIVE_WORDBOOK_TITLE
                    val archIdx = archiveWords.indexOfFirst { it.word.trim().lowercase(Locale.US) == key }
                    if (archIdx >= 0) {
                        archiveWords[archIdx] = updated
                    } else {
                        archiveWords.add(0, updated)
                    }
                }
                writeWordsToDiskUnsynced(LEARNED_ARCHIVE_WORDBOOK_ID, archiveWords)
                val archChapters = archiveWords
                    .groupBy { it.chapterId.ifBlank { "ch_arch_default" } }
                    .map { (cid, items) ->
                        ChapterInfo(
                            id = cid,
                            name = items.firstOrNull()?.chapterName?.ifBlank { "已学归档" } ?: "已学归档",
                            wordCount = items.size
                        )
                    }
                val masteredCount = archiveWords.count { it.studyStatus == 3 }
                val idx = books.indexOfFirst { it.id == LEARNED_ARCHIVE_WORDBOOK_ID }
                if (idx >= 0) {
                    books[idx] = books[idx].copy(totalWords = archiveWords.size, learnedWords = masteredCount, chapters = archChapters)
                } else {
                    books.add(
                        Wordbook(
                            id = LEARNED_ARCHIVE_WORDBOOK_ID,
                            title = LEARNED_ARCHIVE_WORDBOOK_TITLE,
                            subtitle = "删书保留的已学与待终检词条",
                            totalWords = archiveWords.size,
                            learnedWords = masteredCount,
                            chapters = archChapters,
                            isCurrent = books.isEmpty()
                        )
                    )
                }
                persistWordbooksToDisk(books)
                _wordbooksFlow.value = books
                if (activeWordbookId == LEARNED_ARCHIVE_WORDBOOK_ID) {
                    activeWordsSnapshot = archiveWords
                }
            }

            val demotedList = readGlobalDemotedUnsynced()
            var demotedChanged = false
            for (i in demotedList.indices.reversed()) {
                val item = demotedList[i]
                val key = item.word.trim().lowercase(Locale.US)
                if (key in targetKeys) {
                    val updatedDemoted = markItem(item)
                    val clearedOut = updatedDemoted.studyStatus == 3 || DualTrackQuizEngine.isInReadingDay2OrDay3(updatedDemoted)
                    if (clearedOut) {
                        demotedList.removeAt(i)
                    } else {
                        demotedList[i] = updatedDemoted
                    }
                    demotedChanged = true
                    if (!syncedByKey.containsKey(key)) {
                        syncedByKey[key] = updatedDemoted to "终检打回全局池"
                    }
                }
            }
            if (demotedChanged) {
                writeGlobalDemotedUnsynced(demotedList)
            }

            if (activeWordsSnapshot.isEmpty() && activeWordbookId.isNotBlank()) {
                activeWordsSnapshot = readWordsFromDiskUnsynced(activeWordbookId)
            }
        }

        if (syncedByKey.isNotEmpty()) {
            val groupedByBook = syncedByKey.values.groupBy({ it.second }, { it.first })
            groupedByBook.forEach { (wbTitle, items) ->
                LexiconSqliteEngine.batchSyncWordItemsToDb(items, wbTitle, allowStatusOverwrite = true)
            }
        }
        activeWordsSnapshot
    }

    /**
     * 一键清除指定词书所有残留的阅读代刷「待清汉译英」标记（清理历史僵尸提示）。
     * @return Pair(本次清理的词条数量, 更新后的最新词表)
     */
    suspend fun clearWriteProxyStage1Pending(
        wordbookId: String
    ): Pair<Int, List<WordItem>> = withContext(Dispatchers.IO) {
        if (wordbookId.isBlank()) return@withContext (0 to emptyList())
        var wbTitle = ""
        var updatedList: List<WordItem> = emptyList()
        val touchedItems = mutableListOf<WordItem>()
        mutex.withLock {
            val file = getWordsFile(wordbookId)
            if (!file.exists()) return@withContext (0 to emptyList())
            val words = readWordsFromDiskUnsynced(wordbookId)
            updatedList = words.map { w ->
                if (w.wProxyStage1Done) {
                    val next = w.copy(wProxyStage1Done = false)
                    touchedItems.add(next)
                    next
                } else {
                    w
                }
            }
            if (touchedItems.isNotEmpty()) {
                writeWordsToDiskUnsynced(wordbookId, updatedList)
                updateWordbookProgress(wordbookId, updatedList)
                wbTitle = _wordbooksFlow.value.firstOrNull { it.id == wordbookId }?.title ?: ""
            }
        }
        if (touchedItems.isNotEmpty()) {
            LexiconSqliteEngine.batchSyncWordItemsToDb(touchedItems, wbTitle, allowStatusOverwrite = true)
        }
        touchedItems.size to updatedList
    }

    /**
     * 全应用跨书同步更新指定 R 轨词条状态（按英文词条小写同步全部现存词书与归档库 + SQLite 永久库）。
     * 返回当前激活词书的最新词表。
     */
    suspend fun syncGlobalReadingWordUpdate(
        activeWordbookId: String,
        targetWord: WordItem,
        transform: (WordItem) -> WordItem
    ): List<WordItem> = withContext(Dispatchers.IO) {
        val targetKey = targetWord.word.trim().lowercase(Locale.US)
        if (targetKey.isBlank()) return@withContext emptyList()

        var activeWordsSnapshot: List<WordItem> = emptyList()
        var syncedItem: WordItem? = null
        var syncedBookTitle = ""
        var becameMastered = false
        val cleanedNonActiveBookIds = mutableListOf<String>()

        mutex.withLock {
            val books = _wordbooksFlow.value.ifEmpty { loadWordbooksFromDisk() }.toMutableList()
            var matchedAnyBook = false

            for (wb in books) {
                val file = getWordsFile(wb.id)
                if (!file.exists()) continue
                val words = readWordsFromDiskUnsynced(wb.id).toMutableList()
                var bookChanged = false
                var removedFromNonActive = false
                val isNonActiveUserBook = activeWordbookId.isNotBlank() &&
                    wb.id != activeWordbookId &&
                    wb.id != LEARNED_ARCHIVE_WORDBOOK_ID

                var i = words.lastIndex
                while (i >= 0) {
                    val w = words[i]
                    if (DualTrackQuizEngine.effectiveTrack(w) == DualTrackQuizEngine.TRACK_READ &&
                        w.word.trim().lowercase(Locale.US) == targetKey
                    ) {
                        val next = transform(w)
                        val isResettingDay2Or3 = DualTrackQuizEngine.isInReadingDay2OrDay3(w) &&
                            !next.stage1Done && !next.stage2Done && next.studyStatus != 3

                        when {
                            // 绝不把其他词书里已经标熟的词降级回未标熟，防止旧词书反复触发转移
                            isNonActiveUserBook && w.studyStatus == 3 -> Unit
                            // 非当前激活词书中的 Day 2/3 词条答错：直接移出旧书，绝不打回旧词书变成待转移词
                            isNonActiveUserBook && isResettingDay2Or3 -> {
                                matchedAnyBook = true
                                words.removeAt(i)
                                bookChanged = true
                                removedFromNonActive = true
                            }
                            else -> {
                                matchedAnyBook = true
                                if (w.studyStatus != 3 && next.studyStatus == 3) {
                                    becameMastered = true
                                }
                                words[i] = next
                                bookChanged = true
                                if (syncedItem == null || wb.id == activeWordbookId) {
                                    syncedItem = next
                                    syncedBookTitle = wb.title
                                }
                            }
                        }
                    }
                    i--
                }
                if (bookChanged) {
                    writeWordsToDiskUnsynced(wb.id, words)
                    if (removedFromNonActive) {
                        val keptChapterIds = words.map { it.chapterId }.toSet()
                        val keptChapterNames = words.map { it.chapterName.trim() }.toSet()
                        val bIdx = books.indexOfFirst { it.id == wb.id }
                        if (bIdx >= 0) {
                            val oldBook = books[bIdx]
                            books[bIdx] = oldBook.copy(
                                chapters = oldBook.chapters.filter {
                                    it.id in keptChapterIds || it.name.trim() in keptChapterNames
                                }
                            )
                            _wordbooksFlow.value = books.toList()
                        }
                        cleanedNonActiveBookIds.add(wb.id)
                    }
                    updateWordbookProgress(wb.id, words)
                }
                if (wb.id == activeWordbookId) {
                    activeWordsSnapshot = words
                }
            }

            if (!matchedAnyBook) {
                val updated = transform(targetWord).copy(
                    id = UUID.randomUUID().toString(),
                    chapterId = "ch_arch_global_sync",
                    chapterName = targetWord.chapterName.ifBlank { "永久词库记录" },
                    trackType = DualTrackQuizEngine.TRACK_READ
                )
                if (targetWord.studyStatus != 3 && updated.studyStatus == 3) {
                    becameMastered = true
                }
                syncedItem = updated
                syncedBookTitle = LEARNED_ARCHIVE_WORDBOOK_TITLE

                val archiveWords = readWordsFromDiskUnsynced(LEARNED_ARCHIVE_WORDBOOK_ID).toMutableList()
                val archIdx = archiveWords.indexOfFirst { it.word.trim().lowercase(Locale.US) == targetKey }
                if (archIdx >= 0) {
                    archiveWords[archIdx] = updated
                } else {
                    archiveWords.add(0, updated)
                }
                writeWordsToDiskUnsynced(LEARNED_ARCHIVE_WORDBOOK_ID, archiveWords)
                val archChapters = archiveWords
                    .groupBy { it.chapterId.ifBlank { "ch_arch_default" } }
                    .map { (cid, items) ->
                        ChapterInfo(
                            id = cid,
                            name = items.firstOrNull()?.chapterName?.ifBlank { "已学归档" } ?: "已学归档",
                            wordCount = items.size
                        )
                    }
                val masteredCount = archiveWords.count { it.studyStatus == 3 }
                val idx = books.indexOfFirst { it.id == LEARNED_ARCHIVE_WORDBOOK_ID }
                if (idx >= 0) {
                    books[idx] = books[idx].copy(totalWords = archiveWords.size, learnedWords = masteredCount, chapters = archChapters)
                } else {
                    books.add(
                        Wordbook(
                            id = LEARNED_ARCHIVE_WORDBOOK_ID,
                            title = LEARNED_ARCHIVE_WORDBOOK_TITLE,
                            subtitle = "删书保留的已学与待终检词条",
                            totalWords = archiveWords.size,
                            learnedWords = masteredCount,
                            chapters = archChapters,
                            isCurrent = books.isEmpty()
                        )
                    )
                }
                persistWordbooksToDisk(books)
                _wordbooksFlow.value = books
            }

            // 同步更新全局独立打回池：一旦通关进入 Day 2/3 或已标熟，立刻移出；桶空则该打回单元自动销毁
            val demotedList = readGlobalDemotedUnsynced()
            val dIdx = demotedList.indexOfFirst { it.word.trim().lowercase(Locale.US) == targetKey }
            if (dIdx >= 0) {
                val updatedDemoted = transform(demotedList[dIdx])
                val clearedOut = updatedDemoted.studyStatus == 3 || DualTrackQuizEngine.isInReadingDay2OrDay3(updatedDemoted)
                if (clearedOut) {
                    demotedList.removeAt(dIdx)
                } else {
                    demotedList[dIdx] = updatedDemoted
                }
                writeGlobalDemotedUnsynced(demotedList)
                if (syncedItem == null) {
                    syncedItem = updatedDemoted
                    syncedBookTitle = "终检打回全局池"
                }
            }

            if (activeWordsSnapshot.isEmpty() && activeWordbookId.isNotBlank()) {
                activeWordsSnapshot = readWordsFromDiskUnsynced(activeWordbookId)
            }
        }

        val item = syncedItem
        if (item != null) {
            LexiconSqliteEngine.syncWordItemToDb(item, syncedBookTitle, allowStatusOverwrite = true)
            if (becameMastered) {
                MasteredWordsRegistry.markMastered(context, item.word)
                DailyStudyLogRepository.recordLearned(context, 1)
                // 同步推进其他词书与同书跨轨词条：W 轨未学词直入【熟词终检】，R 轨未学词进【阅读终检 Day 3】
                syncMasteredWordAcrossOtherWordbooks(
                    excludeWordbookId = activeWordbookId,
                    wordText = item.word,
                    sourceTrack = DualTrackQuizEngine.TRACK_READ
                )
                if (activeWordbookId.isNotBlank()) {
                    activeWordsSnapshot = mutex.withLock { readWordsFromDiskUnsynced(activeWordbookId) }
                }
                val booksSnapshot = _wordbooksFlow.value.map { it.id }
                CoroutineScope(Dispatchers.IO).launch {
                    for (bid in booksSnapshot) {
                        if (bid != LEARNED_ARCHIVE_WORDBOOK_ID) {
                            autoDeleteIfFullyMastered(bid)
                        }
                    }
                }
            }
        }
        if (cleanedNonActiveBookIds.isNotEmpty()) {
            _transferStatsVersionFlow.value = _transferStatsVersionFlow.value + 1L
            CoroutineScope(Dispatchers.IO).launch {
                for (bid in cleanedNonActiveBookIds) {
                    autoDeleteIfFullyMastered(bid, preferredNextBookId = activeWordbookId.ifBlank { null })
                }
            }
        }
        activeWordsSnapshot
    }

    private fun readGlobalDemotedUnsynced(): MutableList<WordItem> {
        if (!globalDemotedFile.exists()) return mutableListOf()
        return runCatching {
            val type = object : TypeToken<List<WordItem>>() {}.type
            gson.fromJson<List<WordItem>>(globalDemotedFile.readText(), type)?.toMutableList() ?: mutableListOf()
        }.getOrDefault(mutableListOf())
    }

    private fun writeGlobalDemotedUnsynced(list: List<WordItem>) {
        // 严格只保留尚未清空的待重学词；清空完自动归零，空桶自动销毁
        val activeOnly = list.filter {
            it.studyStatus != 3 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it)
        }
        globalDemotedFile.writeText(gson.toJson(activeOnly))
        _globalDemotedWordsFlow.value = activeOnly
        syncDemotedBucketPeaksLocked(activeOnly)
    }

    suspend fun getGlobalDemotedWords(): List<WordItem> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val list = readGlobalDemotedUnsynced().filter {
                it.studyStatus != 3 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it)
            }
            _globalDemotedWordsFlow.value = list
            syncDemotedBucketPeaksLocked(list)
            list
        }
    }

    fun buildGlobalDemotedChapters(demotedWords: List<WordItem>): List<ChapterInfo> {
        return demotedWords
            .filter { it.studyStatus != 3 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it) }
            .groupBy { it.chapterId }
            .mapNotNull { (cid, list) ->
                val bIdx = parseDemotedUnitIndex(cid) ?: return@mapNotNull null
                if (list.isEmpty()) return@mapNotNull null
                bIdx to ChapterInfo(
                    id = cid,
                    name = demotedUnitNameFor(bIdx),
                    wordCount = list.size,
                    learnedCount = 0
                )
            }
            .sortedByDescending { it.first } // 严格按 0, -1, -2, -3 顺序置顶
            .map { it.second }
    }

    /**
     * 持有 mutex 时对全局打回池执行严格顺序紧缩重排：
     * 第 0~24 词 -> 第0单元(满25)，第 25~49 词 -> 第-1单元(满25)，第 50~74 词 -> 第-2单元...
     */
    private fun compactGlobalDemotedPoolLocked(rawList: List<WordItem>): List<WordItem> {
        val activeMap = LinkedHashMap<String, WordItem>()
        val ordered = rawList
            .filter { it.studyStatus != 3 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it) }
            .sortedWith(
                compareByDescending<WordItem> { parseDemotedUnitIndex(it.chapterId) ?: Int.MIN_VALUE }
                    .thenBy { it.lastErrorTime }
            )
        for (w in ordered) {
            val key = w.word.trim().lowercase(Locale.US)
            if (key.isNotBlank() && !activeMap.containsKey(key)) {
                activeMap[key] = w
            }
        }
        val repacked = activeMap.values.mapIndexed { idx, w ->
            val bucketIndex = -(idx / DEMOTED_UNIT_MAX_SIZE) // 0, -1, -2...
            w.copy(
                chapterId = demotedUnitIdFor(bucketIndex),
                chapterName = demotedUnitNameFor(bucketIndex),
                trackType = DualTrackQuizEngine.TRACK_READ
            )
        }
        writeGlobalDemotedUnsynced(repacked)
        return repacked
    }

    /**
     * 启动时一次性迁移旧词书内历史打回脏数据至全局独立打回池，并按 0->-1->-2 严格顺序填满 25 词：
     * - 仍待处理的旧打回词迁入全局池并从原书打回壳移除；
     * - 已进入 Day 2/3 或已标熟的旧打回词脱壳还原为常规/归档章节，不再顶着「第-5单元 · 终检打回」；
     * - 清理所有旧词书中的空打回章节。
     */
    suspend fun rebalanceAllOversizedDemotedUnits() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val books = _wordbooksFlow.value.ifEmpty { loadWordbooksFromDisk() }.toMutableList()
            val collectedGlobal = readGlobalDemotedUnsynced()
            var migratedAny = false
            var booksDirty = false

            for (bi in books.indices) {
                val wb = books[bi]
                val file = getWordsFile(wb.id)
                if (!file.exists()) continue
                val words = readWordsFromDiskUnsynced(wb.id)
                val hasDemotedWord = words.any { isDemotedUnitId(it.chapterId) }
                val hasDemotedChapter = wb.chapters.any { isDemotedUnitId(it.id) }
                if (!hasDemotedWord && !hasDemotedChapter) continue

                val normalChapters = wb.chapters.filterNot { isDemotedUnitId(it.id) }
                val fallbackChapterId = normalChapters.firstOrNull()?.id ?: "ch_arch_global_sync"
                val fallbackChapterName = normalChapters.firstOrNull()?.name?.ifBlank { "常规章节" } ?: "已学归档"

                val cleanedWords = mutableListOf<WordItem>()
                var wordsChanged = false
                for (w in words) {
                    if (isDemotedUnitId(w.chapterId)) {
                        wordsChanged = true
                        val isCleared = w.studyStatus == 3 || DualTrackQuizEngine.isInReadingDay2OrDay3(w)
                        if (isCleared) {
                            // 已冻结/已标熟：脱掉打回壳留在原书正常参与 Day 2/3 终检或归档
                            cleanedWords.add(
                                w.copy(
                                    chapterId = fallbackChapterId,
                                    chapterName = fallbackChapterName
                                )
                            )
                        } else {
                            // 仍待重学：迁入全局独立打回池
                            collectedGlobal.add(w)
                            migratedAny = true
                        }
                    } else {
                        cleanedWords.add(w)
                    }
                }

                if (wordsChanged) {
                    // 清理可能产生的重复词（保留进度最新的副本）
                    writeWordsToDiskUnsynced(wb.id, cleanedWords)
                }
                if (hasDemotedChapter || wordsChanged) {
                    val byId = cleanedWords.groupBy { it.chapterId }
                    val updatedChapters = normalChapters.map { ch ->
                        val chWords = byId[ch.id].orEmpty()
                        ch.copy(
                            wordCount = if (chWords.isNotEmpty()) chWords.size else ch.wordCount,
                            learnedCount = chWords.count { it.studyStatus >= 1 }
                        )
                    }
                    books[bi] = wb.copy(
                        chapters = updatedChapters,
                        totalWords = cleanedWords.size,
                        learnedWords = cleanedWords.count { it.studyStatus == 3 }
                    )
                    booksDirty = true
                }
            }

            if (booksDirty) {
                persistWordbooksToDisk(books)
                _wordbooksFlow.value = books
                val curId = _currentWordbookFlow.value?.id
                if (curId != null) {
                    books.firstOrNull { it.id == curId }?.let { _currentWordbookFlow.value = it }
                }
            }

            // 检查现有全局池是否存在超标/空洞/已清空词，必要时严格顺序重排 0 -> -1 -> -2...
            val activeOnly = collectedGlobal.filter {
                it.studyStatus != 3 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it)
            }
            val bucketCounts = activeOnly
                .mapNotNull { parseDemotedUnitIndex(it.chapterId) }
                .groupingBy { it }
                .eachCount()
            val expectedBuckets = if (activeOnly.isEmpty()) 0 else ((activeOnly.size - 1) / DEMOTED_UNIT_MAX_SIZE) + 1
            val hasGapOrOverflow = bucketCounts.any { (bIdx, cnt) ->
                cnt > DEMOTED_UNIT_MAX_SIZE || bIdx <= -expectedBuckets || bIdx > 0
            }
            if (migratedAny || activeOnly.size != collectedGlobal.size || hasGapOrOverflow) {
                compactGlobalDemotedPoolLocked(activeOnly)
            } else {
                _globalDemotedWordsFlow.value = activeOnly
                syncDemotedBucketPeaksLocked(activeOnly)
            }
        }
    }

    /**
     * 「第二天 / 第三天」失败打回进入跨词书全局独立打回池（严格 0 满 25 -> -1 满 25 -> -2 满 25）：
     * 1. 全库清零所有词书（含归档库）中该词的 Day 2/3 待检态，彻底杜绝跨书幽灵残留；
     * 2. 不再把打回词硬塞入某本特定词书，统一写入全局打回池 global_demoted_reading_words.json；
     * 3. 严格按 bucket = 0, -1, -2... 从头查找首个待处理词数 < 25 的桶，绝不均分留空；
     * 4. 同步写入 SQLite 永久库，并更新当前激活词书快照返回。
     */
    suspend fun demoteGlobalReadingWordToUnitZero(
        activeWordbookId: String,
        targetWord: WordItem,
        nowMs: Long = System.currentTimeMillis()
    ): List<WordItem> = withContext(Dispatchers.IO) {
        val targetKey = targetWord.word.trim().lowercase(Locale.US)
        if (targetKey.isBlank()) return@withContext emptyList()
        val effectiveActiveId = activeWordbookId.ifBlank { _currentWordbookFlow.value?.id.orEmpty() }

        var activeWordsSnapshot: List<WordItem> = emptyList()
        var demotedItem: WordItem? = null
        var activeBookTitle = ""
        var landedChapterId = UNIT_ZERO_DEMOTED_ID
        val cleanedNonActiveBookIds = mutableListOf<String>()

        mutex.withLock {
            val books = _wordbooksFlow.value.ifEmpty { loadWordbooksFromDisk() }.toMutableList()

            // 1. 清理所有词书中该词的 Day 2/3 待检态：
            //    - 当前激活词书：重置未标熟 R 词进度（绝不降级已标熟词）；
            //    - 其他非激活旧词书：绝不把已标熟词改回未标熟，且直接移出残留的未标熟 Day 2/3 词条（词条已归入全局打回池，绝不回流旧词书导致重复转移）。
            for (wb in books) {
                if (wb.id == effectiveActiveId) {
                    activeBookTitle = wb.title
                }
                val file = getWordsFile(wb.id)
                if (!file.exists()) continue
                val words = readWordsFromDiskUnsynced(wb.id).toMutableList()
                var changed = false
                var removedFromNonActive = false
                val isNonActiveUserBook = effectiveActiveId.isNotBlank() &&
                    wb.id != effectiveActiveId &&
                    wb.id != LEARNED_ARCHIVE_WORDBOOK_ID

                var i = words.lastIndex
                while (i >= 0) {
                    val w = words[i]
                    if (DualTrackQuizEngine.effectiveTrack(w) == DualTrackQuizEngine.TRACK_READ &&
                        w.word.trim().lowercase(Locale.US) == targetKey
                    ) {
                        when {
                            // 绝不反悔已标熟词，避免旧书已标熟记录被重新打回
                            w.studyStatus == 3 -> Unit
                            // 非当前词书（如已转移过的原词书）中残留的未标熟 Day 2/3 词：直接清出旧书，杜绝“假转移”回弹
                            isNonActiveUserBook && DualTrackQuizEngine.isInReadingDay2OrDay3(w) -> {
                                words.removeAt(i)
                                changed = true
                                removedFromNonActive = true
                            }
                            // 归档库中未标熟的 Day 2/3 幽灵壳：直接清出，由全局打回池接管
                            wb.id == LEARNED_ARCHIVE_WORDBOOK_ID && DualTrackQuizEngine.isInReadingDay2OrDay3(w) -> {
                                words.removeAt(i)
                                changed = true
                            }
                            // 当前激活词书：原地清零 Day 2/3 进度并记错
                            wb.id == effectiveActiveId -> {
                                words[i] = w.copy(
                                    stage1Done = false,
                                    stage2Done = false,
                                    finalStreak = 0,
                                    unlockAt = 0L,
                                    hadMistake = true,
                                    studyStatus = maxOf(w.studyStatus, 1),
                                    errorCount = maxOf(w.errorCount, targetWord.errorCount) + 1,
                                    wordErrorCount = maxOf(w.wordErrorCount, targetWord.wordErrorCount) + 1,
                                    lastErrorTime = nowMs,
                                    lastStudiedTime = nowMs
                                )
                                changed = true
                            }
                        }
                    }
                    i--
                }
                if (changed) {
                    writeWordsToDiskUnsynced(wb.id, words)
                    if (removedFromNonActive) {
                        val keptChapterIds = words.map { it.chapterId }.toSet()
                        val keptChapterNames = words.map { it.chapterName.trim() }.toSet()
                        val bIdx = books.indexOfFirst { it.id == wb.id }
                        if (bIdx >= 0) {
                            val oldBook = books[bIdx]
                            books[bIdx] = oldBook.copy(
                                chapters = oldBook.chapters.filter {
                                    it.id in keptChapterIds || it.name.trim() in keptChapterNames
                                }
                            )
                            _wordbooksFlow.value = books.toList()
                        }
                        cleanedNonActiveBookIds.add(wb.id)
                    }
                    updateWordbookProgress(wb.id, words)
                }
                if (wb.id == effectiveActiveId) {
                    activeWordsSnapshot = words
                }
            }

            // 2. 写入全局独立打回池：只统计未清空的待重学词，严格从 0 填满 25 再开 -1
            val globalDemoted = readGlobalDemotedUnsynced()
                .filter { it.studyStatus != 3 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it) }
                .toMutableList()

            val existingIdx = globalDemoted.indexOfFirst { it.word.trim().lowercase(Locale.US) == targetKey }
            val existingWord = if (existingIdx >= 0) globalDemoted[existingIdx] else null
            val existingBucketIdx = parseDemotedUnitIndex(existingWord?.chapterId)

            val countsByBucket = globalDemoted
                .mapNotNull { w -> parseDemotedUnitIndex(w.chapterId)?.let { it to w } }
                .groupBy({ it.first }, { it.second })
                .mapValues { it.value.size }

            val targetBucketIndex: Int = when {
                existingBucketIdx != null && (countsByBucket[existingBucketIdx] ?: 0) <= DEMOTED_UNIT_MAX_SIZE ->
                    existingBucketIdx
                else -> {
                    var candidate = 0
                    while ((countsByBucket[candidate] ?: 0) >= DEMOTED_UNIT_MAX_SIZE) {
                        candidate -= 1
                    }
                    candidate
                }
            }
            val targetChapterId = demotedUnitIdFor(targetBucketIndex)
            val targetChapterName = demotedUnitNameFor(targetBucketIndex)
            landedChapterId = targetChapterId

            val demotedRecord = if (existingIdx >= 0) {
                val old = globalDemoted.removeAt(existingIdx)
                old.copy(
                    phonetic = old.phonetic.ifBlank { targetWord.phonetic },
                    pos = old.pos.ifBlank { targetWord.pos },
                    partOfSpeech = old.partOfSpeech.ifBlank { targetWord.partOfSpeech },
                    meaning = old.meaning.ifBlank { targetWord.meaning },
                    chapterId = targetChapterId,
                    chapterName = targetChapterName,
                    trackType = DualTrackQuizEngine.TRACK_READ,
                    stage1Done = false,
                    stage2Done = false,
                    finalStreak = 0,
                    unlockAt = 0L,
                    hadMistake = true,
                    studyStatus = 1,
                    errorCount = maxOf(old.errorCount, targetWord.errorCount) + 1,
                    wordErrorCount = maxOf(old.wordErrorCount, targetWord.wordErrorCount) + 1,
                    lastErrorTime = nowMs,
                    lastStudiedTime = nowMs
                )
            } else {
                targetWord.copy(
                    id = UUID.randomUUID().toString(),
                    chapterId = targetChapterId,
                    chapterName = targetChapterName,
                    trackType = DualTrackQuizEngine.TRACK_READ,
                    stage1Done = false,
                    stage2Done = false,
                    finalStreak = 0,
                    unlockAt = 0L,
                    hadMistake = true,
                    studyStatus = 1,
                    errorCount = targetWord.errorCount + 1,
                    wordErrorCount = targetWord.wordErrorCount + 1,
                    lastErrorTime = nowMs,
                    lastStudiedTime = nowMs
                )
            }
            globalDemoted.add(0, demotedRecord)
            demotedItem = demotedRecord
            writeGlobalDemotedUnsynced(globalDemoted)
        }

        // 3. 若用户当前在阅读轨勾选了局部单元，自动追加目标打回桶，确保切回在学词书立刻可见
        if (effectiveActiveId.isNotBlank()) {
            val filterKey = "${effectiveActiveId}_${DualTrackQuizEngine.TRACK_READ}"
            val savedFilter = WordListFilterStateStore.getFilterState(context, filterKey)
            if (savedFilter.selectedChapterIds.isNotEmpty() && landedChapterId !in savedFilter.selectedChapterIds) {
                WordListFilterStateStore.saveFilterState(
                    context,
                    filterKey,
                    savedFilter.copy(selectedChapterIds = savedFilter.selectedChapterIds + landedChapterId)
                )
            }
        }

        demotedItem?.let {
            LexiconSqliteEngine.syncWordItemToDb(it, activeBookTitle.ifBlank { "终检打回全局池" }, allowStatusOverwrite = true)
        }
        if (cleanedNonActiveBookIds.isNotEmpty()) {
            _transferStatsVersionFlow.value = _transferStatsVersionFlow.value + 1L
            CoroutineScope(Dispatchers.IO).launch {
                for (bid in cleanedNonActiveBookIds) {
                    autoDeleteIfFullyMastered(bid, preferredNextBookId = effectiveActiveId.ifBlank { null })
                }
            }
        }
        activeWordsSnapshot
    }

    /**
     * 对词书或指定单元内的未标熟单词批量执行离线 R/W 自动分轨（短语固定为 WRITE，错过的词保留为 WRITE）。
     */
    suspend fun autoClassifyWordbookTracks(
        wordbookId: String,
        chapterIds: Set<String> = emptySet()
    ): List<WordItem> = withContext(Dispatchers.IO) {
        if (wordbookId.isBlank()) return@withContext emptyList()
        var wbTitle = ""
        var updatedList: List<WordItem> = emptyList()
        val touchedItems = mutableListOf<WordItem>()

        mutex.withLock {
            val file = getWordsFile(wordbookId)
            if (!file.exists()) return@withContext emptyList()
            val words = readWordsFromDiskUnsynced(wordbookId)
            updatedList = words.map { item ->
                val matchesChapter = chapterIds.isEmpty() || chapterIds.contains(item.chapterId)
                if (!matchesChapter || item.studyStatus == 3) {
                    item
                } else {
                    val resolvedTrack = when {
                        item.word.trim().contains(" ") -> DualTrackQuizEngine.TRACK_WRITE
                        item.hadMistake -> DualTrackQuizEngine.TRACK_WRITE
                        else -> DualTrackQuizEngine.classifyTrackOffline(item.word)
                    }
                    if (resolvedTrack != item.trackType) {
                        val next = item.copy(trackType = resolvedTrack)
                        touchedItems.add(next)
                        next
                    } else {
                        item
                    }
                }
            }
            if (touchedItems.isNotEmpty()) {
                writeWordsToDiskUnsynced(wordbookId, updatedList)
                updateWordbookProgress(wordbookId, updatedList)
                wbTitle = _wordbooksFlow.value.firstOrNull { it.id == wordbookId }?.title ?: ""
            }
        }
        if (touchedItems.isNotEmpty()) {
            LexiconSqliteEngine.batchSyncWordItemsToDb(touchedItems, wbTitle, allowStatusOverwrite = true)
        }
        updatedList
    }

    private fun updateWordbookProgress(wordbookId: String, words: List<WordItem>) {
        val learnedCount = words.count { it.studyStatus >= 1 }
        val chapterStats = words.groupBy { it.chapterId.ifBlank { "ch_default" } }.mapValues { (_, list) ->
            Pair(list.size, list.count { it.studyStatus >= 1 })
        }

        val allWordbooks = _wordbooksFlow.value.toMutableList()
        val wbIndex = allWordbooks.indexOfFirst { it.id == wordbookId }
        if (wbIndex != -1) {
            val oldWb = allWordbooks[wbIndex]
            val safeChapters = oldWb.chapters ?: emptyList()
            val mergedChapters = mutableListOf<ChapterInfo>()
            val seenIds = mutableSetOf<String>()

            // 1. 保留并更新已有章节统计
            for (ch in safeChapters) {
                if (ch.id.isNotBlank() && seenIds.add(ch.id)) {
                    val stats = chapterStats[ch.id]
                    mergedChapters.add(
                        ch.copy(
                            wordCount = stats?.first ?: 0,
                            learnedCount = stats?.second ?: 0
                        )
                    )
                }
            }

            // 2. 自动发现并追加词条中新增的章节（确保增量更新后 3/4/5 等新单元立刻写入词书目录）
            for (w in words) {
                val cid = w.chapterId.ifBlank { "ch_default" }
                if (seenIds.add(cid)) {
                    val stats = chapterStats[cid]
                    val cname = w.chapterName.ifBlank { "Chapter ${mergedChapters.size + 1}" }
                    mergedChapters.add(
                        ChapterInfo(
                            id = cid,
                            name = cname,
                            wordCount = stats?.first ?: 0,
                            learnedCount = stats?.second ?: 0
                        )
                    )
                }
            }

            val updatedWb = oldWb.copy(
                chapters = mergedChapters,
                subtitle = "${mergedChapters.size} 个章节 · 共 ${words.size} 词",
                learnedWords = learnedCount,
                totalWords = words.size
            )
            allWordbooks[wbIndex] = updatedWb
            persistWordbooksToDisk(allWordbooks)
            _wordbooksFlow.value = allWordbooks
            if (_currentWordbookFlow.value?.id == wordbookId) {
                _currentWordbookFlow.value = updatedWb
            }
            refreshStats()
        }
    }

    suspend fun setCurrentWordbook(wordbookId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val all = _wordbooksFlow.value.map {
                it.copy(isCurrent = (it.id == wordbookId))
            }
            persistWordbooksToDisk(all)
            _wordbooksFlow.value = all
            _currentWordbookFlow.value = all.firstOrNull { it.id == wordbookId }
            refreshStats()
        }
    }

    suspend fun importWordbookFromStream(
        title: String,
        inputStream: InputStream,
        coverFilePath: String?
    ): Wordbook = withContext(Dispatchers.IO) {
        val result = TxtWordbookParser.parse(title, inputStream, coverFilePath)
        finalizeImportedWordbook(result)
    }

    suspend fun importWordbookFromText(
        title: String,
        text: String,
        coverFilePath: String?
    ): Wordbook = withContext(Dispatchers.IO) {
        val result = TxtWordbookParser.parseText(title, text, coverFilePath)
        finalizeImportedWordbook(result)
    }

    private suspend fun finalizeImportedWordbook(result: com.k2fsa.sherpa.onnx.dictation.parser.ParsedWordbookResult): Wordbook {
        require(result.words.isNotEmpty()) {
            "未解析到任何有效词条，请检查文本格式（如：单词|词性 释义）与文件编码"
        }
        LexiconSqliteEngine.initialize(context)
        val processedWords = result.words.map {
            com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer.normalizeWordItem(
                integrateWordWithDb(it),
                dbLookupFallback = true
            )
        }
        val baseWb = result.wordbook.copy(isCurrent = true)

        val syncedWb = mutex.withLock {
            val currentList = _wordbooksFlow.value.map { it.copy(isCurrent = false) }.toMutableList()
            writeWordsToDiskUnsynced(baseWb.id, processedWords)
            val chapterLearnedMap = processedWords.groupBy { it.chapterId.ifBlank { "ch_default" } }
                .mapValues { (_, list) -> list.size to list.count { it.studyStatus >= 1 } }
            val syncedChapters = baseWb.chapters.map { ch ->
                val st = chapterLearnedMap[ch.id]
                ch.copy(
                    wordCount = st?.first ?: ch.wordCount,
                    learnedCount = st?.second ?: 0
                )
            }
            val syncedBaseWb = baseWb.copy(
                chapters = syncedChapters,
                totalWords = processedWords.size,
                learnedWords = processedWords.count { it.studyStatus >= 1 }
            )
            val updatedWb = sanitizeWordbook(syncedBaseWb)
            currentList.add(0, updatedWb)
            persistWordbooksToDisk(currentList)
            _wordbooksFlow.value = currentList
            _currentWordbookFlow.value = updatedWb
            refreshStats()
            updatedWb
        }

        // 将新词书中新增的词汇与残缺短语释义反向补充入主数据库，并后台重整词性
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                LexiconSqliteEngine.batchSyncWordItemsToDb(processedWords, syncedWb.title, allowStatusOverwrite = false)
                com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer.rebuildAndNormalizeAllPos(context, this@WordbookRepository)
            }
        }

        return syncedWb
    }

    suspend fun updateWordbookCover(wordbookId: String, newCoverPath: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val list = _wordbooksFlow.value.toMutableList()
            val idx = list.indexOfFirst { it.id == wordbookId }
            if (idx != -1) {
                val updated = list[idx].copy(coverUri = newCoverPath)
                list[idx] = updated
                persistWordbooksToDisk(list)
                _wordbooksFlow.value = list
                if (_currentWordbookFlow.value?.id == wordbookId) {
                    _currentWordbookFlow.value = updated
                }
            }
        }
    }

    /**
     * 修改词书名称：实时更新内存、持久化文件并广播通知所有页面刷新
     */
    suspend fun updateWordbookTitle(wordbookId: String, newTitle: String) = withContext(Dispatchers.IO) {
        val cleanTitle = newTitle.trim().ifBlank { "自定义词书" }
        mutex.withLock {
            val list = _wordbooksFlow.value.toMutableList()
            val idx = list.indexOfFirst { it.id == wordbookId }
            if (idx != -1) {
                val updated = list[idx].copy(title = cleanTitle)
                list[idx] = updated
                persistWordbooksToDisk(list)
                _wordbooksFlow.value = list
                if (_currentWordbookFlow.value?.id == wordbookId) {
                    _currentWordbookFlow.value = updated
                }
            }
        }
    }

    companion object {
        const val LEARNED_ARCHIVE_WORDBOOK_ID = "wb_learned_archive"
        const val LEARNED_ARCHIVE_WORDBOOK_TITLE = "已学归档词库"
        const val UNIT_ZERO_DEMOTED_ID = "ch_unit_0_demoted"
        const val UNIT_ZERO_DEMOTED_NAME = "第0单元 · 终检打回"
        const val UNIT_ZERO_TRANSFER_ID = "ch_unit_0_transfer"
        const val UNIT_ZERO_TRANSFER_NAME = "第0单元 · 词书转入"
        const val DEMOTED_UNIT_PREFIX = "ch_unit_demoted_n"
        const val DEMOTED_UNIT_MAX_SIZE = 25

        fun isTransferUnitZeroChapter(chapterId: String?, chapterName: String? = null): Boolean {
            val id = chapterId?.trim().orEmpty()
            if (id == UNIT_ZERO_TRANSFER_ID) return true
            if (isDemotedUnitId(id)) return false
            val name = chapterName?.trim().orEmpty()
            return name.startsWith("第0单元") || name.startsWith("第 0 单元")
        }

        fun isAnyUnitZeroOrDemoted(chapterId: String?, chapterName: String? = null): Boolean {
            return isDemotedUnitId(chapterId) || isTransferUnitZeroChapter(chapterId, chapterName)
        }

        /**
         * 解析打回分桶序号：ch_unit_0_demoted -> 0, ch_unit_demoted_n1 -> -1, ch_unit_demoted_n2 -> -2；非打回单元返回 null
         */
        fun parseDemotedUnitIndex(chapterId: String?): Int? {
            val id = chapterId?.trim().orEmpty()
            if (id == UNIT_ZERO_DEMOTED_ID) return 0
            if (id.startsWith(DEMOTED_UNIT_PREFIX)) {
                val k = id.removePrefix(DEMOTED_UNIT_PREFIX).toIntOrNull()
                if (k != null && k >= 1) return -k
            }
            return null
        }

        fun isDemotedUnitId(chapterId: String?): Boolean = parseDemotedUnitIndex(chapterId) != null

        fun demotedUnitIdFor(bucketIndex: Int): String =
            if (bucketIndex >= 0) UNIT_ZERO_DEMOTED_ID else "${DEMOTED_UNIT_PREFIX}${-bucketIndex}"

        fun demotedUnitNameFor(bucketIndex: Int): String =
            if (bucketIndex >= 0) UNIT_ZERO_DEMOTED_NAME else "第${bucketIndex}单元 · 终检打回"

        /**
         * 统一格式化矩阵格子编号，确保前置 0/-1/-2/-3 打回桶绝不挤压正文单元编号
         */
        fun formatUnitShortLabel(chapters: List<ChapterInfo>, origIdx: Int): String {
            val ch = chapters.getOrNull(origIdx) ?: return String.format(Locale.US, "%02d", origIdx + 1)
            val demotedIdx = parseDemotedUnitIndex(ch.id)
            if (demotedIdx != null) {
                return if (demotedIdx == 0) "00" else demotedIdx.toString()
            }
            if (isTransferUnitZeroChapter(ch.id, ch.name)) {
                return "00"
            }
            val hasAnyPrefixUnit = chapters.any { isAnyUnitZeroOrDemoted(it.id, it.name) }
            val normalRank = chapters.take(origIdx).count { !isAnyUnitZeroOrDemoted(it.id, it.name) }
            val displayNum = if (hasAnyPrefixUnit) normalRank + 1 else normalRank
            return String.format(Locale.US, "%02d", displayNum)
        }

        fun formatUnitCode(chapters: List<ChapterInfo>, origIdx: Int): String {
            return "U" + formatUnitShortLabel(chapters, origIdx)
        }

        /**
         * 判断词条是否存在任何真实学习/记忆进度（覆盖听写轨 W 与阅读轨 R）
         */
        fun hasAnyStudyProgress(item: WordItem): Boolean {
            return item.studyStatus > 0 ||
                item.dictationTotalCount > 0 ||
                item.seqCorrectStreak > 0 ||
                item.consecutiveCorrectCount > 0 ||
                item.dailyCorrectDayStreak > 0 ||
                item.wordErrorCount > 0 ||
                item.posErrorCount > 0 ||
                item.meaningErrorCount > 0 ||
                item.errorCount > 0 ||
                item.lastStudiedTime > 0L ||
                item.isInFinalCheck ||
                item.isInheritedMasteryCheck ||
                item.stage1Done ||
                item.stage2Done ||
                item.finalStreak > 0 ||
                item.unlockAt > 0L ||
                item.hadMistake ||
                item.wProxyStage1Done
        }

        private fun mergePreservedWord(existing: WordItem, incoming: WordItem): WordItem {
            val useIncomingStatus = incoming.studyStatus > existing.studyStatus ||
                (incoming.studyStatus == existing.studyStatus && incoming.lastStudiedTime >= existing.lastStudiedTime)
            val mergedStatus = maxOf(existing.studyStatus, incoming.studyStatus)
            val mergedInFinal = if (mergedStatus == 3) false else (existing.isInFinalCheck || incoming.isInFinalCheck)
            return existing.copy(
                phonetic = existing.phonetic.ifBlank { incoming.phonetic },
                pos = existing.pos.ifBlank { incoming.pos },
                partOfSpeech = existing.partOfSpeech.ifBlank { incoming.partOfSpeech },
                meaning = existing.meaning.ifBlank { incoming.meaning },
                studyStatus = mergedStatus,
                isFavorite = existing.isFavorite || incoming.isFavorite,
                lastStudiedTime = maxOf(existing.lastStudiedTime, incoming.lastStudiedTime),
                errorCount = maxOf(existing.errorCount, incoming.errorCount),
                wordErrorCount = maxOf(existing.wordErrorCount, incoming.wordErrorCount),
                posErrorCount = maxOf(existing.posErrorCount, incoming.posErrorCount),
                meaningErrorCount = maxOf(existing.meaningErrorCount, incoming.meaningErrorCount),
                ebbinghausStage = maxOf(existing.ebbinghausStage, incoming.ebbinghausStage),
                memoryStability = maxOf(existing.memoryStability, incoming.memoryStability),
                lastErrorTime = maxOf(existing.lastErrorTime, incoming.lastErrorTime),
                lastErrorReasons = if (useIncomingStatus && incoming.lastErrorReasons.isNotBlank()) incoming.lastErrorReasons else existing.lastErrorReasons,
                dictationTotalCount = maxOf(existing.dictationTotalCount, incoming.dictationTotalCount),
                consecutiveCorrectCount = maxOf(existing.consecutiveCorrectCount, incoming.consecutiveCorrectCount),
                seqCorrectStreak = maxOf(existing.seqCorrectStreak, incoming.seqCorrectStreak),
                dailyCorrectDayStreak = maxOf(existing.dailyCorrectDayStreak, incoming.dailyCorrectDayStreak),
                lastDailyCorrectDate = if (incoming.lastDailyCorrectDate >= existing.lastDailyCorrectDate) incoming.lastDailyCorrectDate else existing.lastDailyCorrectDate,
                isInFinalCheck = mergedInFinal,
                isInheritedMasteryCheck = if (mergedStatus == 3) false else (existing.isInheritedMasteryCheck || incoming.isInheritedMasteryCheck),
                trackType = if (useIncomingStatus && incoming.trackType.isNotBlank()) incoming.trackType else existing.trackType,
                stage1Done = existing.stage1Done || incoming.stage1Done,
                stage2Done = existing.stage2Done || incoming.stage2Done,
                hadMistake = existing.hadMistake || incoming.hadMistake,
                finalStreak = maxOf(existing.finalStreak, incoming.finalStreak),
                unlockAt = maxOf(existing.unlockAt, incoming.unlockAt),
                wProxyStage1Done = if (mergedStatus >= 2) false else (existing.wProxyStage1Done || incoming.wProxyStage1Done)
            )
        }
    }

    /**
     * 删书铁律：
     * 1. 未学习词条彻底清除，绝不写入数据库也不保留；
     * 2. 所有已学习/待终检/已标熟词条（含阅读轨 Day 1/2/3 与听写轨）全量同步写入 lexicon_master.db，
     *    并自动归档至「已学归档词库」（wb_learned_archive），确保第二天阅读终检与已学记录永不丢失！
     * 返回值为保留下来的已学词数。
     */
    suspend fun deleteWordbook(wordbookId: String): Int = withContext(Dispatchers.IO) {
        val (bookTitle, allBookWords) = mutex.withLock {
            val title = _wordbooksFlow.value.firstOrNull { it.id == wordbookId }?.title ?: ""
            val words = readWordsFromDiskUnsynced(wordbookId)
            title to words
        }

        // 严格过滤：只保留有学习/复习/终检/标熟记录的词，未学词条彻底丢弃
        val learnedWords = allBookWords.filter { hasAnyStudyProgress(it) }

        if (learnedWords.isNotEmpty()) {
            LexiconSqliteEngine.initialize(context)
            val masteredTexts = learnedWords.filter { it.studyStatus == 3 }.map { it.word }
            if (masteredTexts.isNotEmpty()) {
                MasteredWordsRegistry.markMasteredBatch(context, masteredTexts)
            }
            LexiconSqliteEngine.batchSyncWordItemsToDb(
                items = learnedWords,
                wordbookTitle = bookTitle,
                allowStatusOverwrite = true
            )
            LexiconSqliteEngine.refreshDbStats(context)
        }

        // 清理与被删词书绑定的临时会话断点
        DictationHistoryRepository.clearFinalCheckActiveBatch(context, wordbookId)
        com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine.clearProxyCheckpoint(context, wordbookId)
        com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine.clearReadingCheckpoint(context, wordbookId)

        val shouldArchiveIntoBook = learnedWords.isNotEmpty() && wordbookId != LEARNED_ARCHIVE_WORDBOOK_ID
        val preservedWordKeys = learnedWords.map { it.word.trim().lowercase() }.filter { it.isNotBlank() }.toSet()

        if (shouldArchiveIntoBook) {
            ReadingMistakeRepository.migrateWordbookMistakes(
                context = context,
                fromWordbookId = wordbookId,
                toWordbookId = LEARNED_ARCHIVE_WORDBOOK_ID,
                preservedWordKeys = preservedWordKeys
            )
        } else {
            ReadingMistakeRepository.clearForWordbook(context, wordbookId)
        }

        mutex.withLock {
            val list = _wordbooksFlow.value.filter { it.id != wordbookId }.toMutableList()
            getWordsFile(wordbookId).delete()
            wordsMemoryCache.remove(wordbookId)

            if (shouldArchiveIntoBook) {
                val archiveChapterId = "ch_arch_${wordbookId.take(10)}"
                val archiveChapterName = bookTitle.trim().ifBlank { "已学词条" }
                val existingArchiveWords = readWordsFromDiskUnsynced(LEARNED_ARCHIVE_WORDBOOK_ID)
                val mergedMap = LinkedHashMap<String, WordItem>(existingArchiveWords.size + learnedWords.size)
                for (w in existingArchiveWords) {
                    val key = w.word.trim().lowercase()
                    if (key.isNotBlank()) mergedMap[key] = w
                }
                for (w in learnedWords) {
                    val key = w.word.trim().lowercase()
                    if (key.isBlank()) continue
                    val tagged = w.copy(
                        chapterId = archiveChapterId,
                        chapterName = archiveChapterName
                    )
                    val prev = mergedMap[key]
                    mergedMap[key] = if (prev == null) tagged else mergePreservedWord(prev, tagged)
                }
                val finalArchiveWords = mergedMap.values.toList()
                writeWordsToDiskUnsynced(LEARNED_ARCHIVE_WORDBOOK_ID, finalArchiveWords)

                val chapters = finalArchiveWords
                    .groupBy { it.chapterId.ifBlank { "ch_arch_default" } }
                    .map { (cid, items) ->
                        ChapterInfo(
                            id = cid,
                            name = items.firstOrNull()?.chapterName?.ifBlank { "已学归档" } ?: "已学归档",
                            wordCount = items.size
                        )
                    }
                val masteredCount = finalArchiveWords.count { it.studyStatus == 3 }
                val archiveIdx = list.indexOfFirst { it.id == LEARNED_ARCHIVE_WORDBOOK_ID }
                if (archiveIdx >= 0) {
                    list[archiveIdx] = list[archiveIdx].copy(
                        totalWords = finalArchiveWords.size,
                        learnedWords = masteredCount,
                        chapters = chapters
                    )
                } else {
                    list.add(
                        Wordbook(
                            id = LEARNED_ARCHIVE_WORDBOOK_ID,
                            title = LEARNED_ARCHIVE_WORDBOOK_TITLE,
                            subtitle = "删书保留的已学与待终检词条",
                            totalWords = finalArchiveWords.size,
                            learnedWords = masteredCount,
                            chapters = chapters,
                            isCurrent = false
                        )
                    )
                }
            }

            if (list.isNotEmpty() && list.none { it.isCurrent }) {
                // 优先选中其他在学词书；若已无其他词书，则自动切到「已学归档词库」保证次日终检立即可见
                val preferredIdx = list.indexOfFirst { it.id != LEARNED_ARCHIVE_WORDBOOK_ID }.takeIf { it >= 0 } ?: 0
                list[preferredIdx] = list[preferredIdx].copy(isCurrent = true)
            }
            persistWordbooksToDisk(list)
            _wordbooksFlow.value = list
            _currentWordbookFlow.value = list.firstOrNull { it.isCurrent }
            refreshStats()
        }

        learnedWords.size
    }

    /**
     * 检查指定词书是否已 100% 标熟（或转移移出后已无任何未标熟词）：
     * 若满足条件且非系统归档库，自动调用 deleteWordbook() 将全部已标熟词归档入永久库并销毁该已完成词书。
     */
    suspend fun autoDeleteIfFullyMastered(
        wordbookId: String,
        preferredNextBookId: String? = null
    ): String? = withContext(Dispatchers.IO) {
        if (wordbookId.isBlank() || wordbookId == LEARNED_ARCHIVE_WORDBOOK_ID) return@withContext null
        val (bookTitle, shouldDelete) = mutex.withLock {
            val wb = _wordbooksFlow.value.firstOrNull { it.id == wordbookId }
                ?: return@withLock ("" to false)
            val words = readWordsFromDiskUnsynced(wordbookId)
            val allMastered = words.isEmpty() || words.all { it.studyStatus == 3 }
            wb.title to allMastered
        }
        if (!shouldDelete || bookTitle.isBlank()) return@withContext null

        deleteWordbook(wordbookId)
        if (!preferredNextBookId.isNullOrBlank() && _wordbooksFlow.value.any { it.id == preferredNextBookId }) {
            setCurrentWordbook(preferredNextBookId)
        }
        _transferStatsVersionFlow.value = _transferStatsVersionFlow.value + 1L
        _autoCompletedBookMessageFlow.value = "《$bookTitle》已 100% 标熟完成，已自动归档移除"
        bookTitle
    }

    /**
     * 将从相册选择的 Uri 安全降采样（<=800x1000）并压缩保存到 App 私有目录 covers
     */
    suspend fun saveImageToPrivateDir(uri: Uri): String = withContext(Dispatchers.IO) {
        val fileName = "cover_${UUID.randomUUID().toString().take(8)}.jpg"
        val destFile = File(coversDir, fileName)
        try {
            // 1. 先通过流获取图片原始尺寸，避免直接分配大内存导致 OOM
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }

            var sample = 1
            while (boundsOpts.outWidth / sample > 800 || boundsOpts.outHeight / sample > 1000) {
                sample *= 2
            }

            // 2. 根据 sample 采样率按需解码 Bitmap (RGB_565 减少 50% 内存开销)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }

            if (bitmap != null) {
                destFile.outputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                }
                bitmap.recycle()
                return@withContext destFile.absolutePath
            }

            // 兜底直接拷贝原始流
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            destFile.absolutePath
        } catch (e: Throwable) {
            destFile.absolutePath
        }
    }

    private fun saveWordbookAndWords(wordbook: Wordbook, words: List<WordItem>) {
        val normalizedWords = words.map { com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer.normalizeWordItem(it, dbLookupFallback = true) }
        writeWordsToDiskUnsynced(wordbook.id, normalizedWords)
        val currentList = loadWordbooksFromDisk().filter { it.id != wordbook.id }.toMutableList()
        currentList.add(wordbook)
        persistWordbooksToDisk(currentList)
    }

    private fun refreshStats() {
        CoroutineScope(Dispatchers.IO).launch {
            DailyStudyLogRepository.refreshStats(context)
            _statsFlow.value = DailyStudyLogRepository.dailyStatsFlow.value
        }
    }

    private fun buildTransferStatsUnsynced(wordbookId: String, words: List<WordItem>): WordbookTransferStats {
        return WordbookTransferStats.fromWords(wordbookId, words)
    }

    /**
     * 轻量单书分轨转移统计（供仪表盘首页判断是否弹出转移横条）
     */
    suspend fun getTransferStatsForWordbook(wordbookId: String): WordbookTransferStats? = withContext(Dispatchers.IO) {
        if (wordbookId.isBlank()) return@withContext null
        mutex.withLock {
            if (_wordbooksFlow.value.none { it.id == wordbookId }) return@withLock null
            val words = readWordsFromDiskUnsynced(wordbookId)
            buildTransferStatsUnsynced(wordbookId, words)
        }
    }

    /**
     * 获取所有词书的真实未标熟统计（含 W 听写轨与 R 阅读轨分账统计）
     */
    suspend fun getAllTransferStats(): Map<String, WordbookTransferStats> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val books = _wordbooksFlow.value
            val result = LinkedHashMap<String, WordbookTransferStats>(books.size)
            for (wb in books) {
                val words = readWordsFromDiskUnsynced(wb.id)
                result[wb.id] = buildTransferStatsUnsynced(wb.id, words)
            }
            result
        }
    }

    /**
     * 将源词书中指定轨道范围的未标熟词条，作为「第0单元 <源词书名>」插入目标词书第一单元之前。
     */
    suspend fun transferUnmasteredWords(
        sourceWordbookId: String,
        targetWordbookId: String,
        removeFromSource: Boolean = true,
        trackScope: TransferTrackScope = TransferTrackScope.ALL_UNMASTERED
    ): WordbookTransferResult = withContext(Dispatchers.IO) {
        require(sourceWordbookId.isNotBlank() && targetWordbookId.isNotBlank()) { "请选择有效词书" }
        require(sourceWordbookId != targetWordbookId) { "转出词书与目标词书不能是同一本" }

        val rawResult = mutex.withLock {
            val allBooks = _wordbooksFlow.value.toMutableList()
            val sourceBook = allBooks.find { it.id == sourceWordbookId }
                ?: throw IllegalArgumentException("未找到转出词书")
            val targetIdx = allBooks.indexOfFirst { it.id == targetWordbookId }
            if (targetIdx == -1) throw IllegalArgumentException("未找到目标词书")
            val targetBook = allBooks[targetIdx]

            val sourceWords = readWordsFromDiskUnsynced(sourceWordbookId)
            val unmasteredWords = when (trackScope) {
                TransferTrackScope.WRITE_ONLY -> sourceWords.filter {
                    DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_WRITE && it.studyStatus != 3
                }
                TransferTrackScope.READ_ACTIVE_ONLY -> sourceWords.filter {
                    DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ &&
                        it.studyStatus != 3 &&
                        !DualTrackQuizEngine.isInReadingDay2OrDay3(it)
                }
                TransferTrackScope.ALL_UNMASTERED -> sourceWords.filter { it.studyStatus != 3 }
            }
            // 真转移保障：当开启「从原书移除」且转移包含阅读轨时，把原书中仍处于 Day 2 / Day 3 冷静期的未标熟 R 词
            // 也一并迁入目标词书（完整保留其 stage1/stage2/finalStreak/unlockAt），杜绝次日失败后打回原词书触发重复转移
            val companionDay2Or3Words = if (removeFromSource && trackScope == TransferTrackScope.READ_ACTIVE_ONLY) {
                sourceWords.filter {
                    DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ &&
                        it.studyStatus != 3 &&
                        DualTrackQuizEngine.isInReadingDay2OrDay3(it)
                }
            } else {
                emptyList()
            }
            val wordsToTransfer = unmasteredWords + companionDay2Or3Words
            require(unmasteredWords.isNotEmpty()) {
                "《${sourceBook.title}》在「${trackScope.label}」范围内暂无可转移词汇"
            }

            val rawTargetWords = readWordsFromDiskUnsynced(targetWordbookId)
            val unit0Id = UNIT_ZERO_TRANSFER_ID
            val unit0Name = UNIT_ZERO_TRANSFER_NAME

            // 合并目标词书内历史上生成的随机 UUID「第0单元 ...」转移章到统一 ID
            val oldTargetChapters = targetBook.chapters
            val legacyTransferChapterIds = oldTargetChapters
                .filter { it.id != unit0Id && isTransferUnitZeroChapter(it.id, it.name) }
                .map { it.id }
                .toSet()
            val targetWords = rawTargetWords.map { tw ->
                if (tw.chapterId in legacyTransferChapterIds || isTransferUnitZeroChapter(tw.chapterId, tw.chapterName)) {
                    tw.copy(chapterId = unit0Id, chapterName = unit0Name)
                } else {
                    tw
                }
            }.toMutableList()

            val targetIndexByKey = HashMap<String, Int>(targetWords.size)
            targetWords.forEachIndexed { idx, tw ->
                val k = tw.word.trim().lowercase(Locale.US)
                if (k.isNotBlank() && !targetIndexByKey.containsKey(k)) {
                    targetIndexByKey[k] = idx
                }
            }
            val transferredItems = mutableListOf<WordItem>()
            val movedSourceIds = HashSet<String>()
            val transferredKeys = HashSet<String>()
            var skippedDuplicateCount = 0
            var mergedDuplicateProgress = false

            for (w in wordsToTransfer) {
                val key = w.word.trim().lowercase(Locale.US)
                if (key.isBlank()) continue
                // 即使目标书已包含该词而跳过重复写入，仍标记为已移出源书，避免横条永远残留
                movedSourceIds.add(w.id)
                transferredKeys.add(key)
                val existingIdx = targetIndexByKey[key]
                if (existingIdx != null) {
                    val existing = targetWords[existingIdx]
                    // 若目标书里已有该词但进度落后于迁入的 Day 2/3 R 词，顺手保留更强进度
                    if (existing.studyStatus != 3 &&
                        DualTrackQuizEngine.effectiveTrack(existing) == DualTrackQuizEngine.TRACK_READ &&
                        DualTrackQuizEngine.isInReadingDay2OrDay3(w) &&
                        !DualTrackQuizEngine.isInReadingDay2OrDay3(existing)
                    ) {
                        targetWords[existingIdx] = existing.copy(
                            stage1Done = true,
                            stage2Done = true,
                            finalStreak = maxOf(existing.finalStreak, w.finalStreak),
                            unlockAt = w.unlockAt,
                            studyStatus = maxOf(existing.studyStatus, 1),
                            lastStudiedTime = maxOf(existing.lastStudiedTime, w.lastStudiedTime)
                        )
                        mergedDuplicateProgress = true
                    }
                    if (!DualTrackQuizEngine.isInReadingDay2OrDay3(w) || trackScope == TransferTrackScope.ALL_UNMASTERED) {
                        skippedDuplicateCount++
                    }
                    continue
                }
                targetIndexByKey[key] = -1
                transferredItems.add(
                    w.copy(
                        id = UUID.randomUUID().toString(),
                        chapterId = unit0Id,
                        chapterName = unit0Name
                    )
                )
            }

            if (transferredItems.isNotEmpty() || legacyTransferChapterIds.isNotEmpty() || mergedDuplicateProgress) {
                val unit0Chapter = ChapterInfo(
                    id = unit0Id,
                    name = unit0Name,
                    wordCount = 0,
                    learnedCount = 0
                )
                val reorderedChapters = listOf(unit0Chapter) + oldTargetChapters.filter {
                    it.id != unit0Id && it.id !in legacyTransferChapterIds
                }
                allBooks[targetIdx] = targetBook.copy(chapters = reorderedChapters)
                _wordbooksFlow.value = allBooks

                val existingUnit0Words = targetWords.filter { it.chapterId == unit0Id }
                val otherTargetWords = targetWords.filter { it.chapterId != unit0Id }
                val mergedTargetWords = existingUnit0Words + transferredItems + otherTargetWords

                writeWordsToDiskUnsynced(targetWordbookId, mergedTargetWords)
                updateWordbookProgress(targetWordbookId, mergedTargetWords)

                // 如果目标词书当前存在局部单元过滤，把第0单元自动勾选进去，避免刚转完看不到
                val filterKeys = listOf(
                    targetWordbookId,
                    "${targetWordbookId}_${DualTrackQuizEngine.TRACK_WRITE}",
                    "${targetWordbookId}_${DualTrackQuizEngine.TRACK_READ}",
                    "${targetWordbookId}_READING_PROXY"
                )
                for (fk in filterKeys) {
                    val filterState = WordListFilterStateStore.getFilterState(context, fk)
                    if (filterState.selectedChapterIds.isNotEmpty()) {
                        WordListFilterStateStore.saveFilterState(
                            context,
                            fk,
                            filterState.copy(
                                selectedChapterIds = (filterState.selectedChapterIds - legacyTransferChapterIds) + unit0Id
                            )
                        )
                    }
                }
            }

            if (removeFromSource && movedSourceIds.isNotEmpty()) {
                val remainingSourceWords = sourceWords.filter { w ->
                    w.studyStatus == 3 || w.id !in movedSourceIds
                }
                writeWordsToDiskUnsynced(sourceWordbookId, remainingSourceWords)
                val keptChapterIds = remainingSourceWords.map { it.chapterId }.toSet()
                val keptChapterNames = remainingSourceWords.map { it.chapterName.trim() }.toSet()
                val latestBooks = _wordbooksFlow.value.toMutableList()
                val sIdx = latestBooks.indexOfFirst { it.id == sourceWordbookId }
                if (sIdx != -1) {
                    val sb = latestBooks[sIdx]
                    latestBooks[sIdx] = sb.copy(
                        chapters = sb.chapters.filter {
                            it.id in keptChapterIds || it.name.trim() in keptChapterNames
                        }
                    )
                    _wordbooksFlow.value = latestBooks
                }
                updateWordbookProgress(sourceWordbookId, remainingSourceWords)
            }

            if (removeFromSource && transferredKeys.isNotEmpty()) {
                ReadingMistakeRepository.migrateWordbookMistakes(
                    context = context,
                    fromWordbookId = sourceWordbookId,
                    toWordbookId = targetWordbookId,
                    preservedWordKeys = transferredKeys
                )
            }

            val latestTargetBook = _wordbooksFlow.value.firstOrNull { it.id == targetWordbookId } ?: targetBook
            WordbookTransferResult(
                sourceTitle = sourceBook.title,
                targetWordbook = latestTargetBook,
                unit0Name = unit0Name,
                transferredCount = transferredItems.size,
                skippedDuplicateCount = skippedDuplicateCount,
                removedFromSource = removeFromSource && movedSourceIds.isNotEmpty()
            )
        }

        _transferStatsVersionFlow.value = _transferStatsVersionFlow.value + 1L
        val autoDeletedTitle = if (removeFromSource) {
            autoDeleteIfFullyMastered(sourceWordbookId, preferredNextBookId = targetWordbookId)
        } else {
            null
        }
        rawResult.copy(sourceBookAutoDeleted = autoDeletedTitle != null)
    }

    /**
     * 聚合统计全库真实已标熟词汇量（合并现存词书 + SQLite 永久库 + 全局熟词库，自动去重且保留已删词书历史）：
     * 精准区分「已标熟单词」「已标熟短语」与「总词汇量」。
     */
    suspend fun getMasteredVocabularyStats(): MasteredVocabularyStats = withContext(Dispatchers.IO) {
        MasteredWordsRegistry.initialize(context)
        LexiconSqliteEngine.initialize(context)

        val allBooks = getAllWordbooks()
        val activeBookMastered = LinkedHashSet<String>()
        val finalCheckSet = LinkedHashSet<String>()

        for (wb in allBooks) {
            val words = getWords(wb.id)
            for (w in words) {
                val key = w.word.trim().lowercase()
                if (key.isBlank()) continue
                when (w.studyStatus) {
                    3 -> activeBookMastered.add(key)
                    2 -> finalCheckSet.add(key)
                }
            }
        }

        val dbMastered = LexiconSqliteEngine.getAllMasteredTexts()
        val registryMastered = MasteredWordsRegistry.masteredWordsFlow.value

        val allMastered = LinkedHashSet<String>(activeBookMastered.size + dbMastered.size + registryMastered.size)
        allMastered.addAll(activeBookMastered)
        allMastered.addAll(dbMastered)
        allMastered.addAll(registryMastered)

        val masteredWordCount = allMastered.count { !it.contains(" ") }
        val masteredPhraseCount = allMastered.count { it.contains(" ") }
        val historicalMasteredCount = allMastered.count { it !in activeBookMastered }

        MasteredVocabularyStats(
            totalMasteredCount = allMastered.size,
            masteredWordCount = masteredWordCount,
            masteredPhraseCount = masteredPhraseCount,
            activeBookMasteredCount = activeBookMastered.size,
            historicalMasteredCount = historicalMasteredCount,
            inFinalCheckCount = finalCheckSet.count { it !in allMastered }
        )
    }

    suspend fun reloadAllFromDisk() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val list = loadWordbooksFromDisk()
            _wordbooksFlow.value = list
            _currentWordbookFlow.value = list.firstOrNull { it.isCurrent } ?: list.firstOrNull()
        }
        refreshStats()
    }
}

data class MasteredVocabularyStats(
    val totalMasteredCount: Int = 0,
    val masteredWordCount: Int = 0,
    val masteredPhraseCount: Int = 0,
    val activeBookMasteredCount: Int = 0,
    val historicalMasteredCount: Int = 0,
    val inFinalCheckCount: Int = 0
)

enum class TransferTrackScope(val label: String) {
    WRITE_ONLY("仅听写轨 (W)"),
    READ_ACTIVE_ONLY("仅阅读轨待学 (R)"),
    ALL_UNMASTERED("全书未标熟 (W+R)")
}

data class WordbookTransferStats(
    val wordbookId: String,
    val totalCount: Int,
    val masteredCount: Int,
    val unmasteredCount: Int,
    val unmasteredWords: List<WordItem>,
    val unlearnedCount: Int = 0,
    val writeTotalCount: Int = 0,
    val writeMasteredCount: Int = 0,
    val writeUnlearnedCount: Int = 0,
    val writeUnmasteredWords: List<WordItem> = emptyList(),
    val readTotalCount: Int = 0,
    val readMasteredCount: Int = 0,
    val readInDay2Or3Count: Int = 0,
    val readUnlearnedCount: Int = 0,
    val readActiveRemainingWords: List<WordItem> = emptyList()
) {
    val writeUnmasteredCount: Int get() = writeUnmasteredWords.size
    val readActiveRemainingCount: Int get() = readActiveRemainingWords.size

    val masteredRatio: Float
        get() = if (totalCount > 0) masteredCount.toFloat() / totalCount.toFloat() else 0f
    val writeMasteredRatio: Float
        get() = if (writeTotalCount > 0) writeMasteredCount.toFloat() / writeTotalCount.toFloat() else 0f
    val readMasteredRatio: Float
        get() = if (readTotalCount > 0) readMasteredCount.toFloat() / readTotalCount.toFloat() else 0f

    val masteredPctText: String
        get() = String.format(java.util.Locale.US, "%.1f%%", masteredRatio * 100f)
    val writeMasteredPctText: String
        get() = String.format(java.util.Locale.US, "%.1f%%", writeMasteredRatio * 100f)
    val readMasteredPctText: String
        get() = String.format(java.util.Locale.US, "%.1f%%", readMasteredRatio * 100f)

    /**
     * 听写轨达标：必须 0 未学 + 真实已标熟率 >= 85% + (剩 <= 15 词 或 标熟率 >= 95%)
     */
    val isWriteReadyToTransfer: Boolean
        get() = isScopeEligibleForTransfer(
            scopeTotal = writeTotalCount,
            scopeMastered = writeMasteredCount,
            scopeUnlearned = writeUnlearnedCount,
            transferableCount = writeUnmasteredCount
        )

    /**
     * 阅读轨达标：必须 0 未学 + 真实已标熟率(仅 studyStatus==3，绝不把 Day 2/3 当标熟) >= 85% + 仍有在学待转词
     */
    val isReadReadyToTransfer: Boolean
        get() = isScopeEligibleForTransfer(
            scopeTotal = readTotalCount,
            scopeMastered = readMasteredCount,
            scopeUnlearned = readUnlearnedCount,
            transferableCount = readActiveRemainingCount
        )

    /**
     * 整书达标：必须 0 未学 + 全书真实已标熟率 >= 85% + (剩 <= 15 词 或 标熟率 >= 95%)
     */
    val isAllReadyToTransfer: Boolean
        get() = isScopeEligibleForTransfer(
            scopeTotal = totalCount,
            scopeMastered = masteredCount,
            scopeUnlearned = unlearnedCount,
            transferableCount = unmasteredCount
        )

    val isAnyTrackReadyToTransfer: Boolean
        get() = isWriteReadyToTransfer || isReadReadyToTransfer || isAllReadyToTransfer

    fun wordsForScope(scope: TransferTrackScope): List<WordItem> = when (scope) {
        TransferTrackScope.WRITE_ONLY -> writeUnmasteredWords
        TransferTrackScope.READ_ACTIVE_ONLY -> readActiveRemainingWords
        TransferTrackScope.ALL_UNMASTERED -> unmasteredWords
    }

    companion object {
        /** 最低真实已标熟率门槛（仅 studyStatus == 3 计入，Day 2/3 与复习中绝不计入） */
        const val TRANSFER_MIN_MASTERED_RATIO = 0.85f
        /** 超大词书免受 15 词上限的高标熟门槛 */
        const val TRANSFER_HIGH_MASTERED_RATIO = 0.95f
        /** 常规收尾剩余词数上限 */
        const val TRANSFER_MAX_TAIL_WORDS = 15

        fun isScopeEligibleForTransfer(
            scopeTotal: Int,
            scopeMastered: Int,
            scopeUnlearned: Int,
            transferableCount: Int
        ): Boolean {
            if (scopeTotal <= 0 || scopeMastered <= 0 || scopeUnlearned > 0 || transferableCount <= 0) {
                return false
            }
            val ratio = scopeMastered.toFloat() / scopeTotal.toFloat()
            if (ratio < TRANSFER_MIN_MASTERED_RATIO) return false
            return transferableCount <= TRANSFER_MAX_TAIL_WORDS || ratio >= TRANSFER_HIGH_MASTERED_RATIO
        }

        fun fromWords(wordbookId: String, words: List<WordItem>): WordbookTransferStats {
            val unmastered = words.filter { it.studyStatus != 3 }
            val masteredCount = words.size - unmastered.size

            val writeWords = words.filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_WRITE }
            val writeMasteredCount = writeWords.count { it.studyStatus == 3 }
            val writeUnlearnedCount = writeWords.count { it.studyStatus == 0 }
            val writeUnmasteredWords = writeWords.filter { it.studyStatus != 3 }

            val readWords = words.filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ }
            val readMasteredCount = readWords.count { it.studyStatus == 3 }
            val readInDay2Or3Count = readWords.count {
                it.studyStatus != 3 && DualTrackQuizEngine.isInReadingDay2OrDay3(it)
            }
            val readUnlearnedCount = readWords.count {
                it.studyStatus == 0 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it)
            }
            val readActiveRemainingWords = readWords.filter {
                it.studyStatus != 3 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it)
            }
            val unlearnedCount = writeUnlearnedCount + readUnlearnedCount

            return WordbookTransferStats(
                wordbookId = wordbookId,
                totalCount = words.size,
                masteredCount = masteredCount,
                unmasteredCount = unmastered.size,
                unmasteredWords = unmastered,
                unlearnedCount = unlearnedCount,
                writeTotalCount = writeWords.size,
                writeMasteredCount = writeMasteredCount,
                writeUnlearnedCount = writeUnlearnedCount,
                writeUnmasteredWords = writeUnmasteredWords,
                readTotalCount = readWords.size,
                readMasteredCount = readMasteredCount,
                readInDay2Or3Count = readInDay2Or3Count,
                readUnlearnedCount = readUnlearnedCount,
                readActiveRemainingWords = readActiveRemainingWords
            )
        }
    }
}

data class WordbookTransferResult(
    val sourceTitle: String,
    val targetWordbook: Wordbook,
    val unit0Name: String,
    val transferredCount: Int,
    val skippedDuplicateCount: Int,
    val removedFromSource: Boolean,
    val sourceBookAutoDeleted: Boolean = false
)

data class DbReconcileReport(
    val masteredCountInDb: Int,
    val integratedWordsCount: Int,
    val enteredFinalCheckCount: Int,
    val syncedToDbCount: Int
)
