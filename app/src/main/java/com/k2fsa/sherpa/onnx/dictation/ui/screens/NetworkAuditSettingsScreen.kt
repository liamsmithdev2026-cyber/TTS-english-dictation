package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.k2fsa.sherpa.onnx.dictation.engine.DictionaryAudioFallback
import com.k2fsa.sherpa.onnx.dictation.engine.ExternalTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.model.AccentType
import com.k2fsa.sherpa.onnx.dictation.repository.NetworkAudioSettingsRepository
import com.k2fsa.sherpa.onnx.dictation.repository.NetworkAuditRecord
import com.k2fsa.sherpa.onnx.dictation.repository.NetworkTimeoutPreset
import com.k2fsa.sherpa.onnx.dictation.repository.OnlineProviderOrder
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialCard
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialGoldSwitch
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialOatButton
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialObsidianButton
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSegmentedBar
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSubScreenHeader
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
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSlate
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetworkAuditSettingsScreen(
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalAppColors.current.isDark

    val settings by NetworkAudioSettingsRepository.settingsFlow.collectAsState()
    val auditLogs by NetworkAudioSettingsRepository.auditLogsFlow.collectAsState()
    val currentAccent by ExternalTtsEngineManager.currentAccent.collectAsState()
    val isUk = (currentAccent == AccentType.UK)

    var isOnline by remember { mutableStateOf(DictionaryAudioFallback.isNetworkAvailable(context)) }
    var cacheStats by remember { mutableStateOf(DictionaryAudioFallback.getCacheStats(context)) }
    var cachedFiles by remember { mutableStateOf(DictionaryAudioFallback.listCachedAudioFiles(context)) }

    var probeWord by remember { mutableStateOf("disjunction") }
    var isProbing by remember { mutableStateOf(false) }
    var probeFeedback by remember { mutableStateOf<String?>(null) }

    var customTemplateDraft by remember(settings.customAudioUrlTemplate) {
        mutableStateOf(settings.customAudioUrlTemplate)
    }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var expandCacheList by remember { mutableStateOf(false) }

    fun refreshCacheAndConnectivity() {
        isOnline = DictionaryAudioFallback.isNetworkAvailable(context)
        cacheStats = DictionaryAudioFallback.getCacheStats(context)
        cachedFiles = DictionaryAudioFallback.listCachedAudioFiles(context)
    }

    LaunchedEffect(Unit) {
        NetworkAudioSettingsRepository.initialize(context)
        refreshCacheAndConnectivity()
    }

    val greenColor = if (isDark) EditorialEmeraldBright else EditorialEmerald
    val blueColor = EditorialSlate
    val amberColor = if (isDark) WarmGoldLight else WarmGoldDark
    val redColor = EditorialTerracotta

    if (showClearCacheConfirm) {
        AlertDialog(
            onDismissRequest = { showClearCacheConfirm = false },
            containerColor = CardBackground,
            shape = RoundedCornerShape(16.dp),
            title = {
                Text("确认清空在线音频缓存？", color = TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = "将删除本地 ${cacheStats.fileCount} 条已缓存的在线真人发音 MP3（共 ${formatBytes(cacheStats.totalBytes)}）以及长按优先标记，不会影响词书内容和学习记录。",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearCacheConfirm = false
                        val deleted = DictionaryAudioFallback.clearAllCache(context)
                        refreshCacheAndConnectivity()
                        Toast.makeText(context, "已清空 $deleted 个在线音频缓存", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("清空", color = redColor, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheConfirm = false }) {
                    Text("取消", color = TextSecondary)
                }
            }
        )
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. 顶部栏
            item {
                EditorialSubScreenHeader(
                    title = "联网审查与自定义",
                    subtitle = "透视在线发音如何工作 · 自定义线路与抓包审计",
                    onBack = onBack,
                    trailing = {
                        val pillBg = if (isOnline) {
                            if (isDark) Color(0xFF14241C) else EditorialEmeraldSoft
                        } else {
                            if (isDark) Color(0xFF282115) else EditorialGoldSoft
                        }
                        val pillText = if (isOnline) greenColor else amberColor
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(pillBg)
                                .clickable { refreshCacheAndConnectivity() }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (isOnline) "● 网络畅通" else "○ 当前离线",
                                color = pillText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                )
            }

            // 2. 卡片一：【它是怎么联网的】四级发音原理透明图解
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "它是怎么联网发音的？（四级防呆管线）",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "当前口音: ${if (isUk) "英音 UK (type=1 / lan=uk)" else "美音 US (type=2 / lan=en)"} · 断网 0ms 跳过不卡死",
                            style = TextStyle(fontFamily = FontFamily.Monospace),
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        PipelineStepRow(
                            step = "1",
                            title = "本地 Kokoro 词典校验",
                            desc = "先核对 15.8 万离线词库；未收录词（如 disjunction / 衍生变形词）会直接放行，绝不再硬塞句号杂音。",
                            circleBg = EditorialSurfaceDark,
                            circleText = WarmGoldLight,
                            circleBorder = Color.Transparent
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        PipelineStepRow(
                            step = "2",
                            title = "本地 MP3 永久缓存库",
                            desc = "优先检索 files/dict_fallback_audio；长按“联网查音”或开启全局缓存优先时，命中即 0 流量秒播。",
                            circleBg = if (isDark) Color(0xFF282115) else EditorialGoldSoft,
                            circleText = amberColor,
                            circleBorder = EditorialGoldBorder
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        PipelineStepRow(
                            step = "3",
                            title = "在线词典接口拉取并落盘",
                            desc = "当前策略：${settings.providerOrder.label}（${settings.providerOrder.summary}）。下载后的 MP3 永久缓存供离线复用。",
                            circleBg = if (isDark) Color(0xFF282115) else EditorialGoldSoft,
                            circleText = amberColor,
                            circleBorder = EditorialGoldBorder
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        PipelineStepRow(
                            step = "4",
                            title = "Android 系统原生 TTS 兜底",
                            desc = "如果手动关闭了自动联网或处于飞行模式且无本地缓存，立即转交手机系统 TTS 朗读。",
                            circleBg = CardHighlight,
                            circleText = TextSecondary,
                            circleBorder = CardBorder
                        )
                    }
                }
            }

            // 3. 卡片二：实时联网探测与试听工具
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "联网发音实时探测与试听",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "输入任意单词或短语，实测当前路由接口耗时、HTTP 状态码与播放效果",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("disjunction", "lopsidedness", "in instalments").forEach { sample ->
                                val selected = probeWord == sample
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) (if (isDark) Color(0xFF282115) else EditorialGoldSoft) else CardHighlight)
                                        .border(1.dp, if (selected) EditorialGoldBorder else CardBorder, RoundedCornerShape(8.dp))
                                        .clickable { probeWord = sample }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = sample,
                                        style = TextStyle(fontFamily = FontFamily.Monospace),
                                        color = if (selected) amberColor else TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = probeWord,
                                onValueChange = { probeWord = it },
                                singleLine = true,
                                placeholder = { Text("输入测试英文词或短语", color = TextMuted, fontSize = 13.sp) },
                                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.5.sp),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = WarmGold,
                                    unfocusedBorderColor = CardBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                    focusedContainerColor = DarkBackground,
                                    unfocusedContainerColor = DarkBackground
                                )
                            )

                            EditorialObsidianButton(
                                text = if (isProbing) "探测中..." else "探测播放",
                                enabled = !isProbing,
                                onClick = {
                                    val target = probeWord.trim()
                                    if (target.isBlank() || isProbing) return@EditorialObsidianButton
                                    isProbing = true
                                    probeFeedback = null
                                    scope.launch(Dispatchers.IO) {
                                        val start = System.currentTimeMillis()
                                        val res = DictionaryAudioFallback.fetchOnlinePronunciationAndRecord(
                                            context = context,
                                            rawWord = target,
                                            isUk = isUk,
                                            auditActionType = "联网探测",
                                            pinAfterFetch = false
                                        )
                                        val elapsed = System.currentTimeMillis() - start
                                        if (res.audioDownloaded) {
                                            DictionaryAudioFallback.playCachedAudioIfExists(context, target, isUk)
                                        }
                                        withContext(Dispatchers.Main) {
                                            isProbing = false
                                            refreshCacheAndConnectivity()
                                            probeFeedback = if (res.audioDownloaded) {
                                                val ph = if (isUk) res.phoneticUk.ifBlank { res.phoneticUs } else res.phoneticUs.ifBlank { res.phoneticUk }
                                                val phText = if (ph.isNotBlank()) " · 音标 [$ph]" else ""
                                                "探测成功并已播放：${formatBytes(res.mp3SizeBytes)}，总耗时 ${elapsed}ms$phText"
                                            } else {
                                                "探测失败：${res.errorMessage}"
                                            }
                                        }
                                    }
                                }
                            )
                        }

                        if (!probeFeedback.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = probeFeedback!!,
                                color = if (probeFeedback!!.startsWith("探测成功")) greenColor else redColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // 4. 卡片三：自定义联网策略与接口模板
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "自定义联网策略",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        NetworkSwitchRow(
                            title = "生词自动联网保底",
                            subtitle = "本地词典未收录时自动联网下载并永久缓存；关闭即纯离线运行",
                            checked = settings.autoOnlineFallbackEnabled,
                            onCheckedChange = { enabled ->
                                NetworkAudioSettingsRepository.updateSettings(context) {
                                    it.copy(autoOnlineFallbackEnabled = enabled)
                                }
                            }
                        )
                        NetworkSwitchRow(
                            title = "短语允许在线发音兜底",
                            subtitle = "短语包含未收录词时，允许走在线接口朗读整句并缓存",
                            checked = settings.allowPhraseOnlineFallback,
                            onCheckedChange = { enabled ->
                                NetworkAudioSettingsRepository.updateSettings(context) {
                                    it.copy(allowPhraseOnlineFallback = enabled)
                                }
                            }
                        )
                        NetworkSwitchRow(
                            title = "已缓存真人原声全局优先",
                            subtitle = "若本地已有下载保存的 MP3，听写与点读优先播真人原声而非离线 TTS",
                            checked = settings.preferCachedAudioOverLocal,
                            onCheckedChange = { enabled ->
                                NetworkAudioSettingsRepository.updateSettings(context) {
                                    it.copy(preferCachedAudioOverLocal = enabled)
                                }
                            }
                        )
                        NetworkSwitchRow(
                            title = "长按查音同步抓取在线音标",
                            subtitle = "长按点击“联网查音并记录”时自动拉取有道音标回填词书",
                            checked = settings.fetchOnlinePhoneticOnLookup,
                            onCheckedChange = { enabled ->
                                NetworkAudioSettingsRepository.updateSettings(context) {
                                    it.copy(fetchOnlinePhoneticOnLookup = enabled)
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "联网数据源优先级",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        val providerEntries = OnlineProviderOrder.entries
                        EditorialSegmentedBar(
                            labels = providerEntries.map { it.label },
                            selectedIndex = providerEntries.indexOf(settings.providerOrder).coerceAtLeast(0),
                            onSelect = { idx ->
                                NetworkAudioSettingsRepository.updateSettings(context) {
                                    it.copy(providerOrderCode = providerEntries[idx].code)
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = settings.providerOrder.summary,
                            color = TextMuted,
                            fontSize = 11.sp
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "网络超时容忍档位",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        val timeoutEntries = NetworkTimeoutPreset.entries
                        EditorialSegmentedBar(
                            labels = timeoutEntries.map { it.label },
                            selectedIndex = timeoutEntries.indexOf(settings.timeoutPreset).coerceAtLeast(0),
                            onSelect = { idx ->
                                NetworkAudioSettingsRepository.updateSettings(context) {
                                    it.copy(timeoutPresetCode = timeoutEntries[idx].code)
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "自定义在线发音直链模板（高级）",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "支持占位符：{word}（词条）、{accent_youdao}（1英/2美）、{accent_lan}（uk/en）",
                            style = TextStyle(fontFamily = FontFamily.Monospace),
                            color = TextMuted,
                            fontSize = 10.5.sp,
                            lineHeight = 15.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = customTemplateDraft,
                            onValueChange = { customTemplateDraft = it },
                            placeholder = {
                                Text(
                                    text = "留空则使用默认内置双源；可填 https://...{word}",
                                    color = TextMuted,
                                    fontSize = 12.sp
                                )
                            },
                            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = WarmGold,
                                unfocusedBorderColor = CardBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedContainerColor = DarkBackground,
                                unfocusedContainerColor = DarkBackground
                            )
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            EditorialObsidianButton(
                                text = "保存模板",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val cleanTpl = customTemplateDraft.trim()
                                    if (cleanTpl.isNotBlank() && !cleanTpl.startsWith("http://") && !cleanTpl.startsWith("https://")) {
                                        Toast.makeText(context, "直链模板必须以 http:// 或 https:// 开头", Toast.LENGTH_SHORT).show()
                                        return@EditorialObsidianButton
                                    }
                                    NetworkAudioSettingsRepository.updateSettings(context) {
                                        it.copy(
                                            customAudioUrlTemplate = cleanTpl,
                                            providerOrderCode = if (cleanTpl.isNotBlank()) OnlineProviderOrder.CUSTOM_FIRST.code else it.providerOrderCode
                                        )
                                    }
                                    Toast.makeText(
                                        context,
                                        if (cleanTpl.isBlank()) "已清除自定义模板" else "已保存自定义直链并设为优先路线",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                            EditorialOatButton(
                                text = "恢复默认",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    customTemplateDraft = ""
                                    NetworkAudioSettingsRepository.updateSettings(context) {
                                        it.copy(
                                            customAudioUrlTemplate = "",
                                            providerOrderCode = OnlineProviderOrder.YOUDAO_FIRST.code
                                        )
                                    }
                                    Toast.makeText(context, "已恢复默认（有道优先 + 百度兜底）", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }
            }

            // 5. 卡片四：本地已缓存真人原声管理
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "本地已缓存真人原声",
                                    color = TextPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "共 ${cacheStats.fileCount} 个文件 (${formatBytes(cacheStats.totalBytes)}) · 锁定优先 ${cacheStats.pinnedCount} 词",
                                    style = TextStyle(fontFamily = FontFamily.Monospace),
                                    color = TextSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                            if (cacheStats.fileCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (isDark) Color(0xFF2B1917) else EditorialTerracottaSoft)
                                        .clickable { showClearCacheConfirm = true }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "清空缓存",
                                        color = EditorialTerracotta,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        if (cachedFiles.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (expandCacheList) "▲ 收起缓存明细" else "▼ 查看最近已缓存文件 (${cachedFiles.size})",
                                color = amberColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { expandCacheList = !expandCacheList }
                            )
                        }

                        if (expandCacheList && cachedFiles.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                cachedFiles.take(30).forEach { entry ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(CardHighlight)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = entry.wordDisplay,
                                                    color = TextPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = entry.accentLabel,
                                                    color = amberColor,
                                                    fontSize = 10.sp
                                                )
                                                if (entry.isPinned) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "★锁定优先",
                                                        color = amberColor,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "${formatBytes(entry.sizeBytes)} · ${entry.file.name}",
                                                style = TextStyle(fontFamily = FontFamily.Monospace),
                                                color = TextMuted,
                                                fontSize = 10.sp
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                scope.launch(Dispatchers.IO) {
                                                    DictionaryAudioFallback.playMp3File(entry.file)
                                                }
                                            }
                                        ) {
                                            Text("试听", color = greenColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        TextButton(
                                            onClick = {
                                                DictionaryAudioFallback.deleteCacheFile(entry.file)
                                                refreshCacheAndConnectivity()
                                            }
                                        ) {
                                            Text("删除", color = redColor, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6. 实时联网请求审查日志标题
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "实时联网请求审查日志 (最近 ${auditLogs.size} 条)",
                            color = TextPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "完整记录每次联网发音、接口 URL、状态码与耗时，点击可复制排查",
                            color = TextMuted,
                            fontSize = 11.5.sp
                        )
                    }
                    if (auditLogs.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                NetworkAudioSettingsRepository.clearAuditLogs(context)
                                Toast.makeText(context, "审查日志已清空", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text("清空", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }

            if (auditLogs.isEmpty()) {
                item {
                    EditorialCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("暂无联网请求记录", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "本地离线 Kokoro 词典覆盖了大部分词汇。遇到未收录词或点击上方「探测播放」/ 长按「联网查音」时，真实请求流水将实时显示在此。",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            } else {
                items(auditLogs, key = { it.id }) { log ->
                    NetworkAuditLogCard(
                        log = log,
                        isDark = isDark,
                        onCopyUrl = { url ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("url", url))
                            Toast.makeText(context, "已复制请求地址", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(28.dp)) }
        }
    }
}

@Composable
private fun PipelineStepRow(
    step: String,
    title: String,
    desc: String,
    circleBg: Color,
    circleText: Color,
    circleBorder: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(circleBg)
                .then(if (circleBorder != Color.Transparent) Modifier.border(1.dp, circleBorder, CircleShape) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = step,
                style = TextStyle(fontFamily = FontFamily.Monospace),
                color = circleText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = desc, color = TextSecondary, fontSize = 11.5.sp, lineHeight = 16.5.sp)
        }
    }
}

@Composable
private fun NetworkSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = subtitle, color = TextMuted, fontSize = 11.5.sp, lineHeight = 16.sp)
        }
        EditorialGoldSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun NetworkAuditLogCard(
    log: NetworkAuditRecord,
    isDark: Boolean,
    onCopyUrl: (String) -> Unit
) {
    val isCacheHit = log.success && log.actionType == "缓存命中"
    val statusColor = when {
        isCacheHit -> if (isDark) WarmGoldLight else WarmGoldDark
        log.success -> if (isDark) EditorialEmeraldBright else EditorialEmerald
        log.actionType == "纯离线跳过" -> if (isDark) WarmGoldLight else WarmGoldDark
        else -> EditorialTerracotta
    }
    val statusBg = when {
        isCacheHit -> if (isDark) Color(0xFF282115) else EditorialGoldSoft
        log.success -> if (isDark) Color(0xFF14241C) else EditorialEmeraldSoft
        log.actionType == "纯离线跳过" -> if (isDark) Color(0xFF282115) else EditorialGoldSoft
        else -> if (isDark) Color(0xFF2B1917) else EditorialTerracottaSoft
    }
    val timeText = remember(log.timestamp) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(log.timestamp))
    }
    val codeLabel = when {
        log.httpCode > 0 -> "HTTP ${log.httpCode}"
        log.httpCode == -1 -> "离线"
        else -> "拦截"
    }

    EditorialCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = log.word,
                        style = TextStyle(fontFamily = FontFamily.Monospace),
                        color = TextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(statusBg)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${log.actionType} · ${log.provider}",
                            color = statusColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = timeText,
                    style = TextStyle(fontFamily = FontFamily.Monospace),
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "口音 ${log.accent}", style = TextStyle(fontFamily = FontFamily.Monospace), color = TextSecondary, fontSize = 11.sp)
                Text(text = codeLabel, style = TextStyle(fontFamily = FontFamily.Monospace), color = statusColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                if (log.bytes > 0) {
                    Text(text = formatBytes(log.bytes), style = TextStyle(fontFamily = FontFamily.Monospace), color = TextMuted, fontSize = 11.sp)
                }
                if (log.durationMs > 0) {
                    Text(text = "${log.durationMs}ms", style = TextStyle(fontFamily = FontFamily.Monospace), color = TextMuted, fontSize = 11.sp)
                }
            }

            if (log.requestUrl.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CardHighlight)
                        .clickable { onCopyUrl(log.requestUrl) }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = log.requestUrl,
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Text(
                        text = "复制",
                        color = if (isDark) WarmGoldLight else WarmGoldDark,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (log.detail.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = log.detail,
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    return when {
        bytes < 1024L -> "${bytes}B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1fKB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2fMB", bytes / (1024.0 * 1024.0))
    }
}
