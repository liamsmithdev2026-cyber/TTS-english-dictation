package com.k2fsa.sherpa.onnx.dictation.engine

import com.k2fsa.sherpa.onnx.dictation.model.WordItem

enum class MasteryTier {
    UNTOUCHED,          // 尚未听写 (0次)
    FRAGILE_DANGER,     // 🔴 重灾错词/极易遗忘 (有错误记录)
    CONSOLIDATING,      // 🟡 循环磨合中
    TRULY_MASTERED      // 🟢 巩固掌握/已达标 (全对且多次复习)
}

data class WordQuantifiedMetrics(
    val word: String,
    val wordItem: WordItem,
    val totalReviews: Int,          // 累计听写/复习总次数
    val wordErrCount: Int,          // 单词拼写累计错几次 (权重最高 0.6 / 0.8)
    val meaningErrCount: Int,       // 意思累计错几次 (权重中等 0.3 / 0.4)
    val posErrCount: Int,           // 词性累计错几次 (权重最小 0.1 / 0.15)
    val consecutiveCorrect: Int,    // 最近连续全对次数 (核心抵消指标)
    val masteryScore: Double,       // 量化掌握度得分 (0 ~ 100分)
    val halfLifeDays: Double,       // 真实半衰期/记忆稳定性 S_i (天)
    val currentRetention: Double,   // 当前理论留存率 (0 ~ 100%)
    val masteryTier: MasteryTier    // 量化分级状态
)

data class QuantifiedForecastReport(
    val studiedWordsCount: Int,
    val overallDaysRetention: List<Double>,        // 🔵 全词库综合真实留存曲线 (7个点: 0, 1, 2, 4, 7, 15, 30天)
    val dangerDaysRetention: List<Double>,         // 🔴 重灾错词组真实留存曲线 (7个点)
    val consolidatingDaysRetention: List<Double>,  // 🟡 磨合组曲线 (7个点)
    val masteredDaysRetention: List<Double>,       // 🟢 巩固掌握组真实留存曲线 (7个点)
    val dangerWords: List<WordQuantifiedMetrics>,
    val consolidatingWords: List<WordQuantifiedMetrics>,
    val masteredWords: List<WordQuantifiedMetrics>,
    val avgStabilityOverall: Double = 1.0,         // S_overall
    val avgStabilityDanger: Double = 0.8,          // S_red
    val avgStabilityMastered: Double = 8.0,        // S_green
    val daysUntilDangerThreshold: Double = 1.0     // 预计跌破 60% 警戒线的真实天数 (0.5108 * S_overall)
)

object QuantifiedMasteryEngine {

    val FORECAST_DAYS = listOf(0.0, 1.0, 2.0, 4.0, 7.0, 15.0, 30.0)

    /**
     * 计算单个词条的真实个体记忆稳定性 S_i (单位：天)
     * - 基础稳定性：S_base = 1.5 * (1.8 ^ consecutiveCorrect) 天
     * - 加权错误惩罚折损因子：P_i = 1.0 + (0.8 * wordErrCount) + (0.4 * meaningErrCount) + (0.15 * posErrCount)
     * - 该词最终记忆半衰期：S_i = max(0.4, S_base / P_i)
     */
    fun calculateStabilityDays(item: WordItem): Double {
        if (item.studyStatus == 3) return 30.0 // 已标熟词条给予长周期稳态半衰期
        val consecutive = maxOf(item.consecutiveCorrectCount, item.seqCorrectStreak).coerceAtLeast(0)
        val sBase = 1.5 * Math.pow(1.8, minOf(consecutive, 6).toDouble())

        val wordErr = if (item.wordErrorCount > 0) item.wordErrorCount else item.errorCount
        val meaningErr = item.meaningErrorCount
        val posErr = item.posErrorCount

        // 历史错误惩罚随当前连续全对次数衰减：每多连对1次，旧错阴影大幅减弱
        val rawPenalty = (0.8 * wordErr) + (0.4 * meaningErr) + (0.15 * posErr)
        val decayedPenalty = rawPenalty / (1.0 + consecutive * 0.9)
        val p = 1.0 + decayedPenalty
        return maxOf(0.4, sBase / p)
    }

