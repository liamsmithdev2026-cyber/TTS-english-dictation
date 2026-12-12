package com.k2fsa.sherpa.onnx.dictation.engine

import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.DictationHistoryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.GeneralSettingsRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DailyRecommendationPlan(
    val words: List<WordItem> = emptyList(),
    val totalCount: Int = 0,
    val disasterErrorCount: Int = 0,
    val retentionRecallCount: Int = 0,
    val newWordsCount: Int = 0,
    val summaryText: String = "",
    val recallReasons: Map<String, String> = emptyMap()
)

data class RecommendationSummary(
    val totalWords: Int = 0,
    val reviewRecallCount: Int = 0,
    val newWordsCount: Int = 0,
    val disasterErrorCount: Int = 0,
    val retentionRecallCount: Int = 0,
    val summaryText: String = ""
)

data class TomorrowForecastItem(
    val wordItem: WordItem,
    val reasonTag: String,
    val reasonDetail: String,
    val category: String, // "RED", "YELLOW", "GREEN"
    val predictedRetention: Int
)

object DailyRecommendationEngine {

    /**
     * 计算三维弱项得分 (WeaknessScore) - 保持历史兼容
     */
    fun calculateWeaknessScore(item: WordItem, retentionPercent: Double): Double {
        val wordErr = if (item.wordErrorCount > 0) item.wordErrorCount else item.errorCount
        val weightedErrorScore = (wordErr * 10.0) + (item.meaningErrorCount * 5.0) + (item.posErrorCount * 2.0)
        val totalTries = item.dictationTotalCount.coerceAtLeast(1)
        val errorRate = ((wordErr + item.meaningErrorCount).toDouble() / totalTries).coerceIn(0.0, 2.0)
        val masteryDiscount = when (item.consecutiveCorrectCount) {
            0 -> 1.5
            1 -> 1.0
            2 -> 0.5
            else -> 0.1
        }
        val forgettingUrgency = ((100.0 - retentionPercent) / 100.0).coerceIn(0.0, 1.0)
        return (weightedErrorScore * (1.0 + errorRate) * masteryDiscount) + (forgettingUrgency * 15.0)
    }

    /**
     * 科学“综合掌握分”计算函数 (0.0 ~ 100.0)
     * 分数越低，代表越容易忘、掌握越薄弱、越急需在【今日完成】里抽检
     */
    fun calculateMasteryScore(item: WordItem, retentionPercent: Double): Double {
        // 1. 实时记忆留存率 R(t)（权重 50%）
        val retentionScore = retentionPercent.coerceIn(0.0, 100.0)

        // 2. 连续正确稳定度（权重 30%）
        val streak = maxOf(item.seqCorrectStreak, item.consecutiveCorrectCount)
        val streakScore = when {
            streak == 0 -> 0.0
            streak == 1 -> 40.0
            streak == 2 -> 75.0
            else -> 100.0
        }

        // 3. 近期抗错韧性（权重 20%，按拼写错 1.0 > 意思错 0.5 > 词性错 0.2 加权）
        val wordErr = if (item.wordErrorCount > 0) item.wordErrorCount else item.errorCount
        val weightedErr = (wordErr * 1.0) + (item.meaningErrorCount * 0.5) + (item.posErrorCount * 0.2)
        val totalTries = item.dictationTotalCount.coerceAtLeast(1)
        val accuracyScore = ((1.0 - (weightedErr / (totalTries + 1.0))).coerceIn(0.0, 1.0)) * 100.0

        return (retentionScore * 0.50) + (streakScore * 0.30) + (accuracyScore * 0.20)
    }

    /**
     * 基于综合掌握分与科学遗忘曲线生成【今日完成】动态抽检词单
     * 核心原则：仅召回昨天及更早历史日期已学过、且即将遗忘或到达艾宾浩斯节点的词；
     * 严禁将“今天新学/今天刚听写或今天刚出错”的词塞入今日完成（今天错题由【复习】卡片处理）。
     */
    suspend fun generateRecommendationPlan(
        repository: WordbookRepository
    ): DailyRecommendationPlan = withContext(Dispatchers.IO) {
        val currentWb = repository.currentWordbookFlow.value ?: return@withContext DailyRecommendationPlan()
        val allWords = repository.getWords(currentWb.id)
            .filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_WRITE }
        if (allWords.isEmpty()) return@withContext DailyRecommendationPlan()

        val dailyProgress = DictationHistoryRepository.dailyProgressFlow.value
        // 若用户已在【通用设置】中一键清空今日队列，立即返回空队列 (归零)
        if (dailyProgress.isQueueCleared) {
            return@withContext DailyRecommendationPlan(
                words = emptyList(),
                totalCount = 0,
                summaryText = "今日完成待听写队列已清空",
                recallReasons = emptyMap()
            )
        }

