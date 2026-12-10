package com.k2fsa.sherpa.onnx.dictation.engine

/**
 * 工业级 TTS 前端文本韵律规范化器与多候选回退发生器
 * 核心解决三大顽疾：
 * 1. 词尾辅音上扬（如 connect 的 /t/）：末尾追加 "." 强制指示 espeak-ng 采用陈述句句末自然降调（Falling Intonation）
 * 2. 英式拼写未登录（如 baptise）：优先映射美式同义音标候选（如 baptize. / baptize）兜底重试
 * 3. 首字母大写（如 Climate）：转换为标准小写，防止触发模型标题升调
 */
object TtsTextNormalizer {

    private val UK_TO_US_MAP = mapOf(
        "baptise" to "baptize",
        "baptised" to "baptized",
        "baptising" to "baptizing",
        "analyse" to "analyze",
        "analysed" to "analyzed",
        "analysing" to "analyzing",
        "paralyse" to "paralyze",
        "organise" to "organize",
        "organised" to "organized",
        "organising" to "organizing",
        "realise" to "realize",
        "realised" to "realized",
        "realising" to "realizing",
        "recognise" to "recognize",
        "recognised" to "recognized",
        "recognising" to "recognizing",
        "criticise" to "criticize",
        "criticised" to "criticized",
        "criticising" to "criticizing",
        "emphasise" to "emphasize",
        "emphasised" to "emphasized",
        "emphasising" to "emphasizing",
        "memorise" to "memorize",
        "memorised" to "memorized",
        "memorising" to "memorizing",
        "apologise" to "apologize",
        "apologised" to "apologized",
        "apologising" to "apologizing",
        "summarise" to "summarize",
        "summarised" to "summarized",
        "summarising" to "summarizing",
        "colour" to "color",
        "favour" to "favor",
        "flavour" to "flavor",
        "honour" to "honor",
        "humour" to "humor",
        "labour" to "labor",
        "neighbour" to "neighbor",
        "behaviour" to "behavior",
        "centre" to "center",
        "theatre" to "theater",
        "metre" to "meter",
        "litre" to "liter",
        "fibre" to "fiber",
        "defence" to "defense",
        "offence" to "offense",
        "licence" to "license",
        "practise" to "practice",
        "dialogue" to "dialog",
        "catalogue" to "catalog",
        "travelled" to "traveled",
        "travelling" to "traveling",
        "cancelled" to "canceled",
        "cancelling" to "canceling",
        "instalment" to "installment",
        "instalments" to "installments",
        "fulfil" to "fulfill",
        "enrol" to "enroll",
        "skilful" to "skillful",
        "wilful" to "willful",
        "unrivalled" to "unrivaled",
        "rivalled" to "rivaled",
        "rivalling" to "rivaling",
        "marvellous" to "marvelous",
        "counsellor" to "counselor",
        "jewellery" to "jewelry",
        "programme" to "program",
        "programmes" to "programs",
        "cheque" to "check",
        "cheques" to "checks",
        "tyre" to "tire",
        "tyres" to "tires",
        "grey" to "gray",
        "plough" to "plow",
        "mould" to "mold",
        "smoulder" to "smolder",
        "draught" to "draft",
        "kerb" to "curb",
        "pyjamas" to "pajamas",
        "storey" to "story",
        "storeys" to "stories",
        "sceptical" to "skeptical"
    )

    /**
     * 将英式拼写转换为美式拼写 (支持词典匹配与后缀通用规则)
     */
    fun convertUkToUs(word: String): String? {
        val lower = word.lowercase()
        UK_TO_US_MAP[lower]?.let { return it }

        if (lower.endsWith("isation") && lower.length > 7) {
            return lower.substring(0, lower.length - 7) + "ization"
        }
        if (lower.endsWith("ised") && lower.length > 5) {
            return lower.substring(0, lower.length - 4) + "ized"
        }
        if (lower.endsWith("ising") && lower.length > 6) {
            return lower.substring(0, lower.length - 5) + "izing"
        }
        if (lower.endsWith("ise") && lower.length > 4) {
            return lower.substring(0, lower.length - 3) + "ize"
        }
        if (lower.endsWith("our") && lower.length > 4) {
            return lower.substring(0, lower.length - 3) + "or"
        }
        if (lower.endsWith("re") && lower.length > 3 && (lower.endsWith("tre") || lower.endsWith("bre") || lower.endsWith("gre") || lower.endsWith("mre"))) {
            return lower.substring(0, lower.length - 2) + "er"
        }
        return null
    }

    /**
     * 构建按优先级排列的候选合成文本列表
     * 集成 PhraseTextPreprocessor 展开词书缩写并消除短语中断句截断问题
     */
    fun buildTtsCandidates(rawWordOrPhrase: String): List<String> {
        val prepared = PhraseTextPreprocessor.prepareTextForTts(rawWordOrPhrase)
        if (prepared.isBlank()) return emptyList()

        val candidates = mutableListOf<String>()

        // 1. 如果是短语（包含空格，如 "keep a promise" 或 "do something for somebody"）
        // 严禁添加任何句号 '.'，彻底防止底层分句器将短语截断！
        if (prepared.contains(" ")) {
            // 检查短语内部是否有英式单词需要转美式
            val words = prepared.split(Regex("\\s+"))
            var hasReplacement = false
            val replacedWords = words.map { w ->
                val cleanW = w.trim('.', ',', ';', '!', '?')
                val mapped = convertUkToUs(cleanW)
                if (mapped != null) {
                    hasReplacement = true
                    mapped
                } else {
                    w
                }
            }
            if (hasReplacement) {
                val usPhrase = replacedWords.joinToString(" ")
                candidates.add(usPhrase)
            }
            candidates.add(prepared)
            if (prepared.contains("somebodys")) {
                candidates.add(prepared.replace("somebodys", "somebody"))
            }
            return candidates.distinct()
        }

        // 2. 如果是单单词（如 "baptise" 或 "some" 或 "connect"）
        val lowerBase = prepared.lowercase()

        // 检查是否存在英式到美式的同音拼写转换 (如 baptise -> baptize, instalments -> installments)
        val usWord = convertUkToUs(lowerBase)
        if (usWord != null) {
            candidates.add("$usWord.")
            candidates.add(usWord)
        }

        // 末尾追加 "." 让 Kokoro 模型输出完整陈述句降调尾音（C++ 前端会自动剥离句号后查词典，再追加句号 token）
        candidates.add("$lowerBase.")
        candidates.add(lowerBase)

        return candidates.distinct()
    }
}
