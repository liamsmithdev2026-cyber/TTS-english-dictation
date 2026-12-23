package com.k2fsa.sherpa.onnx.dictation.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordFamilyAndConfusableEngineTest {

    @Test
    fun mergeAiFamilyEdges_sameBatchTimestamp_graftsMissingGrandchildDeceptiveness() {
        val sameTs = 1700000000000L
        val deceiveRec = AiWordRelationRecord(
            wordLower = "deceive",
            familyEdges = listOf(
                AiFamilyEdge("deceit", "deceive", "-t", "n.", "欺骗，诡计"),
                AiFamilyEdge("deceitful", "deceit", "+ful", "adj.", "欺骗性的"),
                AiFamilyEdge("deception", "deceive", "-ption", "n.", "欺骗，骗局"),
                AiFamilyEdge("deceptive", "deceive", "-ptive", "adj.", "欺骗性的，误导的"),
                AiFamilyEdge("deceptively", "deceptive", "+ly", "adv.", "极具欺骗性地"),
                AiFamilyEdge("deceiver", "deceive", "+r", "n.", "欺骗者，骗子")
            ),
            updatedAt = sameTs
        )
        val deceptiveRec = AiWordRelationRecord(
            wordLower = "deceptive",
            parentWord = "deceive",
            familyEdges = listOf(
                AiFamilyEdge("deceptively", "deceptive", "+ly", "adv.", "令人误解地，欺骗性地"),
                AiFamilyEdge("deceptiveness", "deceptive", "+ness", "n.", "欺骗性")
            ),
            updatedAt = sameTs
        )

        val db = mapOf("deceive" to deceiveRec, "deceptive" to deceptiveRec)
        val merged = WordFamilyAndConfusableEngine.mergeAiFamilyEdges(
            centerLower = "deceive",
            aiRecord = deceiveRec,
            fetchRecordsByWord = { keys -> keys.mapNotNull { k -> db[k]?.let { k to it } }.toMap() },
            fetchRecordsByParent = { parents -> db.values.filter { it.parentWord in parents } }
        )

        val underDeceptive = merged["deceptive"].orEmpty().map { it.word }
        assertEquals(listOf("deceptively", "deceptiveness"), underDeceptive)
    }

    @Test
    fun mergeAiFamilyEdges_olderChildStillAddsMissingGrandchild_newerChildAlsoUpdatesExisting() {
        val deceiveRec = AiWordRelationRecord(
            wordLower = "deceive",
            familyEdges = listOf(
                AiFamilyEdge("deceptive", "deceive", "-ptive", "adj.", "欺骗性的"),
                AiFamilyEdge("deceptively", "deceptive", "+ly", "adv.", "父记录旧释义")
            ),
            updatedAt = 2000L
        )
        val olderDeceptiveRec = AiWordRelationRecord(
            wordLower = "deceptive",
            parentWord = "deceive",
            familyEdges = listOf(
                AiFamilyEdge("deceptively", "deceptive", "+ly", "adv.", "子记录更早释义"),
                AiFamilyEdge("deceptiveness", "deceptive", "+ness", "n.", "欺骗性")
            ),
            updatedAt = 1000L
        )
        val mergedWithOlder = WordFamilyAndConfusableEngine.mergeAiFamilyEdges(
            centerLower = "deceive",
            aiRecord = deceiveRec,
            fetchRecordsByWord = { keys -> keys.filter { it == "deceptive" }.associateWith { olderDeceptiveRec } }
        )
        val kidsOlder = mergedWithOlder["deceptive"].orEmpty()
        assertEquals(listOf("deceptively", "deceptiveness"), kidsOlder.map { it.word })
        assertEquals("父记录旧释义", kidsOlder.first { it.word == "deceptively" }.meaning)

        val newerDeceptiveRec = olderDeceptiveRec.copy(
            familyEdges = listOf(
                AiFamilyEdge("deceptively", "deceptive", "+ly", "adv.", "子记录最新精校释义"),
                AiFamilyEdge("deceptiveness", "deceptive", "+ness", "n.", "欺骗性")
            ),
            updatedAt = 3000L
        )
        val mergedWithNewer = WordFamilyAndConfusableEngine.mergeAiFamilyEdges(
            centerLower = "deceive",
            aiRecord = deceiveRec,
            fetchRecordsByWord = { keys -> keys.filter { it == "deceptive" }.associateWith { newerDeceptiveRec } }
        )
        val kidsNewer = mergedWithNewer["deceptive"].orEmpty()
        assertEquals(listOf("deceptively", "deceptiveness"), kidsNewer.map { it.word })
        assertEquals("子记录最新精校释义", kidsNewer.first { it.word == "deceptively" }.meaning)
    }

    @Test
    fun mergeAiFamilyEdges_reverseParentDiscovery_attachesMissingChildAndItsSubtree() {
        val deceiveRec = AiWordRelationRecord(
            wordLower = "deceive",
            familyEdges = listOf(
                AiFamilyEdge("deception", "deceive", "-ption", "n.", "欺骗")
            ),
            updatedAt = 1000L
        )
        val deceptiveRec = AiWordRelationRecord(
            wordLower = "deceptive",
            parentWord = "deceive",
            familyEdges = listOf(
                AiFamilyEdge("deceptively", "deceptive", "+ly", "adv.", "欺骗性地"),
                AiFamilyEdge("deceptiveness", "deceptive", "+ness", "n.", "欺骗性")
            ),
            updatedAt = 1000L
        )
        val db = mapOf("deceive" to deceiveRec, "deceptive" to deceptiveRec)
        val merged = WordFamilyAndConfusableEngine.mergeAiFamilyEdges(
            centerLower = "deceive",
            aiRecord = deceiveRec,
            fetchRecordsByWord = { keys -> keys.mapNotNull { k -> db[k]?.let { k to it } }.toMap() },
            fetchRecordsByParent = { parents -> db.values.filter { it.parentWord in parents } },
            resolveNodeMeta = { "adj." to "欺骗性的" }
        )

        assertTrue(merged["deceive"].orEmpty().any { it.word == "deceptive" })
        assertEquals(listOf("deceptively", "deceptiveness"), merged["deceptive"].orEmpty().map { it.word })
    }

    @Test
    fun rankSpellingConfusables_tendIncludesTenderTentTenseTrendAndExcludesInflections() {
        val candidates = listOf(
            WordFamilyAndConfusableEngine.ConfusableCandidateInput("tender", "adj.", "温柔的，嫩的；v. 提出", isCommonLexicon = true),
            WordFamilyAndConfusableEngine.ConfusableCandidateInput("tent", "n.", "帐篷", isCommonLexicon = true),
            WordFamilyAndConfusableEngine.ConfusableCandidateInput("tense", "adj.", "紧张的；n. 时态", isCommonLexicon = true),
            WordFamilyAndConfusableEngine.ConfusableCandidateInput("trend", "n.", "趋势，潮流", isCommonLexicon = true),
            WordFamilyAndConfusableEngine.ConfusableCandidateInput("tends", "v.", "趋向（三单）", isCommonLexicon = true),
            WordFamilyAndConfusableEngine.ConfusableCandidateInput("tended", "v.", "趋向（过去式）", isCommonLexicon = true),
            WordFamilyAndConfusableEngine.ConfusableCandidateInput("tending", "v.", "趋向（分词）", isCommonLexicon = true),
            WordFamilyAndConfusableEngine.ConfusableCandidateInput("bend", "v.", "弯曲", isCommonLexicon = true),
            WordFamilyAndConfusableEngine.ConfusableCandidateInput("mend", "v.", "修补", isCommonLexicon = true),
            WordFamilyAndConfusableEngine.ConfusableCandidateInput("fend", "v.", "抵挡", isCommonLexicon = false),
            WordFamilyAndConfusableEngine.ConfusableCandidateInput("rend", "v.", "撕裂", isCommonLexicon = false),
            WordFamilyAndConfusableEngine.ConfusableCandidateInput("team", "n.", "团队", isCommonLexicon = true)
        )

        val ranked = WordFamilyAndConfusableEngine.rankSpellingConfusables(
            targetWord = "tend",
            candidates = candidates,
            limit = 8
        )
        val words = ranked.map { it.input.word }

        assertTrue("Expected tender in $words", "tender" in words)
        assertTrue("Expected tent in $words", "tent" in words)
        assertTrue("Expected tense in $words", "tense" in words)
        assertTrue("Expected trend in $words", "trend" in words)
        assertFalse("Inflection tends should be excluded", "tends" in words)
        assertFalse("Inflection tended should be excluded", "tended" in words)
        assertFalse("Inflection tending should be excluded", "tending" in words)
        assertFalse("Unrelated dist=2 prefix=2 word team should be excluded", "team" in words)
    }

    @Test
    fun tokenizePhraseForPeek_extractsLookupableWordsAndSkipsPlaceholders() {
        val tokens = WordFamilyAndConfusableEngine.tokenizePhraseForPeek("as never before")
        assertEquals(3, tokens.size)
        assertEquals(listOf("as", "never", "before"), tokens.map { it.lookupWord })
        assertTrue(tokens.all { it.isLookupable })

        val withPlaceholder = WordFamilyAndConfusableEngine.tokenizePhraseForPeek("make up one's mind, sb.")
        assertEquals(listOf("make", "up", "one", "mind", ""), withPlaceholder.map { it.lookupWord })
        assertEquals(listOf(true, true, true, true, false), withPlaceholder.map { it.isLookupable })
    }

    @Test
    fun curatedPhraseSynonyms_coversAsNeverBeforeAndHighFrequencyPhrases() {
        val syns = WordFamilyAndConfusableEngine.getCuratedPhraseSynonymsFor("as never before")
        assertTrue("like never before" in syns)
        assertTrue("unprecedentedly" in syns)

        val accountSyns = WordFamilyAndConfusableEngine.getCuratedPhraseSynonymsFor("take into account")
        assertTrue("consider" in accountSyns)
        assertTrue("take into consideration" in accountSyns)
    }

    @Test
    fun formatSlashPhonetic_rejectsDirtyPosTagsAndPreservesRealIpa() {
        assertEquals("", WordFamilyAndConfusableEngine.formatSlashPhonetic("v./n."))
        assertEquals("", WordFamilyAndConfusableEngine.formatSlashPhonetic("/v./n./"))
        assertEquals("", WordFamilyAndConfusableEngine.formatSlashPhonetic("adj."))
        assertEquals("/əˈsəʊsieɪtɪd/", WordFamilyAndConfusableEngine.formatSlashPhonetic("əˈsəʊsieɪtɪd"))
        assertEquals("[di'si:v]", WordFamilyAndConfusableEngine.formatSlashPhonetic("[di'si:v]"))
    }

    @Test
    fun inferAffixForKnownFamilyPair_handlesStemAlternationsLikeIntendToIntentionAndIntent() {
        assertEquals("-tion", WordFamilyAndConfusableEngine.inferAffixForKnownFamilyPair("intention", "intend", depth = 1))
        assertEquals("+tion", WordFamilyAndConfusableEngine.inferAffixForKnownFamilyPair("intention", "intend", depth = 2))
        assertEquals("-t", WordFamilyAndConfusableEngine.inferAffixForKnownFamilyPair("intent", "intend", depth = 1))
        assertEquals("+t", WordFamilyAndConfusableEngine.inferAffixForKnownFamilyPair("intent", "intend", depth = 2))
        assertEquals("+sion", WordFamilyAndConfusableEngine.inferAffixForKnownFamilyPair("extension", "extend", depth = 2))
        assertEquals("+sive", WordFamilyAndConfusableEngine.inferAffixForKnownFamilyPair("extensive", "extend", depth = 2))
        assertEquals("-sion", WordFamilyAndConfusableEngine.inferAffixForKnownFamilyPair("decision", "decide", depth = 1))
        assertEquals("-ption", WordFamilyAndConfusableEngine.inferAffixForKnownFamilyPair("deception", "deceive", depth = 1))
        assertEquals("at-", WordFamilyAndConfusableEngine.inferAffixForKnownFamilyPair("attend", "tend", depth = 1))
    }

    @Test
    fun cleanFamilyNodeMeaning_stripsMedicalAndDomainTailClutter() {
        assertEquals(
            "意图, 目的, 含义",
            WordFamilyAndConfusableEngine.cleanFamilyNodeMeaning("意图, 目的, 含义 / [医] 愈合")
        )
        assertEquals(
            "延伸，扩大",
            WordFamilyAndConfusableEngine.cleanFamilyNodeMeaning("延伸，扩大")
        )
    }

    @Test
    fun mergeAiFamilyEdges_reverseParentDiscovery_fillsIntendChildrenAffixTags() {
        val tendRec = AiWordRelationRecord(
            wordLower = "tend",
            familyEdges = listOf(
                AiFamilyEdge("intend", "tend", "in-", "v.", "打算，意图")
            ),
            updatedAt = 1000L
        )
        val intentionRec = AiWordRelationRecord(
            wordLower = "intention",
            parentWord = "intend",
            familyEdges = emptyList(),
            updatedAt = 1000L
        )
        val intentRec = AiWordRelationRecord(
            wordLower = "intent",
            parentWord = "intend",
            familyEdges = emptyList(),
            updatedAt = 1000L
        )
        val db = mapOf("tend" to tendRec, "intention" to intentionRec, "intent" to intentRec)
        val merged = WordFamilyAndConfusableEngine.mergeAiFamilyEdges(
            centerLower = "tend",
            aiRecord = tendRec,
            fetchRecordsByWord = { keys -> keys.mapNotNull { k -> db[k]?.let { k to it } }.toMap() },
            fetchRecordsByParent = { parents -> db.values.filter { it.parentWord in parents } },
            resolveNodeMeta = { "n." to "意图" }
        )

        val underIntend = merged["intend"].orEmpty().associateBy { it.word }
        assertEquals("+tion", underIntend["intention"]?.affix)
        assertEquals("+t", underIntend["intent"]?.affix)
    }
}
