package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import android.os.SystemClock
import com.k2fsa.sherpa.onnx.dictation.repository.DailyStudyLogRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 真实学习时长秒表计时器 (StudyTimeTracker)
 * 1. 基于 SystemClock.elapsedRealtime() 计算真实经过墙钟秒数，不受协程休眠或主线程波动丢帧影响
 * 2. 同时覆盖：
 *    - App 前台活跃学习状态（词表浏览、听写、错题本、批改核对、复习回顾等全链路，切出/息屏即停）
 *    - 听写播报会话（即使息屏听写也可持续计入真实听写时长，并自动去重绝不双倍计算）
 * 3. 每 5 秒自动落盘并刷新 UI，切后台或退出页面时将剩余毫秒/秒数立即刷入 SQLite
 */
object StudyTimeTracker {
    private val trackerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private var tickerJob: Job? = null
    private var foregroundActive = false
    private var dictationActive = false
    private var isClockRunning = false
    private var lastCheckpointElapsedMs = 0L
    private var remainderMs = 0L

    fun setForegroundActive(context: Context, active: Boolean) {
        updateState(context, newForeground = active)
    }

    fun setDictationActive(context: Context, active: Boolean) {
        updateState(context, newDictation = active)
    }

    fun startTracking(context: Context) {
        setDictationActive(context, true)
    }

    fun stopTracking(context: Context) {
        setDictationActive(context, false)
    }

    fun flushNow(context: Context) {
        val appContext = context.applicationContext
        val secondsToPersist = synchronized(lock) {
            if (!isClockRunning) 0 else collectElapsedSecondsLocked()
        }
        if (secondsToPersist > 0) {
            trackerScope.launch {
                DailyStudyLogRepository.addStudyTime(appContext, secondsToPersist)
            }
        }
    }

    private fun updateState(
        context: Context,
        newForeground: Boolean? = null,
        newDictation: Boolean? = null
    ) {
        val appContext = context.applicationContext
        var secondsToPersist = 0
        synchronized(lock) {
            if (isClockRunning) {
                secondsToPersist = collectElapsedSecondsLocked()
            }
            if (newForeground != null) foregroundActive = newForeground
            if (newDictation != null) dictationActive = newDictation

            val shouldRun = foregroundActive || dictationActive
            if (shouldRun && !isClockRunning) {
                isClockRunning = true
                lastCheckpointElapsedMs = SystemClock.elapsedRealtime()
                startTickerLocked(appContext)
            } else if (!shouldRun && isClockRunning) {
                isClockRunning = false
                tickerJob?.cancel()
                tickerJob = null
            }
        }
        if (secondsToPersist > 0) {
            trackerScope.launch {
                DailyStudyLogRepository.addStudyTime(appContext, secondsToPersist)
            }
        }
    }

    private fun collectElapsedSecondsLocked(): Int {
        val now = SystemClock.elapsedRealtime()
        val rawDelta = (now - lastCheckpointElapsedMs).coerceAtLeast(0L)
        lastCheckpointElapsedMs = now
        // 防御异常休眠跳变：单次最大计入 4 小时
        val safeDelta = rawDelta.coerceAtMost(4L * 3600L * 1000L)
        val totalMs = safeDelta + remainderMs
        val wholeSeconds = (totalMs / 1000L).toInt()
        remainderMs = totalMs % 1000L
        return wholeSeconds
    }

    private fun startTickerLocked(appContext: Context) {
        tickerJob?.cancel()
        tickerJob = trackerScope.launch {
            while (isActive) {
                delay(5000L)
                val sec = synchronized(lock) {
                    if (!isClockRunning) -1 else collectElapsedSecondsLocked()
                }
                if (sec < 0) break
                if (sec > 0) {
                    DailyStudyLogRepository.addStudyTime(appContext, sec)
                }
            }
        }
    }
}
