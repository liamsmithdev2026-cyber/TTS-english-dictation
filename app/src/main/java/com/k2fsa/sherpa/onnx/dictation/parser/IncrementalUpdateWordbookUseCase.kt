package com.k2fsa.sherpa.onnx.dictation.parser

import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.model.ChapterInfo
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.UUID

data class IncrementalUpdateResult(
    val totalScannedCount: Int,
    val skippedOldCount: Int,
    val addedNewCount: Int,
    val addedChapterNames: List<String> = emptyList()
)

/**
 * 增量去重合并算法用例
 * 支持从本地 TXT 流或剪贴板文本追加新章节/新单词：
 * 1. 扫描输入中的所有章节与词条
 * 2. 匹配已有老词 (word.trim().lowercase())：保留学习进度/连对/错误记录，静默补齐缺失释义、音标与多词性
 * 3. 针对纯新词：以 studyStatus = 0 未学习状态追加到对应章节，并同步追加新章节到词书目录
 */
object IncrementalUpdateWordbookUseCase {

    suspend fun execute(
        repository: WordbookRepository,
        wordbookId: String,
        inputStream: InputStream
    ): IncrementalUpdateResult = withContext(Dispatchers.IO) {
        val text = TxtWordbookParser.readTextSmart(inputStream)
        executeText(repository, wordbookId, text)
    }

    suspend fun executeText(
        repository: WordbookRepository,
        wordbookId: String,
        rawText: String
    ): IncrementalUpdateResult = withContext(Dispatchers.IO) {
        val existingWords = repository.getWords(wordbookId).toMutableList()
        val allWordbooks = repository.wordbooksFlow.value
        val wordbook = allWordbooks.find { it.id == wordbookId }
            ?: throw IllegalArgumentException("未找到词书: $wordbookId")

        // 1. 解析输入的文本
        val parsed = TxtWordbookParser.parseText(wordbook.title, rawText, wordbook.coverUri)
        val newParsedItems = parsed.words
        val totalScanned = newParsedItems.size

        // 2. 老词快速映射
        val existingWordMap = existingWords.associateBy { it.word.trim().lowercase() }.toMutableMap()
        var skippedCount = 0
        var addedCount = 0

        // 维护章节名 -> 章节对象映射 (同时兼容已有词条里出现过但元信息遗漏的章节)
        val chapterMap = linkedMapOf<String, ChapterInfo>()
        for (ch in (wordbook.chapters ?: emptyList())) {
            val cleanName = ch.name.trim()
            if (cleanName.isNotBlank() && !chapterMap.containsKey(cleanName)) {
                chapterMap[cleanName] = ch
            }
        }
        for (w in existingWords) {
            val cleanName = w.chapterName.trim()
            if (cleanName.isNotBlank() && !chapterMap.containsKey(cleanName)) {
                chapterMap[cleanName] = ChapterInfo(
                    id = w.chapterId.ifBlank { UUID.randomUUID().toString() },
                    name = cleanName,
                    wordCount = 0,
                    learnedCount = 0
                )
            }
        }

        val addedChapterNames = mutableListOf<String>()

        for (newItem in newParsedItems) {
            val key = newItem.word.trim().lowercase()
            if (key.isBlank()) continue

            val existingItem = existingWordMap[key]
            if (existingItem != null) {
                // 已存在的老词：保留学习进度，静默补充缺失释义、音标与多词性
                skippedCount++
                var needUpdate = false
                var updatedItem = existingItem

                val incomingPos = newItem.pos.ifBlank { newItem.partOfSpeech }
                val merged = DatabasePosNormalizer.mergePosAndMeaning(
                    word = existingItem.word,
                    existingPos = existingItem.pos.ifBlank { existingItem.partOfSpeech },
                    existingMeaning = existingItem.meaning,
                    incomingPos = incomingPos,
                    incomingMeaning = newItem.meaning
                )

                val newPhonetic = if (existingItem.phonetic.isBlank() && newItem.phonetic.isNotBlank()) {
                    newItem.phonetic
                } else existingItem.phonetic

                if (merged.pos != existingItem.pos.ifBlank { existingItem.partOfSpeech } ||
                    merged.cleanMeaning != existingItem.meaning ||
                    newPhonetic != existingItem.phonetic
                ) {
                    updatedItem = existingItem.copy(
                        pos = merged.pos,
                        partOfSpeech = merged.pos,
                        meaning = merged.cleanMeaning,
                        phonetic = newPhonetic
                    )
                    needUpdate = true
                }

                if (needUpdate) {
                    val normalizedExisting = DatabasePosNormalizer.normalizeWordItem(updatedItem, dbLookupFallback = true)
                    val idx = existingWords.indexOfFirst { it.id == existingItem.id }
                    if (idx != -1) {
                        existingWords[idx] = normalizedExisting
                        existingWordMap[key] = normalizedExisting
                    }
                }
            } else {
                // 纯新词：提取或创建章节，并强制执行多词性与离线词库兜底规范化
                addedCount++
                val chName = newItem.chapterName.ifBlank { "Chapter 1" }.trim()
                val targetChapter = chapterMap.getOrPut(chName) {
                    addedChapterNames.add(chName)
                    ChapterInfo(
                        id = UUID.randomUUID().toString(),
                        name = chName,
                        wordCount = 0,
                        learnedCount = 0
                    )
                }

                val normalizedNew = DatabasePosNormalizer.normalizeWordItem(newItem, dbLookupFallback = true)
                val baseNewWord = normalizedNew.copy(
                    id = UUID.randomUUID().toString(),
                    chapterId = targetChapter.id,
                    chapterName = targetChapter.name,
                    studyStatus = 0,
                    ebbinghausStage = 0,
                    lastStudiedTime = 0L,
                    errorCount = 0
                )
                val wordToAdd = repository.integrateWordWithDb(baseNewWord)
                existingWords.add(wordToAdd)
                existingWordMap[key] = wordToAdd
            }
        }

        // 3. 将合并后的词条全量保存，WordbookRepository.updateWordbookProgress 会同步写入所有新章节
        repository.batchUpdateWords(wordbookId, existingWords)

        IncrementalUpdateResult(
            totalScannedCount = totalScanned,
            skippedOldCount = skippedCount,
            addedNewCount = addedCount,
            addedChapterNames = addedChapterNames
        )
    }
}
