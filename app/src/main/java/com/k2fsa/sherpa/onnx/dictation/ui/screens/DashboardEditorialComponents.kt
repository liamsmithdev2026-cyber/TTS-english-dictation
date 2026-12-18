package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.model.DashboardStats
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLog
import com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLogRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookTransferStats
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import java.io.File
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 瑞士 / 杂志编辑风扁平双模式配色 Token (白天·暖纸 / 黑天·暗夜)
 */
internal data class DashboardPalette(
    val isDark: Boolean,
    val pageBg: Color,
    val cardBg: Color,
    val cardSubtle: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val gold: Color,
    val goldFill: Color,
    val goldSoft: Color,
    val transferBg: Color,
    val transferBorder: Color,
    val checkinDoneBg: Color,
    val checkinDoneText: Color,
    val checkinTodayBg: Color,
    val checkinFutureBg: Color,
    val heroTextPrimary: Color,
    val heroTextSecondary: Color,
    val heroBtnBg: Color,
    val heroBtnBorder: Color,
    val heroTrackBg: Color,
    val heroCoverBorder: Color
)

@Composable
internal fun rememberDashboardPalette(): DashboardPalette {
    val isDark = LocalAppColors.current.isDark
    return remember(isDark) {
        if (isDark) {
            DashboardPalette(
                isDark = true,
                pageBg = Color(0xFF11100F),
                cardBg = Color(0xFF1B1A18),
                cardSubtle = Color(0xFF201E1C),
                border = Color(0xFF2B2926),
                textPrimary = Color(0xFFF5F2EC),
                textSecondary = Color(0xFF9E988E),
                textMuted = Color(0xFF6C675F),
                gold = Color(0xFFD29B3E),
                goldFill = Color(0xFFD29B3E),
                goldSoft = Color(0xFF282218),
                transferBg = Color(0xFF231E16),
                transferBorder = Color(0xFF3A3122),
                checkinDoneBg = Color(0xFF262420),
                checkinDoneText = Color(0xFF8E887E),
                checkinTodayBg = Color(0xFFB9832C),
                checkinFutureBg = Color(0xFF181715),
                heroTextPrimary = Color(0xFFF6F3EC),
                heroTextSecondary = Color(0xFFF6F3EC).copy(alpha = 0.78f),
                heroBtnBg = Color.White.copy(alpha = 0.14f),
                heroBtnBorder = Color.White.copy(alpha = 0.18f),
                heroTrackBg = Color.White.copy(alpha = 0.20f),
                heroCoverBorder = Color.White.copy(alpha = 0.24f)
            )
        } else {
            DashboardPalette(
                isDark = false,
                pageBg = Color(0xFFF6F3EE),
                cardBg = Color(0xFFFFFFFF),
                cardSubtle = Color(0xFFFBF9F5),
                border = Color(0xFFE7E2D9),
                textPrimary = Color(0xFF181715),
                textSecondary = Color(0xFF6E6A63),
                textMuted = Color(0xFF9C968C),
                gold = Color(0xFFB9832C),
                goldFill = Color(0xFFC48A2D),
                goldSoft = Color(0xFFF5EDE0),
                transferBg = Color(0xFFF4EDE1),
                transferBorder = Color(0xFFE5D8C1),
                checkinDoneBg = Color(0xFF181715),
                checkinDoneText = Color(0xFF9E988E),
                checkinTodayBg = Color(0xFFB9832C),
                checkinFutureBg = Color(0xFFEDE8DF),
                heroTextPrimary = Color(0xFF181715),
                heroTextSecondary = Color(0xFF4A463F),
                heroBtnBg = Color.White.copy(alpha = 0.68f),
                heroBtnBorder = Color(0xFF181715).copy(alpha = 0.12f),
                heroTrackBg = Color(0xFF181715).copy(alpha = 0.12f),
                heroCoverBorder = Color(0xFF181715).copy(alpha = 0.12f)
            )
        }
    }
}

