package com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
internal fun GrammarBasicsTabContent(
    selectedPatternId: String,
    expandedPosAbbrs: Set<String>,
    playingSentence: String?,
    palette: GrammarPalette,
    onSelectPattern: (String) -> Unit,
    onTogglePosExpand: (String) -> Unit,
    onSpeakSentence: (String) -> Unit
) {
    val activePattern = GRAMMAR_PATTERNS.firstOrNull { it.id == selectedPatternId }
        ?: GRAMMAR_PATTERNS.first { it.id == "SVO" }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 卡片 1：五大基本句型拆解
        SentencePatternsCard(
            activePattern = activePattern,
            playingSentence = playingSentence,
            palette = palette,
            onSelectPattern = onSelectPattern,
            onSpeakSentence = onSpeakSentence
        )

        // 卡片 2：八大核心词性（双列网格 + 点击展开自动跨满 2 列）
        PartsOfSpeechCard(
            expandedPosAbbrs = expandedPosAbbrs,
            playingSentence = playingSentence,
            palette = palette,
            onTogglePosExpand = onTogglePosExpand,
            onSpeakSentence = onSpeakSentence
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SentencePatternsCard(
    activePattern: SentencePatternSpec,
    playingSentence: String?,
    palette: GrammarPalette,
    onSelectPattern: (String) -> Unit,
    onSpeakSentence: (String) -> Unit
) {
    val cardShape = RoundedCornerShape(20.dp)
    val segScrollState = rememberScrollState()
    val isSpeaking = playingSentence == activePattern.fullEnglish

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.cardBg)
            .border(1.dp, palette.borderLight, cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 标题行：竖向渐变条 + 五大基本句型拆解
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(15.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Brush.verticalGradient(listOf(palette.indigo, palette.cyan)))
                )
                Text(
                    text = "五大基本句型拆解",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "点例句发音",
                color = palette.textMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // 横向分段胶囊选择器（SV / SVP / SVO / SVOO / SVOC）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(segScrollState)
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GRAMMAR_PATTERNS.forEach { item ->
                val isSelected = item.id == activePattern.id
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isSelected) palette.indigo else palette.cardSubtleBg)
                        .border(
                            1.dp,
                            if (isSelected) palette.indigo else palette.borderLight,
                            RoundedCornerShape(999.dp)
                        )
                        .clickable { onSelectPattern(item.id) }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.label,
                        color = if (isSelected) Color.White else palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        // 句型核心说明
        Text(
            text = activePattern.desc,
            color = palette.textSecondary,
            fontSize = 12.5.sp,
            lineHeight = 18.sp
        )

        // 彩色分块积木（严格复刻 70ms 错峰过冲弹入动画）
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSpeakSentence(activePattern.fullEnglish) }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            activePattern.parts.forEachIndexed { index, block ->
                AnimatedPatternBlock(
                    patternId = activePattern.id,
                    index = index,
                    block = block,
                    palette = palette
                )
            }
        }

        // 底部释义 + 整句离线朗读条
        val cnShape = RoundedCornerShape(10.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cnShape)
                .background(if (isSpeaking) palette.indigoLight else palette.cardSubtleBg)
                .border(
                    1.dp,
                    if (isSpeaking) palette.indigo.copy(alpha = 0.45f) else palette.borderLight,
                    cnShape
                )
                .clickable { onSpeakSentence(activePattern.fullEnglish) }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "释义",
                    color = palette.textMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = activePattern.cn,
                    color = palette.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (isSpeaking) palette.indigo else palette.cardBg)
                    .border(1.dp, if (isSpeaking) palette.indigo else palette.borderLight, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                GrammarSpeakerGlyph(
                    color = if (isSpeaking) Color.White else palette.indigo,
                    active = isSpeaking
                )
            }
        }
    }
}

@Composable
private fun AnimatedPatternBlock(
    patternId: String,
    index: Int,
    block: SentencePatternBlock,
    palette: GrammarPalette
) {
    val progress = remember(patternId, index) { Animatable(0f) }
    val overshootEasing = remember { CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f) }

    LaunchedEffect(patternId, index) {
        progress.snapTo(0f)
        delay(index * 70L)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 350, easing = overshootEasing)
        )
    }

    val (bgColor, fgColor) = block.tone.resolveColors(palette.isDark)
    val p = progress.value

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.graphicsLayer {
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * 8.dp.toPx()
            val sc = 0.95f + 0.05f * p
            scaleX = sc
            scaleY = sc
        }
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(bgColor)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = block.word,
                color = fgColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = block.roleLabel,
            color = palette.textSecondary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private sealed interface PosGridRow {
    data class FullSpan(val item: GrammarPosSpec) : PosGridRow
    data class PairRow(val left: GrammarPosSpec, val right: GrammarPosSpec?) : PosGridRow
}

/**
 * 精准复刻 CSS Grid `grid-template-columns: repeat(2, 1fr)` + `.expanded { grid-column: span 2 }` 排版算法
 */
