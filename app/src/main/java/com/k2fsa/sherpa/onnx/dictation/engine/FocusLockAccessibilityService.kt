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
import android.widget.LinearLayout
import android.widget.TextView
import com.k2fsa.sherpa.onnx.MainActivity
import com.k2fsa.sherpa.onnx.R

/**
 * 背词专注锁机无障碍服务（三重拉回 + 看门狗 + TYPE_ACCESSIBILITY_OVERLAY 全屏拦截盾牌）
 * - 未背词时 isLocking == false，首行纳秒级直退，0 耗电 0 干扰；
 * - 锁机中离开背词页：立即尝试三通道自动拉回（moveTaskToFront / PendingIntent BAL / startActivity）；
 * - 若 450ms 后仍未回到前台（如小米未开「后台弹出界面」或停在多任务页），立即盖上无障碍原生全屏盾牌，
 *   无需额外悬浮窗权限且 100% 穿透 ROM 拦截。
 */
class FocusLockAccessibilityService : AccessibilityService() {

    companion object {
        private const val FGS_CHANNEL_ID = "focus_lock_keep_alive"
        private const val FGS_NOTIFICATION_ID = 202612
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var lastPullBackElapsedMs = 0L
    @Volatile private var permissionJumpGraceUntilMs = 0L
    @Volatile private var isMiniWindowMode = false
    @Volatile private var isForegroundKeepAliveActive = false

    private var shieldView: View? = null
    private var shieldTitleTextView: TextView? = null
    private var shieldSessionTextView: TextView? = null
    private var shieldDescTextView: TextView? = null
    private var shieldPrimaryBtn: TextView? = null
    private var shieldSecondaryBtn: TextView? = null

    private val watchdogRunnable = object : Runnable {
        override fun run() {
            if (!FocusLockManager.isLocking || !isScreenInteractive()) {
                removeBlockingShieldOverlay()
                return
            }
            val now = SystemClock.elapsedRealtime()
            if (now < permissionJumpGraceUntilMs) {
                removeBlockingShieldOverlay()
                val remain = (permissionJumpGraceUntilMs - now + 120L).coerceIn(400L, 1200L)
                mainHandler.postDelayed(this, remain)
                return
            }

            // 1. 全窗口扫描：检测是否有自由小窗 / 分屏第三方 App（无论底层背词页是否仍在前台）
            val forbiddenPkg = findVisibleForbiddenAppPackage(null)
            if (forbiddenPkg.isNotEmpty()) {
                val miniMode = FocusLockManager.isAppInForeground
                showBlockingShieldOverlay(miniWindowDetected = miniMode)
                if (!miniMode && now - lastPullBackElapsedMs >= 1100L) {
                    lastPullBackElapsedMs = now
                    bringWordAppToFront()
                }
                mainHandler.postDelayed(this, if (miniMode) 800L else 1200L)
                return
            }

            // 2. 无任何第三方小窗，且背词页正在前台：立即撤盾结束看门狗
            if (FocusLockManager.isAppInForeground) {
                removeBlockingShieldOverlay()
                return
            }

            // 3. 背词页不在前台：检查当前顶层窗口是否白名单（来电 / 权限 / 输入法）
            val topPkg = resolveCurrentForegroundPackage(null)
            if (topPkg.isNotEmpty() && FocusLockManager.isSelfPackage(this@FocusLockAccessibilityService, topPkg)) {
                removeBlockingShieldOverlay()
                return
            }
            if (topPkg.isNotEmpty() && FocusLockManager.isWhitelistedPackage(this@FocusLockAccessibilityService, topPkg)) {
                removeBlockingShieldOverlay()
                mainHandler.postDelayed(this, 1200L)
                return
            }

            // 4. 仍处于外部 App / 桌面 / 多任务中：立即盖上全屏拦截盾牌并静默补拉
            showBlockingShieldOverlay(miniWindowDetected = false)
            if (now - lastPullBackElapsedMs >= 1100L) {
                lastPullBackElapsedMs = now
                bringWordAppToFront()
            }
            mainHandler.postDelayed(this, 1200L)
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
            if (!FocusLockManager.isLocking || !isScreenInteractive()) {
                mainHandler.removeCallbacks(watchdogRunnable)
                removeBlockingShieldOverlay()
                return@post
            }
            if (SystemClock.elapsedRealtime() < permissionJumpGraceUntilMs) {
                return@post
            }
            // 若屏幕上依然浮着第三方自由小窗/分屏，绝不撤盾
            val intruder = findVisibleForbiddenAppPackage(null)
            if (intruder.isEmpty()) {
                mainHandler.removeCallbacks(watchdogRunnable)
                removeBlockingShieldOverlay()
            } else {
                handleMiniWindowOrIntruder(miniWindow = true)
            }
        }
    }

    fun onWordAppLeftForeground() {
        if (!FocusLockManager.isLocking) return
        if (!isScreenInteractive()) return
        if (SystemClock.elapsedRealtime() < permissionJumpGraceUntilMs) return
        triggerPullBackAndWatchdog()
    }

    fun onWindowFocusLostWhileLocking() {
        if (!FocusLockManager.isLocking || !isScreenInteractive()) return
        if (SystemClock.elapsedRealtime() < permissionJumpGraceUntilMs) return
        mainHandler.postDelayed({
            if (!FocusLockManager.isLocking || !isScreenInteractive()) return@postDelayed
            if (SystemClock.elapsedRealtime() < permissionJumpGraceUntilMs) return@postDelayed
            val intruder = findVisibleForbiddenAppPackage(null)
            if (intruder.isNotEmpty()) {
                handleMiniWindowOrIntruder(miniWindow = FocusLockManager.isAppInForeground)
            }
        }, 180L)
    }

    fun checkMiniWindowImmediately() {
        if (!FocusLockManager.isLocking || !isScreenInteractive()) return
        mainHandler.postDelayed({
            if (!FocusLockManager.isLocking || !isScreenInteractive()) return@postDelayed
            if (SystemClock.elapsedRealtime() < permissionJumpGraceUntilMs) return@postDelayed
            val intruder = findVisibleForbiddenAppPackage(null)
            if (intruder.isNotEmpty()) {
                handleMiniWindowOrIntruder(miniWindow = FocusLockManager.isAppInForeground)
            }
        }, 150L)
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
            mainHandler.removeCallbacks(watchdogRunnable)
            removeBlockingShieldOverlay()
            return
        }

        if (SystemClock.elapsedRealtime() < permissionJumpGraceUntilMs) {
            return
        }

        // 3. 优先全窗口扫描自由小窗 / 分屏入侵（无论底层背词页是否仍在前台）
        val forbiddenPkg = findVisibleForbiddenAppPackage(event)
        if (forbiddenPkg.isNotEmpty()) {
            if (FocusLockManager.isAppInForeground) {
                handleMiniWindowOrIntruder(miniWindow = true)
            } else {
                triggerPullBackAndWatchdog()
            }
            return
        }

        // 4. 无第三方小窗且背词页就在前台：小窗已关闭，立即撤盾
        if (FocusLockManager.isAppInForeground) {
            mainHandler.removeCallbacks(watchdogRunnable)
            removeBlockingShieldOverlay()
            return
        }

        val topPkg = resolveCurrentForegroundPackage(event)
        if (topPkg.isEmpty()) {
            triggerPullBackAndWatchdog()
            return
        }

        // 回到背词 App 本身：立即撤掉盾牌和看门狗
        if (FocusLockManager.isSelfPackage(this, topPkg)) {
            mainHandler.removeCallbacks(watchdogRunnable)
            removeBlockingShieldOverlay()
            return
        }

        // 来电、紧急拨号、输入法键盘、系统权限弹窗：放行
        if (FocusLockManager.isWhitelistedPackage(this, topPkg)) {
            return
        }

        // 命中非白名单应用（桌面 / 多任务 / Spotify / 视频等）：静默拉回 + 启动看门狗
        triggerPullBackAndWatchdog()
    }

