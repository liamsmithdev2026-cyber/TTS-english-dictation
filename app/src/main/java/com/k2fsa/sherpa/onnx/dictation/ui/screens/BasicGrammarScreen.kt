package com.k2fsa.sherpa.onnx.dictation.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.GrammarAdvancedTabContent
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.GrammarBasicsTabContent
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.GrammarClauseCategory
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.GrammarClausesTabContent
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.GrammarPalette
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.GrammarTenseId
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.GrammarTensesTabContent
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.GrammarVoiceMode
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.rememberGrammarPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 基础英语知识 · 暖纸黑金纯原生 Compose 交互式英语语法全览（12核心时态+过去将来时 / 五大句型与八大词性 / 三大从句双色骨架与折叠主干 / 语态·非谓语·虚拟语气，全例句支持本地离线 TTS 朗读）
 */
@Composable
fun BasicGrammarScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = rememberGrammarPalette()
    val scrollState = rememberScrollState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedTenseId by remember { mutableStateOf(GrammarTenseId.PRESENT_PERFECT_CONTINUOUS) }
    var replayTick by remember { mutableIntStateOf(0) }
    var selectedPatternId by remember { mutableStateOf("SVO") }
    var selectedPatternPartIdx by remember { mutableIntStateOf(0) }
    var expandedPosAbbrs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedClauseCategory by remember { mutableStateOf(GrammarClauseCategory.NOUN) }
    var isClauseSkeletonMode by remember { mutableStateOf(false) }
    var selectedVoiceMode by remember { mutableStateOf(GrammarVoiceMode.ACTIVE) }

    var playingSentence by remember { mutableStateOf<String?>(null) }
    var playJob by remember { mutableStateOf<Job?>(null) }

    BackHandler { onBack() }

    DisposableEffect(Unit) {
        onDispose {
            playJob?.cancel()
            SherpaTtsEngineManager.stopAudioImmediately()
        }
    }

    LaunchedEffect(selectedTab) {
        runCatching { scrollState.scrollTo(0) }
    }

    fun speakSentence(sentence: String) {
        val clean = sentence.trim()
        if (clean.isEmpty()) return
        playJob?.cancel()
        SherpaTtsEngineManager.stopAudioImmediately()
        playingSentence = clean
        playJob = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    SherpaTtsEngineManager.synthesizeAndPlayBlocking(clean)
                }
            } catch (_: Exception) {
                runCatching { SherpaTtsEngineManager.speakWithFallback(context, clean) }
            } finally {
                if (playingSentence == clean) playingSentence = null
            }
        }
    }

    val headerPillLabel = when (selectedTab) {
        0 -> "12时态时序"
        1 -> "句型与词性"
        2 -> "三大从句"
        else -> "进阶语法"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.appBg)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. 顶部极简导航栏（58.dp）
            GrammarTopHeader(
                statusLabel = headerPillLabel,
                palette = palette,
                onBack = onBack
            )

            // 2. 主滚动内容区（底部预留悬浮 Dock 安全高度）
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> GrammarTensesTabContent(
                        selectedTenseId = selectedTenseId,
                        replayTick = replayTick,
                        playingSentence = playingSentence,
                        palette = palette,
                        onSelectTense = { nextId ->
                            selectedTenseId = nextId
                            replayTick += 1
                        },
                        onReplayAnimation = { replayTick += 1 },
                        onSpeakSentence = { speakSentence(it) }
                    )
                    1 -> GrammarBasicsTabContent(
                        selectedPatternId = selectedPatternId,
                        selectedPatternPartIdx = selectedPatternPartIdx,
                        expandedPosAbbrs = expandedPosAbbrs,
                        playingSentence = playingSentence,
                        palette = palette,
                        onSelectPattern = {
                            selectedPatternId = it
                            selectedPatternPartIdx = 0
                        },
                        onSelectPatternPart = { selectedPatternPartIdx = it },
                        onTogglePosExpand = { abbr ->
                            expandedPosAbbrs = if (abbr in expandedPosAbbrs) {
                                expandedPosAbbrs - abbr
                            } else {
                                expandedPosAbbrs + abbr
                            }
                        },
                        onSpeakSentence = { speakSentence(it) }
                    )
                    2 -> GrammarClausesTabContent(
                        selectedCategory = selectedClauseCategory,
                        isSkeletonMode = isClauseSkeletonMode,
                        playingSentence = playingSentence,
                        palette = palette,
                        onSelectCategory = { selectedClauseCategory = it },
                        onToggleSkeletonMode = { isClauseSkeletonMode = !isClauseSkeletonMode },
                        onSpeakSentence = { speakSentence(it) }
                    )
                    else -> GrammarAdvancedTabContent(
                        voiceMode = selectedVoiceMode,
                        playingSentence = playingSentence,
                        palette = palette,
                        onSelectVoiceMode = { selectedVoiceMode = it },
                        onSpeakSentence = { speakSentence(it) }
                    )
                }
                Spacer(modifier = Modifier.height(92.dp))
            }
        }

        // 3. 底部悬浮胶囊 Tab Bar
        GrammarBottomTabBar(
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it },
            palette = palette,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun GrammarTopHeader(
    statusLabel: String,
    palette: GrammarPalette,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.headerBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(palette.cardBg)
                        .border(1.dp, palette.borderLight, CircleShape)
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                }

                Text(
                    text = "基础英语知识",
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.goldTint)
                    .border(1.dp, palette.goldBorder, RoundedCornerShape(999.dp))
                    .padding(horizontal = 11.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(palette.gold)
                )
                Text(
                    text = statusLabel,
                    color = palette.goldDeep,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = palette.borderLight)
    }
}

