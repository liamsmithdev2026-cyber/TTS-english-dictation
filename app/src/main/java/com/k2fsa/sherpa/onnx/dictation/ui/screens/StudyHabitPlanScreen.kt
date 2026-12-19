package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.engine.StudyReportExportResult
import com.k2fsa.sherpa.onnx.dictation.engine.StudyReportExporter
import com.k2fsa.sherpa.onnx.dictation.repository.StudyTelemetryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialCard
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialOatButton
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialObsidianButton
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSubScreenHeader
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialEmerald
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialEmeraldBright
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialEmeraldSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialGoldBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialGoldSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGold
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldLight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun dateDaysAgoStr(daysAgo: Int): String {
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
}

private fun parseDateToCal(dateStr: String): Calendar {
    val cal = Calendar.getInstance()
    runCatching {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateStr)
        if (parsed != null) cal.time = parsed
    }
    return cal
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyHabitPlanScreen(
    repository: WordbookRepository,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalAppColors.current.isDark

    val presets = remember {
        listOf(
            1 to "今日",
            3 to "近 3 日",
            7 to "近 7 日",
            14 to "近 14 日",
            30 to "近 30 日"
        )
    }

    var selectedPresetDays by remember { mutableIntStateOf(7) }
    var startDateStr by remember { mutableStateOf(dateDaysAgoStr(6)) }
    var endDateStr by remember { mutableStateOf(dateDaysAgoStr(0)) }

    var isGenerating by remember { mutableStateOf(true) }
    var report by remember { mutableStateOf<StudyReportExportResult?>(null) }
    var previewExpanded by remember { mutableStateOf(false) }
    var calibNote by remember { mutableStateOf("-") }
    var hasCompletedSession by remember { mutableStateOf(false) }

    val goldBg = if (isDark) Color(0xFF282115) else EditorialGoldSoft
    val goldFg = if (isDark) WarmGoldLight else WarmGoldDark
    val emeraldBg = if (isDark) Color(0xFF14241C) else EditorialEmeraldSoft
    val emeraldFg = if (isDark) EditorialEmeraldBright else EditorialEmerald

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val currentReport = report ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val savedOk = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = currentReport.content.replace("\r\n", "\n").toByteArray(StandardCharsets.UTF_8)
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        os.write(bytes)
                        os.flush()
                    } ?: error("无法打开输出流")
                    true
                }.getOrDefault(false)
            }
            Toast.makeText(
                context,
                if (savedOk) "已导出 ${currentReport.fileName}" else "导出失败，请重试",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    suspend fun refreshReport() {
        isGenerating = true
        val generated = StudyReportExporter.generateReport(
            context = context,
            repository = repository,
            startDateStr = startDateStr,
            endDateStr = endDateStr
        )
        calibNote = StudyTelemetryRepository.getLatestSessionCalibNote(context)
        hasCompletedSession = generated.sessionCount > 0 ||
            StudyTelemetryRepository.querySessionsInRange(context, "2020-01-01", "2099-12-31").isNotEmpty()
        report = generated
        isGenerating = false
    }

    LaunchedEffect(startDateStr, endDateStr) {
        refreshReport()
    }

    fun openDatePicker(initialDate: String, onPicked: (String) -> Unit) {
        val cal = parseDateToCal(initialDate)
        DatePickerDialog(
            context,
            { _, y, m, d ->
                val formatted = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                onPicked(formatted)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp)
    ) {
        EditorialSubScreenHeader(
            title = "学习习惯与计划",
            subtitle = "客观行为反馈 · 多日学习日志复制与 TXT 导出",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 卡片 1：统计周期选择
            EditorialCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "统计周期",
                        color = TextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presets.forEach { (days, label) ->
                            val selected = selectedPresetDays == days
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) goldBg else CardHighlight)
                                    .border(
                                        1.dp,
                                        if (selected) EditorialGoldBorder else CardBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        selectedPresetDays = days
                                        startDateStr = dateDaysAgoStr(days - 1)
                                        endDateStr = dateDaysAgoStr(0)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) goldFg else TextSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DateRangeChip(
                            label = "起始日期",
                            dateStr = startDateStr,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                openDatePicker(startDateStr) { picked ->
                                    selectedPresetDays = 0
                                    startDateStr = picked
                                    if (startDateStr > endDateStr) endDateStr = startDateStr
                                }
                            }
                        )
                        Text(text = "~", color = TextMuted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        DateRangeChip(
                            label = "结束日期",
                            dateStr = endDateStr,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                openDatePicker(endDateStr) { picked ->
                                    selectedPresetDays = 0
                                    endDateStr = picked
                                    if (endDateStr < startDateStr) startDateStr = endDateStr
                                }
                            }
                        )
                    }
                }
            }

            // 卡片 2：周期客观概览 (2×3)
            EditorialCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "周期客观概览",
                        color = TextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    )

                    val r = report
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HabitMetricCell(
                                label = "活跃 / 连续",
                                value = if (r != null) "${r.activeDays} / ${r.streakDays}天" else "-",
                                modifier = Modifier.weight(1f)
                            )
                            HabitMetricCell(
                                label = "总学习时长",
                                value = if (r != null) "${r.totalMinutes} min" else "-",
                                modifier = Modifier.weight(1f)
                            )
                            HabitMetricCell(
                                label = "W / R 组数",
                                value = if (r != null) "${r.wSessions} / ${r.rSessions}" else "-",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HabitMetricCell(
                                label = "W 终检通过率",
                                value = r?.wFinalPassRateText ?: "-",
                                modifier = Modifier.weight(1f)
                            )
                            HabitMetricCell(
                                label = "R 闭环通过率",
                                value = r?.rCyclePassRateText ?: "-",
                                modifier = Modifier.weight(1f)
                            )
                            HabitMetricCell(
                                label = "当前积压 W/R",
                                value = if (r != null) "${r.pendingW} / ${r.pendingR}" else "-",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 卡片 3：导出与复制反馈报告（v2.0 竖线规范）
            EditorialCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "导出与复制反馈报告",
                            color = TextPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val r = report
                        if (r != null) {
                            val badgeOk = r.formatValidationPassed
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (badgeOk) emeraldBg else Color(0x22DC2626))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (badgeOk) {
                                        "v2.0 校验通过 · ${r.sessionCount}组/${r.errorLogCount}错"
                                    } else {
                                        "校验异常 (${r.validationErrors.size})"
                                    },
                                    color = if (badgeOk) emeraldFg else Color(0xFFDC2626),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Text(
                        text = "UTF-8 无 BOM · 标准竖线分隔 6 大区块（可直接发给 AI 分析最佳单组词数与路径效率）",
                        color = TextMuted,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        EditorialObsidianButton(
                            text = if (isGenerating) "生成中..." else "一键复制 TXT",
                            enabled = !isGenerating && report != null,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val r = report ?: return@EditorialObsidianButton
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("study_report_v2", r.content))
                                Toast.makeText(
                                    context,
                                    "已复制学习日志报告（可直接粘贴给 AI 分析）",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                        EditorialOatButton(
                            text = "保存 .txt 文件",
                            enabled = !isGenerating && report != null,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val r = report ?: return@EditorialOatButton
                                saveFileLauncher.launch(r.fileName)
                            }
                        )
                    }

                    if (report != null && !report!!.formatValidationPassed) {
                        Text(
                            text = report!!.validationErrors.take(3).joinToString("\n"),
                            color = Color(0xFFDC2626),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CardHighlight)
                            .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                            .clickable { previewExpanded = !previewExpanded }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "预览导出文本（${report?.fileName ?: "生成中"}）",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (previewExpanded) "收起" else "展开",
                                color = if (isDark) WarmGold else WarmGoldDark,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    AnimatedVisibility(visible = previewExpanded && report != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isDark) Color(0xFF141311) else Color(0xFFF4F1EA))
                                .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Text(
                                text = report?.content.orEmpty(),
                                color = TextPrimary,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            // 卡片 4：最近一组可选状态校准（零强制，默认不填）
            EditorialCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "最近一组状态校准（可选）",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (calibNote != "-" && calibNote.isNotBlank()) {
                            Text(
                                text = "当前：$calibNote",
                                color = goldFg,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Text(
                        text = "纯可选校准，仅附加到最近一组指纹包 ;calib=...，不点选完全不影响客观导出。",
                        color = TextMuted,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )

                    val tags = remember { listOf("专注", "急躁", "困倦", "走神", "焦虑", "清除") }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        tags.forEach { tag ->
                            val isClear = tag == "清除"
                            val selected = !isClear && calibNote == tag
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (selected) goldBg else CardHighlight)
                                    .border(
                                        1.dp,
                                        if (selected) EditorialGoldBorder else CardBorder,
                                        RoundedCornerShape(9.dp)
                                    )
                                    .clickable(enabled = hasCompletedSession) {
                                        val nextVal = if (isClear || selected) "-" else tag
                                        scope.launch {
                                            val ok = StudyTelemetryRepository.updateLatestSessionCalibNote(context, nextVal)
                                            if (ok) {
                                                calibNote = nextVal
                                                refreshReport()
                                                Toast.makeText(
                                                    context,
                                                    if (nextVal == "-") "已清除最近一组状态校准" else "已标记最近一组为「$nextVal」",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = tag,
                                    color = when {
                                        !hasCompletedSession -> TextMuted
                                        selected -> goldFg
                                        else -> TextSecondary
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DateRangeChip(
    label: String,
    dateStr: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(CardHighlight)
            .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(text = label, color = TextMuted, fontSize = 10.sp)
        Text(
            text = dateStr,
            color = TextPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1
        )
    }
}

@Composable
private fun HabitMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(CardHighlight)
            .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            color = TextMuted,
            fontSize = 10.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            color = TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
