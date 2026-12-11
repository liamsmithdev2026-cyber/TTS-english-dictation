package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.charset.Charset
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

enum class ModelArchitecture(val displayName: String, val badge: String) {
    VITS_PIPER("VITS / Piper 离线模型", "Piper"),
    KOKORO("Kokoro 离线模型", "Kokoro"),
    MATCHA("Matcha 声学模型", "Matcha"),
    PYTORCH_WEIGHTS("PyTorch 模型权重 (.pth / .pt)", "PyTorch (.pth)"),
    INCOMPLETE("模型组件缺失", "缺失组件"),
    UNKNOWN("未知模型架构", "Custom")
}

enum class DetectedArchiveFormat {
    ZIP,
    TAR_BZ2,
    TAR_GZ,
    TAR,
    UNSUPPORTED_ARCHIVE,
    SINGLE_FILE
}

data class OnnxModelMetadata(
    val isPyTorchArchive: Boolean = false,
    val isKokoro: Boolean = false,
    val isKokoroEnV019: Boolean = false,
    val hasNonV019Version: Boolean = false,
    val isPiperOrVits: Boolean = false,
    val isMatcha: Boolean = false,
    val suggestedFolderName: String? = null
)

data class ScannedModel(
    val folderName: String,
    val displayName: String,
    val modelType: ModelArchitecture,
    val isExternal: Boolean,
    val absolutePath: String, // 应用内部私有模型文件夹根目录绝对路径
    val sizeBytes: Long,
    val speakerCount: Int = 1,
    val isInternalPrivate: Boolean = true,
    // 关键核心组件绝对路径 (通过深度最多 5 层的递归探测获得)
    val mainOnnxPath: String = "",
    val tokensPath: String = "",
    val voicesPath: String = "",
    val dataDirPath: String = "",
    val lexiconPath: String = "",
    val acousticModelPath: String = "",
    val vocoderPath: String = "",
    val speakerEncoderPath: String = "",
    val supportsVoiceCloning: Boolean = false,
    // 诊断与可用性状态
    val isUsable: Boolean = true,
    val detectedFilesSummary: List<String> = emptyList(),
    val diagnosticMessage: String = ""
)

data class ImportProgressState(
    val isImporting: Boolean = false,
    val title: String = "",
    val currentFileName: String = "",
    val progress: Float = 0f,
    val processedBytes: Long = 0L,
    val totalBytes: Long = 0L
)

private class CountingInputStream(input: InputStream) : FilterInputStream(input) {
    @Volatile
    var bytesRead: Long = 0L
        private set

    override fun read(): Int {
        val b = super.read()
        if (b != -1) bytesRead++
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val n = super.read(b, off, len)
        if (n > 0) bytesRead += n
        return n
    }
}

object ModelDirectoryInspector {
    private const val TAG = "ModelDirectoryInspector"
    const val BUILTIN_MODEL_FOLDER = "kokoro-en-v0_19"

    private const val INTERNAL_MODELS_DIR_NAME = "tts_models"
    private const val SHARED_DIR_NAME = ".shared"
    private const val STAGING_PREFIX = ".staging_"

    private const val ASSET_LEXICON_GZ = "kokoro_companions/lexicon_en_us.gzbin"
    private const val ASSET_KOKORO_TOKENS = "kokoro_companions/tokens.txt"
    private const val ASSET_KOKORO_VOICES = "kokoro_companions/voices.bin"

    private const val IO_BUFFER_SIZE = 256 * 1024
    private const val PROGRESS_THROTTLE_MS = 150L
    private const val ONNX_TAIL_SCAN_BYTES = 64 * 1024

    // Kokoro 官方模型下载直链常量
    const val KOKORO_OFFICIAL_URL = "https://github.com/k2fsa/sherpa-onnx/releases/download/tts-models/kokoro-en-v0_19.tar.bz2"
    const val KOKORO_FAST_MIRROR_URL = "https://hf-mirror.com/csukuangfj/kokoro-en-v0_19/resolve/main/kokoro-en-v0_19.tar.bz2"

    private val _importProgress = MutableStateFlow(ImportProgressState())
    val importProgress: StateFlow<ImportProgressState> = _importProgress.asStateFlow()

    private val migrationMutex = Mutex()
    @Volatile
    private var legacyMigrationDone = false

    /**
     * 获取应用内部私有模型根目录: /data/user/0/<package>/files/tts_models/
     * 绝不暴露在公共存储或 Android/data 下，防清理软件误删，I/O 性能最高
     */
    fun getInternalModelsDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, INTERNAL_MODELS_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    /**
     * 兼容旧方法名：统一重定向至应用内部私有高速存储目录
     */
    fun getExternalModelsDir(context: Context): File = getInternalModelsDir(context)

    private fun getLegacyExternalModelsDir(context: Context): File? {
        return runCatching {
            context.applicationContext.getExternalFilesDir(null)?.let { File(it, "models") }
        }.getOrNull()
    }

    /**
     * 仅从应用内部私有存储解析模型目录（绝不挂载外部 /sdcard/Download 或 Android/data 目录）
     */
    fun resolveModelDirectory(context: Context, folderNameOrPath: String): File? {
        if (folderNameOrPath.isBlank()) return null

        val internalRoot = getInternalModelsDir(context)
        val internalCanonical = runCatching { internalRoot.canonicalPath }.getOrNull() ?: return null

        val candidate = File(folderNameOrPath)
        val target = if (candidate.isAbsolute) {
            val candCanonical = runCatching { candidate.canonicalPath }.getOrNull()
            if (candCanonical != null &&
                candCanonical.startsWith(internalCanonical + File.separator) &&
                !candidate.name.startsWith(".") &&
                candidate.exists() &&
                candidate.isDirectory
            ) {
                candidate
            } else {
                val cleanName = candidate.name
                if (cleanName.isBlank() || cleanName.startsWith(".")) null
                else File(internalRoot, cleanName)
            }
        } else {
            val cleanName = folderNameOrPath.trim()
            if (cleanName.startsWith(".") || cleanName.contains("/") || cleanName.contains("\\")) {
                null
            } else {
                File(internalRoot, cleanName)
            }
        } ?: return null

        val targetCanonical = runCatching { target.canonicalPath }.getOrNull() ?: return null
        if (!targetCanonical.startsWith(internalCanonical + File.separator)) return null
        return if (target.exists() && target.isDirectory) target else null
    }

