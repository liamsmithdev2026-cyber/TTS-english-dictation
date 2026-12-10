package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import kotlinx.coroutines.flow.StateFlow
import java.io.File

enum class EngineState {
    UNINITIALIZED,
    INITIALIZING,
    READY,
    SYNTHESIZING,
    ERROR
}

data class TtsSynthesizeRequest(
    val requestId: String,
    val text: String,           // 待合成的英文句子
    val speakerId: Int = 0,     // 发音人 ID (sid)
    val speed: Float = 1.0f     // 语速控制 (0.5f ~ 2.0f)，传递给 OfflineTts.generate(text, sid, speed)
)

data class TtsAudioResult(
    val requestId: String,
    val samples: FloatArray,    // 原始 PCM 浮点音频流 (-1.0f ~ 1.0f)
    val sampleRate: Int,        // 采样率 (如 22050 Hz)
    val wavFile: File?          // 落地缓存后的本地 WAV 文件路径
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as TtsAudioResult
        if (requestId != other.requestId) return false
        if (!samples.contentEquals(other.samples)) return false
        if (sampleRate != other.sampleRate) return false
        if (wavFile != other.wavFile) return false
        return true
    }

    override fun hashCode(): Int {
        var result = requestId.hashCode()
        result = 31 * result + samples.contentHashCode()
        result = 31 * result + sampleRate
        result = 31 * result + (wavFile?.hashCode() ?: 0)
        return result
    }
}

interface ISherpaTtsEngine {
    val engineState: StateFlow<EngineState>
    val lastError: StateFlow<String?>
    suspend fun initEngine(context: Context, modelDir: String = "kokoro-en-v0_19"): Result<Int>
    suspend fun synthesizeToWav(request: TtsSynthesizeRequest, cacheDir: File): Result<TtsAudioResult>
    fun playAudioStream(samples: FloatArray, sampleRate: Int)
    fun stopPlayback()
    fun release()
}
