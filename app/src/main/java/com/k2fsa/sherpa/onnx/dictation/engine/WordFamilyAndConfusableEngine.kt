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

data class WordFamilyNode(
    val word: String,
    val affixTag: String,        // 如 "-er", "-ment", "-ing", "un-", "re-"
    val pos: String,
    val meaning: String,
    val phonetic: String = "",
    val depth: Int = 1,          // 1 = 一级派生, 2 = 二级派生（阶梯缩进）
    val inUserWordbook: Boolean = false
)

data class WordFamilyTree(
    val rootWord: String,
    val rootPos: String,
    val rootMeaning: String,
    val nodes: List<WordFamilyNode>
)

data class ConfusableWordItem(
    val word: String,
    val pos: String,
    val meaning: String,
    val phonetic: String = "",
    val diffIndices: Set<Int>,   // 需要红字+加粗+下划线高亮的字符下标
    val tipText: String,         // 如 "e = excellent（优秀 → 称赞）" 或 "历史错题混淆词 · 属 4级的-1"
    val inUserWordbook: Boolean = false,
    val mistakeCount: Int = 0
)

data class WordDictionaryDetail(
    val word: String,
    val phonetic: String,
    val posSegments: List<DatabasePosNormalizer.PosMeaningSegment>,
    val wordbookTitle: String = "",
    val unitCode: String = "",
    val studyStatus: Int = 0,
    val familyTree: WordFamilyTree?,
    val confusables: List<ConfusableWordItem>
)

