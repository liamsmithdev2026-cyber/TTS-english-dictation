package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLogRepository
import com.k2fsa.sherpa.onnx.dictation.repository.ReadingMistakeRepository
import com.k2fsa.sherpa.onnx.dictation.repository.StudyTelemetryConstants
import com.k2fsa.sherpa.onnx.dictation.repository.StudyTelemetryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class StudyReportExportResult(
    val fileName: String,
    val content: String,
    val selectedDaysCount: Int,
    val sessionCount: Int,
    val errorLogCount: Int,
    val activeDays: Int,
    val streakDays: Int,
    val totalMinutes: Int,
    val wSessions: Int,
    val rSessions: Int,
    val wFinalPassRateText: String,
    val rCyclePassRateText: String,
    val pendingW: Int,
    val pendingR: Int,
    val formatValidationPassed: Boolean,
    val validationErrors: List<String>
)

/**
 * Antigravity 英语听写 App 学习日志与效率推断导出引擎（v2.0 竖线规范）
 * 严格遵循 UTF-8 无 BOM、\n 换行、半角 '|' 分隔、固定 6 区块列数 2 / 12 / 22 / 12 / 8 / 8、
 * 零手动情绪校准、无 null/NaN/Infinity/空列，且 active_days 与 streak_days 严格同源同窗口计算。
 */
object StudyReportExporter {

    private fun sanitize(raw: String?): String {
        if (raw == null) return "-"
        val cleaned = raw
            .replace("|", "/")
            .replace(Regex("[\\r\\n]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) return "-"
        val lower = cleaned.lowercase(Locale.US)
        if (lower == "null" || lower == "nan" || lower == "infinity" || lower == "-infinity") {
            return "-"
        }
        return cleaned
    }

    private fun fmtPct(num: Int, den: Int): String {
        if (den <= 0) return "-"
        return String.format(Locale.US, "%.1f%%", num * 100.0 / den.toDouble())
    }

    private fun fmtFloat2(value: Double): String {
        if (!value.isFinite() || value < 0.0) return "-"
        return String.format(Locale.US, "%.2f", value)
    }

    private fun fmtDateTime(ts: Long): String {
        if (ts <= 0L) return "-"
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ts))
    }

    private fun fmtDurationMin(startTs: Long, endTs: Long): Int {
        if (startTs <= 0L || endTs <= startTs) return 1
        return (((endTs - startTs) + 30_000L) / 60_000L).toInt().coerceAtLeast(1)
    }

    private fun fmtIntOrDash(v: Int): String = if (v < 0) "-" else v.toString()

    private fun dayIndexUtc8(dateStr: String): Long? {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val ts = runCatching { sdf.parse(dateStr)?.time }.getOrNull() ?: return null
        return (ts + 28_800_000L) / 86_400_000L
    }

    private fun computeMaxConsecutiveDays(sortedActiveDates: Collection<String>): Int {
        if (sortedActiveDates.isEmpty()) return 0
        var best = 0
        var cur = 0
        var prevDayIndex: Long? = null
        for (dStr in sortedActiveDates) {
            val dayIdx = dayIndexUtc8(dStr) ?: continue
            cur = if (prevDayIndex != null && dayIdx == prevDayIndex + 1L) cur + 1 else 1
            if (cur > best) best = cur
            prevDayIndex = dayIdx
        }
        return best
    }

    private fun expandDateRange(startDateStr: String, endDateStr: String): Set<String> {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val safeStart = if (startDateStr <= endDateStr) startDateStr else endDateStr
        val safeEnd = if (startDateStr <= endDateStr) endDateStr else startDateStr
        val startDate = runCatching { sdf.parse(safeStart) }.getOrNull() ?: return setOf(safeStart)
        val endDate = runCatching { sdf.parse(safeEnd) }.getOrNull() ?: return setOf(safeStart, safeEnd)
        val cal = Calendar.getInstance()
        cal.time = startDate
        val out = LinkedHashSet<String>()
        var guard = 0
        while (!cal.time.after(endDate) && guard < 400) {
            out.add(sdf.format(cal.time))
            cal.add(Calendar.DAY_OF_YEAR, 1)
            guard += 1
        }
        if (out.isEmpty()) out.add(safeStart)
        return out
    }

