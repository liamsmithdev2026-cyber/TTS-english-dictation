package com.k2fsa.sherpa.onnx.dictation.ui.screens.grammar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.k2fsa.sherpa.onnx.dictation.ui.theme.LocalAppColors

internal data class GrammarPalette(
    val isDark: Boolean,
    val appBg: Color,
    val headerBg: Color,
    val cardBg: Color,
    val cardSubtleBg: Color,
    val borderLight: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val indigo: Color,
    val indigoLight: Color,
    val cyan: Color,
    val cyanLight: Color,
    val emerald: Color,
    val emeraldLight: Color,
    val amber: Color,
    val amberLight: Color,
    val rose: Color,
    val roseLight: Color,
    val stageBgStops: List<Color>,
    val stageCanvasBg: Color,
    val stageGridLine: Color,
    val stageAxisLine: Color,
    val stageTitleStops: List<Color>,
    val formulaBgStart: Color,
    val formulaBgEnd: Color,
    val formulaText: Color,
    val markerBg: Color,
    val markerBorder: Color,
    val markerText: Color
)

@Composable
internal fun rememberGrammarPalette(): GrammarPalette {
    val isDark = LocalAppColors.current.isDark
    return remember(isDark) {
        if (isDark) {
            GrammarPalette(
                isDark = true,
                appBg = Color(0xFF0F131C),
                headerBg = Color(0xFF151B28),
                cardBg = Color(0xFF182030),
                cardSubtleBg = Color(0xFF1E283B),
                borderLight = Color(0xFF2B3750),
                textPrimary = Color(0xFFF1F5F9),
                textSecondary = Color(0xFF94A3B8),
                textMuted = Color(0xFF64748B),
                indigo = Color(0xFF818CF8),
                indigoLight = Color(0xFF23284A),
                cyan = Color(0xFF22D3EE),
                cyanLight = Color(0xFF132E3B),
                emerald = Color(0xFF34D399),
                emeraldLight = Color(0xFF123027),
                amber = Color(0xFFFBBF24),
                amberLight = Color(0xFF332613),
                rose = Color(0xFFFB7185),
                roseLight = Color(0xFF361923),
                stageBgStops = listOf(Color(0xFF1A2236), Color(0xFF16263A), Color(0xFF132A2A)),
                stageCanvasBg = Color(0xCC111827),
                stageGridLine = Color(0xFF28354D),
                stageAxisLine = Color(0xFF64748B),
                stageTitleStops = listOf(Color(0xFFC7D2FE), Color(0xFF38BDF8)),
                formulaBgStart = Color(0xFF23284A),
                formulaBgEnd = Color(0xFF163144),
                formulaText = Color(0xFFA5B4FC),
                markerBg = Color(0xFF132C3E),
                markerBorder = Color(0xFF1E4E6D),
                markerText = Color(0xFF7DD3FC)
            )
        } else {
            GrammarPalette(
                isDark = false,
                appBg = Color(0xFFF5F7FA),
                headerBg = Color(0xF2FFFFFF),
                cardBg = Color(0xFFFFFFFF),
                cardSubtleBg = Color(0xFFF8FAFC),
                borderLight = Color(0xE6E2E8F0),
                textPrimary = Color(0xFF1E293B),
                textSecondary = Color(0xFF64748B),
                textMuted = Color(0xFF94A3B8),
                indigo = Color(0xFF4F46E5),
                indigoLight = Color(0xFFEEF2FF),
                cyan = Color(0xFF06B6D4),
                cyanLight = Color(0xFFECFEFF),
                emerald = Color(0xFF10B981),
                emeraldLight = Color(0xFFECFDF5),
                amber = Color(0xFFF59E0B),
                amberLight = Color(0xFFFFFBEB),
                rose = Color(0xFFF43F5E),
                roseLight = Color(0xFFFFF1F2),
                stageBgStops = listOf(Color(0xFFFFFFFF), Color(0xFFF0F6FF), Color(0xFFECFDF5)),
                stageCanvasBg = Color(0xB8FFFFFF),
                stageGridLine = Color(0xB3E2E8F0),
                stageAxisLine = Color(0xFF94A3B8),
                stageTitleStops = listOf(Color(0xFF312E81), Color(0xFF0284C7)),
                formulaBgStart = Color(0xFFEEF2FF),
                formulaBgEnd = Color(0xFFE0F2FE),
                formulaText = Color(0xFF3730A3),
                markerBg = Color(0xFFF0F9FF),
                markerBorder = Color(0xFFBAE6FD),
                markerText = Color(0xFF0369A1)
            )
        }
    }
}

