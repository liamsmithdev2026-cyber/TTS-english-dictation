package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.engine.AutoFamiliarPromotionEngine
import com.k2fsa.sherpa.onnx.dictation.engine.DictationQueueRunner
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine
import com.k2fsa.sherpa.onnx.dictation.engine.FocusLockManager
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.StudyTimeTracker
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.TtsSettingsRepository
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.WordListFilterStateStore
import com.k2fsa.sherpa.onnx.dictation.parser.PosAndMeaningFormatter
import com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLogRepository
import com.k2fsa.sherpa.onnx.dictation.repository.DictationHistoryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.FinalCheckActiveBatch
import com.k2fsa.sherpa.onnx.dictation.repository.StudyTelemetryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.DictationConfigBottomSheet
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

private data class VelvetPalette(
    val canvas: Color,
    val surface: Color,
    val surfaceBorder: Color,
    val oat: Color,
    val cardFrontBg: Color,
    val cardFrontBorder: Color,
    val cardBackBg: Color,
    val cardBackBorder: Color,
    val gold: Color,
    val terracotta: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val btnIcon: Color,
    val playBg: Color,
    val playIcon: Color,
    val eyeActiveBg: Color,
    val eyeActiveIcon: Color,
    val autoText: Color,
    val dotInactive: Color,
    val waveMain: Color,
    val waveSecondary: Color,
    val waveTertiary: Color
)

@Composable
private fun rememberVelvetPalette(): VelvetPalette {
    val isDark = LocalAppColors.current.isDark
    return remember(isDark) {
        if (isDark) {
            VelvetPalette(
                canvas = Color(0xFF0E0E0D),
                surface = Color(0xFF171614),
                surfaceBorder = Color(0xFF2A2824),
                oat = Color(0xFF1F1D1A),
                cardFrontBg = Color(0xFF171614),
                cardFrontBorder = Color(0xFF2A2824),
                cardBackBg = Color(0xFF1F1D1A),
                cardBackBorder = Color(0xFF33302A),
                gold = Color(0xFFD49B42),
                terracotta = Color(0xFFDF7463),
                inkPrimary = Color(0xFFF2EFE9),
                inkSecondary = Color(0xFFA6A095),
                inkMuted = Color(0xFF6E6961),
                btnIcon = Color(0xFFEAE6DF),
                playBg = Color(0xFFD49B42),
                playIcon = Color(0xFF141311),
                eyeActiveBg = Color(0xFFD49B42),
                eyeActiveIcon = Color(0xFF141311),
                autoText = Color(0xFFA6A095),
                dotInactive = Color(0xFF2E2B26),
                waveMain = Color(0xFFD49B42),
                waveSecondary = Color(0xFFF0EDE6).copy(alpha = 0.40f),
                waveTertiary = Color(0xFFD49B42).copy(alpha = 0.24f)
            )
        } else {
            VelvetPalette(
                canvas = Color(0xFFF7F4EE),
                surface = Color(0xFFFFFFFF),
                surfaceBorder = Color(0xFFE5DFD3),
                oat = Color(0xFFF2EDE4),
                cardFrontBg = Color(0xFFFFFFFF),
                cardFrontBorder = Color(0xFFE5DFD3),
                cardBackBg = Color(0xFFF2EDE4),
                cardBackBorder = Color(0xFFE0D8C9),
                gold = Color(0xFFC28B34),
                terracotta = Color(0xFFC25948),
                inkPrimary = Color(0xFF181715),
                inkSecondary = Color(0xFF6E685F),
                inkMuted = Color(0xFF9E978C),
                btnIcon = Color(0xFF1C1A17),
                playBg = Color(0xFF181715),
                playIcon = Color(0xFFFFFFFF),
                eyeActiveBg = Color(0xFFC28B34),
                eyeActiveIcon = Color(0xFFFFFFFF),
                autoText = Color(0xFF5C564E),
                dotInactive = Color(0xFFDCD5C7),
                waveMain = Color(0xFFC28B34),
                waveSecondary = Color(0xFF1C1A17).copy(alpha = 0.38f),
                waveTertiary = Color(0xFFC28B34).copy(alpha = 0.26f)
            )
        }
    }
}

