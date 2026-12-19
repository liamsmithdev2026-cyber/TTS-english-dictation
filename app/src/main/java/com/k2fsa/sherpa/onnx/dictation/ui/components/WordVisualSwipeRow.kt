package com.k2fsa.sherpa.onnx.dictation.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.geometry.Offset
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
import kotlin.math.exp

/**
 * 词表单行「从右往左滑(←)极简挤压展开图解 / 无图阻尼回弹」交互容器：
 * - 无图词条：左滑(←)跟手产生轻量橡皮筋阻力位移，松手瞬间干脆弹性回弹至原位，不展开任何额外 UI；
 * - 有图词条：左滑(←)将原词条丝滑缩小挤压到左侧（100% 沿用原词表字色与词性微标，零多余彩框），
 *             右侧无边框滑入 16:9 高清图解；右滑(→)弹性收回；点左侧发音、双击进词典、点图全屏双指缩放。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SwipeableWordVisualRow(
    wordItem: WordItem,
    hasVisual: Boolean,
    isExpanded: Boolean,
    isDark: Boolean,
    isPlaying: Boolean,
    inkPrimary: Color,
    inkSecondary: Color,
    borderColor: Color,
    goldColor: Color,
    onExpandedChange: (Boolean) -> Unit,
    onSpeakWord: () -> Unit,
    onPreviewFullScreen: (Bitmap, String) -> Unit,
    onOpenDetail: (() -> Unit)? = null,
    normalContent: @Composable () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    // 1. 无图词条：仅挂载极轻橡皮筋阻尼左滑回弹（不展开、不弹窗、零多余装饰）
    if (!hasVisual) {
        val bounceOffsetX = remember(wordItem.id) { Animatable(0f) }
        val maxBouncePx = with(density) { 36.dp.toPx() }
        val resistancePx = with(density) { 95.dp.toPx() }
        val touchSlopPx = with(density) { 10.dp.toPx() }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(wordItem.id, false) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var totalDx = 0f
                        var totalDy = 0f
                        var lockedHorizontal = false
                        var lockedVertical = false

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
                                        if (abs(totalDx) > abs(totalDy) * 1.2f && totalDx < 0f) {
                                            lockedHorizontal = true
                                        } else {
                                            lockedVertical = true
                                        }
                                    }
                                }

                                if (lockedHorizontal) {
                                    change.consume()
                                    val pull = (-totalDx).coerceAtLeast(0f)
                                    // 非线性橡皮筋阻尼：越往左拉越沉，最多平移 36dp
                                    val damped = -maxBouncePx * (1f - exp((-pull / resistancePx).toDouble()).toFloat())
                                    scope.launch { bounceOffsetX.snapTo(damped) }
                                }
                            }
                        } finally {
                            if (lockedHorizontal || bounceOffsetX.value != 0f) {
                                scope.launch {
                                    bounceOffsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = 0.62f,
                                            stiffness = 520f
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                .graphicsLayer {
                    translationX = bounceOffsetX.value
                }
        ) {
            normalContent()
        }
        return
    }

    // 2. 有图词条：丝滑跟手挤压 + 弹簧展开/收回
    val progress = remember(wordItem.id) { Animatable(if (isExpanded) 1f else 0f) }
    var isDragging by remember(wordItem.id) { mutableStateOf(false) }
    var measuredCollapsedHeightDp by remember(wordItem.id) { mutableStateOf(80.dp) }

    val expandSpring = remember {
        spring<Float>(
            dampingRatio = 0.78f,
            stiffness = 360f
        )
    }

    LaunchedEffect(isExpanded) {
        if (!isDragging) {
            progress.animateTo(
                targetValue = if (isExpanded) 1f else 0f,
                animationSpec = expandSpring
            )
        }
    }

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

    val dragDistancePx = with(density) { 170.dp.toPx() }
    val touchSlopPx = with(density) { 10.dp.toPx() }
    val quickFlickPx = with(density) { 40.dp.toPx() }
    val imagePlaceholderBg = if (isDark) Color(0xFF1F1E1C) else Color(0xFFEEEAE2)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(wordItem.id, true) {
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
                                    // 收起态仅响应从右往左滑(dx < 0)；展开态响应从左往右滑(dx > 0)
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
                                    animationSpec = expandSpring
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
            val padH = 16.dp
            val padV = lerp(0.dp, 12.dp, p)
            val gap = lerp(0.dp, 12.dp, p)
            val contentW = (fullW - padH * 2).coerceAtLeast(240.dp)
            val rightTargetW = (contentW - gap) * 0.65f
            val targetExpandedH = (rightTargetW * 9f / 16f).coerceIn(134.dp, 168.dp)

            val currentRightW = (rightTargetW * p).coerceAtLeast(0.dp)
            val currentLeftW = (contentW - currentRightW - gap * p).coerceAtLeast(92.dp)
            val currentHeight = lerp(measuredCollapsedHeightDp, targetExpandedH, p)

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = padH, vertical = padV)
                        .height(currentHeight),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 1. 左侧：完全沿用原版词表风格，仅紧凑缩小字号（零粉框、零橙框、零绿框、零背景卡片）
                    Box(
                        modifier = Modifier
                            .width(currentLeftW)
                            .fillMaxHeight()
                            .combinedClickable(
                                onClick = onSpeakWord,
                                onDoubleClick = onOpenDetail
                            ),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        val normalFade = (1f - p * 3.4f).coerceIn(0f, 1f)
                        if (normalFade > 0.01f) {
                            Box(modifier = Modifier.graphicsLayer { alpha = normalFade }) {
                                normalContent()
                            }
                        }

                        val compactAlpha = ((p - 0.14f) / 0.42f).coerceIn(0f, 1f)
                        if (compactAlpha > 0.01f) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        alpha = compactAlpha
                                        val sc = 0.96f + 0.04f * compactAlpha
                                        scaleX = sc
                                        scaleY = sc
                                    },
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = wordItem.word.trim(),
                                    color = if (isPlaying) goldColor else inkPrimary,
                                    fontSize = if (wordItem.word.length > 11) 13.sp else 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 18.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    posSegments.take(3).forEach { seg ->
                                        if (seg.pos.isNotBlank() || seg.meaning.isNotBlank()) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                if (seg.pos.isNotBlank()) {
                                                    seg.pos.split("/").filter { it.isNotBlank() }.take(2).forEach { tag ->
                                                        val (pillBg, pillFg) = resolveCompactPosPillColors(tag, isDark)
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.CenterVertically)
                                                                .clip(RoundedCornerShape(3.5.dp))
                                                                .background(pillBg)
                                                                .padding(horizontal = 4.dp, vertical = 0.5.dp)
                                                        ) {
                                                            Text(
                                                                text = tag,
                                                                fontFamily = FontFamily.Monospace,
                                                                color = pillFg,
                                                                fontSize = 9.5.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                }
                                                if (seg.meaning.isNotBlank()) {
                                                    Text(
                                                        text = seg.meaning,
                                                        color = inkSecondary,
                                                        fontSize = 11.5.sp,
                                                        lineHeight = 15.5.sp,
                                                        maxLines = 3,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (gap * p > 0.5.dp) {
                        Spacer(modifier = Modifier.width(gap * p))
                    }

                    // 2. 右侧：纯粹无边框圆角高清图（零黑框、零灰框、零右上角遮挡按钮；点图全屏放大，右滑收回）
                    if (currentRightW > 2.dp) {
                        val bmp = loadedBitmap
                        Box(
                            modifier = Modifier
                                .width(currentRightW)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    val sc = 0.90f + 0.10f * rawP.coerceIn(0f, 1.03f)
                                    scaleX = sc
                                    scaleY = sc
                                    translationX = (1f - p) * 24.dp.toPx()
                                    alpha = (p * 1.45f).coerceIn(0f, 1f)
                                }
                                .clip(RoundedCornerShape(12.dp))
                                .background(imagePlaceholderBg)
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
                            } else if (isLoadingImg) {
                                CircularProgressIndicator(
                                    color = goldColor,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = borderColor)
            }
        }
    }
}

/**
 * 与原版 MinimalDictionaryRow 完全一致的 5 色克制词性微标配色
 */
