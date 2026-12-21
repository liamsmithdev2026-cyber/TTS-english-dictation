package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 全库词性 (POS) 与中文释义标准化清洗重整引擎
 * 1. 彻底解决“词性有些有、有些没有”与混写在释义内的问题
 * 2. 覆盖所有标准英语词性缩写与中文别名、无点简写
 * 3. 完整保留多词性 (如 n./v.、adj./adv.)，绝不截断
 * 4. 主词典库 (words_dictionary / phrases_dictionary) 与在学词书表双向同步回填
 */
object DatabasePosNormalizer {
    private const val TAG = "DatabasePosNormalizer"

    data class PosExtractionResult(
        val pos: String,          // 标准化词性，例如 "n.", "vt.", "n./v.", "phr."
        val cleanMeaning: String  // 剥离词性前缀后的干净中文释义，例如 "气候；风气"
    )

    data class PosMeaningSegment(
        val pos: String,          // 单段或联合词性标签，例如 "n.", "v.", "n./v.", "phr."
        val meaning: String       // 该词性对应的中文释义
    )

    data class PosScanStats(
        val totalCount: Int,
        val hasPosCount: Int,
        val missingPosCount: Int,
        val missingRatePercent: Double
    )

    data class NormalizationReport(
        val dbWordsUpdated: Int,
        val dbPhrasesUpdated: Int,
        val wordbookWordsUpdated: Int,
        val totalScanned: Int,
        val posFilled: Int,
        val durationMs: Long
    )

    // 标准英文词性映射表 (标准化带点形式)
    private val TOKEN_TO_STANDARD_POS = mapOf(
        "n" to "n.",
        "n." to "n.",
        "v" to "v.",
        "v." to "v.",
        "vt" to "vt.",
        "vt." to "vt.",
        "vi" to "vi.",
        "vi." to "vi.",
        "adj" to "adj.",
        "adj." to "adj.",
        "a" to "adj.",
        "a." to "adj.",
        "adv" to "adv.",
        "adv." to "adv.",
        "ad" to "adv.",
        "ad." to "adv.",
        "prep" to "prep.",
        "prep." to "prep.",
        "conj" to "conj.",
        "conj." to "conj.",
        "pron" to "pron.",
        "pron." to "pron.",
        "art" to "art.",
        "art." to "art.",
        "num" to "num.",
        "num." to "num.",
        "int" to "int.",
        "int." to "int.",
        "interj" to "int.",
        "interj." to "int.",
        "aux" to "aux.",
        "aux." to "aux.",
        "phr" to "phr.",
        "phr." to "phr.",
        "phrase" to "phr.",
        "phrase." to "phr.",
        "idiom" to "phr.",
        "idiom." to "phr."
    )

    // 中文别名映射表
    private val CHINESE_ALIAS_MAP = mapOf(
        "名词" to "n.",
        "名" to "n.",
        "及物动词" to "vt.",
        "及物" to "vt.",
        "不及物动词" to "vi.",
        "不及物" to "vi.",
        "动词" to "v.",
        "动" to "v.",
        "形容词" to "adj.",
        "形" to "adj.",
        "副词" to "adv.",
        "副" to "adv.",
        "介词" to "prep.",
        "连词" to "conj.",
        "代词" to "pron.",
        "冠词" to "art.",
        "数词" to "num.",
        "感叹词" to "int.",
        "助动词" to "aux.",
        "短语" to "phr.",
        "词组" to "phr.",
        "成语" to "phr."
    )

    // 类加载期一次性预编译，避免冷启动数千词构建干扰池时重复编译 22 * N 个 Regex
    private val CHINESE_ALIAS_REGEX_LIST: List<Pair<Regex, String>> = CHINESE_ALIAS_MAP.map { (cn, std) ->
        Regex("""(?:^|[\s\[(（【；;\n])""" + Regex.escape(cn) + """(?:[:：\s\])）】;,；，]|$)""") to std
    }

    // 匹配带点词性标记（用前瞻防止吞掉 "/" 导致 n./v. 漏掉第二个词性）或带括号的词性标记
    private val EN_DOTTED_POS_REGEX = Regex(
        """(?i)(?:^|(?<=[\s\[(（【；;、,/|&：:\n]))([a-zA-Z]{1,6}\.)(?=$|[\s\]）)】/；;,，、|&：:.\u4e00-\u9fa5(（\[【])"""
    )

    // 匹配括号内的无点词性标记（例如 [n], (v), 【adj】）
    private val EN_BRACKET_POS_REGEX = Regex(
        """(?i)(?:\[|\(|【)\s*([a-zA-Z]{1,6}\.?)\s*(?:\]|\)|】)"""
    )

