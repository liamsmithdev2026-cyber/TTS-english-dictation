package com.k2fsa.sherpa.onnx.dictation.engine

import android.util.Log
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 纸笔听写全自动连续推进状态机引擎
 * 严格基于 while 循环 + AudioTrack.WRITE_BLOCKING 阻塞式同步发声
 */
class DictationQueueRunner(
    private val ttsEngine: SherpaTtsEngineManager = SherpaTtsEngineManager
) {
    companion object {
        private const val TAG = "DictationQueueRunner"
    }

    private val runnerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loopJob: Job? = null

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _currentRepeatPass = MutableStateFlow(1) // 当前正在读第几遍 (1..repeatCount)
    val currentRepeatPass: StateFlow<Int> = _currentRepeatPass.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false) // 物理发声中 (驱动黑胶唱盘脉冲动效)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _countdownSeconds = MutableStateFlow(0) // 间隔倒计时提示 (秒)
    val countdownSeconds: StateFlow<Int> = _countdownSeconds.asStateFlow()

    private val _countdownMillis = MutableStateFlow(0L) // 精确毫秒倒计时 (用于自适应等待动态展示)
    val countdownMillis: StateFlow<Long> = _countdownMillis.asStateFlow()

    private val _isCompleted = MutableStateFlow(false)
    val isCompleted: StateFlow<Boolean> = _isCompleted.asStateFlow()

    /**
     * 启动或恢复连续听写队列
     */
    fun startOrResume(
        words: List<WordItem>,
        startIndex: Int,
        configProvider: () -> DictationConfig,
        onWordCompleted: (WordItem) -> Unit,
        onAllFinished: () -> Unit
    ) {
        loopJob?.cancel()
        ttsEngine.stopAudioImmediately()

        if (words.isEmpty()) {
            _isPlaying.value = false
            _isCompleted.value = true
            return
        }

        val safeStart = startIndex.coerceIn(0, words.size - 1)
        _currentIndex.value = safeStart
        _isPlaying.value = true
        _isCompleted.value = false
        _countdownSeconds.value = 0
        _countdownMillis.value = 0L

        Log.i(TAG, "startOrResume: safeStart=$safeStart, total=${words.size}")

        loopJob = runnerScope.launch {
            var index = _currentIndex.value

            // 核心外层循环：只要没有播完最后一个词，就必须一直往后走！
            while (isActive && index < words.size && _isPlaying.value) {
                _currentIndex.value = index
                val currentWord = words[index]
                val config = configProvider()

                Log.i(TAG, "Playing word [$index/${words.size}]: '${currentWord.word}', autoPlayNext=${config.autoPlayNext}")

                // 核心内层循环：当前单词按设置的次数（如 2 次）重复朗读
                val effectivePhraseSpeed = config.getEffectivePhraseSpeed()
                var prefetchedNext = false
                val totalRepeats = config.repeatCount.coerceAtLeast(1)
                for (pass in 1..totalRepeats) {
                    if (!isActive || !_isPlaying.value) break
                    _currentRepeatPass.value = pass

                    // 1. 阻塞式合成并播放当前词/短语，必须等声音完完全全从喇叭播完才往下走！
                    val textToRead = if (config.mode == 0) currentWord.word else currentWord.meaning.ifBlank { currentWord.word }
                    val isPhrase = textToRead.contains(" ") || config.isPhraseMode
                    val speedOverride: Float? = if (isPhrase) {
                        // 短语专属模式：默认 1.05f 自然连读语速，两遍均保持流畅清晰，绝不拖慢至 0.85x
                        effectivePhraseSpeed
                    } else null

                    _isSpeaking.value = true
                    try {
                        ttsEngine.synthesizeAndPlayBlocking(textToRead, speedOverride)
                    } catch (e: Exception) {
                        Log.e(TAG, "synthesizeAndPlayBlocking error for '$textToRead'", e)
                    } finally {
                        _isSpeaking.value = false
                    }

                    if (!isActive || !_isPlaying.value) break

                    // 趁第一遍播完后的静音写词间隙在后台预合成后面两词，避免和第一遍 AudioTrack 冷启动争抢 CPU 引发卡词
                    if (!prefetchedNext) {
                        prefetchedNext = true
                        launch(Dispatchers.IO) {
                            if (index + 1 < words.size) {
                                runCatching {
                                    val nextWord = words[index + 1].word
                                    val nextSpd = if (nextWord.contains(" ") || config.isPhraseMode) effectivePhraseSpeed else null
                                    ttsEngine.preSynthesizeToMemory(nextWord, nextSpd)
                                }
                            }
                            if (index + 2 < words.size) {
                                runCatching {
                                    val next2Word = words[index + 2].word
                                    val next2Spd = if (next2Word.contains(" ") || config.isPhraseMode) effectivePhraseSpeed else null
                                    ttsEngine.preSynthesizeToMemory(next2Word, next2Spd)
                                }
                            }
                        }
                    }

                    // 2. 声音播完后，严格执行等待间隔 (短语模式固定轻快间隔，废除十几秒的长等待算法)
                    val waitMs = if (config.isPhraseMode) {
                        config.phraseIntervalSeconds.coerceAtLeast(1) * 1000L
                    } else {
                        DictationConfig.calculateWaitTimeMs(
                            text = currentWord.word,
                            baseIntervalSec = config.intervalSeconds,
                            isAdaptive = config.adaptiveInterval
                        )
                    }
                    val stepMs = 100L
                    var elapsed = 0L
                    _countdownMillis.value = waitMs
                    _countdownSeconds.value = ((waitMs + 999) / 1000).toInt()
                    while (isActive && _isPlaying.value && elapsed < waitMs) {
                        val remaining = waitMs - elapsed
                        _countdownMillis.value = remaining
                        _countdownSeconds.value = ((remaining + 999) / 1000).toInt()
                        delay(stepMs)
                        elapsed += stepMs
                    }
                    _countdownMillis.value = 0L
                    _countdownSeconds.value = 0
                }

                if (!isActive || !_isPlaying.value) break

                // 当前词的所有遍数已经全部读完！回调记录该词已学一遍
                withContext(Dispatchers.Main) {
                    onWordCompleted(currentWord)
                }

                // 3. 极其关键的判断：检查【自动播放下一词】开关！
                val latestConfig = configProvider()
                if (latestConfig.autoPlayNext) {
                    // 开关打开：自动把索引 +1，直接进入下一轮 while 循环读下一个词！
                    index += 1
                    if (index < words.size) {
                        _currentIndex.value = index
                        Log.i(TAG, "Advanced index to $index")
                    } else {
                        // 已经读完列表里的最后一个词了
                        _isPlaying.value = false
                        _isCompleted.value = true
                        Log.i(TAG, "All words finished!")
                        withContext(Dispatchers.Main) { onAllFinished() }
                        break
                    }
                } else {
                    // 开关关闭：读完当前词规定的遍数后自动暂停；若已读完最后一词则同步结算完成
                    _isPlaying.value = false
                    if (index >= words.lastIndex) {
                        _isCompleted.value = true
                        Log.i(TAG, "Last word finished with autoPlayNext=false!")
                        withContext(Dispatchers.Main) { onAllFinished() }
                    } else {
                        Log.i(TAG, "autoPlayNext is false, stopping at index $index")
                    }
                    break
                }
            }
        }
    }

    fun pause() {
        _isPlaying.value = false
        _isSpeaking.value = false
        _countdownSeconds.value = 0
        _countdownMillis.value = 0L
        loopJob?.cancel()
        ttsEngine.stopAudioImmediately()
    }

    fun togglePlayPause(
        words: List<WordItem>,
        configProvider: () -> DictationConfig,
        onWordCompleted: (WordItem) -> Unit,
        onAllFinished: () -> Unit
    ) {
        if (_isPlaying.value) {
            pause()
        } else {
            startOrResume(words, _currentIndex.value, configProvider, onWordCompleted, onAllFinished)
        }
    }

    fun skipToNext(
        words: List<WordItem>,
        configProvider: () -> DictationConfig,
        onWordCompleted: (WordItem) -> Unit,
        onAllFinished: () -> Unit
    ) {
        val nextIdx = (_currentIndex.value + 1).coerceAtMost(words.size - 1)
        startOrResume(words, nextIdx, configProvider, onWordCompleted, onAllFinished)
    }

    fun skipToPrevious(
        words: List<WordItem>,
        configProvider: () -> DictationConfig,
        onWordCompleted: (WordItem) -> Unit,
        onAllFinished: () -> Unit
    ) {
        val prevIdx = (_currentIndex.value - 1).coerceAtLeast(0)
        startOrResume(words, prevIdx, configProvider, onWordCompleted, onAllFinished)
    }

    fun jumpToIndex(
        words: List<WordItem>,
        targetIndex: Int,
        configProvider: () -> DictationConfig,
        onWordCompleted: (WordItem) -> Unit,
        onAllFinished: () -> Unit
    ) {
        val safeIndex = targetIndex.coerceIn(0, (words.size - 1).coerceAtLeast(0))
        startOrResume(words, safeIndex, configProvider, onWordCompleted, onAllFinished)
    }

    fun replayCurrentWord(
        words: List<WordItem>,
        configProvider: () -> DictationConfig,
        onWordCompleted: (WordItem) -> Unit,
        onAllFinished: () -> Unit
    ) {
        startOrResume(words, _currentIndex.value, configProvider, onWordCompleted, onAllFinished)
    }

    fun stopAndRelease() {
        pause()
    }
}
