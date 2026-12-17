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
import androidx.compose.ui.graphics.Brush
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
    playingSentence: String?,
    palette: GrammarPalette,
    onSelectCategory: (GrammarClauseCategory) -> Unit,
    onSpeakSentence: (String) -> Unit
) {
    val cardShape = RoundedCornerShape(20.dp)
    val segScrollState = rememberScrollState()

    val leadBg = if (palette.isDark) Color(0xFF3B2810) else Color(0xFFFEF3C7)
    val leadFg = if (palette.isDark) Color(0xFFFCD34D) else Color(0xFFB45309)
    val clauseBg = if (palette.isDark) Color(0xFF122D42) else Color(0xFFE0F2FE)
    val clauseFg = if (palette.isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.cardBg)
            .border(1.dp, palette.borderLight, cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 标题行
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
                    text = "三大从句双色骨架",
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

        // 2. 双色图例行：橙色 = 引导词 + 天蓝底纹 = 从句骨架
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
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "橙色 = 引导词",
                    color = leadFg,
                    fontSize = 11.5.sp,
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
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "天蓝底纹 = 从句骨架",
                    color = clauseFg,
                    fontSize = 11.5.sp,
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
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isSelected) palette.indigo else palette.cardSubtleBg)
                        .border(
                            1.dp,
                            if (isSelected) palette.indigo else palette.borderLight,
                            RoundedCornerShape(999.dp)
                        )
                        .clickable { onSelectCategory(category) }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = category.label,
                        color = if (isSelected) Color.White else palette.textSecondary,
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
    isSpeaking: Boolean,
    leadBg: Color,
    leadFg: Color,
    clauseBg: Color,
    clauseFg: Color,
    palette: GrammarPalette,
    onSpeakSentence: (String) -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val annotatedSentence = remember(spec, leadBg, leadFg, clauseBg, clauseFg, palette.textPrimary) {
        buildAnnotatedString {
            spec.spans.forEach { span ->
                when (span.role) {
                    ClauseSpanRole.LEAD -> {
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
                    ClauseSpanRole.CLAUSE -> {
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
            .background(if (isSpeaking) palette.indigoLight else palette.cardSubtleBg)
            .border(
                1.dp,
                if (isSpeaking) palette.indigo.copy(alpha = 0.45f) else palette.borderLight,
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
                color = palette.indigo,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = spec.rightTag,
                color = if (spec.rightTagMono) palette.textMuted else palette.indigo.copy(alpha = 0.82f),
                fontSize = 11.sp,
                fontWeight = if (spec.rightTagMono) FontWeight.SemiBold else FontWeight.Bold,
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
                    .size(28.dp)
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

@Composable
private fun RelativeWordQuickNoteCard(
    palette: GrammarPalette
) {
    val shape = RoundedCornerShape(14.dp)
    val bg = if (palette.isDark) Color(0xFF2B2010) else Color(0xFFFFFBEB)
    val border = if (palette.isDark) Color(0xFF5C431C) else Color(0xFFFDE68A)
    val titleColor = if (palette.isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
    val bodyColor = if (palette.isDark) Color(0xFFFDE68A) else Color(0xFF78350F)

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
