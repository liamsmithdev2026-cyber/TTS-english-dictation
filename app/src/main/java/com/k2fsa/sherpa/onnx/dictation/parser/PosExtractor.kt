package com.k2fsa.sherpa.onnx.dictation.parser

import com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine

/**
 * 词性提取与补全分析器
 * 1. 优先从词条原中文释义前缀通过正则提取词性 (如 "n. 气候", "vt. 使习惯于", "adj./adv. 共同的")
 * 2. 若原词条无词性，可挂载本机 SQLite 词典库异步查询补全
 */
object PosExtractor {

    // 匹配开头的词性缩写标签 (如 n. vt. vi. adj. adv. phr. 等)
    private val POS_REGEX = Regex(
        """^([a-zA-Z]{1,6}\.?(?:/[a-zA-Z]{1,6}\.?)?)\s*(.*)$"""
    )

    private val KNOWN_POS_PREFIXES = setOf(
        "n.", "v.", "vt.", "vi.", "adj.", "a.", "adv.", "ad.",
        "prep.", "conj.", "pron.", "art.", "num.", "int.", "interj.",
        "phr.", "phrase.", "idiom."
    )

    data class PosResult(
        val pos: String,
        val cleanMeaning: String
    )

    /**
     * 同步提取词性与净化后的中文释义
     */
    fun extract(meaning: String): PosResult {
        val extraction = com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer.extractAndNormalize(
            word = "",
            rawPos = "",
            rawMeaning = meaning
        )
        return PosResult(extraction.pos, extraction.cleanMeaning)
    }

    /**
     * 针对无词性词条，异步从 SQLite 词典库查询补充
     */
    suspend fun resolvePosForWord(word: String, currentPos: String, currentMeaning: String): PosResult {
        if (currentPos.isNotBlank()) {
            return PosResult(currentPos, currentMeaning)
        }

        val extracted = extract(currentMeaning)
        if (extracted.pos.isNotBlank()) {
            return extracted
        }

        // 从离线 SQLite 数据库异步补全
        try {
            val entry = LexiconSqliteEngine.lookup(word)
            if (entry != null && entry.pos.isNotBlank()) {
                val dbPos = if (!entry.pos.endsWith(".")) "${entry.pos}." else entry.pos
                return PosResult(dbPos, currentMeaning.ifBlank { entry.meaningZh })
            }
        } catch (_: Exception) {}

        return PosResult("", currentMeaning)
    }
}
