package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.model.DashboardStats
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLog
import com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLogRepository
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialAccentGlow
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialAccentSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDarkMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSurfaceDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialTransferBg
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialTransferInk
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGold
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldLight
import java.io.File
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private fun formatCommaNumber(value: Int): String {
    return NumberFormat.getNumberInstance(Locale.US).format(value)
}

@Composable
internal fun ActiveWordbookHeroStage(
    allWordbooks: List<Wordbook>,
    pagerState: PagerState,
    currentUnmasteredCount: Int,
    onPrevBook: () -> Unit,
    onNextBook: () -> Unit,
    onAddWordbook: () -> Unit,
    onOpenDetail: (Wordbook) -> Unit,
    onOpenManage: (Wordbook) -> Unit,
    onOpenUnits: (Wordbook) -> Unit,
    onOpenTransfer: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val stageShape = RoundedCornerShape(22.dp)
    val darkBodyBg = if (isDark) Color(0xFF1A1A1E) else EditorialSurfaceDark
    val transferBg = if (isDark) Color(0xFF262016) else EditorialTransferBg
    val transferInk = if (isDark) Color(0xFFE5BA73) else EditorialTransferInk
    val displayIdx = if (allWordbooks.isNotEmpty()) pagerState.currentPage.coerceIn(0, allWordbooks.lastIndex) else 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isDark) 0.dp else 12.dp,
                shape = stageShape,
                ambientColor = Color(0x21161618),
                spotColor = Color(0x26161618)
            )
            .clip(stageShape)
            .then(if (isDark) Modifier.border(1.dp, CardBorder, stageShape) else Modifier)
    ) {
        // Upper Dark Collector Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(darkBodyBg)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(EditorialAccentGlow.copy(alpha = 0.35f), Color.Transparent),
                            center = Offset(70.dp.toPx(), 40.dp.toPx()),
                            radius = 160.dp.toPx()
                        ),
                        radius = 160.dp.toPx(),
                        center = Offset(70.dp.toPx(), 40.dp.toPx())
                    )
                }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Row: "在学词书" + < 1 / N > on left, "+" button on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "在学词书",
                        color = WarmGold,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp
                    )
                    if (allWordbooks.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .clickable { onPrevBook() },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "‹",
                                    color = EditorialInkOnDark,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "${displayIdx + 1} / ${allWordbooks.size}",
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = EditorialInkOnDark,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .clickable { onNextBook() },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "›",
                                    color = EditorialInkOnDark,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Crisp "+" Add Wordbook Button
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(11.dp))
                        .clickable { onAddWordbook() },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(16.dp)) {
                        val c = EditorialInkOnDark
                        val sw = 2.dp.toPx()
                        drawLine(
                            color = c,
                            start = Offset(size.width / 2f, 2.dp.toPx()),
                            end = Offset(size.width / 2f, size.height - 2.dp.toPx()),
                            strokeWidth = sw,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = c,
                            start = Offset(2.dp.toPx(), size.height / 2f),
                            end = Offset(size.width - 2.dp.toPx(), size.height / 2f),
                            strokeWidth = sw,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            if (allWordbooks.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "暂无在学词书",
                        color = EditorialInkOnDarkMuted,
                        fontSize = 14.sp
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(WarmGold)
                            .clickable { onAddWordbook() }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "+ 导入新词书",
                            color = EditorialSurfaceDark,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth()
                ) { page ->
                    val wb = allWordbooks[page]
                    val pct = if (wb.totalWords > 0) {
                        (wb.learnedWords.toFloat() / wb.totalWords).coerceIn(0f, 1f)
                    } else 0f
                    val animatedProgress by animateFloatAsState(
                        targetValue = pct,
                        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                        label = "book_stage_progress"
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Mini3DBookCover(
                                title = wb.title,
                                coverPath = wb.coverUri,
                                volIndex = page + 1,
                                onClick = { onOpenDetail(wb) }
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = wb.title,
                                    color = EditorialInkOnDark,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable { onOpenDetail(wb) }
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${wb.chapters.size} 章节 · ${wb.totalWords} 词",
                                    color = EditorialInkOnDarkMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color.White.copy(alpha = 0.12f))
                                            .clickable { onOpenManage(wb) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "词书设置",
                                            color = EditorialInkOnDark,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color.White.copy(alpha = 0.06f))
                                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(999.dp))
                                            .clickable { onOpenUnits(wb) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "全部单元 ›",
                                            color = EditorialInkOnDark,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // Bottom Progress Track
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "学习进度",
                                    color = EditorialInkOnDarkMuted,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "已学 ${wb.learnedWords} / ${wb.totalWords}",
                                    style = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = EditorialInkOnDark,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(animatedProgress)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(WarmGold)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Attached Warm-Gold Transfer Lip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(transferBg)
                .clickable { onOpenTransfer() }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color(0x2EC89236))
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Canvas(modifier = Modifier.size(14.dp)) {
                        val sw = 1.6.dp.toPx()
                        val w = size.width
                        val h = size.height
                        val topPath = Path().apply {
                            moveTo(w * 0.15f, h * 0.42f)
                            lineTo(w * 0.15f, h * 0.25f)
                            lineTo(w * 0.85f, h * 0.25f)
                            moveTo(w * 0.68f, h * 0.08f)
                            lineTo(w * 0.85f, h * 0.25f)
                            lineTo(w * 0.68f, h * 0.42f)
                        }
                        val botPath = Path().apply {
                            moveTo(w * 0.85f, h * 0.58f)
                            lineTo(w * 0.85f, h * 0.75f)
                            lineTo(w * 0.15f, h * 0.75f)
                            moveTo(w * 0.32f, h * 0.58f)
                            lineTo(w * 0.15f, h * 0.75f)
                            lineTo(w * 0.32f, h * 0.92f)
                        }
                        drawPath(topPath, color = transferInk, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(botPath, color = transferInk, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    val lipText = when {
                        allWordbooks.size < 2 -> "导入另一本词书后，可转移未标熟词"
                        currentUnmasteredCount > 0 -> "剩 $currentUnmasteredCount 词未标熟，可转移至新词书"
                        else -> "已全部标熟，可切换其他词书转移"
                    }
                    Text(
                        text = lipText,
                        color = transferInk,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = "去转移 →",
                    color = transferInk,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun Mini3DBookCover(
    title: String,
    coverPath: String?,
    volIndex: Int,
    onClick: () -> Unit
) {
    val bookShape = RoundedCornerShape(topStart = 6.dp, topEnd = 10.dp, bottomEnd = 10.dp, bottomStart = 6.dp)
    val bitmap = remember(coverPath) {
        if (!coverPath.isNullOrBlank()) {
            val file = File(coverPath)
            if (file.exists()) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    var sample = 1
                    while (opts.outWidth / sample > 400 || opts.outHeight / sample > 600) {
                        sample *= 2
                    }
                    BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
                }.getOrNull()
            } else null
        } else null
    }

    Box(
        modifier = Modifier
            .width(64.dp)
            .height(86.dp)
            .shadow(8.dp, bookShape, ambientColor = Color.Black.copy(alpha = 0.45f))
            .clip(bookShape)
            .background(Brush.linearGradient(listOf(Color(0xFF2B2824), Color(0xFF151412))))
            .border(1.dp, Color.White.copy(alpha = 0.12f), bookShape)
            .clickable { onClick() }
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }

        // Left 4dp Warm Gold Spine + 1dp subtle highlight
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(WarmGold)
        )
        Box(
            modifier = Modifier
                .padding(start = 5.dp)
                .width(1.dp)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = 0.16f))
        )

        if (bitmap == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "VOL.${String.format(Locale.US, "%02d", volIndex)}",
                    style = TextStyle(fontFamily = FontFamily.Monospace),
                    color = WarmGold.copy(alpha = 0.9f),
                    fontSize = 8.sp,
                    letterSpacing = 0.6.sp,
                    maxLines = 1
                )
                Column {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "典藏词库",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 8.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun EditorialStatsSection(
    stats: DashboardStats,
    onOpenOverview: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val overviewColor = if (isDark) WarmGoldLight else WarmGoldDark
    val todayCardBrush = if (isDark) {
        Brush.linearGradient(listOf(Color(0xFF241F17), Color(0xFF1B1813)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFFFFDF7), Color(0xFFF7EFE0)))
    }
    val todayCardBorder = Color(0x3DC89236)
    val cardShape = RoundedCornerShape(20.dp)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Section Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "我的数据",
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "概览 ›",
                color = overviewColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { onOpenOverview() }
            )
        }

        // Top Asymmetric Row (7f : 5f)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left 7/12: 今日学习&复习
            Column(
                modifier = Modifier
                    .weight(7f)
                    .heightIn(min = 118.dp)
                    .clip(cardShape)
                    .background(todayCardBrush)
                    .border(1.dp, todayCardBorder, cardShape)
                    .clickable { onOpenOverview() }
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "今日学习&复习",
                        color = TextSecondary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    DualToneOpenBookIcon(sizeDp = 19)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = formatCommaNumber(stats.todayLearnedCount),
                            style = TextStyle(
                                fontFamily = FontFamily.Serif,
                                fontFeatureSettings = "tnum"
                            ),
                            color = TextPrimary,
                            fontSize = 34.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "词",
                            color = TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }

                    // 5-bar gold mini bar chart
                    Row(
                        modifier = Modifier.padding(bottom = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.5.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        val barHeights = listOf(10.dp, 16.dp, 24.dp, 14.dp, 20.dp)
                        barHeights.forEachIndexed { idx, h ->
                            val barColor = if (idx == 2 || idx == 4) WarmGold else EditorialAccentSoft
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(h)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(barColor)
                            )
                        }
                    }
                }
            }

            // Right 5/12: 今日总时长
            Column(
                modifier = Modifier
                    .weight(5f)
                    .heightIn(min = 118.dp)
                    .shadow(if (isDark) 0.dp else 3.dp, cardShape, ambientColor = Color(0x0A161618))
                    .clip(cardShape)
                    .background(CardBackground)
                    .border(1.dp, CardBorder, cardShape)
                    .clickable { onOpenOverview() }
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "今日总时长",
                        color = TextSecondary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    DualToneStopwatchIcon(sizeDp = 19)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = formatCommaNumber(stats.todayDurationMinutes),
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontFeatureSettings = "tnum"
                        ),
                        color = TextPrimary,
                        fontSize = 34.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "分",
                        color = TextSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }
        }

        // Bottom Symmetric Row (1f : 1f)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CompactCumulativeStatCard(
                label = "累计学习",
                value = formatCommaNumber(stats.totalLearnedCount),
                unit = "词",
                modifier = Modifier.weight(1f),
                onClick = onOpenOverview,
                icon = { DualToneClipboardIcon(sizeDp = 18) }
            )
            CompactCumulativeStatCard(
                label = "累计时长",
                value = formatCommaNumber(stats.totalDurationMinutes),
                unit = "分",
                modifier = Modifier.weight(1f),
                onClick = onOpenOverview,
                icon = { DualToneHourglassIcon(sizeDp = 18) }
            )
        }
    }
}

