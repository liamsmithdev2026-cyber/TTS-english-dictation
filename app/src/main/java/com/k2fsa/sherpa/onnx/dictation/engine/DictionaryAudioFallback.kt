package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import com.k2fsa.sherpa.onnx.dictation.repository.NetworkAudioSettingsRepository
import com.k2fsa.sherpa.onnx.dictation.repository.NetworkAuditRecord
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume

data class OnlineLookupResult(
    val audioDownloaded: Boolean,
    val mp3SizeBytes: Long = 0L,
    val phoneticUs: String = "",
    val phoneticUk: String = "",
    val errorMessage: String = ""
)

/**
 * 第一层外部保底：有道/百度词典真人发音直连与本地持久化缓存
 * 当本地 Sherpa-onnx 引擎 OOV 缺失、用户手动联网查音或能量检测失败时触发。
 * 1. 优先读取 File(context.filesDir, "dict_fallback_audio") 本地永久缓存
 * 2. 本地无缓存且联网时，依次拉取有道词典真人发音 MP3 / 百度词句发音 MP3 并持久化缓存
 * 3. 采用 Android 原生 MediaPlayer 播放，监听 onCompletion 唤醒协程继续听写循环
 */
object DictionaryAudioFallback {
    private const val TAG = "DictAudioFallback"
    private const val CACHE_DIR_NAME = "dict_fallback_audio"
    private const val PREFS_PINNED_ONLINE_AUDIO = "dict_pinned_online_audio"

    @Volatile
    private var activePlayer: MediaPlayer? = null
    private val playerLock = Any()

    fun isPlayingAudio(): Boolean = synchronized(playerLock) {
        runCatching { activePlayer?.isPlaying == true }.getOrDefault(false)
    }