    private fun isScreenInteractive(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        return pm == null || pm.isInteractive
    }

    /**
     * 扫描当前屏幕所有可见的应用窗口（含 MIUI/HyperOS 自由小窗与分屏）：
     * 只要发现任何一个面积 >= 90dp x 90dp 的非白名单第三方 TYPE_APPLICATION 窗口，即返回其包名。
     * （忽略 < 90dp 的小米收起态迷你贴边球，避免误锁）
     */
    private fun findVisibleForbiddenAppPackage(event: AccessibilityEvent?): String {
        val minFloatingPx = dp(90)
        val bounds = Rect()
        val intruderFromWindows = runCatching {
            val allWins = windows.orEmpty()
            allWins
                .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .sortedByDescending { it.layer }
                .firstNotNullOfOrNull { win ->
                    val pkg = win.root?.packageName?.toString()?.trim().orEmpty()
                    if (pkg.isEmpty() ||
                        FocusLockManager.isSelfPackage(this, pkg) ||
                        FocusLockManager.isWhitelistedPackage(this, pkg) ||
                        FocusLockManager.isSystemTransitionPackage(pkg)
                    ) {
                        return@firstNotNullOfOrNull null
                    }
                    win.getBoundsInScreen(bounds)
                    val isTinyBubble = bounds.width() in 1 until minFloatingPx && bounds.height() in 1 until minFloatingPx
                    if (isTinyBubble) null else pkg
                }
        }.getOrNull().orEmpty()
        if (intruderFromWindows.isNotEmpty()) return intruderFromWindows

        val eventPkg = event?.packageName?.toString()?.trim().orEmpty()
        if (eventPkg.isNotEmpty() &&
            !FocusLockManager.isSelfPackage(this, eventPkg) &&
            !FocusLockManager.isWhitelistedPackage(this, eventPkg) &&
            !FocusLockManager.isSystemTransitionPackage(eventPkg)
        ) {
            return eventPkg
        }
        return ""
    }

