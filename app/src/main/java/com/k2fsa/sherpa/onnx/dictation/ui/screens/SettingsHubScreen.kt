package com.k2fsa.sherpa.onnx.dictation.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.k2fsa.sherpa.onnx.dictation.model.AccentType
import com.k2fsa.sherpa.onnx.dictation.repository.NetworkAudioSettingsRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialCalendarIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialCard
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialClipboardIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialDatabaseIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialEyeIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialGlobeIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialMicIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSubScreenHeader
import com.k2fsa.sherpa.onnx.dictation.ui.components.ObsidianBannerCard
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
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldLight

@Composable
fun SettingsHubScreen(
    onBack: () -> Unit,
    onNavigateToVoiceSettings: () -> Unit,
    onNavigateToNetworkAudit: () -> Unit,
    onNavigateToDatabaseSettings: () -> Unit,
    onNavigateToDisplaySettings: () -> Unit,
    onNavigateToGeneralSettings: () -> Unit,
    onNavigateToTemplateManagement: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val isDark = LocalAppColors.current.isDark
    val netSettings by NetworkAudioSettingsRepository.settingsFlow.collectAsState()
    val auditLogs by NetworkAudioSettingsRepository.auditLogsFlow.collectAsState()
    val accent by ExternalTtsEngineManager.currentAccent.collectAsState()

    var cacheStats by remember { mutableStateOf(DictionaryAudioFallback.getCacheStats(context)) }
    var isOnline by remember { mutableStateOf(DictionaryAudioFallback.isNetworkAvailable(context)) }

    LaunchedEffect(auditLogs.size, netSettings) {
        NetworkAudioSettingsRepository.initialize(context)
        cacheStats = DictionaryAudioFallback.getCacheStats(context)
        isOnline = DictionaryAudioFallback.isNetworkAvailable(context)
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
                subtitle = "发音引擎 · 联网审查 · 词库规则与日程透视",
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
                subtitle = "美音/英音切换、Kokoro 与外部模型管理、语速声学调节",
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
                subtitle = "管理【今日完成】跨日队列重置、查看今日召回与明日词单预告",
                iconBg = CardHighlight,
                iconBorder = CardBorder,
                onClick = onNavigateToGeneralSettings,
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

            Spacer(modifier = Modifier.height(28.dp))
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