    // 匹配句中或句首的词性引导标记（用于把多词性释义分段渲染，如 "n. 担忧；v. 使担忧"）
    private val INLINE_POS_MARKER_REGEX = Regex(
        """(?i)(?:^|(?<=[\s；;/|&、,，\n]))(\[[a-zA-Z./&\s]+\]|\([a-zA-Z./&\s]+\)|【[a-zA-Z./&\s]+】|[a-zA-Z]{1,6}\.(?:\s*[/&、]\s*[a-zA-Z]{1,6}\.)*)(?=\s*[:：]?\s*(?:$|[\u4e00-\u9fa5a-zA-Z(（\[【\s]))"""
    )

    // 匹配释义最开头的词性标签（用于干净剥离，且校验每个词性 token 合法）
    private val LEADING_POS_CLEAN_REGEX = Regex(
        """^(\[[a-zA-Z./&\s]+\]|\([a-zA-Z./&\s]+\)|【[^\s】]+】|[a-zA-Z]{1,6}\.?(?:\s*[/&、]\s*[a-zA-Z]{1,6}\.?)*)\s*[:：]?\s*(.*)$"""
    )

    // 内存高速 LRU 缓存：避免列表滑动重组时反复执行正则表达式或阻塞主线程
    private val normMemoryCache = android.util.LruCache<String, PosExtractionResult>(4000)
    private val segmentMemoryCache = android.util.LruCache<String, List<PosMeaningSegment>>(4000)

    private fun parsePosTokensFromExplicitField(posInput: String, outSet: LinkedHashSet<String>): Boolean {
        if (posInput.isBlank()) return false
        var matchedAny = false
        val parts = posInput.split('/', ',', ';', '；', ' ', '、', '&')
        for (p in parts) {
            val cleanP = p.trim().removePrefix("[").removeSuffix("]")
                .removePrefix("(").removeSuffix(")")
                .removePrefix("【").removeSuffix("】")
                .trim().lowercase()
            if (cleanP.isBlank()) continue
            val mapped = TOKEN_TO_STANDARD_POS[cleanP] ?: CHINESE_ALIAS_MAP[cleanP]
            if (mapped != null) {
                outSet.add(mapped)
                matchedAny = true
            }
        }
        return matchedAny
    }

    private fun isValidLeadingPosGroup(prefixRaw: String): Boolean {
        val inner = prefixRaw.trim()
            .removePrefix("[").removeSuffix("]")
            .removePrefix("(").removeSuffix(")")
            .removePrefix("【").removeSuffix("】")
            .trim()
        if (inner.isBlank()) return false
        val parts = inner.split('/', '&', '、', ',', ' ')
        var hasValid = false
        for (p in parts) {
            val clean = p.trim().lowercase()
            if (clean.isBlank()) continue
            // 自由文本中的无点单字（如 "a"、"n"），仅当外层有括号时才允许；否则必须带点 "."
            val isBracketed = prefixRaw.trim().startsWith("[") || prefixRaw.trim().startsWith("(") || prefixRaw.trim().startsWith("【")
            val valid = if (isBracketed || clean.endsWith(".")) {
                TOKEN_TO_STANDARD_POS.containsKey(clean) || CHINESE_ALIAS_MAP.containsKey(clean)
            } else {
                CHINESE_ALIAS_MAP.containsKey(clean)
            }
            if (!valid) return false
            hasValid = true
        }
        return hasValid
    }

    private val POS_CANONICAL_ORDER = listOf(
        "n.", "v.", "vt.", "vi.", "adj.", "adv.", "prep.", "conj.",
        "pron.", "art.", "num.", "int.", "aux.", "phr."
    )

    private fun canonicalizePosSet(tokens: Collection<String>): String {
        val clean = linkedSetOf<String>()
        for (t in tokens) {
            parsePosTokensFromExplicitField(t, clean)
        }
        if (clean.isEmpty()) return ""
        return clean.sortedWith(
            compareBy<String> {
                val idx = POS_CANONICAL_ORDER.indexOf(it)
                if (idx >= 0) idx else Int.MAX_VALUE
            }.thenBy { it }
        ).joinToString("/")
    }

    private fun normalizeMeaningKey(text: String): String {
        return text.trim()
            .replace('，', ',')
            .replace('；', ';')
            .replace('、', ',')
            .replace('：', ':')
            .replace(Regex("""\s+"""), "")
            .trim(',', ';', '.', '。')
            .lowercase()
    }

