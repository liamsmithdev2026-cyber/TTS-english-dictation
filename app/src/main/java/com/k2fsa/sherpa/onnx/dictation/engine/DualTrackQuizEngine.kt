package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import java.util.Calendar
import java.util.Locale
import kotlin.random.Random

data class QuizChoice(
    val text: String,
    val isCorrect: Boolean,
    val isNoneOption: Boolean = false
)

data class DualTrackQuestion(
    val stage: Int, // 1 = 英选汉5选1, 2 = 乱序形近词汉选英4选1, 3 = 阅读限时终检5选1
    val target: WordItem,
    val promptText: String,
    val isInflected: Boolean = false,
    val choices: List<QuizChoice>
)

/**
 * 整组防蒙三关 + 双轨标熟离线计算引擎 (DualTrackQuizEngine)
 * - 100% 离线确定性分轨、Levenshtein + 共同前缀形近词计算、词形微变形与本地设置持久化
 */
object DualTrackQuizEngine {

    const val TRACK_READ = "READ"
    const val TRACK_WRITE = "WRITE"

    private const val PREFS_NAME = "dual_track_prefs"
    private const val KEY_TIMER_SECONDS = "reading_final_timer_seconds"
    private const val KEY_USE_INFLECTION = "reading_final_use_inflection"
    private const val KEY_DOWNGRADE_ON_FAIL = "reading_final_downgrade_on_fail"

    private const val NONE_OPTION_TEXT = "以上都不对（不在这 4 个选项中）"

    private val DERIV_SUFFIX = Regex("(tion|sion|ment|tive|able|ible|ance|ence|ally|edly|ingly|al|acy)$")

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
            .getBoolean(KEY_USE_INFLECTION, true)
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
     * 离线自动分轨兜底规则：
     * - 短语（含空格）默认走听写拼写轨 WRITE
     * - 单词长度 >= 10 或 (长度 >= 9 且匹配常见派生后缀) -> READ
     * - 其余短词 -> WRITE
     */
    fun classifyTrackOffline(word: String): String {
        val clean = word.trim()
        if (clean.isEmpty() || clean.contains(" ")) return TRACK_WRITE
        val lower = clean.lowercase(Locale.US)
        val isRead = clean.length >= 10 || (clean.length >= 9 && DERIV_SUFFIX.containsMatchIn(lower))
        return if (isRead) TRACK_READ else TRACK_WRITE
    }

