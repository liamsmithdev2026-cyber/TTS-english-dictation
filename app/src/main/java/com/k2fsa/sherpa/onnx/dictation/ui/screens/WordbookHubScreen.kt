package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.util.Calendar
import com.k2fsa.sherpa.onnx.R
import com.k2fsa.sherpa.onnx.dictation.engine.DailyRecommendationEngine
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine
import com.k2fsa.sherpa.onnx.dictation.engine.ExternalTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.RecommendationSummary
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.TtsSynthesizeRequest
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.DisplaySettingsRepository
import com.k2fsa.sherpa.onnx.dictation.model.StudyCycleStage
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.parser.ExportDailyTaskTableUseCase
import com.k2fsa.sherpa.onnx.dictation.repository.DictationHistoryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.CompletionCheckmarkOverlay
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

internal data class WordbookHubSnapshot(
    val wordbookId: String,
    val todayRecommendedWords: List<WordItem> = emptyList(),
    val recSummary: RecommendationSummary = RecommendationSummary(),
    val todayLearnedWordsCount: Int = 0,
    val allLearnedWordsCount: Int = 0,
    val currentBookRemainingWords: Int = 0,
    val masteryPoolWords: List<WordItem> = emptyList()
)

internal object WordbookHubSnapshotCache {
    @Volatile
    private var cachedByBookId: MutableMap<String, WordbookHubSnapshot> = mutableMapOf()

    @Volatile
    private var lastValidSnapshot: WordbookHubSnapshot? = null

    fun filterMasteryPoolWords(words: List<WordItem>, targetStreak: Int): List<WordItem> {
        val effTarget = targetStreak.coerceAtLeast(2)
        return words.filter {
            val streak = maxOf(it.seqCorrectStreak, it.consecutiveCorrectCount)
            it.studyStatus != 3 && (
                (it.isInheritedMasteryCheck && it.studyStatus == 2) ||
                    ((it.isInFinalCheck || it.studyStatus == 2) && streak >= effTarget) ||
                    streak >= effTarget
                )
        }.sortedWith(
            compareByDescending<WordItem> { if (it.isInheritedMasteryCheck) 1 else 0 }
                .thenByDescending { maxOf(it.seqCorrectStreak, it.consecutiveCorrectCount) }
        )
    }

    fun get(wordbookId: String?): WordbookHubSnapshot? {
        if (!wordbookId.isNullOrBlank()) {
            cachedByBookId[wordbookId]?.let { return it }
        }
        return lastValidSnapshot
    }

    fun update(snapshot: WordbookHubSnapshot) {
        if (snapshot.wordbookId.isNotBlank()) {
            cachedByBookId[snapshot.wordbookId] = snapshot
        }
        lastValidSnapshot = snapshot
    }

    fun updateMasteryPool(wordbookId: String, poolWords: List<WordItem>) {
        if (wordbookId.isBlank()) return
        val existing = cachedByBookId[wordbookId] ?: lastValidSnapshot?.takeIf { it.wordbookId == wordbookId }
        if (existing != null) {
            update(existing.copy(masteryPoolWords = poolWords))
        }
    }

    suspend fun warmUp(context: Context, repository: WordbookRepository): WordbookHubSnapshot =
        withContext(Dispatchers.IO) {
            val plan = DailyRecommendationEngine.generateRecommendationPlan(repository)
            DictationHistoryRepository.syncTodayBaselineIfNeeded(context, plan.words.size)
            val summary = RecommendationSummary(
                totalWords = plan.totalCount,
                reviewRecallCount = plan.disasterErrorCount + plan.retentionRecallCount,
                newWordsCount = plan.newWordsCount,
                disasterErrorCount = plan.disasterErrorCount,
                retentionRecallCount = plan.retentionRecallCount,
                summaryText = plan.summaryText
            )
            val todayWords = repository.getTodayLearnedWords(null)
            val allWords = repository.getAllLearnedWords(null)
            val wb = repository.currentWordbookFlow.value
            val wbId = wb?.id ?: ""
            var remainingWords = 0
            var masteryPool: List<WordItem> = emptyList()
            if (wb != null) {
                val wbWords = repository.getWords(wb.id)
                    .filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_WRITE }
                remainingWords = wbWords.count { it.studyStatus != 3 }
                val targetStreak = DisplaySettingsRepository.getTargetConsecutiveCorrect(context).coerceAtLeast(2)
                masteryPool = filterMasteryPoolWords(wbWords, targetStreak)
            }
            val snapshot = WordbookHubSnapshot(
                wordbookId = wbId,
                todayRecommendedWords = plan.words,
                recSummary = summary,
                todayLearnedWordsCount = todayWords.size,
                allLearnedWordsCount = allWords.size,
                currentBookRemainingWords = remainingWords,
                masteryPoolWords = masteryPool
            )
            update(snapshot)
            snapshot
        }
}

