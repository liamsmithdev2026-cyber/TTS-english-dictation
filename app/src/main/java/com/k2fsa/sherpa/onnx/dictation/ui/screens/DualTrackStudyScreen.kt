package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.R
import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuestion
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.SpellDiffType
import com.k2fsa.sherpa.onnx.dictation.model.ChapterInfo
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.repository.ReadingMistakeRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialAccentGlow
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialInkOnDarkMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.EditorialSurfaceDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGold
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldDark
import com.k2fsa.sherpa.onnx.dictation.ui.theme.WarmGoldLight
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import java.util.UUID

internal data class DualTrackPalette(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceSubtle: Color,
    val border: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val gold: Color,
    val goldInk: Color,
    val goldSoft: Color,
    val goldBorder: Color,
    val obsidian: Color,
    val obsidianInk: Color,
    val sage: Color,
    val sageSoft: Color,
    val sageBorder: Color,
    val errFg: Color,
    val errSoft: Color,
    val errBorder: Color,
    val switchOff: Color
)

@Composable
internal fun rememberDualTrackPalette(): DualTrackPalette {
    val isDark = LocalAppColors.current.isDark
    return remember(isDark) {
        if (isDark) {
            DualTrackPalette(
                isDark = true,
                canvas = Color(0xFF11100F),
                surface = Color(0xFF1B1A18),
                surfaceSubtle = Color(0xFF23201D),
                border = Color(0xFF2D2A26),
                inkPrimary = Color(0xFFF5F2EC),
                inkSecondary = Color(0xFF9E988E),
                inkMuted = Color(0xFF6E6961),
                gold = Color(0xFFCFA04E),
                goldInk = Color(0xFF141311),
                goldSoft = Color(0xFF282218),
                goldBorder = Color(0xFF4F3E21),
                obsidian = Color(0xFFCFA04E),
                obsidianInk = Color(0xFF141311),
                sage = Color(0xFF6BB892),
                sageSoft = Color(0xFF16251D),
                sageBorder = Color(0xFF264736),
                errFg = Color(0xFFE06C5F),
                errSoft = Color(0xFF2A1917),
                errBorder = Color(0xFF4D2824),
                switchOff = Color(0xFF3A3630)
            )
        } else {
            DualTrackPalette(
                isDark = false,
                canvas = Color(0xFFFAF8F3),
                surface = Color(0xFFFFFFFF),
                surfaceSubtle = Color(0xFFF5F1E8),
                border = Color(0xFFEAE4D8),
                inkPrimary = Color(0xFF1D1B18),
                inkSecondary = Color(0xFF6E6559),
                inkMuted = Color(0xFF9A9082),
                gold = Color(0xFFB9862A),
                goldInk = Color(0xFFFFFFFF),
                goldSoft = Color(0xFFFAF3E3),
                goldBorder = Color(0xFFEADBC0),
                obsidian = Color(0xFF1D1B18),
                obsidianInk = Color(0xFFFFFFFF),
                sage = Color(0xFF2E7D32),
                sageSoft = Color(0xFFECF7F0),
                sageBorder = Color(0xFFCDE6D5),
                errFg = Color(0xFFC8533B),
                errSoft = Color(0xFFFCEFED),
                errBorder = Color(0xFFF5D8D2),
                switchOff = Color(0xFFDCD6CA)
            )
        }
    }
}

private enum class ReadingTabPage {
    HOME,
    QUIZ,
    FINAL_CHECK,
    SPELLING_DRILL,
    TRACK_MANAGE,
    ERRORS,
    PROGRESS_DETAIL
}

/**
 * 「词书」Tab 主入口（黑金米白风，全页零紫色）
 * - 修复了从 WordListScreen 启动“开始阅读闯关”时因全词表尚未加载导致直接显示“已完成”的 Bug
 * - 接入智能出题引擎：同词性锁死、形近词释义借刀杀人、熟词僻义分号拆分、25%不连出E项、短语独立池、3层梯度形近干扰、历史混淆对回炉
 * - 新增“拼写精练”（美英拼写宽容 + 逐字母红绿Diff + 3阶提示不泄底）及可点击“今日已闯 / 已锁定 / 已标熟”进度明细页
 */
