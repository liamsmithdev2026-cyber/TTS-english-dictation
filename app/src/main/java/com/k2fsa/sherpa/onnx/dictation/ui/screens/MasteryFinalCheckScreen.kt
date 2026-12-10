package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.k2fsa.sherpa.onnx.dictation.model.DisplaySettingsRepository
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.DictationConfigBottomSheet
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrangeTransparent
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

/**
 * 【熟词终检 (MasteryFinalCheckScreen)】独立全屏模块
 * 针对“顺序连对满 3 次”的准熟词进行乱序抽检，过关即自动标熟毕业
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MasteryFinalCheckScreen(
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

    var poolWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var playingWordId by remember { mutableStateOf<String?>(null) }
    var showConfigSheet by remember { mutableStateOf(false) }
    var isMeaningVisible by remember { mutableStateOf(true) }

    val targetConsecutiveCorrect by DisplaySettingsRepository.targetConsecutiveCorrect.collectAsState()
    val effectiveTargetStreak = targetConsecutiveCorrect.coerceAtLeast(2)

    fun loadPoolWords() {
        scope.launch {
            isLoading = true
            if (currentWbId.isNotBlank()) {
                val all = repository.getWords(currentWbId)
                val targetStreak = DisplaySettingsRepository.getTargetConsecutiveCorrect(context).coerceAtLeast(2)
                poolWords = all.filter {
                    val streak = maxOf(it.seqCorrectStreak, it.consecutiveCorrectCount)
                    it.studyStatus != 3 && (
                        (it.isInheritedMasteryCheck && it.studyStatus == 2) ||
                            ((it.isInFinalCheck || it.studyStatus == 2) && streak >= targetStreak) ||
                            streak >= targetStreak
                        )
                }.sortedWith(
                    compareByDescending<WordItem> { if (it.isInheritedMasteryCheck) 1 else 0 }
                        .thenByDescending { maxOf(it.seqCorrectStreak, it.consecutiveCorrectCount) }
                )
            }
            isLoading = false
        }
    }

    LaunchedEffect(currentWbId, effectiveTargetStreak) {
        loadPoolWords()
    }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        BufferedWriter(OutputStreamWriter(os, StandardCharsets.UTF_8)).use { writer ->
                            writer.write("# 熟词终检池词单 (${currentWb?.title ?: ""})\n")
                            writer.write("# 待检总数: ${poolWords.size}\n\n")
                            poolWords.forEach { item ->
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
                        Toast.makeText(context, "成功导出终检词单 TXT！", Toast.LENGTH_SHORT).show()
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
    val cardBg = CardBackground
    val cardBorderColor = CardBorder
    val wordTextColor = TextPrimary
    val posTextColor = AccentOrange
    val posBgColor = AccentOrangeTransparent
    val meaningTextColor = TextSecondary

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
                        text = "熟词终检 (剩 ${poolWords.size} 词)",
                        color = topBarTitleColor,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "乱序抽检 1 遍过关即标熟",
                        color = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B),
                        fontSize = 11.5.sp
                    )
                }

                IconButton(onClick = { isMeaningVisible = !isMeaningVisible }) {
                    Icon(
                        painter = painterResource(id = if (isMeaningVisible) R.drawable.ic_eye_visible else R.drawable.ic_eye_hidden),
                        contentDescription = if (isMeaningVisible) "隐藏释义" else "显示释义",
                        tint = if (isMeaningVisible) AccentOrange else (if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color(0xFFF59E0B))
                }
            } else if (poolWords.isEmpty()) {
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
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        border = BorderStroke(1.dp, cardBorderColor)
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
                                    .background(if (isDark) Color(0xFF382711) else Color(0xFFFEF3C7)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_hub_mastery_check),
                                    contentDescription = null,
                                    tint = Color(0xFFF59E0B),
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "暂无待终检单词",
                                color = topBarTitleColor,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "当你在词书顺序听写中连续全对满 $effectiveTargetStreak 次，单词将自动进入此终检池。\n完成 1 遍乱序抽检并批改全对后，词条即可自动标熟毕业！",
                                color = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B),
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        // 顶部规则小贴士 (Stage 2 规范)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isDark) Color(0xFF261D13) else Color(0xFFFFFBEB),
                            border = BorderStroke(1.dp, if (isDark) Color(0xFF6B4310) else Color(0xFFFDE68A)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = "💡", fontSize = 16.sp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "这里的单词包含【顺序连对达标】与【曾标熟重现】词条。本模块将采用 100% 乱序洗牌模式对每一个词进行 1 遍抽检：答对直接晋升【已标熟】，写错将打回在学词书【复习中】重新积累次数！",
                                    color = if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309),
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    itemsIndexed(
                        items = poolWords,
                        key = { _, item -> item.id },
                        contentType = { _, _ -> "mastery_check_card" }
                    ) { idx, item ->
                        val norm = remember(item.word, item.pos, item.meaning) {
                            DatabasePosNormalizer.normalizeWordItem(item, dbLookupFallback = false)
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = cardBg),
                            border = BorderStroke(1.dp, cardBorderColor)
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
                                            text = "${idx + 1}.",
                                            color = if (isDark) Color(0xFF64748B) else Color(0xFF94A3B8),
                                            fontSize = 13.sp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = item.word,
                                            color = wordTextColor,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (item.isInheritedMasteryCheck) {
                                                if (isDark) Color(0xFF0F382E) else Color(0xFFD1FAE5)
                                            } else posBgColor
                                        ) {
                                            val streakVal = maxOf(item.seqCorrectStreak, item.consecutiveCorrectCount)
                                            Text(
                                                text = if (item.isInheritedMasteryCheck) {
                                                    "🏆 曾标熟 · 免复学直入终检"
                                                } else {
                                                    "🎯 顺序已连对 ${streakVal} 次 · 待乱序终检"
                                                },
                                                color = if (item.isInheritedMasteryCheck) {
                                                    if (isDark) Color(0xFF34D399) else Color(0xFF047857)
                                                } else posTextColor,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = {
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
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                painter = painterResource(id = R.drawable.ic_sound),
                                                contentDescription = "发音",
                                                tint = if (playingWordId == item.id) Color(0xFFF59E0B) else if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                if (isMeaningVisible) {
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
                                            fontSize = 13.5.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "•••••• (释义已隐藏，点击右上角眼睛显示)",
                                        color = if (isDark) Color(0xFF64748B) else Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                                    )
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

        // 底部悬浮操作栏
        if (poolWords.isNotEmpty()) {
            val bottomBarBg = CardBackground
            val bottomBarBorder = CardBorder
            val exportBtnBg = CardHighlight
            val exportBtnBorder = CardBorder
            val exportBtnText = TextPrimary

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
                    Button(
                        onClick = { showConfigSheet = true },
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "🔀 开始乱序终检听写 (${poolWords.size})",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = {
                            exportTxtLauncher.launch("熟词终检池_${poolWords.size}词.txt")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = exportBtnBg),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, exportBtnBorder)
                    ) {
                        Text(
                            text = "📥 导出终检词单 TXT",
                            color = exportBtnText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // 听写配置弹窗
        if (showConfigSheet && poolWords.isNotEmpty()) {
            DictationConfigBottomSheet(
                planSummaryText = "🎯 熟词终检：当前终检池内 ${poolWords.size} 个词条将进行【100% 乱序盲测】，全对即通关标熟，写错将打回复习！",
                onDismiss = { showConfigSheet = false },
                onStartDictation = { config ->
                    showConfigSheet = false
                    val filtered = when (config.contentFilter) {
                        DictationConfig.FILTER_WORDS_ONLY -> poolWords.filter { !it.word.trim().contains(" ") }
                        DictationConfig.FILTER_PHRASES_ONLY -> poolWords.filter { it.word.trim().contains(" ") }
                        else -> poolWords
                    }
                    if (filtered.isEmpty()) {
                        Toast.makeText(context, "当前过滤下无符合条件的词条", Toast.LENGTH_SHORT).show()
                        return@DictationConfigBottomSheet
                    }
                    // 核心洗牌不漏词铁律：标准 Fisher-Yates 100% 乱序洗牌，池中每个词恰好听写 1 遍，绝不遗漏或重复
                    val shuffledQueue = filtered.shuffled(kotlin.random.Random(System.currentTimeMillis()))
                    onStartDictation(config.copy(isRandomOrder = true), shuffledQueue, "熟词终检")
                }
            )
        }
    }
}
