package com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun GrammarTensesTabContent(
    selectedTenseId: GrammarTenseId,
    replayTick: Int,
    playingSentence: String?,
    palette: GrammarPalette,
    onSelectTense: (GrammarTenseId) -> Unit,
    onReplayAnimation: () -> Unit,
    onSpeakSentence: (String) -> Unit
) {
    val spec = GRAMMAR_TENSE_MAP[selectedTenseId]
        ?: GRAMMAR_TENSE_MAP.getValue(GrammarTenseId.PRESENT_PERFECT_CONTINUOUS)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TenseStageCard(
            spec = spec,
            replayTick = replayTick,
            onReplay = onReplayAnimation,
            palette = palette
        )

        TenseMatrixCard(
            selectedTenseId = selectedTenseId,
            onSelectTense = onSelectTense,
            palette = palette
        )

        TenseDetailCard(
            spec = spec,
            playingSentence = playingSentence,
            onSpeakSentence = onSpeakSentence,
            palette = palette
        )
    }
}

@Composable
private fun TenseStageCard(
    spec: GrammarTenseSpec,
    replayTick: Int,
    onReplay: () -> Unit,
    palette: GrammarPalette
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(palette.stageBgStops))
            .border(1.dp, palette.borderLight, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = spec.nameCn,
                    style = TextStyle(
                        brush = Brush.horizontalGradient(palette.stageTitleStops),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.2).sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = spec.nameEn,
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF4F46E5), Color(0xFF06B6D4))
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = spec.aspectTag,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        TenseTimelineCanvas(
            spec = spec,
            replayTick = replayTick,
            onReplay = onReplay,
            palette = palette
        )
    }
}

