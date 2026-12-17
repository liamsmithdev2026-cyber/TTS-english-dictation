package com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private const val VIRTUAL_W = 420f
private const val VIRTUAL_H = 205f

private val COLOR_INDIGO = Color(0xFF4F46E5)
private val COLOR_INDIGO_AXIS = Color(0xFF6366F1)
private val COLOR_INDIGO_SOFT = Color(0xFF818CF8)
private val COLOR_CYAN = Color(0xFF06B6D4)
private val COLOR_EMERALD = Color(0xFF10B981)
private val COLOR_EMERALD_SOFT = Color(0xFF34D399)
private val COLOR_AMBER = Color(0xFFF59E0B)
private val COLOR_RED = Color(0xFFEF4444)
private val COLOR_SLATE = Color(0xFF64748B)

/**
 * 13 个英语时态 60fps 全硬件加速原生 Canvas 动态时序舞台（基于 420x205 虚拟坐标系等比映射）
 */
@Composable
internal fun TenseTimelineCanvas(
    spec: GrammarTenseSpec,
    replayTick: Int,
    onReplay: () -> Unit,
    palette: GrammarPalette
) {
    val infinite = rememberInfiniteTransition(label = "tenseTimelineInfinite")

    val waveFast by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 40f,
        animationSpec = infiniteRepeatable(tween(1250, easing = LinearEasing)),
        label = "waveFast"
    )
    val waveSlow by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 40f,
        animationSpec = infiniteRepeatable(tween(2100, easing = LinearEasing)),
        label = "waveSlow"
    )
    val dashPhase by infinite.animateFloat(
        initialValue = 32f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
        label = "dashPhase"
    )
    val ripple1 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(1800, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f))
        ),
        label = "ripple1"
    )
    val ripple2 = (ripple1 + 0.5f) % 1f
    val particleT by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing)),
        label = "particleT"
    )
    val nowHaloT by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "nowHaloT"
    )
    val bobOffset by infinite.animateFloat(
        initialValue = 0f,
        targetValue = -6f,
        animationSpec = infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bobOffset"
    )
    val arrowBlinkT by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "arrowBlinkT"
    )
    val rhythmT by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing)),
        label = "rhythmT"
    )

    val drawProgress = remember(spec.id, replayTick) { Animatable(0f) }
    LaunchedEffect(spec.id, replayTick) {
        drawProgress.snapTo(0f)
        drawProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(850, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f))
        )
    }

    val stageShape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(VIRTUAL_W / VIRTUAL_H)
            .clip(stageShape)
            .background(palette.stageCanvasBg)
            .border(1.dp, palette.borderLight, stageShape)
    ) {
        // 1. 底层 60fps 硬件加速动态时序 Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scale = size.width / VIRTUAL_W
            val sx: (Float) -> Float = { x -> x / VIRTUAL_W * size.width }
            val sy: (Float) -> Float = { y -> y / VIRTUAL_H * size.height }
            val sr: (Float) -> Float = { r -> r * scale }

            // 1.1 固定网格线
            val gridDash = PathEffect.dashPathEffect(floatArrayOf(sr(3f), sr(3f)), 0f)
            drawLine(
                color = palette.stageGridLine,
                start = Offset(sx(20f), sy(50f)),
                end = Offset(sx(400f), sy(50f)),
                strokeWidth = sr(1f),
                pathEffect = gridDash
            )
            drawLine(
                color = palette.stageGridLine,
                start = Offset(sx(20f), sy(90f)),
                end = Offset(sx(400f), sy(90f)),
                strokeWidth = sr(1f),
                pathEffect = gridDash
            )
            drawLine(
                color = palette.stageGridLine,
                start = Offset(sx(110f), sy(26f)),
                end = Offset(sx(110f), sy(156f)),
                strokeWidth = sr(1f),
                pathEffect = gridDash
            )
            drawLine(
                color = palette.stageGridLine,
                start = Offset(sx(310f), sy(26f)),
                end = Offset(sx(310f), sy(156f)),
                strokeWidth = sr(1f),
                pathEffect = gridDash
            )

            // 1.2 NOW 基准竖虚线
            drawLine(
                color = COLOR_INDIGO_AXIS.copy(alpha = 0.65f),
                start = Offset(sx(210f), sy(20f)),
                end = Offset(sx(210f), sy(158f)),
                strokeWidth = sr(1.5f),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(sr(4f), sr(3f)), 0f)
            )

            // 1.3 主横时间轴 + 右侧实心三角箭头
            drawLine(
                color = palette.stageAxisLine,
                start = Offset(sx(22f), sy(130f)),
                end = Offset(sx(394f), sy(130f)),
                strokeWidth = sr(2f),
                cap = StrokeCap.Round
            )
            val axisArrow = Path().apply {
                moveTo(sx(398f), sy(130f))
                lineTo(sx(390f), sy(125.5f))
                lineTo(sx(390f), sy(134.5f))
                close()
            }
            drawPath(path = axisArrow, color = palette.stageAxisLine)

            // 1.4 底部三节点 + NOW 呼吸光环
            drawCircle(
                color = palette.stageAxisLine,
                radius = sr(3.5f),
                center = Offset(sx(110f), sy(130f))
            )
            drawCircle(
                color = palette.stageAxisLine,
                radius = sr(3.5f),
                center = Offset(sx(310f), sy(130f))
            )
            drawCircle(
                color = COLOR_INDIGO.copy(alpha = (0.45f - 0.33f * nowHaloT).coerceIn(0f, 1f)),
                radius = sr(10f + 7f * nowHaloT),
                center = Offset(sx(210f), sy(130f))
            )
            drawGlowDot(
                center = Offset(sx(210f), sy(130f)),
                radius = sr(5f),
                fillColor = COLOR_INDIGO,
                strokeColor = Color.White,
                strokeWidth = sr(2f),
                glow = false
            )

            val flowBrush = Brush.horizontalGradient(
                colors = listOf(COLOR_INDIGO, COLOR_CYAN, COLOR_EMERALD),
                startX = sx(40f),
                endX = sx(360f)
            )
            val amberBrush = Brush.horizontalGradient(
                colors = listOf(COLOR_AMBER, COLOR_RED),
                startX = sx(80f),
                endX = sx(320f)
            )
            val futureFadeBrush = Brush.horizontalGradient(
                colors = listOf(COLOR_EMERALD.copy(alpha = 0.95f), COLOR_CYAN.copy(alpha = 0.15f)),
                startX = sx(216f),
                endX = sx(296f)
            )

            // 1.5 13 个时态独立精确动效分支
            when (spec.id) {
                GrammarTenseId.PRESENT_PERFECT_CONTINUOUS -> {
                    // 1) 过去起点发光锚点 + 扩散波纹 + 竖虚线
                    drawRippleRing(Offset(sx(96f), sy(96f)), ripple1, COLOR_INDIGO, sr)
                    drawGlowDot(Offset(sx(96f), sy(96f)), sr(5f), COLOR_INDIGO, Color.White, sr(2f), glow = true)
                    drawLine(
                        color = COLOR_INDIGO.copy(alpha = 0.7f),
                        start = Offset(sx(96f), sy(102f)),
                        end = Offset(sx(96f), sy(130f)),
                        strokeWidth = sr(1.5f),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(sr(3f), sr(2f)), 0f)
                    )

                    // 2) 过去起点 → NOW：软渐变底带 + 双层无缝流动正弦波
                    drawSoftFlowBand(96f, 82f, 114f, 28f, sx, sy, sr)
                    clipRect(left = sx(92f), top = sy(55f), right = sx(210f), bottom = sy(130f)) {
                        val subWave = buildSineWavePath(50f, 250f, 96f, 6.5f, 40f, waveSlow, sx, sy)
                        drawPath(
                            path = subWave,
                            color = COLOR_CYAN.copy(alpha = 0.45f),
                            style = Stroke(width = sr(2.2f), cap = StrokeCap.Round)
                        )
                        val mainWave = buildSineWavePath(50f, 250f, 96f, 10f, 40f, waveFast, sx, sy)
                        drawGlowPath(
                            path = mainWave,
                            brush = flowBrush,
                            strokeWidth = sr(3.6f),
                            glowColor = COLOR_CYAN
                        )
                    }

                    // 3 颗发光微粒沿正弦轨迹从过去持续滑向 NOW
                    val p1X = 96f + particleT * 114f
                    val p1Y = 96f - 10f * sin((p1X - 96f) * 2.0 * PI / 40.0).toFloat()
                    drawGlowDot(Offset(sx(p1X), sy(p1Y)), sr(3.5f), Color.White, COLOR_CYAN, sr(1.5f), glow = true)

                    val t2 = (particleT + 0.333f) % 1f
                    val p2X = 96f + t2 * 114f
                    val p2Y = 96f - 10f * sin((p2X - 96f) * 2.0 * PI / 40.0).toFloat()
                    drawGlowDot(Offset(sx(p2X), sy(p2Y)), sr(3.0f), COLOR_EMERALD_SOFT, Color.Transparent, 0f, glow = true)

                    val t3 = (particleT + 0.666f) % 1f
                    val p3X = 96f + t3 * 114f
                    val p3Y = 96f - 10f * sin((p3X - 96f) * 2.0 * PI / 40.0).toFloat()
                    drawGlowDot(Offset(sx(p3X), sy(p3Y)), sr(2.8f), COLOR_INDIGO_SOFT, Color.Transparent, 0f, glow = true)

                    // 3) 到达 NOW 节点：双层脉冲光环 + 强发光主点
                    drawRippleRing(Offset(sx(210f), sy(96f)), ripple1, COLOR_EMERALD, sr)
                    drawRippleRing(Offset(sx(210f), sy(96f)), ripple2, COLOR_CYAN, sr)
                    drawGlowDot(Offset(sx(210f), sy(96f)), sr(6.5f), COLOR_EMERALD, Color.White, sr(2f), glow = true)

                    // 4) 越过 NOW 向将来延伸：动态流动渐变虚线波浪 + 闪烁双前进箭头
                    val futureWave = buildSineWavePath(216f, 296f, 96f, 8f, 40f, 0f, sx, sy)
                    drawPath(
                        path = futureWave,
                        brush = futureFadeBrush,
                        style = Stroke(
                            width = sr(3.0f),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(sr(6f), sr(5f)), sr(dashPhase))
                        )
                    )
                    val dx = arrowBlinkT * 4f
                    val arrowAlpha = 0.35f + 0.65f * arrowBlinkT
                    val frontArrow = Path().apply {
                        moveTo(sx(294f + dx), sy(90f))
                        lineTo(sx(304f + dx), sy(96f))
                        lineTo(sx(294f + dx), sy(102f))
                    }
                    drawPath(
                        path = frontArrow,
                        color = COLOR_EMERALD.copy(alpha = arrowAlpha),
                        style = Stroke(width = sr(2.5f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    val backArrow = Path().apply {
                        moveTo(sx(303f + dx), sy(91f))
                        lineTo(sx(311f + dx), sy(96f))
                        lineTo(sx(303f + dx), sy(101f))
                    }
                    drawPath(
                        path = backArrow,
                        color = COLOR_CYAN.copy(alpha = arrowAlpha * 0.7f),
                        style = Stroke(width = sr(2.0f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                GrammarTenseId.PAST_PERFECT_CONTINUOUS -> {
                    drawGlowDot(Offset(sx(48f), sy(96f)), sr(4.5f), COLOR_INDIGO, Color.White, sr(1.5f), glow = false)
                    drawSoftFlowBand(48f, 83f, 82f, 26f, sx, sy, sr)
                    clipRect(left = sx(44f), top = sy(55f), right = sx(132f), bottom = sy(130f)) {
                        val wave = buildSineWavePath(20f, 170f, 96f, 9f, 40f, waveFast, sx, sy)
                        drawGlowPath(wave, flowBrush, sr(3.2f), COLOR_CYAN)
                    }
                    val px = 48f + particleT * 82f
                    val py = 96f - 9f * sin((px - 48f) * 2.0 * PI / 40.0).toFloat()
                    drawGlowDot(Offset(sx(px), sy(py)), sr(3.2f), Color.White, COLOR_INDIGO, sr(1.5f), glow = true)

                    drawRippleRing(Offset(sx(130f), sy(96f)), ripple1, COLOR_AMBER, sr)
                    drawGlowDot(Offset(sx(130f), sy(96f)), sr(5.5f), COLOR_AMBER, Color.White, sr(2f), glow = true)
                    drawLine(
                        color = COLOR_AMBER,
                        start = Offset(sx(130f), sy(102f)),
                        end = Offset(sx(130f), sy(130f)),
                        strokeWidth = sr(1.5f),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(sr(3f), sr(2f)), 0f)
                    )
                    drawLine(
                        color = COLOR_AMBER,
                        start = Offset(sx(136f), sy(96f)),
                        end = Offset(sx(164f), sy(96f)),
                        strokeWidth = sr(2.2f),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(sr(4f), sr(4f)), sr(dashPhase))
                    )
                }

                GrammarTenseId.FUTURE_PERFECT_CONTINUOUS -> {
                    drawGlowDot(Offset(sx(210f), sy(96f)), sr(5f), COLOR_INDIGO, Color.White, sr(1.8f), glow = false)
                    drawSoftFlowBand(210f, 83f, 114f, 26f, sx, sy, sr)
                    clipRect(left = sx(210f), top = sy(55f), right = sx(328f), bottom = sy(130f)) {
                        val wave = buildSineWavePath(170f, 368f, 96f, 9f, 40f, waveFast, sx, sy)
                        drawGlowPath(wave, flowBrush, sr(3.2f), COLOR_CYAN)
                    }
                    val px = 210f + particleT * 114f
                    val py = 96f - 9f * sin((px - 210f) * 2.0 * PI / 40.0).toFloat()
                    drawGlowDot(Offset(sx(px), sy(py)), sr(3.2f), Color.White, COLOR_EMERALD, sr(1.5f), glow = true)

                    drawRippleRing(Offset(sx(324f), sy(96f)), ripple1, COLOR_EMERALD, sr)
                    drawGlowDot(Offset(sx(324f), sy(96f)), sr(5.5f), COLOR_EMERALD, Color.White, sr(2f), glow = true)
                    drawLine(
                        color = COLOR_EMERALD,
                        start = Offset(sx(330f), sy(96f)),
                        end = Offset(sx(360f), sy(96f)),
                        strokeWidth = sr(2.2f),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(sr(4f), sr(4f)), sr(dashPhase))
                    )
                }

                GrammarTenseId.PRESENT_PERFECT -> {
                    drawGlowDot(Offset(sx(110f), sy(130f)), sr(5.5f), COLOR_INDIGO, Color.White, sr(2f), glow = false)
                    val p0 = Offset(sx(110f), sy(124f))
                    val p1 = Offset(sx(160f), sy(52f))
                    val p2 = Offset(sx(206f), sy(122f))
                    val arc = buildPartialQuadBezierPath(p0, p1, p2, drawProgress.value)
                    drawGlowPath(arc, flowBrush, sr(3.5f), COLOR_CYAN)
                    val pt = evalQuadBezier(p0, p1, p2, particleT)
                    drawGlowDot(pt, sr(4.5f), COLOR_EMERALD, Color.White, sr(1.5f), glow = true)
                    drawRippleRing(Offset(sx(210f), sy(130f)), ripple1, COLOR_EMERALD, sr)
                }

                GrammarTenseId.PAST_PERFECT -> {
                    drawGlowDot(Offset(sx(52f), sy(130f)), sr(5.5f), COLOR_INDIGO, Color.White, sr(2f), glow = false)
                    val p0 = Offset(sx(52f), sy(124f))
                    val p1 = Offset(sx(90f), sy(60f))
                    val p2 = Offset(sx(126f), sy(122f))
                    val arc = buildPartialQuadBezierPath(p0, p1, p2, drawProgress.value)
                    drawGlowPath(arc, flowBrush, sr(3.2f), COLOR_CYAN)
                    val pt = evalQuadBezier(p0, p1, p2, particleT)
                    drawGlowDot(pt, sr(4f), COLOR_EMERALD, Color.White, sr(1.5f), glow = true)
                    drawRippleRing(Offset(sx(130f), sy(130f)), ripple1, COLOR_AMBER, sr)
                    drawGlowDot(Offset(sx(130f), sy(130f)), sr(5f), COLOR_AMBER, Color.White, sr(1.5f), glow = false)
                }

                GrammarTenseId.FUTURE_PERFECT -> {
                    val p0 = Offset(sx(210f), sy(124f))
                    val p1 = Offset(sx(260f), sy(52f))
                    val p2 = Offset(sx(306f), sy(122f))
                    val arc = buildPartialQuadBezierPath(p0, p1, p2, 1f)
                    drawPath(
                        path = arc,
                        brush = flowBrush,
                        style = Stroke(
                            width = sr(3.2f),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(sr(6f), sr(4f)), sr(dashPhase))
                        )
                    )
                    val pt = evalQuadBezier(p0, p1, p2, particleT)
                    drawGlowDot(pt, sr(4.5f), COLOR_CYAN, Color.White, sr(1.5f), glow = true)
                    drawRippleRing(Offset(sx(310f), sy(130f)), ripple1, COLOR_EMERALD, sr)
                    drawGlowDot(Offset(sx(310f), sy(130f)), sr(5.5f), COLOR_EMERALD, Color.White, sr(2f), glow = true)
                }

                GrammarTenseId.PRESENT_CONTINUOUS -> {
                    drawSoftFlowBand(164f, 83f, 92f, 26f, sx, sy, sr)
                    clipRect(left = sx(164f), top = sy(55f), right = sx(256f), bottom = sy(130f)) {
                        val wave = buildSineWavePath(124f, 296f, 96f, 9.5f, 40f, waveFast, sx, sy)
                        drawGlowPath(wave, Brush.horizontalGradient(listOf(COLOR_CYAN, COLOR_CYAN)), sr(3.4f), COLOR_CYAN)
                    }
                    drawGlowDot(Offset(sx(210f), sy(96f + bobOffset)), sr(6.5f), COLOR_CYAN, Color.White, sr(2f), glow = true)
                }

                GrammarTenseId.PAST_CONTINUOUS -> {
                    drawSoftFlowBand(64f, 83f, 92f, 26f, sx, sy, sr)
                    clipRect(left = sx(64f), top = sy(55f), right = sx(156f), bottom = sy(130f)) {
                        val wave = buildSineWavePath(24f, 196f, 96f, 9f, 40f, waveFast, sx, sy)
                        drawGlowPath(wave, Brush.horizontalGradient(listOf(COLOR_CYAN, COLOR_CYAN)), sr(3.2f), COLOR_CYAN)
                    }
                    drawGlowDot(Offset(sx(110f), sy(96f + bobOffset)), sr(6f), COLOR_CYAN, Color.White, sr(2f), glow = true)
                }

                GrammarTenseId.FUTURE_CONTINUOUS -> {
                    drawSoftFlowBand(264f, 83f, 92f, 26f, sx, sy, sr)
                    clipRect(left = sx(264f), top = sy(55f), right = sx(356f), bottom = sy(130f)) {
                        val wave = buildSineWavePath(224f, 396f, 96f, 9f, 40f, waveFast, sx, sy)
                        drawGlowPath(wave, Brush.horizontalGradient(listOf(COLOR_CYAN, COLOR_CYAN)), sr(3.2f), COLOR_CYAN)
                    }
                    drawGlowDot(Offset(sx(310f), sy(96f + bobOffset)), sr(6f), COLOR_CYAN, Color.White, sr(2f), glow = true)
                }

                GrammarTenseId.SIMPLE_PRESENT -> {
                    drawLine(
                        color = COLOR_AMBER,
                        start = Offset(sx(65f), sy(96f)),
                        end = Offset(sx(355f), sy(96f)),
                        strokeWidth = sr(2f),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(sr(5f), sr(5f)), sr(dashPhase))
                    )
                    val xs = listOf(90f, 150f, 210f, 270f, 330f)
                    xs.forEachIndexed { idx, xPos ->
                        val phase = (rhythmT + idx * 0.17f) % 1f
                        val pulse = sin(PI * phase).toFloat()
                        val pulseSq = pulse * pulse
                        val baseR = if (idx == 2) 6.5f else 5f
                        val dynamicR = baseR * (1f + 0.45f * pulseSq)
                        val alpha = 0.55f + 0.45f * pulseSq
                        drawGlowDot(
                            center = Offset(sx(xPos), sy(96f)),
                            radius = sr(dynamicR),
                            fillColor = COLOR_AMBER.copy(alpha = alpha),
                            strokeColor = if (idx == 2) Color.White else Color.Transparent,
                            strokeWidth = if (idx == 2) sr(2f) else 0f,
                            glow = idx == 2
                        )
                    }
                }

                GrammarTenseId.SIMPLE_PAST -> {
                    val topY = 120f - 58f * drawProgress.value
                    drawLine(
                        color = COLOR_AMBER,
                        start = Offset(sx(110f), sy(120f)),
                        end = Offset(sx(110f), sy(topY)),
                        strokeWidth = sr(2f),
                        cap = StrokeCap.Round
                    )
                    drawRippleRing(Offset(sx(110f), sy(130f)), ripple1, COLOR_AMBER, sr)
                    drawRippleRing(Offset(sx(110f), sy(130f)), ripple2, COLOR_RED, sr)
                    drawGlowDot(Offset(sx(110f), sy(130f)), sr(6.5f), COLOR_AMBER, Color.White, sr(2f), glow = true)
                }

                GrammarTenseId.SIMPLE_FUTURE -> {
                    val p0 = Offset(sx(210f), sy(124f))
                    val p1 = Offset(sx(260f), sy(55f))
                    val p2 = Offset(sx(306f), sy(122f))
                    val arc = buildPartialQuadBezierPath(p0, p1, p2, 1f)
                    drawPath(
                        path = arc,
                        brush = amberBrush,
                        style = Stroke(
                            width = sr(3f),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(sr(6f), sr(4f)), sr(dashPhase))
                        )
                    )
                    val pt = evalQuadBezier(p0, p1, p2, particleT)
                    drawGlowDot(pt, sr(4.5f), COLOR_AMBER, Color.White, sr(1.5f), glow = true)
                    drawRippleRing(Offset(sx(310f), sy(130f)), ripple1, COLOR_AMBER, sr)
                    drawGlowDot(Offset(sx(310f), sy(130f)), sr(6f), COLOR_AMBER, Color.White, sr(2f), glow = true)
                }

                GrammarTenseId.PAST_FUTURE -> {
                    drawGlowDot(Offset(sx(84f), sy(130f)), sr(5f), COLOR_SLATE, Color.White, sr(1.5f), glow = false)
                    val p0 = Offset(sx(88f), sy(124f))
                    val p1 = Offset(sx(124f), sy(62f))
                    val p2 = Offset(sx(158f), sy(122f))
                    val arc = buildPartialQuadBezierPath(p0, p1, p2, 1f)
                    drawPath(
                        path = arc,
                        brush = amberBrush,
                        style = Stroke(
                            width = sr(3f),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(sr(5f), sr(4f)), sr(dashPhase))
                        )
                    )
                    val pt = evalQuadBezier(p0, p1, p2, particleT)
                    drawGlowDot(pt, sr(4f), COLOR_AMBER, Color.White, sr(1.5f), glow = true)
                    drawRippleRing(Offset(sx(162f), sy(130f)), ripple1, COLOR_AMBER, sr)
                    drawGlowDot(Offset(sx(162f), sy(130f)), sr(5.5f), COLOR_AMBER, Color.White, sr(2f), glow = true)
                }
            }
        }

        // 2. 中层高清原生文字叠加（顶部语义胶囊 + 底部三节点标签）
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            val marginPx = with(density) { 8.dp.roundToPx() }

            // 2.1 顶部语义胶囊（按 spec.stageBadgeCenterX / 420 居中定位并防左右越界）
            var badgeWidthPx by remember(spec.id) { mutableIntStateOf(0) }
            val desiredBadgeCenterX = (spec.stageBadgeCenterX / VIRTUAL_W * widthPx).roundToInt()
            val badgeX = if (badgeWidthPx > 0) {
                (desiredBadgeCenterX - badgeWidthPx / 2).coerceIn(marginPx, (widthPx.roundToInt() - badgeWidthPx - marginPx).coerceAtLeast(marginPx))
            } else {
                marginPx
            }
            val badgeY = (20f / VIRTUAL_H * heightPx).roundToInt()
            val badgeBorder = if (palette.isDark) {
                Color(spec.stageBadgeBorderHex).copy(alpha = 0.45f)
            } else {
                Color(spec.stageBadgeBorderHex)
            }
            val badgeTextColor = if (palette.isDark) {
                Color(0xFFE2E8F0)
            } else {
                Color(spec.stageBadgeTextHex)
            }
            val badgeBg = if (palette.isDark) Color(0xE61E293B) else Color(0xFAFFFFFF)

            Box(
                modifier = Modifier
                    .offset { IntOffset(badgeX, badgeY) }
                    .onSizeChanged { badgeWidthPx = it.width }
                    .clip(RoundedCornerShape(999.dp))
                    .background(badgeBg)
                    .border(1.dp, badgeBorder, RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = spec.stageBadgeText,
                    color = badgeTextColor,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            // 2.2 底部三节点标签：过去 Past (110) / 现在 NOW (210) / 将来 Future (310)
            val labelY = (158f / VIRTUAL_H * heightPx).roundToInt()
            var pastW by remember { mutableIntStateOf(0) }
            var nowW by remember { mutableIntStateOf(0) }
            var futureW by remember { mutableIntStateOf(0) }

            Text(
                text = "过去 Past",
                color = palette.textSecondary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .offset {
                        val cx = (110f / VIRTUAL_W * widthPx).roundToInt()
                        IntOffset((cx - pastW / 2).coerceAtLeast(marginPx), labelY + with(density) { 2.dp.roundToPx() })
                    }
                    .onSizeChanged { pastW = it.width }
            )

            Box(
                modifier = Modifier
                    .offset {
                        val cx = (210f / VIRTUAL_W * widthPx).roundToInt()
                        IntOffset((cx - nowW / 2).coerceAtLeast(marginPx), labelY)
                    }
                    .onSizeChanged { nowW = it.width }
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.indigoLight)
                    .border(1.dp, palette.indigo.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "现在 NOW",
                    color = palette.indigo,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }

            Text(
                text = "将来 Future",
                color = palette.textSecondary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .offset {
                        val cx = (310f / VIRTUAL_W * widthPx).roundToInt()
                        IntOffset((cx - futureW / 2).coerceAtLeast(marginPx), labelY + with(density) { 2.dp.roundToPx() })
                    }
                    .onSizeChanged { futureW = it.width }
            )
        }

        // 3. 右下角悬浮「重播动画」按钮
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (palette.isDark) Color(0xCC1E293B) else Color(0xE6FFFFFF))
                .border(1.dp, palette.borderLight, RoundedCornerShape(999.dp))
                .clickable { onReplay() }
                .padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "重播动画",
                tint = palette.indigo,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = "重播动画",
                color = palette.textPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

