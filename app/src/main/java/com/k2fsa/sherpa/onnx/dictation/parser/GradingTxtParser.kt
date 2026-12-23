package com.k2fsa.sherpa.onnx.dictation.parser

import android.content.Context
import com.k2fsa.sherpa.onnx.dictation.engine.AutoFamiliarPromotionEngine
import com.k2fsa.sherpa.onnx.dictation.engine.ChannelMode
import com.k2fsa.sherpa.onnx.dictation.engine.FinalVerificationProcessor
import com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine
import com.k2fsa.sherpa.onnx.dictation.engine.WeightedEbbinghausCalculator
import com.k2fsa.sherpa.onnx.dictation.model.DisplaySettingsRepository
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.DictationHistoryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.LexiconDatabaseRepository
import com.k2fsa.sherpa.onnx.dictation.repository.StudyTelemetryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 细粒度三维批改项：单词/短语、词性、中文意思
 */
data class GradingWordItem(
    val word: String,
    val isWordCorrect: Boolean,
    val pos: String = "",
    val isPosCorrect: Boolean = true,
    val meaning: String = "",
    val isMeaningCorrect: Boolean = true,
    val isAllCorrect: Boolean = (isWordCorrect && isPosCorrect && isMeaningCorrect),
    val errorReasons: List<String> = emptyList(),
    val errorTag: String = "",
    val historicalWordErrorCount: Int = 0,
    val historicalPosErrorCount: Int = 0,
    val historicalMeaningErrorCount: Int = 0,
    val historicalDictationTotal: Int = 0,
    val consecutiveCorrectCount: Int = 0,
    val isNewlyPromotedToFamiliar: Boolean = false,
    val promotionReason: String = "",
    val userWrongWord: String = "",
    val highlightBoldPart: String = "",
    val userWrongPos: String = "",
    val userWrongMeaning: String = "",
    val errorExplanation: String = ""
)

data class GradingReportResult(
    val totalCount: Int,
    val correctCount: Int,
    val errorCount: Int,
    val items: List<GradingWordItem>,
    val errorWordsList: List<String>,
    val promotedCount: Int = 0,
    val enteredFinalCheckCount: Int = 0,
    val finalCheckPassedCount: Int = 0,
    val finalCheckFailedCount: Int = 0,
    val dbLearnedCount: Int = 0,
    val channelMode: ChannelMode = ChannelMode.NORMAL,
    val streakUpdatedCount: Int = 0,
    val newErrorCount: Int = 0,
    val interceptedCount: Int = 0,
    val interceptedItems: List<Pair<String, Int>> = emptyList(),
    val crossBookMatchedTitles: List<String> = emptyList()
)

data class GradingSyntaxErrorLine(
    val lineNumber: Int,
    val rawLine: String,
    val reason: String
)

data class StrictGradingValidationResult(
    val isValid: Boolean,
    val parsedResult: GradingReportResult,
    val errorSummaryTitle: String = "",
    val errorDetailMessage: String = "",
    val looksLikeWordbookFile: Boolean = false,
    val invalidLines: List<GradingSyntaxErrorLine> = emptyList()
)

object GradingTxtParser {

    /**
     * 判断状态判定标识符是否为 TRUE (支持：对、正确、1、√、true、yes、Y)
     */
    fun isStatusTrue(raw: String): Boolean {
        val s = raw.trim().lowercase()
        return s in listOf("对", "正确", "1", "√", "v", "true", "yes", "y", "t", "ok", "pass")
    }

    /**
     * 判断状态判定标识符是否为 FALSE (支持：错、错误、0、×、x、false、no、N)
     */
    fun isStatusFalse(raw: String): Boolean {
        val s = raw.trim().lowercase()
        return s in listOf("错", "错误", "0", "×", "x", "false", "no", "n", "f", "fail")
    }

    data class StatusParseResult(
        val isCorrect: Boolean,
        val wrongInput: String = ""
    )

    fun isExplicitStatusToken(rawPart: String): Boolean {
        val s = rawPart.trim()
        if (s.isEmpty()) return false
        val parenIdx = s.indexOfAny(charArrayOf('(', '（'))
        val statusToken = if (parenIdx >= 0) s.substring(0, parenIdx).trim() else s
        return statusToken.isNotEmpty() && (isStatusTrue(statusToken) || isStatusFalse(statusToken))
    }

    private fun isValidEnglishTarget(raw: String): Boolean {
        val s = raw.trim()
        if (s.isEmpty() || s.length > 80) return false
        if (!s.any { it in 'a'..'z' || it in 'A'..'Z' }) return false
        if (Regex("""[\u4e00-\u9fa5]""").containsMatchIn(s)) return false
        if (s.any { it in charArrayOf('{', '}', '<', '>', '=', '\\', '\t', ';') }) return false
        val words = s.split(Regex("\\s+")).filter { it.isNotBlank() }
        return words.size in 1..8
    }

    private val PURE_POS_TOKEN_REGEX = Regex("""^(n|v|vt|vi|adj|a|adv|ad|prep|conj|pron|art|num|int|interj|aux|phr|phrase|idiom)\.?$""", RegexOption.IGNORE_CASE)

    /**
     * 将三段式行按 "/" 切分为 [单词段, 词性段, 意思段]，同时兼容词性段内部包含 "/" 的多词性写法（如 "n./v.|对||"）
     */
    private fun splitGradingSegmentBlocks(line: String): List<String> {
        val raw = line.split("/").map { it.trim() }
        if (raw.size <= 3) return raw
        val merged = mutableListOf<String>()
        var i = 0
        while (i < raw.size) {
            val cur = raw[i]
            if (i + 1 < raw.size && !cur.contains("|") && PURE_POS_TOKEN_REGEX.matches(cur)) {
                val next = raw[i + 1]
                val nextFirst = next.substringBefore("|").trim()
                if (PURE_POS_TOKEN_REGEX.matches(nextFirst) || next.startsWith("|")) {
                    var combined = "$cur/$next"
                    i += 2
                    while (i < raw.size && !combined.contains("|") && !raw[i].contains("|")) {
                        combined += "/${raw[i]}"
                        i++
                    }
                    if (i < raw.size && !combined.contains("|") && raw[i].contains("|")) {
                        combined += "/${raw[i]}"
                        i++
                    }
                    merged.add(combined)
                    continue
                }
            }
            merged.add(cur)
            i++
        }
        return merged
    }

