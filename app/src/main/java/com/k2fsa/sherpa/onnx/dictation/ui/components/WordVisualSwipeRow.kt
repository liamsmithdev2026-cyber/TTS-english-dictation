package com.k2fsa.sherpa.onnx.dictation.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.WordVisualEntry
import com.k2fsa.sherpa.onnx.dictation.repository.WordVisualRepository
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

/**
 * 词表单行「从右往左滑(←)挤压粉雾气泡 + 右侧弹性滑入高清图解」交互容器：
 * - 无图词条：直接渲染 normalContent，零手势拦截、零性能开销；
 * - 有图词条：手指从右手边往左手边滑(dx < 0)跟手将词条挤成左侧粉雾气泡（上橙色单词块 + 下绿色汉语释义块），
 *             右侧果冻弹性滑入 16:9 高清图解；从左往右滑(dx > 0)或点 × 弹簧收回；
 *             点击左侧气泡播发音；点击右侧图片全屏 1x~5x 缩放看大图。
 */
@Composable
fun SwipeableWordVisualRow(
    wordItem: WordItem,
    hasVisual: Boolean,
    isExpanded: Boolean,
    isDark: Boolean,
    isPlaying: Boolean,
    borderColor: Color,
    goldColor: Color,
    onExpandedChange: (Boolean) -> Unit,
    onSpeakWord: () -> Unit,
    onPreviewFullScreen: (Bitmap, String) -> Unit,
    onOpenDetail: (() -> Unit)? = null,
    normalContent: @Composable () -> Unit
) {
    if (!hasVisual) {
        normalContent()
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val progress = remember(wordItem.id) { Animatable(if (isExpanded) 1f else 0f) }
    var isDragging by remember(wordItem.id) { mutableStateOf(false) }
    var measuredCollapsedHeightDp by remember(wordItem.id) { mutableStateOf(84.dp) }

    // 果冻微回弹弹簧：外部手风琴切换或点击「图」微章时丝滑展开/收回
    val bubbleSpring = remember {
        spring<Float>(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        )
    }

    LaunchedEffect(isExpanded) {
        if (!isDragging) {
            progress.animateTo(
                targetValue = if (isExpanded) 1f else 0f,
                animationSpec = bubbleSpring
            )
        }
    }

    // 懒加载图片：开始左滑或已展开时解码（命中 LruCache 为 0ms）
    val shouldLoadVisual = isExpanded || progress.value > 0.02f
    var loadedEntry by remember(wordItem.id) { mutableStateOf<WordVisualEntry?>(null) }
    var loadedBitmap by remember(wordItem.id) { mutableStateOf<Bitmap?>(null) }
    var isLoadingImg by remember(wordItem.id) { mutableStateOf(false) }

    LaunchedEffect(shouldLoadVisual, wordItem.word) {
        if (shouldLoadVisual && loadedBitmap == null) {
            isLoadingImg = true
            val pair = WordVisualRepository.getVisualWithDecodedBitmap(context, wordItem.word)
            loadedEntry = pair?.first
            loadedBitmap = pair?.second
            isLoadingImg = false
        }
    }

    val posSegments = remember(wordItem.word, wordItem.meaning, wordItem.pos, wordItem.partOfSpeech) {
        DatabasePosNormalizer.extractPosSegments(
            word = wordItem.word.trim(),
            rawPos = wordItem.pos.ifBlank { wordItem.partOfSpeech },
            rawMeaning = wordItem.meaning
        )
    }

    // 华丽双模式配色：渐变粉雾挤压气泡 + 琥珀橙词块 + 翡翠绿释义块 + 灰框高清图舞台
    val pinkBubbleStart = if (isDark) Color(0xFF331D26) else Color(0xFFFFF0F3)
    val pinkBubbleEnd = if (isDark) Color(0xFF24161D) else Color(0xFFFCE4EC)
    val pinkBubbleBorder = if (isDark) Color(0xFF6B384A) else Color(0xFFF2B6C6)
    val orangeWordBg = if (isDark) Color(0xFF3D2A12) else Color(0xFFFFF3D1)
    val orangeWordBorder = if (isDark) Color(0xFF78511C) else Color(0xFFF8C65B)
    val orangeWordFg = if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309)
    val greenMeanBg = if (isDark) Color(0xFF132C23) else Color(0xFFEAFBF3)
    val greenMeanBorder = if (isDark) Color(0xFF285C49) else Color(0xFF9EE8C6)
    val greenMeanFg = if (isDark) Color(0xFF6EE7B7) else Color(0xFF166534)
    val imageStageBg = if (isDark) Color(0xFF232220) else Color(0xFFEAE6DE)
    val imageStageBorder = if (isDark) Color(0xFF47433D) else Color(0xFFC9C2B6)
    val cardOuterBg = if (isDark) Color(0xFF1B1A18) else Color(0xFFFFFFFF)

    // 方向锁定的水平拖拽：严格从右往左滑(dx < 0)拉出图片，从左往右滑(dx > 0)收回；绝不抢占列表上下滚动
    val dragDistancePx = with(density) { 175.dp.toPx() }
    val touchSlopPx = with(density) { 10.dp.toPx() }
    val quickFlickPx = with(density) { 42.dp.toPx() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(wordItem.id, hasVisual) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var totalDx = 0f
                    var totalDy = 0f
                    var lockedHorizontal = false
                    var lockedVertical = false
                    val startProgress = progress.value

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break

                            val delta = change.positionChange()
                            totalDx += delta.x
                            totalDy += delta.y

                            if (!lockedHorizontal && !lockedVertical) {
                                if (abs(totalDx) > touchSlopPx || abs(totalDy) > touchSlopPx) {
                                    val wantsHorizontal = abs(totalDx) > abs(totalDy) * 1.15f
                                    // 收起态仅响应从右往左滑(totalDx < 0)；展开态响应从左往右滑(totalDx > 0)
                                    val validDir = if (startProgress < 0.5f) totalDx < 0f else totalDx > 0f
                                    if (wantsHorizontal && validDir) {
                                        lockedHorizontal = true
                                        isDragging = true
                                    } else {
                                        lockedVertical = true
                                    }
                                }
                            }

                            if (lockedHorizontal) {
                                change.consume()
                                // totalDx 为负（右->左）时 nextP 从 0 增至 1
                                val nextP = (startProgress - totalDx / dragDistancePx).coerceIn(0f, 1f)
                                scope.launch { progress.snapTo(nextP) }
                            }
                        }
                    } finally {
                        if (lockedHorizontal) {
                            isDragging = false
                            val cur = progress.value
                            val targetOpen = if (startProgress < 0.5f) {
                                cur >= 0.22f || totalDx <= -quickFlickPx
                            } else {
                                !(cur <= 0.78f || totalDx >= quickFlickPx)
                            }
                            if (targetOpen != isExpanded) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onExpandedChange(targetOpen)
                            }
                            scope.launch {
                                progress.animateTo(
                                    targetValue = if (targetOpen) 1f else 0f,
                                    animationSpec = bubbleSpring
                                )
                            }
                        }
                    }
                }
            }
    ) {
        val rawP = progress.value
        val p = rawP.coerceIn(0f, 1f)
        val fullW = maxWidth

        if (p <= 0.004f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { sz ->
                        if (sz.height > 0) {
                            measuredCollapsedHeightDp = with(density) { sz.height.toDp() }.coerceIn(64.dp, 130.dp)
                        }
                    }
            ) {
                normalContent()
            }
        } else {
            val outerPadH = lerp(0.dp, 12.dp, p)
            val outerPadV = lerp(0.dp, 8.dp, p)
            val corner = lerp(0.dp, 18.dp, p)
            val innerW = (fullW - outerPadH * 2).coerceAtLeast(240.dp)
            val gap = lerp(0.dp, 8.dp, p)
            val rightTargetW = (innerW - gap) * 0.68f
            val targetExpandedH = (rightTargetW * 9f / 16f).coerceIn(150.dp, 184.dp)

            val currentRightW = (rightTargetW * p).coerceAtLeast(0.dp)
            val currentLeftW = (innerW - currentRightW - gap * p).coerceAtLeast(86.dp)
            val currentHeight = lerp(measuredCollapsedHeightDp, targetExpandedH, p)

            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = outerPadH, vertical = outerPadV)
                        .shadow(
                            elevation = (10f * p).dp,
                            shape = RoundedCornerShape(corner),
                            ambientColor = goldColor.copy(alpha = 0.28f),
                            spotColor = pinkBubbleBorder.copy(alpha = 0.45f)
                        )
                        .clip(RoundedCornerShape(corner))
                        .background(cardOuterBg)
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    pinkBubbleBorder.copy(alpha = 0.95f * p),
                                    goldColor.copy(alpha = 0.55f * p)
                                )
                            ),
                            shape = RoundedCornerShape(corner)
                        )
                        .padding(lerp(0.dp, 7.dp, p))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(currentHeight),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. 左侧被挤过去的气泡区域：前 25% 丝滑交叉淡入，零跳变
                        Box(
                            modifier = Modifier
                                .width(currentLeftW)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(lerp(4.dp, 13.dp, p)))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            pinkBubbleStart.copy(alpha = p),
                                            pinkBubbleEnd.copy(alpha = p)
                                        )
                                    )
                                )
                                .border(
                                    width = 1.dp,
                                    color = pinkBubbleBorder.copy(alpha = p),
                                    shape = RoundedCornerShape(lerp(4.dp, 13.dp, p))
                                )
                                .clickable { onSpeakWord() }
                        ) {
                            // 拖动最初段保留原词条快速淡出，杜绝首帧闪烁
                            val normalFade = (1f - p * 3.2f).coerceIn(0f, 1f)
                            if (normalFade > 0.01f) {
                                Box(modifier = Modifier.graphicsLayer { alpha = normalFade }) {
                                    normalContent()
                                }
                            }

                            // 粉雾挤压气泡内部：上橙色单词块 + 下绿色汉语释义块
                            val bubbleAlpha = ((p - 0.12f) / 0.45f).coerceIn(0f, 1f)
                            if (bubbleAlpha > 0.01f) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            alpha = bubbleAlpha
                                            val squeezeScale = 0.94f + 0.06f * bubbleAlpha
                                            scaleX = squeezeScale
                                            scaleY = squeezeScale
                                        }
                                        .padding(horizontal = 7.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    // 橙色框：单词主体（点按即朗读）
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(orangeWordBg)
                                            .border(
                                                width = 1.dp,
                                                color = if (isPlaying) goldColor else orangeWordBorder,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .padding(horizontal = 7.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = wordItem.word.trim(),
                                            color = if (isPlaying) goldColor else orangeWordFg,
                                            fontSize = if (wordItem.word.length > 11) 12.sp else 13.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            lineHeight = 16.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // 绿色框：词性 + 中文汉语释义
                                    val meaningSummary = remember(posSegments, wordItem.meaning) {
                                        val built = posSegments.mapNotNull { seg ->
                                            val txt = listOf(seg.pos, seg.meaning)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" ")
                                            txt.ifBlank { null }
                                        }.joinToString("\n")
                                        built.ifBlank { wordItem.meaning.trim().ifBlank { "—" } }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(greenMeanBg)
                                            .border(1.dp, greenMeanBorder, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 7.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = meaningSummary,
                                            color = greenMeanFg,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            lineHeight = 15.5.sp,
                                            maxLines = 5,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (gap * p > 0.5.dp) {
                            Spacer(modifier = Modifier.width(gap * p))
                        }

                        // 2. 右侧灰色大图舞台：随手指从右边缘弹性推入（含轻微果冻超调放大）
                        if (currentRightW > 2.dp) {
                            val bmp = loadedBitmap
                            Box(
                                modifier = Modifier
                                    .width(currentRightW)
                                    .fillMaxHeight()
                                    .graphicsLayer {
                                        val sc = 0.88f + 0.12f * rawP.coerceIn(0f, 1.04f)
                                        scaleX = sc
                                        scaleY = sc
                                        translationX = (1f - p) * 28.dp.toPx()
                                        alpha = (p * 1.4f).coerceIn(0f, 1f)
                                    }
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(imageStageBg)
                                    .border(1.1.dp, imageStageBorder, RoundedCornerShape(13.dp))
                                    .clickable(enabled = bmp != null) {
                                        bmp?.let { onPreviewFullScreen(it, loadedEntry?.visualId ?: wordItem.word) }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "${wordItem.word} 视觉图解",
                                        contentScale = ContentScale.Crop,
                                        filterQuality = FilterQuality.High,
                                        modifier = Modifier.fillMaxSize()
                                    )

                                    // 底部柔和渐变字幕条（展示一行核心图解说明）
                                    val capPlain = remember(loadedEntry?.captionMd) {
                                        loadedEntry?.captionMd
                                            ?.replace("**", "")
                                            ?.replace("==", "")
                                            ?.replace(Regex("\\s+"), " ")
                                            ?.trim()
                                            .orEmpty()
                                    }
                                    if (capPlain.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(Color.Transparent, Color(0xCE000000))
                                                    )
                                                )
                                                .padding(start = 9.dp, end = 9.dp, top = 16.dp, bottom = 6.dp)
                                        ) {
                                            Text(
                                                text = capPlain,
                                                color = Color.White,
                                                fontSize = 10.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    // 右上角半透悬浮操作按钮：直达完整详情 + 一键收回
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (onOpenDetail != null) {
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0x88000000))
                                                    .border(0.6.dp, Color(0x44FFFFFF), CircleShape)
                                                    .clickable { onOpenDetail() },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ZoomOutMap,
                                                    contentDescription = "进入完整图解详情",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color(0x88000000))
                                                .border(0.6.dp, Color(0x44FFFFFF), CircleShape)
                                                .clickable { onExpandedChange(false) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "收回图解",
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                } else if (isLoadingImg) {
                                    CircularProgressIndicator(
                                        color = goldColor,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = borderColor.copy(alpha = 0.65f))
            }
        }
    }
}

/**
 * 词表行右侧极简「‹ 图」微章（仅已配图词显示；暗示可从右往左滑，也支持直接轻点触发同款弹性展开）
 */
@Composable
fun WordHasVisualBadge(
    goldColor: Color,
    goldTint: Color,
    goldBorder: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(goldTint)
            .border(0.8.dp, goldBorder, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 5.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "‹",
            color = goldColor.copy(alpha = 0.8f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
        Icon(
            imageVector = Icons.Rounded.Image,
            contentDescription = "左滑看图",
            tint = goldColor,
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = "图",
            color = goldColor,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * 共享全屏高清大图缩放预览弹窗（支持 1x~5x 双指缩放、双击 2.5x、单指拖动、轻点退出）
 */
@Composable
fun SharedVisualZoomDialog(
    bitmap: Bitmap,
    word: String,
    onDismiss: () -> Unit
) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    fun clampOffset(rawOffset: Offset, targetScale: Float): Offset {
        if (targetScale <= 1f || containerSize.width <= 0 || containerSize.height <= 0) return Offset.Zero
        val viewW = containerSize.width.toFloat()
        val viewH = containerSize.height.toFloat()
        val bmpW = bitmap.width.coerceAtLeast(1).toFloat()
        val bmpH = bitmap.height.coerceAtLeast(1).toFloat()
        val fitScale = minOf(viewW / bmpW, viewH / bmpH)
        val maxX = ((bmpW * fitScale * targetScale - viewW) / 2f).coerceAtLeast(0f)
        val maxY = ((bmpH * fitScale * targetScale - viewH) / 2f).coerceAtLeast(0f)
        return Offset(rawOffset.x.coerceIn(-maxX, maxX), rawOffset.y.coerceIn(-maxY, maxY))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF5000000))
                .onSizeChanged { containerSize = it }
                .pointerInput(bitmap) {
                    detectTapGestures(
                        onTap = { if (scale <= 1.05f) onDismiss() },
                        onDoubleTap = { tapPos ->
                            if (scale > 1.15f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                val nextScale = 2.5f
                                val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                                scale = nextScale
                                offset = clampOffset(-(tapPos - center) * (nextScale - 1f), nextScale)
                            }
                        }
                    )
                }
                .pointerInput(bitmap) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 5f)
                        scale = nextScale
                        offset = if (nextScale <= 1.01f) {
                            scale = 1f
                            Offset.Zero
                        } else {
                            clampOffset(offset + pan, nextScale)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "$word 大图预览",
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(0x55FFFFFF))
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭预览",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = if (scale > 1.05f) {
                    String.format(Locale.US, "%.1fx · 单指拖动 · 双击还原", scale)
                } else {
                    "双指缩放 · 双击放大 · 轻点退出"
                },
                color = Color(0x99FFFFFF),
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 22.dp)
            )
        }
    }
}
