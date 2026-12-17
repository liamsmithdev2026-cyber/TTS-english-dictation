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

internal enum class PatternBlockTone {
    SUBJECT_BLUE,    // 主语 S: 浅蓝 #DBEAFE / 深蓝 #1E40AF
    VERB_ROSE,       // 谓语/系动词 V: 浅玫 #FFE4E6 / 深红 #BE123C
    PRED_PURPLE,     // 表语 P: 浅紫 #F3E8FF / 深紫 #6B21A8
    OBJECT_EMERALD,  // 宾语/间宾 O: 浅翠 #D1FAE5 / 深绿 #065F46
    DIRECT_TEAL,     // 直宾 O: 浅青 #CCFBF1 / 深青 #115E59
    COMP_AMBER,      // 宾补 C: 浅琥珀 #FEF3C7 / 深棕 #92400E
    ADVERB_SLATE     // 状语: 浅灰 #F1F5F9 / 岩灰 #475569
}

internal fun PatternBlockTone.resolveColors(isDark: Boolean): Pair<Color, Color> = when (this) {
    PatternBlockTone.SUBJECT_BLUE -> if (isDark) Color(0xFF1A2B4C) to Color(0xFF93C5FD) else Color(0xFFDBEAFE) to Color(0xFF1E40AF)
    PatternBlockTone.VERB_ROSE -> if (isDark) Color(0xFF3E1B27) to Color(0xFFFDA4AF) else Color(0xFFFFE4E6) to Color(0xFFBE123C)
    PatternBlockTone.PRED_PURPLE -> if (isDark) Color(0xFF2E1E46) to Color(0xFFD8B4FE) else Color(0xFFF3E8FF) to Color(0xFF6B21A8)
    PatternBlockTone.OBJECT_EMERALD -> if (isDark) Color(0xFF133329) to Color(0xFF6EE7B7) else Color(0xFFD1FAE5) to Color(0xFF065F46)
    PatternBlockTone.DIRECT_TEAL -> if (isDark) Color(0xFF123438) to Color(0xFF5EEAD4) else Color(0xFFCCFBF1) to Color(0xFF115E59)
    PatternBlockTone.COMP_AMBER -> if (isDark) Color(0xFF3B2A12) to Color(0xFFFCD34D) else Color(0xFFFEF3C7) to Color(0xFF92400E)
    PatternBlockTone.ADVERB_SLATE -> if (isDark) Color(0xFF232E42) to Color(0xFFCBD5E1) else Color(0xFFF1F5F9) to Color(0xFF475569)
}

internal data class SentencePatternBlock(
    val word: String,
    val roleLabel: String,
    val tone: PatternBlockTone
)

internal data class SentencePatternSpec(
    val id: String,
    val label: String,
    val desc: String,
    val parts: List<SentencePatternBlock>,
    val cn: String
) {
    val fullEnglish: String get() = parts.joinToString(" ") { it.word }
}