internal enum class GrammarTenseId {
    PRESENT_PERFECT_CONTINUOUS,
    PAST_PERFECT_CONTINUOUS,
    FUTURE_PERFECT_CONTINUOUS,
    PRESENT_PERFECT,
    PAST_PERFECT,
    FUTURE_PERFECT,
    PRESENT_CONTINUOUS,
    PAST_CONTINUOUS,
    FUTURE_CONTINUOUS,
    SIMPLE_PRESENT,
    SIMPLE_PAST,
    SIMPLE_FUTURE,
    PAST_FUTURE
}

/**
 * 例句片段：prefix + highlight(核心动词高亮) + suffix，拼合即完整可朗读英文句
 */
internal data class GrammarExample(
    val prefix: String,
    val highlight: String,
    val suffix: String,
    val cn: String
) {
    val fullEnglish: String get() = "$prefix$highlight$suffix"
}

internal data class GrammarTenseSpec(
    val id: GrammarTenseId,
    val nameCn: String,
    val nameEn: String,
    val aspectTag: String,
    val formula: String,
    val usage: String,
    val markers: List<String>,
    val examples: List<GrammarExample>,
    val stageBadgeText: String,
    val stageBadgeCenterX: Float, // 基于 420x205 虚拟坐标系
    val stageBadgeBorderHex: Long,
    val stageBadgeTextHex: Long
)

internal data class TenseMatrixRowSpec(
    val rowLabel: String,
    val cells: List<Pair<GrammarTenseId, String>>
)

internal val TENSE_MATRIX_ROWS: List<TenseMatrixRowSpec> = listOf(
    TenseMatrixRowSpec(
        rowLabel = "一般",
        cells = listOf(
            GrammarTenseId.SIMPLE_PAST to "一般过去",
            GrammarTenseId.SIMPLE_PRESENT to "一般现在",
            GrammarTenseId.SIMPLE_FUTURE to "一般将来"
        )
    ),
    TenseMatrixRowSpec(
        rowLabel = "进行",
        cells = listOf(
            GrammarTenseId.PAST_CONTINUOUS to "过去进行",
            GrammarTenseId.PRESENT_CONTINUOUS to "现在进行",
            GrammarTenseId.FUTURE_CONTINUOUS to "将来进行"
        )
    ),
    TenseMatrixRowSpec(
        rowLabel = "完成",
        cells = listOf(
            GrammarTenseId.PAST_PERFECT to "过去完成",
            GrammarTenseId.PRESENT_PERFECT to "现在完成",
            GrammarTenseId.FUTURE_PERFECT to "将来完成"
        )
    ),
    TenseMatrixRowSpec(
        rowLabel = "完成进行",
        cells = listOf(
            GrammarTenseId.PAST_PERFECT_CONTINUOUS to "过去完进",
            GrammarTenseId.PRESENT_PERFECT_CONTINUOUS to "现在完进",
            GrammarTenseId.FUTURE_PERFECT_CONTINUOUS to "将来完进"
        )
    )
)