        val completedKeys = dailyProgress.todayTaskCompletedWordKeys ?: emptySet()
        val now = System.currentTimeMillis()
        val selectedIds = mutableSetOf<String>()
        val resultList = mutableListOf<WordItem>()
        val recallReasons = mutableMapOf<String, String>()

        // 计算今日零点时间戳（自然日隔离边界）
        val todayCal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val todayStartMs = todayCal.timeInMillis
        val oneDayMs = 24L * 3600L * 1000L

        // 1. 历史已学但未标熟候选池 (排除 studyStatus == 3 已标熟，以及今日任何已学习/已出错词条)
        val candidateWords = allWords.filter { word ->
            if (word.studyStatus == 3) return@filter false

            val wordKey = word.word.lowercase().trim()

            // 规则 1：已经在今日完成打卡集合中的词 -> 直接剔除
            if (completedKeys.contains(word.id) || completedKeys.contains(wordKey)) {
                return@filter false
            }

            // 规则 2：严格跨日隔离（除了今天学习的东西以外！）
            // 只要该词在今天（今日 00:00 之后）已经听写、批改或报错过，就绝不进入今日完成：
            // - 今天新学的词 -> 明天按遗忘曲线自动唤醒
            // - 今天出错的词 -> 直接归入旁边的【复习】错题队列，明天再进入今日完成强化
            if (word.lastStudiedTime >= todayStartMs || word.lastErrorTime >= todayStartMs) {
                return@filter false
            }

            // 规则 3：必须是历史上确实学过或有听写/报错记录的词
            word.studyStatus > 0 || word.lastStudiedTime > 0L || word.errorCount > 0 || word.wordErrorCount > 0 || word.dictationTotalCount > 0
        }

        val evaluatedCandidates = candidateWords.map { word ->
            val effectiveStability = if (word.memoryStability > 0.0) {
                word.memoryStability
            } else {
                QuantifiedMasteryEngine.calculateStabilityDays(word)
            }
            val retention = WeightedEbbinghausCalculator.calculateRetentionPercentage(
                lastStudiedTimeMs = word.lastStudiedTime,
                stabilityDays = effectiveStability,
                nowMs = now
            )
            val mastery = calculateMasteryScore(word, retention)
            Triple(word, retention, mastery)
        }

        // 科学跨日遗忘入池条件：
        // 1. 昨日/历史次日首次或零连对巩固：Stage <= 1 或连对次数 <= 1（跨过自然日睡了一觉后必须进行首轮检验巩固）
        // 2. 遗忘临界到期词：留存率跌破临界线（复习中 <= 75%，熟词终检待测态 <= 65%）
        // 3. 艾宾浩斯周期到期：elapsedDays >= BASE_INTERVAL_DAYS[stage] * 0.8
        // 4. 低掌握分薄弱词：masteryScore < 65.0
        // 5. 历史近期错词（1~7 天内曾出错且尚未连续全对 >= 2 次）
        val qualifiedCandidates = evaluatedCandidates.filter { (w, ret, mastery) ->
            val isDayOneConsolidation = w.ebbinghausStage <= 1 || w.consecutiveCorrectCount <= 1
            val criticalThreshold = if (w.studyStatus == 2) 65.0 else 75.0
            val isCriticalRetention = ret <= criticalThreshold
            val intervalDays = WeightedEbbinghausCalculator.BASE_INTERVAL_DAYS.getOrElse(w.ebbinghausStage.coerceIn(0, WeightedEbbinghausCalculator.BASE_INTERVAL_DAYS.lastIndex)) { 2.0 }
            val elapsedDays = if (w.lastStudiedTime > 0L) ((now - w.lastStudiedTime).coerceAtLeast(0L)).toDouble() / oneDayMs else 999.0
            val isIntervalDue = w.lastStudiedTime > 0L && elapsedDays >= intervalDays * 0.8
            val isLowMastery = mastery < 65.0
            val isHistoricalRecentError = w.lastErrorTime > 0L &&
                w.lastErrorTime >= (now - 7L * oneDayMs) &&
                w.consecutiveCorrectCount < 2

            isDayOneConsolidation || isCriticalRetention || isIntervalDue || isLowMastery || isHistoricalRecentError
        }.sortedWith(
            compareBy<Triple<WordItem, Double, Double>> { if (it.first.studyStatus == 2) 1 else 0 } // 优先抽检仍处于复习中 (status=1) 的遗忘词
                .thenBy { it.third } // 掌握分从低到高（最薄弱/快忘光的排最前）
                .thenBy { it.second } // 留存率从低到高
                .thenBy { it.first.lastStudiedTime } // 越久未复习排越前
        )

