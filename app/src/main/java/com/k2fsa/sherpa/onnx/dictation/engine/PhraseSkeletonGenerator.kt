package com.k2fsa.sherpa.onnx.dictation.engine

/**
 * 短语结构骨架生成器 (PhraseSkeletonGenerator)
 * 在盲听听写时不剧透核心实词，但清晰露出短语中的词数与代词/虚词符号 (如 ____ one's ____)
 */
data class PhraseSkeleton(
    val wordCount: Int,
    val skeletonText: String
)

object PhraseSkeletonGenerator {
    private val VISIBLE_TOKENS = setOf(
        "a", "an", "the",
        "to", "of", "in", "on", "for", "with", "at", "by", "from", "as", "about", "into", "through",
        "one's", "ones", "his", "her", "their", "my", "your", "our",
        "sb.", "sb", "sth.", "sth", "sb.'s", "sb's",
        "do", "and", "or", "not"
    )

    fun generate(rawPhrase: String): PhraseSkeleton {
        val clean = rawPhrase.trim().replace(Regex("[\\u200B-\\u200D\\uFEFF\\u00A0\\u3000\\r\\n\\t]+"), " ")
        val tokens = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        val count = tokens.size

        val parts = tokens.map { token ->
            val normalized = token.lowercase().trim(',', ';', '!', '?')
            if (VISIBLE_TOKENS.contains(normalized) || normalized.startsWith("one's") || normalized.startsWith("sb.") || normalized.startsWith("sth.")) {
                token
            } else {
                val length = token.length.coerceIn(3, 8)
                "_".repeat(length)
            }
        }

        return PhraseSkeleton(
            wordCount = count,
            skeletonText = parts.joinToString("  ")
        )
    }
}
