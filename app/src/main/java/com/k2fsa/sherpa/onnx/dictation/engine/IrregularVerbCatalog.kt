package com.k2fsa.sherpa.onnx.dictation.engine

import java.util.Locale

data class IrregularVerbInfo(
    val base: String,
    val past: String,
    val pastParticiple: String,
    val reverseNote: String = ""
) {
    /** 朗读用主形式（遇 "was / were" 或 "burnt / burned" 取首个自然发音词） */
    val speakablePast: String
        get() = past.substringBefore('/').substringBefore('(').trim()

    val speakablePastParticiple: String
        get() = pastParticiple.substringBefore('/').substringBefore('(').trim()
}

/**
 * 纯离线不规则动词三态速查表（O(1) 查表 · 支持常见动词前缀拆根回退 · 支持变体反向追溯原形）
 */
object IrregularVerbCatalog {

    private val VERB_PREFIXES = listOf(
        "mis", "out", "over", "under", "fore", "with", "re", "un", "be"
    )

    private val IRREGULAR_MAP: Map<String, Pair<String, String>> = linkedMapOf(
        "abide" to ("abode / abided" to "abode / abided"),
        "arise" to ("arose" to "arisen"),
        "awake" to ("awoke" to "awoken"),
        "be" to ("was / were" to "been"),
        "bear" to ("bore" to "borne / born"),
        "beat" to ("beat" to "beaten"),
        "become" to ("became" to "become"),
        "befall" to ("befell" to "befallen"),
        "beget" to ("begot" to "begotten"),
        "begin" to ("began" to "begun"),
        "behold" to ("beheld" to "beheld"),
        "bend" to ("bent" to "bent"),
        "bereave" to ("bereft / bereaved" to "bereft / bereaved"),
        "beseech" to ("besought" to "besought"),
        "beset" to ("beset" to "beset"),
        "bet" to ("bet" to "bet"),
        "bid" to ("bid / bade" to "bid / bidden"),
        "bind" to ("bound" to "bound"),
        "bite" to ("bit" to "bitten"),
        "bleed" to ("bled" to "bled"),
        "blow" to ("blew" to "blown"),
        "break" to ("broke" to "broken"),
        "breed" to ("bred" to "bred"),
        "bring" to ("brought" to "brought"),
        "broadcast" to ("broadcast" to "broadcast"),
        "build" to ("built" to "built"),
        "burn" to ("burnt / burned" to "burnt / burned"),
        "burst" to ("burst" to "burst"),
        "bust" to ("bust / busted" to "bust / busted"),
        "buy" to ("bought" to "bought"),
        "cast" to ("cast" to "cast"),
        "catch" to ("caught" to "caught"),
        "chide" to ("chid / chided" to "chidden / chided"),
        "choose" to ("chose" to "chosen"),
        "cleave" to ("clove / cleft" to "cloven / cleft"),
        "cling" to ("clung" to "clung"),
        "clothe" to ("clad / clothed" to "clad / clothed"),
        "come" to ("came" to "come"),
        "cost" to ("cost" to "cost"),
        "creep" to ("crept" to "crept"),
        "cut" to ("cut" to "cut"),
        "deal" to ("dealt" to "dealt"),
        "dig" to ("dug" to "dug"),
        "dive" to ("dived / dove" to "dived"),
        "do" to ("did" to "done"),
        "draw" to ("drew" to "drawn"),
        "dream" to ("dreamt / dreamed" to "dreamt / dreamed"),
        "drink" to ("drank" to "drunk"),
        "drive" to ("drove" to "driven"),
        "dwell" to ("dwelt / dwelled" to "dwelt / dwelled"),
        "eat" to ("ate" to "eaten"),
        "fall" to ("fell" to "fallen"),
        "feed" to ("fed" to "fed"),
        "feel" to ("felt" to "felt"),
        "fight" to ("fought" to "fought"),
        "find" to ("found" to "found"),
        "flee" to ("fled" to "fled"),
        "fling" to ("flung" to "flung"),
        "fly" to ("flew" to "flown"),
        "forbear" to ("forbore" to "forborne"),
        "forbid" to ("forbade" to "forbidden"),
        "forecast" to ("forecast" to "forecast"),
        "foresee" to ("foresaw" to "foreseen"),
        "foretell" to ("foretold" to "foretold"),
        "forget" to ("forgot" to "forgotten"),
        "forgive" to ("forgave" to "forgiven"),
        "forsake" to ("forsook" to "forsaken"),
        "freeze" to ("froze" to "frozen"),
        "get" to ("got" to "got / gotten"),
        "gild" to ("gilt / gilded" to "gilt / gilded"),
        "give" to ("gave" to "given"),
        "go" to ("went" to "gone"),
        "grind" to ("ground" to "ground"),
        "grow" to ("grew" to "grown"),
        "hang" to ("hung / hanged" to "hung / hanged"),
        "have" to ("had" to "had"),
        "hear" to ("heard" to "heard"),
        "heave" to ("heaved / hove" to "heaved / hove"),
        "hew" to ("hewed" to "hewn / hewed"),
        "hide" to ("hid" to "hidden"),
        "hit" to ("hit" to "hit"),
        "hold" to ("held" to "held"),
        "hurt" to ("hurt" to "hurt"),
        "inlay" to ("inlaid" to "inlaid"),
        "input" to ("input" to "input"),
        "keep" to ("kept" to "kept"),
        "kneel" to ("knelt / kneeled" to "knelt / kneeled"),
        "knit" to ("knit / knitted" to "knit / knitted"),
        "know" to ("knew" to "known"),
        "lay" to ("laid" to "laid"),
        "lead" to ("led" to "led"),
        "lean" to ("leant / leaned" to "leant / leaned"),
        "leap" to ("leapt / leaped" to "leapt / leaped"),
        "learn" to ("learnt / learned" to "learnt / learned"),
        "leave" to ("left" to "left"),
        "lend" to ("lent" to "lent"),
        "let" to ("let" to "let"),
        "lie" to ("lay" to "lain"),
        "light" to ("lit / lighted" to "lit / lighted"),
        "lose" to ("lost" to "lost"),
        "make" to ("made" to "made"),
        "mean" to ("meant" to "meant"),
        "meet" to ("met" to "met"),
        "melt" to ("melted" to "melted / molten"),
        "mislead" to ("misled" to "misled"),
        "mistake" to ("mistook" to "mistaken"),
        "misunderstand" to ("misunderstood" to "misunderstood"),
        "mow" to ("mowed" to "mown / mowed"),
        "offset" to ("offset" to "offset"),
        "outdo" to ("outdid" to "outdone"),
        "outgrow" to ("outgrew" to "outgrown"),
        "outrun" to ("outran" to "outrun"),
        "outsell" to ("outsold" to "outsold"),
        "outshine" to ("outshone" to "outshone"),
        "overcome" to ("overcame" to "overcome"),
        "overdo" to ("overdid" to "overdone"),
        "overeat" to ("overate" to "overeaten"),
        "overhear" to ("overheard" to "overheard"),
        "overlay" to ("overlaid" to "overlaid"),
        "override" to ("overrode" to "overridden"),
        "overrun" to ("overran" to "overrun"),
        "oversee" to ("oversaw" to "overseen"),
        "oversleep" to ("overslept" to "overslept"),
        "overtake" to ("overtook" to "overtaken"),
        "overthrow" to ("overthrew" to "overthrown"),
        "partake" to ("partook" to "partaken"),
        "pay" to ("paid" to "paid"),
        "plead" to ("pleaded / pled" to "pleaded / pled"),
        "preset" to ("preset" to "preset"),
        "proofread" to ("proofread" to "proofread"),
        "prove" to ("proved" to "proven / proved"),
        "put" to ("put" to "put"),
        "quit" to ("quit" to "quit"),
        "read" to ("read" to "read"),
        "rebuild" to ("rebuilt" to "rebuilt"),
        "redo" to ("redid" to "redone"),
        "remake" to ("remade" to "remade"),
        "rend" to ("rent" to "rent"),
        "repay" to ("repaid" to "repaid"),
        "reread" to ("reread" to "reread"),
        "reset" to ("reset" to "reset"),
        "retake" to ("retook" to "retaken"),
        "retell" to ("retold" to "retold"),
        "rewrite" to ("rewrote" to "rewritten"),
        "rid" to ("rid" to "rid"),
        "ride" to ("rode" to "ridden"),
        "ring" to ("rang" to "rung"),
        "rise" to ("rose" to "risen"),
        "run" to ("ran" to "run"),
        "saw" to ("sawed" to "sawn / sawed"),
        "say" to ("said" to "said"),
        "see" to ("saw" to "seen"),
        "seek" to ("sought" to "sought"),
        "sell" to ("sold" to "sold"),
        "send" to ("sent" to "sent"),
        "set" to ("set" to "set"),
        "sew" to ("sewed" to "sewn / sewed"),
        "shake" to ("shook" to "shaken"),
        "shear" to ("sheared" to "shorn / sheared"),
        "shed" to ("shed" to "shed"),
        "shine" to ("shone / shined" to "shone / shined"),
        "shoe" to ("shod" to "shod"),
        "shoot" to ("shot" to "shot"),
        "show" to ("showed" to "shown / showed"),
        "shrink" to ("shrank / shrunk" to "shrunk / shrunken"),
        "shut" to ("shut" to "shut"),
        "sing" to ("sang" to "sung"),
        "sink" to ("sank" to "sunk"),
        "sit" to ("sat" to "sat"),
        "slay" to ("slew" to "slain"),
        "sleep" to ("slept" to "slept"),
        "slide" to ("slid" to "slid"),
        "sling" to ("slung" to "slung"),
        "slink" to ("slunk" to "slunk"),
        "slit" to ("slit" to "slit"),
        "smell" to ("smelt / smelled" to "smelt / smelled"),
        "smite" to ("smote" to "smitten"),
        "sow" to ("sowed" to "sown / sowed"),
        "speak" to ("spoke" to "spoken"),
        "speed" to ("sped / speeded" to "sped / speeded"),
        "spell" to ("spelt / spelled" to "spelt / spelled"),
        "spend" to ("spent" to "spent"),
        "spill" to ("spilt / spilled" to "spilt / spilled"),
        "spin" to ("spun" to "spun"),
        "spit" to ("spat / spit" to "spat / spit"),
        "split" to ("split" to "split"),
        "spoil" to ("spoilt / spoiled" to "spoilt / spoiled"),
        "spread" to ("spread" to "spread"),
        "spring" to ("sprang" to "sprung"),
        "stand" to ("stood" to "stood"),
        "steal" to ("stole" to "stolen"),
        "stick" to ("stuck" to "stuck"),
        "sting" to ("stung" to "stung"),
        "stink" to ("stank / stunk" to "stunk"),
        "stride" to ("strode" to "stridden"),
        "strike" to ("struck" to "struck / stricken"),
        "string" to ("strung" to "strung"),
        "strive" to ("strove / strived" to "striven / strived"),
        "swear" to ("swore" to "sworn"),
        "sweep" to ("swept" to "swept"),
        "swell" to ("swelled" to "swollen / swelled"),
        "swim" to ("swam" to "swum"),
        "swing" to ("swung" to "swung"),
        "take" to ("took" to "taken"),
        "teach" to ("taught" to "taught"),
        "tear" to ("tore" to "torn"),
        "telecast" to ("telecast" to "telecast"),
        "tell" to ("told" to "told"),
        "think" to ("thought" to "thought"),
        "thrive" to ("throve / thrived" to "thriven / thrived"),
        "throw" to ("threw" to "thrown"),
        "thrust" to ("thrust" to "thrust"),
        "tread" to ("trod" to "trodden / trod"),
        "typecast" to ("typecast" to "typecast"),
        "undergo" to ("underwent" to "undergone"),
        "underlie" to ("underlay" to "underlain"),
        "understand" to ("understood" to "understood"),
        "undertake" to ("undertook" to "undertaken"),
        "undo" to ("undid" to "undone"),
        "unfold" to ("unfolded" to "unfolded"),
        "unwind" to ("unwound" to "unwound"),
        "uphold" to ("upheld" to "upheld"),
        "upset" to ("upset" to "upset"),
        "wake" to ("woke / waked" to "woken / waked"),
        "wear" to ("wore" to "worn"),
        "weave" to ("wove / weaved" to "woven / weaved"),
        "wed" to ("wed / wedded" to "wed / wedded"),
        "weep" to ("wept" to "wept"),
        "wet" to ("wet / wetted" to "wet / wetted"),
        "win" to ("won" to "won"),
        "wind" to ("wound" to "wound"),
        "withdraw" to ("withdrew" to "withdrawn"),
        "withhold" to ("withheld" to "withheld"),
        "withstand" to ("withstood" to "withstood"),
        "wring" to ("wrung" to "wrung"),
        "write" to ("wrote" to "written")
    ).filterKeys { it != "unfold" }