internal val GRAMMAR_TENSE_MAP: Map<GrammarTenseId, GrammarTenseSpec> = listOf(
    GrammarTenseSpec(
        id = GrammarTenseId.PRESENT_PERFECT_CONTINUOUS,
        nameCn = "现在完成进行时",
        nameEn = "Present Perfect Continuous",
        aspectTag = "完成进行体",
        formula = "have / has been + doing",
        usage = "从过去某一时刻开始，一直持续不断延续到现在，并且此刻仍在继续（或很可能继续向将来延续），强烈突出“持续的过程”。",
        markers = listOf("all morning", "for 2 hours", "since 2020", "lately"),
        examples = listOf(
            GrammarExample("It ", "has been raining", " all morning.", "整个上午一直在下雨。（现在还在下，且可能继续）"),
            GrammarExample("I ", "have been learning", " English for five years.", "我已经持续学了五年英语了。（并且还在学）")
        ),
        stageBadgeText = "过去开始 → 持续至今 → 可能继续",
        stageBadgeCenterX = 210f,
        stageBadgeBorderHex = 0xFFBAE6FD,
        stageBadgeTextHex = 0xFF0F766E
    ),
    GrammarTenseSpec(
        id = GrammarTenseId.PAST_PERFECT_CONTINUOUS,
        nameCn = "过去完成进行时",
        nameEn = "Past Perfect Continuous",
        aspectTag = "完成进行体",
        formula = "had been + doing",
        usage = "在过去某一基准时间点之前，动作已经持续进行了很长一段时间，且在该过去时间点可能仍在继续。",
        markers = listOf("for 2 hours before...", "all day until...", "by the time + 过去时"),
        examples = listOf(
            GrammarExample("He was tired because he ", "had been working", " all day.", "他当时很累，因为他一整天都在工作。"),
            GrammarExample("They ", "had been waiting", " for 30 minutes before the bus arrived.", "公交车来之前，他们已经一直在等了半小时。")
        ),
        stageBadgeText = "过去的过去 → 持续至过去某点",
        stageBadgeCenterX = 170f,
        stageBadgeBorderHex = 0xFFE0E7FF,
        stageBadgeTextHex = 0xFF4338CA
    ),
    GrammarTenseSpec(
        id = GrammarTenseId.FUTURE_PERFECT_CONTINUOUS,
        nameCn = "将来完成进行时",
        nameEn = "Future Perfect Continuous",
        aspectTag = "完成进行体",
        formula = "will have been + doing",
        usage = "表示动作从过去或现在开始，一直持续到将来某一时间点，并强调到那时为止已经持续的时长。",
        markers = listOf("by next year... for 10 years", "by 5 pm tomorrow"),
        examples = listOf(
            GrammarExample("By next month, I ", "will have been living", " here for 5 years.", "到下个月为止，我就已经在这里住满5年了。")
        ),
        stageBadgeText = "持续推进 → 至将来某点满一定时长",
        stageBadgeCenterX = 247f,
        stageBadgeBorderHex = 0xFFBAE6FD,
        stageBadgeTextHex = 0xFF0F766E
    ),
    GrammarTenseSpec(
        id = GrammarTenseId.PRESENT_PERFECT,
        nameCn = "现在完成时",
        nameEn = "Present Perfect",
        aspectTag = "完成体",
        formula = "have / has + done",
        usage = "强调过去发生的动作对“现在”造成的结果或影响，或从过去延续至今的状态。",
        markers = listOf("already", "yet", "ever", "since...", "for 3 years"),
        examples = listOf(
            GrammarExample("I ", "have lost", " my key, so I can't get in.", "我把钥匙丢了，所以现在进不去。（强调对现在的影响）"),
            GrammarExample("She ", "has lived", " in Shanghai since 2019.", "她从2019年起就一直住在上海。")
        ),
        stageBadgeText = "过去动作完成 → 对现在产生影响",
        stageBadgeCenterX = 200f,
        stageBadgeBorderHex = 0xFFA7F3D0,
        stageBadgeTextHex = 0xFF047857
    ),
    GrammarTenseSpec(
        id = GrammarTenseId.PAST_PERFECT,
        nameCn = "过去完成时",
        nameEn = "Past Perfect",
        aspectTag = "完成体",
        formula = "had + done",
        usage = "即“过去的过去”：表示在过去某一时间点或动作之前就已经完成的动作。",
        markers = listOf("by the time...", "before + 过去时", "by 2015"),
        examples = listOf(
            GrammarExample("The train ", "had left", " before I arrived.", "在我到达之前，火车就已经开走了。")
        ),
        stageBadgeText = "过去的过去 → 在过去某点前完成",
        stageBadgeCenterX = 144f,
        stageBadgeBorderHex = 0xFFE0E7FF,
        stageBadgeTextHex = 0xFF4338CA
    ),
    GrammarTenseSpec(
        id = GrammarTenseId.FUTURE_PERFECT,
        nameCn = "将来完成时",
        nameEn = "Future Perfect",
        aspectTag = "完成体",
        formula = "will have + done",
        usage = "表示在将来某一截止时间点之前将会已经完成的动作。",
        markers = listOf("by next week", "by the end of...", "before 2030"),
        examples = listOf(
            GrammarExample("We ", "will have finished", " the project by Friday.", "到周五为止，我们将已经完成这个项目。")
        ),
        stageBadgeText = "在将来截止点之前 → 已经完成",
        stageBadgeCenterX = 256f,
        stageBadgeBorderHex = 0xFFA7F3D0,
        stageBadgeTextHex = 0xFF047857
    ),
    GrammarTenseSpec(
        id = GrammarTenseId.PRESENT_CONTINUOUS,
        nameCn = "现在进行时",
        nameEn = "Present Continuous",
        aspectTag = "进行体",
        formula = "am / is / are + doing",
        usage = "表示说话此刻正在进行的动作，或现阶段正在持续的临时状态。",
        markers = listOf("now", "right now", "at the moment", "Look!"),
        examples = listOf(
            GrammarExample("They ", "are discussing", " the plan right now.", "他们此刻正在讨论这个计划。")
        ),
        stageBadgeText = "此刻正在持续进行中",
        stageBadgeCenterX = 210f,
        stageBadgeBorderHex = 0xFFBAE6FD,
        stageBadgeTextHex = 0xFF0369A1
    ),
    GrammarTenseSpec(
        id = GrammarTenseId.PAST_CONTINUOUS,
        nameCn = "过去进行时",
        nameEn = "Past Continuous",
        aspectTag = "进行体",
        formula = "was / were + doing",
        usage = "表示过去某一具体时刻或某段时间内正在进行的动作（常作背景动作）。",
        markers = listOf("at 8 pm yesterday", "when...", "while..."),
        examples = listOf(
            GrammarExample("I ", "was cooking", " when the phone rang.", "电话响的时候，我正在做饭。")
        ),
        stageBadgeText = "过去某一刻正在进行",
        stageBadgeCenterX = 126f,
        stageBadgeBorderHex = 0xFFBAE6FD,
        stageBadgeTextHex = 0xFF0369A1
    ),
    GrammarTenseSpec(
        id = GrammarTenseId.FUTURE_CONTINUOUS,
        nameCn = "将来进行时",
        nameEn = "Future Continuous",
        aspectTag = "进行体",
        formula = "will be + doing",
        usage = "表示将来某一具体时刻或某段时间内将会正在进行的动作。",
        markers = listOf("at this time tomorrow", "at 10 am next Monday"),
        examples = listOf(
            GrammarExample("At this time tomorrow, I ", "will be flying", " to Tokyo.", "明天这个时候，我将正在飞往东京。")
        ),
        stageBadgeText = "将来某一刻正在进行",
        stageBadgeCenterX = 296f,
        stageBadgeBorderHex = 0xFFBAE6FD,
        stageBadgeTextHex = 0xFF0369A1
    ),
    GrammarTenseSpec(
        id = GrammarTenseId.SIMPLE_PRESENT,
        nameCn = "一般现在时",
        nameEn = "Simple Present",
        aspectTag = "一般体",
        formula = "do / does (第三人称单数)",
        usage = "表示经常性、习惯性的动作，客观真理或当前稳定的状态。",
        markers = listOf("always", "usually", "every day", "often"),
        examples = listOf(
            GrammarExample("The earth ", "moves", " around the sun.", "地球绕着太阳转。（客观真理）"),
            GrammarExample("I ", "drink", " coffee every morning.", "我每天早上都喝咖啡。（日常习惯）")
        ),
        stageBadgeText = "规律重复 / 习惯 / 永恒客观真理",
        stageBadgeCenterX = 210f,
        stageBadgeBorderHex = 0xFFFDE68A,
        stageBadgeTextHex = 0xFFB45309
    ),
    GrammarTenseSpec(
        id = GrammarTenseId.SIMPLE_PAST,
        nameCn = "一般过去时",
        nameEn = "Simple Past",
        aspectTag = "一般体",
        formula = "did (动词过去式)",
        usage = "表示在过去某个确定时间发生的动作或状态，动作已经结束。",
        markers = listOf("yesterday", "last week", "2 days ago", "in 2020"),
        examples = listOf(
            GrammarExample("She ", "visited", " Paris last summer.", "她去年夏天去过巴黎。")
        ),
        stageBadgeText = "过去某点精准发生并结束",
        stageBadgeCenterX = 119f,
        stageBadgeBorderHex = 0xFFFDE68A,
        stageBadgeTextHex = 0xFFB45309
    ),
    GrammarTenseSpec(
        id = GrammarTenseId.SIMPLE_FUTURE,
        nameCn = "一般将来时",
        nameEn = "Simple Future",
        aspectTag = "一般体",
        formula = "will do / be going to do",
        usage = "表示将来某个时间要发生的动作、计划、打算或对将来的预测。",
        markers = listOf("tomorrow", "next year", "soon", "in the future"),
        examples = listOf(
            GrammarExample("We ", "will launch", " the app next Monday.", "我们下周一将发布这款应用。")
        ),
        stageBadgeText = "从现在指向将来的动作",
        stageBadgeCenterX = 278f,
        stageBadgeBorderHex = 0xFFFDE68A,
        stageBadgeTextHex = 0xFFB45309
    ),
    GrammarTenseSpec(
        id = GrammarTenseId.PAST_FUTURE,
        nameCn = "过去将来时",
        nameEn = "Past Future",
        aspectTag = "一般体",
        formula = "would do / was(were) going to do",
        usage = "立足于“过去”的某个时间点，看当时将要发生的动作（常用于宾语从句）。",
        markers = listOf("he said (that)...", "the next day", "soon after"),
        examples = listOf(
            GrammarExample("He said he ", "would call", " me back.", "他当时说他会给我回电话。")
        ),
        stageBadgeText = "立足过去 → 看当时的将来",
        stageBadgeCenterX = 130f,
        stageBadgeBorderHex = 0xFFFDE68A,
        stageBadgeTextHex = 0xFFB45309
    )
).associateBy { it.id }
