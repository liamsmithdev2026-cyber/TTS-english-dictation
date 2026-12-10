package com.k2fsa.sherpa.onnx.dictation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.k2fsa.sherpa.onnx.dictation.model.ErrorBatchRecord
import com.k2fsa.sherpa.onnx.dictation.ui.theme.AccentOrange
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardBorder
import com.k2fsa.sherpa.onnx.dictation.ui.theme.CardHighlight
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DarkBackground
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextMuted
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextPrimary
import com.k2fsa.sherpa.onnx.dictation.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayReviewBatchSheet(
    todayBatches: List<ErrorBatchRecord>,
    onDismiss: () -> Unit,
    onStartReview: (selectedWords: List<String>, selectedBatchIds: Set<String>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // 默认全选所有今日批次
    var selectedBatchIds by remember(todayBatches) {
        mutableStateOf(todayBatches.map { it.id }.toSet())
    }

    // 汇总去重后的所有待复习单词
    val combinedWords = remember(selectedBatchIds, todayBatches) {
        val words = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        todayBatches.filter { selectedBatchIds.contains(it.id) }.forEach { b ->
            b.errorWords.forEach { w ->
                if (seen.add(w.lowercase())) {
                    words.add(w)
                }
            }
        }
        words
    }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val isDark = LocalAppColors.current.isDark
    val sheetContainerColor = if (isDark) Color(0xFF1B1D2C) else Color(0xFFFAF7F2)
    val cardBg = if (isDark) Color(0xFF161824) else Color.White
    val cardSelectedBg = if (isDark) Color(0xFF222638) else Color(0xFFFFF9ED)
    val cardBorderNormal = if (isDark) CardBorder else Color(0xFFEDE5DA)
    val cardBorderSelected = if (isDark) AccentOrange else Color(0xFFC08A3E)
    val actionBtnBg = if (isDark) CardHighlight else Color.White
    val actionBtnBorder = if (isDark) CardBorder else Color(0xFFEDE5DA)
    val accentColor = if (isDark) AccentOrange else Color(0xFFC08A3E)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetContainerColor,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.75f)
                .padding(20.dp)
        ) {
            // 标题栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "选择今日复习范围",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "共 ${todayBatches.size} 批错题",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 顶部两个快捷操作胶囊按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // [⚡ 只听写最后一次]
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(actionBtnBg)
                        .border(1.dp, actionBtnBorder, RoundedCornerShape(12.dp))
                        .clickable {
                            val latest = todayBatches.maxByOrNull { it.timestamp }
                            selectedBatchIds = if (latest != null) setOf(latest.id) else emptySet()
                        }
                        .padding(vertical = 10.dp, horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "⚡ 只听写最后一次",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // [☑️ 全选今日所有错题]
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(actionBtnBg)
                        .border(1.dp, actionBtnBorder, RoundedCornerShape(12.dp))
                        .clickable {
                            selectedBatchIds = todayBatches.map { it.id }.toSet()
                        }
                        .padding(vertical = 10.dp, horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "☑️ 全选今日所有错题",
                        color = accentColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = cardBorderNormal, thickness = 0.8.dp)
            Spacer(modifier = Modifier.height(8.dp))

            // 中部列表：展示今日每一次听写上传的错题批次卡片
            if (todayBatches.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "今天还没有产生错题批次哦~",
                        color = TextSecondary,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(todayBatches, key = { it.id }) { batch ->
                        val isChecked = selectedBatchIds.contains(batch.id)
                        val timeStr = timeFormat.format(Date(batch.timestamp))

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedBatchIds = if (isChecked) {
                                        selectedBatchIds - batch.id
                                    } else {
                                        selectedBatchIds + batch.id
                                    }
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isChecked) cardSelectedBg else cardBg,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isChecked) cardBorderSelected else cardBorderNormal
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedBatchIds = if (checked) {
                                            selectedBatchIds + batch.id
                                        } else {
                                            selectedBatchIds - batch.id
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = accentColor,
                                        uncheckedColor = TextMuted,
                                        checkmarkColor = if (isDark) DarkBackground else Color.White
                                    )
                                )

                                Spacer(modifier = Modifier.width(6.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "今日第 ${batch.batchIndexToday} 次错题 ($timeStr)",
                                            color = TextPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )

                                        Text(
                                            text = "${batch.errorWords.size} 词",
                                            color = accentColor,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    // 单词略缩预览
                                    val previewWords = batch.errorWords.take(4).joinToString(", ") +
                                            if (batch.errorWords.size > 4) "..." else ""
                                    Text(
                                        text = previewWords,
                                        color = TextSecondary,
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

            Spacer(modifier = Modifier.height(14.dp))

            // 底部大按钮：开始复习已选错题
            Button(
                onClick = {
                    onStartReview(combinedWords, selectedBatchIds)
                },
                enabled = combinedWords.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    disabledContainerColor = cardBorderNormal
                )
            ) {
                Text(
                    text = "开始复习已选错题 (共 ${combinedWords.size} 词)",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
