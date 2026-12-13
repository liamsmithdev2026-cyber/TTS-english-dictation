package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.engine.DatabasePosNormalizer
import com.k2fsa.sherpa.onnx.dictation.engine.DualTrackQuizEngine
import com.k2fsa.sherpa.onnx.dictation.model.ChapterInfo
import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.WordListFilterState
import com.k2fsa.sherpa.onnx.dictation.model.WordListFilterStateStore
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import java.util.Locale
import java.util.UUID

private data class WProxyPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceSec: Color,
    val border: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val gold: Color,
    val goldSoft: Color,
    val goldBorder: Color,
    val green: Color,
    val greenSoft: Color,
    val greenBorder: Color,
    val primaryBtnBg: Color,
    val primaryBtnInk: Color
)

@Composable
private fun rememberWProxyPalette(): WProxyPalette {
    val isDark = LocalAppColors.current.isDark
    return remember(isDark) {
        if (isDark) {
            WProxyPalette(
                isDark = true,
                bg = Color(0xFF121210),
                surface = Color(0xFF1A1917),
                surfaceSec = Color(0xFF24221F),
                border = Color(0xFF2D2B27),
                inkPrimary = Color(0xFFF2EFE9),
                inkSecondary = Color(0xFF9E9A92),
                inkMuted = Color(0xFF66625C),
                gold = Color(0xFFD4A045),
                goldSoft = Color(0xFF2A2318),
                goldBorder = Color(0xFF4F3F23),
                green = Color(0xFF4E9A74),
                greenSoft = Color(0xFF1B2B22),
                greenBorder = Color(0xFF2C4A3A),
                primaryBtnBg = Color(0xFFD4A045),
                primaryBtnInk = Color(0xFF121210)
            )
        } else {
            WProxyPalette(
                isDark = false,
                bg = Color(0xFFFAF8F3),
                surface = Color(0xFFFFFFFF),
                surfaceSec = Color(0xFFF2EDE2),
                border = Color(0xFFE6E1D6),
                inkPrimary = Color(0xFF1D1B18),
                inkSecondary = Color(0xFF5C554C),
                inkMuted = Color(0xFF9A9082),
                gold = Color(0xFFB9862A),
                goldSoft = Color(0xFFFAF3E3),
                goldBorder = Color(0xFFDFC592),
                green = Color(0xFF1E6B35),
                greenSoft = Color(0xFFE6F4EA),
                greenBorder = Color(0xFFC6E4CE),
                primaryBtnBg = Color(0xFF1D1B18),
                primaryBtnInk = Color(0xFFFAF8F3)
            )
        }
    }
}

