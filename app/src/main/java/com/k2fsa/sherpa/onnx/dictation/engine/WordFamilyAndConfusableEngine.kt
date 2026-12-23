package com.k2fsa.sherpa.onnx.dictation.engine

import com.k2fsa.sherpa.onnx.dictation.model.WordItem
import com.k2fsa.sherpa.onnx.dictation.model.Wordbook
import com.k2fsa.sherpa.onnx.dictation.repository.ReadingMistakeRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

data class WordSearchMatch(
    val word: String,
    val phonetic: String,
    val pos: String,
    val meaning: String,
    val wordbookTitle: String = "",
    val unitCode: String = "",
    val chapterName: String = "",
    val studyStatus: Int = 0,
    val inCurrentWordbook: Boolean = false
)

data class WordFamilyAncestor(
    val word: String,
    val pos: String,
    val meaning: String
)

data class WordFamilyNode(
    val id: String,
    val word: String,
    val affixTag: String,        // 如 "-er", "+in-chief", "+ly", "in+", "de+"
    val pos: String,
    val meaning: String,
    val phonetic: String = "",
    val depth: Int = 1,          // 1, 2, 3, 4... 无限层级
    val inUserWordbook: Boolean = false,
    val children: List<WordFamilyNode> = emptyList()
)

data class AffixExplanation(
    val tag: String,       // 如 "-ance"
    val category: String,  // 如 "名词后缀" / "否定前缀" / "形容词后缀"
    val meaning: String,   // 如 "表示“状态、性质、行为或器具”"
    val formula: String    // 如 "apply + -ance → appliance"
)

data class WordFamilyTree(
    val centerWord: String,                   // 永远是当前查询的中心词（如点 commander 后即变为 commander）
    val centerPos: String,
    val centerMeaning: String,
    val parentAncestor: WordFamilyAncestor?,  // 若当前词本身是派生词，记录其上位词根（如 command），点此可回溯
    val isSiblingFallback: Boolean = false,   // 当叶节点自身无下级派生时，展示同根兄弟词并标注
    val branches: List<WordFamilyNode>,       // 无限级递归分支
    val rootNote: String = "",                // 粘着词根说明（如 "vis = 看"）
    val isAiVerified: Boolean = false         // 是否来自 ai_word_relations 精校表
)

data class CommonPhraseItem(
    val phrase: String,
    val meaning: String,
    val matchRange: IntRange?,   // 短语中命中中心词的高亮区间
    val wordbookTag: String = "",// 如 "U03 · 4级的-1"，空串表示来自总库/内置搭配
    val inUserWordbook: Boolean = false
)

data class ConfusableWordItem(
    val word: String,
    val pos: String,
    val meaning: String,
    val phonetic: String = "",
    val diffIndices: Set<Int>,   // 需要蓝字+加粗+下划线高亮的字符下标
    val tipText: String,         // 如 "e = excellent（优秀 → 称赞）" 或 "历史错题混淆词 · 属 4级的-1"
    val inUserWordbook: Boolean = false,
    val mistakeCount: Int = 0
)

data class SynonymWordItem(
    val word: String,
    val pos: String,
    val meaning: String,
    val phonetic: String = "",
    val sharedGloss: String = "",   // 如 "同义：实用 / 务实"
    val inUserWordbook: Boolean = false,
    val wordbookTitle: String = "",
    val unitCode: String = "",
    val senseGroup: String = ""     // AI 精校按中文义项分组标题（如 "春天" / "弹簧"）
)

data class PhraseWordToken(
    val displayText: String,
    val lookupWord: String,         // 清洗标点后的纯英文词（空串表示纯标点/占位符不可点查）
    val isLookupable: Boolean
)

data class QuickWordPeekResult(
    val displayWord: String,
    val queryWord: String,
    val phonetic: String,
    val pos: String,
    val meaning: String,
    val found: Boolean
)

data class WordDictionaryDetail(
    val word: String,
    val phonetic: String,
    val posSegments: List<DatabasePosNormalizer.PosMeaningSegment>,
    val wordbookTitle: String = "",
    val unitCode: String = "",
    val studyStatus: Int = 0,
    val familyTree: WordFamilyTree?,
    val commonPhrases: List<CommonPhraseItem> = emptyList(),
    val confusables: List<ConfusableWordItem>,
    val synonyms: List<SynonymWordItem> = emptyList(),
    val isAiVerified: Boolean = false,
    val irregularVerb: IrregularVerbInfo? = null
)

/**
 * 离线单词快搜 + 无限级递归中心家族进化树 + 常用短语 + 拼写相近词辨析引擎
 */
object WordFamilyAndConfusableEngine {

    private val COMMON_PREFIXES = listOf(
        "counter", "under", "inter", "super", "trans", "micro", "multi",
        "over", "anti", "auto", "semi", "fore", "self", "post",
        "dis", "mis", "non", "pre", "sub", "out", "pro",
        "un", "re", "in", "im", "ir", "il", "de", "en", "em", "co"
    )

    private val ROUGH_ROOT_SUFFIXES = listOf(
        "isation", "ization", "fulness", "lessness", "ability", "ibility",
        "atively", "ational", "ishment", "edly", "ingly", "ation", "ition",
        "ement", "ments", "ment", "ness", "able", "ible", "ance", "ence",
        "ancy", "ency", "ally", "sive", "tive", "ship", "hood", "ward",
        "wise", "less", "ious", "eous", "uous", "ous", "ive", "ise", "ize",
        "ity", "ing", "acy", "ary", "ory", "ful", "ent", "ant", "ist",
        "ism", "ion", "est", "ers", "ors", "er", "or", "al", "ly", "ic",
        "ed", "es", "en", "y", "s"
    )

    private val VALID_DERIV_SUFFIXES = listOf(
        "isation", "ization", "fulness", "lessness", "ability", "ibility",
        "ational", "atively", "ication", "ically", "mental", "ingly",
        "ation", "ition", "ment", "ness", "able", "ible", "ance", "ence",
        "ancy", "ency", "ally", "sive", "tive", "ship", "hood", "less",
        "ious", "eous", "uous", "ical", "ous", "ive", "ise", "ize",
        "ity", "ing", "acy", "ary", "ory", "ful", "ent", "ant", "ist",
        "ism", "ion", "ial", "ian", "eer", "ery", "ate", "er", "or",
        "al", "ly", "ic", "ed", "en", "y"
    )

    private val VALID_DERIV_PREFIXES = listOf(
        "under", "inter", "super", "over", "anti", "dis", "mis", "non",
        "pre", "sub", "out", "un", "re", "in", "im", "ir", "il", "de", "co"
    )

    // 高危短后缀：仅凭拼写相符极易撞上完全无关词源（如 colon -> colony/colonist, iron -> irony），必须过词性与语义独立验证
    private val HIGH_RISK_SHORT_SUFFIXES = setOf(
        "y", "ic", "al", "er", "or", "en", "ist", "ism", "ate", "ery", "ary", "ory", "ar", "age", "et", "on"
    )

    // 高频词源完全无关的伪同源隔离簇（簇内 A 侧与 B 侧严禁互相构建家族父子/祖孙关系）
    private val FALSE_COGNATE_PAIR_GROUPS: List<Pair<Set<String>, Set<String>>> = listOf(
        setOf("colon", "colonic") to setOf("colony", "colonial", "colonist", "colonize", "colonise", "colonization", "colonisation"),
        setOf("iron", "ironed", "ironing") to setOf("irony", "ironic", "ironical", "ironically"),
        setOf("corn") to setOf("corner", "cornet", "cornea"),
        setOf("count", "counter", "countable", "account") to setOf("country", "countryside", "county"),
        setOf("part", "partial", "partly") to setOf("party"),
        setOf("brand") to setOf("brandy"),
        setOf("treat", "treatment") to setOf("treaty"),
        setOf("pan") to setOf("panic", "panel", "panda", "pantry"),
        setOf("host") to setOf("hostage", "hostile", "hostility"),
        setOf("art", "artist", "artistic") to setOf("artery", "article"),
        setOf("bat") to setOf("battery", "battle", "batch"),
        setOf("bar") to setOf("barn", "baron", "barrel", "barrier"),
        setOf("cart") to setOf("carton", "cartoon"),
        setOf("cent") to setOf("center", "centre", "central"),
        setOf("chin") to setOf("china", "chinese"),
        setOf("pen") to setOf("penny", "penalty", "pending", "penetrate"),
        setOf("pat") to setOf("patent", "patrol", "patron", "pattern"),
        setOf("pill") to setOf("pillar", "pillow"),
        setOf("port") to setOf("portion", "portrait", "portray"),
        setOf("star") to setOf("start", "starve", "stare"),
        setOf("war") to setOf("warn", "warm", "ward", "ware"),
        setOf("win") to setOf("wine", "wing", "wink", "winter"),
        setOf("car") to setOf("care", "carry", "cargo", "carpet", "carrot"),
        setOf("can") to setOf("canal", "cannon", "cancel", "candid", "candle"),
        setOf("ear") to setOf("earn", "early", "earth"),
        setOf("east") to setOf("easter"),
        setOf("fat") to setOf("fate", "fatal", "father"),
        setOf("fin") to setOf("fine", "final", "finance", "finish"),
        setOf("her") to setOf("hero", "heroic", "herd", "herb"),
        setOf("hum") to setOf("human", "humid", "humble", "humor", "humour"),
        setOf("man") to setOf("manner", "manage", "manual", "manuscript"),
        setOf("mat") to setOf("matter", "mature", "material", "matrix"),
        setOf("met") to setOf("metal", "meter", "metre", "method"),
        setOf("min") to setOf("mine", "minor", "minute", "minister"),
        setOf("rat") to setOf("rate", "ratio", "rational", "ration"),
        setOf("sin") to setOf("sine", "sincere", "single", "singular"),
        setOf("ten") to setOf("tent", "tend", "tense", "tennis", "tenant"),
        setOf("tend", "tendency") to setOf("tender", "tenderly", "tenderness", "tent", "tense", "tension", "tenant", "tennis"),
        setOf("sum") to setOf("summer", "summit", "summon")
    )

    private val GENERIC_ZH_STOP_CHARS = setOf(
        '的', '地', '得', '之', '与', '和', '或', '及', '在', '为', '于', '以', '由',
        '被', '把', '使', '令', '让', '有', '无', '不', '非', '可', '能', '性', '化',
        '者', '人', '物', '事', '品', '员', '家', '师', '感', '度', '率', '力', '状',
        '态', '式', '法', '义', '主', '一', '个', '种', '类', '部', '分', '作', '做',
        '进', '行', '出', '来', '去', '上', '下', '中', '内', '外', '大', '小', '多',
        '少', '很', '常', '特', '别', '相', '关', '用', '具', '含', '带', '指'
    )

    private fun isKnownFalseCognatePair(wordA: String, wordB: String): Boolean {
        val a = wordA.trim().lowercase(Locale.US)
        val b = wordB.trim().lowercase(Locale.US)
        if (a == b) return false
        for ((group1, group2) in FALSE_COGNATE_PAIR_GROUPS) {
            if ((a in group1 && b in group2) || (a in group2 && b in group1)) {
                return true
            }
        }
        return false
    }

    private fun extractSubstantiveCjkChars(meaning: String): Set<Char> {
        val cleaned = meaning
            .replace(BRACKET_CONTENT_REGEX, "")
            .replace(POS_PREFIX_REGEX, "")
        val out = HashSet<Char>()
        for (ch in cleaned) {
            if (ch in '\u4E00'..'\u9FA5' && ch !in GENERIC_ZH_STOP_CHARS) {
                out.add(ch)
            }
        }
        return out
    }

    /**
     * 独立验证 parent -> child 是否为真实同源派生（而非凑巧撞前缀后缀的伪家族词）：
     * 1. 命中最强伪同源黑名单 -> 直接拦截；
     * 2. 名词 + "-y" 却生成纯名词（如 colon n. -> colony n.）-> 直接拦截；
     * 3. 命中高危短后缀或短词干（<= 5 字母）且不在内置白名单 CURATED_FAMILY_SUPPLEMENTS ->
     *    必须要求父子中文释义至少共享 1 个实义汉字（如 colony/colonial 共享 殖/民；develop/developing 共享 发/展/开）。
     */
    private fun isSemanticallyValidDerivation(
        parentLower: String,
        parentPos: String,
        parentMeaning: String,
        childLower: String,
        childPos: String,
        childMeaning: String,
        rawAffix: String
    ): Boolean {
        if (isKnownFalseCognatePair(parentLower, childLower)) return false

        val curatedChildren = CURATED_FAMILY_SUPPLEMENTS[parentLower]
        if (curatedChildren != null && curatedChildren.any { it.first.equals(childLower, ignoreCase = true) }) {
            return true
        }

        val pureSuffix = if (rawAffix.startsWith("-")) rawAffix.removePrefix("-") else ""
        val pPosLow = parentPos.lowercase(Locale.US)
        val cPosLow = childPos.lowercase(Locale.US)

        // 名词 + "-y" 派生应为形容词（cloud -> cloudy），若父子均为纯名词（无 adj.），拦截（如 colon n. -> colony n.）
        if (pureSuffix == "y" &&
            pPosLow.contains("n.") && !pPosLow.contains("v.") &&
            cPosLow.contains("n.") && !cPosLow.contains("adj.") && !cPosLow.contains("a.")
        ) {
            return false
        }

        val isHighRisk = pureSuffix in HIGH_RISK_SHORT_SUFFIXES || parentLower.length <= 5
        if (isHighRisk && parentMeaning.isNotBlank() && childMeaning.isNotBlank()) {
            val parentChars = extractSubstantiveCjkChars(parentMeaning)
            val childChars = extractSubstantiveCjkChars(childMeaning)
            if (parentChars.isNotEmpty() && childChars.isNotEmpty()) {
                val hasSharedSemanticChar = parentChars.any { it in childChars }
                if (!hasSharedSemanticChar) {
                    return false
                }
            }
        }
        return true
    }

    // 高频四六级 / 雅思核心同义词簇（中文核心语义相近、英文异形异根）
    private val CURATED_SYNONYM_GROUPS: List<List<String>> = listOf(
        listOf("pragmatic", "practical", "realistic", "sensible", "feasible", "viable"),
        listOf("granular", "detailed", "minute", "elaborate", "precise", "thorough"),
        listOf("command", "order", "direct", "instruct", "dictate", "mandate"),
        listOf("commend", "praise", "compliment", "applaud", "acclaim", "extol", "laud"),
        listOf("abandon", "desert", "forsake", "discard", "renounce", "relinquish"),
        listOf("abundant", "plentiful", "ample", "copious", "profuse", "bountiful"),
        listOf("accelerate", "hasten", "expedite", "quicken", "boost"),
        listOf("accomplish", "achieve", "fulfill", "attain", "complete", "execute"),
        listOf("accurate", "exact", "precise", "correct", "meticulous"),
        listOf("adequate", "sufficient", "ample", "enough", "satisfactory"),
        listOf("adhere", "stick", "cling", "comply", "abide", "conform"),
        listOf("adjacent", "nearby", "neighboring", "contiguous", "proximate"),
        listOf("adjust", "adapt", "modify", "alter", "revise", "amend"),
        listOf("admire", "respect", "esteem", "revere", "appreciate", "cherish"),
        listOf("admit", "acknowledge", "confess", "concede", "grant"),
        listOf("advance", "promote", "foster", "further", "elevate", "enhance"),
        listOf("advantage", "benefit", "merit", "asset", "virtue", "edge"),
        listOf("advocate", "support", "endorse", "champion", "back", "sponsor"),
        listOf("affect", "influence", "impact", "sway", "alter"),
        listOf("affluent", "wealthy", "prosperous", "opulent", "rich"),
        listOf("aggravate", "worsen", "exacerbate", "intensify", "escalate"),
        listOf("alleviate", "relieve", "ease", "mitigate", "soothe", "assuage"),
        listOf("allocate", "assign", "distribute", "allot", "dispense"),
        listOf("allow", "permit", "authorize", "grant", "enable", "sanction"),
        listOf("ambiguous", "vague", "obscure", "unclear", "equivocal", "nebulous"),
        listOf("analyze", "examine", "inspect", "scrutinize", "investigate", "probe"),
        listOf("anticipate", "expect", "foresee", "predict", "forecast", "envision"),
        listOf("anxious", "worried", "uneasy", "apprehensive", "nervous", "tense"),
        listOf("apparent", "obvious", "evident", "manifest", "clear", "conspicuous"),
        listOf("appropriate", "suitable", "proper", "fitting", "apt", "pertinent"),
        listOf("arbitrary", "random", "capricious", "haphazard", "erratic"),
        listOf("arduous", "difficult", "strenuous", "laborious", "grueling", "tough"),
        listOf("argue", "debate", "dispute", "contend", "quarrel"),
        listOf("arouse", "stimulate", "provoke", "trigger", "evoke", "elicit"),
        listOf("artificial", "synthetic", "fake", "counterfeit", "fabricated"),
        listOf("assess", "evaluate", "appraise", "estimate", "gauge", "measure"),
        listOf("assist", "help", "aid", "support", "facilitate"),
        listOf("assume", "suppose", "presume", "infer", "deduce"),
        listOf("assure", "guarantee", "ensure", "promise", "warrant"),
        listOf("astonish", "amaze", "astound", "startle", "surprise", "stun"),
        listOf("authentic", "genuine", "real", "legitimate", "true", "credible"),
        listOf("ban", "prohibit", "forbid", "bar", "outlaw", "banish"),
        listOf("barrier", "obstacle", "hurdle", "hindrance", "impediment", "drawback"),
        listOf("basic", "fundamental", "essential", "primary", "elementary", "core"),
        listOf("begin", "commence", "initiate", "launch", "originate", "embark"),
        listOf("brief", "concise", "succinct", "terse", "compact", "fleeting"),
        listOf("calm", "serene", "tranquil", "placid", "peaceful", "composed"),
        listOf("cancel", "abolish", "repeal", "revoke", "annul", "nullify"),
        listOf("candid", "frank", "honest", "blunt", "sincere", "forthright"),
        listOf("capable", "competent", "proficient", "skilled", "adept", "apt"),
        listOf("careful", "cautious", "prudent", "meticulous", "scrupulous", "discreet"),
        listOf("cease", "stop", "halt", "terminate", "discontinue", "quit"),
        listOf("chaos", "disorder", "turmoil", "confusion", "mayhem", "havoc"),
        listOf("clever", "smart", "intelligent", "shrewd", "ingenious", "astute"),
        listOf("collapse", "crumble", "tumble", "plunge", "slump", "fail"),
        listOf("combine", "merge", "unite", "integrate", "blend", "fuse"),
        listOf("common", "ordinary", "prevalent", "widespread", "ubiquitous", "mundane"),
        listOf("compel", "force", "coerce", "oblige", "impel", "drive"),
        listOf("complex", "complicated", "intricate", "elaborate", "tangled"),
        listOf("comprehend", "understand", "grasp", "fathom", "perceive", "discern"),
        listOf("conceal", "hide", "disguise", "mask", "obscure", "shroud"),
        listOf("condemn", "denounce", "censure", "reproach", "criticize", "blame"),
        listOf("confine", "restrict", "limit", "restrain", "curb", "constrain"),
        listOf("confirm", "verify", "validate", "corroborate", "ascertain", "affirm"),
        listOf("confuse", "bewilder", "perplex", "puzzle", "baffle", "muddle"),
        listOf("consequence", "result", "outcome", "effect", "aftermath", "impact"),
        listOf("conserve", "preserve", "protect", "safeguard", "maintain", "sustain"),
        listOf("constant", "continuous", "persistent", "perpetual", "incessant", "steady"),
        listOf("contaminate", "pollute", "taint", "corrupt", "infect", "spoil"),
        listOf("contemporary", "modern", "current", "present", "prevailing"),
        listOf("convey", "express", "transmit", "communicate", "impart", "deliver"),
        listOf("convince", "persuade", "induce", "sway", "reassure"),
        listOf("crucial", "vital", "essential", "pivotal", "critical", "indispensable"),
        listOf("damage", "harm", "impair", "injure", "undermine", "mar"),
        listOf("danger", "hazard", "peril", "risk", "jeopardy", "menace"),
        listOf("deceive", "trick", "mislead", "delude", "fool", "dupe"),
        listOf("decrease", "reduce", "diminish", "lessen", "shrink", "dwindle", "curtail"),
        listOf("defect", "flaw", "fault", "blemish", "shortcoming", "imperfection"),
        listOf("defer", "postpone", "delay", "suspend", "stall", "procrastinate"),
        listOf("deficient", "lacking", "inadequate", "insufficient", "scarce", "meager"),
        listOf("deliberate", "intentional", "calculated", "planned", "conscious"),
        listOf("delicate", "fragile", "brittle", "frail", "flimsy", "exquisite"),
        listOf("demonstrate", "show", "illustrate", "exhibit", "display", "manifest"),
        listOf("depict", "portray", "describe", "illustrate", "represent", "sketch"),
        listOf("deplete", "exhaust", "drain", "consume", "expend"),
        listOf("despise", "scorn", "detest", "loathe", "abhor", "disdain"),
        listOf("destroy", "ruin", "demolish", "wreck", "devastate", "eradicate"),
        listOf("deteriorate", "worsen", "decline", "degrade", "decay", "erode"),
        listOf("diligent", "hardworking", "industrious", "assiduous", "conscientious"),
        listOf("disclose", "reveal", "divulge", "expose", "unveil", "uncover"),
        listOf("disperse", "scatter", "spread", "dissipate", "diffuse", "dispel"),
        listOf("disregard", "ignore", "neglect", "overlook", "dismiss", "omit"),
        listOf("diverse", "varied", "various", "assorted", "manifold", "heterogeneous"),
        listOf("drastic", "radical", "severe", "extreme", "harsh", "stringent"),
        listOf("durable", "lasting", "sturdy", "enduring", "resilient", "robust"),
        listOf("eager", "keen", "avid", "enthusiastic", "ardent", "fervent"),
        listOf("economical", "thrifty", "frugal", "sparing", "affordable"),
        listOf("eliminate", "remove", "eradicate", "abolish", "wipe", "purge"),
        listOf("emerge", "appear", "arise", "surface", "loom", "materialize"),
        listOf("eminent", "distinguished", "prominent", "renowned", "illustrious", "notable"),
        listOf("emphasize", "stress", "highlight", "underscore", "accentuate"),
        listOf("encourage", "inspire", "motivate", "stimulate", "spur", "uplift"),
        listOf("endure", "bear", "tolerate", "withstand", "sustain", "persevere"),
        listOf("enormous", "huge", "vast", "immense", "massive", "gigantic", "colossal"),
        listOf("ephemeral", "fleeting", "transient", "brief", "temporary", "momentary"),
        listOf("evident", "obvious", "clear", "plain", "apparent", "lucid"),
        listOf("exceed", "surpass", "outstrip", "transcend", "excel", "eclipse"),
        listOf("excellent", "superb", "outstanding", "exceptional", "splendid", "marvelous"),
        listOf("expand", "enlarge", "broaden", "extend", "widen", "proliferate"),
        listOf("fatal", "deadly", "lethal", "mortal", "ruinous"),
        listOf("flourish", "thrive", "prosper", "bloom", "boom"),
        listOf("fluctuate", "vary", "shift", "waver", "oscillate", "swing"),
        listOf("generous", "charitable", "liberal", "lavish", "magnanimous", "munificent"),
        listOf("gloomy", "bleak", "dreary", "dismal", "morose", "melancholy"),
        listOf("hamper", "hinder", "impede", "obstruct", "thwart", "foil"),
        listOf("hostile", "antagonistic", "adverse", "belligerent", "aggressive"),
        listOf("humble", "modest", "meek", "unassuming", "lowly"),
        listOf("identical", "same", "alike", "equivalent", "uniform"),
        listOf("imminent", "impending", "approaching", "looming", "forthcoming"),
        listOf("impartial", "fair", "unbiased", "neutral", "objective", "equitable"),
        listOf("inevitable", "unavoidable", "inescapable", "certain", "destined"),
        listOf("inherent", "innate", "inborn", "intrinsic", "native", "indigenous"),
        listOf("intimidate", "frighten", "daunt", "threaten", "bully", "deter"),
        listOf("isolate", "separate", "segregate", "detach", "insulate", "quarantine"),
        listOf("lucrative", "profitable", "remunerative", "gainful", "rewarding"),
        listOf("monotonous", "boring", "tedious", "dull", "dreary", "repetitive"),
        listOf("naive", "innocent", "gullible", "credulous", "artless"),
        listOf("notorious", "infamous", "disreputable", "scandalous", "flagrant"),
        listOf("novel", "new", "original", "fresh", "innovative", "unprecedented"),
        listOf("obsolete", "outdated", "archaic", "antiquated", "defunct", "extinct"),
        listOf("obstinate", "stubborn", "rigid", "inflexible", "unyielding", "tenacious"),
        listOf("plausible", "credible", "believable", "reasonable", "convincing"),
        listOf("scarce", "rare", "sparse", "scanty", "meager", "deficient"),
        listOf("subtle", "delicate", "faint", "elusive", "nuanced", "slight"),
        listOf("trivial", "minor", "petty", "negligible", "insignificant", "frivolous"),
        listOf("urgent", "pressing", "imperative", "critical", "acute", "immediate")
    )