    private fun deduplicateSenses(rawBody: String): List<String> {
        val result = mutableListOf<String>()
        val seenKeys = hashSetOf<String>()
        rawBody.split('；', ';', '\n').forEach { part ->
            val trimmed = part.trim().trimEnd(';', '；', ',', '，', '、')
            if (trimmed.isBlank()) return@forEach
            val key = normalizeMeaningKey(trimmed)
            if (key.isNotBlank() && seenKeys.add(key)) {
                result.add(trimmed)
            }
        }
        return result
    }

    private fun consolidateSegments(rawSegments: List<PosMeaningSegment>): List<PosMeaningSegment> {
        if (rawSegments.isEmpty()) return emptyList()

        // 第 1 步：把“完全相同中文释义”但词性分散/倒序的段落合并（如 vi. / n. / n./vi. / vi./n. -> n./vi.）
        data class MeaningBucket(
            val posTokens: LinkedHashSet<String>,
            var displayMeaning: String
        )
        val byMeaning = linkedMapOf<String, MeaningBucket>()
        val emptyMeaningPos = linkedSetOf<String>()

        for (seg in rawSegments) {
            val senses = deduplicateSenses(seg.meaning)
            val posSet = linkedSetOf<String>()
            parsePosTokensFromExplicitField(seg.pos, posSet)
            if (senses.isEmpty()) {
                emptyMeaningPos.addAll(posSet)
                continue
            }
            val joined = senses.joinToString("；")
            val mKey = normalizeMeaningKey(joined)
            val existing = byMeaning[mKey]
            if (existing != null) {
                existing.posTokens.addAll(posSet)
            } else {
                byMeaning[mKey] = MeaningBucket(posTokens = posSet, displayMeaning = joined)
            }
        }

        if (byMeaning.isEmpty()) {
            val fallbackPos = canonicalizePosSet(emptyMeaningPos)
            return if (fallbackPos.isNotBlank()) listOf(PosMeaningSegment(fallbackPos, "")) else emptyList()
        }

        // 第 2 步：对规范化后词性键相同的段落再聚合子义项（如多个 n./vi. 合并为一行）
        val byCanonicalPos = linkedMapOf<String, LinkedHashSet<String>>()
        val byPosSeenKeys = hashMapOf<String, HashSet<String>>()
        for (bucket in byMeaning.values) {
            val posKey = canonicalizePosSet(bucket.posTokens)
            val senseSet = byCanonicalPos.getOrPut(posKey) { linkedSetOf() }
            val keySet = byPosSeenKeys.getOrPut(posKey) { hashSetOf() }
            deduplicateSenses(bucket.displayMeaning).forEach { s ->
                val sk = normalizeMeaningKey(s)
                if (sk.isNotBlank() && keySet.add(sk)) {
                    senseSet.add(s)
                }
            }
        }

        return byCanonicalPos.map { (posKey, senses) ->
            PosMeaningSegment(pos = posKey, meaning = senses.joinToString("；"))
        }
    }

