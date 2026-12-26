package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.engine.DistractorSessionTracker
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuestion
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine
import com.k2fsa.sherpa.onnx.dictation.engine.FocusLockManager
import com.k2fsa.sherpa.onnx.dictation.engine.QuickWordPeekResult
import com.k2fsa.sherpa.onnx.dictation.engine.QuizDistractorPools
import com.k2fsa.sherpa.onnx.dictation.engine.ReadingProxyCheckpoint
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.WordFamilyAndConfusableEngine
import com.k2fsa.sherpa.onnx.dictation.ui.components.PhraseInteractiveWordFlow
import com.k2fsa.sherpa.onnx.dictation.ui.components.QuickWordPeekBubble
import com.k2fsa.sherpa.onnx.dictation.model.ChapterInfo
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.DisplaySettingsRepository
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.WordListFilterStateStore
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.repository.ChoiceSessionPayload
import com.k2fsa.sherpa.onnx.dictation.repository.ChoiceSessionTelemetryTracker
import com.k2fsa.sherpa.onnx.dictation.repository.ReadingMistakeRepository
import com.k2fsa.sherpa.onnx.dictation.repository.StudyTelemetryConstants
import com.k2fsa.sherpa.onnx.dictation.repository.StudyTelemetryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private data class ReadingHubPalette(
    val isDark: Boolean,
    val pageBg: Color,
    val surface: Color,
    val subtle: Color,
    val border: Color,
    val heroBg: Color,
    val heroBorder: Color,
    val heroDivider: Color,
    val heroTrack: Color,
    val heroText: Color,
    val heroMuted: Color,
    val ink: Color,
    val inkSec: Color,
    val inkMuted: Color,
    val gold: Color,
    val goldSoft: Color,
    val goldBorder: Color,
    val goldInk: Color,
    val green: Color,
    val greenSoft: Color,
    val greenBorder: Color,
    val greenInk: Color,
    val red: Color,
    val redSoft: Color,
    val redBorder: Color,
    val switchOff: Color
)

@Composable
private fun rememberReadingHubPalette(): ReadingHubPalette {
    val isDark = LocalAppColors.current.isDark
    return remember(isDark) {
        if (isDark) {
            ReadingHubPalette(
                isDark = true,
                pageBg = Color(0xFF11100E),
                surface = Color(0xFF1A1916),
                subtle = Color(0xFF24221E),
                border = Color(0xFF2D2A24),
                heroBg = Color(0xFF1E1C19),
                heroBorder = Color(0xFF332F28),
                heroDivider = Color(0xFF2C2923),
                heroTrack = Color(0xFF2E2B25),
                heroText = Color(0xFFF3EFE6),
                heroMuted = Color(0xFF8E877B),
                ink = Color(0xFFF3EFE6),
                inkSec = Color(0xFF8E877B),
                inkMuted = Color(0xFF6E685E),
                gold = Color(0xFFD49E45),
                goldSoft = Color(0xFF2B2318),
                goldBorder = Color(0xFF4D3D26),
                goldInk = Color(0xFF141311),
                green = Color(0xFF4E9A74),
                greenSoft = Color(0xFF1B2B22),
                greenBorder = Color(0xFF2C4A3A),
                greenInk = Color(0xFF11100E),
                red = Color(0xFFD96052),
                redSoft = Color(0xFF2E1D1B),
                redBorder = Color(0xFF4D2B27),
                switchOff = Color(0xFF3A3630)
            )
        } else {
            ReadingHubPalette(
                isDark = false,
                pageBg = Color(0xFFF6F2EA),
                surface = Color(0xFFFFFFFF),
                subtle = Color(0xFFEFEAE0),
                border = Color(0xFFE5DEC9),
                heroBg = Color(0xFF171614),
                heroBorder = Color(0xFF2A2824),
                heroDivider = Color(0xFF292621),
                heroTrack = Color(0xFF2C2924),
                heroText = Color(0xFFF6F2EA),
                heroMuted = Color(0xFF9C9488),
                ink = Color(0xFF141311),
                inkSec = Color(0xFF787166),
                inkMuted = Color(0xFF9C9488),
                gold = Color(0xFFC89238),
                goldSoft = Color(0xFFF8EFE0),
                goldBorder = Color(0xFFE5D1B0),
                goldInk = Color(0xFF141311),
                green = Color(0xFF2E6F4E),
                greenSoft = Color(0xFFEAF3EE),
                greenBorder = Color(0xFFC4DEC9),
                greenInk = Color(0xFFFFFFFF),
                red = Color(0xFFB84233),
                redSoft = Color(0xFFF9ECEA),
                redBorder = Color(0xFFE8C5C0),
                switchOff = Color(0xFFD9D2C4)
            )
        }
    }
}

private enum class ReadingTabPage {
    HOME,
    STEP1_DRILL,
    STEP2_DRILL,
    FINAL_CHECK,
    ERRORS,
    PROGRESS_DETAIL,
    W_PROXY_WORDBOOK,
    W_PROXY_STEP1,
    W_PROXY_STEP2
}

private enum class DrillTrackMode {
    R_TRACK,
    PROXY_MIXED
}

private enum class FinalCheckDayScope {
    ALL,
    DAY2,
    DAY3
}

private data class Step1SessionSpec(
    val key: Long,
    val title: String,
    val words: List<WordItem>,
    val isMistakeReview: Boolean = false,
    val initialPassedIds: Set<String> = emptySet(),
    val initialPassedWords: List<WordItem> = emptyList(),
    val initialFailedIds: Set<String> = emptySet(),
    val initialCompletedCount: Int = 0,
    val initialBatchTotal: Int = words.size
)

private data class Step2ProxySessionSpec(
    val key: Long,
    val words: List<WordItem>,
    val initialCompletedCount: Int = 0,
    val initialBatchTotal: Int = words.size,
    val preserveOrder: Boolean = false
)

private data class QuizHistoryItem(
    val word: WordItem,
    val question: DualTrackQuestion,
    val selectedIdx: Int,
    val isCorrect: Boolean,
    val isTimeout: Boolean,
    val feedbackText: String,
    val stageBadge: String? = null,
    val phaseBadge: String? = null
)

internal data class DualTrackStudySnapshot(
    val wordbookId: String,
    val allWords: List<WordItem> = emptyList(),
    val globalReadingWords: List<WordItem> = emptyList(),
    val crossBookWords: List<WordItem> = emptyList(),
    val preparedPools: QuizDistractorPools? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

internal data class DualTrackHomeSummary(
    val wordbookId: String,
    val bookTitle: String = "",
    val heroPct: Int = 0,
    val heroReviewTitle: String = "",
    val heroReviewSubtitle: String = "",
    val activeMistakeUniqueCount: Int = 0,
    val readingChaptersCount: Int = 0,
    val unfinishedReadingUnitCount: Int = 0,
    val allActiveReadingBookCount: Int = 0,
    val allReadingBookRatio: Float = 0f,
    val allReadingWordsCount: Int = 0,
    val dueD2Count: Int = 0,
    val frozenD2Count: Int = 0,
    val dueD3Count: Int = 0,
    val frozenD3Count: Int = 0,
    val timerSec: Int = 0,
    val todayStudiedRCount: Int = 0,
    val masteredRCount: Int = 0,
    val writeUnmasteredCount: Int = 0,
    val activeProxyResumeRemainingCount: Int = 0,
    val activeReadingResumeSummary: String? = null,
    val updatedAtMs: Long = 0L
)

internal object DualTrackStudySnapshotCache {
    private const val SUMMARY_PREFS = "dual_track_home_summary_prefs"
    private val summaryGson = Gson()
    private val summaryCacheByBookId = ConcurrentHashMap<String, DualTrackHomeSummary>()
    private val cachedByBookId = ConcurrentHashMap<String, DualTrackStudySnapshot>()
    private val cacheScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val warmUpLock = Mutex()
    private val inFlightFast = HashMap<String, Deferred<DualTrackStudySnapshot>>()
    private val inFlightPools = HashMap<String, Deferred<QuizDistractorPools>>()

    @Volatile
    private var lastGlobalReadingWords: List<WordItem> = emptyList()

    @Volatile
    private var lastCrossBookWords: List<WordItem> = emptyList()

    @Volatile
    private var lastPreparedPools: QuizDistractorPools? = null

    fun getHomeSummary(context: Context, wordbookId: String?): DualTrackHomeSummary? {
        if (wordbookId.isNullOrBlank()) return null
        summaryCacheByBookId[wordbookId]?.let { return it }
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(SUMMARY_PREFS, Context.MODE_PRIVATE)
            val json = prefs.getString("summary_$wordbookId", null) ?: return null
            val parsed = summaryGson.fromJson(json, DualTrackHomeSummary::class.java) ?: return null
            if (parsed.wordbookId == wordbookId) {
                summaryCacheByBookId[wordbookId] = parsed
                parsed
            } else {
                null
            }
        }.getOrNull()
    }

    fun saveHomeSummary(context: Context, summary: DualTrackHomeSummary) {
        if (summary.wordbookId.isBlank()) return
        summaryCacheByBookId[summary.wordbookId] = summary
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(SUMMARY_PREFS, Context.MODE_PRIVATE)
            prefs.edit()
                .putString("summary_${summary.wordbookId}", summaryGson.toJson(summary))
                .apply()
        }
    }

    fun invalidate(wordbookId: String? = null) {
        if (wordbookId.isNullOrBlank()) {
            cachedByBookId.clear()
            summaryCacheByBookId.clear()
            lastGlobalReadingWords = emptyList()
            lastCrossBookWords = emptyList()
            lastPreparedPools = null
        } else {
            cachedByBookId.remove(wordbookId)
            summaryCacheByBookId.remove(wordbookId)
        }
    }

    fun get(wordbookId: String?): DualTrackStudySnapshot? {
        if (!wordbookId.isNullOrBlank()) {
            cachedByBookId[wordbookId]?.let { return it }
        }
        val fallbackGlobal = lastGlobalReadingWords
        val fallbackCross = lastCrossBookWords
        return if (fallbackGlobal.isNotEmpty() || fallbackCross.isNotEmpty()) {
            DualTrackStudySnapshot(
                wordbookId = wordbookId.orEmpty(),
                allWords = emptyList(),
                globalReadingWords = fallbackGlobal,
                crossBookWords = fallbackCross,
                preparedPools = lastPreparedPools
            )
        } else {
            null
        }
    }

    fun update(
        wordbookId: String,
        allWords: List<WordItem>,
        globalReadingWords: List<WordItem>,
        crossBookWords: List<WordItem> = lastCrossBookWords,
        preparedPools: QuizDistractorPools? = cachedByBookId[wordbookId]?.preparedPools ?: lastPreparedPools
    ) {
        val snap = DualTrackStudySnapshot(
            wordbookId = wordbookId,
            allWords = allWords,
            globalReadingWords = globalReadingWords,
            crossBookWords = crossBookWords,
            preparedPools = preparedPools,
            timestampMs = System.currentTimeMillis()
        )
        if (wordbookId.isNotBlank()) {
            cachedByBookId[wordbookId] = snap
        }
        lastGlobalReadingWords = globalReadingWords
        lastCrossBookWords = crossBookWords
        if (preparedPools != null) lastPreparedPools = preparedPools
    }

    fun updateBookWordsOnly(wordbookId: String, allWords: List<WordItem>) {
        if (wordbookId.isBlank()) return
        val existing = cachedByBookId[wordbookId]
        val existingGlobal = existing?.globalReadingWords ?: lastGlobalReadingWords
        val existingCross = existing?.crossBookWords ?: lastCrossBookWords
        val existingPrepared = existing?.preparedPools ?: lastPreparedPools
        update(wordbookId, allWords, existingGlobal, existingCross, existingPrepared)
    }

    /**
     * Stage 1 快路径（在途任务去重）：仅拉取当前词书 + 全局阅读池 + 全局打回词，单次扫描 DB，绝不阻塞首页渲染干扰池
     */
    suspend fun warmUpFast(repository: WordbookRepository): DualTrackStudySnapshot {
        val wbId = repository.currentWordbookFlow.value?.id.orEmpty()
        val deferred = warmUpLock.withLock {
            inFlightFast[wbId]?.takeIf { it.isActive } ?: cacheScope.async {
                try {
                    val fast = repository.loadDualTrackFastData(wbId)
                    val existing = if (wbId.isNotBlank()) cachedByBookId[wbId] else null
                    val snap = DualTrackStudySnapshot(
                        wordbookId = wbId,
                        allWords = fast.bookWords,
                        globalReadingWords = fast.globalReadingWords,
                        crossBookWords = existing?.crossBookWords ?: lastCrossBookWords,
                        preparedPools = existing?.preparedPools ?: lastPreparedPools,
                        timestampMs = System.currentTimeMillis()
                    )
                    if (wbId.isNotBlank()) {
                        cachedByBookId[wbId] = snap
                    }
                    lastGlobalReadingWords = fast.globalReadingWords
                    snap
                } finally {
                    warmUpLock.withLock { inFlightFast.remove(wbId) }
                }
            }.also { inFlightFast[wbId] = it }
        }
        return deferred.await()
    }

    /**
     * Stage 2 后台慢路径（在途任务去重）：拉取跨书干扰池并在 Default 线程预建三级干扰池索引
     */
    suspend fun warmUpDistractorPools(
        repository: WordbookRepository,
        wordbookId: String,
        bookWords: List<WordItem>,
        globalReadingWords: List<WordItem>
    ): QuizDistractorPools {
        val deferred = warmUpLock.withLock {
            inFlightPools[wordbookId]?.takeIf { it.isActive } ?: cacheScope.async {
                try {
                    val crossWords = repository.getAllCrossBookDistractorPool(
                        excludeWordbookId = wordbookId.ifBlank { null }
                    )
                    val preparedPools = withContext(Dispatchers.Default) {
                        val mergedTier2 = (crossWords + globalReadingWords)
                            .distinctBy { it.word.trim().lowercase(Locale.US) }
                        DualTrackQuizEngine.prepareDistractorPools(
                            primaryBookWords = bookWords,
                            crossBookWords = mergedTier2,
                            enableDbTier3 = true
                        )
                    }
                    val existing = if (wordbookId.isNotBlank()) cachedByBookId[wordbookId] else null
                    val updated = DualTrackStudySnapshot(
                        wordbookId = wordbookId,
                        allWords = existing?.allWords ?: bookWords,
                        globalReadingWords = existing?.globalReadingWords ?: globalReadingWords,
                        crossBookWords = crossWords,
                        preparedPools = preparedPools,
                        timestampMs = System.currentTimeMillis()
                    )
                    if (wordbookId.isNotBlank()) {
                        cachedByBookId[wordbookId] = updated
                    }
                    lastCrossBookWords = crossWords
                    lastPreparedPools = preparedPools
                    preparedPools
                } finally {
                    warmUpLock.withLock { inFlightPools.remove(wordbookId) }
                }
            }.also { inFlightPools[wordbookId] = it }
        }
        return deferred.await()
    }

    suspend fun warmUp(
        repository: WordbookRepository,
        includePools: Boolean = true
    ): DualTrackStudySnapshot {
        val fastSnap = warmUpFast(repository)
        if (!includePools) return fastSnap
        val pools = warmUpDistractorPools(
            repository = repository,
            wordbookId = fastSnap.wordbookId,
            bookWords = fastSnap.allWords,
            globalReadingWords = fastSnap.globalReadingWords
        )
        return cachedByBookId[fastSnap.wordbookId] ?: fastSnap.copy(preparedPools = pools)
    }
}

