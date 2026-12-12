package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuestion
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.model.ChapterInfo
import com.k2fsa.sherpa.onnx.dictation.model.DictationConfig
import com.k2fsa.sherpa.onnx.dictation.model.DisplaySettingsRepository
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val indigo: Color,
    val indigoSoft: Color,
    val indigoBorder: Color,
    val sage: Color,
    val sageSoft: Color,
    val sageBorder: Color,
    val errFg: Color,
    val errSoft: Color,
    val errBorder: Color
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
                surfaceSubtle = Color(0xFF201E1C),
                border = Color(0xFF2B2926),
                inkPrimary = Color(0xFFF5F2EC),
                inkSecondary = Color(0xFF9E988E),
                inkMuted = Color(0xFF6C675F),
                gold = Color(0xFFD29B3E),
                goldInk = Color(0xFF141311),
                goldSoft = Color(0xFF282218),
                goldBorder = Color(0xFF4F3E21),
                indigo = Color(0xFF8C9EFF),
                indigoSoft = Color(0xFF1D2238),
                indigoBorder = Color(0xFF343D66),
                sage = Color(0xFF6BB892),
                sageSoft = Color(0xFF16251D),
                sageBorder = Color(0xFF264736),
                errFg = Color(0xFFE06C5F),
                errSoft = Color(0xFF2A1917),
                errBorder = Color(0xFF4D2824)
            )
        } else {
            DualTrackPalette(
                isDark = false,
                canvas = Color(0xFFF6F3EE),
                surface = Color(0xFFFFFFFF),
                surfaceSubtle = Color(0xFFFBF9F5),
                border = Color(0xFFE7E2D9),
                inkPrimary = Color(0xFF181715),
                inkSecondary = Color(0xFF6E6A63),
                inkMuted = Color(0xFF9C968C),
                gold = Color(0xFFB9832C),
                goldInk = Color(0xFFFFFFFF),
                goldSoft = Color(0xFFF5EDE0),
                goldBorder = Color(0xFFDEC79F),
                indigo = Color(0xFF4338CA),
                indigoSoft = Color(0xFFEEF2FF),
                indigoBorder = Color(0xFFC7D2FE),
                sage = Color(0xFF2D6A4F),
                sageSoft = Color(0xFFE8F3EE),
                sageBorder = Color(0xFFC2E0D2),
                errFg = Color(0xFFC44536),
                errSoft = Color(0xFFFBEEEC),
                errBorder = Color(0xFFF0D1CD)
            )
        }
    }
}

private const val ALL_CHAPTERS_ID = "__ALL_UNITS__"

