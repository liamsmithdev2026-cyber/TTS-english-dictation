package com.k2fsa.sherpa.onnx.dictation.model

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 词书视觉呈现与全局听写配置持久化仓库 (SharedPreferences)
 */
object DisplaySettingsRepository {
    private const val PREFS_NAME = "dictation_display_settings"
    private const val KEY_HIDE_GRADING_RECORDS = "hide_grading_records_in_list"
    private const val KEY_REMEMBER_LAST_WORD_POSITION = "remember_last_word_position"
    private const val KEY_SHOW_MEANING = "pref_word_list_show_meaning"
    private const val KEY_DICTATION_MODE = "global_dictation_mode"
    private const val KEY_CONTENT_FILTER = "global_dictation_content_filter"
    private const val KEY_REPEAT_COUNT = "global_dictation_repeat_count"
    private const val KEY_INTERVAL_SECONDS = "global_dictation_interval_seconds"
    private const val KEY_ADAPTIVE_INTERVAL = "global_dictation_adaptive_interval"
    private const val KEY_AUTO_PLAY_NEXT = "global_dictation_auto_play_next"
    private const val KEY_PHRASE_BROADCAST_MODE = "global_phrase_broadcast_mode"
    private const val KEY_PHRASE_SPEED = "global_phrase_speed"
    private const val KEY_PHRASE_INTERVAL_SECONDS = "global_phrase_interval_seconds"
    private const val KEY_PHRASE_SKELETON_HINT = "global_phrase_skeleton_hint"
    const val KEY_APP_THEME_MODE = "pref_app_theme_mode"
    const val KEY_SHOW_ERROR_STATS_BADGE = "pref_show_error_stats_badge"
    const val KEY_SHOW_CONSECUTIVE_CORRECT = "pref_show_consecutive_correct"
    const val KEY_TARGET_CONSECUTIVE_CORRECT = "pref_target_consecutive_correct"

    private var sharedPreferences: SharedPreferences? = null

    private val _appThemeMode = MutableStateFlow(com.k2fsa.sherpa.onnx.dictation.ui.theme.AppThemeMode.SYSTEM)
    val appThemeMode: StateFlow<com.k2fsa.sherpa.onnx.dictation.ui.theme.AppThemeMode> = _appThemeMode.asStateFlow()

    private val _hideGradingRecords = MutableStateFlow(false)
    val hideGradingRecords: StateFlow<Boolean> = _hideGradingRecords.asStateFlow()

    private val _showErrorStatsBadge = MutableStateFlow(false)
    val showErrorStatsBadge: StateFlow<Boolean> = _showErrorStatsBadge.asStateFlow()

    private val _showConsecutiveCorrect = MutableStateFlow(false)
    val showConsecutiveCorrect: StateFlow<Boolean> = _showConsecutiveCorrect.asStateFlow()

    private val _targetConsecutiveCorrect = MutableStateFlow(3)
    val targetConsecutiveCorrect: StateFlow<Int> = _targetConsecutiveCorrect.asStateFlow()

    private val _rememberLastWordPosition = MutableStateFlow(true)
    val rememberLastWordPosition: StateFlow<Boolean> = _rememberLastWordPosition.asStateFlow()

    private val _isMeaningVisible = MutableStateFlow(true)
    val isMeaningVisible: StateFlow<Boolean> = _isMeaningVisible.asStateFlow()

    private val _dictationConfig = MutableStateFlow(DictationConfig())
    val dictationConfig: StateFlow<DictationConfig> = _dictationConfig.asStateFlow()

    @Synchronized
    fun reloadFromDisk(context: Context) {
        sharedPreferences = null
        initialize(context)
    }

