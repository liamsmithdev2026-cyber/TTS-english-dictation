package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialCard
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialGoldSwitch
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialOatButton
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSubScreenHeader
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialGoldBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialGoldSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGold
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldLight

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReadingQuizSettingsScreen(
    repository: WordbookRepository,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val isDark = LocalAppColors.current.isDark
    val currentWordbook by repository.currentWordbookFlow.collectAsState()
    val currentWbId = currentWordbook?.id.orEmpty()

    val batchPresets = remember { listOf(10, 15, 20, 30, 50, 0) }
    var proxyBatchSize by remember { mutableIntStateOf(DualTrackQuizEngine.getProxyBatchSize(context)) }
    var customBatchInput by remember {
        mutableStateOf(
            if (proxyBatchSize > 0 && proxyBatchSize !in batchPresets) proxyBatchSize.toString() else ""
        )
    }

    var timerSeconds by remember { mutableIntStateOf(DualTrackQuizEngine.getTimerSeconds(context)) }
    var autoAdvanceDelayMs by remember { mutableLongStateOf(DualTrackQuizEngine.getAutoAdvanceDelayMs(context)) }
    var noneTrapPercent by remember { mutableIntStateOf(DualTrackQuizEngine.getNoneTrapPercent(context)) }
    var autoSpeakEnabled by remember { mutableStateOf(DualTrackQuizEngine.isAutoSpeakEnabled(context)) }
    var inflectionEnabled by remember { mutableStateOf(DualTrackQuizEngine.isInflectionEnabled(context)) }
    var downgradeOnFail by remember { mutableStateOf(DualTrackQuizEngine.isDowngradeOnFail(context)) }

    var activeCheckpoint by remember(currentWbId) {
        mutableStateOf(
            if (currentWbId.isNotBlank()) DualTrackQuizEngine.getProxyCheckpoint(context, currentWbId) else null
        )
    }

    val goldBg = if (isDark) Color(0xFF282115) else EditorialGoldSoft
    val goldFg = if (isDark) WarmGoldLight else WarmGoldDark

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp)
    ) {
        EditorialSubScreenHeader(
            title = "阅读与代刷设置",
            subtitle = "分组规模 · 终检限时 · 自动发音 · 防蒙与跳转节奏",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. 阅读代刷每组词数
            EditorialCard(modifier = Modifier.padding(0.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "阅读代刷每组词数",
                                color = TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "每批先刷英译汉再刷汉译英，降低长队列疲劳；选「全部」则不分组一次刷完",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(goldBg)
                                .border(1.dp, EditorialGoldBorder, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (proxyBatchSize == 0) "全部" else "$proxyBatchSize 词/组",
                                color = goldFg,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        batchPresets.forEach { count ->
                            val selected = customBatchInput.isBlank() && proxyBatchSize == count
                            SettingsPillOption(
                                label = if (count == 0) "全部不分组" else "$count 词",
                                selected = selected,
                                onClick = {
                                    customBatchInput = ""
                                    proxyBatchSize = count
                                    DualTrackQuizEngine.setProxyBatchSize(context, count)
                                }
                            )
                        }
                    }

                    // 自定义数字输入框
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "自定义组大小",
                            color = TextSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        val customActive = customBatchInput.trim().toIntOrNull()?.let { it in 1..500 } == true
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (customActive) goldBg else CardHighlight)
                                .border(
                                    1.dp,
                                    if (customActive) WarmGold else CardBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicTextField(
                                value = customBatchInput,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(3)
                                    customBatchInput = digits
                                    val parsed = digits.toIntOrNull()
                                    if (parsed != null && parsed in 1..500) {
                                        proxyBatchSize = parsed
                                        DualTrackQuizEngine.setProxyBatchSize(context, parsed)
                                    }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                cursorBrush = SolidColor(WarmGold),
                                textStyle = TextStyle(
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    fontFeatureSettings = "tnum"
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { inner ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier.weight(1f),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (customBatchInput.isEmpty()) {
                                                Text(
                                                    text = "输入 1 ~ 500 词",
                                                    color = TextMuted,
                                                    fontSize = 12.sp
                                                )
                                            }
                                            inner()
                                        }
                                        if (customBatchInput.isNotEmpty()) {
                                            Text(
                                                text = "词/组",
                                                color = goldFg,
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
            }

            // 2. 阅读终检单题限时
            EditorialCard(modifier = Modifier.padding(0.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "阅读终检单题限时（Day 2 / Day 3）",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "超过限时未作答视为未熟，连胜清零并打回重学；默认 5 秒",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(4, 5, 6, 8, 0).forEach { sec ->
                            SettingsPillOption(
                                label = if (sec == 0) "不限时" else "${sec}秒",
                                selected = timerSeconds == sec,
                                onClick = {
                                    timerSeconds = sec
                                    DualTrackQuizEngine.setTimerSeconds(context, sec)
                                }
                            )
                        }
                    }
                }
            }

            // 3. 答对自动跳转节奏
            EditorialCard(modifier = Modifier.padding(0.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "答对后自动跳下一词",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "适用于英译汉、汉译英、阅读代刷与阅读终检；答错或点任意选项看词条会自动暂停",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            350L to "极速 0.35s",
                            650L to "标准 0.65s",
                            1200L to "舒缓 1.2s",
                            0L to "手动点下一词"
                        ).forEach { (ms, label) ->
                            SettingsPillOption(
                                label = label,
                                selected = autoAdvanceDelayMs == ms,
                                onClick = {
                                    autoAdvanceDelayMs = ms
                                    DualTrackQuizEngine.setAutoAdvanceDelayMs(context, ms)
                                }
                            )
                        }
                    }
                }
            }

            // 4. 防蒙「以上都不对」陷阱概率
            EditorialCard(modifier = Modifier.padding(0.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "防蒙「以上都不对」陷阱触发率",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "英译汉与阅读终检中故意不放正确释义的比例（永不连续两题触发）",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            0 to "关闭 0%",
                            15 to "轻度 15%",
                            25 to "标准 25%",
                            35 to "高强 35%"
                        ).forEach { (pct, label) ->
                            SettingsPillOption(
                                label = label,
                                selected = noneTrapPercent == pct,
                                onClick = {
                                    noneTrapPercent = pct
                                    DualTrackQuizEngine.setNoneTrapPercent(context, pct)
                                }
                            )
                        }
                    }
                }
            }

            // 5. 发音与终检进阶开关
            EditorialCard(modifier = Modifier.padding(0.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "发音与终检进阶开关",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )

                    SettingsSwitchRow(
                        title = "切题自动发音与预缓冲",
                        subtitle = "英译汉与终检切题立即秒播英文发音并后台预缓存后续 3 词；图书馆静音场景可关闭",
                        checked = autoSpeakEnabled,
                        onCheckedChange = {
                            autoSpeakEnabled = it
                            DualTrackQuizEngine.setAutoSpeakEnabled(context, it)
                        }
                    )

                    HorizontalDivider(thickness = 1.dp, color = CardBorder)

                    SettingsSwitchRow(
                        title = "终检词形变形挑战（-ed / -ing / -s）",
                        subtitle = "Day 2 / Day 3 阅读终检展示常见派生词形，防止只背原型死记硬背",
                        checked = inflectionEnabled,
                        onCheckedChange = {
                            inflectionEnabled = it
                            DualTrackQuizEngine.setInflectionEnabled(context, it)
                        }
                    )

                    HorizontalDivider(thickness = 1.dp, color = CardBorder)

                    SettingsSwitchRow(
                        title = "终检答错或超时降级进听写池",
                        subtitle = "默认关闭（纯 R 轨闭环打回重学）；开启后终检失误词将转入 W 听写轨强化拼写",
                        checked = downgradeOnFail,
                        onCheckedChange = {
                            downgradeOnFail = it
                            DualTrackQuizEngine.setDowngradeOnFail(context, it)
                        }
                    )
                }
            }

            // 6. 当前词书未完成的阅读代刷断点状态（若有）
            val cp = activeCheckpoint
            if (cp != null) {
                EditorialCard(modifier = Modifier.padding(0.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "当前词书阅读代刷断点",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val stageName = if (cp.stage == 2) "阶段 2（汉译英）" else "阶段 1（英译汉）"
                        val totalRemain = cp.remainingWordIds.size + cp.nextBatchesWordIds.size
                        Text(
                            text = "上次停在「${cp.titleBase}」· $stageName，本组已完成 ${cp.completedInBatch}/${cp.totalBatchCount} 词，总余 $totalRemain 词（可在阅读代刷词表页底部直接续刷）。",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        EditorialOatButton(
                            text = "清除当前词书续刷断点",
                            onClick = {
                                DualTrackQuizEngine.clearProxyCheckpoint(context, currentWbId)
                                activeCheckpoint = null
                                Toast.makeText(context, "已清除当前词书的阅读代刷续刷断点", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPillOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val bg = if (selected) {
        if (isDark) WarmGold else TextPrimary
    } else {
        CardHighlight
    }
    val fg = if (selected) {
        if (isDark) Color(0xFF141311) else CardBackground
    } else {
        TextSecondary
    }
    val borderColor = if (selected) bg else CardBorder
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(9.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = TextSecondary,
                fontSize = 11.5.sp,
                lineHeight = 16.sp
            )
        }
        EditorialGoldSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