internal val GRAMMAR_PATTERNS: List<SentencePatternSpec> = listOf(
    SentencePatternSpec(
        id = "SV",
        label = "SV 主谓",
        desc = "不及物动词 (vi.) 意思完整，无需宾语。",
        parts = listOf(
            SentencePatternBlock("Birds", "主语 S", PatternBlockTone.SUBJECT_BLUE),
            SentencePatternBlock("fly", "谓语 V", PatternBlockTone.VERB_ROSE),
            SentencePatternBlock("in the sky.", "状语", PatternBlockTone.ADVERB_SLATE)
        ),
        cn = "鸟儿在天空中飞翔。"
    ),
    SentencePatternSpec(
        id = "SVP",
        label = "SVP 主系表",
        desc = "系动词 (be/feel/look/smell) 连接主语与表语。",
        parts = listOf(
            SentencePatternBlock("The coffee", "主语 S", PatternBlockTone.SUBJECT_BLUE),
            SentencePatternBlock("smells", "系动词 V", PatternBlockTone.VERB_ROSE),
            SentencePatternBlock("wonderful.", "表语 P", PatternBlockTone.PRED_PURPLE)
        ),
        cn = "这杯咖啡闻起来真香。"
    ),
    SentencePatternSpec(
        id = "SVO",
        label = "SVO 主谓宾",
        desc = "最常见句型，及物动词后接动作承受者（宾语）。",
        parts = listOf(
            SentencePatternBlock("She", "主语 S", PatternBlockTone.SUBJECT_BLUE),
            SentencePatternBlock("loves", "谓语 V", PatternBlockTone.VERB_ROSE),
            SentencePatternBlock("classical music.", "宾语 O", PatternBlockTone.OBJECT_EMERALD)
        ),
        cn = "她喜欢古典音乐。"
    ),
    SentencePatternSpec(
        id = "SVOO",
        label = "SVOO 双宾",
        desc = "“人”为间接宾语，“物”为直接宾语。",
        parts = listOf(
            SentencePatternBlock("Dad", "主语 S", PatternBlockTone.SUBJECT_BLUE),
            SentencePatternBlock("bought", "谓语 V", PatternBlockTone.VERB_ROSE),
            SentencePatternBlock("me", "间宾 O", PatternBlockTone.OBJECT_EMERALD),
            SentencePatternBlock("a laptop.", "直宾 O", PatternBlockTone.DIRECT_TEAL)
        ),
        cn = "爸爸给我买了一台笔记本电脑。"
    ),
    SentencePatternSpec(
        id = "SVOC",
        label = "SVOC 宾补",
        desc = "宾语补足语用来补充说明宾语的状态或动作。",
        parts = listOf(
            SentencePatternBlock("The news", "主语 S", PatternBlockTone.SUBJECT_BLUE),
            SentencePatternBlock("made", "谓语 V", PatternBlockTone.VERB_ROSE),
            SentencePatternBlock("everyone", "宾语 O", PatternBlockTone.OBJECT_EMERALD),
            SentencePatternBlock("excited.", "宾补 C", PatternBlockTone.COMP_AMBER)
        ),
        cn = "这个消息让每个人都很兴奋。"
    )
)

/**
 * 富文本例句片段：Pair(文本内容, 是否高亮加粗)
 */
internal data class GrammarPosSpec(
    val abbr: String,
    val name: String,
    val shortDesc: String,
    val exampleSegments: List<Pair<String, Boolean>>,
    val cn: String
) {
    val fullEnglish: String get() = exampleSegments.joinToString("") { it.first }
}

internal val GRAMMAR_POS_LIST: List<GrammarPosSpec> = listOf(
    GrammarPosSpec(
        abbr = "n.",
        name = "名词",
        shortDesc = "人、事物、地点或概念",
        exampleSegments = listOf("The " to false, "sun" to true, " rises in the " to false, "east" to true, "." to false),
        cn = "太阳从东方升起。"
    ),
    GrammarPosSpec(
        abbr = "v.",
        name = "动词",
        shortDesc = "动作或状态，句子核心",
        exampleSegments = listOf("She " to false, "speaks" to true, " English well." to false),
        cn = "她英语说得很好。"
    ),
    GrammarPosSpec(
        abbr = "adj.",
        name = "形容词",
        shortDesc = "修饰名词，表性质特征",
        exampleSegments = listOf("A " to false, "beautiful" to true, " morning." to false),
        cn = "一个美好的早晨。"
    ),
    GrammarPosSpec(
        abbr = "adv.",
        name = "副词",
        shortDesc = "修饰动词、形容词或全句",
        exampleSegments = listOf("He runs very " to false, "quickly" to true, "." to false),
        cn = "他跑得非常快。"
    ),
    GrammarPosSpec(
        abbr = "pron.",
        name = "代词",
        shortDesc = "代替名词，避免重复",
        exampleSegments = listOf("They" to true, " gave " to false, "me" to true, " a book." to false),
        cn = "他们给了我一本书。"
    ),
    GrammarPosSpec(
        abbr = "prep.",
        name = "介词",
        shortDesc = "表名词与其他词的关系",
        exampleSegments = listOf("The cat is " to false, "under" to true, " the chair." to false),
        cn = "猫在椅子下面。"
    ),
    GrammarPosSpec(
        abbr = "conj.",
        name = "连词",
        shortDesc = "连接单词、短语或从句",
        exampleSegments = listOf("I like tea " to false, "and" to true, " coffee." to false),
        cn = "我喜欢茶和咖啡。"
    ),
    GrammarPosSpec(
        abbr = "art.",
        name = "冠词",
        shortDesc = "泛指(a/an)或特指(the)",
        exampleSegments = listOf("The" to true, " dog is very cute." to false),
        cn = "那只狗很可爱。"
    )
)

