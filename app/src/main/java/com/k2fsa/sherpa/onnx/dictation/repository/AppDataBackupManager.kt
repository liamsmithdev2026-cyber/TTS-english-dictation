package com.k2fsa.sherpa.onnx.dictation.repository

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine
import com.k2fsa.sherpa.onnx.dictation.model.DisplaySettingsRepository
import com.k2fsa.sherpa.onnx.dictation.model.PromptTemplatesRepository
import com.k2fsa.sherpa.onnx.dictation.model.TtsSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 全量应用数据备份与恢复管理器（用于换机迁移或卸载重装签名包后无损继承全部学习进度与词库）。
 * 包含：
 * 1. filesDir 全部词书 JSON、听写历史、错题批次、每日进度、封面图与联网音频缓存（自动排除体积巨大的语音模型 models/）；
 * 2. SQLite 主数据库 lexicon_master.db 与补充数据库 lexicon_store.db（导出前强制 WAL checkpoint 落盘）；
 * 3. 应用全部 SharedPreferences 配置与全局熟词表（保留强类型 JSON 快照，导入时同步 commit 写盘并热重载内存流）。
 */
object AppDataBackupManager {

    private val gson = Gson()
    private const val STORE_DB_NAME = "lexicon_store.db"
    private const val VISUAL_DB_NAME = WordVisualRepository.VISUAL_DB_NAME

    data class BackupSummary(
        val wordbooksCount: Int,
        val filesCount: Int,
        val prefsCount: Int,
        val hasMasterDb: Boolean,
        val hasStoreDb: Boolean,
        val hasVisualDb: Boolean = false,
        val visualEntriesCount: Int = 0
    )

    suspend fun exportFullBackup(
        context: Context,
        outputStream: OutputStream,
        repository: WordbookRepository
    ): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val appCtx = context.applicationContext
            LexiconSqliteEngine.initialize(appCtx)

            var filesCount = 0
            var prefsCount = 0
            var wordbooksCount = repository.wordbooksFlow.value.size
            var hasMasterDb = false
            var hasStoreDb = false
            var hasVisualDb = false
            var visualEntriesCount = 0

            ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
                // 1. 导出 filesDir（跳过 models/ 与临时文件）
                val filesRoot = appCtx.filesDir
                if (filesRoot.exists()) {
                    val allFiles = filesRoot.walkTopDown()
                        .onEnter { dir ->
                            if (dir == filesRoot) true
                            else {
                                val rel = dir.relativeTo(filesRoot).invariantSeparatorsPath
                                !rel.equals("models", ignoreCase = true) &&
                                    !rel.startsWith("models/", ignoreCase = true) &&
                                    !rel.equals("tts_models", ignoreCase = true) &&
                                    !rel.startsWith("tts_models/", ignoreCase = true)
                            }
                        }
                        .filter { it.isFile && !it.name.endsWith(".tmp") }
                        .toList()

                    for (file in allFiles) {
                        val rel = file.relativeTo(filesRoot).invariantSeparatorsPath
                        zos.putNextEntry(ZipEntry("files/$rel"))
                        FileInputStream(file).use { input -> input.copyTo(zos) }
                        zos.closeEntry()
                        filesCount++
                    }
                }

                // 2. 导出主 SQLite 数据库 (lexicon_master.db)，内部已触发 PRAGMA wal_checkpoint(TRUNCATE)
                val masterDbFile = appCtx.getDatabasePath("lexicon_master.db")
                if (masterDbFile.exists()) {
                    zos.putNextEntry(ZipEntry("databases/lexicon_master.db"))
                    LexiconSqliteEngine.exportDatabase(appCtx, zos).getOrThrow()
                    zos.closeEntry()
                    hasMasterDb = true
                }

