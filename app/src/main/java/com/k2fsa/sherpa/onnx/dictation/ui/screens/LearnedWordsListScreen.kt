package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.R
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.DisplaySettingsRepository
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.WordSortOrder
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.parser.PosAndMeaningFormatter
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.DictationConfigBottomSheet
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSurfaceDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialTerracotta
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGold
import kotlinx.coroutines.launch
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

/**
 * 专为【今日已学】与【全部已学】打造的双栏极简学习列表界面
 * 顶部仅保留两个清晰标签：[全部 (X)] 与 [错误 (Y)]
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LearnedWordsListScreen(
    screenTitle: String, // "今日已学" or "全部已学"
    wordbook: Wordbook?,
    repository: WordbookRepository,
    onBack: () -> Unit,
    onStartDictationSession: (DictationConfig, List<WordItem>, Int, List<WordItem>, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    BackHandler { onBack() }

    var allLoadedWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    // 双标签切换：0 -> 全部, 1 -> 错误
    var selectedFilterIndex by remember { mutableIntStateOf(0) }

    // 排序控制：默认原书顺序 / A 到 Z 正序 / Z 到 A 倒序 / 随机排序
    var currentSortOrder by remember { mutableStateOf(WordSortOrder.BOOK_ORIGINAL) }
    var randomSeedKey by remember { mutableIntStateOf(0) }

    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }
    var isMeaningVisible by remember { mutableStateOf(true) }

    var selectedAnchorWordId by remember { mutableStateOf<String?>(null) }
    var playingWordId by remember { mutableStateOf<String?>(null) }
    var showDictationConfigSheet by remember { mutableStateOf(false) }

    var activeActionWordItem by remember { mutableStateOf<WordItem?>(null) }

    val hideGradingRecords by DisplaySettingsRepository.hideGradingRecords.collectAsState()
    val showErrorStatsBadge by DisplaySettingsRepository.showErrorStatsBadge.collectAsState()
    val showConsecutiveCorrect by DisplaySettingsRepository.showConsecutiveCorrect.collectAsState()
    val targetConsecutiveCorrect by DisplaySettingsRepository.targetConsecutiveCorrect.collectAsState()

    // 重新加载数据
    fun loadData() {
        scope.launch {
            isLoading = true
            val wbId = wordbook?.id
            val words = if (screenTitle == "今日已学") {
                repository.getTodayLearnedWords(wbId)
            } else {
                repository.getAllLearnedWords(wbId)
            }
            allLoadedWords = words
            isLoading = false
        }
    }

    LaunchedEffect(screenTitle, wordbook?.id) {
        loadData()
    }

    // 筛选计算
    val allCount = allLoadedWords.size
    val errorWordsList = remember(allLoadedWords) {
        allLoadedWords.filter {
            (if (it.wordErrorCount > 0) it.wordErrorCount else it.errorCount) > 0 ||
                    it.posErrorCount > 0 || it.meaningErrorCount > 0
        }
    }
    val errorCount = errorWordsList.size

    val filteredByTab = if (selectedFilterIndex == 1) errorWordsList else allLoadedWords

    val displayWords = remember(filteredByTab, searchQuery) {
        if (searchQuery.isBlank()) {
            filteredByTab
        } else {
            val q = searchQuery.trim().lowercase()
            filteredByTab.filter {
                it.word.lowercase().contains(q) || it.meaning.lowercase().contains(q)
            }
        }
    }

    val sortedWords = remember(displayWords, currentSortOrder, randomSeedKey) {
        when (currentSortOrder) {
            WordSortOrder.BOOK_ORIGINAL -> displayWords
            WordSortOrder.ALPHA_ASC -> displayWords.sortedBy { it.word.lowercase() }
            WordSortOrder.ALPHA_DESC -> displayWords.sortedByDescending { it.word.lowercase() }
            WordSortOrder.RANDOM_SHUFFLE -> displayWords.shuffled()
        }
    }

    // TXT 导出启动器
    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                        BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8)).use { writer ->
                            writer.write("# 词单导出: $screenTitle\n")
                            writer.write("# 导出条目数: ${sortedWords.size}\n\n")
                            sortedWords.forEach { item ->
                                val formatted = PosAndMeaningFormatter.format(item.word, item.pos, item.meaning)
                                if (item.word.contains(" ")) {
                                    writer.write("${item.word}|${formatted.meaning}\n")
                                } else {
                                    val posPart = if (formatted.pos.isNotBlank()) "${formatted.pos} " else ""
                                    writer.write("${item.word}  ${posPart}${formatted.meaning}\n")
                                }
                            }
                        }
                    }
                    Toast.makeText(context, "成功导出 ${sortedWords.size} 个词条到 TXT 文件", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    Toast.makeText(context, "导出失败: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val isDark = LocalAppColors.current.isDark
    val pageBg = DarkBackground

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. 顶部标题栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "返回",
                            tint = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text(
                            text = screenTitle,
                            color = TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (screenTitle == "今日已学") "今日记忆与复习动态" else "历史已学/已标熟词库",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { isSearchActive = !isSearchActive }) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "搜索",
                            tint = if (isSearchActive) AccentOrange else TextSecondary
                        )
                    }
                    IconButton(onClick = {
                        isMeaningVisible = !isMeaningVisible
                        Toast.makeText(
                            context,
                            if (isMeaningVisible) "已显示中文释义" else "已隐藏中文释义 (默写模式)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }) {
                        Icon(
                            painter = painterResource(
                                id = if (isMeaningVisible) R.drawable.ic_eye_visible else R.drawable.ic_eye_hidden
                            ),
                            contentDescription = "遮罩释义",
                            tint = if (isMeaningVisible) AccentOrange else TextMuted
                        )
                    }
                }
            }

            // 搜索框（若展开）
            if (isSearchActive) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜索单词或释义...", color = TextMuted) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentOrange,
                        unfocusedBorderColor = CardBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            }

            // 2. 核心双栏筛选按键：[ 全部 (X) ] vs [ 错误 (Y) ]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DualTabButton(
                    text = "全部 ($allCount)",
                    isSelected = (selectedFilterIndex == 0),
                    selectedColor = AccentOrange,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedFilterIndex = 0 }
                )
                DualTabButton(
                    text = "错误 ($errorCount)",
                    isSelected = (selectedFilterIndex == 1),
                    selectedColor = EditorialTerracotta,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedFilterIndex = 1 }
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 排序控制与词数展示行
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "共 ${sortedWords.size} 词",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )

                var sortMenuExpanded by remember { mutableStateOf(false) }
                val sortLabel = when (currentSortOrder) {
                    WordSortOrder.BOOK_ORIGINAL -> "1. 默认排序"
                    WordSortOrder.ALPHA_ASC -> "2. A 到 Z 正序"
                    WordSortOrder.ALPHA_DESC -> "3. Z 到 A 倒序"
                    WordSortOrder.RANDOM_SHUFFLE -> "4. 随机排序"
                }

                Box {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (LocalAppColors.current.isDark) Color(0xFF25293C) else Color(0xFFEEF2F6))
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
                                    color = if (currentSortOrder == WordSortOrder.BOOK_ORIGINAL) AccentOrange else TextPrimary,
                                    fontWeight = if (currentSortOrder == WordSortOrder.BOOK_ORIGINAL) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                sortMenuExpanded = false
                                currentSortOrder = WordSortOrder.BOOK_ORIGINAL
                                Toast.makeText(context, "已切换为 1. 默认排序 (原书顺序)", Toast.LENGTH_SHORT).show()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "2. A 到 Z 正序",
                                    color = if (currentSortOrder == WordSortOrder.ALPHA_ASC) AccentOrange else TextPrimary,
                                    fontWeight = if (currentSortOrder == WordSortOrder.ALPHA_ASC) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                sortMenuExpanded = false
                                currentSortOrder = WordSortOrder.ALPHA_ASC
                                Toast.makeText(context, "已切换为 2. A 到 Z 正序", Toast.LENGTH_SHORT).show()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "3. Z 到 A 倒序",
                                    color = if (currentSortOrder == WordSortOrder.ALPHA_DESC) AccentOrange else TextPrimary,
                                    fontWeight = if (currentSortOrder == WordSortOrder.ALPHA_DESC) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                sortMenuExpanded = false
                                currentSortOrder = WordSortOrder.ALPHA_DESC
                                Toast.makeText(context, "已切换为 3. Z 到 A 倒序", Toast.LENGTH_SHORT).show()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "4. 随机排序",
                                    color = if (currentSortOrder == WordSortOrder.RANDOM_SHUFFLE) AccentOrange else TextPrimary,
                                    fontWeight = if (currentSortOrder == WordSortOrder.RANDOM_SHUFFLE) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                sortMenuExpanded = false
                                currentSortOrder = WordSortOrder.RANDOM_SHUFFLE
                                randomSeedKey++
                                Toast.makeText(context, "已打乱列表为 4. 随机排序", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 3. 词条列表主区域
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = AccentOrange)
                }
            } else if (sortedWords.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(
                            text = if (selectedFilterIndex == 1) "🎉 棒极了！此范围内暂无错题记录"
                            else if (screenTitle == "今日已学") "📭 今日暂无学习记录\n听写或导入批改后将在此自动汇总"
                            else "📭 暂无已学词条",
                            color = TextSecondary,
                            fontSize = 14.sp,
                            lineHeight = 22.sp,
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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = sortedWords,
                        key = { _, item -> item.id },
                        contentType = { _, _ -> "learned_word_card" }
                    ) { index, item ->
                        val isSelected = (selectedAnchorWordId == item.id)
                        val isSpeakingThis = (playingWordId == item.id)

                        LearnedWordItemCard(
                            wordItem = item,
                            index = index + 1,
                            isSelected = isSelected,
                            isSpeaking = isSpeakingThis,
                            isMeaningVisible = isMeaningVisible,
                            hideGradingRecords = hideGradingRecords,
                            showErrorStatsBadge = showErrorStatsBadge,
                            showConsecutiveCorrect = showConsecutiveCorrect,
                            targetConsecutiveCorrect = targetConsecutiveCorrect,
                            onClick = {
                                selectedAnchorWordId = if (isSelected) null else item.id
                            },
                            onPronounce = {
                                playingWordId = item.id
                                scope.launch {
                                    try {
                                        SherpaTtsEngineManager.speakWithFallback(context, item.word)
                                    } catch (_: Exception) {
                                    } finally {
                                        playingWordId = null
                                    }
                                }
                            },
                            onLongClick = {
                                activeActionWordItem = item
                            }
                        )
                    }

                    item(key = "list_bottom_spacer") {
                        Spacer(modifier = Modifier.height(96.dp))
                    }
                }
            }
        }

        // 4. 底部悬浮操作胶囊栏 [✍️ 听写] + [📄 导出] (白天纯白微光阴影 + 黑夜深色自适应)
        val isDark = LocalAppColors.current.isDark
        val barBg = CardBackground.copy(alpha = 0.96f)
        val barBorder = CardBorder
        val exportBtnBg = CardHighlight
        val exportBtnText = TextPrimary
        val exportBtnBorder = CardBorder
        val playBtnBg = if (isDark) WarmGold else EditorialSurfaceDark
        val playBtnFg = if (isDark) EditorialSurfaceDark else EditorialInkOnDark

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 20.dp, start = 20.dp, end = 20.dp)
                .shadow(
                    elevation = if (isDark) 4.dp else 10.dp,
                    shape = RoundedCornerShape(28.dp),
                    ambientColor = if (isDark) Color(0x20000000) else Color(0x15000000),
                    spotColor = if (isDark) Color(0x40000000) else Color(0x20000000)
                )
                .clip(RoundedCornerShape(28.dp))
                .background(barBg)
                .border(1.dp, barBorder, RoundedCornerShape(28.dp))
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 听写按钮
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(playBtnBg)
                        .clickable {
                            if (sortedWords.isEmpty()) {
                                Toast.makeText(context, "当前列表暂无可听写的单词", Toast.LENGTH_SHORT).show()
                            } else {
                                showDictationConfigSheet = true
                            }
                        }
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_dictation_pen),
                        contentDescription = null,
                        tint = playBtnFg,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "听写 (${sortedWords.size})",
                        color = playBtnFg,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // 导出按钮
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(exportBtnBg)
                        .border(1.dp, exportBtnBorder, RoundedCornerShape(20.dp))
                        .clickable {
                            if (sortedWords.isEmpty()) {
                                Toast.makeText(context, "当前列表暂无可导出的单词", Toast.LENGTH_SHORT).show()
                            } else {
                                val filterTag = if (selectedFilterIndex == 1) "_错题" else ""
                                val fileName = "${screenTitle}${filterTag}_${sortedWords.size}词.txt"
                                exportTxtLauncher.launch(fileName)
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_export_doc),
                        contentDescription = null,
                        tint = exportBtnText,
                        modifier = Modifier.size(15.dp)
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

        // 听写参数弹窗
        if (showDictationConfigSheet) {
            val targetWords = sortedWords
            val planSummary = if (selectedFilterIndex == 1) {
                "🎯 专项弱项听写：当前锁定【${screenTitle} - 错题】，共 ${targetWords.size} 词"
            } else {
                "📚 ${screenTitle}听写：共 ${targetWords.size} 词"
            }

            DictationConfigBottomSheet(
                planSummaryText = planSummary,
                onDismiss = { showDictationConfigSheet = false },
                onStartDictation = { config ->
                    showDictationConfigSheet = false
                    val filteredByType = when (config.contentFilter) {
                        DictationConfig.FILTER_WORDS_ONLY -> targetWords.filter { !it.word.trim().contains(" ") }
                        DictationConfig.FILTER_PHRASES_ONLY -> targetWords.filter { it.word.trim().contains(" ") }
                        else -> targetWords
                    }
                    if (filteredByType.isEmpty()) {
                        Toast.makeText(context, "当前选择下没有符合条件的单词/短语", Toast.LENGTH_SHORT).show()
                        return@DictationConfigBottomSheet
                    }
                    val isRandom = config.isRandomOrder || (currentSortOrder == WordSortOrder.RANDOM_SHUFFLE)
                    val sessionMode = if (isRandom) "RANDOM" else "SEQUENTIAL"
                    val anchorIndex = if (isRandom) 0 else DictationConfig.resolveSmartStartIndex(
                        fullOrderedList = targetWords,
                        filteredList = filteredByType,
                        anchorWordId = selectedAnchorWordId
                    )

                    onStartDictationSession(config.copy(isRandomOrder = isRandom), filteredByType, anchorIndex, targetWords, sessionMode)
                }
            )
        }

        // 词条长按操作菜单
        if (activeActionWordItem != null) {
            val item = activeActionWordItem!!
            AlertDialog(
                onDismissRequest = { activeActionWordItem = null },
                containerColor = CardBackground,
                shape = RoundedCornerShape(16.dp),
                title = {
                    Column {
                        Text(item.word, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        val formatted = PosAndMeaningFormatter.format(item.word, item.pos, item.meaning)
                        val sub = if (formatted.pos.isNotBlank()) "[${formatted.pos}] ${formatted.meaning}" else formatted.meaning
                        Text(sub, color = TextSecondary, fontSize = 12.sp, maxLines = 1)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    val targetId = item.id
                                    val wbId = wordbook?.id ?: ""
                                    activeActionWordItem = null
                                    scope.launch {
                                        val newStatus = if (item.studyStatus == 3) 1 else 3
                                        repository.updateWordStudyStatus(wbId, targetId, newStatus)
                                        loadData()
                                        Toast.makeText(context, if (newStatus == 3) "✅ 已标记为已标熟" else "已取消标熟 (恢复复习)", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(vertical = 10.dp, horizontal = 12.dp)
                        ) {
                            Text(if (item.studyStatus == 3) "↩️ 取消标熟 (恢复复习)" else "✅ 标记为已标熟", color = TextPrimary, fontSize = 14.sp)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    val target = item
                                    val wbId = wordbook?.id ?: ""
                                    activeActionWordItem = null
                                    Toast.makeText(context, "正在联网查询发音: ${target.word}...", Toast.LENGTH_SHORT).show()
                                    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                        val isUk = SherpaTtsEngineManager.isUkAccent()
                                        val res = com.k2fsa.sherpa.onnx.dictation.engine.DictionaryAudioFallback
                                            .fetchOnlinePronunciationAndRecord(context, target.word, isUk)
                                        val resolvedPhone = if (isUk) {
                                            res.phoneticUk.ifBlank { res.phoneticUs }
                                        } else {
                                            res.phoneticUs.ifBlank { res.phoneticUk }
                                        }
                                        if (resolvedPhone.isNotBlank() && wbId.isNotBlank()) {
                                            repository.updateWordPhonetic(wbId, target.id, resolvedPhone)
                                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                allLoadedWords = allLoadedWords.map {
                                                    if (it.id == target.id) it.copy(phonetic = resolvedPhone) else it
                                                }
                                            }
                                        }
                                        if (res.audioDownloaded) {
                                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                playingWordId = target.id
                                                val phoneTip = if (resolvedPhone.isNotBlank()) " [$resolvedPhone]" else ""
                                                Toast.makeText(context, "✅ 已联网记录真人发音: ${target.word}$phoneTip", Toast.LENGTH_SHORT).show()
                                            }
                                            com.k2fsa.sherpa.onnx.dictation.engine.DictionaryAudioFallback
                                                .playCachedAudioIfExists(context, target.word, isUk)
                                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                if (playingWordId == target.id) playingWordId = null
                                            }
                                        } else {
                                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                val tip = res.errorMessage.ifBlank { "请检查网络后重试" }
                                                Toast.makeText(context, "联网查音失败: $tip", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                                .padding(vertical = 10.dp, horizontal = 12.dp)
                        ) {
                            Text("🌐 联网查音并记录", color = TextPrimary, fontSize = 14.sp)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    val target = item
                                    activeActionWordItem = null
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("word", target.word))
                                    Toast.makeText(context, "已复制: ${target.word}", Toast.LENGTH_SHORT).show()
                                }
                                .padding(vertical = 10.dp, horizontal = 12.dp)
                        ) {
                            Text("📋 复制单词", color = TextPrimary, fontSize = 14.sp)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeActionWordItem = null }) {
                        Text("关闭", color = TextSecondary)
                    }
                }
            )
        }
    }
}

@Composable
private fun DualTabButton(
    text: String,
    isSelected: Boolean,
    selectedColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val unselectedBg = CardHighlight
    val unselectedBorder = CardBorder
    val unselectedTextColor = TextSecondary
    val selectedBg = if (selectedColor == AccentOrange) {
        if (isDark) WarmGold else EditorialSurfaceDark
    } else selectedColor
    val selectedTextColor = if (selectedColor == AccentOrange && isDark) EditorialSurfaceDark else Color.White

    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (isSelected) selectedBg else unselectedBg)
            .border(
                1.dp,
                if (isSelected) selectedBg else unselectedBorder,
                RoundedCornerShape(20.dp)
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (isSelected) selectedTextColor else unselectedTextColor,
            fontSize = 14.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LearnedWordItemCard(
    wordItem: WordItem,
    index: Int,
    isSelected: Boolean,
    isSpeaking: Boolean,
    isMeaningVisible: Boolean,
    hideGradingRecords: Boolean = false,
    showErrorStatsBadge: Boolean = false,
    showConsecutiveCorrect: Boolean = false,
    targetConsecutiveCorrect: Int = 3,
    onClick: () -> Unit,
    onPronounce: () -> Unit,
    onLongClick: () -> Unit
) {
    val cardShape = RoundedCornerShape(14.dp)
    val formatted = remember(wordItem.word, wordItem.pos, wordItem.partOfSpeech, wordItem.meaning) {
        val rawPos = if (!wordItem.pos.isNullOrBlank()) wordItem.pos else wordItem.partOfSpeech
        PosAndMeaningFormatter.format(wordItem.word, rawPos, wordItem.meaning)
    }

    val totalErrors = (if (wordItem.wordErrorCount > 0) wordItem.wordErrorCount else wordItem.errorCount) +
            wordItem.posErrorCount + wordItem.meaningErrorCount

    val isDark = LocalAppColors.current.isDark
    val cardBg = if (isSelected) {
        if (isDark) Color(0xFF2E334D) else Color(0xFFEFF6FF)
    } else {
        if (isDark) Color(0xFF1E2235) else Color(0xFFFFFFFF)
    }
    val cardBorderColor = if (isSelected) {
        if (isDark) Color.White.copy(alpha = 0.8f) else Color(0xFF3B82F6)
    } else {
        if (isDark) CardBorder else Color(0xFFE2E8F0)
    }
    val wordColor = if (isSelected) {
        if (isDark) Color.White else Color(0xFF1D4ED8)
    } else {
        if (isDark) Color.White else Color(0xFF111827)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = CardDefaults.outlinedCardBorder().copy(
            brush = androidx.compose.ui.graphics.SolidColor(cardBorderColor)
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
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "$index.",
                        color = TextMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.width(6.dp))

                    Text(
                        text = wordItem.word,
                        color = wordColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (wordItem.phonetic.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = wordItem.phonetic,
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }

                // 发音小喇叭
                IconButton(
                    onClick = onPronounce,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_mic),
                        contentDescription = "发音",
                        tint = if (isSpeaking) AccentOrange else Color(0xFF38BDF8),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 中文释义 + 词性徽章
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (formatted.pos.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF38BDF8).copy(alpha = 0.15f))
                            .border(0.8.dp, Color(0xFF38BDF8).copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = formatted.pos,
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }

                if (isMeaningVisible) {
                    Text(
                        text = formatted.meaning,
                        color = TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .height(18.dp)
                            .width(80.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF2C3147))
                    )
                }
            }

            // 错误次数明细标签 (受【显示设置】集中调控，默认关闭隐藏)
            if (showErrorStatsBadge && totalErrors > 0) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val wordErr = if (wordItem.wordErrorCount > 0) wordItem.wordErrorCount else wordItem.errorCount
                    if (wordErr > 0) {
                        ErrorStatPill(label = "词错 $wordErr", color = Color(0xFFEF4444))
                    }
                    if (wordItem.posErrorCount > 0) {
                        ErrorStatPill(label = "性错 ${wordItem.posErrorCount}", color = Color(0xFFF59E0B))
                    }
                    if (wordItem.meaningErrorCount > 0) {
                        ErrorStatPill(label = "意错 ${wordItem.meaningErrorCount}", color = Color(0xFFEC4899))
                    }
                }
            }

            // 连续全对与标熟进度标签 (受【显示设置】集中调控，默认关闭隐藏)
            if (showConsecutiveCorrect && wordItem.studyStatus != 3) {
                val targetStreak = targetConsecutiveCorrect.coerceAtLeast(2)
                val streak = maxOf(wordItem.seqCorrectStreak, wordItem.consecutiveCorrectCount)
                val hasSeqProgress = streak > 0
                val hasDailyProgress = wordItem.dailyCorrectDayStreak > 0
                if (hasSeqProgress || hasDailyProgress || wordItem.isInFinalCheck || wordItem.studyStatus == 2) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (streak >= targetStreak || wordItem.isInFinalCheck || wordItem.studyStatus == 2) {
                            ErrorStatPill(label = "🎯 已全对 $streak/$targetStreak 次 (进入熟词终检)", color = Color(0xFF10B981))
                        } else if (streak in 1 until targetStreak) {
                            ErrorStatPill(label = "🌱 顺序全对 $streak/$targetStreak", color = Color(0xFF059669))
                        }
                        if (wordItem.dailyCorrectDayStreak > 0) {
                            ErrorStatPill(label = "🔥 今日完成连对 ${wordItem.dailyCorrectDayStreak}/3 天", color = Color(0xFFF97316))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorStatPill(label: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.12f))
            .border(0.8.dp, color.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text = label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}
