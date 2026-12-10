package com.k2fsa.sherpa.onnx.dictation.repository

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 通用设置持久化仓库 (SharedPreferences)
 * 1. 每日自动补充新词数量 (0: 纯复习检验模式, 10: 10词, 20: 20词) - 默认 0
 * 2. 队列状态与偏好
 */
object GeneralSettingsRepository {
    private const val PREFS_NAME = "dictation_general_settings"
    private const val KEY_DAILY_NEW_WORDS_SUPPLEMENT = "daily_new_words_supplement"

    private var sharedPreferences: SharedPreferences? = null

    private val _dailyNewWordsSupplement = MutableStateFlow(0)
    val dailyNewWordsSupplement: StateFlow<Int> = _dailyNewWordsSupplement.asStateFlow()

    @Synchronized
    fun initialize(context: Context) {
        if (sharedPreferences == null) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            sharedPreferences = prefs
            val savedCount = prefs.getInt(KEY_DAILY_NEW_WORDS_SUPPLEMENT, 0)
            _dailyNewWordsSupplement.value = savedCount
        }
    }

    fun getDailyNewWordsSupplement(context: Context): Int {
        initialize(context)
        return _dailyNewWordsSupplement.value
    }

    fun setDailyNewWordsSupplement(context: Context, count: Int) {
        initialize(context)
        val validCount = when (count) {
            10 -> 10
            20 -> 20
            else -> 0
        }
        _dailyNewWordsSupplement.value = validCount
        sharedPreferences?.edit()?.putInt(KEY_DAILY_NEW_WORDS_SUPPLEMENT, validCount)?.apply()
    }
}
