package com.k2fsa.sherpa.onnx.dictation.parser

import com.k2fsa.sherpa.onnx.dictation.model.WordItem

/**
 * 词性与中文释义标准化分离器与格式化工具
 * 1. 自动利用正则从中文释义前缀剥离词性 (如 "n. 气候", "vt. 使习惯于", "adj./adv. 共同的")
 * 2. 针对包含空格的复合词/习语短语 (如 "a piece of cake")，自动补全为 "phr."
 * 3. 规范化 UI 显示：[n.] 气候、[vt.] 使习惯于、[phr.] 小菜一碟
 */
object PosAndMeaningFormatter {

    // 匹配释义开头的词性标签：如 n.、vt.、vi.、adj.、adv.、phr. 或多词性如 adj./adv.
    private val POS_REGEX = Regex(
        """^([a-zA-Z]{1,8}(?:\.?/[a-zA-Z]{1,8})*\.?)\s*(.*)$"""
    )

    private val KNOWN_POS_SET = setOf(
        "n.", "v.", "vt.", "vi.", "adj.", "a.", "adv.", "ad.",
        "prep.", "conj.", "pron.", "art.", "num.", "int.", "interj.",
        "phr.", "phrase.", "idiom."
    )

    data class FormattedPosMeaning(
        val pos: String,               // 干净的词性标签，如 "n.", "vt.", "phr."
        val meaning: String,           // 干净的中文释义，如 "气候", "使习惯于"
        val inlineDisplayText: String  // 行内拼接格式，如 "[n.] 气候"
    )

    /**
     * 对外部输入的 word, pos, meaning 进行全量规范化分离
     */
    fun format(word: String, rawPos: String?, rawMeaning: String?): FormattedPosMeaning {
        val extraction = com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer.extractAndNormalize(
            word = word,
            rawPos = rawPos,
            rawMeaning = rawMeaning
        )

        val inline = when {
            extraction.pos.isNotBlank() && extraction.cleanMeaning.isNotBlank() -> "[${extraction.pos}] ${extraction.cleanMeaning}"
            extraction.pos.isNotBlank() -> "[${extraction.pos}]"
            extraction.cleanMeaning.isNotBlank() -> extraction.cleanMeaning
            else -> ""
        }

        return FormattedPosMeaning(
            pos = extraction.pos,
            meaning = extraction.cleanMeaning,
            inlineDisplayText = inline
        )
    }

    /**
     * 对现有的 WordItem 进行标准化回填
     */
    fun formatWordItem(item: WordItem): WordItem {
        val result = format(item.word, item.pos.ifBlank { item.partOfSpeech }, item.meaning)
        return item.copy(
            pos = result.pos,
            partOfSpeech = result.pos,
            meaning = result.meaning
        )
    }
}
