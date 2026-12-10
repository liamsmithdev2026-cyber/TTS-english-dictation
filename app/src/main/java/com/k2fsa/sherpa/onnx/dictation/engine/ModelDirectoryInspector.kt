package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

enum class ModelArchitecture(val displayName: String, val badge: String) {
    VITS_PIPER("VITS / Piper 离线模型", "Piper"),
    KOKORO("Kokoro 离线模型", "Kokoro"),
    MATCHA("Matcha 声学模型", "Matcha"),
    PYTORCH_WEIGHTS("PyTorch 模型权重 (.pth / .pt)", "PyTorch (.pth)"),
    INCOMPLETE("模型组件缺失", "缺失组件"),
    UNKNOWN("未知模型架构", "Custom")
}

data class ScannedModel(
    val folderName: String,
    val displayName: String,
    val modelType: ModelArchitecture,
    val isExternal: Boolean,
    val absolutePath: String, // 外部模型文件夹根目录绝对路径
    val sizeBytes: Long,
    val speakerCount: Int = 1,
    // 关键核心组件绝对路径 (通过深度最多 3 层的递归探测获得)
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

object ModelDirectoryInspector {
    private const val TAG = "ModelDirectoryInspector"
    const val BUILTIN_MODEL_FOLDER = "kokoro-en-v0_19"
    private const val LEXICON_VERSION_FLAG = "lexicon_v3_split_phonemes.flag"

    // Kokoro 官方模型下载直链常量
    const val KOKORO_OFFICIAL_URL = "https://github.com/k2fsa/sherpa-onnx/releases/download/tts-models/kokoro-en-v0_19.tar.bz2"
    const val KOKORO_FAST_MIRROR_URL = "https://hf-mirror.com/csukuangfj/kokoro-en-v0_19/resolve/main/kokoro-en-v0_19.tar.bz2"

    private val _importProgress = MutableStateFlow(ImportProgressState())
    val importProgress: StateFlow<ImportProgressState> = _importProgress.asStateFlow()

    /**
     * 静默解压/同步内置 Kokoro 模型到应用私有目录，并执行完整性校验
     */
    fun ensureBuiltinKokoroExtracted(context: Context): File {
        val targetDir = File(context.filesDir, "models/$BUILTIN_MODEL_FOLDER")
        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }
        val modelFile = File(targetDir, "model.onnx")
        val voicesFile = File(targetDir, "voices.bin")
        val tokensFile = File(targetDir, "tokens.txt")

        // 完整性校验：model.onnx > 300MB, voices.bin > 5MB, tokens.txt > 500B
        val isComplete = modelFile.exists() && modelFile.length() > 300_000_000L &&
                voicesFile.exists() && voicesFile.length() > 5_000_000L &&
                tokensFile.exists() && tokensFile.length() > 500L

        if (!isComplete) {
            Log.i(TAG, "Extracting builtin kokoro model from assets to ${targetDir.absolutePath}...")
            copyAssetFolder(context, BUILTIN_MODEL_FOLDER, targetDir)
        }

        // 确保热更新修复后的分字版发音词典（解决 sˌ / tˈ / ɑː 吞音及 instalments 缺失问题）覆盖旧版本
        val lexiconFlag = File(targetDir, LEXICON_VERSION_FLAG)
        if (!lexiconFlag.exists()) {
            Log.i(TAG, "Upgrading built-in Kokoro lexicons to v2 split-phoneme format...")
            forceCopyAssetFile(context, "$BUILTIN_MODEL_FOLDER/lexicon-en-us.txt", File(targetDir, "lexicon-en-us.txt"))
            forceCopyAssetFile(context, "$BUILTIN_MODEL_FOLDER/lexicon.txt", File(targetDir, "lexicon.txt"))
            runCatching { lexiconFlag.writeText("v2") }
        }
        return targetDir
    }

    private fun forceCopyAssetFile(context: Context, srcAssetPath: String, destFile: File) {
        destFile.parentFile?.mkdirs()
        try {
            context.assets.open(srcAssetPath).use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to force copy asset file $srcAssetPath to ${destFile.absolutePath}", e)
        }
    }

    private fun copyAssetFolder(context: Context, srcAssetPath: String, destDir: File) {
        val assetManager = context.assets
        val list = assetManager.list(srcAssetPath) ?: return
        if (list.isEmpty()) {
            copyAssetFile(context, srcAssetPath, destDir)
        } else {
            if (!destDir.exists()) destDir.mkdirs()
            for (file in list) {
                val subAssetPath = "$srcAssetPath/$file"
                val subDest = File(destDir, file)
                val subList = assetManager.list(subAssetPath)
                if (!subList.isNullOrEmpty()) {
                    copyAssetFolder(context, subAssetPath, subDest)
                } else {
                    copyAssetFile(context, subAssetPath, subDest)
                }
            }
        }
    }

    private fun copyAssetFile(context: Context, srcAssetPath: String, destFile: File) {
        if (destFile.exists() && destFile.length() > 0) {
            return
        }
        destFile.parentFile?.mkdirs()
        try {
            context.assets.open(srcAssetPath).use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to copy asset file $srcAssetPath to ${destFile.absolutePath}", e)
        }
    }

    /**
     * 获取应用专属外部模型根目录
     * 即: /sdcard/Android/data/<package_name>/files/models/
     */
    fun getExternalModelsDir(context: Context): File {
        val dir = File(context.getExternalFilesDir(null), "models")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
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
     * 确保全局高精度 English Lexicon 词典提取就绪 (用于 Kokoro / Piper 外部模型发音赋义)
     */
    fun ensureEnglishLexiconExtracted(context: Context): String {
        val modelsDir = getExternalModelsDir(context)
        val destFile = File(modelsDir, "lexicon-en-us.txt")
        val flagFile = File(modelsDir, LEXICON_VERSION_FLAG)
        if (destFile.exists() && destFile.length() > 1024 * 1024 && flagFile.exists()) {
            return destFile.absolutePath
        }
        try {
            context.assets.open("kokoro-en-v0_19/lexicon-en-us.txt").use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            runCatching { flagFile.writeText("v2") }
            return destFile.absolutePath
        } catch (e: Exception) {
            try {
                context.assets.open("kokoro-en-v0_19/lexicon.txt").use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                }
                runCatching { flagFile.writeText("v2") }
                return destFile.absolutePath
            } catch (e2: Exception) {
                Log.w(TAG, "Failed to extract lexicon from assets", e2)
            }
        }
        return ""
    }

    /**
     * 扫描内置 assets 模型以及外部目录下的所有可用/待诊断模型
     * 保证绝不静默丢弃任何用户已导入的文件夹！
     */
    suspend fun scanAllModels(context: Context): List<ScannedModel> = withContext(Dispatchers.IO) {
        val results = mutableListOf<ScannedModel>()

        // 1. 内置 Kokoro 旗舰模型 (assets/kokoro-en-v0_19)
        try {
            val extractedDir = ensureBuiltinKokoroExtracted(context)
            val scanned = findModelCoreFiles(extractedDir)
            if (scanned.isUsable) {
                val lex = if (scanned.lexiconPath.isNotBlank()) scanned.lexiconPath else File(extractedDir, "lexicon-en-us.txt").absolutePath
                results.add(
                    scanned.copy(
                        folderName = BUILTIN_MODEL_FOLDER,
                        displayName = "内置默认语音模型 (默认)",
                        modelType = ModelArchitecture.KOKORO,
                        isExternal = false,
                        lexiconPath = lex,
                        speakerCount = 11,
                        diagnosticMessage = "✅ APK 唯一默认内置 Kokoro 官方旗舰模型，高保真美英双口音，开箱即用"
                    )
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to scan built-in assets model", e)
        }

        // 2. 外部存储模型扫描 (getExternalFilesDir("models"))
        val externalModelsDir = getExternalModelsDir(context)

        // 自动整理：若用户将单个权重/模型文件直接放到了 models/ 根目录下，自动归集进以其命名的子文件夹
        val looseFiles = externalModelsDir.listFiles { f -> f.isFile && !f.name.startsWith(".") } ?: emptyArray()
        for (file in looseFiles) {
            val name = file.name
            if (name.endsWith(".onnx", true) || name.endsWith(".pth", true) || name.endsWith(".pt", true) || name.endsWith(".bin", true)) {
                try {
                    val subFolderName = file.nameWithoutExtension.ifBlank { "imported_model" }
                    val sanitizedSub = subFolderName.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
                    val targetSubDir = File(externalModelsDir, sanitizedSub)
                    if (!targetSubDir.exists()) {
                        targetSubDir.mkdirs()
                    }
                    val targetFile = File(targetSubDir, name)
                    file.renameTo(targetFile)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to auto-group loose file: $name", e)
                }
            }
        }

        // 扫描 models 目录下所有的子文件夹 (深度探测，若缺少 lexicon 自动挂载)
        val subDirs = externalModelsDir.listFiles { f -> f.isDirectory } ?: emptyArray()
        for (dir in subDirs) {
            try {
                val scanned = findModelCoreFiles(dir)

                // 核心适配：Kokoro 官方包 (kokoro-en-v0_19) 未自带 lexicon.txt 时，自动挂载内置英语词典！
                if (scanned.modelType == ModelArchitecture.KOKORO) {
                    val finalLexicon = if (scanned.lexiconPath.isNotBlank() && File(scanned.lexiconPath).exists()) {
                        val existingLex = File(scanned.lexiconPath)
                        val extFlag = File(dir, LEXICON_VERSION_FLAG)
                        if (existingLex.name.equals("lexicon-en-us.txt", ignoreCase = true) && !extFlag.exists()) {
                            forceCopyAssetFile(context, "$BUILTIN_MODEL_FOLDER/lexicon-en-us.txt", existingLex)
                            runCatching { extFlag.writeText("v2") }
                        }
                        scanned.lexiconPath
                    } else {
                        val localLex = File(dir, "lexicon-en-us.txt")
                        val extFlag = File(dir, LEXICON_VERSION_FLAG)
                        if (!localLex.exists() || localLex.length() == 0L || !extFlag.exists()) {
                            forceCopyAssetFile(context, "$BUILTIN_MODEL_FOLDER/lexicon-en-us.txt", localLex)
                            runCatching { extFlag.writeText("v2") }
                        }
                        if (localLex.exists() && localLex.length() > 0L) localLex.absolutePath else ensureEnglishLexiconExtracted(context)
                    }

                    val isFullyUsable = scanned.mainOnnxPath.isNotBlank() && scanned.voicesPath.isNotBlank() && scanned.tokensPath.isNotBlank()
                    val updatedScanned = scanned.copy(
                        lexiconPath = finalLexicon,
                        isUsable = isFullyUsable,
                        diagnosticMessage = "✅ Kokoro ONNX 高保真离线模型 (已自动适配发音词典，20+ 英美发音人已就绪)"
                    )
                    results.add(updatedScanned)
                } else {
                    results.add(scanned)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to inspect directory: ${dir.name}", e)
                results.add(
                    ScannedModel(
                        folderName = dir.name,
                        displayName = dir.name,
                        modelType = ModelArchitecture.UNKNOWN,
                        isExternal = true,
                        absolutePath = dir.absolutePath,
                        sizeBytes = calculateDirectorySize(dir),
                        speakerCount = 0,
                        isUsable = false,
                        diagnosticMessage = "⚠️ 扫描目录异常: ${e.message}"
                    )
                )
            }
        }

        // 3. 智能发现：检测手机公共 Download 目录下的 kokoro-en-v0_19 文件夹
        try {
            val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (downloadDir != null && downloadDir.exists() && downloadDir.isDirectory) {
                val candidateDirs = downloadDir.listFiles { f ->
                    f.isDirectory && (f.name.contains("kokoro", ignoreCase = true) || f.name.contains("piper", ignoreCase = true))
                } ?: emptyArray()

                for (cand in candidateDirs) {
                    if (subDirs.none { it.name.equals(cand.name, ignoreCase = true) }) {
                        val candScanned = findModelCoreFiles(cand)
                        if (candScanned.isUsable) {
                            val lex = if (candScanned.lexiconPath.isNotBlank()) candScanned.lexiconPath else ensureEnglishLexiconExtracted(context)
                            results.add(
                                candScanned.copy(
                                    displayName = "${cand.name} (来自手机下载目录)",
                                    lexiconPath = lex
                                )
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Public downloads scan skipped: ${e.message}")
        }

        val distinctResults = mutableListOf<ScannedModel>()
        val seenKeys = mutableSetOf<String>()
        for (item in results) {
            val key = if (item.absolutePath.isNotBlank()) "${item.folderName}#${item.absolutePath}" else "${item.folderName}#${item.isExternal}"
            if (seenKeys.add(key)) {
                distinctResults.add(item)
            }
        }
        distinctResults
    }

    /**
     * 深度最多 3 层的递归特征寻址算法：
     * 1. 递归查找最大 .onnx 文件为主模型
     * 2. 查找 tokens.txt 真实绝对路径
     * 3. 查找 espeak-ng-data 真实绝对路径
     * 4. 查找 voices.bin 真实绝对路径 (判定 Kokoro)
     * 5. 查找 PyTorch 权重文件 (.pth / .pt)，提供详尽诊断！
     * 6. 永不返回 null！无论文件夹里有什么，均完整包装返回供 UI 诊断展示！
     */
    fun findModelCoreFiles(rootDir: File): ScannedModel {
        val allFiles = mutableListOf<File>()
        val allDirs = mutableListOf<File>()

        fun walk(current: File, depth: Int) {
            if (depth > 3) return
            val children = current.listFiles() ?: return
            for (child in children) {
                if (child.isDirectory) {
                    allDirs.add(child)
                    walk(child, depth + 1)
                } else if (child.isFile) {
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
                    (it.name.endsWith(".bin", ignoreCase = true) && !it.name.contains("espeak", ignoreCase = true) && !it.name.contains("dict", ignoreCase = true))
        }
        val espeakDir = allDirs.firstOrNull { it.name.equals("espeak-ng-data", ignoreCase = true) }
        val lexiconFile = allFiles.firstOrNull { it.name.startsWith("lexicon", ignoreCase = true) }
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

        // 判定 2: Kokoro 模型判定 (包含主 ONNX 以及 voices.bin，或者目录名包含 kokoro 且有主 ONNX)
        val isKokoroName = rootDir.name.contains("kokoro", ignoreCase = true) ||
                (candidateOnnx?.name?.contains("kokoro", ignoreCase = true) == true)

        if (candidateOnnx != null && (voicesFile != null || isKokoroName)) {
            val hasTokens = tokensFile != null
            val hasVoices = voicesFile != null
            // 只要有 model.onnx + voices.bin + tokens.txt，App 会自动注入英文词典，判定为可用！
            val isUsable = hasTokens && hasVoices

            val diagnostic = when {
                !hasVoices -> "⚠️ 缺少 voices.bin 声音特征向量文件 (Kokoro 必须组件)"
                !hasTokens -> "⚠️ 缺少 tokens.txt 分词字典文件"
                else -> "✅ Kokoro ONNX 高保真离线模型 (含 voices.bin，支持 20+ 英美发音人)"
            }

            return ScannedModel(
                folderName = rootDir.name,
                displayName = rootDir.name,
                modelType = ModelArchitecture.KOKORO,
                isExternal = true,
                absolutePath = rootDir.absolutePath,
                sizeBytes = totalSize,
                speakerCount = 20, // 初始预估发音人数量，实际加载时通过 native 接口动态校准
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

        // 判定 3: Piper / VITS 模型判定 (包含 candidateOnnx)
        if (candidateOnnx != null) {
            val isReady = tokensFile != null
            return ScannedModel(
                folderName = rootDir.name,
                displayName = rootDir.name,
                modelType = if (isReady) ModelArchitecture.VITS_PIPER else ModelArchitecture.INCOMPLETE,
                isExternal = true,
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
                absolutePath = rootDir.absolutePath,
                sizeBytes = totalSize,
                speakerCount = 0,
                isUsable = false,
                detectedFilesSummary = filesSummary,
                diagnosticMessage = "⚠️ 检测到 PyTorch 格式模型权重: $pthNames。\nsherpa-onnx 引擎基于 ONNX Runtime，无法直接运行 Python/PyTorch 的 .pth 权重文件！需使用官方转换好的 ONNX 离线格式 (包含 model.onnx + voices.bin + tokens.txt)。"
            )
        }

        // 判定 5: 未知或组件不完整的文件夹
        return ScannedModel(
            folderName = rootDir.name,
            displayName = rootDir.name,
            modelType = ModelArchitecture.UNKNOWN,
            isExternal = true,
            absolutePath = rootDir.absolutePath,
            sizeBytes = totalSize,
            speakerCount = 0,
            isUsable = false,
            detectedFilesSummary = filesSummary,
            diagnosticMessage = if (allFiles.isEmpty()) "⚠️ 文件夹为空，未发现任何文件" else "⚠️ 包含 ${allFiles.size} 个未识别文件，缺少 .onnx 模型"
        )
    }

    /**
     * 从 DocumentTree (系统文件夹选择器) 单趟高效递归导入外部模型，带实时进度回调
     */
    suspend fun importFromTreeUri(context: Context, treeUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            _importProgress.value = ImportProgressState(isImporting = true, title = "正在扫描所选目录...")
            val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                ?: return@withContext Result.failure(IllegalArgumentException("无法访问所选文件夹"))

            val rawName = rootDoc.name?.takeIf { it.isNotBlank() } ?: "model_${System.currentTimeMillis()}"
            val folderName = rawName.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
            val targetDir = File(getExternalModelsDir(context), folderName)
            if (!targetDir.exists()) {
                targetDir.mkdirs()
            }

            var copiedBytes = 0L

            // 单趟高效深度复制，避免 Android SAF 重复遍历几百个文件的 IPC 耗时
            suspend fun copyTree(source: DocumentFile, dest: File) {
                if (!dest.exists()) dest.mkdirs()
                val children = source.listFiles()
                for (child in children) {
                    val childName = (child.name ?: "item_${System.currentTimeMillis()}").replace(Regex("""[\\/:*?"<>|]"""), "_")
                    if (child.isDirectory) {
                        val subDest = File(dest, childName)
                        copyTree(child, subDest)
                    } else if (child.isFile) {
                        val destFile = File(dest, childName)
                        destFile.parentFile?.mkdirs()

                        _importProgress.value = ImportProgressState(
                            isImporting = true,
                            title = "正在导入模型组件...",
                            currentFileName = childName,
                            progress = 0.5f,
                            processedBytes = copiedBytes,
                            totalBytes = copiedBytes + child.length()
                        )

                        context.contentResolver.openInputStream(child.uri)?.use { input ->
                            FileOutputStream(destFile).use { output ->
                                val buffer = ByteArray(64 * 1024)
                                var read: Int
                                while (input.read(buffer).also { read = it } != -1) {
                                    output.write(buffer, 0, read)
                                    copiedBytes += read
                                    _importProgress.value = _importProgress.value.copy(
                                        processedBytes = copiedBytes
                                    )
                                }
                            }
                        }
                    }
                }
            }

            copyTree(rootDoc, targetDir)

            // 自动检测并补齐 Kokoro 必须的发音词典文件 (解决用户下载官方包后无法发声的痛点)
            val hasLexicon = targetDir.listFiles { f -> f.isFile && f.name.startsWith("lexicon", true) }?.isNotEmpty() == true
            if (!hasLexicon) {
                try {
                    val destLexicon = File(targetDir, "lexicon-en-us.txt")
                    context.assets.open("kokoro-en-v0_19/lexicon-en-us.txt").use { input ->
                        FileOutputStream(destLexicon).use { output ->
                            input.copyTo(output)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to auto-inject lexicon after tree import", e)
                }
            }

            _importProgress.value = ImportProgressState(isImporting = false)
            Result.success(folderName)
        } catch (e: Exception) {
            Log.e(TAG, "Import from tree uri failed", e)
            _importProgress.value = ImportProgressState(isImporting = false)
            Result.failure(e)
        }
    }

    /**
     * 从单个文件 (例如直接选了 kokoro-en-v0_19.zip 或 model.onnx) 导入
     */
    suspend fun importSingleFile(context: Context, fileUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val fileName = getFileName(context, fileUri) ?: "model_file_${System.currentTimeMillis()}"

            // 若选择的是压缩包，直接交由解压逻辑处理
            if (fileName.endsWith(".zip", ignoreCase = true)) {
                return@withContext importFromZipUri(context, fileUri)
            }

            _importProgress.value = ImportProgressState(
                isImporting = true,
                title = "正在导入单个模型文件...",
                currentFileName = fileName
            )

            val folderName = fileName.substringBeforeLast(".").ifBlank { "imported_model" }
            val sanitizedFolder = folderName.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
            val targetDir = File(getExternalModelsDir(context), sanitizedFolder)
            if (!targetDir.exists()) {
                targetDir.mkdirs()
            }

            val destFile = File(targetDir, fileName.replace(Regex("""[\\/:*?"<>|]"""), "_"))
            val totalBytes = try {
                context.contentResolver.openFileDescriptor(fileUri, "r")?.statSize ?: 50 * 1024 * 1024L
            } catch (_: Exception) {
                50 * 1024 * 1024L
            }.coerceAtLeast(1L)

            var copiedBytes = 0L
            context.contentResolver.openInputStream(fileUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        copiedBytes += read
                        _importProgress.value = ImportProgressState(
                            isImporting = true,
                            title = "正在导入: $fileName",
                            currentFileName = fileName,
                            progress = (copiedBytes.toFloat() / totalBytes).coerceIn(0f, 1f),
                            processedBytes = copiedBytes,
                            totalBytes = totalBytes
                        )
                    }
                }
            }

            _importProgress.value = ImportProgressState(isImporting = false)
            Result.success(sanitizedFolder)
        } catch (e: Exception) {
            Log.e(TAG, "Import single file failed", e)
            _importProgress.value = ImportProgressState(isImporting = false)
            Result.failure(e)
        }
    }

    /**
     * 从压缩包 (zip) 自动解压导入模型，带实时进度回调
     */
    suspend fun importFromZipUri(context: Context, zipUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            _importProgress.value = ImportProgressState(isImporting = true, title = "正在准备解压模型...")
            val fileName = getFileName(context, zipUri) ?: "model_${System.currentTimeMillis()}"
            val folderName = fileName.removeSuffix(".zip").removeSuffix(".tar.bz2").removeSuffix(".tar.gz")
            val sanitizedFolder = folderName.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
            val targetDir = File(getExternalModelsDir(context), sanitizedFolder)
            if (!targetDir.exists()) {
                targetDir.mkdirs()
            }

            val totalBytes = try {
                context.contentResolver.openFileDescriptor(zipUri, "r")?.statSize ?: 50 * 1024 * 1024L
            } catch (_: Exception) {
                50 * 1024 * 1024L
            }.coerceAtLeast(1L)

            var extractedBytes = 0L
            val inputStream: InputStream = context.contentResolver.openInputStream(zipUri)
                ?: return@withContext Result.failure(IllegalArgumentException("无法打开压缩包"))

            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                val buffer = ByteArray(64 * 1024)
                while (entry != null) {
                    val entryName = entry.name
                    val outFile = File(targetDir, entryName)

                    if (!outFile.canonicalPath.startsWith(targetDir.canonicalPath)) {
                        zis.closeEntry()
                        entry = zis.nextEntry
                        continue
                    }

                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        _importProgress.value = ImportProgressState(
                            isImporting = true,
                            title = "正在解压模型组件...",
                            currentFileName = outFile.name,
                            progress = (extractedBytes.toFloat() / totalBytes).coerceIn(0f, 0.98f),
                            processedBytes = extractedBytes,
                            totalBytes = totalBytes
                        )

                        FileOutputStream(outFile).use { fos ->
                            var read: Int
                            while (zis.read(buffer).also { read = it } != -1) {
                                fos.write(buffer, 0, read)
                                extractedBytes += read
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            // 解压后若缺少词典，自动补齐
            val hasLexicon = targetDir.listFiles { f -> f.isFile && f.name.startsWith("lexicon", true) }?.isNotEmpty() == true
            if (!hasLexicon) {
                try {
                    val destLexicon = File(targetDir, "lexicon-en-us.txt")
                    context.assets.open("kokoro-en-v0_19/lexicon-en-us.txt").use { input ->
                        FileOutputStream(destLexicon).use { output ->
                            input.copyTo(output)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to auto-inject lexicon after zip extract", e)
                }
            }

            _importProgress.value = ImportProgressState(isImporting = false)
            Result.success(sanitizedFolder)
        } catch (e: Exception) {
            Log.e(TAG, "Import from zip failed", e)
            _importProgress.value = ImportProgressState(isImporting = false)
            Result.failure(e)
        }
    }

    /**
     * 安全删除外部导入的模型文件夹，释放存储空间
     */
    fun deleteExternalModel(context: Context, folderName: String): Boolean {
        if (folderName.isBlank() || folderName == BUILTIN_MODEL_FOLDER) return false
        val dir = File(getExternalModelsDir(context), folderName)
        if (dir.exists()) {
            return dir.deleteRecursively()
        }
        return false
    }

    private fun getFileName(context: Context, uri: Uri): String? {
        val cursor = context.contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return it.getString(idx)
            }
        }
        return uri.lastPathSegment
    }

    fun calculateDirectorySize(dir: File): Long {
        var size = 0L
        val files = dir.listFiles() ?: return 0L
        for (f in files) {
            size += if (f.isDirectory) calculateDirectorySize(f) else f.length()
        }
        return size
    }
}
