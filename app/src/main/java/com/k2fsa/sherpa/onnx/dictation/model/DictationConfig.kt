package com.k2fsa.sherpa.onnx.dictation.model

enum class DictationMode {
    LISTEN_PRONUNCIATION, // 0: 听发音 (写单词/释义)
    LISTEN_MEANING        // 1: 听释义 (写单词)
}

enum class DictationSessionType {
    REGULAR_SEQUENTIAL,
    REGULAR_RANDOM,
    DAILY_TASK,
    FINAL_MASTERY_CHECK
}

data class DictationConfig(
    val mode: Int = 0,                  // 0: 听发音, 1: 听释义
    val repeatCount: Int = 2,           // 每个单词播放次数: 1, 2, 3
    val intervalSeconds: Int = 2,       // 每次播放间隔基准秒数: 2, 4, 6, 8
    val autoPlayNext: Boolean = true,   // 核心开关：自动播放下一词（默认必须为 true！）
    val adaptiveInterval: Boolean = true, // 智能自适应间隔（按单词/短语长度动态自适应书写时间）
    val contentFilter: Int = 0,         // 听写内容范围: 0: 全部(混合), 1: 仅单词, 2: 仅短语
    val phraseBroadcastMode: Int = 1,   // 短语播报模式档位: 0: 1.0x, 1: 1.05x, 2: 1.15x, 3: 1.25x
    val phraseSpeed: Float = 1.05f,     // 短语朗读语速: 默认 1.05f (支持 1.0f, 1.05f, 1.15f, 1.25f 档位)
    val phraseIntervalSeconds: Int = 3, // 短语写中文意思间隔: 2, 3(默认推荐), 4 秒
    val phraseSkeletonHint: Boolean = true, // 盲听时显示短语词数与代词骨架 (如: ____ one's ____)
    val isRandomOrder: Boolean = false  // 播放顺序: false: 顺序 (A-Z/默认), true: 🔀 随机排序
) {
    val playCount: Int get() = repeatCount
    val isPhraseMode: Boolean get() = contentFilter == FILTER_PHRASES_ONLY

    fun getEffectivePhraseSpeed(): Float {
        return if (phraseSpeed > 0f) {
            phraseSpeed
        } else {
            when (phraseBroadcastMode) {
                0 -> 1.0f
                2 -> 1.15f
                3 -> 1.25f
                else -> 1.05f
            }
        }
    }

    constructor(
        mode: DictationMode,
        playCount: Int = 2,
        intervalSeconds: Int = 2,
        autoPlayNext: Boolean = true,
        adaptiveInterval: Boolean = true,
        contentFilter: Int = 0,
        phraseBroadcastMode: Int = 1,
        phraseIntervalSeconds: Int = 3,
        phraseSkeletonHint: Boolean = true,
        isRandomOrder: Boolean = false,
        phraseSpeed: Float = 1.05f
    ) : this(
        mode = if (mode == DictationMode.LISTEN_MEANING) 1 else 0,
        repeatCount = playCount,
        intervalSeconds = intervalSeconds,
        autoPlayNext = autoPlayNext,
        adaptiveInterval = adaptiveInterval,
        contentFilter = contentFilter,
        phraseBroadcastMode = phraseBroadcastMode,
        phraseSpeed = phraseSpeed,
        phraseIntervalSeconds = phraseIntervalSeconds,
        phraseSkeletonHint = phraseSkeletonHint,
        isRandomOrder = isRandomOrder
    )

    val dictationMode: DictationMode
        get() = if (mode == 1) DictationMode.LISTEN_MEANING else DictationMode.LISTEN_PRONUNCIATION

    companion object {
        const val FILTER_ALL = 0
        const val FILTER_WORDS_ONLY = 1
        const val FILTER_PHRASES_ONLY = 2

        /**
         * 单词/短语长度智能自适应等待时间算法：
         * - 以用户的设定秒数为基准（默认 2 秒 = 2000ms）
         * - 短单词（<= 5 字符，如 act, bet, run）：用户书写极快，直接等待基准秒数 (额外 +0ms)
         * - 中长单词（6 ~ 9 字符，如 banana, climate）：基准秒数 + 0.7s (700ms)
         * - 超长单词（>= 10 字符，如 contemplate, environment）：基准秒数 + 1.5s (1500ms)
         * - 英文短语（无论含多少空格）：由于纸笔听写只写几个汉字意思，固定只在基准时间上增加 +0.8s (800ms)，严禁无限累加
         * - 全局硬性上限：无论何种自适应情况，额外增加时间最高不得超过 +2.0s (+2000ms)
         */
        fun calculateWaitTimeMs(text: String, baseIntervalSec: Int, isAdaptive: Boolean): Long {
            val baseMs = (baseIntervalSec.coerceAtLeast(1)) * 1000L
            if (!isAdaptive) {
                return baseMs
            }
            val trimmed = text.trim()
            val isPhrase = trimmed.contains(" ")

            val extraMs = if (isPhrase) {
                800L
            } else {
                val charLen = trimmed.length
                when {
                    charLen <= 5 -> 0L
                    charLen in 6..9 -> 700L
                    else -> 1500L
                }
            }
            val cappedExtraMs = extraMs.coerceIn(0L, 2000L)
            return baseMs + cappedExtraMs
        }

        /**
         * 听写模式切换（全部 / 仅单词 / 仅短语）时的智能顺延起点算法（严禁直接跳回开头）
         *
         * @param fullOrderedList 当前单元/排序下的完整词条列表（包含单词和短语）
         * @param filteredList 按“仅单词”或“仅短语”过滤后的目标听写列表
         * @param anchorWordId 用户当前定位/选中的词条 ID（可能是一个短语，也可能是一个单词）
         * @return 在 filteredList 中应该开始听写的正确索引
         */
        fun resolveSmartStartIndex(
            fullOrderedList: List<WordItem>,
            filteredList: List<WordItem>,
            anchorWordId: String?
        ): Int {
            if (filteredList.isEmpty() || anchorWordId.isNullOrBlank()) return 0

            // 1. 如果锚点词本身就在过滤后的列表里，直接返回它的位置
            val directIndex = filteredList.indexOfFirst { it.id == anchorWordId }
            if (directIndex >= 0) return directIndex

            // 2. 如果锚点词不在过滤列表里（例如锚点是短语，但用户切换成了“仅听写单词”）：
            // 先找到该锚点词在完整列表 fullOrderedList 中的位置 anchorPos
            val anchorPosInFull = fullOrderedList.indexOfFirst { it.id == anchorWordId }
            if (anchorPosInFull < 0) return 0

            val filteredIdSet = filteredList.map { it.id }.toSet()

            // 3. 从 anchorPosInFull + 1 开始往后扫描，找到紧挨着它的【下一个符合当前过滤模式的词】！
            for (i in (anchorPosInFull + 1) until fullOrderedList.size) {
                val candidateId = fullOrderedList[i].id
                if (candidateId in filteredIdSet) {
                    // 找到了紧跟在它后面的第一个单词（或短语），返回其在 filteredList 中的真实索引！
                    return filteredList.indexOfFirst { it.id == candidateId }.coerceAtLeast(0)
                }
            }

            // 4. 如果它后面已经到底部没有符合条件的词了，则往前找离它最近的一个，绝不盲目跳回 0！
            for (i in (anchorPosInFull - 1) downTo 0) {
                val candidateId = fullOrderedList[i].id
                if (candidateId in filteredIdSet) {
                    return filteredList.indexOfFirst { it.id == candidateId }.coerceAtLeast(0)
                }
            }

            return 0
        }
    }
}
