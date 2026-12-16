package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import android.util.LruCache
import com.k2fsa.sherpa.onnx.GeneratedAudio
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsMatchaModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import com.k2fsa.sherpa.onnx.dictation.model.AccentSlotConfig
import com.k2fsa.sherpa.onnx.dictation.model.AccentType
import com.k2fsa.sherpa.onnx.dictation.model.AdvancedTtsAcousticParams
import com.k2fsa.sherpa.onnx.dictation.model.GlobalTtsSettings
import com.k2fsa.sherpa.onnx.dictation.model.TtsSettingsRepository
import com.k2fsa.sherpa.onnx.getOfflineTtsConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

object ExternalTtsEngineManager : ISherpaTtsEngine {
    private const val TAG = "ExternalTtsEngine"

    private val _engineState = MutableStateFlow(EngineState.UNINITIALIZED)
    override val engineState: StateFlow<EngineState> = _engineState.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    override val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _currentAccent = MutableStateFlow(AccentType.US)
    val currentAccent: StateFlow<AccentType> = _currentAccent.asStateFlow()

    private val _numSpeakers = MutableStateFlow(0)
    val numSpeakers: StateFlow<Int> = _numSpeakers.asStateFlow()

    private val _activeSampleRate = MutableStateFlow(0)
    val activeSampleRate: StateFlow<Int> = _activeSampleRate.asStateFlow()

    private val _activeModelName = MutableStateFlow("未导入离线模型")
    val activeModelName: StateFlow<String> = _activeModelName.asStateFlow()

    private val _activeModelKey = MutableStateFlow("")
    val activeModelKey: StateFlow<String> = _activeModelKey.asStateFlow()

    private val _capabilityProfile = MutableStateFlow(ModelCapabilityProfile.unloaded())
    val capabilityProfile: StateFlow<ModelCapabilityProfile> = _capabilityProfile.asStateFlow()

    private val _isPlayingAudio = MutableStateFlow(false)
    val isPlayingAudio: StateFlow<Boolean> = _isPlayingAudio.asStateFlow()

    private var offlineTts: OfflineTts? = null
    private var currentSampleRate: Int = 22050
    private var loadedModelKey: String = "" // ":asset:..." 或 ":external:..."

    val ttsMutex = Mutex()
    private val foregroundPendingCount = java.util.concurrent.atomic.AtomicInteger(0)
    private val singleThreadDispatcher = Dispatchers.IO.limitedParallelism(1)

    private fun buildMemoryCacheKey(clean: String, sid: Int, speed: Float): String {
        return "v9_${clean}_sid${sid}_spd${speed}"
    }

    private fun synthesizeLockedInternal(
        clean: String,
        isPhrase: Boolean,
        sid: Int,
        speed: Float
    ): TtsAudioResult? {
        val tts = offlineTts
        if (tts == null || _engineState.value == EngineState.UNINITIALIZED || _engineState.value == EngineState.ERROR) {
            return null
        }
        val maxSid = (_numSpeakers.value - 1).coerceAtLeast(0)
        val effectiveSid = sid.coerceIn(0, maxSid)
        return if (isPhrase) {
            val res = runCatching {
                PhraseTtsSynthesizer.synthesizePhraseGuaranteed(
                    tts = tts,
                    rawPhrase = clean,
                    effectiveSid,
                    speed,
                    ::isWordCoveredByLoadedLexicon
                )
            }.getOrNull()
            if (res != null && res.first.isNotEmpty() && res.second > 0) {
                TtsAudioResult(
                    requestId = clean,
                    samples = res.first,
                    sampleRate = res.second,
                    wavFile = null
                )
            } else null
        } else {
            val generated = runCatching {
                generateAudioWithRetry(
                    tts = tts,
                    text = clean,
                    sid = effectiveSid,
                    speed = speed
                )
            }.getOrNull()
            if (generated != null && generated.samples.isNotEmpty() && generated.sampleRate > 0) {
                TtsAudioResult(
                    requestId = clean,
                    samples = generated.samples,
                    sampleRate = generated.sampleRate,
                    wavFile = null
                )
            } else null
        }
    }

    private val activeTrackRef = java.util.concurrent.atomic.AtomicReference<AudioTrack?>(null)
    private var playbackJob: Job? = null

    // 有界 LRU 内存缓存（最多保留 60 条合成音频），防止长期点读/听写引发内存膨胀与 GC 卡顿
    private val memoryCache = object : LruCache<String, TtsAudioResult>(60) {}
    private val cacheLock = Any()

    private fun getCachedAudio(key: String): TtsAudioResult? = synchronized(cacheLock) {
        memoryCache.get(key)
    }

    private fun putCachedAudio(key: String, value: TtsAudioResult) = synchronized(cacheLock) {
        memoryCache.put(key, value)
    }

    private fun clearCachedAudio() = synchronized(cacheLock) {
        memoryCache.evictAll()
    }

    @Volatile private var appContext: Context? = null
    @Volatile private var loadedLexiconWords: Set<String> = emptySet()

