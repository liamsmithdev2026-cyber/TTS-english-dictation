package com.k2fsa.sherpa.onnx.dictation.model

import android.content.Context
import android.content.SharedPreferences

enum class WordSortOrder {
    BOOK_ORIGINAL,  // 1. 默认排序 (原书顺序)
    ALPHA_ASC,      // 2. A 到 Z 正序
    ALPHA_DESC,     // 3. Z 到 A 倒序
    RANDOM_SHUFFLE; // 4. 随机排序

    companion object {
        // 兼容旧枚举名称
        val DEFAULT: WordSortOrder get() = BOOK_ORIGINAL
        val AZ_ASC: WordSortOrder get() = ALPHA_ASC
        val ZA_DESC: WordSortOrder get() = ALPHA_DESC
        val RANDOM: WordSortOrder get() = RANDOM_SHUFFLE

        fun fromString(name: String?): WordSortOrder {
            return when (name) {
                "BOOK_ORIGINAL", "DEFAULT" -> BOOK_ORIGINAL
                "ALPHA_ASC", "AZ_ASC" -> ALPHA_ASC
                "ALPHA_DESC", "ZA_DESC" -> ALPHA_DESC
                "RANDOM_SHUFFLE", "RANDOM" -> RANDOM_SHUFFLE
                else -> BOOK_ORIGINAL
            }
        }
    }
}

data class WordListFilterState(
    val selectedChapterIds: Set<String> = emptySet(),
    val selectedStudyStatus: Int = -1, // 听写轨: 0 全部/1 未学习/2 复习中/3 错误单词/4 已标熟；阅读轨: 0 全部/1 第二天/2 第三天/3 错误单词/4 已标熟
    val sortOrder: WordSortOrder = WordSortOrder.BOOK_ORIGINAL,
    val lastSelectedWordId: String? = null,
    val lastScrollIndex: Int = 0,
    val lastScrollOffset: Int = 0
)

/**
 * 词书列表筛选与排序状态持久化管理器
 * 以 wordbookId 为维度持久化保存用户筛选的单元、学习状态、排序模式及锚点选中词
 */
object WordListFilterStateStore {
    private const val PREF_NAME = "word_list_filter_prefs"
    private const val KEY_PREFIX_CHAPTERS = "filter_chapters_"
    private const val KEY_PREFIX_STATUS = "filter_status_"
    private const val KEY_PREFIX_SORT = "filter_sort_"
    private const val KEY_PREFIX_ANCHOR = "filter_anchor_"
    private const val KEY_PREFIX_SCROLL_INDEX = "filter_scroll_index_"
    private const val KEY_PREFIX_SCROLL_OFFSET = "filter_scroll_offset_"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    fun saveFilterState(context: Context, wordbookId: String, state: WordListFilterState) {
        if (wordbookId.isBlank()) return
        getPrefs(context).edit()
            .putStringSet(KEY_PREFIX_CHAPTERS + wordbookId, state.selectedChapterIds)
            .putInt(KEY_PREFIX_STATUS + wordbookId, state.selectedStudyStatus)
            .putString(KEY_PREFIX_SORT + wordbookId, state.sortOrder.name)
            .putString(KEY_PREFIX_ANCHOR + wordbookId, state.lastSelectedWordId)
            .putInt(KEY_PREFIX_SCROLL_INDEX + wordbookId, state.lastScrollIndex)
            .putInt(KEY_PREFIX_SCROLL_OFFSET + wordbookId, state.lastScrollOffset)
            .apply()
    }

    fun saveLastSelectedWord(
        context: Context,
        wordbookId: String,
        wordId: String?,
        scrollIndex: Int = 0,
        scrollOffset: Int = 0
    ) {
        if (wordbookId.isBlank()) return
        getPrefs(context).edit()
            .putString(KEY_PREFIX_ANCHOR + wordbookId, wordId)
            .putInt(KEY_PREFIX_SCROLL_INDEX + wordbookId, scrollIndex)
            .putInt(KEY_PREFIX_SCROLL_OFFSET + wordbookId, scrollOffset)
            .apply()
    }

    fun getFilterState(context: Context, wordbookId: String): WordListFilterState {
        if (wordbookId.isBlank()) return WordListFilterState()
        val prefs = getPrefs(context)
        val chapters = prefs.getStringSet(KEY_PREFIX_CHAPTERS + wordbookId, null) ?: emptySet()
        val status = prefs.getInt(KEY_PREFIX_STATUS + wordbookId, -1)
        val sortName = prefs.getString(KEY_PREFIX_SORT + wordbookId, WordSortOrder.BOOK_ORIGINAL.name)
        val sortOrder = WordSortOrder.fromString(sortName)
        val anchorWordId = prefs.getString(KEY_PREFIX_ANCHOR + wordbookId, null)
        val scrollIndex = prefs.getInt(KEY_PREFIX_SCROLL_INDEX + wordbookId, 0)
        val scrollOffset = prefs.getInt(KEY_PREFIX_SCROLL_OFFSET + wordbookId, 0)
        return WordListFilterState(
            selectedChapterIds = chapters,
            selectedStudyStatus = status,
            sortOrder = sortOrder,
            lastSelectedWordId = anchorWordId,
            lastScrollIndex = scrollIndex,
            lastScrollOffset = scrollOffset
        )
    }

    fun clearFilter(context: Context, wordbookId: String) {
        if (wordbookId.isBlank()) return
        getPrefs(context).edit()
            .remove(KEY_PREFIX_CHAPTERS + wordbookId)
            .remove(KEY_PREFIX_STATUS + wordbookId)
            .remove(KEY_PREFIX_ANCHOR + wordbookId)
            .remove(KEY_PREFIX_SCROLL_INDEX + wordbookId)
            .remove(KEY_PREFIX_SCROLL_OFFSET + wordbookId)
            .apply()
    }
}
