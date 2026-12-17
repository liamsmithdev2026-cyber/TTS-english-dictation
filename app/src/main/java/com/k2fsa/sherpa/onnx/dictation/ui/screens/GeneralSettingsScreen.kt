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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.k2fsa.sherpa.onnx.dictation.engine.DailyRecommendationEngine
import com.k2fsa.sherpa.onnx.dictation.engine.DailyRecommendationPlan
import com.k2fsa.sherpa.onnx.dictation.engine.FocusLockManager
import com.k2fsa.sherpa.onnx.dictation.engine.TomorrowForecastItem
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.DictationHistoryRepository
import com.k2fsa.sherpa.onnx.dictation.repository.GeneralSettingsRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialCalendarIcon
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialCard
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialObsidianButton
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSegmentedBar
import com.k2fsa.sherpa.onnx.dictation.ui.components.EditorialSubScreenHeader
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialEmerald
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialEmeraldBright
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialEmeraldSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialGoldSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSlate
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSlateSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialTerracotta
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialTerracottaSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGold
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldLight

@Composable
fun GeneralSettingsScreen(
    repository: WordbookRepository,
    onBack: () -> Unit
) {
    BackHandler {
        onBack()
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dailyProgress by DictationHistoryRepository.dailyProgressFlow.collectAsState()
    val supplementCount by GeneralSettingsRepository.dailyNewWordsSupplement.collectAsState()
    val focusLockEnabled by GeneralSettingsRepository.focusLockEnabled.collectAsState()
    val isServiceConnected by FocusLockManager.isServiceConnectedFlow.collectAsState()

    var isAccessibilityEnabled by remember {
        mutableStateOf(FocusLockManager.isAccessibilityServiceEnabled(context))
    }
    var hasSecureSettingsPerm by remember {
        mutableStateOf(FocusLockManager.hasWriteSecureSettingsPermission(context))
    }
    var pendingAutoEnableAfterAuth by remember { mutableStateOf(false) }
    var showFocusLockGuideDialog by remember { mutableStateOf(false) }

    var todayPlan by remember { mutableStateOf<DailyRecommendationPlan?>(null) }
    var tomorrowForecast by remember { mutableStateOf<List<TomorrowForecastItem>>(emptyList()) }
    var isLoadingData by remember { mutableStateOf(true) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val permNow = FocusLockManager.hasWriteSecureSettingsPermission(context)
                hasSecureSettingsPerm = permNow
                if (permNow && focusLockEnabled && !FocusLockManager.isServiceConnectedFlow.value) {
                    FocusLockManager.ensureAccessibilityEnabledSilently(context)
                }
                val enabledNow = FocusLockManager.isAccessibilityServiceEnabled(context)
                isAccessibilityEnabled = enabledNow
                if (enabledNow && pendingAutoEnableAfterAuth) {
                    pendingAutoEnableAfterAuth = false
                    GeneralSettingsRepository.setFocusLockEnabled(context, true)
                    Toast.makeText(context, "无障碍已授权，背词专注锁机已开启", Toast.LENGTH_SHORT).show()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isServiceConnected) {
        if (isServiceConnected) {
            isAccessibilityEnabled = true
        }
    }

    LaunchedEffect(Unit) {
        GeneralSettingsRepository.initialize(context)
        val permNow = FocusLockManager.hasWriteSecureSettingsPermission(context)
        hasSecureSettingsPerm = permNow
        if (permNow && GeneralSettingsRepository.isFocusLockEnabled(context) &&
            !FocusLockManager.isServiceConnectedFlow.value
        ) {
            FocusLockManager.ensureAccessibilityEnabledSilently(context)
        }
        isAccessibilityEnabled = FocusLockManager.isAccessibilityServiceEnabled(context)
    }

    LaunchedEffect(dailyProgress, supplementCount) {
        isLoadingData = true
        val plan = DailyRecommendationEngine.generateRecommendationPlan(repository)
        val forecast = DailyRecommendationEngine.generateTomorrowForecast(repository)
        todayPlan = plan
        tomorrowForecast = forecast
        isLoadingData = false
    }

    if (showFocusLockGuideDialog) {
        AlertDialog(
            onDismissRequest = { showFocusLockGuideDialog = false },
            title = {
                Text(
                    text = "开启一次无障碍授权",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "请在系统「无障碍」设置中找到「背词专注锁机（防分心拉回）」并开启开关。\n\n仅在背单词或听写进行中自动接管，平时未背词时完全静默待命、不读取屏幕文字也不耗电。",
                    color = TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFocusLockGuideDialog = false
                        pendingAutoEnableAfterAuth = true
                        FocusLockManager.openAccessibilitySettings(context)
                    }
                ) {
                    Text("前往无障碍设置", color = WarmGold, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFocusLockGuideDialog = false }) {
                    Text("取消", color = TextSecondary)
                }
            },
            containerColor = CardBackground,
            shape = RoundedCornerShape(16.dp)
        )
    }

    if (showClearConfirmDialog) {
        val dialogBg = CardBackground
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = {
                Text(
                    text = "确认清空今日队列？",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "确定要清空今天的【今日完成】待听写队列吗？清空后主页圆环将归零（显示 0 词），不会影响词书总进度和历史错题记录。",
                    color = TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirmDialog = false
                        scope.launch {
                            DictationHistoryRepository.clearTodayQueue(context)
                        }
                        Toast.makeText(context, "今日待听写队列已清空，主页圆环已归零", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("清空并归零", color = EditorialTerracotta, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("取消", color = TextSecondary)
                }
            },
            containerColor = dialogBg,
            shape = RoundedCornerShape(16.dp)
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. 顶部标题栏
            item {
                EditorialSubScreenHeader(
                    title = "通用设置",
                    subtitle = "管理背词专注锁机、【今日完成】队列与日程明细",
                    onBack = onBack
                )
            }

            // ==================== 卡片零：背词专注锁机（无障碍防分心） ====================
            item {
                val effectiveLockActive = focusLockEnabled && isAccessibilityEnabled
                EditorialCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "背词专注锁机（防分心拉回）",
                                    color = TextPrimary,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "进入背词/听写自动锁机并静默禁止后台放歌，切出立即拉回",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            val badgeBg = when {
                                isServiceConnected -> EditorialEmeraldSoft
                                isAccessibilityEnabled -> EditorialTerracottaSoft
                                else -> EditorialGoldSoft
                            }
                            val badgeBorder = when {
                                isServiceConnected -> EditorialEmerald.copy(alpha = 0.35f)
                                isAccessibilityEnabled -> EditorialTerracotta.copy(alpha = 0.4f)
                                else -> WarmGold.copy(alpha = 0.4f)
                            }
                            val badgeFg = when {
                                isServiceConnected -> EditorialEmerald
                                isAccessibilityEnabled -> EditorialTerracotta
                                else -> WarmGoldDark
                            }
                            val badgeLabel = when {
                                isServiceConnected -> "服务运行中"
                                isAccessibilityEnabled -> "需重开无障碍"
                                else -> "未授权 · 需开启"
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(badgeBg)
                                    .border(1.dp, badgeBorder, RoundedCornerShape(999.dp))
                                    .clickable {
                                        if (hasSecureSettingsPerm && !isServiceConnected) {
                                            val ok = FocusLockManager.ensureAccessibilityEnabledSilently(context)
                                            if (ok) {
                                                isAccessibilityEnabled = true
                                                Toast.makeText(context, "正在静默重连无障碍服务...", Toast.LENGTH_SHORT).show()
                                                return@clickable
                                            }
                                        }
                                        if (!isAccessibilityEnabled) {
                                            pendingAutoEnableAfterAuth = true
                                        }
                                        FocusLockManager.openAccessibilitySettings(context)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = badgeLabel,
                                    color = badgeFg,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CardHighlight)
                                .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "背词 / 听写时自动锁机",
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (effectiveLockActive) {
                                        "已开启：背词期间禁止切出与后台听歌，完成后自动解锁"
                                    } else if (focusLockEnabled && !isAccessibilityEnabled) {
                                        "开关已开，但尚未授予系统无障碍权限"
                                    } else {
                                        "关闭状态：允许自由切换其他应用"
                                    },
                                    color = TextSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Switch(
                                checked = effectiveLockActive,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        val restoredSilently = if (!isServiceConnected) {
                                            FocusLockManager.ensureAccessibilityEnabledSilently(context)
                                        } else {
                                            false
                                        }
                                        val authNow = restoredSilently || FocusLockManager.isAccessibilityServiceEnabled(context)
                                        isAccessibilityEnabled = authNow
                                        if (!authNow) {
                                            showFocusLockGuideDialog = true
                                        } else {
                                            GeneralSettingsRepository.setFocusLockEnabled(context, true)
                                            val msg = if (restoredSilently) {
                                                "已静默自动开启无障碍与专注锁机"
                                            } else {
                                                "已开启背词专注锁机"
                                            }
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    } else {
                                        GeneralSettingsRepository.setFocusLockEnabled(context, false)
                                        FocusLockManager.stopLock()
                                        Toast.makeText(context, "已关闭背词专注锁机", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = EditorialEmerald,
                                    uncheckedThumbColor = TextMuted,
                                    uncheckedTrackColor = CardBackground
                                )
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(EditorialGoldSoft)
                                .border(1.dp, WarmGold.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .clickable {
                                    FocusLockManager.openAppPermissionSettings(context)
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "小米等机型：一键去开「后台弹出界面」",
                                color = WarmGoldDark,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "去设置 ›",
                                color = WarmGoldDark,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // 防小米清理自动自启（WRITE_SECURE_SETTINGS 一次 ADB 永久生效）
                        val adbBg = if (hasSecureSettingsPerm) EditorialEmeraldSoft else EditorialGoldSoft
                        val adbBorder = if (hasSecureSettingsPerm) EditorialEmerald.copy(alpha = 0.35f) else WarmGold.copy(alpha = 0.35f)
                        val adbFg = if (hasSecureSettingsPerm) EditorialEmerald else WarmGoldDark
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(adbBg)
                                .border(1.dp, adbBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(
                                        ClipData.newPlainText(
                                            "adb_write_secure_settings",
                                            FocusLockManager.ADB_GRANT_SECURE_SETTINGS_CMD
                                        )
                                    )
                                    Toast.makeText(
                                        context,
                                        "已复制 ADB 授权命令，连电脑执行一次永久生效",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (hasSecureSettingsPerm) {
                                        "防掉权限已激活 · 重启/清后台自动重开"
                                    } else {
                                        "未配置防掉权限 · 点此复制 ADB 命令"
                                    },
                                    color = adbFg,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "复制命令",
                                    color = adbFg,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = FocusLockManager.ADB_GRANT_SECURE_SETTINGS_CMD,
                                color = TextSecondary,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Text(
                            text = "仅需在系统无障碍中授权一次（覆盖安装后若显示「需重开无障碍」，在无障碍里关一次再开即可）；不背词时完全静默待命不耗电；来电、锁屏与输入法自动放行。若手机曾开启「声音助手 · 允许多应用同时播放」，建议关闭该项以确保第三方音乐 App 无法绕过焦点控制。",
                            color = TextMuted,
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }

            // ==================== 卡片一：【今日完成】队列控制中心 ====================
            item {
                QueueControlCenterCard(
                    supplementCount = supplementCount,
                    isQueueCleared = dailyProgress.isQueueCleared,
                    onSelectSupplement = { count ->
                        GeneralSettingsRepository.setDailyNewWordsSupplement(context, count)
                        val msg = if (count == 0) "已切换为：纯复习检验模式 (不补充新词)" else "已设置：每日自动补充 $count 词"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    },
                    onClearQueueClick = {
                        showClearConfirmDialog = true
                    },
                    onRestoreQueueClick = {
                        scope.launch {
                            DictationHistoryRepository.restoreTodayQueue(context)
                        }
                        Toast.makeText(context, "今日待听写队列已成功恢复！", Toast.LENGTH_SHORT).show()
                    }
                )
            }

            // ==================== 卡片二：【📅 今日待完成词单透视】 ====================
            item {
                val isCleared = dailyProgress.isQueueCleared
                val totalCount = if (isCleared) 0 else (todayPlan?.totalCount ?: 0)
                TodayQueueHeader(totalCount = totalCount, isCleared = isCleared)
            }

            if (isLoadingData) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = WarmGold,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            } else if (dailyProgress.isQueueCleared) {
                item {
                    EmptyCardPlaceholder(
                        title = "今日队列已清空",
                        description = "今日听写队列已被一键清空，主页圆环已归零展示 (0 词)。点击上方【恢复队列】可随时召回原定任务。"
                    )
                }
            } else if (todayPlan?.words.isNullOrEmpty()) {
                item {
                    EmptyCardPlaceholder(
                        title = "今日无待听写词条",
                        description = "根据遗忘曲线与错题算法，今日暂无到期的复习或错题检验任务。你可以前往词书列表自由听写或在上方设置补充新词。"
                    )
                }
            } else {
                val words = todayPlan?.words ?: emptyList()
                val reasons = todayPlan?.recallReasons ?: emptyMap()
                itemsIndexed(words, key = { _, w -> w.id.ifBlank { w.word } }) { index, item ->
                    val reason = reasons[item.id] ?: reasons[item.word.lowercase()] ?: "遗忘曲线到期"
                    TodayWordItemRow(index = index, wordItem = item, reasonTag = reason)
                }
            }

            // ==================== 卡片三：【明日预计检验词单预告】 ====================
            item {
                Spacer(modifier = Modifier.height(8.dp))
                TomorrowForecastHeader(forecastCount = tomorrowForecast.size)
            }

            if (!isLoadingData) {
                if (tomorrowForecast.isEmpty()) {
                    item {
                        EmptyCardPlaceholder(
                            title = "明日暂无召回预测",
                            description = "基于加权艾宾浩斯遗忘模型，明日暂无到期复习或强制召回词条，知识留存状态极佳！"
                        )
                    }
                } else {
                    itemsIndexed(tomorrowForecast, key = { _, f -> "tm_${f.wordItem.id.ifBlank { f.wordItem.word }}" }) { index, item ->
                        TomorrowForecastItemRow(index = index, forecastItem = item)
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}

/**
 * 卡片一：【今日完成】队列控制中心组件
 */
@Composable
private fun QueueControlCenterCard(
    supplementCount: Int,
    isQueueCleared: Boolean,
    onSelectSupplement: (Int) -> Unit,
    onClearQueueClick: () -> Unit,
    onRestoreQueueClick: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark

    EditorialCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CardHighlight),
                    contentAlignment = Alignment.Center
                ) {
                    EditorialCalendarIcon(18)
                }
                Column {
                    Text(
                        text = "【今日完成】队列控制中心",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "精准掌控每日任务生成规则与待听写队列状态",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "每日自动补充新词数量",
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            val supplementOptions = listOf(0, 10, 20)
            EditorialSegmentedBar(
                labels = listOf("0 词 (纯复习)", "10 词", "20 词"),
                selectedIndex = supplementOptions.indexOf(supplementCount).coerceAtLeast(0),
                onSelect = { idx -> onSelectSupplement(supplementOptions[idx]) }
            )

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "纯复习模式下系统将严格根据遗忘曲线与错题记录安排复习检验，不塞入无关生词；如需扩充背词量可选择每天补充10或20词。",
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (!isQueueCleared) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDark) Color(0xFF2B1917) else EditorialTerracottaSoft)
                        .border(1.dp, EditorialTerracotta.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .clickable { onClearQueueClick() }
                        .padding(vertical = 12.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "一键清空【今日完成】当前队列",
                        color = EditorialTerracotta,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDark) Color(0xFF282115) else EditorialGoldSoft)
                        .border(1.dp, WarmGold.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "今日队列已清空 (0 词)",
                            color = if (isDark) WarmGoldLight else WarmGoldDark,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "主页圆环已归零，可随时点击恢复",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }

                    EditorialObsidianButton(
                        text = "恢复队列",
                        onClick = onRestoreQueueClick
                    )
                }
            }
        }
    }
}

/**
 * 今日待完成词单透视标题
 */
@Composable
private fun TodayQueueHeader(totalCount: Int, isCleared: Boolean) {
    val isDark = LocalAppColors.current.isDark
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = "今日待完成词单透视",
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "仅从昨天及历史日期中按遗忘曲线召回快忘词汇（排除今日新学与今日错词）",
                color = TextSecondary,
                fontSize = 11.sp
            )
        }

        val badgeText = if (isCleared) "已清空" else "共 $totalCount 词"
        val badgeBg = if (isCleared) {
            if (isDark) Color(0xFF282115) else EditorialGoldSoft
        } else {
            if (isDark) Color(0xFF17202A) else EditorialSlateSoft
        }
        val badgeColor = if (isCleared) {
            if (isDark) WarmGoldLight else WarmGoldDark
        } else EditorialSlate

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(badgeBg)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = badgeText,
                color = badgeColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun TodayWordItemRow(
    index: Int,
    wordItem: WordItem,
    reasonTag: String
) {
    val isDark = LocalAppColors.current.isDark
    EditorialCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = "${index + 1}. ",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                    Text(
                        text = wordItem.word,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )

                    if (wordItem.pos.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isDark) Color(0xFF17202A) else EditorialSlateSoft)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = wordItem.pos,
                                color = EditorialSlate,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                val (pillColor, pillBg) = when {
                    reasonTag.contains("易错") || reasonTag.contains("错") || reasonTag.contains("重度遗忘") || reasonTag.contains("重灾") ->
                        EditorialTerracotta to (if (isDark) Color(0xFF2B1917) else EditorialTerracottaSoft)
                    reasonTag.contains("新词") ->
                        EditorialSlate to (if (isDark) Color(0xFF17202A) else EditorialSlateSoft)
                    reasonTag.contains("复检") || reasonTag.contains("完成") ->
                        (if (isDark) EditorialEmeraldBright else EditorialEmerald) to (if (isDark) Color(0xFF14241C) else EditorialEmeraldSoft)
                    else ->
                        (if (isDark) WarmGoldLight else WarmGoldDark) to (if (isDark) Color(0xFF282115) else EditorialGoldSoft)
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(pillBg)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = reasonTag,
                        color = pillColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (wordItem.meaning.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = wordItem.meaning,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TomorrowForecastHeader(forecastCount: Int) {
    val isDark = LocalAppColors.current.isDark
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = "明日预计检验词单预告",
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "艾宾浩斯临界点计算 + 今日拼写错词强制次日检验预测",
                color = TextSecondary,
                fontSize = 11.sp
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (isDark) Color(0xFF282115) else EditorialGoldSoft)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = "预计 $forecastCount 词",
                color = if (isDark) WarmGoldLight else WarmGoldDark,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun TomorrowForecastItemRow(
    index: Int,
    forecastItem: TomorrowForecastItem
) {
    val isDark = LocalAppColors.current.isDark
    val (catColor, catBg) = when (forecastItem.category) {
        "RED" -> EditorialTerracotta to (if (isDark) Color(0xFF2B1917) else EditorialTerracottaSoft)
        "YELLOW" -> (if (isDark) WarmGoldLight else WarmGoldDark) to (if (isDark) Color(0xFF282115) else EditorialGoldSoft)
        else -> (if (isDark) EditorialEmeraldBright else EditorialEmerald) to (if (isDark) Color(0xFF14241C) else EditorialEmeraldSoft)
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
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = "${index + 1}. ",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                    Text(
                        text = forecastItem.wordItem.word,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )

                    if (forecastItem.wordItem.pos.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isDark) Color(0xFF17202A) else EditorialSlateSoft)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = forecastItem.wordItem.pos,
                                color = EditorialSlate,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(catBg)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = forecastItem.reasonTag,
                        color = catColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (forecastItem.wordItem.meaning.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = forecastItem.wordItem.meaning,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(CardHighlight)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = forecastItem.reasonDetail,
                    color = catColor,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

@Composable
private fun EmptyCardPlaceholder(
    title: String,
    description: String
) {
    EditorialCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }
}