    private fun unitLabelOf(word: WordItem, chapters: List<com.k2fsa.sherpa.onnx.dictation.model.ChapterInfo>): String {
        if (chapters.isEmpty()) return "-"
        val idx = chapters.indexOfFirst {
            it.id == word.chapterId || (word.chapterName.isNotBlank() && it.name.trim() == word.chapterName.trim())
        }
        return if (idx >= 0) WordbookRepository.formatUnitShortLabel(chapters, idx) else "-"
    }

    /**
     * 兼容闭区间重载：内部展开为离散日期集合后委托核心生成逻辑
     */
    suspend fun generateReport(
        context: Context,
        repository: WordbookRepository,
        startDateStr: String,
        endDateStr: String
    ): StudyReportExportResult {
        return generateReport(
            context = context,
            repository = repository,
            selectedDates = expandDateRange(startDateStr, endDateStr)
        )
    }

    /**
     * 核心导出方法：支持任意连续或非连续的离散日期集合
     */
    suspend fun generateReport(
        context: Context,
        repository: WordbookRepository,
        selectedDates: Set<String>
    ): StudyReportExportResult = withContext(Dispatchers.IO) {
        val sortedDates = selectedDates
            .map { it.trim() }
            .filter { it.length == 10 }
            .distinct()
            .sorted()
            .ifEmpty { listOf(StudyTelemetryRepository.formatDateStr(System.currentTimeMillis())) }
        val dateSet = sortedDates.toSet()
        val safeStart = sortedDates.first()
        val safeEnd = sortedDates.last()

        val startDayIdx = dayIndexUtc8(safeStart)
        val endDayIdx = dayIndexUtc8(safeEnd)
        val isContiguousRange = startDayIdx != null && endDayIdx != null &&
            ((endDayIdx - startDayIdx) + 1L) == sortedDates.size.toLong()

        val fileName = when {
            sortedDates.size == 1 -> "study_report_${safeStart}.txt"
            isContiguousRange -> "study_report_${safeStart}_to_${safeEnd}.txt"
            else -> "study_report_${safeStart}_to_${safeEnd}_${sortedDates.size}d.txt"
        }
        val periodValue = if (sortedDates.size == 1 || isContiguousRange) {
            "$safeStart ~ $safeEnd"
        } else {
            sortedDates.joinToString(",")
        }

        val currentWb = repository.currentWordbookFlow.value
        val activeWordbookId = currentWb?.id.orEmpty()
        val activeChapters = currentWb?.chapters.orEmpty()
        val bookTitle = sanitize(currentWb?.title ?: "未选择词书")
        val currentWords = if (currentWb != null) repository.getWords(currentWb.id) else emptyList()
        val currentBookWordKeys = currentWords
            .map { it.word.trim().lowercase(Locale.US) }
            .filter { it.isNotBlank() }
            .toSet()
        val totalBookWords = currentWords.size
        val masteredBookWords = currentWords.count { it.studyStatus == 3 }
        val bookProgressStr = if (totalBookWords > 0) {
            "$masteredBookWords/$totalBookWords (${fmtPct(masteredBookWords, totalBookWords)})"
        } else {
            "0/0 (0.0%)"
        }

        val sessions = StudyTelemetryRepository.querySessionsForDates(context, dateSet)
        val errorEvents = StudyTelemetryRepository.queryRecentErrorEventsForWordbook(
            context = context,
            selectedDates = dateSet,
            wordbookId = activeWordbookId,
            currentBookWordKeys = currentBookWordKeys,
            limit = 200
        )
        val wordTelemetry = StudyTelemetryRepository.queryAllWordTelemetry(context)
        val backlogSnapshots = StudyTelemetryRepository.queryBacklogSnapshots(context, safeStart, safeEnd)
            .filterKeys { it in dateSet }
        val dailyLogs = DailyStudyLogRepository.getLogsForDateRange(context, safeStart, safeEnd)
            .filterKeys { it in dateSet }
        val (pendingWNow, pendingRNow) = StudyTelemetryRepository.queryPendingBacklog(
            context = context,
            repository = repository,
            updateSnapshot = true
        )

        // 活跃日集合与连学天数严格基于同一已选日期窗口 dateSet 和同一数据源（study_sessions ∪ daily_study_logs）
        val activeDateSet = sortedSetOf<String>()
        sessions.forEach { if (it.dateStr in dateSet) activeDateSet.add(it.dateStr) }
        dailyLogs.forEach { (dStr, log) ->
            if (dStr in dateSet && (log.totalCount > 0 || log.studySeconds > 0)) {
                activeDateSet.add(dStr)
            }
        }
        val activeDays = activeDateSet.size
        val streakDays = computeMaxConsecutiveDays(activeDateSet)

        // 总学习时长：按自然日取 max(daily_study_logs, 当日会话时长之和)
        val sessionMinutesByDate = sessions.groupBy { it.dateStr }.mapValues { (_, list) ->
            list.sumOf { fmtDurationMin(it.startTs, it.endTs) }
        }
        var totalMinutes = 0
        for (d in activeDateSet) {
            val logMin = dailyLogs[d]?.durationMinutes ?: 0
            val sessMin = sessionMinutesByDate[d] ?: 0
            totalMinutes += maxOf(logMin, sessMin)
        }

        val wSessionsList = sessions.filter { it.track == StudyTelemetryConstants.TRACK_W }
        val rSessionsList = sessions.filter { it.track == StudyTelemetryConstants.TRACK_R }

        val wMasteredDictOnly = wSessionsList
            .filter { it.route == StudyTelemetryConstants.ROUTE_DICT_ONLY }
            .sumOf { it.newlyMasteredCnt.coerceAtLeast(0) }
        val wMasteredReadPrep = wSessionsList
            .filter { it.route == StudyTelemetryConstants.ROUTE_READ_PREP }
            .sumOf { it.newlyMasteredCnt.coerceAtLeast(0) }
        val rMasteredAdded = rSessionsList.sumOf { it.newlyMasteredCnt.coerceAtLeast(0) }

        val wFinalGraded = wSessionsList.filter { it.stage == StudyTelemetryConstants.STAGE_FINAL_SHUFFLE && it.isGraded && it.passCnt >= 0 }
        val wFinalPassNum = wFinalGraded.sumOf { it.passCnt }
        val wFinalPassDen = wFinalGraded.sumOf { it.passCnt + it.requeueCnt.coerceAtLeast(0) }
        val wFinalPassRateText = fmtPct(wFinalPassNum, wFinalPassDen)

        val rCycleSessions = rSessionsList.filter { it.isGraded && it.passCnt >= 0 }
        val rCyclePassNum = rCycleSessions.sumOf { it.passCnt }
        val rCyclePassDen = rCycleSessions.sumOf { it.passCnt + it.requeueCnt.coerceAtLeast(0) }
        val rCyclePassRateText = fmtPct(rCyclePassNum, rCyclePassDen)

        val nowExportStr = fmtDateTime(System.currentTimeMillis())
        val sb = StringBuilder(4096)

        // 文件头
        sb.append("// ========================================================\n")
        sb.append("// STUDY_REPORT v2.0 | Antigravity 英语听写客观行为导出\n")
        sb.append("// 导出时间: ").append(nowExportStr).append('\n')
        sb.append("// 导出范围: ").append(periodValue).append('\n')
        sb.append("// ========================================================\n")

        // 区块 1: REPORT_META (2 列)
        sb.append("// ===== REPORT_META =====\n")
        sb.append("// 字段名|字段值\n")
        sb.append("period|").append(periodValue).append('\n')
        sb.append("book|").append(bookTitle).append('\n')
        sb.append("active_days|").append(activeDays).append('\n')
        sb.append("streak_days|").append(streakDays).append('\n')
        sb.append("total_minutes|").append(totalMinutes).append('\n')
        sb.append("w_sessions|").append(wSessionsList.size).append('\n')
        sb.append("r_sessions|").append(rSessionsList.size).append('\n')
        sb.append("w_mastered_added|DICT_ONLY:").append(wMasteredDictOnly).append("/READ_PREP:").append(wMasteredReadPrep).append('\n')
        sb.append("r_mastered_added|").append(rMasteredAdded).append('\n')
        sb.append("w_final_pass_rate|").append(wFinalPassRateText).append('\n')
        sb.append("r_cycle_pass_rate|").append(rCyclePassRateText).append('\n')
        sb.append("pending_requeue_now|W:").append(pendingWNow).append("/R:").append(pendingRNow).append('\n')
        sb.append("book_progress|").append(bookProgressStr).append('\n')

        // 区块 2: DAILY_SUMMARY (12 列)
        sb.append("// ===== DAILY_SUMMARY =====\n")
        sb.append("// 日期|总时长min|W完成组数|W通过率|W终检通过率|R完成组数|R通过率|当日打回W|当日打回R|积压待终检W|积压R|当日新标熟总数\n")
        val sessionsByDate = sessions.groupBy { it.dateStr }
        val todayDateStr = StudyTelemetryRepository.formatDateStr(System.currentTimeMillis())
        for (d in activeDateSet) {
            val daySess = sessionsByDate[d].orEmpty()
            val dayW = daySess.filter { it.track == StudyTelemetryConstants.TRACK_W }
            val dayR = daySess.filter { it.track == StudyTelemetryConstants.TRACK_R }
            val dayWGraded = dayW.filter { it.isGraded && it.passCnt >= 0 }
            val dayWFinal = dayWGraded.filter { it.stage == StudyTelemetryConstants.STAGE_FINAL_SHUFFLE }
            val dayRGraded = dayR.filter { it.isGraded && it.passCnt >= 0 }

            val dayMin = maxOf(dailyLogs[d]?.durationMinutes ?: 0, sessionMinutesByDate[d] ?: 0)
            val wPassRate = fmtPct(dayWGraded.sumOf { it.passCnt }, dayWGraded.sumOf { it.passCnt + it.requeueCnt.coerceAtLeast(0) })
            val wFinalRate = fmtPct(dayWFinal.sumOf { it.passCnt }, dayWFinal.sumOf { it.passCnt + it.requeueCnt.coerceAtLeast(0) })
            val rPassRate = fmtPct(dayRGraded.sumOf { it.passCnt }, dayRGraded.sumOf { it.passCnt + it.requeueCnt.coerceAtLeast(0) })
            val dayRequeueW = dayWGraded.sumOf { it.requeueCnt.coerceAtLeast(0) }
            val dayRequeueR = dayRGraded.sumOf { it.requeueCnt.coerceAtLeast(0) }
            val snap = backlogSnapshots[d]
            val dayPendingW = snap?.pendingWCount ?: if (d == todayDateStr) pendingWNow else 0
            val dayPendingR = snap?.pendingRCount ?: if (d == todayDateStr) pendingRNow else 0
            val dayNewMastered = daySess.sumOf { it.newlyMasteredCnt.coerceAtLeast(0) }

            sb.append(
                listOf(
                    d,
                    dayMin.toString(),
                    dayW.size.toString(),
                    wPassRate,
                    wFinalRate,
                    dayR.size.toString(),
                    rPassRate,
                    dayRequeueW.toString(),
                    dayRequeueR.toString(),
                    dayPendingW.toString(),
                    dayPendingR.toString(),
                    dayNewMastered.toString()
                ).joinToString("|")
            ).append('\n')
        }

        // 区块 3: SESSION_LOG (严格 22 列，零 ;calib=)
        sb.append("// ===== SESSION_LOG =====\n")
        sb.append("// 开始时间|结束时间|轨道|路径|阶段|交互模态|单元范围|词数|耗时min|每词秒数|通过数|通过率|打回数|本组平均词长|距上组间隔min|开练前积压数|语速|重播次数|暂停次数|中位RTms|P90RTms|行为指纹包\n")
        for (s in sessions) {
            val durMin = fmtDurationMin(s.startTs, s.endTs)
            val totalSec = if (s.endTs > s.startTs) (s.endTs - s.startTs) / 1000.0 else (durMin * 60.0)
            val secPerWord = if (s.batchSize > 0) fmtFloat2(totalSec / s.batchSize.toDouble()) else "-"
            val passStr = if (s.isGraded && s.passCnt >= 0) s.passCnt.toString() else "-"
            val reqStr = if (s.isGraded && s.requeueCnt >= 0) s.requeueCnt.toString() else "-"
            val passRateStr = if (s.isGraded && s.passCnt >= 0) {
                fmtPct(s.passCnt, s.passCnt + s.requeueCnt.coerceAtLeast(0))
            } else {
                "-"
            }
            val ttsStr = if (s.ttsSpeed > 0.0) fmtFloat2(s.ttsSpeed) else "-"
            val tailStr = if (s.tailErrRate >= 0.0) String.format(Locale.US, "%.1f%%", s.tailErrRate) else "-"
            val extraBase = if (s.modality == StudyTelemetryConstants.MODALITY_CHOICE) {
                "fast=${fmtIntOrDash(s.fastCnt)};chg=${fmtIntOrDash(s.optionChgCnt)};r2w=${fmtIntOrDash(s.r2wCnt)};streak=${fmtIntOrDash(s.maxWrongStreak)};tail=$tailStr"
            } else {
                "spell=${fmtIntOrDash(s.spellCnt)};pos=${fmtIntOrDash(s.posCnt)};mean=${fmtIntOrDash(s.meanCnt)};blank=${fmtIntOrDash(s.blankCnt)};tail=$tailStr"
            }

            sb.append(
                listOf(
                    fmtDateTime(s.startTs),
                    fmtDateTime(if (s.endTs > 0L) s.endTs else s.startTs + durMin * 60_000L),
                    sanitize(s.track),
                    sanitize(s.route),
                    sanitize(s.stage),
                    sanitize(s.modality),
                    sanitize(s.unitRange),
                    s.batchSize.toString(),
                    durMin.toString(),
                    secPerWord,
                    passStr,
                    passRateStr,
                    reqStr,
                    fmtFloat2(s.avgWordLen),
                    fmtIntOrDash(s.gapSinceLastMin),
                    s.pendingBefore.coerceAtLeast(0).toString(),
                    ttsStr,
                    s.replayCnt.coerceAtLeast(0).toString(),
                    s.pauseCnt.coerceAtLeast(0).toString(),
                    fmtIntOrDash(s.rtMedianMs),
                    fmtIntOrDash(s.rtP90Ms),
                    extraBase
                ).joinToString("|")
            ).append('\n')
        }

        // 区块 4: TRACK_W_STATS (严格 12 列)
        sb.append("// ===== TRACK_W_STATS =====\n")
        sb.append("// 英文|单元|最近路径|作答总次数|通过次数|终检打回数|拼写错|词性错|词义错|留空|最近错误快照|当前状态\n")
        val wWordsForExport = currentWords
            .filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_WRITE }
            .filter { w ->
                val wl = w.word.trim().lowercase(Locale.US)
                val tel = wordTelemetry[wl]
                val practicedInRange = tel != null && tel.lastActiveDate in dateSet
                val studiedInRange = w.lastStudiedTime > 0L && StudyTelemetryRepository.formatDateStr(w.lastStudiedTime) in dateSet
                val isRequeueNow = w.studyStatus != 3 && (w.isInFinalCheck || w.hadMistake || w.wordErrorCount > 0 || w.errorCount > 0)
                practicedInRange || studiedInRange || isRequeueNow
            }
            .distinctBy { it.word.trim().lowercase(Locale.US) }

