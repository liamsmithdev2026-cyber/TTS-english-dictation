package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.R
import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.engine.ErrorBatchItemRecord
import com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.ErrorBatchRecord
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.parser.PosAndMeaningFormatter
import com.k2fsa.sherpa.onnx.dictation.repository.DictationHistoryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.DictationConfigBottomSheet
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrangeTransparent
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
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 专为【错与记 (错题总库)】打造的标准全屏独立新界面
 * 彻底废除原先半屏黑弹窗，提供【今日错题(按批次分组)】与【历史累计错词总榜】双视图
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ErrorNotebookScreen(
    repository: WordbookRepository,
    onBack: () -> Unit,
    onStartDictation: (DictationConfig, List<WordItem>, String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalAppColors.current.isDark

    val currentWb by repository.currentWordbookFlow.collectAsState()
    val currentWbId = currentWb?.id ?: ""

    // 0: 今日错题 (按批次分组), 1: 历史累计错词总榜
    var selectedTab by remember { mutableIntStateOf(0) }

    // 搜索相关
    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // 排序控制 (0: 错频从高到低, 1: A 到 Z 正序)
    var sortMode by remember { mutableIntStateOf(0) }
    var showSortMenu by remember { mutableStateOf(false) }

    // 历史所有错词
    var historicalErrorWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var isLoadingHistory by remember { mutableStateOf(true) }

    fun loadHistory() {
        scope.launch {
            isLoadingHistory = true
            if (currentWbId.isNotBlank()) {
                historicalErrorWords = repository.getErrorWords(currentWbId)
            }
            isLoadingHistory = false
        }
    }

    // 今日错题批次
    val errorBatches by DictationHistoryRepository.errorBatchesFlow.collectAsState()
    val todayBatches = remember(errorBatches) {
        DictationHistoryRepository.getTodayErrorBatches().sortedByDescending { it.timestamp }
    }

    LaunchedEffect(currentWbId, todayBatches.size) {
        loadHistory()
    }

    // 今日选中的批次 (默认全选)
    var selectedBatchIds by remember(todayBatches) {
        mutableStateOf(todayBatches.map { it.id }.toSet())
    }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    // 今日所有去重错词文本
    val todaySelectedWordTexts = remember(selectedBatchIds, todayBatches) {
        val list = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        todayBatches.filter { selectedBatchIds.contains(it.id) }.forEach { b ->
            b.errorWords.forEach { w ->
                val clean = w.trim()
                if (clean.isNotBlank() && seen.add(clean.lowercase())) {
                    list.add(clean)
                }
            }
        }
        list
    }

    // 弹窗与播放
    var showConfigSheet by remember { mutableStateOf(false) }
    var wordsToDictatePayload by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var playingWordId by remember { mutableStateOf<String?>(null) }

    // 导出 TXT Launcher
    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        BufferedWriter(OutputStreamWriter(os, StandardCharsets.UTF_8)).use { writer ->
                            val title = if (selectedTab == 0) "今日错题" else "历史累计错词"
                            val listToExport = if (selectedTab == 0) {
                                // 查找对应实体
                                var found = repository.getWordsByText(currentWbId, todaySelectedWordTexts)
                                if (found.size < todaySelectedWordTexts.size) {
                                    val missing = todaySelectedWordTexts.filter { t -> found.none { it.word.equals(t, ignoreCase = true) } }
                                        .map { WordItem(word = it, meaning = "错词", chapterId = "") }
                                    found = found + missing
                                }
                                found
                            } else {
                                historicalErrorWords
                            }

                            writer.write("# 错与记错词本导出: $title\n")
                            writer.write("# 词条总数: ${listToExport.size}\n\n")
                            listToExport.forEach { item ->
                                val norm = DatabasePosNormalizer.normalizeWordItem(item, dbLookupFallback = true)
                                if (item.word.contains(" ")) {
                                    writer.write("${item.word}|${norm.meaning}\n")
                                } else {
                                    val posPart = if (norm.pos.isNotBlank()) "${norm.pos} " else ""
                                    writer.write("${item.word}  ${posPart}${norm.meaning}\n")
                                }
                            }
                        }
                    }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "成功导出错题本 TXT 文件！", Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "导出失败: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val pageBg = DarkBackground
    val topBarBg = DarkBackground
    val topBarTitleColor = TextPrimary
    val topBarSubColor = TextSecondary

    val cardBg = CardBackground
    val cardBorderColor = CardBorder

    val wordTextColor = TextPrimary
    val posTextColor = AccentOrange
    val posBgColor = AccentOrangeTransparent
    val meaningTextColor = if (isDark) Color(0xFFCBD5E1) else Color(0xFF4B5563)

    val badgeBg = if (isDark) Color(0xFFEF4444).copy(alpha = 0.15f) else Color(0xFFFEE2E2)
    val badgeTextColor = if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. 顶部标题栏 + 搜索与排序按钮
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(topBarBg)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = topBarTitleColor
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "错题集合",
                        color = topBarTitleColor,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "今日多批次错题与历史易错词库",
                        color = topBarSubColor,
                        fontSize = 11.5.sp
                    )
                }

                IconButton(onClick = { isSearchActive = !isSearchActive }) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "搜索",
                        tint = if (isSearchActive) AccentOrange else topBarSubColor
                    )
                }

                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_filter),
                            contentDescription = "排序",
                            tint = AccentOrange
                        )
                    }

                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                        modifier = Modifier.background(cardBg)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "错频从高到低 (推荐)",
                                    color = if (sortMode == 0) AccentOrange else wordTextColor,
                                    fontWeight = if (sortMode == 0) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                sortMode = 0
                                showSortMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "A 到 Z 正序",
                                    color = if (sortMode == 1) AccentOrange else wordTextColor,
                                    fontWeight = if (sortMode == 1) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                sortMode = 1
                                showSortMenu = false
                            }
                        )
                    }
                }
            }

            // 搜索框（若激活）
            if (isSearchActive) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜索错词或释义...", color = if (isDark) TextMuted else Color(0xFF94A3B8)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentOrange,
                        unfocusedBorderColor = cardBorderColor,
                        focusedTextColor = wordTextColor,
                        unfocusedTextColor = wordTextColor
                    )
                )
            }

            // 2. 核心双栏 Tabs：[ 今日错题 (按批次分组) ] vs [ 历史累计错词总榜 ]
            val tabUnselectedBg = CardHighlight
            val tabUnselectedBorder = CardBorder
            val tabUnselectedText = if (isDark) Color(0xFF94A3B8) else Color(0xFF334155)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val tab0Selected = (selectedTab == 0)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (tab0Selected) AccentOrange else tabUnselectedBg)
                        .border(1.dp, if (tab0Selected) AccentOrange else tabUnselectedBorder, RoundedCornerShape(12.dp))
                        .clickable { selectedTab = 0 },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "今日错题 (${todaySelectedWordTexts.size}词)",
                        color = if (tab0Selected) Color.White else tabUnselectedText,
                        fontSize = 13.5.sp,
                        fontWeight = if (tab0Selected) FontWeight.Bold else FontWeight.Medium
                    )
                }

                val tab1Selected = (selectedTab == 1)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (tab1Selected) AccentOrange else tabUnselectedBg)
                        .border(1.dp, if (tab1Selected) AccentOrange else tabUnselectedBorder, RoundedCornerShape(12.dp))
                        .clickable { selectedTab = 1 },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "历史累计总榜 (${historicalErrorWords.size}词)",
                        color = if (tab1Selected) Color.White else tabUnselectedText,
                        fontSize = 13.5.sp,
                        fontWeight = if (tab1Selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 3. 视图内容分发
            if (selectedTab == 0) {
                // ==================== 视图一：今日错题 (按听写批次分组) ====================
                if (todayBatches.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(text = "🎉", fontSize = 36.sp)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "今日暂无错题批次记录",
                                color = TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "在听写后上传批改 TXT 文件，错词将在此按批次自动归档！",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            // 快捷操作栏
                            val quickBtnBg = CardHighlight
                            val quickBtnBorder = CardBorder
                            val quickBtnText = if (isDark) Color.White else Color(0xFF334155)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(quickBtnBg)
                                        .border(1.dp, quickBtnBorder, RoundedCornerShape(10.dp))
                                        .clickable {
                                            val latest = todayBatches.firstOrNull()
                                            if (latest != null) {
                                                selectedBatchIds = setOf(latest.id)
                                                Toast.makeText(context, "已勾选最新第 ${latest.batchIndexToday} 批", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = "⚡ 仅最新一次", color = quickBtnText, fontSize = 12.sp)
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(quickBtnBg)
                                        .border(1.dp, quickBtnBorder, RoundedCornerShape(10.dp))
                                        .clickable {
                                            selectedBatchIds = todayBatches.map { it.id }.toSet()
                                            Toast.makeText(context, "已全选今日所有批次", Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = "☑️ 全选所有批次", color = Color(0xFFF59E0B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // 批次列表
                        items(todayBatches, key = { it.id }, contentType = { "today_batch" }) { batch ->
                            val isSelected = selectedBatchIds.contains(batch.id)
                            val timeStr = remember(batch.timestamp) { timeFormat.format(Date(batch.timestamp)) }

                            val batchCardBg = if (isSelected) {
                                if (isDark) Color(0xFF20263A) else Color(0xFFFFFBEB)
                            } else {
                                cardBg
                            }
                            val batchCardBorder = if (isSelected) {
                                Color(0xFFF59E0B)
                            } else {
                                cardBorderColor
                            }

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = batchCardBg),
                                border = CardDefaults.outlinedCardBorder().copy(
                                    brush = androidx.compose.ui.graphics.SolidColor(batchCardBorder)
                                )
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.clickable {
                                                selectedBatchIds = if (isSelected) selectedBatchIds - batch.id else selectedBatchIds + batch.id
                                            }
                                        ) {
                                            Checkbox(
                                                checked = isSelected,
                                                onCheckedChange = { chk ->
                                                    selectedBatchIds = if (chk) selectedBatchIds + batch.id else selectedBatchIds - batch.id
                                                },
                                                colors = CheckboxDefaults.colors(
                                                    checkedColor = Color(0xFFF59E0B),
                                                    checkmarkColor = Color.White,
                                                    uncheckedColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF94A3B8)
                                                ),
                                                modifier = Modifier.size(24.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column {
                                                Text(
                                                    text = "第 ${batch.batchIndexToday} 次听写批改 (${timeStr})",
                                                    color = if (isSelected) Color(0xFFD97706) else wordTextColor,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "包含 ${batch.errorWords.size} 个错误单词",
                                                    color = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B),
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = badgeBg
                                        ) {
                                            Text(
                                                text = "错 ${batch.errorWords.size} 词",
                                                color = badgeTextColor,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    HorizontalDivider(color = cardBorderColor.copy(alpha = 0.5f), thickness = 0.6.dp)
                                    Spacer(modifier = Modifier.height(8.dp))

                                    // 单词条目 (左正右错红色对比 + 错拼字母局部加粗)
                                    val batchErrorItems: Map<String, ErrorBatchItemRecord> = remember(batch.id) {
                                        LexiconSqliteEngine.getErrorBatchItemsMap(batch.id)
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        batch.errorWords.forEachIndexed { idx, wordText ->
                                            val wordDetail = remember(wordText, historicalErrorWords, batchErrorItems) {
                                                val key = wordText.trim().lowercase()
                                                val historyItem = historicalErrorWords.firstOrNull { it.word.equals(wordText, ignoreCase = true) }
                                                val snapshot = batchErrorItems[key]
                                                val dbLookup = try { LexiconSqliteEngine.lookupSync(wordText) } catch (_: Exception) { null }

                                                val resolvedPos = historyItem?.pos?.ifBlank { dbLookup?.pos ?: "" } ?: (dbLookup?.pos ?: "")
                                                val resolvedMeaning = historyItem?.meaning?.ifBlank { dbLookup?.meaningZh ?: "" } ?: (dbLookup?.meaningZh ?: "")

                                                val snapshotSpelling = snapshot?.wrongSpelling ?: ""
                                                val historySpelling = historyItem?.lastWrongSpelling ?: ""
                                                val dbSpelling = dbLookup?.lastWrongSpelling ?: ""
                                                val resolvedWrongSpelling = if (snapshotSpelling.isNotBlank()) snapshotSpelling else if (historySpelling.isNotBlank()) historySpelling else dbSpelling

                                                val snapshotHighlight = snapshot?.highlightBoldPart ?: ""
                                                val historyHighlight = historyItem?.highlightBoldPart ?: ""
                                                val dbHighlight = dbLookup?.highlightBoldPart ?: ""
                                                val resolvedHighlight = if (snapshotHighlight.isNotBlank()) snapshotHighlight else if (historyHighlight.isNotBlank()) historyHighlight else dbHighlight

                                                val snapshotWrongPos = snapshot?.wrongPos ?: ""
                                                val historyWrongPos = historyItem?.lastWrongPos ?: ""
                                                val dbWrongPos = dbLookup?.lastWrongPos ?: ""
                                                val resolvedWrongPos = if (snapshotWrongPos.isNotBlank()) snapshotWrongPos else if (historyWrongPos.isNotBlank()) historyWrongPos else dbWrongPos

                                                val snapshotWrongMeaning = snapshot?.wrongMeaning ?: ""
                                                val historyWrongMeaning = historyItem?.lastWrongMeaning ?: ""
                                                val dbWrongMeaning = dbLookup?.lastWrongMeaning ?: ""
                                                val resolvedWrongMeaning = if (snapshotWrongMeaning.isNotBlank()) snapshotWrongMeaning else if (historyWrongMeaning.isNotBlank()) historyWrongMeaning else dbWrongMeaning

                                                val snapshotExplanation = snapshot?.explanation ?: ""
                                                val historyExplanation = historyItem?.lastErrorExplanation ?: ""
                                                val dbExplanation = dbLookup?.lastErrorExplanation ?: ""
                                                val resolvedExplanation = if (snapshotExplanation.isNotBlank()) snapshotExplanation else if (historyExplanation.isNotBlank()) historyExplanation else dbExplanation

                                                (historyItem ?: WordItem(word = wordText)).copy(
                                                    pos = resolvedPos,
                                                    partOfSpeech = resolvedPos,
                                                    meaning = resolvedMeaning,
                                                    lastWrongSpelling = resolvedWrongSpelling,
                                                    highlightBoldPart = resolvedHighlight,
                                                    lastWrongPos = resolvedWrongPos,
                                                    lastWrongMeaning = resolvedWrongMeaning,
                                                    lastErrorExplanation = resolvedExplanation,
                                                    wordErrorCount = if ((historyItem?.wordErrorCount ?: 0) > 0) historyItem!!.wordErrorCount else 1
                                                )
                                            }

                                            ErrorWordItemCard(
                                                index = idx,
                                                item = wordDetail,
                                                isDark = isDark,
                                                onSpeak = {
                                                    scope.launch {
                                                        try {
                                                            SherpaTtsEngineManager.speakWithFallback(context, wordText)
                                                        } catch (_: Exception) {}
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(88.dp))
                        }
                    }
                }
            } else {
                // ==================== 视图二：历史累计错词总榜 ====================
                val filteredHistory = remember(historicalErrorWords, searchQuery, sortMode) {
                    val filtered = if (searchQuery.isBlank()) {
                        historicalErrorWords
                    } else {
                        val q = searchQuery.trim().lowercase()
                        historicalErrorWords.filter {
                            it.word.lowercase().contains(q) || it.meaning.lowercase().contains(q)
                        }
                    }
                    if (sortMode == 1) {
                        filtered.sortedBy { it.word.lowercase() }
                    } else {
                        filtered.sortedByDescending {
                            (if (it.wordErrorCount > 0) it.wordErrorCount else it.errorCount) +
                                    it.meaningErrorCount + it.posErrorCount
                        }
                    }
                }

                if (isLoadingHistory) {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator(color = AccentOrange)
                    }
                } else if (filteredHistory.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = "🎉", fontSize = 36.sp)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(text = "词书中暂无错词记录", color = TextSecondary, fontSize = 14.sp)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = filteredHistory,
                            key = { _, item -> item.id },
                            contentType = { _, _ -> "error_word_card" }
                        ) { idx, item ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = cardBg),
                                border = CardDefaults.outlinedCardBorder().copy(
                                    brush = androidx.compose.ui.graphics.SolidColor(cardBorderColor)
                                )
                            ) {
                                Box(modifier = Modifier.padding(4.dp)) {
                                    ErrorWordItemCard(
                                        index = idx,
                                        item = item,
                                        isDark = isDark,
                                        onSpeak = {
                                            playingWordId = item.id
                                            scope.launch {
                                                try {
                                                    SherpaTtsEngineManager.speakWithFallback(context, item.word)
                                                } catch (_: Exception) {}
                                                finally {
                                                    playingWordId = null
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(88.dp))
                        }
                    }
                }
            }
        }

        // 4. 底部悬浮固定操作栏：[✍️ 听写当前错词] + [📥 导出 TXT]
        val activeWordsCount = if (selectedTab == 0) todaySelectedWordTexts.size else historicalErrorWords.size
        val bottomBarBg = if (isDark) Color(0xFF1E2235) else Color.White
        val bottomBarBorder = if (isDark) Color(0xFF2E334D) else Color(0xFFE2E8F0)
        val exportBtnBg = if (isDark) Color(0xFF262B40) else Color(0xFFF1F5F9)
        val exportBtnBorder = if (isDark) Color(0xFF3B4263) else Color(0xFFE2E8F0)
        val exportBtnText = if (isDark) Color.White else Color(0xFF181A20)

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            color = bottomBarBg,
            shadowElevation = if (isDark) 4.dp else 10.dp,
            border = BorderStroke(1.dp, bottomBarBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 听写按钮
                Button(
                    onClick = {
                        if (activeWordsCount == 0) {
                            Toast.makeText(context, "当前视图下暂无错词可听写", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        scope.launch {
                            val words = if (selectedTab == 0) {
                                var found = repository.getWordsByText(currentWbId, todaySelectedWordTexts)
                                if (found.size < todaySelectedWordTexts.size) {
                                    val missing = todaySelectedWordTexts.filter { t -> found.none { it.word.equals(t, ignoreCase = true) } }
                                        .map { WordItem(word = it, meaning = "错词重默", chapterId = "") }
                                    found = found + missing
                                }
                                found
                            } else {
                                historicalErrorWords
                            }
                            wordsToDictatePayload = words
                            showConfigSheet = true
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_dictation_pen),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "✍️ 听写错词 ($activeWordsCount)",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // 导出按钮
                Button(
                    onClick = {
                        if (activeWordsCount == 0) {
                            Toast.makeText(context, "当前暂无可导出的错词", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val prefix = if (selectedTab == 0) "今日错题" else "历史错词"
                        exportTxtLauncher.launch("${prefix}_${activeWordsCount}词.txt")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = exportBtnBg),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, exportBtnBorder)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_export_doc),
                        contentDescription = null,
                        tint = exportBtnText,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "导出 TXT",
                        color = exportBtnText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // 听写配置参数弹窗
        if (showConfigSheet && wordsToDictatePayload.isNotEmpty()) {
            DictationConfigBottomSheet(
                planSummaryText = "🎯 错与记专项复习：将对当前选取的 ${wordsToDictatePayload.size} 个薄弱错词进行针对性强化听写",
                onDismiss = { showConfigSheet = false },
                onStartDictation = { config ->
                    showConfigSheet = false
                    val filtered = when (config.contentFilter) {
                        DictationConfig.FILTER_WORDS_ONLY -> wordsToDictatePayload.filter { !it.word.trim().contains(" ") }
                        DictationConfig.FILTER_PHRASES_ONLY -> wordsToDictatePayload.filter { it.word.trim().contains(" ") }
                        else -> wordsToDictatePayload
                    }
                    if (filtered.isEmpty()) {
                        Toast.makeText(context, "当前过滤下无符合条件的词条", Toast.LENGTH_SHORT).show()
                        return@DictationConfigBottomSheet
                    }
                    val title = if (selectedTab == 0) "今日错题复习" else "错与记错词重默"
                    onStartDictation(config, filtered, title)
                }
            )
        }
    }
}

/**
 * 字符级拼写比对加粗算法：
 * 找出 wrong 字符串中与 correct 不一致的错误字母区间：
 * - 相同字母：普通粗细警示红 (Color(0xFFD32F2F), FontWeight.Normal)
 * - 错写/颠倒/多写字母 (如 pervade 写成 prevade 的 "re")：
 *   特粗深红 + 下划线 + 浅红底色高亮 (Color(0xFFB71C1C), FontWeight.Black, TextDecoration.Underline, Color(0xFFFFCDD2))
 */
fun isUnwrittenToken(text: String): Boolean {
    val t = text.trim().lowercase()
    return t.isEmpty() || t == "未写" || t == "未写出" || t == "(未写)" || t == "（未写）" || t == "(未写出)" || t == "（未写出）" || t == "none" || t == "null" || t == "空白" || t == "没写"
}

fun buildHighlightedWrongSpelling(correct: String, wrong: String): AnnotatedString {
    return buildHighlightedWrongSpellingWithTarget(correct, wrong, "")
}

fun buildHighlightedWrongSpellingWithTarget(
    correct: String,
    wrong: String,
    highlightTarget: String = ""
): AnnotatedString {
    val cleanWrong = wrong.trim()
    if (isUnwrittenToken(cleanWrong)) {
        return buildAnnotatedString {
            withStyle(SpanStyle(color = Color(0xFFE53935), fontWeight = FontWeight.Bold)) {
                append("未写出")
            }
        }
    }

    val normalColor = Color(0xFFE53935)
    val boldColor = Color(0xFFD50000)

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
                        fontWeight = FontWeight.Black,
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
                    fontWeight = FontWeight.Black,
                    textDecoration = TextDecoration.Underline
                )
            ) {
                append(cleanWrong.substring(prefixEnd, suffixStart))
            }
        } else if (suffixStart == prefixEnd && prefixEnd < cleanWrong.length) {
            withStyle(
                SpanStyle(
                    color = boldColor,
                    fontWeight = FontWeight.Black,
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

/**
 * 错题卡片统一渲染组件：
 * 左侧正确标准答案 (序号 + 粗体单词 + 词性黄色胶囊 + 中文释义)
 * 右侧错误警示列 (误拼局部加粗对比 AnnotatedString + 词性误写 + 意思误写 + 发音喇叭)
 * 下部错因诊断条 (浅粉色背景 #FFF3F3 + 错因解析 + 累计统计)
 */
@Composable
fun ErrorWordItemCard(
    index: Int,
    item: WordItem,
    isDark: Boolean,
    onSpeak: () -> Unit
) {
    val norm = remember(item.word, item.pos, item.meaning) {
        DatabasePosNormalizer.normalizeWordItem(item, dbLookupFallback = false)
    }
    val wordErr = if (item.wordErrorCount > 0) item.wordErrorCount else item.errorCount
    val totalErr = wordErr + item.meaningErrorCount + item.posErrorCount

    val itemCardBg = if (isDark) Color(0xFF161928) else Color(0xFFF8FAFC)
    val itemBorderColor = if (isDark) Color(0xFF25293E) else Color(0xFFE2E8F0)
    val wordTextColor = if (isDark) Color.White else Color(0xFF111827)
    val meaningTextColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)
    val posBgColor = if (isDark) Color(0xFF2C2416) else Color(0xFFFEF3C7)
    val posTextColor = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)

    val isPhrase = item.word.trim().contains(" ")
    val rawWrongWord = item.lastWrongSpelling.trim()
    val rawWrongPos = item.lastWrongPos.trim()
    val rawWrongMeaning = item.lastWrongMeaning.trim()
    val isLongErrorText = rawWrongWord.length > 14 || rawWrongMeaning.length > 10
    val useVerticalPhraseLayout = isPhrase || isLongErrorText

    val isSpellingUnwritten = isUnwrittenToken(rawWrongWord)
    val hasSpecificWrongPos = rawWrongPos.isNotBlank() && !isUnwrittenToken(rawWrongPos)
    val hasSpecificWrongMeaning = rawWrongMeaning.isNotBlank() && !isUnwrittenToken(rawWrongMeaning)

    // 规则 A（单词本身未写出）：用户拼写未写出，且未单独提供具体的错误词性或释义。直接居中显示红色大字【未写出】
    val isRuleA = (isSpellingUnwritten || rawWrongWord == "未写出") && !hasSpecificWrongPos && !hasSpecificWrongMeaning

    // 规则 B（具体误拼，如 prevade）：用户有具体的拼写错误，展示误拼词（局部加粗下划线）。若词性/意思也错了，同行或下行紧凑展示错项
    val isRuleB = !isSpellingUnwritten && rawWrongWord != "未写出"

    // 规则 C（单词拼写正确，仅词性或意思错）：直接展示具体错项
    val isRuleC = (isSpellingUnwritten || rawWrongWord == "未写出") && (hasSpecificWrongPos || hasSpecificWrongMeaning)

    val highlightedWrongSpelling = remember(item.word, rawWrongWord, item.highlightBoldPart) {
        if (isRuleB) {
            buildHighlightedWrongSpellingWithTarget(
                correct = item.word,
                wrong = rawWrongWord,
                highlightTarget = item.highlightBoldPart
            )
        } else null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(itemCardBg)
            .border(0.8.dp, itemBorderColor, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (useVerticalPhraseLayout) {
            // 1. 上下清晰排布（所有短语 + 长错误词条）
            // 第一行：标准短语 + 右侧固定小喇叭 (32.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            text = "${index + 1}.",
                            color = if (isDark) Color(0xFF64748B) else Color(0xFF94A3B8),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = item.word,
                            color = wordTextColor,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (norm.pos.isNotBlank() || norm.meaning.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (norm.pos.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = posBgColor,
                                    modifier = Modifier.padding(end = 6.dp)
                                ) {
                                    Text(
                                        text = norm.pos,
                                        color = posTextColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            if (norm.meaning.isNotBlank()) {
                                Text(
                                    text = norm.meaning,
                                    color = meaningTextColor,
                                    fontSize = 12.5.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // 右侧固定放发音小喇叭 (32.dp)，保证永远固定在右上角、绝对不会被挤掉
                IconButton(
                    onClick = onSpeak,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_sound),
                        contentDescription = "朗读",
                        tint = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 第二行：红色错误警示区 (独立占一行，绝不和标准答案抢宽度)
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start
            ) {
                when {
                    isRuleA -> {
                        Text(
                            text = "未写出",
                            color = Color(0xFFE53935),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    isRuleB -> {
                        Text(
                            text = highlightedWrongSpelling ?: buildAnnotatedString {
                                withStyle(SpanStyle(color = Color(0xFFE53935))) {
                                    append(rawWrongWord)
                                }
                            },
                            fontSize = 15.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (hasSpecificWrongPos || hasSpecificWrongMeaning) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (hasSpecificWrongPos) {
                                    Text(
                                        text = "$rawWrongPos ",
                                        color = Color(0xFFE53935),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (hasSpecificWrongMeaning) {
                                    Text(
                                        text = rawWrongMeaning,
                                        color = Color(0xFFE53935),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    isRuleC -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (hasSpecificWrongPos) {
                                Text(
                                    text = "$rawWrongPos ",
                                    color = Color(0xFFE53935),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (hasSpecificWrongMeaning) {
                                Text(
                                    text = rawWrongMeaning,
                                    color = Color(0xFFE53935),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // 普通单词且错误内容较短：保持左右对照，加入严格防挤压保护
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左侧标准答案列 (weight 1.1f, padding end 6.dp)
                Column(
                    modifier = Modifier
                        .weight(1.1f)
                        .padding(end = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${index + 1}.",
                            color = if (isDark) Color(0xFF64748B) else Color(0xFF94A3B8),
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = item.word,
                            color = wordTextColor,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (norm.pos.isNotBlank() || norm.meaning.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (norm.pos.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = posBgColor,
                                    modifier = Modifier.padding(end = 6.dp)
                                ) {
                                    Text(
                                        text = norm.pos,
                                        color = posTextColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = norm.meaning,
                                color = meaningTextColor,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // 右侧红色错误警示列 (weight 0.9f, fill = false, padding horizontal 4.dp)
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(0.9f, fill = false)
                        .padding(horizontal = 4.dp)
                ) {
                    when {
                        isRuleA -> {
                            Text(
                                text = "未写出",
                                color = Color(0xFFE53935),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        isRuleB -> {
                            Text(
                                text = highlightedWrongSpelling ?: buildAnnotatedString {
                                    withStyle(SpanStyle(color = Color(0xFFE53935))) {
                                        append(rawWrongWord)
                                    }
                                },
                                fontSize = 18.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (hasSpecificWrongPos || hasSpecificWrongMeaning) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    if (hasSpecificWrongPos) {
                                        Text(
                                            text = "$rawWrongPos ",
                                            color = Color(0xFFE53935),
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                    if (hasSpecificWrongMeaning) {
                                        Text(
                                            text = rawWrongMeaning,
                                            color = Color(0xFFE53935),
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        isRuleC -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (hasSpecificWrongPos) {
                                    Text(
                                        text = "$rawWrongPos ",
                                        color = Color(0xFFE53935),
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                                if (hasSpecificWrongMeaning) {
                                    Text(
                                        text = rawWrongMeaning,
                                        color = Color(0xFFE53935),
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // 最右侧发音小喇叭按钮 (固定 28.dp)
                IconButton(
                    onClick = onSpeak,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_sound),
                        contentDescription = "朗读",
                        tint = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // 2. 下半部错因诊断条 (若 lastErrorExplanation 非空或有历史错误统计)
        if (item.lastErrorExplanation.isNotBlank() || totalErr > 0) {
            Spacer(modifier = Modifier.height(7.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isDark) Color(0xFF281C1E) else Color(0xFFFFF3F3))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.lastErrorExplanation.isNotBlank()) {
                        Text(
                            text = "💡 错因：${item.lastErrorExplanation}",
                            color = if (isDark) Color(0xFFF87171) else Color(0xFFDC2626),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                            lineHeight = 15.sp
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    if (totalErr > 0) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "累计: 词错${wordErr}·意错${item.meaningErrorCount}·性错${item.posErrorCount}",
                            color = if (isDark) Color(0xFFFCA5A5) else Color(0xFFEF4444),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
