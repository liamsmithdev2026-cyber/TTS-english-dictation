package com.k2fsa.sherpa.onnx.dictation.engine

import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DualTrackStage2HandoffTest {

    private fun word(index: Int, track: String = DualTrackQuizEngine.TRACK_WRITE, wProxyDone: Boolean = false): WordItem {
        return WordItem(
            id = "id_$index",
            word = "word_$index",
            meaning = "释义$index",
            trackType = track,
            wProxyStage1Done = wProxyDone
        )
    }

    @Test
    fun resumedBatch30_after22PassedBeforeExitAnd8PassedAfterResume_handoffsAll30Words() {
        val fullBatch = (1..30).map { word(it) }
        val preExitPassed = fullBatch.take(22)
        val resumedQueue = fullBatch.drop(22) // 仅剩 8 个词
        val latestSnapshot = fullBatch.map { it.copy(wProxyStage1Done = true) }

        val passedBatchIds = (preExitPassed + resumedQueue).map { it.id }.toSet()
        val handoff = DualTrackQuizEngine.resolveStage2HandoffWords(
            passedBatchIds = passedBatchIds,
            failedBatchIds = emptySet(),
            initialPassedWords = preExitPassed,
            sessionQueue = resumedQueue,
            latestSnapshot = latestSnapshot,
            fallbackPool = fullBatch
        )

        assertEquals(30, handoff.size)
        assertEquals((1..30).map { "id_$it" }.toSet(), handoff.map { it.id }.toSet())
        assertTrue(handoff.all { it.wProxyStage1Done })
    }

    @Test
    fun resumedBatch30_all8ResumedFail_stillHandoffs22PreExitPassedWords() {
        val fullBatch = (1..30).map { word(it) }
        val preExitPassed = fullBatch.take(22)
        val resumedQueue = fullBatch.drop(22)
        val failedIds = resumedQueue.map { it.id }.toSet()

        val handoff = DualTrackQuizEngine.resolveStage2HandoffWords(
            passedBatchIds = preExitPassed.map { it.id }.toSet(),
            failedBatchIds = failedIds,
            initialPassedWords = preExitPassed,
            sessionQueue = resumedQueue + resumedQueue, // 错词队尾巩固后
            latestSnapshot = fullBatch,
            fallbackPool = fullBatch
        )

        assertEquals(22, handoff.size)
        assertEquals((1..22).map { "id_$it" }.toSet(), handoff.map { it.id }.toSet())
    }

    @Test
    fun resumedBatch30_withMixedFailuresBeforeAndAfterExit_excludesAllFailedAndIncludesAllCleanPassed() {
        val fullBatch = (1..30).map { word(it, track = if (it % 2 == 0) DualTrackQuizEngine.TRACK_READ else DualTrackQuizEngine.TRACK_WRITE) }
        // 退出前：1..20 通过，21..22 失败入队尾
        val preExitPassed = fullBatch.subList(0, 20)
        val preExitFailed = setOf("id_21", "id_22")
        // 续刷队列：[23..30, 21, 22]，其中 25 失败，其余 7 个新词通过
        val resumedQueue = fullBatch.subList(22, 30) + fullBatch.subList(20, 22) + listOf(fullBatch[24])
        val allFailed = preExitFailed + "id_25"
        val allPassed = preExitPassed.map { it.id }.toSet() +
            fullBatch.subList(22, 30).map { it.id }.filter { it != "id_25" }

        val handoff = DualTrackQuizEngine.resolveStage2HandoffWords(
            passedBatchIds = allPassed,
            failedBatchIds = allFailed,
            initialPassedWords = preExitPassed,
            sessionQueue = resumedQueue,
            latestSnapshot = fullBatch,
            fallbackPool = fullBatch
        )

        assertEquals(27, handoff.size)
        assertTrue(handoff.none { it.id in allFailed })
        assertEquals(allPassed, handoff.map { it.id }.toSet())
    }

    @Test
    fun fallbackToSnapshotAndPool_whenInitialPassedWordsNotProvided() {
        val fullBatch = (1..30).map { word(it) }
        val resumedQueue = fullBatch.drop(22)

        val handoff = DualTrackQuizEngine.resolveStage2HandoffWords(
            passedBatchIds = fullBatch.map { it.id }.toSet(),
            failedBatchIds = emptySet(),
            initialPassedWords = emptyList(),
            sessionQueue = resumedQueue,
            latestSnapshot = fullBatch,
            fallbackPool = fullBatch
        )

        assertEquals(30, handoff.size)
        assertEquals((1..30).map { "id_$it" }.toSet(), handoff.map { it.id }.toSet())
    }

    @Test
    fun inheritedMasteryRouting_rMasteredToWriteWord_routesToWriteFinalCheckOnly() {
        val freshWriteWord = word(1, track = DualTrackQuizEngine.TRACK_WRITE)
        val routed = DualTrackQuizEngine.applyInheritedMasteryForTrack(
            item = freshWriteWord,
            targetStreak = 3,
            inheritedLastStudiedTime = 123456L
        )

        assertEquals(2, routed.studyStatus)
        assertTrue(routed.isInFinalCheck)
        assertTrue(routed.isInheritedMasteryCheck)
        assertEquals(3, routed.seqCorrectStreak)
        assertEquals(0, routed.consecutiveCorrectCount)
        assertEquals(false, routed.stage1Done)
        assertEquals(false, routed.stage2Done)
        assertEquals(0, routed.finalStreak)
        assertEquals(false, DualTrackQuizEngine.isInReadingDay2OrDay3(routed))
        assertTrue(DualTrackQuizEngine.isWriteReadyForFinalCheck(routed, 3))
    }

    @Test
    fun inheritedMasteryRouting_masteredToReadWord_routesToReadingDay3WithoutWriteFlags() {
        val freshReadWord = word(2, track = DualTrackQuizEngine.TRACK_READ)
        val routed = DualTrackQuizEngine.applyInheritedMasteryForTrack(
            item = freshReadWord,
            targetStreak = 3,
            inheritedLastStudiedTime = 654321L
        )

        assertEquals(1, routed.studyStatus)
        assertEquals(false, routed.isInFinalCheck)
        assertEquals(false, routed.isInheritedMasteryCheck)
        assertTrue(routed.stage1Done)
        assertTrue(routed.stage2Done)
        assertEquals(1, routed.finalStreak)
        assertEquals(0L, routed.unlockAt)
        assertTrue(DualTrackQuizEngine.isInReadingDay2OrDay3(routed))
        assertEquals(1, DualTrackQuizEngine.getDueDay3ReadingWords(listOf(routed), nowMs = 999999L).size)
        assertEquals(false, DualTrackQuizEngine.isWriteReadyForFinalCheck(routed, 3))
    }

    @Test
    fun universalFinalCheckTargets_inBook531_matchesEligibleWordFromBook521WithoutIntercept() {
        val book531 = listOf(
            WordItem(id = "b531_1", word = "other", studyStatus = 0, trackType = "WRITE"),
            WordItem(id = "b531_2", word = "allocate", studyStatus = 0, seqCorrectStreak = 0, trackType = "WRITE")
        )
        val book521 = listOf(
            WordItem(id = "b521_1", word = "allocate", studyStatus = 2, isInFinalCheck = true, seqCorrectStreak = 2, trackType = "WRITE"),
            WordItem(id = "b521_2", word = "compile", studyStatus = 2, isInFinalCheck = true, seqCorrectStreak = 2, trackType = "WRITE")
        )
        val map = linkedMapOf("5-3-1" to book531, "5-2-1" to book521)

        // compile 只在 5-2-1 中具备终检资格 -> 即使当前停在 5-3-1，也精准命中 5-2-1
        val compileTargets = com.k2fsa.sherpa.onnx.dictation.parser.GradingTxtParser.resolveUniversalFinalCheckTargets(
            wordKeyLower = "compile",
            currentWordbookId = "5-3-1",
            bookWordsMap = map,
            targetStreak = 2
        )
        assertEquals(1, compileTargets.size)
        assertEquals("5-2-1", compileTargets.first().wordbookId)
        assertTrue(compileTargets.first().isEligible)

        // allocate 在 5-3-1 未学(无资格)，在 5-2-1 处于终检池(有资格) -> 优先精准命中 5-2-1，绝不误拦截！
        val allocateTargets = com.k2fsa.sherpa.onnx.dictation.parser.GradingTxtParser.resolveUniversalFinalCheckTargets(
            wordKeyLower = "allocate",
            currentWordbookId = "5-3-1",
            bookWordsMap = map,
            targetStreak = 2
        )
        assertEquals(1, allocateTargets.size)
        assertEquals("5-2-1", allocateTargets.first().wordbookId)
        assertTrue(allocateTargets.first().isEligible)
    }

    @Test
    fun shouldCommitFinalCheckBatch_protectsExistingBatchUntilLastWord() {
        val repo = com.k2fsa.sherpa.onnx.dictation.repository.DictationHistoryRepository

        // 已有上一轮未批改批次：误点重新听写停在第 1 词或中途（未到最后一词），严禁覆盖原批次
        assertEquals(
            false,
            repo.shouldCommitFinalCheckBatch(
                hasExistingBatchBeforeSession = true,
                hasCommittedThisSession = false,
                queueSize = 43,
                reachedCount = 1,
                isAllFinished = false,
                hasCompletedAnyWord = false
            )
        )
        assertEquals(
            false,
            repo.shouldCommitFinalCheckBatch(
                hasExistingBatchBeforeSession = true,
                hasCommittedThisSession = false,
                queueSize = 43,
                reachedCount = 42,
                isAllFinished = false,
                hasCompletedAnyWord = true
            )
        )
        // 真正放到最后一个词（第 43 词）或全部播完 -> 才允许覆盖旧批次
        assertEquals(
            true,
            repo.shouldCommitFinalCheckBatch(
                hasExistingBatchBeforeSession = true,
                hasCommittedThisSession = false,
                queueSize = 43,
                reachedCount = 43,
                isAllFinished = false,
                hasCompletedAnyWord = true
            )
        )
        // 已有旧批次，误点了仅 1 词队列且未播完秒退 -> 不覆盖；真正播完该词 -> 覆盖
        assertEquals(
            false,
            repo.shouldCommitFinalCheckBatch(
                hasExistingBatchBeforeSession = true,
                hasCommittedThisSession = false,
                queueSize = 1,
                reachedCount = 1,
                isAllFinished = false,
                hasCompletedAnyWord = false
            )
        )
        assertEquals(
            true,
            repo.shouldCommitFinalCheckBatch(
                hasExistingBatchBeforeSession = true,
                hasCommittedThisSession = false,
                queueSize = 1,
                reachedCount = 1,
                isAllFinished = true,
                hasCompletedAnyWord = true
            )
        )
        // 尚无旧批次时：第 1 词误点秒退不落盘成 1 词，推进到第 2 词才开始记录
        assertEquals(
            false,
            repo.shouldCommitFinalCheckBatch(
                hasExistingBatchBeforeSession = false,
                hasCommittedThisSession = false,
                queueSize = 43,
                reachedCount = 1,
                isAllFinished = false,
                hasCompletedAnyWord = false
            )
        )
        assertEquals(
            true,
            repo.shouldCommitFinalCheckBatch(
                hasExistingBatchBeforeSession = false,
                hasCommittedThisSession = false,
                queueSize = 43,
                reachedCount = 2,
                isAllFinished = false,
                hasCompletedAnyWord = true
            )
        )
    }

    @Test
    fun demotedReadWords_whenActiveBookHasSameWordInWriteTrack_preservesReadTrackAndDemotedId() {
        val demotedReadWords = listOf(
            WordItem(
                id = "demoted_ecology",
                word = "ecology",
                meaning = "生态，生态学",
                chapterId = "ch_unit_0_demoted",
                studyStatus = 1,
                trackType = DualTrackQuizEngine.TRACK_READ
            ),
            WordItem(
                id = "demoted_evaluate",
                word = "evaluate",
                meaning = "评估，评价",
                chapterId = "ch_unit_0_demoted",
                studyStatus = 1,
                trackType = DualTrackQuizEngine.TRACK_READ
            ),
            WordItem(
                id = "demoted_enormous",
                word = "enormous",
                meaning = "巨大的；庞大的",
                chapterId = "ch_unit_0_demoted",
                studyStatus = 1,
                trackType = DualTrackQuizEngine.TRACK_READ
            ),
            WordItem(
                id = "demoted_govern",
                word = "govern",
                meaning = "支配，决定；统治，管理",
                chapterId = "ch_unit_0_demoted",
                studyStatus = 1,
                trackType = DualTrackQuizEngine.TRACK_READ
            )
        )
        // 当前词书 D~G 存在同名 W 轨词（不同 id、trackType = WRITE）
        val activeBookWriteWords = listOf(
            WordItem(id = "dg_ecology", word = "ecology", meaning = "生态", studyStatus = 2, seqCorrectStreak = 2, trackType = DualTrackQuizEngine.TRACK_WRITE),
            WordItem(id = "dg_evaluate", word = "evaluate", meaning = "评估", studyStatus = 2, seqCorrectStreak = 2, trackType = DualTrackQuizEngine.TRACK_WRITE),
            WordItem(id = "dg_enormous", word = "enormous", meaning = "巨大的", studyStatus = 3, seqCorrectStreak = 2, trackType = DualTrackQuizEngine.TRACK_WRITE),
            WordItem(id = "dg_govern", word = "govern", meaning = "统治", studyStatus = 1, seqCorrectStreak = 1, trackType = DualTrackQuizEngine.TRACK_WRITE)
        )

        val handoff = DualTrackQuizEngine.resolveStage2HandoffWords(
            passedBatchIds = demotedReadWords.map { it.id },
            failedBatchIds = emptySet(),
            initialPassedWords = emptyList(),
            sessionQueue = demotedReadWords,
            latestSnapshot = activeBookWriteWords,
            fallbackPool = activeBookWriteWords
        )

        assertEquals(4, handoff.size)
        assertTrue(handoff.all { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ })
        assertEquals(demotedReadWords.map { it.id }.toSet(), handoff.map { it.id }.toSet())
    }

    @Test
    fun demotedReadWord_whenSnapshotHasMasteredSameTrackCopy_doesNotOverwriteUnmasteredWord() {
        val demotedReadWord = WordItem(
            id = "demoted_govern",
            word = "govern",
            meaning = "统治，管理",
            chapterId = "ch_unit_0_demoted",
            studyStatus = 1,
            trackType = DualTrackQuizEngine.TRACK_READ
        )
        val masteredCopy = WordItem(
            id = "book_govern_r",
            word = "govern",
            meaning = "统治，管理",
            studyStatus = 3,
            stage1Done = true,
            stage2Done = true,
            finalStreak = 2,
            trackType = DualTrackQuizEngine.TRACK_READ
        )

        val handoff = DualTrackQuizEngine.resolveStage2HandoffWords(
            passedBatchIds = listOf(demotedReadWord.id),
            failedBatchIds = emptySet(),
            initialPassedWords = emptyList(),
            sessionQueue = listOf(demotedReadWord),
            latestSnapshot = listOf(masteredCopy),
            fallbackPool = listOf(masteredCopy)
        )

        assertEquals(1, handoff.size)
        assertEquals("demoted_govern", handoff.first().id)
        assertEquals(1, handoff.first().studyStatus)
        assertEquals(DualTrackQuizEngine.TRACK_READ, DualTrackQuizEngine.effectiveTrack(handoff.first()))
    }
}
