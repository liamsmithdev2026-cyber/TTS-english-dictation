package com.k2fsa.sherpa.onnx.dictation.parser

import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine
import com.k2fsa.sherpa.onnx.dictation.engine.OfflineDictionaryEngine
import com.k2fsa.sherpa.onnx.dictation.model.ChapterInfo
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.repository.LexiconDatabaseRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.UUID

data class ParsedWordbookResult(
    val wordbook: Wordbook,
    val words: List<WordItem>
)

data class ParsedWordLine(
    val word: String,
    val pos: String,
    val phonetic: String,
    val meaning: String,
    val explicitTrack: String? = null
)

private data class RawParsedColumns(
    val word: String,
    val pos: String,
    val meaning: String,
    val explicitTrack: String? = null
)

data class TxtParsePreview(
    val chapterCount: Int,
    val wordCount: Int,
    val phraseCount: Int,
    val multiPosCount: Int,
    val hasMissingMeaning: Boolean
)

object TxtWordbookParser {

    /**
     * 智能解码文本流（自动识别 UTF-8 / UTF-16LE / UTF-16BE BOM，无 BOM 时优先严格 UTF-8 并自动回退 GB18030/GBK）
     */
    fun readTextSmart(inputStream: InputStream): String {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (true) {
            val read = inputStream.read(chunk)
            if (read <= 0) break
            buffer.write(chunk, 0, read)
        }
        val bytes = buffer.toByteArray()
        if (bytes.isEmpty()) return ""

        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }

        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            runCatching {
                String(bytes, Charset.forName("GB18030"))
            }.getOrElse {
                String(bytes, Charsets.UTF_8)
            }
        }
    }

    /**
     * 流式解析输入的 TXT 文本流
     */
    suspend fun parse(
        title: String,
        inputStream: InputStream,
        coverUri: String? = null
    ): ParsedWordbookResult = withContext(Dispatchers.IO) {
        val text = readTextSmart(inputStream)
        parseLines(title, text.lines(), coverUri)
    }

    /**
     * 解析字符串文本
     */
    suspend fun parseText(
        title: String,
        text: String,
        coverUri: String? = null
    ): ParsedWordbookResult = withContext(Dispatchers.IO) {
        val lines = text.lines()
        parseLines(title, lines, coverUri)
    }

    private suspend fun parseLines(
        title: String,
        lines: List<String>,
        coverUri: String?
    ): ParsedWordbookResult {
        val wordbookId = UUID.randomUUID().toString()
        val allWords = mutableListOf<WordItem>()
        val chapters = mutableListOf<ChapterInfo>()

        var currentChapterId = UUID.randomUUID().toString()
        var currentChapterName = "Chapter 1"
        var currentChapterWordsCount = 0

        fun flushCurrentChapter() {
            if (currentChapterWordsCount > 0) {
                chapters.add(
                    ChapterInfo(
                        id = currentChapterId,
                        name = currentChapterName,
                        wordCount = currentChapterWordsCount,
                        learnedCount = 0
                    )
                )
            }
        }

        for (rawLine in lines) {
            val line = rawLine.removePrefix("\uFEFF")
                .replace("\u200B", "")
                .replace("\u0000", "")
                .trim()
            if (line.isEmpty() || line.startsWith("//")) continue

            if (line.startsWith("#")) {
                // 第一层：以 # 开头的行解析为章节标题
                flushCurrentChapter()

                currentChapterId = UUID.randomUUID().toString()
                currentChapterName = formatChapterName(line)
                currentChapterWordsCount = 0
            } else {
                // 第二层：以 | 为绝对核心分隔符的词条解析与自动入库
                val parsed = parseWordLine(line)
                if (parsed.word.isNotBlank()) {
                    val formatted = PosAndMeaningFormatter.format(parsed.word, parsed.pos, parsed.meaning)
                    val resolvedTrack = when {
                        parsed.word.contains(" ") -> DualTrackQuizEngine.TRACK_WRITE
                        parsed.explicitTrack == DualTrackQuizEngine.TRACK_READ -> DualTrackQuizEngine.TRACK_READ
                        else -> DualTrackQuizEngine.TRACK_WRITE
                    }
                    val baseItem = WordItem(
                        id = UUID.randomUUID().toString(),
                        word = parsed.word,
                        phonetic = parsed.phonetic,
                        meaning = formatted.meaning,
                        chapterId = currentChapterId,
                        chapterName = currentChapterName,
                        studyStatus = 0,
                        isFavorite = false,
                        lastStudiedTime = 0L,
                        pos = formatted.pos,
                        partOfSpeech = formatted.pos,
                        trackType = resolvedTrack
                    )
                    // 若词性仍为空，自动从本机双词典库补全词性（保留用户自定义中文释义）
                    val normalizedItem = if (baseItem.pos.isBlank()) {
                        DatabasePosNormalizer.normalizeWordItem(baseItem, dbLookupFallback = true)
                    } else {
                        baseItem
                    }
                    // 同章节内若同一个单词分多行录入不同词性/释义，自动合并多词性与多义项而非拆成两条
                    val dupInChapterIdx = allWords.indexOfFirst {
                        it.chapterId == currentChapterId && it.word.trim().equals(normalizedItem.word.trim(), ignoreCase = true)
                    }
                    if (dupInChapterIdx != -1) {
                        val existing = allWords[dupInChapterIdx]
                        val merged = DatabasePosNormalizer.mergePosAndMeaning(
                            word = existing.word,
                            existingPos = existing.pos.ifBlank { existing.partOfSpeech },
                            existingMeaning = existing.meaning,
                            incomingPos = normalizedItem.pos,
                            incomingMeaning = normalizedItem.meaning
                        )
                        val mergedTrack = if (existing.trackType == DualTrackQuizEngine.TRACK_WRITE ||
                            normalizedItem.trackType == DualTrackQuizEngine.TRACK_WRITE
                        ) {
                            DualTrackQuizEngine.TRACK_WRITE
                        } else {
                            DualTrackQuizEngine.TRACK_READ
                        }
                        allWords[dupInChapterIdx] = existing.copy(
                            pos = merged.pos,
                            partOfSpeech = merged.pos,
                            meaning = merged.cleanMeaning,
                            phonetic = existing.phonetic.ifBlank { normalizedItem.phonetic },
                            trackType = mergedTrack
                        )
                    } else {
                        allWords.add(normalizedItem)
                        currentChapterWordsCount++
                    }
                }
            }
        }

        // 结算最后一个章节
        flushCurrentChapter()

        val wordbook = Wordbook(
            id = wordbookId,
            title = title.ifBlank { "自定义听写词书" },
            subtitle = "${chapters.size} 个章节 · 共 ${allWords.size} 词",
            coverUri = coverUri,
            chapters = chapters,
            totalWords = allWords.size,
            learnedWords = 0,
            isCurrent = true
        )

        return ParsedWordbookResult(wordbook, allWords)
    }

    /**
     * 快速预扫描 TXT/剪贴板文本的章节、词数、短语与多词性数量（纯内存操作，用于导入前预览）
     */
    fun analyzePreviewText(text: String): TxtParsePreview {
        var chCount = 0
        var wCount = 0
        var pCount = 0
        var multiPosCount = 0
        var noMeaning = false

        for (rawLine in text.lines()) {
            val l = rawLine.removePrefix("\uFEFF")
                .replace("\u200B", "")
                .replace("\u0000", "")
                .trim()
            if (l.isEmpty() || l.startsWith("//")) continue
            if (l.startsWith("#")) {
                chCount++
            } else {
                val (wordPart, posPart, meaningPart, _) = extractRawColumns(l)
                if (meaningPart.isBlank()) {
                    noMeaning = true
                }
                if (wordPart.isNotBlank()) {
                    if (wordPart.contains(" ")) {
                        pCount++
                    } else {
                        wCount++
                        val extracted = DatabasePosNormalizer.extractAndNormalize(
                            word = wordPart,
                            rawPos = posPart,
                            rawMeaning = meaningPart,
                            allowDbLookup = false
                        )
                        if (extracted.pos.contains("/")) {
                            multiPosCount++
                        }
                    }
                }
            }
        }

        return TxtParsePreview(
            chapterCount = if (wCount + pCount > 0 && chCount == 0) 1 else chCount,
            wordCount = wCount,
            phraseCount = pCount,
            multiPosCount = multiPosCount,
            hasMissingMeaning = noMeaning
        )
    }

    private fun isPurePosColumn(token: String): Boolean {
        if (token.isBlank() || token.length > 32) return false
        if (Regex("""[\u4e00-\u9fa5]""").containsMatchIn(token)) {
            val cleaned = token.split('/', ',', ';', '；', '、', ' ', '&')
                .map { it.trim() }
                .filter { it.isNotBlank() }
            return cleaned.isNotEmpty() && cleaned.all {
                it in setOf("名词", "名", "及物动词", "及物", "不及物动词", "不及物", "动词", "动", "形容词", "形", "副词", "副", "介词", "连词", "代词", "冠词", "数词", "感叹词", "助动词", "短语", "词组", "成语")
            }
        }
        val parts = token.split('/', ',', ';', '；', '、', ' ', '&')
            .map { it.trim().lowercase().removeSuffix(".") }
            .filter { it.isNotBlank() }
        val known = setOf("n", "v", "vt", "vi", "adj", "a", "adv", "ad", "prep", "conj", "pron", "art", "num", "int", "interj", "aux", "phr", "phrase", "idiom")
        return parts.isNotEmpty() && parts.all { it in known }
    }

    private fun extractRawColumns(rawInputLine: String): RawParsedColumns {
        var line = rawInputLine.trim()
        if (!line.contains("|") && line.contains("｜")) {
            line = line.replace("｜", "|")
        }
        // 兼容 Markdown 表格行（如 "| concern | n. 担忧 |"），并忽略纯分隔线（如 "|---|---|"）
        if (line.startsWith("|")) {
            val inner = line.trim('|').trim()
            if (inner.isEmpty() || inner.all { it == '-' || it == ':' || it == '|' || it.isWhitespace() }) {
                return RawParsedColumns("", "", "", null)
            }
            line = inner
        }

        var rawWord = ""
        var rawExplicitPos = ""
        var rawMeaning = ""
        var explicitTrack: String? = null

        if (line.contains("|")) {
            val parts = line.split("|").map { it.trim() }.toMutableList()
            val lastUpper = parts.lastOrNull()?.uppercase()
            if (parts.size >= 2 && (lastUpper == "[R]" || lastUpper == "R")) {
                explicitTrack = DualTrackQuizEngine.TRACK_READ
                parts.removeAt(parts.lastIndex)
            } else if (parts.size >= 2 && (lastUpper == "[W]" || lastUpper == "W")) {
                explicitTrack = DualTrackQuizEngine.TRACK_WRITE
                parts.removeAt(parts.lastIndex)
            }

            rawWord = parts.getOrNull(0) ?: ""
            if (parts.size >= 3) {
                val mid = parts[1]
                if (isPurePosColumn(mid)) {
                    // 三栏格式：单词|词性(含多词性如 n./v.)|中文意思
                    rawExplicitPos = mid
                    rawMeaning = parts.drop(2).filter { it.isNotBlank() }.joinToString(" ")
                } else {
                    // 多段兼容：单词|n. 意思1|v. 意思2
                    rawMeaning = parts.drop(1).filter { it.isNotBlank() }.joinToString(" ")
                }
            } else if (parts.size == 2) {
                rawMeaning = parts[1]
            }
        } else if (line.contains("\t")) {
            val parts = line.split("\t").map { it.trim() }.toMutableList()
            val lastUpper = parts.lastOrNull()?.uppercase()
            if (parts.size >= 2 && (lastUpper == "[R]" || lastUpper == "R")) {
                explicitTrack = DualTrackQuizEngine.TRACK_READ
                parts.removeAt(parts.lastIndex)
            } else if (parts.size >= 2 && (lastUpper == "[W]" || lastUpper == "W")) {
                explicitTrack = DualTrackQuizEngine.TRACK_WRITE
                parts.removeAt(parts.lastIndex)
            }
            rawWord = parts.getOrNull(0) ?: ""
            if (parts.size >= 3) {
                if (isPurePosColumn(parts[1])) {
                    rawExplicitPos = parts[1]
                    rawMeaning = parts.drop(2).filter { it.isNotBlank() }.joinToString(" ")
                } else {
                    rawMeaning = parts.drop(1).filter { it.isNotBlank() }.joinToString(" ")
                }
            } else if (parts.size == 2) {
                rawMeaning = parts[1]
            }
        } else {
            // 正则拆分回退兼容：英文单词短语 + 空格 + (可选单/多词性) + 中文释义
            val chineseRegex = Regex("""^([a-zA-Z\s\-\'\.]+?)\s+((?:[a-zA-Z]{1,8}\.(?:\s*[/&]\s*[a-zA-Z]{1,8}\.)*\s*)?[\u4e00-\u9fa5].*)$""")
            val match = chineseRegex.find(line)
            if (match != null) {
                rawWord = match.groupValues[1].trim()
                rawMeaning = match.groupValues[2].trim()
            } else {
                rawWord = line.trim()
                rawMeaning = ""
            }
        }
        return RawParsedColumns(rawWord, rawExplicitPos, rawMeaning, explicitTrack)
    }

    /**
     * 规范化章节名称：
     * #1 -> Chapter 1
     * #Chapter 1 -> Chapter 1
     * #20 行为动作 -> Chapter 20 行为动作
     * #Unit 1 自然地理 -> Unit 1 自然地理
     */
    fun formatChapterName(rawLine: String): String {
        val trimmed = rawLine.removePrefix("\uFEFF").removePrefix("#").trim()
        if (trimmed.isEmpty()) return "Chapter 1"

        return when {
            trimmed.matches(Regex("""^\d+$""")) -> "Chapter $trimmed"
            trimmed.startsWith("Chapter", ignoreCase = true) -> trimmed
            trimmed.startsWith("Unit", ignoreCase = true) -> trimmed
            trimmed.matches(Regex("""^\d+\s+.*""")) -> "Chapter $trimmed"
            else -> trimmed
        }
    }

    /**
     * 核心单词与短语解析逻辑：
     * 1. 支持两栏（单词|词性 中文意思，如 concern|n. 担忧；v. 涉及）与三栏（单词|词性|中文意思）格式
     * 2. 联动更新本机词典数据库：
     *    如果用户在 TXT 中写了右侧非空中文意思，自动持久化沉淀到【单词数据库】或【短语数据库】中，并补齐缺失音标！
     * 3. 如果用户未写意思，优先从【本机单词/短语数据库】检索，回退到内置离线词典自动赋义。
     */
    private suspend fun parseWordLine(line: String): ParsedWordLine {
        val (rawWord, rawExplicitPos, rawMeaning, explicitTrack) = extractRawColumns(line)
        var rawPhonetic = ""

        if (line.contains("\t")) {
            val parts = line.split("\t").map { it.trim() }
            if (parts.size >= 3 && !isPurePosColumn(parts[1])) {
                rawPhonetic = parts[1]
            }
        }

        if (rawWord.isEmpty()) {
            return ParsedWordLine("", "", "", "", null)
        }

        var finalPhonetic = rawPhonetic
        var finalMeaning = rawMeaning

        // 联动逻辑 1：如果用户写了意思，自动收录进本机单词库或短语库，同时静默补齐缺失音标
        if (finalMeaning.isNotBlank()) {
            if (finalPhonetic.isBlank()) {
                val dictFallback = OfflineDictionaryEngine.lookup(rawWord)
                if (dictFallback != null && dictFallback.phonetic.isNotBlank()) {
                    finalPhonetic = dictFallback.phonetic
                }
            }
            val storageMeaning = if (rawExplicitPos.isNotBlank()) "$rawExplicitPos $finalMeaning" else finalMeaning
            runCatching {
                if (rawWord.contains(" ")) {
                    LexiconDatabaseRepository.upsertPhrase(rawWord, storageMeaning, finalPhonetic)
                } else {
                    LexiconDatabaseRepository.upsertWord(rawWord, storageMeaning, finalPhonetic)
                }
            }
        } else {
            // 联动逻辑 2：如果用户没写意思，优先从本机双数据库中查询补全！
            val dbEntry = runCatching { LexiconDatabaseRepository.lookup(rawWord) }.getOrNull()
            if (dbEntry != null && dbEntry.meaning.isNotBlank()) {
                finalMeaning = dbEntry.meaning
                if (finalPhonetic.isBlank()) finalPhonetic = dbEntry.phonetic
            } else {
                // 回退到内置离线词典
                val dictEntry = OfflineDictionaryEngine.lookup(rawWord)
                if (dictEntry != null && dictEntry.meaning.isNotBlank()) {
                    finalMeaning = dictEntry.meaning
                    if (finalPhonetic.isBlank()) finalPhonetic = dictEntry.phonetic
                } else {
                    finalMeaning = "（自定义词条，点击可编辑释义）"
                }
            }
        }

        return ParsedWordLine(
            word = rawWord,
            pos = rawExplicitPos,
            phonetic = finalPhonetic,
            meaning = finalMeaning,
            explicitTrack = explicitTrack
        )
    }

    fun getDefaultIeltsSampleText(): String = getStandardFormatExampleText()

    /**
     * 获取标准 TXT 规范范例文本
     */
    fun getStandardFormatExampleText(): String {
        return """
# 第一单元 核心词汇：背景与编纂
concern|n. 担忧，忧虑；v. 使担忧，涉及|[W]
compile|v. 编纂，汇编（词典、资料）；编译|[R]
appropriate|adj. 恰当的，合适的；v. 拨款，挪用|[R]
state|n./v.|状况，状态；正式声明|[W]

# 第二单元 核心短语与固定搭配
concern about|对……的担忧，关切
make order out of chaos|化混乱为秩序，拨乱反正
        """.trimIndent()
    }
}