    private val CURATED_SYNONYM_INDEX: Map<String, Set<String>> by lazy {
        val map = HashMap<String, LinkedHashSet<String>>()
        for (group in CURATED_SYNONYM_GROUPS) {
            val clean = group.map { it.trim().lowercase(Locale.US) }.filter { it.length >= 2 }.distinct()
            for (w in clean) {
                val bucket = map.getOrPut(w) { LinkedHashSet() }
                for (other in clean) {
                    if (other != w) bucket.add(other)
                }
            }
        }
        map
    }

    private val CURATED_PHRASE_SYNONYM_GROUPS: List<List<String>> = listOf(
        listOf("as never before", "like never before", "unprecedentedly", "unprecedented"),
        listOf("take into account", "take into consideration", "consider", "allow for", "factor in"),
        listOf("give rise to", "lead to", "result in", "bring about", "cause", "trigger"),
        listOf("in terms of", "with respect to", "regarding", "concerning", "as for"),
        listOf("in accordance with", "in line with", "conform to", "comply with", "follow"),
        listOf("on account of", "because of", "due to", "owing to", "as a result of"),
        listOf("in addition to", "apart from", "besides", "as well as", "on top of"),
        listOf("carry out", "implement", "execute", "conduct", "perform"),
        listOf("deal with", "cope with", "handle", "tackle", "address"),
        listOf("make up for", "compensate for", "offset", "counterbalance"),
        listOf("result from", "stem from", "arise from", "originate from"),
        listOf("come up with", "put forward", "propose", "devise"),
        listOf("get rid of", "eliminate", "remove", "do away with", "discard"),
        listOf("in spite of", "despite", "regardless of", "notwithstanding"),
        listOf("at the expense of", "at the cost of", "at the sacrifice of"),
        listOf("be aware of", "be conscious of", "realize", "recognize"),
        listOf("be composed of", "consist of", "be made up of", "comprise"),
        listOf("in favor of", "in support of", "approve of", "endorse", "back"),
        listOf("in contrast to", "compared with", "as opposed to", "unlike"),
        listOf("for the sake of", "for the purpose of", "in order to"),
        listOf("by means of", "through", "via", "by way of"),
        listOf("in advance", "ahead of time", "beforehand", "previously"),
        listOf("at random", "randomly", "arbitrarily", "haphazardly"),
        listOf("in particular", "especially", "specifically", "particularly"),
        listOf("in general", "generally", "on the whole", "by and large"),
        listOf("as a result", "consequently", "therefore", "thus", "hence"),
        listOf("sooner or later", "eventually", "ultimately", "in the long run"),
        listOf("at once", "immediately", "right away", "instantly", "promptly"),
        listOf("all of a sudden", "suddenly", "abruptly", "unexpectedly"),
        listOf("little by little", "gradually", "step by step", "bit by bit"),
        listOf("on the contrary", "conversely", "by contrast", "in contrast"),
        listOf("in brief", "in short", "briefly", "in a word", "to sum up"),
        listOf("out of date", "outdated", "obsolete", "old-fashioned"),
        listOf("up to date", "modern", "current", "cutting-edge"),
        listOf("in vain", "fruitlessly", "to no avail", "unsuccessfully"),
        listOf("take advantage of", "make use of", "utilize", "exploit", "leverage"),
        listOf("pay attention to", "focus on", "concentrate on", "attend to"),
        listOf("rely on", "depend on", "count on", "bank on"),
        listOf("break out", "erupt", "flare up", "burst out"),
        listOf("put off", "postpone", "delay", "defer", "suspend"),
        listOf("turn down", "reject", "refuse", "decline", "dismiss"),
        listOf("figure out", "work out", "solve", "understand", "fathom"),
        listOf("point out", "indicate", "highlight", "specify"),
        listOf("look forward to", "anticipate", "expect", "await"),
        listOf("be bound to", "be certain to", "inevitably", "surely"),
        listOf("prior to", "before", "previous to", "ahead of"),
        listOf("as long as", "provided that", "on condition that"),
        listOf("even though", "although", "though", "albeit"),
        listOf("a great deal of", "a large amount of", "plenty of", "abundant"),
        listOf("in charge of", "responsible for", "in command of", "oversee"),
        listOf("bear in mind", "keep in mind", "remember", "commit to memory"),
        listOf("break down", "collapse", "fail", "decompose", "analyze"),
        listOf("cut down on", "reduce", "curtail", "slash", "trim"),
        listOf("come across", "encounter", "run into", "stumble upon"),
        listOf("call off", "cancel", "abort", "scrap"),
        listOf("account for", "explain", "justify", "make up", "constitute"),
        listOf("be concerned with", "relate to", "involve", "deal with"),
        listOf("on a regular basis", "regularly", "routinely", "periodically"),
        listOf("at ease", "relaxed", "comfortable", "unworried"),
        listOf("by chance", "by accident", "accidentally", "coincidentally"),
        listOf("on purpose", "deliberately", "intentionally", "purposely")
    )

    private val CURATED_PHRASE_SYNONYM_INDEX: Map<String, Set<String>> by lazy {
        val map = HashMap<String, LinkedHashSet<String>>()
        for (group in CURATED_PHRASE_SYNONYM_GROUPS) {
            val clean = group.map { it.trim().lowercase(Locale.US) }.filter { it.length >= 2 }.distinct()
            for (item in clean) {
                val bucket = map.getOrPut(item) { LinkedHashSet() }
                for (other in clean) {
                    if (other != item) bucket.add(other)
                }
            }
        }
        map
    }

    private val PHRASE_NON_LOOKUP_PLACEHOLDERS = setOf("sb", "sth", "etc")

    /**
     * 将短语拆分为可交互词元列表（保留原标点展示，同时提取清洗后的查询词，供长按气泡释义与双击查详）
     */
    fun tokenizePhraseForPeek(phrase: String): List<PhraseWordToken> {
        val rawTokens = phrase.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return rawTokens.map { raw ->
            val stripped = raw
                .trim { ch -> ch !in 'a'..'z' && ch !in 'A'..'Z' && ch != '\'' && ch != '-' }
                .replace(Regex("(?i)'s$"), "")
                .trim('\'', '-')
            val lower = stripped.lowercase(Locale.US)
            val isWord = lower.length >= 2 &&
                lower !in PHRASE_NON_LOOKUP_PLACEHOLDERS &&
                lower.any { it in 'a'..'z' }
            PhraseWordToken(
                displayText = raw,
                lookupWord = if (isWord) stripped else "",
                isLookupable = isWord
            )
        }
    }

    /**
     * 离线瞬时单点查词（供短语内长按任意单词弹释义气泡使用，含不规则动词与常见曲折词形还原）
     */
    suspend fun quickLookupWordPeek(
        wordRaw: String,
        activeByLower: Map<String, WordItem> = emptyMap()
    ): QuickWordPeekResult = withContext(Dispatchers.IO) {
        val clean = wordRaw.trim()
            .trim { ch -> ch !in 'a'..'z' && ch !in 'A'..'Z' && ch != '\'' && ch != '-' }
            .replace(Regex("(?i)'s$"), "")
            .trim('\'', '-')
        val lower = clean.lowercase(Locale.US)
        if (lower.isEmpty()) {
            return@withContext QuickWordPeekResult(wordRaw.trim(), "", "", "", "无法识别词条", false)
        }

        val probes = LinkedHashSet<String>()
        probes.add(lower)
        IrregularVerbCatalog.lookup(lower)?.base?.lowercase(Locale.US)?.let { probes.add(it) }
        if (lower.endsWith("ies") && lower.length > 4) probes.add(lower.dropLast(3) + "y")
        if (lower.endsWith("ied") && lower.length > 4) probes.add(lower.dropLast(3) + "y")
        if (lower.endsWith("es") && lower.length > 3) probes.add(lower.dropLast(2))
        if (lower.endsWith("s") && lower.length > 3 && !lower.endsWith("ss")) probes.add(lower.dropLast(1))
        if (lower.endsWith("ed") && lower.length > 4) {
            probes.add(lower.dropLast(2))
            probes.add(lower.dropLast(1))
        }
        if (lower.endsWith("ing") && lower.length > 5) {
            val stem = lower.dropLast(3)
            probes.add(stem)
            probes.add(stem + "e")
            if (stem.length >= 3 && stem[stem.length - 1] == stem[stem.length - 2]) {
                probes.add(stem.dropLast(1))
            }
        }

        for (probe in probes) {
            lookupCandidateMeta(probe, activeByLower)?.let { meta ->
                return@withContext QuickWordPeekResult(
                    displayWord = clean,
                    queryWord = meta.word.ifBlank { probe },
                    phonetic = formatSlashPhonetic(meta.phonetic),
                    pos = meta.pos,
                    meaning = meta.meaning,
                    found = true
                )
            }
        }

        QuickWordPeekResult(
            displayWord = clean,
            queryWord = clean,
            phonetic = "",
            pos = "",
            meaning = "本地词库暂未收录，双击可完整检索",
            found = false
        )
    }

    private val SYNONYM_CHINESE_STOPWORDS = setOf(
        "东西", "事情", "人们", "一种", "方面", "情况", "方式", "进行", "可以",
        "具有", "产生", "成为", "表示", "用于", "关于", "属于", "其他", "相关",
        "部分", "一般", "某种", "作为", "使之", "变得", "状态", "过程", "行为",
        "性质", "关系", "作用", "程度", "结果", "原因", "方法", "事物", "人物"
    )

    // 高频四六级 / 雅思经典形近易混词速记辨析表
    private val CURATED_CONFUSABLE_TIPS: Map<String, String> = mapOf(
        "commend" to "e = excellent（优秀 → 称赞，表扬）",
        "command" to "a = authority（权威 → 命令，指挥）",
        "comment" to "ment 联想到 mind/mental（发表想法 → 评论）",
        "commence" to "com(共同)+mence(开始) → 着手，开始",
        "adapt" to "a = adjust（调整自己去适应；改编）",
        "adopt" to "o = option（选择采纳；收养）",
        "adept" to "e = expert（专家般的 → 熟练的，擅长的）",
        "affect" to "a = action（动词：影响，感动）",
        "effect" to "e = end（结果 → 名词：效果，影响）",
        "alter" to "er 动词尾：改变，修改（contrast: altar 祭坛）",
        "altar" to "ar 象形“坛”：祭坛，圣坛",
        "apply" to "ap+ply(折叠→贴近)：申请；应用",
        "imply" to "im(向内)+ply(折进)：暗指，意味着",
        "comply" to "com(共同)+ply(顺从)：遵守，服从",
        "reply" to "re(回)+ply(折回)：回答，答复",
        "supply" to "sup(向上)+ply(填满)：供应，补给",
        "approve" to "ap+prove(证实好) → 赞成，批准",
        "improve" to "im(进入)+prove(更好) → 改善，提高",
        "disprove" to "dis(否定)+prove → 反驳，证明有误",
        "compliment" to "i = I like it（赞美，恭维）",
        "complement" to "e = complete（补足，补充物）",
        "principal" to "pal = 伙伴/校长（主要的；校长；本金）",
        "principle" to "ple = rule（原则，原理，信条）",
        "stationary" to "a = stand（站立不动 → 静止的）",
        "stationery" to "e = envelope/pen（信封/笔 → 文具）",
        "desert" to "一个 s 像孤单沙漠（沙漠；抛弃）",
        "dessert" to "两个 s 甜点想吃两份（餐后甜点）",
        "council" to "cil = 委员会，市政议会（机构名词）",
        "counsel" to "sel = 忠告，律师，劝告",
        "emigrate" to "e = exit（移出本国，移居国外）",
        "immigrate" to "im = in（移入他国，入境定居）",
        "allusion" to "allude 的名词：暗指，典故",
        "illusion" to "il(坏)+lus(玩弄视觉) → 幻觉，错觉",
        "assure" to "as+sure：向人保证、使某人放心",
        "ensure" to "en+sure：确保某事发生",
        "insure" to "in+sure：给……上保险",
        "conscience" to "science 藏在心里 → 良心，道德心",
        "conscious" to "ous 形容词尾 → 有意识的，清醒的",
        "discrete" to "t 把两个 e 隔开 → 分离的，离散的",
        "discreet" to "两个 e 悄悄靠一起 → 谨慎的，慎重的",
        "elicit" to "e(出)+licit → 引出，探出（真相/反应）",
        "illicit" to "il(不)+licit(合法) → 非法的，违禁的",
        "eminent" to "e(突出)+min → 杰出的，显赫的",
        "imminent" to "im(迫近)+min → 即将来临的，逼近的",
        "ingenious" to "genius(天才) → 精巧的，有独创性的",
        "ingenuous" to "genuine(真诚) → 天真的，坦率的",
        "lose" to "少一个 o（丢失，输掉，动词）",
        "loose" to "两个 o 松垮垮（松的，宽松的）",
        "moral" to "道德的，寓意（名词/形容词）",
        "morale" to "带 e 士气高昂（士气，斗志）",
        "personal" to "person+al → 个人的，私人的",
        "personnel" to "双 n 很多人 → 全体人员，人事部门",
        "precede" to "pre(在前)+cede(走) → 在……之前，领先",
        "proceed" to "pro(向前)+ceed(走) → 继续进行，前进",
        "prescribe" to "pre(提前)+scribe(写) → 开处方，规定",
        "proscribe" to "pro(公开)+scribe → 禁止，排斥",
        "quiet" to "et 结尾：安静的，平静的",
        "quite" to "te 结尾：相当，完全（副词）",
        "respectable" to "able(值得) → 体面的，值得尊敬的",
        "respectful" to "ful(充满) → 恭敬的，有礼貌的",
        "respective" to "ive → 各自的，分别的",
        "sensible" to "sense(理性)+ible → 明智的，合情理的",
        "sensitive" to "sense(感觉)+itive → 敏感的，灵敏的",
        "statue" to "u 像底座上的雕像（雕像，塑像）",
        "status" to "us：地位，身份，状态",
        "statute" to "tute 联想 institute（法规，法令）",
        "through" to "穿过，通过（介词）",
        "thorough" to "多一个 o 更全面 → 彻底的，详尽的",
        "vocation" to "voc(声音/召唤) → 职业，使命",
        "vacation" to "vac(空出) → 假期，休假",
        "wander" to "a 像四处溜达 → 漫步，徘徊，走神",
        "wonder" to "o 像张嘴惊叹 → 想知道，奇迹",
        "accept" to "ac(朝向)+cept(拿) → 接受，认可",
        "except" to "ex(向外)+cept(拿) → 除……之外",
        "access" to "ac(靠近)+cess(走) → 通道，使用权",
        "excess" to "ex(超出)+cess(走) → 过量，过度",
        "advise" to "se 结尾多为动词：建议，劝告",
        "advice" to "ce 结尾为名词：建议，忠告（不可数）",
        "angel" to "gel 天使（angel）；angle 角（triangle）",
        "angle" to "gle = triangle（角度，立场）",
        "dairy" to "ai 像牛奶桶（乳制品，奶牛场）",
        "diary" to "i = I write（日记，日记本）",
        "decent" to "体面的，像样的，正派的",
        "descent" to "de(向下)+scent(爬) → 下降，血统",
        "dissent" to "dis(不同)+sent(感觉) → 异议，反对",
        "device" to "ce 名词：装置，设备，策略",
        "devise" to "se 动词：设计，发明，图谋",
        "economic" to "经济学的，经济上的",
        "economical" to "al 联想 save → 节俭的，经济的",
        "eligible" to "e+lig(选) → 符合条件的，合格的",
        "illegible" to "il(不)+leg(读) → 字迹模糊难辨的",
        "expand" to "ex+pand(展开) → 扩大，膨胀",
        "expend" to "ex+pend(花费) → 花费，消耗",
        "extend" to "ex+tend(伸展) → 延伸，延长（动词）",
        "extent" to "t 结尾名词：程度，范围",
        "tend" to "v. 倾向于，易于；照料，照管",
        "tender" to "adj. 温柔的，嫩的；v. 提出，投标（比 tend 多 -er）",
        "tent" to "n. 帐篷（末尾 t 像支起的帐篷顶）",
        "tense" to "adj. 紧张的，拉紧的；n. 时态",
        "trend" to "n. 趋势，潮流（多 r：潮流滚动）",
        "formally" to "formal+ly → 正式地",
        "formerly" to "former+ly → 从前，以前",
        "industrial" to "工业的，产业的",
        "industrious" to "ous 勤奋的，刻苦的",
        "literal" to "letter(字母) → 字面的，逐字的",
        "literary" to "文学的，文艺的",
        "literate" to "有文化的，能读写的",
        "medal" to "d 奖牌，勋章（gold medal）",
        "meddle" to "双 d 多管闲事 → 干涉，管闲事",
        "metal" to "金属（heavy metal）",
        "prosecute" to "pro+secute(追随到底) → 起诉，检举",
        "persecute" to "per(彻底)+secute → 迫害，折磨",
        "cite" to "c = quote（引用，传唤）",
        "site" to "s = spot（地点，遗址，网站）",
        "sight" to "igh 联想到 light（视力，景象）",
        "coarse" to "a 粗糙的，粗俗的",
        "course" to "u 课程，进程，航线",
        "raise" to "及物动词：举起，抚养，筹集",
        "rise" to "不及物动词：上升，上涨，起床",
        "suit" to "西装；适合（动词/名词）",
        "suite" to "带 e 豪华套房（套房，一套）",
        "confirm" to "con+firm(坚定) → 证实，确认",
        "conform" to "con+form(形状一致) → 遵守，顺从",
        "preserve" to "pre(提前)+serve → 保护，保存",
        "reserve" to "re(留回)+serve → 预订，保留，储备",
        "deserve" to "de+serve → 应受，值得",
        "observe" to "ob+serve(看) → 观察，遵守，庆祝",
        "conserve" to "con(共同)+serve → 节约，保护（资源）",
        "attribute" to "at+tribute(给予) → 归因于；属性",
        "contribute" to "con(共同)+tribute → 贡献，投稿，促成",
        "distribute" to "dis(分开)+tribute → 分发，分配",
        "tribute" to "颂词，致敬，贡品"
    )