    /**
     * 评估单个单词的多维量化指标
     */
    fun evaluateWordMetrics(item: WordItem, nowMs: Long = System.currentTimeMillis()): WordQuantifiedMetrics {
        val totalReviews = item.dictationTotalCount
        val wordErr = if (item.wordErrorCount > 0) item.wordErrorCount else item.errorCount
        val meaningErr = item.meaningErrorCount
        val posErr = item.posErrorCount
        val effectiveConsecutive = maxOf(item.consecutiveCorrectCount, item.seqCorrectStreak).coerceAtLeast(0)

        val hasStudied = totalReviews > 0 || item.studyStatus >= 1 || item.lastStudiedTime > 0L || wordErr > 0 || meaningErr > 0

        if (!hasStudied) {
            return WordQuantifiedMetrics(
                word = item.word,
                wordItem = item,
                totalReviews = 0,
                wordErrCount = 0,
                meaningErrCount = 0,
                posErrCount = 0,
                consecutiveCorrect = 0,
                masteryScore = 0.0,
                halfLifeDays = 0.5,
                currentRetention = 0.0,
                masteryTier = MasteryTier.UNTOUCHED
            )
        }

        val s = calculateStabilityDays(item)
        val elapsedDays = if (item.lastStudiedTime > 0L) {
            ((nowMs - item.lastStudiedTime).toDouble() / (1000.0 * 86400.0)).coerceAtLeast(0.0)
        } else 0.0
        val currentRetention = (Math.exp(-elapsedDays / s) * 100.0).coerceIn(5.0, 100.0)

        val masteryScore = if (item.studyStatus == 3) {
            92.0 + minOf(effectiveConsecutive * 2.0, 8.0)
        } else {
            val streakBase = when (effectiveConsecutive) {
                0 -> 22.0
                1 -> 52.0
                2 -> 72.0
                else -> 85.0
            }
            val errPenalty = minOf(wordErr * 6.0 + meaningErr * 3.0 + posErr * 1.5, 22.0) / (1.0 + effectiveConsecutive * 1.2)
            val baseScore = (streakBase - errPenalty).coerceIn(10.0, 95.0)
            val retentionFactor = (currentRetention / 100.0).coerceIn(0.35, 1.0)
            if (effectiveConsecutive == 0) minOf(baseScore, 39.0) else (baseScore * (0.45 + 0.55 * retentionFactor)).coerceIn(10.0, 98.0)
        }

        val tier = when {
            item.studyStatus == 3 || masteryScore >= 80.0 -> MasteryTier.TRULY_MASTERED
            masteryScore >= 40.0 -> MasteryTier.CONSOLIDATING
            else -> MasteryTier.FRAGILE_DANGER
        }

        return WordQuantifiedMetrics(
            word = item.word,
            wordItem = item,
            totalReviews = totalReviews,
            wordErrCount = wordErr,
            meaningErrCount = meaningErr,
            posErrCount = posErr,
            consecutiveCorrect = effectiveConsecutive,
            masteryScore = masteryScore,
            halfLifeDays = s,
            currentRetention = currentRetention,
            masteryTier = tier
        )
    }