private fun formatCommaNumber(value: Int): String {
    return NumberFormat.getNumberInstance(Locale.US).format(value)
}

/**
 * 构建用于 Android < API 31 的轻量级模糊 Bitmap 降级方案 (缩小后平滑放大 + 均值模糊)
 */
private fun createSoftBlurBitmap(source: Bitmap, targetWidth: Int = 48): Bitmap {
    val ratio = source.height.toFloat() / source.width.coerceAtLeast(1)
    val w = targetWidth.coerceAtLeast(16)
    val h = (w * ratio).toInt().coerceAtLeast(16)
    val tiny = Bitmap.createScaledBitmap(source, w, h, true)
    return Bitmap.createScaledBitmap(tiny, (w * 2), (h * 2), true)
}

private fun buildBrightnessSaturationMatrix(brightness: Float, saturation: Float): ColorMatrix {
    val satMatrix = ColorMatrix().apply { setToSaturation(saturation) }
    val scaleMatrix = ColorMatrix(
        floatArrayOf(
            brightness, 0f, 0f, 0f, 0f,
            0f, brightness, 0f, 0f, 0f,
            0f, 0f, brightness, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    satMatrix.timesAssign(scaleMatrix)
    return satMatrix
}

@Composable
internal fun ActiveWordbookHeroStage(
    allWordbooks: List<Wordbook>,
    pagerState: PagerState,
    transferStats: WordbookTransferStats?,
    onAddWordbook: () -> Unit,
    onOpenDetail: (Wordbook) -> Unit,
    onOpenManage: (Wordbook) -> Unit,
    onOpenUnits: (Wordbook) -> Unit,
    onOpenProgressOverview: (Wordbook) -> Unit,
    onOpenTransfer: () -> Unit,
    onOpenWordSearch: () -> Unit = {}
) {
    val palette = rememberDashboardPalette()
    val cardShape = RoundedCornerShape(24.dp)
    val displayIdx = if (allWordbooks.isNotEmpty()) pagerState.currentPage.coerceIn(0, allWordbooks.lastIndex) else 0
    val activeWb = allWordbooks.getOrNull(displayIdx)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 在学词书主卡 (圆角 24.dp, clipToBounds, 1.dp 细描边, 零内部页码切换器)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(palette.cardBg)
                .border(1.dp, palette.border, cardShape)
        ) {
            if (allWordbooks.isEmpty()) {
                EmptyWordbookHeroCard(
                    palette = palette,
                    onAddWordbook = onAddWordbook
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth()
                ) { pageIdx ->
                    val wb = allWordbooks[pageIdx]
                    HeroWordbookPageContent(
                        wb = wb,
                        palette = palette,
                        onAddWordbook = onAddWordbook,
                        onOpenDetail = { onOpenDetail(wb) },
                        onOpenManage = { onOpenManage(wb) },
                        onOpenUnits = { onOpenUnits(wb) },
                        onOpenProgressOverview = { onOpenProgressOverview(wb) },
                        onCoverClick = onOpenWordSearch
                    )
                }
            }
        }

        // 2. 词书转移栏条件显隐（强制要求真实已标熟率 >= 85% 且未学习 == 0，杜绝未标熟误弹）
        val st = transferStats?.takeIf { activeWb == null || it.wordbookId == activeWb.id }
        val transferBannerText: String? = when {
            st == null -> null
            st.isAllReadyToTransfer ->
                "已标熟 ${st.masteredPctText} · 剩 ${st.unmasteredCount} 词未标熟，可转入新词书"
            st.isWriteReadyToTransfer ->
                "听写轨已标熟 ${st.writeMasteredPctText} · 剩 ${st.writeUnmasteredCount} 词，可转入新词书"
            st.isReadReadyToTransfer ->
                "阅读轨已标熟 ${st.readMasteredPctText} · 剩 ${st.readActiveRemainingCount} 词，可转入新词书"
            else -> null
        }
        if (transferBannerText != null) {
            val transferShape = RoundedCornerShape(16.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(transferShape)
                    .background(palette.transferBg)
                    .border(1.dp, palette.transferBorder, transferShape)
                    .clickable { onOpenTransfer() }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        tint = palette.gold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = transferBannerText,
                        color = palette.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "去转移 →",
                    color = palette.gold,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun EmptyWordbookHeroCard(
    palette: DashboardPalette,
    onAddWordbook: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to palette.goldSoft.copy(alpha = 0.8f),
                    1f to palette.cardBg
                )
            )
            .clickable { onAddWordbook() }
            .padding(horizontal = 18.dp, vertical = 20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "在学词书",
                    color = palette.heroTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                FrostedSquarePlusButton(palette = palette, onClick = onAddWordbook)
            }
            Text(
                text = "还没有正在学习的词书",
                color = palette.heroTextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "点击右上角 + 导入自定义词书，即刻开启听写",
                color = palette.heroTextSecondary,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun HeroWordbookPageContent(
    wb: Wordbook,
    palette: DashboardPalette,
    onAddWordbook: () -> Unit,
    onOpenDetail: () -> Unit,
    onOpenManage: () -> Unit,
    onOpenUnits: () -> Unit,
    onOpenProgressOverview: () -> Unit,
    onCoverClick: () -> Unit = onOpenDetail
) {
    val coverBitmapState by produceState<Bitmap?>(initialValue = null, wb.coverUri) {
        value = withContext(Dispatchers.IO) {
            val path = wb.coverUri
            if (!path.isNullOrBlank()) {
                val f = File(path)
                if (f.exists()) runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull() else null
            } else {
                null
            }
        }
    }

    val blurFallbackBitmap = remember(coverBitmapState) {
        coverBitmapState?.let {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) createSoftBlurBitmap(it) else null
        }
    }

    val lightScrim = remember {
        Brush.verticalGradient(
            0.0f to Color(0xFFFFFDF9).copy(alpha = 0.28f),
            0.55f to Color(0xFFFFFCF7).copy(alpha = 0.58f),
            1.0f to Color(0xFFFFFBF5).copy(alpha = 0.78f)
        )
    }
    val darkScrim = remember {
        Brush.verticalGradient(
            0.0f to Color(0xFF161513).copy(alpha = 0.28f),
            1.0f to Color(0xFF12110F).copy(alpha = 0.62f)
        )
    }

    val colorFilter = remember(palette.isDark) {
        if (palette.isDark) {
            ColorFilter.colorMatrix(buildBrightnessSaturationMatrix(brightness = 0.92f, saturation = 1.15f))
        } else {
            ColorFilter.colorMatrix(buildBrightnessSaturationMatrix(brightness = 1.16f, saturation = 1.22f))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenDetail() }
    ) {
        // 1. 底层上半部分封面虚影 (Bitmap + 放大避免边缘露白 + blur 26.dp; 若无自定义封面则绘制暖金日光虚影底纹)
        val backdropBmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) coverBitmapState else blurFallbackBitmap
        if (backdropBmp != null) {
            val imageMod = Modifier
                .matchParentSize()
                .scale(1.24f)
                .let { mod ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) mod.blur(26.dp) else mod
                }
            Image(
                bitmap = backdropBmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                colorFilter = colorFilter,
                modifier = imageMod
            )
        } else {
            Canvas(modifier = Modifier.matchParentSize()) {
                val baseStart = if (palette.isDark) Color(0xFF3E2E19) else Color(0xFFF6DFB7)
                val baseMid = if (palette.isDark) Color(0xFF282016) else Color(0xFFF3E2C5)
                val baseEnd = if (palette.isDark) Color(0xFF1A1714) else Color(0xFFFAF6EE)
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(baseStart, baseMid, baseEnd),
                        start = Offset(size.width * 0.85f, 0f),
                        end = Offset(size.width * 0.15f, size.height)
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            if (palette.isDark) Color(0xFFD29B3E).copy(alpha = 0.28f) else Color(0xFFFFD485).copy(alpha = 0.65f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.78f, size.height * 0.14f),
                        radius = size.width * 0.68f
                    ),
                    center = Offset(size.width * 0.78f, size.height * 0.14f),
                    radius = size.width * 0.68f
                )
            }
        }

        // 2. 通透磨砂渐变遮罩 (白天严禁黑/褐色脏遮罩，黑天施加暗夜微光遮罩)
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(if (palette.isDark) darkScrim else lightScrim)
        )

        // 3. 前景内容层
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            // Top Header: 仅左侧 "在学词书" + 右侧毛玻璃 "+" 按钮 (卡片内部已彻底移除 < 1 / N >)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "在学词书",
                    color = palette.heroTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.5.sp
                )
                FrostedSquarePlusButton(palette = palette, onClick = onAddWordbook)
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Middle: 左侧放大封面 (96.dp x 128.dp, 3:4 比例) + 右侧书名与胶囊操作按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                WordbookPortraitCover(
                    wb = wb,
                    coverBitmap = coverBitmapState,
                    palette = palette,
                    onClick = onCoverClick
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = wb.title,
                        color = palette.heroTextPrimary,
                        fontSize = 21.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = "${wb.chapters.size} 章节 · ${wb.totalWords} 词",
                        color = palette.heroTextSecondary,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FrostedHeroActionPill(
                            text = "词书设置",
                            palette = palette,
                            onClick = onOpenManage
                        )
                        FrostedHeroActionPill(
                            text = "全部单元 ›",
                            palette = palette,
                            onClick = onOpenUnits
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Bottom Progress Bar (6.dp 高度, 填充色 #C48A2D / #D29B3E)
            val ratio = if (wb.totalWords > 0) (wb.learnedWords.toFloat() / wb.totalWords).coerceIn(0f, 1f) else 0f
            val animatedRatio by animateFloatAsState(
                targetValue = ratio,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                label = "heroProgress"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenProgressOverview() }
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "学习进度 ›",
                        color = palette.heroTextSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "已学 ${wb.learnedWords} / ${wb.totalWords}",
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        color = palette.heroTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.heroTrackBg)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(animatedRatio)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.goldFill)
                    )
                }
            }
        }
    }
}

