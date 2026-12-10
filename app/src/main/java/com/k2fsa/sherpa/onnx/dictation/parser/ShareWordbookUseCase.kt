package com.k2fsa.sherpa.onnx.dictation.parser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

/**
 * 单词本分享用例 (ShareWordbookUseCase)
 * 将当前词书完整导出为标准可导入 TXT 格式，并通过系统原生 ACTION_SEND 调起分享面板发给好友
 */
object ShareWordbookUseCase {
    private const val TAG = "ShareWordbookUseCase"
    private const val FILE_PROVIDER_AUTHORITY = "com.k2fsa.sherpa.onnx.fileprovider"

    /**
     * 将当前词书完整格式化并生成到 cacheDir/share/ 目录下
     * 格式规则：
     * # 章节名
     * 单词|词性 中文意思
     */
    suspend fun exportForSharing(
        context: Context,
        repository: WordbookRepository,
        wordbook: Wordbook
    ): File = withContext(Dispatchers.IO) {
        val allWords = repository.getWords(wordbook.id)
        val shareDir = File(context.cacheDir, "share")
        if (!shareDir.exists()) {
            shareDir.mkdirs()
        }

        val sanitizedTitle = wordbook.title.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().ifBlank { "词书分享" }
        val targetFile = File(shareDir, "$sanitizedTitle.txt")

        val sb = StringBuilder()
        sb.append("// ========================================================\n")
        sb.append("// 《${wordbook.title}》\n")
        sb.append("// 包含 ${allWords.size} 词条，支持在 Antigravity 英语听写中一键导入学习\n")
        sb.append("// ========================================================\n\n")

        // 优先按照词书定义章节顺序导出，若无章节信息则按章节名分组
        val chapters = wordbook.chapters ?: emptyList()
        if (chapters.isNotEmpty()) {
            val wordsByChapterId = allWords.groupBy { it.chapterId }
            for (ch in chapters) {
                val chapterWords = wordsByChapterId[ch.id] ?: emptyList()
                if (chapterWords.isEmpty()) continue
                sb.append("# ${ch.name}\n")
                for (item in chapterWords) {
                    val word = item.word.trim()
                    val pos = (item.pos ?: item.partOfSpeech ?: "").trim()
                    val meaning = (item.meaning ?: "").trim()
                    val posPrefix = if (pos.isNotBlank()) "$pos " else ""
                    sb.append("$word|$posPrefix$meaning\n")
                }
                sb.append("\n")
            }
            // 兜底：处理未匹配到章节的孤立词条
            val unassigned = allWords.filter { w -> chapters.none { it.id == w.chapterId } }
            if (unassigned.isNotEmpty()) {
                sb.append("# 默认单元\n")
                for (item in unassigned) {
                    val word = item.word.trim()
                    val pos = (item.pos ?: item.partOfSpeech ?: "").trim()
                    val meaning = (item.meaning ?: "").trim()
                    val posPrefix = if (pos.isNotBlank()) "$pos " else ""
                    sb.append("$word|$posPrefix$meaning\n")
                }
                sb.append("\n")
            }
        } else {
            val wordsByChapterName = allWords.groupBy { it.chapterName.ifBlank { "默认章节" } }
            for ((chName, chapterWords) in wordsByChapterName) {
                sb.append("# $chName\n")
                for (item in chapterWords) {
                    val word = item.word.trim()
                    val pos = (item.pos ?: item.partOfSpeech ?: "").trim()
                    val meaning = (item.meaning ?: "").trim()
                    val posPrefix = if (pos.isNotBlank()) "$pos " else ""
                    sb.append("$word|$posPrefix$meaning\n")
                }
                sb.append("\n")
            }
        }

        FileOutputStream(targetFile).use { fos ->
            OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                writer.write(sb.toString())
                writer.flush()
            }
        }

        Log.i(TAG, "Exported share wordbook txt to ${targetFile.absolutePath}, bytes: ${targetFile.length()}")
        targetFile
    }

    /**
     * 调起系统原生分享面板发给好友 (微信/QQ/Telegram/蓝牙/系统分享等)
     */
    fun invokeSystemShare(context: Context, file: File, wordbookTitle: String) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            FILE_PROVIDER_AUTHORITY,
            file
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "分享单词本《$wordbookTitle》")
            putExtra(Intent.EXTRA_TEXT, "这是来自 Antigravity 英语听写的词书《$wordbookTitle》，可在 App 内一键导入！")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(shareIntent, "分享单词本《$wordbookTitle》给好友").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }
}
