package com.k2fsa.sherpa.onnx.dictation.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.engine.BuiltinEcDictProvider
import com.k2fsa.sherpa.onnx.dictation.engine.ConfusableWordItem
import com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.WordDictionaryDetail
import com.k2fsa.sherpa.onnx.dictation.engine.WordFamilyAndConfusableEngine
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
    val green: Color,
    val greenSoft: Color,
    val treeLine: Color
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
                green = Color(0xFF4EA87C),
                greenSoft = Color(0xFF172C22),
                treeLine = Color(0xFF46423C)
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
                green = Color(0xFF2E6A4A),
                greenSoft = Color(0xFFEEF6F1),
                treeLine = Color(0xFFC9C2B6)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WordSearchScreen(
    repository: WordbookRepository,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = rememberWordSearchPalette()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    val currentWordbook by repository.currentWordbookFlow.collectAsState()

    var activeWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var globalWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var recentHistory by remember { mutableStateOf<List<String>>(emptyList()) }

    var searchQuery by remember { mutableStateOf("") }
    var isSuggestionMode by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<WordSearchMatch>>(emptyList()) }

    var selectedWord by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<WordDictionaryDetail?>(null) }
    var isLoadingDetail by remember { mutableStateOf(false) }

    var playingWordKey by remember { mutableStateOf<String?>(null) }
    var playJob by remember { mutableStateOf<Job?>(null) }

    fun speakWord(word: String) {
        val clean = word.trim()
        if (clean.isEmpty()) return
        val key = clean.lowercase(Locale.US)
        playJob?.cancel()
        SherpaTtsEngineManager.stopAudioImmediately()
        playingWordKey = key
        playJob = scope.launch {
            try {
                SherpaTtsEngineManager.speakWithFallback(context, clean)
            } catch (_: Exception) {
            } finally {
                if (playingWordKey == key) playingWordKey = null
            }
        }
    }

    fun selectAndOpenWord(word: String, autoSpeak: Boolean = false, recordHistory: Boolean = true) {
        val clean = word.trim()
        if (clean.isEmpty()) return
        focusManager.clearFocus()
        keyboardController?.hide()
        isSuggestionMode = false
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
            playJob?.cancel()
            SherpaTtsEngineManager.stopPlayback()
        }
    }

    // 进入查词页时自动聚焦搜索框并异步预载词书、历史记录与内置词典
    LaunchedEffect(Unit) {
        delay(90L)
        runCatching { focusRequester.requestFocus() }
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
                if (selectedWord == null) {
                    val defaultWord = hist.firstOrNull()
                        ?: bookW.firstOrNull { !it.word.contains(" ") && it.word.length >= 5 }?.word
                        ?: "command"
                    selectedWord = defaultWord
                }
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

    // 构建选中词条的完整词典详情（多词性 + 家族树 + 形近词）
    LaunchedEffect(selectedWord, activeWords) {
        val target = selectedWord?.trim().orEmpty()
        if (target.isEmpty()) {
            detail = null
            return@LaunchedEffect
        }
        isLoadingDetail = true
        detail = WordFamilyAndConfusableEngine.buildDetail(
            targetWordRaw = target,
            activeWordbook = currentWordbook,
            activeWords = activeWords
        )
        isLoadingDetail = false
    }

    // 顶部快捷切换胶囊：最近查词 + 当前词书推荐词 + 经典兜底
    val quickSwitchWords = remember(recentHistory, activeWords, selectedWord) {
        val list = mutableListOf<String>()
        val seen = HashSet<String>()
        fun addIfNew(w: String) {
            val clean = w.trim()
            if (clean.isNotEmpty() && seen.add(clean.lowercase(Locale.US))) {
                list.add(clean)
            }
        }
        selectedWord?.let { addIfNew(it) }
        recentHistory.forEach { addIfNew(it) }
        val defaults = listOf("command", "alter", "apply", "approve", "adapt")
        if (list.size < 8) {
            activeWords
                .asSequence()
                .filter { !it.word.contains(" ") && it.word.length in 5..12 }
                .take(12)
                .forEach { if (list.size < 8) addIfNew(it.word) }
        }
        defaults.forEach { if (list.size < 8) addIfNew(it) }
        list.take(10)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. 顶部搜索栏（52.dp，纯平无阴影）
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
                    .clickable { onBack() },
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
                            isSuggestionMode = next.isNotBlank()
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

        // 2. 联想列表态 vs 编辑风词典详情态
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
        } else {
            // 顶部历史 / 快捷切换胶囊栏
            if (quickSwitchWords.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(quickSwitchWords, key = { it.lowercase(Locale.US) }) { pillWord ->
                        val isActive = selectedWord.equals(pillWord, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isActive) palette.ink else palette.subtle)
                                .border(
                                    1.dp,
                                    if (isActive) palette.ink else palette.border,
                                    CircleShape
                                )
                                .clickable {
                                    selectAndOpenWord(pillWord, autoSpeak = false, recordHistory = false)
                                }
                                .padding(horizontal = 13.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = pillWord,
                                color = if (isActive) palette.pageBg else palette.inkSec,
                                fontSize = 12.5.sp,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            // 词典详情主体（1:1 极简编辑风）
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
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // 模块 0：主词头（Serif 30sp + 发音按钮 + 音标/归属 + 多词性释义 + 深色分割线）
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

                        // 多词性释义列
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

                    // 模块一：WORD FAMILY TREE · 家族树
                    currentDetail.familyTree?.let { tree ->
                        WordFamilyTreeSection(
                            tree = tree,
                            activeWord = currentDetail.word,
                            palette = palette,
                            onSelectWord = { nextWord ->
                                selectAndOpenWord(nextWord, autoSpeak = true, recordHistory = true)
                            }
                        )
                    }

                    // 模块二：CONFUSABLES · 拼写相近词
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

                    if (currentDetail.familyTree == null && currentDetail.confusables.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = "离线词库中暂未收录该词的同根派生词或高相似度形近词。",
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

@Composable
private fun WordFamilyTreeSection(
    tree: WordFamilyTree,
    activeWord: String,
    palette: WordSearchPalette,
    onSelectWord: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "WORD FAMILY TREE · 家族树",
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
                    text = "阶梯目录 · 多层进化树",
                    color = palette.inkMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // 根节点胶囊
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(palette.ink)
                .clickable { onSelectWord(tree.rootWord) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(palette.gold)
            )
            Text(
                text = tree.rootWord,
                color = palette.pageBg,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            val rootDesc = listOf(tree.rootPos, tree.rootMeaning)
                .filter { it.isNotBlank() }
                .joinToString(" ")
            if (rootDesc.isNotBlank()) {
                Text(
                    text = rootDesc,
                    color = palette.pageBg.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 阶梯树状派生子节点
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            tree.nodes.forEachIndexed { idx, node ->
                val isLast = idx == tree.nodes.lastIndex
                val isCurrentNode = node.word.equals(activeWord, ignoreCase = true)
                val branchWidth = if (node.depth >= 2) 42.dp else 24.dp

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Canvas(
                        modifier = Modifier
                            .width(branchWidth)
                            .fillMaxHeight()
                    ) {
                        val strokePx = 1.3.dp.toPx()
                        val trunkX = if (node.depth >= 2) 26.dp.toPx() else 10.dp.toPx()
                        val midY = size.height / 2f
                        // 二级节点额外保留左侧一级主干延续线（如果不是最后一个）
                        if (node.depth >= 2 && !isLast) {
                            val outerX = 10.dp.toPx()
                            drawLine(
                                color = palette.treeLine,
                                start = Offset(outerX, 0f),
                                end = Offset(outerX, size.height),
                                strokeWidth = strokePx
                            )
                        }
                        drawLine(
                            color = palette.treeLine,
                            start = Offset(trunkX, 0f),
                            end = Offset(trunkX, if (isLast) midY else size.height),
                            strokeWidth = strokePx
                        )
                        drawLine(
                            color = palette.treeLine,
                            start = Offset(trunkX, midY),
                            end = Offset(size.width - 4.dp.toPx(), midY),
                            strokeWidth = strokePx
                        )
                        drawCircle(
                            color = if (isCurrentNode) palette.gold else palette.inkSec,
                            radius = 2.6.dp.toPx(),
                            center = Offset(size.width - 4.dp.toPx(), midY)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isCurrentNode) palette.goldSoft else palette.surface)
                            .border(
                                1.dp,
                                if (isCurrentNode) palette.gold else palette.border,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectWord(node.word) }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(palette.goldSoft)
                                .border(1.dp, palette.goldBorder, RoundedCornerShape(5.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = node.affixTag,
                                color = palette.gold,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = node.word,
                            color = palette.ink,
                            fontSize = 14.sp,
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
                }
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
                color = palette.red,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Text(
                text = "红字标差异 · 点词发音",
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
                        color = palette.red,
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
                val wordColor = if (isSpeaking) palette.gold else palette.ink
                val annotated = remember(item.word, item.diffIndices, wordColor, palette.red) {
                    buildDiffUnderlinedWord(
                        word = item.word,
                        diffIndices = item.diffIndices,
                        baseColor = wordColor,
                        diffColor = palette.red
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSpeaking) palette.goldSoft.copy(alpha = 0.55f) else Color.Transparent)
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
