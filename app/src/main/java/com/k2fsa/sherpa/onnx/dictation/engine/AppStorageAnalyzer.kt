package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import com.k2fsa.sherpa.onnx.dictation.model.TtsSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class StorageItemBreakdown(
    val id: String,
    val title: String,
    val subtitle: String,
    val sizeBytes: Long,
    val isCleanable: Boolean,
    val detailNote: String = ""
)

data class AppStorageReport(
    val totalBytes: Long,
    val cleanableBytes: Long,
    val protectedBytes: Long,
    val items: List<StorageItemBreakdown>
)

data class StorageCleanupResult(
    val freedBytes: Long,
    val cleanedCategories: Int
)

/**
 * 应用内部与外部存储占用实时盘点及安全清理引擎
 * 清晰区分【可安全清理】与【不可清理（核心学习数据 / 当前激活模型 / 词典数据库）】
 */
object AppStorageAnalyzer {

    const val CAT_TEMP_CACHE = "temp_cache"
    const val CAT_LEGACY_EXTERNAL = "legacy_external"
    const val CAT_INACTIVE_MODELS = "inactive_models"
    const val CAT_MODEL_REDUNDANT = "model_redundant"
    const val CAT_UNPINNED_ONLINE_AUDIO = "unpinned_online_audio"

    const val CAT_ACTIVE_MODEL = "active_model"
    const val CAT_LEARNING_DATA = "learning_data"
    const val CAT_DATABASES = "databases"
    const val CAT_OTHER_PRIVATE = "other_private"

    suspend fun analyzeStorage(context: Context): AppStorageReport = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val modelsRoot = ModelDirectoryInspector.getInternalModelsDir(appCtx)
        val activeDir = resolveActiveModelDir(appCtx)

        val tempCacheSize = measureTempCacheTargets(appCtx, modelsRoot).sumOf { calcSize(it) }
        val legacyExternalSize = appCtx.getExternalFilesDir(null)?.let { calcSize(it) } ?: 0L

        val inactiveModelDirs = listInactiveModelDirs(modelsRoot, activeDir)
        val inactiveModelsSize = inactiveModelDirs.sumOf { calcSize(it) }

        val redundantFiles = findActiveModelRedundantTargets(appCtx, modelsRoot, activeDir)
        val redundantSize = redundantFiles.sumOf { calcSize(it) }

        val cachedEntries = DictionaryAudioFallback.listCachedAudioFiles(appCtx)
        val unpinnedAudioFiles = cachedEntries.filter { !it.isPinned }.map { it.file }
        val pinnedAudioFiles = cachedEntries.filter { it.isPinned }.map { it.file }
        val unpinnedAudioSize = unpinnedAudioFiles.sumOf { it.length() } + measureNonMp3FallbackFiles(appCtx)
        val pinnedAudioSize = pinnedAudioFiles.sumOf { it.length() }

