package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.engine.ChannelMode
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.DisplaySettingsRepository
import com.k2fsa.sherpa.onnx.dictation.model.PromptTemplatesRepository
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.parser.GradingReportResult
import com.k2fsa.sherpa.onnx.dictation.parser.GradingTxtParser
import com.k2fsa.sherpa.onnx.dictation.parser.GradingWordItem
import com.k2fsa.sherpa.onnx.dictation.parser.StrictGradingValidationResult
import com.k2fsa.sherpa.onnx.dictation.repository.DictationHistoryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 批改导入 — 瑞士横轨 (Swiss Horizontal Rail) 纯扁平重构版
 * 零阴影、零渐变、零原生 Emoji，完整保留双通道批改与防越权标熟安全锁。
 */
private data class ImportPalette(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val hairline: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val ch1SolidBg: Color,
    val ch1SolidInk: Color,
    val ch1SecBg: Color,
    val ch1SecBorder: Color,
    val ch1SecInk: Color,
    val gold: Color,
    val ch2SolidBg: Color,
    val ch2SolidInk: Color,
    val ch2SecBg: Color,
    val ch2SecBorder: Color,
    val ch2SecInk: Color,
    val inputBg: Color,
    val errFg: Color,
    val errBg: Color,
    val errBorder: Color,
    val okFg: Color,
    val okBg: Color,
    val okBorder: Color
)

@Composable
private fun rememberImportPalette(): ImportPalette {
    val isDark = LocalAppColors.current.isDark
    return remember(isDark) {
        if (isDark) {
            ImportPalette(
                isDark = true,
                canvas = Color(0xFF11100E),
                surface = Color(0xFF181715),
                hairline = Color(0xFF2A2824),
                ink = Color(0xFFF3EFE6),
                inkSecondary = Color(0xFFA29B90),
                inkMuted = Color(0xFF6E685F),
                ch1SolidBg = Color(0xFFF3EFE6),
                ch1SolidInk = Color(0xFF141311),
                ch1SecBg = Color(0xFF22201D),
                ch1SecBorder = Color(0xFF33302B),
                ch1SecInk = Color(0xFFF3EFE6),
                gold = Color(0xFFD69F4A),
                ch2SolidBg = Color(0xFFD69F4A),
                ch2SolidInk = Color(0xFF141311),
                ch2SecBg = Color(0xFF221C14),
                ch2SecBorder = Color(0xFF4A3A22),
                ch2SecInk = Color(0xFFD69F4A),
                inputBg = Color(0xFF131210),
                errFg = Color(0xFFE06C5F),
                errBg = Color(0xFF2A1917),
                errBorder = Color(0xFF4D2824),
                okFg = Color(0xFF6BB892),
                okBg = Color(0xFF16251D),
                okBorder = Color(0xFF264736)
            )
        } else {
            ImportPalette(
                isDark = false,
                canvas = Color(0xFFF6F3EC),
                surface = Color(0xFFFFFFFF),
                hairline = Color(0xFFE5DFD3),
                ink = Color(0xFF171614),
                inkSecondary = Color(0xFF6E685F),
                inkMuted = Color(0xFF9E978D),
                ch1SolidBg = Color(0xFF171614),
                ch1SolidInk = Color(0xFFF6F3EC),
                ch1SecBg = Color(0xFFEFECE4),
                ch1SecBorder = Color(0xFFDDD6C8),
                ch1SecInk = Color(0xFF171614),
                gold = Color(0xFFB8822E),
                ch2SolidBg = Color(0xFFB8822E),
                ch2SolidInk = Color(0xFFFFFFFF),
                ch2SecBg = Color(0xFFF4ECDF),
                ch2SecBorder = Color(0xFFDFC8A2),
                ch2SecInk = Color(0xFF8C601D),
                inputBg = Color(0xFFFAF8F3),
                errFg = Color(0xFFC44536),
                errBg = Color(0xFFFBEEEC),
                errBorder = Color(0xFFF0D1CD),
                okFg = Color(0xFF2D6A4F),
                okBg = Color(0xFFE8F3EE),
                okBorder = Color(0xFFC2E0D2)
            )
        }
    }
}

private data class PendingTxtFile(
    val name: String,
    val sizeText: String,
    val lineCount: Int,
    val content: String
)

