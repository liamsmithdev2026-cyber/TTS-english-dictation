package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.TtsSettingsRepository
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class DictationAutoPlayerState(
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentWord: WordItem? = null,
    val isPlaying: Boolean = false,
    val isSpeaking: Boolean = false,       // 正在物理发音发声中 (驱动黑胶唱盘脉冲呼吸动效)
    val currentRepeat: Int = 1,            // 当前正在播放第几遍 (1-based)
    val totalRepeats: Int = 2,             // 总重复次数
    val isPeekAnswer: Boolean = false,     // 是否偷看答案
    val isCompleted: Boolean = false       // 整个词单是否已自动听写完成
)

/**
 * 彻底根治“听写不自动往后跳词”的后台独立调度状态机引擎
 * 严禁依赖任何 Compose LaunchedEffect 作用域，完全在独立的 playerScope 中持久稳定运行。
 * 纯内存秒级音频合成 + 自动连续无缝跳词闭环。
 */
object DictationAutoPlayerEngine {
    private const val TAG = "DictationAutoPlayer"

    // 独立的后台状态机协程作用域 (与 UI 重组完全隔离)
    private val playerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var autoPlayJob: Job? = null

    // 极速纯内存音频缓存 (词条 -> PCM FloatArray 音频数据，零本地磁盘文件冲突与卡顿)
    private val audioMemoryCache = ConcurrentHashMap<String, TtsAudioResult>()

    private val _state = MutableStateFlow(DictationAutoPlayerState())
    val state: StateFlow<DictationAutoPlayerState> = _state.asStateFlow()

    private var wordQueue: List<WordItem> = emptyList()
    private val _config = MutableStateFlow(DictationConfig())

    private var currentWordbookId: String = ""
    private var wordbookRepository: WordbookRepository? = null
    private var onSessionFinishedCallback: (() -> Unit)? = null
    @Volatile private var appContext: Context? = null

    private val _isPaused = MutableStateFlow(false)
    private val _currentIndex = MutableStateFlow(0)
    private val _currentPass = MutableStateFlow(1)
    @Volatile private var isStopped: Boolean = false

    private var activeTrack: AudioTrack? = null
    private val trackMutex = Mutex()

    /**
     * 启动纸笔听写会话
     */
    fun start(
        context: Context,
        repository: WordbookRepository,
        wordbookId: String,
        words: List<WordItem>,
        config: DictationConfig,
        startIndex: Int = 0,
        onSessionFinished: () -> Unit = {}
    ) {
        stopPlaybackInternal()

        // 确保引擎处于就绪状态
        if (ExternalTtsEngineManager.engineState.value != EngineState.READY) {
            playerScope.launch {
                try {
                    ExternalTtsEngineManager.initEngine(context)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to init TTS engine in start: ${e.message}")
                }
            }
        }

        this.wordbookRepository = repository
        this.currentWordbookId = wordbookId
        this.wordQueue = words
        this.appContext = context.applicationContext
        this._config.value = config
        this.onSessionFinishedCallback = onSessionFinished
        this._isPaused.value = false
        this.isStopped = false

        if (words.isEmpty()) {
            _state.value = DictationAutoPlayerState(isCompleted = true)
            return
        }

        val safeStart = startIndex.coerceIn(0, words.size - 1)
        _currentIndex.value = safeStart
        _currentPass.value = 1

        _state.value = DictationAutoPlayerState(
            currentIndex = safeStart,
            totalCount = words.size,
            currentWord = words[safeStart],
            isPlaying = true,
            isSpeaking = false,
            currentRepeat = 1,
            totalRepeats = config.repeatCount.coerceAtLeast(1),
            isPeekAnswer = false,
            isCompleted = false
        )

        launchAutoPlayLoop(fromIndex = safeStart)
    }

