package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.heifwriter.AvifWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.roundToInt

data class EncodedVisualImage(
    val bytes: ByteArray,
    val mimeType: String,   // "image/avif" 或降级兜底 "image/webp"
    val width: Int,
    val height: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EncodedVisualImage) return false
        return bytes.contentEquals(other.bytes) &&
            mimeType == other.mimeType &&
            width == other.width &&
            height == other.height
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + width
        result = 31 * result + height
        return result
    }
}

object VisualImageCodec {

    private const val MAX_LONG_EDGE_PX = 640
    private const val AVIF_QUALITY = 58
    private const val WEBP_FALLBACK_QUALITY = 75

    /**
     * 从相册 Uri 解码、等比缩放至长边 <= 640px（宽高均为偶数防 AV1 编码器对齐报错），
     * 在 Android 14+ (API 34+) 优先编码为 AVIF，异常或低版本平滑降级为 WEBP_LOSSY。
     */
    suspend fun encodeUriToVisualImage(
        context: Context,
        uri: Uri
    ): Result<EncodedVisualImage> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBitmap = decodeScaledBitmapFromUri(context, uri)
                ?: throw IllegalStateException("无法读取所选图片，请重新选择")
            try {
                val (targetW, targetH) = computeEvenTargetSize(rawBitmap.width, rawBitmap.height)
                val scaled = if (rawBitmap.width == targetW && rawBitmap.height == targetH) {
                    rawBitmap
                } else {
                    Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true)
                }
                try {
                    val avifBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        encodeAvifWithHeifWriter(context, scaled, AVIF_QUALITY)
                    } else {
                        null
                    }
                    if (avifBytes != null && avifBytes.isNotEmpty()) {
                        EncodedVisualImage(
                            bytes = avifBytes,
                            mimeType = "image/avif",
                            width = targetW,
                            height = targetH
                        )
                    } else {
                        val webpBytes = encodeWebpFallback(scaled, WEBP_FALLBACK_QUALITY)
                        EncodedVisualImage(
                            bytes = webpBytes,
                            mimeType = "image/webp",
                            width = targetW,
                            height = targetH
                        )
                    }
                } finally {
                    if (scaled !== rawBitmap) scaled.recycle()
                }
            } finally {
                rawBitmap.recycle()
            }
        }
    }

    /**
     * 解码相册 Uri 为适合弹窗预览的缩略图
     */
    suspend fun decodePreviewBitmapFromUri(
        context: Context,
        uri: Uri
    ): Bitmap? = withContext(Dispatchers.IO) {
        decodeScaledBitmapFromUri(context, uri)
    }

    /**
     * 从系统剪贴板读取图片并立即落盘到应用私有 cacheDir 临时文件（防止 content:// 临时读权限在保存前过期）。
     * 兼容相册/截图/浏览器/AI 应用复制的图片 URI、虚拟图片流及 data:image Base64 文本。
     */
    suspend fun extractClipboardImageToTempUri(context: Context): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: throw IllegalStateException("无法访问系统剪贴板")
            val clip = cm.primaryClip
                ?: throw IllegalStateException("剪贴板为空，请先复制图片")
            val desc = clip.description
            val clipHasImageMime = desc != null && (
                desc.hasMimeType("image/*") ||
                    (0 until desc.mimeTypeCount).any { desc.getMimeType(it).startsWith("image/", ignoreCase = true) }
                )

            // 1. 优先尝试读取剪贴板中的图片 URI（兼容普通流与虚拟图片流）
            for (i in 0 until clip.itemCount) {
                val uri = clip.getItemAt(i)?.uri ?: continue
                val resolverMime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
                val looksLikeImage = clipHasImageMime || resolverMime.startsWith("image/", ignoreCase = true)
                val tempFile = File(context.cacheDir, "clip_visual_${System.nanoTime()}.img")
                val copied = runCatching {
                    val stream = runCatching {
                        context.contentResolver.openTypedAssetFileDescriptor(uri, "image/*", null)?.createInputStream()
                    }.getOrNull() ?: context.contentResolver.openInputStream(uri)
                    if (stream != null) {
                        stream.use { input ->
                            tempFile.outputStream().use { out -> input.copyTo(out) }
                        }
                        tempFile.exists() && tempFile.length() > 32L
                    } else {
                        false
                    }
                }.getOrDefault(false)

                if (copied) {
                    val verified = decodeScaledBitmapFromUri(context, Uri.fromFile(tempFile))
                    if (verified != null) {
                        verified.recycle()
                        return@runCatching Uri.fromFile(tempFile)
                    }
                }
                runCatching { tempFile.delete() }
                if (looksLikeImage) {
                    throw IllegalStateException("系统限制了该剪贴板图片的读取权限，请先保存到相册后再选图")
                }
            }

            // 2. 兜底支持剪贴板中的 data:image/...;base64,... 文本
            for (i in 0 until clip.itemCount) {
                val txt = clip.getItemAt(i)?.text?.toString()?.trim().orEmpty()
                if (txt.startsWith("data:image/", ignoreCase = true) && txt.contains("base64,")) {
                    val b64 = txt.substringAfter("base64,").trim()
                    val rawBytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                    if (rawBytes != null && rawBytes.size > 32) {
                        val tempFile = File(context.cacheDir, "clip_visual_${System.nanoTime()}.img")
                        tempFile.writeBytes(rawBytes)
                        val verified = decodeScaledBitmapFromUri(context, Uri.fromFile(tempFile))
                        if (verified != null) {
                            verified.recycle()
                            return@runCatching Uri.fromFile(tempFile)
                        }
                        runCatching { tempFile.delete() }
                    }
                }
            }

            throw IllegalStateException("剪贴板中没有检测到图片（请先复制图片或从相册选择）")
        }
    }

    /**
     * 解码数据库中的 AVIF / WebP 字节流为 Compose 安全可用的软件 Bitmap
     */
    fun decodeVisualBytesToBitmap(bytes: ByteArray): Bitmap? {
        if (bytes.isEmpty()) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }
        return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
    }

    private fun decodeScaledBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val (tw, th) = computeEvenTargetSize(info.size.width, info.size.height)
                    decoder.setTargetSize(tw, th)
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }

    private fun computeEvenTargetSize(srcW: Int, srcH: Int): Pair<Int, Int> {
        val w = srcW.coerceAtLeast(2)
        val h = srcH.coerceAtLeast(2)
        val longEdge = maxOf(w, h)
        val scale = if (longEdge > MAX_LONG_EDGE_PX) {
            MAX_LONG_EDGE_PX.toFloat() / longEdge.toFloat()
        } else {
            1f
        }
        val evenW = ((w * scale).roundToInt().coerceAtLeast(2) / 2) * 2
        val evenH = ((h * scale).roundToInt().coerceAtLeast(2) / 2) * 2
        return evenW.coerceAtLeast(2) to evenH.coerceAtLeast(2)
    }

    private fun encodeAvifWithHeifWriter(
        context: Context,
        bitmap: Bitmap,
        quality: Int
    ): ByteArray? {
        val tempFile = File(context.cacheDir, "tmp_visual_${System.nanoTime()}.avif")
        return try {
            val writer = AvifWriter.Builder(
                tempFile.absolutePath,
                bitmap.width,
                bitmap.height,
                AvifWriter.INPUT_MODE_BITMAP
            )
                .setQuality(quality.coerceIn(30, 95))
                .setMaxImages(1)
                .build()
            try {
                writer.start()
                writer.addBitmap(bitmap)
                writer.stop(6000L)
            } finally {
                runCatching { writer.close() }
            }
            if (tempFile.exists() && tempFile.length() > 128L) {
                val bytes = tempFile.readBytes()
                // 校验解码可读性，避免个别 ROM 产出损坏 AVIF 容器
                val verify = decodeVisualBytesToBitmap(bytes)
                if (verify != null) {
                    verify.recycle()
                    bytes
                } else {
                    null
                }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    @Suppress("DEPRECATION")
    private fun encodeWebpFallback(bitmap: Bitmap, quality: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        bitmap.compress(format, quality, baos)
        return baos.toByteArray()
    }

    /**
     * 轻量原生 Markdown-lite 渲染器：支持 **加粗** 与 ==暖色高亮==，零 WebView 开销
     */
    fun parseCaptionMarkdown(
        raw: String,
        baseColor: Color,
        boldColor: Color,
        highlightBg: Color,
        highlightFg: Color
    ): AnnotatedString {
        if (raw.isBlank()) return AnnotatedString("")
        val pattern = Regex("""(\*\*(.+?)\*\*|==(.+?)==)""", setOf(RegexOption.DOT_MATCHES_ALL))
        return buildAnnotatedString {
            var lastIdx = 0
            for (match in pattern.findAll(raw)) {
                if (match.range.first > lastIdx) {
                    withStyle(SpanStyle(color = baseColor)) {
                        append(raw.substring(lastIdx, match.range.first))
                    }
                }
                val boldInner = match.groups[2]?.value
                val hlInner = match.groups[3]?.value
                when {
                    boldInner != null -> {
                        withStyle(SpanStyle(color = boldColor, fontWeight = FontWeight.ExtraBold)) {
                            append(boldInner)
                        }
                    }
                    hlInner != null -> {
                        withStyle(
                            SpanStyle(
                                color = highlightFg,
                                background = highlightBg,
                                fontWeight = FontWeight.Bold
                            )
                        ) {
                            append(hlInner)
                        }
                    }
                }
                lastIdx = match.range.last + 1
            }
            if (lastIdx < raw.length) {
                withStyle(SpanStyle(color = baseColor)) {
                    append(raw.substring(lastIdx))
                }
            }
        }
    }
}
