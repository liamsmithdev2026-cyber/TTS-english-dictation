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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.ReadingMistakeRecord
import com.k2fsa.sherpa.onnx.dictation.repository.ReadingMistakeRepository
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

internal enum class ReadingErrorFilterType(val label: String) {
    ALL("全部错题"),
    STAGE1("英译汉"),
    STAGE2("汉译英"),
    FINAL("阅读终检")
}

internal data class ReadingErrorPalette(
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
    val primaryBg: Color,
    val primaryInk: Color,
    val err: Color,
    val errBorder: Color,
    val scrim: Color,
    val posNBg: Color, val posNFg: Color,
    val posVBg: Color, val posVFg: Color,
    val posAdjBg: Color, val posAdjFg: Color,
    val posAdvBg: Color, val posAdvFg: Color,
    val posPhrBg: Color, val posPhrFg: Color,
    val posMixBg: Color, val posMixFg: Color
)

internal fun readingErrorPalette(isDark: Boolean): ReadingErrorPalette = if (isDark) {
    ReadingErrorPalette(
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
        primaryBg = Color(0xFFCFA04E),
        primaryInk = Color(0xFF121110),
        err = Color(0xFFE26D60),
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
    ReadingErrorPalette(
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
        primaryBg = Color(0xFF161513),
        primaryInk = Color(0xFFF7F4EE),
        err = Color(0xFFB4382C),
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

internal data class ReadingMistakeEntryUi(
    val key: String,
    val record: ReadingMistakeRecord,
    val histCount: Int
)

internal fun ReadingMistakeRecord.stageTagLabel(): String = when (stage) {
    1 -> "英译汉"
    2 -> "汉译英"
    else -> if (isTimeout) "终检超时" else "终检错"
}

internal fun ReadingMistakeRecord.matches(filter: ReadingErrorFilterType, query: String): Boolean {
    when (filter) {
        ReadingErrorFilterType.ALL -> Unit
        ReadingErrorFilterType.STAGE1 -> if (stage != 1) return false
        ReadingErrorFilterType.STAGE2 -> if (stage != 2) return false
        ReadingErrorFilterType.FINAL -> if (stage != 3) return false
    }
    val q = query.trim().lowercase()
    if (q.isEmpty()) return true
    if (word.lowercase().contains(q)) return true
    if (meaning.lowercase().contains(q)) return true
    if (pos.lowercase().contains(q)) return true
    if (wrongOptionText.lowercase().contains(q)) return true
    return false
}

/**
 * 阅读错题 · Style 06（虚线双列）极简纯扁平页面
 */
@Composable
fun ReadingErrorNotebookScreen(
    wordbookId: String,
    allWordbookWords: List<WordItem>,
    globalScope: Boolean = false,
    onBack: () -> Unit,
    onPracticeWords: (String, List<WordItem>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalAppColors.current.isDark
    val palette = remember(isDark) { readingErrorPalette(isDark) }

    val allMistakes by ReadingMistakeRepository.mistakesFlow.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) } // 0: 今日错题, 1: 历史累计
    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showFilterMenu by remember { mutableStateOf(false) }
    var filterType by remember { mutableStateOf(ReadingErrorFilterType.ALL) }

    var speakingKey by remember { mutableStateOf<String?>(null) }
    var speakJob by remember { mutableStateOf<Job?>(null) }

    var showExportSheet by remember { mutableStateOf(false) }
    var pendingExportText by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose { speakJob?.cancel() }
    }

    BackHandler {
        when {
            showExportSheet -> showExportSheet = false
            showFilterMenu -> showFilterMenu = false
            else -> onBack()
        }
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

    val bookMistakes = remember(allMistakes, wordbookId, globalScope) {
        if (globalScope) allMistakes else allMistakes.filter { it.wordbookId == wordbookId }
    }

    val todayEntries = remember(bookMistakes) {
        val seen = mutableSetOf<String>()
        bookMistakes
            .filter { !it.resolved }
            .sortedByDescending { it.timestamp }
            .mapNotNull { rec ->
                val dedupKey = "${rec.word.trim().lowercase()}_${rec.stage}"
                if (seen.add(dedupKey)) {
                    ReadingMistakeEntryUi(key = "today_${rec.id}", record = rec, histCount = 1)
                } else {
                    null
                }
            }
    }

    val historyEntries = remember(bookMistakes) {
        bookMistakes
            .groupBy { it.word.trim().lowercase() }
            .values
            .mapNotNull { group ->
                val latest = group.maxByOrNull { it.timestamp } ?: return@mapNotNull null
                ReadingMistakeEntryUi(
                    key = "hist_${latest.word.trim().lowercase()}",
                    record = latest,
                    histCount = group.size
                )
            }
            .sortedWith(
                compareByDescending<ReadingMistakeEntryUi> { it.histCount }
                    .thenByDescending { it.record.timestamp }
            )
    }

    val todayUniqueCount = remember(todayEntries) {
        todayEntries.map { it.record.word.trim().lowercase() }.distinct().size
    }

    val filteredToday = remember(todayEntries, filterType, searchQuery) {
        todayEntries.filter { it.record.matches(filterType, searchQuery) }
    }
    val filteredHistory = remember(historyEntries, filterType, searchQuery) {
        historyEntries.filter { it.record.matches(filterType, searchQuery) }
    }

    val activeEntries = if (selectedTab == 0) filteredToday else filteredHistory
    val activePracticeWords = remember(activeEntries, allWordbookWords) {
        val byId = allWordbookWords.associateBy { it.id }
        val byWord = allWordbookWords.associateBy { it.word.trim().lowercase() }
        val seen = mutableSetOf<String>()
        activeEntries.mapNotNull { entry ->
            val rec = entry.record
            val wKey = rec.word.trim().lowercase()
            if (!seen.add(wKey)) return@mapNotNull null
            byId[rec.wordId] ?: byWord[wKey] ?: WordItem(
                id = rec.wordId.ifBlank { rec.id },
                word = rec.word,
                pos = rec.pos,
                partOfSpeech = rec.pos,
                meaning = rec.meaning,
                trackType = "READ"
            )
        }
    }

    val exportTextPreview = remember(activeEntries) {
        activeEntries.mapIndexed { idx, entry ->
            val rec = entry.record
            val num = (idx + 1).toString().padStart(2, '0')
            val posPart = if (rec.pos.isNotBlank()) " [${rec.pos}]" else ""
            val cnPart = if (rec.meaning.isNotBlank()) " ${rec.meaning}" else ""
            val wrongPart = if (rec.isTimeout) "超时未选" else rec.wrongOptionText
            "$num. ${rec.word}$posPart$cnPart  |  $wrongPart (${rec.stageTagLabel()})"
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
                        Toast.makeText(context, "已导出阅读错题 (.txt)", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "导出失败: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. 顶部导航栏 (52.dp)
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
                    ReadErrCircleBtn(
                        palette = palette,
                        isActive = false,
                        hasBadgeDot = false,
                        onClick = onBack
                    ) { c -> ReadErrBackChevron(c) }
                    Text(
                        text = "阅读错题",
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
                    ReadErrCircleBtn(
                        palette = palette,
                        isActive = isSearchOpen,
                        hasBadgeDot = false,
                        onClick = { isSearchOpen = !isSearchOpen }
                    ) { c -> ReadErrSearchIcon(c) }

                    Box {
                        ReadErrCircleBtn(
                            palette = palette,
                            isActive = showFilterMenu,
                            hasBadgeDot = filterType != ReadingErrorFilterType.ALL,
                            onClick = { showFilterMenu = !showFilterMenu }
                        ) { c -> ReadErrFilterIcon(c) }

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
                                        ReadingErrorFilterType.entries.forEach { option ->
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
                                                    ReadErrCheckIcon(color = palette.gold)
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

            // 内联搜索栏
            AnimatedVisibility(
                visible = isSearchOpen,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                ReadErrSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    palette = palette,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
                )
            }

            // 2. 主视图切换胶囊 (36.dp)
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
                    ReadErrSegTab(
                        title = "今日错题",
                        countText = "($todayUniqueCount)",
                        selected = selectedTab == 0,
                        palette = palette,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedTab = 0 }
                    )
                    ReadErrSegTab(
                        title = "历史累计",
                        countText = "(${historyEntries.size})",
                        selected = selectedTab == 1,
                        palette = palette,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedTab = 1 }
                    )
                }
            }

            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.border))

            // 3. 06 虚线双列列表
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(palette.bg)
            ) {
                if (activeEntries.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (selectedTab == 0) "当前暂无待重刷的阅读错题" else "暂无历史阅读错题记录",
                            color = palette.inkMuted,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "在英译汉、汉译英或阅读终检中答错/超时的 R 词会自动收录于此",
                            color = palette.inkMuted,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = activeEntries,
                            key = { it.key },
                            contentType = { "reading_style06_card" }
                        ) { entry ->
                            ReadingDashedTwoColCard(
                                entry = entry,
                                palette = palette,
                                showHistFreq = selectedTab == 1,
                                isSpeaking = speakingKey == entry.key,
                                onSpeak = { triggerSpeak(entry.key, entry.record.word) }
                            )
                        }
                    }
                }
            }

            // 4. 底部 56.dp 纯平操作栏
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
                    val hasPractice = activePracticeWords.isNotEmpty()
                    Row(
                        modifier = Modifier
                            .weight(1.3f)
                            .height(40.dp)
                            .alpha(if (hasPractice) 1f else 0.34f)
                            .clip(CircleShape)
                            .background(palette.primaryBg)
                            .border(1.dp, palette.primaryBg, CircleShape)
                            .clickable(enabled = hasPractice) {
                                showFilterMenu = false
                                onPracticeWords("错题专项重刷", activePracticeWords)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                    ) {
                        ReadErrPlayIcon(palette.primaryInk)
                        Text(
                            text = "专项重刷 (${activePracticeWords.size})",
                            color = palette.primaryInk,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .alpha(if (activeEntries.isNotEmpty()) 1f else 0.34f)
                            .clip(CircleShape)
                            .background(palette.surface)
                            .border(1.dp, palette.border, CircleShape)
                            .clickable(enabled = activeEntries.isNotEmpty()) {
                                showFilterMenu = false
                                pendingExportText = exportTextPreview
                                showExportSheet = true
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                    ) {
                        ReadErrDownloadIcon(palette.ink)
                        Text(
                            text = "导出 TXT",
                            color = palette.ink,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // 导出 TXT 抽屉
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
                                text = "导出阅读错题 TXT (${activeEntries.size} 条)",
                                color = palette.ink,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(palette.bg)
                                    .border(1.dp, palette.border, CircleShape)
                                    .clickable { showExportSheet = false },
                                contentAlignment = Alignment.Center
                            ) {
                                ReadErrCloseX(palette.inkSec, 12.dp)
                            }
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
                                        cm?.setPrimaryClip(ClipData.newPlainText("reading_mistakes", pendingExportText))
                                        Toast.makeText(context, "已复制阅读错题", Toast.LENGTH_SHORT).show()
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
                                        val prefix = if (selectedTab == 0) "今日阅读错题" else "历史阅读错题"
                                        exportTxtLauncher.launch("${prefix}_${activeEntries.size}条.txt")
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReadingDashedTwoColCard(
    entry: ReadingMistakeEntryUi,
    palette: ReadingErrorPalette,
    showHistFreq: Boolean,
    isSpeaking: Boolean,
    onSpeak: () -> Unit
) {
    val rec = entry.record
    val cardShape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(cardShape)
            .background(palette.surface)
            .border(1.dp, palette.border, cardShape)
    ) {
        // 左列 54%: 正解英文 + 14.dp 迷你喇叭 + 5色词性 + 中文释义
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
                    text = rec.word,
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
                        ReadErrThreeBarWave(palette.gold)
                    } else {
                        ReadErrSpeakerIcon(palette.inkMuted)
                    }
                }
            }

            if (rec.pos.isNotBlank() || rec.meaning.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (rec.pos.isNotBlank()) {
                        ReadErrPosPill(pos = rec.pos, palette = palette)
                    }
                    if (rec.meaning.isNotBlank()) {
                        Text(
                            text = rec.meaning,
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

        // 右列 46%: 误选项直陈 + 弱阶段标记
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
                if (rec.isTimeout) {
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
                            text = "超时未选",
                            color = palette.err.copy(alpha = 0.82f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                } else if (rec.stage == 2) {
                    val lookalikeStyled = remember(rec.word, rec.wrongOptionText, palette.err) {
                        buildHighlightedWrongSpellingWithTarget(
                            correct = rec.word,
                            wrong = rec.wrongOptionText,
                            normalColor = palette.err,
                            boldColor = palette.err
                        )
                    }
                    Text(
                        text = lookalikeStyled,
                        fontSize = 13.5.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 18.sp
                    )
                } else {
                    Text(
                        text = rec.wrongOptionText.ifBlank { "误选" },
                        color = palette.err,
                        fontSize = 12.5.sp,
                        lineHeight = 17.5.sp
                    )
                }

                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = rec.stageTagLabel(),
                    color = palette.inkMuted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ReadErrPosPill(pos: String, palette: ReadingErrorPalette) {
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
private fun ReadErrCircleBtn(
    palette: ReadingErrorPalette,
    isActive: Boolean,
    hasBadgeDot: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (isActive) palette.goldSoft else palette.surface)
            .border(1.dp, if (isActive) palette.gold else palette.border, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        icon(if (isActive) palette.gold else palette.ink)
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
private fun ReadErrSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    palette: ReadingErrorPalette,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { focusRequester.requestFocus() }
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
        ReadErrSearchIcon(palette.inkMuted, 13.dp)
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = "搜索英文、中文或误选内容...",
                    color = palette.inkMuted,
                    fontSize = 12.5.sp
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = palette.ink, fontSize = 12.5.sp),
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
                ReadErrCloseX(palette.inkMuted, 12.dp)
            }
        }
    }
}

@Composable
internal fun ReadErrSegTab(
    title: String,
    countText: String,
    selected: Boolean,
    palette: ReadingErrorPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = modifier
            .fillMaxHeight()
            .clip(shape)
            .background(if (selected) palette.surface else Color.Transparent)
            .then(if (selected) Modifier.border(1.dp, palette.border, shape) else Modifier)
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
private fun ReadErrThreeBarWave(color: Color) {
    val transition = rememberInfiniteTransition(label = "readErrWave")
    val bar1 by transition.animateFloat(
        initialValue = 0.30f, targetValue = 0.72f,
        animationSpec = infiniteRepeatable(tween(270, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "rb1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.35f, targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(270, delayMillis = 90, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "rb2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.30f, targetValue = 0.80f,
        animationSpec = infiniteRepeatable(tween(270, delayMillis = 180, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "rb3"
    )
    Canvas(modifier = Modifier.size(12.dp, 11.dp)) {
        val barW = 2.dp.toPx()
        val gap = (size.width - barW * 3f) / 2f
        listOf(bar1, bar2, bar3).forEachIndexed { idx, frac ->
            val h = size.height * frac
            drawRoundRect(
                color = color,
                topLeft = Offset(idx * (barW + gap), size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
            )
        }
    }
}

@Composable
private fun ReadErrBackChevron(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val p = Path().apply {
            moveTo(size.width * 0.625f, size.height * 0.75f)
            lineTo(size.width * 0.375f, size.height * 0.50f)
            lineTo(size.width * 0.625f, size.height * 0.25f)
        }
        drawPath(p, color, style = Stroke(1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun ReadErrSearchIcon(color: Color, sizeDp: Dp = 15.dp) {
    Canvas(modifier = Modifier.size(sizeDp)) {
        val sw = 1.75.dp.toPx()
        drawCircle(color, radius = size.width * 0.3125f, center = Offset(size.width * 0.458f, size.height * 0.458f), style = Stroke(sw))
        drawLine(color, Offset(size.width * 0.833f, size.height * 0.833f), Offset(size.width * 0.683f, size.height * 0.683f), sw, StrokeCap.Round)
    }
}

@Composable
private fun ReadErrFilterIcon(color: Color) {
    Canvas(modifier = Modifier.size(15.dp)) {
        val sw = 1.75.dp.toPx()
        drawLine(color, Offset(size.width * 0.167f, size.height * 0.25f), Offset(size.width * 0.833f, size.height * 0.25f), sw, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.292f, size.height * 0.50f), Offset(size.width * 0.708f, size.height * 0.50f), sw, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.417f, size.height * 0.75f), Offset(size.width * 0.583f, size.height * 0.75f), sw, StrokeCap.Round)
    }
}

@Composable
private fun ReadErrCloseX(color: Color, sizeDp: Dp) {
    Canvas(modifier = Modifier.size(sizeDp)) {
        val sw = 1.75.dp.toPx()
        drawLine(color, Offset(size.width * 0.25f, size.height * 0.25f), Offset(size.width * 0.75f, size.height * 0.75f), sw, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.25f, size.height * 0.75f), Offset(size.width * 0.75f, size.height * 0.25f), sw, StrokeCap.Round)
    }
}

@Composable
private fun ReadErrCheckIcon(color: Color) {
    Canvas(modifier = Modifier.size(13.dp)) {
        val p = Path().apply {
            moveTo(size.width * 0.167f, size.height * 0.50f)
            lineTo(size.width * 0.40f, size.height * 0.74f)
            lineTo(size.width * 0.833f, size.height * 0.26f)
        }
        drawPath(p, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun ReadErrSpeakerIcon(color: Color) {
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
        drawPath(body, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawArc(
            color = color, startAngle = -45f, sweepAngle = 90f, useCenter = false,
            topLeft = Offset(w * 0.46f, h * 0.31f), size = Size(w * 0.36f, h * 0.38f),
            style = Stroke(sw, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun ReadErrPlayIcon(color: Color) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val p = Path().apply {
            moveTo(size.width * 0.21f, size.height * 0.125f)
            lineTo(size.width * 0.79f, size.height * 0.50f)
            lineTo(size.width * 0.21f, size.height * 0.875f)
            close()
        }
        drawPath(p, color, style = Stroke(1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun ReadErrDownloadIcon(color: Color) {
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
        drawPath(tray, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(color, Offset(w * 0.50f, h * 0.125f), Offset(w * 0.50f, h * 0.625f), sw, StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.29f, h * 0.42f)
            lineTo(w * 0.50f, h * 0.625f)
            lineTo(w * 0.71f, h * 0.42f)
        }
        drawPath(head, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
