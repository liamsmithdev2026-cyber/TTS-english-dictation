package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.engine.DictionaryAudioFallback
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine
import com.k2fsa.sherpa.onnx.dictation.engine.QuickWordPeekResult
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.WordFamilyAndConfusableEngine
import com.k2fsa.sherpa.onnx.dictation.ui.components.PhraseInteractiveWordFlow
import com.k2fsa.sherpa.onnx.dictation.ui.components.QuickWordPeekBubble
import com.k2fsa.sherpa.onnx.dictation.model.ChapterInfo
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.DisplaySettingsRepository
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.WordListFilterState
import com.k2fsa.sherpa.onnx.dictation.model.WordListFilterStateStore
import com.k2fsa.sherpa.onnx.dictation.model.WordSortOrder
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.parser.ExportFileNameGenerator
import android.graphics.Bitmap
import com.k2fsa.sherpa.onnx.dictation.repository.ReadingMistakeRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordVisualRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.SharedVisualZoomDialog
import com.k2fsa.sherpa.onnx.dictation.ui.components.SwipeableWordVisualRow
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 在学词书详情页 — 「06 · 极简纯词典」+ 48 单元轻量锚定浮层
 * 零阴影、零渐变、零原生 Emoji，支持双模式精密色值、2点连选区间、纯英文听写配置与一键导出。
 */
private data class WordListPalette(
    val isDark: Boolean,
    val appBg: Color,
    val surface: Color,
    val surfaceSec: Color,
    val border: Color,
    val popoverBorder: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val gold: Color,
    val goldTint: Color,
    val goldBorder: Color,
    val errFg: Color,
    val errBg: Color,
    val errBorder: Color,
    val sage: Color,
    val pillActiveBg: Color,
    val pillActiveInk: Color,
    val primaryBtnBg: Color,
    val primaryBtnInk: Color
)

@Composable
private fun rememberWordListPalette(): WordListPalette {
    val isDark = LocalAppColors.current.isDark
    return remember(isDark) {
        if (isDark) {
            WordListPalette(
                isDark = true,
                appBg = Color(0xFF121210),
                surface = Color(0xFF1A1917),
                surfaceSec = Color(0xFF24221F),
                border = Color(0xFF2D2B27),
                popoverBorder = Color(0xFF38352F),
                inkPrimary = Color(0xFFF2EFE9),
                inkSecondary = Color(0xFF9E9A92),
                inkMuted = Color(0xFF66625C),
                gold = Color(0xFFD4A045),
                goldTint = Color(0xFF2A2318),
                goldBorder = Color(0xFF4F3F23),
                errFg = Color(0xFFE06C5F),
                errBg = Color(0xFF2A1917),
                errBorder = Color(0xFF4D2824),
                sage = Color(0xFF6BB892),
                pillActiveBg = Color(0xFFF2EFE9),
                pillActiveInk = Color(0xFF121210),
                primaryBtnBg = Color(0xFFD4A045),
                primaryBtnInk = Color(0xFF121210)
            )
        } else {
            WordListPalette(
                isDark = false,
                appBg = Color(0xFFF7F5F0),
                surface = Color(0xFFFFFFFF),
                surfaceSec = Color(0xFFEFECE5),
                border = Color(0xFFE6E1D6),
                popoverBorder = Color(0xFFD8D2C5),
                inkPrimary = Color(0xFF161513),
                inkSecondary = Color(0xFF6E6A63),
                inkMuted = Color(0xFF9E9990),
                gold = Color(0xFFC89236),
                goldTint = Color(0xFFF7EFE1),
                goldBorder = Color(0xFFE3CCA3),
                errFg = Color(0xFFC44536),
                errBg = Color(0xFFFBEEEC),
                errBorder = Color(0xFFF0D1CD),
                sage = Color(0xFF2D6A4F),
                pillActiveBg = Color(0xFF161513),
                pillActiveInk = Color(0xFFF7F5F0),
                primaryBtnBg = Color(0xFF161513),
                primaryBtnInk = Color(0xFFF7F5F0)
            )
        }
    }
}