                // 3. 导出补充数据库 (lexicon_store.db)，先 checkpoint 再恢复打开
                val storeDbFile = appCtx.getDatabasePath(STORE_DB_NAME)
                if (storeDbFile.exists()) {
                    LexiconDatabaseRepository.checkpointAndCloseForBackup()
                    try {
                        zos.putNextEntry(ZipEntry("databases/$STORE_DB_NAME"))
                        FileInputStream(storeDbFile).use { input -> input.copyTo(zos) }
                        zos.closeEntry()
                        hasStoreDb = true
                    } finally {
                        LexiconDatabaseRepository.initialize(appCtx)
                    }
                }

                // 3.5 导出独立视觉图解数据库 (word_visuals.db)，先 WAL checkpoint 落盘再恢复打开
                val visualDbFile = appCtx.getDatabasePath(VISUAL_DB_NAME)
                if (visualDbFile.exists() && visualDbFile.length() > 0L) {
                    visualEntriesCount = WordVisualRepository.getEntryCount(appCtx)
                    WordVisualRepository.checkpointAndCloseForBackup()
                    try {
                        zos.putNextEntry(ZipEntry("databases/$VISUAL_DB_NAME"))
                        FileInputStream(visualDbFile).use { input -> input.copyTo(zos) }
                        zos.closeEntry()
                        hasVisualDb = true
                    } finally {
                        WordVisualRepository.initialize(appCtx)
                    }
                }

                // 4. 导出全部 SharedPreferences 强类型快照
                val prefsDir = File(appCtx.applicationInfo.dataDir, "shared_prefs")
                val prefNames = if (prefsDir.exists()) {
                    prefsDir.listFiles { f -> f.isFile && f.name.endsWith(".xml") }
                        ?.map { it.name.removeSuffix(".xml") }
                        ?.filter { name ->
                            !name.startsWith("WebView", ignoreCase = true) &&
                                !name.startsWith("org.chromium", ignoreCase = true)
                        }
                        ?.sorted()
                        ?: emptyList()
                } else {
                    emptyList()
                }

                for (prefName in prefNames) {
                    val sp = appCtx.getSharedPreferences(prefName, Context.MODE_PRIVATE)
                    val entriesArray = JsonArray()
                    for ((key, value) in sp.all) {
                        if (value == null) continue
                        val obj = JsonObject()
                        obj.addProperty("key", key)
                        when (value) {
                            is String -> {
                                obj.addProperty("type", "STRING")
                                obj.addProperty("value", value)
                            }
                            is Int -> {
                                obj.addProperty("type", "INT")
                                obj.addProperty("value", value)
                            }
                            is Long -> {
                                obj.addProperty("type", "LONG")
                                obj.addProperty("value", value)
                            }
                            is Float -> {
                                obj.addProperty("type", "FLOAT")
                                obj.addProperty("value", value)
                            }
                            is Boolean -> {
                                obj.addProperty("type", "BOOLEAN")
                                obj.addProperty("value", value)
                            }
                            is Set<*> -> {
                                obj.addProperty("type", "STRING_SET")
                                val arr = JsonArray()
                                value.filterIsInstance<String>().forEach { arr.add(it) }
                                obj.add("value", arr)
                            }
                        }
                        if (obj.has("type")) {
                            entriesArray.add(obj)
                        }
                    }
                    zos.putNextEntry(ZipEntry("prefs/$prefName.json"))
                    zos.write(gson.toJson(entriesArray).toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                    prefsCount++
                }

                // 5. 写入 manifest.json
                val manifest = JsonObject().apply {
                    addProperty("formatVersion", 1)
                    addProperty("exportedAt", System.currentTimeMillis())
                    addProperty("packageName", appCtx.packageName)
                    addProperty("wordbooksCount", wordbooksCount)
                    addProperty("filesCount", filesCount)
                    addProperty("prefsCount", prefsCount)
                    addProperty("hasMasterDb", hasMasterDb)
                    addProperty("hasStoreDb", hasStoreDb)
                    addProperty("hasVisualDb", hasVisualDb)
                    addProperty("visualEntriesCount", visualEntriesCount)
                }
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write(gson.toJson(manifest).toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            BackupSummary(
                wordbooksCount = wordbooksCount,
                filesCount = filesCount,
                prefsCount = prefsCount,
                hasMasterDb = hasMasterDb,
                hasStoreDb = hasStoreDb,
                hasVisualDb = hasVisualDb,
                visualEntriesCount = visualEntriesCount
            )
        }
    }

