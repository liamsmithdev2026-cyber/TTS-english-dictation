package com.k2fsa.sherpa.onnx.dictation.ui.screens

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.engine.StudyReportExportResult
import com.k2fsa.sherpa.onnx.dictation.engine.StudyReportExporter
import com.k2fsa.sherpa.onnx.dictation.repository.CalendarDayStudyStatus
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
import java.util.Locale

private data class CalendarGridCell(
    val dateStr: String,
    val dayOfMonth: Int,
    val isCurrentMonth: Boolean,
    val isWeekend: Boolean
)

private fun recentDaysSet(days: Int): Set<String> {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val cal = Calendar.getInstance()
    val out = LinkedHashSet<String>(days)
    for (i in 0 until days) {
        out.add(sdf.format(cal.time))
        cal.add(Calendar.DAY_OF_YEAR, -1)
    }
    return out
}

private fun yearMonthForPage(
    currentYear: Int,
    currentMonth0: Int,
    page: Int,
    currentMonthPage: Int
): Pair<Int, Int> {
    val offsetMonths = page - currentMonthPage // <= 0
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, currentYear)
        set(Calendar.MONTH, currentMonth0)
        set(Calendar.DAY_OF_MONTH, 1)
        add(Calendar.MONTH, offsetMonths)
    }
    return cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
}

private fun ymKey(year: Int, month0: Int): String {
    return String.format(Locale.US, "%04d-%02d", year, month0 + 1)
}

private fun buildMonthGrid42(year: Int, month0: Int): List<CalendarGridCell> {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val firstCal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month0)
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    // 周一为第 0 列，周日为第 6 列
    val dow = firstCal.get(Calendar.DAY_OF_WEEK) // Sun=1, Mon=2, ..., Sat=7
    val leadingDays = (dow + 5) % 7
    val iter = (firstCal.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, -leadingDays)
    }

    val cells = ArrayList<CalendarGridCell>(42)
    for (i in 0 until 42) {
        val col = i % 7
        val cellMonth = iter.get(Calendar.MONTH)
        val cellYear = iter.get(Calendar.YEAR)
        cells.add(
            CalendarGridCell(
                dateStr = sdf.format(iter.time),
                dayOfMonth = iter.get(Calendar.DAY_OF_MONTH),
                isCurrentMonth = (cellYear == year && cellMonth == month0),
                isWeekend = col >= 5
            )
        )
        iter.add(Calendar.DAY_OF_YEAR, 1)
    }
    return cells
}