@Composable
fun DualTrackStudyScreen(
    repository: WordbookRepository,
    onOpenWordbookDetail: (Wordbook) -> Unit,
    onStartDictationSession: (DictationConfig, List<WordItem>, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = rememberDualTrackPalette()

    val currentWordbook by repository.currentWordbookFlow.collectAsState()
    var allWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    var selectedUnitId by remember(currentWordbook?.id) { mutableStateOf<String?>(null) }
    var selectedMode by remember { mutableIntStateOf(0) } // 0 = ①整组前2关, 1 = ②阅读限时终检, 2 = ③听写 & 看板

    var playingWordId by remember { mutableStateOf<String?>(null) }
    var playJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            playJob?.cancel()
            SherpaTtsEngineManager.stopPlayback()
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

    val mergedChapters = remember(currentWordbook?.chapters, allWords) {
        val safeChapters = currentWordbook?.chapters.orEmpty()
        val result = mutableListOf<ChapterInfo>()
        val seenIds = mutableSetOf<String>()
        val seenNames = mutableSetOf<String>()
        val byId = allWords.groupBy { it.chapterId }
        val byName = allWords.groupBy { it.chapterName.trim() }

        for (ch in safeChapters) {
            val cid = ch.id.ifBlank { UUID.randomUUID().toString() }
            val cname = ch.name.ifBlank { "默认章节" }
            if (seenIds.add(cid)) {
                seenNames.add(cname.trim())
                val list = byId[cid].takeUnless { it.isNullOrEmpty() } ?: byName[cname.trim()].orEmpty()
                result.add(ch.copy(id = cid, name = cname, wordCount = if (list.isNotEmpty()) list.size else ch.wordCount))
            }
        }
        for (w in allWords) {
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

    LaunchedEffect(mergedChapters, allWords) {
        if (selectedUnitId == null && mergedChapters.isNotEmpty()) {
            val firstUnfinished = mergedChapters.firstOrNull { ch ->
                allWords.any { w ->
                    (w.chapterId == ch.id || w.chapterName.trim() == ch.name.trim()) &&
                        w.studyStatus != 3 && (!w.stage1Done || !w.stage2Done)
                }
            }
            selectedUnitId = (firstUnfinished ?: mergedChapters.first()).id
        } else if (selectedUnitId != null && selectedUnitId != ALL_CHAPTERS_ID &&
            mergedChapters.none { it.id == selectedUnitId }
        ) {
            selectedUnitId = mergedChapters.firstOrNull()?.id ?: ALL_CHAPTERS_ID
        }
    }

    val activeChapter = remember(selectedUnitId, mergedChapters) {
        mergedChapters.firstOrNull { it.id == selectedUnitId }
    }

    val scopedWords = remember(allWords, selectedUnitId, activeChapter) {
        if (selectedUnitId == null || selectedUnitId == ALL_CHAPTERS_ID) {
            allWords
        } else {
            val targetName = activeChapter?.name?.trim().orEmpty()
            allWords.filter {
                it.chapterId == selectedUnitId || (targetName.isNotEmpty() && it.chapterName.trim() == targetName)
            }
        }
    }

    val learnPendingCount = remember(scopedWords) {
        scopedWords.count { it.studyStatus != 3 && (!it.stage1Done || !it.stage2Done) }
    }
    val dueReadingWords = remember(scopedWords) {
        DualTrackQuizEngine.getDueReadingFinalWords(scopedWords)
    }
    val frozenReadingWords = remember(scopedWords) {
        DualTrackQuizEngine.getFrozenReadingFinalWords(scopedWords)
    }
    val pendingWriteWords = remember(scopedWords) {
        DualTrackQuizEngine.getPendingWriteWords(scopedWords)
    }
    val masteredCount = remember(scopedWords) {
        scopedWords.count { it.studyStatus == 3 }
    }

    fun speakWord(item: WordItem) {
        playingWordId = item.id
        playJob?.cancel()
        playJob = scope.launch(Dispatchers.IO) {
            try {
                val txt = item.word.trim()
                if (txt.contains(" ")) {
                    SherpaTtsEngineManager.synthesizeAndPlayBlocking(txt)
                } else {
                    SherpaTtsEngineManager.speakWithFallback(context, txt)
                }
            } catch (_: Exception) {
            } finally {
                withContext(Dispatchers.Main) {
                    if (playingWordId == item.id) playingWordId = null
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .padding(horizontal = 16.dp)
    ) {
        // 1. 顶部栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "词书",
                    color = palette.inkPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                currentWordbook?.let { wb ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = wb.title,
                            color = palette.inkSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (currentWordbook != null) {
                    Box(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.goldSoft)
                            .border(1.dp, palette.goldBorder, RoundedCornerShape(999.dp))
                            .clickable {
                                val wb = currentWordbook ?: return@clickable
                                val targetChapters = if (selectedUnitId != null && selectedUnitId != ALL_CHAPTERS_ID) {
                                    setOf(selectedUnitId!!)
                                } else emptySet()
                                scope.launch {
                                    val updated = repository.autoClassifyWordbookTracks(wb.id, targetChapters)
                                    allWords = updated
                                    val rCount = updated.count { DualTrackQuizEngine.effectiveTrack(it) == DualTrackQuizEngine.TRACK_READ }
                                    val wCount = updated.size - rCount
                                    Toast.makeText(
                                        context,
                                        "离线分轨完成：阅读轨 R $rCount 词 · 听写轨 W $wCount 词",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "自动分轨",
                            color = palette.gold,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(999.dp))
                            .clickable { onOpenWordbookDetail(currentWordbook!!) }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "词单 ›",
                            color = palette.inkPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        if (currentWordbook == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "请先在【仪表盘】导入或选择一本在学词书",
                    color = palette.inkSecondary,
                    fontSize = 14.sp
                )
            }
        } else if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = palette.gold, strokeWidth = 2.dp)
            }
        } else {
            // 2. 单元筛选横向胶囊
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                mergedChapters.forEach { ch ->
                    val isSel = selectedUnitId == ch.id
                    UnitFilterChip(
                        label = "${ch.name} (${ch.wordCount})",
                        isSelected = isSel,
                        palette = palette,
                        onClick = { selectedUnitId = ch.id }
                    )
                }
                UnitFilterChip(
                    label = "全部 (${allWords.size})",
                    isSelected = selectedUnitId == ALL_CHAPTERS_ID,
                    palette = palette,
                    onClick = { selectedUnitId = ALL_CHAPTERS_ID }
                )
            }

            // 3. 三模式切换条 (① 整组前2关 | ② 阅读限时终检 | ③ 听写 & 看板)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ModeSegmentCard(
                    title = "① 整组前2关",
                    sub = "$learnPendingCount 词待学",
                    accentColor = palette.gold,
                    isSelected = selectedMode == 0,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedMode = 0 }
                )
                val finalSub = when {
                    dueReadingWords.isNotEmpty() -> "${dueReadingWords.size} 词可检"
                    frozenReadingWords.isNotEmpty() -> "${frozenReadingWords.size} 词冷冻"
                    else -> "0 词可检"
                }
                ModeSegmentCard(
                    title = "② 阅读终检",
                    sub = finalSub,
                    accentColor = palette.indigo,
                    isSelected = selectedMode == 1,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedMode = 1 }
                )
                ModeSegmentCard(
                    title = "③ 听写&看板",
                    sub = "$masteredCount/${scopedWords.size} 标熟",
                    accentColor = palette.sage,
                    isSelected = selectedMode == 2,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedMode = 2 }
                )
            }

            // 4. 内容区
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val wbId = currentWordbook!!.id
                val scopeTitle = activeChapter?.name ?: currentWordbook!!.title
                when (selectedMode) {
                    0 -> WholeGroupTwoStagePanel(
                        wordbookId = wbId,
                        scopeKey = "$wbId|${selectedUnitId ?: ALL_CHAPTERS_ID}",
                        scopedWords = scopedWords,
                        allBookWords = allWords,
                        dueCount = dueReadingWords.size,
                        frozenCount = frozenReadingWords.size,
                        pendingWriteCount = pendingWriteWords.size,
                        playingWordId = playingWordId,
                        repository = repository,
                        palette = palette,
                        onSpeak = ::speakWord,
                        onWordsUpdated = { allWords = it },
                        onGoToReadingFinal = { selectedMode = 1 },
                        onGoToBoard = { selectedMode = 2 }
                    )

                    1 -> ReadingFinalCheckPanel(
                        allPoolWords = scopedWords,
                        distractorCorpus = allWords,
                        wordbookId = wbId,
                        repository = repository,
                        palette = palette,
                        onWordsUpdated = { allWords = it },
                        bottomDockPadding = true
                    )

                    else -> DictationAndTrackBoardPanel(
                        wordbookId = wbId,
                        scopeTitle = scopeTitle,
                        scopedWords = scopedWords,
                        pendingWriteWords = pendingWriteWords,
                        repository = repository,
                        palette = palette,
                        onWordsUpdated = { allWords = it },
                        onStartDictation = { words ->
                            val cfg = DisplaySettingsRepository.getDictationConfig(context).copy(mode = 0)
                            onStartDictationSession(cfg, words, "$scopeTitle · 听写轨")
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun WholeGroupTwoStagePanel(
    wordbookId: String,
    scopeKey: String,
    scopedWords: List<WordItem>,
    allBookWords: List<WordItem>,
    dueCount: Int,
    frozenCount: Int,
    pendingWriteCount: Int,
    playingWordId: String?,
    repository: WordbookRepository,
    palette: DualTrackPalette,
    onSpeak: (WordItem) -> Unit,
    onWordsUpdated: (List<WordItem>) -> Unit,
    onGoToReadingFinal: () -> Unit,
    onGoToBoard: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val distractorPool = remember(scopedWords, allBookWords) {
        if (scopedWords.size >= 5) scopedWords else allBookWords
    }

    var activeStage by remember(scopeKey) { mutableIntStateOf(1) }
    var queueIds by remember(scopeKey) { mutableStateOf<List<String>>(emptyList()) }
    var stageTotal by remember(scopeKey) { mutableIntStateOf(0) }
    var showStage2Interstitial by remember(scopeKey) { mutableStateOf(false) }
    var currentQuestion by remember(scopeKey) { mutableStateOf<DualTrackQuestion?>(null) }
    var selectedChoiceIdx by remember(scopeKey) { mutableIntStateOf(-1) }
    var lastWasCorrect by remember(scopeKey) { mutableStateOf(false) }

    fun rebuildQueueAndLoad(wordsSnapshot: List<WordItem>, allowInterstitial: Boolean) {
        val stage1Pending = wordsSnapshot.filter { it.studyStatus != 3 && !it.stage1Done }
        val stage2Pending = wordsSnapshot.filter { it.studyStatus != 3 && it.stage1Done && !it.stage2Done }
        val totalActive = wordsSnapshot.count { it.studyStatus != 3 }.coerceAtLeast(1)

        selectedChoiceIdx = -1
        if (stage1Pending.isNotEmpty()) {
            activeStage = 1
            stageTotal = totalActive
            queueIds = stage1Pending.map { it.id }
            showStage2Interstitial = false
            currentQuestion = DualTrackQuizEngine.buildStage1Question(stage1Pending.first(), distractorPool)
        } else if (stage2Pending.isNotEmpty()) {
            activeStage = 2
            stageTotal = totalActive
            val shuffled = stage2Pending.map { it.id }.shuffled()
            queueIds = shuffled
            if (allowInterstitial) {
                showStage2Interstitial = true
                currentQuestion = null
            } else {
                showStage2Interstitial = false
                val firstItem = wordsSnapshot.first { it.id == shuffled.first() }
                currentQuestion = DualTrackQuizEngine.buildStage2Question(firstItem, distractorPool)
            }
        } else {
            queueIds = emptyList()
            showStage2Interstitial = false
            currentQuestion = null
        }
    }

    LaunchedEffect(scopeKey) {
        rebuildQueueAndLoad(scopedWords, allowInterstitial = false)
    }

    fun advanceToNextQuestion() {
        val latestScoped = scopedWords
        if (queueIds.isEmpty()) {
            rebuildQueueAndLoad(latestScoped, allowInterstitial = true)
            return
        }
        val nextId = queueIds.first()
        val nextWord = latestScoped.firstOrNull { it.id == nextId }
        if (nextWord == null) {
            rebuildQueueAndLoad(latestScoped, allowInterstitial = false)
            return
        }
        selectedChoiceIdx = -1
        currentQuestion = if (activeStage == 1) {
            DualTrackQuizEngine.buildStage1Question(nextWord, distractorPool)
        } else {
            DualTrackQuizEngine.buildStage2Question(nextWord, distractorPool)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (showStage2Interstitial) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(20.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "01 → 02",
                    fontFamily = FontFamily.Monospace,
                    color = palette.gold,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "本组第 1 关已全部过完！",
                    color = palette.inkPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "现在彻底打乱本组顺序，进入第 2 关「看中文选离线形近英文」，防止靠顺序蒙答案。",
                    color = palette.inkSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        showStage2Interstitial = false
                        advanceToNextQuestion()
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.gold, contentColor = palette.goldInk),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Text("打乱顺序，开始第 2 关 →", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        } else if (currentQuestion == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(20.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "100%",
                    fontFamily = FontFamily.Monospace,
                    color = palette.sage,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "本组前两关已经全部过关！",
                    color = palette.inkPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                val summaryDesc = buildString {
                    if (dueCount > 0) append("今日已有 $dueCount 个阅读词解锁限时终检；")
                    if (frozenCount > 0) append("另有 $frozenCount 个阅读词已冷冻至次日解锁；")
                    if (pendingWriteCount > 0) append("$pendingWriteCount 个听写轨单词已进入听写待测队列。")
                    if (isEmpty()) append("当前单元所有词条均已标熟或完成分流。")
                }
                Text(
                    text = summaryDesc,
                    color = palette.inkSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.indigoSoft)
                            .border(1.dp, palette.indigoBorder, RoundedCornerShape(999.dp))
                            .clickable { onGoToReadingFinal() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("去②阅读终检", color = palette.indigo, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.surfaceSubtle)
                            .border(1.dp, palette.border, RoundedCornerShape(999.dp))
                            .clickable { onGoToBoard() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("去③听写&看板", color = palette.inkPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else {
            val q = currentQuestion!!
            val target = q.target
            val isAnswered = selectedChoiceIdx >= 0
            val trackLabel = if (DualTrackQuizEngine.effectiveTrack(target) == DualTrackQuizEngine.TRACK_READ) {
                "阅读词 R"
            } else {
                "听写词 W"
            }
            val currentIdx = (stageTotal - queueIds.size + 1).coerceIn(1, stageTotal.coerceAtLeast(1))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.goldSoft)
                                .border(1.dp, palette.goldBorder, RoundedCornerShape(999.dp))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "第${q.stage}关 · $currentIdx/$stageTotal",
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                color = palette.gold,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (trackLabel.startsWith("阅读")) palette.indigoSoft else palette.errSoft
                                )
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = trackLabel,
                                color = if (trackLabel.startsWith("阅读")) palette.indigo else palette.errFg,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (playingWordId == target.id) palette.goldSoft else palette.canvas)
                            .border(
                                1.dp,
                                if (playingWordId == target.id) palette.gold else palette.border,
                                CircleShape
                            )
                            .clickable { onSpeak(target) },
                        contentAlignment = Alignment.Center
                    ) {
                        DualTrackSpeakerIcon(color = if (playingWordId == target.id) palette.gold else palette.inkSecondary)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (q.stage == 1) {
                            "第 1 关（整组刷完再乱序进第 2 关）：看英文选中文"
                        } else {
                            "第 2 关（整组已打乱）：看中文选形近英文"
                        },
                        color = palette.inkMuted,
                        fontSize = 11.5.sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = q.promptText,
                        color = palette.inkPrimary,
                        fontSize = if (q.stage == 1) 26.sp else 19.sp,
                        lineHeight = if (q.stage == 1) 32.sp else 26.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }

                val letters = listOf("A", "B", "C", "D", "E")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    q.choices.forEachIndexed { idx, choice ->
                        val isPicked = selectedChoiceIdx == idx
                        val bgColor = when {
                            !isAnswered -> palette.canvas
                            choice.isCorrect -> palette.sageSoft
                            isPicked -> palette.errSoft
                            else -> palette.canvas
                        }
                        val bdColor = when {
                            !isAnswered -> palette.border
                            choice.isCorrect -> palette.sageBorder
                            isPicked -> palette.errBorder
                            else -> palette.border
                        }
                        val txtColor = when {
                            !isAnswered -> palette.inkPrimary
                            choice.isCorrect -> palette.sage
                            isPicked -> palette.errFg
                            else -> palette.inkMuted
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(bgColor)
                                .border(1.dp, bdColor, RoundedCornerShape(12.dp))
                                .clickable(enabled = !isAnswered) {
                                    selectedChoiceIdx = idx
                                    lastWasCorrect = choice.isCorrect
                                    val rest = queueIds.drop(1)
                                    queueIds = if (choice.isCorrect) rest else rest + target.id

                                    scope.launch {
                                        val updatedAll = repository.updateWordDualTrack(wordbookId, target.id) { old ->
                                            if (choice.isCorrect) {
                                                if (q.stage == 1) {
                                                    old.copy(
                                                        stage1Done = true,
                                                        studyStatus = maxOf(old.studyStatus, 1),
                                                        lastStudiedTime = System.currentTimeMillis()
                                                    )
                                                } else {
                                                    val effTrack = DualTrackQuizEngine.effectiveTrack(old)
                                                    val nextUnlock = if (effTrack == DualTrackQuizEngine.TRACK_READ && !old.hadMistake) {
                                                        DualTrackQuizEngine.nextMidnightMillis()
                                                    } else {
                                                        0L
                                                    }
                                                    old.copy(
                                                        stage2Done = true,
                                                        studyStatus = maxOf(old.studyStatus, 1),
                                                        unlockAt = nextUnlock,
                                                        lastStudiedTime = System.currentTimeMillis()
                                                    )
                                                }
                                            } else {
                                                old.copy(
                                                    hadMistake = true,
                                                    trackType = DualTrackQuizEngine.TRACK_WRITE,
                                                    studyStatus = maxOf(old.studyStatus, 1),
                                                    lastStudiedTime = System.currentTimeMillis()
                                                )
                                            }
                                        }
                                        if (updatedAll.isNotEmpty()) {
                                            onWordsUpdated(updatedAll)
                                        }
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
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
                                        .size(24.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(palette.surface)
                                        .border(1.dp, palette.border, RoundedCornerShape(7.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = letters.getOrElse(idx) { "?" },
                                        fontFamily = FontFamily.Monospace,
                                        color = txtColor,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = choice.text,
                                    color = txtColor,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isAnswered && choice.isCorrect) FontWeight.Bold else FontWeight.Medium
                                )
                            }

                            if (choice.isNoneOption) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(palette.goldSoft)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "防蒙选项",
                                        color = palette.gold,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                if (isAnswered) {
                    val meaningText = DualTrackQuizEngine.formatDisplayMeaning(target)
                    val fbMsg = if (lastWasCorrect) {
                        if (q.stage == 1) {
                            "正确：${target.word} — $meaningText"
                        } else if (DualTrackQuizEngine.effectiveTrack(target) == DualTrackQuizEngine.TRACK_READ && !target.hadMistake) {
                            "第 2 关通过：已冷冻 24h，次日解锁阅读限时终检 (1/2)"
                        } else {
                            "第 2 关通过：已送入听写待测队列"
                        }
                    } else {
                        "答错（已放回本关队尾，并升级为必听写轨）：${target.word} — $meaningText"
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (lastWasCorrect) palette.sageSoft else palette.errSoft)
                            .border(
                                1.dp,
                                if (lastWasCorrect) palette.sageBorder else palette.errBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Text(
                            text = fbMsg,
                            color = if (lastWasCorrect) palette.sage else palette.errFg,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Button(
                        onClick = { advanceToNextQuestion() },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.inkPrimary,
                            contentColor = palette.canvas
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Text(
                            text = if (queueIds.isEmpty()) "完成本组第 ${q.stage} 关 →" else "下一个词 →",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.navigationBarsPadding().height(92.dp))
    }
}

/**
 * 阅读轨 (R) 连续 2 天可调限时防蒙终检面板 (可在 ② 阅读终检 与 熟词终检页 复用)
 */
@Composable
internal fun ReadingFinalCheckPanel(
    allPoolWords: List<WordItem>,
    distractorCorpus: List<WordItem>,
    wordbookId: String,
    repository: WordbookRepository,
    palette: DualTrackPalette,
    onWordsUpdated: (List<WordItem>) -> Unit,
    bottomDockPadding: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var timerSeconds by remember { mutableIntStateOf(DualTrackQuizEngine.getTimerSeconds(context)) }
    var useInflection by remember { mutableStateOf(DualTrackQuizEngine.isInflectionEnabled(context)) }
    var downgradeOnFail by remember { mutableStateOf(DualTrackQuizEngine.isDowngradeOnFail(context)) }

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
            val correctMean = DualTrackQuizEngine.formatDisplayMeaning(q.target)
            val prefix = if (isTimeout) "超时（>${timerSeconds}.0秒）" else "答错了"
            lastOutcomeMsg = if (downgradeOnFail) {
                "$prefix，连胜清零并已转入听写轨：${q.target.word}（$correctMean）"
            } else {
                "$prefix，连续终检进度已清零（0/2）：${q.target.word}（$correctMean），次日 00:00 后重检"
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
            return
        }
        val pool = if (distractorCorpus.size >= 5) distractorCorpus else allPoolWords
        selectedIdx = -1
        timedOut = false
        lastOutcomeMsg = ""
        questionStartMs = System.currentTimeMillis()
        remainingMs = timerSeconds * 1000L
        currentQ = DualTrackQuizEngine.buildFinalCheckQuestion(item, pool, useInflection)
    }

    LaunchedEffect(sessionActive, currentQ, selectedIdx, timedOut, timerSeconds) {
        if (!sessionActive || currentQ == null || selectedIdx >= 0 || timedOut || timerSeconds == 0) {
            return@LaunchedEffect
        }
        val limitMs = timerSeconds * 1000L
        while (true) {
            val elapsed = System.currentTimeMillis() - questionStartMs
            val left = (limitMs - elapsed).coerceAtLeast(0L)
            remainingMs = left
            if (left <= 0L) {
                submitAnswer(-1)
                break
            }
            delay(33L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 设置与限时档位卡片
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "限时档位",
                    color = palette.inkSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf(4, 5, 6, 8, 0).forEach { sec ->
                        val active = timerSeconds == sec
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) palette.indigo else palette.canvas)
                                .border(
                                    1.dp,
                                    if (active) palette.indigo else palette.border,
                                    RoundedCornerShape(7.dp)
                                )
                                .clickable(enabled = !sessionActive) {
                                    timerSeconds = sec
                                    remainingMs = sec * 1000L
                                    DualTrackQuizEngine.setTimerSeconds(context, sec)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (sec == 0) "不限时" else "${sec}s",
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                color = if (active) Color.White else palette.inkSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = palette.border)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "离线词形微变形 (-ing / -ed / -s)",
                    color = palette.inkPrimary,
                    fontSize = 12.5.sp,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = useInflection,
                    onCheckedChange = {
                        useInflection = it
                        DualTrackQuizEngine.setInflectionEnabled(context, it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.indigo,
                        uncheckedThumbColor = palette.inkMuted,
                        uncheckedTrackColor = palette.canvas
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "失败直接降级入听写池（否则次日重检）",
                    color = palette.inkSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = downgradeOnFail,
                    onCheckedChange = {
                        downgradeOnFail = it
                        DualTrackQuizEngine.setDowngradeOnFail(context, it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.gold,
                        uncheckedThumbColor = palette.inkMuted,
                        uncheckedTrackColor = palette.canvas
                    )
                )
            }
        }

        if (sessionActive && currentQ != null) {
            val q = currentQ!!
            val isDone = selectedIdx >= 0 || timedOut
            val limitMs = (timerSeconds * 1000L).coerceAtLeast(1L)
            val fraction = if (timerSeconds == 0) 1f else (remainingMs.toFloat() / limitMs.toFloat()).coerceIn(0f, 1f)
            val barColor = when {
                timerSeconds == 0 -> palette.indigo
                fraction <= 0.25f -> palette.errFg
                fraction <= 0.50f -> palette.gold
                else -> palette.sage
            }
            val timerLabel = if (timerSeconds == 0) {
                "不限时"
            } else {
                String.format(Locale.US, "%.1fs", remainingMs / 1000.0)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.indigoSoft)
                                .border(1.dp, palette.indigoBorder, RoundedCornerShape(999.dp))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "终检第 ${(q.target.finalStreak + 1).coerceAtMost(2)}/2 天",
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                color = palette.indigo,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (q.isInflected) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(palette.goldSoft)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "离线变形词",
                                    color = palette.gold,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Text(
                        text = timerLabel,
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum"
                        ),
                        color = barColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // 倒计时进度条
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.canvas)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fraction)
                            .clip(RoundedCornerShape(999.dp))
                            .background(barColor)
                    )
                }

                Text(
                    text = q.promptText,
                    color = palette.inkPrimary,
                    fontSize = 27.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )

                val letters = listOf("A", "B", "C", "D", "E")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    q.choices.forEachIndexed { idx, choice ->
                        val isPicked = selectedIdx == idx
                        val bg = when {
                            !isDone -> palette.canvas
                            choice.isCorrect -> palette.sageSoft
                            isPicked -> palette.errSoft
                            else -> palette.canvas
                        }
                        val bd = when {
                            !isDone -> palette.border
                            choice.isCorrect -> palette.sageBorder
                            isPicked -> palette.errBorder
                            else -> palette.border
                        }
                        val tc = when {
                            !isDone -> palette.inkPrimary
                            choice.isCorrect -> palette.sage
                            isPicked -> palette.errFg
                            else -> palette.inkMuted
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(bg)
                                .border(1.dp, bd, RoundedCornerShape(12.dp))
                                .clickable(enabled = !isDone) { submitAnswer(idx) }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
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
                                        .size(24.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(palette.surface)
                                        .border(1.dp, palette.border, RoundedCornerShape(7.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = letters.getOrElse(idx) { "?" },
                                        fontFamily = FontFamily.Monospace,
                                        color = tc,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = choice.text,
                                    color = tc,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isDone && choice.isCorrect) FontWeight.Bold else FontWeight.Medium
                                )
                            }

                            if (choice.isNoneOption) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(palette.goldSoft)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "防蒙选项",
                                        color = palette.gold,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                if (isDone) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (lastOutcomeOk) palette.sageSoft else palette.errSoft)
                            .border(
                                1.dp,
                                if (lastOutcomeOk) palette.sageBorder else palette.errBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Text(
                            text = lastOutcomeMsg,
                            color = if (lastOutcomeOk) palette.sage else palette.errFg,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Button(
                        onClick = { loadNextFinalQuestion() },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.inkPrimary,
                            contentColor = palette.canvas
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Text(
                            text = if (sessionQueueIds.isEmpty()) "完成今日终检 →" else "下一题 →",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else if (dueWords.isNotEmpty()) {
            // Ready card
            val secLabel = if (timerSeconds == 0) "不限时" else "${timerSeconds}.0 秒"
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(20.dp))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${dueWords.size}",
                    fontFamily = FontFamily.Monospace,
                    color = palette.indigo,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "今日已解锁 ${dueWords.size} 个阅读词终检",
                    color = palette.inkPrimary,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "当前每题 $secLabel 倒计时（含「以上都不对」防蒙选项）。连续 2 天在时限内选对即可正式标熟，超时或答错清零重检。",
                    color = palette.inkSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = {
                        sessionQueueIds = dueWords.map { it.id }.shuffled()
                        sessionActive = true
                        loadNextFinalQuestion()
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.indigo,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text(
                        text = "开始阅读限时终检 →",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        } else {
            // Locked / Empty card
            val sdf = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
            val earliestUnlock = frozenWords.minOfOrNull { it.unlockAt } ?: 0L
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(20.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (frozenWords.isNotEmpty()) "${frozenWords.size}" else "00",
                    fontFamily = FontFamily.Monospace,
                    color = palette.gold,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Light
                )
                Text(
                    text = if (frozenWords.isNotEmpty()) {
                        "有 ${frozenWords.size} 个阅读词正在 24h 冷冻中"
                    } else {
                        "今日暂无可终检的阅读词"
                    },
                    color = palette.inkPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (frozenWords.isNotEmpty() && earliestUnlock > 0L) {
                        "最早将于 ${sdf.format(Date(earliestUnlock))} 解锁下一轮阅读限时终检。"
                    } else {
                        "请先在「① 整组前2关」完成阅读词（R）的学习，通过第 2 关后次日解锁终检。"
                    },
                    color = palette.inkSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (bottomDockPadding) {
            Spacer(modifier = Modifier.navigationBarsPadding().height(92.dp))
        } else {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun DictationAndTrackBoardPanel(
    wordbookId: String,
    scopeTitle: String,
    scopedWords: List<WordItem>,
    pendingWriteWords: List<WordItem>,
    repository: WordbookRepository,
    palette: DualTrackPalette,
    onWordsUpdated: (List<WordItem>) -> Unit,
    onStartDictation: (List<WordItem>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val nowMs = System.currentTimeMillis()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. 必听写轨道 W 待测队列卡
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "必听写轨道 (W 轨)",
                        color = palette.inkPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.errSoft)
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${pendingWriteWords.size} 词待听写",
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            color = palette.errFg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Text(
                    text = "短词、短语以及前两关答错词进入此处，复用原生手写听写与拍照 AI 批改闭环。",
                    color = palette.inkSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Button(
                    onClick = { onStartDictation(pendingWriteWords) },
                    enabled = pendingWriteWords.isNotEmpty(),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.gold,
                        contentColor = palette.goldInk,
                        disabledContainerColor = palette.gold.copy(alpha = 0.35f),
                        disabledContentColor = palette.goldInk.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Text(
                        text = if (pendingWriteWords.isNotEmpty()) {
                            "开始听写 (${pendingWriteWords.size} 词) →"
                        } else {
                            "暂无 W 轨待听写单词"
                        },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 2. 单元单词实时状态看板标题
        item {
            Text(
                text = "$scopeTitle · 实时双轨状态看板 (点右侧按钮可切换 R/W)",
                color = palette.inkSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
            )
        }

        // 3. 逐词看板行
        items(scopedWords, key = { it.id }) { item ->
            val track = DualTrackQuizEngine.effectiveTrack(item)
            val isPhrase = item.word.trim().contains(" ")
            val isMastered = item.studyStatus == 3

            val statusLabel: String
            val statusBg: Color
            val statusFg: Color
            when {
                isMastered -> {
                    statusLabel = "已标熟"
                    statusBg = palette.sageSoft
                    statusFg = palette.sage
                }
                !item.stage1Done || !item.stage2Done -> {
                    statusLabel = if (item.stage1Done) "待过第2关" else "待过前2关"
                    statusBg = palette.surfaceSubtle
                    statusFg = palette.inkSecondary
                }
                track == DualTrackQuizEngine.TRACK_WRITE -> {
                    statusLabel = "待听写"
                    statusBg = palette.errSoft
                    statusFg = palette.errFg
                }
                item.unlockAt > 0L && item.unlockAt <= nowMs -> {
                    statusLabel = "今日可终检 (${item.finalStreak}/2)"
                    statusBg = palette.indigoSoft
                    statusFg = palette.indigo
                }
                else -> {
                    statusLabel = "冷冻至次日 (${item.finalStreak}/2)"
                    statusBg = palette.goldSoft
                    statusFg = palette.gold
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.word,
                            color = palette.inkPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(statusBg)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = statusLabel,
                                color = statusFg,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        if (track == DualTrackQuizEngine.TRACK_READ && !isMastered) {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (item.finalStreak >= 1) palette.sage else palette.border)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (item.finalStreak >= 2) palette.sage else palette.border)
                                )
                            }
                        }
                    }

                    Text(
                        text = DualTrackQuizEngine.formatDisplayMeaning(item),
                        color = palette.inkSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (track == DualTrackQuizEngine.TRACK_READ) palette.indigoSoft else palette.errSoft
                        )
                        .border(
                            1.dp,
                            if (track == DualTrackQuizEngine.TRACK_READ) palette.indigoBorder else palette.errBorder,
                            RoundedCornerShape(999.dp)
                        )
                        .clickable(enabled = !isPhrase && !isMastered) {
                            val nextTrack = if (track == DualTrackQuizEngine.TRACK_READ) {
                                DualTrackQuizEngine.TRACK_WRITE
                            } else {
                                DualTrackQuizEngine.TRACK_READ
                            }
                            scope.launch {
                                val updated = repository.updateWordDualTrack(wordbookId, item.id) { old ->
                                    val nextUnlock = if (nextTrack == DualTrackQuizEngine.TRACK_READ &&
                                        old.stage1Done && old.stage2Done && old.unlockAt == 0L
                                    ) {
                                        System.currentTimeMillis()
                                    } else {
                                        old.unlockAt
                                    }
                                    old.copy(trackType = nextTrack, unlockAt = nextUnlock)
                                }
                                if (updated.isNotEmpty()) {
                                    onWordsUpdated(updated)
                                    Toast.makeText(
                                        context,
                                        "已切换「${item.word}」为${if (nextTrack == DualTrackQuizEngine.TRACK_READ) "阅读轨 (R)" else "听写轨 (W)"}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (track == DualTrackQuizEngine.TRACK_READ) "阅读 R" else "听写 W",
                        color = if (track == DualTrackQuizEngine.TRACK_READ) palette.indigo else palette.errFg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun UnitFilterChip(
    label: String,
    isSelected: Boolean,
    palette: DualTrackPalette,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (isSelected) palette.gold else palette.surface)
            .border(
                1.dp,
                if (isSelected) palette.gold else palette.border,
                RoundedCornerShape(999.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isSelected) palette.goldInk else palette.inkSecondary,
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun ModeSegmentCard(
    title: String,
    sub: String,
    accentColor: Color,
    isSelected: Boolean,
    palette: DualTrackPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surface)
            .border(
                if (isSelected) 1.5.dp else 1.dp,
                if (isSelected) palette.gold else palette.border,
                RoundedCornerShape(14.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = title,
            color = palette.inkPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = sub,
            style = TextStyle(fontFeatureSettings = "tnum"),
            color = accentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun DualTrackSpeakerIcon(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.7.dp.toPx()
        val cone = Path().apply {
            moveTo(w * 0.46f, h * 0.22f)
            lineTo(w * 0.26f, h * 0.38f)
            lineTo(w * 0.12f, h * 0.38f)
            lineTo(w * 0.12f, h * 0.62f)
            lineTo(w * 0.26f, h * 0.62f)
            lineTo(w * 0.46f, h * 0.78f)
            close()
        }
        drawPath(cone, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawArc(
            color = color,
            startAngle = -45f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(w * 0.44f, h * 0.30f),
            size = Size(w * 0.34f, h * 0.40f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
    }
}
