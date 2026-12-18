package com.k2fsa.sherpa.onnx.dictation.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.FrameLayout
import android.widget.TextView
import com.k2fsa.sherpa.onnx.MainActivity
import com.k2fsa.sherpa.onnx.R

/**
 * 背词专注锁机无障碍服务（纯静默三通道拉回 + 局部精准小窗屏蔽）
 * - 未背词时 isLocking == false，首行纳秒级直退，0 耗电 0 干扰；
 * - 按音量键/通知栏/蓝牙弹窗等系统浮层 100% 免疫；
 * - 整屏切出时全程静默拉回，零弹窗、零 Toast；
 * - 真正拉出第三方自由小窗/分屏时，仅在该小窗精确矩形区域盖一层静默遮挡块，不弹窗、不遮挡背词页。
 */
class FocusLockAccessibilityService : AccessibilityService() {

    companion object {
        private const val FGS_CHANNEL_ID = "focus_lock_keep_alive"
        private const val FGS_NOTIFICATION_ID = 202612
    }

    private data class IntruderWindow(val pkg: String, val bounds: Rect)

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var lastPullBackElapsedMs = 0L
    @Volatile private var isForegroundKeepAliveActive = false
    @Volatile private var awayRetryCount = 0

    private var maskView: View? = null
    private var lastMaskRect: Rect? = null
    private var isFullScreenFallbackMask: Boolean = false
    private var topEdgeGuardView: View? = null
    private var bottomEdgeGuardView: View? = null

    private val pauseVerifyRunnable = Runnable {
        if (!FocusLockManager.isLocking || !isScreenInteractive()) return@Runnable
        if (isSelfWindowFocused()) return@Runnable
        if (FocusLockManager.isAppInForeground) {
            val intruder = findRealFloatingOrSplitWindow()
            if (intruder != null) {
                showMiniWindowRegionMask(intruder.bounds)
                mainHandler.removeCallbacks(watchdogRunnable)
                mainHandler.postDelayed(watchdogRunnable, 700L)
                return@Runnable
            }
        }
        val topPkg = resolveCurrentForegroundPackage(null)
        if (topPkg.isNotEmpty() && FocusLockManager.isSelfPackage(this, topPkg)) return@Runnable
        if (topPkg.isNotEmpty() && FocusLockManager.isWhitelistedPackage(this, topPkg)) return@Runnable
        val isRecents = FocusLockManager.isLauncherPackage(topPkg) || topPkg == "com.android.systemui"
        lockdownEscapeAttempt(preferBackCloseRecents = isRecents)
    }

    private val miniWindowConfirmRunnable = Runnable {
        if (!FocusLockManager.isLocking || !isScreenInteractive()) {
            removeSilentMask()
            return@Runnable
        }
        if (!FocusLockManager.isAppInForeground) return@Runnable
        val intruder = findRealFloatingOrSplitWindow()
        if (intruder != null) {
            showMiniWindowRegionMask(intruder.bounds)
            mainHandler.removeCallbacks(watchdogRunnable)
            mainHandler.postDelayed(watchdogRunnable, 700L)
        } else {
            removeSilentMask()
        }
    }

