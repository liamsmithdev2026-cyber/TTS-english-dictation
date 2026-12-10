package com.k2fsa.sherpa.onnx.dictation.engine

/**
 * 中国词书专属缩写展开与短语防截断预处理器 (安全纯净版)
 * 根治两大顽疾：
 * 1. redeem one's promise 在 one's 处被当成非法标点或词表缺失导致中断：将 one's 转为词表必有的 ones
 * 2. 词书缩写 sb./sth./sb.'s 转换与标点清理：转为标准词汇并移除引发断句的标点，绝不加句号 '.'
 */
object PhraseTextPreprocessor {

    fun prepareTextForTts(rawInput: String): String {
        var text = rawInput
            .replace("’", "'")
            .replace("‘", "'")
            .replace("`", "'")
            .replace(Regex("[\\u200B-\\u200D\\uFEFF\\u00A0\\u3000\\r\\n\\t]+"), " ")
            .trim()

        text = text.replace("(", " ").replace(")", " ")
            .replace("[", " ").replace("]", " ")
            .replace("...", " ").replace("…", " ")

        // 1. 解决 one's / sb.'s 在 lexicon.txt 中查不到词条导致中断的问题：
        text = text
            .replace(Regex("\\bsb\\.'s\\b", RegexOption.IGNORE_CASE), "somebody")
            .replace(Regex("\\bsb's\\b", RegexOption.IGNORE_CASE), "somebody")
            .replace(Regex("\\bone's\\b", RegexOption.IGNORE_CASE), "ones")
            .replace(Regex("\\bsb\\.\\b", RegexOption.IGNORE_CASE), "somebody")
            .replace(Regex("\\bsb\\b", RegexOption.IGNORE_CASE), "somebody")
            .replace(Regex("\\bsth\\.\\b", RegexOption.IGNORE_CASE), "something")
            .replace(Regex("\\bsth\\b", RegexOption.IGNORE_CASE), "something")
            .replace(Regex("\\bswh\\.\\b", RegexOption.IGNORE_CASE), "somewhere")
            .replace(Regex("\\bswh\\b", RegexOption.IGNORE_CASE), "somewhere")
            .replace(Regex("\\bdo\\.\\b", RegexOption.IGNORE_CASE), "do")

        // 移除其余所有格的 's 符号和标点符号
        text = text.replace("'s", "")
        text = text.replace("'", "")
        text = text.replace(Regex("[.,!?;:\"/\\\\|_\\-]+"), " ")

        text = text.replace(Regex("\\s+"), " ").trim().lowercase()
        return text
    }
}
