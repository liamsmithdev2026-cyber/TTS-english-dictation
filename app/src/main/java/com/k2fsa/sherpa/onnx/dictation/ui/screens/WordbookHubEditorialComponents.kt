package com.k2fsa.sherpa.onnx.dictation.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.R
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialAccentGlow
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialAccentSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDarkMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSage
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSageSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSurfaceDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialTerracotta
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialTerracottaSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGold
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldLight
import java.text.NumberFormat
import java.util.Locale

private fun formatHubComma(value: Int): String {
    return NumberFormat.getNumberInstance(Locale.US).format(value)
}

@Composable
internal fun MinimalDictationHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
            modifier = Modifier.height(16.dp)
        ) {
            val heights = listOf(8.dp, 14.dp, 16.dp, 10.dp)
            heights.forEachIndexed { idx, h ->
                val color = if (idx % 2 == 0) TextPrimary else WarmGold
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height(h)
                        .clip(RoundedCornerShape(999.dp))
                        .background(color)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "听写",
            color = TextPrimary,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
internal fun DictationHeroConsoleCard(
    percentText: String,
    primaryStatus: String,
    secondaryStatus: String,
    progressFraction: Float,
    secondaryStripText: String?,
    secondaryStripAction: String?,
    onPlayClick: () -> Unit,
    onShareClick: () -> Unit,
    onSecondaryStripClick: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val heroShape = RoundedCornerShape(22.dp)
    val darkBg = if (isDark) Color(0xFF1A1A1E) else EditorialSurfaceDark
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "dictation_hero_progress"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isDark) 0.dp else 12.dp,
                shape = heroShape,
                ambientColor = Color(0x26161618),
                spotColor = Color(0x2B161618)
            )
            .clip(heroShape)
            .background(darkBg)
            .then(if (isDark) Modifier.border(1.dp, CardBorder, heroShape) else Modifier)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(EditorialAccentGlow.copy(alpha = 0.55f), Color.Transparent),
                        center = Offset(size.width - 24.dp.toPx(), 16.dp.toPx()),
                        radius = 120.dp.toPx()
                    ),
                    radius = 120.dp.toPx(),
                    center = Offset(size.width - 24.dp.toPx(), 16.dp.toPx())
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = percentText,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontFeatureSettings = "tnum"
                    ),
                    color = EditorialInkOnDark,
                    fontSize = 42.sp,
                    lineHeight = 42.sp,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.Center) {
                    Text(
                        text = primaryStatus,
                        color = EditorialInkOnDark,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = secondaryStatus,
                        color = EditorialInkOnDarkMuted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 44.dp Circular Gold Play Button
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(8.dp, CircleShape, ambientColor = EditorialAccentGlow, spotColor = EditorialAccentGlow)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(WarmGold, WarmGoldDark)))
                        .clickable { onPlayClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(16.dp)) {
                        val path = Path().apply {
                            moveTo(size.width * 0.26f, size.height * 0.14f)
                            lineTo(size.width * 0.86f, size.height * 0.50f)
                            lineTo(size.width * 0.26f, size.height * 0.86f)
                            close()
                        }
                        drawPath(path, color = Color(0xFF161618))
                    }
                }

                // 36.dp Circular Share Button
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.09f))
                        .clickable { onShareClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_share_node),
                        contentDescription = "分享进度",
                        tint = EditorialInkOnDark,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Conditional Secondary Quick-Access Strip (only when BOTH Today & Review have pending items)
        if (!secondaryStripText.isNullOrBlank() && !secondaryStripAction.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.06f))
                    .clickable { onSecondaryStripClick() }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = secondaryStripText,
                    color = EditorialInkOnDarkMuted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Text(
                    text = secondaryStripAction,
                    color = WarmGold,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        // Flush 3.dp Bottom Progress Line
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(Color.White.copy(alpha = 0.10f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .fillMaxHeight()
                    .background(WarmGold)
            )
        }
    }
}

