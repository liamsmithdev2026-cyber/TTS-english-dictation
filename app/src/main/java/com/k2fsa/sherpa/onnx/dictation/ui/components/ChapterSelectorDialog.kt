package com.k2fsa.sherpa.onnx.dictation.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.model.ChapterInfo
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun ChapterSelectorDialog(
    chapters: List<ChapterInfo>,
    selectedChapterIds: Set<String>,
    chapterProgressMap: Map<String, Pair<Int, Int>> = emptyMap(),
    activeStatusLabel: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    val tempSelected = remember {
        mutableStateListOf<String>().apply { addAll(selectedChapterIds) }
    }
    val isDark = LocalAppColors.current.isDark

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "选择章节 / 单元",
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Row {
                    TextButton(onClick = {
                        tempSelected.clear()
                        tempSelected.addAll(chapters.map { it.id })
                    }) {
                        Text("全选", color = AccentOrange, fontSize = 13.sp)
                    }
                    TextButton(onClick = {
                        tempSelected.clear()
                    }) {
                        Text("清空", color = TextSecondary, fontSize = 13.sp)
                    }
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!activeStatusLabel.isNullOrBlank() && activeStatusLabel != "全部") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = if (isDark) Color(0xFF2B2214) else Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, AccentOrange.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "💡 顶部当前筛选为【$activeStatusLabel】；下方统计为各单元总未标熟余量，若勾选新单元后显示 0 词，请切换顶部筛选为【全部】或【未学习】。",
                            color = if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309),
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                items(chapters, key = { "${it.id}_${it.name}_${chapters.indexOf(it)}" }) { chapter ->
                    val chId = chapter.id ?: ""
                    val isChecked = tempSelected.contains(chId)

                    val progress = chapterProgressMap[chId] ?: chapterProgressMap[chapter.name]
                    val remaining = progress?.first ?: chapter.wordCount
                    val total = progress?.second ?: chapter.wordCount
                    val remainPct = if (total > 0) (remaining * 100f / total) else 0f
                    val isAllCompleted = (total > 0 && remaining == 0)

                    val completedBg = if (isDark) Color(0xFF064E3B).copy(alpha = 0.45f) else Color(0xFFECFDF5)
                    val completedBorder = if (isDark) Color(0xFF10B981).copy(alpha = 0.5f) else Color(0xFFA7F3D0)
                    val completedTextColor = if (isDark) Color(0xFF34D399) else Color(0xFF059669)

                    val rowBg = when {
                        isAllCompleted -> completedBg
                        isChecked -> CardHighlight
                        else -> Color.Transparent
                    }

                    val rowBorder = if (isAllCompleted) BorderStroke(1.dp, completedBorder) else null

                    val pctColor = when {
                        remainPct >= 75f -> Color(0xFFEF4444) // 红色
                        remainPct >= 50f -> Color(0xFFEC4899) // 粉红色
                        remainPct >= 25f -> Color(0xFFF97316) // 橙色
                        else -> Color(0xFF3B82F6)             // 蓝色
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .then(if (rowBorder != null) Modifier.border(rowBorder, RoundedCornerShape(8.dp)) else Modifier)
                            .background(rowBg)
                            .clickable {
                                if (isChecked) {
                                    tempSelected.remove(chId)
                                } else {
                                    tempSelected.add(chId)
                                }
                            }
                            .padding(vertical = 6.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    tempSelected.add(chId)
                                } else {
                                    tempSelected.remove(chId)
                                }
                            },
                            colors = CheckboxDefaults.colors(
                                checkedColor = if (isAllCompleted) completedTextColor else AccentOrange,
                                checkmarkColor = if (isAllCompleted) Color.White else DarkBackground,
                                uncheckedColor = if (isAllCompleted) completedTextColor.copy(alpha = 0.7f) else TextSecondary
                            )
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = chapter.name ?: "默认章节",
                                color = if (isAllCompleted) completedTextColor else TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = if (isAllCompleted) FontWeight.Bold else FontWeight.Medium
                            )
                            if (!isAllCompleted) {
                                Text(
                                    text = "${remaining}/${total} 词  (${String.format(Locale.US, "%.1f", remainPct)}%)",
                                    color = pctColor,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        if (isAllCompleted) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (isDark) Color(0xFF065F46) else Color(0xFFD1FAE5),
                                modifier = Modifier.padding(start = 6.dp)
                            ) {
                                Text(
                                    text = "✓ 已完成",
                                    color = completedTextColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(tempSelected.toSet()) },
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
            ) {
                Text("确定", color = DarkBackground, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = TextSecondary)
            }
        },
        containerColor = CardBackground
    )
}
