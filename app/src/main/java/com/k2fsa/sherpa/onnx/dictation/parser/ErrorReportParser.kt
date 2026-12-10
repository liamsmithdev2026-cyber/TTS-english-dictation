package com.k2fsa.sherpa.onnx.dictation.parser

import android.content.Context
import com.k2fsa.sherpa.onnx.dictation.engine.OfflineDictionaryEngine
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.DictationHistoryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ErrorReportSummary(
    val totalErrorCount: Int,
    val passedWordsCount: Int,
    val batchIndex: Int,
    val errorItems: List<WordItem>
)

object ErrorReportParser {

    /**
     * 解析上传的 .txt 或剪贴板文本中的错词
     * 支持 #ERROR_TXT_V1 标签规范，同时对普通序号/列表符号具备高容错性
     */
    fun parseErrorWords(rawText: String): List<String> {
        val lines = rawText.lines()
        val errorWords = mutableListOf<String>()
        val seen = mutableSetOf<String>()

        var isInsideTag = false
        val hasExplicitTag = lines.any { it.trim().startsWith("#ERROR", ignoreCase = true) }

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("//")) continue

            if (line.startsWith("#ERROR", ignoreCase = true)) {
                isInsideTag = true
                continue
            }

            // 如果存在显式标签，则只采集标签之后的词；若没有显式标签，则扫描所有行
            if (hasExplicitTag && !isInsideTag) {
                continue
            }

            // 清洗行首可能存在的 "1. ", "- ", "* "、括号序号等
            var cleaned = line.replace(Regex("""^[\d\.\-\*\•\(\)\[\]\s]+"""), "").trim()

            // 去除末尾的标点符号或中文注释 (例如 "accustom (拼写错误)" -> "accustom")
            val spaceOrParenIndex = cleaned.indexOfFirst { it == ' ' || it == '(' || it == '（' || it == '\t' || it == '[' }
            if (spaceOrParenIndex > 0) {
                cleaned = cleaned.substring(0, spaceOrParenIndex).trim()
            }

            // 仅提取纯英文字符串 (允许连字符和撇号)
            if (cleaned.matches(Regex("""^[a-zA-Z\s\-']+$""")) && cleaned.isNotBlank()) {
                val lower = cleaned.lowercase()
                if (seen.add(lower)) {
                    errorWords.add(cleaned)
                }
            }
        }

        return errorWords
    }

    /**
     * 执行三路全自动联动标记与入库
     */
    suspend fun applyErrorReport(
        context: Context,
        repository: WordbookRepository,
        wordbookId: String,
        sessionId: String?,
        errorWords: List<String>
    ): ErrorReportSummary = withContext(Dispatchers.IO) {
        val allWords = repository.getWords(wordbookId).toMutableList()
        val errorSet = errorWords.map { it.trim().lowercase() }.toSet()

        val updatedErrorItems = mutableListOf<WordItem>()
        var passedCount = 0
        val now = System.currentTimeMillis()

        // 1. 第一路：更新单词错误档案与遗忘曲线 (errorCount + 1, ebbinghausStage = 0, isFavorite = true)
        for (i in allWords.indices) {
            val w = allWords[i]
            val lower = w.word.trim().lowercase()
            if (errorSet.contains(lower)) {
                val updated = w.copy(
                    errorCount = w.errorCount + 1,
                    ebbinghausStage = 0, // 重置阶段，明早召回
                    isFavorite = true,   // 加入生词本
                    lastErrorTime = now,
                    lastStudiedTime = now
                )
                allWords[i] = updated
                updatedErrorItems.add(updated)
            }
        }

        // 2. 第二路：若关联了本次听写快照，其它全对的词推进遗忘曲线 (ebbinghausStage + 1)
        if (!sessionId.isNullOrBlank()) {
            val session = DictationHistoryRepository.getSessionById(sessionId)
            if (session != null) {
                val sessionWordSet = session.words.map { it.trim().lowercase() }.toSet()
                for (i in allWords.indices) {
                    val w = allWords[i]
                    val lower = w.word.trim().lowercase()
                    if (sessionWordSet.contains(lower) && !errorSet.contains(lower)) {
                        val nextStage = (w.ebbinghausStage + 1).coerceAtMost(5)
                        allWords[i] = w.copy(
                            studyStatus = 2,
                            ebbinghausStage = nextStage,
                            lastStudiedTime = now
                        )
                        passedCount++
                    }
                }
            }
        }

        // 保存更新后的单词列表
        repository.batchUpdateWords(wordbookId, allWords)

        // 3. 第三路：生成今日复习批次喂给【复习】卡片
        val errorBatchRecord = DictationHistoryRepository.recordErrorBatch(
            context = context,
            sessionId = sessionId,
            errorWords = errorWords
        )

        // 如果未命中词书中的单词（例如用户在 TXT 里写了词书外单词），通过离线词典为报告单自动补全释义
        for (errWord in errorWords) {
            val matched = updatedErrorItems.any { it.word.equals(errWord, ignoreCase = true) }
            if (!matched) {
                val dictEntry = OfflineDictionaryEngine.lookup(errWord)
                val phantomItem = WordItem(
                    word = errWord,
                    meaning = dictEntry?.meaning ?: "自定义错词",
                    chapterId = "",
                    chapterName = "外部批改导入",
                    errorCount = 1
                )
                updatedErrorItems.add(phantomItem)
            }
        }

        ErrorReportSummary(
            totalErrorCount = errorWords.size,
            passedWordsCount = passedCount,
            batchIndex = errorBatchRecord.batchIndexToday,
            errorItems = updatedErrorItems
        )
    }
}
