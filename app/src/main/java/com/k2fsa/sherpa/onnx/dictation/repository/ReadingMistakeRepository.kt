package com.k2fsa.sherpa.onnx.dictation.repository

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ReadingMistakeRecord(
    val id: String = UUID.randomUUID().toString(),
    val wordbookId: String = "",
    val wordId: String = "",
    val word: String = "",
    val pos: String = "",
    val meaning: String = "",
    val stage: Int = 1, // 1: 第1关英选汉, 2: 第2关形近词汉选英, 3: 阅读限时终检
    val wrongOptionText: String = "",
    val isTimeout: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
    val dateKey: String = "",
    val resolved: Boolean = false
)

/**
 * 阅读轨专属错题持久化仓库 (reading_mistakes.json)
 * 独立记录第 1 关、第 2 关及阅读终检中用户的误选/超时记录，与听写错题本物理隔离。
 */
object ReadingMistakeRepository {

    private const val FILE_NAME = "reading_mistakes.json"
    private val gson = Gson()
    private val mutex = Mutex()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _mistakesFlow = MutableStateFlow<List<ReadingMistakeRecord>>(emptyList())
    val mistakesFlow: StateFlow<List<ReadingMistakeRecord>> = _mistakesFlow.asStateFlow()

    @Volatile
    private var initialized = false

