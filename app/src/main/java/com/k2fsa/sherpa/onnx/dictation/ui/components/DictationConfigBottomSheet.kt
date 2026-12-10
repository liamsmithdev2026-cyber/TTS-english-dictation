package com.k2fsa.sherpa.onnx.dictation.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.DictationMode
import com.k2fsa.sherpa.onnx.dictation.model.DisplaySettingsRepository
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictationConfigBottomSheet(
    initialConfig: DictationConfig? = null,
    planSummaryText: String? = null,
    onDismiss: () -> Unit,
    onStartDictation: (DictationConfig) -> Unit
) {
    val context = LocalContext.current
    val globalSaved = remember { DisplaySettingsRepository.getDictationConfig(context) }
    val base = initialConfig ?: globalSaved
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedMode by remember(base) { mutableIntStateOf(base.mode) }
    var selectedContentFilter by remember(base) { mutableIntStateOf(base.contentFilter) }
    var intervalSeconds by remember(base) { mutableIntStateOf(base.intervalSeconds) }
    var phraseBroadcastMode by remember(base) { mutableIntStateOf(base.phraseBroadcastMode) }
    var phraseSpeed by remember(base) { mutableStateOf<Float>(base.getEffectivePhraseSpeed()) }
    var phraseIntervalSeconds by remember(base) { mutableIntStateOf(base.phraseIntervalSeconds) }
    var phraseSkeletonHint by remember(base) { mutableStateOf(base.phraseSkeletonHint) }

    val isPhraseMode = (selectedContentFilter == DictationConfig.FILTER_PHRASES_ONLY)

    val isDark = LocalAppColors.current.isDark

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
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            // 1. 顶部标题栏 + 右侧关闭按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Spacer(modifier = Modifier.size(32.dp))
                Text(
                    text = "听写设置",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(CardHighlight)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "✕",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (!planSummaryText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                val bannerBg = if (isDark) Color(0xFF132038) else Color(0xFFEFF6FF)
                val bannerBorder = if (isDark) Color(0xFF1E40AF) else Color(0xFFBFDBFE)
                val bannerTextColor = if (isDark) Color(0xFF60A5FA) else Color(0xFF1E40AF)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(bannerBg)
                        .border(1.dp, bannerBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = planSummaryText,
                        color = bannerTextColor,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ==================== 核心：双模式主选项卡 (Segmented Tab) ====================
            Text(
                text = "听写模式划分",
                color = TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isDark) Color(0xFF161928) else CardHighlight)
                    .border(1.dp, CardBorder, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    DictationConfig.FILTER_WORDS_ONLY to "📘 单词模式",
                    DictationConfig.FILTER_PHRASES_ONLY to "📗 短语专属 (新)",
                    DictationConfig.FILTER_ALL to "混合模式"
                ).forEach { (filterType, label) ->
                    val isSelected = (selectedContentFilter == filterType)
                    val tabBg = when {
                        isSelected && filterType == DictationConfig.FILTER_PHRASES_ONLY -> if (isDark) Color(0xFF0F382E) else Color(0xFFD1FAE5)
                        isSelected -> AccentOrange
                        else -> Color.Transparent
                    }
                    val tabTextColor = when {
                        isSelected && filterType == DictationConfig.FILTER_PHRASES_ONLY -> if (isDark) Color(0xFF34D399) else Color(0xFF059669)
                        isSelected -> DarkBackground
                        else -> TextSecondary
                    }
                    val tabBorder = when {
                        isSelected && filterType == DictationConfig.FILTER_PHRASES_ONLY -> BorderStroke(1.dp, if (isDark) Color(0xFF2DD4BF).copy(alpha = 0.6f) else Color(0xFF10B981))
                        else -> null
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tabBg)
                            .then(if (tabBorder != null) Modifier.border(tabBorder, RoundedCornerShape(10.dp)) else Modifier)
                            .clickable { selectedContentFilter = filterType },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = tabTextColor,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // ==================== 动态参数控制区 ====================
            if (isPhraseMode) {
                // ==================== 短语专属配置面板 ====================
                // 1. 播报语速档位
                Text(
                    text = "短语朗读语速 (两遍均保持流畅自然)",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        1.0f to "1.0x 标准",
                        1.05f to "1.05x 推荐",
                        1.15f to "1.15x 流畅",
                        1.25f to "1.25x 快速"
                    ).forEach { (spd, label) ->
                        PillOptionButton(
                            text = label,
                            isSelected = kotlin.math.abs(phraseSpeed - spd) < 0.02f,
                            onClick = {
                                phraseSpeed = spd
                                phraseBroadcastMode = when (spd) {
                                    1.0f -> 0
                                    1.15f -> 2
                                    1.25f -> 3
                                    else -> 1
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 2. 写中文意思间隔 (轻快 2/3/4秒)
                Text(
                    text = "写中文意思间隔",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf(
                        2 to "2秒",
                        3 to "3秒 (推荐)",
                        4 to "4秒"
                    ).forEach { (seconds, label) ->
                        PillOptionButton(
                            text = label,
                            isSelected = (phraseIntervalSeconds == seconds),
                            fontSize = 12.5.sp,
                            modifier = Modifier.weight(1f),
                            onClick = { phraseIntervalSeconds = seconds }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 3. 短语骨架提示开关
                val skeletonCardBg = if (isDark) Color(0xFF161928) else Color(0xFFF1F5F9)
                val skeletonCardBorder = CardBorder
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(skeletonCardBg)
                        .border(1.dp, skeletonCardBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "👁️ 盲听时显示短语骨架",
                            color = TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "展示单词词数与虚词/代词符号 (如: ____ one's ____)",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }

                    Switch(
                        checked = phraseSkeletonHint,
                        onCheckedChange = { phraseSkeletonHint = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF2DD4BF),
                            uncheckedThumbColor = Color.LightGray,
                            uncheckedTrackColor = if (isDark) Color(0xFF2C3147) else Color(0xFFCBD5E1),
                            uncheckedBorderColor = Color.Transparent
                        )
                    )
                }
            } else {
                // ==================== 单词/混合传统配置面板 ====================
                // 1. 模式选择双卡片 (听发音 / 听释义)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val isPronunciation = (selectedMode == 0)
                    ModeSelectCard(
                        title = "听发音",
                        subtitle = "写单词/释义",
                        isSelected = isPronunciation,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedMode = 0 }
                    )

                    val isMeaning = (selectedMode == 1)
                    ModeSelectCard(
                        title = "听释义",
                        subtitle = "写单词",
                        isSelected = isMeaning,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedMode = 1 }
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // 2. 单词播放间隔 (2秒 / 4秒 / 6秒 / 8秒)
                Text(
                    text = "单词播放间隔",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf(2, 4, 6, 8).forEach { seconds ->
                        PillOptionButton(
                            text = "${seconds}秒",
                            isSelected = (intervalSeconds == seconds),
                            modifier = Modifier.weight(1f),
                            onClick = { intervalSeconds = seconds }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 底部启动大按钮
            Button(
                onClick = {
                    val currentSaved = DisplaySettingsRepository.getDictationConfig(context)
                    val finalConfig = currentSaved.copy(
                        mode = selectedMode,
                        contentFilter = selectedContentFilter,
                        intervalSeconds = intervalSeconds,
                        phraseBroadcastMode = phraseBroadcastMode,
                        phraseSpeed = phraseSpeed,
                        phraseIntervalSeconds = phraseIntervalSeconds,
                        phraseSkeletonHint = phraseSkeletonHint
                    )
                    DisplaySettingsRepository.updateDictationConfig(context, finalConfig)
                    onStartDictation(finalConfig)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isPhraseMode) Color(0xFF2DD4BF) else AccentOrange
                )
            ) {
                Text(
                    text = if (isPhraseMode) "准备好纸笔，开始【短语听写】" else "准备好纸笔，开始【单词听写】",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ModeSelectCard(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val cardShape = RoundedCornerShape(16.dp)
    val cardBg = when {
        isSelected && !isDark -> Color(0xFFFFFBEB)
        isSelected && isDark -> Color(0xFF24283C)
        !isDark -> Color(0xFFF1F5F9)
        else -> Color(0xFF24283C)
    }
    val cardBorder = when {
        isSelected && !isDark -> BorderStroke(2.dp, AccentOrange)
        isSelected && isDark -> BorderStroke(2.dp, AccentOrange)
        !isDark -> BorderStroke(1.dp, CardBorder)
        else -> BorderStroke(1.dp, CardBorder)
    }
    val titleColor = when {
        isSelected && !isDark -> Color(0xFF181A20)
        isSelected && isDark -> TextPrimary
        !isDark -> Color(0xFF334155)
        else -> TextPrimary
    }
    val subtitleColor = when {
        !isDark -> Color(0xFF64748B)
        else -> TextSecondary
    }

    Box(
        modifier = modifier
            .height(96.dp)
            .clip(cardShape)
            .background(cardBg)
            .border(cardBorder, cardShape)
            .clickable { onClick() }
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                color = titleColor,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = subtitleColor,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun PillOptionButton(
    text: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    onClick: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val shape = RoundedCornerShape(18.dp)
    val bg = when {
        isSelected -> AccentOrange
        !isDark -> Color(0xFFF1F5F9)
        else -> Color(0xFF282C40)
    }
    val border = when {
        isSelected -> null
        !isDark -> BorderStroke(1.dp, CardBorder)
        else -> null
    }
    val textColor = when {
        isSelected -> Color.White
        !isDark -> Color(0xFF334155)
        else -> TextPrimary
    }

    Box(
        modifier = modifier
            .height(38.dp)
            .clip(shape)
            .background(bg)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .clickable { onClick() }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = fontSize,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}
