package com.k2fsa.sherpa.onnx.dictation.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * 翠绿色圆环大对勾完成态视觉特效 (居中偏右下半露出的大气视觉美感)
 */
@Composable
fun CompletionCheckmarkOverlay(
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        val w = size.width
        val h = size.height

        // 圆心放在右下角稍微往里一点 (w * 0.88f, h * 0.82f)，制造半露出的艺术美感
        val center = Offset(w * 0.88f, h * 0.82f)
        val outerRadius = h * 0.50f
        val innerRadius = h * 0.38f

        // 1. 底层微弱内发光同心圆环
        drawCircle(
            color = Color(0x3310B981),
            radius = outerRadius * 1.15f,
            center = center,
            style = Stroke(width = 3.dp.toPx())
        )

        // 2. 外层主圆环 (翠绿色 #10B981，线条粗细约 6.dp)
        drawCircle(
            color = Color(0xFF10B981),
            radius = outerRadius,
            center = center,
            style = Stroke(width = 5.5.dp.toPx())
        )

        // 3. 内部辅助同心细环
        drawCircle(
            color = Color(0x5500E676),
            radius = innerRadius,
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )

        // 4. 粗体大对勾 (颜色 #00E676 / #10B981，粗细 6.5.dp)
        val checkPath = Path().apply {
            val startX = center.x - outerRadius * 0.42f
            val startY = center.y + outerRadius * 0.02f

            val midX = center.x - outerRadius * 0.08f
            val midY = center.y + outerRadius * 0.36f

            val endX = center.x + outerRadius * 0.46f
            val endY = center.y - outerRadius * 0.32f

            moveTo(startX, startY)
            lineTo(midX, midY)
            lineTo(endX, endY)
        }

        drawPath(
            path = checkPath,
            color = Color(0xFF00E676),
            style = Stroke(
                width = 6.5.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