/**
 * 离线单词快搜 + 词干家族进化树 + 拼写相近词辨析引擎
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
        "ism", "ion", "ial", "ian", "eer", "ery", "ory", "er", "or",
        "al", "ly", "ic", "ed", "en", "y"
    )

    private val VALID_DERIV_PREFIXES = listOf(
        "under", "inter", "super", "over", "anti", "dis", "mis", "non",
        "pre", "sub", "out", "un", "re", "in", "im", "ir", "il", "de", "co"
    )

    // 高频四六级 / 雅思经典形近易混词速记辨析表（双向/组内查询）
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

    /**
     * 快速词干/词根归一化键（供 SQLite idx_words_root_key 索引与家族聚合使用）
     */
    fun computeRoughRootKey(rawWord: String): String {
        var s = rawWord.trim().lowercase(Locale.US)
        if (s.isEmpty() || s.contains(" ")) return ""

        // 仅在剥离前缀后仍剩 >= 4 个字母时剥离常见前缀
        for (pref in COMMON_PREFIXES) {
            if (s.startsWith(pref) && s.length - pref.length >= 4) {
                s = s.removePrefix(pref)
                break
            }
        }
        // 最多剥离两轮派生后缀，归并如 commander / commandment / commanding -> command
        repeat(2) {
            var stripped = false
            for (suf in ROUGH_ROOT_SUFFIXES) {
                if (s.endsWith(suf) && s.length - suf.length >= 4) {
                    var next = s.dropLast(suf.length)
                    // 双写辅音还原 (running -> run, stopped -> stop)
                    if (next.length >= 4 && next[next.length - 1] == next[next.length - 2] &&
                        next.last() !in setOf('l', 's', 'f', 'z')
                    ) {
                        next = next.dropLast(1)
                    }
                    // 变 i 为 y 还原 (applic -> apply 近似归并, happily -> happ)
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
     * 构建单词全维度词典详情：主词头 + 多词性释义 + 阶梯式单词家族树 + 拼写相近词（红字差异 + 辨析速记）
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

        // 1. 构建家族进化树（短语不做词干家族树）
        val familyTree = if (isSingleWord) {
            buildWordFamilyTree(
                targetWord = displayWord,
                targetSegments = segments,
                activeByLower = activeByLower
            )
        } else {
            null
        }

        // 2. 构建拼写相近词（排除家族树内全部派生词）
        val familyExcludedKeys = buildSet {
            add(targetLower)
            if (familyTree != null) {
                add(familyTree.rootWord.lowercase(Locale.US))
                familyTree.nodes.forEach { add(it.word.lowercase(Locale.US)) }
            }
        }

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

        WordDictionaryDetail(
            word = displayWord,
            phonetic = formatSlashPhonetic(rawPhonetic),
            posSegments = segments,
            wordbookTitle = if (activeItem != null) activeBookTitle else sqlEntry?.lastWordbookTitle.orEmpty(),
            unitCode = unitCodeOf(activeItem),
            studyStatus = activeItem?.studyStatus ?: sqlEntry?.studyStatus ?: 0,
            familyTree = familyTree,
            confusables = confusables
        )
    }

    private fun formatSlashPhonetic(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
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
        val inUserWordbook: Boolean
    )

    private fun toShortMeaning(word: String, pos: String, meaning: String): Pair<String, String> {
        val segs = DatabasePosNormalizer.extractPosSegments(word, pos, meaning)
        val first = segs.firstOrNull()
        val p = first?.pos?.ifBlank { pos }.orEmpty().trim()
        val m = first?.meaning?.ifBlank { meaning }.orEmpty().trim()
            .split('；', ';').take(2).joinToString("·")
        return p to m
    }

    private suspend fun buildWordFamilyTree(
        targetWord: String,
        targetSegments: List<DatabasePosNormalizer.PosMeaningSegment>,
        activeByLower: Map<String, WordItem>
    ): WordFamilyTree? {
        val targetLower = targetWord.lowercase(Locale.US)
        val roughRoot = computeRoughRootKey(targetLower)

        // 先尝试反查最短合法词根（如查 commander -> 定位到 command）
        val possibleRoots = linkedSetOf<String>()
        possibleRoots.add(targetLower)
        if (roughRoot.length >= 3) {
            possibleRoots.add(roughRoot)
            possibleRoots.add(roughRoot + "e")
            if (roughRoot.endsWith("i")) possibleRoots.add(roughRoot.dropLast(1) + "y")
        }
        // 单层前缀/后缀剥离试探
        for (pref in VALID_DERIV_PREFIXES) {
            if (targetLower.startsWith(pref) && targetLower.length - pref.length >= 4) {
                possibleRoots.add(targetLower.removePrefix(pref))
            }
        }
        for (suf in VALID_DERIV_SUFFIXES) {
            if (targetLower.endsWith(suf) && targetLower.length - suf.length >= 3) {
                val base = targetLower.dropLast(suf.length)
                possibleRoots.add(base)
                possibleRoots.add(base + "e")
                if (base.endsWith("i")) possibleRoots.add(base.dropLast(1) + "y")
                if (base.length >= 4 && base[base.length - 1] == base[base.length - 2]) {
                    possibleRoots.add(base.dropLast(1))
                }
            }
        }

        // 找到真实存在于词典/词书中最短的合法词根
        var chosenRootWord = targetLower
        var chosenRootMeta: CandidateMeta? = null
        val sortedRootProbes = possibleRoots.sortedBy { it.length }
        for (probe in sortedRootProbes) {
            if (probe == targetLower) break
            if (!isStrictDerivationOf(targetLower, probe)) continue
            val inBook = activeByLower[probe]
            val inSql = if (inBook == null) LexiconSqliteEngine.lookupSync(probe) else null
            val inBuiltin = if (inBook == null && inSql == null) BuiltinEcDictProvider.find(probe) else null
            if (inBook != null) {
                val (p, m) = toShortMeaning(inBook.word, inBook.pos.ifBlank { inBook.partOfSpeech }, inBook.meaning)
                if (m.isNotBlank()) {
                    chosenRootWord = inBook.word.trim().lowercase(Locale.US)
                    chosenRootMeta = CandidateMeta(inBook.word.trim(), inBook.phonetic, p, m, true)
                    break
                }
            } else if (inSql != null && inSql.meaningZh.isNotBlank()) {
                val (p, m) = toShortMeaning(inSql.text, inSql.pos, inSql.meaningZh)
                chosenRootWord = inSql.text.trim().lowercase(Locale.US)
                chosenRootMeta = CandidateMeta(inSql.text.trim(), inSql.phoneticUs.ifBlank { inSql.phoneticUk }, p, m, false)
                break
            } else if (inBuiltin != null && inBuiltin.meaning.isNotBlank()) {
                val (p, m) = toShortMeaning(inBuiltin.word, "", inBuiltin.meaning)
                chosenRootWord = inBuiltin.word.trim().lowercase(Locale.US)
                chosenRootMeta = CandidateMeta(inBuiltin.word.trim(), inBuiltin.phonetic, p, m, false)
                break
            }
        }

        if (chosenRootMeta == null) {
            val rootPos = targetSegments.map { it.pos }.filter { it.isNotBlank() }.distinct().take(2).joinToString("/")
            val rootMean = targetSegments.firstOrNull()?.meaning?.split('；', ';')?.take(2)?.joinToString("·").orEmpty()
            chosenRootWord = targetLower
            chosenRootMeta = CandidateMeta(targetWord, "", rootPos, rootMean, targetLower in activeByLower)
        }

        val rootLower = chosenRootWord.lowercase(Locale.US)
        val rootKeyForQuery = computeRoughRootKey(rootLower)
        val prefixVariants = listOf("un", "re", "dis", "in", "im", "non", "over", "under", "pre", "sub")
            .map { "$it$rootLower" }

        val candidatePool = LinkedHashMap<String, CandidateMeta>()

        // 合并当前词书同词根候选
        val rootStemPrefix = if (rootLower.length >= 4 && (rootLower.endsWith("e") || rootLower.endsWith("y"))) {
            rootLower.dropLast(1)
        } else {
            rootLower
        }
        for ((wl, item) in activeByLower) {
            if (wl == rootLower || wl.contains(" ")) continue
            if (wl.startsWith(rootStemPrefix) || wl.contains(rootLower) || computeRoughRootKey(wl) == rootKeyForQuery) {
                val (p, m) = toShortMeaning(item.word, item.pos.ifBlank { item.partOfSpeech }, item.meaning)
                if (m.isNotBlank()) {
                    candidatePool[wl] = CandidateMeta(item.word.trim(), item.phonetic.trim(), p, m, true)
                }
            }
        }

        // 合并 SQLite 家族候选
        val sqlFamily = LexiconSqliteEngine.queryFamilyCandidates(
            baseRootKey = rootKeyForQuery,
            baseWord = rootLower,
            prefixVariants = prefixVariants,
            limit = 70
        )
        for (entry in sqlFamily) {
            val wl = entry.text.trim().lowercase(Locale.US)
            if (wl == rootLower || wl.contains(" ") || wl in candidatePool) continue
            val (p, m) = toShortMeaning(entry.text, entry.pos, entry.meaningZh)
            if (m.isNotBlank()) {
                candidatePool[wl] = CandidateMeta(
                    word = entry.text.trim(),
                    phonetic = entry.phoneticUs.ifBlank { entry.phoneticUk }.trim(),
                    pos = p,
                    meaning = m,
                    inUserWordbook = wl in activeByLower
                )
            }
        }

        // 严格词缀校验：剔除非同根误匹配（如 command 绝不收入 comment / comma）
        val rawNodes = mutableListOf<WordFamilyNode>()
        for ((wl, meta) in candidatePool) {
            val derivInfo = analyzeDerivation(wl, rootLower) ?: continue
            val (affixTag, depth) = derivInfo
            rawNodes.add(
                WordFamilyNode(
                    word = meta.word,
                    affixTag = affixTag,
                    pos = meta.pos,
                    meaning = meta.meaning,
                    phonetic = meta.phonetic,
                    depth = depth,
                    inUserWordbook = meta.inUserWordbook
                )
            )
        }

        if (rawNodes.isEmpty()) return null

        // 排序：优先当前查的词 & 词书词 & 一级派生按词长，再挂二级派生在对应父节点下方
        val depth1 = rawNodes
            .filter { it.depth == 1 }
            .sortedWith(
                compareByDescending<WordFamilyNode> { it.word.equals(targetWord, ignoreCase = true) }
                    .thenByDescending { it.inUserWordbook }
                    .thenBy { it.affixTag.endsWith("-") } // 后缀派生优先展示，前缀派生紧随
                    .thenBy { it.word.length }
                    .thenBy { it.word.lowercase(Locale.US) }
            )
        val depth2 = rawNodes
            .filter { it.depth >= 2 }
            .sortedWith(
                compareByDescending<WordFamilyNode> { it.word.equals(targetWord, ignoreCase = true) }
                    .thenByDescending { it.inUserWordbook }
                    .thenBy { it.word.length }
            )

        val ordered = mutableListOf<WordFamilyNode>()
        val usedDepth2 = HashSet<String>()
        for (n1 in depth1) {
            if (ordered.size >= 10) break
            ordered.add(n1)
            val n1Lower = n1.word.lowercase(Locale.US)
            val n1Stem = if (n1Lower.endsWith("e") || n1Lower.endsWith("y")) n1Lower.dropLast(1) else n1Lower
            val children = depth2.filter { d2 ->
                val d2l = d2.word.lowercase(Locale.US)
                d2l !in usedDepth2 && (d2l.startsWith(n1Stem) || d2l.endsWith(n1Lower))
            }.take(2)
            for (c in children) {
                if (ordered.size >= 10) break
                usedDepth2.add(c.word.lowercase(Locale.US))
                ordered.add(c)
            }
        }
        for (d2 in depth2) {
            if (ordered.size >= 10) break
            if (usedDepth2.add(d2.word.lowercase(Locale.US))) {
                ordered.add(d2)
            }
        }

        return WordFamilyTree(
            rootWord = chosenRootMeta.word,
            rootPos = chosenRootMeta.pos,
            rootMeaning = chosenRootMeta.meaning,
            nodes = ordered
        )
    }

    private fun isStrictDerivationOf(candidateLower: String, rootLower: String): Boolean {
        return analyzeDerivation(candidateLower, rootLower) != null
    }

    /**
     * 严格校验 candidate 是否为 root 的合法英语派生词，返回 (词缀胶囊标签, 层级 1/2)
     */
    private fun analyzeDerivation(candidateLower: String, rootLower: String): Pair<String, Int>? {
        if (candidateLower == rootLower || rootLower.length < 3) return null

        // 1. 纯后缀派生（含去 e、y->i、双写辅音）
        matchValidSuffix(candidateLower, rootLower)?.let { suf ->
            val depth = if (suf.length >= 6 && (suf.endsWith("ly") || suf.endsWith("ness") || suf.endsWith("ity"))) 2 else 1
            return "-$suf" to depth
        }

        // 2. 纯前缀派生 (un- + root, re- + root)
        for (pref in VALID_DERIV_PREFIXES) {
            if (candidateLower == "$pref$rootLower") {
                return "$pref-" to 1
            }
        }

        // 3. 前缀 + 词根 + 后缀（二级派生，如 un- + command + -able）
        for (pref in VALID_DERIV_PREFIXES) {
            if (candidateLower.startsWith(pref) && candidateLower.length > pref.length + rootLower.length) {
                val rest = candidateLower.removePrefix(pref)
                matchValidSuffix(rest, rootLower)?.let { suf ->
                    return "$pref/-$suf" to 2
                }
            }
        }

        // 4. 双层后缀派生（如 command + -er + -ship, approve + -al 等已在 1 中处理，此处处理两步后缀）
        for (suf1 in listOf("er", "or", "al", "ic", "ive", "able", "ible", "ent", "ant", "ful", "less", "ment", "tion", "sion", "ate", "ize", "ise", "ous")) {
            val midBases = buildMidBases(rootLower, suf1)
            for (mid in midBases) {
                if (candidateLower.length > mid.length && candidateLower.startsWith(mid.dropLast(1))) {
                    matchValidSuffix(candidateLower, mid)?.let { suf2 ->
                        return "-$suf2" to 2
                    }
                }
            }
        }

        return null
    }

    private fun buildMidBases(rootLower: String, suf: String): List<String> {
        val out = mutableListOf(rootLower + suf)
        if (rootLower.endsWith("e") && suf.first() in setOf('a', 'e', 'i', 'o', 'u')) {
            out.add(rootLower.dropLast(1) + suf)
        }
        if (rootLower.endsWith("y") && !suf.startsWith("i")) {
            out.add(rootLower.dropLast(1) + "i" + suf)
        }
        return out
    }

    private fun matchValidSuffix(wordLower: String, rootLower: String): String? {
        val stems = linkedSetOf<String>()
        stems.add(rootLower)
        if (rootLower.endsWith("e") && rootLower.length >= 4) {
            stems.add(rootLower.dropLast(1))
        }
        if (rootLower.endsWith("y") && rootLower.length >= 4) {
            stems.add(rootLower.dropLast(1) + "i")
        }
        // 双写辅音 (admit -> admitted, control -> controlled)
        if (rootLower.length >= 4 && rootLower.last() in 'b'..'z' && rootLower.last() !in setOf('e', 'i', 'o', 'u', 'w', 'x', 'y')) {
            stems.add(rootLower + rootLower.last())
        }
        // -ic -> -ical, -le -> -ly, -t -> -ce/-cy
        if (rootLower.endsWith("t") && rootLower.length >= 4) {
            stems.add(rootLower.dropLast(1))
        }

        for (stem in stems) {
            if (!wordLower.startsWith(stem) || wordLower.length <= stem.length) continue
            val remainder = wordLower.removePrefix(stem)
            if (remainder in VALID_DERIV_SUFFIXES) {
                // 避免把单字母 e 误当后缀，或把无意义截断误判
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
            val inBook = activeByLower[cw]
            val inSql = if (inBook == null) LexiconSqliteEngine.lookupSync(cw) else null
            if (inBook != null) {
                val (p, m) = toShortMeaning(inBook.word, inBook.pos.ifBlank { inBook.partOfSpeech }, inBook.meaning)
                if (m.isNotBlank()) pool[cw] = CandidateMeta(inBook.word.trim(), inBook.phonetic.trim(), p, m, true)
            } else if (inSql != null && inSql.meaningZh.isNotBlank()) {
                val (p, m) = toShortMeaning(inSql.text, inSql.pos, inSql.meaningZh)
                pool[cw] = CandidateMeta(inSql.text.trim(), inSql.phoneticUs.ifBlank { inSql.phoneticUk }.trim(), p, m, false)
            }
        }

        // 2. 当前词书形近候选
        for (item in activeWords) {
            val wl = item.word.trim().lowercase(Locale.US)
            if (wl.isEmpty() || wl.contains(" ") || wl in excludedKeys || wl in pool) continue
            if (abs(wl.length - targetLower.length) > 2) continue
            val (p, m) = toShortMeaning(item.word, item.pos.ifBlank { item.partOfSpeech }, item.meaning)
            if (m.isNotBlank()) {
                pool[wl] = CandidateMeta(item.word.trim(), item.phonetic.trim(), p, m, true)
            }
        }

        // 3. SQLite 索引形近粗筛
        val sqlCandidates = LexiconSqliteEngine.queryConfusableCandidates(targetWord, limit = 180)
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
                    inUserWordbook = wl in activeByLower
                )
            }
        }

        val maxDist = when {
            targetLower.length <= 4 -> 1
            targetLower.length <= 6 -> 2
            else -> 3
        }

        data class ScoredConfusable(
            val meta: CandidateMeta,
            val score: Double,
            val diffIndices: Set<Int>,
            val mistakeCount: Int
        )

        val scored = mutableListOf<ScoredConfusable>()
        for ((wl, meta) in pool) {
            val dist = damerauLevenshtein(targetLower, wl)
            val mistCount = confusedCounts[wl] ?: 0
            if (dist <= 0) continue
            if (mistCount == 0 && dist > maxDist) continue

            val diffIndices = computeDiffIndices(meta.word, targetWord)
            if (mistCount == 0 && diffIndices.isEmpty()) continue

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
            // 至少共享 2 个前缀或 3 个前后缀，或有真实错题/内置速记记录，防止凑无关词
            val hasCuratedTip = wl in CURATED_CONFUSABLE_TIPS
            if (mistCount == 0 && !hasCuratedTip && prefix < 2 && (prefix + suffix) < 3) continue

            val maxLen = maxOf(targetLower.length, wl.length).coerceAtLeast(1)
            val sim = 1.0 - dist.toDouble() / maxLen.toDouble()
            val score = sim * 60.0 +
                minOf(prefix, 5) * 9.0 +
                minOf(suffix, 3) * 4.0 +
                (if (mistCount > 0) 40.0 + mistCount * 5.0 else 0.0) +
                (if (hasCuratedTip) 22.0 else 0.0) +
                (if (meta.inUserWordbook) 10.0 else 0.0) -
                dist * 8.0

            scored.add(ScoredConfusable(meta, score, diffIndices, mistCount))
        }

        return scored
            .sortedByDescending { it.score }
            .take(6)
            .map { sc ->
                val wl = sc.meta.word.lowercase(Locale.US)
                val activeItem = activeByLower[wl]
                val uCode = unitCodeResolver(activeItem)
                val tip = buildConfusableTip(
                    targetWord = targetWord,
                    candWord = sc.meta.word,
                    mistakeCount = sc.mistakeCount,
                    bookTitle = if (activeItem != null) activeBookTitle else "",
                    unitCode = uCode
                )
                ConfusableWordItem(
                    word = sc.meta.word,
                    pos = sc.meta.pos,
                    meaning = sc.meta.meaning,
                    phonetic = formatSlashPhonetic(sc.meta.phonetic),
                    diffIndices = sc.diffIndices,
                    tipText = tip,
                    inUserWordbook = sc.meta.inUserWordbook,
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
}