/**
 * 「词书」Tab 主入口（03 紧凑数据双格定稿 + R 轨 3 天防蒙闭环）
 * 严格隔离 W/R 轨：仅管 R 词（含 `|[R]` 长短语），全程纯点击选择、零手写。
 * 任何阶段答错或超时，统一重置进度打回 ①「在学词书」并记入 ④「错题集合」，绝不降级流向 W 听写池。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DualTrackStudyScreen(
    repository: WordbookRepository,
    onOpenReadingWordList: (Wordbook) -> Unit,
    onStartDictationSession: (DictationConfig, List<WordItem>, String) -> Unit,
    externalQuizLaunch: Pair<String, List<WordItem>>? = null,
    onConsumeExternalQuizLaunch: () -> Unit = {},
    externalResumeReading: Boolean = false,
    onConsumeExternalResumeReading: () -> Unit = {},
    onFullScreenSubPageChange: (Boolean) -> Unit = {},
    onOpenWordDictionary: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = rememberReadingHubPalette()

    val currentWordbook by repository.currentWordbookFlow.collectAsState()
    val globalDemotedWords by repository.globalDemotedWordsFlow.collectAsState()
    val allMistakes by ReadingMistakeRepository.mistakesFlow.collectAsState()
    val targetConsecutiveCorrect by DisplaySettingsRepository.targetConsecutiveCorrect.collectAsState()
    val effectiveWriteM = targetConsecutiveCorrect.coerceIn(2, 3)

    val initialSnapshot = remember(currentWordbook?.id) {
        DualTrackStudySnapshotCache.get(currentWordbook?.id)
    }
    val initialSummary = remember(currentWordbook?.id) {
        DualTrackStudySnapshotCache.getHomeSummary(context, currentWordbook?.id)
    }
    var allWords by remember(currentWordbook?.id) {
        mutableStateOf(
            if (initialSnapshot != null && initialSnapshot.wordbookId == currentWordbook?.id) {
                initialSnapshot.allWords
            } else {
                emptyList()
            }
        )
    }
    var globalReadingWords by remember { mutableStateOf(initialSnapshot?.globalReadingWords ?: emptyList()) }
    var crossBookPoolWords by remember { mutableStateOf(initialSnapshot?.crossBookWords ?: emptyList()) }
    var preparedDistractorPools by remember(currentWordbook?.id) {
        mutableStateOf(
            initialSnapshot?.takeIf { it.wordbookId == currentWordbook?.id }?.preparedPools
        )
    }
    var isLoading by remember(currentWordbook?.id) {
        mutableStateOf(initialSnapshot == null && initialSummary == null)
    }
    var hasLoadedSnapshot by remember(currentWordbook?.id) {
        mutableStateOf(
            initialSnapshot != null &&
                initialSnapshot.wordbookId == currentWordbook?.id &&
                (initialSnapshot.allWords.isNotEmpty() || initialSnapshot.globalReadingWords.isNotEmpty())
        )
    }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var activePage by remember(currentWordbook?.id) { mutableStateOf(ReadingTabPage.HOME) }
    var pipelineActive by remember { mutableStateOf(false) }
    var step1Session by remember { mutableStateOf<Step1SessionSpec?>(null) }
    var step2SessionKey by remember { mutableLongStateOf(1L) }
    var step2SessionSpec by remember { mutableStateOf<Step2ProxySessionSpec?>(null) }
    var readingRemainingQueue by remember(currentWordbook?.id) { mutableStateOf<List<WordItem>>(emptyList()) }
    var readingBatchTitleBase by remember(currentWordbook?.id) { mutableStateOf("阅读学习") }
    var readingCheckpointRefreshTick by remember { mutableLongStateOf(0L) }
    var wProxyStage1Session by remember { mutableStateOf<Step1SessionSpec?>(null) }
    var wProxyStage2Session by remember { mutableStateOf<Step2ProxySessionSpec?>(null) }
    var proxyRemainingQueue by remember(currentWordbook?.id) { mutableStateOf<List<WordItem>>(emptyList()) }
    var proxyBatchTitleBase by remember(currentWordbook?.id) { mutableStateOf("阅读代刷") }
    var proxyCheckpointRefreshTick by remember { mutableLongStateOf(0L) }
    var finalCheckSessionKey by remember { mutableLongStateOf(1L) }
    var finalCheckAutoStart by remember { mutableStateOf(false) }
    var finalCheckScope by remember { mutableStateOf(FinalCheckDayScope.ALL) }
    var progressDetailInitialTab by remember { mutableIntStateOf(0) }

    var playingWordId by remember { mutableStateOf<String?>(null) }
    var playJob by remember { mutableStateOf<Job?>(null) }
    var prefetchJob by remember { mutableStateOf<Job?>(null) }
    var todayCompletedFinalIds by remember {
        mutableStateOf(DualTrackQuizEngine.getTodayFinalCompletedIds(context, "GLOBAL_R_TRACK"))
    }

    LaunchedEffect(activePage, currentWordbook?.id) {
        nowMs = System.currentTimeMillis()
        todayCompletedFinalIds = DualTrackQuizEngine.getTodayFinalCompletedIds(context, "GLOBAL_R_TRACK", DualTrackQuizEngine.todayDateKey(nowMs))
        onFullScreenSubPageChange(activePage != ReadingTabPage.HOME)
    }

    DisposableEffect(Unit) {
        onDispose {
            onFullScreenSubPageChange(false)
            playJob?.cancel()
            prefetchJob?.cancel()
            SherpaTtsEngineManager.stopPlayback()
        }
    }

    fun prebufferWords(words: List<WordItem>) {
        val candidates = words
            .asSequence()
            .filter { it.word.isNotBlank() }
            .distinctBy { it.word.trim().lowercase(Locale.US) }
            .take(4)
            .toList()
        if (candidates.isEmpty()) return
        prefetchJob?.cancel()
        prefetchJob = scope.launch(Dispatchers.IO) {
            for (w in candidates) {
                if (!isActive) break
                runCatching {
                    SherpaTtsEngineManager.preSynthesizeToMemory(w.word, contextOverride = context)
                }
            }
        }
    }

    LaunchedEffect(externalQuizLaunch) {
        if (externalQuizLaunch != null) {
            val (title, words) = externalQuizLaunch
            val rWords = words.filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ }
            val launchWords = if (rWords.isNotEmpty()) rWords else words
            val cleanTitle = title.ifBlank { "英译汉" }
            val activeWbId = currentWordbook?.id.orEmpty()
            readingBatchTitleBase = cleanTitle
            val configuredChunk = DualTrackQuizEngine.getProxyBatchSize(context)
            val firstBatch = if (configuredChunk > 0 && launchWords.size > configuredChunk) launchWords.take(configuredChunk) else launchWords
            val remaining = if (configuredChunk > 0 && launchWords.size > configuredChunk) launchWords.drop(configuredChunk) else emptyList()
            readingRemainingQueue = remaining
            if (activeWbId.isNotBlank()) {
                DualTrackQuizEngine.saveReadingCheckpoint(
                    context = context,
                    checkpoint = ReadingProxyCheckpoint(
                        wordbookId = activeWbId,
                        titleBase = cleanTitle,
                        stage = 1,
                        remainingWordIds = firstBatch.map { it.id },
                        totalBatchCount = firstBatch.size,
                        completedInBatch = 0,
                        passedBatchIds = emptyList(),
                        nextBatchesWordIds = remaining.map { it.id }
                    )
                )
                readingCheckpointRefreshTick += 1L
            }
            val batchTitle = if (remaining.isNotEmpty()) {
                "$cleanTitle · 本组 ${firstBatch.size} 词（余 ${remaining.size}）"
            } else {
                cleanTitle
            }
            step1Session = Step1SessionSpec(
                key = System.nanoTime(),
                title = batchTitle,
                words = firstBatch,
                isMistakeReview = false,
                initialPassedIds = emptySet(),
                initialCompletedCount = 0,
                initialBatchTotal = firstBatch.size
            )
            prebufferWords(firstBatch.take(4))
            pipelineActive = false
            activePage = ReadingTabPage.STEP1_DRILL
            onConsumeExternalQuizLaunch()
        }
    }

    var loadedWordbookId by remember(currentWordbook?.id) {
        mutableStateOf(
            if (initialSnapshot != null && initialSnapshot.wordbookId == currentWordbook?.id) {
                initialSnapshot.wordbookId
            } else {
                ""
            }
        )
    }
    LaunchedEffect(currentWordbook?.id, currentWordbook?.totalWords, activePage) {
        val wb = currentWordbook
        if (wb == null) {
            val freshGlobal = repository.getAllGlobalReadingWords()
            loadedWordbookId = ""
            allWords = emptyList()
            globalReadingWords = freshGlobal
            preparedDistractorPools = null
            DualTrackStudySnapshotCache.update("", emptyList(), freshGlobal, emptyList(), null)
            hasLoadedSnapshot = true
            isLoading = false
        } else {
            // 仅在首次加载 / 切换词书 / 回到 HOME 主页时才刷盘，彻底消灭进阅读代刷/答题页时的 4 路 IO 抢锁卡顿
            if (activePage != ReadingTabPage.HOME && loadedWordbookId == wb.id && hasLoadedSnapshot) {
                return@LaunchedEffect
            }
            val hasWarmCacheForBook = loadedWordbookId == wb.id &&
                (allWords.isNotEmpty() || globalReadingWords.isNotEmpty())
            if (!hasWarmCacheForBook) {
                DualTrackStudySnapshotCache.get(wb.id)?.let { cached ->
                    if (cached.wordbookId == wb.id &&
                        (cached.allWords.isNotEmpty() || cached.globalReadingWords.isNotEmpty())
                    ) {
                        allWords = cached.allWords
                        globalReadingWords = cached.globalReadingWords
                        crossBookPoolWords = cached.crossBookWords
                        if (cached.preparedPools != null) {
                            preparedDistractorPools = cached.preparedPools
                        }
                        loadedWordbookId = wb.id
                        hasLoadedSnapshot = true
                        isLoading = false
                    }
                }
            }
            if (!hasLoadedSnapshot && initialSummary == null) {
                isLoading = true
            }
            // Stage 1 快路径（与 MainScaffold.warmUpFast 共享在途任务）：拿到首页数字立刻渲染，绝不等待干扰池
            val fastSnap = DualTrackStudySnapshotCache.warmUpFast(repository)
            allWords = fastSnap.allWords
            globalReadingWords = fastSnap.globalReadingWords
            loadedWordbookId = wb.id
            nowMs = System.currentTimeMillis()
            hasLoadedSnapshot = true
            isLoading = false

            // Stage 2 后台慢路径：不阻塞首帧，异步拉取跨书干扰池并预建三级索引
            launch(Dispatchers.IO) {
                runCatching {
                    val freshPrepared = DualTrackStudySnapshotCache.warmUpDistractorPools(
                        repository = repository,
                        wordbookId = wb.id,
                        bookWords = fastSnap.allWords,
                        globalReadingWords = fastSnap.globalReadingWords
                    )
                    val refreshed = DualTrackStudySnapshotCache.get(wb.id)
                    withContext(Dispatchers.Main) {
                        if (currentWordbook?.id == wb.id) {
                            if (refreshed != null && refreshed.wordbookId == wb.id) {
                                crossBookPoolWords = refreshed.crossBookWords
                            }
                            preparedDistractorPools = freshPrepared
                        }
                    }
                }
            }
        }
    }

    val wbId = currentWordbook?.id ?: ""
    val fallbackPrimaryPools = remember(allWords) {
        QuizDistractorPools(
            primaryBookWords = allWords,
            crossBookWords = emptyList(),
            enableDbTier3 = true
        )
    }
    val distractorPools = preparedDistractorPools?.takeIf { loadedWordbookId == wbId } ?: fallbackPrimaryPools
    val activePoolWithDemoted = remember(allWords, globalDemotedWords) {
        if (globalDemotedWords.isEmpty()) {
            allWords
        } else {
            (allWords + globalDemotedWords).distinctBy { it.id }
        }
    }
    val allReadingWords = remember(allWords, globalDemotedWords) {
        val bookRead = allWords.filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ }
        val activeDemoted = globalDemotedWords.filter {
            it.studyStatus != 3 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it)
        }
        val demotedKeys = activeDemoted.map { it.word.trim().lowercase(Locale.US) }.toSet()
        val normalizedBookRead = bookRead
            .filterNot { it.word.trim().lowercase(Locale.US) in demotedKeys }
            .map { w ->
                if (WordbookRepository.isTransferUnitZeroChapter(w.chapterId, w.chapterName)) {
                    w.copy(
                        chapterId = WordbookRepository.UNIT_ZERO_DEMOTED_ID,
                        chapterName = WordbookRepository.UNIT_ZERO_DEMOTED_NAME
                    )
                } else {
                    w
                }
            }
        activeDemoted + normalizedBookRead
    }

    val readingChapters = remember(currentWordbook?.chapters, allReadingWords, globalDemotedWords) {
        val safeChapters = currentWordbook?.chapters.orEmpty()
        val result = mutableListOf<ChapterInfo>()
        val seenIds = mutableSetOf<String>()
        val seenNames = mutableSetOf<String>()
        val byId = allReadingWords.groupBy { it.chapterId }
        val byName = allReadingWords.groupBy { it.chapterName.trim() }

        for (demCh in repository.buildGlobalDemotedChapters(globalDemotedWords)) {
            if (seenIds.add(demCh.id)) {
                seenNames.add(demCh.name.trim())
                val mergedCount = if (demCh.id == WordbookRepository.UNIT_ZERO_DEMOTED_ID) {
                    byId[demCh.id]?.size ?: demCh.wordCount
                } else {
                    demCh.wordCount
                }
                result.add(demCh.copy(wordCount = mergedCount))
            }
        }

        for (ch in safeChapters) {
            val cid = ch.id.ifBlank { UUID.randomUUID().toString() }
            val cname = ch.name.ifBlank { "默认章节" }
            if (WordbookRepository.isTransferUnitZeroChapter(cid, cname)) continue
            if (seenIds.add(cid)) {
                seenNames.add(cname.trim())
                val list = byId[cid].takeUnless { it.isNullOrEmpty() } ?: byName[cname.trim()].orEmpty()
                if (list.isNotEmpty()) {
                    result.add(ch.copy(id = cid, name = cname, wordCount = list.size))
                }
            }
        }
        for (w in allReadingWords) {
            val cid = w.chapterId.ifBlank { "ch_default" }
            val cname = w.chapterName.ifBlank { "默认章节" }
            if (!seenIds.contains(cid) && (cid == WordbookRepository.UNIT_ZERO_DEMOTED_ID || !seenNames.contains(cname.trim()))) {
                seenIds.add(cid)
                seenNames.add(cname.trim())
                val list = byId[cid].takeUnless { it.isNullOrEmpty() } ?: byName[cname.trim()].orEmpty()
                result.add(ChapterInfo(id = cid, name = cname, wordCount = list.size))
            }
        }
        result
    }

    // 同步 ①「在学词书」在 WordListScreen 中保存的阅读轨单元勾选状态
    val filterStateKey = "${wbId}_${DualTrackQuizEngine.TRACK_READ}"
    val savedChapterIds = remember(wbId, activePage, allReadingWords.size) {
        if (wbId.isBlank()) emptySet() else WordListFilterStateStore.getFilterState(context, filterStateKey).selectedChapterIds
    }

    val selectedReadingChapters = remember(readingChapters, savedChapterIds) {
        if (savedChapterIds.isEmpty()) {
            emptyList()
        } else {
            readingChapters.filter { savedChapterIds.contains(it.id) }
        }
    }

    val selectedUnitReadingWords = remember(allReadingWords, selectedReadingChapters) {
        if (selectedReadingChapters.isEmpty()) {
            allReadingWords
        } else {
            val selIds = selectedReadingChapters.map { it.id }.toSet()
            val selNames = selectedReadingChapters.map { it.name.trim() }.toSet()
            allReadingWords.filter { w ->
                selIds.contains(w.chapterId) || (w.chapterName.isNotBlank() && selNames.contains(w.chapterName.trim()))
            }
        }
    }

    val unitChipLabel = remember(selectedReadingChapters, readingChapters) {
        when {
            selectedReadingChapters.isEmpty() -> "全部单元"
            selectedReadingChapters.size == 1 -> {
                val ch = selectedReadingChapters.first()
                val idx = readingChapters.indexOfFirst { it.id == ch.id }
                val raw = ch.name.trim()
                if (raw.contains("单元") && raw.length <= 8) raw
                else if (idx >= 0) "第" + String.format(Locale.US, "%02d", idx + 1) + "单元"
                else raw.take(8)
            }
            else -> "已选 ${selectedReadingChapters.size} 单元"
        }
    }

    val heroUnitSubtitle = remember(selectedReadingChapters, readingChapters, currentWordbook?.title) {
        when {
            selectedReadingChapters.isEmpty() -> currentWordbook?.title?.ifBlank { "R · 阅读轨" } ?: "R · 阅读轨"
            selectedReadingChapters.size == 1 -> selectedReadingChapters.first().name.ifBlank { unitChipLabel }
            else -> "已选 ${selectedReadingChapters.size} 个单元 · ${selectedReadingChapters.first().name}"
        }
    }

    // 精确统计四大模块核心数字
    val allActiveReadingBookWords = remember(allReadingWords) {
        DualTrackQuizEngine.getReadingActiveWordbookWords(allReadingWords)
    }
    val unfinishedReadingUnitCount = remember(readingChapters, allReadingWords) {
        val byId = allReadingWords.groupBy { it.chapterId }
        val byName = allReadingWords.groupBy { it.chapterName.trim() }
        readingChapters.count { ch ->
            val list = byId[ch.id].takeUnless { it.isNullOrEmpty() }
                ?: byName[ch.name.trim()].orEmpty()
            list.any { it.studyStatus != 3 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it) }
        }
    }
    val activeReadingBookWords = remember(selectedUnitReadingWords) {
        DualTrackQuizEngine.getReadingActiveWordbookWords(selectedUnitReadingWords)
    }
    val step1Words = remember(selectedUnitReadingWords) {
        DualTrackQuizEngine.getStep1ReadingWords(selectedUnitReadingWords)
    }
    val step2Words = remember(allReadingWords) {
        DualTrackQuizEngine.getStep2ReadingWords(allReadingWords)
    }
    val dueD2Words = remember(globalReadingWords, nowMs) {
        DualTrackQuizEngine.getDueDay2ReadingWords(globalReadingWords, nowMs)
    }
    val dueD3Words = remember(globalReadingWords, nowMs) {
        DualTrackQuizEngine.getDueDay3ReadingWords(globalReadingWords, nowMs)
    }
    val frozenD2Words = remember(globalReadingWords, nowMs) {
        DualTrackQuizEngine.getFrozenDay2ReadingWords(globalReadingWords, nowMs)
    }
    val frozenD3Words = remember(globalReadingWords, nowMs) {
        DualTrackQuizEngine.getFrozenDay3ReadingWords(globalReadingWords, nowMs)
    }
    val allD2Count = dueD2Words.size + frozenD2Words.size
    val allD3Count = dueD3Words.size + frozenD3Words.size
    val dueFinalWords = remember(globalReadingWords, nowMs) {
        DualTrackQuizEngine.getDueReadingFinalWords(globalReadingWords, nowMs)
    }
    val frozenFinalWords = remember(globalReadingWords, nowMs) {
        DualTrackQuizEngine.getFrozenReadingFinalWords(globalReadingWords, nowMs)
    }
    val activeMistakeUniqueCount = remember(allMistakes) {
        allMistakes
            .asSequence()
            .filter { !it.resolved }
            .map { it.word.trim().lowercase(Locale.US) }
            .distinct()
            .count()
    }

    val todayStartMs = remember(nowMs) {
        Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 4)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis > nowMs) {
                add(Calendar.DAY_OF_MONTH, -1)
            }
        }.timeInMillis
    }
    val todayStudiedRWords = remember(globalReadingWords, todayStartMs) {
        globalReadingWords.filter { it.lastStudiedTime >= todayStartMs }
    }
    val masteredRWords = remember(globalReadingWords) {
        globalReadingWords.filter { it.studyStatus == 3 }
    }

    // 独立 W 轨统计（直接读写同一份听写库词条与 seqCorrectStreak，与 R 轨彻底隔离）
    val writeUnmasteredWords = remember(allWords) {
        DualTrackQuizEngine.getWriteUnmasteredWords(allWords)
    }
    val wProxyPendingStage2Words = remember(allWords, effectiveWriteM) {
        DualTrackQuizEngine.getWriteProxyPendingStage2Words(allWords, effectiveWriteM)
    }
    // 统一合并 R 轨与阅读代刷待清的「汉译英」词条（供内部兜底使用）
    val unifiedStep2Words = remember(step2Words, wProxyPendingStage2Words) {
        (step2Words + wProxyPendingStage2Words).distinctBy { it.id }
    }
    // 当前词书未完成的 R 轨阅读断点快照（支持中途退出后在底部提醒方框一键续刷）
    val activeReadingCheckpoint = remember(wbId, activePage, allWords.size, readingCheckpointRefreshTick) {
        if (wbId.isBlank()) null else DualTrackQuizEngine.getReadingCheckpoint(context, wbId)
    }
    val activeReadingResumeSummary = remember(activeReadingCheckpoint, allReadingWords, step2Words) {
        val cp = activeReadingCheckpoint
        if (cp != null) {
            val activeById = allReadingWords
                .filter { !DualTrackQuizEngine.isInReadingDay2OrDay3(it) && it.studyStatus != 3 }
                .associateBy { it.id }
            val failedSet = cp.failedBatchIds.toSet()
            val curRemain = cp.remainingWordIds.count { it in activeById }
            val passedRemain = cp.passedBatchIds.count { it !in failedSet && it in activeById }
            val nextRemain = cp.nextBatchesWordIds.count { it in activeById }
            val totalRemain = curRemain + passedRemain + nextRemain
            if (totalRemain > 0) {
                val stageText = if (cp.stage == 2) "汉译英" else "英译汉"
                when {
                    curRemain > 0 -> {
                        val total = cp.totalBatchCount.coerceAtLeast(cp.completedInBatch + curRemain)
                        "上次阅读未完 · $stageText 剩 $curRemain 词 (${cp.completedInBatch}/$total)"
                    }
                    passedRemain > 0 -> {
                        "上次阅读未完 · 汉译英 剩 $passedRemain 词"
                    }
                    else -> {
                        "上次阅读未完 · 还有 $nextRemain 词待续"
                    }
                }
            } else if (step2Words.isNotEmpty()) {
                "上次阅读未完 · 汉译英 剩 ${step2Words.size} 词"
            } else {
                null
            }
        } else if (step2Words.isNotEmpty()) {
            "上次阅读未完 · 汉译英 剩 ${step2Words.size} 词"
        } else {
            null
        }
    }

    fun resumeReadingSession() {
        val cp = DualTrackQuizEngine.getReadingCheckpoint(context, wbId)
        val activeById = allReadingWords
            .filter { !DualTrackQuizEngine.isInReadingDay2OrDay3(it) && it.studyStatus != 3 }
            .associateBy { it.id }
        if (cp != null) {
            val failedSet = cp.failedBatchIds.toSet()
            val curWords = cp.remainingWordIds.mapNotNull { activeById[it] }
            val passedWords = cp.passedBatchIds
                .asSequence()
                .filter { it !in failedSet }
                .distinct()
                .mapNotNull { activeById[it] }
                .toList()
            val nextWords = cp.nextBatchesWordIds.mapNotNull { activeById[it] }
            readingBatchTitleBase = cp.titleBase.ifBlank { "阅读学习" }
            if (curWords.isNotEmpty()) {
                readingRemainingQueue = nextWords
                if (cp.stage == 2) {
                    step2SessionKey = System.nanoTime()
                    step2SessionSpec = Step2ProxySessionSpec(
                        key = step2SessionKey,
                        words = curWords,
                        initialCompletedCount = cp.completedInBatch,
                        initialBatchTotal = cp.totalBatchCount.coerceAtLeast(cp.completedInBatch + curWords.size),
                        preserveOrder = true
                    )
                    activePage = ReadingTabPage.STEP2_DRILL
                } else {
                    val batchTotal = cp.totalBatchCount.coerceAtLeast(cp.completedInBatch + curWords.size)
                    val title = if (nextWords.isNotEmpty()) {
                        "$readingBatchTitleBase · 续刷（余 ${curWords.size + nextWords.size}）"
                    } else {
                        "$readingBatchTitleBase · 续刷（剩 ${curWords.size} 词）"
                    }
                    step1Session = Step1SessionSpec(
                        key = System.nanoTime(),
                        title = title,
                        words = curWords,
                        isMistakeReview = false,
                        initialPassedIds = passedWords.map { it.id }.toSet(),
                        initialPassedWords = passedWords,
                        initialFailedIds = failedSet,
                        initialCompletedCount = cp.completedInBatch,
                        initialBatchTotal = batchTotal
                    )
                    activePage = ReadingTabPage.STEP1_DRILL
                }
                return
            } else if (passedWords.isNotEmpty()) {
                val shuffledStage2 = passedWords.shuffled()
                readingRemainingQueue = nextWords
                DualTrackQuizEngine.saveReadingCheckpoint(
                    context = context,
                    checkpoint = ReadingProxyCheckpoint(
                        wordbookId = wbId,
                        titleBase = readingBatchTitleBase,
                        stage = 2,
                        remainingWordIds = shuffledStage2.map { it.id },
                        totalBatchCount = shuffledStage2.size,
                        completedInBatch = 0,
                        passedBatchIds = emptyList(),
                        failedBatchIds = emptyList(),
                        nextBatchesWordIds = nextWords.map { it.id }
                    )
                )
                readingCheckpointRefreshTick += 1L
                step2SessionKey = System.nanoTime()
                step2SessionSpec = Step2ProxySessionSpec(
                    key = step2SessionKey,
                    words = shuffledStage2,
                    initialCompletedCount = 0,
                    initialBatchTotal = shuffledStage2.size,
                    preserveOrder = true
                )
                activePage = ReadingTabPage.STEP2_DRILL
                return
            } else if (nextWords.isNotEmpty()) {
                val configuredChunk = DualTrackQuizEngine.getProxyBatchSize(context)
                val nextBatch = if (configuredChunk > 0 && nextWords.size > configuredChunk) nextWords.take(configuredChunk) else nextWords
                val rest = if (configuredChunk > 0 && nextWords.size > configuredChunk) nextWords.drop(configuredChunk) else emptyList()
                readingRemainingQueue = rest
                DualTrackQuizEngine.saveReadingCheckpoint(
                    context = context,
                    checkpoint = ReadingProxyCheckpoint(
                        wordbookId = wbId,
                        titleBase = readingBatchTitleBase,
                        stage = 1,
                        remainingWordIds = nextBatch.map { it.id },
                        totalBatchCount = nextBatch.size,
                        completedInBatch = 0,
                        passedBatchIds = emptyList(),
                        nextBatchesWordIds = rest.map { it.id }
                    )
                )
                readingCheckpointRefreshTick += 1L
                val title = if (rest.isNotEmpty()) {
                    "$readingBatchTitleBase · 本组 ${nextBatch.size} 词（余 ${rest.size}）"
                } else {
                    "$readingBatchTitleBase · 末组 ${nextBatch.size} 词"
                }
                step1Session = Step1SessionSpec(
                    key = System.nanoTime(),
                    title = title,
                    words = nextBatch,
                    isMistakeReview = false,
                    initialPassedIds = emptySet(),
                    initialCompletedCount = 0,
                    initialBatchTotal = nextBatch.size
                )
                activePage = ReadingTabPage.STEP1_DRILL
                return
            } else {
                DualTrackQuizEngine.clearReadingCheckpoint(context, wbId)
                readingCheckpointRefreshTick += 1L
            }
        }
        val latestStep2 = DualTrackQuizEngine.getStep2ReadingWords(allReadingWords)
        if (latestStep2.isNotEmpty()) {
            readingRemainingQueue = emptyList()
            step2SessionKey = System.nanoTime()
            step2SessionSpec = Step2ProxySessionSpec(
                key = step2SessionKey,
                words = latestStep2,
                initialCompletedCount = 0,
                initialBatchTotal = latestStep2.size,
                preserveOrder = false
            )
            activePage = ReadingTabPage.STEP2_DRILL
        } else {
            Toast.makeText(context, "上次阅读词条已全部处理完毕", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(externalResumeReading, isLoading, wbId) {
        if (externalResumeReading && !isLoading && wbId.isNotBlank()) {
            pipelineActive = false
            resumeReadingSession()
            onConsumeExternalResumeReading()
        }
    }

    // 当前词书未完成的阅读代刷断点快照（用于词表底部「继续刷」提示条与卡片徽标）
    val activeProxyCheckpoint = remember(wbId, activePage, allWords.size, proxyCheckpointRefreshTick) {
        if (wbId.isBlank()) null else DualTrackQuizEngine.getProxyCheckpoint(context, wbId)
    }
    val activeProxyResumeRemainingCount = remember(activeProxyCheckpoint, allWords, globalDemotedWords, unifiedStep2Words) {
        val cp = activeProxyCheckpoint
        if (cp != null) {
            val activeIds = (allWords + globalDemotedWords)
                .asSequence()
                .filter { w ->
                    w.studyStatus != 3 &&
                        !(DualTrackQuizEngine.effectiveTrack(w) == DualTrackQuizEngine.TRACK_READ &&
                            DualTrackQuizEngine.isInReadingDay2OrDay3(w))
                }
                .map { it.id }
                .toHashSet()
            val failedSet = cp.failedBatchIds.toSet()
            val curRemain = cp.remainingWordIds.count { it in activeIds }
            val passedRemain = cp.passedBatchIds.count { it !in failedSet && it in activeIds }
            val nextRemain = cp.nextBatchesWordIds.count { it in activeIds }
            val count = (if (curRemain > 0) curRemain else passedRemain) + nextRemain
            if (count > 0) count else unifiedStep2Words.size
        } else {
            unifiedStep2Words.size
        }
    }
    val activeProxyResumeSummary = remember(activeProxyCheckpoint, allWords, globalDemotedWords, activeProxyResumeRemainingCount, unifiedStep2Words) {
        val cp = activeProxyCheckpoint
        if (cp != null) {
            val activeIds = (allWords + globalDemotedWords)
                .asSequence()
                .filter { w ->
                    w.studyStatus != 3 &&
                        !(DualTrackQuizEngine.effectiveTrack(w) == DualTrackQuizEngine.TRACK_READ &&
                            DualTrackQuizEngine.isInReadingDay2OrDay3(w))
                }
                .map { it.id }
                .toHashSet()
            val failedSet = cp.failedBatchIds.toSet()
            val curRemain = cp.remainingWordIds.count { it in activeIds }
            val passedRemain = cp.passedBatchIds.count { it !in failedSet && it in activeIds }
            val nextRemain = cp.nextBatchesWordIds.count { it in activeIds }
            val stageText = if (cp.stage == 2) "汉译英" else "英译汉"
            if (curRemain > 0) {
                val total = cp.totalBatchCount.coerceAtLeast(cp.completedInBatch + curRemain)
                "上次代刷未完 · $stageText 剩 $curRemain 词 (${cp.completedInBatch}/$total)"
            } else if (passedRemain > 0) {
                "上次代刷未完 · 汉译英 剩 $passedRemain 词"
            } else if (nextRemain > 0) {
                "上次代刷未完 · 还有 $nextRemain 词待续"
            } else if (unifiedStep2Words.isNotEmpty()) {
                "代刷待清汉译英 · 剩 ${unifiedStep2Words.size} 词"
            } else {
                null
            }
        } else if (unifiedStep2Words.isNotEmpty()) {
            "代刷待清汉译英 · 剩 ${unifiedStep2Words.size} 词"
        } else {
            null
        }
    }

    val todayFinalDoneCount = todayCompletedFinalIds.size
    val totalPending = dueFinalWords.size
    val totalTodayDuePool = todayFinalDoneCount + dueFinalWords.size
    val heroPct = remember(totalTodayDuePool, dueFinalWords.size, todayFinalDoneCount) {
        when {
            totalTodayDuePool == 0 -> 0
            dueFinalWords.isEmpty() -> 100
            else -> ((todayFinalDoneCount * 100f) / totalTodayDuePool).toInt().coerceIn(0, 99)
        }
    }
    val heroReviewTitle = when {
        dueFinalWords.isNotEmpty() -> "今日待测 ${dueFinalWords.size} 词"
        todayFinalDoneCount > 0 -> "今日待测已清零"
        else -> "今日待测 0 词"
    }
    val heroReviewSubtitle = when {
        dueFinalWords.isNotEmpty() -> when {
            dueD3Words.isNotEmpty() && dueD2Words.isNotEmpty() ->
                "先测 Day 3 (${dueD3Words.size}) · 后测 Day 2 (${dueD2Words.size}) · 最早优先"
            dueD3Words.isNotEmpty() ->
                "Day 3 毕业关 ${dueD3Words.size} 词 · 最早到期优先"
            else ->
                "Day 2 首次终检 ${dueD2Words.size} 词 · 最早到期优先"
        }
        todayFinalDoneCount > 0 -> if (frozenFinalWords.isNotEmpty()) {
            "今日已完成 $todayFinalDoneCount 词 · ${frozenFinalWords.size} 词已锁等明天"
        } else {
            "今日 $todayFinalDoneCount 词到期终检已全部完成"
        }
        frozenFinalWords.isNotEmpty() -> {
            "${frozenFinalWords.size} 词待凌晨 4:00 解锁 · 最早 ${DualTrackQuizEngine.formatRemainingUnlock(DualTrackQuizEngine.effectiveUnlockAt(frozenFinalWords.first()), nowMs)}"
        }
        else -> "暂无到期复测词 · 请先在在学词书学新词"
    }

    val allReadingBookRatio = remember(allReadingWords, allActiveReadingBookWords.size) {
        if (allReadingWords.isEmpty()) 0f
        else ((allReadingWords.size - allActiveReadingBookWords.size).toFloat() / allReadingWords.size).coerceIn(0f, 1f)
    }

    val unitStep1Ratio = remember(selectedUnitReadingWords, activeReadingBookWords.size) {
        if (selectedUnitReadingWords.isEmpty()) 0f
        else ((selectedUnitReadingWords.size - activeReadingBookWords.size).toFloat() / selectedUnitReadingWords.size).coerceIn(0f, 1f)
    }

    // null = 不显示; "READING" = 移除阅读未完; "PROXY" = 移除代刷未完
    var pendingClearResumeType by remember { mutableStateOf<String?>(null) }

    fun commitWordsUpdate(latestBookWords: List<WordItem>, refreshGlobal: Boolean = true) {
        allWords = latestBookWords
        nowMs = System.currentTimeMillis()
        if (wbId.isNotBlank()) {
            DualTrackStudySnapshotCache.updateBookWordsOnly(wbId, latestBookWords)
        }
        if (refreshGlobal) {
            scope.launch {
                val freshGlobal = repository.getAllGlobalReadingWords()
                globalReadingWords = freshGlobal
                DualTrackStudySnapshotCache.update(wbId, latestBookWords, freshGlobal)
            }
        }
    }

    fun clearReadingResumeState() {
        if (wbId.isBlank()) return
        DualTrackQuizEngine.clearReadingCheckpoint(context, wbId)
        readingRemainingQueue = emptyList()
        step1Session = null
        step2SessionSpec = null
        readingCheckpointRefreshTick += 1L
        scope.launch {
            val updated = repository.clearPendingStage1Flags(
                wordbookId = wbId,
                clearWriteProxy = false,
                clearReadStage1 = true
            )
            if (updated.isNotEmpty()) commitWordsUpdate(updated, refreshGlobal = true)
            readingCheckpointRefreshTick += 1L
        }
        Toast.makeText(context, "已移除未完成的阅读进度", Toast.LENGTH_SHORT).show()
    }

    fun clearProxyResumeState() {
        if (wbId.isBlank()) return
        DualTrackQuizEngine.clearProxyCheckpoint(context, wbId)
        proxyRemainingQueue = emptyList()
        wProxyStage1Session = null
        wProxyStage2Session = null
        proxyCheckpointRefreshTick += 1L
        scope.launch {
            val (clearedCount, updatedWrite) = repository.clearWriteProxyStage1Pending(wbId)
            val updatedRead = repository.clearPendingStage1Flags(
                wordbookId = wbId,
                clearWriteProxy = false,
                clearReadStage1 = true
            )
            val finalWords = updatedRead.ifEmpty { updatedWrite }
            if (finalWords.isNotEmpty()) commitWordsUpdate(finalWords, refreshGlobal = true)
            proxyCheckpointRefreshTick += 1L
            val msg = if (clearedCount > 0) {
                "已清除 $clearedCount 个未完成待清标记"
            } else {
                "已移除未完成的阅读代刷进度"
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val confusionMap = remember(allMistakes) {
        ReadingMistakeRepository.buildConfusionMap(null)
    }
    val timerSec = remember(activePage) { DualTrackQuizEngine.getTimerSeconds(context) }

    fun speakWord(item: WordItem) {
        val text = item.word.trim()
        if (text.isBlank()) return
        playJob?.cancel()
        SherpaTtsEngineManager.stopAudioImmediately()
        playingWordId = item.id
        playJob = scope.launch {
            try {
                SherpaTtsEngineManager.speakWithFallback(context, text)
            } catch (_: Exception) {
            } finally {
                if (playingWordId == item.id) playingWordId = null
            }
        }
    }

    fun launchHeroFinalCheck() {
        if (!hasLoadedSnapshot) {
            Toast.makeText(context, "正在同步最新词条，请稍候…", Toast.LENGTH_SHORT).show()
            return
        }
        nowMs = System.currentTimeMillis()
        todayCompletedFinalIds = DualTrackQuizEngine.getTodayFinalCompletedIds(context, "GLOBAL_R_TRACK", DualTrackQuizEngine.todayDateKey(nowMs))
        val latestDue = DualTrackQuizEngine.getDueReadingFinalWords(globalReadingWords, nowMs)
        val latestFrozen = DualTrackQuizEngine.getFrozenReadingFinalWords(globalReadingWords, nowMs)
        pipelineActive = false
        finalCheckScope = FinalCheckDayScope.ALL
        when {
            latestDue.isNotEmpty() -> {
                finalCheckAutoStart = true
                finalCheckSessionKey = System.nanoTime()
                activePage = ReadingTabPage.FINAL_CHECK
            }
            latestFrozen.isNotEmpty() -> {
                Toast.makeText(
                    context,
                    "今日待测已清零，${latestFrozen.size} 词将于凌晨 4:00 解锁（点下方「第二天/第三天」可查看明细）",
                    Toast.LENGTH_SHORT
                ).show()
            }
            todayCompletedFinalIds.isNotEmpty() -> {
                Toast.makeText(context, "今日 ${todayCompletedFinalIds.size} 词到期终检已全部完成！", Toast.LENGTH_SHORT).show()
            }
            else -> {
                Toast.makeText(context, "暂无到期复测词，请先在下方「在学词书」学习新词（凌晨 4:00 解锁终检）", Toast.LENGTH_SHORT).show()
            }
        }
    }

    var pendingFocusExitAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun requestExitWithFocusGuard(realExit: () -> Unit) {
        if (FocusLockManager.isLocking) {
            pendingFocusExitAction = realExit
        } else {
            realExit()
        }
    }

    BackHandler(enabled = activePage != ReadingTabPage.HOME) {
        requestExitWithFocusGuard {
            pipelineActive = false
            when (activePage) {
                ReadingTabPage.W_PROXY_STEP1 -> {
                    wProxyStage1Session = null
                    proxyRemainingQueue = emptyList()
                    proxyCheckpointRefreshTick += 1L
                    activePage = ReadingTabPage.W_PROXY_WORDBOOK
                }
                ReadingTabPage.W_PROXY_STEP2 -> {
                    wProxyStage2Session = null
                    proxyRemainingQueue = emptyList()
                    proxyCheckpointRefreshTick += 1L
                    activePage = ReadingTabPage.W_PROXY_WORDBOOK
                    if (wbId.isNotBlank()) {
                        scope.launch {
                            val freshBook = repository.getWords(wbId)
                            if (freshBook.isNotEmpty()) {
                                allWords = freshBook
                                DualTrackStudySnapshotCache.updateBookWordsOnly(wbId, freshBook)
                            }
                            proxyCheckpointRefreshTick += 1L
                        }
                    }
                }
                ReadingTabPage.W_PROXY_WORDBOOK -> {
                    proxyRemainingQueue = emptyList()
                    activePage = ReadingTabPage.HOME
                }
                else -> {
                    step1Session = null
                    step2SessionSpec = null
                    readingRemainingQueue = emptyList()
                    readingCheckpointRefreshTick += 1L
                    proxyRemainingQueue = emptyList()
                    activePage = ReadingTabPage.HOME
                }
            }
        }
    }

    if (pendingFocusExitAction != null) {
        FocusLockExitConfirmDialog(
            palette = palette,
            onContinue = { pendingFocusExitAction = null },
            onForceExit = {
                FocusLockManager.stopLock()
                val action = pendingFocusExitAction
                pendingFocusExitAction = null
                action?.invoke()
            }
        )
    }

    if (currentWordbook == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.pageBg)
                .statusBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "请先在仪表盘选择或导入词书",
                color = palette.inkSec,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }
        return
    }

    when (activePage) {
        ReadingTabPage.HOME -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.pageBg)
                    .statusBarsPadding()
            ) {
                // 1. 顶部栏（52.dp，纯左对齐：书本矢量 + "词书" + "R · 阅读轨"，右侧彻底留空）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start
                ) {
                    HubBookVector(color = palette.ink, size = 20.dp)
                    Spacer(modifier = Modifier.width(9.dp))
                    Text(
                        text = "词书",
                        color = palette.ink,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp
                    )
                    Spacer(modifier = Modifier.width(9.dp))
                    Box(
                        modifier = Modifier
                            .height(21.dp)
                            .clip(CircleShape)
                            .background(palette.greenSoft)
                            .border(1.dp, palette.greenBorder, CircleShape)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "R · 阅读轨",
                            color = palette.green,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                val displaySummary = if (!hasLoadedSnapshot) {
                    initialSummary?.takeIf { it.wordbookId == wbId }
                } else {
                    null
                }
                LaunchedEffect(
                    hasLoadedSnapshot,
                    wbId,
                    heroPct,
                    heroReviewTitle,
                    heroReviewSubtitle,
                    activeMistakeUniqueCount,
                    readingChapters.size,
                    unfinishedReadingUnitCount,
                    allActiveReadingBookWords.size,
                    allReadingBookRatio,
                    dueD2Words.size,
                    frozenD2Words.size,
                    dueD3Words.size,
                    frozenD3Words.size,
                    timerSec,
                    todayStudiedRWords.size,
                    masteredRWords.size,
                    writeUnmasteredWords.size,
                    activeProxyResumeRemainingCount,
                    activeReadingResumeSummary
                ) {
                    if (hasLoadedSnapshot && wbId.isNotBlank()) {
                        DualTrackStudySnapshotCache.saveHomeSummary(
                            context,
                            DualTrackHomeSummary(
                                wordbookId = wbId,
                                bookTitle = currentWordbook?.title.orEmpty(),
                                heroPct = heroPct,
                                heroReviewTitle = heroReviewTitle,
                                heroReviewSubtitle = heroReviewSubtitle,
                                activeMistakeUniqueCount = activeMistakeUniqueCount,
                                readingChaptersCount = readingChapters.size,
                                unfinishedReadingUnitCount = unfinishedReadingUnitCount,
                                allActiveReadingBookCount = allActiveReadingBookWords.size,
                                allReadingBookRatio = allReadingBookRatio,
                                allReadingWordsCount = allReadingWords.size,
                                dueD2Count = dueD2Words.size,
                                frozenD2Count = frozenD2Words.size,
                                dueD3Count = dueD3Words.size,
                                frozenD3Count = frozenD3Words.size,
                                timerSec = timerSec,
                                todayStudiedRCount = todayStudiedRWords.size,
                                masteredRCount = masteredRWords.size,
                                writeUnmasteredCount = writeUnmasteredWords.size,
                                activeProxyResumeRemainingCount = activeProxyResumeRemainingCount,
                                activeReadingResumeSummary = activeReadingResumeSummary,
                                updatedAtMs = System.currentTimeMillis()
                            )
                        )
                    }
                }

                // 2. 主内容区（冷启动有磁盘摘要时首帧直出上次真实布局与数字；首次无任何缓存时显示 1:1 骨架屏，彻底告别空白）
                if (!hasLoadedSnapshot && displaySummary == null && isLoading) {
                    ReadingHomeSkeleton(palette = palette)
                } else {
                    val useLive = hasLoadedSnapshot
                    val effHeroPct = if (useLive) heroPct else (displaySummary?.heroPct ?: 0)
                    val effHeroTitle = if (useLive) heroReviewTitle else displaySummary?.heroReviewTitle.orEmpty()
                    val effHeroSubtitle = if (useLive) heroReviewSubtitle else displaySummary?.heroReviewSubtitle.orEmpty()
                    val effMistakeCount = if (useLive) activeMistakeUniqueCount else (displaySummary?.activeMistakeUniqueCount ?: 0)
                    val effChaptersCount = if (useLive) readingChapters.size else (displaySummary?.readingChaptersCount ?: 0)
                    val effUnfinishedUnits = if (useLive) unfinishedReadingUnitCount else (displaySummary?.unfinishedReadingUnitCount ?: 0)
                    val effActiveBookCount = if (useLive) allActiveReadingBookWords.size else (displaySummary?.allActiveReadingBookCount ?: 0)
                    val effAllReadingRatio = if (useLive) allReadingBookRatio else (displaySummary?.allReadingBookRatio ?: 0f)
                    val effAllReadingSize = if (useLive) allReadingWords.size else (displaySummary?.allReadingWordsCount ?: 0)
                    val effDueD2 = if (useLive) dueD2Words.size else (displaySummary?.dueD2Count ?: 0)
                    val effFrozenD2 = if (useLive) frozenD2Words.size else (displaySummary?.frozenD2Count ?: 0)
                    val effAllD2 = effDueD2 + effFrozenD2
                    val effDueD3 = if (useLive) dueD3Words.size else (displaySummary?.dueD3Count ?: 0)
                    val effFrozenD3 = if (useLive) frozenD3Words.size else (displaySummary?.frozenD3Count ?: 0)
                    val effAllD3 = effDueD3 + effFrozenD3
                    val effTimerSec = if (useLive) timerSec else (displaySummary?.timerSec ?: timerSec)
                    val effTodayStudiedR = if (useLive) todayStudiedRWords.size else (displaySummary?.todayStudiedRCount ?: 0)
                    val effMasteredR = if (useLive) masteredRWords.size else (displaySummary?.masteredRCount ?: 0)
                    val effWriteUnmastered = if (useLive) writeUnmasteredWords.size else (displaySummary?.writeUnmasteredCount ?: 0)
                    val effProxyResumeRemain = if (useLive) activeProxyResumeRemainingCount else (displaySummary?.activeProxyResumeRemainingCount ?: 0)
                    val effReadingResumeSummary = if (useLive) activeReadingResumeSummary else displaySummary?.activeReadingResumeSummary
                    val effBookTitle = if (useLive) {
                        currentWordbook?.title?.ifBlank { "当前词书" } ?: "当前词书"
                    } else {
                        displaySummary?.bookTitle?.ifBlank { currentWordbook?.title.orEmpty() }?.ifBlank { "当前词书" } ?: "当前词书"
                    }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 模块⑤：黑金主卡 · 每日测试入口
                    val heroShape = RoundedCornerShape(18.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(heroShape)
                            .background(palette.heroBg)
                            .border(1.dp, palette.heroBorder, heroShape)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text(
                                    text = "$effHeroPct%",
                                    color = palette.heroText,
                                    fontSize = 34.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 34.sp,
                                    letterSpacing = (-0.6).sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    maxLines = 1
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = effHeroTitle,
                                        color = palette.heroText,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 20.sp,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = effHeroSubtitle,
                                        color = palette.heroMuted,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // 46.dp 纯金圆形播放键：仅测今日到期的阅读终检词（严格按 Day 3 最早先于 Day 2 顺序，支持中途退出续测）
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(palette.gold)
                                    .clickable { launchHeroFinalCheck() },
                                contentAlignment = Alignment.Center
                            ) {
                                HubPlayTriangleIcon(color = Color(0xFF141311), size = 17.dp)
                            }
                        }

                        // 3.dp 进度条
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(palette.heroTrack)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((effHeroPct / 100f).coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .background(palette.gold)
                            )
                        }

                        // 1.dp 分割线
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(palette.heroDivider)
                        )

                        // 38.dp 错题底栏
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp)
                                .clickable {
                                    pipelineActive = false
                                    activePage = ReadingTabPage.ERRORS
                                }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (effMistakeCount > 0) palette.red else palette.heroMuted)
                                )
                                Text(
                                    text = if (effMistakeCount > 0) {
                                        "今日错题 $effMistakeCount 词"
                                    } else {
                                        "今日零错题"
                                    },
                                    color = palette.heroMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }

                            if (effMistakeCount > 0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "去重刷",
                                        color = palette.gold,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    HubChevronRightIcon(color = palette.gold, size = 12.dp)
                                }
                            }
                        }
                    }

                    // 2×2 等高紧凑数据卡网格（118.dp 高度，10.dp 间距，贴底 2.dp 进度条，零废话）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // ① 在学词书
                        CompactModuleCard(
                            title = "在学词书",
                            topRight = { HubChevronRightIcon(color = palette.inkMuted, size = 14.dp) },
                            midSlot = {
                                Box(
                                    modifier = Modifier
                                        .height(20.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(palette.subtle)
                                        .border(1.dp, palette.border, RoundedCornerShape(5.dp))
                                        .padding(horizontal = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = when {
                                            effChaptersCount == 0 -> "全部单元"
                                            effUnfinishedUnits > 0 -> "剩 $effUnfinishedUnits/$effChaptersCount 单元"
                                            else -> "全部 $effChaptersCount 单元"
                                        },
                                        color = palette.ink,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            count = effActiveBookCount,
                            countColor = palette.ink,
                            bottomIcon = { HubOpenBookIcon(color = palette.inkMuted, size = 18.dp) },
                            edgeBarColor = palette.gold,
                            edgeBarProgress = effAllReadingRatio,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                currentWordbook?.let { onOpenReadingWordList(it) }
                            }
                        )

                        // ② 第二天（展示第二天冻结/待检的 R 词）
                        CompactModuleCard(
                            title = "第二天",
                            topRight = {
                                when {
                                    effDueD2 > 0 -> HubSmallTag(
                                        text = if (effTimerSec > 0) "${effTimerSec}s" else "可测",
                                        bg = palette.greenSoft,
                                        border = palette.greenBorder,
                                        fg = palette.green
                                    )
                                    effFrozenD2 > 0 -> HubSmallTag(
                                        text = "冻结中",
                                        bg = palette.goldSoft,
                                        border = palette.goldBorder,
                                        fg = palette.gold
                                    )
                                    else -> HubChevronRightIcon(color = palette.inkMuted, size = 14.dp)
                                }
                            },
                            midSlot = {
                                Text(
                                    text = if (effAllD2 > 0) {
                                        "待检 $effDueD2 · 冻 $effFrozenD2"
                                    } else {
                                        "无待检"
                                    },
                                    color = palette.inkSec,
                                    fontSize = 11.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            count = effAllD2,
                            countColor = if (effDueD2 > 0) palette.green else palette.ink,
                            bottomIcon = { HubShuffleIcon(color = palette.inkMuted, size = 18.dp) },
                            edgeBarColor = if (effDueD2 > 0) palette.green else palette.gold,
                            edgeBarProgress = if (effAllD2 == 0) 0f else {
                                if (effDueD2 > 0) {
                                    (effDueD2.toFloat() / effAllD2).coerceIn(0.15f, 1f)
                                } else {
                                    0.22f
                                }
                            },
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                pipelineActive = false
                                finalCheckScope = FinalCheckDayScope.DAY2
                                finalCheckAutoStart = false
                                finalCheckSessionKey = System.nanoTime()
                                activePage = ReadingTabPage.FINAL_CHECK
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // ③ 第三天（展示第三天冻结/待检毕业关的 R 词）
                        CompactModuleCard(
                            title = "第三天",
                            topRight = {
                                when {
                                    effDueD3 > 0 -> HubSmallTag(
                                        text = if (effTimerSec > 0) "${effTimerSec}s" else "可测",
                                        bg = palette.greenSoft,
                                        border = palette.greenBorder,
                                        fg = palette.green
                                    )
                                    effFrozenD3 > 0 -> HubSmallTag(
                                        text = "冻结中",
                                        bg = palette.goldSoft,
                                        border = palette.goldBorder,
                                        fg = palette.gold
                                    )
                                    else -> HubSmallTag(
                                        text = if (effTimerSec > 0) "${effTimerSec}s" else "不限时",
                                        bg = palette.greenSoft,
                                        border = palette.greenBorder,
                                        fg = palette.green
                                    )
                                }
                            },
                            midSlot = {
                                Text(
                                    text = if (effAllD3 > 0) {
                                        "待检 $effDueD3 · 冻 $effFrozenD3"
                                    } else {
                                        "无待检"
                                    },
                                    color = palette.inkSec,
                                    fontSize = 11.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            count = effAllD3,
                            countColor = if (effDueD3 > 0) palette.green else palette.ink,
                            bottomIcon = { HubShieldCheckIcon(color = palette.inkMuted, size = 18.dp) },
                            edgeBarColor = palette.green,
                            edgeBarProgress = if (effAllD3 == 0) 0f else {
                                if (effDueD3 > 0) {
                                    (effDueD3.toFloat() / effAllD3).coerceIn(0.15f, 1f)
                                } else {
                                    0.22f
                                }
                            },
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                pipelineActive = false
                                finalCheckScope = FinalCheckDayScope.DAY3
                                finalCheckAutoStart = false
                                finalCheckSessionKey = System.nanoTime()
                                activePage = ReadingTabPage.FINAL_CHECK
                            }
                        )

                        // ④ 错题集合（顶部只保留右箭头 ›，严禁重复显示数量角标）
                        CompactModuleCard(
                            title = "错题集合",
                            topRight = { HubChevronRightIcon(color = palette.inkMuted, size = 14.dp) },
                            midSlot = null,
                            count = effMistakeCount,
                            countColor = if (effMistakeCount > 0) palette.red else palette.ink,
                            bottomIcon = { HubRetryCycleIcon(color = palette.inkMuted, size = 18.dp) },
                            edgeBarColor = palette.red,
                            edgeBarProgress = if (effMistakeCount == 0) 0f else {
                                (effMistakeCount.toFloat() / maxOf(effAllReadingSize.coerceAtMost(25), effMistakeCount, 1)).coerceIn(0.12f, 1f)
                            },
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                pipelineActive = false
                                activePage = ReadingTabPage.ERRORS
                            }
                        )
                    }

                    // 中途退出续刷提醒方框（与阅读代刷同款体验：R 轨未完成时可一键接着续）
                    if (!effReadingResumeSummary.isNullOrBlank()) {
                        val resumeBoxShape = RoundedCornerShape(12.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(resumeBoxShape)
                                .background(palette.goldSoft)
                                .border(1.dp, palette.goldBorder, resumeBoxShape)
                                .combinedClickable(
                                    onClick = {
                                        if (hasLoadedSnapshot) {
                                            pipelineActive = false
                                            resumeReadingSession()
                                        }
                                    },
                                    onLongClick = {
                                        if (hasLoadedSnapshot) pendingClearResumeType = "READING"
                                    }
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = effReadingResumeSummary,
                                color = palette.gold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "继续刷 ›",
                                color = palette.gold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }

                    // 底部 64.dp 紧凑数据条（今日已阅 | 已标熟 (R)）
                    val stripShape = RoundedCornerShape(16.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clip(stripShape)
                            .background(palette.surface)
                            .border(1.dp, palette.border, stripShape),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable {
                                    progressDetailInitialTab = 0
                                    activePage = ReadingTabPage.PROGRESS_DETAIL
                                }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "今日已阅",
                                    color = palette.inkSec,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "$effTodayStudiedR 词",
                                    color = palette.ink,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                            HubMiniThreeBars(color = palette.gold)
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(28.dp)
                                .background(palette.border)
                        )

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable {
                                    progressDetailInitialTab = 2
                                    activePage = ReadingTabPage.PROGRESS_DETAIL
                                }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "已标熟 (R)",
                                    color = palette.inkSec,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "$effMasteredR 词",
                                    color = palette.green,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                            HubChevronRightIcon(color = palette.inkMuted, size = 14.dp)
                        }
                    }

                    // 独立新增入口卡片：听写词书 · 阅读代刷（W 轨，与上方 R 轨两本账彻底分开）
                    val proxyCardShape = RoundedCornerShape(18.dp)
                    val proxyBrush = remember(palette.isDark) {
                        if (palette.isDark) {
                            Brush.linearGradient(listOf(Color(0xFF211D16), Color(0xFF2B2318)))
                        } else {
                            Brush.linearGradient(listOf(Color(0xFFFFFDF8), Color(0xFFFAF2E1)))
                        }
                    }
                    val proxyBorderColor = palette.gold.copy(alpha = 0.58f)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(proxyCardShape)
                            .background(proxyBrush)
                            .border(1.5.dp, proxyBorderColor, proxyCardShape)
                            .clickable {
                                pipelineActive = false
                                activePage = ReadingTabPage.W_PROXY_WORDBOOK
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF1D1B18))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "新增",
                                        color = Color(0xFFF5D68E),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Text(
                                    text = "听写词书 · 阅读代刷",
                                    color = palette.ink,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(palette.gold)
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "去选单元 ›",
                                    color = Color.White,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (palette.isDark) Color(0xFF332919) else Color(0xFFEFE6D5))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "$effBookTitle · 全词书 W/R",
                                    color = if (palette.isDark) Color(0xFFE9C37E) else Color(0xFF6E4D14),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }

                            if (effProxyResumeRemain > 0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(palette.surface)
                                            .border(1.dp, palette.goldBorder, RoundedCornerShape(5.dp))
                                            .combinedClickable(
                                                onClick = {
                                                    pipelineActive = false
                                                    activePage = ReadingTabPage.W_PROXY_WORDBOOK
                                                },
                                                onLongClick = {
                                                    if (hasLoadedSnapshot) pendingClearResumeType = "PROXY"
                                                }
                                            )
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "上次未完 · 剩 $effProxyResumeRemain 词",
                                            color = palette.gold,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            style = TextStyle(fontFeatureSettings = "tnum")
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(palette.redSoft)
                                            .border(1.dp, palette.redBorder, RoundedCornerShape(5.dp))
                                            .clickable {
                                                if (hasLoadedSnapshot) clearProxyResumeState()
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "清除",
                                            color = palette.red,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = "同步听写 $effWriteUnmastered 词 · W词通关顺序+1(满${effectiveWriteM}次进终检) · R词按阅读轨流转",
                            color = palette.inkSec,
                            fontSize = 11.5.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                }
            }

            if (pendingClearResumeType != null) {
                val isProxyClear = pendingClearResumeType == "PROXY"
                val clearLabel = if (isProxyClear) "阅读代刷" else "阅读学习"
                val clearSummary = if (isProxyClear) {
                    activeProxyResumeSummary ?: "上次未完 · 剩 $activeProxyResumeRemainingCount 词"
                } else {
                    activeReadingResumeSummary.orEmpty()
                }
                AlertDialog(
                    onDismissRequest = { pendingClearResumeType = null },
                    containerColor = palette.surface,
                    tonalElevation = 0.dp,
                    shape = RoundedCornerShape(16.dp),
                    title = {
                        Text(
                            text = "移除未完成的${clearLabel}？",
                            color = palette.ink,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "将清除当前「${clearSummary}」的续刷进度，方便你重新挑选单元或词数。已通关移交或已标熟的词条不会受影响。",
                                color = palette.inkSec,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.redSoft)
                                    .border(1.dp, palette.redBorder, RoundedCornerShape(10.dp))
                                    .clickable {
                                        pendingClearResumeType = null
                                        if (isProxyClear) {
                                            clearProxyResumeState()
                                        } else {
                                            clearReadingResumeState()
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Remove · 移除本次未完进度",
                                    color = palette.red,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(onClick = { pendingClearResumeType = null }) {
                            Text("取消", color = palette.inkSec)
                        }
                    }
                )
            }
        }

        ReadingTabPage.STEP1_DRILL -> {
            if (isLoading && allWords.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.pageBg)
                        .statusBarsPadding(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "正在加载词库...",
                        color = palette.inkSec,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                val activeSpec = step1Session ?: Step1SessionSpec(
                    key = 0L,
                    title = "$unitChipLabel · 英译汉",
                    words = step1Words,
                    isMistakeReview = false
                )
                Step1EnToCnScreen(
                    wordbookId = wbId,
                    sessionKey = activeSpec.key,
                    headerTitle = activeSpec.title,
                    initialWords = activeSpec.words,
                    isMistakeReview = activeSpec.isMistakeReview,
                    allPoolWords = activePoolWithDemoted,
                    distractorPools = distractorPools,
                    confusionHistory = confusionMap,
                    playingWordId = playingWordId,
                    onSpeak = { speakWord(it) },
                    onPrebuffer = { prebufferWords(it) },
                    onOpenWordDictionary = onOpenWordDictionary,
                    palette = palette,
                    repository = repository,
                    onWordsUpdated = { commitWordsUpdate(it, refreshGlobal = false) },
                    onBack = {
                        requestExitWithFocusGuard {
                            pipelineActive = false
                            step1Session = null
                            readingRemainingQueue = emptyList()
                            readingCheckpointRefreshTick += 1L
                            activePage = ReadingTabPage.HOME
                        }
                    },
                    onContinueStep2 = { nextStage2Words ->
                        val launchWords = nextStage2Words
                        val shuffledStage2 = launchWords.shuffled()
                        if (!activeSpec.isMistakeReview) {
                            if (shuffledStage2.isNotEmpty()) {
                                DualTrackQuizEngine.saveReadingCheckpoint(
                                    context = context,
                                    checkpoint = ReadingProxyCheckpoint(
                                        wordbookId = wbId,
                                        titleBase = readingBatchTitleBase,
                                        stage = 2,
                                        remainingWordIds = shuffledStage2.map { it.id },
                                        totalBatchCount = shuffledStage2.size,
                                        completedInBatch = 0,
                                        passedBatchIds = emptyList(),
                                        nextBatchesWordIds = readingRemainingQueue.map { it.id }
                                    )
                                )
                            } else if (readingRemainingQueue.isEmpty()) {
                                DualTrackQuizEngine.clearReadingCheckpoint(context, wbId)
                            }
                            readingCheckpointRefreshTick += 1L
                        }
                        step1Session = null
                        step2SessionKey = System.nanoTime()
                        step2SessionSpec = Step2ProxySessionSpec(
                            key = step2SessionKey,
                            words = shuffledStage2,
                            initialCompletedCount = 0,
                            initialBatchTotal = shuffledStage2.size,
                            preserveOrder = true
                        )
                        activePage = ReadingTabPage.STEP2_DRILL
                    },
                    onStageFinished = { latestWords ->
                        commitWordsUpdate(latestWords, refreshGlobal = true)
                        val nextStep2 = DualTrackQuizEngine.getStep2ReadingWords(
                            latestWords.filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ }
                        )
                        val existingCp = DualTrackQuizEngine.getReadingCheckpoint(context, wbId)
                        if (!activeSpec.isMistakeReview &&
                            readingRemainingQueue.isEmpty() &&
                            nextStep2.isEmpty() &&
                            existingCp?.stage != 2
                        ) {
                            DualTrackQuizEngine.clearReadingCheckpoint(context, wbId)
                            readingCheckpointRefreshTick += 1L
                        }
                        if (pipelineActive && nextStep2.isNotEmpty()) {
                            Toast.makeText(context, "英译汉已清，自动进入汉译英", Toast.LENGTH_SHORT).show()
                            step1Session = null
                            step2SessionKey = System.nanoTime()
                            step2SessionSpec = Step2ProxySessionSpec(
                                key = step2SessionKey,
                                words = nextStep2.shuffled(),
                                initialCompletedCount = 0,
                                initialBatchTotal = nextStep2.size,
                                preserveOrder = true
                            )
                            activePage = ReadingTabPage.STEP2_DRILL
                        }
                    },
                    initialPassedBatchIds = activeSpec.initialPassedIds,
                    initialPassedWords = activeSpec.initialPassedWords,
                    initialFailedBatchIds = activeSpec.initialFailedIds,
                    initialCompletedCount = activeSpec.initialCompletedCount,
                    initialBatchTotal = activeSpec.initialBatchTotal,
                    remainingBatchCount = readingRemainingQueue.size,
                    onStartNextBatch = if (activeSpec.isMistakeReview) {
                        null
                    } else {
                        {
                            val nextRaw = readingRemainingQueue
                            if (nextRaw.isNotEmpty()) {
                                val configuredChunk = DualTrackQuizEngine.getProxyBatchSize(context)
                                val nextBatch = if (configuredChunk > 0 && nextRaw.size > configuredChunk) nextRaw.take(configuredChunk) else nextRaw
                                val rest = if (configuredChunk > 0 && nextRaw.size > configuredChunk) nextRaw.drop(configuredChunk) else emptyList()
                                readingRemainingQueue = rest
                                DualTrackQuizEngine.saveReadingCheckpoint(
                                    context = context,
                                    checkpoint = ReadingProxyCheckpoint(
                                        wordbookId = wbId,
                                        titleBase = readingBatchTitleBase,
                                        stage = 1,
                                        remainingWordIds = nextBatch.map { it.id },
                                        totalBatchCount = nextBatch.size,
                                        completedInBatch = 0,
                                        passedBatchIds = emptyList(),
                                        failedBatchIds = emptyList(),
                                        nextBatchesWordIds = rest.map { it.id }
                                    )
                                )
                                readingCheckpointRefreshTick += 1L
                                val nextTitle = if (rest.isNotEmpty()) {
                                    "$readingBatchTitleBase · 本组 ${nextBatch.size} 词（余 ${rest.size}）"
                                } else {
                                    "$readingBatchTitleBase · 末组 ${nextBatch.size} 词"
                                }
                                step1Session = Step1SessionSpec(
                                    key = System.nanoTime(),
                                    title = nextTitle,
                                    words = nextBatch,
                                    isMistakeReview = false,
                                    initialPassedIds = emptySet(),
                                    initialFailedIds = emptySet(),
                                    initialCompletedCount = 0,
                                    initialBatchTotal = nextBatch.size
                                )
                                activePage = ReadingTabPage.STEP1_DRILL
                            }
                        }
                    },
                    onProxyProgressChanged = if (activeSpec.isMistakeReview) null else { remainingIds, completedCount, passedIds, failedIds ->
                        val cleanPassed = (passedIds - failedIds).toList()
                        val nextBatchIds = readingRemainingQueue.map { it.id }
                        if (remainingIds.isNotEmpty()) {
                            DualTrackQuizEngine.saveReadingCheckpoint(
                                context = context,
                                checkpoint = ReadingProxyCheckpoint(
                                    wordbookId = wbId,
                                    titleBase = readingBatchTitleBase,
                                    stage = 1,
                                    remainingWordIds = remainingIds,
                                    totalBatchCount = activeSpec.initialBatchTotal,
                                    completedInBatch = completedCount,
                                    passedBatchIds = cleanPassed,
                                    failedBatchIds = failedIds.toList(),
                                    nextBatchesWordIds = nextBatchIds
                                )
                            )
                        } else if (cleanPassed.isNotEmpty()) {
                            val existingCp = DualTrackQuizEngine.getReadingCheckpoint(context, wbId)
                            val alreadySameStage2 = existingCp != null &&
                                existingCp.stage == 2 &&
                                existingCp.completedInBatch == 0 &&
                                existingCp.remainingWordIds.size == cleanPassed.size &&
                                existingCp.remainingWordIds.toSet() == cleanPassed.toSet() &&
                                existingCp.nextBatchesWordIds == nextBatchIds
                            if (!alreadySameStage2) {
                                DualTrackQuizEngine.saveReadingCheckpoint(
                                    context = context,
                                    checkpoint = ReadingProxyCheckpoint(
                                        wordbookId = wbId,
                                        titleBase = readingBatchTitleBase,
                                        stage = 2,
                                        remainingWordIds = cleanPassed.shuffled(),
                                        totalBatchCount = cleanPassed.size,
                                        completedInBatch = 0,
                                        passedBatchIds = emptyList(),
                                        failedBatchIds = emptyList(),
                                        nextBatchesWordIds = nextBatchIds
                                    )
                                )
                            }
                        } else if (nextBatchIds.isNotEmpty()) {
                            DualTrackQuizEngine.saveReadingCheckpoint(
                                context = context,
                                checkpoint = ReadingProxyCheckpoint(
                                    wordbookId = wbId,
                                    titleBase = readingBatchTitleBase,
                                    stage = 1,
                                    remainingWordIds = emptyList(),
                                    totalBatchCount = 0,
                                    completedInBatch = 0,
                                    passedBatchIds = emptyList(),
                                    failedBatchIds = emptyList(),
                                    nextBatchesWordIds = nextBatchIds
                                )
                            )
                        } else {
                            DualTrackQuizEngine.clearReadingCheckpoint(context, wbId)
                        }
                    }
                )
            }
        }

        ReadingTabPage.STEP2_DRILL -> {
            val activeStep2 = step2SessionSpec ?: Step2ProxySessionSpec(
                key = step2SessionKey,
                words = step2Words,
                initialCompletedCount = 0,
                initialBatchTotal = step2Words.size,
                preserveOrder = false
            )
            Step2CnToEnScreen(
                wordbookId = wbId,
                sessionKey = activeStep2.key,
                initialWords = activeStep2.words,
                allPoolWords = activePoolWithDemoted,
                distractorPools = distractorPools,
                confusionHistory = confusionMap,
                playingWordId = playingWordId,
                onSpeak = { speakWord(it) },
                onPrebuffer = { prebufferWords(it) },
                onOpenWordDictionary = onOpenWordDictionary,
                palette = palette,
                repository = repository,
                onWordsUpdated = { commitWordsUpdate(it, refreshGlobal = false) },
                onBack = {
                    requestExitWithFocusGuard {
                        pipelineActive = false
                        step2SessionSpec = null
                        readingRemainingQueue = emptyList()
                        readingCheckpointRefreshTick += 1L
                        activePage = ReadingTabPage.HOME
                    }
                },
                onStageFinished = { latestWords ->
                    commitWordsUpdate(latestWords, refreshGlobal = true)
                    if (readingRemainingQueue.isEmpty()) {
                        DualTrackQuizEngine.clearReadingCheckpoint(context, wbId)
                    } else {
                        DualTrackQuizEngine.saveReadingCheckpoint(
                            context = context,
                            checkpoint = ReadingProxyCheckpoint(
                                wordbookId = wbId,
                                titleBase = readingBatchTitleBase,
                                stage = 1,
                                remainingWordIds = emptyList(),
                                totalBatchCount = 0,
                                completedInBatch = 0,
                                passedBatchIds = emptyList(),
                                nextBatchesWordIds = readingRemainingQueue.map { it.id }
                            )
                        )
                    }
                    readingCheckpointRefreshTick += 1L
                    if (pipelineActive) {
                        val latestR = latestWords.filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ }
                        val selIds = selectedReadingChapters.map { it.id }.toSet()
                        val selNames = selectedReadingChapters.map { it.name.trim() }.toSet()
                        val latestUnitR = if (selectedReadingChapters.isEmpty()) latestR else latestR.filter {
                            selIds.contains(it.chapterId) || (it.chapterName.isNotBlank() && selNames.contains(it.chapterName.trim()))
                        }
                        val nextStep1 = DualTrackQuizEngine.getStep1ReadingWords(latestUnitR)
                        if (nextStep1.isNotEmpty()) {
                            Toast.makeText(context, "汉译英已清，自动进入选定单元英译汉", Toast.LENGTH_SHORT).show()
                            step1Session = Step1SessionSpec(
                                key = System.nanoTime(),
                                title = "$unitChipLabel · 英译汉",
                                words = nextStep1,
                                isMistakeReview = false
                            )
                            activePage = ReadingTabPage.STEP1_DRILL
                        } else {
                            pipelineActive = false
                        }
                    }
                },
                mode = DrillTrackMode.R_TRACK,
                targetWriteStreak = effectiveWriteM,
                remainingBatchCount = readingRemainingQueue.size,
                initialCompletedCount = activeStep2.initialCompletedCount,
                initialBatchTotal = activeStep2.initialBatchTotal,
                preserveInputOrder = activeStep2.preserveOrder,
                onProxyProgressChanged = { remainingIds, completedCount ->
                    if (remainingIds.isNotEmpty()) {
                        DualTrackQuizEngine.saveReadingCheckpoint(
                            context = context,
                            checkpoint = ReadingProxyCheckpoint(
                                wordbookId = wbId,
                                titleBase = readingBatchTitleBase,
                                stage = 2,
                                remainingWordIds = remainingIds,
                                totalBatchCount = activeStep2.initialBatchTotal,
                                completedInBatch = completedCount,
                                passedBatchIds = emptyList(),
                                nextBatchesWordIds = readingRemainingQueue.map { it.id }
                            )
                        )
                    } else if (readingRemainingQueue.isNotEmpty()) {
                        DualTrackQuizEngine.saveReadingCheckpoint(
                            context = context,
                            checkpoint = ReadingProxyCheckpoint(
                                wordbookId = wbId,
                                titleBase = readingBatchTitleBase,
                                stage = 1,
                                remainingWordIds = emptyList(),
                                totalBatchCount = 0,
                                completedInBatch = 0,
                                passedBatchIds = emptyList(),
                                nextBatchesWordIds = readingRemainingQueue.map { it.id }
                            )
                        )
                    } else {
                        DualTrackQuizEngine.clearReadingCheckpoint(context, wbId)
                    }
                },
                onStartNextBatch = {
                    val nextRaw = readingRemainingQueue
                    if (nextRaw.isNotEmpty()) {
                        val configuredChunk = DualTrackQuizEngine.getProxyBatchSize(context)
                        val nextBatch = if (configuredChunk > 0 && nextRaw.size > configuredChunk) nextRaw.take(configuredChunk) else nextRaw
                        val rest = if (configuredChunk > 0 && nextRaw.size > configuredChunk) nextRaw.drop(configuredChunk) else emptyList()
                        readingRemainingQueue = rest
                        DualTrackQuizEngine.saveReadingCheckpoint(
                            context = context,
                            checkpoint = ReadingProxyCheckpoint(
                                wordbookId = wbId,
                                titleBase = readingBatchTitleBase,
                                stage = 1,
                                remainingWordIds = nextBatch.map { it.id },
                                totalBatchCount = nextBatch.size,
                                completedInBatch = 0,
                                passedBatchIds = emptyList(),
                                nextBatchesWordIds = rest.map { it.id }
                            )
                        )
                        readingCheckpointRefreshTick += 1L
                        val nextTitle = if (rest.isNotEmpty()) {
                            "$readingBatchTitleBase · 本组 ${nextBatch.size} 词（余 ${rest.size}）"
                        } else {
                            "$readingBatchTitleBase · 末组 ${nextBatch.size} 词"
                        }
                        step2SessionSpec = null
                        step1Session = Step1SessionSpec(
                            key = System.nanoTime(),
                            title = nextTitle,
                            words = nextBatch,
                            isMistakeReview = false,
                            initialPassedIds = emptySet(),
                            initialCompletedCount = 0,
                            initialBatchTotal = nextBatch.size
                        )
                        activePage = ReadingTabPage.STEP1_DRILL
                    }
                }
            )
        }

        ReadingTabPage.FINAL_CHECK -> {
            val scopedDueWords = when (finalCheckScope) {
                FinalCheckDayScope.DAY2 -> dueD2Words
                FinalCheckDayScope.DAY3 -> dueD3Words
                FinalCheckDayScope.ALL -> dueFinalWords
            }
            val scopedFrozenWords = when (finalCheckScope) {
                FinalCheckDayScope.DAY2 -> frozenD2Words
                FinalCheckDayScope.DAY3 -> frozenD3Words
                FinalCheckDayScope.ALL -> frozenFinalWords
            }
            val globalDistractorPool = remember(allWords, globalReadingWords) {
                (allWords + globalReadingWords).distinctBy { it.word.trim().lowercase(Locale.US) }
            }
            FinalCheckTwoPhaseScreen(
                wordbookId = wbId,
                sessionKey = finalCheckSessionKey,
                autoStart = finalCheckAutoStart,
                dayScope = finalCheckScope,
                chapters = readingChapters,
                initialCompletedTodayCount = todayFinalDoneCount,
                dueWords = scopedDueWords,
                frozenWords = scopedFrozenWords,
                allPoolWords = globalDistractorPool,
                distractorPools = distractorPools,
                confusionHistory = confusionMap,
                playingWordId = playingWordId,
                onSpeak = { speakWord(it) },
                onPrebuffer = { prebufferWords(it) },
                onOpenWordDictionary = onOpenWordDictionary,
                palette = palette,
                repository = repository,
                onWordsUpdated = {
                    commitWordsUpdate(it, refreshGlobal = true)
                },
                onFinalWordCompleted = { completedWordId ->
                    todayCompletedFinalIds = DualTrackQuizEngine.recordTodayFinalCompleted(
                        context = context,
                        wordbookId = "GLOBAL_R_TRACK",
                        wordId = completedWordId
                    )
                },
                onBack = {
                    requestExitWithFocusGuard {
                        pipelineActive = false
                        activePage = ReadingTabPage.HOME
                    }
                },
                onStageFinished = { latestWords ->
                    pipelineActive = false
                    commitWordsUpdate(latestWords, refreshGlobal = true)
                }
            )
        }

        ReadingTabPage.ERRORS -> {
            ReadingErrorNotebookScreen(
                wordbookId = wbId,
                allWordbookWords = globalReadingWords,
                globalScope = true,
                onBack = { activePage = ReadingTabPage.HOME },
                onPracticeWords = { title, words ->
                    val rWords = words.filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ }
                    pipelineActive = false
                    step1Session = Step1SessionSpec(
                        key = System.nanoTime(),
                        title = title,
                        words = if (rWords.isNotEmpty()) rWords else words,
                        isMistakeReview = true
                    )
                    activePage = ReadingTabPage.STEP1_DRILL
                }
            )
        }

        ReadingTabPage.PROGRESS_DETAIL -> {
            ReadingProgressDetailPage(
                initialTab = progressDetailInitialTab,
                todayWords = todayStudiedRWords,
                frozenWords = frozenFinalWords,
                masteredWords = masteredRWords,
                nowMs = nowMs,
                playingWordId = playingWordId,
                palette = palette,
                onSpeak = { speakWord(it) },
                onBack = { activePage = ReadingTabPage.HOME }
            )
        }

        ReadingTabPage.W_PROXY_WORDBOOK -> {
            val wb = currentWordbook
            if (wb != null) {
                WordListScreen(
                    wordbook = wb,
                    repository = repository,
                    onBack = {
                        proxyRemainingQueue = emptyList()
                        activePage = ReadingTabPage.HOME
                    },
                    onStartDictationSession = { _, _, _, _, _ -> },
                    trackFilter = null,
                    isReadingProxyMode = true,
                    onStartReadingProxyQuiz = { title, words ->
                        val cleanTitle = title.ifBlank { "阅读代刷" }
                        proxyBatchTitleBase = cleanTitle
                        val configuredChunk = DualTrackQuizEngine.getProxyBatchSize(context)
                        val firstBatch = if (configuredChunk > 0 && words.size > configuredChunk) words.take(configuredChunk) else words
                        val remaining = if (configuredChunk > 0 && words.size > configuredChunk) words.drop(configuredChunk) else emptyList()
                        proxyRemainingQueue = remaining
                        DualTrackQuizEngine.saveProxyCheckpoint(
                            context = context,
                            checkpoint = ReadingProxyCheckpoint(
                                wordbookId = wbId,
                                titleBase = cleanTitle,
                                stage = 1,
                                remainingWordIds = firstBatch.map { it.id },
                                totalBatchCount = firstBatch.size,
                                completedInBatch = 0,
                                passedBatchIds = emptyList(),
                                nextBatchesWordIds = remaining.map { it.id }
                            )
                        )
                        proxyCheckpointRefreshTick += 1L
                        val batchTitle = if (remaining.isNotEmpty()) {
                            "$cleanTitle · 本组 ${firstBatch.size} 词（余 ${remaining.size}）"
                        } else {
                            cleanTitle
                        }
                        wProxyStage1Session = Step1SessionSpec(
                            key = System.nanoTime(),
                            title = batchTitle,
                            words = firstBatch,
                            isMistakeReview = false,
                            initialPassedIds = emptySet(),
                            initialCompletedCount = 0,
                            initialBatchTotal = firstBatch.size
                        )
                        prebufferWords(firstBatch.take(4))
                        activePage = ReadingTabPage.W_PROXY_STEP1
                    },
                    proxyResumeSummary = activeProxyResumeSummary,
                    onResumeProxySession = {
                        val cp = DualTrackQuizEngine.getProxyCheckpoint(context, wbId)
                        if (cp == null) {
                            if (unifiedStep2Words.isNotEmpty()) {
                                proxyRemainingQueue = emptyList()
                                val pendingShuffled = unifiedStep2Words.shuffled()
                                wProxyStage2Session = Step2ProxySessionSpec(
                                    key = System.nanoTime(),
                                    words = pendingShuffled,
                                    initialCompletedCount = 0,
                                    initialBatchTotal = pendingShuffled.size,
                                    preserveOrder = true
                                )
                                activePage = ReadingTabPage.W_PROXY_STEP2
                            } else {
                                Toast.makeText(context, "暂无未完成的阅读代刷记录", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            val byId = (allWords + globalDemotedWords)
                                .filter { w ->
                                    w.studyStatus != 3 &&
                                        !(DualTrackQuizEngine.effectiveTrack(w) == DualTrackQuizEngine.TRACK_READ &&
                                            DualTrackQuizEngine.isInReadingDay2OrDay3(w))
                                }
                                .associateBy { it.id }
                            val failedSet = cp.failedBatchIds.toSet()
                            val curWords = cp.remainingWordIds.mapNotNull { byId[it] }
                            val passedWords = cp.passedBatchIds
                                .asSequence()
                                .filter { it !in failedSet }
                                .distinct()
                                .mapNotNull { byId[it] }
                                .toList()
                            val nextWords = cp.nextBatchesWordIds.mapNotNull { byId[it] }
                            proxyBatchTitleBase = cp.titleBase.ifBlank { "阅读代刷" }
                            if (curWords.isNotEmpty()) {
                                proxyRemainingQueue = nextWords
                                if (cp.stage == 2) {
                                    wProxyStage2Session = Step2ProxySessionSpec(
                                        key = System.nanoTime(),
                                        words = curWords,
                                        initialCompletedCount = cp.completedInBatch,
                                        initialBatchTotal = cp.totalBatchCount.coerceAtLeast(cp.completedInBatch + curWords.size),
                                        preserveOrder = true
                                    )
                                    activePage = ReadingTabPage.W_PROXY_STEP2
                                } else {
                                    val batchTotal = cp.totalBatchCount.coerceAtLeast(cp.completedInBatch + curWords.size)
                                    val title = if (nextWords.isNotEmpty()) {
                                        "$proxyBatchTitleBase · 续刷（余 ${curWords.size + nextWords.size}）"
                                    } else {
                                        "$proxyBatchTitleBase · 续刷（剩 ${curWords.size} 词）"
                                    }
                                    wProxyStage1Session = Step1SessionSpec(
                                        key = System.nanoTime(),
                                        title = title,
                                        words = curWords,
                                        isMistakeReview = false,
                                        initialPassedIds = passedWords.map { it.id }.toSet(),
                                        initialPassedWords = passedWords,
                                        initialFailedIds = failedSet,
                                        initialCompletedCount = cp.completedInBatch,
                                        initialBatchTotal = batchTotal
                                    )
                                    activePage = ReadingTabPage.W_PROXY_STEP1
                                }
                            } else if (passedWords.isNotEmpty()) {
                                val shuffledStage2 = passedWords.shuffled()
                                proxyRemainingQueue = nextWords
                                DualTrackQuizEngine.saveProxyCheckpoint(
                                    context = context,
                                    checkpoint = ReadingProxyCheckpoint(
                                        wordbookId = wbId,
                                        titleBase = proxyBatchTitleBase,
                                        stage = 2,
                                        remainingWordIds = shuffledStage2.map { it.id },
                                        totalBatchCount = shuffledStage2.size,
                                        completedInBatch = 0,
                                        passedBatchIds = emptyList(),
                                        failedBatchIds = emptyList(),
                                        nextBatchesWordIds = nextWords.map { it.id }
                                    )
                                )
                                proxyCheckpointRefreshTick += 1L
                                wProxyStage2Session = Step2ProxySessionSpec(
                                    key = System.nanoTime(),
                                    words = shuffledStage2,
                                    initialCompletedCount = 0,
                                    initialBatchTotal = shuffledStage2.size,
                                    preserveOrder = true
                                )
                                activePage = ReadingTabPage.W_PROXY_STEP2
                            } else if (nextWords.isNotEmpty()) {
                                val configuredChunk = DualTrackQuizEngine.getProxyBatchSize(context)
                                val nextBatch = if (configuredChunk > 0 && nextWords.size > configuredChunk) nextWords.take(configuredChunk) else nextWords
                                val rest = if (configuredChunk > 0 && nextWords.size > configuredChunk) nextWords.drop(configuredChunk) else emptyList()
                                proxyRemainingQueue = rest
                                DualTrackQuizEngine.saveProxyCheckpoint(
                                    context = context,
                                    checkpoint = ReadingProxyCheckpoint(
                                        wordbookId = wbId,
                                        titleBase = proxyBatchTitleBase,
                                        stage = 1,
                                        remainingWordIds = nextBatch.map { it.id },
                                        totalBatchCount = nextBatch.size,
                                        completedInBatch = 0,
                                        passedBatchIds = emptyList(),
                                        nextBatchesWordIds = rest.map { it.id }
                                    )
                                )
                                proxyCheckpointRefreshTick += 1L
                                val title = if (rest.isNotEmpty()) {
                                    "$proxyBatchTitleBase · 本组 ${nextBatch.size} 词（余 ${rest.size}）"
                                } else {
                                    "$proxyBatchTitleBase · 末组 ${nextBatch.size} 词"
                                }
                                wProxyStage1Session = Step1SessionSpec(
                                    key = System.nanoTime(),
                                    title = title,
                                    words = nextBatch,
                                    isMistakeReview = false,
                                    initialPassedIds = emptySet(),
                                    initialCompletedCount = 0,
                                    initialBatchTotal = nextBatch.size
                                )
                                activePage = ReadingTabPage.W_PROXY_STEP1
                            } else {
                                DualTrackQuizEngine.clearProxyCheckpoint(context, wbId)
                                proxyCheckpointRefreshTick += 1L
                                Toast.makeText(context, "上次代刷词条已全部处理完毕", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onClearProxySession = { clearProxyResumeState() },
                    onOpenWordDictionary = onOpenWordDictionary
                )
            }
        }

        ReadingTabPage.W_PROXY_STEP1 -> {
            val spec = wProxyStage1Session
            if (spec == null) {
                activePage = ReadingTabPage.W_PROXY_WORDBOOK
            } else {
                Step1EnToCnScreen(
                    wordbookId = wbId,
                    sessionKey = spec.key,
                    headerTitle = spec.title,
                    initialWords = spec.words,
                    isMistakeReview = false,
                    allPoolWords = activePoolWithDemoted,
                    distractorPools = distractorPools,
                    confusionHistory = confusionMap,
                    playingWordId = playingWordId,
                    onSpeak = { speakWord(it) },
                    onPrebuffer = { prebufferWords(it) },
                    onOpenWordDictionary = onOpenWordDictionary,
                    palette = palette,
                    repository = repository,
                    onWordsUpdated = { commitWordsUpdate(it, refreshGlobal = false) },
                    onBack = {
                        requestExitWithFocusGuard {
                            wProxyStage1Session = null
                            proxyRemainingQueue = emptyList()
                            proxyCheckpointRefreshTick += 1L
                            activePage = ReadingTabPage.W_PROXY_WORDBOOK
                        }
                    },
                    onContinueStep2 = { nextStage2Words ->
                        val launchWords = nextStage2Words
                        val shuffledStage2 = launchWords.shuffled()
                        if (shuffledStage2.isNotEmpty()) {
                            DualTrackQuizEngine.saveProxyCheckpoint(
                                context = context,
                                checkpoint = ReadingProxyCheckpoint(
                                    wordbookId = wbId,
                                    titleBase = proxyBatchTitleBase,
                                    stage = 2,
                                    remainingWordIds = shuffledStage2.map { it.id },
                                    totalBatchCount = shuffledStage2.size,
                                    completedInBatch = 0,
                                    passedBatchIds = emptyList(),
                                    nextBatchesWordIds = proxyRemainingQueue.map { it.id }
                                )
                            )
                        } else if (proxyRemainingQueue.isEmpty()) {
                            DualTrackQuizEngine.clearProxyCheckpoint(context, wbId)
                        }
                        proxyCheckpointRefreshTick += 1L
                        wProxyStage1Session = null
                        wProxyStage2Session = Step2ProxySessionSpec(
                            key = System.nanoTime(),
                            words = shuffledStage2,
                            initialCompletedCount = 0,
                            initialBatchTotal = shuffledStage2.size,
                            preserveOrder = true
                        )
                        activePage = ReadingTabPage.W_PROXY_STEP2
                    },
                    onStageFinished = { latestWords ->
                        commitWordsUpdate(latestWords, refreshGlobal = true)
                        if (proxyRemainingQueue.isEmpty()) {
                            val existingCp = DualTrackQuizEngine.getProxyCheckpoint(context, wbId)
                            val wPending = DualTrackQuizEngine.getWriteProxyPendingStage2Words(latestWords, effectiveWriteM)
                            val rPending = DualTrackQuizEngine.getStep2ReadingWords(
                                latestWords.filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ }
                            )
                            if (wPending.isEmpty() && rPending.isEmpty() && existingCp?.stage != 2) {
                                DualTrackQuizEngine.clearProxyCheckpoint(context, wbId)
                                proxyCheckpointRefreshTick += 1L
                            }
                        }
                    },
                    mode = DrillTrackMode.PROXY_MIXED,
                    targetWriteStreak = effectiveWriteM,
                    initialPassedBatchIds = spec.initialPassedIds,
                    initialPassedWords = spec.initialPassedWords,
                    initialFailedBatchIds = spec.initialFailedIds,
                    initialCompletedCount = spec.initialCompletedCount,
                    initialBatchTotal = spec.initialBatchTotal,
                    remainingBatchCount = proxyRemainingQueue.size,
                    onStartNextBatch = {
                        val nextRaw = proxyRemainingQueue
                        if (nextRaw.isNotEmpty()) {
                            val configuredChunk = DualTrackQuizEngine.getProxyBatchSize(context)
                            val nextBatch = if (configuredChunk > 0 && nextRaw.size > configuredChunk) nextRaw.take(configuredChunk) else nextRaw
                            val rest = if (configuredChunk > 0 && nextRaw.size > configuredChunk) nextRaw.drop(configuredChunk) else emptyList()
                            proxyRemainingQueue = rest
                            DualTrackQuizEngine.saveProxyCheckpoint(
                                context = context,
                                checkpoint = ReadingProxyCheckpoint(
                                    wordbookId = wbId,
                                    titleBase = proxyBatchTitleBase,
                                    stage = 1,
                                    remainingWordIds = nextBatch.map { it.id },
                                    totalBatchCount = nextBatch.size,
                                    completedInBatch = 0,
                                    passedBatchIds = emptyList(),
                                    failedBatchIds = emptyList(),
                                    nextBatchesWordIds = rest.map { it.id }
                                )
                            )
                            proxyCheckpointRefreshTick += 1L
                            val nextTitle = if (rest.isNotEmpty()) {
                                "$proxyBatchTitleBase · 本组 ${nextBatch.size} 词（余 ${rest.size}）"
                            } else {
                                "$proxyBatchTitleBase · 末组 ${nextBatch.size} 词"
                            }
                            wProxyStage1Session = Step1SessionSpec(
                                key = System.nanoTime(),
                                title = nextTitle,
                                words = nextBatch,
                                isMistakeReview = false,
                                initialPassedIds = emptySet(),
                                initialFailedIds = emptySet(),
                                initialCompletedCount = 0,
                                initialBatchTotal = nextBatch.size
                            )
                            activePage = ReadingTabPage.W_PROXY_STEP1
                        }
                    },
                    onProxyProgressChanged = { remainingIds, completedCount, passedIds, failedIds ->
                        val cleanPassed = (passedIds - failedIds).toList()
                        val nextBatchIds = proxyRemainingQueue.map { it.id }
                        if (remainingIds.isNotEmpty()) {
                            DualTrackQuizEngine.saveProxyCheckpoint(
                                context = context,
                                checkpoint = ReadingProxyCheckpoint(
                                    wordbookId = wbId,
                                    titleBase = proxyBatchTitleBase,
                                    stage = 1,
                                    remainingWordIds = remainingIds,
                                    totalBatchCount = spec.initialBatchTotal,
                                    completedInBatch = completedCount,
                                    passedBatchIds = cleanPassed,
                                    failedBatchIds = failedIds.toList(),
                                    nextBatchesWordIds = nextBatchIds
                                )
                            )
                        } else if (cleanPassed.isNotEmpty()) {
                            val existingCp = DualTrackQuizEngine.getProxyCheckpoint(context, wbId)
                            val alreadySameStage2 = existingCp != null &&
                                existingCp.stage == 2 &&
                                existingCp.completedInBatch == 0 &&
                                existingCp.remainingWordIds.size == cleanPassed.size &&
                                existingCp.remainingWordIds.toSet() == cleanPassed.toSet() &&
                                existingCp.nextBatchesWordIds == nextBatchIds
                            if (!alreadySameStage2) {
                                DualTrackQuizEngine.saveProxyCheckpoint(
                                    context = context,
                                    checkpoint = ReadingProxyCheckpoint(
                                        wordbookId = wbId,
                                        titleBase = proxyBatchTitleBase,
                                        stage = 2,
                                        remainingWordIds = cleanPassed.shuffled(),
                                        totalBatchCount = cleanPassed.size,
                                        completedInBatch = 0,
                                        passedBatchIds = emptyList(),
                                        failedBatchIds = emptyList(),
                                        nextBatchesWordIds = nextBatchIds
                                    )
                                )
                            }
                        } else if (nextBatchIds.isNotEmpty()) {
                            DualTrackQuizEngine.saveProxyCheckpoint(
                                context = context,
                                checkpoint = ReadingProxyCheckpoint(
                                    wordbookId = wbId,
                                    titleBase = proxyBatchTitleBase,
                                    stage = 1,
                                    remainingWordIds = emptyList(),
                                    totalBatchCount = 0,
                                    completedInBatch = 0,
                                    passedBatchIds = emptyList(),
                                    failedBatchIds = emptyList(),
                                    nextBatchesWordIds = nextBatchIds
                                )
                            )
                        } else {
                            DualTrackQuizEngine.clearProxyCheckpoint(context, wbId)
                        }
                    }
                )
            }
        }

        ReadingTabPage.W_PROXY_STEP2 -> {
            val spec2 = wProxyStage2Session
            if (spec2 == null) {
                activePage = ReadingTabPage.W_PROXY_WORDBOOK
            } else {
                Step2CnToEnScreen(
                    wordbookId = wbId,
                    sessionKey = spec2.key,
                    initialWords = spec2.words,
                    allPoolWords = activePoolWithDemoted,
                    distractorPools = distractorPools,
                    confusionHistory = confusionMap,
                    playingWordId = playingWordId,
                    onSpeak = { speakWord(it) },
                    onPrebuffer = { prebufferWords(it) },
                    onOpenWordDictionary = onOpenWordDictionary,
                    palette = palette,
                    repository = repository,
                    onWordsUpdated = { commitWordsUpdate(it, refreshGlobal = false) },
                    onBack = {
                        requestExitWithFocusGuard {
                            wProxyStage2Session = null
                            proxyRemainingQueue = emptyList()
                            proxyCheckpointRefreshTick += 1L
                            activePage = ReadingTabPage.W_PROXY_WORDBOOK
                            if (wbId.isNotBlank()) {
                                scope.launch {
                                    val freshBook = repository.getWords(wbId)
                                    val freshGlobal = repository.getAllGlobalReadingWords()
                                    if (freshBook.isNotEmpty()) {
                                        allWords = freshBook
                                    }
                                    globalReadingWords = freshGlobal
                                    DualTrackStudySnapshotCache.update(wbId, freshBook.ifEmpty { allWords }, freshGlobal)
                                    proxyCheckpointRefreshTick += 1L
                                }
                            }
                        }
                    },
                    onStageFinished = { latestWords ->
                        commitWordsUpdate(latestWords, refreshGlobal = true)
                        if (proxyRemainingQueue.isEmpty()) {
                            DualTrackQuizEngine.clearProxyCheckpoint(context, wbId)
                        } else {
                            DualTrackQuizEngine.saveProxyCheckpoint(
                                context = context,
                                checkpoint = ReadingProxyCheckpoint(
                                    wordbookId = wbId,
                                    titleBase = proxyBatchTitleBase,
                                    stage = 1,
                                    remainingWordIds = emptyList(),
                                    totalBatchCount = 0,
                                    completedInBatch = 0,
                                    passedBatchIds = emptyList(),
                                    nextBatchesWordIds = proxyRemainingQueue.map { it.id }
                                )
                            )
                        }
                        proxyCheckpointRefreshTick += 1L
                    },
                    mode = DrillTrackMode.PROXY_MIXED,
                    targetWriteStreak = effectiveWriteM,
                    remainingBatchCount = proxyRemainingQueue.size,
                    initialCompletedCount = spec2.initialCompletedCount,
                    initialBatchTotal = spec2.initialBatchTotal,
                    preserveInputOrder = spec2.preserveOrder,
                    onProxyProgressChanged = { remainingIds, completedCount ->
                        if (remainingIds.isNotEmpty()) {
                            DualTrackQuizEngine.saveProxyCheckpoint(
                                context = context,
                                checkpoint = ReadingProxyCheckpoint(
                                    wordbookId = wbId,
                                    titleBase = proxyBatchTitleBase,
                                    stage = 2,
                                    remainingWordIds = remainingIds,
                                    totalBatchCount = spec2.initialBatchTotal,
                                    completedInBatch = completedCount,
                                    passedBatchIds = emptyList(),
                                    nextBatchesWordIds = proxyRemainingQueue.map { it.id }
                                )
                            )
                        } else if (proxyRemainingQueue.isNotEmpty()) {
                            DualTrackQuizEngine.saveProxyCheckpoint(
                                context = context,
                                checkpoint = ReadingProxyCheckpoint(
                                    wordbookId = wbId,
                                    titleBase = proxyBatchTitleBase,
                                    stage = 1,
                                    remainingWordIds = emptyList(),
                                    totalBatchCount = 0,
                                    completedInBatch = 0,
                                    passedBatchIds = emptyList(),
                                    nextBatchesWordIds = proxyRemainingQueue.map { it.id }
                                )
                            )
                        } else {
                            DualTrackQuizEngine.clearProxyCheckpoint(context, wbId)
                        }
                    },
                    onStartNextBatch = {
                        val nextRaw = proxyRemainingQueue
                        if (nextRaw.isNotEmpty()) {
                            val configuredChunk = DualTrackQuizEngine.getProxyBatchSize(context)
                            val nextBatch = if (configuredChunk > 0 && nextRaw.size > configuredChunk) nextRaw.take(configuredChunk) else nextRaw
                            val rest = if (configuredChunk > 0 && nextRaw.size > configuredChunk) nextRaw.drop(configuredChunk) else emptyList()
                            proxyRemainingQueue = rest
                            DualTrackQuizEngine.saveProxyCheckpoint(
                                context = context,
                                checkpoint = ReadingProxyCheckpoint(
                                    wordbookId = wbId,
                                    titleBase = proxyBatchTitleBase,
                                    stage = 1,
                                    remainingWordIds = nextBatch.map { it.id },
                                    totalBatchCount = nextBatch.size,
                                    completedInBatch = 0,
                                    passedBatchIds = emptyList(),
                                    nextBatchesWordIds = rest.map { it.id }
                                )
                            )
                            proxyCheckpointRefreshTick += 1L
                            val nextTitle = if (rest.isNotEmpty()) {
                                "$proxyBatchTitleBase · 本组 ${nextBatch.size} 词（余 ${rest.size}）"
                            } else {
                                "$proxyBatchTitleBase · 末组 ${nextBatch.size} 词"
                            }
                            wProxyStage2Session = null
                            wProxyStage1Session = Step1SessionSpec(
                                key = System.nanoTime(),
                                title = nextTitle,
                                words = nextBatch,
                                isMistakeReview = false,
                                initialPassedIds = emptySet(),
                                initialCompletedCount = 0,
                                initialBatchTotal = nextBatch.size
                            )
                            activePage = ReadingTabPage.W_PROXY_STEP1
                        }
                    }
                )
            }
        }
    }
}

// ============================================================================
// 2×2 等高紧凑卡片 & 标签组件
// ============================================================================

@Composable
private fun ReadingHomeSkeleton(palette: ReadingHubPalette) {
    val infinite = rememberInfiniteTransition(label = "readingHomeSkeleton")
    val pulseAlpha by infinite.animateFloat(
        initialValue = 0.50f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeletonPulse"
    )
    val blockColor = palette.subtle.copy(alpha = pulseAlpha)
    val cardColor = palette.surface

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero 占位卡（120.dp）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(palette.heroBg)
                .border(1.dp, palette.heroBorder, RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(64.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.heroTrack.copy(alpha = pulseAlpha))
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Box(
                            modifier = Modifier
                                .width(116.dp)
                                .height(16.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(palette.heroTrack.copy(alpha = pulseAlpha))
                        )
                        Box(
                            modifier = Modifier
                                .width(148.dp)
                                .height(12.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(palette.heroTrack.copy(alpha = pulseAlpha * 0.85f))
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(palette.gold.copy(alpha = 0.45f * pulseAlpha))
                )
            }
        }

        // 2×2 卡片占位（118.dp）
        repeat(2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                repeat(2) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(118.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(cardColor)
                            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .width(68.dp)
                                .height(15.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(blockColor)
                        )
                        Box(
                            modifier = Modifier
                                .width(84.dp)
                                .height(13.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(blockColor)
                        )
                        Box(
                            modifier = Modifier
                                .width(52.dp)
                                .height(26.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(blockColor)
                        )
                    }
                }
            }
        }

        // 底部 64.dp 统计条占位
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(cardColor)
                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
        )

        // 阅读代刷卡片占位（110.dp）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(cardColor)
                .border(1.dp, palette.border, RoundedCornerShape(18.dp))
        )
    }
}

@Composable
private fun CompactModuleCard(
    title: String,
    topRight: @Composable () -> Unit,
    midSlot: (@Composable () -> Unit)?,
    count: Int,
    countColor: Color,
    bottomIcon: @Composable () -> Unit,
    edgeBarColor: Color,
    edgeBarProgress: Float,
    palette: ReadingHubPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .height(118.dp)
            .clip(shape)
            .background(palette.surface)
            .border(1.dp, palette.border, shape)
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 14.dp, end = 14.dp, top = 13.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    color = palette.ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 18.sp,
                    maxLines = 1
                )
                topRight()
            }

            if (midSlot != null) {
                midSlot()
            } else {
                Spacer(modifier = Modifier.height(18.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = count.toString(),
                        color = countColor,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 28.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "词",
                        color = palette.inkSec,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
                Box(modifier = Modifier.padding(bottom = 2.dp)) {
                    bottomIcon()
                }
            }
        }

        // 贴底 2.dp 进度条
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(2.dp)
                .background(palette.subtle)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(edgeBarProgress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(edgeBarColor)
            )
        }
    }
}

@Composable
private fun HubSmallTag(
    text: String,
    bg: Color,
    border: Color,
    fg: Color
) {
    Box(
        modifier = Modifier
            .height(20.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
    }
}

// ============================================================================
// 子页 1：英译汉 5 选 1 防蒙钻研（通过即落盘 stage1Done=true 流入「汉译英」）
// ============================================================================

@Composable
private fun Step1EnToCnScreen(
    wordbookId: String,
    sessionKey: Long,
    headerTitle: String,
    initialWords: List<WordItem>,
    isMistakeReview: Boolean,
    allPoolWords: List<WordItem>,
    distractorPools: QuizDistractorPools? = null,
    confusionHistory: Map<String, Set<String>>,
    playingWordId: String?,
    onSpeak: (WordItem) -> Unit,
    onPrebuffer: (List<WordItem>) -> Unit = {},
    onOpenWordDictionary: (String) -> Unit = {},
    palette: ReadingHubPalette,
    repository: WordbookRepository,
    onWordsUpdated: (List<WordItem>) -> Unit,
    onBack: () -> Unit,
    onContinueStep2: (List<WordItem>) -> Unit,
    onStageFinished: (List<WordItem>) -> Unit,
    mode: DrillTrackMode = DrillTrackMode.R_TRACK,
    targetWriteStreak: Int = 2,
    initialPassedBatchIds: Set<String> = emptySet(),
    initialPassedWords: List<WordItem> = emptyList(),
    initialFailedBatchIds: Set<String> = emptySet(),
    initialCompletedCount: Int = 0,
    initialBatchTotal: Int = initialWords.size,
    remainingBatchCount: Int = 0,
    onStartNextBatch: (() -> Unit)? = null,
    onProxyProgressChanged: ((remainingWordIds: List<String>, completedCount: Int, passedIds: Set<String>, failedIds: Set<String>) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val telemetry = remember(sessionKey) { ChoiceSessionTelemetryTracker() }
    val distractorTracker = remember(sessionKey) { DistractorSessionTracker(hardSkipWindow = 3) }
    val autoAdvanceDelayMs = remember(sessionKey) { DualTrackQuizEngine.getAutoAdvanceDelayMs(context) }
    val autoSpeakEnabled = remember(sessionKey) { DualTrackQuizEngine.isAutoSpeakEnabled(context) }
    val baseTrapProb = remember(sessionKey) { DualTrackQuizEngine.getNoneTrapPercent(context) / 100.0 }

    var queue by remember(sessionKey) { mutableStateOf(initialWords) }
    var cursor by remember(sessionKey) { mutableIntStateOf(0) }
    var totalTarget by remember(sessionKey) { mutableIntStateOf(initialBatchTotal.coerceAtLeast(initialWords.size)) }
    var clearedCount by remember(sessionKey) { mutableIntStateOf(initialCompletedCount) }
    var wrongCount by remember(sessionKey) { mutableIntStateOf(0) }
    var passedBatchIds by remember(sessionKey) { mutableStateOf(initialPassedBatchIds) }
    var failedInBatchIds by remember(sessionKey) { mutableStateOf(initialFailedBatchIds) }
    var reinforcedDoneIds by remember(sessionKey) { mutableStateOf<Set<String>>(emptySet()) }
    var lastWasNoneTrap by remember(sessionKey) { mutableStateOf(false) }
    var hasCommittedBatchStage1 by remember(sessionKey) { mutableStateOf(false) }

    var selectedIdx by remember(sessionKey, cursor) { mutableIntStateOf(-1) }
    var isAnswered by remember(sessionKey, cursor) { mutableStateOf(false) }
    var isCurrentCorrect by remember(sessionKey, cursor) { mutableStateOf(false) }
    var autoAdvancePaused by remember(sessionKey, cursor) { mutableStateOf(false) }
    var inspectedChoiceIdx by remember(sessionKey, cursor) { mutableStateOf<Int?>(null) }
    var latestSnapshot by remember { mutableStateOf(allPoolWords) }
    val activePersistJobs = remember(sessionKey) { mutableListOf<Job>() }
    fun trackPersistJob(block: suspend () -> Unit) {
        lateinit var job: Job
        job = scope.launch {
            try {
                withContext(NonCancellable) {
                    block()
                }
            } finally {
                activePersistJobs.remove(job)
            }
        }
        activePersistJobs.add(job)
    }

    var history by remember(sessionKey) { mutableStateOf<List<QuizHistoryItem>>(emptyList()) }
    var reviewIndex by remember(sessionKey) { mutableStateOf<Int?>(null) }
    var reviewInspectedChoiceIdx by remember(sessionKey, reviewIndex) { mutableStateOf<Int?>(null) }
    val openWordDictSafely: (String) -> Unit = { wordText ->
        telemetry.pauseTimer(countAsPause = true)
        if (isAnswered) autoAdvancePaused = true
        onOpenWordDictionary(wordText)
    }

    fun flushStep1Telemetry() {
        val recs = telemetry.consumeIfNotFlushed() ?: return
        val endTs = System.currentTimeMillis()
        val snapStartTs = telemetry.sessionStartTs
        val snapReplay = telemetry.replayCount
        val snapPause = telemetry.pauseCount
        val wRecs = recs.filter { DualTrackQuizEngine.effectiveTrack(it.word) == DualTrackQuizEngine.TRACK_WRITE }
        val rRecs = recs.filter { DualTrackQuizEngine.effectiveTrack(it.word) == DualTrackQuizEngine.TRACK_READ }
        if (wRecs.isNotEmpty() && mode == DrillTrackMode.PROXY_MIXED) {
            StudyTelemetryRepository.launchRecordChoiceSessionCompleted(
                context = context,
                repository = repository,
                payload = ChoiceSessionPayload(
                    startTs = snapStartTs,
                    endTs = endTs,
                    wordbookId = wordbookId,
                    track = StudyTelemetryConstants.TRACK_W,
                    route = StudyTelemetryConstants.ROUTE_READ_PREP,
                    stage = StudyTelemetryConstants.STAGE_PREP_1,
                    words = wRecs.map { it.word },
                    replayCnt = snapReplay,
                    pauseCnt = snapPause,
                    itemRecords = wRecs
                )
            )
        }
        if (rRecs.isNotEmpty()) {
            StudyTelemetryRepository.launchRecordChoiceSessionCompleted(
                context = context,
                repository = repository,
                payload = ChoiceSessionPayload(
                    startTs = snapStartTs,
                    endTs = endTs,
                    wordbookId = wordbookId,
                    track = StudyTelemetryConstants.TRACK_R,
                    route = StudyTelemetryConstants.ROUTE_R_3DAY,
                    stage = StudyTelemetryConstants.STAGE_DAY_1,
                    words = rRecs.map { it.word },
                    replayCnt = snapReplay,
                    pauseCnt = snapPause,
                    itemRecords = rRecs
                )
            )
        }
    }

    DisposableEffect(lifecycleOwner, sessionKey) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> telemetry.pauseTimer(countAsPause = true)
                Lifecycle.Event.ON_RESUME -> if (reviewIndex == null && !isAnswered) telemetry.resumeTimer()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            flushStep1Telemetry()
        }
    }

    LaunchedEffect(allPoolWords) {
        latestSnapshot = allPoolWords
    }

    val currentWord = queue.getOrNull(cursor)
    FocusLockGuardEffect(
        active = currentWord != null,
        sessionLabel = headerTitle
    )
    val questionCache = remember(sessionKey) { mutableStateMapOf<Int, DualTrackQuestion>() }
    var currentQuestion by remember(sessionKey, cursor, currentWord?.id) {
        val cached = questionCache[cursor]
        mutableStateOf(if (cached != null && cached.target.id == currentWord?.id) cached else null)
    }
    LaunchedEffect(sessionKey, cursor, queue.size, distractorPools) {
        val target = queue.getOrNull(cursor) ?: return@LaunchedEffect
        val cachedCur = questionCache[cursor]
        if (cachedCur != null && cachedCur.target.id == target.id) {
            currentQuestion = cachedCur
        } else {
            val built = withContext(Dispatchers.Default) {
                DualTrackQuizEngine.buildStage1Question(
                    target = target,
                    pool = allPoolWords,
                    lastWasNoneTrap = lastWasNoneTrap,
                    confusionHistory = confusionHistory,
                    baseTrapProbability = baseTrapProb,
                    pools = distractorPools,
                    sessionTracker = distractorTracker
                )
            }
            questionCache[cursor] = built
            currentQuestion = built
        }

        // 静默在后台提前预生成后续 3 题放进缓冲池，切下一题时 0ms 秒显
        var rollingTrap = questionCache[cursor]?.isNoneTrap ?: lastWasNoneTrap
        for (ahead in 1..3) {
            val nextIdx = cursor + ahead
            val nextWord = queue.getOrNull(nextIdx) ?: break
            val existing = questionCache[nextIdx]
            if (existing != null && existing.target.id == nextWord.id) {
                rollingTrap = existing.isNoneTrap
                continue
            }
            val prebuilt = withContext(Dispatchers.Default) {
                DualTrackQuizEngine.buildStage1Question(
                    target = nextWord,
                    pool = allPoolWords,
                    lastWasNoneTrap = rollingTrap,
                    confusionHistory = confusionHistory,
                    baseTrapProbability = baseTrapProb,
                    pools = distractorPools,
                    sessionTracker = distractorTracker
                )
            }
            questionCache[nextIdx] = prebuilt
            rollingTrap = prebuilt.isNoneTrap
        }
    }
    val question = currentQuestion

    LaunchedEffect(sessionKey, queue.size) {
        if (initialWords.isEmpty()) {
            onStageFinished(latestSnapshot)
        }
    }

    val deferStage1PersistToBatchEnd = onProxyProgressChanged != null && !isMistakeReview

    suspend fun commitBatchStage1DoneIfNeeded() {
        if (hasCommittedBatchStage1) return
        hasCommittedBatchStage1 = true
        val cleanPassedIds = passedBatchIds - failedInBatchIds
        if (cleanPassedIds.isEmpty()) return
        val resolvedPassed = DualTrackQuizEngine.resolveStage2HandoffWords(
            passedBatchIds = cleanPassedIds,
            failedBatchIds = failedInBatchIds,
            initialPassedWords = initialPassedWords,
            sessionQueue = queue,
            latestSnapshot = latestSnapshot,
            fallbackPool = allPoolWords
        )
        withContext(NonCancellable) {
            if (mode == DrillTrackMode.PROXY_MIXED) {
                val markedW = repository.batchMarkWriteProxyStage1Done(wordbookId, cleanPassedIds, targetWriteStreak)
                if (markedW.isNotEmpty()) {
                    latestSnapshot = markedW
                    onWordsUpdated(markedW)
                }
            }
            if (deferStage1PersistToBatchEnd) {
                val passedRWords = resolvedPassed.filter {
                    DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ
                }
                if (passedRWords.isNotEmpty()) {
                    val markedR = repository.batchMarkReadingStage1Done(wordbookId, passedRWords)
                    if (markedR.isNotEmpty()) {
                        latestSnapshot = markedR
                        onWordsUpdated(markedR)
                    }
                }
            }
        }
    }

    // 启用断点回调时，每答题/切词即时刷新持久化断点，防止中途退出丢失进度与已答错记录
    LaunchedEffect(cursor, isAnswered, queue.size, passedBatchIds.size, failedInBatchIds.size, sessionKey) {
        if (onProxyProgressChanged != null && queue.isNotEmpty()) {
            val nextIdx = if (isAnswered) cursor + 1 else cursor
            val remainIds = if (nextIdx < queue.size) {
                queue.subList(nextIdx, queue.size).map { it.id }
            } else {
                emptyList()
            }
            val remainUniqueCount = remainIds.distinct().size
            val completed = (totalTarget - remainUniqueCount).coerceIn(0, totalTarget)
            onProxyProgressChanged(remainIds, completed, passedBatchIds, failedInBatchIds)
            if (remainIds.isEmpty() && !hasCommittedBatchStage1) {
                trackPersistJob {
                    commitBatchStage1DoneIfNeeded()
                }
            }
        }
    }

    // 切到新词自动秒发音 + 后台预合成缓冲下 4 词（即使关闭自动发音也预热当前词与后续词，确保手点秒播）
    LaunchedEffect(currentWord?.id, cursor, sessionKey, reviewIndex) {
        if (currentWord != null && reviewIndex == null) {
            if (!isAnswered) {
                telemetry.onQuestionShown(currentWord, "${sessionKey}_${cursor}_${currentWord.id}")
                telemetry.resumeTimer()
            }
            val upcoming = (1..4).mapNotNull { queue.getOrNull(cursor + it) }
            if (autoSpeakEnabled) {
                onSpeak(currentWord)
                onPrebuffer(upcoming)
            } else {
                onPrebuffer(listOf(currentWord) + upcoming)
            }
        } else if (reviewIndex != null) {
            telemetry.pauseTimer(countAsPause = true)
        }
    }

    // 选对自动进入下一词（受「阅读与代刷设置」自动跳转节奏控制；设为 0 表示手动点下一词）
    LaunchedEffect(cursor, isAnswered, isCurrentCorrect, autoAdvancePaused, reviewIndex) {
        if (!isAnswered || !isCurrentCorrect || autoAdvancePaused || reviewIndex != null || autoAdvanceDelayMs <= 0L) {
            return@LaunchedEffect
        }
        delay(autoAdvanceDelayMs)
        if (cursor + 1 >= queue.size) {
            activePersistJobs.toList().joinAll()
            // 整组完成瞬间原子批量落盘 stage1Done / wProxyStage1Done，杜绝中途退出残留僵尸待清标记
            commitBatchStage1DoneIfNeeded()
            flushStep1Telemetry()
            val fresh = repository.getWords(wordbookId)
            val finalList = fresh.ifEmpty { latestSnapshot }
            latestSnapshot = finalList
            cursor += 1
            onStageFinished(finalList)
        } else {
            cursor += 1
        }
    }

    val canStepPrev = when (val rIdx = reviewIndex) {
        null -> history.isNotEmpty()
        else -> rIdx > 0
    }
    val isReinforceRound = currentWord != null && currentWord.id in failedInBatchIds
    val headerProgressBadge = when (val rIdx = reviewIndex) {
        null -> if (currentWord != null) {
            if (isReinforceRound) {
                "错词巩固 · 剩 ${(queue.size - cursor).coerceAtLeast(1)} 词"
            } else {
                val displayNum = (initialCompletedCount + cursor + 1).coerceAtMost(totalTarget)
                "$displayNum/$totalTarget"
            }
        } else null
        else -> "回顾 ${rIdx + 1}/${history.size}"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubPageHeader(
            title = headerTitle,
            rightBadge = headerProgressBadge,
            rightBadgePalette = if (isReinforceRound && reviewIndex == null) {
                palette.redSoft to palette.red
            } else {
                palette.goldSoft to palette.gold
            },
            rightBadgeBorder = if (isReinforceRound && reviewIndex == null) {
                palette.redBorder
            } else {
                palette.goldBorder
            },
            showPrevChip = currentWord != null || history.isNotEmpty(),
            prevChipEnabled = canStepPrev,
            onPrevClick = {
                if (isAnswered) autoAdvancePaused = true
                val curReview = reviewIndex
                if (curReview == null) {
                    if (history.isNotEmpty()) reviewIndex = history.lastIndex
                } else if (curReview > 0) {
                    reviewIndex = curReview - 1
                }
            },
            palette = palette,
            onBack = {
                scope.launch {
                    activePersistJobs.toList().joinAll()
                    onBack()
                }
            }
        )

        BackHandler {
            scope.launch {
                activePersistJobs.toList().joinAll()
                onBack()
            }
        }

        val reviewEntry = reviewIndex?.let { history.getOrNull(it) }
        if (reviewEntry != null) {
            val rWord = reviewEntry.word
            val rQuestion = reviewEntry.question
            val rOptionKeys = listOf("A", "B", "C", "D", "E")
            val isSpeaking = playingWordId == rWord.id
            val inspectedDistractorWord = reviewInspectedChoiceIdx
                ?.let { rQuestion.choices.getOrNull(it) }
                ?.takeIf { !it.isCorrect && !it.isNoneOption }
                ?.wordItem?.word
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RealWordInspectCard(
                    item = rWord,
                    badgeLabel = "回顾原词 · #${reviewIndex!! + 1}",
                    badgeSoft = palette.goldSoft,
                    badgeBorder = palette.goldBorder,
                    badgeFg = palette.gold,
                    isSpeaking = isSpeaking,
                    onSpeak = onSpeak,
                    palette = palette,
                    compareWithWord = inspectedDistractorWord,
                    onInspectDictionary = openWordDictSafely
                )

                DrillChoicesInspectionList(
                    choices = rQuestion.choices,
                    optionKeys = rOptionKeys,
                    isMonoChoices = false,
                    isAnswered = true,
                    selectedIdx = reviewEntry.selectedIdx,
                    inspectedIdx = reviewInspectedChoiceIdx,
                    playingWordId = playingWordId,
                    onSpeak = onSpeak,
                    onOptionClick = { idx ->
                        reviewInspectedChoiceIdx = if (reviewInspectedChoiceIdx == idx) null else idx
                    },
                    palette = palette,
                    compareTargetWord = rWord.word,
                    showChoicePosHint = rQuestion.showPosHint,
                    onInspectDictionary = openWordDictSafely
                )

                val bannerBg = if (reviewEntry.isCorrect) palette.greenSoft else palette.redSoft
                val bannerBorder = if (reviewEntry.isCorrect) palette.greenBorder else palette.redBorder
                val bannerFg = if (reviewEntry.isCorrect) palette.green else palette.red
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(bannerBg)
                        .border(1.dp, bannerBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = reviewEntry.feedbackText,
                        color = bannerFg,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 18.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (reviewIndex!! < history.lastIndex) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(palette.surface)
                                .border(1.dp, palette.border, CircleShape)
                                .clickable { reviewIndex = reviewIndex!! + 1 },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "下一回顾",
                                color = palette.ink,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1.3f)
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(palette.ink)
                            .clickable {
                                reviewIndex = null
                                if (!isAnswered) autoAdvancePaused = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (currentWord != null) "返回当前题" else "查看本组结果",
                            color = palette.pageBg,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else if (currentWord != null && question == null) {
            // 后台线程正在准备第 0 题（约 2~5ms），纯净占位防误判完成页
            Box(modifier = Modifier.weight(1f).fillMaxWidth())
        } else if (currentWord == null || question == null) {
            val nextStage2Words = remember(queue, initialPassedWords, latestSnapshot, allPoolWords, passedBatchIds, failedInBatchIds) {
                DualTrackQuizEngine.resolveStage2HandoffWords(
                    passedBatchIds = passedBatchIds,
                    failedBatchIds = failedInBatchIds,
                    initialPassedWords = initialPassedWords,
                    sessionQueue = queue,
                    latestSnapshot = latestSnapshot,
                    fallbackPool = allPoolWords
                )
            }
            val latestStep2Count = nextStage2Words.size
            val canLaunchNextBatchDirectly = latestStep2Count == 0 && remainingBatchCount > 0 && onStartNextBatch != null
            CompletionFlatState(
                badgeText = when {
                    mode == DrillTrackMode.PROXY_MIXED -> "阅读代刷 · 阶段 1 完成"
                    isMistakeReview -> "错题重刷完成"
                    else -> "第一步 · 英译汉完成"
                },
                badgeBg = palette.greenSoft,
                badgeBorder = palette.greenBorder,
                badgeFg = palette.green,
                title = when {
                    totalTarget == 0 && mode == DrillTrackMode.PROXY_MIXED -> "当前范围阶段 1 已无待刷词条"
                    totalTarget == 0 -> "当前单元英译汉已全部清空"
                    mode == DrillTrackMode.PROXY_MIXED -> "本批 ${totalTarget} 词英译汉处理完成"
                    else -> "本组 ${totalTarget} 词英译汉已完成"
                },
                subtitle = when {
                    totalTarget == 0 ->
                        "已过关词汇正在「汉译英」或「阅读终检」中流转，可点击下方按钮继续。"
                    isMistakeReview ->
                        "首过进入汉译英 ${latestStep2Count} 词 · 错词队尾巩固 ${failedInBatchIds.size} 词（首答曾错词仍保留错题标记，留待下轮重测）。"
                    else ->
                        "首过进入汉译英 ${latestStep2Count} 词 · 错词队尾巩固 ${failedInBatchIds.size} 词（不进本轮汉译英，留待下轮重测）。"
                },
                primaryButtonText = when {
                    latestStep2Count > 0 -> "立即进入汉译英 ($latestStep2Count 词)"
                    canLaunchNextBatchDirectly -> "继续下一组（剩余 $remainingBatchCount 词）"
                    else -> null
                },
                primaryButtonIsGreen = false,
                onPrimaryClick = {
                    if (latestStep2Count > 0) {
                        onContinueStep2(nextStage2Words)
                    } else {
                        onStartNextBatch?.invoke()
                    }
                },
                secondaryButtonText = if (mode == DrillTrackMode.PROXY_MIXED) "返回阅读代刷词书" else "返回词书",
                onSecondaryClick = onBack,
                palette = palette
            )
        } else {
            val optionKeys = listOf("A", "B", "C", "D", "E")
            val isSpeaking = playingWordId == currentWord.id
            val activeInspectedDistractorWord = if (isAnswered) {
                inspectedChoiceIdx
                    ?.let { question.choices.getOrNull(it) }
                    ?.takeIf { !it.isCorrect && !it.isNoneOption }
                    ?.wordItem?.word
            } else {
                null
            }
            val progressSliceStart = if (isAnswered && isCurrentCorrect) (cursor + 1).coerceAtMost(queue.size) else cursor
            val remainingUniqueCount = if (progressSliceStart < queue.size) {
                queue.subList(progressSliceStart, queue.size).map { it.id }.distinct().size
            } else {
                0
            }
            val resolvedUniqueCount = maxOf(
                passedBatchIds.size + reinforcedDoneIds.size,
                totalTarget - remainingUniqueCount
            ).coerceIn(0, totalTarget)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 进度细条（按本组已彻底清完的唯一词数推进，进入队尾巩固不溢出、不卡死）
                FlatProgressBar(
                    progress = if (totalTarget > 0) (resolvedUniqueCount.toFloat() / totalTarget).coerceIn(0f, 1f) else 0f,
                    trackColor = palette.subtle,
                    fillColor = if (isReinforceRound) palette.red else palette.gold
                )

                // 题干卡片（答后可点击暂停细看真实词条释义）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                        .clickable {
                            if (isAnswered) autoAdvancePaused = true
                            onSpeak(currentWord)
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val (promptHighlighted, hasPromptDiff) = remember(
                            question.promptText,
                            activeInspectedDistractorWord,
                            palette.ink,
                            palette.red,
                            palette.redSoft
                        ) {
                            buildConfusableHighlightedWord(
                                word = question.promptText,
                                referenceWord = activeInspectedDistractorWord,
                                baseColor = palette.ink,
                                diffColor = palette.red,
                                diffBgColor = palette.redSoft,
                                normalWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = promptHighlighted,
                            color = palette.ink,
                            fontSize = 21.sp,
                            fontWeight = if (hasPromptDiff) FontWeight.SemiBold else FontWeight.Bold,
                            lineHeight = 26.sp
                        )
                        val meta = currentWord.phonetic.trim()
                        if (meta.isNotBlank() || (question.showPosHint && question.targetPosHint.isNotBlank())) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (question.showPosHint && question.targetPosHint.isNotBlank()) {
                                    HubSmallTag(
                                        text = "考词性 · ${question.targetPosHint}",
                                        bg = palette.goldSoft,
                                        border = palette.goldBorder,
                                        fg = palette.gold
                                    )
                                }
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        color = palette.inkMuted,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (isSpeaking) palette.goldSoft else palette.pageBg)
                            .border(1.dp, if (isSpeaking) palette.gold else palette.border, CircleShape)
                            .clickable {
                                telemetry.recordReplay()
                                if (isAnswered) autoAdvancePaused = true
                                onSpeak(currentWord)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSpeaking) {
                            HubAnimatedVoiceWave(color = palette.gold)
                        } else {
                            HubSpeakerIcon(color = palette.ink, size = 15.dp)
                        }
                    }
                }

                // 5 选 1 选项列（答题后点击任意选项均可暂停自动跳转并展开真实词条详情）
                DrillChoicesInspectionList(
                    choices = question.choices,
                    optionKeys = optionKeys,
                    isMonoChoices = false,
                    isAnswered = isAnswered,
                    selectedIdx = selectedIdx,
                    inspectedIdx = inspectedChoiceIdx,
                    playingWordId = playingWordId,
                    onSpeak = onSpeak,
                    compareTargetWord = currentWord.word,
                    showChoicePosHint = question.showPosHint,
                    onInspectDictionary = openWordDictSafely,
                    onOptionClick = { idx ->
                        if (!isAnswered) {
                            val choice = question.choices[idx]
                            selectedIdx = idx
                            isAnswered = true
                            isCurrentCorrect = choice.isCorrect
                            telemetry.finishQuestion(
                                itemIndex = cursor + 1,
                                word = currentWord,
                                isCorrect = choice.isCorrect,
                                errType = if (choice.isCorrect) "" else StudyTelemetryConstants.ERR_CONFUSE,
                                userInput = if (choice.isCorrect) "-" else choice.text,
                                correctRef = DualTrackQuizEngine.formatDisplayMeaning(currentWord),
                                distractorWord = if (choice.isCorrect) "-" else (choice.wordItem?.word ?: choice.text)
                            )
                            lastWasNoneTrap = question.isNoneTrap
                            val now = System.currentTimeMillis()
                            val realDisp = DualTrackQuizEngine.formatDisplayMeaning(currentWord)
                            val isReadWord = DualTrackQuizEngine.effectiveTrack(currentWord) == DualTrackQuizEngine.TRACK_READ
                            val useRBehavior = mode == DrillTrackMode.R_TRACK || isReadWord
                            val wasFailedEarlier = currentWord.id in failedInBatchIds
                            val feedbackText = when {
                                choice.isCorrect && wasFailedEarlier ->
                                    "巩固答对 · 本轮首答曾错，已完成英译汉巩固（不进本轮汉译英，留待下轮重测）"
                                mode == DrillTrackMode.PROXY_MIXED && !isReadWord -> when {
                                    choice.isCorrect && question.isNoneTrap ->
                                        "识破防蒙陷阱（正解：$realDisp）· W词已挂入「待清汉译英」"
                                    choice.isCorrect ->
                                        "回答正确 · W词已挂入「待清汉译英」（汉译英通关后顺序次数 +1）"
                                    else ->
                                        "回答错误（正解：$realDisp）· 已放入队尾巩固（不进本轮汉译英）"
                                }
                                else -> when {
                                    choice.isCorrect && question.isNoneTrap ->
                                        "识破防蒙陷阱（正解：$realDisp）· 已流入「汉译英」"
                                    choice.isCorrect ->
                                        "回答正确 · 已流入「汉译英」"
                                    else ->
                                        "回答错误（正解：$realDisp）· 已放入队尾巩固并记入「错题集合」（不进本轮汉译英）"
                                }
                            }
                            history = history + QuizHistoryItem(
                                word = currentWord,
                                question = question,
                                selectedIdx = idx,
                                isCorrect = choice.isCorrect,
                                isTimeout = false,
                                feedbackText = feedbackText
                            )
                            if (choice.isCorrect) {
                                autoAdvancePaused = false
                                if (wasFailedEarlier) {
                                    // 队尾巩固答对：绝不加入 passedBatchIds，绝不写 stage1Done / wProxyStage1Done = true
                                    reinforcedDoneIds = reinforcedDoneIds + currentWord.id
                                    passedBatchIds = passedBatchIds - currentWord.id
                                    if (!useRBehavior) {
                                        trackPersistJob {
                                            val updated = repository.updateWordDualTrack(wordbookId, currentWord.id) { item ->
                                                item.copy(
                                                    wProxyStage1Done = false,
                                                    studyStatus = maxOf(item.studyStatus, 1),
                                                    lastStudiedTime = now
                                                )
                                            }
                                            if (updated.isNotEmpty()) {
                                                latestSnapshot = updated
                                                onWordsUpdated(updated)
                                            }
                                        }
                                    } else {
                                        trackPersistJob {
                                            val updated = repository.syncGlobalReadingWordUpdate(wordbookId, currentWord) { item ->
                                                if (item.studyStatus == 3 || DualTrackQuizEngine.isInReadingDay2OrDay3(item)) {
                                                    item.copy(lastStudiedTime = now)
                                                } else {
                                                    item.copy(
                                                        stage1Done = false,
                                                        stage2Done = false,
                                                        studyStatus = maxOf(item.studyStatus, 1),
                                                        lastStudiedTime = now
                                                    )
                                                }
                                            }
                                            if (updated.isNotEmpty()) {
                                                latestSnapshot = updated
                                                onWordsUpdated(updated)
                                            }
                                        }
                                    }
                                } else {
                                    // 首答一次过：正式晋级阶段 2「汉译英」
                                    clearedCount += 1
                                    passedBatchIds = passedBatchIds + currentWord.id
                                    if (!useRBehavior) {
                                        if (mode == DrillTrackMode.PROXY_MIXED) {
                                            // 阅读代刷模式：英译汉单题答对仅在内存 passedBatchIds 记账，整组完成才原子落盘 wProxyStage1Done = true
                                        } else {
                                            trackPersistJob {
                                                val updated = repository.updateWordDualTrack(wordbookId, currentWord.id) { item ->
                                                    val alreadyFullOrMastered = item.studyStatus == 3 ||
                                                        DualTrackQuizEngine.isWriteReadyForFinalCheck(item, targetWriteStreak)
                                                    if (alreadyFullOrMastered) {
                                                        item.copy(lastStudiedTime = now)
                                                    } else {
                                                        item.copy(
                                                            wProxyStage1Done = true,
                                                            studyStatus = if (item.studyStatus == 0) 1 else item.studyStatus,
                                                            lastStudiedTime = now
                                                        )
                                                    }
                                                }
                                                if (updated.isNotEmpty()) {
                                                    latestSnapshot = updated
                                                    onWordsUpdated(updated)
                                                }
                                            }
                                        }
                                    } else {
                                        if (isMistakeReview) {
                                            ReadingMistakeRepository.markWordResolvedGlobally(context, currentWord.word)
                                        }
                                        if (deferStage1PersistToBatchEnd) {
                                            // 分组断点模式：与 W 词保持一致，单题答对先在内存 passedBatchIds + 断点中记账，整组完成才原子批量落盘 stage1Done = true
                                        } else {
                                            trackPersistJob {
                                                val updated = repository.syncGlobalReadingWordUpdate(wordbookId, currentWord) { item ->
                                                    if (item.studyStatus == 3 || DualTrackQuizEngine.isInReadingDay2OrDay3(item)) {
                                                        item.copy(lastStudiedTime = now)
                                                    } else if (!item.stage1Done || mode == DrillTrackMode.PROXY_MIXED) {
                                                        item.copy(
                                                            stage1Done = true,
                                                            stage2Done = false,
                                                            studyStatus = if (item.studyStatus == 0) 1 else item.studyStatus,
                                                            lastStudiedTime = now
                                                        )
                                                    } else {
                                                        item.copy(lastStudiedTime = now)
                                                    }
                                                }
                                                if (updated.isNotEmpty()) {
                                                    latestSnapshot = updated
                                                    onWordsUpdated(updated)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                autoAdvancePaused = true
                                wrongCount += 1
                                failedInBatchIds = failedInBatchIds + currentWord.id
                                passedBatchIds = passedBatchIds - currentWord.id
                                queue = queue + currentWord
                                if (!useRBehavior) {
                                    trackPersistJob {
                                        val updated = repository.updateWordDualTrack(wordbookId, currentWord.id) { item ->
                                            item.copy(
                                                studyStatus = maxOf(item.studyStatus, 1),
                                                wProxyStage1Done = false,
                                                lastStudiedTime = now
                                            )
                                        }
                                        if (updated.isNotEmpty()) {
                                            latestSnapshot = updated
                                            onWordsUpdated(updated)
                                        }
                                    }
                                } else {
                                    ReadingMistakeRepository.recordMistake(
                                        context = context,
                                        wordbookId = wordbookId,
                                        wordItem = currentWord,
                                        stage = 1,
                                        wrongOptionText = choice.text,
                                        isTimeout = false
                                    )
                                    trackPersistJob {
                                        val updated = repository.syncGlobalReadingWordUpdate(wordbookId, currentWord) { item ->
                                            if (item.studyStatus == 3) {
                                                item
                                            } else {
                                                item.copy(
                                                    studyStatus = maxOf(item.studyStatus, 1),
                                                    stage1Done = false,
                                                    stage2Done = false,
                                                    finalStreak = 0,
                                                    unlockAt = 0L,
                                                    hadMistake = true,
                                                    lastStudiedTime = now
                                                )
                                            }
                                        }
                                        if (updated.isNotEmpty()) {
                                            latestSnapshot = updated
                                            onWordsUpdated(updated)
                                        }
                                    }
                                }
                            }
                        } else {
                            autoAdvancePaused = true
                            inspectedChoiceIdx = if (inspectedChoiceIdx == idx) null else idx
                        }
                    },
                    onDontKnowClick = {
                        if (!isAnswered) {
                            val now = System.currentTimeMillis()
                            val realDisp = DualTrackQuizEngine.formatDisplayMeaning(currentWord)
                            val isReadWord = DualTrackQuizEngine.effectiveTrack(currentWord) == DualTrackQuizEngine.TRACK_READ
                            val useRBehavior = mode == DrillTrackMode.R_TRACK || isReadWord
                            val feedbackText = if (!useRBehavior) {
                                "标记为不认识（正解：$realDisp）· 已放入队尾巩固（不进本轮汉译英）"
                            } else {
                                "标记为不认识（正解：$realDisp）· 已放入队尾巩固并记入「错题集合」（不进本轮汉译英）"
                            }
                            selectedIdx = -1
                            isAnswered = true
                            isCurrentCorrect = false
                            autoAdvancePaused = true
                            telemetry.finishQuestion(
                                itemIndex = cursor + 1,
                                word = currentWord,
                                isCorrect = false,
                                errType = StudyTelemetryConstants.ERR_MEANING,
                                userInput = "不认识",
                                correctRef = realDisp,
                                distractorWord = "-"
                            )
                            lastWasNoneTrap = question.isNoneTrap
                            wrongCount += 1
                            failedInBatchIds = failedInBatchIds + currentWord.id
                            passedBatchIds = passedBatchIds - currentWord.id
                            queue = queue + currentWord
                            history = history + QuizHistoryItem(
                                word = currentWord,
                                question = question,
                                selectedIdx = -1,
                                isCorrect = false,
                                isTimeout = false,
                                feedbackText = feedbackText
                            )
                            if (!useRBehavior) {
                                trackPersistJob {
                                    val updated = repository.updateWordDualTrack(wordbookId, currentWord.id) { item ->
                                        item.copy(
                                            studyStatus = maxOf(item.studyStatus, 1),
                                            wProxyStage1Done = false,
                                            lastStudiedTime = now
                                        )
                                    }
                                    if (updated.isNotEmpty()) {
                                        latestSnapshot = updated
                                        onWordsUpdated(updated)
                                    }
                                }
                            } else {
                                ReadingMistakeRepository.recordMistake(
                                    context = context,
                                    wordbookId = wordbookId,
                                    wordItem = currentWord,
                                    stage = 1,
                                    wrongOptionText = "主动标记：不认识",
                                    isTimeout = false
                                )
                                trackPersistJob {
                                    val updated = repository.syncGlobalReadingWordUpdate(wordbookId, currentWord) { item ->
                                        if (item.studyStatus == 3) {
                                            item
                                        } else {
                                            item.copy(
                                                studyStatus = maxOf(item.studyStatus, 1),
                                                stage1Done = false,
                                                stage2Done = false,
                                                finalStreak = 0,
                                                unlockAt = 0L,
                                                hadMistake = true,
                                                lastStudiedTime = now
                                            )
                                        }
                                    }
                                    if (updated.isNotEmpty()) {
                                        latestSnapshot = updated
                                        onWordsUpdated(updated)
                                    }
                                }
                            }
                        }
                    },
                    palette = palette
                )

                if (isAnswered) {
                    val realDisp = DualTrackQuizEngine.formatDisplayMeaning(currentWord)
                    val bannerBg = if (isCurrentCorrect) palette.greenSoft else palette.redSoft
                    val bannerBorder = if (isCurrentCorrect) palette.greenBorder else palette.redBorder
                    val bannerFg = if (isCurrentCorrect) palette.green else palette.red
                    val feedbackText = history.lastOrNull()?.feedbackText ?: when {
                        isCurrentCorrect && question.isNoneTrap ->
                            "识破防蒙陷阱（正解：$realDisp）· 已流入「汉译英」"
                        isCurrentCorrect ->
                            "回答正确 · 已流入「汉译英」"
                        else ->
                            "回答错误（正解：$realDisp）"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(bannerBg)
                            .border(1.dp, bannerBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isCurrentCorrect && !autoAdvancePaused && autoAdvanceDelayMs > 0L) "$feedbackText · 自动跳转中" else feedbackText,
                            color = bannerFg,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (isCurrentCorrect && !autoAdvancePaused && autoAdvanceDelayMs > 0L) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(palette.surface)
                                    .border(1.dp, bannerBorder, CircleShape)
                                    .clickable { autoAdvancePaused = true }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "暂停细看",
                                    color = bannerFg,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    if (!isCurrentCorrect || autoAdvancePaused || autoAdvanceDelayMs <= 0L) {
                        RealWordInspectCard(
                            item = currentWord,
                            badgeLabel = "真实词条对照",
                            badgeSoft = palette.goldSoft,
                            badgeBorder = palette.goldBorder,
                            badgeFg = palette.gold,
                            isSpeaking = isSpeaking,
                            onSpeak = onSpeak,
                            palette = palette,
                            compareWithWord = activeInspectedDistractorWord,
                            onInspectDictionary = openWordDictSafely
                        )

                        val isLast = cursor + 1 >= queue.size
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(palette.ink)
                                .clickable {
                                    if (isLast) {
                                        scope.launch {
                                            activePersistJobs.toList().joinAll()
                                            commitBatchStage1DoneIfNeeded()
                                            flushStep1Telemetry()
                                            val fresh = repository.getWords(wordbookId)
                                            val finalList = fresh.ifEmpty { latestSnapshot }
                                            latestSnapshot = finalList
                                            cursor += 1
                                            onStageFinished(finalList)
                                        }
                                    } else {
                                        cursor += 1
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isLast) "完成本组英译汉" else "下一词",
                                color = palette.pageBg,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 子页 2：汉译英 4 选 1（乱序形近词：通过锁 24h 进阅读终检；答错直接打回「在学词书」+ 记错题）
// ============================================================================

@Composable
private fun Step2CnToEnScreen(
    wordbookId: String,
    sessionKey: Long,
    initialWords: List<WordItem>,
    allPoolWords: List<WordItem>,
    distractorPools: QuizDistractorPools? = null,
    confusionHistory: Map<String, Set<String>>,
    playingWordId: String?,
    onSpeak: (WordItem) -> Unit,
    onPrebuffer: (List<WordItem>) -> Unit = {},
    onOpenWordDictionary: (String) -> Unit = {},
    palette: ReadingHubPalette,
    repository: WordbookRepository,
    onWordsUpdated: (List<WordItem>) -> Unit,
    onBack: () -> Unit,
    onStageFinished: (List<WordItem>) -> Unit,
    mode: DrillTrackMode = DrillTrackMode.R_TRACK,
    targetWriteStreak: Int = 2,
    remainingBatchCount: Int = 0,
    initialCompletedCount: Int = 0,
    initialBatchTotal: Int = initialWords.size,
    preserveInputOrder: Boolean = false,
    onProxyProgressChanged: ((remainingWordIds: List<String>, completedCount: Int) -> Unit)? = null,
    onStartNextBatch: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val telemetry = remember(sessionKey) { ChoiceSessionTelemetryTracker() }
    val distractorTracker = remember(sessionKey) { DistractorSessionTracker(hardSkipWindow = 3) }
    val autoAdvanceDelayMs = remember(sessionKey) { DualTrackQuizEngine.getAutoAdvanceDelayMs(context) }
    val autoSpeakEnabled = remember(sessionKey) { DualTrackQuizEngine.isAutoSpeakEnabled(context) }

    val shuffledQueue = remember(sessionKey) {
        if (preserveInputOrder) initialWords else initialWords.shuffled()
    }
    val displayBatchTotal = remember(sessionKey) {
        initialBatchTotal.coerceAtLeast(initialCompletedCount + shuffledQueue.size)
    }
    var cursor by remember(sessionKey) { mutableIntStateOf(0) }
    var passedCount by remember(sessionKey) { mutableIntStateOf(0) }
    var wPassedCount by remember(sessionKey) { mutableIntStateOf(0) }
    var rLockedCount by remember(sessionKey) { mutableIntStateOf(0) }
    var reachedFinalCount by remember(sessionKey) { mutableIntStateOf(0) }
    var failedCount by remember(sessionKey) { mutableIntStateOf(0) }
    var selectedIdx by remember(sessionKey, cursor) { mutableIntStateOf(-1) }
    var isAnswered by remember(sessionKey, cursor) { mutableStateOf(false) }
    var isCurrentCorrect by remember(sessionKey, cursor) { mutableStateOf(false) }
    var autoAdvancePaused by remember(sessionKey, cursor) { mutableStateOf(false) }
    var inspectedChoiceIdx by remember(sessionKey, cursor) { mutableStateOf<Int?>(null) }
    var latestSnapshot by remember { mutableStateOf(allPoolWords) }
    val activePersistJobs = remember(sessionKey) { mutableListOf<Job>() }
    fun trackPersistJob(block: suspend () -> Unit) {
        lateinit var job: Job
        job = scope.launch {
            try {
                withContext(NonCancellable) {
                    block()
                }
            } finally {
                activePersistJobs.remove(job)
            }
        }
        activePersistJobs.add(job)
    }

    var history by remember(sessionKey) { mutableStateOf<List<QuizHistoryItem>>(emptyList()) }
    var reviewIndex by remember(sessionKey) { mutableStateOf<Int?>(null) }
    var reviewInspectedChoiceIdx by remember(sessionKey, reviewIndex) { mutableStateOf<Int?>(null) }
    val openWordDictSafely: (String) -> Unit = { wordText ->
        telemetry.pauseTimer(countAsPause = true)
        if (isAnswered) autoAdvancePaused = true
        onOpenWordDictionary(wordText)
    }

    fun flushStep2Telemetry() {
        val recs = telemetry.consumeIfNotFlushed() ?: return
        val endTs = System.currentTimeMillis()
        val snapStartTs = telemetry.sessionStartTs
        val snapReplay = telemetry.replayCount
        val snapPause = telemetry.pauseCount
        val wRecs = recs.filter { DualTrackQuizEngine.effectiveTrack(it.word) == DualTrackQuizEngine.TRACK_WRITE }
        val rRecs = recs.filter { DualTrackQuizEngine.effectiveTrack(it.word) == DualTrackQuizEngine.TRACK_READ }
        if (wRecs.isNotEmpty() && mode == DrillTrackMode.PROXY_MIXED) {
            StudyTelemetryRepository.launchRecordChoiceSessionCompleted(
                context = context,
                repository = repository,
                payload = ChoiceSessionPayload(
                    startTs = snapStartTs,
                    endTs = endTs,
                    wordbookId = wordbookId,
                    track = StudyTelemetryConstants.TRACK_W,
                    route = StudyTelemetryConstants.ROUTE_READ_PREP,
                    stage = StudyTelemetryConstants.STAGE_PREP_2,
                    words = wRecs.map { it.word },
                    replayCnt = snapReplay,
                    pauseCnt = snapPause,
                    itemRecords = wRecs
                )
            )
        }
        if (rRecs.isNotEmpty()) {
            StudyTelemetryRepository.launchRecordChoiceSessionCompleted(
                context = context,
                repository = repository,
                payload = ChoiceSessionPayload(
                    startTs = snapStartTs,
                    endTs = endTs,
                    wordbookId = wordbookId,
                    track = StudyTelemetryConstants.TRACK_R,
                    route = StudyTelemetryConstants.ROUTE_R_3DAY,
                    stage = StudyTelemetryConstants.STAGE_DAY_1,
                    words = rRecs.map { it.word },
                    replayCnt = snapReplay,
                    pauseCnt = snapPause,
                    itemRecords = rRecs
                )
            )
        }
    }

    DisposableEffect(lifecycleOwner, sessionKey) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> telemetry.pauseTimer(countAsPause = true)
                Lifecycle.Event.ON_RESUME -> if (reviewIndex == null && !isAnswered) telemetry.resumeTimer()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            flushStep2Telemetry()
        }
    }

    LaunchedEffect(allPoolWords) {
        latestSnapshot = allPoolWords
    }

    val currentWord = shuffledQueue.getOrNull(cursor)
    FocusLockGuardEffect(
        active = currentWord != null,
        sessionLabel = "汉译英"
    )
    val questionCache = remember(sessionKey) { mutableStateMapOf<Int, DualTrackQuestion>() }
    var currentQuestion by remember(sessionKey, cursor, currentWord?.id) {
        val cached = questionCache[cursor]
        mutableStateOf(if (cached != null && cached.target.id == currentWord?.id) cached else null)
    }
    LaunchedEffect(sessionKey, cursor, shuffledQueue.size, distractorPools) {
        val target = shuffledQueue.getOrNull(cursor) ?: return@LaunchedEffect
        val cachedCur = questionCache[cursor]
        if (cachedCur != null && cachedCur.target.id == target.id) {
            currentQuestion = cachedCur
        } else {
            val built = withContext(Dispatchers.Default) {
                DualTrackQuizEngine.buildStage2Question(
                    target = target,
                    pool = allPoolWords,
                    confusionHistory = confusionHistory,
                    pools = distractorPools,
                    sessionTracker = distractorTracker
                )
            }
            questionCache[cursor] = built
            currentQuestion = built
        }

        // 静默预生成后续 3 题
        for (ahead in 1..3) {
            val nextIdx = cursor + ahead
            val nextWord = shuffledQueue.getOrNull(nextIdx) ?: break
            val existing = questionCache[nextIdx]
            if (existing != null && existing.target.id == nextWord.id) continue
            val prebuilt = withContext(Dispatchers.Default) {
                DualTrackQuizEngine.buildStage2Question(
                    target = nextWord,
                    pool = allPoolWords,
                    confusionHistory = confusionHistory,
                    pools = distractorPools,
                    sessionTracker = distractorTracker
                )
            }
            questionCache[nextIdx] = prebuilt
        }
    }
    val question = currentQuestion

    // 阶段 2 中途退出断点同步（阅读代刷与 R 轨通用）
    LaunchedEffect(cursor, isAnswered, shuffledQueue.size, sessionKey) {
        if (onProxyProgressChanged != null && shuffledQueue.isNotEmpty()) {
            val nextIdx = if (isAnswered) cursor + 1 else cursor
            val remainIds = if (nextIdx < shuffledQueue.size) {
                shuffledQueue.subList(nextIdx, shuffledQueue.size).map { it.id }
            } else {
                emptyList()
            }
            val completed = (initialCompletedCount + nextIdx).coerceAtMost(displayBatchTotal)
            onProxyProgressChanged(remainIds, completed)
        }
    }

    // 预缓冲当前正解 + 4 个英文选项 + 下 2 词（汉译英不出题前自动播答案，保持考记忆）
    LaunchedEffect(currentWord?.id, cursor, sessionKey, reviewIndex) {
        if (currentWord != null && reviewIndex == null) {
            if (!isAnswered) {
                telemetry.onQuestionShown(currentWord, "${sessionKey}_${cursor}_${currentWord.id}")
                telemetry.resumeTimer()
            }
            if (autoSpeakEnabled) {
                val targets = buildList {
                    add(currentWord)
                    question?.choices.orEmpty().mapNotNull { it.wordItem }.forEach { add(it) }
                    (1..2).mapNotNull { shuffledQueue.getOrNull(cursor + it) }.forEach { add(it) }
                }
                onPrebuffer(targets)
            }
        } else if (reviewIndex != null) {
            telemetry.pauseTimer(countAsPause = true)
        }
    }

    // 选对自动进入下一词（受「阅读与代刷设置」自动跳转节奏控制；0 表示关闭自动跳转）
    LaunchedEffect(cursor, isAnswered, isCurrentCorrect, autoAdvancePaused, reviewIndex) {
        if (!isAnswered || !isCurrentCorrect || autoAdvancePaused || reviewIndex != null || autoAdvanceDelayMs <= 0L) {
            return@LaunchedEffect
        }
        delay(autoAdvanceDelayMs + 250L)
        if (cursor + 1 >= shuffledQueue.size) {
            activePersistJobs.toList().joinAll()
            flushStep2Telemetry()
            val fresh = repository.getWords(wordbookId)
            val finalList = fresh.ifEmpty { latestSnapshot }
            latestSnapshot = finalList
            cursor += 1
            onStageFinished(finalList)
        } else {
            cursor += 1
        }
    }

    val canStepPrev = when (val rIdx = reviewIndex) {
        null -> history.isNotEmpty()
        else -> rIdx > 0
    }
    val headerProgressBadge = when (val rIdx = reviewIndex) {
        null -> if (currentWord != null) {
            val displayNum = (initialCompletedCount + cursor + 1).coerceAtMost(displayBatchTotal)
            "$displayNum/$displayBatchTotal"
        } else null
        else -> "回顾 ${rIdx + 1}/${history.size}"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubPageHeader(
            title = if (mode == DrillTrackMode.PROXY_MIXED) "阅读代刷 · 汉译英" else "汉译英 · 乱序形近词",
            rightBadge = headerProgressBadge,
            rightBadgePalette = palette.goldSoft to palette.gold,
            rightBadgeBorder = palette.goldBorder,
            showPrevChip = currentWord != null || history.isNotEmpty(),
            prevChipEnabled = canStepPrev,
            onPrevClick = {
                if (isAnswered) autoAdvancePaused = true
                val curReview = reviewIndex
                if (curReview == null) {
                    if (history.isNotEmpty()) reviewIndex = history.lastIndex
                } else if (curReview > 0) {
                    reviewIndex = curReview - 1
                }
            },
            palette = palette,
            onBack = {
                scope.launch {
                    activePersistJobs.toList().joinAll()
                    onBack()
                }
            }
        )

        BackHandler {
            scope.launch {
                activePersistJobs.toList().joinAll()
                onBack()
            }
        }

        val reviewEntry = reviewIndex?.let { history.getOrNull(it) }
        if (reviewEntry != null) {
            val rWord = reviewEntry.word
            val rQuestion = reviewEntry.question
            val isSpeaking = playingWordId == rWord.id
            val inspectedDistractorWord = reviewInspectedChoiceIdx
                ?.let { rQuestion.choices.getOrNull(it) }
                ?.takeIf { !it.isCorrect && !it.isNoneOption }
                ?.wordItem?.word
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RealWordInspectCard(
                    item = rWord,
                    badgeLabel = "回顾原词 · #${reviewIndex!! + 1}",
                    badgeSoft = palette.goldSoft,
                    badgeBorder = palette.goldBorder,
                    badgeFg = palette.gold,
                    isSpeaking = isSpeaking,
                    onSpeak = onSpeak,
                    palette = palette,
                    compareWithWord = inspectedDistractorWord,
                    onInspectDictionary = openWordDictSafely
                )

                DrillChoicesInspectionList(
                    choices = rQuestion.choices,
                    optionKeys = listOf("A", "B", "C", "D"),
                    isMonoChoices = true,
                    isAnswered = true,
                    selectedIdx = reviewEntry.selectedIdx,
                    inspectedIdx = reviewInspectedChoiceIdx,
                    playingWordId = playingWordId,
                    onSpeak = onSpeak,
                    onOptionClick = { idx ->
                        reviewInspectedChoiceIdx = if (reviewInspectedChoiceIdx == idx) null else idx
                    },
                    palette = palette,
                    compareTargetWord = rWord.word,
                    onInspectDictionary = openWordDictSafely
                )

                val bannerBg = if (reviewEntry.isCorrect) palette.greenSoft else palette.redSoft
                val bannerBorder = if (reviewEntry.isCorrect) palette.greenBorder else palette.redBorder
                val bannerFg = if (reviewEntry.isCorrect) palette.green else palette.red
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(bannerBg)
                        .border(1.dp, bannerBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = reviewEntry.feedbackText,
                        color = bannerFg,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 18.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (reviewIndex!! < history.lastIndex) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(palette.surface)
                                .border(1.dp, palette.border, CircleShape)
                                .clickable { reviewIndex = reviewIndex!! + 1 },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "下一回顾",
                                color = palette.ink,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1.3f)
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(palette.ink)
                            .clickable {
                                reviewIndex = null
                                if (!isAnswered) autoAdvancePaused = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (currentWord != null) "返回当前题" else "查看本组结果",
                            color = palette.pageBg,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else if (currentWord != null && question == null) {
            // 后台线程正在准备第 0 题（约 2~5ms），纯净占位防误判完成页
            Box(modifier = Modifier.weight(1f).fillMaxWidth())
        } else if (currentWord == null || question == null) {
            val hasNextBatch = mode == DrillTrackMode.PROXY_MIXED && remainingBatchCount > 0 && onStartNextBatch != null
            CompletionFlatState(
                badgeText = if (mode == DrillTrackMode.PROXY_MIXED) "阅读代刷 · 汉译英完成" else "第二步 · 汉译英完成",
                badgeBg = palette.greenSoft,
                badgeBorder = palette.greenBorder,
                badgeFg = palette.green,
                title = when {
                    shuffledQueue.isEmpty() && mode == DrillTrackMode.PROXY_MIXED -> "暂无待清汉译英词条"
                    shuffledQueue.isEmpty() -> "暂无待清汉译英词汇"
                    mode == DrillTrackMode.PROXY_MIXED -> "本组阅读代刷完成"
                    else -> "汉译英本轮处理完毕"
                },
                subtitle = when {
                    shuffledQueue.isEmpty() && mode == DrillTrackMode.PROXY_MIXED ->
                        "请先在阅读代刷词书中点击「开始阅读代刷」完成一轮英译汉。"
                    shuffledQueue.isEmpty() ->
                        "请先在 ①「在学词书」完成一组英译汉，通过后会自动流入此池。"
                    mode == DrillTrackMode.PROXY_MIXED ->
                        "听写词(W) 顺序+1：$wPassedCount 词（满 ${targetWriteStreak}/${targetWriteStreak} 进听写熟词终检：$reachedFinalCount 词）· 阅读词(R) 凌晨 4:00 解锁：$rLockedCount 词 · 未通过：$failedCount 词" +
                            if (hasNextBatch) "（还有 $remainingBatchCount 词待开下一组）" else ""
                    else ->
                        "已锁至凌晨 4:00 解锁「阅读终检」：$passedCount 词 · 答错打回重学：$failedCount 词"
                },
                primaryButtonText = if (hasNextBatch) "继续下一组代刷（剩余 $remainingBatchCount 词）" else null,
                primaryButtonIsGreen = false,
                onPrimaryClick = { onStartNextBatch?.invoke() },
                secondaryButtonText = if (mode == DrillTrackMode.PROXY_MIXED) "返回阅读代刷词书" else "返回词书",
                onSecondaryClick = onBack,
                palette = palette
            )
        } else {
            val optionKeys = listOf("A", "B", "C", "D")
            val cnText = question.promptText.ifBlank { DualTrackQuizEngine.formatQuizMeaning(currentWord) }
            val isSpeaking = playingWordId == currentWord.id
            val activeInspectedDistractorWord = if (isAnswered) {
                inspectedChoiceIdx
                    ?.let { question.choices.getOrNull(it) }
                    ?.takeIf { !it.isCorrect && !it.isNoneOption }
                    ?.wordItem?.word
            } else {
                null
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FlatProgressBar(
                    progress = if (displayBatchTotal > 0) {
                        ((initialCompletedCount + cursor + (if (isAnswered) 1 else 0)).toFloat() / displayBatchTotal).coerceIn(0f, 1f)
                    } else {
                        0f
                    },
                    trackColor = palette.subtle,
                    fillColor = palette.gold
                )

                // 题干卡片（严禁显示词性；右侧提供手点听音提示按钮）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                        .clickable { if (isAnswered) autoAdvancePaused = true }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (question.showPosHint && question.targetPosHint.isNotBlank()) {
                            HubSmallTag(
                                text = "考词性 · ${question.targetPosHint}",
                                bg = palette.goldSoft,
                                border = palette.goldBorder,
                                fg = palette.gold
                            )
                        }
                        Text(
                            text = cnText,
                            color = palette.ink,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 25.sp
                        )
                        Text(
                            text = if (question.showPosHint && question.targetPosHint.isNotBlank()) {
                                "同义词性区分题 · 请按词性选对应英文"
                            } else {
                                "点击右侧喇叭可听音提示拼写"
                            },
                            color = palette.inkMuted,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (isSpeaking) palette.goldSoft else palette.pageBg)
                            .border(1.dp, if (isSpeaking) palette.gold else palette.border, CircleShape)
                            .clickable {
                                telemetry.recordReplay()
                                if (isAnswered) autoAdvancePaused = true
                                onSpeak(currentWord)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSpeaking) {
                            HubAnimatedVoiceWave(color = palette.gold)
                        } else {
                            HubSpeakerIcon(color = palette.ink, size = 15.dp)
                        }
                    }
                }

                // 4 选 1 英文选项（答后可点击任意选项查看对应真实词条中文释义、音标与发音）
                DrillChoicesInspectionList(
                    choices = question.choices,
                    optionKeys = optionKeys,
                    isMonoChoices = true,
                    isAnswered = isAnswered,
                    selectedIdx = selectedIdx,
                    inspectedIdx = inspectedChoiceIdx,
                    playingWordId = playingWordId,
                    onSpeak = onSpeak,
                    compareTargetWord = currentWord.word,
                    onInspectDictionary = openWordDictSafely,
                    onOptionClick = { idx ->
                        if (!isAnswered) {
                            if (autoSpeakEnabled) onSpeak(currentWord)
                            val choice = question.choices[idx]
                            selectedIdx = idx
                            isAnswered = true
                            isCurrentCorrect = choice.isCorrect
                            telemetry.finishQuestion(
                                itemIndex = cursor + 1,
                                word = currentWord,
                                isCorrect = choice.isCorrect,
                                errType = if (choice.isCorrect) "" else StudyTelemetryConstants.ERR_CONFUSE,
                                userInput = if (choice.isCorrect) "-" else choice.text,
                                correctRef = currentWord.word,
                                distractorWord = if (choice.isCorrect) "-" else (choice.wordItem?.word ?: choice.text)
                            )
                            val now = System.currentTimeMillis()
                            val isReadWord = DualTrackQuizEngine.effectiveTrack(currentWord) == DualTrackQuizEngine.TRACK_READ
                            val useRBehavior = mode == DrillTrackMode.R_TRACK || isReadWord
                            val curStreak = DualTrackQuizEngine.getEffectiveWriteStreak(currentWord)
                            val wasAlreadyMastered = currentWord.studyStatus == 3
                            val wasAlreadyReady = DualTrackQuizEngine.isWriteReadyForFinalCheck(currentWord, targetWriteStreak)
                            val nextStreak = (curStreak + 1).coerceAtMost(targetWriteStreak)
                            val reachedTarget = nextStreak >= targetWriteStreak
                            val feedbackText = when {
                                mode == DrillTrackMode.PROXY_MIXED && !isReadWord -> when {
                                    choice.isCorrect && wasAlreadyMastered ->
                                        "已标熟词巩固答对 · 保持已标熟状态"
                                    choice.isCorrect && wasAlreadyReady ->
                                        "听写词(W) 已满 $curStreak/$targetWriteStreak · 巩固完成（仍在听写「熟词终检」）"
                                    choice.isCorrect && reachedTarget ->
                                        "听写词(W) 顺序次数已达 $nextStreak/$targetWriteStreak · 已自动进入听写「熟词终检」"
                                    choice.isCorrect ->
                                        "听写词(W) 顺序次数 +1（当前 $nextStreak/$targetWriteStreak）· 再刷 ${targetWriteStreak - nextStreak} 轮去听写终检"
                                    else ->
                                        "答错 · 已清除待清标记（顺序次数保持 $curStreak/$targetWriteStreak）· 正解：${currentWord.word}"
                                }
                                else -> if (choice.isCorrect) {
                                    "已锁至凌晨 4:00 · 睡醒解锁 Day 2 阅读终检"
                                } else {
                                    "答错 · 已打回「在学词书」重学并记入错题集合 · 正解：${currentWord.word}"
                                }
                            }
                            history = history + QuizHistoryItem(
                                word = currentWord,
                                question = question,
                                selectedIdx = idx,
                                isCorrect = choice.isCorrect,
                                isTimeout = false,
                                feedbackText = feedbackText
                            )
                            if (choice.isCorrect) {
                                autoAdvancePaused = false
                                passedCount += 1
                                if (!useRBehavior) {
                                    wPassedCount += 1
                                    if (!wasAlreadyMastered && !wasAlreadyReady && reachedTarget) reachedFinalCount += 1
                                    trackPersistJob {
                                        val updated = repository.updateWordDualTrack(wordbookId, currentWord.id) { item ->
                                            if (item.studyStatus == 3) {
                                                item.copy(wProxyStage1Done = false, lastStudiedTime = now)
                                            } else {
                                                val cur = DualTrackQuizEngine.getEffectiveWriteStreak(item)
                                                val nxt = (cur + 1).coerceAtMost(targetWriteStreak)
                                                val isFinal = nxt >= targetWriteStreak
                                                item.copy(
                                                    wProxyStage1Done = false,
                                                    seqCorrectStreak = maxOf(item.seqCorrectStreak, nxt),
                                                    consecutiveCorrectCount = maxOf(item.consecutiveCorrectCount, nxt),
                                                    studyStatus = if (isFinal) 2 else maxOf(item.studyStatus, 1),
                                                    isInFinalCheck = isFinal,
                                                    lastDictationContextMode = "SEQUENTIAL",
                                                    lastStudiedTime = now
                                                )
                                            }
                                        }
                                        if (updated.isNotEmpty()) {
                                            latestSnapshot = updated
                                            onWordsUpdated(updated)
                                        }
                                        WordbookHubSnapshotCache.warmUp(context, repository)
                                    }
                                } else {
                                    rLockedCount += 1
                                    ReadingMistakeRepository.markWordResolvedGlobally(context, currentWord.word)
                                    val lockUntil = DualTrackQuizEngine.lock24HoursMillis(now)
                                    trackPersistJob {
                                        val updated = repository.syncGlobalReadingWordUpdate(wordbookId, currentWord) { item ->
                                            if (item.studyStatus == 3 || DualTrackQuizEngine.isInReadingDay2OrDay3(item)) {
                                                item.copy(lastStudiedTime = now)
                                            } else {
                                                item.copy(
                                                    stage1Done = true,
                                                    stage2Done = true,
                                                    finalStreak = 0,
                                                    unlockAt = lockUntil,
                                                    studyStatus = if (item.studyStatus == 0) 1 else item.studyStatus,
                                                    lastStudiedTime = now
                                                )
                                            }
                                        }
                                        if (updated.isNotEmpty()) {
                                            latestSnapshot = updated
                                            onWordsUpdated(updated)
                                        }
                                    }
                                }
                            } else {
                                autoAdvancePaused = true
                                failedCount += 1
                                if (!useRBehavior) {
                                    trackPersistJob {
                                        val updated = repository.updateWordDualTrack(wordbookId, currentWord.id) { item ->
                                            item.copy(
                                                studyStatus = maxOf(item.studyStatus, 1),
                                                wProxyStage1Done = false,
                                                lastStudiedTime = now
                                            )
                                        }
                                        if (updated.isNotEmpty()) {
                                            latestSnapshot = updated
                                            onWordsUpdated(updated)
                                        }
                                    }
                                } else {
                                    ReadingMistakeRepository.recordMistake(
                                        context = context,
                                        wordbookId = wordbookId,
                                        wordItem = currentWord,
                                        stage = 2,
                                        wrongOptionText = choice.text,
                                        isTimeout = false
                                    )
                                    trackPersistJob {
                                        val updated = repository.syncGlobalReadingWordUpdate(wordbookId, currentWord) { item ->
                                            item.copy(
                                                studyStatus = if (item.studyStatus == 3) 3 else maxOf(item.studyStatus, 1),
                                                stage1Done = false,
                                                stage2Done = false,
                                                finalStreak = 0,
                                                unlockAt = 0L,
                                                hadMistake = true,
                                                lastStudiedTime = now
                                            )
                                        }
                                        if (updated.isNotEmpty()) {
                                            latestSnapshot = updated
                                            onWordsUpdated(updated)
                                        }
                                    }
                                }
                            }
                        } else {
                            autoAdvancePaused = true
                            inspectedChoiceIdx = if (inspectedChoiceIdx == idx) null else idx
                        }
                    },
                    onDontKnowClick = {
                        if (!isAnswered) {
                            onSpeak(currentWord)
                            val now = System.currentTimeMillis()
                            val isReadWord = DualTrackQuizEngine.effectiveTrack(currentWord) == DualTrackQuizEngine.TRACK_READ
                            val useRBehavior = mode == DrillTrackMode.R_TRACK || isReadWord
                            val curStreak = DualTrackQuizEngine.getEffectiveWriteStreak(currentWord)
                            val feedbackText = if (!useRBehavior) {
                                "标记为不认识 · 顺序次数保持 $curStreak/$targetWriteStreak（正解：${currentWord.word}）"
                            } else {
                                "标记为不认识 · 已打回「在学词书」重学并记入「错题集合」（正解：${currentWord.word}）"
                            }
                            selectedIdx = -1
                            isAnswered = true
                            isCurrentCorrect = false
                            autoAdvancePaused = true
                            telemetry.finishQuestion(
                                itemIndex = cursor + 1,
                                word = currentWord,
                                isCorrect = false,
                                errType = StudyTelemetryConstants.ERR_MEANING,
                                userInput = "不认识",
                                correctRef = currentWord.word,
                                distractorWord = "-"
                            )
                            failedCount += 1
                            history = history + QuizHistoryItem(
                                word = currentWord,
                                question = question,
                                selectedIdx = -1,
                                isCorrect = false,
                                isTimeout = false,
                                feedbackText = feedbackText
                            )
                            if (!useRBehavior) {
                                trackPersistJob {
                                    val updated = repository.updateWordDualTrack(wordbookId, currentWord.id) { item ->
                                        item.copy(
                                            studyStatus = maxOf(item.studyStatus, 1),
                                            wProxyStage1Done = false,
                                            lastStudiedTime = now
                                        )
                                    }
                                    if (updated.isNotEmpty()) {
                                        latestSnapshot = updated
                                        onWordsUpdated(updated)
                                    }
                                }
                            } else {
                                ReadingMistakeRepository.recordMistake(
                                    context = context,
                                    wordbookId = wordbookId,
                                    wordItem = currentWord,
                                    stage = 2,
                                    wrongOptionText = "主动标记：不认识",
                                    isTimeout = false
                                )
                                trackPersistJob {
                                    val updated = repository.syncGlobalReadingWordUpdate(wordbookId, currentWord) { item ->
                                        item.copy(
                                            studyStatus = if (item.studyStatus == 3) 3 else maxOf(item.studyStatus, 1),
                                            stage1Done = false,
                                            stage2Done = false,
                                            finalStreak = 0,
                                            unlockAt = 0L,
                                            hadMistake = true,
                                            lastStudiedTime = now
                                        )
                                    }
                                    if (updated.isNotEmpty()) {
                                        latestSnapshot = updated
                                        onWordsUpdated(updated)
                                    }
                                }
                            }
                        }
                    },
                    palette = palette
                )

                if (isAnswered) {
                    val bannerBg = if (isCurrentCorrect) palette.greenSoft else palette.redSoft
                    val bannerBorder = if (isCurrentCorrect) palette.greenBorder else palette.redBorder
                    val bannerFg = if (isCurrentCorrect) palette.green else palette.red
                    val lastHistoryFeedback = history.lastOrNull()?.feedbackText
                    val baseFeedback = if (!lastHistoryFeedback.isNullOrBlank()) {
                        lastHistoryFeedback
                    } else if (isCurrentCorrect) {
                        "已锁至凌晨 4:00 · 睡醒解锁 Day 2 阅读终检"
                    } else {
                        "答错 · 已打回「在学词书」重学并记入错题集合 · 正解：${currentWord.word}"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(bannerBg)
                            .border(1.dp, bannerBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isCurrentCorrect && !autoAdvancePaused && autoAdvanceDelayMs > 0L) "$baseFeedback · 自动跳转中" else baseFeedback,
                            color = bannerFg,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (isCurrentCorrect && !autoAdvancePaused && autoAdvanceDelayMs > 0L) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(palette.surface)
                                    .border(1.dp, bannerBorder, CircleShape)
                                    .clickable { autoAdvancePaused = true }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "暂停细看",
                                    color = bannerFg,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    if (!isCurrentCorrect || autoAdvancePaused || autoAdvanceDelayMs <= 0L) {
                        RealWordInspectCard(
                            item = currentWord,
                            badgeLabel = "真实词条对照",
                            badgeSoft = palette.goldSoft,
                            badgeBorder = palette.goldBorder,
                            badgeFg = palette.gold,
                            isSpeaking = isSpeaking,
                            onSpeak = onSpeak,
                            palette = palette,
                            compareWithWord = activeInspectedDistractorWord,
                            onInspectDictionary = openWordDictSafely
                        )

                        val isLast = cursor + 1 >= shuffledQueue.size
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(palette.ink)
                                .clickable {
                                    if (isLast) {
                                        scope.launch {
                                            activePersistJobs.toList().joinAll()
                                            flushStep2Telemetry()
                                            val fresh = repository.getWords(wordbookId)
                                            val finalList = fresh.ifEmpty { latestSnapshot }
                                            latestSnapshot = finalList
                                            cursor += 1
                                            onStageFinished(finalList)
                                        }
                                    } else {
                                        cursor += 1
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isLast) "完成汉译英" else "下一词",
                                color = palette.pageBg,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 子页 3：阅读终检（Day 2 & Day 3：每词必过「1/2 英译汉 -> 2/2 汉译英」，支持限时，零降级）
// ============================================================================

private data class FinalCheckUnitBucket(
    val origIdx: Int,
    val chapter: ChapterInfo,
    val code: String,
    val dueList: List<WordItem>,
    val frozenList: List<WordItem>
) {
    val totalInDay: Int get() = dueList.size + frozenList.size
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FinalCheckTwoPhaseScreen(
    wordbookId: String,
    sessionKey: Long,
    autoStart: Boolean,
    dayScope: FinalCheckDayScope = FinalCheckDayScope.ALL,
    chapters: List<ChapterInfo> = emptyList(),
    initialCompletedTodayCount: Int,
    dueWords: List<WordItem>,
    frozenWords: List<WordItem>,
    allPoolWords: List<WordItem>,
    distractorPools: QuizDistractorPools? = null,
    confusionHistory: Map<String, Set<String>>,
    playingWordId: String?,
    onSpeak: (WordItem) -> Unit,
    onPrebuffer: (List<WordItem>) -> Unit = {},
    onOpenWordDictionary: (String) -> Unit = {},
    palette: ReadingHubPalette,
    repository: WordbookRepository,
    onWordsUpdated: (List<WordItem>) -> Unit,
    onFinalWordCompleted: (String) -> Unit,
    onBack: () -> Unit,
    onStageFinished: (List<WordItem>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val finalTelemetry = remember(sessionKey) { ChoiceSessionTelemetryTracker() }
    val distractorTracker = remember(sessionKey) { DistractorSessionTracker(hardSkipWindow = 3) }
    val scopeKey = dayScope.name
    val scopeLabel = when (dayScope) {
        FinalCheckDayScope.DAY2 -> "第二天"
        FinalCheckDayScope.DAY3 -> "第三天"
        FinalCheckDayScope.ALL -> "阅读终检"
    }

    var timerSeconds by remember { mutableIntStateOf(DualTrackQuizEngine.getTimerSeconds(context)) }
    var useInflection by remember { mutableStateOf(DualTrackQuizEngine.isInflectionEnabled(context)) }
    var showSettings by remember { mutableStateOf(false) }

    val configuredChunkSize = remember(sessionKey) {
        DualTrackQuizEngine.getProxyBatchSize(context).let { if (it > 0) it else 20 }
    }

    // 分组双阶段状态：每 20 词一组，整组先做完英译汉（batchPhase=1），再把本组通过词打乱做汉译英（batchPhase=2）
    var inSession by remember(sessionKey) { mutableStateOf(autoStart && dueWords.isNotEmpty()) }
    var remainingBatches by remember(sessionKey) { mutableStateOf<List<WordItem>>(emptyList()) }
    var phase1Queue by remember(sessionKey) { mutableStateOf<List<WordItem>>(emptyList()) }
    var phase1PassedWords by remember(sessionKey) { mutableStateOf<List<WordItem>>(emptyList()) }
    var phase2Queue by remember(sessionKey) { mutableStateOf<List<WordItem>>(emptyList()) }
    var batchPhase by remember(sessionKey) { mutableIntStateOf(1) } // 1 = 整组英译汉, 2 = 整组乱序汉译英
    var cursor by remember(sessionKey) { mutableIntStateOf(0) }
    var currentBatchTotal by remember(sessionKey) { mutableIntStateOf(0) }
    var currentPhaseCompletedBase by remember(sessionKey) { mutableIntStateOf(0) }
    var batchRoundTick by remember(sessionKey) { mutableLongStateOf(0L) }
    var checkpointRefreshTick by remember(sessionKey) { mutableLongStateOf(0L) }
    var lastWasNoneTrap by remember(sessionKey) { mutableStateOf(false) }

    var isAnswered by remember(sessionKey, batchRoundTick, cursor, batchPhase) { mutableStateOf(false) }
    var selectedIdx by remember(sessionKey, batchRoundTick, cursor, batchPhase) { mutableIntStateOf(-1) }
    var isPhaseSuccess by remember(sessionKey, batchRoundTick, cursor, batchPhase) { mutableStateOf(false) }
    var isTimeout by remember(sessionKey, batchRoundTick, cursor, batchPhase) { mutableStateOf(false) }
    var isDontKnow by remember(sessionKey, batchRoundTick, cursor, batchPhase) { mutableStateOf(false) }
    var autoAdvancePaused by remember(sessionKey, batchRoundTick, cursor, batchPhase) { mutableStateOf(false) }
    var inspectedChoiceIdx by remember(sessionKey, batchRoundTick, cursor, batchPhase) { mutableStateOf<Int?>(null) }

    var day2LockedCount by remember(sessionKey) { mutableIntStateOf(0) }
    var graduatedCount by remember(sessionKey) { mutableIntStateOf(0) }
    var resetCount by remember(sessionKey) { mutableIntStateOf(0) }
    var latestSnapshot by remember { mutableStateOf(allPoolWords) }
    val activePersistJobs = remember(sessionKey) { mutableListOf<Job>() }
    fun trackPersistJob(block: suspend () -> Unit) {
        lateinit var job: Job
        job = scope.launch {
            try {
                withContext(NonCancellable) {
                    block()
                }
            } finally {
                activePersistJobs.remove(job)
            }
        }
        activePersistJobs.add(job)
    }

    var history by remember(sessionKey) { mutableStateOf<List<QuizHistoryItem>>(emptyList()) }
    var reviewIndex by remember(sessionKey) { mutableStateOf<Int?>(null) }
    var reviewInspectedChoiceIdx by remember(sessionKey, reviewIndex) { mutableStateOf<Int?>(null) }
    val openWordDictSafely: (String) -> Unit = { wordText ->
        finalTelemetry.pauseTimer(countAsPause = true)
        if (isAnswered) autoAdvancePaused = true
        onOpenWordDictionary(wordText)
    }

    // Bug 4：小词书式单元分组与筛选状态
    var selectedUnitIds by remember(sessionKey, dayScope) { mutableStateOf<Set<String>>(emptySet()) }
    var showUnitPicker by remember(sessionKey, dayScope) { mutableStateOf(false) }
    var overviewStatusFilter by remember(sessionKey, dayScope) { mutableIntStateOf(0) } // 0=全部, 1=仅已解锁, 2=仅冻结

    val unitBuckets = remember(chapters, dueWords, frozenWords) {
        val dueById = dueWords.groupBy { it.chapterId }
        val frozenById = frozenWords.groupBy { it.chapterId }
        val result = mutableListOf<FinalCheckUnitBucket>()
        val seenIds = mutableSetOf<String>()
        val assignedDueIds = mutableSetOf<String>()
        val assignedFrozenIds = mutableSetOf<String>()

        // 当前词书章节严格按 chapterId 匹配，绝不用 chapterName 模糊合并，彻底杜绝跨书同名单元串台
        chapters.forEachIndexed { idx, ch ->
            val cid = ch.id.ifBlank { "ch_$idx" }
            val cname = ch.name.ifBlank { "默认章节" }
            if (seenIds.add(cid)) {
                val dList = dueById[cid].orEmpty()
                    .distinctBy { it.id }
                    .filter { assignedDueIds.add(it.id) }
                val fList = frozenById[cid].orEmpty()
                    .distinctBy { it.id }
                    .filter { assignedFrozenIds.add(it.id) }
                val unitCode = WordbookRepository.formatUnitCode(chapters, idx)
                result.add(
                    FinalCheckUnitBucket(
                        origIdx = result.size,
                        chapter = ch.copy(id = cid, name = cname),
                        code = unitCode,
                        dueList = dList,
                        frozenList = fList
                    )
                )
            }
        }
        // 来自其他现存词书或已删归档词书的词归入明确来源分组，带「外」或「旧」标识
        val leftoverDue = dueWords.filter { it.id !in assignedDueIds }
        val leftoverFrozen = frozenWords.filter { it.id !in assignedFrozenIds }
        val extraGroups = (leftoverDue + leftoverFrozen).groupBy { it.chapterId.ifBlank { it.chapterName.ifBlank { "ch_external" } } }
        extraGroups.forEach { (key, list) ->
            val first = list.first()
            val cid = first.chapterId.ifBlank { key }
            val cname = first.chapterName.ifBlank { "跨书词条" }
            if (seenIds.add(cid)) {
                val dList = leftoverDue.filter { it.chapterId.ifBlank { it.chapterName.ifBlank { "ch_external" } } == key }
                val fList = leftoverFrozen.filter { it.chapterId.ifBlank { it.chapterName.ifBlank { "ch_external" } } == key }
                val isArchived = cid.startsWith("ch_arch_") || cid.startsWith("ch_db_") || cname.startsWith("旧书归档") || cname.startsWith("永久词库")
                result.add(
                    FinalCheckUnitBucket(
                        origIdx = result.size,
                        chapter = ChapterInfo(id = cid, name = cname, wordCount = list.size),
                        code = if (isArchived) "旧" else "外",
                        dueList = dList,
                        frozenList = fList
                    )
                )
            }
        }
        result
    }

    var expandedUnitIds by remember(sessionKey, dayScope) {
        mutableStateOf(
            unitBuckets.filter { it.totalInDay > 0 }.take(3).map { it.chapter.id }.toSet()
        )
    }
    LaunchedEffect(unitBuckets) {
        if (expandedUnitIds.isEmpty()) {
            val firstActive = unitBuckets.filter { it.totalInDay > 0 }.take(3).map { it.chapter.id }.toSet()
            if (firstActive.isNotEmpty()) expandedUnitIds = firstActive
        }
    }

    val scopedSelectedDueWords = remember(dueWords, unitBuckets, selectedUnitIds) {
        if (selectedUnitIds.isEmpty()) dueWords
        else unitBuckets.filter { it.chapter.id in selectedUnitIds }.flatMap { it.dueList }
    }

    val globalFinalCpKey = "GLOBAL_R_TRACK"
    val activeFinalCheckpoint = remember(globalFinalCpKey, scopeKey, dueWords.size, inSession, checkpointRefreshTick) {
        DualTrackQuizEngine.getFinalCheckCheckpoint(context, globalFinalCpKey, scopeKey)
    }
    val activeFinalResumeSummary = remember(activeFinalCheckpoint, dueWords) {
        val cp = activeFinalCheckpoint ?: return@remember null
        val dueById = dueWords.associateBy { it.id }
        val dueByWord = dueWords.associateBy { it.word.trim().lowercase(Locale.US) }
        fun matchToken(token: String): Boolean = token in dueById || token.trim().lowercase(Locale.US) in dueByWord
        val curRemain = cp.remainingWordIds.count { matchToken(it) }
        val passedRemain = cp.passedBatchIds.count { matchToken(it) }
        val nextRemain = cp.nextBatchesWordIds.count { matchToken(it) }
        val stageText = if (cp.stage == 2) "汉译英" else "英译汉"
        when {
            curRemain > 0 -> "上次未完 · $stageText 剩 $curRemain 词"
            passedRemain > 0 -> "上次未完 · 待测汉译英 $passedRemain 词"
            nextRemain > 0 -> "上次未完 · 还有 $nextRemain 词待续"
            else -> null
        }
    }

    fun launchNewBatch(wordsSource: List<WordItem>, resetCounters: Boolean = true) {
        if (wordsSource.isEmpty()) return
        val firstBatch = if (wordsSource.size > configuredChunkSize) wordsSource.take(configuredChunkSize) else wordsSource
        val rest = if (wordsSource.size > configuredChunkSize) wordsSource.drop(configuredChunkSize) else emptyList()
        phase1Queue = firstBatch
        phase1PassedWords = emptyList()
        phase2Queue = emptyList()
        remainingBatches = rest
        batchPhase = 1
        cursor = 0
        currentBatchTotal = firstBatch.size
        currentPhaseCompletedBase = 0
        batchRoundTick += 1L
        if (resetCounters) {
            day2LockedCount = 0
            graduatedCount = 0
            resetCount = 0
            history = emptyList()
        }
        reviewIndex = null
        inSession = true
        DualTrackQuizEngine.saveFinalCheckCheckpoint(
            context = context,
            wordbookId = globalFinalCpKey,
            scopeKey = scopeKey,
            checkpoint = ReadingProxyCheckpoint(
                wordbookId = globalFinalCpKey,
                titleBase = scopeLabel,
                stage = 1,
                remainingWordIds = firstBatch.map { it.word.trim().lowercase(Locale.US) },
                totalBatchCount = firstBatch.size,
                completedInBatch = 0,
                passedBatchIds = emptyList(),
                nextBatchesWordIds = rest.map { it.word.trim().lowercase(Locale.US) }
            )
        )
        checkpointRefreshTick += 1L
    }

    fun startOrResumeFinalCheck(customSource: List<WordItem>? = null) {
        if (customSource != null) {
            launchNewBatch(customSource, resetCounters = true)
            return
        }
        val cp = DualTrackQuizEngine.getFinalCheckCheckpoint(context, globalFinalCpKey, scopeKey)
        val dueById = dueWords.associateBy { it.id }
        val dueByWord = dueWords.associateBy { it.word.trim().lowercase(Locale.US) }
        fun resolveToken(token: String): WordItem? = dueById[token] ?: dueByWord[token.trim().lowercase(Locale.US)]
        if (cp != null) {
            val curWords = cp.remainingWordIds.mapNotNull { resolveToken(it) }.distinctBy { it.word.trim().lowercase(Locale.US) }
            val passedWords = cp.passedBatchIds.mapNotNull { resolveToken(it) }.distinctBy { it.word.trim().lowercase(Locale.US) }
            val nextWords = cp.nextBatchesWordIds.mapNotNull { resolveToken(it) }.distinctBy { it.word.trim().lowercase(Locale.US) }
            val trackedKeys = (curWords + passedWords + nextWords)
                .map { it.word.trim().lowercase(Locale.US) }
                .toHashSet()
            val newlyDueWords = dueWords.filter { it.word.trim().lowercase(Locale.US) !in trackedKeys }
            val mergedNextWords = nextWords + newlyDueWords
            if (curWords.isNotEmpty()) {
                remainingBatches = mergedNextWords
                if (cp.stage == 2) {
                    phase1Queue = emptyList()
                    phase1PassedWords = emptyList()
                    phase2Queue = curWords
                    batchPhase = 2
                    cursor = 0
                    currentBatchTotal = cp.totalBatchCount.coerceAtLeast(cp.completedInBatch + curWords.size)
                    currentPhaseCompletedBase = cp.completedInBatch
                } else {
                    phase1Queue = curWords
                    phase1PassedWords = passedWords
                    phase2Queue = emptyList()
                    batchPhase = 1
                    cursor = 0
                    currentBatchTotal = cp.totalBatchCount.coerceAtLeast(cp.completedInBatch + curWords.size)
                    currentPhaseCompletedBase = cp.completedInBatch
                }
                batchRoundTick += 1L
                day2LockedCount = 0
                graduatedCount = 0
                resetCount = 0
                history = emptyList()
                reviewIndex = null
                inSession = true
                return
            } else if (passedWords.isNotEmpty()) {
                val shuffledP2 = passedWords.shuffled()
                remainingBatches = mergedNextWords
                phase1Queue = emptyList()
                phase1PassedWords = emptyList()
                phase2Queue = shuffledP2
                batchPhase = 2
                cursor = 0
                currentBatchTotal = shuffledP2.size
                currentPhaseCompletedBase = 0
                batchRoundTick += 1L
                day2LockedCount = 0
                graduatedCount = 0
                resetCount = 0
                history = emptyList()
                reviewIndex = null
                inSession = true
                return
            } else if (mergedNextWords.isNotEmpty()) {
                launchNewBatch(mergedNextWords, resetCounters = true)
                return
            } else {
                DualTrackQuizEngine.clearFinalCheckCheckpoint(context, globalFinalCpKey, scopeKey)
                checkpointRefreshTick += 1L
            }
        }
        launchNewBatch(scopedSelectedDueWords.ifEmpty { dueWords }, resetCounters = true)
    }

    LaunchedEffect(sessionKey, autoStart) {
        if (autoStart && dueWords.isNotEmpty()) {
            startOrResumeFinalCheck()
        }
    }

    LaunchedEffect(allPoolWords) {
        latestSnapshot = allPoolWords
    }

    val finalAutoAdvanceDelayMs = remember(sessionKey) { DualTrackQuizEngine.getAutoAdvanceDelayMs(context) }
    val finalAutoSpeakEnabled = remember(sessionKey) { DualTrackQuizEngine.isAutoSpeakEnabled(context) }
    val finalBaseTrapProb = remember(sessionKey) { DualTrackQuizEngine.getNoneTrapPercent(context) / 100.0 }

    val activeQueue = if (batchPhase == 1) phase1Queue else phase2Queue
    val currentWord = if (inSession) activeQueue.getOrNull(cursor) else null
    FocusLockGuardEffect(
        active = inSession && currentWord != null,
        sessionLabel = scopeLabel
    )
    val questionCache = remember(sessionKey) { mutableStateMapOf<String, DualTrackQuestion>() }
    val curCacheKey = "${batchPhase}_${batchRoundTick}_${useInflection}_$cursor"
    var currentActiveQuestion by remember(sessionKey, curCacheKey, currentWord?.id) {
        val cached = questionCache[curCacheKey]
        mutableStateOf(if (cached != null && cached.target.id == currentWord?.id) cached else null)
    }
    LaunchedEffect(sessionKey, inSession, batchPhase, batchRoundTick, useInflection, cursor, activeQueue.size, distractorPools) {
        if (!inSession) return@LaunchedEffect
        val target = activeQueue.getOrNull(cursor) ?: return@LaunchedEffect
        val cachedCur = questionCache[curCacheKey]
        if (cachedCur != null && cachedCur.target.id == target.id) {
            currentActiveQuestion = cachedCur
        } else {
            val built = withContext(Dispatchers.Default) {
                if (batchPhase == 1) {
                    DualTrackQuizEngine.buildFinalCheckQuestion(
                        target = target,
                        pool = allPoolWords,
                        useInflection = useInflection,
                        lastWasNoneTrap = lastWasNoneTrap,
                        confusionHistory = confusionHistory,
                        baseTrapProbability = finalBaseTrapProb,
                        pools = distractorPools,
                        sessionTracker = distractorTracker
                    )
                } else {
                    DualTrackQuizEngine.buildStage2Question(
                        target = target,
                        pool = allPoolWords,
                        confusionHistory = confusionHistory,
                        pools = distractorPools,
                        sessionTracker = distractorTracker
                    )
                }
            }
            questionCache[curCacheKey] = built
            currentActiveQuestion = built
        }

        // 静默预生成当前阶段后续 3 题
        var rollingTrap = questionCache[curCacheKey]?.isNoneTrap ?: lastWasNoneTrap
        for (ahead in 1..3) {
            val nextIdx = cursor + ahead
            val nextWord = activeQueue.getOrNull(nextIdx) ?: break
            val nextKey = "${batchPhase}_${batchRoundTick}_${useInflection}_$nextIdx"
            val existing = questionCache[nextKey]
            if (existing != null && existing.target.id == nextWord.id) {
                rollingTrap = existing.isNoneTrap
                continue
            }
            val prebuilt = withContext(Dispatchers.Default) {
                if (batchPhase == 1) {
                    DualTrackQuizEngine.buildFinalCheckQuestion(
                        target = nextWord,
                        pool = allPoolWords,
                        useInflection = useInflection,
                        lastWasNoneTrap = rollingTrap,
                        confusionHistory = confusionHistory,
                        baseTrapProbability = finalBaseTrapProb,
                        pools = distractorPools,
                        sessionTracker = distractorTracker
                    )
                } else {
                    DualTrackQuizEngine.buildStage2Question(
                        target = nextWord,
                        pool = allPoolWords,
                        confusionHistory = confusionHistory,
                        pools = distractorPools,
                        sessionTracker = distractorTracker
                    )
                }
            }
            questionCache[nextKey] = prebuilt
            rollingTrap = prebuilt.isNoneTrap
        }
    }
    val activeQuestion = currentActiveQuestion

    fun flushFinalTelemetry() {
        val recs = finalTelemetry.consumeIfNotFlushed() ?: return
        val endTs = System.currentTimeMillis()
        val snapStartTs = finalTelemetry.sessionStartTs
        val snapReplay = finalTelemetry.replayCount
        val snapPause = finalTelemetry.pauseCount
        val d2Recs = recs.filter { it.stageOverride != StudyTelemetryConstants.STAGE_DAY_3 }
        val d3Recs = recs.filter { it.stageOverride == StudyTelemetryConstants.STAGE_DAY_3 }
        if (d2Recs.isNotEmpty()) {
            StudyTelemetryRepository.launchRecordChoiceSessionCompleted(
                context = context,
                repository = repository,
                payload = ChoiceSessionPayload(
                    startTs = snapStartTs,
                    endTs = endTs,
                    wordbookId = wordbookId,
                    track = StudyTelemetryConstants.TRACK_R,
                    route = StudyTelemetryConstants.ROUTE_R_3DAY,
                    stage = StudyTelemetryConstants.STAGE_DAY_2,
                    words = d2Recs.map { it.word },
                    replayCnt = snapReplay,
                    pauseCnt = snapPause,
                    itemRecords = d2Recs
                )
            )
        }
        if (d3Recs.isNotEmpty()) {
            StudyTelemetryRepository.launchRecordChoiceSessionCompleted(
                context = context,
                repository = repository,
                payload = ChoiceSessionPayload(
                    startTs = snapStartTs,
                    endTs = endTs,
                    wordbookId = wordbookId,
                    track = StudyTelemetryConstants.TRACK_R,
                    route = StudyTelemetryConstants.ROUTE_R_3DAY,
                    stage = StudyTelemetryConstants.STAGE_DAY_3,
                    words = d3Recs.map { it.word },
                    replayCnt = snapReplay,
                    pauseCnt = snapPause,
                    itemRecords = d3Recs
                )
            )
        }
    }

    DisposableEffect(lifecycleOwner, sessionKey) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> finalTelemetry.pauseTimer(countAsPause = true)
                Lifecycle.Event.ON_RESUME -> if (inSession && reviewIndex == null && !isAnswered && !showSettings) finalTelemetry.resumeTimer()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            flushFinalTelemetry()
        }
    }

    var remainingMs by remember(currentWord?.id, cursor, batchPhase, batchRoundTick, timerSeconds, inSession) {
        mutableLongStateOf(if (timerSeconds > 0) timerSeconds * 1000L else 0L)
    }

    LaunchedEffect(inSession, currentWord?.id, cursor, batchPhase, batchRoundTick, reviewIndex, showSettings) {
        if (inSession && currentWord != null && reviewIndex == null && !showSettings && !isAnswered) {
            finalTelemetry.onQuestionShown(currentWord, "${sessionKey}_${batchRoundTick}_${batchPhase}_${cursor}_${currentWord.id}")
            finalTelemetry.resumeTimer()
        } else if (reviewIndex != null || showSettings) {
            finalTelemetry.pauseTimer(countAsPause = true)
        }
    }

    // 实时同步终检分组断点（按全局作用域与英文词条小写持久化，切书后不断档）
    LaunchedEffect(inSession, batchPhase, cursor, isAnswered, activeQueue.size, phase1PassedWords.size, remainingBatches.size, sessionKey, batchRoundTick) {
        if (!inSession || activeQueue.isEmpty()) return@LaunchedEffect
        val nextIdx = if (isAnswered) cursor + 1 else cursor
        val remainKeys = if (nextIdx < activeQueue.size) {
            activeQueue.subList(nextIdx, activeQueue.size).map { it.word.trim().lowercase(Locale.US) }
        } else {
            emptyList()
        }
        val completed = (currentPhaseCompletedBase + nextIdx).coerceAtMost(currentBatchTotal.coerceAtLeast(activeQueue.size))
        if (batchPhase == 1) {
            DualTrackQuizEngine.saveFinalCheckCheckpoint(
                context = context,
                wordbookId = globalFinalCpKey,
                scopeKey = scopeKey,
                checkpoint = ReadingProxyCheckpoint(
                    wordbookId = globalFinalCpKey,
                    titleBase = scopeLabel,
                    stage = 1,
                    remainingWordIds = remainKeys,
                    totalBatchCount = currentBatchTotal,
                    completedInBatch = completed,
                    passedBatchIds = phase1PassedWords.map { it.word.trim().lowercase(Locale.US) },
                    nextBatchesWordIds = remainingBatches.map { it.word.trim().lowercase(Locale.US) }
                )
            )
        } else {
            DualTrackQuizEngine.saveFinalCheckCheckpoint(
                context = context,
                wordbookId = globalFinalCpKey,
                scopeKey = scopeKey,
                checkpoint = ReadingProxyCheckpoint(
                    wordbookId = globalFinalCpKey,
                    titleBase = scopeLabel,
                    stage = 2,
                    remainingWordIds = remainKeys,
                    totalBatchCount = currentBatchTotal,
                    completedInBatch = completed,
                    passedBatchIds = emptyList(),
                    nextBatchesWordIds = remainingBatches.map { it.word.trim().lowercase(Locale.US) }
                )
            )
        }
    }

    fun advanceFinalStep() {
        if (batchPhase == 1) {
            if (cursor + 1 < phase1Queue.size) {
                cursor += 1
            } else if (phase1PassedWords.isNotEmpty()) {
                val shuffledP2 = phase1PassedWords.shuffled()
                phase2Queue = shuffledP2
                batchPhase = 2
                cursor = 0
                currentBatchTotal = shuffledP2.size
                currentPhaseCompletedBase = 0
                batchRoundTick += 1L
                DualTrackQuizEngine.saveFinalCheckCheckpoint(
                    context = context,
                    wordbookId = globalFinalCpKey,
                    scopeKey = scopeKey,
                    checkpoint = ReadingProxyCheckpoint(
                        wordbookId = globalFinalCpKey,
                        titleBase = scopeLabel,
                        stage = 2,
                        remainingWordIds = shuffledP2.map { it.word.trim().lowercase(Locale.US) },
                        totalBatchCount = shuffledP2.size,
                        completedInBatch = 0,
                        passedBatchIds = emptyList(),
                        nextBatchesWordIds = remainingBatches.map { it.word.trim().lowercase(Locale.US) }
                    )
                )
                Toast.makeText(context, "本组英译汉完成，进入乱序汉译英 (${shuffledP2.size} 词)", Toast.LENGTH_SHORT).show()
            } else {
                scope.launch {
                    activePersistJobs.toList().joinAll()
                    val fresh = repository.getWords(wordbookId)
                    val finalList = fresh.ifEmpty { latestSnapshot }
                    latestSnapshot = finalList
                    if (remainingBatches.isEmpty()) {
                        flushFinalTelemetry()
                        DualTrackQuizEngine.clearFinalCheckCheckpoint(context, globalFinalCpKey, scopeKey)
                        checkpointRefreshTick += 1L
                        cursor += 1
                        onStageFinished(finalList)
                    } else {
                        flushFinalTelemetry()
                        finalTelemetry.reset()
                        DualTrackQuizEngine.saveFinalCheckCheckpoint(
                            context = context,
                            wordbookId = globalFinalCpKey,
                            scopeKey = scopeKey,
                            checkpoint = ReadingProxyCheckpoint(
                                wordbookId = globalFinalCpKey,
                                titleBase = scopeLabel,
                                stage = 1,
                                remainingWordIds = emptyList(),
                                totalBatchCount = 0,
                                completedInBatch = 0,
                                passedBatchIds = emptyList(),
                                nextBatchesWordIds = remainingBatches.map { it.word.trim().lowercase(Locale.US) }
                            )
                        )
                        checkpointRefreshTick += 1L
                        cursor += 1
                    }
                }
            }
        } else {
            if (cursor + 1 < phase2Queue.size) {
                cursor += 1
            } else {
                scope.launch {
                    activePersistJobs.toList().joinAll()
                    val fresh = repository.getWords(wordbookId)
                    val finalList = fresh.ifEmpty { latestSnapshot }
                    latestSnapshot = finalList
                    if (remainingBatches.isEmpty()) {
                        flushFinalTelemetry()
                        DualTrackQuizEngine.clearFinalCheckCheckpoint(context, globalFinalCpKey, scopeKey)
                        checkpointRefreshTick += 1L
                        cursor += 1
                        onStageFinished(finalList)
                    } else {
                        flushFinalTelemetry()
                        finalTelemetry.reset()
                        DualTrackQuizEngine.saveFinalCheckCheckpoint(
                            context = context,
                            wordbookId = globalFinalCpKey,
                            scopeKey = scopeKey,
                            checkpoint = ReadingProxyCheckpoint(
                                wordbookId = globalFinalCpKey,
                                titleBase = scopeLabel,
                                stage = 1,
                                remainingWordIds = emptyList(),
                                totalBatchCount = 0,
                                completedInBatch = 0,
                                passedBatchIds = emptyList(),
                                nextBatchesWordIds = remainingBatches.map { it.word.trim().lowercase(Locale.US) }
                            )
                        )
                        checkpointRefreshTick += 1L
                        cursor += 1
                    }
                }
            }
        }
    }

    fun commitFinalFail(
        target: WordItem,
        q: DualTrackQuestion,
        selIdx: Int,
        wrongOption: String,
        timeout: Boolean,
        dontKnow: Boolean = false
    ) {
        if (isAnswered) return
        if (q.stage == 2) {
            onSpeak(target)
        }
        isAnswered = true
        isPhaseSuccess = false
        isTimeout = timeout
        isDontKnow = dontKnow
        autoAdvancePaused = true
        resetCount += 1
        val answerText = if (q.stage != 2) {
            if (q.testedMeaningText.isNotBlank()) q.testedMeaningText else DualTrackQuizEngine.formatDisplayMeaning(target)
        } else {
            target.word
        }
        val stageLabel = if (target.finalStreak >= 1) "Day 3 毕业关" else "Day 2 终检"
        val phaseLabel = if (q.stage != 2) "1/2 英译汉" else "2/2 汉译英"
        finalTelemetry.finishQuestion(
            itemIndex = cursor + 1,
            word = target,
            isCorrect = false,
            errType = when {
                timeout -> StudyTelemetryConstants.ERR_TIMEOUT
                dontKnow -> StudyTelemetryConstants.ERR_MEANING
                else -> StudyTelemetryConstants.ERR_CONFUSE
            },
            userInput = when {
                timeout -> "超时未答"
                dontKnow -> "不认识"
                else -> wrongOption
            },
            correctRef = answerText,
            distractorWord = if (timeout || dontKnow) "-" else wrongOption,
            newlyMastered = false,
            stageOverride = if (target.finalStreak >= 1) StudyTelemetryConstants.STAGE_DAY_3 else StudyTelemetryConstants.STAGE_DAY_2
        )
        val failReason = when {
            timeout -> "已超时"
            dontKnow -> "主动标记不认识"
            else -> "回答错误"
        }
        val historyEntryIdx = history.size
        history = history + QuizHistoryItem(
            word = target,
            question = q,
            selectedIdx = selIdx,
            isCorrect = false,
            isTimeout = timeout,
            feedbackText = "$failReason · 终检进度清零，已打回当前词书「终检打回单元」并记入「错题集合」（正解：$answerText）",
            stageBadge = stageLabel,
            phaseBadge = phaseLabel
        )
        ReadingMistakeRepository.recordMistake(
            context = context,
            wordbookId = wordbookId,
            wordItem = target,
            stage = 3,
            wrongOptionText = wrongOption,
            isTimeout = timeout
        )
        onFinalWordCompleted(target.word.trim().lowercase(Locale.US))
        val now = System.currentTimeMillis()
        trackPersistJob {
            val updated = repository.demoteGlobalReadingWordToUnitZero(
                activeWordbookId = wordbookId,
                targetWord = target,
                nowMs = now
            )
            if (updated.isNotEmpty()) {
                val landedLabel = updated
                    .firstOrNull { it.word.equals(target.word, ignoreCase = true) }
                    ?.chapterName
                    ?.substringBefore(" · ")
                    ?.trim()
                    .orEmpty()
                if (landedLabel.isNotBlank() && historyEntryIdx < history.size) {
                    val curList = history.toMutableList()
                    val item = curList[historyEntryIdx]
                    if (item.word.id == target.id && !item.isCorrect) {
                        curList[historyEntryIdx] = item.copy(
                            feedbackText = "$failReason · 终检进度清零，已打回当前词书「$landedLabel」并记入「错题集合」（正解：$answerText）"
                        )
                        history = curList
                    }
                }
                latestSnapshot = updated
                onWordsUpdated(updated)
            }
        }
    }

    // 高精度倒计时协程（回顾模式时自动暂停）
    LaunchedEffect(currentWord?.id, cursor, batchPhase, batchRoundTick, isAnswered, timerSeconds, inSession, reviewIndex) {
        val target = currentWord
        val q = activeQuestion
        if (!inSession || target == null || q == null || isAnswered || timerSeconds <= 0 || reviewIndex != null) {
            return@LaunchedEffect
        }
        val totalMs = timerSeconds * 1000L
        val startTs = System.currentTimeMillis()
        while (true) {
            val elapsed = System.currentTimeMillis() - startTs
            val left = (totalMs - elapsed).coerceAtLeast(0L)
            remainingMs = left
            if (left <= 0L) {
                commitFinalFail(target, q, -1, "超时未选", timeout = true)
                break
            }
            delay(50L)
        }
    }

    // 终检：1/2 整组英译汉自动秒发音 + 预热下 4 词；2/2 整组乱序汉译英预缓冲所有选项（关闭自动发音时仍预热，保障手点秒播）
    LaunchedEffect(inSession, currentWord?.id, cursor, batchPhase, batchRoundTick, sessionKey, reviewIndex) {
        if (!inSession || currentWord == null || reviewIndex != null) return@LaunchedEffect
        if (batchPhase == 1) {
            val upcoming = (1..4).mapNotNull { activeQueue.getOrNull(cursor + it) }
            if (finalAutoSpeakEnabled) {
                onSpeak(currentWord)
                onPrebuffer(upcoming)
            } else {
                onPrebuffer(listOf(currentWord) + upcoming)
            }
        } else {
            val targets = buildList {
                add(currentWord)
                activeQuestion?.choices.orEmpty().mapNotNull { it.wordItem }.forEach { add(it) }
                activeQueue.getOrNull(cursor + 1)?.let { add(it) }
            }
            onPrebuffer(targets)
        }
    }

    // 选对自动推进（整组英译汉内逐词推进，组末自动切整组乱序汉译英；汉译英组末进下一组或完成）
    LaunchedEffect(cursor, batchPhase, batchRoundTick, isAnswered, isPhaseSuccess, autoAdvancePaused, reviewIndex, inSession) {
        if (!inSession || !isAnswered || !isPhaseSuccess || autoAdvancePaused || reviewIndex != null || finalAutoAdvanceDelayMs <= 0L) {
            return@LaunchedEffect
        }
        delay(if (batchPhase == 1) finalAutoAdvanceDelayMs else finalAutoAdvanceDelayMs + 250L)
        advanceFinalStep()
    }

    val dueD2Count = remember(dueWords) { dueWords.count { it.finalStreak == 0 } }
    val dueD3Count = remember(dueWords) { dueWords.count { it.finalStreak >= 1 } }
    val dailyTotal = currentBatchTotal.coerceAtLeast(currentPhaseCompletedBase + activeQueue.size)
    val dailyCurrent = (currentPhaseCompletedBase + cursor + 1).coerceAtMost(dailyTotal.coerceAtLeast(1))
    val canStepPrev = when (val rIdx = reviewIndex) {
        null -> history.isNotEmpty()
        else -> rIdx > 0
    }

    val isFinalFocusLocking by FocusLockManager.isLockingFlow.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 顶部栏（在测或有回顾历史时，1/N 紧邻左侧展示「‹ 上一词」）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SubPageBackBtn(palette = palette, onClick = onBack)
                Text(
                    text = when (dayScope) {
                        FinalCheckDayScope.DAY2 -> "第二天"
                        FinalCheckDayScope.DAY3 -> "第三天"
                        FinalCheckDayScope.ALL -> "阅读终检"
                    },
                    color = palette.ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                if (inSession && isFinalFocusLocking) {
                    HubSmallTag(
                        text = "锁机中",
                        bg = palette.greenSoft,
                        border = palette.greenBorder,
                        fg = palette.green
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (inSession && (currentWord != null || history.isNotEmpty())) {
                    PrevWordChip(
                        enabled = canStepPrev,
                        onClick = {
                            if (isAnswered) autoAdvancePaused = true
                            val curReview = reviewIndex
                            if (curReview == null) {
                                if (history.isNotEmpty()) reviewIndex = history.lastIndex
                            } else if (curReview > 0) {
                                reviewIndex = curReview - 1
                            }
                        },
                        palette = palette
                    )
                    val idxText = if (reviewIndex != null) {
                        "回顾 ${reviewIndex!! + 1}/${history.size}"
                    } else if (currentWord != null) {
                        "$dailyCurrent/$dailyTotal"
                    } else null
                    if (idxText != null) {
                        HubSmallTag(
                            text = idxText,
                            bg = palette.goldSoft,
                            border = palette.goldBorder,
                            fg = palette.gold
                        )
                    }
                }
                if (currentWord != null && timerSeconds > 0 && reviewIndex == null) {
                    val urgent = remainingMs <= 1600L && !isAnswered
                    Text(
                        text = String.format(Locale.US, "%.1fs", remainingMs / 1000.0),
                        color = if (urgent) palette.red else palette.gold,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .clip(CircleShape)
                        .background(if (showSettings) palette.goldSoft else palette.surface)
                        .border(1.dp, if (showSettings) palette.gold else palette.border, CircleShape)
                        .clickable { showSettings = !showSettings }
                        .padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (timerSeconds > 0) "${timerSeconds}s · 设置" else "不限时 · 设置",
                        color = if (showSettings) palette.gold else palette.inkSec,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
        }

        // 可折叠纯平设置面板（无任何降级回 W 开关）
        AnimatedVisibility(
            visible = showSettings,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "限时时长（英译汉 / 汉译英各自独立计时）",
                    color = palette.inkSec,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(4 to "4s", 5 to "5s", 6 to "6s", 8 to "8s", 0 to "不限时").forEach { (sec, label) ->
                        val active = timerSeconds == sec
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .clip(CircleShape)
                                .background(if (active) palette.green else palette.pageBg)
                                .border(1.dp, if (active) palette.green else palette.border, CircleShape)
                                .clickable {
                                    timerSeconds = sec
                                    DualTrackQuizEngine.setTimerSeconds(context, sec)
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) palette.greenInk else palette.inkSec,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.border))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "离线词形微变形 (-ed / -ing / -s)",
                            color = palette.ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "在 1/2 英译汉阶段展示常见派生词尾，贴近阅读语境",
                            color = palette.inkSec,
                            fontSize = 11.5.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    FlatGoldToggleSwitch(
                        checked = useInflection,
                        palette = palette,
                        onCheckedChange = { enabled ->
                            useInflection = enabled
                            DualTrackQuizEngine.setInflectionEnabled(context, enabled)
                        }
                    )
                }
            }
        }

        val reviewEntry = if (inSession) reviewIndex?.let { history.getOrNull(it) } else null
        if (!inSession) {
            // 终检概览 & 24h 冷冻队列视图
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (dayScope) {
                                    FinalCheckDayScope.DAY2 -> "第二天 · 巩固冻结词"
                                    FinalCheckDayScope.DAY3 -> "第三天 · 毕业冻结词"
                                    FinalCheckDayScope.ALL -> "连续 2 天两关终检"
                                },
                                color = palette.ink,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            HubSmallTag(
                                text = if (dueWords.isNotEmpty()) "${dueWords.size} 词已解锁" else "暂无解锁",
                                bg = if (dueWords.isNotEmpty()) palette.greenSoft else palette.subtle,
                                border = if (dueWords.isNotEmpty()) palette.greenBorder else palette.border,
                                fg = if (dueWords.isNotEmpty()) palette.green else palette.inkSec
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            when (dayScope) {
                                FinalCheckDayScope.DAY2 -> {
                                    OverviewMetricPill("Day 2 待检", dueWords.size, palette.green, palette, Modifier.weight(1f))
                                    OverviewMetricPill("待 4:00 解锁", frozenWords.size, palette.ink, palette, Modifier.weight(1f))
                                }
                                FinalCheckDayScope.DAY3 -> {
                                    OverviewMetricPill("Day 3 毕业关", dueWords.size, palette.gold, palette, Modifier.weight(1f))
                                    OverviewMetricPill("待 4:00 解锁", frozenWords.size, palette.ink, palette, Modifier.weight(1f))
                                }
                                FinalCheckDayScope.ALL -> {
                                    OverviewMetricPill("Day 2 待检", dueD2Count, palette.green, palette, Modifier.weight(1f))
                                    OverviewMetricPill("Day 3 毕业关", dueD3Count, palette.gold, palette, Modifier.weight(1f))
                                    OverviewMetricPill("待 4:00 解锁", frozenWords.size, palette.ink, palette, Modifier.weight(1f))
                                }
                            }
                        }

                        Text(
                            text = when (dayScope) {
                                FinalCheckDayScope.DAY2 ->
                                    "规则：第一天通过的词将移交冻结于此，次日凌晨 4:00 解锁。每 ${configuredChunkSize} 词为一组，整组先完成「英译汉 5选1」，再打乱统一完成「汉译英 4选1」；通过移入「第三天」，任一步答错或超时打回「在学词书」。"
                                FinalCheckDayScope.DAY3 ->
                                    "规则：第二天通过的词将移交冻结于此，次日凌晨 4:00 解锁。每 ${configuredChunkSize} 词为一组，整组先完成「英译汉 5选1」，再打乱统一完成「汉译英 4选1」；通过正式记为「已标熟 (R)」，任一步答错或超时打回「在学词书」。"
                                FinalCheckDayScope.ALL ->
                                    "规则：每 ${configuredChunkSize} 词为一组，整组先完成「英译汉 5选1」，再打乱统一完成「汉译英 4选1」。Day 2 全对次日凌晨 4:00 解锁 Day 3，Day 3 全对记为「已标熟 (R)」；任一步答错或超时打回「在学词书」。"
                            },
                            color = palette.inkSec,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )

                        val canStart = scopedSelectedDueWords.isNotEmpty() || (!activeFinalResumeSummary.isNullOrBlank() && dueWords.isNotEmpty())
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .alpha(if (canStart) 1f else 0.36f)
                                .clip(CircleShape)
                                .background(palette.green)
                                .clickable(enabled = canStart) {
                                    if (selectedUnitIds.isNotEmpty()) {
                                        startOrResumeFinalCheck(customSource = scopedSelectedDueWords)
                                    } else {
                                        startOrResumeFinalCheck()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when {
                                    !canStart -> "今日暂无到期${scopeLabel}词汇"
                                    selectedUnitIds.isEmpty() && !activeFinalResumeSummary.isNullOrBlank() ->
                                        "继续${scopeLabel}（$activeFinalResumeSummary）"
                                    selectedUnitIds.isNotEmpty() ->
                                        "开始已选单元${scopeLabel} (${scopedSelectedDueWords.size} 词 · 每组 ${configuredChunkSize} 词)"
                                    else ->
                                        "开始${scopeLabel} (${dueWords.size} 词 · 每组 ${configuredChunkSize} 词)"
                                },
                                color = palette.greenInk,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }

                // Bug 4：小词书式单元筛选控制条（有移交任务的单元亮红标，支持展开查看与单单元开测）
                val taskBuckets = unitBuckets.filter { it.totalInDay > 0 }
                val visibleBuckets = unitBuckets.filter { b ->
                    val matchUnit = selectedUnitIds.isEmpty() || b.chapter.id in selectedUnitIds
                    val matchStatus = when (overviewStatusFilter) {
                        1 -> b.dueList.isNotEmpty()
                        2 -> b.frozenList.isNotEmpty()
                        else -> b.totalInDay > 0
                    }
                    matchUnit && matchStatus
                }
                val visibleTotalCount = visibleBuckets.sumOf { b ->
                    when (overviewStatusFilter) {
                        1 -> b.dueList.size
                        2 -> b.frozenList.size
                        else -> b.totalInDay
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .height(32.dp)
                                        .clip(CircleShape)
                                        .background(if (selectedUnitIds.isNotEmpty() || showUnitPicker) palette.goldSoft else palette.surface)
                                        .border(
                                            1.dp,
                                            if (selectedUnitIds.isNotEmpty() || showUnitPicker) palette.goldBorder else palette.border,
                                            CircleShape
                                        )
                                        .clickable { showUnitPicker = !showUnitPicker }
                                        .padding(horizontal = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (taskBuckets.isNotEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(palette.red)
                                        )
                                    }
                                    Text(
                                        text = if (selectedUnitIds.isEmpty()) {
                                            "全部单元 · $visibleTotalCount 词"
                                        } else {
                                            "已选 ${selectedUnitIds.size} 单元 · $visibleTotalCount 词"
                                        },
                                        color = if (selectedUnitIds.isNotEmpty()) palette.gold else palette.ink,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                    Text(
                                        text = if (showUnitPicker) "▴" else "▾",
                                        color = palette.inkMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                if (selectedUnitIds.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(palette.surface)
                                            .border(1.dp, palette.border, CircleShape)
                                            .clickable { selectedUnitIds = emptySet() },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = "×", color = palette.inkSec, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf(0 to "全部", 1 to "可测", 2 to "冻结").forEach { (idx, label) ->
                                    val active = overviewStatusFilter == idx
                                    Box(
                                        modifier = Modifier
                                            .height(28.dp)
                                            .clip(CircleShape)
                                            .background(if (active) palette.ink else palette.surface)
                                            .border(1.dp, if (active) palette.ink else palette.border, CircleShape)
                                            .clickable { overviewStatusFilter = idx }
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (active) palette.pageBg else palette.inkSec,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        // 可展开单元选择矩阵面板（有移交任务的单元亮红标置顶，无任务单元置灰沉底）
                        AnimatedVisibility(
                            visible = showUnitPicker,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            val sortedBuckets = remember(unitBuckets) {
                                unitBuckets.sortedWith(
                                    compareByDescending<FinalCheckUnitBucket> { it.totalInDay > 0 }
                                        .thenBy { it.origIdx }
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.surface)
                                    .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "按单元筛选（红标 = 已移交至${scopeLabel}）",
                                        color = palette.inkSec,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "仅看有任务",
                                            color = palette.red,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.clickable {
                                                selectedUnitIds = taskBuckets.map { it.chapter.id }.toSet()
                                            }
                                        )
                                        Text(
                                            text = "全部",
                                            color = palette.gold,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.clickable {
                                                selectedUnitIds = emptySet()
                                            }
                                        )
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    sortedBuckets.forEach { bucket ->
                                        val hasTask = bucket.totalInDay > 0
                                        val isSelected = bucket.chapter.id in selectedUnitIds
                                        val bgColor = when {
                                            isSelected -> palette.goldSoft
                                            hasTask -> palette.redSoft
                                            else -> palette.subtle
                                        }
                                        val borderColor = when {
                                            isSelected -> palette.gold
                                            hasTask -> palette.redBorder
                                            else -> palette.border
                                        }
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(bgColor)
                                                .border(1.dp, borderColor, RoundedCornerShape(8.dp))
                                                .clickable {
                                                    selectedUnitIds = if (isSelected) {
                                                        selectedUnitIds - bucket.chapter.id
                                                    } else {
                                                        selectedUnitIds + bucket.chapter.id
                                                    }
                                                }
                                                .padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            if (hasTask) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(palette.red)
                                                )
                                            }
                                            Text(
                                                text = bucket.code,
                                                color = if (hasTask) palette.ink else palette.inkMuted,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(
                                                text = "${bucket.totalInDay}",
                                                color = if (hasTask) palette.red else palette.inkMuted,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                style = TextStyle(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (visibleBuckets.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                                .padding(vertical = 28.dp, horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "当前筛选下暂无${scopeLabel}词汇",
                                color = palette.inkMuted,
                                fontSize = 13.sp
                            )
                        }
                    }
                } else {
                    items(items = visibleBuckets, key = { "bucket_${it.chapter.id}" }) { bucket ->
                        val isExpanded = bucket.chapter.id in expandedUnitIds
                        val bucketDue = if (overviewStatusFilter == 2) emptyList() else bucket.dueList
                        val bucketFrozen = if (overviewStatusFilter == 1) emptyList() else bucket.frozenList
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.surface)
                                .border(1.dp, if (bucket.totalInDay > 0) palette.redBorder else palette.border, RoundedCornerShape(14.dp))
                        ) {
                            // 单元头：红点任务标记 + 单元号 + 章节名 + 计数 + 测本单元 + 展开/收起
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expandedUnitIds = if (isExpanded) {
                                            expandedUnitIds - bucket.chapter.id
                                        } else {
                                            expandedUnitIds + bucket.chapter.id
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(palette.red)
                                    )
                                    Text(
                                        text = bucket.code,
                                        color = palette.red,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = bucket.chapter.name,
                                        color = palette.ink,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (bucket.dueList.isNotEmpty()) {
                                        Box(
                                            modifier = Modifier.clickable {
                                                startOrResumeFinalCheck(customSource = bucket.dueList)
                                            }
                                        ) {
                                            HubSmallTag(
                                                text = "测本单元 (${bucket.dueList.size})",
                                                bg = palette.greenSoft,
                                                border = palette.greenBorder,
                                                fg = palette.green
                                            )
                                        }
                                    }
                                    if (bucket.frozenList.isNotEmpty()) {
                                        HubSmallTag(
                                            text = "冻 ${bucket.frozenList.size}",
                                            bg = palette.redSoft,
                                            border = palette.redBorder,
                                            fg = palette.red
                                        )
                                    }
                                    Text(
                                        text = if (isExpanded) "▴" else "▾",
                                        color = palette.inkMuted,
                                        fontSize = 13.sp
                                    )
                                }
                            }

                            if (isExpanded) {
                                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.border))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    bucketDue.forEach { item ->
                                        val isDay3Due = item.finalStreak >= 1
                                        val isSpeaking = playingWordId == item.id
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(palette.pageBg)
                                                .border(1.dp, palette.greenBorder, RoundedCornerShape(10.dp))
                                                .clickable { onSpeak(item) }
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = item.word,
                                                        color = if (isSpeaking) palette.gold else palette.ink,
                                                        fontSize = 14.5.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    HubSmallTag(
                                                        text = if (isDay3Due) "Day 3 可测" else "Day 2 可测",
                                                        bg = palette.greenSoft,
                                                        border = palette.greenBorder,
                                                        fg = palette.green
                                                    )
                                                }
                                                Text(
                                                    text = DualTrackQuizEngine.formatDisplayMeaning(item),
                                                    color = palette.inkSec,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "已解锁",
                                                color = palette.green,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    bucketFrozen.forEach { item ->
                                        val isDay3Wait = item.finalStreak >= 1
                                        val isSpeaking = playingWordId == item.id
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(palette.pageBg)
                                                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                                                .clickable { onSpeak(item) }
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = item.word,
                                                        color = if (isSpeaking) palette.gold else palette.ink,
                                                        fontSize = 14.5.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    HubSmallTag(
                                                        text = if (isDay3Wait) "等 Day 3" else "等 Day 2",
                                                        bg = if (isDay3Wait) palette.goldSoft else palette.redSoft,
                                                        border = if (isDay3Wait) palette.goldBorder else palette.redBorder,
                                                        fg = if (isDay3Wait) palette.gold else palette.red
                                                    )
                                                }
                                                Text(
                                                    text = DualTrackQuizEngine.formatDisplayMeaning(item),
                                                    color = palette.inkSec,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = DualTrackQuizEngine.formatRemainingUnlock(DualTrackQuizEngine.effectiveUnlockAt(item)),
                                                color = palette.inkMuted,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                style = TextStyle(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (reviewEntry != null) {
            val rWord = reviewEntry.word
            val rQuestion = reviewEntry.question
            val isPhase1Rev = rQuestion.stage != 2
            val isSpeaking = playingWordId == rWord.id
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    reviewEntry.stageBadge?.let {
                        HubSmallTag(text = it, bg = palette.goldSoft, border = palette.goldBorder, fg = palette.gold)
                    }
                    reviewEntry.phaseBadge?.let {
                        HubSmallTag(text = it, bg = palette.subtle, border = palette.border, fg = palette.inkSec)
                    }
                }

                val inspectedDistractorWord = reviewInspectedChoiceIdx
                    ?.let { rQuestion.choices.getOrNull(it) }
                    ?.takeIf { !it.isCorrect && !it.isNoneOption }
                    ?.wordItem?.word

                RealWordInspectCard(
                    item = rWord,
                    badgeLabel = "回顾原词 · #${reviewIndex!! + 1}",
                    badgeSoft = palette.goldSoft,
                    badgeBorder = palette.goldBorder,
                    badgeFg = palette.gold,
                    isSpeaking = isSpeaking,
                    onSpeak = onSpeak,
                    palette = palette,
                    compareWithWord = inspectedDistractorWord,
                    onInspectDictionary = openWordDictSafely
                )

                DrillChoicesInspectionList(
                    choices = rQuestion.choices,
                    optionKeys = if (isPhase1Rev) listOf("A", "B", "C", "D", "E") else listOf("A", "B", "C", "D"),
                    isMonoChoices = !isPhase1Rev,
                    isAnswered = true,
                    selectedIdx = reviewEntry.selectedIdx,
                    inspectedIdx = reviewInspectedChoiceIdx,
                    playingWordId = playingWordId,
                    onSpeak = onSpeak,
                    onOptionClick = { idx ->
                        reviewInspectedChoiceIdx = if (reviewInspectedChoiceIdx == idx) null else idx
                    },
                    palette = palette,
                    compareTargetWord = rWord.word,
                    showChoicePosHint = rQuestion.showPosHint,
                    onInspectDictionary = openWordDictSafely
                )

                val bannerBg = if (reviewEntry.isCorrect) palette.greenSoft else palette.redSoft
                val bannerBorder = if (reviewEntry.isCorrect) palette.greenBorder else palette.redBorder
                val bannerFg = if (reviewEntry.isCorrect) palette.green else palette.red
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(bannerBg)
                        .border(1.dp, bannerBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = reviewEntry.feedbackText,
                        color = bannerFg,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 18.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (reviewIndex!! < history.lastIndex) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(palette.surface)
                                .border(1.dp, palette.border, CircleShape)
                                .clickable { reviewIndex = reviewIndex!! + 1 },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "下一回顾",
                                color = palette.ink,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1.3f)
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(palette.ink)
                            .clickable {
                                reviewIndex = null
                                if (!isAnswered) autoAdvancePaused = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (currentWord != null) "返回当前题" else "查看本轮结果",
                            color = palette.pageBg,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else if (inSession && activeQueue.isEmpty() && autoStart) {
            // 首帧自动开测队列注入期间保持纯净过渡，绝不闪出概览页或完成页
            Box(modifier = Modifier.weight(1f).fillMaxWidth())
        } else if (inSession && currentWord != null && activeQuestion == null) {
            // 后台线程正在准备第 0 题（约 2~5ms），纯净占位防误判完成页
            Box(modifier = Modifier.weight(1f).fillMaxWidth())
        } else if (currentWord == null || activeQuestion == null) {
            val hasNextBatch = remainingBatches.isNotEmpty()
            CompletionFlatState(
                badgeText = if (hasNextBatch) "本组${scopeLabel}完成" else "本轮${scopeLabel}完成",
                badgeBg = palette.greenSoft,
                badgeBorder = palette.greenBorder,
                badgeFg = palette.green,
                title = if (hasNextBatch) {
                    "本组已完成 · 还有 ${remainingBatches.size} 词待测"
                } else {
                    "${scopeLabel}队列已清空"
                },
                subtitle = "Day 2 锁至 4:00：$day2LockedCount 词 · Day 3 正式标熟：$graduatedCount 词 · 答错/超时打回重学：$resetCount 词",
                primaryButtonText = if (hasNextBatch) {
                    "继续下一组（剩余 ${remainingBatches.size} 词）"
                } else {
                    "查看单元与冻结队列"
                },
                primaryButtonIsGreen = hasNextBatch,
                onPrimaryClick = {
                    if (hasNextBatch) {
                        launchNewBatch(remainingBatches, resetCounters = false)
                    } else {
                        inSession = false
                    }
                },
                secondaryButtonText = "返回词书",
                onSecondaryClick = onBack,
                palette = palette
            )
        } else {
            val isDay3 = currentWord.finalStreak >= 1
            val isPhase1 = batchPhase == 1
            val cnText = activeQuestion.promptText.ifBlank { DualTrackQuizEngine.formatQuizMeaning(currentWord) }
            val optionKeys = if (isPhase1) listOf("A", "B", "C", "D", "E") else listOf("A", "B", "C", "D")
            val isSpeaking = playingWordId == currentWord.id
            val activeInspectedDistractorWord = if (isAnswered) {
                inspectedChoiceIdx
                    ?.let { activeQuestion.choices.getOrNull(it) }
                    ?.takeIf { !it.isCorrect && !it.isNoneOption }
                    ?.wordItem?.word
            } else {
                null
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 阶段条
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HubSmallTag(
                            text = if (isDay3) "Day 3 毕业关" else "Day 2 终检",
                            bg = if (isDay3) palette.goldSoft else palette.greenSoft,
                            border = if (isDay3) palette.goldBorder else palette.greenBorder,
                            fg = if (isDay3) palette.gold else palette.green
                        )
                        HubSmallTag(
                            text = if (isPhase1) "1/2 英译汉" else "2/2 汉译英",
                            bg = palette.subtle,
                            border = palette.border,
                            fg = palette.inkSec
                        )
                        if (isPhase1 && activeQuestion.isRareMeaningTest) {
                            HubSmallTag(
                                text = "熟词僻义",
                                bg = palette.goldSoft,
                                border = palette.goldBorder,
                                fg = palette.gold
                            )
                        }
                    }
                    Text(
                        text = "$dailyCurrent/$dailyTotal",
                        color = palette.inkSec,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }

                if (timerSeconds > 0) {
                    val ratio = (remainingMs.toFloat() / (timerSeconds * 1000f)).coerceIn(0f, 1f)
                    FlatProgressBar(
                        progress = ratio,
                        trackColor = palette.subtle,
                        fillColor = if (ratio <= 0.32f && !isAnswered) palette.red else palette.gold
                    )
                }

                // 题干
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                        .clickable {
                            if (isAnswered) autoAdvancePaused = true
                            if (isPhase1) onSpeak(currentWord)
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (activeQuestion.showPosHint && activeQuestion.targetPosHint.isNotBlank()) {
                            HubSmallTag(
                                text = "考词性 · ${activeQuestion.targetPosHint}",
                                bg = palette.goldSoft,
                                border = palette.goldBorder,
                                fg = palette.gold
                            )
                        }
                        val promptTextRaw = if (isPhase1) activeQuestion.promptText else cnText
                        val shouldHighlightPrompt = isPhase1 && isAnswered &&
                            activeInspectedDistractorWord != null &&
                            activeQuestion.promptText.equals(currentWord.word, ignoreCase = true)
                        val (promptAnnotated, hasPromptDiff) = remember(
                            promptTextRaw,
                            activeInspectedDistractorWord,
                            shouldHighlightPrompt,
                            palette.ink,
                            palette.red,
                            palette.redSoft
                        ) {
                            if (shouldHighlightPrompt) {
                                buildConfusableHighlightedWord(
                                    word = promptTextRaw,
                                    referenceWord = activeInspectedDistractorWord,
                                    baseColor = palette.ink,
                                    diffColor = palette.red,
                                    diffBgColor = palette.redSoft,
                                    normalWeight = FontWeight.SemiBold
                                )
                            } else {
                                AnnotatedString(promptTextRaw) to false
                            }
                        }
                        Text(
                            text = promptAnnotated,
                            color = palette.ink,
                            fontSize = if (isPhase1) 21.sp else 18.5.sp,
                            fontWeight = if (hasPromptDiff) FontWeight.SemiBold else FontWeight.Bold,
                            lineHeight = 25.sp
                        )
                        val subMeta = if (isPhase1) {
                            buildString {
                                if (currentWord.phonetic.isNotBlank()) append(currentWord.phonetic.trim())
                                if (activeQuestion.isInflected && activeQuestion.promptText != currentWord.word) {
                                    if (isNotEmpty()) append(" · ")
                                    append("原形: ${currentWord.word}")
                                }
                            }
                        } else if (activeQuestion.showPosHint && activeQuestion.targetPosHint.isNotBlank()) {
                            "同义词性区分题 · 请按词性选对应英文（可点右侧喇叭听音）"
                        } else {
                            "请选择对应英文词汇（点击右侧喇叭可听音提示）"
                        }
                        if (subMeta.isNotBlank()) {
                            Text(
                                text = subMeta,
                                color = palette.inkMuted,
                                fontSize = 12.sp,
                                fontFamily = if (isPhase1) FontFamily.Monospace else FontFamily.Default
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (isSpeaking) palette.goldSoft else palette.pageBg)
                            .border(1.dp, if (isSpeaking) palette.gold else palette.border, CircleShape)
                            .clickable {
                                finalTelemetry.recordReplay()
                                if (isAnswered) autoAdvancePaused = true
                                onSpeak(currentWord)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSpeaking) {
                            HubAnimatedVoiceWave(color = palette.gold)
                        } else {
                            HubSpeakerIcon(color = palette.ink, size = 15.dp)
                        }
                    }
                }

                // 选项列表（答后点击任意选项可暂停自动跳转并查看该选项真实单词与释义）
                DrillChoicesInspectionList(
                    choices = activeQuestion.choices,
                    optionKeys = optionKeys,
                    isMonoChoices = !isPhase1,
                    isAnswered = isAnswered,
                    selectedIdx = selectedIdx,
                    inspectedIdx = inspectedChoiceIdx,
                    playingWordId = playingWordId,
                    onSpeak = onSpeak,
                    compareTargetWord = currentWord.word,
                    showChoicePosHint = activeQuestion.showPosHint,
                    onInspectDictionary = openWordDictSafely,
                    onOptionClick = { idx ->
                        if (!isAnswered) {
                            if (!isPhase1) {
                                onSpeak(currentWord)
                            }
                            val choice = activeQuestion.choices[idx]
                            selectedIdx = idx
                            if (isPhase1) {
                                lastWasNoneTrap = activeQuestion.isNoneTrap
                            }
                            if (choice.isCorrect) {
                                autoAdvancePaused = false
                                isAnswered = true
                                isPhaseSuccess = true
                                isTimeout = false
                                finalTelemetry.finishQuestion(
                                    itemIndex = cursor + 1,
                                    word = currentWord,
                                    isCorrect = true,
                                    correctRef = if (isPhase1) DualTrackQuizEngine.formatDisplayMeaning(currentWord) else currentWord.word,
                                    newlyMastered = !isPhase1 && isDay3,
                                    stageOverride = if (isDay3) StudyTelemetryConstants.STAGE_DAY_3 else StudyTelemetryConstants.STAGE_DAY_2
                                )
                                val stageLabel = if (isDay3) "Day 3 毕业关" else "Day 2 终检"
                                val phaseLabel = if (isPhase1) "1/2 英译汉" else "2/2 汉译英"
                                val okFeedback = when {
                                    isPhase1 -> "1/2 英译汉通过 · 本组测完后统一考汉译英"
                                    isDay3 -> "Day 3 毕业关全对 · 正式记为「已标熟 (R)」"
                                    else -> "Day 2 终检全对 · 次日凌晨 4:00 解锁 Day 3 毕业关"
                                }
                                if (isPhase1 && phase1PassedWords.none { it.id == currentWord.id }) {
                                    phase1PassedWords = phase1PassedWords + currentWord
                                }
                                history = history + QuizHistoryItem(
                                    word = currentWord,
                                    question = activeQuestion,
                                    selectedIdx = idx,
                                    isCorrect = true,
                                    isTimeout = false,
                                    feedbackText = okFeedback,
                                    stageBadge = stageLabel,
                                    phaseBadge = phaseLabel
                                )
                                if (!isPhase1) {
                                    onFinalWordCompleted(currentWord.word.trim().lowercase(Locale.US))
                                    val now = System.currentTimeMillis()
                                    if (isDay3) {
                                        graduatedCount += 1
                                        ReadingMistakeRepository.markWordResolvedGlobally(context, currentWord.word)
                                        trackPersistJob {
                                            val updated = repository.syncGlobalReadingWordUpdate(wordbookId, currentWord) { item ->
                                                item.copy(
                                                    stage1Done = true,
                                                    stage2Done = true,
                                                    finalStreak = 2,
                                                    studyStatus = 3,
                                                    unlockAt = 0L,
                                                    lastStudiedTime = now
                                                )
                                            }
                                            if (updated.isNotEmpty()) {
                                                latestSnapshot = updated
                                                onWordsUpdated(updated)
                                            }
                                        }
                                    } else {
                                        day2LockedCount += 1
                                        val nextLock = DualTrackQuizEngine.lock24HoursMillis(now)
                                        trackPersistJob {
                                            val updated = repository.syncGlobalReadingWordUpdate(wordbookId, currentWord) { item ->
                                                item.copy(
                                                    stage1Done = true,
                                                    stage2Done = true,
                                                    finalStreak = 1,
                                                    unlockAt = nextLock,
                                                    lastStudiedTime = now
                                                )
                                            }
                                            if (updated.isNotEmpty()) {
                                                latestSnapshot = updated
                                                onWordsUpdated(updated)
                                            }
                                        }
                                    }
                                }
                            } else {
                                commitFinalFail(currentWord, activeQuestion, idx, choice.text, timeout = false)
                            }
                        } else {
                            autoAdvancePaused = true
                            inspectedChoiceIdx = if (inspectedChoiceIdx == idx) null else idx
                        }
                    },
                    onDontKnowClick = {
                        if (!isAnswered) {
                            if (isPhase1) {
                                lastWasNoneTrap = activeQuestion.isNoneTrap
                            }
                            commitFinalFail(
                                target = currentWord,
                                q = activeQuestion,
                                selIdx = -1,
                                wrongOption = "主动标记：不认识",
                                timeout = false,
                                dontKnow = true
                            )
                        }
                    },
                    palette = palette
                )

                if (isAnswered) {
                    val bannerBg = if (isPhaseSuccess) palette.greenSoft else palette.redSoft
                    val bannerBorder = if (isPhaseSuccess) palette.greenBorder else palette.redBorder
                    val bannerFg = if (isPhaseSuccess) palette.green else palette.red
                    val answerText = if (isPhase1) {
                        if (activeQuestion.testedMeaningText.isNotBlank()) activeQuestion.testedMeaningText
                        else DualTrackQuizEngine.formatDisplayMeaning(currentWord)
                    } else {
                        currentWord.word
                    }
                    val failReason = when {
                        isTimeout -> "已超时"
                        isDontKnow -> "主动标记不认识"
                        else -> "回答错误"
                    }
                    val feedbackText = when {
                        isPhaseSuccess && isPhase1 ->
                            "1/2 英译汉通过 · 本组测完后统一考汉译英"
                        isPhaseSuccess && !isPhase1 && isDay3 ->
                            "Day 3 毕业关全对 · 正式记为「已标熟 (R)」"
                        isPhaseSuccess && !isPhase1 ->
                            "Day 2 终检全对 · 次日凌晨 4:00 解锁 Day 3 毕业关"
                        else ->
                            "$failReason · 终检进度清零，已打回当前词书「第0单元」并记入「错题集合」（正解：$answerText）"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(bannerBg)
                            .border(1.dp, bannerBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isPhaseSuccess && !autoAdvancePaused && finalAutoAdvanceDelayMs > 0L) "$feedbackText · 自动跳转中" else feedbackText,
                            color = bannerFg,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (isPhaseSuccess && !autoAdvancePaused && finalAutoAdvanceDelayMs > 0L) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(palette.surface)
                                    .border(1.dp, bannerBorder, CircleShape)
                                    .clickable { autoAdvancePaused = true }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "暂停细看",
                                    color = bannerFg,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    if (!isPhaseSuccess || autoAdvancePaused || finalAutoAdvanceDelayMs <= 0L) {
                        RealWordInspectCard(
                            item = currentWord,
                            badgeLabel = "真实词条对照",
                            badgeSoft = palette.goldSoft,
                            badgeBorder = palette.goldBorder,
                            badgeFg = palette.gold,
                            isSpeaking = isSpeaking,
                            onSpeak = onSpeak,
                            palette = palette,
                            compareWithWord = activeInspectedDistractorWord,
                            onInspectDictionary = openWordDictSafely
                        )

                        val isLastInQueue = cursor + 1 >= activeQueue.size
                        val ctaText = when {
                            isPhase1 && isLastInQueue && phase1PassedWords.isNotEmpty() ->
                                "进入本组汉译英 (${phase1PassedWords.size} 词)"
                            !isPhase1 && isLastInQueue && remainingBatches.isNotEmpty() ->
                                "完成本组（继续下一组）"
                            isLastInQueue -> "完成本组"
                            else -> "下一词"
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(if (isPhaseSuccess) palette.green else palette.ink)
                                .clickable { advanceFinalStep() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = ctaText,
                                color = if (isPhaseSuccess) palette.greenInk else palette.pageBg,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusLockGuardEffect(
    active: Boolean,
    sessionLabel: String
) {
    val context = LocalContext.current
    LaunchedEffect(active, sessionLabel) {
        if (active) {
            FocusLockManager.startLock(context, sessionLabel)
        } else {
            FocusLockManager.stopLock()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            FocusLockManager.stopLock()
        }
    }
}

@Composable
private fun FocusLockExitConfirmDialog(
    palette: ReadingHubPalette,
    onContinue: () -> Unit,
    onForceExit: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onContinue,
        containerColor = palette.surface,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(16.dp),
        title = {
            Text(
                text = "正在专注背词，背完自动解锁",
                color = palette.ink,
                fontWeight = FontWeight.Bold,
                fontSize = 16.5.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "当前已开启背词专注锁机，完成本组词后会自动解除锁机。如遇急事需中断，可点击下方紧急解锁退出。",
                    color = palette.inkSec,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.green)
                        .clickable { onContinue() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "继续背词",
                        color = palette.greenInk,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onForceExit) {
                Text(
                    text = "紧急放弃并解锁",
                    color = palette.red,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}

@Composable
private fun DrillChoicesInspectionList(
    choices: List<com.k2fsa.sherpa.onnx.dictation.engine.QuizChoice>,
    optionKeys: List<String>,
    isMonoChoices: Boolean,
    isAnswered: Boolean,
    selectedIdx: Int,
    inspectedIdx: Int?,
    playingWordId: String?,
    onSpeak: (WordItem) -> Unit,
    onOptionClick: (Int) -> Unit,
    onDontKnowClick: (() -> Unit)? = null,
    palette: ReadingHubPalette,
    compareTargetWord: String? = null,
    showChoicePosHint: Boolean = false,
    onInspectDictionary: ((String) -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (isAnswered) {
            Text(
                text = "点击任意选项看真实词条 · 双击词条卡片查详情",
                color = palette.inkMuted,
                fontSize = 11.sp
            )
        }
        choices.forEachIndexed { idx, choice ->
            val isChosenWrong = isAnswered && idx == selectedIdx && !choice.isCorrect
            val isRevealCorrect = isAnswered && choice.isCorrect
            val isInspected = isAnswered && inspectedIdx == idx
            val rowBg = when {
                isRevealCorrect -> palette.greenSoft
                isChosenWrong -> palette.redSoft
                isInspected -> palette.goldSoft
                else -> palette.surface
            }
            val rowBorder = when {
                isRevealCorrect -> palette.green
                isChosenWrong -> palette.red
                isInspected -> palette.gold
                else -> palette.border
            }
            val rowFg = when {
                isRevealCorrect -> palette.green
                isChosenWrong -> palette.red
                else -> palette.ink
            }
            val keyBg = when {
                isRevealCorrect -> palette.green
                isChosenWrong -> palette.red
                isInspected -> palette.gold
                else -> palette.subtle
            }
            val keyFg = when {
                isRevealCorrect -> palette.greenInk
                isChosenWrong -> Color.White
                isInspected -> palette.goldInk
                else -> palette.inkSec
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(rowBg)
                        .border(1.dp, rowBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            if (isAnswered && inspectedIdx != idx) {
                                choice.wordItem?.let { onSpeak(it) }
                            }
                            onOptionClick(idx)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(keyBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = optionKeys.getOrElse(idx) { "${idx + 1}" },
                            color = keyFg,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    if (!isMonoChoices && showChoicePosHint && choice.posHint.isNotBlank() && !choice.isNoneOption) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(palette.goldSoft)
                                .border(1.dp, palette.goldBorder, RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = choice.posHint,
                                color = palette.gold,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    val shouldHighlightChoiceRow = isMonoChoices && isAnswered && !choice.isCorrect && !choice.isNoneOption && !compareTargetWord.isNullOrBlank()
                    val choiceAnnotated = remember(choice.text, compareTargetWord, shouldHighlightChoiceRow, rowFg, palette.red, palette.redSoft) {
                        if (shouldHighlightChoiceRow) {
                            buildConfusableHighlightedWord(
                                word = choice.text,
                                referenceWord = compareTargetWord,
                                baseColor = rowFg,
                                diffColor = palette.red,
                                diffBgColor = palette.redSoft,
                                normalWeight = FontWeight.Medium
                            ).first
                        } else {
                            AnnotatedString(choice.text)
                        }
                    }
                    Text(
                        text = choiceAnnotated,
                        color = rowFg,
                        fontSize = if (isMonoChoices) 14.5.sp else 13.5.sp,
                        fontFamily = if (isMonoChoices) FontFamily.Monospace else FontFamily.Default,
                        fontWeight = if (isRevealCorrect || isChosenWrong || isInspected) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    if (isAnswered) {
                        Text(
                            text = if (isInspected) "收起" else "看词条",
                            color = if (isInspected) palette.gold else palette.inkMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (isInspected) {
                    val keyLabel = optionKeys.getOrElse(idx) { "${idx + 1}" }
                    val item = choice.wordItem
                    val tagText = when {
                        choice.isNoneOption -> "原词真义 · 选项 $keyLabel"
                        choice.isCorrect -> "正确词条 · 选项 $keyLabel"
                        else -> "干扰词条 · 选项 $keyLabel"
                    }
                    if (item != null) {
                        RealWordInspectCard(
                            item = item,
                            badgeLabel = tagText,
                            badgeSoft = if (choice.isCorrect) palette.greenSoft else palette.subtle,
                            badgeBorder = if (choice.isCorrect) palette.greenBorder else palette.border,
                            badgeFg = if (choice.isCorrect) palette.green else palette.inkSec,
                            isSpeaking = playingWordId == item.id,
                            onSpeak = onSpeak,
                            palette = palette,
                            compareWithWord = if (!choice.isCorrect && !choice.isNoneOption) compareTargetWord else null,
                            onInspectDictionary = onInspectDictionary
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.subtle)
                                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = "内置短语干扰项：${choice.text}",
                                color = palette.inkSec,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        if (!isAnswered && onDontKnowClick != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.redSoft)
                    .border(1.dp, palette.redBorder, RoundedCornerShape(10.dp))
                    .clickable { onDontKnowClick() }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(palette.red),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "?",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Text(
                    text = "不认识 / 不知道（不蒙，直接看正解）",
                    color = palette.red,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * 计算形近词差异下标（前后缀优先对齐 + 中间段 LCS 精确对齐）
 * 仅当两词确属形近词（lcsLen >= 2 且相似度 >= 0.45）时返回差异下标，避免无关干扰词整词变红。
 */
