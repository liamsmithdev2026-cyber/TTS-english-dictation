package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.R
import com.k2fsa.sherpa.onnx.dictation.engine.MasteryTier
import com.k2fsa.sherpa.onnx.dictation.engine.QuantifiedForecastReport
import com.k2fsa.sherpa.onnx.dictation.engine.QuantifiedMasteryEngine
import com.k2fsa.sherpa.onnx.dictation.engine.WordQuantifiedMetrics
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLog
import com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLogRepository
import com.k2fsa.sherpa.onnx.dictation.repository.MasteredVocabularyStats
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 我的数据全屏【概览】详情页
 * 100% 由本地 SQLite daily_study_logs 与词书真实掌握度算法驱动
 * - 卡片一：【单词输入量】双折线图 (支持“最近一周 7 天”与“按月查看 30 天”真实动态切换)
 * - 卡片二：【学习时长】折线图 (真实秒数汇总 + 今日醒目发光橙色圆点)
 * - 卡片三：【🧠 科学量化遗忘曲线与记忆诊断看板】(全词库真实综合留存 / 高危未记住 / 已达标 3 条真实曲线)
 * - 卡片四：【🎯 量化记忆达标检测榜（看我是不是真的记住了）】(可点击展开抽检列表 + 一键发起攻坚听写)
 */
@Composable
fun DataOverviewScreen(
    repository: WordbookRepository,
    onBack: () -> Unit,
    onStartDictation: (DictationConfig, List<WordItem>, String) -> Unit
) {
    val context = LocalContext.current
    BackHandler { onBack() }

    val wordbooks by repository.wordbooksFlow.collectAsState()
    val currentWordbook = wordbooks.find { it.isCurrent } ?: wordbooks.firstOrNull()

    var activeWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var masteredVocabStats by remember { mutableStateOf(MasteredVocabularyStats()) }
    var refreshKey by remember { mutableIntStateOf(0) }

    val liveDashboardStats by DailyStudyLogRepository.dailyStatsFlow.collectAsState()

    // 真实 SQLite 每日打卡流水数据 (7天 vs 30天)
    var weekLogs by remember { mutableStateOf<List<DailyStudyLog>>(emptyList()) }
    var monthLogs by remember { mutableStateOf<List<DailyStudyLog>>(emptyList()) }

    LaunchedEffect(currentWordbook?.id, refreshKey, liveDashboardStats.todayDurationMinutes) {
        if (currentWordbook != null) {
            runCatching {
                activeWords = repository.getWords(currentWordbook.id)
            }.onFailure {
                activeWords = emptyList()
            }
        } else {
            activeWords = emptyList()
        }

        masteredVocabStats = runCatching { repository.getMasteredVocabularyStats() }
            .getOrDefault(MasteredVocabularyStats())

        // 从 SQLite 真实查询最近 7 天与 30 天日志
        weekLogs = DailyStudyLogRepository.getRecentDaysLogs(context, 7)
        monthLogs = DailyStudyLogRepository.getRecentDaysLogs(context, 30)
    }

    // 科学量化记忆诊断预测报告 (由真实单词掌握度公式驱动)
    val forecastReport = remember(activeWords, refreshKey) {
        QuantifiedMasteryEngine.generateForecastReport(activeWords)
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
            OverviewTopBar(
                onBack = onBack,
                onRefresh = {
                    refreshKey++
                    Toast.makeText(context, "数据已同步自本地数据库", Toast.LENGTH_SHORT).show()
                }
            )

            // 滚动图表主体
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 卡片零：🏆 我的词汇量看板（已标熟总词汇量、已标熟单词数、已标熟短语数）
                item {
                    MasteredVocabularySummaryCard(stats = masteredVocabStats)
                }

                // 卡片一：📊 单词输入量折线图 (周/月真实动态切换)
                item {
                    WordInputLineChartCard(
                        weekLogs = weekLogs,
                        monthLogs = monthLogs
                    )
                }

                // 卡片二：⏱️ 学习时长折线图 (周/月真实动态切换)
                item {
                    StudyDurationLineChartCard(
                        weekLogs = weekLogs,
                        monthLogs = monthLogs
                    )
                }

                // 卡片三：🧠 科学量化遗忘曲线与记忆诊断看板
                item {
                    val onRescue = {
                        if (forecastReport.dangerWords.isNotEmpty()) {
                            val targetWords = if (forecastReport.dangerWords.size > 25) {
                                forecastReport.dangerWords
                                    .sortedWith(
                                        compareByDescending<WordQuantifiedMetrics> { it.wordItem.lastErrorTime }
                                            .thenBy { it.masteryScore }
                                    )
                                    .take(20)
                                    .map { it.wordItem }
                            } else {
                                forecastReport.dangerWords.map { it.wordItem }
                            }
                            val title = if (forecastReport.dangerWords.size > 25) {
                                "抢救重灾区·急需20词"
                            } else {
                                "攻坚未记住的高频错词"
                            }
                            onStartDictation(
                                DictationConfig(autoPlayNext = true),
                                targetWords,
                                title
                            )
                        }
                    }

                    QuantifiedEbbinghausForecastCard(
                        report = forecastReport,
                        onRescueDangerWords = onRescue
                    )
                }

                // 卡片四：🎯 量化记忆达标检测榜（看我是不是真的记住了）
                item {
                    val onReviewDanger = {
                        if (forecastReport.dangerWords.isNotEmpty()) {
                            val targetWords = if (forecastReport.dangerWords.size > 25) {
                                forecastReport.dangerWords
                                    .sortedWith(
                                        compareByDescending<WordQuantifiedMetrics> { it.wordItem.lastErrorTime }
                                            .thenBy { it.masteryScore }
                                    )
                                    .take(20)
                                    .map { it.wordItem }
                            } else {
                                forecastReport.dangerWords.map { it.wordItem }
                            }
                            val title = if (forecastReport.dangerWords.size > 25) {
                                "抢救重灾区·急需20词"
                            } else {
                                "攻坚未记住的高频错词"
                            }
                            onStartDictation(
                                DictationConfig(autoPlayNext = true),
                                targetWords,
                                title
                            )
                        }
                    }

                    QuantifiedMasteryInspectionCard(
                        report = forecastReport,
                        onStartReviewDangerWords = onReviewDanger
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(36.dp))
                }
            }
        }
    }
}