    /**
     * 全方位词性提取与释义清洗 (带内存高速缓存)
     */
    fun extractAndNormalize(
        word: String,
        rawPos: String?,
        rawMeaning: String?,
        rawDef: String? = null,
        allowDbLookup: Boolean = false
    ): PosExtractionResult {
        val cleanWord = word.trim()
        val posInput = (rawPos ?: "").trim()
        val meaningInput = (rawMeaning ?: "").trim()
        val defInput = (rawDef ?: "").trim()
        val cacheKey = "$cleanWord|$posInput|$meaningInput|$defInput|$allowDbLookup"

        normMemoryCache.get(cacheKey)?.let { return it }

        val extractedSet = linkedSetOf<String>()

        // 1. 先检查原始 rawPos 是否已有合法词性 (支持 "n.", "n", "n/v", "adj./adv." 等)
        if (posInput.isNotBlank()) {
            val matchedKnown = parsePosTokensFromExplicitField(posInput, extractedSet)
            if (!matchedKnown) {
                val parts = posInput.split('/', ',', ';', ' ', '、', '&')
                for (p in parts) {
                    val cleanP = p.trim().lowercase()
                    if (cleanP.isNotBlank()) {
                        val fallback = if (cleanP.endsWith(".")) cleanP else "$cleanP."
                        extractedSet.add(fallback)
                    }
                }
            }
        }

        // 2. 从 meaningInput 与 defInput 文本中深入提取全部词性（支持 n./v.、n. ...; v. ...、vt. ... / n. ...）
        val combinedText = listOf(meaningInput, defInput).filter { it.isNotBlank() }.joinToString("\n")
        if (combinedText.isNotBlank()) {
            // 2.1 检查中文别名 (例如 "名词: 气候", "动: 习惯")
            for ((pattern, std) in CHINESE_ALIAS_REGEX_LIST) {
                if (pattern.containsMatchIn(combinedText)) {
                    extractedSet.add(std)
                }
            }

            // 2.2 按出现顺序扫描所有带点英文词性简写（前瞻边界确保 n./v. 两侧均能命中）
            val dottedMatches = EN_DOTTED_POS_REGEX.findAll(combinedText)
            for (m in dottedMatches) {
                val token = m.groupValues[1].trim().lowercase()
                val mapped = TOKEN_TO_STANDARD_POS[token]
                if (mapped != null) {
                    extractedSet.add(mapped)
                }
            }

            // 2.3 扫描括号内词性简写（如 [n], (v), 【adj】）
            val bracketMatches = EN_BRACKET_POS_REGEX.findAll(combinedText)
            for (m in bracketMatches) {
                val token = m.groupValues[1].trim().lowercase()
                val mapped = TOKEN_TO_STANDARD_POS[token] ?: TOKEN_TO_STANDARD_POS["$token."]
                if (mapped != null) {
                    extractedSet.add(mapped)
                }
            }
        }

        // 3. 多词性合并 (保持顺序拼接为 n./v. 形式)
        var finalPos = if (extractedSet.isNotEmpty()) {
            extractedSet.joinToString("/")
        } else ""

        // 3.1 词典库回填：若词性仍为空且为单词，且允许 DB 查询时，依次从 SQLite 词典与内置 ECDICT 核心词典查询补全
        if (finalPos.isBlank() && allowDbLookup && cleanWord.isNotBlank() && !cleanWord.contains(" ")) {
            try {
                val dbEntry = LexiconSqliteEngine.lookupSync(cleanWord)
                if (dbEntry != null) {
                    val dbSet = linkedSetOf<String>()
                    parsePosTokensFromExplicitField(dbEntry.pos, dbSet)
                    if (dbSet.isEmpty()) {
                        val dbText = listOf(dbEntry.meaningZh, dbEntry.rawDefinition).filter { it.isNotBlank() }.joinToString("\n")
                        if (dbText.isNotBlank()) {
                            EN_DOTTED_POS_REGEX.findAll(dbText).forEach { m ->
                                TOKEN_TO_STANDARD_POS[m.groupValues[1].trim().lowercase()]?.let { dbSet.add(it) }
                            }
                        }
                    }
                    if (dbSet.isNotEmpty()) {
                        finalPos = dbSet.joinToString("/")
                    }
                }
            } catch (_: Throwable) {}

            if (finalPos.isBlank()) {
                try {
                    val ecEntry = BuiltinEcDictProvider.find(cleanWord)
                    if (ecEntry != null && ecEntry.meaning.isNotBlank()) {
                        val ecSet = linkedSetOf<String>()
                        EN_DOTTED_POS_REGEX.findAll(ecEntry.meaning).forEach { m ->
                            TOKEN_TO_STANDARD_POS[m.groupValues[1].trim().lowercase()]?.let { ecSet.add(it) }
                        }
                        if (ecSet.isNotEmpty()) {
                            finalPos = ecSet.joinToString("/")
                        }
                    }
                } catch (_: Throwable) {}
            }
        }

        // 4. 短语兜底：如果依然没有词性，但词条包含空格，默认赋予 "phr."
        if (finalPos.isBlank() && cleanWord.contains(" ")) {
            finalPos = "phr."
        }

        // 5. 剥离释义前缀中冗余的词性标签（仅当不含多段内联词性标记时剥离，防止破坏多词性结构引发二次反猜）
        var cleanMeaning = meaningInput
        val inlineMarkerCount = INLINE_POS_MARKER_REGEX.findAll(meaningInput)
            .count { isValidLeadingPosGroup(it.groupValues[1].trim()) }
        if (inlineMarkerCount <= 1) {
            val cleanMatch = LEADING_POS_CLEAN_REGEX.find(meaningInput)
            if (cleanMatch != null && isValidLeadingPosGroup(cleanMatch.groupValues[1])) {
                val candidate = cleanMatch.groupValues[2].trim()
                if (candidate.isNotBlank()) {
                    cleanMeaning = candidate
                }
            }
        }

        val result = PosExtractionResult(pos = finalPos, cleanMeaning = cleanMeaning)
        normMemoryCache.put(cacheKey, result)
        return result
    }