private fun computeConfusableDiffIndices(word: String, referenceWord: String): Set<Int> {
    val a = word.trim()
    val b = referenceWord.trim()
    if (a.isEmpty() || b.isEmpty() || a.equals(b, ignoreCase = true)) return emptySet()

    val aLow = a.lowercase(Locale.US)
    val bLow = b.lowercase(Locale.US)
    val n = aLow.length
    val m = bLow.length

    var prefix = 0
    while (prefix < n && prefix < m && aLow[prefix] == bLow[prefix]) {
        prefix++
    }
    var suffix = 0
    while (suffix < (n - prefix) && suffix < (m - prefix) &&
        aLow[n - 1 - suffix] == bLow[m - 1 - suffix]
    ) {
        suffix++
    }

    val midA = aLow.substring(prefix, n - suffix)
    val midB = bLow.substring(prefix, m - suffix)
    val ma = midA.length
    val mb = midB.length

    val dp = Array(ma + 1) { IntArray(mb + 1) }
    for (i in ma - 1 downTo 0) {
        for (j in mb - 1 downTo 0) {
            dp[i][j] = if (midA[i] == midB[j]) {
                dp[i + 1][j + 1] + 1
            } else {
                maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }
    }

    val totalLcs = prefix + suffix + dp[0][0]
    val maxLen = maxOf(n, m)
    val similarity = totalLcs.toFloat() / maxLen.toFloat()
    if (totalLcs < 2 || similarity < 0.45f) return emptySet()

    val matchedInMidA = BooleanArray(ma)
    var i = 0
    var j = 0
    while (i < ma && j < mb) {
        when {
            midA[i] == midB[j] -> {
                matchedInMidA[i] = true
                i++
                j++
            }
            dp[i + 1][j] >= dp[i][j + 1] -> i++
            else -> j++
        }
    }

    val diffIndices = hashSetOf<Int>()
    for (k in 0 until ma) {
        if (!matchedInMidA[k]) {
            diffIndices.add(prefix + k)
        }
    }
    return diffIndices
}

/**
 * 构建形近差异高亮文本：相同字母保持清晰常规粗细，差异字母加粗(ExtraBold)+加红+浅红底块
 */
private fun buildConfusableHighlightedWord(
    word: String,
    referenceWord: String?,
    baseColor: Color,
    diffColor: Color,
    diffBgColor: Color,
    normalWeight: FontWeight = FontWeight.SemiBold
): Pair<AnnotatedString, Boolean> {
    val ref = referenceWord?.trim().orEmpty()
    val diffIndices = if (ref.isNotEmpty()) computeConfusableDiffIndices(word, ref) else emptySet()
    if (diffIndices.isEmpty()) {
        return AnnotatedString(word) to false
    }
    val annotated = buildAnnotatedString {
        word.forEachIndexed { idx, ch ->
            if (idx in diffIndices) {
                withStyle(
                    SpanStyle(
                        color = diffColor,
                        fontWeight = FontWeight.ExtraBold,
                        background = diffBgColor
                    )
                ) {
                    append(ch)
                }
            } else {
                withStyle(
                    SpanStyle(
                        color = baseColor,
                        fontWeight = normalWeight
                    )
                ) {
                    append(ch)
                }
            }
        }
    }
    return annotated to true
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RealWordInspectCard(
    item: WordItem,
    badgeLabel: String,
    badgeSoft: Color,
    badgeBorder: Color,
    badgeFg: Color,
    isSpeaking: Boolean,
    onSpeak: (WordItem) -> Unit,
    palette: ReadingHubPalette,
    compareWithWord: String? = null,
    onInspectDictionary: ((String) -> Unit)? = null
) {
    val norm = remember(item.id, item.meaning, item.pos) {
        DatabasePosNormalizer.normalizeWordItem(item, dbLookupFallback = false)
    }
    val posText = norm.pos.ifBlank { item.pos.ifBlank { item.partOfSpeech } }.trim()
    val cnText = norm.meaning.ifBlank { item.meaning }.trim()
    val cardScope = rememberCoroutineScope()
    var cardWordPeek by remember(item.id) { mutableStateOf<QuickWordPeekResult?>(null) }
    var cardWordPeekTick by remember(item.id) { mutableLongStateOf(0L) }
    val isPhraseCard = item.word.trim().contains(" ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = { onSpeak(item) },
                onDoubleClick = onInspectDictionary?.let { openDict ->
                    {
                        val clean = item.word.trim()
                        if (clean.isNotEmpty()) openDict(clean)
                    }
                }
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            val baseWordColor = if (isSpeaking) palette.gold else palette.ink
            val (highlightedWord, hasConfusableDiff) = remember(
                item.word,
                compareWithWord,
                baseWordColor,
                palette.red,
                palette.redSoft
            ) {
                buildConfusableHighlightedWord(
                    word = item.word,
                    referenceWord = compareWithWord,
                    baseColor = baseWordColor,
                    diffColor = palette.red,
                    diffBgColor = palette.redSoft,
                    normalWeight = FontWeight.SemiBold
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HubSmallTag(text = badgeLabel, bg = badgeSoft, border = badgeBorder, fg = badgeFg)
                if (hasConfusableDiff) {
                    HubSmallTag(
                        text = "形近差异",
                        bg = palette.redSoft,
                        border = palette.redBorder,
                        fg = palette.red
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isPhraseCard && !hasConfusableDiff) {
                    PhraseInteractiveWordFlow(
                        phrase = item.word.trim(),
                        textColor = baseWordColor,
                        fontSize = 16.5.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        activePeekWordLower = cardWordPeek?.displayWord?.lowercase(Locale.US),
                        highlightBg = palette.goldSoft,
                        highlightTextColor = palette.gold,
                        wordSpacing = 5.dp,
                        lineSpacing = 2.dp,
                        onTokenClick = { onSpeak(item) },
                        onTokenLongPress = { token ->
                            if (token.lookupWord.isNotBlank()) {
                                cardScope.launch {
                                    cardWordPeek = WordFamilyAndConfusableEngine.quickLookupWordPeek(token.lookupWord)
                                    cardWordPeekTick += 1L
                                }
                            }
                        },
                        onTokenDoubleClick = onInspectDictionary?.let { openDict ->
                            { token ->
                                cardWordPeek = null
                                val clean = token.lookupWord.ifBlank { item.word.trim() }
                                if (clean.isNotEmpty()) openDict(clean)
                            }
                        }
                    )
                } else {
                    Text(
                        text = highlightedWord,
                        color = baseWordColor,
                        fontSize = 16.5.sp,
                        fontWeight = if (hasConfusableDiff) FontWeight.SemiBold else FontWeight.Bold
                    )
                }
                if (item.phonetic.isNotBlank()) {
                    Text(
                        text = item.phonetic.trim(),
                        color = palette.inkMuted,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            if (isPhraseCard) {
                QuickWordPeekBubble(
                    peek = cardWordPeek,
                    peekTick = cardWordPeekTick,
                    onDismiss = { cardWordPeek = null },
                    onBubbleActionClick = {
                        val targetWord = cardWordPeek?.queryWord?.ifBlank { cardWordPeek?.displayWord.orEmpty() }.orEmpty()
                        cardWordPeek = null
                        val clean = targetWord.ifBlank { item.word.trim() }
                        if (clean.isNotEmpty()) onInspectDictionary?.invoke(clean)
                    }
                )
            }
            if (posText.isNotBlank() || cnText.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (posText.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(palette.subtle)
                                .border(1.dp, palette.border, RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = posText,
                                color = palette.inkSec,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Text(
                        text = cnText.ifBlank { "暂无中文释义" },
                        color = palette.inkSec,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (isSpeaking) palette.goldSoft else palette.pageBg)
                .border(1.dp, if (isSpeaking) palette.gold else palette.border, CircleShape)
                .clickable { onSpeak(item) },
            contentAlignment = Alignment.Center
        ) {
            if (isSpeaking) {
                HubAnimatedVoiceWave(color = palette.gold)
            } else {
                HubSpeakerIcon(color = palette.ink, size = 14.dp)
            }
        }
    }
}

@Composable
private fun PrevWordChip(
    enabled: Boolean,
    onClick: () -> Unit,
    palette: ReadingHubPalette
) {
    Box(
        modifier = Modifier
            .height(26.dp)
            .alpha(if (enabled) 1f else 0.36f)
            .clip(CircleShape)
            .background(palette.surface)
            .border(1.dp, palette.border, CircleShape)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "‹ 上一词",
            color = palette.ink,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun OverviewMetricPill(
    label: String,
    value: Int,
    valueColor: Color,
    palette: ReadingHubPalette,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.pageBg)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(text = label, color = palette.inkSec, fontSize = 11.sp, maxLines = 1)
        Text(
            text = "$value 词",
            color = valueColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

// ============================================================================
// 子页 5：R 轨数据明细页（今日已阅 / 24h 冷冻 / 已标熟 (R)）
// ============================================================================

@Composable
private fun ReadingProgressDetailPage(
    initialTab: Int,
    todayWords: List<WordItem>,
    frozenWords: List<WordItem>,
    masteredWords: List<WordItem>,
    nowMs: Long,
    playingWordId: String?,
    palette: ReadingHubPalette,
    onSpeak: (WordItem) -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    val activeList = when (selectedTab) {
        0 -> todayWords.sortedByDescending { it.lastStudiedTime }
        1 -> frozenWords.sortedBy { it.unlockAt }
        else -> masteredWords.sortedByDescending { it.lastStudiedTime }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubPageHeader(
            title = "R 轨数据概览",
            rightBadge = "${activeList.size} 词",
            rightBadgePalette = palette.subtle to palette.inkSec,
            rightBadgeBorder = palette.border,
            palette = palette,
            onBack = onBack
        )

        // 三段切换胶囊
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .height(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.subtle)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            listOf(
                Triple(0, "今日已阅", todayWords.size),
                Triple(1, "待 4:00 解锁", frozenWords.size),
                Triple(2, "已标熟 (R)", masteredWords.size)
            ).forEach { (idx, label, cnt) ->
                val selected = selectedTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) palette.surface else Color.Transparent)
                        .clickable { selectedTab = idx },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$label ($cnt)",
                        color = if (selected) palette.ink else palette.inkSec,
                        fontSize = 11.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1
                    )
                }
            }
        }

        if (activeList.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when (selectedTab) {
                        0 -> "今日暂未练习 R 轨词汇"
                        1 -> "当前没有等待凌晨 4:00 解锁的词汇"
                        else -> "暂无已标熟的 R 轨词汇"
                    },
                    color = palette.inkMuted,
                    fontSize = 13.5.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items = activeList, key = { it.id }) { item ->
                    val isSpeaking = playingWordId == item.id
                    val tagText = when {
                        item.studyStatus == 3 -> "已标熟"
                        item.stage1Done && item.stage2Done -> {
                            val effUnlock = DualTrackQuizEngine.effectiveUnlockAt(item)
                            val remain = DualTrackQuizEngine.formatRemainingUnlock(effUnlock, nowMs)
                            val dayTag = if (item.finalStreak >= 1) "D3" else "D2"
                            if (effUnlock > nowMs) "$dayTag · $remain" else "$dayTag 已解锁"
                        }
                        item.stage1Done -> "待汉译英"
                        else -> "待英译汉"
                    }
                    val isGreenTag = item.studyStatus == 3

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                            .clickable { onSpeak(item) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = item.word,
                                color = if (isSpeaking) palette.gold else palette.ink,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = DualTrackQuizEngine.formatDisplayMeaning(item),
                                color = palette.inkSec,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        HubSmallTag(
                            text = tagText,
                            bg = if (isGreenTag) palette.greenSoft else palette.subtle,
                            border = if (isGreenTag) palette.greenBorder else palette.border,
                            fg = if (isGreenTag) palette.green else palette.inkSec
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// 通用纯平组件与 Canvas 矢量图标
// ============================================================================

@Composable
private fun SubPageHeader(
    title: String,
    rightBadge: String?,
    rightBadgePalette: Pair<Color, Color>,
    rightBadgeBorder: Color,
    showPrevChip: Boolean = false,
    prevChipEnabled: Boolean = false,
    onPrevClick: () -> Unit = {},
    palette: ReadingHubPalette,
    onBack: () -> Unit
) {
    val isFocusLocking by FocusLockManager.isLockingFlow.collectAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            SubPageBackBtn(palette = palette, onClick = onBack)
            Text(
                text = title,
                color = palette.ink,
                fontSize = 16.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isFocusLocking) {
                HubSmallTag(
                    text = "锁机中",
                    bg = palette.greenSoft,
                    border = palette.greenBorder,
                    fg = palette.green
                )
            }
            if (showPrevChip) {
                PrevWordChip(
                    enabled = prevChipEnabled,
                    onClick = onPrevClick,
                    palette = palette
                )
            }
            if (rightBadge != null) {
                HubSmallTag(
                    text = rightBadge,
                    bg = rightBadgePalette.first,
                    border = rightBadgeBorder,
                    fg = rightBadgePalette.second
                )
            }
        }
    }
}

@Composable
private fun SubPageBackBtn(
    palette: ReadingHubPalette,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(palette.surface)
            .border(1.dp, palette.border, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(14.dp)) {
            val w = size.width
            val h = size.height
            val p = Path().apply {
                moveTo(w * 0.65f, h * 0.18f)
                lineTo(w * 0.30f, h * 0.50f)
                lineTo(w * 0.65f, h * 0.82f)
            }
            drawPath(
                path = p,
                color = palette.ink,
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
private fun CompletionFlatState(
    badgeText: String,
    badgeBg: Color,
    badgeBorder: Color,
    badgeFg: Color,
    title: String,
    subtitle: String,
    primaryButtonText: String?,
    primaryButtonIsGreen: Boolean,
    onPrimaryClick: () -> Unit,
    secondaryButtonText: String,
    onSecondaryClick: () -> Unit,
    palette: ReadingHubPalette
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.Start
        ) {
            HubSmallTag(text = badgeText, bg = badgeBg, border = badgeBorder, fg = badgeFg)
            Text(
                text = title,
                color = palette.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = palette.inkSec,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            if (primaryButtonText != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(if (primaryButtonIsGreen) palette.green else palette.gold)
                        .clickable { onPrimaryClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = primaryButtonText,
                        color = if (primaryButtonIsGreen) palette.greenInk else palette.goldInk,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(CircleShape)
                    .background(palette.pageBg)
                    .border(1.dp, palette.border, CircleShape)
                    .clickable { onSecondaryClick() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = secondaryButtonText,
                    color = palette.ink,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun FlatProgressBar(
    progress: Float,
    trackColor: Color,
    fillColor: Color
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape)
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(CircleShape)
                .background(fillColor)
        )
    }
}

@Composable
private fun FlatGoldToggleSwitch(
    checked: Boolean,
    palette: ReadingHubPalette,
    onCheckedChange: (Boolean) -> Unit
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.gold else palette.switchOff,
        animationSpec = tween(160),
        label = "switch_track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "switch_thumb"
    )
    Box(
        modifier = Modifier
            .width(42.dp)
            .height(24.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset, y = 2.dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
private fun HubBookVector(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(w * 0.27f, h * 0.08f)
            lineTo(w * 0.83f, h * 0.08f)
            lineTo(w * 0.83f, h * 0.92f)
            lineTo(w * 0.27f, h * 0.92f)
            cubicTo(w * 0.17f, h * 0.92f, w * 0.17f, h * 0.81f, w * 0.17f, h * 0.81f)
            lineTo(w * 0.17f, h * 0.19f)
            cubicTo(w * 0.17f, h * 0.19f, w * 0.17f, h * 0.08f, w * 0.27f, h * 0.08f)
            moveTo(w * 0.17f, h * 0.81f)
            cubicTo(w * 0.17f, h * 0.71f, w * 0.27f, h * 0.71f, w * 0.27f, h * 0.71f)
            lineTo(w * 0.83f, h * 0.71f)
        }
        drawPath(path, color = color, style = stroke)
        drawLine(color, Offset(w * 0.37f, h * 0.29f), Offset(w * 0.63f, h * 0.29f), strokeWidth = 1.7.dp.toPx(), cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.37f, h * 0.46f), Offset(w * 0.54f, h * 0.46f), strokeWidth = 1.7.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
private fun HubPlayTriangleIcon(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.29f, h * 0.17f)
            lineTo(w * 0.83f, h * 0.50f)
            lineTo(w * 0.29f, h * 0.83f)
            close()
        }
        drawPath(path = path, color = color)
    }
}

@Composable
private fun HubChevronRightIcon(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.36f, h * 0.22f)
            lineTo(w * 0.66f, h * 0.50f)
            lineTo(w * 0.36f, h * 0.78f)
        }
        drawPath(p, color = color, style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun HubOpenBookIcon(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            moveTo(w * 0.08f, h * 0.13f)
            lineTo(w * 0.33f, h * 0.13f)
            cubicTo(w * 0.44f, h * 0.13f, w * 0.50f, h * 0.20f, w * 0.50f, h * 0.29f)
            lineTo(w * 0.50f, h * 0.88f)
            cubicTo(w * 0.50f, h * 0.80f, w * 0.44f, h * 0.75f, w * 0.37f, h * 0.75f)
            lineTo(w * 0.08f, h * 0.75f)
            close()
            moveTo(w * 0.92f, h * 0.13f)
            lineTo(w * 0.67f, h * 0.13f)
            cubicTo(w * 0.56f, h * 0.13f, w * 0.50f, h * 0.20f, w * 0.50f, h * 0.29f)
            lineTo(w * 0.50f, h * 0.88f)
            cubicTo(w * 0.50f, h * 0.80f, w * 0.56f, h * 0.75f, w * 0.63f, h * 0.75f)
            lineTo(w * 0.92f, h * 0.75f)
            close()
        }
        drawPath(p, color = color, style = stroke)
    }
}

@Composable
private fun HubShuffleIcon(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            moveTo(w * 0.17f, h * 0.83f)
            lineTo(w * 0.87f, h * 0.13f)
            moveTo(w * 0.67f, h * 0.13f)
            lineTo(w * 0.87f, h * 0.13f)
            lineTo(w * 0.87f, h * 0.33f)

            moveTo(w * 0.17f, h * 0.17f)
            lineTo(w * 0.38f, h * 0.38f)

            moveTo(w * 0.62f, h * 0.62f)
            lineTo(w * 0.87f, h * 0.87f)
            moveTo(w * 0.87f, h * 0.67f)
            lineTo(w * 0.87f, h * 0.87f)
            lineTo(w * 0.67f, h * 0.87f)
        }
        drawPath(p, color = color, style = stroke)
    }
}

@Composable
private fun HubShieldCheckIcon(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            moveTo(w * 0.50f, h * 0.92f)
            cubicTo(w * 0.83f, h * 0.75f, w * 0.83f, h * 0.50f, w * 0.83f, h * 0.21f)
            lineTo(w * 0.50f, h * 0.08f)
            lineTo(w * 0.17f, h * 0.21f)
            lineTo(w * 0.17f, h * 0.50f)
            cubicTo(w * 0.17f, h * 0.75f, w * 0.50f, h * 0.92f, w * 0.50f, h * 0.92f)
            moveTo(w * 0.37f, h * 0.50f)
            lineTo(w * 0.46f, h * 0.59f)
            lineTo(w * 0.64f, h * 0.41f)
        }
        drawPath(p, color = color, style = stroke)
    }
}

@Composable
private fun HubRetryCycleIcon(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawArc(
            color = color,
            startAngle = -140f,
            sweepAngle = 285f,
            useCenter = false,
            topLeft = Offset(w * 0.14f, h * 0.14f),
            size = Size(w * 0.72f, h * 0.72f),
            style = stroke
        )
        val arrow = Path().apply {
            moveTo(w * 0.14f, h * 0.18f)
            lineTo(w * 0.14f, h * 0.40f)
            lineTo(w * 0.36f, h * 0.40f)
        }
        drawPath(arrow, color = color, style = stroke)
    }
}

@Composable
private fun HubMiniThreeBars(color: Color) {
    Canvas(modifier = Modifier.width(20.dp).height(18.dp)) {
        val bw = 4.dp.toPx()
        val r = 1.5.dp.toPx()
        drawRoundRect(
            color = color.copy(alpha = 0.4f),
            topLeft = Offset(1.dp.toPx(), 10.dp.toPx()),
            size = Size(bw, 7.dp.toPx()),
            cornerRadius = CornerRadius(r, r)
        )
        drawRoundRect(
            color = color.copy(alpha = 0.7f),
            topLeft = Offset(8.dp.toPx(), 6.dp.toPx()),
            size = Size(bw, 11.dp.toPx()),
            cornerRadius = CornerRadius(r, r)
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(15.dp.toPx(), 2.dp.toPx()),
            size = Size(bw, 15.dp.toPx()),
            cornerRadius = CornerRadius(r, r)
        )
    }
}

@Composable
private fun HubSpeakerIcon(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            moveTo(w * 0.46f, h * 0.21f)
            lineTo(w * 0.25f, h * 0.38f)
            lineTo(w * 0.08f, h * 0.38f)
            lineTo(w * 0.08f, h * 0.62f)
            lineTo(w * 0.25f, h * 0.62f)
            lineTo(w * 0.46f, h * 0.79f)
            close()
        }
        drawPath(p, color = color, style = stroke)
        drawArc(
            color = color,
            startAngle = -45f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(w * 0.45f, h * 0.28f),
            size = Size(w * 0.36f, h * 0.44f),
            style = stroke
        )
    }
}

@Composable
private fun HubAnimatedVoiceWave(color: Color) {
    val transition = rememberInfiniteTransition(label = "hub_wave")
    val h1 by transition.animateFloat(
        initialValue = 0.32f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "h1"
    )
    val h2 by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "h2"
    )
    val h3 by transition.animateFloat(
        initialValue = 0.48f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "h3"
    )
    Row(
        modifier = Modifier.height(12.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(modifier = Modifier.width(2.dp).height((12 * h1).dp).clip(CircleShape).background(color))
        Box(modifier = Modifier.width(2.dp).height((12 * h2).dp).clip(CircleShape).background(color))
        Box(modifier = Modifier.width(2.dp).height((12 * h3).dp).clip(CircleShape).background(color))
    }
}
