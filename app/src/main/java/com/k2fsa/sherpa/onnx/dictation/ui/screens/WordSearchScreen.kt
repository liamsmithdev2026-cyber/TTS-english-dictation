package com.k2fsa.sherpa.onnx.dictation.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.k2fsa.sherpa.onnx.dictation.engine.AffixExplanation
import com.k2fsa.sherpa.onnx.dictation.engine.BuiltinEcDictProvider
import com.k2fsa.sherpa.onnx.dictation.engine.CommonPhraseItem
import com.k2fsa.sherpa.onnx.dictation.engine.ConfusableWordItem
import com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.SynonymWordItem
import com.k2fsa.sherpa.onnx.dictation.engine.WordDictionaryDetail
import com.k2fsa.sherpa.onnx.dictation.engine.WordFamilyAndConfusableEngine
import com.k2fsa.sherpa.onnx.dictation.engine.WordFamilyNode
import com.k2fsa.sherpa.onnx.dictation.engine.WordFamilyTree
import com.k2fsa.sherpa.onnx.dictation.engine.WordSearchMatch
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private data class WordSearchPalette(
    val isDark: Boolean,
    val pageBg: Color,
    val surface: Color,
    val subtle: Color,
    val border: Color,
    val dividerStrong: Color,
    val ink: Color,
    val inkSec: Color,
    val inkMuted: Color,
    val gold: Color,
    val goldSoft: Color,
    val goldBorder: Color,
    val red: Color,
    val redSoft: Color,
    val blue: Color,
    val blueSoft: Color,
    val green: Color,
    val greenSoft: Color,
    val greenBorder: Color,
    val indigo: Color,
    val indigoSoft: Color,
    val indigoBorder: Color,
    val indigoCardBg: Color,
    val treeLineSolid: Color,
    val treeLineWarm: Color,
    val treeLineBlue: Color
)