        val activeModelRawSize = activeDir?.let { calcSize(it) } ?: 0L
        val activeModelRedundantInsideDir = if (activeDir != null) {
            val activeCanonical = runCatching { activeDir.canonicalPath }.getOrDefault(activeDir.absolutePath)
            redundantFiles
                .filter { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath).startsWith(activeCanonical) }
                .sumOf { calcSize(it) }
        } else {
            0L
        }
        val activeModelProtectedSize = (activeModelRawSize - activeModelRedundantInsideDir).coerceAtLeast(0L)

        val learningDataSize = measureLearningDataSize(appCtx) + pinnedAudioSize
        val databasesSize = measureDatabasesSize(appCtx)
        val otherPrivateSize = measureOtherFilesDirBytes(appCtx, modelsRoot, redundantFiles)

        val items = mutableListOf<StorageItemBreakdown>()

        // 1. 可清理项（排在前面或突出显示）
        items.add(
            StorageItemBreakdown(
                id = CAT_LEGACY_EXTERNAL,
                title = "旧版外部残留模型与文件",
                subtitle = "迁移到应用内部后遗留的外部大文件副本（删除不影响当前离线模型）",
                sizeBytes = legacyExternalSize,
                isCleanable = true,
                detailNote = if (legacyExternalSize > 0L) "发现旧版外部残留，建议立即清理释放" else "已无旧版外部残留"
            )
        )
        items.add(
            StorageItemBreakdown(
                id = CAT_INACTIVE_MODELS,
                title = "未激活 / 重复导入的离线模型",
                subtitle = "非当前正在使用的多余离线模型副本（共 ${inactiveModelDirs.size} 个目录，删除不影响当前朗读）",
                sizeBytes = inactiveModelsSize,
                isCleanable = true,
                detailNote = if (inactiveModelDirs.isNotEmpty()) inactiveModelDirs.joinToString(", ") { it.name } else ""
            )
        )
        items.add(
            StorageItemBreakdown(
                id = CAT_MODEL_REDUNDANT,
                title = "语音模型冗余文件",
                subtitle = "Kokoro 2.0+ 不再使用的 espeak-ng-data 与重复词典副本（清理不影响发音）",
                sizeBytes = redundantSize,
                isCleanable = true
            )
        )
        items.add(
            StorageItemBreakdown(
                id = CAT_TEMP_CACHE,
                title = "临时缓存与合成试听缓存",
                subtitle = "试听 WAV、解压暂存、导入缓存及系统代码缓存（可随时安全清理）",
                sizeBytes = tempCacheSize,
                isCleanable = true
            )
        )
        items.add(
            StorageItemBreakdown(
                id = CAT_UNPINNED_ONLINE_AUDIO,
                title = "普通在线词典音频缓存",
                subtitle = "未收藏的联网保底 MP3 缓存（共 ${unpinnedAudioFiles.size} 词；已收藏真人原声不受影响）",
                sizeBytes = unpinnedAudioSize,
                isCleanable = true
            )
        )

        // 2. 不可清理项（核心资产受保护）
        items.add(
            StorageItemBreakdown(
                id = CAT_ACTIVE_MODEL,
                title = "当前激活的离线语音模型",
                subtitle = if (activeDir != null) {
                    "当前正在使用 [${activeDir.name}]（不可清理，如需更换或卸载请前往语音与模型设置）"
                } else {
                    "当前尚未激活本地离线模型"
                },
                sizeBytes = activeModelProtectedSize,
                isCleanable = false
            )
        )
        items.add(
            StorageItemBreakdown(
                id = CAT_LEARNING_DATA,
                title = "词书、学习进度与错题记录",
                subtitle = "包含全部词书、听写记录、熟词表、封面、已收藏原声（${pinnedAudioFiles.size} 词）与配置，不可清理",
                sizeBytes = learningDataSize,
                isCleanable = false
            )
        )
        items.add(
            StorageItemBreakdown(
                id = CAT_DATABASES,
                title = "本地离线词典数据库",
                subtitle = "百万词条本地释义与音标库（lexicon_master.db / lexicon_store.db / word_visuals.db），不可清理",
                sizeBytes = databasesSize,
                isCleanable = false
            )
        )

        if (otherPrivateSize > 0L) {
            items.add(
                StorageItemBreakdown(
                    id = CAT_OTHER_PRIVATE,
                    title = "共享词典与系统运行文件",
                    subtitle = "应用内部共享词典与必要运行辅助文件，不可清理",
                    sizeBytes = otherPrivateSize,
                    isCleanable = false
                )
            )
        }

        val cleanableBytes = items.filter { it.isCleanable }.sumOf { it.sizeBytes }
        val protectedBytes = items.filter { !it.isCleanable }.sumOf { it.sizeBytes }
        val totalBytes = cleanableBytes + protectedBytes

        AppStorageReport(
            totalBytes = totalBytes,
            cleanableBytes = cleanableBytes,
            protectedBytes = protectedBytes,
            items = items
        )
    }

    suspend fun cleanCategory(context: Context, categoryId: String): Long = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val modelsRoot = ModelDirectoryInspector.getInternalModelsDir(appCtx)
        val activeDir = resolveActiveModelDir(appCtx)

        when (categoryId) {
            CAT_TEMP_CACHE -> {
                var freed = 0L
                val targets = measureTempCacheTargets(appCtx, modelsRoot)
                for (target in targets) {
                    if (target == appCtx.cacheDir || target == appCtx.externalCacheDir || target == appCtx.codeCacheDir) {
                        freed += deleteChildrenOnly(target)
                    } else {
                        freed += deleteTarget(target)
                    }
                }
                freed
            }

            CAT_LEGACY_EXTERNAL -> {
                val legacyRoot = appCtx.getExternalFilesDir(null) ?: return@withContext 0L
                deleteChildrenOnly(legacyRoot)
            }

            CAT_INACTIVE_MODELS -> {
                var freed = 0L
                for (dir in listInactiveModelDirs(modelsRoot, activeDir)) {
                    freed += deleteTarget(dir)
                }
                freed
            }

            CAT_MODEL_REDUNDANT -> {
                var freed = 0L
                for (target in findActiveModelRedundantTargets(appCtx, modelsRoot, activeDir)) {
                    freed += deleteTarget(target)
                }
                freed
            }

            CAT_UNPINNED_ONLINE_AUDIO -> {
                var freed = 0L
                val entries = DictionaryAudioFallback.listCachedAudioFiles(appCtx)
                for (entry in entries) {
                    if (!entry.isPinned) {
                        val len = entry.file.length()
                        if (runCatching { entry.file.delete() }.getOrDefault(false)) {
                            freed += len
                        }
                    }
                }
                val cacheDir = DictionaryAudioFallback.getCacheDir(appCtx)
                cacheDir.listFiles()?.forEach { f ->
                    if (f.isFile && !f.name.endsWith(".mp3")) {
                        val len = f.length()
                        if (runCatching { f.delete() }.getOrDefault(false)) {
                            freed += len
                        }
                    }
                }
                freed
            }

            else -> 0L // 严禁清理不可清理分类
        }
    }

    suspend fun cleanAllSafeItems(context: Context): StorageCleanupResult = withContext(Dispatchers.IO) {
        val cleanableIds = listOf(
            CAT_LEGACY_EXTERNAL,
            CAT_INACTIVE_MODELS,
            CAT_MODEL_REDUNDANT,
            CAT_TEMP_CACHE,
            CAT_UNPINNED_ONLINE_AUDIO
        )
        var totalFreed = 0L
        var categoriesCleaned = 0
        for (id in cleanableIds) {
            val freed = cleanCategory(context, id)
            if (freed > 0L) {
                totalFreed += freed
                categoriesCleaned++
            }
        }
        StorageCleanupResult(freedBytes = totalFreed, cleanedCategories = categoriesCleaned)
    }

    private fun resolveActiveModelDir(appCtx: Context): File? {
        val settings = TtsSettingsRepository.getSettings()
        val configured = settings.activeModelFolderName.ifBlank { settings.getActiveSlot().modelFolderName }
        ModelDirectoryInspector.resolveModelDirectory(appCtx, configured)?.let { return it }

        val activeKey = ExternalTtsEngineManager.activeModelKey.value
        if (activeKey.startsWith(":internal:")) {
            val name = activeKey.removePrefix(":internal:")
            ModelDirectoryInspector.resolveModelDirectory(appCtx, name)?.let { return it }
        }
        return null
    }

    private fun listInactiveModelDirs(modelsRoot: File, activeDir: File?): List<File> {
        val activeName = activeDir?.name
        return modelsRoot.listFiles { f ->
            f.isDirectory && !f.name.startsWith(".") && (activeName == null || !f.name.equals(activeName, ignoreCase = true))
        }?.toList() ?: emptyList()
    }

    private fun measureTempCacheTargets(appCtx: Context, modelsRoot: File): List<File> {
        val list = mutableListOf<File>()
        list.add(appCtx.cacheDir)
        appCtx.externalCacheDir?.let { list.add(it) }
        appCtx.codeCacheDir.let { list.add(it) }
        modelsRoot.listFiles { f -> f.isDirectory && f.name.startsWith(".staging_") }?.forEach { list.add(it) }
        return list
    }

    private fun findActiveModelRedundantTargets(appCtx: Context, modelsRoot: File, activeDir: File?): List<File> {
        val targets = mutableListOf<File>()
        val sharedDir = File(modelsRoot, ".shared")
        if (sharedDir.exists()) {
            sharedDir.listFiles { f -> f.name.contains(".tmp_") }?.forEach { targets.add(it) }
        }

        if (activeDir != null && activeDir.exists()) {
            val scanned = ModelDirectoryInspector.findModelCoreFiles(activeDir)
            if (scanned.modelType == ModelArchitecture.KOKORO) {
                // 1. sherpa-onnx >= 2.0.0 不再使用 espeak-ng-data
                activeDir.walkTopDown().maxDepth(4).forEach { f ->
                    if (f.isDirectory && f.name.equals("espeak-ng-data", ignoreCase = true)) {
                        targets.add(f)
                    }
                }
                // 2. 若模型目录中同时存在 lexicon-en-us.txt 和一模一样的 lexicon.txt 副本，可安全清理重复的 lexicon.txt
                val modelSubDir = if (scanned.mainOnnxPath.isNotBlank()) {
                    File(scanned.mainOnnxPath).parentFile ?: activeDir
                } else {
                    activeDir
                }
                val usLex = File(modelSubDir, "lexicon-en-us.txt")
                val dupLex = File(modelSubDir, "lexicon.txt")
                if (usLex.exists() && usLex.length() > 100_000L && dupLex.exists() && dupLex.length() == usLex.length()) {
                    targets.add(dupLex)
                }
                // 3. 若激活模型自带 lexicon，则 .shared/lexicon-en-us.txt 也可安全清理
                val sharedLex = File(sharedDir, "lexicon-en-us.txt")
                if (scanned.lexiconPath.isNotBlank() && sharedLex.exists()) {
                    val scannedCanonical = runCatching { File(scanned.lexiconPath).canonicalPath }.getOrDefault("")
                    val sharedCanonical = runCatching { sharedLex.canonicalPath }.getOrDefault("")
                    if (scannedCanonical != sharedCanonical) {
                        targets.add(sharedLex)
                    }
                }
            }
        }
        return targets
    }

    private fun measureNonMp3FallbackFiles(appCtx: Context): Long {
        val dir = DictionaryAudioFallback.getCacheDir(appCtx)
        return dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".mp3") }?.sumOf { it.length() } ?: 0L
    }

    private fun measureLearningDataSize(appCtx: Context): Long {
        var total = 0L
        val filesRoot = appCtx.filesDir
        val knownFiles = listOf(
            "wordbooks_meta.json",
            "dictation_sessions.json",
            "error_batches.json",
            "daily_task_progress.json",
            "tts_settings.json"
        )
        for (name in knownFiles) {
            val f = File(filesRoot, name)
            if (f.isFile) total += f.length()
        }
        filesRoot.listFiles { f -> f.isFile && f.name.startsWith("words_") && f.name.endsWith(".json") }
            ?.forEach { total += it.length() }

        val coversDir = File(filesRoot, "covers")
        if (coversDir.exists()) total += calcSize(coversDir)

        val sharedPrefsDir = File(appCtx.applicationInfo.dataDir, "shared_prefs")
        if (sharedPrefsDir.exists()) total += calcSize(sharedPrefsDir)

        return total
    }

    private fun measureDatabasesSize(appCtx: Context): Long {
        val dbDir = File(appCtx.applicationInfo.dataDir, "databases")
        return if (dbDir.exists()) calcSize(dbDir) else 0L
    }

    private fun measureOtherFilesDirBytes(
        appCtx: Context,
        modelsRoot: File,
        redundantTargets: List<File>
    ): Long {
        val filesRoot = appCtx.filesDir
        val excludedNames = setOf(
            "tts_models",
            "dict_fallback_audio",
            "covers",
            "wordbooks_meta.json",
            "dictation_sessions.json",
            "error_batches.json",
            "daily_task_progress.json",
            "tts_settings.json"
        )
        var total = 0L
        filesRoot.listFiles()?.forEach { child ->
            val name = child.name
            if (name !in excludedNames && !(child.isFile && name.startsWith("words_") && name.endsWith(".json"))) {
                total += calcSize(child)
            }
        }
        val sharedDir = File(modelsRoot, ".shared")
        if (sharedDir.exists()) {
            val redundantSet = redundantTargets.mapNotNull { runCatching { it.canonicalPath }.getOrNull() }.toSet()
            sharedDir.listFiles()?.forEach { f ->
                val canonical = runCatching { f.canonicalPath }.getOrNull()
                if (canonical == null || canonical !in redundantSet) {
                    total += calcSize(f)
                }
            }
        }
        return total
    }

    private fun calcSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        var sum = 0L
        file.listFiles()?.forEach { sum += calcSize(it) }
        return sum
    }

    private fun deleteChildrenOnly(dir: File): Long {
        if (!dir.exists() || !dir.isDirectory) return 0L
        var freed = 0L
        dir.listFiles()?.forEach { child ->
            freed += deleteTarget(child)
        }
        return freed
    }

    private fun deleteTarget(target: File): Long {
        if (!target.exists()) return 0L
        val size = calcSize(target)
        val deleted = if (target.isDirectory) target.deleteRecursively() else target.delete()
        return if (deleted) size else 0L
    }
}