        for (w in wWordsForExport) {
            val wl = w.word.trim().lowercase(Locale.US)
            val tel = wordTelemetry[wl]
            val unitLabel = sanitize(unitLabelOf(w, activeChapters))
            val statusStr = when {
                w.studyStatus == 3 -> StudyTelemetryConstants.STATUS_MASTERED
                w.isInFinalCheck || w.hadMistake || w.wordErrorCount > 0 || w.errorCount > 0 -> StudyTelemetryConstants.STATUS_REQUEUE
                w.studyStatus >= 1 -> StudyTelemetryConstants.STATUS_LEARNING
                else -> StudyTelemetryConstants.STATUS_NEW
            }
            val lastRoute = sanitize(tel?.lastRoute ?: StudyTelemetryConstants.ROUTE_DICT_ONLY)
            val spellErr = maxOf(w.wordErrorCount, w.errorCount)
            val maxDimErr = maxOf(spellErr, w.posErrorCount, w.meaningErrorCount)
            val rawPassFallback = maxOf(w.consecutiveCorrectCount, w.seqCorrectStreak, if (w.studyStatus == 3) 1 else 0)
            val wTot = maxOf(w.dictationTotalCount, tel?.wTotalAttempts ?: 0, rawPassFallback + maxDimErr)
            val wPass = maxOf(tel?.wPassCount ?: 0, rawPassFallback).coerceAtMost(wTot)
            val wFinalReq = tel?.wFinalRequeueCount ?: 0
            val wBlank = tel?.wBlankCount ?: 0
            val snapSpell = sanitize(w.lastWrongSpelling)
            val snapPos = sanitize(w.lastWrongPos)
            val snapMean = sanitize(w.lastWrongMeaning)
            val errSnap = "$snapSpell / $snapPos / $snapMean"

            sb.append(
                listOf(
                    sanitize(w.word),
                    unitLabel,
                    lastRoute,
                    wTot.toString(),
                    wPass.toString(),
                    wFinalReq.toString(),
                    spellErr.toString(),
                    w.posErrorCount.toString(),
                    w.meaningErrorCount.toString(),
                    wBlank.toString(),
                    errSnap,
                    statusStr
                ).joinToString("|")
            ).append('\n')
        }