@Composable
private fun FrostedSquarePlusButton(
    palette: DashboardPalette,
    onClick: () -> Unit
) {
    val btnShape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(btnShape)
            .background(palette.heroBtnBg)
            .border(1.dp, palette.heroBtnBorder, btnShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = "新增词书",
            tint = palette.heroTextPrimary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun FrostedHeroActionPill(
    text: String,
    palette: DashboardPalette,
    onClick: () -> Unit
) {
    val pillShape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .clip(pillShape)
            .background(palette.heroBtnBg)
            .border(1.dp, palette.heroBtnBorder, pillShape)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = palette.heroTextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun WordbookPortraitCover(
    wb: Wordbook,
    coverBitmap: Bitmap?,
    palette: DashboardPalette,
    onClick: () -> Unit
) {
    val coverShape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .width(96.dp)
            .height(128.dp)
            .clip(coverShape)
            .border(1.dp, palette.heroCoverBorder, coverShape)
            .clickable { onClick() }
    ) {
        if (coverBitmap != null) {
            Image(
                bitmap = coverBitmap.asImageBitmap(),
                contentDescription = wb.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // 默认杂志插画风格封面 (暖褐大地渐变 + 天体光斑)
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF7B5734), Color(0xFF654527), Color(0xFF54381E))
                    )
                )
                drawCircle(
                    color = Color(0xFFF4EDE1).copy(alpha = 0.30f),
                    radius = size.width * 0.22f,
                    center = Offset(size.width * 0.72f, size.height * 0.28f)
                )
                val ridgePath = Path().apply {
                    moveTo(0f, size.height * 0.68f)
                    quadraticTo(size.width * 0.45f, size.height * 0.50f, size.width, size.height * 0.64f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(ridgePath, color = Color(0xFF472F19).copy(alpha = 0.62f))
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = wb.title.take(6),
                        color = Color(0xFFF6EFE3),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "CORE SECTION",
                        color = Color(0xFFF6EFE3).copy(alpha = 0.68f),
                        fontSize = 7.sp,
                        letterSpacing = 0.6.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun EditorialStatsSection(
    stats: DashboardStats,
    onOpenOverview: () -> Unit
) {
    val palette = rememberDashboardPalette()
    val cardShape = RoundedCornerShape(18.dp)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Section Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "我的数据",
                color = palette.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "概览 ›",
                color = palette.gold,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { onOpenOverview() }
            )
        }

        // Top Symmetric 1:1 Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left: 今日学习&复习 (右上角彻底留白，删除书本图标)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 108.dp)
                    .clip(cardShape)
                    .background(palette.cardSubtle)
                    .border(1.dp, palette.border, cardShape)
                    .clickable { onOpenOverview() }
                    .padding(horizontal = 15.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "今日学习&复习",
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = formatCommaNumber(stats.todayLearnedCount),
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            color = palette.textPrimary,
                            fontSize = 30.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "词",
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }

                    // 右下角 5 根金色迷你柱状图
                    Row(
                        modifier = Modifier.padding(bottom = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.5.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        val barHeights = listOf(10.dp, 16.dp, 24.dp, 14.dp, 19.dp)
                        val barAlphas = listOf(0.45f, 0.72f, 1.0f, 0.58f, 0.35f)
                        barHeights.forEachIndexed { idx, h ->
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(h)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(palette.gold.copy(alpha = barAlphas[idx]))
                            )
                        }
                    }
                }
            }

            // Right: 今日总时长
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 108.dp)
                    .clip(cardShape)
                    .background(palette.cardBg)
                    .border(1.dp, palette.border, cardShape)
                    .clickable { onOpenOverview() }
                    .padding(horizontal = 15.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "今日总时长",
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                    DualToneStopwatchIcon(sizeDp = 18, strokeColor = palette.gold)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = formatCommaNumber(stats.todayDurationMinutes),
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        color = palette.textPrimary,
                        fontSize = 30.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "分",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }
        }

        // Bottom Symmetric Row (1:1)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CompactCumulativeStatCard(
                label = "累计学习",
                value = formatCommaNumber(stats.totalLearnedCount),
                unit = "词",
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = onOpenOverview,
                icon = { DualToneClipboardIcon(sizeDp = 17, strokeColor = palette.gold) }
            )
            CompactCumulativeStatCard(
                label = "累计时长",
                value = formatCommaNumber(stats.totalDurationMinutes),
                unit = "分",
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = onOpenOverview,
                icon = { DualToneHourglassIcon(sizeDp = 17, strokeColor = palette.gold) }
            )
        }
    }
}

