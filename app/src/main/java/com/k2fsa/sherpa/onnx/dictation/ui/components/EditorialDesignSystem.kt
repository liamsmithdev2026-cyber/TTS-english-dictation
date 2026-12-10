package com.k2fsa.sherpa.onnx.dictation.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialAccentGlow
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialEmerald
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialGoldBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialGoldSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSlate
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSurfaceDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGold
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldLight

@Composable
fun EditorialSubScreenHeader(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(CardBackground)
                .border(1.dp, CardBorder, CircleShape)
                .clickable { onBack() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                tint = TextPrimary,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = TextMuted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (trailing != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                content = trailing
            )
        }
    }
}

@Composable
fun EditorialCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    borderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val shape = RoundedCornerShape(20.dp)
    val resolvedBorder = borderColor ?: CardBorder
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isDark) 0.dp else 4.dp,
                shape = shape,
                ambientColor = Color(0x0818181B),
                spotColor = Color(0x0A18181B)
            )
            .clip(shape)
            .background(CardBackground)
            .border(1.dp, resolvedBorder, shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        content = content
    )
}

@Composable
fun ObsidianBannerCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val shape = RoundedCornerShape(22.dp)
    val bg = if (isDark) Color(0xFF1A1A1E) else EditorialSurfaceDark
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isDark) 0.dp else 12.dp,
                shape = shape,
                ambientColor = Color(0x26161618),
                spotColor = Color(0x26161618)
            )
            .clip(shape)
            .background(bg)
            .then(if (isDark) Modifier.border(1.dp, CardBorder, shape) else Modifier)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(EditorialAccentGlow.copy(alpha = 0.35f), Color.Transparent),
                        center = Offset(size.width - 28.dp.toPx(), 18.dp.toPx()),
                        radius = 140.dp.toPx()
                    ),
                    radius = 140.dp.toPx(),
                    center = Offset(size.width - 28.dp.toPx(), 18.dp.toPx())
                )
            }
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        content = content
    )
}

@Composable
fun EditorialObsidianButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val isDark = LocalAppColors.current.isDark
    val shape = RoundedCornerShape(14.dp)
    val bg = if (isDark) WarmGold else EditorialSurfaceDark
    val fg = if (isDark) EditorialSurfaceDark else EditorialInkOnDark
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (enabled) bg else bg.copy(alpha = 0.45f))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            leadingIcon()
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EditorialOatButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (enabled) CardHighlight else CardHighlight.copy(alpha = 0.5f))
            .border(1.dp, CardBorder, shape)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            leadingIcon()
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = if (enabled) TextPrimary else TextMuted,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EditorialGoldOutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val isDark = LocalAppColors.current.isDark
    val shape = RoundedCornerShape(14.dp)
    val bg = if (isDark) Color(0xFF282115) else EditorialGoldSoft
    val fg = if (isDark) WarmGoldLight else WarmGoldDark
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (enabled) bg else bg.copy(alpha = 0.5f))
            .border(1.dp, EditorialGoldBorder, shape)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EditorialGoldSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = WarmGold,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = if (isDark) Color(0xFF3A3835) else Color(0xFFD6D1C7),
            uncheckedBorderColor = Color.Transparent
        )
    )
}

