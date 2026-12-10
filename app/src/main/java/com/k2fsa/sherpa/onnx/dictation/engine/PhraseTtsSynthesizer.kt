package com.k2fsa.sherpa.onnx.dictation.engine

import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineTts
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 工业级【短语专属零吞音合成引擎】 (PhraseTtsSynthesizer)
 * 优化版：
 * 1. 发音级词元化替换 (one's -> ones/his, sb./sth. 展开, 冠词 a 弱读保护)
 * 2. 整句合成优先（句末加句号引导避免 Early EOS）+ 先裁静音再做有效区间尾段能量检测（消除误判回退）
 * 3. 意群分组拼接兜底（2~3 词一组，将 N 次推理压缩至 ceil(N/2) 次），仅在分组仍失败时退化到单词级
 * 4. 100% 本地离线合成，零网络依赖，兼顾流畅度与低延迟
 */
object PhraseTtsSynthesizer {
    private const val TAG = "PhraseTtsSynthesizer"

    /**
     * 将输入短语预处理为最适合 TTS 词表识别的标准字符串
     */
    fun preparePhraseString(rawPhrase: String): String {
        var text = rawPhrase
            .replace("’", "'")
            .replace("‘", "'")
            .replace("`", "'")
            .replace(Regex("[\\u200B-\\u200D\\uFEFF\\u00A0\\u3000\\r\\n\\t]+"), " ")
            .trim()

        text = text.replace("(", " ").replace(")", " ")
            .replace("[", " ").replace("]", " ")
            .replace("...", " ").replace("…", " ")

        // 精准缩写展开与代词归一化
        text = text
            .replace(Regex("\\bsb\\.'s\\b", RegexOption.IGNORE_CASE), "somebody's")
            .replace(Regex("\\bsb's\\b", RegexOption.IGNORE_CASE), "somebody's")
            .replace(Regex("\\bone's\\b", RegexOption.IGNORE_CASE), "ones")
            .replace(Regex("\\bsb\\.\\b", RegexOption.IGNORE_CASE), "somebody")
            .replace(Regex("\\bsb\\b", RegexOption.IGNORE_CASE), "somebody")
            .replace(Regex("\\bsth\\.\\b", RegexOption.IGNORE_CASE), "something")
            .replace(Regex("\\bsth\\b", RegexOption.IGNORE_CASE), "something")
            .replace(Regex("\\bswh\\.\\b", RegexOption.IGNORE_CASE), "somewhere")
            .replace(Regex("\\bswh\\b", RegexOption.IGNORE_CASE), "somewhere")
            .replace(Regex("\\bdo\\.\\b", RegexOption.IGNORE_CASE), "do")

        // 移除多余标点符号
        text = text.replace(Regex("[.,!?;:\"/\\\\|_\\-]+"), " ")
        text = text.replace(Regex("\\s+"), " ").trim().lowercase()
        return text
    }

    /**
     * 关键校验：先定位有效发声区间 [firstActive..lastActive]，再检查波形是否完整
     * 1. 有效发声物理时长必须大于 (wordCount * 0.14 秒)（兼容短功能词如 a/in/to）
     * 2. 峰值幅度 > 0.03f
     * 3. 在有效发声区间的后 30% 检测声学能量，避免尾部自带静音导致的误判
     */
    fun isWaveformComplete(
        samples: FloatArray?,
        sr: Int,
        wordCount: Int,
        expectedCharCount: Int = 0
    ): Boolean {
        if (samples == null || samples.isEmpty() || sr <= 0) return false

        val noiseGate = 0.012f
        var firstActive = -1
        var lastActive = -1
        var maxPeak = 0f

        for (i in samples.indices) {
            val a = abs(samples[i])
            if (a > maxPeak) maxPeak = a
            if (a > noiseGate) {
                if (firstActive < 0) firstActive = i
                lastActive = i
            }
        }

        if (maxPeak < 0.03f || firstActive < 0 || lastActive <= firstActive) return false

        val activeLength = lastActive - firstActive + 1
        // 1. 有效发声时长门槛 (按词数与总字母长度双维度卡控，防止 "in instalments" 丢掉长词只剩 "in" 时误判通过)
        val minByWords = wordCount * 0.14 * sr
        val minByChars = expectedCharCount * 0.028 * sr
        val minRequiredSamples = maxOf(minByWords, minByChars).toInt()
        if (activeLength < minRequiredSamples) {
            Log.w(TAG, "波形完整性检查失败: 有效采样数 $activeLength 小于门槛 $minRequiredSamples (短语共 $wordCount 词, $expectedCharCount 字符)")
            return false
        }

        // 2. 在有效发声区间的最后 30% 检查声学能量
        val tailStart = firstActive + (activeLength * 0.70).toInt()
        var activeTailSamples = 0
        var tailSumSquares = 0.0
        val tailLength = lastActive - tailStart + 1

        if (tailLength > 0) {
            for (i in tailStart..lastActive) {
                val a = abs(samples[i])
                if (a > 0.012f) activeTailSamples++
                tailSumSquares += a * a
            }
            val tailRms = sqrt(tailSumSquares / tailLength)

            if (activeTailSamples < 60 || tailRms < 0.004) {
                Log.w(TAG, "波形完整性检查失败: 有效尾段能量不足 (activeSamples=$activeTailSamples, tailRms=$tailRms)")
                return false
            }
        }

        return true
    }

    /**
     * 将短语拆分为可发音的词元块
     * 核心映射：不定冠词 'a' 映射为 'uh' (schwa /ə/ 或 /ʌ/)，杜绝机械大写字母 A
     */
    fun splitIntoPronounceableChunks(cleanPhrase: String): List<String> {
        val rawWords = cleanPhrase.split(Regex("\\s+")).filter { it.isNotBlank() }
        val chunks = mutableListOf<String>()

        for (word in rawWords) {
            val mapped = when (word) {
                "a" -> "uh"
                "ones" -> "ones"
                "somebody's" -> "somebody"
                "sb" -> "somebody"
                "sth" -> "something"
                else -> TtsTextNormalizer.convertUkToUs(word) ?: word
            }
            chunks.add(mapped)
        }
        return chunks
    }

    /**
     * 将词元列表按意群（默认 2 词一组，末组若剩 1 词且前面可合并则适度平衡）合并，大幅减少推理次数
     */
    private fun groupChunksIntoProsodyUnits(chunks: List<String>, groupSize: Int = 2): List<List<String>> {
        if (chunks.size <= 2) return listOf(chunks)
        val units = mutableListOf<List<String>>()
        var idx = 0
        while (idx < chunks.size) {
            val remaining = chunks.size - idx
            val take = if (remaining == 3) 3 else minOf(groupSize, remaining)
            units.add(chunks.subList(idx, idx + take))
            idx += take
        }
        return units
    }

    /**
     * 剪切首尾死静音，同时在起音和收音处保留自然呼吸垫
     */
    fun trimDeadSilenceKeepBreath(raw: FloatArray, sr: Int): FloatArray {
        if (raw.isEmpty() || sr <= 0) return raw
        val noiseGate = 0.015f
        val firstActive = raw.indexOfFirst { abs(it) > noiseGate }
        val lastActive = raw.indexOfLast { abs(it) > noiseGate }

        if (firstActive < 0 || lastActive <= firstActive) return raw

        val leadPad = (sr * 0.015).toInt()
        val start = (firstActive - leadPad).coerceAtLeast(0)

        val tailPad = (sr * 0.015).toInt()
        val end = (lastActive + tailPad).coerceAtMost(raw.size - 1)

        val trimmedSize = end - start + 1
        val result = FloatArray(trimmedSize)
        System.arraycopy(raw, start, result, 0, trimmedSize)
        return result
    }

    private fun synthesizeSingleChunkWithFallback(
        tts: OfflineTts,
        chunk: String,
        sid: Int,
        speed: Float,
        srHint: Int
    ): Pair<FloatArray, Int>? {
        var chunkAudio = runCatching {
            tts.generate(text = chunk, sid = sid, speed = speed)
        }.getOrNull()

        val sr = chunkAudio?.sampleRate ?: srHint
        if (chunkAudio == null || chunkAudio.samples.size < (sr * 0.08).toInt() ||
            !AudioSignalProcessor.isLocalModelAudioPlayable(chunkAudio.samples, chunkAudio.sampleRate)
        ) {
            val fallbackCandidates = mutableListOf<String>()
            if (chunk == "ones") {
                fallbackCandidates.add("one")
                fallbackCandidates.add("his")
            } else if (chunk == "uh") {
                // 严禁在此添加 "a" 作为兜底候选词，否则回退时会被读成字母 "A" (/eɪ/)！
            } else if (chunk.endsWith("s") && chunk.length > 2) {
                fallbackCandidates.add(chunk.dropLast(1))
            }
            TtsTextNormalizer.convertUkToUs(chunk)?.let { fallbackCandidates.add(it) }

            for (fb in fallbackCandidates.distinct()) {
                val fa = runCatching {
                    tts.generate(text = fb, sid = sid, speed = speed)
                }.getOrNull()
                if (fa != null && fa.samples.isNotEmpty() &&
                    AudioSignalProcessor.isLocalModelAudioPlayable(fa.samples, fa.sampleRate)
                ) {
                    chunkAudio = fa
                    break
                }
            }
        }

        return if (chunkAudio != null && chunkAudio.samples.isNotEmpty()) {
            Pair(chunkAudio.samples, chunkAudio.sampleRate)
        } else {
            null
        }
    }

    private fun isChunkCovered(chunk: String, isTokenInLexicon: (String) -> Boolean): Boolean {
        val clean = chunk.trim('.', ',', ';', '!', '?', ':', ' ').lowercase()
        if (clean.isBlank()) return true
        if (clean == "uh" || clean == "ones") return true
        if (isTokenInLexicon(clean)) return true
        if (clean.contains("-")) {
            val parts = clean.split("-").filter { it.isNotBlank() }
            if (parts.isNotEmpty() && parts.all { isTokenInLexicon(it) }) return true
        }
        return false
    }

    /**
     * 保证 100% 完整朗读所有词的短语专属合成管道 (整句优先 + 意群分组微间隔拼接)
     */
    fun synthesizePhraseGuaranteed(
        tts: OfflineTts,
        rawPhrase: String,
        sid: Int,
        speed: Float,
        isTokenInLexicon: (String) -> Boolean = { true }
    ): Pair<FloatArray, Int> {
        val cleanPhrase = preparePhraseString(rawPhrase)
        val chunks = splitIntoPronounceableChunks(cleanPhrase)
        val wordCount = chunks.size

        // 检查短语内是否存在 OOV 未收录词（防止 Kokoro 静默跳过生词后仅读出部分词汇并误判通过）
        val missingWords = chunks.filter { !isChunkCovered(it, isTokenInLexicon) }
        if (missingWords.isNotEmpty()) {
            Log.w(TAG, "短语包含本地词典未收录词汇 ${missingWords.joinToString()}，交由外部保底完整朗读: '$cleanPhrase'")
            throw RuntimeException("短语存在 OOV 词汇: ${missingWords.joinToString()}")
        }

        // =========================================================================
        // 第一步：整句优先尝试 (采用弱读替换后的句子 + 句末加句号，彻底杜绝孤立/句首 'a' 读成字母 'A' (/eɪ/))
        // =========================================================================
        val pronounceablePhrase = chunks.joinToString(" ")
        val totalChars = chunks.sumOf { it.length }
        val sentencePrompt = if (pronounceablePhrase.endsWith(".")) pronounceablePhrase else "$pronounceablePhrase."
        val fullAudio = runCatching {
            tts.generate(text = sentencePrompt, sid = sid, speed = speed)
        }.getOrNull()

        val sr = fullAudio?.sampleRate ?: 22050

        if (fullAudio != null && isWaveformComplete(fullAudio.samples, sr, wordCount, totalChars)) {
            val trimmed = trimDeadSilenceKeepBreath(fullAudio.samples, sr)
            val headPad = FloatArray((sr * 0.020).toInt()) { 0f }
            val tailPad = FloatArray((sr * 0.060).toInt()) { 0f }
            val finalSamples = FloatArray(headPad.size + trimmed.size + tailPad.size)
            System.arraycopy(headPad, 0, finalSamples, 0, headPad.size)
            System.arraycopy(trimmed, 0, finalSamples, headPad.size, trimmed.size)
            System.arraycopy(tailPad, 0, finalSamples, headPad.size + trimmed.size, tailPad.size)
            Log.i(TAG, "✅ 短语整句一次性合成完整: '$cleanPhrase' (共 $wordCount 词, 采样点: ${finalSamples.size}, 采样率: $sr)")
            return Pair(finalSamples, sr)
        }

        // =========================================================================
        // 第二步：短语专属兜底 —— 意群分组微间隔拼接器 (2~3 词一组，减少推理次数)
        // =========================================================================
        Log.w(TAG, "⚠️ 短语整句合成检测到截断/吞词: '$cleanPhrase'，启动意群分组拼接器...")
        val prosodyUnits = groupChunksIntoProsodyUnits(chunks, groupSize = 2)

        val stitchedList = ArrayList<FloatArray>()
        val headPad = FloatArray((sr * 0.020).toInt()) { 0f }
        stitchedList.add(headPad)
        val gapSilence = FloatArray((sr * 0.015).toInt()) { 0f }

        var finalSr = sr

        for (uIdx in prosodyUnits.indices) {
            val unitWords = prosodyUnits[uIdx]
            val unitText = unitWords.joinToString(" ") + "."
            val unitAudio = if (unitWords.size > 1) {
                runCatching { tts.generate(text = unitText, sid = sid, speed = speed) }.getOrNull()
            } else null

            val unitCharCount = unitWords.sumOf { it.length }
            if (unitAudio != null && isWaveformComplete(unitAudio.samples, unitAudio.sampleRate, unitWords.size, unitCharCount)) {
                finalSr = unitAudio.sampleRate
                val trimmed = trimDeadSilenceKeepBreath(unitAudio.samples, finalSr)
                if (trimmed.isNotEmpty()) {
                    stitchedList.add(trimmed)
                    if (uIdx < prosodyUnits.size - 1) {
                        stitchedList.add(gapSilence)
                    }
                }
            } else {
                // 仅对该意群内的词退化为单词级拼接
                for (wIdx in unitWords.indices) {
                    val res = synthesizeSingleChunkWithFallback(tts, unitWords[wIdx], sid, speed, finalSr)
                    if (res != null) {
                        finalSr = res.second
                        val trimmed = trimDeadSilenceKeepBreath(res.first, finalSr)
                        if (trimmed.isNotEmpty()) {
                            stitchedList.add(trimmed)
                            val isVeryLast = (uIdx == prosodyUnits.size - 1) && (wIdx == unitWords.size - 1)
                            if (!isVeryLast) {
                                stitchedList.add(gapSilence)
                            }
                        }
                    } else {
                        Log.w(TAG, "意群拼接器: 词元 '${unitWords[wIdx]}' 合成失败，交由系统兜底引擎完整朗读")
                        throw RuntimeException("短语词元合成不完整: ${unitWords[wIdx]}")
                    }
                }
            }
        }

        if (stitchedList.size > 1) {
            val tailPad = FloatArray((finalSr * 0.060).toInt()) { 0f }
            stitchedList.add(tailPad)

            val totalSize = stitchedList.sumOf { it.size }
            val finalSamples = FloatArray(totalSize)
            var destPos = 0
            for (arr in stitchedList) {
                System.arraycopy(arr, 0, finalSamples, destPos, arr.size)
                destPos += arr.size
            }
            Log.i(TAG, "✅ 短语意群拼接完成: '$cleanPhrase' (共 ${prosodyUnits.size} 组, 采样点: $totalSize, 采样率: $finalSr)")
            return Pair(finalSamples, finalSr)
        }

        throw RuntimeException("短语专属合成未产出有效音频: $rawPhrase")
    }
}