    // 高频核心词的经典多级派生补充（确保即使离线词表缺稀缺连字符或二级词，阶梯进化树依然饱满完整）
    private val CURATED_FAMILY_SUPPLEMENTS: Map<String, List<Triple<String, String, String>>> = mapOf(
        "command" to listOf(
            Triple("commander", "n.", "指挥官，司令官"),
            Triple("commandment", "n.", "戒律，法令"),
            Triple("commanding", "adj.", "威严的，居高临下的"),
            Triple("commander-in-chief", "n.", "总司令，最高统帅"),
            Triple("commandership", "n.", "指挥官职位，统帅权")
        ),
        "commander" to listOf(
            Triple("commander-in-chief", "n.", "总司令，最高统帅"),
            Triple("commandership", "n.", "指挥官职位，统帅权")
        ),
        "act" to listOf(
            Triple("active", "adj.", "积极的，活跃的"),
            Triple("action", "n.", "行动，作用"),
            Triple("actor", "n.", "男演员，行动者"),
            Triple("actively", "adv.", "积极地，活跃地"),
            Triple("activity", "n.", "活动，活跃度"),
            Triple("inactive", "adj.", "不活跃的，闲置的"),
            Triple("activate", "v.", "激活，启动"),
            Triple("activation", "n.", "激活，活化"),
            Triple("deactivate", "v.", "停用，使无效"),
            Triple("react", "v.", "反应，回应"),
            Triple("reaction", "n.", "反应，反作用"),
            Triple("interact", "v.", "互动，相互作用"),
            Triple("interaction", "n.", "互动，交流"),
            Triple("interactive", "adj.", "交互式的，互动的")
        ),
        "active" to listOf(
            Triple("actively", "adv.", "积极地，活跃地"),
            Triple("activity", "n.", "活动，活跃度"),
            Triple("inactive", "adj.", "不活跃的，闲置的"),
            Triple("activate", "v.", "激活，启动"),
            Triple("activation", "n.", "激活，活化"),
            Triple("deactivate", "v.", "停用，使无效")
        ),
        "activate" to listOf(
            Triple("activation", "n.", "激活，活化"),
            Triple("deactivate", "v.", "停用，使无效"),
            Triple("reactivate", "v.", "重新激活，重启")
        ),
        "apply" to listOf(
            Triple("applicant", "n.", "申请人"),
            Triple("application", "n.", "申请；应用，程序"),
            Triple("applicable", "adj.", "适用的，可应用的"),
            Triple("inapplicable", "adj.", "不适用的"),
            Triple("applicability", "n.", "适用性")
        ),
        "adapt" to listOf(
            Triple("adaptation", "n.", "适应；改编本"),
            Triple("adaptable", "adj.", "能适应的，适应性强的"),
            Triple("adaptability", "n.", "适应能力"),
            Triple("adaptive", "adj.", "自适应的，适应性的"),
            Triple("adapter", "n.", "适配器，转接器")
        ),
        "approve" to listOf(
            Triple("approval", "n.", "批准，赞成"),
            Triple("disapprove", "v.", "不赞成，反对"),
            Triple("disapproval", "n.", "不赞成，反对"),
            Triple("approved", "adj.", "经核准的，公认的")
        )
    )

    // 高频四六级 / 雅思核心词常用短语搭配兜底表
    private val CURATED_COMMON_PHRASES: Map<String, List<Pair<String, String>>> = mapOf(
        "command" to listOf(
            "in command of" to "掌控，指挥，控制",
            "at one's command" to "听某人支配；熟练掌握",
            "have a good command of" to "精通，熟练掌握（语言/技能）",
            "take command of" to "接管指挥权，开始领导"
        ),
        "commander" to listOf(
            "commander-in-chief" to "总司令，最高统帅",
            "field commander" to "战地指挥官",
            "deputy commander" to "副司令，副指挥官"
        ),
        "act" to listOf(
            "act as" to "充当，担任，起……作用",
            "act on" to "按照……行事；对……起作用",
            "in the act of" to "正在做……的过程中",
            "act out" to "把……演出来；付诸行动"
        ),
        "active" to listOf(
            "take an active part in" to "积极参与",
            "active role" to "积极作用，主动角色",
            "stay active" to "保持活跃"
        ),
        "apply" to listOf(
            "apply for" to "申请（职位、签证、奖学金等）",
            "apply to" to "适用于；向……提出申请",
            "apply oneself to" to "致力于，专心于"
        ),
        "adapt" to listOf(
            "adapt to" to "适应（新环境、变化）",
            "adapt ... for" to "把……改编成",
            "adapt ... from" to "根据……改编"
        ),
        "approve" to listOf(
            "approve of" to "赞成，同意，认可",
            "meet with approval" to "获得批准/赞许"
        ),
        "affect" to listOf(
            "adversely affect" to "产生不利影响",
            "be deeply affected by" to "深受……感动/影响"
        ),
        "effect" to listOf(
            "take effect" to "生效，起作用",
            "in effect" to "实际上；正在实施中",
            "come into effect" to "开始生效，正式实施",
            "side effect" to "副作用"
        ),
        "alter" to listOf(
            "alter one's mind" to "改变主意",
            "alter the course of" to "改变……的进程"
        ),
        "commit" to listOf(
            "commit oneself to" to "致力于，承诺做某事",
            "commit a crime" to "犯罪",
            "commit to memory" to "牢记，背熟"
        ),
        "conform" to listOf(
            "conform to" to "遵守，符合（规则/标准）",
            "conform with" to "与……一致"
        ),
        "confirm" to listOf(
            "confirm a reservation" to "确认预订",
            "confirm one's suspicion" to "证实某人的怀疑"
        ),
        "credit" to listOf(
            "give credit to" to "称赞，归功于；相信",
            "to one's credit" to "值得赞扬的是",
            "on credit" to "赊账，分期付款"
        ),
        "campaign" to listOf(
            "launch a campaign" to "发起运动/活动",
            "election campaign" to "竞选活动",
            "advertising campaign" to "广告宣传活动"
        ),
        "charge" to listOf(
            "in charge of" to "负责，主管",
            "take charge of" to "接管，负责",
            "free of charge" to "免费",
            "charge sb. with" to "指控某人犯有……"
        ),
        "account" to listOf(
            "take into account" to "考虑到，顾及",
            "on account of" to "由于，因为",
            "account for" to "解释说明；占（比例）",
            "on no account" to "绝不，切勿"
        ),
        "accord" to listOf(
            "in accordance with" to "依照，与……一致",
            "of one's own accord" to "自愿地，主动地",
            "with one accord" to "一致地"
        ),
        "access" to listOf(
            "have access to" to "有权使用，有机会接触",
            "gain access to" to "获得进入/访问权限",
            "easy of access" to "容易接近的"
        ),
        "advantage" to listOf(
            "take advantage of" to "充分利用；占……便宜",
            "have an advantage over" to "比……更有优势",
            "to one's advantage" to "对某人有利"
        ),
        "attention" to listOf(
            "pay attention to" to "注意，关注",
            "draw attention to" to "引起对……的注意",
            "bring to one's attention" to "提请某人注意"
        ),
        "base" to listOf(
            "be based on" to "以……为基础，基于",
            "on a regular basis" to "定期地，按常规"
        ),
        "bear" to listOf(
            "bear in mind" to "牢记在心",
            "bear out" to "证实，支持",
            "bear with" to "忍耐，容忍"
        ),
        "break" to listOf(
            "break down" to "出故障；崩溃；分解",
            "break out" to "爆发，突发",
            "break through" to "突破，冲破",
            "break up" to "分手；解散；打碎"
        ),
        "bring" to listOf(
            "bring about" to "引起，导致",
            "bring up" to "抚养；提出（话题）",
            "bring out" to "出版；使显现",
            "bring forward" to "提前；提出（建议）"
        ),
        "call" to listOf(
            "call off" to "取消",
            "call for" to "需要，要求；呼吁",
            "call on" to "拜访；号召"
        ),
        "carry" to listOf(
            "carry out" to "执行，实施，贯彻",
            "carry on" to "继续进行",
            "carry through" to "完成，度过难关"
        ),
        "catch" to listOf(
            "catch up with" to "赶上，追上",
            "catch on" to "流行起来；理解",
            "catch sight of" to "突然看见"
        ),
        "come" to listOf(
            "come across" to "偶然遇见，无意发现",
            "come up with" to "想出，提出（主意/方案）",
            "come into being" to "形成，产生",
            "come to terms with" to "妥协，接受现实"
        ),
        "cut" to listOf(
            "cut down on" to "削减，减少（开支/摄入）",
            "cut off" to "切断，中断",
            "cut out" to "剪掉；戒除，停止"
        ),
        "deal" to listOf(
            "deal with" to "处理，应对；涉及",
            "a great deal of" to "大量的（接不可数名词）"
        ),
        "depend" to listOf(
            "depend on" to "依靠，取决于",
            "it all depends" to "视情况而定"
        ),
        "draw" to listOf(
            "draw a conclusion" to "得出结论",
            "draw up" to "起草，拟定；停下",
            "draw on" to "利用，凭借"
        ),
        "drop" to listOf(
            "drop out of" to "退出，辍学",
            "drop by" to "顺道拜访",
            "drop off" to "下降；打盹；顺路放下"
        ),
        "fall" to listOf(
            "fall behind" to "落后，拖欠",
            "fall short of" to "达不到，低于预期",
            "fall apart" to "崩溃，瓦解"
        ),
        "figure" to listOf(
            "figure out" to "弄明白，计算出，解决",
            "key figure" to "关键人物"
        ),
        "get" to listOf(
            "get over" to "克服，从……中恢复",
            "get rid of" to "摆脱，除去",
            "get across" to "使被理解，传达清楚",
            "get along with" to "与……相处融洽"
        ),
        "give" to listOf(
            "give rise to" to "引起，导致",
            "give way to" to "让位于；向……屈服",
            "give in" to "屈服，让步",
            "give off" to "发出（气味、光、热）"
        ),
        "go" to listOf(
            "go through" to "经历，经受；仔细检查",
            "go in for" to "参加；爱好，从事",
            "go ahead" to "前进；开始，继续"
        ),
        "hand" to listOf(
            "on the other hand" to "另一方面",
            "hand in" to "上交，提交",
            "at hand" to "在手边，即将到来",
            "hand down" to "流传下来，移交"
        ),
        "hang" to listOf(
            "hang on" to "坚持，抓紧；稍等",
            "hang up" to "挂断电话；悬挂",
            "hang out" to "闲逛，常去某处"
        ),
        "hold" to listOf(
            "hold back" to "抑制，阻挡；隐瞒",
            "hold on to" to "紧紧抓住，保留",
            "hold up" to "耽搁，支撑；抢劫"
        ),
        "keep" to listOf(
            "keep up with" to "跟上，不落后",
            "keep track of" to "记录，跟踪……的动态",
            "keep in mind" to "牢记，记住",
            "keep off" to "避开，不接近"
        ),
        "lay" to listOf(
            "lay off" to "解雇，裁员",
            "lay emphasis on" to "强调，重视",
            "lay the foundation for" to "为……奠定基础"
        ),
        "lead" to listOf(
            "lead to" to "导致，通向",
            "take the lead" to "带头，处于领先地位"
        ),
        "leave" to listOf(
            "leave out" to "遗漏，省去",
            "leave behind" to "留下，把……抛在后面"
        ),
        "look" to listOf(
            "look forward to" to "期待，盼望",
            "look into" to "调查，研究",
            "look up to" to "尊敬，敬仰",
            "look down upon" to "轻视，看不起"
        ),
        "make" to listOf(
            "make sense" to "有道理，讲得通",
            "make up for" to "弥补，补偿",
            "make use of" to "利用，使用",
            "make out" to "辨认出，理解；填写"
        ),
        "pass" to listOf(
            "pass away" to "去世，消逝",
            "pass down" to "代代相传",
            "pass out" to "昏倒；分发"
        ),
        "pay" to listOf(
            "pay off" to "还清债务；取得成功，得到回报",
            "pay tribute to" to "向……致敬，赞颂"
        ),
        "pick" to listOf(
            "pick up" to "捡起；接载；无意学会；好转",
            "pick out" to "挑选出，辨认出"
        ),
        "point" to listOf(
            "point out" to "指出，指明",
            "to the point" to "切题，中肯",
            "on the point of" to "正要……之际"
        ),
        "pull" to listOf(
            "pull through" to "渡过难关，康复",
            "pull off" to "成功做成（难事）",
            "pull over" to "靠边停车"
        ),
        "put" to listOf(
            "put forward" to "提出（建议、观点）",
            "put off" to "推迟，拖延",
            "put up with" to "忍受，容忍",
            "put into practice" to "付诸实践"
        ),
        "run" to listOf(
            "run out of" to "用完，耗尽",
            "run into" to "偶然遇见；遭遇（困难）",
            "in the long run" to "从长远来看"
        ),
        "set" to listOf(
            "set up" to "建立，创立，安排",
            "set aside" to "留出，拨出；把……放一边",
            "set out" to "出发；着手开始"
        ),
        "stand" to listOf(
            "stand out" to "突出，显眼，杰出",
            "stand for" to "代表，象征；容忍",
            "stand by" to "支持；袖手旁观；待命"
        ),
        "take" to listOf(
            "take over" to "接管，接任",
            "take into account" to "考虑到，顾及",
            "take for granted" to "认为……理所当然",
            "take off" to "起飞；脱下；突然成功"
        ),
        "turn" to listOf(
            "turn out" to "结果是，证明是；生产",
            "turn down" to "拒绝；调低（音量）",
            "in turn" to "依次，轮流；反过来",
            "turn to" to "求助于，转向"
        ),
        "work" to listOf(
            "work out" to "解决，算出；锻炼；进展顺利",
            "at work" to "在工作；在起作用"
        )
    )

    /**
     * 快速词干/词根归一化键（供 SQLite idx_words_root_key 索引与家族聚合使用）
     */
    fun computeRoughRootKey(rawWord: String): String {
        var s = rawWord.trim().lowercase(Locale.US)
        if (s.isEmpty() || s.contains(" ")) return ""

        for (pref in COMMON_PREFIXES) {
            if (s.startsWith(pref) && s.length - pref.length >= 4) {
                s = s.removePrefix(pref)
                break
            }
        }
        repeat(2) {
            var stripped = false
            for (suf in ROUGH_ROOT_SUFFIXES) {
                if (s.endsWith(suf) && s.length - suf.length >= 4) {
                    var next = s.dropLast(suf.length)
                    if (next.length >= 4 && next[next.length - 1] == next[next.length - 2] &&
                        next.last() !in setOf('l', 's', 'f', 'z')
                    ) {
                        next = next.dropLast(1)
                    }
                    if (next.endsWith("i") && next.length >= 4) {
                        next = next.dropLast(1) + "y"
                    }
                    s = next
                    stripped = true
                    break
                }
            }
            if (!stripped) return@repeat
        }
        return s
    }

    /**
     * 统一实时搜索（当前词书优先 + 全局词书 + SQLite 索引 + BuiltinEcDictProvider 兜底）
     */
    suspend fun searchUnified(
        rawQuery: String,
        activeWordbook: Wordbook?,
        activeWords: List<WordItem>,
        allGlobalWords: List<WordItem>,
        limit: Int = 35
    ): List<WordSearchMatch> = withContext(Dispatchers.IO) {
        val q = rawQuery.trim()
        if (q.isEmpty()) return@withContext emptyList()

        val qLower = q.lowercase(Locale.US)
        val hasChinese = q.any { it in '\u4E00'..'\u9FFF' }
        val activeChapters = activeWordbook?.chapters.orEmpty()
        val activeBookTitle = activeWordbook?.title.orEmpty()

        fun resolveUnitCode(item: WordItem): String {
            if (activeChapters.isEmpty()) return ""
            val idx = activeChapters.indexOfFirst {
                it.id == item.chapterId || (item.chapterName.isNotBlank() && it.name.trim() == item.chapterName.trim())
            }
            return if (idx >= 0) WordbookRepository.formatUnitCode(activeChapters, idx) else ""
        }

        val matchMap = LinkedHashMap<String, Pair<Int, WordSearchMatch>>()

        fun offerMatch(priority: Int, match: WordSearchMatch) {
            val key = match.word.trim().lowercase(Locale.US)
            if (key.isEmpty()) return
            val existing = matchMap[key]
            if (existing == null || priority < existing.first) {
                matchMap[key] = priority to match
            } else if (existing.second.phonetic.isBlank() && match.phonetic.isNotBlank()) {
                matchMap[key] = existing.first to existing.second.copy(phonetic = match.phonetic)
            }
        }

        // 1. 当前激活词书匹配（带精准单元号）
        for (item in activeWords) {
            val w = item.word.trim()
            if (w.isEmpty()) continue
            val wl = w.lowercase(Locale.US)
            val norm = DatabasePosNormalizer.normalizeWordItem(item, dbLookupFallback = false)
            val meaning = norm.meaning.ifBlank { item.meaning }
            val pos = norm.pos.ifBlank { item.pos.ifBlank { item.partOfSpeech } }
            val hitPriority = when {
                !hasChinese && wl == qLower -> 0
                !hasChinese && wl.startsWith(qLower) -> 1
                hasChinese && meaning.contains(q) -> 2
                !hasChinese && qLower.length >= 3 && wl.contains(qLower) -> 5
                else -> -1
            }
            if (hitPriority >= 0) {
                offerMatch(
                    hitPriority,
                    WordSearchMatch(
                        word = w,
                        phonetic = item.phonetic.trim(),
                        pos = pos,
                        meaning = meaning,
                        wordbookTitle = activeBookTitle,
                        unitCode = resolveUnitCode(item),
                        chapterName = item.chapterName,
                        studyStatus = item.studyStatus,
                        inCurrentWordbook = true
                    )
                )
            }
        }

        // 2. 全局已学 R 轨词条补充
        for (item in allGlobalWords) {
            val w = item.word.trim()
            if (w.isEmpty()) continue
            val wl = w.lowercase(Locale.US)
            if (wl in matchMap) continue
            val norm = DatabasePosNormalizer.normalizeWordItem(item, dbLookupFallback = false)
            val meaning = norm.meaning.ifBlank { item.meaning }
            val pos = norm.pos.ifBlank { item.pos.ifBlank { item.partOfSpeech } }
            val hitPriority = when {
                !hasChinese && wl == qLower -> 1
                !hasChinese && wl.startsWith(qLower) -> 3
                hasChinese && meaning.contains(q) -> 4
                else -> -1
            }
            if (hitPriority >= 0) {
                offerMatch(
                    hitPriority,
                    WordSearchMatch(
                        word = w,
                        phonetic = item.phonetic.trim(),
                        pos = pos,
                        meaning = meaning,
                        wordbookTitle = item.chapterName.substringBefore(" · ").ifBlank { "" },
                        studyStatus = item.studyStatus,
                        inCurrentWordbook = false
                    )
                )
            }
        }

        // 3. SQLite 主库毫秒级索引检索
        val sqlMatches = LexiconSqliteEngine.searchQuick(q, limit = limit)
        for (entry in sqlMatches) {
            val w = entry.text.trim()
            if (w.isEmpty()) continue
            val wl = w.lowercase(Locale.US)
            val ext = DatabasePosNormalizer.extractAndNormalize(w, entry.pos, entry.meaningZh, entry.rawDefinition, allowDbLookup = false)
            val priority = when {
                !hasChinese && wl == qLower -> 2
                !hasChinese && wl.startsWith(qLower) -> 4
                hasChinese && entry.meaningZh.contains(q) -> 6
                else -> 8
            }
            offerMatch(
                priority,
                WordSearchMatch(
                    word = w,
                    phonetic = entry.phoneticUs.ifBlank { entry.phoneticUk }.trim(),
                    pos = ext.pos,
                    meaning = ext.cleanMeaning.ifBlank { entry.meaningZh },
                    wordbookTitle = entry.lastWordbookTitle,
                    studyStatus = entry.studyStatus,
                    inCurrentWordbook = false
                )
            )
        }

        // 4. BuiltinEcDictProvider 精确兜底
        if (!hasChinese && qLower !in matchMap) {
            BuiltinEcDictProvider.find(q)?.let { d ->
                val ext = DatabasePosNormalizer.extractAndNormalize(d.word, "", d.meaning, allowDbLookup = false)
                offerMatch(
                    2,
                    WordSearchMatch(
                        word = d.word,
                        phonetic = d.phonetic,
                        pos = ext.pos,
                        meaning = ext.cleanMeaning.ifBlank { d.meaning }
                    )
                )
            }
        }

        matchMap.values
            .sortedWith(
                compareBy<Pair<Int, WordSearchMatch>> { it.first }
                    .thenByDescending { it.second.inCurrentWordbook }
                    .thenBy { it.second.word.length }
                    .thenBy { it.second.word.lowercase(Locale.US) }
            )
            .take(limit)
            .map { it.second }
    }

