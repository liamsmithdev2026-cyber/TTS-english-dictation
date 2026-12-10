package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap

data class DictEntry(
    val word: String,
    val phonetic: String = "",
    val meaning: String = ""
)

object BuiltinEcDictProvider {
    private const val TAG = "BuiltinEcDictProvider"
    private const val ASSET_FILE = "ecdict_core.tsv"

    private val dictMap = ConcurrentHashMap<String, DictEntry>(12000)
    @Volatile
    private var isLoaded: Boolean = false

    fun isReady(): Boolean = isLoaded

    /**
     * 同步或异步从 assets 加载离线核心词库
     */
    suspend fun loadDictionary(context: Context) = withContext(Dispatchers.IO) {
        if (isLoaded) return@withContext

        synchronized(this) {
            if (isLoaded) return@withContext
            try {
                val startTime = System.currentTimeMillis()
                val inputStream = context.assets.open(ASSET_FILE)
                val reader = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8))

                var line: String?
                var loadedCount = 0

                while (reader.readLine().also { line = it } != null) {
                    val l = line?.trim() ?: continue
                    if (l.isEmpty() || l.startsWith("#")) continue

                    val parts = l.split("\t")
                    if (parts.isNotEmpty()) {
                        val word = parts[0].trim()
                        val phonetic = if (parts.size > 1) parts[1].trim() else ""
                        val meaning = if (parts.size > 2) parts[2].trim() else ""

                        if (word.isNotEmpty()) {
                            val entry = DictEntry(word = word, phonetic = phonetic, meaning = meaning)
                            dictMap[word.lowercase()] = entry
                            loadedCount++
                        }
                    }
                }
                reader.close()
                inputStream.close()
                isLoaded = true
                Log.i(TAG, "Loaded $loadedCount offline dictionary entries in ${System.currentTimeMillis() - startTime}ms")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load $ASSET_FILE from assets", e)
            }
        }
    }

    /**
     * 高速查词，支持智能词形还原（Lemmatization）回退检索
     */
    fun find(word: String): DictEntry? {
        val cleanWord = word.trim().lowercase()
        if (cleanWord.isEmpty()) return null

        // 1. 精确命中
        dictMap[cleanWord]?.let { return it }

        // 2. 词形还原规则回退 (Lemmatization)
        // 2.1 常见复数/第三人称单数 -ies -> -y (e.g. studies -> study)
        if (cleanWord.endsWith("ies") && cleanWord.length > 3) {
            val base = cleanWord.dropLast(3) + "y"
            dictMap[base]?.let { return it.copy(word = word) }
        }

        // 2.2 -es (e.g. watches -> watch, boxes -> box)
        if (cleanWord.endsWith("es") && cleanWord.length > 3) {
            val base = cleanWord.dropLast(2)
            dictMap[base]?.let { return it.copy(word = word) }
        }

        // 2.3 -s (e.g. cats -> cat)
        if (cleanWord.endsWith("s") && cleanWord.length > 2 && !cleanWord.endsWith("ss")) {
            val base = cleanWord.dropLast(1)
            dictMap[base]?.let { return it.copy(word = word) }
        }

        // 2.4 过去式 -ied -> -y (e.g. studied -> study)
        if (cleanWord.endsWith("ied") && cleanWord.length > 3) {
            val base = cleanWord.dropLast(3) + "y"
            dictMap[base]?.let { return it.copy(word = word) }
        }

        // 2.5 过去式/过去分词 -ed
        if (cleanWord.endsWith("ed") && cleanWord.length > 3) {
            // loved -> love
            val base1 = cleanWord.dropLast(1)
            dictMap[base1]?.let { return it.copy(word = word) }

            // acted -> act
            val base2 = cleanWord.dropLast(2)
            dictMap[base2]?.let { return it.copy(word = word) }

            // stopped -> stop (双写辅音)
            if (cleanWord.length > 4) {
                val c1 = cleanWord[cleanWord.length - 3]
                val c2 = cleanWord[cleanWord.length - 4]
                if (c1 == c2) {
                    val base3 = cleanWord.dropLast(3)
                    dictMap[base3]?.let { return it.copy(word = word) }
                }
            }
        }

        // 2.6 进行时 -ing
        if (cleanWord.endsWith("ing") && cleanWord.length > 4) {
            // making -> make
            val base1 = cleanWord.dropLast(3) + "e"
            dictMap[base1]?.let { return it.copy(word = word) }

            // acting -> act
            val base2 = cleanWord.dropLast(3)
            dictMap[base2]?.let { return it.copy(word = word) }

            // running -> run (双写辅音)
            if (cleanWord.length > 5) {
                val c1 = cleanWord[cleanWord.length - 4]
                val c2 = cleanWord[cleanWord.length - 5]
                if (c1 == c2) {
                    val base3 = cleanWord.dropLast(4)
                    dictMap[base3]?.let { return it.copy(word = word) }
                }
            }
        }

        // 2.7 比较级/最高级 -er, -est
        if (cleanWord.endsWith("est") && cleanWord.length > 4) {
            dictMap[cleanWord.dropLast(3)]?.let { return it.copy(word = word) }
        }
        if (cleanWord.endsWith("er") && cleanWord.length > 3) {
            dictMap[cleanWord.dropLast(2)]?.let { return it.copy(word = word) }
        }

        // 2.8 副词 -ly (e.g. quickly -> quick)
        if (cleanWord.endsWith("ly") && cleanWord.length > 3) {
            dictMap[cleanWord.dropLast(2)]?.let { return it.copy(word = word) }
        }

        return null
    }

    fun size(): Int = dictMap.size
}