    fun effectiveTrack(item: WordItem): String {
        if (item.word.trim().contains(" ")) return TRACK_WRITE
        return if (item.trackType.equals(TRACK_READ, ignoreCase = true)) TRACK_READ else TRACK_WRITE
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

    fun getLookalikes(target: WordItem, pool: List<WordItem>, count: Int = 3): List<WordItem> {
        val targetLower = target.word.trim().lowercase(Locale.US)
        return pool.asSequence()
            .filter { it.id != target.id && it.word.trim().isNotBlank() && it.word.trim().lowercase(Locale.US) != targetLower }
            .distinctBy { it.word.trim().lowercase(Locale.US) }
            .map { candidate ->
                candidate to similarityScore(targetLower, candidate.word.trim().lowercase(Locale.US))
            }
            .sortedByDescending { it.second }
            .take(count)
            .map { it.first }
            .toList()
    }

    private fun getMeaningDistractors(target: WordItem, pool: List<WordItem>, count: Int): List<WordItem> {
        val targetMeaning = formatDisplayMeaning(target)
        val targetLower = target.word.trim().lowercase(Locale.US)
        val lookalikes = pool.asSequence()
            .filter {
                it.id != target.id &&
                    it.word.trim().lowercase(Locale.US) != targetLower &&
                    formatDisplayMeaning(it).isNotBlank() &&
                    formatDisplayMeaning(it) != targetMeaning
            }
            .distinctBy { formatDisplayMeaning(it) }
            .sortedByDescending { similarityScore(targetLower, it.word.trim().lowercase(Locale.US)) }
            .take(count)
            .toList()
        return lookalikes
    }

    fun formatDisplayMeaning(item: WordItem): String {
        val norm = DatabasePosNormalizer.normalizeWordItem(item, dbLookupFallback = false)
        val pos = norm.pos.ifBlank { item.pos.ifBlank { item.partOfSpeech } }.trim()
        val m = norm.meaning.ifBlank { item.meaning }.trim()
        return when {
            pos.isNotBlank() && m.isNotBlank() -> "$pos $m"
            m.isNotBlank() -> m
            else -> item.word
        }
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

    fun buildStage1Question(target: WordItem, pool: List<WordItem>): DualTrackQuestion {
        return buildEnToCnFiveChoice(stage = 1, target = target, pool = pool, trapProbability = 0.28, useInflection = false)
    }

    fun buildStage2Question(target: WordItem, pool: List<WordItem>): DualTrackQuestion {
        val distractors = getLookalikes(target, pool, 3)
        val rawChoices = mutableListOf(
            QuizChoice(text = target.word.trim(), isCorrect = true)
        )
        distractors.forEach { rawChoices.add(QuizChoice(text = it.word.trim(), isCorrect = false)) }
        val fallbackWords = listOf("allocate", "arbitrary", "authentic", "coherent")
        var fbIdx = 0
        while (rawChoices.size < 4 && fbIdx < fallbackWords.size) {
            val cand = fallbackWords[fbIdx++]
            if (rawChoices.none { it.text.equals(cand, ignoreCase = true) }) {
                rawChoices.add(QuizChoice(text = cand, isCorrect = false))
            }
        }
        return DualTrackQuestion(
            stage = 2,
            target = target,
            promptText = formatDisplayMeaning(target),
            isInflected = false,
            choices = rawChoices.shuffled()
        )
    }

    fun buildFinalCheckQuestion(target: WordItem, pool: List<WordItem>, useInflection: Boolean): DualTrackQuestion {
        return buildEnToCnFiveChoice(stage = 3, target = target, pool = pool, trapProbability = 0.25, useInflection = useInflection)
    }

    private fun buildEnToCnFiveChoice(
        stage: Int,
        target: WordItem,
        pool: List<WordItem>,
        trapProbability: Double,
        useInflection: Boolean
    ): DualTrackQuestion {
        val targetMeaning = formatDisplayMeaning(target)
        val distractors = getMeaningDistractors(target, pool, 4)
        val canTrap = distractors.size >= 4
        val isNoneTrap = canTrap && Random.nextDouble() < trapProbability

        val bodyChoices = if (isNoneTrap) {
            distractors.take(4).map { QuizChoice(text = formatDisplayMeaning(it), isCorrect = false) }.shuffled()
        } else {
            val picked = distractors.take(3).map { QuizChoice(text = formatDisplayMeaning(it), isCorrect = false) }
            (listOf(QuizChoice(text = targetMeaning, isCorrect = true)) + picked).shuffled()
        }

        val allChoices = bodyChoices + QuizChoice(
            text = NONE_OPTION_TEXT,
            isCorrect = isNoneTrap,
            isNoneOption = true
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
            choices = allChoices
        )
    }

    fun getDueReadingFinalWords(words: List<WordItem>, nowMs: Long = System.currentTimeMillis()): List<WordItem> {
        return words.filter {
            it.studyStatus != 3 &&
                it.stage1Done &&
                it.stage2Done &&
                effectiveTrack(it) == TRACK_READ &&
                it.unlockAt in 1L..nowMs
        }
    }

    fun getFrozenReadingFinalWords(words: List<WordItem>, nowMs: Long = System.currentTimeMillis()): List<WordItem> {
        return words.filter {
            it.studyStatus != 3 &&
                it.stage1Done &&
                it.stage2Done &&
                effectiveTrack(it) == TRACK_READ &&
                it.unlockAt > nowMs
        }
    }

    fun getPendingWriteWords(words: List<WordItem>): List<WordItem> {
        return words.filter {
            it.studyStatus != 3 &&
                it.stage1Done &&
                it.stage2Done &&
                effectiveTrack(it) == TRACK_WRITE
        }
    }
}