    /**
     * 将多词性词条按词性拆分为有序段落，用于 UI 分段高亮与精准多词性展示
     * 示例："n. 担忧，忧虑；v. 使担忧" -> [("n.", "担忧，忧虑"), ("v.", "使担忧")]
     * 示例（已剥离前缀）：rawPos="n./v.", rawMeaning="担忧，忧虑；v. 使担忧" -> [("n.", "担忧，忧虑"), ("v.", "使担忧")]
     */
    fun extractPosSegments(
        word: String,
        rawPos: String?,
        rawMeaning: String?
    ): List<PosMeaningSegment> {
        val cleanWord = word.trim()
        val posInput = (rawPos ?: "").trim()
        val meaningInput = (rawMeaning ?: "").trim()
        val cacheKey = "seg|$cleanWord|$posInput|$meaningInput"
        segmentMemoryCache.get(cacheKey)?.let { return it }

        val overall = extractAndNormalize(
            word = cleanWord,
            rawPos = posInput,
            rawMeaning = meaningInput,
            allowDbLookup = false
        )

        if (meaningInput.isBlank()) {
            val single = if (overall.pos.isNotBlank()) listOf(PosMeaningSegment(overall.pos, "")) else emptyList()
            segmentMemoryCache.put(cacheKey, single)
            return single
        }

        // 在 meaningInput 中扫描合法的段落级 POS 标记
        val validMarkers = mutableListOf<Pair<IntRange, String>>()
        for (m in INLINE_POS_MARKER_REGEX.findAll(meaningInput)) {
            val markerText = m.groupValues[1].trim()
            if (isValidLeadingPosGroup(markerText)) {
                val segSet = linkedSetOf<String>()
                parsePosTokensFromExplicitField(markerText, segSet)
                if (segSet.isNotEmpty()) {
                    validMarkers.add(m.range to segSet.joinToString("/"))
                }
            }
        }

        val segments = mutableListOf<PosMeaningSegment>()
        if (validMarkers.isEmpty()) {
            segments.add(PosMeaningSegment(overall.pos, overall.cleanMeaning.ifBlank { meaningInput }))
        } else {
            // 若第一个标记不在句首，则前段文本属于被预先剥离前缀的首个词性（如 rawPos="n./v." 中的 "n."）
            val firstStart = validMarkers.first().first.first
            if (firstStart > 0) {
                val prefixText = meaningInput.substring(0, firstStart)
                    .trim()
                    .trimEnd(';', '；', '/', '、', ',', '，', ' ')
                if (prefixText.isNotBlank()) {
                    val usedPosLater = validMarkers.flatMap { it.second.split("/") }.toSet()
                    val allPosTokens = overall.pos.split("/").filter { it.isNotBlank() }
                    val remainingPrefixPos = allPosTokens.filter { it !in usedPosLater }
                    val inferredPos = when {
                        remainingPrefixPos.isNotEmpty() -> remainingPrefixPos.joinToString("/")
                        allPosTokens.isNotEmpty() -> allPosTokens.first()
                        else -> overall.pos
                    }
                    segments.add(PosMeaningSegment(inferredPos, prefixText))
                }
            }

            for (i in validMarkers.indices) {
                val (range, segPos) = validMarkers[i]
                val bodyStart = range.last + 1
                val bodyEnd = if (i + 1 < validMarkers.size) validMarkers[i + 1].first.first else meaningInput.length
                val rawBody = if (bodyStart <= bodyEnd) meaningInput.substring(bodyStart, bodyEnd) else ""
                val cleanBody = rawBody
                    .trim()
                    .trimStart(':', '：', ' ')
                    .trimEnd(';', '；', '/', '、', ',', '，', ' ')
                if (cleanBody.isNotBlank() || validMarkers.size == 1) {
                    segments.add(PosMeaningSegment(segPos, cleanBody))
                }
            }
        }

        val consolidated = consolidateSegments(segments)
        val finalSegments = if (consolidated.isEmpty()) {
            listOf(PosMeaningSegment(overall.pos, overall.cleanMeaning.ifBlank { meaningInput }))
        } else {
            consolidated
        }

        segmentMemoryCache.put(cacheKey, finalSegments)
        return finalSegments
    }

