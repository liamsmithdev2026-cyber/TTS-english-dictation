package com.k2fsa.sherpa.onnx.dictation.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.k2fsa.sherpa.onnx.R
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground

/**
 * 全屏柔和渐变背景：浅色模式直接加载 1:1 设计切图 bg_main_screen.png；深色模式保留夜间柔光底。
 */
@Composable
fun PastelAmbientBackground(
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    if (!isDark) {
        Image(
            painter = painterResource(id = R.drawable.bg_main_screen),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.fillMaxSize()
        )
    } else {
        val darkBaseColor = DarkBackground
        Canvas(modifier = modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            drawRect(color = darkBaseColor)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF28345C).copy(alpha = 0.45f), Color.Transparent),
                    center = Offset(w * 0.85f, h * 0.10f),
                    radius = w * 0.72f
                ),
                center = Offset(w * 0.85f, h * 0.10f),
                radius = w * 0.72f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF3A2442).copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(w * 0.15f, h * 0.18f),
                    radius = w * 0.60f
                ),
                center = Offset(w * 0.15f, h * 0.18f),
                radius = w * 0.60f
            )
        }
    }
}

/**
 * 顶部「听写」左侧声波 Logo (ic_header_waveform.png, 34dp × 34dp)
 */
@Composable
fun HeaderWaveformIcon(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.ic_header_waveform),
        contentDescription = "听写",
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .size(34.dp)
            .then(modifier)
    )
}

/**
 * 顶部右侧淡紫蓝流体声波装饰 (bg_header_wave.png, 220dp × 56dp 靠右对齐)
 */
@Composable
fun HeaderFluidWaveDecoration(
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = R.drawable.bg_header_wave),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        alpha = if (isDark) 0.45f else 1f,
        modifier = Modifier
            .width(220.dp)
            .height(56.dp)
            .then(modifier)
    )
}

/** 1. 「在学词书」左侧蓝色 3D 图标 (46dp × 46dp) */
@Composable
fun LearningBookBadge(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.ic_card_wordbook),
        contentDescription = "在学词书",
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .size(46.dp)
            .then(modifier)
    )
}

/** 2. 「错题导入」左侧紫色 3D 图标 (46dp × 46dp) */
@Composable
fun ErrorImportBadge(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.ic_card_wrong_import),
        contentDescription = "错题导入",
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .size(46.dp)
            .then(modifier)
    )
}

/** 3. 「错题集合」左侧蜜桃粉 3D 图标 (46dp × 46dp) */
@Composable
fun ErrorCollectionBadge(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.ic_card_wrong_collection),
        contentDescription = "错题集合",
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .size(46.dp)
            .then(modifier)
    )
}

/** 4. 「熟词终检」左侧金色盾牌徽章 (48dp × 48dp) */
@Composable
fun MasteryFinalCheckBadge(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.ic_card_mastered_check),
        contentDescription = "熟词终检",
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .size(48.dp)
            .then(modifier)
    )
}

/** 5. 「今日已学」左侧青色日历图标 (46dp × 46dp) */
@Composable
fun TodayLearnedBadge(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.ic_card_today_learned),
        contentDescription = "今日已学",
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .size(46.dp)
            .then(modifier)
    )
}

/** 6. 「全部已学」左侧绿色勾选图标 (46dp × 46dp) */
@Composable
fun AllLearnedBadge(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.ic_card_all_learned),
        contentDescription = "全部已学",
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .size(46.dp)
            .then(modifier)
    )
}

/** 1. 「在学词书」右侧 3D 翻开书本 (64dp × 64dp) */
@Composable
fun OpenBook3DIllustration(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.illus_wordbook_open),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .size(64.dp)
            .then(modifier)
    )
}

/** 2. 「错题导入」右侧 3D 紫色云上传 (64dp × 64dp) */
@Composable
fun CloudUpload3DIllustration(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.illus_wrong_import_cloud),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .size(64.dp)
            .then(modifier)
    )
}

/** 3. 「错题集合」右侧 3D 笔记本铅笔 (62dp × 62dp) */
@Composable
fun NotebookPencil3DIllustration(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.illus_wrong_collection_notepad),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .size(62.dp)
            .then(modifier)
    )
}

/** 4. 「熟词终检」右侧 3D 金色星星奖章 (62dp × 62dp) */
@Composable
fun GoldMedal3DIllustration(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.illus_mastered_medal),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .size(62.dp)
            .then(modifier)
    )
}

/**
 * 「在学词书」右侧数据胶囊下方迷你进度条（1 个蓝色短胶囊 + 3 个淡蓝小圆点）
 */
@Composable
fun LearningBookMiniProgress(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF4C8DF6), Color(0xFF2563EB))
                    )
                )
        )
        repeat(3) {
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF9AC2F9))
            )
        }
    }
}
