package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import android.util.Log
import android.util.LruCache
import com.k2fsa.sherpa.onnx.dictation.model.TtsSettingsRepository
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 听写等待期“预合成临时音频队列”与自动清理机制
 * 专属单线程后台调度器提前将 wordIndex+1 到 wordIndex+5 转换为本地临时 WAV 音频，实现 0 延迟秒播。
 * 整轮听写结束退出时，自动全量销毁临时音频，绝不残留占用手机存储！
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AudioPreSynthesizeCache(private val context: Context) {
    companion object {
        private const val TAG = "AudioPreSynthCache"
        private const val TEMP_DIR_NAME = "dictation_session_temp_audio"
        private const val MAX_LRU_ENTRIES = 15
    }

    // 单独单线程调度器，用于后台全速超前预合成
    private val ttsSynthDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val prefetchScope = CoroutineScope(ttsSynthDispatcher)
    private var currentPrefetchJob: Job? = null

    val tempAudioDir = File(context.cacheDir, TEMP_DIR_NAME).apply {
        mkdirs()
        // 启动时清除上一版本的临时音频缓存
        try {
            listFiles()?.forEach { f ->
                if (f.name.startsWith("temp_word_v4_")) {
                    f.delete()
                }
            }
        } catch (_: Exception) {}
    }
    private val cacheMutex = Mutex()

    // 内存 LRU 缓存：保留最近 15 个词条的 FloatArray 音频数据
    private val memoryCache = object : LruCache<String, TtsAudioResult>(MAX_LRU_ENTRIES) {}

    /**
     * 触发超前滑动窗口预合成 (wordIndex + 1 .. wordIndex + 5)
     */
    fun triggerPrefetchWindow(currentIndex: Int, wordsList: List<WordItem>) {
        currentPrefetchJob?.cancel()
        currentPrefetchJob = prefetchScope.launch {
            val start = currentIndex + 1
            val end = (currentIndex + 5).coerceAtMost(wordsList.size - 1)
            if (start > end) return@launch

            for (i in start..end) {
                if (!isActive) break
                val word = wordsList[i]
                val key = buildCacheKey(word)

                val alreadyCached = cacheMutex.withLock {
                    memoryCache.get(key) != null
                }
                if (!alreadyCached) {
                    synthesizeToDiskAndMemory(word)
                }
            }
        }
    }

    /**
     * 获取或即时合成指定词条音频 (0 延迟秒读)
     */
    suspend fun getOrSynthesizeAudio(wordItem: WordItem): TtsAudioResult? = withContext(Dispatchers.IO) {
        val key = buildCacheKey(wordItem)

        // 1. 优先从内存 LRU 缓存瞬时命中
        cacheMutex.withLock {
            memoryCache.get(key)
        }?.let { return@withContext it }

        // 2. 检查本地临时文件
        val expectedFile = File(tempAudioDir, "temp_word_${key}.wav")
        if (expectedFile.exists() && expectedFile.length() > 44) {
            val result = readWavFile(expectedFile, key)
            if (result != null) {
                cacheMutex.withLock {
                    memoryCache.put(key, result)
                }
                return@withContext result
            }
        }

        // 3. 尚未就绪，全速合成并存入内存与临时目录
        synthesizeToDiskAndMemory(wordItem)
    }

    private suspend fun synthesizeToDiskAndMemory(wordItem: WordItem): TtsAudioResult? = withContext(Dispatchers.IO) {
        try {
            val preprocessed = PhraseTextPreprocessor.prepareTextForTts(wordItem.word)
            val key = buildCacheKey(wordItem)
            val settings = TtsSettingsRepository.getSettings()
            val activeSlot = settings.getActiveSlot()
            val req = TtsSynthesizeRequest(
                requestId = key,
                text = preprocessed,
                speakerId = activeSlot.speakerId,
                speed = settings.advancedParams.speed
            )

            val res = SherpaTtsEngineManager.synthesizeToWav(req, tempAudioDir)
            val audio = res.getOrNull()
            if (audio != null && AudioSignalProcessor.isAudioTrulyValid(audio.samples, audio.sampleRate, preprocessed)) {
                cacheMutex.withLock {
                    memoryCache.put(key, audio)
                }
                audio
            } else {
                // 仅针对单单词预拉取词典 MP3 缓存；短语 100% 走本地离线引擎，严禁网络请求
                if (!preprocessed.contains(" ")) {
                    val isUk = settings.currentAccent == com.k2fsa.sherpa.onnx.dictation.model.AccentType.UK
                    DictionaryAudioFallback.downloadAudio(context, preprocessed, isUk)
                }
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Synthesize error for '${wordItem.word}'", e)
            val preprocessed = PhraseTextPreprocessor.prepareTextForTts(wordItem.word)
            if (!preprocessed.contains(" ")) {
                val isUk = TtsSettingsRepository.getSettings().currentAccent == com.k2fsa.sherpa.onnx.dictation.model.AccentType.UK
                DictionaryAudioFallback.downloadAudio(context, preprocessed, isUk)
            }
            null
        }
    }

    private fun buildCacheKey(wordItem: WordItem): String {
        val clean = PhraseTextPreprocessor.prepareTextForTts(wordItem.word).replace(Regex("[^a-z0-9]"), "_")
        val sid = TtsSettingsRepository.getSettings().getActiveSlot().speakerId
        return "v8_${clean}_sid${sid}"
    }

    private fun readWavFile(file: File, key: String): TtsAudioResult? {
        try {
            val bytes = file.readBytes()
            if (bytes.size <= 44) return null
            val sampleRate = (bytes[24].toInt() and 0xFF) or
                    ((bytes[25].toInt() and 0xFF) shl 8) or
                    ((bytes[26].toInt() and 0xFF) shl 16) or
                    ((bytes[27].toInt() and 0xFF) shl 24)
            val bitsPerSample = (bytes[34].toInt() and 0xFF) or ((bytes[35].toInt() and 0xFF) shl 8)
            val dataOffset = 44
            val pcmBytesCount = bytes.size - dataOffset

            val samples: FloatArray
            if (bitsPerSample == 16) {
                val shortCount = pcmBytesCount / 2
                samples = FloatArray(shortCount)
                for (i in 0 until shortCount) {
                    val low = bytes[dataOffset + i * 2].toInt() and 0xFF
                    val high = bytes[dataOffset + i * 2 + 1].toInt()
                    val sample = (high shl 8) or low
                    samples[i] = sample / 32768.0f
                }
            } else {
                return null
            }
            return TtsAudioResult(
                requestId = key,
                samples = samples,
                sampleRate = if (sampleRate in 8000..48000) sampleRate else 22050,
                wavFile = file
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read wav: ${file.name}", e)
            return null
        }
    }

    /**
     * 听写会话结束或离开页面时彻底清理所有临时音频文件
     */
    fun clearAllTempAudioFiles() {
        currentPrefetchJob?.cancel()
        try {
            memoryCache.evictAll()
            if (tempAudioDir.exists()) {
                tempAudioDir.listFiles()?.forEach { f ->
                    try { f.delete() } catch (_: Exception) {}
                }
            }
            Log.i(TAG, "Temp dictation audio files completely cleaned up.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clean up temp audio files", e)
        }
    }
}