@Composable
private fun rememberWordSearchPalette(): WordSearchPalette {
    val isDark = LocalAppColors.current.isDark
    return remember(isDark) {
        if (isDark) {
            WordSearchPalette(
                isDark = true,
                pageBg = Color(0xFF11100F),
                surface = Color(0xFF1B1A18),
                subtle = Color(0xFF23211E),
                border = Color(0xFF2D2B27),
                dividerStrong = Color(0xFFE6E1D8),
                ink = Color(0xFFF3EFE8),
                inkSec = Color(0xFFA6A096),
                inkMuted = Color(0xFF706B62),
                gold = Color(0xFFD6A451),
                goldSoft = Color(0xFF282217),
                goldBorder = Color(0xFF4A3A20),
                red = Color(0xFFE5685D),
                redSoft = Color(0xFF2D1B19),
                blue = Color(0xFF60A5FA),
                blueSoft = Color(0xFF172542),
                green = Color(0xFF59B886),
                greenSoft = Color(0xFF162C22),
                greenBorder = Color(0xFF284F3C),
                indigo = Color(0xFF8196F2),
                indigoSoft = Color(0xFF1B2036),
                indigoBorder = Color(0xFF313C66),
                indigoCardBg = Color(0xFF171B2B),
                treeLineSolid = Color(0xFF5A554E),
                treeLineWarm = Color(0xFF7A6340),
                treeLineBlue = Color(0xFF4B5B8A)
            )
        } else {
            WordSearchPalette(
                isDark = false,
                pageBg = Color(0xFFF7F4EE),
                surface = Color(0xFFFFFFFF),
                subtle = Color(0xFFF0ECE4),
                border = Color(0xFFE6DFD3),
                dividerStrong = Color(0xFF1A1917),
                ink = Color(0xFF161513),
                inkSec = Color(0xFF5D5952),
                inkMuted = Color(0xFF948E84),
                gold = Color(0xFFB77B25),
                goldSoft = Color(0xFFFAF3E6),
                goldBorder = Color(0xFFEBD9BA),
                red = Color(0xFFC93E33),
                redSoft = Color(0xFFFDF2F0),
                blue = Color(0xFF2563EB),
                blueSoft = Color(0xFFEFF6FF),
                green = Color(0xFF2E6A4A),
                greenSoft = Color(0xFFEEF6F1),
                greenBorder = Color(0xFFC4E1D0),
                indigo = Color(0xFF4758B8),
                indigoSoft = Color(0xFFEEF1FC),
                indigoBorder = Color(0xFFCBD4F4),
                indigoCardBg = Color(0xFFF7F9FE),
                treeLineSolid = Color(0xFF8E877D),
                treeLineWarm = Color(0xFFC6A577),
                treeLineBlue = Color(0xFF94A4D4)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun WordSearchScreen(
    repository: WordbookRepository,
    initialWord: String? = null,
    launchKey: Long = 0L,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = rememberWordSearchPalette()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val detailScrollState = rememberScrollState()

    val currentWordbook by repository.currentWordbookFlow.collectAsState()

    var activeWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var globalWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var recentHistory by remember { mutableStateOf<List<String>>(emptyList()) }

    val cleanInitial = remember(launchKey) {
        initialWord?.trim()?.takeIf { it.isNotEmpty() }
    }
    val isDirectWordInspect = remember(launchKey) {
        !cleanInitial.isNullOrBlank()
    }
    var isExiting by remember(launchKey) { mutableStateOf(false) }
    var searchQuery by remember(launchKey) { mutableStateOf(cleanInitial.orEmpty()) }
    var isSuggestionMode by remember(launchKey) { mutableStateOf(false) }
    var suggestions by remember(launchKey) { mutableStateOf<List<WordSearchMatch>>(emptyList()) }

    var selectedWord by remember(launchKey) { mutableStateOf<String?>(cleanInitial) }
    var wordBackStack by remember(launchKey) { mutableStateOf<List<String>>(emptyList()) }
    var collapsedNodeIds by remember(selectedWord) { mutableStateOf<Set<String>>(emptySet()) }

    var detail by remember { mutableStateOf<WordDictionaryDetail?>(null) }
    var isLoadingDetail by remember { mutableStateOf(false) }

    var playingWordKey by remember { mutableStateOf<String?>(null) }
    var playJob by remember { mutableStateOf<Job?>(null) }

    fun handleBack() {
        if (isSuggestionMode) {
            isSuggestionMode = false
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            return
        }
        if (wordBackStack.isNotEmpty()) {
            val prev = wordBackStack.last()
            wordBackStack = wordBackStack.dropLast(1)
            searchQuery = prev
            selectedWord = prev
            return
        }
        isExiting = true
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onBack()
    }

    BackHandler { handleBack() }

    fun speakWord(word: String) {
        val clean = word.trim()
        if (clean.isEmpty()) return
        val key = clean.lowercase(Locale.US)
        playJob?.cancel()
        SherpaTtsEngineManager.stopAudioImmediately()
        playingWordKey = key
        playJob = scope.launch {
            try {
                if (clean.contains(" ")) {
                    withContext(Dispatchers.IO) {
                        SherpaTtsEngineManager.synthesizeAndPlayBlocking(clean)
                    }
                } else {
                    SherpaTtsEngineManager.speakWithFallback(context, clean)
                }
            } catch (_: Exception) {
            } finally {
                if (playingWordKey == key) playingWordKey = null
            }
        }
    }

    fun selectAndOpenWord(
        word: String,
        autoSpeak: Boolean = false,
        recordHistory: Boolean = true,
        pushToStack: Boolean = true
    ) {
        val clean = word.trim()
        if (clean.isEmpty()) return
        focusManager.clearFocus()
        keyboardController?.hide()
        isSuggestionMode = false

        val prevWord = selectedWord?.trim()
        if (pushToStack && !prevWord.isNullOrEmpty() && !prevWord.equals(clean, ignoreCase = true)) {
            wordBackStack = (wordBackStack + prevWord).takeLast(20)
        }
        searchQuery = clean
        selectedWord = clean
        if (autoSpeak) speakWord(clean)
        if (recordHistory) {
            scope.launch {
                LexiconSqliteEngine.recordSearchHistory(clean)
                val updated = LexiconSqliteEngine.getRecentSearchHistory(12)
                if (updated.isNotEmpty()) recentHistory = updated
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            isExiting = true
            playJob?.cancel()
            SherpaTtsEngineManager.stopPlayback()
            keyboardController?.hide()
        }
    }

    // 区分“带词直达（绝不弹键盘）”与“主动空查词（自动聚焦弹键盘）”，严格绑定 launchKey 防止退出动画期间重跑
    LaunchedEffect(launchKey) {
        val target = cleanInitial.orEmpty()
        if (isDirectWordInspect && target.isNotEmpty()) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            searchQuery = target
            selectedWord = target
            isSuggestionMode = false
            wordBackStack = emptyList()
            scope.launch {
                LexiconSqliteEngine.recordSearchHistory(target)
                val updated = LexiconSqliteEngine.getRecentSearchHistory(12)
                if (updated.isNotEmpty()) recentHistory = updated
            }
        } else if (!isDirectWordInspect) {
            delay(90L)
            if (!isExiting) {
                runCatching { focusRequester.requestFocus() }
            }
        }
    }

    LaunchedEffect(currentWordbook?.id) {
        withContext(Dispatchers.IO) {
            if (!BuiltinEcDictProvider.isReady()) {
                BuiltinEcDictProvider.loadDictionary(context)
            }
            val wb = currentWordbook
            val bookW = if (wb != null) repository.getWords(wb.id) else emptyList()
            val globalR = repository.getAllGlobalReadingWords()
            val hist = LexiconSqliteEngine.getRecentSearchHistory(12)
            withContext(Dispatchers.Main) {
                activeWords = bookW
                globalWords = globalR
                recentHistory = hist
            }
        }
    }

    // 120ms 防抖实时联想
    LaunchedEffect(searchQuery, isSuggestionMode, activeWords, globalWords) {
        if (!isSuggestionMode) return@LaunchedEffect
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(120L)
        suggestions = WordFamilyAndConfusableEngine.searchUnified(
            rawQuery = q,
            activeWordbook = currentWordbook,
            activeWords = activeWords,
            allGlobalWords = globalWords,
            limit = 35
        )
    }

    // 构建选中词条的完整词典详情（多词性 + 无限级递归中心家族树 + 常用短语 + 拼写相近词）
    LaunchedEffect(selectedWord, activeWords) {
        val target = selectedWord?.trim().orEmpty()
        if (target.isEmpty()) {
            detail = null
            return@LaunchedEffect
        }
        isLoadingDetail = true
        val built = WordFamilyAndConfusableEngine.buildDetail(
            targetWordRaw = target,
            activeWordbook = currentWordbook,
            activeWords = activeWords
        )
        detail = built
        isLoadingDetail = false
        runCatching { detailScrollState.scrollTo(0) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. 顶部搜索栏（仅主动搜索态展示；从词表双击单词直达时彻底隐藏，使用系统返回手势/键回词表）
        if (!isDirectWordInspect) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(palette.surface)
                        .border(1.dp, palette.border, CircleShape)
                        .clickable { handleBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = palette.ink,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = palette.inkMuted,
                        modifier = Modifier.size(17.dp)
                    )
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "输入英文或中文瞬时查词...",
                                color = palette.inkMuted,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { next ->
                                searchQuery = next
                                if (next.isBlank()) {
                                    isSuggestionMode = false
                                    suggestions = emptyList()
                                    selectedWord = null
                                } else {
                                    isSuggestionMode = true
                                }
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.ink,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(palette.gold),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    val target = suggestions.firstOrNull()?.word ?: searchQuery.trim()
                                    if (target.isNotEmpty()) {
                                        selectAndOpenWord(target, autoSpeak = false, recordHistory = true)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(palette.subtle)
                                .clickable {
                                    searchQuery = ""
                                    isSuggestionMode = false
                                    suggestions = emptyList()
                                    selectedWord = null
                                    wordBackStack = emptyList()
                                    runCatching { focusRequester.requestFocus() }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "清空",
                                tint = palette.inkSec,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. 联想列表态 vs 瑞士编辑风词典详情态
        if (isSuggestionMode && searchQuery.isNotBlank()) {
            if (suggestions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 36.dp)
                    ) {
                        Text(
                            text = "未在本地词库匹配到「${searchQuery.trim()}」",
                            color = palette.inkSec,
                            fontSize = 14.sp
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.ink)
                                .clickable {
                                    selectAndOpenWord(searchQuery.trim(), autoSpeak = true, recordHistory = true)
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "直接查看词典与发音",
                                color = palette.pageBg,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(suggestions, key = { it.word.lowercase(Locale.US) }) { match ->
                        SearchSuggestionRow(
                            match = match,
                            palette = palette,
                            onClick = { selectAndOpenWord(match.word, autoSpeak = false, recordHistory = true) }
                        )
                    }
                }
            }
        } else if (selectedWord == null) {
            SearchHistoryCapsulesSection(
                recentHistory = recentHistory,
                palette = palette,
                onSelectWord = { word ->
                    selectAndOpenWord(word, autoSpeak = false, recordHistory = true)
                },
                onClearHistory = {
                    scope.launch {
                        LexiconSqliteEngine.clearSearchHistory()
                        recentHistory = emptyList()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        } else {
            val currentDetail = detail
            if (currentDetail == null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isLoadingDetail) "正在检索离线词典..." else "输入任意英文或中文开始查词",
                        color = palette.inkMuted,
                        fontSize = 13.5.sp
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(detailScrollState)
                        .padding(
                            start = 18.dp,
                            end = 18.dp,
                            top = if (isDirectWordInspect) 14.dp else 4.dp,
                            bottom = 12.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // 模块 0：主词头（Serif 30sp + 发音按钮 + 音标/归属 + 多词性释义 + 深色分割线）
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isDirectWordInspect && wordBackStack.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(palette.subtle)
                                    .border(1.dp, palette.border, RoundedCornerShape(999.dp))
                                    .clickable { handleBack() }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "‹ 返回 ${wordBackStack.last()}",
                                    color = palette.inkSec,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = currentDetail.word,
                                color = palette.ink,
                                fontSize = 30.sp,
                                lineHeight = 36.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            val isHeadSpeaking = playingWordKey == currentDetail.word.lowercase(Locale.US)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isHeadSpeaking) palette.goldSoft else palette.surface)
                                    .border(
                                        1.dp,
                                        if (isHeadSpeaking) palette.gold else palette.border,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { speakWord(currentDetail.word) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DictionarySpeakerGlyph(
                                    color = if (isHeadSpeaking) palette.gold else palette.ink,
                                    active = isHeadSpeaking
                                )
                                Text(
                                    text = if (isHeadSpeaking) "播音中" else "发音",
                                    color = if (isHeadSpeaking) palette.gold else palette.ink,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        val metaLine = buildString {
                            if (currentDetail.phonetic.isNotBlank()) append(currentDetail.phonetic)
                            val loc = buildString {
                                if (currentDetail.unitCode.isNotBlank()) append(currentDetail.unitCode)
                                if (currentDetail.wordbookTitle.isNotBlank()) {
                                    if (isNotEmpty()) append(" · ")
                                    append(currentDetail.wordbookTitle)
                                }
                            }.ifBlank { "离线总库" }
                            if (isNotEmpty()) append(" · ")
                            append(loc)
                        }
                        Text(
                            text = metaLine,
                            color = palette.inkMuted,
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.Monospace
                        )

                        Column(
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            if (currentDetail.posSegments.isEmpty()) {
                                Text(
                                    text = "暂无中文释义（可点右上角发音）",
                                    color = palette.inkMuted,
                                    fontSize = 14.sp
                                )
                            } else {
                                currentDetail.posSegments.forEach { seg ->
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (seg.pos.isNotBlank()) {
                                            Text(
                                                text = seg.pos,
                                                color = palette.ink,
                                                fontSize = 14.5.sp,
                                                fontStyle = FontStyle.Italic,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Serif
                                            )
                                        }
                                        Text(
                                            text = seg.meaning.ifBlank { "—" },
                                            color = palette.inkSec,
                                            fontSize = 14.5.sp,
                                            lineHeight = 21.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        HorizontalDivider(thickness = 1.5.dp, color = palette.dividerStrong)
                    }

                    // 模块一：WORD FAMILY TREE · 多层家族树（方案 ④ 无限层级递归阶梯进化树）
                    currentDetail.familyTree?.let { tree ->
                        WordFamilyTreeSection(
                            tree = tree,
                            collapsedNodeIds = collapsedNodeIds,
                            playingWordKey = playingWordKey,
                            palette = palette,
                            onToggleCollapse = { nodeId ->
                                collapsedNodeIds = if (nodeId in collapsedNodeIds) {
                                    collapsedNodeIds - nodeId
                                } else {
                                    collapsedNodeIds + nodeId
                                }
                            },
                            onSpeakCenter = { speakWord(tree.centerWord) },
                            onSpeakWord = { speakWord(it) },
                            onSelectWord = { nextWord ->
                                selectAndOpenWord(nextWord, autoSpeak = true, recordHistory = true)
                            }
                        )
                    }

                    // 模块二：COMMON PHRASES · 常用短语（暖金编辑风，命中本词加粗高亮，点短语朗读）
                    if (currentDetail.commonPhrases.isNotEmpty()) {
                        CommonPhrasesSection(
                            phrases = currentDetail.commonPhrases,
                            playingWordKey = playingWordKey,
                            palette = palette,
                            onSpeakPhrase = { speakWord(it) },
                            onInspectPhrase = { nextPhrase ->
                                selectAndOpenWord(nextPhrase, autoSpeak = true, recordHistory = true)
                            }
                        )
                    }

                    // 模块三：CONFUSABLES · 拼写相近词（蓝字加粗下划线差异 + 速记提示 + 点词发音）
                    if (currentDetail.confusables.isNotEmpty()) {
                        ConfusableWordsSection(
                            items = currentDetail.confusables,
                            playingWordKey = playingWordKey,
                            palette = palette,
                            onSpeakWord = { speakWord(it) },
                            onInspectWord = { nextWord ->
                                selectAndOpenWord(nextWord, autoSpeak = true, recordHistory = true)
                            }
                        )
                    }

                    // 模块四：SYNONYMS · 同义词（中文核心义相同、英文异形异根 + 翠绿竖条 + 点词发音）
                    if (currentDetail.synonyms.isNotEmpty()) {
                        SynonymWordsSection(
                            items = currentDetail.synonyms,
                            playingWordKey = playingWordKey,
                            palette = palette,
                            onSpeakWord = { speakWord(it) },
                            onInspectWord = { nextWord ->
                                selectAndOpenWord(nextWord, autoSpeak = true, recordHistory = true)
                            }
                        )
                    }

                    if (currentDetail.familyTree == null &&
                        currentDetail.commonPhrases.isEmpty() &&
                        currentDetail.confusables.isEmpty() &&
                        currentDetail.synonyms.isEmpty()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = "离线词库中暂未收录该词的同根派生词、常用短语、形近词或同义词。",
                                color = palette.inkMuted,
                                fontSize = 12.5.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun SearchSuggestionRow(
    match: WordSearchMatch,
    palette: WordSearchPalette,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    text = match.word,
                    color = palette.ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                if (match.phonetic.isNotBlank()) {
                    Text(
                        text = match.phonetic,
                        color = palette.inkMuted,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (match.inCurrentWordbook) {
                    val tagText = listOf(match.unitCode, match.wordbookTitle)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    if (tagText.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(palette.goldSoft)
                                .border(1.dp, palette.goldBorder, RoundedCornerShape(5.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = tagText,
                                color = palette.gold,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (match.pos.isNotBlank()) {
                    Text(
                        text = match.pos,
                        color = palette.ink,
                        fontSize = 12.sp,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Serif
                    )
                }
                Text(
                    text = match.meaning.ifBlank { "查看词条详情" },
                    color = palette.inkSec,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "›",
            color = palette.inkMuted,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * 空态 / 清空搜索框后展示的「历史搜索」胶囊流（清爽不硬塞默认词详情）
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchHistoryCapsulesSection(
    recentHistory: List<String>,
    palette: WordSearchPalette,
    onSelectWord: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "RECENT SEARCHES · 历史搜索",
                color = palette.inkMuted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            if (recentHistory.isNotEmpty()) {
                Text(
                    text = "清空",
                    color = palette.inkMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onClearHistory() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        if (recentHistory.isEmpty()) {
            Text(
                text = "输入任意英文单词或中文释义，即刻查词",
                color = palette.inkMuted,
                fontSize = 13.sp
            )
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                recentHistory.take(12).forEach { word ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.surface)
                            .border(1.dp, palette.border, CircleShape)
                            .clickable { onSelectWord(word) }
                            .padding(horizontal = 13.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = word,
                            color = palette.inkSec,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * 方案 ④：无限层级递归阶梯进化树（1级实线暖金 · 2级虚线柔绿 · 3+级点线靛蓝 · 右侧独立 −/+ 折叠 · 按住词缀弹释义气泡）
 */
@Composable
private fun WordFamilyTreeSection(
    tree: WordFamilyTree,
    collapsedNodeIds: Set<String>,
    playingWordKey: String?,
    palette: WordSearchPalette,
    onToggleCollapse: (String) -> Unit,
    onSpeakCenter: () -> Unit,
    onSpeakWord: (String) -> Unit,
    onSelectWord: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "WORD FAMILY TREE · 多层家族树",
                color = palette.inkMuted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.subtle)
                    .border(1.dp, palette.border, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "阶梯进化树 · 递归展开",
                    color = palette.inkMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // 上位母词回溯胶囊（点 commander 后上方保留 ↑ 源于词根：command，随时一键跳回）
        tree.parentAncestor?.let { ancestor ->
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.subtle)
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                    .clickable { onSelectWord(ancestor.word) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "↑ 源于词根：",
                    color = palette.inkMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = ancestor.word,
                    color = palette.ink,
                    fontSize = 12.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                val ancDesc = listOf(ancestor.pos, ancestor.meaning).filter { it.isNotBlank() }.joinToString(" ")
                if (ancDesc.isNotBlank()) {
                    Text(
                        text = "· $ancDesc",
                        color = palette.inkSec,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 中心黑底主节点行 + 右侧操作提示
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.ink)
                    .clickable { onSpeakCenter() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(palette.gold)
                )
                Text(
                    text = tree.centerWord,
                    color = palette.pageBg,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                val centerDesc = listOf(tree.centerPos, tree.centerMeaning)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                if (centerDesc.isNotBlank()) {
                    Text(
                        text = centerDesc,
                        color = palette.pageBg.copy(alpha = 0.72f),
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (tree.isSiblingFallback) "同根兄弟词" else "按住词缀看释义",
                color = palette.inkMuted,
                fontSize = 10.5.sp,
                maxLines = 1
            )
        }

        if (tree.branches.isNotEmpty()) {
            val level1ParentWord = if (tree.isSiblingFallback && tree.parentAncestor != null) {
                tree.parentAncestor.word
            } else {
                tree.centerWord
            }
            CladogramTreeLevel(
                nodes = tree.branches,
                depth = 1,
                parentWord = level1ParentWord,
                collapsedNodeIds = collapsedNodeIds,
                playingWordKey = playingWordKey,
                palette = palette,
                onToggleCollapse = onToggleCollapse,
                onSpeakWord = onSpeakWord,
                onSelectWord = onSelectWord
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CladogramTreeLevel(
    nodes: List<WordFamilyNode>,
    depth: Int,
    parentWord: String,
    collapsedNodeIds: Set<String>,
    playingWordKey: String?,
    palette: WordSearchPalette,
    onToggleCollapse: (String) -> Unit,
    onSpeakWord: (String) -> Unit,
    onSelectWord: (String) -> Unit
) {
    val indentStart = if (depth == 1) 12.dp else 20.dp
    val lineColor = when (depth) {
        1 -> palette.treeLineSolid
        2 -> palette.treeLineWarm
        else -> palette.treeLineBlue
    }
    val lineStrokeDp = if (depth <= 2) 1.4.dp else 1.1.dp
    val pillBg = when (depth) {
        1 -> palette.goldSoft
        2 -> palette.greenSoft
        else -> palette.indigoSoft
    }
    val pillBorder = when (depth) {
        1 -> palette.goldBorder
        2 -> palette.greenBorder
        else -> palette.indigoBorder
    }
    val pillFg = when (depth) {
        1 -> palette.gold
        2 -> palette.green
        else -> palette.indigo
    }
    val cardBg = if (depth >= 3) palette.indigoCardBg else palette.surface
    val cardBorderColor = when (depth) {
        1 -> palette.border
        2 -> palette.treeLineWarm.copy(alpha = 0.65f)
        else -> palette.indigoBorder
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentStart)
            .drawBehind {
                val strokePx = lineStrokeDp.toPx()
                val effect = when (depth) {
                    1 -> null
                    2 -> PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f)
                    else -> PathEffect.dashPathEffect(floatArrayOf(2.5.dp.toPx(), 3.dp.toPx()), 0f)
                }
                drawLine(
                    color = lineColor,
                    start = Offset(strokePx / 2f, 0f),
                    end = Offset(strokePx / 2f, size.height - 16.dp.toPx().coerceAtMost(size.height)),
                    strokeWidth = strokePx,
                    pathEffect = effect
                )
            },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        nodes.forEach { node ->
            val hasChildren = node.children.isNotEmpty()
            val isCollapsed = node.id in collapsedNodeIds

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 水平连接支线 + 实心节点圆点
                    Canvas(
                        modifier = Modifier
                            .width(16.dp)
                            .fillMaxHeight()
                    ) {
                        val strokePx = lineStrokeDp.toPx()
                        val midY = size.height / 2f
                        val effect = when (depth) {
                            1 -> null
                            2 -> PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f)
                            else -> PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.5.dp.toPx()), 0f)
                        }
                        drawLine(
                            color = lineColor,
                            start = Offset(0f, midY),
                            end = Offset(size.width - 3.dp.toPx(), midY),
                            strokeWidth = strokePx,
                            pathEffect = effect
                        )
                        drawCircle(
                            color = pillFg,
                            radius = 2.4.dp.toPx(),
                            center = Offset(size.width - 3.dp.toPx(), midY)
                        )
                    }

                    // 节点主卡：单击原地朗读不改顶部主词；长按才跳转为新中心词
                    val cardShape = RoundedCornerShape(10.dp)
                    val isNodeSpeaking = playingWordKey == node.word.lowercase(Locale.US)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(cardShape)
                            .background(if (isNodeSpeaking) palette.goldSoft.copy(alpha = 0.55f) else cardBg)
                            .drawBehind {
                                val strokeW = 1.dp.toPx()
                                val cr = 10.dp.toPx()
                                val effect = when (depth) {
                                    1 -> null
                                    2 -> PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.5.dp.toPx()), 0f)
                                    else -> PathEffect.dashPathEffect(floatArrayOf(2.5.dp.toPx(), 3.dp.toPx()), 0f)
                                }
                                drawRoundRect(
                                    color = if (isNodeSpeaking) palette.gold else cardBorderColor,
                                    cornerRadius = CornerRadius(cr, cr),
                                    style = Stroke(width = strokeW, pathEffect = effect)
                                )
                            }
                            .combinedClickable(
                                onClick = { onSpeakWord(node.word) },
                                onLongClick = { onSelectWord(node.word) }
                            )
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        val density = LocalDensity.current
                        var isHoldingAffix by remember(node.id, node.affixTag) { mutableStateOf(false) }
                        val affixExplain = remember(node.affixTag, parentWord, node.word, node.pos) {
                            WordFamilyAndConfusableEngine.explainAffix(
                                affixTag = node.affixTag,
                                parentWord = parentWord,
                                derivedWord = node.word,
                                derivedPos = node.pos
                            )
                        }
                        val tooltipPositionProvider = remember(density) {
                            val gapPx = with(density) { 8.dp.roundToPx() }
                            val marginPx = with(density) { 12.dp.roundToPx() }
                            object : PopupPositionProvider {
                                override fun calculatePosition(
                                    anchorBounds: IntRect,
                                    windowSize: IntSize,
                                    layoutDirection: LayoutDirection,
                                    popupContentSize: IntSize
                                ): IntOffset {
                                    val desiredX = anchorBounds.left - with(density) { 6.dp.roundToPx() }
                                    val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
                                    val x = desiredX.coerceIn(marginPx, maxX)
                                    val aboveY = anchorBounds.top - popupContentSize.height - gapPx
                                    val y = if (aboveY >= marginPx) aboveY else anchorBounds.bottom + gapPx
                                    return IntOffset(x, y)
                                }
                            }
                        }

                        Box {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (isHoldingAffix) pillFg else pillBg)
                                    .border(1.dp, if (isHoldingAffix) pillFg else pillBorder, RoundedCornerShape(5.dp))
                                    .pointerInput(node.id, node.affixTag) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            down.consume()
                                            isHoldingAffix = true
                                            try {
                                                waitForUpOrCancellation()
                                            } finally {
                                                isHoldingAffix = false
                                            }
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = node.affixTag,
                                    color = if (isHoldingAffix) palette.surface else pillFg,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }

                            if (isHoldingAffix) {
                                Popup(
                                    popupPositionProvider = tooltipPositionProvider,
                                    properties = PopupProperties(
                                        focusable = false,
                                        dismissOnBackPress = false,
                                        dismissOnClickOutside = false
                                    )
                                ) {
                                    AffixSpeechBubbleTooltip(
                                        explanation = affixExplain,
                                        palette = palette
                                    )
                                }
                            }
                        }
                        Text(
                            text = node.word,
                            color = if (isNodeSpeaking) palette.gold else palette.ink,
                            fontSize = if (depth >= 3) 13.sp else 14.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        val meaningStr = listOf(node.pos, node.meaning)
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                        Text(
                            text = meaningStr,
                            color = palette.inkSec,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // 右侧独立 26.dp 方形 −/+ 折叠按钮（仅在存在下级子派生时展示，点击绝不跳页）
                    if (hasChildren) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isCollapsed) palette.subtle else palette.surface)
                                .border(1.dp, palette.border, RoundedCornerShape(6.dp))
                                .clickable { onToggleCollapse(node.id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isCollapsed) "+" else "−",
                                color = palette.inkSec,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 无限层级递归展开下级子树
                if (hasChildren && !isCollapsed) {
                    CladogramTreeLevel(
                        nodes = node.children,
                        depth = depth + 1,
                        parentWord = node.word,
                        collapsedNodeIds = collapsedNodeIds,
                        playingWordKey = playingWordKey,
                        palette = palette,
                        onToggleCollapse = onToggleCollapse,
                        onSpeakWord = onSpeakWord,
                        onSelectWord = onSelectWord
                    )
                }
            }
        }
    }
}

/**
 * 按住词缀小胶囊时正上方弹出的纯平瑞士风对话气泡（松手即销毁）
 */
@Composable
private fun AffixSpeechBubbleTooltip(
    explanation: AffixExplanation,
    palette: WordSearchPalette
) {
    val bubbleBg = if (palette.isDark) Color(0xFF282520) else Color(0xFF1A1917)
    val bubbleBorder = if (palette.isDark) palette.goldBorder else Color(0xFF2F2D29)
    val titleColor = palette.gold
    val categoryColor = Color(0xFFDCD6CC)
    val bodyColor = Color(0xFFF6F2EA)
    val formulaColor = Color(0xFFA8A095)

    Column(
        horizontalAlignment = Alignment.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 160.dp, max = 236.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(bubbleBg)
                .border(1.dp, bubbleBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = explanation.tag,
                    color = titleColor,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "· ${explanation.category}",
                    color = categoryColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = explanation.meaning,
                color = bodyColor,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
            if (explanation.formula.isNotBlank()) {
                Text(
                    text = explanation.formula,
                    color = formulaColor,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Canvas(
            modifier = Modifier
                .padding(start = 16.dp)
                .size(width = 10.dp, height = 6.dp)
        ) {
            val triangle = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width / 2f, size.height)
                close()
            }
            drawPath(path = triangle, color = bubbleBg)
        }
    }
}

/**
 * 瑞士编辑风「常用短语」模块（左侧 2.5.dp 暖金竖线 + 命中中心词暖金加粗 + 单击朗读）
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CommonPhrasesSection(
    phrases: List<CommonPhraseItem>,
    playingWordKey: String?,
    palette: WordSearchPalette,
    onSpeakPhrase: (String) -> Unit,
    onInspectPhrase: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "COMMON PHRASES · 常用短语",
                color = palette.gold,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Text(
                text = "点短语发音 · 含本词搭配",
                color = palette.inkMuted,
                fontSize = 11.sp
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val barW = 2.5.dp.toPx()
                    drawLine(
                        color = palette.gold,
                        start = Offset(barW / 2f, 2.dp.toPx()),
                        end = Offset(barW / 2f, size.height - 2.dp.toPx()),
                        strokeWidth = barW,
                        cap = StrokeCap.Round
                    )
                }
                .padding(start = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            phrases.forEachIndexed { idx, item ->
                val isSpeaking = playingWordKey == item.phrase.lowercase(Locale.US)
                val baseColor = if (isSpeaking) palette.gold else palette.ink
                val annotatedPhrase = remember(item.phrase, item.matchRange, baseColor, palette.gold) {
                    buildHighlightedPhrase(
                        phrase = item.phrase,
                        matchRange = item.matchRange,
                        baseColor = baseColor,
                        highlightColor = palette.gold
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSpeaking) palette.goldSoft.copy(alpha = 0.6f) else Color.Transparent)
                        .combinedClickable(
                            onClick = { onSpeakPhrase(item.phrase) },
                            onLongClick = { onInspectPhrase(item.phrase) }
                        )
                        .padding(vertical = 3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = annotatedPhrase,
                            fontSize = 15.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (item.wordbookTag.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(palette.goldSoft)
                                    .border(1.dp, palette.goldBorder, RoundedCornerShape(5.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = item.wordbookTag.substringBefore(" · "),
                                    color = palette.gold,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.subtle)
                                .clickable { onInspectPhrase(item.phrase) }
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "›",
                                color = palette.inkMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (item.meaning.isNotBlank()) {
                        Text(
                            text = item.meaning,
                            color = palette.inkSec,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
                if (idx < phrases.lastIndex) {
                    HorizontalDivider(thickness = 0.7.dp, color = palette.border)
                }
            }
        }
    }
}

private fun buildHighlightedPhrase(
    phrase: String,
    matchRange: IntRange?,
    baseColor: Color,
    highlightColor: Color
): AnnotatedString {
    if (matchRange == null || matchRange.first < 0 || matchRange.last >= phrase.length) {
        return buildAnnotatedString {
            withStyle(SpanStyle(color = baseColor, fontWeight = FontWeight.SemiBold)) {
                append(phrase)
            }
        }
    }
    return buildAnnotatedString {
        if (matchRange.first > 0) {
            withStyle(SpanStyle(color = baseColor, fontWeight = FontWeight.Medium)) {
                append(phrase.substring(0, matchRange.first))
            }
        }
        withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.ExtraBold)) {
            append(phrase.substring(matchRange.first, matchRange.last + 1))
        }
        if (matchRange.last + 1 < phrase.length) {
            withStyle(SpanStyle(color = baseColor, fontWeight = FontWeight.Medium)) {
                append(phrase.substring(matchRange.last + 1))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConfusableWordsSection(
    items: List<ConfusableWordItem>,
    playingWordKey: String?,
    palette: WordSearchPalette,
    onSpeakWord: (String) -> Unit,
    onInspectWord: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "CONFUSABLES · 拼写相近词",
                color = palette.blue,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Text(
                text = "蓝字标差异 · 点词发音",
                color = palette.inkMuted,
                fontSize = 11.sp
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val barW = 2.5.dp.toPx()
                    drawLine(
                        color = palette.blue,
                        start = Offset(barW / 2f, 2.dp.toPx()),
                        end = Offset(barW / 2f, size.height - 2.dp.toPx()),
                        strokeWidth = barW,
                        cap = StrokeCap.Round
                    )
                }
                .padding(start = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items.forEachIndexed { idx, item ->
                val isSpeaking = playingWordKey == item.word.lowercase(Locale.US)
                val wordColor = if (isSpeaking) palette.blue else palette.ink
                val annotated = remember(item.word, item.diffIndices, wordColor, palette.blue) {
                    buildDiffUnderlinedWord(
                        word = item.word,
                        diffIndices = item.diffIndices,
                        baseColor = wordColor,
                        diffColor = palette.blue
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSpeaking) palette.blueSoft.copy(alpha = 0.65f) else Color.Transparent)
                        .combinedClickable(
                            onClick = { onSpeakWord(item.word) },
                            onLongClick = { onInspectWord(item.word) }
                        )
                        .padding(vertical = 3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = annotated,
                            fontSize = 16.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        val meaningStr = listOf(item.pos, item.meaning)
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                        Text(
                            text = meaningStr,
                            color = palette.inkSec,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.subtle)
                                .clickable { onInspectWord(item.word) }
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "›",
                                color = palette.inkMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (item.tipText.isNotBlank()) {
                        Text(
                            text = item.tipText,
                            color = palette.inkMuted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
                if (idx < items.lastIndex) {
                    HorizontalDivider(thickness = 0.7.dp, color = palette.border)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SynonymWordsSection(
    items: List<SynonymWordItem>,
    playingWordKey: String?,
    palette: WordSearchPalette,
    onSpeakWord: (String) -> Unit,
    onInspectWord: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "SYNONYMS · 同义词",
                color = palette.green,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Text(
                text = "中文同义 · 英文异形 · 点词发音",
                color = palette.inkMuted,
                fontSize = 11.sp
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val barW = 2.5.dp.toPx()
                    drawLine(
                        color = palette.green,
                        start = Offset(barW / 2f, 2.dp.toPx()),
                        end = Offset(barW / 2f, size.height - 2.dp.toPx()),
                        strokeWidth = barW,
                        cap = StrokeCap.Round
                    )
                }
                .padding(start = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items.forEachIndexed { idx, item ->
                val isSpeaking = playingWordKey == item.word.lowercase(Locale.US)
                val wordColor = if (isSpeaking) palette.green else palette.ink
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSpeaking) palette.greenSoft.copy(alpha = 0.70f) else Color.Transparent)
                        .combinedClickable(
                            onClick = { onSpeakWord(item.word) },
                            onLongClick = { onInspectWord(item.word) }
                        )
                        .padding(vertical = 3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = item.word,
                            color = wordColor,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1
                        )
                        if (item.unitCode.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(palette.greenSoft)
                                    .border(0.7.dp, palette.greenBorder, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = item.unitCode,
                                    color = palette.green,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        val meaningStr = listOf(item.pos, item.meaning)
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                        Text(
                            text = meaningStr,
                            color = palette.inkSec,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.subtle)
                                .clickable { onInspectWord(item.word) }
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "›",
                                color = palette.inkMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    val subInfo = buildList {
                        if (item.sharedGloss.isNotBlank()) add(item.sharedGloss)
                        if (item.inUserWordbook && item.wordbookTitle.isNotBlank()) {
                            add("属 ${item.wordbookTitle}")
                        }
                    }.joinToString(" · ")
                    if (subInfo.isNotBlank()) {
                        Text(
                            text = subInfo,
                            color = palette.inkMuted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (idx < items.lastIndex) {
                    HorizontalDivider(thickness = 0.7.dp, color = palette.border)
                }
            }
        }
    }
}

private fun buildDiffUnderlinedWord(
    word: String,
    diffIndices: Set<Int>,
    baseColor: Color,
    diffColor: Color
): AnnotatedString {
    if (diffIndices.isEmpty()) {
        return buildAnnotatedString {
            withStyle(SpanStyle(color = baseColor, fontWeight = FontWeight.Bold)) {
                append(word)
            }
        }
    }
    return buildAnnotatedString {
        word.forEachIndexed { idx, ch ->
            if (idx in diffIndices) {
                withStyle(
                    SpanStyle(
                        color = diffColor,
                        fontWeight = FontWeight.ExtraBold,
                        textDecoration = TextDecoration.Underline
                    )
                ) {
                    append(ch)
                }
            } else {
                withStyle(
                    SpanStyle(
                        color = baseColor,
                        fontWeight = FontWeight.SemiBold
                    )
                ) {
                    append(ch)
                }
            }
        }
    }
}

@Composable
private fun DictionarySpeakerGlyph(
    color: Color,
    active: Boolean
) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val w = size.width
        val h = size.height
        val cone = Path().apply {
            moveTo(w * 0.14f, h * 0.36f)
            lineTo(w * 0.36f, h * 0.36f)
            lineTo(w * 0.62f, h * 0.16f)
            lineTo(w * 0.62f, h * 0.84f)
            lineTo(w * 0.36f, h * 0.64f)
            lineTo(w * 0.14f, h * 0.64f)
            close()
        }
        drawPath(
            path = cone,
            color = color,
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawLine(
            color = color,
            start = Offset(w * 0.76f, h * 0.34f),
            end = Offset(w * 0.76f, h * 0.66f),
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round
        )
        if (active) {
            drawLine(
                color = color,
                start = Offset(w * 0.90f, h * 0.22f),
                end = Offset(w * 0.90f, h * 0.78f),
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}
