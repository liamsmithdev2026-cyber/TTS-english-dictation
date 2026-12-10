package com.k2fsa.sherpa.onnx.dictation.engine

import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class PromotionOutcome(
    val newStudyStatus: Int,            // 0: 未学习, 1: 复习中, 2: 熟词终检待测态, 3: 已标熟 (STATUS_FAMILIAR)
    val newSeqStreak: Int,
    val newDailyStreak: Int,
    val newLastDailyDate: String,
    val isNewlyPromotedToFamiliar: Boolean,
    val promotionReason: String,
    val isNewlyEnteredFinalCheck: Boolean = false,
    val isInFinalCheck: Boolean = false,
    val isDemotedFromFinalCheck: Boolean = false,
    val isInterceptedFromFinalCheck: Boolean = false
)

/**
 * 双轨自动标熟晋升引擎 (Auto-Familiar Promotion Engine)
 * - 通道一（普通听写批改）：【3次顺序全对 -> 进入熟词终检池】（严格止步于待终检池，禁止直接标熟！）
 * - 通道二（熟词终检专属）：【双重防误杀安全锁 -> 乱序终检全对 -> 晋升已标熟；写错清零打回】
 * - 今日完成独立跨天打卡：连续 3 个不同自然日全对可晋升已标熟
 */
object AutoFamiliarPromotionEngine {

    const val MODE_SEQUENTIAL = "SEQUENTIAL"
    const val MODE_RANDOM = "RANDOM"
    const val MODE_DAILY_TASK = "DAILY_TASK"
    const val MODE_FINAL_MASTERY_CHECK = "FINAL_MASTERY_CHECK"

    const val STATUS_UNLEARNED = 0
    const val STATUS_REVIEWING = 1
    const val STATUS_FINAL_CHECK = 2  // 🎯 熟词终检待测态（已满 3 次顺序连对，等待终检验收）
    const val STATUS_FAMILIAR = 3     // ✅ 已标熟（终极通关完成）

    /**
     * 判定前提：什么是“本次全对 (isFullyCorrect)”？
     * - 如果是单个单词（不含空格）：必须满足 单词拼写对 && 词性对 && 中文意思对 三项全部为真！
     * - 如果是英文短语（包含空格）：必须满足 中文意思对 为真！
     */
    fun isFullyCorrect(
        wordText: String,
        isWordCorrect: Boolean,
        isPosCorrect: Boolean,
        isMeaningCorrect: Boolean
    ): Boolean {
        val isPhrase = wordText.trim().contains(" ")
        return if (isPhrase) {
            isMeaningCorrect
        } else {
            isWordCorrect && isPosCorrect && isMeaningCorrect
        }
    }

