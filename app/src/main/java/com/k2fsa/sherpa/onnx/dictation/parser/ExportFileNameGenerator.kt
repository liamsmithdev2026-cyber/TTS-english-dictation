package com.k2fsa.sherpa.onnx.dictation.parser

import com.k2fsa.sherpa.onnx.dictation.model.ChapterInfo

/**
 * 导出 TXT 规范化动态命名生成器
 * 严格按照命名公式：{词书名称}_第{单元序号}单元_{单元名称}.txt
 */
object ExportFileNameGenerator {

    fun generate(
        wordbookTitle: String,
        selectedChapterIds: Set<String>,
        allChapters: List<ChapterInfo>
    ): String {
        val safeTitle = wordbookTitle.ifBlank { "我的词书" }.replace(Regex("""[\\/:*?"<>|]"""), "_")

        if (selectedChapterIds.isEmpty() || (allChapters.isNotEmpty() && selectedChapterIds.size >= allChapters.size)) {
            return "${safeTitle}_全部单元.txt"
        }

        val selectedChapters = allChapters.filter { it.id in selectedChapterIds }
        if (selectedChapters.isEmpty()) {
            return "${safeTitle}_全部单元.txt"
        }

        fun parseChapterSegment(chapter: ChapterInfo, fallbackIndex: Int): String {
            val name = chapter.name.trim()
            val regex = Regex("""^(?:#|Chapter\s*|Unit\s*|第)?\s*(\d+)\s*(?:单元|章)?\s*(.*)$""", RegexOption.IGNORE_CASE)
            val match = regex.find(name)
            if (match != null) {
                val num = match.groupValues[1]
                val subName = match.groupValues[2].trim().replace(Regex("""[\\/:*?"<>|]"""), "_")
                return if (subName.isNotBlank()) "第${num}单元_${subName}" else "第${num}单元"
            }
            val cleanName = name.replace(Regex("""[\\/:*?"<>|]"""), "_")
            return if (cleanName.isNotBlank()) "第${fallbackIndex}单元_${cleanName}" else "第${fallbackIndex}单元"
        }

        return when {
            selectedChapters.size == 1 -> {
                val seg = parseChapterSegment(selectedChapters.first(), 1)
                "${safeTitle}_${seg}.txt"
            }
            selectedChapters.size in 2..3 -> {
                val segments = selectedChapters.mapIndexed { idx, ch -> parseChapterSegment(ch, idx + 1) }
                "${safeTitle}_${segments.joinToString("_")}.txt"
            }
            else -> {
                val firstSeg = parseChapterSegment(selectedChapters.first(), 1)
                val firstUnitPrefix = firstSeg.substringBefore("_")
                "${safeTitle}_${firstUnitPrefix}等${selectedChapters.size}个单元.txt"
            }
        }
    }
}
