package com.k2fsa.sherpa.onnx.dictation.model

import java.util.UUID

data class WordItem(
    val id: String = UUID.randomUUID().toString(),
    val word: String = "",               // 英文单词或短语
    val phonetic: String = "",           // 音标（可选）
    var meaning: String = "",            // 中文释义（可选）
    val chapterId: String = "",          // 所属章节 ID
    val chapterName: String = "Chapter 1",// 所属章节名称 (如 "#1" 或 "Chapter 20 行为动作")
    var studyStatus: Int = 0,            // 0: 未学习, 1: 复习中, 2: 熟词终检待测态, 3: 已标熟
    var isFavorite: Boolean = false,     // 是否加入生词本(星标)
    var lastStudiedTime: Long = 0L,      // 最近学习时间戳
    var errorCount: Int = 0,             // 累计拼写错误次数 (与 wordErrorCount 保持同步)
    var ebbinghausStage: Int = 0,        // 艾宾浩斯记忆阶段 (0~6)
    var lastErrorTime: Long = 0L,        // 最近一次报错时间戳
    var lastErrorReasons: String = "",   // 细粒度错误标签 (如 "拼写错", "词性记错", "意思记错", "拼写/词性/意思多重错误")
    var partOfSpeech: String = "",       // 词性历史兼容字段 (如 "n.", "vt.", "phr.")
    var pos: String = "",                // 词性标准化字段 (如 "n.", "vt.", "phr.")
    var wordErrorCount: Int = 0,         // 单词/短语拼写错误累计次数
    var posErrorCount: Int = 0,          // 词性默写错误累计次数
    var meaningErrorCount: Int = 0,      // 中文意思默写错误累计次数
    var memoryStability: Double = 1.0,   // 动态记忆稳定性系数 S (天)
    var dictationTotalCount: Int = 0,    // 该词累计听写/批改总次数
    var consecutiveCorrectCount: Int = 0,// 最近连续全对次数 (三维全对+1，任意错归零)
    var seqCorrectStreak: Int = 0,       // 顺序听写模式下的连续全对次数 (0, 1, 2, 3...)
    var dailyCorrectDayStreak: Int = 0,   // 在【今日完成】模式下的连续全对天数 (0, 1, 2, 3)
    var lastDailyCorrectDate: String = "",// 上次在【今日完成】中批改全对的本地日期字符串 (格式: "yyyy-MM-dd")
    var lastDictationContextMode: String = "SEQUENTIAL", // 取值: "SEQUENTIAL", "RANDOM", "DAILY_TASK", "FINAL_MASTERY_CHECK"
    var isInFinalCheck: Boolean = false, // 是否在【熟词终检】池中等待最后 1 次乱序盲测
    var isInheritedMasteryCheck: Boolean = false, // 是否为跨词书/历史已标熟词直通进入【熟词终检】（若终检写错将清除此标记并打回在学词书重练）
    var lastWrongSpelling: String = "",  // 用户最近一次拼错的单词原样（如 "Prevade"）
    var highlightBoldPart: String = "",  // AI 推荐加粗的错误部分（如 "re"）
    var lastWrongPos: String = "",       // 用户最近一次写错的词性（如 "n."）
    var lastWrongMeaning: String = "",   // 用户最近一次写错的中文意思（如 "错误样例"）
    var lastErrorExplanation: String = "", // AI 给出的错因分析解释
    var trackType: String = "WRITE",     // "READ" (阅读免手写轨) 或 "WRITE" (必须听写轨)
    var stage1Done: Boolean = false,     // 整组第 1 关（英选汉 5 选 1）是否通过
    var stage2Done: Boolean = false,     // 整组第 2 关（乱序形近词汉选英）是否通过
    var hadMistake: Boolean = false,     // 前两关是否答错过；一旦为 true，可自动升级为 "WRITE"
    var finalStreak: Int = 0,            // 阅读终检连续通过天数（0 / 1 / 2，达 2 即标熟）
    var unlockAt: Long = 0L,             // 下次允许阅读终检的时间戳（毫秒，次日 00:00）
    var wProxyStage1Done: Boolean = false // W轨代刷是否已完成阶段1英译汉，待清阶段2汉译英
)

data class ChapterInfo(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Chapter 1",
    val wordCount: Int = 0,
    val learnedCount: Int = 0
)

data class Wordbook(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "自定义词书",               // 词书名称 (如 "雅思词汇真经")
    val subtitle: String = "自定义词组",
    val coverUri: String? = null,                 // 用户从相册选择的自定义封面图片本地持久化路径
    val chapters: List<ChapterInfo> = emptyList(), // 章节列表与每章词数统计
    val totalWords: Int = 0,
    val learnedWords: Int = 0,
    val isCurrent: Boolean = false                // 是否为当前正在学习的词书
)

data class DashboardStats(
    val todayLearnedCount: Int = 0,
    val totalLearnedCount: Int = 0,
    val todayDurationMinutes: Int = 0,
    val totalDurationMinutes: Int = 0
)

/**
 * 听写快照记录 (每次进行纸笔听写时自动存档)
 */
data class DictationSessionRecord(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val title: String,              // 例如 "Chapter 20 行为动作" 或 "今日完成"
    val wordCount: Int,
    val words: List<String>,        // 本轮按顺序播报的标准英文原词清单
    val sessionMode: String = "SEQUENTIAL" // "SEQUENTIAL", "RANDOM", "DAILY_TASK"
)

/**
 * 错题批次记录 (用户上传错题 TXT 后生成)
 */
data class ErrorBatchRecord(
    val id: String = UUID.randomUUID().toString(),
    val sessionId: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val batchIndexToday: Int = 1,   // 今日第几次听写上传的错题
    val errorWords: List<String>,   // 错误的英文原词列表
    val isReviewedToday: Boolean = false // 今日是否已重默复习
) {
    val isReviewed: Boolean get() = isReviewedToday
}

/**
 * 学习周期闭环状态机 (两步闭环机制: 听写完毕 -> 上传批改完成)
 */
enum class StudyCycleStage {
    IDLE,                          // 初始状态，未开始听写
    DICTATED_PENDING_UPLOAD,       // 阶段一：听写播报完毕，尚未上传批改 TXT (待批改 50% 琥珀色)
    UPLOADED_AND_COMPLETED         // 阶段二：上传批改 TXT 完成，本轮闭环 100% 打绿勾 ✓
}

/**
 * 当日打卡进度状态 (严格两步闭环控制)
 */
data class DailyTaskProgress(
    val dateKey: String = "",       // 格式: yyyy-MM-dd
    val todayTaskStage: StudyCycleStage = StudyCycleStage.IDLE,
    val reviewTaskStage: StudyCycleStage = StudyCycleStage.IDLE,
    val isTodayTaskCompleted: Boolean = false,  // 【今日完成】是否打绿勾 (与 todayTaskStage 同步)
    val isTodayReviewCompleted: Boolean = false, // 【复习】是否打绿勾 (与 reviewTaskStage 同步)
    val pendingGradingSessionId: String? = null, // 待批改的今日完成听写会话 ID
    val pendingReviewSessionId: String? = null,  // 待批改的复习听写会话 ID
    val todayTaskCompletedWordKeys: Set<String> = emptySet(), // 【今日完成】中经批改确认的词条ID/文本集合
    val isQueueCleared: Boolean = false, // 【今日完成】队列是否已被用户一键清空
    val todayBaselineTotal: Int = 0      // 【今日完成】基准总词数 (自然日隔离，防止动态做完剔除导致分母缩水)
)