    fun getTodayDateKey(nowMs: Long = System.currentTimeMillis()): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
    }

    suspend fun initialize(context: Context) = withContext(Dispatchers.IO) {
        if (initialized) return@withContext
        val appCtx = context.applicationContext
        mutex.withLock {
            if (initialized) return@withLock
            val file = File(appCtx.filesDir, FILE_NAME)
            val loaded = if (file.exists()) {
                runCatching {
                    val type = object : TypeToken<List<ReadingMistakeRecord>>() {}.type
                    gson.fromJson<List<ReadingMistakeRecord>>(file.readText(), type) ?: emptyList()
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            _mistakesFlow.value = loaded.sortedByDescending { it.timestamp }
            initialized = true
        }
    }

    fun recordMistake(
        context: Context,
        wordbookId: String,
        wordItem: WordItem,
        stage: Int,
        wrongOptionText: String,
        isTimeout: Boolean = false
    ) {
        if (wordbookId.isBlank() || wordItem.word.isBlank()) return
        val appCtx = context.applicationContext
        val now = System.currentTimeMillis()
        val norm = DatabasePosNormalizer.normalizeWordItem(wordItem, dbLookupFallback = false)
        val record = ReadingMistakeRecord(
            id = UUID.randomUUID().toString(),
            wordbookId = wordbookId,
            wordId = wordItem.id,
            word = wordItem.word.trim(),
            pos = norm.pos.ifBlank { wordItem.pos.ifBlank { wordItem.partOfSpeech } }.trim(),
            meaning = norm.meaning.ifBlank { wordItem.meaning }.trim(),
            stage = stage,
            wrongOptionText = if (isTimeout) "超时未选" else wrongOptionText.trim(),
            isTimeout = isTimeout,
            timestamp = now,
            dateKey = getTodayDateKey(now)
        )

        val updated = (listOf(record) + _mistakesFlow.value).take(2000)
        _mistakesFlow.value = updated

        ioScope.launch {
            mutex.withLock {
                val file = File(appCtx.filesDir, FILE_NAME)
                val existing = if (!initialized && file.exists()) {
                    runCatching {
                        val type = object : TypeToken<List<ReadingMistakeRecord>>() {}.type
                        gson.fromJson<List<ReadingMistakeRecord>>(file.readText(), type) ?: emptyList()
                    }.getOrDefault(emptyList())
                } else {
                    null
                }
                val toSave = if (existing != null) {
                    initialized = true
                    (listOf(record) + existing).take(2000)
                } else {
                    _mistakesFlow.value
                }
                _mistakesFlow.value = toSave
                runCatching { file.writeText(gson.toJson(toSave)) }
            }
        }
    }

    /**
     * 基于历史错题构建「混淆对回炉」映射：目标词(小写) -> 曾误选过的形近英文词集合(小写)
     * 当 wordbookId 为 null 或空串时，聚合全应用所有历史阅读错题构建全局混淆表。
     */
    fun buildConfusionMap(wordbookId: String? = null): Map<String, Set<String>> {
        val result = mutableMapOf<String, MutableSet<String>>()
        val scoped = if (wordbookId.isNullOrBlank()) {
            _mistakesFlow.value
        } else {
            _mistakesFlow.value.filter { it.wordbookId == wordbookId }
        }
        scoped
            .filter { !it.isTimeout }
            .forEach { rec ->
                val targetKey = rec.word.trim().lowercase(Locale.US)
                if (targetKey.isEmpty()) return@forEach
                if (rec.stage == 2) {
                    val wrongEn = rec.wrongOptionText.trim().lowercase(Locale.US)
                    if (wrongEn.isNotEmpty() && wrongEn != targetKey &&
                        wrongEn.any { it in 'a'..'z' } && !wrongEn.contains("不认识")
                    ) {
                        result.getOrPut(targetKey) { mutableSetOf() }.add(wrongEn)
                    }
                }
            }
        return result
    }

    fun getActiveMistakes(wordbookId: String): List<ReadingMistakeRecord> {
        if (wordbookId.isBlank()) return emptyList()
        return _mistakesFlow.value.filter { it.wordbookId == wordbookId && !it.resolved }
    }

    fun markWordResolved(context: Context, wordbookId: String, word: String) {
        val target = word.trim().lowercase(Locale.US)
        if (wordbookId.isBlank() || target.isEmpty()) return
        val appCtx = context.applicationContext
        val current = _mistakesFlow.value
        val changed = current.any {
            it.wordbookId == wordbookId && !it.resolved && it.word.trim().lowercase(Locale.US) == target
        }
        if (!changed) return
        val updated = current.map { rec ->
            if (rec.wordbookId == wordbookId && !rec.resolved && rec.word.trim().lowercase(Locale.US) == target) {
                rec.copy(resolved = true)
            } else {
                rec
            }
        }
        _mistakesFlow.value = updated
        ioScope.launch {
            mutex.withLock {
                val latest = _mistakesFlow.value.map { rec ->
                    if (rec.wordbookId == wordbookId && !rec.resolved && rec.word.trim().lowercase(Locale.US) == target) {
                        rec.copy(resolved = true)
                    } else {
                        rec
                    }
                }
                _mistakesFlow.value = latest
                runCatching { File(appCtx.filesDir, FILE_NAME).writeText(gson.toJson(latest)) }
            }
        }
    }

    /**
     * 全应用维度消除指定单词的所有未解决阅读错题（解决换书/跨书重刷后旧书错题消不掉问题）
     */
    fun markWordResolvedGlobally(context: Context, word: String) {
        val target = word.trim().lowercase(Locale.US)
        if (target.isEmpty()) return
        val appCtx = context.applicationContext
        val current = _mistakesFlow.value
        val changed = current.any {
            !it.resolved && it.word.trim().lowercase(Locale.US) == target
        }
        if (!changed) return
        val updated = current.map { rec ->
            if (!rec.resolved && rec.word.trim().lowercase(Locale.US) == target) {
                rec.copy(resolved = true)
            } else {
                rec
            }
        }
        _mistakesFlow.value = updated
        ioScope.launch {
            mutex.withLock {
                val latest = _mistakesFlow.value.map { rec ->
                    if (!rec.resolved && rec.word.trim().lowercase(Locale.US) == target) {
                        rec.copy(resolved = true)
                    } else {
                        rec
                    }
                }
                _mistakesFlow.value = latest
                runCatching { File(appCtx.filesDir, FILE_NAME).writeText(gson.toJson(latest)) }
            }
        }
    }

    suspend fun clearForWordbook(context: Context, wordbookId: String) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        mutex.withLock {
            val remaining = _mistakesFlow.value.filterNot { it.wordbookId == wordbookId }
            _mistakesFlow.value = remaining
            runCatching { File(appCtx.filesDir, FILE_NAME).writeText(gson.toJson(remaining)) }
        }
    }

    /**
     * 删书保留已学词条时，将该词书下对应词条的未消错题同步迁移到归档词书，防止错题丢失
     */
    suspend fun migrateWordbookMistakes(
        context: Context,
        fromWordbookId: String,
        toWordbookId: String,
        preservedWordKeys: Set<String>
    ) = withContext(Dispatchers.IO) {
        if (fromWordbookId.isBlank() || toWordbookId.isBlank() || fromWordbookId == toWordbookId) return@withContext
        val appCtx = context.applicationContext
        mutex.withLock {
            var changed = false
            val updated = _mistakesFlow.value.mapNotNull { rec ->
                if (rec.wordbookId != fromWordbookId) {
                    rec
                } else {
                    changed = true
                    val key = rec.word.trim().lowercase(Locale.US)
                    if (preservedWordKeys.contains(key)) {
                        rec.copy(wordbookId = toWordbookId)
                    } else {
                        null
                    }
                }
            }
            if (changed) {
                _mistakesFlow.value = updated
                runCatching { File(appCtx.filesDir, FILE_NAME).writeText(gson.toJson(updated)) }
            }
        }
    }
}
