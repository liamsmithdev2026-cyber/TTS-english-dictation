package com.k2fsa.sherpa.onnx.dictation.repository

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

enum class OnlineProviderOrder(val code: Int, val label: String, val summary: String) {
    YOUDAO_FIRST(0, "有道优先", "单单词：有道真人 → 百度兜底 · 短语：百度英语"),
    BAIDU_FIRST(1, "百度优先", "百度英语发音 → 有道真人兜底"),
    CUSTOM_FIRST(2, "自定义直链优先", "自定义 URL 模板 → 有道 → 百度");

    companion object {
        fun fromCode(code: Int): OnlineProviderOrder = entries.firstOrNull { it.code == code } ?: YOUDAO_FIRST
    }
}

enum class NetworkTimeoutPreset(val code: Int, val label: String, val connectMs: Int, val readMs: Int) {
    FAST(0, "极速 (2.5s)", 2500, 4000),
    BALANCED(1, "均衡默认 (4.5s)", 4500, 6000),
    TOLERANT(2, "弱网耐受 (8s)", 8000, 12000);

    companion object {
        fun fromCode(code: Int): NetworkTimeoutPreset = entries.firstOrNull { it.code == code } ?: BALANCED
    }
}

data class NetworkAudioSettings(
    val autoOnlineFallbackEnabled: Boolean = true,
    val allowPhraseOnlineFallback: Boolean = true,
    val preferCachedAudioOverLocal: Boolean = false,
    val fetchOnlinePhoneticOnLookup: Boolean = true,
    val providerOrderCode: Int = OnlineProviderOrder.YOUDAO_FIRST.code,
    val timeoutPresetCode: Int = NetworkTimeoutPreset.BALANCED.code,
    val customAudioUrlTemplate: String = ""
) {
    val providerOrder: OnlineProviderOrder
        get() = OnlineProviderOrder.fromCode(providerOrderCode)

    val timeoutPreset: NetworkTimeoutPreset
        get() = NetworkTimeoutPreset.fromCode(timeoutPresetCode)
}

data class NetworkAuditRecord(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val word: String = "",
    val accent: String = "US",
    val actionType: String = "", // "自动保底" / "长按查音" / "联网探测" / "缓存命中" / "纯离线跳过"
    val provider: String = "",
    val requestUrl: String = "",
    val httpCode: Int = 0,
    val bytes: Long = 0L,
    val durationMs: Long = 0L,
    val success: Boolean = false,
    val detail: String = ""
)

/**
 * 联网发音自定义配置与实时联网请求审查仓库
 */
object NetworkAudioSettingsRepository {
    private const val PREFS_NAME = "dictation_network_audio_settings"
    private const val KEY_SETTINGS_JSON = "network_audio_settings_json"
    private const val KEY_AUDIT_LOGS_JSON = "network_audit_logs_json"
    private const val MAX_AUDIT_LOGS = 50

    const val DEFAULT_YOUDAO_TEMPLATE = "https://dict.youdao.com/dictvoice?type={accent_youdao}&audio={word}"
    const val DEFAULT_BAIDU_TEMPLATE = "https://fanyi.baidu.com/gettts?lan={accent_lan}&text={word}&spd=3&source=web"

    private val gson = Gson()
    private val lock = Any()
    private var prefs: SharedPreferences? = null

    private val _settingsFlow = MutableStateFlow(NetworkAudioSettings())
    val settingsFlow: StateFlow<NetworkAudioSettings> = _settingsFlow.asStateFlow()

    private val _auditLogsFlow = MutableStateFlow<List<NetworkAuditRecord>>(emptyList())
    val auditLogsFlow: StateFlow<List<NetworkAuditRecord>> = _auditLogsFlow.asStateFlow()

    fun reloadFromDisk(context: Context) {
        synchronized(lock) {
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp

            val settingsJson = sp.getString(KEY_SETTINGS_JSON, null)
            _settingsFlow.value = if (!settingsJson.isNullOrBlank()) {
                runCatching { gson.fromJson(settingsJson, NetworkAudioSettings::class.java) }.getOrNull()
                    ?: NetworkAudioSettings()
            } else {
                NetworkAudioSettings()
            }

            val logsJson = sp.getString(KEY_AUDIT_LOGS_JSON, null)
            _auditLogsFlow.value = if (!logsJson.isNullOrBlank()) {
                runCatching {
                    val type = object : TypeToken<List<NetworkAuditRecord>>() {}.type
                    gson.fromJson<List<NetworkAuditRecord>>(logsJson, type)
                }.getOrNull()?.take(MAX_AUDIT_LOGS) ?: emptyList()
            } else {
                emptyList()
            }
        }
    }

    fun initialize(context: Context) {
        if (prefs != null) return
        synchronized(lock) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp

            val settingsJson = sp.getString(KEY_SETTINGS_JSON, null)
            if (!settingsJson.isNullOrBlank()) {
                runCatching {
                    gson.fromJson(settingsJson, NetworkAudioSettings::class.java)
                }.getOrNull()?.let { loaded ->
                    _settingsFlow.value = loaded
                }
            }

            val logsJson = sp.getString(KEY_AUDIT_LOGS_JSON, null)
            if (!logsJson.isNullOrBlank()) {
                runCatching {
                    val type = object : TypeToken<List<NetworkAuditRecord>>() {}.type
                    gson.fromJson<List<NetworkAuditRecord>>(logsJson, type)
                }.getOrNull()?.let { loadedLogs ->
                    _auditLogsFlow.value = loadedLogs.take(MAX_AUDIT_LOGS)
                }
            }
        }
    }

    fun getSettings(context: Context? = null): NetworkAudioSettings {
        if (prefs == null && context != null) {
            initialize(context)
        }
        return _settingsFlow.value
    }

    fun updateSettings(context: Context, transform: (NetworkAudioSettings) -> NetworkAudioSettings) {
        initialize(context)
        synchronized(lock) {
            val updated = transform(_settingsFlow.value)
            _settingsFlow.value = updated
            prefs?.edit()?.putString(KEY_SETTINGS_JSON, gson.toJson(updated))?.apply()
        }
    }

    fun appendAuditLog(context: Context?, record: NetworkAuditRecord) {
        if (context != null && prefs == null) {
            initialize(context)
        }
        synchronized(lock) {
            val updated = (listOf(record) + _auditLogsFlow.value).take(MAX_AUDIT_LOGS)
            _auditLogsFlow.value = updated
            prefs?.edit()?.putString(KEY_AUDIT_LOGS_JSON, gson.toJson(updated))?.apply()
        }
    }

    fun clearAuditLogs(context: Context) {
        initialize(context)
        synchronized(lock) {
            _auditLogsFlow.value = emptyList()
            prefs?.edit()?.remove(KEY_AUDIT_LOGS_JSON)?.apply()
        }
    }

    fun buildCustomUrl(template: String, encodedWord: String, isUk: Boolean): String? {
        val trimmed = template.trim()
        if (trimmed.isBlank() || (!trimmed.startsWith("http://") && !trimmed.startsWith("https://"))) {
            return null
        }
        val youdaoAccent = if (isUk) "1" else "2"
        val baiduLan = if (isUk) "uk" else "en"
        return if (trimmed.contains("{word}") || trimmed.contains("{accent_youdao}") || trimmed.contains("{accent_lan}")) {
            trimmed
                .replace("{word}", encodedWord)
                .replace("{accent_youdao}", youdaoAccent)
                .replace("{accent_lan}", baiduLan)
        } else {
            "$trimmed$encodedWord"
        }
    }
}