    /**
     * 构建单词全维度词典详情：主词头 + 多词性释义 + 以当前词为中心的无限级递归家族树 + 常用短语 + 拼写相近词
     */
    suspend fun buildDetail(
        targetWordRaw: String,
        activeWordbook: Wordbook?,
        activeWords: List<WordItem>
    ): WordDictionaryDetail = withContext(Dispatchers.IO) {
        val cleanTarget = targetWordRaw.trim()
        val targetLower = cleanTarget.lowercase(Locale.US)

        val activeChapters = activeWordbook?.chapters.orEmpty()
        val activeBookTitle = activeWordbook?.title.orEmpty()
        val activeByLower = activeWords.associateBy { it.word.trim().lowercase(Locale.US) }

        fun unitCodeOf(item: WordItem?): String {
            if (item == null || activeChapters.isEmpty()) return ""
            val idx = activeChapters.indexOfFirst {
                it.id == item.chapterId || (item.chapterName.isNotBlank() && it.name.trim() == item.chapterName.trim())
            }
            return if (idx >= 0) WordbookRepository.formatUnitCode(activeChapters, idx) else ""
        }

        val activeItem = activeByLower[targetLower]
        val sqlEntry = LexiconSqliteEngine.lookupSync(cleanTarget)
        val builtinEntry = BuiltinEcDictProvider.find(cleanTarget)

        val displayWord = activeItem?.word?.trim()?.takeIf { it.isNotEmpty() }
            ?: sqlEntry?.text?.trim()?.takeIf { it.isNotEmpty() }
            ?: builtinEntry?.word?.trim()?.takeIf { it.isNotEmpty() }
            ?: cleanTarget

        val rawPhonetic = listOf(
            activeItem?.phonetic.orEmpty(),
            sqlEntry?.phoneticUs.orEmpty(),
            sqlEntry?.phoneticUk.orEmpty(),
            builtinEntry?.phonetic.orEmpty()
        ).firstOrNull { it.isNotBlank() }.orEmpty().trim()

        val rawPos = listOf(
            activeItem?.pos.orEmpty(),
            activeItem?.partOfSpeech.orEmpty(),
            sqlEntry?.pos.orEmpty()
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        val rawMeaning = listOf(
            activeItem?.meaning.orEmpty(),
            sqlEntry?.meaningZh.orEmpty(),
            builtinEntry?.meaning.orEmpty()
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        val segments = DatabasePosNormalizer.extractPosSegments(
            word = displayWord,
            rawPos = rawPos,
            rawMeaning = rawMeaning.ifBlank { sqlEntry?.rawDefinition.orEmpty() }
        )

        val isSingleWord = !targetLower.contains(" ") && targetLower.length >= 2
        val aiRecord = if (targetLower.length >= 2) {
            LexiconSqliteEngine.getAiWordRelationSync(targetLower)
        } else {
            null
        }

        // 1. 构建以当前词为中心的无限级递归家族树（优先命中 AI 精校表，空数组显式压制旧规则误报；短语仅在命中 AI 记录时构树）
        val familyTree = when {
            aiRecord != null -> buildAiVerifiedFamilyTree(
                displayWord = displayWord,
                targetSegments = segments,
                aiRecord = aiRecord,
                activeByLower = activeByLower
            )
            isSingleWord -> buildWordFamilyTree(
                targetWord = displayWord,
                targetSegments = segments,
                activeByLower = activeByLower
            )
            else -> null
        }

        // 2. 构建常用短语（词书短语优先 + SQLite phrases_dictionary + 内置搭配兜底）
        val commonPhrases = if (isSingleWord) {
            findCommonPhrases(
                targetWord = displayWord,
                activeBookTitle = activeBookTitle,
                activeWords = activeWords,
                unitCodeResolver = { unitCodeOf(it) }
            )
        } else {
            emptyList()
        }

        // 3. 递归收集家族树全部词条（含母词与所有各级子节点），确保不混入下方拼写相近词
        val familyExcludedKeys = HashSet<String>().apply {
            add(targetLower)
            if (familyTree != null) {
                add(familyTree.centerWord.lowercase(Locale.US))
                familyTree.parentAncestor?.let { add(it.word.lowercase(Locale.US)) }
                fun collectTree(nodes: List<WordFamilyNode>) {
                    for (n in nodes) {
                        add(n.word.lowercase(Locale.US))
                        if (n.children.isNotEmpty()) collectTree(n.children)
                    }
                }
                collectTree(familyTree.branches)
            }
        }

        // 4. 构建拼写相近词
        val confusables = if (isSingleWord) {
            findSpellingConfusables(
                targetWord = displayWord,
                excludedKeys = familyExcludedKeys,
                activeBookTitle = activeBookTitle,
                activeWords = activeWords,
                activeByLower = activeByLower,
                unitCodeResolver = { unitCodeOf(it) }
            )
        } else {
            emptyList()
        }

        // 5. 构建同义词（优先命中 AI 精校分组表，支持单词与短语；空对象显式压制旧规则误报）
        val synonyms = when {
            aiRecord != null -> buildAiVerifiedSynonyms(
                aiRecord = aiRecord,
                activeBookTitle = activeBookTitle,
                activeByLower = activeByLower,
                unitCodeResolver = { unitCodeOf(it) }
            )
            isSingleWord -> findChineseSynonyms(
                targetWord = displayWord,
                targetSegments = segments,
                targetRawMeaning = rawMeaning.ifBlank { sqlEntry?.rawDefinition.orEmpty() },
                excludedKeys = familyExcludedKeys,
                activeBookTitle = activeBookTitle,
                activeWords = activeWords,
                activeByLower = activeByLower,
                unitCodeResolver = { unitCodeOf(it) }
            )
            targetLower.contains(" ") && targetLower.length >= 3 -> findPhraseSynonyms(
                targetPhrase = displayWord,
                targetSegments = segments,
                targetRawMeaning = rawMeaning.ifBlank { sqlEntry?.rawDefinition.orEmpty() },
                activeBookTitle = activeBookTitle,
                activeWords = activeWords,
                activeByLower = activeByLower,
                unitCodeResolver = { unitCodeOf(it) }
            )
            else -> emptyList()
        }

        val irregularVerb = if (isSingleWord) {
            IrregularVerbCatalog.lookup(displayWord)
        } else {
            null
        }

        WordDictionaryDetail(
            word = displayWord,
            phonetic = formatSlashPhonetic(rawPhonetic),
            posSegments = segments,
            wordbookTitle = if (activeItem != null) activeBookTitle else sqlEntry?.lastWordbookTitle.orEmpty(),
            unitCode = unitCodeOf(activeItem),
            studyStatus = activeItem?.studyStatus ?: sqlEntry?.studyStatus ?: 0,
            familyTree = familyTree,
            commonPhrases = commonPhrases,
            confusables = confusables,
            synonyms = synonyms,
            isAiVerified = aiRecord != null,
            irregularVerb = irregularVerb
        )
    }

    private val POS_ONLY_PHONETIC_REGEX = Regex(
        """^[/\[\s]*(?:phr|adj|adv|vt|vi|prep|conj|pron|num|art|interj|int|aux|abbr|v|n|a|ad)\.(?:\s*[/&,\s]\s*(?:phr|adj|adv|vt|vi|prep|conj|pron|num|art|interj|int|aux|abbr|v|n|a|ad)\.)*[/\]\s]*$""",
        RegexOption.IGNORE_CASE
    )

    internal fun formatSlashPhonetic(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        if (POS_ONLY_PHONETIC_REGEX.matches(t)) return ""
        return if ((t.startsWith("/") && t.endsWith("/")) || (t.startsWith("[") && t.endsWith("]"))) {
            t
        } else {
            "/$t/"
        }
    }

    private data class CandidateMeta(
        val word: String,
        val phonetic: String,
        val pos: String,
        val meaning: String,
        val inUserWordbook: Boolean,
        val isCommonLexicon: Boolean = false
    )

    private fun toShortMeaning(word: String, pos: String, meaning: String): Pair<String, String> {
        val segs = DatabasePosNormalizer.extractPosSegments(word, pos, meaning)
        val first = segs.firstOrNull()
        val p = first?.pos?.ifBlank { pos }.orEmpty().trim()
        val m = first?.meaning?.ifBlank { meaning }.orEmpty().trim()
            .split('；', ';').take(2).joinToString("·")
        return p to m
    }

    private fun isCommonLexiconSource(entry: LexiconSqliteEntry): Boolean {
        return entry.studyStatus > 0 ||
            entry.sourceDict in setOf("ecdict_core", "wordbook_learned", "mastered_sync", "ai_grading_learned")
    }

    private fun lookupCandidateMeta(wordLower: String, activeByLower: Map<String, WordItem>): CandidateMeta? {
        activeByLower[wordLower]?.let { inBook ->
            val (p, m) = toShortMeaning(inBook.word, inBook.pos.ifBlank { inBook.partOfSpeech }, inBook.meaning)
            if (m.isNotBlank()) {
                val cleanBookPhonetic = formatSlashPhonetic(inBook.phonetic).ifBlank {
                    val sqlPh = LexiconSqliteEngine.lookupSync(wordLower)?.let { s ->
                        formatSlashPhonetic(s.phoneticUs.ifBlank { s.phoneticUk })
                    }.orEmpty()
                    sqlPh.ifBlank {
                        BuiltinEcDictProvider.find(wordLower)?.let { b -> formatSlashPhonetic(b.phonetic) }.orEmpty()
                    }
                }
                return CandidateMeta(inBook.word.trim(), cleanBookPhonetic, p, m, true, true)
            }
        }
        LexiconSqliteEngine.lookupSync(wordLower)?.let { inSql ->
            if (inSql.meaningZh.isNotBlank()) {
                val (p, m) = toShortMeaning(inSql.text, inSql.pos, inSql.meaningZh)
                if (m.isNotBlank()) {
                    val cleanSqlPhonetic = formatSlashPhonetic(inSql.phoneticUs.ifBlank { inSql.phoneticUk }).ifBlank {
                        BuiltinEcDictProvider.find(wordLower)?.let { b -> formatSlashPhonetic(b.phonetic) }.orEmpty()
                    }
                    return CandidateMeta(
                        inSql.text.trim(),
                        cleanSqlPhonetic,
                        p,
                        m,
                        false,
                        isCommonLexiconSource(inSql)
                    )
                }
            }
        }
        BuiltinEcDictProvider.find(wordLower)?.let { inBuiltin ->
            if (inBuiltin.meaning.isNotBlank()) {
                val (p, m) = toShortMeaning(inBuiltin.word, "", inBuiltin.meaning)
                if (m.isNotBlank()) {
                    return CandidateMeta(inBuiltin.word.trim(), formatSlashPhonetic(inBuiltin.phonetic), p, m, false, true)
                }
            }
        }
        return null
    }

    /**
     * 查找当前词的直接上位母词（例如 commander -> command, activation -> activate, commander-in-chief -> commander）
     */
    private fun findParentAncestor(
        targetLower: String,
        targetPos: String,
        targetMeaning: String,
        activeByLower: Map<String, WordItem>
    ): WordFamilyAncestor? {
        // 1. 连字符复合词先回溯左半母词（commander-in-chief -> commander）
        if (targetLower.contains("-")) {
            val head = targetLower.substringBefore("-").trim()
            if (head.length >= 3 && head != targetLower) {
                lookupCandidateMeta(head, activeByLower)?.let { meta ->
                    return WordFamilyAncestor(meta.word, meta.pos, meta.meaning)
                }
            }
        }

        val probes = linkedSetOf<String>()
        val roughRoot = computeRoughRootKey(targetLower)
        if (roughRoot.length >= 3 && roughRoot != targetLower) {
            probes.add(roughRoot)
            probes.add(roughRoot + "e")
            if (roughRoot.endsWith("i")) probes.add(roughRoot.dropLast(1) + "y")
        }
        for (pref in VALID_DERIV_PREFIXES) {
            if (targetLower.startsWith(pref) && targetLower.length - pref.length >= 3) {
                probes.add(targetLower.removePrefix(pref))
            }
        }
        for (suf in VALID_DERIV_SUFFIXES) {
            if (targetLower.endsWith(suf) && targetLower.length - suf.length >= 3) {
                val base = targetLower.dropLast(suf.length)
                probes.add(base)
                probes.add(base + "e")
                if (base.endsWith("i")) probes.add(base.dropLast(1) + "y")
                if (base.length >= 4 && base[base.length - 1] == base[base.length - 2]) {
                    probes.add(base.dropLast(1))
                }
            }
        }

        // 优先取最长且真实合法的直接父词（如 activation -> activate，若无则回退到 act）
        val validProbes = probes
            .filter { it != targetLower && it.length in 3 until targetLower.length }
            .sortedByDescending { it.length }

        for (probe in validProbes) {
            val affix = matchDirectStepAffix(targetLower, probe) ?: continue
            lookupCandidateMeta(probe, activeByLower)?.let { meta ->
                if (isSemanticallyValidDerivation(
                        parentLower = probe,
                        parentPos = meta.pos,
                        parentMeaning = meta.meaning,
                        childLower = targetLower,
                        childPos = targetPos,
                        childMeaning = targetMeaning,
                        rawAffix = affix
                    )
                ) {
                    return WordFamilyAncestor(meta.word, meta.pos, meta.meaning)
                }
            }
        }
        // 次选最短词根兜底
        for (probe in validProbes.reversed()) {
            val affix = analyzeAnyDerivation(targetLower, probe) ?: continue
            lookupCandidateMeta(probe, activeByLower)?.let { meta ->
                if (isSemanticallyValidDerivation(
                        parentLower = probe,
                        parentPos = meta.pos,
                        parentMeaning = meta.meaning,
                        childLower = targetLower,
                        childPos = targetPos,
                        childMeaning = targetMeaning,
                        rawAffix = affix
                    )
                ) {
                    return WordFamilyAncestor(meta.word, meta.pos, meta.meaning)
                }
            }
        }
        return null
    }

    /**
     * 多跳双向嫁接合并 AI 家族树边表（纯函数，便于单元测试）：
     * 1. 无论子词独立 AI 记录与父词时间戳孰新孰旧（同批次导入时 updatedAt 相等，或子词先导入父词后导入），
     *    都会把子词中尚未收录的缺失派生词（例如 deceptive -> deceptiveness）完整嫁接到父词树中；
     * 2. 若子词独立记录严格更新（updatedAt > aiRecord.updatedAt），还会更新已有边释义/词缀；
     * 3. 支持多跳 BFS 级联嫁接（最多 4 跳）及基于 parent_word 的反向子词补齐；
     * 4. 若当前词有上位 parentWord，也会从父词记录补齐挂在当前词下的缺失子词，保证父子视图一致。
     */
    internal fun mergeAiFamilyEdges(
        centerLower: String,
        aiRecord: AiWordRelationRecord,
        fetchRecordsByWord: (Collection<String>) -> Map<String, AiWordRelationRecord>,
        fetchRecordsByParent: (Collection<String>) -> List<AiWordRelationRecord> = { emptyList() },
        resolveNodeMeta: (String) -> Pair<String, String> = { "" to "" },
        maxGraftHops: Int = 4,
        maxTotalNodes: Int = 64
    ): Map<String, List<AiFamilyEdge>> {
        val center = centerLower.trim().lowercase(Locale.US)
        val ancestorLower = aiRecord.parentWord.trim().lowercase(Locale.US)
        val validNodes = LinkedHashSet<String>().apply {
            add(center)
            aiRecord.familyEdges.forEach {
                val wl = it.word.trim().lowercase(Locale.US)
                if (wl.isNotEmpty() && wl != center) add(wl)
            }
        }
        val childrenByParent = LinkedHashMap<String, MutableList<AiFamilyEdge>>()
        val parentOfChild = HashMap<String, String>()

        fun wouldCreateCycle(parentKey: String, childKey: String): Boolean {
            if (parentKey == childKey) return true
            var cur: String? = parentKey
            val seen = HashSet<String>()
            while (cur != null && seen.add(cur)) {
                if (cur == childKey) return true
                cur = parentOfChild[cur]
            }
            return false
        }

        fun attachEdge(parentKey: String, edge: AiFamilyEdge, allowReplaceExisting: Boolean): Boolean {
            val childKey = edge.word.trim().lowercase(Locale.US)
            if (childKey.isEmpty() || childKey == center || childKey == parentKey) return false
            if (ancestorLower.isNotEmpty() && childKey == ancestorLower) return false
            if (wouldCreateCycle(parentKey, childKey)) return false

            val existingParent = parentOfChild[childKey]
            if (existingParent != null) {
                if (!allowReplaceExisting) return false
                if (existingParent != parentKey) {
                    childrenByParent[existingParent]?.removeAll {
                        it.word.trim().lowercase(Locale.US) == childKey
                    }
                }
            } else if (validNodes.size >= maxTotalNodes) {
                return false
            }

            val normalizedEdge = edge.copy(parent = parentKey)
            val list = childrenByParent.getOrPut(parentKey) { mutableListOf() }
            val existIdx = list.indexOfFirst { it.word.trim().lowercase(Locale.US) == childKey }
            if (existIdx >= 0) {
                list[existIdx] = normalizedEdge
            } else {
                list.add(normalizedEdge)
            }
            parentOfChild[childKey] = parentKey
            validNodes.add(childKey)
            return existingParent == null
        }

        for (edge in aiRecord.familyEdges) {
            val pKey = edge.parent.trim().lowercase(Locale.US).let { if (it in validNodes) it else center }
            attachEdge(pKey, edge, allowReplaceExisting = true)
        }

        fun collectSubtreeEdges(rootKey: String, edges: List<AiFamilyEdge>): List<AiFamilyEdge> {
            if (edges.isEmpty()) return emptyList()
            val byParent = LinkedHashMap<String, MutableList<AiFamilyEdge>>()
            for (e in edges) {
                val p = e.parent.trim().lowercase(Locale.US).ifBlank { rootKey }
                byParent.getOrPut(p) { mutableListOf() }.add(e)
            }
            val ordered = mutableListOf<AiFamilyEdge>()
            val q = ArrayDeque<String>()
            val seen = hashSetOf(rootKey)
            q.addLast(rootKey)
            while (q.isNotEmpty()) {
                val curP = q.removeFirst()
                val kids = byParent[curP].orEmpty()
                for (kid in kids) {
                    val kidKey = kid.word.trim().lowercase(Locale.US)
                    if (kidKey.isEmpty() || !seen.add(kidKey)) continue
                    ordered.add(kid.copy(parent = curP))
                    q.addLast(kidKey)
                }
            }
            return ordered
        }

        // 1. 向上回补：若当前词有上位母词且母词的 AI 树里挂了当前词的下级派生词，补入缺失子节点
        if (ancestorLower.isNotEmpty()) {
            val parentRec = fetchRecordsByWord(listOf(ancestorLower))[ancestorLower]
            if (parentRec != null && parentRec.familyEdges.isNotEmpty()) {
                val descendantsInParent = collectSubtreeEdges(center, parentRec.familyEdges)
                for (descEdge in descendantsInParent) {
                    val pKey = descEdge.parent.trim().lowercase(Locale.US).let { if (it in validNodes) it else center }
                    attachEdge(pKey, descEdge, allowReplaceExisting = false)
                }
            }
        }

        // 2. 向下多跳级联嫁接：合并所有已存在子节点的独立 AI 记录子树 + 反向 parent_word 子记录
        val allowReverseDiscovery = aiRecord.familyEdges.isNotEmpty()
        val probedWords = hashSetOf(center)
        val probedParents = HashSet<String>()
        var frontier = validNodes.filter { it != center }.toMutableList()

        for (hop in 0 until maxGraftHops) {
            if (validNodes.size >= maxTotalNodes) break
            val newlyAdded = LinkedHashSet<String>()

            // 2a. 反向查找 parent_word 指向当前树节点的独立 AI 记录（仅在当前词非显式空 fam 时启用）
            if (allowReverseDiscovery) {
                val parentsToQuery = buildList {
                    if (hop == 0 && probedParents.add(center)) add(center)
                    frontier.forEach { fk -> if (probedParents.add(fk)) add(fk) }
                }
                if (parentsToQuery.isNotEmpty()) {
                    val revRecords = fetchRecordsByParent(parentsToQuery)
                    for (revRec in revRecords) {
                        val childKey = revRec.wordLower.trim().lowercase(Locale.US)
                        val pKey = revRec.parentWord.trim().lowercase(Locale.US)
                        if (childKey.isEmpty() || childKey == center || pKey !in validNodes) continue
                        if (childKey !in validNodes) {
                            val parentDepth = if (pKey == center) 1 else 2
                            val affix = inferAffixForKnownFamilyPair(childKey, pKey, parentDepth)
                            val (pos, meaning) = resolveNodeMeta(childKey)
                            if (attachEdge(pKey, AiFamilyEdge(childKey, pKey, affix, pos, meaning), allowReplaceExisting = false)) {
                                newlyAdded.add(childKey)
                            }
                        }
                        if (revRec.familyEdges.isNotEmpty() && childKey in validNodes) {
                            val subIsNewer = revRec.updatedAt > aiRecord.updatedAt
                            for (subEdge in collectSubtreeEdges(childKey, revRec.familyEdges)) {
                                val resolvedP = subEdge.parent.trim().lowercase(Locale.US).let { if (it in validNodes) it else childKey }
                                if (attachEdge(resolvedP, subEdge, allowReplaceExisting = subIsNewer)) {
                                    newlyAdded.add(subEdge.word.trim().lowercase(Locale.US))
                                }
                            }
                        }
                    }
                }
            }

            // 2b. 正向查询子节点的独立 AI 记录，把缺失的派生词全部嫁接上来（不因同批次/旧时间戳丢失）
            val wordsToQuery = (frontier + newlyAdded).filter { probedWords.add(it) }
            if (wordsToQuery.isNotEmpty()) {
                val subRecordMap = fetchRecordsByWord(wordsToQuery)
                for ((childKey, subRec) in subRecordMap) {
                    if (subRec.familyEdges.isEmpty()) continue
                    val subIsNewer = subRec.updatedAt > aiRecord.updatedAt
                    for (subEdge in collectSubtreeEdges(childKey, subRec.familyEdges)) {
                        val subChildKey = subEdge.word.trim().lowercase(Locale.US)
                        if (subChildKey.isEmpty() || subChildKey == center) continue
                        val resolvedP = subEdge.parent.trim().lowercase(Locale.US).let { if (it in validNodes) it else childKey }
                        if (attachEdge(resolvedP, subEdge, allowReplaceExisting = subIsNewer)) {
                            newlyAdded.add(subChildKey)
                        }
                    }
                }
            }

            if (newlyAdded.isEmpty()) break
            frontier = newlyAdded.toMutableList()
        }

        return childrenByParent
    }

    /**
     * 基于 AI 精校记录构建家族树：
     * - 显式空数组 fam: [] 且无母词/词根说明时返回 null，压制旧规则误报；
     * - 支持多跳双向嫁接（子词独立 AI 记录中的缺失子词无条件补全，更新记录覆盖旧边）；
     * - 孤儿父词回退主词、visited 防死循环、maxDepth = 5。
     */
    private fun buildAiVerifiedFamilyTree(
        displayWord: String,
        targetSegments: List<DatabasePosNormalizer.PosMeaningSegment>,
        aiRecord: AiWordRelationRecord,
        activeByLower: Map<String, WordItem>
    ): WordFamilyTree? {
        if (aiRecord.familyEdges.isEmpty() && aiRecord.parentWord.isBlank() && aiRecord.rootNote.isBlank()) {
            return null
        }

        val centerLower = displayWord.lowercase(Locale.US)
        val centerPos = targetSegments.map { it.pos }.filter { it.isNotBlank() }.distinct().take(2).joinToString("/")
        val centerMeaning = targetSegments.firstOrNull()?.meaning?.split('；', ';')?.take(2)?.joinToString("·").orEmpty()

        val parentAncestor = aiRecord.parentWord.takeIf { it.isNotBlank() }?.let { pw ->
            val meta = lookupCandidateMeta(pw, activeByLower)
            WordFamilyAncestor(
                word = meta?.word ?: pw,
                pos = meta?.pos.orEmpty(),
                meaning = meta?.meaning.orEmpty()
            )
        }

        val childrenByParent = mergeAiFamilyEdges(
            centerLower = centerLower,
            aiRecord = aiRecord,
            fetchRecordsByWord = { keys -> LexiconSqliteEngine.getAiWordRelationsBatchSync(keys) },
            fetchRecordsByParent = { parents -> LexiconSqliteEngine.getAiWordRelationsByParentBatchSync(parents) },
            resolveNodeMeta = { wl ->
                val m = lookupCandidateMeta(wl, activeByLower)
                (m?.pos.orEmpty()) to (m?.meaning.orEmpty())
            }
        )

        val maxDepth = 5
        val visited = hashSetOf(centerLower)
        fun buildNodes(parentKey: String, depth: Int): List<WordFamilyNode> {
            if (depth > maxDepth) return emptyList()
            val edges = childrenByParent[parentKey].orEmpty()
            if (edges.isEmpty()) return emptyList()
            val out = mutableListOf<WordFamilyNode>()
            for (edge in edges) {
                val wl = edge.word.trim().lowercase(Locale.US)
                if (!visited.add(wl)) continue
                val meta = lookupCandidateMeta(wl, activeByLower)
                val children = buildNodes(wl, depth + 1)
                val resolvedAffix = edge.affix.trim().ifBlank {
                    inferAffixForKnownFamilyPair(wl, parentKey, depth)
                }
                val resolvedMeaning = cleanFamilyNodeMeaning(
                    edge.meaning.ifBlank { meta?.meaning.orEmpty() }
                )
                out.add(
                    WordFamilyNode(
                        id = "${parentKey}->${wl}@$depth",
                        word = meta?.word ?: edge.word.trim(),
                        affixTag = resolvedAffix,
                        pos = edge.pos.ifBlank { meta?.pos.orEmpty() },
                        meaning = resolvedMeaning,
                        phonetic = meta?.phonetic.orEmpty(),
                        depth = depth,
                        inUserWordbook = meta?.inUserWordbook == true,
                        children = children
                    )
                )
            }
            return out
        }

        val branches = buildNodes(centerLower, depth = 1)
        if (branches.isEmpty() && parentAncestor == null && aiRecord.rootNote.isBlank()) {
            return null
        }

        return WordFamilyTree(
            centerWord = displayWord,
            centerPos = centerPos,
            centerMeaning = centerMeaning,
            parentAncestor = parentAncestor,
            isSiblingFallback = false,
            branches = branches,
            rootNote = aiRecord.rootNote,
            isAiVerified = true
        )
    }

    private fun buildAiVerifiedSynonyms(
        aiRecord: AiWordRelationRecord,
        activeBookTitle: String,
        activeByLower: Map<String, WordItem>,
        unitCodeResolver: (WordItem?) -> String
    ): List<SynonymWordItem> {
        if (aiRecord.synonymsBySense.isEmpty()) return emptyList()
        val out = mutableListOf<SynonymWordItem>()
        for ((sense, words) in aiRecord.synonymsBySense) {
            for (rawWord in words) {
                val wl = rawWord.trim().lowercase(Locale.US)
                if (wl.isEmpty()) continue
                val activeItem = activeByLower[wl]
                val meta = lookupCandidateMeta(wl, activeByLower)
                out.add(
                    SynonymWordItem(
                        word = meta?.word ?: rawWord.trim(),
                        pos = meta?.pos.orEmpty(),
                        meaning = meta?.meaning.orEmpty(),
                        phonetic = meta?.phonetic.orEmpty(),
                        sharedGloss = "义项：$sense",
                        inUserWordbook = activeItem != null,
                        wordbookTitle = if (activeItem != null) activeBookTitle else "",
                        unitCode = unitCodeResolver(activeItem),
                        senseGroup = sense
                    )
                )
            }
        }
        return out
    }

    /**
     * 以当前查询词为中心的无限级递归构树（最多 5 层防环）
     */
    private suspend fun buildWordFamilyTree(
        targetWord: String,
        targetSegments: List<DatabasePosNormalizer.PosMeaningSegment>,
        activeByLower: Map<String, WordItem>
    ): WordFamilyTree? {
        val centerLower = targetWord.lowercase(Locale.US)
        val centerPos = targetSegments.map { it.pos }.filter { it.isNotBlank() }.distinct().take(2).joinToString("/")
        val centerMeaning = targetSegments.firstOrNull()?.meaning?.split('；', ';')?.take(2)?.joinToString("·").orEmpty()

        val parentAncestor = findParentAncestor(centerLower, centerPos, centerMeaning, activeByLower)
        val collectedPool = collectFamilyCandidatePool(
            baseWordLower = centerLower,
            ancestorLower = parentAncestor?.word?.lowercase(Locale.US),
            activeByLower = activeByLower
        )
        val pool = if (centerLower !in collectedPool) {
            LinkedHashMap(collectedPool).apply {
                put(
                    centerLower,
                    CandidateMeta(
                        word = targetWord,
                        phonetic = "",
                        pos = centerPos,
                        meaning = centerMeaning,
                        inUserWordbook = centerLower in activeByLower
                    )
                )
            }
        } else {
            collectedPool
        }

        val visited = hashSetOf(centerLower)
        val branches = buildRecursiveBranches(
            parentLower = centerLower,
            depth = 1,
            maxDepth = 5,
            pool = pool,
            visited = visited,
            pathPrefix = centerLower
        )

        if (branches.isNotEmpty()) {
            return WordFamilyTree(
                centerWord = targetWord,
                centerPos = centerPos,
                centerMeaning = centerMeaning,
                parentAncestor = parentAncestor,
                isSiblingFallback = false,
                branches = branches
            )
        }

        // 叶节点无下级派生时，若存在母词则自动拉取同根兄弟词作为横向拓展，避免空树
        if (parentAncestor != null) {
            val ancLower = parentAncestor.word.lowercase(Locale.US)
            val siblingVisited = hashSetOf(ancLower, centerLower)
            val siblings = buildRecursiveBranches(
                parentLower = ancLower,
                depth = 1,
                maxDepth = 3,
                pool = pool,
                visited = siblingVisited,
                pathPrefix = "sib_$ancLower"
            )
            if (siblings.isNotEmpty()) {
                return WordFamilyTree(
                    centerWord = targetWord,
                    centerPos = centerPos,
                    centerMeaning = centerMeaning,
                    parentAncestor = parentAncestor,
                    isSiblingFallback = true,
                    branches = siblings
                )
            }
        }

        // 即使没有兄弟词，只要存在母词也保留轻量化溯源树
        if (parentAncestor != null) {
            return WordFamilyTree(
                centerWord = targetWord,
                centerPos = centerPos,
                centerMeaning = centerMeaning,
                parentAncestor = parentAncestor,
                isSiblingFallback = false,
                branches = emptyList()
            )
        }

        return null
    }

    private suspend fun collectFamilyCandidatePool(
        baseWordLower: String,
        ancestorLower: String?,
        activeByLower: Map<String, WordItem>
    ): Map<String, CandidateMeta> {
        val pool = LinkedHashMap<String, CandidateMeta>()
        val anchors = listOfNotNull(baseWordLower, ancestorLower).distinct()

        for (anchor in anchors) {
            val rk = computeRoughRootKey(anchor)
            val stemPrefix = if (anchor.length >= 4 && (anchor.endsWith("e") || anchor.endsWith("y"))) {
                anchor.dropLast(1)
            } else {
                anchor
            }
            // 1. 当前词书候选
            for ((wl, item) in activeByLower) {
                if (wl.contains(" ") || wl in pool) continue
                if (wl.startsWith(stemPrefix) || wl.contains(anchor) || (rk.length >= 3 && computeRoughRootKey(wl) == rk)) {
                    val (p, m) = toShortMeaning(item.word, item.pos.ifBlank { item.partOfSpeech }, item.meaning)
                    if (m.isNotBlank()) {
                        pool[wl] = CandidateMeta(item.word.trim(), item.phonetic.trim(), p, m, true)
                    }
                }
            }

            // 2. SQLite 家族候选（含连字符复合词）
            val prefVariants = listOf("un", "re", "dis", "in", "im", "de", "non", "over", "under", "pre", "sub", "inter")
                .map { "$it$anchor" }
            val sqlFamily = LexiconSqliteEngine.queryFamilyCandidates(
                baseRootKey = rk,
                baseWord = anchor,
                prefixVariants = prefVariants,
                limit = 80
            )
            for (entry in sqlFamily) {
                val wl = entry.text.trim().lowercase(Locale.US)
                if (wl.contains(" ") || wl in pool) continue
                val (p, m) = toShortMeaning(entry.text, entry.pos, entry.meaningZh)
                if (m.isNotBlank()) {
                    pool[wl] = CandidateMeta(
                        word = entry.text.trim(),
                        phonetic = entry.phoneticUs.ifBlank { entry.phoneticUk }.trim(),
                        pos = p,
                        meaning = m,
                        inUserWordbook = wl in activeByLower
                    )
                }
            }

            // 3. 内置高频多级派生补充（若词库未收录则补入，已收录不覆盖）
            CURATED_FAMILY_SUPPLEMENTS[anchor]?.forEach { (w, p, m) ->
                val wl = w.lowercase(Locale.US)
                if (wl !in pool) {
                    val existingBook = activeByLower[wl]
                    pool[wl] = CandidateMeta(
                        word = existingBook?.word?.trim() ?: w,
                        phonetic = existingBook?.phonetic?.trim().orEmpty(),
                        pos = p,
                        meaning = m,
                        inUserWordbook = existingBook != null
                    )
                }
            }
        }
        return pool
    }

    /**
     * 递归逐层构树：先找 parentLower 的直接一步派生，再为每个子节点递归挂载下级派生
     */
    private fun buildRecursiveBranches(
        parentLower: String,
        depth: Int,
        maxDepth: Int,
        pool: Map<String, CandidateMeta>,
        visited: MutableSet<String>,
        pathPrefix: String
    ): List<WordFamilyNode> {
        if (depth > maxDepth) return emptyList()

        // 找出所有属于 parentLower 一步直接派生的候选词（经伪同源黑名单 + 词性 + 中文实义语素校验）
        val directMatches = mutableListOf<Pair<String, CandidateMeta>>()
        val parentMeta = pool[parentLower]
        for ((wl, meta) in pool) {
            if (wl in visited) continue
            val affix = matchDirectStepAffix(wl, parentLower) ?: continue
            if (!isSemanticallyValidDerivation(
                    parentLower = parentLower,
                    parentPos = parentMeta?.pos.orEmpty(),
                    parentMeaning = parentMeta?.meaning.orEmpty(),
                    childLower = wl,
                    childPos = meta.pos,
                    childMeaning = meta.meaning,
                    rawAffix = affix
                )
            ) {
                continue
            }
            // 若该词同时也是池中某个“更近中间词”的直接派生，则留给下一层递归挂载（实现真正的 act -> active -> activate -> activation 阶梯树）
            val hasCloserIntermediate = pool.entries.any { (mid, midMeta) ->
                if (mid == parentLower || mid == wl || mid in visited) return@any false
                if (mid.length !in (parentLower.length + 1) until wl.length) return@any false
                val parentToMidAffix = matchDirectStepAffix(mid, parentLower) ?: return@any false
                val midToChildAffix = matchDirectStepAffix(wl, mid) ?: return@any false
                isSemanticallyValidDerivation(
                    parentLower = parentLower,
                    parentPos = parentMeta?.pos.orEmpty(),
                    parentMeaning = parentMeta?.meaning.orEmpty(),
                    childLower = mid,
                    childPos = midMeta.pos,
                    childMeaning = midMeta.meaning,
                    rawAffix = parentToMidAffix
                ) && isSemanticallyValidDerivation(
                    parentLower = mid,
                    parentPos = midMeta.pos,
                    parentMeaning = midMeta.meaning,
                    childLower = wl,
                    childPos = meta.pos,
                    childMeaning = meta.meaning,
                    rawAffix = midToChildAffix
                )
            }
            if (!hasCloserIntermediate) {
                directMatches.add(affix to meta)
            }
        }

        val maxPerLevel = when (depth) {
            1 -> 8
            2 -> 6
            else -> 4
        }
        val sortedDirect = directMatches
            .sortedWith(
                compareByDescending<Pair<String, CandidateMeta>> { it.second.inUserWordbook }
                    .thenBy { it.first.endsWith("+") || it.first.endsWith("-") } // 后缀优先，前缀随后
                    .thenBy { it.second.word.length }
                    .thenBy { it.second.word.lowercase(Locale.US) }
            )
            .take(maxPerLevel)

        if (sortedDirect.isEmpty()) return emptyList()

        // 先将本层全部词标记已访问，防止同层兄弟互相抢占成父子
        val currentLayerKeys = sortedDirect.map { it.second.word.lowercase(Locale.US) }
        visited.addAll(currentLayerKeys)

        return sortedDirect.map { (rawAffix, meta) ->
            val childLower = meta.word.lowercase(Locale.US)
            val nodeId = "${pathPrefix}>$childLower"
            val displayAffix = formatDepthAffixTag(rawAffix, depth)
            val subChildren = buildRecursiveBranches(
                parentLower = childLower,
                depth = depth + 1,
                maxDepth = maxDepth,
                pool = pool,
                visited = visited,
                pathPrefix = nodeId
            )
            WordFamilyNode(
                id = nodeId,
                word = meta.word,
                affixTag = displayAffix,
                pos = meta.pos,
                meaning = cleanFamilyNodeMeaning(meta.meaning),
                phonetic = meta.phonetic,
                depth = depth,
                inUserWordbook = meta.inUserWordbook,
                children = subChildren
            )
        }
    }

    private fun formatDepthAffixTag(rawAffix: String, depth: Int): String {
        if (depth <= 1) return rawAffix
        return when {
            rawAffix.startsWith("-") -> "+" + rawAffix.removePrefix("-")
            rawAffix.endsWith("-") -> rawAffix.removeSuffix("-") + "+"
            else -> rawAffix
        }
    }

    private val FAMILY_DOMAIN_TAG_TAIL_REGEX = Regex("""\s*/\s*\[[^\]\s]{1,8}\].*$""")
    private val FAMILY_INLINE_DOMAIN_TAG_REGEX = Regex("""\[(?:医|法|化|建|计|生|植|动|矿|古|俚|罕|数|物|电|航|海|军|商|经|音|体|宗|哲|语|逻|地|农|林|渔|牧|纺|印|摄|戏|美|史|政|教|心|社|文|诗|方|英|美|苏|澳)\]\s*""")

    internal fun cleanFamilyNodeMeaning(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val withoutDomainTail = trimmed.replace(FAMILY_DOMAIN_TAG_TAIL_REGEX, "").trim()
        val candidate = withoutDomainTail.ifBlank { trimmed }
        val withoutInlineTags = candidate.replace(FAMILY_INLINE_DOMAIN_TAG_REGEX, "").trim()
        val cleaned = withoutInlineTags
            .ifBlank { candidate }
            .replace(Regex("""\s*/\s*$"""), "")
            .trimEnd('；', ';', '，', ',', '、', '/', '·', ' ')
        return cleaned.ifBlank { trimmed }
    }

    private val EXTENDED_LATIN_PREFIXES = listOf(
        "counter", "under", "inter", "super", "trans", "micro", "macro", "multi",
        "over", "anti", "auto", "semi", "fore", "self", "post",
        "dis", "mis", "non", "pre", "sub", "out", "pro", "per", "con", "com",
        "un", "re", "in", "im", "ir", "il", "de", "en", "em", "co", "ad", "at", "ex", "ab", "ob"
    )

    private val KNOWN_MORPH_DISPLAY_SUFFIXES = setOf(
        "isation", "ization", "fulness", "lessness", "ability", "ibility",
        "ational", "atively", "ication", "faction", "cation", "ically", "mental", "ingly",
        "ation", "ition", "ption", "ptive", "tious", "sious", "sible", "tible",
        "tion", "sion", "tive", "sive", "ment", "ness", "able", "ible",
        "ance", "ence", "ancy", "ency", "ally", "ship", "hood", "less",
        "ious", "eous", "uous", "ical", "ous", "ive", "ise", "ize",
        "ity", "ing", "acy", "ary", "ory", "ful", "ent", "ant", "ist",
        "ism", "ion", "ial", "ian", "eer", "ery", "ate", "er", "or",
        "al", "ly", "ic", "ed", "en", "ce", "cy", "se", "y", "t"
    )

    /**
     * 为已由 AI/词族验证的 parent -> child 词对补全缺失词缀标签（如 intend -> intention 得 -tion/+tion，intend -> intent 得 -t/+t）
     */
    internal fun inferAffixForKnownFamilyPair(
        childRaw: String,
        parentRaw: String,
        depth: Int = 1
    ): String {
        val child = childRaw.trim().lowercase(Locale.US)
        val parent = parentRaw.trim().lowercase(Locale.US)
        if (child.isEmpty() || parent.length < 3 || child == parent) return ""

        matchDirectStepAffix(child, parent)?.let { raw ->
            return formatDepthAffixTag(raw, depth)
        }

        // 1. 拉丁词缀前缀（含 at-, ex-, con-, com-, pro-, per- 等）
        for (pref in EXTENDED_LATIN_PREFIXES) {
            if (child == "$pref$parent") {
                return "$pref-"
            }
        }

        var rawSuffix: String? = null

        // 2. 常见拉丁/英语词干辅音交替规则
        if (rawSuffix == null && parent.endsWith("d") && parent.length >= 4) {
            val stem = parent.dropLast(1)
            if (child.startsWith(stem) && child.length > stem.length) {
                val rem = child.removePrefix(stem)
                if (rem in setOf("tion", "sion", "tive", "sive", "tious", "sious", "sible", "tible", "se", "ce", "t", "s")) {
                    rawSuffix = "-$rem"
                }
            }
        }
        if (rawSuffix == null && parent.endsWith("de") && parent.length >= 4) {
            val stem = parent.dropLast(2)
            if (child.startsWith(stem) && child.length > stem.length) {
                val rem = child.removePrefix(stem)
                if (rem in setOf("sion", "sive", "sible", "se")) {
                    rawSuffix = "-$rem"
                }
            }
        }
        if (rawSuffix == null && parent.endsWith("eive") && parent.length >= 5) {
            val stem = parent.dropLast(4)
            if (child.startsWith(stem)) {
                rawSuffix = when (child.removePrefix(stem)) {
                    "eption" -> "-ption"
                    "eptive" -> "-ptive"
                    "eit" -> "-t"
                    else -> null
                }
            }
        }
        if (rawSuffix == null && (parent.endsWith("ve") || parent.endsWith("be")) && parent.length >= 4) {
            val stem = parent.dropLast(2)
            if (child.startsWith(stem) && child.length > stem.length) {
                val rem = child.removePrefix(stem)
                if (rem in setOf("ption", "ptive", "pt")) {
                    rawSuffix = "-$rem"
                }
            }
        }
        if (rawSuffix == null && parent.endsWith("mit") && parent.length >= 4) {
            val stem = parent.dropLast(1)
            if (child.startsWith("${stem}s")) {
                rawSuffix = when (child.removePrefix("${stem}s")) {
                    "sion" -> "-sion"
                    "sive" -> "-sive"
                    "sible" -> "-sible"
                    else -> null
                }
            }
        }
        if (rawSuffix == null && parent.endsWith("fy") && parent.length >= 4) {
            val stem = parent.dropLast(1)
            if (child.startsWith(stem)) {
                rawSuffix = when (child.removePrefix(stem)) {
                    "ication" -> "-ication"
                    "action" -> "-faction"
                    else -> null
                }
            }
        }
        if (rawSuffix == null && parent.endsWith("ce") && parent.length >= 4) {
            val stem = parent.dropLast(2)
            if (child.startsWith("${stem}c")) {
                rawSuffix = when (child.removePrefix("${stem}c")) {
                    "tion" -> "-tion"
                    "tive" -> "-tive"
                    "t" -> "-t"
                    else -> null
                }
            }
        }
        if (rawSuffix == null && parent.endsWith("ume") && parent.length >= 5) {
            val stem = parent.dropLast(1)
            if (child.startsWith(stem)) {
                val rem = child.removePrefix(stem)
                if (rem in setOf("ption", "ptive")) {
                    rawSuffix = "-$rem"
                }
            }
        }
        if (rawSuffix == null && (parent.endsWith("t") || parent.endsWith("te")) && parent.length >= 4) {
            val stem = if (parent.endsWith("te")) parent.dropLast(2) else parent.dropLast(1)
            if (child.startsWith(stem) && child.length > stem.length) {
                val rem = child.removePrefix(stem)
                if (rem in setOf("tion", "sion", "ce", "cy", "tial", "cial")) {
                    rawSuffix = "-$rem"
                }
            }
        }

        // 3. 公共前缀后缀兜底（仅对已验证的家族边启用）
        if (rawSuffix == null) {
            var common = 0
            while (common < child.length && common < parent.length && child[common] == parent[common]) {
                common++
            }
            val minPrefix = maxOf(3, (parent.length * 3) / 5)
            if (common >= minPrefix && common < child.length) {
                val rem = child.substring(common)
                if (rem in KNOWN_MORPH_DISPLAY_SUFFIXES) {
                    rawSuffix = "-$rem"
                }
            }
        }

        return rawSuffix?.let { formatDepthAffixTag(it, depth) }.orEmpty()
    }

    /**
     * 判断 candidate 是否为 base 的“单步直接派生”（支持后缀、前缀、连字符复合词）
     */
    private fun matchDirectStepAffix(candidateLower: String, baseLower: String): String? {
        if (candidateLower == baseLower || baseLower.length < 3) return null

        // 1. 连字符复合词（如 commander-in-chief 之于 commander）
        if (candidateLower.startsWith("$baseLower-") && candidateLower.length > baseLower.length + 1) {
            return "+" + candidateLower.removePrefix("$baseLower-")
        }

        // 2. 纯后缀一步派生（含去 e、y->i、双写辅音）
        matchValidSuffix(candidateLower, baseLower)?.let { suf ->
            return "-$suf"
        }

        // 3. 纯前缀一步派生 (un- + base, de- + activate, in- + active, re- + act)
        for (pref in VALID_DERIV_PREFIXES) {
            if (candidateLower == "$pref$baseLower") {
                return "$pref-"
            }
        }

        return null
    }

    private fun analyzeAnyDerivation(candidateLower: String, rootLower: String): String? {
        matchDirectStepAffix(candidateLower, rootLower)?.let { return it }
        for (pref in VALID_DERIV_PREFIXES) {
            if (candidateLower.startsWith(pref) && candidateLower.length > pref.length + rootLower.length) {
                val rest = candidateLower.removePrefix(pref)
                matchValidSuffix(rest, rootLower)?.let { suf -> return "$pref/-$suf" }
            }
        }
        return null
    }

    private fun matchValidSuffix(wordLower: String, rootLower: String): String? {
        val stems = linkedSetOf<String>()
        stems.add(rootLower)
        if (rootLower.endsWith("e") && rootLower.length >= 3) {
            stems.add(rootLower.dropLast(1))
        }
        if (rootLower.endsWith("y") && rootLower.length >= 3) {
            stems.add(rootLower.dropLast(1) + "i")
        }
        if (rootLower.length >= 4 && rootLower.last() in 'b'..'z' &&
            rootLower.last() !in setOf('e', 'i', 'o', 'u', 'w', 'x', 'y')
        ) {
            stems.add(rootLower + rootLower.last())
        }
        if (rootLower.endsWith("t") && rootLower.length >= 4) {
            stems.add(rootLower.dropLast(1))
        }

        for (stem in stems) {
            if (!wordLower.startsWith(stem) || wordLower.length <= stem.length) continue
            val remainder = wordLower.removePrefix(stem)
            if (remainder in VALID_DERIV_SUFFIXES) {
                if (stem == rootLower.dropLast(1) && rootLower.endsWith("t") &&
                    remainder !in setOf("ce", "cy", "tion", "sion", "cial", "tial", "ance", "ence")
                ) {
                    continue
                }
                return remainder
            }
        }
        return null
    }

    /**
     * 三层融合召回常用短语：1. 当前词书短语 > 2. SQLite phrases_dictionary > 3. 内置高频搭配表
     */
    private suspend fun findCommonPhrases(
        targetWord: String,
        activeBookTitle: String,
        activeWords: List<WordItem>,
        unitCodeResolver: (WordItem?) -> String
    ): List<CommonPhraseItem> {
        val cleanLower = targetWord.trim().lowercase(Locale.US)
        if (cleanLower.length < 2 || cleanLower.contains(" ")) return emptyList()

        val variants = buildList {
            add(cleanLower)
            add("${cleanLower}s")
            add("${cleanLower}es")
            add("${cleanLower}ed")
            add("${cleanLower}ing")
            if (cleanLower.endsWith("e") && cleanLower.length >= 3) {
                add("${cleanLower}d")
                add("${cleanLower.dropLast(1)}ing")
            }
            if (cleanLower.endsWith("y") && cleanLower.length >= 3) {
                add("${cleanLower.dropLast(1)}ies")
                add("${cleanLower.dropLast(1)}ied")
            }
        }.distinct()

        val boundaryRegex = Regex(
            "(?i)(?:^|[^a-z])(${variants.joinToString("|") { Regex.escape(it) }})(?:$|[^a-z])"
        )

        fun locateMatchRange(phrase: String): IntRange? {
            val m = boundaryRegex.find(phrase) ?: return null
            val g = m.groups[1] ?: return null
            return g.range
        }

        val results = mutableListOf<CommonPhraseItem>()
        val seen = HashSet<String>()

        // 1. 当前词书里的短语（优先置顶，带精准单元徽标）
        for (item in activeWords) {
            val p = item.word.trim()
            if (!p.contains(" ")) continue
            val pLower = p.lowercase(Locale.US)
            if (pLower in seen) continue
            val range = locateMatchRange(p) ?: continue
            val (_, m) = toShortMeaning(p, item.pos.ifBlank { item.partOfSpeech }, item.meaning)
            val uCode = unitCodeResolver(item)
            val tag = listOf(uCode, activeBookTitle).filter { it.isNotBlank() }.joinToString(" · ")
            if (seen.add(pLower)) {
                results.add(
                    CommonPhraseItem(
                        phrase = p,
                        meaning = m.ifBlank { item.meaning.trim() },
                        matchRange = range,
                        wordbookTag = tag,
                        inUserWordbook = true
                    )
                )
            }
        }

        // 2. SQLite phrases_dictionary 整词边界匹配
        if (results.size < 6) {
            val sqlPhrases = LexiconSqliteEngine.queryRelatedPhrases(cleanLower, variants, limit = 10)
            for (entry in sqlPhrases) {
                if (results.size >= 6) break
                val p = entry.text.trim()
                val pLower = p.lowercase(Locale.US)
                if (!seen.add(pLower)) continue
                val (_, m) = toShortMeaning(p, entry.pos, entry.meaningZh)
                results.add(
                    CommonPhraseItem(
                        phrase = p,
                        meaning = m.ifBlank { entry.meaningZh.trim() },
                        matchRange = locateMatchRange(p),
                        wordbookTag = "",
                        inUserWordbook = false
                    )
                )
            }
        }

        // 3. 内置四六级/雅思高频搭配表补充
        if (results.size < 6) {
            CURATED_COMMON_PHRASES[cleanLower]?.forEach { (phrase, meaning) ->
                if (results.size < 6 && seen.add(phrase.lowercase(Locale.US))) {
                    results.add(
                        CommonPhraseItem(
                            phrase = phrase,
                            meaning = meaning,
                            matchRange = locateMatchRange(phrase),
                            wordbookTag = "",
                            inUserWordbook = false
                        )
                    )
                }
            }
        }

        return results.take(6)
    }

    internal fun isTrivialInflectionPair(wordA: String, wordB: String): Boolean {
        val a = wordA.trim().lowercase(Locale.US)
        val b = wordB.trim().lowercase(Locale.US)
        if (a == b || a.length < 3 || b.length < 3) return false
        fun isInflectionOf(derived: String, base: String): Boolean {
            if (derived.length <= base.length) return false
            if (derived == "${base}s" || derived == "${base}es" || derived == "${base}ed" || derived == "${base}ing") return true
            if (base.endsWith("e") && (derived == "${base}d" || derived == "${base.dropLast(1)}ing")) return true
            if (base.endsWith("y") && (derived == "${base.dropLast(1)}ies" || derived == "${base.dropLast(1)}ied")) return true
            val last = base.last()
            if (last in 'b'..'z' && last !in setOf('e', 'i', 'o', 'u', 'w', 'x', 'y') &&
                (derived == "$base${last}ed" || derived == "$base${last}ing")
            ) {
                return true
            }
            return false
        }
        return isInflectionOf(a, b) || isInflectionOf(b, a)
    }

    internal data class ConfusableCandidateInput(
        val word: String,
        val pos: String,
        val meaning: String,
        val phonetic: String = "",
        val inUserWordbook: Boolean = false,
        val isCommonLexicon: Boolean = false
    )

    internal data class RankedConfusableCandidate(
        val input: ConfusableCandidateInput,
        val score: Double,
        val diffIndices: Set<Int>,
        val mistakeCount: Int
    )

    /**
     * 拼写相近词精排纯函数（便于单测）：
     * - 过滤常规复数/过去式/分词变形（如 tend -> tends/tended/tending），避免挤占易混词名额；
     * - 短词（4 字母，如 tend）对强同前缀词（prefix >= 3，如 tend -> tender / tense）放宽到编辑距离 <= 2；
     * - 优先高混淆前缀包含对（tend/tender, suit/suite, statue/statute）与常见大纲词/用户词书词。
     */
    internal fun rankSpellingConfusables(
        targetWord: String,
        candidates: Collection<ConfusableCandidateInput>,
        excludedKeys: Set<String> = emptySet(),
        confusedCounts: Map<String, Int> = emptyMap(),
        limit: Int = 8
    ): List<RankedConfusableCandidate> {
        val targetLower = targetWord.trim().lowercase(Locale.US)
        if (targetLower.length < 2) return emptyList()

        val baseMaxDist = when {
            targetLower.length <= 4 -> 1
            targetLower.length <= 6 -> 2
            else -> 3
        }

        val scored = mutableListOf<RankedConfusableCandidate>()
        val seen = HashSet<String>()
        for (cand in candidates) {
            val wl = cand.word.trim().lowercase(Locale.US)
            if (wl.isEmpty() || wl == targetLower || wl.contains(" ") || wl in excludedKeys || !seen.add(wl)) continue

            val mistCount = confusedCounts[wl] ?: 0
            if (mistCount == 0 && isTrivialInflectionPair(targetLower, wl)) continue

            val dist = damerauLevenshtein(targetLower, wl)
            if (dist <= 0) continue

            var prefix = 0
            while (prefix < targetLower.length && prefix < wl.length && targetLower[prefix] == wl[prefix]) {
                prefix++
            }
            var suffix = 0
            while (suffix < targetLower.length - prefix && suffix < wl.length - prefix &&
                targetLower[targetLower.length - 1 - suffix] == wl[wl.length - 1 - suffix]
            ) {
                suffix++
            }

            val hasCuratedTip = wl in CURATED_CONFUSABLE_TIPS
            val isPrefixContained = (wl.startsWith(targetLower) || targetLower.startsWith(wl)) &&
                abs(wl.length - targetLower.length) <= 3
            val effectiveMaxDist = when {
                targetLower.length == 4 && (prefix >= 3 || isPrefixContained || hasCuratedTip) -> 2
                else -> baseMaxDist
            }
            if (mistCount == 0 && dist > effectiveMaxDist) continue

            val diffIndices = computeDiffIndices(cand.word, targetWord)
            if (mistCount == 0 && diffIndices.isEmpty()) continue
            if (mistCount == 0 && !hasCuratedTip && !isPrefixContained && prefix < 2 && (prefix + suffix) < 3) continue

            val maxLen = maxOf(targetLower.length, wl.length).coerceAtLeast(1)
            val sim = 1.0 - dist.toDouble() / maxLen.toDouble()
            val score = sim * 58.0 +
                minOf(prefix, 5) * 10.0 +
                minOf(suffix, 3) * 4.0 +
                (if (isPrefixContained) 18.0 else 0.0) +
                (if (mistCount > 0) 40.0 + mistCount * 5.0 else 0.0) +
                (if (hasCuratedTip) 20.0 else 0.0) +
                (if (cand.inUserWordbook) 12.0 else 0.0) +
                (if (cand.isCommonLexicon) 10.0 else -6.0) -
                dist * 7.0

            scored.add(RankedConfusableCandidate(cand, score, diffIndices, mistCount))
        }

        return scored
            .sortedWith(
                compareByDescending<RankedConfusableCandidate> { it.score }
                    .thenBy { it.input.word.length }
                    .thenBy { it.input.word.lowercase(Locale.US) }
            )
            .take(limit)
    }

    private suspend fun findSpellingConfusables(
        targetWord: String,
        excludedKeys: Set<String>,
        activeBookTitle: String,
        activeWords: List<WordItem>,
        activeByLower: Map<String, WordItem>,
        unitCodeResolver: (WordItem?) -> String
    ): List<ConfusableWordItem> {
        val targetLower = targetWord.lowercase(Locale.US)
        val mistakeRecords = ReadingMistakeRepository.mistakesFlow.value
        val confusedCounts = hashMapOf<String, Int>()
        for (rec in mistakeRecords) {
            val rw = rec.word.trim().lowercase(Locale.US)
            val wrong = rec.wrongOptionText.trim().lowercase(Locale.US)
            if (rw == targetLower && wrong.isNotEmpty() && !wrong.contains(" ") && wrong.all { it in 'a'..'z' || it == '-' }) {
                confusedCounts[wrong] = (confusedCounts[wrong] ?: 0) + 1
            } else if (wrong == targetLower && rw.isNotEmpty() && !rw.contains(" ")) {
                confusedCounts[rw] = (confusedCounts[rw] ?: 0) + 1
            }
        }

        val pool = LinkedHashMap<String, CandidateMeta>()

        // 1. 历史错题混淆词优先召回
        for (cw in confusedCounts.keys) {
            if (cw in excludedKeys) continue
            lookupCandidateMeta(cw, activeByLower)?.let { pool[cw] = it }
        }

        // 2. 当前词书形近候选（对短词放宽长度差 <= 3 以覆盖 tend -> tender / tension 等高频混淆词）
        val maxLenDiff = if (targetLower.length <= 5) 3 else 2
        for (item in activeWords) {
            val wl = item.word.trim().lowercase(Locale.US)
            if (wl.isEmpty() || wl.contains(" ") || wl in excludedKeys || wl in pool) continue
            if (abs(wl.length - targetLower.length) > maxLenDiff) continue
            val (p, m) = toShortMeaning(item.word, item.pos.ifBlank { item.partOfSpeech }, item.meaning)
            if (m.isNotBlank()) {
                pool[wl] = CandidateMeta(item.word.trim(), item.phonetic.trim(), p, m, true, true)
            }
        }

        // 3. SQLite 索引形近粗筛（优先 prefix3 与大纲高频词）
        val sqlCandidates = LexiconSqliteEngine.queryConfusableCandidates(targetWord, limit = 220)
        for (entry in sqlCandidates) {
            val wl = entry.text.trim().lowercase(Locale.US)
            if (wl.isEmpty() || wl.contains(" ") || wl in excludedKeys || wl in pool) continue
            val (p, m) = toShortMeaning(entry.text, entry.pos, entry.meaningZh)
            if (m.isNotBlank()) {
                pool[wl] = CandidateMeta(
                    word = entry.text.trim(),
                    phonetic = entry.phoneticUs.ifBlank { entry.phoneticUk }.trim(),
                    pos = p,
                    meaning = m,
                    inUserWordbook = wl in activeByLower,
                    isCommonLexicon = wl in activeByLower || isCommonLexiconSource(entry)
                )
            }
        }

        val ranked = rankSpellingConfusables(
            targetWord = targetWord,
            candidates = pool.values.map { meta ->
                ConfusableCandidateInput(
                    word = meta.word,
                    pos = meta.pos,
                    meaning = meta.meaning,
                    phonetic = meta.phonetic,
                    inUserWordbook = meta.inUserWordbook,
                    isCommonLexicon = meta.isCommonLexicon
                )
            },
            excludedKeys = excludedKeys,
            confusedCounts = confusedCounts,
            limit = 8
        )

        return ranked.map { sc ->
            val wl = sc.input.word.lowercase(Locale.US)
            val activeItem = activeByLower[wl]
            val uCode = unitCodeResolver(activeItem)
            val tip = buildConfusableTip(
                targetWord = targetWord,
                candWord = sc.input.word,
                mistakeCount = sc.mistakeCount,
                bookTitle = if (activeItem != null) activeBookTitle else "",
                unitCode = uCode
            )
            ConfusableWordItem(
                word = sc.input.word,
                pos = sc.input.pos,
                meaning = sc.input.meaning,
                phonetic = formatSlashPhonetic(sc.input.phonetic),
                diffIndices = sc.diffIndices,
                tipText = tip,
                inUserWordbook = sc.input.inUserWordbook,
                mistakeCount = sc.mistakeCount
            )
        }
    }

    private fun buildConfusableTip(
        targetWord: String,
        candWord: String,
        mistakeCount: Int,
        bookTitle: String,
        unitCode: String
    ): String {
        val candLower = candWord.lowercase(Locale.US)
        CURATED_CONFUSABLE_TIPS[candLower]?.let { curated ->
            return if (mistakeCount > 0) "$curated · 曾误选 $mistakeCount 次" else curated
        }
        val locationSuffix = if (bookTitle.isNotBlank()) {
            if (unitCode.isNotBlank()) " · 属 $bookTitle $unitCode" else " · 属 $bookTitle"
        } else ""
        if (mistakeCount > 0) {
            return "历史错题混淆词 · 曾误选 $mistakeCount 次$locationSuffix"
        }
        val diffDesc = describeLetterDiff(targetWord, candWord)
        return "$diffDesc$locationSuffix"
    }

    private fun describeLetterDiff(targetWord: String, candWord: String): String {
        val a = targetWord.trim().lowercase(Locale.US)
        val b = candWord.trim().lowercase(Locale.US)
        var p = 0
        while (p < a.length && p < b.length && a[p] == b[p]) p++
        var s = 0
        while (s < a.length - p && s < b.length - p && a[a.length - 1 - s] == b[b.length - 1 - s]) s++
        val midA = a.substring(p, a.length - s)
        val midB = b.substring(p, b.length - s)
        return when {
            midA.isNotEmpty() && midB.isNotEmpty() -> "拼写差异：$midA ↔ $midB"
            midA.isEmpty() && midB.isNotEmpty() -> "多出字母：+$midB"
            midA.isNotEmpty() && midB.isEmpty() -> "缺少字母：-$midA"
            else -> "形近易混词"
        }
    }

    private val BRACKET_CONTENT_REGEX = Regex("[（(【\\[<〈][^）)】\\]>〉]{0,24}[）)】\\]>〉]")
    private val POS_PREFIX_REGEX = Regex("(?i)\\b(?:n|v|vt|vi|adj|adv|prep|conj|pron|int|num|art|aux)\\.")
    private val CJK_ONLY_REGEX = Regex("^[\\u4E00-\\u9FA5]{2,6}$")
    private val PURE_ASCII_WORD_REGEX = Regex("^[a-z]{3,20}$")

    private fun extractChineseCoreGlosses(
        rawMeaning: String,
        segments: List<DatabasePosNormalizer.PosMeaningSegment> = emptyList()
    ): List<String> {
        val sources = if (segments.isNotEmpty()) {
            segments.map { it.meaning }
        } else {
            listOf(rawMeaning)
        }
        val out = LinkedHashSet<String>()
        for (src in sources) {
            val cleaned = src
                .replace(BRACKET_CONTENT_REGEX, " ")
                .replace(POS_PREFIX_REGEX, " ")
            cleaned.split(',', '，', ';', '；', '、', '/', '|', '\n', '·', ' ')
                .forEach { rawTok ->
                    var tok = rawTok.trim()
                        .removePrefix("使")
                        .removePrefix("把")
                        .removePrefix("对")
                        .removePrefix("向")
                        .removeSuffix("的")
                        .removeSuffix("地")
                        .removeSuffix("得")
                        .trim()
                    if (tok.length !in 2..6) return@forEach
                    if (CJK_ONLY_REGEX.matches(tok) && tok !in SYNONYM_CHINESE_STOPWORDS) {
                        out.add(tok)
                    }
                }
        }
        return out.take(8)
    }

    private suspend fun findChineseSynonyms(
        targetWord: String,
        targetSegments: List<DatabasePosNormalizer.PosMeaningSegment>,
        targetRawMeaning: String,
        excludedKeys: Set<String>,
        activeBookTitle: String,
        activeWords: List<WordItem>,
        activeByLower: Map<String, WordItem>,
        unitCodeResolver: (WordItem?) -> String
    ): List<SynonymWordItem> {
        val targetLower = targetWord.trim().lowercase(Locale.US)
        if (targetLower.length < 2) return emptyList()
        val targetRootKey = computeRoughRootKey(targetLower)
        val targetGlosses = extractChineseCoreGlosses(targetRawMeaning, targetSegments)
        val targetGlossSet = targetGlosses.toSet()
        val targetPosFlags = targetSegments.flatMap { parsePosFlags(it.pos) }.toSet()

        data class RawCand(
            val wordLower: String,
            var fromCurated: Boolean = false,
            var fromReverseAi: Boolean = false,
            var reverseAiSense: String = "",
            var fromWordbook: Boolean = false,
            var sqlEntry: LexiconSqliteEntry? = null
        )

        val candMap = LinkedHashMap<String, RawCand>()

        fun isSameRootOrExcluded(wl: String): Boolean {
            if (wl.length < 3 || !PURE_ASCII_WORD_REGEX.matches(wl)) return true
            if (wl == targetLower || wl in excludedKeys) return true
            val candRoot = computeRoughRootKey(wl)
            if (candRoot.length >= 3 && targetRootKey.length >= 3 && candRoot == targetRootKey) return true
            if (targetLower.length >= 4 && wl.startsWith(targetLower)) return true
            if (wl.length >= 4 && targetLower.startsWith(wl)) return true
            return false
        }

        // 层 0：反向复用其他词条已导入的 AI 精校同义词组（双向共享）
        LexiconSqliteEngine.findReverseAiSynonymsSync(targetLower, limit = 8).forEach { (sense, peers) ->
            for (peer in peers) {
                val peerLower = peer.trim().lowercase(Locale.US)
                if (!isSameRootOrExcluded(peerLower)) {
                    val holder = candMap.getOrPut(peerLower) { RawCand(peerLower) }
                    holder.fromReverseAi = true
                    if (holder.reverseAiSense.isBlank()) holder.reverseAiSense = sense
                }
            }
        }

        // 层 1：内置高频四六级 / 雅思核心同义词簇
        CURATED_SYNONYM_INDEX[targetLower]?.forEach { synLower ->
            if (!isSameRootOrExcluded(synLower)) {
                candMap.getOrPut(synLower) { RawCand(synLower) }.fromCurated = true
            }
        }

        // 层 2：当前在学词书内同中文核心义词条
        if (targetGlossSet.isNotEmpty()) {
            for (item in activeWords) {
                val wl = item.word.trim().lowercase(Locale.US)
                if (isSameRootOrExcluded(wl)) continue
                val itemGlosses = extractChineseCoreGlosses(item.meaning)
                if (itemGlosses.any { it in targetGlossSet }) {
                    candMap.getOrPut(wl) { RawCand(wl) }.fromWordbook = true
                }
            }

            // 层 3：离线 SQLite 词库反查中文核心词义
            val sqlHits = LexiconSqliteEngine.querySynonymCandidatesByChinese(
                chineseTokens = targetGlosses.take(5),
                excludeWord = targetWord,
                limit = 120
            )
            for (entry in sqlHits) {
                val wl = entry.text.trim().lowercase(Locale.US)
                if (isSameRootOrExcluded(wl)) continue
                val holder = candMap.getOrPut(wl) { RawCand(wl) }
                if (holder.sqlEntry == null) holder.sqlEntry = entry
            }
        }

        if (candMap.isEmpty()) return emptyList()

        data class ScoredSynonym(
            val meta: CandidateMeta,
            val sharedGlosses: List<String>,
            val fromCurated: Boolean,
            val reverseAiSense: String,
            val score: Int
        )

        val scored = mutableListOf<ScoredSynonym>()
        for ((wl, raw) in candMap) {
            val meta = lookupCandidateMeta(wl, activeByLower) ?: raw.sqlEntry?.let { sql ->
                val (p, m) = toShortMeaning(sql.text, sql.pos, sql.meaningZh)
                if (m.isNotBlank()) {
                    CandidateMeta(
                        word = sql.text.trim(),
                        phonetic = sql.phoneticUs.ifBlank { sql.phoneticUk }.trim(),
                        pos = p,
                        meaning = m,
                        inUserWordbook = activeByLower.containsKey(wl),
                        isCommonLexicon = activeByLower.containsKey(wl) || isCommonLexiconSource(sql)
                    )
                } else null
            } ?: continue

            val activeItem = activeByLower[wl]
            val fullMeaning = activeItem?.meaning?.ifBlank { null }
                ?: raw.sqlEntry?.meaningZh?.ifBlank { null }
                ?: meta.meaning
            val candGlosses = extractChineseCoreGlosses(fullMeaning)
            val shared = if (targetGlossSet.isNotEmpty()) {
                candGlosses.filter { it in targetGlossSet }.distinct()
            } else {
                emptyList()
            }

            // 非内置/非 AI 反向同义词簇必须精确命中至少 1 个中文核心义，杜绝模糊子串误匹配
            if (!raw.fromCurated && !raw.fromReverseAi && shared.isEmpty()) continue

            val candPosFlags = parsePosFlags(meta.pos)
            val posMatched = targetPosFlags.isNotEmpty() &&
                candPosFlags.isNotEmpty() &&
                targetPosFlags.any { it in candPosFlags }

            var score = 0
            if (raw.fromReverseAi) score += 68
            if (raw.fromCurated) score += 55
            score += shared.size.coerceAtMost(3) * 28
            if (meta.inUserWordbook || raw.fromWordbook) score += 18
            if (meta.isCommonLexicon) score += 10 else score -= 10
            if (posMatched) {
                score += 16
            } else if (!raw.fromCurated && !raw.fromReverseAi && targetPosFlags.isNotEmpty() && candPosFlags.isNotEmpty()) {
                score -= 24
            }
            if ((raw.sqlEntry?.wordErrorCount ?: 0) > 0) score += 6
            if (wl.length > 14) score -= 8

            if (score >= 24) {
                scored.add(
                    ScoredSynonym(
                        meta = meta,
                        sharedGlosses = shared,
                        fromCurated = raw.fromCurated,
                        reverseAiSense = raw.reverseAiSense,
                        score = score
                    )
                )
            }
        }

        return scored
            .sortedWith(
                compareByDescending<ScoredSynonym> { it.score }
                    .thenByDescending { it.meta.inUserWordbook }
                    .thenBy { it.meta.word.length }
            )
            .take(6)
            .map { sc ->
                val wl = sc.meta.word.lowercase(Locale.US)
                val activeItem = activeByLower[wl]
                val uCode = unitCodeResolver(activeItem)
                val sharedText = when {
                    sc.reverseAiSense.isNotBlank() -> "义项：${sc.reverseAiSense}"
                    sc.sharedGlosses.isNotEmpty() -> "同义：${sc.sharedGlosses.take(2).joinToString(" / ")}"
                    sc.fromCurated -> "核心近义词"
                    else -> ""
                }
                SynonymWordItem(
                    word = sc.meta.word,
                    pos = sc.meta.pos,
                    meaning = sc.meta.meaning,
                    phonetic = formatSlashPhonetic(sc.meta.phonetic),
                    sharedGloss = sharedText,
                    inUserWordbook = activeItem != null,
                    wordbookTitle = if (activeItem != null) activeBookTitle else "",
                    unitCode = uCode,
                    senseGroup = sc.reverseAiSense
                )
            }
    }

    /**
     * 短语同义表达召回（支持短语 <-> 短语 与 短语 <-> 同义单词）：
     * 层 0：反向复用 AI 精校同义词组；
     * 层 1：内置四六级/雅思高频同义短语簇（如 as never before <-> like never before / unprecedentedly）；
     * 层 2：当前词书内共享中文核心义项的短语与单词；
     * 层 3：离线 SQLite phrases_dictionary + words_dictionary 按中文核心义反查（优先常见大纲词）。
     */
    internal fun getCuratedPhraseSynonymsFor(phraseRaw: String): Set<String> {
        val key = phraseRaw.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")
        return CURATED_PHRASE_SYNONYM_INDEX[key].orEmpty()
    }

    private suspend fun findPhraseSynonyms(
        targetPhrase: String,
        targetSegments: List<DatabasePosNormalizer.PosMeaningSegment>,
        targetRawMeaning: String,
        activeBookTitle: String,
        activeWords: List<WordItem>,
        activeByLower: Map<String, WordItem>,
        unitCodeResolver: (WordItem?) -> String
    ): List<SynonymWordItem> {
        val targetLower = targetPhrase.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")
        if (targetLower.length < 3 || !targetLower.contains(" ")) return emptyList()

        val targetGlosses = extractChineseCoreGlosses(targetRawMeaning, targetSegments)
        val targetGlossSet = targetGlosses.toSet()

        data class RawPhraseSyn(
            val keyLower: String,
            var fromReverseAi: Boolean = false,
            var reverseAiSense: String = "",
            var fromCurated: Boolean = false,
            var fromWordbook: Boolean = false,
            var sqlEntry: LexiconSqliteEntry? = null
        )

        val candMap = LinkedHashMap<String, RawPhraseSyn>()

        fun isExcluded(keyLower: String): Boolean {
            if (keyLower.length < 2 || keyLower == targetLower) return true
            if (keyLower.any { it !in 'a'..'z' && it != ' ' && it != '-' && it != '\'' && it != '.' }) return true
            return false
        }

        // 层 0：反向复用其他词条已导入的 AI 精校同义词组
        LexiconSqliteEngine.findReverseAiSynonymsSync(targetLower, limit = 8).forEach { (sense, peers) ->
            for (peer in peers) {
                val pl = peer.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")
                if (!isExcluded(pl)) {
                    val h = candMap.getOrPut(pl) { RawPhraseSyn(pl) }
                    h.fromReverseAi = true
                    if (h.reverseAiSense.isBlank()) h.reverseAiSense = sense
                }
            }
        }

        // 层 1：内置高频同义短语/单词对照簇
        getCuratedPhraseSynonymsFor(targetLower).forEach { synKey ->
            if (!isExcluded(synKey)) {
                candMap.getOrPut(synKey) { RawPhraseSyn(synKey) }.fromCurated = true
            }
        }

        // 层 2：当前词书内共享中文核心义项的短语与单词
        if (targetGlossSet.isNotEmpty()) {
            for (item in activeWords) {
                val wl = item.word.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")
                if (isExcluded(wl)) continue
                val glosses = extractChineseCoreGlosses(item.meaning)
                if (glosses.any { it in targetGlossSet }) {
                    candMap.getOrPut(wl) { RawPhraseSyn(wl) }.fromWordbook = true
                }
            }

            // 层 3a：SQLite 短语库反查中文核心义
            val sqlPhrases = LexiconSqliteEngine.queryPhraseSynonymCandidatesByChinese(
                chineseTokens = targetGlosses.take(5),
                excludePhrase = targetLower,
                limit = 60
            )
            for (entry in sqlPhrases) {
                val pl = entry.text.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")
                if (isExcluded(pl)) continue
                val h = candMap.getOrPut(pl) { RawPhraseSyn(pl) }
                if (h.sqlEntry == null) h.sqlEntry = entry
            }

            // 层 3b：SQLite 单词库反查中文核心义（短语常有精准的单字同义词，如 as never before -> unprecedentedly）
            val sqlWords = LexiconSqliteEngine.querySynonymCandidatesByChinese(
                chineseTokens = targetGlosses.take(5),
                excludeWord = targetLower,
                limit = 80
            )
            for (entry in sqlWords) {
                val wl = entry.text.trim().lowercase(Locale.US)
                if (isExcluded(wl)) continue
                val h = candMap.getOrPut(wl) { RawPhraseSyn(wl) }
                if (h.sqlEntry == null) h.sqlEntry = entry
            }
        }

        if (candMap.isEmpty()) return emptyList()

        data class ScoredPhraseSyn(
            val meta: CandidateMeta,
            val sharedGlosses: List<String>,
            val fromCurated: Boolean,
            val reverseAiSense: String,
            val score: Int
        )

        val scored = mutableListOf<ScoredPhraseSyn>()
        for ((keyLower, raw) in candMap) {
            val meta = lookupCandidateMeta(keyLower, activeByLower) ?: raw.sqlEntry?.let { sql ->
                val (p, m) = toShortMeaning(sql.text, sql.pos, sql.meaningZh)
                if (m.isNotBlank()) {
                    CandidateMeta(
                        word = sql.text.trim(),
                        phonetic = sql.phoneticUs.ifBlank { sql.phoneticUk }.trim(),
                        pos = p,
                        meaning = m,
                        inUserWordbook = activeByLower.containsKey(keyLower),
                        isCommonLexicon = activeByLower.containsKey(keyLower) || isCommonLexiconSource(sql)
                    )
                } else null
            } ?: if (raw.fromCurated || raw.fromReverseAi) {
                CandidateMeta(
                    word = keyLower,
                    phonetic = "",
                    pos = if (keyLower.contains(" ")) "phr." else "",
                    meaning = targetGlosses.take(2).joinToString("，"),
                    inUserWordbook = false,
                    isCommonLexicon = true
                )
            } else null
            if (meta == null) continue

            val activeItem = activeByLower[keyLower]
            val fullMeaning = activeItem?.meaning?.ifBlank { null }
                ?: raw.sqlEntry?.meaningZh?.ifBlank { null }
                ?: meta.meaning
            val candGlosses = extractChineseCoreGlosses(fullMeaning)
            val shared = if (targetGlossSet.isNotEmpty()) {
                candGlosses.filter { it in targetGlossSet }.distinct()
            } else {
                emptyList()
            }

            if (!raw.fromCurated && !raw.fromReverseAi && shared.isEmpty()) continue

            var score = 0
            if (raw.fromReverseAi) score += 68
            if (raw.fromCurated) score += 60
            score += shared.size.coerceAtMost(3) * 30
            if (meta.inUserWordbook || raw.fromWordbook) score += 18
            if (meta.isCommonLexicon) score += 10 else score -= 8
            if (keyLower.contains(" ")) score += 6 // 同为短语表达略有加分
            if (score >= 26) {
                scored.add(
                    ScoredPhraseSyn(
                        meta = meta,
                        sharedGlosses = shared,
                        fromCurated = raw.fromCurated,
                        reverseAiSense = raw.reverseAiSense,
                        score = score
                    )
                )
            }
        }

        return scored
            .sortedWith(
                compareByDescending<ScoredPhraseSyn> { it.score }
                    .thenByDescending { it.meta.inUserWordbook }
                    .thenBy { it.meta.word.length }
            )
            .take(8)
            .map { sc ->
                val wl = sc.meta.word.lowercase(Locale.US)
                val activeItem = activeByLower[wl]
                val uCode = unitCodeResolver(activeItem)
                val sharedText = when {
                    sc.reverseAiSense.isNotBlank() -> "义项：${sc.reverseAiSense}"
                    sc.sharedGlosses.isNotEmpty() -> "同义：${sc.sharedGlosses.take(2).joinToString(" / ")}"
                    sc.fromCurated -> "高频同义表达"
                    else -> ""
                }
                SynonymWordItem(
                    word = sc.meta.word,
                    pos = sc.meta.pos,
                    meaning = sc.meta.meaning,
                    phonetic = formatSlashPhonetic(sc.meta.phonetic),
                    sharedGloss = sharedText,
                    inUserWordbook = activeItem != null,
                    wordbookTitle = if (activeItem != null) activeBookTitle else "",
                    unitCode = uCode,
                    senseGroup = sc.reverseAiSense
                )
            }
    }

    private fun damerauLevenshtein(a: String, b: String): Int {
        val n = a.length
        val m = b.length
        if (n == 0) return m
        if (m == 0) return n
        val d = Array(n + 1) { IntArray(m + 1) }
        for (i in 0..n) d[i][0] = i
        for (j in 0..m) d[0][j] = j
        for (i in 1..n) {
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = minOf(
                    d[i - 1][j] + 1,
                    d[i][j - 1] + 1,
                    d[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = minOf(best, d[i - 2][j - 2] + 1)
                }
                d[i][j] = best
            }
        }
        return d[n][m]
    }

    /**
     * 前后缀优先对齐 + 中间段 DP-LCS，计算 candidate 中相对 referenceWord 不同的字符下标
     */
    fun computeDiffIndices(candidate: String, referenceWord: String): Set<Int> {
        val a = candidate.trim()
        val b = referenceWord.trim()
        if (a.isEmpty() || b.isEmpty() || a.equals(b, ignoreCase = true)) return emptySet()

        val aLow = a.lowercase(Locale.US)
        val bLow = b.lowercase(Locale.US)
        val n = aLow.length
        val m = bLow.length

        var prefix = 0
        while (prefix < n && prefix < m && aLow[prefix] == bLow[prefix]) prefix++
        var suffix = 0
        while (suffix < n - prefix && suffix < m - prefix &&
            aLow[n - 1 - suffix] == bLow[m - 1 - suffix]
        ) {
            suffix++
        }

        val midA = aLow.substring(prefix, n - suffix)
        val midB = bLow.substring(prefix, m - suffix)
        val ma = midA.length
        val mb = midB.length

        val dp = Array(ma + 1) { IntArray(mb + 1) }
        for (i in ma - 1 downTo 0) {
            for (j in mb - 1 downTo 0) {
                dp[i][j] = if (midA[i] == midB[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }

        val matchedInMidA = BooleanArray(ma)
        var i = 0
        var j = 0
        while (i < ma && j < mb) {
            when {
                midA[i] == midB[j] -> {
                    matchedInMidA[i] = true
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> i++
                else -> j++
            }
        }

        val out = hashSetOf<Int>()
        for (k in 0 until ma) {
            if (!matchedInMidA[k]) out.add(prefix + k)
        }
        return out
    }

    private val AFFIX_MEANING_MAP: Map<String, Pair<String, String>> = mapOf(
        // 常见名词后缀
        "-ance" to ("名词后缀" to "表示“状态、性质、行为或相关器具”"),
        "-ence" to ("名词后缀" to "表示“状态、性质、程度或行为”"),
        "-ancy" to ("名词后缀" to "表示“状态、性质或情况”"),
        "-ency" to ("名词后缀" to "表示“状态、性质或趋势”"),
        "-er" to ("名词后缀" to "表示“做……的人、职业或工具/器物”"),
        "-or" to ("名词后缀" to "表示“执行动作的人、职位或装置”"),
        "-eer" to ("名词后缀" to "表示“从事……工作的专业人员”"),
        "-ment" to ("名词后缀" to "表示“行为、过程、结果或机构”"),
        "-tion" to ("名词后缀" to "表示“行为、过程、状态或抽象结果”"),
        "-sion" to ("名词后缀" to "表示“动作、过程或形成的状态”"),
        "-ation" to ("名词后缀" to "表示“动作过程、制度或结果”"),
        "-ition" to ("名词后缀" to "表示“行为、状态或结果”"),
        "-ication" to ("名词后缀" to "表示“……化、使成为……的过程”"),
        "-ization" to ("名词后缀" to "表示“……化、使成为……的体系”"),
        "-isation" to ("名词后缀" to "表示“……化、使成为……的体系”"),
        "-ness" to ("名词后缀" to "加在形容词后，表示“……的性质或状态”"),
        "-ity" to ("名词后缀" to "加在形容词后，表示“……的性质、能力或程度”"),
        "-ability" to ("名词后缀" to "表示“能够……的能力或性质”"),
        "-ibility" to ("名词后缀" to "表示“可被……的性质或可能”"),
        "-ship" to ("名词后缀" to "表示“身份、地位、关系或技能”"),
        "-hood" to ("名词后缀" to "表示“时期、身份、状态或群体”"),
        "-ist" to ("名词后缀" to "表示“从事……的人或……主义者”"),
        "-ism" to ("名词后缀" to "表示“主义、学说、制度或现象”"),
        "-ant" to ("名词/形容词后缀" to "作名词表“……的人/物”；作形容词表“……的”"),
        "-ent" to ("名词/形容词后缀" to "作名词表“……的人/物”；作形容词表“……的”"),
        "-acy" to ("名词后缀" to "表示“性质、状态或职权”"),
        "-ery" to ("名词后缀" to "表示“场所、行业、行为或总称”"),
        "-ary" to ("形容词/名词后缀" to "表“与……有关的”或“人/场所”"),
        "-ory" to ("形容词/名词后缀" to "表“具有……性质的”或“场所/物”"),
        "-ian" to ("名词/形容词后缀" to "表示“……专家、某地人或……的”"),
        // 常见形容词/副词/动词后缀
        "-ed" to ("形容词/过去分词后缀" to "表示“已……的、被……的、具有……特征的”"),
        "-ing" to ("形容词/动名词后缀" to "表示“正在……的、令人……的”或动作本身"),
        "-al" to ("形容词/名词后缀" to "作形容词表“属于……的”；作名词表“动作过程、结果或人”"),
        "-ial" to ("形容词/名词后缀" to "多表“与……相关的、具有……特征的”，偶作名词表相关事物"),
        "-ic" to ("形容词/名词后缀" to "作形容词表“……的、具有……性质的”；作名词表“具有该性质的物质、事物、学科或人”"),
        "-ical" to ("形容词后缀" to "表示“与……有关的、……性质的”"),
        "-ive" to ("形容词/名词后缀" to "作形容词表“有……倾向的、起……作用的”；作名词表“执行该作用的人或物”"),
        "-tive" to ("形容词后缀" to "表示“具有……属性或倾向的”"),
        "-sive" to ("形容词后缀" to "表示“倾向于……的、……性质的”"),
        "-able" to ("形容词后缀" to "表示“能够……的、值得……的、可被……的”"),
        "-ible" to ("形容词后缀" to "表示“可……的、易于……的”"),
        "-ful" to ("形容词后缀" to "表示“充满……的、具有……特质的”"),
        "-less" to ("否定形容词后缀" to "表示“无……的、缺少……的”"),
        "-ous" to ("形容词后缀" to "表示“充满……的、具有……性质的”"),
        "-ious" to ("形容词后缀" to "表示“富有……的、……性质的”"),
        "-eous" to ("形容词后缀" to "表示“像……的、具有……特征的”"),
        "-y" to ("形容词/名词后缀" to "表示“多……的、有……特征的”"),
        "-ly" to ("副词/形容词后缀" to "多加在形容词后表“……地”；加在名词后表“如……般的”"),
        "-ingly" to ("副词后缀" to "表示“以……的方式、令人……地”"),
        "-ally" to ("副词后缀" to "表示“在……方面、……地”"),
        "-ically" to ("副词后缀" to "表示“从……角度、……地”"),
        "-ate" to ("动词/形容词后缀" to "作动词表“使成为、做……”；作形容词表“具有……的”"),
        "-ize" to ("动词后缀" to "表示“使……化、变成……”"),
        "-ise" to ("动词后缀" to "表示“使……化、变成……”（英式常见）"),
        "-en" to ("动词/形容词后缀" to "表示“使变得……”或“由……制成的”"),
        "-ion" to ("名词后缀" to "表示“行为、过程或状态结果”"),
        "-t" to ("名词/形容词后缀" to "词干尾辅音交替派生，常表抽象结果、意图或状态"),
        "-ption" to ("名词后缀" to "表示“行为、过程或抽象结果”"),
        "-ptive" to ("形容词后缀" to "表示“具有……倾向或性质的”"),
        "-tious" to ("形容词后缀" to "表示“具有……倾向、充满……性质的”"),
        "-sible" to ("形容词后缀" to "表示“能够……的、易于……的”"),
        "-se" to ("名词后缀" to "由动词词干演变而来，表示动作结果或状态"),
        "-ce" to ("名词后缀" to "表示“性质、状态或抽象概念”"),
        "-cy" to ("名词后缀" to "表示“状态、性质或职位”"),
        "-cation" to ("名词后缀" to "表示“使成为……的行为或过程”"),
        "-faction" to ("名词后缀" to "表示“制作、达成或满足的结果”"),
        // 常见前缀
        "at-" to ("方向/加强前缀" to "同 ad-，表示“朝向、到达或加强动作”"),
        "ad-" to ("方向/加强前缀" to "表示“朝向、接近、增加或加强”"),
        "ex-" to ("方向/向外前缀" to "表示“向外、超出、延伸或前任”"),
        "con-" to ("聚合/加强前缀" to "表示“共同、一起或完全加强”"),
        "com-" to ("聚合/加强前缀" to "表示“共同、一起或完全加强”"),
        "pro-" to ("方向前缀" to "表示“向前、赞成、预先或代替”"),
        "per-" to ("贯穿/彻底前缀" to "表示“贯穿、完全、彻底”"),
        "ab-" to ("分离前缀" to "表示“脱离、远离、相反”"),
        "ob-" to ("相对前缀" to "表示“朝向、相对、阻碍”"),
        "trans-" to ("跨越前缀" to "表示“跨越、转移、改变”"),
        "en-" to ("使动前缀" to "表示“使成为、置于……之中”"),
        "em-" to ("使动前缀" to "表示“使成为、置于……之中”"),
        "un-" to ("否定/反向前缀" to "表示“不、非”或“撤销/反向动作”"),
        "re-" to ("动词前缀" to "表示“再次、重新”或“向回、返回”"),
        "dis-" to ("否定/分离前缀" to "表示“不、反对、取消或分开”"),
        "in-" to ("否定/方向前缀" to "多表示“不、非”，或表示“向内、进入”"),
        "im-" to ("否定/方向前缀" to "在 b/p/m 前表“不、非”，或“向内”"),
        "ir-" to ("否定前缀" to "在 r 前表示“不、非”"),
        "il-" to ("否定前缀" to "在 l 前表示“不、非”"),
        "de-" to ("反向/去除前缀" to "表示“去除、取消、下降或反转”"),
        "non-" to ("否定前缀" to "表示“非、不、无”"),
        "mis-" to ("否定前缀" to "表示“错误地、误……”"),
        "pre-" to ("时间/位置前缀" to "表示“在……之前、预先”"),
        "sub-" to ("层级/位置前缀" to "表示“下级、次级、子……或在……之下”"),
        "over-" to ("程度/位置前缀" to "表示“过度、超过或在……上方”"),
        "under-" to ("程度/位置前缀" to "表示“不足、在……之下或下属”"),
        "inter-" to ("关系前缀" to "表示“在……之间、相互”"),
        "super-" to ("程度前缀" to "表示“超级、超越、在……之上”"),
        "anti-" to ("对立前缀" to "表示“反对、抗、防……”"),
        "out-" to ("方向/比较前缀" to "表示“向外、超出、胜过”"),
        "co-" to ("协作前缀" to "表示“共同、一起、互相”")
    )

    private data class PosAwareAffixSpec(
        val noun: Pair<String, String>? = null,
        val adj: Pair<String, String>? = null,
        val verb: Pair<String, String>? = null,
        val adv: Pair<String, String>? = null
    )

    private val POS_AWARE_SUFFIX_MAP: Map<String, PosAwareAffixSpec> = mapOf(
        "-ic" to PosAwareAffixSpec(
            noun = "名词后缀" to "此处作名词后缀，表示“具有该特质的物质/药剂、学科、事物或人”（也常作形容词后缀）",
            adj = "形容词后缀" to "表示“……的、具有……性质的”"
        ),
        "-al" to PosAwareAffixSpec(
            noun = "名词后缀" to "此处作名词后缀，表示“动作过程、结果或相关事物”",
            adj = "形容词后缀" to "表示“属于……的、具有……性质的”"
        ),
        "-ial" to PosAwareAffixSpec(
            noun = "名词后缀" to "此处作名词后缀，表示“与该词根相关的事物或人”",
            adj = "形容词后缀" to "表示“具有……特征的、与……相关的”"
        ),
        "-ive" to PosAwareAffixSpec(
            noun = "名词后缀" to "此处作名词后缀，表示“起该作用的人、物品或成分”",
            adj = "形容词后缀" to "表示“有……倾向的、起……作用的”"
        ),
        "-ant" to PosAwareAffixSpec(
            noun = "名词后缀" to "此处作名词后缀，表示“做……的人、执行者或物质/制剂”",
            adj = "形容词后缀" to "此处作形容词后缀，表示“处于……状态的、……的”"
        ),
        "-ent" to PosAwareAffixSpec(
            noun = "名词后缀" to "此处作名词后缀，表示“做……的人、机构或物质”",
            adj = "形容词后缀" to "此处作形容词后缀，表示“具有……性质的、……的”"
        ),
        "-ary" to PosAwareAffixSpec(
            noun = "名词后缀" to "此处作名词后缀，表示“相关场所、汇编或从事该工作的人”",
            adj = "形容词后缀" to "此处作形容词后缀，表示“与……有关的、……性质的”"
        ),
        "-ory" to PosAwareAffixSpec(
            noun = "名词后缀" to "此处作名词后缀，表示“……的场所、装置或事物”",
            adj = "形容词后缀" to "此处作形容词后缀，表示“具有……性质的、用于……的”"
        ),
        "-ian" to PosAwareAffixSpec(
            noun = "名词后缀" to "此处作名词后缀，表示“……专家、从业者或某地人”",
            adj = "形容词后缀" to "此处作形容词后缀，表示“与……相关的、某地/流派的”"
        ),
        "-ed" to PosAwareAffixSpec(
            adj = "形容词后缀" to "表示“已……的、被……的、具有……特征的”",
            verb = "动词过去式/分词" to "表示动作的过去式或被动/完成态"
        ),
        "-ing" to PosAwareAffixSpec(
            noun = "名词/动名词后缀" to "此处作名词后缀，表示“该动作本身、结果或相关物品”",
            adj = "形容词后缀" to "此处作形容词后缀，表示“正在……的、令人……的”"
        ),
        "-ate" to PosAwareAffixSpec(
            verb = "动词后缀" to "此处作动词后缀，表示“使成为、做……、施加……”",
            adj = "形容词后缀" to "此处作形容词后缀，表示“具有……特征的、处于……状态的”",
            noun = "名词后缀" to "此处作名词后缀，表示“……的人、职位或化合物”"
        ),
        "-y" to PosAwareAffixSpec(
            noun = "名词后缀" to "此处作名词后缀，表示“性质、状态、行为或小称事物”",
            adj = "形容词后缀" to "此处作形容词后缀，表示“多……的、有……特征的”"
        ),
        "-ly" to PosAwareAffixSpec(
            adv = "副词后缀" to "加在形容词后，表示“……地、以……的方式”",
            adj = "形容词后缀" to "此处加在名词后作形容词，表示“如……般的、每……的”"
        ),
        "-en" to PosAwareAffixSpec(
            verb = "动词后缀" to "此处作动词后缀，表示“使变得……、增强……”",
            adj = "形容词后缀" to "此处作形容词后缀，表示“由……制成的、具有……质地的”"
        ),
        "-er" to PosAwareAffixSpec(
            noun = "名词后缀" to "表示“做……的人、职业或工具/器物”",
            adj = "形容词比较级" to "表示程度“更……”"
        )
    )

    private fun parsePosFlags(rawPos: String): Set<String> {
        if (rawPos.isBlank()) return emptySet()
        val flags = linkedSetOf<String>()
        rawPos.lowercase(Locale.US)
            .split('/', ',', ';', '；', ' ', '、', '&')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { tok ->
                when {
                    tok == "n." || tok == "n" -> flags.add("n")
                    tok == "adj." || tok == "adj" || tok == "a." || tok == "a" -> flags.add("adj")
                    tok == "adv." || tok == "adv" || tok == "ad." || tok == "ad" -> flags.add("adv")
                    tok == "v." || tok == "v" || tok == "vt." || tok == "vt" || tok == "vi." || tok == "vi" -> flags.add("v")
                }
            }
        return flags
    }

    fun explainAffix(
        affixTag: String,
        parentWord: String = "",
        derivedWord: String = "",
        derivedPos: String = ""
    ): AffixExplanation {
        val raw = affixTag.trim()
        val normalizedKey = when {
            raw.startsWith("+") -> "-" + raw.removePrefix("+").lowercase(Locale.US)
            raw.endsWith("+") -> raw.removeSuffix("+").lowercase(Locale.US) + "-"
            else -> raw.lowercase(Locale.US)
        }
        val posFlags = parsePosFlags(derivedPos)
        val isPureNoun = posFlags == setOf("n")
        val isPureAdj = posFlags == setOf("adj")
        val isPureVerb = posFlags == setOf("v")
        val isPureAdv = posFlags == setOf("adv")

        // 1. 优先命中“词性感知分流表”，确保气泡与派生词真实词性 100% 一致
        val posAware = POS_AWARE_SUFFIX_MAP[normalizedKey]
        val posSpecificMatch: Pair<String, String>? = when {
            posAware == null -> null
            isPureNoun -> posAware.noun
            isPureAdj -> posAware.adj
            isPureVerb -> posAware.verb
            isPureAdv -> posAware.adv
            else -> null
        }

        val direct = AFFIX_MEANING_MAP[normalizedKey]
        var (cat, desc) = when {
            posSpecificMatch != null -> posSpecificMatch
            direct != null -> direct
            raw.startsWith("+") && raw.contains("-") -> "复合词缀" to "通过连字符拼接构成专有复合词"
            raw.contains("/") -> {
                val parts = raw.split("/").map { it.trim() }.filter { it.isNotEmpty() }
                val meanings = parts.mapNotNull { part ->
                    val k = if (part.startsWith("-")) part.lowercase(Locale.US) else part.lowercase(Locale.US).trimEnd('-') + "-"
                    AFFIX_MEANING_MAP[k]?.let { "${part}(${it.first})" }
                }
                if (meanings.isNotEmpty()) {
                    "前后缀组合" to meanings.joinToString(" + ")
                } else {
                    "派生词缀" to "由前后缀组合构成的二级派生词"
                }
            }
            raw.endsWith("-") || raw.endsWith("+") -> "词缀前缀" to "加在词根前面，用于改变方向、否定或语义范围"
            else -> "派生后缀" to "加在词根后面，用于转换词性或延伸词义"
        }

        // 2. 通用防矛盾兜底：若仍出现静态单义后缀与实际词条词性冲突，自动修正展示口径，绝不自相矛盾
        if (posSpecificMatch == null && normalizedKey.startsWith("-") && posFlags.size == 1) {
            val actualCnPos = when (posFlags.first()) {
                "n" -> "名词"
                "adj" -> "形容词"
                "v" -> "动词"
                "adv" -> "副词"
                else -> ""
            }
            val staticSingleMismatch = actualCnPos.isNotEmpty() &&
                !cat.contains(actualCnPos) &&
                (cat.contains("名词") || cat.contains("形容词") || cat.contains("动词") || cat.contains("副词"))
            if (staticSingleMismatch) {
                val origCat = cat
                cat = "${actualCnPos}用法（常作$origCat）"
                desc = "在本词中转化为${actualCnPos}使用；原$origCat$desc"
            }
        }

        val formula = if (parentWord.isNotBlank() && derivedWord.isNotBlank()) {
            "$parentWord + $raw → $derivedWord"
        } else {
            ""
        }
        return AffixExplanation(
            tag = raw,
            category = cat,
            meaning = desc,
            formula = formula
        )
    }
}