@Composable
fun StudyHabitPlanScreen(
    repository: WordbookRepository,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalAppColors.current.isDark

    val todayCal = remember { Calendar.getInstance() }
    val todayStr = remember { StudyTelemetryRepository.formatDateStr(todayCal.timeInMillis) }
    val currentYear = remember { todayCal.get(Calendar.YEAR) }
    val currentMonth0 = remember { todayCal.get(Calendar.MONTH) }

    val totalMonths = 36
    val currentMonthPage = totalMonths - 1
    val pagerState = rememberPagerState(initialPage = currentMonthPage, pageCount = { totalMonths })

    // 默认选中今天，支持自由点击连续/非连续多选与反选
    var selectedDates by remember { mutableStateOf(setOf(todayStr)) }
    var monthStatusCache by remember { mutableStateOf<Map<String, Map<String, CalendarDayStudyStatus>>>(emptyMap()) }

    var isGenerating by remember { mutableStateOf(true) }
    var report by remember { mutableStateOf<StudyReportExportResult?>(null) }
    var previewExpanded by remember { mutableStateOf(false) }

    val selectBlue = if (isDark) Color(0xFF3B82F6) else Color(0xFF2B7CFF)
    val weekendBlue = if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    val missRed = if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)
    val missRedSoft = if (isDark) Color(0x22EF4444) else Color(0x14DC2626)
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

    // 按需缓存当前可见月（以及相邻前一个月）的真实学习状态
    suspend fun ensureMonthLoaded(year: Int, month0: Int) {
        val key = ymKey(year, month0)
        if (monthStatusCache.containsKey(key)) return
        val firstCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month0)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val lastDay = firstCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val firstStr = String.format(Locale.US, "%04d-%02d-01", year, month0 + 1)
        val lastStr = String.format(Locale.US, "%04d-%02d-%02d", year, month0 + 1, lastDay)
        val loaded = StudyTelemetryRepository.queryCalendarMonthStatus(context, firstStr, lastStr)
        monthStatusCache = monthStatusCache + (key to loaded)
    }

    LaunchedEffect(pagerState.currentPage) {
        val (y, m0) = yearMonthForPage(currentYear, currentMonth0, pagerState.currentPage, currentMonthPage)
        ensureMonthLoaded(y, m0)
        if (pagerState.currentPage > 0) {
            val (py, pm0) = yearMonthForPage(currentYear, currentMonth0, pagerState.currentPage - 1, currentMonthPage)
            ensureMonthLoaded(py, pm0)
        }
    }

    LaunchedEffect(selectedDates) {
        if (selectedDates.isNotEmpty()) {
            isGenerating = true
            val generated = StudyReportExporter.generateReport(
                context = context,
                repository = repository,
                selectedDates = selectedDates
            )
            report = generated
            isGenerating = false
        }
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
            // 卡片 1：左右滑动月历多选器（蓝块已选 / 红字未学 / 绿副标已学）
            StudyHabitCalendarCard(
                pagerState = pagerState,
                currentYear = currentYear,
                currentMonth0 = currentMonth0,
                currentMonthPage = currentMonthPage,
                totalMonths = totalMonths,
                todayStr = todayStr,
                selectedDates = selectedDates,
                monthStatusCache = monthStatusCache,
                selectBlue = selectBlue,
                weekendBlue = weekendBlue,
                missRed = missRed,
                missRedSoft = missRedSoft,
                emeraldFg = emeraldFg,
                goldBg = goldBg,
                goldFg = goldFg,
                onToggleDate = { dateStr ->
                    selectedDates = if (dateStr in selectedDates) {
                        if (selectedDates.size > 1) selectedDates - dateStr else selectedDates
                    } else {
                        selectedDates + dateStr
                    }
                },
                onSelectToday = {
                    selectedDates = setOf(todayStr)
                    scope.launch { pagerState.animateScrollToPage(currentMonthPage) }
                },
                onSelectRecent7 = {
                    selectedDates = recentDaysSet(7)
                    scope.launch { pagerState.animateScrollToPage(currentMonthPage) }
                },
                onStepMonth = { delta ->
                    val target = (pagerState.currentPage + delta).coerceIn(0, totalMonths - 1)
                    scope.launch { pagerState.animateScrollToPage(target) }
                }
            )

            // 卡片 2：周期客观概览（2×3，活跃与连学严格同源同窗口）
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
                                label = "活跃 / 连学",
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
        }
    }
}