/**
 * 顶部导航栏
 */
@Composable
private fun OverviewTopBar(
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(CardBackground)
                .border(1.dp, CardBorder, CircleShape)
                .clickable { onBack() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_arrow_back),
                contentDescription = "返回",
                tint = TextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }

        Text(
            text = "概览",
            color = TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(CardBackground)
                .border(1.dp, CardBorder, CircleShape)
                .clickable { onRefresh() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_reset_sync),
                contentDescription = "刷新",
                tint = AccentOrange,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * 卡片零：🏆 我的词汇量总览（全库去重统计：已标熟总词汇量、已标熟单词数、已标熟短语数）
 */
@Composable
private fun MasteredVocabularySummaryCard(
    stats: MasteredVocabularyStats
) {
    val isDark = LocalAppColors.current.isDark
    val goldColor = if (isDark) Color(0xFFF5A623) else Color(0xFFB4833E)
    val wordAccent = if (isDark) Color(0xFF34D399) else Color(0xFF059669)
    val phraseAccent = if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(CardBorder))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "🏆", fontSize = 18.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "我的词汇量",
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(goldColor.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "全库永久去重",
                        color = goldColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 顶部核心大数字：已标熟总词汇量
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardHighlight)
                    .border(1.dp, goldColor.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "已标熟总词汇量",
                        color = TextSecondary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "单词 + 短语真实掌握总数",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${stats.totalMasteredCount}",
                        color = goldColor,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "词",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 下方双列分项：已标熟单词 vs 已标熟短语
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CardHighlight)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "已标熟单词",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${stats.masteredWordCount}",
                            color = wordAccent,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "个",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CardHighlight)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "已标熟短语",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${stats.masteredPhraseCount}",
                            color = phraseAccent,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "条",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                }
            }

            if (stats.historicalMasteredCount > 0 || stats.inFinalCheckCount > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                val detailParts = buildList {
                    add("在学词书已标熟 ${stats.activeBookMasteredCount}")
                    if (stats.historicalMasteredCount > 0) {
                        add("历史已删词书/DB沉淀 ${stats.historicalMasteredCount}")
                    }
                    if (stats.inFinalCheckCount > 0) {
                        add("熟词终检待检 ${stats.inFinalCheckCount}")
                    }
                }
                Text(
                    text = detailParts.joinToString(" · "),
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
        }
    }
}

/**
 * 卡片一：📊 单词输入量折线图 (支持“最近一周 7 天”与“按月查看 30 天”真实动态切换)
 */
