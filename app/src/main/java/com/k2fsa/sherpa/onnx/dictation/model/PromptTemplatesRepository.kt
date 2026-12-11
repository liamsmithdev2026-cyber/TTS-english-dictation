package com.k2fsa.sherpa.onnx.dictation.model

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 样例规范（固定只读）与 AI Agent 提示词模板（支持自定义编辑持久化）仓库
 */
object PromptTemplatesRepository {
    private const val PREFS_NAME = "prompt_template_prefs"
    private const val KEY_WORDBOOK_AGENT_PROMPT = "key_wordbook_agent_prompt"
    private const val KEY_WORD_GRADING_PROMPT = "key_word_grading_prompt"
    private const val KEY_PHRASE_GRADING_PROMPT = "key_phrase_grading_prompt"

    // =========================================================================
    // 1. 固定标准格式规则与范例（只读锁定，用户不可编辑，仅支持复制范例）
    // =========================================================================

    const val IMPORT_FORMAT_RULES_DESC =
        "新版 TXT / 剪贴板词书导入规则（固定标准）：\n" +
        "• 章节标题：以 # 开头（如 # 第一单元 核心词汇：背景与编纂）\n" +
        "• 单词标准两栏：单词|词性 释义（支持多词性自动分段，如 n. 意思1；v. 意思2）\n" +
        "• 单词三栏分列：单词|n./v.|意思1；意思2（显式标注全部词性）\n" +
        "• 英文短语搭配：短语|中文意思（含空格自动归为 phr. 短语库）\n" +
        "• 缺省补全：未写词性或仅写英文时，导入自动从离线词库反查补全词性与音标"

    const val IMPORT_FORMAT_EXAMPLE = """# 第一单元 核心词汇：背景与编纂
concern|n. 担忧，忧虑；关注的事物；v. 使担忧，涉及
compile|v. 编纂，汇编（词典、资料）；编译
appropriate|adj. 恰当的，合适的；v. 拨款，挪用
academic|adj. 学术的；n. 大学学者，院士
state|n./v.|状况，状态；正式声明

# 第二单元 核心短语与固定搭配
concern about|对……的担忧，关切
be concerned with|与……有关，专注于……
make order out of chaos|化混乱为秩序，拨乱反正
a piece of cake|易如反掌的事"""

    const val GRADING_FORMAT_RULES_DESC =
        "全新管道批改规则（用 / 分三段，每段用 | 分割）：\n" +
        "• 单词：标准词|对或错|错写词|推荐加粗/标准词性|对或错|错误词性/标准意思|对或错|写错意思\n" +
        "• 短语：标准短语|标准意思|对或错|用户写错的意思\n" +
        "（注：“对或错”直接填写 对 或 错；写对的项后续留空即可，100% 兼容旧格式）"

    const val GRADING_FORMAT_EXAMPLE = """# 1. 单个单词（用 / 分三段，每段用 | 分割：单词/词性/意思）
# 格式：标准单词|对或错|用户拼错的词|推荐加粗/标准词性|对或错|用户错误词性/标准意思|对或错|用户写错的意思
pervade|错|Prevade|re/v.|错|n./弥漫，渗透，遍及|错|错误样例
terrain|错|terrian|ia/n.|对|/地形|对|
bear|对||/v.|对|/忍受|错|出生
climate|对||/n.|对|/气候|对|

# 2. 英文短语（格式：标准短语|标准意思|对或错|用户写错的意思）
take for granted|理所当然|错|认为是对的
in terms of|依据，就…而言|对|
a piece of cake|小菜一碟|对|"""

    // =========================================================================
    // 2. 默认 AI Agent 提示词模板（用户可自由编辑并持久化保存）
    // =========================================================================

    const val DEFAULT_WORDBOOK_AGENT_PROMPT = """你是一位专业英语教研与词书整理助手。请将我接下来发给你的英文学习资料（文章、讲义、笔记或词汇表）整理成可直接导入听写 App 的标准纯文本代码块。

请严格遵守以下固定格式规则（不要输出多余解释或寒暄，直接输出纯文本代码块）：
1. 用 `# 单元名称` 划分章节（例如：`# 第一单元 核心词汇`、`# 第二单元 核心短语`）。
2. 每行一个词条，严格使用 `|` 分隔英文与中文释义，不要添加序号、音标或 Markdown 表格线。
3. 单个单词必须标注清晰词性（如 `n.`、`v.`、`vt.`、`vi.`、`adj.`、`adv.`、`prep.` 等）。
4. 若一个单词有多个词性，请按词性分段并在各词性前标注缩写，用中文分号 `；` 分隔，例如：
   concern|n. 担忧，忧虑；关注的事物；v. 使担忧，涉及
   appropriate|adj. 恰当的，合适的；v. 拨款，挪用
5. 英文短语/固定搭配单独归类或直接写成 `短语|中文释义`，例如：
   be concerned with|与……有关，专注于……

【输出示例】
# 第一单元 核心词汇
concern|n. 担忧，忧虑；关注的事物；v. 使担忧，涉及
compile|v. 编纂，汇编（词典、资料）；编译

# 第二单元 核心短语
concern about|对……的担忧，关切

下面是我的原始书本资料：
【请在此处粘贴你的书本/文章/词汇资料】"""

