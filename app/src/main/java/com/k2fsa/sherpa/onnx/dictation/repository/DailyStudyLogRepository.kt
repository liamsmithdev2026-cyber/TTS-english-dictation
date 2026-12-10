package com.k2fsa.sherpa.onnx.dictation.repository

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.k2fsa.sherpa.onnx.dictation.engine.LexiconSqliteEngine
import com.k2fsa.sherpa.onnx.dictation.model.DashboardStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DailyStudyLog(
    val dateStr: String,
    val learnedCount: Int = 0,
    val reviewedCount: Int = 0,
    val studySeconds: Int = 0
) {
    val totalCount: Int
        get() = learnedCount + reviewedCount

    val durationMinutes: Int
        get() = when {
            studySeconds == 0 -> 0
            studySeconds in 1..59 -> 1
            else -> (studySeconds + 30) / 60
        }
}

object DailyStudyLogRepository {

    private val mutex = Mutex()
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _dailyStatsFlow = MutableStateFlow(DashboardStats())
    val dailyStatsFlow: StateFlow<DashboardStats> = _dailyStatsFlow.asStateFlow()

    fun getTodayDate(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        return sdf.format(Date())
    }

    private fun getDb(context: Context): SQLiteDatabase? {
        LexiconSqliteEngine.initialize(context)
        return LexiconSqliteEngine.getWritableDb()
    }

    suspend fun initialize(context: Context) = withContext(Dispatchers.IO) {
        refreshStats(context)
    }

