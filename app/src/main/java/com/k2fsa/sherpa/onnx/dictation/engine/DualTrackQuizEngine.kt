package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import com.google.gson.Gson
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

data class QuizChoice(
    val text: String,
    val isCorrect: Boolean,
    val isNoneOption: Boolean = false,
    val wordItem: WordItem? = null,
    val posHint: String = ""
)

data class DualTrackQuestion(
    val stage: Int, // 1 = 英选汉5选1, 2 = 乱序形近词汉选英4选1, 3 = 阅读限时终检5选1
    val target: WordItem,
    val promptText: String,
    val isInflected: Boolean = false,
    val choices: List<QuizChoice>,
    val isRareMeaningTest: Boolean = false,
    val testedMeaningText: String = "",
    val isNoneTrap: Boolean = false,
    val showPosHint: Boolean = false, // 仅当小词库被迫出现同义异词性干扰项时置为 true，平时保持 false 不泄密
    val targetPosHint: String = "" // 如 "v." / "n."，仅在 showPosHint == true 时由 UI 展示
)

enum class SpellDiffType {
    MATCH,
    MISSING,
    EXTRA
}

data class SpellDiffSegment(
    val text: String,
    val type: SpellDiffType
)

/**
 * 阅读代刷中途退出断点快照（按词书维度持久化，支持随时续刷）
 */
