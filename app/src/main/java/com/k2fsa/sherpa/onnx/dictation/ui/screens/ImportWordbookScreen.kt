package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.k2fsa.sherpa.onnx.dictation.util.SafePickImageContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import androidx.compose.material.icons.filled.ArrowBack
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.parser.TxtWordbookParser
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

private const val SAMPLE_TXT_CONTENT = """# 第一单元 自然地理与核心词
climate|n. 气候，风土
concern|n. 担忧，忧虑；v. 使担忧，涉及
appropriate|adj./v.|恰当的，合适的；拨款
a piece of cake|易如反掌的事
take off|起飞；脱下

# 第二单元 人文社科
civilization|n. 文明，文化
heritage|n. 遗产，传统
by and large|大体上，总的来说"""

@Composable
fun ImportWordbookScreen(
    repository: WordbookRepository,
    onBack: () -> Unit,
    onImportSuccess: (Wordbook) -> Unit
) {
    BackHandler {
        onBack()
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current

    var title by remember { mutableStateOf("") }
    var useClipboardMode by remember { mutableStateOf(false) }
    var clipboardText by remember { mutableStateOf("") }
    var selectedFileUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileName by remember { mutableStateOf("") }
    var selectedCoverPath by remember { mutableStateOf<String?>(null) }

    // 预览解析数据
    var parsedChapterCount by remember { mutableIntStateOf(0) }
    var parsedWordCount by remember { mutableIntStateOf(0) }
    var parsedPhraseCount by remember { mutableIntStateOf(0) }
    var parsedMultiPosCount by remember { mutableIntStateOf(0) }
    var hasNoMeaningEntries by remember { mutableStateOf(false) }

    var isAnalyzing by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }

    val clipboardPreview = remember(clipboardText) {
        if (clipboardText.isBlank()) null else TxtWordbookParser.analyzePreviewText(clipboardText)
    }

    // 选择封面图片 (安全调用原生相册，彻底防御崩溃)
    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = SafePickImageContract()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                try {
                    val savedPath = repository.saveImageToPrivateDir(uri)
                    selectedCoverPath = savedPath
                } catch (e: Exception) {
                    Toast.makeText(context, "封面保存失败: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val safeLaunchCoverPicker = {
        runCatching {
            coverPickerLauncher.launch(Unit)
        }.onFailure { e ->
            Toast.makeText(context, "调起相册失败: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    // 选择 TXT 文件
    val txtFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedFileUri = uri
            val fileName = queryDisplayName(context, uri)
            selectedFileName = fileName
            if (title.isBlank()) {
                title = fileName.substringBeforeLast(".")
            }

            // 预读取分析文件
            scope.launch {
                isAnalyzing = true
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val text = TxtWordbookParser.readTextSmart(stream)
                            val preview = TxtWordbookParser.analyzePreviewText(text)
                            parsedChapterCount = preview.chapterCount
                            parsedWordCount = preview.wordCount
                            parsedPhraseCount = preview.phraseCount
                            parsedMultiPosCount = preview.multiPosCount
                            hasNoMeaningEntries = preview.hasMissingMeaning
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "文件解析异常: ${e.message}", Toast.LENGTH_SHORT).show()
                } finally {
                    isAnalyzing = false
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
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
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "返回",
                        tint = TextPrimary
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(
                        text = "导入 TXT 词书",
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "支持自定义章节、短语与自动赋义",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            // 可滚动的主内容区
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. 词书名称输入框
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("词书名称", color = TextMuted) },
                    placeholder = { Text("例如：雅思核心词汇真经", color = TextMuted) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentOrange,
                        unfocusedBorderColor = CardBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = AccentOrange
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                val isDark = LocalAppColors.current.isDark

                // 2. 封面图片选择（可选）
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { safeLaunchCoverPicker() },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = CardBackground),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = androidx.compose.ui.graphics.SolidColor(CardBorder)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WordbookCoverView(
                            title = if (title.isNotBlank()) title else "词书",
                            coverPath = selectedCoverPath,
                            modifier = Modifier
                                .width(64.dp)
                                .height(85.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "封面图片（可选，不选则自动生成）",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (selectedCoverPath != null) "已设置自定义封面，点击可更换" else "点击从相册中选择精美封面图",
                                color = if (selectedCoverPath != null) AccentOrange else TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                // 3. 导入方式切换：本地 TXT 文件 vs 剪贴板粘贴文本
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val fileSelected = !useClipboardMode
                    val clipSelected = useClipboardMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (fileSelected) AccentOrange else CardBackground)
                            .border(1.dp, if (fileSelected) AccentOrange else CardBorder, RoundedCornerShape(12.dp))
                            .clickable { useClipboardMode = false }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "📂 选择本地 TXT",
                            color = if (fileSelected) DarkBackground else TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (clipSelected) AccentOrange else CardBackground)
                            .border(1.dp, if (clipSelected) AccentOrange else CardBorder, RoundedCornerShape(12.dp))
                            .clickable {
                                useClipboardMode = true
                                if (clipboardText.isBlank()) {
                                    val clip = clipboardManager.getText()?.text ?: ""
                                    if (clip.isNotBlank()) clipboardText = clip
                                }
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "📋 剪贴板粘贴导入",
                            color = if (clipSelected) DarkBackground else TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (!useClipboardMode) {
                    // 3A. TXT 文件选择卡片
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching {
                                    txtFilePickerLauncher.launch("text/*")
                                }.onFailure {
                                    Toast.makeText(context, "打开文件选择器失败: ${it.message}", Toast.LENGTH_SHORT).show()
                                }
                            },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (selectedFileUri != null) {
                                if (isDark) Color(0xFF1B2A22) else Color(0xFFECFDF5)
                            } else CardBackground
                        ),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = androidx.compose.ui.graphics.SolidColor(
                                if (selectedFileUri != null) {
                                    if (isDark) Color(0xFF2E7D32) else Color(0xFF10B981)
                                } else CardBorder
                            )
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (selectedFileUri != null) "✅ 已选择文件" else "📂 选择本地 .txt 词书文件",
                                color = if (selectedFileUri != null) (if (isDark) Color(0xFF81C784) else Color(0xFF059669)) else AccentOrange,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (selectedFileName.isNotBlank()) selectedFileName else "点击浏览手机存储中的 TXT 文件",
                                color = TextSecondary,
                                fontSize = 13.sp
                            )

                            if (isAnalyzing) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = AccentOrange, strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("正在智能分析词条与章节...", color = TextMuted, fontSize = 12.sp)
                                }
                            } else if (selectedFileUri != null && (parsedWordCount > 0 || parsedPhraseCount > 0)) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isDark) Color(0xFF141724) else CardHighlight)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceAround
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("$parsedChapterCount 个", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("章节/单元", color = TextMuted, fontSize = 11.sp)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("$parsedWordCount 词", color = AccentOrange, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("单词总数", color = TextMuted, fontSize = 11.sp)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("$parsedPhraseCount 条", color = if (isDark) Color(0xFF81C784) else Color(0xFF059669), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("带空格短语", color = TextMuted, fontSize = 11.sp)
                                    }
                                }

                                if (parsedMultiPosCount > 0) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "✨ 识别到 $parsedMultiPosCount 个多词性词条，导入后将按词性自动分段高亮展示",
                                        color = if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB),
                                        fontSize = 11.sp
                                    )
                                }

                                if (hasNoMeaningEntries) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "💡 检测到部分词条未写释义，导入时将自动从离线词库检索匹配并补全词性与释义",
                                        color = if (isDark) Color(0xFFFFB74D) else Color(0xFFD97706),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // 3B. 剪贴板粘贴文本导入卡片
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = CardBackground),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = androidx.compose.ui.graphics.SolidColor(CardBorder)
                        )
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "📋 粘贴词书文本",
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedButton(
                                    onClick = {
                                        val clip = clipboardManager.getText()?.text ?: ""
                                        if (clip.isBlank()) {
                                            Toast.makeText(context, "剪贴板为空，请先复制词表内容", Toast.LENGTH_SHORT).show()
                                        } else {
                                            clipboardText = clip
                                            Toast.makeText(context, "已读取剪贴板内容", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentOrange)
                                ) {
                                    Text("一键读取剪贴板", fontSize = 11.sp)
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = clipboardText,
                                onValueChange = { clipboardText = it },
                                placeholder = {
                                    Text(
                                        text = "# 第一单元 核心词汇\nconcern|n. 担忧；v. 使担忧\nappropriate|adj./v.|恰当的；拨款",
                                        color = TextMuted,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AccentOrange,
                                    unfocusedBorderColor = CardBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                    cursorColor = AccentOrange
                                )
                            )
                            if (clipboardPreview != null && (clipboardPreview.wordCount + clipboardPreview.phraseCount) > 0) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "预扫描：${clipboardPreview.chapterCount} 个章节 · ${clipboardPreview.wordCount} 词 · ${clipboardPreview.phraseCount} 短语" +
                                            if (clipboardPreview.multiPosCount > 0) " · 含 ${clipboardPreview.multiPosCount} 个多词性词条" else "",
                                    color = if (isDark) Color(0xFF34D399) else Color(0xFF059669),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // 4. 格式规范与范例说明卡片
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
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
                                text = "📝 TXT 格式规范与多词性规则",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )

                            OutlinedButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(SAMPLE_TXT_CONTENT))
                                    Toast.makeText(context, "范例已复制到剪贴板，您可以粘贴查看", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentOrange)
                            ) {
                                Text("📋 复制范例", fontSize = 11.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // 代码块展示
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isDark) Color(0xFF0F111A) else CardHighlight)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = SAMPLE_TXT_CONTENT,
                                color = if (isDark) Color(0xFF80CBC4) else Color(0xFF0D9488),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "规则说明：\n" +
                                    "1. 章节以 '#' 开头（例如 '# 第一单元 核心词汇' 或 '#Unit 1'）\n" +
                                    "2. 标准两栏：单词|词性 释义（支持多词性分段，如 concern|n. 担忧；v. 使担忧）\n" +
                                    "3. 三栏分列：单词|n./v.|释义1；释义2（自动识别并保留全部多词性）\n" +
                                    "4. 未标注词性或纯英文行，导入时将自动从内置词库反查补全词性（含多词性）\n" +
                                    "5. 包含空格的短语将自动标记为 phr. 并归入短语库",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 17.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
            }

            // 底部悬浮大按钮：立即导入
            val canImport = if (useClipboardMode) clipboardText.isNotBlank() else selectedFileUri != null
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Button(
                    onClick = {
                        if (useClipboardMode) {
                            val raw = clipboardText.trim()
                            if (raw.isBlank()) {
                                Toast.makeText(context, "请先粘贴词书文本内容", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val bookTitle = title.trim().ifBlank { "粘贴导入词书" }
                            scope.launch {
                                isImporting = true
                                try {
                                    val newWb = repository.importWordbookFromText(
                                        title = bookTitle,
                                        text = raw,
                                        coverFilePath = selectedCoverPath
                                    )
                                    Toast.makeText(context, "词书《${newWb.title}》导入成功！", Toast.LENGTH_LONG).show()
                                    onImportSuccess(newWb)
                                } catch (e: Exception) {
                                    Toast.makeText(context, "导入失败: ${e.message}", Toast.LENGTH_LONG).show()
                                } finally {
                                    isImporting = false
                                }
                            }
                        } else {
                            val uri = selectedFileUri
                            if (uri == null) {
                                Toast.makeText(context, "请先选择本地 .txt 词书文件", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val bookTitle = title.trim().ifBlank { selectedFileName.substringBeforeLast(".") }

                            scope.launch {
                                isImporting = true
                                try {
                                    context.contentResolver.openInputStream(uri)?.use { stream ->
                                        val newWb = repository.importWordbookFromStream(
                                            title = bookTitle,
                                            inputStream = stream,
                                            coverFilePath = selectedCoverPath
                                        )
                                        Toast.makeText(context, "词书《${newWb.title}》导入成功！", Toast.LENGTH_LONG).show()
                                        onImportSuccess(newWb)
                                    } ?: run {
                                        Toast.makeText(context, "无法打开所选文件流", Toast.LENGTH_SHORT).show()
                                    }
                                } catch (e: Exception) {
                                    Toast.makeText(context, "导入失败: ${e.message}", Toast.LENGTH_LONG).show()
                                } finally {
                                    isImporting = false
                                }
                            }
                        }
                    },
                    enabled = !isImporting && canImport,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(25.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentOrange,
                        disabledContainerColor = CardHighlight
                    )
                ) {
                    if (isImporting) {
                        CircularProgressIndicator(
                            color = DarkBackground,
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("正在生成词书并更新词库...", color = DarkBackground, fontWeight = FontWeight.Bold)
                    } else {
                        Text("🚀 立即导入并生成词书", color = DarkBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    var result: String? = null
    if (uri.scheme == "content") {
        val cursor = context.contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                val index = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index != -1) {
                    result = it.getString(index)
                }
            }
        }
    }
    if (result == null) {
        result = uri.path
        val cut = result?.lastIndexOf('/') ?: -1
        if (cut != -1) {
            result = result?.substring(cut + 1)
        }
    }
    return result ?: "新词书.txt"
}