/**
 * 独立「W 轨代刷词书」选词页
 * - 直接同步并读写当前词书 W 轨未标熟词条与 seqCorrectStreak（绝不复制词库、绝不触碰 R 轨）
 * - 默认筛选「未满 M 次 (可代刷)」，支持单元多选与中途退出后的「续刷汉译英」
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WProxyWordbookScreen(
    wordbook: Wordbook,
    allWords: List<WordItem>,
    targetStreak: Int,
    playingWordId: String?,
    onSpeak: (WordItem) -> Unit,
    onBack: () -> Unit,
    onStartStage1Proxy: (String, List<WordItem>) -> Unit,
    onStartStage2Proxy: (List<WordItem>) -> Unit
) {
    val context = LocalContext.current
    val palette = rememberWProxyPalette()
    val effectiveM = targetStreak.coerceIn(2, 3)

    val allWriteUnmastered = remember(allWords) {
        DualTrackQuizEngine.getWriteUnmasteredWords(allWords)
    }

    val writeChapters = remember(wordbook.chapters, allWriteUnmastered) {
        val result = mutableListOf<ChapterInfo>()
        val seenIds = mutableSetOf<String>()
        val seenNames = mutableSetOf<String>()
        val byId = allWriteUnmastered.groupBy { it.chapterId }
        val byName = allWriteUnmastered.groupBy { it.chapterName.trim() }

        for (ch in wordbook.chapters) {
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
        for (w in allWriteUnmastered) {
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

    val chapterCodeMap = remember(writeChapters) {
        val byId = mutableMapOf<String, String>()
        val byName = mutableMapOf<String, String>()
        writeChapters.forEachIndexed { idx, ch ->
            val code = "U" + String.format(Locale.US, "%02d", idx + 1)
            byId[ch.id] = code
            byName[ch.name.trim()] = code
        }
        byId to byName
    }

    val filterKey = remember(wordbook.id) { "${wordbook.id}_W_PROXY" }
    var selectedChapterIds by remember(filterKey) {
        mutableStateOf(WordListFilterStateStore.getFilterState(context, filterKey).selectedChapterIds)
    }

    LaunchedEffect(writeChapters, selectedChapterIds) {
        if (selectedChapterIds.isNotEmpty() && writeChapters.isNotEmpty()) {
            val validIds = writeChapters.map { it.id }.toSet()
            val cleaned = selectedChapterIds.intersect(validIds)
            if (cleaned != selectedChapterIds) {
                selectedChapterIds = cleaned
            }
        }
    }

    LaunchedEffect(selectedChapterIds, filterKey) {
        WordListFilterStateStore.saveFilterState(
            context,
            filterKey,
            WordListFilterState(selectedChapterIds = selectedChapterIds)
        )
    }

    var isUnitPickerOpen by remember { mutableStateOf(false) }
    var selectedFilter by remember(wordbook.id) { mutableIntStateOf(1) } // 0: 全部未标熟, 1: 未满M次(默认), 2: 满M次

    val selectedChapterNames = remember(selectedChapterIds, writeChapters) {
        writeChapters.filter { selectedChapterIds.contains(it.id) }.map { it.name.trim() }.toSet()
    }

    val unitScopedUnmastered = remember(allWriteUnmastered, selectedChapterIds, selectedChapterNames) {
        if (selectedChapterIds.isEmpty()) {
            allWriteUnmastered
        } else {
            allWriteUnmastered.filter { w ->
                selectedChapterIds.contains(w.chapterId) ||
                    (w.chapterName.isNotBlank() && selectedChapterNames.contains(w.chapterName.trim()))
            }
        }
    }

    val unitScopedNeed = remember(unitScopedUnmastered, effectiveM) {
        DualTrackQuizEngine.getWriteProxyNeedWords(unitScopedUnmastered, effectiveM)
    }
    val unitScopedReady = remember(unitScopedUnmastered, effectiveM) {
        DualTrackQuizEngine.getWriteProxyReadyFinalWords(unitScopedUnmastered, effectiveM)
    }
    val unitScopedPendingStage2 = remember(unitScopedNeed) {
        unitScopedNeed.filter { it.wProxyStage1Done }
    }
    val allPendingStage2 = remember(allWriteUnmastered, effectiveM) {
        DualTrackQuizEngine.getWriteProxyPendingStage2Words(allWriteUnmastered, effectiveM)
    }

    val displayedWords = when (selectedFilter) {
        0 -> unitScopedUnmastered
        1 -> unitScopedNeed
        else -> unitScopedReady
    }

    val launchableStage1Words = remember(unitScopedNeed) {
        unitScopedNeed.filter { !it.wProxyStage1Done }
    }

    val unitFilterLabel = remember(selectedChapterIds, writeChapters, unitScopedUnmastered.size) {
        when {
            writeChapters.isEmpty() || selectedChapterIds.isEmpty() ->
                "全部单元 · ${unitScopedUnmastered.size} 词"
            selectedChapterIds.size == 1 -> {
                val ch = writeChapters.firstOrNull { selectedChapterIds.contains(it.id) }
                val shortName = ch?.name?.trim()?.take(10) ?: "已选 1 单元"
                "$shortName · ${unitScopedUnmastered.size} 词"
            }
            else -> "已选 ${selectedChapterIds.size} 单元 · ${unitScopedUnmastered.size} 词"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. 顶栏
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bg)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                                .background(palette.surface)
                                .border(1.dp, palette.border, CircleShape)
                                .clickable { onBack() },
                            contentAlignment = Alignment.Center
                        ) {
                            WProxyBackIcon(color = palette.inkPrimary)
                        }
                        Text(
                            text = wordbook.title.ifBlank { "当前词书" },
                            color = palette.inkPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.goldSoft)
                                .border(1.dp, palette.goldBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "W · 阅读代刷",
                                color = palette.gold,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "同步听写库 ${allWriteUnmastered.size} 词",
                        color = palette.inkMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1
                    )
                }

                // 2. 状态筛选胶囊行
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    WProxyFilterPill(
                        text = "全部未标熟 ${unitScopedUnmastered.size}",
                        selected = selectedFilter == 0,
                        isGreenAccent = false,
                        palette = palette,
                        onClick = { selectedFilter = 0 }
                    )
                    WProxyFilterPill(
                        text = "未满${effectiveM}次 (可代刷) ${unitScopedNeed.size}",
                        selected = selectedFilter == 1,
                        isGreenAccent = false,
                        palette = palette,
                        onClick = { selectedFilter = 1 }
                    )
                    WProxyFilterPill(
                        text = "满${effectiveM}次 (去听写终检) ${unitScopedReady.size}",
                        selected = selectedFilter == 2,
                        isGreenAccent = true,
                        palette = palette,
                        onClick = { selectedFilter = 2 }
                    )
                }

                // 3. 单元多选器 + 续刷汉译英按钮行
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.goldSoft)
                            .border(1.dp, palette.goldBorder, CircleShape)
                            .clickable { isUnitPickerOpen = !isUnitPickerOpen }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        WProxyLinesIcon(color = palette.gold)
                        Text(
                            text = unitFilterLabel,
                            color = palette.gold,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isUnitPickerOpen) "▴" else "▾",
                            color = palette.gold,
                            fontSize = 11.sp
                        )
                    }

                    val hasResume = allPendingStage2.isNotEmpty()
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.surface)
                            .border(
                                1.dp,
                                if (hasResume) palette.goldBorder else palette.border,
                                CircleShape
                            )
                            .alpha(if (hasResume) 1f else 0.55f)
                            .clickable {
                                if (hasResume) {
                                    onStartStage2Proxy(allPendingStage2)
                                } else {
                                    Toast.makeText(context, "暂无待清汉译英，请先点击下方开始阅读代刷", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        WProxyShuffleIcon(color = if (hasResume) palette.gold else palette.inkMuted)
                        Text(
                            text = "续刷汉译英 (${allPendingStage2.size})",
                            color = if (hasResume) palette.gold else palette.inkMuted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = palette.border)

            // 可展开单元多选矩阵
            AnimatedVisibility(
                visible = isUnitPickerOpen && writeChapters.isNotEmpty(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface)
                        .border(1.dp, palette.border)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (selectedChapterIds.isEmpty()) {
                                "未限制单元（默认全部 ${writeChapters.size} 个单元）"
                            } else {
                                "已勾选 ${selectedChapterIds.size} / ${writeChapters.size} 个单元"
                            },
                            color = palette.inkSecondary,
                            fontSize = 11.5.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "全选",
                                color = palette.gold,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    selectedChapterIds = writeChapters.map { it.id }.toSet()
                                }
                            )
                            Text(
                                text = "仅未满",
                                color = palette.gold,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    val unfinished = writeChapters.filter { ch ->
                                        allWriteUnmastered.any { w ->
                                            (w.chapterId == ch.id || w.chapterName.trim() == ch.name.trim()) &&
                                                !DualTrackQuizEngine.isWriteReadyForFinalCheck(w, effectiveM)
                                        }
                                    }.map { it.id }.toSet()
                                    selectedChapterIds = unfinished
                                }
                            )
                            Text(
                                text = "清空",
                                color = palette.inkMuted,
                                fontSize = 11.5.sp,
                                modifier = Modifier.clickable { selectedChapterIds = emptySet() }
                            )
                        }
                    }

                    val rows = writeChapters.chunked(4)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowItems.forEach { ch ->
                                    val isSel = selectedChapterIds.contains(ch.id)
                                    val code = chapterCodeMap.first[ch.id] ?: "U"
                                    val chWords = allWriteUnmastered.filter {
                                        it.chapterId == ch.id || it.chapterName.trim() == ch.name.trim()
                                    }
                                    val needCnt = chWords.count {
                                        !DualTrackQuizEngine.isWriteReadyForFinalCheck(it, effectiveM)
                                    }
                                    val doneRatio = if (chWords.isEmpty()) 1f else {
                                        ((chWords.size - needCnt).toFloat() / chWords.size).coerceIn(0f, 1f)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSel) palette.inkPrimary else palette.bg)
                                            .border(
                                                1.dp,
                                                if (isSel) palette.inkPrimary else palette.border,
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                selectedChapterIds = if (isSel) {
                                                    selectedChapterIds - ch.id
                                                } else {
                                                    selectedChapterIds + ch.id
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = code,
                                                color = if (isSel) palette.bg else palette.inkPrimary,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(
                                                text = if (needCnt == 0) "已满" else "余$needCnt",
                                                color = if (isSel) palette.bg.copy(alpha = 0.78f) else palette.inkMuted,
                                                fontSize = 9.5.sp,
                                                style = TextStyle(fontFeatureSettings = "tnum")
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                                .height(2.dp)
                                                .background(
                                                    if (isSel) palette.bg.copy(alpha = 0.25f) else palette.border
                                                )
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(doneRatio)
                                                    .fillMaxHeight()
                                                    .background(if (needCnt == 0) palette.green else palette.gold)
                                            )
                                        }
                                    }
                                }
                                repeat(4 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(palette.surfaceSec)
                            .clickable { isUnitPickerOpen = false },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "完成选单元",
                            color = palette.inkPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // 规则提示横幅
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.goldSoft)
                    .border(1.dp, palette.goldBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "每刷完 1 轮「英译汉 → 汉译英」，右侧圆点 +1；满 ${effectiveM}/${effectiveM} 自动流转至听写页「熟词终检」",
                    color = palette.gold,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp
                )
            }

            // 词条列表
            if (displayedWords.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when (selectedFilter) {
                            1 -> "所选范围内暂无未满 ${effectiveM} 次的 W 轨词条"
                            2 -> "所选范围内暂无满 ${effectiveM} 次待听写终检词条"
                            else -> "当前词书 W 轨未标熟词条为空"
                        },
                        color = palette.inkMuted,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(items = displayedWords, key = { it.id }) { item ->
                        val unitCode = chapterCodeMap.first[item.chapterId]
                            ?: chapterCodeMap.second[item.chapterName.trim()]
                            ?: ""
                        WProxyWordRow(
                            wordItem = item,
                            unitCode = unitCode,
                            targetStreak = effectiveM,
                            isPlaying = playingWordId == item.id,
                            palette = palette,
                            onSpeak = { onSpeak(item) }
                        )
                    }
                }
            }
        }

        // 底部固定操作栏
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(palette.bg)
                .navigationBarsPadding()
        ) {
            HorizontalDivider(thickness = 1.dp, color = palette.border)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                val canStartStage1 = launchableStage1Words.isNotEmpty()
                val canResumeUnitStage2 = !canStartStage1 && unitScopedPendingStage2.isNotEmpty()
                val enabled = canStartStage1 || canResumeUnitStage2
                val ctaLabel = when {
                    canStartStage1 -> "开始阅读代刷（英译汉 → 汉译英）· ${launchableStage1Words.size} 词"
                    canResumeUnitStage2 -> "续刷当前单元汉译英 (${unitScopedPendingStage2.size} 词)"
                    else -> "所选单元均已满 $effectiveM/$effectiveM · 请去听写终检"
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .alpha(if (enabled) 1f else 0.42f)
                        .clip(CircleShape)
                        .background(palette.primaryBtnBg)
                        .clickable(enabled = enabled) {
                            if (canStartStage1) {
                                val titlePrefix = when {
                                    selectedChapterIds.isEmpty() -> "全部单元"
                                    selectedChapterIds.size == 1 -> writeChapters.firstOrNull { selectedChapterIds.contains(it.id) }?.name ?: "已选单元"
                                    else -> "已选 ${selectedChapterIds.size} 单元"
                                }
                                onStartStage1Proxy("$titlePrefix · W代刷", launchableStage1Words)
                            } else {
                                onStartStage2Proxy(unitScopedPendingStage2)
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)
                ) {
                    WProxyBoltIcon(color = palette.primaryBtnInk)
                    Text(
                        text = ctaLabel,
                        color = palette.primaryBtnInk,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WProxyWordRow(
    wordItem: WordItem,
    unitCode: String,
    targetStreak: Int,
    isPlaying: Boolean,
    palette: WProxyPalette,
    onSpeak: () -> Unit
) {
    val streak = DualTrackQuizEngine.getEffectiveWriteStreak(wordItem)
    val isReadyForFinal = DualTrackQuizEngine.isWriteReadyForFinalCheck(wordItem, targetStreak)
    val remainingRounds = (targetStreak - streak).coerceAtLeast(0)

    val posSegments = remember(wordItem.word, wordItem.meaning, wordItem.pos, wordItem.partOfSpeech) {
        DatabasePosNormalizer.extractPosSegments(
            word = wordItem.word.trim(),
            rawPos = wordItem.pos.ifBlank { wordItem.partOfSpeech },
            rawMeaning = wordItem.meaning
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSpeak() }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = wordItem.word.trim(),
                    color = if (isPlaying) palette.gold else palette.inkPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 22.sp
                )
                val phoneticText = wordItem.phonetic.trim()
                if (phoneticText.isNotBlank()) {
                    val formattedIpa = if (phoneticText.startsWith("[") && phoneticText.endsWith("]")) {
                        phoneticText
                    } else {
                        "[$phoneticText]"
                    }
                    Text(
                        text = formattedIpa,
                        fontFamily = FontFamily.Monospace,
                        color = palette.inkMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
                if (unitCode.isNotBlank()) {
                    Text(
                        text = unitCode,
                        fontFamily = FontFamily.Monospace,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        color = palette.inkMuted,
                        fontSize = 10.sp,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }

                // 状态小标签：可去听写终检 / 待汉译英 / 还差 X 轮
                if (isReadyForFinal) {
                    WProxyStatusChip(
                        text = "可去听写终检",
                        bg = palette.greenSoft,
                        border = palette.greenBorder,
                        fg = palette.green,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                } else {
                    if (wordItem.wProxyStage1Done) {
                        WProxyStatusChip(
                            text = "待汉译英",
                            bg = palette.goldSoft,
                            border = palette.goldBorder,
                            fg = palette.gold,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                    }
                    WProxyStatusChip(
                        text = "还差 $remainingRounds 轮",
                        bg = palette.goldSoft,
                        border = palette.goldBorder,
                        fg = palette.gold,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            }

            if (posSegments.any { it.pos.isNotBlank() || it.meaning.isNotBlank() }) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    posSegments.forEach { seg ->
                        if (seg.pos.isNotBlank() || seg.meaning.isNotBlank()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                if (seg.pos.isNotBlank()) {
                                    seg.pos.split("/").filter { it.isNotBlank() }.forEach { singlePos ->
                                        val (bg, fg) = wProxyPosPillColors(singlePos, palette.isDark)
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.CenterVertically)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(bg)
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = singlePos,
                                                fontFamily = FontFamily.Monospace,
                                                color = fg,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                if (seg.meaning.isNotBlank()) {
                                    Text(
                                        text = seg.meaning,
                                        color = palette.inkSecondary,
                                        fontSize = 13.5.sp,
                                        lineHeight = 19.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 右侧实时顺序圆点 (与听写词表完全同源同步) + 喇叭按钮
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (dotIdx in 1..targetStreak) {
                    val fillColor = when {
                        isReadyForFinal -> palette.green
                        streak >= dotIdx -> palette.gold
                        else -> null
                    }
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(fillColor ?: Color.Transparent)
                            .border(
                                width = if (fillColor == null) 1.2.dp else 0.dp,
                                color = fillColor ?: palette.border,
                                shape = CircleShape
                            )
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (isPlaying) palette.goldSoft else Color.Transparent)
                    .border(
                        1.dp,
                        if (isPlaying) palette.gold else Color.Transparent,
                        CircleShape
                    )
                    .clickable { onSpeak() },
                contentAlignment = Alignment.Center
            ) {
                if (isPlaying) {
                    WProxySpeakingWave(color = palette.gold)
                } else {
                    WProxySpeakerIcon(color = palette.inkMuted)
                }
            }
        }
    }
    HorizontalDivider(thickness = 1.dp, color = palette.border)
}

@Composable
private fun WProxyFilterPill(
    text: String,
    selected: Boolean,
    isGreenAccent: Boolean,
    palette: WProxyPalette,
    onClick: () -> Unit
) {
    val bg = when {
        selected -> palette.inkPrimary
        isGreenAccent -> palette.greenSoft
        else -> palette.surfaceSec
    }
    val fg = when {
        selected -> palette.bg
        isGreenAccent -> palette.green
        else -> palette.inkSecondary
    }
    val border = when {
        selected -> palette.inkPrimary
        isGreenAccent -> palette.greenBorder
        else -> palette.border
    }

    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 11.5.sp,
            fontWeight = if (selected || isGreenAccent) FontWeight.Bold else FontWeight.Medium,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
    }
}

@Composable
private fun WProxyStatusChip(
    text: String,
    bg: Color,
    border: Color,
    fg: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
    }
}

private fun wProxyPosPillColors(posTag: String, isDark: Boolean): Pair<Color, Color> {
    val p = posTag.trim().lowercase()
    return when {
        p.contains("phr") -> if (isDark) Color(0xFF271E29) to Color(0xFFBC8CC2) else Color(0xFFF3ECF4) to Color(0xFF764B7A)
        p.contains("adj") || p == "a." -> if (isDark) Color(0xFF1B2330) to Color(0xFF7FA3D6) else Color(0xFFEAF0F8) to Color(0xFF3A5A8C)
        p.contains("adv") || p == "ad." -> if (isDark) Color(0xFF2B2418) to Color(0xFFD8AC5E) else Color(0xFFF7F0E1) to Color(0xFF9A6B1F)
        p.startsWith("v") || p == "aux." -> if (isDark) Color(0xFF192922) to Color(0xFF6BB892) else Color(0xFFE8F3EE) to Color(0xFF2D6A4F)
        p == "n." -> if (isDark) Color(0xFF2D1D1B) to Color(0xFFE08275) else Color(0xFFF8ECEA) to Color(0xFFB24A3B)
        else -> if (isDark) Color(0xFF271E29) to Color(0xFFBC8CC2) else Color(0xFFF3ECF4) to Color(0xFF764B7A)
    }
}

@Composable
private fun WProxyBackIcon(color: Color, size: Dp = 15.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.75.dp.toPx()
        val p = Path().apply {
            moveTo(this@Canvas.size.width * 0.64f, this@Canvas.size.height * 0.22f)
            lineTo(this@Canvas.size.width * 0.34f, this@Canvas.size.height * 0.50f)
            lineTo(this@Canvas.size.width * 0.64f, this@Canvas.size.height * 0.78f)
        }
        drawPath(p, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun WProxyLinesIcon(color: Color) {
    Canvas(modifier = Modifier.size(12.dp)) {
        val sw = 1.6.dp.toPx()
        drawLine(color, Offset(size.width * 0.14f, size.height * 0.25f), Offset(size.width * 0.86f, size.height * 0.25f), sw, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.26f, size.height * 0.50f), Offset(size.width * 0.74f, size.height * 0.50f), sw, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.38f, size.height * 0.75f), Offset(size.width * 0.62f, size.height * 0.75f), sw, StrokeCap.Round)
    }
}

@Composable
private fun WProxyShuffleIcon(color: Color) {
    Canvas(modifier = Modifier.size(13.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        val p = Path().apply {
            moveTo(w * 0.14f, h * 0.84f)
            lineTo(w * 0.86f, h * 0.14f)
            moveTo(w * 0.65f, h * 0.14f)
            lineTo(w * 0.86f, h * 0.14f)
            lineTo(w * 0.86f, h * 0.35f)
            moveTo(w * 0.14f, h * 0.16f)
            lineTo(w * 0.37f, h * 0.38f)
            moveTo(w * 0.62f, h * 0.63f)
            lineTo(w * 0.86f, h * 0.86f)
            moveTo(w * 0.86f, h * 0.65f)
            lineTo(w * 0.86f, h * 0.86f)
            lineTo(w * 0.65f, h * 0.86f)
        }
        drawPath(p, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun WProxyBoltIcon(color: Color) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val w = size.width
        val h = size.height
        val p = Path().apply {
            moveTo(w * 0.56f, h * 0.08f)
            lineTo(w * 0.22f, h * 0.56f)
            lineTo(w * 0.48f, h * 0.56f)
            lineTo(w * 0.44f, h * 0.92f)
            lineTo(w * 0.78f, h * 0.44f)
            lineTo(w * 0.52f, h * 0.44f)
            close()
        }
        drawPath(p, color = color)
    }
}

@Composable
private fun WProxySpeakerIcon(color: Color) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        val p = Path().apply {
            moveTo(w * 0.46f, h * 0.21f)
            lineTo(w * 0.25f, h * 0.38f)
            lineTo(w * 0.08f, h * 0.38f)
            lineTo(w * 0.08f, h * 0.62f)
            lineTo(w * 0.25f, h * 0.62f)
            lineTo(w * 0.46f, h * 0.79f)
            close()
        }
        drawPath(p, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawArc(
            color = color,
            startAngle = -45f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(w * 0.45f, h * 0.28f),
            size = androidx.compose.ui.geometry.Size(w * 0.36f, h * 0.44f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun WProxySpeakingWave(color: Color) {
    val transition = rememberInfiniteTransition(label = "w_proxy_wave")
    val h1 by transition.animateFloat(
        initialValue = 0.32f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "wh1"
    )
    val h2 by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "wh2"
    )
    val h3 by transition.animateFloat(
        initialValue = 0.48f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "wh3"
    )
    Row(
        modifier = Modifier.height(12.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(modifier = Modifier.width(2.dp).height((12 * h1).dp).clip(CircleShape).background(color))
        Box(modifier = Modifier.width(2.dp).height((12 * h2).dp).clip(CircleShape).background(color))
        Box(modifier = Modifier.width(2.dp).height((12 * h3).dp).clip(CircleShape).background(color))
    }
}
