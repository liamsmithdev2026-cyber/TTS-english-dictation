package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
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
import java.io.InputStream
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

sealed interface ClipboardImageReadResult {
    data class Success(val tempFileUri: Uri) : ClipboardImageReadResult
    /** 剪贴板里确实有图片（如小米「关联设备复制的图片」），但系统拦截了后台直读，需通过输入法 commitContent 接收 */
    data class RequiresImePaste(val hint: String) : ClipboardImageReadResult
    data class Empty(val message: String) : ClipboardImageReadResult
}

object VisualImageCodec {

    private const val MAX_LONG_EDGE_PX = 1280
    private const val AVIF_QUALITY = 78
    private const val WEBP_FALLBACK_QUALITY = 85

    /**
     * 从相册/剪贴板 Uri 解码、等比缩放至长边 <= 1280px（16:9 即 1280×720，宽高均为偶数防 AV1 编码器对齐报错），
     * 在 Android 14+ (API 34+) 优先编码为 AVIF (Q78)，异常或低版本平滑降级为 WEBP_LOSSY (Q85)。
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
     * 在主线程读取 ClipData 后，于 IO 线程尝试直接提取剪贴板图片。
     * 若遇到 HyperOS 跨设备剪贴板或第三方 App 严格 URI 隔离，返回 RequiresImePaste 引导走输入法富媒体直贴。
     */
    suspend fun extractClipboardImageSmart(context: Context): ClipboardImageReadResult {
        val clip: ClipData? = withContext(Dispatchers.Main.immediate) {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.primaryClip
            }.getOrNull()
        }
        if (clip == null || clip.itemCount <= 0) {
            return ClipboardImageReadResult.Empty("剪贴板为空，请先复制图片或从相册选择")
        }

        return withContext(Dispatchers.IO) {
            val desc = clip.description
            val imageMimes = buildList {
                if (desc != null) {
                    for (idx in 0 until desc.mimeTypeCount) {
                        val m = desc.getMimeType(idx)
                        if (m.startsWith("image/", ignoreCase = true)) add(m)
                    }
                }
            }
            val clipHasImageMime = imageMimes.isNotEmpty() || (desc?.hasMimeType("image/*") == true)
            var hitPermissionRestrictedImage = false

            // 1. 尝试直读 ClipData 中的图片 URI（逐一尝试具体 MIME / 通配图片流 / 普通流 / ParcelFileDescriptor）
            for (i in 0 until clip.itemCount) {
                val item = clip.getItemAt(i) ?: continue
                val uri = item.uri ?: continue
                val resolverMime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
                val looksLikeImage = clipHasImageMime ||
                    resolverMime.startsWith("image/", ignoreCase = true) ||
                    uri.toString().contains("image", ignoreCase = true) ||
                    uri.toString().contains("photo", ignoreCase = true) ||
                    uri.toString().contains("media", ignoreCase = true) ||
                    uri.toString().contains("mirror", ignoreCase = true)

                val opened = openImageStreamBestEffort(context, uri, imageMimes + resolverMime)
                if (opened != null) {
                    val savedUri = copyStreamToVerifiedTempUri(context, opened)
                    if (savedUri != null) {
                        return@withContext ClipboardImageReadResult.Success(savedUri)
                    }
                } else if (looksLikeImage) {
                    hitPermissionRestrictedImage = true
                }
            }

            // 2. 兜底解析 HTML 中的 img data:image 或纯文本 data:image Base64
            for (i in 0 until clip.itemCount) {
                val item = clip.getItemAt(i) ?: continue
                val candidates = listOfNotNull(
                    item.htmlText?.let { extractImgSrcFromHtml(it) },
                    item.text?.toString()?.trim()
                )
                for (raw in candidates) {
                    if (raw.startsWith("data:image/", ignoreCase = true) && raw.contains("base64,")) {
                        val b64 = raw.substringAfter("base64,").trim()
                        val rawBytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                        if (rawBytes != null && rawBytes.size > 32) {
                            val savedUri = copyStreamToVerifiedTempUri(context, rawBytes.inputStream())
                            if (savedUri != null) {
                                return@withContext ClipboardImageReadResult.Success(savedUri)
                            }
                        }
                    } else if (raw.startsWith("content://", ignoreCase = true) || raw.startsWith("file://", ignoreCase = true)) {
                        val parsedUri = runCatching { Uri.parse(raw) }.getOrNull()
                        if (parsedUri != null) {
                            val opened = openImageStreamBestEffort(context, parsedUri, imageMimes)
                            if (opened != null) {
                                val savedUri = copyStreamToVerifiedTempUri(context, opened)
                                if (savedUri != null) {
                                    return@withContext ClipboardImageReadResult.Success(savedUri)
                                }
                            } else {
                                hitPermissionRestrictedImage = true
                            }
                        }
                    }
                }
            }

            if (hitPermissionRestrictedImage || clipHasImageMime) {
                ClipboardImageReadResult.RequiresImePaste(
                    "请点击输入法上方的「关联设备复制的图片」或剪贴板图片直接导入"
                )
            } else {
                ClipboardImageReadResult.Empty("未检测到可直接读取的图片，可点输入法剪贴板或从相册选择")
            }
        }
    }

    /**
     * 供 OnReceiveContentListener 在主线程回调瞬间同步打开流句柄（锁住 IME 临时 URI 权限），
     * 随后把流交给 copyStreamToVerifiedTempUri 在 IO 线程安全落盘。
     */
    fun openImageStreamBestEffort(
        context: Context,
        uri: Uri,
        preferredMimes: List<String> = emptyList()
    ): InputStream? {
        val resolver = context.contentResolver
        val mimesToTry = (preferredMimes.filter { it.startsWith("image/", ignoreCase = true) } + "image/*").distinct()
        for (mime in mimesToTry) {
            val typed = runCatching {
                resolver.openTypedAssetFileDescriptor(uri, mime, null)?.createInputStream()
            }.getOrNull()
            if (typed != null) return typed
        }
        val direct = runCatching { resolver.openInputStream(uri) }.getOrNull()
        if (direct != null) return direct
        return runCatching {
            val pfd = resolver.openFileDescriptor(uri, "r") ?: return@runCatching null
            ParcelFileDescriptor.AutoCloseInputStream(pfd)
        }.getOrNull()
    }

    suspend fun copyStreamToVerifiedTempUri(
        context: Context,
        inputStream: InputStream
    ): Uri? = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "clip_visual_${System.nanoTime()}.img")
        val ok = runCatching {
            inputStream.use { input ->
                tempFile.outputStream().use { out -> input.copyTo(out) }
            }
            if (!tempFile.exists() || tempFile.length() <= 32L) return@runCatching false
            val verified = decodeScaledBitmapFromUri(context, Uri.fromFile(tempFile))
            if (verified != null) {
                verified.recycle()
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (ok) {
            Uri.fromFile(tempFile)
        } else {
            runCatching { tempFile.delete() }
            null
        }
    }

    private fun extractImgSrcFromHtml(html: String): String? {
        val match = Regex("""<img[^>]+src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(html)
        return match?.groupValues?.getOrNull(1)?.trim()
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
                writer.stop(12000L)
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