    /**
     * 规范化单个 WordItem
     */
    fun normalizeWordItem(item: WordItem, dbLookupFallback: Boolean = false): WordItem {
        val currentPos = item.pos.ifBlank { item.partOfSpeech }
        val currentMeaning = item.meaning

        val extraction = extractAndNormalize(
            word = item.word,
            rawPos = currentPos,
            rawMeaning = currentMeaning,
            allowDbLookup = dbLookupFallback
        )

        var finalPos = extraction.pos
        var finalMeaning = extraction.cleanMeaning

        // 若词书项词性或释义依然为空，尝试从 SQLite 与内置 ECDICT 字典回填 (仅当 dbLookupFallback 为 true 时)
        if ((finalPos.isBlank() || finalMeaning.isBlank()) && dbLookupFallback) {
            try {
                val entry = LexiconSqliteEngine.lookupSync(item.word)
                if (entry != null) {
                    if (finalPos.isBlank()) {
                        val dbExtracted = extractAndNormalize(
                            word = item.word,
                            rawPos = entry.pos,
                            rawMeaning = entry.meaningZh,
                            rawDef = entry.rawDefinition,
                            allowDbLookup = false
                        )
                        if (dbExtracted.pos.isNotBlank()) {
                            finalPos = dbExtracted.pos
                        }
                    }
                    if (finalMeaning.isBlank() && entry.meaningZh.isNotBlank()) {
                        finalMeaning = extractAndNormalize(item.word, entry.pos, entry.meaningZh).cleanMeaning.ifBlank { entry.meaningZh }
                    }
                }
            } catch (_: Exception) {}

            if ((finalPos.isBlank() || finalMeaning.isBlank()) && !item.word.contains(" ")) {
                try {
                    val ecEntry = BuiltinEcDictProvider.find(item.word)
                    if (ecEntry != null && ecEntry.meaning.isNotBlank()) {
                        val ecExtracted = extractAndNormalize(
                            word = item.word,
                            rawPos = "",
                            rawMeaning = ecEntry.meaning,
                            allowDbLookup = false
                        )
                        if (finalPos.isBlank() && ecExtracted.pos.isNotBlank()) {
                            finalPos = ecExtracted.pos
                        }
                        if (finalMeaning.isBlank()) {
                            finalMeaning = ecExtracted.cleanMeaning.ifBlank { ecEntry.meaning }
                        }
                    }
                } catch (_: Exception) {}
            }
        }

        if (finalPos.isBlank() && item.word.contains(" ")) {
            finalPos = "phr."
        }

        return item.copy(
            pos = finalPos,
            partOfSpeech = finalPos,
            meaning = finalMeaning
        )
    }

    /**
     * 合并同一个词条的多词性与多义项（不覆盖、不丢失任何已有词性与中文释义）
     * 示例：("n.", "熊") + ("v.", "忍受；生育") -> pos = "n./v.", meaning = "熊；v. 忍受；生育"
     */
    fun mergePosAndMeaning(
        word: String,
        existingPos: String?,
        existingMeaning: String?,
        incomingPos: String?,
        incomingMeaning: String?
    ): PosExtractionResult {
        val cleanWord = word.trim()
        val exPos = (existingPos ?: "").trim()
        val exMeaning = (existingMeaning ?: "").trim()
        val inPos = (incomingPos ?: "").trim()
        val inMeaning = (incomingMeaning ?: "").trim()

        if (exPos.isBlank() && exMeaning.isBlank()) {
            return extractAndNormalize(cleanWord, inPos, inMeaning, allowDbLookup = false)
        }
        if (inPos.isBlank() && inMeaning.isBlank()) {
            return extractAndNormalize(cleanWord, exPos, exMeaning, allowDbLookup = false)
        }

        val placeholderTexts = setOf("（自定义词条，点击可编辑释义）", "批改导入词条", "复习错词")
        val existingSegs = extractPosSegments(cleanWord, exPos, exMeaning)
            .filter { it.meaning !in placeholderTexts }
        val incomingSegs = extractPosSegments(cleanWord, inPos, inMeaning)
            .filter { it.meaning !in placeholderTexts }

        val consolidated = consolidateSegments(existingSegs + incomingSegs)
        val allPosSet = linkedSetOf<String>()
        consolidated.forEach { parsePosTokensFromExplicitField(it.pos, allPosSet) }
        if (consolidated.isEmpty()) {
            parsePosTokensFromExplicitField(exPos, allPosSet)
            parsePosTokensFromExplicitField(inPos, allPosSet)
        }
        if (cleanWord.contains(" ") && allPosSet.isEmpty()) {
            allPosSet.add("phr.")
        }

        val finalPos = canonicalizePosSet(allPosSet)
        val mergedMeaning = when {
            consolidated.isEmpty() -> exMeaning.ifBlank { inMeaning }
            consolidated.size == 1 -> consolidated.first().meaning
            else -> consolidated.joinToString("；") { seg ->
                if (seg.pos.isBlank()) seg.meaning else "${seg.pos} ${seg.meaning}"
            }
        }

        return PosExtractionResult(
            pos = finalPos,
            cleanMeaning = mergedMeaning
        )
    }