    @Synchronized
    fun initialize(context: Context) {
        if (sharedPreferences == null) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            sharedPreferences = prefs
            val themeCode = prefs.getInt(KEY_APP_THEME_MODE, com.k2fsa.sherpa.onnx.dictation.ui.theme.AppThemeMode.SYSTEM.code)
            _appThemeMode.value = com.k2fsa.sherpa.onnx.dictation.ui.theme.AppThemeMode.fromCode(themeCode)
            _hideGradingRecords.value = prefs.getBoolean(KEY_HIDE_GRADING_RECORDS, false)
            _showErrorStatsBadge.value = prefs.getBoolean(KEY_SHOW_ERROR_STATS_BADGE, false)
            _showConsecutiveCorrect.value = prefs.getBoolean(KEY_SHOW_CONSECUTIVE_CORRECT, false)
            _targetConsecutiveCorrect.value = prefs.getInt(KEY_TARGET_CONSECUTIVE_CORRECT, 3)
            _rememberLastWordPosition.value = prefs.getBoolean(KEY_REMEMBER_LAST_WORD_POSITION, true)
            _isMeaningVisible.value = prefs.getBoolean(KEY_SHOW_MEANING, true)

            _dictationConfig.value = DictationConfig(
                mode = prefs.getInt(KEY_DICTATION_MODE, 0),
                contentFilter = prefs.getInt(KEY_CONTENT_FILTER, 0),
                repeatCount = prefs.getInt(KEY_REPEAT_COUNT, 2),
                intervalSeconds = prefs.getInt(KEY_INTERVAL_SECONDS, 2),
                adaptiveInterval = prefs.getBoolean(KEY_ADAPTIVE_INTERVAL, true),
                autoPlayNext = prefs.getBoolean(KEY_AUTO_PLAY_NEXT, true),
                phraseBroadcastMode = prefs.getInt(KEY_PHRASE_BROADCAST_MODE, 1),
                phraseSpeed = prefs.getFloat(KEY_PHRASE_SPEED, 1.05f),
                phraseIntervalSeconds = prefs.getInt(KEY_PHRASE_INTERVAL_SECONDS, 3),
                phraseSkeletonHint = prefs.getBoolean(KEY_PHRASE_SKELETON_HINT, true)
            )
        }
    }

    @Synchronized
    fun setHideGradingRecords(context: Context, hide: Boolean) {
        initialize(context)
        sharedPreferences?.edit()?.putBoolean(KEY_HIDE_GRADING_RECORDS, hide)?.apply()
        _hideGradingRecords.value = hide
    }

    fun isHideGradingRecords(context: Context): Boolean {
        initialize(context)
        return _hideGradingRecords.value
    }

    @Synchronized
    fun setShowErrorStatsBadge(context: Context, show: Boolean) {
        initialize(context)
        sharedPreferences?.edit()?.putBoolean(KEY_SHOW_ERROR_STATS_BADGE, show)?.apply()
        _showErrorStatsBadge.value = show
    }

    fun isShowErrorStatsBadge(context: Context): Boolean {
        initialize(context)
        return _showErrorStatsBadge.value
    }

    @Synchronized
    fun setShowConsecutiveCorrect(context: Context, show: Boolean) {
        initialize(context)
        sharedPreferences?.edit()?.putBoolean(KEY_SHOW_CONSECUTIVE_CORRECT, show)?.apply()
        _showConsecutiveCorrect.value = show
    }

    fun isShowConsecutiveCorrect(context: Context): Boolean {
        initialize(context)
        return _showConsecutiveCorrect.value
    }

    @Synchronized
    fun setTargetConsecutiveCorrect(context: Context, target: Int) {
        initialize(context)
        sharedPreferences?.edit()?.putInt(KEY_TARGET_CONSECUTIVE_CORRECT, target)?.apply()
        _targetConsecutiveCorrect.value = target
    }

    fun getTargetConsecutiveCorrect(context: Context): Int {
        initialize(context)
        return _targetConsecutiveCorrect.value
    }

    @Synchronized
    fun setRememberLastWordPosition(context: Context, remember: Boolean) {
        initialize(context)
        sharedPreferences?.edit()?.putBoolean(KEY_REMEMBER_LAST_WORD_POSITION, remember)?.apply()
        _rememberLastWordPosition.value = remember
    }

    fun isRememberLastWordPosition(context: Context): Boolean {
        initialize(context)
        return _rememberLastWordPosition.value
    }

    @Synchronized
    fun setMeaningVisible(context: Context, visible: Boolean) {
        initialize(context)
        sharedPreferences?.edit()?.putBoolean(KEY_SHOW_MEANING, visible)?.apply()
        _isMeaningVisible.value = visible
    }

    fun isMeaningVisible(context: Context): Boolean {
        initialize(context)
        return _isMeaningVisible.value
    }

    @Synchronized
    fun setAppThemeMode(context: Context, mode: com.k2fsa.sherpa.onnx.dictation.ui.theme.AppThemeMode) {
        initialize(context)
        sharedPreferences?.edit()?.putInt(KEY_APP_THEME_MODE, mode.code)?.apply()
        _appThemeMode.value = mode
    }

    fun getAppThemeMode(context: Context): com.k2fsa.sherpa.onnx.dictation.ui.theme.AppThemeMode {
        initialize(context)
        return _appThemeMode.value
    }

    @Synchronized
    fun updateDictationConfig(context: Context, newConfig: DictationConfig) {
        initialize(context)
        sharedPreferences?.edit()?.apply {
            putInt(KEY_DICTATION_MODE, newConfig.mode)
            putInt(KEY_CONTENT_FILTER, newConfig.contentFilter)
            putInt(KEY_REPEAT_COUNT, newConfig.repeatCount)
            putInt(KEY_INTERVAL_SECONDS, newConfig.intervalSeconds)
            putBoolean(KEY_ADAPTIVE_INTERVAL, newConfig.adaptiveInterval)
            putBoolean(KEY_AUTO_PLAY_NEXT, newConfig.autoPlayNext)
            putInt(KEY_PHRASE_BROADCAST_MODE, newConfig.phraseBroadcastMode)
            putFloat(KEY_PHRASE_SPEED, newConfig.getEffectivePhraseSpeed())
            putInt(KEY_PHRASE_INTERVAL_SECONDS, newConfig.phraseIntervalSeconds)
            putBoolean(KEY_PHRASE_SKELETON_HINT, newConfig.phraseSkeletonHint)
            apply()
        }
        _dictationConfig.value = newConfig
    }

    fun getDictationConfig(context: Context): DictationConfig {
        initialize(context)
        return _dictationConfig.value
    }

    fun setDictationMode(context: Context, mode: Int) {
        val current = getDictationConfig(context)
        updateDictationConfig(context, current.copy(mode = mode))
    }

    fun setContentFilter(context: Context, filter: Int) {
        val current = getDictationConfig(context)
        updateDictationConfig(context, current.copy(contentFilter = filter))
    }

    fun setRepeatCount(context: Context, count: Int) {
        val current = getDictationConfig(context)
        updateDictationConfig(context, current.copy(repeatCount = count))
    }

    fun setIntervalSeconds(context: Context, seconds: Int) {
        val current = getDictationConfig(context)
        updateDictationConfig(context, current.copy(intervalSeconds = seconds))
    }

    fun setAdaptiveInterval(context: Context, adaptive: Boolean) {
        val current = getDictationConfig(context)
        updateDictationConfig(context, current.copy(adaptiveInterval = adaptive))
    }

    fun setAutoPlayNext(context: Context, auto: Boolean) {
        val current = getDictationConfig(context)
        updateDictationConfig(context, current.copy(autoPlayNext = auto))
    }
}