    private val watchdogRunnable = object : Runnable {
        override fun run() {
            if (!FocusLockManager.isLocking || !isScreenInteractive()) {
                awayRetryCount = 0
                removeSilentMask()
                removeEdgeTouchGuards()
                return
            }

            // 1. 背词页在前台且已获焦：仅巡检真实压在上方的第三方自由小窗 / 分屏
            if (FocusLockManager.isAppInForeground && isSelfWindowFocused()) {
                awayRetryCount = 0
                val intruder = findRealFloatingOrSplitWindow()
                if (intruder != null) {
                    showMiniWindowRegionMask(intruder.bounds)
                    mainHandler.postDelayed(this, 700L)
                } else {
                    removeSilentMask()
                    updateEdgeTouchGuards(true)
                }
                return
            }

            // 1.5 背词页仍在前台但窗口失焦：优先区分自由小窗/分屏 vs 桌面/多任务逃逸
            if (FocusLockManager.isAppInForeground) {
                val intruder = findRealFloatingOrSplitWindow()
                if (intruder != null) {
                    awayRetryCount = 0
                    showMiniWindowRegionMask(intruder.bounds)
                    mainHandler.postDelayed(this, 700L)
                    return
                }
            }

            // 2. 检查当前顶层应用是否自身或白名单（来电 / 权限 / 输入法）
            val topPkg = resolveCurrentForegroundPackage(null)
            if (topPkg.isNotEmpty() && FocusLockManager.isSelfPackage(this@FocusLockAccessibilityService, topPkg)) {
                if (FocusLockManager.isAppInForeground) {
                    awayRetryCount = 0
                    removeSilentMask()
                    return
                }
            }
            if (topPkg.isNotEmpty() && FocusLockManager.isWhitelistedPackage(this@FocusLockAccessibilityService, topPkg)) {
                removeSilentMask()
                mainHandler.postDelayed(this, 900L)
                return
            }

            // 3. 仍滞留在外部 App / 桌面 / 多任务中：第 0 毫秒立即保持全屏不可穿透幕布，高频冲刺拉回
            awayRetryCount += 1
            showSilentFullScreenVeil()
            if (FocusLockManager.isLauncherPackage(topPkg) && awayRetryCount <= 2) {
                runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }
            }
            val now = SystemClock.elapsedRealtime()
            if (now - lastPullBackElapsedMs >= 180L) {
                lastPullBackElapsedMs = now
                bringWordAppToFront()
            }
            val nextDelay = if (awayRetryCount <= 10) 180L else 350L
            mainHandler.postDelayed(this, nextDelay)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // 代码级双保险注入 serviceInfo，杜绝 ROM 缓存旧 XML 导致 eventTypes 为 0
        runCatching {
            val info = (serviceInfo ?: AccessibilityServiceInfo()).apply {
                eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                    AccessibilityEvent.TYPE_WINDOWS_CHANGED
                feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
                flags = flags or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                    AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
                notificationTimeout = 20L
            }
            serviceInfo = info
        }
        FocusLockManager.onServiceBound(this)
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null || !FocusLockManager.isLocking || !isScreenInteractive()) {
            return false
        }
        val am = getSystemService(AudioManager::class.java)
        if (am != null && (am.mode == AudioManager.MODE_RINGTONE ||
                am.mode == AudioManager.MODE_IN_CALL ||
                am.mode == AudioManager.MODE_IN_COMMUNICATION)
        ) {
            return false
        }
        return when (event.keyCode) {
            KeyEvent.KEYCODE_APP_SWITCH,
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_MENU -> {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    // 吞掉导航键，同时确保背词页稳稳压在最前
                    if (!FocusLockManager.isAppInForeground || !isSelfWindowFocused()) {
                        lockdownEscapeAttempt(preferBackCloseRecents = event.keyCode == KeyEvent.KEYCODE_APP_SWITCH)
                    }
                }
                true
            }
            else -> false // 音量键、电源键、返回键正常放行
        }
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    fun updateEdgeTouchGuards(active: Boolean) {
        mainHandler.post {
            if (!active || !FocusLockManager.isLocking || !isScreenInteractive()) {
                removeEdgeTouchGuards()
                return@post
            }
            val wm = getSystemService(WindowManager::class.java) ?: return@post
            // 1. 顶部 24dp 状态栏防下拉吸触条
            if (topEdgeGuardView == null) {
                val topView = View(this).apply {
                    setBackgroundColor(Color.TRANSPARENT)
                    isClickable = true
                    setOnTouchListener { _, _ -> true }
                }
                val topParams = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    dp(24),
                    0,
                    0,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                }
                if (runCatching { wm.addView(topView, topParams); true }.getOrDefault(false)) {
                    topEdgeGuardView = topView
                }
            }
            // 2. 底部 18dp 导航手势防上滑吸触条（仅在无软键盘时启用，绝不遮挡打字与背词按钮）
            if (hasVisibleImeWindow()) {
                removeBottomEdgeGuard()
            } else if (bottomEdgeGuardView == null) {
                val bottomView = View(this).apply {
                    setBackgroundColor(Color.TRANSPARENT)
                    isClickable = true
                    setOnTouchListener { _, _ -> true }
                }
                val bottomParams = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    dp(18),
                    0,
                    0,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.BOTTOM or Gravity.START
                }
                if (runCatching { wm.addView(bottomView, bottomParams); true }.getOrDefault(false)) {
                    bottomEdgeGuardView = bottomView
                }
            }
        }
    }

    private fun removeBottomEdgeGuard() {
        val v = bottomEdgeGuardView ?: return
        bottomEdgeGuardView = null
        runCatching { getSystemService(WindowManager::class.java)?.removeViewImmediate(v) }
    }

    private fun removeEdgeTouchGuards() {
        val wm = getSystemService(WindowManager::class.java)
        topEdgeGuardView?.let { v ->
            topEdgeGuardView = null
            runCatching { wm?.removeViewImmediate(v) }
        }
        removeBottomEdgeGuard()
    }

    private fun hasVisibleImeWindow(): Boolean {
        return runCatching {
            windows.orEmpty().any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        }.getOrDefault(false)
    }

    private fun isSelfWindowFocused(): Boolean {
        return runCatching {
            val focusedApp = windows.orEmpty().firstOrNull {
                it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isFocused
            } ?: return@runCatching false
            val pkg = focusedApp.root?.packageName?.toString()?.trim().orEmpty()
            pkg.isNotEmpty() && FocusLockManager.isSelfPackage(this, pkg)
        }.getOrDefault(false)
    }

    fun updateForegroundKeepAlive(active: Boolean, sessionLabel: String) {
        mainHandler.post {
            if (active) {
                startSilentForegroundKeepAlive(sessionLabel)
            } else {
                stopSilentForegroundKeepAlive()
            }
        }
    }

    private fun startSilentForegroundKeepAlive(sessionLabel: String) {
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm != null) {
                val existing = nm.getNotificationChannel(FGS_CHANNEL_ID)
                if (existing == null) {
                    val channel = NotificationChannel(
                        FGS_CHANNEL_ID,
                        "背词专注锁机保活",
                        NotificationManager.IMPORTANCE_MIN
                    ).apply {
                        setShowBadge(false)
                        enableLights(false)
                        enableVibration(false)
                        setSound(null, null)
                        description = "仅在背词/听写锁机期间静默运行，防止被系统后台强杀"
                    }
                    nm.createNotificationChannel(channel)
                }
            }

            val launchIntent = Intent(this, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            val contentPi = PendingIntent.getActivity(
                this,
                10087,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val label = sessionLabel.ifBlank { "背单词" }
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(this, FGS_CHANNEL_ID)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(this)
            }
            val notification = builder
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("专注背词中")
                .setContentText("正在进行：$label（完成后自动撤除）")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(contentPi)
                .build()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    FGS_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(FGS_NOTIFICATION_ID, notification)
            }
            isForegroundKeepAliveActive = true
        }
    }

    private fun stopSilentForegroundKeepAlive() {
        if (!isForegroundKeepAliveActive) return
        isForegroundKeepAliveActive = false
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
    }

    fun onWordAppReturnedToForeground() {
        mainHandler.post {
            awayRetryCount = 0
            mainHandler.removeCallbacks(pauseVerifyRunnable)
            mainHandler.removeCallbacks(miniWindowConfirmRunnable)
            if (!FocusLockManager.isLocking || !isScreenInteractive()) {
                mainHandler.removeCallbacks(watchdogRunnable)
                removeSilentMask()
                removeEdgeTouchGuards()
                return@post
            }
            updateEdgeTouchGuards(true)
            if (isFullScreenFallbackMask) {
                removeSilentMask()
            }
            val intruder = findRealFloatingOrSplitWindow()
            if (intruder == null) {
                mainHandler.removeCallbacks(watchdogRunnable)
                removeSilentMask()
            } else {
                showMiniWindowRegionMask(intruder.bounds)
                mainHandler.removeCallbacks(watchdogRunnable)
                mainHandler.postDelayed(watchdogRunnable, 700L)
            }
        }
    }

    fun onWordAppPausedWhileLocking() {
        if (!FocusLockManager.isLocking || !isScreenInteractive()) return
        mainHandler.removeCallbacks(pauseVerifyRunnable)
        mainHandler.postDelayed(pauseVerifyRunnable, 60L)
    }

    fun onWordAppLeftForeground() {
        if (!FocusLockManager.isLocking) return
        if (!isScreenInteractive()) return
        lockdownEscapeAttempt(preferBackCloseRecents = false)
    }

    fun onWindowFocusLostWhileLocking() {
        if (!FocusLockManager.isLocking || !isScreenInteractive()) return
        scheduleMiniWindowRecheck()
    }

    fun checkMiniWindowImmediately() {
        if (!FocusLockManager.isLocking || !isScreenInteractive()) return
        scheduleMiniWindowRecheck()
    }

    private fun scheduleMiniWindowRecheck() {
        mainHandler.removeCallbacks(miniWindowConfirmRunnable)
        mainHandler.postDelayed(miniWindowConfirmRunnable, 320L)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 1. 未背词时极速直退：零耗电、零干扰
        if (!FocusLockManager.isLocking) return
        val type = event?.eventType ?: return
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            return
        }

        // 2. 息屏状态放行，允许正常关屏休息
        if (!isScreenInteractive()) {
            awayRetryCount = 0
            mainHandler.removeCallbacks(pauseVerifyRunnable)
            mainHandler.removeCallbacks(miniWindowConfirmRunnable)
            mainHandler.removeCallbacks(watchdogRunnable)
            removeSilentMask()
            removeEdgeTouchGuards()
            return
        }

        val eventPkg = event.packageName?.toString()?.trim().orEmpty()
        val eventClass = event.className?.toString().orEmpty()
        val isRecentsEvent = FocusLockManager.isRecentsOrOverviewClass(eventClass)
        val isLauncherEvent = FocusLockManager.isLauncherPackage(eventPkg)

        // A. 优先直杀多任务界面 / 桌面切换（哪怕 onStop() 还没跑完、isAppInForeground 仍为 true 也 0ms 瞬封！）
        if ((isRecentsEvent || isLauncherEvent) && !isSelfWindowFocused()) {
            lockdownEscapeAttempt(preferBackCloseRecents = isRecentsEvent || isLauncherEvent)
            return
        }

        // 3. 系统过渡层 / 音量条 / 小米 systemui 插件 / 蓝牙 / 通知浮层在前台时直接放行（排除多任务事件）
        if (FocusLockManager.isAppInForeground &&
            !isRecentsEvent &&
            FocusLockManager.isSystemTransitionPackage(eventPkg)
        ) {
            return
        }

        // 4. 背词页仍在前台：动态适配输入法底部护盾 + 严格扫描真实压在上方的第三方自由小窗 / 分屏
        if (FocusLockManager.isAppInForeground) {
            if (hasVisibleImeWindow()) {
                removeBottomEdgeGuard()
            } else if (bottomEdgeGuardView == null && isSelfWindowFocused()) {
                updateEdgeTouchGuards(true)
            }
            awayRetryCount = 0
            val intruder = findRealFloatingOrSplitWindow()
            if (intruder == null) {
                mainHandler.removeCallbacks(miniWindowConfirmRunnable)
                mainHandler.removeCallbacks(watchdogRunnable)
                removeSilentMask()
            } else if (maskView != null && !isFullScreenFallbackMask) {
                showMiniWindowRegionMask(intruder.bounds)
                mainHandler.removeCallbacks(watchdogRunnable)
                mainHandler.postDelayed(watchdogRunnable, 700L)
            } else {
                scheduleMiniWindowRecheck()
            }
            return
        }

        // 5. 背词页已离开前台：识别当前真正顶层应用
        val topPkg = resolveCurrentForegroundPackage(event)
        if (topPkg.isEmpty()) {
            lockdownEscapeAttempt(preferBackCloseRecents = isRecentsEvent)
            return
        }

        if (FocusLockManager.isSelfPackage(this, topPkg)) {
            awayRetryCount = 0
            mainHandler.removeCallbacks(pauseVerifyRunnable)
            mainHandler.removeCallbacks(miniWindowConfirmRunnable)
            mainHandler.removeCallbacks(watchdogRunnable)
            removeSilentMask()
            return
        }

        // 来电、紧急拨号、输入法键盘、系统权限弹窗：放行
        if (FocusLockManager.isWhitelistedPackage(this, topPkg)) {
            return
        }

        // 命中非白名单外部应用（桌面 / 多任务 / Spotify / 视频等）：0ms 瞬封幕布 + 秒关多任务 + 极速拉回
        lockdownEscapeAttempt(
            preferBackCloseRecents = isRecentsEvent || FocusLockManager.isLauncherPackage(topPkg)
        )
    }

    private fun isScreenInteractive(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        return pm == null || pm.isInteractive
    }

    /**
     * 严格检测真实压在背词页之上的第三方自由小窗或分屏窗口：
     * - 绝不读取 event.packageName 兜底（彻底免疫音量条 miui.systemui.plugin、通知、蓝牙弹窗）；
     * - 绝不误扫压在背词页底下的桌面窗口（win.layer <= selfLayer 且非分屏直接跳过）。
     */
    private fun findRealFloatingOrSplitWindow(): IntruderWindow? {
        val minFloatingPx = dp(90)
        val dm = resources.displayMetrics
        val screenW = dm.widthPixels.coerceAtLeast(1)
        val screenH = dm.heightPixels.coerceAtLeast(1)

        return runCatching {
            val appWins = windows.orEmpty().filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            val selfWin = appWins.firstOrNull { win ->
                val p = win.root?.packageName?.toString()?.trim().orEmpty()
                p.isNotEmpty() && FocusLockManager.isSelfPackage(this, p)
            } ?: return@runCatching null

            val selfLayer = selfWin.layer
            val selfBounds = Rect().also { selfWin.getBoundsInScreen(it) }
            val selfIsSplitSized = selfBounds.width() < (screenW * 0.88f) || selfBounds.height() < (screenH * 0.88f)

            appWins
                .sortedByDescending { it.layer }
                .firstNotNullOfOrNull { win ->
                    val pkg = win.root?.packageName?.toString()?.trim().orEmpty()
                    if (pkg.isEmpty() ||
                        FocusLockManager.isSelfPackage(this, pkg) ||
                        FocusLockManager.isWhitelistedPackage(this, pkg) ||
                        FocusLockManager.isSystemTransitionPackage(pkg) ||
                        FocusLockManager.isLauncherPackage(pkg)
                    ) {
                        return@firstNotNullOfOrNull null
                    }
                    val bounds = Rect().also { win.getBoundsInScreen(it) }
                    if (bounds.isEmpty) return@firstNotNullOfOrNull null
                    val isTinyBubble = bounds.width() < minFloatingPx && bounds.height() < minFloatingPx
                    if (isTinyBubble) return@firstNotNullOfOrNull null

                    val isAboveSelf = win.layer > selfLayer
                    val isTrueSplit = selfIsSplitSized && !Rect.intersects(selfBounds, bounds)
                    if (isAboveSelf || isTrueSplit) {
                        IntruderWindow(pkg, bounds)
                    } else {
                        null
                    }
                }
        }.getOrNull()
    }

    private fun resolveCurrentForegroundPackage(event: AccessibilityEvent?): String {
        val eventPkg = event?.packageName?.toString()?.trim().orEmpty()
        if (eventPkg.isNotEmpty() && !FocusLockManager.isSystemTransitionPackage(eventPkg)) {
            return eventPkg
        }

        val appWinPkg = runCatching {
            val allWins = windows.orEmpty()
            val focusedApp = allWins.firstOrNull {
                it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isFocused
            }
            val candidate = focusedApp ?: allWins
                .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .maxByOrNull { it.layer }
            candidate?.root?.packageName?.toString()?.trim().orEmpty()
        }.getOrDefault("")
        if (appWinPkg.isNotEmpty()) return appWinPkg

        val rootPkg = runCatching {
            rootInActiveWindow?.packageName?.toString()?.trim().orEmpty()
        }.getOrDefault("")
        if (rootPkg.isNotEmpty()) return rootPkg

        return eventPkg
    }

    private fun lockdownEscapeAttempt(preferBackCloseRecents: Boolean) {
        mainHandler.post {
            if (!FocusLockManager.isLocking || !isScreenInteractive()) return@post
            // 1. 第 0 毫秒立即盖上满屏不可穿透锁屏幕布：绝不给用户留时间点桌面游戏或划掉多任务卡片！
            showSilentFullScreenVeil()
            // 2. 若在多任务页，先发送 GLOBAL_ACTION_BACK 秒关多任务直接退回背词页（绕开 5s Home 限制）
            if (preferBackCloseRecents) {
                runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }
            }
            // 3. 极速拉回前台（节流压缩至 150ms）
            val now = SystemClock.elapsedRealtime()
            if (now - lastPullBackElapsedMs >= 150L) {
                lastPullBackElapsedMs = now
                bringWordAppToFront()
            }
            mainHandler.removeCallbacks(watchdogRunnable)
            mainHandler.postDelayed(watchdogRunnable, 180L)
        }
    }

    @Suppress("DEPRECATION")
    private fun bringWordAppToFront() {
        // 通道 1：优先把现有背词任务栈直接提至前台（不重建页面、零闪屏、静默无 Toast）
        val taskId = FocusLockManager.mainTaskId
        if (taskId > 0) {
            runCatching {
                val am = getSystemService(ActivityManager::class.java)
                am?.moveTaskToFront(taskId, ActivityManager.MOVE_TASK_NO_USER_ACTION)
            }
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }

        // 通道 2：Android 14+ PendingIntent 显式声明允许后台拉起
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

        // 通道 3：直接 startActivity 兜底
        if (!launchedByPending) {
            runCatching { startActivity(intent) }
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    /**
     * 局部静默屏蔽：仅覆盖自由小窗/分屏自身的精确矩形，不弹窗、不抢焦点、绝不遮挡背词卡片。
     */
    private fun showMiniWindowRegionMask(bounds: Rect) {
        if (bounds.isEmpty) return
        val wm = getSystemService(WindowManager::class.java) ?: return
        if (maskView != null && !isFullScreenFallbackMask && lastMaskRect == bounds) {
            return
        }
        removeSilentMask()

        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val blockView = View(this).apply {
            background = GradientDrawable().apply {
                setColor(if (isDark) Color.parseColor("#FA121110") else Color.parseColor("#FAF6F2EA"))
                cornerRadius = dp(18).toFloat()
            }
            isClickable = true
            // 点到被屏蔽的小窗区域时静默尝试把焦点拉回背词页
            setOnClickListener { bringWordAppToFront() }
        }

        val params = WindowManager.LayoutParams(
            bounds.width(),
            bounds.height(),
            bounds.left,
            bounds.top,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        val added = runCatching {
            wm.addView(blockView, params)
            true
        }.getOrDefault(false)
        if (added) {
            maskView = blockView
            lastMaskRect = Rect(bounds)
            isFullScreenFallbackMask = false
        }
    }

    /**
     * 0ms 瞬封全屏不可穿透锁屏幕布（覆盖至挖孔与导航栏边缘，杜绝点桌面图标或清后台；轻点任意处即刻穿透 5s 限制秒回背词页）
     */
    private fun showSilentFullScreenVeil() {
        if (maskView != null && isFullScreenFallbackMask) return
        removeSilentMask()
        val wm = getSystemService(WindowManager::class.java) ?: return
        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val veil = FrameLayout(this).apply {
            setBackgroundColor(if (isDark) Color.parseColor("#FA121110") else Color.parseColor("#FAF6F2EA"))
            isClickable = true
            setOnClickListener { bringWordAppToFront() }
            val tip = TextView(context).apply {
                text = "专注背词中 · 轻点屏幕立即返回"
                setTextColor(if (isDark) Color.parseColor("#B8B2A8") else Color.parseColor("#5C574F"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTypeface(Typeface.DEFAULT, Typeface.BOLD)
                gravity = Gravity.CENTER
            }
            addView(
                tip,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            )
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val added = runCatching {
            wm.addView(veil, params)
            true
        }.getOrDefault(false)
        if (added) {
            maskView = veil
            lastMaskRect = null
            isFullScreenFallbackMask = true
        }
    }

    private fun removeSilentMask() {
        val view = maskView ?: return
        maskView = null
        lastMaskRect = null
        isFullScreenFallbackMask = false
        runCatching {
            val wm = getSystemService(WindowManager::class.java)
            wm?.removeViewImmediate(view)
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        mainHandler.removeCallbacksAndMessages(null)
        stopSilentForegroundKeepAlive()
        removeSilentMask()
        removeEdgeTouchGuards()
        FocusLockManager.onServiceUnbound()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        stopSilentForegroundKeepAlive()
        removeSilentMask()
        removeEdgeTouchGuards()
        FocusLockManager.onServiceUnbound()
        super.onDestroy()
    }
}