    /**
     * 扫描全库词性统计信息 (words_dictionary & phrases_dictionary)
     */
    suspend fun scanPosStats(context: Context): PosScanStats = withContext(Dispatchers.IO) {
        val db = LexiconSqliteEngine.getWritableDb()
        if (db == null) {
            return@withContext PosScanStats(0, 0, 0, 0.0)
        }

        var total = 0
        var hasPos = 0

        try {
            // 1. 扫描 words_dictionary
            val cWords: Cursor = db.rawQuery(
                """
                SELECT 
                    COUNT(*) as total_count,
                    SUM(CASE WHEN pos IS NOT NULL AND TRIM(pos) != '' THEN 1 ELSE 0 END) as has_pos_count
                FROM ${LexiconSqliteEngine.TABLE_WORDS}
                """.trimIndent(),
                null
            )
            if (cWords.moveToFirst()) {
                total += cWords.getInt(0)
                hasPos += cWords.getInt(1)
            }
            cWords.close()

            // 2. 扫描 phrases_dictionary
            val cPhrases: Cursor = db.rawQuery(
                """
                SELECT 
                    COUNT(*) as total_count,
                    SUM(CASE WHEN pos IS NOT NULL AND TRIM(pos) != '' THEN 1 ELSE 0 END) as has_pos_count
                FROM ${LexiconSqliteEngine.TABLE_PHRASES}
                """.trimIndent(),
                null
            )
            if (cPhrases.moveToFirst()) {
                total += cPhrases.getInt(0)
                hasPos += cPhrases.getInt(1)
            }
            cPhrases.close()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to scan pos stats", e)
        }

        val missing = (total - hasPos).coerceAtLeast(0)
        val missingRate = if (total > 0) (missing.toDouble() / total.toDouble()) * 100.0 else 0.0

        PosScanStats(
            totalCount = total,
            hasPosCount = hasPos,
            missingPosCount = missing,
            missingRatePercent = missingRate
        )
    }

    /**
     * 核心方法：全自动重整并补全全库词性与释义
     * 1. 扫描 SQLite words_dictionary 与 phrases_dictionary，补齐缺漏词性
     * 2. 遍历用户所有在学词书 (words_*.json)，结合主词典双向同步回填完整 POS 与释义
     */
    suspend fun rebuildAndNormalizeAllPos(
        context: Context,
        repository: WordbookRepository?
    ): NormalizationReport = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        var wordsUpdated = 0
        var phrasesUpdated = 0
        var wordbookWordsUpdated = 0
        var totalScanned = 0
        var posFilledCount = 0

        val db = LexiconSqliteEngine.getWritableDb()