        // 区块 5: TRACK_R_STATS (严格 8 列)
        sb.append("// ===== TRACK_R_STATS =====\n")
        sb.append("// 英文|单元|当前天数|总作答次数|答错次数|最常误选干扰项|平均RTms|当前状态\n")
        val distractorFreqByWord = HashMap<String, HashMap<String, Int>>()
        val mistakeCountByWord = HashMap<String, Int>()
        for (ev in errorEvents) {
            if (ev.track == StudyTelemetryConstants.TRACK_R) {
                val wl = ev.word.trim().lowercase(Locale.US)
                if (ev.distractorWord.isNotBlank() && ev.distractorWord != "-") {
                    val bucket = distractorFreqByWord.getOrPut(wl) { HashMap() }
                    bucket[ev.distractorWord] = (bucket[ev.distractorWord] ?: 0) + 1
                }
            }
        }
        for (rm in ReadingMistakeRepository.mistakesFlow.value) {
            val wl = rm.word.trim().lowercase(Locale.US)
            val matchesBook = when {
                activeWordbookId.isBlank() -> true
                rm.wordbookId.isNotBlank() -> rm.wordbookId == activeWordbookId
                else -> wl in currentBookWordKeys
            }
            if (!matchesBook || wl !in currentBookWordKeys) continue
            mistakeCountByWord[wl] = (mistakeCountByWord[wl] ?: 0) + 1
            if (rm.wrongOptionText.isNotBlank() && !rm.wrongOptionText.contains("不认识")) {
                val bucket = distractorFreqByWord.getOrPut(wl) { HashMap() }
                val cleanOpt = sanitize(rm.wrongOptionText)
                if (cleanOpt != "-") {
                    bucket[cleanOpt] = (bucket[cleanOpt] ?: 0) + 1
                }
            }
        }