    private fun loadLexiconWordIndex(lexiconPath: String) {
        if (lexiconPath.isBlank()) {
            loadedLexiconWords = emptySet()
            return
        }
        val file = File(lexiconPath)
        if (!file.exists() || !file.isFile) {
            loadedLexiconWords = emptySet()
            return
        }
        try {
            val words = HashSet<String>(180_000)
            file.bufferedReader().useLines { lines ->
                for (rawLine in lines) {
                    val line = rawLine.trim()
                    if (line.isEmpty()) continue
                    val sepIdx = line.indexOf("||")
                    val key = if (sepIdx > 0) {
                        line.substring(0, sepIdx).trim().lowercase()
                    } else {
                        val sp = line.indexOfFirst { it.isWhitespace() }
                        if (sp > 0) line.substring(0, sp).trim().lowercase() else line.lowercase()
                    }
                    if (key.isNotEmpty()) {
                        words.add(key)
                    }
                }
            }
            loadedLexiconWords = words
            Log.i(TAG, "已加载 Kokoro 词典单词索引: ${words.size} 条 ($lexiconPath)")
        } catch (e: Exception) {
            Log.w(TAG, "加载词典单词索引失败，跳过 OOV 预校验: ${e.message}")
            loadedLexiconWords = emptySet()
        }
    }

    /**
     * 校验单个英文词元是否能被当前加载的 Kokoro 离线词典完整覆盖
     */
    fun isWordCoveredByLoadedLexicon(rawWord: String): Boolean {
        val index = loadedLexiconWords
        if (index.isEmpty()) return true
        val clean = rawWord.trim('.', ',', ';', '!', '?', ':', '"', '\'', '(', ')', ' ').lowercase()
        if (clean.isEmpty()) return false
        if (index.contains(clean)) return true
        if (clean.contains("-")) {
            val parts = clean.split("-").filter { it.isNotBlank() }
            if (parts.isNotEmpty() && parts.all { index.contains(it) }) return true
        }
        return false
    }

    /**
     * 校验整段文本（单词或短语）的所有有效词元是否都被 Kokoro 词典覆盖（含英美转换兜底）
     */
    fun areAllTokensCoveredByLexicon(rawText: String): Boolean {
        val index = loadedLexiconWords
        if (index.isEmpty()) return true
        val prepared = PhraseTextPreprocessor.prepareTextForTts(rawText)
        if (prepared.isBlank()) return false
        val tokens = prepared.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return false
        return tokens.all { tok ->
            val cleanTok = tok.trim('.', ',', ';', '!', '?', ':', ' ').lowercase()
            if (cleanTok == "a") return@all true
            isWordCoveredByLoadedLexicon(cleanTok) ||
                (TtsTextNormalizer.convertUkToUs(cleanTok)?.let { isWordCoveredByLoadedLexicon(it) } == true)
        }
    }

    private const val PREFS_FAST_PROFILE = "tts_engine_fast_cache"
    private const val KEY_CACHED_PROFILE_JSON = "cached_capability_profile_json"
    private const val KEY_CACHED_MODEL_NAME = "cached_active_model_name"
    private const val KEY_CACHED_MODEL_KEY = "cached_active_model_key"

    /**
     * 启动前瞬间恢复上次记录的口音与模型能力画像，杜绝首帧先闪烁成“纯英音”再跳回“美音”
     */
    fun preloadFast(context: Context) {
        appContext = context.applicationContext
        TtsSettingsRepository.preloadFast(context)
        val settings = TtsSettingsRepository.getSettings()
        _currentAccent.value = settings.currentAccent

        runCatching {
            val sp = context.applicationContext.getSharedPreferences(PREFS_FAST_PROFILE, Context.MODE_PRIVATE)
            val savedKey = sp.getString(KEY_CACHED_MODEL_KEY, null)
            val hasValidInternal = !savedKey.isNullOrBlank() &&
                (savedKey.startsWith(":internal:") || savedKey.startsWith(":external:")) &&
                settings.activeModelFolderName.isNotBlank() &&
                ModelDirectoryInspector.resolveModelDirectory(context, settings.activeModelFolderName) != null
            if (hasValidInternal) {
                val savedName = sp.getString(KEY_CACHED_MODEL_NAME, null)
                if (!savedName.isNullOrBlank()) {
                    _activeModelName.value = savedName
                }
                _activeModelKey.value = savedKey!!
                val profileJson = sp.getString(KEY_CACHED_PROFILE_JSON, null)
                if (!profileJson.isNullOrBlank()) {
                    com.google.gson.Gson().fromJson(profileJson, ModelCapabilityProfile::class.java)?.let { cached ->
                        _capabilityProfile.value = cached
                        _numSpeakers.value = cached.speakerCount
                        _activeSampleRate.value = cached.sampleRate
                    }
                }
            }
        }
    }

    private fun clearFastProfileCache(context: Context) {
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS_FAST_PROFILE, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
    }

    private fun resetToUnloadedState(context: Context, stopPlayback: Boolean = false) {
        if (stopPlayback) {
            stopPlaybackInternal()
        }
        offlineTts?.free()
        offlineTts = null
        loadedModelKey = ""
        loadedLexiconWords = emptySet()
        _numSpeakers.value = 0
        _activeSampleRate.value = 0
        _activeModelName.value = "未导入离线模型"
        _activeModelKey.value = ""
        _capabilityProfile.value = ModelCapabilityProfile.unloaded()
        _lastError.value = null
        _engineState.value = EngineState.UNINITIALIZED
        clearFastProfileCache(context)
    }

