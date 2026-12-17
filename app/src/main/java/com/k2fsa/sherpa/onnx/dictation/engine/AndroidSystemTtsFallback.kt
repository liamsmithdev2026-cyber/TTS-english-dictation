package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * 第二层外部保底：纯离线 Android 原生系统 TTS 引擎保底
 * 当无网或断网飞行模式下，且前序机制（Sherpa 模型、同音替身、词典 MP3 缓存）全部失败时作为终极兜底。
 * 1. 预先初始化 TextToSpeech 引擎
 * 2. 按照口音设置 Locale.US 或 Locale.UK
 * 3. 阻塞式朗读单词并监听 UtteranceProgressListener，确保 100% 绝不卡壳静音
 */
object AndroidSystemTtsFallback {
    private const val TAG = "SystemTtsFallback"

    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var isSpeakingNow: Boolean = false
    private val isInitialized = AtomicBoolean(false)
    private val initLock = Any()

    fun isPlayingAudio(): Boolean = isSpeakingNow

    fun initialize(context: Context) {
        if (tts != null && isInitialized.get()) return

        synchronized(initLock) {
            if (tts != null && isInitialized.get()) return
            try {
                val appContext = context.applicationContext
                tts = TextToSpeech(appContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        isInitialized.set(true)
                        Log.i(TAG, "Android 原生系统 TTS 引擎初始化成功")
                    } else {
                        isInitialized.set(false)
                        Log.e(TAG, "Android 原生系统 TTS 引擎初始化失败: $status")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "创建 TextToSpeech 异常", e)
            }
        }
    }

    suspend fun speakAndWait(word: String, isUk: Boolean, context: Context? = null): Boolean = withContext(Dispatchers.Main) {
        val cleanWord = PhraseTextPreprocessor.prepareTextForTts(word)
        if (cleanWord.isBlank()) return@withContext false

        if ((tts == null || !isInitialized.get()) && context != null) {
            initialize(context)
            var waited = 0
            while (!isInitialized.get() && waited < 1500) {
                kotlinx.coroutines.delay(50)
                waited += 50
            }
        }

        val currentTts = tts
        if (currentTts == null || !isInitialized.get()) {
            Log.w(TAG, "System TTS 尚未初始化完成，无法发音: '$cleanWord'")
            return@withContext false
        }

        // 设置口音 Locale
        val targetLocale = if (isUk) Locale.UK else Locale.US
        val langResult = currentTts.setLanguage(targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            currentTts.setLanguage(Locale.ENGLISH)
        }

        suspendCancellableCoroutine<Boolean> { cont ->
            val utteranceId = "fallback_utterance_${System.currentTimeMillis()}"

            currentTts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {
                    isSpeakingNow = true
                    Log.d(TAG, "System TTS 开始发音: '$cleanWord' (id: $id)")
                }

                override fun onDone(id: String?) {
                    if (id == utteranceId) {
                        isSpeakingNow = false
                        if (cont.isActive) {
                            Log.d(TAG, "System TTS 发音完成: '$cleanWord'")
                            TtsDiagnosticState.recordSystemTtsFallback(word, cleanWord)
                            cont.resume(true)
                        }
                    }
                }

                override fun onError(id: String?) {
                    if (id == utteranceId) {
                        isSpeakingNow = false
                        if (cont.isActive) {
                            Log.w(TAG, "System TTS 发音出错: '$cleanWord'")
                            cont.resume(false)
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?, errorCode: Int) {
                    if (id == utteranceId) {
                        isSpeakingNow = false
                        if (cont.isActive) {
                            Log.w(TAG, "System TTS 发音出错(code $errorCode): '$cleanWord'")
                            cont.resume(false)
                        }
                    }
                }
            })

            cont.invokeOnCancellation {
                isSpeakingNow = false
                try {
                    currentTts.stop()
                } catch (_: Exception) {}
            }

            val speakResult = currentTts.speak(
                cleanWord,
                TextToSpeech.QUEUE_FLUSH,
                null,
                utteranceId
            )

            if (speakResult != TextToSpeech.SUCCESS) {
                isSpeakingNow = false
                Log.e(TAG, "TextToSpeech.speak 调用失败: $speakResult")
                if (cont.isActive) cont.resume(false)
            }
        }
    }

    fun stopAudio() {
        isSpeakingNow = false
        try {
            tts?.stop()
        } catch (_: Exception) {}
    }

    fun release() {
        isSpeakingNow = false
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {}
        tts = null
        isInitialized.set(false)
    }
}
