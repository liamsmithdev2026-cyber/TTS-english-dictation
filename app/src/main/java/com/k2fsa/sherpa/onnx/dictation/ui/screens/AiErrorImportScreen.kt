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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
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
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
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
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * 错题导入与双通道三维批改系统 (AiErrorImportScreen)
 * - 通道一【📥 普通听写批改上传】（日常章节、今日完成、错题复习）
 * - 通道二【🏆 熟词终检专属批改上传】（双重安全锁、防误标熟）
 */
@Composable
fun AiErrorImportScreen(
    repository: WordbookRepository,
    onBack: () -> Unit,
    onStartReviewSession: ((List<String>) -> Unit)? = null,
    onStartDictation: ((DictationConfig, List<WordItem>, String) -> Unit)? = null
) {
    BackHandler {
        onBack()
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current

    val targetConsecutiveCorrect by DisplaySettingsRepository.targetConsecutiveCorrect.collectAsState()
    val effectiveTargetStreak = targetConsecutiveCorrect.coerceAtLeast(2)

    val currentWb by repository.currentWordbookFlow.collectAsState()
    val sessions by DictationHistoryRepository.sessionsFlow.collectAsState()
    val latestSession = sessions.firstOrNull()

    var isProcessing by remember { mutableStateOf(false) }
    var processingChannel by remember { mutableStateOf<ChannelMode?>(null) }
    var gradingResult by remember { mutableStateOf<GradingReportResult?>(null) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var pasteDialogChannel by remember { mutableStateOf(ChannelMode.NORMAL) }
    var pasteTextContent by remember { mutableStateOf("") }
    var validationErrorDialog by remember { mutableStateOf<StrictGradingValidationResult?>(null) }

    var allWordbookWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var isCandidateListExpanded by remember { mutableStateOf(false) }

    fun refreshWords() {
        scope.launch {
            val wbId = currentWb?.id ?: ""
            if (wbId.isNotBlank()) {
                allWordbookWords = repository.getWords(wbId)
            }
        }
    }

    LaunchedEffect(currentWb?.id) {
        refreshWords()
    }

    // 筛选当前词书中已满目标连对次数、正等待熟词终检的候选词表
    val candidateWords = remember(allWordbookWords, effectiveTargetStreak) {
        allWordbookWords.filter {
            val streak = maxOf(it.consecutiveCorrectCount, it.seqCorrectStreak)
            it.studyStatus != 3 && (it.studyStatus == 2 || it.isInFinalCheck || streak >= effectiveTargetStreak)
        }.sortedByDescending { maxOf(it.consecutiveCorrectCount, it.seqCorrectStreak) }
    }

    // 通道二：熟词终检专属提示词
    val finalCheckPromptText = remember(candidateWords) {
        val listFormatted = if (candidateWords.isNotEmpty()) {
            candidateWords.mapIndexed { idx, w -> "${idx + 1}. ${w.word}" }.joinToString(", ")
        } else {
            "1. pervade, 2. terrain, 3. climate"
        }

        """我刚刚完成了英语【熟词终检验收听写】（100% 乱序盲测验收），本轮待验收的词单如下：
[$listFormatted]

请识别我的手写听写照片并严格批改，直接输出以下固定管道格式的纯文本代码块（不要多余寒暄）：

【格式规则】
用 / 分三段，每段用 | 分割：单词段/词性段/意思段
标准单词|对或错|用户拼错的词|推荐加粗/标准词性|对或错|用户错误词性/标准意思|对或错|用户写错的意思
（注：写对的项在“对”后面直接留空；拼错时请指出手写拼错词和推荐加粗标红的局部字母；漏写或写错如实填写）

【输出范例】
pervade|错|Prevade|re/v.|错|n./弥漫，渗透，遍及|错|错误样例
terrain|错|terrian|ia/n.|对|/地形|对|
bear|对||/v.|对|/忍受|错|出生
climate|对||/n.|对|/气候|对|"""
    }

    // 处理并应用批改文本 (严格按规范先预校验，不合规一律拦截弹窗提示，绝不写入脏数据)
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

                    if (channel == ChannelMode.FINAL_VERIFICATION) {
                        val passMsg = "🏆 终检通过标熟: ${updatedResult.finalCheckPassedCount} 词"
                        val failMsg = "💥 失败打回: ${updatedResult.finalCheckFailedCount} 词"
                        val blockMsg = if (updatedResult.interceptedCount > 0) "，⚠️ 拦截未满${effectiveTargetStreak}次词: ${updatedResult.interceptedCount} 词" else ""
                        Toast.makeText(context, "熟词终检验收完成！$passMsg | $failMsg$blockMsg", Toast.LENGTH_LONG).show()
                    } else {
                        val promoMsg = if (updatedResult.enteredFinalCheckCount > 0) "，🎯 新入【熟词终检池】: ${updatedResult.enteredFinalCheckCount} 词" else ""
                        val streakMsg = "，🔥 连对进度更新: ${updatedResult.streakUpdatedCount} 词"
                        Toast.makeText(
                            context,
                            "普通批改完成！✅全对: ${result.correctCount} 词，❌错题: ${result.errorCount} 词$streakMsg$promoMsg",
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

    // 通道一：上传普通批改 TXT 文件选择器 (硬编码 ChannelMode.NORMAL)
    val normalTxtFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                processingChannel = ChannelMode.NORMAL
                isProcessing = true
                try {
                    val content = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                        } ?: ""
                    }
                    if (content.isNotBlank()) {
                        processGradingText(content, ChannelMode.NORMAL)
                    } else {
                        Toast.makeText(context, "无法读取文件内容", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "读取文件异常: ${e.message}", Toast.LENGTH_SHORT).show()
                } finally {
                    isProcessing = false
                    processingChannel = null
                }
            }
        }
    }

    // 通道二：上传熟词终检 TXT 文件选择器 (硬编码 ChannelMode.FINAL_VERIFICATION)
    val finalCheckTxtFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                processingChannel = ChannelMode.FINAL_VERIFICATION
                isProcessing = true
                try {
                    val content = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                        } ?: ""
                    }
                    if (content.isNotBlank()) {
                        processGradingText(content, ChannelMode.FINAL_VERIFICATION)
                    } else {
                        Toast.makeText(context, "无法读取文件内容", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "读取文件异常: ${e.message}", Toast.LENGTH_SHORT).show()
                } finally {
                    isProcessing = false
                    processingChannel = null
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
            // 顶部导航栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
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
                Column {
                    Text(
                        text = "错题导入与双通道三维批改",
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "彻底隔离：普通听写批改 ⟷ 熟词终检验收",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            // 主内容滚动区
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // ==================== 批改结算报告单 (上传/粘贴后原地弹出) ====================
                if (gradingResult != null) {
                    val res = gradingResult!!
                    GradingSettlementReportCard(
                        res = res,
                        onStartReviewSession = onStartReviewSession
                    )
                }

                // ==================== 通道一（蓝色/琥珀橙）：【📥 普通听写批改上传】 ====================
                ChannelNormalCard(
                    isDark = isDark,
                    isProcessing = isProcessing && processingChannel == ChannelMode.NORMAL,
                    onUploadTxtClick = {
                        normalTxtFilePicker.launch("text/*")
                    },
                    onPasteTextClick = {
                        pasteDialogChannel = ChannelMode.NORMAL
                        val clip = clipboardManager.getText()?.text ?: ""
                        pasteTextContent = clip
                        showPasteDialog = true
                    }
                )

                // ==================== 通道二（尊贵紫/翠绿）：【🏆 熟词终检专属批改上传】 ====================
                ChannelFinalVerificationCard(
                    isDark = isDark,
                    candidateWords = candidateWords,
                    isExpanded = isCandidateListExpanded,
                    onToggleExpand = { isCandidateListExpanded = !isCandidateListExpanded },
                    isProcessing = isProcessing && processingChannel == ChannelMode.FINAL_VERIFICATION,
                    onStartRandomDictation = {
                        if (candidateWords.isEmpty()) {
                            Toast.makeText(context, "当前暂无待终检熟词，请先在普通通道积累连对", Toast.LENGTH_SHORT).show()
                        } else {
                            val shuffled = candidateWords.shuffled(kotlin.random.Random(System.currentTimeMillis()))
                            Toast.makeText(context, "已启动【熟词终检】：已强制 100% 乱序盲测打乱顺序！", Toast.LENGTH_SHORT).show()
                            onStartDictation?.invoke(
                                DictationConfig(isRandomOrder = true),
                                shuffled,
                                "熟词终检"
                            )
                        }
                    },
                    onUploadFinalTxtClick = {
                        finalCheckTxtFilePicker.launch("text/*")
                    },
                    onPasteFinalTextClick = {
                        pasteDialogChannel = ChannelMode.FINAL_VERIFICATION
                        val clip = clipboardManager.getText()?.text ?: ""
                        pasteTextContent = clip
                        showPasteDialog = true
                    },
                    onCopyPromptClick = {
                        clipboardManager.setText(AnnotatedString(finalCheckPromptText))
                        Toast.makeText(context, "已复制【熟词终检专属】AI 批改提示词！", Toast.LENGTH_LONG).show()
                    }
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // 粘贴批改文本弹窗
    if (showPasteDialog) {
        val targetChannel = pasteDialogChannel
        val channelTitle = if (targetChannel == ChannelMode.FINAL_VERIFICATION) "【通道二：熟词终检专属】" else "【通道一：普通听写】"
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = {
                Text("粘贴批改文本 - $channelTitle", color = TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Column {
                    Text(
                        text = if (targetChannel == ChannelMode.FINAL_VERIFICATION)
                            "提示：通道二已启用双重安全锁，只有满 $effectiveTargetStreak 次连对的熟词才能在此通关标熟，普通词将自动拦截保护。"
                        else
                            "提示：通道一仅更新常规连对进度，满 $effectiveTargetStreak 次自动移入待终检池，绝不越权标熟。",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pasteTextContent,
                        onValueChange = { pasteTextContent = it },
                        placeholder = { Text("例如：climate|对/n.|对/气候|对", color = TextMuted) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = if (targetChannel == ChannelMode.FINAL_VERIFICATION) Color(0xFF8B5CF6) else AccentOrange,
                            unfocusedBorderColor = CardBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPasteDialog = false
                        if (pasteTextContent.isNotBlank()) {
                            processGradingText(pasteTextContent, targetChannel)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (targetChannel == ChannelMode.FINAL_VERIFICATION) Color(0xFF7C3AED) else AccentOrange
                    )
                ) {
                    Text("开始解析导入", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text("取消", color = TextSecondary)
                }
            },
            containerColor = CardBackground,
            shape = RoundedCornerShape(16.dp)
        )
    }

    // 输入语法错误拦截弹窗（带右上角 ✕ 叉叉关闭按钮，未按规则直接拒绝导入）
    val errDialog = validationErrorDialog
    if (errDialog != null) {
        AlertDialog(
            onDismissRequest = { validationErrorDialog = null },
            containerColor = CardBackground,
            shape = RoundedCornerShape(18.dp),
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = errDialog.errorSummaryTitle.ifBlank { "输入格式错误" },
                        color = Color(0xFFEF4444),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { validationErrorDialog = null },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "关闭",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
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
                        color = TextPrimary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )

                    if (errDialog.invalidLines.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(DarkBackground)
                                .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "问题行明细（前 ${minOf(errDialog.invalidLines.size, 5)} 条）：",
                                    color = Color(0xFFFCA5A5),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                errDialog.invalidLines.take(5).forEach { bad ->
                                    Text(
                                        text = "• 第 ${bad.lineNumber} 行：${bad.rawLine}\n   原因：${bad.reason}",
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = 15.sp
                                    )
                                }
                                if (errDialog.invalidLines.size > 5) {
                                    Text(
                                        text = "…… 共有 ${errDialog.invalidLines.size} 行不合规",
                                        color = TextMuted,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CardHighlight)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = PromptTemplatesRepository.GRADING_FORMAT_RULES_DESC,
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { validationErrorDialog = null }) {
                    Text("我知道了", color = AccentOrange, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

/**
 * 通道一（蓝色/琥珀橙）：【📥 普通听写批改上传】卡片
 */
@Composable
private fun ChannelNormalCard(
    isDark: Boolean,
    isProcessing: Boolean,
    onUploadTxtClick: () -> Unit,
    onPasteTextClick: () -> Unit
) {
    val targetConsecutiveCorrect by DisplaySettingsRepository.targetConsecutiveCorrect.collectAsState()
    val effectiveTargetStreak = targetConsecutiveCorrect.coerceAtLeast(2)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF3B82F6).copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = Color(0xFF3B82F6),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "📥 通道一：普通听写批改上传",
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "适用于日常单元听写、今日完成听写、今日错题复习批改",
                        color = TextSecondary,
                        fontSize = 11.5.sp
                    )
                }
            }

            // 隔离铁律徽章
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = if (isDark) Color(0xFF1E293B) else Color(0xFFEFF6FF),
                border = BorderStroke(1.dp, Color(0xFF3B82F6).copy(alpha = 0.35f)),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "🛡️ 底层隔离铁律：走通道一全对仅累加连对次数 (1/$effectiveTargetStreak -> ... -> $effectiveTargetStreak/$effectiveTargetStreak)，满 $effectiveTargetStreak 次自动进入【熟词终检池】，绝不直接误标熟！",
                    color = Color(0xFF3B82F6),
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            // 核心按钮 1：上传普通批改 TXT 文件
            Button(
                onClick = onUploadTxtClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
            ) {
                Icon(imageVector = Icons.Default.UploadFile, contentDescription = null, tint = DarkBackground)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "📄 上传普通批改 TXT 文件",
                    color = DarkBackground,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // 核心按钮 2：粘贴普通批改文本
            OutlinedButton(
                onClick = onPasteTextClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                border = BorderStroke(1.dp, CardHighlight)
            ) {
                Icon(imageVector = Icons.Default.ContentPaste, contentDescription = null, tint = AccentOrange)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "📋 粘贴普通批改文本",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (isProcessing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AccentOrange, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("正在执行普通批改状态更新...", color = TextSecondary, fontSize = 12.sp)
                }
            }
        }
    }
}

/**
 * 通道二（尊贵紫/翠绿）：【🏆 熟词终检专属批改上传】卡片
 */
@Composable
private fun ChannelFinalVerificationCard(
    isDark: Boolean,
    candidateWords: List<WordItem>,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    isProcessing: Boolean,
    onStartRandomDictation: () -> Unit,
    onUploadFinalTxtClick: () -> Unit,
    onPasteFinalTextClick: () -> Unit,
    onCopyPromptClick: () -> Unit
) {
    val targetConsecutiveCorrect by DisplaySettingsRepository.targetConsecutiveCorrect.collectAsState()
    val effectiveTargetStreak = targetConsecutiveCorrect.coerceAtLeast(2)

    val cardBg = if (isDark) Color(0xFF1B162E) else Color(0xFFFAF5FF)
    val cardBorderColor = if (isDark) Color(0xFF7C3AED) else Color(0xFFC084FC)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.5.dp, cardBorderColor)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF8B5CF6).copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = Color(0xFF8B5CF6),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "🏆 通道二：熟词终检专属批改上传",
                        color = Color(0xFF8B5CF6),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "专属验收满 $effectiveTargetStreak 次连对候选词；全对正式标熟，写错打回复习！",
                        color = TextSecondary,
                        fontSize = 11.5.sp
                    )
                }
            }

            // 双重安全锁告示
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = if (isDark) Color(0xFF281C3D) else Color(0xFFF3E8FF),
                border = BorderStroke(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.35f)),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "🔒 双重防误杀安全锁已就绪：未满 $effectiveTargetStreak 次连对的单词若在此误传将自动拦截保护，绝不越权标熟！",
                    color = if (isDark) Color(0xFFC084FC) else Color(0xFF7C3AED),
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            // 功能 1：候选熟词实时看板
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = if (isDark) Color(0xFF131022) else Color.White,
                border = BorderStroke(1.dp, if (isDark) Color(0xFF2E244D) else Color(0xFFE9D5FF))
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "🎯 当前待终检熟词：",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF8B5CF6).copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = "${candidateWords.size} 词",
                                    color = Color(0xFF8B5CF6),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        if (candidateWords.isNotEmpty()) {
                            TextButton(onClick = onToggleExpand) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (isExpanded) "收起" else "展开词单",
                                        color = Color(0xFF8B5CF6),
                                        fontSize = 12.sp
                                    )
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = Color(0xFF8B5CF6),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (candidateWords.isEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "💡 当前词书中暂无满 $effectiveTargetStreak 次连对的候选词条。请先在通道一中完成日常听写积累连对！",
                            color = TextSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        )
                    } else if (isExpanded) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            candidateWords.forEachIndexed { idx, wordItem ->
                                val streak = maxOf(wordItem.consecutiveCorrectCount, wordItem.seqCorrectStreak)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f, fill = false)
                                    ) {
                                        Text(
                                            text = "${idx + 1}. ${wordItem.word}",
                                            color = TextPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (wordItem.pos.isNotBlank()) {
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = wordItem.pos,
                                                color = Color(0xFF3B82F6),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = Color(0xFF10B981).copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = "🔥 连对 $streak/$effectiveTargetStreak 次",
                                            color = Color(0xFF10B981),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 功能 2：快捷启动随机终检按钮 (强制 100% 打乱顺序)
            Button(
                onClick = onStartRandomDictation,
                enabled = candidateWords.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF10B981),
                    disabledContainerColor = Color(0xFF64748B).copy(alpha = 0.3f)
                )
            ) {
                Icon(imageVector = Icons.Default.Casino, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "🎲 立即随机听写待终检熟词 (${candidateWords.size} 词)",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // 功能 3：专属终检批改上传按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onUploadFinalTxtClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                ) {
                    Icon(imageVector = Icons.Default.UploadFile, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "🏆 上传终检 TXT",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onPasteFinalTextClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF8B5CF6)),
                    border = BorderStroke(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.5f))
                ) {
                    Icon(imageVector = Icons.Default.ContentPaste, contentDescription = null, tint = Color(0xFF8B5CF6), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "📋 粘贴终检文本",
                        color = if (isDark) Color(0xFFC084FC) else Color(0xFF7C3AED),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 功能 4：专属提示词复制按钮
            OutlinedButton(
                onClick = onCopyPromptClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF8B5CF6)),
                border = BorderStroke(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.35f))
            ) {
                Text(
                    text = "📋 复制待终检熟词的 AI 批改提示词",
                    color = if (isDark) Color(0xFFC084FC) else Color(0xFF7C3AED),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (isProcessing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color(0xFF8B5CF6), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("正在执行熟词终检双重安全锁判定...", color = TextSecondary, fontSize = 12.sp)
                }
            }
        }
    }
}

