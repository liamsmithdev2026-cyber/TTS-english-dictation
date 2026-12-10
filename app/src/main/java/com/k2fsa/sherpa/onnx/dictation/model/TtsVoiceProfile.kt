package com.k2fsa.sherpa.onnx.dictation.model

import android.content.Context
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

enum class AccentType(val label: String, val flag: String) {
    US("美式发音 (US)", "🇺🇸"),
    UK("英式发音 (UK)", "🇬🇧")
}

data class AccentSlotConfig(
    val accentType: AccentType,
    val modelFolderName: String = "", // 绑定的模型文件夹名称 (空字符串表示使用内置默认模型)
    val speakerId: Int = 0,          // 发音人 ID (sid)。在 Kokoro 模型中，sid 0~10 为美音，11~19 为英音
    val defaultSpeed: Float = 1.0f
)

data class AdvancedTtsAcousticParams(
    val speed: Float = 1.0f,
    val numThreads: Int = 4,
    val maxNumSentences: Int = 10,
    val noiseScale: Float = 0.667f,
    val noiseScaleW: Float = 0.800f,
    val lengthScale: Float = 1.0f
)

data class GlobalTtsSettings(
    val currentAccent: AccentType = AccentType.US, // 当前全局激活的口音
    val usSlot: AccentSlotConfig = AccentSlotConfig(AccentType.US, "", speakerId = 0, defaultSpeed = 1.0f),
    val ukSlot: AccentSlotConfig = AccentSlotConfig(AccentType.UK, "", speakerId = 7, defaultSpeed = 1.0f),
    val advancedParams: AdvancedTtsAcousticParams = AdvancedTtsAcousticParams(),
    val activeModelFolderName: String = "" // 当前全局激活的模型文件夹名称 (空代表内置)
) {
    fun getActiveSlot(): AccentSlotConfig {
        return if (currentAccent == AccentType.US) usSlot else ukSlot
    }
}

object TtsSettingsRepository {
    private const val FILE_NAME = "tts_settings.json"
    private val gson = Gson()

    private val _settingsFlow = MutableStateFlow(GlobalTtsSettings())
    val settingsFlow: StateFlow<GlobalTtsSettings> = _settingsFlow.asStateFlow()

    fun getSettings(): GlobalTtsSettings = _settingsFlow.value

    /**
     * 启动首帧极速同步读取 tts_settings.json（< 1ms），保证界面立刻展示用户上次保存的真实口音（美音/英音）
     */
    fun preloadFast(context: Context) {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        if (!file.exists()) return
        runCatching {
            val loaded = gson.fromJson(file.readText(), GlobalTtsSettings::class.java)
            if (loaded != null) {
                _settingsFlow.value = loaded
            }
        }
    }

    suspend fun initialize(context: Context) = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, FILE_NAME)
        if (file.exists()) {
            try {
                val json = file.readText()
                val loaded = gson.fromJson(json, GlobalTtsSettings::class.java)
                if (loaded != null) {
                    // 自动纠正旧版本的低 noiseScale 劣化参数与 maxNumSentences，恢复官方出厂黄金声学参数
                    val correctedParams = if (loaded.advancedParams.noiseScale < 0.60f || loaded.advancedParams.noiseScaleW < 0.70f || loaded.advancedParams.maxNumSentences < 10) {
                        loaded.advancedParams.copy(noiseScale = 0.667f, noiseScaleW = 0.800f, lengthScale = 1.0f, maxNumSentences = 10)
                    } else {
                        loaded.advancedParams
                    }
                    val correctedUkSlot = if (loaded.ukSlot.speakerId == 6 && loaded.ukSlot.modelFolderName.isBlank()) {
                        loaded.ukSlot.copy(speakerId = 7)
                    } else {
                        loaded.ukSlot
                    }
                    val updated = loaded.copy(advancedParams = correctedParams, ukSlot = correctedUkSlot)
                    _settingsFlow.value = updated
                    saveSettings(context, updated)
                    return@withContext
                }
            } catch (e: Exception) {
                // 回退到默认配置
            }
        }
        val defaultSettings = GlobalTtsSettings()
        _settingsFlow.value = defaultSettings
        saveSettings(context, defaultSettings)
    }

    suspend fun saveSettings(context: Context, settings: GlobalTtsSettings) = withContext(Dispatchers.IO) {
        _settingsFlow.value = settings
        try {
            val file = File(context.filesDir, FILE_NAME)
            file.writeText(gson.toJson(settings))
        } catch (e: Exception) {
            // 忽略写入异常
        }
    }

    suspend fun toggleAccent(context: Context): AccentType = withContext(Dispatchers.IO) {
        val current = _settingsFlow.value
        val next = if (current.currentAccent == AccentType.US) AccentType.UK else AccentType.US
        val updated = current.copy(currentAccent = next)
        saveSettings(context, updated)
        next
    }
}
