package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.k2fsa.sherpa.onnx.dictation.model.ErrorBatchRecord
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.parser.PosAndMeaningFormatter
import com.k2fsa.sherpa.onnx.dictation.repository.DictationHistoryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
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
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 专为【今日多遍错题复习】打造的全屏独立新界面
 * 解决原先半屏黑弹窗局促、黑底黑字看不清、多批次错题难以管理的问题
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayReviewScreen(
    repository: WordbookRepository,
    onBack: () -> Unit,
    onStartReviewDictation: (DictationConfig, List<WordItem>, String) -> Unit,
    onOpenAiErrorImport: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalAppColors.current.isDark

    val errorBatches by DictationHistoryRepository.errorBatchesFlow.collectAsState()
    val todayBatches = remember(errorBatches) {
        DictationHistoryRepository.getTodayErrorBatches().sortedByDescending { it.timestamp }
    }

    // 选中的批次 ID 集合 (默认全选)
    var selectedBatchIds by remember(todayBatches) {
        mutableStateOf(todayBatches.map { it.id }.toSet())
    }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    // 汇总去重后的所有选中单词文本
    val combinedWordTexts = remember(selectedBatchIds, todayBatches) {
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

    var showConfigSheet by remember { mutableStateOf(false) }
    var wordsToReviewPayload by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var playingWordText by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. 顶部导航与标题栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = TextPrimary
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "今日错题复习",
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "针对今日多次听写批改产生的错词进行专项重默",
                        color = TextSecondary,
                        fontSize = 11.5.sp
                    )
                }
            }

            if (todayBatches.isEmpty()) {
                // 空状态：今日暂无错题
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = CardBackground),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = androidx.compose.ui.graphics.SolidColor(CardBorder)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(if (isDark) Color(0xFF163228) else Color(0xFFD1FAE5)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = "🎉", fontSize = 32.sp)
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "今日暂无待复习错题",
                                color = TextPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "今日听写尚未暴露错词，或已全部掌握。\n在听写完成后前往上传批改 TXT 文件，错词将在此按批次自动归档。",
                                color = TextSecondary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Button(
                                onClick = onOpenAiErrorImport,
                                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_hub_error_import),
                                    contentDescription = null,
                                    tint = DarkBackground,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "前往上传批改 TXT",
                                    color = DarkBackground,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            } else {
                // 今日存在错题批次
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        // 顶部快捷批次筛选栏
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = CardBackground),
                            border = CardDefaults.outlinedCardBorder().copy(
                                brush = androidx.compose.ui.graphics.SolidColor(CardBorder)
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "共 ${todayBatches.size} 批听写错题",
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "已选 ${combinedWordTexts.size} 词 (去重)",
                                        color = AccentOrange,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // 快捷键 1：仅复习最新一次
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(CardHighlight)
                                            .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                                            .clickable {
                                                val latest = todayBatches.firstOrNull()
                                                if (latest != null) {
                                                    selectedBatchIds = setOf(latest.id)
                                                    Toast.makeText(context, "已勾选最新第 ${latest.batchIndexToday} 次错题", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "⚡ 仅复习最新一次",
                                            color = TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }

                                    // 快捷键 2：全选今日全部批次
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(CardHighlight)
                                            .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                                            .clickable {
                                                selectedBatchIds = todayBatches.map { it.id }.toSet()
                                                Toast.makeText(context, "已全选今日所有错题批次", Toast.LENGTH_SHORT).show()
                                            }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "☑️ 全选今日所有",
                                            color = AccentOrange,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 错题批次列表卡片展示
                    items(
                        items = todayBatches,
                        key = { it.id },
                        contentType = { "review_batch" }
                    ) { batch ->
                        val isSelected = selectedBatchIds.contains(batch.id)
                        val timeStr = remember(batch.timestamp) { timeFormat.format(Date(batch.timestamp)) }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedBatchIds = if (isSelected) {
                                        selectedBatchIds - batch.id
                                    } else {
                                        selectedBatchIds + batch.id
                                    }
                                },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) {
                                    if (isDark) Color(0xFF22283C) else Color(0xFFFFF9EE)
                                } else {
                                    CardBackground
                                }
                            ),
                            border = CardDefaults.outlinedCardBorder().copy(
                                brush = androidx.compose.ui.graphics.SolidColor(
                                    if (isSelected) AccentOrange else CardBorder
                                )
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = { checked ->
                                                selectedBatchIds = if (checked) {
                                                    selectedBatchIds + batch.id
                                                } else {
                                                    selectedBatchIds - batch.id
                                                }
                                            },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = AccentOrange,
                                                checkmarkColor = DarkBackground,
                                                uncheckedColor = TextSecondary
                                            ),
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "今日第 ${batch.batchIndexToday} 次听写批改",
                                                color = if (isSelected) AccentOrange else TextPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "批改入库时间: $timeStr",
                                                color = TextSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (batch.isReviewedToday) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (isDark) Color(0xFF133324) else Color(0xFFDCFCE7),
                                                modifier = Modifier.padding(end = 6.dp)
                                            ) {
                                                Text(
                                                    text = "已重默",
                                                    color = if (isDark) Color(0xFF34D399) else Color(0xFF15803D),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color(0xFFEF4444).copy(alpha = 0.12f)
                                        ) {
                                            Text(
                                                text = "${batch.errorWords.size} 词",
                                                color = Color(0xFFEF4444),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider(color = CardBorder.copy(alpha = 0.6f), thickness = 0.6.dp)
                                Spacer(modifier = Modifier.height(10.dp))

                                // 错词列表展示
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    batch.errorWords.forEachIndexed { idx, wordText ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(CardHighlight)
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${idx + 1}.",
                                                    color = TextMuted,
                                                    fontSize = 12.sp
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = wordText,
                                                    color = TextPrimary,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            IconButton(
                                                onClick = {
                                                    playingWordText = wordText
                                                    scope.launch {
                                                        try {
                                                            SherpaTtsEngineManager.speakWithFallback(context, wordText)
                                                        } catch (_: Exception) {
                                                        } finally {
                                                            playingWordText = null
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_sound),
                                                    contentDescription = "发音",
                                                    tint = if (playingWordText == wordText) AccentOrange else TextSecondary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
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
        }

        // 底部固定操作栏：开始复习已选错题
        if (todayBatches.isNotEmpty()) {
            val bottomBarBg = CardBackground
            val bottomBarBorder = CardBorder

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                color = bottomBarBg,
                shadowElevation = if (isDark) 4.dp else 10.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, bottomBarBorder)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Button(
                        onClick = {
                            if (combinedWordTexts.isEmpty()) {
                                Toast.makeText(context, "请先勾选需要复习的错题批次", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            scope.launch {
                                val currentWbId = repository.currentWordbookFlow.value?.id ?: ""
                                var words = repository.getWordsByText(currentWbId, combinedWordTexts)
                                if (words.size < combinedWordTexts.size) {
                                    val missing = combinedWordTexts.filter { text ->
                                        words.none { it.word.equals(text, ignoreCase = true) }
                                    }.map { text ->
                                        WordItem(word = text, meaning = "复习错题", chapterId = "", chapterName = "今日错题复习")
                                    }
                                    words = words + missing
                                }
                                wordsToReviewPayload = words
                                showConfigSheet = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_dictation_pen),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "开始复习已选错题 (共 ${combinedWordTexts.size} 词)",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 听写参数弹窗
        if (showConfigSheet && wordsToReviewPayload.isNotEmpty()) {
            DictationConfigBottomSheet(
                planSummaryText = "🎯 今日错题复习：已选 ${selectedBatchIds.size} 批，共 ${wordsToReviewPayload.size} 个错词进行针对性强化重默",
                onDismiss = { showConfigSheet = false },
                onStartDictation = { config ->
                    showConfigSheet = false
                    val filtered = when (config.contentFilter) {
                        DictationConfig.FILTER_WORDS_ONLY -> wordsToReviewPayload.filter { !it.word.trim().contains(" ") }
                        DictationConfig.FILTER_PHRASES_ONLY -> wordsToReviewPayload.filter { it.word.trim().contains(" ") }
                        else -> wordsToReviewPayload
                    }
                    if (filtered.isEmpty()) {
                        Toast.makeText(context, "当前过滤下无符合条件的词条", Toast.LENGTH_SHORT).show()
                        return@DictationConfigBottomSheet
                    }
                    scope.launch {
                        DictationHistoryRepository.markBatchesReviewed(context, selectedBatchIds)
                    }
                    onStartReviewDictation(config, filtered, "今日错题复习")
                }
            )
        }
    }
}
