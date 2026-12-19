package com.k2fsa.sherpa.onnx.dictation.ui.screens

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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.k2fsa.sherpa.onnx.dictation.engine.AppStorageAnalyzer
import com.k2fsa.sherpa.onnx.dictation.engine.AppStorageReport
import com.k2fsa.sherpa.onnx.dictation.engine.DictionaryAudioFallback
import com.k2fsa.sherpa.onnx.dictation.engine.ExternalTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.FocusLockManager
import com.k2fsa.sherpa.onnx.dictation.engine.ModelDirectoryInspector
import com.k2fsa.sherpa.onnx.dictation.engine.StorageItemBreakdown
import com.k2fsa.sherpa.onnx.dictation.model.AccentType
import com.k2fsa.sherpa.onnx.dictation.repository.AppDataBackupManager
import com.k2fsa.sherpa.onnx.dictation.repository.GeneralSettingsRepository
import com.k2fsa.sherpa.onnx.dictation.repository.NetworkAudioSettingsRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialCalendarIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialCard
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialClipboardIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialDatabaseIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialEyeIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialGlobeIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialMicIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialOatButton
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialObsidianButton
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSlidersIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSubScreenHeader
import com.k2fsa.sherpa.onnx.dictation.ui.components.ObsidianBannerCard
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialEmerald
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialEmeraldBright
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialEmeraldSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialGoldBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialGoldSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDarkMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSlateSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSurfaceDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialTerracotta
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialTerracottaSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGold
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldLight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsHubScreen(
    repository: WordbookRepository,
    onBack: () -> Unit,
    onNavigateToVoiceSettings: () -> Unit,
    onNavigateToNetworkAudit: () -> Unit,
    onNavigateToDatabaseSettings: () -> Unit,
    onNavigateToDisplaySettings: () -> Unit,
    onNavigateToGeneralSettings: () -> Unit,
    onNavigateToReadingQuizSettings: () -> Unit,
    onNavigateToStudyHabitPlan: () -> Unit,
    onNavigateToTemplateManagement: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalAppColors.current.isDark
    val netSettings by NetworkAudioSettingsRepository.settingsFlow.collectAsState()
    val auditLogs by NetworkAudioSettingsRepository.auditLogsFlow.collectAsState()
    val accent by ExternalTtsEngineManager.currentAccent.collectAsState()
    val focusLockEnabled by GeneralSettingsRepository.focusLockEnabled.collectAsState()
    val focusLockActive = focusLockEnabled && FocusLockManager.isAccessibilityServiceEnabled(context)

    var cacheStats by remember { mutableStateOf(DictionaryAudioFallback.getCacheStats(context)) }
    var isOnline by remember { mutableStateOf(DictionaryAudioFallback.isNetworkAvailable(context)) }

    var storageReport by remember { mutableStateOf<AppStorageReport?>(null) }
    var isAnalyzingStorage by remember { mutableStateOf(false) }
    var isCleaningStorage by remember { mutableStateOf(false) }

    var isBackupBusy by remember { mutableStateOf(false) }
    var backupBusyLabel by remember { mutableStateOf("") }
    var showImportConfirmDialog by remember { mutableStateOf(false) }
    var resultDialogTitle by remember { mutableStateOf<String?>(null) }
    var resultDialogBody by remember { mutableStateOf("") }

    fun refreshStorage() {
        scope.launch {
            isAnalyzingStorage = true
            storageReport = AppStorageAnalyzer.analyzeStorage(context)
            cacheStats = DictionaryAudioFallback.getCacheStats(context)
            isAnalyzingStorage = false
        }
    }

    LaunchedEffect(auditLogs.size, netSettings) {
        NetworkAudioSettingsRepository.initialize(context)
        cacheStats = DictionaryAudioFallback.getCacheStats(context)
        isOnline = DictionaryAudioFallback.isNetworkAvailable(context)
    }

    LaunchedEffect(Unit) {
        refreshStorage()
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBackupBusy = true
                backupBusyLabel = "正在打包导出全部学习数据..."
                val res = withContext(Dispatchers.IO) {
                    val os = context.contentResolver.openOutputStream(uri)
                        ?: return@withContext Result.failure(IllegalStateException("无法写入目标导出文件"))
                    os.use { out ->
                        AppDataBackupManager.exportFullBackup(context, out, repository)
                    }
                }
                isBackupBusy = false
                backupBusyLabel = ""
                res.onSuccess { summary ->
                    resultDialogTitle = "导出全量数据成功"
                    resultDialogBody =
                        "已将本机学习资产完整打包，可直接传输到新手机并在“导入并同步数据”中还原：\n\n" +
                            "• 词书数量：${summary.wordbooksCount} 本\n" +
                            "• 数据文件：${summary.filesCount} 个（含词条、听写历史、封面、已收藏原声）\n" +
                            "• 配置快照：${summary.prefsCount} 项（含熟词表、主题、播控与提示词）\n" +
                            "• 本地词典库：${if (summary.hasMasterDb) "已包含" else "未包含"}\n" +
                            "• 视觉图解库：${if (summary.hasVisualDb) "已包含（${summary.visualEntriesCount} 张）" else "暂无图解"}\n\n" +
                            "注：为确保传输轻快，已自动跳过体积庞大的离线语音模型文件。"
                }.onFailure { err ->
                    Toast.makeText(context, "导出失败: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBackupBusy = true
                backupBusyLabel = "正在导入并同步全量数据..."
                val res = withContext(Dispatchers.IO) {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: return@withContext Result.failure(IllegalStateException("无法读取所选备份文件"))
                    input.use { stream ->
                        AppDataBackupManager.importFullBackup(context, stream, repository)
                    }
                }
                isBackupBusy = false
                backupBusyLabel = ""
                res.onSuccess { summary ->
                    refreshStorage()
                    resultDialogTitle = "跨机数据同步完成"
                    resultDialogBody =
                        "已成功还原并热重载全部数据到本机：\n\n" +
                            "• 同步词书：${summary.wordbooksCount} 本\n" +
                            "• 同步文件：${summary.filesCount} 个\n" +
                            "• 同步设置：${summary.prefsCount} 项\n" +
                            "• 词典数据库：${if (summary.hasMasterDb) "已同步" else "保持本地"}\n" +
                            "• 视觉图解库：${if (summary.hasVisualDb) "已同步（${summary.visualEntriesCount} 张）" else "保持本地"}\n\n" +
                            "本机已导入的离线语音模型已完整保留。"
                }.onFailure { err ->
                    Toast.makeText(context, "导入同步失败: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            EditorialSubScreenHeader(
                title = "设置中心",
                subtitle = "发音引擎 · 联网审查 · 存储清理与跨机数据同步",
                onBack = onBack
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Obsidian 3-Column Telemetry Banner
            ObsidianBannerCard(onClick = onNavigateToNetworkAudit) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(horizontal = 12.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryCell(
                        label = "当前口音",
                        value = if (accent == AccentType.UK) "英音 UK" else "美音 US",
                        valueColor = WarmGoldLight,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(Color.White.copy(alpha = 0.10f))
                    )
                    val fallbackText = when {
                        !netSettings.autoOnlineFallbackEnabled -> "纯离线模式"
                        isOnline -> "已开启 · ${netSettings.providerOrder.label}"
                        else -> "待联网"
                    }
                    val fallbackColor = if (netSettings.autoOnlineFallbackEnabled && isOnline) {
                        EditorialEmeraldBright
                    } else {
                        WarmGoldLight
                    }
                    TelemetryCell(
                        label = "联网保底",
                        value = fallbackText,
                        valueColor = fallbackColor,
                        modifier = Modifier.weight(1.25f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(Color.White.copy(alpha = 0.10f))
                    )
                    TelemetryCell(
                        label = "在线原声缓存",
                        value = "${cacheStats.fileCount} 词",
                        valueColor = EditorialInkOnDark,
                        useMonospace = true,
                        modifier = Modifier.weight(0.95f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Group 1: 语音引擎与联网数据
            SettingsSectionLabel("语音引擎与联网数据")
            Spacer(modifier = Modifier.height(10.dp))

            SettingsEditorialRow(
                title = "语音与模型设置",
                subtitle = "美音/英音切换、手动导入离线模型、语速声学调节",
                iconBg = if (isDark) Color(0xFF282115) else EditorialGoldSoft,
                iconBorder = EditorialGoldBorder,
                onClick = onNavigateToVoiceSettings,
                icon = { EditorialMicIcon(21) }
            )

            Spacer(modifier = Modifier.height(10.dp))

            val isNetOn = netSettings.autoOnlineFallbackEnabled
            SettingsEditorialRow(
                title = "联网审查与自定义",
                subtitle = "查看在线请求日志与原理 · 自定义发音接口、超时期与缓存库",
                iconBg = if (isDark) Color(0xFF14241C) else EditorialEmeraldSoft,
                iconBorder = Color(0x2E15803D),
                badgeText = if (isNetOn) "联网开启" else "纯离线",
                badgeBg = if (isNetOn) {
                    if (isDark) Color(0xFF14241C) else EditorialEmeraldSoft
                } else {
                    if (isDark) Color(0xFF282115) else EditorialGoldSoft
                },
                badgeColor = if (isNetOn) {
                    if (isDark) EditorialEmeraldBright else EditorialEmerald
                } else {
                    if (isDark) WarmGoldLight else WarmGoldDark
                },
                onClick = onNavigateToNetworkAudit,
                icon = { EditorialGlobeIcon(21) }
            )

            Spacer(modifier = Modifier.height(10.dp))

            SettingsEditorialRow(
                title = "词典与数据库设置",
                subtitle = "本地百万 SQLite 词库检索、释义词性自动回填与状态检查",
                iconBg = if (isDark) Color(0xFF17202A) else EditorialSlateSoft,
                iconBorder = Color(0x2E3B5B78),
                onClick = onNavigateToDatabaseSettings,
                icon = { EditorialDatabaseIcon(21) }
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Group 2: 界面显示与学习规则
            SettingsSectionLabel("界面显示与学习规则")
            Spacer(modifier = Modifier.height(10.dp))

            SettingsEditorialRow(
                title = "显示设置",
                subtitle = "白天/黑夜外观主题、连对达标门槛与全局默认听写参数",
                iconBg = CardHighlight,
                iconBorder = CardBorder,
                onClick = onNavigateToDisplaySettings,
                icon = { EditorialEyeIcon(20) }
            )

            Spacer(modifier = Modifier.height(10.dp))

            SettingsEditorialRow(
                title = "通用设置",
                subtitle = "专注防分心锁机、管理【今日完成】跨日队列重置与明日词单预告",
                iconBg = CardHighlight,
                iconBorder = CardBorder,
                badgeText = if (focusLockActive) "锁机已开" else "未开启",
                badgeBg = if (focusLockActive) {
                    if (isDark) Color(0xFF162920) else Color(0xFFE7F0EA)
                } else {
                    CardHighlight
                },
                badgeColor = if (focusLockActive) Color(0xFF2E6A4A) else TextSecondary,
                onClick = onNavigateToGeneralSettings,
                icon = { EditorialCalendarIcon(20) }
            )

            Spacer(modifier = Modifier.height(10.dp))

            SettingsEditorialRow(
                title = "阅读与代刷设置",
                subtitle = "阅读代刷每组词数、终检限时、自动发音、防蒙陷阱与答题节奏",
                iconBg = if (isDark) Color(0xFF282115) else EditorialGoldSoft,
                iconBorder = EditorialGoldBorder,
                onClick = onNavigateToReadingQuizSettings,
                icon = { EditorialSlidersIcon(20) }
            )

            Spacer(modifier = Modifier.height(10.dp))

            SettingsEditorialRow(
                title = "学习习惯与计划",
                subtitle = "查看多日客观学习行为 · 一键复制或导出 v2.0 规范 TXT 报告",
                iconBg = if (isDark) Color(0xFF14241C) else EditorialEmeraldSoft,
                iconBorder = Color(0x2E15803D),
                badgeText = "v2.0 导出",
                badgeBg = if (isDark) Color(0xFF14241C) else EditorialEmeraldSoft,
                badgeColor = if (isDark) EditorialEmeraldBright else EditorialEmerald,
                onClick = onNavigateToStudyHabitPlan,
                icon = { EditorialCalendarIcon(20) }
            )

            Spacer(modifier = Modifier.height(10.dp))

            SettingsEditorialRow(
                title = "样例管理",
                subtitle = "固定格式规范复制范例 · 可编辑 AI 词书生成与批改提示词",
                iconBg = CardHighlight,
                iconBorder = CardBorder,
                onClick = onNavigateToTemplateManagement,
                icon = { EditorialClipboardIcon(20) }
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Group 3: 存储空间占用明细与安全清理
            SettingsSectionLabel("存储空间占用明细与安全清理")
            Spacer(modifier = Modifier.height(10.dp))

            StorageBreakdownCard(
                report = storageReport,
                isAnalyzing = isAnalyzingStorage,
                isCleaning = isCleaningStorage,
                onRefresh = { refreshStorage() },
                onCleanCategory = { categoryId ->
                    scope.launch {
                        isCleaningStorage = true
                        val freed = AppStorageAnalyzer.cleanCategory(context, categoryId)
                        storageReport = AppStorageAnalyzer.analyzeStorage(context)
                        cacheStats = DictionaryAudioFallback.getCacheStats(context)
                        isCleaningStorage = false
                        val msg = if (freed > 0L) {
                            "已安全释放 ${ModelDirectoryInspector.formatFileSize(freed)}"
                        } else {
                            "该项暂无可清理的冗余文件"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                },
                onCleanAllCleanable = {
                    scope.launch {
                        isCleaningStorage = true
                        val result = AppStorageAnalyzer.cleanAllSafeItems(context)
                        storageReport = AppStorageAnalyzer.analyzeStorage(context)
                        cacheStats = DictionaryAudioFallback.getCacheStats(context)
                        isCleaningStorage = false
                        if (result.freedBytes > 0L) {
                            resultDialogTitle = "安全清理完成"
                            resultDialogBody =
                                "已清理 ${result.cleanedCategories} 类冗余项目，共释放 ${ModelDirectoryInspector.formatFileSize(result.freedBytes)} 空间。\n\n" +
                                    "当前激活的离线语音模型、全部词书进度、错题记录与本地词典库均完好保留。"
                        } else {
                            Toast.makeText(context, "当前已十分干净，无可清理的冗余空间", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Group 4: 跨手机全量数据导出与导入同步
            SettingsSectionLabel("跨手机全量数据导出与导入同步")
            Spacer(modifier = Modifier.height(10.dp))

            CrossDeviceBackupCard(
                isBusy = isBackupBusy,
                busyLabel = backupBusyLabel,
                onExportClick = {
                    val ts = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                    exportBackupLauncher.launch("recite_sync_backup_$ts.zip")
                },
                onImportClick = {
                    showImportConfirmDialog = true
                }
            )

            Spacer(modifier = Modifier.height(36.dp))
        }

        if (showImportConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showImportConfirmDialog = false },
                title = {
                    Text("确认导入并同步数据？", color = TextPrimary, fontWeight = FontWeight.Bold)
                },
                text = {
                    Text(
                        text = "导入备份包后，将使用另一台手机导出的词书、学习进度、熟词表、错题记录、词典数据库与全部设置覆盖同步到本机；\n\n本机已导入的离线语音模型不会被删除或覆盖。",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showImportConfirmDialog = false
                            importBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = WarmGold)
                    ) {
                        Text("选择备份包并同步", color = EditorialSurfaceDark, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showImportConfirmDialog = false }) {
                        Text("取消", color = TextSecondary)
                    }
                },
                containerColor = CardBackground
            )
        }

        if (resultDialogTitle != null) {
            AlertDialog(
                onDismissRequest = { resultDialogTitle = null },
                title = {
                    Text(resultDialogTitle!!, color = TextPrimary, fontWeight = FontWeight.Bold)
                },
                text = {
                    Text(
                        text = resultDialogBody,
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { resultDialogTitle = null },
                        colors = ButtonDefaults.buttonColors(containerColor = WarmGold)
                    ) {
                        Text("我知道了", color = EditorialSurfaceDark, fontWeight = FontWeight.Bold)
                    }
                },
                containerColor = CardBackground
            )
        }
    }
}

@Composable
private fun StorageBreakdownCard(
    report: AppStorageReport?,
    isAnalyzing: Boolean,
    isCleaning: Boolean,
    onRefresh: () -> Unit,
    onCleanCategory: (String) -> Unit,
    onCleanAllCleanable: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val activeModelBytes = report?.items?.firstOrNull { it.id == AppStorageAnalyzer.CAT_ACTIVE_MODEL }?.sizeBytes ?: 0L
    val cleanableBytes = report?.cleanableBytes ?: 0L
    val otherProtectedBytes = ((report?.protectedBytes ?: 0L) - activeModelBytes).coerceAtLeast(0L)
    val totalBytes = (report?.totalBytes ?: 0L).coerceAtLeast(1L)

    EditorialCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "应用用户数据总占用",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (report != null) ModelDirectoryInspector.formatFileSize(report.totalBytes) else "正在盘点...",
                        style = TextStyle(fontFamily = FontFamily.Monospace),
                        color = TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(CardHighlight)
                        .border(1.dp, CardBorder, CircleShape)
                        .clickable(enabled = !isAnalyzing && !isCleaning) { onRefresh() },
                    contentAlignment = Alignment.Center
                ) {
                    if (isAnalyzing) {
                        CircularProgressIndicator(
                            color = WarmGold,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "重新盘点存储占用",
                            tint = if (isDark) WarmGoldLight else WarmGoldDark,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            if (report != null) {
                Spacer(modifier = Modifier.height(12.dp))

                // 3 段式扁平占用条：当前激活模型(金) / 核心词库与进度(翠绿) / 可清理冗余(赤陶)
                val barShape = RoundedCornerShape(999.dp)
                val activeWeight = (activeModelBytes.toFloat() / totalBytes).coerceAtLeast(0f)
                val protectedWeight = (otherProtectedBytes.toFloat() / totalBytes).coerceAtLeast(0f)
                val cleanWeight = (cleanableBytes.toFloat() / totalBytes).coerceAtLeast(0f)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(barShape)
                        .background(CardHighlight),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (activeWeight > 0.005f) {
                        Box(
                            modifier = Modifier
                                .weight(activeWeight)
                                .fillMaxHeight()
                                .background(WarmGold)
                        )
                    }
                    if (protectedWeight > 0.005f) {
                        Box(
                            modifier = Modifier
                                .weight(protectedWeight)
                                .fillMaxHeight()
                                .background(if (isDark) EditorialEmeraldBright else EditorialEmerald)
                        )
                    }
                    if (cleanWeight > 0.005f) {
                        Box(
                            modifier = Modifier
                                .weight(cleanWeight)
                                .fillMaxHeight()
                                .background(EditorialTerracotta)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StorageLegendDot(
                        color = WarmGold,
                        label = "语音模型 ${ModelDirectoryInspector.formatFileSize(activeModelBytes)}",
                        modifier = Modifier.weight(1f)
                    )
                    StorageLegendDot(
                        color = if (isDark) EditorialEmeraldBright else EditorialEmerald,
                        label = "核心数据 ${ModelDirectoryInspector.formatFileSize(otherProtectedBytes)}",
                        modifier = Modifier.weight(1f)
                    )
                    StorageLegendDot(
                        color = EditorialTerracotta,
                        label = "可清理 ${ModelDirectoryInspector.formatFileSize(cleanableBytes)}",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 说明为什么会显示 754 MB 等较大占用
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CardHighlight)
                        .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                        .padding(11.dp)
                ) {
                    Text(
                        text = "为什么用户数据会占数百 MB？离线语音模型（如 Kokoro 约 350MB）已存入应用内部防误删；若显示 700MB+，通常是因为存在旧版外部残留模型、重复导入的模型副本或未使用组件，点击下方“一键清理”即可安全释放。",
                        color = TextSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.5.sp
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = CardBorder, thickness = 0.8.dp)
                Spacer(modifier = Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    report.items.forEach { item ->
                        StorageBreakdownRow(
                            item = item,
                            isBusy = isCleaning,
                            onClean = { onCleanCategory(item.id) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (cleanableBytes > 0L) {
                    EditorialObsidianButton(
                        text = if (isCleaning) {
                            "正在清理可释放文件..."
                        } else {
                            "一键清理全部可清理内容 (释放 ${ModelDirectoryInspector.formatFileSize(cleanableBytes)})"
                        },
                        enabled = !isCleaning,
                        onClick = onCleanAllCleanable,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    EditorialOatButton(
                        text = "暂无可清理的冗余内容",
                        enabled = false,
                        onClick = {},
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageLegendDot(
    color: Color,
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 10.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StorageBreakdownRow(
    item: StorageItemBreakdown,
    isBusy: Boolean,
    onClean: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val badgeBg = if (item.isCleanable) {
        if (isDark) Color(0xFF321B17) else EditorialTerracottaSoft
    } else {
        if (isDark) Color(0xFF14241C) else EditorialEmeraldSoft
    }
    val badgeColor = if (item.isCleanable) {
        EditorialTerracotta
    } else {
        if (isDark) EditorialEmeraldBright else EditorialEmerald
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(DarkBackground)
            .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.title,
                    color = TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(badgeBg)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (item.isCleanable) "可清理" else "不可清理",
                        color = badgeColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = ModelDirectoryInspector.formatFileSize(item.sizeBytes),
                    style = TextStyle(fontFamily = FontFamily.Monospace),
                    color = if (item.isCleanable && item.sizeBytes > 0L) EditorialTerracotta else TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                if (item.isCleanable && item.sizeBytes > 0L) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(CardBackground)
                            .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
                            .clickable(enabled = !isBusy) { onClean() }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "清理",
                            color = EditorialTerracotta,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = item.subtitle,
            color = TextSecondary,
            fontSize = 11.5.sp,
            lineHeight = 16.sp
        )
        if (item.detailNote.isNotBlank() && item.sizeBytes > 0L) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = item.detailNote,
                style = TextStyle(fontFamily = FontFamily.Monospace),
                color = TextMuted,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CrossDeviceBackupCard(
    isBusy: Boolean,
    busyLabel: String,
    onExportClick: () -> Unit,
    onImportClick: () -> Unit
) {
    EditorialCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "全量数据迁移与换机同步",
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = "一键打包导出全部词书、学习进度、熟词表、错题本、本地词典数据库、封面与各项设置（自动排除约 350MB 离线语音模型以便快速传输）；在新手机导入即可 100% 同步。",
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )

            if (isBusy) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        color = WarmGold,
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = busyLabel.ifBlank { "正在处理数据..." },
                        color = WarmGoldDark,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EditorialObsidianButton(
                    text = "导出全部数据",
                    enabled = !isBusy,
                    onClick = onExportClick,
                    modifier = Modifier.weight(1f)
                )
                EditorialOatButton(
                    text = "导入并同步数据",
                    enabled = !isBusy,
                    onClick = onImportClick,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionLabel(title: String) {
    Text(
        text = title,
        color = TextMuted,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun TelemetryCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    useMonospace: Boolean = false
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = EditorialInkOnDarkMuted,
            fontSize = 11.sp,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = if (useMonospace) TextStyle(fontFamily = FontFamily.Monospace) else TextStyle.Default,
            color = valueColor,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsEditorialRow(
    title: String,
    subtitle: String,
    iconBg: Color,
    iconBorder: Color,
    badgeText: String = "",
    badgeBg: Color = Color.Transparent,
    badgeColor: Color = Color.Transparent,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val badgeShape = RoundedCornerShape(16.dp)
    EditorialCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(badgeShape)
                    .background(iconBg)
                    .border(1.dp, iconBorder, badgeShape),
                contentAlignment = Alignment.Center
            ) {
                icon()
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    if (badgeText.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(badgeBg)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = badgeText,
                                color = badgeColor,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
                if (subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = subtitle,
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