@Composable
fun WordbookHubScreen(
    repository: WordbookRepository,
    onOpenWordbookDetail: (Wordbook) -> Unit,
    onStartDictationSession: (DictationConfig, List<WordItem>, String) -> Unit,
    onOpenAiErrorImport: () -> Unit,
    onOpenTodayLearned: () -> Unit = {},
    onOpenAllLearned: () -> Unit = {},
    onOpenTodayReview: () -> Unit = {},
    onOpenErrorNotebook: () -> Unit = {},
    onOpenMasteryFinalCheck: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val targetConsecutiveCorrect by DisplaySettingsRepository.targetConsecutiveCorrect.collectAsState()
    val effectiveTargetStreak = targetConsecutiveCorrect.coerceAtLeast(2)

    val currentWordbook by repository.currentWordbookFlow.collectAsState()
    val stats by repository.statsFlow.collectAsState()
    val dailyProgress by DictationHistoryRepository.dailyProgressFlow.collectAsState()
    val errorBatches by DictationHistoryRepository.errorBatchesFlow.collectAsState()

    val initialSnapshot = remember(currentWordbook?.id) {
        WordbookHubSnapshotCache.get(currentWordbook?.id)
    }

    var todayRecommendedWords by remember {
        mutableStateOf(initialSnapshot?.todayRecommendedWords ?: emptyList())
    }
    var recSummary by remember {
        mutableStateOf(initialSnapshot?.recSummary ?: RecommendationSummary())
    }
    var todayLearnedWordsCount by remember {
        mutableIntStateOf(initialSnapshot?.todayLearnedWordsCount ?: 0)
    }
    var allLearnedWordsCount by remember {
        mutableIntStateOf(initialSnapshot?.allLearnedWordsCount ?: 0)
    }
    var currentBookRemainingWords by remember {
        mutableIntStateOf(initialSnapshot?.currentBookRemainingWords ?: 0)
    }
    var masteryCheckWordsCount by remember {
        mutableIntStateOf(initialSnapshot?.masteryPoolWords?.size ?: 0)
    }

    var showTodayConfigSheet by remember { mutableStateOf(false) }
    var showTodayExportDialog by remember { mutableStateOf(false) }

    // 导出的今日完成 TXT 表格保存到本地的 Launcher
    val saveTodayTableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val content = ExportDailyTaskTableUseCase.generateTableText(todayRecommendedWords)
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        OutputStreamWriter(os, StandardCharsets.UTF_8).use { writer ->
                            writer.write(content)
                            writer.flush()
                        }
                    }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "今日词单表格已成功保存到本地！", Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "保存失败: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    fun refreshData() {
        scope.launch {
            val snapshot = WordbookHubSnapshotCache.warmUp(context, repository)
            todayRecommendedWords = snapshot.todayRecommendedWords
            recSummary = snapshot.recSummary
            todayLearnedWordsCount = snapshot.todayLearnedWordsCount
            allLearnedWordsCount = snapshot.allLearnedWordsCount
            currentBookRemainingWords = snapshot.currentBookRemainingWords
            masteryCheckWordsCount = snapshot.masteryPoolWords.size
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshData()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(currentWordbook?.id, errorBatches.size, dailyProgress, effectiveTargetStreak) {
        refreshData()
    }

    // 今日错题批次与今日去重错词数
    val todayBatches = remember(errorBatches) {
        DictationHistoryRepository.getTodayErrorBatches()
    }
    val todayErrorWordsCount = remember(todayBatches) {
        todayBatches.flatMap { it.errorWords }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .size
    }

    val todayStage = dailyProgress.todayTaskStage
    val isQueueCleared = dailyProgress.isQueueCleared
    val completedWordKeys = dailyProgress.todayTaskCompletedWordKeys ?: emptySet()
    val remainingToday = if (isQueueCleared) 0 else todayRecommendedWords.size
    val doneCount = completedWordKeys.size
    val baselineTotal = maxOf(dailyProgress.todayBaselineTotal, remainingToday + doneCount)
    val isTodayCompleted = !isQueueCleared && baselineTotal > 0 && remainingToday == 0 &&
            (todayStage == StudyCycleStage.UPLOADED_AND_COMPLETED || dailyProgress.isTodayTaskCompleted)
    val todayDonePercent = when {
        isTodayCompleted -> 100
        baselineTotal > 0 -> (((baselineTotal - remainingToday).coerceAtLeast(0).toFloat() / baselineTotal.toFloat()) * 100f).toInt().coerceIn(0, 100)
        else -> 0
    }

    val reviewStage = dailyProgress.reviewTaskStage
    val todayTotalErrorWords = remember(todayBatches) {
        todayBatches.flatMap { it.errorWords }.map { it.trim().lowercase() }.toSet()
    }
    val todayPendingErrorWords = remember(todayBatches) {
        todayBatches.filter { !it.isReviewedToday }.flatMap { it.errorWords }.map { it.trim().lowercase() }.toSet()
    }
    val totalReviewDenom = todayTotalErrorWords.size
    val remainingReviewCount = todayPendingErrorWords.size
    val reviewDonePercent = if (totalReviewDenom > 0) {
        (((totalReviewDenom - remainingReviewCount).coerceAtLeast(0).toFloat() / totalReviewDenom.toFloat()) * 100f).toInt().coerceIn(0, 100)
    } else 0

    // Smart unified state selection: preserves access to both Today Dictation AND Today Error Review
    val showReviewAsPrimary = (reviewStage == StudyCycleStage.DICTATED_PENDING_UPLOAD) ||
            (remainingReviewCount > 0 && (isTodayCompleted || remainingToday == 0 || isQueueCleared))

    val heroPercentText: String
    val heroPrimaryStatus: String
    val heroSecondaryStatus: String
    val heroProgressFraction: Float
    val onHeroPlayClick: () -> Unit

    if (showReviewAsPrimary) {
        if (reviewStage == StudyCycleStage.DICTATED_PENDING_UPLOAD) {
            heroPercentText = "50%"
            heroPrimaryStatus = "复习待批改"
            heroSecondaryStatus = "已听完 · 点击上传 TXT"
            heroProgressFraction = 0.50f
            onHeroPlayClick = {
                Toast.makeText(context, "复习听写已完成，请在【错题导入】中上传批改 TXT 闭环！", Toast.LENGTH_SHORT).show()
                onOpenAiErrorImport()
            }
        } else {
            heroPercentText = "$reviewDonePercent%"
            heroPrimaryStatus = "待复习"
            heroSecondaryStatus = "剩 $remainingReviewCount/$totalReviewDenom 词"
            heroProgressFraction = if (totalReviewDenom > 0) {
                ((totalReviewDenom - remainingReviewCount).toFloat() / totalReviewDenom.toFloat()).coerceAtLeast(0.12f)
            } else 0.12f
            onHeroPlayClick = { onOpenTodayReview() }
        }
    } else if (todayStage == StudyCycleStage.DICTATED_PENDING_UPLOAD) {
        heroPercentText = "50%"
        heroPrimaryStatus = "待上传批改"
        heroSecondaryStatus = "已听完 · 点击上传 TXT"
        heroProgressFraction = 0.50f
        onHeroPlayClick = {
            Toast.makeText(context, "今日听写已完成，请前往【错题导入】上传 AI 批改结果 TXT 闭环打卡！", Toast.LENGTH_SHORT).show()
            onOpenAiErrorImport()
        }
    } else if (remainingToday > 0 && !isQueueCleared) {
        heroPercentText = "$todayDonePercent%"
        heroPrimaryStatus = "待听写"
        heroSecondaryStatus = "剩 $remainingToday/$baselineTotal 词"
        heroProgressFraction = if (baselineTotal > 0) {
            ((baselineTotal - remainingToday).toFloat() / baselineTotal.toFloat()).coerceAtLeast(0.12f)
        } else 0.12f
        onHeroPlayClick = { showTodayConfigSheet = true }
    } else if (isTodayCompleted) {
        heroPercentText = "100%"
        heroPrimaryStatus = "今日达成"
        heroSecondaryStatus = if (totalReviewDenom > 0) {
            "$baselineTotal/$baselineTotal 词 · 错题已清空"
        } else {
            "$baselineTotal/$baselineTotal 词 · 暂无错题"
        }
        heroProgressFraction = 1f
        onHeroPlayClick = { showTodayConfigSheet = true }
    } else {
        heroPercentText = "0%"
        heroPrimaryStatus = "待听写"
        heroSecondaryStatus = if (isQueueCleared) "今日队列已清空" else "暂无待听写词条"
        heroProgressFraction = 0f
        onHeroPlayClick = {
            Toast.makeText(context, "今日暂无可推荐词条，可在下方选择词书章节听写", Toast.LENGTH_SHORT).show()
        }
    }

    val showSecondaryStrip = totalReviewDenom > 0 && remainingToday > 0 && !isQueueCleared
    val secondaryStripText = if (showSecondaryStrip) {
        if (showReviewAsPrimary) "今日听写 · 剩 $remainingToday/$baselineTotal 词"
        else "今日错题复习 · 剩 $remainingReviewCount/$totalReviewDenom 词"
    } else null
    val secondaryStripAction = if (showSecondaryStrip) {
        if (showReviewAsPrimary) "去听写 →" else "去复习 →"
    } else null
    val onSecondaryStripClick: () -> Unit = {
        if (showReviewAsPrimary) showTodayConfigSheet = true else onOpenTodayReview()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. 极简左对齐【听写】标题栏（右侧完全留空）
        item {
            MinimalDictationHeader()
        }

        // 2. 紧凑黑金声学听写主控制台
        item {
            DictationHeroConsoleCard(
                percentText = heroPercentText,
                primaryStatus = heroPrimaryStatus,
                secondaryStatus = heroSecondaryStatus,
                progressFraction = heroProgressFraction,
                secondaryStripText = secondaryStripText,
                secondaryStripAction = secondaryStripAction,
                onPlayClick = onHeroPlayClick,
                onShareClick = {
                    if (todayRecommendedWords.isEmpty()) {
                        Toast.makeText(context, "今日暂无可导出的词单", Toast.LENGTH_SHORT).show()
                    } else {
                        showTodayExportDialog = true
                    }
                },
                onSecondaryStripClick = onSecondaryStripClick
            )
        }

        // 3. 2x2 核心功能网格（在学词书、错题导入、错题集合、熟词终检）
        item {
            CoreFeatureGrid(
                currentBookTitle = currentWordbook?.title,
                currentBookRemainingWords = currentBookRemainingWords,
                todayBatchesCount = todayBatches.size,
                todayErrorWordsCount = todayErrorWordsCount,
                masteryCheckWordsCount = masteryCheckWordsCount,
                onOpenWordbookDetail = {
                    val wb = currentWordbook
                    if (wb != null) {
                        onOpenWordbookDetail(wb)
                    } else {
                        Toast.makeText(context, "暂无正在学习的词书，请在仪表盘先添加或导入", Toast.LENGTH_SHORT).show()
                    }
                },
                onOpenAiErrorImport = onOpenAiErrorImport,
                onOpenErrorNotebook = onOpenErrorNotebook,
                onOpenMasteryFinalCheck = onOpenMasteryFinalCheck
            )
        }

        // 4. 底部紧凑双栏学习统计条（今日已学 | 全部已学）
        item {
            BottomLearnedStatsBar(
                todayLearnedWordsCount = todayLearnedWordsCount,
                allLearnedWordsCount = allLearnedWordsCount,
                onOpenTodayLearned = onOpenTodayLearned,
                onOpenAllLearned = onOpenAllLearned
            )
        }

        item {
            Spacer(modifier = Modifier.navigationBarsPadding().height(92.dp))
        }
    }

    // 【今日完成】听写参数配置弹窗
    if (showTodayConfigSheet) {
        DictationConfigBottomSheet(
            planSummaryText = recSummary.summaryText,
            onDismiss = { showTodayConfigSheet = false },
            onStartDictation = { config ->
                showTodayConfigSheet = false
                val baseFiltered = when (config.contentFilter) {
                    DictationConfig.FILTER_WORDS_ONLY -> todayRecommendedWords.filter { !it.word.trim().contains(" ") }
                    DictationConfig.FILTER_PHRASES_ONLY -> todayRecommendedWords.filter { it.word.trim().contains(" ") }
                    else -> todayRecommendedWords
                }
                val filteredList = if (config.isRandomOrder) baseFiltered.shuffled() else baseFiltered
                if (filteredList.isEmpty()) {
                    Toast.makeText(context, "当前选择下没有符合条件的单词/短语", Toast.LENGTH_SHORT).show()
                } else {
                    onStartDictationSession(config, filteredList, "今日完成")
                }
            }
        )
    }

    // 导出 / 分享今日完成 TXT 表格弹窗
    if (showTodayExportDialog && todayRecommendedWords.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showTodayExportDialog = false },
            containerColor = CardBackground,
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    text = "📤 导出今日完成词单表格",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "已生成今日 ${todayRecommendedWords.size} 个推荐单词的标准表格，附带专门写给 AI 的批改指令模板。\n\n请选择导出或分享方式：",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = {
                            showTodayExportDialog = false
                            scope.launch {
                                try {
                                    val file = ExportDailyTaskTableUseCase.createTempFileForShare(context, todayRecommendedWords)
                                    ExportDailyTaskTableUseCase.shareTableFile(context, file, todayRecommendedWords.size)
                                } catch (e: Exception) {
                                    Toast.makeText(context, "调起分享失败: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                    ) {
                        Text(
                            text = "📤 分享今日词单 TXT 表格 (发给 AI / 微信)",
                            color = DarkBackground,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }

                    Button(
                        onClick = {
                            showTodayExportDialog = false
                            val defaultName = ExportDailyTaskTableUseCase.getDefaultFileName(todayRecommendedWords.size)
                            saveTodayTableLauncher.launch(defaultName)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CardHighlight)
                    ) {
                        Text(
                            text = "💾 保存今日词单 TXT 表格到本地",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showTodayExportDialog = false }) {
                    Text("取消", color = TextSecondary)
                }
            }
        )
    }
}

/**
 * 7 柱对称音频声波图标 (尺寸 32.dp x 28.dp)
 * 由 7 根垂直圆角胶囊柱 (drawRoundRect) 组成，垂直居中对齐
 * 高度比例: [22%, 55%, 100%, 48%, 72%, 45%, 20%]
 * 渐变色彩: 第 1, 2, 3, 5 根柱子使用高光青蓝垂直渐变 (#64F4FF -> #2B86FF)
 *          第 4, 6, 7 根柱子使用半透明深蓝紫辅助色 (#4E659E alpha 0.7f)
 */
@Composable
private fun AudioWaveformIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(width = 32.dp, height = 28.dp)) {
        val count = 7
        val barWidth = 3.dp.toPx()
        val spacing = 2.5.dp.toPx()
        val totalW = count * barWidth + (count - 1) * spacing
        val startX = (size.width - totalW) / 2f
        val h = size.height

        val ratios = floatArrayOf(0.22f, 0.55f, 1.00f, 0.48f, 0.72f, 0.45f, 0.20f)
        val cyanBrush = Brush.verticalGradient(
            colors = listOf(Color(0xFF64F4FF), Color(0xFF2B86FF)),
            startY = 0f,
            endY = h
        )
        val mutedColor = Color(0xFF4E659E).copy(alpha = 0.7f)

        for (i in 0 until count) {
            val barH = (h * ratios[i]).coerceAtLeast(barWidth)
            val top = (h - barH) / 2f
            val left = startX + i * (barWidth + spacing)
            val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

            if (i == 0 || i == 1 || i == 2 || i == 4) {
                drawRoundRect(
                    brush = cyanBrush,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barH),
                    cornerRadius = corner
                )
            } else {
                drawRoundRect(
                    color = mutedColor,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barH),
                    cornerRadius = corner
                )
            }
        }
    }
}

