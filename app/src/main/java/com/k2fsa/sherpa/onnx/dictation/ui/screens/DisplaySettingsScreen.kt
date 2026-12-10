package com.k2fsa.sherpa.onnx.dictation.ui.screens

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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.DisplaySettingsRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialCard
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialGoldSwitch
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSegmentedBar
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSubScreenHeader
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AppThemeMode
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialGoldBorder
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

@Composable
fun DisplaySettingsScreen(
    onBack: () -> Unit
) {
    BackHandler {
        onBack()
    }

    val context = LocalContext.current
    val hideGradingRecords by DisplaySettingsRepository.hideGradingRecords.collectAsState()
    val showErrorStatsBadge by DisplaySettingsRepository.showErrorStatsBadge.collectAsState()
    val showConsecutiveCorrect by DisplaySettingsRepository.showConsecutiveCorrect.collectAsState()
    val targetConsecutiveCorrect by DisplaySettingsRepository.targetConsecutiveCorrect.collectAsState()
    val rememberLastWordPosition by DisplaySettingsRepository.rememberLastWordPosition.collectAsState()
    val dictConfig by DisplaySettingsRepository.dictationConfig.collectAsState()

    LaunchedEffect(Unit) {
        DisplaySettingsRepository.initialize(context)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            // 1. 顶部标题栏
            EditorialSubScreenHeader(
                title = "显示与听写设置",
                subtitle = "词书呈现偏好与全局默认听写参数",
                onBack = onBack
            )

            Spacer(modifier = Modifier.height(8.dp))

            // ==================== 外观模式 (三态主题切换) ====================
            Text(
                text = "外观模式",
                color = TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            val currentThemeMode by DisplaySettingsRepository.appThemeMode.collectAsState()
            val themeModes = listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.SYSTEM)
            EditorialCard {
                Box(modifier = Modifier.padding(10.dp)) {
                    EditorialSegmentedBar(
                        labels = listOf("白天模式", "黑夜模式", "跟随系统"),
                        selectedIndex = themeModes.indexOf(currentThemeMode).coerceAtLeast(0),
                        onSelect = { idx -> DisplaySettingsRepository.setAppThemeMode(context, themeModes[idx]) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ==================== 区域一：全局听写偏好设置 ====================
            Text(
                text = "全局听写参数设置 (开练默认生效)",
                color = TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            EditorialCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    // 1. 听写模式选择
                    Text(
                        text = "听写模式选择",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val isPronunciation = (dictConfig.mode == 0)
                        SettingModeCard(
                            title = "听发音",
                            subtitle = "写单词/释义",
                            isSelected = isPronunciation,
                            modifier = Modifier.weight(1f),
                            onClick = { DisplaySettingsRepository.setDictationMode(context, 0) }
                        )

                        val isMeaning = (dictConfig.mode == 1)
                        SettingModeCard(
                            title = "听释义",
                            subtitle = "写单词",
                            isSelected = isMeaning,
                            modifier = Modifier.weight(1f),
                            onClick = { DisplaySettingsRepository.setDictationMode(context, 1) }
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // 2. 听写内容范围
                    Text(
                        text = "听写内容范围",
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
                            DictationConfig.FILTER_ALL to "全部 (单词+短语)",
                            DictationConfig.FILTER_WORDS_ONLY to "仅听写单词",
                            DictationConfig.FILTER_PHRASES_ONLY to "仅听写短语"
                        ).forEach { (filterType, label) ->
                            SettingPillButton(
                                text = label,
                                isSelected = (dictConfig.contentFilter == filterType),
                                fontSize = 11.5.sp,
                                modifier = Modifier.weight(1f),
                                onClick = { DisplaySettingsRepository.setContentFilter(context, filterType) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // 3. 单词播放次数
                    Text(
                        text = "单词播放次数",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1, 2, 3).forEach { count ->
                            SettingPillButton(
                                text = "${count}次",
                                isSelected = (dictConfig.repeatCount == count),
                                modifier = Modifier.weight(1f),
                                onClick = { DisplaySettingsRepository.setRepeatCount(context, count) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // 4. 单词播放间隔
                    Text(
                        text = "单词播放间隔",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(2, 4, 6, 8).forEach { seconds ->
                            SettingPillButton(
                                text = "${seconds}秒",
                                isSelected = (dictConfig.intervalSeconds == seconds),
                                modifier = Modifier.weight(1f),
                                onClick = { DisplaySettingsRepository.setIntervalSeconds(context, seconds) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 5. 智能自适应间隔 Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "智能自适应间隔",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "根据单词/短语长短动态微调等待时间，短词不拖沓，长词写得完",
                                color = TextSecondary,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                        }

                        EditorialGoldSwitch(
                            checked = dictConfig.adaptiveInterval,
                            onCheckedChange = { isChecked ->
                                DisplaySettingsRepository.setAdaptiveInterval(context, isChecked)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 6. 自动播放下一词 Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "自动播放下一词",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "开启后无需手动点击，倒计时结束后自动听写下一个词条",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }

                        EditorialGoldSwitch(
                            checked = dictConfig.autoPlayNext,
                            onCheckedChange = { isChecked ->
                                DisplaySettingsRepository.setAutoPlayNext(context, isChecked)
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // ==================== 区域二：列表批改与掌握度显示控制 ====================
            Text(
                text = "列表批改与掌握度显示控制",
                color = TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            EditorialCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    // 1. 开关 1：显示“听几次 / 错几次”统计标签
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "显示“听几次 / 错几次”统计标签",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "在词书与已学列表中显示历史听写次数与词错/意错/性错明细",
                                color = TextSecondary,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                        }

                        EditorialGoldSwitch(
                            checked = showErrorStatsBadge,
                            onCheckedChange = { isChecked ->
                                DisplaySettingsRepository.setShowErrorStatsBadge(context, isChecked)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    androidx.compose.material3.HorizontalDivider(
                        color = CardBorder,
                        thickness = 0.8.dp
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    // 2. 开关 2：显示“连续全对次数”进度标签
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "显示“连续全对次数”进度标签",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "在列表展示顺序全对与今日完成连对天数徽章",
                                color = TextSecondary,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                        }

                        EditorialGoldSwitch(
                            checked = showConsecutiveCorrect,
                            onCheckedChange = { isChecked ->
                                DisplaySettingsRepository.setShowConsecutiveCorrect(context, isChecked)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    androidx.compose.material3.HorizontalDivider(
                        color = CardBorder,
                        thickness = 0.8.dp
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    // 3. 设置项 3：连续全对达标次数设置 (顺序全对几次算掌握)
                    Text(
                        text = "连续全对达标次数设置 (顺序全对几次算掌握)",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "顺序听写全对达到设定次数后，再随机抽查全对 1 次即可自动标熟",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            2 to "2次",
                            3 to "3次 (推荐)",
                            4 to "4次",
                            5 to "5次"
                        ).forEach { (count, label) ->
                            SettingPillButton(
                                text = label,
                                isSelected = (targetConsecutiveCorrect == count),
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                                onClick = { DisplaySettingsRepository.setTargetConsecutiveCorrect(context, count) }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // ==================== 区域三：词书视觉呈现设置 ====================
            Text(
                text = "词书呈现与位置记忆设置",
                color = TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            // 1. 记住上次选词与列表位置
            EditorialCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "记住上次选词与列表位置",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (rememberLastWordPosition) "当前状态：已开启智能位置锚定" else "当前状态：已关闭（每次从头显示）",
                                color = if (rememberLastWordPosition) WarmGold else TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        EditorialGoldSwitch(
                            checked = rememberLastWordPosition,
                            onCheckedChange = { isChecked ->
                                DisplaySettingsRepository.setRememberLastWordPosition(context, isChecked)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "开启后，从听写界面返回或下次重新进入词书时，列表将自动滚动并高亮定位到上次选中的单词位置。",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(36.dp))
        }
    }
}

@Composable
private fun SettingModeCard(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val bg = if (isSelected) {
        if (isDark) Color(0xFF282115) else EditorialGoldSoft
    } else CardHighlight
    val borderColor = if (isSelected) EditorialGoldBorder else CardBorder
    val titleColor = if (isSelected) {
        if (isDark) WarmGoldLight else WarmGoldDark
    } else TextPrimary

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            color = titleColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = subtitle,
            color = if (isSelected) titleColor else TextSecondary,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun SettingPillButton(
    text: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 13.sp,
    onClick: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val bg = if (isSelected) {
        if (isDark) WarmGold else EditorialSurfaceDark
    } else CardHighlight
    val fg = if (isSelected) {
        if (isDark) EditorialSurfaceDark else EditorialInkOnDark
    } else TextPrimary

    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = fontSize,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