/**
 * 沉浸式听写 — 丝绒地平线 (Velvet Horizon) 100% 纯扁平极简播放器
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictationPlayerScreen(
    wordbookId: String,
    words: List<WordItem>,
    allWords: List<WordItem> = words,
    initialConfig: DictationConfig,
    repository: WordbookRepository,
    sessionTitle: String = "听写",
    sessionMode: String = "SEQUENTIAL",
    startIndex: Int = 0,
    onExit: () -> Unit,
    onOpenAiGrading: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = rememberVelvetPalette()

    val fullWordsList = remember(allWords, words) {
        if (allWords.isNotEmpty()) allWords else words
    }
    var currentWordsList by remember(words) { mutableStateOf(words) }

    val queueRunner = remember { DictationQueueRunner(SherpaTtsEngineManager) }
    val currentIndex by queueRunner.currentIndex.collectAsState()
    val currentRepeat by queueRunner.currentRepeatPass.collectAsState()
    val isPlaying by queueRunner.isPlaying.collectAsState()
    val isSpeaking by queueRunner.isSpeaking.collectAsState()
    val isCompleted by queueRunner.isCompleted.collectAsState()

    var currentConfig by remember { mutableStateOf(initialConfig) }
    var isPeekAnswer by remember { mutableStateOf(false) }
    var showConfigSheet by remember { mutableStateOf(false) }
    var showWordListSheet by remember { mutableStateOf(false) }
    val isFocusLocking by FocusLockManager.isLockingFlow.collectAsState()
    var showFocusExitConfirm by remember { mutableStateOf(false) }
    var hasReachedLastWord by remember(words) {
        mutableStateOf(words.size <= 1 || startIndex >= words.lastIndex)
    }
    var telemetrySessionId by remember { mutableStateOf<String?>(null) }
    var replayClickCount by remember { mutableIntStateOf(0) }
    var pauseClickCount by remember { mutableIntStateOf(0) }
    var telemetryFinalized by remember { mutableStateOf(false) }

    val hadExistingFinalBatchOnLaunch = remember(wordbookId, words) {
        sessionMode == AutoFamiliarPromotionEngine.MODE_FINAL_MASTERY_CHECK &&
            wordbookId.isNotBlank() &&
            DictationHistoryRepository.getFinalCheckActiveBatch(context, wordbookId) != null
    }
    val sessionIsCustomGrouped = remember(wordbookId, words) {
        if (sessionMode == AutoFamiliarPromotionEngine.MODE_FINAL_MASTERY_CHECK && wordbookId.isNotBlank()) {
            DictationHistoryRepository.consumePendingFinalCheckCustomGrouped(wordbookId)
        } else {
            false
        }
    }
    var hasCommittedFinalBatchThisSession by remember(wordbookId, words) { mutableStateOf(false) }
    var maxReachedFinalCheckCount by remember(wordbookId, words) { mutableIntStateOf(1) }
    var hasCompletedAnyFinalWord by remember(wordbookId, words) { mutableStateOf(false) }

    fun maybeCommitFinalCheckBatch(
        wordsList: List<WordItem>,
        reachedCount: Int,
        isAllFinished: Boolean,
        completedAny: Boolean
    ) {
        if (sessionMode != AutoFamiliarPromotionEngine.MODE_FINAL_MASTERY_CHECK ||
            wordbookId.isBlank() ||
            wordsList.isEmpty()
        ) {
            return
        }
        val clampedReached = reachedCount.coerceIn(1, wordsList.size)
        if (clampedReached > maxReachedFinalCheckCount) {
            maxReachedFinalCheckCount = clampedReached
        }
        val effectiveReached = maxOf(clampedReached, maxReachedFinalCheckCount).coerceIn(1, wordsList.size)
        val canCommit = DictationHistoryRepository.shouldCommitFinalCheckBatch(
            hasExistingBatchBeforeSession = hadExistingFinalBatchOnLaunch,
            hasCommittedThisSession = hasCommittedFinalBatchThisSession,
            queueSize = wordsList.size,
            reachedCount = effectiveReached,
            isAllFinished = isAllFinished,
            hasCompletedAnyWord = completedAny || hasCompletedAnyFinalWord
        )
        if (!canCommit) return
        val targetHeard = if (isAllFinished) wordsList.size else effectiveReached
        if (!hasCommittedFinalBatchThisSession) {
            DictationHistoryRepository.saveFinalCheckActiveBatch(
                context = context,
                batch = FinalCheckActiveBatch(
                    wordbookId = wordbookId,
                    orderedWordIds = wordsList.map { it.id },
                    orderedWords = wordsList.map { it.word.trim() },
                    heardCount = targetHeard,
                    isCustomGrouped = sessionIsCustomGrouped
                )
            )
            hasCommittedFinalBatchThisSession = true
        } else {
            DictationHistoryRepository.updateFinalCheckHeardCount(
                context = context,
                wordbookId = wordbookId,
                reachedCount = targetHeard
            )
        }
    }

    val currentWord = currentWordsList.getOrNull(currentIndex)

    // 切换词条时强制翻回盲听正面，并按防误触守卫决定是否提交【熟词终检】批次
    LaunchedEffect(currentIndex, currentWordsList) {
        isPeekAnswer = false
        maybeCommitFinalCheckBatch(
            wordsList = currentWordsList,
            reachedCount = currentIndex + 1,
            isAllFinished = false,
            completedAny = hasCompletedAnyFinalWord
        )
    }

    val onWordCompletedHandler: (WordItem) -> Unit = { word ->
        hasCompletedAnyFinalWord = true
        maybeCommitFinalCheckBatch(
            wordsList = currentWordsList,
            reachedCount = currentIndex + 1,
            isAllFinished = false,
            completedAny = true
        )
        scope.launch {
            try {
                if (wordbookId.isNotBlank() && sessionTitle != "今日完成") {
                    repository.markWordLearned(wordbookId, word.id)
                }
                if (word.studyStatus == 0) {
                    DailyStudyLogRepository.recordLearned(context, 1)
                } else {
                    DailyStudyLogRepository.recordReviewed(context, 1)
                }
            } catch (e: Exception) {
                android.util.Log.w("DictationPlayer", "markWordLearned error: ${e.message}")
            }
        }
    }

    val onAllFinishedHandler: () -> Unit = {
        if (!telemetryFinalized && telemetrySessionId != null) {
            telemetryFinalized = true
            val sid = telemetrySessionId
            val rep = replayClickCount
            val pau = pauseClickCount
            StudyTelemetryRepository.launchFinishDictationSession(
                context = context,
                repository = repository,
                sessionId = sid,
                endTs = System.currentTimeMillis(),
                replayCnt = rep,
                pauseCnt = pau
            )
        }
        hasCompletedAnyFinalWord = true
        maybeCommitFinalCheckBatch(
            wordsList = currentWordsList,
            reachedCount = currentWordsList.size,
            isAllFinished = true,
            completedAny = true
        )
        if (sessionTitle == "今日完成") {
            scope.launch {
                DictationHistoryRepository.setTodayTaskDictatedPendingUpload(context)
            }
        } else if (sessionTitle.contains("复习")) {
            scope.launch {
                DictationHistoryRepository.setReviewTaskDictatedPendingUpload(context)
            }
        }
    }

    val performRealExit: () -> Unit = {
        FocusLockManager.stopLock()
        if (!telemetryFinalized && telemetrySessionId != null) {
            telemetryFinalized = true
            val sid = telemetrySessionId
            val rep = replayClickCount
            val pau = pauseClickCount
            StudyTelemetryRepository.launchFinishDictationSession(
                context = context,
                repository = repository,
                sessionId = sid,
                endTs = System.currentTimeMillis(),
                replayCnt = rep,
                pauseCnt = pau
            )
        }
        maybeCommitFinalCheckBatch(
            wordsList = currentWordsList,
            reachedCount = currentIndex + 1,
            isAllFinished = isCompleted,
            completedAny = hasCompletedAnyFinalWord
        )
        val currentWordId = currentWordsList.getOrNull(currentIndex)?.id
        if (wordbookId.isNotBlank() && currentWordId != null) {
            WordListFilterStateStore.saveLastSelectedWord(context, wordbookId, currentWordId)
            WordListFilterStateStore.saveLastSelectedWord(
                context,
                "${wordbookId}_${DualTrackQuizEngine.TRACK_WRITE}",
                currentWordId
            )
        }
        queueRunner.stopAndRelease()
        onExit()
    }

    val handleExit: () -> Unit = {
        if (isFocusLocking && !isCompleted) {
            showFocusExitConfirm = true
        } else {
            performRealExit()
        }
    }

    BackHandler {
        handleExit()
    }

    LaunchedEffect(isCompleted, currentIndex, currentWordsList.size) {
        val atLastWord = currentWordsList.isNotEmpty() && currentIndex >= currentWordsList.lastIndex
        if (isCompleted || atLastWord) {
            if (atLastWord) hasReachedLastWord = true
            FocusLockManager.stopLock()
        }
    }

    LaunchedEffect(Unit) {
        queueRunner.startOrResume(
            words = currentWordsList,
            startIndex = startIndex,
            configProvider = { currentConfig },
            onWordCompleted = onWordCompletedHandler,
            onAllFinished = onAllFinishedHandler
        )
        if (currentWordsList.isNotEmpty()) {
            DictationHistoryRepository.recordSession(
                context = context,
                title = sessionTitle,
                words = currentWordsList.map { it.word },
                sessionMode = sessionMode
            )
            if (wordbookId.isNotBlank()) {
                repository.updateWordsDictationContextMode(
                    wordbookId = wordbookId,
                    wordIds = currentWordsList.map { it.id },
                    mode = sessionMode
                )
            }
            val currentTtsSpeed = runCatching {
                TtsSettingsRepository.getSettings().advancedParams.speed
            }.getOrDefault(1.0f)
            telemetrySessionId = StudyTelemetryRepository.startDictationSession(
                context = context,
                repository = repository,
                wordbookId = wordbookId,
                words = currentWordsList,
                sessionMode = sessionMode,
                ttsSpeed = currentTtsSpeed
            )
        }
    }

    DisposableEffect(Unit) {
        StudyTimeTracker.startTracking(context)
        if (!isCompleted && currentWordsList.size > 1 && !hasReachedLastWord) {
            FocusLockManager.startLock(context, "听写 · $sessionTitle")
        }
        onDispose {
            FocusLockManager.stopLock()
            StudyTimeTracker.stopTracking(context)
            queueRunner.stopAndRelease()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. 顶部栏（严格无收藏星标按钮）
            VelvetTopBar(
                currentIndex = currentIndex,
                totalCount = currentWordsList.size,
                palette = palette,
                isFocusLocking = isFocusLocking,
                onFocusBadgeClick = { showFocusExitConfirm = true },
                onBack = handleExit,
                onOpenSettings = { showConfigSheet = true }
            )

            // 2. 中部核心：3D 折角纸面卡片 + 单一连播胶囊（无红色预警条）
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically)
            ) {
                VelvetHorizonFlipCard(
                    isSpeaking = isSpeaking,
                    isPeekAnswer = isPeekAnswer,
                    currentWord = currentWord,
                    palette = palette,
                    onReplayBack = {
                        replayClickCount += 1
                        queueRunner.replayCurrentWord(
                            words = currentWordsList,
                            configProvider = { currentConfig },
                            onWordCompleted = onWordCompletedHandler,
                            onAllFinished = onAllFinishedHandler
                        )
                    }
                )

                VelvetAdaptivePill(
                    adaptiveOn = currentConfig.autoPlayNext,
                    palette = palette,
                    onToggle = {
                        val nextOn = !currentConfig.autoPlayNext
                        currentConfig = currentConfig.copy(autoPlayNext = nextOn)
                        Toast.makeText(
                            context,
                            if (nextOn) "智能自适应连播已开启" else "智能自适应连播已关闭",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            }

            // 3. 底部 5 枚纯平圆形播控栏 + 播放次数圆点
            VelvetBottomControlDeck(
                isPlaying = isPlaying,
                isPeekAnswer = isPeekAnswer,
                currentRepeat = currentRepeat,
                totalRepeats = currentConfig.repeatCount.coerceAtLeast(1),
                palette = palette,
                onOpenQueue = { showWordListSheet = true },
                onPrevious = {
                    isPeekAnswer = false
                    queueRunner.skipToPrevious(
                        words = currentWordsList,
                        configProvider = { currentConfig },
                        onWordCompleted = onWordCompletedHandler,
                        onAllFinished = onAllFinishedHandler
                    )
                },
                onTogglePlayPause = {
                    if (isPlaying) pauseClickCount += 1
                    queueRunner.togglePlayPause(
                        words = currentWordsList,
                        configProvider = { currentConfig },
                        onWordCompleted = onWordCompletedHandler,
                        onAllFinished = onAllFinishedHandler
                    )
                },
                onNext = {
                    isPeekAnswer = false
                    queueRunner.skipToNext(
                        words = currentWordsList,
                        configProvider = { currentConfig },
                        onWordCompleted = onWordCompletedHandler,
                        onAllFinished = onAllFinishedHandler
                    )
                },
                onToggleEye = { isPeekAnswer = !isPeekAnswer }
            )
        }

        // 听写完成弹窗
        if (isCompleted) {
            AlertDialog(
                onDismissRequest = handleExit,
                title = {
                    Text(
                        text = "听写已完成",
                        color = palette.inkPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column {
                        Text(
                            text = "本次筛选的 ${currentWordsList.size} 个词条已全部听写完毕，学习统计与词书进度已同步。",
                            color = palette.inkSecondary,
                            fontSize = 14.sp,
                            lineHeight = 22.sp
                        )

                        if (onOpenAiGrading != null) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = {
                                    handleExit()
                                    onOpenAiGrading()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.gold)
                            ) {
                                Text(
                                    text = "去导入批改结果完成学习反馈",
                                    color = palette.playIcon,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = handleExit,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.oat)
                    ) {
                        Text("完成", color = palette.inkPrimary, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            isPeekAnswer = false
                            hasReachedLastWord = currentWordsList.size <= 1
                            if (currentWordsList.size > 1) {
                                FocusLockManager.startLock(context, "听写 · $sessionTitle")
                            }
                            queueRunner.jumpToIndex(
                                words = currentWordsList,
                                targetIndex = 0,
                                configProvider = { currentConfig },
                                onWordCompleted = onWordCompletedHandler,
                                onAllFinished = onAllFinishedHandler
                            )
                        }
                    ) {
                        Text("再听一遍", color = palette.inkSecondary)
                    }
                },
                containerColor = palette.surface,
                shape = RoundedCornerShape(20.dp)
            )
        }

        // 听写播控设置弹窗
        if (showConfigSheet) {
            DictationConfigBottomSheet(
                initialConfig = currentConfig,
                onDismiss = { showConfigSheet = false },
                onStartDictation = { newConfig ->
                    showConfigSheet = false
                    val oldFilter = currentConfig.contentFilter
                    val newFilter = newConfig.contentFilter
                    currentConfig = newConfig

                    if (oldFilter != newFilter) {
                        val newFiltered = when (newFilter) {
                            DictationConfig.FILTER_WORDS_ONLY -> fullWordsList.filter { !it.word.trim().contains(" ") }
                            DictationConfig.FILTER_PHRASES_ONLY -> fullWordsList.filter { it.word.trim().contains(" ") }
                            else -> fullWordsList
                        }
                        if (newFiltered.isNotEmpty()) {
                            val currentWordId = currentWordsList.getOrNull(currentIndex)?.id
                            val newStartIndex = DictationConfig.resolveSmartStartIndex(
                                fullOrderedList = fullWordsList,
                                filteredList = newFiltered,
                                anchorWordId = currentWordId
                            )
                            currentWordsList = newFiltered
                            isPeekAnswer = false
                            maxReachedFinalCheckCount = (newStartIndex + 1).coerceIn(1, newFiltered.size)
                            if (sessionMode == AutoFamiliarPromotionEngine.MODE_FINAL_MASTERY_CHECK &&
                                wordbookId.isNotBlank() &&
                                hasCommittedFinalBatchThisSession
                            ) {
                                DictationHistoryRepository.saveFinalCheckActiveBatch(
                                    context = context,
                                    batch = FinalCheckActiveBatch(
                                        wordbookId = wordbookId,
                                        orderedWordIds = newFiltered.map { it.id },
                                        orderedWords = newFiltered.map { it.word.trim() },
                                        heardCount = (newStartIndex + 1).coerceIn(1, newFiltered.size),
                                        isCustomGrouped = sessionIsCustomGrouped
                                    )
                                )
                            }
                            queueRunner.jumpToIndex(
                                words = newFiltered,
                                targetIndex = newStartIndex,
                                configProvider = { currentConfig },
                                onWordCompleted = onWordCompletedHandler,
                                onAllFinished = onAllFinishedHandler
                            )
                            if (wordbookId.isNotBlank()) {
                                val newAnchorId = newFiltered.getOrNull(newStartIndex)?.id
                                if (newAnchorId != null) {
                                    WordListFilterStateStore.saveLastSelectedWord(context, wordbookId, newAnchorId)
                                    WordListFilterStateStore.saveLastSelectedWord(
                                        context,
                                        "${wordbookId}_${DualTrackQuizEngine.TRACK_WRITE}",
                                        newAnchorId
                                    )
                                }
                            }
                            Toast.makeText(context, "已切换听写模式，智能顺延至就近词条", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "当前模式下没有符合条件的单词/短语", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(context, "听写参数已实时更新", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }

        // 盲听遮罩词单抽屉
        if (showWordListSheet) {
            WordListDrawerSheet(
                words = currentWordsList,
                currentIndex = currentIndex,
                isPeekAnswer = isPeekAnswer,
                palette = palette,
                onSelectWord = { index ->
                    isPeekAnswer = false
                    queueRunner.jumpToIndex(
                        words = currentWordsList,
                        targetIndex = index,
                        configProvider = { currentConfig },
                        onWordCompleted = onWordCompletedHandler,
                        onAllFinished = onAllFinishedHandler
                    )
                    showWordListSheet = false
                },
                onDismiss = { showWordListSheet = false }
            )
        }

        if (showFocusExitConfirm) {
            AlertDialog(
                onDismissRequest = { showFocusExitConfirm = false },
                containerColor = palette.surface,
                shape = RoundedCornerShape(18.dp),
                title = {
                    Text(
                        text = "正在专注听写中",
                        color = palette.inkPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                },
                text = {
                    Text(
                        text = "当前已开启背词专注锁机，听写完成后会自动解锁。如果遇到急事，可点击下方按钮紧急放弃并解锁退出。",
                        color = palette.inkSecondary,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { showFocusExitConfirm = false },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.gold)
                    ) {
                        Text("继续听写", color = palette.playIcon, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showFocusExitConfirm = false
                            performRealExit()
                        }
                    ) {
                        Text("紧急放弃并解锁", color = palette.terracotta, fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }
    }
}

@Composable
private fun VelvetTopBar(
    currentIndex: Int,
    totalCount: Int,
    palette: VelvetPalette,
    isFocusLocking: Boolean = false,
    onFocusBadgeClick: () -> Unit = {},
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.widthIn(min = 78.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            VelvetFlatIconButton(
                size = 38.dp,
                backgroundColor = palette.surface,
                borderColor = palette.surfaceBorder,
                onClick = onBack
            ) {
                Canvas(modifier = Modifier.size(17.dp)) {
                    val path = Path().apply {
                        moveTo(size.width * 0.62f, size.height * 0.25f)
                        lineTo(size.width * 0.36f, size.height * 0.50f)
                        lineTo(size.width * 0.62f, size.height * 0.75f)
                    }
                    drawPath(
                        path = path,
                        color = palette.btnIcon,
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            val displayIndex = if (totalCount > 0) currentIndex + 1 else 0
            Text(
                text = "$displayIndex/$totalCount",
                fontFamily = FontFamily.Monospace,
                color = palette.inkSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "听写",
                color = palette.inkPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
            if (isFocusLocking) {
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.gold.copy(alpha = 0.14f))
                        .border(1.dp, palette.gold.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                        .clickable { onFocusBadgeClick() }
                        .padding(horizontal = 7.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "专注锁机中",
                        color = palette.gold,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Box(
            modifier = Modifier.widthIn(min = 78.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            VelvetFlatIconButton(
                size = 38.dp,
                backgroundColor = palette.surface,
                borderColor = palette.surfaceBorder,
                onClick = onOpenSettings
            ) {
                Canvas(modifier = Modifier.size(16.dp)) {
                    val strokeW = 1.6.dp.toPx()
                    val yTop = size.height * 0.29f
                    val yBot = size.height * 0.71f
                    val r = size.width * 0.095f
                    drawLine(
                        color = palette.btnIcon,
                        start = Offset(size.width * 0.16f, yTop),
                        end = Offset(size.width * 0.84f, yTop),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                    drawCircle(color = palette.surface, radius = r, center = Offset(size.width * 0.37f, yTop))
                    drawCircle(
                        color = palette.btnIcon,
                        radius = r,
                        center = Offset(size.width * 0.37f, yTop),
                        style = Stroke(width = strokeW)
                    )
                    drawLine(
                        color = palette.btnIcon,
                        start = Offset(size.width * 0.16f, yBot),
                        end = Offset(size.width * 0.84f, yBot),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                    drawCircle(color = palette.surface, radius = r, center = Offset(size.width * 0.63f, yBot))
                    drawCircle(
                        color = palette.btnIcon,
                        radius = r,
                        center = Offset(size.width * 0.63f, yBot),
                        style = Stroke(width = strokeW)
                    )
                }
            }
        }
    }
}

@Composable
private fun VelvetHorizonFlipCard(
    isSpeaking: Boolean,
    isPeekAnswer: Boolean,
    currentWord: WordItem?,
    palette: VelvetPalette,
    onReplayBack: () -> Unit
) {
    val flipAngle by animateFloatAsState(
        targetValue = if (isPeekAnswer) 180f else 0f,
        animationSpec = tween(
            durationMillis = 550,
            easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
        ),
        label = "velvetCardFlip"
    )

    // 严格仅由底部小眼睛触发翻转，卡片本身不可点击
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(310.dp)
            .graphicsLayer {
                rotationY = flipAngle
                cameraDistance = 12f * density
            }
    ) {
        if (flipAngle <= 90f) {
            val frontShape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 0.dp,
                bottomEnd = 20.dp,
                bottomStart = 20.dp
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.cardFrontBg, frontShape)
                    .border(1.dp, palette.cardFrontBorder, frontShape),
                contentAlignment = Alignment.Center
            ) {
                VelvetHorizonWaveCanvas(
                    isSpeaking = isSpeaking,
                    palette = palette,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .padding(horizontal = 24.dp)
                )

                // 右上角 36dp 纯平几何金色折角
                Canvas(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(36.dp)
                ) {
                    val outerNotch = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, 0f)
                        lineTo(size.width, size.height)
                        close()
                    }
                    drawPath(path = outerNotch, color = palette.canvas)

                    val foldTriangle = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(path = foldTriangle, color = palette.gold)
                }
            }
        } else {
            val backShape = RoundedCornerShape(
                topStart = 0.dp,
                topEnd = 20.dp,
                bottomEnd = 20.dp,
                bottomStart = 20.dp
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationY = 180f }
                    .background(palette.cardBackBg, backShape)
                    .border(1.dp, palette.cardBackBorder, backShape)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // 背面右上角小喇叭重播按钮（仅重播，不翻回正面）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 16.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        VelvetFlatIconButton(
                            size = 36.dp,
                            backgroundColor = palette.surface,
                            borderColor = palette.surfaceBorder,
                            onClick = onReplayBack
                        ) {
                            Canvas(modifier = Modifier.size(15.dp)) {
                                val strokeW = 1.7.dp.toPx()
                                val speakerPath = Path().apply {
                                    moveTo(size.width * 0.46f, size.height * 0.21f)
                                    lineTo(size.width * 0.25f, size.height * 0.375f)
                                    lineTo(size.width * 0.08f, size.height * 0.375f)
                                    lineTo(size.width * 0.08f, size.height * 0.625f)
                                    lineTo(size.width * 0.25f, size.height * 0.625f)
                                    lineTo(size.width * 0.46f, size.height * 0.79f)
                                    close()
                                }
                                drawPath(
                                    path = speakerPath,
                                    color = palette.gold,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                                drawArc(
                                    color = palette.gold,
                                    startAngle = -45f,
                                    sweepAngle = 90f,
                                    useCenter = false,
                                    topLeft = Offset(size.width * 0.45f, size.height * 0.29f),
                                    size = Size(size.width * 0.38f, size.height * 0.42f),
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                                )
                            }
                        }
                    }

                    // 中央衬线词条 + 等宽音标 + 词性标签与中文释义
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (currentWord != null) {
                            Text(
                                text = currentWord.word,
                                fontFamily = FontFamily.Serif,
                                fontSize = 25.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 32.sp,
                                color = palette.inkPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            val rawPhonetic = (currentWord.phonetic ?: "").trim()
                            if (rawPhonetic.isNotBlank()) {
                                val formattedIpa = if (rawPhonetic.startsWith("[") || rawPhonetic.startsWith("/")) {
                                    rawPhonetic
                                } else {
                                    "[$rawPhonetic]"
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = formattedIpa,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.5.sp,
                                    color = palette.gold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            val formatted = PosAndMeaningFormatter.format(
                                word = currentWord.word,
                                rawPos = currentWord.pos.ifBlank { currentWord.partOfSpeech },
                                rawMeaning = currentWord.meaning
                            )
                            val posTag = formatted.pos.ifBlank {
                                if (currentWord.word.trim().contains(" ")) "phr." else ""
                            }
                            val meaningText = formatted.meaning.ifBlank { currentWord.meaning }

                            Spacer(modifier = Modifier.height(16.dp))
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (posTag.isNotBlank()) {
                                    val tagShape = RoundedCornerShape(4.dp)
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .background(palette.surface, tagShape)
                                            .border(1.dp, palette.surfaceBorder, tagShape)
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = posTag,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.inkSecondary
                                        )
                                    }
                                }
                                Text(
                                    text = meaningText,
                                    fontSize = 14.5.sp,
                                    lineHeight = 22.sp,
                                    color = palette.inkSecondary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Text(
                                text = "准备发声中",
                                fontSize = 15.sp,
                                color = palette.inkSecondary
                            )
                        }
                    }

                    // 底部 1dp 细线 + 单行静默错因统计
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 24.dp)
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(palette.surfaceBorder)
                        )
                        val wErr = currentWord?.let {
                            if (it.wordErrorCount > 0) it.wordErrorCount else it.errorCount
                        } ?: 0
                        val mErr = currentWord?.meaningErrorCount ?: 0
                        val pErr = currentWord?.posErrorCount ?: 0

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VelvetErrorStatText(label = "词错", count = wErr, palette = palette)
                            Text("·", fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = palette.inkMuted)
                            VelvetErrorStatText(label = "意错", count = mErr, palette = palette)
                            Text("·", fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = palette.inkMuted)
                            VelvetErrorStatText(label = "性错", count = pErr, palette = palette)
                        }
                    }
                }

                // 左上角 36dp 镜像纯平几何金色折角
                Canvas(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .size(36.dp)
                ) {
                    val outerNotch = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, 0f)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(path = outerNotch, color = palette.canvas)

                    val foldTriangle = Path().apply {
                        moveTo(size.width, 0f)
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(path = foldTriangle, color = palette.gold)
                }
            }
        }
    }
}

@Composable
private fun VelvetErrorStatText(
    label: String,
    count: Int,
    palette: VelvetPalette
) {
    Text(
        text = "$label $count",
        fontFamily = FontFamily.Monospace,
        fontSize = 11.5.sp,
        fontWeight = if (count > 0) FontWeight.SemiBold else FontWeight.Normal,
        color = if (count > 0) palette.terracotta else palette.inkMuted
    )
}

/**
 * 60FPS 指数阻尼丝绒地平线波形 Canvas
 * 朗读时流畅起伏，停顿/暂停时约 1.2s 丝滑拉平为一条水平地平线
 */
