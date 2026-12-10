package com.k2fsa.sherpa.onnx.dictation.engine

import com.k2fsa.sherpa.onnx.dictation.model.WordItem

/**
 * 科学加权艾宾浩斯遗忘曲线引擎
 * 针对单词拼写错 (权重 0.60)、中文意思错 (权重 0.30)、词性错 (权重 0.10) 三维细粒度动态计算记忆脆弱度与稳定性
 */
object WeightedEbbinghausCalculator {
    // 权重定义：单词错 0.60，意思错 0.30，词性错 0.10
    const val WEIGHT_WORD_ERR = 0.60
    const val WEIGHT_MEANING_ERR = 0.30
    const val WEIGHT_POS_ERR = 0.10

    // 标准艾宾浩斯阶段间隔天数 (Stage 0 ~ 6)
    val BASE_INTERVAL_DAYS = doubleArrayOf(0.5, 1.0, 2.0, 4.0, 7.0, 15.0, 30.0)

    /**
     * 当导入一次三维批改结果后，更新该词的艾宾浩斯阶段与记忆稳定性 S
     */
    fun evaluateAfterGrading(
        currentStage: Int,
        wordErrTotal: Int,
        posErrTotal: Int,
        meaningErrTotal: Int,
        isWordOkNow: Boolean,
        isPosOkNow: Boolean,
        isMeaningOkNow: Boolean
    ): Pair<Int, Double> {
        // 1. 根据本次三个维度的对错，决定记忆阶段 (Stage) 的进退：
        val nextStage = when {
            // 只要单词拼写错了（最严重）：直接打回 Stage 0（明天必须重默！）
            !isWordOkNow -> 0
            // 单词写对了，但中文意思错了（中等严重）：阶段回退 2 级
            !isMeaningOkNow -> (currentStage - 2).coerceAtLeast(0)
            // 单词和意思全对，仅仅是词性写错了（影响最小）：阶段仅回退 1 级（若已在 Stage 1 以上则保底 Stage 1）
            !isPosOkNow -> (currentStage - 1).coerceAtLeast(0)
            // 三个维度全对：完美晋升到下一个艾宾浩斯周期！
            else -> (currentStage + 1).coerceAtMost(BASE_INTERVAL_DAYS.size - 1)
        }

        // 2. 计算历史综合错误脆弱度指数 V (Vulnerability Index)
        val vulnerability = (wordErrTotal * WEIGHT_WORD_ERR) +
                            (meaningErrTotal * WEIGHT_MEANING_ERR) +
                            (posErrTotal * WEIGHT_POS_ERR)

        // 3. 计算动态记忆稳定性 S (单位：天)。错误权重越高，稳定性越短，遗忘越快！
        val baseDays = BASE_INTERVAL_DAYS[nextStage]
        val stabilityDays = (baseDays / (1.0 + 0.45 * vulnerability)).coerceAtLeast(0.25)

        return Pair(nextStage, stabilityDays)
    }

    /**
     * 实时计算某个单词在当前时刻的记忆留存率 R(t) (0.0 ~ 100.0%)
     * 公式：R(t) = exp(- elapsedDays / stabilityDays) * 100
     */
    fun calculateRetentionPercentage(
        lastStudiedTimeMs: Long,
        stabilityDays: Double,
        nowMs: Long = System.currentTimeMillis()
    ): Double {
        if (lastStudiedTimeMs <= 0L) return 0.0
        val elapsedDays = ((nowMs - lastStudiedTimeMs).coerceAtLeast(0L)).toDouble() / (1000.0 * 3600.0 * 24.0)
        val safeStability = stabilityDays.coerceAtLeast(0.1)
        return (kotlin.math.exp(-elapsedDays / safeStability) * 100.0).coerceIn(0.0, 100.0)
    }

    /**
     * 预测未来天数点 (0d, 1d, 2d, 4d, 7d, 15d) 对应的留存率百分比
     */
    fun predictCurve(
        stabilityDays: Double,
        days: List<Double> = listOf(0.0, 1.0, 2.0, 4.0, 7.0, 15.0)
    ): List<Double> {
        val safeStability = stabilityDays.coerceAtLeast(0.1)
        return days.map { d ->
            (kotlin.math.exp(-d / safeStability) * 100.0).coerceIn(0.0, 100.0)
        }
    }

    data class WeightedCurveGroup(
        val redSpellingErrorWords: List<WordItem>,
        val yellowMeaningErrorWords: List<WordItem>,
        val greenStableWords: List<WordItem>
    )

    /**
     * 将词库划分为三维加权衰减曲线群组
     */
    fun partitionWords(words: List<WordItem>): WeightedCurveGroup {
        val red = mutableListOf<WordItem>()
        val yellow = mutableListOf<WordItem>()
        val green = mutableListOf<WordItem>()

        for (w in words) {
            val wordErr = if (w.wordErrorCount > 0) w.wordErrorCount else w.errorCount
            when {
                wordErr > 0 -> red.add(w)
                w.meaningErrorCount > 0 -> yellow.add(w)
                else -> green.add(w)
            }
        }
        return WeightedCurveGroup(red, yellow, green)
    }
}
