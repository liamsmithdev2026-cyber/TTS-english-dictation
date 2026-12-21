package com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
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
    selectedPatternPartIdx: Int,
    expandedPosAbbrs: Set<String>,
    playingSentence: String?,
    palette: GrammarPalette,
    onSelectPattern: (String) -> Unit,
    onSelectPatternPart: (Int) -> Unit,
    onTogglePosExpand: (String) -> Unit,
    onSpeakSentence: (String) -> Unit
) {
    val activePattern = GRAMMAR_PATTERNS.firstOrNull { it.id == selectedPatternId }
        ?: GRAMMAR_PATTERNS.first { it.id == "SVO" }
    val safePartIdx = selectedPatternPartIdx.coerceIn(0, (activePattern.parts.size - 1).coerceAtLeast(0))

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 卡片 1：五大基本句型拆解
        SentencePatternsCard(
            activePattern = activePattern,
            selectedPartIdx = safePartIdx,
            playingSentence = playingSentence,
            palette = palette,
            onSelectPattern = onSelectPattern,
            onSelectPart = onSelectPatternPart,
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
    selectedPartIdx: Int,
    playingSentence: String?,
    palette: GrammarPalette,
    onSelectPattern: (String) -> Unit,
    onSelectPart: (Int) -> Unit,
    onSpeakSentence: (String) -> Unit
) {
    val cardShape = RoundedCornerShape(22.dp)
    val segScrollState = rememberScrollState()
    val isSpeaking = playingSentence == activePattern.fullEnglish
    val activeTip = activePattern.parts.getOrNull(selectedPartIdx)?.tip.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.cardBg)
            .border(1.dp, palette.borderLight, cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 标题行：焦糖金竖条 + 五大基本句型拆解
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.gold)
                )
                Text(
                    text = "五大基本句型拆解",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "点成分块看解析",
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
                        .height(34.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isSelected) palette.textPrimary else palette.appBg)
                        .border(
                            1.dp,
                            if (isSelected) palette.textPrimary else palette.borderLight,
                            RoundedCornerShape(999.dp)
                        )
                        .clickable { onSelectPattern(item.id) }
                        .padding(horizontal = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.label,
                        color = if (isSelected) palette.onInk else palette.textSecondary,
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

        // 可点击分块积木（支持单个成分块选中高亮 + 70ms 错峰过冲弹入动画）
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            activePattern.parts.forEachIndexed { index, block ->
                AnimatedPatternBlock(
                    patternId = activePattern.id,
                    index = index,
                    block = block,
                    isSelected = index == selectedPartIdx,
                    palette = palette,
                    onClick = { onSelectPart(index) }
                )
            }
        }

        // 选中成分解析提示框（role-tip）
        if (activeTip.isNotBlank()) {
            val tipShape = RoundedCornerShape(10.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(tipShape)
                    .background(palette.goldTint)
                    .border(1.dp, palette.goldBorder, tipShape)
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(
                    text = activeTip,
                    color = palette.goldDeep,
                    fontSize = 12.sp,
                    lineHeight = 17.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // 底部整句英文 + 中文释义 + 离线朗读条（左侧 3.dp 焦糖金竖条）
        val exShape = RoundedCornerShape(topEnd = 13.dp, bottomEnd = 13.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(exShape)
                .background(if (isSpeaking) palette.goldTint.copy(alpha = 0.65f) else palette.cardSubtleBg)
                .border(
                    1.dp,
                    if (isSpeaking) palette.goldBorder else palette.borderLight,
                    exShape
                )
                .drawBehind {
                    val barW = 3.dp.toPx()
                    drawLine(
                        color = palette.gold,
                        start = Offset(barW / 2f, 0f),
                        end = Offset(barW / 2f, size.height),
                        strokeWidth = barW
                    )
                }
                .clickable { onSpeakSentence(activePattern.fullEnglish) }
                .padding(start = 13.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = activePattern.fullEnglish,
                    color = palette.textPrimary,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = activePattern.cn,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (isSpeaking) palette.textPrimary else palette.cardBg)
                    .border(
                        1.dp,
                        if (isSpeaking) palette.textPrimary else palette.borderLight,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                GrammarSpeakerGlyph(
                    color = if (isSpeaking) palette.onInk else palette.textSecondary,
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
    isSelected: Boolean,
    palette: GrammarPalette,
    onClick: () -> Unit
) {
    val progress = remember(patternId, index) { Animatable(0f) }
    val overshootEasing = remember { CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f) }

    LaunchedEffect(patternId, index) {
        progress.snapTo(0f)
        delay(index * 70L)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 320, easing = overshootEasing)
        )
    }

    val liftY by animateDpAsState(
        targetValue = if (isSelected) (-2).dp else 0.dp,
        animationSpec = tween(durationMillis = 150),
        label = "patternBlockLift"
    )

    val (bgColor, fgColor, borderColor) = block.tone.resolveColors(palette.isDark)
    val p = progress.value
    val wordShape = RoundedCornerShape(10.dp)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable { onClick() }
            .graphicsLayer {
                alpha = p.coerceIn(0f, 1f)
                translationY = (1f - p) * 6.dp.toPx()
                val sc = 0.96f + 0.04f * p
                scaleX = sc
                scaleY = sc
            }
    ) {
        Box(
            modifier = Modifier
                .offset(y = liftY)
                .clip(wordShape)
                .background(bgColor)
                .border(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) palette.textPrimary else borderColor,
                    shape = wordShape
                )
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
            color = if (isSelected) palette.textPrimary else palette.textSecondary,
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
    val cardShape = RoundedCornerShape(22.dp)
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.gold)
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
    val tileBorder = if (expanded) palette.gold else palette.borderLight
    val (abbrBg, abbrFg, abbrBorder) = item.tone.resolveColors(palette.isDark)

    val annotatedExample = remember(item.abbr, palette.goldDeep, palette.goldTint, palette.textPrimary) {
        buildAnnotatedString {
            item.exampleSegments.forEach { (text, isBold) ->
                if (isBold) {
                    withStyle(
                        SpanStyle(
                            color = palette.goldDeep,
                            fontWeight = FontWeight.ExtraBold,
                            background = palette.goldTint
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
                    .background(abbrBg)
                    .border(1.dp, abbrBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = item.abbr,
                    color = abbrFg,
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
                if (item.roleDesc.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = item.roleDesc,
                        color = palette.goldDeep,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 16.sp
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                val exBoxShape = RoundedCornerShape(10.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(exBoxShape)
                        .background(if (isSpeaking) palette.goldTint.copy(alpha = 0.65f) else palette.cardSubtleBg)
                        .border(
                            1.dp,
                            if (isSpeaking) palette.goldBorder else palette.borderLight,
                            exBoxShape
                        )
                        .clickable { onSpeakSentence(item.fullEnglish) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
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
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (isSpeaking) palette.textPrimary else palette.cardBg)
                            .border(
                                1.dp,
                                if (isSpeaking) palette.textPrimary else palette.borderLight,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        GrammarSpeakerGlyph(
                            color = if (isSpeaking) palette.onInk else palette.textSecondary,
                            active = isSpeaking
                        )
                    }
                }
            }
        }
    }
}