    /**
     * 根据当前词库真实数据，分层生成 3 条真实的艾宾浩斯动态留存曲线
     * R(t) = 100.0 * exp(-t / S)
     */
    fun generateForecastReport(
        words: List<WordItem>,
        nowMs: Long = System.currentTimeMillis()
    ): QuantifiedForecastReport {
        val studiedMetrics = words.map { evaluateWordMetrics(it, nowMs) }
            .filter { it.masteryTier != MasteryTier.UNTOUCHED }

        if (studiedMetrics.isEmpty()) {
            return QuantifiedForecastReport(
                studiedWordsCount = 0,
                overallDaysRetention = emptyList(),
                dangerDaysRetention = emptyList(),
                consolidatingDaysRetention = emptyList(),
                masteredDaysRetention = emptyList(),
                dangerWords = emptyList(),
                consolidatingWords = emptyList(),
                masteredWords = emptyList(),
                daysUntilDangerThreshold = 0.0
            )
        }

        val dangerList = studiedMetrics.filter { it.masteryTier == MasteryTier.FRAGILE_DANGER }
            .sortedWith(
                compareByDescending<WordQuantifiedMetrics> { it.wordItem.lastErrorTime }
                    .thenBy { it.masteryScore }
            )
        val consolidatingList = studiedMetrics.filter { it.masteryTier == MasteryTier.CONSOLIDATING }
            .sortedBy { it.halfLifeDays }
        val masteredList = studiedMetrics.filter { it.masteryTier == MasteryTier.TRULY_MASTERED }
            .sortedByDescending { it.halfLifeDays }

        // 计算各群体的平均稳定性 S (天)
        val sOverall = studiedMetrics.map { it.halfLifeDays }.average().coerceAtLeast(0.4)
        val sDanger = if (dangerList.isNotEmpty()) {
            dangerList.map { it.halfLifeDays }.average().coerceAtLeast(0.4)
        } else {
            (sOverall * 0.45).coerceIn(0.6, 1.2) // 基准对照
        }
        val sConsolidating = if (consolidatingList.isNotEmpty()) {
            consolidatingList.map { it.halfLifeDays }.average().coerceAtLeast(0.8)
        } else {
            maxOf(1.5, sOverall * 0.9)
        }
        val sMastered = if (masteredList.isNotEmpty()) {
            masteredList.map { it.halfLifeDays }.average().coerceAtLeast(3.0)
        } else {
            maxOf(8.0, sOverall * 2.2) // 基准对照
        }

        // 使用真实艾宾浩斯公式 R(t) = 100 * exp(-t / S) 产生 7 个时间点留存率
        fun computeRetentionPoints(stability: Double): List<Double> {
            return FORECAST_DAYS.map { t ->
                val r = 100.0 * Math.exp(-t / stability)
                r.coerceIn(0.0, 100.0)
            }
        }

        val overallCurve = computeRetentionPoints(sOverall)
        val dangerCurve = computeRetentionPoints(sDanger)
        val consolidatingCurve = computeRetentionPoints(sConsolidating)
        val masteredCurve = computeRetentionPoints(sMastered)

        // 蓝线与 60% 临界线相交真实预测天数：t_60 = S * ln(100 / 60) = S * 0.5108
        // 建议只基于未标熟词条计算（已经彻底掌握标熟的词不需要拉高或拉低待复习预警天数）
        val unmasteredMetrics = studiedMetrics.filter { it.wordItem.studyStatus != 3 }
        val sUnmastered = if (unmasteredMetrics.isNotEmpty()) {
            unmasteredMetrics.map { it.halfLifeDays }.average().coerceAtLeast(0.4)
        } else {
            sOverall
        }
        val daysTo60 = (sUnmastered * 0.510825).coerceIn(0.2, 30.0)

        return QuantifiedForecastReport(
            studiedWordsCount = studiedMetrics.size,
            overallDaysRetention = overallCurve,
            dangerDaysRetention = dangerCurve,
            consolidatingDaysRetention = consolidatingCurve,
            masteredDaysRetention = masteredCurve,
            dangerWords = dangerList,
            consolidatingWords = consolidatingList,
            masteredWords = masteredList,
            avgStabilityOverall = sOverall,
            avgStabilityDanger = sDanger,
            avgStabilityMastered = sMastered,
            daysUntilDangerThreshold = daysTo60
        )
    }
}