    /**
     * 严格按规则解析单行批改文本：
     * - 单词必须为 `/` 三段式且三段均明确包含 `|对` 或 `|错` 标记
     * - 短语必须为 `标准短语|标准意思|对或错|...`（或严格三段式）且明确包含 `对`/`错` 标记
     * 返回 Pair(有效项, 错误提示)；若错误提示非空则判定本行语法不合法。
     */
    fun parseLineStrictly(rawLine: String): Pair<GradingWordItem?, String?> {
        val line = rawLine.removePrefix("\uFEFF").trim()
        if (line.isEmpty() || line.startsWith("#") || line.startsWith("//") || line.startsWith("```")) {
            return null to null
        }

        if (line.any { it in charArrayOf('{', '}', '<', '>') }) {
            return null to "包含 JSON/HTML/代码等非法符号，非标准批改内容"
        }

        if (!line.contains("|")) {
            return null to "缺少管道分隔符 | ，不符合批改语法"
        }

        if (line.contains("/")) {
            val rawBlocks = splitGradingSegmentBlocks(line)
            if (rawBlocks.size < 3) {
                return null to "词条缺少 `/` 三段结构（必须按：单词段/词性段/意思段 格式）"
            }

            val wordParts = rawBlocks[0].split("|").map { it.trim() }
            val rawWord = wordParts.getOrNull(0) ?: ""
            if (!isValidEnglishTarget(rawWord)) {
                return null to "首段不是有效英文单词或短语：\"$rawWord\""
            }
            val wordStatusRaw = wordParts.getOrNull(1) ?: ""
            if (!isExplicitStatusToken(wordStatusRaw)) {
                return null to "单词段缺少明确的“|对”或“|错”状态标记"
            }

            val posParts = rawBlocks[1].split("|").map { it.trim() }
            val posStatusRaw = posParts.getOrNull(1) ?: ""
            if (posParts.size < 2 || !isExplicitStatusToken(posStatusRaw)) {
                return null to "词性段缺少明确的“|对”或“|错”状态标记"
            }

            val meaningParts = rawBlocks[2].split("|").map { it.trim() }
            val meaningStatusRaw = meaningParts.getOrNull(1) ?: ""
            if (meaningParts.size < 2 || !isExplicitStatusToken(meaningStatusRaw)) {
                return null to "意思段缺少明确的“|对”或“|错”状态标记"
            }

            val parsed = parseLineFromBlocks(rawBlocks)
                ?: return null to "三段式批改格式解析失败"
            return parsed to null
        } else {
            val parts = line.split("|").map { it.trim() }
            val rawWord = parts.getOrNull(0) ?: ""
            if (!isValidEnglishTarget(rawWord)) {
                return null to "首列不是有效英文词条：\"$rawWord\""
            }
            if (!rawWord.contains(" ")) {
                return if (parts.size == 2) {
                    null to "疑似【词书导入】两栏格式（缺少 `/` 三段及“|对/错”标记）"
                } else {
                    null to "单个单词必须使用 `/` 三段式格式：单词|对/词性|对/意思|对"
                }
            }
            if (parts.size < 3) {
                return null to "短语批改必须至少包含 3 列：标准短语|标准意思|对或错"
            }
            if (!isExplicitStatusToken(parts[2])) {
                return null to "短语第 3 列必须明确填写“对”或“错”（当前为：\"${parts[2]}\"）"
            }
            val parsed = parseLine(line)
                ?: return null to "短语批改行格式无效"
            return parsed to null
        }
    }

    /**
     * 通道一 / 通道二 严格语法预检器：
     * 若存在任何非注释/非空行不符合批改规范，或有效批改条数为 0，直接拒绝导入！
     */
    fun validateAndParseGradingTextStrict(text: String): StrictGradingValidationResult {
        val lines = text.lines()
        val validItems = mutableListOf<GradingWordItem>()
        val invalidLines = mutableListOf<GradingSyntaxErrorLine>()
        var looksLikeWordbookCount = 0

        lines.forEachIndexed { idx, raw ->
            val trimmed = raw.removePrefix("\uFEFF").trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//") || trimmed.startsWith("```")) {
                return@forEachIndexed
            }
            val (item, errReason) = parseLineStrictly(trimmed)
            if (errReason != null) {
                if (errReason.contains("词书") || (!trimmed.contains("/") && trimmed.split("|").size == 2)) {
                    looksLikeWordbookCount++
                }
                invalidLines.add(
                    GradingSyntaxErrorLine(
                        lineNumber = idx + 1,
                        rawLine = trimmed.take(64),
                        reason = errReason
                    )
                )
            } else if (item != null) {
                validItems.add(item)
            }
        }

        val total = validItems.size
        val correct = validItems.count { it.isAllCorrect }
        val error = total - correct
        val errorWords = validItems.filter { !it.isAllCorrect }.map { it.word }
        val emptyReport = GradingReportResult(
            totalCount = total,
            correctCount = correct,
            errorCount = error,
            items = validItems,
            errorWordsList = errorWords
        )

        if (validItems.isEmpty() && invalidLines.isEmpty()) {
            return StrictGradingValidationResult(
                isValid = false,
                parsedResult = emptyReport,
                errorSummaryTitle = "内容为空，未导入任何数据",
                errorDetailMessage = "未检测到任何有效批改词条（仅发现空行、# 标题或注释）。请先通过 AI 生成批改文本后再上传。"
            )
        }

        if (invalidLines.isNotEmpty()) {
            val looksWordbook = looksLikeWordbookCount > 0 && looksLikeWordbookCount * 2 >= invalidLines.size
            val detail = if (looksWordbook) {
                "检测到您上传的似乎是【词书导入文件】（或无关普通文本），而非错题批改结果！请勿在错题批改通道上传词书，若需导入新词书请前往首页【导入 TXT 词书】。"
            } else {
                "共发现 ${invalidLines.size} 行不符合标准批改语法规则，为防止污染词库与错题统计，本次已拦截且未写入任何数据。请检查输入内容或上传位置是否正确。"
            }
            return StrictGradingValidationResult(
                isValid = false,
                parsedResult = emptyReport,
                errorSummaryTitle = "批改文本语法错误 · 已拦截导入",
                errorDetailMessage = detail,
                looksLikeWordbookFile = looksWordbook,
                invalidLines = invalidLines
            )
        }

