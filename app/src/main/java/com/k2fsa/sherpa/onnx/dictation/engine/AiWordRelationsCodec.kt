package com.k2fsa.sherpa.onnx.dictation.engine

import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.util.Locale

data class AiFamilyEdge(
    val word: String,
    val parent: String,
    val affix: String,
    val pos: String,
    val meaning: String
)

data class AiWordRelationRecord(
    val wordLower: String,
    val parentWord: String = "",
    val rootNote: String = "",
    val familyEdges: List<AiFamilyEdge> = emptyList(),
    val synonymsBySense: Map<String, List<String>> = emptyMap(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class AiJsonlParseResult(
    val records: List<AiWordRelationRecord>,
    val skippedLineCount: Int,
    val orphanParentFixedCount: Int,
    val errorSamples: List<String>
)

data class AiJsonlImportSummary(
    val importedCount: Int,
    val newlyAddedCount: Int,
    val overwrittenCount: Int,
    val skippedLineCount: Int,
    val orphanParentFixedCount: Int,
    val missingFromLastBatch: List<String> = emptyList(),
    val errorSamples: List<String>
)

object AiWordRelationsCodec {

    private val PURE_ASCII_TOKEN = Regex("^[a-zA-Z][a-zA-Z0-9\\-'.,()/ ]{0,80}$")

    /**
     * 快速检测字节流是否为明显二进制文件（防止用户误选图片/zip/db），
     * 只要是正常文本文件（不论后缀为 .txt / .jsonl / .json / .md / 无后缀）均放行。
     */
    fun decodeTextBytesSafely(bytes: ByteArray): Result<String> {
        if (bytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("文件内容为空"))
        }
        val probeLen = minOf(bytes.size, 4096)
        var nulCount = 0
        var ctrlCount = 0
        for (i in 0 until probeLen) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) {
                nulCount++
            } else if (b < 0x09 || (b in 0x0E..0x1F)) {
                ctrlCount++
            }
        }
        if (nulCount > 0 || (probeLen > 32 && ctrlCount.toFloat() / probeLen > 0.12f)) {
            return Result.failure(IllegalArgumentException("检测到二进制文件，请选择纯文本格式的 JSONL/TXT 文件"))
        }
        var text = String(bytes, StandardCharsets.UTF_8)
        if (text.startsWith("\uFEFF")) {
            text = text.removePrefix("\uFEFF")
        }
        return Result.success(text)
    }

    /**
     * 宽容解析 JSONL / JSON 数组文本：
     * - 自动剥离 Markdown 代码块外壳 (```jsonl / ```json / ```)、空行、行尾多余逗号；
     * - 同时兼容「每行一个 JSON 对象」和「标准 JSON 数组 [...]」；
     * - 逐条独立容错：单行损坏或截断不影响其余合法词条入库；
     * - 自动校验父词指针，记录孤儿节点修复计数（构树时自动回退挂在主词下）。
     */
    fun parseJsonlOrJsonText(rawText: String, nowMs: Long = System.currentTimeMillis()): AiJsonlParseResult {
        val cleaned = rawText
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
        if (cleaned.isBlank()) {
            return AiJsonlParseResult(emptyList(), 0, 0, listOf("输入内容为空"))
        }

        // 先去掉所有围栏行（``` / ```jsonl / ```json）
        val strippedLines = cleaned.lines().filterNot { line ->
            val t = line.trim()
            t.startsWith("```")
        }
        val body = strippedLines.joinToString("\n").trim()

        val dedupMap = LinkedHashMap<String, AiWordRelationRecord>()
        var skipped = 0
        var orphanFixed = 0
        val errors = mutableListOf<String>()

        fun acceptJsonObject(obj: JSONObject, lineLabel: String) {
            val parsed = parseSingleObject(obj, nowMs)
            if (parsed == null) {
                skipped++
                if (errors.size < 5) errors.add("$lineLabel: 缺少合法主词字段 w")
                return
            }
            val (rec, orphans) = parsed
            orphanFixed += orphans
            dedupMap[rec.wordLower] = rec
        }

        // 1. 若整体是一个标准 JSON 数组 [...]，直接整块拆解
        if (body.startsWith("[") && body.endsWith("]")) {
            val arr = runCatching { JSONArray(body) }.getOrNull()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i)
                    if (obj != null) {
                        acceptJsonObject(obj, "第${i + 1}项")
                    } else {
                        skipped++
                    }
                }
                return AiJsonlParseResult(dedupMap.values.toList(), skipped, orphanFixed, errors)
            }
        }

        // 2. 标准 JSONL：按行逐条独立解析（兼容行首序号、行尾逗号或单行前后杂字）
        strippedLines.forEachIndexed { idx, rawLine ->
            var line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("//") || line.startsWith("#")) return@forEachIndexed
            if (line == "[" || line == "]" || line == "],") return@forEachIndexed
            if (line.endsWith(",")) line = line.dropLast(1).trim()
            val firstBrace = line.indexOf('{')
            val lastBrace = line.lastIndexOf('}')
            if (firstBrace < 0 || lastBrace <= firstBrace) {
                skipped++
                if (errors.size < 5) errors.add("第${idx + 1}行: 非 JSON 对象")
                return@forEachIndexed
            }
            val jsonSlice = line.substring(firstBrace, lastBrace + 1)
            val obj = runCatching { JSONObject(jsonSlice) }.getOrNull()
            if (obj == null) {
                skipped++
                if (errors.size < 5) errors.add("第${idx + 1}行: JSON 语法不完整（可能被截断）")
            } else {
                acceptJsonObject(obj, "第${idx + 1}行")
            }
        }

        return AiJsonlParseResult(
            records = dedupMap.values.toList(),
            skippedLineCount = skipped,
            orphanParentFixedCount = orphanFixed,
            errorSamples = errors
        )
    }

    private fun parseSingleObject(obj: JSONObject, nowMs: Long): Pair<AiWordRelationRecord, Int>? {
        val rawW = obj.optString("w", obj.optString("word", "")).trim()
        val wLower = rawW.lowercase(Locale.US)
        if (wLower.length < 2 || !PURE_ASCII_TOKEN.matches(wLower)) return null

        val parentWord = obj.optString("parent", "")
            .trim()
            .lowercase(Locale.US)
            .takeIf { it.isNotEmpty() && it != wLower && PURE_ASCII_TOKEN.matches(it) }
            .orEmpty()

        val rootNote = obj.optString("root", "").trim().take(80)

        val edges = mutableListOf<AiFamilyEdge>()
        val seenChild = HashSet<String>()
        val famArr = obj.optJSONArray("fam")
        if (famArr != null) {
            for (i in 0 until famArr.length()) {
                val item = famArr.optJSONArray(i) ?: continue
                if (item.length() < 4) continue
                val childRaw: String
                val parentRaw: String
                val affixRaw: String
                val posRaw: String
                val meaningRaw: String
                if (item.length() >= 5) {
                    // 定稿规范：固定 5 元素 ["子词","父词","词缀","词性","简明中文"]
                    childRaw = item.optString(0, "").trim()
                    parentRaw = item.optString(1, "").trim()
                    affixRaw = item.optString(2, "").trim()
                    posRaw = item.optString(3, "").trim()
                    meaningRaw = item.optString(4, "").trim()
                } else {
                    // 兜底兼容 4 元素 ["子词","词缀","词性","简明中文"]
                    childRaw = item.optString(0, "").trim()
                    parentRaw = wLower
                    affixRaw = item.optString(1, "").trim()
                    posRaw = item.optString(2, "").trim()
                    meaningRaw = item.optString(3, "").trim()
                }
                val childLower = childRaw.lowercase(Locale.US)
                if (childLower.length < 2 || childLower == wLower || !PURE_ASCII_TOKEN.matches(childLower)) continue
                if (!seenChild.add(childLower)) continue
                val resolvedParent = parentRaw.lowercase(Locale.US).ifBlank { wLower }
                edges.add(
                    AiFamilyEdge(
                        word = childRaw,
                        parent = if (resolvedParent == childLower) wLower else resolvedParent,
                        affix = affixRaw.take(18),
                        pos = posRaw.take(24),
                        meaning = meaningRaw.take(120)
                    )
                )
            }
        }

        // 统计并修正孤儿父词（引用了不在 {w} ∪ fam 中的父词 -> 自动回退到主词 w）
        val validNodeSet = HashSet<String>().apply {
            add(wLower)
            edges.forEach { add(it.word.lowercase(Locale.US)) }
        }
        var orphanCount = 0
        val sanitizedEdges = edges.map { edge ->
            if (edge.parent in validNodeSet) {
                edge
            } else {
                orphanCount++
                edge.copy(parent = wLower)
            }
        }

        val synMap = LinkedHashMap<String, List<String>>()
        val synObj = obj.optJSONObject("syn")
        if (synObj != null) {
            val keys = synObj.keys()
            while (keys.hasNext()) {
                val senseKey = keys.next().trim().take(24)
                if (senseKey.isEmpty()) continue
                val arr = synObj.optJSONArray(senseKey) ?: continue
                val list = mutableListOf<String>()
                val seenSyn = HashSet<String>()
                for (j in 0 until arr.length()) {
                    val sw = arr.optString(j, "").trim()
                    val swLow = sw.lowercase(Locale.US)
                    if (swLow.length >= 2 && swLow != wLower && PURE_ASCII_TOKEN.matches(swLow) && seenSyn.add(swLow)) {
                        list.add(sw)
                    }
                }
                if (list.isNotEmpty()) {
                    synMap[senseKey] = list.take(8)
                }
            }
        }

        return AiWordRelationRecord(
            wordLower = wLower,
            parentWord = parentWord,
            rootNote = rootNote,
            familyEdges = sanitizedEdges,
            synonymsBySense = synMap,
            updatedAt = nowMs
        ) to orphanCount
    }

    fun serializeFamilyEdges(edges: List<AiFamilyEdge>): String {
        val arr = JSONArray()
        for (e in edges) {
            arr.put(
                JSONArray().apply {
                    put(e.word)
                    put(e.parent)
                    put(e.affix)
                    put(e.pos)
                    put(e.meaning)
                }
            )
        }
        return arr.toString()
    }

    fun deserializeFamilyEdges(json: String, fallbackParent: String): List<AiFamilyEdge> {
        if (json.isBlank() || json == "[]") return emptyList()
        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<AiFamilyEdge>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONArray(i) ?: continue
            if (item.length() < 5) continue
            val w = item.optString(0, "").trim()
            if (w.isBlank()) continue
            out.add(
                AiFamilyEdge(
                    word = w,
                    parent = item.optString(1, fallbackParent).trim().lowercase(Locale.US).ifBlank { fallbackParent },
                    affix = item.optString(2, "").trim(),
                    pos = item.optString(3, "").trim(),
                    meaning = item.optString(4, "").trim()
                )
            )
        }
        return out
    }

    fun serializeSynonyms(synMap: Map<String, List<String>>): String {
        val obj = JSONObject()
        for ((sense, words) in synMap) {
            val arr = JSONArray()
            words.forEach { arr.put(it) }
            obj.put(sense, arr)
        }
        return obj.toString()
    }

    fun deserializeSynonyms(json: String): Map<String, List<String>> {
        if (json.isBlank() || json == "{}") return emptyMap()
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, List<String>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val sense = keys.next().trim()
            val arr = obj.optJSONArray(sense) ?: continue
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val w = arr.optString(i, "").trim()
                if (w.isNotBlank()) list.add(w)
            }
            if (sense.isNotBlank() && list.isNotEmpty()) out[sense] = list
        }
        return out
    }

    fun toJsonlLine(rec: AiWordRelationRecord): String {
        val obj = JSONObject()
        obj.put("w", rec.wordLower)
        if (rec.parentWord.isNotBlank()) obj.put("parent", rec.parentWord)
        if (rec.rootNote.isNotBlank()) obj.put("root", rec.rootNote)
        obj.put("fam", JSONArray(serializeFamilyEdges(rec.familyEdges)))
        obj.put("syn", JSONObject(serializeSynonyms(rec.synonymsBySense)))
        return obj.toString()
    }

    /**
     * 一键生成带定稿 JSONL 规则的 AI 校验提示词（附带词书词性与释义防跑偏）
     */
    fun buildPromptForBatch(words: List<WordItem>): String {
        val sb = StringBuilder()
        sb.appendLine("请作为专业英语词源学与四六级/雅思词汇专家，对我提供的单词列表逐一审查「真实同源家族树」和「按中文义项分组的异形同义词」。")
        sb.appendLine()
        sb.appendLine("【严格输出格式（JSONL）】")
        sb.appendLine("1. 每行必须是一个合法的单行 JSON 对象（不要外层 []，行尾不要逗号，不要任何多余解释文字）。")
        sb.appendLine("2. 字段定义：")
        sb.appendLine("   - \"w\": 主词（英文小写）")
        sb.appendLine("   - \"parent\": 可选，直接上位独立母词（如 decision 的 parent 为 \"decide\"；主词本身为词根词则省略）")
        sb.appendLine("   - \"root\": 可选，无独立英语母词的拉丁/希腊粘着词根（如 \"vis = 看\"；自由词根省略）")
        sb.appendLine("   - \"fam\": 真实同源派生词数组，每项必须严格为 5 元素数组 [\"子词\",\"父词\",\"词缀\",\"词性\",\"简明中文\"]；")
        sb.appendLine("     * 支持任意多级挂载（如 [\"decision\",\"decide\",\"-sion\",\"n.\",\"决定\"]，二级写 [\"decisional\",\"decision\",\"+al\",\"adj.\",\"决策的\"]）；")
        sb.appendLine("     * 若主词属于粘着词根家族，第1层同根词的父词统一填主词 w，第2层填对应第1层词；")
        sb.appendLine("     * 严禁放入拼写巧合的伪同源词（如 colon ≠ colony，iron ≠ irony）；")
        sb.appendLine("     * 无家族词必须显式写 \"fam\":[]。")
        sb.appendLine("   - \"syn\": 按中文核心义项分组的异形异根同义词对象 {\"中文义项\":[\"词1\",\"词2\"]}（每组2~5个高频实用词，严禁放同根词）；无合适同义词必须显式写 \"syn\":{}。")
        sb.appendLine("3. 必须逐一覆盖下方全部 ${words.size} 个单词，不可遗漏。")
        sb.appendLine()
        sb.appendLine("【待校验词单】")
        words.forEach { item ->
            val w = item.word.trim()
            val pos = item.pos.ifBlank { item.partOfSpeech }.trim()
            val m = item.meaning.replace("\n", " ").trim()
            if (pos.isNotBlank() || m.isNotBlank()) {
                sb.appendLine("$w | ${listOf(pos, m).filter { it.isNotBlank() }.joinToString(" ")}")
            } else {
                sb.appendLine(w)
            }
        }
        return sb.toString().trimEnd()
    }
}
