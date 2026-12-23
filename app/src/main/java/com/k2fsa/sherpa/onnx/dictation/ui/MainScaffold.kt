package com.k2fsa.sherpa.onnx.dictation.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSurfaceDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGold
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.R
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine
import com.k2fsa.sherpa.onnx.dictation.engine.ExternalTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine
import com.k2fsa.sherpa.onnx.dictation.engine.OfflineDictionaryEngine
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.PromptTemplatesRepository
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.repository.DictationHistoryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.LexiconDatabaseRepository
import com.k2fsa.sherpa.onnx.dictation.repository.NetworkAudioSettingsRepository
import com.k2fsa.sherpa.onnx.dictation.repository.ReadingMistakeRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordVisualRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.screens.AiErrorImportScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.BasicGrammarScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.DashboardScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.DataOverviewScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.DatabaseSettingsScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.DictationPlayerScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.DisplaySettingsScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.DualTrackStudyScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.DualTrackStudySnapshotCache
import com.k2fsa.sherpa.onnx.dictation.ui.screens.ErrorNotebookScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.GeneralSettingsScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.ImportWordbookScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.LearnedWordsListScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.MasteryFinalCheckScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.NetworkAuditSettingsScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.SettingsHubScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.TemplateManagementScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.TodayReviewScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.TtsModelSettingsScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.WordListScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.WordbookHubScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.WordbookHubSnapshotCache
import com.k2fsa.sherpa.onnx.dictation.ui.screens.ReadingQuizSettingsScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.StudyHabitPlanScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.WordSearchScreen
import com.k2fsa.sherpa.onnx.dictation.ui.screens.WordbookTransferScreen
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
import com.k2fsa.sherpa.onnx.dictation.ui.theme.BottomNavBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import kotlinx.coroutines.launch