@Composable
fun DualTrackStudyScreen(
    repository: WordbookRepository,
    onOpenReadingWordList: (Wordbook) -> Unit,
    onStartDictationSession: (DictationConfig, List<WordItem>, String) -> Unit,
    externalQuizLaunch: Pair<String, List<WordItem>>? = null,
    onConsumeExternalQuizLaunch: () -> Unit = {},
    onFullScreenSubPageChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = rememberDualTrackPalette()

    val currentWordbook by repository.currentWordbookFlow.collectAsState()
    val allWordbooks by repository.wordbooksFlow.collectAsState()
    val allMistakes by ReadingMistakeRepository.mistakesFlow.collectAsState()

    var allWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    var activePage by remember(currentWordbook?.id) { mutableStateOf(ReadingTabPage.HOME) }
    var progressDetailInitialTab by remember { mutableIntStateOf(0) } // 0: 今日已闯, 1: 已锁定, 2: 已标熟
    var customQuizSession by remember { mutableStateOf<Triple<Long, String, List<WordItem>>?>(null) }
    var orbQuizSessionKey by remember { mutableLongStateOf(1L) }
    var showBookPickerDialog by remember { mutableStateOf(false) }

    var playingWordId by remember { mutableStateOf<String?>(null) }
    var playJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(activePage) {
        onFullScreenSubPageChange(activePage != ReadingTabPage.HOME)
    }

    DisposableEffect(Unit) {
        onDispose {
            onFullScreenSubPageChange(false)
            playJob?.cancel()
            SherpaTtsEngineManager.stopPlayback()
        }
    }

    LaunchedEffect(externalQuizLaunch) {
        if (externalQuizLaunch != null) {
            val (title, words) = externalQuizLaunch
            customQuizSession = Triple(System.nanoTime(), title, words)
            activePage = ReadingTabPage.QUIZ
            onConsumeExternalQuizLaunch()
        }
    }

    LaunchedEffect(currentWordbook?.id, currentWordbook?.totalWords) {
        val wb = currentWordbook
        if (wb == null) {
            allWords = emptyList()
            isLoading = false
        } else {
            isLoading = true
            allWords = repository.getWords(wb.id)
            isLoading = false
        }
    }

    val wbId = currentWordbook?.id ?: ""
    val allReadingWords = remember(allWords) {
        allWords.filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ }
    }

    val readingChapters = remember(currentWordbook?.chapters, allReadingWords) {
        val safeChapters = currentWordbook?.chapters.orEmpty()
        val result = mutableListOf<ChapterInfo>()
        val seenIds = mutableSetOf<String>()
        val seenNames = mutableSetOf<String>()
        val byId = allReadingWords.groupBy { it.chapterId }
        val byName = allReadingWords.groupBy { it.chapterName.trim() }

        for (ch in safeChapters) {
            val cid = ch.id.ifBlank { UUID.randomUUID().toString() }
            val cname = ch.name.ifBlank { "默认章节" }
            if (seenIds.add(cid)) {
                seenNames.add(cname.trim())
                val list = byId[cid].takeUnless { it.isNullOrEmpty() } ?: byName[cname.trim()].orEmpty()
                if (list.isNotEmpty()) {
                    result.add(ch.copy(id = cid, name = cname, wordCount = list.size))
                }
            }
        }
        for (w in allReadingWords) {
            val cid = w.chapterId.ifBlank { "ch_default" }
            val cname = w.chapterName.ifBlank { "默认章节" }
            if (!seenIds.contains(cid) && !seenNames.contains(cname.trim())) {
                seenIds.add(cid)
                seenNames.add(cname.trim())
                val list = byId[cid].takeUnless { it.isNullOrEmpty() } ?: byName[cname.trim()].orEmpty()
                result.add(ChapterInfo(id = cid, name = cname, wordCount = list.size))
            }
        }
        result
    }

    val activeReadingChapter = remember(readingChapters, allReadingWords) {
        readingChapters.firstOrNull { ch ->
            allReadingWords.any { w ->
                (w.chapterId == ch.id || w.chapterName.trim() == ch.name.trim()) &&
                    w.studyStatus != 3 && (!w.stage1Done || !w.stage2Done)
            }
        } ?: readingChapters.firstOrNull()
    }

    val activeUnitReadingWords = remember(allReadingWords, activeReadingChapter) {
        val ch = activeReadingChapter ?: return@remember allReadingWords
        val targetName = ch.name.trim()
        allReadingWords.filter {
            it.chapterId == ch.id || (targetName.isNotEmpty() && it.chapterName.trim() == targetName)
        }
    }

    val unitPendingWords = remember(activeUnitReadingWords) {
        activeUnitReadingWords.filter { it.studyStatus != 3 && (!it.stage1Done || !it.stage2Done) }
    }
    val dueReadingWords = remember(allReadingWords) {
        DualTrackQuizEngine.getDueReadingFinalWords(allReadingWords)
    }
    val frozenReadingWords = remember(allReadingWords) {
        DualTrackQuizEngine.getFrozenReadingFinalWords(allReadingWords)
    }
    val unmasteredReadingCount = remember(allReadingWords) {
        allReadingWords.count { it.studyStatus != 3 }
    }
    val masteredReadingWords = remember(allReadingWords) {
        allReadingWords.filter { it.studyStatus == 3 }
    }
    val pendingWriteWords = remember(allWords) {
        DualTrackQuizEngine.getPendingWriteWords(allWords)
    }

    val todayStartMs = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val todayStudiedReadingWords = remember(allReadingWords, todayStartMs) {
        allReadingWords.filter { it.lastStudiedTime >= todayStartMs }
    }

    val confusionMap = remember(allMistakes, wbId) {
        ReadingMistakeRepository.buildConfusionMap(wbId)
    }
    val timerSec = remember(activePage) { DualTrackQuizEngine.getTimerSeconds(context) }

    fun speakWord(item: WordItem) {
        val text = item.word.trim()
        if (text.isBlank()) return
        playJob?.cancel()
        playingWordId = item.id
        playJob = scope.launch {
            try {
                SherpaTtsEngineManager.speakWithFallback(context, text)
            } catch (_: Exception) {
            } finally {
                if (playingWordId == item.id) playingWordId = null
            }
        }
    }

    BackHandler(enabled = activePage != ReadingTabPage.HOME) {
        customQuizSession = null
        activePage = ReadingTabPage.HOME
    }

    if (currentWordbook == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.canvas)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "请先在仪表盘选择或导入词书",
                color = palette.inkSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }
        return
    }

    val wb = currentWordbook!!

    when (activePage) {
        ReadingTabPage.QUIZ -> {
            // 关键修复：等待词表与干扰池加载完成，绝不让空列表挂载并误判为“已完成”！
            if (isLoading && allWords.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.canvas)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircleBackButton(palette = palette) {
                            customQuizSession = null
                            activePage = ReadingTabPage.HOME
                        }
                    }
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.gold, strokeWidth = 2.dp)
                    }
                }
            } else {
                val customTriple = customQuizSession
                val byId = remember(allWords) { allWords.associateBy { it.id } }
                val quizSessionKey = customTriple?.first ?: orbQuizSessionKey
                val quizWords = if (customTriple != null) {
                    customTriple.third.map { w -> byId[w.id] ?: w }
                } else {
                    activeUnitReadingWords
                }
                val quizTitle = customTriple?.second ?: (activeReadingChapter?.name ?: "阅读单元闯关")
                val forceReplay = customTriple != null

                WholeGroupTwoStagePanel(
                    sessionKey = quizSessionKey,
                    unitName = quizTitle,
                    scopedWords = quizWords,
                    distractorCorpus = if (allWords.isNotEmpty()) allWords else quizWords,
                    confusionMap = confusionMap,
                    wordbookId = wb.id,
                    repository = repository,
                    palette = palette,
                    playingWordId = playingWordId,
                    forceReplayAll = forceReplay,
                    onSpeak = { speakWord(it) },
                    onBack = {
                        customQuizSession = null
                        activePage = ReadingTabPage.HOME
                    },
                    onWordsUpdated = { updated -> allWords = updated },
                    onEnterReadingFinal = {
                        customQuizSession = null
                        activePage = ReadingTabPage.FINAL_CHECK
                    }
                )
            }
        }

        ReadingTabPage.FINAL_CHECK -> {
            ReadingFinalCheckFullscreenPage(
                allPoolWords = allReadingWords,
                distractorCorpus = allWords,
                confusionMap = confusionMap,
                wordbookId = wb.id,
                repository = repository,
                palette = palette,
                onWordsUpdated = { updated -> allWords = updated },
                onBack = { activePage = ReadingTabPage.HOME }
            )
        }

        ReadingTabPage.SPELLING_DRILL -> {
            SpellingDrillFullscreenPage(
                readingWords = allReadingWords,
                writeWords = pendingWriteWords,
                allUnmasteredWords = allWords.filter { it.studyStatus != 3 },
                wordbookId = wb.id,
                repository = repository,
                palette = palette,
                onSpeak = { speakWord(it) },
                onWordsUpdated = { updated -> allWords = updated },
                onBack = { activePage = ReadingTabPage.HOME }
            )
        }

        ReadingTabPage.ERRORS -> {
            ReadingErrorNotebookScreen(
                wordbookId = wb.id,
                allWordbookWords = allWords,
                onBack = { activePage = ReadingTabPage.TRACK_MANAGE },
                onPracticeWords = { title, practiceList ->
                    customQuizSession = Triple(System.nanoTime(), title, practiceList)
                    activePage = ReadingTabPage.QUIZ
                }
            )
        }

        ReadingTabPage.TRACK_MANAGE -> {
            TrackManageFullscreenPage(
                words = allWords,
                wordbookId = wb.id,
                repository = repository,
                palette = palette,
                onOpenReadingErrors = { activePage = ReadingTabPage.ERRORS },
                onBack = { activePage = ReadingTabPage.HOME },
                onWordsUpdated = { updated -> allWords = updated }
            )
        }

        ReadingTabPage.PROGRESS_DETAIL -> {
            ReadingProgressDetailPage(
                initialTab = progressDetailInitialTab,
                todayStudiedWords = todayStudiedReadingWords,
                frozenWords = frozenReadingWords,
                masteredWords = masteredReadingWords,
                palette = palette,
                playingWordId = playingWordId,
                onSpeak = { speakWord(it) },
                onBack = { activePage = ReadingTabPage.HOME }
            )
        }

        ReadingTabPage.HOME -> {
            val heroPercent: Int
            val heroPrimaryStatus: String
            val heroSecondaryStatus: String
            val heroProgressFraction: Float
            val onHeroOrbClick: () -> Unit
            val secondaryStripText: String?
            val secondaryStripAction: String?
            val onSecondaryStripClick: () -> Unit

            if (dueReadingWords.isNotEmpty()) {
                val totalFinalToday = dueReadingWords.size + masteredReadingWords.size
                heroPercent = if (totalFinalToday > 0) {
                    ((masteredReadingWords.size.toFloat() / totalFinalToday) * 100f).toInt().coerceIn(8, 99)
                } else 50
                heroPrimaryStatus = "今日阅读辨认"
                heroSecondaryStatus = "已解锁 ${dueReadingWords.size} 词 · 连续 2 天秒过标熟"
                heroProgressFraction = if (totalFinalToday > 0) {
                    (masteredReadingWords.size.toFloat() / totalFinalToday).coerceIn(0.12f, 0.96f)
                } else 0.35f
                onHeroOrbClick = { activePage = ReadingTabPage.FINAL_CHECK }
                if (unitPendingWords.isNotEmpty()) {
                    secondaryStripText = "${activeReadingChapter?.name ?: "在学单元"} · 剩 ${unitPendingWords.size} 词待闯关"
                    secondaryStripAction = "去闯关 →"
                    onSecondaryStripClick = {
                        customQuizSession = null
                        orbQuizSessionKey = System.nanoTime()
                        activePage = ReadingTabPage.QUIZ
                    }
                } else {
                    secondaryStripText = "阅读终检 · 剩 ${dueReadingWords.size} 词（${if (timerSec == 0) "不限时" else "${timerSec}s"} 限时）"
                    secondaryStripAction = "去终检 →"
                    onSecondaryStripClick = { activePage = ReadingTabPage.FINAL_CHECK }
                }
            } else if (unitPendingWords.isNotEmpty()) {
                val unitTotal = activeUnitReadingWords.size.coerceAtLeast(1)
                val unitDone = (unitTotal - unitPendingWords.size).coerceAtLeast(0)
                heroPercent = ((unitDone.toFloat() / unitTotal) * 100f).toInt().coerceIn(0, 99)
                heroPrimaryStatus = "待闯关"
                heroSecondaryStatus = "${activeReadingChapter?.name ?: "第1单元"} · 剩 ${unitPendingWords.size}/$unitTotal 词"
                heroProgressFraction = (unitDone.toFloat() / unitTotal).coerceIn(0.08f, 0.96f)
                onHeroOrbClick = {
                    customQuizSession = null
                    orbQuizSessionKey = System.nanoTime()
                    activePage = ReadingTabPage.QUIZ
                }
                if (frozenReadingWords.isNotEmpty()) {
                    secondaryStripText = "已锁定 ${frozenReadingWords.size} 词 · 次日 00:00 点圆球开始阅读辨认"
                    secondaryStripAction = "看明细 →"
                    onSecondaryStripClick = {
                        progressDetailInitialTab = 1
                        activePage = ReadingTabPage.PROGRESS_DETAIL
                    }
                } else {
                    secondaryStripText = null
                    secondaryStripAction = null
                    onSecondaryStripClick = {}
                }
            } else if (frozenReadingWords.isNotEmpty()) {
                heroPercent = 100
                heroPrimaryStatus = "今日已锁定"
                heroSecondaryStatus = "${frozenReadingWords.size} 词已锁定 · 次日点圆球进行阅读辨认"
                heroProgressFraction = 1f
                onHeroOrbClick = { activePage = ReadingTabPage.FINAL_CHECK }
                secondaryStripText = "等待次日 00:00 解锁阅读辨认"
                secondaryStripAction = "终检设置 →"
                onSecondaryStripClick = { activePage = ReadingTabPage.FINAL_CHECK }
            } else if (allReadingWords.isNotEmpty()) {
                heroPercent = 100
                heroPrimaryStatus = "阅读已全熟"
                heroSecondaryStatus = "全部 ${allReadingWords.size} 个阅读词已达成 3 天全对标熟"
                heroProgressFraction = 1f
                onHeroOrbClick = {
                    progressDetailInitialTab = 2
                    activePage = ReadingTabPage.PROGRESS_DETAIL
                }
                secondaryStripText = null
                secondaryStripAction = null
                onSecondaryStripClick = {}
            } else {
                heroPercent = 0
                heroPrimaryStatus = "暂无阅读词"
                heroSecondaryStatus = "未标 [R] 词已全部归入听写轨 · 点击管理分轨"
                heroProgressFraction = 0f
                onHeroOrbClick = { activePage = ReadingTabPage.TRACK_MANAGE }
                secondaryStripText = "去词表设置阅读免写词 (R) 或导入 |[R] 词书"
                secondaryStripAction = "去分轨 →"
                onSecondaryStripClick = { activePage = ReadingTabPage.TRACK_MANAGE }
            }

            val spellDrillCount = (allReadingWords.count { it.studyStatus != 3 } + pendingWriteWords.size).coerceAtLeast(0)

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.canvas)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    ReadingHubHeaderBar(
                        bookTitle = wb.title,
                        palette = palette,
                        onOpenBookPicker = { showBookPickerDialog = true }
                    )
                }

                item {
                    ReadingHeroConsoleCard(
                        percentText = "$heroPercent%",
                        primaryStatus = heroPrimaryStatus,
                        secondaryStatus = heroSecondaryStatus,
                        progressFraction = heroProgressFraction,
                        secondaryStripText = secondaryStripText,
                        secondaryStripAction = secondaryStripAction,
                        onOrbClick = onHeroOrbClick,
                        onSecondaryStripClick = onSecondaryStripClick
                    )
                }

                // 2x2 Bento: [在学词书 | 阅读终检] / [拼写精练 | 词表与轨道]
                item {
                    ReadingBentoFeatureGrid(
                        palette = palette,
                        unitTag = activeReadingChapter?.name ?: wb.title,
                        unmasteredReadingCount = unmasteredReadingCount,
                        dueReadingCount = dueReadingWords.size,
                        frozenReadingCount = frozenReadingWords.size,
                        timerSec = timerSec,
                        spellDrillCount = spellDrillCount,
                        totalBookWordsCount = allWords.size,
                        onOpenReadingUnits = { onOpenReadingWordList(wb) },
                        onOpenFinalCheck = { activePage = ReadingTabPage.FINAL_CHECK },
                        onOpenSpellingDrill = { activePage = ReadingTabPage.SPELLING_DRILL },
                        onOpenManage = { activePage = ReadingTabPage.TRACK_MANAGE }
                    )
                }

                // 底部可点击双栏进度条：今日已闯(N) | 已锁定(M)
                item {
                    ReadingBottomSummaryStrip(
                        todayStudiedCount = todayStudiedReadingWords.size,
                        lockedCount = frozenReadingWords.size,
                        masteredCount = masteredReadingWords.size,
                        palette = palette,
                        onOpenTodayDetail = {
                            progressDetailInitialTab = 0
                            activePage = ReadingTabPage.PROGRESS_DETAIL
                        },
                        onOpenLockedDetail = {
                            progressDetailInitialTab = 1
                            activePage = ReadingTabPage.PROGRESS_DETAIL
                        }
                    )
                }

                item {
                    Spacer(modifier = Modifier.navigationBarsPadding().height(92.dp))
                }
            }
        }
    }

    if (showBookPickerDialog) {
        AlertDialog(
            onDismissRequest = { showBookPickerDialog = false },
            containerColor = palette.surface,
            shape = RoundedCornerShape(18.dp),
            title = {
                Text(
                    text = "切换当前词书",
                    color = palette.inkPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allWordbooks.forEach { book ->
                        val isCurrent = book.id == wb.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isCurrent) palette.goldSoft else palette.surfaceSubtle)
                                .border(1.dp, if (isCurrent) palette.gold else palette.border, RoundedCornerShape(12.dp))
                                .clickable {
                                    showBookPickerDialog = false
                                    if (!isCurrent) {
                                        scope.launch { repository.setCurrentWordbook(book.id) }
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = book.title,
                                    color = if (isCurrent) palette.gold else palette.inkPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${book.chapters.size} 章节 · 共 ${book.totalWords} 词",
                                    color = palette.inkSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            if (isCurrent) {
                                Text(
                                    text = "在学",
                                    color = palette.gold,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBookPickerDialog = false }) {
                    Text("关闭", color = palette.inkSecondary)
                }
            }
        )
    }
}

// ============================================================================
// HOME UI COMPONENTS (MATCHING WORDHOOKHUB EDITORIAL OBSIDIAN / WARM CREAM)
// ============================================================================

@Composable
private fun ReadingHubHeaderBar(
    bookTitle: String,
    palette: DualTrackPalette,
    onOpenBookPicker: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                modifier = Modifier.height(16.dp)
            ) {
                val heights = listOf(8.dp, 14.dp, 16.dp, 10.dp)
                heights.forEachIndexed { idx, h ->
                    val barColor = if (idx % 2 == 0) palette.inkPrimary else WarmGold
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .height(h)
                            .clip(RoundedCornerShape(999.dp))
                            .background(barColor)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "词书",
                color = palette.inkPrimary,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(palette.surface)
                .border(1.dp, palette.border, CircleShape)
                .clickable { onOpenBookPicker() }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = bookTitle.ifBlank { "切换词书" },
                color = palette.inkSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.heightIn(max = 18.dp)
            )
            Text(
                text = "▾",
                color = palette.inkMuted,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun ReadingHeroConsoleCard(
    percentText: String,
    primaryStatus: String,
    secondaryStatus: String,
    progressFraction: Float,
    secondaryStripText: String?,
    secondaryStripAction: String?,
    onOrbClick: () -> Unit,
    onSecondaryStripClick: () -> Unit
) {
    val isDark = LocalAppColors.current.isDark
    val heroShape = RoundedCornerShape(22.dp)
    val darkBg = if (isDark) Color(0xFF1A1A1E) else EditorialSurfaceDark
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "reading_hero_progress"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isDark) 0.dp else 12.dp,
                shape = heroShape,
                ambientColor = Color(0x26161618),
                spotColor = Color(0x2B161618)
            )
            .clip(heroShape)
            .background(darkBg)
            .then(if (isDark) Modifier.border(1.dp, CardBorder, heroShape) else Modifier)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(EditorialAccentGlow.copy(alpha = 0.55f), Color.Transparent),
                        center = Offset(size.width - 24.dp.toPx(), 16.dp.toPx()),
                        radius = 120.dp.toPx()
                    ),
                    radius = 120.dp.toPx(),
                    center = Offset(size.width - 24.dp.toPx(), 16.dp.toPx())
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = percentText,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontFeatureSettings = "tnum"
                    ),
                    color = EditorialInkOnDark,
                    fontSize = 42.sp,
                    lineHeight = 42.sp,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.Center) {
                    Text(
                        text = primaryStatus,
                        color = EditorialInkOnDark,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = secondaryStatus,
                        color = EditorialInkOnDarkMuted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(46.dp)
                    .shadow(8.dp, CircleShape, ambientColor = EditorialAccentGlow, spotColor = EditorialAccentGlow)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(WarmGold, WarmGoldDark)))
                    .clickable { onOrbClick() },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(16.dp)) {
                    val path = Path().apply {
                        moveTo(size.width * 0.26f, size.height * 0.14f)
                        lineTo(size.width * 0.86f, size.height * 0.50f)
                        lineTo(size.width * 0.26f, size.height * 0.86f)
                        close()
                    }
                    drawPath(path, color = Color(0xFF161618))
                }
            }
        }

        if (!secondaryStripText.isNullOrBlank() && !secondaryStripAction.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.06f))
                    .clickable { onSecondaryStripClick() }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = secondaryStripText,
                    color = EditorialInkOnDarkMuted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Text(
                    text = secondaryStripAction,
                    color = WarmGold,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(Color.White.copy(alpha = 0.10f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .fillMaxHeight()
                    .background(WarmGold)
            )
        }
    }
}

