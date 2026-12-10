package com.k2fsa.sherpa.onnx.dictation.engine

/**
 * 工业级数字音频信号后处理器 (DSP)
 * 1. 彻底废除音频裁剪器：绝不删除、修改原音频任何一帧采样点（保护 /p/ 爆破音前的闭口静音期与自然连读）
 * 2. 尾部保护：末尾原样追加 0.25 秒 0.0f 纯静音，杜绝声卡与硬件 DAC 截断尾音
 * 3. 极简宽容发音判定器：只要本地模型产出了正常声音波形，就 100% 立即播放本地模型的声音，严禁触发联网！
 */
object AudioSignalProcessor {

    /**
     * 极简宽容本地模型可用性校验：
     * 只要原始采样点大于 0.08 秒且峰值 > 0.03f 且有超过 50 个有效发声采样点，直接判定可用！
     */
    fun isLocalModelAudioPlayable(rawSamples: FloatArray?, sampleRate: Int): Boolean {
        if (rawSamples == null || sampleRate <= 0) return false
        // 1. 只要原始采样点大于 0.08 秒 (例如 22050Hz 下大于 1700 个采样点)
        if (rawSamples.size < (sampleRate * 0.08).toInt()) return false

        // 2. 检查是否真的是全 0 死静音，或者只有极微弱的崩坏杂音
        var maxPeak = 0f
        var activeSamples = 0
        for (s in rawSamples) {
            val abs = kotlin.math.abs(s)
            if (abs > maxPeak) maxPeak = abs
            if (abs > 0.015f) activeSamples++
        }
        // 只要峰值大于 0.03f 且有超过 50 个有效发声采样点，就说明本地模型已经成功读出来了！直接返回 true 走本地秒播！
        return maxPeak > 0.03f && activeSamples > 50
    }

    /**
     * 结合期望文本长度的本地音频有效性校验：
     * 防止 OOV 词末尾带 "." 时 Kokoro 为单独 "." 产出 0.1~0.28s 的杂音气泡而误判为本地成功、吞掉联网保底！
     */
    fun isAudioTrulyValid(samples: FloatArray?, sampleRate: Int, expectedText: String = ""): Boolean {
        if (!isLocalModelAudioPlayable(samples, sampleRate)) return false
        val clean = expectedText.trim()
        if (clean.isNotBlank()) {
            val alphaDigits = clean.count { it.isLetterOrDigit() }
            if (alphaDigits >= 4) {
                val activeMs = calculateActiveDurationMs(samples, sampleRate)
                val minRequiredMs = minOf(300L, alphaDigits * 25L)
                if (activeMs < minRequiredMs) {
                    return false
                }
            }
        }
        return true
    }

    fun isAudioValid(samples: FloatArray?, sampleRate: Int = 22050, expectedText: String = ""): Boolean {
        return isLocalModelAudioPlayable(samples, sampleRate)
    }

    /**
     * 计算音频有效发声时长 (毫秒)
     */
    fun calculateActiveDurationMs(samples: FloatArray?, sampleRate: Int): Long {
        if (samples == null || sampleRate <= 0) return 0L
        val noiseGate = 0.015f
        val firstActive = samples.indexOfFirst { kotlin.math.abs(it) > noiseGate }
        val lastActive = samples.indexOfLast { kotlin.math.abs(it) > noiseGate }
        if (firstActive < 0 || lastActive <= firstActive) return (samples.size * 1000L) / sampleRate
        return ((lastActive - firstActive) * 1000L) / sampleRate
    }

    /**
     * 遵循【指令四】：彻底废除切除采样点逻辑，1个采样点都不删！
     * 仅在原数组末尾追加 0.25 秒 0.0f 静音防止声卡硬件截断尾音
     */
    fun processNaturalSpeechSamples(rawSamples: FloatArray, sampleRate: Int): FloatArray {
        if (rawSamples.isEmpty() || sampleRate <= 0) return FloatArray(0)
        val tailPad = (sampleRate * 0.25).toInt()
        val fullSamples = FloatArray(rawSamples.size + tailPad)
        System.arraycopy(rawSamples, 0, fullSamples, 0, rawSamples.size)
        return fullSamples
    }
}