internal enum class GrammarClauseCategory(val label: String) {
    NOUN("名词性从句"),
    ATTRIBUTIVE("定语从句"),
    ADVERBIAL("状语从句 (9类)")
}

internal enum class ClauseSpanRole {
    PLAIN,   // 普通主句文本或空格分隔
    LEAD,    // 橙色引导词 (.hl-lead)
    CLAUSE   // 天蓝底纹从句骨架 (.hl-clause)
}

internal data class ClauseTextSpan(
    val text: String,
    val role: ClauseSpanRole = ClauseSpanRole.PLAIN
)

internal data class GrammarClauseSpec(
    val title: String,
    val rightTag: String,
    val rightTagMono: Boolean = false,
    val spans: List<ClauseTextSpan>,
    val cn: String
) {
    val fullEnglish: String get() = spans.joinToString("") { it.text }
}

internal val GRAMMAR_CLAUSES_MAP: Map<GrammarClauseCategory, List<GrammarClauseSpec>> = mapOf(
    GrammarClauseCategory.NOUN to listOf(
        GrammarClauseSpec(
            title = "主语从句",
            rightTag = "作主语",
            spans = listOf(
                ClauseTextSpan("What", ClauseSpanRole.LEAD),
                ClauseTextSpan(" "),
                ClauseTextSpan("he said", ClauseSpanRole.CLAUSE),
                ClauseTextSpan(" surprised everyone.")
            ),
            cn = "他所说的话让所有人都很惊讶。"
        ),
        GrammarClauseSpec(
            title = "宾语从句",
            rightTag = "位于动词后",
            spans = listOf(
                ClauseTextSpan("I don't know "),
                ClauseTextSpan("whether", ClauseSpanRole.LEAD),
                ClauseTextSpan(" "),
                ClauseTextSpan("she will come", ClauseSpanRole.CLAUSE),
                ClauseTextSpan(".")
            ),
            cn = "我不知道她是否会来。"
        ),
        GrammarClauseSpec(
            title = "表语从句",
            rightTag = "位于系动词后",
            spans = listOf(
                ClauseTextSpan("The truth is "),
                ClauseTextSpan("that", ClauseSpanRole.LEAD),
                ClauseTextSpan(" "),
                ClauseTextSpan("we need practice", ClauseSpanRole.CLAUSE),
                ClauseTextSpan(".")
            ),
            cn = "事实是我们需要练习。"
        ),
        GrammarClauseSpec(
            title = "同位语从句",
            rightTag = "解释抽象名词",
            spans = listOf(
                ClauseTextSpan("The news "),
                ClauseTextSpan("that", ClauseSpanRole.LEAD),
                ClauseTextSpan(" "),
                ClauseTextSpan("our team won", ClauseSpanRole.CLAUSE),
                ClauseTextSpan(" spread fast.")
            ),
            cn = "我们队赢了的消息传得很快。"
        )
    ),
    GrammarClauseCategory.ATTRIBUTIVE to listOf(
        GrammarClauseSpec(
            title = "限制性定语从句",
            rightTag = "无逗号 · 不可或缺",
            spans = listOf(
                ClauseTextSpan("The girl "),
                ClauseTextSpan("who", ClauseSpanRole.LEAD),
                ClauseTextSpan(" "),
                ClauseTextSpan("is wearing red", ClauseSpanRole.CLAUSE),
                ClauseTextSpan(" is my sister.")
            ),
            cn = "穿红衣服的那个女孩是我妹妹。"
        ),
        GrammarClauseSpec(
            title = "非限制性定语从句",
            rightTag = "有逗号 · 不可用 that",
            spans = listOf(
                ClauseTextSpan("My sister, "),
                ClauseTextSpan("who", ClauseSpanRole.LEAD),
                ClauseTextSpan(" "),
                ClauseTextSpan("lives in London", ClauseSpanRole.CLAUSE),
                ClauseTextSpan(", is a doctor.")
            ),
            cn = "我妹妹住在伦敦，她是一名医生。"
        )
    ),
    GrammarClauseCategory.ADVERBIAL to listOf(
        GrammarClauseSpec(
            title = "1. 时间状语从句",
            rightTag = "when, while, until",
            rightTagMono = true,
            spans = listOf(
                ClauseTextSpan("Call me "),
                ClauseTextSpan("when", ClauseSpanRole.LEAD),
                ClauseTextSpan(" "),
                ClauseTextSpan("you arrive", ClauseSpanRole.CLAUSE),
                ClauseTextSpan(".")
            ),
            cn = "你到了就给我打电话。"
        ),
        GrammarClauseSpec(
            title = "2. 地点状语从句",
            rightTag = "where, wherever",
            rightTagMono = true,
            spans = listOf(
                ClauseTextSpan("Sit "),
                ClauseTextSpan("wherever", ClauseSpanRole.LEAD),
                ClauseTextSpan(" "),
                ClauseTextSpan("you like", ClauseSpanRole.CLAUSE),
                ClauseTextSpan(".")
            ),
            cn = "你喜欢坐哪儿就坐哪儿。"
        ),
        GrammarClauseSpec(
            title = "3. 原因状语从句",
            rightTag = "because, since, as",
            rightTagMono = true,
            spans = listOf(
                ClauseTextSpan("He stayed home "),
                ClauseTextSpan("because", ClauseSpanRole.LEAD),
                ClauseTextSpan(" "),
                ClauseTextSpan("he was ill", ClauseSpanRole.CLAUSE),
                ClauseTextSpan(".")
            ),
            cn = "他待在家是因为生病了。"
        ),
        GrammarClauseSpec(
            title = "4. 条件状语从句",
            rightTag = "if, unless, as long as",
            rightTagMono = true,
            spans = listOf(
                ClauseTextSpan("If", ClauseSpanRole.LEAD),
                ClauseTextSpan(" "),
                ClauseTextSpan("it rains", ClauseSpanRole.CLAUSE),
                ClauseTextSpan(", we will stay home.")
            ),
            cn = "如果下雨，我们就待在家。"
        ),
        GrammarClauseSpec(
            title = "5. 让步状语从句",
            rightTag = "although, though, even if",
            rightTagMono = true,
            spans = listOf(
                ClauseTextSpan("Although", ClauseSpanRole.LEAD),
                ClauseTextSpan(" "),
                ClauseTextSpan("he is young", ClauseSpanRole.CLAUSE),
                ClauseTextSpan(", he is wise.")
            ),
            cn = "虽然他年轻，但很有智慧。"
        ),
        GrammarClauseSpec(
            title = "6. 目的状语从句",
            rightTag = "so that, in order that",
            rightTagMono = true,
            spans = listOf(
                ClauseTextSpan("Speak up "),
                ClauseTextSpan("so that", ClauseSpanRole.LEAD),
                ClauseTextSpan(" "),
                ClauseTextSpan("we can hear", ClauseSpanRole.CLAUSE),
                ClauseTextSpan(".")
            ),
            cn = "大声点以便我们能听见。"
        ),
        GrammarClauseSpec(
            title = "7. 结果状语从句",
            rightTag = "so...that, such...that",
            rightTagMono = true,
            spans = listOf(
                ClauseTextSpan("It was "),
                ClauseTextSpan("so", ClauseSpanRole.LEAD),
                ClauseTextSpan(" cold "),
                ClauseTextSpan("that", ClauseSpanRole.LEAD),
                ClauseTextSpan(" "),
                ClauseTextSpan("the lake froze", ClauseSpanRole.CLAUSE),
                ClauseTextSpan(".")
            ),
            cn = "天太冷了，湖面都结冰了。"
        ),
        GrammarClauseSpec(
            title = "8. 比较状语从句",
            rightTag = "than, as...as",
            rightTagMono = true,
            spans = listOf(
                ClauseTextSpan("She runs faster "),
                ClauseTextSpan("than", ClauseSpanRole.LEAD),
                ClauseTextSpan(" "),
                ClauseTextSpan("I do", ClauseSpanRole.CLAUSE),
                ClauseTextSpan(".")
            ),
            cn = "她跑得比我快。"
        ),
        GrammarClauseSpec(
            title = "9. 方式状语从句",
            rightTag = "as, as if, as though",
            rightTagMono = true,
            spans = listOf(
                ClauseTextSpan("Do "),
                ClauseTextSpan("as", ClauseSpanRole.LEAD),
                ClauseTextSpan(" "),
                ClauseTextSpan("the Romans do", ClauseSpanRole.CLAUSE),
                ClauseTextSpan(".")
            ),
            cn = "入乡随俗。"
        )
    )
)

