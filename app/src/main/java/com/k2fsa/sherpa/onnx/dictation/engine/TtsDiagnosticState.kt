package com.k2fsa.sherpa.onnx.dictation.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TtsDiagnosticInfo(
    val channel: String = "",           // "本地模型" 或 "词典原声缓存兜底" 或 "系统原生TTS"
    val preprocessedText: String = "",  // 如 "do something for somebody"
    val durationMs: Long = 0L,          // 真实有效物理发音时长 (毫秒)
    val statusMessage: String = "",     // 完整状态描述
    val isFallback: Boolean = false,    // 是否触发了兜底
    val timestamp: Long = 0L
)

/**
 * 全局 TTS 发音诊断状态发布器：
 * 实时监测并透视当前发音通道（本地模型 / 词典原声缓存兜底 / 系统原生 TTS）与声学时长
 */
object TtsDiagnosticState {
    private val _lastDiagnostic = MutableStateFlow<TtsDiagnosticInfo?>(null)
    val lastDiagnostic: StateFlow<TtsDiagnosticInfo?> = _lastDiagnostic.asStateFlow()

    fun recordLocalModelSuccess(rawText: String, preprocessedText: String, durationMs: Long) {
        _lastDiagnostic.value = TtsDiagnosticInfo(
            channel = "本地模型",
            preprocessedText = preprocessedText,
            durationMs = durationMs,
            statusMessage = "🎙️ 发音通道: 本地模型 | 预处理文本: \"$preprocessedText\" | 有效时长: ${durationMs}ms",
            isFallback = false,
            timestamp = System.currentTimeMillis()
        )
    }

    fun recordDictionaryFallback(rawText: String, preprocessedText: String, isCached: Boolean, durationMs: Long = 0L) {
        val extra = if (isCached) "本地缓存秒播" else "联网实时下载并缓存"
        val durStr = if (durationMs > 0) " | 时长: ${durationMs}ms" else ""
        _lastDiagnostic.value = TtsDiagnosticInfo(
            channel = "词典原声缓存兜底",
            preprocessedText = preprocessedText,
            durationMs = durationMs,
            statusMessage = "🌐 发音通道: 词典原声缓存兜底 ($extra) | 预处理: \"$preprocessedText\"$durStr (本地模型未达标已自动切换)",
            isFallback = true,
            timestamp = System.currentTimeMillis()
        )
    }

    fun recordSystemTtsFallback(rawText: String, preprocessedText: String) {
        _lastDiagnostic.value = TtsDiagnosticInfo(
            channel = "系统原生TTS",
            preprocessedText = preprocessedText,
            durationMs = 0L,
            statusMessage = "🛡️ 发音通道: Android 系统原生 TTS 终极离线保底 | 预处理: \"$preprocessedText\"",
            isFallback = true,
            timestamp = System.currentTimeMillis()
        )
    }
}