private enum class ActivePopover { UNIT, SORT }
private enum class UnitViewMode { MATRIX, LIST }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WordListScreen(
    wordbook: Wordbook,
    repository: WordbookRepository,
    onBack: () -> Unit,
    onStartDictationSession: (DictationConfig, List<WordItem>, Int, List<WordItem>, String) -> Unit,
    trackFilter: String? = null,
    onStartReadingQuiz: ((String, List<WordItem>) -> Unit)? = null,
    isReadingProxyMode: Boolean = false,
    onStartReadingProxyQuiz: ((String, List<WordItem>) -> Unit)? = null,
    proxyResumeSummary: String? = null,
    onResumeProxySession: (() -> Unit)? = null,
    onClearProxySession: (() -> Unit)? = null,
    onOpenWordDictionary: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = rememberWordListPalette()
    val density = LocalDensity.current

    val safeChapters = remember(wordbook.chapters) { wordbook.chapters }
    val safeWordbookTitle = wordbook.title.ifBlank { "在学词书" }
    val filterStateKey = remember(wordbook.id, trackFilter, isReadingProxyMode) {
        when {
            isReadingProxyMode -> "${wordbook.id}_READING_PROXY"
            trackFilter.isNullOrBlank() -> wordbook.id
            else -> "${wordbook.id}_$trackFilter"
        }
    }

    val savedFilterState = remember(filterStateKey) {
        WordListFilterStateStore.getFilterState(context, filterStateKey)
    }

    var allWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    // 阅读错题数据源与子视图状态（仅纯 R 轨「错误单词」标签使用）
    val allReadingMistakes by ReadingMistakeRepository.mistakesFlow.collectAsState()
    val globalDemotedWords by repository.globalDemotedWordsFlow.collectAsState()
    val demotedBucketPeaks by repository.demotedBucketPeaksFlow.collectAsState()
    val readingErrPalette = remember(palette.isDark) { readingErrorPalette(palette.isDark) }
    var mistakeSubTab by remember { mutableIntStateOf(0) } // 0: 今日错题, 1: 历史累计
    var mistakeStageFilter by remember { mutableStateOf(ReadingErrorFilterType.ALL) }

    // 筛选状态 (0 全部, 1 未学习, 2 复习中, 3 错误单词, 4 已标熟)
    var selectedStatusIndex by remember {
        mutableIntStateOf(savedFilterState.selectedStudyStatus.let { if (it in 0..4) it else 0 })
    }

    // 单元多选集合 + 清空态标识
    var selectedChapterIds by remember { mutableStateOf(savedFilterState.selectedChapterIds) }
    var isUnitsClearedEmpty by remember { mutableStateOf(false) }

    // 轻量锚定浮层控制
    var openPopover by remember { mutableStateOf<ActivePopover?>(null) }
    var unitViewMode by remember { mutableStateOf(UnitViewMode.MATRIX) }
    var unitSearchQuery by remember { mutableStateOf("") }
    var rangeMode by remember { mutableStateOf(false) }
    var rangeStartIndex by remember { mutableStateOf<Int?>(null) }

    // 排序模式
    var currentSortOrder by remember { mutableStateOf(savedFilterState.sortOrder) }
    var randomOrderSeed by remember { mutableIntStateOf(0) }

    // 锚点词 & 定位高亮闪烁
    var selectedAnchorWordId by remember { mutableStateOf(savedFilterState.lastSelectedWordId) }
    var locateFlashWordId by remember { mutableStateOf<String?>(null) }

    // 底部弹窗
    var showDictationSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showClearResumeDialog by remember { mutableStateOf(false) }

    // 显示设置
    val hideGradingRecords by DisplaySettingsRepository.hideGradingRecords.collectAsState()
    val targetConsecutiveCorrect by DisplaySettingsRepository.targetConsecutiveCorrect.collectAsState()
    val effectiveTargetStreak = targetConsecutiveCorrect.coerceAtLeast(2)
    val rememberPosition by DisplaySettingsRepository.rememberLastWordPosition.collectAsState()
    val isMeaningVisible by DisplaySettingsRepository.isMeaningVisible.collectAsState()

    LaunchedEffect(Unit) {
        DisplaySettingsRepository.initialize(context)
    }

    // 纯净默写模式下的单行偷看词 ID 集合
    var peekedWordIds by remember(isMeaningVisible) { mutableStateOf(emptySet<String>()) }

    // 搜索状态
    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }

    // 列表滚动状态
    val lazyListState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (rememberPosition) savedFilterState.lastScrollIndex else 0,
        initialFirstVisibleItemScrollOffset = if (rememberPosition) savedFilterState.lastScrollOffset else 0
    )

    // 语音播放状态
    var playingWordId by remember { mutableStateOf<String?>(null) }
    var currentPlayJob by remember { mutableStateOf<Job?>(null) }

    // 长按操作菜单
    var activeActionWordItem by remember { mutableStateOf<WordItem?>(null) }

    // 视觉图解全库索引与单行左滑展开状态
    val visualVersion by WordVisualRepository.versionFlow.collectAsState()
    var availableVisualKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var expandedVisualWordId by remember { mutableStateOf<String?>(null) }
    var fullScreenVisualPreview by remember { mutableStateOf<Pair<Bitmap, String>?>(null) }

    LaunchedEffect(visualVersion) {
        availableVisualKeys = WordVisualRepository.getAllAvailableVisualKeys(context)
    }

    fun speakWordItem(wordItem: WordItem) {
        playingWordId = wordItem.id
        currentPlayJob?.cancel()
        currentPlayJob = scope.launch(Dispatchers.IO) {
            try {
                val wText = wordItem.word.trim()
                if (wText.contains(" ")) {
                    SherpaTtsEngineManager.synthesizeAndPlayBlocking(wText)
                } else {
                    SherpaTtsEngineManager.speakWithFallback(context, wordItem.word)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                withContext(Dispatchers.Main) {
                    if (playingWordId == wordItem.id) {
                        playingWordId = null
                    }
                }
            }
        }
    }

    BackHandler {
        when {
            fullScreenVisualPreview != null -> fullScreenVisualPreview = null
            expandedVisualWordId != null -> expandedVisualWordId = null
            openPopover != null -> openPopover = null
            showDictationSheet -> showDictationSheet = false
            showExportSheet -> showExportSheet = false
            else -> onBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            currentPlayJob?.cancel()
            SherpaTtsEngineManager.stopPlayback()
        }
    }

    LaunchedEffect(locateFlashWordId) {
        if (locateFlashWordId != null) {
            delay(1100L)
            locateFlashWordId = null
        }
    }

    // 防抖保存滚动偏移与锚点
    LaunchedEffect(lazyListState, rememberPosition) {
        if (!rememberPosition) return@LaunchedEffect
        snapshotFlow { lazyListState.firstVisibleItemIndex to lazyListState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collectLatest { (idx, offset) ->
                delay(400L)
                withContext(Dispatchers.IO) {
                    WordListFilterStateStore.saveLastSelectedWord(
                        context = context,
                        wordbookId = filterStateKey,
                        wordId = selectedAnchorWordId,
                        scrollIndex = idx,
                        scrollOffset = offset
                    )
                }
            }
    }

    LaunchedEffect(selectedChapterIds, selectedStatusIndex, currentSortOrder, selectedAnchorWordId, filterStateKey) {
        WordListFilterStateStore.saveFilterState(
            context,
            filterStateKey,
            WordListFilterState(
                selectedChapterIds = selectedChapterIds,
                selectedStudyStatus = selectedStatusIndex,
                sortOrder = currentSortOrder,
                lastSelectedWordId = selectedAnchorWordId,
                lastScrollIndex = lazyListState.firstVisibleItemIndex,
                lastScrollOffset = lazyListState.firstVisibleItemScrollOffset
            )
        )
    }

    val isPureReadingWordbook = !isReadingProxyMode && trackFilter == DualTrackQuizEngine.TRACK_READ
    val includeGlobalDemoted = trackFilter != DualTrackQuizEngine.TRACK_WRITE
    var demoted0DisplayCount by remember { mutableIntStateOf(0) }
    var transfer0DisplayCount by remember { mutableIntStateOf(0) }
    var transfer0WordIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var seenActiveDemotedIds by remember(filterStateKey) { mutableStateOf<Set<String>>(emptySet()) }

    fun reloadWords() {
        scope.launch {
            isLoading = true
            val raw = repository.getWords(wordbook.id)
            val bookFiltered = if (trackFilter != null) {
                raw.filter { DualTrackQuizEngine.effectiveTrack(it) == trackFilter }
            } else {
                raw
            }
            if (includeGlobalDemoted) {
                val activeDemoted = repository.getGlobalDemotedWords().filter {
                    it.studyStatus != 3 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it)
                }
                val demotedKeys = activeDemoted.map { it.word.trim().lowercase(Locale.US) }.toSet()
                val demoted0Count = activeDemoted.count { it.chapterId == WordbookRepository.UNIT_ZERO_DEMOTED_ID }

                val remainingBook = bookFiltered.filterNot { it.word.trim().lowercase(Locale.US) in demotedKeys }
                val transferIds = HashSet<String>()
                val normalizedBookWords = remainingBook.map { w ->
                    if (WordbookRepository.isTransferUnitZeroChapter(w.chapterId, w.chapterName)) {
                        transferIds.add(w.id)
                        w.copy(
                            chapterId = WordbookRepository.UNIT_ZERO_DEMOTED_ID,
                            chapterName = WordbookRepository.UNIT_ZERO_DEMOTED_NAME
                        )
                    } else {
                        w
                    }
                }
                demoted0DisplayCount = demoted0Count
                transfer0DisplayCount = transferIds.size
                transfer0WordIds = transferIds
                allWords = activeDemoted + normalizedBookWords
            } else {
                demoted0DisplayCount = 0
                transfer0DisplayCount = 0
                transfer0WordIds = emptySet()
                allWords = bookFiltered
            }
            isLoading = false
        }
    }

    var hasScrolledToInitialAnchor by remember(filterStateKey) { mutableStateOf(false) }

    LaunchedEffect(wordbook.id, wordbook.chapters.size, wordbook.totalWords, trackFilter, isReadingProxyMode) {
        val latestState = WordListFilterStateStore.getFilterState(context, filterStateKey)
        selectedChapterIds = latestState.selectedChapterIds
        isUnitsClearedEmpty = false
        selectedStatusIndex = latestState.selectedStudyStatus.let { if (it in 0..4) it else 0 }
        if (rememberPosition && latestState.lastSelectedWordId != null) {
            selectedAnchorWordId = latestState.lastSelectedWordId
        }
        hasScrolledToInitialAnchor = false
        reloadWords()
    }

    // 全局打回池发生任何变动时立即刷新词表与单元列表
    LaunchedEffect(globalDemotedWords, includeGlobalDemoted) {
        if (includeGlobalDemoted && !isLoading) {
            reloadWords()
        }
    }

    fun isWordDoneForUnitBadge(w: WordItem): Boolean {
        if (w.studyStatus == 3) return true
        val isRead = DualTrackQuizEngine.effectiveTrack(w) == DualTrackQuizEngine.TRACK_READ
        return when {
            isPureReadingWordbook -> DualTrackQuizEngine.isInReadingDay2OrDay3(w)
            isReadingProxyMode -> if (isRead) {
                DualTrackQuizEngine.isInReadingDay2OrDay3(w)
            } else {
                DualTrackQuizEngine.isWriteReadyForFinalCheck(w, effectiveTargetStreak)
            }
            w.id in transfer0WordIds && isRead -> DualTrackQuizEngine.isInReadingDay2OrDay3(w)
            else -> false
        }
    }

    // 合并词书章节列表（视图层将全局打回桶0 与本词书转移第0单元合体为同一个 U00 · 第0单元）
    val mergedChapters = remember(
        safeChapters,
        allWords,
        trackFilter,
        includeGlobalDemoted,
        demoted0DisplayCount,
        transfer0DisplayCount,
        isPureReadingWordbook,
        isReadingProxyMode,
        effectiveTargetStreak
    ) {
        val result = mutableListOf<ChapterInfo>()
        val seenIds = mutableSetOf<String>()
        val seenNames = mutableSetOf<String>()
        val byId = allWords.groupBy { it.chapterId }
        val byName = allWords.groupBy { it.chapterName.trim() }

        for (ch in safeChapters) {
            val cid = ch.id.ifBlank { UUID.randomUUID().toString() }
            val cname = ch.name.ifBlank { "默认章节" }
            if (includeGlobalDemoted && WordbookRepository.isTransferUnitZeroChapter(cid, cname)) {
                continue
            }
            if (seenIds.add(cid)) {
                seenNames.add(cname.trim())
                val list = byId[cid].takeUnless { it.isNullOrEmpty() } ?: byName[cname.trim()].orEmpty()
                if (trackFilter != null && list.isEmpty()) continue
                result.add(
                    ch.copy(
                        id = cid,
                        name = cname,
                        wordCount = if (list.isNotEmpty()) list.size else ch.wordCount,
                        learnedCount = if (list.isNotEmpty()) list.count { isWordDoneForUnitBadge(it) } else ch.learnedCount
                    )
                )
            }
        }
        for (w in allWords) {
            val cid = w.chapterId.ifBlank { "ch_default" }
            val cname = if (includeGlobalDemoted && cid == WordbookRepository.UNIT_ZERO_DEMOTED_ID) {
                when {
                    demoted0DisplayCount > 0 && transfer0DisplayCount > 0 ->
                        "第0单元 · 打回${demoted0DisplayCount} + 转入${transfer0DisplayCount}"
                    demoted0DisplayCount > 0 -> WordbookRepository.UNIT_ZERO_DEMOTED_NAME
                    else -> WordbookRepository.UNIT_ZERO_TRANSFER_NAME
                }
            } else {
                w.chapterName.ifBlank { "默认章节" }
            }
            if (!seenIds.contains(cid) && (cid == WordbookRepository.UNIT_ZERO_DEMOTED_ID || !seenNames.contains(cname.trim()))) {
                seenIds.add(cid)
                seenNames.add(cname.trim())
                val list = byId[cid].takeUnless { it.isNullOrEmpty() } ?: byName[cname.trim()].orEmpty()
                result.add(
                    ChapterInfo(
                        id = cid,
                        name = cname,
                        wordCount = list.size,
                        learnedCount = list.count { isWordDoneForUnitBadge(it) }
                    )
                )
            }
        }
        val demotedOrdered = result
            .filter { WordbookRepository.isDemotedUnitId(it.id) || WordbookRepository.isTransferUnitZeroChapter(it.id, it.name) }
            .sortedByDescending { WordbookRepository.parseDemotedUnitIndex(it.id) ?: 0 }
        val normalOrdered = result.filterNot {
            WordbookRepository.isDemotedUnitId(it.id) || WordbookRepository.isTransferUnitZeroChapter(it.id, it.name)
        }
        demotedOrdered + normalOrdered
    }

    val selectedChapterNames = remember(selectedChapterIds, mergedChapters) {
        mergedChapters.filter { selectedChapterIds.contains(it.id) }.map { it.name.trim() }.toSet()
    }

    LaunchedEffect(allWords, mergedChapters, isLoading, includeGlobalDemoted) {
        if (!isLoading) {
            val activeDemotedIds = if (includeGlobalDemoted) {
                mergedChapters.filter { WordbookRepository.isDemotedUnitId(it.id) }.map { it.id }.toSet()
            } else {
                emptySet()
            }
            val newlyAppearedDemoted = activeDemotedIds - seenActiveDemotedIds
            seenActiveDemotedIds = activeDemotedIds

            if (selectedChapterIds.isNotEmpty()) {
                val validIds = mergedChapters.map { it.id }.toSet()
                // 自动剔除已清空并销毁的旧打回桶，并将新出现/跨书常驻的全局打回桶自动并入可见范围
                val prunedIds = selectedChapterIds.filter { it in validIds }.toSet()
                val mergedSelection = prunedIds + newlyAppearedDemoted
                if (mergedSelection != selectedChapterIds) {
                    selectedChapterIds = mergedSelection
                    return@LaunchedEffect
                }
                if (allWords.isNotEmpty()) {
                    val hasAnyMatch = allWords.any { w ->
                        selectedChapterIds.contains(w.chapterId) || selectedChapterNames.contains(w.chapterName.trim())
                    }
                    if (validIds.isNotEmpty() && (!selectedChapterIds.any { it in validIds } || !hasAnyMatch)) {
                        selectedChapterIds = emptySet()
                    }
                }
            }
        }
    }

    val originalIndexMap = remember(allWords) {
        allWords.mapIndexed { index, word -> word.id to index }.toMap()
    }

    // 章节进度统计（阅读轨/代刷下已移交第二天/第三天的 R 词也计入已完成，实现“该谁的事谁就管”）
    val chapterProgressMap = remember(
        allWords,
        mergedChapters,
        demotedBucketPeaks,
        demoted0DisplayCount,
        transfer0DisplayCount,
        transfer0WordIds,
        isPureReadingWordbook,
        isReadingProxyMode,
        effectiveTargetStreak
    ) {
        val groupedById = allWords.groupBy { it.chapterId }
        val groupedByName = allWords.groupBy { it.chapterName.trim() }
        mergedChapters.associate { ch ->
            val list = groupedById[ch.id].takeUnless { it.isNullOrEmpty() }
                ?: groupedByName[ch.name.trim()].orEmpty()
            val demotedIdx = if (includeGlobalDemoted) {
                WordbookRepository.parseDemotedUnitIndex(ch.id)
            } else {
                null
            }
            if (demotedIdx != null) {
                val activeCnt = if (demotedIdx == 0) demoted0DisplayCount else list.size
                val demotedPeak = if (activeCnt > 0) {
                    maxOf(demotedBucketPeaks[demotedIdx] ?: 0, activeCnt)
                } else {
                    0
                }
                val demotedDone = (demotedPeak - activeCnt).coerceAtLeast(0)
                if (demotedIdx == 0 && transfer0DisplayCount > 0) {
                    val transferDone = list.count { it.id in transfer0WordIds && isWordDoneForUnitBadge(it) }
                    ch.id to Pair(demotedDone + transferDone, demotedPeak + transfer0DisplayCount)
                } else {
                    ch.id to Pair(demotedDone, demotedPeak)
                }
            } else {
                val total = if (list.isNotEmpty()) list.size else ch.wordCount
                val done = if (list.isNotEmpty()) list.count { isWordDoneForUnitBadge(it) } else ch.learnedCount.coerceAtMost(total)
                ch.id to Pair(done, total)
            }
        }
    }

    val isUnitsFiltered = isUnitsClearedEmpty || selectedChapterIds.isNotEmpty()
    val effectiveSelectedChapterIds = remember(isUnitsClearedEmpty, selectedChapterIds, mergedChapters) {
        when {
            isUnitsClearedEmpty -> emptySet()
            selectedChapterIds.isEmpty() -> mergedChapters.map { it.id }.toSet()
            else -> selectedChapterIds
        }
    }

    // 先按单元与搜索关键词过滤 (用于状态栏各标签实时计数)
    val scopeWordsIgnoreStatus = remember(
        allWords,
        isUnitsClearedEmpty,
        selectedChapterIds,
        selectedChapterNames,
        searchQuery
    ) {
        if (isUnitsClearedEmpty) {
            emptyList()
        } else {
            val query = searchQuery.trim()
            allWords.filter { word ->
                val matchChapter = selectedChapterIds.isEmpty() ||
                    selectedChapterIds.contains(word.chapterId) ||
                    selectedChapterNames.contains(word.chapterName.trim())
                val matchSearch = query.isBlank() ||
                    word.word.contains(query, ignoreCase = true) ||
                    word.meaning.contains(query, ignoreCase = true)
                matchChapter && matchSearch
            }
        }
    }

    val isReadingMistakeTab = isPureReadingWordbook && selectedStatusIndex == 3

    fun isHandedOffReadingWord(w: WordItem): Boolean =
        DualTrackQuizEngine.effectiveTrack(w) == DualTrackQuizEngine.TRACK_READ &&
            DualTrackQuizEngine.isInReadingDay2OrDay3(w)

    fun isReadingDay2(w: WordItem): Boolean =
        DualTrackQuizEngine.isInReadingDay2OrDay3(w) && w.finalStreak == 0

    fun isReadingDay3(w: WordItem): Boolean =
        DualTrackQuizEngine.isInReadingDay2OrDay3(w) && w.finalStreak >= 1

    // 按词书 + 已选单元（不按搜索词提前截断，搜索交给 matches）派生阅读错题列表
    val bookScopedMistakes = remember(
        allReadingMistakes,
        wordbook.id,
        isPureReadingWordbook,
        isUnitsClearedEmpty,
        selectedChapterIds,
        selectedChapterNames,
        allWords
    ) {
        if (!isPureReadingWordbook || isUnitsClearedEmpty) {
            emptyList()
        } else {
            val globalMistakes = allReadingMistakes
            if (selectedChapterIds.isEmpty()) {
                globalMistakes
            } else {
                val scopedWords = allWords.filter { word ->
                    selectedChapterIds.contains(word.chapterId) ||
                        selectedChapterNames.contains(word.chapterName.trim())
                }
                val scopedWordIds = scopedWords.map { it.id }.toHashSet()
                val scopedWordTexts = scopedWords.map { it.word.trim().lowercase(Locale.US) }.toHashSet()
                globalMistakes.filter { rec ->
                    (rec.wordId.isNotBlank() && rec.wordId in scopedWordIds) ||
                        rec.word.trim().lowercase(Locale.US) in scopedWordTexts
                }
            }
        }
    }

    val mistakeTodayEntries = remember(bookScopedMistakes) {
        val seen = mutableSetOf<String>()
        bookScopedMistakes
            .filter { !it.resolved }
            .sortedByDescending { it.timestamp }
            .mapNotNull { rec ->
                val dedupKey = "${rec.word.trim().lowercase(Locale.US)}_${rec.stage}"
                if (seen.add(dedupKey)) {
                    ReadingMistakeEntryUi(key = "today_${rec.id}", record = rec, histCount = 1)
                } else {
                    null
                }
            }
    }

    val mistakeHistoryEntries = remember(bookScopedMistakes) {
        bookScopedMistakes
            .groupBy { it.word.trim().lowercase(Locale.US) }
            .values
            .mapNotNull { group ->
                val latest = group.maxByOrNull { it.timestamp } ?: return@mapNotNull null
                ReadingMistakeEntryUi(
                    key = "hist_${latest.word.trim().lowercase(Locale.US)}",
                    record = latest,
                    histCount = group.size
                )
            }
            .sortedWith(
                compareByDescending<ReadingMistakeEntryUi> { it.histCount }
                    .thenByDescending { it.record.timestamp }
            )
    }

    val mistakeTodayUniqueCount = remember(mistakeTodayEntries) {
        mistakeTodayEntries.map { it.record.word.trim().lowercase(Locale.US) }.distinct().size
    }

    val activeMistakeEntries = remember(
        mistakeSubTab,
        mistakeTodayEntries,
        mistakeHistoryEntries,
        mistakeStageFilter,
        searchQuery
    ) {
        val base = if (mistakeSubTab == 0) mistakeTodayEntries else mistakeHistoryEntries
        base.filter { it.record.matches(mistakeStageFilter, searchQuery) }
    }

    val activeMistakePracticeWords = remember(activeMistakeEntries, allWords) {
        val byId = allWords.associateBy { it.id }
        val byWord = allWords.associateBy { it.word.trim().lowercase(Locale.US) }
        val seen = mutableSetOf<String>()
        activeMistakeEntries.mapNotNull { entry ->
            val rec = entry.record
            val wKey = rec.word.trim().lowercase(Locale.US)
            if (!seen.add(wKey)) return@mapNotNull null
            byId[rec.wordId] ?: byWord[wKey] ?: WordItem(
                id = rec.wordId.ifBlank { rec.id },
                word = rec.word,
                pos = rec.pos,
                partOfSpeech = rec.pos,
                meaning = rec.meaning,
                trackType = DualTrackQuizEngine.TRACK_READ
            )
        }
    }

    val mistakeExportTextPreview = remember(activeMistakeEntries) {
        activeMistakeEntries.mapIndexed { idx, entry ->
            val rec = entry.record
            val num = (idx + 1).toString().padStart(2, '0')
            val posPart = if (rec.pos.isNotBlank()) " [${rec.pos}]" else ""
            val cnPart = if (rec.meaning.isNotBlank()) " ${rec.meaning}" else ""
            val wrongPart = if (rec.isTimeout) "超时未选" else rec.wrongOptionText
            "$num. ${rec.word}$posPart$cnPart  |  $wrongPart (${rec.stageTagLabel()})"
        }.joinToString("\n")
    }

    val statusCounts = remember(scopeWordsIgnoreStatus, isPureReadingWordbook, isReadingProxyMode, mistakeTodayUniqueCount) {
        fun isActiveInBook(w: WordItem): Boolean =
            w.studyStatus != 3 &&
                (!(isPureReadingWordbook || isReadingProxyMode) || !isHandedOffReadingWord(w))

        listOf(
            scopeWordsIgnoreStatus.count { isActiveInBook(it) },
            if (isPureReadingWordbook) {
                scopeWordsIgnoreStatus.count { isReadingDay2(it) }
            } else {
                scopeWordsIgnoreStatus.count { it.studyStatus == 0 && (!isReadingProxyMode || !isHandedOffReadingWord(it)) }
            },
            if (isPureReadingWordbook) {
                scopeWordsIgnoreStatus.count { isReadingDay3(it) }
            } else {
                scopeWordsIgnoreStatus.count { (it.studyStatus == 1 || it.studyStatus == 2) && (!isReadingProxyMode || !isHandedOffReadingWord(it)) }
            },
            if (isPureReadingWordbook) {
                mistakeTodayUniqueCount
            } else {
                scopeWordsIgnoreStatus.count { w ->
                    val totalErr = (if (w.wordErrorCount > 0) w.wordErrorCount else w.errorCount) +
                        w.meaningErrorCount + w.posErrorCount
                    isActiveInBook(w) && totalErr > 0
                }
            },
            scopeWordsIgnoreStatus.count { it.studyStatus == 3 }
        )
    }

    // 再按学习状态与排序过滤出最终单词列表
    val filteredWords = remember(scopeWordsIgnoreStatus, selectedStatusIndex, currentSortOrder, randomOrderSeed, originalIndexMap, isPureReadingWordbook, isReadingProxyMode) {
        fun isActiveInBook(w: WordItem): Boolean =
            w.studyStatus != 3 &&
                (!(isPureReadingWordbook || isReadingProxyMode) || !isHandedOffReadingWord(w))

        val filtered = scopeWordsIgnoreStatus.filter { word ->
            when (selectedStatusIndex) {
                0 -> isActiveInBook(word)
                1 -> if (isPureReadingWordbook) isReadingDay2(word) else (word.studyStatus == 0 && (!isReadingProxyMode || !isHandedOffReadingWord(word)))
                2 -> if (isPureReadingWordbook) isReadingDay3(word) else ((word.studyStatus == 1 || word.studyStatus == 2) && (!isReadingProxyMode || !isHandedOffReadingWord(word)))
                3 -> {
                    val totalErr = (if (word.wordErrorCount > 0) word.wordErrorCount else word.errorCount) +
                        word.meaningErrorCount + word.posErrorCount
                    isActiveInBook(word) && totalErr > 0
                }
                4 -> word.studyStatus == 3
                else -> isActiveInBook(word)
            }
        }

        when (currentSortOrder) {
            WordSortOrder.BOOK_ORIGINAL -> {
                if (selectedStatusIndex == 3) {
                    filtered.sortedByDescending {
                        (if (it.wordErrorCount > 0) it.wordErrorCount else it.errorCount) +
                            it.meaningErrorCount + it.posErrorCount
                    }
                } else {
                    filtered.sortedBy { originalIndexMap[it.id] ?: 0 }
                }
            }
            WordSortOrder.ALPHA_ASC -> filtered.sortedBy { it.word.trim().lowercase() }
            WordSortOrder.ALPHA_DESC -> filtered.sortedByDescending { it.word.trim().lowercase() }
            WordSortOrder.RANDOM_SHUFFLE -> filtered.shuffled()
        }
    }

    // 自动滚动至上次锚点词
    LaunchedEffect(filteredWords.size, selectedAnchorWordId, rememberPosition) {
        if (!rememberPosition || selectedAnchorWordId == null || filteredWords.isEmpty()) return@LaunchedEffect
        if (!hasScrolledToInitialAnchor) {
            val targetIdx = filteredWords.indexOfFirst { it.id == selectedAnchorWordId }
            if (targetIdx >= 0) {
                lazyListState.scrollToItem((targetIdx - 2).coerceAtLeast(0))
                hasScrolledToInitialAnchor = true
            }
        }
    }

    var activePeekRowWordId by remember { mutableStateOf<String?>(null) }
    var activePeekResult by remember { mutableStateOf<QuickWordPeekResult?>(null) }
    var activePeekTick by remember { mutableStateOf(0L) }
    val allWordsByLower = remember(allWords) {
        allWords.associateBy { it.word.trim().lowercase(Locale.US) }
    }

    val isProxyQuizAction = isReadingProxyMode && onStartReadingProxyQuiz != null
    val isReadQuizAction = !isProxyQuizAction && trackFilter == DualTrackQuizEngine.TRACK_READ && onStartReadingQuiz != null
        val effectiveResumeSummary = remember(proxyResumeSummary, isReadQuizAction, isProxyQuizAction, allWords, effectiveTargetStreak) {
        if (!proxyResumeSummary.isNullOrBlank()) {
            proxyResumeSummary
        } else if (isProxyQuizAction) {
            val pendingW = DualTrackQuizEngine.getWriteProxyPendingStage2Words(allWords, effectiveTargetStreak).size
            if (pendingW > 0) "代刷待清汉译英 · 剩 $pendingW 词" else null
        } else if (isReadQuizAction) {
            val pendingStage2 = DualTrackQuizEngine.getStep2ReadingWords(allWords).size
            if (pendingStage2 > 0) "上次阅读未完 · 汉译英 剩 $pendingStage2 词" else null
        } else {
            null
        }
    }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                try {
                    val content = if (isReadingMistakeTab) mistakeExportTextPreview else buildExportTxtContent(filteredWords)
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            BufferedWriter(OutputStreamWriter(os, StandardCharsets.UTF_8)).use { writer ->
                                writer.write(content)
                                writer.flush()
                            }
                        }
                    }
                    val toastMsg = if (isReadingMistakeTab) {
                        "已导出 ${activeMistakeEntries.size} 条阅读错题到 TXT"
                    } else {
                        "已导出 ${filteredWords.size} 词到 TXT"
                    }
                    Toast.makeText(context, toastMsg, Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    Toast.makeText(context, "导出失败: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.appBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // A. TOP NAVIGATION BAR (52.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlatCircleIconBtn(
                    palette = palette,
                    isActive = false,
                    onClick = onBack
                ) {
                    DictBackArrowIcon(color = palette.inkPrimary)
                }
                Text(
                    text = safeWordbookTitle,
                    color = palette.inkPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isReadingProxyMode) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.goldTint)
                            .border(1.dp, palette.goldBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "阅读代刷",
                            color = palette.gold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                } else if (trackFilter != null) {
                    val isReadTrackBadge = trackFilter == DualTrackQuizEngine.TRACK_READ
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isReadTrackBadge) Color(0xFFE8F3EE) else palette.goldTint)
                            .border(
                                1.dp,
                                if (isReadTrackBadge) Color(0xFF2D6A4F).copy(alpha = 0.25f) else palette.goldBorder,
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (isReadTrackBadge) "阅读轨" else "听写轨",
                            color = if (isReadTrackBadge) Color(0xFF2D6A4F) else palette.gold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FlatCircleIconBtn(
                    palette = palette,
                    isActive = isSearchActive,
                    onClick = {
                        isSearchActive = !isSearchActive
                        if (!isSearchActive && searchQuery.isNotBlank()) {
                            searchQuery = ""
                        }
                    }
                ) {
                    DictSearchIcon(color = if (isSearchActive) palette.gold else palette.inkPrimary, sizeDp = 15)
                }
                FlatCircleIconBtn(
                    palette = palette,
                    isActive = !isMeaningVisible,
                    onClick = {
                        val nextVisible = !isMeaningVisible
                        DisplaySettingsRepository.setMeaningVisible(context, nextVisible)
                        Toast.makeText(
                            context,
                            if (nextVisible) "已恢复显示词性与释义" else "纯净默写模式：点击单行可偷看释义",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) {
                    DictEyeIcon(
                        isHidden = !isMeaningVisible,
                        color = if (!isMeaningVisible) palette.gold else palette.inkPrimary
                    )
                }
            }
        }

        // INLINE SEARCH BAR
        AnimatedVisibility(visible = isSearchActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.surface)
                    .border(1.dp, if (searchQuery.isNotBlank()) palette.gold else palette.border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                DictSearchIcon(color = palette.inkMuted, sizeDp = 14)
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "搜索单词、短语或中文释义...",
                            color = palette.inkMuted,
                            fontSize = 13.sp
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.inkPrimary, fontSize = 13.sp),
                        cursorBrush = SolidColor(palette.gold),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clickable { searchQuery = "" },
                        contentAlignment = Alignment.Center
                    ) {
                        DictCloseIcon(color = palette.inkMuted, sizeDp = 11)
                    }
                }
            }
        }

        // B. STATUS FILTER STRIP (Compact 30.dp Pills with live counts)
        val statusLabels = if (isPureReadingWordbook) {
            listOf("全部", "第二天", "第三天", "错误单词", "已标熟")
        } else {
            listOf("全部", "未学习", "复习中", "错误单词", "已标熟")
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            statusLabels.forEachIndexed { idx, label ->
                val isSelected = selectedStatusIndex == idx
                Row(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isSelected) palette.pillActiveBg else palette.surfaceSec)
                        .border(
                            1.dp,
                            if (isSelected) palette.pillActiveBg else palette.border,
                            RoundedCornerShape(999.dp)
                        )
                        .clickable { selectedStatusIndex = idx }
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) palette.pillActiveInk else palette.inkSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                    Text(
                        text = "${statusCounts[idx]}",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (isSelected) palette.pillActiveInk.copy(alpha = 0.72f) else palette.inkSecondary.copy(alpha = 0.72f),
                        fontSize = 10.5.sp,
                        maxLines = 1
                    )
                }
            }
        }

        // C. 38.dp SWISS COMPACT CONTROL BAR + ANCHORED POPOVERS
        val totalChapters = mergedChapters.size
        val selectedCount = effectiveSelectedChapterIds.size
        val displayTriggerCount = if (isReadingMistakeTab) activeMistakeEntries.size else filteredWords.size
        val unitTriggerLabel = when {
            isUnitsClearedEmpty -> "已选 0 单元 · 0 词"
            selectedChapterIds.isNotEmpty() -> "已选 $selectedCount 单元 · $displayTriggerCount 词"
            else -> "全部单元 · $displayTriggerCount 词"
        }
        val sortShortLabel = when (currentSortOrder) {
            WordSortOrder.BOOK_ORIGINAL -> "1. 原书顺序"
            WordSortOrder.ALPHA_ASC -> "2. A→Z 正序"
            WordSortOrder.ALPHA_DESC -> "3. Z→A 倒序"
            WordSortOrder.RANDOM_SHUFFLE -> "4. 随机排序"
        }

        val popoverTopOffsetPx = with(density) { 36.dp.roundToPx() }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // 左侧：单元触发胶囊 + 24.dp × 重置键 + 锚定单元浮层
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box {
                    Row(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isUnitsFiltered) palette.goldTint else palette.surface)
                            .border(
                                1.dp,
                                when {
                                    openPopover == ActivePopover.UNIT -> palette.gold
                                    isUnitsFiltered -> palette.goldBorder
                                    else -> palette.border
                                },
                                RoundedCornerShape(999.dp)
                            )
                            .clickable {
                                openPopover = if (openPopover == ActivePopover.UNIT) null else ActivePopover.UNIT
                            }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        DictFilterLinesIcon(
                            color = if (isUnitsFiltered) palette.gold else palette.inkPrimary
                        )
                        Text(
                            text = unitTriggerLabel,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            color = if (isUnitsFiltered) palette.gold else palette.inkPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (isUnitsFiltered) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                        DictChevronDownIcon(
                            color = if (isUnitsFiltered) palette.gold else palette.inkPrimary
                        )
                    }

                    // 48-Unit Lightweight Anchored Popover (NO dark scrim!)
                    if (openPopover == ActivePopover.UNIT) {
                        Popup(
                            alignment = Alignment.TopStart,
                            offset = IntOffset(0, popoverTopOffsetPx),
                            onDismissRequest = { openPopover = null },
                            properties = PopupProperties(focusable = true)
                        ) {
                            UnitAnchoredPopover(
                                palette = palette,
                                chapters = mergedChapters,
                                effectiveSelectedIds = effectiveSelectedChapterIds,
                                chapterProgressMap = chapterProgressMap,
                                filteredWordsCount = filteredWords.size,
                                viewMode = unitViewMode,
                                unitSearch = unitSearchQuery,
                                rangeMode = rangeMode,
                                rangeStartIndex = rangeStartIndex,
                                onSwitchViewMode = { unitViewMode = it },
                                onUnitSearchChange = { unitSearchQuery = it },
                                onBatchAll = {
                                    rangeMode = false
                                    rangeStartIndex = null
                                    isUnitsClearedEmpty = false
                                    selectedChapterIds = emptySet()
                                },
                                onBatchUnfinished = {
                                    rangeMode = false
                                    rangeStartIndex = null
                                    val unfinished = mergedChapters.filter { ch ->
                                        val (done, total) = chapterProgressMap[ch.id] ?: (0 to 0)
                                        total == 0 || done < total
                                    }.map { it.id }.toSet()
                                    if (unfinished.isEmpty()) {
                                        isUnitsClearedEmpty = true
                                        selectedChapterIds = emptySet()
                                    } else if (unfinished.size >= mergedChapters.size) {
                                        isUnitsClearedEmpty = false
                                        selectedChapterIds = emptySet()
                                    } else {
                                        isUnitsClearedEmpty = false
                                        selectedChapterIds = unfinished
                                    }
                                },
                                onToggleRangeMode = {
                                    rangeMode = !rangeMode
                                    rangeStartIndex = null
                                },
                                onCancelRangeMode = {
                                    rangeMode = false
                                    rangeStartIndex = null
                                },
                                onBatchClear = {
                                    rangeMode = false
                                    rangeStartIndex = null
                                    isUnitsClearedEmpty = true
                                    selectedChapterIds = emptySet()
                                },
                                onTapUnit = { idx, ch ->
                                    if (rangeMode) {
                                        val start = rangeStartIndex
                                        if (start == null) {
                                            rangeStartIndex = idx
                                        } else {
                                            val lo = minOf(start, idx)
                                            val hi = maxOf(start, idx)
                                            val picked = mergedChapters.subList(lo, hi + 1).map { it.id }.toSet()
                                            if (picked.size >= mergedChapters.size) {
                                                isUnitsClearedEmpty = false
                                                selectedChapterIds = emptySet()
                                            } else {
                                                isUnitsClearedEmpty = false
                                                selectedChapterIds = picked
                                            }
                                            rangeMode = false
                                            rangeStartIndex = null
                                            val loCode = WordbookRepository.formatUnitCode(mergedChapters, lo)
                                            val hiCode = WordbookRepository.formatUnitCode(mergedChapters, hi)
                                            Toast.makeText(
                                                context,
                                                "已连选 $loCode – $hiCode（共 ${picked.size} 单元）",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    } else {
                                        val next = effectiveSelectedChapterIds.toMutableSet()
                                        if (ch.id in next) next.remove(ch.id) else next.add(ch.id)
                                        when {
                                            next.isEmpty() -> {
                                                isUnitsClearedEmpty = true
                                                selectedChapterIds = emptySet()
                                            }
                                            next.size >= mergedChapters.size -> {
                                                isUnitsClearedEmpty = false
                                                selectedChapterIds = emptySet()
                                            }
                                            else -> {
                                                isUnitsClearedEmpty = false
                                                selectedChapterIds = next
                                            }
                                        }
                                    }
                                },
                                onDone = { openPopover = null }
                            )
                        }
                    }
                }

                if (isUnitsFiltered) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(palette.surface)
                            .border(1.dp, palette.border, CircleShape)
                            .clickable {
                                isUnitsClearedEmpty = false
                                selectedChapterIds = emptySet()
                                rangeMode = false
                                rangeStartIndex = null
                                Toast.makeText(context, "已恢复全部 $totalChapters 个单元", Toast.LENGTH_SHORT).show()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        DictCloseIcon(color = palette.inkSecondary, sizeDp = 10)
                    }
                }
            }

            // 右侧：排序触发胶囊 + 锚定排序浮层
            Box {
                Row(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.surface)
                        .border(
                            1.dp,
                            if (openPopover == ActivePopover.SORT) palette.gold else palette.border,
                            RoundedCornerShape(999.dp)
                        )
                        .clickable {
                            openPopover = if (openPopover == ActivePopover.SORT) null else ActivePopover.SORT
                        }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = sortShortLabel,
                        color = palette.inkPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                    DictChevronDownIcon(color = palette.inkPrimary)
                }

                if (openPopover == ActivePopover.SORT) {
                    Popup(
                        alignment = Alignment.TopEnd,
                        offset = IntOffset(0, popoverTopOffsetPx),
                        onDismissRequest = { openPopover = null },
                        properties = PopupProperties(focusable = true)
                    ) {
                        SortAnchoredPopover(
                            palette = palette,
                            currentSortOrder = currentSortOrder,
                            onSelectSort = { order ->
                                if (order == WordSortOrder.RANDOM_SHUFFLE) {
                                    randomOrderSeed++
                                }
                                currentSortOrder = order
                                openPopover = null
                            }
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = palette.border)

        // D. WORD LIST AREA ("06 · 极简纯词典")
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.gold, strokeWidth = 2.dp)
                }
            } else if (isReadingMistakeTab) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(readingErrPalette.bg)
                ) {
                    // 今日错题 / 历史累计分段胶囊（复用 ReadingErrorNotebookScreen 样式）
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(readingErrPalette.elevated)
                                .border(1.dp, readingErrPalette.border, RoundedCornerShape(10.dp))
                                .padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ReadErrSegTab(
                                title = "今日错题",
                                countText = "($mistakeTodayUniqueCount)",
                                selected = mistakeSubTab == 0,
                                palette = readingErrPalette,
                                modifier = Modifier.weight(1f),
                                onClick = { mistakeSubTab = 0 }
                            )
                            ReadErrSegTab(
                                title = "历史累计",
                                countText = "(${mistakeHistoryEntries.size})",
                                selected = mistakeSubTab == 1,
                                palette = readingErrPalette,
                                modifier = Modifier.weight(1f),
                                onClick = { mistakeSubTab = 1 }
                            )
                        }
                    }

                    // 轻量阶段筛选胶囊（全部错题 / 英译汉 / 汉译英 / 阅读终检）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReadingErrorFilterType.entries.forEach { ft ->
                            val selected = mistakeStageFilter == ft
                            Box(
                                modifier = Modifier
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) readingErrPalette.primaryBg else readingErrPalette.surface)
                                    .border(
                                        1.dp,
                                        if (selected) readingErrPalette.primaryBg else readingErrPalette.border,
                                        RoundedCornerShape(999.dp)
                                    )
                                    .clickable { mistakeStageFilter = ft }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = ft.label,
                                    color = if (selected) readingErrPalette.primaryInk else readingErrPalette.inkSec,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    HorizontalDivider(thickness = 1.dp, color = readingErrPalette.border)

                    if (activeMistakeEntries.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "当前筛选条件下暂无阅读错题",
                                color = readingErrPalette.inkMuted,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "在英译汉、汉译英或阅读终检中答错/超时的 R 词会自动收录于此",
                                color = readingErrPalette.inkMuted,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(
                                items = activeMistakeEntries,
                                key = { it.key }
                            ) { entry ->
                                ReadingDashedTwoColCard(
                                    entry = entry,
                                    palette = readingErrPalette,
                                    showHistFreq = (mistakeSubTab == 1),
                                    isSpeaking = (playingWordId == entry.key),
                                    onSpeak = {
                                        playingWordId = entry.key
                                        currentPlayJob?.cancel()
                                        currentPlayJob = scope.launch(Dispatchers.IO) {
                                            try {
                                                SherpaTtsEngineManager.speakWithFallback(context, entry.record.word)
                                            } catch (e: Exception) {
                                                e.printStackTrace()
                                            } finally {
                                                withContext(Dispatchers.Main) {
                                                    if (playingWordId == entry.key) {
                                                        playingWordId = null
                                                    }
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            } else if (filteredWords.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "当前筛选条件下暂无单词",
                        color = palette.inkMuted,
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center
                    )
                    if (isUnitsFiltered || searchQuery.isNotBlank() || selectedStatusIndex != 0) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .height(32.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.goldTint)
                                .border(1.dp, palette.gold, RoundedCornerShape(999.dp))
                                .clickable {
                                    isUnitsClearedEmpty = false
                                    selectedChapterIds = emptySet()
                                    searchQuery = ""
                                    selectedStatusIndex = 0
                                    WordListFilterStateStore.clearFilter(context, filterStateKey)
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isUnitsFiltered) "恢复全部单元" else "清除筛选",
                                color = palette.gold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(
                        items = filteredWords,
                        key = { it.id },
                        contentType = { "dict_row" }
                    ) { wordItem ->
                        val wordHasVisual = wordItem.word.trim().lowercase(Locale.US) in availableVisualKeys
                        val isVisualExpanded = expandedVisualWordId == wordItem.id
                        SwipeableWordVisualRow(
                            wordItem = wordItem,
                            hasVisual = wordHasVisual,
                            isExpanded = isVisualExpanded,
                            isSelectedAnchor = selectedAnchorWordId == wordItem.id,
                            isDark = palette.isDark,
                            isPlaying = playingWordId == wordItem.id,
                            inkPrimary = palette.inkPrimary,
                            inkSecondary = palette.inkSecondary,
                            borderColor = palette.border,
                            goldColor = palette.gold,
                            onExpandedChange = { open ->
                                expandedVisualWordId = if (open) {
                                    wordItem.id
                                } else if (expandedVisualWordId == wordItem.id) {
                                    null
                                } else {
                                    expandedVisualWordId
                                }
                            },
                            onSpeakWord = {
                                selectedAnchorWordId = wordItem.id
                                speakWordItem(wordItem)
                            },
                            onPreviewFullScreen = { bmp, titleWord ->
                                fullScreenVisualPreview = bmp to titleWord
                            },
                            onOpenDetail = onOpenWordDictionary?.let { openDict ->
                                {
                                    expandedVisualWordId = null
                                    currentPlayJob?.cancel()
                                    SherpaTtsEngineManager.stopPlayback()
                                    playingWordId = null
                                    openDict(wordItem.word.trim())
                                }
                            }
                        ) {
                            MinimalDictionaryRow(
                                wordItem = wordItem,
                                palette = palette,
                                isMeaningVisible = isMeaningVisible,
                                isPeeked = wordItem.id in peekedWordIds,
                                hideGradingRecords = hideGradingRecords,
                                targetStreak = effectiveTargetStreak,
                                isPlaying = playingWordId == wordItem.id,
                                isSelectedAnchor = selectedAnchorWordId == wordItem.id,
                                isFlashingLocate = locateFlashWordId == wordItem.id,
                                onRowClick = {
                                    selectedAnchorWordId = wordItem.id
                                    if (rememberPosition) {
                                        WordListFilterStateStore.saveLastSelectedWord(
                                            context = context,
                                            wordbookId = filterStateKey,
                                            wordId = wordItem.id,
                                            scrollIndex = lazyListState.firstVisibleItemIndex,
                                            scrollOffset = lazyListState.firstVisibleItemScrollOffset
                                        )
                                    }
                                    if (!isMeaningVisible && wordItem.id !in peekedWordIds) {
                                        peekedWordIds = peekedWordIds + wordItem.id
                                        return@MinimalDictionaryRow
                                    }
                                    speakWordItem(wordItem)
                                },
                                onTogglePeek = {
                                    peekedWordIds = if (wordItem.id in peekedWordIds) {
                                        peekedWordIds - wordItem.id
                                    } else {
                                        peekedWordIds + wordItem.id
                                    }
                                },
                                onSpeakerClick = {
                                    selectedAnchorWordId = wordItem.id
                                    speakWordItem(wordItem)
                                },
                                onLongClick = { activeActionWordItem = wordItem },
                                onDoubleClick = onOpenWordDictionary?.let { openDict ->
                                    {
                                        expandedVisualWordId = null
                                        activePeekRowWordId = null
                                        activePeekResult = null
                                        currentPlayJob?.cancel()
                                        SherpaTtsEngineManager.stopPlayback()
                                        playingWordId = null
                                        openDict(wordItem.word.trim())
                                    }
                                },
                                activePhrasePeek = if (activePeekRowWordId == wordItem.id) activePeekResult else null,
                                activePhrasePeekTick = activePeekTick,
                                onPhraseWordLongPress = { tokenWord ->
                                    scope.launch {
                                        activePeekResult = WordFamilyAndConfusableEngine.quickLookupWordPeek(
                                            wordRaw = tokenWord,
                                            activeByLower = allWordsByLower
                                        )
                                        activePeekRowWordId = wordItem.id
                                        activePeekTick += 1L
                                    }
                                },
                                onPhraseWordDoubleClick = onOpenWordDictionary?.let { openDict ->
                                    { tokenWord ->
                                        expandedVisualWordId = null
                                        activePeekRowWordId = null
                                        activePeekResult = null
                                        currentPlayJob?.cancel()
                                        SherpaTtsEngineManager.stopPlayback()
                                        playingWordId = null
                                        openDict(tokenWord.trim())
                                    }
                                },
                                onDismissPhrasePeek = {
                                    if (activePeekRowWordId == wordItem.id) {
                                        activePeekRowWordId = null
                                        activePeekResult = null
                                    }
                                },
                                showAnchorStripe = false,
                                showDivider = false
                            )
                        }
                    }
                }
            }
        }

        // E. FIXED FLAT BOTTOM ACTION BAR (60.dp)
        if ((isProxyQuizAction || isReadQuizAction) && !effectiveResumeSummary.isNullOrBlank() && onResumeProxySession != null) {
            HorizontalDivider(thickness = 1.dp, color = palette.border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(palette.goldTint)
                    .combinedClickable(
                        onClick = {
                            openPopover = null
                            onResumeProxySession()
                        },
                        onLongClick = if (onClearProxySession != null) {
                            {
                                openPopover = null
                                showClearResumeDialog = true
                            }
                        } else null
                    )
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = effectiveResumeSummary,
                    color = palette.gold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                if (onClearProxySession != null) {
                    Text(
                        text = "清除",
                        color = palette.errFg,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .clickable {
                                openPopover = null
                                onClearProxySession()
                                reloadWords()
                                scope.launch {
                                    delay(250L)
                                    reloadWords()
                                }
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = "继续刷 ›",
                    color = palette.gold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        HorizontalDivider(thickness = 1.dp, color = palette.border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .background(palette.appBg)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 开始听写 / 开始英译汉 / 开始阅读代刷(跳过绿点，仅刷未满词) (Primary)
            Row(
                modifier = Modifier
                    .weight(if (isProxyQuizAction) 1f else 1.25f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.primaryBtnBg)
                    .border(1.dp, palette.primaryBtnBg, RoundedCornerShape(999.dp))
                    .clickable {
                        openPopover = null
                        val baseList = if (filteredWords.isNotEmpty()) filteredWords else allWords
                        when {
                            isProxyQuizAction -> {
                                fun filterNonGreen(source: List<WordItem>): List<WordItem> {
                                    val strict = source.filter { item ->
                                        if (item.studyStatus == 3) return@filter false
                                        if (DualTrackQuizEngine.effectiveTrack(item) == DualTrackQuizEngine.TRACK_READ) {
                                            !DualTrackQuizEngine.isInReadingDay2OrDay3(item) && !item.stage1Done
                                        } else {
                                            val streak = maxOf(item.seqCorrectStreak, item.consecutiveCorrectCount)
                                            val isGreenDot = streak >= effectiveTargetStreak
                                            !isGreenDot &&
                                                !DualTrackQuizEngine.isWriteReadyForFinalCheck(item, effectiveTargetStreak) &&
                                                !item.wProxyStage1Done
                                        }
                                    }
                                    if (strict.isNotEmpty()) return strict
                                    return source.filter { item ->
                                        if (item.studyStatus == 3) return@filter false
                                        if (DualTrackQuizEngine.effectiveTrack(item) == DualTrackQuizEngine.TRACK_READ) {
                                            !DualTrackQuizEngine.isInReadingDay2OrDay3(item)
                                        } else {
                                            val streak = maxOf(item.seqCorrectStreak, item.consecutiveCorrectCount)
                                            streak < effectiveTargetStreak &&
                                                !DualTrackQuizEngine.isWriteReadyForFinalCheck(item, effectiveTargetStreak)
                                        }
                                    }
                                }
                                val targetWords = filterNonGreen(baseList)
                                if (targetWords.isEmpty()) {
                                    val tip = if (!proxyResumeSummary.isNullOrBlank()) {
                                        "未满词均已过英译汉，可点上方「继续刷」或去词书主页「汉译英」清池"
                                    } else {
                                        "当前范围均已满绿点，可点右侧「开始全部阅读代刷」"
                                    }
                                    Toast.makeText(context, tip, Toast.LENGTH_SHORT).show()
                                } else {
                                    val selectedChapterTitle = if (selectedChapterIds.size == 1) {
                                        mergedChapters.firstOrNull { selectedChapterIds.contains(it.id) }?.name ?: "阅读代刷"
                                    } else {
                                        "阅读代刷 (${targetWords.size} 词)"
                                    }
                                    onStartReadingProxyQuiz(selectedChapterTitle, targetWords)
                                }
                            }
                            isReadQuizAction -> {
                                when {
                                    isReadingMistakeTab -> {
                                        if (activeMistakePracticeWords.isEmpty()) {
                                            Toast.makeText(context, "当前筛选条件下暂无可重刷的阅读错题", Toast.LENGTH_SHORT).show()
                                        } else {
                                            onStartReadingQuiz("错题专项重刷", activeMistakePracticeWords)
                                        }
                                    }
                                    selectedStatusIndex == 1 || selectedStatusIndex == 2 -> {
                                        val dayLabel = if (selectedStatusIndex == 1) "第二天" else "第三天"
                                        Toast.makeText(
                                            context,
                                            "当前为${dayLabel}终检词，请前往词书主页「${dayLabel}」进行考核",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    else -> {
                                        val activeSource = if (filteredWords.isNotEmpty()) {
                                            filteredWords
                                        } else {
                                            allWords.filter { !DualTrackQuizEngine.isInReadingDay2OrDay3(it) }
                                        }
                                        val unmastered = activeSource.filter { it.studyStatus != 3 }
                                        val targetWords = unmastered.filter { !it.stage1Done }.ifEmpty { unmastered }.ifEmpty { activeSource }
                                        if (targetWords.isEmpty()) {
                                            Toast.makeText(context, "当前列表暂无待学阅读单词（已过关词已移入第二天/第三天）", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val selectedChapterTitle = if (selectedChapterIds.size == 1) {
                                                mergedChapters.firstOrNull { selectedChapterIds.contains(it.id) }?.name ?: "阅读英译汉"
                                            } else {
                                                "阅读英译汉 (${targetWords.size} 词)"
                                            }
                                            onStartReadingQuiz(selectedChapterTitle, targetWords)
                                        }
                                    }
                                }
                            }
                            else -> {
                                if (baseList.isEmpty()) {
                                    Toast.makeText(context, "当前列表暂无单词可听写", Toast.LENGTH_SHORT).show()
                                } else {
                                    showDictationSheet = true
                                }
                            }
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                DictPlayTriangleIcon(color = palette.primaryBtnInk)
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = when {
                        isProxyQuizAction -> "开始阅读代刷"
                        isReadQuizAction && isReadingMistakeTab -> "专项重刷 (${activeMistakePracticeWords.size})"
                        isReadQuizAction -> "开始英译汉"
                        else -> "开始听写"
                    },
                    color = palette.primaryBtnInk,
                    fontSize = if (isProxyQuizAction) 12.5.sp else 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            // 开始全部阅读代刷(白底，含绿点词顺序全刷) / 导出 TXT (Secondary)
            Row(
                modifier = Modifier
                    .weight(if (isProxyQuizAction) 1.18f else 1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(999.dp))
                    .clickable {
                        openPopover = null
                        if (isProxyQuizAction) {
                            val rawBase = if (filteredWords.isNotEmpty()) filteredWords else allWords
                            val baseList = rawBase.filter { !isHandedOffReadingWord(it) }
                            val targetWords = baseList
                            if (targetWords.isEmpty()) {
                                Toast.makeText(context, "当前筛选范围内暂无词条", Toast.LENGTH_SHORT).show()
                            } else {
                                val selectedChapterTitle = if (selectedChapterIds.size == 1) {
                                    val chName = mergedChapters.firstOrNull { selectedChapterIds.contains(it.id) }?.name
                                    if (!chName.isNullOrBlank()) "全部代刷 · $chName" else "全部阅读代刷 (${targetWords.size} 词)"
                                } else {
                                    "全部阅读代刷 (${targetWords.size} 词)"
                                }
                                onStartReadingProxyQuiz(selectedChapterTitle, targetWords)
                            }
                        } else if (if (isReadingMistakeTab) activeMistakeEntries.isEmpty() else filteredWords.isEmpty()) {
                            Toast.makeText(
                                context,
                                if (isReadingMistakeTab) "当前列表没有阅读错题可导出" else "当前列表没有单词可导出",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            showExportSheet = true
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (isProxyQuizAction) {
                    DictPlayTriangleIcon(color = palette.inkPrimary)
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "开始全部阅读代刷",
                        color = palette.inkPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                } else {
                    DictDownloadIcon(color = palette.inkPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "导出 TXT",
                        color = palette.inkPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // 38.dp 圆形定位当前词按钮
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.surface)
                    .border(1.dp, palette.gold, CircleShape)
                    .clickable {
                        if (selectedAnchorWordId.isNullOrBlank()) {
                            Toast.makeText(context, "请先在列表中点击任意单词设置定位点", Toast.LENGTH_SHORT).show()
                        } else {
                            val targetIdx = filteredWords.indexOfFirst { it.id == selectedAnchorWordId }
                            if (targetIdx >= 0) {
                                locateFlashWordId = selectedAnchorWordId
                                scope.launch {
                                    lazyListState.animateScrollToItem((targetIdx - 2).coerceAtLeast(0))
                                }
                            } else {
                                Toast.makeText(context, "当前筛选条件不含已定位单词", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                DictCrosshairIcon(color = palette.gold)
            }
        }
    }

    // ==================== 长按词条操作弹窗 (纯扁平，无 Emoji) ====================
    val actionItem = activeActionWordItem
    if (actionItem != null) {
        AlertDialog(
            onDismissRequest = { activeActionWordItem = null },
            containerColor = palette.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(16.dp),
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = actionItem.word,
                        color = palette.inkPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    val p = actionItem.phonetic.trim()
                    if (p.isNotBlank()) {
                        Text(
                            text = "[$p]",
                            fontFamily = FontFamily.Monospace,
                            color = palette.inkMuted,
                            fontSize = 13.sp
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlatDialogActionBtn(
                        text = if (actionItem.studyStatus == 3) "取消标熟 (恢复学习)" else "标熟 (此词不再出现)",
                        palette = palette,
                        onClick = {
                            val target = actionItem
                            activeActionWordItem = null
                            val newStatus = if (target.studyStatus == 3) 1 else 3
                            allWords = allWords.map { if (it.id == target.id) it.copy(studyStatus = newStatus) else it }
                            scope.launch {
                                repository.updateWordStudyStatus(wordbook.id, target.id, newStatus)
                                reloadWords()
                                Toast.makeText(
                                    context,
                                    if (newStatus == 3) "已将 ${target.word} 标记为已标熟" else "已取消标熟: ${target.word}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                    FlatDialogActionBtn(
                        text = "联网查音并记录",
                        palette = palette,
                        onClick = {
                            val target = actionItem
                            activeActionWordItem = null
                            currentPlayJob?.cancel()
                            Toast.makeText(context, "正在联网查询发音: ${target.word}...", Toast.LENGTH_SHORT).show()
                            currentPlayJob = scope.launch(Dispatchers.IO) {
                                val isUk = SherpaTtsEngineManager.isUkAccent()
                                val res = DictionaryAudioFallback.fetchOnlinePronunciationAndRecord(context, target.word, isUk)
                                val resolvedPhone = if (isUk) {
                                    res.phoneticUk.ifBlank { res.phoneticUs }
                                } else {
                                    res.phoneticUs.ifBlank { res.phoneticUk }
                                }
                                if (resolvedPhone.isNotBlank()) {
                                    repository.updateWordPhonetic(wordbook.id, target.id, resolvedPhone)
                                    withContext(Dispatchers.Main) {
                                        allWords = allWords.map {
                                            if (it.id == target.id) it.copy(phonetic = resolvedPhone) else it
                                        }
                                    }
                                }
                                if (res.audioDownloaded) {
                                    withContext(Dispatchers.Main) {
                                        playingWordId = target.id
                                        val phoneTip = if (resolvedPhone.isNotBlank()) " [$resolvedPhone]" else ""
                                        Toast.makeText(context, "已联网记录真人发音: ${target.word}$phoneTip", Toast.LENGTH_SHORT).show()
                                    }
                                    DictionaryAudioFallback.playCachedAudioIfExists(context, target.word, isUk)
                                    withContext(Dispatchers.Main) {
                                        if (playingWordId == target.id) playingWordId = null
                                    }
                                } else {
                                    withContext(Dispatchers.Main) {
                                        val tip = res.errorMessage.ifBlank { "请检查网络后重试" }
                                        Toast.makeText(context, "联网查音失败: $tip", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                    )
                    if (actionItem.studyStatus != 3) {
                        val isReadTrack = actionItem.trackType.equals("READ", ignoreCase = true)
                        FlatDialogActionBtn(
                            text = if (isReadTrack) "切换为听写拼写轨 (W)" else "切换为阅读免手写轨 (R)",
                            palette = palette,
                            onClick = {
                                val target = actionItem
                                activeActionWordItem = null
                                val nextTrack = if (isReadTrack) "WRITE" else "READ"
                                scope.launch {
                                    val updated = repository.updateWordDualTrack(wordbook.id, target.id) { old ->
                                        if (nextTrack == DualTrackQuizEngine.TRACK_READ) {
                                            old.copy(
                                                trackType = nextTrack,
                                                studyStatus = if (old.studyStatus == 3) 3 else old.studyStatus.coerceIn(0, 1),
                                                isInFinalCheck = false,
                                                isInheritedMasteryCheck = false,
                                                wProxyStage1Done = false,
                                                stage1Done = false,
                                                stage2Done = false,
                                                finalStreak = 0,
                                                unlockAt = 0L
                                            )
                                        } else {
                                            old.copy(
                                                trackType = nextTrack,
                                                stage1Done = false,
                                                stage2Done = false,
                                                finalStreak = 0,
                                                unlockAt = 0L
                                            )
                                        }
                                    }
                                    if (updated.isNotEmpty()) {
                                        allWords = if (trackFilter != null) {
                                            updated.filter { DualTrackQuizEngine.effectiveTrack(it) == trackFilter }
                                        } else {
                                            updated
                                        }
                                    } else {
                                        reloadWords()
                                    }
                                    WordbookHubSnapshotCache.warmUp(context, repository)
                                    Toast.makeText(
                                        context,
                                        "已将 ${target.word} 切换为${if (nextTrack == "READ") "阅读轨 (R)" else "听写轨 (W)"}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )
                    }
                    FlatDialogActionBtn(
                        text = "复制单词",
                        palette = palette,
                        onClick = {
                            val target = actionItem
                            activeActionWordItem = null
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("word", target.word))
                            Toast.makeText(context, "已复制: ${target.word}", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { activeActionWordItem = null }) {
                    Text("关闭", color = palette.inkSecondary)
                }
            }
        )
    }

    if (showClearResumeDialog && onClearProxySession != null) {
        val modeName = if (isProxyQuizAction) "阅读代刷" else "阅读学习"
        AlertDialog(
            onDismissRequest = { showClearResumeDialog = false },
            containerColor = palette.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    text = "移除未完成的${modeName}？",
                    color = palette.inkPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "将清除当前「${effectiveResumeSummary.orEmpty()}」的续刷进度，方便你重新挑选单元或词数。已通关移交或已标熟的词条不会受影响。",
                        color = palette.inkSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.errBg)
                            .border(1.dp, palette.errBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                showClearResumeDialog = false
                                onClearProxySession()
                                reloadWords()
                                scope.launch {
                                    delay(250L)
                                    reloadWords()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Remove · 移除本次未完进度",
                            color = palette.errFg,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showClearResumeDialog = false }) {
                    Text("取消", color = palette.inkSecondary)
                }
            }
        )
    }

    val zoomTarget = fullScreenVisualPreview
    if (zoomTarget != null) {
        SharedVisualZoomDialog(
            bitmap = zoomTarget.first,
            word = zoomTarget.second,
            onDismiss = { fullScreenVisualPreview = null }
        )
    }

    // ==================== 1. 纯英文听写设置抽屉 (彻底删除「听释义」) ====================
    if (showDictationSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val savedCfg = remember { DisplaySettingsRepository.getDictationConfig(context) }
        var selectedFilter by remember { mutableIntStateOf(savedCfg.contentFilter) }
        var selectedInterval by remember { mutableIntStateOf(savedCfg.intervalSeconds.let { if (it in listOf(2, 4, 6, 8)) it else 2 }) }

        val rawTargetWords = if (filteredWords.isNotEmpty()) filteredWords else allWords
        val nonInheritedTarget = rawTargetWords.filter { !(it.isInheritedMasteryCheck && it.studyStatus == 2) }
        val baseTargetWords = if (selectedStatusIndex == 0 && nonInheritedTarget.isNotEmpty()) {
            nonInheritedTarget
        } else {
            rawTargetWords
        }
        val filteredByType = when (selectedFilter) {
            DictationConfig.FILTER_WORDS_ONLY -> baseTargetWords.filter { !it.word.trim().contains(" ") }
            DictationConfig.FILTER_PHRASES_ONLY -> baseTargetWords.filter { it.word.trim().contains(" ") }
            else -> baseTargetWords
        }

        val sortModeLabel = when (currentSortOrder) {
            WordSortOrder.BOOK_ORIGINAL -> "原书顺序"
            WordSortOrder.ALPHA_ASC -> "A→Z正序"
            WordSortOrder.ALPHA_DESC -> "Z→A倒序"
            WordSortOrder.RANDOM_SHUFFLE -> "随机排序"
        }
        val sheetAnchorIndex = remember(baseTargetWords, filteredByType, selectedAnchorWordId) {
            if (selectedAnchorWordId.isNullOrBlank()) 0
            else DictationConfig.resolveSmartStartIndex(
                fullOrderedList = baseTargetWords,
                filteredList = filteredByType,
                anchorWordId = selectedAnchorWordId
            )
        }
        val anchorPreviewWord = filteredByType.getOrNull(sheetAnchorIndex)?.word?.takeIf {
            !selectedAnchorWordId.isNullOrBlank() && currentSortOrder != WordSortOrder.RANDOM_SHUFFLE
        }

        val scopeDesc = when {
            isUnitsClearedEmpty -> "已选 0 单元"
            selectedChapterIds.isNotEmpty() -> "已选 ${selectedChapterIds.size} 单元 · $sortModeLabel"
            else -> "全部 ${mergedChapters.size} 单元 · $sortModeLabel"
        }

        ModalBottomSheet(
            onDismissRequest = { showDictationSheet = false },
            sheetState = sheetState,
            containerColor = palette.surface,
            tonalElevation = 0.dp,
            dragHandle = null,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            HorizontalDivider(thickness = 1.dp, color = palette.border)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "听写设置",
                        color = palette.inkPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(palette.appBg)
                            .border(1.dp, palette.border, CircleShape)
                            .clickable { showDictationSheet = false },
                        contentAlignment = Alignment.Center
                    ) {
                        DictCloseIcon(color = palette.inkSecondary, sizeDp = 11)
                    }
                }

                // 当前范围汇总条
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.appBg)
                        .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "当前范围：$scopeDesc",
                        color = palette.inkSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = if (anchorPreviewWord != null) {
                            "从 $anchorPreviewWord 起 · 共 ${filteredByType.size} 词"
                        } else {
                            "共 ${filteredByType.size} 词"
                        },
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        color = palette.gold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // 词条范围 (3列)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "词条范围",
                        color = palette.inkSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            DictationConfig.FILTER_WORDS_ONLY to "单词模式",
                            DictationConfig.FILTER_PHRASES_ONLY to "短语专属",
                            DictationConfig.FILTER_ALL to "混合模式"
                        ).forEach { (filterVal, label) ->
                            val active = selectedFilter == filterVal
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (active) palette.pillActiveBg else palette.appBg)
                                    .border(
                                        1.dp,
                                        if (active) palette.pillActiveBg else palette.border,
                                        RoundedCornerShape(9.dp)
                                    )
                                    .clickable { selectedFilter = filterVal },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) palette.pillActiveInk else palette.inkSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // 播放间隔 (4列)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "播放间隔",
                        color = palette.inkSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(2, 4, 6, 8).forEach { sec ->
                            val active = selectedInterval == sec
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (active) palette.pillActiveBg else palette.appBg)
                                    .border(
                                        1.dp,
                                        if (active) palette.pillActiveBg else palette.border,
                                        RoundedCornerShape(9.dp)
                                    )
                                    .clickable { selectedInterval = sec },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${sec}秒",
                                    color = if (active) palette.pillActiveInk else palette.inkSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // 启动纯英文听写大按钮 (强制 mode = 0，严格遵循列表当前排序与标记锚点顺延，绝不误乱序)
                Button(
                    onClick = {
                        if (filteredByType.isEmpty()) {
                            Toast.makeText(context, "当前词条范围下暂无单词或短语", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        showDictationSheet = false
                        val isRandom = (currentSortOrder == WordSortOrder.RANDOM_SHUFFLE)
                        val finalConfig = savedCfg.copy(
                            mode = 0,
                            contentFilter = selectedFilter,
                            intervalSeconds = selectedInterval,
                            isRandomOrder = isRandom
                        )
                        DisplaySettingsRepository.updateDictationConfig(context, finalConfig)
                        val sessionMode = if (isRandom) "RANDOM" else "SEQUENTIAL"
                        val finalOrdered = filteredByType
                        val anchorIndex = if (selectedAnchorWordId.isNullOrBlank()) {
                            0
                        } else {
                            DictationConfig.resolveSmartStartIndex(
                                fullOrderedList = baseTargetWords,
                                filteredList = finalOrdered,
                                anchorWordId = selectedAnchorWordId
                            )
                        }
                        onStartDictationSession(finalConfig, finalOrdered, anchorIndex, baseTargetWords, sessionMode)
                    },
                    enabled = filteredByType.isNotEmpty(),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primaryBtnBg,
                        contentColor = palette.primaryBtnInk,
                        disabledContainerColor = palette.primaryBtnBg.copy(alpha = 0.35f),
                        disabledContentColor = palette.primaryBtnInk.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Text(
                        text = "开始英文听写 (${filteredByType.size} 词)",
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    // ==================== 2. 导出 TXT 预览与下载抽屉 ====================
    if (showExportSheet) {
        val exportSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val previewText = remember(filteredWords, isReadingMistakeTab, mistakeExportTextPreview) {
            if (isReadingMistakeTab) mistakeExportTextPreview else buildExportTxtContent(filteredWords)
        }

        ModalBottomSheet(
            onDismissRequest = { showExportSheet = false },
            sheetState = exportSheetState,
            containerColor = palette.surface,
            tonalElevation = 0.dp,
            dragHandle = null,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            HorizontalDivider(thickness = 1.dp, color = palette.border)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isReadingMistakeTab) {
                            "导出 TXT (${activeMistakeEntries.size} 条)"
                        } else {
                            "导出 TXT (${filteredWords.size} 词)"
                        },
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        color = palette.inkPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(palette.appBg)
                            .border(1.dp, palette.border, CircleShape)
                            .clickable { showExportSheet = false },
                        contentAlignment = Alignment.Center
                    ) {
                        DictCloseIcon(color = palette.inkSecondary, sizeDp = 11)
                    }
                }

                OutlinedTextField(
                    value = previewText,
                    onValueChange = {},
                    readOnly = true,
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        lineHeight = 18.sp
                    ),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.appBg,
                        unfocusedContainerColor = palette.appBg,
                        focusedBorderColor = palette.border,
                        unfocusedBorderColor = palette.border,
                        focusedTextColor = palette.inkPrimary,
                        unfocusedTextColor = palette.inkPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.primaryBtnBg)
                            .clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("wordbook_export", previewText))
                                Toast.makeText(context, "已复制全部词条", Toast.LENGTH_SHORT).show()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "复制全部",
                            color = palette.primaryBtnInk,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(999.dp))
                            .clickable {
                                showExportSheet = false
                                val exportFileName = ExportFileNameGenerator.generate(
                                    wordbookTitle = safeWordbookTitle,
                                    selectedChapterIds = selectedChapterIds,
                                    allChapters = safeChapters
                                )
                                exportTxtLauncher.launch(exportFileName)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "下载 .txt",
                            color = palette.inkPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

private fun buildExportTxtContent(words: List<WordItem>): String {
    val sb = StringBuilder()
    val exportGroups = words.groupBy { it.chapterName.ifBlank { "默认章节" } }
    exportGroups.forEach { (chapterName, wordsInChapter) ->
        sb.append("#").append(chapterName).append('\n')
        wordsInChapter.forEach { word ->
            val text = word.word.trim()
            val pos = if (word.partOfSpeech.isNotBlank()) "${word.partOfSpeech} " else ""
            val meaning = word.meaning.trim()
            sb.append(text).append('|').append(pos).append(meaning).append('\n')
        }
        sb.append('\n')
    }
    return sb.toString().trimEnd()
}

/**
 * 48 单元轻量锚定浮层 (Anchored Popover，零黑幕遮罩、5段紧凑结构)
 */
@Composable
private fun UnitAnchoredPopover(
    palette: WordListPalette,
    chapters: List<ChapterInfo>,
    effectiveSelectedIds: Set<String>,
    chapterProgressMap: Map<String, Pair<Int, Int>>,
    filteredWordsCount: Int,
    viewMode: UnitViewMode,
    unitSearch: String,
    rangeMode: Boolean,
    rangeStartIndex: Int?,
    onSwitchViewMode: (UnitViewMode) -> Unit,
    onUnitSearchChange: (String) -> Unit,
    onBatchAll: () -> Unit,
    onBatchUnfinished: () -> Unit,
    onToggleRangeMode: () -> Unit,
    onCancelRangeMode: () -> Unit,
    onBatchClear: () -> Unit,
    onTapUnit: (Int, ChapterInfo) -> Unit,
    onDone: () -> Unit
) {
    val totalCount = chapters.size
    val selectedCount = effectiveSelectedIds.size
    val statusText = if (selectedCount >= totalCount && totalCount > 0) {
        "全部 $totalCount 单元"
    } else {
        "已选 $selectedCount / $totalCount 单元"
    }

    Column(
        modifier = Modifier
            .width(320.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surface)
            .border(1.dp, palette.popoverBorder, RoundedCornerShape(12.dp))
    ) {
        // 1. 顶栏 (38.dp): 状态 + 矩阵|列表 切换
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = statusText,
                style = TextStyle(fontFeatureSettings = "tnum"),
                color = palette.inkPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.surfaceSec)
                    .border(1.dp, palette.border, RoundedCornerShape(7.dp))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf(UnitViewMode.MATRIX to "矩阵", UnitViewMode.LIST to "列表").forEach { (mode, label) ->
                    val active = viewMode == mode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (active) palette.surface else Color.Transparent)
                            .clickable { onSwitchViewMode(mode) }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (active) palette.inkPrimary else palette.inkSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = palette.border)

        // 2. 批量与区间条 (34.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(palette.appBg)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                PopoverBatchChip(label = "全选", isActive = false, palette = palette, onClick = onBatchAll)
                PopoverBatchChip(label = "仅未满", isActive = false, palette = palette, onClick = onBatchUnfinished)
                PopoverBatchChip(label = "连选区间", isActive = rangeMode, palette = palette, onClick = onToggleRangeMode)
            }
            Text(
                text = "清空",
                color = palette.inkMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clickable { onBatchClear() }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
        HorizontalDivider(thickness = 1.dp, color = palette.border)

        // 连选提示条
        if (rangeMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.goldTint)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val hint = if (rangeStartIndex == null) {
                    "连选模式：点起点，再点终点即可选中区间"
                } else {
                    val code = WordbookRepository.formatUnitCode(chapters, rangeStartIndex)
                    "已定起点 $code，请点终点单元"
                }
                Text(
                    text = hint,
                    color = palette.gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "退出",
                    color = palette.gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clickable { onCancelRangeMode() }
                        .padding(horizontal = 4.dp)
                )
            }
            HorizontalDivider(thickness = 1.dp, color = palette.border)
        }

        // 3. 列表模式内联快搜 (34.dp)
        if (viewMode == UnitViewMode.LIST) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(palette.surface)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DictSearchIcon(color = palette.inkMuted, sizeDp = 12)
                Box(modifier = Modifier.weight(1f)) {
                    if (unitSearch.isEmpty()) {
                        Text(
                            text = "输入单元号或关键词（如 38）...",
                            color = palette.inkMuted,
                            fontSize = 12.sp
                        )
                    }
                    BasicTextField(
                        value = unitSearch,
                        onValueChange = onUnitSearchChange,
                        singleLine = true,
                        textStyle = TextStyle(color = palette.inkPrimary, fontSize = 12.sp),
                        cursorBrush = SolidColor(palette.gold),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = palette.border)
        }

        // 4. 可滚动单元内容区 (heightIn(max = 256.dp)) — 已标熟单元整格变绿并自动沉底
        val indexedAll = chapters.mapIndexed { origIdx, ch -> origIdx to ch }
        val (completedEntries, unfinishedEntries) = indexedAll.partition { (_, ch) ->
            val (done, total) = chapterProgressMap[ch.id] ?: (0 to ch.wordCount)
            total > 0 && done >= total
        }
        val orderedEntries = unfinishedEntries + completedEntries

        fun resolveStageBarColor(done: Int, total: Int): Color {
            val remaining = (total - done).coerceAtLeast(0)
            val remainRatio = if (total > 0) (remaining.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
            return when {
                total > 0 && remaining in 1..3 -> if (palette.isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
                done == 0 -> if (palette.isDark) Color(0xFFF87171) else Color(0xFFDC2626)
                remainRatio <= 0.15f -> if (palette.isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
                remainRatio <= 0.45f -> if (palette.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
                remainRatio <= 0.75f -> if (palette.isDark) Color(0xFFFB923C) else Color(0xFFEA580C)
                else -> if (palette.isDark) Color(0xFFF87171) else Color(0xFFDC2626)
            }
        }

        val fullCellBg = if (palette.isDark) Color(0xFF163324) else Color(0xFFDCFCE7)
        val fullCellBorder = if (palette.isDark) Color(0xFF4ADE80) else Color(0xFF22C55E)
        val fullCellInk = if (palette.isDark) Color(0xFF86EFAC) else Color(0xFF15803D)
        val fullCellSelBg = if (palette.isDark) Color(0xFF15803D) else Color(0xFF15803D)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 256.dp)
                .background(palette.surface)
        ) {
            if (viewMode == UnitViewMode.MATRIX) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(orderedEntries, key = { (_, ch) -> ch.id }) { (origIdx, ch) ->
                        val isSel = ch.id in effectiveSelectedIds
                        val isStart = rangeMode && rangeStartIndex == origIdx
                        val (done, total) = chapterProgressMap[ch.id] ?: (0 to ch.wordCount)
                        val remaining = (total - done).coerceAtLeast(0)
                        val remainRatio = if (total > 0) (remaining.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                        val isFull = total > 0 && remaining == 0
                        val stageColor = resolveStageBarColor(done, total)
                        val numLabel = WordbookRepository.formatUnitShortLabel(chapters, origIdx)

                        val tileBg = when {
                            isStart -> palette.goldTint
                            isFull && isSel -> fullCellSelBg
                            isFull -> fullCellBg
                            isSel -> palette.pillActiveBg
                            else -> palette.appBg
                        }
                        val tileBorder = when {
                            isStart -> palette.gold
                            isFull && isSel -> fullCellBorder
                            isFull -> fullCellBorder
                            isSel -> palette.pillActiveBg
                            else -> palette.border
                        }
                        val tileTextColor = when {
                            isStart -> palette.gold
                            isFull && isSel -> Color.White
                            isFull -> fullCellInk
                            isSel -> palette.pillActiveInk
                            else -> palette.inkPrimary
                        }

                        Box(
                            modifier = Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(tileBg)
                                .border(1.dp, tileBorder, RoundedCornerShape(7.dp))
                                .clickable { onTapUnit(origIdx, ch) }
                        ) {
                            Text(
                                text = numLabel,
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = tileTextColor,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.align(Alignment.Center)
                            )

                            if (isStart) {
                                Text(
                                    text = "起",
                                    color = palette.gold,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 2.dp, end = 3.dp)
                                )
                            }

                            // 未学完单元：满格红色 -> 学习中按剩余词数消退（红 -> 橙 -> 蓝 -> 剩2~3词变绿）；全做完整个格子变绿无剩余条
                            if (!isFull && total > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .padding(start = 5.dp, end = 5.dp, bottom = 4.dp)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (isSel) palette.inkMuted.copy(alpha = 0.28f) else palette.border)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(remainRatio)
                                            .background(stageColor)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                val q = unitSearch.trim().lowercase()
                val indexedMatched = orderedEntries.filter { (origIdx, ch) ->
                    if (q.isEmpty()) true
                    else {
                        val numStr = WordbookRepository.formatUnitShortLabel(chapters, origIdx)
                        val code = "u$numStr"
                        code.contains(q) || numStr.contains(q) || ch.name.lowercase().contains(q)
                    }
                }
                if (indexedMatched.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "无匹配单元", color = palette.inkMuted, fontSize = 12.sp)
                    }
                } else {
                    LazyColumn {
                        items(indexedMatched, key = { (_, ch) -> ch.id }) { (origIdx, ch) ->
                            val isSel = ch.id in effectiveSelectedIds
                            val isStart = rangeMode && rangeStartIndex == origIdx
                            val (done, total) = chapterProgressMap[ch.id] ?: (0 to ch.wordCount)
                            val remaining = (total - done).coerceAtLeast(0)
                            val remainRatio = if (total > 0) (remaining.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                            val isFull = total > 0 && remaining == 0
                            val stageColor = resolveStageBarColor(done, total)
                            val code = WordbookRepository.formatUnitCode(chapters, origIdx)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp)
                                    .background(
                                        when {
                                            isStart -> palette.goldTint
                                            isFull -> fullCellBg.copy(alpha = 0.65f)
                                            else -> palette.surface
                                        }
                                    )
                                    .clickable { onTapUnit(origIdx, ch) }
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (isSel) (if (isFull) fullCellSelBg else palette.pillActiveBg) else Color.Transparent)
                                            .border(
                                                1.5.dp,
                                                if (isSel) (if (isFull) fullCellSelBg else palette.pillActiveBg) else palette.inkMuted,
                                                RoundedCornerShape(4.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSel) {
                                            DictCheckIcon(color = if (isFull) Color.White else palette.pillActiveInk, sizeDp = 9)
                                        }
                                    }
                                    Text(
                                        text = code,
                                        style = TextStyle(
                                            fontFamily = FontFamily.Monospace,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = if (isFull) fullCellInk else palette.inkSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = (if (isStart) "[起点] " else "") + ch.name,
                                        color = if (isFull) fullCellInk else palette.inkPrimary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                if (isFull) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(fullCellBg)
                                            .border(1.dp, fullCellBorder, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "已全熟",
                                            color = fullCellInk,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "剩 $remaining/$total",
                                            style = TextStyle(
                                                fontFamily = FontFamily.Monospace,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = stageColor,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(44.dp)
                                                .height(3.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(palette.border)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxHeight()
                                                    .fillMaxWidth(remainRatio)
                                                    .background(stageColor)
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(thickness = 1.dp, color = palette.border)
                        }
                    }
                }
            }
        }

        // 5. 底栏 (34.dp): 实时词数 + 完成
        HorizontalDivider(thickness = 1.dp, color = palette.border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(palette.appBg)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "实时筛选：共 $filteredWordsCount 词",
                style = TextStyle(fontFeatureSettings = "tnum"),
                color = palette.inkSecondary,
                fontSize = 11.5.sp
            )
            Text(
                text = "完成",
                color = palette.gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clickable { onDone() }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun PopoverBatchChip(
    label: String,
    isActive: Boolean,
    palette: WordListPalette,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(24.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (isActive) palette.goldTint else palette.surface)
            .border(1.dp, if (isActive) palette.gold else palette.border, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isActive) palette.gold else palette.inkSecondary,
            fontSize = 11.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun SortAnchoredPopover(
    palette: WordListPalette,
    currentSortOrder: WordSortOrder,
    onSelectSort: (WordSortOrder) -> Unit
) {
    val options = listOf(
        WordSortOrder.BOOK_ORIGINAL to "1. 默认排序 (原书顺序)",
        WordSortOrder.ALPHA_ASC to "2. A 到 Z 正序",
        WordSortOrder.ALPHA_DESC to "3. Z 到 A 倒序",
        WordSortOrder.RANDOM_SHUFFLE to "4. 随机排序"
    )
    Column(
        modifier = Modifier
            .width(196.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surface)
            .border(1.dp, palette.popoverBorder, RoundedCornerShape(12.dp))
            .padding(4.dp)
    ) {
        options.forEach { (order, label) ->
            val isActive = order == currentSortOrder
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isActive) palette.goldTint else Color.Transparent)
                    .clickable { onSelectSort(order) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = label,
                    color = if (isActive) palette.gold else palette.inkSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium
                )
                if (isActive) {
                    DictCheckIcon(color = palette.gold, sizeDp = 12)
                }
            }
        }
    }
}

/**
 * 「06 · 极简纯词典」单行词条
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun MinimalDictionaryRow(
    wordItem: WordItem,
    palette: WordListPalette,
    isMeaningVisible: Boolean,
    isPeeked: Boolean,
    hideGradingRecords: Boolean,
    targetStreak: Int,
    isPlaying: Boolean,
    isSelectedAnchor: Boolean,
    isFlashingLocate: Boolean,
    onRowClick: () -> Unit,
    onTogglePeek: () -> Unit,
    onSpeakerClick: () -> Unit,
    onLongClick: () -> Unit,
    onDoubleClick: (() -> Unit)? = null,
    activePhrasePeek: QuickWordPeekResult? = null,
    activePhrasePeekTick: Long = 0L,
    onPhraseWordLongPress: ((String) -> Unit)? = null,
    onPhraseWordDoubleClick: ((String) -> Unit)? = null,
    onDismissPhrasePeek: (() -> Unit)? = null,
    showAnchorStripe: Boolean = true,
    showDivider: Boolean = true
) {
    val flashBg by animateColorAsState(
        targetValue = if (isFlashingLocate) palette.goldTint else Color.Transparent,
        animationSpec = tween(durationMillis = 360),
        label = "locateFlashBg"
    )

    val wordText = wordItem.word.trim()
    val phoneticText = wordItem.phonetic.trim()

    val posSegments = remember(wordItem.word, wordItem.meaning, wordItem.pos, wordItem.partOfSpeech) {
        DatabasePosNormalizer.extractPosSegments(
            word = wordText,
            rawPos = wordItem.pos.ifBlank { wordItem.partOfSpeech },
            rawMeaning = wordItem.meaning
        )
    }

    val wordErr = if (wordItem.wordErrorCount > 0) wordItem.wordErrorCount else wordItem.errorCount
    val meanErr = wordItem.meaningErrorCount
    val posErr = wordItem.posErrorCount
    val hasErrors = !hideGradingRecords && (wordErr > 0 || meanErr > 0 || posErr > 0)

    val isReadTrack = DualTrackQuizEngine.effectiveTrack(wordItem) == DualTrackQuizEngine.TRACK_READ
    val readingGreenDots = when {
        wordItem.studyStatus == 3 -> 2
        DualTrackQuizEngine.isInReadingDay2OrDay3(wordItem) && wordItem.finalStreak >= 1 -> 2
        DualTrackQuizEngine.isInReadingDay2OrDay3(wordItem) -> 1
        else -> 0
    }
    val streak = maxOf(wordItem.seqCorrectStreak, wordItem.consecutiveCorrectCount)
    val isMastered = wordItem.studyStatus == 3 || (!isReadTrack && streak >= targetStreak)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(flashBg)
            .combinedClickable(
                onClick = onRowClick,
                onLongClick = onLongClick,
                onDoubleClick = onDoubleClick
            )
            .drawAnchorStripe(isActive = isSelectedAnchor && showAnchorStripe, stripeColor = palette.gold)
            .padding(
                start = if (isSelectedAnchor) 14.dp else 16.dp,
                end = 16.dp,
                top = 13.dp,
                bottom = 13.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Line 1: 词目 + 音标 + 微小单元标签 + 条件错题微章 (零「已听」字样)
            val isPhraseEntry = wordText.contains(" ") && onPhraseWordLongPress != null
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isPhraseEntry) {
                    PhraseInteractiveWordFlow(
                        phrase = wordText,
                        textColor = if (isPlaying) palette.gold else palette.inkPrimary,
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        activePeekWordLower = activePhrasePeek?.displayWord?.lowercase(Locale.US),
                        highlightBg = palette.goldTint,
                        highlightTextColor = palette.gold,
                        wordSpacing = 5.dp,
                        lineSpacing = 2.dp,
                        onTokenClick = { onRowClick() },
                        onTokenLongPress = { token ->
                            if (token.lookupWord.isNotBlank()) {
                                onPhraseWordLongPress.invoke(token.lookupWord)
                            }
                        },
                        onTokenDoubleClick = { token ->
                            if (token.lookupWord.isNotBlank() && onPhraseWordDoubleClick != null) {
                                onPhraseWordDoubleClick.invoke(token.lookupWord)
                            } else {
                                onDoubleClick?.invoke()
                            }
                        }
                    )
                } else {
                    Text(
                        text = wordText,
                        color = if (isPlaying) palette.gold else palette.inkPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 22.sp
                    )
                }
                if (phoneticText.isNotBlank()) {
                    val formattedIpa = if (phoneticText.startsWith("[") && phoneticText.endsWith("]")) {
                        phoneticText
                    } else {
                        "[$phoneticText]"
                    }
                    Text(
                        text = formattedIpa,
                        fontFamily = FontFamily.Monospace,
                        color = palette.inkMuted,
                        fontSize = 12.5.sp,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
                if (wordItem.trackType.equals("READ", ignoreCase = true)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.goldTint)
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "R",
                            fontFamily = FontFamily.Monospace,
                            color = palette.gold,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (hasErrors) {
                    val parts = buildList {
                        if (wordErr > 0) add("词错 $wordErr")
                        if (meanErr > 0) add("意错 $meanErr")
                        if (posErr > 0) add("性错 $posErr")
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.errBg)
                            .border(1.dp, palette.errBorder, RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(palette.errFg)
                        )
                        Text(
                            text = parts.joinToString(" · "),
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontFeatureSettings = "tnum"
                            ),
                            color = palette.errFg,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (isPhraseEntry) {
                QuickWordPeekBubble(
                    peek = activePhrasePeek,
                    peekTick = activePhrasePeekTick,
                    onDismiss = { onDismissPhrasePeek?.invoke() },
                    onBubbleActionClick = {
                        val targetWord = activePhrasePeek?.queryWord?.ifBlank { activePhrasePeek.displayWord }.orEmpty()
                        onDismissPhrasePeek?.invoke()
                        if (targetWord.isNotBlank() && onPhraseWordDoubleClick != null) {
                            onPhraseWordDoubleClick.invoke(targetWord)
                        } else {
                            onDoubleClick?.invoke()
                        }
                    }
                )
            }

            // Line 2: 5 色克制词性胶囊 + 释义 (或纯净默写模式偷看条)
            val hasPosOrMeaning = posSegments.any { it.pos.isNotBlank() || it.meaning.isNotBlank() }
            if (!isMeaningVisible && !isPeeked) {
                Box(
                    modifier = Modifier
                        .height(22.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(palette.surfaceSec)
                        .border(1.dp, palette.border, RoundedCornerShape(5.dp))
                        .clickable { onTogglePeek() }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "点击偷看释义",
                        color = palette.inkMuted,
                        fontSize = 11.sp
                    )
                }
            } else if (hasPosOrMeaning) {
                Column(
                    modifier = Modifier.then(
                        if (!isMeaningVisible && isPeeked) Modifier.clickable { onTogglePeek() } else Modifier
                    ),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    posSegments.forEach { seg ->
                        if (seg.pos.isNotBlank() || seg.meaning.isNotBlank()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                if (seg.pos.isNotBlank()) {
                                    seg.pos.split("/").filter { it.isNotBlank() }.forEach { singlePos ->
                                        val (bg, fg) = resolvePosPillColors(singlePos, palette.isDark)
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.CenterVertically)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(bg)
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = singlePos,
                                                fontFamily = FontFamily.Monospace,
                                                color = fg,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                if (seg.meaning.isNotBlank()) {
                                    Text(
                                        text = seg.meaning,
                                        color = palette.inkSecondary,
                                        fontSize = 13.5.sp,
                                        lineHeight = 19.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Right Rail: 2 点连对圆点 + 32.dp 喇叭 / 3-bar 声波按钮
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val dotTotal = if (isReadTrack) 2 else targetStreak.coerceIn(2, 3)
                for (dotIdx in 1..dotTotal) {
                    val dotColor = if (isReadTrack) {
                        if (readingGreenDots >= dotIdx) palette.sage else null
                    } else {
                        when {
                            isMastered -> palette.sage
                            streak >= dotIdx -> palette.gold
                            else -> null
                        }
                    }
                    StreakDot(
                        filledColor = dotColor,
                        borderColor = palette.border
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (isPlaying) palette.goldTint else Color.Transparent)
                    .border(
                        1.dp,
                        if (isPlaying) palette.gold else Color.Transparent,
                        CircleShape
                    )
                    .clickable { onSpeakerClick() },
                contentAlignment = Alignment.Center
            ) {
                if (isPlaying) {
                    AnimatedSpeakingWave(color = palette.gold)
                } else {
                    DictSpeakerIcon(color = palette.inkMuted)
                }
            }
        }
    }
    if (showDivider) {
        HorizontalDivider(thickness = 1.dp, color = palette.border)
    }
}

private fun Modifier.drawAnchorStripe(isActive: Boolean, stripeColor: Color): Modifier {
    if (!isActive) return this
    return this.drawBehind {
        drawRect(
            color = stripeColor,
            topLeft = Offset.Zero,
            size = Size(2.dp.toPx(), size.height)
        )
    }
}

@Composable
private fun StreakDot(filledColor: Color?, borderColor: Color) {
    Box(
        modifier = Modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(filledColor ?: Color.Transparent)
            .border(1.dp, filledColor ?: borderColor, CircleShape)
    )
}

@Composable
private fun AnimatedSpeakingWave(color: Color) {
    val transition = rememberInfiniteTransition(label = "dictSpeakWave")
    val h1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "b1"
    )
    val h2 by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(420, delayMillis = 120), RepeatMode.Reverse),
        label = "b2"
    )
    val h3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(420, delayMillis = 240), RepeatMode.Reverse),
        label = "b3"
    )
    Row(
        modifier = Modifier.size(13.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(h1, h2, h3).forEach { frac ->
            Box(
                modifier = Modifier
                    .width(2.2.dp)
                    .fillMaxHeight(frac)
                    .clip(RoundedCornerShape(1.dp))
                    .background(color)
            )
        }
    }
}

@Composable
private fun FlatCircleIconBtn(
    palette: WordListPalette,
    isActive: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (isActive) palette.goldTint else palette.surface)
            .border(1.dp, if (isActive) palette.gold else palette.border, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun FlatDialogActionBtn(
    text: String,
    palette: WordListPalette,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.appBg)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = palette.inkPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * 5 色克制词性胶囊配色
 */
private fun resolvePosPillColors(posTag: String, isDark: Boolean): Pair<Color, Color> {
    val p = posTag.trim().lowercase()
    return when {
        p.contains("phr") -> if (isDark) Color(0xFF271E29) to Color(0xFFBC8CC2) else Color(0xFFF3ECF4) to Color(0xFF764B7A)
        p.contains("adj") || p == "a." -> if (isDark) Color(0xFF1B2330) to Color(0xFF7FA3D6) else Color(0xFFEAF0F8) to Color(0xFF3A5A8C)
        p.contains("adv") || p == "ad." -> if (isDark) Color(0xFF2B2418) to Color(0xFFD8AC5E) else Color(0xFFF7F0E1) to Color(0xFF9A6B1F)
        p.startsWith("v") || p == "aux." -> if (isDark) Color(0xFF192922) to Color(0xFF6BB892) else Color(0xFFE8F3EE) to Color(0xFF2D6A4F)
        p == "n." -> if (isDark) Color(0xFF2D1D1B) to Color(0xFFE08275) else Color(0xFFF8ECEA) to Color(0xFFB24A3B)
        else -> if (isDark) Color(0xFF271E29) to Color(0xFFBC8CC2) else Color(0xFFF3ECF4) to Color(0xFF764B7A)
    }
}

// ==================== 极简矢量 SVG 图标 (1.5dp~1.8dp 描边) ====================

@Composable
private fun DictBackArrowIcon(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val sw = 1.75.dp.toPx()
        val path = Path().apply {
            moveTo(size.width * 0.62f, size.height * 0.24f)
            lineTo(size.width * 0.36f, size.height * 0.50f)
            lineTo(size.width * 0.62f, size.height * 0.76f)
        }
        drawPath(path, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun DictSearchIcon(color: Color, sizeDp: Int) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val sw = 1.75.dp.toPx()
        val r = size.width * 0.31f
        val c = Offset(size.width * 0.45f, size.height * 0.45f)
        drawCircle(color = color, radius = r, center = c, style = Stroke(width = sw))
        drawLine(
            color = color,
            start = Offset(c.x + r * 0.72f, c.y + r * 0.72f),
            end = Offset(size.width * 0.85f, size.height * 0.85f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun DictEyeIcon(isHidden: Boolean, color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val sw = 1.7.dp.toPx()
        val w = size.width
        val h = size.height
        val upper = Path().apply {
            moveTo(w * 0.08f, h * 0.50f)
            quadraticTo(w * 0.50f, h * 0.14f, w * 0.92f, h * 0.50f)
            quadraticTo(w * 0.50f, h * 0.86f, w * 0.08f, h * 0.50f)
        }
        drawPath(upper, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color = color, radius = w * 0.13f, center = Offset(w * 0.50f, h * 0.50f), style = Stroke(width = sw))
        if (isHidden) {
            drawLine(color, Offset(w * 0.14f, h * 0.14f), Offset(w * 0.86f, h * 0.86f), strokeWidth = sw, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun DictFilterLinesIcon(color: Color) {
    Canvas(modifier = Modifier.size(13.dp)) {
        val sw = 1.7.dp.toPx()
        drawLine(color, Offset(size.width * 0.16f, size.height * 0.25f), Offset(size.width * 0.84f, size.height * 0.25f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.29f, size.height * 0.50f), Offset(size.width * 0.71f, size.height * 0.50f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.41f, size.height * 0.75f), Offset(size.width * 0.59f, size.height * 0.75f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun DictChevronDownIcon(color: Color) {
    Canvas(modifier = Modifier.size(11.dp)) {
        val sw = 1.7.dp.toPx()
        val path = Path().apply {
            moveTo(size.width * 0.22f, size.height * 0.36f)
            lineTo(size.width * 0.50f, size.height * 0.64f)
            lineTo(size.width * 0.78f, size.height * 0.36f)
        }
        drawPath(path, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun DictCloseIcon(color: Color, sizeDp: Int) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val sw = 1.8.dp.toPx()
        drawLine(color, Offset(size.width * 0.18f, size.height * 0.18f), Offset(size.width * 0.82f, size.height * 0.82f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.82f, size.height * 0.18f), Offset(size.width * 0.18f, size.height * 0.82f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun DictCheckIcon(color: Color, sizeDp: Int) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val sw = 2.dp.toPx()
        val path = Path().apply {
            moveTo(size.width * 0.18f, size.height * 0.52f)
            lineTo(size.width * 0.40f, size.height * 0.74f)
            lineTo(size.width * 0.84f, size.height * 0.28f)
        }
        drawPath(path, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun DictSpeakerIcon(color: Color) {
    Canvas(modifier = Modifier.size(15.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.65.dp.toPx()
        val cone = Path().apply {
            moveTo(w * 0.46f, h * 0.22f)
            lineTo(w * 0.26f, h * 0.38f)
            lineTo(w * 0.12f, h * 0.38f)
            lineTo(w * 0.12f, h * 0.62f)
            lineTo(w * 0.26f, h * 0.62f)
            lineTo(w * 0.46f, h * 0.78f)
            close()
        }
        drawPath(cone, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawArc(
            color = color,
            startAngle = -45f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(w * 0.44f, h * 0.30f),
            size = Size(w * 0.34f, h * 0.40f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun DictPlayTriangleIcon(color: Color) {
    Canvas(modifier = Modifier.size(13.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.22f, size.height * 0.14f)
            lineTo(size.width * 0.86f, size.height * 0.50f)
            lineTo(size.width * 0.22f, size.height * 0.86f)
            close()
        }
        drawPath(path, color = color)
    }
}

@Composable
private fun DictDownloadIcon(color: Color) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.75.dp.toPx()
        drawLine(color, Offset(w * 0.50f, h * 0.14f), Offset(w * 0.50f, h * 0.66f), strokeWidth = sw, cap = StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(w * 0.29f, h * 0.46f)
            lineTo(w * 0.50f, h * 0.67f)
            lineTo(w * 0.71f, h * 0.46f)
        }
        drawPath(arrow, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val tray = Path().apply {
            moveTo(w * 0.16f, h * 0.66f)
            lineTo(w * 0.16f, h * 0.84f)
            lineTo(w * 0.84f, h * 0.84f)
            lineTo(w * 0.84f, h * 0.66f)
        }
        drawPath(tray, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun DictCrosshairIcon(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.7.dp.toPx()
        drawCircle(color = color, radius = w * 0.22f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(width = sw))
        drawLine(color, Offset(w * 0.5f, h * 0.08f), Offset(w * 0.5f, h * 0.22f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.78f), Offset(w * 0.5f, h * 0.92f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.08f, h * 0.5f), Offset(w * 0.22f, h * 0.5f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.78f, h * 0.5f), Offset(w * 0.92f, h * 0.5f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}