internal enum class GrammarVoiceMode {
    ACTIVE,
    PASSIVE
}

internal data class GrammarVoiceSpec(
    val tenseLabel: String,
    val passiveFormula: String,
    val activeSegments: List<Pair<String, Boolean>>,
    val passiveSegments: List<Pair<String, Boolean>>
) {
    val activeFullEnglish: String get() = activeSegments.joinToString("") { it.first }
    val passiveFullEnglish: String get() = passiveSegments.joinToString("") { it.first }
}

internal val GRAMMAR_VOICES_LIST: List<GrammarVoiceSpec> = listOf(
    GrammarVoiceSpec(
        tenseLabel = "一般现在时",
        passiveFormula = "am/is/are + done",
        activeSegments = listOf("People " to false, "speak" to true, " English worldwide." to false),
        passiveSegments = listOf("English " to false, "is spoken" to true, " worldwide." to false)
    ),
    GrammarVoiceSpec(
        tenseLabel = "一般过去时",
        passiveFormula = "was/were + done",
        activeSegments = listOf("Bell " to false, "invented" to true, " the phone." to false),
        passiveSegments = listOf("The phone " to false, "was invented" to true, " by Bell." to false)
    ),
    GrammarVoiceSpec(
        tenseLabel = "一般将来时",
        passiveFormula = "will be + done",
        activeSegments = listOf("They " to false, "will build" to true, " a bridge." to false),
        passiveSegments = listOf("A bridge " to false, "will be built" to true, "." to false)
    ),
    GrammarVoiceSpec(
        tenseLabel = "现在进行时",
        passiveFormula = "is/are being + done",
        activeSegments = listOf("They " to false, "are repairing" to true, " the road." to false),
        passiveSegments = listOf("The road " to false, "is being repaired" to true, "." to false)
    ),
    GrammarVoiceSpec(
        tenseLabel = "现在完成时",
        passiveFormula = "has/have been + done",
        activeSegments = listOf("We " to false, "have finished" to true, " the task." to false),
        passiveSegments = listOf("The task " to false, "has been finished" to true, "." to false)
    ),
    GrammarVoiceSpec(
        tenseLabel = "含情态动词",
        passiveFormula = "must/can be + done",
        activeSegments = listOf("You " to false, "must finish" to true, " it today." to false),
        passiveSegments = listOf("It " to false, "must be finished" to true, " today." to false)
    )
)

