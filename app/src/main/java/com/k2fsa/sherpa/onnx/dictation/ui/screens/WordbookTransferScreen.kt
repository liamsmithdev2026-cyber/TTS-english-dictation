package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.repository.TransferTrackScope
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookTransferResult
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookTransferStats
import com.k2fsa.sherpa.onnx.dictation.ui.components.WordbookCoverView
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmCardBorder
import kotlinx.coroutines.launch

/**
 * 词书转移全屏页：
 * 将源词书中所有未标熟词汇（未学习 / 复习中 / 未过熟词终检）整体并入目标词书「第0单元 <上一本书>」（置于第一单元之前）。
 * 选择源词书与目标词书时全程展示真实词书封面图片。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordbookTransferScreen(
    repository: WordbookRepository,
    onBack: () -> Unit,
    onOpenTargetWordbook: (Wordbook) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalAppColors.current.isDark

    val allWordbooks by repository.wordbooksFlow.collectAsState()
    val currentWordbook by repository.currentWordbookFlow.collectAsState()

    var statsMap by remember { mutableStateOf<Map<String, WordbookTransferStats>>(emptyMap()) }
    var isLoadingStats by remember { mutableStateOf(true) }
    var selectedSourceId by remember { mutableStateOf(currentWordbook?.id ?: allWordbooks.firstOrNull()?.id ?: "") }
    var selectedTargetId by remember { mutableStateOf("") }
    var selectedScope by remember { mutableStateOf(TransferTrackScope.WRITE_ONLY) }
    var removeFromSource by remember { mutableStateOf(true) }
    var showWordPreview by remember { mutableStateOf(true) }
    var isTransferring by remember { mutableStateOf(false) }
    var transferResult by remember { mutableStateOf<WordbookTransferResult?>(null) }

    LaunchedEffect(allWordbooks, currentWordbook?.id) {
        isLoadingStats = true
        statsMap = repository.getAllTransferStats()
        if (allWordbooks.none { it.id == selectedSourceId }) {
            selectedSourceId = currentWordbook?.id ?: allWordbooks.firstOrNull()?.id ?: ""
        }
        val candidates = allWordbooks.filter { it.id != selectedSourceId }
        if (candidates.none { it.id == selectedTargetId }) {
            selectedTargetId = candidates.firstOrNull()?.id ?: ""
        }
        isLoadingStats = false
    }

    LaunchedEffect(selectedSourceId, allWordbooks) {
        val candidates = allWordbooks.filter { it.id != selectedSourceId }
        if (candidates.none { it.id == selectedTargetId }) {
            selectedTargetId = candidates.firstOrNull()?.id ?: ""
        }
    }

    LaunchedEffect(selectedSourceId, statsMap) {
        val srcStats = statsMap[selectedSourceId] ?: return@LaunchedEffect
        selectedScope = when {
            srcStats.isWriteReadyToTransfer && !srcStats.isAllReadyToTransfer ->
                TransferTrackScope.WRITE_ONLY
            srcStats.isReadReadyToTransfer && !srcStats.isAllReadyToTransfer ->
                TransferTrackScope.READ_ACTIVE_ONLY
            else -> TransferTrackScope.ALL_UNMASTERED
        }
    }

    val sourceBook = allWordbooks.find { it.id == selectedSourceId }
    val targetBook = allWordbooks.find { it.id == selectedTargetId }
    val sourceStats = statsMap[selectedSourceId]
    val unmasteredWords: List<WordItem> = sourceStats?.wordsForScope(selectedScope) ?: emptyList()

    val pageBgModifier = if (isDark) {
        Modifier.background(DarkBackground)
    } else {
        Modifier.background(
            Brush.verticalGradient(
                colors = listOf(Color(0xFFFAF3E5), Color(0xFFFBF6EC), Color(0xFFFBF8F2))
            )
        )
    }

    val cardBg = if (isDark) CardBackground else Color.White
    val cardBorder = if (isDark) CardBorder else WarmCardBorder
    val goldAccent = if (isDark) AccentOrange else Color(0xFFC08A3E)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(pageBgModifier)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部导航栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = TextPrimary
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "词书转移",
                        color = TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "将剩余未标熟词并入下一本书「第0单元」一起听写",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            if (isLoadingStats) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = goldAccent)
                }
            } else if (allWordbooks.size < 2) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        border = BorderStroke(1.dp, cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(text = "📚", fontSize = 36.sp)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "至少需要 2 本词书才能进行词书转移",
                                color = TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "请先在首页导入下一本词书（例如 5-2），再来把当前书剩余未标熟词汇并入新书。",
                                color = TextSecondary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. 转出词书（来源书）—— 带封面图横向选择卡片
                    item {
                        SectionTitleRow(
                            stepLabel = "第 1 步",
                            title = "选择转出词书（提取未标熟词）",
                            accentColor = goldAccent
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(allWordbooks, key = { it.id }) { wb ->
                                val st = statsMap[wb.id]
                                val unmasteredCount = st?.unmasteredCount ?: 0
                                val isSelected = wb.id == selectedSourceId
                                SourceWordbookPickCard(
                                    wordbook = wb,
                                    unmasteredCount = unmasteredCount,
                                    isSelected = isSelected,
                                    isDark = isDark,
                                    cardBg = cardBg,
                                    defaultBorder = cardBorder,
                                    goldAccent = goldAccent,
                                    onClick = { selectedSourceId = wb.id }
                                )
                            }
                        }
                    }

                    // 2. 目标词书（导入到哪一本）—— 清晰展示每本词书封面图
                    item {
                        SectionTitleRow(
                            stepLabel = "第 2 步",
                            title = "选择导入到哪本词书（展示封面图）",
                            accentColor = goldAccent
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            allWordbooks.filter { it.id != selectedSourceId }.forEach { wb ->
                                val st = statsMap[wb.id]
                                val isTargetSelected = wb.id == selectedTargetId
                                TargetWordbookPickCard(
                                    wordbook = wb,
                                    stats = st,
                                    isSelected = isTargetSelected,
                                    isDark = isDark,
                                    cardBg = cardBg,
                                    defaultBorder = cardBorder,
                                    goldAccent = goldAccent,
                                    onClick = { selectedTargetId = wb.id }
                                )
                            }
                        }
                    }

                    // 3. 第 0 单元结构预览 & 选项
                    if (sourceBook != null && targetBook != null) {
                        item {
                            val unit0Name = "第0单元 ${sourceBook.title}"
                            val firstExistingChapter = targetBook.chapters.firstOrNull {
                                it.name.trim() != unit0Name.trim()
                            }?.name ?: "第一单元"

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = cardBg),
                                border = BorderStroke(1.dp, cardBorder)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = "选择转移轨道范围",
                                        color = TextPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    val scopeOptions = listOf(
                                        TransferTrackScope.WRITE_ONLY to "仅听写轨 (W · ${sourceStats?.writeUnmasteredCount ?: 0} 词)",
                                        TransferTrackScope.READ_ACTIVE_ONLY to "仅阅读轨待学 (R · ${sourceStats?.readActiveRemainingCount ?: 0} 词)",
                                        TransferTrackScope.ALL_UNMASTERED to "全书未标熟 (${sourceStats?.unmasteredCount ?: 0} 词)"
                                    )
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        scopeOptions.forEach { (scopeOpt, label) ->
                                            val isSelectedOpt = selectedScope == scopeOpt
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        if (isSelectedOpt) {
                                                            goldAccent
                                                        } else if (isDark) {
                                                            CardHighlight
                                                        } else {
                                                            Color(0xFFF6EFE4)
                                                        }
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (isSelectedOpt) goldAccent else cardBorder,
                                                        RoundedCornerShape(10.dp)
                                                    )
                                                    .clickable { selectedScope = scopeOpt }
                                                    .padding(horizontal = 11.dp, vertical = 7.dp)
                                            ) {
                                                Text(
                                                    text = label,
                                                    color = if (isSelectedOpt) Color.White else TextPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (isSelectedOpt) FontWeight.Bold else FontWeight.Medium,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    val day23CountNote = sourceStats?.readInDay2Or3Count ?: 0
                                    Text(
                                        text = if (day23CountNote > 0) {
                                            "阅读轨已有 $day23CountNote 词在 Day 2/3 全局复测池独立托管，无需随听写轨重复转移"
                                        } else {
                                            "阅读轨已进入 Day 2/3 的词由全局复测池独立托管，无需随听写轨重复转移"
                                        },
                                        color = TextSecondary,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp
                                    )

                                    Spacer(modifier = Modifier.height(14.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "转移后《${targetBook.title}》单元结构预览",
                                            color = TextPrimary,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    // 封面双向示意条
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (isDark) CardHighlight else Color(0xFFFAF5EB))
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            WordbookCoverView(
                                                title = sourceBook.title,
                                                coverPath = sourceBook.coverUri,
                                                modifier = Modifier
                                                    .width(42.dp)
                                                    .height(56.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column {
                                                Text(
                                                    text = sourceBook.title,
                                                    color = TextPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${unmasteredWords.size} 词未标熟",
                                                    color = goldAccent,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }

                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = null,
                                            tint = goldAccent,
                                            modifier = Modifier.padding(horizontal = 6.dp)
                                        )

                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = targetBook.title,
                                                    color = TextPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "插入至第0单元",
                                                    color = Color(0xFF10B981),
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            WordbookCoverView(
                                                title = targetBook.title,
                                                coverPath = targetBook.coverUri,
                                                modifier = Modifier
                                                    .width(42.dp)
                                                    .height(56.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    // 新单元位置示意
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isDark) Color(0xFF2B2214) else Color(0xFFFFFBEB))
                                            .border(1.dp, goldAccent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "★ $unit0Name",
                                            color = goldAccent,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "+${unmasteredWords.size} 词 · 置顶首位",
                                            color = goldAccent,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isDark) CardHighlight else Color(0xFFF5F3EF))
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = firstExistingChapter,
                                            color = TextSecondary,
                                            fontSize = 12.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "排在其后",
                                            color = TextMuted,
                                            fontSize = 11.sp
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    // 开关：是否同时从原书移出这些未标熟词
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { removeFromSource = !removeFromSource }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                            Text(
                                                text = "转移后从原词书移出这些未标熟词",
                                                color = TextPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = if (removeFromSource) "开启：原书只保留已标熟词，转出的词仅留在目标书；若原书已 100% 标熟，将自动归档并移除该词书" else "关闭：原书保留原词条（安全复制转入第0单元）",
                                                color = TextSecondary,
                                                fontSize = 11.5.sp
                                            )
                                        }
                                        Switch(
                                            checked = removeFromSource,
                                            onCheckedChange = { removeFromSource = it },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = goldAccent
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        // 4. 待转移未标熟词清单预览
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = cardBg),
                                border = BorderStroke(1.dp, cardBorder)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showWordPreview = !showWordPreview },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "待转移词汇预览 (${unmasteredWords.size} 词)",
                                                color = TextPrimary,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "当前范围：${selectedScope.label}",
                                                color = TextSecondary,
                                                fontSize = 11.5.sp
                                            )
                                        }
                                        Text(
                                            text = if (showWordPreview) "收起 ▲" else "展开 ▼",
                                            color = goldAccent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    if (showWordPreview) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        if (unmasteredWords.isEmpty()) {
                                            Text(
                                                text = "《${sourceBook.title}》在「${selectedScope.label}」范围内没有需要转移的词条 🎉",
                                                color = Color(0xFF10B981),
                                                fontSize = 13.sp
                                            )
                                        } else {
                                            val previewList = unmasteredWords.take(40)
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                previewList.forEach { item ->
                                                    val statusTag = when (item.studyStatus) {
                                                        0 -> "未学"
                                                        2 -> "终检"
                                                        else -> "复习"
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(if (isDark) CardHighlight else Color(0xFFF6EFE4))
                                                            .border(0.6.dp, cardBorder, RoundedCornerShape(10.dp))
                                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                                    ) {
                                                        Text(
                                                            text = "${item.word} · $statusTag",
                                                            color = TextPrimary,
                                                            fontSize = 12.sp,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                            if (unmasteredWords.size > 40) {
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Text(
                                                    text = "…… 还有其余 ${unmasteredWords.size - 40} 个未标熟词也将一并转入",
                                                    color = TextSecondary,
                                                    fontSize = 11.5.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }

                // 底部确认按钮栏
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = cardBg,
                    shadowElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(0.5.dp, cardBorder)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        val canTransfer = !isTransferring &&
                            sourceBook != null &&
                            targetBook != null &&
                            unmasteredWords.isNotEmpty()

                        Button(
                            onClick = {
                                if (!canTransfer) return@Button
                                val srcBook = sourceBook
                                val dstBook = targetBook
                                isTransferring = true
                                scope.launch {
                                    runCatching {
                                        repository.transferUnmasteredWords(
                                            sourceWordbookId = srcBook.id,
                                            targetWordbookId = dstBook.id,
                                            removeFromSource = removeFromSource,
                                            trackScope = selectedScope
                                        )
                                    }.onSuccess { result ->
                                        DualTrackStudySnapshotCache.invalidate()
                                        runCatching { WordbookHubSnapshotCache.warmUp(context, repository) }
                                        statsMap = repository.getAllTransferStats()
                                        transferResult = result
                                    }.onFailure { err ->
                                        Toast.makeText(context, "转移失败: ${err.message}", Toast.LENGTH_LONG).show()
                                    }
                                    isTransferring = false
                                }
                            },
                            enabled = canTransfer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = goldAccent,
                                contentColor = Color.White,
                                disabledContainerColor = if (isDark) CardHighlight else Color(0xFFE5DEC9),
                                disabledContentColor = TextMuted
                            )
                        ) {
                            if (isTransferring) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                val btnText = when {
                                    targetBook == null -> "请先选择目标词书"
                                    unmasteredWords.isEmpty() -> "当前范围暂无可转移词汇"
                                    else -> "确认转移 ${unmasteredWords.size} 词到《${targetBook.title}》第0单元"
                                }
                                Text(
                                    text = btnText,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 转移成功反馈弹窗（保留双方封面展示 + 一键跳转查看目标词书第0单元）
    val result = transferResult
    if (result != null) {
        AlertDialog(
            onDismissRequest = { transferResult = null },
            containerColor = cardBg,
            title = {
                Text(
                    text = if (result.transferredCount > 0) "词书转移完成" else "未发现可新增词汇",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        WordbookCoverView(
                            title = result.targetWordbook.title,
                            coverPath = result.targetWordbook.coverUri,
                            modifier = Modifier
                                .width(58.dp)
                                .height(78.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "目标词书：《${result.targetWordbook.title}》",
                                color = TextPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "新增单元：${result.unit0Name}",
                                color = goldAccent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "位置：已置于第一单元之前",
                                color = Color(0xFF10B981),
                                fontSize = 12.sp
                            )
                        }
                    }

                    Text(
                        text = buildString {
                            if (result.transferredCount > 0) {
                                append("成功转入 ${result.transferredCount} 个未标熟词到《${result.targetWordbook.title}》的「${result.unit0Name}」。")
                            } else {
                                append("未标熟词汇已全部存在于目标词书中。")
                            }
                            if (result.skippedDuplicateCount > 0) {
                                append("\n另有 ${result.skippedDuplicateCount} 个目标词书已包含的词汇已自动去重跳过。")
                            }
                            if (result.sourceBookAutoDeleted) {
                                append("\n原词书《${result.sourceTitle}》已 100% 标熟完成，已自动归档移除。")
                            } else if (result.removedFromSource) {
                                append("\n已从原词书《${result.sourceTitle}》移出上述转出词汇。")
                            }
                        },
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = result.targetWordbook
                        transferResult = null
                        onOpenTargetWordbook(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = goldAccent, contentColor = Color.White)
                ) {
                    Text("立即查看第0单元", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    transferResult = null
                    onBack()
                }) {
                    Text("返回仪表盘", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SectionTitleRow(
    stepLabel: String,
    title: String,
    accentColor: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(accentColor.copy(alpha = 0.16f))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = stepLabel,
                color = accentColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SourceWordbookPickCard(
    wordbook: Wordbook,
    unmasteredCount: Int,
    isSelected: Boolean,
    isDark: Boolean,
    cardBg: Color,
    defaultBorder: Color,
    goldAccent: Color,
    onClick: () -> Unit
) {
    val borderColor = if (isSelected) goldAccent else defaultBorder
    val containerColor = if (isSelected) {
        if (isDark) Color(0xFF282218) else Color(0xFFFFFBF2)
    } else cardBg

    Card(
        modifier = Modifier
            .width(196.dp)
            .shadow(if (isDark) 0.dp else 4.dp, RoundedCornerShape(18.dp), ambientColor = Color(0x12A88950))
            .clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (isSelected) 1.8.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WordbookCoverView(
                title = wordbook.title,
                coverPath = wordbook.coverUri,
                modifier = Modifier
                    .width(48.dp)
                    .height(64.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = wordbook.title,
                    color = TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (unmasteredCount > 0) "未标熟 $unmasteredCount 词" else "已全部标熟",
                    color = if (unmasteredCount > 0) goldAccent else Color(0xFF10B981),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (wordbook.isCurrent) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "当前在学",
                        color = TextMuted,
                        fontSize = 10.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun TargetWordbookPickCard(
    wordbook: Wordbook,
    stats: WordbookTransferStats?,
    isSelected: Boolean,
    isDark: Boolean,
    cardBg: Color,
    defaultBorder: Color,
    goldAccent: Color,
    onClick: () -> Unit
) {
    val borderColor = if (isSelected) goldAccent else defaultBorder
    val containerColor = if (isSelected) {
        if (isDark) Color(0xFF282218) else Color(0xFFFFFBF2)
    } else cardBg

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(if (isDark) 0.dp else 4.dp, RoundedCornerShape(20.dp), ambientColor = Color(0x10A88950))
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (isSelected) 1.8.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 醒目展示目标词书封面图片
            WordbookCoverView(
                title = wordbook.title,
                coverPath = wordbook.coverUri,
                modifier = Modifier
                    .width(60.dp)
                    .height(80.dp)
                    .shadow(if (isDark) 0.dp else 3.dp, RoundedCornerShape(12.dp))
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = wordbook.title,
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (wordbook.isCurrent) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(goldAccent.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "在学",
                                color = goldAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${wordbook.chapters.size} 个单元 · 共 ${stats?.totalCount ?: wordbook.totalWords} 词",
                    color = TextSecondary,
                    fontSize = 12.5.sp
                )
                Spacer(modifier = Modifier.height(3.dp))
                val mastered = stats?.masteredCount ?: 0
                val unmastered = stats?.unmasteredCount ?: (wordbook.totalWords - mastered).coerceAtLeast(0)
                Text(
                    text = "已标熟 $mastered 词 · 未标熟 $unmastered 词",
                    color = TextMuted,
                    fontSize = 11.5.sp
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) goldAccent else Color.Transparent)
                    .border(
                        width = 1.5.dp,
                        color = if (isSelected) goldAccent else TextMuted.copy(alpha = 0.5f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "已选中",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
