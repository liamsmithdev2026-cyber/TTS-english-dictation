package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.appcompat.widget.AppCompatEditText
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.ViewCompat
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.k2fsa.sherpa.onnx.dictation.engine.AffixExplanation
import com.k2fsa.sherpa.onnx.dictation.engine.BuiltinEcDictProvider
import com.k2fsa.sherpa.onnx.dictation.engine.ClipboardImageReadResult
import com.k2fsa.sherpa.onnx.dictation.engine.CommonPhraseItem
import com.k2fsa.sherpa.onnx.dictation.engine.ConfusableWordItem
import com.k2fsa.sherpa.onnx.dictation.engine.IrregularVerbInfo
import com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine
import com.k2fsa.sherpa.onnx.dictation.engine.QuickWordPeekResult
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.SynonymWordItem
import com.k2fsa.sherpa.onnx.dictation.engine.VisualImageCodec
import com.k2fsa.sherpa.onnx.dictation.engine.WordDictionaryDetail
import com.k2fsa.sherpa.onnx.dictation.engine.WordFamilyAndConfusableEngine
import com.k2fsa.sherpa.onnx.dictation.engine.WordFamilyNode
import com.k2fsa.sherpa.onnx.dictation.engine.WordFamilyTree
import com.k2fsa.sherpa.onnx.dictation.engine.WordSearchMatch
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.repository.WordVisualEntry
import com.k2fsa.sherpa.onnx.dictation.repository.WordVisualRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.components.PhraseInteractiveWordFlow
import com.k2fsa.sherpa.onnx.dictation.ui.components.QuickWordPeekBubble
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.util.SafePickImageContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private enum class WordDetailTabType {
    VISUAL,
    FAMILY,
    PHRASES,
    RELATED
}

private data class WordDetailPageSnapshot(
    val entryId: Long,
    val word: String,
    val detail: WordDictionaryDetail? = null,
    val selectedTab: WordDetailTabType? = null,
    val scrollOffsets: Map<WordDetailTabType, Int> = emptyMap(),
    val collapsedNodeIds: Set<String> = emptySet(),
    val visualEntry: WordVisualEntry? = null,
    val visualBitmap: Bitmap? = null
)

