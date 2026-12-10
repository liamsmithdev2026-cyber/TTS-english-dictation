package com.k2fsa.sherpa.onnx.dictation.parser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 今日完成听写标准词单表格导出用例 (ExportDailyTaskTableUseCase)
 * 1. 结构化生成对齐的文本表格 (包含序号、类型、英文单词/短语、标准词性、标准中文释义、历史错情)
 * 2. 附带规范的 AI 批改输出指令模板，供用户连同手写听写照片一键发给外部 AI 批改
 * 3. 支持系统原生 ACTION_SEND 分享面板与本地文档保存
 */
object ExportDailyTaskTableUseCase {
    private const val TAG = "ExportDailyTableUseCase"
    private const val FILE_PROVIDER_AUTHORITY = "com.k2fsa.sherpa.onnx.fileprovider"

    fun getTodayDateString(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }

    fun getDefaultFileName(wordCount: Int): String {
        return "今日完成词单_${getTodayDateString()}_共${wordCount}词.txt"
    }

    /**
     * 构建标准对齐的文本表格 + AI 批改指令
     */
    fun generateTableText(words: List<WordItem>): String {
        val dateStr = getTodayDateString()
        val totalCount = words.size
        val sb = StringBuilder()

        sb.append("# ==========================================\n")
        sb.append("# 📅 今日完成听写标准词单表格 ($dateStr | 共 $totalCount 词)\n")
        sb.append("# ==========================================\n")
        sb.append("序号 | 类型 | 英文单词/短语 | 标准词性 | 标准中文释义 | 历史错情\n")
        sb.append("------------------------------------------------------------------\n")

        words.forEachIndexed { index, item ->
            val seq = index + 1
            val wordText = item.word.trim()
            val isPhrase = wordText.contains(" ")
            val type = if (isPhrase) "[短语]" else "[单词]"

            val extraction = DatabasePosNormalizer.extractAndNormalize(
                word = item.word,
                rawPos = item.pos.ifBlank { item.partOfSpeech },
                rawMeaning = item.meaning
            )

            val stdPos = extraction.pos.ifBlank {
                if (isPhrase) "phr." else "-"
            }
            val stdMeaning = extraction.cleanMeaning.ifBlank { item.meaning ?: "" }.trim()

            val wordErr = if (item.wordErrorCount > 0) item.wordErrorCount else item.errorCount
            val errText = if (isPhrase) {
                "意错:${item.meaningErrorCount}"
            } else {
                "词错:$wordErr 意错:${item.meaningErrorCount} 性错:${item.posErrorCount}"
            }

            sb.append("$seq | $type | $wordText | $stdPos | $stdMeaning | $errText\n")
        }

        sb.append("\n# ==========================================\n")
        sb.append("# 🤖 附：给 AI 的批改输出指令（将手写照片连同此文件发给 AI 即可）\n")
        sb.append("# ==========================================\n")
        sb.append("请严格比对我上传的手写听写照片与上方【今日完成听写标准词单表格】。\n")
        sb.append("批改完成后，请直接输出一个可供下载的 .txt 文件（或纯文本代码块），严格遵守以下格式以便我直接导回 App：\n")
        sb.append("- 单个单词格式：单词|单词对不对/词性|词性对不对/意思|意思对不对\n")
        sb.append("- 英文短语格式（仅判意思）：短语|中文意思|意思对不对\n")
        sb.append("（注：“对不对”请直接填“对”或“错”，不要加序号）\n")

        return sb.toString()
    }

    /**
     * 生成用于分享的临时 .txt 文件
     */
    suspend fun createTempFileForShare(context: Context, words: List<WordItem>): File = withContext(Dispatchers.IO) {
        val shareDir = File(context.cacheDir, "share")
        if (!shareDir.exists()) {
            shareDir.mkdirs()
        }
        val targetFile = File(shareDir, getDefaultFileName(words.size))
        val content = generateTableText(words)

        FileOutputStream(targetFile).use { fos ->
            OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                writer.write(content)
                writer.flush()
            }
        }
        Log.i(TAG, "Created daily task share file at: ${targetFile.absolutePath}, size: ${targetFile.length()}")
        targetFile
    }

    /**
     * 调起系统原生分享面板发给 AI / 微信 / 其他应用
     */
    fun shareTableFile(context: Context, file: File, wordCount: Int) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            FILE_PROVIDER_AUTHORITY,
            file
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "今日完成听写词单表格 (共${wordCount}词)")
            putExtra(
                Intent.EXTRA_TEXT,
                "这是今日完成听写标准词单表格（共 $wordCount 词），附带 AI 批改标准提示词指令，可直接连同手写听写照片发给 AI 批改！"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(shareIntent, "分享今日完成词单表格 (发给 AI / 微信)").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }
}
