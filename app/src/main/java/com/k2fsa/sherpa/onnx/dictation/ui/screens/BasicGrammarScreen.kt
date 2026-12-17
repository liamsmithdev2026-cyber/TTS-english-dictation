package com.k2fsa.sherpa.onnx.dictation.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.GrammarBasicsTabContent
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.GrammarClauseCategory
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.GrammarClausesTabContent
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.GrammarPalette
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.GrammarTenseId
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.GrammarTensesTabContent
import com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar.rememberGrammarPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 基础英语知识 · 100% 纯原生 Compose 交互式英语语法全览
 * - Phase 1：原生壳 + 底部 4 栏导航 + Tab 1（12 核心时态 + 过去将来时 60fps Canvas 动效舞台 + 离线例句朗读）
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
    var expandedPosAbbrs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedClauseCategory by remember { mutableStateOf(GrammarClauseCategory.NOUN) }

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.appBg)
            .statusBarsPadding()
    ) {
        // 1. 顶部原生导航栏（58.dp）
        GrammarTopHeader(
            statusLabel = headerPillLabel,
            palette = palette,
            onBack = onBack
        )

        // 2. 主滚动内容区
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
                    expandedPosAbbrs = expandedPosAbbrs,
                    playingSentence = playingSentence,
                    palette = palette,
                    onSelectPattern = { selectedPatternId = it },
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
                    playingSentence = playingSentence,
                    palette = palette,
                    onSelectCategory = { selectedClauseCategory = it },
                    onSpeakSentence = { speakSentence(it) }
                )
                else -> GrammarPhasePlaceholderCard(
                    phaseTag = "Phase 4 即将上线",
                    title = "语态 · 非谓语 · 虚拟语气",
                    desc = "包含主动/被动语态一键切换对比、非谓语动词三剑客与 If 条件句虚拟语气速查。",
                    palette = palette
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // 3. 底部固定 4 栏 Tab Bar（68.dp + navigationBarsPadding）
        GrammarBottomTabBar(
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it },
            palette = palette
        )
    }
}

@Composable
private fun GrammarTopHeader(
    statusLabel: String,
    palette: GrammarPalette,
    onBack: () -> Unit
) {
    val pulseInfinite = rememberInfiniteTransition(label = "headerDotPulse")
    val dotAlpha by pulseInfinite.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "headerDotAlpha"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.headerBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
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
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF4F46E5), Color(0xFF06B6D4))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "G",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "英语语法基础全览",
                        color = palette.textPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "INTERACTIVE GRAMMAR APP",
                        color = palette.textMuted,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.indigoLight)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(palette.emerald.copy(alpha = dotAlpha))
                )
                Text(
                    text = statusLabel,
                    color = palette.indigo,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = palette.borderLight)
    }
}

@Composable
private fun GrammarPhasePlaceholderCard(
    phaseTag: String,
    title: String,
    desc: String,
    palette: GrammarPalette
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.cardBg)
            .border(1.dp, palette.borderLight, shape)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(palette.indigoLight)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = phaseTag,
                color = palette.indigo,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = title,
            color = palette.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = desc,
            color = palette.textSecondary,
            fontSize = 13.sp,
            lineHeight = 20.sp
        )
    }
}

@Composable
private fun GrammarBottomTabBar(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    palette: GrammarPalette
) {
    val tabItems = listOf("12时态", "句型词性", "三大从句", "进阶语法")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.headerBg)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 1.dp, color = palette.borderLight)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabItems.forEachIndexed { idx, label ->
                val isSelected = selectedTab == idx
                val iconOffsetY by animateDpAsState(
                    targetValue = if (isSelected) (-2).dp else 0.dp,
                    animationSpec = tween(durationMillis = 180),
                    label = "grammarTabLift"
                )
                val fgColor = if (isSelected) palette.indigo else palette.textMuted
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) palette.indigo.copy(alpha = 0.10f) else Color.Transparent)
                        .clickable { onSelectTab(idx) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(modifier = Modifier.offset(y = iconOffsetY)) {
                        GrammarTabVectorIcon(tabIndex = idx, color = fgColor)
                    }
                    Text(
                        text = label,
                        color = fgColor,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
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
    Canvas(modifier = Modifier.size(21.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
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