    private fun prefixForms(prefix: String, forms: String): String {
        return forms.split('/').joinToString(" / ") { part ->
            val clean = part.trim()
            if (clean.isEmpty()) "" else prefix + clean
        }
    }

    /**
     * 反向索引：past / pastParticiple -> (base, label)
     * 排除与原形相同的词形（如 cut / set / hit），并优先保留常见高频原形映射。
     */
    private val REVERSE_MAP: Map<String, IrregularVerbInfo> by lazy {
        val map = LinkedHashMap<String, IrregularVerbInfo>()
        fun splitForms(raw: String): List<String> =
            raw.split('/').map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }

        for ((base, pair) in IRREGULAR_MAP) {
            val (pastRaw, ppRaw) = pair
            val pastForms = splitForms(pastRaw)
            val ppForms = splitForms(ppRaw)
            val allForms = (pastForms + ppForms).toSet()
            for (form in allForms) {
                if (form == base || IRREGULAR_MAP.containsKey(form)) continue
                if (map.containsKey(form)) continue
                val inPast = form in pastForms
                val inPp = form in ppForms
                val roleLabel = when {
                    inPast && inPp -> "过去式 / 分词"
                    inPast -> "过去式"
                    else -> "过去分词"
                }
                map[form] = IrregularVerbInfo(
                    base = base,
                    past = pastRaw,
                    pastParticiple = ppRaw,
                    reverseNote = "← $base $roleLabel"
                )
            }
        }
        map
    }

    fun lookup(word: String): IrregularVerbInfo? {
        val clean = word.trim().lowercase(Locale.US)
        if (clean.isEmpty() || clean.contains(' ')) return null

        // 1. 直接命中原形表
        IRREGULAR_MAP[clean]?.let { (past, pp) ->
            return IrregularVerbInfo(base = clean, past = past, pastParticiple = pp)
        }

        // 2. 剥离常见动词前缀回退匹配（如 rewrite -> re + write）
        for (prefix in VERB_PREFIXES) {
            if (clean.startsWith(prefix) && clean.length > prefix.length + 2) {
                val stem = clean.removePrefix(prefix)
                IRREGULAR_MAP[stem]?.let { (past, pp) ->
                    return IrregularVerbInfo(
                        base = clean,
                        past = prefixForms(prefix, past),
                        pastParticiple = prefixForms(prefix, pp)
                    )
                }
            }
        }

        // 3. 反向追溯变体（如 fell -> ← fall 过去式）
        REVERSE_MAP[clean]?.let { return it }

        // 4. 忽略如 "fell" 恰巧也是主表?（此处无；对于被主表收录的同形异义词如 lay/found/saw/wind 不误伤）
        return null
    }
}
