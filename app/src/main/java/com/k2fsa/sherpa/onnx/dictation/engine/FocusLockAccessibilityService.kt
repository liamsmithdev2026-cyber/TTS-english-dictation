package com.k2fsa.sherpa.onnx.dictation.engine

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import com.k2fsa.sherpa.onnx.MainActivity

class FocusLockAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var lastPullBackElapsedMs = 0L
    @Volatile private var lastToastElapsedMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        FocusLockManager.onServiceConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 1. 未背词时极速直退：零耗电、零干扰
        if (!FocusLockManager.isLocking) return
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val pkg = event.packageName?.toString()?.trim().orEmpty()
        if (pkg.isEmpty() || FocusLockManager.isWhitelistedPackage(this, pkg)) return

        // 2. 息屏状态放行，允许正常关屏休息
        val pm = getSystemService(PowerManager::class.java)
        if (pm != null && !pm.isInteractive) return

        // 3. 650ms 防抖，防止窗口动画期间重复触发闪烁
        val now = SystemClock.elapsedRealtime()
        if (now - lastPullBackElapsedMs < 650L) return
        lastPullBackElapsedMs = now

        bringWordAppToFront()
    }

    private fun bringWordAppToFront() {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }

        val launchedByPending = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val opts = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                val pi = PendingIntent.getActivity(
                    this,
                    10086,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                pi.send(this, 0, null, null, null, null, opts.toBundle())
                true
            } else {
                false
            }
        }.getOrDefault(false)

        if (!launchedByPending) {
            runCatching { startActivity(intent) }
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastToastElapsedMs >= 2500L) {
            lastToastElapsedMs = now
            mainHandler.post {
                val label = FocusLockManager.activeSessionLabel.value.ifBlank { "当前单词" }
                Toast.makeText(
                    applicationContext,
                    "专注锁机中：请先完成「$label」再切出手机",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        FocusLockManager.onServiceConnected(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        FocusLockManager.onServiceConnected(false)
        super.onDestroy()
    }
}