        val rWordsSource: List<WordItem> = currentWords.filter {
            DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ
        }
        val rWordsForExport = rWordsSource
            .filter { w ->
                val wl = w.word.trim().lowercase(Locale.US)
                val tel = wordTelemetry[wl]
                val practicedInRange = tel != null && tel.lastActiveDate in dateSet && tel.rTotalAttempts > 0
                val studiedInRange = w.lastStudiedTime > 0L && StudyTelemetryRepository.formatDateStr(w.lastStudiedTime) in dateSet
                val isDemoted = w.studyStatus != 3 && WordbookRepository.isDemotedUnitId(w.chapterId)
                practicedInRange || studiedInRange || isDemoted
            }
            .distinctBy { it.word.trim().lowercase(Locale.US) }

        for (w in rWordsForExport) {
            val wl = w.word.trim().lowercase(Locale.US)
            val tel = wordTelemetry[wl]
            val unitLabel = sanitize(unitLabelOf(w, activeChapters))
            val dayStr = when {
                w.studyStatus == 3 -> "DONE"
                w.finalStreak >= 1 && w.stage2Done -> StudyTelemetryConstants.STAGE_DAY_3
                w.stage2Done -> StudyTelemetryConstants.STAGE_DAY_2
                else -> StudyTelemetryConstants.STAGE_DAY_1
            }
            val histMistakes = mistakeCountByWord[wl] ?: 0
            val rErr = maxOf(tel?.rErrorCount ?: 0, histMistakes)
            val stageMinAttempts = when {
                w.studyStatus == 3 -> 3
                w.finalStreak >= 1 && w.stage2Done -> 2
                w.stage2Done -> 2
                w.stage1Done || w.studyStatus >= 1 -> 1
                else -> 0
            }
            val rTot = maxOf(tel?.rTotalAttempts ?: 0, rErr + stageMinAttempts)
            val topDistractor = distractorFreqByWord[wl]
                ?.maxByOrNull { it.value }
                ?.key
                ?.let { sanitize(it) }
                ?: "-"
            val avgRtStr = if (tel != null && tel.rRtCount > 0 && tel.rRtSumMs > 0L) {
                (tel.rRtSumMs.toDouble() / tel.rRtCount.toDouble()).roundToInt().toString()
            } else {
                "-"
            }
            val statusStr = when {
                w.studyStatus == 3 -> StudyTelemetryConstants.STATUS_MASTERED
                WordbookRepository.isDemotedUnitId(w.chapterId) -> StudyTelemetryConstants.STATUS_REQUEUE
                w.studyStatus >= 1 || rTot > 0 -> StudyTelemetryConstants.STATUS_LEARNING
                else -> StudyTelemetryConstants.STATUS_NEW
            }

            sb.append(
                listOf(
                    sanitize(w.word),
                    unitLabel,
                    dayStr,
                    rTot.toString(),
                    rErr.toString(),
                    topDistractor,
                    avgRtStr,
                    statusStr
                ).joinToString("|")
            ).append('\n')
        }