    private fun handleMiniWindowOrIntruder(miniWindow: Boolean) {
        val runBlock = {
            if (FocusLockManager.isLocking &&
                isScreenInteractive() &&
                SystemClock.elapsedRealtime() >= permissionJumpGraceUntilMs
            ) {
                if (miniWindow) {
                    showBlockingShieldOverlay(miniWindowDetected = true)
                    mainHandler.removeCallbacks(watchdogRunnable)
                    mainHandler.postDelayed(watchdogRunnable, 800L)
                } else {
                    triggerPullBackAndWatchdog()
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runBlock()
        } else {
            mainHandler.post(runBlock)
        }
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

    private fun triggerPullBackAndWatchdog() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPullBackElapsedMs >= 450L) {
            lastPullBackElapsedMs = now
            bringWordAppToFront()
        }
        mainHandler.removeCallbacks(watchdogRunnable)
        mainHandler.postDelayed(watchdogRunnable, 450L)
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

    private fun applyShieldContent(miniWindowDetected: Boolean) {
        isMiniWindowMode = miniWindowDetected
        val label = FocusLockManager.activeSessionLabel.value.ifBlank { "当前单词" }
        shieldSessionTextView?.text = "当前任务：$label"
        if (miniWindowDetected) {
            shieldTitleTextView?.text = "检测到悬浮小窗 / 分屏"
            shieldDescTextView?.text = "专注背词期间禁止通过小窗查看视频或音乐软件，请收起小窗后自动恢复背词。"
            shieldPrimaryBtn?.text = "尝试收起小窗并返回"
            shieldPrimaryBtn?.setOnClickListener {
                runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }
                mainHandler.postDelayed({
                    bringWordAppToFront()
                }, 280L)
                mainHandler.removeCallbacks(watchdogRunnable)
                mainHandler.postDelayed(watchdogRunnable, 750L)
            }
            shieldSecondaryBtn?.text = "放行 3 秒去手动关闭小窗 ›"
            shieldSecondaryBtn?.setOnClickListener {
                permissionJumpGraceUntilMs = SystemClock.elapsedRealtime() + 3000L
                removeBlockingShieldOverlay()
                mainHandler.removeCallbacks(watchdogRunnable)
                mainHandler.postDelayed(watchdogRunnable, 3100L)
            }
        } else {
            shieldTitleTextView?.text = "专注背词锁机中"
            shieldDescTextView?.text = "本轮背词或听写完成后会自动解锁。请先回到背词页面完成当前进度。"
            shieldPrimaryBtn?.text = "立即返回背单词"
            shieldPrimaryBtn?.setOnClickListener {
                // 用户直接点击无障碍遮罩按钮属于前台交互，100% 穿透小米等 ROM 后台拉起拦截
                bringWordAppToFront()
            }
            shieldSecondaryBtn?.text = "开启「后台弹出界面」实现无感自动秒拉回 ›"
            shieldSecondaryBtn?.setOnClickListener {
                // 给 15 秒缓冲让用户在系统权限页开启「后台弹出界面」
                permissionJumpGraceUntilMs = SystemClock.elapsedRealtime() + 15_000L
                removeBlockingShieldOverlay()
                FocusLockManager.openAppPermissionSettings(this@FocusLockAccessibilityService)
            }
        }
    }

    private fun showBlockingShieldOverlay(miniWindowDetected: Boolean = false) {
        if (shieldView != null) {
            applyShieldContent(miniWindowDetected)
            return
        }
        val wm = getSystemService(WindowManager::class.java) ?: return
        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        val bgColor = if (isDark) Color.parseColor("#F5121110") else Color.parseColor("#F5F7F4EE")
        val cardBg = if (isDark) Color.parseColor("#FF1C1A18") else Color.parseColor("#FFFFFFFF")
        val borderColor = if (isDark) Color.parseColor("#FF2E2B27") else Color.parseColor("#FFE4DED2")
        val inkColor = if (isDark) Color.parseColor("#FFF2EFE9") else Color.parseColor("#FF161513")
        val inkSec = if (isDark) Color.parseColor("#FF9E988E") else Color.parseColor("#FF6E6A63")
        val goldColor = if (isDark) Color.parseColor("#FFCFA04E") else Color.parseColor("#FFB88635")
        val greenColor = if (isDark) Color.parseColor("#FF4A9E74") else Color.parseColor("#FF2E6A4A")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(bgColor)
            setPadding(dp(24), dp(32), dp(24), dp(32))
            isClickable = true
            isFocusable = true
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = GradientDrawable().apply {
                setColor(cardBg)
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), borderColor)
            }
            setPadding(dp(22), dp(26), dp(22), dp(22))
        }

        val badgeView = TextView(this).apply {
            text = "专注锁机已生效"
            setTextColor(goldColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(if (isDark) Color.parseColor("#FF262015") else Color.parseColor("#FFF7EFE0"))
                cornerRadius = dp(999).toFloat()
                setStroke(dp(1), goldColor)
            }
            setPadding(dp(12), dp(4), dp(12), dp(4))
        }

        val titleView = TextView(this).apply {
            setTextColor(inkColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(6))
        }
        shieldTitleTextView = titleView

        val sessionView = TextView(this).apply {
            setTextColor(inkSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(6))
        }
        shieldSessionTextView = sessionView

        val descView = TextView(this).apply {
            setTextColor(inkSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(20))
        }
        shieldDescTextView = descView

        val returnBtn = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(greenColor)
                cornerRadius = dp(999).toFloat()
            }
            setPadding(dp(20), dp(13), dp(20), dp(13))
        }
        shieldPrimaryBtn = returnBtn

        val permHintBtn = TextView(this).apply {
            setTextColor(inkSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(16), dp(8), dp(4))
        }
        shieldSecondaryBtn = permHintBtn

        applyShieldContent(miniWindowDetected)

        card.addView(badgeView)
        card.addView(titleView)
        card.addView(sessionView)
        card.addView(descView)
        card.addView(
            returnBtn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        card.addView(permHintBtn)

        root.addView(
            card,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val added = runCatching {
            wm.addView(root, params)
            true
        }.getOrDefault(false)
        if (added) {
            shieldView = root
        }
    }

    private fun removeBlockingShieldOverlay() {
        val view = shieldView ?: return
        shieldView = null
        shieldTitleTextView = null
        shieldSessionTextView = null
        shieldDescTextView = null
        shieldPrimaryBtn = null
        shieldSecondaryBtn = null
        isMiniWindowMode = false
        runCatching {
            val wm = getSystemService(WindowManager::class.java)
            wm?.removeViewImmediate(view)
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        mainHandler.removeCallbacks(watchdogRunnable)
        stopSilentForegroundKeepAlive()
        removeBlockingShieldOverlay()
        FocusLockManager.onServiceUnbound()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(watchdogRunnable)
        stopSilentForegroundKeepAlive()
        removeBlockingShieldOverlay()
        FocusLockManager.onServiceUnbound()
        super.onDestroy()
    }
}
