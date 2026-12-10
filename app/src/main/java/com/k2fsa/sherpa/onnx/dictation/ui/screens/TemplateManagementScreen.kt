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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.remember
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
import com.k2fsa.sherpa.onnx.dictation.model.PromptTemplatesRepository
import com.k2fsa.sherpa.onnx.dictation.repository.DictationHistoryRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialCard
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialGoldOutlineButton
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialObsidianButton
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSegmentedBar
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSubScreenHeader
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialEmerald
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialEmeraldBright
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialGoldSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSurfaceDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGold
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldLight

/**
 * 样例管理与 AI Agent 提示词生成器页面
 * 1. 上半区：固定标准格式规则与范例（只读锁定，不可编辑，仅支持一键复制范例）
 *    - 新版 TXT / 剪贴板导入词书标准格式规则
 *    - 批改文件标准格式规则
 * 2. 下半区：给 AI Agent 的词书生成与批改提示词生成器（支持自由编辑、持久化保存与恢复默认）
 */
@Composable
fun TemplateManagementScreen(
    onBack: () -> Unit
) {
    BackHandler {
        onBack()
    }

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val isDark = LocalAppColors.current.isDark

    LaunchedEffect(Unit) {
        PromptTemplatesRepository.initialize(context)
    }

    val wordbookAgentPrompt by PromptTemplatesRepository.wordbookAgentPrompt.collectAsState()
    val wordGradingPrompt by PromptTemplatesRepository.wordGradingPrompt.collectAsState()
    val phraseGradingPrompt by PromptTemplatesRepository.phraseGradingPrompt.collectAsState()

    val sessions by DictationHistoryRepository.sessionsFlow.collectAsState()
    val latestSession = sessions.firstOrNull()

    // AI 提示词页签：0 = AI 生成词书提示词 | 1 = 单词批改提示词 | 2 = 短语批改提示词
    var selectedAgentTab by remember { mutableIntStateOf(0) }

    val latestWordsFormatted = remember(latestSession) {
        if (latestSession != null && latestSession.words.isNotEmpty()) {
            val singleWords = latestSession.words.filter { !it.contains(" ") }
            val list = if (singleWords.isNotEmpty()) singleWords else latestSession.words
            list.mapIndexed { idx, w -> "${idx + 1}. $w" }.joinToString(", ")
        } else {
            "1. climate, 2. terrain, 3. accustom"
        }
    }

    val latestPhrasesFormatted = remember(latestSession) {
        if (latestSession != null && latestSession.words.isNotEmpty()) {
            val phraseWords = latestSession.words.filter { it.contains(" ") }
            val list = if (phraseWords.isNotEmpty()) phraseWords else latestSession.words
            list.mapIndexed { idx, w -> "${idx + 1}. $w" }.joinToString(", ")
        } else {
            "1. keep a promise, 2. break a promise, 3. take for granted, 4. a piece of cake"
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
            EditorialSubScreenHeader(
                title = "样例管理与 AI 提示词",
                subtitle = "固定格式规范（只读复制）· AI Agent 提示词（可自由编辑）",
                onBack = onBack,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                FixedStandardRuleCard(
                    title = "新版词书导入标准格式规则",
                    description = PromptTemplatesRepository.IMPORT_FORMAT_RULES_DESC,
                    exampleText = PromptTemplatesRepository.IMPORT_FORMAT_EXAMPLE,
                    isDark = isDark,
                    onCopyExample = {
                        clipboardManager.setText(AnnotatedString(PromptTemplatesRepository.IMPORT_FORMAT_EXAMPLE))
                        Toast.makeText(context, "词书导入范例已复制到剪贴板", Toast.LENGTH_SHORT).show()
                    }
                )

                FixedStandardRuleCard(
                    title = "批改文件标准格式规则",
                    description = PromptTemplatesRepository.GRADING_FORMAT_RULES_DESC,
                    exampleText = PromptTemplatesRepository.GRADING_FORMAT_EXAMPLE,
                    isDark = isDark,
                    onCopyExample = {
                        clipboardManager.setText(AnnotatedString(PromptTemplatesRepository.GRADING_FORMAT_EXAMPLE))
                        Toast.makeText(context, "批改范例已复制到剪贴板", Toast.LENGTH_SHORT).show()
                    }
                )

                // 可编辑卡片 3：复制给 AI 的词书生成与批改提示词生成器
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "复制给 AI 的批改与词书生成器",
                                color = TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isDark) Color(0xFF282115) else EditorialGoldSoft)
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "可自由编辑",
                                    color = if (isDark) WarmGoldLight else WarmGoldDark,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "一键复制 AI Agent 提示词发给豆包 / ChatGPT / Gemini，让 AI 自动整理书本资料成词书，或按上方固定格式批改听写文本：",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        EditorialSegmentedBar(
                            labels = listOf("生成词书", "单词批改", "短语批改"),
                            selectedIndex = selectedAgentTab,
                            onSelect = { selectedAgentTab = it }
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        val currentTemplateText = when (selectedAgentTab) {
                            0 -> wordbookAgentPrompt
                            1 -> wordGradingPrompt
                            else -> phraseGradingPrompt
                        }

                        val tabHintText = when (selectedAgentTab) {
                            0 -> "使用方式：点下方「一键复制」发给 AI，并附带你的书本资料/PDF/笔记，AI 即可生成可直接剪贴板导入的标准词书文本。"
                            1 -> "占位符说明：{{WORD_LIST}} 在复制时会自动替换为最新一轮听写单词（当前：${latestWordsFormatted.take(40)}...），若删掉占位符则会自动附在文末。"
                            else -> "占位符说明：{{WORD_LIST}} 在复制时会自动替换为最新一轮听写短语（当前：${latestPhrasesFormatted.take(40)}...），若删掉占位符则会自动附在文末。"
                        }

                        Text(
                            text = tabHintText,
                            color = TextMuted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = currentTemplateText,
                            onValueChange = { updated ->
                                when (selectedAgentTab) {
                                    0 -> PromptTemplatesRepository.saveWordbookAgentPrompt(context, updated)
                                    1 -> PromptTemplatesRepository.saveWordGradingPrompt(context, updated)
                                    else -> PromptTemplatesRepository.savePhraseGradingPrompt(context, updated)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp),
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                lineHeight = 17.sp
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = WarmGold,
                                unfocusedBorderColor = CardBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedContainerColor = DarkBackground,
                                unfocusedContainerColor = DarkBackground,
                                cursorColor = WarmGold
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "修改已实时自动保存",
                                color = if (isDark) EditorialEmeraldBright else EditorialEmerald,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                            TextButton(
                                onClick = {
                                    when (selectedAgentTab) {
                                        0 -> PromptTemplatesRepository.resetWordbookAgentPrompt(context)
                                        1 -> PromptTemplatesRepository.resetWordGradingPrompt(context)
                                        else -> PromptTemplatesRepository.resetPhraseGradingPrompt(context)
                                    }
                                    Toast.makeText(context, "已恢复默认 AI Agent 提示词", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Text("恢复默认模板", color = TextSecondary, fontSize = 12.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        val copyLabel = when (selectedAgentTab) {
                            0 -> "一键复制【AI 生成词书】提示词"
                            1 -> "一键复制【单词批改】提示词"
                            else -> "一键复制【短语批改】提示词"
                        }

                        EditorialObsidianButton(
                            text = copyLabel,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val finalPrompt = when (selectedAgentTab) {
                                    0 -> wordbookAgentPrompt
                                    1 -> PromptTemplatesRepository.buildPromptWithWordList(wordGradingPrompt, latestWordsFormatted)
                                    else -> PromptTemplatesRepository.buildPromptWithWordList(phraseGradingPrompt, latestPhrasesFormatted)
                                }
                                clipboardManager.setText(AnnotatedString(finalPrompt))
                                Toast.makeText(context, "已复制 AI Agent 提示词，可直接发给 AI 处理！", Toast.LENGTH_LONG).show()
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

/**
 * 固定标准格式规则与范例展示卡（严格只读锁定，用户不可编辑，仅可复制范例）
 */
@Composable
private fun FixedStandardRuleCard(
    title: String,
    description: String,
    exampleText: String,
    isDark: Boolean,
    onCopyExample: () -> Unit
) {
    EditorialCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = title,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "固定解析规范（只读锁定，不可更改）",
                        color = TextMuted,
                        fontSize = 10.5.sp
                    )
                }
                EditorialGoldOutlineButton(
                    text = "复制范例",
                    onClick = onCopyExample
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = description,
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isDark) Color(0xFF1A1A1E) else EditorialSurfaceDark)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) {
                Text(
                    text = exampleText,
                    color = WarmGoldLight,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 19.sp
                )
            }
        }
    }
}
