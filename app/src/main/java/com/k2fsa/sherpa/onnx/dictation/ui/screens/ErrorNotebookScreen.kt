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
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.ErrorBatchRecord
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.DictationHistoryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ErrorFilterType(val label: String) {
    ALL("全部错题"),
    SPELL("仅拼写错"),
    MEANING_POS("仅释义/词性错"),
    BLANK("未写出")
}

private data class ErrorNotebookPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val elevated: Color,
    val border: Color,
    val popoverBorder: Color,
    val ink: Color,
    val inkSec: Color,
    val inkMuted: Color,
    val gold: Color,
    val goldSoft: Color,
    val goldBorder: Color,
    val primaryBg: Color,
    val primaryInk: Color,
    val err: Color,
    val errBg: Color,
    val errBorder: Color,
    val scrim: Color,
    val posNBg: Color, val posNFg: Color,
    val posVBg: Color, val posVFg: Color,
    val posAdjBg: Color, val posAdjFg: Color,
    val posAdvBg: Color, val posAdvFg: Color,
    val posPhrBg: Color, val posPhrFg: Color,
    val posMixBg: Color, val posMixFg: Color
)

private fun errorNotebookPalette(isDark: Boolean): ErrorNotebookPalette = if (isDark) {
    ErrorNotebookPalette(
        isDark = true,
        bg = Color(0xFF121110),
        surface = Color(0xFF1A1816),
        elevated = Color(0xFF23201D),
        border = Color(0xFF2D2A26),
        popoverBorder = Color(0xFF3B3731),
        ink = Color(0xFFF2EFE9),
        inkSec = Color(0xFF9E988E),
        inkMuted = Color(0xFF6E6961),
        gold = Color(0xFFCFA04E),
        goldSoft = Color(0xFF262015),
        goldBorder = Color(0xFF4D3D22),
        primaryBg = Color(0xFFCFA04E),
        primaryInk = Color(0xFF121110),
        err = Color(0xFFE26D60),
        errBg = Color(0xFFE26D60).copy(alpha = 0.14f),
        errBorder = Color(0xFFE26D60).copy(alpha = 0.28f),
        scrim = Color.Black.copy(alpha = 0.68f),
        posNBg = Color(0xFF2D1F1D), posNFg = Color(0xFFDF8374),
        posVBg = Color(0xFF1C2B22), posVFg = Color(0xFF6FBD91),
        posAdjBg = Color(0xFF1D2733), posAdjFg = Color(0xFF7CAEE0),
        posAdvBg = Color(0xFF2E2719), posAdvFg = Color(0xFFD9AE5B),
        posPhrBg = Color(0xFF292030), posPhrFg = Color(0xFFB58DD0),
        posMixBg = Color(0xFF262320), posMixFg = Color(0xFF9E988E)
    )
} else {
    ErrorNotebookPalette(
        isDark = false,
        bg = Color(0xFFF7F4EE),
        surface = Color(0xFFFFFFFF),
        elevated = Color(0xFFEFEAE0),
        border = Color(0xFFE4DED2),
        popoverBorder = Color(0xFFD6CFC1),
        ink = Color(0xFF161513),
        inkSec = Color(0xFF6E6A63),
        inkMuted = Color(0xFF9B958C),
        gold = Color(0xFFB88635),
        goldSoft = Color(0xFFF7EFE0),
        goldBorder = Color(0xFFE2CCA5),
        primaryBg = Color(0xFF161513),
        primaryInk = Color(0xFFF7F4EE),
        err = Color(0xFFB4382C),
        errBg = Color(0xFFB4382C).copy(alpha = 0.10f),
        errBorder = Color(0xFFB4382C).copy(alpha = 0.24f),
        scrim = Color(0xFF161513).copy(alpha = 0.40f),
        posNBg = Color(0xFFF6E9E6), posNFg = Color(0xFF9B4335),
        posVBg = Color(0xFFE7F0EA), posVFg = Color(0xFF2E6A4A),
        posAdjBg = Color(0xFFE8EEF5), posAdjFg = Color(0xFF335C85),
        posAdvBg = Color(0xFFF5EFE0), posAdvFg = Color(0xFF8A651F),
        posPhrBg = Color(0xFFF0EAF4), posPhrFg = Color(0xFF6B4484),
        posMixBg = Color(0xFFEFEAE0), posMixFg = Color(0xFF6E6A63)
    )
}

private data class ResolvedErrorEntry(
    val key: String,
    val item: WordItem,
    val normPos: String,
    val normMeaning: String,
    val rawWrongSpell: String,
    val highlightTarget: String,
    val rawWrongPos: String,
    val rawWrongMeaning: String,
    val isBlank: Boolean,
    val hasSpellError: Boolean,
    val hasMeaningOrPosError: Boolean,
    val histCount: Int
)

private data class ResolvedBatchGroup(
    val batch: ErrorBatchRecord,
    val timeLabel: String,
    val entries: List<ResolvedErrorEntry>
)

private fun buildResolvedEntry(
    key: String,
    item: WordItem,
    normPos: String,
    normMeaning: String,
    wrongSpell: String,
    highlightTarget: String,
    wrongPos: String,
    wrongMeaning: String
): ResolvedErrorEntry {
    val cleanSpell = wrongSpell.trim()
    val cleanWrongPos = wrongPos.trim()
    val cleanWrongMeaning = wrongMeaning.trim()
    val isSpellUnwritten = isUnwrittenToken(cleanSpell)
    val hasSpellError = !isSpellUnwritten && cleanSpell != "未写出"
    val validWrongPos = if (cleanWrongPos.isNotBlank() && !isUnwrittenToken(cleanWrongPos)) cleanWrongPos else ""
    val validWrongMeaning = if (cleanWrongMeaning.isNotBlank() && !isUnwrittenToken(cleanWrongMeaning)) cleanWrongMeaning else ""
    val hasMeaningOrPosError = validWrongPos.isNotEmpty() || validWrongMeaning.isNotEmpty()
    val isBlank = !hasSpellError && !hasMeaningOrPosError
    val displayPos = when {
        normPos.isNotBlank() -> normPos
        item.word.trim().contains(" ") -> "phr."
        else -> ""
    }
    val wordErr = if (item.wordErrorCount > 0) item.wordErrorCount else item.errorCount
    val histCount = (wordErr + item.meaningErrorCount + item.posErrorCount).coerceAtLeast(1)

    return ResolvedErrorEntry(
        key = key,
        item = item,
        normPos = displayPos,
        normMeaning = normMeaning,
        rawWrongSpell = if (hasSpellError) cleanSpell else "",
        highlightTarget = highlightTarget.trim(),
        rawWrongPos = validWrongPos,
        rawWrongMeaning = validWrongMeaning,
        isBlank = isBlank,
        hasSpellError = hasSpellError,
        hasMeaningOrPosError = hasMeaningOrPosError,
        histCount = histCount
    )
}