    /**
     * 格式化字节大小
     */
    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB")
        val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt().coerceIn(0, units.size - 1)
        val formatted = String.format(Locale.US, "%.1f", bytes / Math.pow(1024.0, digitGroups.toDouble()))
        return "$formatted ${units[digitGroups]}"
    }

    /**
     * 确保全局高精度 English Lexicon 词典提取就绪（从 assets/lexicon_en_us.txt.gz 解压至内部私有共享目录）
     */
    fun ensureEnglishLexiconExtracted(context: Context): String {
        val sharedDir = File(getInternalModelsDir(context), SHARED_DIR_NAME)
        if (!sharedDir.exists()) sharedDir.mkdirs()
        val destFile = File(sharedDir, "lexicon-en-us.txt")
        if (destFile.exists() && destFile.length() > 100_000L) {
            return destFile.absolutePath
        }
        return extractBundledLexiconAtomically(context, destFile) ?: ""
    }

    private fun extractBundledLexiconAtomically(context: Context, destFile: File): String? {
        return extractGzipAssetAtomically(context, ASSET_LEXICON_GZ, destFile)
            ?: copyPlainAssetAtomically(context, "lexicon_en_us.txt", destFile)
    }

    private fun extractGzipAssetAtomically(context: Context, assetName: String, destFile: File): String? {
        return try {
            destFile.parentFile?.mkdirs()
            val tmpFile = File(destFile.parentFile, ".${destFile.name}.tmp_${System.currentTimeMillis()}")
            context.assets.open(assetName).use { raw ->
                GZIPInputStream(BufferedInputStream(raw, IO_BUFFER_SIZE), IO_BUFFER_SIZE).use { gzis ->
                    FileOutputStream(tmpFile).use { fos ->
                        val buf = ByteArray(IO_BUFFER_SIZE)
                        var read: Int
                        while (gzis.read(buf).also { read = it } != -1) {
                            fos.write(buf, 0, read)
                        }
                    }
                }
            }
            if (destFile.exists()) destFile.delete()
            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
                tmpFile.delete()
            }
            if (destFile.exists() && destFile.length() > 0L) destFile.absolutePath else null
        } catch (e: Exception) {
            Log.e(TAG, "Failed to extract gzip asset $assetName to ${destFile.absolutePath}", e)
            null
        }
    }

    private fun copyPlainAssetAtomically(context: Context, assetName: String, destFile: File): String? {
        return try {
            destFile.parentFile?.mkdirs()
            val tmpFile = File(destFile.parentFile, ".${destFile.name}.tmp_${System.currentTimeMillis()}")
            context.assets.open(assetName).use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buf = ByteArray(IO_BUFFER_SIZE)
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        output.write(buf, 0, read)
                    }
                }
            }
            if (destFile.exists()) destFile.delete()
            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
                tmpFile.delete()
            }
            if (destFile.exists() && destFile.length() > 0L) destFile.absolutePath else null
        } catch (e: Exception) {
            Log.e(TAG, "Failed to copy asset $assetName to ${destFile.absolutePath}", e)
            null
        }
    }

    /**
     * 为 Kokoro 等模型自动补全内置轻量配套组件（tokens.txt / voices.bin / lexicon-en-us.txt）
     */
    fun autoCompleteModelCompanions(context: Context, modelDir: File) {
        if (!modelDir.exists() || !modelDir.isDirectory) return
        val scanned = findModelCoreFiles(modelDir)
        if (scanned.mainOnnxPath.isBlank()) return

        val onnxFile = File(scanned.mainOnnxPath)
        if (!onnxFile.exists() || !onnxFile.isFile) return
        val meta = inspectOnnxMetadata(onnxFile)
        if (meta.isPyTorchArchive) return

        val isLikelyKokoro = meta.isKokoro ||
            scanned.modelType == ModelArchitecture.KOKORO ||
            (onnxFile.length() > 200L * 1024 * 1024 &&
                (modelDir.name.contains("kokoro", ignoreCase = true) ||
                    onnxFile.name.equals("model.onnx", ignoreCase = true)))

        if (!isLikelyKokoro) return

        val targetDir = onnxFile.parentFile ?: modelDir

        if (scanned.tokensPath.isBlank()) {
            val tokensDest = File(targetDir, "tokens.txt")
            if (!tokensDest.exists() || tokensDest.length() == 0L) {
                copyPlainAssetAtomically(context, ASSET_KOKORO_TOKENS, tokensDest)
            }
        }

        if (scanned.voicesPath.isBlank() && (meta.isKokoroEnV019 || !meta.hasNonV019Version)) {
            val voicesDest = File(targetDir, "voices.bin")
            if (!voicesDest.exists() || voicesDest.length() == 0L) {
                copyPlainAssetAtomically(context, ASSET_KOKORO_VOICES, voicesDest)
            }
        }

        if (scanned.lexiconPath.isBlank()) {
            val lexDest = File(targetDir, "lexicon-en-us.txt")
            if (!lexDest.exists() || lexDest.length() == 0L) {
                extractBundledLexiconAtomically(context, lexDest)
            }
        }
    }

    /**
     * 将旧版外部目录 (/sdcard/Android/data/.../files/models/) 中的模型自动修复并迁移到应用内部私有存储
     */
    suspend fun migrateLegacyExternalModelsIfNeeded(context: Context) = withContext(Dispatchers.IO) {
        migrationMutex.withLock {
            val internalRoot = getInternalModelsDir(context)

            // 清理意外残留的临时 staging 目录
            internalRoot.listFiles { f -> f.isDirectory && f.name.startsWith(STAGING_PREFIX) }?.forEach {
                runCatching { it.deleteRecursively() }
            }

            if (legacyMigrationDone) return@withLock

            val legacyDir = getLegacyExternalModelsDir(context)
            if (legacyDir == null || !legacyDir.exists() || !legacyDir.isDirectory) {
                legacyMigrationDone = true
                return@withLock
            }

            try {
                // 处理旧版散落在 models/ 根目录的单独模型文件
                val looseFiles = legacyDir.listFiles { f ->
                    f.isFile && !f.name.startsWith(".") &&
                        (f.name.endsWith(".onnx", true) || f.name.endsWith(".pth", true) || f.name.endsWith(".pt", true))
                } ?: emptyArray()

                for (file in looseFiles) {
                    val staging = createStagingDir(internalRoot)
                    try {
                        val stagedFile = File(staging, sanitizePathSegment(file.name))
                        copyFileStream(file, stagedFile)
                        val desiredName = if (file.name.endsWith(".onnx", true)) {
                            val meta = inspectOnnxMetadata(stagedFile)
                            meta.suggestedFolderName ?: sanitizeFolderName(file.nameWithoutExtension)
                        } else {
                            sanitizeFolderName(file.nameWithoutExtension)
                        }
                        autoCompleteModelCompanions(context, staging)
                        val targetDir = File(internalRoot, desiredName)
                        if (!targetDir.exists() || !findModelCoreFiles(targetDir).isUsable) {
                            commitNormalizedDirToTarget(staging, internalRoot, desiredName)
                        }
                        if (targetDir.exists() && targetDir.isDirectory) {
                            file.delete()
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to migrate legacy loose file ${file.name}", e)
                    } finally {
                        if (staging.exists()) staging.deleteRecursively()
                    }
                }

                // 迁移旧版外部子目录到内部私有目录
                val legacySubDirs = legacyDir.listFiles { f -> f.isDirectory && !f.name.startsWith(".") } ?: emptyArray()
                for (sub in legacySubDirs) {
                    val staging = createStagingDir(internalRoot)
                    try {
                        copyDirectoryRecursively(sub, staging)
                        repairBackslashFilenamesInDir(staging)
                        val normalizedRoot = normalizeExtractedModelRoot(staging)
                        autoCompleteModelCompanions(context, normalizedRoot)
                        val desiredName = sanitizeFolderName(sub.name)
                        val existingTarget = File(internalRoot, desiredName)
                        val migratedOk = if (existingTarget.exists() && findModelCoreFiles(existingTarget).isUsable) {
                            true
                        } else {
                            val finalName = commitNormalizedDirToTarget(normalizedRoot, internalRoot, desiredName)
                            File(internalRoot, finalName).exists()
                        }
                        if (migratedOk) {
                            sub.deleteRecursively()
                            Log.i(TAG, "Migrated legacy external model '${sub.name}' -> internal tts_models/")
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to migrate legacy dir ${sub.name}", e)
                    } finally {
                        if (staging.exists()) staging.deleteRecursively()
                    }
                }

                // 删除旧版遗留的散落 lexicon-en-us.txt 并清理空的旧 models 目录
                val oldLex = File(legacyDir, "lexicon-en-us.txt")
                if (oldLex.exists()) oldLex.delete()
                if ((legacyDir.listFiles()?.isEmpty() == true)) {
                    legacyDir.delete()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Legacy model migration encountered error", e)
            } finally {
                legacyMigrationDone = true
            }
        }
    }

    /**
     * 扫描应用内部私有目录下的所有模型（绝不从外部公共 Download 或 Android/data 挂载）
     */
    suspend fun scanAllModels(context: Context): List<ScannedModel> = withContext(Dispatchers.IO) {
        migrateLegacyExternalModelsIfNeeded(context)

        val results = mutableListOf<ScannedModel>()
        val internalModelsDir = getInternalModelsDir(context)

        // 自动归集内部根目录散落的模型文件
        val looseFiles = internalModelsDir.listFiles { f -> f.isFile && !f.name.startsWith(".") } ?: emptyArray()
        for (file in looseFiles) {
            val name = file.name
            if (name.endsWith(".onnx", true) || name.endsWith(".pth", true) || name.endsWith(".pt", true) || name.endsWith(".bin", true)) {
                try {
                    val subName = sanitizeFolderName(file.nameWithoutExtension)
                    val targetSubDir = File(internalModelsDir, subName)
                    if (!targetSubDir.exists()) targetSubDir.mkdirs()
                    file.renameTo(File(targetSubDir, name))
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to auto-group loose internal file: $name", e)
                }
            }
        }

        val subDirs = internalModelsDir.listFiles { f -> f.isDirectory && !f.name.startsWith(".") } ?: emptyArray()
        for (dir in subDirs) {
            try {
                repairBackslashFilenamesInDir(dir)
                autoCompleteModelCompanions(context, dir)
                val scanned = findModelCoreFiles(dir)
                if (scanned.modelType == ModelArchitecture.KOKORO) {
                    val finalLexicon = scanned.lexiconPath.ifBlank { ensureEnglishLexiconExtracted(context) }
                    val isFullyUsable = scanned.mainOnnxPath.isNotBlank() &&
                        scanned.voicesPath.isNotBlank() &&
                        scanned.tokensPath.isNotBlank() &&
                        finalLexicon.isNotBlank()
                    val updatedDiagnostic = when {
                        scanned.voicesPath.isBlank() -> "⚠️ 缺少 voices.bin 声音特征向量文件 (Kokoro 必须组件)"
                        scanned.tokensPath.isBlank() -> "⚠️ 缺少 tokens.txt 分词字典文件"
                        finalLexicon.isBlank() -> "⚠️ 缺少英语发音词典 lexicon.txt"
                        else -> "✅ Kokoro ONNX 高保真离线模型 (已存入应用内部存储，多发音人就绪)"
                    }
                    results.add(
                        scanned.copy(
                            lexiconPath = finalLexicon,
                            isUsable = isFullyUsable,
                            isInternalPrivate = true,
                            diagnosticMessage = updatedDiagnostic
                        )
                    )
                } else {
                    results.add(scanned.copy(isInternalPrivate = true))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to inspect internal directory: ${dir.name}", e)
                results.add(
                    ScannedModel(
                        folderName = dir.name,
                        displayName = dir.name,
                        modelType = ModelArchitecture.UNKNOWN,
                        isExternal = true,
                        isInternalPrivate = true,
                        absolutePath = dir.absolutePath,
                        sizeBytes = calculateDirectorySize(dir),
                        speakerCount = 0,
                        isUsable = false,
                        diagnosticMessage = "⚠️ 扫描内部模型目录异常: ${e.message}"
                    )
                )
            }
        }

        results.distinctBy { "${it.folderName}#${it.absolutePath}" }
    }

    /**
     * 纯 JVM 解析 ONNX 尾部的 protobuf metadata_props，识别 Kokoro / Piper / Matcha 或伪装的 PyTorch 文件
     */
    fun inspectOnnxMetadata(file: File): OnnxModelMetadata {
        if (!file.exists() || !file.isFile || file.length() == 0L) {
            return OnnxModelMetadata()
        }
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val len = raf.length()
                val headerSize = len.coerceAtMost(8L).toInt()
                val header = ByteArray(headerSize)
                raf.readFully(header)

                val isZipMagic = headerSize >= 4 &&
                    header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() && header[3] == 0x04.toByte()
                val isPickleMagic = headerSize >= 2 &&
                    header[0] == 0x80.toByte() &&
                    (header[1].toInt() in 2..5)
                if (isZipMagic || isPickleMagic) {
                    return OnnxModelMetadata(isPyTorchArchive = true)
                }

                val tailSize = len.coerceAtMost(ONNX_TAIL_SCAN_BYTES.toLong()).toInt()
                val offset = (len - tailSize).coerceAtLeast(0L)
                raf.seek(offset)
                val tailBuf = ByteArray(tailSize)
                raf.readFully(tailBuf)
                val lower = String(tailBuf, Charsets.ISO_8859_1).lowercase(Locale.US)

                val isKokoro = lower.contains("kokoro") ||
                    (lower.contains("style_dim") && lower.contains("speaker2id"))
                val isKokoroEnV019 = isKokoro &&
                    (lower.contains("v0.19") || lower.contains("af_bella") || lower.contains("bm_lewis"))
                val hasNonV019Version = isKokoro && !isKokoroEnV019 &&
                    (lower.contains("v1.0") || lower.contains("v1.1") || lower.contains("kokoro-v1"))
                val isPiperOrVits = !isKokoro && (lower.contains("piper") || lower.contains("vits"))
                val isMatcha = !isKokoro && (lower.contains("matcha") || lower.contains("vocos"))

                OnnxModelMetadata(
                    isPyTorchArchive = false,
                    isKokoro = isKokoro,
                    isKokoroEnV019 = isKokoroEnV019,
                    hasNonV019Version = hasNonV019Version,
                    isPiperOrVits = isPiperOrVits,
                    isMatcha = isMatcha,
                    suggestedFolderName = if (isKokoroEnV019) BUILTIN_MODEL_FOLDER else null
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to inspect ONNX metadata for ${file.name}", e)
            OnnxModelMetadata()
        }
    }

    /**
     * 深度最多 5 层的递归特征寻址算法（过滤隐藏/临时目录与无效占位文件）
     */
    fun findModelCoreFiles(rootDir: File): ScannedModel {
        val allFiles = mutableListOf<File>()
        val allDirs = mutableListOf<File>()

        fun walk(current: File, depth: Int) {
            if (depth > 5) return
            val children = current.listFiles() ?: return
            for (child in children) {
                val name = child.name
                if (name.startsWith(".") || name.equals("__MACOSX", ignoreCase = true)) continue
                if (child.isDirectory) {
                    allDirs.add(child)
                    walk(child, depth + 1)
                } else if (child.isFile && child.length() > 0L) {
                    allFiles.add(child)
                }
            }
        }

        walk(rootDir, 1)

        val totalSize = calculateDirectorySize(rootDir)
        val filesSummary = allFiles.map { "${it.name} (${formatFileSize(it.length())})" }

        val onnxFiles = allFiles.filter { it.name.endsWith(".onnx", ignoreCase = true) }
        val pthFiles = allFiles.filter {
            it.name.endsWith(".pth", ignoreCase = true) ||
                it.name.endsWith(".pt", ignoreCase = true) ||
                it.name.endsWith(".ckpt", ignoreCase = true)
        }
        val tokensFile = allFiles.firstOrNull { it.name.equals("tokens.txt", ignoreCase = true) }
        val voicesFile = allFiles.firstOrNull {
            it.name.equals("voices.bin", ignoreCase = true) ||
                (it.name.endsWith(".bin", ignoreCase = true) &&
                    !it.name.contains("espeak", ignoreCase = true) &&
                    !it.name.contains("dict", ignoreCase = true))
        }
        val espeakDir = allDirs.firstOrNull { it.name.equals("espeak-ng-data", ignoreCase = true) }
        val lexiconCandidates = allFiles.filter {
            it.name.startsWith("lexicon", ignoreCase = true) && it.name.endsWith(".txt", ignoreCase = true)
        }
        val lexiconFile = lexiconCandidates.firstOrNull {
            val n = it.name.lowercase(Locale.US)
            n == "lexicon-en-us.txt" || n == "lexicon-us-en.txt"
        } ?: lexiconCandidates.firstOrNull {
            it.name.equals("lexicon.txt", ignoreCase = true)
        } ?: lexiconCandidates.firstOrNull()
        val speakerEncoder = onnxFiles.firstOrNull { it.name.contains("speaker_encoder", ignoreCase = true) }

        // 判定 1: Matcha 模型: acoustic_model.onnx + vocoder.onnx
        val acousticModel = onnxFiles.firstOrNull { it.name.contains("acoustic", ignoreCase = true) }
        val vocoder = onnxFiles.firstOrNull { it.name.contains("vocoder", ignoreCase = true) }
        if (acousticModel != null && vocoder != null) {
            val isReady = tokensFile != null
            return ScannedModel(
                folderName = rootDir.name,
                displayName = rootDir.name,
                modelType = ModelArchitecture.MATCHA,
                isExternal = true,
                isInternalPrivate = true,
                absolutePath = rootDir.absolutePath,
                sizeBytes = totalSize,
                speakerCount = 1,
                acousticModelPath = acousticModel.absolutePath,
                vocoderPath = vocoder.absolutePath,
                tokensPath = tokensFile?.absolutePath ?: "",
                dataDirPath = espeakDir?.absolutePath ?: "",
                lexiconPath = lexiconFile?.absolutePath ?: "",
                speakerEncoderPath = speakerEncoder?.absolutePath ?: "",
                supportsVoiceCloning = speakerEncoder != null,
                isUsable = isReady,
                detectedFilesSummary = filesSummary,
                diagnosticMessage = if (isReady) "✅ Matcha 离线声学与声码器模型" else "⚠️ 检测到 Matcha 模型，但缺少 tokens.txt 分词字典"
            )
        }

        // 寻找主 ONNX 模型：过滤掉 vocoder / speaker_encoder / espeak，取文件大小最大的 onnx
        val candidateOnnx = onnxFiles.filter {
            !it.name.contains("vocoder", ignoreCase = true) &&
                !it.name.contains("speaker_encoder", ignoreCase = true) &&
                !it.name.contains("espeak", ignoreCase = true)
        }.maxByOrNull { it.length() } ?: onnxFiles.firstOrNull()

        if (candidateOnnx != null) {
            val onnxMeta = inspectOnnxMetadata(candidateOnnx)

            if (onnxMeta.isPyTorchArchive) {
                return ScannedModel(
                    folderName = rootDir.name,
                    displayName = "${rootDir.name} (PyTorch 伪装 .onnx)",
                    modelType = ModelArchitecture.PYTORCH_WEIGHTS,
                    isExternal = true,
                    isInternalPrivate = true,
                    absolutePath = rootDir.absolutePath,
                    sizeBytes = totalSize,
                    speakerCount = 0,
                    isUsable = false,
                    detectedFilesSummary = filesSummary,
                    diagnosticMessage = "⚠️ 文件 ${candidateOnnx.name} 实际为 PyTorch ZIP 权重而非 ONNX Runtime 图模型，无法运行。"
                )
            }

            // 判定 2: Kokoro 模型判定（包含 voices.bin、目录/文件名含 kokoro、或 ONNX 元数据声明为 Kokoro）
            val isKokoroName = rootDir.name.contains("kokoro", ignoreCase = true) ||
                candidateOnnx.name.contains("kokoro", ignoreCase = true) ||
                onnxMeta.isKokoro

            if (voicesFile != null || isKokoroName) {
                val hasTokens = tokensFile != null
                val hasVoices = voicesFile != null
                val isUsable = hasTokens && hasVoices

                val diagnostic = when {
                    !hasVoices -> "⚠️ 缺少 voices.bin 声音特征向量文件 (Kokoro 必须组件)"
                    !hasTokens -> "⚠️ 缺少 tokens.txt 分词字典文件"
                    else -> "✅ Kokoro ONNX 高保真离线模型 (含 voices.bin，支持多发音人)"
                }

                return ScannedModel(
                    folderName = rootDir.name,
                    displayName = rootDir.name,
                    modelType = ModelArchitecture.KOKORO,
                    isExternal = true,
                    isInternalPrivate = true,
                    absolutePath = rootDir.absolutePath,
                    sizeBytes = totalSize,
                    speakerCount = 20,
                    mainOnnxPath = candidateOnnx.absolutePath,
                    voicesPath = voicesFile?.absolutePath ?: "",
                    tokensPath = tokensFile?.absolutePath ?: "",
                    dataDirPath = espeakDir?.absolutePath ?: "",
                    lexiconPath = lexiconFile?.absolutePath ?: "",
                    speakerEncoderPath = speakerEncoder?.absolutePath ?: "",
                    supportsVoiceCloning = speakerEncoder != null,
                    isUsable = isUsable,
                    detectedFilesSummary = filesSummary,
                    diagnosticMessage = diagnostic
                )
            }

            // 判定 3: Piper / VITS 模型判定
            val isReady = tokensFile != null
            return ScannedModel(
                folderName = rootDir.name,
                displayName = rootDir.name,
                modelType = if (isReady) ModelArchitecture.VITS_PIPER else ModelArchitecture.INCOMPLETE,
                isExternal = true,
                isInternalPrivate = true,
                absolutePath = rootDir.absolutePath,
                sizeBytes = totalSize,
                speakerCount = 1,
                mainOnnxPath = candidateOnnx.absolutePath,
                tokensPath = tokensFile?.absolutePath ?: "",
                dataDirPath = espeakDir?.absolutePath ?: "",
                lexiconPath = lexiconFile?.absolutePath ?: "",
                speakerEncoderPath = speakerEncoder?.absolutePath ?: "",
                supportsVoiceCloning = speakerEncoder != null,
                isUsable = isReady,
                detectedFilesSummary = filesSummary,
                diagnosticMessage = if (isReady) "✅ Piper/VITS 离线语音模型" else "⚠️ 检测到 ONNX 模型，但缺少 tokens.txt 分词字典"
            )
        }

        // 判定 4: PyTorch 权重文件 (.pth / .pt)
        if (pthFiles.isNotEmpty()) {
            val pthNames = pthFiles.joinToString { it.name }
            val isKokoroWeight = rootDir.name.contains("kokoro", ignoreCase = true) || pthNames.contains("kokoro", ignoreCase = true)
            val modelNameTag = if (isKokoroWeight) "Kokoro PyTorch 权重" else "PyTorch 权重 (.pth)"

            return ScannedModel(
                folderName = rootDir.name,
                displayName = "${rootDir.name} ($modelNameTag)",
                modelType = ModelArchitecture.PYTORCH_WEIGHTS,
                isExternal = true,
                isInternalPrivate = true,
                absolutePath = rootDir.absolutePath,
                sizeBytes = totalSize,
                speakerCount = 0,
                isUsable = false,
                detectedFilesSummary = filesSummary,
                diagnosticMessage = "⚠️ 检测到 PyTorch 格式模型权重: $pthNames。\nsherpa-onnx 引擎基于 ONNX Runtime，无法直接运行 Python/PyTorch 的 .pth 权重文件！需使用转换好的 ONNX 离线格式 (model.onnx + voices.bin + tokens.txt)。"
            )
        }

        // 判定 5: 未知或组件不完整的文件夹
        return ScannedModel(
            folderName = rootDir.name,
            displayName = rootDir.name,
            modelType = ModelArchitecture.UNKNOWN,
            isExternal = true,
            isInternalPrivate = true,
            absolutePath = rootDir.absolutePath,
            sizeBytes = totalSize,
            speakerCount = 0,
            isUsable = false,
            detectedFilesSummary = filesSummary,
            diagnosticMessage = if (allFiles.isEmpty()) "⚠️ 文件夹为空，未发现任何文件" else "⚠️ 包含 ${allFiles.size} 个未识别文件，缺少 .onnx 模型"
        )
    }

    /**
     * 通过文件魔数 + 文件名精准识别压缩包格式（即使文件名缺少后缀或扩展名被系统改写）
     */
    fun detectArchiveFormat(headerBytes: ByteArray, headerLen: Int, fileName: String): DetectedArchiveFormat {
        val lower = fileName.lowercase(Locale.US)
        val isPyTorchExt = lower.endsWith(".pth") || lower.endsWith(".pt") || lower.endsWith(".ckpt")

        if (headerLen >= 4) {
            val b0 = headerBytes[0].toInt() and 0xFF
            val b1 = headerBytes[1].toInt() and 0xFF
            val b2 = headerBytes[2].toInt() and 0xFF
            val b3 = headerBytes[3].toInt() and 0xFF

            // ZIP: PK\x03\x04 / PK\x05\x06 / PK\x07\x08
            if (b0 == 0x50 && b1 == 0x4B &&
                ((b2 == 0x03 && b3 == 0x04) || (b2 == 0x05 && b3 == 0x06) || (b2 == 0x07 && b3 == 0x08))
            ) {
                return if (isPyTorchExt) DetectedArchiveFormat.SINGLE_FILE else DetectedArchiveFormat.ZIP
            }
            // BZIP2: BZh
            if (b0 == 0x42 && b1 == 0x5A && b2 == 0x68) {
                return DetectedArchiveFormat.TAR_BZ2
            }
            // GZIP: 1F 8B
            if (b0 == 0x1F && b1 == 0x8B) {
                return DetectedArchiveFormat.TAR_GZ
            }
            // RAR: Rar!
            if (b0 == 0x52 && b1 == 0x61 && b2 == 0x72 && b3 == 0x21) {
                return DetectedArchiveFormat.UNSUPPORTED_ARCHIVE
            }
            // 7z: 37 7A BC AF 27 1C
            if (headerLen >= 6 &&
                b0 == 0x37 && b1 == 0x7A && b2 == 0xBC && b3 == 0xAF &&
                (headerBytes[4].toInt() and 0xFF) == 0x27 &&
                (headerBytes[5].toInt() and 0xFF) == 0x1C
            ) {
                return DetectedArchiveFormat.UNSUPPORTED_ARCHIVE
            }
        }

        return when {
            lower.endsWith(".zip") -> DetectedArchiveFormat.ZIP
            lower.endsWith(".tar.bz2") || lower.endsWith(".tbz2") || lower.endsWith(".bz2") -> DetectedArchiveFormat.TAR_BZ2
            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> DetectedArchiveFormat.TAR_GZ
            lower.endsWith(".tar") -> DetectedArchiveFormat.TAR
            lower.endsWith(".rar") || lower.endsWith(".7z") -> DetectedArchiveFormat.UNSUPPORTED_ARCHIVE
            else -> DetectedArchiveFormat.SINGLE_FILE
        }
    }

    /**
     * 规范化压缩包条目路径：把 Windows `\` 转成 POSIX `/`，过滤垃圾条目，并拒绝路径穿越
     */
    internal fun normalizeArchiveEntryPath(rawName: String): String? {
        if (rawName.isBlank() || rawName.indexOf('\u0000') >= 0) return null
        val normalized = rawName.replace('\\', '/').trimStart('/')
        if (normalized.isEmpty()) return null

        val trailingSlash = normalized.endsWith("/")
        val parts = normalized.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty()) return null
        if (parts.any { it == ".." }) {
            throw SecurityException("检测到非法路径穿越条目: $rawName")
        }

        val first = parts[0]
        val last = parts.last()
        if (first.equals("__MACOSX", ignoreCase = true) ||
            last.equals(".DS_Store", ignoreCase = true) ||
            last.equals("Thumbs.db", ignoreCase = true) ||
            last.equals("desktop.ini", ignoreCase = true)
        ) {
            return null
        }

        val joined = parts.joinToString("/")
        return if (trailingSlash) "$joined/" else joined
    }

    /**
     * 将 ZIP 流安全解压到暂存目录（兼容 Windows 反斜杠条目与 256KB 大缓冲实时节流进度）
     */
    internal fun extractZipStreamToDir(
        rawInput: InputStream,
        stagingDir: File,
        totalCompressedBytes: Long,
        charset: Charset = Charsets.UTF_8,
        onProgress: (currentFile: String, readBytes: Long, totalBytes: Long) -> Unit = { _, _, _ -> }
    ) {
        if (!stagingDir.exists()) stagingDir.mkdirs()
        val stagingCanonical = stagingDir.canonicalPath
        val counting = CountingInputStream(BufferedInputStream(rawInput, IO_BUFFER_SIZE))
        var extractedFilesCount = 0
        var lastReportMs = 0L

        ZipInputStream(counting, charset).use { zis ->
            val buffer = ByteArray(IO_BUFFER_SIZE)
            var entry = zis.nextEntry
            while (entry != null) {
                val norm = normalizeArchiveEntryPath(entry.name)
                if (norm == null) {
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }

                val isDir = entry.isDirectory || norm.endsWith("/")
                val relPath = norm.trimEnd('/')
                val outFile = File(stagingDir, relPath)
                val outCanonical = outFile.canonicalPath
                if (outCanonical != stagingCanonical && !outCanonical.startsWith(stagingCanonical + File.separator)) {
                    throw SecurityException("ZIP 条目越界: ${entry.name}")
                }

                if (isDir) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    onProgress(outFile.name, counting.bytesRead, totalCompressedBytes)
                    lastReportMs = System.currentTimeMillis()
                    FileOutputStream(outFile).use { fos ->
                        var read: Int
                        while (zis.read(buffer).also { read = it } != -1) {
                            fos.write(buffer, 0, read)
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= PROGRESS_THROTTLE_MS) {
                                lastReportMs = now
                                onProgress(outFile.name, counting.bytesRead, totalCompressedBytes)
                            }
                        }
                    }
                    extractedFilesCount++
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        if (extractedFilesCount == 0) {
            throw IllegalStateException("ZIP 压缩包内未包含任何有效文件")
        }
    }

    /**
     * 将 .tar / .tar.bz2 / .tar.gz 流安全解压到暂存目录
     */
    internal fun extractTarStreamToDir(
        rawInput: InputStream,
        format: DetectedArchiveFormat,
        stagingDir: File,
        totalCompressedBytes: Long,
        onProgress: (currentFile: String, readBytes: Long, totalBytes: Long) -> Unit = { _, _, _ -> }
    ) {
        if (!stagingDir.exists()) stagingDir.mkdirs()
        val stagingCanonical = stagingDir.canonicalPath
        val counting = CountingInputStream(BufferedInputStream(rawInput, IO_BUFFER_SIZE))
        var extractedFilesCount = 0
        var lastReportMs = 0L

        val decompressedStream: InputStream = when (format) {
            DetectedArchiveFormat.TAR_BZ2 -> BZip2CompressorInputStream(counting, true)
            DetectedArchiveFormat.TAR_GZ -> GZIPInputStream(counting, IO_BUFFER_SIZE)
            DetectedArchiveFormat.TAR -> counting
            else -> throw IllegalArgumentException("不支持的 TAR 格式: $format")
        }

        TarArchiveInputStream(BufferedInputStream(decompressedStream, IO_BUFFER_SIZE)).use { tis ->
            val buffer = ByteArray(IO_BUFFER_SIZE)
            var entry = tis.nextEntry
            while (entry != null) {
                val norm = normalizeArchiveEntryPath(entry.name)
                if (norm == null) {
                    entry = tis.nextEntry
                    continue
                }

                val isDir = entry.isDirectory || norm.endsWith("/")
                val relPath = norm.trimEnd('/')
                val outFile = File(stagingDir, relPath)
                val outCanonical = outFile.canonicalPath
                if (outCanonical != stagingCanonical && !outCanonical.startsWith(stagingCanonical + File.separator)) {
                    throw SecurityException("TAR 条目越界: ${entry.name}")
                }

                if (isDir) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    onProgress(outFile.name, counting.bytesRead, totalCompressedBytes)
                    lastReportMs = System.currentTimeMillis()
                    FileOutputStream(outFile).use { fos ->
                        var read: Int
                        while (tis.read(buffer).also { read = it } != -1) {
                            fos.write(buffer, 0, read)
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= PROGRESS_THROTTLE_MS) {
                                lastReportMs = now
                                onProgress(outFile.name, counting.bytesRead, totalCompressedBytes)
                            }
                        }
                    }
                    extractedFilesCount++
                }
                entry = tis.nextEntry
            }
        }

        if (extractedFilesCount == 0) {
            throw IllegalStateException("TAR 压缩包内未包含任何有效文件")
        }
    }

    /**
     * 修复旧版本解压 Windows ZIP 时产生的带字面反斜杠文件名（如 `kokoro-en-v0_19\tokens.txt`）
     */
    internal fun repairBackslashFilenamesInDir(rootDir: File) {
        if (!rootDir.exists() || !rootDir.isDirectory) return
        val rootCanonical = rootDir.canonicalPath
        val files = rootDir.listFiles()?.toList() ?: return
        for (item in files) {
            if (item.isDirectory) {
                repairBackslashFilenamesInDir(item)
                continue
            }
            val rawName = item.name
            if (!rawName.contains('\\')) continue

            if (rawName.endsWith("\\") && item.length() == 0L) {
                val dirRel = rawName.replace('\\', '/').trim('/')
                if (dirRel.isNotEmpty() && !dirRel.split('/').contains("..")) {
                    val targetDir = File(rootDir, dirRel)
                    if (targetDir.canonicalPath.startsWith(rootCanonical + File.separator)) {
                        targetDir.mkdirs()
                    }
                }
                item.delete()
                continue
            }

            val norm = normalizeArchiveEntryPath(rawName)
            if (norm == null) {
                item.delete()
                continue
            }
            val relPath = norm.trimEnd('/')
            val destFile = File(rootDir, relPath)
            val destCanonical = destFile.canonicalPath
            if (!destCanonical.startsWith(rootCanonical + File.separator)) {
                item.delete()
                continue
            }
            destFile.parentFile?.mkdirs()
            if (destFile.exists()) destFile.delete()
            if (!item.renameTo(destFile)) {
                copyFileStream(item, destFile)
                item.delete()
            }
        }
    }

    /**
     * 自动剥离套娃外层目录，将真正包含 .onnx 与配套文件的目录作为模型根目录
     */
    internal fun normalizeExtractedModelRoot(stagingDir: File): File {
        repairBackslashFilenamesInDir(stagingDir)
        var current = stagingDir

        // 先剥离单层包装文件夹（只要当前层没有直接的 .onnx 文件）
        for (step in 0 until 6) {
            val directOnnx = current.listFiles { f -> f.isFile && f.name.endsWith(".onnx", true) }
            if (!directOnnx.isNullOrEmpty()) return current

            val meaningfulChildren = current.listFiles { f ->
                !f.name.startsWith(".") && !f.name.equals("__MACOSX", ignoreCase = true)
            } ?: break

            if (meaningfulChildren.size == 1 && meaningfulChildren[0].isDirectory) {
                current = meaningfulChildren[0]
            } else {
                break
            }
        }

        // 若当前层仍无直接的 .onnx，则向下查找最大 .onnx 的父目录
        val directOnnxAfterUnwrap = current.listFiles { f -> f.isFile && f.name.endsWith(".onnx", true) }
        if (directOnnxAfterUnwrap.isNullOrEmpty()) {
            val allOnnx = mutableListOf<File>()
            fun findOnnx(dir: File, depth: Int) {
                if (depth > 6) return
                dir.listFiles()?.forEach { child ->
                    if (child.name.startsWith(".") || child.name.equals("__MACOSX", ignoreCase = true)) return@forEach
                    if (child.isDirectory) findOnnx(child, depth + 1)
                    else if (child.isFile && child.name.endsWith(".onnx", true)) allOnnx.add(child)
                }
            }
            findOnnx(current, 1)
            val mainOnnx = allOnnx.maxByOrNull { it.length() }
            if (mainOnnx?.parentFile != null) {
                return mainOnnx.parentFile!!
            }
        }

        return current
    }

    /**
     * 原子提交规范化后的模型目录到内部 modelsRoot/<sanitizedName>
     */
    internal fun commitNormalizedDirToTarget(
        normalizedSource: File,
        modelsRoot: File,
        desiredFolderName: String
    ): String {
        if (!modelsRoot.exists()) modelsRoot.mkdirs()
        val finalName = sanitizeFolderName(desiredFolderName)
        val destDir = File(modelsRoot, finalName)

        if (normalizedSource.canonicalPath == destDir.canonicalPath) {
            return finalName
        }

        if (destDir.exists()) {
            destDir.deleteRecursively()
        }

        if (!normalizedSource.renameTo(destDir)) {
            copyDirectoryRecursively(normalizedSource, destDir)
            normalizedSource.deleteRecursively()
        }
        return finalName
    }

    /**
     * 统一多文件 / 单文件 / 压缩包导入入口（写入应用内部私有高速存储 tts_models/）
     */
    suspend fun importUris(context: Context, uris: List<Uri>): Result<String> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("未选择任何文件"))
        }

        val modelsRoot = getInternalModelsDir(context)
        val stagingDir = createStagingDir(modelsRoot)

        try {
            if (uris.size == 1) {
                val uri = uris[0]
                val rawName = getFileName(context, uri) ?: "model_${System.currentTimeMillis()}"
                val header = ByteArray(16)
                val headerLen = context.contentResolver.openInputStream(uri)?.use { it.read(header) } ?: 0
                val format = detectArchiveFormat(header, headerLen, rawName)

                when (format) {
                    DetectedArchiveFormat.UNSUPPORTED_ARCHIVE -> {
                        return@withContext Result.failure(
                            IllegalArgumentException("暂不支持 .rar / .7z 格式，请转为 .zip / .tar.bz2 / .tar.gz 或解压后点击【选模型文件夹】导入")
                        )
                    }

                    DetectedArchiveFormat.ZIP -> {
                        val totalBytes = queryUriSize(context, uri)
                        _importProgress.value = ImportProgressState(
                            isImporting = true,
                            title = "正在解压 ZIP 模型到应用内部...",
                            currentFileName = rawName,
                            progress = 0.02f,
                            processedBytes = 0L,
                            totalBytes = totalBytes
                        )
                        try {
                            context.contentResolver.openInputStream(uri)?.use { stream ->
                                extractZipStreamToDir(stream, stagingDir, totalBytes, Charsets.UTF_8) { cur, read, total ->
                                    updateImportProgress("正在解压到应用内部...", cur, read, total)
                                }
                            } ?: return@withContext Result.failure(IllegalArgumentException("无法打开所选压缩包"))
                        } catch (e: IllegalArgumentException) {
                            stagingDir.deleteRecursively()
                            stagingDir.mkdirs()
                            context.contentResolver.openInputStream(uri)?.use { retryStream ->
                                extractZipStreamToDir(retryStream, stagingDir, totalBytes, Charset.forName("GBK")) { cur, read, total ->
                                    updateImportProgress("正在解压到应用内部...", cur, read, total)
                                }
                            } ?: throw e
                        }

                        val normalizedRoot = normalizeExtractedModelRoot(stagingDir)
                        autoCompleteModelCompanions(context, normalizedRoot)
                        val scanned = findModelCoreFiles(normalizedRoot)
                        val desiredName = if (scanned.mainOnnxPath.isNotBlank()) {
                            inspectOnnxMetadata(File(scanned.mainOnnxPath)).suggestedFolderName
                                ?: if (normalizedRoot != stagingDir) normalizedRoot.name else stripArchiveExtensions(rawName)
                        } else {
                            if (normalizedRoot != stagingDir) normalizedRoot.name else stripArchiveExtensions(rawName)
                        }
                        val finalFolder = commitNormalizedDirToTarget(normalizedRoot, modelsRoot, desiredName)
                        _importProgress.value = ImportProgressState(isImporting = false)
                        return@withContext Result.success(finalFolder)
                    }

                    DetectedArchiveFormat.TAR_BZ2, DetectedArchiveFormat.TAR_GZ, DetectedArchiveFormat.TAR -> {
                        val totalBytes = queryUriSize(context, uri)
                        _importProgress.value = ImportProgressState(
                            isImporting = true,
                            title = "正在解压 TAR 模型到应用内部...",
                            currentFileName = rawName,
                            progress = 0.02f,
                            processedBytes = 0L,
                            totalBytes = totalBytes
                        )
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            extractTarStreamToDir(stream, format, stagingDir, totalBytes) { cur, read, total ->
                                updateImportProgress("正在解压到应用内部...", cur, read, total)
                            }
                        } ?: return@withContext Result.failure(IllegalArgumentException("无法打开所选压缩包"))

                        val normalizedRoot = normalizeExtractedModelRoot(stagingDir)
                        autoCompleteModelCompanions(context, normalizedRoot)
                        val scanned = findModelCoreFiles(normalizedRoot)
                        val desiredName = if (scanned.mainOnnxPath.isNotBlank()) {
                            inspectOnnxMetadata(File(scanned.mainOnnxPath)).suggestedFolderName
                                ?: if (normalizedRoot != stagingDir) normalizedRoot.name else stripArchiveExtensions(rawName)
                        } else {
                            if (normalizedRoot != stagingDir) normalizedRoot.name else stripArchiveExtensions(rawName)
                        }
                        val finalFolder = commitNormalizedDirToTarget(normalizedRoot, modelsRoot, desiredName)
                        _importProgress.value = ImportProgressState(isImporting = false)
                        return@withContext Result.success(finalFolder)
                    }

                    DetectedArchiveFormat.SINGLE_FILE -> {
                        // 若单独选择的是配套组件（tokens.txt / voices.bin / lexicon*.txt），且内部已有缺失组件模型，自动补进该模型目录
                        val isCompanionFile = rawName.equals("tokens.txt", true) ||
                            rawName.equals("voices.bin", true) ||
                            (rawName.startsWith("lexicon", true) && rawName.endsWith(".txt", true))
                        if (isCompanionFile) {
                            val incompleteDir = findBestIncompleteModelDir(modelsRoot)
                            if (incompleteDir != null) {
                                val targetSub = File(findModelCoreFiles(incompleteDir).mainOnnxPath)
                                    .takeIf { it.exists() }?.parentFile ?: incompleteDir
                                val dest = File(targetSub, sanitizePathSegment(rawName))
                                copyUriToFile(context, uri, dest, "正在补充模型组件...", rawName, queryUriSize(context, uri))
                                autoCompleteModelCompanions(context, incompleteDir)
                                _importProgress.value = ImportProgressState(isImporting = false)
                                return@withContext Result.success(incompleteDir.name)
                            }
                        }

                        val totalBytes = queryUriSize(context, uri)
                        val safeFileName = sanitizePathSegment(rawName)
                        val stagedFile = File(stagingDir, safeFileName)
                        copyUriToFile(context, uri, stagedFile, "正在导入模型到应用内部...", safeFileName, totalBytes)

                        val desiredName = if (safeFileName.endsWith(".onnx", ignoreCase = true)) {
                            val meta = inspectOnnxMetadata(stagedFile)
                            if (meta.isPyTorchArchive) {
                                return@withContext Result.failure(
                                    IllegalArgumentException("文件 $safeFileName 实际为 PyTorch (.pth) 权重而非 ONNX 模型，无法加载")
                                )
                            }
                            meta.suggestedFolderName ?: rawName.substringBeforeLast(".")
                        } else {
                            rawName.substringBeforeLast(".").ifBlank { rawName }
                        }

                        autoCompleteModelCompanions(context, stagingDir)
                        val finalFolder = commitNormalizedDirToTarget(stagingDir, modelsRoot, desiredName)
                        _importProgress.value = ImportProgressState(isImporting = false)
                        return@withContext Result.success(finalFolder)
                    }
                }
            } else {
                // 多文件批量导入（如同时勾选 model.onnx + tokens.txt + voices.bin + lexicon.txt）
                val totalBytes = uris.sumOf { queryUriSize(context, it) }.coerceAtLeast(1L)
                var accumBytes = 0L
                var mainOnnxFile: File? = null

                for (uri in uris) {
                    val rawName = sanitizePathSegment(getFileName(context, uri) ?: "file_${System.currentTimeMillis()}")
                    val destFile = File(stagingDir, rawName)
                    val fileSize = queryUriSize(context, uri)
                    copyUriToFile(
                        context = context,
                        uri = uri,
                        destFile = destFile,
                        title = "正在批量导入到应用内部...",
                        fileName = rawName,
                        totalBytes = totalBytes,
                        baseOffset = accumBytes
                    )
                    accumBytes += fileSize
                    if (rawName.endsWith(".onnx", true) &&
                        !rawName.contains("vocoder", true) &&
                        !rawName.contains("speaker_encoder", true)
                    ) {
                        if (mainOnnxFile == null || destFile.length() > mainOnnxFile.length()) {
                            mainOnnxFile = destFile
                        }
                    }
                }

                val desiredName = if (mainOnnxFile != null) {
                    val meta = inspectOnnxMetadata(mainOnnxFile)
                    if (meta.isPyTorchArchive) {
                        return@withContext Result.failure(
                            IllegalArgumentException("文件 ${mainOnnxFile.name} 实际为 PyTorch (.pth) 权重而非 ONNX 模型，无法加载")
                        )
                    }
                    meta.suggestedFolderName ?: mainOnnxFile.nameWithoutExtension
                } else {
                    "imported_model_${System.currentTimeMillis()}"
                }

                autoCompleteModelCompanions(context, stagingDir)
                val finalFolder = commitNormalizedDirToTarget(stagingDir, modelsRoot, desiredName)
                _importProgress.value = ImportProgressState(isImporting = false)
                return@withContext Result.success(finalFolder)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Import URIs failed", e)
            _importProgress.value = ImportProgressState(isImporting = false)
            Result.failure(e)
        } finally {
            if (stagingDir.exists()) {
                runCatching { stagingDir.deleteRecursively() }
            }
        }
    }

    /**
     * 为已存在但不完整的模型补充导入缺失组件文件
     */
    suspend fun importSupplementalFiles(
        context: Context,
        targetFolderName: String,
        uris: List<Uri>
    ): Result<String> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("未选择补充文件"))
        }
        try {
            val modelRoot = resolveModelDirectory(context, targetFolderName)
                ?: return@withContext Result.failure(IllegalArgumentException("目标模型目录不存在: $targetFolderName"))
            val scanned = findModelCoreFiles(modelRoot)
            val targetSubDir = if (scanned.mainOnnxPath.isNotBlank()) {
                File(scanned.mainOnnxPath).parentFile ?: modelRoot
            } else {
                modelRoot
            }

            val totalBytes = uris.sumOf { queryUriSize(context, it) }.coerceAtLeast(1L)
            var accumBytes = 0L
            for (uri in uris) {
                val fileName = sanitizePathSegment(getFileName(context, uri) ?: "supplement_${System.currentTimeMillis()}")
                val destFile = File(targetSubDir, fileName)
                val size = queryUriSize(context, uri)
                copyUriToFile(
                    context = context,
                    uri = uri,
                    destFile = destFile,
                    title = "正在补充模型组件到应用内部...",
                    fileName = fileName,
                    totalBytes = totalBytes,
                    baseOffset = accumBytes
                )
                accumBytes += size
            }

            autoCompleteModelCompanions(context, modelRoot)
            _importProgress.value = ImportProgressState(isImporting = false)
            Result.success(modelRoot.name)
        } catch (e: Exception) {
            Log.e(TAG, "Import supplemental files failed", e)
            _importProgress.value = ImportProgressState(isImporting = false)
            Result.failure(e)
        }
    }

    /**
     * 从 DocumentTree (系统文件夹选择器) 递归导入模型到应用内部私有存储，带原子暂存与自动补全
     */
    suspend fun importFromTreeUri(context: Context, treeUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        val modelsRoot = getInternalModelsDir(context)
        val stagingDir = createStagingDir(modelsRoot)

        try {
            _importProgress.value = ImportProgressState(isImporting = true, title = "正在扫描所选目录...")
            val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                ?: return@withContext Result.failure(IllegalArgumentException("无法访问所选文件夹"))

            val rawName = rootDoc.name?.takeIf { it.isNotBlank() } ?: "model_${System.currentTimeMillis()}"
            var copiedBytes = 0L
            var lastReportMs = 0L
            val buffer = ByteArray(IO_BUFFER_SIZE)

            fun copyTree(source: DocumentFile, dest: File) {
                if (!dest.exists()) dest.mkdirs()
                val children = source.listFiles()
                for (child in children) {
                    val childName = sanitizePathSegment(child.name ?: "item_${System.currentTimeMillis()}")
                    if (childName.startsWith(".") || childName.equals("__MACOSX", ignoreCase = true)) continue
                    if (child.isDirectory) {
                        copyTree(child, File(dest, childName))
                    } else if (child.isFile) {
                        val destFile = File(dest, childName)
                        destFile.parentFile?.mkdirs()
                        val fileLen = child.length().coerceAtLeast(0L)

                        context.contentResolver.openInputStream(child.uri)?.use { input ->
                            FileOutputStream(destFile).use { output ->
                                var read: Int
                                while (input.read(buffer).also { read = it } != -1) {
                                    output.write(buffer, 0, read)
                                    copiedBytes += read
                                    val now = System.currentTimeMillis()
                                    if (now - lastReportMs >= PROGRESS_THROTTLE_MS) {
                                        lastReportMs = now
                                        _importProgress.value = ImportProgressState(
                                            isImporting = true,
                                            title = "正在导入模型到应用内部...",
                                            currentFileName = childName,
                                            progress = 0.5f,
                                            processedBytes = copiedBytes,
                                            totalBytes = (copiedBytes + fileLen).coerceAtLeast(1L)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            copyTree(rootDoc, stagingDir)
            val normalizedRoot = normalizeExtractedModelRoot(stagingDir)
            autoCompleteModelCompanions(context, normalizedRoot)
            val scanned = findModelCoreFiles(normalizedRoot)
            val desiredName = if (scanned.mainOnnxPath.isNotBlank()) {
                inspectOnnxMetadata(File(scanned.mainOnnxPath)).suggestedFolderName
                    ?: if (normalizedRoot != stagingDir) normalizedRoot.name else rawName
            } else {
                if (normalizedRoot != stagingDir) normalizedRoot.name else rawName
            }
            val finalFolder = commitNormalizedDirToTarget(normalizedRoot, modelsRoot, desiredName)

            _importProgress.value = ImportProgressState(isImporting = false)
            Result.success(finalFolder)
        } catch (e: Exception) {
            Log.e(TAG, "Import from tree uri failed", e)
            _importProgress.value = ImportProgressState(isImporting = false)
            Result.failure(e)
        } finally {
            if (stagingDir.exists()) {
                runCatching { stagingDir.deleteRecursively() }
            }
        }
    }

    /**
     * 从单个文件/压缩包 URI 导入
     */
    suspend fun importSingleFile(context: Context, fileUri: Uri): Result<String> =
        importUris(context, listOf(fileUri))

    /**
     * 从压缩包 URI 导入
     */
    suspend fun importFromZipUri(context: Context, zipUri: Uri): Result<String> =
        importUris(context, listOf(zipUri))

    /**
     * 安全删除应用内部私有存储中的模型文件夹，释放存储空间
     */
    fun deleteInternalModel(context: Context, folderName: String): Boolean {
        if (folderName.isBlank() || folderName.startsWith(".") || folderName.contains("/") || folderName.contains("\\")) {
            return false
        }
        val modelsRoot = getInternalModelsDir(context)
        val dir = File(modelsRoot, folderName)
        val rootCanonical = runCatching { modelsRoot.canonicalPath }.getOrNull() ?: return false
        val dirCanonical = runCatching { dir.canonicalPath }.getOrNull() ?: return false
        if (!dirCanonical.startsWith(rootCanonical + File.separator)) return false
        return if (dir.exists()) dir.deleteRecursively() else false
    }

    /**
     * 兼容旧方法名：安全删除内部私有模型目录
     */
    fun deleteExternalModel(context: Context, folderName: String): Boolean =
        deleteInternalModel(context, folderName)

    private fun findBestIncompleteModelDir(modelsRoot: File): File? {
        val subDirs = modelsRoot.listFiles { f -> f.isDirectory && !f.name.startsWith(".") } ?: return null
        return subDirs.firstOrNull { dir ->
            val scanned = findModelCoreFiles(dir)
            !scanned.isUsable && scanned.mainOnnxPath.isNotBlank()
        }
    }

    private fun createStagingDir(modelsRoot: File): File {
        val dir = File(modelsRoot, "$STAGING_PREFIX${System.currentTimeMillis()}_${System.nanoTime() and 0xFFFF}")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun updateImportProgress(title: String, currentFileName: String, processedBytes: Long, totalBytes: Long) {
        val safeTotal = totalBytes.coerceAtLeast(1L)
        val progress = (processedBytes.toFloat() / safeTotal).coerceIn(0.01f, 0.99f)
        _importProgress.value = ImportProgressState(
            isImporting = true,
            title = title,
            currentFileName = currentFileName,
            progress = progress,
            processedBytes = processedBytes,
            totalBytes = safeTotal
        )
    }

    private fun copyUriToFile(
        context: Context,
        uri: Uri,
        destFile: File,
        title: String,
        fileName: String,
        totalBytes: Long,
        baseOffset: Long = 0L
    ) {
        destFile.parentFile?.mkdirs()
        var copied = 0L
        var lastReportMs = 0L
        val buffer = ByteArray(IO_BUFFER_SIZE)
        _importProgress.value = ImportProgressState(
            isImporting = true,
            title = title,
            currentFileName = fileName,
            progress = ((baseOffset).toFloat() / totalBytes.coerceAtLeast(1L)).coerceIn(0.01f, 0.99f),
            processedBytes = baseOffset,
            totalBytes = totalBytes.coerceAtLeast(1L)
        )
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    output.write(buffer, 0, read)
                    copied += read
                    val now = System.currentTimeMillis()
                    if (now - lastReportMs >= PROGRESS_THROTTLE_MS) {
                        lastReportMs = now
                        updateImportProgress(title, fileName, baseOffset + copied, totalBytes)
                    }
                }
            }
        } ?: throw IllegalArgumentException("无法读取所选文件: $fileName")
    }

    private fun queryUriSize(context: Context, uri: Uri): Long {
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
                ?.takeIf { it > 0L } ?: 50L * 1024 * 1024
        } catch (_: Exception) {
            50L * 1024 * 1024
        }
    }

    private fun getFileName(context: Context, uri: Uri): String? {
        val cursor = context.contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return it.getString(idx)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun stripArchiveExtensions(name: String): String {
        var result = name
        val suffixes = listOf(".tar.bz2", ".tar.gz", ".tbz2", ".tgz", ".zip", ".tar", ".bz2")
        for (s in suffixes) {
            if (result.lowercase(Locale.US).endsWith(s)) {
                result = result.substring(0, result.length - s.length)
                break
            }
        }
        if (result.endsWith("_import_package", ignoreCase = true)) {
            result = result.substring(0, result.length - "_import_package".length)
        }
        return result.ifBlank { "imported_model" }
    }

    private fun sanitizeFolderName(raw: String): String {
        val stripped = stripArchiveExtensions(raw)
        val cleaned = stripped.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().trimStart('.')
        return cleaned.ifBlank { "imported_model_${System.currentTimeMillis()}" }
    }

    private fun sanitizePathSegment(raw: String): String {
        val cleaned = raw.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
        return cleaned.ifBlank { "item_${System.currentTimeMillis()}" }
    }

    private fun copyFileStream(src: File, dst: File) {
        dst.parentFile?.mkdirs()
        FileInputStream(src).use { input ->
            FileOutputStream(dst).use { output ->
                val buf = ByteArray(IO_BUFFER_SIZE)
                var read: Int
                while (input.read(buf).also { read = it } != -1) {
                    output.write(buf, 0, read)
                }
            }
        }
    }

    private fun copyDirectoryRecursively(srcDir: File, dstDir: File) {
        if (!dstDir.exists()) dstDir.mkdirs()
        val children = srcDir.listFiles() ?: return
        for (child in children) {
            val target = File(dstDir, child.name)
            if (child.isDirectory) {
                copyDirectoryRecursively(child, target)
            } else if (child.isFile) {
                copyFileStream(child, target)
            }
        }
    }

    fun calculateDirectorySize(dir: File): Long {
        var size = 0L
        val files = dir.listFiles() ?: return 0L
        for (f in files) {
            if (f.name.startsWith(".")) continue
            size += if (f.isDirectory) calculateDirectorySize(f) else f.length()
        }
        return size
    }
}