private fun packPosGridRows(
    items: List<GrammarPosSpec>,
    expandedAbbrs: Set<String>
): List<PosGridRow> {
    val rows = mutableListOf<PosGridRow>()
    var pendingLeft: GrammarPosSpec? = null
    for (item in items) {
        if (item.abbr in expandedAbbrs) {
            pendingLeft?.let {
                rows.add(PosGridRow.PairRow(it, null))
                pendingLeft = null
            }
            rows.add(PosGridRow.FullSpan(item))
        } else {
            if (pendingLeft == null) {
                pendingLeft = item
            } else {
                rows.add(PosGridRow.PairRow(pendingLeft, item))
                pendingLeft = null
            }
        }
    }
    pendingLeft?.let { rows.add(PosGridRow.PairRow(it, null)) }
    return rows
}

@Composable
private fun PartsOfSpeechCard(
    expandedPosAbbrs: Set<String>,
    playingSentence: String?,
    palette: GrammarPalette,
    onTogglePosExpand: (String) -> Unit,
    onSpeakSentence: (String) -> Unit
) {
    val cardShape = RoundedCornerShape(20.dp)
    val gridRows = remember(expandedPosAbbrs) {
        packPosGridRows(GRAMMAR_POS_LIST, expandedPosAbbrs)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.cardBg)
            .border(1.dp, palette.borderLight, cardShape)
            .padding(16.dp)
            .animateContentSize(animationSpec = tween(durationMillis = 220)),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 标题行
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(15.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Brush.verticalGradient(listOf(palette.indigo, palette.cyan)))
                )
                Text(
                    text = "八大核心词性",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "点击展开例句",
                color = palette.textMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // 双列动态跨行网格
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            gridRows.forEach { row ->
                when (row) {
                    is PosGridRow.FullSpan -> {
                        PosItemTile(
                            item = row.item,
                            expanded = true,
                            playingSentence = playingSentence,
                            palette = palette,
                            onToggleExpand = { onTogglePosExpand(row.item.abbr) },
                            onSpeakSentence = onSpeakSentence,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    is PosGridRow.PairRow -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PosItemTile(
                                item = row.left,
                                expanded = false,
                                playingSentence = playingSentence,
                                palette = palette,
                                onToggleExpand = { onTogglePosExpand(row.left.abbr) },
                                onSpeakSentence = onSpeakSentence,
                                modifier = Modifier.weight(1f)
                            )
                            if (row.right != null) {
                                PosItemTile(
                                    item = row.right,
                                    expanded = false,
                                    playingSentence = playingSentence,
                                    palette = palette,
                                    onToggleExpand = { onTogglePosExpand(row.right.abbr) },
                                    onSpeakSentence = onSpeakSentence,
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosItemTile(
    item: GrammarPosSpec,
    expanded: Boolean,
    playingSentence: String?,
    palette: GrammarPalette,
    onToggleExpand: () -> Unit,
    onSpeakSentence: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    val isSpeaking = playingSentence == item.fullEnglish
    val tileBg = if (expanded) palette.cardBg else palette.cardSubtleBg
    val tileBorder = if (expanded) palette.indigo else palette.borderLight

    val annotatedExample = remember(item.abbr, palette.indigo, palette.textPrimary) {
        buildAnnotatedString {
            item.exampleSegments.forEach { (text, isBold) ->
                if (isBold) {
                    withStyle(
                        SpanStyle(
                            color = palette.indigo,
                            fontWeight = FontWeight.ExtraBold,
                            background = palette.indigo.copy(alpha = 0.12f)
                        )
                    ) {
                        append(text)
                    }
                } else {
                    withStyle(SpanStyle(color = palette.textPrimary, fontWeight = FontWeight.SemiBold)) {
                        append(text)
                    }
                }
            }
        }
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(tileBg)
            .border(if (expanded) 1.2.dp else 1.dp, tileBorder, shape)
            .clickable { onToggleExpand() }
            .padding(12.dp)
            .animateContentSize(animationSpec = tween(durationMillis = 200))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.name,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.indigoLight)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = item.abbr,
                    color = palette.indigo,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = item.shortDesc,
            color = palette.textSecondary,
            fontSize = 11.5.sp,
            lineHeight = 16.sp
        )

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(180)) + expandVertically(tween(200)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(160))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(10.dp))
                // 虚线顶分割线（1:1 复刻 border-top: 1px dashed var(--border-light)）
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                ) {
                    drawLine(
                        color = palette.borderLight,
                        start = Offset(0f, 0f),
                        end = Offset(size.width, 0f),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()), 0f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSpeaking) palette.indigoLight else Color.Transparent)
                        .clickable { onSpeakSentence(item.fullEnglish) }
                        .padding(vertical = 2.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = annotatedExample,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                        Text(
                            text = item.cn,
                            color = palette.textSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (isSpeaking) palette.indigo else palette.cardSubtleBg)
                            .border(1.dp, if (isSpeaking) palette.indigo else palette.borderLight, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        GrammarSpeakerGlyph(
                            color = if (isSpeaking) Color.White else palette.indigo,
                            active = isSpeaking
                        )
                    }
                }
            }
        }
    }
}
