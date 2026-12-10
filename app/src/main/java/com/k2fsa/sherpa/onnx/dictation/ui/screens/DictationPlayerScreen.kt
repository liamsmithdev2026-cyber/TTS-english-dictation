package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.engine.DictationQueueRunner
import com.k2fsa.sherpa.onnx.dictation.engine.PhraseSkeletonGenerator
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import androidx.compose.ui.text.font.FontFamily
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.WordListFilterStateStore
import com.k2fsa.sherpa.onnx.dictation.parser.PosAndMeaningFormatter
import com.k2fsa.sherpa.onnx.dictation.repository.DictationHistoryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.DictationConfigBottomSheet
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/**
 * 极简黑胶唱盘“纸笔听写”专属播放器界面 (1:1 还原图 5)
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

    val fullWordsList = remember(allWords, words) {
        if (allWords.isNotEmpty()) allWords else words
    }
    var currentWordsList by remember(words) { mutableStateOf(words) }

    val queueRunner = remember { DictationQueueRunner(SherpaTtsEngineManager) }
    val currentIndex by queueRunner.currentIndex.collectAsState()
    val currentRepeat by queueRunner.currentRepeatPass.collectAsState()
    val isPlaying by queueRunner.isPlaying.collectAsState()
    val isSpeaking by queueRunner.isSpeaking.collectAsState()
    val countdownSeconds by queueRunner.countdownSeconds.collectAsState()
    val countdownMillis by queueRunner.countdownMillis.collectAsState()
    val isCompleted by queueRunner.isCompleted.collectAsState()

    var currentConfig by remember { mutableStateOf(initialConfig) }
    var isPeekAnswer by remember { mutableStateOf(false) }
    var showConfigSheet by remember { mutableStateOf(false) }
    var showWordListSheet by remember { mutableStateOf(false) }

    val currentWord = currentWordsList.getOrNull(currentIndex)

    // 收藏状态
    var isFavorite by remember(currentWord?.id) {
        mutableStateOf(currentWord?.isFavorite ?: false)
    }

    val onWordCompletedHandler: (WordItem) -> Unit = { word ->
        scope.launch {
            try {
                // 注意：【今日完成】仅在上传批改 TXT 时才更新 lastStudiedTime，防止刚播放完音频就被当成“今日已学”从待批改列表中剔除
                if (wordbookId.isNotBlank() && sessionTitle != "今日完成") {
                    repository.markWordLearned(wordbookId, word.id)
                }
                // 真实数据埋点：新学 vs 复习
                if (word.studyStatus == 0) {
                    com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLogRepository.recordLearned(context, 1)
                } else {
                    com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLogRepository.recordReviewed(context, 1)
                }
            } catch (e: Exception) {
                android.util.Log.w("DictationPlayer", "markWordLearned error: ${e.message}")
            }
        }
    }

    val onAllFinishedHandler: () -> Unit = {
        if (sessionTitle == "今日完成") {
            scope.launch {
                // 阶段一：听写播报完毕，更新为待上传批改状态，严禁直接标100%或打绿勾！
                DictationHistoryRepository.setTodayTaskDictatedPendingUpload(context)
            }
        } else if (sessionTitle.contains("复习")) {
            scope.launch {
                // 阶段一：听写播报完毕，更新为待上传批改状态，严禁直接标100%或打绿勾！
                DictationHistoryRepository.setReviewTaskDictatedPendingUpload(context)
            }
        }
    }

    // 集中退出处理：双向同步锚点词位置到 SharedPreferences，安全停止放音并返回列表
    val handleExit: () -> Unit = {
        val currentWordId = currentWordsList.getOrNull(currentIndex)?.id
        if (wordbookId.isNotBlank() && currentWordId != null) {
            WordListFilterStateStore.saveLastSelectedWord(context, wordbookId, currentWordId)
        }
        queueRunner.stopAndRelease()
        onExit()
    }

    // 拦截系统返回键，安全停止听写并退出
    BackHandler {
        handleExit()
    }

    // 启动纸笔听写会话 (Key 必须为 Unit，绝不能是 currentIndex！)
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
        }
    }

    DisposableEffect(Unit) {
        com.k2fsa.sherpa.onnx.dictation.engine.StudyTimeTracker.startTracking(context)
        onDispose {
            com.k2fsa.sherpa.onnx.dictation.engine.StudyTimeTracker.stopTracking(context)
            queueRunner.stopAndRelease()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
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
            // 1. 顶部操作栏 (TopBar)
            DictationPlayerTopBar(
                currentIndex = currentIndex,
                totalCount = currentWordsList.size,
                isFavorite = isFavorite,
                isPhraseMode = currentConfig.isPhraseMode,
                onBack = {
                    handleExit()
                },
                onToggleFavorite = {
                    currentWord?.let { word ->
                        scope.launch {
                            val newFav = repository.toggleFavorite(wordbookId, word.id)
                            isFavorite = newFav
                            Toast.makeText(
                                context,
                                if (newFav) "已添加到生词本 ★" else "已从生词本移除 ☆",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                },
                onOpenSettings = {
                    showConfigSheet = true
                }
            )

            Spacer(modifier = Modifier.weight(0.35f))

            // 2. 核心黑胶唱盘卡片 (Vinyl Turntable Card)
            VinylTurntableCard(
                isSpeaking = isSpeaking,
                isPeekAnswer = isPeekAnswer,
                currentWord = currentWord,
                isPhraseMode = currentConfig.isPhraseMode,
                onCardClick = {
                    isPeekAnswer = !isPeekAnswer
                }
            )

            // 【短语结构骨架提示卡 (Phrase Skeleton Bar)】：短语模式且开启骨架提示且未开启看答案时显示
            if (currentConfig.isPhraseMode && currentConfig.phraseSkeletonHint && !isPeekAnswer && currentWord != null) {
                val skeleton = remember(currentWord.word) {
                    PhraseSkeletonGenerator.generate(currentWord.word)
                }
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(CardBackground)
                        .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(CardHighlight)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "【 共 ${skeleton.wordCount} 词 】",
                                color = Color(0xFF4EEBA3),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = skeleton.skeletonText,
                            color = Color(0xFFFFD166),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }

            // 易错词高频警告红/橙色徽章 (不剧透单词本身)
            val currentWordErr = currentWord?.let {
                val wErr = if (it.wordErrorCount > 0) it.wordErrorCount else it.errorCount
                wErr + it.meaningErrorCount + it.posErrorCount
            } ?: 0

            if (currentWordErr > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                val badgeColor = if (currentWordErr >= 3) Color(0xFFFF4D4F) else Color(0xFFF5A623)
                val badgeBg = if (currentWordErr >= 3) Color(0x26FF4D4F) else Color(0x26F5A623)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(badgeBg)
                        .border(1.dp, badgeColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "⚠️ 易错高频词 (历史已错 ${currentWordErr} 次，注意拼写与释义)",
                        color = badgeColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 【核心状态小字】：实时反馈自动连播状态与自适应倒计时
            AutoPlayStatusIndicator(
                autoPlayNext = currentConfig.autoPlayNext,
                isAdaptive = currentConfig.adaptiveInterval,
                wordLength = currentWord?.word?.length ?: 0,
                countdownMillis = countdownMillis,
                countdownSeconds = countdownSeconds
            )

            Spacer(modifier = Modifier.weight(0.65f))

            // 3. 底部悬浮控制台 (Bottom Control Deck)
            BottomControlDeck(
                isPlaying = isPlaying,
                isPeekAnswer = isPeekAnswer,
                currentRepeat = currentRepeat,
                totalRepeats = currentConfig.repeatCount,
                onToggleDrawer = { showWordListSheet = true },
                onPrevious = {
                    queueRunner.skipToPrevious(
                        words = currentWordsList,
                        configProvider = { currentConfig },
                        onWordCompleted = onWordCompletedHandler,
                        onAllFinished = onAllFinishedHandler
                    )
                },
                onTogglePlayPause = {
                    queueRunner.togglePlayPause(
                        words = currentWordsList,
                        configProvider = { currentConfig },
                        onWordCompleted = onWordCompletedHandler,
                        onAllFinished = onAllFinishedHandler
                    )
                },
                onNext = {
                    queueRunner.skipToNext(
                        words = currentWordsList,
                        configProvider = { currentConfig },
                        onWordCompleted = onWordCompletedHandler,
                        onAllFinished = onAllFinishedHandler
                    )
                },
                onTogglePeek = { isPeekAnswer = !isPeekAnswer }
            )

            Spacer(modifier = Modifier.height(28.dp))
        }

        // 听写完成弹窗
        if (isCompleted) {
            AlertDialog(
                onDismissRequest = handleExit,
                title = {
                    Text(
                        text = "🎉 听写已完成",
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column {
                        Text(
                            text = "太棒了！本次筛选的 ${currentWordsList.size} 个单词已全部听写完毕。\n\n" +
                                    "所有词条已标记为完成，今日学习统计与词书进度已实时同步！",
                            color = TextSecondary,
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
                                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                            ) {
                                Text("👉 去导入批改结果完成学习反馈", color = DarkBackground, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            handleExit()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CardHighlight)
                    ) {
                        Text("完成", color = TextPrimary, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            queueRunner.jumpToIndex(
                                words = currentWordsList,
                                targetIndex = 0,
                                configProvider = { currentConfig },
                                onWordCompleted = onWordCompletedHandler,
                                onAllFinished = onAllFinishedHandler
                            )
                        }
                    ) {
                        Text("再听一遍", color = TextSecondary)
                    }
                },
                containerColor = CardBackground,
                shape = RoundedCornerShape(20.dp)
            )
        }

        // 听写参数动态配置半屏弹窗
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

        // 单词清单快速抽屉
        if (showWordListSheet) {
            WordListDrawerSheet(
                words = currentWordsList,
                currentIndex = currentIndex,
                onSelectWord = { index ->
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
    }
}

/**
 * 顶部导航栏 (还原图 5 顶部)
 */
