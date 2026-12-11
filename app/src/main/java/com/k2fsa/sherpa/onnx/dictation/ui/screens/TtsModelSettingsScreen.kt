package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.k2fsa.sherpa.onnx.dictation.engine.AudioSignalProcessor
import com.k2fsa.sherpa.onnx.dictation.engine.EngineState
import com.k2fsa.sherpa.onnx.dictation.engine.ExternalTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.ModelAccentCapability
import com.k2fsa.sherpa.onnx.dictation.engine.ModelArchitecture
import com.k2fsa.sherpa.onnx.dictation.engine.ModelCapabilityProfile
import com.k2fsa.sherpa.onnx.dictation.engine.ModelDirectoryInspector
import com.k2fsa.sherpa.onnx.dictation.engine.PhraseTextPreprocessor
import com.k2fsa.sherpa.onnx.dictation.engine.ScannedModel
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.SpeakerInfo
import com.k2fsa.sherpa.onnx.dictation.engine.TtsDiagnosticState
import com.k2fsa.sherpa.onnx.dictation.engine.TtsSynthesizeRequest
import com.k2fsa.sherpa.onnx.dictation.model.AccentSlotConfig
import com.k2fsa.sherpa.onnx.dictation.model.AccentType
import com.k2fsa.sherpa.onnx.dictation.model.AdvancedTtsAcousticParams
import com.k2fsa.sherpa.onnx.dictation.model.TtsSettingsRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialCard
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialDownloadIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialMicIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialOatButton
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialObsidianButton
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSlidersIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSubScreenHeader
import com.k2fsa.sherpa.onnx.dictation.ui.components.ObsidianBannerCard
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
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
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSurfaceDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialTerracotta
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGold
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldLight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TtsModelSettingsScreen(
    onBack: () -> Unit
) {
    // 修复一：顶层拦截系统返回键，必须回到仪表盘，严禁退出应用！
    BackHandler(enabled = true) {
        onBack()
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settings by TtsSettingsRepository.settingsFlow.collectAsState()
    val engineState by ExternalTtsEngineManager.engineState.collectAsState()
    val activeModelName by ExternalTtsEngineManager.activeModelName.collectAsState()
    val activeModelKey by ExternalTtsEngineManager.activeModelKey.collectAsState()
    val activeSampleRate by ExternalTtsEngineManager.activeSampleRate.collectAsState()
    val totalSpeakers by ExternalTtsEngineManager.numSpeakers.collectAsState()
    val capabilityProfile by ExternalTtsEngineManager.capabilityProfile.collectAsState()
    val importProgress by ModelDirectoryInspector.importProgress.collectAsState()
    val isPlayingAudio by ExternalTtsEngineManager.isPlayingAudio.collectAsState()

    var availableModels by remember { mutableStateOf<List<ScannedModel>>(emptyList()) }
    val safeAvailableModels = remember(availableModels) {
        availableModels.distinctBy { "${it.folderName}#${it.absolutePath}#${it.isExternal}" }
    }
    var isScanning by remember { mutableStateOf(false) }

    // 弹窗状态：删除确认、Kokoro 下载指南、补充导入目标目录
    var modelToDelete by remember { mutableStateOf<ScannedModel?>(null) }
    var showKokoroGuideDialog by remember { mutableStateOf(false) }
    var supplementTargetFolder by remember { mutableStateOf<String?>(null) }

    // 试听状态机
    var previewText by remember { mutableStateOf("The quick brown fox jumps over the lazy dog.") }
    var playingSpeakerId by remember { mutableStateOf<Int?>(null) }

    // 高级声学参数折叠状态
    var isAdvancedExpanded by remember { mutableStateOf(false) }

    // 本地声学参数暂存状态
    var paramSpeed by remember(settings.advancedParams.speed) { mutableFloatStateOf(settings.advancedParams.speed) }
    var paramNumThreads by remember(settings.advancedParams.numThreads) { mutableIntStateOf(settings.advancedParams.numThreads) }
    var paramMaxSentences by remember(settings.advancedParams.maxNumSentences) { mutableIntStateOf(settings.advancedParams.maxNumSentences) }
    var paramNoiseScale by remember(settings.advancedParams.noiseScale) { mutableFloatStateOf(settings.advancedParams.noiseScale) }
    var paramNoiseScaleW by remember(settings.advancedParams.noiseScaleW) { mutableFloatStateOf(settings.advancedParams.noiseScaleW) }
    var paramLengthScale by remember(settings.advancedParams.lengthScale) { mutableFloatStateOf(settings.advancedParams.lengthScale) }

    fun refreshModels() {
        scope.launch {
            isScanning = true
            availableModels = ModelDirectoryInspector.scanAllModels(context)
            isScanning = false
        }
    }

    LaunchedEffect(Unit) {
        refreshModels()
    }

    // 1. 文件夹导入选择器 (OpenDocumentTree)
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            scope.launch {
                val res = ModelDirectoryInspector.importFromTreeUri(context, treeUri)
                res.onSuccess { folderName ->
                    isScanning = true
                    val scannedList = ModelDirectoryInspector.scanAllModels(context)
                    availableModels = scannedList
                    isScanning = false
                    val imported = scannedList.firstOrNull { it.folderName == folderName && it.isUsable }
                    if (imported != null) {
                        val activateRes = ExternalTtsEngineManager.switchModel(context, imported.folderName)
                        if (activateRes.isSuccess) {
                            Toast.makeText(context, "✅ 模型 [$folderName] 导入并已自动激活！", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "模型 [$folderName] 已导入，但激活失败: ${activateRes.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        Toast.makeText(context, "模型 [$folderName] 已导入，请查看下方诊断信息", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure { err ->
                    Toast.makeText(context, "导入失败: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // 2. 多文件/单文件/压缩包选择器 (OpenMultipleDocuments) - 支持 .zip/.tar.bz2/.tar.gz/.onnx 及多文件批量选择
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val res = ModelDirectoryInspector.importUris(context, uris)
                res.onSuccess { folderName ->
                    isScanning = true
                    val scannedList = ModelDirectoryInspector.scanAllModels(context)
                    availableModels = scannedList
                    isScanning = false
                    val imported = scannedList.firstOrNull { it.folderName == folderName && it.isUsable }
                    if (imported != null) {
                        val activateRes = ExternalTtsEngineManager.switchModel(context, imported.folderName)
                        if (activateRes.isSuccess) {
                            Toast.makeText(context, "✅ 模型 [$folderName] 已导入应用内部并自动激活！", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "模型 [$folderName] 已导入，但激活失败: ${activateRes.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        Toast.makeText(context, "模型已导入到应用内部 [$folderName]，请查看下方诊断信息", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure { err ->
                    Toast.makeText(context, "导入失败: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // 3. 缺失文件补充选择器
    val supplementPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val targetFolder = supplementTargetFolder
        supplementTargetFolder = null
        if (uris.isNotEmpty() && !targetFolder.isNullOrBlank()) {
            scope.launch {
                val res = ModelDirectoryInspector.importSupplementalFiles(context, targetFolder, uris)
                res.onSuccess { folderName ->
                    isScanning = true
                    val scannedList = ModelDirectoryInspector.scanAllModels(context)
                    availableModels = scannedList
                    isScanning = false
                    val repaired = scannedList.firstOrNull { it.folderName == folderName && it.isUsable }
                    if (repaired != null) {
                        val activateRes = ExternalTtsEngineManager.switchModel(context, repaired.folderName)
                        if (activateRes.isSuccess) {
                            Toast.makeText(context, "✅ 模型 [$folderName] 组件已补齐并自动激活！", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "组件已补齐，但激活失败: ${activateRes.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        Toast.makeText(context, "已补充文件到 [$folderName]，请检查是否仍缺少组件", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure { err ->
                    Toast.makeText(context, "补充导入失败: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // 发音人实时试听调度函数
    fun playSpeakerPreview(sid: Int) {
        if (playingSpeakerId == sid) {
            ExternalTtsEngineManager.stopPlayback()
            playingSpeakerId = null
            return
        }
        playingSpeakerId = sid
        scope.launch {
            try {
                val targetText = previewText.ifBlank { "Hello, this is a voice preview." }
                val preprocessed = PhraseTextPreprocessor.prepareTextForTts(targetText)
                val req = TtsSynthesizeRequest(
                    requestId = "preview_${sid}_${System.currentTimeMillis()}",
                    text = preprocessed,
                    speakerId = sid,
                    speed = paramSpeed
                )
                val cacheDir = File(context.cacheDir, "preview_wavs")
                val res = ExternalTtsEngineManager.synthesizeToWav(req, cacheDir)
                val audio = res.getOrNull()
                if (audio != null && AudioSignalProcessor.isAudioTrulyValid(audio.samples, audio.sampleRate, preprocessed)) {
                    val durMs = AudioSignalProcessor.calculateActiveDurationMs(audio.samples, audio.sampleRate)
                    TtsDiagnosticState.recordLocalModelSuccess(targetText, preprocessed, durMs)
                    ExternalTtsEngineManager.playFullAudioReliably(audio.samples, audio.sampleRate)
                } else {
                    SherpaTtsEngineManager.playFallbackAudio(context, targetText)
                }
            } catch (e: Exception) {
                SherpaTtsEngineManager.playFallbackAudio(context, previewText.ifBlank { "Hello" })
            } finally {
                if (playingSpeakerId == sid) {
                    playingSpeakerId = null
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        EditorialSubScreenHeader(
            title = "语音与模型设置",
            onBack = onBack,
            modifier = Modifier.padding(horizontal = 16.dp),
            trailing = {
                val isDark = LocalAppColors.current.isDark
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(CardBackground)
                        .border(1.dp, CardBorder, CircleShape)
                        .clickable { refreshModels() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "刷新扫描列表",
                        tint = if (isDark) WarmGoldLight else WarmGoldDark,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 模块一：当前真实 Native 激活状态卡片
            item {
                ActiveModelVerificationCard(
                    activeModelName = activeModelName,
                    sampleRate = activeSampleRate,
                    totalSpeakers = totalSpeakers,
                    engineState = engineState,
                    capabilityProfile = capabilityProfile
                )
            }

            // 模块二：实时解压/复制进度模态卡片 (当导入大文件如 Kokoro 300MB 时实时显示)
            if (importProgress.isImporting) {
                item {
                    ImportProgressCard(importProgress = importProgress)
                }
            }

            // 模块三：内部模型导入中心 ([📄 选压缩包 / .onnx] 与 [📂 选模型文件夹])
            item {
                ModelImportActionCard(
                    onImportFolder = { folderPickerLauncher.launch(null) },
                    onImportFile = { filePickerLauncher.launch(arrayOf("*/*")) },
                    onShowKokoroGuide = { showKokoroGuideDialog = true }
                )
            }

            // 模块四：本地可用模型扫描列表与一键热重载
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "扫描到的可用离线模型 (${availableModels.size})",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (isScanning) {
                        CircularProgressIndicator(
                            color = AccentOrange,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }
            }

            if (!isScanning && safeAvailableModels.isEmpty()) {
                item {
                    EditorialCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "尚未导入离线语音模型",
                                color = TextPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "当前安装包已移除数百 MB 的内置模型以保持轻量。未导入离线模型时，听写与点读会自动使用在线词典真人原声与系统 TTS 保底；如需纯离线多发音人合成，可点击上方按钮手动导入。",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            EditorialOatButton(
                                text = "查看 Kokoro 模型获取与导入指南",
                                onClick = { showKokoroGuideDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            items(
                items = safeAvailableModels,
                key = { "${it.folderName}#${it.absolutePath}#${it.isExternal}" }
            ) { model ->
                val isCurrentlyActive = engineState == EngineState.READY &&
                    activeModelKey == ExternalTtsEngineManager.modelKeyFor(model.folderName)

                ScannedModelItemCard(
                    model = model,
                    isActive = isCurrentlyActive,
                    onActivate = {
                        scope.launch {
                            val res = ExternalTtsEngineManager.switchModel(context, model.folderName)
                            res.onSuccess {
                                Toast.makeText(context, "✅ 模型 [${model.displayName}] 已成功激活！", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, "❌ 激活失败: ${err.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    onDelete = {
                        modelToDelete = model
                    },
                    onSupplementFiles = {
                        supplementTargetFolder = model.folderName
                        supplementPickerLauncher.launch(arrayOf("*/*"))
                    },
                    onShowGuide = {
                        showKokoroGuideDialog = true
                    }
                )
            }

            // 模块五：发音人试听文本输入框与“schedule”英美音判别快捷标签
            item {
                SpeakerPreviewInputSection(
                    previewText = previewText,
                    onTextChange = { previewText = it },
                    onQuickChipSelected = { previewText = it }
                )
            }

            // 模块六：模型能力智能探测面板 (单发音人 vs Kokoro 美英双槽 vs 通用多发音人矩阵)
            item {
                DynamicModelCapabilitySection(
                    profile = capabilityProfile,
                    settings = settings,
                    playingSpeakerId = playingSpeakerId,
                    onPlaySpeaker = { sid -> playSpeakerPreview(sid) },
                    onSetUsSpeaker = { sid ->
                        scope.launch {
                            val newUs = settings.usSlot.copy(speakerId = sid)
                            ExternalTtsEngineManager.updateSlotConfig(context, newUs)
                            Toast.makeText(context, "已将发音人 #$sid 设为默认美音", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onSetUkSpeaker = { sid ->
                        scope.launch {
                            val newUk = settings.ukSlot.copy(speakerId = sid)
                            ExternalTtsEngineManager.updateSlotConfig(context, newUk)
                            Toast.makeText(context, "已将发音人 #$sid 设为默认英音", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }

            // 模块七：模型底层推理与声学参数面板 (展开/折叠，真实透传 JNI 配置)
            item {
                AdvancedModelParamsCard(
                    isExpanded = isAdvancedExpanded,
                    onToggleExpand = { isAdvancedExpanded = !isAdvancedExpanded },
                    architecture = capabilityProfile.architecture,
                    speed = paramSpeed,
                    onSpeedChange = { paramSpeed = it },
                    numThreads = paramNumThreads,
                    onNumThreadsChange = { paramNumThreads = it },
                    maxSentences = paramMaxSentences,
                    onMaxSentencesChange = { paramMaxSentences = it },
                    noiseScale = paramNoiseScale,
                    onNoiseScaleChange = { paramNoiseScale = it },
                    noiseScaleW = paramNoiseScaleW,
                    onNoiseScaleWChange = { paramNoiseScaleW = it },
                    lengthScale = paramLengthScale,
                    onLengthScaleChange = { paramLengthScale = it },
                    onResetDefaults = {
                        paramSpeed = 1.0f
                        paramNumThreads = 4
                        paramMaxSentences = 10
                        paramNoiseScale = 0.667f
                        paramNoiseScaleW = 0.800f
                        paramLengthScale = 1.0f
                        scope.launch {
                            val newParams = AdvancedTtsAcousticParams(
                                speed = 1.0f,
                                numThreads = 4,
                                maxNumSentences = 10,
                                noiseScale = 0.667f,
                                noiseScaleW = 0.800f,
                                lengthScale = 1.0f
                            )
                            val res = ExternalTtsEngineManager.applyAdvancedParams(context, newParams)
                            res.onSuccess {
                                Toast.makeText(context, "✅ 已恢复官方出厂黄金声学参数 (0.667 / 0.800)！", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onApplyParams = {
                        scope.launch {
                            val newParams = AdvancedTtsAcousticParams(
                                speed = paramSpeed,
                                numThreads = paramNumThreads,
                                maxNumSentences = paramMaxSentences,
                                noiseScale = paramNoiseScale,
                                noiseScaleW = paramNoiseScaleW,
                                lengthScale = paramLengthScale
                            )
                            val res = ExternalTtsEngineManager.applyAdvancedParams(context, newParams)
                            res.onSuccess {
                                Toast.makeText(context, "⚡ 声学参数已应用，引擎已热重载生效！", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, "应用参数失败: ${err.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                )
            }

            item {
                Spacer(modifier = Modifier.height(60.dp))
            }
        }

        // 删除确认弹窗
        if (modelToDelete != null) {
            val target = modelToDelete!!
            AlertDialog(
                onDismissRequest = { modelToDelete = null },
                title = { Text("确认删除该模型？", color = TextPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text = "即将从应用内部存储删除模型 [${target.folderName}] (${ModelDirectoryInspector.formatFileSize(target.sizeBytes)})。\n删除后将释放应用占用的存储空间。",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            scope.launch {
                                if (activeModelKey == ExternalTtsEngineManager.modelKeyFor(target.folderName)) {
                                    ExternalTtsEngineManager.unloadModel(context)
                                }
                                val deleted = ModelDirectoryInspector.deleteInternalModel(context, target.folderName)
                                if (deleted) {
                                    Toast.makeText(context, "已删除模型 [${target.folderName}]", Toast.LENGTH_SHORT).show()
                                    refreshModels()
                                } else {
                                    Toast.makeText(context, "删除失败", Toast.LENGTH_SHORT).show()
                                }
                                modelToDelete = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                    ) {
                        Text("确认删除", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { modelToDelete = null }) {
                        Text("取消", color = TextSecondary)
                    }
                },
                containerColor = CardBackground
            )
        }

        // Kokoro 离线模型获取指南弹窗
        if (showKokoroGuideDialog) {
            AlertDialog(
                onDismissRequest = { showKokoroGuideDialog = false },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.HelpOutline, contentDescription = null, tint = AccentOrange, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Kokoro 离线模型获取指南", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "1. 为什么 KOKOROV1.0.pth 无法直接使用？\n" +
                                    ".pth 为 Python/PyTorch 格式，需 Python 运行环境。本 App 采用 C++ 高性能端侧 sherpa-onnx 引擎，需使用转换好的 ONNX 格式。",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                        Text(
                            text = "2. Kokoro 离线包包含哪些文件？\n" +
                                    "官方预打包好的完整离线包 (约 300MB) 包含：\n" +
                                    "• model.onnx (核心推理模型)\n" +
                                    "• voices.bin (20+ 个发音人音色向量)\n" +
                                    "• tokens.txt (分词字典)\n" +
                                    "• espeak-ng-data (音标库文件夹)",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                        Text(
                            text = "3. 极简导入方式（自动迁入应用内部，防系统误删）：\n" +
                                    "• 方式一：下载下方压缩包 (.zip / .tar.bz2 / .tar.gz) 后，无需手动解压，直接在 App 中点击【选压缩包 / .onnx】导入即可！\n" +
                                    "• 方式二：若只保留了单个 Kokoro 的 model.onnx 文件，直接选该 .onnx 导入，App 会自动附带 tokens.txt、voices.bin 与英语词典到应用内部高速存储！",
                            color = AccentOrange,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Button(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("kokoro_mirror_url", ModelDirectoryInspector.KOKORO_FAST_MIRROR_URL))
                                Toast.makeText(context, "✅ 已复制国内极速下载直链到剪贴板！", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = DarkBackground)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("复制国内镜像直链 (推荐，速度快)", color = DarkBackground, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("kokoro_official_url", ModelDirectoryInspector.KOKORO_OFFICIAL_URL))
                                Toast.makeText(context, "✅ 已复制 GitHub 官方下载直链到剪贴板！", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentOrange),
                            border = androidx.compose.foundation.BorderStroke(1.dp, AccentOrange),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("复制 GitHub 官方下载直链", fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showKokoroGuideDialog = false }) {
                        Text("我知道了", color = AccentOrange, fontWeight = FontWeight.Bold)
                    }
                },
                containerColor = CardBackground
            )
        }
    }
}

/**
 * 模块一：当前真实已激活模型与 Native 状态核验卡片
 */
@Composable
private fun ActiveModelVerificationCard(
    activeModelName: String,
    sampleRate: Int,
    totalSpeakers: Int,
    engineState: EngineState,
    capabilityProfile: ModelCapabilityProfile
) {
    val isReady = engineState == EngineState.READY
    val statusDotColor = if (isReady) EditorialEmeraldBright else WarmGoldLight

    ObsidianBannerCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "当前激活模型状态",
                        color = EditorialInkOnDarkMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(1.dp, WarmGold.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = capabilityProfile.badgeLabel,
                        color = WarmGoldLight,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = activeModelName,
                color = WarmGoldLight,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (engineState == EngineState.UNINITIALIZED && sampleRate == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "离线引擎: 待导入",
                            style = TextStyle(fontFamily = FontFamily.Monospace),
                            color = WarmGoldLight,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(EditorialEmeraldBright.copy(alpha = 0.15f))
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "在线/系统保底: 可用",
                            style = TextStyle(fontFamily = FontFamily.Monospace),
                            color = EditorialEmeraldBright,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "当前自动使用在线词典原声与系统 TTS 发音；导入离线模型后可开启全离线合成。",
                    color = EditorialInkOnDarkMuted,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "采样率: ${sampleRate} Hz",
                            style = TextStyle(fontFamily = FontFamily.Monospace),
                            color = EditorialInkOnDark,
                            fontSize = 11.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "发音人数: $totalSpeakers 人",
                            style = TextStyle(fontFamily = FontFamily.Monospace),
                            color = EditorialInkOnDark,
                            fontSize = 11.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(statusDotColor.copy(alpha = 0.15f))
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "引擎状态: ${engineState.name}",
                            style = TextStyle(fontFamily = FontFamily.Monospace),
                            color = statusDotColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (engineState == EngineState.INITIALIZING) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = WarmGoldLight,
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("正在通过 JNI 构建 Native 实例，请稍候...", color = EditorialInkOnDarkMuted, fontSize = 12.sp)
                }
            }
        }
    }
}

/**
 * 模块二：导入实时进度卡片 (防大文件复制假死)
 */
@Composable
private fun ImportProgressCard(importProgress: com.k2fsa.sherpa.onnx.dictation.engine.ImportProgressState) {
    val isDark = LocalAppColors.current.isDark
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = if (isDark) Color(0xFF1F2438) else Color(0xFFFFFBEB)),
        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(AccentOrange))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = AccentOrange,
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = importProgress.title,
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "${(importProgress.progress * 100).toInt()}%",
                    color = AccentOrange,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            val progressDetail = if (importProgress.totalBytes > 0L) {
                "正在处理: ${importProgress.currentFileName} (${ModelDirectoryInspector.formatFileSize(importProgress.processedBytes)} / ${ModelDirectoryInspector.formatFileSize(importProgress.totalBytes)})"
            } else {
                "正在处理: ${importProgress.currentFileName}"
            }
            Text(
                text = progressDetail,
                color = TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            LinearProgressIndicator(
                progress = { importProgress.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = AccentOrange,
                trackColor = CardHighlight
            )
        }
    }
}

/**
 * 模块三：应用内部模型双轨导入控制卡片
 */
@Composable
private fun ModelImportActionCard(
    onImportFolder: () -> Unit,
    onImportFile: () -> Unit,
    onShowKokoroGuide: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    EditorialCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EditorialDownloadIcon(18)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "导入离线 TTS 模型 (存入应用内部)",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Kokoro 获取指南 ›",
                    color = if (isDark) WarmGoldLight else WarmGoldDark,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { onShowKokoroGuide() }
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = "支持 .zip / .tar.bz2 / .tar.gz 压缩包、单个 model.onnx 或模型文件夹；自动移入应用内部高速存储，防系统清理误删",
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EditorialObsidianButton(
                    text = "选压缩包 / .onnx",
                    onClick = onImportFile,
                    modifier = Modifier.weight(1f),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.InsertDriveFile,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = if (isDark) EditorialSurfaceDark else EditorialInkOnDark
                        )
                    }
                )
                EditorialOatButton(
                    text = "选模型文件夹",
                    onClick = onImportFolder,
                    modifier = Modifier.weight(1f),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = if (isDark) WarmGoldLight else WarmGoldDark
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardHighlight)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "存储引擎: 应用内部私有高速存储 (防系统大文件清理 · 原生全速推理)",
                    style = TextStyle(fontFamily = FontFamily.Monospace),
                    color = TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 模块四：扫描到的模型项条目卡片 (支持 PyTorch 异常诊断、补充导入与删除)
 */
@Composable
private fun ScannedModelItemCard(
    model: ScannedModel,
    isActive: Boolean,
    onActivate: () -> Unit,
    onDelete: () -> Unit,
    onSupplementFiles: () -> Unit,
    onShowGuide: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalAppColors.current.isDark
    val borderColor = when {
        isActive -> WarmGold
        !model.isUsable -> WarmGoldDark
        else -> CardBorder
    }

    EditorialCard(borderColor = borderColor) {
        Row(modifier = Modifier.fillMaxWidth()) {
            if (isActive) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(104.dp)
                        .background(WarmGold)
                )
            }
            Column(modifier = Modifier.weight(1f).padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = model.displayName,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (!model.isUsable) (if (isDark) Color(0xFF451A03) else Color(0xFFFEF3C7)) else CardHighlight)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = model.modelType.badge,
                            color = if (!model.isUsable) (if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)) else AccentOrange,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (isDark) Color(0xFF14241C) else EditorialEmeraldSoft)
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "● 已激活",
                                color = if (isDark) EditorialEmeraldBright else EditorialEmerald,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else if (model.isUsable) {
                        EditorialObsidianButton(
                            text = "激活使用",
                            onClick = onActivate,
                            modifier = Modifier
                        )
                    }

                    // 内部已导入模型支持直接删除清理空间
                    if (model.isInternalPrivate || model.isExternal) {
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "删除模型",
                                tint = Color(0xFFEF4444).copy(alpha = 0.8f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "应用内部高速存储 · 大小: ${ModelDirectoryInspector.formatFileSize(model.sizeBytes)}",
                color = TextSecondary,
                fontSize = 11.sp
            )

            // 扫描到的文件概要信息
            if (model.detectedFilesSummary.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "包含文件: ${model.detectedFilesSummary.take(3).joinToString(", ")}${if (model.detectedFilesSummary.size > 3) " 等共 ${model.detectedFilesSummary.size} 个文件" else ""}",
                    color = TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 格式不兼容或组件缺失的极客级诊断面板
            if (!model.isUsable) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF22170C))
                        .border(1.dp, Color(0xFFD97706), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = model.diagnosticMessage,
                        color = Color(0xFFFDE68A),
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )

                    if (model.modelType == ModelArchitecture.PYTORCH_WEIGHTS) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("kokoro_fast_url", ModelDirectoryInspector.KOKORO_FAST_MIRROR_URL))
                                    Toast.makeText(context, "✅ 已复制 Kokoro ONNX 极速下载直链！", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(32.dp)
                            ) {
                                Text("复制 ONNX 下载直链", color = DarkBackground, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = onShowGuide,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentOrange),
                                border = androidx.compose.foundation.BorderStroke(1.dp, AccentOrange),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(32.dp)
                            ) {
                                Text("查看转换指南", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onSupplementFiles,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                        ) {
                            Text("补充导入缺失文件 (tokens.txt / voices.bin / lexicon)", color = DarkBackground, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        }
    }
}

/**
 * 模块五：试听输入框与“schedule”对比快捷标签
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeakerPreviewInputSection(
    previewText: String,
    onTextChange: (String) -> Unit,
    onQuickChipSelected: (String) -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    EditorialCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EditorialMicIcon(18)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "发音人试听台 (英美音判别实验室)",
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "点击下方快捷词，立刻听出美音与英音在词首音标上的截然不同！",
                color = TextMuted,
                fontSize = 11.5.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = previewText,
                onValueChange = onTextChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = false,
                maxLines = 3,
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = WarmGold,
                    unfocusedBorderColor = CardBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = DarkBackground,
                    unfocusedContainerColor = DarkBackground
                ),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 快捷词选择标签流
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickPreviewChip(
                    label = "promise (长词真语音能量检验)",
                    isEmphasized = true,
                    onClick = { onQuickChipSelected("promise") }
                )
                QuickPreviewChip(
                    label = "keep a promise (短语防截断与 a 弱读)",
                    isEmphasized = true,
                    onClick = { onQuickChipSelected("keep a promise") }
                )
                QuickPreviewChip(
                    label = "do sth. for sb. (缩写展开)",
                    isEmphasized = true,
                    onClick = { onQuickChipSelected("do sth. for sb.") }
                )
                QuickPreviewChip(
                    label = "sb.'s book (所有格缩写)",
                    isEmphasized = true,
                    onClick = { onQuickChipSelected("sb.'s book") }
                )
                QuickPreviewChip(
                    label = "baptise (英式同音映射)",
                    onClick = { onQuickChipSelected("baptise") }
                )
                QuickPreviewChip(
                    label = "connect (降调防上扬)",
                    onClick = { onQuickChipSelected("connect") }
                )
                QuickPreviewChip(
                    label = "bet (极短词)",
                    onClick = { onQuickChipSelected("bet") }
                )
                QuickPreviewChip(
                    label = "deed",
                    onClick = { onQuickChipSelected("deed") }
                )
                QuickPreviewChip(
                    label = "schedule (美/sked/ vs 英/shed/)",
                    onClick = { onQuickChipSelected("schedule") }
                )
            }

            // 实时发音诊断测试反馈栏 (修复为高对比度曜石黑终端卡片)
            val diagnostic by TtsDiagnosticState.lastDiagnostic.collectAsState()
            val currentDiagnostic = diagnostic
            if (currentDiagnostic != null) {
                Spacer(modifier = Modifier.height(14.dp))
                val chipColor = if (currentDiagnostic.isFallback) WarmGoldLight else EditorialEmeraldBright
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isDark) Color(0xFF1A1A1E) else EditorialSurfaceDark)
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(chipColor)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "发音实时诊断反馈",
                                color = WarmGoldLight,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(chipColor.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (currentDiagnostic.isFallback) "已触发网络/原生保底" else "本地引擎直通",
                                style = TextStyle(fontFamily = FontFamily.Monospace),
                                color = chipColor,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = currentDiagnostic.statusMessage,
                        style = TextStyle(fontFamily = FontFamily.Monospace),
                        color = EditorialInkOnDark,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickPreviewChip(
    label: String,
    isEmphasized: Boolean = false,
    onClick: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val chipBg = if (isEmphasized) {
        if (isDark) Color(0xFF282115) else EditorialGoldSoft
    } else {
        CardHighlight
    }
    val chipBorder = if (isEmphasized) EditorialGoldBorder else CardBorder
    val textColor = if (isEmphasized) {
        if (isDark) WarmGoldLight else WarmGoldDark
    } else {
        TextPrimary
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(chipBg)
            .border(1.dp, chipBorder, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 11.5.sp,
            fontWeight = if (isEmphasized) FontWeight.Medium else FontWeight.Normal
        )
    }
}

/**
 * 模块六：模型能力智能探测面板 (严格依据实际模型特征展开)
 */
@Composable
private fun DynamicModelCapabilitySection(
    profile: ModelCapabilityProfile,
    settings: com.k2fsa.sherpa.onnx.dictation.model.GlobalTtsSettings,
    playingSpeakerId: Int?,
    onPlaySpeaker: (Int) -> Unit,
    onSetUsSpeaker: (Int) -> Unit,
    onSetUkSpeaker: (Int) -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    EditorialCard {
        Column(modifier = Modifier.padding(16.dp)) {
            // 情况 0: 尚未导入离线模型 (使用在线/系统保底)
            if (profile.speakerCount <= 0) {
                Column {
                    Text(
                        text = "未加载离线发音人",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "当前试听将通过在线词典真人原声或系统 TTS 保底播放；导入离线模型后可在此切换多发音人音色。",
                        color = TextMuted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    EditorialObsidianButton(
                        text = if (playingSpeakerId == 0) "正在试听..." else "试听当前保底发音",
                        onClick = { onPlaySpeaker(0) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            // 情况 1: 单发音人模型
            else if (profile.isSingleSpeaker) {
                Column {
                    Text(
                        text = "单发音人专属控制",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "当前模型为单发音人结构，不支持在模型内部划分英美音",
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    EditorialObsidianButton(
                        text = if (playingSpeakerId == 0) "正在试听..." else "试听模型当前发音",
                        onClick = { onPlaySpeaker(0) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            // 情况 2: Kokoro 多口音模型 (美式 0~5 vs 英式 6~10)
            else if (profile.accentCapability == ModelAccentCapability.KOKORO_MULTI) {
                Column {
                    var selectedAccentTab by remember { mutableIntStateOf(0) }
                    TabRow(
                        selectedTabIndex = selectedAccentTab,
                        containerColor = CardHighlight,
                        contentColor = TextPrimary,
                        indicator = { tabPositions ->
                            if (selectedAccentTab in tabPositions.indices) {
                                TabRowDefaults.SecondaryIndicator(
                                    Modifier.tabIndicatorOffset(tabPositions[selectedAccentTab]),
                                    color = WarmGold
                                )
                            }
                        }
                    ) {
                        Tab(
                            selected = selectedAccentTab == 0,
                            onClick = { selectedAccentTab = 0 },
                            text = { Text("美音发音人 (${profile.usSpeakers.size})", fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
                        )
                        Tab(
                            selected = selectedAccentTab == 1,
                            onClick = { selectedAccentTab = 1 },
                            text = { Text("英音发音人 (${profile.ukSpeakers.size})", fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    val displaySpeakers = if (selectedAccentTab == 0) profile.usSpeakers else profile.ukSpeakers
                    val activeSid = if (selectedAccentTab == 0) settings.usSlot.speakerId else settings.ukSlot.speakerId

                    displaySpeakers.forEach { speaker ->
                        KokoroSpeakerRowItem(
                            speaker = speaker,
                            isSelected = (speaker.id == activeSid),
                            isPlaying = (playingSpeakerId == speaker.id),
                            onSelect = {
                                if (selectedAccentTab == 0) onSetUsSpeaker(speaker.id) else onSetUkSpeaker(speaker.id)
                            },
                            onPreview = { onPlaySpeaker(speaker.id) }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
            // 情况 3: 通用多发音人模型
            else {
                Column {
                    Text(
                        text = "多发音人试听矩阵 (共 ${profile.speakerCount} 人)",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    profile.allSpeakers.take(16).forEach { speaker ->
                        KokoroSpeakerRowItem(
                            speaker = speaker,
                            isSelected = (settings.usSlot.speakerId == speaker.id),
                            isPlaying = (playingSpeakerId == speaker.id),
                            onSelect = { onSetUsSpeaker(speaker.id) },
                            onPreview = { onPlaySpeaker(speaker.id) }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }

            // 情况 4: 音色克隆能力探测 (仅在支持音色克隆时展示)
            if (profile.supportsVoiceCloning) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(thickness = 0.6.dp, color = CardBorder)
                Spacer(modifier = Modifier.height(10.dp))
                Column {
                    Text(
                        "音色克隆工作台已就绪",
                        color = if (isDark) WarmGoldLight else WarmGoldDark,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text("支持参考音频抽取自定义声纹嵌入向量", color = TextSecondary, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun KokoroSpeakerRowItem(
    speaker: SpeakerInfo,
    isSelected: Boolean,
    isPlaying: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val rowBg = if (isSelected) {
        if (isDark) Color(0xFF282115) else EditorialGoldSoft
    } else {
        DarkBackground
    }
    val rowBorder = if (isSelected) WarmGold else CardBorder
    val borderWidth = if (isSelected) 1.5.dp else 1.dp

    val titleColor = if (isSelected) {
        if (isDark) WarmGoldLight else WarmGoldDark
    } else {
        TextPrimary
    }

    val listenBtnBg = if (isPlaying) {
        if (isDark) WarmGold else EditorialSurfaceDark
    } else {
        CardBackground
    }
    val listenBtnText = if (isPlaying) {
        if (isDark) EditorialSurfaceDark else EditorialInkOnDark
    } else {
        TextPrimary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(rowBg)
            .border(borderWidth, rowBorder, RoundedCornerShape(16.dp))
            .clickable { onSelect() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = isSelected,
                onClick = onSelect,
                colors = RadioButtonDefaults.colors(
                    selectedColor = WarmGold,
                    unselectedColor = TextMuted
                )
            )
            Spacer(modifier = Modifier.width(4.dp))
            Column {
                Text(
                    text = "${speaker.name} (ID: ${speaker.id})",
                    style = TextStyle(fontFamily = FontFamily.Monospace),
                    color = titleColor,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = speaker.description,
                    color = TextSecondary,
                    fontSize = 11.5.sp
                )
            }
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(listenBtnBg)
                .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                .clickable { onPreview() }
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text(
                text = if (isPlaying) "播报中" else "▶ 试听",
                color = listenBtnText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/**
 * 模块七：模型底层推理与声学参数折叠面板 (实时透传至 Native OfflineTtsConfig)
 */
@Composable
private fun AdvancedModelParamsCard(
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    architecture: ModelArchitecture,
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    numThreads: Int,
    onNumThreadsChange: (Int) -> Unit,
    maxSentences: Int,
    onMaxSentencesChange: (Int) -> Unit,
    noiseScale: Float,
    onNoiseScaleChange: (Float) -> Unit,
    noiseScaleW: Float,
    onNoiseScaleWChange: (Float) -> Unit,
    lengthScale: Float,
    onLengthScaleChange: (Float) -> Unit,
    onResetDefaults: () -> Unit,
    onApplyParams: () -> Unit
) {
    EditorialCard(modifier = Modifier.animateContentSize()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpand() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EditorialSlidersIcon(16)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "模型底层推理与声学参数",
                        color = TextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TextSecondary
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.padding(top = 14.dp)) {
                    Text(
                        text = "通用推理参数 (所有模型通用)",
                        color = AccentOrange,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // 1. 语速调节
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("语速缩放 (speed)", color = TextPrimary, fontSize = 13.sp)
                        Text("${String.format("%.2f", speed)}x", color = AccentOrange, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = speed.coerceIn(0.5f, 2.0f),
                        onValueChange = onSpeedChange,
                        valueRange = 0.5f..2.0f,
                        steps = 29,
                        colors = SliderDefaults.colors(thumbColor = AccentOrange, activeTrackColor = AccentOrange)
                    )

                    // 2. CPU 推理线程数
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("CPU 推理线程数 (numThreads)", color = TextPrimary, fontSize = 13.sp)
                        Text("$numThreads 核", color = AccentOrange, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = numThreads.toFloat().coerceIn(1f, 8f),
                        onValueChange = { onNumThreadsChange(it.toInt()) },
                        valueRange = 1f..8f,
                        steps = 6,
                        colors = SliderDefaults.colors(thumbColor = AccentOrange, activeTrackColor = AccentOrange)
                    )

                    // 3. 最大分句缓存数
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("最大分句缓存数 (maxNumSentences)", color = TextPrimary, fontSize = 13.sp)
                        Text("$maxSentences 句", color = AccentOrange, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = maxSentences.toFloat().coerceIn(1f, 20f),
                        onValueChange = { onMaxSentencesChange(it.toInt()) },
                        valueRange = 1f..20f,
                        steps = 18,
                        colors = SliderDefaults.colors(thumbColor = AccentOrange, activeTrackColor = AccentOrange)
                    )

                    // VITS / Piper 专属声学参数 (Kokoro 自动隐藏)
                    if (architecture == ModelArchitecture.VITS_PIPER || architecture == ModelArchitecture.UNKNOWN) {
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(thickness = 0.6.dp, color = CardBorder)
                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "VITS / Piper 专属声学参数",
                            color = AccentOrange,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // 情感与语调丰富度 (noiseScale)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("语调丰富度 (noiseScale)", color = TextPrimary, fontSize = 13.sp)
                            Text(String.format("%.3f", noiseScale), color = AccentOrange, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = noiseScale.coerceIn(0.1f, 1.5f),
                            onValueChange = onNoiseScaleChange,
                            valueRange = 0.1f..1.5f,
                            colors = SliderDefaults.colors(thumbColor = AccentOrange, activeTrackColor = AccentOrange)
                        )

                        // 音素节奏波动 (noiseScaleW)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("音素节奏波动 (noiseScaleW)", color = TextPrimary, fontSize = 13.sp)
                            Text(String.format("%.3f", noiseScaleW), color = AccentOrange, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = noiseScaleW.coerceIn(0.1f, 1.5f),
                            onValueChange = onNoiseScaleWChange,
                            valueRange = 0.1f..1.5f,
                            colors = SliderDefaults.colors(thumbColor = AccentOrange, activeTrackColor = AccentOrange)
                        )

                        // 底层长度缩放 (lengthScale)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("底层长度缩放 (lengthScale)", color = TextPrimary, fontSize = 13.sp)
                            Text(String.format("%.2f", lengthScale), color = AccentOrange, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = lengthScale.coerceIn(0.5f, 2.0f),
                            onValueChange = onLengthScaleChange,
                            valueRange = 0.5f..2.0f,
                            colors = SliderDefaults.colors(thumbColor = AccentOrange, activeTrackColor = AccentOrange)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        EditorialOatButton(
                            text = "恢复默认",
                            onClick = onResetDefaults,
                            modifier = Modifier.weight(1f)
                        )
                        EditorialObsidianButton(
                            text = "应用声学参数",
                            onClick = onApplyParams,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