internal enum class NonFiniteTone {
    BLUE,
    EMERALD,
    AMBER
}

internal data class NonFiniteColorSet(
    val bg: Color,
    val border: Color,
    val accent: Color,
    val tagBg: Color,
    val exampleBoxBg: Color
)

internal fun NonFiniteTone.resolveColors(isDark: Boolean): NonFiniteColorSet = when (this) {
    NonFiniteTone.BLUE -> if (isDark) {
        NonFiniteColorSet(
            bg = Color(0xFF152238),
            border = Color(0xFF284570),
            accent = Color(0xFF60A5FA),
            tagBg = Color(0xFF1D3152),
            exampleBoxBg = Color(0xCC11192A)
        )
    } else {
        NonFiniteColorSet(
            bg = Color(0xFFEFF6FF),
            border = Color(0xFFBFDBFE),
            accent = Color(0xFF1D4ED8),
            tagBg = Color(0xFFFFFFFF),
            exampleBoxBg = Color(0xD9FFFFFF)
        )
    }
    NonFiniteTone.EMERALD -> if (isDark) {
        NonFiniteColorSet(
            bg = Color(0xFF112922),
            border = Color(0xFF205445),
            accent = Color(0xFF34D399),
            tagBg = Color(0xFF183C32),
            exampleBoxBg = Color(0xCC0D1F1A)
        )
    } else {
        NonFiniteColorSet(
            bg = Color(0xFFECFDF5),
            border = Color(0xFFA7F3D0),
            accent = Color(0xFF047857),
            tagBg = Color(0xFFFFFFFF),
            exampleBoxBg = Color(0xD9FFFFFF)
        )
    }
    NonFiniteTone.AMBER -> if (isDark) {
        NonFiniteColorSet(
            bg = Color(0xFF2C2111),
            border = Color(0xFF5D441E),
            accent = Color(0xFFFBBF24),
            tagBg = Color(0xFF3E2E17),
            exampleBoxBg = Color(0xCC1F180D)
        )
    } else {
        NonFiniteColorSet(
            bg = Color(0xFFFFFBEB),
            border = Color(0xFFFDE68A),
            accent = Color(0xFFB45309),
            tagBg = Color(0xFFFFFFFF),
            exampleBoxBg = Color(0xD9FFFFFF)
        )
    }
}

