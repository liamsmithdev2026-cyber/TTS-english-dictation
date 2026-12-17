package com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun GrammarAdvancedTabContent(
    voiceMode: GrammarVoiceMode,
    playingSentence: String?,
    palette: GrammarPalette,
    onSelectVoiceMode: (GrammarVoiceMode) -> Unit,
    onSpeakSentence: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 卡片 1：主动 vs 被动语态（be + done）
        VoiceCompareCard(
            voiceMode = voiceMode,
            playingSentence = playingSentence,
            palette = palette,
            onSelectVoiceMode = onSelectVoiceMode,
            onSpeakSentence = onSpeakSentence
        )

        // 卡片 2：非谓语动词三剑客（to do / doing / done）
        NonFiniteVerbsCard(
            playingSentence = playingSentence,
            palette = palette,
            onSpeakSentence = onSpeakSentence
        )

        // 卡片 3：虚拟语气速查（If 条件句）
        SubjunctiveQuickRefCard(
            playingSentence = playingSentence,
            palette = palette,
            onSpeakSentence = onSpeakSentence
        )
    }
}

@Composable
private fun VoiceCompareCard(
    voiceMode: GrammarVoiceMode,
    playingSentence: String?,
    palette: GrammarPalette,
    onSelectVoiceMode: (GrammarVoiceMode) -> Unit,
    onSpeakSentence: (String) -> Unit
) {
    val cardShape = RoundedCornerShape(20.dp)
    val isPassive = voiceMode == GrammarVoiceMode.PASSIVE
    val switchTrackBg = if (palette.isDark) Color(0xFF111827) else Color(0xFFF1F5F9)
    val passiveAccent = if (palette.isDark) Color(0xFFFB7185) else Color(0xFFE11D48)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.cardBg)
            .border(1.dp, palette.borderLight, cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 标题行 + 右侧玫瑰红 be + done 徽标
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
                    text = "主动 vs 被动语态",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.roseLight)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "be + done",
                    color = palette.rose,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        // 双态分段切换器（主动语态 Active / 被动语态 Passive）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(switchTrackBg)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                GrammarVoiceMode.ACTIVE to "主动语态 (Active)",
                GrammarVoiceMode.PASSIVE to "被动语态 (Passive)"
            ).forEach { (mode, label) ->
                val selected = voiceMode == mode
                val activeTextColor = if (mode == GrammarVoiceMode.PASSIVE) passiveAccent else palette.indigo
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) palette.cardBg else Color.Transparent)
                        .border(
                            1.dp,
                            if (selected) palette.borderLight else Color.Transparent,
                            RoundedCornerShape(9.dp)
                        )
                        .clickable { onSelectVoiceMode(mode) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) activeTextColor else palette.textSecondary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        // 6 组核心时态对比卡片（平滑切换玫瑰粉被动主题 + 点击朗读）
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GRAMMAR_VOICES_LIST.forEach { spec ->
                val targetBg = when {
                    isPassive && palette.isDark -> Color(0xFF301720)
                    isPassive -> Color(0xFFFFF1F2)
                    else -> palette.cardSubtleBg
                }
                val targetBorder = when {
                    isPassive && palette.isDark -> Color(0xFF6B273C)
                    isPassive -> Color(0xFFFECDD3)
                    else -> palette.borderLight
                }
                val rowBg by animateColorAsState(targetValue = targetBg, animationSpec = tween(220), label = "voiceRowBg")
                val rowBorder by animateColorAsState(targetValue = targetBorder, animationSpec = tween(220), label = "voiceRowBorder")
                val accentColor by animateColorAsState(
                    targetValue = if (isPassive) passiveAccent else palette.indigo,
                    animationSpec = tween(220),
                    label = "voiceAccent"
                )

                val segments = if (isPassive) spec.passiveSegments else spec.activeSegments
                val fullSentence = if (isPassive) spec.passiveFullEnglish else spec.activeFullEnglish
                val isSpeaking = playingSentence == fullSentence

                val annotated = remember(segments, accentColor, palette.textPrimary) {
                    buildAnnotatedString {
                        segments.forEach { (text, isBold) ->
                            if (isBold) {
                                withStyle(
                                    SpanStyle(
                                        color = accentColor,
                                        fontWeight = FontWeight.ExtraBold,
                                        background = accentColor.copy(alpha = 0.13f)
                                    )
                                ) {
                                    append(text)
                                }
                            } else {
                                withStyle(
                                    SpanStyle(
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                ) {
                                    append(text)
                                }
                            }
                        }
                    }
                }

                val itemShape = RoundedCornerShape(14.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(itemShape)
                        .background(rowBg)
                        .border(
                            1.dp,
                            if (isSpeaking) accentColor.copy(alpha = 0.65f) else rowBorder,
                            itemShape
                        )
                        .clickable { onSpeakSentence(fullSentence) }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = spec.tenseLabel,
                                color = accentColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isPassive) spec.passiveFormula else "主动结构",
                                color = palette.textSecondary,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = annotated,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (isSpeaking) accentColor else palette.cardBg)
                            .border(
                                1.dp,
                                if (isSpeaking) accentColor else rowBorder,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        GrammarSpeakerGlyph(
                            color = if (isSpeaking) Color.White else accentColor,
                            active = isSpeaking
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NonFiniteVerbsCard(
    playingSentence: String?,
    palette: GrammarPalette,
    onSpeakSentence: (String) -> Unit
) {
    val cardShape = RoundedCornerShape(20.dp)
    val descColor = if (palette.isDark) Color(0xFFCBD5E1) else Color(0xFF334155)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.cardBg)
            .border(1.dp, palette.borderLight, cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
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
                    text = "非谓语动词三剑客",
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

        GRAMMAR_NONFINITE_LIST.forEach { spec ->
            val colors = spec.tone.resolveColors(palette.isDark)
            val isSpeaking = playingSentence == spec.fullEnglish
            val nfShape = RoundedCornerShape(14.dp)

            val annotated = remember(spec, colors.accent, palette.textPrimary) {
                buildAnnotatedString {
                    spec.exampleSegments.forEach { (text, isBold) ->
                        if (isBold) {
                            withStyle(
                                SpanStyle(
                                    color = colors.accent,
                                    fontWeight = FontWeight.ExtraBold,
                                    background = colors.accent.copy(alpha = 0.13f)
                                )
                            ) {
                                append(text)
                            }
                        } else {
                            withStyle(
                                SpanStyle(
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            ) {
                                append(text)
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(nfShape)
                    .background(colors.bg)
                    .border(
                        1.dp,
                        if (isSpeaking) colors.accent else colors.border,
                        nfShape
                    )
                    .clickable { onSpeakSentence(spec.fullEnglish) }
                    .padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = spec.title,
                        color = colors.accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.tagBg)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = spec.tag,
                            color = colors.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Text(
                    text = spec.desc,
                    color = descColor,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.exampleBoxBg)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = annotated,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        )
                        Text(
                            text = spec.cn,
                            color = palette.textSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(if (isSpeaking) colors.accent else colors.tagBg)
                            .border(1.dp, colors.border, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        GrammarSpeakerGlyph(
                            color = if (isSpeaking) Color.White else colors.accent,
                            active = isSpeaking
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjunctiveQuickRefCard(
    playingSentence: String?,
    palette: GrammarPalette,
    onSpeakSentence: (String) -> Unit
) {
    val cardShape = RoundedCornerShape(20.dp)
    val formulaColor = if (palette.isDark) Color(0xFFCBD5E1) else Color(0xFF334155)

    val sloganText = remember(palette.textSecondary, palette.textPrimary) {
        buildAnnotatedString {
            withStyle(SpanStyle(color = palette.textSecondary)) {
                append("核心口诀：与事实相反，")
            }
            withStyle(SpanStyle(color = palette.textPrimary, fontWeight = FontWeight.Bold)) {
                append("时态往过去倒退一步")
            }
            withStyle(SpanStyle(color = palette.textSecondary)) {
                append("。")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.cardBg)
            .border(1.dp, palette.borderLight, cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                text = "虚拟语气速查 (If 条件句)",
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Text(
            text = sloganText,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )

        GRAMMAR_SUBJUNCTIVE_LIST.forEach { spec ->
            val (barColor, titleColor) = when (spec.tone) {
                SubjunctiveTone.INDIGO -> palette.indigo to palette.indigo
                SubjunctiveTone.CYAN -> palette.cyan to if (palette.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
                SubjunctiveTone.EMERALD -> palette.emerald to if (palette.isDark) Color(0xFF34D399) else Color(0xFF059669)
            }
            val isSpeaking = playingSentence == spec.fullEnglish
            val itemShape = RoundedCornerShape(12.dp)

            val annotated = remember(spec, titleColor, palette.textPrimary) {
                buildAnnotatedString {
                    spec.exampleSegments.forEach { (text, isBold) ->
                        if (isBold) {
                            withStyle(
                                SpanStyle(
                                    color = titleColor,
                                    fontWeight = FontWeight.ExtraBold,
                                    background = titleColor.copy(alpha = 0.12f)
                                )
                            ) {
                                append(text)
                            }
                        } else {
                            withStyle(
                                SpanStyle(
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            ) {
                                append(text)
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(itemShape)
                    .background(if (isSpeaking) palette.indigoLight else palette.cardSubtleBg)
                    .border(
                        1.dp,
                        if (isSpeaking) barColor.copy(alpha = 0.55f) else palette.borderLight,
                        itemShape
                    )
                    .drawBehind {
                        val barW = 4.dp.toPx()
                        drawLine(
                            color = barColor,
                            start = Offset(barW / 2f, 0f),
                            end = Offset(barW / 2f, size.height),
                            strokeWidth = barW
                        )
                    }
                    .clickable { onSpeakSentence(spec.fullEnglish) }
                    .padding(start = 14.dp, end = 10.dp, top = 11.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = spec.title,
                        color = titleColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = spec.formula,
                        color = formulaColor,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = annotated,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                    Text(
                        text = spec.cn,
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
                        .background(if (isSpeaking) titleColor else palette.cardBg)
                        .border(
                            1.dp,
                            if (isSpeaking) titleColor else palette.borderLight,
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    GrammarSpeakerGlyph(
                        color = if (isSpeaking) Color.White else titleColor,
                        active = isSpeaking
                    )
                }
            }
        }
    }
}