@Composable
private fun ReadingBentoFeatureGrid(
    palette: DualTrackPalette,
    unitTag: String,
    unmasteredReadingCount: Int,
    dueReadingCount: Int,
    frozenReadingCount: Int,
    timerSec: Int,
    spellDrillCount: Int,
    totalBookWordsCount: Int,
    onOpenReadingUnits: () -> Unit,
    onOpenFinalCheck: () -> Unit,
    onOpenSpellingDrill: () -> Unit,
    onOpenManage: () -> Unit
) {
    val isDark = palette.isDark
    val cardShape = RoundedCornerShape(20.dp)

    val unitBrush = if (isDark) {
        Brush.linearGradient(listOf(Color(0xFF241F17), Color(0xFF1B1813)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFFFFDF9), Color(0xFFFBF5E8)))
    }
    val finalBrush = if (isDark) {
        Brush.linearGradient(listOf(Color(0xFF16221C), Color(0xFF141B17)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFF6FCF8), Color(0xFFECF7F0)))
    }
    val spellBrush = if (isDark) {
        Brush.linearGradient(listOf(Color(0xFF261A18), Color(0xFF1C1514)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFFFFBF9), Color(0xFFFDF1ED)))
    }
    val manageBrush = if (isDark) {
        Brush.linearGradient(listOf(Color(0xFF201F1D), Color(0xFF181716)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF5F3EE)))
    }

    val unitBorder = Color(0x3DC89236)
    val finalBorder = Color(0x383D7A5E)
    val spellBorder = Color(0x38C95B42)
    val manageBorder = if (isDark) palette.border else Color(0xFFE8E3D9)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 第一行：第一步 在学词书(阅读单元) | 第二步 阅读终检
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 142.dp)
                    .shadow(if (isDark) 0.dp else 3.dp, cardShape, ambientColor = Color(0x0A161618))
                    .clip(cardShape)
                    .background(unitBrush)
                    .border(1.dp, unitBorder, cardShape)
                    .clickable { onOpenReadingUnits() }
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "在学词书",
                            color = palette.inkPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Icon(
                            painter = painterResource(id = R.drawable.ic_arrow_right),
                            contentDescription = null,
                            tint = palette.inkMuted,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isDark) Color(0xFF2D2416) else EditorialSurfaceDark)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = unitTag,
                            style = TextStyle(fontFamily = FontFamily.Monospace),
                            color = WarmGoldLight,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "$unmasteredReadingCount",
                                style = TextStyle(fontFamily = FontFamily.Serif, fontFeatureSettings = "tnum"),
                                color = palette.inkPrimary,
                                fontSize = 32.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "词",
                                color = palette.inkSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "阅读轨 · 选单元",
                            color = palette.inkMuted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    DualToneOpenBookIcon(sizeDp = 32)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 142.dp)
                    .shadow(if (isDark) 0.dp else 3.dp, cardShape, ambientColor = Color(0x0A161618))
                    .clip(cardShape)
                    .background(finalBrush)
                    .border(1.dp, finalBorder, cardShape)
                    .clickable { onOpenFinalCheck() }
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "阅读终检",
                        color = palette.inkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.sageSoft)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (timerSec == 0) "不限时" else "${timerSec}s 限时",
                            color = palette.sage,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "$dueReadingCount",
                                style = TextStyle(fontFamily = FontFamily.Serif, fontFeatureSettings = "tnum"),
                                color = palette.inkPrimary,
                                fontSize = 32.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "词",
                                color = palette.inkSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (frozenReadingCount > 0 && dueReadingCount == 0) "已锁${frozenReadingCount}词" else "连续2天秒过标熟",
                            color = palette.inkMuted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    SageSealCheckIcon(sizeDp = 32)
                }
            }
        }

        // 第二行：拼写精练(美英宽容 + Diff + 3阶提示) | 词表与轨道
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 142.dp)
                    .shadow(if (isDark) 0.dp else 3.dp, cardShape, ambientColor = Color(0x0A161618))
                    .clip(cardShape)
                    .background(spellBrush)
                    .border(1.dp, spellBorder, cardShape)
                    .clickable { onOpenSpellingDrill() }
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "拼写精练",
                        color = palette.inkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.errSoft)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Diff",
                            color = palette.errFg,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "$spellDrillCount",
                                style = TextStyle(fontFamily = FontFamily.Serif, fontFeatureSettings = "tnum"),
                                color = palette.inkPrimary,
                                fontSize = 32.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "词",
                                color = palette.inkSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "三阶提示 · 美英宽容",
                            color = palette.inkMuted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    TerracottaStackedCardsIcon(sizeDp = 32)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 142.dp)
                    .shadow(if (isDark) 0.dp else 3.dp, cardShape, ambientColor = Color(0x0A161618))
                    .clip(cardShape)
                    .background(manageBrush)
                    .border(1.dp, manageBorder, cardShape)
                    .clickable { onOpenManage() }
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "词表与轨道",
                        color = palette.inkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.surfaceSubtle)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "管理",
                            color = palette.inkSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "$totalBookWordsCount",
                                style = TextStyle(fontFamily = FontFamily.Serif, fontFeatureSettings = "tnum"),
                                color = palette.inkPrimary,
                                fontSize = 32.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "词",
                                color = palette.inkSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "R/W 分轨与看板",
                            color = palette.inkMuted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    TrackSliderVectorIcon(color = palette.inkSecondary)
                }
            }
        }
    }
}