    fun isNetworkAvailable(context: Context): Boolean {
        return try {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    fun markUserPinnedOnlineAudio(context: Context, word: String) {
        val cleanKey = PhraseTextPreprocessor.prepareTextForTts(word).lowercase().trim()
        if (cleanKey.isBlank()) return
        context.applicationContext
            .getSharedPreferences(PREFS_PINNED_ONLINE_AUDIO, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(cleanKey, true)
            .apply()
    }

    fun isUserPinnedOnlineAudio(context: Context, word: String): Boolean {
        val cleanKey = PhraseTextPreprocessor.prepareTextForTts(word).lowercase().trim()
        if (cleanKey.isBlank()) return false
        return context.applicationContext
            .getSharedPreferences(PREFS_PINNED_ONLINE_AUDIO, Context.MODE_PRIVATE)
            .getBoolean(cleanKey, false)
    }

    fun shouldPreferCachedOnlineAudio(context: Context, word: String): Boolean {
        return isUserPinnedOnlineAudio(context, word) ||
            NetworkAudioSettingsRepository.getSettings(context).preferCachedAudioOverLocal
    }

    fun getPinnedWordsCount(context: Context): Int {
        return context.applicationContext
            .getSharedPreferences(PREFS_PINNED_ONLINE_AUDIO, Context.MODE_PRIVATE)
            .all
            .count { it.value == true }
    }

    data class CachedAudioEntry(
        val file: File,
        val wordDisplay: String,
        val accentLabel: String,
        val sizeBytes: Long,
        val lastModified: Long,
        val isPinned: Boolean
    )

    data class AudioCacheStats(
        val fileCount: Int = 0,
        val totalBytes: Long = 0L,
        val pinnedCount: Int = 0
    )

    fun listCachedAudioFiles(context: Context): List<CachedAudioEntry> {
        val dir = getCacheDir(context)
        val pinnedPrefs = context.applicationContext
            .getSharedPreferences(PREFS_PINNED_ONLINE_AUDIO, Context.MODE_PRIVATE)
            .all
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".mp3") && it.length() > 500 } ?: emptyList()
        return files.map { f ->
            val rawName = f.name.removeSuffix(".mp3")
            val (wordPart, accentLabel) = when {
                rawName.endsWith("_true") -> rawName.removeSuffix("_true") to "英音"
                rawName.endsWith("_uk") -> rawName.removeSuffix("_uk") to "英音"
                rawName.endsWith("_false") -> rawName.removeSuffix("_false") to "美音"
                rawName.endsWith("_us") -> rawName.removeSuffix("_us") to "美音"
                else -> rawName to "默认"
            }
            val displayWord = wordPart.replace("_", " ")
            CachedAudioEntry(
                file = f,
                wordDisplay = displayWord,
                accentLabel = accentLabel,
                sizeBytes = f.length(),
                lastModified = f.lastModified(),
                isPinned = pinnedPrefs[displayWord.lowercase()] == true
            )
        }.sortedByDescending { it.lastModified }
    }

    fun getCacheStats(context: Context): AudioCacheStats {
        val entries = listCachedAudioFiles(context)
        return AudioCacheStats(
            fileCount = entries.size,
            totalBytes = entries.sumOf { it.sizeBytes },
            pinnedCount = getPinnedWordsCount(context)
        )
    }

    fun deleteCacheFile(file: File): Boolean {
        return runCatching { file.delete() }.getOrDefault(false)
    }

    fun clearAllCache(context: Context): Int {
        var deleted = 0
        getCacheDir(context).listFiles()?.forEach { f ->
            if (f.isFile && runCatching { f.delete() }.getOrDefault(false)) {
                deleted++
            }
        }
        context.applicationContext
            .getSharedPreferences(PREFS_PINNED_ONLINE_AUDIO, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
        return deleted
    }

    suspend fun playCachedAudioIfExists(context: Context, word: String, isUk: Boolean): Boolean {
        val cleanWord = PhraseTextPreprocessor.prepareTextForTts(word)
        if (cleanWord.isBlank()) return false
        val existing = getExistingCacheFile(context, cleanWord, isUk)
            ?: getExistingCacheFile(context, cleanWord, !isUk)
            ?: return false
        Log.i(TAG, "播放本地已记录在线原声缓存: ${existing.name}")
        TtsDiagnosticState.recordDictionaryFallback(word, cleanWord, isCached = true)
        return playMp3File(existing)
    }

    fun getCacheDir(context: Context): File {
        val dir = File(context.filesDir, CACHE_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    /**
     * 获取标准缓存文件对象，兼容两种命名规范：
     * 1. 规范要求：${word.lowercase()}_${isUk}.mp3 (例如: baptise_false.mp3, baptise_true.mp3)
     * 2. 语义别名：${word.lowercase()}_${if (isUk) "uk" else "us"}.mp3
     */
    fun getCacheFile(context: Context, word: String, isUk: Boolean): File {
        val cleanWord = word.trim().lowercase().replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return File(getCacheDir(context), "${cleanWord}_${isUk}.mp3")
    }

    private fun getAltCacheFile(context: Context, word: String, isUk: Boolean): File {
        val cleanWord = word.trim().lowercase().replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val suffix = if (isUk) "uk" else "us"
        return File(getCacheDir(context), "${cleanWord}_$suffix.mp3")
    }

    fun getExistingCacheFile(context: Context, word: String, isUk: Boolean): File? {
        val f1 = getCacheFile(context, word, isUk)
        if (f1.exists() && f1.length() > 500) return f1
        val f2 = getAltCacheFile(context, word, isUk)
        if (f2.exists() && f2.length() > 500) return f2
        return null
    }

    /**
     * 下载词典真人发音 MP3 并写入永久缓存
     * 美音: type=2, 英音: type=1
     * 单单词优先请求有道词典真人 MP3，失败时自动降级到百度英语发音；
     * 短语（allowPhrase = true 时）通过百度英语发音拉取并缓存。
     */
    suspend fun downloadAudio(
        context: Context,
        word: String,
        isUk: Boolean,
        forceRefresh: Boolean = false,
        allowPhrase: Boolean = false,
        auditActionType: String = "自动保底",
        ignoreUserDisabledSetting: Boolean = false
    ): File? = withContext(Dispatchers.IO) {
        val cleanWord = PhraseTextPreprocessor.prepareTextForTts(word)
        if (cleanWord.isBlank()) return@withContext null

        val accentStr = if (isUk) "UK" else "US"
        val settings = NetworkAudioSettingsRepository.getSettings(context)

        val targetFile = getCacheFile(context, cleanWord, isUk)
        if (!forceRefresh && targetFile.exists() && targetFile.length() > 500) {
            return@withContext targetFile
        }

        if (!ignoreUserDisabledSetting && !settings.autoOnlineFallbackEnabled) {
            NetworkAudioSettingsRepository.appendAuditLog(
                context,
                NetworkAuditRecord(
                    word = cleanWord,
                    accent = accentStr,
                    actionType = "纯离线跳过",
                    provider = "本地策略拦截",
                    requestUrl = "",
                    httpCode = 0,
                    bytes = 0L,
                    durationMs = 0L,
                    success = false,
                    detail = "已关闭【自动联网保底】，跳过网络请求直接转入系统原生 TTS"
                )
            )
            return@withContext null
        }

        val isPhrase = cleanWord.contains(" ")
        if (isPhrase && !allowPhrase) {
            if (!forceRefresh) {
                val existing = getExistingCacheFile(context, cleanWord, isUk)
                if (existing != null) return@withContext existing
            }
            return@withContext null
        }
        if (isPhrase && !ignoreUserDisabledSetting && !settings.allowPhraseOnlineFallback) {
            NetworkAudioSettingsRepository.appendAuditLog(
                context,
                NetworkAuditRecord(
                    word = cleanWord,
                    accent = accentStr,
                    actionType = "纯离线跳过",
                    provider = "短语联网已关闭",
                    requestUrl = "",
                    httpCode = 0,
                    bytes = 0L,
                    durationMs = 0L,
                    success = false,
                    detail = "已关闭【短语允许联网保底】，直接转入系统原生 TTS"
                )
            )
            return@withContext null
        }

        if (!isNetworkAvailable(context)) {
            Log.w(TAG, "当前设备离线，跳过网络下载: '$cleanWord'")
            NetworkAudioSettingsRepository.appendAuditLog(
                context,
                NetworkAuditRecord(
                    word = cleanWord,
                    accent = accentStr,
                    actionType = auditActionType,
                    provider = "无网络连接",
                    requestUrl = "",
                    httpCode = -1,
                    bytes = 0L,
                    durationMs = 0L,
                    success = false,
                    detail = "设备当前离线，已跳过联网避免超时阻塞"
                )
            )
            return@withContext if (targetFile.exists() && targetFile.length() > 500) targetFile else null
        }

        val encodedWord = java.net.URLEncoder.encode(cleanWord, "UTF-8").replace("+", "%20")
        val type = if (isUk) 1 else 2
        val baiduLan = if (isUk) "uk" else "en"

        val youdaoUrl = "https://dict.youdao.com/dictvoice?type=$type&audio=$encodedWord"
        val baiduUrl = "https://fanyi.baidu.com/gettts?lan=$baiduLan&text=$encodedWord&spd=3&source=web"
        val baiduEnUrl = "https://fanyi.baidu.com/gettts?lan=en&text=$encodedWord&spd=3&source=web"
        val customUrl = NetworkAudioSettingsRepository.buildCustomUrl(
            settings.customAudioUrlTemplate,
            encodedWord,
            isUk
        )

        val candidates = buildList {
            if (isPhrase) {
                if (settings.providerOrder == com.k2fsa.sherpa.onnx.dictation.repository.OnlineProviderOrder.CUSTOM_FIRST && customUrl != null) {
                    add("自定义接口" to customUrl)
                }
                add("百度英语 TTS" to baiduUrl)
                if (baiduEnUrl != baiduUrl) add("百度英语 TTS(en)" to baiduEnUrl)
                if (customUrl != null && settings.providerOrder != com.k2fsa.sherpa.onnx.dictation.repository.OnlineProviderOrder.CUSTOM_FIRST) {
                    add("自定义接口" to customUrl)
                }
            } else {
                when (settings.providerOrder) {
                    com.k2fsa.sherpa.onnx.dictation.repository.OnlineProviderOrder.BAIDU_FIRST -> {
                        add("百度英语 TTS" to baiduUrl)
                        if (baiduEnUrl != baiduUrl) add("百度英语 TTS(en)" to baiduEnUrl)
                        add("有道词典真人" to youdaoUrl)
                        if (customUrl != null) add("自定义接口" to customUrl)
                    }
                    com.k2fsa.sherpa.onnx.dictation.repository.OnlineProviderOrder.CUSTOM_FIRST -> {
                        if (customUrl != null) add("自定义接口" to customUrl)
                        add("有道词典真人" to youdaoUrl)
                        add("百度英语 TTS" to baiduUrl)
                        if (baiduEnUrl != baiduUrl) add("百度英语 TTS(en)" to baiduEnUrl)
                    }
                    com.k2fsa.sherpa.onnx.dictation.repository.OnlineProviderOrder.YOUDAO_FIRST -> {
                        add("有道词典真人" to youdaoUrl)
                        add("百度英语 TTS" to baiduUrl)
                        if (baiduEnUrl != baiduUrl) add("百度英语 TTS(en)" to baiduEnUrl)
                        if (customUrl != null) add("自定义接口" to customUrl)
                    }
                }
            }
        }

        val timeout = settings.timeoutPreset
        val tempFile = File(getCacheDir(context), "${targetFile.name}.downloading")
        try {
            for ((providerName, startUrl) in candidates) {
                val startMs = System.currentTimeMillis()
                val dl = downloadUrlToFile(startUrl, tempFile, timeout.connectMs, timeout.readMs)
                val costMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

                if (dl.success) {
                    if (targetFile.exists()) targetFile.delete()
                    if (tempFile.renameTo(targetFile)) {
                        val bytes = targetFile.length()
                        Log.i(TAG, "词典发音下载并缓存成功: '$cleanWord' [$providerName] (${bytes}B, ${costMs}ms)")
                        NetworkAudioSettingsRepository.appendAuditLog(
                            context,
                            NetworkAuditRecord(
                                word = cleanWord,
                                accent = accentStr,
                                actionType = auditActionType,
                                provider = providerName,
                                requestUrl = startUrl,
                                httpCode = dl.httpCode,
                                bytes = bytes,
                                durationMs = costMs,
                                success = true,
                                detail = "成功拉取并写入缓存 (${targetFile.name})"
                            )
                        )
                        return@withContext targetFile
                    }
                } else {
                    NetworkAudioSettingsRepository.appendAuditLog(
                        context,
                        NetworkAuditRecord(
                            word = cleanWord,
                            accent = accentStr,
                            actionType = auditActionType,
                            provider = providerName,
                            requestUrl = startUrl,
                            httpCode = dl.httpCode,
                            bytes = dl.bytes,
                            durationMs = costMs,
                            success = false,
                            detail = dl.errorMsg.ifBlank { "请求失败，尝试下一候选源" }
                        )
                    )
                }
            }
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
        null
    }

    private data class HttpDownloadAttempt(
        val success: Boolean,
        val httpCode: Int = 0,
        val bytes: Long = 0L,
        val errorMsg: String = ""
    )

    private fun downloadUrlToFile(
        startUrl: String,
        tempFile: File,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): HttpDownloadAttempt {
        var currentUrl = startUrl
        var connection: HttpURLConnection? = null
        var lastCode = 0
        try {
            var redirectCount = 0
            while (redirectCount < 5) {
                val url = URL(currentUrl)
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = connectTimeoutMs
                conn.readTimeout = readTimeoutMs
                conn.instanceFollowRedirects = false
                conn.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                )
                conn.setRequestProperty("Accept", "*/*")

                val code = conn.responseCode
                lastCode = code
                if (code in listOf(
                        HttpURLConnection.HTTP_MOVED_PERM,
                        HttpURLConnection.HTTP_MOVED_TEMP,
                        HttpURLConnection.HTTP_SEE_OTHER,
                        307,
                        308
                    )
                ) {
                    val location = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (!location.isNullOrBlank()) {
                        currentUrl = if (location.startsWith("http://") || location.startsWith("https://")) {
                            location
                        } else {
                            URL(url, location).toString()
                        }
                        redirectCount++
                        continue
                    } else {
                        return HttpDownloadAttempt(false, httpCode = code, errorMsg = "重定向缺少 Location")
                    }
                } else if (code == HttpURLConnection.HTTP_OK) {
                    connection = conn
                    break
                } else {
                    Log.w(TAG, "下载词典音频 HTTP 错误: $code (URL: $currentUrl)")
                    conn.disconnect()
                    return HttpDownloadAttempt(false, httpCode = code, errorMsg = "HTTP 状态码 $code")
                }
            }

            val validConn = connection
            if (validConn != null && validConn.responseCode == HttpURLConnection.HTTP_OK) {
                validConn.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output)
                    }
                }
                val len = if (tempFile.exists()) tempFile.length() else 0L
                if (len > 500) {
                    return HttpDownloadAttempt(true, httpCode = HttpURLConnection.HTTP_OK, bytes = len)
                }
                Log.w(TAG, "下载的词典音频过小或无效: $len 字节 ($startUrl)")
                tempFile.delete()
                return HttpDownloadAttempt(false, httpCode = HttpURLConnection.HTTP_OK, bytes = len, errorMsg = "返回音频过小 (${len}B)")
            }
            return HttpDownloadAttempt(false, httpCode = lastCode, errorMsg = "未建立有效 HTTP 200 连接")
        } catch (e: Exception) {
            Log.w(TAG, "网络下载词典音频失败: $startUrl (${e.message})")
            return HttpDownloadAttempt(false, httpCode = lastCode, errorMsg = e.message ?: "网络异常")
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * 长按词条或联网审查页主动联网查询：
     * 1. 强制联网拉取最新真人发音 MP3 并永久记录到本地 + 锁定为优先在线原声
     * 2. 按设置决定是否同步查询在线音标 (usphone / ukphone)
     * 3. 后台静默补齐另一口音缓存
     */
    suspend fun fetchOnlinePronunciationAndRecord(
        context: Context,
        rawWord: String,
        isUk: Boolean,
        auditActionType: String = "长按查音",
        pinAfterFetch: Boolean = true
    ): OnlineLookupResult = withContext(Dispatchers.IO) {
        val cleanWord = PhraseTextPreprocessor.prepareTextForTts(rawWord)
        if (cleanWord.isBlank()) {
            return@withContext OnlineLookupResult(audioDownloaded = false, errorMessage = "无效词条")
        }
        if (!isNetworkAvailable(context)) {
            return@withContext OnlineLookupResult(audioDownloaded = false, errorMessage = "当前无网络连接")
        }

        val settings = NetworkAudioSettingsRepository.getSettings(context)
        val downloaded = downloadAudio(
            context = context,
            word = cleanWord,
            isUk = isUk,
            forceRefresh = true,
            allowPhrase = true,
            auditActionType = auditActionType,
            ignoreUserDisabledSetting = true
        )
        var usPhone = ""
        var ukPhone = ""
        if (settings.fetchOnlinePhoneticOnLookup && !cleanWord.contains(" ")) {
            val encoded = java.net.URLEncoder.encode(cleanWord, "UTF-8")
            val apiUrlStr = "https://dict.youdao.com/jsonapi_s?doctype=json&jsonversion=4&q=$encoded"
            val tStart = System.currentTimeMillis()
            var code = 0
            runCatching {
                val conn = (URL(apiUrlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 2500
                    readTimeout = 2500
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                }
                try {
                    code = conn.responseCode
                    if (code == HttpURLConnection.HTTP_OK) {
                        val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
                        val root = JSONObject(jsonText)
                        val wordArr = root.optJSONObject("ec")?.optJSONArray("word")
                        if (wordArr != null && wordArr.length() > 0) {
                            val first = wordArr.optJSONObject(0)
                            usPhone = first?.optString("usphone", "")?.trim().orEmpty()
                            ukPhone = first?.optString("ukphone", "")?.trim().orEmpty()
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }
            val costMs = (System.currentTimeMillis() - tStart).coerceAtLeast(1L)
            NetworkAudioSettingsRepository.appendAuditLog(
                context,
                NetworkAuditRecord(
                    word = cleanWord,
                    accent = if (isUk) "UK" else "US",
                    actionType = "音标查询",
                    provider = "有道词典 JSON",
                    requestUrl = apiUrlStr,
                    httpCode = code,
                    bytes = 0L,
                    durationMs = costMs,
                    success = (usPhone.isNotBlank() || ukPhone.isNotBlank()),
                    detail = if (usPhone.isNotBlank() || ukPhone.isNotBlank()) "美[$usPhone] 英[$ukPhone]" else "未返回音标字段"
                )
            )
        }

        if (downloaded != null) {
            if (pinAfterFetch) {
                markUserPinnedOnlineAudio(context, rawWord)
            }
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    downloadAudio(
                        context = context,
                        word = cleanWord,
                        isUk = !isUk,
                        forceRefresh = false,
                        allowPhrase = true,
                        auditActionType = "双口音补全",
                        ignoreUserDisabledSetting = true
                    )
                }
            }
            TtsDiagnosticState.recordDictionaryFallback(rawWord, cleanWord, isCached = false)
            OnlineLookupResult(
                audioDownloaded = true,
                mp3SizeBytes = downloaded.length(),
                phoneticUs = usPhone,
                phoneticUk = ukPhone
            )
        } else {
            OnlineLookupResult(
                audioDownloaded = false,
                phoneticUs = usPhone,
                phoneticUk = ukPhone,
                errorMessage = "未拉取到有效在线音频"
            )
        }
    }

    /**
     * 使用 Android 原生 MediaPlayer 播放本地 MP3 文件，并挂起协程直到播放完毕
     */
    suspend fun playMp3File(file: File): Boolean = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() < 100) return@withContext false
        stopAudio()

        suspendCancellableCoroutine<Boolean> { cont ->
            val player = MediaPlayer()
            synchronized(playerLock) {
                activePlayer = player
            }

            try {
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                player.setDataSource(file.absolutePath)
                player.setOnCompletionListener { mp ->
                    synchronized(playerLock) {
                        if (activePlayer === mp) activePlayer = null
                    }
                    try {
                        mp.stop()
                        mp.release()
                    } catch (_: Exception) {}
                    if (cont.isActive) cont.resume(true)
                }
                player.setOnErrorListener { mp, what, extra ->
                    Log.e(TAG, "MediaPlayer error: what=$what, extra=$extra")
                    synchronized(playerLock) {
                        if (activePlayer === mp) activePlayer = null
                    }
                    try {
                        mp.stop()
                        mp.release()
                    } catch (_: Exception) {}
                    if (cont.isActive) cont.resume(false)
                    true
                }

                player.prepare()
                player.start()

                cont.invokeOnCancellation {
                    synchronized(playerLock) {
                        if (activePlayer === player) activePlayer = null
                    }
                    try {
                        player.stop()
                        player.release()
                    } catch (_: Exception) {}
                }
            } catch (e: Exception) {
                Log.e(TAG, "MediaPlayer prepare/start error", e)
                synchronized(playerLock) {
                    if (activePlayer === player) activePlayer = null
                }
                try {
                    player.release()
                } catch (_: Exception) {}
                if (cont.isActive) cont.resume(false)
            }
        }
    }

    /**
     * 核心保底发音执行入口：
     * 1. 查本地永久缓存 -> 命中直接秒播
     * 2. 无缓存有网 -> 自动下载并缓存后播放
     */
    suspend fun playAudio(context: Context, word: String, isUk: Boolean, allowPhrase: Boolean = false): Boolean {
        val cleanWord = PhraseTextPreprocessor.prepareTextForTts(word)
        if (cleanWord.isBlank()) return false

        // 1. 尝试读本地永久缓存
        val existing = getExistingCacheFile(context, cleanWord, isUk)
        if (existing != null) {
            Log.d(TAG, "命中词典本地 MP3 缓存: ${existing.name}")
            TtsDiagnosticState.recordDictionaryFallback(word, cleanWord, isCached = true)
            NetworkAudioSettingsRepository.appendAuditLog(
                context,
                NetworkAuditRecord(
                    word = cleanWord,
                    accent = if (isUk) "UK" else "US",
                    actionType = "缓存命中",
                    provider = "本地 MP3 缓存",
                    requestUrl = existing.name,
                    httpCode = 200,
                    bytes = existing.length(),
                    durationMs = 1L,
                    success = true,
                    detail = "命中本地永久缓存，0 流量秒播"
                )
            )
            val ok = playMp3File(existing)
            if (ok) return true
        }

        if (cleanWord.contains(" ") && !allowPhrase) {
            Log.d(TAG, "短语无本地 MP3 缓存，跳过网络请求直接走后续兜底: '$cleanWord'")
            return false
        }

        // 2. 尝试网络下载并播放
        Log.i(TAG, "本地无缓存，尝试联网获取词典发音: '$cleanWord' (isUk=$isUk)")
        val downloaded = downloadAudio(context, cleanWord, isUk, forceRefresh = false, allowPhrase = allowPhrase)
        if (downloaded != null) {
            TtsDiagnosticState.recordDictionaryFallback(word, cleanWord, isCached = false)
            return playMp3File(downloaded)
        }

        return false
    }

    fun stopAudio() {
        synchronized(playerLock) {
            try {
                activePlayer?.stop()
                activePlayer?.release()
            } catch (_: Exception) {}
            activePlayer = null
        }
    }
}
