package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import android.util.Log

/**
 * TTS 发音双重保底协调调度器：
 * 第一层保底：有道/牛津词典真人原声（本地持久化缓存 -> 异步免 Key 下载 -> MediaPlayer 播放）
 * 第二层保底：Android 系统原生 TextToSpeech 离线发音引擎（Locale 适配，极端断网永不静音）
 */
object TtsPlaybackCoordinator {
    private const val TAG = "TtsCoordinator"

    fun initialize(context: Context) {
        try {
            DictionaryAudioFallback.getCacheDir(context)
            AndroidSystemTtsFallback.initialize(context)
            Log.i(TAG, "TTS 双重外部保底引擎已就绪")
        } catch (e: Exception) {
            Log.e(TAG, "TTS 双重外部保底初始化异常", e)
        }
    }

    /**
     * 阻塞式执行双重保底播放
     */
    suspend fun playFallbackAudio(context: Context, text: String, isUk: Boolean): Boolean {
        val clean = text.trim()
        if (clean.isBlank()) return false

        Log.i(TAG, "启动外部双重保底防线: '$clean' (isUk=$isUk)")
        AndroidSystemTtsFallback.initialize(context)

        // 第一层：词典真人原声缓存与直连（包含本地已记录缓存、单单词有道/百度在线直连，以及 OOV 短语在线兜底）
        try {
            val dictOk = DictionaryAudioFallback.playAudio(
                context = context,
                word = clean,
                isUk = isUk,
                allowPhrase = clean.contains(" ")
            )
            if (dictOk) {
                Log.i(TAG, "第一层【词典原声保底】成功播放: '$clean'")
                return true
            }
        } catch (e: Exception) {
            Log.w(TAG, "第一层【词典原声保底】执行异常: ${e.message}")
        }

        // 第二层：Android 原生系统 TTS 离线终极保底
        try {
            Log.w(TAG, "第一层未命中或无网，启动第二层【Android 系统原生离线 TTS】: '$clean'")
            val sysOk = AndroidSystemTtsFallback.speakAndWait(clean, isUk, context)
            if (sysOk) {
                Log.i(TAG, "第二层【系统原生 TTS 保底】成功发音: '$clean'")
                return true
            }
        } catch (e: Exception) {
            Log.e(TAG, "第二层【系统原生 TTS 保底】执行异常: ${e.message}")
        }

        Log.e(TAG, "双重保底链路均未能成功发音: '$clean'")
        return false
    }

    fun stopAllPlayback() {
        DictionaryAudioFallback.stopAudio()
        AndroidSystemTtsFallback.stopAudio()
    }

    fun release() {
        stopAllPlayback()
        AndroidSystemTtsFallback.release()
    }
}
