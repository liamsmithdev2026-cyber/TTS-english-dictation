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

    suspend fun preSynthesizeToMemory(
        text: String,
        speedOverride: Float? = null,
        contextOverride: Context? = null
    ) {
        ExternalTtsEngineManager.preSynthesizeToMemory(text, speedOverride, contextOverride)
    }

    suspend fun synthesizePhraseGuaranteed(
        phrase: String,
        sid: Int = -1,
        speed: Float = 0f
    ): Pair<FloatArray, Int> {
        return ExternalTtsEngineManager.synthesizePhraseGuaranteed(phrase, sid, speed)
    }

    suspend fun synthesizeAndPlayBlocking(
        text: String,
        speedOverride: Float? = null,
        contextOverride: Context? = null
    ) {
        ExternalTtsEngineManager.synthesizeAndPlayBlocking(text, speedOverride, contextOverride)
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
        ExternalTtsEngineManager.synthesizeAndPlayBlocking(trimmed, contextOverride = context)
    }

    fun stopAudioImmediately() {
        ExternalTtsEngineManager.stopAudioImmediately()
    }

    override fun release() {
        ExternalTtsEngineManager.release()
    }
}