@Composable
private fun ReadingBottomSummaryStrip(
    todayStudiedCount: Int,
    lockedCount: Int,
    masteredCount: Int,
    palette: DualTrackPalette,
    onOpenTodayDetail: () -> Unit,
    onOpenLockedDetail: () -> Unit
) {
    val barShape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(if (palette.isDark) 0.dp else 3.dp, barShape, ambientColor = Color(0x0A161618))
            .clip(barShape)
            .background(palette.surface)
            .border(1.dp, palette.border, barShape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 左侧：今日已闯（可点击看明细）
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable { onOpenTodayDetail() },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "今日已闯",
                    color = palette.inkMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "$todayStudiedCount",
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum"),
                        color = palette.inkPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "词",
                        color = palette.inkMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(bottom = 1.dp)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.padding(end = 12.dp)
            ) {
                Box(modifier = Modifier.width(3.dp).height(8.dp).clip(RoundedCornerShape(2.dp)).background(palette.goldBorder))
                Box(modifier = Modifier.width(3.dp).height(12.dp).clip(RoundedCornerShape(2.dp)).background(WarmGoldLight))
                Box(modifier = Modifier.width(3.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(WarmGold))
            }
        }

        Box(
            modifier = Modifier
                .width(1.dp)
                .height(34.dp)
                .background(palette.border)
        )

        // 右侧：已锁定（可点击看明细 + 附带已标熟计数）
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable { onOpenLockedDetail() }
                .padding(start = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "已锁定 · 熟$masteredCount",
                    color = palette.inkMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "$lockedCount",
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum"),
                        color = palette.inkPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "词",
                        color = palette.inkMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(bottom = 1.dp)
                    )
                }
            }
            Icon(
                painter = painterResource(id = R.drawable.ic_arrow_right),
                contentDescription = null,
                tint = palette.inkMuted,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

// ============================================================================
// FULLSCREEN SUB-PAGE: 今日已闯 / 已锁定 / 已标熟 明细页（隐藏底栏）
// ============================================================================

@Composable
private fun ReadingProgressDetailPage(
    initialTab: Int,
    todayStudiedWords: List<WordItem>,
    frozenWords: List<WordItem>,
    masteredWords: List<WordItem>,
    palette: DualTrackPalette,
    playingWordId: String?,
    onSpeak: (WordItem) -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val activeList = when (selectedTab) {
        0 -> todayStudiedWords
        1 -> frozenWords
        else -> masteredWords
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            CircleBackButton(palette = palette, onClick = onBack)
            Text(
                text = "阅读进度明细",
                color = palette.inkPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.size(36.dp))
        }

        // 3 项分段切换：今日已闯 | 已锁定 | 已标熟
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surfaceSubtle)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val tabs = listOf(
                Triple(0, "今日已闯", todayStudiedWords.size),
                Triple(1, "已锁定", frozenWords.size),
                Triple(2, "已标熟", masteredWords.size)
            )
            tabs.forEach { (idx, title, count) ->
                val sel = selectedTab == idx
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) palette.surface else Color.Transparent)
                        .then(if (sel) Modifier.border(1.dp, palette.border, RoundedCornerShape(8.dp)) else Modifier)
                        .clickable { selectedTab = idx },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "$title ($count)",
                        color = if (sel) palette.inkPrimary else palette.inkSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        if (activeList.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when (selectedTab) {
                        0 -> "今天暂未在阅读轨闯过词，点击主页金色圆球开始吧"
                        1 -> "当前没有处于 24h 时间锁冷冻期的单词"
                        else -> "暂无已达 3 天全对标熟的阅读词"
                    },
                    color = palette.inkMuted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(activeList, key = { it.id }, contentType = { "progress_word_row" }) { w ->
                    val statusTag = when {
                        w.studyStatus == 3 -> "已标熟"
                        w.unlockAt > System.currentTimeMillis() -> "已锁定 · 终检 ${w.finalStreak}/2"
                        w.stage1Done && w.stage2Done -> "可终检 ${w.finalStreak}/2"
                        w.stage1Done -> "第1关已过"
                        else -> "今日已闯"
                    }
                    val norm = remember(w.word, w.pos, w.meaning) {
                        DatabasePosNormalizer.normalizeWordItem(w, dbLookupFallback = false)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                            .clickable { onSpeak(w) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = w.word,
                                    color = if (playingWordId == w.id) palette.gold else palette.inkPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                DualTrackSpeakerIcon(
                                    color = if (playingWordId == w.id) palette.gold else palette.inkMuted
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (norm.pos.isNotBlank()) "${norm.pos} ${norm.meaning}" else norm.meaning,
                                color = palette.inkSecondary,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (w.studyStatus == 3) palette.sageSoft else palette.goldSoft
                                )
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = statusTag,
                                color = if (w.studyStatus == 3) palette.sage else palette.gold,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// FULLSCREEN SUB-PAGE: 拼写精练（看中文填英文：美英宽容 + 逐字母红绿Diff + 3阶提示）
// ============================================================================

@Composable
private fun SpellingDrillFullscreenPage(
    readingWords: List<WordItem>,
    writeWords: List<WordItem>,
    allUnmasteredWords: List<WordItem>,
    wordbookId: String,
    repository: WordbookRepository,
    palette: DualTrackPalette,
    onSpeak: (WordItem) -> Unit,
    onWordsUpdated: (List<WordItem>) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var scopeMode by remember {
        mutableIntStateOf(
            when {
                writeWords.isNotEmpty() -> 1
                readingWords.any { it.studyStatus != 3 } -> 0
                else -> 2
            }
        )
    }

    val activePool = remember(scopeMode, readingWords, writeWords, allUnmasteredWords) {
        when (scopeMode) {
            0 -> readingWords.filter { it.studyStatus != 3 }.ifEmpty { readingWords }
            1 -> writeWords.ifEmpty { allUnmasteredWords }
            else -> allUnmasteredWords
        }
    }

    var queueIds by remember(scopeMode, wordbookId) {
        mutableStateOf(activePool.shuffled().map { it.id })
    }

    var userInput by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }
    var isAnswerOk by remember { mutableStateOf(false) }
    var isVariantMatch by remember { mutableStateOf(false) }
    var hintLevel by remember { mutableIntStateOf(0) } // 0, 1=首尾+字长, 2=+离线TTS, 3=+亮答案并回炉

    val byId = remember(activePool) { activePool.associateBy { it.id } }
    val currentWord = queueIds.firstOrNull()?.let { byId[it] }

    fun submitCurrent() {
        val target = currentWord ?: return
        if (submitted) return
        val cleanInput = userInput.trim()
        val ok = DualTrackQuizEngine.isSpellingEquivalent(cleanInput, target.word)
        val exact = cleanInput.equals(target.word.trim(), ignoreCase = true)
        submitted = true
        isAnswerOk = ok
        isVariantMatch = ok && !exact

        if (ok) {
            queueIds = queueIds.drop(1)
            scope.launch {
                val updated = repository.updateWordDualTrack(wordbookId, target.id) { old ->
                    old.copy(lastStudiedTime = System.currentTimeMillis())
                }
                if (updated.isNotEmpty()) onWordsUpdated(updated)
            }
        } else {
            queueIds = queueIds.drop(1) + target.id
            scope.launch {
                val updated = repository.updateWordDualTrack(wordbookId, target.id) { old ->
                    old.copy(
                        hadMistake = true,
                        lastWrongSpelling = cleanInput,
                        lastStudiedTime = System.currentTimeMillis()
                    )
                }
                if (updated.isNotEmpty()) onWordsUpdated(updated)
            }
        }
    }

    fun triggerNext() {
        userInput = ""
        submitted = false
        isAnswerOk = false
        isVariantMatch = false
        hintLevel = 0
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            CircleBackButton(palette = palette, onClick = onBack)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "看中文填英文 · 拼写精练",
                    color = palette.inkPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "美英拼写宽容 · 红绿逐字Diff · 3阶提示",
                    color = palette.inkMuted,
                    fontSize = 11.sp
                )
            }
            Spacer(modifier = Modifier.size(36.dp))
        }

        // 练词范围标签
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TrackManageFilterPill(
                label = "阅读词 (${readingWords.count { it.studyStatus != 3 }})",
                selected = scopeMode == 0,
                activeBg = palette.obsidian,
                activeInk = palette.obsidianInk,
                idleInk = palette.inkSecondary,
                palette = palette,
                onClick = { scopeMode = 0; triggerNext() }
            )
            TrackManageFilterPill(
                label = "听写待练 (${writeWords.size})",
                selected = scopeMode == 1,
                activeBg = palette.obsidian,
                activeInk = palette.obsidianInk,
                idleInk = palette.inkSecondary,
                palette = palette,
                onClick = { scopeMode = 1; triggerNext() }
            )
            TrackManageFilterPill(
                label = "全部未熟 (${allUnmasteredWords.size})",
                selected = scopeMode == 2,
                activeBg = palette.obsidian,
                activeInk = palette.obsidianInk,
                idleInk = palette.inkSecondary,
                palette = palette,
                onClick = { scopeMode = 2; triggerNext() }
            )
        }

        if (currentWord == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(24.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (activePool.isEmpty()) "当前范围暂无词条" else "本轮拼写精练已全部通过！",
                    color = palette.inkPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                if (activePool.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.obsidian)
                            .clickable {
                                queueIds = activePool.shuffled().map { it.id }
                                triggerNext()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "再来一轮乱序巩固",
                            color = palette.obsidianInk,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        } else {
            val meanDisplay = remember(currentWord.id) {
                DualTrackQuizEngine.formatDisplayMeaning(currentWord)
            }

            // 题面卡片
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(if (palette.isDark) 0.dp else 4.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x0E161618))
                    .clip(RoundedCornerShape(24.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(24.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "剩余 ${queueIds.size} 词",
                    color = palette.inkMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = meanDisplay,
                    color = palette.inkPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    lineHeight = 28.sp
                )

                if (hintLevel in 1..3) {
                    val hintText = DualTrackQuizEngine.buildStepHintText(currentWord.word, hintLevel)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.goldSoft)
                            .border(1.dp, palette.goldBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = hintText,
                            color = palette.gold,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // 输入框
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface)
                    .border(1.5.dp, if (submitted) (if (isAnswerOk) palette.sage else palette.errFg) else palette.goldBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                if (userInput.isEmpty()) {
                    Text(
                        text = "输入英文单词或短语（忽略大小写/美英变体）...",
                        color = palette.inkMuted,
                        fontSize = 14.sp
                    )
                }
                BasicTextField(
                    value = userInput,
                    onValueChange = { if (!submitted) userInput = it },
                    enabled = !submitted,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = palette.inkPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    ),
                    cursorBrush = SolidColor(palette.gold),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submitCurrent() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 操作按钮行：3阶提示不泄底 + 提交检查
            if (!submitted) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(palette.goldSoft)
                            .border(1.dp, palette.goldBorder, RoundedCornerShape(15.dp))
                            .clickable {
                                val nextLevel = (hintLevel + 1).coerceAtMost(3)
                                hintLevel = nextLevel
                                if (nextLevel == 2) {
                                    onSpeak(currentWord)
                                } else if (nextLevel == 3) {
                                    // 第3次亮完整答案并记为错词回炉队尾
                                    submitted = true
                                    isAnswerOk = false
                                    isVariantMatch = false
                                    queueIds = queueIds.drop(1) + currentWord.id
                                    scope.launch {
                                        val updated = repository.updateWordDualTrack(wordbookId, currentWord.id) { old ->
                                            old.copy(hadMistake = true, lastStudiedTime = System.currentTimeMillis())
                                        }
                                        if (updated.isNotEmpty()) onWordsUpdated(updated)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val hintBtnText = when (hintLevel) {
                            0 -> "提示 1/3 · 首尾字长"
                            1 -> "提示 2/3 · 听发音"
                            else -> "提示 3/3 · 看答案"
                        }
                        Text(
                            text = hintBtnText,
                            color = palette.gold,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(palette.obsidian)
                            .clickable(enabled = userInput.isNotBlank()) { submitCurrent() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "提交核对",
                            color = palette.obsidianInk,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                // 提交反馈卡片（正确 / 逐字母红绿 Diff）
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isAnswerOk) palette.sageSoft else palette.errSoft)
                        .border(1.dp, if (isAnswerOk) palette.sageBorder else palette.errBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isAnswerOk) {
                        Text(
                            text = if (isVariantMatch) {
                                "拼写正确（美英变体均认可） · 标准参考：${currentWord.word}"
                            } else {
                                "拼写完全正确！${currentWord.word}"
                            },
                            color = palette.sage,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else if (hintLevel >= 3 && userInput.isBlank()) {
                        Text(
                            text = "已亮出答案（已移入队尾回炉重练）：${currentWord.word}",
                            color = palette.errFg,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        val segments = remember(userInput, currentWord.word) {
                            DualTrackQuizEngine.computeCharLevelDiff(userInput, currentWord.word)
                        }
                        val diffAnnotated = buildAnnotatedString {
                            segments.forEach { seg ->
                                when (seg.type) {
                                    SpellDiffType.MATCH -> withStyle(
                                        SpanStyle(color = palette.sage, fontWeight = FontWeight.Bold)
                                    ) {
                                        append(seg.text)
                                    }
                                    SpellDiffType.MISSING -> withStyle(
                                        SpanStyle(
                                            color = palette.errFg,
                                            fontWeight = FontWeight.ExtraBold,
                                            textDecoration = TextDecoration.Underline
                                        )
                                    ) {
                                        append("[${seg.text}]")
                                    }
                                    SpellDiffType.EXTRA -> withStyle(
                                        SpanStyle(
                                            color = palette.errFg.copy(alpha = 0.72f),
                                            textDecoration = TextDecoration.LineThrough
                                        )
                                    ) {
                                        append(seg.text)
                                    }
                                }
                            }
                        }
                        Text(
                            text = "红绿逐字纠错（方括号为漏写字母，删除线为多写）：",
                            color = palette.errFg,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = diffAnnotated,
                            fontSize = 19.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "正确拼写：${currentWord.word}（已加入队尾稍后重测）",
                            color = palette.inkSecondary,
                            fontSize = 12.sp
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.obsidian)
                        .clickable { triggerNext() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (queueIds.isEmpty()) "完成本轮拼写" else "下一个词 (${queueIds.size})",
                        color = palette.obsidianInk,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

// ============================================================================
// FULLSCREEN SUB-PAGE 2: 整组防蒙两关闯关（修复完成态误判 + 接入智能算法）
// ============================================================================

@Composable
private fun WholeGroupTwoStagePanel(
    sessionKey: Long,
    unitName: String,
    scopedWords: List<WordItem>,
    distractorCorpus: List<WordItem>,
    confusionMap: Map<String, Set<String>>,
    wordbookId: String,
    repository: WordbookRepository,
    palette: DualTrackPalette,
    playingWordId: String?,
    forceReplayAll: Boolean,
    onSpeak: (WordItem) -> Unit,
    onBack: () -> Unit,
    onWordsUpdated: (List<WordItem>) -> Unit,
    onEnterReadingFinal: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var stage1QueueIds by remember(sessionKey, wordbookId, unitName, forceReplayAll) {
        mutableStateOf(
            if (forceReplayAll) {
                scopedWords.map { it.id }
            } else {
                scopedWords.filter { it.studyStatus != 3 && !it.stage1Done }.map { it.id }
            }
        )
    }
    var stage2QueueIds by remember(sessionKey, wordbookId, unitName, forceReplayAll) {
        mutableStateOf(
            if (forceReplayAll) {
                emptyList()
            } else {
                scopedWords.filter { it.studyStatus != 3 && it.stage1Done && !it.stage2Done }.map { it.id }.shuffled()
            }
        )
    }

    var activeStage by remember(sessionKey, wordbookId, unitName, forceReplayAll) {
        val initS1 = if (forceReplayAll) scopedWords.size else scopedWords.count { it.studyStatus != 3 && !it.stage1Done }
        val initS2 = if (forceReplayAll) 0 else scopedWords.count { it.studyStatus != 3 && it.stage1Done && !it.stage2Done }
        mutableIntStateOf(
            when {
                initS1 > 0 -> 1
                initS2 > 0 -> 2
                else -> 0
            }
        )
    }

    var showInterstitial by remember(sessionKey) { mutableStateOf(false) }
    var currentQ by remember(sessionKey) { mutableStateOf<DualTrackQuestion?>(null) }
    var selectedChoiceIdx by remember(sessionKey) { mutableIntStateOf(-1) }
    var feedbackOk by remember(sessionKey) { mutableStateOf(false) }
    var feedbackText by remember(sessionKey) { mutableStateOf("") }
    var lastWasNoneTrap by remember(sessionKey) { mutableStateOf(false) }

    fun findWordById(id: String): WordItem? =
        scopedWords.firstOrNull { it.id == id } ?: distractorCorpus.firstOrNull { it.id == id }

    fun loadNextQuestion(stage: Int, s1Ids: List<String>, s2Ids: List<String>) {
        selectedChoiceIdx = -1
        feedbackText = ""
        val nextId = if (stage == 1) s1Ids.firstOrNull() else if (stage == 2) s2Ids.firstOrNull() else null
        val target = if (nextId != null) findWordById(nextId) else null
        val q = when {
            target == null -> null
            stage == 1 -> DualTrackQuizEngine.buildStage1Question(
                target = target,
                pool = distractorCorpus,
                lastWasNoneTrap = lastWasNoneTrap,
                confusionHistory = confusionMap
            )
            stage == 2 -> DualTrackQuizEngine.buildStage2Question(
                target = target,
                pool = distractorCorpus,
                confusionHistory = confusionMap
            )
            else -> null
        }
        if (q != null && stage == 1) {
            lastWasNoneTrap = q.isNoneTrap
        }
        currentQ = q
    }

    LaunchedEffect(sessionKey, activeStage, showInterstitial) {
        if (currentQ == null && !showInterstitial && (activeStage == 1 || activeStage == 2)) {
            loadNextQuestion(activeStage, stage1QueueIds, stage2QueueIds)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            CircleBackButton(palette = palette, onClick = onBack)

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                val stageTitle = when (activeStage) {
                    1 -> "第 1 关 · 整组英选汉"
                    2 -> "第 2 关 · 乱序形近词汉选英"
                    else -> "闯关完成 · 已锁定等待次日辨认"
                }
                Text(
                    text = stageTitle,
                    color = palette.inkPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold
                )
                val qRemain = if (activeStage == 1) stage1QueueIds.size else if (activeStage == 2) stage2QueueIds.size else 0
                Text(
                    text = if (qRemain > 0) "$unitName · 剩余 $qRemain 词" else unitName,
                    color = palette.inkMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.size(36.dp))
        }

        val totalScope = scopedWords.size.coerceAtLeast(1)
        val doneStageCount = when (activeStage) {
            1 -> (totalScope - stage1QueueIds.size).coerceAtLeast(0)
            2 -> (totalScope - stage2QueueIds.size).coerceAtLeast(0)
            else -> totalScope
        }
        val progFrac = (doneStageCount.toFloat() / totalScope).coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(palette.surfaceSubtle)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progFrac)
                    .fillMaxHeight()
                    .background(palette.gold)
            )
        }

        when {
            scopedWords.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(22.dp))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "当前范围暂无阅读词条",
                        color = palette.inkSecondary,
                        fontSize = 14.sp
                    )
                }
            }

            showInterstitial -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.goldBorder, RoundedCornerShape(24.dp))
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "第 1 关全清！准备打乱进入第 2 关",
                        color = palette.gold,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "共 ${stage2QueueIds.size} 个单词已彻底打乱顺序。第 2 关由三层梯度形近算法（历史混淆回炉 / 同词族派生 / 近距离形近词）生成 4 选 1 干扰项。",
                        color = palette.inkSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.obsidian)
                            .clickable {
                                showInterstitial = false
                                activeStage = 2
                                loadNextQuestion(2, stage1QueueIds, stage2QueueIds)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "开始乱序第 2 关 →",
                            color = palette.obsidianInk,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            activeStage == 0 || currentQ == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(24.dp))
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "第一天闯关已完成并锁定",
                        color = palette.inkPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "该组阅读单词已进入 24h 时间锁，明日 00:00 后在主页点金色圆球即可开始阅读辨认；连续 3 天全部全对将正式记为已标熟。",
                        color = palette.inkSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.goldSoft)
                                .border(1.dp, palette.goldBorder, RoundedCornerShape(14.dp))
                                .clickable { onEnterReadingFinal() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "查看阅读终检",
                                color = palette.gold,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.obsidian)
                                .clickable { onBack() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "返回词书主页",
                                color = palette.obsidianInk,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            else -> {
                val q = currentQ!!
                val letters = listOf("A", "B", "C", "D", "E")

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(if (palette.isDark) 0.dp else 4.dp, RoundedCornerShape(26.dp), ambientColor = Color(0x0F161618))
                        .clip(RoundedCornerShape(26.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(26.dp))
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.sageSoft)
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "阅读免写轨 R",
                                color = palette.sage,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (activeStage == 1) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(palette.surfaceSubtle)
                                    .clickable { onSpeak(q.target) },
                                contentAlignment = Alignment.Center
                            ) {
                                DualTrackSpeakerIcon(
                                    color = if (playingWordId == q.target.id) palette.gold else palette.inkPrimary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = q.promptText,
                        color = palette.inkPrimary,
                        fontSize = if (activeStage == 1) 29.sp else 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        lineHeight = if (activeStage == 1) 34.sp else 28.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (activeStage == 1) {
                            "同词性锁死 + 形近词借刀干扰 · 动态 25% E 防蒙"
                        } else {
                            "三层梯度形近干扰 · 混淆对自动回炉"
                        },
                        color = palette.inkMuted,
                        fontSize = 11.5.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    q.choices.forEachIndexed { idx, choice ->
                        val answered = selectedChoiceIdx >= 0
                        val bgColor = when {
                            !answered -> palette.surface
                            choice.isCorrect -> palette.sageSoft
                            idx == selectedChoiceIdx -> palette.errSoft
                            else -> palette.surface
                        }
                        val borderColor = when {
                            !answered -> palette.border
                            choice.isCorrect -> palette.sage
                            idx == selectedChoiceIdx -> palette.errFg
                            else -> palette.border
                        }
                        val textColor = when {
                            !answered -> palette.inkPrimary
                            choice.isCorrect -> palette.sage
                            idx == selectedChoiceIdx -> palette.errFg
                            else -> palette.inkSecondary
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(bgColor)
                                .border(if (answered && (choice.isCorrect || idx == selectedChoiceIdx)) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(16.dp))
                                .clickable(enabled = !answered) {
                                    selectedChoiceIdx = idx
                                    val isOk = choice.isCorrect
                                    val guessedEWrong = choice.isNoneOption && !choice.isCorrect
                                    feedbackOk = isOk
                                    val correctMean = DualTrackQuizEngine.formatDisplayMeaning(q.target)
                                    feedbackText = when {
                                        isOk -> "正确！${q.target.word} = $correctMean"
                                        guessedEWrong -> "误选「以上都不对」怀疑盲猜，已记入混淆并放回队尾重测：${q.target.word}（$correctMean）"
                                        else -> "已自动放回队尾重测并记录混淆项：正确答案是 ${q.target.word}（$correctMean）"
                                    }

                                    if (!isOk) {
                                        ReadingMistakeRepository.recordMistake(
                                            context = context,
                                            wordbookId = wordbookId,
                                            wordItem = q.target,
                                            stage = activeStage,
                                            wrongOptionText = choice.text,
                                            isTimeout = false
                                        )
                                    }

                                    val now = System.currentTimeMillis()
                                    if (activeStage == 1) {
                                        stage1QueueIds = if (isOk) {
                                            stage1QueueIds.drop(1)
                                        } else {
                                            stage1QueueIds.drop(1) + q.target.id
                                        }
                                    } else {
                                        stage2QueueIds = if (isOk) {
                                            stage2QueueIds.drop(1)
                                        } else {
                                            stage2QueueIds.drop(1) + q.target.id
                                        }
                                    }

                                    scope.launch {
                                        val updated = repository.updateWordDualTrack(wordbookId, q.target.id) { old ->
                                            if (activeStage == 1) {
                                                if (isOk) {
                                                    old.copy(
                                                        stage1Done = true,
                                                        studyStatus = maxOf(old.studyStatus, 1),
                                                        lastStudiedTime = now
                                                    )
                                                } else {
                                                    old.copy(
                                                        stage1Done = false,
                                                        hadMistake = true,
                                                        studyStatus = maxOf(old.studyStatus, 1),
                                                        lastStudiedTime = now
                                                    )
                                                }
                                            } else {
                                                if (isOk) {
                                                    val nextUnlock = if (old.unlockAt > 0L) old.unlockAt else DualTrackQuizEngine.nextMidnightMillis(now)
                                                    old.copy(
                                                        stage1Done = true,
                                                        stage2Done = true,
                                                        trackType = DualTrackQuizEngine.TRACK_READ,
                                                        unlockAt = nextUnlock,
                                                        studyStatus = maxOf(old.studyStatus, 1),
                                                        lastStudiedTime = now
                                                    )
                                                } else {
                                                    old.copy(
                                                        stage2Done = false,
                                                        hadMistake = true,
                                                        studyStatus = maxOf(old.studyStatus, 1),
                                                        lastStudiedTime = now
                                                    )
                                                }
                                            }
                                        }
                                        if (updated.isNotEmpty()) {
                                            onWordsUpdated(updated)
                                        }
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.surfaceSubtle),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = letters.getOrElse(idx) { "?" },
                                    color = palette.inkSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = choice.text,
                                color = textColor,
                                fontSize = 14.sp,
                                fontWeight = if (answered && choice.isCorrect) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            if (choice.isNoneOption) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(palette.goldSoft)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "防蒙",
                                        color = palette.gold,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                if (selectedChoiceIdx >= 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (feedbackOk) palette.sageSoft else palette.errSoft)
                            .border(1.dp, if (feedbackOk) palette.sageBorder else palette.errBorder, RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = feedbackText,
                            color = if (feedbackOk) palette.sage else palette.errFg,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.obsidian)
                            .clickable {
                                if (activeStage == 1 && stage1QueueIds.isEmpty()) {
                                    val s2 = if (forceReplayAll) {
                                        scopedWords.map { it.id }.shuffled()
                                    } else {
                                        scopedWords.filter { it.studyStatus != 3 && !it.stage2Done }.map { it.id }.shuffled()
                                    }
                                    stage2QueueIds = s2
                                    if (s2.isNotEmpty()) {
                                        showInterstitial = true
                                        currentQ = null
                                    } else {
                                        activeStage = 0
                                        currentQ = null
                                    }
                                } else if (activeStage == 2 && stage2QueueIds.isEmpty()) {
                                    activeStage = 0
                                    currentQ = null
                                } else {
                                    loadNextQuestion(activeStage, stage1QueueIds, stage2QueueIds)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when {
                                activeStage == 1 && stage1QueueIds.isEmpty() -> "第 1 关全清 · 进入第 2 关"
                                activeStage == 2 && stage2QueueIds.isEmpty() -> "完成并锁定本组"
                                else -> "下一个词 →"
                            },
                            color = palette.obsidianInk,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

// ============================================================================
// FULLSCREEN SUB-PAGE 3: 阅读限时终检（接入熟词僻义拆分 + 同词性锁死 + 不连出E）
// ============================================================================

@Composable
private fun ReadingFinalCheckFullscreenPage(
    allPoolWords: List<WordItem>,
    distractorCorpus: List<WordItem>,
    confusionMap: Map<String, Set<String>>,
    wordbookId: String,
    repository: WordbookRepository,
    palette: DualTrackPalette,
    onWordsUpdated: (List<WordItem>) -> Unit,
    onBack: () -> Unit
) {
    var showSettingsCard by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            CircleBackButton(palette = palette, onClick = onBack)

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = "阅读限时终检",
                    color = palette.inkPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Day 2/3 连续两天秒过 → 正式标熟",
                    color = palette.inkMuted,
                    fontSize = 11.sp
                )
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (showSettingsCard) palette.obsidian else palette.surface)
                    .border(1.dp, if (showSettingsCard) palette.obsidian else palette.border, CircleShape)
                    .clickable { showSettingsCard = !showSettingsCard }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "设置",
                    color = if (showSettingsCard) palette.obsidianInk else palette.inkPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        ReadingFinalCheckPanel(
            allPoolWords = allPoolWords,
            distractorCorpus = distractorCorpus,
            wordbookId = wordbookId,
            repository = repository,
            palette = palette,
            onWordsUpdated = onWordsUpdated,
            bottomDockPadding = false,
            externalSettingsVisible = showSettingsCard,
            showInternalSettingsToggle = false,
            confusionMap = confusionMap
        )
    }
}

/**
 * 阅读轨 (R) 连续 2 天可调限时防蒙终检面板 (可在阅读终检页及熟词终检页复用，零紫色)
 */
@Composable
internal fun ReadingFinalCheckPanel(
    allPoolWords: List<WordItem>,
    distractorCorpus: List<WordItem>,
    wordbookId: String,
    repository: WordbookRepository,
    palette: DualTrackPalette,
    onWordsUpdated: (List<WordItem>) -> Unit,
    bottomDockPadding: Boolean,
    externalSettingsVisible: Boolean = true,
    showInternalSettingsToggle: Boolean = true,
    confusionMap: Map<String, Set<String>> = emptyMap()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var timerSeconds by remember { mutableIntStateOf(DualTrackQuizEngine.getTimerSeconds(context)) }
    var useInflection by remember { mutableStateOf(DualTrackQuizEngine.isInflectionEnabled(context)) }
    var downgradeOnFail by remember { mutableStateOf(DualTrackQuizEngine.isDowngradeOnFail(context)) }
    var internalSettingsOpen by remember { mutableStateOf(externalSettingsVisible) }
    val showSettings = if (showInternalSettingsToggle) internalSettingsOpen else externalSettingsVisible

    var sessionActive by remember { mutableStateOf(false) }
    var sessionQueueIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var currentQ by remember { mutableStateOf<DualTrackQuestion?>(null) }
    var selectedIdx by remember { mutableIntStateOf(-1) }
    var timedOut by remember { mutableStateOf(false) }
    var elapsedSecText by remember { mutableStateOf("0.0s") }
    var remainingMs by remember { mutableLongStateOf(timerSeconds * 1000L) }
    var questionStartMs by remember { mutableLongStateOf(0L) }
    var lastOutcomeMsg by remember { mutableStateOf("") }
    var lastOutcomeOk by remember { mutableStateOf(false) }
    var lastWasNoneTrap by remember { mutableStateOf(false) }

    val dueWords = remember(allPoolWords) {
        DualTrackQuizEngine.getDueReadingFinalWords(allPoolWords)
    }
    val frozenWords = remember(allPoolWords) {
        DualTrackQuizEngine.getFrozenReadingFinalWords(allPoolWords)
    }

    fun submitAnswer(choiceIdx: Int) {
        val q = currentQ ?: return
        if (selectedIdx >= 0 || timedOut) return

        val now = System.currentTimeMillis()
        val elapsedMs = (now - questionStartMs).coerceAtLeast(100L)
        elapsedSecText = String.format(Locale.US, "%.1fs", elapsedMs / 1000.0)

        val isTimeout = choiceIdx < 0
        val isCorrect = !isTimeout && q.choices.getOrNull(choiceIdx)?.isCorrect == true

        timedOut = isTimeout
        selectedIdx = if (isTimeout) -2 else choiceIdx
        lastOutcomeOk = isCorrect

        val prevStreak = q.target.finalStreak
        if (isCorrect) {
            val nextStreak = prevStreak + 1
            lastOutcomeMsg = if (nextStreak >= 2) {
                "连续 2 天限时终检通过（用时 $elapsedSecText），「${q.target.word}」已正式标熟！"
            } else {
                "第 1/2 天终检秒过（用时 $elapsedSecText），已锁定至次日 00:00，明天再秒过 1 次即标熟！"
            }
        } else {
            val chosenText = if (isTimeout) "超时未选" else (q.choices.getOrNull(choiceIdx)?.text ?: "误选")
            ReadingMistakeRepository.recordMistake(
                context = context,
                wordbookId = wordbookId,
                wordItem = q.target,
                stage = 3,
                wrongOptionText = chosenText,
                isTimeout = isTimeout
            )
            val shownMean = q.testedMeaningText.ifBlank { DualTrackQuizEngine.formatDisplayMeaning(q.target) }
            val prefix = if (isTimeout) "超时（>${timerSeconds}.0秒）" else "答错了"
            lastOutcomeMsg = if (downgradeOnFail) {
                "$prefix，已转入听写轨：${q.target.word}（$shownMean）"
            } else {
                "$prefix，连胜清零（0/2）：${q.target.word}（$shownMean），次日 00:00 后重检"
            }
        }

        sessionQueueIds = sessionQueueIds.drop(1)

        scope.launch {
            val updated = repository.updateWordDualTrack(wordbookId, q.target.id) { old ->
                if (isCorrect) {
                    val nextStreak = old.finalStreak + 1
                    if (nextStreak >= 2) {
                        old.copy(
                            finalStreak = 2,
                            unlockAt = 0L,
                            studyStatus = 3,
                            isInFinalCheck = false,
                            isInheritedMasteryCheck = false,
                            lastStudiedTime = now
                        )
                    } else {
                        old.copy(
                            finalStreak = nextStreak,
                            unlockAt = DualTrackQuizEngine.nextMidnightMillis(now),
                            studyStatus = maxOf(old.studyStatus, 1),
                            lastStudiedTime = now
                        )
                    }
                } else if (downgradeOnFail) {
                    old.copy(
                        finalStreak = 0,
                        trackType = DualTrackQuizEngine.TRACK_WRITE,
                        unlockAt = 0L,
                        hadMistake = true,
                        studyStatus = maxOf(old.studyStatus, 1),
                        lastStudiedTime = now
                    )
                } else {
                    old.copy(
                        finalStreak = 0,
                        unlockAt = DualTrackQuizEngine.nextMidnightMillis(now),
                        studyStatus = maxOf(old.studyStatus, 1),
                        lastStudiedTime = now
                    )
                }
            }
            if (updated.isNotEmpty()) {
                onWordsUpdated(updated)
            }
        }
    }

    fun loadNextFinalQuestion() {
        val nextId = sessionQueueIds.firstOrNull()
        val item = if (nextId != null) allPoolWords.firstOrNull { it.id == nextId } else null
        if (item == null) {
            sessionActive = false
            currentQ = null
            selectedIdx = -1
            timedOut = false
            return
        }
        val q = DualTrackQuizEngine.buildFinalCheckQuestion(
            target = item,
            pool = distractorCorpus,
            useInflection = useInflection,
            lastWasNoneTrap = lastWasNoneTrap,
            confusionHistory = confusionMap
        )
        lastWasNoneTrap = q.isNoneTrap
        currentQ = q
        selectedIdx = -1
        timedOut = false
        questionStartMs = System.currentTimeMillis()
        remainingMs = timerSeconds * 1000L
        lastOutcomeMsg = ""
    }

    LaunchedEffect(sessionActive, currentQ?.target?.id, timerSeconds) {
        if (!sessionActive || currentQ == null || timerSeconds <= 0) return@LaunchedEffect
        val totalMs = timerSeconds * 1000L
        questionStartMs = System.currentTimeMillis()
        remainingMs = totalMs
        while (selectedIdx == -1 && !timedOut && sessionActive) {
            delay(50L)
            val left = totalMs - (System.currentTimeMillis() - questionStartMs)
            if (left <= 0L) {
                remainingMs = 0L
                submitAnswer(-1)
                break
            } else {
                remainingMs = left
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (showInternalSettingsToggle) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (internalSettingsOpen) palette.obsidian else palette.surface)
                        .border(1.dp, if (internalSettingsOpen) palette.obsidian else palette.border, CircleShape)
                        .clickable { internalSettingsOpen = !internalSettingsOpen }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "设置",
                        color = if (internalSettingsOpen) palette.obsidianInk else palette.inkPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        AnimatedVisibility(visible = showSettings) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(if (palette.isDark) 0.dp else 3.dp, RoundedCornerShape(22.dp), ambientColor = Color(0x0A161618))
                    .clip(RoundedCornerShape(22.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "终检限时档位",
                        color = palette.inkPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf(4, 5, 6, 8, 0).forEach { sec ->
                            val isSel = timerSeconds == sec
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isSel) palette.obsidian else palette.surfaceSubtle)
                                    .clickable {
                                        timerSeconds = sec
                                        DualTrackQuizEngine.setTimerSeconds(context, sec)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (sec == 0) "不限时" else "${sec}s",
                                    color = if (isSel) palette.obsidianInk else palette.inkSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = palette.border, thickness = 1.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "离线词形微变形（-ing / -ed / -s）",
                            color = palette.inkPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "如 accumulate 显示为 accumulating，专治阅读变形盲区",
                            color = palette.inkMuted,
                            fontSize = 11.sp
                        )
                    }
                    WarmGoldToggleSwitch(
                        checked = useInflection,
                        palette = palette,
                        onCheckedChange = {
                            useInflection = it
                            DualTrackQuizEngine.setInflectionEnabled(context, it)
                        }
                    )
                }

                HorizontalDivider(color = palette.border, thickness = 1.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "超时或答错直接降级入听写池",
                            color = palette.inkPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "关闭时仅清零连续天数，次日重新终检",
                            color = palette.inkMuted,
                            fontSize = 11.sp
                        )
                    }
                    WarmGoldToggleSwitch(
                        checked = downgradeOnFail,
                        palette = palette,
                        onCheckedChange = {
                            downgradeOnFail = it
                            DualTrackQuizEngine.setDowngradeOnFail(context, it)
                        }
                    )
                }
            }
        }

        if (!sessionActive || currentQ == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(if (palette.isDark) 0.dp else 4.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x0D161618))
                    .clip(RoundedCornerShape(24.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(24.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "阅读终检待检 (${dueWords.size})",
                            color = palette.inkPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (frozenWords.isNotEmpty()) {
                                "另有 ${frozenWords.size} 词处于 24h 时间锁冷冻期（次日 00:00 解锁）"
                            } else {
                                "过完第 2 关并在次日解锁的阅读词会出现在这里"
                            },
                            color = palette.inkSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                }

                if (dueWords.isEmpty()) {
                    Text(
                        text = if (frozenWords.isNotEmpty()) {
                            "今日到期词已清零！剩余 ${frozenWords.size} 词将在次日 00:00 后自动解锁，届时在主页点金色圆球即可开启 2/2 终检。"
                        } else {
                            "暂无到期的阅读终检词。在主页点击金色圆球完成「整组第1关 + 第2关」后次日即可开启终检。"
                        },
                        color = palette.inkSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.obsidian)
                            .clickable {
                                sessionQueueIds = dueWords.shuffled().map { it.id }
                                sessionActive = true
                                loadNextFinalQuestion()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "开始限时终检 (${dueWords.size} 词 · ${if (timerSeconds == 0) "不限时" else "${timerSeconds}s/词"})",
                            color = palette.obsidianInk,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        } else {
            val q = currentQ!!
            val letters = listOf("A", "B", "C", "D", "E")
            val answered = selectedIdx >= 0 || timedOut
            val urgent = timerSeconds > 0 && remainingMs <= 1500L
            val timerText = when {
                timerSeconds == 0 -> "不限时"
                answered -> if (timedOut) "已超时" else "用时 $elapsedSecText"
                else -> String.format(Locale.US, "%.1fs", remainingMs / 1000.0)
            }
            val barColor by animateColorAsState(
                targetValue = when {
                    timerSeconds == 0 -> palette.gold
                    urgent || timedOut -> palette.errFg
                    else -> palette.sage
                },
                label = "finalTimerColor"
            )
            val barFrac = when {
                timerSeconds == 0 -> 1f
                answered && timedOut -> 0f
                else -> (remainingMs.toFloat() / (timerSeconds * 1000L)).coerceIn(0f, 1f)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(if (palette.isDark) 0.dp else 4.dp, RoundedCornerShape(26.dp), ambientColor = Color(0x0E161618))
                    .clip(RoundedCornerShape(26.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(26.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.goldSoft)
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "连续终检 ${q.target.finalStreak}/2 天",
                                color = palette.gold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (q.isInflected) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(palette.surfaceSubtle)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "变形词",
                                    color = palette.inkSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (q.isRareMeaningTest) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(palette.goldSoft)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "熟词僻义",
                                    color = palette.gold,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Text(
                        text = timerText,
                        color = barColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(palette.surfaceSubtle)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(barFrac)
                            .fillMaxHeight()
                            .background(barColor)
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = q.promptText,
                        color = palette.inkPrimary,
                        fontSize = 29.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (q.isRareMeaningTest) {
                            "多义词拆分考察后半段僻义 · 同词性锁死干扰"
                        } else {
                            "同词性锁死 + 形近词借刀干扰（含防蒙 E 项）"
                        },
                        color = palette.inkMuted,
                        fontSize = 11.5.sp
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    q.choices.forEachIndexed { idx, choice ->
                        val bgColor = when {
                            !answered -> palette.canvas
                            choice.isCorrect -> palette.sageSoft
                            idx == selectedIdx -> palette.errSoft
                            else -> palette.canvas
                        }
                        val bdrColor = when {
                            !answered -> palette.border
                            choice.isCorrect -> palette.sage
                            idx == selectedIdx -> palette.errFg
                            else -> palette.border
                        }
                        val txtColor = when {
                            !answered -> palette.inkPrimary
                            choice.isCorrect -> palette.sage
                            idx == selectedIdx -> palette.errFg
                            else -> palette.inkSecondary
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(15.dp))
                                .background(bgColor)
                                .border(if (answered && (choice.isCorrect || idx == selectedIdx)) 1.5.dp else 1.dp, bdrColor, RoundedCornerShape(15.dp))
                                .clickable(enabled = !answered) { submitAnswer(idx) }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(25.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.surface),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = letters.getOrElse(idx) { "?" },
                                    color = palette.inkSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = choice.text,
                                color = txtColor,
                                fontSize = 13.5.sp,
                                fontWeight = if (answered && choice.isCorrect) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (answered && lastOutcomeMsg.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (lastOutcomeOk) palette.sageSoft else palette.errSoft)
                            .border(1.dp, if (lastOutcomeOk) palette.sageBorder else palette.errBorder, RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = lastOutcomeMsg,
                            color = if (lastOutcomeOk) palette.sage else palette.errFg,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(palette.obsidian)
                            .clickable { loadNextFinalQuestion() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (sessionQueueIds.isEmpty()) "完成本批阅读终检" else "下一词 (${sessionQueueIds.size})",
                            color = palette.obsidianInk,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (bottomDockPadding) {
            Spacer(modifier = Modifier.navigationBarsPadding().height(92.dp))
        } else {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

// ============================================================================
// FULLSCREEN SUB-PAGE 4: 词表与轨道管理（底部留白充足，顶部附带历史混淆错题入口）
// ============================================================================

@Composable
private fun TrackManageFullscreenPage(
    words: List<WordItem>,
    wordbookId: String,
    repository: WordbookRepository,
    palette: DualTrackPalette,
    onOpenReadingErrors: () -> Unit,
    onBack: () -> Unit,
    onWordsUpdated: (List<WordItem>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var filterMode by remember { mutableIntStateOf(0) }
    var isRunningAutoTrack by remember { mutableStateOf(false) }

    val filtered = remember(words, filterMode) {
        when (filterMode) {
            1 -> words.filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ }
            2 -> words.filter { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_WRITE }
            else -> words
        }
    }

    val readTotal = remember(words) {
        words.count { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ }
    }
    val writeTotal = remember(words) {
        words.count { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_WRITE }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            CircleBackButton(palette = palette, onClick = onBack)

            Text(
                text = "词表与轨道管理",
                color = palette.inkPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.surface)
                        .border(1.dp, palette.border, CircleShape)
                        .clickable { onOpenReadingErrors() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "错题记录",
                        color = palette.inkSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.goldSoft)
                        .border(1.dp, palette.goldBorder, CircleShape)
                        .clickable(enabled = !isRunningAutoTrack) {
                            scope.launch {
                                isRunningAutoTrack = true
                                val updated = repository.autoClassifyWordbookTracks(wordbookId, emptySet())
                                if (updated.isNotEmpty()) {
                                    onWordsUpdated(updated)
                                }
                                isRunningAutoTrack = false
                                Toast.makeText(context, "已按词长与派生后缀完成自动分轨", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isRunningAutoTrack) {
                        CircularProgressIndicator(color = palette.gold, strokeWidth = 1.5.dp, modifier = Modifier.size(14.dp))
                    } else {
                        Text(
                            text = "自动分轨",
                            color = palette.gold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TrackManageFilterPill(
                label = "全部 (${words.size})",
                selected = filterMode == 0,
                activeBg = palette.obsidian,
                activeInk = palette.obsidianInk,
                idleInk = palette.inkSecondary,
                palette = palette,
                onClick = { filterMode = 0 }
            )
            TrackManageFilterPill(
                label = "阅读免写 ($readTotal)",
                selected = filterMode == 1,
                activeBg = palette.obsidian,
                activeInk = palette.obsidianInk,
                idleInk = palette.sage,
                palette = palette,
                onClick = { filterMode = 1 }
            )
            TrackManageFilterPill(
                label = "必听写 ($writeTotal)",
                selected = filterMode == 2,
                activeBg = palette.obsidian,
                activeInk = palette.obsidianInk,
                idleInk = palette.errFg,
                palette = palette,
                onClick = { filterMode = 2 }
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }, contentType = { "track_manage_row" }) { w ->
                val isPhrase = w.word.trim().contains(" ")
                val effTrack = DualTrackQuizEngine.effectiveTrack(w)
                val isRead = effTrack == DualTrackQuizEngine.TRACK_READ
                val statusLabel = when {
                    w.studyStatus == 3 -> "已标熟"
                    isRead && w.unlockAt > System.currentTimeMillis() -> "已锁待终检"
                    isRead && w.stage1Done && w.stage2Done -> "终检 ${w.finalStreak}/2"
                    w.stage1Done && !w.stage2Done -> "待第2关"
                    !w.stage1Done -> "待第1关"
                    else -> "进行中"
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = w.word,
                                color = palette.inkPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(palette.surfaceSubtle)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = statusLabel,
                                    color = palette.inkSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = DatabasePosNormalizer.normalizeWordItem(w, false).let { norm ->
                                if (norm.pos.isNotBlank()) "${norm.pos} ${norm.meaning}" else norm.meaning
                            },
                            color = palette.inkSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isRead) palette.sageSoft else palette.errSoft)
                            .clickable(enabled = !isPhrase && w.studyStatus != 3) {
                                val nextTrack = if (isRead) DualTrackQuizEngine.TRACK_WRITE else DualTrackQuizEngine.TRACK_READ
                                scope.launch {
                                    val updated = repository.updateWordDualTrack(wordbookId, w.id) { old ->
                                        val nextUnlock = if (nextTrack == DualTrackQuizEngine.TRACK_READ && old.stage1Done && old.stage2Done && old.unlockAt == 0L) {
                                            DualTrackQuizEngine.nextMidnightMillis()
                                        } else {
                                            old.unlockAt
                                        }
                                        old.copy(trackType = nextTrack, unlockAt = nextUnlock)
                                    }
                                    if (updated.isNotEmpty()) onWordsUpdated(updated)
                                }
                            }
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (isPhrase) "短语 W" else if (isRead) "阅读 R" else "听写 W",
                            color = if (isRead) palette.sage else palette.errFg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// SHARED WARM-GOLD / OBSIDIAN PRIMITIVES (ZERO PURPLE)
// ============================================================================

@Composable
private fun WarmGoldToggleSwitch(
    checked: Boolean,
    palette: DualTrackPalette,
    onCheckedChange: (Boolean) -> Unit
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.gold else palette.switchOff,
        animationSpec = tween(durationMillis = 180),
        label = "warmSwitchTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 23.dp else 3.dp,
        animationSpec = tween(durationMillis = 180),
        label = "warmSwitchThumb"
    )

    Box(
        modifier = Modifier
            .width(46.dp)
            .height(26.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset, y = 3.dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
private fun CircleBackButton(palette: DualTrackPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(palette.surface)
            .border(1.dp, palette.border, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(16.dp)) {
            val p = Path().apply {
                moveTo(size.width * 0.625f, size.height * 0.75f)
                lineTo(size.width * 0.375f, size.height * 0.50f)
                lineTo(size.width * 0.625f, size.height * 0.25f)
            }
            drawPath(p, palette.inkPrimary, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
private fun TrackManageFilterPill(
    label: String,
    selected: Boolean,
    activeBg: Color,
    activeInk: Color,
    idleInk: Color,
    palette: DualTrackPalette,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) activeBg else palette.surface)
            .border(1.dp, if (selected) activeBg else palette.border, CircleShape)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) activeInk else idleInk,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
        )
    }
}

@Composable
private fun TrackSliderVectorIcon(color: Color) {
    Canvas(modifier = Modifier.size(28.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.8.dp.toPx()
        drawLine(color, Offset(w * 0.14f, h * 0.30f), Offset(w * 0.86f, h * 0.30f), sw, StrokeCap.Round)
        drawCircle(color, radius = 2.8.dp.toPx(), center = Offset(w * 0.64f, h * 0.30f))
        drawLine(color, Offset(w * 0.14f, h * 0.70f), Offset(w * 0.86f, h * 0.70f), sw, StrokeCap.Round)
        drawCircle(color, radius = 2.8.dp.toPx(), center = Offset(w * 0.36f, h * 0.70f))
    }
}

@Composable
internal fun DualTrackSpeakerIcon(color: Color) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.75.dp.toPx()
        val body = Path().apply {
            moveTo(w * 0.46f, h * 0.21f)
            lineTo(w * 0.25f, h * 0.375f)
            lineTo(w * 0.085f, h * 0.375f)
            lineTo(w * 0.085f, h * 0.625f)
            lineTo(w * 0.25f, h * 0.625f)
            lineTo(w * 0.46f, h * 0.79f)
            close()
        }
        drawPath(body, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawArc(
            color = color, startAngle = -45f, sweepAngle = 90f, useCenter = false,
            topLeft = Offset(w * 0.46f, h * 0.31f), size = androidx.compose.ui.geometry.Size(w * 0.36f, h * 0.38f),
            style = Stroke(sw, cap = StrokeCap.Round)
        )
    }
}