        // 合理防过载上限（默认 60 词）
        val maxLimit = 60
        val selectedPool = qualifiedCandidates.take(maxLimit)

        var disasterCount = 0
        var retentionRecallCount = 0

        for ((w, ret, mastery) in selectedPool) {
            if (selectedIds.add(w.id)) {
                resultList.add(w)

                val wordErr = if (w.wordErrorCount > 0) w.wordErrorCount else w.errorCount
                val totalErr = wordErr + w.meaningErrorCount + w.posErrorCount

                val isHighRisk = mastery < 45.0 || (w.lastErrorTime > 0L && w.consecutiveCorrectCount == 0)
                if (isHighRisk) {
                    disasterCount++
                } else {
                    retentionRecallCount++
                }

                val dayLabel = when {
                    w.lastStudiedTime <= 0L -> "历史"
                    else -> {
                        // 计算自然日差值
                        val studiedCal = java.util.Calendar.getInstance().apply {
                            timeInMillis = w.lastStudiedTime
                            set(java.util.Calendar.HOUR_OF_DAY, 0)
                            set(java.util.Calendar.MINUTE, 0)
                            set(java.util.Calendar.SECOND, 0)
                            set(java.util.Calendar.MILLISECOND, 0)
                        }
                        val diffDays = ((todayStartMs - studiedCal.timeInMillis) / oneDayMs).toInt().coerceAtLeast(1)
                        when (diffDays) {
                            1 -> "昨天"
                            2 -> "前天"
                            else -> "${diffDays}天前"
                        }
                    }
                }

                val reason = when {
                    wordErr > 0 && w.consecutiveCorrectCount == 0 -> "$dayLabel·易错重温 (${ret.toInt()}%)"
                    ret <= 50.0 -> "$dayLabel·重度遗忘 (${ret.toInt()}%)"
                    ret <= 75.0 -> "$dayLabel·遗忘临界 (${ret.toInt()}%)"
                    w.ebbinghausStage <= 1 || w.consecutiveCorrectCount <= 1 -> "$dayLabel·次日巩固"
                    totalErr >= 2 -> "$dayLabel·累计错${totalErr}次"
                    else -> "$dayLabel·周期复检"
                }
                recallReasons[w.id] = reason
            }
        }

        // C. 补充新词推进 (受通用设置配置调控：0 / 10 / 20，默认 0 词纯复习检验模式)
        val newWordsAllowed = GeneralSettingsRepository.dailyNewWordsSupplement.value
        var newCount = 0
        if (newWordsAllowed > 0 && selectedIds.size < maxLimit) {
            val remainingCap = maxLimit - selectedIds.size
            val newWords = allWords.filter {
                it.studyStatus == 0 &&
                it.lastStudiedTime < todayStartMs &&
                it.lastErrorTime < todayStartMs &&
                !completedKeys.contains(it.id) &&
                !completedKeys.contains(it.word.lowercase().trim())
            }.take(minOf(newWordsAllowed, remainingCap))

            for (w in newWords) {
                if (selectedIds.add(w.id)) {
                    resultList.add(w)
                    newCount++
                    recallReasons[w.id] = "进阶新词"
                }
            }
        }

        val totalWords = resultList.size
        val summaryText = if (totalWords == 0) {
            "今日暂无待复习历史词汇，昨日及往期词汇均在安全留存区！"
        } else {
            val suffix = if (newCount > 0) " + 补充新词 $newCount 词）" else "）"
            "🎯 跨日遗忘科学召回：共 $totalWords 词（历史薄弱错词 $disasterCount 词 + 昨日/往期到期巩固 $retentionRecallCount 词$suffix"
        }