@Composable
private fun TenseMatrixCard(
    selectedTenseId: GrammarTenseId,
    onSelectTense: (GrammarTenseId) -> Unit,
    palette: GrammarPalette
) {
    val cardShape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.cardBg)
            .border(1.dp, palette.borderLight, cardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 标题行：4dp × 15dp 竖向渐变指示条 + 标题
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(15.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.verticalGradient(listOf(palette.indigo, palette.cyan))
                    )
            )
            Text(
                text = "选择时态 (12核心 + 过去将来)",
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // 4 列矩阵表头
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Spacer(modifier = Modifier.width(52.dp))
            listOf("过去 Past", "现在 Present", "将来 Future").forEach { colTitle ->
                Text(
                    text = colTitle,
                    color = palette.textMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
            }
        }

        // 4 行核心矩阵（一般 / 进行 / 完成 / 完成进行）
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            TENSE_MATRIX_ROWS.forEach { rowSpec ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = rowSpec.rowLabel,
                        color = palette.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(52.dp),
                        maxLines = 1
                    )
                    rowSpec.cells.forEach { (tenseId, shortLabel) ->
                        val isSelected = selectedTenseId == tenseId
                        val scale by animateFloatAsState(
                            targetValue = if (isSelected) 1.03f else 1f,
                            animationSpec = tween(durationMillis = 160),
                            label = "tenseCellScale"
                        )
                        val cellShape = RoundedCornerShape(12.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .scale(scale)
                                .clip(cellShape)
                                .then(
                                    if (isSelected) {
                                        Modifier.background(
                                            Brush.horizontalGradient(
                                                listOf(Color(0xFF4F46E5), Color(0xFF0EA5E9))
                                            )
                                        )
                                    } else {
                                        Modifier
                                            .background(palette.cardSubtleBg)
                                            .border(1.dp, palette.borderLight, cellShape)
                                    }
                                )
                                .clickable { onSelectTense(tenseId) }
                                .padding(vertical = 9.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = shortLabel,
                                color = if (isSelected) Color.White else palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 底部虚线分割线 + 过去将来时胶囊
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

        val isPastFutureSelected = selectedTenseId == GrammarTenseId.PAST_FUTURE
        val pastFutureScale by animateFloatAsState(
            targetValue = if (isPastFutureSelected) 1.03f else 1f,
            animationSpec = tween(durationMillis = 160),
            label = "pastFutureScale"
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "从“过去”视角看将来：",
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )
            val pillShape = RoundedCornerShape(999.dp)
            Box(
                modifier = Modifier
                    .scale(pastFutureScale)
                    .clip(pillShape)
                    .then(
                        if (isPastFutureSelected) {
                            Modifier.background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFFF59E0B), Color(0xFFEA580C))
                                )
                            )
                        } else {
                            Modifier
                                .background(palette.amberLight)
                                .border(1.dp, palette.amber.copy(alpha = 0.45f), pillShape)
                        }
                    )
                    .clickable { onSelectTense(GrammarTenseId.PAST_FUTURE) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "过去将来时 (would do)",
                    color = if (isPastFutureSelected) Color.White else if (palette.isDark) palette.amber else Color(0xFFB45309),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TenseDetailCard(
    spec: GrammarTenseSpec,
    playingSentence: String?,
    onSpeakSentence: (String) -> Unit,
    palette: GrammarPalette
) {
    val cardShape = RoundedCornerShape(20.dp)
    AnimatedContent(
        targetState = spec,
        transitionSpec = {
            fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(140))
        },
        label = "tenseDetailTransition"
    ) { activeSpec ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(palette.cardBg)
                .border(1.dp, palette.borderLight, cardShape)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            // 公式等宽胶囊
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(palette.formulaBgStart, palette.formulaBgEnd)
                            )
                        )
                        .border(1.dp, palette.indigo.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = activeSpec.formula,
                        color = palette.formulaText,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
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

            // 用法解析正文
            Text(
                text = activeSpec.usage,
                color = palette.textPrimary,
                fontSize = 13.5.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Normal
            )

            // 标志词胶囊
            if (activeSpec.markers.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    activeSpec.markers.forEach { marker ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.markerBg)
                                .border(1.dp, palette.markerBorder, RoundedCornerShape(999.dp))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = marker,
                                color = palette.markerText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            // 例句列表（点击即用本地离线 TTS 朗读整句）
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                activeSpec.examples.forEach { ex ->
                    val isSpeaking = playingSentence == ex.fullEnglish
                    val exShape = RoundedCornerShape(12.dp)
                    val annotated = buildAnnotatedString {
                        append(ex.prefix)
                        withStyle(
                            SpanStyle(
                                color = palette.indigo,
                                fontWeight = FontWeight.Bold,
                                background = palette.indigo.copy(alpha = 0.12f)
                            )
                        ) {
                            append(ex.highlight)
                        }
                        append(ex.suffix)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(exShape)
                            .background(if (isSpeaking) palette.indigoLight else palette.cardSubtleBg)
                            .border(
                                1.dp,
                                if (isSpeaking) palette.indigo.copy(alpha = 0.45f) else palette.borderLight,
                                exShape
                            )
                            .drawBehind {
                                val barW = 3.dp.toPx()
                                drawLine(
                                    color = palette.indigo,
                                    start = Offset(barW / 2f, 0f),
                                    end = Offset(barW / 2f, size.height),
                                    strokeWidth = barW
                                )
                            }
                            .clickable { onSpeakSentence(ex.fullEnglish) }
                            .padding(start = 13.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = annotated,
                                color = palette.textPrimary,
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = ex.cn,
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (isSpeaking) palette.indigo else palette.cardBg)
                                .border(
                                    1.dp,
                                    if (isSpeaking) palette.indigo else palette.borderLight,
                                    CircleShape
                                ),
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
}

@Composable
internal fun GrammarSpeakerGlyph(
    color: Color,
    active: Boolean
) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val w = size.width
        val h = size.height
        val cone = Path().apply {
            moveTo(w * 0.14f, h * 0.36f)
            lineTo(w * 0.36f, h * 0.36f)
            lineTo(w * 0.62f, h * 0.16f)
            lineTo(w * 0.62f, h * 0.84f)
            lineTo(w * 0.36f, h * 0.64f)
            lineTo(w * 0.14f, h * 0.64f)
            close()
        }
        drawPath(
            path = cone,
            color = color,
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        val wave1 = Path().apply {
            moveTo(w * 0.74f, h * 0.36f)
            quadraticTo(w * 0.84f, h * 0.50f, w * 0.74f, h * 0.64f)
        }
        drawPath(
            path = wave1,
            color = color,
            style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
        )
        if (active) {
            val wave2 = Path().apply {
                moveTo(w * 0.84f, h * 0.24f)
                quadraticTo(w * 0.98f, h * 0.50f, w * 0.84f, h * 0.76f)
            }
            drawPath(
                path = wave2,
                color = color,
                style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}