@Composable
private fun DictationPlayerTopBar(
    currentIndex: Int,
    totalCount: Int,
    isFavorite: Boolean,
    isPhraseMode: Boolean = false,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 左侧：返回箭头 + 进度
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { onBack() }
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(CardBackground),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "〈",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            val displayIndex = if (totalCount > 0) currentIndex + 1 else 0
            Text(
                text = "$displayIndex/$totalCount",
                color = TextSecondary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // 正中央：标题 (短语模式专属徽章展示)
        if (isPhraseMode) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "听写 · 📗 短语模式",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "纸上只写中文意思",
                    color = Color(0xFF4EEBA3),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            Text(
                text = "听写",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // 右侧：收藏星星 + 调音台设置
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 收藏按钮
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(CardBackground)
                    .clickable { onToggleFavorite() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isFavorite) "★" else "☆",
                    color = if (isFavorite) AccentOrange else TextSecondary,
                    fontSize = 18.sp
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            // 设置按钮
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(CardBackground)
                    .clickable { onOpenSettings() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "🎛️",
                    fontSize = 16.sp
                )
            }
        }
    }
}

/**
 * 核心黑胶唱盘卡片 (Vinyl Turntable Card - 1:1 还原图 5)
 */
@Composable
private fun VinylTurntableCard(
    isSpeaking: Boolean,
    isPeekAnswer: Boolean,
    currentWord: WordItem?,
    isPhraseMode: Boolean = false,
    onCardClick: () -> Unit
) {
    // 呼吸脉冲放大动效 (当发声朗读 isSpeaking 时产生平滑脉冲)
    val infiniteTransition = rememberInfiniteTransition(label = "breathingPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    val currentScale = if (isSpeaking) pulseScale else 1.0f

    val isDark = LocalAppColors.current.isDark
    val cardGradColors = if (isDark) {
        listOf(Color(0xFF222638), Color(0xFF191B28))
    } else {
        listOf(Color(0xFFFFFFFF), Color(0xFFF1F5F9))
    }
    val vinylTrackColor = if (isDark) Color(0xFF2B2F44).copy(alpha = 0.6f) else Color(0xFFCBD5E1).copy(alpha = 0.7f)
    val bearingCenterColor = if (isDark) Color(0xFF151722) else Color(0xFFE2E8F0)
    val bearingRimColor = if (isDark) Color(0xFF383E58) else Color(0xFF94A3B8)
    val speakerGridColor = if (isDark) Color(0xFF454B68) else Color(0xFFCBD5E1)
    val overlayBg = if (isDark) Color(0xF5131522) else Color(0xF8FFFFFF)
    val wordTextColor = if (isDark) Color.White else Color(0xFF181A20)

    Box(
        modifier = Modifier
            .fillMaxWidth(0.85f)
            .aspectRatio(1.0f)
            .shadow(16.dp, RoundedCornerShape(24.dp), ambientColor = Color.Black.copy(alpha = 0.1f), spotColor = Color.Black.copy(alpha = 0.15f))
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(colors = cardGradColors))
            .border(1.dp, CardBorder, RoundedCornerShape(24.dp))
            .clickable { onCardClick() },
        contentAlignment = Alignment.Center
    ) {
        // 1. 底层绘制黑胶唱片同心圆唱纹
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .scale(currentScale)
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.width * 0.44f

            // 同心圆黑胶音轨微细环线
            val trackRatios = listOf(0.96f, 0.88f, 0.80f, 0.72f, 0.64f, 0.56f, 0.48f, 0.40f)
            for (ratio in trackRatios) {
                drawCircle(
                    color = vinylTrackColor,
                    radius = maxR * ratio,
                    center = center,
                    style = Stroke(width = 1.2f)
                )
            }

            // 唱机中心金属圆盘轴承
            drawCircle(
                color = bearingCenterColor,
                radius = maxR * 0.28f,
                center = center
            )
            drawCircle(
                color = bearingRimColor,
                radius = maxR * 0.28f,
                center = center,
                style = Stroke(width = 2f)
            )

            // 中心小圆柱
            drawCircle(
                color = AccentOrange.copy(alpha = 0.9f),
                radius = maxR * 0.08f,
                center = center
            )
        }

        // 2. 右下角微型扬声器网孔 (2排 x 3列点阵)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.BottomEnd
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.End
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(speakerGridColor)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(speakerGridColor)
                        )
                    }
                }
            }
        }

        // 3. 睁眼看答案遮罩层 (Answer Overlay)
        AnimatedVisibility(
            visible = isPeekAnswer,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(overlayBg)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    val wordItem = currentWord
                    if (wordItem != null) {
                        if (isPhraseMode) {
                            // 英文短语
                            Text(
                                text = wordItem.word,
                                color = wordTextColor,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // 短语标签 [phr.]
                            val phrBadgeBg = if (isDark) Color(0xFF1E3A2F) else Color(0xFFDCFCE7)
                            val phrBadgeText = if (isDark) Color(0xFF4EEBA3) else Color(0xFF15803D)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(phrBadgeBg)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "[phr.]",
                                    color = phrBadgeText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // 专为短语设计的醒目大号中文释义
                            val formatted = PosAndMeaningFormatter.format(
                                word = wordItem.word,
                                rawPos = wordItem.pos.ifBlank { wordItem.partOfSpeech },
                                rawMeaning = wordItem.meaning
                            )
                            val phraseMeaning = formatted.meaning.ifBlank { wordItem.meaning }
                            Text(
                                text = phraseMeaning,
                                color = if (isDark) Color(0xFFFFD166) else Color(0xFFD97706),
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                lineHeight = 30.sp
                            )
                        } else {
                            // 英文单词
                            Text(
                                text = wordItem.word,
                                color = wordTextColor,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // 音标或章节
                            val phoneticText = (wordItem.phonetic ?: "").trim()
                            val chapterText = (wordItem.chapterName ?: "").trim()
                            val subtitleText = if (phoneticText.isNotBlank()) {
                                if (chapterText.isNotBlank()) "[$phoneticText] • $chapterText" else "[$phoneticText]"
                            } else {
                                chapterText
                            }
                            Text(
                                text = subtitleText,
                                color = TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Normal,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            // 中文释义与多词性分段胶囊 [n.] 气候 / [v.] ...
                            val posSegments = DatabasePosNormalizer.extractPosSegments(
                                word = wordItem.word,
                                rawPos = wordItem.pos.ifBlank { wordItem.partOfSpeech },
                                rawMeaning = wordItem.meaning
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                posSegments.forEach { seg ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        if (seg.pos.isNotBlank()) {
                                            val posBg = if (isDark) Color(0xFF2E334D) else Color(0xFFFEF3C7)
                                            seg.pos.split("/").filter { it.isNotBlank() }.forEach { tag ->
                                                Box(
                                                    modifier = Modifier
                                                        .padding(end = 4.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(posBg)
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "[$tag]",
                                                        color = AccentOrange,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                        val segText = seg.meaning.ifBlank { if (posSegments.size == 1) wordItem.meaning else "" }
                                        if (segText.isNotBlank()) {
                                            Text(
                                                text = segText,
                                                color = wordTextColor,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Medium,
                                                textAlign = TextAlign.Center,
                                                lineHeight = 22.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "准备发声中...",
                            color = TextSecondary,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * 底部悬浮控制台 (Bottom Control Deck - 还原图 5 下半部分)
 */
@Composable
private fun BottomControlDeck(
    isPlaying: Boolean,
    isPeekAnswer: Boolean,
    currentRepeat: Int,
    totalRepeats: Int,
    onToggleDrawer: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onTogglePeek: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 第一行：5 个圆形控制按钮
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. 列表抽屉 ☰
            ControlRoundButton(
                size = 46.dp,
                backgroundColor = CardBackground,
                onClick = onToggleDrawer
            ) {
                Text(
                    text = "☰",
                    color = TextPrimary,
                    fontSize = 18.sp
                )
            }

            // 2. 上一词 ← / ⏮
            ControlRoundButton(
                size = 48.dp,
                backgroundColor = CardBackground,
                onClick = onPrevious
            ) {
                Text(
                    text = "〈",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // 3. 中心播放/暂停大圆钮 ▶ / ⏸ (64dp)
            val isDark = LocalAppColors.current.isDark
            val playBtnBg = if (isDark) Color(0xFF282C40) else AccentOrange
            ControlRoundButton(
                size = 64.dp,
                backgroundColor = playBtnBg,
                borderColor = if (isDark) CardBorder else null,
                onClick = onTogglePlayPause
            ) {
                Text(
                    text = if (isPlaying) "⏸" else "▶",
                    color = Color.White,
                    fontSize = 24.sp
                )
            }

            // 4. 下一词 → / ⏭
            ControlRoundButton(
                size = 48.dp,
                backgroundColor = CardBackground,
                onClick = onNext
            ) {
                Text(
                    text = "〉",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // 5. 睁眼偷看答案 👁
            ControlRoundButton(
                size = 46.dp,
                backgroundColor = if (isPeekAnswer) AccentOrange else CardBackground,
                onClick = onTogglePeek
            ) {
                Text(
                    text = if (isPeekAnswer) "👁️" else "👁",
                    color = if (isPeekAnswer) DarkBackground else TextPrimary,
                    fontSize = 18.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // 第二行：播放次数状态指示器 (微型文字 + N个小圆点)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "播放次数",
                color = TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal
            )

            Spacer(modifier = Modifier.width(10.dp))

            // 按照配置的 playCount 显示圆点 (当前播放的遍数点亮为琥珀橙)
            val isDark = LocalAppColors.current.isDark
            val dotInactive = if (isDark) Color(0xFF3E435C) else Color(0xFFCBD5E1)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (r in 1..totalRepeats) {
                    val isActive = (r <= currentRepeat)
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isActive) AccentOrange else dotInactive)
                    )
                }
            }
        }
    }
}

/**
 * 实时反馈“自动连播”状态与自适应倒计时秒数
 */
@Composable
private fun AutoPlayStatusIndicator(
    autoPlayNext: Boolean,
    isAdaptive: Boolean,
    wordLength: Int,
    countdownMillis: Long,
    countdownSeconds: Int
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CardHighlight,
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            val statusText = if (autoPlayNext) {
                if (countdownMillis > 0) {
                    if (isAdaptive) {
                        val sec = String.format(java.util.Locale.US, "%.1f", countdownMillis / 1000.0f)
                        "⏳ 自适应等待 ${sec}s (词长: $wordLength)"
                    } else {
                        "🔄 自动连播已开启 (间隔 ${countdownSeconds}s 后继续)"
                    }
                } else {
                    if (isAdaptive) "⚡ 智能自适应连播已开启" else "🔄 自动连播已开启"
                }
            } else {
                "⏸ 单词手动模式 (读完当前词后停止)"
            }
            Text(
                text = statusText,
                color = if (autoPlayNext) AccentOrange else TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/**
 * 圆形操作按钮通用微组件
 */
@Composable
private fun ControlRoundButton(
    size: androidx.compose.ui.unit.Dp,
    backgroundColor: Color,
    borderColor: Color? = null,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(backgroundColor)
            .then(
                if (borderColor != null) Modifier.border(1.dp, borderColor, CircleShape)
                else Modifier
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/**
 * 听写单词抽屉清单 (快速查看并跳转到任意单词)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WordListDrawerSheet(
    words: List<WordItem>,
    currentIndex: Int,
    onSelectWord: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardBackground,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.7f)
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "听写单词清单 (${words.size})",
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "点击即可跳转",
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = CardBorder, thickness = 0.8.dp)
            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                itemsIndexed(words) { index, word ->
                    val isCurrent = (index == currentIndex)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isCurrent) CardHighlight else Color.Transparent)
                            .clickable { onSelectWord(index) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 序号
                        Text(
                            text = "${index + 1}",
                            color = if (isCurrent) AccentOrange else TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.width(32.dp)
                        )

                        // 单词与释义
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = word.word,
                                color = if (isCurrent) AccentOrange else TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            val drawerFormatted = PosAndMeaningFormatter.format(
                                word = word.word,
                                rawPos = word.pos.ifBlank { word.partOfSpeech },
                                rawMeaning = word.meaning
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (drawerFormatted.pos.isNotBlank()) {
                                    Text(
                                        text = "[${drawerFormatted.pos}] ",
                                        color = AccentOrange,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = drawerFormatted.meaning.ifBlank { word.meaning },
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // 历史错题统计徽章
                        val wErr = if (word.wordErrorCount > 0) word.wordErrorCount else word.errorCount
                        val totalErr = wErr + word.meaningErrorCount + word.posErrorCount
                        if (totalErr > 0) {
                            Spacer(modifier = Modifier.width(6.dp))
                            val errColor = if (totalErr >= 3) Color(0xFFFF4D4F) else Color(0xFFF5A623)
                            val errBg = if (totalErr >= 3) Color(0x26FF4D4F) else Color(0x26F5A623)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(errBg)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "错 $totalErr 次",
                                    color = errColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // 当前正在听写的指示
                        if (isCurrent) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "正在听写 🔊",
                                color = AccentOrange,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}