    /**
     * 自动连续跳词主循环 (强制自动递增 currentIndex，无缝听写推进)
     */
    private fun launchAutoPlayLoop(fromIndex: Int) {
        autoPlayJob?.cancel()
        autoPlayJob = playerScope.launch {
            var idx = fromIndex
            isStopped = false
            Log.i(TAG, "Starting auto-play loop: fromIndex=$fromIndex, totalWords=${wordQueue.size}")

            try {
                while (isActive && !isStopped && idx < wordQueue.size) {
                    // 1. 检查暂停状态
                    while (isActive && !isStopped && _isPaused.value) {
                        delay(100L)
                    }
                    if (!isActive || isStopped) break

                    _currentIndex.value = idx
                    val currentWordItem = wordQueue[idx]
                    val totalPasses = _config.value.repeatCount.coerceAtLeast(1)

                    Log.i(TAG, "Auto-playing word [$idx/${wordQueue.size}]: '${currentWordItem.word}'")

                    _state.update {
                        it.copy(
                            currentIndex = idx,
                            totalCount = wordQueue.size,
                            currentWord = currentWordItem,
                            isPlaying = true,
                            isSpeaking = false,
                            currentRepeat = 1,
                            totalRepeats = totalPasses,
                            isPeekAnswer = false,
                            isCompleted = false
                        )
                    }

                    // 2. 获取或即时合成当前单词的音频数据 (纯内存纳秒级读取，不存在则内存合成)
                    val wordText = currentWordItem.word.trim()
                    val activeSid = TtsSettingsRepository.getSettings().getActiveSlot().speakerId
                    val cacheKey = "${wordText.lowercase()}_sid$activeSid"

                    var audioData = audioMemoryCache[cacheKey]
                    if (audioData == null) {
                        try {
                            val res = ExternalTtsEngineManager.synthesize(wordText)
                            audioData = res.getOrNull()
                            if (audioData != null) {
                                audioMemoryCache[cacheKey] = audioData
                            } else {
                                Log.w(TAG, "Synthesis failed for '$wordText': ${res.exceptionOrNull()?.message}")
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Synthesize error for '$wordText'", e)
                        }
                    }

                    // 3. 按设置的遍数 (repeatCount) 连续播报当前单词
                    for (pass in 1..totalPasses) {
                        if (!isActive || isStopped || _isPaused.value) break

                        _currentPass.value = pass
                        _state.update { it.copy(currentRepeat = pass, isSpeaking = true) }

                        // 阻塞式播放当前 PCM 并精确等待发音放完
                        val preprocessed = PhraseTextPreprocessor.prepareTextForTts(wordText)
                        val isUk = TtsSettingsRepository.getSettings().currentAccent == com.k2fsa.sherpa.onnx.dictation.model.AccentType.UK
                        val ctx = appContext
                        val playedPinned = ctx != null &&
                            DictionaryAudioFallback.shouldPreferCachedOnlineAudio(ctx, wordText) &&
                            DictionaryAudioFallback.playCachedAudioIfExists(ctx, wordText, isUk)
                        if (playedPinned) {
                            // 已播放用户记录的在线原声缓存
                        } else if (audioData != null && AudioSignalProcessor.isAudioTrulyValid(audioData.samples, audioData.sampleRate, preprocessed)) {
                            val durMs = AudioSignalProcessor.calculateActiveDurationMs(audioData.samples, audioData.sampleRate)
                            TtsDiagnosticState.recordLocalModelSuccess(wordText, preprocessed, durMs)
                            playAudioAndWaitCompletion(audioData.samples, audioData.sampleRate)
                        } else {
                            // 本地合成失败或静音，启动外部双重保底防线（有道/百度真人原声缓存/下载 + Android 系统原生 TTS）
                            Log.w(TAG, "自动听写当前词 '$wordText' 本地模型合成未达标，启动双重保底防线(isUk=$isUk)...")
                            ctx?.let {
                                TtsPlaybackCoordinator.playFallbackAudio(it, wordText, isUk)
                            }
                        }

                        _state.update { it.copy(isSpeaking = false) }

                        if (!isActive || isStopped || _isPaused.value) break

                        // 听写间隔期：平滑在后台预合成下一个单词进入内存，0ms 秒切
                        if (pass == totalPasses) {
                            val nextIdx = idx + 1
                            if (nextIdx < wordQueue.size) {
                                val nextWord = wordQueue[nextIdx].word.trim()
                                val nextKey = "${nextWord.lowercase()}_sid$activeSid"
                                if (!audioMemoryCache.containsKey(nextKey)) {
                                    try {
                                        ExternalTtsEngineManager.synthesize(nextWord).getOrNull()?.let {
                                            audioMemoryCache[nextKey] = it
                                        }
                                    } catch (_: Exception) {}
                                }
                            }
                        }

                        // 等待用户设置的间隔秒数 (支持 100ms 快速响应打断)
                        val intervalMs = (_config.value.intervalSeconds * 1000L).coerceAtLeast(500L)
                        var waited = 0L
                        while (isActive && !isStopped && !_isPaused.value && waited < intervalMs) {
                            delay(100L)
                            waited += 100L
                        }
                    }

                    if (!isActive || isStopped) break
                    if (_isPaused.value) {
                        // 若被用户主动按了暂停，保持在当前词位置，等待恢复
                        continue
                    }

                    // 4. 当前词播完：回写已学进度 (独立 try-catch，绝不因 IO 异常导致跳词中断)
                    if (currentWordbookId.isNotBlank()) {
                        try {
                            wordbookRepository?.markWordLearned(currentWordbookId, currentWordItem.id)
                        } catch (e: Exception) {
                            Log.w(TAG, "Error marking word learned: ${e.message}")
                        }
                    }

                    // 5. 【极其核心】：强制无条件自动递增，进入下一个单词！
                    idx += 1
                    _currentIndex.value = idx
                    Log.i(TAG, "Auto-advanced to word index $idx of ${wordQueue.size}")
                }

                // 6. 整轮单词自动听写完毕
                if (idx >= wordQueue.size && isActive && !isStopped) {
                    Log.i(TAG, "All words completed successfully!")
                    _state.update {
                        it.copy(
                            isCompleted = true,
                            isPlaying = false,
                            isSpeaking = false,
                            currentIndex = (wordQueue.size - 1).coerceAtLeast(0)
                        )
                    }
                    withContext(Dispatchers.Main) {
                        onSessionFinishedCallback?.invoke()
                    }
                }
            } catch (e: CancellationException) {
                Log.d(TAG, "Auto play loop cancelled normally")
            } catch (e: Exception) {
                Log.e(TAG, "Auto play loop unexpected error", e)
            }
        }
    }

    /**
     * 精确阻塞式物理发音等待器
     * 计算实际音频毫秒数，阻塞写入 AudioTrack，并延时确保声音完全从扬声器放完
     */
    private suspend fun playAudioAndWaitCompletion(samples: FloatArray, sampleRate: Int) {
        if (samples.isEmpty() || _isPaused.value || isStopped) return
        val safeSampleRate = if (sampleRate in 8000..48000) sampleRate else 22050
        AudioTrackReliablePlayer.playBlocking(
            rawSamples = samples,
            sampleRate = safeSampleRate,
            tailPadSeconds = 0.0,
            onTrackCreated = { track ->
                trackMutex.withLock {
                    activeTrack?.let { old -> runCatching { old.stop(); old.release() } }
                    activeTrack = track
                }
            },
            onTrackFinished = { track ->
                trackMutex.withLock {
                    if (activeTrack === track) {
                        activeTrack = null
                    }
                }
            },
            shouldContinue = { track ->
                !_isPaused.value && !isStopped && activeTrack === track
            }
        )
    }

    fun pause() {
        _isPaused.value = true
        stopAudioTrack()
        _state.update { it.copy(isPlaying = false, isSpeaking = false) }
    }

    fun resume() {
        if (wordQueue.isNotEmpty()) {
            _isPaused.value = false
            isStopped = false
            _state.update { it.copy(isPlaying = true) }
            if (autoPlayJob?.isActive != true) {
                launchAutoPlayLoop(fromIndex = _currentIndex.value)
            }
        }
    }

    fun togglePlayPause() {
        if (_state.value.isPlaying && !_isPaused.value) {
            pause()
        } else {
            resume()
        }
    }

    fun nextWord() {
        val nextIdx = _currentIndex.value + 1
        if (nextIdx < wordQueue.size) {
            jumpToIndex(nextIdx)
        } else {
            pause()
            _state.update { it.copy(isCompleted = true) }
            onSessionFinishedCallback?.invoke()
        }
    }

    fun previousWord() {
        val prevIdx = _currentIndex.value - 1
        if (prevIdx >= 0) {
            jumpToIndex(prevIdx)
        }
    }

    fun jumpToIndex(index: Int) {
        if (index in wordQueue.indices) {
            autoPlayJob?.cancel()
            stopAudioTrack()
            _isPaused.value = false
            isStopped = false
            _currentIndex.value = index

            _state.update {
                it.copy(
                    currentIndex = index,
                    currentWord = wordQueue[index],
                    currentRepeat = 1,
                    isSpeaking = false,
                    isPeekAnswer = false,
                    isCompleted = false,
                    isPlaying = true
                )
            }

            launchAutoPlayLoop(fromIndex = index)
        }
    }

    fun togglePeekAnswer() {
        _state.update { it.copy(isPeekAnswer = !it.isPeekAnswer) }
    }

    fun setPeekAnswer(peek: Boolean) {
        _state.update { it.copy(isPeekAnswer = peek) }
    }

    fun updateConfig(newConfig: DictationConfig) {
        this._config.value = newConfig
        _state.update { it.copy(totalRepeats = newConfig.repeatCount) }
    }

    private fun stopAudioTrack() {
        try {
            activeTrack?.stop()
            activeTrack?.release()
        } catch (_: Exception) {}
        activeTrack = null
    }

    private fun stopPlaybackInternal() {
        isStopped = true
        autoPlayJob?.cancel()
        autoPlayJob = null
        stopAudioTrack()
        TtsPlaybackCoordinator.stopAllPlayback()
    }

    fun stopAndRelease() {
        _isPaused.value = true
        isStopped = true
        stopPlaybackInternal()
        audioMemoryCache.clear()
    }
}
