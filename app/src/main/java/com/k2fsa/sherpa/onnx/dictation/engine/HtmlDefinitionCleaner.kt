package com.k2fsa.sherpa.onnx.dictation.engine

import java.util.regex.Pattern

data class CleanedDefinition(
    val phonetic: String = "",
    val pos: String = "",
    val meaningZh: String = "",
    val rawText: String = ""
)

/**
 * 工业级 HTML/CSS 富文本词典定义清洗器
 * 从 MDX 或外部 DB 的 HTML 释义中精准剔除样式标签，提取出纯音标、词性与中文释义
 */
object HtmlDefinitionCleaner {

    private val HTML_TAG_PATTERN = Pattern.compile("<[^>]*>", Pattern.CASE_INSENSITIVE)
    private val PHONETIC_PATTERN = Pattern.compile("""(\[|/)([\s\S]*?)(\]|/)""")
    private val POS_PATTERN = Pattern.compile("""(?i)\b(n\.|vt\.|vi\.|v\.|adj\.|adv\.|prep\.|conj\.|pron\.|art\.|num\.|int\.|phr\.)\b""")

    fun clean(rawHtml: String): CleanedDefinition {
        if (rawHtml.isBlank()) return CleanedDefinition()

        // 1. 去除 <style>...</style> 和 <script>...</script>
        var text = rawHtml
            .replace(Regex("(?s)<style.*?>.*?</style>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("(?s)<script.*?>.*?</script>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("(?s)<link.*?>", RegexOption.IGNORE_CASE), "")

        // 2. 转换常见换行与分隔标签
        text = text
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</p>"), "\n")
            .replace(Regex("(?i)</li>"), "\n")
            .replace(Regex("(?i)</div>"), "\n")

        // 3. 提取音标 (在剥离标签前或后检索 [ ... ] 或 / ... /)
        var phonetic = ""
        val phMatcher = PHONETIC_PATTERN.matcher(text)
        if (phMatcher.find()) {
            val candidate = phMatcher.group(2)?.trim() ?: ""
            if (candidate.length in 1..40 && candidate.none { it == '<' || it == '>' }) {
                phonetic = candidate
            }
        }

        // 4. 彻底剥离所有 HTML 标签
        var cleanText = HTML_TAG_PATTERN.matcher(text).replaceAll(" ")

        // 5. 解码 HTML 实体
        cleanText = cleanText
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\\s+"), " ")
            .trim()

        // 6. 提取词性 (pos)
        var pos = ""
        val posMatcher = POS_PATTERN.matcher(cleanText)
        if (posMatcher.find()) {
            pos = posMatcher.group(1)?.lowercase() ?: ""
        }

        // 7. 提取中文主释义
        // 过滤包含中文字符的句子或词组
        val lines = cleanText.split(Regex("[\n;；]")).map { it.trim() }.filter { it.isNotBlank() }
        val zhLines = lines.filter { it.any { c -> c in '\u4e00'..'\u9fa5' } }
        val meaningZh = if (zhLines.isNotEmpty()) {
            zhLines.take(3).joinToString("; ")
        } else {
            cleanText.take(120)
        }

        return CleanedDefinition(
            phonetic = phonetic,
            pos = pos,
            meaningZh = meaningZh.trim(),
            rawText = cleanText
        )
    }
}
