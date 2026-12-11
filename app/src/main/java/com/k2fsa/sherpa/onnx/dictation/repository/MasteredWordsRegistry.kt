package com.k2fsa.sherpa.onnx.dictation.repository

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 全局熟词跨书记忆库 (MasteredWordsRegistry)
 * 持久记录用户在任意词书中已经正式【已标熟 (studyStatus == 3)】的英文词条/短语。
 * 当后续导入新词书、增量追加新单元或同库重现该词时，可免去从头顺序听写，直接推送至【熟词终检】进行 1 遍乱序验收：
 * - 终检通过：直接毕业恢复【已标熟】
 * - 终检出错：移出熟词记忆库，打回在学词书【复习中】重新计算连对次数
 */
object MasteredWordsRegistry {
    private const val PREFS_NAME = "dictation_global_mastered_words"
    private const val KEY_MASTERED_WORDS_SET = "mastered_words_set"
    private const val KEY_INITIAL_SEED_DONE = "initial_wordbooks_seeded_v1"

    fun hasCompletedInitialSeed(context: Context): Boolean {
        initialize(context)
        return prefs?.getBoolean(KEY_INITIAL_SEED_DONE, false) ?: false
    }

    fun markInitialSeedCompleted(context: Context) {
        initialize(context)
        prefs?.edit()?.putBoolean(KEY_INITIAL_SEED_DONE, true)?.apply()
    }

    private val lock = Any()
    private var prefs: SharedPreferences? = null

    private val _masteredWordsFlow = MutableStateFlow<Set<String>>(emptySet())
    val masteredWordsFlow: StateFlow<Set<String>> = _masteredWordsFlow.asStateFlow()

    private fun normalize(word: String): String = word.trim().lowercase()

    fun reloadFromDisk(context: Context) {
        synchronized(lock) {
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            val saved = sp.getStringSet(KEY_MASTERED_WORDS_SET, emptySet()) ?: emptySet()
            _masteredWordsFlow.value = saved.map { normalize(it) }.filter { it.isNotBlank() }.toSet()
        }
    }

    fun initialize(context: Context) {
        if (prefs != null) return
        synchronized(lock) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            val saved = sp.getStringSet(KEY_MASTERED_WORDS_SET, emptySet()) ?: emptySet()
            _masteredWordsFlow.value = saved.map { normalize(it) }.filter { it.isNotBlank() }.toSet()
        }
    }

    fun isMastered(context: Context, word: String): Boolean {
        initialize(context)
        val key = normalize(word)
        return key.isNotBlank() && _masteredWordsFlow.value.contains(key)
    }

    fun markMastered(context: Context, word: String) {
        initialize(context)
        val key = normalize(word)
        if (key.isBlank()) return
        synchronized(lock) {
            if (_masteredWordsFlow.value.contains(key)) return
            val updated = _masteredWordsFlow.value + key
            _masteredWordsFlow.value = updated
            prefs?.edit()?.putStringSet(KEY_MASTERED_WORDS_SET, updated)?.apply()
        }
    }

    fun markMasteredBatch(context: Context, words: Collection<String>) {
        if (words.isEmpty()) return
        initialize(context)
        val normalized = words.map { normalize(it) }.filter { it.isNotBlank() }
        if (normalized.isEmpty()) return
        synchronized(lock) {
            val current = _masteredWordsFlow.value
            val updated = current + normalized
            if (updated.size != current.size) {
                _masteredWordsFlow.value = updated
                prefs?.edit()?.putStringSet(KEY_MASTERED_WORDS_SET, updated)?.apply()
            }
        }
    }

    fun unmarkMastered(context: Context, word: String) {
        initialize(context)
        val key = normalize(word)
        if (key.isBlank()) return
        synchronized(lock) {
            if (!_masteredWordsFlow.value.contains(key)) return
            val updated = _masteredWordsFlow.value - key
            _masteredWordsFlow.value = updated
            prefs?.edit()?.putStringSet(KEY_MASTERED_WORDS_SET, updated)?.apply()
        }
    }

    fun getCount(context: Context): Int {
        initialize(context)
        return _masteredWordsFlow.value.size
    }
}