@Composable
private fun GrammarBottomTabBar(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    palette: GrammarPalette,
    modifier: Modifier = Modifier
) {
    val tabItems = listOf("12时态", "句型词性", "三大从句", "进阶语法")
    val dockShape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = dockShape,
                    ambientColor = Color.Black.copy(alpha = if (palette.isDark) 0.45f else 0.10f),
                    spotColor = Color.Black.copy(alpha = if (palette.isDark) 0.45f else 0.12f)
                )
                .clip(dockShape)
                .background(palette.cardBg.copy(alpha = 0.96f))
                .border(1.dp, palette.borderLight, dockShape)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabItems.forEachIndexed { idx, label ->
                val isSelected = selectedTab == idx
                val iconOffsetY by animateDpAsState(
                    targetValue = if (isSelected) (-1).dp else 0.dp,
                    animationSpec = tween(durationMillis = 180),
                    label = "grammarTabLift"
                )
                val fgColor = if (isSelected) palette.onInk else palette.textSecondary
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(dockShape)
                        .background(if (isSelected) palette.textPrimary else Color.Transparent)
                        .clickable { onSelectTab(idx) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                ) {
                    Box(modifier = Modifier.offset(y = iconOffsetY)) {
                        GrammarTabVectorIcon(tabIndex = idx, color = fgColor)
                    }
                    Text(
                        text = label,
                        color = fgColor,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun GrammarTabVectorIcon(
    tabIndex: Int,
    color: Color
) {
    Canvas(modifier = Modifier.size(17.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.65.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (tabIndex) {
            0 -> {
                // 时钟（12时态）
                drawCircle(
                    color = color,
                    radius = w * 0.40f,
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = stroke
                )
                val hands = Path().apply {
                    moveTo(w * 0.50f, h * 0.28f)
                    lineTo(w * 0.50f, h * 0.52f)
                    lineTo(w * 0.66f, h * 0.62f)
                }
                drawPath(path = hands, color = color, style = stroke)
            }
            1 -> {
                // 层级积木（句型词性）
                val topLayer = Path().apply {
                    moveTo(w * 0.50f, h * 0.16f)
                    lineTo(w * 0.86f, h * 0.34f)
                    lineTo(w * 0.50f, h * 0.52f)
                    lineTo(w * 0.14f, h * 0.34f)
                    close()
                }
                val midLayer = Path().apply {
                    moveTo(w * 0.14f, h * 0.54f)
                    lineTo(w * 0.50f, h * 0.72f)
                    lineTo(w * 0.86f, h * 0.54f)
                }
                val botLayer = Path().apply {
                    moveTo(w * 0.14f, h * 0.71f)
                    lineTo(w * 0.50f, h * 0.89f)
                    lineTo(w * 0.86f, h * 0.71f)
                }
                drawPath(path = topLayer, color = color, style = stroke)
                drawPath(path = midLayer, color = color, style = stroke)
                drawPath(path = botLayer, color = color, style = stroke)
            }
            2 -> {
                // 链接（三大从句）
                val link1 = Path().apply {
                    moveTo(w * 0.42f, h * 0.58f)
                    lineTo(w * 0.58f, h * 0.42f)
                }
                drawPath(path = link1, color = color, style = stroke)
                val leftLoop = Path().apply {
                    moveTo(w * 0.48f, h * 0.68f)
                    lineTo(w * 0.36f, h * 0.80f)
                    quadraticTo(w * 0.18f, h * 0.82f, w * 0.20f, h * 0.64f)
                    lineTo(w * 0.32f, h * 0.52f)
                }
                val rightLoop = Path().apply {
                    moveTo(w * 0.52f, h * 0.32f)
                    lineTo(w * 0.64f, h * 0.20f)
                    quadraticTo(w * 0.82f, h * 0.18f, w * 0.80f, h * 0.36f)
                    lineTo(w * 0.68f, h * 0.48f)
                }
                drawPath(path = leftLoop, color = color, style = stroke)
                drawPath(path = rightLoop, color = color, style = stroke)
            }
            else -> {
                // 闪电（进阶语法）
                val bolt = Path().apply {
                    moveTo(w * 0.56f, h * 0.12f)
                    lineTo(w * 0.20f, h * 0.56f)
                    lineTo(w * 0.49f, h * 0.56f)
                    lineTo(w * 0.44f, h * 0.88f)
                    lineTo(w * 0.80f, h * 0.44f)
                    lineTo(w * 0.51f, h * 0.44f)
                    close()
                }
                drawPath(path = bolt, color = color, style = stroke)
            }
        }
    }
}
