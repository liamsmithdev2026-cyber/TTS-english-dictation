package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLogRepository
import com.k2fsa.sherpa.onnx.dictation.repository.ErrorEventEntity
import com.k2fsa.sherpa.onnx.dictation.repository.ReadingMistakeRepository
import com.k2fsa.sherpa.onnx.dictation.repository.StudySessionEntity
import com.k2fsa.sherpa.onnx.dictation.repository.StudyTelemetryConstants
import com.k2fsa.sherpa.onnx.dictation.repository.StudyTelemetryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class StudyReportExportResult(
    val fileName: String,
    val content: String,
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
 * 严格遵循 UTF-8 无 BOM、\n 换行、半角 '|' 分隔、固定 6 区块列数 2 / 12 / 22 / 12 / 8 / 8、无 null/NaN/Infinity/空列。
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

    suspend fun generateReport(
        context: Context,
        repository: WordbookRepository,
        startDateStr: String,
        endDateStr: String
    ): StudyReportExportResult = withContext(Dispatchers.IO) {
        val safeStart = if (startDateStr <= endDateStr) startDateStr else endDateStr
        val safeEnd = if (startDateStr <= endDateStr) endDateStr else startDateStr
        val fileName = if (safeStart == safeEnd) {
            "study_report_${safeStart}.txt"
        } else {
            "study_report_${safeStart}_to_${safeEnd}.txt"
        }

        val currentWb = repository.currentWordbookFlow.value
        val bookTitle = sanitize(currentWb?.title ?: "未选择词书")
        val currentWords = if (currentWb != null) repository.getWords(currentWb.id) else emptyList()
        val globalReadingWords = repository.getAllGlobalReadingWords()
        val totalBookWords = currentWords.size
        val masteredBookWords = currentWords.count { it.studyStatus == 3 }
        val bookProgressStr = if (totalBookWords > 0) {
            "$masteredBookWords/$totalBookWords (${fmtPct(masteredBookWords, totalBookWords)})"
        } else {
            "0/0 (0.0%)"
        }

        val sessions = StudyTelemetryRepository.querySessionsInRange(context, safeStart, safeEnd)
        val errorEvents = StudyTelemetryRepository.queryRecentErrorEvents(context, safeStart, safeEnd, limit = 200)
        val wordTelemetry = StudyTelemetryRepository.queryAllWordTelemetry(context)
        val backlogSnapshots = StudyTelemetryRepository.queryBacklogSnapshots(context, safeStart, safeEnd)
        val dailyLogs = DailyStudyLogRepository.getLogsForDateRange(context, safeStart, safeEnd)
        val streakDays = DailyStudyLogRepository.getConsecutiveStreakDays(context)
        val (pendingWNow, pendingRNow) = StudyTelemetryRepository.queryPendingBacklog(
            context = context,
            repository = repository,
            updateSnapshot = true
        )

        // 活跃日集合：来自会话或 daily_study_logs 中有时长/词数的自然日
        val activeDateSet = sortedSetOf<String>()
        sessions.forEach { activeDateSet.add(it.dateStr) }
        dailyLogs.forEach { (dStr, log) ->
            if (log.totalCount > 0 || log.studySeconds > 0) {
                activeDateSet.add(dStr)
            }
        }
        val activeDays = activeDateSet.size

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
        sb.append("// 导出范围: ").append(safeStart).append(" ~ ").append(safeEnd).append('\n')
        sb.append("// ========================================================\n")

        // 区块 1: REPORT_META (2 列)
        sb.append("// ===== REPORT_META =====\n")
        sb.append("period|").append(safeStart).append(" ~ ").append(safeEnd).append('\n')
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
        val sessionsByDate = sessions.groupBy { it.dateStr }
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
            val dayPendingW = snap?.pendingWCount ?: if (d == StudyTelemetryRepository.formatDateStr(System.currentTimeMillis())) pendingWNow else 0
            val dayPendingR = snap?.pendingRCount ?: if (d == StudyTelemetryRepository.formatDateStr(System.currentTimeMillis())) pendingRNow else 0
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

        // 区块 3: SESSION_LOG (22 列)
        sb.append("// ===== SESSION_LOG =====\n")
        for (s in sessions) {
            val durMin = fmtDurationMin(s.startTs, s.endTs)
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
            val extra = if (s.calibNote.isNotBlank() && s.calibNote != "-") {
                "$extraBase;calib=${sanitize(s.calibNote)}"
            } else {
                extraBase
            }

            sb.append(
                listOf(
                    fmtDateTime(s.startTs),
                    durMin.toString(),
                    sanitize(s.track),
                    sanitize(s.route),
                    sanitize(s.stage),
                    sanitize(s.modality),
                    sanitize(s.unitRange),
                    s.batchSize.toString(),
                    passStr,
                    reqStr,
                    passRateStr,
                    s.newlyMasteredCnt.coerceAtLeast(0).toString(),
                    fmtFloat2(s.avgWordLen),
                    fmtIntOrDash(s.gapSinceLastMin),
                    s.pendingBefore.coerceAtLeast(0).toString(),
                    ttsStr,
                    s.replayCnt.coerceAtLeast(0).toString(),
                    s.pauseCnt.coerceAtLeast(0).toString(),
                    fmtIntOrDash(s.rtMedianMs),
                    fmtIntOrDash(s.rtP90Ms),
                    sanitize(s.wordbookTitle.ifBlank { bookTitle }),
                    extra
                ).joinToString("|")
            ).append('\n')
        }

        // 区块 4: TRACK_W_STATS (12 列)
        sb.append("// ===== TRACK_W_STATS =====\n")
        val wWordsForExport = currentWords
            .filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_WRITE }
            .filter { w ->
                val wl = w.word.trim().lowercase(Locale.US)
                val tel = wordTelemetry[wl]
                val practicedInRange = tel != null && tel.lastActiveDate in safeStart..safeEnd
                val studiedInRange = w.lastStudiedTime > 0L && StudyTelemetryRepository.formatDateStr(w.lastStudiedTime) in safeStart..safeEnd
                val isRequeueNow = w.studyStatus != 3 && (w.isInFinalCheck || w.hadMistake || w.wordErrorCount > 0 || w.errorCount > 0)
                practicedInRange || studiedInRange || isRequeueNow
            }
            .distinctBy { it.word.trim().lowercase(Locale.US) }

        for (w in wWordsForExport) {
            val wl = w.word.trim().lowercase(Locale.US)
            val tel = wordTelemetry[wl]
            val statusStr = when {
                w.studyStatus == 3 -> StudyTelemetryConstants.STATUS_MASTERED
                w.isInFinalCheck || w.hadMistake || w.wordErrorCount > 0 || w.errorCount > 0 -> StudyTelemetryConstants.STATUS_REQUEUE
                w.studyStatus >= 1 -> StudyTelemetryConstants.STATUS_LEARNING
                else -> StudyTelemetryConstants.STATUS_NEW
            }
            val lastRoute = sanitize(tel?.lastRoute ?: StudyTelemetryConstants.ROUTE_DICT_ONLY)
            val wTot = maxOf(w.dictationTotalCount, tel?.wTotalAttempts ?: 0)
            val wPass = tel?.wPassCount ?: 0
            val wFinalReq = tel?.wFinalRequeueCount ?: 0
            val wBlank = tel?.wBlankCount ?: 0
            val spellErr = maxOf(w.wordErrorCount, w.errorCount)
            val snapSpell = sanitize(w.lastWrongSpelling)
            val snapPos = sanitize(w.lastWrongPos)
            val snapMean = sanitize(w.lastWrongMeaning)
            val errSnap = "$snapSpell / $snapPos / $snapMean"
            val lastDate = when {
                tel != null && tel.lastActiveDate.isNotBlank() -> tel.lastActiveDate
                w.lastStudiedTime > 0L -> StudyTelemetryRepository.formatDateStr(w.lastStudiedTime)
                else -> "-"
            }

            sb.append(
                listOf(
                    sanitize(w.word),
                    statusStr,
                    lastRoute,
                    wTot.toString(),
                    wPass.toString(),
                    wFinalReq.toString(),
                    spellErr.toString(),
                    w.posErrorCount.toString(),
                    w.meaningErrorCount.toString(),
                    wBlank.toString(),
                    errSnap,
                    lastDate
                ).joinToString("|")
            ).append('\n')
        }

        // 区块 5: TRACK_R_STATS (8 列)
        sb.append("// ===== TRACK_R_STATS =====\n")
        val distractorFreqByWord = HashMap<String, HashMap<String, Int>>()
        for (ev in errorEvents) {
            if (ev.track == StudyTelemetryConstants.TRACK_R && ev.distractorWord.isNotBlank() && ev.distractorWord != "-") {
                val wl = ev.word.trim().lowercase(Locale.US)
                val bucket = distractorFreqByWord.getOrPut(wl) { HashMap() }
                bucket[ev.distractorWord] = (bucket[ev.distractorWord] ?: 0) + 1
            }
        }
        for (rm in ReadingMistakeRepository.mistakesFlow.value) {
            if (rm.wrongOptionText.isNotBlank() && !rm.wrongOptionText.contains("不认识")) {
                val wl = rm.word.trim().lowercase(Locale.US)
                val bucket = distractorFreqByWord.getOrPut(wl) { HashMap() }
                val cleanOpt = sanitize(rm.wrongOptionText)
                if (cleanOpt != "-") {
                    bucket[cleanOpt] = (bucket[cleanOpt] ?: 0) + 1
                }
            }
        }

        val rWordsSource: List<WordItem> = globalReadingWords.ifEmpty {
            currentWords.filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ }
        }
        val rWordsForExport = rWordsSource
            .filter { w ->
                val wl = w.word.trim().lowercase(Locale.US)
                val tel = wordTelemetry[wl]
                val practicedInRange = tel != null && tel.lastActiveDate in safeStart..safeEnd && tel.rTotalAttempts > 0
                val studiedInRange = w.lastStudiedTime > 0L && StudyTelemetryRepository.formatDateStr(w.lastStudiedTime) in safeStart..safeEnd
                val isDemoted = w.studyStatus != 3 && WordbookRepository.isDemotedUnitId(w.chapterId)
                practicedInRange || studiedInRange || isDemoted
            }
            .distinctBy { it.word.trim().lowercase(Locale.US) }

        for (w in rWordsForExport) {
            val wl = w.word.trim().lowercase(Locale.US)
            val tel = wordTelemetry[wl]
            val dayStr = when {
                w.studyStatus == 3 -> "DONE"
                w.finalStreak >= 1 && w.stage2Done -> StudyTelemetryConstants.STAGE_DAY_3
                w.stage2Done -> StudyTelemetryConstants.STAGE_DAY_2
                else -> StudyTelemetryConstants.STAGE_DAY_1
            }
            val rTot = tel?.rTotalAttempts ?: 0
            val rErr = tel?.rErrorCount ?: 0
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
            val lastDate = when {
                tel != null && tel.lastActiveDate.isNotBlank() -> tel.lastActiveDate
                w.lastStudiedTime > 0L -> StudyTelemetryRepository.formatDateStr(w.lastStudiedTime)
                else -> "-"
            }

            sb.append(
                listOf(
                    sanitize(w.word),
                    dayStr,
                    rTot.toString(),
                    rErr.toString(),
                    topDistractor,
                    avgRtStr,
                    if (w.studyStatus == 3) "MASTERED" else if (WordbookRepository.isDemotedUnitId(w.chapterId)) "REQUEUE" else "ACTIVE",
                    lastDate
                ).joinToString("|")
            ).append('\n')
        }

        // 区块 6: RECENT_ERROR_LOG (8 列, DESC LIMIT 200)
        sb.append("// ===== RECENT_ERROR_LOG =====\n")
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
