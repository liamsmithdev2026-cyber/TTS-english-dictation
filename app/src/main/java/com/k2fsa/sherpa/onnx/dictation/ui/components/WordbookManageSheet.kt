package com.k2fsa.sherpa.onnx.dictation.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.R
import com.k2fsa.sherpa.onnx.dictation.model.WordListFilterStateStore
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.parser.IncrementalUpdateResult
import com.k2fsa.sherpa.onnx.dictation.parser.IncrementalUpdateWordbookUseCase
import com.k2fsa.sherpa.onnx.dictation.parser.ShareWordbookUseCase
import com.k2fsa.sherpa.onnx.dictation.parser.TxtWordbookParser
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 单词本管理与设置半屏面板 (WordbookManageSheet)
 * 提供【重学此书】与【增量去重更新词书】两大核心功能
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordbookManageSheet(
    wordbook: Wordbook,
    repository: WordbookRepository,
    onDismiss: () -> Unit,
    onSelectCoverImage: () -> Unit = {},
    onWordbookDeleted: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var showEditTitleDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showUpdateMethodDialog by remember { mutableStateOf(false) }
    var showClipboardUpdateDialog by remember { mutableStateOf(false) }
    var clipboardInputText by remember { mutableStateOf("") }
    var editedTitle by remember(wordbook.title) { mutableStateOf(wordbook.title) }
    var isOperating by remember { mutableStateOf(false) }
    var incrementalResultDialog by remember { mutableStateOf<IncrementalUpdateResult?>(null) }

    fun handleUpdateSuccess(result: IncrementalUpdateResult) {
        if (result.addedNewCount > 0) {
            val prevFilter = WordListFilterStateStore.getFilterState(context, wordbook.id)
            if (prevFilter.selectedStudyStatus > 0 || prevFilter.selectedChapterIds.isNotEmpty()) {
                WordListFilterStateStore.saveFilterState(
                    context,
                    wordbook.id,
                    prevFilter.copy(
                        selectedChapterIds = emptySet(),
                        selectedStudyStatus = 0
                    )
                )
            }
        }
        incrementalResultDialog = result
    }

    // TXT 文件选择器 (用于增量更新词书)
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isOperating = true
                try {
                    val inputStream = context.contentResolver.openInputStream(uri)
                    if (inputStream != null) {
                        val result = inputStream.use { stream ->
                            IncrementalUpdateWordbookUseCase.execute(
                                repository = repository,
                                wordbookId = wordbook.id,
                                inputStream = stream
                            )
                        }
                        handleUpdateSuccess(result)
                    } else {
                        Toast.makeText(context, "无法读取选中的文件", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "增量更新失败: ${e.message}", Toast.LENGTH_LONG).show()
                } finally {
                    isOperating = false
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardBackground,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            // 1. 顶部标题栏 + 关闭按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_settings),
                        contentDescription = null,
                        tint = AccentOrange,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "单词本设置",
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF2C3147))
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "✕", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 2. 当前词书概览卡片
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardHighlight, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WordbookCoverView(
                    title = wordbook.title,
                    coverPath = wordbook.coverUri,
                    modifier = Modifier
                        .width(48.dp)
                        .height(64.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = wordbook.title,
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "总词数: ${wordbook.totalWords} 词 • 已学: ${wordbook.learnedWords} 词",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "包含 ${wordbook.chapters?.size ?: 0} 个单元章节",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 3. 核心功能按钮 0: [✏️ 修改单词本名称]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardBackground)
                    .clickable {
                        editedTitle = wordbook.title
                        showEditTitleDialog = true
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(CardHighlight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_dictation_pen),
                        contentDescription = null,
                        tint = AccentOrange,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "修改单词本名称",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "当前：《${wordbook.title}》，点击重命名",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Icon(
                    painter = painterResource(id = R.drawable.ic_arrow_right),
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 核心功能按钮: [🖼️ 更改词书图片]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardBackground)
                    .clickable { onSelectCoverImage() }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(CardHighlight),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "🖼️", fontSize = 20.sp)
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "更改词书图片",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "选择相册图片作为词书专属封面",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Icon(
                    painter = painterResource(id = R.drawable.ic_arrow_right),
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 4. 核心功能按钮 1: [🔄 重学此书 (重置学习进度)]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardBackground)
                    .clickable { showResetConfirmDialog = true }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(CardHighlight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_reset_sync),
                        contentDescription = null,
                        tint = AccentOrange,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "重学此书 (重置学习进度)",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "清零已学/复习/标熟与错误状态，保留所有单词内容",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Icon(
                    painter = painterResource(id = R.drawable.ic_arrow_right),
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 4. 核心功能按钮 2: [➕ 更新词书 (支持文件与剪贴板增量导入新词，保留老词进度)]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardBackground)
                    .clickable {
                        showUpdateMethodDialog = true
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(CardHighlight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_add_circle),
                        contentDescription = null,
                        tint = Color(0xFF00E676),
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "更新词书 (增量导入新词)",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "支持本地 TXT 或剪贴板粘贴，保留老词进度并自动追加新单元",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Icon(
                    painter = painterResource(id = R.drawable.ic_arrow_right),
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 4.5. 核心功能按钮 3: [📤 分享此单词本 (发给其他用户)]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardBackground)
                    .clickable {
                        scope.launch {
                            isOperating = true
                            try {
                                Toast.makeText(context, "正在导出《${wordbook.title}》分享包...", Toast.LENGTH_SHORT).show()
                                val shareFile = ShareWordbookUseCase.exportForSharing(context, repository, wordbook)
                                ShareWordbookUseCase.invokeSystemShare(context, shareFile, wordbook.title)
                            } catch (e: Exception) {
                                Toast.makeText(context, "分享词书失败: ${e.message}", Toast.LENGTH_LONG).show()
                            } finally {
                                isOperating = false
                            }
                        }
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(CardHighlight),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "📤",
                        fontSize = 18.sp
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "分享此单词本 (发给其他用户)",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "导出完整章节与词性释义，好友收到后可一键导入",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Icon(
                    painter = painterResource(id = R.drawable.ic_arrow_right),
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 5. 危险操作按钮: [🗑️ 删除此单词书]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF2E1C22))
                    .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .clickable { showDeleteConfirmDialog = true }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444).copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "🗑️",
                        fontSize = 18.sp
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "删除此单词书",
                        color = Color(0xFFEF4444),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "彻底移除本书及所有章节记录，不可恢复",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Icon(
                    painter = painterResource(id = R.drawable.ic_arrow_right),
                    contentDescription = null,
                    tint = Color(0xFFEF4444).copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(26.dp))

            if (isOperating) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = AccentOrange, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(text = "正在处理中，请稍候...", color = TextSecondary, fontSize = 14.sp)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // 修改单词本名称弹窗
    if (showEditTitleDialog) {
        AlertDialog(
            onDismissRequest = { showEditTitleDialog = false },
            containerColor = CardBackground,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = "修改单词本名称",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "请输入新的词书名称，修改后封面与主页顶栏将实时刷新：",
                        color = TextSecondary,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = editedTitle,
                        onValueChange = { editedTitle = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentOrange,
                            unfocusedBorderColor = CardBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = AccentOrange
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = editedTitle.trim()
                        if (clean.isBlank()) {
                            Toast.makeText(context, "词书名称不能为空", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        showEditTitleDialog = false
                        scope.launch {
                            isOperating = true
                            try {
                                repository.updateWordbookTitle(wordbook.id, clean)
                                Toast.makeText(context, "词书名称已成功修改为《$clean》！", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            } catch (e: Exception) {
                                Toast.makeText(context, "修改失败: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                isOperating = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(text = "保存修改", color = Color(0xFF141622), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditTitleDialog = false }) {
                    Text(text = "取消", color = TextSecondary)
                }
            }
        )
    }

    // 重学此书二次确认弹窗
    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            containerColor = CardBackground,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = "重学此书确认",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "确定要重学《${wordbook.title}》吗？\n\n本书所有单词的已学习、复习中、已标熟状态及错误次数将全部清零重置为【未学习】，词条内容本身保留。",
                    color = TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirmDialog = false
                        scope.launch {
                            isOperating = true
                            try {
                                repository.resetWordbookStudyProgress(wordbook.id)
                                Toast.makeText(context, "已成功重置《${wordbook.title}》学习进度为未学习！", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            } catch (e: Exception) {
                                Toast.makeText(context, "重置失败: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                isOperating = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(text = "确认清零重学", color = Color(0xFF141622), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmDialog = false }) {
                    Text(text = "取消", color = TextSecondary)
                }
            }
        )
    }

    // 更新方式选择弹窗（剪贴板粘贴 vs 本地 TXT 文件）
    if (showUpdateMethodDialog) {
        AlertDialog(
            onDismissRequest = { showUpdateMethodDialog = false },
            containerColor = CardBackground,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = "选择更新词书方式",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "已有单词会自动跳过并保留学习进度；新单元与新词将自动追加并保留多词性标注。",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    Button(
                        onClick = {
                            showUpdateMethodDialog = false
                            val clipText = clipboardManager.getText()?.text ?: ""
                            if (clipText.isNotBlank() && clipboardInputText.isBlank()) {
                                clipboardInputText = clipText
                            }
                            showClipboardUpdateDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "📋 从剪贴板 / 粘贴文本导入新词",
                            color = Color(0xFF141622),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            showUpdateMethodDialog = false
                            runCatching {
                                filePickerLauncher.launch("text/*")
                            }.onFailure {
                                Toast.makeText(context, "打开文件选择器失败: ${it.message}", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
                    ) {
                        Text(
                            text = "📂 选择本地 .txt 词书文件",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showUpdateMethodDialog = false }) {
                    Text("取消", color = TextSecondary)
                }
            }
        )
    }

    // 剪贴板粘贴增量导入弹窗
    if (showClipboardUpdateDialog) {
        val preview = remember(clipboardInputText) {
            TxtWordbookParser.analyzePreviewText(clipboardInputText)
        }
        AlertDialog(
            onDismissRequest = { showClipboardUpdateDialog = false },
            containerColor = CardBackground,
            shape = RoundedCornerShape(20.dp),
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "📋 剪贴板导入新词",
                        color = TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = {
                            val clipText = clipboardManager.getText()?.text ?: ""
                            if (clipText.isBlank()) {
                                Toast.makeText(context, "剪贴板为空，请先复制词表文本", Toast.LENGTH_SHORT).show()
                            } else {
                                clipboardInputText = clipText
                                Toast.makeText(context, "已从剪贴板读取 ${clipText.lines().size} 行内容", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Text("一键粘贴", color = AccentOrange, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "格式：# 单元名  |  单词|n. 意思1；v. 意思2  |  单词|n./v.|意思  |  短语|意思",
                        color = TextSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                    OutlinedTextField(
                        value = clipboardInputText,
                        onValueChange = { clipboardInputText = it },
                        placeholder = {
                            Text(
                                text = "# 第三单元 熟词生义\nstate|n. 状况；v. 正式声明\nconcern about|对……的担忧",
                                color = TextMuted,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentOrange,
                            unfocusedBorderColor = CardBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = AccentOrange
                        )
                    )
                    if (clipboardInputText.isNotBlank()) {
                        val totalItems = preview.wordCount + preview.phraseCount
                        Text(
                            text = "预扫描：${preview.chapterCount} 个章节 · ${preview.wordCount} 词 · ${preview.phraseCount} 短语" +
                                    (if (preview.multiPosCount > 0) " · 含 ${preview.multiPosCount} 个多词性词条" else "") +
                                    (if (totalItems == 0) "（未检测到有效词条）" else ""),
                            color = if (totalItems > 0) Color(0xFF34D399) else Color(0xFFF59E0B),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val text = clipboardInputText.trim()
                        if (text.isBlank()) {
                            Toast.makeText(context, "请先粘贴或输入词条文本", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        showClipboardUpdateDialog = false
                        scope.launch {
                            isOperating = true
                            try {
                                val result = IncrementalUpdateWordbookUseCase.executeText(
                                    repository = repository,
                                    wordbookId = wordbook.id,
                                    rawText = text
                                )
                                clipboardInputText = ""
                                handleUpdateSuccess(result)
                            } catch (e: Exception) {
                                Toast.makeText(context, "剪贴板更新失败: ${e.message}", Toast.LENGTH_LONG).show()
                            } finally {
                                isOperating = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(text = "🚀 开始增量更新", color = Color(0xFF141622), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClipboardUpdateDialog = false }) {
                    Text(text = "取消", color = TextSecondary)
                }
            }
        )
    }

    // 增量更新成功弹窗
    if (incrementalResultDialog != null) {
        val res = incrementalResultDialog!!
        val chapterTip = if (res.addedChapterNames.isNotEmpty()) {
            "\n\n已同步新增单元：${res.addedChapterNames.joinToString("、")}"
        } else ""
        val hintTip = if (res.addedNewCount > 0) {
            "\n（新词默认处于【未学习】状态，已为您自动切换至「全部」列表以便查看）"
        } else ""
        AlertDialog(
            onDismissRequest = {
                incrementalResultDialog = null
                onDismiss()
            },
            containerColor = CardBackground,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = "🎉 词书更新成功",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "词书更新成功！\n\n共扫描 ${res.totalScannedCount} 词，自动跳过已存在的老词 ${res.skippedOldCount} 个，成功新增 ${res.addedNewCount} 个新词！$chapterTip$hintTip",
                    color = TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        incrementalResultDialog = null
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(text = "确定", color = Color(0xFF141622), fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // 5. 彻底删除词书二次确认弹窗
    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            containerColor = CardBackground,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = "确认删除词书？",
                    color = Color(0xFFEF4444),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                val isArchiveBook = wordbook.id == WordbookRepository.LEARNED_ARCHIVE_WORDBOOK_ID
                Text(
                    text = if (isArchiveBook) {
                        "《${wordbook.title}》中保存着此前删除词书保留下来的已学词条。移除该归档视图后，本地 SQLite 全局词典库中的学习与标熟记录仍将保留。"
                    } else {
                        "删除《${wordbook.title}》将彻底移除所有未学习词条；所有已学习、待终检和已标熟词条（含阅读轨 Day 1/2/3 与听写轨）将自动保留至「已学归档词库」与本地数据库，绝不丢失。"
                    },
                    color = TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 22.sp
                )
            },
            dismissButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        scope.launch {
                            isOperating = true
                            try {
                                val preservedCount = repository.deleteWordbook(wordbook.id)
                                val msg = if (preservedCount > 0 && wordbook.id != WordbookRepository.LEARNED_ARCHIVE_WORDBOOK_ID) {
                                    "已删除《${wordbook.title}》未学词条，保留 $preservedCount 个已学词至「已学归档词库」"
                                } else {
                                    "已删除词书《${wordbook.title}》"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                onDismiss()
                                onWordbookDeleted?.invoke()
                            } catch (e: Exception) {
                                Toast.makeText(context, "删除失败: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                isOperating = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(text = "确认删除", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text(text = "取消", color = TextSecondary)
                }
            }
        )
    }
}