@Composable
private fun VelvetHorizonWaveCanvas(
    isSpeaking: Boolean,
    palette: VelvetPalette,
    modifier: Modifier = Modifier
) {
    val currentSpeaking by rememberUpdatedState(isSpeaking)
    var amplitude by remember { mutableFloatStateOf(0f) }
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos == 0L) {
                    lastNanos = frameNanos
                    return@withFrameNanos
                }
                val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = frameNanos
                val t = frameNanos / 1_000_000_000.0

                val targetAmp = if (currentSpeaking) {
                    (0.65 + 0.35 * sin(t * 2.4) * cos(t * 1.1)).toFloat()
                } else {
                    0f
                }

                amplitude += (targetAmp - amplitude) * (1f - exp(-2.8f * dt))
                if (amplitude < 0.0005f && targetAmp == 0f) {
                    amplitude = 0f
                }
                phase += dt * (0.45f + 2.35f * amplitude)
            }
        }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val midY = h / 2f
        val curAmp = amplitude
        val curPhase = phase

        val ribbons = listOf(
            // 1. Tertiary whisper wave
            Triple(palette.waveTertiary, 1.1.dp.toPx(), floatArrayOf(2.35f, 22.dp.toPx(), 0.78f, 2.1f)),
            // 2. Secondary wave
            Triple(palette.waveSecondary, 1.35.dp.toPx(), floatArrayOf(1.85f, 30.dp.toPx(), -0.92f, 0.9f)),
            // 3. Main wave
            Triple(palette.waveMain, 2.2.dp.toPx(), floatArrayOf(1.50f, 38.dp.toPx(), 1.0f, 0.0f))
        )

        val steps = 100
        for ((color, strokeWidth, params) in ribbons) {
            val freq = params[0]
            val ampPx = params[1]
            val speedMul = params[2]
            val offset = params[3]

            val path = Path()
            for (i in 0..steps) {
                val xNorm = i.toDouble() / steps.toDouble()
                val x = (xNorm * w).toFloat()
                val env = sin(PI * xNorm).pow(2.2)
                val wave =
                    sin(xNorm * PI * 2.0 * freq + curPhase * speedMul + offset) * 0.72 +
                        sin(xNorm * PI * 2.0 * (freq * 1.55) - curPhase * 0.6 + offset) * 0.28
                val y = (midY + wave * ampPx * curAmp * env).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
private fun VelvetAdaptivePill(
    adaptiveOn: Boolean,
    palette: VelvetPalette,
    onToggle: () -> Unit
) {
    val pillShape = RoundedCornerShape(999.dp)
    val strokeColor = if (adaptiveOn) palette.gold else palette.inkMuted
    val textColor = if (adaptiveOn) palette.autoText else palette.inkMuted

    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(pillShape)
            .background(palette.surface, pillShape)
            .border(1.dp, palette.surfaceBorder, pillShape)
            .clickable { onToggle() }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(modifier = Modifier.size(13.5.dp)) {
            val bolt = Path().apply {
                moveTo(size.width * 0.54f, size.height * 0.08f)
                lineTo(size.width * 0.13f, size.height * 0.58f)
                lineTo(size.width * 0.50f, size.height * 0.58f)
                lineTo(size.width * 0.46f, size.height * 0.92f)
                lineTo(size.width * 0.87f, size.height * 0.42f)
                lineTo(size.width * 0.50f, size.height * 0.42f)
                close()
            }
            drawPath(
                path = bolt,
                color = strokeColor,
                style = Stroke(width = 1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        Text(
            text = if (adaptiveOn) "智能自适应连播已开启" else "智能自适应连播已关闭",
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun VelvetBottomControlDeck(
    isPlaying: Boolean,
    isPeekAnswer: Boolean,
    currentRepeat: Int,
    totalRepeats: Int,
    palette: VelvetPalette,
    onOpenQueue: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleEye: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 330.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. 词单队列按钮
            VelvetFlatIconButton(
                size = 46.dp,
                backgroundColor = palette.surface,
                borderColor = palette.surfaceBorder,
                onClick = onOpenQueue
            ) {
                Canvas(modifier = Modifier.size(17.dp)) {
                    val strokeW = 1.6.dp.toPx()
                    drawLine(
                        color = palette.btnIcon,
                        start = Offset(size.width * 0.16f, size.height * 0.29f),
                        end = Offset(size.width * 0.84f, size.height * 0.29f),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = palette.btnIcon,
                        start = Offset(size.width * 0.16f, size.height * 0.50f),
                        end = Offset(size.width * 0.84f, size.height * 0.50f),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = palette.btnIcon,
                        start = Offset(size.width * 0.16f, size.height * 0.71f),
                        end = Offset(size.width * 0.58f, size.height * 0.71f),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }
            }

            // 2. 上一词按钮
            VelvetFlatIconButton(
                size = 46.dp,
                backgroundColor = palette.surface,
                borderColor = palette.surfaceBorder,
                onClick = onPrevious
            ) {
                Canvas(modifier = Modifier.size(17.dp)) {
                    val path = Path().apply {
                        moveTo(size.width * 0.62f, size.height * 0.25f)
                        lineTo(size.width * 0.36f, size.height * 0.50f)
                        lineTo(size.width * 0.62f, size.height * 0.75f)
                    }
                    drawPath(
                        path = path,
                        color = palette.btnIcon,
                        style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // 3. 主播放/暂停大圆钮 (62dp 纯平实色，零阴影)
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(palette.playBg, CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onTogglePlayPause() },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(22.dp)) {
                    if (isPlaying) {
                        val barW = size.width * (4f / 24f)
                        val barH = size.height * (16f / 24f)
                        val topY = size.height * (4f / 24f)
                        val r = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
                        drawRoundRect(
                            color = palette.playIcon,
                            topLeft = Offset(size.width * (6f / 24f), topY),
                            size = Size(barW, barH),
                            cornerRadius = r
                        )
                        drawRoundRect(
                            color = palette.playIcon,
                            topLeft = Offset(size.width * (14f / 24f), topY),
                            size = Size(barW, barH),
                            cornerRadius = r
                        )
                    } else {
                        val playPath = Path().apply {
                            moveTo(size.width * 0.35f, size.height * 0.21f)
                            lineTo(size.width * 0.35f, size.height * 0.79f)
                            lineTo(size.width * 0.81f, size.height * 0.50f)
                            close()
                        }
                        drawPath(path = playPath, color = palette.playIcon)
                    }
                }
            }

            // 4. 下一词按钮
            VelvetFlatIconButton(
                size = 46.dp,
                backgroundColor = palette.surface,
                borderColor = palette.surfaceBorder,
                onClick = onNext
            ) {
                Canvas(modifier = Modifier.size(17.dp)) {
                    val path = Path().apply {
                        moveTo(size.width * 0.38f, size.height * 0.25f)
                        lineTo(size.width * 0.64f, size.height * 0.50f)
                        lineTo(size.width * 0.38f, size.height * 0.75f)
                    }
                    drawPath(
                        path = path,
                        color = palette.btnIcon,
                        style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // 5. 小眼睛核对按钮（严格唯一翻卡触发器）
            val eyeBg = if (isPeekAnswer) palette.eyeActiveBg else palette.surface
            val eyeBorder = if (isPeekAnswer) palette.eyeActiveBg else palette.surfaceBorder
            val eyeIconTint = if (isPeekAnswer) palette.eyeActiveIcon else palette.btnIcon

            VelvetFlatIconButton(
                size = 46.dp,
                backgroundColor = eyeBg,
                borderColor = eyeBorder,
                onClick = onToggleEye
            ) {
                Canvas(modifier = Modifier.size(18.dp)) {
                    val strokeW = 1.6.dp.toPx()
                    val eyePath = Path().apply {
                        moveTo(size.width * 0.05f, size.height * 0.50f)
                        cubicTo(
                            size.width * 0.20f, size.height * 0.22f,
                            size.width * 0.35f, size.height * 0.19f,
                            size.width * 0.50f, size.height * 0.19f
                        )
                        cubicTo(
                            size.width * 0.65f, size.height * 0.19f,
                            size.width * 0.80f, size.height * 0.22f,
                            size.width * 0.95f, size.height * 0.50f
                        )
                        cubicTo(
                            size.width * 0.80f, size.height * 0.78f,
                            size.width * 0.65f, size.height * 0.81f,
                            size.width * 0.50f, size.height * 0.81f
                        )
                        cubicTo(
                            size.width * 0.35f, size.height * 0.81f,
                            size.width * 0.20f, size.height * 0.78f,
                            size.width * 0.05f, size.height * 0.50f
                        )
                    }
                    drawPath(
                        path = eyePath,
                        color = eyeIconTint,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawCircle(
                        color = eyeIconTint,
                        radius = size.width * 0.125f,
                        center = Offset(size.width * 0.50f, size.height * 0.50f),
                        style = Stroke(width = strokeW)
                    )
                    if (isPeekAnswer) {
                        drawLine(
                            color = eyeIconTint,
                            start = Offset(size.width * 0.10f, size.height * 0.10f),
                            end = Offset(size.width * 0.90f, size.height * 0.90f),
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }

        // 播放次数与圆点指示器
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "播放次数",
                color = palette.inkSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (r in 1..totalRepeats) {
                    val isActive = r <= currentRepeat
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isActive) palette.gold else palette.dotInactive)
                    )
                }
            }
        }
    }
}

@Composable
private fun VelvetFlatIconButton(
    size: Dp,
    backgroundColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(backgroundColor, CircleShape)
            .border(1.dp, borderColor, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/**
 * 盲听词单队列抽屉（默认 •••••• 盲听遮罩，仅当前词翻面后显示明文）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WordListDrawerSheet(
    words: List<WordItem>,
    currentIndex: Int,
    isPeekAnswer: Boolean,
    palette: VelvetPalette,
    onSelectWord: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.72f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "听写词单 (${words.size} 词)",
                    color = palette.inkPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold
                )

                val closeShape = RoundedCornerShape(999.dp)
                Box(
                    modifier = Modifier
                        .clip(closeShape)
                        .background(palette.canvas, closeShape)
                        .border(1.dp, palette.surfaceBorder, closeShape)
                        .clickable { onDismiss() }
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "关闭",
                        color = palette.inkSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            HorizontalDivider(color = palette.surfaceBorder, thickness = 1.dp)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(words) { index, word ->
                    val isCurrent = index == currentIndex
                    val showPlain = isCurrent && isPeekAnswer
                    val rowShape = RoundedCornerShape(12.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(if (isCurrent) palette.oat else palette.canvas, rowShape)
                            .border(
                                1.dp,
                                if (isCurrent) palette.gold else palette.surfaceBorder,
                                rowShape
                            )
                            .clickable { onSelectWord(index) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = String.format(java.util.Locale.US, "%02d", index + 1),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isCurrent) palette.gold else palette.inkSecondary
                            )
                            Text(
                                text = if (showPlain) word.word else "••••••",
                                fontFamily = if (showPlain) FontFamily.Default else FontFamily.Monospace,
                                fontSize = 13.sp,
                                fontWeight = if (showPlain) FontWeight.SemiBold else FontWeight.Normal,
                                letterSpacing = if (showPlain) 0.sp else 2.5.sp,
                                color = if (showPlain) palette.inkPrimary else palette.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isCurrent) {
                            Text(
                                text = "当前",
                                color = palette.gold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