        // 1. 批量重整 words_dictionary
        if (db != null && db.isOpen) {
            try {
                val cursor = db.rawQuery(
                    "SELECT ${LexiconSqliteEngine.COL_WORD}, ${LexiconSqliteEngine.COL_POS}, ${LexiconSqliteEngine.COL_MEANING_ZH}, ${LexiconSqliteEngine.COL_RAW_DEF} FROM ${LexiconSqliteEngine.TABLE_WORDS}",
                    null
                )
                db.beginTransaction()
                try {
                    while (cursor.moveToNext()) {
                        totalScanned++
                        val word = cursor.getString(0) ?: ""
                        val currentPos = cursor.getString(1) ?: ""
                        val meaning = cursor.getString(2) ?: ""
                        val rawDef = cursor.getString(3) ?: ""

                        val extracted = extractAndNormalize(word, currentPos, meaning, rawDef)
                        val result = mergePosAndMeaning(word, extracted.pos.ifBlank { currentPos }, extracted.cleanMeaning.ifBlank { meaning }, "", "")
                        val needsUpdate = (result.pos != currentPos && result.pos.isNotBlank()) ||
                                (result.cleanMeaning != meaning && result.cleanMeaning.isNotBlank())

                        if (needsUpdate) {
                            val values = ContentValues().apply {
                                if (result.pos.isNotBlank()) put(LexiconSqliteEngine.COL_POS, result.pos)
                                if (result.cleanMeaning.isNotBlank()) put(LexiconSqliteEngine.COL_MEANING_ZH, result.cleanMeaning)
                                put(LexiconSqliteEngine.COL_UPDATED_AT, System.currentTimeMillis())
                            }
                            db.update(
                                LexiconSqliteEngine.TABLE_WORDS,
                                values,
                                "${LexiconSqliteEngine.COL_WORD} = ?",
                                arrayOf(word)
                            )
                            wordsUpdated++
                            if (currentPos.isBlank() && result.pos.isNotBlank()) {
                                posFilledCount++
                            }
                        }
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                    cursor.close()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error normalizing words_dictionary", e)
            }

            // 2. 批量重整 phrases_dictionary
            try {
                val pCursor = db.rawQuery(
                    "SELECT ${LexiconSqliteEngine.COL_PHRASE}, ${LexiconSqliteEngine.COL_POS}, ${LexiconSqliteEngine.COL_MEANING_ZH}, ${LexiconSqliteEngine.COL_RAW_DEF} FROM ${LexiconSqliteEngine.TABLE_PHRASES}",
                    null
                )
                db.beginTransaction()
                try {
                    while (pCursor.moveToNext()) {
                        totalScanned++
                        val phrase = pCursor.getString(0) ?: ""
                        val currentPos = pCursor.getString(1) ?: ""
                        val meaning = pCursor.getString(2) ?: ""
                        val rawDef = pCursor.getString(3) ?: ""

                        val extracted = extractAndNormalize(phrase, currentPos, meaning, rawDef)
                        val result = mergePosAndMeaning(phrase, extracted.pos.ifBlank { currentPos }, extracted.cleanMeaning.ifBlank { meaning }, "", "")
                        val targetPos = if (result.pos.isNotBlank()) result.pos else "phr."
                        val needsUpdate = targetPos != currentPos || (result.cleanMeaning != meaning && result.cleanMeaning.isNotBlank())

                        if (needsUpdate) {
                            val values = ContentValues().apply {
                                put(LexiconSqliteEngine.COL_POS, targetPos)
                                if (result.cleanMeaning.isNotBlank()) put(LexiconSqliteEngine.COL_MEANING_ZH, result.cleanMeaning)
                                put(LexiconSqliteEngine.COL_UPDATED_AT, System.currentTimeMillis())
                            }
                            db.update(
                                LexiconSqliteEngine.TABLE_PHRASES,
                                values,
                                "${LexiconSqliteEngine.COL_PHRASE} = ?",
                                arrayOf(phrase)
                            )
                            phrasesUpdated++
                            if (currentPos.isBlank()) {
                                posFilledCount++
                            }
                        }
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                    pCursor.close()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error normalizing phrases_dictionary", e)
            }
        }

        // 3. 双向同步用户词书 (word_items)
        if (repository != null) {
            try {
                val wordbooks = repository.getAllWordbooks()
                for (wb in wordbooks) {
                    val words = repository.getWords(wb.id)
                    var bookModified = false
                    val updatedList = words.map { wItem ->
                        val initialPos = wItem.pos.ifBlank { wItem.partOfSpeech }
                        val normalizedBase = normalizeWordItem(wItem, dbLookupFallback = true)
                        val cleaned = mergePosAndMeaning(
                            wItem.word,
                            normalizedBase.pos.ifBlank { initialPos },
                            normalizedBase.meaning,
                            "",
                            ""
                        )
                        val normalized = normalizedBase.copy(
                            pos = cleaned.pos.ifBlank { normalizedBase.pos },
                            partOfSpeech = cleaned.pos.ifBlank { normalizedBase.partOfSpeech },
                            meaning = cleaned.cleanMeaning.ifBlank { normalizedBase.meaning }
                        )
                        if (normalized.pos != initialPos || normalized.meaning != wItem.meaning) {
                            bookModified = true
                            wordbookWordsUpdated++
                            if (initialPos.isBlank() && normalized.pos.isNotBlank()) {
                                posFilledCount++
                            }
                            normalized
                        } else {
                            wItem
                        }
                    }
                    if (bookModified) {
                        repository.batchUpdateWords(wb.id, updatedList)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error normalizing wordbook words", e)
            }
        }

        // 清理内存缓存并刷新引擎统计
        normMemoryCache.evictAll()
        segmentMemoryCache.evictAll()
        LexiconSqliteEngine.refreshDbStats(context)

        val duration = System.currentTimeMillis() - startTime
        NormalizationReport(
            dbWordsUpdated = wordsUpdated,
            dbPhrasesUpdated = phrasesUpdated,
            wordbookWordsUpdated = wordbookWordsUpdated,
            totalScanned = totalScanned,
            posFilled = posFilledCount,
            durationMs = duration
        )
    }
}
