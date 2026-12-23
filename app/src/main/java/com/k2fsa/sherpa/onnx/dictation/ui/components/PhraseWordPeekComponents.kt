package com.k2fsa.sherpa.onnx.dictation.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.engine.PhraseWordToken
import com.k2fsa.sherpa.onnx.dictation.engine.QuickWordPeekResult
import com.k2fsa.sherpa.onnx.dictation.engine.WordFamilyAndConfusableEngine
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import kotlinx.coroutines.delay

/**
 * 短语可交互分词排布：
 * - 长按短语里的任意单词 -> 触发气泡释义回调（带轻触觉反馈）；
 * - 双击单词 -> 触发双击回调（在词表/刷题卡进入短语详情，在短语详情里直达该单词详情）；
 * - 单击单词 -> 保持默认单击行为（发音/展义）。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun PhraseInteractiveWordFlow(
    phrase: String,
    textColor: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontWeight: FontWeight,
    fontFamily: FontFamily? = null,
    activePeekWordLower: String? = null,
    highlightBg: Color = Color(0x26C89238),
    highlightTextColor: Color = Color(0xFFC89238),
    wordSpacing: Dp = 5.dp,
    lineSpacing: Dp = 2.dp,
    modifier: Modifier = Modifier,
    onTokenClick: ((PhraseWordToken) -> Unit)? = null,
    onTokenLongPress: (PhraseWordToken) -> Unit,
    onTokenDoubleClick: ((PhraseWordToken) -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val tokens = remember(phrase) { WordFamilyAndConfusableEngine.tokenizePhraseForPeek(phrase) }

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(wordSpacing),
        verticalArrangement = Arrangement.spacedBy(lineSpacing)
    ) {
        tokens.forEach { token ->
            val isHighlighted = token.isLookupable &&
                !activePeekWordLower.isNullOrBlank() &&
                token.lookupWord.equals(activePeekWordLower, ignoreCase = true)

            val tokenModifier = if (token.isLookupable) {
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isHighlighted) highlightBg else Color.Transparent)
                    .combinedClickable(
                        interactionSource = remember(token.displayText) { MutableInteractionSource() },
                        indication = null,
                        onClick = { onTokenClick?.invoke(token) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTokenLongPress(token)
                        },
                        onDoubleClick = onTokenDoubleClick?.let { cb -> { cb(token) } }
                    )
                    .padding(horizontal = if (isHighlighted) 3.dp else 0.dp)
            } else {
                Modifier
            }

            Text(
                text = token.displayText,
                color = if (isHighlighted) highlightTextColor else textColor,
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontWeight = fontWeight,
                fontFamily = fontFamily,
                modifier = tokenModifier
            )
        }
    }
}

/**
 * 短暂浮现的单词释义气泡（长按短语内单词触发，默认 3.8 秒自动收起，点击可关闭或跳转详情）
 */
@Composable
fun QuickWordPeekBubble(
    peek: QuickWordPeekResult?,
    peekTick: Long,
    hintText: String = "",
    autoDismissMs: Long = 3800L,
    onDismiss: () -> Unit,
    onBubbleActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDark = LocalAppColors.current.isDark
    val bubbleBg = if (isDark) Color(0xFF2B2419) else Color(0xFFF3E7CF)
    val bubbleBorder = if (isDark) Color(0xFF5A4627) else Color(0xFFDDBB80)
    val titleInk = if (isDark) Color(0xFFF7F2E8) else Color(0xFF231D14)
    val bodyInk = if (isDark) Color(0xFFE4DDD0) else Color(0xFF473E31)
    val mutedInk = if (isDark) Color(0xFFB3A690) else Color(0xFF8A7A62)
    val goldInk = if (isDark) Color(0xFFE5B55A) else Color(0xFF9E6A1A)

    LaunchedEffect(peek, peekTick) {
        if (peek != null && autoDismissMs > 0L) {
            delay(autoDismissMs)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = peek != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        val current = peek ?: return@AnimatedVisibility
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(bubbleBg)
                .border(1.dp, bubbleBorder, RoundedCornerShape(10.dp))
                .clickable {
                    if (onBubbleActionClick != null) {
                        onBubbleActionClick()
                    } else {
                        onDismiss()
                    }
                }
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = current.displayWord,
                            color = titleInk,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Serif,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (current.phonetic.isNotBlank()) {
                            Text(
                                text = current.phonetic,
                                color = mutedInk,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (hintText.isNotBlank()) {
                        Text(
                            text = hintText,
                            color = goldInk,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (current.pos.isNotBlank()) {
                        Text(
                            text = current.pos,
                            color = goldInk,
                            fontSize = 12.5.sp,
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Serif
                        )
                    }
                    Text(
                        text = current.meaning.ifBlank { "暂无中文释义" },
                        color = bodyInk,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
