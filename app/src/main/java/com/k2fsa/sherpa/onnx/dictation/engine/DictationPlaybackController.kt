package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import kotlinx.coroutines.CancellationException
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

/**
 * 根治“读完 climate 卡住不往后走 terrain”的阻塞式播放状态机与自动推进主控制器
 */
class DictationPlaybackController(
    private val context: Context,
    private val onWordDictatedOnce: suspend (WordItem) -> Unit = {},
    private val onSessionFinished: () -> Unit = {}
) {
    companion object {
        private const val TAG = "DictationPlaybackCtrl"
    }

    private val controllerScope = CoroutineScope(Dispatchers.IO)
    val prefetchManager = AudioPreSynthesizeCache(context)

    private val _playerState = MutableStateFlow(DictationPlayerState())
    val playerState: StateFlow<DictationPlayerState> = _playerState.asStateFlow()

    private var wordsList: List<WordItem> = emptyList()
    private var config: DictationConfig = DictationConfig()

    private var mainLoopJob: Job? = null
    private var activeTrack: AudioTrack? = null
    private val trackMutex = Mutex()

    @Volatile
    private var isPaused = false

    /**
     * 启动或重置听写播放流水线
     */
    fun start(
        words: List<WordItem>,
        dictationConfig: DictationConfig,
        startIndex: Int = 0
    ) {
        stopCurrentPlayback()
        this.wordsList = words
        this.config = dictationConfig
        this.isPaused = false

        if (words.isEmpty()) {
            _playerState.value = DictationPlayerState(isCompleted = true)
            return
        }

        val safeStart = startIndex.coerceIn(0, words.size - 1)
        _playerState.value = DictationPlayerState(
            currentIndex = safeStart,
            totalCount = words.size,
            currentWord = words[safeStart],
            isPlaying = true,
            isSpeaking = false,
            currentRepeat = 1,
            totalRepeats = dictationConfig.repeatCount,
            isPeekAnswer = false,
            isCompleted = false
        )

        // 启动主推进循环协程
        launchMainLoop(fromIndex = safeStart)
    }

    /**
     * 自动推进主循环逻辑 (Auto-Advance Loop)
     */
    private fun launchMainLoop(fromIndex: Int) {
        mainLoopJob?.cancel()
        mainLoopJob = controllerScope.launch {
            var completedAll = false
            try {
                for (wordIndex in fromIndex until wordsList.size) {
                    if (!isActive || isPaused) break
                    val currentWord = wordsList[wordIndex]

                    _playerState.value = _playerState.value.copy(
                        currentIndex = wordIndex,
                        currentWord = currentWord,
                        isPlaying = true,
                        isSpeaking = false
                    )

                    // 触发后台滑动窗口预合成：准备 wordIndex + 1 到 wordIndex + 5 的音频文件
                    prefetchManager.triggerPrefetchWindow(wordIndex, wordsList)

                    // 按用户设置的播放次数循环（如 2 次）
                    for (pass in 1..config.repeatCount) {
                        if (!isActive || isPaused) break

                        // 更新底部橙色小圆点 (1, 2, 3)
                        _playerState.value = _playerState.value.copy(
                            currentRepeat = pass,
                            isSpeaking = true
                        )

                        // 1. 若用户长按主动联网记录过该词发音，优先播放在线缓存原声；否则走预合成离线音频与双重保底
                        val preprocessed = PhraseTextPreprocessor.prepareTextForTts(currentWord.word)
                        val isUk = SherpaTtsEngineManager.isUkAccent()
                        val playedPinned = DictionaryAudioFallback.shouldPreferCachedOnlineAudio(context, currentWord.word) &&
                            DictionaryAudioFallback.playCachedAudioIfExists(context, currentWord.word, isUk)
                        if (playedPinned) {
                            // 已播放用户锁定的在线词典原声
                        } else {
                            val cachedAudio = prefetchManager.getOrSynthesizeAudio(currentWord)
                            if (cachedAudio != null && AudioSignalProcessor.isAudioTrulyValid(cachedAudio.samples, cachedAudio.sampleRate, preprocessed)) {
                                val durMs = AudioSignalProcessor.calculateActiveDurationMs(cachedAudio.samples, cachedAudio.sampleRate)
                                TtsDiagnosticState.recordLocalModelSuccess(currentWord.word, preprocessed, durMs)
                                playPcmAndWait(cachedAudio.samples, cachedAudio.sampleRate)
                            } else {
                                // 本地模型无法合成该词或未达标，启动外部双重保底（有道/百度真人原声缓存/下载 + Android 系统原生 TTS）
                                Log.w(TAG, "听写当前词 '${currentWord.word}' 本地模型无法发声或未达标，启用双重保底防线(isUk=$isUk)...")
                                TtsPlaybackCoordinator.playFallbackAudio(context, currentWord.word, isUk)
                            }
                        }

                        _playerState.value = _playerState.value.copy(isSpeaking = false)

                        if (!isActive || isPaused) break

                        // 2. 播完一遍后，精确等待用户设置或自适应计算的间隔时间，支持可中断快速响应
                        val intervalMs = DictationConfig.calculateWaitTimeMs(
                            text = currentWord.word,
                            baseIntervalSec = config.intervalSeconds,
                            isAdaptive = config.adaptiveInterval
                        )
                        delayWithPauseCheck(intervalMs)
                    }

                    if (!isActive || isPaused) break

                    // 本词的所有遍数已播完！记录该词已完成一次听写学习
                    onWordDictatedOnce(currentWord)

                    // 检查自动下一词开关：默认开启时，for 循环自动进入 wordIndex + 1 (即从 climate 丝滑自动跳到 terrain)！
                    if (!config.autoPlayNext) {
                        _playerState.value = _playerState.value.copy(isPlaying = false)
                        isPaused = true
                        break
                    }

                    if (wordIndex == wordsList.size - 1) {
                        completedAll = true
                    }
                }

                // 当整个队列全部听写完毕时
                if (completedAll) {
                    _playerState.value = _playerState.value.copy(
                        isCompleted = true,
                        isPlaying = false,
                        isSpeaking = false
                    )
                    prefetchManager.clearAllTempAudioFiles()
                    onSessionFinished()
                }
            } catch (e: CancellationException) {
                // 协程被主动取消或重定向
            } catch (e: Exception) {
                Log.e(TAG, "Main playback loop encountered error", e)
            }
        }
    }

    /**
     * 精确时长的阻塞式音频播放 (AudioTrack MODE_STATIC 静态防截断模式)：
     * 1. 音频 DSP 润色（保留起音呼吸，音量归一化，前后静音保护）
     * 2. AudioTrack MODE_STATIC 一次性全量预写入，消除短音节硬件吞音
     * 3. 严格追踪硬件 playbackHeadPosition 确保物理发音完毕不被截断
     */
    private suspend fun playPcmAndWait(rawSamples: FloatArray, sampleRate: Int) {
        if (rawSamples.isEmpty() || sampleRate <= 0 || isPaused) return
        // 遵循【指令四】：绝不裁剪任何一帧原采样点，仅在末尾追加 250ms 静音缓冲保护尾音
        AudioTrackReliablePlayer.playBlocking(
            rawSamples = rawSamples,
            sampleRate = sampleRate,
            tailPadSeconds = 0.25,
            onTrackCreated = { track ->
                trackMutex.withLock {
                    activeTrack?.let { old -> runCatching { old.pause(); old.flush(); old.release() } }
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
                !isPaused && activeTrack === track
            }
        )
    }

    /**
     * 高精度可中断延时，支持以 50ms 为粒度检测暂停或中断
     */
    private suspend fun delayWithPauseCheck(targetMs: Long) {
        var elapsed = 0L
        val step = 50L
        while (elapsed < targetMs && !isPaused) {
            delay(step)
            elapsed += step
        }
    }

    fun pause() {
        isPaused = true
        mainLoopJob?.cancel()
        mainLoopJob = null
        stopCurrentPlayback()
        _playerState.value = _playerState.value.copy(
            isPlaying = false,
            isSpeaking = false
        )
    }

    fun resume() {
        if (isPaused && wordsList.isNotEmpty()) {
            isPaused = false
            _playerState.value = _playerState.value.copy(isPlaying = true)
            launchMainLoop(fromIndex = _playerState.value.currentIndex)
        }
    }

    fun togglePlayPause() {
        if (_playerState.value.isPlaying && !isPaused) {
            pause()
        } else {
            resume()
        }
    }

    fun nextWord() {
        val nextIdx = _playerState.value.currentIndex + 1
        if (nextIdx < wordsList.size) {
            jumpToIndex(nextIdx)
        } else {
            pause()
            _playerState.value = _playerState.value.copy(isCompleted = true)
            prefetchManager.clearAllTempAudioFiles()
            onSessionFinished()
        }
    }

    fun previousWord() {
        val prevIdx = _playerState.value.currentIndex - 1
        if (prevIdx >= 0) {
            jumpToIndex(prevIdx)
        }
    }

    fun jumpToIndex(index: Int) {
        if (index in wordsList.indices) {
            mainLoopJob?.cancel()
            stopCurrentPlayback()
            isPaused = false

            _playerState.value = _playerState.value.copy(
                currentIndex = index,
                currentWord = wordsList[index],
                currentRepeat = 1,
                isSpeaking = false,
                isPeekAnswer = false,
                isCompleted = false,
                isPlaying = true
            )

            launchMainLoop(fromIndex = index)
        }
    }

    fun togglePeekAnswer() {
        _playerState.value = _playerState.value.copy(
            isPeekAnswer = !_playerState.value.isPeekAnswer
        )
    }

    fun setPeekAnswer(peek: Boolean) {
        _playerState.value = _playerState.value.copy(isPeekAnswer = peek)
    }

    fun updateConfig(newConfig: DictationConfig) {
        this.config = newConfig
        _playerState.value = _playerState.value.copy(
            totalRepeats = newConfig.repeatCount
        )
    }

    private fun stopCurrentPlayback() {
        try {
            activeTrack?.stop()
            activeTrack?.release()
        } catch (_: Exception) {}
        activeTrack = null
        TtsPlaybackCoordinator.stopAllPlayback()
    }

    fun release() {
        isPaused = true
        mainLoopJob?.cancel()
        stopCurrentPlayback()
        prefetchManager.clearAllTempAudioFiles()
    }
}
