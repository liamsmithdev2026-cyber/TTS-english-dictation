package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.k2fsa.sherpa.onnx.dictation.util.SafePickImageContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.R
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine
import com.k2fsa.sherpa.onnx.dictation.model.DashboardStats
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLog
import com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLogRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookTransferStats
import com.k2fsa.sherpa.onnx.dictation.ui.components.WordbookCoverView
import com.k2fsa.sherpa.onnx.dictation.ui.components.WordbookManageSheet
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialAccentGlow
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialAccentSoft
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDarkMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSurfaceDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialTransferBg
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialTransferInk
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmCardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGold
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldLight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    repository: WordbookRepository,
    onOpenWordbookDetail: (Wordbook) -> Unit,
    onOpenSettingsHub: () -> Unit = {},
    onOpenImportWordbook: () -> Unit = {},
    onOpenDataOverview: () -> Unit = {},
    onOpenWordbookTransfer: () -> Unit = {},
    onOpenWordSearch: () -> Unit = {},
    onOpenBasicGrammar: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val allWordbooks by repository.wordbooksFlow.collectAsState()
    val currentWordbook by repository.currentWordbookFlow.collectAsState()
    val stats by repository.statsFlow.collectAsState()

    var showImportSheet by remember { mutableStateOf(false) }
    var managingWordbook by remember { mutableStateOf<Wordbook?>(null) }
    var pendingCoverWordbookId by remember { mutableStateOf<String?>(null) }
    var showUnitProgressPieDialog by remember { mutableStateOf(false) }
    var pieDialogTargetWb by remember { mutableStateOf<Wordbook?>(null) }
    var pieDialogWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var currentTransferStats by remember { mutableStateOf<WordbookTransferStats?>(null) }
    val transferStatsVersion by repository.transferStatsVersionFlow.collectAsState()
    val autoCompletedMsg by repository.autoCompletedBookMessageFlow.collectAsState()

    LaunchedEffect(autoCompletedMsg) {
        val msg = autoCompletedMsg
        if (!msg.isNullOrBlank()) {
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            repository.consumeAutoCompletedBookMessage()
        }
    }

    LaunchedEffect(
        currentWordbook?.id,
        currentWordbook?.totalWords,
        currentWordbook?.learnedWords,
        currentWordbook?.chapters?.size,
        allWordbooks.size,
        transferStatsVersion
    ) {
        val activeId = currentWordbook?.id
        currentTransferStats = if (!activeId.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                repository.getTransferStatsForWordbook(activeId)
            }
        } else {
            null
        }
    }

    // 相册图片选择器 (使用 SafePickImageContract 原生相册选择，彻底规避 HyperOS PhotoPicker 闪退 Bug)
    val coverImagePickerLauncher = rememberLauncherForActivityResult(
        contract = SafePickImageContract()
    ) { uri: Uri? ->
        val targetId = pendingCoverWordbookId
        if (uri != null && targetId != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val savedPath = repository.saveImageToPrivateDir(uri)
                    repository.updateWordbookCover(targetId, savedPath)
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "词书封面已成功更新", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure { e ->
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "更改封面失败: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val safeLaunchCoverPicker: (String) -> Unit = { targetWordbookId ->
        pendingCoverWordbookId = targetWordbookId
        runCatching {
            coverImagePickerLauncher.launch(Unit)
        }.onFailure { e ->
            Toast.makeText(context, "调起相册失败: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    // 初始化轮播位置为当前全局激活词书的索引
    val initialPage = remember(allWordbooks) {
        val idx = allWordbooks.indexOfFirst { it.id == currentWordbook?.id }
        if (idx >= 0) idx else 0
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { allWordbooks.size.coerceAtLeast(1) }
    )

    // 滑动监听：当用户滑动停留在某一本词书上时，立即设为全局当前激活的【在学词书】
    LaunchedEffect(pagerState.currentPage, allWordbooks) {
        val page = pagerState.currentPage
        if (page in allWordbooks.indices) {
            val selectedWb = allWordbooks[page]
            if (selectedWb.id != currentWordbook?.id) {
                repository.setCurrentWordbook(selectedWb.id)
            }
        }
    }

    // 外部词书切换联动（如初次加载或删除词书后自动重选第一本）
    LaunchedEffect(currentWordbook?.id) {
        val activeIdx = allWordbooks.indexOfFirst { it.id == currentWordbook?.id }
        if (activeIdx >= 0 && activeIdx != pagerState.currentPage && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(activeIdx)
        }
    }

    val palette = rememberDashboardPalette()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBg)
    ) {
        // 1. 顶部极简导航栏 (左胶囊入口 "基础英语知识 ›"，居中无框 ‹ 1/N › + 指示点，右 36.dp 圆形设置按钮)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .widthIn(max = 128.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.cardBg)
                    .border(1.dp, palette.border, RoundedCornerShape(999.dp))
                    .clickable { onOpenBasicGrammar() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "基础英语知识",
                    color = palette.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "打开英语语法基础全览",
                    tint = palette.gold,
                    modifier = Modifier.size(15.dp)
                )
            }

            if (allWordbooks.isNotEmpty()) {
                val totalCount = allWordbooks.size
                val activeIndex = pagerState.currentPage.coerceIn(0, totalCount - 1)
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable(enabled = totalCount > 1) {
                                    val target = (activeIndex - 1 + totalCount) % totalCount
                                    scope.launch { pagerState.animateScrollToPage(target) }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronLeft,
                                contentDescription = "上一本词书",
                                tint = if (totalCount > 1) palette.textSecondary else palette.textMuted.copy(alpha = 0.45f),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Text(
                            text = "${activeIndex + 1} / $totalCount",
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )

                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable(enabled = totalCount > 1) {
                                    val target = (activeIndex + 1) % totalCount
                                    scope.launch { pagerState.animateScrollToPage(target) }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "下一本词书",
                                tint = if (totalCount > 1) palette.textSecondary else palette.textMuted.copy(alpha = 0.45f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    val dotCount = totalCount.coerceIn(1, 4)
                    val activeDotIdx = if (totalCount <= 4) {
                        activeIndex
                    } else {
                        ((activeIndex.toFloat() / totalCount) * 4).toInt().coerceIn(0, 3)
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (idx in 0 until dotCount) {
                            val isDotActive = idx == activeDotIdx
                            val dotWidth by animateDpAsState(
                                targetValue = if (isDotActive) 12.dp else 4.dp,
                                animationSpec = tween(durationMillis = 200),
                                label = "topPagerDotWidth"
                            )
                            Box(
                                modifier = Modifier
                                    .width(dotWidth)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (isDotActive) palette.gold else palette.textMuted.copy(alpha = 0.45f)
                                    )
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(palette.cardBg)
                    .border(1.dp, palette.border, CircleShape)
                    .clickable { onOpenSettingsHub() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "设置中心",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        val listState = rememberLazyListState()
        val density = LocalDensity.current
        val haptic = LocalHapticFeedback.current
        val triggerRawPullPx = remember(density) { with(density) { 125.dp.toPx() } }
        var rawPullPx by remember { mutableFloatStateOf(0f) }
        var hapticFired by remember { mutableStateOf(false) }

        val pullToSearchConnection = remember(listState, triggerRawPullPx, haptic, onOpenWordSearch) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source == NestedScrollSource.UserInput && rawPullPx > 0f && available.y < 0f) {
                        val consumedY = maxOf(available.y, -rawPullPx)
                        rawPullPx = (rawPullPx + consumedY).coerceAtLeast(0f)
                        if (rawPullPx < triggerRawPullPx) {
                            hapticFired = false
                        }
                        return Offset(0f, consumedY)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    if (source == NestedScrollSource.UserInput &&
                        available.y > 0f &&
                        listState.firstVisibleItemIndex == 0 &&
                        listState.firstVisibleItemScrollOffset == 0
                    ) {
                        val nextPull = (rawPullPx + available.y).coerceAtMost(triggerRawPullPx * 1.45f)
                        if (!hapticFired && nextPull >= triggerRawPullPx) {
                            hapticFired = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        rawPullPx = nextPull
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    val shouldOpen = rawPullPx >= triggerRawPullPx
                    rawPullPx = 0f
                    hapticFired = false
                    if (shouldOpen) {
                        onOpenWordSearch()
                    }
                    return Velocity.Zero
                }
            }
        }

        val pullProgress = (rawPullPx / triggerRawPullPx).coerceIn(0f, 1f)
        val rawIndicatorDp = if (pullProgress > 0.30f) {
            with(density) { (rawPullPx * 0.42f).toDp() }.coerceIn(0.dp, 54.dp)
        } else {
            0.dp
        }
        val indicatorHeight by animateDpAsState(
            targetValue = rawIndicatorDp,
            animationSpec = tween(durationMillis = if (rawPullPx > 0f) 40 else 220),
            label = "pullToSearchHeight"
        )

        if (indicatorHeight > 2.dp) {
            val isReady = pullProgress >= 1f
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(indicatorHeight),
                contentAlignment = Alignment.Center
            ) {
                if (indicatorHeight >= 22.dp) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isReady) palette.gold else palette.goldSoft)
                            .border(
                                1.dp,
                                if (isReady) palette.gold else palette.gold.copy(alpha = 0.45f),
                                CircleShape
                            )
                            .padding(horizontal = 14.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (isReady) "松手进入单词搜索" else "继续狠拉以查词",
                            color = if (isReady) Color.White else palette.gold,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(pullToSearchConnection)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 2. 在学词书主卡 + 条件显隐词书转移栏
            item {
                ActiveWordbookHeroStage(
                    allWordbooks = allWordbooks,
                    pagerState = pagerState,
                    transferStats = currentTransferStats,
                    onAddWordbook = onOpenImportWordbook,
                    onOpenDetail = onOpenWordbookDetail,
                    onOpenManage = { wb -> managingWordbook = wb },
                    onOpenUnits = onOpenWordbookDetail,
                    onOpenProgressOverview = { wb ->
                        scope.launch {
                            pieDialogTargetWb = wb
                            pieDialogWords = repository.getWords(wb.id)
                            showUnitProgressPieDialog = true
                        }
                    },
                    onOpenTransfer = onOpenWordbookTransfer,
                    onOpenWordSearch = onOpenWordSearch
                )
            }

            // 3. 我的数据 (置顶于本周打卡上方，非对称 7:5 + 1:1 布局)
            item {
                EditorialStatsSection(
                    stats = stats,
                    onOpenOverview = onOpenDataOverview
                )
            }

            // 4. 本周打卡 (纵向胶囊设计 + 真实连续打卡天数)
            item {
                WeeklyCheckInSection(stats = stats)
                Spacer(modifier = Modifier.navigationBarsPadding().height(92.dp))
            }
        }
    }

    // 单词本管理 BottomSheet (修改名称 + 重学此书 + 增量更新 + 彻底删除词书)
    if (managingWordbook != null) {
        val currentManagingWb = allWordbooks.find { it.id == managingWordbook?.id } ?: managingWordbook!!
        WordbookManageSheet(
            wordbook = currentManagingWb,
            repository = repository,
            onDismiss = { managingWordbook = null },
            onSelectCoverImage = {
                safeLaunchCoverPicker(currentManagingWb.id)
            },
            onWordbookDeleted = {
                managingWordbook = null
            }
        )
    }

    // 导入 TXT 词书 BottomSheet
    if (showImportSheet) {
        ImportWordbookBottomSheet(
            repository = repository,
            onDismiss = { showImportSheet = false },
            onImportSuccess = { newWb ->
                showImportSheet = false
                Toast.makeText(context, "词书《${newWb.title}》导入成功！", Toast.LENGTH_LONG).show()
            }
        )
    }

    // 学习进度饼状图统计弹窗
    if (showUnitProgressPieDialog && pieDialogTargetWb != null) {
        UnitProgressPieDialog(
            wordbook = pieDialogTargetWb!!,
            words = pieDialogWords,
            onDismiss = { showUnitProgressPieDialog = false },
            onOpenDetail = {
                val targetWb = pieDialogTargetWb!!
                showUnitProgressPieDialog = false
                onOpenWordbookDetail(targetWb)
            },
            onOpenTransfer = {
                showUnitProgressPieDialog = false
                onOpenWordbookTransfer()
            }
        )
    }
}

@Composable
private fun MyWordbookCarouselCard(
    wordbook: Wordbook,
    onCoverClick: () -> Unit,
    onAddWordbookClick: () -> Unit,
    onOpenDetail: () -> Unit,
    onOpenWordbookManage: () -> Unit,
    onOpenUnitsClick: () -> Unit = onOpenDetail
) {
    val isDark = LocalAppColors.current.isDark
    val cardContainerColor = if (isDark) CardBackground else Color.White
    val cardBorderColor = if (isDark) CardBorder else WarmCardBorder

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
            .shadow(
                elevation = if (isDark) 0.dp else 10.dp,
                shape = RoundedCornerShape(26.dp),
                ambientColor = Color(0x0CA88950),
                spotColor = Color(0x14A88950)
            ),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = cardContainerColor),
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // 上半部分：封面 + 词书信息 + [ + ] 导入按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                // 左侧封面图 (带精致微阴影)
                WordbookCoverView(
                    title = wordbook.title,
                    coverPath = wordbook.coverUri,
                    modifier = Modifier
                        .width(96.dp)
                        .height(128.dp)
                        .shadow(if (isDark) 0.dp else 4.dp, RoundedCornerShape(14.dp), ambientColor = Color(0x20000000)),
                    onClick = onCoverClick
                )

                Spacer(modifier = Modifier.width(14.dp))

                // 中间词书信息 (点击亦可进入详情)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(128.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.clickable { onOpenDetail() }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = wordbook.title,
                                color = TextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (wordbook.isCurrent) {
                                Spacer(modifier = Modifier.width(8.dp))
                                val currentBadgeBg = if (isDark) Color(0xFF2E2416) else Color(0xFFF6EFE5)
                                val currentBadgeBorder = if (isDark) Color(0xFF5E4928) else Color(0xFFE8DCBE)
                                val currentBadgeText = if (isDark) WarmGoldLight else Color(0xFFA2752B)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(currentBadgeBg)
                                        .border(0.6.dp, currentBadgeBorder, RoundedCornerShape(10.dp))
                                        .padding(horizontal = 8.dp, vertical = 2.5.dp)
                                ) {
                                    Text(
                                        text = "在学中",
                                        color = currentBadgeText,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${wordbook.chapters.size} 个章节 · 共 ${wordbook.totalWords} 词",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }

                    // 📖 单词本设置 (1:1 还原参考图同款暖金质感胶囊按钮)
                    val manageBtnBg = if (isDark) {
                        CardHighlight
                    } else {
                        Color(0xFFC08A3E)
                    }
                    val manageBtnTextColor = if (isDark) AccentOrange else Color.White
                    Row(
                        modifier = Modifier
                            .shadow(if (isDark) 0.dp else 4.dp, RoundedCornerShape(18.dp), ambientColor = Color(0x30C08A3E), spotColor = Color(0x40C08A3E))
                            .clip(RoundedCornerShape(18.dp))
                            .background(manageBtnBg)
                            .then(if (isDark) Modifier.border(1.dp, CardBorder, RoundedCornerShape(18.dp)) else Modifier)
                            .clickable { onOpenWordbookManage() }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_nav_book),
                            contentDescription = null,
                            tint = manageBtnTextColor,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "单词本设置",
                            color = manageBtnTextColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 右侧 [ + ] 虚线边框添加按钮
                DashedAddButton(onClick = onAddWordbookClick)
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 下半部分：学习范围 + 全部单元 > + 进度条 + 词数统计
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "学习范围",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "全部单元  >",
                    color = if (isDark) AccentOrange else Color(0xFFB4833E),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { onOpenUnitsClick() }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            val progress = if (wordbook.totalWords > 0) {
                (wordbook.learnedWords.toFloat() / wordbook.totalWords).coerceIn(0f, 1f)
            } else 0f

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = if (isDark) AccentOrange else Color(0xFFC08A3E),
                trackColor = if (isDark) CardHighlight else Color(0xFFEDE5DA)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "已学习 ${wordbook.learnedWords}",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal
                )
                Text(
                    text = "总词数 ${wordbook.totalWords}",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal
                )
            }
        }
    }
}

/**
 * 轮播最后一项：固定的 [ + 导入新词书 ] 虚线卡片
 */
@Composable
private fun AddWordbookCarouselCard(
    onAddClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
            .clickable { onAddClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(CardBorder))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(236.dp)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f)
                )
                drawRoundRect(
                    color = AccentOrange.copy(alpha = 0.6f),
                    style = stroke,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx())
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(AccentOrange.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+",
                        color = AccentOrange,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Light
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "导入新词书",
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "支持导入本地 .txt 词单，自动划分单元与词性",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                ) {
                    Text(
                        text = "+ 立即导入新词书",
                        color = DarkBackground,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

/**
 * 轮播底部：左右小圆钮与居中《词书 1 / 2》指示控件 (1:1 还原参考图)
 */
@Composable
private fun WordbookCarouselIndicatorBar(
    currentPage: Int,
    totalPages: Int,
    allWordbooksCount: Int,
    onPrevClick: () -> Unit,
    onNextClick: () -> Unit,
    onSelectPage: (Int) -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val btnBg = if (isDark) CardHighlight else Color(0xFFF3E9DA)
    val btnIconTint = if (isDark) AccentOrange else Color(0xFF9E8669)
    val textColor = if (isDark) TextPrimary else Color(0xFF7D6544)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // 左切换小圆钮 ‹
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(btnBg)
                .clickable(enabled = currentPage > 0) { onPrevClick() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "‹",
                color = if (currentPage > 0) btnIconTint else btnIconTint.copy(alpha = 0.35f),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // 中间指示文字 《词书 1 / 2》
        val isAtImport = (currentPage >= allWordbooksCount)
        val indicatorText = if (isAtImport) {
            "➕ 导入新词书"
        } else {
            "《词书 ${currentPage + 1} / $allWordbooksCount》"
        }

        Text(
            text = indicatorText,
            color = if (isAtImport) (if (isDark) Color(0xFF00E676) else Color(0xFF10B981)) else textColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        // 右切换小圆钮 ›
        val hasNext = (currentPage < totalPages - 1)
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(btnBg)
                .clickable(enabled = hasNext) { onNextClick() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "›",
                color = if (hasNext) btnIconTint else btnIconTint.copy(alpha = 0.35f),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * 右侧虚线边框 [ + ] 导入按钮 (1:1 还原参考图)
 */
@Composable
private fun DashedAddButton(onClick: () -> Unit) {
    val isDark = LocalAppColors.current.isDark
    val bg = if (isDark) CardHighlight else Color(0xFFFAF4E8)
    val dashColor = if (isDark) AccentOrange.copy(alpha = 0.5f) else Color(0xFFDECBAF)
    val plusColor = if (isDark) AccentOrange else Color(0xFFB88741)

    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = Stroke(
                width = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            )
            drawRoundRect(
                color = dashColor,
                style = stroke,
                cornerRadius = CornerRadius(14.dp.toPx())
            )
        }
        Text(
            text = "+",
            color = plusColor,
            fontSize = 22.sp,
            fontWeight = FontWeight.Light
        )
    }
}

@Composable
private fun EmptyWordbookCard(onAddWordbookClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("暂无正在学习的词书", color = TextSecondary, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onAddWordbookClick,
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
            ) {
                Text("+ 导入本地 TXT 词书", color = DarkBackground, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun WordbookTransferDashboardCard(
    currentWordbook: Wordbook?,
    unmasteredCount: Int,
    totalBooksCount: Int,
    onClick: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val cardContainerColor = if (isDark) CardBackground else Color.White
    val cardBorderColor = if (isDark) CardBorder else WarmCardBorder
    val goldColor = if (isDark) AccentOrange else Color(0xFFC08A3E)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
            .shadow(
                elevation = if (isDark) 0.dp else 8.dp,
                shape = RoundedCornerShape(22.dp),
                ambientColor = Color(0x0CA88950),
                spotColor = Color(0x14A88950)
            )
            .clickable { onClick() },
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = cardContainerColor),
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (currentWordbook != null) {
                WordbookCoverView(
                    title = currentWordbook.title,
                    coverPath = currentWordbook.coverUri,
                    modifier = Modifier
                        .width(42.dp)
                        .height(56.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(goldColor.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "📦", fontSize = 20.sp)
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "词书转移",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(3.dp))
                val subtitleText = when {
                    totalBooksCount < 2 -> "导入另一本词书后，可合并剩余未标熟词到第0单元"
                    currentWordbook != null && unmasteredCount > 0 ->
                        "《${currentWordbook.title}》剩 $unmasteredCount 词未标熟 · 可并入其他词书第0单元"
                    currentWordbook != null ->
                        "《${currentWordbook.title}》已全部标熟 · 点击可切换其他词书转移"
                    else -> "将未标熟词汇并入下一本词书第0单元"
                }
                Text(
                    text = subtitleText,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isDark) CardHighlight else Color(0xFFF6EFE5))
                    .border(0.8.dp, goldColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "去转移 >",
                    color = goldColor,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * 我的数据卡片 (2x2 网格，温润轻奢暖金质感，点击进入全屏概览分析页)
 */
@Composable
private fun MyStatsCard(
    stats: DashboardStats,
    onOpenOverview: () -> Unit = {}
) {
    val isDark = LocalAppColors.current.isDark
    val cardContainerColor = if (isDark) CardBackground else Color.White
    val cardBorderColor = if (isDark) CardBorder else WarmCardBorder

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
            .shadow(
                elevation = if (isDark) 0.dp else 10.dp,
                shape = RoundedCornerShape(26.dp),
                ambientColor = Color(0x0CA88950),
                spotColor = Color(0x14A88950)
            )
            .clickable { onOpenOverview() },
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = cardContainerColor),
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // 顶栏：我的数据 (带3柱图表图标) + 概览 >
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_chart_bar),
                        contentDescription = null,
                        tint = if (isDark) AccentOrange else Color(0xFFB4833E),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "我的数据",
                        color = TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { onOpenOverview() }
                ) {
                    Text(
                        text = "概览",
                        color = if (isDark) AccentOrange else Color(0xFFA07A3B),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = ">",
                        color = if (isDark) AccentOrange else Color(0xFFA07A3B),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2x2 网格
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatCardBox(
                    label = "今日学习&复习",
                    value = "${stats.todayLearnedCount}",
                    unit = "词",
                    iconRes = R.drawable.ic_stat_book,
                    modifier = Modifier.weight(1f)
                )
                StatCardBox(
                    label = "累计学习",
                    value = "${stats.totalLearnedCount}",
                    unit = "词",
                    iconRes = R.drawable.ic_stat_clipboard,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatCardBox(
                    label = "今日总时长",
                    value = "${stats.todayDurationMinutes}",
                    unit = "分钟",
                    iconRes = R.drawable.ic_stat_timer,
                    modifier = Modifier.weight(1f)
                )
                StatCardBox(
                    label = "累计时长",
                    value = "${stats.totalDurationMinutes}",
                    unit = "分钟",
                    iconRes = R.drawable.ic_stat_hourglass,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StatCardBox(
    label: String,
    value: String,
    unit: String,
    iconRes: Int,
    modifier: Modifier = Modifier
) {
    val isDark = LocalAppColors.current.isDark
    val boxBg = if (isDark) CardHighlight else Color(0xFFF8F5EE)
    val boxBorder = if (isDark) CardBorder else Color(0xFFEDE5DA)
    val iconTint = if (isDark) AccentOrange else Color(0xFFC08A3E)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(boxBg)
            .border(0.8.dp, boxBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = TextSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = value,
                        color = TextPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = unit,
                        color = TextSecondary,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

/**
 * 底部日历打卡卡片 (MON ~ SUN，温润米杏暖金风，当天或打卡日高亮暖金)
 */
@Composable
private fun WeeklyCheckInCard() {
    val context = LocalContext.current
    val isDark = LocalAppColors.current.isDark
    val cardContainerColor = if (isDark) CardBackground else Color.White
    val cardBorderColor = if (isDark) CardBorder else WarmCardBorder

    val days = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
    val cal = Calendar.getInstance()
    // 换算周一为第0天
    val currentDayOfWeek = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
    val todayDate = cal.get(Calendar.DAY_OF_MONTH)
    val sdf = remember { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()) }

    var logsMap by remember { mutableStateOf<Map<String, com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLog>>(emptyMap()) }
    LaunchedEffect(Unit) {
        val logs = com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLogRepository.getRecentDaysLogs(context, 7)
        logsMap = logs.associateBy { it.dateStr }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
            .shadow(
                elevation = if (isDark) 0.dp else 10.dp,
                shape = RoundedCornerShape(26.dp),
                ambientColor = Color(0x0CA88950),
                spotColor = Color(0x14A88950)
            ),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = cardContainerColor),
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "本周打卡",
                color = TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                days.forEachIndexed { index, dayName ->
                    val isToday = (index == currentDayOfWeek)
                    val dayOffset = index - currentDayOfWeek
                    val itemCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, dayOffset) }
                    val itemDateNumber = itemCal.get(Calendar.DAY_OF_MONTH)
                    val itemDateStr = sdf.format(itemCal.time)
                    val isDayChecked = (logsMap[itemDateStr]?.totalCount ?: 0) > 0 || ((logsMap[itemDateStr]?.studySeconds ?: 0) > 0)

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = dayName,
                            color = if (isToday) (if (isDark) AccentOrange else Color(0xFF231E18)) else Color(0xFF756C60),
                            fontSize = 11.5.sp,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        if (isDayChecked) {
                            // 已打卡：参考图同款暖金质感实心圆 + 纯白对勾 ✓
                            val checkGradient = Brush.verticalGradient(
                                listOf(Color(0xFFD6A455), Color(0xFFBD8738))
                            )
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(checkGradient),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isToday) "今✓" else "✓",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else if (isToday) {
                            // 今天但未打卡：米杏底 + 暖金描边 + 暖金字 "今"
                            val todayBg = if (isDark) Color(0xFF2E2416) else Color(0xFFF6EFE5)
                            val todayBorder = if (isDark) AccentOrange else Color(0xFFC08A3E)
                            val todayTextColor = if (isDark) AccentOrange else Color(0xFFC08A3E)
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(todayBg)
                                    .border(1.5.dp, todayBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "今",
                                    color = todayTextColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            // 未打卡其他日期：柔和浅米杏圆底 + 舒适深浅字号
                            val defaultCircleBg = if (isDark) CardHighlight else Color(0xFFF5EFE6)
                            val defaultTextColor = if (isDark) TextSecondary else Color(0xFF756C60)
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(defaultCircleBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$itemDateNumber",
                                    color = defaultTextColor,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 导入 TXT 词书与自选封面 BottomSheet
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportWordbookBottomSheet(
    repository: WordbookRepository,
    onDismiss: () -> Unit,
    onImportSuccess: (Wordbook) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var titleInput by remember { mutableStateOf("") }
    var selectedCoverPath by remember { mutableStateOf<String?>(null) }
    var selectedTxtUri by remember { mutableStateOf<Uri?>(null) }
    var selectedTxtFileName by remember { mutableStateOf<String?>(null) }
    var isImporting by remember { mutableStateOf(false) }

    // 封面图片选择 (安全调用原生相册，彻底防御崩溃)
    val pickCoverLauncher = rememberLauncherForActivityResult(
        contract = SafePickImageContract()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val savedPath = repository.saveImageToPrivateDir(uri)
                selectedCoverPath = savedPath
            }
        }
    }

    // TXT 词本选择
    val pickTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedTxtUri = uri
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val nameIndex = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1) {
                        val name = it.getString(nameIndex)
                        selectedTxtFileName = name
                        if (titleInput.isBlank()) {
                            titleInput = name.removeSuffix(".txt").removeSuffix(".TXT")
                        }
                    }
                }
            }
            if (selectedTxtFileName == null) {
                selectedTxtFileName = "自定义词书.txt"
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardBackground,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Text(
                text = "新建与导入 TXT 词书",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(16.dp))

            // 1. 词书名称输入
            OutlinedTextField(
                value = titleInput,
                onValueChange = { titleInput = it },
                label = { Text("词书名称") },
                placeholder = { Text("例如：大学英语六级核心词") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentOrange,
                    unfocusedBorderColor = CardBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedLabelColor = AccentOrange,
                    unfocusedLabelColor = TextSecondary
                )
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 2. 选择封面图片
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardHighlight, RoundedCornerShape(10.dp))
                    .clickable { pickCoverLauncher.launch(Unit) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WordbookCoverView(
                    title = titleInput.ifBlank { "预览" },
                    coverPath = selectedCoverPath,
                    modifier = Modifier
                        .width(44.dp)
                        .height(58.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (selectedCoverPath != null) "已选择自定义封面" else "选择词书封面 (可选)",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "点击从手机相册挑选一张心仪图片",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3. 选择 TXT 文件
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardHighlight, RoundedCornerShape(10.dp))
                    .clickable { pickTxtLauncher.launch("text/plain") }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "📄", fontSize = 24.sp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedTxtFileName ?: "选择本地 .txt 词书文件 *",
                        color = if (selectedTxtFileName != null) AccentOrange else TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "自动按 #1、#Chapter 20 行为动作 等分章节",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 导入操作按钮
            Button(
                onClick = {
                    if (selectedTxtUri == null) {
                        Toast.makeText(context, "请先选择本地 .txt 文件", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val finalTitle = titleInput.ifBlank { "我的导入词书" }
                    isImporting = true
                    scope.launch {
                        try {
                            val inputStream = context.contentResolver.openInputStream(selectedTxtUri!!)
                            if (inputStream != null) {
                                val newWb = repository.importWordbookFromStream(
                                    title = finalTitle,
                                    inputStream = inputStream,
                                    coverFilePath = selectedCoverPath
                                )
                                onImportSuccess(newWb)
                            } else {
                                Toast.makeText(context, "无法读取该 TXT 文件", Toast.LENGTH_SHORT).show()
                            }
                        } catch (e: Exception) {
                            Toast.makeText(context, "解析失败: ${e.message}", Toast.LENGTH_LONG).show()
                        } finally {
                            isImporting = false
                        }
                    }
                },
                enabled = !isImporting && selectedTxtUri != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
            ) {
                Text(
                    text = if (isImporting) "正在流式解析章节..." else "开始解析并导入词库",
                    color = DarkBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

/**
 * 词书学习进度饼状图 / 环形图统计弹窗（支持 总览 / 听写轨 W / 阅读轨 R 三段切换）
 */
@Composable
private fun UnitProgressPieDialog(
    wordbook: Wordbook,
    words: List<WordItem>,
    onDismiss: () -> Unit,
    onOpenDetail: () -> Unit,
    onOpenTransfer: (() -> Unit)? = null
) {
    val isDark = LocalAppColors.current.isDark
    val palette = rememberDashboardPalette()
    var selectedTrackTab by remember { mutableIntStateOf(0) } // 0=总览, 1=听写轨(W), 2=阅读轨(R)

    val writeWords = remember(words) {
        words.filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_WRITE }
    }
    val readWords = remember(words) {
        words.filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ }
    }

    val totalCount: Int
    val masteredCount: Int
    val day23Count: Int
    val studyingCount: Int
    val unlearnedCount: Int

    when (selectedTrackTab) {
        1 -> {
            totalCount = writeWords.size
            masteredCount = writeWords.count { it.studyStatus == 3 }
            day23Count = 0
            studyingCount = writeWords.count { it.studyStatus == 1 || it.studyStatus == 2 }
            unlearnedCount = writeWords.count { it.studyStatus == 0 }
        }
        2 -> {
            totalCount = readWords.size
            masteredCount = readWords.count { it.studyStatus == 3 }
            day23Count = readWords.count {
                it.studyStatus != 3 && DualTrackQuizEngine.isInReadingDay2OrDay3(it)
            }
            studyingCount = readWords.count {
                it.studyStatus != 3 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it) && it.studyStatus > 0
            }
            unlearnedCount = readWords.count {
                it.studyStatus == 0 && !DualTrackQuizEngine.isInReadingDay2OrDay3(it)
            }
        }
        else -> {
            totalCount = words.size
            masteredCount = words.count { it.studyStatus == 3 }
            day23Count = 0
            studyingCount = words.count {
                it.studyStatus != 3 &&
                    (it.studyStatus == 1 || it.studyStatus == 2 ||
                        (DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ &&
                            DualTrackQuizEngine.isInReadingDay2OrDay3(it)))
            }
            unlearnedCount = (totalCount - masteredCount - studyingCount).coerceAtLeast(0)
        }
    }

    val remainingCount = (totalCount - masteredCount).coerceAtLeast(0)
    val masteredPct = if (totalCount > 0) (masteredCount * 100f / totalCount) else 0f
    val day23Pct = if (totalCount > 0) (day23Count * 100f / totalCount) else 0f
    val studyingPct = if (totalCount > 0) (studyingCount * 100f / totalCount) else 0f
    val unlearnedPct = if (totalCount > 0) (unlearnedCount * 100f / totalCount) else 0f

    val transferStats = remember(wordbook.id, words) {
        WordbookTransferStats.fromWords(wordbook.id, words)
    }

    val tabTransferTip: String? = when {
        onOpenTransfer == null -> null
        selectedTrackTab == 1 && transferStats.isWriteReadyToTransfer ->
            "听写轨已标熟 ${transferStats.writeMasteredPctText}（剩 ${transferStats.writeUnmasteredCount} 词）· 去转移 →"
        selectedTrackTab == 2 && transferStats.isReadReadyToTransfer ->
            "阅读轨已标熟 ${transferStats.readMasteredPctText}（剩 ${transferStats.readActiveRemainingCount} 词）· 去转移 →"
        selectedTrackTab == 0 && transferStats.isAllReadyToTransfer ->
            "全书已标熟 ${transferStats.masteredPctText}（剩 ${transferStats.unmasteredCount} 词）· 去转移 →"
        selectedTrackTab == 0 && transferStats.isWriteReadyToTransfer ->
            "听写轨已标熟 ${transferStats.writeMasteredPctText}（剩 ${transferStats.writeUnmasteredCount} 词）· 去转移 →"
        selectedTrackTab == 0 && transferStats.isReadReadyToTransfer ->
            "阅读轨已标熟 ${transferStats.readMasteredPctText}（剩 ${transferStats.readActiveRemainingCount} 词）· 去转移 →"
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "《${wordbook.title}》学习进度总览",
                color = TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 顶部三段切换胶囊：总览 | 听写轨 (W) | 阅读轨 (R)
                val tabTitles = listOf("总览", "听写轨 (W)", "阅读轨 (R)")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isDark) CardHighlight else Color(0xFFF3EFE7))
                        .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    tabTitles.forEachIndexed { idx, label ->
                        val active = selectedTrackTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (active) {
                                        if (isDark) palette.gold else Color(0xFF181715)
                                    } else {
                                        Color.Transparent
                                    }
                                )
                                .clickable { selectedTrackTab = idx }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else TextSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }

                // 中间核心：原生 Canvas 厚环形饼状图
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(146.dp)) {
                        val strokeWidth = 23.dp.toPx()
                        val radius = (size.minDimension - strokeWidth) / 2
                        val center = Offset(size.width / 2, size.height / 2)
                        val arcSize = Size(radius * 2, radius * 2)
                        val topLeft = Offset(center.x - radius, center.y - radius)

                        if (totalCount == 0) {
                            drawArc(
                                color = Color(0xFF94A3B8),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeWidth)
                            )
                        } else {
                            var currentAngle = -90f
                            val sweepMastered = (masteredCount.toFloat() / totalCount) * 360f
                            val sweepDay23 = (day23Count.toFloat() / totalCount) * 360f
                            val sweepStudying = (studyingCount.toFloat() / totalCount) * 360f
                            val sweepUnlearned = (unlearnedCount.toFloat() / totalCount) * 360f

                            if (sweepMastered > 0f) {
                                drawArc(
                                    color = Color(0xFF10B981),
                                    startAngle = currentAngle,
                                    sweepAngle = sweepMastered,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                )
                                currentAngle += sweepMastered
                            }
                            if (sweepDay23 > 0f) {
                                drawArc(
                                    color = Color(0xFF3B82F6),
                                    startAngle = currentAngle,
                                    sweepAngle = sweepDay23,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                )
                                currentAngle += sweepDay23
                            }
                            if (sweepStudying > 0f) {
                                drawArc(
                                    color = Color(0xFFF59E0B),
                                    startAngle = currentAngle,
                                    sweepAngle = sweepStudying,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                )
                                currentAngle += sweepStudying
                            }
                            if (sweepUnlearned > 0f) {
                                drawArc(
                                    color = Color(0xFF94A3B8),
                                    startAngle = currentAngle,
                                    sweepAngle = sweepUnlearned,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                )
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = when (selectedTrackTab) {
                                1 -> "听写标熟"
                                2 -> "阅读标熟"
                                else -> "已标熟"
                            },
                            color = TextSecondary,
                            fontSize = 11.5.sp
                        )
                        Text(
                            text = "${String.format(java.util.Locale.US, "%.1f", masteredPct)}%",
                            color = Color(0xFF10B981),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 饼图下方清晰图例明细
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isDark) CardHighlight else Color(0xFFF8FAFC))
                        .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 行 1：已标熟
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF10B981))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (selectedTrackTab == 0) "已完成（已标熟）" else "已标熟",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = "${masteredCount} 词 (${String.format(java.util.Locale.US, "%.1f", masteredPct)}%)",
                            color = Color(0xFF10B981),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // 阅读轨专属行：Day 2/3 复测中
                    if (selectedTrackTab == 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF3B82F6))
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Day 2/3 复测中",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                text = "${day23Count} 词 (${String.format(java.util.Locale.US, "%.1f", day23Pct)}%)",
                                color = Color(0xFF3B82F6),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // 复习中 / 在学
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF59E0B))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when (selectedTrackTab) {
                                    1 -> "复习中 / 待终检"
                                    2 -> "在学 / 复习中"
                                    else -> "学习中 / 复习中"
                                },
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = "${studyingCount} 词 (${String.format(java.util.Locale.US, "%.1f", studyingPct)}%)",
                            color = Color(0xFFF59E0B),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // 未学习
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF94A3B8))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "未学习",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = "${unlearnedCount} 词 (${String.format(java.util.Locale.US, "%.1f", unlearnedPct)}%)",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 达标轨道快捷转移行
                if (tabTransferTip != null && onOpenTransfer != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.transferBg)
                            .border(1.dp, palette.transferBorder, RoundedCornerShape(10.dp))
                            .clickable { onOpenTransfer() }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tabTransferTip,
                            color = palette.gold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 底部汇总提示
                val summaryLine = when (selectedTrackTab) {
                    1 -> "听写轨 ${totalCount} 词 · 已标熟 ${masteredCount} 词 · 剩 ${remainingCount} 词未标熟"
                    2 -> "阅读轨 ${totalCount} 词 · 已标熟 ${masteredCount} 词 · Day 2/3 ${day23Count} 词 · 待学 ${studyingCount + unlearnedCount} 词"
                    else -> "总词数 ${totalCount} 词 · 已完成 ${masteredCount} 词 · 还剩 ${remainingCount} 词未标熟"
                }
                Text(
                    text = summaryLine,
                    color = TextSecondary,
                    fontSize = 11.5.sp,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenDetail,
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
            ) {
                Text("进入词书学习", color = DarkBackground, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭", color = TextSecondary)
            }
        },
        containerColor = CardBackground
    )
}