        // 区块 6: RECENT_ERROR_LOG (严格 8 列, DESC LIMIT 200)
        sb.append("// ===== RECENT_ERROR_LOG =====\n")
        sb.append("// 日期时间|轨道|阶段|组内序号/总词数|英文|错因|用户输入或误选|正确参考\n")
        for (ev in errorEvents) {
            val posInBatch = "${ev.itemIndex.coerceAtLeast(1)}/${ev.batchSize.coerceAtLeast(1)}"
            sb.append(
                listOf(
                    fmtDateTime(ev.eventTs),
                    sanitize(ev.track),
                    sanitize(ev.stage),
                    posInBatch,
                    sanitize(ev.word),
                    sanitize(ev.errType),
                    sanitize(ev.userInput),
                    sanitize(ev.correctRef)
                ).joinToString("|")
            ).append('\n')
        }

        val content = sb.toString()
        val errors = validateReportFormat(content)

        StudyReportExportResult(
            fileName = fileName,
            content = content,
            selectedDaysCount = sortedDates.size,
            sessionCount = sessions.size,
            errorLogCount = errorEvents.size,
            activeDays = activeDays,
            streakDays = streakDays,
            totalMinutes = totalMinutes,
            wSessions = wSessionsList.size,
            rSessions = rSessionsList.size,
            wFinalPassRateText = wFinalPassRateText,
            rCyclePassRateText = rCyclePassRateText,
            pendingW = pendingWNow,
            pendingR = pendingRNow,
            formatValidationPassed = errors.isEmpty(),
            validationErrors = errors
        )
    }

    /**
     * 导出前格式硬自检：逐行校验 6 大区块精确列数（2 / 12 / 22 / 12 / 8 / 8）、无 null/NaN/Infinity/空列
     */
    fun validateReportFormat(content: String): List<String> {
        val expectedPipesBySection = mapOf(
            "REPORT_META" to 1,
            "DAILY_SUMMARY" to 11,
            "SESSION_LOG" to 21,
            "TRACK_W_STATS" to 11,
            "TRACK_R_STATS" to 7,
            "RECENT_ERROR_LOG" to 7
        )
        val errors = mutableListOf<String>()
        var currentSection: String? = null
        val seenSections = mutableSetOf<String>()

        content.split('\n').forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEachIndexed
            if (trimmed.startsWith("// ===== ") && trimmed.endsWith(" =====")) {
                val secName = trimmed.removePrefix("// ===== ").removeSuffix(" =====").trim()
                currentSection = secName
                seenSections.add(secName)
                return@forEachIndexed
            }
            if (trimmed.startsWith("//")) return@forEachIndexed

            val sec = currentSection ?: return@forEachIndexed
            val expectedPipes = expectedPipesBySection[sec] ?: return@forEachIndexed
            val actualPipes = trimmed.count { it == '|' }
            if (actualPipes != expectedPipes) {
                errors.add("第 ${idx + 1} 行 [$sec] 分隔符数异常: 期望 $expectedPipes, 实际 $actualPipes")
            }
            if (trimmed.contains("||") || trimmed.startsWith("|") || trimmed.endsWith("|")) {
                errors.add("第 ${idx + 1} 行 [$sec] 存在空列")
            }
            val cols = trimmed.split('|')
            if (cols.any { c ->
                    val cl = c.trim().lowercase(Locale.US)
                    cl == "null" || cl == "nan" || cl == "infinity"
                }
            ) {
                errors.add("第 ${idx + 1} 行 [$sec] 含有非法字面量 null/NaN/Infinity")
            }
        }

        expectedPipesBySection.keys.forEach { req ->
            if (req !in seenSections) {
                errors.add("缺少必需区块: $req")
            }
        }
        return errors
    }
}