@Composable
private fun CompactCumulativeStatCard(
    label: String,
    value: String,
    unit: String,
    palette: DashboardPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val cardShape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .clip(cardShape)
            .background(palette.cardBg)
            .border(1.dp, palette.border, cardShape)
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.goldSoft),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    color = palette.textPrimary,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = unit,
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(bottom = 1.dp)
                )
            }
        }
    }
}

@Composable
internal fun WeeklyCheckInSection(stats: DashboardStats) {
    val context = LocalContext.current
    val palette = rememberDashboardPalette()

    val dayLabels = remember { listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN") }
    val sdf = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }

    val weekDays = remember {
        val cal = Calendar.getInstance()
        val currentIdx = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        (0..6).map { idx ->
            val itemCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, idx - currentIdx) }
            Triple(
                dayLabels[idx],
                String.format(Locale.US, "%02d", itemCal.get(Calendar.DAY_OF_MONTH)),
                sdf.format(itemCal.time)
            ) to (idx == currentIdx)
        }
    }

    var logsMap by remember { mutableStateOf<Map<String, DailyStudyLog>>(emptyMap()) }
    var streakDays by remember { mutableIntStateOf(0) }

    LaunchedEffect(stats.todayLearnedCount, stats.todayDurationMinutes) {
        val startStr = weekDays.first().first.third
        val endStr = weekDays.last().first.third
        logsMap = DailyStudyLogRepository.getLogsForDateRange(context, startStr, endStr)
        streakDays = DailyStudyLogRepository.getConsecutiveStreakDays(context)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "本周打卡",
                color = palette.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.goldSoft)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "已连续 $streakDays 天",
                    color = palette.gold,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            weekDays.forEach { (info, isToday) ->
                val (dayLabel, dayNum, dateStr) = info
                val log = logsMap[dateStr]
                val isChecked = (log?.totalCount ?: 0) > 0 || (log?.studySeconds ?: 0) > 0
                val pillShape = RoundedCornerShape(20.dp)

                val bgModifier = when {
                    isToday && isChecked -> Modifier
                        .clip(pillShape)
                        .background(palette.checkinTodayBg)
                    isToday && !isChecked -> Modifier
                        .clip(pillShape)
                        .background(palette.goldSoft)
                        .border(1.dp, palette.gold, pillShape)
                    !isToday && isChecked -> Modifier
                        .clip(pillShape)
                        .background(palette.checkinDoneBg)
                    else -> Modifier
                        .clip(pillShape)
                        .background(palette.checkinFutureBg)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp)
                        .then(bgModifier)
                        .clickable {
                            val msg = if (isChecked && log != null) {
                                "$dayLabel ($dayNum 日) 已学习 ${log.totalCount} 词 · ${log.durationMinutes} 分钟"
                            } else {
                                "$dayLabel ($dayNum 日) 暂无打卡记录"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    val topText = if (isToday) "今" else dayLabel
                    val topColor = when {
                        isToday && isChecked -> Color.White
                        isToday && !isChecked -> palette.gold
                        !isToday && isChecked -> palette.checkinDoneText
                        else -> palette.textMuted
                    }
                    Text(
                        text = topText,
                        color = topColor,
                        fontSize = if (isToday) 11.sp else 9.5.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1
                    )

                    if (isChecked) {
                        Text(
                            text = "✓",
                            color = if (isToday) Color.White else palette.gold,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text(
                            text = dayNum,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            color = if (isToday) palette.gold else palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DualToneOpenBookIcon(sizeDp: Int, modifier: Modifier = Modifier) {
    val palette = rememberDashboardPalette()
    val strokeColor = palette.gold
    Canvas(modifier = modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = (sizeDp * 0.06f).dp.toPx().coerceAtLeast(1.5.dp.toPx())
        val leftPage = Path().apply {
            moveTo(w * 0.12f, h * 0.24f)
            quadraticTo(w * 0.12f, h * 0.16f, w * 0.22f, h * 0.16f)
            lineTo(w * 0.42f, h * 0.16f)
            quadraticTo(w * 0.50f, h * 0.16f, w * 0.50f, h * 0.26f)
            lineTo(w * 0.50f, h * 0.84f)
            quadraticTo(w * 0.48f, h * 0.76f, w * 0.40f, h * 0.76f)
            lineTo(w * 0.22f, h * 0.76f)
            quadraticTo(w * 0.12f, h * 0.76f, w * 0.12f, h * 0.66f)
            close()
        }
        val rightPage = Path().apply {
            moveTo(w * 0.88f, h * 0.24f)
            quadraticTo(w * 0.88f, h * 0.16f, w * 0.78f, h * 0.16f)
            lineTo(w * 0.58f, h * 0.16f)
            quadraticTo(w * 0.50f, h * 0.16f, w * 0.50f, h * 0.26f)
            lineTo(w * 0.50f, h * 0.84f)
            quadraticTo(w * 0.52f, h * 0.76f, w * 0.60f, h * 0.76f)
            lineTo(w * 0.78f, h * 0.76f)
            quadraticTo(w * 0.88f, h * 0.76f, w * 0.88f, h * 0.66f)
            close()
        }
        drawPath(leftPage, color = strokeColor.copy(alpha = 0.20f))
        drawPath(leftPage, color = strokeColor, style = Stroke(width = sw, join = StrokeJoin.Round))
        drawPath(rightPage, color = strokeColor.copy(alpha = 0.10f))
        drawPath(rightPage, color = strokeColor, style = Stroke(width = sw, join = StrokeJoin.Round))
    }
}

@Composable
private fun DualToneStopwatchIcon(sizeDp: Int, strokeColor: Color) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        val cx = w * 0.5f
        val cy = h * 0.56f
        val r = w * 0.31f
        drawCircle(color = strokeColor.copy(alpha = 0.16f), radius = r, center = Offset(cx, cy))
        drawCircle(color = strokeColor, radius = r, center = Offset(cx, cy), style = Stroke(width = sw))
        drawLine(strokeColor, Offset(w * 0.38f, h * 0.14f), Offset(w * 0.62f, h * 0.14f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(strokeColor, Offset(cx, h * 0.14f), Offset(cx, cy - r), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(strokeColor, Offset(cx, cy), Offset(cx + r * 0.45f, cy - r * 0.35f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun DualToneClipboardIcon(sizeDp: Int, strokeColor: Color) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        drawRoundRect(
            color = strokeColor.copy(alpha = 0.20f),
            topLeft = Offset(w * 0.20f, h * 0.17f),
            size = Size(w * 0.60f, h * 0.70f),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
        )
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset(w * 0.20f, h * 0.17f),
            size = Size(w * 0.60f, h * 0.70f),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            style = Stroke(width = sw)
        )
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset(w * 0.37f, h * 0.10f),
            size = Size(w * 0.26f, h * 0.12f),
            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
        )
        drawLine(strokeColor, Offset(w * 0.35f, h * 0.48f), Offset(w * 0.65f, h * 0.48f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(strokeColor, Offset(w * 0.35f, h * 0.64f), Offset(w * 0.55f, h * 0.64f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun DualToneHourglassIcon(sizeDp: Int, strokeColor: Color) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        drawLine(strokeColor, Offset(w * 0.25f, h * 0.14f), Offset(w * 0.75f, h * 0.14f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(strokeColor, Offset(w * 0.25f, h * 0.86f), Offset(w * 0.75f, h * 0.86f), strokeWidth = sw, cap = StrokeCap.Round)
        val topBulb = Path().apply {
            moveTo(w * 0.31f, h * 0.14f)
            lineTo(w * 0.31f, h * 0.28f)
            quadraticTo(w * 0.31f, h * 0.40f, w * 0.50f, h * 0.50f)
            quadraticTo(w * 0.69f, h * 0.40f, w * 0.69f, h * 0.28f)
            lineTo(w * 0.69f, h * 0.14f)
            close()
        }
        val botBulb = Path().apply {
            moveTo(w * 0.31f, h * 0.86f)
            lineTo(w * 0.31f, h * 0.72f)
            quadraticTo(w * 0.31f, h * 0.60f, w * 0.50f, h * 0.50f)
            quadraticTo(w * 0.69f, h * 0.60f, w * 0.69f, h * 0.72f)
            lineTo(w * 0.69f, h * 0.86f)
            close()
        }
        drawPath(topBulb, color = strokeColor.copy(alpha = 0.18f))
        drawPath(topBulb, color = strokeColor, style = Stroke(width = sw, join = StrokeJoin.Round))
        drawPath(botBulb, color = strokeColor.copy(alpha = 0.30f))
        drawPath(botBulb, color = strokeColor, style = Stroke(width = sw, join = StrokeJoin.Round))
    }
}