        DailyRecommendationPlan(
            words = resultList,
            totalCount = totalWords,
            disasterErrorCount = disasterCount,
            retentionRecallCount = retentionRecallCount,
            newWordsCount = newCount,
            summaryText = summaryText,
            recallReasons = recallReasons
        )
    }

    /**
     * 预测明日预计检验词单 (艾宾浩斯遗忘曲线与错题强制召回算法)
     */
    suspend fun generateTomorrowForecast(
        repository: WordbookRepository
    ): List<TomorrowForecastItem> = withContext(Dispatchers.IO) {
        val currentWb = repository.currentWordbookFlow.value ?: return@withContext emptyList()
        val allWords = repository.getWords(currentWb.id)
            .filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_WRITE }
        if (allWords.isEmpty()) return@withContext emptyList()

        val now = System.currentTimeMillis()
        val tomorrowMs = now + 24L * 3600L * 1000L

        val result = mutableListOf<TomorrowForecastItem>()
        val studiedWords = allWords.filter {
            it.studyStatus != 3 && (it.studyStatus > 0 || it.lastStudiedTime > 0 || it.errorCount > 0 || it.wordErrorCount > 0)
        }

        for (w in studiedWords) {
            val retTomorrow = WeightedEbbinghausCalculator.calculateRetentionPercentage(
                lastStudiedTimeMs = w.lastStudiedTime,
                stabilityDays = w.memoryStability,
                nowMs = tomorrowMs
            ).toInt()

            val wordErr = if (w.wordErrorCount > 0) w.wordErrorCount else w.errorCount
            val isRecentError = w.lastErrorTime >= (now - 24L * 3600L * 1000L)

            when {
                // 1. 红色：今日/近期发生拼写错，或处于 Stage 0 未巩固状态，明日强制首轮闭环检验
                isRecentError && (wordErr > 0 || w.lastWrongSpelling.isNotBlank()) -> {
                    result.add(
                        TomorrowForecastItem(
                            wordItem = w,
                            reasonTag = "🔴 强制检验错词",
                            reasonDetail = "近期发生拼写错，明日强制检验",
                            category = "RED",
                            predictedRetention = retTomorrow
                        )
                    )
                }
                w.ebbinghausStage == 0 && w.lastStudiedTime > 0 -> {
                    result.add(
                        TomorrowForecastItem(
                            wordItem = w,
                            reasonTag = "🔴 首轮强化检验",
                            reasonDetail = "当前处于 Stage 0 未巩固状态，明日强制复检",
                            category = "RED",
                            predictedRetention = retTomorrow
                        )
                    )
                }
                // 2. 黄色：今日首次全对满 1 天，或明日预测留存率跌破 65% 临界点
                w.ebbinghausStage == 1 || (w.consecutiveCorrectCount == 1 && w.lastStudiedTime >= (now - 24L * 3600L * 1000L)) -> {
                    result.add(
                        TomorrowForecastItem(
                            wordItem = w,
                            reasonTag = "🟡 临界点检验",
                            reasonDetail = "今日首次全对，明日满 1 天遗忘临界点检验",
                            category = "YELLOW",
                            predictedRetention = retTomorrow
                        )
                    )
                }
                retTomorrow <= 65 -> {
                    result.add(
                        TomorrowForecastItem(
                            wordItem = w,
                            reasonTag = "🟡 遗忘临界召回",
                            reasonDetail = "明日留存率将降至 ${retTomorrow}%，触发临界召回",
                            category = "YELLOW",
                            predictedRetention = retTomorrow
                        )
                    )
                }
                // 3. 绿色：处于稳态 Stage 2+，明日刚好达到艾宾浩斯周期间隔天数
                w.ebbinghausStage >= 2 && w.lastStudiedTime > 0 -> {
                    val interval = WeightedEbbinghausCalculator.BASE_INTERVAL_DAYS.getOrElse(w.ebbinghausStage) { 2.0 }
                    val elapsedDays = (tomorrowMs - w.lastStudiedTime).toDouble() / (1000.0 * 3600.0 * 24.0)
                    if (elapsedDays >= interval * 0.8) {
                        result.add(
                            TomorrowForecastItem(
                                wordItem = w,
                                reasonTag = "🟢 周期性巩固",
                                reasonDetail = "处于 Stage ${w.ebbinghausStage} 周期，明日满 ${interval.toInt()} 天定期巩固",
                                category = "GREEN",
                                predictedRetention = retTomorrow
                            )
                        )
                    }
                }
            }
        }

        // 按 红色 -> 黄色 -> 绿色 优先级排序
        result.sortedWith(
            compareBy<TomorrowForecastItem> {
                when (it.category) {
                    "RED" -> 0
                    "YELLOW" -> 1
                    else -> 2
                }
            }.thenBy { it.predictedRetention }
        )
    }

    suspend fun generateTodayWordList(
        repository: WordbookRepository
    ): List<WordItem> = generateRecommendationPlan(repository).words

    suspend fun getTodayRecommendationSummary(
        repository: WordbookRepository
    ): RecommendationSummary = withContext(Dispatchers.IO) {
        val plan = generateRecommendationPlan(repository)
        RecommendationSummary(
            totalWords = plan.totalCount,
            reviewRecallCount = plan.disasterErrorCount + plan.retentionRecallCount,
            newWordsCount = plan.newWordsCount,
            disasterErrorCount = plan.disasterErrorCount,
            retentionRecallCount = plan.retentionRecallCount,
            summaryText = plan.summaryText
        )
    }
}