@Composable
private fun CompactCumulativeStatCard(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val cardShape = RoundedCornerShape(20.dp)
    Row(
        modifier = modifier
            .shadow(if (isDark) 0.dp else 3.dp, cardShape, ambientColor = Color(0x0A161618))
            .clip(cardShape)
            .background(CardBackground)
            .border(1.dp, CardBorder, cardShape)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(EditorialAccentSoft),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = TextMuted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum"
                    ),
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = unit,
                    color = TextMuted,
                    fontSize = 10.5.sp,
                    modifier = Modifier.padding(bottom = 1.dp)
                )
            }
        }
    }
}

@Composable
internal fun WeeklyCheckInSection(stats: DashboardStats) {
    val context = LocalContext.current
    val isDark = LocalAppColors.current.isDark
    val streakColor = if (isDark) WarmGoldLight else WarmGoldDark

    val dayLabels = remember { listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN") }
    val sdf = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }

    val weekDays = remember {
        val cal = Calendar.getInstance()
        val currentIdx = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        (0..6).map { idx ->
            val itemCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, idx - currentIdx) }
            Triple(
                dayLabels[idx],
                String.format(Locale.US, "%02d", itemCal.get(Calendar.DAY_OF_MONTH)),
                sdf.format(itemCal.time)
            ) to (idx == currentIdx)
        }
    }

    var logsMap by remember { mutableStateOf<Map<String, DailyStudyLog>>(emptyMap()) }
    var streakDays by remember { mutableIntStateOf(0) }

    LaunchedEffect(stats.todayLearnedCount, stats.todayDurationMinutes) {
        val startStr = weekDays.first().first.third
        val endStr = weekDays.last().first.third
        logsMap = DailyStudyLogRepository.getLogsForDateRange(context, startStr, endStr)
        streakDays = DailyStudyLogRepository.getConsecutiveStreakDays(context)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "本周打卡",
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(EditorialAccentSoft)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "已连续 $streakDays 天",
                    color = streakColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            weekDays.forEach { (info, isToday) ->
                val (dayLabel, dayNum, dateStr) = info
                val log = logsMap[dateStr]
                val isChecked = (log?.totalCount ?: 0) > 0 || (log?.studySeconds ?: 0) > 0
                val capsuleShape = RoundedCornerShape(999.dp)

                val mod = Modifier
                    .weight(1f)
                    .height(68.dp)
                    .then(
                        when {
                            isToday && isChecked -> Modifier
                                .shadow(6.dp, capsuleShape, ambientColor = EditorialAccentGlow, spotColor = EditorialAccentGlow)
                                .clip(capsuleShape)
                                .background(Brush.verticalGradient(listOf(WarmGold, WarmGoldDark)))
                            isToday && !isChecked -> Modifier
                                .clip(capsuleShape)
                                .background(EditorialAccentSoft)
                                .border(1.5.dp, WarmGold, capsuleShape)
                            !isToday && isChecked -> Modifier
                                .clip(capsuleShape)
                                .background(if (isDark) Color(0xFF2B2A2E) else EditorialSurfaceDark)
                            else -> Modifier
                                .clip(capsuleShape)
                                .background(if (isDark) Color(0xFF1C1C1F) else Color(0x0B161618))
                                .border(1.dp, CardBorder, capsuleShape)
                        }
                    )
                    .clickable {
                        val msg = if (isChecked && log != null) {
                            "$dayLabel ($dayNum 日) 已学习 ${log.totalCount} 词 · ${log.durationMinutes} 分钟"
                        } else {
                            "$dayLabel ($dayNum 日) 暂无打卡记录"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                    .padding(vertical = 8.dp)

                Column(
                    modifier = mod,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    val topText = if (isToday) "今" else dayLabel
                    val topColor = when {
                        isToday && isChecked -> Color.White
                        isToday && !isChecked -> streakColor
                        !isToday && isChecked -> EditorialInkOnDark.copy(alpha = 0.65f)
                        else -> TextSecondary.copy(alpha = 0.7f)
                    }
                    Text(
                        text = topText,
                        style = TextStyle(fontFamily = FontFamily.Monospace),
                        color = topColor,
                        fontSize = 9.5.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )

                    if (isChecked) {
                        Text(
                            text = "✓",
                            color = if (isToday) Color.White else WarmGold,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text(
                            text = dayNum,
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (isToday) streakColor else TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DualToneOpenBookIcon(sizeDp: Int, modifier: Modifier = Modifier) {
    val isDark = LocalAppColors.current.isDark
    val strokeColor = if (isDark) WarmGoldLight else WarmGoldDark
    Canvas(modifier = modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = (sizeDp * 0.06f).dp.toPx().coerceAtLeast(1.5.dp.toPx())
        val leftPage = Path().apply {
            moveTo(w * 0.12f, h * 0.24f)
            quadraticTo(w * 0.12f, h * 0.16f, w * 0.22f, h * 0.16f)
            lineTo(w * 0.42f, h * 0.16f)
            quadraticTo(w * 0.50f, h * 0.16f, w * 0.50f, h * 0.26f)
            lineTo(w * 0.50f, h * 0.84f)
            quadraticTo(w * 0.48f, h * 0.76f, w * 0.40f, h * 0.76f)
            lineTo(w * 0.22f, h * 0.76f)
            quadraticTo(w * 0.12f, h * 0.76f, w * 0.12f, h * 0.66f)
            close()
        }
        val rightPage = Path().apply {
            moveTo(w * 0.88f, h * 0.24f)
            quadraticTo(w * 0.88f, h * 0.16f, w * 0.78f, h * 0.16f)
            lineTo(w * 0.58f, h * 0.16f)
            quadraticTo(w * 0.50f, h * 0.16f, w * 0.50f, h * 0.26f)
            lineTo(w * 0.50f, h * 0.84f)
            quadraticTo(w * 0.52f, h * 0.76f, w * 0.60f, h * 0.76f)
            lineTo(w * 0.78f, h * 0.76f)
            quadraticTo(w * 0.88f, h * 0.76f, w * 0.88f, h * 0.66f)
            close()
        }
        drawPath(leftPage, color = WarmGold.copy(alpha = 0.22f))
        drawPath(leftPage, color = strokeColor, style = Stroke(width = sw, join = StrokeJoin.Round))
        drawPath(rightPage, color = WarmGold.copy(alpha = 0.10f))
        drawPath(rightPage, color = strokeColor, style = Stroke(width = sw, join = StrokeJoin.Round))
    }
}

@Composable
private fun DualToneStopwatchIcon(sizeDp: Int) {
    val isDark = LocalAppColors.current.isDark
    val strokeColor = if (isDark) WarmGoldLight else WarmGoldDark
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        val cx = w * 0.5f
        val cy = h * 0.56f
        val r = w * 0.31f
        drawCircle(color = WarmGold.copy(alpha = 0.18f), radius = r, center = Offset(cx, cy))
        drawCircle(color = strokeColor, radius = r, center = Offset(cx, cy), style = Stroke(width = sw))
        drawLine(strokeColor, Offset(w * 0.38f, h * 0.14f), Offset(w * 0.62f, h * 0.14f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(strokeColor, Offset(cx, h * 0.14f), Offset(cx, cy - r), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(strokeColor, Offset(cx, cy), Offset(cx + r * 0.45f, cy - r * 0.35f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun DualToneClipboardIcon(sizeDp: Int) {
    val isDark = LocalAppColors.current.isDark
    val strokeColor = if (isDark) WarmGoldLight else WarmGoldDark
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        drawRoundRect(
            color = WarmGold.copy(alpha = 0.22f),
            topLeft = Offset(w * 0.20f, h * 0.17f),
            size = Size(w * 0.60f, h * 0.70f),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
        )
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset(w * 0.20f, h * 0.17f),
            size = Size(w * 0.60f, h * 0.70f),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            style = Stroke(width = sw)
        )
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset(w * 0.37f, h * 0.10f),
            size = Size(w * 0.26f, h * 0.12f),
            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
        )
        drawLine(strokeColor, Offset(w * 0.35f, h * 0.48f), Offset(w * 0.65f, h * 0.48f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(strokeColor, Offset(w * 0.35f, h * 0.64f), Offset(w * 0.55f, h * 0.64f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun DualToneHourglassIcon(sizeDp: Int) {
    val isDark = LocalAppColors.current.isDark
    val strokeColor = if (isDark) WarmGoldLight else WarmGoldDark
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        drawLine(strokeColor, Offset(w * 0.25f, h * 0.14f), Offset(w * 0.75f, h * 0.14f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(strokeColor, Offset(w * 0.25f, h * 0.86f), Offset(w * 0.75f, h * 0.86f), strokeWidth = sw, cap = StrokeCap.Round)
        val topBulb = Path().apply {
            moveTo(w * 0.31f, h * 0.14f)
            lineTo(w * 0.31f, h * 0.28f)
            quadraticTo(w * 0.31f, h * 0.40f, w * 0.50f, h * 0.50f)
            quadraticTo(w * 0.69f, h * 0.40f, w * 0.69f, h * 0.28f)
            lineTo(w * 0.69f, h * 0.14f)
            close()
        }
        val botBulb = Path().apply {
            moveTo(w * 0.31f, h * 0.86f)
            lineTo(w * 0.31f, h * 0.72f)
            quadraticTo(w * 0.31f, h * 0.60f, w * 0.50f, h * 0.50f)
            quadraticTo(w * 0.69f, h * 0.60f, w * 0.69f, h * 0.72f)
            lineTo(w * 0.69f, h * 0.86f)
            close()
        }
        drawPath(topBulb, color = WarmGold.copy(alpha = 0.18f))
        drawPath(topBulb, color = strokeColor, style = Stroke(width = sw, join = StrokeJoin.Round))
        drawPath(botBulb, color = WarmGold.copy(alpha = 0.30f))
        drawPath(botBulb, color = strokeColor, style = Stroke(width = sw, join = StrokeJoin.Round))
    }
}