        return StrictGradingValidationResult(
            isValid = true,
            parsedResult = emptyReport
        )
    }

    /**
     * 高容错状态与错写内容提取器：
     * 识别 [错(prevade)] 或 [0(prevade)] 或 [错(未写)] 或单纯的 [错] / [对]
     */
    fun parseStatusAndWrongInput(rawPart: String): StatusParseResult {
        val s = rawPart.trim()
        val parenRegex = Regex("""[\(（](.*?)[\)）]""")
        val match = parenRegex.find(s)
        val wrongContent = match?.groupValues?.get(1)?.trim() ?: ""
        val statusToken = if (match != null) {
            s.substring(0, match.range.first).trim()
        } else {
            s
        }
        val isFalse = isStatusFalse(statusToken) || s.contains("错") || s.contains("0") ||
                s.contains("×") || s.contains("x") || s.contains("false") || s.contains("fail")
        val isTrue = !isFalse && (isStatusTrue(statusToken) || s.contains("对") || s.contains("1") ||
                s.contains("√") || s.contains("true") || s.contains("pass") || s.contains("ok"))
        val isCorrect = if (isFalse) false else (isTrue || statusToken.isBlank())
        return StatusParseResult(
            isCorrect = isCorrect,
            wrongInput = if (!isCorrect) wrongContent else ""
        )
    }

    private fun parseLineFromBlocks(rawBlocks: List<String>): GradingWordItem? {
        if (rawBlocks.isEmpty()) return null
        val block1 = rawBlocks[0]
        val wordParts = block1.split("|").map { it.trim() }
        val rawWord = wordParts[0].trim()
        if (rawWord.isBlank()) return null

        val isPhrase = rawWord.contains(" ")

        if (isPhrase) {
            var meaning = ""
            var isMeaningCorrect = true
            var userWrongMeaning = ""
            var errorExplanation = ""

            val meaningfulBlocks = rawBlocks.filter { it.isNotEmpty() }
            if (meaningfulBlocks.size >= 2) {
                val lastBlock = meaningfulBlocks.last()
                val mParts = lastBlock.split("|").map { it.trim() }
                if (mParts.size > 1) {
                    meaning = mParts[0]
                    val stRes = parseStatusAndWrongInput(mParts[1])
                    isMeaningCorrect = stRes.isCorrect
                    userWrongMeaning = if (mParts.size > 2 && mParts[2].isNotBlank()) mParts[2] else stRes.wrongInput
                    if (mParts.size > 3) {
                        errorExplanation = mParts.drop(3).joinToString("|").trim()
                    }
                } else {
                    val token = mParts[0]
                    val stRes = parseStatusAndWrongInput(token)
                    if (isStatusTrue(token) || isStatusFalse(token) || token.contains("(") || token.contains("（")) {
                        isMeaningCorrect = stRes.isCorrect
                        userWrongMeaning = stRes.wrongInput
                    } else {
                        meaning = token
                    }
                }
            } else if (wordParts.size > 1) {
                val stRes = parseStatusAndWrongInput(wordParts[1])
                isMeaningCorrect = stRes.isCorrect
                userWrongMeaning = if (wordParts.size > 2 && wordParts[2].isNotBlank()) wordParts[2] else stRes.wrongInput
            }

            val formatted = PosAndMeaningFormatter.format(rawWord, "phr.", meaning)
            val reasons = if (!isMeaningCorrect) listOf("意思记错") else emptyList()

            return GradingWordItem(
                word = rawWord,
                isWordCorrect = true,
                pos = "phr.",
                isPosCorrect = true,
                meaning = formatted.meaning.ifBlank { meaning },
                isMeaningCorrect = isMeaningCorrect,
                isAllCorrect = isMeaningCorrect,
                errorReasons = reasons,
                errorTag = if (isMeaningCorrect) "" else "⚠️ 意思记错",
                userWrongWord = "",
                highlightBoldPart = "",
                userWrongPos = "",
                userWrongMeaning = userWrongMeaning,
                errorExplanation = errorExplanation
            )
        } else {
            var isWordCorrect = true
            var userWrongWord = ""
            var highlightBoldPart = ""
            if (wordParts.size > 1) {
                val stRes = parseStatusAndWrongInput(wordParts[1])
                isWordCorrect = stRes.isCorrect
                userWrongWord = stRes.wrongInput
            }
            if (wordParts.size > 2 && wordParts[2].isNotBlank()) {
                userWrongWord = wordParts[2]
            }
            if (wordParts.size > 3 && wordParts[3].isNotBlank()) {
                highlightBoldPart = wordParts[3]
            }

            var pos = ""
            var isPosCorrect = true
            var userWrongPos = ""

            var meaning = ""
            var isMeaningCorrect = true
            var userWrongMeaning = ""
            var errorExplanation = ""

            if (rawBlocks.size >= 3) {
                val block2 = rawBlocks[1]
                if (block2.isNotBlank()) {
                    val posParts = block2.split("|").map { it.trim() }
                    pos = posParts[0]
                    if (posParts.size > 1) {
                        val stRes = parseStatusAndWrongInput(posParts[1])
                        isPosCorrect = stRes.isCorrect
                        userWrongPos = stRes.wrongInput
                    }
                    if (posParts.size > 2 && posParts[2].isNotBlank()) {
                        userWrongPos = posParts[2]
                    }
                }

                val block3 = rawBlocks[2]
                if (block3.isNotBlank()) {
                    val meaningParts = block3.split("|").map { it.trim() }
                    meaning = meaningParts[0]
                    if (meaningParts.size > 1) {
                        val stRes = parseStatusAndWrongInput(meaningParts[1])
                        isMeaningCorrect = stRes.isCorrect
                        userWrongMeaning = stRes.wrongInput
                    }
                    if (meaningParts.size > 2 && meaningParts[2].isNotBlank()) {
                        userWrongMeaning = meaningParts[2]
                    }
                    if (meaningParts.size > 3) {
                        errorExplanation = meaningParts.drop(3).joinToString("|").trim()
                    }
                }

                if (errorExplanation.isBlank() && rawBlocks.size > 3) {
                    errorExplanation = rawBlocks.drop(3).filter { it.isNotEmpty() }.joinToString(" / ").trim()
                }
            } else if (rawBlocks.size == 2) {
                val block2 = rawBlocks[1]
                val parts2 = block2.split("|").map { it.trim() }
                val token2 = parts2.getOrNull(0) ?: ""
                val isPosCandidate = token2.isNotBlank() && (
                    token2.endsWith(".") && token2.length <= 6 ||
                    listOf("n", "v", "vt", "vi", "adj", "adv", "prep", "conj", "pron", "art", "num", "int", "phr").contains(token2.lowercase())
                )
                if (isPosCandidate) {
                    pos = token2
                    if (parts2.size > 1) {
                        val stRes = parseStatusAndWrongInput(parts2[1])
                        isPosCorrect = stRes.isCorrect
                        userWrongPos = stRes.wrongInput
                    }
                    if (parts2.size > 2 && parts2[2].isNotBlank()) {
                        userWrongPos = parts2[2]
                    }
                } else {
                    meaning = token2
                    if (parts2.size > 1) {
                        val stRes = parseStatusAndWrongInput(parts2[1])
                        isMeaningCorrect = stRes.isCorrect
                        userWrongMeaning = stRes.wrongInput
                    }
                    if (parts2.size > 2 && parts2[2].isNotBlank()) {
                        userWrongMeaning = parts2[2]
                    }
                    if (parts2.size > 3) {
                        errorExplanation = parts2.drop(3).joinToString("|").trim()
                    }
                }
            }

            val formatted = PosAndMeaningFormatter.format(rawWord, pos, meaning)
            val dbFallback = if (formatted.pos.isBlank() || formatted.meaning.isBlank()) {
                try { LexiconSqliteEngine.lookupSync(rawWord) } catch (_: Exception) { null }
            } else null
            val finalPos = formatted.pos.ifBlank { dbFallback?.pos ?: "" }
            val finalMeaning = formatted.meaning.ifBlank { dbFallback?.meaningZh ?: "" }

            val reasons = mutableListOf<String>()
            if (!isWordCorrect) reasons.add("拼写错")
            if (!isMeaningCorrect) reasons.add("意思记错")
            if (!isPosCorrect) reasons.add("词性记错")

            val isAllCorrect = reasons.isEmpty()
            val errorTag = when {
                isAllCorrect -> ""
                reasons.size >= 2 -> "🚨 拼写/词性/意思多重错误"
                !isWordCorrect -> "❌ 单词拼写错"
                !isMeaningCorrect -> "⚠️ 意思记错"
                !isPosCorrect -> "⚠️ 词性记错"
                else -> "❌ 存在错误"
            }

            return GradingWordItem(
                word = rawWord,
                isWordCorrect = isWordCorrect,
                pos = finalPos,
                isPosCorrect = isPosCorrect,
                meaning = finalMeaning,
                isMeaningCorrect = isMeaningCorrect,
                isAllCorrect = isAllCorrect,
                errorReasons = reasons,
                errorTag = errorTag,
                userWrongWord = userWrongWord,
                highlightBoldPart = highlightBoldPart,
                userWrongPos = userWrongPos,
                userWrongMeaning = userWrongMeaning,
                errorExplanation = errorExplanation
            )
        }
    }

    /**
     * 解析每一行批改文本：
     * 1. 单个单词（不含空格）：三维批改，格式为 单词|单词对不对(错写)/词性|词性对不对(错写)/意思|意思对不对(错写)|错因简析
     * 2. 短语（含空格）：专属规则（短语只识别意思），格式为 短语|意思|意思对不对(错写)|错因简析
     * 100% 向下兼容不带括号与错因的旧格式
     */
    fun parseLine(rawLine: String): GradingWordItem? {
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#") || line.startsWith("//") || line.startsWith("```")) return null

        val hasSlash = line.contains("/")

        if (hasSlash) {
            val rawBlocks = splitGradingSegmentBlocks(line)
            return parseLineFromBlocks(rawBlocks)
        } else {
            // 没有斜杠 /，仅使用管道符 | 分隔
            val parts = line.split("|").map { it.trim() }
            if (parts.isEmpty() || parts[0].isEmpty()) return null

            val rawWord = parts[0]
            val isPhrase = rawWord.contains(" ")

            if (isPhrase) {
                // 【短语专属无斜杠格式】：标准短语|标准意思|对或错|用户写错的意思
                var meaning = ""
                var isMeaningCorrect = true
                var userWrongMeaning = ""
                var errorExplanation = ""

                when {
                    parts.size == 1 -> {
                        isMeaningCorrect = true
                    }
                    parts.size == 2 -> {
                        val part2 = parts[1]
                        val stRes = parseStatusAndWrongInput(part2)
                        if (isStatusTrue(part2) || isStatusFalse(part2) || part2.contains("(") || part2.contains("（")) {
                            isMeaningCorrect = stRes.isCorrect
                            userWrongMeaning = stRes.wrongInput
                        } else {
                            meaning = part2
                            isMeaningCorrect = true
                        }
                    }
                    parts.size == 3 -> {
                        meaning = parts[1]
                        val stRes = parseStatusAndWrongInput(parts[2])
                        isMeaningCorrect = stRes.isCorrect
                        userWrongMeaning = stRes.wrongInput
                    }
                    else -> {
                        meaning = parts[1]
                        val stRes = parseStatusAndWrongInput(parts[2])
                        isMeaningCorrect = stRes.isCorrect
                        userWrongMeaning = if (parts.size >= 4 && parts[3].isNotBlank()) parts[3] else stRes.wrongInput
                        if (parts.size >= 5) {
                            errorExplanation = parts.drop(4).joinToString("|").trim()
                        }
                    }
                }

                val formatted = PosAndMeaningFormatter.format(rawWord, "phr.", meaning)
                val reasons = if (!isMeaningCorrect) listOf("意思记错") else emptyList()

                return GradingWordItem(
                    word = rawWord,
                    isWordCorrect = true,
                    pos = "phr.",
                    isPosCorrect = true,
                    meaning = formatted.meaning.ifBlank { meaning },
                    isMeaningCorrect = isMeaningCorrect,
                    isAllCorrect = isMeaningCorrect,
                    errorReasons = reasons,
                    errorTag = if (isMeaningCorrect) "" else "⚠️ 意思记错",
                    userWrongWord = "",
                    highlightBoldPart = "",
                    userWrongPos = "",
                    userWrongMeaning = userWrongMeaning,
                    errorExplanation = errorExplanation
                )
            } else {
                // 【单个单词无斜杠容错格式】
                var meaning = ""
                var isWordCorrect = true
                var isMeaningCorrect = true
                var userWrongWord = ""
                var highlightBoldPart = ""
                var userWrongMeaning = ""
                var errorExplanation = ""

                if (parts.size == 2) {
                    val p2 = parts[1]
                    val stRes = parseStatusAndWrongInput(p2)
                    if (isStatusTrue(p2) || isStatusFalse(p2) || p2.contains("(") || p2.contains("（")) {
                        isWordCorrect = stRes.isCorrect
                        userWrongWord = stRes.wrongInput
                    } else {
                        meaning = p2
                    }
                } else if (parts.size == 3) {
                    val stRes = parseStatusAndWrongInput(parts[1])
                    if (isStatusTrue(parts[1]) || isStatusFalse(parts[1])) {
                        isWordCorrect = stRes.isCorrect
                        userWrongWord = parts[2]
                    } else {
                        meaning = parts[1]
                        val stRes2 = parseStatusAndWrongInput(parts[2])
                        isMeaningCorrect = stRes2.isCorrect
                        userWrongMeaning = stRes2.wrongInput
                    }
                } else if (parts.size >= 4) {
                    val stRes = parseStatusAndWrongInput(parts[1])
                    if (isStatusTrue(parts[1]) || isStatusFalse(parts[1])) {
                        isWordCorrect = stRes.isCorrect
                        userWrongWord = parts[2]
                        highlightBoldPart = parts[3]
                        if (parts.size >= 5) errorExplanation = parts.drop(4).joinToString("|").trim()
                    } else {
                        meaning = parts[1]
                        val stRes2 = parseStatusAndWrongInput(parts[2])
                        isMeaningCorrect = stRes2.isCorrect
                        userWrongMeaning = parts[3]
                        if (parts.size >= 5) errorExplanation = parts.drop(4).joinToString("|").trim()
                    }
                }

                val formatted = PosAndMeaningFormatter.format(rawWord, "", meaning)
                val reasons = mutableListOf<String>()
                if (!isWordCorrect) reasons.add("拼写错")
                if (!isMeaningCorrect) reasons.add("意思记错")

                val isAllCorrect = reasons.isEmpty()
                val errorTag = when {
                    isAllCorrect -> ""
                    !isWordCorrect && !isMeaningCorrect -> "🚨 拼写/意思多重错误"
                    !isWordCorrect -> "❌ 单词拼写错"
                    !isMeaningCorrect -> "⚠️ 意思记错"
                    else -> "❌ 存在错误"
                }

                return GradingWordItem(
                    word = rawWord,
                    isWordCorrect = isWordCorrect,
                    pos = formatted.pos,
                    isPosCorrect = true,
                    meaning = formatted.meaning.ifBlank { meaning },
                    isMeaningCorrect = isMeaningCorrect,
                    isAllCorrect = isAllCorrect,
                    errorReasons = reasons,
                    errorTag = errorTag,
                    userWrongWord = userWrongWord,
                    highlightBoldPart = highlightBoldPart,
                    userWrongPos = "",
                    userWrongMeaning = userWrongMeaning,
                    errorExplanation = errorExplanation
                )
            }
        }
    }

    /**
     * 批量解析输入的整段 TXT 批改文本
     */
    fun parseGradingText(text: String): GradingReportResult {
        val lines = text.lines()
        val items = mutableListOf<GradingWordItem>()
        for (l in lines) {
            val item = parseLine(l)
            if (item != null) {
                items.add(item)
            }
        }

        val total = items.size
        val correct = items.count { it.isAllCorrect }
        val error = total - correct
        val errorWords = items.filter { !it.isAllCorrect }.map { it.word }

        return GradingReportResult(
            totalCount = total,
            correctCount = correct,
            errorCount = error,
            items = items,
            errorWordsList = errorWords
        )
    }

    internal data class CrossBookFinalTarget(
        val wordbookId: String,
        val matchingIndices: List<Int>,
        val isEligible: Boolean
    )

    /**
     * 熟词终检全词书通用目标定位器：
     * 无论当前选中的是哪本词书（例如停留在 5-3-1 时导入 5-2-1 的熟词终检批改结果），
     * 自动跨全库所有词书精准定位真正处于【熟词终检】池中的词条归属词书：
     * 1. 若任意词书（优先当前书）存在尚未标熟且满足终检资格的 W 词，返回全部具备终检资格的词书目标；
     * 2. 否则返回包含该词的最佳归属词书（优先当前书，其次连对最高/状态最高者），避免误把旧书词当陌生词拦截塞进当前书；
     * 3. 仅当全库所有词书都不含该词时返回空列表。
     */
    internal fun resolveUniversalFinalCheckTargets(
        wordKeyLower: String,
        currentWordbookId: String,
        bookWordsMap: Map<String, List<WordItem>>,
        targetStreak: Int
    ): List<CrossBookFinalTarget> {
        val cleanKey = wordKeyLower.trim().lowercase()
        if (cleanKey.isBlank()) return emptyList()

        val orderedBookIds = buildList {
            if (currentWordbookId.isNotBlank() && bookWordsMap.containsKey(currentWordbookId)) {
                add(currentWordbookId)
            }
            bookWordsMap.keys.forEach { bid ->
                if (bid != currentWordbookId) add(bid)
            }
        }

        val eligibleTargets = mutableListOf<CrossBookFinalTarget>()
        val fallbackTargets = mutableListOf<Triple<CrossBookFinalTarget, Int, Int>>() // (target, priorityScore, isCurrentBook)

        for (bid in orderedBookIds) {
            val words = bookWordsMap[bid].orEmpty()
            val allMatchIndices = words.indices.filter { words[it].word.trim().lowercase() == cleanKey }
            if (allMatchIndices.isEmpty()) continue

            val eligibleWriteIndices = allMatchIndices.filter { idx ->
                val w = words[idx]
                com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine.effectiveTrack(w) ==
                    com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine.TRACK_WRITE &&
                    w.studyStatus != AutoFamiliarPromotionEngine.STATUS_FAMILIAR &&
                    FinalVerificationProcessor.checkEligibility(w, targetStreak).isEligible
            }
            if (eligibleWriteIndices.isNotEmpty()) {
                eligibleTargets.add(
                    CrossBookFinalTarget(
                        wordbookId = bid,
                        matchingIndices = eligibleWriteIndices,
                        isEligible = true
                    )
                )
            } else {
                val writeIndices = allMatchIndices.filter { idx ->
                    com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine.effectiveTrack(words[idx]) ==
                        com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine.TRACK_WRITE
                }
                val chosenIndices = writeIndices.ifEmpty { allMatchIndices }
                val bestWord = chosenIndices.map { words[it] }.maxByOrNull { w ->
                    w.studyStatus * 100 + maxOf(w.seqCorrectStreak, w.consecutiveCorrectCount) * 10
                }
                val score = (if (writeIndices.isNotEmpty()) 1000 else 0) +
                    (bestWord?.studyStatus ?: 0) * 100 +
                    maxOf(bestWord?.seqCorrectStreak ?: 0, bestWord?.consecutiveCorrectCount ?: 0) * 10
                fallbackTargets.add(
                    Triple(
                        CrossBookFinalTarget(
                            wordbookId = bid,
                            matchingIndices = chosenIndices,
                            isEligible = false
                        ),
                        score,
                        if (bid == currentWordbookId) 1 else 0
                    )
                )
            }
        }

        if (eligibleTargets.isNotEmpty()) return eligibleTargets
        val bestFallback = fallbackTargets
            .sortedWith(
                compareByDescending<Triple<CrossBookFinalTarget, Int, Int>> { it.third }
                    .thenByDescending { it.second }
            )
            .firstOrNull()
            ?.first
        return listOfNotNull(bestFallback)
    }

    /**
     * 执行三维批改业务闭环逻辑 (StudyFeedbackProcessor)：
     * 1. 分别累计 word_error_count、pos_error_count、meaning_error_count
     * 2. 运用 WeightedEbbinghausCalculator 计算科学遗忘曲线阶段与稳定性 S
     * 3. 自动将标准词性与意思反哺到本地双数据库与词书
     * 4. 熟词终检通道 (FINAL_VERIFICATION) 全词书通用：自动跨书匹配真实处于终检池的目标词书并更新，无需手动切书
     */
    suspend fun applyGradingResult(
        context: Context,
        repository: WordbookRepository,
        wordbookId: String,
        sessionId: String?,
        result: GradingReportResult,
        channelMode: ChannelMode = ChannelMode.NORMAL
    ): GradingReportResult = withContext(Dispatchers.IO) {
        val allWordbooks = repository.getAllWordbooks()
        val bookTitleMap = allWordbooks.associate { it.id to it.title }
        val bookWordsMap = LinkedHashMap<String, MutableList<WordItem>>()
        if (wordbookId.isNotBlank()) {
            bookWordsMap[wordbookId] = repository.getWords(wordbookId).toMutableList()
        }
        if (channelMode == ChannelMode.FINAL_VERIFICATION) {
            for (wb in allWordbooks) {
                if (wb.id == wordbookId || wb.id == WordbookRepository.LEARNED_ARCHIVE_WORDBOOK_ID) continue
                bookWordsMap[wb.id] = repository.getWords(wb.id).toMutableList()
            }
        }
        val dirtyBookIds = LinkedHashSet<String>()
        val crossBookMatchedIds = LinkedHashSet<String>()
        val newlyMasteredWithPrimaryBook = mutableListOf<Pair<String, String>>()

        val now = System.currentTimeMillis()
        val updatedItems = mutableListOf<GradingWordItem>()
        var newLearnedCount = 0
        var reviewCount = 0
        var enteredFinalCheckCount = 0
        var finalCheckPassedCount = 0
        var finalCheckFailedCount = 0
        var dbLearnedCount = 0
        var streakUpdatedCount = 0
        var newErrorCount = 0
        var interceptedCount = 0
        val interceptedItems = mutableListOf<Pair<String, Int>>()

        val sessionRecord = if (!sessionId.isNullOrBlank()) {
            DictationHistoryRepository.getSessionById(sessionId)
        } else {
            DictationHistoryRepository.getLatestSession()
        }
        val currentBookTitle = bookTitleMap[wordbookId] ?: ""
        val targetStreak = DisplaySettingsRepository.getTargetConsecutiveCorrect(context)

        for (item in result.items) {
            val key = item.word.trim().lowercase()

            val matchedTargets: List<CrossBookFinalTarget> = if (channelMode == ChannelMode.FINAL_VERIFICATION) {
                resolveUniversalFinalCheckTargets(
                    wordKeyLower = key,
                    currentWordbookId = wordbookId,
                    bookWordsMap = bookWordsMap,
                    targetStreak = targetStreak
                )
            } else {
                val curList = bookWordsMap[wordbookId].orEmpty()
                val curIndices = curList.indices.filter { curList[it].word.trim().lowercase() == key }
                if (curIndices.isNotEmpty()) {
                    listOf(CrossBookFinalTarget(wordbookId = wordbookId, matchingIndices = curIndices, isEligible = false))
                } else {
                    emptyList()
                }
            }

            if (matchedTargets.isNotEmpty()) {
                val primaryTarget = matchedTargets.first()
                val primaryBookWords = bookWordsMap[primaryTarget.wordbookId]!!
                val primaryExisting = primaryBookWords[primaryTarget.matchingIndices.first()]
                val primaryBookTitle = bookTitleMap[primaryTarget.wordbookId] ?: currentBookTitle
                if (primaryExisting.studyStatus == 0) {
                    newLearnedCount++
                } else {
                    reviewCount++
                }

                // 三维错误分别累加
                val newWordErr = (if (primaryExisting.wordErrorCount > 0) primaryExisting.wordErrorCount else primaryExisting.errorCount) +
                        (if (!item.isWordCorrect) 1 else 0)
                val newPosErr = primaryExisting.posErrorCount + (if (!item.isPosCorrect) 1 else 0)
                val newMeaningErr = primaryExisting.meaningErrorCount + (if (!item.isMeaningCorrect) 1 else 0)
                // 仅当历史存在明显的“0错1对却计>=2次”或“1错0对却计>=2次”的异常数据时才校准为1；允许 1错+1对=2次 正常累加
                val prevWordErr = if (primaryExisting.wordErrorCount > 0) primaryExisting.wordErrorCount else primaryExisting.errorCount
                val prevMaxDimErr = maxOf(prevWordErr, primaryExisting.posErrorCount, primaryExisting.meaningErrorCount)
                val baseTotal = if (primaryExisting.dictationTotalCount >= 2 &&
                    (prevMaxDimErr + primaryExisting.consecutiveCorrectCount <= 1)) {
                    1
                } else {
                    primaryExisting.dictationTotalCount
                }
                val newDictationTotal = baseTotal + 1

                val isFullOk = AutoFamiliarPromotionEngine.isFullyCorrect(
                    wordText = item.word,
                    isWordCorrect = item.isWordCorrect,
                    isPosCorrect = item.isPosCorrect,
                    isMeaningCorrect = item.isMeaningCorrect
                )

                if (isFullOk) {
                    streakUpdatedCount++
                } else {
                    newErrorCount++
                }

                // 核心：全天候无条件连对计数与兜底晋升（只要全对无条件累加 1，写错清零）
                val newConsecutive = if (isFullOk) primaryExisting.consecutiveCorrectCount + 1 else 0

                val rawSessionMode = when {
                    channelMode == ChannelMode.FINAL_VERIFICATION -> AutoFamiliarPromotionEngine.MODE_FINAL_MASTERY_CHECK
                    sessionRecord?.title?.contains("今日完成") == true -> AutoFamiliarPromotionEngine.MODE_DAILY_TASK
                    sessionRecord?.sessionMode?.isNotBlank() == true -> sessionRecord.sessionMode
                    else -> primaryExisting.lastDictationContextMode.ifBlank { AutoFamiliarPromotionEngine.MODE_SEQUENTIAL }
                }
                val contextMode = if (channelMode == ChannelMode.NORMAL && rawSessionMode == AutoFamiliarPromotionEngine.MODE_FINAL_MASTERY_CHECK) {
                    AutoFamiliarPromotionEngine.MODE_SEQUENTIAL
                } else {
                    rawSessionMode
                }

                val outcome = AutoFamiliarPromotionEngine.evaluateFamiliarPromotion(
                    wordItem = primaryExisting,
                    isFullyCorrect = isFullOk,
                    sessionMode = contextMode,
                    targetConsecutiveCorrect = targetStreak,
                    currentConsecutiveCorrect = newConsecutive,
                    channelMode = channelMode
                )

                val finalConsecutive = if (outcome.isDemotedFromFinalCheck) {
                    0
                } else {
                    newConsecutive
                }

                if (channelMode == ChannelMode.FINAL_VERIFICATION && outcome.isInterceptedFromFinalCheck) {
                    interceptedCount++
                    interceptedItems.add(primaryExisting.word to primaryExisting.consecutiveCorrectCount)
                }
                if (outcome.isNewlyPromotedToFamiliar) {
                    finalCheckPassedCount++
                }
                if (outcome.isNewlyEnteredFinalCheck) {
                    enteredFinalCheckCount++
                }
                if (outcome.isDemotedFromFinalCheck) {
                    finalCheckFailedCount++
                }

                // 计算加权艾宾浩斯动态稳定性与阶段
                val (nextStage, stabilityDays) = WeightedEbbinghausCalculator.evaluateAfterGrading(
                    currentStage = primaryExisting.ebbinghausStage,
                    wordErrTotal = newWordErr,
                    posErrTotal = newPosErr,
                    meaningErrTotal = newMeaningErr,
                    isWordOkNow = item.isWordCorrect,
                    isPosOkNow = item.isPosCorrect,
                    isMeaningOkNow = item.isMeaningCorrect
                )

                // 规范化词性与中文释义合并回填（多词性、多意思合并保留，绝不因单次批改抹掉其他义项）
                val resolvedPos = item.pos.ifBlank { primaryExisting.pos.ifBlank { primaryExisting.partOfSpeech } }
                val resolvedMeaning = item.meaning.ifBlank { primaryExisting.meaning }
                val mergedPm = com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer.mergePosAndMeaning(
                    word = primaryExisting.word,
                    existingPos = primaryExisting.pos.ifBlank { primaryExisting.partOfSpeech },
                    existingMeaning = primaryExisting.meaning,
                    incomingPos = resolvedPos,
                    incomingMeaning = resolvedMeaning
                )
                val formatted = PosAndMeaningFormatter.format(
                    primaryExisting.word,
                    mergedPm.pos.ifBlank { resolvedPos },
                    mergedPm.cleanMeaning.ifBlank { resolvedMeaning }
                )
                val learnRes = LexiconSqliteEngine.learnWordOrPhrase(primaryExisting.word, formatted.pos, formatted.meaning)
                if (learnRes.isNew || learnRes.isUpdated) {
                    dbLearnedCount++
                }

                val newWrongSpelling = if (!item.isWordCorrect && item.userWrongWord.isNotBlank()) {
                    item.userWrongWord
                } else {
                    primaryExisting.lastWrongSpelling
                }
                val newHighlightBold = if (!item.isWordCorrect && item.highlightBoldPart.isNotBlank()) {
                    item.highlightBoldPart
                } else {
                    primaryExisting.highlightBoldPart
                }
                val newWrongPos = if (!item.isPosCorrect && item.userWrongPos.isNotBlank()) {
                    item.userWrongPos
                } else {
                    primaryExisting.lastWrongPos
                }
                val newWrongMeaning = if (!item.isMeaningCorrect && item.userWrongMeaning.isNotBlank()) {
                    item.userWrongMeaning
                } else {
                    primaryExisting.lastWrongMeaning
                }
                val newExplanation = if (item.errorExplanation.isNotBlank()) {
                    item.errorExplanation
                } else {
                    primaryExisting.lastErrorExplanation
                }

                var latestUpdatedWord: WordItem? = null
                for (target in matchedTargets) {
                    val targetWords = bookWordsMap[target.wordbookId] ?: continue
                    dirtyBookIds.add(target.wordbookId)
                    if (target.wordbookId != wordbookId) {
                        crossBookMatchedIds.add(target.wordbookId)
                    }
                    for (idx in target.matchingIndices) {
                        val existing = targetWords[idx]
                        val clearInherited = outcome.newStudyStatus == AutoFamiliarPromotionEngine.STATUS_FAMILIAR ||
                            outcome.isDemotedFromFinalCheck ||
                            !isFullOk
                        val updated = existing.copy(
                            studyStatus = outcome.newStudyStatus,
                            isInFinalCheck = outcome.isInFinalCheck,
                            isInheritedMasteryCheck = if (clearInherited) false else existing.isInheritedMasteryCheck,
                            seqCorrectStreak = outcome.newSeqStreak,
                            dailyCorrectDayStreak = outcome.newDailyStreak,
                            lastDailyCorrectDate = outcome.newLastDailyDate,
                            lastDictationContextMode = contextMode,
                            ebbinghausStage = nextStage,
                            memoryStability = stabilityDays,
                            lastStudiedTime = now,
                            lastErrorTime = if (item.isAllCorrect) existing.lastErrorTime else now,
                            lastErrorReasons = if (item.isAllCorrect) "" else item.errorReasons.joinToString(","),
                            isFavorite = if (!item.isAllCorrect) true else existing.isFavorite,
                            pos = formatted.pos,
                            partOfSpeech = formatted.pos,
                            meaning = formatted.meaning,
                            wordErrorCount = newWordErr,
                            posErrorCount = newPosErr,
                            meaningErrorCount = newMeaningErr,
                            errorCount = newWordErr,
                            dictationTotalCount = newDictationTotal,
                            consecutiveCorrectCount = finalConsecutive,
                            lastWrongSpelling = newWrongSpelling,
                            highlightBoldPart = newHighlightBold,
                            lastWrongPos = newWrongPos,
                            lastWrongMeaning = newWrongMeaning,
                            lastErrorExplanation = newExplanation
                        )
                        targetWords[idx] = updated
                        if (latestUpdatedWord == null) latestUpdatedWord = updated
                    }
                }

                updatedItems.add(
                    item.copy(
                        pos = formatted.pos,
                        meaning = formatted.meaning,
                        historicalWordErrorCount = newWordErr,
                        historicalPosErrorCount = newPosErr,
                        historicalMeaningErrorCount = newMeaningErr,
                        historicalDictationTotal = newDictationTotal,
                        consecutiveCorrectCount = finalConsecutive,
                        isNewlyPromotedToFamiliar = outcome.isNewlyPromotedToFamiliar,
                        promotionReason = outcome.promotionReason
                    )
                )

                if (outcome.isNewlyPromotedToFamiliar) {
                    newlyMasteredWithPrimaryBook.add(primaryTarget.wordbookId to primaryExisting.word)
                }

                if (outcome.isDemotedFromFinalCheck || !isFullOk) {
                    com.k2fsa.sherpa.onnx.dictation.repository.MasteredWordsRegistry.unmarkMastered(context, primaryExisting.word)
                }
                if (outcome.newStudyStatus == AutoFamiliarPromotionEngine.STATUS_FAMILIAR) {
                    com.k2fsa.sherpa.onnx.dictation.repository.MasteredWordsRegistry.markMastered(context, primaryExisting.word)
                }

                // 完整学习进度（含标熟 studyStatus=3 / 终检=2 / 错题 / 释义与短语补全）同步落盘进 DB
                latestUpdatedWord?.let { synced ->
                    LexiconSqliteEngine.syncWordItemToDb(synced, primaryBookTitle, allowStatusOverwrite = true)
                }
                if (item.word.contains(" ")) {
                    LexiconDatabaseRepository.upsertPhrase(item.word, formatted.meaning, formatted.pos)
                } else {
                    LexiconDatabaseRepository.upsertWord(item.word, formatted.meaning, formatted.pos)
                }
            } else {
                // 若该词原本不在任何词书中，自动创建新条目加入当前词书，保证该词的学习与复习数据完整闭环
                val curWords = bookWordsMap.getOrPut(wordbookId) { mutableListOf() }
                dirtyBookIds.add(wordbookId)
                val newWordErr = if (!item.isWordCorrect) 1 else 0
                val newPosErr = if (!item.isPosCorrect) 1 else 0
                val newMeaningErr = if (!item.isMeaningCorrect) 1 else 0
                val newConsecutive = if (item.isAllCorrect) 1 else 0

                val contextMode = when {
                    channelMode == ChannelMode.FINAL_VERIFICATION -> AutoFamiliarPromotionEngine.MODE_FINAL_MASTERY_CHECK
                    sessionRecord?.sessionMode?.isNotBlank() == true -> sessionRecord.sessionMode
                    else -> AutoFamiliarPromotionEngine.MODE_SEQUENTIAL
                }
                val isFullOk = AutoFamiliarPromotionEngine.isFullyCorrect(
                    wordText = item.word,
                    isWordCorrect = item.isWordCorrect,
                    isPosCorrect = item.isPosCorrect,
                    isMeaningCorrect = item.isMeaningCorrect
                )

                if (isFullOk) {
                    streakUpdatedCount++
                } else {
                    newErrorCount++
                }

                if (channelMode == ChannelMode.FINAL_VERIFICATION) {
                    interceptedCount++
                    interceptedItems.add(item.word to 0)
                }

                val (nextStage, stabilityDays) = WeightedEbbinghausCalculator.evaluateAfterGrading(
                    currentStage = 0,
                    wordErrTotal = newWordErr,
                    posErrTotal = newPosErr,
                    meaningErrTotal = newMeaningErr,
                    isWordOkNow = item.isWordCorrect,
                    isPosOkNow = item.isPosCorrect,
                    isMeaningOkNow = item.isMeaningCorrect
                )
                val resolvedPos = item.pos.ifBlank { if (item.word.contains(" ")) "phr." else "n." }
                val resolvedMeaning = item.meaning.ifBlank { "批改导入词条" }
                val formatted = PosAndMeaningFormatter.format(item.word, resolvedPos, resolvedMeaning)
                val learnRes = LexiconSqliteEngine.learnWordOrPhrase(item.word, formatted.pos, formatted.meaning)
                if (learnRes.isNew || learnRes.isUpdated) {
                    dbLearnedCount++
                }

                val tempWordItem = WordItem(
                    id = "w_${wordbookId}_${java.util.UUID.randomUUID().toString().take(6)}",
                    word = item.word,
                    phonetic = "",
                    meaning = formatted.meaning,
                    chapterId = "ch_import",
                    chapterName = "错题导入",
                    studyStatus = 0,
                    lastDictationContextMode = contextMode
                )

                val outcome = AutoFamiliarPromotionEngine.evaluateFamiliarPromotion(
                    wordItem = tempWordItem,
                    isFullyCorrect = isFullOk,
                    sessionMode = contextMode,
                    targetConsecutiveCorrect = targetStreak,
                    channelMode = channelMode
                )

                val newWordItem = tempWordItem.copy(
                    studyStatus = outcome.newStudyStatus,
                    seqCorrectStreak = outcome.newSeqStreak,
                    dailyCorrectDayStreak = outcome.newDailyStreak,
                    lastDailyCorrectDate = outcome.newLastDailyDate,
                    lastDictationContextMode = contextMode,
                    lastStudiedTime = now,
                    lastErrorTime = if (item.isAllCorrect) 0L else now,
                    lastErrorReasons = if (item.isAllCorrect) "" else item.errorReasons.joinToString(","),
                    pos = formatted.pos,
                    partOfSpeech = formatted.pos,
                    wordErrorCount = newWordErr,
                    posErrorCount = newPosErr,
                    meaningErrorCount = newMeaningErr,
                    errorCount = newWordErr,
                    dictationTotalCount = 1,
                    consecutiveCorrectCount = newConsecutive,
                    memoryStability = stabilityDays,
                    ebbinghausStage = nextStage,
                    isFavorite = !item.isAllCorrect,
                    lastWrongSpelling = item.userWrongWord,
                    highlightBoldPart = item.highlightBoldPart,
                    lastWrongPos = item.userWrongPos,
                    lastWrongMeaning = item.userWrongMeaning,
                    lastErrorExplanation = item.errorExplanation
                )
                curWords.add(newWordItem)
                newLearnedCount++

                updatedItems.add(
                    item.copy(
                        pos = formatted.pos,
                        meaning = formatted.meaning,
                        historicalWordErrorCount = newWordErr,
                        historicalPosErrorCount = newPosErr,
                        historicalMeaningErrorCount = newMeaningErr,
                        historicalDictationTotal = 1,
                        consecutiveCorrectCount = newConsecutive,
                        isNewlyPromotedToFamiliar = outcome.isNewlyPromotedToFamiliar,
                        promotionReason = outcome.promotionReason
                    )
                )

                LexiconSqliteEngine.syncWordItemToDb(newWordItem, currentBookTitle, allowStatusOverwrite = true)
            }
        }

        // 批量持久化所有发生变更的词书（支持熟词终检跨词书自动更新，绝不误污染当前词书）
        for (bid in dirtyBookIds) {
            if (bid.isNotBlank()) {
                bookWordsMap[bid]?.let { list ->
                    repository.batchUpdateWords(bid, list)
                }
            }
        }

        // 自动回填 v2.0 行为埋点与错题事件流（DICTATION 闭环）
        val telemetryBookId = if (crossBookMatchedIds.size == 1 && wordbookId !in dirtyBookIds) {
            crossBookMatchedIds.first()
        } else {
            wordbookId
        }
        StudyTelemetryRepository.backfillDictationGrading(
            context = context,
            repository = repository,
            sessionIdHint = sessionId,
            wordbookId = telemetryBookId,
            channelMode = channelMode,
            gradedItems = updatedItems,
            newlyMasteredCount = updatedItems.count { it.isNewlyPromotedToFamiliar }
        )

        // 若本轮有新晋升【已标熟】的词，同步推进其他未学词书里的同名空白词条直入【熟词终检】
        val syncedNewlyMastered = HashSet<String>()
        for ((primaryBid, mw) in newlyMasteredWithPrimaryBook) {
            val mwKey = mw.trim().lowercase()
            if (syncedNewlyMastered.add(mwKey)) {
                repository.syncMasteredWordAcrossOtherWordbooks(
                    excludeWordbookId = primaryBid,
                    wordText = mw,
                    sourceTrack = com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine.TRACK_WRITE
                )
            }
        }

        // 真实数据埋点：新学与复习实时写入 SQLite daily_study_logs
        if (newLearnedCount > 0) {
            com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLogRepository.recordLearned(context, newLearnedCount)
        }
        if (reviewCount > 0) {
            com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLogRepository.recordReviewed(context, reviewCount)
        }

        val importedKeys = result.items.map { it.word.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val sessionWordKeys = sessionRecord?.words
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()

        // 如果 sessionRecord 是“今日完成”，还必须校验本次导入的 TXT 是否真的属于今日完成这批词
        val isDailyTaskTitleMatch = sessionRecord?.title?.contains("今日完成") == true || sessionRecord?.sessionMode == "DAILY_TASK"
        val overlapWithDailySession = if (sessionWordKeys.isNotEmpty()) {
            importedKeys.intersect(sessionWordKeys).size
        } else {
            0
        }
        // 重合度门槛：至少命中今日完成词单的 50%（且至少 1 词），才算真正的“今日完成”批改闭环
        val isRealDailyTaskGrading = isDailyTaskTitleMatch &&
            sessionWordKeys.isNotEmpty() &&
            overlapWithDailySession >= (sessionWordKeys.size * 0.5).toInt().coerceAtLeast(1)

        if (isRealDailyTaskGrading) {
            // 本轮【今日完成】所有已上传批改的词条均视为完成本轮跨日抽检（其中出错的词会自动进入【复习】今日错题批次并顺延明日强测）
            val gradedWordKeys = result.items.map { it.word.lowercase().trim() }.filter { it.isNotBlank() }
            if (gradedWordKeys.isNotEmpty()) {
                DictationHistoryRepository.recordTodayTaskWordsDone(context, gradedWordKeys)
            }
            // 重新评估今日剩余待完成词单
            val updatedPlan = com.k2fsa.sherpa.onnx.dictation.engine.DailyRecommendationEngine.generateRecommendationPlan(repository)
            val remainingToday = updatedPlan.words.size
            DictationHistoryRepository.syncTodayBaselineIfNeeded(context, remainingToday)
            if (remainingToday == 0) {
                // 今日基准队列里的待抽检词已全部清零，阶段二：正式判定【今日完成】闭环完成并打绿勾！
                DictationHistoryRepository.setTodayTaskUploadedAndCompleted(context)
            } else {
                // 如果还剩词没做完，保持待做状态 (IDLE)，绝不提前打绿勾！
                DictationHistoryRepository.setTodayTaskIdled(context)
            }
        }

        // 复习/错题会话校验：同样加上词单交集校验，防止导入常规单元 TXT 时误把“今日错题复习”打绿勾
        val isReviewTitleMatch = sessionRecord?.title?.contains("复习") == true || sessionRecord?.title?.contains("错题") == true
        val overlapWithReviewSession = if (sessionWordKeys.isNotEmpty()) {
            importedKeys.intersect(sessionWordKeys).size
        } else {
            0
        }
        val isRealReviewGrading = isReviewTitleMatch &&
            sessionWordKeys.isNotEmpty() &&
            overlapWithReviewSession >= (sessionWordKeys.size * 0.5).toInt().coerceAtLeast(1)

        if (isRealReviewGrading) {
            // 阶段二：上传批改 TXT 完成，正式判定【复习】闭环完成并打绿勾！
            DictationHistoryRepository.setReviewTaskUploadedAndCompleted(context)
        }

        // 【熟词终检】分组锁定重置校验：支持跨词书自动解除所有本次覆盖到的词书终检分组锁定
        val lockCheckBookIds = (dirtyBookIds + wordbookId).filter { it.isNotBlank() }.distinct()
        for (lockBookId in lockCheckBookIds) {
            val activeFinalBatch = DictationHistoryRepository.getFinalCheckActiveBatch(context, lockBookId) ?: continue
            if (activeFinalBatch.orderedWords.isEmpty()) continue
            val heardLimit = activeFinalBatch.heardCount.coerceIn(1, activeFinalBatch.orderedWords.size)
            val heardKeys = activeFinalBatch.orderedWords
                .take(heardLimit)
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .toSet()
            if (heardKeys.isNotEmpty()) {
                val overlapCount = importedKeys.intersect(heardKeys).size
                val minOverlap = if (channelMode == ChannelMode.FINAL_VERIFICATION) {
                    1
                } else {
                    (heardKeys.size * 0.4).toInt().coerceAtLeast(1)
                }
                val bookWordsForLock = bookWordsMap[lockBookId].orEmpty()
                val stillInFinalCheckKeys = bookWordsForLock
                    .filter {
                        com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine.effectiveTrack(it) ==
                            com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine.TRACK_WRITE &&
                            it.studyStatus != 3 &&
                            (it.isInFinalCheck || it.isInheritedMasteryCheck || it.seqCorrectStreak >= targetStreak)
                    }
                    .map { it.word.trim().lowercase() }
                    .toSet()
                val remainingInBatch = heardKeys.count { it in stillInFinalCheckKeys }
                val batchReduced = remainingInBatch < heardKeys.size
                if (overlapCount >= minOverlap && batchReduced) {
                    DictationHistoryRepository.clearFinalCheckActiveBatch(context, lockBookId)
                }
            }
        }

        // 生成今日错题批次 (只要有错词，自动生成新的今日错题批次以供复习)
        if (result.errorWordsList.isNotEmpty()) {
            val batchRecord = DictationHistoryRepository.recordErrorBatch(context, sessionId, result.errorWordsList)
            // 同步将详细错题快照持久化到 SQLite error_batch_items
            for (errItem in result.items.filter { !it.isAllCorrect }) {
                LexiconSqliteEngine.insertErrorBatchItem(
                    batchId = batchRecord.id,
                    word = errItem.word,
                    wrongSpelling = errItem.userWrongWord,
                    highlightBoldPart = errItem.highlightBoldPart,
                    wrongPos = errItem.userWrongPos,
                    wrongMeaning = errItem.userWrongMeaning,
                    explanation = errItem.errorExplanation,
                    timestamp = batchRecord.timestamp
                )
            }
        }

        val promotedCount = updatedItems.count { it.isNewlyPromotedToFamiliar }
        val crossBookTitles = crossBookMatchedIds
            .mapNotNull { bookTitleMap[it]?.trim()?.takeIf { t -> t.isNotBlank() } }
            .distinct()
        result.copy(
            items = updatedItems,
            promotedCount = promotedCount,
            enteredFinalCheckCount = enteredFinalCheckCount,
            finalCheckPassedCount = finalCheckPassedCount,
            finalCheckFailedCount = finalCheckFailedCount,
            dbLearnedCount = dbLearnedCount,
            channelMode = channelMode,
            streakUpdatedCount = streakUpdatedCount,
            newErrorCount = newErrorCount,
            interceptedCount = interceptedCount,
            interceptedItems = interceptedItems,
            crossBookMatchedTitles = crossBookTitles
        )
    }
}

