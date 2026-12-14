package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.DisplaySettingsRepository
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.DictationHistoryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.FinalCheckActiveBatch
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 【熟词终检 (MasteryFinalCheckScreen)】— 瑞士横轨 · 黑金杂志纯扁平重构版
 * 零阴影、零渐变、零原生 Emoji、1.dp 极细线条，支持盲测遮罩与单行偷看。
 */
private data class MasteryPalette(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val hairline: Color,
    val btnBorder: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val gold: Color,
    val goldInk: Color,
    val goldSoft: Color,
    val goldBorder: Color,
    val maskBar: Color,
    val previewBg: Color
)

@Composable
private fun rememberMasteryPalette(): MasteryPalette {
    val isDark = LocalAppColors.current.isDark
    return remember(isDark) {
        if (isDark) {
            MasteryPalette(
                isDark = true,
                canvas = Color(0xFF11100E),
                surface = Color(0xFF1A1916),
                hairline = Color(0xFF24221E),
                btnBorder = Color(0xFF2E2B26),
                inkPrimary = Color(0xFFF3EFE6),
                inkSecondary = Color(0xFF9E988C),
                inkMuted = Color(0xFF6E685E),
                gold = Color(0xFFC9973E),
                goldInk = Color(0xFF141311),
                goldSoft = Color(0xFF241E14),
                goldBorder = Color(0xFF4A3B22),
                maskBar = Color(0xFF262420),
                previewBg = Color(0xFF141311)
            )
        } else {
            MasteryPalette(
                isDark = false,
                canvas = Color(0xFFF7F4EE),
                surface = Color(0xFFFFFFFF),
                hairline = Color(0xFFE7E1D5),
                btnBorder = Color(0xFFDDD6C7),
                inkPrimary = Color(0xFF141311),
                inkSecondary = Color(0xFF666056),
                inkMuted = Color(0xFF9C9486),
                gold = Color(0xFFB88428),
                goldInk = Color(0xFFFFFFFF),
                goldSoft = Color(0xFFF3EAD9),
                goldBorder = Color(0xFFDEC79F),
                maskBar = Color(0xFFE8E2D6),
                previewBg = Color(0xFFFAF8F3)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MasteryFinalCheckScreen(
    repository: WordbookRepository,
    onBack: () -> Unit,
    onStartDictation: (DictationConfig, List<WordItem>, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = rememberMasteryPalette()

    val currentWb by repository.currentWordbookFlow.collectAsState()
    val currentWbId = currentWb?.id ?: ""

    val targetConsecutiveCorrect by DisplaySettingsRepository.targetConsecutiveCorrect.collectAsState()
    val effectiveTargetStreak = targetConsecutiveCorrect.coerceAtLeast(2)

    val cachedPool = remember(currentWbId) {
        WordbookHubSnapshotCache.get(currentWbId)?.masteryPoolWords.orEmpty()
    }
    var poolWords by remember(currentWbId) { mutableStateOf(cachedPool) }
    var isLoading by remember(currentWbId) {
        mutableStateOf(cachedPool.isEmpty() && currentWbId.isNotBlank())
    }

    var maskMode by remember { mutableStateOf(false) }
    var peekedWordIds by remember { mutableStateOf(emptySet<String>()) }

    var playingWordId by remember { mutableStateOf<String?>(null) }
    var currentPlayJob by remember { mutableStateOf<Job?>(null) }

    var showConfigSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var activeActionWord by remember { mutableStateOf<WordItem?>(null) }

    BackHandler {
        when {
            activeActionWord != null -> activeActionWord = null
            showConfigSheet -> showConfigSheet = false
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

    LaunchedEffect(currentWbId, effectiveTargetStreak) {
        if (currentWbId.isBlank()) {
            poolWords = emptyList()
            isLoading = false
        } else {
            val loaded = withContext(Dispatchers.IO) {
                val writeOnly = repository.getWords(currentWbId)
                    .filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_WRITE }
                val targetStreak = DisplaySettingsRepository.getTargetConsecutiveCorrect(context).coerceAtLeast(2)
                WordbookHubSnapshotCache.filterMasteryPoolWords(writeOnly, targetStreak)
            }
            poolWords = loaded
            WordbookHubSnapshotCache.updateMasteryPool(currentWbId, loaded)
            isLoading = false
        }
    }

    var activeFinalBatch by remember(currentWbId) {
        mutableStateOf(
            if (currentWbId.isNotBlank()) {
                DictationHistoryRepository.getFinalCheckActiveBatch(context, currentWbId)
            } else {
                null
            }
        )
    }

    LaunchedEffect(currentWbId, poolWords, showExportSheet) {
        if (currentWbId.isBlank()) {
            activeFinalBatch = null
        } else {
            activeFinalBatch = DictationHistoryRepository.getFinalCheckActiveBatch(context, currentWbId)
        }
    }

    val resolvedBatchExportWords = remember(activeFinalBatch, poolWords) {
        val batch = activeFinalBatch ?: return@remember emptyList<WordItem>()
        if (batch.orderedWordIds.isEmpty() || poolWords.isEmpty()) return@remember emptyList<WordItem>()
        val poolById = poolWords.associateBy { it.id }
        val poolByWord = poolWords.associateBy { it.word.trim().lowercase(Locale.ROOT) }
        val limit = batch.heardCount.coerceIn(1, batch.orderedWordIds.size)
        val seenIds = HashSet<String>(limit)
        val out = ArrayList<WordItem>(limit)
        for (i in 0 until limit) {
            val id = batch.orderedWordIds.getOrNull(i)
            val wordKey = batch.orderedWords.getOrNull(i)?.trim()?.lowercase(Locale.ROOT)
            val matched = (if (id != null) poolById[id] else null)
                ?: (if (!wordKey.isNullOrBlank()) poolByWord[wordKey] else null)
            if (matched != null && seenIds.add(matched.id)) {
                out.add(matched)
            }
        }
        out
    }

    // 若锁定分组里的词已全部移出待终检池，则自动清理过期锁定，回退到导出全部
    LaunchedEffect(currentWbId, isLoading, activeFinalBatch, resolvedBatchExportWords) {
        if (!isLoading && currentWbId.isNotBlank() && activeFinalBatch != null && resolvedBatchExportWords.isEmpty()) {
            DictationHistoryRepository.clearFinalCheckActiveBatch(context, currentWbId)
            activeFinalBatch = null
        }
    }

    val isBatchScopedExport = activeFinalBatch != null && resolvedBatchExportWords.isNotEmpty()
    val exportWords = if (isBatchScopedExport) resolvedBatchExportWords else poolWords

    val exportPreviewText = remember(exportWords) {
        buildFinalCheckExportText(exportWords)
    }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        BufferedWriter(OutputStreamWriter(os, StandardCharsets.UTF_8)).use { writer ->
                            writer.write(exportPreviewText)
                            writer.flush()
                        }
                    }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            context,
                            "已导出 final_check_${exportWords.size}_words.txt",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "导出失败: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. 顶部导航栏 (56.dp 高, 底部 1.dp 分割线)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 18.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(palette.surface)
                    .border(1.dp, palette.hairline, CircleShape)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                MasteryBackArrowIcon(color = palette.inkPrimary)
            }

            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    text = "熟词终检",
                    color = palette.inkPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.3.sp
                )
                val headerCount = poolWords.size
                Text(
                    text = "$headerCount",
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (headerCount > 0) palette.gold else palette.inkMuted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (maskMode) palette.gold else palette.surface)
                    .border(
                        1.dp,
                        if (maskMode) palette.gold else palette.hairline,
                        CircleShape
                    )
                    .clickable {
                        maskMode = !maskMode
                        peekedWordIds = emptySet()
                    },
                contentAlignment = Alignment.Center
            ) {
                MasteryEyeIcon(
                    isHidden = maskMode,
                    color = if (maskMode) palette.goldInk else palette.inkPrimary
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = palette.hairline)

        // 2. 主体内容区（严格仅 W 听写轨熟词终检）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (isLoading && poolWords.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.gold, strokeWidth = 2.dp)
                }
            } else if (poolWords.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "00",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.inkMuted,
                        fontSize = 56.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-1).sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "暂无待终检词条",
                        color = palette.inkSecondary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    itemsIndexed(
                        items = poolWords,
                        key = { _, item -> item.id },
                        contentType = { _, _ -> "mastery_swiss_rail" }
                    ) { idx, item ->
                        val norm = remember(item.word, item.pos, item.meaning) {
                            DatabasePosNormalizer.normalizeWordItem(item, dbLookupFallback = false)
                        }
                        val isMasked = maskMode && item.id !in peekedWordIds
                        val isPlaying = playingWordId == item.id
                        val indexText = String.format(Locale.US, "%02d", idx + 1)

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = {
                                            if (maskMode) {
                                                peekedWordIds = if (item.id in peekedWordIds) {
                                                    peekedWordIds - item.id
                                                } else {
                                                    peekedWordIds + item.id
                                                }
                                            }
                                        },
                                        onLongClick = { activeActionWord = item }
                                    )
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // 左列：两位等宽序号 01..15
                                Text(
                                    text = indexText,
                                    style = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = palette.inkMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .width(26.dp)
                                        .padding(top = 3.dp)
                                )

                                // 中列：完整英文词条 + 极简词性/中文释义（或盲测遮罩条）
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.word,
                                        color = palette.inkPrimary,
                                        fontSize = 16.5.sp,
                                        lineHeight = 22.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )

                                    if (isMasked) {
                                        Spacer(modifier = Modifier.height(7.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.58f)
                                                .height(12.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(palette.maskBar)
                                        )
                                    } else if (norm.pos.isNotBlank() || norm.meaning.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        val meaningAnnotated = buildAnnotatedString {
                                            if (norm.pos.isNotBlank()) {
                                                withStyle(
                                                    SpanStyle(
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = palette.gold
                                                    )
                                                ) {
                                                    append(norm.pos)
                                                }
                                                if (norm.meaning.isNotBlank()) {
                                                    append("  ")
                                                }
                                            }
                                            append(norm.meaning)
                                        }
                                        Text(
                                            text = meaningAnnotated,
                                            color = palette.inkSecondary,
                                            fontSize = 13.5.sp,
                                            lineHeight = 20.sp
                                        )
                                    }
                                }

                                // 右列：34.dp 圆形无框矢量喇叭按钮
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(if (isPlaying) palette.goldSoft else Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (isPlaying) palette.gold else Color.Transparent,
                                            CircleShape
                                        )
                                        .clickable {
                                            playingWordId = item.id
                                            currentPlayJob?.cancel()
                                            currentPlayJob = scope.launch(Dispatchers.IO) {
                                                try {
                                                    val wText = item.word.trim()
                                                    if (wText.contains(" ")) {
                                                        SherpaTtsEngineManager.synthesizeAndPlayBlocking(wText)
                                                    } else {
                                                        SherpaTtsEngineManager.speakWithFallback(context, item.word)
                                                    }
                                                } catch (_: Exception) {
                                                } finally {
                                                    withContext(Dispatchers.Main) {
                                                        if (playingWordId == item.id) {
                                                            playingWordId = null
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    MasterySpeakerIcon(
                                        color = if (isPlaying) palette.gold else palette.inkMuted
                                    )
                                }
                            }

                            if (idx < poolWords.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                    thickness = 1.dp,
                                    color = palette.hairline
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. 底部吸底双胶囊操作栏 (严格单行、1.dp 顶分割线，必须在列表 Box 外部才能真正吸底不遮挡第 1 行)
        HorizontalDivider(thickness = 1.dp, color = palette.hairline)
        val hasWords = poolWords.isNotEmpty()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.canvas)
                .padding(start = 20.dp, top = 14.dp, end = 20.dp, bottom = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 左侧主按钮：开始终检听写 (N)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .alpha(if (hasWords) 1f else 0.34f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.gold)
                    .border(1.dp, palette.gold, RoundedCornerShape(999.dp))
                    .clickable(enabled = hasWords) { showConfigSheet = true }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                MasteryShuffleIcon(color = palette.goldInk)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "开始终检听写 (${poolWords.size})",
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    color = palette.goldInk,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            // 右侧次按钮：导出 TXT
            Row(
                modifier = Modifier
                    .height(44.dp)
                    .alpha(if (hasWords) 1f else 0.34f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.btnBorder, RoundedCornerShape(999.dp))
                    .clickable(enabled = hasWords) { showExportSheet = true }
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                MasteryDownloadIcon(color = palette.inkPrimary)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isBatchScopedExport) "导出 TXT (${exportWords.size})" else "导出 TXT",
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    color = palette.inkPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }

    // ==================== 导出 TXT 纯扁平底部抽屉 ====================
    if (showExportSheet) {
        val exportSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showExportSheet = false },
            sheetState = exportSheetState,
            containerColor = palette.surface,
            tonalElevation = 0.dp,
            dragHandle = null,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            HorizontalDivider(thickness = 1.dp, color = palette.hairline)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "导出终检词单",
                            color = palette.inkPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isBatchScopedExport) {
                                "本组已听写 ${exportWords.size} 词 · 按听写乱序（批改后自动重置）"
                            } else {
                                "全部待终检 ${exportWords.size} 词"
                            },
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            color = if (isBatchScopedExport) palette.gold else palette.inkSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(palette.canvas)
                            .border(1.dp, palette.hairline, CircleShape)
                            .clickable { showExportSheet = false },
                        contentAlignment = Alignment.Center
                    ) {
                        MasteryCloseIcon(color = palette.inkSecondary, sizeDp = 12)
                    }
                }

                OutlinedTextField(
                    value = exportPreviewText,
                    onValueChange = {},
                    readOnly = true,
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        lineHeight = 18.sp
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.previewBg,
                        unfocusedContainerColor = palette.previewBg,
                        focusedBorderColor = palette.hairline,
                        unfocusedBorderColor = palette.hairline,
                        focusedTextColor = palette.inkPrimary,
                        unfocusedTextColor = palette.inkPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.gold)
                            .border(1.dp, palette.gold, RoundedCornerShape(999.dp))
                            .clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("final_check_words", exportPreviewText))
                                Toast.makeText(context, "已复制 ${exportWords.size} 词终检词单", Toast.LENGTH_SHORT).show()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "复制全部",
                            color = palette.goldInk,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.canvas)
                            .border(1.dp, palette.btnBorder, RoundedCornerShape(999.dp))
                            .clickable {
                                showExportSheet = false
                                exportTxtLauncher.launch("final_check_${exportWords.size}_words.txt")
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "下载 .txt",
                            color = palette.inkPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    // ==================== 纯扁平英文终检听写设置抽屉 ====================
    if (showConfigSheet && poolWords.isNotEmpty()) {
        val configSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val savedCfg = remember { DisplaySettingsRepository.getDictationConfig(context) }
        var selectedFilter by remember { mutableIntStateOf(savedCfg.contentFilter) }
        var selectedGroupPreset by remember { mutableStateOf<Int?>(null) }
        var customGroupInput by remember { mutableStateOf("") }
        var selectedInterval by remember {
            mutableIntStateOf(savedCfg.intervalSeconds.let { if (it in listOf(2, 4, 6, 8)) it else 2 })
        }

        val filteredList = when (selectedFilter) {
            DictationConfig.FILTER_WORDS_ONLY -> poolWords.filter { !it.word.trim().contains(" ") }
            DictationConfig.FILTER_PHRASES_ONLY -> poolWords.filter { it.word.trim().contains(" ") }
            else -> poolWords
        }
        val requestedGroupSize = customGroupInput.trim().toIntOrNull()?.takeIf { it > 0 } ?: selectedGroupPreset
        val launchCount = if (requestedGroupSize != null) {
            minOf(requestedGroupSize, filteredList.size)
        } else {
            filteredList.size
        }

        ModalBottomSheet(
            onDismissRequest = { showConfigSheet = false },
            sheetState = configSheetState,
            containerColor = palette.surface,
            tonalElevation = 0.dp,
            dragHandle = null,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            HorizontalDivider(thickness = 1.dp, color = palette.hairline)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "终检听写设置",
                        color = palette.inkPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(palette.canvas)
                            .border(1.dp, palette.hairline, CircleShape)
                            .clickable { showConfigSheet = false },
                        contentAlignment = Alignment.Center
                    ) {
                        MasteryCloseIcon(color = palette.inkSecondary, sizeDp = 12)
                    }
                }

                // 词条范围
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
                                    .background(if (active) palette.inkPrimary else palette.canvas)
                                    .border(
                                        1.dp,
                                        if (active) palette.inkPrimary else palette.hairline,
                                        RoundedCornerShape(9.dp)
                                    )
                                    .clickable { selectedFilter = filterVal },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) palette.canvas else palette.inkSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // 每组词数（20 / 50 / 自定义，不选默认全部）
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "每组词数（不选默认全部）",
                        color = palette.inkSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(20, 50).forEach { countPreset ->
                            val active = customGroupInput.isBlank() && selectedGroupPreset == countPreset
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (active) palette.inkPrimary else palette.canvas)
                                    .border(
                                        1.dp,
                                        if (active) palette.inkPrimary else palette.hairline,
                                        RoundedCornerShape(9.dp)
                                    )
                                    .clickable {
                                        customGroupInput = ""
                                        selectedGroupPreset = if (selectedGroupPreset == countPreset) null else countPreset
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$countPreset 词",
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    color = if (active) palette.canvas else palette.inkSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }

                        val isCustomActive = customGroupInput.trim().toIntOrNull()?.let { it > 0 } == true
                        Box(
                            modifier = Modifier
                                .weight(1.3f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (isCustomActive) palette.goldSoft else palette.canvas)
                                .border(
                                    1.dp,
                                    if (isCustomActive) palette.gold else palette.hairline,
                                    RoundedCornerShape(9.dp)
                                )
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicTextField(
                                value = customGroupInput,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(4)
                                    customGroupInput = digits
                                    if (digits.isNotEmpty()) {
                                        selectedGroupPreset = null
                                    }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                cursorBrush = SolidColor(palette.gold),
                                textStyle = TextStyle(
                                    color = if (isCustomActive) palette.inkPrimary else palette.inkSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    fontFeatureSettings = "tnum"
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { innerTextField ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Box(
                                            modifier = Modifier.weight(1f),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (customGroupInput.isEmpty()) {
                                                Text(
                                                    text = "自定义词数",
                                                    color = palette.inkMuted,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1
                                                )
                                            }
                                            innerTextField()
                                        }
                                        if (customGroupInput.isNotEmpty()) {
                                            Text(
                                                text = "词",
                                                color = palette.gold,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                // 播放间隔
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
                                    .background(if (active) palette.inkPrimary else palette.canvas)
                                    .border(
                                        1.dp,
                                        if (active) palette.inkPrimary else palette.hairline,
                                        RoundedCornerShape(9.dp)
                                    )
                                    .clickable { selectedInterval = sec },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${sec}秒",
                                    color = if (active) palette.canvas else palette.inkSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        if (filteredList.isEmpty()) {
                            Toast.makeText(context, "当前过滤下无符合条件的词条", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        showConfigSheet = false
                        val finalConfig = savedCfg.copy(
                            mode = 0,
                            contentFilter = selectedFilter,
                            intervalSeconds = selectedInterval,
                            isRandomOrder = true
                        )
                        DisplaySettingsRepository.updateDictationConfig(context, finalConfig)
                        val shuffledAll = filteredList.shuffled(kotlin.random.Random(System.currentTimeMillis()))
                        val launchQueue = if (requestedGroupSize != null) {
                            shuffledAll.take(requestedGroupSize)
                        } else {
                            shuffledAll
                        }
                        if (currentWbId.isNotBlank() && launchQueue.isNotEmpty()) {
                            val newBatch = FinalCheckActiveBatch(
                                wordbookId = currentWbId,
                                orderedWordIds = launchQueue.map { it.id },
                                orderedWords = launchQueue.map { it.word.trim() },
                                heardCount = 1,
                                isCustomGrouped = requestedGroupSize != null
                            )
                            DictationHistoryRepository.saveFinalCheckActiveBatch(context, newBatch)
                            activeFinalBatch = newBatch
                        }
                        onStartDictation(finalConfig, launchQueue, "熟词终检")
                    },
                    enabled = filteredList.isNotEmpty(),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.gold,
                        contentColor = palette.goldInk,
                        disabledContainerColor = palette.gold.copy(alpha = 0.34f),
                        disabledContentColor = palette.goldInk.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Text(
                        text = if (requestedGroupSize != null && launchCount < filteredList.size) {
                            "开始乱序终检听写 ($launchCount / ${filteredList.size} 词)"
                        } else {
                            "开始乱序终检听写 ($launchCount 词)"
                        },
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    // ==================== 长按词条移轨 / 移出终检弹窗 ====================
    val actionWord = activeActionWord
    if (actionWord != null) {
        AlertDialog(
            onDismissRequest = { activeActionWord = null },
            containerColor = palette.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    text = actionWord.word,
                    color = palette.inkPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.goldSoft)
                            .border(1.dp, palette.goldBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                val target = actionWord
                                activeActionWord = null
                                poolWords = poolWords.filter { it.id != target.id }
                                scope.launch {
                                    repository.updateWordDualTrack(currentWbId, target.id) { old ->
                                        old.copy(
                                            trackType = DualTrackQuizEngine.TRACK_READ,
                                            studyStatus = if (old.studyStatus == 3) 3 else old.studyStatus.coerceIn(0, 1),
                                            isInFinalCheck = false,
                                            isInheritedMasteryCheck = false,
                                            wProxyStage1Done = false,
                                            stage1Done = false,
                                            stage2Done = false,
                                            finalStreak = 0,
                                            unlockAt = 0L
                                        )
                                    }
                                    WordbookHubSnapshotCache.warmUp(context, repository)
                                    Toast.makeText(context, "已将 ${target.word} 移至阅读轨 (R) 并移出熟词终检", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "移至阅读轨 (R)（移出熟词终检）",
                            color = palette.gold,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.canvas)
                            .border(1.dp, palette.hairline, RoundedCornerShape(10.dp))
                            .clickable {
                                val target = actionWord
                                activeActionWord = null
                                poolWords = poolWords.filter { it.id != target.id }
                                scope.launch {
                                    repository.updateWordDualTrack(currentWbId, target.id) { old ->
                                        old.copy(
                                            studyStatus = 1,
                                            isInFinalCheck = false,
                                            isInheritedMasteryCheck = false,
                                            seqCorrectStreak = 0,
                                            consecutiveCorrectCount = 0,
                                            wProxyStage1Done = false
                                        )
                                    }
                                    WordbookHubSnapshotCache.warmUp(context, repository)
                                    Toast.makeText(context, "已将 ${target.word} 打回听写复习（顺序次数已清零）", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "打回听写复习（清零顺序次数）",
                            color = palette.inkPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { activeActionWord = null }) {
                    Text("关闭", color = palette.inkSecondary)
                }
            }
        )
    }
}

private fun buildFinalCheckExportText(poolWords: List<WordItem>): String {
    return poolWords.mapIndexed { idx, item ->
        val num = String.format(Locale.US, "%02d", idx + 1)
        val norm = DatabasePosNormalizer.normalizeWordItem(item, dbLookupFallback = true)
        val posPart = norm.pos.ifBlank { item.pos.ifBlank { item.partOfSpeech } }.trim()
        val meaningPart = norm.meaning.ifBlank { item.meaning }.trim()
        buildString {
            append(num).append(". ").append(item.word.trim())
            if (posPart.isNotBlank()) append(" | ").append(posPart)
            if (meaningPart.isNotBlank()) append(" | ").append(meaningPart)
        }
    }.joinToString("\n")
}

// ==================== 极简矢量 SVG 图标 (1.7dp~2.0dp 描边) ====================

@Composable
private fun MasteryBackArrowIcon(color: Color) {
    Canvas(modifier = Modifier.size(17.dp)) {
        val sw = 1.7.dp.toPx()
        val path = Path().apply {
            moveTo(size.width * 0.62f, size.height * 0.24f)
            lineTo(size.width * 0.36f, size.height * 0.50f)
            lineTo(size.width * 0.62f, size.height * 0.76f)
        }
        drawPath(path, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun MasteryEyeIcon(isHidden: Boolean, color: Color) {
    Canvas(modifier = Modifier.size(17.dp)) {
        val sw = 1.7.dp.toPx()
        val w = size.width
        val h = size.height
        val eye = Path().apply {
            moveTo(w * 0.08f, h * 0.50f)
            quadraticTo(w * 0.50f, h * 0.14f, w * 0.92f, h * 0.50f)
            quadraticTo(w * 0.50f, h * 0.86f, w * 0.08f, h * 0.50f)
        }
        drawPath(eye, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color = color, radius = w * 0.13f, center = Offset(w * 0.50f, h * 0.50f), style = Stroke(width = sw))
        if (isHidden) {
            drawLine(color, Offset(w * 0.14f, h * 0.14f), Offset(w * 0.86f, h * 0.86f), strokeWidth = sw, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun MasterySpeakerIcon(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.75.dp.toPx()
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
private fun MasteryShuffleIcon(color: Color) {
    Canvas(modifier = Modifier.size(15.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.9.dp.toPx()
        // Top-right rising diagonal + arrowhead
        drawLine(color, Offset(w * 0.16f, h * 0.82f), Offset(w * 0.84f, h * 0.16f), strokeWidth = sw, cap = StrokeCap.Round)
        val topArrow = Path().apply {
            moveTo(w * 0.64f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.36f)
        }
        drawPath(topArrow, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // Cross line bottom-right + arrowhead
        drawLine(color, Offset(w * 0.16f, h * 0.18f), Offset(w * 0.40f, h * 0.42f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.60f, h * 0.62f), Offset(w * 0.84f, h * 0.84f), strokeWidth = sw, cap = StrokeCap.Round)
        val botArrow = Path().apply {
            moveTo(w * 0.84f, h * 0.64f)
            lineTo(w * 0.84f, h * 0.84f)
            lineTo(w * 0.64f, h * 0.84f)
        }
        drawPath(botArrow, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun MasteryDownloadIcon(color: Color) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.85.dp.toPx()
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
private fun MasteryCloseIcon(color: Color, sizeDp: Int) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val sw = 1.8.dp.toPx()
        drawLine(color, Offset(size.width * 0.18f, size.height * 0.18f), Offset(size.width * 0.82f, size.height * 0.82f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.82f, size.height * 0.18f), Offset(size.width * 0.18f, size.height * 0.82f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}