data class ReadingProxyCheckpoint(
    val wordbookId: String,
    val titleBase: String,
    val stage: Int, // 1 = 英译汉, 2 = 汉译英
    val remainingWordIds: List<String>,
    val totalBatchCount: Int,
    val completedInBatch: Int,
    val passedBatchIds: List<String> = emptyList(),
    val failedBatchIds: List<String> = emptyList(),
    val nextBatchesWordIds: List<String> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * 单轮刷题 Session 的干扰项冷却与频次追踪器：
 * - 最近 3 题出现过的干扰词优先硬跳过（防连续撞脸）；
 * - 本轮每多当过 1 次干扰项打分扣 -25.0 分（强制轮换）。
 */
class DistractorSessionTracker(
    private val hardSkipWindow: Int = 3
) {
    private val usedCounts = HashMap<String, Int>()
    private val recentQuestions = ArrayDeque<Set<String>>()

    fun getUsedCount(wordLower: String): Int = usedCounts[wordLower] ?: 0

    fun isInHardSkipWindow(wordLower: String): Boolean = recentQuestions.any { wordLower in it }

    fun recordQuestionDistractors(distractorWords: Collection<String>) {
        val cleanSet = distractorWords
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .toSet()
        if (cleanSet.isEmpty()) return
        for (w in cleanSet) {
            usedCounts[w] = (usedCounts[w] ?: 0) + 1
        }
        recentQuestions.addLast(cleanSet)
        while (recentQuestions.size > hardSkipWindow) {
            recentQuestions.removeFirst()
        }
    }

    fun reset() {
        usedCounts.clear()
        recentQuestions.clear()
    }
}

/**
 * 预解析干扰项轻量索引（后台 Dispatchers.Default 一次性构建）：
 * 出题热路径直接比对内存 Set<String>/Set<Char>，0 次 DatabasePosNormalizer、0 次 Regex 编译。
 */
data class PreparedDistractorEntry(
    val item: WordItem,
    val wordLower: String,
    val isPhrase: Boolean,
    val compactDisp: String,
    val fullQuiz: String,
    val rawCleanForCjk: String,
    val posBucket: String,
    val primaryPosTag: String,
    val coreSenses: Set<String>,
    val cjkChars: Set<Char>,
    val phraseSkeleton: String = "",
    val phraseCoreNoCopula: String = "",
    val phraseTokens: List<String> = emptyList(),
    val hasPlaceholderTail: Boolean = false
)

/**
 * 配额制三级水池封装：
 * - primaryBookWords：第 1 池（当前词书）
 * - crossBookWords：第 2 池（其他已导入词书 + 历史已学词）
 * - enableDbTier3：是否允许在池量 < 150 或缺强形近词/配额时走 DB 高频大纲子集补刀
 * - prepared*：可选的后台预解析缓存，避免主线程/出题热路径重复解析几千词
 */
data class QuizDistractorPools(
    val primaryBookWords: List<WordItem>,
    val crossBookWords: List<WordItem> = emptyList(),
    val enableDbTier3: Boolean = true,
    val preparedPrimary: List<PreparedDistractorEntry>? = null,
    val preparedCross: List<PreparedDistractorEntry>? = null,
    val preparedCrossByPos: Map<String, List<PreparedDistractorEntry>>? = null
)

/**
 * 整组防蒙三关 + 双轨标熟 + 智能干扰与拼写Diff离线引擎 (DualTrackQuizEngine)
 * - 同词性锁死（堵死看词性秒杀）
 * - 形近词释义借刀杀人 & 3层梯度形近干扰（历史混淆对回炉 / 同词族派生词 / 同前缀+近长度+编辑距离）
 * - 雅思熟词僻义（分号拆分，Day 2/3 终检优先考后半段僻义）
 * - 短语独立干扰池（绝不混入单词，优先同核心词搭配）
 * - 25% 动态控频「以上都不对」且绝不连续两题触发
 * - 美英拼写智能宽容 + LCS逐字母红绿Diff + 3阶不泄底提示
 */
object DualTrackQuizEngine {

    const val TRACK_READ = "READ"
    const val TRACK_WRITE = "WRITE"

    private const val PREFS_NAME = "dual_track_prefs"
    private const val KEY_TIMER_SECONDS = "reading_final_timer_seconds"
    private const val KEY_USE_INFLECTION = "reading_final_use_inflection"
    private const val KEY_DOWNGRADE_ON_FAIL = "reading_final_downgrade_on_fail"
    private const val KEY_DAILY_FINAL_PREFIX = "reading_daily_final_done_"
    private const val KEY_PROXY_BATCH_SIZE = "reading_proxy_batch_size"
    private const val KEY_AUTO_ADVANCE_DELAY_MS = "reading_auto_advance_delay_ms"
    private const val KEY_AUTO_SPEAK_ENABLED = "reading_auto_speak_enabled"
    private const val KEY_NONE_TRAP_PERCENT = "reading_none_trap_percent"
    private const val KEY_PROXY_CHECKPOINT_PREFIX = "reading_proxy_checkpoint_"
    private const val KEY_READ_CHECKPOINT_PREFIX = "reading_track_checkpoint_"
    private const val KEY_FINAL_CHECKPOINT_PREFIX = "final_check_cp_"
    private val checkpointGson = Gson()

    private const val NONE_OPTION_TEXT = "以上都不对（不在这 4 个选项中）"

    private val DERIV_SUFFIX = Regex("(tion|sion|ment|tive|able|ible|ance|ence|ally|edly|ingly|al|acy)$")
    private val LEADING_POS_REGEX = Regex("""^(phr\.|adj\.|adv\.|vt\.|vi\.|prep\.|conj\.|pron\.|num\.|art\.|int\.|aux\.|v\.|n\.|a\.|ad\.)\s*""", RegexOption.IGNORE_CASE)
    private val WORD_FAMILY_SUFFIXES = listOf(
        "isation", "ization", "fulness", "lessness", "ability", "ibility",
        "atively", "edly", "ingly", "ation", "ition", "ment", "ness", "able",
        "ible", "ance", "ence", "ally", "sive", "tive", "ship", "hood",
        "ward", "wise", "like", "less", "ous", "ive", "ise", "ize",
        "ity", "ing", "acy", "ary", "ory", "ful", "ent", "ant",
        "ist", "ism", "ion", "es", "ed", "er", "or", "al", "ly", "ic", "y", "s", "e"
    )
    private val PHRASE_STOP_WORDS = setOf(
        "a", "an", "the", "to", "of", "in", "on", "at", "by", "for", "with",
        "from", "as", "be", "is", "are", "was", "were", "it", "its",
        "one", "one's", "ones", "sb", "sb.", "sth", "sth.", "up", "out", "off", "over", "into", "about"
    )

    private val CURATED_PHRASE_FALLBACKS = listOf(
        "be concerned with" to "phr. 与……有关，专注于",
        "in terms of" to "phr. 就……而言，在……方面",
        "make order out of chaos" to "phr. 化混乱为秩序，拨乱反正",
        "on a commercial basis" to "phr. 按商业规律，在商业基础上",
        "take into account" to "phr. 考虑到，顾及",
        "give rise to" to "phr. 引起，导致",
        "in accordance with" to "phr. 依照，与……一致"
    )

    private val CURATED_WORD_FALLBACKS = listOf(
        "allocate" to "v. 分配，划拨",
        "arbitrary" to "adj. 任意的，武断的",
        "authentic" to "adj. 真实的，正宗的",
        "coherent" to "adj. 连贯的，条理清晰的",
        "deliberate" to "adj. 故意的，审慎的",
        "elaborate" to "adj. 精巧的，详尽的"
    )

    private val CURATED_US_UK_EXACT = mapOf(
        "acknowledgement" to "acknowledgment",
        "judgement" to "judgment",
        "travelling" to "traveling",
        "travelled" to "traveled",
        "traveller" to "traveler",
        "cancelled" to "canceled",
        "cancelling" to "canceling",
        "counselled" to "counseled",
        "counselling" to "counseling",
        "labelled" to "labeled",
        "labelling" to "labeling",
        "modelled" to "modeled",
        "modelling" to "modeling",
        "programme" to "program",
        "programmes" to "programs",
        "grey" to "gray",
        "fulfil" to "fulfill",
        "fulfilment" to "fulfillment",
        "enrol" to "enroll",
        "enrolment" to "enrollment",
        "skilful" to "skillful",
        "practise" to "practice",
        "defence" to "defense",
        "offence" to "offense",
        "pretence" to "pretense",
        "licence" to "license",
        "cheque" to "check",
        "tyre" to "tire",
        "catalogue" to "catalog",
        "dialogue" to "dialog",
        "analogue" to "analog",
        "marvellous" to "marvelous",
        "ageing" to "aging",
        "storey" to "story",
        "jewellery" to "jewelry",
        "pyjamas" to "pajamas",
        "aluminium" to "aluminum",
        "sceptical" to "skeptical",
        "manoeuvre" to "maneuver",
        "plough" to "plow"
    )

    private val CURATED_INFLECTIONS: Map<String, List<String>> = mapOf(
        "accumulate" to listOf("accumulating", "accumulated"),
        "administer" to listOf("administered", "administering"),
        "acquaint" to listOf("acquainted"),
        "admit" to listOf("admitted", "admitting"),
        "advance" to listOf("advancing", "advanced"),
        "advertise" to listOf("advertised", "advertising"),
        "advise" to listOf("advised", "advising"),
        "advocate" to listOf("advocated", "advocating"),
        "affect" to listOf("affected", "affecting"),
        "afford" to listOf("afforded"),
        "accord" to listOf("accorded", "according"),
        "accidental" to listOf("accidentally"),
        "accessible" to listOf("accessibility"),
        "accountable" to listOf("accountability"),
        "compile" to listOf("compiled", "compiling"),
        "appropriate" to listOf("appropriately"),
        "acknowledge" to listOf("acknowledged", "acknowledging"),
        "acquire" to listOf("acquired", "acquiring"),
        "accelerate" to listOf("accelerated", "accelerating"),
        "accomplish" to listOf("accomplished", "accomplishing")
    )

    fun getTimerSeconds(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getInt(KEY_TIMER_SECONDS, 5)
        return if (raw in listOf(0, 4, 5, 6, 8)) raw else 5
    }

    fun setTimerSeconds(context: Context, seconds: Int) {
        val safe = if (seconds in listOf(0, 4, 5, 6, 8)) seconds else 5
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_TIMER_SECONDS, safe).apply()
    }

    fun isInflectionEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_USE_INFLECTION, false)
    }

    fun setInflectionEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_USE_INFLECTION, enabled).apply()
    }

    fun isDowngradeOnFail(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_DOWNGRADE_ON_FAIL, false)
    }

    fun setDowngradeOnFail(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_DOWNGRADE_ON_FAIL, enabled).apply()
    }

    /**
     * 阅读代刷每组词数（默认 20；0 表示全部不分组；范围 0 或 1..500）
     */
    fun getProxyBatchSize(context: Context): Int {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_PROXY_BATCH_SIZE, 20)
        return if (raw <= 0) 0 else raw.coerceIn(1, 500)
    }

    fun setProxyBatchSize(context: Context, size: Int) {
        val safe = if (size <= 0) 0 else size.coerceIn(1, 500)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_PROXY_BATCH_SIZE, safe).apply()
    }

    /**
     * 答对后自动跳转延迟毫秒（0 = 关闭自动跳转，默认 650ms）
     */
    fun getAutoAdvanceDelayMs(context: Context): Long {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_AUTO_ADVANCE_DELAY_MS, 650L)
        return when {
            raw <= 0L -> 0L
            raw in listOf(350L, 650L, 1200L) -> raw
            else -> raw.coerceIn(250L, 2500L)
        }
    }

    fun setAutoAdvanceDelayMs(context: Context, delayMs: Long) {
        val safe = if (delayMs <= 0L) 0L else delayMs.coerceIn(250L, 2500L)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putLong(KEY_AUTO_ADVANCE_DELAY_MS, safe).apply()
    }

    /**
     * 切题自动发音与预缓冲开关（默认开启）
     */
    fun isAutoSpeakEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_SPEAK_ENABLED, true)
    }

    fun setAutoSpeakEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO_SPEAK_ENABLED, enabled).apply()
    }

    /**
     * 英译汉/终检「以上都不对」防蒙陷阱概率百分比（默认 25%，支持 0/15/25/35）
     */
    fun getNoneTrapPercent(context: Context): Int {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_NONE_TRAP_PERCENT, 25)
        return if (raw in listOf(0, 15, 25, 35)) raw else raw.coerceIn(0, 50)
    }

    fun setNoneTrapPercent(context: Context, percent: Int) {
        val safe = percent.coerceIn(0, 50)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_NONE_TRAP_PERCENT, safe).apply()
    }

    fun saveProxyCheckpoint(context: Context, checkpoint: ReadingProxyCheckpoint) {
        if (checkpoint.wordbookId.isBlank()) return
        if (checkpoint.remainingWordIds.isEmpty() &&
            checkpoint.passedBatchIds.isEmpty() &&
            checkpoint.nextBatchesWordIds.isEmpty()
        ) {
            clearProxyCheckpoint(context, checkpoint.wordbookId)
            return
        }
        val key = "${KEY_PROXY_CHECKPOINT_PREFIX}${checkpoint.wordbookId.trim()}"
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key, checkpointGson.toJson(checkpoint))
            .apply()
    }

    @Suppress("USELESS_ELVIS")
    private fun sanitizeCheckpoint(cp: ReadingProxyCheckpoint): ReadingProxyCheckpoint {
        return cp.copy(
            remainingWordIds = cp.remainingWordIds ?: emptyList(),
            passedBatchIds = cp.passedBatchIds ?: emptyList(),
            failedBatchIds = cp.failedBatchIds ?: emptyList(),
            nextBatchesWordIds = cp.nextBatchesWordIds ?: emptyList()
        )
    }

    fun getProxyCheckpoint(context: Context, wordbookId: String): ReadingProxyCheckpoint? {
        if (wordbookId.isBlank()) return null
        val key = "${KEY_PROXY_CHECKPOINT_PREFIX}${wordbookId.trim()}"
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(key, null) ?: return null
        return try {
            val parsed = checkpointGson.fromJson(raw, ReadingProxyCheckpoint::class.java)?.let { sanitizeCheckpoint(it) }
            if (parsed == null || (
                    parsed.remainingWordIds.isEmpty() &&
                        parsed.passedBatchIds.isEmpty() &&
                        parsed.nextBatchesWordIds.isEmpty()
                    )
            ) {
                null
            } else {
                parsed
            }
        } catch (_: Exception) {
            null
        }
    }

    fun clearProxyCheckpoint(context: Context, wordbookId: String) {
        if (wordbookId.isBlank()) return
        val key = "${KEY_PROXY_CHECKPOINT_PREFIX}${wordbookId.trim()}"
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(key)
            .apply()
    }

    fun saveReadingCheckpoint(context: Context, checkpoint: ReadingProxyCheckpoint) {
        if (checkpoint.wordbookId.isBlank()) return
        if (checkpoint.remainingWordIds.isEmpty() &&
            checkpoint.passedBatchIds.isEmpty() &&
            checkpoint.nextBatchesWordIds.isEmpty()
        ) {
            clearReadingCheckpoint(context, checkpoint.wordbookId)
            return
        }
        val key = "${KEY_READ_CHECKPOINT_PREFIX}${checkpoint.wordbookId.trim()}"
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key, checkpointGson.toJson(checkpoint))
            .apply()
    }

    fun getReadingCheckpoint(context: Context, wordbookId: String): ReadingProxyCheckpoint? {
        if (wordbookId.isBlank()) return null
        val key = "${KEY_READ_CHECKPOINT_PREFIX}${wordbookId.trim()}"
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(key, null) ?: return null
        return try {
            val parsed = checkpointGson.fromJson(raw, ReadingProxyCheckpoint::class.java)?.let { sanitizeCheckpoint(it) }
            if (parsed == null || (
                    parsed.remainingWordIds.isEmpty() &&
                        parsed.passedBatchIds.isEmpty() &&
                        parsed.nextBatchesWordIds.isEmpty()
                    )
            ) {
                null
            } else {
                parsed
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 汇总 Stage 1 整组通关并可进入 Stage 2（汉译英）的词条列表：
     * 以整组累计 passedBatchIds（扣除 failedBatchIds）为唯一真源，
     * 避免中途退出续刷（如 30 词先刷 22 词退出，再续刷剩余 8 词）时只过滤当前续刷 queue
     * 而丢掉退出前已通过的 22 词、导致 Stage 2 仅剩 8 词且余下 22 词被迫滞后单独再刷。
     */
    fun resolveStage2HandoffWords(
        passedBatchIds: Collection<String>,
        failedBatchIds: Set<String>,
        initialPassedWords: List<WordItem> = emptyList(),
        sessionQueue: List<WordItem> = emptyList(),
        latestSnapshot: List<WordItem> = emptyList(),
        fallbackPool: List<WordItem> = emptyList()
    ): List<WordItem> {
        val cleanPassedIds = LinkedHashSet<String>()
        for (id in passedBatchIds) {
            if (id.isNotBlank() && id !in failedBatchIds) {
                cleanPassedIds.add(id)
            }
        }
        if (cleanPassedIds.isEmpty()) return emptyList()

        val snapshotById = latestSnapshot.associateBy { it.id }
        val snapshotByWordAndTrack = LinkedHashMap<Pair<String, String>, WordItem>()
        for (item in latestSnapshot) {
            val wordKey = item.word.trim().lowercase(Locale.US)
            if (wordKey.isBlank()) continue
            val trackKey = wordKey to effectiveTrack(item)
            val prev = snapshotByWordAndTrack[trackKey]
            if (prev == null || (prev.studyStatus == 3 && item.studyStatus != 3)) {
                snapshotByWordAndTrack[trackKey] = item
            }
        }
        val initialById = initialPassedWords.associateBy { it.id }
        val queueById = sessionQueue.associateBy { it.id }
        val fallbackById = fallbackPool.associateBy { it.id }

        val result = ArrayList<WordItem>(cleanPassedIds.size)
        val seenIds = HashSet<String>(cleanPassedIds.size)
        for (id in cleanPassedIds) {
            if (!seenIds.add(id)) continue
            val base = initialById[id]
                ?: queueById[id]
                ?: snapshotById[id]
                ?: fallbackById[id]
                ?: continue
            val baseTrack = effectiveTrack(base)
            val byIdMatch = snapshotById[base.id]?.takeIf { effectiveTrack(it) == baseTrack }
            val byWordMatch = snapshotByWordAndTrack[base.word.trim().lowercase(Locale.US) to baseTrack]
                ?.takeIf { candidate -> base.studyStatus == 3 || candidate.studyStatus != 3 }
            val latest = when {
                byIdMatch != null -> byIdMatch
                byWordMatch != null -> byWordMatch.copy(id = base.id)
                else -> base
            }
            result.add(latest)
        }
        return result
    }

    /**
     * 跨词书 / 跨单元熟词继承分流（严格按目标词条所属轨道分流，杜绝 R/W 轨串台）：
     * - 目标词属于 W 听写轨：无论此前是在 R 阅读终检还是 W 熟词终检标熟，均推入 W 轨【熟词终检】做 1 遍听写验收
     *   （绝不跳过听写直接标熟，也绝不塞入 R 阅读终检）。
     * - 目标词属于 R 阅读轨：推入 R 轨【阅读终检 · 第三天毕业关】做 1 遍认读验收
     *   （绝不污染 W 轨 isInFinalCheck / isInheritedMasteryCheck 标记）。
     */
    fun applyInheritedMasteryForTrack(
        item: WordItem,
        targetStreak: Int,
        inheritedLastStudiedTime: Long = 0L,
        inheritedSeqStreak: Int = 0
    ): WordItem {
        val safeTarget = targetStreak.coerceAtLeast(2)
        return if (effectiveTrack(item) == TRACK_READ) {
            item.copy(
                studyStatus = 1,
                isInFinalCheck = false,
                isInheritedMasteryCheck = false,
                stage1Done = true,
                stage2Done = true,
                finalStreak = 1,
                unlockAt = 0L,
                wProxyStage1Done = false,
                lastStudiedTime = maxOf(item.lastStudiedTime, inheritedLastStudiedTime)
            )
        } else {
            item.copy(
                studyStatus = 2,
                isInFinalCheck = true,
                isInheritedMasteryCheck = true,
                seqCorrectStreak = maxOf(safeTarget, inheritedSeqStreak, item.seqCorrectStreak),
                consecutiveCorrectCount = 0,
                stage1Done = false,
                stage2Done = false,
                finalStreak = 0,
                unlockAt = 0L,
                wProxyStage1Done = false,
                lastStudiedTime = maxOf(item.lastStudiedTime, inheritedLastStudiedTime)
            )
        }
    }

    fun clearReadingCheckpoint(context: Context, wordbookId: String) {
        if (wordbookId.isBlank()) return
        val key = "${KEY_READ_CHECKPOINT_PREFIX}${wordbookId.trim()}"
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(key)
            .apply()
    }

    fun saveFinalCheckCheckpoint(
        context: Context,
        wordbookId: String,
        scopeKey: String,
        checkpoint: ReadingProxyCheckpoint
    ) {
        if (wordbookId.isBlank() || scopeKey.isBlank()) return
        if (checkpoint.remainingWordIds.isEmpty() &&
            checkpoint.passedBatchIds.isEmpty() &&
            checkpoint.nextBatchesWordIds.isEmpty()
        ) {
            clearFinalCheckCheckpoint(context, wordbookId, scopeKey)
            return
        }
        val key = "${KEY_FINAL_CHECKPOINT_PREFIX}${wordbookId.trim()}_${scopeKey.trim()}"
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key, checkpointGson.toJson(checkpoint))
            .apply()
    }

    fun getFinalCheckCheckpoint(
        context: Context,
        wordbookId: String,
        scopeKey: String
    ): ReadingProxyCheckpoint? {
        if (wordbookId.isBlank() || scopeKey.isBlank()) return null
        val key = "${KEY_FINAL_CHECKPOINT_PREFIX}${wordbookId.trim()}_${scopeKey.trim()}"
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(key, null) ?: return null
        return try {
            val parsed = checkpointGson.fromJson(raw, ReadingProxyCheckpoint::class.java)?.let { sanitizeCheckpoint(it) }
            if (parsed == null || (
                    parsed.remainingWordIds.isEmpty() &&
                        parsed.passedBatchIds.isEmpty() &&
                        parsed.nextBatchesWordIds.isEmpty()
                    )
            ) {
                null
            } else {
                parsed
            }
        } catch (_: Exception) {
            null
        }
    }

    fun clearFinalCheckCheckpoint(context: Context, wordbookId: String, scopeKey: String) {
        if (wordbookId.isBlank() || scopeKey.isBlank()) return
        val key = "${KEY_FINAL_CHECKPOINT_PREFIX}${wordbookId.trim()}_${scopeKey.trim()}"
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(key)
            .apply()
    }

    fun todayDateKey(nowMs: Long = System.currentTimeMillis()): String {
        val shifted = (nowMs - 4L * 3600L * 1000L).coerceAtLeast(0L)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(shifted))
    }

    fun getTodayFinalCompletedIds(
        context: Context,
        wordbookId: String,
        dateKey: String = todayDateKey()
    ): Set<String> {
        if (wordbookId.isBlank()) return emptySet()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet("${KEY_DAILY_FINAL_PREFIX}${wordbookId}_$dateKey", emptySet())
            ?.toSet()
            ?: emptySet()
    }

    fun recordTodayFinalCompleted(
        context: Context,
        wordbookId: String,
        wordId: String,
        dateKey: String = todayDateKey()
    ): Set<String> {
        if (wordbookId.isBlank() || wordId.isBlank()) return emptySet()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = "${KEY_DAILY_FINAL_PREFIX}${wordbookId}_$dateKey"
        val next = (prefs.getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf()).apply {
            add(wordId)
        }
        prefs.edit().putStringSet(key, next).apply()
        return next
    }

    fun classifyTrackOffline(word: String): String {
        val clean = word.trim()
        if (clean.isEmpty() || clean.contains(" ")) return TRACK_WRITE
        val lower = clean.lowercase(Locale.US)
        val isRead = clean.length >= 10 || (clean.length >= 9 && DERIV_SUFFIX.containsMatchIn(lower))
        return if (isRead) TRACK_READ else TRACK_WRITE
    }

    fun effectiveTrack(item: WordItem): String {
        return if (item.trackType.equals(TRACK_READ, ignoreCase = true)) TRACK_READ else TRACK_WRITE
    }

    /**
     * 每日凌晨 4:00 重置点（08:00/22:00 学的次日 04:00 解锁；凌晨 01:00 熬夜学的当日 04:00 解锁）
     */
    fun next4AmResetMillis(nowMs: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 4)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMs) {
                add(Calendar.DAY_OF_MONTH, 1)
            }
        }
        return cal.timeInMillis
    }

    /**
     * 兼容历史用「严格 24 小时」锁定的存量词：取原 unlockAt 与当日/次日凌晨 4:00 重置点中的更早者
     */
    fun effectiveUnlockAt(item: WordItem): Long {
        val raw = item.unlockAt
        if (raw <= 0L) return 0L
        val anchorStudied = if (item.lastStudiedTime in 1L until raw) {
            item.lastStudiedTime
        } else {
            (raw - 24L * 3600L * 1000L).coerceAtLeast(1L)
        }
        return minOf(raw, next4AmResetMillis(anchorStudied))
    }

    fun lock24HoursMillis(nowMs: Long = System.currentTimeMillis()): Long {
        return next4AmResetMillis(nowMs)
    }

    fun formatRemainingUnlock(unlockAt: Long, nowMs: Long = System.currentTimeMillis()): String {
        val diff = (unlockAt - nowMs).coerceAtLeast(0L)
        val totalMinutes = (diff / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return when {
            hours > 0L && mins > 0L -> "${hours}h ${mins}m 后解锁"
            hours > 0L -> "${hours}h 后解锁"
            else -> "${mins}m 后解锁"
        }
    }

    fun nextMidnightMillis(nowMs: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun levenshtein(a: String, b: String): Int {
        val s = a.lowercase(Locale.US)
        val t = b.lowercase(Locale.US)
        val m = s.length
        val n = t.length
        if (m == 0) return n
        if (n == 0) return m
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            val sc = s[i - 1]
            for (j in 1..n) {
                val cost = if (sc == t[j - 1]) 0 else 1
                curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }

    /**
     * 共同前缀长度 + 归一化 Levenshtein 编辑距离
     */
    fun similarityScore(target: String, candidate: String): Double {
        val dist = levenshtein(target, candidate)
        val maxLen = maxOf(target.length, candidate.length).coerceAtLeast(1)
        val normSim = 1.0 - dist.toDouble() / maxLen
        var prefix = 0
        while (prefix < target.length && prefix < candidate.length &&
            target[prefix].equals(candidate[prefix], ignoreCase = true)
        ) {
            prefix++
        }
        return normSim * 70.0 + minOf(prefix, 5) * 6.0
    }

    /**
     * 词性归一提取：用于第 1 关和阅读终检的同词性锁死出题
     */
    fun extractPosBucket(posOrMeaning: String, word: String = ""): String {
        if (word.trim().contains(" ")) return "phr"
        val lower = posOrMeaning.trim().lowercase(Locale.US)
        return when {
            lower.contains("phr") -> "phr"
            Regex("""\badv\.|\bad\.""").containsMatchIn(lower) -> "adv"
            Regex("""\badj\.|\ba\.""").containsMatchIn(lower) -> "adj"
            Regex("""\bvt\.|\bvi\.|\bv\.""").containsMatchIn(lower) -> "v"
            Regex("""\bn\.""").containsMatchIn(lower) -> "n"
            Regex("""\bprep\.""").containsMatchIn(lower) -> "prep"
            Regex("""\bconj\.""").containsMatchIn(lower) -> "conj"
            Regex("""\bpron\.""").containsMatchIn(lower) -> "pron"
            else -> ""
        }
    }

    /**
     * 拆分分号多义词（如 "adj. 恰当的，合适的；v. 拨款，挪用"）
     */
    fun splitPolysemyMeanings(rawMeaning: String): List<String> {
        return rawMeaning.split(Regex("[；;]"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }

    private fun extractWordStem(rawLower: String): String {
        var s = rawLower.trim()
        for (suf in WORD_FAMILY_SUFFIXES) {
            if (s.length - suf.length >= 4 && s.endsWith(suf)) {
                s = s.dropLast(suf.length)
                break
            }
        }
        return s
    }

    /**
     * 判断两词是否同词族派生词（advice/advise/advisable、administer/administration）
     */
    fun isSameWordFamily(wordA: String, wordB: String): Boolean {
        val a = wordA.trim().lowercase(Locale.US)
        val b = wordB.trim().lowercase(Locale.US)
        if (a.isEmpty() || b.isEmpty() || a == b || a.contains(" ") || b.contains(" ")) return false

        val stemA = extractWordStem(a)
        val stemB = extractWordStem(b)
        if (stemA.length >= 4 && (stemA == stemB || stemA.startsWith(stemB) || stemB.startsWith(stemA))) {
            return true
        }
        var prefix = 0
        while (prefix < a.length && prefix < b.length && a[prefix] == b[prefix]) {
            prefix++
        }
        val minLen = minOf(a.length, b.length)
        return prefix >= 5 && prefix.toDouble() / minLen.coerceAtLeast(1) >= 0.65
    }

    private fun extractPhraseContentWords(phrase: String): Set<String> {
        return phrase.lowercase(Locale.US)
            .split(Regex("""[\s\-/']+"""))
            .map { it.trim() }
            .filter { it.length >= 2 && it !in PHRASE_STOP_WORDS }
            .map { extractWordStem(it).ifBlank { it } }
            .toSet()
    }

    private fun scorePhrasePair(targetLower: String, candLower: String, confusedWords: Set<String>): Double {
        val targetCores = extractPhraseContentWords(targetLower)
        val candCores = extractPhraseContentWords(candLower)
        val sharedCoreCount = targetCores.intersect(candCores).size
        val targetWordCount = targetLower.split(Regex("\\s+")).size
        val candWordCount = candLower.split(Regex("\\s+")).size
        val countPenalty = abs(targetWordCount - candWordCount) * 4.0
        val confBonus = if (candLower in confusedWords) 50.0 else 0.0
        return confBonus + (sharedCoreCount * 42.0) - countPenalty + similarityScore(targetLower, candLower)
    }

    private fun resolveWordMeaningParts(item: WordItem): Pair<String, String> {
        val norm = DatabasePosNormalizer.normalizeWordItem(item, dbLookupFallback = false)
        val pos = norm.pos.ifBlank { item.pos.ifBlank { item.partOfSpeech } }.trim()
        val m = norm.meaning.ifBlank { item.meaning }.trim()
        return pos to m
    }

    fun formatDisplayMeaning(item: WordItem): String {
        val (pos, m) = resolveWordMeaningParts(item)
        return when {
            pos.isNotBlank() && m.isNotBlank() -> "$pos $m"
            m.isNotBlank() -> m
            else -> item.word
        }
    }

    private const val POS_TOKEN = "(?:phr|adj|adv|vt|vi|prep|conj|pron|num|art|interj|int|aux|abbr|v|n|a|ad)\\."
    private val POS_ANYWHERE_REGEX = Regex(
        "(?<![A-Za-z])$POS_TOKEN(?:\\s*[/&,]\\s*$POS_TOKEN)*\\s*",
        RegexOption.IGNORE_CASE
    )
    private val SPLIT_SEMICOLON_REGEX = Regex("[；;]")
    private val SPLIT_COMMA_REGEX = Regex("[，,]")
    private val SPLIT_COMPACT_SENSE_REGEX = Regex("[；;，,、]")
    private val WHITESPACE_COLLAPSE_REGEX = Regex("\\s+")
    private val PHRASE_PAREN_REGEX = Regex("""\([^)]*\)|（[^）]*）""")
    private val PHRASE_PUNCT_REGEX = Regex("""[.,;!?~…]+""")
    private val PHRASE_PLACEHOLDER_TOKENS = setOf(
        "sb", "sth", "somebody", "something", "someone", "anyone", "anybody",
        "oneself", "one's", "ones", "his", "her", "your", "my", "their", "its", "one"
    )
    private val PHRASE_PREP_OR_TO = setOf(
        "to", "from", "of", "in", "on", "at", "by", "for", "with", "about", "without", "into", "over", "after", "upon"
    )
    private val PHRASE_LEADING_LIGHT_VERBS = setOf("be", "is", "am", "are", "get", "become", "feel")
    private val PHRASE_TRIVIAL_TAIL_TOKENS = setOf("be", "do", "doing", "done", "to", "a", "an", "the")
    private val PHRASE_PLACEHOLDER_TAIL_REGEX = Regex(
        """\b(?:do|doing|done)\s+(?:sth|something|sb|somebody)\b|\b(?:sb|sth|somebody|something|oneself|one's)\b""",
        RegexOption.IGNORE_CASE
    )

    /**
     * 短语骨架归一化：
     * - 去除括号补充说明、省略号与尾部标点；
     * - 剔除 sb./sth./one's 等语法占位词，以及跟在 to/介词 后的占位动词 do/doing/done；
     * - 严格保留介词/副词小品词（保证 look up != look after != look for）。
     */
    fun normalizePhraseSkeleton(raw: String): String {
        val cleaned = raw
            .lowercase(Locale.US)
            .replace(PHRASE_PAREN_REGEX, " ")
            .replace("...", " ")
            .replace("/", " ")
            .replace(PHRASE_PUNCT_REGEX, " ")
            .trim()
        if (cleaned.isEmpty()) return ""

        val rawTokens = cleaned.split(WHITESPACE_COLLAPSE_REGEX).filter { it.isNotBlank() }
        val filtered = mutableListOf<String>()
        for (i in rawTokens.indices) {
            val tok = rawTokens[i]
            if (tok in PHRASE_PLACEHOLDER_TOKENS) continue
            val prev = filtered.lastOrNull()
            val next = rawTokens.getOrNull(i + 1)
            val isTrailingPlaceholderVerb =
                filtered.isNotEmpty() &&
                    (tok == "do" || tok == "doing" || tok == "done") &&
                    (prev in PHRASE_PREP_OR_TO) &&
                    (next == null || next in PHRASE_PLACEHOLDER_TOKENS)
            if (isTrailingPlaceholderVerb) continue
            filtered.add(tok)
        }
        return filtered.joinToString(" ").ifBlank { cleaned }
    }

    fun hasPhrasePlaceholderTail(raw: String): Boolean {
        return PHRASE_PLACEHOLDER_TAIL_REGEX.containsMatchIn(raw)
    }

    private fun stripLeadingLightVerb(skeleton: String): String {
        val parts = skeleton.split(" ").filter { it.isNotBlank() }
        return if (parts.size >= 2 && parts.first() in PHRASE_LEADING_LIGHT_VERBS) {
            parts.drop(1).joinToString(" ")
        } else {
            skeleton
        }
    }

    /**
     * 短语防同体硬拦截（目标 vs 候选、以及已选干扰项两两之间均强制调用）：
     * 1. 骨架完全一致（如 "be supposed to" vs "be supposed to do sth."）-> 硬拦截；
     * 2. 去句首轻系动词后一致（如 "be supposed to" vs "supposed to"、"be used to" vs "get used to"）-> 硬拦截；
     * 3. 词边界冗余包含且多余词仅为虚词/系动词（如 "be supposed to" vs "be supposed to be"）-> 硬拦截。
     */
    private fun isPhraseEquivalentOrConflicting(
        a: PreparedDistractorEntry,
        b: PreparedDistractorEntry
    ): Boolean {
        if (!a.isPhrase || !b.isPhrase) return false
        val skA = a.phraseSkeleton
        val skB = b.phraseSkeleton
        if (skA.isBlank() || skB.isBlank()) return false
        if (skA == skB) return true
        if (a.phraseCoreNoCopula.isNotBlank() && a.phraseCoreNoCopula == b.phraseCoreNoCopula) return true

        val (shorter, longer) = if (a.phraseTokens.size <= b.phraseTokens.size) {
            a.phraseTokens to b.phraseTokens
        } else {
            b.phraseTokens to a.phraseTokens
        }
        if (shorter.size >= 2 && longer.size > shorter.size && longer.take(shorter.size) == shorter) {
            val extra = longer.drop(shorter.size)
            if (extra.all { it in PHRASE_TRIVIAL_TAIL_TOKENS }) return true
        }
        return false
    }

    private fun isPhraseTextEquivalent(rawA: String, rawB: String): Boolean {
        val skA = normalizePhraseSkeleton(rawA)
        val skB = normalizePhraseSkeleton(rawB)
        if (skA.isBlank() || skB.isBlank()) return false
        if (skA == skB) return true
        val coreA = stripLeadingLightVerb(skA)
        val coreB = stripLeadingLightVerb(skB)
        if (coreA.isNotBlank() && coreA == coreB) return true
        val toksA = skA.split(" ")
        val toksB = skB.split(" ")
        val (shorter, longer) = if (toksA.size <= toksB.size) toksA to toksB else toksB to toksA
        if (shorter.size >= 2 && longer.size > shorter.size && longer.take(shorter.size) == shorter) {
            if (longer.drop(shorter.size).all { it in PHRASE_TRIVIAL_TAIL_TOKENS }) return true
        }
        return false
    }

    /**
     * 短语专属干扰项打分（替代容易招来同体变体的纯字母前缀相似度）：
     * - 同首尾结构框架换核心词（如 be ___ to / in ___ of）-> +38
     * - 同核心动词换介词/小品词（如 look up <-> look after）-> +35
     * - 尾介词相同 -> +14
     * - 骨架词数接近（差 <= 1）-> +12
     * - 占位符风格不匹配（目标干净无尾巴，候选却带 do sth./sb. 尾巴）-> -18
     */
    private fun scorePhraseDistractor(
        target: PreparedDistractorEntry,
        cand: PreparedDistractorEntry
    ): Double {
        var score = 0.0
        val tToks = target.phraseTokens
        val cToks = cand.phraseTokens

        if (tToks.size >= 3 && cToks.size >= 3 &&
            tToks.first() == cToks.first() && tToks.last() == cToks.last()
        ) {
            score += 38.0
        }

        if (tToks.size >= 2 && cToks.size >= 2 &&
            tToks.first() == cToks.first() &&
            tToks.first() !in PHRASE_LEADING_LIGHT_VERBS &&
            tToks.last() != cToks.last()
        ) {
            score += 35.0
        }

        if (tToks.isNotEmpty() && cToks.isNotEmpty() && tToks.last() == cToks.last()) {
            score += 14.0
        }

        val tokenDiff = abs(tToks.size - cToks.size)
        if (tokenDiff <= 1) score += 12.0 else if (tokenDiff >= 3) score -= 10.0

        if (!target.hasPlaceholderTail && cand.hasPlaceholderTail) {
            score -= 18.0
        }

        score += similarityScore(target.phraseSkeleton, cand.phraseSkeleton) * 0.25
        return score
    }

    /**
     * 去掉释义中的全部词性标记（vt./v./n./adj. 等）并合并重复义项，防止「看词性秒选」
     */
    fun stripPosLabels(raw: String): String {
        val noPos = raw.replace(POS_ANYWHERE_REGEX, "")
        val seenItems = LinkedHashSet<String>()
        val segs = noPos.split(SPLIT_SEMICOLON_REGEX).mapNotNull { seg ->
            val items = seg.split(SPLIT_COMMA_REGEX)
                .map { it.trim().trim('/', ':', '：', '.', ' ', '　') }
                .filter { it.isNotBlank() }
            val fresh = items.filter { seenItems.add(it) }
            if (fresh.isEmpty()) null else fresh.joinToString("，")
        }
        return segs.joinToString("；").ifBlank { noPos.trim() }.ifBlank { raw.trim() }
    }

    /**
     * 答题专用释义：不带任何词性提示
     */
    fun formatQuizMeaning(item: WordItem): String {
        val (_, m) = resolveWordMeaningParts(item)
        return stripPosLabels(m.ifBlank { item.meaning }).ifBlank { item.word }
    }

    /**
     * 隐藏盲猜防线：将答题选项的中文释义统一裁剪至最多 2 个核心义项（且去括号冗余说明），
     * 杜绝正确答案字数明显长于干扰项导致的“选最长秒过”。
     * 注：防撞车校验 (hasMeaningConflict) 与答后详卡仍使用完整原释义。
     */
    fun formatCompactQuizMeaning(rawCleanMeaning: String, maxSenses: Int = 2, maxChars: Int = 18): String {
        val stripped = stripPosLabels(rawCleanMeaning)
            .replace(BRACKET_CONTENT_REGEX, "")
            .trim()
        if (stripped.isBlank()) return rawCleanMeaning.trim()

        val parts = LinkedHashSet<String>()
        stripped.split(SPLIT_COMPACT_SENSE_REGEX).forEach { seg ->
            val t = seg.trim().trim('.', '。', '：', ':', '/', ' ')
            if (t.isNotBlank()) parts.add(t)
        }
        if (parts.isEmpty()) return stripped.take(maxChars)

        val picked = mutableListOf<String>()
        var totalLen = 0
        for (p in parts) {
            if (picked.size >= maxSenses) break
            val nextLen = totalLen + (if (picked.isEmpty()) 0 else 1) + p.length
            if (picked.isNotEmpty() && nextLen > maxChars) break
            picked.add(p)
            totalLen = nextLen
        }
        return if (picked.isNotEmpty()) picked.joinToString("，") else parts.first().take(maxChars)
    }

    private fun prepareEntry(item: WordItem): PreparedDistractorEntry? {
        val wl = item.word.trim().lowercase(Locale.US)
        if (wl.isEmpty()) return null
        val isPhrase = wl.contains(" ")
        val norm = DatabasePosNormalizer.extractAndNormalize(
            word = item.word,
            rawPos = item.pos.ifBlank { item.partOfSpeech },
            rawMeaning = item.meaning,
            allowDbLookup = false
        )
        val primaryPosTag = norm.pos.trim()
        val rawClean = norm.cleanMeaning.ifBlank { item.meaning }
        val fullQuiz = stripPosLabels(rawClean).ifBlank { item.word }
        if (fullQuiz.isBlank()) return null
        val compactDisp = formatCompactQuizMeaning(fullQuiz)
        if (compactDisp.isBlank()) return null
        val fullDisp = if (primaryPosTag.isNotBlank() && rawClean.isNotBlank()) "$primaryPosTag $rawClean" else rawClean
        val posBucket = extractPosBucket(fullDisp, item.word)
        val rawCleanForCjk = fullQuiz.replace(BRACKET_CONTENT_REGEX, "")
        val coreSenses = extractCoreChineseSensesFromText(rawClean)
        val cjkChars = extractCjkChars(rawCleanForCjk)
        val skeleton = if (isPhrase) normalizePhraseSkeleton(wl) else ""
        val coreNoCopula = if (isPhrase) stripLeadingLightVerb(skeleton) else ""
        val pTokens = if (isPhrase && skeleton.isNotBlank()) skeleton.split(" ") else emptyList()
        val hasTail = isPhrase && PHRASE_PLACEHOLDER_TAIL_REGEX.containsMatchIn(wl)
        return PreparedDistractorEntry(
            item = item,
            wordLower = wl,
            isPhrase = isPhrase,
            compactDisp = compactDisp,
            fullQuiz = fullQuiz,
            rawCleanForCjk = rawCleanForCjk,
            posBucket = posBucket,
            primaryPosTag = primaryPosTag,
            coreSenses = coreSenses,
            cjkChars = cjkChars,
            phraseSkeleton = skeleton,
            phraseCoreNoCopula = coreNoCopula,
            phraseTokens = pTokens,
            hasPlaceholderTail = hasTail
        )
    }

    /**
     * 后台线程一次性构建三级干扰水池预解析索引（供 DualTrackStudySnapshotCache 与页面缓存复用）。
     */
    fun prepareDistractorPools(
        primaryBookWords: List<WordItem>,
        crossBookWords: List<WordItem>,
        enableDbTier3: Boolean = true
    ): QuizDistractorPools {
        val primaryMap = LinkedHashMap<String, PreparedDistractorEntry>(primaryBookWords.size)
        for (w in primaryBookWords) {
            val e = prepareEntry(w) ?: continue
            if (!primaryMap.containsKey(e.wordLower)) {
                primaryMap[e.wordLower] = e
            }
        }
        val crossMap = LinkedHashMap<String, PreparedDistractorEntry>(crossBookWords.size)
        val crossByPos = HashMap<String, MutableList<PreparedDistractorEntry>>()
        for (w in crossBookWords) {
            val wl = w.word.trim().lowercase(Locale.US)
            if (wl.isEmpty() || primaryMap.containsKey(wl) || crossMap.containsKey(wl)) continue
            val e = prepareEntry(w) ?: continue
            crossMap[wl] = e
            if (!e.isPhrase && e.posBucket.isNotEmpty()) {
                crossByPos.getOrPut(e.posBucket) { mutableListOf() }.add(e)
            }
        }
        return QuizDistractorPools(
            primaryBookWords = primaryBookWords,
            crossBookWords = crossBookWords,
            enableDbTier3 = enableDbTier3,
            preparedPrimary = primaryMap.values.toList(),
            preparedCross = crossMap.values.toList(),
            preparedCrossByPos = crossByPos
        )
    }

    private fun hasPreparedMeaningConflict(a: PreparedDistractorEntry, b: PreparedDistractorEntry): Boolean {
        if (a.wordLower == b.wordLower) return true
        if (isPhraseEquivalentOrConflicting(a, b)) return true
        val sensesA = a.coreSenses
        val sensesB = b.coreSenses
        if (sensesA.isEmpty() || sensesB.isEmpty()) return false
        for (sa in sensesA) {
            if (sa in sensesB) return true
        }
        for (sa in sensesA) {
            if (sa.length < 2) continue
            for (sb in sensesB) {
                if (sb.length < 2) continue
                val lenDiff = abs(sa.length - sb.length)
                if (lenDiff <= 2 && (sa.contains(sb) || sb.contains(sa))) {
                    return true
                }
            }
        }
        val maxSize = maxOf(a.cjkChars.size, b.cjkChars.size)
        if (maxSize >= 3) {
            val common = a.cjkChars.count { it in b.cjkChars }
            if (common >= 2 && common.toFloat() / maxSize.toFloat() >= 0.6f) {
                return true
            }
        }
        return false
    }

    private fun hasPreparedDistinctPos(a: PreparedDistractorEntry, b: PreparedDistractorEntry): Boolean {
        if (a.primaryPosTag.isEmpty() || b.primaryPosTag.isEmpty() || a.primaryPosTag.equals(b.primaryPosTag, ignoreCase = true)) {
            return false
        }
        return a.posBucket.isNotEmpty() && b.posBucket.isNotEmpty() && a.posBucket != b.posBucket
    }

    /**
     * 对超大规模第 2 池（数千词）做 O(1)/轻量线性限窗采样（≤ maxWindow 词），彻底消灭全量 DP。
     */
    private fun sampleTier2Window(
        targetLower: String,
        targetPosBucket: String,
        confusedSet: Set<String>,
        preparedCross: List<PreparedDistractorEntry>,
        preparedCrossByPos: Map<String, List<PreparedDistractorEntry>>?,
        forLookalike: Boolean,
        maxWindow: Int = 80
    ): List<PreparedDistractorEntry> {
        if (preparedCross.isEmpty()) return emptyList()
        val singleCross = preparedCross.filter { !it.isPhrase }
        if (singleCross.size <= maxWindow) return singleCross

        val out = ArrayList<PreparedDistractorEntry>(maxWindow)
        val seen = HashSet<String>(maxWindow * 2)

        fun tryAdd(e: PreparedDistractorEntry): Boolean {
            if (out.size >= maxWindow) return false
            if (e.isPhrase || e.wordLower == targetLower || !seen.add(e.wordLower)) return false
            out.add(e)
            return true
        }

        // 1. 历史混淆词永远优先入选
        if (confusedSet.isNotEmpty()) {
            for (e in singleCross) {
                if (out.size >= maxWindow) break
                if (e.wordLower in confusedSet) tryAdd(e)
            }
        }

        if (forLookalike) {
            // 2. 汉译英形近词：廉价字符过滤（首字母相同且长度差 <= 2，或同 2 字母前缀），最多取 60 个
            val targetFirst = targetLower[0]
            val targetP2 = if (targetLower.length >= 2) targetLower.substring(0, 2) else targetLower
            val targetLen = targetLower.length
            val charCap = minOf(60, maxWindow)
            for (e in singleCross) {
                if (out.size >= charCap) break
                val wl = e.wordLower
                if (wl.isEmpty()) continue
                val sameFirstClose = wl[0] == targetFirst && abs(wl.length - targetLen) <= 2
                val sameP2 = wl.length >= 2 && wl.startsWith(targetP2)
                if (sameFirstClose || sameP2) {
                    tryAdd(e)
                }
            }
        } else {
            // 2. 英译汉：优先从同词性桶随机偏移截取最多 56 个
            val samePosBucket = if (targetPosBucket.isNotEmpty()) {
                preparedCrossByPos?.get(targetPosBucket).orEmpty()
            } else {
                emptyList()
            }
            if (samePosBucket.isNotEmpty()) {
                val posQuota = minOf(56, maxWindow - out.size)
                val startIdx = Random.nextInt(samePosBucket.size)
                var added = 0
                for (offset in samePosBucket.indices) {
                    if (added >= posQuota || out.size >= maxWindow) break
                    if (tryAdd(samePosBucket[(startIdx + offset) % samePosBucket.size])) {
                        added++
                    }
                }
            }
        }

        // 3. 剩余名额从总池按随机起点补足到 maxWindow
        if (out.size < maxWindow) {
            val startIdx = Random.nextInt(singleCross.size)
            for (offset in singleCross.indices) {
                if (out.size >= maxWindow) break
                tryAdd(singleCross[(startIdx + offset) % singleCross.size])
            }
        }
        return out
    }

    private fun <T> pickOneWeightedFromTopK(
        scoredList: List<Pair<T, Double>>,
        topK: Int = 8
    ): T? {
        if (scoredList.isEmpty()) return null
        val window = scoredList.take(topK.coerceAtLeast(1))
        if (window.size == 1) return window[0].first
        val minScore = window.minOf { it.second }
        val weights = window.map { (it.second - minScore + 10.0).coerceAtLeast(1.0) }
        val sum = weights.sum()
        var r = Random.nextDouble() * sum
        for (i in window.indices) {
            r -= weights[i]
            if (r <= 0.0) return window[i].first
        }
        return window.last().first
    }

    private fun fetchDbTier3WordItems(
        targetWord: String,
        targetPosBucket: String,
        forLookalike: Boolean,
        excludeLowerSet: Set<String>,
        limit: Int = 36
    ): List<WordItem> {
        val entries = LexiconSqliteEngine.queryCommonDistractorsSync(
            targetWord = targetWord,
            targetPosBucket = targetPosBucket,
            forLookalike = forLookalike,
            limit = limit
        )
        return entries.mapNotNull { e ->
            val wl = e.text.trim().lowercase(Locale.US)
            if (wl.isBlank() || wl in excludeLowerSet || e.meaningZh.isBlank()) return@mapNotNull null
            WordItem(
                id = "db_t3_$wl",
                word = e.text.trim(),
                phonetic = e.phoneticUs.ifBlank { e.phoneticUk },
                pos = e.pos,
                partOfSpeech = e.pos,
                meaning = e.meaningZh
            )
        }
    }

    private val BRACKET_CONTENT_REGEX = Regex("""[\(（\[【][^\)）\]】]*[\)）\]】]""")
    private val INLINE_POS_STRIP_REGEX = Regex(
        """(?i)\b(?:n|v|vt|vi|adj|adv|prep|conj|pron|art|num|int|aux|phr|a|ad)\.\s*(?:/\s*(?:n|v|vt|vi|adj|adv|prep|conj|pron|art|num|int|aux|phr|a|ad)\.\s*)*"""
    )

    private fun extractCoreChineseSensesFromText(rawText: String): Set<String> {
        val stripped = stripPosLabels(rawText)
            .replace(INLINE_POS_STRIP_REGEX, "；")
            .replace(BRACKET_CONTENT_REGEX, "")
        val senses = hashSetOf<String>()
        stripped.split('；', ';', '，', ',', '、', '/', '\n', '|', '…', '·').forEach { raw ->
            var token = raw.trim()
                .replace(WHITESPACE_COLLAPSE_REGEX, "")
                .trim('.', '。', ':', '：', '~', '～', '-', '—')
            if (token.length >= 3 && (token.endsWith("的") || token.endsWith("地") || token.endsWith("得"))) {
                token = token.dropLast(1)
            }
            if (token.length >= 3 && token.startsWith("使")) {
                val stem = token.drop(1)
                if (stem.isNotBlank()) senses.add(stem)
            }
            if (token.isNotBlank()) {
                senses.add(token)
            }
        }
        return senses
    }

    private fun extractCoreChineseSenses(item: WordItem): Set<String> {
        val norm = DatabasePosNormalizer.extractAndNormalize(
            word = item.word,
            rawPos = item.pos.ifBlank { item.partOfSpeech },
            rawMeaning = item.meaning,
            allowDbLookup = false
        )
        return extractCoreChineseSensesFromText(norm.cleanMeaning.ifBlank { item.meaning })
    }

    private fun extractPrimaryPosTag(item: WordItem): String {
        return DatabasePosNormalizer.extractAndNormalize(
            word = item.word,
            rawPos = item.pos.ifBlank { item.partOfSpeech },
            rawMeaning = item.meaning,
            allowDbLookup = false
        ).pos.trim()
    }

    private fun hasDistinctPosForDisambiguation(a: WordItem, b: WordItem): Boolean {
        val posA = extractPrimaryPosTag(a)
        val posB = extractPrimaryPosTag(b)
        if (posA.isEmpty() || posB.isEmpty() || posA.equals(posB, ignoreCase = true)) return false
        val bucketA = extractPosBucket(posA, a.word)
        val bucketB = extractPosBucket(posB, b.word)
        return bucketA.isNotEmpty() && bucketB.isNotEmpty() && bucketA != bucketB
    }

    private fun extractCjkChars(raw: String): Set<Char> {
        val out = hashSetOf<Char>()
        for (ch in raw) {
            if (ch in '\u4E00'..'\u9FFF') out.add(ch)
        }
        return out
    }

    private fun hasChineseSenseOverlap(
        sensesA: Set<String>,
        sensesB: Set<String>,
        rawA: String = "",
        rawB: String = ""
    ): Boolean {
        if (sensesA.isEmpty() || sensesB.isEmpty()) return false
        for (sa in sensesA) {
            if (sa in sensesB) return true
        }
        for (sa in sensesA) {
            if (sa.length < 2) continue
            for (sb in sensesB) {
                if (sb.length < 2) continue
                val lenDiff = abs(sa.length - sb.length)
                if (lenDiff <= 2 && (sa.contains(sb) || sb.contains(sa))) {
                    return true
                }
            }
        }
        if (rawA.isNotBlank() && rawB.isNotBlank()) {
            val cjkA = extractCjkChars(rawA)
            val cjkB = extractCjkChars(rawB)
            val maxSize = maxOf(cjkA.size, cjkB.size)
            if (maxSize >= 3) {
                val common = cjkA.count { it in cjkB }
                if (common >= 2 && common.toFloat() / maxSize.toFloat() >= 0.6f) {
                    return true
                }
            }
        }
        return false
    }

    private fun hasMeaningConflict(a: WordItem, b: WordItem): Boolean {
        if (a.word.trim().equals(b.word.trim(), ignoreCase = true)) return true
        val sensesA = extractCoreChineseSenses(a)
        val sensesB = extractCoreChineseSenses(b)
        val rawA = formatQuizMeaning(a).replace(BRACKET_CONTENT_REGEX, "")
        val rawB = formatQuizMeaning(b).replace(BRACKET_CONTENT_REGEX, "")
        return hasChineseSenseOverlap(sensesA, sensesB, rawA, rawB)
    }

    /**
     * 中文义项重叠判定（alive「活着的，活跃的」 vs active「活跃的，积极的」→ 重叠），
     * 重叠的词绝不能作为干扰项，否则会出现两个都「对」的歧义题。
     */
    fun areMeaningsOverlapping(a: String, b: String): Boolean {
        val sensesA = extractCoreChineseSensesFromText(a)
        val sensesB = extractCoreChineseSensesFromText(b)
        val rawA = stripPosLabels(a).replace(BRACKET_CONTENT_REGEX, "")
        val rawB = stripPosLabels(b).replace(BRACKET_CONTENT_REGEX, "")
        return hasChineseSenseOverlap(sensesA, sensesB, rawA, rawB)
    }

    /**
     * 第 2 关乱序形近词（支持短语独立同核词陷阱 + 3层梯度单字干扰）
     */
    fun getLookalikes(
        target: WordItem,
        pool: List<WordItem>,
        count: Int = 3,
        confusionHistory: Map<String, Set<String>> = emptyMap()
    ): List<WordItem> {
        return selectLookalikesForStage2(target, pool, count, confusionHistory).first
    }

    private fun selectLookalikesForStage2(
        target: WordItem,
        pool: List<WordItem>,
        count: Int = 3,
        confusionHistory: Map<String, Set<String>> = emptyMap(),
        pools: QuizDistractorPools? = null,
        sessionTracker: DistractorSessionTracker? = null
    ): Pair<List<WordItem>, Boolean> {
        val targetLower = target.word.trim().lowercase(Locale.US)
        val isPhrase = targetLower.contains(" ")
        val confusedSet = confusionHistory[targetLower].orEmpty()
        val targetEntry = prepareEntry(target)

        fun scoreWithCooldown(candWordLower: String, baseScore: Double): Double {
            val usedPenalty = (sessionTracker?.getUsedCount(candWordLower) ?: 0) * 25.0
            return baseScore - usedPenalty
        }

        val pickedEntries = mutableListOf<PreparedDistractorEntry>()
        val pickedWords = HashSet<String>()
        var needPosDisambiguation = false

        fun isStrictValid(c: PreparedDistractorEntry): Boolean {
            if (c.wordLower in pickedWords) return false
            if (targetEntry != null && hasPreparedMeaningConflict(c, targetEntry)) return false
            if (pickedEntries.any { hasPreparedMeaningConflict(c, it) }) return false
            return true
        }

        val primaryPrepared = pools?.preparedPrimary ?: (pools?.primaryBookWords ?: pool)
            .asSequence()
            .filter { it.id != target.id }
            .distinctBy { it.word.trim().lowercase(Locale.US) }
            .mapNotNull { prepareEntry(it) }
            .toList()

        val crossPreparedAll = pools?.preparedCross ?: run {
            val pKeys = primaryPrepared.mapTo(HashSet()) { it.wordLower }.apply { add(targetLower) }
            pools?.crossBookWords.orEmpty()
                .asSequence()
                .filter {
                    val wl = it.word.trim().lowercase(Locale.US)
                    it.id != target.id && wl.isNotEmpty() && wl !in pKeys
                }
                .distinctBy { it.word.trim().lowercase(Locale.US) }
                .mapNotNull { prepareEntry(it) }
                .toList()
        }

        if (isPhrase) {
            val phraseBase = (primaryPrepared + crossPreparedAll)
                .filter { it.isPhrase && it.wordLower != targetLower && it.item.id != target.id }
                .distinctBy { it.phraseSkeleton.ifBlank { it.wordLower } }
                .filter { e -> targetEntry == null || !isPhraseEquivalentOrConflicting(targetEntry, e) }
                .map { e ->
                    val confBonus = if (e.wordLower in confusedSet) 45.0 else 0.0
                    val structScore = if (targetEntry != null) {
                        scorePhraseDistractor(targetEntry, e)
                    } else {
                        scorePhrasePair(targetLower, e.wordLower, confusedSet)
                    }
                    e to (confBonus + structScore)
                }

            fun fillPhrases(allowHardSkip: Boolean) {
                while (pickedEntries.size < count) {
                    val scored = phraseBase
                        .filter { (e, _) ->
                            (allowHardSkip || !(sessionTracker?.isInHardSkipWindow(e.wordLower) == true)) &&
                                (targetEntry == null || !isPhraseEquivalentOrConflicting(targetEntry, e)) &&
                                pickedEntries.none { isPhraseEquivalentOrConflicting(it, e) } &&
                                isStrictValid(e)
                        }
                        .map { (e, base) -> e to scoreWithCooldown(e.wordLower, base) }
                        .sortedByDescending { it.second }
                    val chosen = pickOneWeightedFromTopK(scored, topK = 8) ?: break
                    pickedWords.add(chosen.wordLower)
                    pickedEntries.add(chosen)
                }
            }
            fillPhrases(allowHardSkip = false)
            if (pickedEntries.size < count) fillPhrases(allowHardSkip = true)
            val resultWords = pickedEntries.map { it.item }
            sessionTracker?.recordQuestionDistractors(resultWords.map { it.word })
            return resultWords to false
        }

        val tier1Pool = primaryPrepared.filter { !it.isPhrase && it.wordLower != targetLower && it.item.id != target.id }
        val tier1Keys = tier1Pool.mapTo(HashSet()) { it.wordLower }.apply { add(targetLower) }
        val targetPosBucket = targetEntry?.posBucket.orEmpty()

        val tier2Window = sampleTier2Window(
            targetLower = targetLower,
            targetPosBucket = targetPosBucket,
            confusedSet = confusedSet,
            preparedCross = crossPreparedAll,
            preparedCrossByPos = pools?.preparedCrossByPos,
            forLookalike = true,
            maxWindow = 80
        ).filter { it.wordLower !in tier1Keys }
        val allCrossKeys = crossPreparedAll.mapTo(HashSet()) { it.wordLower }

        var tier3Fetched = false
        var tier3Scored: List<Pair<PreparedDistractorEntry, Double>> = emptyList()

        fun baseLookalikeScore(wl: String): Double {
            val confBonus = if (wl in confusedSet) 45.0 else 0.0
            val familyBonus = if (isSameWordFamily(targetLower, wl)) 25.0 else 0.0
            val closeLenBonus = if (abs(wl.length - targetLower.length) <= 2) 10.0 else 0.0
            return confBonus + familyBonus + closeLenBonus + similarityScore(targetLower, wl)
        }

        fun ensureTier3Fetched() {
            if (tier3Fetched || pools?.enableDbTier3 != true) return
            tier3Fetched = true
            val excludeSet = HashSet<String>(tier1Keys.size + allCrossKeys.size + 1).apply {
                addAll(tier1Keys)
                addAll(allCrossKeys)
            }
            tier3Scored = fetchDbTier3WordItems(
                targetWord = targetLower,
                targetPosBucket = targetPosBucket,
                forLookalike = true,
                excludeLowerSet = excludeSet,
                limit = 36
            ).mapNotNull { prepareEntry(it) }
                .filter { !it.isPhrase && it.wordLower !in excludeSet }
                .map { e -> e to baseLookalikeScore(e.wordLower) }
        }

        val tier1Scored = tier1Pool.map { e -> e to baseLookalikeScore(e.wordLower) }
        val tier2Scored = tier2Window.map { e -> e to baseLookalikeScore(e.wordLower) }

        val strongLocalCount = tier1Pool.count { levenshtein(targetLower, it.wordLower) <= 2 } +
            tier2Window.count { levenshtein(targetLower, it.wordLower) <= 2 }
        if (pools?.enableDbTier3 == true && (tier1Pool.size + crossPreparedAll.size < 150 || strongLocalCount < 4)) {
            ensureTier3Fetched()
        }

        // 席位 1（可选保底）：历史混淆词确定性占位 1 席（优先非硬冷却词）
        var tier1Used = 0
        if (confusedSet.isNotEmpty() && pickedEntries.size < count) {
            val confCandidates = (tier1Scored + tier2Scored).filter { (e, _) ->
                e.wordLower in confusedSet && isStrictValid(e)
            }
            val preferred = confCandidates.filterNot { (e, _) ->
                sessionTracker?.isInHardSkipWindow(e.wordLower) == true
            }.ifEmpty { confCandidates }
            val bestConf = preferred.maxByOrNull { (e, base) -> scoreWithCooldown(e.wordLower, base) }?.first
            if (bestConf != null) {
                pickedWords.add(bestConf.wordLower)
                pickedEntries.add(bestConf)
                if (bestConf.wordLower in tier1Keys) tier1Used++
            }
        }

        val hasExternalPool = tier2Scored.isNotEmpty() || tier3Scored.isNotEmpty() || pools?.enableDbTier3 == true
        val tier1HasStrong = tier1Pool.any { levenshtein(targetLower, it.wordLower) <= 2 } ||
            pickedEntries.any { it.wordLower in confusedSet }
        val tier1Cap = when {
            !hasExternalPool -> count
            tier1HasStrong -> minOf(2, count)
            else -> minOf(1, count)
        }

        fun pickWeightedFromTier(
            source: List<Pair<PreparedDistractorEntry, Double>>,
            maxAdd: Int,
            allowHardSkip: Boolean,
            trackTier1: Boolean = false
        ) {
            var added = 0
            while (pickedEntries.size < count && added < maxAdd) {
                val scored = source
                    .filter { (e, _) ->
                        (allowHardSkip || !(sessionTracker?.isInHardSkipWindow(e.wordLower) == true)) && isStrictValid(e)
                    }
                    .map { (e, base) -> e to scoreWithCooldown(e.wordLower, base) }
                    .sortedByDescending { it.second }
                val chosen = pickOneWeightedFromTopK(scored, topK = 8) ?: break
                pickedWords.add(chosen.wordLower)
                pickedEntries.add(chosen)
                added++
                if (trackTier1) tier1Used++
            }
        }

        // 1. 第 1 池剩余配额（非硬冷却 + Top-8 加权随机）
        if (tier1Cap > tier1Used) {
            pickWeightedFromTier(tier1Scored, maxAdd = tier1Cap - tier1Used, allowHardSkip = false, trackTier1 = true)
        }
        // 2. 第 2 池（限窗 ≤ 80，零全量 DP）
        if (pickedEntries.size < count) {
            pickWeightedFromTier(tier2Scored, maxAdd = count - pickedEntries.size, allowHardSkip = false)
        }
        // 3. 第 3 池（DB 高频大纲子集按需补刀）
        if (pickedEntries.size < count) {
            ensureTier3Fetched()
            pickWeightedFromTier(tier3Scored, maxAdd = count - pickedEntries.size, allowHardSkip = false)
        }
        // 4. 兜底 A：放开第 1 池上限（仍尽量跳过硬冷却词）
        if (pickedEntries.size < count) {
            pickWeightedFromTier(tier1Scored, maxAdd = count - pickedEntries.size, allowHardSkip = false, trackTier1 = true)
        }
        // 5. 兜底 B：放开最近 3 题硬冷却窗口（优先外部池再第 1 池）
        if (pickedEntries.size < count) {
            pickWeightedFromTier(tier2Scored, maxAdd = count - pickedEntries.size, allowHardSkip = true)
        }
        if (pickedEntries.size < count) {
            pickWeightedFromTier(tier3Scored, maxAdd = count - pickedEntries.size, allowHardSkip = true)
        }
        if (pickedEntries.size < count) {
            pickWeightedFromTier(tier1Scored, maxAdd = count - pickedEntries.size, allowHardSkip = true, trackTier1 = true)
        }

        // 第二优先级兜底（极小词库）：仅允许补充「词性明确不同」的词，绝不选入同词性同义词，并标记开启词性消歧
        if (pickedEntries.size < count && targetEntry != null) {
            val allSingleFallback = (tier1Scored + tier2Scored + tier3Scored)
                .filter { (e, _) -> e.wordLower !in pickedWords }
                .sortedByDescending { (e, base) -> scoreWithCooldown(e.wordLower, base) }
            for ((e, _) in allSingleFallback) {
                if (pickedEntries.size >= count) break
                if (!hasPreparedDistinctPos(e, targetEntry)) continue
                if (pickedEntries.any { hasPreparedMeaningConflict(e, it) && !hasPreparedDistinctPos(e, it) }) continue
                pickedWords.add(e.wordLower)
                pickedEntries.add(e)
                needPosDisambiguation = true
            }
        }

        val resultWords = pickedEntries.map { it.item }
        sessionTracker?.recordQuestionDistractors(resultWords.map { it.word })
        return resultWords to needPosDisambiguation
    }

    private fun getSmartMeaningDistractors(
        target: WordItem,
        targetMeaningDisplay: String,
        targetFullQuizMeaning: String,
        targetPosBucket: String,
        pool: List<WordItem>,
        count: Int,
        confusionHistory: Map<String, Set<String>>,
        pools: QuizDistractorPools? = null,
        sessionTracker: DistractorSessionTracker? = null
    ): Pair<List<Pair<String, WordItem?>>, Boolean> {
        val targetLower = target.word.trim().lowercase(Locale.US)
        val isPhrase = targetLower.contains(" ")
        val confusedSet = confusionHistory[targetLower].orEmpty()
        val targetEntry = prepareEntry(target)
        val targetCoreSenses = targetEntry?.coreSenses ?: extractCoreChineseSensesFromText(targetFullQuizMeaning)
        val targetCjkChars = targetEntry?.cjkChars ?: extractCjkChars(targetFullQuizMeaning)

        fun isMeaningOverlapFast(entry: PreparedDistractorEntry): Boolean {
            if (entry.compactDisp == targetMeaningDisplay || entry.fullQuiz == targetFullQuizMeaning) return true
            if (targetEntry != null && hasPreparedMeaningConflict(entry, targetEntry)) return true
            if (targetCoreSenses.isNotEmpty() && entry.coreSenses.isNotEmpty()) {
                for (s in entry.coreSenses) {
                    if (s in targetCoreSenses) return true
                }
                for (s in entry.coreSenses) {
                    if (s.length < 2) continue
                    for (ts in targetCoreSenses) {
                        if (ts.length < 2) continue
                        if (abs(s.length - ts.length) <= 2 && (s.contains(ts) || ts.contains(s))) return true
                    }
                }
            }
            val maxSize = maxOf(targetCjkChars.size, entry.cjkChars.size)
            if (maxSize >= 3) {
                val common = entry.cjkChars.count { it in targetCjkChars }
                if (common >= 2 && common.toFloat() / maxSize.toFloat() >= 0.6f) return true
            }
            return false
        }

        val picked = mutableListOf<Pair<PreparedDistractorEntry?, Pair<String, String>>>() // entry?, compactDisp to fullDisp
        val pickedWords = HashSet<String>()
        var needPosDisambiguation = false

        fun conflictsWithPicked(entry: PreparedDistractorEntry): Boolean {
            if (entry.wordLower in pickedWords) return true
            return picked.any { (pEntry, pair) ->
                val pCompact = pair.first
                pCompact == entry.compactDisp ||
                    (pEntry != null && hasPreparedMeaningConflict(entry, pEntry)) ||
                    (pEntry == null && areMeaningsOverlapping(pair.second, entry.fullQuiz))
            }
        }

        fun baseMeaningScore(entry: PreparedDistractorEntry): Double {
            val samePos = targetPosBucket.isNotEmpty() && entry.posBucket == targetPosBucket
            val posBonus = if (samePos) 35.0 else 0.0
            val confBonus = if (entry.wordLower in confusedSet) 45.0 else 0.0
            val familyBonus = if (isSameWordFamily(targetLower, entry.wordLower)) 25.0 else 0.0
            val lenDiff = abs(entry.compactDisp.length - targetMeaningDisplay.length)
            val lenBalance = when {
                lenDiff <= 3 -> 10.0
                lenDiff > 8 -> -8.0
                else -> 0.0
            }
            return posBonus + confBonus + familyBonus + similarityScore(targetLower, entry.wordLower) + lenBalance
        }

        fun scoreWithCooldown(wordLower: String, base: Double): Double {
            val usedPenalty = (sessionTracker?.getUsedCount(wordLower) ?: 0) * 25.0
            return base - usedPenalty
        }

        val primaryPrepared = pools?.preparedPrimary ?: (pools?.primaryBookWords ?: pool)
            .asSequence()
            .filter { it.id != target.id }
            .distinctBy { it.word.trim().lowercase(Locale.US) }
            .mapNotNull { prepareEntry(it) }
            .toList()

        val crossPreparedAll = pools?.preparedCross ?: run {
            val pKeys = primaryPrepared.mapTo(HashSet()) { it.wordLower }.apply { add(targetLower) }
            pools?.crossBookWords.orEmpty()
                .asSequence()
                .filter {
                    val wl = it.word.trim().lowercase(Locale.US)
                    it.id != target.id && wl.isNotEmpty() && wl !in pKeys
                }
                .distinctBy { it.word.trim().lowercase(Locale.US) }
                .mapNotNull { prepareEntry(it) }
                .toList()
        }

        if (isPhrase) {
            val phraseStrict = (primaryPrepared + crossPreparedAll)
                .filter { it.isPhrase && it.wordLower != targetLower && it.item.id != target.id }
                .distinctBy { it.phraseSkeleton.ifBlank { "${it.compactDisp}|${it.primaryPosTag}" } }
                .filter { e -> (targetEntry == null || !isPhraseEquivalentOrConflicting(targetEntry, e)) && !isMeaningOverlapFast(e) }
                .map { e ->
                    val lenDiff = abs(e.compactDisp.length - targetMeaningDisplay.length)
                    val lenBalance = when {
                        lenDiff <= 3 -> 10.0
                        lenDiff > 8 -> -8.0
                        else -> 0.0
                    }
                    val confBonus = if (e.wordLower in confusedSet) 45.0 else 0.0
                    val structScore = if (targetEntry != null) {
                        scorePhraseDistractor(targetEntry, e)
                    } else {
                        scorePhrasePair(targetLower, e.wordLower, confusedSet)
                    }
                    e to (confBonus + structScore + lenBalance)
                }

            fun fillPhrase(allowHardSkip: Boolean) {
                while (picked.size < count) {
                    val scored = phraseStrict
                        .filter { (e, _) ->
                            (allowHardSkip || !(sessionTracker?.isInHardSkipWindow(e.wordLower) == true)) && !conflictsWithPicked(e)
                        }
                        .map { (e, base) -> e to scoreWithCooldown(e.wordLower, base) }
                        .sortedByDescending { it.second }
                    val chosen = pickOneWeightedFromTopK(scored, topK = 8) ?: break
                    pickedWords.add(chosen.wordLower)
                    picked.add(chosen to (chosen.compactDisp to chosen.fullQuiz))
                }
            }
            fillPhrase(allowHardSkip = false)
            if (picked.size < count) fillPhrase(allowHardSkip = true)

            if (picked.size < count) {
                for ((_, rawFallbackMean) in CURATED_PHRASE_FALLBACKS) {
                    if (picked.size >= count) break
                    val fullFb = stripPosLabels(rawFallbackMean)
                    val compactFb = formatCompactQuizMeaning(fullFb)
                    if (compactFb != targetMeaningDisplay &&
                        !areMeaningsOverlapping(compactFb, targetMeaningDisplay) &&
                        !areMeaningsOverlapping(fullFb, targetFullQuizMeaning) &&
                        picked.none {
                            it.second.first == compactFb ||
                                areMeaningsOverlapping(it.second.first, compactFb) ||
                                areMeaningsOverlapping(it.second.second, fullFb)
                        }
                    ) {
                        picked.add(null to (compactFb to fullFb))
                    }
                }
            }
            return picked.map { (e, pair) -> pair.first to e?.item } to false
        }

        val tier1Single = primaryPrepared
            .filter { !it.isPhrase && it.wordLower != targetLower && it.item.id != target.id }
            .distinctBy { "${it.compactDisp}|${it.primaryPosTag}" }
        val tier1Keys = tier1Single.mapTo(HashSet()) { it.wordLower }.apply { add(targetLower) }
        val allCrossKeys = crossPreparedAll.mapTo(HashSet()) { it.wordLower }

        val tier2Window = sampleTier2Window(
            targetLower = targetLower,
            targetPosBucket = targetPosBucket,
            confusedSet = confusedSet,
            preparedCross = crossPreparedAll,
            preparedCrossByPos = pools?.preparedCrossByPos,
            forLookalike = false,
            maxWindow = 80
        )
            .filter { it.wordLower !in tier1Keys }
            .distinctBy { "${it.compactDisp}|${it.primaryPosTag}" }

        val tier1StrictScored = tier1Single.filter { !isMeaningOverlapFast(it) }.map { it to baseMeaningScore(it) }
        val tier2StrictScored = tier2Window.filter { !isMeaningOverlapFast(it) }.map { it to baseMeaningScore(it) }

        var tier3Fetched = false
        var tier3Mapped: List<PreparedDistractorEntry> = emptyList()
        var tier3StrictScored: List<Pair<PreparedDistractorEntry, Double>> = emptyList()
        fun ensureTier3Fetched() {
            if (tier3Fetched || pools?.enableDbTier3 != true) return
            tier3Fetched = true
            val excludeSet = HashSet<String>(tier1Keys.size + allCrossKeys.size + 1).apply {
                addAll(tier1Keys)
                addAll(allCrossKeys)
            }
            tier3Mapped = fetchDbTier3WordItems(
                targetWord = targetLower,
                targetPosBucket = targetPosBucket,
                forLookalike = false,
                excludeLowerSet = excludeSet,
                limit = 36
            ).mapNotNull { prepareEntry(it) }
                .filter { !it.isPhrase && it.wordLower !in excludeSet }
                .distinctBy { "${it.compactDisp}|${it.primaryPosTag}" }
            tier3StrictScored = tier3Mapped.filter { !isMeaningOverlapFast(it) }.map { it to baseMeaningScore(it) }
        }

        if (pools?.enableDbTier3 == true && (tier1Single.size + crossPreparedAll.size < 150)) {
            ensureTier3Fetched()
        }

        // 历史混淆词最多确定保底占 1 席（优先非硬冷却）
        var tier1Used = 0
        if (confusedSet.isNotEmpty() && picked.size < count) {
            val confCandidates = (tier1StrictScored + tier2StrictScored).filter { (e, _) ->
                e.wordLower in confusedSet && !conflictsWithPicked(e)
            }
            val preferred = confCandidates.filterNot { (e, _) ->
                sessionTracker?.isInHardSkipWindow(e.wordLower) == true
            }.ifEmpty { confCandidates }
            val bestConf = preferred.maxByOrNull { (e, base) -> scoreWithCooldown(e.wordLower, base) }?.first
            if (bestConf != null) {
                pickedWords.add(bestConf.wordLower)
                picked.add(bestConf to (bestConf.compactDisp to bestConf.fullQuiz))
                if (bestConf.wordLower in tier1Keys) tier1Used++
            }
        }

        val hasExternalPool = tier2StrictScored.isNotEmpty() || tier3StrictScored.isNotEmpty() || pools?.enableDbTier3 == true
        val tier1Cap = if (hasExternalPool) minOf(2, count) else count

        fun pickWeightedMeaningFromTier(
            source: List<Pair<PreparedDistractorEntry, Double>>,
            maxAdd: Int,
            allowHardSkip: Boolean,
            trackTier1: Boolean = false
        ) {
            var added = 0
            while (picked.size < count && added < maxAdd) {
                val scored = source
                    .filter { (e, _) ->
                        (allowHardSkip || !(sessionTracker?.isInHardSkipWindow(e.wordLower) == true)) && !conflictsWithPicked(e)
                    }
                    .map { (e, base) -> e to scoreWithCooldown(e.wordLower, base) }
                    .sortedByDescending { it.second }
                val chosen = pickOneWeightedFromTopK(scored, topK = 8) ?: break
                pickedWords.add(chosen.wordLower)
                picked.add(chosen to (chosen.compactDisp to chosen.fullQuiz))
                added++
                if (trackTier1) tier1Used++
            }
        }

        // 1. 第 1 池（当前词书最多占 2 席，强行留给外部池至少 2 席）
        if (tier1Cap > tier1Used) {
            pickWeightedMeaningFromTier(tier1StrictScored, maxAdd = tier1Cap - tier1Used, allowHardSkip = false, trackTier1 = true)
        }
        // 2. 第 2 池（限窗 ≤ 80）
        if (picked.size < count) {
            pickWeightedMeaningFromTier(tier2StrictScored, maxAdd = count - picked.size, allowHardSkip = false)
        }
        // 3. 第 3 池（DB 高频大纲子集按需补刀）
        if (picked.size < count) {
            ensureTier3Fetched()
            pickWeightedMeaningFromTier(tier3StrictScored, maxAdd = count - picked.size, allowHardSkip = false)
        }
        // 4. 兜底 A：放开第 1 池上限（仍尽量跳过硬冷却词）
        if (picked.size < count) {
            pickWeightedMeaningFromTier(tier1StrictScored, maxAdd = count - picked.size, allowHardSkip = false, trackTier1 = true)
        }
        // 5. 兜底 B：放开最近 3 题硬冷却窗口（优先外部池再第 1 池）
        if (picked.size < count) {
            pickWeightedMeaningFromTier(tier2StrictScored, maxAdd = count - picked.size, allowHardSkip = true)
        }
        if (picked.size < count) {
            pickWeightedMeaningFromTier(tier3StrictScored, maxAdd = count - picked.size, allowHardSkip = true)
        }
        if (picked.size < count) {
            pickWeightedMeaningFromTier(tier1StrictScored, maxAdd = count - picked.size, allowHardSkip = true, trackTier1 = true)
        }

        // 第二优先级（极小词库兜底）：仅允许补充「词性明确不同」的词并开启条件词性提示，绝不放同词性同义词
        if (picked.size < count && targetEntry != null) {
            val posDisambigCandidates = (tier1Single + tier2Window + tier3Mapped)
                .filter { it.wordLower !in pickedWords }
                .map { it to scoreWithCooldown(it.wordLower, baseMeaningScore(it)) }
                .sortedByDescending { it.second }
            for ((e, _) in posDisambigCandidates) {
                if (picked.size >= count) break
                if (!hasPreparedDistinctPos(e, targetEntry)) continue
                val badDup = picked.any { (pEntry, pair) ->
                    if (pEntry != null) {
                        (pair.first == e.compactDisp || hasPreparedMeaningConflict(e, pEntry)) &&
                            !hasPreparedDistinctPos(e, pEntry)
                    } else {
                        pair.first == e.compactDisp || areMeaningsOverlapping(pair.second, e.fullQuiz)
                    }
                }
                if (!badDup) {
                    pickedWords.add(e.wordLower)
                    picked.add(e to (e.compactDisp to e.fullQuiz))
                    needPosDisambiguation = true
                }
            }
        }

        // 第三优先级（内置无冲突词库兜底）：确保永远不会放入双正解词
        if (picked.size < count) {
            for ((_, rawFallbackMean) in CURATED_WORD_FALLBACKS) {
                if (picked.size >= count) break
                val fullFb = stripPosLabels(rawFallbackMean)
                val compactFb = formatCompactQuizMeaning(fullFb)
                if (compactFb != targetMeaningDisplay &&
                    !areMeaningsOverlapping(compactFb, targetMeaningDisplay) &&
                    !areMeaningsOverlapping(fullFb, targetFullQuizMeaning) &&
                    picked.none {
                        it.second.first == compactFb ||
                            areMeaningsOverlapping(it.second.first, compactFb) ||
                            areMeaningsOverlapping(it.second.second, fullFb)
                    }
                ) {
                    picked.add(null to (compactFb to fullFb))
                }
            }
        }

        return picked.map { (e, pair) -> pair.first to e?.item } to needPosDisambiguation
    }

    fun inflectWordOffline(word: String, pos: String): Pair<String, Boolean> {
        val clean = word.trim()
        if (clean.isEmpty() || clean.contains(" ")) return clean to false
        val lower = clean.lowercase(Locale.US)
        CURATED_INFLECTIONS[lower]?.let { variants ->
            if (variants.isNotEmpty()) {
                return variants.random() to true
            }
        }
        val p = pos.lowercase(Locale.US)
        if (p.contains("v") && clean.length >= 4) {
            val variant = when {
                lower.endsWith("e") && !lower.endsWith("ee") ->
                    listOf(lower.dropLast(1) + "ing", lower + "d").random()
                else ->
                    listOf(lower + "ing", lower + "ed").random()
            }
            return variant to true
        }
        if (p.contains("adj") && clean.length >= 4 && !lower.endsWith("ly")) {
            return (lower + "ly") to true
        }
        if (p.contains("n") && clean.length >= 4 && !lower.endsWith("s")) {
            val plural = if (lower.endsWith("y") && lower.length >= 5) lower.dropLast(1) + "ies" else lower + "s"
            return plural to true
        }
        return clean to false
    }

    fun buildStage1Question(
        target: WordItem,
        pool: List<WordItem>,
        lastWasNoneTrap: Boolean = false,
        confusionHistory: Map<String, Set<String>> = emptyMap(),
        baseTrapProbability: Double = 0.25,
        pools: QuizDistractorPools? = null,
        sessionTracker: DistractorSessionTracker? = null
    ): DualTrackQuestion {
        return buildEnToCnFiveChoice(
            stage = 1,
            target = target,
            pool = pool,
            trapProbability = if (lastWasNoneTrap) 0.0 else baseTrapProbability.coerceIn(0.0, 0.5),
            useInflection = false,
            splitRareMeaning = false,
            confusionHistory = confusionHistory,
            pools = pools,
            sessionTracker = sessionTracker
        )
    }

    fun buildStage2Question(
        target: WordItem,
        pool: List<WordItem>,
        confusionHistory: Map<String, Set<String>> = emptyMap(),
        pools: QuizDistractorPools? = null,
        sessionTracker: DistractorSessionTracker? = null
    ): DualTrackQuestion {
        val isPhrase = target.word.trim().contains(" ")
        val (distractors, needPosDisambiguation) = selectLookalikesForStage2(
            target = target,
            pool = pool,
            count = 3,
            confusionHistory = confusionHistory,
            pools = pools,
            sessionTracker = sessionTracker
        )
        val targetPosTag = extractPrimaryPosTag(target)
        val showPosHint = needPosDisambiguation && targetPosTag.isNotBlank()
        val targetQuizMeaning = formatQuizMeaning(target)

        val rawChoices = mutableListOf(
            QuizChoice(
                text = target.word.trim(),
                isCorrect = true,
                wordItem = target,
                posHint = if (showPosHint) targetPosTag else ""
            )
        )
        distractors.forEach { d ->
            rawChoices.add(
                QuizChoice(
                    text = d.word.trim(),
                    isCorrect = false,
                    wordItem = d,
                    posHint = if (showPosHint) extractPrimaryPosTag(d) else ""
                )
            )
        }
        val fallbacks = if (isPhrase) CURATED_PHRASE_FALLBACKS else CURATED_WORD_FALLBACKS
        var fbIdx = 0
        while (rawChoices.size < 4 && fbIdx < fallbacks.size) {
            val (candWord, candMeaning) = fallbacks[fbIdx++]
            val phraseClash = isPhrase && rawChoices.any { isPhraseTextEquivalent(it.text, candWord) }
            if (!phraseClash &&
                rawChoices.none { it.text.equals(candWord, ignoreCase = true) } &&
                !areMeaningsOverlapping(candMeaning, targetQuizMeaning)
            ) {
                rawChoices.add(QuizChoice(text = candWord, isCorrect = false))
            }
        }
        return DualTrackQuestion(
            stage = 2,
            target = target,
            promptText = targetQuizMeaning,
            isInflected = false,
            choices = rawChoices.shuffled(),
            showPosHint = showPosHint,
            targetPosHint = if (showPosHint) targetPosTag else ""
        )
    }

    fun buildFinalCheckQuestion(
        target: WordItem,
        pool: List<WordItem>,
        useInflection: Boolean,
        lastWasNoneTrap: Boolean = false,
        confusionHistory: Map<String, Set<String>> = emptyMap(),
        baseTrapProbability: Double = 0.25,
        pools: QuizDistractorPools? = null,
        sessionTracker: DistractorSessionTracker? = null
    ): DualTrackQuestion {
        return buildEnToCnFiveChoice(
            stage = 3,
            target = target,
            pool = pool,
            trapProbability = if (lastWasNoneTrap) 0.0 else baseTrapProbability.coerceIn(0.0, 0.5),
            useInflection = useInflection,
            splitRareMeaning = true,
            confusionHistory = confusionHistory,
            pools = pools,
            sessionTracker = sessionTracker
        )
    }

    private fun buildEnToCnFiveChoice(
        stage: Int,
        target: WordItem,
        pool: List<WordItem>,
        trapProbability: Double,
        useInflection: Boolean,
        splitRareMeaning: Boolean,
        confusionHistory: Map<String, Set<String>>,
        pools: QuizDistractorPools? = null,
        sessionTracker: DistractorSessionTracker? = null
    ): DualTrackQuestion {
        val (basePos, baseMeaning) = resolveWordMeaningParts(target)
        val segments = splitPolysemyMeanings(baseMeaning)
        var isRare = false
        val rawTargetMeaning = if (splitRareMeaning && segments.size >= 2) {
            isRare = true
            val rareCandidates = segments.drop(1)
            val chosenSeg = if (target.finalStreak <= 0) {
                rareCandidates.last()
            } else {
                rareCandidates[(target.finalStreak - 1) % rareCandidates.size]
            }
            if (LEADING_POS_REGEX.containsMatchIn(chosenSeg) || basePos.isBlank()) {
                chosenSeg
            } else {
                "$basePos $chosenSeg"
            }
        } else {
            formatDisplayMeaning(target)
        }
        // 选项与题干一律不显示词性，堵死「看 vt./n. 就能选」的漏洞，同时统一裁剪至最多 2 个核心义项防长度盲猜
        val rawCleanTargetMeaning = stripPosLabels(rawTargetMeaning).ifBlank { formatQuizMeaning(target) }
        val targetMeaningDisplay = formatCompactQuizMeaning(rawCleanTargetMeaning)
        val targetFullQuizMeaning = formatQuizMeaning(target)

        val targetPosBucket = extractPosBucket(
            if (LEADING_POS_REGEX.containsMatchIn(rawTargetMeaning)) rawTargetMeaning else basePos,
            target.word
        )

        val (distractors, needPosDisambiguation) = getSmartMeaningDistractors(
            target = target,
            targetMeaningDisplay = targetMeaningDisplay,
            targetFullQuizMeaning = targetFullQuizMeaning,
            targetPosBucket = targetPosBucket,
            pool = pool,
            count = 4,
            confusionHistory = confusionHistory,
            pools = pools,
            sessionTracker = sessionTracker
        )
        val targetPosTag = LEADING_POS_REGEX.find(rawTargetMeaning)?.value?.trim().orEmpty()
            .ifBlank { extractPrimaryPosTag(target) }
        val showPosHint = needPosDisambiguation && targetPosTag.isNotBlank()
        // 触发条件词性兜底时不启用「以上都不对」陷阱，避免同义异词性干扰项引发歧义
        val canTrap = distractors.size >= 4 && !showPosHint
        val isNoneTrap = canTrap && trapProbability > 0.0 && Random.nextDouble() < trapProbability

        val bodyChoices = if (isNoneTrap) {
            distractors.take(4).map { (disp, item) ->
                QuizChoice(
                    text = disp,
                    isCorrect = false,
                    wordItem = item,
                    posHint = if (showPosHint && item != null) extractPrimaryPosTag(item) else ""
                )
            }.shuffled()
        } else {
            val picked = distractors.take(3).map { (disp, item) ->
                QuizChoice(
                    text = disp,
                    isCorrect = false,
                    wordItem = item,
                    posHint = if (showPosHint && item != null) extractPrimaryPosTag(item) else ""
                )
            }
            (listOf(
                QuizChoice(
                    text = targetMeaningDisplay,
                    isCorrect = true,
                    wordItem = target,
                    posHint = if (showPosHint) targetPosTag else ""
                )
            ) + picked).shuffled()
        }

        // 仅将实际呈现上屏的干扰词写入 Session 冷却窗口
        sessionTracker?.recordQuestionDistractors(
            bodyChoices.filter { !it.isCorrect }.mapNotNull { it.wordItem?.word }
        )

        val allChoices = bodyChoices + QuizChoice(
            text = NONE_OPTION_TEXT,
            isCorrect = isNoneTrap,
            isNoneOption = true,
            wordItem = target
        )

        val (prompt, inflected) = if (useInflection) {
            inflectWordOffline(target.word, target.pos.ifBlank { target.partOfSpeech })
        } else {
            target.word.trim() to false
        }

        return DualTrackQuestion(
            stage = stage,
            target = target,
            promptText = prompt,
            isInflected = inflected,
            choices = allChoices,
            isRareMeaningTest = isRare,
            testedMeaningText = rawCleanTargetMeaning,
            isNoneTrap = isNoneTrap,
            showPosHint = showPosHint,
            targetPosHint = if (showPosHint) targetPosTag else ""
        )
    }

    // ========================================================================
    // 美英拼写智能宽容 + LCS 逐字母 Diff + 三阶提示不泄底
    // ========================================================================

    fun normalizeSpellingUsUk(raw: String): String {
        val tokens = raw.trim().lowercase(Locale.US).split(Regex("\\s+")).filter { it.isNotEmpty() }
        return tokens.joinToString(" ") { token ->
            var w = CURATED_US_UK_EXACT[token] ?: token
            if (w.endsWith("isation") && w.length > 8) {
                w = w.dropLast(7) + "ization"
            } else if (w.endsWith("isations") && w.length > 9) {
                w = w.dropLast(8) + "izations"
            }
            if (w.endsWith("ise") && w.length >= 6 &&
                w !in setOf("arise", "surprise", "compromise", "enterprise", "advise", "revise", "devise", "supervise", "televise", "exercise", "disguise", "promise", "premise", "merchandise")
            ) {
                w = w.dropLast(3) + "ize"
            } else if (w.endsWith("ised") && w.length >= 7 &&
                !w.startsWith("surpris") && !w.startsWith("advis") && !w.startsWith("revis") &&
                !w.startsWith("promis") && !w.startsWith("exercis") && !w.startsWith("compromis")
            ) {
                w = w.dropLast(4) + "ized"
            } else if (w.endsWith("ising") && w.length >= 8 &&
                !w.startsWith("surpris") && !w.startsWith("advis") && !w.startsWith("revis") &&
                !w.startsWith("promis") && !w.startsWith("exercis") && !w.startsWith("compromis")
            ) {
                w = w.dropLast(5) + "izing"
            }
            if (w.endsWith("our") && w.length >= 5 && w !in setOf("four", "pour", "your", "sour", "hour", "tour", "flour", "scour", "devour", "velour")) {
                w = w.dropLast(3) + "or"
            } else if (w.endsWith("ours") && w.length >= 6 && !w.startsWith("hour") && !w.startsWith("tour") && !w.startsWith("your")) {
                w = w.dropLast(4) + "ors"
            }
            if (w.endsWith("logue") && w.length >= 7) {
                w = w.dropLast(2)
            }
            if (w in setOf("centre", "theatre", "metre", "litre", "fibre", "calibre", "sombre", "spectre", "lustre", "meagre")) {
                w = w.dropLast(2) + "er"
            }
            w
        }
    }

    fun isSpellingEquivalent(input: String, expected: String): Boolean {
        val cleanIn = input.trim().replace(Regex("\\s+"), " ")
        val cleanExp = expected.trim().replace(Regex("\\s+"), " ")
        if (cleanIn.isEmpty() || cleanExp.isEmpty()) return false
        if (cleanIn.equals(cleanExp, ignoreCase = true)) return true
        return normalizeSpellingUsUk(cleanIn) == normalizeSpellingUsUk(cleanExp)
    }

    /**
     * 基于 LCS 逐字母对比生成红绿 Diff（如 presure vs pressure -> pres[s]ure）
     */
    fun computeCharLevelDiff(input: String, expected: String): List<SpellDiffSegment> {
        val a = input.trim().lowercase(Locale.US)
        val bRaw = expected.trim()
        val b = bRaw.lowercase(Locale.US)
        val m = a.length
        val n = b.length

        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 1..m) {
            for (j in 1..n) {
                dp[i][j] = if (a[i - 1] == b[j - 1]) {
                    dp[i - 1][j - 1] + 1
                } else {
                    maxOf(dp[i - 1][j], dp[i][j - 1])
                }
            }
        }

        val revOps = mutableListOf<Pair<Char, SpellDiffType>>()
        var i = m
        var j = n
        while (i > 0 || j > 0) {
            when {
                i > 0 && j > 0 && a[i - 1] == b[j - 1] -> {
                    revOps.add(bRaw[j - 1] to SpellDiffType.MATCH)
                    i--
                    j--
                }
                j > 0 && (i == 0 || dp[i][j - 1] >= dp[i - 1][j]) -> {
                    revOps.add(bRaw[j - 1] to SpellDiffType.MISSING)
                    j--
                }
                else -> {
                    revOps.add(a[i - 1] to SpellDiffType.EXTRA)
                    i--
                }
            }
        }

        val merged = mutableListOf<SpellDiffSegment>()
        for ((ch, type) in revOps.asReversed()) {
            val last = merged.lastOrNull()
            if (last != null && last.type == type) {
                merged[merged.lastIndex] = last.copy(text = last.text + ch)
            } else {
                merged.add(SpellDiffSegment(ch.toString(), type))
            }
        }
        return merged
    }

    /**
     * 三阶不泄底提示文本生成：
     * - 1 阶：首尾字母 + 字长骨架（p _ _ _ _ _ _ e · 8字母）
     * - 2 阶：骨架提示 + 已播放离线 TTS 发音
     * - 3 阶：完整答案
     */
    fun buildStepHintText(expected: String, hintLevel: Int): String {
        val clean = expected.trim()
        if (clean.isEmpty()) return ""
        if (hintLevel >= 3) return clean
        val words = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val skeleton = words.joinToString("   ") { w ->
            when {
                w.length <= 1 -> w
                w.length == 2 -> "${w.first()} _"
                else -> "${w.first()} " + List(w.length - 2) { "_" }.joinToString(" ") + " ${w.last()}"
            }
        }
        val letterLen = clean.count { it != ' ' }
        val suffix = if (words.size > 1) "${words.size}词·${letterLen}字母" else "${letterLen}字母"
        return if (hintLevel == 1) {
            "$skeleton  ($suffix)"
        } else {
            "$skeleton  ($suffix · 已播放离线发音)"
        }
    }

    fun isInReadingDay2OrDay3(item: WordItem): Boolean {
        return item.studyStatus != 3 &&
            effectiveTrack(item) == TRACK_READ &&
            item.stage1Done &&
            item.stage2Done
    }

    fun getReadingActiveWordbookWords(words: List<WordItem>): List<WordItem> {
        return words.filter {
            it.studyStatus != 3 &&
                effectiveTrack(it) == TRACK_READ &&
                !(it.stage1Done && it.stage2Done)
        }
    }

    fun getStep1ReadingWords(words: List<WordItem>): List<WordItem> {
        return words.filter {
            it.studyStatus != 3 &&
                effectiveTrack(it) == TRACK_READ &&
                !it.stage1Done
        }
    }

    fun getStep2ReadingWords(words: List<WordItem>): List<WordItem> {
        return words.filter {
            it.studyStatus != 3 &&
                effectiveTrack(it) == TRACK_READ &&
                it.stage1Done &&
                !it.stage2Done
        }
    }

    fun getDueDay2ReadingWords(words: List<WordItem>, nowMs: Long = System.currentTimeMillis()): List<WordItem> {
        return words.filter {
            it.studyStatus != 3 &&
                it.stage1Done &&
                it.stage2Done &&
                effectiveTrack(it) == TRACK_READ &&
                effectiveUnlockAt(it) <= nowMs &&
                it.finalStreak == 0
        }.sortedWith(
            compareBy<WordItem> { effectiveUnlockAt(it) }
                .thenBy { it.lastStudiedTime }
                .thenBy { it.id }
        )
    }

    fun getDueDay3ReadingWords(words: List<WordItem>, nowMs: Long = System.currentTimeMillis()): List<WordItem> {
        return words.filter {
            it.studyStatus != 3 &&
                it.stage1Done &&
                it.stage2Done &&
                effectiveTrack(it) == TRACK_READ &&
                effectiveUnlockAt(it) <= nowMs &&
                it.finalStreak >= 1
        }.sortedWith(
            compareBy<WordItem> { effectiveUnlockAt(it) }
                .thenBy { it.lastStudiedTime }
                .thenBy { it.id }
        )
    }

    fun getDueReadingFinalWords(words: List<WordItem>, nowMs: Long = System.currentTimeMillis()): List<WordItem> {
        return words.filter {
            it.studyStatus != 3 &&
                it.stage1Done &&
                it.stage2Done &&
                effectiveTrack(it) == TRACK_READ &&
                effectiveUnlockAt(it) <= nowMs
        }.sortedWith(
            compareByDescending<WordItem> { it.finalStreak }
                .thenBy { effectiveUnlockAt(it) }
                .thenBy { it.lastStudiedTime }
                .thenBy { it.id }
        )
    }

    fun getFrozenDay2ReadingWords(words: List<WordItem>, nowMs: Long = System.currentTimeMillis()): List<WordItem> {
        return words.filter {
            it.studyStatus != 3 &&
                it.stage1Done &&
                it.stage2Done &&
                effectiveTrack(it) == TRACK_READ &&
                effectiveUnlockAt(it) > nowMs &&
                it.finalStreak == 0
        }.sortedWith(
            compareBy<WordItem> { effectiveUnlockAt(it) }
                .thenBy { it.lastStudiedTime }
                .thenBy { it.id }
        )
    }

    fun getFrozenDay3ReadingWords(words: List<WordItem>, nowMs: Long = System.currentTimeMillis()): List<WordItem> {
        return words.filter {
            it.studyStatus != 3 &&
                it.stage1Done &&
                it.stage2Done &&
                effectiveTrack(it) == TRACK_READ &&
                effectiveUnlockAt(it) > nowMs &&
                it.finalStreak >= 1
        }.sortedWith(
            compareBy<WordItem> { effectiveUnlockAt(it) }
                .thenBy { it.lastStudiedTime }
                .thenBy { it.id }
        )
    }

    fun getFrozenReadingFinalWords(words: List<WordItem>, nowMs: Long = System.currentTimeMillis()): List<WordItem> {
        return words.filter {
            it.studyStatus != 3 &&
                it.stage1Done &&
                it.stage2Done &&
                effectiveTrack(it) == TRACK_READ &&
                effectiveUnlockAt(it) > nowMs
        }.sortedWith(
            compareBy<WordItem> { effectiveUnlockAt(it) }
                .thenByDescending { it.finalStreak }
                .thenBy { it.id }
        )
    }

    fun getPendingWriteWords(words: List<WordItem>): List<WordItem> {
        return words.filter {
            it.studyStatus != 3 &&
                it.stage1Done &&
                it.stage2Done &&
                effectiveTrack(it) == TRACK_WRITE
        }
    }

    fun getEffectiveWriteStreak(item: WordItem): Int {
        return maxOf(item.seqCorrectStreak, item.consecutiveCorrectCount).coerceAtLeast(0)
    }

    fun getWriteUnmasteredWords(words: List<WordItem>): List<WordItem> {
        return words.filter { it.studyStatus != 3 && effectiveTrack(it) == TRACK_WRITE }
    }

    fun isWriteReadyForFinalCheck(item: WordItem, targetStreak: Int): Boolean {
        val effectiveTarget = targetStreak.coerceAtLeast(2)
        if (item.studyStatus == 3 || effectiveTrack(item) != TRACK_WRITE) return false
        return (item.isInheritedMasteryCheck && item.studyStatus == 2) ||
            getEffectiveWriteStreak(item) >= effectiveTarget
    }

    fun getWriteProxyNeedWords(words: List<WordItem>, targetStreak: Int): List<WordItem> {
        return getWriteUnmasteredWords(words).filter { !isWriteReadyForFinalCheck(it, targetStreak) }
    }

    fun getWriteProxyPendingStage2Words(words: List<WordItem>, targetStreak: Int): List<WordItem> {
        val effectiveTarget = targetStreak.coerceAtLeast(2)
        return getWriteProxyNeedWords(words, targetStreak).filter {
            it.wProxyStage1Done && it.studyStatus < 3 && getEffectiveWriteStreak(it) < effectiveTarget
        }
    }

    fun getWriteProxyReadyFinalWords(words: List<WordItem>, targetStreak: Int): List<WordItem> {
        return getWriteUnmasteredWords(words).filter { isWriteReadyForFinalCheck(it, targetStreak) }
    }
}