/**
 * 批改结果报告单 (带双通道鲜明标志与拦截提示)
 */
@Composable
private fun GradingSettlementReportCard(
    res: GradingReportResult,
    onStartReviewSession: ((List<String>) -> Unit)?
) {
    val targetConsecutiveCorrect by DisplaySettingsRepository.targetConsecutiveCorrect.collectAsState()
    val effectiveTargetStreak = targetConsecutiveCorrect.coerceAtLeast(2)

    val isDark = LocalAppColors.current.isDark
    val isFinalVerification = (res.channelMode == ChannelMode.FINAL_VERIFICATION)

    val reportBorderColor = if (isFinalVerification) Color(0xFF8B5CF6) else (if (res.errorCount == 0) Color(0xFF4CAF50) else AccentOrange)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        border = BorderStroke(1.5.dp, reportBorderColor)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // 报告单顶部双通道状态横幅
            if (isFinalVerification) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isDark) Color(0xFF281C3D) else Color(0xFFFAF5FF),
                    border = BorderStroke(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "🏆 熟词终检验收完成：正式通关标熟 ${res.finalCheckPassedCount} 词 | 终检失败打回重练 ${res.finalCheckFailedCount} 词 | 资格未满自动拦截 ${res.interceptedCount} 词",
                            color = Color(0xFF8B5CF6),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 18.sp
                        )
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isDark) Color(0xFF1E293B) else Color(0xFFEFF6FF),
                    border = BorderStroke(1.dp, Color(0xFF3B82F6).copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "📥 普通听写批改完成：共处理 ${res.totalCount} 词 | 连对进度更新 ${res.streakUpdatedCount} 词 | 新增错词 ${res.newErrorCount} 词",
                            color = Color(0xFF3B82F6),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 18.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "（注：满${effectiveTargetStreak}次连对词汇已进入“熟词终检池”，请前往熟词终检通道进行最终随机验收）",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 第一道安全锁拦截告警盒子
            if (res.interceptedCount > 0) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isDark) Color(0xFF332014) else Color(0xFFFEF3C7),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "⚠️ 资格白名单拦截保护触发（共 ${res.interceptedCount} 词尚未满 $effectiveTargetStreak 次连对，未标熟）：",
                            color = Color(0xFFD97706),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        res.interceptedItems.take(5).forEach { (word, streak) ->
                            Text(
                                text = "• ⚠️ [$word] 尚未满 $effectiveTargetStreak 次连对 (当前仅 $streak/$effectiveTargetStreak 次)，已自动拦截保护，未标熟！",
                                color = if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309),
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            )
                        }
                        if (res.interceptedItems.size > 5) {
                            Text(
                                text = "... 等共 ${res.interceptedItems.size} 个词已全部拦截保护",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // 标熟升级横幅
            if (res.finalCheckPassedCount > 0) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isDark) Color(0xFF133826) else Color(0xFFDCFCE7),
                    border = BorderStroke(1.dp, if (isDark) Color(0xFF10B981) else Color(0xFF22C55E))
                ) {
                    Text(
                        text = "🎉 本次终检共有 ${res.finalCheckPassedCount} 个候选熟词达成终检全对，已正式通关毕业晋升为【已标熟】！",
                        color = if (isDark) Color(0xFF34D399) else Color(0xFF15803D),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // 汇总栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CardHighlight)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                Text("共批改: ${res.totalCount} 词", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text("✅ 全对: ${res.correctCount}", color = Color(0xFF81C784), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("❌ 错题: ${res.errorCount}", color = Color(0xFFFF7043), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (isFinalVerification) {
                    Text("🏆 标熟: ${res.finalCheckPassedCount}", color = Color(0xFF8B5CF6), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 逐词展示卡片
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                res.items.forEach { item ->
                    GradingItemCard(item = item)
                }
            }

            if (res.errorWordsList.isNotEmpty() && onStartReviewSession != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = { onStartReviewSession(res.errorWordsList) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("🎯 立即针对本次错词开始复习听写", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun GradingItemCard(item: GradingWordItem) {
    val isDark = LocalAppColors.current.isDark
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = CardBackground,
        border = BorderStroke(
            0.8.dp,
            if (item.isAllCorrect) (if (isDark) Color(0xFF2E7D32) else Color(0xFF10B981)) else Color(0xFFEF4444)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.word,
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (item.consecutiveCorrectCount >= 2) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0x2652C41A))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "🌟 连续全对 ${item.consecutiveCorrectCount} 次",
                                color = Color(0xFF52C41A),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (item.isAllCorrect) {
                    Text(
                        text = "✅ 学习进度 +1",
                        color = Color(0xFF81C784),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = item.errorTag,
                        color = Color(0xFFFF7043),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val currentSummary = buildString {
                append("本次: [")
                val list = mutableListOf<String>()
                list.add(if (item.isWordCorrect) "词✅" else "词❌")
                if (item.pos.isNotBlank()) {
                    list.add(if (item.isPosCorrect) "性✅" else "性❌")
                }
                if (item.meaning.isNotBlank()) {
                    list.add(if (item.isMeaningCorrect) "意✅" else "意❌")
                }
                append(list.joinToString(" "))
                append("]")
            }

            val totalTries = item.historicalDictationTotal.coerceAtLeast(1)
            val cumulativeSummary = "累计: 词错 ${item.historicalWordErrorCount}次 · 意错 ${item.historicalMeaningErrorCount}次 · 性错 ${item.historicalPosErrorCount}次 (总听 $totalTries 次)"

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isDark) Color(0xFF1B1E2D) else CardHighlight)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "$currentSummary | $cumulativeSummary",
                    color = if (item.isAllCorrect) Color(0xFF81C784) else Color(0xFFFFB74D),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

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
                        modifier = Modifier.weight(1.2f)
                    )
                }
            }

            if (item.errorExplanation.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isDark) Color(0xFF281C1E) else Color(0xFFFFF3F3))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "💡 错因：${item.errorExplanation}",
                        color = if (isDark) Color(0xFFF87171) else Color(0xFFDC2626),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 16.sp
                    )
                }
            }

            if (item.promotionReason.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                val isPromoted = item.isNewlyPromotedToFamiliar
                val promoBg = when {
                    isPromoted -> if (isDark) Color(0xFF1B382B) else Color(0xFFDCFCE7)
                    item.isAllCorrect -> if (isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9)
                    else -> if (isDark) Color(0xFF331D1D) else Color(0xFFFFEBEE)
                }
                val promoBorder = when {
                    isPromoted -> if (isDark) Color(0xFF10B981) else Color(0xFF22C55E)
                    else -> Color.Transparent
                }
                val promoTextCol = when {
                    isPromoted -> if (isDark) Color(0xFF34D399) else Color(0xFF16A34A)
                    item.isAllCorrect -> if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)
                    else -> if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(promoBg)
                        .then(if (promoBorder != Color.Transparent) Modifier.border(1.dp, promoBorder, RoundedCornerShape(6.dp)) else Modifier)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = item.promotionReason,
                        color = promoTextCol,
                        fontSize = 11.5.sp,
                        fontWeight = if (isPromoted) FontWeight.Bold else FontWeight.Medium,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusTag(
    label: String,
    value: String,
    isCorrect: Boolean,
    modifier: Modifier = Modifier
) {
    val isDark = LocalAppColors.current.isDark
    val tagBg = if (isDark) {
        if (isCorrect) Color(0xFF1B2E22) else Color(0xFF331D1D)
    } else {
        if (isCorrect) Color(0xFFE8F5E9) else Color(0xFFFFEBEE)
    }
    val tagColor = if (isDark) {
        if (isCorrect) Color(0xFF81C784) else Color(0xFFFF7043)
    } else {
        if (isCorrect) Color(0xFF2E7D32) else Color(0xFFC62828)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tagBg)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Column {
            Text(
                text = if (isCorrect) "$label: ✅对" else "$label: ❌错",
                color = tagColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = value,
                color = TextSecondary,
                fontSize = 11.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 15.sp
            )
        }
    }
}