    const val DEFAULT_WORD_GRADING_PROMPT = """我刚刚完成了英语听写（【📘 单词模式】），本轮听写的标准词单如下：
[{{WORD_LIST}}]

请识别我的手写听写照片并严格批改，直接输出以下固定管道格式的纯文本代码块（不要多余寒暄）：

【格式规则】
用 / 分三段，每段用 | 分割：单词段/词性段/意思段
标准单词|对或错|用户拼错的词|推荐加粗/标准词性|对或错|用户错误词性/标准意思|对或错|用户写错的意思
（注：写对的项在“对”后面直接留空；若一个单词有多个词性或多种意思，请用 `/` 连接词性如 `n./v.`、用 `；` 连接多种意思如 `n. 熊；v. 忍受`；拼错时请指出手写拼错词和推荐加粗标红的局部字母；漏写或写错如实填写）

【输出范例】
pervade|错|Prevade|re/v.|错|n./弥漫，渗透，遍及|错|错误样例
terrain|错|terrian|ia/n.|对|/地形|对|
bear|对||/n./v.|对|/n. 熊；v. 忍受|错|出生
climate|对||/n.|对|/气候；风气|对|"""

    const val DEFAULT_PHRASE_GRADING_PROMPT = """我刚刚完成了英语听写（本次为【📗 短语模式】），本轮听写的短语词单如下：
[{{WORD_LIST}}]

【重要说明】：本次听写为【短语模式】，用户在纸上只手写了【中文意思】。请对照我给出的短语及标准中文释义，重点判断用户的中文意思是否贴切、核心含义是否正确。绝不要因为用户没有写英文短语拼写而误判全错！

请识别我的手写听写照片并严格批改，直接输出以下固定格式的纯文本代码块（不要多余寒暄）：

【短语格式规则】
标准短语|标准意思|对或错|用户写错的意思

【输出范例】
take for granted|理所当然|错|认为是对的
in terms of|依据，就…而言|对|
a piece of cake|小菜一碟|对|"""

    private var prefs: SharedPreferences? = null

    private val _wordbookAgentPrompt = MutableStateFlow(DEFAULT_WORDBOOK_AGENT_PROMPT)
    val wordbookAgentPrompt: StateFlow<String> = _wordbookAgentPrompt.asStateFlow()

    private val _wordGradingPrompt = MutableStateFlow(DEFAULT_WORD_GRADING_PROMPT)
    val wordGradingPrompt: StateFlow<String> = _wordGradingPrompt.asStateFlow()

    private val _phraseGradingPrompt = MutableStateFlow(DEFAULT_PHRASE_GRADING_PROMPT)
    val phraseGradingPrompt: StateFlow<String> = _phraseGradingPrompt.asStateFlow()

    @Synchronized
    fun reloadFromDisk(context: Context) {
        prefs = null
        initialize(context)
    }

    @Synchronized
    fun initialize(context: Context) {
        if (prefs == null) {
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            _wordbookAgentPrompt.value = sp.getString(KEY_WORDBOOK_AGENT_PROMPT, DEFAULT_WORDBOOK_AGENT_PROMPT)
                ?.takeIf { it.isNotBlank() } ?: DEFAULT_WORDBOOK_AGENT_PROMPT
            _wordGradingPrompt.value = sp.getString(KEY_WORD_GRADING_PROMPT, DEFAULT_WORD_GRADING_PROMPT)
                ?.takeIf { it.isNotBlank() } ?: DEFAULT_WORD_GRADING_PROMPT
            _phraseGradingPrompt.value = sp.getString(KEY_PHRASE_GRADING_PROMPT, DEFAULT_PHRASE_GRADING_PROMPT)
                ?.takeIf { it.isNotBlank() } ?: DEFAULT_PHRASE_GRADING_PROMPT
        }
    }

    fun saveWordbookAgentPrompt(context: Context, text: String) {
        initialize(context)
        _wordbookAgentPrompt.value = text
        prefs?.edit()?.putString(KEY_WORDBOOK_AGENT_PROMPT, text)?.apply()
    }

    fun resetWordbookAgentPrompt(context: Context) {
        saveWordbookAgentPrompt(context, DEFAULT_WORDBOOK_AGENT_PROMPT)
    }

    fun saveWordGradingPrompt(context: Context, text: String) {
        initialize(context)
        _wordGradingPrompt.value = text
        prefs?.edit()?.putString(KEY_WORD_GRADING_PROMPT, text)?.apply()
    }

    fun resetWordGradingPrompt(context: Context) {
        saveWordGradingPrompt(context, DEFAULT_WORD_GRADING_PROMPT)
    }

    fun savePhraseGradingPrompt(context: Context, text: String) {
        initialize(context)
        _phraseGradingPrompt.value = text
        prefs?.edit()?.putString(KEY_PHRASE_GRADING_PROMPT, text)?.apply()
    }

    fun resetPhraseGradingPrompt(context: Context) {
        savePhraseGradingPrompt(context, DEFAULT_PHRASE_GRADING_PROMPT)
    }

    fun buildPromptWithWordList(template: String, wordListFormatted: String): String {
        return if (template.contains("{{WORD_LIST}}")) {
            template.replace("{{WORD_LIST}}", wordListFormatted)
        } else {
            "$template\n\n【本轮听写词单】\n[$wordListFormatted]"
        }
    }
}
