package com.k2fsa.sherpa.onnx.dictation.engine

import com.k2fsa.sherpa.onnx.dictation.model.WordItem

/**
 * 批改上传通道隔离枚举
 * - NORMAL: 通道一【普通听写批改上传】（日常章节、今日完成、错题复习）
 * - FINAL_VERIFICATION: 通道二【熟词终检专属批改上传】（满3次连对候选熟词验收）
 */
enum class ChannelMode {
    NORMAL,
    FINAL_VERIFICATION
}

data class FinalVerificationGateResult(
    val isEligible: Boolean,
    val currentStreak: Int,
    val targetStreak: Int,
    val reason: String
)

data class FinalVerificationOutcome(
    val isEligible: Boolean,
    val isPassed: Boolean,
    val isDemoted: Boolean,
    val isIntercepted: Boolean,
    val newStudyStatus: Int,
    val newConsecutiveStreak: Int,
    val message: String
)

/**
 * 熟词终检双重防误杀安全锁处理器 (FinalVerificationProcessor)
 * 彻底杜绝普通单元听写误标熟，确保只有满 3 次连对的候选词才能进入终检验收！
 */
object FinalVerificationProcessor {

    /**
     * 第一道安全锁 —— 资格白名单校验 (Eligibility Gate)
     * 判定单词是否有资格接受【熟词终检】：
     * 必须满足：
     * 1. 尚未标熟 (studyStatus != 3)
     * 2. 连续全对次数 >= targetStreak (默认 3 次) 或已处于熟词终检池 (studyStatus == 2 || isInFinalCheck)
     */
    fun checkEligibility(wordItem: WordItem, targetStreak: Int = 3): FinalVerificationGateResult {
        val currentStreak = wordItem.consecutiveCorrectCount
        val seqStreak = wordItem.seqCorrectStreak
        val inFinalPool = (wordItem.studyStatus == AutoFamiliarPromotionEngine.STATUS_FINAL_CHECK || wordItem.isInFinalCheck)
        val hasStreak = currentStreak >= targetStreak || seqStreak >= targetStreak
        val inheritedMastery = wordItem.isInheritedMasteryCheck && inFinalPool

        return if (inheritedMastery || inFinalPool || hasStreak) {
            FinalVerificationGateResult(
                isEligible = true,
                currentStreak = maxOf(currentStreak, seqStreak),
                targetStreak = targetStreak,
                reason = if (inheritedMastery) "曾已标熟直入终检池，待 1 遍乱序验收" else "具备终检验收资格 (连对已满 $targetStreak 次或处于待终检池)"
            )
        } else {
            FinalVerificationGateResult(
                isEligible = false,
                currentStreak = maxOf(currentStreak, seqStreak),
                targetStreak = targetStreak,
                reason = "尚未满 $targetStreak 次连对 (当前仅 ${maxOf(currentStreak, seqStreak)}/$targetStreak 次)"
            )
        }
    }

    /**
     * 第二道安全锁 —— 终检通关与淘汰判定
     */
    fun processVerification(
        wordItem: WordItem,
        isFullyCorrect: Boolean,
        targetStreak: Int = 3
    ): FinalVerificationOutcome {
        val gate = checkEligibility(wordItem, targetStreak)
        if (!gate.isEligible) {
            // 资格未满拦截保护！严禁标熟！
            val newStreak = if (isFullyCorrect) wordItem.consecutiveCorrectCount + 1 else 0
            val newStatus = if (newStreak >= targetStreak) {
                AutoFamiliarPromotionEngine.STATUS_FINAL_CHECK
            } else if (isFullyCorrect) {
                maxOf(wordItem.studyStatus, AutoFamiliarPromotionEngine.STATUS_REVIEWING)
            } else {
                AutoFamiliarPromotionEngine.STATUS_REVIEWING
            }

            return FinalVerificationOutcome(
                isEligible = false,
                isPassed = false,
                isDemoted = false,
                isIntercepted = true,
                newStudyStatus = newStatus,
                newConsecutiveStreak = newStreak,
                message = "⚠️ [${wordItem.word}] 尚未满 $targetStreak 次连对 (当前仅 ${gate.currentStreak}/$targetStreak 次)，已自动拦截保护，未标熟！"
            )
        }

        // 具备终检资格
        return if (isFullyCorrect) {
            // 全对通关：正式晋升已标熟 (3)
            FinalVerificationOutcome(
                isEligible = true,
                isPassed = true,
                isDemoted = false,
                isIntercepted = false,
                newStudyStatus = AutoFamiliarPromotionEngine.STATUS_FAMILIAR,
                newConsecutiveStreak = wordItem.consecutiveCorrectCount + 1,
                message = "🏆 熟词终检验收全对！已正式通关毕业晋升【已标熟】！"
            )
        } else {
            // 一票否决：连续全对清零，踢出终检池，打回复习中 (1)
            FinalVerificationOutcome(
                isEligible = true,
                isPassed = false,
                isDemoted = true,
                isIntercepted = false,
                newStudyStatus = AutoFamiliarPromotionEngine.STATUS_REVIEWING,
                newConsecutiveStreak = 0,
                message = "💥 熟词终检未通过，已清零连对并打回【复习中】重练！"
            )
        }
    }
}
