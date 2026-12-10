package com.k2fsa.sherpa.onnx.dictation.engine

import com.k2fsa.sherpa.onnx.dictation.model.AccentType

enum class ModelAccentCapability {
    SINGLE_US,        // 纯美式单人模型 (如 vits-piper-en_US-amy-low)
    SINGLE_UK,        // 纯英式单人模型 (如 vits-piper-en_GB-...)
    SINGLE_OTHER,     // 标准单人英语模型
    KOKORO_MULTI,     // Kokoro 多口音模型 (voices.bin + numSpeakers > 1)
    GENERAL_MULTI     // 通用多发音人模型 (numSpeakers > 1)
}

data class SpeakerInfo(
    val id: Int,
    val name: String,
    val description: String,
    val accent: AccentType? = null
)

data class ModelCapabilityProfile(
    val architecture: ModelArchitecture = ModelArchitecture.UNKNOWN,
    val accentCapability: ModelAccentCapability = ModelAccentCapability.SINGLE_US,
    val speakerCount: Int = 1,
    val sampleRate: Int = 22050,
    val supportsVoiceCloning: Boolean = false,
    val usSpeakers: List<SpeakerInfo> = emptyList(),
    val ukSpeakers: List<SpeakerInfo> = emptyList(),
    val allSpeakers: List<SpeakerInfo> = emptyList(),
    val badgeLabel: String = "🎙️ 标准单人英语模型"
) {
    val isSingleSpeaker: Boolean
        get() = speakerCount <= 1 || accentCapability in listOf(
            ModelAccentCapability.SINGLE_US,
            ModelAccentCapability.SINGLE_UK,
            ModelAccentCapability.SINGLE_OTHER
        )

    companion object {
        fun unloaded(): ModelCapabilityProfile = ModelCapabilityProfile(
            architecture = ModelArchitecture.UNKNOWN,
            accentCapability = ModelAccentCapability.SINGLE_OTHER,
            speakerCount = 0,
            sampleRate = 0,
            supportsVoiceCloning = false,
            usSpeakers = emptyList(),
            ukSpeakers = emptyList(),
            allSpeakers = emptyList(),
            badgeLabel = "待导入模型"
        )
    }
}

object KokoroSpeakerCatalog {
    // 官方 Kokoro-en v0.19 发音人映射表
    val US_SPEAKERS = listOf(
        SpeakerInfo(0, "af_alloy / af_bella", "美式甜美女声", AccentType.US),
        SpeakerInfo(1, "af_nicole", "美式柔和女声", AccentType.US),
        SpeakerInfo(2, "af_sarah", "美式清晰播音女声", AccentType.US),
        SpeakerInfo(3, "af_sky", "美式轻快女声", AccentType.US),
        SpeakerInfo(4, "am_adam", "美式浑厚男声", AccentType.US),
        SpeakerInfo(5, "am_michael", "美式标准男声", AccentType.US)
    )

    val UK_SPEAKERS = listOf(
        SpeakerInfo(6, "bf_emma", "英式伦敦腔女声", AccentType.UK),
        SpeakerInfo(7, "bf_isabella", "英式优雅女声", AccentType.UK),
        SpeakerInfo(8, "bm_george", "英式BBC播音男声", AccentType.UK),
        SpeakerInfo(9, "bm_lewis", "英式年轻男声", AccentType.UK),
        SpeakerInfo(10, "bf_alice", "英式知性女声", AccentType.UK)
    )

    fun getProfile(speakerCount: Int, sampleRate: Int, supportsVoiceCloning: Boolean): ModelCapabilityProfile {
        val us = US_SPEAKERS.filter { it.id < speakerCount }
        val uk = UK_SPEAKERS.filter { it.id < speakerCount }
        val all = mutableListOf<SpeakerInfo>()
        all.addAll(us)
        all.addAll(uk)
        for (i in 11 until speakerCount) {
            all.add(SpeakerInfo(i, "Speaker #$i", "附加发音人", null))
        }
        return ModelCapabilityProfile(
            architecture = ModelArchitecture.KOKORO,
            accentCapability = ModelAccentCapability.KOKORO_MULTI,
            speakerCount = speakerCount,
            sampleRate = sampleRate,
            supportsVoiceCloning = supportsVoiceCloning,
            usSpeakers = us,
            ukSpeakers = uk,
            allSpeakers = all,
            badgeLabel = ""
        )
    }
}

object ModelCapabilityDetector {

    fun detect(
        folderName: String,
        architecture: ModelArchitecture,
        speakerCount: Int,
        sampleRate: Int,
        supportsVoiceCloning: Boolean
    ): ModelCapabilityProfile {
        if (architecture == ModelArchitecture.KOKORO && speakerCount > 1) {
            return KokoroSpeakerCatalog.getProfile(speakerCount, sampleRate, supportsVoiceCloning)
        }

        if (speakerCount <= 1) {
            val lower = folderName.lowercase()
            val capability = when {
                lower.contains("en_us") || lower.contains("en-us") || lower.contains("us") -> ModelAccentCapability.SINGLE_US
                lower.contains("en_gb") || lower.contains("en-gb") || lower.contains("uk") || lower.contains("british") -> ModelAccentCapability.SINGLE_UK
                else -> ModelAccentCapability.SINGLE_OTHER
            }
            val badge = when (capability) {
                ModelAccentCapability.SINGLE_US -> "🇺🇸 纯美式单人模型"
                ModelAccentCapability.SINGLE_UK -> "🇬🇧 纯英式单人模型"
                else -> "🎙️ 标准单人英语模型"
            }
            return ModelCapabilityProfile(
                architecture = architecture,
                accentCapability = capability,
                speakerCount = 1,
                sampleRate = sampleRate,
                supportsVoiceCloning = supportsVoiceCloning,
                badgeLabel = badge,
                allSpeakers = listOf(SpeakerInfo(0, "默认发音人", badge))
            )
        }

        // 通用多发音人模型
        val speakers = (0 until speakerCount).map { i ->
            SpeakerInfo(i, "Speaker #$i", "发音人 #$i")
        }
        return ModelCapabilityProfile(
            architecture = architecture,
            accentCapability = ModelAccentCapability.GENERAL_MULTI,
            speakerCount = speakerCount,
            sampleRate = sampleRate,
            supportsVoiceCloning = supportsVoiceCloning,
            allSpeakers = speakers,
            badgeLabel = "多发音人模型 ($speakerCount 人)"
        )
    }
}