    /**
     * 核心晋升状态机评估函数 (双通道完全隔离契约)
     *
     * @param wordItem 待评估词条
     * @param isFullyCorrect 本次听写批改是否 100% 全对
     * @param sessionMode 听写上下文模式
     * @param todayDateStr 本地日期格式 "yyyy-MM-dd"
     * @param targetConsecutiveCorrect 目标顺序连对门槛（默认 3 次）
     * @param currentConsecutiveCorrect 本轮批改累加后的最新连续全对次数
     * @param channelMode 上传通道模式: NORMAL (普通批改) 或 FINAL_VERIFICATION (熟词终检专属)
     */
    fun evaluateFamiliarPromotion(
        wordItem: WordItem,
        isFullyCorrect: Boolean,
        sessionMode: String,
        todayDateStr: String = getTodayDateString(),
        targetConsecutiveCorrect: Int = 3,
        currentConsecutiveCorrect: Int = wordItem.consecutiveCorrectCount,
        channelMode: ChannelMode = ChannelMode.NORMAL
    ): PromotionOutcome {
        // 1. 如果本身已经是已标熟(3)，保持已标熟状态
        if (wordItem.studyStatus == STATUS_FAMILIAR) {
            return PromotionOutcome(
                newStudyStatus = STATUS_FAMILIAR,
                newSeqStreak = wordItem.seqCorrectStreak,
                newDailyStreak = wordItem.dailyCorrectDayStreak,
                newLastDailyDate = wordItem.lastDailyCorrectDate,
                isNewlyPromotedToFamiliar = false,
                promotionReason = "已标熟",
                isInFinalCheck = false
            )
        }

        // ==================== 通道二：熟词终检专属处理 (启用双重安全锁) ====================
        if (channelMode == ChannelMode.FINAL_VERIFICATION) {
            val verification = FinalVerificationProcessor.processVerification(
                wordItem = wordItem,
                isFullyCorrect = isFullyCorrect,
                targetStreak = targetConsecutiveCorrect
            )

            return if (verification.isIntercepted) {
                // ⚠️ 第一道锁：资格未满拦截保护！绝不越权标熟！
                PromotionOutcome(
                    newStudyStatus = verification.newStudyStatus,
                    newSeqStreak = if (isFullyCorrect) wordItem.seqCorrectStreak + 1 else 0,
                    newDailyStreak = wordItem.dailyCorrectDayStreak,
                    newLastDailyDate = wordItem.lastDailyCorrectDate,
                    isNewlyPromotedToFamiliar = false,
                    isInterceptedFromFinalCheck = true,
                    promotionReason = verification.message,
                    isInFinalCheck = (verification.newStudyStatus == STATUS_FINAL_CHECK)
                )
            } else if (verification.isPassed) {
                // 🎉 第二道锁全对：正式通关毕业！晋升为 3 (已标熟)
                PromotionOutcome(
                    newStudyStatus = STATUS_FAMILIAR,
                    newSeqStreak = wordItem.seqCorrectStreak + 1,
                    newDailyStreak = wordItem.dailyCorrectDayStreak,
                    newLastDailyDate = wordItem.lastDailyCorrectDate,
                    isNewlyPromotedToFamiliar = true,
                    promotionReason = verification.message,
                    isInFinalCheck = false
                )
            } else {
                // 💥 第二道锁写错：一票否决淘汰，清零连对并打回复习中 (1)
                PromotionOutcome(
                    newStudyStatus = STATUS_REVIEWING,
                    newSeqStreak = 0,
                    newDailyStreak = 0,
                    newLastDailyDate = wordItem.lastDailyCorrectDate,
                    isNewlyPromotedToFamiliar = false,
                    isDemotedFromFinalCheck = true,
                    promotionReason = verification.message,
                    isInFinalCheck = false
                )
            }
        }

        // ==================== 通道一：普通听写批改处理 (底层隔离铁律：严禁直接标熟) ====================
        if (!isFullyCorrect) {
            // 一错清零铁律：只要写错，连对清零，保留或打回复习中(1)
            val wasInFinal = (wordItem.studyStatus == STATUS_FINAL_CHECK || wordItem.isInFinalCheck)
            return PromotionOutcome(
                newStudyStatus = STATUS_REVIEWING,
                newSeqStreak = 0,
                newDailyStreak = 0,
                newLastDailyDate = wordItem.lastDailyCorrectDate,
                isNewlyPromotedToFamiliar = false,
                isDemotedFromFinalCheck = wasInFinal,
                promotionReason = "❌ 本次存在错误，连续标熟进度已重置",
                isInFinalCheck = false
            )
        }

        // 常规听写 100% 全对
        var seqStreak = wordItem.seqCorrectStreak + 1
        var dailyStreak = wordItem.dailyCorrectDayStreak
        var lastDate = wordItem.lastDailyCorrectDate

        // 【今日完成】跨天连续 3 天全对独立规则（必须严格校验跨 3 个不同自然日）
        if (sessionMode == MODE_DAILY_TASK) {
            val yesterdayStr = getYesterdayDateString()
            when (lastDate) {
                todayDateStr -> {
                    // 同一天内重复听写不重复加天数
                }
                yesterdayStr -> {
                    dailyStreak += 1
                    lastDate = todayDateStr
                }
                else -> {
                    dailyStreak = 1
                    lastDate = todayDateStr
                }
            }

            if (dailyStreak >= 3) {
                return PromotionOutcome(
                    newStudyStatus = STATUS_FAMILIAR,
                    newSeqStreak = seqStreak,
                    newDailyStreak = dailyStreak,
                    newLastDailyDate = lastDate,
                    isNewlyPromotedToFamiliar = true,
                    promotionReason = "🏆 达成【今日完成连续 3 天全对】，已自动移入已标熟！",
                    isInFinalCheck = false
                )
            }
        }

        // 通道一铁律：当连对次数达到 >= targetConsecutiveCorrect 时，状态止步于【待熟词终检】(2)，绝不允许在通道一中直接标熟！
        val effectiveStreak = maxOf(seqStreak, currentConsecutiveCorrect)
        if (effectiveStreak >= targetConsecutiveCorrect) {
            val alreadyInFinal = (wordItem.studyStatus == STATUS_FINAL_CHECK || wordItem.isInFinalCheck)
            return PromotionOutcome(
                newStudyStatus = STATUS_FINAL_CHECK, // 2: 熟词终检待测态！
                newSeqStreak = seqStreak,
                newDailyStreak = dailyStreak,
                newLastDailyDate = lastDate,
                isNewlyPromotedToFamiliar = false, // 通道一绝不标熟！
                isNewlyEnteredFinalCheck = !alreadyInFinal,
                isInFinalCheck = true,
                promotionReason = "🎯 连对满 ${targetConsecutiveCorrect} 次！已进入【熟词终检】池等待终检验收！"
            )
        }

        // 连对尚未达到 3 次，保留在复习中(1)
        return PromotionOutcome(
            newStudyStatus = STATUS_REVIEWING,
            newSeqStreak = seqStreak,
            newDailyStreak = dailyStreak,
            newLastDailyDate = lastDate,
            isNewlyPromotedToFamiliar = false,
            isInFinalCheck = false,
            promotionReason = "连对进度: $effectiveStreak/$targetConsecutiveCorrect (满${targetConsecutiveCorrect}次进入终检池)"
        )
    }

    fun getTodayDateString(): String {
        return try {
            LocalDate.now().toString()
        } catch (_: Throwable) {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            sdf.format(Date())
        }
    }

    fun getYesterdayDateString(): String {
        return try {
            LocalDate.now().minusDays(1).toString()
        } catch (_: Throwable) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -1)
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            sdf.format(cal.time)
        }
    }
}