    suspend fun importFullBackup(
        context: Context,
        inputStream: InputStream,
        repository: WordbookRepository
    ): Result<BackupSummary> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val stagingRoot = File(appCtx.cacheDir, "backup_restore_${System.currentTimeMillis()}")
        stagingRoot.mkdirs()

        try {
            val canonicalRoot = stagingRoot.canonicalPath + File.separator
            var extractedEntries = 0

            ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val safeName = entry.name.replace('\\', '/').trimStart('/')
                        if (safeName.isNotBlank()) {
                            val outFile = File(stagingRoot, safeName)
                            val outCanonical = outFile.canonicalPath
                            if (!outCanonical.startsWith(canonicalRoot)) {
                                throw SecurityException("Unsafe zip entry path: $safeName")
                            }
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                zis.copyTo(fos)
                            }
                            extractedEntries++
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val manifestFile = File(stagingRoot, "manifest.json")
            val filesStagingDir = File(stagingRoot, "files")
            val masterDbStaging = File(stagingRoot, "databases/lexicon_master.db")
            val storeDbStaging = File(stagingRoot, "databases/$STORE_DB_NAME")
            val visualDbStaging = File(stagingRoot, "databases/$VISUAL_DB_NAME")
            val prefsStagingDir = File(stagingRoot, "prefs")

            val hasRecognizedContent = manifestFile.exists() ||
                masterDbStaging.exists() ||
                visualDbStaging.exists() ||
                File(filesStagingDir, "wordbooks_meta.json").exists() ||
                (filesStagingDir.exists() && filesStagingDir.walkTopDown().any { it.isFile }) ||
                (prefsStagingDir.exists() && prefsStagingDir.listFiles()?.isNotEmpty() == true)

            if (extractedEntries == 0 || !hasRecognizedContent) {
                throw IllegalArgumentException("所选文件不是有效的学习数据备份包")
            }

            // 1. 恢复 files/（绝不触碰本机 models/ 目录）
            var filesCount = 0
            if (filesStagingDir.exists()) {
                val filesRoot = appCtx.filesDir
                // 清理旧的词书/历史数据文件，避免被覆盖后残留幽灵词书
                filesRoot.listFiles()?.forEach { child ->
                    if (child.isFile && (child.name == "wordbooks_meta.json" ||
                            (child.name.startsWith("words_") && child.name.endsWith(".json")) ||
                            child.name == "dictation_sessions.json" ||
                            child.name == "error_batches.json" ||
                            child.name == "daily_task_progress.json")
                    ) {
                        child.delete()
                    }
                }

                val restoredFiles = filesStagingDir.walkTopDown()
                    .onEnter { dir ->
                        if (dir == filesStagingDir) true
                        else {
                            val rel = dir.relativeTo(filesStagingDir).invariantSeparatorsPath
                            !rel.equals("models", ignoreCase = true) &&
                                !rel.startsWith("models/", ignoreCase = true) &&
                                !rel.equals("tts_models", ignoreCase = true) &&
                                !rel.startsWith("tts_models/", ignoreCase = true)
                        }
                    }
                    .filter { it.isFile }
                    .toList()

                for (src in restoredFiles) {
                    val rel = src.relativeTo(filesStagingDir).invariantSeparatorsPath
                    val dest = File(filesRoot, rel)
                    dest.parentFile?.mkdirs()
                    FileInputStream(src).use { input ->
                        FileOutputStream(dest).use { output ->
                            input.copyTo(output)
                        }
                    }
                    filesCount++
                }
            }

            // 2. 恢复主 SQLite 数据库 lexicon_master.db
            var hasMasterDb = false
            if (masterDbStaging.exists() && masterDbStaging.length() > 0L) {
                FileInputStream(masterDbStaging).use { fis ->
                    LexiconSqliteEngine.replaceDatabase(appCtx, fis).getOrThrow()
                }
                hasMasterDb = true
            }

            // 3. 恢复补充 SQLite 数据库 lexicon_store.db
            var hasStoreDb = false
            if (storeDbStaging.exists() && storeDbStaging.length() > 0L) {
                FileInputStream(storeDbStaging).use { fis ->
                    LexiconDatabaseRepository.replaceDatabaseFile(appCtx, fis)
                }
                hasStoreDb = true
            }

            // 3.5 恢复独立视觉图解数据库 word_visuals.db
            var hasVisualDb = false
            var visualEntriesCount = 0
            if (visualDbStaging.exists() && visualDbStaging.length() > 0L) {
                FileInputStream(visualDbStaging).use { fis ->
                    WordVisualRepository.replaceDatabaseFile(appCtx, fis)
                }
                hasVisualDb = true
                visualEntriesCount = WordVisualRepository.getEntryCount(appCtx)
            }

            // 4. 恢复 SharedPreferences 强类型快照
            var prefsCount = 0
            if (prefsStagingDir.exists()) {
                val prefJsonFiles = prefsStagingDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
                    ?: emptyArray()
                for (prefFile in prefJsonFiles) {
                    val prefName = prefFile.name.removeSuffix(".json")
                    val sp: SharedPreferences = appCtx.getSharedPreferences(prefName, Context.MODE_PRIVATE)
                    val editor = sp.edit().clear()
                    val array = runCatching {
                        JsonParser.parseString(prefFile.readText(Charsets.UTF_8)).asJsonArray
                    }.getOrNull() ?: continue

                    for (el in array) {
                        if (!el.isJsonObject) continue
                        val obj = el.asJsonObject
                        val key = obj.get("key")?.asString ?: continue
                        val type = obj.get("type")?.asString ?: continue
                        when (type) {
                            "STRING" -> editor.putString(key, obj.get("value")?.asString)
                            "INT" -> editor.putInt(key, obj.get("value")?.asInt ?: 0)
                            "LONG" -> editor.putLong(key, obj.get("value")?.asLong ?: 0L)
                            "FLOAT" -> editor.putFloat(key, obj.get("value")?.asFloat ?: 0f)
                            "BOOLEAN" -> editor.putBoolean(key, obj.get("value")?.asBoolean ?: false)
                            "STRING_SET" -> {
                                val arr = obj.getAsJsonArray("value")
                                val set = mutableSetOf<String>()
                                arr?.forEach { item ->
                                    if (item.isJsonPrimitive) set.add(item.asString)
                                }
                                editor.putStringSet(key, set)
                            }
                        }
                    }
                    editor.commit()
                    prefsCount++
                }
            }

            // 5. 热重载所有运行时仓库与 Flow
            DictationHistoryRepository.initialize(appCtx)
            MasteredWordsRegistry.reloadFromDisk(appCtx)
            DisplaySettingsRepository.reloadFromDisk(appCtx)
            NetworkAudioSettingsRepository.reloadFromDisk(appCtx)
            PromptTemplatesRepository.reloadFromDisk(appCtx)
            TtsSettingsRepository.initialize(appCtx)
            LexiconSqliteEngine.refreshDbStats(appCtx)
            repository.reloadAllFromDisk()
            DailyStudyLogRepository.refreshStats(appCtx)

            Result.success(
                BackupSummary(
                    wordbooksCount = repository.wordbooksFlow.value.size,
                    filesCount = filesCount,
                    prefsCount = prefsCount,
                    hasMasterDb = hasMasterDb,
                    hasStoreDb = hasStoreDb,
                    hasVisualDb = hasVisualDb,
                    visualEntriesCount = visualEntriesCount
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { stagingRoot.deleteRecursively() }
        }
    }
}