@Composable
fun EditorialSegmentedBar(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalAppColors.current.isDark
    val trayShape = RoundedCornerShape(12.dp)
    val pillShape = RoundedCornerShape(9.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(trayShape)
            .background(CardHighlight)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        labels.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (selected) {
                            Modifier
                                .shadow(if (isDark) 0.dp else 2.dp, pillShape, ambientColor = Color(0x1218181B))
                                .clip(pillShape)
                                .background(CardBackground)
                        } else {
                            Modifier.clip(pillShape)
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelect(idx) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) TextPrimary else TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/* ==========================================================================
   DUAL-TONE VECTOR ICONS (ZERO EMOJIS)
   ========================================================================== */

@Composable
fun EditorialMicIcon(sizeDp: Int = 21) {
    val isDark = LocalAppColors.current.isDark
    val stroke = if (isDark) WarmGoldLight else WarmGoldDark
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.8.dp.toPx()
        drawRoundRect(
            color = WarmGold.copy(alpha = 0.25f),
            topLeft = Offset(w * 0.375f, h * 0.08f),
            size = Size(w * 0.25f, h * 0.46f),
            cornerRadius = CornerRadius(w * 0.125f, w * 0.125f)
        )
        drawRoundRect(
            color = stroke,
            topLeft = Offset(w * 0.375f, h * 0.08f),
            size = Size(w * 0.25f, h * 0.46f),
            cornerRadius = CornerRadius(w * 0.125f, w * 0.125f),
            style = Stroke(width = sw)
        )
        val arc = Path().apply {
            moveTo(w * 0.21f, h * 0.42f)
            cubicTo(w * 0.21f, h * 0.72f, w * 0.79f, h * 0.72f, w * 0.79f, h * 0.42f)
        }
        drawPath(arc, color = stroke, style = Stroke(width = sw, cap = StrokeCap.Round))
        drawLine(stroke, Offset(w * 0.50f, h * 0.68f), Offset(w * 0.50f, h * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(stroke, Offset(w * 0.33f, h * 0.88f), Offset(w * 0.67f, h * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
fun EditorialGlobeIcon(sizeDp: Int = 21) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.7.dp.toPx()
        drawCircle(color = EditorialEmerald.copy(alpha = 0.16f), radius = w * 0.375f, center = Offset(w / 2f, h / 2f))
        drawCircle(color = EditorialEmerald, radius = w * 0.375f, center = Offset(w / 2f, h / 2f), style = Stroke(width = sw))
        drawOval(
            color = EditorialEmerald,
            topLeft = Offset(w * 0.33f, h * 0.125f),
            size = Size(w * 0.34f, h * 0.75f),
            style = Stroke(width = 1.5.dp.toPx())
        )
        drawLine(EditorialEmerald, Offset(w * 0.125f, h * 0.50f), Offset(w * 0.875f, h * 0.50f), strokeWidth = 1.5.dp.toPx())
    }
}

@Composable
fun EditorialDatabaseIcon(sizeDp: Int = 21) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.7.dp.toPx()
        drawOval(color = EditorialSlate.copy(alpha = 0.22f), topLeft = Offset(w * 0.17f, h * 0.125f), size = Size(w * 0.66f, h * 0.25f))
        drawOval(color = EditorialSlate, topLeft = Offset(w * 0.17f, h * 0.125f), size = Size(w * 0.66f, h * 0.25f), style = Stroke(width = sw))
        val body1 = Path().apply {
            moveTo(w * 0.17f, h * 0.25f)
            lineTo(w * 0.17f, h * 0.75f)
            quadraticTo(w * 0.50f, h * 0.92f, w * 0.83f, h * 0.75f)
            lineTo(w * 0.83f, h * 0.25f)
        }
        drawPath(body1, color = EditorialSlate, style = Stroke(width = sw, join = StrokeJoin.Round))
        val mid = Path().apply {
            moveTo(w * 0.17f, h * 0.50f)
            quadraticTo(w * 0.50f, h * 0.67f, w * 0.83f, h * 0.50f)
        }
        drawPath(mid, color = EditorialSlate, style = Stroke(width = sw))
    }
}

@Composable
fun EditorialEyeIcon(sizeDp: Int = 20) {
    val isDark = LocalAppColors.current.isDark
    val stroke = if (isDark) EditorialInkOnDark else TextPrimary
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.7.dp.toPx()
        val eye = Path().apply {
            moveTo(w * 0.08f, h * 0.50f)
            quadraticTo(w * 0.50f, h * 0.16f, w * 0.92f, h * 0.50f)
            quadraticTo(w * 0.50f, h * 0.84f, w * 0.08f, h * 0.50f)
            close()
        }
        drawPath(eye, color = WarmGold.copy(alpha = 0.18f))
        drawPath(eye, color = stroke, style = Stroke(width = sw, join = StrokeJoin.Round))
        drawCircle(color = WarmGold, radius = w * 0.12f, center = Offset(w / 2f, h / 2f))
        drawCircle(color = stroke, radius = w * 0.12f, center = Offset(w / 2f, h / 2f), style = Stroke(width = 1.4.dp.toPx()))
    }
}

@Composable
fun EditorialCalendarIcon(sizeDp: Int = 20) {
    val isDark = LocalAppColors.current.isDark
    val stroke = if (isDark) EditorialInkOnDark else TextPrimary
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.7.dp.toPx()
        drawRoundRect(
            color = WarmGold.copy(alpha = 0.16f),
            topLeft = Offset(w * 0.125f, h * 0.17f),
            size = Size(w * 0.75f, h * 0.71f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        )
        drawRoundRect(
            color = stroke,
            topLeft = Offset(w * 0.125f, h * 0.17f),
            size = Size(w * 0.75f, h * 0.71f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = sw)
        )
        drawLine(stroke, Offset(w * 0.33f, h * 0.08f), Offset(w * 0.33f, h * 0.25f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(stroke, Offset(w * 0.67f, h * 0.08f), Offset(w * 0.67f, h * 0.25f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(stroke, Offset(w * 0.125f, h * 0.42f), Offset(w * 0.875f, h * 0.42f), strokeWidth = 1.5.dp.toPx())
    }
}

@Composable
fun EditorialClipboardIcon(sizeDp: Int = 20) {
    val isDark = LocalAppColors.current.isDark
    val stroke = if (isDark) EditorialInkOnDark else TextPrimary
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.7.dp.toPx()
        drawRoundRect(
            color = WarmGold.copy(alpha = 0.16f),
            topLeft = Offset(w * 0.21f, h * 0.17f),
            size = Size(w * 0.58f, h * 0.71f),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
        )
        drawRoundRect(
            color = stroke,
            topLeft = Offset(w * 0.21f, h * 0.17f),
            size = Size(w * 0.58f, h * 0.71f),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            style = Stroke(width = sw)
        )
        drawRoundRect(
            color = WarmGold,
            topLeft = Offset(w * 0.375f, h * 0.08f),
            size = Size(w * 0.25f, h * 0.15f),
            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
        )
        drawLine(stroke, Offset(w * 0.375f, h * 0.46f), Offset(w * 0.625f, h * 0.46f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
        drawLine(stroke, Offset(w * 0.375f, h * 0.625f), Offset(w * 0.54f, h * 0.625f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
fun EditorialDownloadIcon(sizeDp: Int = 18) {
    val isDark = LocalAppColors.current.isDark
    val stroke = if (isDark) EditorialInkOnDark else TextPrimary
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.8.dp.toPx()
        val tray = Path().apply {
            moveTo(w * 0.17f, h * 0.625f)
            lineTo(w * 0.17f, h * 0.75f)
            quadraticTo(w * 0.17f, h * 0.875f, w * 0.29f, h * 0.875f)
            lineTo(w * 0.71f, h * 0.875f)
            quadraticTo(w * 0.83f, h * 0.875f, w * 0.83f, h * 0.75f)
            lineTo(w * 0.83f, h * 0.625f)
        }
        drawPath(tray, color = stroke, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(WarmGold, Offset(w * 0.50f, h * 0.125f), Offset(w * 0.50f, h * 0.58f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        drawLine(WarmGold, Offset(w * 0.50f, h * 0.58f), Offset(w * 0.35f, h * 0.44f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        drawLine(WarmGold, Offset(w * 0.50f, h * 0.58f), Offset(w * 0.65f, h * 0.44f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
fun EditorialSlidersIcon(sizeDp: Int = 16) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.8.dp.toPx()
        drawLine(WarmGold, Offset(w * 0.17f, h * 0.875f), Offset(w * 0.17f, h * 0.58f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(WarmGold, Offset(w * 0.17f, h * 0.42f), Offset(w * 0.17f, h * 0.125f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(WarmGold, Offset(w * 0.50f, h * 0.875f), Offset(w * 0.50f, h * 0.50f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(WarmGold, Offset(w * 0.50f, h * 0.33f), Offset(w * 0.50f, h * 0.125f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(WarmGold, Offset(w * 0.83f, h * 0.875f), Offset(w * 0.83f, h * 0.67f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(WarmGold, Offset(w * 0.83f, h * 0.50f), Offset(w * 0.83f, h * 0.125f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}