    suspend fun recordLearned(context: Context, count: Int = 1) = withContext(Dispatchers.IO) {
        if (count <= 0) return@withContext
        mutex.withLock {
            val db = getDb(context) ?: return@withLock
            val today = getTodayDate()
            val existing = queryLogInternal(db, today)
            val values = ContentValues().apply {
                put(LexiconSqliteEngine.COL_LOG_DATE_STR, today)
                put(LexiconSqliteEngine.COL_LOG_LEARNED_COUNT, (existing?.learnedCount ?: 0) + count)
                put(LexiconSqliteEngine.COL_LOG_REVIEWED_COUNT, existing?.reviewedCount ?: 0)
                put(LexiconSqliteEngine.COL_LOG_STUDY_SECONDS, existing?.studySeconds ?: 0)
            }
            db.insertWithOnConflict(
                LexiconSqliteEngine.TABLE_DAILY_STUDY_LOGS,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
            refreshStatsInternal(db)
        }
    }

    suspend fun recordReviewed(context: Context, count: Int = 1) = withContext(Dispatchers.IO) {
        if (count <= 0) return@withContext
        mutex.withLock {
            val db = getDb(context) ?: return@withLock
            val today = getTodayDate()
            val existing = queryLogInternal(db, today)
            val values = ContentValues().apply {
                put(LexiconSqliteEngine.COL_LOG_DATE_STR, today)
                put(LexiconSqliteEngine.COL_LOG_LEARNED_COUNT, existing?.learnedCount ?: 0)
                put(LexiconSqliteEngine.COL_LOG_REVIEWED_COUNT, (existing?.reviewedCount ?: 0) + count)
                put(LexiconSqliteEngine.COL_LOG_STUDY_SECONDS, existing?.studySeconds ?: 0)
            }
            db.insertWithOnConflict(
                LexiconSqliteEngine.TABLE_DAILY_STUDY_LOGS,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
            refreshStatsInternal(db)
        }
    }

    suspend fun addStudyTime(context: Context, seconds: Int) = withContext(Dispatchers.IO) {
        if (seconds <= 0) return@withContext
        mutex.withLock {
            val db = getDb(context) ?: return@withLock
            val today = getTodayDate()
            val existing = queryLogInternal(db, today)
            val values = ContentValues().apply {
                put(LexiconSqliteEngine.COL_LOG_DATE_STR, today)
                put(LexiconSqliteEngine.COL_LOG_LEARNED_COUNT, existing?.learnedCount ?: 0)
                put(LexiconSqliteEngine.COL_LOG_REVIEWED_COUNT, existing?.reviewedCount ?: 0)
                put(LexiconSqliteEngine.COL_LOG_STUDY_SECONDS, (existing?.studySeconds ?: 0) + seconds)
            }
            db.insertWithOnConflict(
                LexiconSqliteEngine.TABLE_DAILY_STUDY_LOGS,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
            refreshStatsInternal(db)
        }
    }

    suspend fun getTodayLog(context: Context): DailyStudyLog = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = getDb(context) ?: return@withLock DailyStudyLog(getTodayDate(), 0, 0, 0)
            queryLogInternal(db, getTodayDate()) ?: DailyStudyLog(getTodayDate(), 0, 0, 0)
        }
    }

    suspend fun getRecentDaysLogs(context: Context, days: Int): List<DailyStudyLog> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = getDb(context)
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val cal = Calendar.getInstance()
            cal.timeInMillis = System.currentTimeMillis()
            cal.add(Calendar.DAY_OF_YEAR, -(days - 1))

            val dateList = mutableListOf<String>()
            for (i in 0 until days) {
                dateList.add(sdf.format(cal.time))
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }

            val map = mutableMapOf<String, DailyStudyLog>()
            if (db != null && db.isOpen) {
                val start = dateList.first()
                val end = dateList.last()
                val cursor = db.query(
                    LexiconSqliteEngine.TABLE_DAILY_STUDY_LOGS,
                    null,
                    "${LexiconSqliteEngine.COL_LOG_DATE_STR} >= ? AND ${LexiconSqliteEngine.COL_LOG_DATE_STR} <= ?",
                    arrayOf(start, end),
                    null, null, null
                )
                while (cursor.moveToNext()) {
                    val dStr = cursor.getString(cursor.getColumnIndexOrThrow(LexiconSqliteEngine.COL_LOG_DATE_STR))
                    val lCount = cursor.getInt(cursor.getColumnIndexOrThrow(LexiconSqliteEngine.COL_LOG_LEARNED_COUNT))
                    val rCount = cursor.getInt(cursor.getColumnIndexOrThrow(LexiconSqliteEngine.COL_LOG_REVIEWED_COUNT))
                    val sSec = cursor.getInt(cursor.getColumnIndexOrThrow(LexiconSqliteEngine.COL_LOG_STUDY_SECONDS))
                    map[dStr] = DailyStudyLog(dStr, lCount, rCount, sSec)
                }
                cursor.close()
            }

            dateList.map { d ->
                map[d] ?: DailyStudyLog(d, 0, 0, 0)
            }
        }
    }

    suspend fun getLogsForDateRange(
        context: Context,
        startDateStr: String,
        endDateStr: String
    ): Map<String, DailyStudyLog> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = getDb(context) ?: return@withLock emptyMap()
            val map = mutableMapOf<String, DailyStudyLog>()
            if (db.isOpen) {
                val cursor = db.query(
                    LexiconSqliteEngine.TABLE_DAILY_STUDY_LOGS,
                    null,
                    "${LexiconSqliteEngine.COL_LOG_DATE_STR} >= ? AND ${LexiconSqliteEngine.COL_LOG_DATE_STR} <= ?",
                    arrayOf(startDateStr, endDateStr),
                    null, null, null
                )
                while (cursor.moveToNext()) {
                    val dStr = cursor.getString(cursor.getColumnIndexOrThrow(LexiconSqliteEngine.COL_LOG_DATE_STR))
                    val lCount = cursor.getInt(cursor.getColumnIndexOrThrow(LexiconSqliteEngine.COL_LOG_LEARNED_COUNT))
                    val rCount = cursor.getInt(cursor.getColumnIndexOrThrow(LexiconSqliteEngine.COL_LOG_REVIEWED_COUNT))
                    val sSec = cursor.getInt(cursor.getColumnIndexOrThrow(LexiconSqliteEngine.COL_LOG_STUDY_SECONDS))
                    map[dStr] = DailyStudyLog(dStr, lCount, rCount, sSec)
                }
                cursor.close()
            }
            map
        }
    }

    suspend fun getConsecutiveStreakDays(context: Context): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = getDb(context) ?: return@withLock 0
            if (!db.isOpen) return@withLock 0
            val activeDates = mutableSetOf<String>()
            val cursor = db.query(
                LexiconSqliteEngine.TABLE_DAILY_STUDY_LOGS,
                arrayOf(
                    LexiconSqliteEngine.COL_LOG_DATE_STR,
                    LexiconSqliteEngine.COL_LOG_LEARNED_COUNT,
                    LexiconSqliteEngine.COL_LOG_REVIEWED_COUNT,
                    LexiconSqliteEngine.COL_LOG_STUDY_SECONDS
                ),
                null, null, null, null,
                "${LexiconSqliteEngine.COL_LOG_DATE_STR} DESC"
            )
            while (cursor.moveToNext()) {
                val dStr = cursor.getString(0)
                val total = cursor.getInt(1) + cursor.getInt(2)
                val sec = cursor.getInt(3)
                if (total > 0 || sec > 0) {
                    activeDates.add(dStr)
                }
            }
            cursor.close()

            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val cal = Calendar.getInstance()
            val todayStr = sdf.format(cal.time)
            if (!activeDates.contains(todayStr)) {
                cal.add(Calendar.DAY_OF_YEAR, -1)
            }
            var streak = 0
            while (activeDates.contains(sdf.format(cal.time))) {
                streak++
                cal.add(Calendar.DAY_OF_YEAR, -1)
            }
            streak
        }
    }

    suspend fun refreshStats(context: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = getDb(context) ?: return@withContext
            refreshStatsInternal(db)
        }
    }

    private fun queryLogInternal(db: SQLiteDatabase, dateStr: String): DailyStudyLog? {
        val cursor = db.query(
            LexiconSqliteEngine.TABLE_DAILY_STUDY_LOGS,
            null,
            "${LexiconSqliteEngine.COL_LOG_DATE_STR} = ?",
            arrayOf(dateStr),
            null, null, null, "1"
        )
        var result: DailyStudyLog? = null
        if (cursor.moveToFirst()) {
            val lCount = cursor.getInt(cursor.getColumnIndexOrThrow(LexiconSqliteEngine.COL_LOG_LEARNED_COUNT))
            val rCount = cursor.getInt(cursor.getColumnIndexOrThrow(LexiconSqliteEngine.COL_LOG_REVIEWED_COUNT))
            val sSec = cursor.getInt(cursor.getColumnIndexOrThrow(LexiconSqliteEngine.COL_LOG_STUDY_SECONDS))
            result = DailyStudyLog(dateStr, lCount, rCount, sSec)
        }
        cursor.close()
        return result
    }

    private fun refreshStatsInternal(db: SQLiteDatabase) {
        val today = getTodayDate()
        val todayLog = queryLogInternal(db, today) ?: DailyStudyLog(today, 0, 0, 0)

        var totalLearned = 0
        var totalSeconds = 0

        val cursor = db.rawQuery(
            "SELECT SUM(${LexiconSqliteEngine.COL_LOG_LEARNED_COUNT} + ${LexiconSqliteEngine.COL_LOG_REVIEWED_COUNT}), SUM(${LexiconSqliteEngine.COL_LOG_STUDY_SECONDS}) FROM ${LexiconSqliteEngine.TABLE_DAILY_STUDY_LOGS}",
            null
        )
        if (cursor.moveToFirst()) {
            totalLearned = cursor.getInt(0)
            totalSeconds = cursor.getInt(1)
        }
        cursor.close()

        val totalDurationMinutes = when {
            totalSeconds == 0 -> 0
            totalSeconds in 1..59 -> 1
            else -> (totalSeconds + 30) / 60
        }

        val stats = DashboardStats(
            todayLearnedCount = todayLog.totalCount,
            totalLearnedCount = totalLearned,
            todayDurationMinutes = todayLog.durationMinutes,
            totalDurationMinutes = totalDurationMinutes
        )
        _dailyStatsFlow.value = stats
    }
}