private fun resolveVisibleTabsFor(detail: WordDictionaryDetail?): List<WordDetailTabType> = buildList {
    add(WordDetailTabType.VISUAL)
    if (detail != null) {
        if (detail.familyTree != null) add(WordDetailTabType.FAMILY)
        if (detail.commonPhrases.isNotEmpty()) add(WordDetailTabType.PHRASES)
        if (detail.confusables.isNotEmpty() || detail.synonyms.isNotEmpty()) add(WordDetailTabType.RELATED)
    }
}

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

    var activePage by remember(launchKey) {
        mutableStateOf(
            cleanInitial?.let {
                WordDetailPageSnapshot(entryId = System.nanoTime(), word = it)
            }
        )
    }
    var wordBackStack by remember(launchKey) { mutableStateOf<List<WordDetailPageSnapshot>>(emptyList()) }
    var navDirection by remember(launchKey) { mutableIntStateOf(1) } // 1 = 前进钻入, -1 = 后退返回
    var navLoadJob by remember(launchKey) { mutableStateOf<Job?>(null) }
    var jumpToVisualTabTick by remember(launchKey) { mutableIntStateOf(0) }
    var isLoadingDetail by remember { mutableStateOf(false) }

    // 实时追踪当前前台页面所在的 Tab 与各 Tab 的 ScrollState（供压栈瞬间精确快照）
    var liveCurrentTab by remember(launchKey) { mutableStateOf<WordDetailTabType?>(null) }
    val liveScrollStates = remember(launchKey) { mutableMapOf<WordDetailTabType, ScrollState>() }

    val selectedWord = activePage?.word
    val detail = activePage?.detail
    val visualEntry = activePage?.visualEntry
    val visualBitmap = activePage?.visualBitmap

    var playingWordKey by remember { mutableStateOf<String?>(null) }
    var playJob by remember { mutableStateOf<Job?>(null) }

    val visualVersion by WordVisualRepository.versionFlow.collectAsState()
    var showVisualEditorDialog by remember { mutableStateOf(false) }
    var showDeleteVisualConfirm by remember { mutableStateOf(false) }
    var showFullScreenVisual by remember { mutableStateOf(false) }
    var pendingPickedUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCaptionDraft by remember { mutableStateOf("") }
    var pendingLinkVariants by remember { mutableStateOf(false) }
    var isCompressingVisual by remember { mutableStateOf(false) }
    var autoFocusImePasteTick by remember { mutableIntStateOf(0) }

    val pickVisualImageLauncher = rememberLauncherForActivityResult(
        contract = SafePickImageContract()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingPickedUri = uri
            if (!showVisualEditorDialog) {
                pendingCaptionDraft = visualEntry?.captionMd.orEmpty()
                pendingLinkVariants = false
            }
            showVisualEditorDialog = true
        }
    }

    fun pasteImageFromClipboard(openEditorOnSuccess: Boolean) {
        scope.launch {
            when (val res = VisualImageCodec.extractClipboardImageSmart(context)) {
                is ClipboardImageReadResult.Success -> {
                    pendingPickedUri = res.tempFileUri
                    if (openEditorOnSuccess && !showVisualEditorDialog) {
                        pendingCaptionDraft = visualEntry?.captionMd.orEmpty()
                        pendingLinkVariants = false
                        showVisualEditorDialog = true
                    }
                    Toast.makeText(context, "已读取剪贴板图片", Toast.LENGTH_SHORT).show()
                }
                is ClipboardImageReadResult.RequiresImePaste -> {
                    // 跨设备复制的图片（小米互联互通等）需走输入法 commitContent 授权：
                    // 直接打开编辑弹窗并自动弹起输入法，用户点一下输入法栏「关联设备复制的图片」立刻导入
                    if (!showVisualEditorDialog) {
                        pendingCaptionDraft = visualEntry?.captionMd.orEmpty()
                        pendingLinkVariants = false
                        showVisualEditorDialog = true
                    }
                    autoFocusImePasteTick += 1
                    Toast.makeText(context, res.hint, Toast.LENGTH_LONG).show()
                }
                is ClipboardImageReadResult.Empty -> {
                    // 部分输入法的跨端图片仅驻留在输入法剪贴板栏，不写入系统 primaryClip，
                    // 依然直接打开弹窗拉起输入法，方便一键直贴
                    if (!showVisualEditorDialog) {
                        pendingCaptionDraft = visualEntry?.captionMd.orEmpty()
                        pendingLinkVariants = false
                        showVisualEditorDialog = true
                    }
                    autoFocusImePasteTick += 1
                    Toast.makeText(
                        context,
                        "请点击输入法上方的「关联设备复制的图片」或剪贴板图片导入",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    fun captureCurrentSnapshot(): WordDetailPageSnapshot? {
        val cur = activePage ?: return null
        val capturedScrolls = cur.scrollOffsets.toMutableMap()
        liveScrollStates.forEach { (tab, state) ->
            capturedScrolls[tab] = state.value
        }
        return cur.copy(
            selectedTab = liveCurrentTab ?: cur.selectedTab,
            scrollOffsets = capturedScrolls
        )
    }

    fun exitDirectlyToWordList() {
        navLoadJob?.cancel()
        isExiting = true
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onBack()
    }

    fun handleBack() {
        if (isSuggestionMode) {
            isSuggestionMode = false
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            return
        }
        navLoadJob?.cancel()
        if (wordBackStack.isNotEmpty()) {
            val prevSnap = wordBackStack.last()
            wordBackStack = wordBackStack.dropLast(1)
            navDirection = -1
            liveScrollStates.clear()
            liveCurrentTab = prevSnap.selectedTab
            searchQuery = prevSnap.word
            activePage = prevSnap
            return
        }
        exitDirectlyToWordList()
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

        val currentSnap = captureCurrentSnapshot()
        if (currentSnap != null && currentSnap.word.equals(clean, ignoreCase = true)) {
            if (autoSpeak) speakWord(clean)
            return
        }

        searchQuery = clean
        if (autoSpeak) speakWord(clean)
        if (recordHistory) {
            scope.launch {
                LexiconSqliteEngine.recordSearchHistory(clean)
                val updated = LexiconSqliteEngine.getRecentSearchHistory(12)
                if (updated.isNotEmpty()) recentHistory = updated
            }
        }

        navLoadJob?.cancel()
        navLoadJob = scope.launch {
            isLoadingDetail = true
            val builtDetail = WordFamilyAndConfusableEngine.buildDetail(
                targetWordRaw = clean,
                activeWordbook = currentWordbook,
                activeWords = activeWords
            )
            val visualPair = WordVisualRepository.getVisualWithDecodedBitmap(
                context = context,
                word = clean,
                fallbackRootWord = builtDetail.familyTree?.parentAncestor?.word
            )
            val latestSnapToPush = captureCurrentSnapshot()
            if (pushToStack && latestSnapToPush != null && !latestSnapToPush.word.equals(clean, ignoreCase = true)) {
                wordBackStack = (wordBackStack + latestSnapToPush).takeLast(20)
            }
            navDirection = 1
            liveScrollStates.clear()
            liveCurrentTab = null
            activePage = WordDetailPageSnapshot(
                entryId = System.nanoTime(),
                word = clean,
                detail = builtDetail,
                selectedTab = null,
                scrollOffsets = emptyMap(),
                collapsedNodeIds = computeDefaultCollapsedFamilyNodeIds(builtDetail.familyTree),
                visualEntry = visualPair?.first,
                visualBitmap = visualPair?.second
            )
            isLoadingDetail = false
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
            isSuggestionMode = false
            wordBackStack = emptyList()
            navDirection = 1
            val initEntryId = activePage?.takeIf { it.word.equals(target, ignoreCase = true) }?.entryId ?: System.nanoTime()
            activePage = WordDetailPageSnapshot(entryId = initEntryId, word = target)
            isLoadingDetail = true
            val built = WordFamilyAndConfusableEngine.buildDetail(
                targetWordRaw = target,
                activeWordbook = currentWordbook,
                activeWords = activeWords
            )
            val visualPair = WordVisualRepository.getVisualWithDecodedBitmap(
                context = context,
                word = target,
                fallbackRootWord = built.familyTree?.parentAncestor?.word
            )
            val cur = activePage
            if (cur != null && cur.entryId == initEntryId) {
                activePage = cur.copy(
                    detail = built,
                    collapsedNodeIds = computeDefaultCollapsedFamilyNodeIds(built.familyTree),
                    visualEntry = visualPair?.first,
                    visualBitmap = visualPair?.second
                )
            }
            isLoadingDetail = false
            scope.launch {
                LexiconSqliteEngine.recordSearchHistory(target)
                val updated = LexiconSqliteEngine.getRecentSearchHistory(12)
                if (updated.isNotEmpty()) recentHistory = updated
            }
        } else if (!isDirectWordInspect) {
            withFrameNanos { }
            if (!isExiting) {
                runCatching {
                    focusRequester.requestFocus()
                    keyboardController?.show()
                }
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

    // 词书词条异步就绪后，原地静默刷新当前词条详情（保持 entryId、Tab 与滚动位置不跳变）
    LaunchedEffect(activeWords) {
        val cur = activePage ?: return@LaunchedEffect
        val target = cur.word.trim()
        if (target.isEmpty() || activeWords.isEmpty()) return@LaunchedEffect
        val refreshed = WordFamilyAndConfusableEngine.buildDetail(
            targetWordRaw = target,
            activeWordbook = currentWordbook,
            activeWords = activeWords
        )
        val latest = activePage
        if (latest != null && latest.entryId == cur.entryId) {
            val nextCollapsed = if (latest.detail == null) {
                computeDefaultCollapsedFamilyNodeIds(refreshed.familyTree)
            } else {
                latest.collapsedNodeIds
            }
            activePage = latest.copy(detail = refreshed, collapsedNodeIds = nextCollapsed)
        }
    }

    // 视觉图解上传/编辑/删除后，原地静默刷新当前页面的图解内容
    LaunchedEffect(visualVersion, activePage?.entryId) {
        val cur = activePage ?: return@LaunchedEffect
        val target = cur.word.trim()
        if (target.isEmpty()) return@LaunchedEffect
        val fallbackRoot = cur.detail?.familyTree?.parentAncestor?.word
        val pair = WordVisualRepository.getVisualWithDecodedBitmap(
            context = context,
            word = target,
            fallbackRootWord = fallbackRoot
        )
        val latest = activePage
        if (latest != null && latest.entryId == cur.entryId) {
            activePage = latest.copy(
                visualEntry = pair?.first,
                visualBitmap = pair?.second
            )
        }
    }

    var phraseWordPeek by remember { mutableStateOf<QuickWordPeekResult?>(null) }
    var phraseWordPeekTick by remember { mutableLongStateOf(0L) }
    val activeWordsByLower = remember(activeWords) {
        activeWords.associateBy { it.word.trim().lowercase(Locale.US) }
    }

    LaunchedEffect(activePage?.entryId) {
        phraseWordPeek = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { phraseWordPeek = null }
            )
            .statusBarsPadding()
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
                                    navLoadJob?.cancel()
                                    liveScrollStates.clear()
                                    liveCurrentTab = null
                                    activePage = null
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
                                    navLoadJob?.cancel()
                                    liveScrollStates.clear()
                                    liveCurrentTab = null
                                    activePage = null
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

        // 2. 下半区独立合并避让软键盘与底部导航栏，确保顶部搜索栏始终钉死在状态栏正下方 0px 位移
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
        ) {
            // 联想列表态 vs 瑞士编辑风词典详情态
            if (isSuggestionMode && searchQuery.isNotBlank()) {
                if (suggestions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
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
                    modifier = Modifier.fillMaxSize(),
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
        } else if (activePage == null) {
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
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                // 恒定 40.dp 极简无框瑞士导航条（消除旧灰底圆角胶囊导致的大标题跳动）
                if (isDirectWordInspect) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val prevWordName = wordBackStack.lastOrNull()?.word
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { handleBack() }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回",
                                tint = if (prevWordName != null) palette.ink else palette.inkMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            if (prevWordName != null) {
                                if (wordBackStack.size >= 2) {
                                    Text(
                                        text = "… /",
                                        color = palette.inkMuted,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Text(
                                    text = prevWordName,
                                    color = palette.inkSec,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    text = "词表",
                                    color = palette.inkMuted,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        if (wordBackStack.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable { exitDirectlyToWordList() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "直接返回词表",
                                    tint = palette.inkMuted,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                // 方向感知丝滑页面推拉过渡动画（按 entryId 隔离各页 Pager 与 ScrollState，返回首帧零跳变）
                AnimatedContent(
                    targetState = activePage,
                    contentKey = { it?.entryId ?: 0L },
                    transitionSpec = {
                        if (navDirection >= 0) {
                            (slideInHorizontally(
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                                initialOffsetX = { fullWidth -> (fullWidth * 0.22f).toInt() }
                            ) + fadeIn(tween(220, easing = FastOutSlowInEasing))) togetherWith
                                (slideOutHorizontally(
                                    animationSpec = tween(190, easing = FastOutSlowInEasing),
                                    targetOffsetX = { fullWidth -> -(fullWidth * 0.12f).toInt() }
                                ) + fadeOut(tween(150)))
                        } else {
                            (slideInHorizontally(
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                                initialOffsetX = { fullWidth -> -(fullWidth * 0.15f).toInt() }
                            ) + fadeIn(tween(220, easing = FastOutSlowInEasing))) togetherWith
                                (slideOutHorizontally(
                                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                                    targetOffsetX = { fullWidth -> (fullWidth * 0.28f).toInt() }
                                ) + fadeOut(tween(160)))
                        }
                    },
                    label = "wordDetailNavTransition",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { pageSnap ->
                    val currentDetail = pageSnap?.detail
                    if (pageSnap == null || currentDetail == null) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isLoadingDetail) "正在检索离线词典..." else "输入任意英文或中文开始查词",
                                color = palette.inkMuted,
                                fontSize = 13.5.sp
                            )
                        }
                    } else {
                        val pageVisibleTabs = remember(currentDetail) { resolveVisibleTabsFor(currentDetail) }
                        val resolvedInitialPage = remember(pageSnap.entryId, pageVisibleTabs) {
                            val savedIdx = pageSnap.selectedTab?.let { pageVisibleTabs.indexOf(it) } ?: -1
                            when {
                                savedIdx >= 0 -> savedIdx
                                pageVisibleTabs.size > 1 -> 1
                                else -> 0
                            }
                        }
                        val pagePagerState = rememberPagerState(
                            initialPage = resolvedInitialPage,
                            pageCount = { pageVisibleTabs.size }
                        )

                        // 仅对当前前台页面同步实时 Tab 位置
                        LaunchedEffect(pagePagerState.currentPage, pageVisibleTabs, pageSnap.entryId, activePage?.entryId) {
                            if (pageSnap.entryId == activePage?.entryId) {
                                liveCurrentTab = pageVisibleTabs.getOrNull(pagePagerState.currentPage)
                            }
                        }
                        // 上传/保存图解后平滑切回「图解」页
                        LaunchedEffect(jumpToVisualTabTick) {
                            if (jumpToVisualTabTick > 0 && pageSnap.entryId == activePage?.entryId) {
                                runCatching { pagePagerState.animateScrollToPage(0) }
                            }
                        }

                        Column(modifier = Modifier.fillMaxSize()) {
                            // 固定上半区：主词头（Serif 30sp + 发音按钮 + 音标/归属 + 多词性释义 + 深色分割线）
                            Column(
                                verticalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.padding(
                                    start = 18.dp,
                                    end = 18.dp,
                                    top = if (isDirectWordInspect) 2.dp else 4.dp,
                                    bottom = 0.dp
                                )
                            ) {
                                val isPhraseHeader = currentDetail.word.trim().contains(" ")
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    if (isPhraseHeader) {
                                        PhraseInteractiveWordFlow(
                                            phrase = currentDetail.word,
                                            textColor = palette.ink,
                                            fontSize = 28.sp,
                                            lineHeight = 35.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Serif,
                                            activePeekWordLower = phraseWordPeek?.displayWord?.lowercase(Locale.US),
                                            highlightBg = palette.goldSoft,
                                            highlightTextColor = palette.gold,
                                            wordSpacing = 7.dp,
                                            lineSpacing = 3.dp,
                                            modifier = Modifier.weight(1f),
                                            onTokenClick = { token ->
                                                phraseWordPeek = null
                                                if (token.lookupWord.isNotBlank()) speakWord(token.lookupWord)
                                            },
                                            onTokenLongPress = { token ->
                                                if (token.lookupWord.isNotBlank()) {
                                                    scope.launch {
                                                        phraseWordPeek = WordFamilyAndConfusableEngine.quickLookupWordPeek(
                                                            wordRaw = token.lookupWord,
                                                            activeByLower = activeWordsByLower
                                                        )
                                                        phraseWordPeekTick += 1L
                                                    }
                                                }
                                            },
                                            onTokenDoubleClick = { token ->
                                                if (token.lookupWord.isNotBlank()) {
                                                    phraseWordPeek = null
                                                    selectAndOpenWord(token.lookupWord, autoSpeak = true, recordHistory = true)
                                                }
                                            }
                                        )
                                    } else {
                                        Text(
                                            text = currentDetail.word,
                                            color = palette.ink,
                                            fontSize = 30.sp,
                                            lineHeight = 36.sp,
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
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

                                if (isPhraseHeader) {
                                    QuickWordPeekBubble(
                                        peek = phraseWordPeek,
                                        peekTick = phraseWordPeekTick,
                                        onDismiss = { phraseWordPeek = null },
                                        onBubbleActionClick = {
                                            val target = phraseWordPeek?.queryWord?.ifBlank { phraseWordPeek?.displayWord.orEmpty() }.orEmpty()
                                            phraseWordPeek = null
                                            if (target.isNotBlank()) {
                                                selectAndOpenWord(target, autoSpeak = true, recordHistory = true)
                                            }
                                        }
                                    )
                                }

                                val irregularVerb = currentDetail.irregularVerb
                                if (currentDetail.phonetic.isNotBlank() || irregularVerb != null) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (currentDetail.phonetic.isNotBlank()) {
                                            Text(
                                                text = currentDetail.phonetic,
                                                color = palette.inkMuted,
                                                fontSize = 12.5.sp,
                                                fontFamily = FontFamily.Monospace,
                                                modifier = Modifier.align(Alignment.CenterVertically)
                                            )
                                        }
                                        if (irregularVerb != null) {
                                            IrregularVerbBadge(
                                                info = irregularVerb,
                                                palette = palette,
                                                onSpeakForm = { form -> speakWord(form) },
                                                onOpenBase = { base ->
                                                    selectAndOpenWord(base, autoSpeak = true, recordHistory = true)
                                                }
                                            )
                                        }
                                    }
                                }

                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(top = 1.dp)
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
                                                    lineHeight = 20.sp,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(5.dp))
                                HorizontalDivider(thickness = 1.5.dp, color = palette.dividerStrong)
                            }

                            // 黑线正下方：本页独立绑定的动态瑞士编辑风标签栏
                            WordDetailPagerTabBar(
                                tabs = pageVisibleTabs,
                                currentPage = pagePagerState.currentPage,
                                hasVisual = pageSnap.visualEntry != null,
                                phraseCount = currentDetail.commonPhrases.size,
                                confusableCount = currentDetail.confusables.size,
                                synonymCount = currentDetail.synonyms.size,
                                palette = palette,
                                onSelectTab = { targetPage ->
                                    scope.launch { pagePagerState.animateScrollToPage(targetPage) }
                                }
                            )

                            // 下半区：每个 Tab 使用自身快照中的 scrollOffsets 初始化，返回首帧纹丝不动
                            HorizontalPager(
                                state = pagePagerState,
                                key = { idx -> pageVisibleTabs.getOrNull(idx)?.name ?: idx.toString() },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) { page ->
                                val tabType = pageVisibleTabs.getOrNull(page) ?: WordDetailTabType.VISUAL
                                val initialOffset = remember(pageSnap.entryId, tabType) {
                                    pageSnap.scrollOffsets[tabType] ?: 0
                                }
                                val pageScroll = rememberScrollState(initial = initialOffset)

                                DisposableEffect(pageSnap.entryId, activePage?.entryId, tabType, pageScroll) {
                                    if (pageSnap.entryId == activePage?.entryId) {
                                        liveScrollStates[tabType] = pageScroll
                                    }
                                    onDispose {
                                        if (liveScrollStates[tabType] === pageScroll) {
                                            liveScrollStates.remove(tabType)
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(pageScroll)
                                        .padding(horizontal = 18.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(18.dp)
                                ) {
                                    when (tabType) {
                                        WordDetailTabType.VISUAL -> {
                                            WordVisualTabPage(
                                                word = currentDetail.word,
                                                entry = pageSnap.visualEntry,
                                                bitmap = pageSnap.visualBitmap,
                                                palette = palette,
                                                onPickNewImage = {
                                                    pendingCaptionDraft = ""
                                                    pendingLinkVariants = false
                                                    pickVisualImageLauncher.launch(Unit)
                                                },
                                                onPasteClipboardImage = {
                                                    pasteImageFromClipboard(openEditorOnSuccess = true)
                                                },
                                                onEditVisual = {
                                                    pendingPickedUri = null
                                                    pendingCaptionDraft = pageSnap.visualEntry?.captionMd.orEmpty()
                                                    pendingLinkVariants = false
                                                    showVisualEditorDialog = true
                                                },
                                                onDeleteVisual = {
                                                    showDeleteVisualConfirm = true
                                                },
                                                onPreviewFullScreen = {
                                                    if (pageSnap.visualBitmap != null) showFullScreenVisual = true
                                                }
                                            )
                                        }

                                        WordDetailTabType.FAMILY -> {
                                            currentDetail.familyTree?.let { tree ->
                                                WordFamilyTreeSection(
                                                    tree = tree,
                                                    collapsedNodeIds = pageSnap.collapsedNodeIds,
                                                    playingWordKey = playingWordKey,
                                                    palette = palette,
                                                    onToggleCollapse = { nodeId ->
                                                        val curPage = activePage
                                                        if (curPage != null && curPage.entryId == pageSnap.entryId) {
                                                            val nextCollapsed = if (nodeId in curPage.collapsedNodeIds) {
                                                                curPage.collapsedNodeIds - nodeId
                                                            } else {
                                                                curPage.collapsedNodeIds + nodeId
                                                            }
                                                            activePage = curPage.copy(collapsedNodeIds = nextCollapsed)
                                                        }
                                                    },
                                                    onSetCollapsedIds = { nextIds ->
                                                        val curPage = activePage
                                                        if (curPage != null && curPage.entryId == pageSnap.entryId) {
                                                            activePage = curPage.copy(collapsedNodeIds = nextIds)
                                                        }
                                                    },
                                                    onSpeakCenter = { speakWord(tree.centerWord) },
                                                    onSpeakWord = { speakWord(it) },
                                                    onSelectWord = { nextWord ->
                                                        selectAndOpenWord(nextWord, autoSpeak = true, recordHistory = true)
                                                    }
                                                )
                                            }
                                        }

                                        WordDetailTabType.PHRASES -> {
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

                                        WordDetailTabType.RELATED -> {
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
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(20.dp))
                                }
                            }
                        }
                    }
                }

                // 弹窗挂载在 AnimatedContent 外部，避免受页面切换滑入滑出影响
                val dialogDetail = detail
                if (dialogDetail != null) {
                    // 上传 / 编辑视觉图解弹窗
                    if (showVisualEditorDialog) {
                        val activeFamilyVariants = remember(dialogDetail) {
                            dialogDetail.familyTree?.branches
                                ?.flatMap { collectFamilyNodeWords(it) }
                                ?.map { it.trim().lowercase(Locale.US) }
                                ?.filter { it.isNotEmpty() && !it.equals(dialogDetail.word, ignoreCase = true) }
                                ?.distinct()
                                .orEmpty()
                        }
                        WordVisualEditorDialog(
                            word = dialogDetail.word,
                            existingEntry = visualEntry,
                            existingBitmap = visualBitmap,
                            pickedUri = pendingPickedUri,
                            captionDraft = pendingCaptionDraft,
                            onCaptionChange = { pendingCaptionDraft = it },
                            variantCount = activeFamilyVariants.size,
                            linkVariants = pendingLinkVariants,
                            onLinkVariantsChange = { pendingLinkVariants = it },
                            isSaving = isCompressingVisual,
                            palette = palette,
                            onPickImage = { pickVisualImageLauncher.launch(Unit) },
                            onPasteImageFromClipboard = { pasteImageFromClipboard(openEditorOnSuccess = false) },
                            autoFocusImePasteTick = autoFocusImePasteTick,
                            onReceiveImeImageUri = { uri ->
                                pendingPickedUri = uri
                                Toast.makeText(context, "已从输入法接收图片", Toast.LENGTH_SHORT).show()
                            },
                            onDismiss = {
                                if (!isCompressingVisual) {
                                    showVisualEditorDialog = false
                                    pendingPickedUri = null
                                }
                            },
                            onSave = {
                                val uriToEncode = pendingPickedUri
                                val currentExisting = visualEntry
                                val aliasesToSave = if (pendingLinkVariants) activeFamilyVariants else emptyList()
                                if (uriToEncode == null && currentExisting == null) {
                                    Toast.makeText(context, "请先从相册选择一张图片", Toast.LENGTH_SHORT).show()
                                    return@WordVisualEditorDialog
                                }
                                scope.launch {
                                    isCompressingVisual = true
                                    try {
                                        if (uriToEncode != null) {
                                            val encodeRes = VisualImageCodec.encodeUriToVisualImage(context, uriToEncode)
                                            encodeRes.onSuccess { encoded ->
                                                WordVisualRepository.saveVisual(
                                                    context = context,
                                                    word = dialogDetail.word,
                                                    encoded = encoded,
                                                    captionMd = pendingCaptionDraft,
                                                    extraAliases = aliasesToSave
                                                )
                                                val fmt = encoded.mimeType.substringAfter('/').uppercase(Locale.US)
                                                val kb = (encoded.bytes.size / 1024f).coerceAtLeast(0.1f)
                                                Toast.makeText(
                                                    context,
                                                    String.format(Locale.US, "已压缩保存 (%s · %.1f KB)", fmt, kb),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                                showVisualEditorDialog = false
                                                pendingPickedUri = null
                                                jumpToVisualTabTick += 1
                                            }.onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    "图片处理失败：${err.message ?: "请重试"}",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        } else if (currentExisting != null) {
                                            WordVisualRepository.updateCaptionOnly(
                                                context = context,
                                                visualId = currentExisting.visualId,
                                                captionMd = pendingCaptionDraft
                                            )
                                            Toast.makeText(context, "图解文案已更新", Toast.LENGTH_SHORT).show()
                                            showVisualEditorDialog = false
                                        }
                                    } finally {
                                        isCompressingVisual = false
                                    }
                                }
                            }
                        )
                    }

                    // 删除确认弹窗
                    val entryForDelete = visualEntry
                    if (showDeleteVisualConfirm && entryForDelete != null) {
                        AlertDialog(
                            onDismissRequest = { showDeleteVisualConfirm = false },
                            containerColor = palette.surface,
                            titleContentColor = palette.ink,
                            textContentColor = palette.inkSec,
                            title = {
                                Text(
                                    text = "删除视觉图解",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp
                                )
                            },
                            text = {
                                Text(
                                    text = if (entryForDelete.isAliasMatch) {
                                        "当前图解复用自词根「${entryForDelete.visualId}」。确认删除后，主词与所有关联别名将一并清除。"
                                    } else {
                                        "确定要删除「${entryForDelete.visualId}」的视觉图解及解释文案吗？"
                                    },
                                    fontSize = 13.5.sp,
                                    lineHeight = 20.sp
                                )
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        showDeleteVisualConfirm = false
                                        scope.launch {
                                            WordVisualRepository.deleteVisual(context, entryForDelete.visualId)
                                            Toast.makeText(context, "已删除视觉图解", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Text("确认删除", color = palette.red, fontWeight = FontWeight.Bold)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showDeleteVisualConfirm = false }) {
                                    Text("取消", color = palette.inkSec)
                                }
                            }
                        )
                    }

                    // 全屏黑底高清预览弹窗
                    val previewBmp = visualBitmap
                    if (showFullScreenVisual && previewBmp != null) {
                        FullScreenVisualPreviewDialog(
                            bitmap = previewBmp,
                            word = visualEntry?.visualId ?: dialogDetail.word,
                            onDismiss = { showFullScreenVisual = false }
                        )
                    }
                }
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
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "历史搜索",
                color = palette.inkMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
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

private fun countFamilySubtreeNodes(nodes: List<WordFamilyNode>): Int {
    var total = 0
    for (n in nodes) {
        total += 1 + countFamilySubtreeNodes(n.children)
    }
    return total
}

private fun collectExpandableFamilyNodeIds(nodes: List<WordFamilyNode>): Set<String> {
    val out = LinkedHashSet<String>()
    fun walk(list: List<WordFamilyNode>) {
        for (n in list) {
            if (n.children.isNotEmpty()) {
                out.add(n.id)
                walk(n.children)
            }
        }
    }
    walk(nodes)
    return out
}

/**
 * 家族树默认折叠策略：
 * - 小树（<= 7 词）：全展开，一目了然；
 * - 大树（> 7 词）：默认仅展开一级主干、折叠各子分支并显示派生数量，避免满屏交错杂乱。
 */
private fun computeDefaultCollapsedFamilyNodeIds(tree: WordFamilyTree?): Set<String> {
    if (tree == null) return emptySet()
    val totalNodes = countFamilySubtreeNodes(tree.branches)
    if (totalNodes <= 7) return emptySet()
    return collectExpandableFamilyNodeIds(tree.branches)
}

/**
 * 瑞士编辑风无限层级家族树（清爽两行词卡 · 等宽右齐 · 词缀为空自动隐藏 · 大树默认收起子分支可一键全展）
 */
@Composable
private fun WordFamilyTreeSection(
    tree: WordFamilyTree,
    collapsedNodeIds: Set<String>,
    playingWordKey: String?,
    palette: WordSearchPalette,
    onToggleCollapse: (String) -> Unit,
    onSetCollapsedIds: (Set<String>) -> Unit,
    onSpeakCenter: () -> Unit,
    onSpeakWord: (String) -> Unit,
    onSelectWord: (String) -> Unit
) {
    val expandableIds = remember(tree) { collectExpandableFamilyNodeIds(tree.branches) }
    val hasCollapsedBranches = expandableIds.any { it in collapsedNodeIds }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

        if (tree.rootNote.isNotBlank()) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.goldSoft)
                    .border(1.dp, palette.goldBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "词根：${tree.rootNote}",
                    color = palette.gold,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // 中心主节点胶囊 + 右侧一键全部展开/收起分支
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
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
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

            if (expandableIds.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(palette.subtle)
                        .border(0.8.dp, palette.border, RoundedCornerShape(7.dp))
                        .clickable {
                            if (hasCollapsedBranches) {
                                onSetCollapsedIds(emptySet())
                            } else {
                                onSetCollapsedIds(expandableIds)
                            }
                        }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (hasCollapsedBranches) "全部展开" else "收起分支",
                        color = palette.inkSec,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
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
    val indentStart = if (depth == 1) 8.dp else 14.dp
    val connectorWidth = 11.dp
    val lineColor = when (depth) {
        1 -> palette.treeLineSolid.copy(alpha = 0.65f)
        2 -> palette.green.copy(alpha = 0.45f)
        else -> palette.indigo.copy(alpha = 0.45f)
    }
    val lineStrokeDp = 1.2.dp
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
    val cardBg = when (depth) {
        1 -> palette.surface
        2 -> if (palette.isDark) Color(0xFF191D1A) else Color(0xFFFCFDFB)
        else -> palette.indigoCardBg
    }
    val cardBorderColor = when (depth) {
        1 -> palette.border
        2 -> palette.greenBorder.copy(alpha = 0.72f)
        else -> palette.indigoBorder.copy(alpha = 0.78f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentStart)
            .drawBehind {
                val strokePx = lineStrokeDp.toPx()
                drawLine(
                    color = lineColor,
                    start = Offset(strokePx / 2f, 0f),
                    end = Offset(strokePx / 2f, size.height - 20.dp.toPx().coerceAtMost(size.height)),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            },
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        nodes.forEach { node ->
            val hasChildren = node.children.isNotEmpty()
            val isCollapsed = node.id in collapsedNodeIds
            val descendantCount = remember(node) { countFamilySubtreeNodes(node.children) }

            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 简洁细实线支线 + 节点圆点
                    Canvas(
                        modifier = Modifier
                            .width(connectorWidth)
                            .fillMaxHeight()
                    ) {
                        val strokePx = lineStrokeDp.toPx()
                        val midY = 20.dp.toPx().coerceAtMost(size.height / 2f)
                        drawLine(
                            color = lineColor,
                            start = Offset(0f, midY),
                            end = Offset(size.width - 2.5.dp.toPx(), midY),
                            strokeWidth = strokePx,
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = pillFg,
                            radius = 2.1.dp.toPx(),
                            center = Offset(size.width - 2.5.dp.toPx(), midY)
                        )
                    }

                    // 节点主卡：两行舒展排布（第一行：词缀 + 单词 + 内嵌折叠徽标；第二行：完整中文释义不挤压截断）
                    val cardShape = RoundedCornerShape(10.dp)
                    val isNodeSpeaking = playingWordKey == node.word.lowercase(Locale.US)
                    val meaningStr = listOf(node.pos, node.meaning)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                    val cleanAffix = node.affixTag.trim()

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(cardShape)
                            .background(if (isNodeSpeaking) palette.goldSoft.copy(alpha = 0.55f) else cardBg)
                            .border(
                                width = if (isNodeSpeaking) 1.1.dp else 0.85.dp,
                                color = if (isNodeSpeaking) palette.gold else cardBorderColor,
                                shape = cardShape
                            )
                            .combinedClickable(
                                onClick = { onSpeakWord(node.word) },
                                onLongClick = { onSelectWord(node.word) }
                            )
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            if (cleanAffix.isNotEmpty()) {
                                val density = LocalDensity.current
                                var isHoldingAffix by remember(node.id, cleanAffix) { mutableStateOf(false) }
                                val affixExplain = remember(cleanAffix, parentWord, node.word, node.pos) {
                                    WordFamilyAndConfusableEngine.explainAffix(
                                        affixTag = cleanAffix,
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
                                            .border(0.9.dp, if (isHoldingAffix) pillFg else pillBorder, RoundedCornerShape(5.dp))
                                            .pointerInput(node.id, cleanAffix) {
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
                                            .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                    ) {
                                        Text(
                                            text = cleanAffix,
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
                            }

                            Text(
                                text = node.word,
                                color = if (isNodeSpeaking) palette.gold else palette.ink,
                                fontSize = if (depth >= 3) 13.5.sp else 14.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            if (hasChildren) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isCollapsed) pillBg else palette.subtle)
                                        .border(
                                            0.8.dp,
                                            if (isCollapsed) pillBorder else palette.border,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .clickable { onToggleCollapse(node.id) }
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isCollapsed) "+$descendantCount ▾" else "收起 ▴",
                                        color = if (isCollapsed) pillFg else palette.inkMuted,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        if (meaningStr.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (node.pos.isNotBlank()) {
                                    Text(
                                        text = node.pos,
                                        color = palette.inkMuted,
                                        fontSize = 12.sp,
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.Serif
                                    )
                                }
                                if (node.meaning.isNotBlank()) {
                                    Text(
                                        text = node.meaning,
                                        color = palette.inkSec,
                                        fontSize = 12.5.sp,
                                        lineHeight = 17.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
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
 * 按住词缀小胶囊时正上方弹出的暖金主题对话气泡（松手即销毁）
 */
@Composable
private fun AffixSpeechBubbleTooltip(
    explanation: AffixExplanation,
    palette: WordSearchPalette
) {
    val bubbleBg = if (palette.isDark) Color(0xFF2B2419) else Color(0xFFF3E7CF)
    val bubbleBorder = if (palette.isDark) Color(0xFF5A4627) else Color(0xFFDDBB80)
    val titleColor = if (palette.isDark) Color(0xFFE5B55A) else Color(0xFF9E6A1A)
    val categoryColor = if (palette.isDark) Color(0xFFDCD3C2) else Color(0xFF6B5C45)
    val bodyColor = if (palette.isDark) Color(0xFFF6F2EA) else Color(0xFF2B241A)
    val formulaColor = if (palette.isDark) Color(0xFFA89C88) else Color(0xFF8A7A62)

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
        Text(
            text = "常用短语",
            color = palette.gold,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )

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

@Composable
private fun IrregularVerbBadge(
    info: IrregularVerbInfo,
    palette: WordSearchPalette,
    onSpeakForm: (String) -> Unit,
    onOpenBase: (String) -> Unit
) {
    val chipShape = RoundedCornerShape(6.dp)
    if (info.reverseNote.isNotBlank()) {
        Box(
            modifier = Modifier
                .clip(chipShape)
                .background(palette.subtle)
                .border(1.dp, palette.border, chipShape)
                .clickable { onOpenBase(info.base) }
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = info.reverseNote,
                color = palette.inkSec,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    } else {
        Row(
            modifier = Modifier
                .clip(chipShape)
                .background(palette.subtle)
                .border(1.dp, palette.border, chipShape)
                .padding(horizontal = 7.dp, vertical = 2.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "过去",
                color = palette.inkMuted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = info.past,
                color = palette.ink,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onSpeakForm(info.speakablePast) }
                    .padding(horizontal = 3.dp, vertical = 1.dp)
            )
            Text(
                text = "·",
                color = palette.inkMuted,
                fontSize = 11.sp
            )
            Text(
                text = "分词",
                color = palette.inkMuted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = info.pastParticiple,
                color = palette.ink,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onSpeakForm(info.speakablePastParticiple) }
                    .padding(horizontal = 3.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun ConfusableWordsSection(
    items: List<ConfusableWordItem>,
    playingWordKey: String?,
    palette: WordSearchPalette,
    onSpeakWord: (String) -> Unit,
    onInspectWord: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "拼写相近词",
            color = palette.blue,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )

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
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                val meaningStr = listOf(item.pos, item.meaning)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSpeaking) palette.blueSoft.copy(alpha = 0.65f) else Color.Transparent),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSpeakWord(item.word) }
                                .padding(end = 10.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = annotated,
                                fontSize = 16.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1
                            )
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onInspectWord(item.word) }
                                .padding(start = 8.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            Text(
                                text = meaningStr,
                                color = palette.inkSec,
                                fontSize = 13.sp,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(palette.subtle),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "›",
                                    color = palette.inkSec,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    if (item.tipText.isNotBlank()) {
                        Text(
                            text = item.tipText,
                            color = palette.inkMuted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(bottom = 3.dp)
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

@Composable
private fun SynonymWordsSection(
    items: List<SynonymWordItem>,
    playingWordKey: String?,
    palette: WordSearchPalette,
    onSpeakWord: (String) -> Unit,
    onInspectWord: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "同义词",
            color = palette.green,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )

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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            @Composable
            fun SynonymEntryRow(item: SynonymWordItem, showDivider: Boolean) {
                val isSpeaking = playingWordKey == item.word.lowercase(Locale.US)
                val wordColor = if (isSpeaking) palette.green else palette.ink
                val meaningStr = listOf(item.pos, item.meaning)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSpeaking) palette.greenSoft.copy(alpha = 0.70f) else Color.Transparent),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSpeakWord(item.word) }
                                .padding(end = 10.dp, top = 7.dp, bottom = 7.dp),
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
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onInspectWord(item.word) }
                                .padding(start = 8.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            Text(
                                text = meaningStr,
                                color = palette.inkSec,
                                fontSize = 13.sp,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(palette.subtle),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "›",
                                    color = palette.inkSec,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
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
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                }
                if (showDivider) {
                    HorizontalDivider(thickness = 0.7.dp, color = palette.border)
                }
            }

            val hasSenseGroups = items.any { it.senseGroup.isNotBlank() }
            if (hasSenseGroups) {
                val grouped = items.groupBy { it.senseGroup.ifBlank { "核心近义" } }
                val entries = grouped.entries.toList()
                entries.forEachIndexed { gIdx, (senseTitle, groupItems) ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.greenSoft)
                                .border(0.8.dp, palette.greenBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = senseTitle,
                                color = palette.green,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        groupItems.forEachIndexed { idx, item ->
                            SynonymEntryRow(
                                item = item,
                                showDivider = idx < groupItems.lastIndex
                            )
                        }
                    }
                    if (gIdx < entries.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = palette.border.copy(alpha = 0.85f))
                    }
                }
            } else {
                items.forEachIndexed { idx, item ->
                    SynonymEntryRow(item = item, showDivider = idx < items.lastIndex)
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

private fun collectFamilyNodeWords(node: WordFamilyNode): List<String> {
    val result = mutableListOf(node.word)
    for (child in node.children) {
        result.addAll(collectFamilyNodeWords(child))
    }
    return result
}

@Composable
private fun WordDetailPagerTabBar(
    tabs: List<WordDetailTabType>,
    currentPage: Int,
    hasVisual: Boolean,
    phraseCount: Int,
    confusableCount: Int,
    synonymCount: Int,
    palette: WordSearchPalette,
    onSelectTab: (Int) -> Unit
) {
    val relatedCount = confusableCount + synonymCount
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            tabs.forEachIndexed { idx, tab ->
                val selected = currentPage == idx
                val label = when (tab) {
                    WordDetailTabType.VISUAL -> "图解"
                    WordDetailTabType.FAMILY -> "家族树"
                    WordDetailTabType.PHRASES -> "短语 $phraseCount"
                    WordDetailTabType.RELATED -> when {
                        confusableCount > 0 && synonymCount > 0 -> "形近·同义 $relatedCount"
                        synonymCount > 0 -> "同义 $synonymCount"
                        else -> "形近 $confusableCount"
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(if (tab == WordDetailTabType.RELATED && tabs.size >= 3) 1.2f else 1f)
                        .clickable { onSelectTab(idx) }
                        .padding(top = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        if (tab == WordDetailTabType.VISUAL && hasVisual) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) palette.gold else palette.green)
                            )
                        }
                        Text(
                            text = label,
                            color = if (selected) palette.ink else palette.inkMuted,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp)
                            .height(2.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(if (selected) palette.ink else Color.Transparent)
                    )
                }
            }
        }
        HorizontalDivider(thickness = 0.75.dp, color = palette.border)
    }
}

@Composable
private fun WordVisualTabPage(
    word: String,
    entry: WordVisualEntry?,
    bitmap: Bitmap?,
    palette: WordSearchPalette,
    onPickNewImage: () -> Unit,
    onPasteClipboardImage: () -> Unit,
    onEditVisual: () -> Unit,
    onDeleteVisual: () -> Unit,
    onPreviewFullScreen: () -> Unit
) {
    if (entry == null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.surface)
                .border(
                    1.dp,
                    palette.border,
                    RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.goldSoft)
                    .border(1.dp, palette.goldBorder, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddPhotoAlternate,
                    contentDescription = "上传视觉图解",
                    tint = palette.gold,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = "为「$word」添加视觉图解",
                color = palette.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "适合抽象难词配场景图；保存时自动在手机端压缩为轻量 AVIF 存入独立图解库，并随一键备份跨机同步。",
                color = palette.inkMuted,
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.ink)
                        .clickable { onPickNewImage() }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = null,
                        tint = palette.pageBg,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "从相册选择图片上传",
                        color = palette.pageBg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.goldSoft)
                        .border(1.dp, palette.goldBorder, RoundedCornerShape(10.dp))
                        .clickable { onPasteClipboardImage() }
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = null,
                        tint = palette.gold,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "从剪贴板粘贴图片",
                        color = palette.gold,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        return
    }

    val fmtLabel = entry.imageMime.substringAfter('/').uppercase(Locale.US)
    val kbText = String.format(Locale.US, "%.1f KB", (entry.imageBytes.size / 1024f).coerceAtLeast(0.1f))
    val ratio = remember(entry.width, entry.height, bitmap) {
        val w = (bitmap?.width ?: entry.width).coerceAtLeast(1).toFloat()
        val h = (bitmap?.height ?: entry.height).coerceAtLeast(1).toFloat()
        (w / h).coerceIn(0.65f, 2.2f)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 顶部元信息与轻量操作栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "VISUAL ANCHOR · 视觉图解",
                    color = palette.inkMuted,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val resText = if (entry.width > 0 && entry.height > 0) "${entry.width}×${entry.height} · " else ""
                    Text(
                        text = "$fmtLabel · $resText$kbText",
                        color = palette.inkSec,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    if (entry.isAliasMatch) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.goldSoft)
                                .border(0.75.dp, palette.goldBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "复用自 ${entry.visualId}",
                                color = palette.gold,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                        .clickable { onEditVisual() }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "编辑图解",
                        tint = palette.inkSec,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "编辑",
                        color = palette.inkSec,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.redSoft)
                        .border(1.dp, palette.red.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                        .clickable { onDeleteVisual() }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "删除图解",
                        tint = palette.red,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "删除",
                        color = palette.red,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // 圆角场景图（点图全屏预览）
        if (bitmap != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.subtle)
                    .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                    .clickable { onPreviewFullScreen() }
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "$word 视觉图解",
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                )
            }
        }

        // 图解说明文字（原生 Markdown-lite：**加粗** 与 ==高亮==）
        if (entry.captionMd.isNotBlank()) {
            val annotated = remember(entry.captionMd, palette) {
                VisualImageCodec.parseCaptionMarkdown(
                    raw = entry.captionMd,
                    baseColor = palette.inkSec,
                    boldColor = palette.ink,
                    highlightBg = palette.goldSoft,
                    highlightFg = palette.gold
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = annotated,
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp
                )
            }
        }

        if (entry.isAliasMatch) {
            Text(
                text = "当前词「$word」正通过词根别名复用「${entry.visualId}」的图解；点击「编辑」后可更换为本词专属图片。",
                color = palette.inkMuted,
                fontSize = 11.5.sp,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun WordVisualEditorDialog(
    word: String,
    existingEntry: WordVisualEntry?,
    existingBitmap: Bitmap?,
    pickedUri: Uri?,
    captionDraft: String,
    onCaptionChange: (String) -> Unit,
    variantCount: Int,
    linkVariants: Boolean,
    onLinkVariantsChange: (Boolean) -> Unit,
    isSaving: Boolean,
    palette: WordSearchPalette,
    onPickImage: () -> Unit,
    onPasteImageFromClipboard: () -> Unit,
    autoFocusImePasteTick: Int,
    onReceiveImeImageUri: (Uri) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    val context = LocalContext.current
    var previewBitmap by remember(pickedUri, existingBitmap) { mutableStateOf(existingBitmap) }

    LaunchedEffect(pickedUri) {
        if (pickedUri != null) {
            previewBitmap = VisualImageCodec.decodePreviewBitmapFromUri(context, pickedUri)
        } else {
            previewBitmap = existingBitmap
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (existingEntry != null && pickedUri == null) "编辑「$word」图解" else "上传「$word」视觉图解",
                    color = palette.ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "粘贴图片",
                        color = palette.gold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.goldSoft)
                            .border(0.75.dp, palette.goldBorder, RoundedCornerShape(6.dp))
                            .clickable(enabled = !isSaving) { onPasteImageFromClipboard() }
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                    Text(
                        text = "相册选图",
                        color = palette.inkSec,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.subtle)
                            .border(0.75.dp, palette.border, RoundedCornerShape(6.dp))
                            .clickable(enabled = !isSaving) { onPickImage() }
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            // 预览图区
            val bmp = previewBitmap
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.subtle)
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    .clickable(enabled = !isSaving) { onPickImage() },
                contentAlignment = Alignment.Center
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "待上传预览",
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.High,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = "点击相册选图，或在下方点输入法「复制的图片」直贴",
                        color = palette.inkMuted,
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // 说明输入框 + 一键粘贴
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "场景图解说明（支持 **加粗** / ==高亮==）",
                    color = palette.inkSec,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.goldSoft)
                        .border(0.75.dp, palette.goldBorder, RoundedCornerShape(6.dp))
                        .clickable(enabled = !isSaving) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (clipText.isNotBlank()) {
                                onCaptionChange(clipText.trim())
                                Toast.makeText(context, "已粘贴剪贴板内容", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = "一键粘贴",
                        tint = palette.gold,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "一键粘贴",
                        color = palette.gold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            RichPasteCaptionField(
                value = captionDraft,
                onValueChange = onCaptionChange,
                enabled = !isSaving,
                autoFocusTick = autoFocusImePasteTick,
                palette = palette,
                onReceiveImageUri = onReceiveImeImageUri,
                modifier = Modifier.fillMaxWidth()
            )

            // 仅新上传/替换图片时提供可选关联家族变体
            if (pickedUri != null && variantCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.subtle)
                        .clickable(enabled = !isSaving) { onLinkVariantsChange(!linkVariants) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "同时关联家族树中的 $variantCount 个同根变体",
                        color = palette.inkSec,
                        fontSize = 12.sp
                    )
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (linkVariants) palette.ink else Color.Transparent)
                            .border(1.2.dp, if (linkVariants) palette.ink else palette.inkMuted, RoundedCornerShape(4.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (linkVariants) {
                            Text("✓", color = palette.pageBg, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isSaving
                ) {
                    Text("取消", color = palette.inkSec)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSaving) palette.inkMuted else palette.ink)
                        .clickable(enabled = !isSaving) { onSave() }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = palette.pageBg,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "压缩保存中...",
                            color = palette.pageBg,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Text(
                            text = if (pickedUri != null) "压缩并保存" else "保存文案",
                            color = palette.pageBg,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullScreenVisualPreviewDialog(
    bitmap: Bitmap,
    word: String,
    onDismiss: () -> Unit
) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    fun clampOffset(rawOffset: Offset, targetScale: Float): Offset {
        if (targetScale <= 1f || containerSize.width <= 0 || containerSize.height <= 0) {
            return Offset.Zero
        }
        val viewW = containerSize.width.toFloat()
        val viewH = containerSize.height.toFloat()
        val bmpW = bitmap.width.coerceAtLeast(1).toFloat()
        val bmpH = bitmap.height.coerceAtLeast(1).toFloat()
        val fitScale = minOf(viewW / bmpW, viewH / bmpH)
        val fittedW = bmpW * fitScale
        val fittedH = bmpH * fitScale
        val maxX = ((fittedW * targetScale - viewW) / 2f).coerceAtLeast(0f)
        val maxY = ((fittedH * targetScale - viewH) / 2f).coerceAtLeast(0f)
        return Offset(
            x = rawOffset.x.coerceIn(-maxX, maxX),
            y = rawOffset.y.coerceIn(-maxY, maxY)
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF5000000))
                .onSizeChanged { containerSize = it }
                .pointerInput(bitmap) {
                    detectTapGestures(
                        onTap = {
                            if (scale <= 1.05f) {
                                onDismiss()
                            }
                        },
                        onDoubleTap = { tapPos ->
                            if (scale > 1.15f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                val nextScale = 2.5f
                                val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                                val deltaFromCenter = tapPos - center
                                scale = nextScale
                                offset = clampOffset(-deltaFromCenter * (nextScale - 1f), nextScale)
                            }
                        }
                    )
                }
                .pointerInput(bitmap) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 5f)
                        scale = nextScale
                        offset = if (nextScale <= 1.01f) {
                            scale = 1f
                            Offset.Zero
                        } else {
                            clampOffset(offset + pan, nextScale)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            // 关键修复：fillMaxSize() + ContentScale.Fit + FilterQuality.High，首帧铺满全宽清晰等比放大
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "$word 大图预览",
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )

            if (scale > 1.05f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 18.dp)
                        .clip(CircleShape)
                        .background(Color(0x77000000))
                        .border(0.75.dp, Color(0x44FFFFFF), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1fx · 双击还原", scale),
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(0x55FFFFFF))
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭预览",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Text(
                text = if (scale > 1.05f) "单指拖动查看 · 双击还原" else "双指缩放 · 双击放大 · 轻点退出",
                color = Color(0x99FFFFFF),
                fontSize = 11.5.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 22.dp)
            )
        }
    }
}

/**
 * 显式向系统与第三方输入法声明支持图片富媒体输入的原生 EditText：
 * 唤醒小米/搜狗/百度/Gboard 键盘顶栏的「关联设备复制的图片」与剪贴板图片直贴按钮。
 */
private class ImagePasteEditText(context: Context) : AppCompatEditText(context) {
    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val baseIc = super.onCreateInputConnection(outAttrs) ?: return null
        EditorInfoCompat.setContentMimeTypes(
            outAttrs,
            arrayOf("image/*", "image/png", "image/jpeg", "image/webp", "image/gif", "image/avif")
        )
        return InputConnectionCompat.createWrapper(this, baseIc, outAttrs)
    }
}

@Composable
private fun RichPasteCaptionField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    autoFocusTick: Int,
    palette: WordSearchPalette,
    onReceiveImageUri: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestOnValueChange = rememberUpdatedState(onValueChange)
    val latestOnReceiveImageUri = rememberUpdatedState(onReceiveImageUri)
    var editTextRef by remember { mutableStateOf<ImagePasteEditText?>(null) }
    var isSyncingFromCompose by remember { mutableStateOf(false) }

    LaunchedEffect(autoFocusTick, editTextRef) {
        if (autoFocusTick > 0) {
            val et = editTextRef ?: return@LaunchedEffect
            delay(140L)
            et.requestFocus()
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.pageBg)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                ImagePasteEditText(ctx).apply {
                    background = null
                    setPadding(0, 0, 0, 0)
                    gravity = Gravity.TOP or Gravity.START
                    minLines = 3
                    maxLines = 6
                    isVerticalScrollBarEnabled = true
                    hint = "可点输入法上的「关联设备复制的图片」直贴图片；也可粘贴或输入 **加粗** / ==高亮== 说明..."
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    setTextColor(palette.ink.toArgb())
                    setHintTextColor(palette.inkMuted.toArgb())
                    setText(value)
                    setSelection(text?.length ?: 0)

                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                        override fun afterTextChanged(s: Editable?) {
                            if (!isSyncingFromCompose) {
                                latestOnValueChange.value(s?.toString().orEmpty())
                            }
                        }
                    })

                    ViewCompat.setOnReceiveContentListener(
                        this,
                        arrayOf("image/*", "image/png", "image/jpeg", "image/webp", "image/gif", "image/avif")
                    ) { _, payload ->
                        val split = payload.partition { clipItem -> clipItem.uri != null }
                        val uriPayload = split.first
                        val remainingText = split.second

                        if (uriPayload != null && uriPayload.clip.itemCount > 0) {
                            var imgUri: Uri? = null
                            for (idx in 0 until uriPayload.clip.itemCount) {
                                val candidate = uriPayload.clip.getItemAt(idx)?.uri
                                if (candidate != null) {
                                    imgUri = candidate
                                    break
                                }
                            }
                            if (imgUri != null) {
                                // 关键：在回调返回前同步锁住输入法授予的临时流句柄，防止异步前权限被系统回收
                                val desc = uriPayload.clip.description
                                val mimes = buildList {
                                    if (desc != null) {
                                        for (k in 0 until desc.mimeTypeCount) {
                                            val m = desc.getMimeType(k)
                                            if (m.startsWith("image/", ignoreCase = true)) add(m)
                                        }
                                    }
                                }
                                val lockedStream = VisualImageCodec.openImageStreamBestEffort(ctx, imgUri, mimes)
                                if (lockedStream != null) {
                                    scope.launch {
                                        val savedUri = VisualImageCodec.copyStreamToVerifiedTempUri(ctx, lockedStream)
                                        if (savedUri != null) {
                                            latestOnReceiveImageUri.value(savedUri)
                                        } else {
                                            Toast.makeText(ctx, "图片解码失败，请重试", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                } else {
                                    Toast.makeText(ctx, "无法读取该图片流，请重试", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        remainingText
                    }

                    editTextRef = this
                }
            },
            update = { et ->
                et.isEnabled = enabled
                et.setTextColor(palette.ink.toArgb())
                et.setHintTextColor(palette.inkMuted.toArgb())
                if (et.text?.toString() != value) {
                    isSyncingFromCompose = true
                    et.setText(value)
                    et.setSelection(value.length)
                    isSyncingFromCompose = false
                }
                editTextRef = et
            }
        )
    }
}
