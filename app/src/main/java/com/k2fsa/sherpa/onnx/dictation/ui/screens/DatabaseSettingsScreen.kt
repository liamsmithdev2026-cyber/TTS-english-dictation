package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.engine.AiJsonlImportSummary
import com.k2fsa.sherpa.onnx.dictation.engine.AiWordRelationRecord
import com.k2fsa.sherpa.onnx.dictation.engine.AiWordRelationsCodec
import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.engine.DbFieldMapping
import com.k2fsa.sherpa.onnx.dictation.engine.DbTableSchema
import com.k2fsa.sherpa.onnx.dictation.engine.ExternalDbMounter
import com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine
import com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEntry
import com.k2fsa.sherpa.onnx.dictation.engine.MdxDictionaryImporter
import com.k2fsa.sherpa.onnx.dictation.engine.WeightedEbbinghausCalculator
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialCard
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialDatabaseIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialGoldOutlineButton
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialOatButton
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialObsidianButton
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSubScreenHeader
import com.k2fsa.sherpa.onnx.dictation.ui.components.ObsidianBannerCard
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialEmerald
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialEmeraldBright
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDarkMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSurfaceDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialTerracotta
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.SuccessGreen
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGold
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldLight
import java.text.NumberFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DatabaseSettingsScreen(
    repository: WordbookRepository? = null,
    onBack: () -> Unit
) {
    BackHandler {
        onBack()
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val actualRepo = repository ?: remember { WordbookRepository(context) }

    // 数据库统计状态
    val dbStats by LexiconSqliteEngine.dbStatsFlow.collectAsState()

    // 维护操作中状态
    var isMaintenanceRunning by remember { mutableStateOf(false) }
    var maintenanceActionName by remember { mutableStateOf("") }

    // MDX 导入状态
    var isMdxImporting by remember { mutableStateOf(false) }
    var mdxStatusText by remember { mutableStateOf("") }
    var mdxProgressVal by remember { mutableStateOf(0) }

    // 外部 DB 挂载与映射状态
    var mountedDbFile by remember { mutableStateOf<File?>(null) }
    var detectedSchemas by remember { mutableStateOf<List<DbTableSchema>>(emptyList()) }
    var selectedSchemaIndex by remember { mutableStateOf(0) }
    var currentMapping by remember { mutableStateOf(DbFieldMapping()) }
    var isDbImporting by remember { mutableStateOf(false) }
    var dbImportStatusText by remember { mutableStateOf("") }
    var dbImportProgress by remember { mutableStateOf(Pair(0, 0)) }

    // 确认替换数据库弹窗
    var pendingReplaceUri by remember { mutableStateOf<Uri?>(null) }

    // 毫秒级查词测试框状态 (全字段透视)
    var testQueryInput by remember { mutableStateOf("climate") }
    var testQueryResult by remember { mutableStateOf<LexiconSqliteEntry?>(null) }
    var testWordbookResult by remember { mutableStateOf<Pair<Wordbook, WordItem>?>(null) }
    var testLatencyMicros by remember { mutableStateOf<Long?>(null) }
    var hasSearched by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }

    // 全库词性扫描诊断状态
    var isScanningPos by remember { mutableStateOf(false) }
    var posScanStats by remember { mutableStateOf<DatabasePosNormalizer.PosScanStats?>(null) }

    // 全库词性重整状态
    var isNormalizing by remember { mutableStateOf(false) }
    var normalizationReport by remember { mutableStateOf<DatabasePosNormalizer.NormalizationReport?>(null) }

    // DB <-> 在学词书学习状态与熟词终检整合报告
    var isReconcilingDb by remember { mutableStateOf(false) }
    var dbReconcileReport by remember { mutableStateOf<com.k2fsa.sherpa.onnx.dictation.repository.DbReconcileReport?>(null) }

    // 毫秒级校验额外展示 AI 精校关系记录
    var testAiRelationResult by remember { mutableStateOf<AiWordRelationRecord?>(null) }

    // AI 词族与同义词 JSONL 精校中心状态
    val allWordbooks by actualRepo.wordbooksFlow.collectAsState()
    val currentWordbook by actualRepo.currentWordbookFlow.collectAsState()
    val aiRelationsVersion by LexiconSqliteEngine.aiRelationsVersionFlow.collectAsState()

    var aiScopeBookId by remember { mutableStateOf(currentWordbook?.id ?: "__ALL__") }
    var aiScopeDropdownOpen by remember { mutableStateOf(false) }
    var aiBatchSize by remember { mutableStateOf(40) }
    var aiScopedWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var aiVerifiedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var aiLastCopiedBatch by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var isAiImporting by remember { mutableStateOf(false) }
    var aiImportSummary by remember { mutableStateOf<AiJsonlImportSummary?>(null) }
    var showAiPendingPreview by remember { mutableStateOf(false) }

    // 初始化时刷新数据库统计
    LaunchedEffect(Unit) {
        LexiconSqliteEngine.refreshDbStats(context)
    }

    // 确保词书切换或删除后作用域合法
    LaunchedEffect(allWordbooks, currentWordbook?.id) {
        if (aiScopeBookId != "__ALL__" && allWordbooks.none { it.id == aiScopeBookId }) {
            aiScopeBookId = currentWordbook?.id ?: "__ALL__"
        }
    }

    // 实时同步全库已精校 Key 与选定范围待校验单词（仅单词、不含空格短语，按原书顺序去重）
    LaunchedEffect(aiScopeBookId, allWordbooks, aiRelationsVersion) {
        val verified = LexiconSqliteEngine.getAllVerifiedAiRelationKeys()
        val scoped = withContext(Dispatchers.IO) {
            val targetBooks = if (aiScopeBookId == "__ALL__") {
                allWordbooks
            } else {
                allWordbooks.filter { it.id == aiScopeBookId }
            }
            val map = LinkedHashMap<String, WordItem>()
            for (wb in targetBooks) {
                val words = runCatching { actualRepo.getWords(wb.id) }.getOrDefault(emptyList())
                for (w in words) {
                    val clean = w.word.trim()
                    val lower = clean.lowercase(Locale.US)
                    if (lower.length < 2 || lower.contains(" ")) continue
                    if (!map.containsKey(lower)) {
                        map[lower] = w
                    }
                }
            }
            map.values.toList()
        }
        aiVerifiedKeys = verified
        aiScopedWords = scoped
    }

    val verifiedAiWords = remember(aiScopedWords, aiVerifiedKeys) {
        aiScopedWords.filter { it.word.trim().lowercase(Locale.US) in aiVerifiedKeys }
    }
    val pendingAiWords = remember(aiScopedWords, aiVerifiedKeys) {
        aiScopedWords.filter { it.word.trim().lowercase(Locale.US) !in aiVerifiedKeys }
    }

    fun copyTextToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    suspend fun importAiJsonlRawText(rawText: String) {
        val parseRes = withContext(Dispatchers.IO) {
            AiWordRelationsCodec.parseJsonlOrJsonText(rawText)
        }
        if (parseRes.records.isEmpty()) {
            aiImportSummary = AiJsonlImportSummary(
                importedCount = 0,
                newlyAddedCount = 0,
                overwrittenCount = 0,
                skippedLineCount = parseRes.skippedLineCount,
                orphanParentFixedCount = 0,
                missingFromLastBatch = emptyList(),
                errorSamples = parseRes.errorSamples.ifEmpty { listOf("未解析到任何有效词条") }
            )
            Toast.makeText(context, "未解析到合法 JSONL 记录，请检查格式", Toast.LENGTH_LONG).show()
            return
        }
        val (added, overwritten) = LexiconSqliteEngine.upsertAiWordRelationsBatch(parseRes.records)
        val importedLowerSet = parseRes.records.mapTo(HashSet()) { it.wordLower }
        val missing = if (aiLastCopiedBatch.isNotEmpty()) {
            aiLastCopiedBatch
                .map { it.word.trim() }
                .filter { it.lowercase(Locale.US) !in importedLowerSet }
                .distinctBy { it.lowercase(Locale.US) }
        } else {
            emptyList()
        }
        aiImportSummary = AiJsonlImportSummary(
            importedCount = parseRes.records.size,
            newlyAddedCount = added,
            overwrittenCount = overwritten,
            skippedLineCount = parseRes.skippedLineCount,
            orphanParentFixedCount = parseRes.orphanParentFixedCount,
            missingFromLastBatch = missing,
            errorSamples = parseRes.errorSamples
        )
        val missHint = if (missing.isNotEmpty()) "，漏回 ${missing.size} 词" else ""
        Toast.makeText(
            context,
            "导入成功：${parseRes.records.size} 词（新增 $added · 覆盖 $overwritten$missHint）",
            Toast.LENGTH_LONG
        ).show()
    }

    // 任意纯文本文件导入 JSONL/JSON Launcher（不锁扩展名，内部二进制防呆检测）
    val aiJsonlFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null && !isAiImporting) {
            isAiImporting = true
            scope.launch {
                try {
                    val bytes = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    } ?: throw IllegalStateException("无法读取所选文件")
                    val decoded = AiWordRelationsCodec.decodeTextBytesSafely(bytes).getOrThrow()
                    importAiJsonlRawText(decoded)
                } catch (e: Exception) {
                    Toast.makeText(context, "文件导入失败: ${e.message}", Toast.LENGTH_LONG).show()
                } finally {
                    isAiImporting = false
                }
            }
        }
    }

    // 导出全库 AI 精校结果 .jsonl 备份
    val aiExportJsonlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                try {
                    val content = LexiconSqliteEngine.exportAllAiWordRelationsAsJsonl()
                    if (content.isBlank()) {
                        Toast.makeText(context, "暂无可导出的 AI 精校记录", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(content.toByteArray(Charsets.UTF_8))
                        }
                    }
                    Toast.makeText(context, "已导出 ${aiVerifiedKeys.size} 词 JSONL 备份！", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, "导出失败: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // 1. MDX 文件选择器
    val mdxFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            isMdxImporting = true
            mdxStatusText = "准备解析 MDX 文件..."
            scope.launch {
                val res = MdxDictionaryImporter.importMdx(
                    context = context,
                    uri = uri,
                    onProgress = { progress ->
                        mdxStatusText = "${progress.stage} (${progress.current} 条)"
                        mdxProgressVal = progress.current
                    }
                )
                isMdxImporting = false
                res.fold(
                    onSuccess = { summary ->
                        Toast.makeText(
                            context,
                            "MDX 导入成功！共录入 ${summary.totalProcessed} 词条 (耗时 ${summary.durationMs}ms)",
                            Toast.LENGTH_LONG
                        ).show()
                        scope.launch {
                            try {
                                DatabasePosNormalizer.rebuildAndNormalizeAllPos(context, actualRepo)
                            } catch (_: Exception) {}
                        }
                    },
                    onFailure = { err ->
                        Toast.makeText(context, "MDX 导入失败: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                )
            }
        }
    }

    // 2. 外部 SQLite .db 文件选择器
    val extDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = ExternalDbMounter.inspectDatabase(context, uri)
                res.fold(
                    onSuccess = { (file, schemas) ->
                        mountedDbFile = file
                        detectedSchemas = schemas
                        selectedSchemaIndex = 0
                        if (schemas.isNotEmpty()) {
                            currentMapping = ExternalDbMounter.autoDetectMapping(schemas[0].columns)
                        }
                        Toast.makeText(context, "成功读取外部数据库，共发现 ${schemas.size} 张数据表", Toast.LENGTH_SHORT).show()
                    },
                    onFailure = { err ->
                        Toast.makeText(context, "读取外部数据库失败: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                )
            }
        }
    }

    // 3. 导出整个 master.db 文件
    val exportDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-sqlite3")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        val res = LexiconSqliteEngine.exportDatabase(context, output)
                        if (res.isSuccess) {
                            Toast.makeText(context, "数据库已成功导出到指定文件！", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "导出失败: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "导出异常: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // 4. 替换 master.db 文件
    val replaceDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingReplaceUri = uri
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 顶部导航栏
            item {
                EditorialSubScreenHeader(
                    title = "词典与数据库设置",
                    subtitle = "SQLite 原生双表内核 · AI JSONL 精校 · 外部 DB / MDX",
                    onBack = onBack
                )
            }

            // ==========================================
            // 卡片 1: Obsidian SQLite 引擎看板 (lexicon_master.db)
            // ==========================================
            item {
                ObsidianBannerCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(EditorialEmeraldBright)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "SQLite 引擎看板 (lexicon_master.db)",
                                style = TextStyle(fontFamily = FontFamily.Monospace),
                                color = EditorialInkOnDark,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ObsidianDbStatBox(
                                title = "单词库 (words)",
                                value = NumberFormat.getNumberInstance(Locale.US).format(dbStats.wordsCount),
                                unit = "词",
                                valueColor = WarmGoldLight,
                                subtitle = "COLLATE NOCASE 极速索引",
                                modifier = Modifier.weight(1f)
                            )
                            ObsidianDbStatBox(
                                title = "短语库 (phrases)",
                                value = NumberFormat.getNumberInstance(Locale.US).format(dbStats.phrasesCount),
                                unit = "条",
                                valueColor = EditorialInkOnDark,
                                subtitle = "短语物理隔离表",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = 0.35f))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "物理文件: ${dbStats.dbPath.ifBlank { "lexicon_master.db" }} (${dbStats.formattedSize})",
                                style = TextStyle(fontFamily = FontFamily.Monospace),
                                color = EditorialInkOnDarkMuted,
                                fontSize = 10.5.sp,
                                lineHeight = 15.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.11f))
                                    .clickable(enabled = !isMaintenanceRunning) {
                                        isMaintenanceRunning = true
                                        maintenanceActionName = "正在重建 B-Tree 索引..."
                                        scope.launch {
                                            val res = LexiconSqliteEngine.reindex(context)
                                            isMaintenanceRunning = false
                                            Toast.makeText(
                                                context,
                                                res.getOrDefault("索引重建成功！"),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = WarmGoldLight,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "重建索引 (REINDEX)",
                                    color = EditorialInkOnDark,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.11f))
                                    .clickable(enabled = !isMaintenanceRunning) {
                                        isMaintenanceRunning = true
                                        maintenanceActionName = "正在执行 VACUUM 碎片整理..."
                                        scope.launch {
                                            val res = LexiconSqliteEngine.vacuum(context)
                                            isMaintenanceRunning = false
                                            Toast.makeText(
                                                context,
                                                res.getOrDefault("VACUUM 整理完成！"),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CleaningServices,
                                    contentDescription = null,
                                    tint = EditorialEmeraldBright,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "碎片压缩 (VACUUM)",
                                    color = EditorialInkOnDark,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }

                        if (isMaintenanceRunning) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    color = WarmGoldLight,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = maintenanceActionName, color = WarmGoldLight, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // ===================================================
            // 卡片 2: AI 词族与同义词精校中心 (JSONL)
            // ===================================================
            item {
                val isDark = LocalAppColors.current.isDark
                val scopeLabel = if (aiScopeBookId == "__ALL__") {
                    "全部词书汇总"
                } else {
                    allWordbooks.firstOrNull { it.id == aiScopeBookId }?.title ?: "当前词书"
                }
                val progressRatio = if (aiScopedWords.isNotEmpty()) {
                    (verifiedAiWords.size.toFloat() / aiScopedWords.size.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val progressPercent = String.format(Locale.US, "%.1f", progressRatio * 100f)
                val nextBatchSize = minOf(aiBatchSize, pendingAiWords.size)

                EditorialCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "AI 词族与同义词精校中心 (JSONL)",
                                color = TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(EditorialEmerald.copy(alpha = 0.14f))
                                    .border(1.dp, EditorialEmerald.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "全库已校 ✓ ${aiVerifiedKeys.size} 词",
                                    color = if (isDark) EditorialEmeraldBright else EditorialEmerald,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        Text(
                            text = "按词书顺序抽批复制提示词 → AI 生成 JSONL → 剪贴板或纯文本文件一键覆盖入库（跨词书永久共享，重导即更新）。",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )

                        // 排查范围下拉选择 + 进度条
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(DarkBackground)
                                        .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                                        .clickable { aiScopeDropdownOpen = true }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "范围：$scopeLabel",
                                        color = TextPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = null,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = aiScopeDropdownOpen,
                                    onDismissRequest = { aiScopeDropdownOpen = false },
                                    modifier = Modifier.background(CardBackground)
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "全部词书汇总",
                                                color = if (aiScopeBookId == "__ALL__") WarmGold else TextPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = if (aiScopeBookId == "__ALL__") FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        onClick = {
                                            aiScopeBookId = "__ALL__"
                                            aiScopeDropdownOpen = false
                                        }
                                    )
                                    allWordbooks.forEach { wb ->
                                        val isSelected = aiScopeBookId == wb.id
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = wb.title,
                                                    color = if (isSelected) WarmGold else TextPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            onClick = {
                                                aiScopeBookId = wb.id
                                                aiScopeDropdownOpen = false
                                            }
                                        )
                                    }
                                }
                            }

                            LinearProgressIndicator(
                                progress = { progressRatio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = if (isDark) EditorialEmeraldBright else EditorialEmerald,
                                trackColor = CardHighlight
                            )

                            Text(
                                text = "已校验 ✓ ${verifiedAiWords.size} / ${aiScopedWords.size} 词（$progressPercent%） · 待校验 ${pendingAiWords.size} 词",
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        // 每批词数胶囊行
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "批大小",
                                color = TextMuted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            listOf(20, 40, 60, 80).forEach { sizeOption ->
                                val selected = aiBatchSize == sizeOption
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) WarmGold.copy(alpha = 0.20f) else CardHighlight)
                                        .border(
                                            1.dp,
                                            if (selected) WarmGold else CardBorder,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable { aiBatchSize = sizeOption }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = "$sizeOption 词",
                                        color = if (selected) WarmGoldDark else TextSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }

                        // 主按钮 1：一键复制下一批待校验词 + 提示词
                        EditorialOatButton(
                            text = if (nextBatchSize > 0) {
                                "一键复制下一批待校验词 ($nextBatchSize 词) + 提示词"
                            } else {
                                "当前范围已全部校验完毕 ✓"
                            },
                            enabled = nextBatchSize > 0,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val batch = pendingAiWords.take(aiBatchSize)
                                if (batch.isNotEmpty()) {
                                    aiLastCopiedBatch = batch
                                    val prompt = AiWordRelationsCodec.buildPromptForBatch(batch)
                                    copyTextToClipboard("ai_jsonl_batch_prompt", prompt)
                                    Toast.makeText(
                                        context,
                                        "已复制 ${batch.size} 词及 JSONL 提示词，请直接发给 AI",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    tint = if (isDark) WarmGoldLight else WarmGoldDark,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )

                        // 核心双导入按钮行
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            EditorialObsidianButton(
                                text = if (isAiImporting) "导入中..." else "从剪贴板导入",
                                enabled = !isAiImporting,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (isAiImporting) return@EditorialObsidianButton
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clipText = cm?.primaryClip?.takeIf { it.itemCount > 0 }
                                        ?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                    if (clipText.isBlank()) {
                                        Toast.makeText(context, "剪贴板为空，请先复制 AI 返回的 JSONL", Toast.LENGTH_SHORT).show()
                                        return@EditorialObsidianButton
                                    }
                                    isAiImporting = true
                                    scope.launch {
                                        try {
                                            importAiJsonlRawText(clipText)
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "剪贴板导入失败: ${e.message}", Toast.LENGTH_LONG).show()
                                        } finally {
                                            isAiImporting = false
                                        }
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentPaste,
                                        contentDescription = null,
                                        tint = if (isDark) EditorialSurfaceDark else WarmGoldLight,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            )

                            EditorialGoldOutlineButton(
                                text = "导入文本文件",
                                enabled = !isAiImporting,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (!isAiImporting) {
                                        aiJsonlFileLauncher.launch(arrayOf("*/*"))
                                    }
                                }
                            )
                        }

                        Text(
                            text = "支持 .txt / .jsonl / .json / .md 及任意无后缀纯文本（内置二进制防呆拦截）",
                            color = TextMuted,
                            fontSize = 10.5.sp
                        )

                        if (isAiImporting) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = WarmGold,
                                trackColor = CardHighlight
                            )
                        }

                        // 导入结果核对面板
                        aiImportSummary?.let { summary ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(DarkBackground)
                                    .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (summary.importedCount > 0) {
                                        "✓ 成功入库 ${summary.importedCount} 词（新增 ${summary.newlyAddedCount} · 覆盖 ${summary.overwrittenCount}）"
                                    } else {
                                        "⚠ 本次未入库任何词条"
                                    },
                                    color = if (summary.importedCount > 0) {
                                        if (isDark) EditorialEmeraldBright else EditorialEmerald
                                    } else {
                                        EditorialTerracotta
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "跳过无效行: ${summary.skippedLineCount} · 孤儿父词自动兜底: ${summary.orphanParentFixedCount}",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                if (summary.errorSamples.isNotEmpty()) {
                                    Text(
                                        text = summary.errorSamples.joinToString("\n"),
                                        color = EditorialTerracotta,
                                        fontSize = 10.5.sp,
                                        lineHeight = 14.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                if (summary.missingFromLastBatch.isNotEmpty()) {
                                    HorizontalDivider(color = CardBorder, thickness = 0.7.dp)
                                    Text(
                                        text = "本批 AI 漏回 ${summary.missingFromLastBatch.size} 词：${summary.missingFromLastBatch.joinToString(", ")}",
                                        color = EditorialTerracotta,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    EditorialGoldOutlineButton(
                                        text = "一键复制漏回词重跑 (${summary.missingFromLastBatch.size} 词)",
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = {
                                            val missingSet = summary.missingFromLastBatch
                                                .mapTo(HashSet()) { it.lowercase(Locale.US) }
                                            val missingItems = aiLastCopiedBatch
                                                .filter { it.word.trim().lowercase(Locale.US) in missingSet }
                                                .ifEmpty {
                                                    summary.missingFromLastBatch.map { w ->
                                                        WordItem(id = "miss_$w", word = w)
                                                    }
                                                }
                                            aiLastCopiedBatch = missingItems
                                            copyTextToClipboard(
                                                "ai_jsonl_missing_prompt",
                                                AiWordRelationsCodec.buildPromptForBatch(missingItems)
                                            )
                                            Toast.makeText(
                                                context,
                                                "已复制 ${missingItems.size} 个漏回词重跑提示词",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    )
                                }
                            }
                        }

                        // 底部轻辅助栏
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (showAiPendingPreview) {
                                    "收起未校验词 ▲"
                                } else {
                                    "查看未校验词 (${pendingAiWords.size}) ▼"
                                },
                                color = WarmGoldDark,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showAiPendingPreview = !showAiPendingPreview }
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                            )
                            Text(
                                text = "导出 .jsonl 备份",
                                color = if (aiVerifiedKeys.isNotEmpty()) TextPrimary else TextMuted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(enabled = aiVerifiedKeys.isNotEmpty()) {
                                        aiExportJsonlLauncher.launch("ai_word_relations_backup.jsonl")
                                    }
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                            )
                        }

                        if (showAiPendingPreview) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DarkBackground)
                                    .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (pendingAiWords.isEmpty()) {
                                    Text(
                                        text = "当前范围已全部校验完成 ✓",
                                        color = if (isDark) EditorialEmeraldBright else EditorialEmerald,
                                        fontSize = 11.5.sp
                                    )
                                } else {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        pendingAiWords.take(40).forEach { w ->
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(CardHighlight)
                                                    .border(0.7.dp, CardBorder, RoundedCornerShape(6.dp))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = w.word.trim(),
                                                    color = TextSecondary,
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            }
                                        }
                                        if (pendingAiWords.size > 40) {
                                            Text(
                                                text = "…等共 ${pendingAiWords.size} 词",
                                                color = TextMuted,
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(top = 3.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "复制全部剩余未校验词 (${pendingAiWords.size} 词)",
                                        color = WarmGoldDark,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                aiLastCopiedBatch = pendingAiWords
                                                copyTextToClipboard(
                                                    "ai_jsonl_all_pending",
                                                    AiWordRelationsCodec.buildPromptForBatch(pendingAiWords)
                                                )
                                                Toast.makeText(
                                                    context,
                                                    "已复制全部 ${pendingAiWords.size} 个未校验词提示词",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                            .padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ===================================================
            // 卡片 3: 外部 .db (SQLite) 词典字段映射与合并 (Schema Mapper)
            // ===================================================
            item {
                val isDark = LocalAppColors.current.isDark
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "外部 .db 字典挂载与字段映射",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "零门槛挂载外部 ECDICT (stardict.db) 或第三方 SQLite 数据库，智能检测数据表与字段并一键合并入库。",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        EditorialOatButton(
                            text = "挂载/导入外部 .db 词典文件",
                            enabled = !isDbImporting,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                if (!isDbImporting) {
                                    extDbLauncher.launch("*/*")
                                }
                            },
                            leadingIcon = {
                                EditorialDatabaseIcon(16)
                            }
                        )

                        // 如果已读取到外部 DB 结构，展开字段映射面板
                        if (detectedSchemas.isNotEmpty() && mountedDbFile != null) {
                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(color = CardBorder, thickness = 0.8.dp)
                            Spacer(modifier = Modifier.height(14.dp))

                            val currentSchema = detectedSchemas.getOrNull(selectedSchemaIndex)
                            if (currentSchema != null) {
                                Text(
                                    text = "📊 数据源表结构: [${currentSchema.tableName}] (约 ${currentSchema.rowCount} 条数据)",
                                    color = AccentOrange,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                // 字段映射下拉框列表
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ColumnMappingSelector(
                                        label = "单词/短语字段 (Word Column)*",
                                        selectedColumn = currentMapping.wordCol,
                                        availableColumns = currentSchema.columns,
                                        onSelected = { currentMapping = currentMapping.copy(wordCol = it) }
                                    )

                                    ColumnMappingSelector(
                                        label = "中文释义字段 (Definition Column)*",
                                        selectedColumn = currentMapping.meaningCol,
                                        availableColumns = currentSchema.columns,
                                        onSelected = { currentMapping = currentMapping.copy(meaningCol = it) }
                                    )

                                    ColumnMappingSelector(
                                        label = "音标字段 (Phonetic Column, 可选)",
                                        selectedColumn = currentMapping.phoneticCol,
                                        availableColumns = listOf("") + currentSchema.columns,
                                        onSelected = { currentMapping = currentMapping.copy(phoneticCol = it) }
                                    )

                                    ColumnMappingSelector(
                                        label = "词性字段 (POS Column, 可选)",
                                        selectedColumn = currentMapping.posCol,
                                        availableColumns = listOf("") + currentSchema.columns,
                                        onSelected = { currentMapping = currentMapping.copy(posCol = it) }
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                // 核心主推：🧠 从外部 .db 学习吸纳词性与释义 (智能合并模式)
                                Button(
                                    onClick = {
                                        if (currentMapping.wordCol.isBlank() || currentMapping.meaningCol.isBlank()) {
                                            Toast.makeText(context, "请先选择单词与释义源字段！", Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        isDbImporting = true
                                        dbImportStatusText = "正在从外部 .db 智能学习吸纳中..."
                                        scope.launch {
                                            val res = ExternalDbMounter.learnFromExternalDatabase(
                                                context = context,
                                                dbFile = mountedDbFile!!,
                                                tableName = currentSchema.tableName,
                                                mapping = currentMapping,
                                                onProgress = { p ->
                                                    dbImportProgress = Pair(p.current, p.total)
                                                    dbImportStatusText = "正在自学习: ${p.current} / ${p.total} (${p.currentWord})"
                                                }
                                            )
                                            isDbImporting = false
                                            res.fold(
                                                onSuccess = { summary ->
                                                    mountedDbFile = null
                                                    detectedSchemas = emptyList()
                                                    Toast.makeText(
                                                        context,
                                                        "🎉 DB 学习完成！新增收录 ${summary.addedCount} 词，为本机已有词汇补全词性/释义 ${summary.updatedCount} 词！",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                    scope.launch {
                                                        try {
                                                            DatabasePosNormalizer.rebuildAndNormalizeAllPos(context, actualRepo)
                                                        } catch (_: Exception) {}
                                                    }
                                                },
                                                onFailure = { err ->
                                                    Toast.makeText(context, "DB 学习吸纳失败: ${err.message}", Toast.LENGTH_LONG).show()
                                                }
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                    enabled = !isDbImporting
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isDbImporting) "正在智能吸纳..." else "🧠 从外部 .db 学习吸纳词性与释义 (智能合并模式)",
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // 次要模式：完整整库覆盖导入模式
                                OutlinedButton(
                                    onClick = {
                                        if (currentMapping.wordCol.isBlank() || currentMapping.meaningCol.isBlank()) {
                                            Toast.makeText(context, "请先选择单词与释义源字段！", Toast.LENGTH_SHORT).show()
                                            return@OutlinedButton
                                        }
                                        isDbImporting = true
                                        dbImportStatusText = "正在整库覆盖合并入库..."
                                        scope.launch {
                                            val res = ExternalDbMounter.importFromExternalDb(
                                                context = context,
                                                dbFile = mountedDbFile!!,
                                                tableName = currentSchema.tableName,
                                                mapping = currentMapping,
                                                onProgress = { p ->
                                                    dbImportProgress = Pair(p.current, p.total)
                                                    dbImportStatusText = "正在写入: ${p.current} / ${p.total} (${p.currentWord})"
                                                }
                                            )
                                            isDbImporting = false
                                            res.fold(
                                                onSuccess = { summary ->
                                                    mountedDbFile = null
                                                    detectedSchemas = emptyList()
                                                    Toast.makeText(
                                                        context,
                                                        "外部 .db 导入合并成功！写入 ${summary.importedWords} 词，${summary.importedPhrases} 短语",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                    scope.launch {
                                                        try {
                                                            DatabasePosNormalizer.rebuildAndNormalizeAllPos(context, actualRepo)
                                                        } catch (_: Exception) {}
                                                    }
                                                },
                                                onFailure = { err ->
                                                    Toast.makeText(context, "合并入库失败: ${err.message}", Toast.LENGTH_LONG).show()
                                                }
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    enabled = !isDbImporting
                                ) {
                                    Text(
                                        text = "🚀 完整整库覆盖导入模式 (高级覆盖)",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                if (isDbImporting) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    val (curr, tot) = dbImportProgress
                                    val progressFraction = if (tot > 0) (curr.toFloat() / tot.toFloat()).coerceIn(0f, 1f) else 0f
                                    LinearProgressIndicator(
                                        progress = { progressFraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                        color = SuccessGreen,
                                        trackColor = CardHighlight
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = dbImportStatusText,
                                        color = TextMuted,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ===================================================
            // 卡片 4: 数据库整库备份、替换、全库重整与毫秒级映射校验透视框
            // ===================================================
            item {
                val isDark = LocalAppColors.current.isDark
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "整库备份、全库重整与毫秒级全字段校验",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // 整库备份与替换按钮组
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            EditorialOatButton(
                                text = "导出 .db",
                                modifier = Modifier.weight(1f),
                                onClick = { exportDbLauncher.launch("lexicon_master.db") }
                            )
                            EditorialOatButton(
                                text = "替换 .db",
                                modifier = Modifier.weight(1f),
                                onClick = { replaceDbLauncher.launch("*/*") }
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        EditorialGoldOutlineButton(
                            text = if (isReconcilingDb) "正在从 DB 整合词书并校验熟词终检..." else "从 DB 整合在学词书 & 检查熟词终检 (换机必点)",
                            enabled = !isReconcilingDb,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                if (!isReconcilingDb) {
                                    isReconcilingDb = true
                                    scope.launch {
                                        runCatching {
                                            actualRepo.reconcileWithMasterDatabase(integrateExistingBooks = true)
                                        }.onSuccess { rep ->
                                            dbReconcileReport = rep
                                            Toast.makeText(
                                                context,
                                                "整合完成！DB已标熟 ${rep.masteredCountInDb} 词，直通熟词终检 ${rep.enteredFinalCheckCount} 词",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }.onFailure { err ->
                                            Toast.makeText(context, "DB 整合失败: ${err.message}", Toast.LENGTH_SHORT).show()
                                        }
                                        isReconcilingDb = false
                                    }
                                }
                            }
                        )

                        if (dbReconcileReport != null) {
                            val r = dbReconcileReport!!
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "DB 永久熟词: ${r.masteredCountInDb} | 整合/补全词条: ${r.integratedWordsCount} | 新进熟词终检: ${r.enteredFinalCheckCount} | 反向充实 DB: ${r.syncedToDbCount}",
                                color = if (isDark) EditorialEmeraldBright else EditorialEmerald,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = CardBorder, thickness = 0.8.dp)
                        Spacer(modifier = Modifier.height(14.dp))

                        // ===============================================
                        // 模块二：全库词性与中文释义标准化治理重整器
                        // ===============================================
                        Text(
                            text = "全库词性与中文释义标准化治理",
                            color = TextPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "自动提取混写在释义中的 POS 缩写，整合并保留多词性 (如 n./v.)，双向回填词典与在学词书",
                            color = TextSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            EditorialObsidianButton(
                                text = if (isNormalizing) "重整中..." else "一键重整并补全",
                                enabled = !isNormalizing,
                                modifier = Modifier.weight(1.1f),
                                onClick = {
                                    if (!isNormalizing) {
                                        isNormalizing = true
                                        scope.launch {
                                            try {
                                                val report = DatabasePosNormalizer.rebuildAndNormalizeAllPos(context, actualRepo)
                                                normalizationReport = report
                                                Toast.makeText(context, "重整完成！共补齐 ${report.posFilled} 条词性", Toast.LENGTH_SHORT).show()
                                            } catch (e: Exception) {
                                                Toast.makeText(context, "重整失败: ${e.message}", Toast.LENGTH_SHORT).show()
                                            } finally {
                                                isNormalizing = false
                                            }
                                        }
                                    }
                                }
                            )

                            EditorialOatButton(
                                text = if (isScanningPos) "扫描中..." else "扫描词性缺失率",
                                enabled = !isScanningPos,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (!isScanningPos) {
                                        isScanningPos = true
                                        scope.launch {
                                            try {
                                                val stats = DatabasePosNormalizer.scanPosStats(context)
                                                posScanStats = stats
                                            } catch (e: Exception) {
                                                Toast.makeText(context, "扫描失败: ${e.message}", Toast.LENGTH_SHORT).show()
                                            } finally {
                                                isScanningPos = false
                                            }
                                        }
                                    }
                                }
                            )
                        }

                        // 词性缺失率体检报告看板 (Obsidian)
                        if (posScanStats != null) {
                            val stats = posScanStats!!
                            Spacer(modifier = Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isDark) Color(0xFF1A1A1E) else EditorialSurfaceDark)
                                    .padding(12.dp)
                            ) {
                                Column {
                                    Text(
                                        text = "词性健康体检报告",
                                        color = WarmGoldLight,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "总词数: ${stats.totalCount} | 有词性: ${stats.hasPosCount} | 缺失: ${stats.missingPosCount}\n当前缺失率: ${String.format(Locale.US, "%.1f", stats.missingRatePercent)}%",
                                        color = if (stats.missingPosCount == 0) EditorialEmeraldBright else WarmGoldLight,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }

                        // 重整成果看板 (Obsidian)
                        if (normalizationReport != null) {
                            val rep = normalizationReport!!
                            Spacer(modifier = Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isDark) Color(0xFF1A1A1E) else EditorialSurfaceDark)
                                    .padding(12.dp)
                            ) {
                                Column {
                                    Text(
                                        text = "全库词性重整已完成 (耗时 ${rep.durationMs} ms)",
                                        color = EditorialEmeraldBright,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "主词典单词更新: ${rep.dbWordsUpdated} | 主词典短语更新: ${rep.dbPhrasesUpdated}\n在学词书同步回填: ${rep.wordbookWordsUpdated} | 新增补全词性: ${rep.posFilled} 处\n共计扫描词条量: ${rep.totalScanned}",
                                        color = EditorialInkOnDarkMuted,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = CardBorder, thickness = 0.8.dp)
                        Spacer(modifier = Modifier.height(14.dp))

                        // ===============================================
                        // 模块一：毫秒级全字段数据库映射校验透视框
                        // ===============================================
                        Text(
                            text = "毫秒级数据库映射校验框 (全字段透视)",
                            color = TextPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "输入任意单词或短语，毫秒穿透主词典底层物理表与在学词书表，全字段真实键值透视",
                            color = TextSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = testQueryInput,
                                onValueChange = { testQueryInput = it },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("例如 climate、accustom", color = TextMuted, fontSize = 12.sp) },
                                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.5.sp),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = WarmGold,
                                    unfocusedBorderColor = CardBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                    focusedContainerColor = DarkBackground,
                                    unfocusedContainerColor = DarkBackground,
                                    cursorColor = WarmGold
                                )
                            )

                            EditorialObsidianButton(
                                text = if (isSearching) "查询中..." else "校验查询",
                                enabled = !isSearching,
                                onClick = {
                                    if (testQueryInput.isNotBlank()) {
                                        scope.launch {
                                            isSearching = true
                                            val (entry, latencyMicros) = LexiconSqliteEngine.lookupWithLatency(testQueryInput)
                                            testQueryResult = entry
                                            testAiRelationResult = withContext(Dispatchers.IO) {
                                                LexiconSqliteEngine.getAiWordRelationSync(testQueryInput.trim().lowercase(Locale.US))
                                            }
                                            testLatencyMicros = latencyMicros
                                            testWordbookResult = actualRepo.findWordInWordbooks(testQueryInput)
                                            hasSearched = true
                                            isSearching = false
                                        }
                                    }
                                }
                            )
                        }

                        if (hasSearched) {
                            Spacer(modifier = Modifier.height(12.dp))
                            val latencyText = testLatencyMicros?.let {
                                if (it < 1000) "$it μs (约 ${(it / 1000.0).format(2)} ms)" else "${(it / 1000.0).format(2)} ms"
                            } ?: "0 ms"

                            val isMatchedAny = testQueryResult != null || testWordbookResult != null

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isDark) Color(0xFF1A1A1E) else EditorialSurfaceDark)
                                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                                    .padding(14.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    // 状态与耗时顶栏
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "STATUS: ${if (isMatchedAny) "200 MATCHED" else "404 NOT_FOUND"}",
                                            color = if (isMatchedAny) EditorialEmeraldBright else WarmGoldLight,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Text(
                                            text = "耗时: $latencyText",
                                            color = WarmGoldLight,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }

                                    HorizontalDivider(color = Color.White.copy(alpha = 0.10f), thickness = 0.8.dp)

                                    Text(
                                        text = "区块 A：主词典库 (lexicon_master.db) 物理记录",
                                        color = WarmGoldLight,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )

                                    if (testQueryResult != null) {
                                        val entry = testQueryResult!!
                                        val isPosEmpty = entry.pos.isBlank()

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(10.dp))
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = "命中物理表: [${entry.tableName}] (来源: ${entry.sourceDict})",
                                                color = EditorialEmeraldBright,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "word/phrase: \"${entry.text}\"",
                                                color = EditorialInkOnDark,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = "pos: ",
                                                    color = EditorialInkOnDarkMuted,
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                                if (isPosEmpty) {
                                                    Text(
                                                        text = "[EMPTY / NULL]",
                                                        color = WarmGoldLight,
                                                        fontSize = 11.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                } else {
                                                    Text(
                                                        text = "\"${entry.pos}\"",
                                                        color = EditorialEmeraldBright,
                                                        fontSize = 11.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "meaning_zh: \"${entry.meaningZh}\"",
                                                color = EditorialInkOnDark,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(
                                                text = "raw_definition: \"${entry.rawDefinition.ifBlank { "N/A" }}\"",
                                                color = EditorialInkOnDarkMuted,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(
                                                text = "phonetic: US [${entry.phoneticUs.ifBlank { "—" }}] / UK [${entry.phoneticUk.ifBlank { "—" }}]",
                                                color = EditorialInkOnDarkMuted,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )

                                            val dbStatusLabel = when (entry.studyStatus) {
                                                3 -> "3 (已标熟 · 永久保留)"
                                                2 -> "2 (待熟词终检)"
                                                1 -> "1 (复习中)"
                                                else -> "0 (未学习)"
                                            }
                                            val sourceLabel = buildString {
                                                append(entry.lastWordbookTitle.ifBlank { "无绑定词书 / 已归档" })
                                                if (entry.lastChapterName.isNotBlank()) append(" / ${entry.lastChapterName}")
                                            }
                                            val lastStudiedText = if (entry.lastStudiedTime > 0L) {
                                                java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                                                    .format(java.util.Date(entry.lastStudiedTime))
                                            } else "—"
                                            Text(
                                                text = "--- DB 永久学习与熟词档案 ---",
                                                color = WarmGoldLight,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(
                                                text = "study_status: $dbStatusLabel",
                                                color = if (entry.studyStatus == 3) EditorialEmeraldBright else if (entry.studyStatus >= 1) WarmGoldLight else EditorialInkOnDarkMuted,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "last_wordbook: $sourceLabel",
                                                color = EditorialInkOnDarkMuted,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(
                                                text = "听写 ${entry.dictationTotalCount} 次 | 连对 ${entry.consecutiveCorrectCount} | 顺序连对 ${entry.seqCorrectStreak} | Stage ${entry.ebbinghausStage}",
                                                color = EditorialInkOnDarkMuted,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(
                                                text = "错题累计: 词 ${entry.wordErrorCount} | 词性 ${entry.posErrorCount} | 意思 ${entry.meaningErrorCount} | $lastStudiedText",
                                                color = if (entry.wordErrorCount + entry.posErrorCount + entry.meaningErrorCount > 0) WarmGoldLight else EditorialInkOnDarkMuted,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "未在主词典库中找到词条 \"$testQueryInput\"",
                                            color = EditorialTerracotta,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }

                                    HorizontalDivider(color = Color.White.copy(alpha = 0.10f), thickness = 0.8.dp)

                                    Text(
                                        text = "区块 B：在学词书表 (word_items) 关联记录",
                                        color = WarmGoldLight,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )

                                    if (testWordbookResult != null) {
                                        val (wb, item) = testWordbookResult!!
                                        val retention = WeightedEbbinghausCalculator.calculateRetentionPercentage(
                                            lastStudiedTimeMs = item.lastStudiedTime,
                                            stabilityDays = item.memoryStability
                                        )
                                        val effectivePos = item.pos.ifBlank { item.partOfSpeech }
                                        val statusDesc = when (item.studyStatus) {
                                            0 -> "0 (未学)"
                                            1 -> "1 (复习中)"
                                            2 -> "2 (完成)"
                                            3 -> "3 (已标熟)"
                                            else -> "${item.studyStatus}"
                                        }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(10.dp))
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = "关联词书: [${wb.title}] (${item.chapterName.ifBlank { "默认章节" }})",
                                                color = EditorialEmeraldBright,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "pos: \"${effectivePos.ifBlank { "EMPTY" }}\" | meaning: \"${item.meaning}\"",
                                                color = EditorialInkOnDark,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(
                                                text = "studyStatus: $statusDesc | Stage ${item.ebbinghausStage} | 稳定性 ${String.format(Locale.US, "%.2f", item.memoryStability)} 天",
                                                color = EditorialInkOnDarkMuted,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(
                                                text = "错题: 拼写 ${if (item.wordErrorCount > 0) item.wordErrorCount else item.errorCount} | 词性 ${item.posErrorCount} | 意思 ${item.meaningErrorCount}",
                                                color = EditorialInkOnDarkMuted,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(
                                                text = "记忆留存率 R(t): ${String.format(Locale.US, "%.1f", retention)}%",
                                                color = if (retention < 60.0) EditorialTerracotta else EditorialEmeraldBright,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "未在用户词书库中找到 \"$testQueryInput\"（尚未加入当前在学词书）",
                                            color = EditorialInkOnDarkMuted,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }

                                    HorizontalDivider(color = Color.White.copy(alpha = 0.10f), thickness = 0.8.dp)
                                    val aiRec = testAiRelationResult
                                    Text(
                                        text = if (aiRec != null) {
                                            "AI 精校状态: ✓ 已精校（${aiRec.familyEdges.size} 家族 · ${aiRec.synonymsBySense.size} 组同义${if (aiRec.rootNote.isNotBlank()) " · 词根 ${aiRec.rootNote}" else ""}）"
                                        } else {
                                            "AI 精校状态: 未校验"
                                        },
                                        color = if (aiRec != null) EditorialEmeraldBright else EditorialInkOnDarkMuted,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = if (aiRec != null) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ===================================================
            // 卡片 5 (移至最底部): 外部 .mdx (MDict) 词典导入与富文本清洗
            // ===================================================
            item {
                val isDark = LocalAppColors.current.isDark
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "外部 .mdx 词典解析导入",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "支持标准 MDict 格式二进制解包、zlib 块解压与 HTML 样式标签清洗，自动提取纯音标与中文释义入库。",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        EditorialObsidianButton(
                            text = if (isMdxImporting) "正在导入 MDX 词典..." else "选择外部 .mdx 词典文件",
                            enabled = !isMdxImporting,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                if (!isMdxImporting) {
                                    mdxFileLauncher.launch("*/*")
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = if (isDark) EditorialSurfaceDark else WarmGoldLight,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )

                        if (isMdxImporting) {
                            Spacer(modifier = Modifier.height(12.dp))
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = WarmGold,
                                trackColor = CardHighlight
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = mdxStatusText,
                                color = TextMuted,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // 确认替换数据库二次确认弹窗
    if (pendingReplaceUri != null) {
        AlertDialog(
            onDismissRequest = { pendingReplaceUri = null },
            title = {
                Text(text = "⚠️ 确认覆盖替换本地数据库？", color = TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = "此操作将把选中的外部 SQLite 数据库完全替换当前本地的 lexicon_master.db 文件，现有自定义词库将被覆盖！",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uri = pendingReplaceUri
                        pendingReplaceUri = null
                        if (uri != null) {
                            scope.launch {
                                try {
                                    context.contentResolver.openInputStream(uri)?.use { input ->
                                        val res = LexiconSqliteEngine.replaceDatabase(context, input)
                                        if (res.isSuccess) {
                                            val rep = actualRepo.reconcileWithMasterDatabase(integrateExistingBooks = true)
                                            dbReconcileReport = rep
                                            Toast.makeText(
                                                context,
                                                "DB 替换成功！已恢复 ${rep.masteredCountInDb} 个已标熟词，${rep.enteredFinalCheckCount} 词已接入熟词终检！",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            scope.launch {
                                                try {
                                                    DatabasePosNormalizer.rebuildAndNormalizeAllPos(context, actualRepo)
                                                } catch (_: Exception) {}
                                            }
                                        } else {
                                            Toast.makeText(context, "替换失败: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                } catch (e: Exception) {
                                    Toast.makeText(context, "替换异常: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                ) {
                    Text("确认替换", color = DarkBackground, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingReplaceUri = null }) {
                    Text("取消", color = TextSecondary)
                }
            },
            containerColor = CardBackground,
            shape = RoundedCornerShape(16.dp)
        )
    }
}

private fun Double.format(digits: Int) = java.lang.String.format(java.util.Locale.US, "%.${digits}f", this)

@Composable
private fun ObsidianDbStatBox(
    title: String,
    value: String,
    unit: String,
    valueColor: Color,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Text(
            text = title,
            style = TextStyle(fontFamily = FontFamily.Monospace),
            color = EditorialInkOnDarkMuted,
            fontSize = 11.sp,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = TextStyle(fontFamily = FontFamily.Serif, fontFeatureSettings = "tnum"),
                color = valueColor,
                fontSize = 30.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = unit,
                color = EditorialInkOnDarkMuted,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = TextStyle(fontFamily = FontFamily.Monospace),
            color = EditorialInkOnDarkMuted,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun ColumnMappingSelector(
    label: String,
    selectedColumn: String,
    availableColumns: List<String>,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Column {
        Text(text = label, color = TextSecondary, fontSize = 11.sp)
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(DarkBackground)
                .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = selectedColumn.ifBlank { "（未指定 / 留空）" },
                    color = if (selectedColumn.isNotBlank()) TextPrimary else TextMuted,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(CardBackground)
            ) {
                for (col in availableColumns) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = col.ifBlank { "（无 / 留空）" },
                                color = if (col == selectedColumn) AccentOrange else TextPrimary,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        },
                        onClick = {
                            onSelected(col)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}