/**
 * 顶部【听写】声波图标与标题栏 1:1 像素级绘制
 */
@Composable
private fun DictationHeaderWithWaveform(modifier: Modifier = Modifier) {
    val isDark = LocalAppColors.current.isDark
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AudioWaveformIcon()
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "听写",
            color = if (isDark) Color.White else Color(0xFF181A20),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * 依据剩余任务百分比计算警示色彩：
 * - 100% ~ 75%: 红色 (#EF4444)
 * - 74% ~ 50%: 粉红色 (#F43F5E)
 * - 49% ~ 25%: 蓝色 (#3B82F6)
 * - 24% ~ 1%: 浅绿色 (#10B981)
 */
private fun getUrgencyColor(remainingPercent: Int): Color {
    return when {
        remainingPercent <= 0 -> Color(0xFF94A3B8) // 0% 灰色
        remainingPercent >= 75 -> Color(0xFFEF4444) // 100% ~ 75% 红色
        remainingPercent >= 50 -> Color(0xFFF43F5E) // 74% ~ 50% 粉红色
        remainingPercent >= 25 -> Color(0xFFF97316) // 49% ~ 25% 橙色
        else -> Color(0xFF3B82F6)                   // 24% ~ 1% 蓝色
    }
}

/**
 * 【今日完成】动态圆环任务倒计时卡片 (TodayCompletionRingCard)
 * - 规格遵循用户指定：以“剩余待完成量”为核心展示
 * - 两步闭环状态机控制：
 *   - 初始/未听写: 真实百分比与颜色，展示“X%”与“剩 X/Y 词”
 *   - 听写完待批改 (DICTATED_PENDING_UPLOAD): 50% 琥珀橙色圆环，中央文字显示 "待批改 / 已听完"
 *   - 批改完成打卡 (UPLOADED_AND_COMPLETED): 隐去百分比和词数，1:1 复刻图 4 浅薄荷绿卡片 + 右下角翠绿大勾圆环
 * - 右下角悬浮圆形【分享】按钮 (44.dp)
 */
@Composable
private fun TodayCompletionRingCard(
    modifier: Modifier = Modifier,
    stage: StudyCycleStage = StudyCycleStage.IDLE,
    remainingCount: Int,
    baselineTotal: Int = 0,
    remainingPercent: Int,
    isCompleted: Boolean,
    onClick: () -> Unit,
    onShareClick: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val isPendingUpload = (stage == StudyCycleStage.DICTATED_PENDING_UPLOAD)

    if (isCompleted) {
        val completedBg = if (isDark) Color(0xFF132B24) else Color(0xFFE8F8EE)
        val completedBorder = if (isDark) Color(0xFF1B4D3E) else Color(0xFFA7F3D0)
        val completedTitleColor = if (isDark) Color(0xFF6EE7B7) else Color(0xFF065F46)
        val completedSubColor = if (isDark) Color(0xFF34D399) else Color(0xFF059669)

        Box(
            modifier = modifier
                .height(180.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(completedBg)
                .border(1.dp, completedBorder, RoundedCornerShape(20.dp))
                .clickable { onClick() }
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "今日完成",
                        color = completedTitleColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "已全对闭环打卡",
                        color = completedSubColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // 右下角 1:1 像素级复刻图 4 的大绿勾圆环
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    Canvas(modifier = Modifier.size(76.dp)) {
                        val strokePx = 6.dp.toPx()
                        val radius = (size.minDimension - strokePx) / 2f
                        val center = Offset(size.width / 2f, size.height / 2f)

                        drawCircle(
                            color = Color(0xFF10B981),
                            radius = radius,
                            center = center,
                            style = Stroke(width = strokePx)
                        )

                        val checkPath = Path().apply {
                            moveTo(size.width * 0.28f, size.height * 0.52f)
                            lineTo(size.width * 0.44f, size.height * 0.68f)
                            lineTo(size.width * 0.72f, size.height * 0.36f)
                        }
                        drawPath(
                            path = checkPath,
                            color = Color(0xFF10B981),
                            style = Stroke(
                                width = 7.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }
        }
        return
    }

    val cardBg = when {
        isPendingUpload -> if (isDark) Color(0xFF261D13) else Color(0xFFFFFBEB)
        else -> if (isDark) Color(0xFF1E2235) else Color.White
    }
    val cardBorder = when {
        isPendingUpload -> if (isDark) Color(0xFF6B4310) else Color(0xFFFDE68A)
        else -> if (isDark) Color(0xFF2E334D) else Color(0xFFE2E8F0)
    }
    val titleColor = when {
        isPendingUpload -> if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309)
        else -> if (isDark) Color.White else Color(0xFF1E293B)
    }
    val trackColor = if (isDark) Color(0xFF283650) else Color(0xFFF1F5F9)
    val subTextColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)

    val urgencyColor = when {
        isPendingUpload -> Color(0xFFF59E0B)
        else -> getUrgencyColor(remainingPercent)
    }

    val targetSweep = when {
        isPendingUpload -> 180f
        else -> (360f * (remainingPercent / 100f).coerceIn(0f, 1f))
    }
    val animatedSweep by animateFloatAsState(
        targetValue = targetSweep,
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "today_remaining_sweep"
    )

    Box(
        modifier = modifier
            .height(180.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. 左上角标题
            Text(
                text = "今日完成",
                color = titleColor,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 2. 中央圆环图表 + 右下角悬浮分享按钮 (44.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp),
                contentAlignment = Alignment.Center
            ) {
                // 2.1 圆环 Canvas (直径 104.dp)
                Canvas(modifier = Modifier.size(104.dp)) {
                    val strokePx = 10.dp.toPx()
                    val padding = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                    val topLeft = Offset(padding, padding)

                    if (isPendingUpload) {
                        // 阶段一待批改：底层环 + 50% 琥珀橙色弧
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = Color(0xFFF59E0B),
                            startAngle = -90f,
                            sweepAngle = animatedSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    } else {
                        // 未完成：底层轨道环 (360°)
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )

                        // 剩余任务进度弧 (按警示色展示)
                        if (animatedSweep > 0f) {
                            drawArc(
                                color = urgencyColor,
                                startAngle = -90f,
                                sweepAngle = animatedSweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }
                    }
                }

                // 2.2 中央文字内容展示
                if (isPendingUpload) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "待批改",
                            color = Color(0xFFF59E0B),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "已听完",
                            color = subTextColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "$remainingPercent%",
                            color = urgencyColor,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val bottomText = if (baselineTotal > 0) "剩 $remainingCount/$baselineTotal 词" else "$remainingCount 词"
                        Text(
                            text = bottomText,
                            color = subTextColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // 2.3 右下角圆形悬浮【分享】按钮 (直径 40.dp)
                val btnBg = if (isPendingUpload) {
                    if (isDark) Color(0xFF382711) else Color(0xFFFEF3C7)
                } else {
                    if (isDark) Color(0xFF262F44) else Color(0xFFEFF6FF)
                }
                val btnBorder = if (isPendingUpload) {
                    if (isDark) Color(0xFFF59E0B).copy(alpha = 0.4f) else Color(0xFFFDE68A)
                } else {
                    if (isDark) Color(0xFF3B4866) else Color(0xFFBFDBFE)
                }
                val btnTint = if (isPendingUpload) {
                    Color(0xFFD97706)
                } else {
                    if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(40.dp)
                        .shadow(3.dp, CircleShape)
                        .clip(CircleShape)
                        .background(btnBg)
                        .border(1.dp, btnBorder, CircleShape)
                        .clickable { onShareClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_share_node),
                        contentDescription = "分享",
                        tint = btnTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * 【复习】动态圆环任务倒计时卡片 (ReviewRingCard)
 * - 与今日完成 100% 对称，展示待复习错题的剩余量
 * - 两步闭环状态机控制：
 *   - 初始/无错题: 0% 暂无错题（灰色中立环，严禁未听写就擅自变绿打勾！）
 *   - 有错题待复习: 100%~75%红, 74%~50%粉, 49%~25%蓝, 24%~1%浅绿，显示百分比与词数
 *   - 听写完毕待批改 (DICTATED_PENDING_UPLOAD): 50% 琥珀橙色圆环，中央文字显示 "待批改 / 已听完"
 *   - 批改完成打卡 (UPLOADED_AND_COMPLETED): 隐去百分比和词数，1:1 复刻图 4 浅薄荷绿卡片 + 右下角翠绿大勾圆环
 * - 右下角悬浮圆形【播放】按钮 (40.dp)
 */
@Composable
private fun ReviewRingCard(
    modifier: Modifier = Modifier,
    stage: StudyCycleStage = StudyCycleStage.IDLE,
    totalCount: Int = 0,
    remainingCount: Int,
    remainingPercent: Int,
    isCompleted: Boolean,
    onClick: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val isPendingUpload = (stage == StudyCycleStage.DICTATED_PENDING_UPLOAD)

    if (isCompleted) {
        val completedBg = if (isDark) Color(0xFF132B24) else Color(0xFFE8F8EE)
        val completedBorder = if (isDark) Color(0xFF1B4D3E) else Color(0xFFA7F3D0)
        val completedTitleColor = if (isDark) Color(0xFF6EE7B7) else Color(0xFF065F46)
        val completedSubColor = if (isDark) Color(0xFF34D399) else Color(0xFF059669)

        Box(
            modifier = modifier
                .height(180.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(completedBg)
                .border(1.dp, completedBorder, RoundedCornerShape(20.dp))
                .clickable { onClick() }
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "复习",
                        color = completedTitleColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "今日错题已清空",
                        color = completedSubColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // 右下角 1:1 像素级复刻图 4 的大绿勾圆环
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    Canvas(modifier = Modifier.size(76.dp)) {
                        val strokePx = 6.dp.toPx()
                        val radius = (size.minDimension - strokePx) / 2f
                        val center = Offset(size.width / 2f, size.height / 2f)

                        drawCircle(
                            color = Color(0xFF10B981),
                            radius = radius,
                            center = center,
                            style = Stroke(width = strokePx)
                        )

                        val checkPath = Path().apply {
                            moveTo(size.width * 0.28f, size.height * 0.52f)
                            lineTo(size.width * 0.44f, size.height * 0.68f)
                            lineTo(size.width * 0.72f, size.height * 0.36f)
                        }
                        drawPath(
                            path = checkPath,
                            color = Color(0xFF10B981),
                            style = Stroke(
                                width = 7.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }
        }
        return
    }

    val cardBg = when {
        isPendingUpload -> if (isDark) Color(0xFF261D13) else Color(0xFFFFFBEB)
        else -> if (isDark) Color(0xFF1E2235) else Color.White
    }
    val cardBorder = when {
        isPendingUpload -> if (isDark) Color(0xFF6B4310) else Color(0xFFFDE68A)
        else -> if (isDark) Color(0xFF2E334D) else Color(0xFFE2E8F0)
    }
    val titleColor = when {
        isPendingUpload -> if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309)
        else -> if (isDark) Color.White else Color(0xFF1E293B)
    }
    val trackColor = if (isDark) Color(0xFF283650) else Color(0xFFF1F5F9)
    val subTextColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)

    val urgencyColor = when {
        isPendingUpload -> Color(0xFFF59E0B)
        totalCount == 0 -> subTextColor
        else -> getUrgencyColor(remainingPercent)
    }

    val targetSweep = when {
        isPendingUpload -> 180f
        totalCount == 0 -> 0f
        else -> (360f * (remainingPercent / 100f).coerceIn(0f, 1f))
    }
    val animatedSweep by animateFloatAsState(
        targetValue = targetSweep,
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "review_remaining_sweep"
    )

    Box(
        modifier = modifier
            .height(180.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. 左上角标题
            Text(
                text = "复习",
                color = titleColor,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 2. 中央圆环图表 + 右下角悬浮按钮 (40.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(104.dp)) {
                    val strokePx = 10.dp.toPx()
                    val padding = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                    val topLeft = Offset(padding, padding)

                    if (isPendingUpload) {
                        // 阶段一待批改：底层环 + 50% 琥珀橙色弧
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = Color(0xFFF59E0B),
                            startAngle = -90f,
                            sweepAngle = animatedSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    } else {
                        // 未完成：底层暗环 (360°)
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )

                        // 剩余任务进度弧 (按警示色展示)
                        if (totalCount > 0 && animatedSweep > 0f) {
                            drawArc(
                                color = urgencyColor,
                                startAngle = -90f,
                                sweepAngle = animatedSweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }
                    }
                }

                // 正中心动态文字
                if (isPendingUpload) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "待批改",
                            color = Color(0xFFF59E0B),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "已听完",
                            color = subTextColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (totalCount == 0) {
                            Text(
                                text = "0%",
                                color = subTextColor,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "暂无错题",
                                color = subTextColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        } else {
                            Text(
                                text = "$remainingPercent%",
                                color = urgencyColor,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val bottomReviewText = if (totalCount > 0) "剩 $remainingCount/$totalCount 词" else "$remainingCount 词"
                            Text(
                                text = bottomReviewText,
                                color = subTextColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // 右下角圆形悬浮【播放】按钮 (40.dp)
                val btnBg = if (isPendingUpload) {
                    if (isDark) Color(0xFF382711) else Color(0xFFFEF3C7)
                } else {
                    if (isDark) Color(0xFF262F44) else Color(0xFFEFF6FF)
                }
                val btnBorder = if (isPendingUpload) {
                    if (isDark) Color(0xFFF59E0B).copy(alpha = 0.4f) else Color(0xFFFDE68A)
                } else {
                    if (isDark) Color(0xFF3B4866) else Color(0xFFBFDBFE)
                }
                val btnTint = if (isPendingUpload) {
                    Color(0xFFD97706)
                } else {
                    if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(40.dp)
                        .shadow(3.dp, CircleShape)
                        .clip(CircleShape)
                        .background(btnBg)
                        .border(1.dp, btnBorder, CircleShape)
                        .clickable { onClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(15.dp)) {
                        val path = Path().apply {
                            moveTo(size.width * 0.25f, size.height * 0.15f)
                            lineTo(size.width * 0.85f, size.height * 0.50f)
                            lineTo(size.width * 0.25f, size.height * 0.85f)
                            close()
                        }
                        drawPath(path, color = btnTint)
                    }
                }
            }
        }
    }
}

/**
 * 分享今日词单文本到外部应用
 */
private fun shareTodayWords(context: Context, words: List<WordItem>) {
    if (words.isEmpty()) {
        Toast.makeText(context, "今日暂无可分享的推荐词单", Toast.LENGTH_SHORT).show()
        return
    }
    val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val sb = StringBuilder()
    sb.appendLine("# 今日完成词单 ($dateStr)")
    sb.appendLine("共 ${words.size} 词")
    sb.appendLine("---------------------------")
    words.forEachIndexed { index, item ->
        val pos = if (item.pos.isNotBlank()) "[${item.pos}] " else ""
        sb.appendLine("${index + 1}. ${item.word}  $pos${item.meaning}")
    }
    sb.appendLine("---------------------------")
    sb.appendLine("来自英语听写背诵 App")

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "今日完成词单 ($dateStr)")
        putExtra(Intent.EXTRA_TEXT, sb.toString())
    }
    context.startActivity(Intent.createChooser(intent, "分享今日词单"))
}

/**
 * 通用现代扁平毛玻璃操作行 (无粗糙 Emoji，搭载浅蓝微光矢量图标)
 */
@Composable
private fun HubActionRow(
    iconRes: Int,
    iconTint: Color = Color(0xFF38BDF8),
    iconBgColor: Color = Color(0xFF38BDF8).copy(alpha = 0.15f),
    title: String,
    subtitle: String? = null,
    trailingText: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconBgColor)
                    .border(1.dp, iconTint.copy(alpha = 0.35f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = title,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = CardHighlight,
                border = BorderStroke(0.6.dp, CardBorder)
            ) {
                Text(
                    text = trailingText,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                painter = painterResource(id = R.drawable.ic_arrow_right),
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}