private fun resolveCompactPosPillColors(posTag: String, isDark: Boolean): Pair<Color, Color> {
    val p = posTag.trim().lowercase()
    return when {
        p.contains("phr") -> if (isDark) Color(0xFF271E29) to Color(0xFFBC8CC2) else Color(0xFFF3ECF4) to Color(0xFF764B7A)
        p.contains("adj") || p == "a." -> if (isDark) Color(0xFF1B2330) to Color(0xFF7FA3D6) else Color(0xFFEAF0F8) to Color(0xFF3A5A8C)
        p.contains("adv") || p == "ad." -> if (isDark) Color(0xFF2B2418) to Color(0xFFD8AC5E) else Color(0xFFF7F0E1) to Color(0xFF9A6B1F)
        p.startsWith("v") || p == "aux." -> if (isDark) Color(0xFF192922) to Color(0xFF6BB892) else Color(0xFFE8F3EE) to Color(0xFF2D6A4F)
        p == "n." -> if (isDark) Color(0xFF2D1D1B) to Color(0xFFE08275) else Color(0xFFF8ECEA) to Color(0xFFB24A3B)
        else -> if (isDark) Color(0xFF271E29) to Color(0xFFBC8CC2) else Color(0xFFF3ECF4) to Color(0xFF764B7A)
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