private fun DrawScope.drawGlowPath(
    path: Path,
    brush: Brush,
    strokeWidth: Float,
    glowColor: Color
) {
    drawPath(
        path = path,
        color = glowColor.copy(alpha = 0.15f),
        style = Stroke(width = strokeWidth * 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = path,
        color = glowColor.copy(alpha = 0.28f),
        style = Stroke(width = strokeWidth * 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = path,
        brush = brush,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawGlowDot(
    center: Offset,
    radius: Float,
    fillColor: Color,
    strokeColor: Color = Color.White,
    strokeWidth: Float = 2f,
    glow: Boolean = true
) {
    if (glow) {
        drawCircle(
            color = (if (fillColor == Color.White && strokeColor != Color.Transparent) strokeColor else fillColor).copy(alpha = 0.22f),
            radius = radius * 2.15f,
            center = center
        )
        drawCircle(
            color = (if (fillColor == Color.White && strokeColor != Color.Transparent) strokeColor else fillColor).copy(alpha = 0.36f),
            radius = radius * 1.45f,
            center = center
        )
    }
    drawCircle(
        color = fillColor,
        radius = radius,
        center = center
    )
    if (strokeWidth > 0f && strokeColor != Color.Transparent) {
        drawCircle(
            color = strokeColor,
            radius = radius,
            center = center,
            style = Stroke(width = strokeWidth)
        )
    }
}

private fun DrawScope.drawRippleRing(
    center: Offset,
    progress: Float,
    color: Color,
    sr: (Float) -> Float
) {
    val p = progress.coerceIn(0f, 1f)
    val radius = sr(6f + 20f * p)
    val stroke = sr(3f - 2.5f * p).coerceAtLeast(sr(0.5f))
    val alpha = ((1f - p) * 0.9f).coerceIn(0f, 1f)
    drawCircle(
        color = color.copy(alpha = alpha),
        radius = radius,
        center = center,
        style = Stroke(width = stroke)
    )
}

private fun buildSineWavePath(
    xStart: Float,
    xEnd: Float,
    yBase: Float,
    amp: Float,
    wavelength: Float,
    phaseShift: Float,
    sx: (Float) -> Float,
    sy: (Float) -> Float
): Path {
    val path = Path()
    var x = xStart
    var first = true
    while (x <= xEnd) {
        val y = yBase - amp * sin((x - phaseShift) * 2.0 * PI / wavelength).toFloat()
        if (first) {
            path.moveTo(sx(x), sy(y))
            first = false
        } else {
            path.lineTo(sx(x), sy(y))
        }
        x += 2f
    }
    return path
}

private fun evalQuadBezier(p0: Offset, p1: Offset, p2: Offset, t: Float): Offset {
    val u = 1f - t
    val x = u * u * p0.x + 2f * u * t * p1.x + t * t * p2.x
    val y = u * u * p0.y + 2f * u * t * p1.y + t * t * p2.y
    return Offset(x, y)
}

private fun buildPartialQuadBezierPath(
    p0: Offset,
    p1: Offset,
    p2: Offset,
    fraction: Float
): Path {
    val clamped = fraction.coerceIn(0f, 1f)
    val path = Path()
    if (clamped <= 0f) return path
    path.moveTo(p0.x, p0.y)
    var t = 0.02f
    while (t < clamped) {
        val pt = evalQuadBezier(p0, p1, p2, t)
        path.lineTo(pt.x, pt.y)
        t += 0.02f
    }
    val endPt = evalQuadBezier(p0, p1, p2, clamped)
    path.lineTo(endPt.x, endPt.y)
    return path
}

private fun DrawScope.drawSoftFlowBand(
    xStart: Float,
    yTop: Float,
    width: Float,
    height: Float,
    sx: (Float) -> Float,
    sy: (Float) -> Float,
    sr: (Float) -> Float
) {
    val left = sx(xStart)
    val right = sx(xStart + width)
    val top = sy(yTop)
    val h = sy(yTop + height) - top
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(
                COLOR_INDIGO.copy(alpha = 0.18f),
                COLOR_CYAN.copy(alpha = 0.32f),
                COLOR_EMERALD.copy(alpha = 0.22f)
            ),
            startX = left,
            endX = right
        ),
        topLeft = Offset(left, top),
        size = Size(right - left, h),
        cornerRadius = CornerRadius(sr(height / 2f), sr(height / 2f))
    )
}