private fun countNonEmptyLines(text: String): Int {
    if (text.isBlank()) return 0
    return text.lineSequence().count { it.isNotBlank() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiErrorImportScreen(
    repository: WordbookRepository,
    onBack: () -> Unit,
    onStartReviewSession: ((List<String>) -> Unit)? = null,
    onStartDictation: ((DictationConfig, List<WordItem>, String) -> Unit)? = null
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current
    val palette = rememberImportPalette()

    val targetConsecutiveCorrect by DisplaySettingsRepository.targetConsecutiveCorrect.collectAsState()
    val effectiveTargetStreak = targetConsecutiveCorrect.coerceAtLeast(2)

    val currentWb by repository.currentWordbookFlow.collectAsState()
    val sessions by DictationHistoryRepository.sessionsFlow.collectAsState()
    val latestSession = sessions.firstOrNull()

    var isProcessing by remember { mutableStateOf(false) }
    var processingChannel by remember { mutableStateOf<ChannelMode?>(null) }
    var gradingResult by remember { mutableStateOf<GradingReportResult?>(null) }
    var validationErrorDialog by remember { mutableStateOf<StrictGradingValidationResult?>(null) }

    // ModalBottomSheet states
    var pasteSheetChannel by remember { mutableStateOf<ChannelMode?>(null) }
    var pasteTextContent by remember { mutableStateOf("") }

    var uploadSheetChannel by remember { mutableStateOf<ChannelMode?>(null) }
    var pendingTxtFile by remember { mutableStateOf<PendingTxtFile?>(null) }

    var allWordbookWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var globalFinalCheckCount by remember { mutableStateOf(0) }

    fun refreshWords() {
        scope.launch {
            val wbId = currentWb?.id ?: ""
            val curWords = if (wbId.isNotBlank()) repository.getWords(wbId) else emptyList()
            allWordbookWords = curWords
            globalFinalCheckCount = withContext(Dispatchers.IO) {
                val books = repository.getAllWordbooks()
                    .filter { it.id != WordbookRepository.LEARNED_ARCHIVE_WORDBOOK_ID }
                var total = 0
                for (wb in books) {
                    val words = if (wb.id == wbId) curWords else repository.getWords(wb.id)
                    total += words.count { w ->
                        val streak = maxOf(w.consecutiveCorrectCount, w.seqCorrectStreak)
                        w.studyStatus != 3 &&
                            com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine.effectiveTrack(w) ==
                            com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine.TRACK_WRITE &&
                            (w.studyStatus == 2 || w.isInFinalCheck || streak >= effectiveTargetStreak)
                    }
                }
                total
            }
        }
    }

    LaunchedEffect(currentWb?.id) {
        refreshWords()
    }

    val candidateWords = remember(allWordbookWords, effectiveTargetStreak) {
        allWordbookWords.filter {
            val streak = maxOf(it.consecutiveCorrectCount, it.seqCorrectStreak)
            it.studyStatus != 3 &&
                com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine.effectiveTrack(it) ==
                com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine.TRACK_WRITE &&
                (it.studyStatus == 2 || it.isInFinalCheck || streak >= effectiveTargetStreak)
        }
    }
    val pendingFinalCheckCount = candidateWords.size

    fun processGradingText(text: String, channel: ChannelMode) {
        scope.launch {
            processingChannel = channel
            isProcessing = true
            try {
                val validation = withContext(Dispatchers.Default) {
                    GradingTxtParser.validateAndParseGradingTextStrict(text)
                }
                if (!validation.isValid) {
                    validationErrorDialog = validation
                } else {
                    val result = validation.parsedResult
                    val wbId = currentWb?.id ?: ""
                    val updatedResult = GradingTxtParser.applyGradingResult(
                        context = context,
                        repository = repository,
                        wordbookId = wbId,
                        sessionId = latestSession?.id,
                        result = result,
                        channelMode = channel
                    )
                    gradingResult = updatedResult
                    refreshWords()
                    WordbookHubSnapshotCache.warmUp(context, repository)

                    if (channel == ChannelMode.FINAL_VERIFICATION) {
                        val blockMsg = if (updatedResult.interceptedCount > 0) {
                            " | 拦截 ${updatedResult.interceptedCount} 词"
                        } else ""
                        val crossMsg = if (updatedResult.crossBookMatchedTitles.isNotEmpty()) {
                            "（已跨书匹配：${updatedResult.crossBookMatchedTitles.joinToString("、")}）"
                        } else ""
                        Toast.makeText(
                            context,
                            "熟词终检完成：标熟 ${updatedResult.finalCheckPassedCount} 词 | 打回 ${updatedResult.finalCheckFailedCount} 词$blockMsg$crossMsg",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        val promoMsg = if (updatedResult.enteredFinalCheckCount > 0) {
                            " · 新入终检 ${updatedResult.enteredFinalCheckCount} 词"
                        } else ""
                        Toast.makeText(
                            context,
                            "普通批改完成：全对 ${result.correctCount} 词 · 错题 ${result.errorCount} 词$promoMsg",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(context, "批改处理失败: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                isProcessing = false
                processingChannel = null
            }
        }
    }

    // 系统 SAF .txt 文件选择器（读取文件元信息与内容，停留在抽屉确认导入）
    val txtPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                try {
                    val picked = withContext(Dispatchers.IO) {
                        var displayName = "grading_result.txt"
                        var byteSize = -1L
                        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (cursor.moveToFirst()) {
                                if (nameIdx >= 0) {
                                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                                }
                                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                    byteSize = cursor.getLong(sizeIdx)
                                }
                            }
                        }
                        val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                        } ?: ""
                        if (byteSize < 0L) {
                            byteSize = content.toByteArray(Charsets.UTF_8).size.toLong()
                        }
                        val sizeText = if (byteSize < 1024L) {
                            "$byteSize B"
                        } else {
                            String.format(Locale.US, "%.1f KB", byteSize / 1024.0)
                        }
                        PendingTxtFile(
                            name = displayName,
                            sizeText = sizeText,
                            lineCount = countNonEmptyLines(content),
                            content = content
                        )
                    }
                    if (picked.content.isBlank()) {
                        Toast.makeText(context, "文件内容为空", Toast.LENGTH_SHORT).show()
                    } else {
                        pendingTxtFile = picked
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "读取文件失败: ${e.message}", Toast.LENGTH_SHORT).show()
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
        // 1. 顶部栏 (56.dp 高, 底部 1.dp 分割线, 左 36.dp 返回键, 居中 17.sp 标题)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 16.dp)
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
                SwissBackArrowIcon(color = palette.ink)
            }

            Text(
                text = "批改导入",
                color = palette.ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        HorizontalDivider(thickness = 1.dp, color = palette.hairline)

        // 2. 主体内容：瑞士横轨（单屏同显、粘贴优先）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            HorizontalDivider(thickness = 1.dp, color = palette.hairline)

            // 横轨 01：普通批改
            SwissRailRow(
                indexText = "01",
                title = "普通批改",
                inlineCount = null,
                palette = palette,
                enabled = !isProcessing,
                primaryBg = palette.ch1SolidBg,
                primaryInk = palette.ch1SolidInk,
                secondaryBg = palette.ch1SecBg,
                secondaryBorder = palette.ch1SecBorder,
                secondaryInk = palette.ch1SecInk,
                onPasteClick = {
                    pasteTextContent = ""
                    pasteSheetChannel = ChannelMode.NORMAL
                },
                onUploadClick = {
                    pendingTxtFile = null
                    uploadSheetChannel = ChannelMode.NORMAL
                }
            )

            HorizontalDivider(thickness = 1.dp, color = palette.hairline)

            // 横轨 02：熟词终检（全词书通用：任一词书存在待终检词即可直接导入，自动跨书匹配无需切书）
            val effectiveFinalCheckCount = maxOf(pendingFinalCheckCount, globalFinalCheckCount)
            val canUseFinalCheck = effectiveFinalCheckCount > 0 && !isProcessing
            SwissRailRow(
                indexText = "02",
                title = "熟词终检",
                inlineCount = effectiveFinalCheckCount,
                palette = palette,
                enabled = canUseFinalCheck,
                primaryBg = palette.ch2SolidBg,
                primaryInk = palette.ch2SolidInk,
                secondaryBg = palette.ch2SecBg,
                secondaryBorder = palette.ch2SecBorder,
                secondaryInk = palette.ch2SecInk,
                onPasteClick = {
                    pasteTextContent = ""
                    pasteSheetChannel = ChannelMode.FINAL_VERIFICATION
                },
                onUploadClick = {
                    pendingTxtFile = null
                    uploadSheetChannel = ChannelMode.FINAL_VERIFICATION
                }
            )

            HorizontalDivider(thickness = 1.dp, color = palette.hairline)

            if (isProcessing) {
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.hairline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        color = if (processingChannel == ChannelMode.FINAL_VERIFICATION) palette.gold else palette.ink,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (processingChannel == ChannelMode.FINAL_VERIFICATION) {
                            "正在执行熟词终检验收..."
                        } else {
                            "正在解析普通批改记录..."
                        },
                        color = palette.inkSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (gradingResult != null) {
                Spacer(modifier = Modifier.height(20.dp))
                GradingSettlementReportCard(
                    res = gradingResult!!,
                    palette = palette,
                    effectiveTargetStreak = effectiveTargetStreak,
                    onStartReviewSession = onStartReviewSession
                )
            }
        }
    }

    // 3A. 粘贴批改文本抽屉 (纯扁平 ModalBottomSheet)
    val activePasteChannel = pasteSheetChannel
    if (activePasteChannel != null) {
        val pasteSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val isCh2 = activePasteChannel == ChannelMode.FINAL_VERIFICATION
        val lines = countNonEmptyLines(pasteTextContent)

        ModalBottomSheet(
            onDismissRequest = { pasteSheetChannel = null },
            sheetState = pasteSheetState,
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
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header: 通道徽标 + 关闭键
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isCh2) palette.ch2SolidBg else palette.ch1SolidBg)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (isCh2) "02 · 熟词终检" else "01 · 普通批改",
                            color = if (isCh2) palette.ch2SolidInk else palette.ch1SolidInk,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.3.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(palette.canvas)
                            .border(1.dp, palette.hairline, CircleShape)
                            .clickable { pasteSheetChannel = null },
                        contentAlignment = Alignment.Center
                    ) {
                        SwissCloseIcon(color = palette.inkSecondary, sizeDp = 12)
                    }
                }

                // Toolbar: 读取剪贴板 + 清空
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.canvas)
                            .border(1.dp, palette.hairline, RoundedCornerShape(999.dp))
                            .clickable {
                                val clip = clipboardManager.getText()?.text ?: ""
                                if (clip.isNotBlank()) {
                                    pasteTextContent = clip
                                    Toast.makeText(context, "已读取剪贴板内容", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SwissClipboardIcon(color = palette.ink, sizeDp = 12)
                        Text(
                            text = "读取剪贴板",
                            color = palette.ink,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Text(
                        text = "清空",
                        color = palette.inkMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clickable { pasteTextContent = "" }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }

                // 多行输入框
                OutlinedTextField(
                    value = pasteTextContent,
                    onValueChange = { pasteTextContent = it },
                    placeholder = {
                        Text(
                            text = "在此粘贴批改结果文本...",
                            color = palette.inkMuted,
                            fontSize = 12.5.sp
                        )
                    },
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        lineHeight = 20.sp
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.inputBg,
                        unfocusedContainerColor = palette.inputBg,
                        focusedBorderColor = if (isCh2) palette.gold else palette.ink,
                        unfocusedBorderColor = palette.hairline,
                        focusedTextColor = palette.ink,
                        unfocusedTextColor = palette.ink,
                        cursorColor = if (isCh2) palette.gold else palette.ink
                    )
                )

                // Footer: 行数统计 + 确认导入
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (lines == 0) "0 行" else "已识别 $lines 行",
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        color = palette.inkSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )

                    val ctaEnabled = lines > 0
                    Button(
                        onClick = {
                            val textToProcess = pasteTextContent
                            val targetCh = activePasteChannel
                            pasteSheetChannel = null
                            processGradingText(textToProcess, targetCh)
                        },
                        enabled = ctaEnabled,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isCh2) palette.ch2SolidBg else palette.ch1SolidBg,
                            contentColor = if (isCh2) palette.ch2SolidInk else palette.ch1SolidInk,
                            disabledContainerColor = (if (isCh2) palette.ch2SolidBg else palette.ch1SolidBg).copy(alpha = 0.32f),
                            disabledContentColor = (if (isCh2) palette.ch2SolidInk else palette.ch1SolidInk).copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .height(42.dp)
                            .width(196.dp)
                    ) {
                        Text(
                            text = "确认导入",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    // 3B. 上传 TXT 抽屉 (纯扁平 ModalBottomSheet)
    val activeUploadChannel = uploadSheetChannel
    if (activeUploadChannel != null) {
        val uploadSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val isCh2 = activeUploadChannel == ChannelMode.FINAL_VERIFICATION
        val pickedFile = pendingTxtFile

        ModalBottomSheet(
            onDismissRequest = { uploadSheetChannel = null },
            sheetState = uploadSheetState,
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
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header: 通道徽标 + 关闭键
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isCh2) palette.ch2SolidBg else palette.ch1SolidBg)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (isCh2) "02 · 熟词终检" else "01 · 普通批改",
                            color = if (isCh2) palette.ch2SolidInk else palette.ch1SolidInk,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.3.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(palette.canvas)
                            .border(1.dp, palette.hairline, CircleShape)
                            .clickable { uploadSheetChannel = null },
                        contentAlignment = Alignment.Center
                    ) {
                        SwissCloseIcon(color = palette.inkSecondary, sizeDp = 12)
                    }
                }

                // 1.dp 虚线本地 .txt 选择区
                val dashColor = palette.hairline
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.inputBg)
                        .drawBehind {
                            val strokePx = 1.dp.toPx()
                            val cornerPx = 14.dp.toPx()
                            drawRoundRect(
                                color = dashColor,
                                cornerRadius = CornerRadius(cornerPx, cornerPx),
                                style = Stroke(
                                    width = strokePx,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f), 0f)
                                )
                            )
                        }
                        .clickable { txtPickerLauncher.launch("text/*") }
                        .padding(horizontal = 16.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SwissUploadFileIcon(color = palette.ink, sizeDp = 22)
                    Text(
                        text = "选择本地 .txt 文件",
                        color = palette.ink,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "支持 UTF-8 纯文本批改结果",
                        color = palette.inkMuted,
                        fontSize = 11.5.sp
                    )
                }

                // 已选文件信息行
                if (pickedFile != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.inputBg)
                            .border(1.dp, palette.hairline, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = pickedFile.name,
                                color = palette.ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${pickedFile.sizeText} · ${pickedFile.lineCount} 行",
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                color = palette.inkSecondary,
                                fontSize = 11.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(palette.surface)
                                .border(1.dp, palette.hairline, CircleShape)
                                .clickable { pendingTxtFile = null },
                            contentAlignment = Alignment.Center
                        ) {
                            SwissCloseIcon(color = palette.inkSecondary, sizeDp = 11)
                        }
                    }
                }

                // 全宽确认导入按钮
                Button(
                    onClick = {
                        val file = pendingTxtFile ?: return@Button
                        val targetCh = activeUploadChannel
                        uploadSheetChannel = null
                        pendingTxtFile = null
                        processGradingText(file.content, targetCh)
                    },
                    enabled = pickedFile != null,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCh2) palette.ch2SolidBg else palette.ch1SolidBg,
                        contentColor = if (isCh2) palette.ch2SolidInk else palette.ch1SolidInk,
                        disabledContainerColor = (if (isCh2) palette.ch2SolidBg else palette.ch1SolidBg).copy(alpha = 0.32f),
                        disabledContentColor = (if (isCh2) palette.ch2SolidInk else palette.ch1SolidInk).copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Text(
                        text = "确认导入",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    // 4. 严格格式校验失败拦截弹窗 (纯扁平，无 Emoji)
    val errDialog = validationErrorDialog
    if (errDialog != null) {
        AlertDialog(
            onDismissRequest = { validationErrorDialog = null },
            containerColor = palette.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(16.dp),
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = errDialog.errorSummaryTitle.ifBlank { "输入格式错误" },
                        color = palette.errFg,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(palette.canvas)
                            .border(1.dp, palette.hairline, CircleShape)
                            .clickable { validationErrorDialog = null },
                        contentAlignment = Alignment.Center
                    ) {
                        SwissCloseIcon(color = palette.inkSecondary, sizeDp = 12)
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = errDialog.errorDetailMessage,
                        color = palette.ink,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )

                    if (errDialog.invalidLines.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.errBg)
                                .border(1.dp, palette.errBorder, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "问题行明细（前 ${minOf(errDialog.invalidLines.size, 5)} 条）：",
                                color = palette.errFg,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            errDialog.invalidLines.take(5).forEach { bad ->
                                Text(
                                    text = "第 ${bad.lineNumber} 行：${bad.rawLine}\n原因：${bad.reason}",
                                    color = palette.inkSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 15.sp
                                )
                            }
                            if (errDialog.invalidLines.size > 5) {
                                Text(
                                    text = "…… 共有 ${errDialog.invalidLines.size} 行不合规",
                                    color = palette.inkMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.canvas)
                            .border(1.dp, palette.hairline, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = PromptTemplatesRepository.GRADING_FORMAT_RULES_DESC,
                            color = palette.inkSecondary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { validationErrorDialog = null }) {
                    Text("我知道了", color = palette.gold, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun SwissRailRow(
    indexText: String,
    title: String,
    inlineCount: Int?,
    palette: ImportPalette,
    enabled: Boolean,
    primaryBg: Color,
    primaryInk: Color,
    secondaryBg: Color,
    secondaryBorder: Color,
    secondaryInk: Color,
    onPasteClick: () -> Unit,
    onUploadClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = indexText,
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontFeatureSettings = "tnum"
                ),
                color = palette.inkMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.6.sp
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    color = palette.ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                if (inlineCount != null) {
                    Text(
                        text = "$inlineCount 词",
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        color = if (inlineCount > 0) palette.gold else palette.inkMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        Row(
            modifier = Modifier.alpha(if (enabled) 1f else 0.35f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 主按钮：粘贴 (36.dp 高胶囊)
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(primaryBg)
                    .border(1.dp, primaryBg, RoundedCornerShape(999.dp))
                    .clickable(enabled = enabled) { onPasteClick() }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                SwissClipboardIcon(color = primaryInk, sizeDp = 14)
                Text(
                    text = "粘贴",
                    color = primaryInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            // 次按钮：上传 TXT (36.dp 高胶囊)
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(secondaryBg)
                    .border(1.dp, secondaryBorder, RoundedCornerShape(999.dp))
                    .clickable(enabled = enabled) { onUploadClick() }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                SwissUploadFileIcon(color = secondaryInk, sizeDp = 14)
                Text(
                    text = "上传 TXT",
                    color = secondaryInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun GradingSettlementReportCard(
    res: GradingReportResult,
    palette: ImportPalette,
    effectiveTargetStreak: Int,
    onStartReviewSession: ((List<String>) -> Unit)?
) {
    val isFinalVerification = (res.channelMode == ChannelMode.FINAL_VERIFICATION)
    val cardShape = RoundedCornerShape(16.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.surface)
            .border(1.dp, palette.hairline, cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 顶部状态条
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (isFinalVerification) palette.ch2SecBg else palette.canvas)
                .border(
                    1.dp,
                    if (isFinalVerification) palette.ch2SecBorder else palette.hairline,
                    RoundedCornerShape(10.dp)
                )
                .padding(10.dp)
        ) {
            if (isFinalVerification) {
                Text(
                    text = "熟词终检验收完成：标熟 ${res.finalCheckPassedCount} 词 · 打回 ${res.finalCheckFailedCount} 词 · 拦截 ${res.interceptedCount} 词",
                    color = palette.ch2SecInk,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 18.sp
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "普通听写批改完成：共 ${res.totalCount} 词 · 连对更新 ${res.streakUpdatedCount} 词 · 新增错词 ${res.newErrorCount} 词",
                        color = palette.ink,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 18.sp
                    )
                    Text(
                        text = "满 $effectiveTargetStreak 次连对将进入熟词终检池，需经终检通道验收后方可标熟",
                        color = palette.inkSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        if (res.interceptedCount > 0) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.ch2SecBg)
                    .border(1.dp, palette.ch2SecBorder, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "安全锁拦截保护（${res.interceptedCount} 词未满 $effectiveTargetStreak 次连对，未标熟）：",
                    color = palette.ch2SecInk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                res.interceptedItems.take(5).forEach { (word, streak) ->
                    Text(
                        text = "$word（当前 $streak/$effectiveTargetStreak 次）",
                        color = palette.inkSecondary,
                        fontSize = 11.5.sp
                    )
                }
            }
        }

        if (res.finalCheckPassedCount > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.okBg)
                    .border(1.dp, palette.okBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "本次终检 ${res.finalCheckPassedCount} 词达成验收全对，已正式晋升为「已标熟」",
                    color = palette.okFg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // 汇总栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.canvas)
                .border(1.dp, palette.hairline, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            Text(
                text = "共 ${res.totalCount} 词",
                style = TextStyle(fontFeatureSettings = "tnum"),
                color = palette.ink,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "全对 ${res.correctCount}",
                style = TextStyle(fontFeatureSettings = "tnum"),
                color = palette.okFg,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "错题 ${res.errorCount}",
                style = TextStyle(fontFeatureSettings = "tnum"),
                color = palette.errFg,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (isFinalVerification) {
                Text(
                    text = "标熟 ${res.finalCheckPassedCount}",
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    color = palette.gold,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            res.items.forEach { item ->
                GradingItemCard(item = item, palette = palette)
            }
        }

        if (res.errorWordsList.isNotEmpty() && onStartReviewSession != null) {
            Button(
                onClick = { onStartReviewSession(res.errorWordsList) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.ch1SolidBg,
                    contentColor = palette.ch1SolidInk
                )
            ) {
                Text(
                    text = "立即复习本次错词 (${res.errorWordsList.size} 词)",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun GradingItemCard(
    item: GradingWordItem,
    palette: ImportPalette
) {
    val cardShape = RoundedCornerShape(12.dp)
    val borderColor = if (item.isAllCorrect) palette.okBorder else palette.errBorder
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.canvas)
            .border(1.dp, borderColor, cardShape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = item.word,
                    color = palette.ink,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold
                )
                if (item.consecutiveCorrectCount >= 2) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.okBg)
                            .border(1.dp, palette.okBorder, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "连对 ${item.consecutiveCorrectCount} 次",
                            color = palette.okFg,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Text(
                text = if (item.isAllCorrect) "全对" else item.errorTag,
                color = if (item.isAllCorrect) palette.okFg else palette.errFg,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        val currentSummary = buildString {
            append("本次: ")
            val list = mutableListOf<String>()
            list.add(if (item.isWordCorrect) "词对" else "词错")
            if (item.pos.isNotBlank()) {
                list.add(if (item.isPosCorrect) "性对" else "性错")
            }
            if (item.meaning.isNotBlank()) {
                list.add(if (item.isMeaningCorrect) "意对" else "意错")
            }
            append(list.joinToString(" · "))
        }
        val totalTries = item.historicalDictationTotal.coerceAtLeast(1)
        val cumulativeSummary = "累计: 词错 ${item.historicalWordErrorCount} · 意错 ${item.historicalMeaningErrorCount} · 性错 ${item.historicalPosErrorCount} (共 $totalTries 次)"

        Text(
            text = "$currentSummary | $cumulativeSummary",
            style = TextStyle(fontFeatureSettings = "tnum"),
            color = palette.inkSecondary,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val wordDisplay = if (!item.isWordCorrect && item.userWrongWord.isNotBlank()) {
                "${item.word} (误写: ${item.userWrongWord})"
            } else {
                item.word
            }
            StatusTag(
                label = "单词",
                value = wordDisplay,
                isCorrect = item.isWordCorrect,
                palette = palette,
                modifier = Modifier.weight(1f)
            )
            if (item.pos.isNotBlank()) {
                val posDisplay = if (!item.isPosCorrect && item.userWrongPos.isNotBlank()) {
                    "${item.pos} (误: ${item.userWrongPos})"
                } else {
                    item.pos
                }
                StatusTag(
                    label = "词性",
                    value = posDisplay,
                    isCorrect = item.isPosCorrect,
                    palette = palette,
                    modifier = Modifier.weight(0.8f)
                )
            }
            if (item.meaning.isNotBlank()) {
                val meaningDisplay = if (!item.isMeaningCorrect && item.userWrongMeaning.isNotBlank()) {
                    "${item.meaning} (误: ${item.userWrongMeaning})"
                } else {
                    item.meaning
                }
                StatusTag(
                    label = "意思",
                    value = meaningDisplay,
                    isCorrect = item.isMeaningCorrect,
                    palette = palette,
                    modifier = Modifier.weight(1.2f)
                )
            }
        }

        if (item.errorExplanation.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.errBg)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "错因：${item.errorExplanation}",
                    color = palette.errFg,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }

        if (item.promotionReason.isNotBlank()) {
            val isPromoted = item.isNewlyPromotedToFamiliar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isPromoted) palette.okBg else palette.surface)
                    .border(
                        1.dp,
                        if (isPromoted) palette.okBorder else palette.hairline,
                        RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(
                    text = item.promotionReason,
                    color = when {
                        isPromoted -> palette.okFg
                        item.isAllCorrect -> palette.inkSecondary
                        else -> palette.errFg
                    },
                    fontSize = 11.sp,
                    fontWeight = if (isPromoted) FontWeight.SemiBold else FontWeight.Normal,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

@Composable
private fun StatusTag(
    label: String,
    value: String,
    isCorrect: Boolean,
    palette: ImportPalette,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (isCorrect) palette.okBg else palette.errBg)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Text(
            text = if (isCorrect) "$label · 对" else "$label · 错",
            color = if (isCorrect) palette.okFg else palette.errFg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = value,
            color = palette.inkSecondary,
            fontSize = 11.sp,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun SwissBackArrowIcon(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val sw = 1.6.dp.toPx()
        val path = Path().apply {
            moveTo(size.width * 0.62f, size.height * 0.24f)
            lineTo(size.width * 0.36f, size.height * 0.50f)
            lineTo(size.width * 0.62f, size.height * 0.76f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun SwissCloseIcon(color: Color, sizeDp: Int) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val sw = 1.8.dp.toPx()
        val p1 = size.width * 0.18f
        val p2 = size.width * 0.82f
        drawLine(color, Offset(p1, p1), Offset(p2, p2), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(p2, p1), Offset(p1, p2), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun SwissClipboardIcon(color: Color, sizeDp: Int) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.75.dp.toPx()
        val body = Path().apply {
            moveTo(w * 0.66f, h * 0.18f)
            lineTo(w * 0.78f, h * 0.18f)
            quadraticTo(w * 0.84f, h * 0.18f, w * 0.84f, h * 0.24f)
            lineTo(w * 0.84f, h * 0.86f)
            quadraticTo(w * 0.84f, h * 0.92f, w * 0.78f, h * 0.92f)
            lineTo(w * 0.22f, h * 0.92f)
            quadraticTo(w * 0.16f, h * 0.92f, w * 0.16f, h * 0.86f)
            lineTo(w * 0.16f, h * 0.24f)
            quadraticTo(w * 0.16f, h * 0.18f, w * 0.22f, h * 0.18f)
            lineTo(w * 0.34f, h * 0.18f)
        }
        drawPath(body, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.34f, h * 0.09f),
            size = androidx.compose.ui.geometry.Size(w * 0.32f, h * 0.16f),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
            style = Stroke(width = sw)
        )
    }
}

@Composable
private fun SwissUploadFileIcon(color: Color, sizeDp: Int) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.75.dp.toPx()
        val page = Path().apply {
            moveTo(w * 0.58f, h * 0.09f)
            lineTo(w * 0.26f, h * 0.09f)
            quadraticTo(w * 0.18f, h * 0.09f, w * 0.18f, h * 0.17f)
            lineTo(w * 0.18f, h * 0.83f)
            quadraticTo(w * 0.18f, h * 0.91f, w * 0.26f, h * 0.91f)
            lineTo(w * 0.74f, h * 0.91f)
            quadraticTo(w * 0.82f, h * 0.91f, w * 0.82f, h * 0.83f)
            lineTo(w * 0.82f, h * 0.33f)
            close()
        }
        drawPath(page, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val fold = Path().apply {
            moveTo(w * 0.58f, h * 0.09f)
            lineTo(w * 0.58f, h * 0.33f)
            lineTo(w * 0.82f, h * 0.33f)
        }
        drawPath(fold, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(color, Offset(w * 0.50f, h * 0.74f), Offset(w * 0.50f, h * 0.49f), strokeWidth = sw, cap = StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(w * 0.37f, h * 0.61f)
            lineTo(w * 0.50f, h * 0.48f)
            lineTo(w * 0.63f, h * 0.61f)
        }
        drawPath(arrow, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