data class DictationSessionPayload(
    val config: DictationConfig,
    val words: List<WordItem>,
    val title: String,
    val startIndex: Int = 0,
    val allWords: List<WordItem> = words,
    val sessionMode: String = "SEQUENTIAL"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScaffold(repository: WordbookRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allWordbooks by repository.wordbooksFlow.collectAsState()
    val currentWordbook by repository.currentWordbookFlow.collectAsState()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var activeWordListWordbook by remember { mutableStateOf<Wordbook?>(null) }
    var activeWordListTrackFilter by remember { mutableStateOf<String?>(null) }
    var isDualTrackSubPageOpen by remember { mutableStateOf(false) }
    var pendingReadingQuizLaunch by remember { mutableStateOf<Pair<String, List<WordItem>>?>(null) }
    var pendingReadingResume by remember { mutableStateOf(false) }
    var activeLearnedWordsTitle by remember { mutableStateOf<String?>(null) }
    var showSettingsHubScreen by remember { mutableStateOf(false) }
    var showVoiceSettingsScreen by remember { mutableStateOf(false) }
    var showNetworkAuditScreen by remember { mutableStateOf(false) }
    var showDatabaseSettingsScreen by remember { mutableStateOf(false) }
    var showDisplaySettingsScreen by remember { mutableStateOf(false) }
    var showGeneralSettingsScreen by remember { mutableStateOf(false) }
    var showReadingQuizSettingsScreen by remember { mutableStateOf(false) }
    var showStudyHabitPlanScreen by remember { mutableStateOf(false) }
    var showTemplateManagementScreen by remember { mutableStateOf(false) }
    var showImportWordbookScreen by remember { mutableStateOf(false) }
    var showWordbookTransferScreen by remember { mutableStateOf(false) }
    var showAiErrorImportScreen by remember { mutableStateOf(false) }
    var showDataOverviewScreen by remember { mutableStateOf(false) }
    var showTodayReviewScreen by remember { mutableStateOf(false) }
    var showErrorNotebookScreen by remember { mutableStateOf(false) }
    var showMasteryFinalCheckScreen by remember { mutableStateOf(false) }
    var showWordSearchScreen by remember { mutableStateOf(false) }
    var wordSearchInitialWord by remember { mutableStateOf<String?>(null) }
    var wordSearchLaunchKey by remember { mutableLongStateOf(0L) }
    var showBasicGrammarScreen by remember { mutableStateOf(false) }

    fun openWordDictionary(initialWord: String? = null) {
        wordSearchInitialWord = initialWord?.trim()?.takeIf { it.isNotEmpty() }
        wordSearchLaunchKey = System.nanoTime()
        showWordSearchScreen = true
    }

    // 听写会话状态 (配置, 词表, 标题, 起始索引)
    var activeDictationSession by remember { mutableStateOf<DictationSessionPayload?>(null) }

    // 并行初始化词书、听写历史、TTS 引擎、离线词典与双数据库，避免串行排队卡住首屏
    LaunchedEffect(Unit) {
        NetworkAudioSettingsRepository.initialize(context)
        ExternalTtsEngineManager.preloadFast(context)
        // 先同步创建 SQLite Helper（极轻量），消除 warmUp 启动瞬间 dbHelper == null 返回空列表的竞态
        LexiconSqliteEngine.initialize(context)
        launch(kotlinx.coroutines.Dispatchers.IO) { repository.initialize() }
        launch(kotlinx.coroutines.Dispatchers.IO) { DictationHistoryRepository.initialize(context) }
        launch(kotlinx.coroutines.Dispatchers.IO) { ReadingMistakeRepository.initialize(context) }
        launch(kotlinx.coroutines.Dispatchers.IO) { PromptTemplatesRepository.initialize(context) }
        launch(kotlinx.coroutines.Dispatchers.IO) { OfflineDictionaryEngine.init(context) }
        launch(kotlinx.coroutines.Dispatchers.IO) { LexiconDatabaseRepository.initialize(context) }
        launch(kotlinx.coroutines.Dispatchers.IO) { WordVisualRepository.initialize(context) }
        launch(kotlinx.coroutines.Dispatchers.IO) {
            com.k2fsa.sherpa.onnx.dictation.engine.TtsPlaybackCoordinator.initialize(context)
            ExternalTtsEngineManager.initEngine(context)
        }
    }

    // 预热「听写」与「词书(R轨)」首页数字快照：先走快路径出首帧，再后台错峰构建答题干扰池
    LaunchedEffect(currentWordbook?.id, currentWordbook?.totalWords, allWordbooks.size) {
        if (currentWordbook != null) {
            launch(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { WordbookHubSnapshotCache.warmUp(context, repository) }
            }
            launch(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val fastSnap = DualTrackStudySnapshotCache.warmUpFast(repository)
                    if (fastSnap.wordbookId.isNotBlank()) {
                        kotlinx.coroutines.delay(250L)
                        DualTrackStudySnapshotCache.warmUpDistractorPools(
                            repository = repository,
                            wordbookId = fastSnap.wordbookId,
                            bookWords = fastSnap.allWords,
                            globalReadingWords = fastSnap.globalReadingWords
                        )
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        if (showAiErrorImportScreen) {
            // 错题导入与 AI 批改中心
            AiErrorImportScreen(
                repository = repository,
                onBack = { showAiErrorImportScreen = false },
                onStartReviewSession = { wordsTextList ->
                    scope.launch {
                        val currentWbId = repository.currentWordbookFlow.value?.id ?: ""
                        var words = repository.getWordsByText(currentWbId, wordsTextList)
                        if (words.size < wordsTextList.size) {
                            val missing = wordsTextList.filter { text ->
                                words.none { it.word.equals(text, ignoreCase = true) }
                            }.map { text ->
                                WordItem(word = text, meaning = "复习错词", chapterId = "", chapterName = "AI错题复习")
                            }
                            words = words + missing
                        }
                        showAiErrorImportScreen = false
                        activeDictationSession = DictationSessionPayload(
                            config = DictationConfig(),
                            words = words,
                            title = "错题复习听写",
                            startIndex = 0
                        )
                    }
                },
                onStartDictation = { config, words, title ->
                    showAiErrorImportScreen = false
                    activeDictationSession = DictationSessionPayload(
                        config = config,
                        words = words,
                        title = title,
                        startIndex = 0
                    )
                }
            )
        } else if (showDataOverviewScreen) {
            // 模块七：全屏【我的数据 - 概览】详情页
            DataOverviewScreen(
                repository = repository,
                onBack = { showDataOverviewScreen = false },
                onStartDictation = { config, words, title ->
                    showDataOverviewScreen = false
                    activeDictationSession = DictationSessionPayload(
                        config = config,
                        words = words,
                        title = title,
                        startIndex = 0
                    )
                }
            )
        } else if (showTodayReviewScreen) {
            // 全屏【今日错题多批次复习】新界面
            TodayReviewScreen(
                repository = repository,
                onBack = { showTodayReviewScreen = false },
                onStartReviewDictation = { config, words, title ->
                    showTodayReviewScreen = false
                    activeDictationSession = DictationSessionPayload(
                        config = config,
                        words = words,
                        title = title,
                        startIndex = 0,
                        sessionMode = "DAILY_TASK"
                    )
                },
                onOpenAiErrorImport = {
                    showTodayReviewScreen = false
                    showAiErrorImportScreen = true
                }
            )
        } else if (showErrorNotebookScreen) {
            // 全屏【错与记 (错题总库)】新界面
            ErrorNotebookScreen(
                repository = repository,
                onBack = { showErrorNotebookScreen = false },
                onStartDictation = { config, words, title ->
                    showErrorNotebookScreen = false
                    activeDictationSession = DictationSessionPayload(
                        config = config,
                        words = words,
                        title = title,
                        startIndex = 0,
                        sessionMode = "SEQUENTIAL"
                    )
                }
            )
        } else if (showMasteryFinalCheckScreen) {
            // 全屏【熟词终检】全新独立界面
            MasteryFinalCheckScreen(
                repository = repository,
                onBack = { showMasteryFinalCheckScreen = false },
                onStartDictation = { config, words, title ->
                    showMasteryFinalCheckScreen = false
                    activeDictationSession = DictationSessionPayload(
                        config = config,
                        words = words,
                        title = title,
                        startIndex = 0,
                        sessionMode = "FINAL_MASTERY_CHECK"
                    )
                }
            )
        } else if (activeDictationSession != null) {
            val session = activeDictationSession!!
            DictationPlayerScreen(
                wordbookId = activeWordListWordbook?.id ?: repository.currentWordbookFlow.value?.id ?: "",
                words = session.words,
                allWords = session.allWords,
                initialConfig = session.config,
                repository = repository,
                sessionTitle = session.title,
                sessionMode = session.sessionMode,
                startIndex = session.startIndex,
                onExit = {
                    activeDictationSession = null
                },
                onOpenAiGrading = {
                    activeDictationSession = null
                    showAiErrorImportScreen = true
                }
            )
        } else if (activeLearnedWordsTitle != null) {
            // 【今日已学】与【全部已学】双栏现代学习词表（传入 null 以囊括当前词书与已删词书 DB 永久学习历史）
            LearnedWordsListScreen(
                screenTitle = activeLearnedWordsTitle!!,
                wordbook = null,
                repository = repository,
                onBack = { activeLearnedWordsTitle = null },
                onStartDictationSession = { config, words, startIndex, allWords, sessionMode ->
                    val title = "${activeLearnedWordsTitle}听写"
                    activeLearnedWordsTitle = null
                    activeDictationSession = DictationSessionPayload(
                        config = config,
                        words = words,
                        title = title,
                        startIndex = startIndex,
                        allWords = allWords,
                        sessionMode = sessionMode
                    )
                }
            )
        } else if (activeWordListWordbook != null) {
            // 词书详情与章节列表页 (实时订阅最新词书章节，防止增量更新后读取旧快照)
            val liveWordbook = allWordbooks.find { it.id == activeWordListWordbook?.id } ?: activeWordListWordbook!!
            var readingResumeRefreshTick by remember { mutableIntStateOf(0) }
            val readingResumeSummary = remember(liveWordbook.id, activeWordListTrackFilter, readingResumeRefreshTick) {
                if (activeWordListTrackFilter != DualTrackQuizEngine.TRACK_READ) {
                    null
                } else {
                    val cp = DualTrackQuizEngine.getReadingCheckpoint(context, liveWordbook.id)
                    if (cp == null) {
                        null
                    } else {
                        val curRemain = cp.remainingWordIds.size
                        val nextRemain = cp.nextBatchesWordIds.size
                        val stageText = if (cp.stage == 2) "汉译英" else "英译汉"
                        when {
                            curRemain > 0 -> {
                                val total = cp.totalBatchCount.coerceAtLeast(cp.completedInBatch + curRemain)
                                "上次阅读未完 · $stageText 剩 $curRemain 词 (${cp.completedInBatch}/$total)"
                            }
                            nextRemain > 0 -> "上次阅读未完 · 还有 $nextRemain 词待续"
                            else -> null
                        }
                    }
                }
            }
            WordListScreen(
                wordbook = liveWordbook,
                repository = repository,
                onBack = {
                    activeWordListWordbook = null
                    activeWordListTrackFilter = null
                    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { DualTrackStudySnapshotCache.warmUp(repository) }
                    }
                },
                onStartDictationSession = { config, words, startIndex, allWords, sessionMode ->
                    activeDictationSession = DictationSessionPayload(
                        config = config,
                        words = words,
                        title = liveWordbook.title ?: "章节听写",
                        startIndex = startIndex,
                        allWords = allWords,
                        sessionMode = sessionMode
                    )
                },
                trackFilter = activeWordListTrackFilter,
                onStartReadingQuiz = { title, words ->
                    activeWordListWordbook = null
                    activeWordListTrackFilter = null
                    selectedTab = 2
                    pendingReadingQuizLaunch = title to words
                },
                proxyResumeSummary = readingResumeSummary,
                onResumeProxySession = if (activeWordListTrackFilter == DualTrackQuizEngine.TRACK_READ) {
                    {
                        activeWordListWordbook = null
                        activeWordListTrackFilter = null
                        selectedTab = 2
                        pendingReadingResume = true
                    }
                } else null,
                onClearProxySession = if (activeWordListTrackFilter == DualTrackQuizEngine.TRACK_READ) {
                    {
                        DualTrackQuizEngine.clearReadingCheckpoint(context, liveWordbook.id)
                        readingResumeRefreshTick += 1
                        scope.launch {
                            repository.clearPendingStage1Flags(
                                wordbookId = liveWordbook.id,
                                clearWriteProxy = false,
                                clearReadStage1 = true
                            )
                            readingResumeRefreshTick += 1
                        }
                        android.widget.Toast.makeText(context, "已移除未完成的阅读进度", android.widget.Toast.LENGTH_SHORT).show()
                    }
                } else null,
                onOpenWordDictionary = { word -> openWordDictionary(word) }
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(DarkBackground)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    when (selectedTab) {
                        0 -> DashboardScreen(
                            repository = repository,
                            onOpenWordbookDetail = { wb ->
                                activeWordListTrackFilter = null
                                activeWordListWordbook = wb
                            },
                            onOpenSettingsHub = { showSettingsHubScreen = true },
                            onOpenImportWordbook = { showImportWordbookScreen = true },
                            onOpenDataOverview = { showDataOverviewScreen = true },
                            onOpenWordbookTransfer = { showWordbookTransferScreen = true },
                            onOpenWordSearch = { openWordDictionary(null) },
                            onOpenBasicGrammar = { showBasicGrammarScreen = true }
                        )
                        1 -> WordbookHubScreen(
                            repository = repository,
                            onOpenWordbookDetail = { wb ->
                                activeWordListTrackFilter = DualTrackQuizEngine.TRACK_WRITE
                                activeWordListWordbook = wb
                            },
                            onStartDictationSession = { config, words, title ->
                                val mode = if (title.contains("今日完成") || title == "今日完成" || title.contains("复习")) "DAILY_TASK" else "SEQUENTIAL"
                                activeDictationSession = DictationSessionPayload(
                                    config = config,
                                    words = words,
                                    title = title,
                                    startIndex = 0,
                                    sessionMode = mode
                                )
                            },
                            onOpenAiErrorImport = {
                                showAiErrorImportScreen = true
                            },
                            onOpenTodayLearned = {
                                activeLearnedWordsTitle = "今日已学"
                            },
                            onOpenAllLearned = {
                                activeLearnedWordsTitle = "全部已学"
                            },
                            onOpenTodayReview = {
                                showTodayReviewScreen = true
                            },
                            onOpenErrorNotebook = {
                                showErrorNotebookScreen = true
                            },
                            onOpenMasteryFinalCheck = {
                                showMasteryFinalCheckScreen = true
                            }
                        )
                        2 -> DualTrackStudyScreen(
                            repository = repository,
                            onOpenReadingWordList = { wb ->
                                activeWordListTrackFilter = DualTrackQuizEngine.TRACK_READ
                                activeWordListWordbook = wb
                            },
                            onStartDictationSession = { config, words, title ->
                                activeDictationSession = DictationSessionPayload(
                                    config = config,
                                    words = words,
                                    title = title,
                                    startIndex = 0,
                                    sessionMode = "SEQUENTIAL"
                                )
                            },
                            externalQuizLaunch = pendingReadingQuizLaunch,
                            onConsumeExternalQuizLaunch = { pendingReadingQuizLaunch = null },
                            externalResumeReading = pendingReadingResume,
                            onConsumeExternalResumeReading = { pendingReadingResume = false },
                            onFullScreenSubPageChange = { isDualTrackSubPageOpen = it },
                            onOpenWordDictionary = { word -> openWordDictionary(word) }
                        )
                    }
                }

                if (!(selectedTab == 2 && isDualTrackSubPageOpen)) {
                    FloatingCapsuleBottomDock(
                        selectedTab = selectedTab,
                        onSelectTab = { nextTab ->
                            selectedTab = nextTab
                            if (nextTab != 2) {
                                isDualTrackSubPageOpen = false
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(
                                WindowInsets.navigationBars.union(WindowInsets.navigationBarsIgnoringVisibility)
                            )
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                }
            }
        }

        // 1. 设置中心二级分发页平滑推入 / 推出动画
        AnimatedVisibility(
            visible = showSettingsHubScreen,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            SettingsHubScreen(
                repository = repository,
                onBack = { showSettingsHubScreen = false },
                onNavigateToVoiceSettings = { showVoiceSettingsScreen = true },
                onNavigateToNetworkAudit = { showNetworkAuditScreen = true },
                onNavigateToDatabaseSettings = { showDatabaseSettingsScreen = true },
                onNavigateToDisplaySettings = { showDisplaySettingsScreen = true },
                onNavigateToGeneralSettings = { showGeneralSettingsScreen = true },
                onNavigateToReadingQuizSettings = { showReadingQuizSettingsScreen = true },
                onNavigateToStudyHabitPlan = { showStudyHabitPlanScreen = true },
                onNavigateToTemplateManagement = { showTemplateManagementScreen = true }
            )
        }

        // 1.0 联网审查与自定义页平滑推入 / 推出动画
        AnimatedVisibility(
            visible = showNetworkAuditScreen,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            NetworkAuditSettingsScreen(
                onBack = { showNetworkAuditScreen = false }
            )
        }

        // 1.3 样例管理与 AI Agent 提示词页平滑推入 / 推出动画
        AnimatedVisibility(
            visible = showTemplateManagementScreen,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            TemplateManagementScreen(
                onBack = { showTemplateManagementScreen = false }
            )
        }

        // 1.1 显示设置页平滑推入 / 推出动画
        AnimatedVisibility(
            visible = showDisplaySettingsScreen,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            DisplaySettingsScreen(
                onBack = { showDisplaySettingsScreen = false }
            )
        }

        // 1.2 通用设置页平滑推入 / 推出动画
        AnimatedVisibility(
            visible = showGeneralSettingsScreen,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            GeneralSettingsScreen(
                repository = repository,
                onBack = { showGeneralSettingsScreen = false }
            )
        }

        // 1.25 阅读与代刷设置页平滑推入 / 推出动画
        AnimatedVisibility(
            visible = showReadingQuizSettingsScreen,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            ReadingQuizSettingsScreen(
                repository = repository,
                onBack = { showReadingQuizSettingsScreen = false }
            )
        }

        // 1.26 学习习惯与计划页（v2.0 客观行为日志导出与复制）
        AnimatedVisibility(
            visible = showStudyHabitPlanScreen,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            StudyHabitPlanScreen(
                repository = repository,
                onBack = { showStudyHabitPlanScreen = false }
            )
        }

        // 2. 语音与模型设置页水平平滑推入 / 推出动画
        AnimatedVisibility(
            visible = showVoiceSettingsScreen,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            TtsModelSettingsScreen(
                onBack = { showVoiceSettingsScreen = false }
            )
        }

        // 3. 词典与数据库设置页平滑推入 / 推出动画
        AnimatedVisibility(
            visible = showDatabaseSettingsScreen,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            DatabaseSettingsScreen(
                repository = repository,
                onBack = { showDatabaseSettingsScreen = false }
            )
        }

        // 4. 全屏词书导入页平滑推入 / 推出动画
        AnimatedVisibility(
            visible = showImportWordbookScreen,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            ImportWordbookScreen(
                repository = repository,
                onBack = { showImportWordbookScreen = false },
                onImportSuccess = { newWb ->
                    showImportWordbookScreen = false
                    activeWordListWordbook = newWb
                }
            )
        }

        // 5. 全屏词书转移页平滑推入 / 推出动画
        AnimatedVisibility(
            visible = showWordbookTransferScreen,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            WordbookTransferScreen(
                repository = repository,
                onBack = { showWordbookTransferScreen = false },
                onOpenTargetWordbook = { targetWb ->
                    showWordbookTransferScreen = false
                    scope.launch {
                        repository.setCurrentWordbook(targetWb.id)
                    }
                    activeWordListWordbook = targetWb
                }
            )
        }

        // 6. 全屏单词搜索与家族树/形近词词典页（零垂直位移纯淡入，避免与软键盘弹起叠加造成下沉上浮）
        AnimatedVisibility(
            visible = showWordSearchScreen,
            enter = fadeIn(animationSpec = tween(durationMillis = 150)),
            exit = fadeOut(animationSpec = tween(durationMillis = 120)),
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            WordSearchScreen(
                repository = repository,
                initialWord = wordSearchInitialWord,
                launchKey = wordSearchLaunchKey,
                onBack = {
                    showWordSearchScreen = false
                }
            )
        }

        // 7. 全屏「基础英语知识 · 英语语法基础全览」纯原生交互式语法界面
        AnimatedVisibility(
            visible = showBasicGrammarScreen,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            BasicGrammarScreen(
                onBack = { showBasicGrammarScreen = false }
            )
        }
    }
}

@Composable
private fun FloatingCapsuleBottomDock(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalAppColors.current.isDark
    val dockBg = if (isDark) Color(0xFF1B1A18) else Color(0xFFFFFFFF)
    val dockBorder = if (isDark) Color(0xFF2B2926) else Color(0xFFE7E2D9)
    val indicatorBg = if (isDark) Color(0xFFF5F2EC) else Color(0xFF181715)
    val activeContentColor = if (isDark) Color(0xFF11100F) else Color.White
    val inactiveContentColor = if (isDark) Color(0xFF9E988E) else Color(0xFF6E6A63)
    val capsuleShape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(capsuleShape)
            .background(dockBg)
            .border(1.dp, dockBorder, capsuleShape)
            .padding(4.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val tabWidth = maxWidth / 3
            val indicatorOffset by animateDpAsState(
                targetValue = tabWidth * selectedTab,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                label = "dock_indicator_offset"
            )

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(tabWidth)
                    .fillMaxHeight()
                    .clip(capsuleShape)
                    .background(indicatorBg)
            )

            Row(modifier = Modifier.fillMaxSize()) {
                val tabs = listOf(
                    Triple(0, R.drawable.ic_nav_home, "仪表盘"),
                    Triple(1, R.drawable.ic_dictation_pen, "听写"),
                    Triple(2, R.drawable.ic_nav_book, "词书")
                )
                tabs.forEach { (index, iconRes, label) ->
                    val isSelected = selectedTab == index
                    val contentColor = if (isSelected) activeContentColor else inactiveContentColor
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(capsuleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelectTab(index) },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(id = iconRes),
                            contentDescription = label,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = label,
                            color = contentColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
