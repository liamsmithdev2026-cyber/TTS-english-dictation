package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import java.io.File

/**
 * 门面对象：统一委托给具备外部模型扫描与双口音路由能力的 ExternalTtsEngineManager
 */
object SherpaTtsEngineManager : ISherpaTtsEngine {

    val ttsMutex: Mutex
        get() = ExternalTtsEngineManager.ttsMutex

    override val engineState: StateFlow<EngineState>
        get() = ExternalTtsEngineManager.engineState

    override val lastError: StateFlow<String?>
        get() = ExternalTtsEngineManager.lastError

    override suspend fun initEngine(context: Context, modelDir: String): Result<Int> {
        return ExternalTtsEngineManager.initEngine(context, modelDir)
    }

    override suspend fun synthesizeToWav(
        request: TtsSynthesizeRequest,
        cacheDir: File
    ): Result<TtsAudioResult> {
        return ExternalTtsEngineManager.synthesizeToWav(request, cacheDir)
    }

    suspend fun synthesize(
        text: String,
        speakerId: Int = -1,
        speed: Float = 0f
    ): Result<TtsAudioResult> {
        return ExternalTtsEngineManager.synthesize(text, speakerId, speed)
    }

    override fun playAudioStream(samples: FloatArray, sampleRate: Int) {
        ExternalTtsEngineManager.playAudioStream(samples, sampleRate)
    }

    override fun stopPlayback() {
        ExternalTtsEngineManager.stopPlayback()
    }

    suspend fun preSynthesizeToMemory(text: String, speedOverride: Float? = null) {
        ExternalTtsEngineManager.preSynthesizeToMemory(text, speedOverride)
    }

    suspend fun synthesizePhraseGuaranteed(
        phrase: String,
        sid: Int = -1,
        speed: Float = 0f
    ): Pair<FloatArray, Int> {
        return ExternalTtsEngineManager.synthesizePhraseGuaranteed(phrase, sid, speed)
    }

    suspend fun synthesizeAndPlayBlocking(text: String, speedOverride: Float? = null) {
        ExternalTtsEngineManager.synthesizeAndPlayBlocking(text, speedOverride)
    }

    fun isUkAccent(): Boolean {
        return ExternalTtsEngineManager.currentAccent.value == com.k2fsa.sherpa.onnx.dictation.model.AccentType.UK
    }

    suspend fun playFallbackAudio(context: Context, text: String): Boolean {
        return TtsPlaybackCoordinator.playFallbackAudio(context, text, isUkAccent())
    }

    suspend fun playFullAudioReliably(samples: FloatArray, sampleRate: Int) {
        ExternalTtsEngineManager.playFullAudioReliably(samples, sampleRate)
    }

    suspend fun speakWithFallback(context: Context, text: String) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        val isUk = isUkAccent()

        // 0. 若用户长按“联网查音并记录”过该词，或开启了“已缓存真人原声优先”，优先播放本地永久记录的真人在线原声！
        if (DictionaryAudioFallback.shouldPreferCachedOnlineAudio(context, trimmed)) {
            if (DictionaryAudioFallback.playCachedAudioIfExists(context, trimmed, isUk)) {
                return
            }
        }

        if (trimmed.contains(" ")) {
            // 【📗 短语专属通道】：先确保所有词元都在词典中；若包含 OOV 生词直接抛出进入联网/系统保底
            try {
                val (phraseSamples, phraseSr) = synthesizePhraseGuaranteed(trimmed)
                if (phraseSamples.isNotEmpty() && phraseSr > 0) {
                    val durMs = AudioSignalProcessor.calculateActiveDurationMs(phraseSamples, phraseSr)
                    TtsDiagnosticState.recordLocalModelSuccess(text, trimmed, durMs)
                    ExternalTtsEngineManager.playFullAudioReliably(phraseSamples, phraseSr)
                    return
                }
            } catch (e: Exception) {
                android.util.Log.w("SherpaTts", "短语合成失败或含未收录词，启动外部保底: ${e.message}")
            }
            TtsPlaybackCoordinator.playFallbackAudio(context, trimmed, isUk)
            return
        }

        val clean = PhraseTextPreprocessor.prepareTextForTts(text)
        // 单单词若不在本地 Kokoro 词典（且无英美拼写映射），直接启动联网词典原声 + 系统 TTS 保底！
        if (!ExternalTtsEngineManager.areAllTokensCoveredByLexicon(clean)) {
            android.util.Log.i("SherpaTts", "单词 '$clean' 为 Kokoro 词典未收录词，直接触发联网词典原声保底...")
            TtsPlaybackCoordinator.playFallbackAudio(context, text, isUk)
            return
        }

        val res = synthesize(clean).getOrNull()
        if (res != null && AudioSignalProcessor.isAudioTrulyValid(res.samples, res.sampleRate, clean)) {
            val dur = AudioSignalProcessor.calculateActiveDurationMs(res.samples, res.sampleRate)
            TtsDiagnosticState.recordLocalModelSuccess(text, clean, dur)
            ExternalTtsEngineManager.playFullAudioReliably(res.samples, res.sampleRate)
        } else {
            TtsPlaybackCoordinator.playFallbackAudio(context, text, isUk)
        }
    }

    fun stopAudioImmediately() {
        ExternalTtsEngineManager.stopAudioImmediately()
    }

    override fun release() {
        ExternalTtsEngineManager.release()
    }
}
