package com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GrammarClausesTabContent(
    selectedCategory: GrammarClauseCategory,
    isSkeletonMode: Boolean,
    playingSentence: String?,
    palette: GrammarPalette,
    onSelectCategory: (GrammarClauseCategory) -> Unit,
    onToggleSkeletonMode: () -> Unit,
    onSpeakSentence: (String) -> Unit
) {
    val cardShape = RoundedCornerShape(22.dp)
    val segScrollState = rememberScrollState()

    val leadBg = palette.goldTint
    val leadFg = palette.goldDeep
    val leadBorder = palette.goldBorder
    val clauseBg = palette.sageTint
    val clauseFg = palette.sage
    val clauseBorder = palette.sageBorder

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.cardBg)
            .border(1.dp, palette.borderLight, cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 标题行 + 「隐藏从句看主干」开关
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
                    text = "三大从句双色骨架",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isSkeletonMode) palette.textPrimary else palette.appBg)
                    .border(
                        1.dp,
                        if (isSkeletonMode) palette.textPrimary else palette.borderLight,
                        RoundedCornerShape(999.dp)
                    )
                    .clickable { onToggleSkeletonMode() }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isSkeletonMode) "恢复显示从句" else "隐藏从句看主干",
                    color = if (isSkeletonMode) palette.onInk else palette.textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        // 2. 双色图例行：琥珀金 = 引导词 + 森绿 = 从句骨架
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = "图例：",
                color = palette.textSecondary,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(leadBg)
                    .border(1.dp, leadBorder, RoundedCornerShape(5.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "琥珀金 = 引导词",
                    color = leadFg,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Text(
                text = "+",
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(clauseBg)
                    .border(1.dp, clauseBorder, RoundedCornerShape(5.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "森绿 = 从句骨架",
                    color = clauseFg,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // 3. 横向三段分类胶囊（名词性从句 / 定语从句 / 状语从句 (9类)）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(segScrollState),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GrammarClauseCategory.entries.forEach { category ->
                val isSelected = category == selectedCategory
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
                        .clickable { onSelectCategory(category) }
                        .padding(horizontal = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = category.label,
                        color = if (isSelected) palette.onInk else palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        // 4. 从句骨架列表（带丝滑入场切换动效）
        AnimatedContent(
            targetState = selectedCategory,
            transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 16 }) togetherWith fadeOut(tween(120))
            },
            label = "clauseCategorySwitch"
        ) { category ->
            val items = GRAMMAR_CLAUSES_MAP[category].orEmpty()
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items.forEach { spec ->
                    ClauseExampleCard(
                        spec = spec,
                        isSkeletonMode = isSkeletonMode,
                        isSpeaking = playingSentence == spec.fullEnglish,
                        leadBg = leadBg,
                        leadFg = leadFg,
                        clauseBg = clauseBg,
                        clauseFg = clauseFg,
                        palette = palette,
                        onSpeakSentence = onSpeakSentence
                    )
                }

                // 定语从句底部专属「关系词速记（代词 vs 副词）」暖金卡片
                if (category == GrammarClauseCategory.ATTRIBUTIVE) {
                    RelativeWordQuickNoteCard(palette = palette)
                }
            }
        }
    }
}

@Composable
private fun ClauseExampleCard(
    spec: GrammarClauseSpec,
    isSkeletonMode: Boolean,
    isSpeaking: Boolean,
    leadBg: Color,
    leadFg: Color,
    clauseBg: Color,
    clauseFg: Color,
    palette: GrammarPalette,
    onSpeakSentence: (String) -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val annotatedSentence = remember(
        spec,
        isSkeletonMode,
        leadBg,
        leadFg,
        clauseBg,
        clauseFg,
        palette.subtleTrack,
        palette.textMuted,
        palette.textPrimary
    ) {
        buildAnnotatedString {
            spec.spans.forEach { span ->
                when (span.role) {
                    ClauseSpanRole.LEAD -> {
                        if (isSkeletonMode) {
                            withStyle(
                                SpanStyle(
                                    color = Color.Transparent,
                                    background = palette.subtleTrack,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            ) {
                                append(" ${span.text} ")
                            }
                        } else {
                            withStyle(
                                SpanStyle(
                                    color = leadFg,
                                    background = leadBg,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            ) {
                                append(" ${span.text} ")
                            }
                        }
                    }
                    ClauseSpanRole.CLAUSE -> {
                        if (isSkeletonMode) {
                            withStyle(
                                SpanStyle(
                                    color = palette.textMuted,
                                    background = palette.subtleTrack,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp
                                )
                            ) {
                                append("  从句已折叠  ")
                            }
                        } else {
                            withStyle(
                                SpanStyle(
                                    color = clauseFg,
                                    background = clauseBg,
                                    fontWeight = FontWeight.SemiBold
                                )
                            ) {
                                append(" ${span.text} ")
                            }
                        }
                    }
                    ClauseSpanRole.PLAIN -> {
                        withStyle(
                            SpanStyle(
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        ) {
                            append(span.text)
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isSpeaking) palette.goldTint.copy(alpha = 0.65f) else palette.cardSubtleBg)
            .border(
                1.dp,
                if (isSpeaking) palette.goldBorder else palette.borderLight,
                shape
            )
            .clickable { onSpeakSentence(spec.fullEnglish) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 顶行：左分类标题 + 右侧说明/常用引导词
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = spec.title,
                color = palette.goldDeep,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = spec.rightTag,
                color = palette.textMuted,
                fontSize = 11.sp,
                fontWeight = if (spec.rightTagMono) FontWeight.SemiBold else FontWeight.Medium,
                fontFamily = if (spec.rightTagMono) FontFamily.Monospace else FontFamily.Default,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // 中下行：双色高亮英文例句 + 中文释义 + 右侧喇叭圆钮
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = annotatedSentence,
                    fontSize = 13.5.sp,
                    lineHeight = 22.sp
                )
                Text(
                    text = spec.cn,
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
private fun RelativeWordQuickNoteCard(
    palette: GrammarPalette
) {
    val shape = RoundedCornerShape(14.dp)
    val bg = palette.goldTint
    val border = palette.goldBorder
    val titleColor = palette.goldDeep
    val bodyColor = palette.textPrimary

    val noteBody = remember(bodyColor, titleColor) {
        buildAnnotatedString {
            append("• ")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = titleColor)) {
                append("关系代词")
            }
            append(" (作主/宾/定)：")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("who/whom") }
            append("(人)、")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("which") }
            append("(物)、")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("that") }
            append("(人/物)、")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("whose") }
            append("(……的)\n• ")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = titleColor)) {
                append("关系副词")
            }
            append(" (作状语)：")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("when") }
            append("(时间)、")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("where") }
            append("(地点)、")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("why") }
            append("(原因)")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "关系词速记",
                color = titleColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "代词 vs 副词",
                color = titleColor.copy(alpha = 0.85f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = noteBody,
            color = bodyColor,
            fontSize = 12.sp,
            lineHeight = 20.sp
        )
    }
}
