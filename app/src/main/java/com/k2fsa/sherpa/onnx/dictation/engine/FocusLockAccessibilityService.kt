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
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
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
                return
            }

            // 1. 背词页在前台：仅巡检真实压在上方的第三方自由小窗 / 分屏
            if (FocusLockManager.isAppInForeground) {
                awayRetryCount = 0
                val intruder = findRealFloatingOrSplitWindow()
                if (intruder != null) {
                    showMiniWindowRegionMask(intruder.bounds)
                    mainHandler.postDelayed(this, 700L)
                } else {
                    removeSilentMask()
                }
                return
            }

            // 2. 背词页不在前台：检查当前顶层窗口是否自身或白名单（来电 / 权限 / 输入法）
            val topPkg = resolveCurrentForegroundPackage(null)
            if (topPkg.isNotEmpty() && FocusLockManager.isSelfPackage(this@FocusLockAccessibilityService, topPkg)) {
                awayRetryCount = 0
                removeSilentMask()
                return
            }
            if (topPkg.isNotEmpty() && FocusLockManager.isWhitelistedPackage(this@FocusLockAccessibilityService, topPkg)) {
                removeSilentMask()
                mainHandler.postDelayed(this, 1000L)
                return
            }

            // 3. 仍滞留在外部 App / 桌面 / 多任务中：持续静默拉回；连续 3 次被拦截才盖极简无弹窗幕布
            awayRetryCount += 1
            val now = SystemClock.elapsedRealtime()
            if (now - lastPullBackElapsedMs >= 500L) {
                lastPullBackElapsedMs = now
                bringWordAppToFront()
            }
            if (awayRetryCount >= 3) {
                showSilentFullScreenVeil()
            }
            mainHandler.postDelayed(this, 550L)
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
                flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                notificationTimeout = 80L
            }
            serviceInfo = info
        }
        FocusLockManager.onServiceBound(this)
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
            mainHandler.removeCallbacks(miniWindowConfirmRunnable)
            if (!FocusLockManager.isLocking || !isScreenInteractive()) {
                mainHandler.removeCallbacks(watchdogRunnable)
                removeSilentMask()
                return@post
            }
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

    fun onWordAppLeftForeground() {
        if (!FocusLockManager.isLocking) return
        if (!isScreenInteractive()) return
        triggerSilentPullBack()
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
            mainHandler.removeCallbacks(miniWindowConfirmRunnable)
            mainHandler.removeCallbacks(watchdogRunnable)
            removeSilentMask()
            return
        }

        val eventPkg = event.packageName?.toString()?.trim().orEmpty()

        // 3. 系统过渡层 / 音量条 / 小米 systemui 插件 / 蓝牙 / 通知浮层在前台时直接放行，连窗口扫描都不做
        if (FocusLockManager.isAppInForeground && FocusLockManager.isSystemTransitionPackage(eventPkg)) {
            return
        }

        // 4. 背词页仍在前台：严格扫描真实压在上方的第三方自由小窗 / 分屏
        if (FocusLockManager.isAppInForeground) {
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
            triggerSilentPullBack()
            return
        }

        if (FocusLockManager.isSelfPackage(this, topPkg)) {
            awayRetryCount = 0
            mainHandler.removeCallbacks(miniWindowConfirmRunnable)
            mainHandler.removeCallbacks(watchdogRunnable)
            removeSilentMask()
            return
        }

        // 来电、紧急拨号、输入法键盘、系统权限弹窗：放行
        if (FocusLockManager.isWhitelistedPackage(this, topPkg)) {
            return
        }

        // 命中非白名单外部应用（桌面 / 多任务 / Spotify / 视频等）：全程静默拉回
        triggerSilentPullBack()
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

    private fun triggerSilentPullBack() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPullBackElapsedMs >= 450L) {
            lastPullBackElapsedMs = now
            bringWordAppToFront()
        }
        mainHandler.removeCallbacks(watchdogRunnable)
        mainHandler.postDelayed(watchdogRunnable, 500L)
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
     * 仅当整屏切出外部 App 且连续 3 次静默拉回仍被系统拦截时的兜底纯色幕布（无任何弹窗卡片，轻点即回）
     */
    private fun showSilentFullScreenVeil() {
        if (maskView != null && isFullScreenFallbackMask) return
        removeSilentMask()
        val wm = getSystemService(WindowManager::class.java) ?: return
        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val veil = View(this).apply {
            setBackgroundColor(if (isDark) Color.parseColor("#FA121110") else Color.parseColor("#FAF6F2EA"))
            isClickable = true
            setOnClickListener { bringWordAppToFront() }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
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
        FocusLockManager.onServiceUnbound()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        stopSilentForegroundKeepAlive()
        removeSilentMask()
        FocusLockManager.onServiceUnbound()
        super.onDestroy()
    }
}