private fun ResolvedErrorEntry.matches(filterType: ErrorFilterType, query: String): Boolean {
    when (filterType) {
        ErrorFilterType.ALL -> Unit
        ErrorFilterType.SPELL -> if (!hasSpellError) return false
        ErrorFilterType.MEANING_POS -> if (!hasMeaningOrPosError) return false
        ErrorFilterType.BLANK -> if (!isBlank) return false
    }
    val q = query.trim().lowercase()
    if (q.isEmpty()) return true
    if (item.word.lowercase().contains(q)) return true
    if (normMeaning.lowercase().contains(q)) return true
    if (normPos.lowercase().contains(q)) return true
    if (rawWrongSpell.lowercase().contains(q)) return true
    if (rawWrongPos.lowercase().contains(q)) return true
    if (rawWrongMeaning.lowercase().contains(q)) return true
    if (isBlank && "未写出".contains(q)) return true
    return false
}

/**
 * 错题集合 · Style 06（虚线双列）极简纯扁平重构版
 */
@Composable
fun ErrorNotebookScreen(
    repository: WordbookRepository,
    onBack: () -> Unit,
    onStartDictation: (DictationConfig, List<WordItem>, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalAppColors.current.isDark
    val palette = remember(isDark) { errorNotebookPalette(isDark) }

    val currentWb by repository.currentWordbookFlow.collectAsState()
    val currentWbId = currentWb?.id ?: ""

    // 0: 今日错题, 1: 历史累计
    var selectedTab by remember { mutableIntStateOf(0) }

    // 搜索与筛选
    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showFilterMenu by remember { mutableStateOf(false) }
    var filterType by remember { mutableStateOf(ErrorFilterType.ALL) }

    // 今日批次 & 历史错词
    val errorBatches by DictationHistoryRepository.errorBatchesFlow.collectAsState()
    val todayBatches = remember(errorBatches) {
        DictationHistoryRepository.getTodayErrorBatches().sortedByDescending { it.timestamp }
    }

    var historicalErrorWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var resolvedTodayGroups by remember { mutableStateOf<List<ResolvedBatchGroup>>(emptyList()) }
    var resolvedHistoryEntries by remember { mutableStateOf<List<ResolvedErrorEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    // 批次勾选（默认全选）与折叠（默认仅展开最新 2 批，较早批次收起）
    var selectedBatchIds by remember(todayBatches) {
        mutableStateOf(todayBatches.map { it.id }.toSet())
    }
    var collapsedBatchIds by remember(todayBatches) {
        mutableStateOf(todayBatches.drop(2).map { it.id }.toSet())
    }

    // 朗读高亮动画状态
    var speakingKey by remember { mutableStateOf<String?>(null) }
    var speakJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        onDispose { speakJob?.cancel() }
    }

    fun triggerSpeak(entryKey: String, wordText: String) {
        speakJob?.cancel()
        speakingKey = entryKey
        speakJob = scope.launch {
            try {
                SherpaTtsEngineManager.speakWithFallback(context, wordText)
            } catch (_: Exception) {
            } finally {
                if (speakingKey == entryKey) {
                    speakingKey = null
                }
            }
        }
    }

    // 后台线程统一解析词性与错因快照，避免滑动帧内同步查库
    LaunchedEffect(currentWbId, todayBatches) {
        isLoading = true
        val historyList = if (currentWbId.isNotBlank()) {
            repository.getErrorWords(currentWbId)
        } else {
            emptyList()
        }
        val (groups, histResolved) = withContext(Dispatchers.IO) {
            val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
            val histByWord = historyList.associateBy { it.word.trim().lowercase() }

            val computedGroups = todayBatches.map { batch ->
                val batchMap = try {
                    LexiconSqliteEngine.getErrorBatchItemsMap(batch.id)
                } catch (_: Exception) {
                    emptyMap()
                }
                val entries = batch.errorWords.mapIndexed { idx, rawWord ->
                    val cleanWord = rawWord.trim()
                    val key = cleanWord.lowercase()
                    val historyItem = histByWord[key]
                    val snapshot = batchMap[key]
                    val dbLookup = try {
                        LexiconSqliteEngine.lookupSync(cleanWord)
                    } catch (_: Exception) {
                        null
                    }

                    val baseItem = historyItem ?: WordItem(word = cleanWord)
                    val rawPos = baseItem.pos.ifBlank { baseItem.partOfSpeech.ifBlank { dbLookup?.pos ?: "" } }
                    val rawMeaning = baseItem.meaning.ifBlank { dbLookup?.meaningZh ?: "" }

                    val resolvedWrongSpell = listOf(
                        snapshot?.wrongSpelling ?: "",
                        historyItem?.lastWrongSpelling ?: "",
                        dbLookup?.lastWrongSpelling ?: ""
                    ).firstOrNull { it.isNotBlank() } ?: ""

                    val resolvedHighlight = listOf(
                        snapshot?.highlightBoldPart ?: "",
                        historyItem?.highlightBoldPart ?: "",
                        dbLookup?.highlightBoldPart ?: ""
                    ).firstOrNull { it.isNotBlank() } ?: ""

                    val resolvedWrongPos = listOf(
                        snapshot?.wrongPos ?: "",
                        historyItem?.lastWrongPos ?: "",
                        dbLookup?.lastWrongPos ?: ""
                    ).firstOrNull { it.isNotBlank() } ?: ""

                    val resolvedWrongMeaning = listOf(
                        snapshot?.wrongMeaning ?: "",
                        historyItem?.lastWrongMeaning ?: "",
                        dbLookup?.lastWrongMeaning ?: ""
                    ).firstOrNull { it.isNotBlank() } ?: ""

                    val mergedItem = baseItem.copy(
                        pos = rawPos,
                        partOfSpeech = rawPos,
                        meaning = rawMeaning,
                        lastWrongSpelling = resolvedWrongSpell,
                        highlightBoldPart = resolvedHighlight,
                        lastWrongPos = resolvedWrongPos,
                        lastWrongMeaning = resolvedWrongMeaning,
                        wordErrorCount = if ((historyItem?.wordErrorCount ?: 0) > 0) historyItem!!.wordErrorCount else 1
                    )
                    val norm = DatabasePosNormalizer.normalizeWordItem(mergedItem, dbLookupFallback = false)

                    buildResolvedEntry(
                        key = "today_${batch.id}_${idx}_$key",
                        item = mergedItem,
                        normPos = norm.pos,
                        normMeaning = norm.meaning,
                        wrongSpell = resolvedWrongSpell,
                        highlightTarget = resolvedHighlight,
                        wrongPos = resolvedWrongPos,
                        wrongMeaning = resolvedWrongMeaning
                    )
                }
                ResolvedBatchGroup(
                    batch = batch,
                    timeLabel = fmt.format(Date(batch.timestamp)),
                    entries = entries
                )
            }

            val computedHist = historyList.mapIndexed { idx, item ->
                val norm = DatabasePosNormalizer.normalizeWordItem(item, dbLookupFallback = false)
                buildResolvedEntry(
                    key = "hist_${item.id}_$idx",
                    item = item,
                    normPos = norm.pos,
                    normMeaning = norm.meaning,
                    wrongSpell = item.lastWrongSpelling,
                    highlightTarget = item.highlightBoldPart,
                    wrongPos = item.lastWrongPos,
                    wrongMeaning = item.lastWrongMeaning
                )
            }.sortedByDescending { it.histCount }

            computedGroups to computedHist
        }

        historicalErrorWords = historyList
        resolvedTodayGroups = groups
        resolvedHistoryEntries = histResolved
        isLoading = false
    }

    // 今日总去重词数（不受批次取消勾选影响，仅作 Tab 标题统计）
    val todayUniqueTotalCount = remember(resolvedTodayGroups) {
        resolvedTodayGroups
            .flatMap { it.entries }
            .map { it.item.word.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()
            .size
    }

    // 当前筛选后的今日批次列表
    val filteredTodayGroups = remember(resolvedTodayGroups, filterType, searchQuery) {
        val hasQueryOrFilter = filterType != ErrorFilterType.ALL || searchQuery.trim().isNotEmpty()
        resolvedTodayGroups.mapNotNull { group ->
            val filtered = group.entries.filter { it.matches(filterType, searchQuery) }
            if (hasQueryOrFilter && filtered.isEmpty()) null
            else group.copy(entries = filtered)
        }
    }

    // 当前选中的今日去重词条（遵循当前筛选与搜索条件）
    val selectedTodayFilteredEntries = remember(filteredTodayGroups, selectedBatchIds) {
        val seen = mutableSetOf<String>()
        val result = mutableListOf<ResolvedErrorEntry>()
        filteredTodayGroups.forEach { group ->
            if (selectedBatchIds.contains(group.batch.id)) {
                group.entries.forEach { entry ->
                    val wKey = entry.item.word.trim().lowercase()
                    if (wKey.isNotEmpty() && seen.add(wKey)) {
                        result.add(entry)
                    }
                }
            }
        }
        result
    }

    // 当前筛选后的历史累计列表
    val filteredHistoryEntries = remember(resolvedHistoryEntries, filterType, searchQuery) {
        resolvedHistoryEntries.filter { it.matches(filterType, searchQuery) }
    }

    val activeEntries = if (selectedTab == 0) selectedTodayFilteredEntries else filteredHistoryEntries

    // 底栏弹窗状态（纯英文听写抽屉 & 导出 TXT 抽屉）
    var showDictationSheet by remember { mutableStateOf(false) }
    var dictContentFilter by remember { mutableIntStateOf(DictationConfig.FILTER_ALL) }
    var dictIntervalSec by remember { mutableIntStateOf(2) }

    var showExportSheet by remember { mutableStateOf(false) }
    var pendingExportText by remember { mutableStateOf("") }

    BackHandler {
        when {
            showDictationSheet -> showDictationSheet = false
            showExportSheet -> showExportSheet = false
            showFilterMenu -> showFilterMenu = false
            else -> onBack()
        }
    }

    val exportTextPreview = remember(activeEntries) {
        activeEntries.mapIndexed { idx, entry ->
            val num = (idx + 1).toString().padStart(2, '0')
            val posTag = if (entry.normPos.isNotBlank()) " [${entry.normPos}]" else ""
            val cnPart = if (entry.normMeaning.isNotBlank()) " ${entry.normMeaning}" else ""
            val rightTrace = if (entry.isBlank) {
                "未写出"
            } else {
                listOf(
                    entry.rawWrongSpell,
                    listOf(entry.rawWrongPos, entry.rawWrongMeaning).filter { it.isNotBlank() }.joinToString(" ")
                ).filter { it.isNotBlank() }.joinToString(" / ")
            }
            "$num. ${entry.item.word}$posTag$cnPart  |  $rightTrace"
        }.joinToString("\n")
    }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            val content = pendingExportText
            scope.launch(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        BufferedWriter(OutputStreamWriter(os, StandardCharsets.UTF_8)).use { writer ->
                            writer.write(content)
                            writer.newLine()
                        }
                    }
                    withContext(Dispatchers.Main) {
                        showExportSheet = false
                        Toast.makeText(context, "已导出错题文本 (.txt)", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "导出失败: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val latestBatchId = todayBatches.firstOrNull()?.id
    val isOnlyLatestSelected = latestBatchId != null && selectedBatchIds.size == 1 && selectedBatchIds.contains(latestBatchId)
    val isAllSelected = todayBatches.isNotEmpty() && selectedBatchIds.size == todayBatches.size

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ==================== 1. 顶部导航栏 (52.dp) ====================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircleOutlineIconBtn(
                            palette = palette,
                            isActive = false,
                            hasBadgeDot = false,
                            onClick = onBack
                        ) { iconColor ->
                            BackChevronVector(color = iconColor)
                        }
                        Text(
                            text = "错题集合",
                            color = palette.ink,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.2.sp
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircleOutlineIconBtn(
                            palette = palette,
                            isActive = isSearchOpen,
                            hasBadgeDot = false,
                            onClick = { isSearchOpen = !isSearchOpen }
                        ) { iconColor ->
                            SearchGlassVector(color = iconColor)
                        }

                        Box {
                            CircleOutlineIconBtn(
                                palette = palette,
                                isActive = showFilterMenu,
                                hasBadgeDot = filterType != ErrorFilterType.ALL,
                                onClick = { showFilterMenu = !showFilterMenu }
                            ) { iconColor ->
                                FilterLinesVector(color = iconColor)
                            }

                            if (showFilterMenu) {
                                val offsetY = with(LocalDensity.current) { 40.dp.roundToPx() }
                                Popup(
                                    alignment = Alignment.TopEnd,
                                    offset = IntOffset(0, offsetY),
                                    onDismissRequest = { showFilterMenu = false },
                                    properties = PopupProperties(focusable = true)
                                ) {
                                    Surface(
                                        modifier = Modifier.width(168.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        color = palette.surface,
                                        border = BorderStroke(1.dp, palette.popoverBorder),
                                        shadowElevation = 0.dp
                                    ) {
                                        Column(modifier = Modifier.padding(4.dp)) {
                                            ErrorFilterType.entries.forEach { option ->
                                                val selected = filterType == option
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(if (selected) palette.goldSoft else Color.Transparent)
                                                        .clickable {
                                                            filterType = option
                                                            showFilterMenu = false
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = option.label,
                                                        color = if (selected) palette.gold else palette.inkSec,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                                    )
                                                    if (selected) {
                                                        CheckVector(color = palette.gold, sizeDp = 13.dp, strokeDp = 2.dp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ==================== 内联可折叠搜索框 ====================
            AnimatedVisibility(
                visible = isSearchOpen,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                InlineFlatSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    palette = palette,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
                )
            }

            // ==================== 2. 主视图切换胶囊 (36.dp) ====================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.elevated)
                        .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    SegmentedViewTab(
                        title = "今日错题",
                        countText = "(${todayUniqueTotalCount})",
                        selected = selectedTab == 0,
                        palette = palette,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedTab = 0 }
                    )
                    SegmentedViewTab(
                        title = "历史累计",
                        countText = "(${resolvedHistoryEntries.size})",
                        selected = selectedTab == 1,
                        palette = palette,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedTab = 1 }
                    )
                }
            }

            // ==================== 3. 今日视图工具条 (32.dp) ====================
            if (selectedTab == 0) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.border))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(32.dp)
                            .background(palette.bg)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            UtilityPillButton(
                                label = "仅最新批次",
                                active = isOnlyLatestSelected,
                                palette = palette,
                                onClick = {
                                    if (latestBatchId != null) {
                                        selectedBatchIds = setOf(latestBatchId)
                                        collapsedBatchIds = todayBatches.drop(1).map { it.id }.toSet()
                                    }
                                }
                            )
                            UtilityPillButton(
                                label = "全选批次",
                                active = isAllSelected,
                                palette = palette,
                                onClick = {
                                    selectedBatchIds = todayBatches.map { it.id }.toSet()
                                }
                            )
                        }

                        Text(
                            text = "已选 ${activeEntries.size} 词",
                            color = palette.inkSec,
                            fontSize = 11.5.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.border))
                }
            } else {
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.border))
            }

            // ==================== 4. 错题双列列表 (06 虚线双列) ====================
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(palette.bg)
            ) {
                when {
                    isLoading && resolvedTodayGroups.isEmpty() && resolvedHistoryEntries.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                color = palette.gold,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    selectedTab == 0 -> {
                        if (todayBatches.isEmpty()) {
                            EmptyErrorState(
                                title = "今日暂无错题批次",
                                subtitle = "听写后上传批改 TXT，错词将按批次归档于此",
                                palette = palette
                            )
                        } else if (filteredTodayGroups.isEmpty()) {
                            EmptyErrorState(
                                title = "当前筛选条件下暂无错题",
                                subtitle = null,
                                palette = palette
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 12.dp)
                            ) {
                                filteredTodayGroups.forEachIndexed { groupIdx, group ->
                                    val batchId = group.batch.id
                                    val isChecked = selectedBatchIds.contains(batchId)
                                    val isCollapsed = collapsedBatchIds.contains(batchId)

                                    item(key = "rail_$batchId", contentType = "batch_rail") {
                                        SwissBatchHeaderRail(
                                            batchTitle = "第 ${group.batch.batchIndexToday} 次听写",
                                            timeLabel = group.timeLabel,
                                            wordCount = group.entries.size,
                                            checked = isChecked,
                                            collapsed = isCollapsed,
                                            palette = palette,
                                            onToggleCheck = {
                                                selectedBatchIds = if (isChecked) {
                                                    selectedBatchIds - batchId
                                                } else {
                                                    selectedBatchIds + batchId
                                                }
                                            },
                                            onToggleCollapse = {
                                                collapsedBatchIds = if (isCollapsed) {
                                                    collapsedBatchIds - batchId
                                                } else {
                                                    collapsedBatchIds + batchId
                                                }
                                            }
                                        )
                                    }

                                    if (!isCollapsed) {
                                        items(
                                            items = group.entries,
                                            key = { it.key },
                                            contentType = { "style06_card" }
                                        ) { entry ->
                                            val isFirstInGroup = group.entries.firstOrNull()?.key == entry.key
                                            val isLastInGroup = group.entries.lastOrNull()?.key == entry.key
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(
                                                        start = 12.dp,
                                                        end = 12.dp,
                                                        top = if (isFirstInGroup) 8.dp else 4.dp,
                                                        bottom = if (isLastInGroup) {
                                                            if (groupIdx == filteredTodayGroups.lastIndex) 4.dp else 8.dp
                                                        } else 4.dp
                                                    )
                                            ) {
                                                DashedTwoColErrorCard(
                                                    entry = entry,
                                                    palette = palette,
                                                    showHistFreq = false,
                                                    isSpeaking = speakingKey == entry.key,
                                                    onSpeak = { triggerSpeak(entry.key, entry.item.word) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        if (resolvedHistoryEntries.isEmpty()) {
                            EmptyErrorState(
                                title = "词书中暂无历史错词记录",
                                subtitle = null,
                                palette = palette
                            )
                        } else if (filteredHistoryEntries.isEmpty()) {
                            EmptyErrorState(
                                title = "当前筛选条件下暂无历史错题",
                                subtitle = null,
                                palette = palette
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(
                                    items = filteredHistoryEntries,
                                    key = { it.key },
                                    contentType = { "style06_hist_card" }
                                ) { entry ->
                                    DashedTwoColErrorCard(
                                        entry = entry,
                                        palette = palette,
                                        showHistFreq = true,
                                        isSpeaking = speakingKey == entry.key,
                                        onSpeak = { triggerSpeak(entry.key, entry.item.word) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ==================== 5. 底部纯平操作栏 (56.dp) ====================
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bg)
                    .navigationBarsPadding()
            ) {
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.border))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val hasActive = activeEntries.isNotEmpty()
                    FlatPillActionButton(
                        text = "听写错词 (${activeEntries.size})",
                        enabled = hasActive,
                        isPrimary = true,
                        palette = palette,
                        modifier = Modifier.weight(1.3f),
                        onClick = {
                            showFilterMenu = false
                            showDictationSheet = true
                        }
                    ) { iconColor ->
                        PlayTriangleVector(color = iconColor)
                    }

                    FlatPillActionButton(
                        text = "导出 TXT",
                        enabled = hasActive,
                        isPrimary = false,
                        palette = palette,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            showFilterMenu = false
                            pendingExportText = exportTextPreview
                            showExportSheet = true
                        }
                    ) { iconColor ->
                        DownloadArrowVector(color = iconColor)
                    }
                }
            }
        }

        // ==================== 纯英文听写设置抽屉（无“听释义”） ====================
        if (showDictationSheet) {
            val payloadItems = activeEntries.map { it.item }
            val filteredDictItems = when (dictContentFilter) {
                DictationConfig.FILTER_WORDS_ONLY -> payloadItems.filter { !it.word.trim().contains(" ") }
                DictationConfig.FILTER_PHRASES_ONLY -> payloadItems.filter { it.word.trim().contains(" ") }
                else -> payloadItems
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showDictationSheet = false }
            ) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {},
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.border),
                    shadowElevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "听写设置",
                                color = palette.ink,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            SheetCloseCircleBtn(palette = palette, onClick = { showDictationSheet = false })
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "英文听写范围",
                                color = palette.inkSec,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val scopes = listOf(
                                    DictationConfig.FILTER_ALL to "全部错词",
                                    DictationConfig.FILTER_WORDS_ONLY to "仅单词",
                                    DictationConfig.FILTER_PHRASES_ONLY to "仅短语"
                                )
                                scopes.forEach { (valCode, label) ->
                                    SheetOptionChip(
                                        label = label,
                                        selected = dictContentFilter == valCode,
                                        palette = palette,
                                        modifier = Modifier.weight(1f),
                                        onClick = { dictContentFilter = valCode }
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "播放间隔",
                                color = palette.inkSec,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(2, 4, 6, 8).forEach { sec ->
                                    SheetOptionChip(
                                        label = "${sec}秒",
                                        selected = dictIntervalSec == sec,
                                        palette = palette,
                                        modifier = Modifier.weight(1f),
                                        onClick = { dictIntervalSec = sec }
                                    )
                                }
                            }
                        }

                        val canStart = filteredDictItems.isNotEmpty()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .alpha(if (canStart) 1f else 0.34f)
                                .clip(CircleShape)
                                .background(palette.primaryBg)
                                .border(1.dp, palette.primaryBg, CircleShape)
                                .clickable(enabled = canStart) {
                                    showDictationSheet = false
                                    val config = DictationConfig(
                                        mode = 0,
                                        repeatCount = 2,
                                        intervalSeconds = dictIntervalSec,
                                        autoPlayNext = true,
                                        adaptiveInterval = true,
                                        contentFilter = dictContentFilter
                                    )
                                    val title = if (selectedTab == 0) "今日错题复习" else "错与记错词重默"
                                    onStartDictation(config, filteredDictItems, title)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "开始听写 (${filteredDictItems.size} 词)",
                                color = palette.primaryInk,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // ==================== 导出 TXT 纯平抽屉 ====================
        if (showExportSheet) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showExportSheet = false }
            ) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {},
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.border),
                    shadowElevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "导出错词 TXT (${activeEntries.size} 词)",
                                color = palette.ink,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            SheetCloseCircleBtn(palette = palette, onClick = { showExportSheet = false })
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.bg)
                                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = pendingExportText,
                                color = palette.ink,
                                fontSize = 11.5.sp,
                                lineHeight = 18.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .background(palette.primaryBg)
                                    .border(1.dp, palette.primaryBg, CircleShape)
                                    .clickable {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("error_words", pendingExportText))
                                        Toast.makeText(context, "已复制错词文本", Toast.LENGTH_SHORT).show()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "一键复制",
                                    color = palette.primaryInk,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .background(palette.surface)
                                    .border(1.dp, palette.border, CircleShape)
                                    .clickable {
                                        val prefix = if (selectedTab == 0) "今日错题" else "历史错词"
                                        exportTxtLauncher.launch("${prefix}_${activeEntries.size}词.txt")
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "下载 .txt",
                                    color = palette.ink,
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
}

// ============================================================================
// STYLE 06 (虚线双列) CARD & SWISS FLAT COMPONENTS
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DashedTwoColErrorCard(
    entry: ResolvedErrorEntry,
    palette: ErrorNotebookPalette,
    showHistFreq: Boolean,
    isSpeaking: Boolean,
    onSpeak: () -> Unit
) {
    val cardShape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(cardShape)
            .background(palette.surface)
            .border(1.dp, palette.border, cardShape)
    ) {
        // 左列 54%: 英文 + 14.dp 迷你喇叭 + 低饱和 5 色词性标签 + 中文释义
        Column(
            modifier = Modifier
                .weight(0.54f)
                .fillMaxHeight()
                .clickable { onSpeak() }
                .padding(start = 12.dp, top = 10.dp, end = 10.dp, bottom = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = entry.item.word,
                    color = if (isSpeaking) palette.gold else palette.ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 19.5.sp,
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable { onSpeak() },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSpeaking) {
                        AnimatedThreeBarWave(color = palette.gold)
                    } else {
                        MiniSpeakerVector(color = palette.inkMuted)
                    }
                }
            }

            if (entry.normPos.isNotBlank() || entry.normMeaning.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (entry.normPos.isNotBlank()) {
                        PosSemanticPill(pos = entry.normPos, palette = palette)
                    }
                    if (entry.normMeaning.isNotBlank()) {
                        Text(
                            text = entry.normMeaning,
                            color = palette.inkSec,
                            fontSize = 12.5.sp,
                            lineHeight = 17.5.sp
                        )
                    }
                }
            }
        }

        // 中缝 1.dp 垂直虚线
        Canvas(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
        ) {
            drawLine(
                color = palette.border,
                start = Offset(size.width / 2f, 0f),
                end = Offset(size.width / 2f, size.height),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f)
            )
        }

        // 右列 46%: 错迹直陈（零前缀、零粉条、零累计字样）
        Box(
            modifier = Modifier
                .weight(0.46f)
                .fillMaxHeight()
        ) {
            if (showHistFreq) {
                Text(
                    text = "×${entry.histCount}",
                    color = palette.inkMuted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 7.dp, end = 9.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 7.dp, end = 7.dp)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(palette.err.copy(alpha = 0.60f))
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth()
                    .padding(
                        start = 10.dp,
                        top = 10.dp,
                        end = if (showHistFreq) 28.dp else 14.dp,
                        bottom = 10.dp
                    ),
                verticalArrangement = Arrangement.Center
            ) {
                if (entry.isBlank) {
                    UnwrittenDashedBadge(palette = palette)
                } else {
                    if (entry.hasSpellError) {
                        val spellStyled = remember(entry.item.word, entry.rawWrongSpell, entry.highlightTarget, palette.err) {
                            buildHighlightedWrongSpellingWithTarget(
                                correct = entry.item.word,
                                wrong = entry.rawWrongSpell,
                                highlightTarget = entry.highlightTarget,
                                normalColor = palette.err,
                                boldColor = palette.err
                            )
                        }
                        Text(
                            text = spellStyled,
                            fontSize = 13.5.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 18.sp
                        )
                    }
                    if (entry.hasMeaningOrPosError) {
                        if (entry.hasSpellError) {
                            Spacer(modifier = Modifier.height(3.dp))
                        }
                        val subText = remember(entry.rawWrongPos, entry.rawWrongMeaning) {
                            listOf(entry.rawWrongPos, entry.rawWrongMeaning)
                                .filter { it.isNotBlank() }
                                .joinToString(" ")
                        }
                        Text(
                            text = subText,
                            color = palette.err,
                            fontSize = 12.5.sp,
                            lineHeight = 17.5.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PosSemanticPill(pos: String, palette: ErrorNotebookPalette) {
    val lower = pos.lowercase()
    val (bg, fg) = when {
        lower.contains("/") -> palette.posMixBg to palette.posMixFg
        lower.contains("phr") -> palette.posPhrBg to palette.posPhrFg
        lower.contains("adj") -> palette.posAdjBg to palette.posAdjFg
        lower.contains("adv") -> palette.posAdvBg to palette.posAdvFg
        lower.contains("v") -> palette.posVBg to palette.posVFg
        else -> palette.posNBg to palette.posNFg
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(bg)
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Text(
            text = pos,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun UnwrittenDashedBadge(palette: ErrorNotebookPalette) {
    Box(modifier = Modifier.padding(vertical = 1.dp)) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRoundRect(
                color = palette.errBorder,
                topLeft = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
                size = Size(size.width - 1.dp.toPx(), size.height - 1.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                style = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()), 0f)
                )
            )
        }
        Text(
            text = "未写出",
            color = palette.err.copy(alpha = 0.80f),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun SwissBatchHeaderRail(
    batchTitle: String,
    timeLabel: String,
    wordCount: Int,
    checked: Boolean,
    collapsed: Boolean,
    palette: ErrorNotebookPalette,
    onToggleCheck: () -> Unit,
    onToggleCollapse: () -> Unit
) {
    val chevRotation by animateFloatAsState(
        targetValue = if (collapsed) -90f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "batchChevron"
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(palette.elevated)
                .clickable { onToggleCollapse() }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (checked) palette.gold else palette.surface)
                        .border(
                            width = 1.5.dp,
                            color = if (checked) palette.gold else palette.inkMuted,
                            shape = RoundedCornerShape(4.dp)
                        )
                        .clickable { onToggleCheck() },
                    contentAlignment = Alignment.Center
                ) {
                    if (checked) {
                        CheckVector(color = Color.White, sizeDp = 11.dp, strokeDp = 2.4.dp)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        text = batchTitle,
                        color = palette.ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = timeLabel,
                        color = palette.inkMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "$wordCount 词",
                    color = palette.inkSec,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Box(modifier = Modifier.rotate(chevRotation)) {
                    ChevronDownVector(color = palette.inkMuted)
                }
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.border))
    }
}

@Composable
private fun CircleOutlineIconBtn(
    palette: ErrorNotebookPalette,
    isActive: Boolean,
    hasBadgeDot: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit
) {
    val bgColor = if (isActive) palette.goldSoft else palette.surface
    val borderColor = if (isActive) palette.gold else palette.border
    val fgColor = if (isActive) palette.gold else palette.ink

    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        icon(fgColor)
        if (hasBadgeDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 5.dp, end = 5.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(palette.err)
            )
        }
    }
}

@Composable
private fun InlineFlatSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    palette: ErrorNotebookPalette,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(80)
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {
        }
    }

    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(1.dp, if (focused) palette.gold else palette.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        SearchGlassVector(color = palette.inkMuted, sizeDp = 13.dp)
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = "搜索英文、中文或误写内容...",
                    color = palette.inkMuted,
                    fontSize = 12.5.sp
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = palette.ink,
                    fontSize = 12.5.sp
                ),
                cursorBrush = SolidColor(palette.gold),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused }
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center
            ) {
                CloseXVector(color = palette.inkMuted, sizeDp = 12.dp)
            }
        }
    }
}