@Composable
internal fun CoreFeatureGrid(
    currentBookTitle: String?,
    currentBookRemainingWords: Int,
    todayBatchesCount: Int,
    todayErrorWordsCount: Int,
    masteryCheckWordsCount: Int,
    onOpenWordbookDetail: () -> Unit,
    onOpenAiErrorImport: () -> Unit,
    onOpenErrorNotebook: () -> Unit,
    onOpenMasteryFinalCheck: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val cardShape = RoundedCornerShape(20.dp)

    val bookBrush = if (isDark) {
        Brush.linearGradient(listOf(Color(0xFF241F17), Color(0xFF1B1813)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFFFFDF9), Color(0xFFFBF5E8)))
    }
    val importBrush = if (isDark) {
        Brush.linearGradient(listOf(Color(0xFF201F1D), Color(0xFF181716)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFFAF9F6), Color(0xFFF4F1EA)))
    }
    val mistakeBrush = if (isDark) {
        Brush.linearGradient(listOf(Color(0xFF261A18), Color(0xFF1C1514)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFFFFBF9), Color(0xFFFDF1ED)))
    }
    val checkBrush = if (isDark) {
        Brush.linearGradient(listOf(Color(0xFF16221C), Color(0xFF141B17)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFFAFCF9), Color(0xFFEFF6F1)))
    }

    val bookBorder = Color(0x3DC89236)
    val importBorder = if (isDark) CardBorder else Color(0xFFE8E3D9)
    val mistakeBorder = Color(0x38C95B42)
    val checkBorder = Color(0x383D7A5E)
    val goldTagInk = if (isDark) WarmGoldLight else WarmGoldDark

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Row 1: 在学词书 + 错题导入
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Card 1: 在学词书
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 136.dp)
                    .shadow(if (isDark) 0.dp else 3.dp, cardShape, ambientColor = Color(0x0A161618))
                    .clip(cardShape)
                    .background(bookBrush)
                    .border(1.dp, bookBorder, cardShape)
                    .clickable { onOpenWordbookDetail() }
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "在学词书",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Icon(
                            painter = painterResource(id = R.drawable.ic_arrow_right),
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isDark) EditorialAccentSoft else EditorialSurfaceDark)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = currentBookTitle ?: "未选词书",
                            style = TextStyle(fontFamily = FontFamily.Monospace),
                            color = WarmGoldLight,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "$currentBookRemainingWords",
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
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "剩余未标熟",
                            color = TextMuted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    DualToneOpenBookIcon(sizeDp = 34)
                }
            }

            // Card 2: 错题导入
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 136.dp)
                    .shadow(if (isDark) 0.dp else 3.dp, cardShape, ambientColor = Color(0x0A161618))
                    .clip(cardShape)
                    .background(importBrush)
                    .border(1.dp, importBorder, cardShape)
                    .clickable { onOpenAiErrorImport() }
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "错题导入",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(CardHighlight)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "TXT",
                            style = TextStyle(fontFamily = FontFamily.Monospace),
                            color = TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        if (todayBatchesCount > 0) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = "$todayBatchesCount",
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
                                    text = "批",
                                    color = TextSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "今日已导入",
                                color = TextMuted,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        } else {
                            Text(
                                text = "待导入",
                                color = TextPrimary,
                                fontSize = 20.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "上传批改",
                                color = TextMuted,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardHighlight)
                            .border(1.dp, Color(0x0F161618), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        DocumentUploadIcon(sizeDp = 22)
                    }
                }
            }
        }

        // Row 2: 错题集合 + 熟词终检
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Card 3: 错题集合
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 136.dp)
                    .shadow(if (isDark) 0.dp else 3.dp, cardShape, ambientColor = Color(0x0A161618))
                    .clip(cardShape)
                    .background(mistakeBrush)
                    .border(1.dp, mistakeBorder, cardShape)
                    .clickable { onOpenErrorNotebook() }
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "错题集合",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Icon(
                        painter = painterResource(id = R.drawable.ic_arrow_right),
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(12.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "$todayErrorWordsCount",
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
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "今日错词",
                            color = TextMuted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    TerracottaStackedCardsIcon(sizeDp = 34)
                }
            }

            // Card 4: 熟词终检
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 136.dp)
                    .shadow(if (isDark) 0.dp else 3.dp, cardShape, ambientColor = Color(0x0A161618))
                    .clip(cardShape)
                    .background(checkBrush)
                    .border(1.dp, checkBorder, cardShape)
                    .clickable { onOpenMasteryFinalCheck() }
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "熟词终检",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    val isCleared = masteryCheckWordsCount == 0
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isCleared) EditorialSageSoft else EditorialAccentSoft)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (isCleared) "已清空" else "待抽检",
                            color = if (isCleared) EditorialSage else goldTagInk,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "$masteryCheckWordsCount",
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
                    SageSealCheckIcon(sizeDp = 34)
                }
            }
        }
    }
}

