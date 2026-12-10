package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.R
import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.TtsSynthesizeRequest
import com.k2fsa.sherpa.onnx.dictation.model.ChapterInfo
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.DisplaySettingsRepository
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.WordListFilterState
import com.k2fsa.sherpa.onnx.dictation.model.WordListFilterStateStore
import com.k2fsa.sherpa.onnx.dictation.model.WordSortOrder
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.parser.ExportFileNameGenerator
import com.k2fsa.sherpa.onnx.dictation.parser.PosAndMeaningFormatter
import com.k2fsa.sherpa.onnx.dictation.parser.PosExtractor
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.ChapterSelectorDialog
import com.k2fsa.sherpa.onnx.dictation.ui.components.DictationConfigBottomSheet
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSurfaceDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGold
import kotlinx.coroutines.launch
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.UUID

@Composable
fun WordListScreen(
    wordbook: Wordbook,
    repository: WordbookRepository,
    onBack: () -> Unit,
    onStartDictationSession: (DictationConfig, List<WordItem>, Int, List<WordItem>, String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val safeChapters = remember(wordbook.chapters) {
        wordbook.chapters ?: emptyList()
    }
    val safeWordbookTitle = wordbook.title ?: "在学词书"

    // 1. 从 SharedPreferences 自动恢复持久化的筛选与排序状态 (模块二)
    val savedFilterState = remember(wordbook.id) {
        WordListFilterStateStore.getFilterState(context, wordbook.id)
    }

    var allWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    // 筛选状态 (0 全部, 1 未学习, 2 复习中, 3 错误单词, 4 已标熟)
    var selectedStatusIndex by remember {
        mutableIntStateOf(savedFilterState.selectedStudyStatus.let { if (it in 0..4) it else 0 })
    }

    // 章节多选集合 (持久化恢复)
    var selectedChapterIds by remember {
        mutableStateOf<Set<String>>(savedFilterState.selectedChapterIds)
    }
    var showChapterSelector by remember { mutableStateOf(false) }

    // 排序模式：默认原书顺序 / A-Z 正序 / Z-A 倒序 / 随机乱序
    val initialSort = savedFilterState.sortOrder
    var currentSortOrder by remember {
        mutableStateOf(initialSort)
    }
    var randomSeedKey by remember { mutableIntStateOf(0) }

    // 手点单词锚点 ID (模块四：半透明发白高亮 + 听写锚定)
    var selectedAnchorWordId by remember {
        mutableStateOf<String?>(savedFilterState.lastSelectedWordId)
    }

    // 听写设置弹窗
    var showDictationConfigSheet by remember { mutableStateOf(false) }

    // 显示设置：错题统计标签、连续全对标签、达标阈值、是否记住选词位置、释义显隐 (全部全局持久化)
    val hideGradingRecords by DisplaySettingsRepository.hideGradingRecords.collectAsState()
    val showErrorStatsBadge by DisplaySettingsRepository.showErrorStatsBadge.collectAsState()
    val showConsecutiveCorrect by DisplaySettingsRepository.showConsecutiveCorrect.collectAsState()
    val targetConsecutiveCorrect by DisplaySettingsRepository.targetConsecutiveCorrect.collectAsState()
    val rememberPosition by DisplaySettingsRepository.rememberLastWordPosition.collectAsState()
    val isMeaningVisible by DisplaySettingsRepository.isMeaningVisible.collectAsState()

    LaunchedEffect(Unit) {
        DisplaySettingsRepository.initialize(context)
    }

    // 搜索开关
    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }

    // 列表滚动状态恢复与持久化
    val lazyListState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (rememberPosition) savedFilterState.lastScrollIndex else 0,
        initialFirstVisibleItemScrollOffset = if (rememberPosition) savedFilterState.lastScrollOffset else 0
    )

    // 当前正在发音的词条与播放 Job
    var playingWordId by remember { mutableStateOf<String?>(null) }
    var currentPlayJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            currentPlayJob?.cancel()
            SherpaTtsEngineManager.stopPlayback()
        }
    }

    // 长按词条操作
    var activeActionWordItem by remember { mutableStateOf<WordItem?>(null) }

    // 监听列表滚动，持久化记录滚动偏移与锚点 (采用 400ms 防抖，彻底杜绝逐像素高频 I/O 导致的滑动卡顿)
    LaunchedEffect(lazyListState, rememberPosition) {
        if (!rememberPosition) return@LaunchedEffect
        snapshotFlow { lazyListState.firstVisibleItemIndex to lazyListState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collectLatest { (idx, offset) ->
                kotlinx.coroutines.delay(400L)
                withContext(Dispatchers.IO) {
                    WordListFilterStateStore.saveLastSelectedWord(
                    context = context,
                    wordbookId = wordbook.id,
                    wordId = selectedAnchorWordId,
                        scrollIndex = idx,
                        scrollOffset = offset
                    )
                }
            }
    }

    // 实时持久化保存筛选与排序状态
    LaunchedEffect(selectedChapterIds, selectedStatusIndex, currentSortOrder, selectedAnchorWordId) {
        WordListFilterStateStore.saveFilterState(
            context,
            wordbook.id,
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

    fun reloadWords() {
        scope.launch {
            isLoading = true
            allWords = repository.getWords(wordbook.id ?: "")
            isLoading = false
        }
    }

    var hasScrolledToInitialAnchor by remember(wordbook.id) { mutableStateOf(false) }

    LaunchedEffect(wordbook.id, wordbook.chapters.size, wordbook.totalWords) {
        val latestState = WordListFilterStateStore.getFilterState(context, wordbook.id)
        selectedChapterIds = latestState.selectedChapterIds
        selectedStatusIndex = latestState.selectedStudyStatus.let { if (it in 0..4) it else 0 }
        if (rememberPosition && latestState.lastSelectedWordId != null) {
            selectedAnchorWordId = latestState.lastSelectedWordId
        }
        hasScrolledToInitialAnchor = false
        reloadWords()
    }

    val mergedChapters = remember(safeChapters, allWords) {
        val result = mutableListOf<ChapterInfo>()
        val seenIds = mutableSetOf<String>()
        val seenNames = mutableSetOf<String>()
        val byId = allWords.groupBy { it.chapterId }
        val byName = allWords.groupBy { it.chapterName.trim() }

        for (ch in safeChapters) {
            val cid = ch.id.ifBlank { UUID.randomUUID().toString() }
            val cname = ch.name.ifBlank { "默认章节" }
            if (seenIds.add(cid)) {
                seenNames.add(cname.trim())
                val list = byId[cid].takeUnless { it.isNullOrEmpty() } ?: byName[cname.trim()].orEmpty()
                result.add(
                    ch.copy(
                        id = cid,
                        name = cname,
                        wordCount = if (list.isNotEmpty()) list.size else ch.wordCount,
                        learnedCount = if (list.isNotEmpty()) list.count { it.studyStatus >= 1 } else ch.learnedCount
                    )
                )
            }
        }
        for (w in allWords) {
            val cid = w.chapterId.ifBlank { "ch_default" }
            val cname = w.chapterName.ifBlank { "默认章节" }
            if (!seenIds.contains(cid) && !seenNames.contains(cname.trim())) {
                seenIds.add(cid)
                seenNames.add(cname.trim())
                val list = byId[cid].takeUnless { it.isNullOrEmpty() } ?: byName[cname.trim()].orEmpty()
                result.add(
                    ChapterInfo(
                        id = cid,
                        name = cname,
                        wordCount = list.size,
                        learnedCount = list.count { it.studyStatus >= 1 }
                    )
                )
            }
        }
        result
    }

    val selectedChapterNames = remember(selectedChapterIds, mergedChapters) {
        mergedChapters.filter { selectedChapterIds.contains(it.id) }.map { it.name.trim() }.toSet()
    }

    // 若持久化的章节筛选 ID 已失效或与当前词条完全不匹配，自动重置，避免页面卡死在“已筛出 X 个单元 | 共 0 词”
    LaunchedEffect(allWords, mergedChapters, isLoading) {
        if (!isLoading && allWords.isNotEmpty() && selectedChapterIds.isNotEmpty()) {
            val validIds = mergedChapters.map { it.id }.toSet()
            val hasAnyMatch = allWords.any { w ->
                val chId = w.chapterId ?: ""
                val chName = (w.chapterName ?: "").trim()
                selectedChapterIds.contains(chId) || selectedChapterNames.contains(chName)
            }
            if (validIds.isNotEmpty() && (!selectedChapterIds.any { it in validIds } || !hasAnyMatch)) {
                selectedChapterIds = emptySet()
            }
        }
    }

    val originalIndexMap = remember(allWords) {
        allWords.mapIndexed { index, word -> word.id to index }.toMap()
    }

    val scopeWordsIgnoreStatus = remember(allWords, selectedChapterIds, selectedChapterNames, searchQuery) {
        val query = searchQuery.trim()
        allWords.filter { word ->
            val chId = word.chapterId ?: ""
            val chName = (word.chapterName ?: "").trim()
            val matchChapter = selectedChapterIds.isEmpty() ||
                    selectedChapterIds.contains(chId) ||
                    selectedChapterNames.contains(chName)
            val w = word.word ?: ""
            val m = word.meaning ?: ""
            val matchSearch = query.isBlank() ||
                    w.contains(query, ignoreCase = true) ||
                    m.contains(query, ignoreCase = true)
            matchChapter && matchSearch
        }
    }

    // 根据【章节】+【学习状态】+【搜索关键词】多重过滤并按照【排序模式】排序
    val filteredWords = remember(scopeWordsIgnoreStatus, selectedStatusIndex, currentSortOrder, randomSeedKey, originalIndexMap) {
        val filtered = scopeWordsIgnoreStatus.filter { word ->
            when (selectedStatusIndex) {
                0 -> word.studyStatus != 3 // [全部] 展示除【已标熟】外的全部在学词条（含直入终检词，避免整书显示 0 词）
                1 -> word.studyStatus == 0 // 未学习
                2 -> word.studyStatus == 1 || word.studyStatus == 2 // 复习中 / 熟词终检中
                3 -> {
                    // [错误单词]：历史累计发生过错误（单词/意思/词性错）且未标熟的单词与短语
                    val totalErr = (if (word.wordErrorCount > 0) word.wordErrorCount else word.errorCount) +
                            word.meaningErrorCount + word.posErrorCount
                    word.studyStatus != 3 && totalErr > 0
                }
                4 -> word.studyStatus == 3 // 已标熟
                else -> word.studyStatus != 3
            }
        }

        when (currentSortOrder) {
            WordSortOrder.BOOK_ORIGINAL -> {
                if (selectedStatusIndex == 3) {
                    // 【错误单词】标签页下，默认优先按总错误次数从高到低排序 (错得最多的排最前面)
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

    // 按章节分组
    val groupedWords = remember(filteredWords, currentSortOrder) {
        if (currentSortOrder == WordSortOrder.RANDOM_SHUFFLE) {
            // 随机乱序模式下将所有随机排列的单词合并为一个整体清单展示
            mapOf("随机排序列表" to filteredWords)
        } else {
            filteredWords.groupBy { (it.chapterName ?: "").ifBlank { "默认章节" } }
        }
    }

    // 自动滚动锚定恢复 (模块四 & 任务一)
    // 当从听写返回或进入词书且开启了“记住上次选词与列表位置”时，精准滚动并留出上方 2 行视野
    LaunchedEffect(filteredWords.size, selectedAnchorWordId, rememberPosition) {
        if (!rememberPosition || selectedAnchorWordId == null || filteredWords.isEmpty()) return@LaunchedEffect
        if (!hasScrolledToInitialAnchor) {
            var itemIndexInLazyColumn = 0
            for ((_, wordsInChapter) in groupedWords) {
                itemIndexInLazyColumn++ // 分组 Header 项
                val idxInGroup = wordsInChapter.indexOfFirst { it.id == selectedAnchorWordId }
                if (idxInGroup >= 0) {
                    val targetIndex = itemIndexInLazyColumn + idxInGroup
                    val scrollTarget = (targetIndex - 2).coerceAtLeast(0)
                    lazyListState.scrollToItem(scrollTarget)
                    hasScrolledToInitialAnchor = true
                    break
                }
                itemIndexInLazyColumn += wordsInChapter.size
            }
        }
    }

    // 所见即所得精准动态 TXT 导出 Launcher (模块五)
    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                try {
                    val sb = StringBuilder()
                    val exportGroups = filteredWords.groupBy { (it.chapterName ?: "").ifBlank { "默认章节" } }
                    exportGroups.forEach { (chapterName, wordsInChapter) ->
                        sb.append("#$chapterName\n")
                        wordsInChapter.forEach { word ->
                            val text = word.word.trim()
                            val pos = if (word.partOfSpeech.isNotBlank()) "${word.partOfSpeech} " else ""
                            val meaning = (word.meaning ?: "").trim()
                            sb.append("$text|$pos$meaning\n")
                        }
                        sb.append("\n")
                    }

                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        val writer = BufferedWriter(OutputStreamWriter(os, StandardCharsets.UTF_8))
                        writer.write(sb.toString())
                        writer.flush()
                    }
                    Toast.makeText(context, "成功导出 ${filteredWords.size} 个词条到 TXT 文件", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    Toast.makeText(context, "导出失败: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. 顶部标题栏
            WordListTopBar(
                title = safeWordbookTitle,
                isMeaningVisible = isMeaningVisible,
                onBack = onBack,
                onToggleSearch = { isSearchActive = !isSearchActive },
                onToggleMeaning = {
                    val newVisible = !isMeaningVisible
                    DisplaySettingsRepository.setMeaningVisible(context, newVisible)
                    Toast.makeText(
                        context,
                        if (newVisible) "已显示中文释义与词性" else "已隐藏释义与词性 (纯净默写模式)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )

            // 搜索框（若激活）
            if (isSearchActive) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜索单词或释义...", color = TextMuted) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentOrange,
                        unfocusedBorderColor = CardBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            }

            // 2. 二级状态筛选胶囊栏 (全部 | 未学习 | 复习中 | 错误单词 | 已标熟)
            SegmentedStatusFilterRow(
                selectedIndex = selectedStatusIndex,
                onSelectIndex = { selectedStatusIndex = it }
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 3. 单元筛选控制行 + 排序切换按钮 (模块三 & 模块二)
            val totalChaptersCount = if (mergedChapters.isNotEmpty()) mergedChapters.size else groupedWords.keys.size
            ChapterFilterAndSortControlRow(
                totalChaptersCount = totalChaptersCount,
                selectedChaptersCount = selectedChapterIds.size,
                filteredWordsCount = filteredWords.size,
                isFiltered = selectedChapterIds.isNotEmpty(),
                isErrorWordsTab = (selectedStatusIndex == 3),
                sortOrder = currentSortOrder,
                onRowClick = { showChapterSelector = true },
                onClearFilter = {
                    selectedChapterIds = emptySet()
                    selectedAnchorWordId = null
                    WordListFilterStateStore.clearFilter(context, wordbook.id)
                },
                onSelectSortOrder = { newSort ->
                    if (newSort == WordSortOrder.RANDOM_SHUFFLE) {
                        randomSeedKey++
                    }
                    currentSortOrder = newSort
                    val sortTip = when (newSort) {
                        WordSortOrder.BOOK_ORIGINAL -> "已切换为 1. 默认排序 (原书顺序)"
                        WordSortOrder.ALPHA_ASC -> "已切换为 2. A 到 Z 正序"
                        WordSortOrder.ALPHA_DESC -> "已切换为 3. Z 到 A 倒序"
                        WordSortOrder.RANDOM_SHUFFLE -> "已打乱列表为 4. 随机排序"
                    }
                    Toast.makeText(context, sortTip, Toast.LENGTH_SHORT).show()
                }
            )

            Spacer(modifier = Modifier.height(6.dp))

            // 4. 按章节或排序呈现的单词列表
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = AccentOrange)
                }
            } else if (filteredWords.isEmpty()) {
                val statusLabels = listOf("全部", "未学习", "复习中", "错误单词", "已标熟")
                val currentStatusLabel = statusLabels.getOrElse(selectedStatusIndex) { "全部" }
                val unmasteredInScope = scopeWordsIgnoreStatus.count { it.studyStatus != 3 && !(it.isInheritedMasteryCheck && it.studyStatus == 2) }
                val inheritedFinalInScope = scopeWordsIgnoreStatus.count { it.isInheritedMasteryCheck && it.studyStatus == 2 }
                val unlearnedInScope = scopeWordsIgnoreStatus.count { it.studyStatus == 0 }
                val masteredInScope = scopeWordsIgnoreStatus.count { it.studyStatus == 3 }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (scopeWordsIgnoreStatus.isNotEmpty()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "当前【$currentStatusLabel】筛选下暂无单词",
                                color = TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            val inheritedTip = if (inheritedFinalInScope > 0) "\n另有 $inheritedFinalInScope 个曾标熟词已免复学直入【熟词终检】。" else ""
                            Text(
                                text = "所选范围共有 ${scopeWordsIgnoreStatus.size} 词（未学习 $unlearnedInScope 词 · 已标熟 $masteredInScope 词）。$inheritedTip",
                                color = TextSecondary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (unmasteredInScope > 0 && selectedStatusIndex != 0) {
                                    Button(
                                        onClick = { selectedStatusIndex = 0 },
                                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                        shape = RoundedCornerShape(20.dp)
                                    ) {
                                        Text(
                                            text = "切换到「全部」($unmasteredInScope 词)",
                                            color = DarkBackground,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                if (unlearnedInScope > 0 && selectedStatusIndex != 1) {
                                    OutlinedButton(
                                        onClick = { selectedStatusIndex = 1 },
                                        shape = RoundedCornerShape(20.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentOrange)
                                    ) {
                                        Text(
                                            text = "只看「未学习」($unlearnedInScope 词)",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                } else if (masteredInScope > 0 && selectedStatusIndex != 4) {
                                    Button(
                                        onClick = { selectedStatusIndex = 4 },
                                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                        shape = RoundedCornerShape(20.dp)
                                    ) {
                                        Text(
                                            text = "查看「已标熟」($masteredInScope 词)",
                                            color = DarkBackground,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    } else if (allWords.isNotEmpty() && (selectedChapterIds.isNotEmpty() || searchQuery.isNotBlank())) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "当前筛选条件下暂无匹配单词",
                                color = TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "本书实际共有 ${allWords.size} 个词条，您可以清除筛选条件以查看全部词汇。",
                                color = TextSecondary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = {
                                    selectedChapterIds = emptySet()
                                    searchQuery = ""
                                    selectedStatusIndex = 0
                                    WordListFilterStateStore.clearFilter(context, wordbook.id)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                Text(
                                    text = "清除筛选（查看全部 ${allWords.size} 词）",
                                    color = DarkBackground,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "暂无匹配的单词",
                            color = TextSecondary,
                            fontSize = 15.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp)
                ) {
                    groupedWords.forEach { (chapterName, wordsInChapter) ->
                        // 分组头
                        item(key = "header_$chapterName", contentType = "chapter_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 16.dp, bottom = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$chapterName  ${wordsInChapter.size}词",
                                    color = TextSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        // 章节内的单词列表
                        items(
                            items = wordsInChapter,
                            key = { item -> item.id },
                            contentType = { "word_item" }
                        ) { wordItem ->
                            val isPlaying = (playingWordId == wordItem.id)
                            val isSelectedAnchor = (selectedAnchorWordId == wordItem.id)

                            WordRowItem(
                                wordItem = wordItem,
                                isMeaningVisible = isMeaningVisible,
                                hideGradingRecords = hideGradingRecords,
                                showErrorStatsBadge = showErrorStatsBadge,
                                showConsecutiveCorrect = showConsecutiveCorrect,
                                targetConsecutiveCorrect = targetConsecutiveCorrect,
                                isPlaying = isPlaying,
                                isSelectedAnchor = isSelectedAnchor,
                                onClick = {
                                    // 模块四：手点选中单词，呈现半透明发白高亮反馈，并取消上一条朗读、安全播放当前点击词条
                                    selectedAnchorWordId = wordItem.id
                                    if (rememberPosition) {
                                        WordListFilterStateStore.saveLastSelectedWord(
                                            context = context,
                                            wordbookId = wordbook.id,
                                            wordId = wordItem.id,
                                            scrollIndex = lazyListState.firstVisibleItemIndex,
                                            scrollOffset = lazyListState.firstVisibleItemScrollOffset
                                        )
                                    }
                                    playingWordId = wordItem.id
                                    currentPlayJob?.cancel()
                                    currentPlayJob = scope.launch(Dispatchers.IO) {
                                        try {
                                            val wText = wordItem.word.trim()
                                            if (wText.contains(" ")) {
                                                // 短语优先走带内存缓存的阻塞式播放，在 IO 线程执行彻底不卡 UI，且二次点击 0ms 秒播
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
                                },
                                onLongClick = {
                                    activeActionWordItem = wordItem
                                }
                            )
                        }
                    }

                    item(key = "footer_spacer") {
                        Spacer(modifier = Modifier.height(100.dp))
                    }
                }
            }
        }

        // 5. 底部悬浮毛玻璃胶囊工具栏
        FloatingBottomCapsuleBar(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp, start = 20.dp, end = 20.dp),
            onDictationClick = {
                val targetWords = if (filteredWords.isNotEmpty()) filteredWords else allWords
                if (targetWords.isEmpty()) {
                    Toast.makeText(context, "当前列表暂无单词可听写", Toast.LENGTH_SHORT).show()
                } else {
                    showDictationConfigSheet = true
                }
            },
            onExportClick = {
                if (filteredWords.isEmpty()) {
                    Toast.makeText(context, "当前列表没有单词可导出", Toast.LENGTH_SHORT).show()
                } else {
                    // 模块五：使用精准公式动态生成文件名
                    val exportFileName = ExportFileNameGenerator.generate(
                        wordbookTitle = safeWordbookTitle,
                        selectedChapterIds = selectedChapterIds,
                        allChapters = safeChapters
                    )
                    exportTxtLauncher.launch(exportFileName)
                }
            }
        )

        // 5.1 右下角一键回到选中词 (📍) 快速定位悬浮按钮 (44.dp 圆形，位于胶囊工具栏上方 16.dp，即 bottom = 96.dp)
        val isDarkTheme = LocalAppColors.current.isDark
        Surface(
            onClick = {
                if (selectedAnchorWordId.isNullOrBlank()) {
                    Toast.makeText(context, "当前未选中定位词，请先在列表中点击任意单词进行定位", Toast.LENGTH_SHORT).show()
                } else {
                    val targetIndex = run {
                        var runningIdx = 0
                        for ((_, wordsInCh) in groupedWords) {
                            runningIdx++ // 章节标题占据 LazyColumn 1 项
                            val idx = wordsInCh.indexOfFirst { it.id == selectedAnchorWordId }
                            if (idx >= 0) return@run runningIdx + idx
                            runningIdx += wordsInCh.size
                        }
                        null
                    }
                    if (targetIndex != null) {
                        scope.launch {
                            lazyListState.animateScrollToItem((targetIndex - 2).coerceAtLeast(0))
                        }
                    } else {
                        Toast.makeText(context, "当前过滤模式下未找到选中的定位词", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 96.dp)
                .size(44.dp)
                .shadow(6.dp, CircleShape),
            shape = CircleShape,
            color = if (isDarkTheme) Color(0xFF262B40) else Color(0xFFFFFFFF),
            border = if (isDarkTheme) BorderStroke(1.dp, CardBorder) else BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = "快速定位至选中词",
                    tint = if (isDarkTheme) Color(0xFFF5A623) else Color(0xFFF59E0B),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // 词条长按弹出多功能操作菜单
        if (activeActionWordItem != null) {
            val item = activeActionWordItem!!
            AlertDialog(
                onDismissRequest = { activeActionWordItem = null },
                containerColor = CardBackground,
                shape = RoundedCornerShape(16.dp),
                title = {
                    Column {
                        Text(item.word, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        val p = (item.phonetic ?: "").trim()
                        if (p.isNotBlank()) {
                            Text("[$p]", color = TextMuted, fontSize = 13.sp)
                        }
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val target = item
                                activeActionWordItem = null
                                val newStatus = if (target.studyStatus == 3) 1 else 3
                                allWords = allWords.map { if (it.id == target.id) it.copy(studyStatus = newStatus) else it }
                                scope.launch {
                                    repository.updateWordStudyStatus(wordbook.id, target.id, newStatus)
                                    reloadWords()
                                    Toast.makeText(
                                        context,
                                        if (newStatus == 3) "✅ 已将 ${target.word} 标记为已标熟" else "已取消标熟: ${target.word}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = CardHighlight)
                        ) {
                            Text(
                                text = if (item.studyStatus == 3) "取消标熟 (恢复学习)" else "✓ 标熟 (此词不再出现)",
                                color = TextPrimary
                            )
                        }

                        Button(
                            onClick = {
                                val target = item
                                activeActionWordItem = null
                                currentPlayJob?.cancel()
                                Toast.makeText(context, "正在联网查询发音: ${target.word}...", Toast.LENGTH_SHORT).show()
                                currentPlayJob = scope.launch(Dispatchers.IO) {
                                    val isUk = SherpaTtsEngineManager.isUkAccent()
                                    val res = com.k2fsa.sherpa.onnx.dictation.engine.DictionaryAudioFallback
                                        .fetchOnlinePronunciationAndRecord(context, target.word, isUk)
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
                                            Toast.makeText(context, "✅ 已联网记录真人发音: ${target.word}$phoneTip", Toast.LENGTH_SHORT).show()
                                        }
                                        com.k2fsa.sherpa.onnx.dictation.engine.DictionaryAudioFallback
                                            .playCachedAudioIfExists(context, target.word, isUk)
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
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = CardHighlight)
                        ) {
                            Text("🌐 联网查音并记录", color = TextPrimary)
                        }

                        Button(
                            onClick = {
                                val target = item
                                activeActionWordItem = null
                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                cm?.setPrimaryClip(android.content.ClipData.newPlainText("word", target.word))
                                Toast.makeText(context, "已复制: ${target.word}", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = CardHighlight)
                        ) {
                            Text("📋 复制单词", color = TextPrimary)
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { activeActionWordItem = null }) {
                        Text("关闭", color = TextSecondary)
                    }
                }
            )
        }

        // 听写设置弹窗 (支持从选中词锚点开始听写，并为错误单词标签展示专项弱项提示)
        if (showDictationConfigSheet) {
            val rawTargetWords = if (filteredWords.isNotEmpty()) filteredWords else allWords
            val inheritedInTarget = rawTargetWords.count { it.isInheritedMasteryCheck && it.studyStatus == 2 }
            val nonInheritedTarget = rawTargetWords.filter { !(it.isInheritedMasteryCheck && it.studyStatus == 2) }
            val targetWords = if (selectedStatusIndex == 0 && nonInheritedTarget.isNotEmpty()) {
                nonInheritedTarget
            } else {
                rawTargetWords
            }
            val planSummary = if (selectedStatusIndex == 3) {
                "🎯 专项弱项听写：当前已锁定【错误单词】标签，将对 ${targetWords.size} 个历史错词进行专项听写"
            } else if (selectedChapterIds.isNotEmpty()) {
                val skipNote = if (selectedStatusIndex == 0 && inheritedInTarget > 0 && nonInheritedTarget.isNotEmpty()) {
                    "（已自动跳过 $inheritedInTarget 个直入【熟词终检】词）"
                } else ""
                "📚 单元听写：已选 ${selectedChapterIds.size} 个单元，共 ${targetWords.size} 个单词$skipNote"
            } else if (selectedStatusIndex == 0 && inheritedInTarget > 0 && nonInheritedTarget.isNotEmpty()) {
                "✨ 本次将听写 ${targetWords.size} 个在学词条（另有 $inheritedInTarget 个曾标熟词已免复学直入【熟词终检】）"
            } else {
                null
            }

            DictationConfigBottomSheet(
                planSummaryText = planSummary,
                onDismiss = { showDictationConfigSheet = false },
                onStartDictation = { config ->
                    showDictationConfigSheet = false
                    if (targetWords.isEmpty()) {
                        Toast.makeText(context, "当前列表暂无单词可听写", Toast.LENGTH_SHORT).show()
                        return@DictationConfigBottomSheet
                    }
                    val filteredByType = when (config.contentFilter) {
                        DictationConfig.FILTER_WORDS_ONLY -> targetWords.filter { !it.word.trim().contains(" ") }
                        DictationConfig.FILTER_PHRASES_ONLY -> targetWords.filter { it.word.trim().contains(" ") }
                        else -> targetWords
                    }
                    if (filteredByType.isEmpty()) {
                        if (config.contentFilter == DictationConfig.FILTER_PHRASES_ONLY) {
                            Toast.makeText(context, "当前单元暂无短语/词组，请切换为【📘 单词模式】", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "当前选择下没有符合条件的单词/短语", Toast.LENGTH_SHORT).show()
                        }
                        return@DictationConfigBottomSheet
                    }
                    val isRandom = config.isRandomOrder || (currentSortOrder == WordSortOrder.RANDOM_SHUFFLE)
                    val sessionMode = if (isRandom) "RANDOM" else "SEQUENTIAL"
                    val finalFiltered = if (config.isRandomOrder) filteredByType.shuffled() else filteredByType
                    val anchorIndex = if (config.isRandomOrder) {
                        0
                    } else {
                        DictationConfig.resolveSmartStartIndex(
                            fullOrderedList = targetWords,
                            filteredList = finalFiltered,
                            anchorWordId = selectedAnchorWordId
                        )
                    }

                    onStartDictationSession(config, finalFiltered, anchorIndex, targetWords, sessionMode)
                }
            )
        }

        // 章节筛选弹窗（自动合并书内元信息章节与词条中的全部真实章节）
        val dialogChapters = remember(mergedChapters, groupedWords) {
            if (mergedChapters.isNotEmpty()) mergedChapters
            else groupedWords.keys.mapIndexed { idx, name ->
                ChapterInfo(
                    id = "ch_dyn_$idx",
                    name = name,
                    wordCount = groupedWords[name]?.size ?: 0
                )
            }
        }

        val chapterProgressMap = remember(allWords, dialogChapters) {
            val groupedById = allWords.groupBy { it.chapterId }
            val groupedByName = allWords.groupBy { it.chapterName.trim() }
            dialogChapters.associate { ch ->
                val list = groupedById[ch.id].takeUnless { it.isNullOrEmpty() }
                    ?: groupedByName[ch.name.trim()].orEmpty()
                val total = if (list.isNotEmpty()) list.size else ch.wordCount
                val remaining = if (list.isNotEmpty()) list.count { it.studyStatus != 3 } else (ch.wordCount - ch.learnedCount).coerceAtLeast(0)
                ch.id to Pair(remaining, total)
            }
        }

        if (showChapterSelector) {
            val statusLabels = listOf("全部", "未学习", "复习中", "错误单词", "已标熟")
            ChapterSelectorDialog(
                chapters = dialogChapters,
                selectedChapterIds = selectedChapterIds,
                chapterProgressMap = chapterProgressMap,
                activeStatusLabel = statusLabels.getOrNull(selectedStatusIndex),
                onDismiss = { showChapterSelector = false },
                onConfirm = { selectedIds ->
                    selectedChapterIds = selectedIds
                    showChapterSelector = false
                }
            )
        }
    }
}

/**
 * 顶部导航栏
 */
@Composable
private fun WordListTopBar(
    title: String,
    isMeaningVisible: Boolean,
    onBack: () -> Unit,
    onToggleSearch: () -> Unit,
    onToggleMeaning: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(CardBackground)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_arrow_back),
                    contentDescription = "返回",
                    tint = TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = title,
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(CardBackground)
                    .clickable { onToggleSearch() },
                contentAlignment = Alignment.Center
            ) {
                Text(text = "🔍", fontSize = 16.sp)
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(CardBackground)
                    .clickable { onToggleMeaning() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(
                        id = if (isMeaningVisible) R.drawable.ic_eye_visible else R.drawable.ic_eye_hidden
                    ),
                    contentDescription = "释义开关",
                    tint = if (isMeaningVisible) AccentOrange else TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * 状态筛选分段胶囊栏
 */
@Composable
private fun SegmentedStatusFilterRow(
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    val tabs = listOf("全部", "未学习", "复习中", "错误单词", "已标熟")
    val isDark = LocalAppColors.current.isDark

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        tabs.forEachIndexed { index, label ->
            val isSelected = (index == selectedIndex)
            val bgColor = if (isSelected) {
                if (isDark) WarmGold else EditorialSurfaceDark
            } else CardHighlight
            val textColor = if (isSelected) {
                if (isDark) EditorialSurfaceDark else EditorialInkOnDark
            } else TextSecondary

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(bgColor)
                    .clickable { onSelectIndex(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = textColor,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

/**
 * 单元筛选 + 排序切换控制栏 (模块三 & 模块二)
 */
@Composable
private fun ChapterFilterAndSortControlRow(
    totalChaptersCount: Int,
    selectedChaptersCount: Int,
    filteredWordsCount: Int,
    isFiltered: Boolean,
    isErrorWordsTab: Boolean = false,
    sortOrder: WordSortOrder,
    onRowClick: () -> Unit,
    onClearFilter: () -> Unit,
    onSelectSortOrder: (WordSortOrder) -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 左侧：单元筛选触发与当前结果汇总
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { onRowClick() }
                .padding(vertical = 4.dp, horizontal = 2.dp)
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_filter),
                contentDescription = null,
                tint = if (isFiltered || isErrorWordsTab) AccentOrange else Color(0xFF6B728D),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            val unitText = if (isFiltered) "已筛出 $selectedChaptersCount 个单元" else "全部 $totalChaptersCount 个单元"
            val wordText = if (isErrorWordsTab) "共 $filteredWordsCount 个错误单词" else "共 $filteredWordsCount 词"
            Text(
                text = "$unitText | $wordText",
                color = if (isFiltered || isErrorWordsTab) AccentOrange else TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(text = " ▾", color = TextMuted, fontSize = 12.sp)
        }

        // 右侧操作群：排序切换胶囊 (下拉单选) + 清除筛选
        Row(verticalAlignment = Alignment.CenterVertically) {
            var sortMenuExpanded by remember { mutableStateOf(false) }
            val sortLabel = when (sortOrder) {
                WordSortOrder.BOOK_ORIGINAL -> "1. 默认排序"
                WordSortOrder.ALPHA_ASC -> "2. A 到 Z 正序"
                WordSortOrder.ALPHA_DESC -> "3. Z 到 A 倒序"
                WordSortOrder.RANDOM_SHUFFLE -> "4. 随机排序"
            }
            Box {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isDark) Color(0xFF25293C) else Color(0xFFEEF2F6))
                        .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                        .clickable { sortMenuExpanded = true }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "$sortLabel ▾",
                        color = AccentOrange,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                    modifier = Modifier.background(CardBackground)
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                "1. 默认排序 (原书顺序)",
                                color = if (sortOrder == WordSortOrder.BOOK_ORIGINAL) AccentOrange else TextPrimary,
                                fontWeight = if (sortOrder == WordSortOrder.BOOK_ORIGINAL) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            sortMenuExpanded = false
                            onSelectSortOrder(WordSortOrder.BOOK_ORIGINAL)
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "2. A 到 Z 正序",
                                color = if (sortOrder == WordSortOrder.ALPHA_ASC) AccentOrange else TextPrimary,
                                fontWeight = if (sortOrder == WordSortOrder.ALPHA_ASC) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            sortMenuExpanded = false
                            onSelectSortOrder(WordSortOrder.ALPHA_ASC)
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "3. Z 到 A 倒序",
                                color = if (sortOrder == WordSortOrder.ALPHA_DESC) AccentOrange else TextPrimary,
                                fontWeight = if (sortOrder == WordSortOrder.ALPHA_DESC) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            sortMenuExpanded = false
                            onSelectSortOrder(WordSortOrder.ALPHA_DESC)
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "4. 随机排序",
                                color = if (sortOrder == WordSortOrder.RANDOM_SHUFFLE) AccentOrange else TextPrimary,
                                fontWeight = if (sortOrder == WordSortOrder.RANDOM_SHUFFLE) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            sortMenuExpanded = false
                            onSelectSortOrder(WordSortOrder.RANDOM_SHUFFLE)
                        }
                    )
                }
            }

            if (isFiltered) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "清除筛选",
                    color = Color(0xFFFF5252),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clickable { onClearFilter() }
                        .padding(4.dp)
                )
            }
        }
    }
}

/**
 * 单词列表项 (模块三：词性 POS 强制展示；模块四：手点发白高亮反馈)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WordRowItem(
    wordItem: WordItem,
    isMeaningVisible: Boolean,
    hideGradingRecords: Boolean = false,
    showErrorStatsBadge: Boolean = false,
    showConsecutiveCorrect: Boolean = false,
    targetConsecutiveCorrect: Int = 3,
    isPlaying: Boolean,
    isSelectedAnchor: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val wordText = wordItem.word ?: ""
    val phoneticText = (wordItem.phonetic ?: "").trim()

    // 词性提取与多词性分段清洗 (采用 DatabasePosNormalizer 高速缓存清洗，列表滚动重组 0 阻塞)
    val posSegments = remember(wordItem.word, wordItem.meaning, wordItem.pos, wordItem.partOfSpeech) {
        DatabasePosNormalizer.extractPosSegments(
            word = wordText,
            rawPos = wordItem.pos.ifBlank { wordItem.partOfSpeech },
            rawMeaning = wordItem.meaning
        )
    }

    // 手点高亮发白背景与边框 (模块四)
    val cardBackground = if (isSelectedAnchor) {
        Color.White.copy(alpha = 0.18f)
    } else {
        Color.Transparent
    }
    val cardBorder = if (isSelectedAnchor) {
        androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cardBackground)
            .then(if (cardBorder != null) Modifier.border(cardBorder, RoundedCornerShape(12.dp)) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 左侧定位指示条 (被选中为锚点时点亮为琥珀橙)
            if (isSelectedAnchor) {
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(AccentOrange)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                // 第一行：单词 + 音标
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = wordText,
                        color = if (isPlaying) AccentOrange else TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (phoneticText.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "[$phoneticText]",
                            color = TextMuted,
                            fontSize = 13.sp
                        )
                    }
                }

                // 第二行：【多词性分段胶囊】+【中文意思】规范化展示 (受 isMeaningVisible 严格控制)
                // 铁律：当隐藏释义时，连同词性胶囊一起彻底隐藏，绝不允许在隐藏中文意思时把 n./vt. 等词性露在外面！
                val hasPosOrMeaning = posSegments.any { it.pos.isNotBlank() || it.meaning.isNotBlank() }
                if (isMeaningVisible && hasPosOrMeaning) {
                    Spacer(modifier = Modifier.height(4.dp))
                    val isDark = LocalAppColors.current.isDark
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        posSegments.forEach { seg ->
                            if (seg.pos.isNotBlank() || seg.meaning.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (seg.pos.isNotBlank()) {
                                        val posTags = seg.pos.split("/").filter { it.isNotBlank() }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            posTags.forEach { singlePos ->
                                                val (posBg, posTextColor) = resolvePosPillColors(singlePos, isDark)
                                                Box(
                                                    modifier = Modifier
                                                        .wrapContentWidth(unbounded = false)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(posBg)
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "[$singlePos]",
                                                        color = posTextColor,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (seg.meaning.isNotBlank()) {
                                        if (seg.pos.isNotBlank()) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                        Text(
                                            text = seg.meaning,
                                            color = TextSecondary,
                                            fontSize = 13.sp,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 第三行：多次听写累计错题透明展示 (受【显示设置】集中调控，默认关闭隐藏)
                val wordErr = if (wordItem.wordErrorCount > 0) wordItem.wordErrorCount else wordItem.errorCount
                val totalErrors = wordErr + wordItem.meaningErrorCount + wordItem.posErrorCount
                // 单次听写最多在单个维度错 1 次，因此总听写次数的下界是各维度最大错误数而非三维度之和
                val maxDimensionErrors = maxOf(wordErr, wordItem.meaningErrorCount, wordItem.posErrorCount)
                val totalDictations = wordItem.dictationTotalCount.coerceAtLeast(maxDimensionErrors)

                if (showErrorStatsBadge && totalErrors > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val badgeColor = if (totalErrors >= 3) Color(0xFFFF4D4F) else Color(0xFFF5A623)
                        val badgeBg = if (totalErrors >= 3) Color(0x26FF4D4F) else Color(0x26F5A623)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(badgeBg)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "📊 已听 ${totalDictations} 次 | ❌ 词错 $wordErr 次 · 意错 ${wordItem.meaningErrorCount} 次 · 性错 ${wordItem.posErrorCount} 次",
                                color = badgeColor,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // 第四行：双轨自动标熟晋升与连对徽章（跨书曾标熟直入终检始终显式提示，其余受【显示设置】调控）
                val isInheritedFinalBadge = wordItem.isInheritedMasteryCheck && wordItem.studyStatus == 2
                if ((showConsecutiveCorrect || isInheritedFinalBadge) && wordItem.studyStatus != 3) {
                    val targetStreak = targetConsecutiveCorrect.coerceAtLeast(2)
                    val streak = maxOf(wordItem.seqCorrectStreak, wordItem.consecutiveCorrectCount)
                    val isDark = LocalAppColors.current.isDark
                    if (streak >= targetStreak || wordItem.isInFinalCheck || wordItem.studyStatus == 2) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (isDark) Color(0xFF0F382E) else Color(0xFFD1FAE5))
                                    .border(1.dp, if (isDark) Color(0xFF2DD4BF) else Color(0xFF10B981), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (wordItem.isInheritedMasteryCheck) "🏆 曾标熟 (直入熟词终检)" else "🎯 已全对 $streak/$targetStreak 次 (进入熟词终检)",
                                    color = if (isDark) Color(0xFF34D399) else Color(0xFF047857),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (wordItem.dailyCorrectDayStreak > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (isDark) Color(0xFF332014) else Color(0xFFFFF7ED))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .border(0.5.dp, if (isDark) Color(0xFFEA580C) else Color(0xFFFDBA74), RoundedCornerShape(4.dp))
                                ) {
                                    Text(
                                        text = "🔥 今日完成连对 ${wordItem.dailyCorrectDayStreak}/3 天",
                                        color = if (isDark) Color(0xFFFDBA74) else Color(0xFFEA580C),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    } else if (streak in 1 until targetStreak) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (isDark) Color(0xFF132F24) else Color(0xFFECFDF5))
                                    .border(1.dp, if (isDark) Color(0xFF2DD4BF).copy(alpha = 0.5f) else Color(0xFF10B981).copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "🎯 顺序连对 $streak/$targetStreak 次",
                                    color = if (isDark) Color(0xFF6EE7B7) else Color(0xFF059669),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (wordItem.dailyCorrectDayStreak > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (isDark) Color(0xFF332014) else Color(0xFFFFF7ED))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .border(0.5.dp, if (isDark) Color(0xFFEA580C) else Color(0xFFFDBA74), RoundedCornerShape(4.dp))
                                ) {
                                    Text(
                                        text = "🔥 今日完成连对 ${wordItem.dailyCorrectDayStreak}/3 天",
                                        color = if (isDark) Color(0xFFFDBA74) else Color(0xFFEA580C),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    } else if (wordItem.dailyCorrectDayStreak > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isDark) Color(0xFF332014) else Color(0xFFFFF7ED))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .border(0.5.dp, if (isDark) Color(0xFFEA580C) else Color(0xFFFDBA74), RoundedCornerShape(4.dp))
                        ) {
                            Text(
                                text = "🔥 今日完成连对 ${wordItem.dailyCorrectDayStreak}/3 天",
                                color = if (isDark) Color(0xFFFDBA74) else Color(0xFFEA580C),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if (isPlaying) {
                Text(text = "🔊", fontSize = 16.sp)
            }
        }
    }

    HorizontalDivider(thickness = 0.5.dp, color = CardBorder)
}

/**
 * 底部悬浮毛玻璃胶囊工具栏
 */
@Composable
private fun FloatingBottomCapsuleBar(
    modifier: Modifier = Modifier,
    onDictationClick: () -> Unit,
    onExportClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .shadow(16.dp, RoundedCornerShape(29.dp)),
        shape = RoundedCornerShape(29.dp),
        color = CardBackground,
        border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            // 开始听写按钮
            val isDark = LocalAppColors.current.isDark
            val primaryBtnBg = if (isDark) WarmGold else EditorialSurfaceDark
            val primaryBtnFg = if (isDark) EditorialSurfaceDark else EditorialInkOnDark
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(primaryBtnBg)
                    .clickable { onDictationClick() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_dictation_pen),
                    contentDescription = null,
                    tint = primaryBtnFg,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "开始听写",
                    color = primaryBtnFg,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            // 导出当前 TXT 按钮
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(CardHighlight)
                    .border(1.dp, CardBorder, RoundedCornerShape(22.dp))
                    .clickable { onExportClick() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_export_doc),
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "导出 TXT",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

private fun resolvePosPillColors(posTag: String, isDark: Boolean): Pair<Color, Color> {
    return when (posTag.trim().lowercase()) {
        "n." -> if (isDark) Color(0xFF1E3A5F) to Color(0xFF60A5FA) else Color(0xFFDBEAFE) to Color(0xFF1D4ED8)
        "v.", "vt.", "vi.", "aux." -> if (isDark) Color(0xFF064E3B) to Color(0xFF34D399) else Color(0xFFD1FAE5) to Color(0xFF047857)
        "adj.", "a." -> if (isDark) Color(0xFF3B1F5E) to Color(0xFFC084FC) else Color(0xFFF3E8FF) to Color(0xFF7E22CE)
        "adv.", "ad." -> if (isDark) Color(0xFF134E4A) to Color(0xFF2DD4BF) else Color(0xFFCCFBF1) to Color(0xFF0F766E)
        "prep.", "conj.", "pron.", "art.", "num.", "int." -> if (isDark) Color(0xFF3F2E18) to Color(0xFFFBBF24) else Color(0xFFFEF3C7) to Color(0xFFB45309)
        "phr." -> if (isDark) Color(0xFF3B2618) to AccentOrange else Color(0xFFFFEDD5) to Color(0xFFC2410C)
        else -> if (isDark) Color(0xFF2E334D) to AccentOrange else Color(0xFFE2E8F0) to Color(0xFF475569)
    }
}

