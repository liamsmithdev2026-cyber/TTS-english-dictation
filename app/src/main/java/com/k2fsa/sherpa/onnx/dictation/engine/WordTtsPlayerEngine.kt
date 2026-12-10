package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import kotlinx.coroutines.flow.StateFlow

data class DictationPlayerState(
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentWord: WordItem? = null,
    val isPlaying: Boolean = false,
    val isSpeaking: Boolean = false,       // 正在发声朗读中 (用于唱盘脉冲呼吸动效)
    val currentRepeat: Int = 1,            // 当前正在播放第几遍 (1-based)
    val totalRepeats: Int = 2,             // 总重复次数
    val isPeekAnswer: Boolean = false,     // 是否睁眼看答案
    val isCompleted: Boolean = false       // 整个列表是否听写完成
)

/**
 * 听写播放器引擎：连接业务层与底层 DictationPlaybackController，
 * 封装预合成流水线、精确阻塞发音等待以及自动学习进度回写。
 */
class WordTtsPlayerEngine(
    private val context: Context,
    private val repository: WordbookRepository,
    private val onSessionFinished: () -> Unit = {}
) {
    private var wordbookId: String = ""

    private val controller = DictationPlaybackController(
        context = context,
        onWordDictatedOnce = { word ->
            if (wordbookId.isNotBlank()) {
                repository.markWordLearned(wordbookId, word.id)
            }
        },
        onSessionFinished = {
            onSessionFinished()
        }
    )

    val playerState: StateFlow<DictationPlayerState> = controller.playerState

    fun start(
        wordbookId: String,
        words: List<WordItem>,
        config: DictationConfig,
        startIndex: Int = 0
    ) {
        this.wordbookId = wordbookId
        controller.start(words, config, startIndex)
    }

    fun pause() = controller.pause()
    fun resume() = controller.resume()
    fun togglePlayPause() = controller.togglePlayPause()
    fun nextWord() = controller.nextWord()
    fun previousWord() = controller.previousWord()
    fun jumpToIndex(index: Int) = controller.jumpToIndex(index)
    fun togglePeekAnswer() = controller.togglePeekAnswer()
    fun setPeekAnswer(peek: Boolean) = controller.setPeekAnswer(peek)
    fun updateConfig(newConfig: DictationConfig) = controller.updateConfig(newConfig)
    fun release() = controller.release()
}