    private fun saveFastProfileCache(context: Context, profile: ModelCapabilityProfile, modelName: String, modelKey: String) {
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS_FAST_PROFILE, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CACHED_PROFILE_JSON, com.google.gson.Gson().toJson(profile))
                .putString(KEY_CACHED_MODEL_NAME, modelName)
                .putString(KEY_CACHED_MODEL_KEY, modelKey)
                .apply()
        }
    }

    /**
     * 全局初始化 TTS 引擎，读取持久化配置并挂载对应口音模型
     */
    override suspend fun initEngine(context: Context, modelDir: String): Result<Int> =
        withContext(singleThreadDispatcher) {
            ttsMutex.withLock {
                appContext = context.applicationContext
                clearCachedAudio()
                try {
                    File(context.cacheDir, "preview_wavs").deleteRecursively()
                    File(context.cacheDir, "dictation_session_temp_audio").deleteRecursively()
                } catch (_: Exception) {}

                TtsPlaybackCoordinator.initialize(context)
                TtsSettingsRepository.initialize(context)
                ModelDirectoryInspector.migrateLegacyExternalModelsIfNeeded(context)
                val settings = TtsSettingsRepository.getSettings()
                _currentAccent.value = settings.currentAccent

                val requestedFolder = modelDir.ifBlank {
                    settings.activeModelFolderName.ifBlank { settings.getActiveSlot().modelFolderName }
                }
                val resolvedDir = ModelDirectoryInspector.resolveModelDirectory(context, requestedFolder)
                val targetFolder = if (resolvedDir != null) {
                    requestedFolder
                } else {
                    ModelDirectoryInspector.scanAllModels(context).firstOrNull { it.isUsable }?.folderName ?: ""
                }

                if (targetFolder.isBlank()) {
                    resetToUnloadedState(context, stopPlayback = false)
                    return@withLock Result.success(0)
                }

                if (settings.activeModelFolderName != targetFolder) {
                    TtsSettingsRepository.saveSettings(context, settings.copy(activeModelFolderName = targetFolder))
                }
                loadModelInternal(context, targetFolder, settings.advancedParams)
            }
        }

    /**
     * 卸载当前离线模型并清空持久化绑定（用于删除当前激活模型）
     */
    suspend fun unloadModel(context: Context) =
        withContext(singleThreadDispatcher) {
            ttsMutex.withLock {
                val settings = TtsSettingsRepository.getSettings()
                val cleared = settings.copy(
                    activeModelFolderName = "",
                    usSlot = settings.usSlot.copy(modelFolderName = ""),
                    ukSlot = settings.ukSlot.copy(modelFolderName = "")
                )
                TtsSettingsRepository.saveSettings(context, cleared)
                resetToUnloadedState(context, stopPlayback = true)
            }
        }

    /**
     * 主动切换/激活指定的内部模型文件夹（同步更新 US/UK 口音槽位绑定）
     */
    suspend fun switchModel(context: Context, modelFolderName: String): Result<Int> =
        withContext(singleThreadDispatcher) {
            ttsMutex.withLock {
                val settings = TtsSettingsRepository.getSettings()
                val updatedSettings = settings.copy(
                    activeModelFolderName = modelFolderName,
                    usSlot = settings.usSlot.copy(modelFolderName = modelFolderName),
                    ukSlot = settings.ukSlot.copy(modelFolderName = modelFolderName)
                )
                TtsSettingsRepository.saveSettings(context, updatedSettings)
                loadModelInternal(context, modelFolderName, updatedSettings.advancedParams)
            }
        }

    /**
     * 实时应用高级声学与推理参数，并热重启当前引擎生效
     */
    suspend fun applyAdvancedParams(context: Context, params: AdvancedTtsAcousticParams): Result<Unit> =
        withContext(singleThreadDispatcher) {
            ttsMutex.withLock {
                val settings = TtsSettingsRepository.getSettings()
                val updatedSettings = settings.copy(advancedParams = params)
                TtsSettingsRepository.saveSettings(context, updatedSettings)

                val activeFolder = updatedSettings.activeModelFolderName.ifBlank {
                    updatedSettings.getActiveSlot().modelFolderName
                }
                if (activeFolder.isBlank() || ModelDirectoryInspector.resolveModelDirectory(context, activeFolder) == null) {
                    return@withLock Result.success(Unit)
                }
                val res = loadModelInternal(context, activeFolder, params)
                if (res.isSuccess) Result.success(Unit) else Result.failure(res.exceptionOrNull() ?: Exception("应用声学参数失败"))
            }
        }

    /**
     * 切换全局口音 (美音 US vs 英音 UK)
     */
    suspend fun switchAccent(context: Context, newAccent: AccentType): Result<Unit> =
        withContext(singleThreadDispatcher) {
            ttsMutex.withLock {
                val settings = TtsSettingsRepository.getSettings()
                if (settings.currentAccent == newAccent && (offlineTts != null || settings.activeModelFolderName.isBlank())) {
                    return@withLock Result.success(Unit)
                }

                val updatedSettings = settings.copy(currentAccent = newAccent)
                TtsSettingsRepository.saveSettings(context, updatedSettings)
                _currentAccent.value = newAccent

                val targetSlot = if (newAccent == AccentType.US) updatedSettings.usSlot else updatedSettings.ukSlot
                val targetFolder = targetSlot.modelFolderName.ifBlank { updatedSettings.activeModelFolderName }
                if (targetFolder.isBlank() || ModelDirectoryInspector.resolveModelDirectory(context, targetFolder) == null) {
                    Log.i(TAG, "Switched accent to $newAccent (fallback/online mode, no offline model loaded)")
                    return@withLock Result.success(Unit)
                }

                val targetKey = getModelKey(targetFolder)
                if (targetKey == loadedModelKey && offlineTts != null) {
                    Log.i(TAG, "Instant 0ms accent switch to $newAccent (same model: $loadedModelKey, sid: ${targetSlot.speakerId})")
                    return@withLock Result.success(Unit)
                }

                Log.i(TAG, "Hot reloading model for $newAccent (targetKey: $targetKey, prevKey: $loadedModelKey)")
                val res = loadModelInternal(context, targetFolder, updatedSettings.advancedParams)
                if (res.isSuccess) Result.success(Unit) else Result.failure(res.exceptionOrNull() ?: Exception("热加载失败"))
            }
        }

    /**
     * 动态更新并保存某个口音槽位的配置 (如修改了绑定模型、发音人 sid 或默认语速)
     */
    suspend fun updateSlotConfig(context: Context, updatedSlot: AccentSlotConfig) =
        withContext(singleThreadDispatcher) {
            ttsMutex.withLock {
                val settings = TtsSettingsRepository.getSettings()
                val newSettings = if (updatedSlot.accentType == AccentType.US) {
                    settings.copy(usSlot = updatedSlot)
                } else {
                    settings.copy(ukSlot = updatedSlot)
                }
                TtsSettingsRepository.saveSettings(context, newSettings)

                if (newSettings.currentAccent == updatedSlot.accentType && updatedSlot.modelFolderName.isNotBlank()) {
                    val targetKey = getModelKey(updatedSlot.modelFolderName)
                    if (targetKey != loadedModelKey) {
                        loadModelInternal(context, updatedSlot.modelFolderName, newSettings.advancedParams)
                    }
                }
            }
        }

    private suspend fun loadModelInternal(
        context: Context,
        folderName: String,
        advancedParams: AdvancedTtsAcousticParams
    ): Result<Int> {
        if (folderName.isBlank()) {
            resetToUnloadedState(context, stopPlayback = false)
            return Result.success(0)
        }

        _engineState.value = EngineState.INITIALIZING
        _lastError.value = null
        stopPlaybackInternal()
        clearCachedAudio()
        try {
            File(context.cacheDir, "dictation_session_temp_audio").deleteRecursively()
            context.cacheDir.listFiles()?.forEach { file ->
                if (file.name.endsWith(".wav") || file.name.contains("temp_audio")) {
                    file.deleteRecursively()
                }
            }
        } catch (_: Exception) {}

        try {
            offlineTts?.free()
            offlineTts = null

            val internalDir = ModelDirectoryInspector.resolveModelDirectory(context, folderName)
                ?: throw IllegalStateException("应用内部模型文件夹不存在: $folderName")

            ModelDirectoryInspector.autoCompleteModelCompanions(context, internalDir)
            val scanned = ModelDirectoryInspector.findModelCoreFiles(internalDir)
            if (!scanned.isUsable) {
                throw IllegalStateException(scanned.diagnosticMessage.ifBlank { "该模型组件不完整，无法运行" })
            }

            val offlineTtsConfig = buildConfigFromScannedModel(context, scanned, advancedParams)
            val tts = OfflineTts(assetManager = null, config = offlineTtsConfig)
            loadedModelKey = modelKeyFor(internalDir.name)
            val modelDisplayName = scanned.displayName
            val modelArch = scanned.modelType
            val supportsVoiceCloning = scanned.supportsVoiceCloning

            val sampleRate = tts.sampleRate()
            val speakers = tts.numSpeakers()

            require(sampleRate > 0) { "无效的采样率: $sampleRate" }

            if (speakers > 0) {
                val currentSettings = TtsSettingsRepository.getSettings()
                val maxSid = speakers - 1
                val clampedUs = currentSettings.usSlot.speakerId.coerceIn(0, maxSid)
                val clampedUk = currentSettings.ukSlot.speakerId.coerceIn(0, maxSid)
                if (clampedUs != currentSettings.usSlot.speakerId || clampedUk != currentSettings.ukSlot.speakerId) {
                    TtsSettingsRepository.saveSettings(
                        context,
                        currentSettings.copy(
                            usSlot = currentSettings.usSlot.copy(speakerId = clampedUs),
                            ukSlot = currentSettings.ukSlot.copy(speakerId = clampedUk)
                        )
                    )
                }
            }

            currentSampleRate = sampleRate
            _numSpeakers.value = speakers
            _activeSampleRate.value = sampleRate
            _activeModelName.value = modelDisplayName
            _activeModelKey.value = loadedModelKey

            val profile = ModelCapabilityDetector.detect(
                folderName = folderName,
                architecture = modelArch,
                speakerCount = speakers,
                sampleRate = sampleRate,
                supportsVoiceCloning = supportsVoiceCloning
            )
            _capabilityProfile.value = profile
            saveFastProfileCache(context, profile, modelDisplayName, loadedModelKey)

            offlineTts = tts
            _engineState.value = EngineState.READY

            Log.i(TAG, "OfflineTts loaded successfully! Model: $loadedModelKey, sampleRate: $sampleRate, speakers: $speakers")
            return Result.success(sampleRate)
        } catch (e: Exception) {
            val errorMsg = "加载离线模型失败: ${e.message}"
            Log.e(TAG, errorMsg, e)
            _lastError.value = errorMsg
            _engineState.value = EngineState.ERROR
            return Result.failure(e)
        }
    }

    private fun resolveEffectiveLexicon(context: Context, scanned: ScannedModel, accent: AccentType): String {
        val candidates = mutableListOf<File>()
        val seenPaths = HashSet<String>()

        fun collectLexiconsFrom(dir: File?) {
            if (dir == null || !dir.exists() || !dir.isDirectory) return
            dir.listFiles()?.forEach { f ->
                if (f.isFile && f.name.startsWith("lexicon", ignoreCase = true) && f.name.endsWith(".txt", ignoreCase = true) && f.length() > 0L) {
                    val canonical = runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)
                    if (seenPaths.add(canonical)) {
                        candidates.add(f)
                    }
                }
            }
        }

        if (scanned.mainOnnxPath.isNotBlank()) {
            collectLexiconsFrom(File(scanned.mainOnnxPath).parentFile)
        }
        if (scanned.absolutePath.isNotBlank()) {
            collectLexiconsFrom(File(scanned.absolutePath))
        }

        val usFile = candidates.firstOrNull {
            val n = it.name.lowercase()
            n == "lexicon-us-en.txt" || n == "lexicon-en-us.txt" || (n.contains("us") && n.startsWith("lexicon"))
        }
        val ukFile = candidates.firstOrNull {
            val n = it.name.lowercase()
            n == "lexicon-gb-en.txt" || n == "lexicon-en-gb.txt" || (n.contains("gb") && n.startsWith("lexicon")) || (n.contains("uk") && n.startsWith("lexicon"))
        }
        val defaultFile = candidates.firstOrNull {
            it.name.equals("lexicon.txt", ignoreCase = true)
        } ?: candidates.firstOrNull()

        val chosen = if (accent == AccentType.UK) {
            ukFile ?: defaultFile ?: usFile
        } else {
            usFile ?: defaultFile ?: ukFile
        }

        if (chosen != null && chosen.exists() && chosen.length() > 0) {
            Log.i(TAG, "已挂载真实词典文件 ($accent): ${chosen.absolutePath} (${chosen.length()} bytes)")
            return chosen.absolutePath
        }

        if (scanned.lexiconPath.isNotBlank() && File(scanned.lexiconPath).exists()) {
            return scanned.lexiconPath
        }

        val fallback = ModelDirectoryInspector.ensureEnglishLexiconExtracted(context)
        Log.i(TAG, "兜底挂载全局英语词典: $fallback")
        return fallback
    }

    private fun buildConfigFromScannedModel(
        context: Context,
        scanned: ScannedModel,
        advancedParams: AdvancedTtsAcousticParams
    ): OfflineTtsConfig {
        val effectiveLexicon = resolveEffectiveLexicon(context, scanned, _currentAccent.value)
        if (scanned.modelType == ModelArchitecture.KOKORO) {
            loadLexiconWordIndex(effectiveLexicon)
        } else {
            loadedLexiconWords = emptySet()
        }
        val modelConfig = when (scanned.modelType) {
            ModelArchitecture.KOKORO -> {
                require(effectiveLexicon.isNotBlank()) { "缺少 Kokoro 英语发音词典 lexicon.txt，无法完成英文语音合成" }
                OfflineTtsModelConfig(
                    kokoro = OfflineTtsKokoroModelConfig(
                        model = scanned.mainOnnxPath,
                        voices = scanned.voicesPath,
                        tokens = scanned.tokensPath,
                        dataDir = "",
                        lexicon = effectiveLexicon,
                        lang = "",
                        lengthScale = 1.0f
                    ),
                    numThreads = advancedParams.numThreads.coerceIn(1, 8),
                    provider = "cpu"
                )
            }
            ModelArchitecture.MATCHA -> {
                OfflineTtsModelConfig(
                    matcha = OfflineTtsMatchaModelConfig(
                        acousticModel = scanned.acousticModelPath,
                        vocoder = scanned.vocoderPath,
                        tokens = scanned.tokensPath,
                        dataDir = scanned.dataDirPath,
                        lexicon = effectiveLexicon,
                        lengthScale = advancedParams.lengthScale
                    ),
                    numThreads = advancedParams.numThreads.coerceIn(1, 8),
                    provider = "cpu"
                )
            }
            ModelArchitecture.VITS_PIPER, ModelArchitecture.UNKNOWN, ModelArchitecture.PYTORCH_WEIGHTS, ModelArchitecture.INCOMPLETE -> {
                OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = scanned.mainOnnxPath,
                        tokens = scanned.tokensPath,
                        dataDir = scanned.dataDirPath,
                        lexicon = effectiveLexicon,
                        noiseScale = advancedParams.noiseScale,
                        noiseScaleW = advancedParams.noiseScaleW,
                        lengthScale = advancedParams.lengthScale
                    ),
                    numThreads = advancedParams.numThreads.coerceIn(1, 8),
                    provider = "cpu"
                )
            }
        }
        return OfflineTtsConfig(
            model = modelConfig,
            maxNumSentences = advancedParams.maxNumSentences.coerceIn(1, 20),
            silenceScale = 0.2f
        )
    }

    fun modelKeyFor(folderName: String): String {
        return if (folderName.isBlank()) {
            ""
        } else {
            ":internal:$folderName"
        }
    }

    private fun getModelKey(folderName: String): String = modelKeyFor(folderName)

    override suspend fun synthesizeToWav(
        request: TtsSynthesizeRequest,
        cacheDir: File
    ): Result<TtsAudioResult> = withContext(Dispatchers.IO) {
        ttsMutex.withLock {
            val tts = offlineTts
            if (tts == null || _engineState.value == EngineState.UNINITIALIZED || _engineState.value == EngineState.ERROR) {
                val errorMsg = "TTS 引擎尚未就绪 (当前状态: ${_engineState.value})"
                Log.e(TAG, errorMsg)
                return@withContext Result.failure(IllegalStateException(errorMsg))
            }

            _engineState.value = EngineState.SYNTHESIZING
            try {
                val settings = TtsSettingsRepository.getSettings()
                val activeSlot = settings.getActiveSlot()

                val rawSid = if (request.speakerId >= 0) request.speakerId else activeSlot.speakerId
                val maxSid = (_numSpeakers.value - 1).coerceAtLeast(0)
                val effectiveSid = rawSid.coerceIn(0, maxSid)
                val effectiveSpeed = if (request.speed > 0f) request.speed else settings.advancedParams.speed

                Log.i(TAG, "Synthesizing text: '${request.text}', sid: $effectiveSid (raw: $rawSid, max: $maxSid), speed: $effectiveSpeed")
                val generatedAudio: GeneratedAudio = generateAudioWithRetry(
                    tts = tts,
                    text = request.text,
                    sid = effectiveSid,
                    speed = effectiveSpeed
                )

                if (!cacheDir.exists()) {
                    cacheDir.mkdirs()
                }

                val wavFile = File(cacheDir, "${request.requestId}.wav")
                val saved = generatedAudio.save(wavFile.absolutePath)

                _engineState.value = EngineState.READY
                Result.success(
                    TtsAudioResult(
                        requestId = request.requestId,
                        samples = generatedAudio.samples,
                        sampleRate = generatedAudio.sampleRate,
                        wavFile = if (saved) wavFile else null
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "TTS 合成失败: ${request.text}", e)
                _lastError.value = e.message
                _engineState.value = EngineState.READY
                Result.failure(e)
            }
        }
    }

    suspend fun synthesize(
        text: String,
        speakerId: Int = -1,
        speed: Float = 0f
    ): Result<TtsAudioResult> = withContext(Dispatchers.IO) {
        ttsMutex.withLock {
            val tts = offlineTts
            if (tts == null || _engineState.value == EngineState.UNINITIALIZED || _engineState.value == EngineState.ERROR) {
                val errorMsg = "TTS 引擎尚未就绪 (当前状态: ${_engineState.value})"
                Log.e(TAG, errorMsg)
                return@withContext Result.failure(IllegalStateException(errorMsg))
            }

            try {
                val settings = TtsSettingsRepository.getSettings()
                val activeSlot = settings.getActiveSlot()

                val rawSid = if (speakerId >= 0) speakerId else activeSlot.speakerId
                val maxSid = (_numSpeakers.value - 1).coerceAtLeast(0)
                val effectiveSid = rawSid.coerceIn(0, maxSid)
                val effectiveSpeed = if (speed > 0f) speed else settings.advancedParams.speed

                val generatedAudio: GeneratedAudio = generateAudioWithRetry(
                    tts = tts,
                    text = text,
                    sid = effectiveSid,
                    speed = effectiveSpeed
                )

                Result.success(
                    TtsAudioResult(
                        requestId = text,
                        samples = generatedAudio.samples,
                        sampleRate = generatedAudio.sampleRate,
                        wavFile = null
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "TTS 内存合成失败: $text", e)
                Result.failure(e)
            }
        }
    }

    private fun generateAudioWithRetry(
        tts: OfflineTts,
        text: String,
        sid: Int,
        speed: Float
    ): GeneratedAudio {
        val cleanText = PhraseTextPreprocessor.prepareTextForTts(text)
        val words = cleanText.split(Regex("\\s+")).filter { it.isNotBlank() }
        val isPhrase = words.size > 1

        if (!isPhrase) {
            val singleWord = if (words.isNotEmpty()) words[0] else cleanText
            val candidates = TtsTextNormalizer.buildTtsCandidates(singleWord)
            var matchedAudio: GeneratedAudio? = null

            for (candidate in candidates) {
                val candBase = candidate.trim('.', ',', '!', '?', ';', ':', ' ')
                // 核心修复：如果该词不在 Kokoro 词典中，绝不能调用 tts.generate("word.")，
                // 否则 Kokoro 会跳过 OOV 词只给末尾 "." 生成一段无效杂音并骗过音频校验，导致联网保底完全失效！
                if (!isWordCoveredByLoadedLexicon(candBase)) {
                    Log.i(TAG, "单词 '$candBase' 不在本地 Kokoro 词典中 (OOV)，跳过本地假合成直走保底链路")
                    continue
                }
                val audio = runCatching {
                    tts.generate(text = candidate, sid = sid, speed = speed)
                }.getOrNull()

                val samples = audio?.samples
                if (audio != null && samples != null && AudioSignalProcessor.isAudioTrulyValid(samples, audio.sampleRate, candBase)) {
                    matchedAudio = audio
                    break
                }
            }

            if (matchedAudio == null && isWordCoveredByLoadedLexicon(singleWord)) {
                val fallbackAudio = runCatching {
                    tts.generate(text = singleWord, sid = sid, speed = speed)
                }.getOrNull()
                if (fallbackAudio != null && fallbackAudio.samples.isNotEmpty() &&
                    AudioSignalProcessor.isAudioTrulyValid(fallbackAudio.samples, fallbackAudio.sampleRate, singleWord)
                ) {
                    matchedAudio = fallbackAudio
                }
            }

            if (matchedAudio == null || matchedAudio.samples.isEmpty()) {
                throw RuntimeException("TTS 单单词本地词典未收录或未产出有效音频: $text")
            }

            val raw = matchedAudio.samples
            val sr = matchedAudio.sampleRate
            val tailPad = FloatArray((sr * 0.25).toInt()) { 0f }
            val fullSamples = FloatArray(raw.size + tailPad.size)
            System.arraycopy(raw, 0, fullSamples, 0, raw.size)
            return GeneratedAudio(samples = fullSamples, sampleRate = sr)
        }

        val (phraseSamples, phraseSr) = PhraseTtsSynthesizer.synthesizePhraseGuaranteed(
            tts = tts,
            rawPhrase = cleanText,
            sid = sid,
            speed = speed,
            isTokenInLexicon = ::isWordCoveredByLoadedLexicon
        )
        return GeneratedAudio(samples = phraseSamples, sampleRate = phraseSr)
    }

    suspend fun playFullAudioReliably(rawSamples: FloatArray, sampleRate: Int) {
        if (rawSamples.isEmpty() || sampleRate <= 0) return
        val isPhraseAudio = rawSamples.size > sampleRate * 1.5
        val padDuration = if (isPhraseAudio) 0.12 else 0.16
        AudioTrackReliablePlayer.playBlocking(
            rawSamples = rawSamples,
            sampleRate = sampleRate,
            tailPadSeconds = padDuration,
            onTrackCreated = { track ->
                activeTrackRef.getAndSet(track)?.let { oldTrack ->
                    runCatching {
                        oldTrack.pause()
                        oldTrack.flush()
                        oldTrack.release()
                    }
                }
                _isPlayingAudio.value = true
            },
            onTrackFinished = { track ->
                if (activeTrackRef.get() === track) {
                    activeTrackRef.set(null)
                    _isPlayingAudio.value = false
                }
            },
            shouldContinue = { track ->
                activeTrackRef.get() === track
            }
        )
    }

    override fun playAudioStream(samples: FloatArray, sampleRate: Int) {
        playbackJob?.cancel()
        playbackJob = CoroutineScope(Dispatchers.IO).launch {
            playFullAudioReliably(samples, sampleRate)
        }
    }

    /**
     * 提前在后台预合成单词/短语音频并存入有界内存缓存（支持前景礼让等待、不静默丢弃、OOV/原声后台预拉取）
     */
    suspend fun preSynthesizeToMemory(
        text: String,
        speedOverride: Float? = null,
        contextOverride: Context? = null
    ) = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext
        val ctx = contextOverride?.applicationContext ?: appContext
        if (appContext == null && ctx != null) {
            appContext = ctx
        }
        val clean = PhraseTextPreprocessor.prepareTextForTts(text)
        if (clean.isBlank()) return@withContext
        val isPhrase = clean.contains(" ")
        val isUk = _currentAccent.value == AccentType.UK

        // 若用户偏好已缓存联网原声，或单词为本地词典 OOV，不占 ttsMutex，直接后台提前下好 MP3
        if (ctx != null && !isPhrase) {
            val preferOnline = DictionaryAudioFallback.shouldPreferCachedOnlineAudio(ctx, text)
            val isOov = loadedLexiconWords.isNotEmpty() && !isWordCoveredByLoadedLexicon(clean)
            if (preferOnline || isOov) {
                runCatching {
                    DictionaryAudioFallback.downloadAudio(ctx, clean, isUk)
                }
                return@withContext
            }
        }

        val settings = TtsSettingsRepository.getSettings()
        val activeSlot = settings.getActiveSlot()
        val speed = speedOverride ?: if (isPhrase) 1.05f else settings.advancedParams.speed
        val sid = activeSlot.speakerId
        val cacheKey = buildMemoryCacheKey(clean, sid, speed)

        if (getCachedAudio(cacheKey) != null) return@withContext

        // 前景正在合成或占用锁时礼让等待（最多等 ~6s），绝不直接丢弃预热任务
        var waited = 0
        while (isActive && (foregroundPendingCount.get() > 0 || ttsMutex.isLocked) && waited < 100) {
            delay(60L)
            waited++
        }
        if (!isActive || getCachedAudio(cacheKey) != null) return@withContext

        var needOnlinePrefetch = false
        ttsMutex.withLock {
            if (!isActive || foregroundPendingCount.get() > 0 || getCachedAudio(cacheKey) != null) {
                return@withLock
            }
            val result = synthesizeLockedInternal(clean, isPhrase, sid, speed)
            val isValid = result != null &&
                result.samples.isNotEmpty() &&
                result.sampleRate > 0 &&
                (isPhrase || AudioSignalProcessor.isAudioTrulyValid(result.samples, result.sampleRate, clean))
            if (isValid && result != null) {
                putCachedAudio(cacheKey, result)
            } else if (!isPhrase && ctx != null) {
                needOnlinePrefetch = true
            }
        }

        if (needOnlinePrefetch && ctx != null && isActive) {
            runCatching {
                DictionaryAudioFallback.downloadAudio(ctx, clean, isUk)
            }
        }
    }

    /**
     * 短语专属 100% 完整离线合成接口 (强制切换至 Dispatchers.IO 并在 ttsMutex 锁内保护，绝不阻塞 UI 主线程)
     */
    suspend fun synthesizePhraseGuaranteed(
        phrase: String,
        sid: Int = -1,
        speed: Float = 0f
    ): Pair<FloatArray, Int> = withContext(Dispatchers.IO) {
        ttsMutex.withLock {
            val tts = offlineTts ?: throw RuntimeException("OfflineTts 未初始化")
            val settings = TtsSettingsRepository.getSettings()
            val effectiveSid = if (sid >= 0) sid else settings.getActiveSlot().speakerId
            val effectiveSpeed = if (speed > 0f) speed else settings.advancedParams.speed
            PhraseTtsSynthesizer.synthesizePhraseGuaranteed(
                tts = tts,
                rawPhrase = phrase,
                effectiveSid,
                effectiveSpeed,
                ::isWordCoveredByLoadedLexicon
            )
        }
    }

    /**
     * 100% 同步阻塞式物理发音播放器
     * 支持用户手动联网记录的原声优先 + 单词/短语双通道自适应 + 内存极速秒播 + OOV 联网保底
     */
    suspend fun synthesizeAndPlayBlocking(
        text: String,
        speedOverride: Float? = null,
        contextOverride: Context? = null
    ) = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext
        val ctx = contextOverride?.applicationContext ?: appContext
        if (appContext == null && ctx != null) {
            appContext = ctx
        }
        val isUk = _currentAccent.value == AccentType.UK
        if (ctx != null && DictionaryAudioFallback.shouldPreferCachedOnlineAudio(ctx, text)) {
            if (DictionaryAudioFallback.playCachedAudioIfExists(ctx, text, isUk)) {
                return@withContext
            }
        }

        val clean = PhraseTextPreprocessor.prepareTextForTts(text)
        val isPhrase = clean.contains(" ")
        val settings = TtsSettingsRepository.getSettings()
        val activeSlot = settings.getActiveSlot()
        val speed = speedOverride ?: if (isPhrase) 1.05f else settings.advancedParams.speed
        val sid = activeSlot.speakerId
        val cacheKey = buildMemoryCacheKey(clean, sid, speed)

        // 1. 优先从内存预合成缓存取，命中即 0ms 瞬间秒播！
        val cachedAudio = getCachedAudio(cacheKey)
        if (cachedAudio != null && cachedAudio.samples.isNotEmpty() && cachedAudio.sampleRate > 0) {
            val durMs = AudioSignalProcessor.calculateActiveDurationMs(cachedAudio.samples, cachedAudio.sampleRate)
            TtsDiagnosticState.recordLocalModelSuccess(text, clean, durMs)
            playFullAudioReliably(cachedAudio.samples, cachedAudio.sampleRate)
            return@withContext
        }

        // 2. 前景优先抢锁合成（拿锁后先二次查缓存，避免后台刚合成完又重复合成一遍；播音在锁外执行，释放锁后后台可立刻预热下词）
        foregroundPendingCount.incrementAndGet()
        val audioResult = try {
            ttsMutex.withLock {
                getCachedAudio(cacheKey)?.takeIf { it.samples.isNotEmpty() && it.sampleRate > 0 }
                    ?: synthesizeLockedInternal(clean, isPhrase, sid, speed)?.also {
                        if (isPhrase || AudioSignalProcessor.isAudioTrulyValid(it.samples, it.sampleRate, clean)) {
                            putCachedAudio(cacheKey, it)
                        }
                    }
            }
        } finally {
            foregroundPendingCount.decrementAndGet()
        }

        val samples = audioResult?.samples
        val sampleRate = audioResult?.sampleRate ?: 0
        val isTrulyValid = samples != null && sampleRate > 0 &&
            (isPhrase || AudioSignalProcessor.isAudioTrulyValid(samples, sampleRate, clean))

        if (!isTrulyValid) {
            val fallbackCtx = ctx ?: appContext
            if (fallbackCtx != null) {
                Log.w(TAG, "Sherpa-onnx 本地合成未达标: '$clean'，启动外部双重保底防线(isUk=$isUk)...")
                TtsPlaybackCoordinator.playFallbackAudio(fallbackCtx, clean, isUk)
            }
            return@withContext
        }

        val durMs = AudioSignalProcessor.calculateActiveDurationMs(samples, sampleRate)
        TtsDiagnosticState.recordLocalModelSuccess(text, clean, durMs)
        playFullAudioReliably(samples, sampleRate)
    }

    fun stopAudioImmediately() {
        stopPlaybackInternal()
    }

    private fun stopPlaybackInternal() {
        _isPlayingAudio.value = false
        playbackJob?.cancel()
        playbackJob = null
        TtsPlaybackCoordinator.stopAllPlayback()

        activeTrackRef.getAndSet(null)?.let { track ->
            runCatching {
                track.pause()
                track.flush()
                track.stop()
                track.release()
            }
        }
    }

    override fun stopPlayback() {
        stopPlaybackInternal()
    }

    override fun release() {
        stopPlaybackInternal()
        clearCachedAudio()
        TtsPlaybackCoordinator.release()
        synchronized(this) {
            offlineTts?.free()
            offlineTts = null
            _engineState.value = EngineState.UNINITIALIZED
        }
    }
}