internal data class GrammarNonFiniteSpec(
    val tag: String,
    val title: String,
    val tone: NonFiniteTone,
    val desc: String,
    val exampleSegments: List<Pair<String, Boolean>>,
    val cn: String
) {
    val fullEnglish: String get() = exampleSegments.joinToString("") { it.first }
}

internal val GRAMMAR_NONFINITE_LIST: List<GrammarNonFiniteSpec> = listOf(
    GrammarNonFiniteSpec(
        tag = "to do",
        title = "不定式",
        tone = NonFiniteTone.BLUE,
        desc = "表目的、将来、尚未发生的动作。",
        exampleSegments = listOf("I came here " to false, "to learn" to true, " English." to false),
        cn = "我来这里是为了学英语。"
    ),
    GrammarNonFiniteSpec(
        tag = "doing",
        title = "现在分词 / 动名词",
        tone = NonFiniteTone.EMERALD,
        desc = "表主动、正在进行，或作名词使用。",
        exampleSegments = listOf("Reading" to true, " books makes me happy." to false),
        cn = "读书使我快乐。"
    ),
    GrammarNonFiniteSpec(
        tag = "done",
        title = "过去分词",
        tone = NonFiniteTone.AMBER,
        desc = "表被动、已经完成的状态。",
        exampleSegments = listOf("The " to false, "broken" to true, " cup is on the table." to false),
        cn = "那个破了的杯子在桌子上。"
    )
)

internal enum class SubjunctiveTone {
    INDIGO,
    CYAN,
    EMERALD
}

internal data class GrammarSubjunctiveSpec(
    val title: String,
    val formula: String,
    val exampleSegments: List<Pair<String, Boolean>>,
    val cn: String,
    val tone: SubjunctiveTone
) {
    val fullEnglish: String get() = exampleSegments.joinToString("") { it.first }
}

internal val GRAMMAR_SUBJUNCTIVE_LIST: List<GrammarSubjunctiveSpec> = listOf(
    GrammarSubjunctiveSpec(
        title = "1. 与现在事实相反",
        formula = "If + did/were, 主语 + would/could + do",
        exampleSegments = listOf(
            "If I " to false,
            "were" to true,
            " you, I " to false,
            "would accept" to true,
            " it." to false
        ),
        cn = "如果我是你，我会接受它。",
        tone = SubjunctiveTone.INDIGO
    ),
    GrammarSubjunctiveSpec(
        title = "2. 与过去事实相反",
        formula = "If + had done, 主语 + would + have done",
        exampleSegments = listOf(
            "If he " to false,
            "had studied" to true,
            ", he " to false,
            "would have passed" to true,
            "." to false
        ),
        cn = "如果他当时学习了，早就通过了。",
        tone = SubjunctiveTone.CYAN
    ),
    GrammarSubjunctiveSpec(
        title = "3. 与将来事实相反",
        formula = "If + should do / were to do, 主语 + would + do",
        exampleSegments = listOf(
            "If it " to false,
            "should rain" to true,
            " tomorrow, we " to false,
            "would stay" to true,
            " home." to false
        ),
        cn = "万一明天下雨，我们就待在家。",
        tone = SubjunctiveTone.EMERALD
    )
)