@Composable
internal fun BottomLearnedStatsBar(
    todayLearnedWordsCount: Int,
    allLearnedWordsCount: Int,
    onOpenTodayLearned: () -> Unit,
    onOpenAllLearned: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val barShape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .shadow(if (isDark) 0.dp else 3.dp, barShape, ambientColor = Color(0x0A161618))
            .clip(barShape)
            .background(CardBackground)
            .border(1.dp, CardBorder, barShape)
    ) {
        // Left: 今日已学
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable { onOpenTodayLearned() }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "今日已学",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = formatHubComma(todayLearnedWordsCount),
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum"
                        ),
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "词",
                        color = TextMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(bottom = 1.dp)
                    )
                }
            }

            // 3-bar mini sparkline
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(8.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(CardHighlight)
                )
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(EditorialAccentSoft)
                )
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(WarmGold)
                )
            }
        }

        // Hairline Divider
        Box(
            modifier = Modifier
                .padding(vertical = 12.dp)
                .width(1.dp)
                .fillMaxHeight()
                .background(CardBorder)
        )

        // Right: 全部已学
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable { onOpenAllLearned() }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "全部已学",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = formatHubComma(allLearnedWordsCount),
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum"
                        ),
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "词",
                        color = TextMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(bottom = 1.dp)
                    )
                }
            }

            Icon(
                painter = painterResource(id = R.drawable.ic_arrow_right),
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
private fun DocumentUploadIcon(sizeDp: Int) {
    val isDark = LocalAppColors.current.isDark
    val docStroke = if (isDark) EditorialInkOnDark else TextPrimary
    val arrowColor = if (isDark) WarmGoldLight else WarmGoldDark
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        val docPath = Path().apply {
            moveTo(w * 0.58f, h * 0.12f)
            lineTo(w * 0.29f, h * 0.12f)
            quadraticTo(w * 0.21f, h * 0.12f, w * 0.21f, h * 0.20f)
            lineTo(w * 0.21f, h * 0.80f)
            quadraticTo(w * 0.21f, h * 0.88f, w * 0.29f, h * 0.88f)
            lineTo(w * 0.71f, h * 0.88f)
            quadraticTo(w * 0.79f, h * 0.88f, w * 0.79f, h * 0.80f)
            lineTo(w * 0.79f, h * 0.33f)
            close()
        }
        drawPath(docPath, color = WarmGold.copy(alpha = 0.14f))
        drawPath(docPath, color = docStroke, style = Stroke(width = sw, join = StrokeJoin.Round))
        val foldPath = Path().apply {
            moveTo(w * 0.58f, h * 0.12f)
            lineTo(w * 0.58f, h * 0.33f)
            lineTo(w * 0.79f, h * 0.33f)
        }
        drawPath(foldPath, color = docStroke, style = Stroke(width = sw, join = StrokeJoin.Round))
        drawLine(arrowColor, Offset(w * 0.50f, h * 0.69f), Offset(w * 0.50f, h * 0.46f), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
        drawLine(arrowColor, Offset(w * 0.50f, h * 0.46f), Offset(w * 0.41f, h * 0.55f), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
        drawLine(arrowColor, Offset(w * 0.50f, h * 0.46f), Offset(w * 0.59f, h * 0.55f), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
internal fun TerracottaStackedCardsIcon(sizeDp: Int) {
    val isDark = LocalAppColors.current.isDark
    val frontFill = if (isDark) Color(0xFF281D1B) else Color.White
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val corner = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx())
        rotate(degrees = 7f, pivot = Offset(w * 0.55f, h * 0.45f)) {
            drawRoundRect(
                color = EditorialTerracotta.copy(alpha = 0.16f),
                topLeft = Offset(w * 0.30f, h * 0.12f),
                size = Size(w * 0.50f, h * 0.625f),
                cornerRadius = corner
            )
            drawRoundRect(
                color = EditorialTerracotta,
                topLeft = Offset(w * 0.30f, h * 0.12f),
                size = Size(w * 0.50f, h * 0.625f),
                cornerRadius = corner,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
        drawRoundRect(
            color = frontFill,
            topLeft = Offset(w * 0.175f, h * 0.225f),
            size = Size(w * 0.50f, h * 0.625f),
            cornerRadius = corner
        )
        drawRoundRect(
            color = EditorialTerracotta,
            topLeft = Offset(w * 0.175f, h * 0.225f),
            size = Size(w * 0.50f, h * 0.625f),
            cornerRadius = corner,
            style = Stroke(width = 1.7.dp.toPx())
        )
        val bookmark = Path().apply {
            moveTo(w * 0.50f, h * 0.225f)
            lineTo(w * 0.50f, h * 0.425f)
            lineTo(w * 0.4375f, h * 0.38f)
            lineTo(w * 0.375f, h * 0.425f)
            lineTo(w * 0.375f, h * 0.225f)
            close()
        }
        drawPath(bookmark, color = EditorialTerracotta)
        drawLine(
            color = EditorialTerracotta.copy(alpha = 0.55f),
            start = Offset(w * 0.2875f, h * 0.575f),
            end = Offset(w * 0.5375f, h * 0.575f),
            strokeWidth = 1.7.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = EditorialTerracotta.copy(alpha = 0.55f),
            start = Offset(w * 0.2875f, h * 0.6875f),
            end = Offset(w * 0.45f, h * 0.6875f),
            strokeWidth = 1.7.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
internal fun SageSealCheckIcon(sizeDp: Int) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        drawCircle(
            color = EditorialSage.copy(alpha = 0.30f),
            radius = w * 0.36f,
            center = Offset(cx, cy),
            style = Stroke(
                width = 1.4.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
            )
        )
        drawCircle(
            color = EditorialSage.copy(alpha = 0.16f),
            radius = w * 0.26f,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = EditorialSage,
            radius = w * 0.26f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.7.dp.toPx())
        )
        val check = Path().apply {
            moveTo(w * 0.3875f, h * 0.5125f)
            lineTo(w * 0.4625f, h * 0.5875f)
            lineTo(w * 0.6125f, h * 0.425f)
        }
        drawPath(
            check,
            color = EditorialSage,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
