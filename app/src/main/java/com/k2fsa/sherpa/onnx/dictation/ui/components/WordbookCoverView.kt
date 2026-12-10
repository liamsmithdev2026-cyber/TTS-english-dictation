package com.k2fsa.sherpa.onnx.dictation.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import java.io.File

@Composable
fun WordbookCoverView(
    title: String,
    coverPath: String?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val cornerShape = RoundedCornerShape(14.dp)

    val bitmap = remember(coverPath) {
        if (!coverPath.isNullOrBlank()) {
            val file = File(coverPath)
            if (file.exists()) {
                try {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    var sample = 1
                    while (opts.outWidth / sample > 600 || opts.outHeight / sample > 800) {
                        sample *= 2
                    }
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                } catch (e: Throwable) {
                    null
                }
            } else null
        } else null
    }

    Box(
        modifier = modifier
            .aspectRatio(3f / 4f)
            .clip(cornerShape)
            .border(0.8.dp, Color(0xFF5E4928).copy(alpha = 0.35f), cornerShape)
            .then(
                if (onClick != null) Modifier.clickable { onClick() } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            // 优雅的轻奢黑金黑胶默认封面 (1:1 复刻参考图)
            DefaultGeometricCover(title = title)
        }
    }
}

@Composable
private fun DefaultGeometricCover(title: String) {
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 1. 底色渐变：深邃黑金向底部渐进
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF3B2C17),
                        Color(0xFF221A11),
                        Color(0xFF14110E)
                    ),
                    startY = 0f,
                    endY = h
                )
            )

            // 2. 右上角暖金色环境高光光晕
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFD6A455).copy(alpha = 0.5f), Color.Transparent),
                    center = Offset(w * 0.85f, h * 0.12f),
                    radius = w * 0.85f
                ),
                radius = w * 0.85f,
                center = Offset(w * 0.85f, h * 0.12f)
            )
        }

        // 3. 封面标题文字 (如 "雅思")
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        // 4. 底部 DICTATION 暖金胶囊徽章 (1:1 还原参考图)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF2A2013).copy(alpha = 0.95f))
                .border(0.6.dp, Color(0xFF6B532C), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = "DICTATION",
                color = Color(0xFFECCB92),
                fontSize = 8.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp
            )
        }
    }
}