@Composable
private fun StudyHabitCalendarCard(
    pagerState: androidx.compose.foundation.pager.PagerState,
    currentYear: Int,
    currentMonth0: Int,
    currentMonthPage: Int,
    totalMonths: Int,
    todayStr: String,
    selectedDates: Set<String>,
    monthStatusCache: Map<String, Map<String, CalendarDayStudyStatus>>,
    selectBlue: Color,
    weekendBlue: Color,
    missRed: Color,
    missRedSoft: Color,
    emeraldFg: Color,
    goldBg: Color,
    goldFg: Color,
    onToggleDate: (String) -> Unit,
    onSelectToday: () -> Unit,
    onSelectRecent7: () -> Unit,
    onStepMonth: (Int) -> Unit
) {
    val (displayYear, displayMonth0) = yearMonthForPage(
        currentYear, currentMonth0, pagerState.currentPage, currentMonthPage
    )
    val recent7 = remember(todayStr) { recentDaysSet(7) }
    val isRecent7Selected = selectedDates == recent7
    val isOnlyTodaySelected = selectedDates.size == 1 && todayStr in selectedDates

    EditorialCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. 顶部月份标题 + 左右翻月箭头 + 快捷胶囊
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(enabled = pagerState.currentPage > 0) { onStepMonth(-1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronLeft,
                            contentDescription = "上个月",
                            tint = if (pagerState.currentPage > 0) TextPrimary else TextMuted.copy(alpha = 0.35f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "${displayMonth0 + 1}月",
                            color = TextPrimary,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${displayYear}年",
                            color = TextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(enabled = pagerState.currentPage < totalMonths - 1) { onStepMonth(1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "下个月",
                            tint = if (pagerState.currentPage < totalMonths - 1) TextPrimary else TextMuted.copy(alpha = 0.35f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuickCalendarPill(
                        label = "近7日",
                        selected = isRecent7Selected,
                        selectedBg = goldBg,
                        selectedFg = goldFg,
                        onClick = onSelectRecent7
                    )
                    QuickCalendarPill(
                        label = "今日",
                        selected = isOnlyTodaySelected,
                        selectedBg = selectBlue.copy(alpha = 0.14f),
                        selectedFg = selectBlue,
                        onClick = onSelectToday
                    )
                }
            }

            // 2. 已选天数与极简图例微行
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "已选 ${selectedDates.size} 天",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (selectedDates.size > 1) {
                        Text(
                            text = "只看今日",
                            color = selectBlue,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { onSelectToday() }
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CalendarLegendDot(color = selectBlue, label = "已选")
                    CalendarLegendDot(color = emeraldFg, label = "已学")
                    CalendarLegendDot(color = missRed, label = "未学")
                }
            }

            // 3. 固定星期表头（周一居首，周末柔和蓝）
            val weekLabels = listOf("一", "二", "三", "四", "五", "六", "日")
            Row(modifier = Modifier.fillMaxWidth()) {
                weekLabels.forEachIndexed { idx, label ->
                    Text(
                        text = label,
                        color = if (idx >= 5) weekendBlue else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 4. 左右滑动月历网格（固定 6 行 × 7 列，防高度跳动）
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth()
            ) { page ->
                val (y, m0) = yearMonthForPage(currentYear, currentMonth0, page, currentMonthPage)
                val gridCells = remember(y, m0) { buildMonthGrid42(y, m0) }
                val monthStatusMap = monthStatusCache[ymKey(y, m0)].orEmpty()

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (rowIdx in 0 until 6) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            for (colIdx in 0 until 7) {
                                val cell = gridCells[rowIdx * 7 + colIdx]
                                val isFuture = cell.dateStr > todayStr
                                val isToday = cell.dateStr == todayStr
                                val isSelected = cell.isCurrentMonth && !isFuture && (cell.dateStr in selectedDates)
                                val status = monthStatusMap[cell.dateStr]
                                val hasStudy = status?.hasStudy == true

                                CalendarDayCell(
                                    cell = cell,
                                    isFuture = isFuture,
                                    isToday = isToday,
                                    isSelected = isSelected,
                                    hasStudy = hasStudy,
                                    durationMinutes = status?.durationMinutes ?: 0,
                                    selectBlue = selectBlue,
                                    weekendBlue = weekendBlue,
                                    missRed = missRed,
                                    missRedSoft = missRedSoft,
                                    emeraldFg = emeraldFg,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (cell.isCurrentMonth && !isFuture) {
                                            onToggleDate(cell.dateStr)
                                        }
                                    }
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
private fun CalendarDayCell(
    cell: CalendarGridCell,
    isFuture: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    hasStudy: Boolean,
    durationMinutes: Int,
    selectBlue: Color,
    weekendBlue: Color,
    missRed: Color,
    missRedSoft: Color,
    emeraldFg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val enabled = cell.isCurrentMonth && !isFuture

    val bgColor = when {
        !cell.isCurrentMonth || isFuture -> Color.Transparent
        isSelected -> selectBlue
        !hasStudy -> missRedSoft
        else -> Color.Transparent
    }
    val borderMod = if (enabled && !isSelected && isToday) {
        Modifier.border(1.2.dp, selectBlue, shape)
    } else {
        Modifier
    }
    val dayTextColor = when {
        !cell.isCurrentMonth -> TextMuted
        isFuture -> TextMuted
        isSelected -> Color.White
        !hasStudy -> missRed
        cell.isWeekend -> weekendBlue
        else -> TextPrimary
    }
    val subText = when {
        !enabled -> ""
        hasStudy -> "${durationMinutes.coerceAtLeast(1)}分"
        else -> "未学"
    }
    val subColor = when {
        isSelected -> Color.White.copy(alpha = 0.92f)
        !hasStudy -> missRed.copy(alpha = 0.85f)
        else -> emeraldFg
    }

    Column(
        modifier = modifier
            .height(52.dp)
            .alpha(if (!cell.isCurrentMonth) 0.28f else if (isFuture) 0.42f else 1f)
            .clip(shape)
            .background(bgColor)
            .then(borderMod)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = cell.dayOfMonth.toString(),
            color = dayTextColor,
            fontSize = 16.5.sp,
            fontWeight = if (isSelected || !hasStudy || isToday) FontWeight.Bold else FontWeight.Medium,
            lineHeight = 19.sp
        )
        if (subText.isNotEmpty()) {
            Text(
                text = subText,
                color = subColor,
                fontSize = 9.5.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                lineHeight = 12.sp
            )
        }
    }
}

@Composable
private fun QuickCalendarPill(
    label: String,
    selected: Boolean,
    selectedBg: Color,
    selectedFg: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) selectedBg else CardHighlight)
            .border(
                1.dp,
                if (selected) EditorialGoldBorder.copy(alpha = 0.6f) else CardBorder,
                RoundedCornerShape(9.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (selected) selectedFg else TextSecondary,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun CalendarLegendDot(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            color = TextMuted,
            fontSize = 10.5.sp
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