@Composable
private fun SegmentedViewTab(
    title: String,
    countText: String,
    selected: Boolean,
    palette: ErrorNotebookPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = modifier
            .fillMaxHeight()
            .clip(shape)
            .background(if (selected) palette.surface else Color.Transparent)
            .then(
                if (selected) Modifier.border(1.dp, palette.border, shape) else Modifier
            )
            .clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
    ) {
        Text(
            text = title,
            color = if (selected) palette.ink else palette.inkSec,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = countText,
            color = palette.gold,
            fontSize = 11.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
private fun UtilityPillButton(
    label: String,
    active: Boolean,
    palette: ErrorNotebookPalette,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(22.dp)
            .clip(CircleShape)
            .background(if (active) palette.primaryBg else palette.surface)
            .border(1.dp, if (active) palette.primaryBg else palette.border, CircleShape)
            .clickable { onClick() }
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) palette.primaryInk else palette.inkSec,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun FlatPillActionButton(
    text: String,
    enabled: Boolean,
    isPrimary: Boolean,
    palette: ErrorNotebookPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit
) {
    val bg = if (isPrimary) palette.primaryBg else palette.surface
    val borderColor = if (isPrimary) palette.primaryBg else palette.border
    val fg = if (isPrimary) palette.primaryInk else palette.ink

    Row(
        modifier = modifier
            .height(40.dp)
            .alpha(if (enabled) 1f else 0.34f)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, borderColor, CircleShape)
            .clickable(enabled = enabled) { onClick() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        icon(fg)
        Text(
            text = text,
            color = fg,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun SheetOptionChip(
    label: String,
    selected: Boolean,
    palette: ErrorNotebookPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(if (selected) palette.primaryBg else palette.bg)
            .border(1.dp, if (selected) palette.primaryBg else palette.border, shape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) palette.primaryInk else palette.inkSec,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun SheetCloseCircleBtn(palette: ErrorNotebookPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(palette.bg)
            .border(1.dp, palette.border, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        CloseXVector(color = palette.inkSec, sizeDp = 12.dp)
    }
}

@Composable
private fun EmptyErrorState(
    title: String,
    subtitle: String?,
    palette: ErrorNotebookPalette
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            color = palette.inkMuted,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                color = palette.inkMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

// ============================================================================
// 1.75.dp VECTOR STROKE ICONS & 3-BAR VOICE WAVE (ZERO EMOJI)
// ============================================================================

@Composable
private fun AnimatedThreeBarWave(color: Color) {
    val transition = rememberInfiniteTransition(label = "voiceWave")
    val bar1 by transition.animateFloat(
        initialValue = 0.30f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(tween(270, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(270, delayMillis = 90, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.30f,
        targetValue = 0.80f,
        animationSpec = infiniteRepeatable(tween(270, delayMillis = 180, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b3"
    )

    Canvas(modifier = Modifier.size(12.dp, 11.dp)) {
        val barW = 2.dp.toPx()
        val gap = (size.width - barW * 3f) / 2f
        val heights = listOf(bar1, bar2, bar3)
        heights.forEachIndexed { idx, frac ->
            val h = size.height * frac
            val x = idx * (barW + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
            )
        }
    }
}

@Composable
private fun BackChevronVector(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.625f, h * 0.75f)
            lineTo(w * 0.375f, h * 0.50f)
            lineTo(w * 0.625f, h * 0.25f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun SearchGlassVector(color: Color, sizeDp: androidx.compose.ui.unit.Dp = 15.dp) {
    Canvas(modifier = Modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.75.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(
            color = color,
            radius = w * 0.3125f,
            center = Offset(w * 0.458f, h * 0.458f),
            style = stroke
        )
        drawLine(
            color = color,
            start = Offset(w * 0.833f, h * 0.833f),
            end = Offset(w * 0.683f, h * 0.683f),
            strokeWidth = 1.75.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun FilterLinesVector(color: Color) {
    Canvas(modifier = Modifier.size(15.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.75.dp.toPx()
        drawLine(color, Offset(w * 0.167f, h * 0.25f), Offset(w * 0.833f, h * 0.25f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.292f, h * 0.50f), Offset(w * 0.708f, h * 0.50f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.417f, h * 0.75f), Offset(w * 0.583f, h * 0.75f), sw, StrokeCap.Round)
    }
}

@Composable
private fun CloseXVector(color: Color, sizeDp: androidx.compose.ui.unit.Dp = 13.dp) {
    Canvas(modifier = Modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val sw = 1.75.dp.toPx()
        drawLine(color, Offset(w * 0.25f, h * 0.25f), Offset(w * 0.75f, h * 0.75f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.25f, h * 0.75f), Offset(w * 0.75f, h * 0.25f), sw, StrokeCap.Round)
    }
}

@Composable
private fun CheckVector(
    color: Color,
    sizeDp: androidx.compose.ui.unit.Dp = 12.dp,
    strokeDp: androidx.compose.ui.unit.Dp = 2.dp
) {
    Canvas(modifier = Modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.167f, h * 0.50f)
            lineTo(w * 0.40f, h * 0.74f)
            lineTo(w * 0.833f, h * 0.26f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeDp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun ChevronDownVector(color: Color) {
    Canvas(modifier = Modifier.size(13.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.25f, h * 0.375f)
            lineTo(w * 0.50f, h * 0.625f)
            lineTo(w * 0.75f, h * 0.375f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun MiniSpeakerVector(color: Color) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.75.dp.toPx()
        val body = Path().apply {
            moveTo(w * 0.46f, h * 0.21f)
            lineTo(w * 0.25f, h * 0.375f)
            lineTo(w * 0.085f, h * 0.375f)
            lineTo(w * 0.085f, h * 0.625f)
            lineTo(w * 0.25f, h * 0.625f)
            lineTo(w * 0.46f, h * 0.79f)
            close()
        }
        drawPath(
            path = body,
            color = color,
            style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawArc(
            color = color,
            startAngle = -45f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(w * 0.46f, h * 0.31f),
            size = Size(w * 0.36f, h * 0.38f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun PlayTriangleVector(color: Color) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.21f, h * 0.125f)
            lineTo(w * 0.79f, h * 0.50f)
            lineTo(w * 0.21f, h * 0.875f)
            close()
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun DownloadArrowVector(color: Color) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.75.dp.toPx()
        val tray = Path().apply {
            moveTo(w * 0.125f, h * 0.625f)
            lineTo(w * 0.125f, h * 0.79f)
            lineTo(w * 0.875f, h * 0.79f)
            lineTo(w * 0.875f, h * 0.625f)
        }
        drawPath(tray, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(color, Offset(w * 0.50f, h * 0.125f), Offset(w * 0.50f, h * 0.625f), sw, StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.29f, h * 0.42f)
            lineTo(w * 0.50f, h * 0.625f)
            lineTo(w * 0.71f, h * 0.42f)
        }
        drawPath(head, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

// ============================================================================
// SPELLING DIFF HIGHLIGHT HELPERS (RETAINED COMPATIBLE SIGNATURES)
// ============================================================================

fun isUnwrittenToken(text: String): Boolean {
    val t = text.trim().lowercase()
    return t.isEmpty() || t == "未写" || t == "未写出" || t == "(未写)" || t == "（未写）" ||
        t == "(未写出)" || t == "（未写出）" || t == "none" || t == "null" || t == "空白" || t == "没写"
}

fun buildHighlightedWrongSpelling(correct: String, wrong: String): AnnotatedString {
    return buildHighlightedWrongSpellingWithTarget(correct, wrong, "")
}

fun buildHighlightedWrongSpellingWithTarget(
    correct: String,
    wrong: String,
    highlightTarget: String = "",
    normalColor: Color = Color(0xFFB4382C),
    boldColor: Color = Color(0xFFB4382C)
): AnnotatedString {
    val cleanWrong = wrong.trim()
    if (isUnwrittenToken(cleanWrong)) {
        return buildAnnotatedString {
            withStyle(SpanStyle(color = normalColor, fontWeight = FontWeight.Medium)) {
                append("未写出")
            }
        }
    }

    if (highlightTarget.isNotBlank()) {
        val idx = cleanWrong.indexOf(highlightTarget, ignoreCase = true)
        if (idx != -1) {
            return buildAnnotatedString {
                val before = cleanWrong.substring(0, idx)
                val target = cleanWrong.substring(idx, idx + highlightTarget.length)
                val after = cleanWrong.substring(idx + highlightTarget.length)
                if (before.isNotEmpty()) {
                    withStyle(SpanStyle(color = normalColor, fontWeight = FontWeight.Normal)) {
                        append(before)
                    }
                }
                withStyle(
                    SpanStyle(
                        color = boldColor,
                        fontWeight = FontWeight.Bold,
                        textDecoration = TextDecoration.Underline
                    )
                ) {
                    append(target)
                }
                if (after.isNotEmpty()) {
                    withStyle(SpanStyle(color = normalColor, fontWeight = FontWeight.Normal)) {
                        append(after)
                    }
                }
            }
        }
    }

    val lowerCorrect = correct.trim().lowercase()
    val lowerWrong = cleanWrong.lowercase()

    val cLen = lowerCorrect.length
    val wLen = lowerWrong.length

    var pLen = 0
    while (pLen < cLen && pLen < wLen && lowerCorrect[pLen] == lowerWrong[pLen]) {
        pLen++
    }

    var sLen = 0
    while (sLen < (cLen - pLen) && sLen < (wLen - pLen) &&
        lowerCorrect[cLen - 1 - sLen] == lowerWrong[wLen - 1 - sLen]
    ) {
        sLen++
    }

    val prefixEnd = pLen
    val suffixStart = cleanWrong.length - sLen

    return buildAnnotatedString {
        if (prefixEnd > 0) {
            withStyle(SpanStyle(color = normalColor, fontWeight = FontWeight.Normal)) {
                append(cleanWrong.substring(0, prefixEnd))
            }
        }
        if (suffixStart > prefixEnd) {
            withStyle(
                SpanStyle(
                    color = boldColor,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline
                )
            ) {
                append(cleanWrong.substring(prefixEnd, suffixStart))
            }
        } else if (suffixStart == prefixEnd && prefixEnd < cleanWrong.length) {
            withStyle(
                SpanStyle(
                    color = boldColor,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline
                )
            ) {
                append(cleanWrong.substring(prefixEnd))
            }
        }
        if (suffixStart < cleanWrong.length && suffixStart >= prefixEnd) {
            withStyle(SpanStyle(color = normalColor, fontWeight = FontWeight.Normal)) {
                append(cleanWrong.substring(suffixStart))
            }
        }
    }
}