@Composable
private fun WordInputLineChartCard(
    weekLogs: List<DailyStudyLog>,
    monthLogs: List<DailyStudyLog>
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0: 最近一周, 1: 按月查看

    val activeLogs = if (selectedTab == 0) weekLogs else monthLogs
    val isMonthly = (selectedTab == 1)

    val todayLog = activeLogs.lastOrNull()
    val todayLearn = todayLog?.learnedCount ?: 0
    val todayReview = todayLog?.reviewedCount ?: 0

    val monthLearnTotal = activeLogs.sumOf { it.learnedCount }
    val monthReviewTotal = activeLogs.sumOf { it.reviewedCount }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(CardBorder))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // 标题行
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_chart_bar),
                    contentDescription = null,
                    tint = AccentOrange,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "单词输入量",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Tab 切换 + 右上角图例
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { selectedTab = 0 }
                    ) {
                        Text(
                            text = "最近一周",
                            color = if (selectedTab == 0) TextPrimary else TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        if (selectedTab == 0) {
                            Box(
                                modifier = Modifier
                                    .width(28.dp)
                                    .height(2.5.dp)
                                    .background(AccentOrange, RoundedCornerShape(2.dp))
                            )
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { selectedTab = 1 }
                    ) {
                        Text(
                            text = "按月查看",
                            color = if (selectedTab == 1) TextPrimary else TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        if (selectedTab == 1) {
                            Box(
                                modifier = Modifier
                                    .width(28.dp)
                                    .height(2.5.dp)
                                    .background(AccentOrange, RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }

                // 右侧图例
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(AccentOrange))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "学习", color = TextSecondary, fontSize = 12.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF9B51E0)))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "复习", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Canvas 绘制真实动态双折线图
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (size.width <= 10f || size.height <= 10f) return@Canvas

                    runCatching {
                        val w = size.width
                        val h = size.height
                        val topY = 22.dp.toPx()
                        val bottomY = (h - 24.dp.toPx()).coerceAtLeast(topY + 10f)
                        val chartHeight = (bottomY - topY).coerceAtLeast(10f)

                        val safeStats = if (activeLogs.isEmpty()) {
                            listOf(DailyStudyLog(DailyStudyLogRepository.getTodayDate(), 0, 0, 0))
                        } else activeLogs

                        val count = safeStats.size.coerceAtLeast(1)
                        val maxRaw = safeStats.maxOfOrNull { maxOf(it.learnedCount, it.reviewedCount) } ?: 0
                        val maxVal = maxRaw.coerceAtLeast(10).toFloat() * 1.25f

                        val colWidth = w / count

                        // 1. 垂直细网格线
                        for (i in 0 until count) {
                            if (!isMonthly || (i % 5 == 0 || i == count - 1)) {
                                val cx = (colWidth * i + colWidth / 2f).coerceIn(0f, w)
                                drawLine(
                                    color = Color(0xFF2C3048).copy(alpha = 0.5f),
                                    start = Offset(cx, (topY - 8.dp.toPx()).coerceAtLeast(0f)),
                                    end = Offset(cx, bottomY),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }
                        }

                        // 2. 计算各点的安全坐标
                        val learnCoords = mutableListOf<Offset>()
                        val reviewCoords = mutableListOf<Offset>()

                        safeStats.forEachIndexed { i, item ->
                            val cx = (colWidth * i + colWidth / 2f).coerceIn(0f, w)
                            val lyRaw = bottomY - (item.learnedCount.toFloat() / maxVal * chartHeight)
                            val ryRaw = bottomY - (item.reviewedCount.toFloat() / maxVal * chartHeight)
                            val ly = if (lyRaw.isNaN() || lyRaw.isInfinite()) bottomY else lyRaw.coerceIn(topY, bottomY)
                            val ry = if (ryRaw.isNaN() || ryRaw.isInfinite()) bottomY else ryRaw.coerceIn(topY, bottomY)
                            learnCoords.add(Offset(cx, ly))
                            reviewCoords.add(Offset(cx, ry))
                        }

                        // 3. 绘制平滑复习折线 (亮紫 #9B51E0)
                        if (reviewCoords.size >= 2) {
                            val reviewPath = Path()
                            reviewPath.moveTo(reviewCoords.first().x, reviewCoords.first().y)
                            for (i in 0 until reviewCoords.size - 1) {
                                val p0 = reviewCoords[i]
                                val p1 = reviewCoords[i + 1]
                                val midX = (p0.x + p1.x) / 2f
                                reviewPath.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                            }
                            drawPath(
                                path = reviewPath,
                                color = Color(0xFF9B51E0),
                                style = Stroke(width = if (isMonthly) 1.5.dp.toPx() else 2.dp.toPx())
                            )
                        }

                        // 4. 绘制平滑学习折线 (琥珀橙 #F5A623)
                        if (learnCoords.size >= 2) {
                            val learnPath = Path()
                            learnPath.moveTo(learnCoords.first().x, learnCoords.first().y)
                            for (i in 0 until learnCoords.size - 1) {
                                val p0 = learnCoords[i]
                                val p1 = learnCoords[i + 1]
                                val midX = (p0.x + p1.x) / 2f
                                learnPath.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                            }
                            drawPath(
                                path = learnPath,
                                color = AccentOrange,
                                style = Stroke(width = if (isMonthly) 1.5.dp.toPx() else 2.dp.toPx())
                            )
                        }

                        // 5. 绘制数据节点圆点与具体数值标注
                        val learnPaintNormal = Paint().apply {
                            isAntiAlias = true
                            color = 0xFF9EA4C1.toInt()
                            textSize = 10.dp.toPx()
                            textAlign = Paint.Align.CENTER
                        }
                        val learnPaintToday = Paint().apply {
                            isAntiAlias = true
                            color = 0xFFF5A623.toInt()
                            textSize = 10.dp.toPx()
                            textAlign = Paint.Align.CENTER
                            typeface = Typeface.DEFAULT_BOLD
                        }
                        val reviewPaint = Paint().apply {
                            isAntiAlias = true
                            color = 0xFF9B51E0.toInt()
                            textSize = 9.dp.toPx()
                            textAlign = Paint.Align.CENTER
                        }
                        val datePaintNormal = Paint().apply {
                            isAntiAlias = true
                            color = 0xFF6D7392.toInt()
                            textSize = if (isMonthly) 9.5.dp.toPx() else 11.dp.toPx()
                            textAlign = Paint.Align.CENTER
                        }
                        val datePaintToday = Paint().apply {
                            isAntiAlias = true
                            color = 0xFFF5A623.toInt()
                            textSize = if (isMonthly) 9.5.dp.toPx() else 11.dp.toPx()
                            textAlign = Paint.Align.CENTER
                            typeface = Typeface.DEFAULT_BOLD
                        }

                        val pointRadius = if (isMonthly) 2.2.dp.toPx() else 3.5.dp.toPx()

                        safeStats.forEachIndexed { i, item ->
                            val isLastToday = (i == count - 1)
                            val pLearn = learnCoords.getOrElse(i) { Offset(0f, bottomY) }
                            val pReview = reviewCoords.getOrElse(i) { Offset(0f, bottomY) }

                            // 复习数据圆点
                            drawCircle(color = Color(0xFF9B51E0), radius = pointRadius, center = pReview)
                            if (!isMonthly) {
                                drawCircle(color = Color.White, radius = 1.2.dp.toPx(), center = pReview)
                            }

                            // 学习数据圆点
                            drawCircle(color = AccentOrange, radius = pointRadius, center = pLearn)
                            if (!isMonthly) {
                                drawCircle(color = Color.White, radius = 1.2.dp.toPx(), center = pLearn)
                            }

                            // 数值标注 (按月模式仅抽样显示非零数值以防拥挤)
                            val shouldShowNumber = !isMonthly || isLastToday || (item.learnedCount > 0 && i % 3 == 0)
                            if (shouldShowNumber) {
                                val learnY = (pLearn.y - 6.dp.toPx()).coerceIn(12.dp.toPx(), bottomY)
                                drawContext.canvas.nativeCanvas.drawText(
                                    item.learnedCount.toString(),
                                    pLearn.x,
                                    learnY,
                                    if (isLastToday) learnPaintToday else learnPaintNormal
                                )

                                if (item.reviewedCount > 0 && Math.abs(pLearn.y - pReview.y) > 12.dp.toPx()) {
                                    val reviewY = (pReview.y - 6.dp.toPx()).coerceIn(12.dp.toPx(), bottomY)
                                    drawContext.canvas.nativeCanvas.drawText(
                                        item.reviewedCount.toString(),
                                        pReview.x,
                                        reviewY,
                                        reviewPaint
                                    )
                                }
                            }

                            // X 轴日期文字标签
                            val shouldShowDate = !isMonthly || (i % 5 == 0 || isLastToday)
                            if (shouldShowDate) {
                                val labelText = if (isLastToday) "今日" else {
                                    try {
                                        val parts = item.dateStr.split("-")
                                        if (parts.size >= 3) "${parts[1]}-${parts[2]}" else item.dateStr
                                    } catch (_: Exception) {
                                        item.dateStr
                                    }
                                }
                                val dateY = (h - 4.dp.toPx()).coerceAtLeast(bottomY + 12.dp.toPx())
                                drawContext.canvas.nativeCanvas.drawText(
                                    labelText,
                                    pLearn.x,
                                    dateY,
                                    if (isLastToday) datePaintToday else datePaintNormal
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 底部汇总栏 (周模式 vs 月模式)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardHighlight, RoundedCornerShape(12.dp))
                    .padding(vertical = 12.dp, horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = if (isMonthly) "本月累计学习" else "当日学习", color = TextSecondary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${if (isMonthly) monthLearnTotal else todayLearn} 词",
                        color = AccentOrange,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(modifier = Modifier.width(1.dp).height(32.dp).background(CardBorder))

                Column {
                    Text(text = if (isMonthly) "本月累计复习" else "当日复习", color = TextSecondary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${if (isMonthly) monthReviewTotal else todayReview} 词",
                        color = Color(0xFF9B51E0),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * 卡片二：⏱️ 学习时长折线图 (周/月真实动态切换)
 */
@Composable
private fun StudyDurationLineChartCard(
    weekLogs: List<DailyStudyLog>,
    monthLogs: List<DailyStudyLog>
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val isMonthly = (selectedTab == 1)

    val activeLogs = if (isMonthly) monthLogs else weekLogs
    val todayMinutes = activeLogs.lastOrNull()?.durationMinutes ?: 0
    val totalPeriodMinutes = activeLogs.sumOf { it.durationMinutes }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(CardBorder))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // 标题行
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_clock),
                        contentDescription = null,
                        tint = Color(0xFFEB5757),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "学习时长",
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "含词表/听写/复习/批改全流程活跃计时",
                    color = TextMuted,
                    fontSize = 10.5.sp
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Tab 切换
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { selectedTab = 0 }
                    ) {
                        Text(
                            text = "最近一周",
                            color = if (selectedTab == 0) TextPrimary else TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        if (selectedTab == 0) {
                            Box(
                                modifier = Modifier
                                    .width(28.dp)
                                    .height(2.5.dp)
                                    .background(AccentOrange, RoundedCornerShape(2.dp))
                            )
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { selectedTab = 1 }
                    ) {
                        Text(
                            text = "按月查看",
                            color = if (selectedTab == 1) TextPrimary else TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        if (selectedTab == 1) {
                            Box(
                                modifier = Modifier
                                    .width(28.dp)
                                    .height(2.5.dp)
                                    .background(AccentOrange, RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Canvas 绘制时长折线图
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (size.width <= 10f || size.height <= 10f) return@Canvas

                    runCatching {
                        val w = size.width
                        val h = size.height
                        val topY = 22.dp.toPx()
                        val bottomY = (h - 24.dp.toPx()).coerceAtLeast(topY + 10f)
                        val chartHeight = (bottomY - topY).coerceAtLeast(10f)

                        val safeStats = if (activeLogs.isEmpty()) {
                            listOf(DailyStudyLog(DailyStudyLogRepository.getTodayDate(), 0, 0, 0))
                        } else activeLogs

                        val count = safeStats.size.coerceAtLeast(1)
                        val maxRaw = safeStats.maxOfOrNull { it.durationMinutes } ?: 0
                        val maxMin = maxRaw.coerceAtLeast(10).toFloat() * 1.25f

                        val colWidth = w / count

                        // 1. 垂直细网格线
                        for (i in 0 until count) {
                            if (!isMonthly || (i % 5 == 0 || i == count - 1)) {
                                val cx = (colWidth * i + colWidth / 2f).coerceIn(0f, w)
                                drawLine(
                                    color = Color(0xFF2C3048).copy(alpha = 0.5f),
                                    start = Offset(cx, (topY - 8.dp.toPx()).coerceAtLeast(0f)),
                                    end = Offset(cx, bottomY),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }
                        }

                        // 2. 坐标
                        val coords = mutableListOf<Offset>()
                        safeStats.forEachIndexed { i, item ->
                            val cx = (colWidth * i + colWidth / 2f).coerceIn(0f, w)
                            val yRaw = bottomY - (item.durationMinutes.toFloat() / maxMin * chartHeight)
                            val cy = if (yRaw.isNaN() || yRaw.isInfinite()) bottomY else yRaw.coerceIn(topY, bottomY)
                            coords.add(Offset(cx, cy))
                        }

                        // 3. 灰紫色连线 (#5C6278)
                        if (coords.size >= 2) {
                            val durationPath = Path()
                            durationPath.moveTo(coords.first().x, coords.first().y)
                            for (i in 0 until coords.size - 1) {
                                val p0 = coords[i]
                                val p1 = coords[i + 1]
                                val midX = (p0.x + p1.x) / 2f
                                durationPath.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                            }
                            drawPath(
                                path = durationPath,
                                color = Color(0xFF5C6278),
                                style = Stroke(width = if (isMonthly) 1.5.dp.toPx() else 2.dp.toPx())
                            )
                        }

                        val durationPaintNormal = Paint().apply {
                            isAntiAlias = true
                            color = 0xFF9EA4C1.toInt()
                            textSize = 10.dp.toPx()
                            textAlign = Paint.Align.CENTER
                        }
                        val durationPaintToday = Paint().apply {
                            isAntiAlias = true
                            color = 0xFFF5A623.toInt()
                            textSize = 11.dp.toPx()
                            textAlign = Paint.Align.CENTER
                            typeface = Typeface.DEFAULT_BOLD
                        }
                        val datePaintNormal = Paint().apply {
                            isAntiAlias = true
                            color = 0xFF6D7392.toInt()
                            textSize = if (isMonthly) 9.5.dp.toPx() else 11.dp.toPx()
                            textAlign = Paint.Align.CENTER
                        }
                        val datePaintToday = Paint().apply {
                            isAntiAlias = true
                            color = 0xFFF5A623.toInt()
                            textSize = if (isMonthly) 9.5.dp.toPx() else 11.dp.toPx()
                            textAlign = Paint.Align.CENTER
                            typeface = Typeface.DEFAULT_BOLD
                        }

                        // 4. 前部历史点
                        val historyCount = (coords.size - 1).coerceAtLeast(0)
                        for (i in 0 until historyCount) {
                            val pt = coords[i]
                            val item = safeStats[i]

                            drawCircle(
                                color = Color(0xFF5C6278),
                                radius = if (isMonthly) 2.2.dp.toPx() else 3.5.dp.toPx(),
                                center = pt
                            )

                            val shouldShowNumber = !isMonthly || (item.durationMinutes > 0 && i % 4 == 0)
                            if (shouldShowNumber) {
                                val textY = (pt.y - 6.dp.toPx()).coerceIn(12.dp.toPx(), bottomY)
                                drawContext.canvas.nativeCanvas.drawText(
                                    item.durationMinutes.toString(),
                                    pt.x,
                                    textY,
                                    durationPaintNormal
                                )
                            }

                            val shouldShowDate = !isMonthly || (i % 5 == 0)
                            if (shouldShowDate) {
                                val labelText = try {
                                    val parts = item.dateStr.split("-")
                                    if (parts.size >= 3) "${parts[1]}-${parts[2]}" else item.dateStr
                                } catch (_: Exception) {
                                    item.dateStr
                                }
                                val dateY = (h - 4.dp.toPx()).coerceAtLeast(bottomY + 12.dp.toPx())
                                drawContext.canvas.nativeCanvas.drawText(
                                    labelText,
                                    pt.x,
                                    dateY,
                                    datePaintNormal
                                )
                            }
                        }

                        // 5. 今日发光实心圆点 (#F5A623)
                        if (coords.isNotEmpty()) {
                            val todayIndex = coords.size - 1
                            val todayPt = coords[todayIndex]
                            val todayItem = safeStats[todayIndex]

                            drawCircle(
                                color = Color(0xFFF5A623).copy(alpha = 0.28f),
                                radius = 10.dp.toPx(),
                                center = todayPt
                            )
                            drawCircle(
                                color = Color(0xFFF5A623),
                                radius = 5.dp.toPx(),
                                center = todayPt
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 1.8.dp.toPx(),
                                center = todayPt
                            )

                            val todayTextY = (todayPt.y - 8.dp.toPx()).coerceIn(12.dp.toPx(), bottomY)
                            drawContext.canvas.nativeCanvas.drawText(
                                todayItem.durationMinutes.toString(),
                                todayPt.x,
                                todayTextY,
                                durationPaintToday
                            )

                            val todayDateY = (h - 4.dp.toPx()).coerceAtLeast(bottomY + 12.dp.toPx())
                            drawContext.canvas.nativeCanvas.drawText(
                                "今日",
                                todayPt.x,
                                todayDateY,
                                datePaintToday
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 底部汇总栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardHighlight, RoundedCornerShape(12.dp))
                    .padding(vertical = 12.dp, horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = "当日学习", color = TextSecondary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "$todayMinutes",
                            color = TextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "分钟", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(bottom = 2.dp))
                    }
                }

                Box(modifier = Modifier.width(1.dp).height(32.dp).background(CardBorder))

                Column {
                    Text(text = if (isMonthly) "本月总时长" else "本周总时长", color = TextSecondary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "$totalPeriodMinutes",
                            color = TextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "分钟", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(bottom = 2.dp))
                    }
                }
            }
        }
    }
}

/**
 * 卡片三：🧠 科学量化遗忘曲线与记忆诊断看板 (100% 由真实单词掌握度动态驱动)
 */
@Composable
private fun QuantifiedEbbinghausForecastCard(
    report: QuantifiedForecastReport,
    onRescueDangerWords: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(CardBorder))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // 标题
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_ebbinghaus_curve),
                    contentDescription = null,
                    tint = Color(0xFF00E676),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "🧠 科学量化遗忘曲线与记忆诊断看板",
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (report.studiedWordsCount == 0) {
                // 零词态：真实空状态提示
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CardHighlight)
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "📭 暂无听写与批改数据\n去听写并导入一次批改 TXT 后，这里将根据你的真实错误次数与复习累积动态生成专属遗忘曲线！",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 22.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CardHighlight,
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "💡 科学预测：你当前已学的 ${report.studiedWordsCount} 个词，整体将在 ${String.format(Locale.US, "%.1f", report.daysUntilDangerThreshold)} 天后跌破 60% 记忆临界点，届时系统将在【今日完成】中自动召回！",
                        color = if (LocalAppColors.current.isDark) Color(0xFF7DD3FC) else Color(0xFF0284C7),
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Canvas 绘制 3 条基于真实掌握度的聚合曲线
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .background(CardHighlight, RoundedCornerShape(14.dp))
                        .padding(10.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (size.width <= 10f || size.height <= 10f) return@Canvas

                        runCatching {
                            val w = size.width
                            val h = size.height
                            val leftX = 36.dp.toPx()
                            val rightX = (w - 16.dp.toPx()).coerceAtLeast(leftX + 20f)
                            val topY = 18.dp.toPx()
                            val bottomY = (h - 26.dp.toPx()).coerceAtLeast(topY + 20f)
                            val chartW = (rightX - leftX).coerceAtLeast(10f)
                            val chartH = (bottomY - topY).coerceAtLeast(10f)

                            val yLabelPaint = Paint().apply {
                                isAntiAlias = true
                                color = 0xFF656B8B.toInt()
                                textSize = 9.dp.toPx()
                                textAlign = Paint.Align.RIGHT
                            }
                            val alertPaint = Paint().apply {
                                isAntiAlias = true
                                color = 0xFFFF4D4F.toInt()
                                textSize = 9.dp.toPx()
                                textAlign = Paint.Align.RIGHT
                                typeface = Typeface.DEFAULT_BOLD
                            }
                            val xLabelNormal = Paint().apply {
                                isAntiAlias = true
                                color = 0xFF878DAE.toInt()
                                textSize = 10.dp.toPx()
                                textAlign = Paint.Align.CENTER
                            }
                            val xLabelToday = Paint().apply {
                                isAntiAlias = true
                                color = 0xFFF5A623.toInt()
                                textSize = 10.dp.toPx()
                                textAlign = Paint.Align.CENTER
                                typeface = Typeface.DEFAULT_BOLD
                            }

                            // 1. Y 轴横向网格参考虚线 (100%, 75%, 50%, 25%, 0%)
                            val yLabels = listOf(100, 75, 50, 25, 0)
                            for (yl in yLabels) {
                                val ratio = (100 - yl) / 100f
                                val yPos = (topY + chartH * ratio).coerceIn(topY, bottomY)
                                drawLine(
                                    color = Color(0xFF2E334D).copy(alpha = 0.45f),
                                    start = Offset(leftX, yPos),
                                    end = Offset(rightX, yPos),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
                                )
                                drawContext.canvas.nativeCanvas.drawText(
                                    "$yl%",
                                    leftX - 6.dp.toPx(),
                                    (yPos + 4.dp.toPx()).coerceIn(topY, bottomY + 6.dp.toPx()),
                                    yLabelPaint
                                )
                            }

                            // 2. 绘制 60% 遗忘临界复习线
                            val y60 = (topY + chartH * (1.0f - 0.60f)).coerceIn(topY, bottomY)
                            drawLine(
                                color = Color(0xFFFF4D4F).copy(alpha = 0.85f),
                                start = Offset(leftX, y60),
                                end = Offset(rightX, y60),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                            )
                            drawContext.canvas.nativeCanvas.drawText(
                                "60% 遗忘临界复习线",
                                rightX - 4.dp.toPx(),
                                (y60 - 5.dp.toPx()).coerceIn(topY, bottomY),
                                alertPaint
                            )

                            // 7 个艾宾浩斯标准时间节点
                            val daysLabels = listOf("0天", "1天", "2天", "4天", "7天", "15天", "30天")
                            val pointsCount = daysLabels.size.coerceAtLeast(2)

                            fun drawRetentionCurve(
                                points: List<Double>,
                                curveColor: Color,
                                strokeWidthDp: Float = 2f,
                                showValues: Boolean = false,
                                textOffsetDown: Boolean = false
                            ) {
                                if (points.isEmpty()) return
                                val coords = points.mapIndexed { idx, pVal ->
                                    val cx = leftX + (chartW / (pointsCount - 1)) * idx
                                    val ratio = (pVal.toFloat() / 100f).coerceIn(0f, 1f)
                                    val cyRaw = bottomY - ratio * chartH
                                    val cy = if (cyRaw.isNaN() || cyRaw.isInfinite()) bottomY else cyRaw.coerceIn(topY, bottomY)
                                    Offset(cx.coerceIn(leftX, rightX), cy)
                                }

                                if (coords.size >= 2) {
                                    val path = Path()
                                    path.moveTo(coords.first().x, coords.first().y)
                                    for (i in 0 until coords.size - 1) {
                                        val p0 = coords[i]
                                        val p1 = coords[i + 1]
                                        val midX = (p0.x + p1.x) / 2f
                                        path.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                                    }
                                    drawPath(path = path, color = curveColor, style = Stroke(width = strokeWidthDp.dp.toPx()))
                                }

                                val valuePaint = Paint().apply {
                                    isAntiAlias = true
                                    color = curveColor.hashCode()
                                    textSize = 9.dp.toPx()
                                    textAlign = Paint.Align.CENTER
                                    typeface = Typeface.DEFAULT_BOLD
                                }

                                coords.forEachIndexed { idx, pt ->
                                    drawCircle(color = curveColor, radius = 3.dp.toPx(), center = pt)
                                    drawCircle(color = Color.White, radius = 1.2.dp.toPx(), center = pt)

                                    if (showValues) {
                                        val pVal = points.getOrElse(idx) { 0.0 }
                                        val valText = "${pVal.toInt()}%"
                                        val textY = if (textOffsetDown) {
                                            (pt.y + 12.dp.toPx()).coerceAtMost(bottomY - 2.dp.toPx())
                                        } else {
                                            (pt.y - 5.dp.toPx()).coerceAtLeast(topY + 6.dp.toPx())
                                        }
                                        drawContext.canvas.nativeCanvas.drawText(
                                            valText,
                                            pt.x,
                                            textY,
                                            valuePaint
                                        )
                                    }
                                }
                            }

                            // 🔵 曲线 1: 全词库真实综合留存曲线
                            if (report.overallDaysRetention.isNotEmpty()) {
                                drawRetentionCurve(report.overallDaysRetention, Color(0xFF38BDF8), strokeWidthDp = 2.4f, showValues = false)
                            }

                            // 🟢 曲线 2: 巩固掌握达标组真实曲线 (高位平缓延伸)
                            if (report.masteredDaysRetention.isNotEmpty()) {
                                drawRetentionCurve(report.masteredDaysRetention, Color(0xFF52C41A), strokeWidthDp = 2.0f, showValues = false)
                            }

                            // 🔴 曲线 3: 重灾错词组真实曲线 (急剧向下陡降弯曲，带数据点百分比)
                            if (report.dangerDaysRetention.isNotEmpty()) {
                                drawRetentionCurve(report.dangerDaysRetention, Color(0xFFFF4D4F), strokeWidthDp = 2.6f, showValues = true, textOffsetDown = true)
                            }

                            // 绘制 X 轴底部文字
                            daysLabels.forEachIndexed { idx, label ->
                                val cx = leftX + (chartW / (pointsCount - 1)) * idx
                                val textY = (bottomY + 15.dp.toPx()).coerceAtLeast(bottomY + 8.dp.toPx())
                                drawContext.canvas.nativeCanvas.drawText(
                                    label,
                                    cx.coerceIn(leftX, rightX),
                                    textY,
                                    if (idx == 0) xLabelToday else xLabelNormal
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 三条真实曲线图例
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendItem(
                            color = Color(0xFF38BDF8),
                            label = "🔵 全书综合 (S≈${String.format(Locale.US, "%.1f", report.avgStabilityOverall)}天)"
                        )
                        LegendItem(
                            color = Color(0xFF52C41A),
                            label = "🟢 巩固掌握 (${report.masteredWords.size}词, S≈${String.format(Locale.US, "%.1f", report.avgStabilityMastered)}天)"
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendItem(
                            color = Color(0xFFFF4D4F),
                            label = "🔴 重灾错词 (${report.dangerWords.size}词, S≈${String.format(Locale.US, "%.1f", report.avgStabilityDanger)}天)"
                        )
                        if (report.dangerWords.isNotEmpty()) {
                            Text(
                                text = if (report.dangerWords.size > 25) "⚡ 抢救前20词 >" else "⚡ 一键抢救 >",
                                color = Color(0xFFFF4D4F),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onRescueDangerWords() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * 卡片四：🎯 量化记忆达标检测榜（看我是不是真的记住了）
 * 包含 3 个可展开查看单词抽检列表的统计胶囊 + 一键发起攻坚听写按钮
 */
@Composable
private fun QuantifiedMasteryInspectionCard(
    report: QuantifiedForecastReport,
    onStartReviewDangerWords: () -> Unit
) {
    var expandedTier by remember { mutableStateOf<MasteryTier?>(null) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(CardBorder))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "🎯 量化记忆达标检测榜",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "点击分类查看词条明细",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 1. 🟢 已真正记住达标组 (>= 80分)
            MasteryInspectionCapsule(
                tier = MasteryTier.TRULY_MASTERED,
                title = "已真正记住",
                scoreRange = "≥80分",
                count = report.masteredWords.size,
                desc = "多次复习克服错误，连续全对 ≥2 次，可维持 15~30 天不忘",
                themeColor = Color(0xFF52C41A),
                isExpanded = (expandedTier == MasteryTier.TRULY_MASTERED),
                onToggle = {
                    expandedTier = if (expandedTier == MasteryTier.TRULY_MASTERED) null else MasteryTier.TRULY_MASTERED
                },
                wordList = report.masteredWords
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 2. 🟡 循环磨合中 (40 ~ 79分)
            MasteryInspectionCapsule(
                tier = MasteryTier.CONSOLIDATING,
                title = "循环磨合中",
                scoreRange = "40~79分",
                count = report.consolidatingWords.size,
                desc = "形义基本建立，仍需再复习 1~2 次巩固长时神经联结",
                themeColor = Color(0xFFFFC53D),
                isExpanded = (expandedTier == MasteryTier.CONSOLIDATING),
                onToggle = {
                    expandedTier = if (expandedTier == MasteryTier.CONSOLIDATING) null else MasteryTier.CONSOLIDATING
                },
                wordList = report.consolidatingWords
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 3. 🔴 还没记住/重灾区 (< 40分)
            MasteryInspectionCapsule(
                tier = MasteryTier.FRAGILE_DANGER,
                title = "还没记住 · 重灾区",
                scoreRange = "<40分",
                count = report.dangerWords.size,
                desc = "因拼写错/意思错较多导致掌握度极低，预计 1 天内就会遗忘",
                themeColor = Color(0xFFFF4D4F),
                isExpanded = (expandedTier == MasteryTier.FRAGILE_DANGER),
                onToggle = {
                    expandedTier = if (expandedTier == MasteryTier.FRAGILE_DANGER) null else MasteryTier.FRAGILE_DANGER
                },
                wordList = report.dangerWords,
                onActionButton = onStartReviewDangerWords,
                actionButtonText = if (report.dangerWords.isNotEmpty()) {
                    if (report.dangerWords.size > 25) "⚡ 优先抢救最急需的 20 词（做对 1 次即移出重灾区）"
                    else "⚡ 立即把这 ${report.dangerWords.size} 词加入听写"
                } else null
            )
        }
    }
}

@Composable
private fun MasteryInspectionCapsule(
    tier: MasteryTier,
    title: String,
    scoreRange: String,
    count: Int,
    desc: String,
    themeColor: Color,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    wordList: List<WordQuantifiedMetrics>,
    onActionButton: (() -> Unit)? = null,
    actionButtonText: String? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CardHighlight)
            .border(
                1.dp,
                if (isExpanded) themeColor.copy(alpha = 0.5f) else CardBorder,
                RoundedCornerShape(12.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle() }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(themeColor)
            )

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            color = TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(themeColor.copy(alpha = 0.15f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = scoreRange,
                                color = themeColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$count 词",
                            color = themeColor,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isExpanded) "▲" else "▼",
                            color = TextMuted,
                            fontSize = 10.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = desc,
                    color = TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 展开的单词抽检列表
        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (wordList.isEmpty()) {
                    Text(
                        text = "该分类下暂无词条",
                        color = TextMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    wordList.take(20).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(CardBackground)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.word,
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val errorDetail = if (item.wordErrCount > 0 || item.meaningErrCount > 0) {
                                    " · 词错 ${item.wordErrCount} 意错 ${item.meaningErrCount}"
                                } else ""
                                val consecutiveText = if (item.consecutiveCorrect >= 2) " · 连续全对 ${item.consecutiveCorrect}次" else ""
                                Text(
                                    text = "听写 ${item.totalReviews} 次$errorDetail$consecutiveText",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "掌握度 ${item.masteryScore.toInt()}分",
                                    color = themeColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (item.halfLifeDays >= 10) "预计 ${item.halfLifeDays.toInt()} 天不忘" else "预计 ${String.format(Locale.US, "%.1f", item.halfLifeDays)} 天后遗忘",
                                    color = TextMuted,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }

                    if (wordList.size > 20) {
                        Text(
                            text = "已展示前 20 词，共 ${wordList.size} 词",
                            color = TextMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                // 抢救/攻坚按钮
                if (!actionButtonText.isNullOrBlank() && onActionButton != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = onActionButton,
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = themeColor),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = actionButtonText,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
